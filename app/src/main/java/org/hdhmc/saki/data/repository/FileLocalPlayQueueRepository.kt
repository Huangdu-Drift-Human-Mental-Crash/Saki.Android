package org.hdhmc.saki.data.repository

import android.content.Context
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.hdhmc.saki.di.IoDispatcher
import org.hdhmc.saki.domain.model.ArtistRef
import org.hdhmc.saki.domain.model.LocalPlayQueueSnapshot
import org.hdhmc.saki.domain.model.LocalPlayQueueSnapshotSource
import org.hdhmc.saki.domain.model.LocalPlayQueueSnapshotSourceType
import org.hdhmc.saki.domain.model.Song
import org.hdhmc.saki.domain.repository.LocalPlayQueueRepository

@Singleton
class FileLocalPlayQueueRepository internal constructor(
    private val directory: File,
    moshi: Moshi,
    private val ioDispatcher: CoroutineDispatcher,
) : LocalPlayQueueRepository {
    private val adapter = moshi.adapter(LocalPlayQueueSnapshotDto::class.java)
    private val mutex = Mutex()

    @Inject
    constructor(
        @ApplicationContext context: Context,
        moshi: Moshi,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : this(
        directory = File(context.filesDir, SNAPSHOT_DIRECTORY),
        moshi = moshi,
        ioDispatcher = ioDispatcher,
    )

    override suspend fun get(serverId: Long): LocalPlayQueueSnapshot? = withContext(ioDispatcher) {
        mutex.withLock {
            val file = readableSnapshotFile(serverId) ?: return@withLock null
            runCatching {
                adapter.fromJson(file.readText())?.toDomain()
            }.getOrNull()
        }
    }

    override suspend fun save(snapshot: LocalPlayQueueSnapshot): Unit = withContext(ioDispatcher) {
        mutex.withLock {
            if (snapshot.songs.isEmpty()) {
                deleteSnapshot(snapshot.serverId)
                return@withLock
            }
            directory.mkdirs()
            val target = snapshotFile(snapshot.serverId)
            writeSnapshotFile(
                target = target,
                backup = snapshotBackupFile(snapshot.serverId),
                json = adapter.toJson(snapshot.toDto()),
                serverId = snapshot.serverId,
            )
        }
    }

    override suspend fun clear(serverId: Long): Unit = withContext(ioDispatcher) {
        mutex.withLock { deleteSnapshot(serverId) }
    }

    private fun deleteSnapshot(serverId: Long) {
        if (!directory.exists()) return
        val target = snapshotFile(serverId)
        val temporary = directory.listFiles { file ->
            file.name.startsWith("${target.name}.") && file.name.endsWith(".tmp")
        } ?: throw IOException("Cannot list $directory")
        target.deleteIfPresent()
        snapshotBackupFile(serverId).deleteIfPresent()
        temporary.forEach { it.deleteIfPresent() }
    }

    private fun snapshotFile(serverId: Long): File = File(directory, "server_$serverId.json")

    private fun snapshotBackupFile(serverId: Long): File = File(directory, "server_$serverId.json.bak")

    private fun readableSnapshotFile(serverId: Long): File? {
        val target = snapshotFile(serverId)
        if (target.isFile) return target

        val backup = snapshotBackupFile(serverId)
        if (!backup.isFile) return null
        backup.renameTo(target)
        return if (target.isFile) target else backup
    }

    private fun writeSnapshotFile(
        target: File,
        backup: File,
        json: String,
        serverId: Long,
    ) {
        val temp = File.createTempFile("${target.name}.", ".tmp", directory)
        try {
            temp.writeText(json)
            if (backup.exists() && !backup.delete()) {
                error("Unable to clear stale local play queue snapshot backup for server $serverId.")
            }
            if (target.exists() && !target.renameTo(backup)) {
                error("Unable to prepare local play queue snapshot replacement for server $serverId.")
            }
            if (!temp.renameTo(target)) {
                if (backup.exists() && !target.exists()) {
                    backup.renameTo(target)
                }
                error("Unable to write local play queue snapshot for server $serverId.")
            }
            backup.delete()
        } finally {
            temp.delete()
        }
    }

    private companion object {
        const val SNAPSHOT_DIRECTORY = "play_queue_snapshots"
    }
}

@JsonClass(generateAdapter = true)
internal data class LocalPlayQueueSnapshotDto(
    val serverId: Long,
    val songs: List<LocalPlayQueueSongDto>,
    val currentSongId: String?,
    val positionMs: Long,
    val updatedAt: Long,
    val source: LocalPlayQueueSnapshotSourceDto? = null,
    val currentIndex: Int? = null,
)

@JsonClass(generateAdapter = true)
internal data class LocalPlayQueueSnapshotSourceDto(
    val type: String,
    val currentIndex: Int?,
    val windowOffset: Int?,
)

@JsonClass(generateAdapter = true)
internal data class LocalPlayQueueSongDto(
    val id: String,
    val parentId: String?,
    val title: String,
    val album: String?,
    val albumId: String?,
    val artist: String?,
    val artistId: String?,
    val artists: List<LocalArtistRefDto> = emptyList(),
    val coverArtId: String?,
    val durationSeconds: Int?,
    val track: Int?,
    val discNumber: Int?,
    val year: Int?,
    val genre: String?,
    val bitRate: Int?,
    val sampleRate: Int?,
    val suffix: String?,
    val contentType: String?,
    val sizeBytes: Long?,
    val path: String?,
    val created: String?,
)

@JsonClass(generateAdapter = true)
internal data class LocalArtistRefDto(
    val id: String,
    val name: String,
)

private fun LocalPlayQueueSnapshot.toDto() = LocalPlayQueueSnapshotDto(
    serverId = serverId,
    songs = songs.map(Song::toDto),
    currentSongId = currentSongId,
    positionMs = positionMs,
    updatedAt = updatedAt,
    source = source?.toDto(),
    currentIndex = currentIndex,
)

private fun LocalPlayQueueSnapshotDto.toDomain() = LocalPlayQueueSnapshot(
    serverId = serverId,
    songs = songs.map(LocalPlayQueueSongDto::toDomain),
    currentSongId = currentSongId,
    positionMs = positionMs,
    updatedAt = updatedAt,
    source = source?.toDomain(),
    currentIndex = currentIndex,
)

private fun LocalPlayQueueSnapshotSource.toDto() = LocalPlayQueueSnapshotSourceDto(
    type = when (type) {
        LocalPlayQueueSnapshotSourceType.LIBRARY_SONGS -> LOCAL_QUEUE_SOURCE_LIBRARY_SONGS
    },
    currentIndex = currentIndex,
    windowOffset = windowOffset,
)

private fun LocalPlayQueueSnapshotSourceDto.toDomain(): LocalPlayQueueSnapshotSource? {
    val sourceType = when (type) {
        LOCAL_QUEUE_SOURCE_LIBRARY_SONGS -> LocalPlayQueueSnapshotSourceType.LIBRARY_SONGS
        else -> return null
    }
    return LocalPlayQueueSnapshotSource(
        type = sourceType,
        currentIndex = currentIndex ?: return null,
        windowOffset = windowOffset ?: return null,
    )
}

private fun Song.toDto() = LocalPlayQueueSongDto(
    id = id,
    parentId = parentId,
    title = title,
    album = album,
    albumId = albumId,
    artist = artist,
    artistId = artistId,
    artists = artists.map { artist ->
        LocalArtistRefDto(
            id = artist.id,
            name = artist.name,
        )
    },
    coverArtId = coverArtId,
    durationSeconds = durationSeconds,
    track = track,
    discNumber = discNumber,
    year = year,
    genre = genre,
    bitRate = bitRate,
    sampleRate = sampleRate,
    suffix = suffix,
    contentType = contentType,
    sizeBytes = sizeBytes,
    path = path,
    created = created,
)

private fun LocalPlayQueueSongDto.toDomain() = Song(
    id = id,
    parentId = parentId,
    title = title,
    album = album,
    albumId = albumId,
    artist = artist,
    artistId = artistId,
    artists = artists.mapNotNull(LocalArtistRefDto::toDomain),
    coverArtId = coverArtId,
    durationSeconds = durationSeconds,
    track = track,
    discNumber = discNumber,
    year = year,
    genre = genre,
    bitRate = bitRate,
    sampleRate = sampleRate,
    suffix = suffix,
    contentType = contentType,
    sizeBytes = sizeBytes,
    path = path,
    created = created,
)

private fun LocalArtistRefDto.toDomain(): ArtistRef? {
    val cleanId = id.takeIf(String::isNotBlank) ?: return null
    val cleanName = name.takeIf(String::isNotBlank) ?: return null
    return ArtistRef(id = cleanId, name = cleanName)
}

private const val LOCAL_QUEUE_SOURCE_LIBRARY_SONGS = "library_songs"
