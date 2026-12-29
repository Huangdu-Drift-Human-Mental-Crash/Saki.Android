package org.hdhmc.saki.playback

import dagger.Lazy
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import org.hdhmc.saki.di.IoDispatcher
import org.hdhmc.saki.domain.model.LocalPlayQueueSnapshot
import org.hdhmc.saki.domain.model.Song
import org.hdhmc.saki.domain.repository.LocalPlayQueueRepository
import org.hdhmc.saki.domain.repository.SubsonicRepository

@Singleton
class PlayQueueSaver internal constructor(
    private val scope: CoroutineScope,
    private val saveLocal: suspend (LocalPlayQueueSnapshot) -> Unit,
    private val saveRemote: suspend (LocalPlayQueueSnapshot) -> Unit,
) {
    @Inject
    constructor(
        @IoDispatcher dispatcher: CoroutineDispatcher,
        local: LocalPlayQueueRepository,
        remote: Lazy<SubsonicRepository>,
    ) : this(
        CoroutineScope(SupervisorJob() + dispatcher),
        local::save,
        { snapshot ->
            remote.get().savePlayQueue(
                snapshot.serverId,
                snapshot.songs.map(Song::id),
                snapshot.currentSongId,
                snapshot.positionMs,
            )
        },
    )

    private val debounce = mutableMapOf<Long, Job>()
    private val writers = mutableMapOf<Long, Job>()
    private val remoteWrites = mutableMapOf<Long, Job>()
    private val removed = mutableSetOf<Long>()

    @Synchronized
    fun save(snapshot: LocalPlayQueueSnapshot, immediate: Boolean): Deferred<Boolean>? {
        val serverId = snapshot.serverId
        if (serverId in removed) return null
        debounce.remove(serverId)?.cancel()
        if (immediate) return write(snapshot)
        debounce[serverId] = scope.launch {
            delay(500)
            synchronized(this@PlayQueueSaver) {
                if (debounce.remove(serverId, coroutineContext.job)) write(snapshot)
            }
        }
        return null
    }

    private fun write(snapshot: LocalPlayQueueSnapshot): Deferred<Boolean> {
        val serverId = snapshot.serverId
        val previous = writers[serverId]
        val job = scope.async(start = CoroutineStart.LAZY) {
            previous?.join()
            if (synchronized(this@PlayQueueSaver) { serverId in removed }) return@async false
            val saved = persist { saveLocal(snapshot) }
            synchronized(this@PlayQueueSaver) {
                if (writers[serverId] === coroutineContext.job && serverId !in removed) syncRemote(snapshot)
            }
            saved
        }
        writers[serverId] = job
        job.invokeOnCompletion { synchronized(this) { writers.remove(serverId, job) } }
        job.start()
        return job
    }

    private fun syncRemote(snapshot: LocalPlayQueueSnapshot) {
        val serverId = snapshot.serverId
        remoteWrites[serverId]?.cancel()
        val job = scope.launch(start = CoroutineStart.LAZY) { persist { saveRemote(snapshot) } }
        remoteWrites[serverId] = job
        job.invokeOnCompletion { synchronized(this) { remoteWrites.remove(serverId, job) } }
        job.start()
    }

    private suspend fun persist(write: suspend () -> Unit): Boolean = try {
        write()
        true
    } catch (exception: CancellationException) {
        throw exception
    } catch (_: Exception) {
        false
    }

    suspend fun discard(serverId: Long) {
        val (local, remote) = synchronized(this) {
            removed += serverId
            debounce.remove(serverId)?.cancel()
            writers.remove(serverId) to remoteWrites.remove(serverId)
        }
        remote?.cancelAndJoin()
        local?.join()
    }
}
