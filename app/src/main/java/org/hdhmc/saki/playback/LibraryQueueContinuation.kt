package org.hdhmc.saki.playback

import androidx.media3.common.Player

internal fun physicalRepeatMode(logicalMode: Int, libraryWindow: Boolean): Int =
    if (libraryWindow && logicalMode == Player.REPEAT_MODE_ALL) Player.REPEAT_MODE_OFF else logicalMode

internal enum class LibraryContinuation {
    NONE, EXTEND, WRAP;

    fun showPauseButton(isPlaying: Boolean, playWhenReady: Boolean, playbackState: Int): Boolean =
        isPlaying || (playWhenReady && (playbackState == Player.STATE_BUFFERING || this != NONE))
}

internal fun libraryContinuation(
    endedAtLastItem: Boolean,
    playWhenReady: Boolean,
    hasMoreAfter: Boolean,
    repeatMode: Int,
): LibraryContinuation = when {
    !endedAtLastItem || !playWhenReady -> LibraryContinuation.NONE
    hasMoreAfter -> LibraryContinuation.EXTEND
    repeatMode == Player.REPEAT_MODE_ALL -> LibraryContinuation.WRAP
    else -> LibraryContinuation.NONE
}
