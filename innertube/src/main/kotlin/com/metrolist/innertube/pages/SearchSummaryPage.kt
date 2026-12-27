package com.metrolist.innertube.pages

import com.metrolist.innertube.models.ContentBlocker
import com.metrolist.innertube.models.Album
import com.metrolist.innertube.models.AlbumItem
import com.metrolist.innertube.models.ArtistItem
import com.metrolist.innertube.models.MusicCardShelfRenderer
import com.metrolist.innertube.models.PlaylistItem
import com.metrolist.innertube.models.PodcastItem
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.YTItem
import com.metrolist.innertube.models.filterExplicit
import com.metrolist.innertube.models.filterVideoSongs
import com.metrolist.innertube.models.filterYoutubeShorts
import com.metrolist.innertube.models.OfficialSongMatcher
import com.metrolist.innertube.models.preferOfficialSongs
import com.metrolist.innertube.models.splitBySeparator
import com.metrolist.innertube.utils.parseTime

data class SearchSummary(
    val title: String,
    val items: List<YTItem>,
)

/** YouTube's spelling fix for a search. [autoCorrected]: the results are already for [query]. */
data class SearchSpellCorrection(
    val query: String,
    val autoCorrected: Boolean,
)

/** [itemOrder]: item ids in the order YouTube sent them, before they were grouped into sections. */
data class SearchSummaryPage(
    val summaries: List<SearchSummary>,
    val spellCorrection: SearchSpellCorrection? = null,
    val itemOrder: List<String> = emptyList(),
) {
    /** Every item once, in YouTube's own order, which is its relevance order. */
    fun itemsInOrder(): List<YTItem> {
        val position = itemOrder.withIndex().associate { it.value to it.index }
        return summaries
            .flatMap { it.items }
            .distinctBy { it.id }
            .sortedBy { position[it.id] ?: Int.MAX_VALUE }
    }

    fun filterExplicit(enabled: Boolean) =
        if (enabled || ContentBlocker.active) {
            copy(
                summaries = summaries.mapNotNull { s ->
                    SearchSummary(
                        title = s.title,
                        items =
                            s.items.filterExplicit(enabled).ifEmpty {
                                return@mapNotNull null
                            },
                    )
                },
            )
        } else {
            this
        }

    fun filterVideoSongs(disableVideos: Boolean) =
        if (disableVideos) {
            copy(
                summaries = summaries.mapNotNull { s ->
                    SearchSummary(
                        title = s.title,
                        items =
                            s.items.filterVideoSongs(true).ifEmpty {
                                return@mapNotNull null
                            },
                    )
                },
            )
        } else {
            this
        }

    fun filterYoutubeShorts(enabled: Boolean = false) =
        if (enabled || com.metrolist.innertube.models.NonMusicalVideos.hide) {
            copy(
                summaries = summaries.mapNotNull { s ->
                    SearchSummary(
                        title = s.title,
                        items =
                            s.items.filterYoutubeShorts(enabled).ifEmpty {
                                return@mapNotNull null
                            },
                    )
                },
            )
        } else {
            this
        }

    /**
     * When the top result is a video and the official release of the same song is listed further
     * down (usually under "Songs"), the two swap places. Each section is also reordered so official
     * releases come before video versions of the same song.
     */
    fun preferOfficialSongs(enabled: Boolean = true): SearchSummaryPage {
        if (!enabled || summaries.isEmpty()) return this
        val sections = summaries.map { it.items.toMutableList() }.toMutableList()
        val top = sections[0].firstOrNull() as? SongItem
        if (top != null && top.isVideoSong) {
            var found: Pair<Int, Int>? = null
            outer@ for (s in sections.indices) {
                for (i in sections[s].indices) {
                    if (s == 0 && i == 0) continue
                    val candidate = sections[s][i] as? SongItem ?: continue
                    if (!candidate.isVideoSong && OfficialSongMatcher.isSameSong(top, candidate)) {
                        found = s to i
                        break@outer
                    }
                }
            }
            found?.let { (s, i) ->
                val official = sections[s][i]
                sections[s][i] = top
                sections[0][0] = official
            }
        }
        return copy(
            summaries = summaries.mapIndexed { index, summary ->
                summary.copy(items = sections[index].distinctBy { it.id }.preferOfficialSongs())
            },
        )
    }

    companion object {
        fun fromMusicCardShelfRenderer(renderer: MusicCardShelfRenderer): YTItem? {
            val subtitle = renderer.subtitle.runs?.splitBySeparator()
            return when {
                renderer.onTap.watchEndpoint != null -> {
                    SongItem(
                        id = renderer.onTap.watchEndpoint.videoId ?: return null,
                        title =
                            renderer.title.runs
                                ?.firstOrNull()
                                ?.text ?: return null,
                        artists = PageHelper.extractArtists(renderer.subtitle.runs),
                        album =
                            subtitle?.getOrNull(2)?.firstOrNull()?.takeIf { it.navigationEndpoint?.browseEndpoint != null }?.let {
                                Album(
                                    name = it.text,
                                    id = it.navigationEndpoint?.browseEndpoint?.browseId!!,
                                )
                            },
                        duration =
                            subtitle
                                ?.lastOrNull()
                                ?.firstOrNull()
                                ?.text
                                ?.parseTime(),
                        musicVideoType = renderer.onTap.musicVideoType,
                        thumbnail = renderer.thumbnail.getThumbnailUrl() ?: return null,
                        explicit =
                            renderer.subtitleBadges?.find {
                                it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                            } != null,
                    )
                }

                renderer.onTap.browseEndpoint?.isArtistEndpoint == true -> {
                    ArtistItem(
                        id = renderer.onTap.browseEndpoint.browseId,
                        title =
                            renderer.title.runs
                                ?.firstOrNull()
                                ?.text ?: return null,
                        thumbnail = renderer.thumbnail.getThumbnailUrl() ?: return null,
                        shuffleEndpoint =
                            renderer.buttons
                                .find { it.buttonRenderer.icon?.iconType == "MUSIC_SHUFFLE" }
                                ?.buttonRenderer
                                ?.command
                                ?.watchPlaylistEndpoint ?: return null,
                        radioEndpoint =
                            renderer.buttons
                                .find { it.buttonRenderer.icon?.iconType == "MIX" }
                                ?.buttonRenderer
                                ?.command
                                ?.watchPlaylistEndpoint ?: return null,
                    )
                }

                renderer.onTap.browseEndpoint?.isAlbumEndpoint == true -> {
                    AlbumItem(
                        browseId = renderer.onTap.browseEndpoint.browseId,
                        playlistId =
                            renderer.buttons
                                .firstOrNull()
                                ?.buttonRenderer
                                ?.command
                                ?.anyWatchEndpoint
                                ?.playlistId ?: return null,
                        title =
                            renderer.title.runs
                                ?.firstOrNull()
                                ?.text ?: return null,
                        artists = PageHelper.extractArtists(renderer.subtitle.runs),
                        year = null,
                        thumbnail = renderer.thumbnail.getThumbnailUrl() ?: return null,
                        explicit =
                            renderer.subtitleBadges?.find {
                                it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                            } != null,
                    )
                }

                renderer.onTap.browseEndpoint?.isPlaylistEndpoint == true -> {
                    PlaylistItem(
                        id =
                            renderer.onTap.browseEndpoint.browseId
                                .removePrefix("VL"),
                        title =
                            renderer.header?.musicCardShelfHeaderBasicRenderer?.title?.runs
                                ?.joinToString(separator = "") { it.text }
                                ?: return null,
                        author = PlaylistPage.ownerFromByline(renderer.subtitle.runs),
                        songCountText = null,
                        thumbnail = renderer.thumbnail.getThumbnailUrl() ?: return null,
                        playEndpoint =
                            renderer.buttons
                                .find { it.buttonRenderer.icon?.iconType == "PLAY_ARROW" }
                                ?.buttonRenderer
                                ?.command
                                ?.watchPlaylistEndpoint
                                ?: return null,
                        shuffleEndpoint =
                            renderer.buttons
                                .find { it.buttonRenderer.icon?.iconType == "MUSIC_SHUFFLE" }
                                ?.buttonRenderer
                                ?.command
                                ?.watchPlaylistEndpoint
                                ?: return null,
                        radioEndpoint = null,
                    )
                }

                renderer.onTap.browseEndpoint?.isPodcastEndpoint == true -> {
                    PodcastItem(
                        id = renderer.onTap.browseEndpoint.browseId,
                        title =
                            renderer.header?.musicCardShelfHeaderBasicRenderer?.title?.runs
                                ?.joinToString(separator = "") { it.text }
                                ?: return null,
                        author = PodcastPage.extractPodcastByline(renderer.subtitle.runs).firstOrNull(),
                        episodeCountText = null,
                        thumbnail = renderer.thumbnail.getThumbnailUrl() ?: return null,
                        playEndpoint =
                            renderer.buttons
                                .find { it.buttonRenderer.icon?.iconType == "PLAY_ARROW" }
                                ?.buttonRenderer
                                ?.command
                                ?.watchPlaylistEndpoint,
                        shuffleEndpoint =
                            renderer.buttons
                                .find { it.buttonRenderer.icon?.iconType == "MUSIC_SHUFFLE" }
                                ?.buttonRenderer
                                ?.command
                                ?.watchPlaylistEndpoint,
                    )
                }

                else -> null
            }
        }
    }
}
