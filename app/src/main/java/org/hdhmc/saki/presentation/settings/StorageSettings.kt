package org.hdhmc.saki.presentation.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.CacheStorageSummary
import org.hdhmc.saki.domain.model.CachedSong
import org.hdhmc.saki.domain.model.DownloadRemovalTarget
import org.hdhmc.saki.domain.model.IMAGE_CACHE_SIZE_STEP_MB
import org.hdhmc.saki.domain.model.MAX_IMAGE_CACHE_SIZE_MB
import org.hdhmc.saki.domain.model.MAX_STREAM_CACHE_SIZE_MB
import org.hdhmc.saki.domain.model.MIN_IMAGE_CACHE_SIZE_MB
import org.hdhmc.saki.domain.model.MIN_STREAM_CACHE_SIZE_MB
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.presentation.ConfirmationDialog
import org.hdhmc.saki.presentation.DownloadRemovalDialog
import org.hdhmc.saki.presentation.SakiSettingsUiState
import org.hdhmc.saki.presentation.labelRes
import org.hdhmc.saki.presentation.library.ArtworkCard
import org.hdhmc.saki.presentation.library.THUMBNAIL_COVER_ART_SIZE_PX
import org.hdhmc.saki.presentation.library.rememberArtworkModel
import org.hdhmc.saki.ui.theme.sakiCardContainerColor
import java.util.Locale
import kotlin.math.abs

private const val DOWNLOAD_PREVIEW_COUNT = 3
private const val BYTES_PER_MB = 1024L * 1024L

internal val streamCachePresetsMb = listOf(
    MIN_STREAM_CACHE_SIZE_MB, 512, 1_024, 2_048, 4_096, 8_192, 16_384, MAX_STREAM_CACHE_SIZE_MB,
)

internal fun streamCachePresetIndex(sizeMb: Int): Int =
    streamCachePresetsMb.indices.minBy { abs(streamCachePresetsMb[it].toLong() - sizeMb) }

internal fun formatCacheLimit(sizeMb: Int): String =
    if (sizeMb % 1024 == 0) "${sizeMb / 1024} GB" else "$sizeMb MB"

private enum class ScopedClear(
    @param:StringRes val action: Int,
    @param:StringRes val message: Int,
) {
    STREAMS(R.string.settings_clear_stream_cache, R.string.settings_confirm_stream_cache),
    DOWNLOADS(R.string.settings_clear_all, R.string.settings_confirm_clear_downloads),
}

@Composable
internal fun StorageSettings(
    uiState: SakiSettingsUiState,
    bottomOverlayPadding: Dp,
    onUpdateStreamCacheSizeMb: (Int) -> Unit,
    onClearStreamCache: (Long?) -> Unit,
    onUpdateImageCacheSizeMb: (Int) -> Unit,
    onClearImageCache: () -> Unit,
    onPlayCachedSong: (CachedSong) -> Unit,
    onPlayCachedQueue: (List<CachedSong>, Int) -> Unit,
    onDeleteCachedSong: (DownloadRemovalTarget) -> Unit,
    onClearCachedSongs: (Long?, Set<DownloadRemovalTarget>) -> Unit,
) {
    val summary = uiState.cacheStorageSummary
    if (summary == null) {
        SettingsList(bottomOverlayPadding) {
            item {
                SettingsSection(R.string.settings_storage_overview, stringResource(R.string.settings_storage_loading)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }
        return
    }
    val serverId = uiState.selectedServerId
    val server = uiState.servers.firstOrNull { it.id == serverId }
    val scope = if (serverId == null) {
        stringResource(R.string.settings_all_servers)
    } else {
        server?.name ?: stringResource(R.string.settings_active_server)
    }
    val downloads = remember(uiState.cachedSongs, serverId) {
        if (serverId == null) uiState.cachedSongs else uiState.cachedSongs.filter { it.serverId == serverId }
    }
    val downloadTargets = remember(downloads) { downloads.mapTo(mutableSetOf(), ::DownloadRemovalTarget) }
    val canExpand = downloads.size > DOWNLOAD_PREVIEW_COUNT
    var expanded by rememberSaveable(serverId, canExpand) { mutableStateOf(false) }
    var confirmation by remember(serverId, downloadTargets) { mutableStateOf<ScopedClear?>(null) }
    var clearingImages by remember(serverId) { mutableStateOf(false) }
    var removal by remember(serverId) { mutableStateOf<DownloadRemovalTarget?>(null) }
    removal?.let { target ->
        DownloadRemovalDialog(target, downloads, onDeleteCachedSong) { removal = null }
    }
    confirmation?.let { pending ->
        ConfirmationDialog(
            actionLabel = pending.action,
            message = stringResource(pending.message, scope),
            onConfirm = {
                confirmation = null
                when (pending) {
                    ScopedClear.STREAMS -> onClearStreamCache(serverId)
                    ScopedClear.DOWNLOADS -> onClearCachedSongs(serverId, downloadTargets)
                }
            },
            onDismiss = { confirmation = null },
        )
    }
    if (clearingImages) {
        ConfirmationDialog(
            actionLabel = R.string.settings_clear_cover_art_cache,
            message = stringResource(R.string.settings_confirm_cover_cache),
            onConfirm = {
                clearingImages = false
                onClearImageCache()
            },
            onDismiss = { clearingImages = false },
        )
    }
    SettingsList(bottomOverlayPadding) {
        item { StorageOverview(summary, scope) }
        item {
            StreamingCache(
                summary = summary,
                scope = scope,
                scopedBytes = if (serverId == null) summary.totalStreamCacheBytes else summary.streamCacheBytes,
                limitMb = uiState.playbackPreferences.streamCacheSizeMb,
                onChange = onUpdateStreamCacheSizeMb,
                onClear = { confirmation = ScopedClear.STREAMS },
            )
        }
        item {
            SettingsSection(R.string.settings_cover_art_cache_title, stringResource(R.string.settings_cover_art_cache_body)) {
                val limit = uiState.playbackPreferences.imageCacheSizeMb
                CacheUsage(summary.imageCacheBytes, limit)
                SettingsSlider(
                    title = R.string.settings_cache_size,
                    accessibilityLabel = R.string.settings_cover_art_cache_title,
                    value = limit,
                    range = MIN_IMAGE_CACHE_SIZE_MB..MAX_IMAGE_CACHE_SIZE_MB step IMAGE_CACHE_SIZE_STEP_MB,
                    format = { formatCacheLimit(it) },
                    onChange = onUpdateImageCacheSizeMb,
                )
                SettingsNote(stringResource(R.string.settings_restart_required))
                OutlinedButton(
                    enabled = summary.imageCacheBytes > 0L,
                    onClick = { clearingImages = true },
                ) {
                    Text(stringResource(R.string.settings_clear_cover_art_cache))
                }
            }
        }
        item {
            DownloadsHeader(
                summary = summary,
                scope = scope,
                count = downloads.size,
                expanded = expanded,
                onToggle = { expanded = !expanded },
                onPlayAll = { onPlayCachedQueue(downloads, 0) },
                onClear = { confirmation = ScopedClear.DOWNLOADS },
            )
        }
        itemsIndexed(
            items = if (expanded) downloads else downloads.take(DOWNLOAD_PREVIEW_COUNT),
            key = { _, song -> "download:${song.cacheId}" },
            contentType = { _, _ -> "download" },
        ) { index, song ->
            CachedSongRow(
                song = song,
                server = server ?: uiState.servers.firstOrNull { it.id == song.serverId },
                onPlay = { onPlayCachedSong(song) },
                onDelete = { removal = DownloadRemovalTarget(song) },
                onPlayFromHere = { onPlayCachedQueue(downloads, index) },
            )
        }
        if (expanded && canExpand) {
            item(key = "collapse-downloads") {
                TextButton(onClick = { expanded = false }) { Text(stringResource(R.string.library_show_less)) }
            }
        }
    }
}

@Composable
private fun StorageOverview(summary: CacheStorageSummary, scope: String) {
    val colors = MaterialTheme.colorScheme
    val segments = listOf(
        Triple(stringResource(R.string.settings_overview_streams), summary.totalStreamCacheBytes, colors.primary),
        Triple(stringResource(R.string.settings_overview_covers), summary.imageCacheBytes, colors.tertiary),
        Triple(stringResource(R.string.settings_overview_downloads, scope), summary.downloadedBytes, colors.secondary),
    )
    SettingsSection(R.string.settings_storage_overview) {
        Row(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(colors.surfaceVariant)) {
            segments.forEach { (_, bytes, color) ->
                if (bytes > 0L) Box(Modifier.weight(bytes.toFloat()).height(10.dp).background(color))
            }
        }
        segments.forEach { (label, bytes, color) ->
            Row(
                modifier = Modifier.semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(10.dp).background(color, CircleShape))
                Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(formatStorageSize(bytes), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun StreamingCache(
    summary: CacheStorageSummary,
    scope: String,
    scopedBytes: Long,
    limitMb: Int,
    onChange: (Int) -> Unit,
    onClear: () -> Unit,
) {
    SettingsSection(R.string.settings_streaming_cache_title, stringResource(R.string.settings_stream_cache_usage_scope)) {
        CacheUsage(summary.totalStreamCacheBytes, limitMb)
        val preset = streamCachePresetIndex(limitMb)
        SettingsSlider(
            title = R.string.settings_cache_preset,
            accessibilityLabel = R.string.settings_streaming_cache_title,
            value = preset,
            range = streamCachePresetsMb.indices,
            format = { formatCacheLimit(streamCachePresetsMb[it]) },
            onChange = { onChange(streamCachePresetsMb[it]) },
        )
        val nearest = streamCachePresetsMb[preset]
        if (nearest != limitMb) {
            TextButton(onClick = { onChange(nearest) }) {
                Text(stringResource(R.string.settings_apply_cache_preset, formatCacheLimit(limitMb), formatCacheLimit(nearest)))
            }
        }
        val count = summary.streamCachedSongCount
        SettingsNote(
            stringResource(
                R.string.settings_cache_scope,
                scope,
                pluralStringResource(R.plurals.settings_stream_cached_track_count, count, count),
                formatStorageSize(scopedBytes),
            ),
        )
        OutlinedButton(onClick = onClear, enabled = scopedBytes > 0L) {
            Text(stringResource(R.string.settings_clear_stream_cache_for, scope))
        }
    }
}

@Composable
private fun DownloadsHeader(
    summary: CacheStorageSummary,
    scope: String,
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    onPlayAll: () -> Unit,
    onClear: () -> Unit,
) {
    val description = stringResource(
        R.string.settings_cache_scope,
        scope,
        pluralStringResource(R.plurals.settings_download_count, summary.downloadedSongCount, summary.downloadedSongCount),
        formatStorageSize(summary.downloadedBytes),
    )
    SettingsSection(R.string.settings_downloads_title, description) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (count > 0) {
                OutlinedButton(onClick = onPlayAll) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Text(stringResource(R.string.settings_play_all), modifier = Modifier.padding(start = 8.dp))
                }
            }
            OutlinedButton(onClick = onClear, enabled = count > 0) {
                Text(stringResource(R.string.settings_clear_all))
            }
            if (count > DOWNLOAD_PREVIEW_COUNT) {
                TextButton(onClick = onToggle) {
                    Text(
                        if (expanded) stringResource(R.string.library_show_less)
                        else stringResource(R.string.library_show_all_songs, count),
                    )
                }
            }
        }
        if (count == 0) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.CloudDownload, contentDescription = null)
                SettingsNote(stringResource(R.string.settings_no_downloaded_tracks))
            }
        } else {
            SettingsNote(stringResource(R.string.settings_downloads_play_hint))
        }
    }
}

@Composable
private fun CachedSongRow(
    song: CachedSong,
    server: ServerConfig?,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
    onPlayFromHere: () -> Unit,
) {
    val credits = listOfNotNull(song.artist, song.album).filter(String::isNotBlank).joinToString(" • ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(sakiCardContainerColor())
            .clickable(onClickLabel = stringResource(R.string.settings_play_single), onClick = onPlay)
            .padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkCard(
            model = rememberArtworkModel(server, song.coverArtId, song),
            contentDescription = null,
            modifier = Modifier.size(60.dp),
            cornerRadiusDp = 18,
            requestSizePx = THUMBNAIL_COVER_ART_SIZE_PX,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        ) {
            Text(text = song.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (credits.isNotEmpty()) {
                Text(
                    text = credits,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "${stringResource(song.quality.labelRes())} • ${formatStorageSize(song.fileSizeBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onPlayFromHere) {
            Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = stringResource(R.string.settings_play_from_here))
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.settings_remove_download))
        }
    }
}

internal fun isCacheOverLimit(usedBytes: Long, limitMb: Int): Boolean = usedBytes > limitMb * BYTES_PER_MB

internal fun cacheUsageFraction(usedBytes: Long, limitMb: Int): Float =
    (usedBytes.toFloat() / (limitMb * BYTES_PER_MB).coerceAtLeast(1L)).coerceIn(0f, 1f)

@Composable
private fun CacheUsage(usedBytes: Long, limitMb: Int) {
    val limitBytes = limitMb * BYTES_PER_MB
    val overLimit = isCacheOverLimit(usedBytes, limitMb)
    val color = if (overLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(formatStorageSize(usedBytes), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(R.string.settings_cache_limit, formatCacheLimit(limitMb)),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    LinearProgressIndicator(
        progress = { cacheUsageFraction(usedBytes, limitMb) },
        modifier = Modifier.fillMaxWidth(),
        color = color,
    )
    if (overLimit) {
        Text(
            text = stringResource(R.string.settings_cache_over_limit, formatStorageSize(usedBytes - limitBytes)),
            style = MaterialTheme.typography.bodySmall,
            color = color,
        )
    }
}

internal fun formatStorageSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"

    val units = listOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIndex = 0
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex += 1
    }

    return if (value >= 100 || unitIndex == 0) {
        "${value.toInt()} ${units[unitIndex]}"
    } else {
        String.format(Locale.getDefault(), "%.1f %s", value, units[unitIndex])
    }
}
