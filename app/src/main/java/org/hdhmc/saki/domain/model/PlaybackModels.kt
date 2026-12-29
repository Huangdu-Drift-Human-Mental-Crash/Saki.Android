package org.hdhmc.saki.domain.model

enum class StreamQuality(
    val storageKey: String,
    val label: String,
    val maxBitRate: Int?,
    val format: String?,
    val preferOriginalDownload: Boolean,
) {
    ORIGINAL(
        storageKey = "original",
        label = "Original",
        maxBitRate = 0,
        format = "raw",
        preferOriginalDownload = true,
    ),
    KBPS_320(
        storageKey = "320",
        label = "320 kbps",
        maxBitRate = 320,
        format = null,
        preferOriginalDownload = false,
    ),
    KBPS_256(
        storageKey = "256",
        label = "256 kbps",
        maxBitRate = 256,
        format = null,
        preferOriginalDownload = false,
    ),
    KBPS_192(
        storageKey = "192",
        label = "192 kbps",
        maxBitRate = 192,
        format = null,
        preferOriginalDownload = false,
    ),
    KBPS_160(
        storageKey = "160",
        label = "160 kbps",
        maxBitRate = 160,
        format = null,
        preferOriginalDownload = false,
    ),
    KBPS_128(
        storageKey = "128",
        label = "128 kbps",
        maxBitRate = 128,
        format = null,
        preferOriginalDownload = false,
    ),
    KBPS_96(
        storageKey = "96",
        label = "96 kbps",
        maxBitRate = 96,
        format = null,
        preferOriginalDownload = false,
    ),
    ;

    companion object {
        fun fromStorageKey(storageKey: String?): StreamQuality {
            return entries.firstOrNull { quality ->
                quality.storageKey == storageKey
            } ?: ORIGINAL
        }
    }
}

const val DEFAULT_STREAM_CACHE_SIZE_MB = 2_048
const val MIN_STREAM_CACHE_SIZE_MB = 256
const val MAX_STREAM_CACHE_SIZE_MB = 32_768

private const val STREAM_CACHE_FINE_GRAIN_MAX_SIZE_MB = 8_192
private const val STREAM_CACHE_FINE_GRAIN_STEP_MB = 256
private const val STREAM_CACHE_COARSE_GRAIN_STEP_MB = 1_024

val STREAM_CACHE_SIZE_OPTIONS_MB: List<Int> = buildList {
    addAll(
        (MIN_STREAM_CACHE_SIZE_MB..STREAM_CACHE_FINE_GRAIN_MAX_SIZE_MB)
            .step(STREAM_CACHE_FINE_GRAIN_STEP_MB),
    )
    addAll(
        ((STREAM_CACHE_FINE_GRAIN_MAX_SIZE_MB + STREAM_CACHE_COARSE_GRAIN_STEP_MB)
            ..MAX_STREAM_CACHE_SIZE_MB)
            .step(STREAM_CACHE_COARSE_GRAIN_STEP_MB),
    )
}

fun normalizeStreamCacheSizeMb(sizeMb: Int): Int {
    val optionIndex = STREAM_CACHE_SIZE_OPTIONS_MB.binarySearch(sizeMb)
    if (optionIndex >= 0) return STREAM_CACHE_SIZE_OPTIONS_MB[optionIndex]

    val insertionIndex = -optionIndex - 1
    if (insertionIndex == 0) return STREAM_CACHE_SIZE_OPTIONS_MB.first()
    if (insertionIndex == STREAM_CACHE_SIZE_OPTIONS_MB.size) {
        return STREAM_CACHE_SIZE_OPTIONS_MB.last()
    }

    val lower = STREAM_CACHE_SIZE_OPTIONS_MB[insertionIndex - 1]
    val upper = STREAM_CACHE_SIZE_OPTIONS_MB[insertionIndex]
    return if (sizeMb - lower < upper - sizeMb) lower else upper
}

fun streamCacheSizeOptionIndex(sizeMb: Int): Int =
    STREAM_CACHE_SIZE_OPTIONS_MB.binarySearch(normalizeStreamCacheSizeMb(sizeMb))

fun streamCacheSizeMbAtOptionIndex(index: Int): Int =
    STREAM_CACHE_SIZE_OPTIONS_MB[index.coerceIn(0, STREAM_CACHE_SIZE_OPTIONS_MB.lastIndex)]

const val DEFAULT_IMAGE_CACHE_SIZE_MB = 128
const val MIN_IMAGE_CACHE_SIZE_MB = 64
const val MAX_IMAGE_CACHE_SIZE_MB = 1_024
const val IMAGE_CACHE_SIZE_STEP_MB = 64

enum class SoundBalancingMode(
    val storageKey: String,
    val label: String,
    val targetGainMb: Int?,
) {
    OFF(
        storageKey = "off",
        label = "Off",
        targetGainMb = null,
    ),
    LOW(
        storageKey = "low",
        label = "Low",
        targetGainMb = 150,
    ),
    MEDIUM(
        storageKey = "medium",
        label = "Medium",
        targetGainMb = 350,
    ),
    HIGH(
        storageKey = "high",
        label = "High",
        targetGainMb = 600,
    ),
    ;

    companion object {
        fun fromStorageKey(storageKey: String?): SoundBalancingMode {
            return entries.firstOrNull { mode ->
                mode.storageKey == storageKey
            } ?: OFF
        }
    }
}

enum class BufferStrategy(
    val storageKey: String,
    val label: String,
) {
    NORMAL("normal", "Normal"),
    CUSTOM("custom", "Custom"),
    ;

    companion object {
        fun fromStorageKey(storageKey: String?): BufferStrategy =
            entries.firstOrNull { it.storageKey == storageKey } ?: NORMAL
    }
}

enum class AlacDecoderMode(
    val storageKey: String,
) {
    AUTO("auto"),
    SYSTEM("system"),
    BUNDLED("bundled"),
    ;

    companion object {
        fun fromStorageKey(storageKey: String?): AlacDecoderMode =
            entries.firstOrNull { it.storageKey == storageKey } ?: AUTO
    }
}

enum class OriginalPlaybackFailureAction(
    val storageKey: String,
) {
    STOP("stop"),
    SKIP("skip"),
    AUTO_TRANSCODE("auto_transcode"),
    ;

    companion object {
        fun fromStorageKey(storageKey: String?): OriginalPlaybackFailureAction =
            entries.firstOrNull { it.storageKey == storageKey } ?: STOP
    }
}

const val DEFAULT_CUSTOM_BUFFER_SECONDS = 60
const val MIN_CUSTOM_BUFFER_SECONDS = 30
const val MAX_CUSTOM_BUFFER_SECONDS = 1800
const val CUSTOM_BUFFER_STEP_SECONDS = 30

const val DEFAULT_BLUETOOTH_LYRICS_OFFSET_MS = 0
const val MIN_BLUETOOTH_LYRICS_OFFSET_MS = 0
const val MAX_BLUETOOTH_LYRICS_OFFSET_MS = 2_000
const val BLUETOOTH_LYRICS_OFFSET_STEP_MS = 250

fun normalizeCustomBufferSeconds(seconds: Int): Int {
    val clamped = seconds.coerceIn(MIN_CUSTOM_BUFFER_SECONDS, MAX_CUSTOM_BUFFER_SECONDS)
    val stepsFromMin = ((clamped - MIN_CUSTOM_BUFFER_SECONDS).toFloat() / CUSTOM_BUFFER_STEP_SECONDS).toInt()
    val lower = MIN_CUSTOM_BUFFER_SECONDS + (stepsFromMin * CUSTOM_BUFFER_STEP_SECONDS)
    val upper = (lower + CUSTOM_BUFFER_STEP_SECONDS).coerceAtMost(MAX_CUSTOM_BUFFER_SECONDS)
    return if (clamped - lower < upper - clamped) lower else upper
}

fun normalizeBluetoothLyricsOffsetMs(offsetMs: Int): Int {
    val clamped = offsetMs.coerceIn(
        MIN_BLUETOOTH_LYRICS_OFFSET_MS,
        MAX_BLUETOOTH_LYRICS_OFFSET_MS,
    )
    val stepsFromMin =
        (clamped - MIN_BLUETOOTH_LYRICS_OFFSET_MS) / BLUETOOTH_LYRICS_OFFSET_STEP_MS
    val lower = MIN_BLUETOOTH_LYRICS_OFFSET_MS +
        (stepsFromMin * BLUETOOTH_LYRICS_OFFSET_STEP_MS)
    val upper = (lower + BLUETOOTH_LYRICS_OFFSET_STEP_MS)
        .coerceAtMost(MAX_BLUETOOTH_LYRICS_OFFSET_MS)
    return if (clamped - lower < upper - clamped) lower else upper
}

data class PlaybackPreferences(
    val streamQuality: StreamQuality = StreamQuality.ORIGINAL,
    val downloadQuality: StreamQuality = StreamQuality.ORIGINAL,
    val adaptiveQualityEnabled: Boolean = false,
    val wifiStreamQuality: StreamQuality = StreamQuality.ORIGINAL,
    val mobileStreamQuality: StreamQuality = StreamQuality.KBPS_320,
    val soundBalancingMode: SoundBalancingMode = SoundBalancingMode.OFF,
    val streamCacheSizeMb: Int = DEFAULT_STREAM_CACHE_SIZE_MB,
    val bluetoothLyricsEnabled: Boolean = false,
    val bluetoothLyricsOffsetMs: Int = DEFAULT_BLUETOOTH_LYRICS_OFFSET_MS,
    val bufferStrategy: BufferStrategy = BufferStrategy.NORMAL,
    val customBufferSeconds: Int = DEFAULT_CUSTOM_BUFFER_SECONDS,
    val imageCacheSizeMb: Int = DEFAULT_IMAGE_CACHE_SIZE_MB,
    val alacDecoderMode: AlacDecoderMode = AlacDecoderMode.AUTO,
    val originalPlaybackFailureAction: OriginalPlaybackFailureAction =
        OriginalPlaybackFailureAction.STOP,
) {
    val streamCacheSizeBytes: Long
        get() = streamCacheSizeMb.toLong() * 1024L * 1024L
}

enum class RepeatModeSetting {
    OFF,
    ONE,
    ALL,
    ;

    fun next(): RepeatModeSetting {
        return when (this) {
            OFF -> ALL
            ALL -> ONE
            ONE -> OFF
        }
    }
}

data class CachedSong(
    val cacheId: String,
    val serverId: Long,
    val songId: String,
    val title: String,
    val album: String?,
    val albumId: String?,
    val artist: String?,
    val artistId: String?,
    val coverArtId: String?,
    val coverArtPath: String?,
    val localPath: String,
    val durationSeconds: Int?,
    val track: Int?,
    val discNumber: Int?,
    val suffix: String?,
    val contentType: String?,
    val bitRateKbps: Int?,
    val sampleRate: Int?,
    val quality: StreamQuality,
    val fileSizeBytes: Long,
    val downloadedAt: Long,
)

data class DownloadRemovalTarget(val cacheId: String, val downloadedAt: Long) {
    constructor(song: CachedSong) : this(song.cacheId, song.downloadedAt)

    fun matches(song: CachedSong): Boolean = song.cacheId == cacheId && song.downloadedAt == downloadedAt
}

data class CacheStorageSummary(
    val downloadedSongCount: Int = 0,
    val downloadedBytes: Long = 0,
    val streamCachedSongCount: Int = 0,
    val streamCacheBytes: Long = 0,
    val hasStreamingCache: Boolean = false,
    val imageCacheBytes: Long = 0,
    val totalStreamCacheBytes: Long = streamCacheBytes,
)

data class StreamCacheSummary(
    val cachedSongIds: Set<String> = emptySet(),
    val bytes: Long = 0,
    val totalBytes: Long = bytes,
)

data class StreamCacheProgress(
    val cachedPrefixBytes: Long,
    val contentLengthBytes: Long,
)

data class CollectionStreamCacheEstimate(
    val quality: StreamQuality,
    val songCount: Int,
    val alreadyCachedSongCount: Int,
    val unknownSizeSongCount: Int,
    val estimatedCollectionBytes: Long,
    val estimatedAdditionalBytes: Long,
    val currentCacheBytes: Long,
    val cacheLimitBytes: Long,
) {
    val estimatedEvictionBytes: Long
        get() = (currentCacheBytes + estimatedAdditionalBytes - cacheLimitBytes).coerceAtLeast(0L)

    val exceedsCacheLimit: Boolean
        get() = estimatedCollectionBytes > cacheLimitBytes
}

enum class CollectionStreamCacheTaskStatus {
    RUNNING,
    COMPLETED,
    CANCELLED,
    FAILED,
}

data class CollectionStreamCacheTask(
    val sourceKey: String,
    val title: String,
    val quality: StreamQuality,
    val totalSongCount: Int,
    val processedSongCount: Int = 0,
    val cachedSongCount: Int = 0,
    val failedSongCount: Int = 0,
    val currentSongTitle: String? = null,
    val cachedBytes: Long = 0L,
    val estimatedAdditionalBytes: Long = 0L,
    val status: CollectionStreamCacheTaskStatus = CollectionStreamCacheTaskStatus.RUNNING,
) {
    val progress: Float
        get() = if (totalSongCount <= 0) 1f else {
            processedSongCount.toFloat().div(totalSongCount).coerceIn(0f, 1f)
        }
}

data class PlaybackQueueItem(
    val mediaId: String,
    val songId: String,
    val title: String,
    val artist: String?,
    val artistId: String?,
    val artists: List<ArtistRef> = emptyList(),
    val album: String?,
    val albumId: String?,
    val artworkUri: String?,
    val serverId: Long?,
    val coverArtId: String?,
    val coverArtPath: String?,
    val localPath: String?,
    val qualityLabel: String,
    val isCached: Boolean,
    val suffix: String? = null,
    val bitRateKbps: Int? = null,
    val sourceBitRateKbps: Int? = null,
    val requestedMaxBitRateKbps: Int? = null,
    val sampleRate: Int? = null,
    val contentType: String? = null,
)

data class PlaybackRuntimeInfo(
    val sampleMimeType: String? = null,
    val containerMimeType: String? = null,
    val codecs: String? = null,
    val averageBitrate: Int? = null,
    val peakBitrate: Int? = null,
    val sampleRate: Int? = null,
    val channelCount: Int? = null,
    val language: String? = null,
)

data class AutomaticPlaybackTranscode(
    val formatLabel: String,
    val maxBitRateKbps: Int?,
)

data class PlaybackProgressState(
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val bufferedPositionMs: Long = 0,
)

data class QueueRevision(val generation: Long, val size: Int, val libraryStart: Int? = null)

data class QueueOccurrence(val revision: QueueRevision, val playerIndex: Int)

data class PlaybackSessionState(
    val isConnected: Boolean = false,
    val isPlaying: Boolean = false,
    val showPauseButton: Boolean = isPlaying,
    val awaitingLibraryContinuation: Boolean = false,
    val currentItem: PlaybackQueueItem? = null,
    val currentIndex: Int = -1,
    val queue: List<PlaybackQueueItem> = emptyList(),
    val queueRevision: QueueRevision = QueueRevision(0L, queue.size),
    val shuffleOrder: List<Int>? = null,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val bufferedPositionMs: Long = 0,
    val isStreamCached: Boolean = false,
    val repeatMode: RepeatModeSetting = RepeatModeSetting.OFF,
    val shuffleEnabled: Boolean = false,
    val preferences: PlaybackPreferences = PlaybackPreferences(),
    val runtimeInfo: PlaybackRuntimeInfo? = null,
    val automaticTranscode: AutomaticPlaybackTranscode? = null,
    val failure: PlaybackFailure? = null,
) {
    fun queueOccurrence(displayIndex: Int): QueueOccurrence = QueueOccurrence(
        queueRevision,
        if (shuffleOrder == null) displayIndex else shuffleOrder.getOrNull(displayIndex) ?: -1,
    )
}
