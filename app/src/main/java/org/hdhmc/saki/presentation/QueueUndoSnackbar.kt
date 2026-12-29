package org.hdhmc.saki.presentation

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.hdhmc.saki.domain.repository.QueueRemoval

internal class QueueUndoSnackbar(
    private val scope: CoroutineScope,
    private val onUndo: (QueueRemoval) -> Unit,
) {
    private val current = MutableStateFlow<SnackbarAction.Undo?>(null)
    private var expiration: Job? = null
    val pending = current.asStateFlow()

    fun offer(removal: QueueRemoval?) {
        if (removal == null) return
        expiration?.cancel()
        expiration = null
        current.value = SnackbarAction.Undo(removal)
    }

    fun shown(action: SnackbarAction.Undo, timeoutMs: Long) {
        if (action !== current.value || expiration != null) return
        expiration = scope.launch {
            delay(timeoutMs)
            finish(action, perform = false)
        }
    }

    fun finish(action: SnackbarAction.Undo, perform: Boolean) {
        if (!current.compareAndSet(action, null)) return
        expiration?.cancel()
        expiration = null
        if (perform) onUndo(action.removal)
    }

    suspend fun awaitIdle() {
        current.first { it == null }
    }
}
