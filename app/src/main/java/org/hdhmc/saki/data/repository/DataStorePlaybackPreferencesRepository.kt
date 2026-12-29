package org.hdhmc.saki.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import org.hdhmc.saki.domain.model.BufferStrategy
import org.hdhmc.saki.domain.model.AlacDecoderMode
import org.hdhmc.saki.domain.model.DEFAULT_BLUETOOTH_LYRICS_OFFSET_MS
import org.hdhmc.saki.domain.model.DEFAULT_CUSTOM_BUFFER_SECONDS
import org.hdhmc.saki.domain.model.DEFAULT_IMAGE_CACHE_SIZE_MB
import org.hdhmc.saki.domain.model.DEFAULT_STREAM_CACHE_SIZE_MB
import org.hdhmc.saki.domain.model.normalizeCustomBufferSeconds
import org.hdhmc.saki.domain.model.MAX_IMAGE_CACHE_SIZE_MB
import org.hdhmc.saki.domain.model.MIN_IMAGE_CACHE_SIZE_MB
import org.hdhmc.saki.domain.model.IMAGE_CACHE_SIZE_STEP_MB
import org.hdhmc.saki.domain.model.PlaybackPreferences
import org.hdhmc.saki.domain.model.OriginalPlaybackFailureAction
import org.hdhmc.saki.domain.model.SoundBalancingMode
import org.hdhmc.saki.domain.model.StreamQuality
import org.hdhmc.saki.domain.model.normalizeBluetoothLyricsOffsetMs
import org.hdhmc.saki.domain.model.normalizeStreamCacheSizeMb
import org.hdhmc.saki.domain.repository.PlaybackPreferencesRepository
import org.hdhmc.saki.domain.repository.SavedShuffleState
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn

@Singleton
class DataStorePlaybackPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : PlaybackPreferencesRepository {

    private val preferences = dataStore.data
        .retryWhen { cause, attempt ->
            if (cause !is IOException) return@retryWhen false
            delay(100L shl attempt.coerceAtMost(5).toInt())
            true
        }
        .map { it.toPlaybackPreferences() }
        .stateIn(CoroutineScope(SupervisorJob() + Dispatchers.IO), SharingStarted.Eagerly, null)

    internal val currentPreferences: PlaybackPreferences? get() = preferences.value

    override fun observePreferences(): Flow<PlaybackPreferences> = preferences.filterNotNull()

    override suspend fun getPreferences(): PlaybackPreferences =
        dataStore.data
            .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
            .first()
            .toPlaybackPreferences()

    override suspend fun updateStreamQuality(quality: StreamQuality) {
        dataStore.edit { it[KEY_STREAM_QUALITY] = quality.storageKey }
    }

    override suspend fun updateDownloadQuality(quality: StreamQuality) {
        dataStore.edit { it[KEY_DOWNLOAD_QUALITY] = quality.storageKey }
    }

    override suspend fun updateAdaptiveQuality(enabled: Boolean) {
        dataStore.edit { it[KEY_ADAPTIVE_QUALITY] = enabled }
    }

    override suspend fun updateWifiStreamQuality(quality: StreamQuality) {
        dataStore.edit { it[KEY_WIFI_STREAM_QUALITY] = quality.storageKey }
    }

    override suspend fun updateMobileStreamQuality(quality: StreamQuality) {
        dataStore.edit { it[KEY_MOBILE_STREAM_QUALITY] = quality.storageKey }
    }

    override suspend fun updateSoundBalancing(mode: SoundBalancingMode) {
        dataStore.edit { it[KEY_SOUND_BALANCING_MODE] = mode.storageKey }
    }

    override suspend fun updateStreamCacheSizeMb(sizeMb: Int) {
        dataStore.edit { it[KEY_STREAM_CACHE_SIZE_MB] = normalizeStreamCacheSizeMb(sizeMb) }
    }

    override suspend fun updateBluetoothLyrics(enabled: Boolean) {
        dataStore.edit { it[KEY_BLUETOOTH_LYRICS] = enabled }
    }

    override suspend fun updateBluetoothLyricsOffsetMs(offsetMs: Int) {
        dataStore.edit {
            it[KEY_BLUETOOTH_LYRICS_OFFSET_MS] = normalizeBluetoothLyricsOffsetMs(offsetMs)
        }
    }

    override suspend fun updateBufferStrategy(strategy: BufferStrategy) {
        dataStore.edit { it[KEY_BUFFER_STRATEGY] = strategy.storageKey }
    }

    override suspend fun updateCustomBufferSeconds(seconds: Int) {
        dataStore.edit {
            it[KEY_CUSTOM_BUFFER_SECONDS] = normalizeCustomBufferSeconds(seconds)
        }
    }

    override suspend fun updateImageCacheSizeMb(sizeMb: Int) {
        dataStore.edit {
            it[KEY_IMAGE_CACHE_SIZE_MB] = normalizeImageCacheSizeMb(sizeMb)
        }
    }

    override suspend fun updateAlacDecoderMode(mode: AlacDecoderMode) {
        dataStore.edit { it[KEY_ALAC_DECODER_MODE] = mode.storageKey }
    }

    override suspend fun updateOriginalPlaybackFailureAction(action: OriginalPlaybackFailureAction) {
        dataStore.edit { it[KEY_ORIGINAL_PLAYBACK_FAILURE_ACTION] = action.storageKey }
    }

    override suspend fun updateShuffleState(state: SavedShuffleState) {
        dataStore.edit {
            it[KEY_SHUFFLE_SEED] = state.seed
            it[KEY_SHUFFLE_ANCHOR] = state.anchorIndex
            if (state.queueIdentity != null && state.order != null) {
                it[KEY_SHUFFLE_QUEUE] = state.queueIdentity
                it[KEY_SHUFFLE_ORDER] = state.order.joinToString(",")
            } else {
                it.remove(KEY_SHUFFLE_QUEUE)
                it.remove(KEY_SHUFFLE_ORDER)
            }
        }
    }

    override suspend fun clearShuffleState() {
        dataStore.edit {
            it.remove(KEY_SHUFFLE_SEED)
            it.remove(KEY_SHUFFLE_ANCHOR)
            it.remove(KEY_SHUFFLE_QUEUE)
            it.remove(KEY_SHUFFLE_ORDER)
        }
    }

    override suspend fun getShuffleState(): SavedShuffleState? {
        val prefs = dataStore.data
            .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
            .first()
        val seed = prefs[KEY_SHUFFLE_SEED] ?: return null
        val anchor = prefs[KEY_SHUFFLE_ANCHOR] ?: return null
        val order = prefs[KEY_SHUFFLE_ORDER]?.split(',')?.map { it.toIntOrNull() ?: return null }
        return SavedShuffleState(seed, anchor, prefs[KEY_SHUFFLE_QUEUE], order)
    }

    companion object {
        val KEY_STREAM_QUALITY = stringPreferencesKey("stream_quality")
        val KEY_DOWNLOAD_QUALITY = stringPreferencesKey("download_quality")
        val KEY_ADAPTIVE_QUALITY = booleanPreferencesKey("adaptive_quality_enabled")
        val KEY_WIFI_STREAM_QUALITY = stringPreferencesKey("wifi_stream_quality")
        val KEY_MOBILE_STREAM_QUALITY = stringPreferencesKey("mobile_stream_quality")
        val KEY_SOUND_BALANCING_MODE = stringPreferencesKey("sound_balancing_mode")
        val KEY_STREAM_CACHE_SIZE_MB = intPreferencesKey("stream_cache_size_mb")
        val KEY_BLUETOOTH_LYRICS = booleanPreferencesKey("bluetooth_lyrics_enabled")
        val KEY_BLUETOOTH_LYRICS_OFFSET_MS = intPreferencesKey("bluetooth_lyrics_offset_ms")
        val KEY_BUFFER_STRATEGY = stringPreferencesKey("buffer_strategy")
        val KEY_CUSTOM_BUFFER_SECONDS = intPreferencesKey("custom_buffer_seconds")
        val KEY_IMAGE_CACHE_SIZE_MB = intPreferencesKey("image_cache_size_mb")
        val KEY_ALAC_DECODER_MODE = stringPreferencesKey("alac_decoder_mode")
        val KEY_ORIGINAL_PLAYBACK_FAILURE_ACTION =
            stringPreferencesKey("original_playback_failure_action")
        val KEY_SHUFFLE_SEED = longPreferencesKey("shuffle_seed")
        val KEY_SHUFFLE_ANCHOR = intPreferencesKey("shuffle_anchor_index")
        val KEY_SHUFFLE_QUEUE = stringPreferencesKey("shuffle_queue_identity")
        val KEY_SHUFFLE_ORDER = stringPreferencesKey("shuffle_order")
    }
}

private fun Preferences.toPlaybackPreferences() = PlaybackPreferences(
    streamQuality = StreamQuality.fromStorageKey(
        this[DataStorePlaybackPreferencesRepository.KEY_STREAM_QUALITY],
    ),
    downloadQuality = StreamQuality.fromStorageKey(
        this[DataStorePlaybackPreferencesRepository.KEY_DOWNLOAD_QUALITY],
    ),
    adaptiveQualityEnabled = this[DataStorePlaybackPreferencesRepository.KEY_ADAPTIVE_QUALITY] ?: false,
    wifiStreamQuality = StreamQuality.fromStorageKey(
        this[DataStorePlaybackPreferencesRepository.KEY_WIFI_STREAM_QUALITY],
    ),
    mobileStreamQuality = StreamQuality.fromStorageKey(
        this[DataStorePlaybackPreferencesRepository.KEY_MOBILE_STREAM_QUALITY] ?: StreamQuality.KBPS_320.storageKey,
    ),
    soundBalancingMode = SoundBalancingMode.fromStorageKey(
        this[DataStorePlaybackPreferencesRepository.KEY_SOUND_BALANCING_MODE],
    ),
    streamCacheSizeMb = (this[DataStorePlaybackPreferencesRepository.KEY_STREAM_CACHE_SIZE_MB]
        ?: DEFAULT_STREAM_CACHE_SIZE_MB).let(::normalizeStreamCacheSizeMb),
    bluetoothLyricsEnabled = this[DataStorePlaybackPreferencesRepository.KEY_BLUETOOTH_LYRICS] ?: false,
    bluetoothLyricsOffsetMs = normalizeBluetoothLyricsOffsetMs(
        this[DataStorePlaybackPreferencesRepository.KEY_BLUETOOTH_LYRICS_OFFSET_MS]
            ?: DEFAULT_BLUETOOTH_LYRICS_OFFSET_MS,
    ),
    bufferStrategy = BufferStrategy.fromStorageKey(
        this[DataStorePlaybackPreferencesRepository.KEY_BUFFER_STRATEGY],
    ),
    customBufferSeconds = normalizeCustomBufferSeconds(
        this[DataStorePlaybackPreferencesRepository.KEY_CUSTOM_BUFFER_SECONDS]
            ?: DEFAULT_CUSTOM_BUFFER_SECONDS,
    ),
    imageCacheSizeMb = normalizeImageCacheSizeMb(
        this[DataStorePlaybackPreferencesRepository.KEY_IMAGE_CACHE_SIZE_MB]
            ?: DEFAULT_IMAGE_CACHE_SIZE_MB,
    ),
    alacDecoderMode = AlacDecoderMode.fromStorageKey(
        this[DataStorePlaybackPreferencesRepository.KEY_ALAC_DECODER_MODE],
    ),
    originalPlaybackFailureAction = OriginalPlaybackFailureAction.fromStorageKey(
        this[DataStorePlaybackPreferencesRepository.KEY_ORIGINAL_PLAYBACK_FAILURE_ACTION],
    ),
)

internal fun normalizeImageCacheSizeMb(sizeMb: Int): Int {
    val clamped = sizeMb.coerceIn(MIN_IMAGE_CACHE_SIZE_MB, MAX_IMAGE_CACHE_SIZE_MB)
    val stepsFromMin = ((clamped - MIN_IMAGE_CACHE_SIZE_MB) / IMAGE_CACHE_SIZE_STEP_MB.toDouble()).toInt()
    val lower = MIN_IMAGE_CACHE_SIZE_MB + (stepsFromMin * IMAGE_CACHE_SIZE_STEP_MB)
    val upper = (lower + IMAGE_CACHE_SIZE_STEP_MB).coerceAtMost(MAX_IMAGE_CACHE_SIZE_MB)
    return if (clamped - lower < upper - clamped) lower else upper
}
