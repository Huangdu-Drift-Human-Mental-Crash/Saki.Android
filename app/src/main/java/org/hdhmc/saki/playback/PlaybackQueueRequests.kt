package org.hdhmc.saki.playback

import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Job

internal class PlaybackQueueRequests {
    private val latest = AtomicLong()

    @Volatile
    var queueId = 0L
        private set

    fun begin(): Long = latest.incrementAndGet()

    fun isLatest(request: Long): Boolean = latest.get() == request

    fun commit(request: Long): Boolean {
        if (!isLatest(request)) return false
        queueId = request
        return true
    }

    fun invalidateCurrentQueue() {
        queueId = minOf(0L, queueId) - 1L
    }

    suspend fun awaitExpansion(expectedQueue: Long, expansion: () -> Job?): Boolean {
        while (queueId == expectedQueue) {
            val pending = expansion() ?: return true
            pending.join()
            if (pending === expansion()) return queueId == expectedQueue
        }
        return false
    }
}
