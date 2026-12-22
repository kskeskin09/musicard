package com.metrolist.innertube.pages

import com.metrolist.innertube.models.BrowseEndpoint.BrowseEndpointContextSupportedConfigs.BrowseEndpointContextMusicConfig.Companion.MUSIC_PAGE_TYPE_TRACK_LYRICS
import com.metrolist.innertube.models.BrowseEndpoint.BrowseEndpointContextSupportedConfigs.BrowseEndpointContextMusicConfig.Companion.MUSIC_PAGE_TYPE_TRACK_RELATED
import com.metrolist.innertube.models.Album
import com.metrolist.innertube.models.BrowseEndpoint
import com.metrolist.innertube.models.PlaylistPanelVideoRenderer
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.Tabs
import com.metrolist.innertube.models.WatchEndpoint
import com.metrolist.innertube.models.splitBySeparator
import com.metrolist.innertube.utils.parseTime

/**
 * The watch page's tabs are told apart by page type, not by position: YouTube Music adds tabs
 * (like "Comments") between them.
 */
internal fun List<Tabs.Tab>.lyricsEndpoint(): BrowseEndpoint? = endpointOfType(MUSIC_PAGE_TYPE_TRACK_LYRICS, "MPLY")

internal fun List<Tabs.Tab>.relatedEndpoint(): BrowseEndpoint? = endpointOfType(MUSIC_PAGE_TYPE_TRACK_RELATED, "MPTR")

private fun List<Tabs.Tab>.endpointOfType(
    pageType: String,
    browseIdPrefix: String,
): BrowseEndpoint? =
    mapNotNull { it.tabRenderer.endpoint?.browseEndpoint }.firstOrNull {
        it.browseEndpointContextSupportedConfigs?.browseEndpointContextMusicConfig?.pageType == pageType ||
            it.browseId.startsWith(browseIdPrefix)
    }

data class NextResult(
    val title: String? = null,
    val items: List<SongItem>,
    val currentIndex: Int? = null,
    val lyricsEndpoint: BrowseEndpoint? = null,
    val relatedEndpoint: BrowseEndpoint? = null,
    val continuation: String?,
    val endpoint: WatchEndpoint, // current or continuation next endpoint
    val automixStart: Int? = null, // index of the first automix song in items, when the list ran into its automix
)

object NextPage {
    fun fromPlaylistPanelVideoRenderer(renderer: PlaylistPanelVideoRenderer): SongItem? {
        val longByLineRuns = renderer.longBylineText?.runs?.splitBySeparator() ?: return null

        // Extract library tokens using the new method that properly handles multiple toggle items
        val libraryTokens = PageHelper.extractLibraryTokensFromMenuItems(renderer.menu?.menuRenderer?.items)

        return SongItem(
            id = renderer.videoId
                ?: renderer.navigationEndpoint.watchEndpoint?.videoId
                ?: return null,
            title =
                renderer.title
                    ?.runs
                    ?.firstOrNull()
                    ?.text ?: return null,
            artists = PageHelper.extractArtists(renderer.longBylineText.runs),
            album =
                longByLineRuns
                    .getOrNull(1)
                    ?.firstOrNull()
                    ?.takeIf {
                        it.navigationEndpoint?.browseEndpoint != null
                    }?.let {
                        Album(
                            name = it.text,
                            id = it.navigationEndpoint?.browseEndpoint?.browseId!!,
                        )
                    },
            duration =
                renderer.lengthText
                    ?.runs
                    ?.firstOrNull()
                    ?.text
                    ?.parseTime() ?: return null,
            musicVideoType = renderer.navigationEndpoint.musicVideoType,
            thumbnail =
                renderer.thumbnail.thumbnails
                    .lastOrNull()
                    ?.url ?: return null,
            explicit =
                renderer.badges?.find {
                    it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                } != null,
            libraryAddToken = libraryTokens.addToken,
            libraryRemoveToken = libraryTokens.removeToken
        )
    }
}
