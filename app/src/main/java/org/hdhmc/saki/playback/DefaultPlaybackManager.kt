package org.hdhmc.saki.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import org.hdhmc.saki.data.remote.EndpointSelector
import org.hdhmc.saki.data.remote.NetworkType
import org.hdhmc.saki.data.remote.NetworkTypeProvider
import org.hdhmc.saki.di.DefaultDispatcher
import org.hdhmc.saki.di.MainDispatcher
import org.hdhmc.saki.domain.model.CachedSong
import org.hdhmc.saki.domain.model.AutomaticPlaybackTranscode
import org.hdhmc.saki.domain.model.PlaybackProgressState
import org.hdhmc.saki.domain.model.PlaybackFailureKind
import org.hdhmc.saki.domain.model.PlaybackQueueItem
import org.hdhmc.saki.domain.model.PlaybackRuntimeInfo
import org.hdhmc.saki.domain.model.PlaybackSessionState
import org.hdhmc.saki.domain.model.QueueOccurrence
import org.hdhmc.saki.domain.model.QueueRevision
import org.hdhmc.saki.domain.model.RepeatModeSetting
import org.hdhmc.saki.domain.model.Song
import org.hdhmc.saki.domain.model.StreamQuality
import org.hdhmc.saki.domain.repository.CachedSongRepository
import org.hdhmc.saki.domain.repository.LibraryCacheRepository
import org.hdhmc.saki.domain.repository.nextLibraryRefreshTime
import org.hdhmc.saki.domain.repository.PlaybackManager
import org.hdhmc.saki.domain.repository.PlaybackPreferencesRepository
import org.hdhmc.saki.domain.repository.QueueRemoval
import org.hdhmc.saki.domain.repository.SavedShuffleState
import org.hdhmc.saki.domain.repository.StreamCacheRepository
import org.hdhmc.saki.domain.repository.SubsonicRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine

internal data class ServerPlaybackRemoval(val pause: Boolean, val ranges: List<IntRange>)

internal fun planServerPlaybackRemoval(
    serverId: Long,
    currentIndex: Int,
    queue: List<Long?>,
): ServerPlaybackRemoval {
    val ranges = buildList {
        var end = queue.size
        while (end > 0) {
            if (queue[end - 1] != serverId) {
                end--
                continue
            }
            var start = end - 1
            while (start > 0 && queue[start - 1] == serverId) start--
            add(start until end)
            end = start
        }
    }
    return ServerPlaybackRemoval(queue.getOrNull(currentIndex) == serverId, ranges)
}

@Singleton
@UnstableApi
class DefaultPlaybackManager @Inject constructor(
    @param:ApplicationContext private val appContext: Context,
    @param:MainDispatcher private val mainDispatcher: CoroutineDispatcher,
    @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
    private val playbackPreferencesRepository: PlaybackPreferencesRepository,
    private val libraryCacheRepository: LibraryCacheRepository,
    private val cachedSongRepository: CachedSongRepository,
    private val streamCacheRepository: StreamCacheRepository,
    private val subsonicRepository: SubsonicRepository,
    private val networkTypeProvider: NetworkTypeProvider,
    private val endpointSelector: EndpointSelector,
    private val playbackFailureReporter: PlaybackFailureReporter,
) : PlaybackManager {
    private val scope = CoroutineScope(SupervisorJob() + mainDispatcher)
    private val controllerMutex = Mutex()
    private val queueRequests = PlaybackQueueRequests()

    // Shuffle state: seed + anchor for deterministic rebuild, display order for UI
    private var shuffleSeed: Long = 0L
    private var shuffleAnchorIndex: Int = 0
    private var shuffleDisplayOrder: List<Int>? = null // player indices in shuffle display order
    private var restoringExternalShuffleState = false
    private var deferredQueueJob: Job? = null
    private var queueLoadGeneration: Long = System.nanoTime()
    private var pendingDeferredQueue: PendingDeferredQueue? = null
    private var pendingDeferredShuffleEnabled: Boolean? = null
    private var pendingDeferredShuffleSeed: Long = 0L
    private var pendingDeferredShuffleAnchorIndex: Int = 0
    private var latestShuffleRequestId: String? = null
    private var restoringShuffleGeneration: Long? = null
    private var virtualQueue: ActiveVirtualQueue? = null
    private var virtualQueueUpdateJob: Job? = null

    private val controllerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncExternalShuffleState(player)
            syncState(player)
            maybeScheduleVirtualQueueWindowUpdate(player)
        }
    }

    private val controllerSessionListener = object : MediaController.Listener {
        override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
            syncState(controller)
        }
    }

    private var controller: MediaController? = null
    private val mutablePlaybackState = MutableStateFlow(PlaybackSessionState())
    private val mutablePlaybackProgress = MutableStateFlow(PlaybackProgressState())
    @Volatile private var cacheReady = false
    @Volatile private var streamCacheProgressSnapshot = StreamCacheProgressSnapshot()

    override val playbackState: StateFlow<PlaybackSessionState> = mutablePlaybackState.asStateFlow()
    override val playbackProgress: StateFlow<PlaybackProgressState> = mutablePlaybackProgress.asStateFlow()

    private fun effectiveQuality(): StreamQuality {
        val prefs = playbackState.value.preferences
        if (!prefs.adaptiveQualityEnabled) return prefs.streamQuality
        return when (networkTypeProvider.networkType.value) {
            NetworkType.WIFI -> prefs.wifiStreamQuality
            NetworkType.MOBILE -> prefs.mobileStreamQuality
        }
    }

    private fun playbackQuality(serverId: Long): StreamQuality {
        return if (shouldPreferLocalCache(serverId)) {
            StreamQuality.entries.last()
        } else {
            effectiveQuality()
        }
    }

    private fun shouldPreferLocalCache(serverId: Long): Boolean {
        return endpointSelector.isOfflineDegraded(serverId)
    }

    private suspend fun resolveQualityForSong(
        serverId: Long,
        songId: String,
        preferred: StreamQuality,
    ): StreamQuality {
        streamCacheRepository.ensureSnapshotReady()
        val cachedKey = streamCacheRepository.findCachedQualityKey(serverId, songId, preferred)
        return if (cachedKey != null) StreamQuality.fromStorageKey(cachedKey) else preferred
    }

    private suspend fun Song.toPreferredMediaItem(
        serverId: Long,
        preferredQuality: StreamQuality,
        cachedSong: CachedSong?,
        queueSource: String? = null,
        libraryIndex: Int? = null,
    ): MediaItem {
        if (cachedSong != null) {
            return cachedSong.toCachedMediaItem(
                queueSource = queueSource,
                libraryIndex = libraryIndex,
            )
        }

        val quality = resolveQualityForSong(serverId, id, preferredQuality)
        return toPlaybackRequestMediaItem(
            serverId = serverId,
            qualityLabel = quality.label,
            streamCacheKey = streamCacheRepository.buildCacheKey(serverId, id, quality),
            artworkUri = null,
            maxBitRate = quality.maxBitRate,
            format = quality.format,
            queueSource = queueSource,
            libraryIndex = libraryIndex,
        )
    }

    private suspend fun PlaybackRequest.toPreferredMediaItemOrNull(): MediaItem? {
        val preferredQuality = playbackQuality(serverId)
        val cachedSong = cachedSongRepository.getPlayableCachedSong(serverId, songId, preferredQuality)
        if (cachedSong != null) {
            return cachedSong.toCachedMediaItem(
                queueSource = queueSource,
                libraryIndex = libraryIndex,
            )
        }

        val quality = resolveQualityForSong(serverId, songId, preferredQuality)
        if (quality.maxBitRate == maxBitRate && quality.format == format) {
            return null
        }

        return copy(
            qualityLabel = quality.label,
            streamCacheKey = streamCacheRepository.buildCacheKey(serverId, songId, quality),
            maxBitRate = quality.maxBitRate,
            format = quality.format,
            bitRate = estimatedPlaybackBitRateKbps(sourceBitRate, quality.maxBitRate),
            sourceBitRate = sourceBitRate,
        ).toLogicalMediaItem()
    }

    init {
        playbackFailureReporter.setOriginalPlaybackSkipHandler(::requestOriginalPlaybackSkip)
        scope.launch {
            playbackFailureReporter.failure.collect {
                controller?.let(::syncState)
            }
        }
        scope.launch {
            streamCacheRepository.observeCacheVersion().collect {
                if (it > 0L) cacheReady = true
                controller?.let(::syncState)
            }
        }
        scope.launch {
            while (isActive) {
                refreshStreamCacheProgress()
                delay(STREAM_CACHE_PROGRESS_REFRESH_MS)
            }
        }
        scope.launch {
            playbackPreferencesRepository.observePreferences().collect { preferences ->
                mutablePlaybackState.update { state ->
                    state.copy(preferences = preferences)
                }
                controller?.let(::syncState)
            }
        }
        scope.launch {
            networkTypeProvider.networkType.collect {
                controller?.let(::syncState)
            }
        }
        scope.launch {
            runCatching { ensureControllerConnected() }
            while (isActive) {
                controller?.let { activeController ->
                    if (syncExternalShuffleState(activeController)) {
                        syncState(activeController)
                    } else {
                        syncProgress(activeController)
                    }
                }
                delay(if (mutablePlaybackState.value.isPlaying) 500L else 1_000L)
            }
        }
    }

    override suspend fun playSong(
        serverId: Long,
        song: Song,
    ) {
        playQueue(
            serverId = serverId,
            songs = listOf(song),
            startIndex = 0,
        )
    }

    override suspend fun playCachedSong(song: CachedSong) {
        playCachedQueue(
            songs = listOf(song),
            startIndex = 0,
        )
    }

    override suspend fun playQueue(
        serverId: Long,
        songs: List<Song>,
        startIndex: Int,
    ) {
        require(songs.isNotEmpty()) { "Playback queue cannot be empty." }
        startDeferredQueue(queueRequests.begin(), serverId, songs, startIndex, inheritShuffle = true)
    }

    private suspend fun startDeferredQueue(
        requestId: Long,
        serverId: Long,
        songs: List<Song>,
        startIndex: Int,
        inheritShuffle: Boolean,
    ) {
        val safeStartIndex = startIndex.coerceIn(songs.indices)
        val startSong = songs[safeStartIndex]
        val preferredQuality = playbackQuality(serverId)
        val startCachedSong = cachedSongRepository.getPlayableCachedSong(serverId, startSong.id, preferredQuality)
        val startMediaItem = startSong.toPreferredMediaItem(
            serverId = serverId,
            preferredQuality = preferredQuality,
            cachedSong = startCachedSong,
        )
        val pendingVisualQueue = if (songs.size > 1) {
            withContext(defaultDispatcher) {
                songs.toPendingQueueItems(serverId, preferredQuality)
            }
        } else {
            emptyList()
        }

        withController { activeController ->
            if (endpointSelector.isRemoved(serverId)) return@withController
            val generation = replaceQueue(requestId) ?: return@withController
            val shouldRestoreShuffle = inheritShuffle && (shuffleDisplayOrder != null || activeController.shuffleModeEnabled)
            val deferredShuffleSeed = if (shouldRestoreShuffle) System.nanoTime() else 0L
            pendingDeferredShuffleEnabled = if (songs.size > 1) shouldRestoreShuffle else null
            pendingDeferredShuffleSeed = deferredShuffleSeed
            pendingDeferredShuffleAnchorIndex = safeStartIndex
            pendingDeferredQueue = if (songs.size > 1) {
                PendingDeferredQueue(
                    generation = generation,
                    serverId = serverId,
                    songs = songs,
                    visualQueue = pendingVisualQueue,
                    startIndex = safeStartIndex,
                    preferredQuality = preferredQuality,
                    restoreShuffle = shouldRestoreShuffle,
                    shuffleSeedForQueue = deferredShuffleSeed,
                )
            } else {
                null
            }
            shuffleDisplayOrder = null
            activeController.shuffleModeEnabled = false
            if (shouldRestoreShuffle && songs.size > 1) {
                shuffleSeed = deferredShuffleSeed
                shuffleAnchorIndex = safeStartIndex
            }
            // The previous queue is no longer authoritative. Persist the new shuffle only after
            // the service has acknowledged the fully resolved replacement queue.
            persistShuffleState()
            activeController.setMediaItem(startMediaItem.withPlaybackQueueGeneration(generation))
            activeController.prepare()
            activeController.play()
            syncState(activeController)
            if (songs.size > 1) {
                scheduleDeferredQueueLoad(
                    generation = generation,
                    serverId = serverId,
                    songs = songs.toList(),
                    startIndex = safeStartIndex,
                    preferredQuality = preferredQuality,
                    restoreShuffle = shouldRestoreShuffle,
                    shuffleSeedForQueue = deferredShuffleSeed,
                )
            }
        }
    }

    override suspend fun playLibraryQueue(
        serverId: Long,
        songs: List<Song>,
        startIndex: Int,
        libraryOffset: Int,
    ) {
        require(songs.isNotEmpty()) { "Playback queue cannot be empty." }
        val safeStartIndex = startIndex.coerceIn(songs.indices)
        val safeLibraryOffset = libraryOffset.coerceAtLeast(0)
        startLibraryQueue(
            requestId = queueRequests.begin(),
            serverId = serverId,
            seedSongs = songs,
            currentLibraryIndex = safeLibraryOffset + safeStartIndex,
            libraryOffset = safeLibraryOffset,
            positionMs = C.TIME_UNSET,
            playWhenReady = true,
        )
    }

    override suspend fun restoreLibraryQueue(
        serverId: Long,
        songs: List<Song>,
        currentLibraryIndex: Int,
        libraryOffset: Int,
        positionMs: Long,
    ) {
        if (songs.isEmpty()) return
        val requestId = queueRequests.begin()
        // If a shuffle order was persisted, the queue was effectively concrete (enabling shuffle
        // cancels virtual windowing), so restore it as a plain queue to re-apply the saved shuffle
        // instead of dropping it and wiping the saved state.
        val savedShuffle = playbackPreferencesRepository.getShuffleState()
        if (savedShuffle != null && (savedShuffle.queueIdentity == null ||
            savedShuffle.queueIdentity == shuffleQueueIdentity(songs.map { ShuffleQueueItemIdentity(serverId, it.id) }))
        ) {
            val safeOffset = libraryOffset.coerceAtLeast(0)
            restoreConcreteQueue(
                requestId = requestId,
                saved = savedShuffle,
                serverId = serverId,
                songs = songs,
                startIndex = (currentLibraryIndex.coerceAtLeast(0) - safeOffset).coerceIn(songs.indices),
                positionMs = positionMs.coerceAtLeast(0L),
            )
            return
        }
        startLibraryQueue(
            requestId = requestId,
            serverId = serverId,
            seedSongs = songs,
            currentLibraryIndex = currentLibraryIndex.coerceAtLeast(0),
            libraryOffset = libraryOffset.coerceAtLeast(0),
            positionMs = positionMs.coerceAtLeast(0L),
            playWhenReady = false,
        )
    }

    private suspend fun startLibraryQueue(
        requestId: Long,
        serverId: Long,
        seedSongs: List<Song>,
        currentLibraryIndex: Int,
        libraryOffset: Int,
        positionMs: Long,
        playWhenReady: Boolean,
    ) {
        val preferredQuality = playbackQuality(serverId)
        val preferredStart = (currentLibraryIndex - VIRTUAL_QUEUE_KEEP_BEFORE).coerceAtLeast(0)
        val page = getLibrarySongsPage(
            serverId = serverId,
            limit = VIRTUAL_QUEUE_INITIAL_LOAD_SIZE,
            offset = preferredStart,
            isCurrent = { queueRequests.isLatest(requestId) },
        )
        if (!queueRequests.isLatest(requestId)) return
        val window = page.reconcileWindow(preferredStart, currentLibraryIndex, seedSongs, libraryOffset)
        if (window.libraryStart == null && playWhenReady) {
            startDeferredQueue(requestId, serverId, window.songs, window.selectedIndex, inheritShuffle = false)
            return
        }
        val mediaItems = buildMediaItems(
            serverId = serverId,
            songs = window.songs,
            preferredQuality = preferredQuality,
            libraryStartIndex = window.libraryStart,
        )

        withController { activeController ->
            if (endpointSelector.isRemoved(serverId)) return@withController
            val generation = replaceQueue(requestId) ?: return@withController
            virtualQueue = window.libraryStart?.let { start ->
                ActiveVirtualQueue(
                    generation = generation,
                    serverId = serverId,
                    windowStart = start,
                    itemCount = mediaItems.size,
                    hasMoreBefore = start > 0,
                    hasMoreAfter = window.hasMoreAfter,
                    logicalItemCount = (start + mediaItems.size).takeUnless { window.hasMoreAfter },
                )
            }
            shuffleDisplayOrder = null
            activeController.shuffleModeEnabled = false
            persistShuffleState()
            activeController.setMediaItems(mediaItems.withPlaybackQueueGeneration(generation), window.selectedIndex, positionMs)
            activeController.prepare()
            activeController.playWhenReady = playWhenReady
            syncState(activeController)
            maybeScheduleVirtualQueueWindowUpdate(activeController)
        }
    }

    private fun replaceQueue(requestId: Long): Long? {
        if (!queueRequests.commit(requestId)) return null
        cancelVirtualQueue()
        return beginDeferredQueueLoad()
    }

    private fun beginDeferredQueueLoad(): Long {
        deferredQueueJob?.cancel()
        deferredQueueJob = null
        pendingDeferredQueue = null
        pendingDeferredShuffleEnabled = null
        pendingDeferredShuffleSeed = 0L
        pendingDeferredShuffleAnchorIndex = 0
        queueLoadGeneration += 1
        return queueLoadGeneration
    }

    private fun cancelDeferredQueueLoad(clearPendingShuffleState: Boolean = false) {
        val shouldClearShuffleState = clearPendingShuffleState && pendingDeferredShuffleEnabled != null
        beginDeferredQueueLoad()
        if (shouldClearShuffleState) {
            persistShuffleState()
        }
    }

    private fun cancelVirtualQueue() {
        virtualQueueUpdateJob?.cancel()
        virtualQueueUpdateJob = null
        virtualQueue = null
    }

    private fun detachLibraryQueue() {
        val queue = virtualQueue ?: return
        cancelVirtualQueue()
        controller?.sendCustomCommand(
            SessionCommand(SakiPlaybackService.ACTION_DETACH_LIBRARY_QUEUE, Bundle.EMPTY),
            Bundle().apply { putLong(SakiPlaybackService.EXTRA_LIBRARY_GENERATION, queue.generation) },
        )
    }

    private fun scheduleDeferredQueueLoad(
        generation: Long,
        serverId: Long,
        songs: List<Song>,
        startIndex: Int,
        preferredQuality: StreamQuality,
        restoreShuffle: Boolean,
        shuffleSeedForQueue: Long,
    ) {
        val currentSongId = songs[startIndex].id
        deferredQueueJob = scope.launch {
            var activeShuffleRequestId: String? = null
            var shuffleStatePublished = false
            try {
                val built = buildDeferredQueueItems(
                    serverId = serverId,
                    songs = songs,
                    startIndex = startIndex,
                    preferredQuality = preferredQuality,
                )
                withController { activeController ->
                    if (generation != queueLoadGeneration) return@withController
                    if (activeController.mediaItemCount != 1) return@withController
                    val request = activeController.currentMediaItem?.toPlaybackRequestOrNull()
                    if (request?.serverId != serverId || request.songId != currentSongId) return@withController
                    // Removals during construction refer to occurrences, including duplicate songs.
                    val pending = pendingDeferredQueue ?: return@withController
                    val retained = pending.retainedIndices
                    val deferredItems = if (retained == null) built else DeferredQueueItems(
                        before = retained.takeWhile { it < startIndex }.map { built.before[it] },
                        after = retained.dropWhile { it <= startIndex }.map { built.after[it - startIndex - 1] },
                    )
                    if (deferredItems.before.isNotEmpty()) {
                        activeController.addMediaItems(
                            0,
                            deferredItems.before.withPlaybackQueueGeneration(generation),
                        )
                    }
                    if (deferredItems.after.isNotEmpty()) {
                        activeController.addMediaItems(
                            deferredItems.after.withPlaybackQueueGeneration(generation),
                        )
                    }
                    if (activeController.currentMediaItem?.toPlaybackRequestOrNull()?.songId != currentSongId) {
                        return@withController
                    }

                    val fullQueueSize = activeController.mediaItemCount
                    val currentIndex = activeController.currentMediaItemIndex
                    val enableShuffle = pendingDeferredShuffleEnabled ?: restoreShuffle
                    val pendingShuffleSeed = pendingDeferredShuffleSeed
                    val pendingShuffleAnchor = pendingDeferredShuffleAnchorIndex
                    var shouldPersistShuffleState = false
                    if (enableShuffle && fullQueueSize > 1 && currentIndex in 0 until fullQueueSize) {
                        shuffleSeed = pendingShuffleSeed.takeUnless { it == 0L }
                            ?: shuffleSeedForQueue.takeUnless { it == 0L }
                            ?: System.nanoTime()
                        // The seed and anchor together identify the pending shuffle permutation.
                        // Automatic recovery may start playback from a later item, but must not
                        // regenerate the queue around that item or revisit already-failed tracks.
                        shuffleAnchorIndex = pendingShuffleAnchor.coerceIn(0, fullQueueSize - 1)
                        val requestId = UUID.randomUUID().toString()
                        activeShuffleRequestId = requestId
                        val shuffleRequest = sendShuffleOrderToService(
                            controller = activeController,
                            count = fullQueueSize,
                            seed = shuffleSeed,
                            anchor = shuffleAnchorIndex,
                            requestId = requestId,
                        )
                        if (generation != queueLoadGeneration) {
                            cancelShuffleOrderInService(
                                activeController,
                                shuffleRequest.requestId,
                            )
                            return@withController
                        }
                        if (shuffleRequest.applied) {
                            shuffleDisplayOrder = SakiShuffleOrder(
                                fullQueueSize,
                                shuffleSeed,
                                shuffleAnchorIndex,
                            ).toDisplayOrder()
                            shouldPersistShuffleState = true
                            shuffleStatePublished = true
                        }
                    } else {
                        activeController.shuffleModeEnabled = false
                        shuffleDisplayOrder = null
                        shouldPersistShuffleState = true
                    }
                    pending.removal?.let { removal ->
                        val removed = removal.resolvedItem(built.before, built.after)
                        val restoreOrder = pendingDeferredShuffleEnabled == true &&
                            (shuffleStatePublished || fullQueueSize == 1)
                        removal.expandedUndo = concreteQueueUndo(
                            activeController,
                            removal.playerIndex,
                            removed.withPlaybackQueueGeneration(generation),
                            if (restoreOrder) RemovedShuffle(pendingShuffleSeed, removal.restoredAnchor) else null,
                        )
                    }
                    pendingDeferredShuffleEnabled = null
                    pendingDeferredShuffleSeed = 0L
                    pendingDeferredShuffleAnchorIndex = 0
                    pendingDeferredQueue = null
                    if (shouldPersistShuffleState) persistShuffleState()
                    syncState(activeController)
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                // Keep the already-started track playing if deferred queue expansion fails.
            } finally {
                if (!shuffleStatePublished) {
                    activeShuffleRequestId?.let { requestId ->
                        withContext(NonCancellable) {
                            runCatching {
                                withController { activeController ->
                                    cancelShuffleOrderInService(activeController, requestId)
                                }
                            }
                        }
                    }
                }
                // Only the active deferred load may clear pending state. Cancelled or stale loads
                // have a newer generation, and must leave the newer playback request alone.
                if (generation == queueLoadGeneration) {
                    val expansionFailed = pendingDeferredQueue != null
                    deferredQueueJob = null
                    pendingDeferredQueue = null
                    pendingDeferredShuffleEnabled = null
                    pendingDeferredShuffleSeed = 0L
                    pendingDeferredShuffleAnchorIndex = 0
                    if (expansionFailed) controller?.let(::syncState)
                }
            }
        }
    }

    private suspend fun buildDeferredQueueItems(
        serverId: Long,
        songs: List<Song>,
        startIndex: Int,
        preferredQuality: StreamQuality,
    ): DeferredQueueItems = withContext(defaultDispatcher) {
        val cachedSongsById = cachedSongRepository.getPlayableCachedSongs(serverId, preferredQuality)
        val before = ArrayList<MediaItem>(startIndex)
        for (index in 0 until startIndex) {
            currentCoroutineContext().ensureActive()
            val song = songs[index]
            before += song.toPreferredMediaItem(
                serverId = serverId,
                preferredQuality = preferredQuality,
                cachedSong = cachedSongsById[song.id],
            )
        }

        val after = ArrayList<MediaItem>((songs.lastIndex - startIndex).coerceAtLeast(0))
        for (index in (startIndex + 1)..songs.lastIndex) {
            currentCoroutineContext().ensureActive()
            val song = songs[index]
            after += song.toPreferredMediaItem(
                serverId = serverId,
                preferredQuality = preferredQuality,
                cachedSong = cachedSongsById[song.id],
            )
        }
        DeferredQueueItems(before = before, after = after)
    }

    private data class DeferredQueueItems(
        val before: List<MediaItem>,
        val after: List<MediaItem>,
    )

    private data class ActiveVirtualQueue(
        val generation: Long,
        val serverId: Long,
        val windowStart: Int,
        val itemCount: Int,
        val hasMoreBefore: Boolean,
        val hasMoreAfter: Boolean,
        val logicalItemCount: Int?,
    )

    private data class PendingDeferredQueue(
        val generation: Long,
        val serverId: Long,
        val songs: List<Song>,
        val visualQueue: List<PlaybackQueueItem>,
        val startIndex: Int,
        val preferredQuality: StreamQuality,
        val restoreShuffle: Boolean,
        val shuffleSeedForQueue: Long,
        val buildSongs: List<Song> = songs,
        val retainedIndices: List<Int>? = null,
        val removal: PendingRemoval? = null,
    ) {
        val currentSongId: String = songs[startIndex].id
    }

    private data class RemovedShuffle(val seed: Long, val anchor: Int, val order: List<Int>? = null)

    private fun List<Song>.toPendingQueueItems(
        serverId: Long,
        preferredQuality: StreamQuality,
    ): List<PlaybackQueueItem> = map { song ->
        song.toPendingQueueItem(serverId, preferredQuality)
    }

    private fun Song.toPendingQueueItem(
        serverId: Long,
        preferredQuality: StreamQuality,
    ): PlaybackQueueItem {
        return PlaybackQueueItem(
            mediaId = id,
            songId = id,
            title = title,
            artist = artist,
            artistId = artistId,
            artists = artists,
            album = album,
            albumId = albumId,
            artworkUri = null,
            serverId = serverId,
            coverArtId = coverArtId,
            coverArtPath = null,
            localPath = null,
            qualityLabel = preferredQuality.label,
            isCached = false,
            suffix = suffix,
            bitRateKbps = estimatedPlaybackBitRateKbps(bitRate, preferredQuality.maxBitRate),
            sourceBitRateKbps = bitRate,
            requestedMaxBitRateKbps = preferredQuality.maxBitRate,
            sampleRate = sampleRate,
            contentType = contentType,
        )
    }

    private fun pendingNavigationOrder(pending: PendingDeferredQueue): List<Int>? {
        val enableShuffle = pendingDeferredShuffleEnabled ?: pending.restoreShuffle
        if (!enableShuffle || pending.visualQueue.size <= 1) return null
        val seed = pendingDeferredShuffleSeed.takeUnless { it == 0L }
            ?: pending.shuffleSeedForQueue.takeUnless { it == 0L }
            ?: return null
        val anchor = pendingDeferredShuffleAnchorIndex.coerceIn(pending.visualQueue.indices)
        return SakiShuffleOrder(pending.visualQueue.size, seed, anchor).toDisplayOrder()
    }

    private suspend fun requestOriginalPlaybackSkip(
        failedItem: PlaybackRecoveryItemKey,
        failureCount: Int,
    ): Boolean = withController { activeController ->
        val currentRequest = activeController.currentMediaItem?.toPlaybackRequestOrNull()
            ?: return@withController false
        if (
            currentRequest.serverId != failedItem.serverId ||
            currentRequest.songId != failedItem.songId
        ) {
            return@withController false
        }

        val pending = pendingDeferredQueue
            ?.takeIf { queue ->
                queue.serverId == failedItem.serverId &&
                    queue.currentSongId == failedItem.songId &&
                    activeController.mediaItemCount == 1
            }
        if (pending != null) {
            return@withController skipPendingQueueFailure(
                activeController = activeController,
                pending = pending,
                failedItem = failedItem,
                failureCount = failureCount,
            )
        }

        val activeVirtualQueue = virtualQueue
            ?.takeIf { queue ->
                queue.serverId == failedItem.serverId &&
                    !activeController.shuffleModeEnabled &&
                    activeController.mediaItemCount == queue.itemCount &&
                    currentRequest.queueSource == PLAYBACK_QUEUE_SOURCE_LIBRARY_SONGS
            }
        if (activeVirtualQueue != null) {
            return@withController skipVirtualQueueFailure(
                activeController = activeController,
                failedItem = failedItem,
                failureCount = failureCount,
                activeVirtualQueue = activeVirtualQueue,
            )
        }

        skipConcreteQueueFailure(
            activeController = activeController,
            failureCount = failureCount,
            logicalQueueSize = activeController.mediaItemCount,
        )
    }

    private suspend fun skipPendingQueueFailure(
        activeController: MediaController,
        pending: PendingDeferredQueue,
        failedItem: PlaybackRecoveryItemKey,
        failureCount: Int,
    ): Boolean {
        if (!canContinueOriginalPlaybackSkip(failureCount, pending.songs.size)) return false
        val displayOrder = pendingNavigationOrder(pending)
        val currentDisplayIndex = displayOrder
            ?.indexOf(pending.startIndex)
            ?.takeIf { index -> index >= 0 }
            ?: pending.startIndex
        val targetDisplayIndex = nextPendingQueueDisplayIndex(
            currentDisplayIndex = currentDisplayIndex,
            queueSize = pending.songs.size,
            repeatMode = activeController.repeatMode,
        ) ?: return false
        val wasPlaying = activeController.playWhenReady

        if (
            skipToPendingDeferredQueueItem(
                index = targetDisplayIndex,
                resumePlayback = wasPlaying,
                isFailureRecovery = true,
            )
        ) {
            return true
        }

        val currentRequest = activeController.currentMediaItem?.toPlaybackRequestOrNull()
            ?: return false
        if (
            currentRequest.serverId != failedItem.serverId ||
            currentRequest.songId != failedItem.songId
        ) {
            return false
        }
        return skipConcreteQueueFailure(
            activeController = activeController,
            failureCount = failureCount,
            logicalQueueSize = pending.songs.size,
        )
    }

    private fun skipConcreteQueueFailure(
        activeController: MediaController,
        failureCount: Int,
        logicalQueueSize: Int,
    ): Boolean {
        val currentIndex = activeController.currentMediaItemIndex
        if (
            currentIndex == C.INDEX_UNSET ||
            !canContinueOriginalPlaybackSkip(failureCount, logicalQueueSize)
        ) {
            return false
        }
        val navigationRepeatMode = if (activeController.repeatMode == Player.REPEAT_MODE_ONE) {
            Player.REPEAT_MODE_ALL
        } else {
            activeController.repeatMode
        }
        val nextIndex = activeController.currentTimeline.getNextWindowIndex(
            currentIndex,
            navigationRepeatMode,
            activeController.shuffleModeEnabled,
        )
        if (nextIndex == C.INDEX_UNSET || nextIndex == currentIndex) return false
        return moveToRecoveryTarget(activeController, nextIndex)
    }

    private suspend fun skipVirtualQueueFailure(
        activeController: MediaController,
        failedItem: PlaybackRecoveryItemKey,
        failureCount: Int,
        activeVirtualQueue: ActiveVirtualQueue,
    ): Boolean {
        while (true) {
            val latestVirtualQueue = virtualQueue
                ?.takeIf { queue -> queue.generation == activeVirtualQueue.generation }
                ?: return false
            val currentIndex = activeController.currentMediaItemIndex
            if (currentIndex == C.INDEX_UNSET) return false
            val logicalItemCount = latestVirtualQueue.logicalItemCount
                ?: (latestVirtualQueue.windowStart + latestVirtualQueue.itemCount)
                    .takeIf { !latestVirtualQueue.hasMoreAfter }
            when (
                planVirtualQueueRecovery(
                    failureCount = failureCount,
                    logicalItemCount = logicalItemCount,
                    hasNextInWindow = currentIndex < activeController.mediaItemCount - 1,
                    hasMoreAfter = latestVirtualQueue.hasMoreAfter,
                    repeatEnabled = activeController.repeatMode != Player.REPEAT_MODE_OFF,
                )
            ) {
                VirtualQueueRecoveryAction.ADVANCE_IN_WINDOW -> {
                    return moveToRecoveryTarget(activeController, currentIndex + 1)
                }
                VirtualQueueRecoveryAction.EXTEND_FORWARD -> {
                    val previousWindowEnd = latestVirtualQueue.windowStart + latestVirtualQueue.itemCount
                    if (!manualWindowUpdate { extendVirtualQueueAfter(latestVirtualQueue.generation) }) return false
                    val extendedQueue = virtualQueue
                        ?.takeIf { queue -> queue.generation == latestVirtualQueue.generation }
                        ?: return false
                    val currentWindowEnd = extendedQueue.windowStart + extendedQueue.itemCount
                    if (
                        currentWindowEnd == previousWindowEnd &&
                        extendedQueue.hasMoreAfter == latestVirtualQueue.hasMoreAfter
                    ) {
                        return false
                    }
                }
                VirtualQueueRecoveryAction.WRAP_TO_START -> {
                    return restartVirtualQueue(
                        activeController = activeController,
                        failedItem = failedItem,
                        activeVirtualQueue = latestVirtualQueue,
                        logicalItemCount = logicalItemCount ?: return false,
                    )
                }
                VirtualQueueRecoveryAction.STOP -> return false
            }

            val currentRequest = activeController.currentMediaItem?.toPlaybackRequestOrNull()
                ?: return false
            if (
                currentRequest.serverId != failedItem.serverId ||
                currentRequest.songId != failedItem.songId
            ) {
                return false
            }
        }
    }

    private suspend fun restartVirtualQueue(
        activeController: MediaController,
        activeVirtualQueue: ActiveVirtualQueue,
        logicalItemCount: Int,
        failedItem: PlaybackRecoveryItemKey? = null,
        automatic: Boolean = false,
    ): Boolean {
        if (virtualQueue !== activeVirtualQueue || activeVirtualQueue.hasMoreAfter) return false
        if (failedItem == null && activeVirtualQueue.windowStart == 0) {
            activeController.seekToDefaultPosition(0)
            syncState(activeController)
            return true
        }
        val loadSize = minOf(VIRTUAL_QUEUE_INITIAL_LOAD_SIZE, logicalItemCount)
        if (loadSize <= 0) return false
        val page = getLibrarySongsPage(
            serverId = activeVirtualQueue.serverId,
            limit = loadSize,
            offset = 0,
            isCurrent = { virtualQueue === activeVirtualQueue },
        )
        if (page.songs.isEmpty()) return false
        val mediaItems = buildMediaItems(
            serverId = activeVirtualQueue.serverId,
            songs = page.songs,
            preferredQuality = playbackQuality(activeVirtualQueue.serverId),
            libraryStartIndex = 0,
        ).withPlaybackQueueGeneration(activeVirtualQueue.generation)
        if (mediaItems.isEmpty()) return false

        val currentRequest = activeController.currentMediaItem?.toPlaybackRequestOrNull()
            ?: return false
        if (virtualQueue !== activeVirtualQueue || activeController.shuffleModeEnabled) return false
        if (failedItem != null) {
            if (currentRequest.serverId != failedItem.serverId || currentRequest.songId != failedItem.songId) return false
            val targetRequest = mediaItems.first().toPlaybackRequestOrNull() ?: return false
            playbackFailureReporter.expectAutomaticSkipTransition(
                PlaybackRecoveryItemKey(targetRequest.serverId, targetRequest.songId),
            )
        } else {
            if (activeController.repeatMode != Player.REPEAT_MODE_ALL ||
                activeController.currentMediaItemIndex != activeVirtualQueue.itemCount - 1 ||
                (automatic && activeController.continuation() != LibraryContinuation.WRAP)
            ) return false
        }
        val wasPlaying = activeController.playWhenReady
        virtualQueue = activeVirtualQueue.copy(
            windowStart = 0,
            itemCount = mediaItems.size,
            hasMoreBefore = false,
            hasMoreAfter = !page.endReached && mediaItems.size < logicalItemCount,
            logicalItemCount = if (page.endReached) mediaItems.size else logicalItemCount,
        )
        activeController.setMediaItems(mediaItems, 0, 0L)
        activeController.prepare()
        activeController.playWhenReady = wasPlaying
        syncState(activeController)
        maybeScheduleVirtualQueueWindowUpdate(activeController)
        return true
    }

    private fun moveToRecoveryTarget(
        activeController: MediaController,
        targetIndex: Int,
    ): Boolean {
        val targetRequest = activeController.getMediaItemAt(targetIndex).toPlaybackRequestOrNull()
            ?: return false
        val wasPlaying = activeController.playWhenReady
        playbackFailureReporter.expectAutomaticSkipTransition(
            PlaybackRecoveryItemKey(targetRequest.serverId, targetRequest.songId),
        )
        activeController.seekToDefaultPosition(targetIndex)
        activeController.prepare()
        activeController.playWhenReady = wasPlaying
        syncState(activeController)
        return true
    }

    private suspend fun buildMediaItems(
        serverId: Long,
        songs: List<Song>,
        preferredQuality: StreamQuality,
        libraryStartIndex: Int? = null,
    ): List<MediaItem> = withContext(defaultDispatcher) {
        if (songs.isEmpty()) return@withContext emptyList()
        val cachedSongsById = cachedSongRepository.getPlayableCachedSongs(
            serverId = serverId,
            songIds = songs.map(Song::id),
            preferredQuality = preferredQuality,
        )
        val mediaItems = ArrayList<MediaItem>(songs.size)
        for ((index, song) in songs.withIndex()) {
            currentCoroutineContext().ensureActive()
            mediaItems += song.toPreferredMediaItem(
                serverId = serverId,
                preferredQuality = preferredQuality,
                cachedSong = cachedSongsById[song.id],
                queueSource = libraryStartIndex?.let { PLAYBACK_QUEUE_SOURCE_LIBRARY_SONGS },
                libraryIndex = libraryStartIndex?.plus(index),
            )
        }
        mediaItems
    }

    private suspend fun getLibrarySongsPage(
        serverId: Long,
        limit: Int,
        offset: Int,
        isCurrent: () -> Boolean,
        revision: Long = nextLibraryRefreshTime(),
    ): LibraryQueuePage = loadLibraryQueuePage(
        limit = limit,
        offline = shouldPreferLocalCache(serverId),
        readCache = {
            libraryCacheRepository.getSongsPage(serverId, limit, offset, requireContiguous = true)
        },
        fetch = {
            subsonicRepository.search(
                serverId = serverId,
                query = "",
                artistCount = 0,
                albumCount = 0,
                songCount = limit,
                songOffset = offset,
            ).data.songs
        },
        save = { songs ->
            libraryCacheRepository.saveSongMetadataPage(
                serverId = serverId,
                songs = songs,
                cachedAt = revision,
                startOrder = offset,
                endReached = songs.size < limit,
            )
        },
        isCurrent = isCurrent,
    )

    private fun Player.continuation(): LibraryContinuation {
        val queue = virtualQueue ?: return LibraryContinuation.NONE
        return libraryContinuation(
            endedAtLastItem = playbackState == Player.STATE_ENDED && !shuffleModeEnabled &&
                mediaItemCount == queue.itemCount && currentMediaItemIndex == queue.itemCount - 1,
            playWhenReady = playWhenReady,
            hasMoreAfter = queue.hasMoreAfter,
            repeatMode = repeatMode,
        )
    }

    private fun maybeScheduleVirtualQueueWindowUpdate(player: Player, retryAfterFailure: Boolean = false) {
        val currentVirtualQueue = virtualQueue ?: return
        if (virtualQueueUpdateJob?.isActive == true) return
        if (player.playbackState == Player.STATE_ENDED && !player.playWhenReady) return
        if (player.shuffleModeEnabled) return
        if (player.mediaItemCount != currentVirtualQueue.itemCount) return

        val playerIndex = player.currentMediaItemIndex
            .takeUnless { it == C.INDEX_UNSET }
            ?: return
        val shouldLoadBefore = currentVirtualQueue.hasMoreBefore && playerIndex <= VIRTUAL_QUEUE_PRELOAD_THRESHOLD
        val shouldLoadAfter = player.continuation() == LibraryContinuation.WRAP ||
            (currentVirtualQueue.hasMoreAfter && player.mediaItemCount - playerIndex - 1 <= VIRTUAL_QUEUE_PRELOAD_THRESHOLD)
        if (!shouldLoadBefore && !shouldLoadAfter) return

        val generation = currentVirtualQueue.generation
        virtualQueueUpdateJob = scope.launch {
            if (shouldLoadBefore && player.continuation() == LibraryContinuation.NONE) extendVirtualQueueBefore(generation)
            if (shouldLoadAfter || player.continuation() != LibraryContinuation.NONE) {
                // At the end of a window there may be no further player events. While
                // offline, wait for the endpoint probe instead of polling the library.
                val backoffMs = longArrayOf(2_000L, 5_000L, 15_000L, 60_000L)
                var attempt = if (retryAfterFailure) 1 else 0
                while (isActive) {
                    if (attempt > 0) {
                        if (shouldPreferLocalCache(currentVirtualQueue.serverId)) {
                            endpointSelector.probeVersion.first { !shouldPreferLocalCache(currentVirtualQueue.serverId) }
                        } else {
                            delay(backoffMs[(attempt - 1).coerceAtMost(backoffMs.lastIndex)])
                        }
                    }
                    val latest = virtualQueue ?: break
                    if (latest.generation != generation ||
                        player.shuffleModeEnabled || player.mediaItemCount != latest.itemCount ||
                        player.mediaItemCount - player.currentMediaItemIndex - 1 > VIRTUAL_QUEUE_PRELOAD_THRESHOLD ||
                        (attempt > 0 && !player.playWhenReady)
                    ) break
                    if (!latest.hasMoreAfter) {
                        if (player.continuation() != LibraryContinuation.WRAP) break
                        val activeController = controller ?: break
                        val count = latest.windowStart + latest.itemCount
                        if (restartVirtualQueue(activeController, latest, count, automatic = true)) break
                        attempt++
                        continue
                    }
                    extendVirtualQueueAfter(generation, continueAtEnd = true)
                    val updated = virtualQueue ?: break
                    if (updated.generation != generation) break
                    if (!updated.hasMoreAfter) {
                        if (player.continuation() != LibraryContinuation.WRAP) break
                        attempt = 0
                        continue
                    }
                    attempt = if (updated.windowStart + updated.itemCount > latest.windowStart + latest.itemCount) {
                        0
                    } else {
                        attempt + 1
                    }
                }
            }
        }
    }

    private suspend fun manualWindowUpdate(update: suspend () -> Unit): Boolean = coroutineScope {
        virtualQueueUpdateJob?.cancel()
        val job = launch(start = CoroutineStart.LAZY) { update() }
        virtualQueueUpdateJob = job
        try {
            job.join()
            !job.isCancelled
        } finally {
            if (virtualQueueUpdateJob === job) virtualQueueUpdateJob = null
        }
    }

    private suspend fun prepareVirtualQueueForMove(activeController: MediaController, direction: Int): Boolean {
        val currentVirtualQueue = virtualQueue ?: return true
        if (activeController.shuffleModeEnabled) return true
        if (activeController.mediaItemCount != currentVirtualQueue.itemCount) return false
        val currentIndex = activeController.currentMediaItemIndex
            .takeUnless { it == C.INDEX_UNSET }
            ?: return false
        val loadNext = direction > 0 && currentIndex == currentVirtualQueue.itemCount - 1 &&
            (currentVirtualQueue.hasMoreAfter || activeController.repeatMode == Player.REPEAT_MODE_ALL)
        val loadPrevious = direction < 0 && currentVirtualQueue.hasMoreBefore && currentIndex == 0
        if (!loadNext && !loadPrevious) return true
        var wrapping = false
        val completed = manualWindowUpdate {
            if (loadNext) {
                extendVirtualQueueAfter(currentVirtualQueue.generation)
                val updated = virtualQueue ?: return@manualWindowUpdate
                if (!updated.hasMoreAfter && activeController.currentMediaItemIndex == updated.itemCount - 1 &&
                    activeController.repeatMode == Player.REPEAT_MODE_ALL
                ) {
                    wrapping = true
                    restartVirtualQueue(activeController, updated, updated.windowStart + updated.itemCount)
                }
            } else {
                extendVirtualQueueBefore(currentVirtualQueue.generation)
            }
        }
        if (!completed) return false
        if (wrapping) {
            maybeScheduleVirtualQueueWindowUpdate(activeController, retryAfterFailure = true)
            return false
        }
        val latest = virtualQueue ?: return false
        if (latest.generation != currentVirtualQueue.generation ||
            latest.windowStart + activeController.currentMediaItemIndex != currentVirtualQueue.windowStart + currentIndex
        ) return false
        // Never wrap a temporarily incomplete window as if it were the entire library.
        val canMove = if (loadNext) {
            !latest.hasMoreAfter || activeController.currentMediaItemIndex < latest.itemCount - 1
        } else {
            !latest.hasMoreBefore || activeController.currentMediaItemIndex > 0
        }
        if (!canMove && loadNext) {
            maybeScheduleVirtualQueueWindowUpdate(activeController, retryAfterFailure = true)
        }
        return canMove
    }

    private suspend fun extendVirtualQueueAfter(generation: Long, continueAtEnd: Boolean = false) {
        val currentVirtualQueue = virtualQueue
            ?.takeIf { queue -> queue.generation == generation && queue.hasMoreAfter }
            ?: return
        val offset = currentVirtualQueue.windowStart + currentVirtualQueue.itemCount
        val page = getLibrarySongsPage(
            serverId = currentVirtualQueue.serverId,
            limit = VIRTUAL_QUEUE_PAGE_SIZE,
            offset = offset,
            isCurrent = { virtualQueue === currentVirtualQueue },
        )
        val songs = page.songs
        if (songs.isEmpty()) {
            if (!page.endReached) return
            updateVirtualQueue(generation) { queue ->
                if (queue.windowStart + queue.itemCount != offset) return@updateVirtualQueue queue
                queue.copy(
                    hasMoreAfter = false,
                    logicalItemCount = offset,
                )
            }
            return
        }

        val mediaItems = buildMediaItems(
            serverId = currentVirtualQueue.serverId,
            songs = songs,
            preferredQuality = playbackQuality(currentVirtualQueue.serverId),
            libraryStartIndex = offset,
        ).withPlaybackQueueGeneration(generation)
        withController { activeController ->
            val latest = virtualQueue
                ?.takeIf { queue ->
                    queue.generation == generation &&
                        !activeController.shuffleModeEnabled &&
                        activeController.mediaItemCount == queue.itemCount &&
                        offset == queue.windowStart + queue.itemCount
                }
                ?: return@withController
            val waitingAtEnd = continueAtEnd && activeController.continuation() == LibraryContinuation.EXTEND
            activeController.addMediaItems(mediaItems)
            virtualQueue = latest.copy(
                itemCount = latest.itemCount + mediaItems.size,
                hasMoreAfter = !page.endReached,
                logicalItemCount = (offset + mediaItems.size).takeIf { page.endReached },
            )
            if (waitingAtEnd) activeController.seekToDefaultPosition(latest.itemCount)
            trimVirtualQueueBeforeIfNeeded(activeController)
            syncState(activeController)
        }
    }

    private suspend fun extendVirtualQueueBefore(generation: Long) {
        val currentVirtualQueue = virtualQueue
            ?.takeIf { queue -> queue.generation == generation && queue.hasMoreBefore }
            ?: return
        val offset = (currentVirtualQueue.windowStart - VIRTUAL_QUEUE_PAGE_SIZE).coerceAtLeast(0)
        val limit = currentVirtualQueue.windowStart - offset
        if (limit <= 0) {
            updateVirtualQueue(generation) { queue -> queue.copy(hasMoreBefore = false) }
            return
        }

        val page = getLibrarySongsPage(
            serverId = currentVirtualQueue.serverId,
            limit = limit,
            offset = offset,
            isCurrent = { virtualQueue === currentVirtualQueue },
        )
        val songs = page.songs
        if (songs.size != limit) {
            if (page.endReached) updateVirtualQueue(generation) { queue ->
                if (queue.windowStart == currentVirtualQueue.windowStart) queue.copy(hasMoreBefore = false) else queue
            }
            return
        }

        val mediaItems = buildMediaItems(
            serverId = currentVirtualQueue.serverId,
            songs = songs,
            preferredQuality = playbackQuality(currentVirtualQueue.serverId),
            libraryStartIndex = offset,
        ).withPlaybackQueueGeneration(generation)
        withController { activeController ->
            val latest = virtualQueue
                ?.takeIf { queue ->
                    queue.generation == generation &&
                        !activeController.shuffleModeEnabled &&
                        activeController.mediaItemCount == queue.itemCount &&
                        queue.windowStart == currentVirtualQueue.windowStart
                }
                ?: return@withController
            activeController.addMediaItems(0, mediaItems)
            virtualQueue = latest.copy(
                windowStart = offset,
                itemCount = latest.itemCount + mediaItems.size,
                hasMoreBefore = offset > 0,
            )
            trimVirtualQueueAfterIfNeeded(activeController)
            syncState(activeController)
        }
    }

    private suspend fun updateVirtualQueue(
        generation: Long,
        transform: (ActiveVirtualQueue) -> ActiveVirtualQueue,
    ) {
        withController { activeController ->
            val latest = virtualQueue
                ?.takeIf { queue -> queue.generation == generation }
                ?: return@withController
            virtualQueue = transform(latest)
            syncState(activeController)
        }
    }

    private fun trimVirtualQueueBeforeIfNeeded(activeController: MediaController) {
        val currentVirtualQueue = virtualQueue ?: return
        val overflow = activeController.mediaItemCount - VIRTUAL_QUEUE_MAX_SIZE
        if (overflow <= 0) return
        val currentIndex = activeController.currentMediaItemIndex
            .takeUnless { it == C.INDEX_UNSET }
            ?: return
        val removableBefore = (currentIndex - VIRTUAL_QUEUE_KEEP_BEFORE).coerceAtLeast(0)
        val removeCount = minOf(overflow, removableBefore)
        if (removeCount <= 0) return

        activeController.removeMediaItems(0, removeCount)
        virtualQueue = currentVirtualQueue.copy(
            windowStart = currentVirtualQueue.windowStart + removeCount,
            itemCount = currentVirtualQueue.itemCount - removeCount,
            hasMoreBefore = true,
        )
    }

    private fun trimVirtualQueueAfterIfNeeded(activeController: MediaController) {
        val currentVirtualQueue = virtualQueue ?: return
        val overflow = activeController.mediaItemCount - VIRTUAL_QUEUE_MAX_SIZE
        if (overflow <= 0) return
        val currentIndex = activeController.currentMediaItemIndex
            .takeUnless { it == C.INDEX_UNSET }
            ?: return
        val removableAfter = (activeController.mediaItemCount - currentIndex - VIRTUAL_QUEUE_KEEP_AFTER - 1)
            .coerceAtLeast(0)
        val removeCount = minOf(overflow, removableAfter)
        if (removeCount <= 0) return

        val removeFrom = activeController.mediaItemCount - removeCount
        activeController.removeMediaItems(removeFrom, activeController.mediaItemCount)
        virtualQueue = currentVirtualQueue.copy(
            itemCount = currentVirtualQueue.itemCount - removeCount,
            hasMoreAfter = true,
        )
    }

    override suspend fun restoreQueue(
        serverId: Long,
        songs: List<Song>,
        startIndex: Int,
        positionMs: Long,
    ) {
        if (songs.isEmpty()) return
        val requestId = queueRequests.begin()
        restoreConcreteQueue(requestId, playbackPreferencesRepository.getShuffleState(), serverId, songs, startIndex, positionMs)
    }

    private suspend fun restoreConcreteQueue(
        requestId: Long,
        saved: SavedShuffleState?,
        serverId: Long,
        songs: List<Song>,
        startIndex: Int,
        positionMs: Long,
    ) {
        val mediaItems = buildMediaItems(
            serverId = serverId,
            songs = songs,
            preferredQuality = playbackQuality(serverId),
        )

        withController { activeController ->
            if (endpointSelector.isRemoved(serverId)) return@withController
            val generation = replaceQueue(requestId) ?: return@withController
            shuffleDisplayOrder = null
            val safeStartIndex = startIndex.coerceIn(mediaItems.indices)
            activeController.pause()
            activeController.setMediaItems(mediaItems.withPlaybackQueueGeneration(generation), safeStartIndex, positionMs)
            activeController.prepare()

            // Restore shuffle state if previously saved
            val restoredOrder = saved?.restoreOrder(activeController.toShuffleQueueSnapshot())
            if (restoredOrder != null) {
                shuffleSeed = saved.seed
                shuffleAnchorIndex = restoredOrder.firstIndex
                val shuffleRequest = sendShuffleOrderToService(
                    activeController,
                    mediaItems.size,
                    shuffleSeed,
                    shuffleAnchorIndex,
                    traversal = saved.order,
                )
                if (generation != queueLoadGeneration) {
                    cancelShuffleOrderInService(activeController, shuffleRequest.requestId)
                    return@withController
                }
                if (shuffleRequest.applied) {
                    shuffleDisplayOrder = restoredOrder.toDisplayOrder()
                    persistShuffleState()
                }
            } else {
                activeController.shuffleModeEnabled = false
            }

            syncState(activeController)
        }
    }

    override suspend fun playCachedQueue(
        songs: List<CachedSong>,
        startIndex: Int,
    ) {
        require(songs.isNotEmpty()) { "Playback queue cannot be empty." }
        val requestId = queueRequests.begin()
        val mediaItems = songs.map { song -> song.toCachedMediaItem() }

        withController { activeController ->
            if (songs.any { endpointSelector.isRemoved(it.serverId) }) return@withController
            val generation = replaceQueue(requestId) ?: return@withController
            shuffleDisplayOrder = null
            persistShuffleState()
            val safeStartIndex = startIndex.coerceIn(mediaItems.indices)
            activeController.shuffleModeEnabled = false
            activeController.setMediaItems(mediaItems.withPlaybackQueueGeneration(generation), safeStartIndex, C.TIME_UNSET)
            activeController.prepare()
            activeController.play()
            syncState(activeController)
        }
    }

    override suspend fun addToQueue(
        serverId: Long,
        songs: List<Song>,
    ): Boolean {
        if (songs.isEmpty()) return false
        val queueId = queueRequests.queueId
        val preferredQuality = playbackQuality(serverId)
        val cachedSongsById = cachedSongRepository.getPlayableCachedSongs(serverId, songs.map { it.id }, preferredQuality)
        val mediaItems = songs.map { song ->
            song.toPreferredMediaItem(
                serverId = serverId,
                preferredQuality = preferredQuality,
                cachedSong = cachedSongsById[song.id],
            )
        }

        return withExpandedQueue(queueId, serverId) { activeController ->
            val queueGeneration = activeController.commonPlaybackQueueGeneration()
            activeController.addMediaItems(
                queueGeneration?.let { generation ->
                    mediaItems.withPlaybackQueueGeneration(generation)
                } ?: mediaItems,
            )
            syncState(activeController)
        }
    }

    override suspend fun playNext(
        serverId: Long,
        song: Song,
    ): Boolean {
        val queueId = queueRequests.queueId
        val preferredQuality = playbackQuality(serverId)
        val cachedSong = cachedSongRepository.getPlayableCachedSong(serverId, song.id, preferredQuality)
        val mediaItem = song.toPreferredMediaItem(
            serverId = serverId,
            preferredQuality = preferredQuality,
            cachedSong = cachedSong,
        )

        return withExpandedQueue(queueId, serverId) { activeController ->
            val insertIndex = if (activeController.currentMediaItemIndex == C.INDEX_UNSET) {
                0
            } else {
                activeController.currentMediaItemIndex + 1
            }
            val queuedItem = activeController.commonPlaybackQueueGeneration()
                ?.let(mediaItem::withPlaybackQueueGeneration)
                ?: mediaItem
            activeController.addMediaItem(insertIndex, queuedItem)
            syncState(activeController)
        }
    }

    override suspend fun removeServer(serverId: Long) = withContext(mainDispatcher) {
        val player = controller?.takeIf { it.isConnected } ?: return@withContext
        val queue = List(player.mediaItemCount) { player.getMediaItemAt(it).toPlaybackRequestOrNull()?.serverId }
        val removal = planServerPlaybackRemoval(serverId, player.currentMediaItemIndex, queue)
        if (removal.ranges.isEmpty()) return@withContext
        queueRequests.invalidateCurrentQueue()
        cancelVirtualQueue()
        beginDeferredQueueLoad()
        shuffleDisplayOrder = null
        player.shuffleModeEnabled = false
        persistShuffleState()
        if (removal.pause) player.pause()
        if (removal.ranges.singleOrNull() == queue.indices) {
            player.stop()
            player.clearMediaItems()
        } else {
            removal.ranges.forEach { player.removeMediaItems(it.first, it.last + 1) }
        }
        syncState(player)
    }

    override suspend fun pause() {
        withController { activeController ->
            if (activeController.continuation() != LibraryContinuation.NONE) {
                virtualQueueUpdateJob?.cancel()
                virtualQueueUpdateJob = null
            }
            activeController.pause()
            syncState(activeController)
        }
    }

    override suspend fun resume() {
        withController { activeController ->
            activeController.playerError?.let {
                // Media3 does not retry a failed item, or emit onPlayerError again, from play()
                // alone. Re-prepare so a transient source failure can recover, while retaining a
                // service-originated report for persistent failures such as unsupported cached
                // containers.
                activeController.prepare()
            }
            activeController.play()
            syncState(activeController)
            maybeScheduleVirtualQueueWindowUpdate(activeController)
        }
    }

    override suspend fun skipToNext() {
        withController { activeController ->
            if (!prepareVirtualQueueForMove(activeController, direction = 1)) return@withController
            // With native ShuffleOrder, seekToNext respects shuffle mode
            val nextIndex = activeController.currentMediaItemIndex + 1
            if (!activeController.shuffleModeEnabled && nextIndex < activeController.mediaItemCount) {
                val nextItem = activeController.getMediaItemAt(nextIndex)
                val request = nextItem.toPlaybackRequestOrNull()
                if (request != null && !request.isCached) {
                    val generation = queueLoadGeneration
                    val rebuilt = request.toPreferredMediaItemOrNull()
                    if (generation != queueLoadGeneration || activeController.shuffleModeEnabled ||
                        activeController.currentMediaItemIndex + 1 != nextIndex ||
                        nextIndex >= activeController.mediaItemCount ||
                        activeController.getMediaItemAt(nextIndex).playbackQueueGenerationOrNull() !=
                            nextItem.playbackQueueGenerationOrNull() ||
                        !request.samePlaybackTarget(activeController.getMediaItemAt(nextIndex).toPlaybackRequestOrNull())
                    ) return@withController
                    if (rebuilt != null) {
                        val replacement = nextItem.playbackQueueGenerationOrNull()
                            ?.let { generation -> rebuilt.withPlaybackQueueGeneration(generation) }
                            ?: rebuilt
                        activeController.replaceMediaItem(nextIndex, replacement)
                    }
                }
            }
            // MediaController exposes appended items before the session updates its
            // available commands. Only a sequential library window has a known next index.
            if (virtualQueue != null && !activeController.shuffleModeEnabled &&
                nextIndex in 0 until activeController.mediaItemCount &&
                !activeController.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT) &&
                activeController.isCommandAvailable(Player.COMMAND_SEEK_TO_MEDIA_ITEM)
            ) {
                activeController.seekToDefaultPosition(nextIndex)
            } else {
                activeController.seekToNext()
            }
            syncState(activeController)
        }
    }

    override suspend fun skipToPrevious() {
        withController { activeController ->
            if (activeController.currentPosition > activeController.maxSeekToPreviousPosition) {
                activeController.seekToPrevious()
                syncState(activeController)
                return@withController
            }
            if (!prepareVirtualQueueForMove(activeController, direction = -1)) return@withController
            activeController.seekToPrevious()
            syncState(activeController)
        }
    }

    override suspend fun seekTo(positionMs: Long) {
        withController { activeController ->
            activeController.seekTo(positionMs.coerceAtLeast(0L))
            syncProgress(activeController)
        }
    }

    override suspend fun cycleRepeatMode() {
        withController { activeController ->
            activeController.repeatMode = when (activeController.repeatMode.toRepeatModeSetting().next()) {
                RepeatModeSetting.OFF -> Player.REPEAT_MODE_OFF
                RepeatModeSetting.ONE -> Player.REPEAT_MODE_ONE
                RepeatModeSetting.ALL -> Player.REPEAT_MODE_ALL
            }
            syncState(activeController)
        }
    }

    private fun persistShuffleState() {
        val saved = shuffleDisplayOrder?.let { order ->
            val queue = controller?.toShuffleQueueSnapshot() ?: return
            if (order.size != queue.itemCount) return
            SavedShuffleState(shuffleSeed, shuffleAnchorIndex, queue.identity, order)
        }
        scope.launch {
            if (saved != null) {
                playbackPreferencesRepository.updateShuffleState(saved)
            } else {
                playbackPreferencesRepository.clearShuffleState()
            }
        }
    }

    private suspend fun withExpandedQueue(queueId: Long, serverId: Long, edit: (MediaController) -> Unit): Boolean =
        withController { player ->
            if (!queueRequests.awaitExpansion(queueId) { deferredQueueJob }) return@withController false
            if (endpointSelector.isRemoved(serverId)) return@withController false
            if (restoringShuffleGeneration == queueLoadGeneration) return@withController false
            detachLibraryQueue()
            queueLoadGeneration++
            if (shuffleDisplayOrder != null || player.shuffleModeEnabled) {
                shuffleDisplayOrder = null
                persistShuffleState()
                player.shuffleModeEnabled = false
            }
            edit(player)
            true
        }

    private suspend fun sendShuffleOrderToService(
        controller: MediaController,
        count: Int,
        seed: Long,
        anchor: Int,
        requestId: String = UUID.randomUUID().toString(),
        traversal: List<Int>? = null,
        insertionIndex: Int? = null,
    ): ShuffleOrderRequestResult {
        val queue = controller.toShuffleQueueSnapshot()
        if (queue.itemCount != count) return ShuffleOrderRequestResult.notApplied()
        latestShuffleRequestId = requestId
        val args = Bundle().apply {
            putLong(SakiPlaybackService.EXTRA_SHUFFLE_SEED, seed)
            putInt(SakiPlaybackService.EXTRA_SHUFFLE_ANCHOR, anchor)
            putInt(SakiPlaybackService.EXTRA_SHUFFLE_COUNT, count)
            traversal?.let { putIntArray(SakiPlaybackService.EXTRA_SHUFFLE_ORDER, it.toIntArray()) }
            insertionIndex?.let { putInt(SakiPlaybackService.EXTRA_RESTORED_PLAYER_INDEX, it) }
            putString(SakiPlaybackService.EXTRA_SHUFFLE_QUEUE_IDENTITY, queue.identity)
            queue.generation?.let { generation ->
                putLong(SakiPlaybackService.EXTRA_SHUFFLE_QUEUE_GENERATION, generation)
            }
            putString(SakiPlaybackService.EXTRA_SHUFFLE_REQUEST_ID, requestId)
        }
        val result = controller.sendCustomCommand(
            SessionCommand(SakiPlaybackService.ACTION_SET_SHUFFLE_ORDER, Bundle.EMPTY),
            args,
        ).await(appContext)
        val validatedSnapshot = if (result.resultCode == SessionResult.RESULT_SUCCESS) {
            validateShuffleOrderInService(controller, requestId)
        } else {
            null
        }
        val applied = queue.acceptsAcknowledgement(
            validatedSnapshot, controller.toShuffleQueueSnapshot(), requestId, latestShuffleRequestId,
            controller.shuffleModeEnabled,
        )
        if (!applied && latestShuffleRequestId == requestId) {
            latestShuffleRequestId = null
        }
        if (!applied && insertionIndex == null && result.resultCode == SessionResult.RESULT_SUCCESS) {
            withContext(NonCancellable) {
                cancelShuffleOrderInService(controller, requestId)
            }
        }
        return ShuffleOrderRequestResult(requestId = requestId, applied = applied)
    }

    private suspend fun validateShuffleOrderInService(
        controller: MediaController,
        requestId: String,
    ): ShuffleQueueSnapshot? {
        val result = runCatching {
            controller.sendCustomCommand(
                SessionCommand(SakiPlaybackService.ACTION_VALIDATE_SHUFFLE_ORDER, Bundle.EMPTY),
                Bundle().apply {
                    putString(SakiPlaybackService.EXTRA_SHUFFLE_REQUEST_ID, requestId)
                },
            ).await(appContext)
        }.getOrNull() ?: return null
        if (result.resultCode != SessionResult.RESULT_SUCCESS) return null
        val extras = result.extras
        if (extras.getString(SakiPlaybackService.EXTRA_SHUFFLE_REQUEST_ID) != requestId) return null
        return ShuffleQueueSnapshot(
            itemCount = extras.getInt(SakiPlaybackService.EXTRA_SHUFFLE_COUNT),
            identity = extras.getString(SakiPlaybackService.EXTRA_SHUFFLE_QUEUE_IDENTITY).orEmpty(),
            generation = extras.getLong(SakiPlaybackService.EXTRA_SHUFFLE_QUEUE_GENERATION)
                .takeIf { extras.containsKey(SakiPlaybackService.EXTRA_SHUFFLE_QUEUE_GENERATION) },
        )
    }

    private suspend fun cancelPendingShuffleOrderInService(controller: MediaController): Boolean {
        val requestId = latestShuffleRequestId
        if (requestId == null) {
            controller.shuffleModeEnabled = false
            return true
        }
        return cancelShuffleOrderInService(controller, requestId)
    }

    private suspend fun cancelShuffleOrderInService(
        controller: MediaController,
        requestId: String?,
    ): Boolean {
        requestId ?: return false
        val cancelled = runCatching {
            controller.sendCustomCommand(
                SessionCommand(SakiPlaybackService.ACTION_CANCEL_SHUFFLE_ORDER, Bundle.EMPTY),
                Bundle().apply {
                    putString(SakiPlaybackService.EXTRA_SHUFFLE_REQUEST_ID, requestId)
                },
            ).await(appContext)
        }.getOrNull()?.resultCode == SessionResult.RESULT_SUCCESS
        val isCurrent = latestShuffleRequestId == requestId
        if (cancelled && isCurrent) latestShuffleRequestId = null
        return cancelled && isCurrent
    }

    /** Map display index (in shuffle order) to player index. */
    private fun displayToPlayer(displayIndex: Int): Int =
        shuffleDisplayOrder?.getOrNull(displayIndex) ?: displayIndex

    /** Map player index to display index (in shuffle order). */
    private fun playerToDisplay(playerIndex: Int): Int =
        shuffleDisplayOrder?.indexOf(playerIndex)?.takeIf { it >= 0 } ?: playerIndex

    override suspend fun toggleShuffle() {
        withController { activeController ->
            if (restoringShuffleGeneration == queueLoadGeneration) return@withController
            val count = activeController.mediaItemCount
            pendingDeferredShuffleEnabled?.let { pendingShuffle ->
                // While the deferred queue is still a single-item placeholder, record the user's
                // desired shuffle state and apply it after the full queue has been inserted.
                // A pending ON request must also remain cancellable after MediaController has
                // optimistically exposed the full queue but before the service acknowledges it.
                if (deferredQueueJob != null && (count <= 1 || pendingShuffle)) {
                    val enableShuffle = !pendingShuffle
                    pendingDeferredShuffleEnabled = enableShuffle
                    if (enableShuffle) {
                        val seed = pendingDeferredShuffleSeed.takeUnless { it == 0L } ?: System.nanoTime()
                        pendingDeferredShuffleSeed = seed
                        shuffleSeed = seed
                        shuffleAnchorIndex = pendingDeferredShuffleAnchorIndex
                    } else {
                        if (cancelPendingShuffleOrderInService(activeController)) {
                            shuffleDisplayOrder = null
                            persistShuffleState()
                        }
                    }
                    // This is only the desired state while the queue is resolving. The public and
                    // persisted states remain off until the service acknowledges the full queue.
                    syncState(activeController)
                    return@withController
                }
            }
            if (count <= 1) return@withController

            detachLibraryQueue()
            if (shuffleDisplayOrder == null) {
                // Shuffle ON
                val generation = queueLoadGeneration
                shuffleSeed = System.nanoTime()
                shuffleAnchorIndex = activeController.currentMediaItemIndex
                val shuffleRequest = sendShuffleOrderToService(
                    activeController,
                    count,
                    shuffleSeed,
                    shuffleAnchorIndex,
                )
                if (generation != queueLoadGeneration) {
                    cancelShuffleOrderInService(activeController, shuffleRequest.requestId)
                    return@withController
                }
                if (!shuffleRequest.applied) {
                    syncExternalShuffleState(activeController)
                    syncState(activeController)
                    return@withController
                }
                shuffleDisplayOrder = SakiShuffleOrder(
                    count,
                    shuffleSeed,
                    shuffleAnchorIndex,
                ).toDisplayOrder()
            } else {
                // Shuffle OFF
                shuffleDisplayOrder = null
                activeController.shuffleModeEnabled = false
            }

            persistShuffleState()
            syncState(activeController)
        }
    }

    override suspend fun skipToQueueItem(index: Int) {
        val generation = queueLoadGeneration
        val pending = pendingDeferredQueue
        val playerIndex = displayToPlayer(index)
        if (skipToPendingDeferredQueueItem(index)) return
        withController { activeController ->
            if (generation != queueLoadGeneration) return@withController
            if (pending != null && pendingDeferredQueue != null && pending !== pendingDeferredQueue) return@withController
            if (playerIndex !in 0 until activeController.mediaItemCount) return@withController
            if (pending != null && activeController.getMediaItemAt(playerIndex).toPlaybackRequestOrNull()?.songId !=
                pending.songs.getOrNull(index)?.id
            ) return@withController
            activeController.seekToDefaultPosition(playerIndex)
            activeController.play()
            syncState(activeController)
        }
    }

    private suspend fun skipToPendingDeferredQueueItem(
        index: Int,
        resumePlayback: Boolean = true,
        isFailureRecovery: Boolean = false,
    ): Boolean {
        val pending = pendingDeferredQueue ?: return false
        val targetSongIndex = if (isFailureRecovery) {
            pendingNavigationOrder(pending)?.getOrNull(index) ?: index
        } else {
            index
        }.takeIf { it in pending.songs.indices } ?: return false
        val targetSong = pending.songs[targetSongIndex]
        val targetMediaItem = withContext(defaultDispatcher) {
            val cachedSong = cachedSongRepository.getPlayableCachedSong(
                pending.serverId,
                targetSong.id,
                pending.preferredQuality,
            )
            targetSong.toPreferredMediaItem(
                serverId = pending.serverId,
                preferredQuality = pending.preferredQuality,
                cachedSong = cachedSong,
            )
        }

        return withController { activeController ->
            val currentPending = pendingDeferredQueue
                ?.takeIf { queue -> queue === pending }
                ?: return@withController false
            if (activeController.mediaItemCount != 1) return@withController false
            if (activeController.currentMediaItem?.toPlaybackRequestOrNull()?.songId != currentPending.currentSongId) {
                return@withController false
            }

            val enableShuffle = pendingDeferredShuffleEnabled ?: currentPending.restoreShuffle
            val shuffleSeedForQueue = pendingDeferredShuffleSeed.takeUnless { it == 0L }
                ?: currentPending.shuffleSeedForQueue
            val shuffleAnchorForQueue = deferredShuffleAnchorAfterSelection(
                currentAnchorIndex = pendingDeferredShuffleAnchorIndex,
                selectedSongIndex = targetSongIndex,
                isFailureRecovery = isFailureRecovery,
            )
            val generation = beginDeferredQueueLoad()
            pendingDeferredShuffleEnabled = if (currentPending.songs.size > 1) enableShuffle else null
            pendingDeferredShuffleSeed = shuffleSeedForQueue
            pendingDeferredShuffleAnchorIndex = shuffleAnchorForQueue
            currentPending.removal?.select(targetSongIndex, isFailureRecovery)
            pendingDeferredQueue = currentPending.copy(
                generation = generation,
                startIndex = targetSongIndex,
                shuffleSeedForQueue = shuffleSeedForQueue,
            )
            shuffleDisplayOrder = null
            activeController.shuffleModeEnabled = false
            if (isFailureRecovery) {
                val targetRequest = targetMediaItem.toPlaybackRequestOrNull()
                    ?: return@withController false
                playbackFailureReporter.expectAutomaticSkipTransition(
                    PlaybackRecoveryItemKey(targetRequest.serverId, targetRequest.songId),
                )
            }
            activeController.setMediaItem(targetMediaItem.withPlaybackQueueGeneration(generation))
            activeController.prepare()
            activeController.playWhenReady = resumePlayback
            syncState(activeController)
            scheduleDeferredQueueLoad(
                generation = generation,
                serverId = currentPending.serverId,
                songs = currentPending.buildSongs,
                startIndex = currentPending.retainedIndices?.get(targetSongIndex) ?: targetSongIndex,
                preferredQuality = currentPending.preferredQuality,
                restoreShuffle = enableShuffle,
                shuffleSeedForQueue = shuffleSeedForQueue,
            )
            true
        }
    }

    private fun queueRevision(size: Int) = QueueRevision(queueLoadGeneration, size, virtualQueue?.windowStart)

    override suspend fun removeQueueItem(occurrence: QueueOccurrence): QueueRemoval? = withController { player ->
        if (restoringShuffleGeneration == queueLoadGeneration) return@withController null
        if (!player.isConnected || !player.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)) return@withController null
        val pending = pendingDeferredQueue
        val playerIndex = occurrence.playerIndex
        if (pending != null && player.mediaItemCount == 1) {
            if (occurrence.revision != queueRevision(pending.songs.size)) return@withController null
            return@withController removePendingQueueItem(player, pending, playerIndex)
        }
        if (occurrence.revision != queueRevision(player.mediaItemCount)) return@withController null
        deferredQueueJob?.join()
        if (occurrence.revision != queueRevision(player.mediaItemCount) || player.shuffleModeEnabled != (shuffleDisplayOrder != null)) {
            return@withController null
        }
        val count = player.mediaItemCount
        val plan = planQueueRemoval(count, player.currentMediaItemIndex, playerIndex, shuffleAnchorIndex, shuffleDisplayOrder)
            ?: return@withController null
        val item = player.getMediaItemAt(playerIndex)
        val shuffle = shuffleDisplayOrder?.let { RemovedShuffle(shuffleSeed, shuffleAnchorIndex, it) }
        detachLibraryQueue()
        cancelDeferredQueueLoad(clearPendingShuffleState = true)
        player.removeMediaItem(playerIndex)
        if (player.mediaItemCount != count - 1) return@withController null
        if (shuffle != null) {
            shuffleDisplayOrder = plan.remainingOrder
            shuffleAnchorIndex = plan.remainingAnchor
            if (plan.remainingOrder == null) player.shuffleModeEnabled = false
            persistShuffleState()
        }
        syncState(player)
        concreteQueueUndo(player, playerIndex, item, shuffle)
    }

    private fun removePendingQueueItem(player: MediaController, pending: PendingDeferredQueue, index: Int): QueueRemoval? {
        if (player.currentMediaItem?.playbackQueueGenerationOrNull() != pending.generation) return null
        val anchor = pendingDeferredShuffleAnchorIndex
        val plan = planQueueRemoval(pending.songs.size, pending.startIndex, index, anchor) ?: return null
        val retained = pending.retainedIndices ?: pending.songs.indices.toList()
        val removal = PendingRemoval(index, retained[index], anchor)
        val queueId = queueRequests.queueId
        val remaining = pending.copy(
            songs = plan.remaining(pending.songs),
            visualQueue = plan.remaining(pending.visualQueue),
            startIndex = plan.remainingCurrentIndex,
            retainedIndices = plan.remaining(retained),
            removal = removal,
        )
        pendingDeferredShuffleAnchorIndex = plan.remainingAnchor
        pendingDeferredQueue = remaining
        syncState(player)
        return QueueRemoval {
            withController { current ->
                if (queueRequests.queueId != queueId || !current.isConnected) return@withController false
                val active = pendingDeferredQueue
                if (active != null && current.currentMediaItem?.playbackQueueGenerationOrNull() != active.generation) {
                    return@withController false
                }
                removal.undo(
                    active = active?.removal,
                    placeholder = current.mediaItemCount == 1,
                    restorePending = {
                        checkNotNull(active)
                        pendingDeferredQueue = pending.copy(
                            generation = active.generation,
                            startIndex = removal.restoredIndex(active.startIndex),
                            shuffleSeedForQueue = active.shuffleSeedForQueue,
                            removal = null,
                        )
                        pendingDeferredShuffleAnchorIndex = removal.restoredAnchor
                        syncState(current)
                    },
                    awaitExpansion = { deferredQueueJob?.join() },
                )
            }
        }
    }

    private fun Player.undoTarget() = QueueUndoTarget(
        revision = queueLoadGeneration,
        snapshot = toShuffleQueueSnapshot(),
        displayOrder = shuffleDisplayOrder,
        shuffleEnabled = shuffleModeEnabled,
        libraryAttached = virtualQueue != null,
    )

    private fun concreteQueueUndo(
        player: MediaController,
        index: Int,
        item: MediaItem,
        shuffle: RemovedShuffle?,
    ): QueueRemoval {
        val target = player.undoTarget()
        val insertion = QueueReinsertion(index, item, target)
        return QueueRemoval {
            withController { current ->
                if (item.toPlaybackRequestOrNull()?.serverId?.let(endpointSelector::isRemoved) == true) {
                    return@withController false
                }
                if (!current.isConnected || !current.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)) {
                    return@withController false
                }
                val requestId = UUID.randomUUID().toString()
                val generation = queueLoadGeneration + 1
                try {
                    insertion.restore(
                        current = current.undoTarget(),
                        insert = { position, removed ->
                            queueLoadGeneration = generation
                            if (shuffle != null) restoringShuffleGeneration = generation
                            current.addMediaItem(position, removed.withInsertionToken(requestId))
                        },
                        confirm = {
                            current.mediaItemCount == target.snapshot.itemCount + 1 &&
                                (shuffle == null || restoreRemovedShuffle(current, shuffle, index, requestId))
                        },
                        rollback = { position ->
                            if (generation == queueLoadGeneration && position != current.currentMediaItemIndex &&
                                position < current.mediaItemCount && current.getMediaItemAt(position).insertionToken() == requestId
                            ) {
                                current.removeMediaItem(position)
                                if (!target.shuffleEnabled && current.mediaItemCount == 1) current.shuffleModeEnabled = false
                            }
                        },
                    )
                } finally {
                    if (restoringShuffleGeneration == generation) restoringShuffleGeneration = null
                    syncState(current)
                }
            }
        }
    }

    private suspend fun restoreRemovedShuffle(
        player: MediaController,
        shuffle: RemovedShuffle,
        index: Int,
        requestId: String,
    ): Boolean {
        val generation = queueLoadGeneration
        val count = player.mediaItemCount
        val order = shuffle.order ?: SakiShuffleOrder(count, shuffle.seed, shuffle.anchor).toDisplayOrder()
        val result = sendShuffleOrderToService(
            player, count, shuffle.seed, shuffle.anchor,
            requestId = requestId,
            traversal = order,
            insertionIndex = index,
        )
        if (!result.applied || generation != queueLoadGeneration) return false
        shuffleSeed = shuffle.seed
        shuffleAnchorIndex = shuffle.anchor
        shuffleDisplayOrder = order
        persistShuffleState()
        return true
    }

    internal suspend fun release() {
        scope.coroutineContext[Job]?.cancelAndJoin()
        withContext(mainDispatcher) {
            cancelVirtualQueue()
            controller?.removeListener(controllerListener)
            controller?.release()
            controller = null
        }
    }

    private suspend fun <T> withController(
        block: suspend (MediaController) -> T,
    ): T {
        val activeController = ensureControllerConnected()
        return withContext(mainDispatcher) {
            block(activeController)
        }
    }

    private suspend fun ensureControllerConnected(): MediaController {
        controller?.let { return it }

        return controllerMutex.withLock {
            controller?.let { return@withLock it }
            playbackPreferencesRepository.observePreferences().first()
            withContext(mainDispatcher) {
                val sessionToken = SessionToken(
                    appContext,
                    ComponentName(appContext, SakiPlaybackService::class.java),
                )
                val controllerFuture = MediaController.Builder(appContext, sessionToken)
                    .setApplicationLooper(Looper.getMainLooper())
                    .setListener(controllerSessionListener)
                    .buildAsync()
                val connectedController = controllerFuture.await(appContext)
                connectedController.addListener(controllerListener)
                controller = connectedController
                syncState(connectedController)
                connectedController
            }
        }
    }

    private fun syncState(player: Player) {
        if (restoringShuffleGeneration == queueLoadGeneration) return
        val queue = (0 until player.mediaItemCount)
            .map(player::getMediaItemAt)
            .mapNotNull(MediaItem::toQueueItemOrNull)
        val playerIndex = player.currentMediaItemIndex
            .takeUnless { it == C.INDEX_UNSET }
            ?: -1
        val currentRequest = player.currentMediaItem?.toPlaybackRequestOrNull()
        val automaticTranscode = (player as? MediaController)
            ?.sessionExtras
            ?.toAutomaticPlaybackTranscode(player.currentMediaItem?.mediaId)
        val pendingQueue = pendingDeferredQueue
            ?.takeIf { pending ->
                player.mediaItemCount == 1 &&
                    currentRequest?.serverId == pending.serverId &&
                    currentRequest.songId == pending.currentSongId
            }
        // Keep the public queue in physical order until the service acknowledges shuffle. Failure
        // recovery may still use pendingNavigationOrder internally to retain its planned route.
        val pendingDisplayOrder: List<Int>? = null

        // Expose queue in shuffled order if shuffle is active
        val displayOrder = shuffleDisplayOrder
        val (displayQueue, displayIndex) = if (displayOrder != null && queue.isNotEmpty()) {
            val shuffledEntries = displayOrder.mapNotNull { index ->
                queue.getOrNull(index)?.let { item -> index to item }
            }
            val shuffled = shuffledEntries.map { (_, item) -> item }
            val reconciledIndex = shuffledEntries
                .indexOfFirst { (index, _) -> index == playerIndex }
                .takeIf { index -> index >= 0 }
                ?: playerToDisplay(playerIndex)
            shuffled to reconciledIndex
        } else if (pendingQueue != null) {
            val pendingDisplayQueue = pendingDisplayOrder
                ?.mapNotNull { index -> pendingQueue.visualQueue.getOrNull(index) }
                ?: pendingQueue.visualQueue
            val pendingDisplayIndex = pendingDisplayOrder
                ?.indexOf(pendingQueue.startIndex)
                ?.takeIf { index -> index >= 0 }
                ?: pendingQueue.startIndex
            pendingDisplayQueue to pendingDisplayIndex
        } else {
            queue to playerIndex
        }

        val currentPlayerItem = player.currentMediaItem?.toQueueItemOrNull()
        val cachedQualityKey = if (currentRequest != null && !currentRequest.isCached && cacheReady) {
            streamCacheRepository.findCachedQualityKey(
                currentRequest.serverId, currentRequest.songId, playbackQuality(currentRequest.serverId),
            )
        } else null
        val streamCached = cachedQualityKey != null
        val progress = toProgressState(player, currentRequest)
        mutablePlaybackProgress.value = progress
        val continuation = player.continuation()

        mutablePlaybackState.update { state ->
            val currentDisplayItem = (currentPlayerItem ?: displayQueue.getOrNull(displayIndex))?.let { item ->
                if (item.isCached) return@let item
                if (state.preferences.adaptiveQualityEnabled) {
                    val quality = if (streamCached) {
                        org.hdhmc.saki.domain.model.StreamQuality.fromStorageKey(cachedQualityKey!!)
                    } else {
                        currentRequest?.let { request -> playbackQuality(request.serverId) } ?: effectiveQuality()
                    }
                    item.copy(
                        qualityLabel = quality.label,
                        bitRateKbps = estimatedPlaybackBitRateKbps(
                            sourceBitRate = item.sourceBitRateKbps,
                            maxBitRate = quality.maxBitRate,
                        ),
                        requestedMaxBitRateKbps = quality.maxBitRate,
                    )
                } else {
                    item
                }
            }
            state.copy(
                isConnected = true,
                isPlaying = player.isPlaying,
                awaitingLibraryContinuation = continuation != LibraryContinuation.NONE,
                showPauseButton = continuation.showPauseButton(player.isPlaying, player.playWhenReady, player.playbackState),
                currentItem = currentDisplayItem,
                currentIndex = displayIndex,
                queue = displayQueue,
                queueRevision = queueRevision(displayQueue.size),
                shuffleOrder = displayOrder,
                positionMs = progress.positionMs,
                durationMs = progress.durationMs,
                bufferedPositionMs = progress.bufferedPositionMs,
                isStreamCached = streamCached,
                repeatMode = player.repeatMode.toRepeatModeSetting(),
                shuffleEnabled = shuffleDisplayOrder != null,
                runtimeInfo = player.currentAudioRuntimeInfoOrNull(),
                automaticTranscode = automaticTranscode,
                failure = playbackFailureReporter.failure.value,
            )
        }
    }

    private fun syncProgress(player: Player) {
        val currentRequest = player.currentMediaItem?.toPlaybackRequestOrNull()
        mutablePlaybackProgress.value = toProgressState(player, currentRequest)
    }

    private fun syncExternalShuffleState(player: Player): Boolean {
        if (restoringShuffleGeneration == queueLoadGeneration) return false
        if (!player.shuffleModeEnabled) {
            restoringExternalShuffleState = false
            if (shuffleDisplayOrder != null) {
                shuffleDisplayOrder = null
                scope.launch { playbackPreferencesRepository.clearShuffleState() }
                return true
            }
            return false
        }
        if (virtualQueue != null) {
            detachLibraryQueue()
        }
        if (shuffleDisplayOrder != null || player.mediaItemCount <= 1 || restoringExternalShuffleState) return false

        restoringExternalShuffleState = true
        scope.launch {
            try {
                val saved = readExternalShuffleState()
                val count = player.mediaItemCount
                if (!player.shuffleModeEnabled || count <= 1 || shuffleDisplayOrder != null) return@launch
                if (restoringShuffleGeneration == queueLoadGeneration) return@launch
                val order = saved?.restoreOrder(player.toShuffleQueueSnapshot()) ?: return@launch
                shuffleSeed = saved.seed
                shuffleAnchorIndex = order.firstIndex
                shuffleDisplayOrder = order.toDisplayOrder()
                syncState(player)
            } finally {
                restoringExternalShuffleState = false
            }
        }
        return false
    }

    private suspend fun readExternalShuffleState(): SavedShuffleState? {
        repeat(5) { attempt ->
            playbackPreferencesRepository.getShuffleState()?.let { return it }
            delay(100L * (attempt + 1))
        }
        return playbackPreferencesRepository.getShuffleState()
    }

    private fun cacheBufferedPositionMs(
        request: PlaybackRequest?,
        durationMs: Long,
    ): Long {
        val target = streamCacheProgressTarget(request, durationMs) ?: return 0L
        val snapshot = streamCacheProgressSnapshot
        return if (snapshot.target == target) snapshot.bufferedPositionMs else 0L
    }

    private fun toProgressState(
        player: Player,
        request: PlaybackRequest?,
    ): PlaybackProgressState {
        val durationMs = player.duration.coerceKnownTime().takeIf { it > 0 }
            ?: player.currentMediaItem?.metadataDurationMs()
            ?: 0L
        val playerBufferedPositionMs = player.bufferedPosition.coerceKnownTime()
        val cacheBufferedPositionMs = cacheBufferedPositionMs(request, durationMs)
        return PlaybackProgressState(
            positionMs = player.currentPosition.coerceKnownTime(),
            durationMs = durationMs,
            bufferedPositionMs = maxOf(playerBufferedPositionMs, cacheBufferedPositionMs),
        )
    }

    private suspend fun refreshStreamCacheProgress() {
        val activeController = controller
        val request = activeController?.currentMediaItem?.toPlaybackRequestOrNull()
        val durationMs = activeController?.duration?.coerceKnownTime()?.takeIf { it > 0L }
            ?: activeController?.currentMediaItem?.metadataDurationMs()
            ?: 0L
        val target = streamCacheProgressTarget(request, durationMs)
        if (target == null || request == null) {
            streamCacheProgressSnapshot = StreamCacheProgressSnapshot()
            return
        }

        val preferredQuality = playbackQuality(request.serverId)
        val snapshot = withContext(defaultDispatcher) {
            val cachedQualityKey = if (cacheReady) {
                streamCacheRepository.findCachedQualityKey(request.serverId, request.songId, preferredQuality)
            } else {
                null
            }
            val quality = cachedQualityKey?.let(StreamQuality::fromStorageKey) ?: preferredQuality
            val cacheProgress = streamCacheRepository.getStreamCacheProgress(
                serverId = request.serverId,
                songId = request.songId,
                quality = quality,
            ) ?: return@withContext StreamCacheProgressSnapshot(target = target)
            val cachedRatio = cacheProgress.cachedPrefixBytes.toDouble() / cacheProgress.contentLengthBytes.toDouble()
            StreamCacheProgressSnapshot(
                target = target,
                bufferedPositionMs = (cachedRatio * durationMs)
                    .toLong()
                    .coerceIn(0L, durationMs),
            )
        }

        val currentController = controller
        val currentRequest = currentController?.currentMediaItem?.toPlaybackRequestOrNull()
        val currentDurationMs = currentController?.duration?.coerceKnownTime()?.takeIf { it > 0L }
            ?: currentController?.currentMediaItem?.metadataDurationMs()
            ?: 0L
        if (streamCacheProgressTarget(currentRequest, currentDurationMs) == target) {
            streamCacheProgressSnapshot = snapshot
            currentController?.let(::syncProgress)
        }
    }

    private fun streamCacheProgressTarget(
        request: PlaybackRequest?,
        durationMs: Long,
    ): StreamCacheProgressTarget? {
        if (request == null || request.isCached || durationMs <= 0L) return null
        return StreamCacheProgressTarget(
            serverId = request.serverId,
            songId = request.songId,
            durationMs = durationMs,
        )
    }

    private data class StreamCacheProgressTarget(
        val serverId: Long,
        val songId: String,
        val durationMs: Long,
    )

    private data class StreamCacheProgressSnapshot(
        val target: StreamCacheProgressTarget? = null,
        val bufferedPositionMs: Long = 0L,
    )

    private companion object {
        const val STREAM_CACHE_PROGRESS_REFRESH_MS = 2_000L
        const val VIRTUAL_QUEUE_KEEP_BEFORE = 40
        const val VIRTUAL_QUEUE_KEEP_AFTER = 80
        const val VIRTUAL_QUEUE_INITIAL_LOAD_SIZE = VIRTUAL_QUEUE_KEEP_BEFORE + VIRTUAL_QUEUE_KEEP_AFTER + 1
        const val VIRTUAL_QUEUE_PAGE_SIZE = 80
        const val VIRTUAL_QUEUE_MAX_SIZE = 240
        const val VIRTUAL_QUEUE_PRELOAD_THRESHOLD = 12
    }
}

private fun Bundle.toAutomaticPlaybackTranscode(currentMediaId: String?): AutomaticPlaybackTranscode? {
    if (getString(SakiPlaybackService.EXTRA_AUTO_TRANSCODE_MEDIA_ID) != currentMediaId) return null
    val formatLabel = getString(SakiPlaybackService.EXTRA_AUTO_TRANSCODE_FORMAT)
        ?.takeIf(String::isNotBlank)
        ?: return null
    val maxBitRateKbps = getInt(SakiPlaybackService.EXTRA_AUTO_TRANSCODE_MAX_BIT_RATE)
        .takeIf { containsKey(SakiPlaybackService.EXTRA_AUTO_TRANSCODE_MAX_BIT_RATE) }
    return AutomaticPlaybackTranscode(
        formatLabel = formatLabel,
        maxBitRateKbps = maxBitRateKbps,
    )
}

internal fun classifyPlaybackFailure(
    errorCode: Int,
    suffix: String?,
    contentType: String?,
): PlaybackFailureKind {
    if (
        errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
        errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
        (isKnownUnsupportedOriginalContainer(suffix, contentType) && errorCode in 3_000..3_999)
    ) {
        return PlaybackFailureKind.UNSUPPORTED_FORMAT
    }
    return when (errorCode) {
        in 2_000..2_999 -> PlaybackFailureKind.SOURCE_UNAVAILABLE
        in 3_000..3_999,
        in 4_000..4_999,
        -> PlaybackFailureKind.DECODING_FAILED
        else -> PlaybackFailureKind.UNKNOWN
    }
}

internal fun isKnownUnsupportedOriginalContainer(
    suffix: String?,
    contentType: String?,
): Boolean {
    val normalizedSuffix = suffix?.trim()?.lowercase(Locale.ROOT)
    val normalizedContentType = contentType?.trim()?.lowercase(Locale.ROOT)
    return normalizedSuffix == "wma" ||
        normalizedSuffix == "asf" ||
        normalizedContentType == "audio/x-ms-wma" ||
        normalizedContentType == "video/x-ms-asf" ||
        normalizedContentType == "application/vnd.ms-asf"
}

internal fun nextPendingQueueDisplayIndex(
    currentDisplayIndex: Int,
    queueSize: Int,
    repeatMode: Int,
): Int? {
    if (queueSize <= 1 || currentDisplayIndex !in 0 until queueSize) return null
    if (currentDisplayIndex < queueSize - 1) return currentDisplayIndex + 1
    return 0.takeIf { repeatMode != Player.REPEAT_MODE_OFF }
}

internal fun deferredShuffleAnchorAfterSelection(
    currentAnchorIndex: Int,
    selectedSongIndex: Int,
    isFailureRecovery: Boolean,
): Int = if (isFailureRecovery) currentAnchorIndex else selectedSongIndex

internal enum class VirtualQueueRecoveryAction {
    ADVANCE_IN_WINDOW,
    EXTEND_FORWARD,
    WRAP_TO_START,
    STOP,
}

internal fun planVirtualQueueRecovery(
    failureCount: Int,
    logicalItemCount: Int?,
    hasNextInWindow: Boolean,
    hasMoreAfter: Boolean,
    repeatEnabled: Boolean,
): VirtualQueueRecoveryAction {
    if (
        logicalItemCount != null &&
        !canContinueOriginalPlaybackSkip(failureCount, logicalItemCount)
    ) {
        return VirtualQueueRecoveryAction.STOP
    }
    if (hasNextInWindow) return VirtualQueueRecoveryAction.ADVANCE_IN_WINDOW
    if (hasMoreAfter) return VirtualQueueRecoveryAction.EXTEND_FORWARD
    if (repeatEnabled && logicalItemCount != null) return VirtualQueueRecoveryAction.WRAP_TO_START
    return VirtualQueueRecoveryAction.STOP
}

internal fun PlaybackQueueItem.playbackFormatLabel(): String? =
    suffix?.trim()?.takeIf(String::isNotEmpty)?.uppercase(Locale.ROOT)
        ?: contentType?.trim()?.takeIf(String::isNotEmpty)

private data class ShuffleOrderRequestResult(
    val requestId: String?,
    val applied: Boolean,
) {
    companion object {
        fun notApplied(): ShuffleOrderRequestResult = ShuffleOrderRequestResult(
            requestId = null,
            applied = false,
        )
    }
}

private fun List<MediaItem>.withPlaybackQueueGeneration(generation: Long): List<MediaItem> =
    map { mediaItem -> mediaItem.withPlaybackQueueGeneration(generation) }

private fun Player.commonPlaybackQueueGeneration(): Long? {
    if (mediaItemCount == 0) return null
    val first = getMediaItemAt(0).playbackQueueGenerationOrNull() ?: return null
    return first.takeIf { generation ->
        (1 until mediaItemCount).all { index ->
            getMediaItemAt(index).playbackQueueGenerationOrNull() == generation
        }
    }
}

private fun Player.toShuffleQueueSnapshot(): ShuffleQueueSnapshot =
    (0 until mediaItemCount)
        .map(::getMediaItemAt)
        .toShuffleQueueSnapshot()

private suspend fun <T> ListenableFuture<T>.await(
    appContext: Context,
): T = suspendCancellableCoroutine { continuation ->
    addListener(
        {
            try {
                continuation.resume(get())
            } catch (exception: ExecutionException) {
                continuation.resumeWithException(exception.cause ?: exception)
            } catch (exception: CancellationException) {
                continuation.resumeWithException(exception)
            } catch (exception: Exception) {
                continuation.resumeWithException(exception)
            }
        },
        ContextCompat.getMainExecutor(appContext),
    )
    continuation.invokeOnCancellation {
        cancel(false)
    }
}

private fun Long.coerceKnownTime(): Long {
    return if (this == C.TIME_UNSET || this < 0L) 0L else this
}

private fun Int.toRepeatModeSetting(): RepeatModeSetting {
    return when (this) {
        Player.REPEAT_MODE_ONE -> RepeatModeSetting.ONE
        Player.REPEAT_MODE_ALL -> RepeatModeSetting.ALL
        else -> RepeatModeSetting.OFF
    }
}

private fun PlaybackRequest.toLogicalMediaItem(): MediaItem {
    return MediaItem.Builder()
        .setMediaId(songId)
        .setMediaMetadata(toMediaMetadata())
        .setRequestMetadata(
            MediaItem.RequestMetadata.Builder()
                .setExtras(toBundle())
                .build(),
        )
        .build()
}

@UnstableApi
private fun Player.currentAudioRuntimeInfoOrNull(): PlaybackRuntimeInfo? {
    val selectedAudioGroup = currentTracks.groups.firstOrNull { group ->
        group.type == C.TRACK_TYPE_AUDIO && group.isSelected
    } ?: return null

    val selectedFormat = (0 until selectedAudioGroup.length)
        .firstNotNullOfOrNull { index ->
            selectedAudioGroup.getTrackFormat(index).takeIf {
                selectedAudioGroup.isTrackSelected(index)
            }
        } ?: return null

    return PlaybackRuntimeInfo(
        sampleMimeType = selectedFormat.sampleMimeType,
        containerMimeType = selectedFormat.containerMimeType,
        codecs = selectedFormat.codecs,
        averageBitrate = selectedFormat.averageBitrate.takeIfPositive(),
        peakBitrate = selectedFormat.peakBitrate.takeIfPositive(),
        sampleRate = selectedFormat.sampleRate.takeIfPositive(),
        channelCount = selectedFormat.channelCount.takeIfPositive(),
        language = selectedFormat.language,
    )
}

private fun Int.takeIfPositive(): Int? = takeIf { it > 0 }
