package org.hdhmc.saki.data.repository

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class StreamCacheSnapshotStoreTest {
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
