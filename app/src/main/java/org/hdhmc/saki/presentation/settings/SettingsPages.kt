package org.hdhmc.saki.presentation.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.AlacDecoderMode
import org.hdhmc.saki.domain.model.AlbumListType
import org.hdhmc.saki.domain.model.BLUETOOTH_LYRICS_OFFSET_STEP_MS
import org.hdhmc.saki.domain.model.BufferStrategy
import org.hdhmc.saki.domain.model.CUSTOM_BUFFER_STEP_SECONDS
import org.hdhmc.saki.domain.model.DefaultBrowseTab
import org.hdhmc.saki.domain.model.MAX_BLUETOOTH_LYRICS_OFFSET_MS
import org.hdhmc.saki.domain.model.MAX_CUSTOM_BUFFER_SECONDS
import org.hdhmc.saki.domain.model.MAX_SONGS_PAGE_SIZE
import org.hdhmc.saki.domain.model.MIN_BLUETOOTH_LYRICS_OFFSET_MS
import org.hdhmc.saki.domain.model.MIN_CUSTOM_BUFFER_SECONDS
import org.hdhmc.saki.domain.model.MIN_SONGS_PAGE_SIZE
import org.hdhmc.saki.domain.model.OriginalPlaybackFailureAction
import org.hdhmc.saki.domain.model.SONGS_PAGE_SIZE_STEP
import org.hdhmc.saki.domain.model.SoundBalancingMode
import org.hdhmc.saki.domain.model.StreamQuality
import org.hdhmc.saki.presentation.SakiSettingsUiState
import org.hdhmc.saki.presentation.labelRes

@Composable
internal fun PlaybackSettings(
    uiState: SakiSettingsUiState,
    bottomOverlayPadding: Dp,
    onUpdateAdaptiveQuality: (Boolean) -> Unit,
    onUpdateStreamQuality: (StreamQuality) -> Unit,
    onUpdateWifiStreamQuality: (StreamQuality) -> Unit,
    onUpdateMobileStreamQuality: (StreamQuality) -> Unit,
    onUpdateDownloadQuality: (StreamQuality) -> Unit,
    onUpdateSoundBalancing: (SoundBalancingMode) -> Unit,
    onUpdateAlacDecoderMode: (AlacDecoderMode) -> Unit,
    onUpdateOriginalPlaybackFailureAction: (OriginalPlaybackFailureAction) -> Unit,
    onUpdateBufferStrategy: (BufferStrategy) -> Unit,
    onUpdateCustomBufferSeconds: (Int) -> Unit,
) {
    val prefs = uiState.playbackPreferences
    SettingsList(bottomOverlayPadding) {
        item {
            SettingsGroup {
                SettingsSwitch(R.string.settings_adaptive_quality, prefs.adaptiveQualityEnabled, onUpdateAdaptiveQuality)
                if (prefs.adaptiveQualityEnabled) {
                    QualityPicker(R.string.settings_wifi_quality, prefs.wifiStreamQuality, onUpdateWifiStreamQuality)
                    QualityPicker(R.string.settings_mobile_quality, prefs.mobileStreamQuality, onUpdateMobileStreamQuality)
                } else {
                    QualityPicker(R.string.settings_stream_quality_title, prefs.streamQuality, onUpdateStreamQuality)
                }
                QualityPicker(
                    R.string.settings_download_quality,
                    prefs.downloadQuality,
                    onUpdateDownloadQuality,
                    R.string.settings_download_quality_body,
                )
                SettingsPicker(
                    title = R.string.settings_sound_balancing_title,
                    selected = prefs.soundBalancingMode,
                    options = SoundBalancingMode.entries,
                    label = { stringResource(it.labelRes()) },
                    onSelect = onUpdateSoundBalancing,
                    description = R.string.settings_sound_balancing_body,
                )
            }
        }
        item {
            AdvancedSettings(R.string.settings_advanced_audio) {
                val decoderStatus = when (uiState.isSystemAlacDecoderSupported) {
                    true -> R.string.settings_alac_decoder_system_supported
                    false -> R.string.settings_alac_decoder_system_unsupported
                    null -> R.string.settings_alac_decoder_system_checking
                }
                SettingsPicker(
                    title = R.string.settings_alac_decoder_title,
                    selected = prefs.alacDecoderMode,
                    options = AlacDecoderMode.entries,
                    label = { mode ->
                        stringResource(
                            when (mode) {
                                AlacDecoderMode.AUTO -> R.string.settings_alac_decoder_auto
                                AlacDecoderMode.SYSTEM -> R.string.settings_alac_decoder_system
                                AlacDecoderMode.BUNDLED -> R.string.settings_alac_decoder_bundled
                            },
                        )
                    },
                    onSelect = onUpdateAlacDecoderMode,
                    supportingText = stringResource(decoderStatus),
                    description = decoderStatus,
                )
                SettingsPicker(
                    title = R.string.settings_original_playback_failure_title,
                    selected = prefs.originalPlaybackFailureAction,
                    options = OriginalPlaybackFailureAction.entries,
                    label = { stringResource(it.labelRes()) },
                    onSelect = onUpdateOriginalPlaybackFailureAction,
                    description = R.string.settings_original_playback_failure_body,
                )
                HorizontalDivider(Modifier.padding(horizontal = 18.dp))
                SettingsPicker(
                    title = R.string.settings_buffer_strategy_title,
                    selected = prefs.bufferStrategy,
                    options = BufferStrategy.entries,
                    label = { stringResource(it.labelRes()) },
                    onSelect = onUpdateBufferStrategy,
                    description = R.string.settings_buffer_strategy_body,
                )
                Column(
                    modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (prefs.bufferStrategy == BufferStrategy.CUSTOM) {
                        SettingsNote(stringResource(R.string.settings_buffer_strategy_custom_body))
                        SettingsSlider(
                            title = R.string.settings_buffer_duration,
                            value = prefs.customBufferSeconds,
                            range = MIN_CUSTOM_BUFFER_SECONDS..MAX_CUSTOM_BUFFER_SECONDS step CUSTOM_BUFFER_STEP_SECONDS,
                            format = { formatBufferDuration(it) },
                            onChange = onUpdateCustomBufferSeconds,
                        )
                    } else {
                        SettingsNote(stringResource(R.string.settings_buffer_strategy_normal_body))
                    }
                    SettingsNote(stringResource(R.string.settings_restart_required))
                }
            }
        }
    }
}

@Composable
private fun QualityPicker(
    @StringRes title: Int,
    selected: StreamQuality,
    onSelect: (StreamQuality) -> Unit,
    @StringRes description: Int = R.string.settings_stream_quality_body,
) {
    SettingsPicker(title, selected, StreamQuality.entries, { stringResource(it.labelRes()) }, onSelect, description)
}

@Composable
private fun formatBufferDuration(totalSeconds: Int): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return when {
        minutes == 0 -> stringResource(R.string.settings_seconds_short, seconds)
        seconds == 0 -> stringResource(R.string.settings_minutes_short, minutes)
        else -> stringResource(R.string.settings_minutes_seconds_short, minutes, seconds)
    }
}

@Composable
internal fun LibrarySettings(
    uiState: SakiSettingsUiState,
    bottomOverlayPadding: Dp,
    onUpdateDefaultBrowseTab: (DefaultBrowseTab) -> Unit,
    onUpdateDefaultAlbumFeed: (AlbumListType) -> Unit,
    onUpdateSongMetadata: () -> Unit,
    onUpdateSongsPageSize: (Int) -> Unit,
    onUpdateHideMergedArtists: (Boolean) -> Unit,
    onUpdateShowArtistListImages: (Boolean) -> Unit = {},
) {
    val prefs = uiState.appPreferences
    val server = uiState.servers.firstOrNull { it.id == uiState.selectedServerId }
    SettingsList(bottomOverlayPadding) {
        item {
            SettingsGroup {
                SettingsPicker(
                    title = R.string.settings_default_browse_title,
                    selected = prefs.defaultBrowseTab,
                    options = DefaultBrowseTab.entries,
                    label = { stringResource(it.labelRes()) },
                    onSelect = onUpdateDefaultBrowseTab,
                    description = R.string.settings_default_browse_body,
                )
                if (prefs.defaultBrowseTab == DefaultBrowseTab.ALBUMS) {
                    SettingsPicker(
                        title = R.string.settings_default_album_feed,
                        selected = prefs.defaultAlbumFeed,
                        options = AlbumListType.defaultBrowseFeeds,
                        label = { stringResource(it.labelRes()) },
                        onSelect = onUpdateDefaultAlbumFeed,
                    )
                }
                val coverage = uiState.artistImageCoverage
                val artistImagesDescription = if (coverage != null && coverage.totalCount > 0) {
                    stringResource(
                        R.string.settings_show_artist_list_images_stats,
                        coverage.withImageCount,
                        coverage.totalCount,
                    )
                } else {
                    stringResource(R.string.settings_show_artist_list_images_body)
                }
                SettingsSwitch(
                    title = R.string.settings_show_artist_list_images,
                    checked = prefs.showArtistListImages,
                    onChange = onUpdateShowArtistListImages,
                    descriptionText = artistImagesDescription,
                )
            }
        }
        item {
            val description = server?.let { stringResource(R.string.settings_song_metadata_body_server, it.name) }
                ?: stringResource(R.string.settings_song_metadata_body)
            SettingsSection(R.string.settings_song_metadata_title, description) {
                if (uiState.isSongMetadataSyncing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    SettingsNote(stringResource(R.string.settings_song_metadata_syncing, uiState.songMetadataSyncCount))
                }
                OutlinedButton(onClick = onUpdateSongMetadata, enabled = server != null && !uiState.isSongMetadataSyncing) {
                    Text(stringResource(R.string.settings_update_song_metadata))
                }
            }
        }
        item {
            AdvancedSettings(R.string.settings_advanced) {
                Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSlider(
                        title = R.string.settings_songs_page_size_title,
                        value = prefs.songsPageSize,
                        range = MIN_SONGS_PAGE_SIZE..MAX_SONGS_PAGE_SIZE step SONGS_PAGE_SIZE_STEP,
                        format = { stringResource(R.string.settings_songs_page_size_value, it) },
                        onChange = onUpdateSongsPageSize,
                    )
                    SettingsNote(stringResource(R.string.settings_songs_page_size_body))
                }
                SettingsSwitch(
                    title = R.string.settings_hide_merged_artists,
                    checked = prefs.hideMergedArtists,
                    onChange = onUpdateHideMergedArtists,
                    description = R.string.settings_hide_merged_artists_body,
                )
            }
        }
    }
}

@Composable
internal fun BackupSettings(
    uiState: SakiSettingsUiState,
    bottomOverlayPadding: Dp,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onUpdateBluetoothLyrics: (Boolean) -> Unit,
    onUpdateBluetoothLyricsOffsetMs: (Int) -> Unit,
) {
    val prefs = uiState.playbackPreferences
    SettingsList(bottomOverlayPadding) {
        item {
            SettingsSection(R.string.settings_backup_restore_title, stringResource(R.string.settings_backup_restore_body)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = onExport) {
                        Icon(Icons.Rounded.Upload, contentDescription = null)
                        Text(stringResource(R.string.settings_export), modifier = Modifier.padding(start = 8.dp))
                    }
                    OutlinedButton(onClick = onImport) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Text(stringResource(R.string.settings_import), modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
        item {
            SettingsGroup {
                SettingsHeading(R.string.settings_experimental_title, Modifier.padding(start = 18.dp, top = 18.dp))
                SettingsSwitch(
                    title = R.string.settings_bluetooth_lyrics_title,
                    checked = prefs.bluetoothLyricsEnabled,
                    onChange = onUpdateBluetoothLyrics,
                    description = R.string.settings_bluetooth_lyrics_body,
                )
                if (prefs.bluetoothLyricsEnabled) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsSlider(
                            title = R.string.settings_bluetooth_lyrics_offset_title,
                            value = prefs.bluetoothLyricsOffsetMs,
                            range = MIN_BLUETOOTH_LYRICS_OFFSET_MS..MAX_BLUETOOTH_LYRICS_OFFSET_MS step
                                BLUETOOTH_LYRICS_OFFSET_STEP_MS,
                            format = { offset ->
                                if (offset == 0) stringResource(R.string.settings_bluetooth_lyrics_offset_none)
                                else stringResource(R.string.settings_bluetooth_lyrics_offset_value, offset / 1_000f)
                            },
                            onChange = onUpdateBluetoothLyricsOffsetMs,
                        )
                        SettingsNote(stringResource(R.string.settings_bluetooth_lyrics_offset_body))
                    }
                }
            }
        }
    }
}
