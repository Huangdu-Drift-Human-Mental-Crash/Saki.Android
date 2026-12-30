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
    val query: SearchQuery,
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
    private var lastDispatchedQuery: SearchQuery? = null

    init {
        scope.launch {
            requests
                .debounce { request ->
                    if (request.immediate) 0L else debounceMs
                }
                .collectLatest { request ->
                    if (isCurrent(request.requestId)) {
                        onExecute(request)
                    }
                }
        }
    }

    fun submitTyping(query: SearchQuery): Long? {
        if (query == lastDispatchedQuery && query.text.isNotEmpty()) return null
        return submit(query, immediate = query.text.isEmpty())
    }

    fun submitImmediate(query: SearchQuery): Long = submit(query, immediate = true)

    fun clear(): Long = submitImmediate(SearchQuery(""))

    private fun submit(query: SearchQuery, immediate: Boolean): Long {
        lastDispatchedQuery = query
        val requestId = latestRequestId.incrementAndGet()
        requests.tryEmit(SearchRequest(query, immediate, requestId))
        return requestId
    }

    fun isCurrent(requestId: Long): Boolean = latestRequestId.get() == requestId
}
