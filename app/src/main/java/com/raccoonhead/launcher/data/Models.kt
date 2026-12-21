package com.raccoonhead.launcher.data

import androidx.compose.ui.graphics.ImageBitmap
import java.util.UUID

/** A launchable app (one launcher activity). */
data class AppEntry(
    val component: String, // "pkg/class"
    val packageName: String,
    val className: String,
    val label: String,
    val icon: ImageBitmap?,
)

data class Folder(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val members: List<String> = emptyList(), // component keys, in display order
)

/** Every kind of slot that can live in the widget area. System widgets + built-ins share one list. */
enum class WidgetKind(val title: String) {
    SYSTEM("App widget"),
    CLOCK("Clock"),
    CALENDAR("Calendar"),
    WEATHER("Weather"),
    BATTERY("Battery"),
    NOW_PLAYING("Now playing"),
    NOTE("Note"),
}

data class WidgetSlot(
    val id: String = UUID.randomUUID().toString(),
    val kind: WidgetKind,
    /** AppWidgetHost id, only for kind == SYSTEM, -1 otherwise. */
    val appWidgetId: Int = -1,
    /** "pkg/class" of the AppWidgetProviderInfo provider, for restore/pruning. */
    val providerComponent: String = "",
    val title: String = "",
    val heightDp: Int = 140,
    val widthFraction: Float = 1f,
    val showLabel: Boolean = false,
    /** Free-form per-kind config: NOTE text, CLOCK style ("digital"/"analog"/"date"), etc. */
    val config: String = "",
)

enum class WidgetMode { STACK, PAGER }
enum class SortMode { ALPHABETICAL, FREQUENT }
enum class IconStyle { COLOR, GRAYSCALE }
enum class ListAlignment { START, CENTER }
enum class ThemeMode { AUTO, LIGHT, DARK }
enum class GestureAction { NONE, NOTIFICATIONS, QUICK_SETTINGS, SEARCH, LOCK, SCROLL_TOP }

data class LauncherSettings(
    // Widgets
    val widgetMode: WidgetMode = WidgetMode.STACK,
    val widgetSpacingDp: Int = 12,
    val widgetCornerDp: Int = 24,
    val widgetCardBackground: Boolean = true,
    // Home list
    val sortMode: SortMode = SortMode.ALPHABETICAL,
    val pinnedFavorites: Boolean = true,
    val iconStyle: IconStyle = IconStyle.COLOR,
    val listAlignment: ListAlignment = ListAlignment.CENTER,
    val appTextSizeSp: Float = 18f,
    val rowHeightDp: Float = 44f,
    val showAlphabetBar: Boolean = true,
    val showSearchPill: Boolean = true,
    // Notifications
    val notificationDots: Boolean = true,
    val notificationPreview: Boolean = true,
    // Search
    val webSearchInSearch: Boolean = true,
    // Gestures
    val swipeDownAction: GestureAction = GestureAction.NOTIFICATIONS,
    val swipeUpAction: GestureAction = GestureAction.SEARCH,
    val doubleTapAction: GestureAction = GestureAction.NONE,
    // Appearance
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val useWallpaperColors: Boolean = true,
    val dimWallpaperForReadability: Boolean = true,
)

/** Pure-logic fuzzy matching, unit-testable without Android. Returns null for no match. */
object Fuzzy {
    fun score(query: String, label: String): Int? {
        val q = query.trim().lowercase()
        val l = label.trim().lowercase()
        if (q.isEmpty()) return 0
        if (l == q) return 1000
        if (l.startsWith(q)) return 800 + (100 - l.length).coerceAtLeast(0)
        val words = l.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        if (words.any { it.startsWith(q) }) return 600
        // Subsequence match, bonus for consecutive runs.
        var qi = 0
        var prevMatch = -2
        var bonus = 0
        for (i in l.indices) {
            if (qi < q.length && l[i] == q[qi]) {
                if (i == prevMatch + 1) bonus += 8
                prevMatch = i
                qi++
            }
        }
        if (qi != q.length) return null
        // Shorter labels win ties; word-boundary hits already handled above.
        return 200 - (l.length - q.length) + bonus
    }

    fun rank(query: String, labels: List<String>): List<String> =
        labels.mapNotNull { label -> score(query, label)?.let { label to it } }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first.lowercase() })
            .map { it.first }
}

/** Flat representation of the home list, built purely so it can be unit tested
 *  and so the alphabet scrubber can map letters -> lazy-list indices. */
sealed class FlatItem {
    data object Widgets : FlatItem()
    data class SectionHeader(val text: String) : FlatItem()
    data class AppRow(val entry: AppEntry, val isFavorite: Boolean, val inFolder: String?) : FlatItem()
    data class FolderRow(val folder: Folder, val members: List<AppEntry>, val expanded: Boolean) : FlatItem()
    data object Footer : FlatItem()
}

object HomeListBuilder {
    fun sectionLetter(label: String): Char {
        val c = label.trim().firstOrNull()?.uppercaseChar() ?: '#'
        return if (c in 'A'..'Z') c else '#'
    }

    fun build(
        apps: List<AppEntry>,
        favorites: List<String>,
        hidden: Set<String>,
        folders: List<Folder>,
        launchCounts: Map<String, Int>,
        sortMode: SortMode,
        pinnedFavorites: Boolean,
        expandedFolders: Set<String>,
    ): List<FlatItem> {
        val byComponent = apps.associateBy { it.component }
        val visible = apps.filter { it.component !in hidden }
        val inFolder = folders.flatMap { it.members }.toSet()

        val favoriteEntries = favorites.mapNotNull { byComponent[it] }
            .filter { it.component !in hidden && it.component !in inFolder }
        val favoriteKeys = favoriteEntries.map { it.component }.toSet()

        val folderItems = folders.mapNotNull { folder ->
            val members = folder.members.mapNotNull { byComponent[it] }
                .filter { it.component !in hidden }
            if (members.isEmpty()) null else folder to members
        }

        val poolApps = visible.filter { it.component !in inFolder && it.component !in favoriteKeys }
        val poolFolders = folderItems.filter { (f, _) -> f.members.any { it !in hidden } }

        fun freq(key: String) = launchCounts[key] ?: 0
        fun folderFreq(members: List<AppEntry>) = members.sumOf { freq(it.component) }

        // Pool rows before sorting: apps + folders, each carrying freq + sort label.
        data class Pool(val label: String, val freq: Int, val item: FlatItem)
        val pool = mutableListOf<Pool>()
        poolApps.forEach { e ->
            pool += Pool(e.label, freq(e.component), FlatItem.AppRow(e, isFavorite = false, inFolder = null))
        }
        poolFolders.forEach { (folder, members) ->
            val expanded = folder.id in expandedFolders
            pool += Pool(
                folder.name, folderFreq(members),
                FlatItem.FolderRow(folder, members, expanded)
            )
        }
        val sortedPool = when (sortMode) {
            SortMode.ALPHABETICAL -> pool.sortedBy { it.label.lowercase() }
            SortMode.FREQUENT -> pool.sortedWith(
                compareByDescending<Pool> { it.freq }.thenBy { it.label.lowercase() }
            )
        }

        val favSorted = when (sortMode) {
            SortMode.ALPHABETICAL -> favoriteEntries.sortedBy { it.label.lowercase() }
            SortMode.FREQUENT -> favoriteEntries.sortedWith(
                compareByDescending<AppEntry> { freq(it.component) }.thenBy { it.label.lowercase() }
            )
        }

        val out = mutableListOf<FlatItem>(FlatItem.Widgets)
        if (pinnedFavorites && favSorted.isNotEmpty()) {
            out += FlatItem.SectionHeader("Favorites")
            favSorted.forEach { e -> out += FlatItem.AppRow(e, isFavorite = true, inFolder = null) }
        }
        sortedPool.forEach { p ->
            out += p.item
            if (p.item is FlatItem.FolderRow && p.item.expanded) {
                p.item.members.sortedBy { it.label.lowercase() }.forEach { m ->
                    out += FlatItem.AppRow(m, isFavorite = m.component in favorites, inFolder = p.item.folder.id)
                }
            }
        }
        out += FlatItem.Footer
        return out
    }

    /** letter -> index into the flat list, for the alphabet scrubber.
     *  Only pool rows (after the favorites section) participate. */
    fun letterIndex(flat: List<FlatItem>): Map<Char, Int> {
        val result = linkedMapOf<Char, Int>()
        var pastFavorites = false
        flat.forEachIndexed { index, item ->
            when (item) {
                is FlatItem.Widgets -> Unit
                is FlatItem.SectionHeader -> pastFavorites = true
                is FlatItem.Footer -> Unit
                is FlatItem.AppRow -> {
                    if (!pastFavorites && item.isFavorite) return@forEachIndexed
                    if (item.inFolder != null) return@forEachIndexed
                    val letter = sectionLetter(item.entry.label)
                    if (letter !in result) result[letter] = index
                }
                is FlatItem.FolderRow -> {
                    val letter = sectionLetter(item.folder.name)
                    if (letter !in result) result[letter] = index
                }
            }
        }
        return result
    }
}
