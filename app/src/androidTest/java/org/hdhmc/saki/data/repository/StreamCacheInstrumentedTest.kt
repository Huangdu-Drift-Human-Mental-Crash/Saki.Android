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
import dagger.Lazy
import java.io.File
import java.io.IOException
import java.lang.reflect.Proxy
import java.util.UUID
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.system.measureNanoTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.hdhmc.saki.SakiApplication
import org.hdhmc.saki.data.remote.NetworkTypeProvider
import org.hdhmc.saki.domain.model.PlaybackPreferences
import org.hdhmc.saki.domain.model.StreamQuality
import org.hdhmc.saki.domain.repository.PlaybackPreferencesRepository
import org.hdhmc.saki.domain.repository.SubsonicRepository
import org.hdhmc.saki.playback.ConfigurableLeastRecentlyUsedCacheEvictor
import org.hdhmc.saki.playback.StreamCacheWriteCoordinator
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
    fun repositoryRecoversFailedPreferenceRefreshAndClearsDuringResize() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SakiApplication
        val dir = File(app.cacheDir, "cache-check-${UUID.randomUUID()}")
        val db = StandaloneDatabaseProvider(app)
        val evictor = ConfigurableLeastRecentlyUsedCacheEvictor(4_194_304L)
        val cache = SimpleCache(dir, evictor, db)
        val sizes = MutableStateFlow(PlaybackPreferences(streamCacheSizeMb = 4))
        val preferences = object : PlaybackPreferencesRepository by app.playbackPreferencesRepository {
            override fun observePreferences() = sizes
        }
        val server = Proxy.newProxyInstance(
            SubsonicRepository::class.java.classLoader, arrayOf(SubsonicRepository::class.java),
        ) { _, method, _ -> throw AssertionError(method.name) } as SubsonicRepository
        val failNext = AtomicBoolean(false)
        val failed = CompletableDeferred<Unit>()
        val scans = AtomicInteger()
        val repository = DefaultStreamCacheRepository(
            Lazy {
                scans.incrementAndGet()
                if (failNext.compareAndSet(true, false)) {
                    failed.complete(Unit)
                    throw IOException("transient snapshot failure")
                }
                cache
            },
            evictor, preferences, server, NetworkTypeProvider(app), app.endpointSelector, app.okHttpClient,
            StreamCacheWriteCoordinator(), Dispatchers.IO, app,
        )
        try {
            withTimeout(20_000) {
                sizes.subscriptionCount.first { it > 0 }
                val key = buildStreamCacheKey(1L, "track", StreamQuality.ORIGINAL)
                val length = 1_048_577L
                cache.writeResource(key, length)
                List(20) { async(Dispatchers.Default) { repository.ensureSnapshotReady() } }.awaitAll()
                assertEquals(1, scans.get())
                assertEquals(length, repository.getStreamCacheSummary().bytes)
                failNext.set(true)
                sizes.value = sizes.value.copy(streamCacheSizeMb = 1)
                failed.await()
                assertEquals(0L, cache.cacheSpace)
                assertEquals(length, repository.getStreamCacheSummary().bytes)
                repository.observeCacheVersion().first { it >= 2L }
                assertEquals(0L, repository.getStreamCacheSummary().bytes)
                cache.writeResource(buildStreamCacheKey(1L, "new", StreamQuality.ORIGINAL), 100L)
                cache.writeResource(buildStreamCacheKey(2L, "other", StreamQuality.ORIGINAL), 200L)
                repository.requestSnapshotRefresh()
                repository.observeCacheVersion().first { it >= 3L }
                val selected = repository.getStreamCacheSummary(1L)
                assertEquals(100L, selected.bytes)
                assertEquals(setOf("new"), selected.cachedSongIds)
                assertEquals(300L, selected.totalBytes)
                assertEquals(1, repository.clearStreamCache(1L))
                assertEquals(0L, repository.getStreamCacheSummary(1L).bytes)
                assertEquals(200L, repository.getStreamCacheSummary(1L).totalBytes)
                assertEquals(setOf("other"), repository.getStreamCacheSummary(2L).cachedSongIds)
                val clear = async(Dispatchers.Default) { repository.clearStreamCache(null) }
                sizes.value = sizes.value.copy(streamCacheSizeMb = 3)
                assertTrue(clear.await() >= 1)
                repository.observeCacheVersion().first { it >= 6L }
                assertEquals(0L, cache.cacheSpace)
                assertTrue(repository.getStreamCacheSummary().cachedSongIds.isEmpty())
            }
        } finally {
            repository.release()
            cache.release()
            SimpleCache.delete(dir, db)
            db.close()
        }
    }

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
            (keys + forced + offset).forEach { key -> cache.writeResource(key, 1L) }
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

    private fun SimpleCache.writeResource(key: String, length: Long) {
        val hole = startReadWrite(key, 0L, length)
        try {
            val file = startFile(key, 0L, length)
            file.writeBytes(ByteArray(length.toInt()))
            commitFile(file, length)
            applyContentMetadataMutations(
                key, ContentMetadataMutations.setContentLength(ContentMetadataMutations(), length),
            )
        } finally {
            releaseHoleSpan(hole)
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
