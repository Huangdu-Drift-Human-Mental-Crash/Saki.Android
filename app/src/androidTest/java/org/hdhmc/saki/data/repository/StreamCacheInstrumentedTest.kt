package org.hdhmc.saki.data.repository

import android.content.Context
import android.os.Bundle
import android.os.Looper
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.ContentMetadataMutations
import androidx.media3.datasource.cache.SimpleCache
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.system.measureNanoTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.hdhmc.saki.domain.model.StreamQuality
import org.hdhmc.saki.playback.ConfigurableLeastRecentlyUsedCacheEvictor
import org.hdhmc.saki.playback.buildForcedTranscodeStreamCacheKey
import org.hdhmc.saki.playback.buildStreamCacheKey
import org.hdhmc.saki.playback.buildStreamOffsetCacheKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@UnstableApi
@RunWith(AndroidJUnit4::class)
class StreamCacheInstrumentedTest {
    @Test
    fun coldQueueUsesOneBackgroundScanAndRefreshesAfterEviction() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context: Context = instrumentation.targetContext
        val dir = File(context.cacheDir, "cache-check-${UUID.randomUUID()}")
        val db = StandaloneDatabaseProvider(context)
        val quality = StreamQuality.KBPS_320
        val count = 500
        val keys = List(count) { buildStreamCacheKey(1L, "song-$it", quality) }
        val forced = buildForcedTranscodeStreamCacheKey(1L, "forced", quality, "mp3")
        val offset = buildStreamOffsetCacheKey(buildStreamCacheKey(1L, "partial", quality), 15)
        val evictor = ConfigurableLeastRecentlyUsedCacheEvictor(1_000_000L)
        val cache = SimpleCache(dir, evictor, db)
        try {
            (keys + forced + offset).forEach { key ->
                val hole = cache.startReadWrite(key, 0, 1)
                try {
                    val file = cache.startFile(key, 0, 1)
                    file.writeBytes(byteArrayOf(1))
                    cache.commitFile(file, 1)
                    cache.applyContentMetadataMutations(
                        key, ContentMetadataMutations.setContentLength(ContentMetadataMutations(), 1),
                    )
                } finally {
                    cache.releaseHoleSpan(hole)
                }
            }
            val scans = AtomicInteger()
            val snapshots = StreamCacheSnapshotStore(Dispatchers.IO) {
                assertNotSame(Looper.getMainLooper(), Looper.myLooper())
                scans.incrementAndGet()
                buildStreamCacheSnapshot(cache)
            }
            val coldNs = withContext(Dispatchers.Main) {
                measureNanoTime {
                    repeat(count) { index ->
                        val snapshot = snapshots.getOrLoad()
                        assertEquals(quality.storageKey, snapshot.findCachedQualityKey(1L, "song-$index", quality))
                    }
                }
            }
            assertEquals(1, scans.get())
            val snapshot = snapshots.getOrLoad()
            assertEquals(forced, snapshot.findCachedPlaybackVariantKey(1L, "forced", quality))
            assertNull(snapshot.findCachedQualityKey(1L, "forced", quality))
            assertNull(snapshot.findCachedQualityKey(1L, "partial", quality))
            assertNull(snapshot.findCachedQualityKey(2L, "song-0", quality))

            // Opt in to replay the old lookup path off the UI thread for timing comparisons.
            if (InstrumentationRegistry.getArguments().getString("compareScans") == "true") {
                val repeatedNs = withContext(Dispatchers.IO) {
                    measureNanoTime {
                        repeat(count) { index ->
                            val uncached = buildStreamCacheSnapshot(cache)
                            assertEquals(quality.storageKey, uncached.findCachedQualityKey(1L, "song-$index", quality))
                        }
                    }
                }
                instrumentation.sendStatus(0, Bundle().apply {
                    putString("stream", "keys=${cache.keys.size} lookups=$count repeatedNs=$repeatedNs " +
                        "coldNs=$coldNs scans=${scans.get()}\n")
                })
            }

            assertResizeWaitsWithoutHoldingEvictor(cache, evictor)
            assertEquals(10L, cache.cacheSpace)
            snapshots.refresh()
            assertEquals(10L, snapshots.getOrLoad().bytesByServer[1L])
            assertEquals(2, scans.get())
        } finally {
            cache.release()
            SimpleCache.delete(dir, db)
            db.close()
        }
    }

    private fun assertResizeWaitsWithoutHoldingEvictor(
        cache: SimpleCache,
        evictor: ConfigurableLeastRecentlyUsedCacheEvictor,
    ) {
        val resize = FutureTask { evictor.updateMaxBytes(10L) }
        synchronized(cache) {
            // Simulate SimpleCache inside startFile, about to enter the evictor. A reversed
            // lock order would prevent the probe from entering until the cache is released.
            val worker = thread { resize.run() }
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (worker.state != Thread.State.BLOCKED && !resize.isDone && System.nanoTime() < deadline) {
                Thread.sleep(1)
            }
            assertEquals(Thread.State.BLOCKED, worker.state)
            val probe = FutureTask { synchronized(evictor) { true } }
            thread { probe.run() }
            assertTrue(probe.get(5, TimeUnit.SECONDS))
        }
        assertTrue(resize.get(5, TimeUnit.SECONDS))
    }
}
