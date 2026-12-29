package org.hdhmc.saki.data.repository

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.ContentMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.hdhmc.saki.domain.model.StreamCacheSummary
import org.hdhmc.saki.domain.model.StreamQuality
import org.hdhmc.saki.playback.STREAM_CACHE_EOF_LENGTH_METADATA_KEY
import org.hdhmc.saki.playback.isOfflinePlayableForcedTranscode
import org.hdhmc.saki.playback.parseStreamCacheKey

/** Readers never wait on a scan. Queue preparation can suspend for the first complete index. */
internal class StreamCacheSnapshotStore(
    private val ioDispatcher: CoroutineDispatcher,
    private val scan: () -> StreamCacheSnapshot,
) {
    private val mutex = Mutex()
    private val version = MutableStateFlow(0L)
    val versions = version.asStateFlow()

    @Volatile
    var current: StreamCacheSnapshot? = null
        private set

    suspend fun getOrLoad(): StreamCacheSnapshot =
        current ?: mutex.withLock { current ?: load(forceEmit = false) }

    suspend fun refresh(forceEmit: Boolean = false) {
        mutex.withLock { load(forceEmit) }
    }

    private suspend fun load(forceEmit: Boolean): StreamCacheSnapshot = withContext(ioDispatcher) {
        val snapshot = scan()
        currentCoroutineContext().ensureActive()
        if (forceEmit || snapshot != current) {
            current = snapshot
            version.value += 1
        }
        snapshot
    }
}

internal class StreamCacheSnapshotScheduler(
    scope: CoroutineScope,
    store: StreamCacheSnapshotStore,
    sizes: Flow<Long>,
    resize: (Long) -> Boolean,
) {
    private val requests = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            var initialized = false
            sizes.distinctUntilChanged().collectLatest { size ->
                val evicted = resize(size)
                val refresh = initialized || evicted
                initialized = true
                if (refresh) retryScan { store.refresh(forceEmit = true) }
            }
        }
        scope.launch {
            delay(INITIAL_DELAY_MS)
            retryScan { store.getOrLoad() }
            while (isActive) {
                delay(REFRESH_INTERVAL_MS)
                retryScan { store.refresh() }
            }
        }
        scope.launch {
            requests.receiveAsFlow().collectLatest {
                delay(REQUEST_DEBOUNCE_MS)
                retryScan { store.refresh() }
            }
        }
    }

    fun requestRefresh() {
        requests.trySend(Unit)
    }

    private suspend fun retryScan(scan: suspend () -> Unit) {
        var backoff = 1_000L
        while (currentCoroutineContext().isActive) {
            try {
                scan()
                return
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                delay(backoff)
                backoff = (backoff * 2).coerceAtMost(REFRESH_INTERVAL_MS)
            }
        }
    }

    private companion object {
        const val INITIAL_DELAY_MS = 5_000L
        const val REQUEST_DEBOUNCE_MS = 250L
        const val REFRESH_INTERVAL_MS = 30_000L
    }
}

internal data class StreamCacheSnapshot(
    val cachedSongIdsByServerAndQuality: Map<Long, Map<String, Set<String>>> = emptyMap(),
    val playbackVariantKeysByServerAndQuality: Map<Long, Map<String, Map<String, String>>> = emptyMap(),
    val bytesByServer: Map<Long, Long> = emptyMap(),
    val totalBytes: Long = bytesByServer.values.sum(),
) {
    fun summary(serverId: Long?, quality: StreamQuality? = null): StreamCacheSummary {
        fun songIds(id: Long) = combinedStreamCachedSongIds(
            normalByQuality = cachedSongIdsByServerAndQuality[id].orEmpty(),
            variantsByQuality = playbackVariantKeysByServerAndQuality[id].orEmpty(),
            quality = if (serverId == null) null else quality,
        )
        val cachedSongIds = if (serverId == null) {
            val servers = cachedSongIdsByServerAndQuality.keys + playbackVariantKeysByServerAndQuality.keys
            servers.flatMapTo(mutableSetOf(), ::songIds)
        } else {
            songIds(serverId)
        }
        return StreamCacheSummary(
            cachedSongIds = cachedSongIds,
            bytes = if (serverId == null) totalBytes else bytesByServer[serverId] ?: 0L,
            totalBytes = totalBytes,
        )
    }

    fun findCachedQualityKey(serverId: Long, songId: String, preferredQuality: StreamQuality): String? {
        val byQuality = cachedSongIdsByServerAndQuality[serverId] ?: return null
        // Exact match first
        if (byQuality[preferredQuality.storageKey]?.contains(songId) == true) {
            return preferredQuality.storageKey
        }
        // Only consider equal or higher qualities (ORIGINAL is highest, then by maxBitRate desc)
        val preferredIndex = StreamQuality.entries.indexOf(preferredQuality)
        for (i in 0..preferredIndex) {
            val key = StreamQuality.entries[i].storageKey
            if (byQuality[key]?.contains(songId) == true) return key
        }
        return null
    }

    fun findCachedPlaybackVariantKey(
        serverId: Long,
        songId: String,
        preferredQuality: StreamQuality,
    ): String? {
        val byQuality = playbackVariantKeysByServerAndQuality[serverId]
            ?: return null
        val preferredIndex = StreamQuality.entries.indexOf(preferredQuality)
        for (index in 0..preferredIndex) {
            byQuality[StreamQuality.entries[index].storageKey]?.get(songId)?.let { return it }
        }
        return null
    }
}

@UnstableApi
internal fun buildStreamCacheSnapshot(streamCache: Cache): StreamCacheSnapshot {
    val cachedSongIdsByServerAndQuality = mutableMapOf<Long, MutableMap<String, MutableSet<String>>>()
    val playbackVariantKeysByServerAndQuality =
        mutableMapOf<Long, MutableMap<String, MutableMap<String, String>>>()
    val bytesByServer = mutableMapOf<Long, Long>()

    streamCache.keys.forEach { key ->
        val parsed = parseStreamCacheKey(key) ?: return@forEach
        val cachedBytes = streamCache.getCachedSpans(key).sumOf { span -> span.length }
        bytesByServer[parsed.serverId] = (bytesByServer[parsed.serverId] ?: 0L) + cachedBytes

        val completeLength = completeStreamLength(streamCache.getContentMetadata(key))
        val isFullyCached = completeLength != null && streamCache.isCached(key, 0L, completeLength)
        if (isFullyCached) {
            when {
                parsed.variantKey == null && parsed.streamOffsetSeconds == null -> {
                    cachedSongIdsByServerAndQuality
                        .getOrPut(parsed.serverId) { mutableMapOf() }
                        .getOrPut(parsed.qualityKey) { mutableSetOf() }
                        .add(parsed.songId)
                }
                parsed.isOfflinePlayableForcedTranscode() -> {
                    playbackVariantKeysByServerAndQuality
                        .getOrPut(parsed.serverId) { mutableMapOf() }
                        .getOrPut(parsed.qualityKey) { mutableMapOf() }
                        .putIfAbsent(parsed.songId, key)
                }
            }
        }
    }

    return StreamCacheSnapshot(
        cachedSongIdsByServerAndQuality = cachedSongIdsByServerAndQuality.mapValues { (_, byQuality) ->
            byQuality.mapValues { (_, ids) -> ids.toSet() }
        },
        playbackVariantKeysByServerAndQuality = playbackVariantKeysByServerAndQuality.mapValues { (_, byQuality) ->
            byQuality.mapValues { (_, keysBySong) -> keysBySong.toMap() }
        },
        bytesByServer = bytesByServer.toMap(),
        totalBytes = streamCache.cacheSpace,
    )
}

@UnstableApi
internal fun completeStreamLength(metadata: ContentMetadata): Long? {
    val contentLength = ContentMetadata.getContentLength(metadata)
        .takeIf { length -> length != C.LENGTH_UNSET.toLong() && length > 0L }
    return contentLength ?: metadata.get(STREAM_CACHE_EOF_LENGTH_METADATA_KEY, C.LENGTH_UNSET.toLong())
        .takeIf { length -> length != C.LENGTH_UNSET.toLong() && length > 0L }
}
