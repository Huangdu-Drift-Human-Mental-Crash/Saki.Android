package org.hdhmc.saki.presentation

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Main-thread owner of queue starts. Already playing media and deferred expansion live in the service/manager. */
internal class PlaybackRequests(private val scope: CoroutineScope) {
    private var pending: Job? = null

    fun start(block: suspend CoroutineScope.() -> Unit) {
        cancel()
        val job = scope.launch(start = CoroutineStart.LAZY, block = block)
        pending = job
        job.start()
    }

    fun restore(block: suspend CoroutineScope.() -> Unit) {
        if (pending?.isActive != true) start(block)
    }

    fun cancel() {
        pending?.cancel()
        pending = null
    }
}
