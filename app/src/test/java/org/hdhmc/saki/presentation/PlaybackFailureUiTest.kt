package org.hdhmc.saki.presentation

import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.PlaybackFailure
import org.hdhmc.saki.domain.model.PlaybackFailureKind
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackFailureUiTest {
    @Test
    fun blankTrackTitleStillPreservesSpecificFailureKinds() {
        assertEquals(
            UiText.resource(R.string.error_playback_unsupported_format_generic, "ALAC"),
            PlaybackFailure(
                eventId = 1L,
                trackTitle = "   ",
                kind = PlaybackFailureKind.UNSUPPORTED_FORMAT,
                formatLabel = "ALAC",
            ).toUiText(),
        )
        assertEquals(
            UiText.resource(R.string.error_playback_unsupported_generic),
            PlaybackFailure(
                eventId = 2L,
                trackTitle = null,
                kind = PlaybackFailureKind.UNSUPPORTED_FORMAT,
                formatLabel = null,
            ).toUiText(),
        )
        assertEquals(
            UiText.resource(R.string.error_playback_source_unavailable_generic),
            PlaybackFailure(
                eventId = 3L,
                trackTitle = null,
                kind = PlaybackFailureKind.SOURCE_UNAVAILABLE,
                formatLabel = null,
            ).toUiText(),
        )
        assertEquals(
            UiText.resource(R.string.error_playback_decoding_failed_generic),
            PlaybackFailure(
                eventId = 4L,
                trackTitle = "",
                kind = PlaybackFailureKind.DECODING_FAILED,
                formatLabel = null,
            ).toUiText(),
        )
        assertEquals(
            UiText.resource(R.string.error_playback_failed),
            PlaybackFailure(
                eventId = 5L,
                trackTitle = null,
                kind = PlaybackFailureKind.UNKNOWN,
                formatLabel = null,
            ).toUiText(),
        )
    }

    @Test
    fun titledFailureUsesSongSpecificMessages() {
        assertEquals(
            UiText.resource(R.string.error_playback_unsupported_format, "Track A", "FLAC"),
            PlaybackFailure(
                eventId = 6L,
                trackTitle = "Track A",
                kind = PlaybackFailureKind.UNSUPPORTED_FORMAT,
                formatLabel = "FLAC",
            ).toUiText(),
        )
        assertEquals(
            UiText.resource(R.string.error_playback_decoding_failed, "Track B"),
            PlaybackFailure(
                eventId = 7L,
                trackTitle = "Track B",
                kind = PlaybackFailureKind.DECODING_FAILED,
                formatLabel = null,
            ).toUiText(),
        )
    }
}
