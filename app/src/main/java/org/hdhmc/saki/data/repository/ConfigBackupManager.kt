package org.hdhmc.saki.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.room.withTransaction
import org.hdhmc.saki.data.local.database.SakiDatabase
import org.hdhmc.saki.data.repository.DataStoreAppPreferencesRepository as AppKeys
import org.hdhmc.saki.data.repository.DataStorePlaybackPreferencesRepository as PlaybackKeys
import org.hdhmc.saki.di.IoDispatcher
import org.hdhmc.saki.domain.model.AlacDecoderMode
import org.hdhmc.saki.domain.model.AlbumListType
import org.hdhmc.saki.domain.model.AlbumViewMode
import org.hdhmc.saki.domain.model.AppLanguage
import org.hdhmc.saki.domain.model.BufferStrategy
import org.hdhmc.saki.domain.model.DEFAULT_SUBSONIC_API_VERSION
import org.hdhmc.saki.domain.model.DEFAULT_SUBSONIC_CLIENT
import org.hdhmc.saki.domain.model.DefaultBrowseTab
import org.hdhmc.saki.domain.model.OriginalPlaybackFailureAction
import org.hdhmc.saki.domain.model.SakiPaletteStyle
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.ServerEndpoint
import org.hdhmc.saki.domain.model.SoundBalancingMode
import org.hdhmc.saki.domain.model.StreamQuality
import org.hdhmc.saki.domain.model.TextScale
import org.hdhmc.saki.domain.model.ThemeMode
import org.hdhmc.saki.domain.model.normalizeBluetoothLyricsOffsetMs
import org.hdhmc.saki.domain.model.normalizeCustomBufferSeconds
import org.hdhmc.saki.domain.model.normalizeSongsPageSize
import org.hdhmc.saki.domain.model.normalizeStreamCacheSizeMb
import org.hdhmc.saki.domain.repository.ServerConfigRepository
import org.hdhmc.saki.ui.theme.SYSTEM_DYNAMIC_THEME_SEED_KEY
import org.hdhmc.saki.ui.theme.SakiThemePresets
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private class BackupSetting<T : Any>(
    val key: Preferences.Key<T>,
    private val parse: (String) -> T?,
) {
    fun prepare(value: String) = parse(value.trim())?.let { BackupValue(key, it) }
}

private class BackupValue<T : Any>(private val key: Preferences.Key<T>, private val value: T) {
    fun apply(target: MutablePreferences) {
        target[key] = value
    }

    fun undo(target: MutablePreferences, before: Preferences) {
        if (target[key] != value) return
        val original = before[key]
        if (original == null) target.remove(key) else target[key] = original
    }
}

private fun choice(key: Preferences.Key<String>, choices: List<String>) =
    BackupSetting(key) { value -> choices.firstOrNull { it.equals(value, ignoreCase = true) } }

private val qualities = StreamQuality.entries.map { it.storageKey }
private val backupSettings = listOf(
    choice(AppKeys.KEY_TEXT_SCALE, TextScale.entries.map { it.storageKey }),
    BackupSetting(AppKeys.KEY_LANGUAGE) { value ->
        val tag = value.substringBefore('-').substringBefore('_')
        AppLanguage.entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) }?.tag
    },
    choice(AppKeys.KEY_THEME_MODE, ThemeMode.entries.map { it.storageKey }),
    choice(AppKeys.KEY_THEME_SEED, SakiThemePresets.map { it.key } + SYSTEM_DYNAMIC_THEME_SEED_KEY),
    choice(AppKeys.KEY_PALETTE_STYLE, SakiPaletteStyle.entries.map { it.storageKey }),
    choice(AppKeys.KEY_ALBUM_VIEW_MODE, AlbumViewMode.entries.map { it.storageKey }),
    choice(AppKeys.KEY_DEFAULT_BROWSE_TAB, DefaultBrowseTab.entries.map { it.storageKey }),
    choice(AppKeys.KEY_DEFAULT_ALBUM_FEED, AlbumListType.defaultBrowseFeeds.map { it.apiValue }),
    BackupSetting(AppKeys.KEY_SONGS_PAGE_SIZE) { it.toIntOrNull()?.normalizeSongsPageSize() },
    BackupSetting(AppKeys.KEY_HIDE_MERGED_ARTISTS, String::toBooleanStrictOrNull),
    BackupSetting(AppKeys.KEY_SHOW_ARTIST_LIST_IMAGES, String::toBooleanStrictOrNull),
    choice(PlaybackKeys.KEY_STREAM_QUALITY, qualities),
    choice(PlaybackKeys.KEY_DOWNLOAD_QUALITY, qualities),
    BackupSetting(PlaybackKeys.KEY_ADAPTIVE_QUALITY, String::toBooleanStrictOrNull),
    choice(PlaybackKeys.KEY_WIFI_STREAM_QUALITY, qualities),
    choice(PlaybackKeys.KEY_MOBILE_STREAM_QUALITY, qualities),
    choice(PlaybackKeys.KEY_SOUND_BALANCING_MODE, SoundBalancingMode.entries.map { it.storageKey }),
    BackupSetting(PlaybackKeys.KEY_STREAM_CACHE_SIZE_MB) { it.toIntOrNull()?.let(::normalizeStreamCacheSizeMb) },
    BackupSetting(PlaybackKeys.KEY_BLUETOOTH_LYRICS, String::toBooleanStrictOrNull),
    BackupSetting(PlaybackKeys.KEY_BLUETOOTH_LYRICS_OFFSET_MS) { it.toIntOrNull()?.let(::normalizeBluetoothLyricsOffsetMs) },
    choice(PlaybackKeys.KEY_BUFFER_STRATEGY, BufferStrategy.entries.map { it.storageKey }),
    BackupSetting(PlaybackKeys.KEY_CUSTOM_BUFFER_SECONDS) { it.toIntOrNull()?.let(::normalizeCustomBufferSeconds) },
    BackupSetting(PlaybackKeys.KEY_IMAGE_CACHE_SIZE_MB) { it.toIntOrNull()?.let(::normalizeImageCacheSizeMb) },
    choice(PlaybackKeys.KEY_ALAC_DECODER_MODE, AlacDecoderMode.entries.map { it.storageKey }),
    choice(PlaybackKeys.KEY_ORIGINAL_PLAYBACK_FAILURE_ACTION, OriginalPlaybackFailureAction.entries.map { it.storageKey }),
).associateBy { it.key.name }

internal suspend fun writeBackup(json: String, dispatcher: CoroutineDispatcher, open: () -> OutputStream?): Boolean =
    withContext(dispatcher) {
        val stream = open() ?: return@withContext false
        stream.use { it.write(json.toByteArray()) }
        true
    }

@JsonClass(generateAdapter = true)
data class BackupData(
    val version: Int = 1,
    val servers: List<BackupServer?>,
    val settings: Map<String, String?> = emptyMap(),
)

@JsonClass(generateAdapter = true)
data class BackupServer(
    val name: String,
    val username: String,
    val password: String,
    val clientName: String? = null,
    val apiVersion: String? = null,
    val endpoints: List<BackupEndpoint?>,
)

@JsonClass(generateAdapter = true)
data class BackupEndpoint(
    val label: String,
    val url: String,
    val isPrimary: Boolean? = null,
)

private fun BackupServer.normalized(): ServerConfig? {
    if (name.isBlank() || username.isBlank() || password.isBlank() || endpoints.isEmpty()) return null
    val normalizedEndpoints = endpoints.mapIndexed { index, endpoint ->
        if (endpoint == null) return null
        val url = endpoint.url.trim().trimEnd('/')
        if (url.substringAfter("://", "").substringBefore('/').isBlank() || url.toHttpUrlOrNull() == null) return null
        ServerEndpoint(label = endpoint.label.trim(), baseUrl = url, order = index)
    }
    return ServerConfig(
        name = name.trim(),
        username = username.trim(),
        password = password,
        clientName = clientName.orEmpty().trim().ifBlank { DEFAULT_SUBSONIC_CLIENT },
        apiVersion = apiVersion.orEmpty().trim().ifBlank { DEFAULT_SUBSONIC_API_VERSION },
        endpoints = normalizedEndpoints,
    )
}

@Singleton
class ConfigBackupManager internal constructor(
    private val serverConfigRepository: ServerConfigRepository,
    private val dataStore: DataStore<Preferences>,
    private val moshi: Moshi,
    private val ioDispatcher: CoroutineDispatcher,
    private val transaction: suspend (suspend () -> Unit) -> Unit,
) {
    @Inject
    constructor(
        servers: ServerConfigRepository,
        dataStore: DataStore<Preferences>,
        moshi: Moshi,
        @IoDispatcher dispatcher: CoroutineDispatcher,
        database: SakiDatabase,
    ) : this(servers, dataStore, moshi, dispatcher, { block -> database.withTransaction(block) })

    suspend fun exportToJson(): String = withContext(ioDispatcher) {
        val servers = serverConfigRepository.observeServerConfigs().first()
        val prefs = dataStore.data.first()

        val backupServers = servers.map { server ->
            BackupServer(
                name = server.name,
                username = server.username,
                password = server.password,
                clientName = server.clientName,
                apiVersion = server.apiVersion,
                endpoints = server.endpoints
                    .sortedBy(ServerEndpoint::order)
                    .map { ep -> BackupEndpoint(label = ep.label, url = ep.baseUrl) },
            )
        }

        val settings = buildMap {
            prefs.asMap().forEach { (key, value) ->
                if (key.name in backupSettings) {
                    put(key.name, value.toString())
                }
            }
        }

        val backup = BackupData(servers = backupServers, settings = settings)
        moshi.adapter(BackupData::class.java).indent("  ").toJson(backup)
    }

    suspend fun importFromJson(json: String): ImportResult = withContext(ioDispatcher) {
        val backup = try {
            moshi.adapter(BackupData::class.java).fromJson(json)
        } catch (_: Exception) {
            return@withContext ImportResult.InvalidFormat
        } ?: return@withContext ImportResult.InvalidFormat

        if (backup.version != 1) return@withContext ImportResult.UnsupportedVersion(backup.version)

        val servers = backup.servers.map { it?.normalized() ?: return@withContext ImportResult.InvalidFormat }
        val settings = backup.settings.mapNotNull { (key, value) ->
            value?.let { backupSettings[key]?.prepare(it) }
        }
        val existingServers = serverConfigRepository.observeServerConfigs().first()
        val seenKeys = existingServers.mapTo(mutableSetOf()) { it.name.trim() to it.username.trim() }
        val additions = servers.filter { seenKeys.add(it.name to it.username) }
        if (settings.isNotEmpty()) dataStore.data.first()
        withContext(NonCancellable) {
            var previous: Preferences? = null
            try {
                transaction {
                    additions.forEach { serverConfigRepository.saveServerConfig(it) }
                    if (settings.isNotEmpty()) {
                        var before: Preferences? = null
                        dataStore.edit { target ->
                            before = target.toPreferences()
                            settings.forEach { it.apply(target) }
                        }
                        previous = before
                    }
                }
            } catch (failure: Exception) {
                previous?.let { before ->
                    runCatching { dataStore.edit { target -> settings.forEach { it.undo(target, before) } } }
                        .onFailure(failure::addSuppressed)
                }
                throw failure
            }
        }
        ImportResult.Success(serversImported = additions.size, settingsRestored = settings.isNotEmpty())
    }
}

sealed interface ImportResult {
    data class Success(val serversImported: Int, val settingsRestored: Boolean) : ImportResult
    data object InvalidFormat : ImportResult
    data class UnsupportedVersion(val version: Int) : ImportResult
}
