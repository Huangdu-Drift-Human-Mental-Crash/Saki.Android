package org.hdhmc.saki.data.repository

import java.util.TreeMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class LibraryOrderWrites {
    private val mutex = Mutex()
    private val revisions = mutableMapOf<Long, TreeMap<Int, Long>>()

    suspend fun write(
        serverId: Long,
        revision: Long,
        start: Int = 0,
        endExclusive: Int = Int.MAX_VALUE,
        persist: suspend () -> Unit,
    ) = mutex.withLock {
        val ranges = revisions.getOrPut(serverId) { TreeMap<Int, Long>().apply { put(0, Long.MIN_VALUE) } }
        val affected = ranges.subMap(start, endExclusive)
        if (checkNotNull(ranges.floorEntry(start)).value > revision || affected.values.any { it > revision }) {
            return@withLock
        }
        persist()
        val following = checkNotNull(ranges.floorEntry(endExclusive)).value
        affected.clear()
        if (ranges.lowerEntry(start)?.value != revision) ranges[start] = revision
        if (endExclusive < Int.MAX_VALUE && following != revision) ranges[endExclusive] = following
    }
}
