package org.hdhmc.saki.presentation.settings

import org.hdhmc.saki.domain.model.MAX_STREAM_CACHE_SIZE_MB
import org.hdhmc.saki.domain.model.MIN_STREAM_CACHE_SIZE_MB
import org.hdhmc.saki.domain.model.STREAM_CACHE_SIZE_OPTIONS_MB
import org.hdhmc.saki.domain.model.streamCacheSizeOptionIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsScreenSliderTest {
    @Test
    fun cacheLimitsDescribeCapacityRatherThanTheSliderIndex() {
        val index = streamCacheSizeOptionIndex(2048)
        val (capacity, _) = settleStreamCacheSliderSelection(index.toFloat())
        assertEquals(String.format("%.1f GB", 2.0), formatCacheLimit(capacity))
        assertEquals("512 MB", formatCacheLimit(512))
    }

    @Test
    fun settleStreamCacheSliderSelectionReturnsOptionIndexNotMegabytes() {
        val targetIndex = streamCacheSizeOptionIndex(2048)
        val (sizeMb, snappedIndex) = settleStreamCacheSliderSelection(targetIndex.toFloat())

        assertEquals(2048, sizeMb)
        assertEquals(targetIndex.toFloat(), snappedIndex, 0f)
        assertTrue(snappedIndex <= STREAM_CACHE_SIZE_OPTIONS_MB.lastIndex.toFloat())
    }

    @Test
    fun settleStreamCacheSliderSelectionHandlesMinFractionalAndMax() {
        val (minSizeMb, minIndex) = settleStreamCacheSliderSelection(0f)
        assertEquals(MIN_STREAM_CACHE_SIZE_MB, minSizeMb)
        assertEquals(0f, minIndex, 0f)

        val (roundedSizeMb, roundedIndex) = settleStreamCacheSliderSelection(2.6f)
        assertEquals(STREAM_CACHE_SIZE_OPTIONS_MB[3], roundedSizeMb)
        assertEquals(3f, roundedIndex, 0f)

        val lastIndex = STREAM_CACHE_SIZE_OPTIONS_MB.lastIndex
        val (maxSizeMb, maxIndex) = settleStreamCacheSliderSelection(lastIndex.toFloat())
        assertEquals(MAX_STREAM_CACHE_SIZE_MB, maxSizeMb)
        assertEquals(lastIndex.toFloat(), maxIndex, 0f)
    }
}
