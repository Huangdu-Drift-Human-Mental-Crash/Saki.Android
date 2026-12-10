package org.hdhmc.saki.presentation

import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

internal data class SearchRequest(
    val query: String,
    val immediate: Boolean,
    val requestId: Long,
)

@OptIn(FlowPreview::class)
internal class BrowseSearchCoordinator(
    scope: CoroutineScope,
    debounceMs: Long = 350L,
    onExecute: suspend (SearchRequest) -> Unit,
) {
    private val latestRequestId = AtomicLong(0L)
    private val requests = MutableSharedFlow<SearchRequest>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private var lastDispatchedTrimmedQuery: String = ""

    init {
        scope.launch {
            requests
                .debounce { request ->
                    if (request.immediate || request.query.isBlank()) 0L else debounceMs
                }
                .collectLatest { request ->
                    if (isCurrent(request.requestId)) {
                        onExecute(request)
                    }
                }
        }
    }

    fun submitTyping(query: String): Long? {
        val trimmed = query.trim()
        if (trimmed == lastDispatchedTrimmedQuery && trimmed.isNotBlank()) {
            return null
        }
        lastDispatchedTrimmedQuery = trimmed
        val requestId = latestRequestId.incrementAndGet()
        requests.tryEmit(
            SearchRequest(
                query = trimmed,
                immediate = trimmed.isBlank(),
                requestId = requestId,
            ),
        )
        return requestId
    }

    fun submitImmediate(query: String): Long {
        val trimmed = query.trim()
        lastDispatchedTrimmedQuery = trimmed
        val requestId = latestRequestId.incrementAndGet()
        requests.tryEmit(
            SearchRequest(
                query = trimmed,
                immediate = true,
                requestId = requestId,
            ),
        )
        return requestId
    }

    fun clear(): Long {
        lastDispatchedTrimmedQuery = ""
        val requestId = latestRequestId.incrementAndGet()
        requests.tryEmit(
            SearchRequest(
                query = "",
                immediate = true,
                requestId = requestId,
            ),
        )
        return requestId
    }

    fun isCurrent(requestId: Long): Boolean = latestRequestId.get() == requestId
}
