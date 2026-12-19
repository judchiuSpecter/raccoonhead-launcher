package com.raccoonhead.launcher

import com.raccoonhead.launcher.data.AppEntry
import com.raccoonhead.launcher.data.FlatItem
import com.raccoonhead.launcher.data.Folder
import com.raccoonhead.launcher.data.Fuzzy
import com.raccoonhead.launcher.data.HomeListBuilder
import com.raccoonhead.launcher.data.SortMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzyAndHomeListTest {

    private fun app(label: String) = AppEntry(
        component = "pkg.$label/Fake",
        packageName = "pkg.$label",
        className = "Fake",
        label = label,
        icon = null,
    )

    @Test
    fun fuzzyStartsWithBeatsSubsequence() {
        val starts = Fuzzy.score("cal", "Calendar")!!
        val subseq = Fuzzy.score("cal", "Local")!!
        assertTrue(starts > subseq)
    }

    @Test
    fun fuzzyRejectsNonMatch() {
        assertNull(Fuzzy.score("xyz", "Calendar"))
    }

    @Test
    fun fuzzyWordPrefixMatches() {
        assertNotNull(Fuzzy.score("pho", "Google Photos"))
    }

    @Test
    fun favoritesPinnedAndFoldersCollapsedByDefault() {
        val apps = listOf(app("Banana"), app("Apple"), app("Cherry"), app("Date"))
        val folder = Folder(name = "Fruit", members = listOf(apps[3].component))
        val flat = HomeListBuilder.build(
            apps = apps,
            favorites = listOf(apps[1].component),
            hidden = emptySet(),
            folders = listOf(folder),
            launchCounts = emptyMap(),
            sortMode = SortMode.ALPHABETICAL,
            pinnedFavorites = true,
            expandedFolders = emptySet(),
        )
        val labels = flat.filterIsInstance<FlatItem.AppRow>().map { it.entry.label }
        assertEquals(listOf("Apple", "Banana", "Cherry"), labels)
        assertTrue(flat.any { it is FlatItem.FolderRow })
        // Apple is in the favorites section, before Banana.
        assertTrue(labels.indexOf("Apple") < labels.indexOf("Banana"))
    }

    @Test
    fun expandedFolderShowsMembersIndented() {
        val apps = listOf(app("Banana"), app("Date"))
        val folder = Folder(id = "f1", name = "Fruit", members = listOf(apps[1].component))
        val flat = HomeListBuilder.build(
            apps, emptyList(), emptySet(), listOf(folder), emptyMap(),
            SortMode.ALPHABETICAL, pinnedFavorites = true, expandedFolders = setOf("f1"),
        )
        val member = flat.filterIsInstance<FlatItem.AppRow>().single { it.entry.label == "Date" }
        assertEquals("f1", member.inFolder)
    }

    @Test
    fun hiddenAppsExcluded() {
        val apps = listOf(app("Banana"), app("Apple"))
        val flat = HomeListBuilder.build(
            apps, emptyList(), setOf(apps[0].component), emptyList(), emptyMap(),
            SortMode.ALPHABETICAL, true, emptySet(),
        )
        val labels = flat.filterIsInstance<FlatItem.AppRow>().map { it.entry.label }
        assertEquals(listOf("Apple"), labels)
    }

    @Test
    fun letterIndexMapsFirstOccurrence() {
        val apps = listOf(app("Avocado"), app("Banana"), app("Blueberry"), app("Cherry"))
        val flat = HomeListBuilder.build(
            apps, emptyList(), emptySet(), emptyList(), emptyMap(),
            SortMode.ALPHABETICAL, true, emptySet(),
        )
        val idx = HomeListBuilder.letterIndex(flat)
        assertEquals(setOf('A', 'B', 'C'), idx.keys)
        // B index points at Banana row
        val bRow = flat[idx['B']!!] as FlatItem.AppRow
        assertEquals("Banana", bRow.entry.label)
    }

    @Test
    fun frequentSortOrdersByLaunchCount() {
        val apps = listOf(app("Apple"), app("Banana"), app("Cherry"))
        val counts = mapOf(apps[2].component to 9, apps[0].component to 3)
        val flat = HomeListBuilder.build(
            apps, emptyList(), emptySet(), emptyList(), counts,
            SortMode.FREQUENT, pinnedFavorites = false, expandedFolders = emptySet(),
        )
        val labels = flat.filterIsInstance<FlatItem.AppRow>().map { it.entry.label }
        assertEquals(listOf("Cherry", "Apple", "Banana"), labels)
    }
}
