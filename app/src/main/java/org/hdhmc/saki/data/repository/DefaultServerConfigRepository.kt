package org.hdhmc.saki.data.repository

import androidx.room.withTransaction
import dagger.Lazy
import org.hdhmc.saki.data.download.PlaylistDownloadCoordinator
import org.hdhmc.saki.data.local.database.SakiDatabase
import org.hdhmc.saki.data.local.entity.ServerEndpointEntity
import org.hdhmc.saki.data.local.entity.ServerEntity
import org.hdhmc.saki.data.local.model.ServerWithEndpoints
import org.hdhmc.saki.data.remote.EndpointSelector
import org.hdhmc.saki.di.IoDispatcher
import org.hdhmc.saki.domain.model.DEFAULT_SUBSONIC_API_VERSION
import org.hdhmc.saki.domain.model.DEFAULT_SUBSONIC_CLIENT
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.ServerEndpoint
import org.hdhmc.saki.domain.model.sameConnectionAs
import org.hdhmc.saki.domain.repository.CachedSongRepository
import org.hdhmc.saki.domain.repository.LibraryCacheRepository
import org.hdhmc.saki.domain.repository.LocalPlayQueueRepository
import org.hdhmc.saki.domain.repository.PlaybackManager
import org.hdhmc.saki.domain.repository.ServerConfigRepository
import org.hdhmc.saki.domain.repository.StreamCacheRepository
import org.hdhmc.saki.playback.PlayQueueSaver
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Singleton
class DefaultServerConfigRepository @Inject constructor(
    private val database: SakiDatabase,
    private val libraryCacheRepository: LibraryCacheRepository,
    private val endpointSelector: EndpointSelector,
    private val playbackManager: Lazy<PlaybackManager>,
    private val playlistDownloads: Lazy<PlaylistDownloadCoordinator>,
    private val cachedSongs: Lazy<CachedSongRepository>,
    private val streamCache: Lazy<StreamCacheRepository>,
    private val queueSaver: PlayQueueSaver,
    private val localQueue: LocalPlayQueueRepository,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ServerConfigRepository {
    private val serverConfigDao = database.serverConfigDao()
    private val deletionMutex = Mutex()

    override fun observeServerConfigs(): Flow<List<ServerConfig>> {
        return serverConfigDao.observeServers()
            .map { servers -> servers.map(ServerWithEndpoints::toDomain) }
    }

    override suspend fun getServerConfig(serverId: Long): ServerConfig? = withContext(ioDispatcher) {
        serverConfigDao.getServerWithEndpoints(serverId)?.toDomain()
    }

    override suspend fun saveServerConfig(config: ServerConfig): Long = withContext(ioDispatcher) {
        if (config.id == 0L) return@withContext persist(config, null)
        val saved = database.withTransaction {
            val existing = checkNotNull(serverConfigDao.getServerWithEndpoints(config.id)).toDomain()
            persist(config, existing)
            val updated = checkNotNull(serverConfigDao.getServerWithEndpoints(config.id)).toDomain()
            if (!existing.sameConnectionAs(updated)) database.libraryCacheDao().clearServer(config.id)
            updated
        }
        endpointSelector.registerServer(saved)
        saved.id
    }

    private suspend fun persist(config: ServerConfig, existing: ServerConfig?): Long {
        val now = maxOf(System.currentTimeMillis(), (existing?.updatedAt ?: 0L) + 1L)
        val normalizedEndpoints = normalizeEndpoints(config.endpoints)
        val persistedServer = ServerEntity(
            id = config.id,
            name = config.name.trim(),
            username = config.username.trim(),
            password = config.password,
            clientName = config.clientName.ifBlank { DEFAULT_SUBSONIC_CLIENT }.trim(),
            apiVersion = config.apiVersion.ifBlank { DEFAULT_SUBSONIC_API_VERSION }.trim(),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )

        return serverConfigDao.upsertServerWithEndpoints(
            server = persistedServer,
            endpoints = normalizedEndpoints.map { endpoint ->
                ServerEndpointEntity(
                    id = endpoint.id,
                    serverId = persistedServer.id,
                    label = endpoint.label,
                    baseUrl = endpoint.baseUrl,
                    displayOrder = endpoint.order,
                )
            },
        )
    }

    internal suspend fun retryPendingDeletions() {
        for (serverId in serverConfigDao.pendingDeletions()) {
            try {
                deleteServerConfig(serverId)
            } catch (failure: Exception) {
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                android.util.Log.w("SakiApp", "Server cleanup pending for $serverId", failure)
            }
        }
    }

    override suspend fun deleteServerConfig(serverId: Long): Unit = withContext(ioDispatcher + NonCancellable) {
        deletionMutex.withLock {
            removeServerData(
                serverId = serverId,
                beginDeletion = serverConfigDao::beginDeletion,
                completeDeletion = serverConfigDao::completeDeletion,
                unregister = endpointSelector::unregisterServer,
                removePlayback = { playbackManager.get().removeServer(it) },
                cancelDownloads = { playlistDownloads.get().cancelActiveForServer(it) },
                clearDownloads = { cachedSongs.get().clearCachedSongs(it) },
                clearStreams = { streamCache.get().clearStreamCache(it) },
                clearQueue = {
                    queueSaver.discard(it)
                    localQueue.clear(it)
                },
                clearLibrary = libraryCacheRepository::clearServer,
            )
        }
    }

    private fun normalizeEndpoints(endpoints: List<ServerEndpoint>): List<ServerEndpoint> {
        return endpoints.mapIndexed { index, endpoint ->
            endpoint.copy(
                label = endpoint.label.trim(),
                baseUrl = endpoint.baseUrl.trim().trimEnd('/'),
                order = index,
            )
        }
    }
}

internal suspend fun removeServerData(
    serverId: Long,
    beginDeletion: suspend (Long) -> Boolean,
    completeDeletion: suspend (Long) -> Unit,
    unregister: (Long) -> Unit,
    removePlayback: suspend (Long) -> Unit,
    cancelDownloads: suspend (Long) -> Unit,
    clearDownloads: suspend (Long) -> Unit,
    clearStreams: suspend (Long) -> Unit,
    clearQueue: suspend (Long) -> Unit,
    clearLibrary: suspend (Long) -> Unit,
) {
    if (!beginDeletion(serverId)) return
    unregister(serverId)
    var failure: Exception? = null
    for (clean in listOf(removePlayback, cancelDownloads, clearDownloads, clearStreams, clearQueue, clearLibrary)) {
        try {
            clean(serverId)
        } catch (exception: Exception) {
            if (failure == null) failure = exception else failure.addSuppressed(exception)
        }
    }
    failure?.let { throw it }
    completeDeletion(serverId)
}

private fun ServerWithEndpoints.toDomain(): ServerConfig {
    return ServerConfig(
        id = server.id,
        name = server.name,
        username = server.username,
        password = server.password,
        clientName = server.clientName,
        apiVersion = server.apiVersion,
        endpoints = endpoints
            .sortedBy(ServerEndpointEntity::displayOrder)
            .map { endpoint ->
                ServerEndpoint(
                    id = endpoint.id,
                    label = endpoint.label,
                    baseUrl = endpoint.baseUrl,
                    order = endpoint.displayOrder,
                )
            },
        createdAt = server.createdAt,
        updatedAt = server.updatedAt,
    )
}
