package org.hdhmc.saki.data.repository

import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.test.runTest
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
