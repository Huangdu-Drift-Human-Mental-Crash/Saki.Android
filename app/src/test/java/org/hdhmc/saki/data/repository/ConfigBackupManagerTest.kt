package org.hdhmc.saki.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import com.squareup.moshi.Moshi
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.hdhmc.saki.data.repository.DataStoreAppPreferencesRepository as AppKeys
import org.hdhmc.saki.data.repository.DataStorePlaybackPreferencesRepository as PlaybackKeys
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.repository.ServerConfigRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigBackupManagerTest {
    private val saved = mutableListOf<ServerConfig>()
    private var failSettings = false
    private var failCommit = false
    private var saveAttempts = 0
    private var failSaveAt = 0
    private val store = object : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())

        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
            val result = transform(data.value)
            if (failSettings) throw IOException("settings write failed")
            data.value = result
            return result
        }
    }
    private val servers = object : ServerConfigRepository {
        override fun observeServerConfigs() = flowOf(saved.toList())
        override suspend fun getServerConfig(serverId: Long): ServerConfig? = null
        override suspend fun saveServerConfig(config: ServerConfig): Long {
            if (++saveAttempts == failSaveAt) throw IOException("insert failed")
            saved.add(config)
            return saved.size.toLong()
        }
        override suspend fun deleteServerConfig(serverId: Long) = error("No servers expected")
    }
    private val manager = ConfigBackupManager(servers, store, Moshi.Builder().build(), Dispatchers.IO) { block ->
        val initial = saved.size
        try {
            block()
            if (failCommit) throw IOException("commit failed")
        } catch (failure: Exception) {
            saved.subList(initial, saved.size).clear()
            throw failure
        }
    }
    private val endpoint = """{"label":"Endpoint 1","url":" https://host.example/music/ "}"""
    private val server = """{"name":" Home ","username":" user ","password":" pass ","endpoints":[$endpoint]}"""

    private fun backup(other: String) =
        """{"servers":[$server,$other],"settings":{"theme_seed":"system","app_language":"zh"}}"""

    @Test
    fun `invalid nested data is rejected before any writes including on duplicate servers`() = runTest {
        val invalid = listOf(
            "null", server.replace(endpoint, "null"), server.replace(endpoint, "$endpoint,null"),
            server.replace(endpoint, ""), server.replace(" Home ", " "), server.replace(" user ", ""),
            server.replace(" pass ", " "), server.replace("https://host.example/music/", ""),
            server.replace("https:", "ftp:"), server.replace("https://", "http:/"),
            server.replace("https://host.example/music/", "not a url"),
        )
        invalid.forEach { value ->
            assertEquals(value, ImportResult.InvalidFormat, manager.importFromJson(backup(value)))
        }
        assertEquals(0, saveAttempts)
        assertEquals(emptyPreferences(), store.data.value)
    }

    @Test
    fun `insert settings and commit failures do not leave partial imports and retry succeeds`() = runTest {
        val input = backup(server.replace("Home", "Office"))
        val previous = preferencesOf(AppKeys.KEY_THEME_SEED to "ruby")
        store.data.value = previous
        for (failure in listOf("insert", "settings", "commit")) {
            failSaveAt = if (failure == "insert") 2 else 0
            failSettings = failure == "settings"
            failCommit = failure == "commit"
            assertTrue(runCatching { manager.importFromJson(input) }.exceptionOrNull() is IOException)
            assertTrue(saved.isEmpty())
            assertEquals(previous, store.data.value)
        }
        failCommit = false
        assertEquals(ImportResult.Success(2, true), manager.importFromJson(input))
        assertEquals(listOf("Home", "Office"), saved.map { it.name })
        assertEquals("user", saved.first().username)
        assertEquals(" pass ", saved.first().password)
        assertEquals("https://host.example/music", saved.first().endpoints.single().baseUrl)
        assertEquals("Endpoint 1", saved.first().endpoints.single().label)
        assertEquals("system", store.data.value[AppKeys.KEY_THEME_SEED])
        assertEquals(ImportResult.Success(0, true), manager.importFromJson(input))
    }

    @Test
    fun `all supported preferences survive a JSON round trip without session data`() = runTest {
        val settings = preferencesOf(
            AppKeys.KEY_TEXT_SCALE to "large",
            AppKeys.KEY_LANGUAGE to "zh",
            AppKeys.KEY_THEME_MODE to "dark",
            AppKeys.KEY_THEME_SEED to "jade",
            AppKeys.KEY_PALETTE_STYLE to "expressive",
            AppKeys.KEY_ALBUM_VIEW_MODE to "list",
            AppKeys.KEY_DEFAULT_BROWSE_TAB to "albums",
            AppKeys.KEY_DEFAULT_ALBUM_FEED to "newest",
            AppKeys.KEY_SONGS_PAGE_SIZE to 750,
            AppKeys.KEY_HIDE_MERGED_ARTISTS to true,
            AppKeys.KEY_SHOW_ARTIST_LIST_IMAGES to false,
            PlaybackKeys.KEY_STREAM_QUALITY to "256",
            PlaybackKeys.KEY_DOWNLOAD_QUALITY to "320",
            PlaybackKeys.KEY_ADAPTIVE_QUALITY to true,
            PlaybackKeys.KEY_WIFI_STREAM_QUALITY to "original",
            PlaybackKeys.KEY_MOBILE_STREAM_QUALITY to "128",
            PlaybackKeys.KEY_SOUND_BALANCING_MODE to "low",
            PlaybackKeys.KEY_STREAM_CACHE_SIZE_MB to 4096,
            PlaybackKeys.KEY_BLUETOOTH_LYRICS to true,
            PlaybackKeys.KEY_BLUETOOTH_LYRICS_OFFSET_MS to 750,
            PlaybackKeys.KEY_BUFFER_STRATEGY to "custom",
            PlaybackKeys.KEY_CUSTOM_BUFFER_SECONDS to 270,
            PlaybackKeys.KEY_IMAGE_CACHE_SIZE_MB to 384,
            PlaybackKeys.KEY_ALAC_DECODER_MODE to "bundled",
            PlaybackKeys.KEY_ORIGINAL_PLAYBACK_FAILURE_ACTION to "skip",
        )
        store.data.value = settings.toMutablePreferences().apply {
            this[AppKeys.KEY_RECENT_SEARCH_QUERIES] = "private"
            this[AppKeys.KEY_LAST_SELECTED_SERVER_ID] = 17L
            this[PlaybackKeys.KEY_SHUFFLE_SEED] = 123L
        }
        val json = manager.exportToJson()
        assertFalse(json.contains("private"))
        assertFalse(json.contains("last_selected_server_id"))
        assertFalse(json.contains("shuffle_seed"))
        store.data.value = emptyPreferences()
        assertEquals(ImportResult.Success(0, true), manager.importFromJson(json))
        assertEquals(settings, store.data.value)
    }

    @Test
    fun `legacy or unknown keys and invalid settings leave existing values intact`() = runTest {
        val settings = preferencesOf(
            AppKeys.KEY_LANGUAGE to "en",
            AppKeys.KEY_THEME_SEED to "sakura",
            AppKeys.KEY_HIDE_MERGED_ARTISTS to true,
            PlaybackKeys.KEY_BUFFER_STRATEGY to "custom",
            PlaybackKeys.KEY_CUSTOM_BUFFER_SECONDS to 150,
            PlaybackKeys.KEY_IMAGE_CACHE_SIZE_MB to 256,
        )
        store.data.value = settings
        assertEquals(ImportResult.Success(0, false), manager.importFromJson("""{"servers":[]}"""))
        val invalid = """{"servers":[],"settings":{
            "app_language":"?","theme_seed":"not_a_real_preset","hide_merged_artists":"yes","show_artist_list_images":"nope","buffer_strategy":"bad",
            "custom_buffer_seconds":"10x","image_cache_size_mb":"999999999999","future":"abc"
        }}"""
        assertEquals(ImportResult.Success(0, false), manager.importFromJson(invalid))
        assertEquals(ImportResult.Success(0, false), manager.importFromJson("""{"servers":[],"settings":{"app_language":null}}"""))
        assertEquals(settings, store.data.value)
    }

    @Test
    fun `valid values are normalized with the same limits and steps as settings`() = runTest {
        val json = """{"servers":[],"settings":{
            "app_language":"ZH-CN","hide_merged_artists":"false","show_artist_list_images":"false","buffer_strategy":" CUSTOM ",
            "custom_buffer_seconds":"75","image_cache_size_mb":"96"
        }}"""
        assertEquals(ImportResult.Success(0, true), manager.importFromJson(json))
        val restored = store.data.value
        assertEquals("zh", restored[AppKeys.KEY_LANGUAGE])
        assertEquals(false, restored[AppKeys.KEY_HIDE_MERGED_ARTISTS])
        assertEquals(false, restored[AppKeys.KEY_SHOW_ARTIST_LIST_IMAGES])
        assertEquals("custom", restored[PlaybackKeys.KEY_BUFFER_STRATEGY])
        assertEquals(90, restored[PlaybackKeys.KEY_CUSTOM_BUFFER_SECONDS])
        assertEquals(128, restored[PlaybackKeys.KEY_IMAGE_CACHE_SIZE_MB])
        manager.importFromJson(json.replace("75", "9999").replace("96", "-1"))
        assertEquals(1800, store.data.value[PlaybackKeys.KEY_CUSTOM_BUFFER_SECONDS])
        assertEquals(64, store.data.value[PlaybackKeys.KEY_IMAGE_CACHE_SIZE_MB])
    }

    @Test
    fun `export opens writes and closes off the caller thread and reports missing streams`() = runTest {
        val caller = Thread.currentThread()
        var closed = false
        val stream = object : ByteArrayOutputStream() {
            override fun write(bytes: ByteArray) {
                assertNotSame(caller, Thread.currentThread())
                super.write(bytes)
            }

            override fun close() {
                assertNotSame(caller, Thread.currentThread())
                closed = true
            }
        }
        assertTrue(writeBackup("歌曲", Dispatchers.IO) {
            assertNotSame(caller, Thread.currentThread())
            stream
        })
        assertTrue(closed)
        assertEquals("歌曲", stream.toString("UTF-8"))
        assertFalse(writeBackup("{}", Dispatchers.IO) { null })
    }
}
