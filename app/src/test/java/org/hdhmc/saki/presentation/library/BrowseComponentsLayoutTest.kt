package org.hdhmc.saki.presentation.library

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.hdhmc.saki.domain.model.AlbumListType
import org.hdhmc.saki.domain.model.ArtistRef
import org.hdhmc.saki.domain.model.Song
import org.hdhmc.saki.domain.model.SongFeedType
import org.hdhmc.saki.presentation.AlbumFeedState
import org.hdhmc.saki.presentation.BrowseSection
import org.hdhmc.saki.presentation.SakiBrowseUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowseComponentsLayoutTest {
    @Test
    fun artistInitialSkipsWhitespaceAndKeepsGraphemeClustersIntact() {
        assertEquals("A", "  artist".artistInitial())
        assertEquals("周", "周杰伦".artistInitial())
        assertEquals("🎵", "🎵 Music".artistInitial())
        assertEquals("🇯🇵", "🇯🇵 Japan".artistInitial())
        assertEquals("👩‍🎤", "👩‍🎤 Singer".artistInitial())
        assertEquals("E\u0301", "e\u0301clair".artistInitial())
        assertEquals("?", "  ".artistInitial())
    }

    @Test
    fun trackCardRoundsOnlyTheOuterEdgesIncludingAnExpansionFooter() {
        val corners = RoundedCornerShape(24.dp)
        assertEquals(corners, trackCardShape(0, 0, corners))
        assertEquals(RoundedCornerShape(24.dp, 24.dp, 0.dp, 0.dp), trackCardShape(0, 5, corners))
        assertEquals(RoundedCornerShape(0.dp), trackCardShape(4, 5, corners))
        assertEquals(RoundedCornerShape(0.dp, 0.dp, 24.dp, 24.dp), trackCardShape(5, 5, corners))
    }

    @Test
    fun currentTrackTextMeetsNormalTextContrastEvenIfTheThemeFallbackFails() {
        val lowContrast = Color(0xFF888888)
        assertTrue(lowContrast.contrastRatio(Color.White) in 3f..4.49f)
        assertEquals(Color.Black, lowContrast.ensureContrast(Color.White, Color.Black))
        assertEquals(Color.Blue, Color.Blue.ensureContrast(Color.White, Color.Black))
        for (shade in 0..255) {
            val surface = Color(shade, shade, shade)
            val chosen = surface.ensureContrast(surface, surface)
            assertTrue("Gray $shade", chosen.contrastRatio(surface) >= 4.5f)
        }
    }

    @Test
    fun translucentTextContrastUsesCompositedColor() {
        val translucentBlack = Color.Black.copy(alpha = 0.5f)
        assertTrue(translucentBlack.contrastRatio(Color.White) < 4.5f)
        val corrected = translucentBlack.ensureContrast(Color.White, Color.Black)
        assertTrue(corrected.contrastRatio(Color.White) >= 4.5f)
    }

    @Test
    fun landscapeDetailUsesTwoPanesWhenBothPanesRemainUsable() {
        assertTrue(supportsLibraryDetailTwoPane(width = 800.dp, height = 400.dp))
        assertTrue(supportsLibraryDetailTwoPane(width = 1152.dp, height = 720.dp))
        assertFalse(supportsLibraryDetailTwoPane(width = 700.dp, height = 400.dp))
        assertFalse(supportsLibraryDetailTwoPane(width = 800.dp, height = 300.dp))
        assertFalse(supportsLibraryDetailTwoPane(width = 800.dp, height = 800.dp))
    }

    @Test
    fun twoPaneMetricsPrioritizeTheTrackListAndCapTabletLineLength() {
        val phone = calculateLibraryDetailTwoPaneMetrics(800.dp)
        assertEquals(272.dp, phone.infoPaneWidth)
        assertEquals(508.dp, phone.contentPaneWidth)
        assertEquals(800.dp, phone.stageWidth)

        val tablet = calculateLibraryDetailTwoPaneMetrics(1280.dp)
        assertEquals(320.dp, tablet.infoPaneWidth)
        assertEquals(640.dp, tablet.contentPaneWidth)
        assertEquals(980.dp, tablet.stageWidth)
    }

    @Test
    fun artistHeaderCompactsOnlyInShortLandscapePanes() {
        assertTrue(shouldUseCompactArtistDetailHeader(400.dp))
        assertFalse(shouldUseCompactArtistDetailHeader(520.dp))
        assertFalse(shouldUseCompactArtistDetailHeader(720.dp))
    }

    @Test
    fun detailHeroIsCappedByCompactLandscapeHeight() {
        assertEquals(
            269.dp,
            calculateLibraryDetailHeroWidth(paneWidth = 296.dp, usableHeight = 295.dp),
        )
        assertEquals(
            320.dp,
            calculateLibraryDetailHeroWidth(paneWidth = 320.dp, usableHeight = 616.dp),
        )
    }

    @Test
    fun compactFastScrollUsesPredictableAlphabetAnchors() {
        val labels = ('A'..'Z').map(Char::toString)
        assertEquals(
            listOf("A", "·", "N", "·", "Z"),
            fastScrollDisplayLabels(
                labels = labels,
                availableHeight = 72.dp,
                minimumLabelSlotHeight = 12.dp,
            ).map(FastScrollDisplayLabel::text),
        )
    }

    @Test
    fun compactFastScrollPreservesSpecialSections() {
        val labels = listOf("#") + ('A'..'Z').map(Char::toString) + "…"
        assertEquals(
            listOf("#", "A", "·", "N", "·", "Z", "…"),
            fastScrollDisplayLabels(
                labels = labels,
                availableHeight = 96.dp,
                minimumLabelSlotHeight = 12.dp,
            ).map(FastScrollDisplayLabel::text),
        )
    }

    @Test
    fun fastScrollKeepsEveryLabelWhenHeightAllows() {
        val labels = ('A'..'H').map(Char::toString)
        assertEquals(
            labels,
            fastScrollDisplayLabels(
                labels = labels,
                availableHeight = 96.dp,
                minimumLabelSlotHeight = 12.dp,
            ).map(FastScrollDisplayLabel::text),
        )
    }

    @Test
    fun veryShortFastScrollStillExposesBothEnds() {
        assertEquals(
            listOf("A", "Z"),
            fastScrollDisplayLabels(
                labels = ('A'..'Z').map(Char::toString),
                availableHeight = 8.dp,
                minimumLabelSlotHeight = 12.dp,
            ).map(FastScrollDisplayLabel::text),
        )
    }

    @Test
    fun adaptiveFastScrollUsesTheUnobstructedScreenEdge() {
        assertEquals(96.dp, fastScrollBottomOverlayPadding(width = 599.dp, overlayPadding = 96.dp))
        assertEquals(16.dp, fastScrollBottomOverlayPadding(width = 600.dp, overlayPadding = 96.dp))
        assertEquals(16.dp, fastScrollBottomOverlayPadding(width = 869.dp, overlayPadding = 96.dp))
        assertEquals(8.dp, fastScrollBottomOverlayPadding(width = 869.dp, overlayPadding = 8.dp))
    }

    @Test
    fun compactFastScrollHitRegionsFollowDisplayedAnchors() {
        val displayLabels = fastScrollDisplayLabels(
            labels = ('A'..'Z').map(Char::toString),
            availableHeight = 72.dp,
            minimumLabelSlotHeight = 12.dp,
        )

        assertEquals(0, fastScrollSourceIndexAtPosition(10f, 100f, displayLabels))
        assertEquals(7, fastScrollSourceIndexAtPosition(30f, 100f, displayLabels))
        assertEquals(13, fastScrollSourceIndexAtPosition(50f, 100f, displayLabels))
        assertEquals(19, fastScrollSourceIndexAtPosition(70f, 100f, displayLabels))
        assertEquals(25, fastScrollSourceIndexAtPosition(90f, 100f, displayLabels))
    }

    @Test
    fun compactFastScrollHighlightStaysInTheTouchedDisplaySlot() {
        assertEquals(0, fastScrollDisplayIndexAtPosition(10f, 100f, 5))
        assertEquals(1, fastScrollDisplayIndexAtPosition(30f, 100f, 5))
        assertEquals(2, fastScrollDisplayIndexAtPosition(50f, 100f, 5))
        assertEquals(4, fastScrollDisplayIndexAtPosition(100f, 100f, 5))
    }

    @Test
    fun fullFastScrollHitRegionsMapDirectlyToTheirRows() {
        val displayLabels = ('A'..'D').mapIndexed { index, label ->
            FastScrollDisplayLabel(label.toString(), sourceIndex = index)
        }

        assertEquals(0, fastScrollSourceIndexAtPosition(0f, 100f, displayLabels))
        assertEquals(1, fastScrollSourceIndexAtPosition(25f, 100f, displayLabels))
        assertEquals(3, fastScrollSourceIndexAtPosition(100f, 100f, displayLabels))
    }

    @Test
    fun compactFastScrollDisplaysMatchedSourceLabelsWithoutSyntheticGhosts() {
        val sparseLabels = listOf("A", "B", "L", "Z")
        val display = fastScrollDisplayLabels(
            labels = sparseLabels,
            availableHeight = 36.dp,
            minimumLabelSlotHeight = 12.dp,
        )
        assertFalse(display.any { it.text == "N" })
        assertTrue(display.all { it.isGapMarker || it.text == sparseLabels[it.sourceIndex] })
    }

    @Test
    fun browseRefreshIndicatorScopesOnlyToVisibleSectionAndSongFeed() {
        val baseState = SakiBrowseUiState(
            selectedBrowseSection = BrowseSection.ARTISTS,
            selectedSongFeed = SongFeedType.DEFAULT,
            albumFeeds = mapOf(AlbumListType.NEWEST to AlbumFeedState(isLoading = true)),
            isPlaylistsLoading = true,
            isSongsLoading = true,
            isRandomSongsLoading = true,
        )
        assertFalse(isBrowseSectionRefreshing(baseState))
        assertTrue(isBrowseSectionRefreshing(baseState.copy(isArtistsLoading = true)))

        assertTrue(
            isBrowseSectionRefreshing(
                SakiBrowseUiState(
                    selectedBrowseSection = BrowseSection.ALBUMS,
                    selectedAlbumFeed = AlbumListType.NEWEST,
                    albumFeeds = mapOf(AlbumListType.NEWEST to AlbumFeedState(isLoading = true)),
                    isArtistsLoading = false,
                ),
            ),
        )
        assertFalse(
            isBrowseSectionRefreshing(
                SakiBrowseUiState(
                    selectedBrowseSection = BrowseSection.SONGS,
                    selectedSongFeed = SongFeedType.DEFAULT,
                    isSongsLoading = false,
                    isRandomSongsLoading = true,
                ),
            ),
        )
        assertTrue(
            isBrowseSectionRefreshing(
                SakiBrowseUiState(
                    selectedBrowseSection = BrowseSection.SONGS,
                    selectedSongFeed = SongFeedType.RANDOM,
                    isSongsLoading = false,
                    isRandomSongsLoading = true,
                ),
            ),
        )
    }

    @Test
    fun lazyDiscHeadersUseOriginalIndicesAndIgnoreUnknownOrRepeatedDiscNumbers() {
        val songs = listOf(null, 1, 1, 0, 2, null, 1).mapIndexed { index, disc ->
            sampleSong(id = index.toString(), discNumber = disc)
        }
        assertTrue(albumDiscHeaders(songs.take(4)).isEmpty())
        assertEquals(mapOf(0 to 1, 4 to 2, 6 to 1), albumDiscHeaders(songs))
        assertEquals(songs.indices.toList(), groupAlbumSongsByDisc(songs).flatMap { it.tracks }.map { it.index })
    }

    @Test
    fun singleDiscAlbumDoesNotEmitDiscHeaders() {
        val songs = listOf(
            sampleSong(id = "1", discNumber = 1),
            sampleSong(id = "2", discNumber = 1),
            sampleSong(id = "3", discNumber = null),
        )
        val sections = groupAlbumSongsByDisc(songs)
        assertEquals(1, sections.size)
        assertNull(sections[0].discNumber)
        assertEquals(listOf(0, 1, 2), sections[0].tracks.map { it.index })
    }

    @Test
    fun multiDiscAlbumGroupsByDiscAndPreservesOriginalSongIndices() {
        val songs = listOf(
            sampleSong(id = "1", discNumber = 1),
            sampleSong(id = "2", discNumber = 1),
            sampleSong(id = "3", discNumber = 2),
            sampleSong(id = "4", discNumber = null),
            sampleSong(id = "5", discNumber = 3),
        )
        val sections = groupAlbumSongsByDisc(songs)
        assertEquals(listOf(1, 2, 3), sections.map { it.discNumber })
        assertEquals(listOf(0, 1), sections[0].tracks.map { it.index })
        assertEquals(listOf(2, 3), sections[1].tracks.map { it.index })
        assertEquals(listOf(4), sections[2].tracks.map { it.index })
    }

    @Test
    fun songArtistAlbumLineFormatsSingleTruncatableString() {
        val multiArtist = sampleSong(
            id = "1",
            artist = "Fallback",
            artists = listOf(ArtistRef("a1", "Alpha"), ArtistRef("a2", "Beta")),
            album = "Record",
        )
        assertEquals("Alpha / Beta • Record", formatSongArtistAlbumLine(multiArtist))

        val artistOnly = sampleSong(
            id = "2",
            artist = "Solo",
            artists = emptyList(),
            album = null,
        )
        assertEquals("Solo", formatSongArtistAlbumLine(artistOnly))

        val empty = sampleSong(id = "3", artist = " ", artists = emptyList(), album = "")
        assertNull(formatSongArtistAlbumLine(empty))
    }

    private fun sampleSong(
        id: String,
        artist: String? = "Artist",
        artists: List<ArtistRef> = emptyList(),
        album: String? = "Album",
        discNumber: Int? = null,
    ) = Song(
        id = id,
        parentId = null,
        title = "Title $id",
        album = album,
        albumId = "al1",
        artist = artist,
        artistId = null,
        artists = artists,
        coverArtId = null,
        durationSeconds = null,
        track = null,
        discNumber = discNumber,
        year = null,
        genre = null,
        bitRate = null,
        sampleRate = null,
        suffix = null,
        contentType = null,
        sizeBytes = null,
        path = null,
        created = null,
    )

}
