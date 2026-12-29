package org.hdhmc.saki.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.edit
import java.io.IOException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import okio.Path.Companion.toPath
import org.hdhmc.saki.domain.repository.SavedShuffleState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStorePlaybackPreferencesRepositoryTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun transientReadFailureRecoversForExistingAndNewSubscribers() = runBlocking {
        val values = MutableStateFlow(preferencesOf(DataStorePlaybackPreferencesRepository.KEY_IMAGE_CACHE_SIZE_MB to 256))
        var attempts = 0
        val store = object : DataStore<Preferences> {
            override val data = flow {
                if (++attempts == 1) throw IOException("transient read")
                emitAll(values)
            }

            override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
                transform(values.value).also { values.value = it }
        }
        val repository = DataStorePlaybackPreferencesRepository(store)
        withTimeout(5_000) {
            val existing = async(start = CoroutineStart.UNDISPATCHED) { repository.observePreferences().take(2).toList() }
            assertEquals(256, repository.observePreferences().first().imageCacheSizeMb)
            repository.updateImageCacheSizeMb(512)
            assertEquals(listOf(256, 512), existing.await().map { it.imageCacheSizeMb })
            assertEquals(512, repository.observePreferences().first().imageCacheSizeMb)
            assertEquals(repository.getPreferences(), repository.currentPreferences)
        }
    }

    @Test
    fun shuffleQueueBindingRoundTripsAndNeverLeaksIntoANewSeedOrClearedState() = runTest {
        val store = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            storage = OkioStorage(FileSystem.SYSTEM, PreferencesSerializer) {
                temp.root.absolutePath.toPath() / "playback.preferences_pb"
            },
        )
        val repository = DataStorePlaybackPreferencesRepository(store)
        val edited = SavedShuffleState(312L, 1, "physical-queue", listOf(1, 0, 2, 4, 3))
        repository.updateShuffleState(edited)
        assertEquals(edited, DataStorePlaybackPreferencesRepository(store).getShuffleState())
        store.edit { it[DataStorePlaybackPreferencesRepository.KEY_SHUFFLE_ORDER] = "1,bad,0" }
        assertNull(repository.getShuffleState())
        val seeded = SavedShuffleState(444L, 3)
        repository.updateShuffleState(seeded)
        assertEquals(seeded, repository.getShuffleState())
        repository.updateShuffleState(edited)
        repository.clearShuffleState()
        assertNull(repository.getShuffleState())
    }
}
