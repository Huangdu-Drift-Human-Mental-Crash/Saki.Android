package org.hdhmc.saki.domain.repository

import org.hdhmc.saki.domain.model.BufferStrategy
import org.hdhmc.saki.domain.model.AlacDecoderMode
import org.hdhmc.saki.domain.model.PlaybackPreferences
import org.hdhmc.saki.domain.model.OriginalPlaybackFailureAction
import org.hdhmc.saki.domain.model.SoundBalancingMode
import org.hdhmc.saki.domain.model.StreamQuality
import kotlinx.coroutines.flow.Flow

data class SavedShuffleState(
    val seed: Long,
    val anchorIndex: Int,
    val queueIdentity: String? = null,
    val order: List<Int>? = null,
)

interface PlaybackPreferencesRepository {
    fun observePreferences(): Flow<PlaybackPreferences>

    suspend fun getPreferences(): PlaybackPreferences

    suspend fun updateStreamQuality(quality: StreamQuality)

    suspend fun updateDownloadQuality(quality: StreamQuality)

    suspend fun updateAdaptiveQuality(enabled: Boolean)

    suspend fun updateWifiStreamQuality(quality: StreamQuality)

    suspend fun updateMobileStreamQuality(quality: StreamQuality)

    suspend fun updateSoundBalancing(mode: SoundBalancingMode)

    suspend fun updateStreamCacheSizeMb(sizeMb: Int)

    suspend fun updateBluetoothLyrics(enabled: Boolean)

    suspend fun updateBluetoothLyricsOffsetMs(offsetMs: Int)

    suspend fun updateBufferStrategy(strategy: BufferStrategy)

    suspend fun updateCustomBufferSeconds(seconds: Int)

    suspend fun updateImageCacheSizeMb(sizeMb: Int)

    suspend fun updateAlacDecoderMode(mode: AlacDecoderMode)

    suspend fun updateOriginalPlaybackFailureAction(action: OriginalPlaybackFailureAction)

    suspend fun updateShuffleState(state: SavedShuffleState)

    suspend fun clearShuffleState()

    suspend fun getShuffleState(): SavedShuffleState?
}
