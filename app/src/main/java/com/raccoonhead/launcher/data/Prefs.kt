package com.raccoonhead.launcher.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * All launcher state in SharedPreferences + StateFlows.
 * JSON encoding via org.json (built into Android) - no extra dependency.
 */
class LauncherPrefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("raccoonhead_prefs", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<LauncherSettings> = _settings

    private val _widgets = MutableStateFlow(loadWidgets())
    val widgets: StateFlow<List<WidgetSlot>> = _widgets

    private val _favorites = MutableStateFlow(loadStringList("favorites"))
    val favorites: StateFlow<List<String>> = _favorites

    private val _hidden = MutableStateFlow(loadStringList("hidden").toSet())
    val hidden: StateFlow<Set<String>> = _hidden

    private val _folders = MutableStateFlow(loadFolders())
    val folders: StateFlow<List<Folder>> = _folders

    private val _launchCounts = MutableStateFlow(loadCounts())
    val launchCounts: StateFlow<Map<String, Int>> = _launchCounts

    private val _lastLaunched = MutableStateFlow(loadLongMap("last_"))
    val lastLaunched: StateFlow<Map<String, Long>> = _lastLaunched

    private val _recentSearches = MutableStateFlow(loadStringList("recent_searches"))
    val recentSearches: StateFlow<List<String>> = _recentSearches

    init {
        if (!sp.contains("initialized")) {
            _widgets.value = defaultWidgets()
            saveWidgets(_widgets.value)
            sp.edit().putBoolean("initialized", true).apply()
        }
    }

    private fun defaultWidgets(): List<WidgetSlot> = listOf(
        WidgetSlot(kind = WidgetKind.CLOCK, title = "Clock", heightDp = 140, config = "digital"),
        WidgetSlot(kind = WidgetKind.CALENDAR, title = "Calendar", heightDp = 96),
    )

    // ---- settings -----------------------------------------------------------
    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        saveSettings(next)
    }

    private fun loadSettings(): LauncherSettings {
        val d = LauncherSettings()
        fun int(k: String, def: Int) = sp.getInt(k, def)
        fun bool(k: String, def: Boolean) = sp.getBoolean(k, def)
        fun str(k: String, def: String) = sp.getString(k, def) ?: def
        fun <E : Enum<E>> en(k: String, values: Array<E>, def: E): E =
            values.firstOrNull { it.name == str(k, def.name) } ?: def
        return LauncherSettings(
            widgetMode = en("s_widgetMode", WidgetMode.values(), d.widgetMode),
            widgetSpacingDp = int("s_widgetSpacingDp", d.widgetSpacingDp),
            widgetCornerDp = int("s_widgetCornerDp", d.widgetCornerDp),
            widgetCardBackground = bool("s_widgetCardBackground", d.widgetCardBackground),
            sortMode = en("s_sortMode", SortMode.values(), d.sortMode),
            pinnedFavorites = bool("s_pinnedFavorites", d.pinnedFavorites),
            iconStyle = en("s_iconStyle", IconStyle.values(), d.iconStyle),
            listAlignment = en("s_listAlignment", ListAlignment.values(), d.listAlignment),
            appTextSizeSp = sp.getFloat("s_appTextSizeSp", d.appTextSizeSp),
            rowHeightDp = sp.getFloat("s_rowHeightDp", d.rowHeightDp),
            showAlphabetBar = bool("s_showAlphabetBar", d.showAlphabetBar),
            showSearchPill = bool("s_showSearchPill", d.showSearchPill),
            notificationDots = bool("s_notificationDots", d.notificationDots),
            notificationPreview = bool("s_notificationPreview", d.notificationPreview),
            webSearchInSearch = bool("s_webSearchInSearch", d.webSearchInSearch),
            swipeDownAction = en("s_swipeDown", GestureAction.values(), d.swipeDownAction),
            swipeUpAction = en("s_swipeUp", GestureAction.values(), d.swipeUpAction),
            doubleTapAction = en("s_doubleTap", GestureAction.values(), d.doubleTapAction),
            themeMode = en("s_themeMode", ThemeMode.values(), d.themeMode),
            useWallpaperColors = bool("s_useWallpaperColors", d.useWallpaperColors),
            dimWallpaperForReadability = bool("s_dimWallpaper", d.dimWallpaperForReadability),
        )
    }

    private fun saveSettings(s: LauncherSettings) {
        sp.edit()
            .putString("s_widgetMode", s.widgetMode.name)
            .putInt("s_widgetSpacingDp", s.widgetSpacingDp)
            .putInt("s_widgetCornerDp", s.widgetCornerDp)
            .putBoolean("s_widgetCardBackground", s.widgetCardBackground)
            .putString("s_sortMode", s.sortMode.name)
            .putBoolean("s_pinnedFavorites", s.pinnedFavorites)
            .putString("s_iconStyle", s.iconStyle.name)
            .putString("s_listAlignment", s.listAlignment.name)
            .putFloat("s_appTextSizeSp", s.appTextSizeSp)
            .putFloat("s_rowHeightDp", s.rowHeightDp)
            .putBoolean("s_showAlphabetBar", s.showAlphabetBar)
            .putBoolean("s_showSearchPill", s.showSearchPill)
            .putBoolean("s_notificationDots", s.notificationDots)
            .putBoolean("s_notificationPreview", s.notificationPreview)
            .putBoolean("s_webSearchInSearch", s.webSearchInSearch)
            .putString("s_swipeDown", s.swipeDownAction.name)
            .putString("s_swipeUp", s.swipeUpAction.name)
            .putString("s_doubleTap", s.doubleTapAction.name)
            .putString("s_themeMode", s.themeMode.name)
            .putBoolean("s_useWallpaperColors", s.useWallpaperColors)
            .putBoolean("s_dimWallpaper", s.dimWallpaperForReadability)
            .apply()
    }

    // ---- widgets ------------------------------------------------------------
    fun setWidgets(list: List<WidgetSlot>) {
        _widgets.value = list
        saveWidgets(list)
    }

    fun addWidget(slot: WidgetSlot) = setWidgets(_widgets.value + slot)

    fun updateWidget(slot: WidgetSlot) =
        setWidgets(_widgets.value.map { if (it.id == slot.id) slot else it })

    fun removeWidget(id: String) = setWidgets(_widgets.value.filter { it.id != id })

    fun moveWidget(id: String, delta: Int) {
        val list = _widgets.value.toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return
        val target = (idx + delta).coerceIn(0, list.lastIndex)
        if (target == idx) return
        val item = list.removeAt(idx)
        list.add(target, item)
        setWidgets(list)
    }

    private fun loadWidgets(): List<WidgetSlot> {
        val raw = sp.getString("widgets", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                WidgetSlot(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    kind = runCatching { WidgetKind.valueOf(o.optString("kind", WidgetKind.CLOCK.name)) }
                        .getOrDefault(WidgetKind.CLOCK),
                    appWidgetId = o.optInt("appWidgetId", -1),
                    providerComponent = o.optString("providerComponent", ""),
                    title = o.optString("title", ""),
                    heightDp = o.optInt("heightDp", 140),
                    widthFraction = o.optDouble("widthFraction", 1.0).toFloat(),
                    showLabel = o.optBoolean("showLabel", false),
                    config = o.optString("config", ""),
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveWidgets(list: List<WidgetSlot>) {
        val arr = JSONArray()
        list.forEach { w ->
            arr.put(
                JSONObject()
                    .put("id", w.id)
                    .put("kind", w.kind.name)
                    .put("appWidgetId", w.appWidgetId)
                    .put("providerComponent", w.providerComponent)
                    .put("title", w.title)
                    .put("heightDp", w.heightDp)
                    .put("widthFraction", w.widthFraction.toDouble())
                    .put("showLabel", w.showLabel)
                    .put("config", w.config)
            )
        }
        sp.edit().putString("widgets", arr.toString()).apply()
    }

    // ---- favorites / hidden ---------------------------------------------------
    fun toggleFavorite(component: String) {
        val cur = _favorites.value
        val next = if (component in cur) cur - component else cur + component
        _favorites.value = next
        saveStringList("favorites", next)
    }

    fun setHidden(component: String, hide: Boolean) {
        val next = if (hide) _hidden.value + component else _hidden.value - component
        _hidden.value = next
        saveStringList("hidden", next.toList())
    }

    // ---- folders --------------------------------------------------------------
    fun upsertFolder(folder: Folder) {
        val cur = _folders.value
        val next = if (cur.any { it.id == folder.id }) {
            cur.map { if (it.id == folder.id) folder else it }
        } else cur + folder
        _folders.value = next
        saveFolders(next)
    }

    fun deleteFolder(id: String) {
        val next = _folders.value.filter { it.id != id }
        _folders.value = next
        saveFolders(next)
    }

    /** Move [component] into folder [folderId] (null = remove from any folder). */
    fun moveToFolder(component: String, folderId: String?) {
        val next = _folders.value.map { f ->
            val without = f.members - component
            if (f.id == folderId) f.copy(members = without + component) else f.copy(members = without)
        }.filter { it.members.isNotEmpty() || _folders.value.any { x -> x.id == it.id && x.members.isEmpty() } }
        // Drop folders that became empty through this move but existed before only if we emptied them:
        val cleaned = next.filter { folder ->
            folder.members.isNotEmpty() ||
                (_folders.value.firstOrNull { it.id == folder.id }?.members?.isEmpty() == true)
        }
        _folders.value = cleaned
        saveFolders(cleaned)
    }

    private fun loadFolders(): List<Folder> {
        val raw = sp.getString("folders", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val m = o.optJSONArray("members") ?: JSONArray()
                Folder(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    name = o.optString("name", "Folder"),
                    members = (0 until m.length()).map { m.optString(it) },
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveFolders(list: List<Folder>) {
        val arr = JSONArray()
        list.forEach { f ->
            val m = JSONArray()
            f.members.forEach { m.put(it) }
            arr.put(JSONObject().put("id", f.id).put("name", f.name).put("members", m))
        }
        sp.edit().putString("folders", arr.toString()).apply()
    }

    // ---- usage ------------------------------------------------------------------
    fun recordLaunch(component: String) {
        val counts = (_launchCounts.value.toMutableMap())
        counts[component] = (counts[component] ?: 0) + 1
        _launchCounts.value = counts
        sp.edit().putInt("count_$component", counts[component] ?: 0).apply()

        val last = (_lastLaunched.value.toMutableMap())
        last[component] = System.currentTimeMillis()
        _lastLaunched.value = last
        sp.edit().putLong("last_$component", last[component] ?: 0L).apply()
    }

    private fun loadCounts(): Map<String, Int> =
        sp.all.entries.mapNotNull { (k, v) ->
            if (k.startsWith("count_") && v is Int) k.removePrefix("count_") to v else null
        }.toMap()

    private fun loadLongMap(prefix: String): Map<String, Long> =
        sp.all.entries.mapNotNull { (k, v) ->
            if (k.startsWith(prefix) && v is Long) k.removePrefix(prefix) to v else null
        }.toMap()

    fun recordSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        val next = (listOf(q) + _recentSearches.value.filter { it != q }).take(12)
        _recentSearches.value = next
        saveStringList("recent_searches", next)
    }

    /** Drop references to apps that no longer exist (uninstalled). */
    fun prune(validComponents: Set<String>) {
        val favs = _favorites.value.filter { it in validComponents }
        if (favs.size != _favorites.value.size) {
            _favorites.value = favs; saveStringList("favorites", favs)
        }
        val hid = _hidden.value.filter { it in validComponents }.toSet()
        if (hid != _hidden.value) {
            _hidden.value = hid; saveStringList("hidden", hid.toList())
        }
        val folders = _folders.value.map { f -> f.copy(members = f.members.filter { it in validComponents }) }
            .filter { it.members.isNotEmpty() }
        if (folders != _folders.value) {
            _folders.value = folders; saveFolders(folders)
        }
    }

    fun resetAll() {
        sp.edit().clear().apply()
        _settings.value = LauncherSettings()
        _widgets.value = defaultWidgets()
        saveWidgets(_widgets.value)
        sp.edit().putBoolean("initialized", true).apply()
        _favorites.value = emptyList()
        _hidden.value = emptySet()
        _folders.value = emptyList()
        _launchCounts.value = emptyMap()
        _lastLaunched.value = emptyMap()
        _recentSearches.value = emptyList()
    }

    // ---- small helpers ------------------------------------------------------------
    private fun loadStringList(key: String): List<String> {
        val raw = sp.getString(key, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveStringList(key: String, list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        sp.edit().putString(key, arr.toString()).apply()
    }

    // ---- weather cache ------------------------------------------------------------
    var weatherCache: Triple<Double, Int, Long>?
        get() {
            val t = sp.getFloat("wx_temp", Float.NaN)
            if (t.isNaN()) return null
            return Triple(t.toDouble(), sp.getInt("wx_code", -1), sp.getLong("wx_time", 0L))
        }
        set(v) {
            val e = sp.edit()
            if (v == null) {
                e.remove("wx_temp").remove("wx_code").remove("wx_time").apply()
            } else {
                e.putFloat("wx_temp", v.first.toFloat())
                    .putInt("wx_code", v.second)
                    .putLong("wx_time", v.third)
                    .apply()
            }
        }
}
