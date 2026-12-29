package org.hdhmc.saki.data.repository

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamCacheSnapshotStoreTest {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun backgroundRecoveryCoversColdPeriodicDebouncedAndResizeScans() = runTest {
        val sizes = MutableStateFlow(100L)
        val applied = mutableListOf<Long>()
        var attempts = 0
        var failures = 2
        val store = StreamCacheSnapshotStore(StandardTestDispatcher(testScheduler)) {
            attempts++
            if (failures > 0) {
                failures--
                error("temporary scan failure")
            }
            StreamCacheSnapshot(bytesByServer = mapOf(1L to sizes.value))
        }
        val scheduler = StreamCacheSnapshotScheduler(backgroundScope, store, sizes) { size ->
            applied += size
            false
        }
        advanceTimeBy(8_000L)
        assertNull(store.current)
        runCurrent()
        assertEquals(3, attempts)
        val first = store.current
        failures = 1
        advanceTimeBy(30_000L)
        runCurrent()
        assertSame(first, store.current)
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(5, attempts)
        failures = 1
        repeat(10) { scheduler.requestRefresh() }
        advanceTimeBy(1_250L)
        runCurrent()
        assertEquals(7, attempts)
        failures = 1
        sizes.value = 10L
        runCurrent()
        assertSame(first, store.current)
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(10L, store.current?.bytesByServer?.get(1L))
        failures = 1
        sizes.value = 5L
        runCurrent()
        sizes.value = 2L
        runCurrent()
        assertEquals(listOf(100L, 10L, 5L, 2L), applied)
        assertEquals(2L, store.current?.bytesByServer?.get(1L))
        assertEquals(3L, store.versions.value)
        advanceTimeBy(30_000L)
        runCurrent()
        assertEquals(12, attempts)
    }

    @Test
    fun cancelledScanDoesNotPublishAndReleasesWaitingReader() = runBlocking {
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val attempts = AtomicInteger()
        val store = StreamCacheSnapshotStore(Dispatchers.IO) {
            if (attempts.incrementAndGet() == 1) {
                started.countDown()
                assertTrue(finish.await(5, TimeUnit.SECONDS))
            }
            StreamCacheSnapshot(bytesByServer = mapOf(1L to attempts.get().toLong()))
        }
        val first = async(Dispatchers.Default) { store.getOrLoad() }
        assertTrue(started.await(5, TimeUnit.SECONDS))
        val reader = async(Dispatchers.Default) { store.getOrLoad() }
        first.cancel()
        finish.countDown()
        assertEquals(2L, reader.await().bytesByServer[1L])
        assertEquals(1L, store.versions.value)
    }

    @Test
    fun concurrentColdReadersShareEvenAnEmptySnapshot() = runBlocking {
        val scans = AtomicInteger()
        val store = StreamCacheSnapshotStore(Dispatchers.IO) {
            scans.incrementAndGet()
            StreamCacheSnapshot()
        }
        assertNull(store.current)
        val results = List(500) { async(Dispatchers.Default) { store.getOrLoad() } }.awaitAll()
        results.forEach { assertSame(store.current, it) }
        assertEquals(1, scans.get())
        assertEquals(1L, store.versions.value)
        store.refresh()
        assertEquals(1L, store.versions.value)
        store.refresh(forceEmit = true)
        assertEquals(2L, store.versions.value)
    }

    @Test
    fun failedInitialScanCanRetryAndFailedRefreshKeepsPublishedData() {
        var attempt = 0
        val data = StreamCacheSnapshot(bytesByServer = mapOf(1L to 123L))
        val store = StreamCacheSnapshotStore(Dispatchers.IO) {
            if (++attempt == 2) data else error("scan failed")
        }
        assertThrows(IllegalStateException::class.java) { runBlocking { store.getOrLoad() } }
        assertNull(store.current)
        assertSame(data, runBlocking { store.getOrLoad() })
        assertThrows(IllegalStateException::class.java) { runBlocking { store.refresh() } }
        assertSame(data, store.current)
        assertEquals(1L, store.versions.value)
    }
}
