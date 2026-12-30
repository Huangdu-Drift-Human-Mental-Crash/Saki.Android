package org.hdhmc.saki.presentation.settings

import org.hdhmc.saki.domain.model.STREAM_CACHE_SIZE_OPTIONS_MB
import org.hdhmc.saki.domain.model.normalizeStreamCacheSizeMb
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.abs

class SettingsScreenSliderTest {
    @Test
    fun eightCachePresetsRoundTripThroughTheSliderAndPreferenceStore() {
        assertEquals(listOf(256, 512, 1024, 2048, 4096, 8192, 16384, 32768), streamCachePresetsMb)
        streamCachePresetsMb.forEachIndexed { index, size ->
            assertEquals(index, streamCachePresetIndex(size))
            assertEquals(size, normalizeStreamCacheSizeMb(size))
        }
        assertEquals(
            listOf("256 MB", "512 MB", "1 GB", "2 GB", "4 GB", "8 GB", "16 GB", "32 GB"),
            streamCachePresetsMb.map(::formatCacheLimit),
        )
    }

    @Test
    fun legacyLimitsKeepTheirExactCapacityButUseTheNearestThumbPosition() {
        for (stored in STREAM_CACHE_SIZE_OPTIONS_MB) {
            val nearest = streamCachePresetsMb[streamCachePresetIndex(stored)]
            assertEquals(streamCachePresetsMb.minOf { abs(it - stored) }, abs(nearest - stored))
            assertEquals(stored, normalizeStreamCacheSizeMb(stored))
        }
        assertEquals("1792 MB", formatCacheLimit(1792))
        assertEquals(2048, streamCachePresetsMb[streamCachePresetIndex(1792)])
        assertEquals(512, streamCachePresetsMb[streamCachePresetIndex(768)])
        assertEquals(0, streamCachePresetIndex(Int.MIN_VALUE))
        assertEquals(7, streamCachePresetIndex(Int.MAX_VALUE))
    }

    @Test
    fun slidersSnapToStepsFromTheirMinimumAndClampAtBothEnds() {
        assertEquals(3, streamCachePresetsMb.indices.snap(2.6f))
        assertEquals(0, streamCachePresetsMb.indices.snap(-1f))
        assertEquals(7, streamCachePresetsMb.indices.snap(8f))
        val pages = 250..3000 step 250
        assertEquals(250, pages.snap(0f))
        assertEquals(500, pages.snap(499.9f))
        assertEquals(3000, pages.snap(3500f))
        assertEquals(128, (64..1024 step 64).snap(101f))
        assertEquals(60, (30..1800 step 30).snap(51f))
        assertEquals(250, (0..2000 step 250).snap(249.9f))
    }
}
