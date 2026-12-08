package org.hdhmc.saki.presentation.library

import org.junit.Assert.assertEquals
import org.junit.Test

class BrowseFastScrollIndexTest {
    @Test
    fun artistSectionIndicesAccountForSingleShortcutsRow() {
        val indices = buildArtistSectionItemIndices(
            hasShortcuts = true,
            sectionArtistCounts = listOf(3, 1, 4),
        )

        assertEquals(mapOf(0 to 1, 1 to 5, 2 to 7), indices)
    }

    @Test
    fun artistSectionIndicesStartAtZeroWithoutShortcuts() {
        val indices = buildArtistSectionItemIndices(
            hasShortcuts = false,
            sectionArtistCounts = listOf(2, 5),
        )

        assertEquals(mapOf(0 to 0, 1 to 3), indices)
    }
}
