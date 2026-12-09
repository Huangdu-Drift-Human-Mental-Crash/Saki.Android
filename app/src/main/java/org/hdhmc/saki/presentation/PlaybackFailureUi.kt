package org.hdhmc.saki.presentation

import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.PlaybackFailure
import org.hdhmc.saki.domain.model.PlaybackFailureKind

fun PlaybackFailure.toUiText(): UiText {
    val title = trackTitle?.takeIf(String::isNotBlank)
    val format = formatLabel?.takeIf(String::isNotBlank)
    if (title == null) {
        return when (kind) {
            PlaybackFailureKind.UNSUPPORTED_FORMAT -> {
                if (format != null) {
                    UiText.resource(R.string.error_playback_unsupported_format_generic, format)
                } else {
                    UiText.resource(R.string.error_playback_unsupported_generic)
                }
            }
            PlaybackFailureKind.SOURCE_UNAVAILABLE ->
                UiText.resource(R.string.error_playback_source_unavailable_generic)
            PlaybackFailureKind.DECODING_FAILED ->
                UiText.resource(R.string.error_playback_decoding_failed_generic)
            PlaybackFailureKind.UNKNOWN ->
                UiText.resource(R.string.error_playback_failed)
        }
    }
    return when (kind) {
        PlaybackFailureKind.UNSUPPORTED_FORMAT -> {
            if (format != null) {
                UiText.resource(R.string.error_playback_unsupported_format, title, format)
            } else {
                UiText.resource(R.string.error_playback_unsupported, title)
            }
        }
        PlaybackFailureKind.SOURCE_UNAVAILABLE ->
            UiText.resource(R.string.error_playback_source_unavailable, title)
        PlaybackFailureKind.DECODING_FAILED ->
            UiText.resource(R.string.error_playback_decoding_failed, title)
        PlaybackFailureKind.UNKNOWN ->
            UiText.resource(R.string.error_playback_failed_for_song, title)
    }
}
