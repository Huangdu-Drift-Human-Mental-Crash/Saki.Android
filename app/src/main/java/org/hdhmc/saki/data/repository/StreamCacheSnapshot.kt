package org.hdhmc.saki.data.repository

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.ContentMetadata
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
        if (forceEmit || snapshot != current) {
            current = snapshot
            version.value += 1
        }
        snapshot
    }
}

internal data class StreamCacheSnapshot(
    val cachedSongIdsByServerAndQuality: Map<Long, Map<String, Set<String>>> = emptyMap(),
    val playbackVariantKeysByServerAndQuality: Map<Long, Map<String, Map<String, String>>> = emptyMap(),
    val bytesByServer: Map<Long, Long> = emptyMap(),
) {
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
    )
}

@UnstableApi
internal fun completeStreamLength(metadata: ContentMetadata): Long? {
    val contentLength = ContentMetadata.getContentLength(metadata)
        .takeIf { length -> length != C.LENGTH_UNSET.toLong() && length > 0L }
    return contentLength ?: metadata.get(STREAM_CACHE_EOF_LENGTH_METADATA_KEY, C.LENGTH_UNSET.toLong())
        .takeIf { length -> length != C.LENGTH_UNSET.toLong() && length > 0L }
}
