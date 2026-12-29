package org.hdhmc.saki.presentation.settings

import org.hdhmc.saki.data.repository.StreamCacheSnapshot
import org.hdhmc.saki.domain.model.ThemeMode
import org.hdhmc.saki.presentation.legacyNavigationBarScrim
import org.hdhmc.saki.presentation.resolveDarkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsPresentationTest {
    @Test
    fun `shared cache meter includes other servers but song counts and clear eligibility stay scoped`() {
        val mb = 1024L * 1024
        val snapshot = StreamCacheSnapshot(
            cachedSongIdsByServerAndQuality = mapOf(
                1L to mapOf("original" to setOf("a")),
                2L to mapOf("original" to setOf("b", "c")),
            ),
            bytesByServer = mapOf(1L to 300 * mb, 2L to 300 * mb),
        )
        val selected = snapshot.summary(1L)
        assertEquals(setOf("a"), selected.cachedSongIds)
        assertEquals(300 * mb, selected.bytes)
        assertEquals(600 * mb, selected.totalBytes)
        assertEquals(snapshot.summary(null).bytes, selected.totalBytes)
        assertTrue(isCacheOverLimit(selected.totalBytes, 512))
        assertEquals(1f, cacheUsageFraction(selected.totalBytes, 512), 0f)
        assertEquals(600f / 1024, cacheUsageFraction(selected.totalBytes, 1024), 0f)
        assertFalse(isCacheOverLimit(selected.totalBytes, 1024))
        assertEquals(0L, snapshot.summary(3L).bytes)
        assertEquals(selected.totalBytes, snapshot.summary(3L).totalBytes)
    }

    @Test
    fun `only legacy light navigation icon capable devices need a matching explicit scrim`() {
        for (api in 26..28) {
            val dark = ThemeMode.DARK.resolveDarkTheme(systemDark = false)
            val light = ThemeMode.LIGHT.resolveDarkTheme(systemDark = true)
            assertEquals(0xCC1B1B1B.toInt(), legacyNavigationBarScrim(api, dark))
            assertEquals(0xE6FFFFFF.toInt(), legacyNavigationBarScrim(api, light))
        }
        for (api in listOf(24, 25, 29, 35)) {
            assertNull(legacyNavigationBarScrim(api, darkTheme = true))
            assertNull(legacyNavigationBarScrim(api, darkTheme = false))
        }
    }

    @Test
    fun `cache warning follows the preview limit and compares exact bytes without overflow`() {
        val usage = 4096L * 1024 * 1024
        assertFalse(isCacheOverLimit(usage, 8192))
        assertFalse(isCacheOverLimit(usage, 4096))
        assertTrue(isCacheOverLimit(usage + 1, 4096))
        assertTrue(isCacheOverLimit(usage, 2048))
        assertFalse(isCacheOverLimit(0, 64))
    }

    @Test
    fun `language chips only append localized percentages for incomplete translations`() {
        assertEquals("System", languageChipLabel("System", null) { error("unexpected percentage") })
        assertEquals("中文", languageChipLabel("中文", 100) { error("unexpected percentage") })
        assertEquals("中文 (99%)", languageChipLabel("中文", 99) { "$it%" })
        assertEquals("中文 (0 %)", languageChipLabel("中文", 0) { "$it %" })
    }

    @Test
    fun `only the system theme follows system brightness`() {
        for (systemDark in listOf(false, true)) {
            assertEquals(systemDark, ThemeMode.SYSTEM.resolveDarkTheme(systemDark))
            assertFalse(ThemeMode.LIGHT.resolveDarkTheme(systemDark))
            assertTrue(ThemeMode.DARK.resolveDarkTheme(systemDark))
        }
    }
}
