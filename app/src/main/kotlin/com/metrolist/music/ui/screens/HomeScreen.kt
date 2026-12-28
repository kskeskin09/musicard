/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens

import com.metrolist.music.ui.utils.albumCoverSource
import com.metrolist.music.ui.utils.coverSource
import com.metrolist.music.db.entities.AlbumEntity
import com.metrolist.music.db.entities.ArtistEntity
import com.metrolist.music.db.entities.EventWithSong
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.clickable

import com.metrolist.music.constants.RecentPlaylistsKey
import com.metrolist.music.utils.parseRecentPlaylists
import com.metrolist.music.ui.screens.library.PlaylistCover

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import com.metrolist.music.ui.component.RefreshIndicator
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.metrolist.music.LocalNavController
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.AlbumItem
import com.metrolist.innertube.models.ArtistItem
import com.metrolist.innertube.models.EpisodeItem
import com.metrolist.innertube.models.PlaylistItem
import com.metrolist.innertube.models.PodcastItem
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.WatchEndpoint
import com.metrolist.innertube.models.YTItem
import com.metrolist.innertube.utils.completed
import com.metrolist.innertube.utils.parseCookieString
import com.metrolist.music.LocalDatabase
import com.metrolist.music.LocalArtistNameAliases
import com.metrolist.music.LocalListenTogetherManager
import com.metrolist.music.LocalPlayerAwareWindowInsets
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.constants.AutoRadioQueueKey
import com.metrolist.music.constants.InnerTubeCookieKey
import com.metrolist.music.constants.ListItemHeight
import com.metrolist.music.constants.ListThumbnailSize
import com.metrolist.music.constants.RandomizeHomeOrderKey
import com.metrolist.music.constants.HomeSectionOrderKey
import com.metrolist.music.constants.ThumbnailCornerRadius
import com.metrolist.music.db.entities.Album
import com.metrolist.music.db.entities.Artist
import com.metrolist.music.db.entities.LocalItem
import com.metrolist.music.db.entities.Playlist
import com.metrolist.music.db.entities.PlaylistEntity
import com.metrolist.music.db.entities.PlaylistSongMap
import com.metrolist.music.db.entities.Song
import com.metrolist.music.extensions.toMediaItem
import com.metrolist.music.models.toMediaMetadata
import com.metrolist.music.playback.queues.ListQueue
import com.metrolist.music.playback.queues.LocalAlbumRadio
import com.metrolist.music.playback.queues.YouTubeAlbumRadio
import com.metrolist.music.playback.queues.YouTubeQueue
import com.metrolist.music.ui.component.ChipsRow
import com.metrolist.music.ui.component.HideOnScrollFAB
import com.metrolist.music.ui.component.LocalBottomSheetPageState
import com.metrolist.music.ui.component.LocalMenuState
import com.metrolist.music.ui.component.NavigationTitle
import com.metrolist.music.ui.component.RandomizeGridItem
import com.metrolist.music.ui.component.AlbumListItem
import com.metrolist.music.ui.component.ArtistListItem
import com.metrolist.music.ui.component.SongListItem
import com.metrolist.music.ui.component.SpeedDialGridItem
import com.metrolist.music.ui.component.ItemThumbnail
import com.metrolist.music.ui.component.YouTubeListItem
import com.metrolist.music.ui.component.shimmer.ShimmerHost
import com.metrolist.music.ui.component.shimmer.TextPlaceholder
import com.metrolist.music.ui.menu.AlbumMenu
import com.metrolist.music.ui.menu.ArtistMenu
import com.metrolist.music.ui.menu.SongMenu
import com.metrolist.music.ui.menu.YouTubeAlbumMenu
import com.metrolist.music.ui.menu.YouTubeArtistMenu
import com.metrolist.music.ui.menu.YouTubePlaylistMenu
import com.metrolist.music.ui.menu.YouTubeSongMenu
import com.metrolist.music.ui.utils.SnapLayoutInfoProvider
import com.metrolist.music.ui.utils.resize
import com.metrolist.music.utils.joinByBullet
import com.metrolist.music.utils.joinToArtistString
import com.metrolist.music.utils.ArtistNameAliases
import com.metrolist.music.utils.makeTimeString
import com.metrolist.music.utils.rememberEnumPreference
import com.metrolist.music.utils.rememberPreference
import com.metrolist.music.viewmodels.CommunityPlaylistItem
import com.metrolist.music.viewmodels.HomeViewModel
import com.metrolist.music.viewmodels.mixQuickPicks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.random.Random

sealed class HomeSection(
    val id: String,
    val baseWeight: Int,
) {
    data object SpeedDial : HomeSection("speed_dial", 100)

    data object QuickPicks : HomeSection("quick_picks", 90)

    data object AlbumsForYou : HomeSection("albums_for_you", 88)

    data object Recents : HomeSection("recents", 86)

    data object DailyDiscover : HomeSection("daily_discover", 80)

    data object KeepListening : HomeSection("keep_listening", 50)

    data object AccountPlaylists : HomeSection("account_playlists", 40)

    data object ForgottenFavorites : HomeSection("forgotten_favorites", 30)

    data object FromTheCommunity : HomeSection("from_the_community", 20)

    data class SimilarRecommendation(
        val index: Int,
    ) : HomeSection("similar_recommendation_$index", 10)

    data class HomePageSection(
        val index: Int,
    ) : HomeSection("home_page_section_$index", 10)

    data object MoodAndGenres : HomeSection("mood_and_genres", 5)

    data object NewForYou : HomeSection("new_for_you", 85)

    data object ArtistSpotlight : HomeSection("artist_spotlight", 60)

    data object NewFromArtists : HomeSection("new_from_artists", 45)

    data object MoodSongs : HomeSection("mood_songs", 35)

    /** The id of the row under Content > Edit home screen that moves this section. */
    val layoutId: String
        get() =
            when (this) {
                is SimilarRecommendation -> HomeLayout.SIMILAR
                is HomePageSection -> HomeLayout.YOUTUBE
                else -> id
            }
}

@Composable
fun CommunityPlaylistCard(
    item: CommunityPlaylistItem,
    onClick: () -> Unit,
    onSongClick: (SongItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current
    val listenTogetherManager = LocalListenTogetherManager.current
    val isListenTogetherGuest = listenTogetherManager?.let { it.isInRoom && !it.isHost } ?: false
    val scope = rememberCoroutineScope()
    val artistNameAliases = LocalArtistNameAliases.current

    // The same raised color as the app's other cards, instead of Material's tinted surface.
    val containerColor = com.metrolist.music.ui.theme.pageRaisedColor()

    val dbPlaylist by database.playlistByBrowseId(item.playlist.id).collectAsStateWithLifecycle(initialValue = null)
    val isBookmarked = dbPlaylist?.playlist?.bookmarkedAt != null

    Card(
        modifier =
            modifier
                .width(320.dp)
                .height(420.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = containerColor,
            ),
        shape = RoundedCornerShape(28.dp),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 2x2 Grid of thumbnails
                Box(
                    modifier =
                        Modifier
                            .coverSource(item.playlist)
                            .size(100.dp)
                            .clip(RoundedCornerShape(12.dp)),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.weight(1f)) {
                            AsyncImage(
                                model =
                                    item.songs
                                        .getOrNull(0)
                                        ?.thumbnail
                                        ?.resize(200, 200),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .fillMaxSize(),
                            )
                            AsyncImage(
                                model =
                                    item.songs
                                        .getOrNull(1)
                                        ?.thumbnail
                                        ?.resize(200, 200),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .fillMaxSize(),
                            )
                        }
                        Row(modifier = Modifier.weight(1f)) {
                            AsyncImage(
                                model =
                                    item.songs
                                        .getOrNull(2)
                                        ?.thumbnail
                                        ?.resize(200, 200),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .fillMaxSize(),
                            )
                            AsyncImage(
                                model =
                                    item.songs
                                        .getOrNull(3)
                                        ?.thumbnail
                                        ?.resize(200, 200),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .fillMaxSize(),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = item.playlist.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text =
                            item.playlist.author?.let {
                                ArtistNameAliases.resolve(artistNameAliases, it.id, it.name)
                            }.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                    )
                }
            }

            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp),
            ) {
                item.songs.take(3).forEach { song ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .combinedClickable(onClick = { onSongClick(song) }),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AsyncImage(
                            model = song.thumbnail.resize(200, 200),
                            contentDescription = null,
                            modifier =
                                Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                            Text(
                                text = song.artists.joinToArtistString(" ${stringResource(R.string.and)} ") {
                                    ArtistNameAliases.resolve(artistNameAliases, it.id, it.name)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            ) {
                IconButton(
                    onClick = {
                        if (!isListenTogetherGuest) {
                            item.playlist.playEndpoint?.let {
                                playerConnection?.playQueue(YouTubeQueue(it))
                            }
                        }
                    },
                    modifier =
                        Modifier
                            .size(48.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_widget_play),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp),
                    )
                }

                IconButton(
                    onClick = {
                        if (!isListenTogetherGuest) {
                            item.playlist.radioEndpoint?.let {
                                playerConnection?.playQueue(YouTubeQueue(it))
                            }
                        }
                    },
                    modifier =
                        Modifier
                            .size(48.dp)
                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f), CircleShape),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.radio),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(24.dp),
                    )
                }

                IconButton(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            if (dbPlaylist?.playlist == null) {
                                val playlistEntity =
                                    PlaylistEntity(
                                        name = item.playlist.title,
                                        browseId = item.playlist.id,
                                        thumbnailUrl = item.playlist.thumbnail,
                                        remoteSongCount =
                                            item.playlist.songCountText
                                                ?.split(" ")
                                                ?.firstOrNull()
                                                ?.toIntOrNull(),
                                        playEndpointParams = item.playlist.playEndpoint?.params,
                                        shuffleEndpointParams = item.playlist.shuffleEndpoint?.params,
                                        radioEndpointParams = item.playlist.radioEndpoint?.params,
                                    ).toggleLike()
                                val songMetadata =
                                    item.songs
                                        .ifEmpty {
                                            YouTube
                                                .playlist(item.playlist.id)
                                                .completed()
                                                .getOrNull()
                                                ?.songs
                                                .orEmpty()
                                        }.map { it.toMediaMetadata() }
                                if (songMetadata.isNotEmpty()) {
                                    database.withTransaction {
                                        insert(playlistEntity)
                                        songMetadata.onEach { insert(it) }
                                        val songIds = songMetadata.map { it.id to it.setVideoId }
                                        val createdPlaylist = database.playlistBlocking(playlistEntity.id)
                                        if (createdPlaylist != null) {
                                            addSongsToPlaylist(createdPlaylist, songIds)
                                        }
                                    }
                                }
                            } else {
                                database.transaction {
                                    val currentPlaylist = dbPlaylist!!.playlist
                                    update(currentPlaylist.toggleLike())
                                }
                            }
                        }
                    },
                    modifier =
                        Modifier
                            .size(48.dp)
                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f), CircleShape),
                ) {
                    Icon(
                        painter = painterResource(if (isBookmarked) R.drawable.library_add_check else R.drawable.library_add),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DailyDiscoverCard(
    dailyDiscover: com.metrolist.music.viewmodels.DailyDiscoverItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val navController = LocalNavController.current
    val database = LocalDatabase.current
    val playCount by database.getLifetimePlayCount(dailyDiscover.recommendation.id).collectAsStateWithLifecycle(initialValue = 0)
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val artistNameAliases = LocalArtistNameAliases.current

    val song = dailyDiscover.recommendation as? SongItem
    val playsString = stringResource(R.string.plays)

    Card(
        modifier =
            modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(28.dp))
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (song != null) {
                            menuState.show {
                                YouTubeSongMenu(
                                    song = song,
                                    onDismiss = { menuState.dismiss() },
                                )
                            }
                        }
                    },
                ),
        colors =
            CardDefaults.cardColors(
                containerColor = com.metrolist.music.ui.theme.pageRaisedColor(),
            ),
        shape = RoundedCornerShape(28.dp),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model =
                    ImageRequest
                        .Builder(LocalContext.current)
                        .data(dailyDiscover.recommendation.thumbnail?.resize(1080, 1080))
                        .crossfade(true)
                        .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .fillMaxSize(),
            )

            if (maxWidth > 200.dp) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(
                                brush =
                                    Brush.verticalGradient(
                                        colors =
                                            listOf(
                                                Color.Black.copy(alpha = 0.3f),
                                                Color.Transparent,
                                                Color.Black.copy(alpha = 0.6f),
                                                Color.Black.copy(alpha = 0.9f),
                                            ),
                                    ),
                            ),
                )

                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = dailyDiscover.recommendation.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                        )
                        Text(
                            text =
                                buildString {
                                    append(
                                        (dailyDiscover.recommendation as? SongItem)
                                            ?.artists
                                            ?.joinToArtistString(" ${stringResource(R.string.and)} ") {
                                                ArtistNameAliases.resolve(artistNameAliases, it.id, it.name)
                                            }.orEmpty(),
                                    )
                                    if (playCount > 0) {
                                        append(" | $playCount $playsString")
                                    }
                                },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.7f),
                        )
                    }

                    val messages =
                        listOf(
                            R.string.daily_discover_sounds_like,
                            R.string.daily_discover_because_you_listen_to,
                            R.string.daily_discover_similar_to,
                            R.string.daily_discover_based_on,
                            R.string.daily_discover_for_fans_of,
                        )
                    val messageRes =
                        remember(dailyDiscover.seed.id) {
                            messages[kotlin.math.abs(dailyDiscover.seed.id.hashCode()) % messages.size]
                        }

                    Text(
                        text =
                            stringResource(
                                messageRes,
                                "${dailyDiscover.seed.title} • ${dailyDiscover.seed.artists.joinToArtistString(" ${stringResource(R.string.and)} ") {
                                    ArtistNameAliases.resolve(artistNameAliases, it.id, it.name)
                                }}",
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    snackbarHostState: SnackbarHostState,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val navController = LocalNavController.current
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val haptic = LocalHapticFeedback.current
    val listenTogetherManager = LocalListenTogetherManager.current
    val isListenTogetherGuest = listenTogetherManager?.let { it.isInRoom && !it.isHost } ?: false

    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsStateWithLifecycle()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()

    val quickPicks by viewModel.quickPicks.collectAsStateWithLifecycle()
    val quickPicksNew by viewModel.quickPicksNew.collectAsStateWithLifecycle()
    val quickPicksOnline by viewModel.quickPicksOnline.collectAsStateWithLifecycle()
    val forgottenFavorites by viewModel.forgottenFavorites.collectAsStateWithLifecycle()
    val albumsForYou by viewModel.albumsForYou.collectAsStateWithLifecycle()
    val keepListening by viewModel.keepListening.collectAsStateWithLifecycle()
    val similarRecommendations by viewModel.similarRecommendations.collectAsStateWithLifecycle()
    val accountPlaylists by viewModel.accountPlaylists.collectAsStateWithLifecycle()
    val homePage by viewModel.homePage.collectAsStateWithLifecycle()
    val explorePage by viewModel.explorePage.collectAsStateWithLifecycle()
    val dailyDiscover by viewModel.dailyDiscover.collectAsStateWithLifecycle()
    val communityPlaylists by viewModel.communityPlaylists.collectAsStateWithLifecycle()
    val newForYou by viewModel.newForYou.collectAsStateWithLifecycle()
    val artistSpotlights by viewModel.artistSpotlights.collectAsStateWithLifecycle()
    val newFromArtists by viewModel.newFromArtists.collectAsStateWithLifecycle()
    val vibes by viewModel.vibes.collectAsStateWithLifecycle()

    val allLocalItems by viewModel.allLocalItems.collectAsStateWithLifecycle()
    val allYtItems by viewModel.allYtItems.collectAsStateWithLifecycle()
    val speedDialItems by viewModel.speedDialItems.collectAsStateWithLifecycle()
    val pinnedSpeedDialItems by viewModel.pinnedSpeedDialItems.collectAsStateWithLifecycle()
    val selectedChip by viewModel.selectedChip.collectAsStateWithLifecycle()

    // Official podcast API data
    val savedPodcastShows by viewModel.savedPodcastShows.collectAsStateWithLifecycle()
    val episodesForLater by viewModel.episodesForLater.collectAsStateWithLifecycle()

    val isLoading: Boolean by viewModel.isLoading.collectAsStateWithLifecycle()
    val isMoodAndGenresLoading = isLoading && explorePage?.moodAndGenres == null
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val isRandomizing by viewModel.isRandomizing.collectAsStateWithLifecycle()
    val pullRefreshState = rememberPullToRefreshState()

    val quickPicksLazyGridState = com.metrolist.music.ui.utils.TabStates.grid("home/quickPicksLazyGridState")
    val forgottenFavoritesLazyGridState = com.metrolist.music.ui.utils.TabStates.grid("home/forgottenFavoritesLazyGridState")

    // Recently played: the last 16 songs, and the last albums, artists and playlists.
    val context = LocalContext.current
    val recentEvents by viewModel.recentEvents.collectAsStateWithLifecycle()
    val recentPlaylistsRaw by viewModel.recentPlaylistsRaw.collectAsStateWithLifecycle()
    val savedPlaylists by viewModel.savedPlaylists.collectAsStateWithLifecycle()
    val recentSongs = remember(recentEvents) { recentEvents.map { it.song }.distinctBy { it.id }.take(HomeRowsCount) }
    val recentCollections =
        remember(recentEvents, recentPlaylistsRaw, savedPlaylists) {
            buildRecentCollections(recentEvents, parseRecentPlaylists(recentPlaylistsRaw), savedPlaylists).take(10)
        }
    val recentsLazyGridState = com.metrolist.music.ui.utils.TabStates.grid("home/recentsLazyGridState")
    // Quick Picks: the speed dial's songs topped up with the other picks, every other one a new song.
    val quickPickSongs =
        remember(speedDialItems, quickPicks, quickPicksNew, quickPicksOnline, homePage?.sections) {
            val familiar =
                speedDialItems.filterIsInstance<SongItem>() +
                    quickPicks.orEmpty().map { song ->
                        SongItem(
                            id = song.id,
                            title = song.title,
                            artists = song.artists.map { com.metrolist.innertube.models.Artist(name = it.name, id = it.id) },
                            thumbnail = song.thumbnailUrl ?: "",
                        )
                    } +
                    quickPicksOnline +
                    homePage?.sections.orEmpty().flatMap { it.items }.filterIsInstance<SongItem>()
            mixQuickPicks(familiar, quickPicksNew, HomeRowsCount)
        }

    val accountName by viewModel.accountName.collectAsStateWithLifecycle()
    val accountImageUrl by viewModel.accountImageUrl.collectAsStateWithLifecycle()
    val innerTubeCookie by rememberPreference(InnerTubeCookieKey, "")
    val randomizeHomeOrder by viewModel.randomizeHomeOrder.collectAsStateWithLifecycle()
    val homeOrderRaw by rememberPreference(HomeSectionOrderKey, "")
    val homeOrder = remember(homeOrderRaw) { HomeLayout.parse(homeOrderRaw) }
    val autoRadioQueue by rememberPreference(AutoRadioQueueKey, defaultValue = true)

    LaunchedEffect(Unit) { viewModel.loadHomeData() }


    val isLoggedIn =
        remember(innerTubeCookie) {
            "SAPISID" in parseCookieString(innerTubeCookie)
        }
    val url = if (isLoggedIn) accountImageUrl else null

    // Extract unique podcasts from episodes for "Podcast Channels" row
    // Cache the podcasts to prevent them from disappearing during refresh
    var cachedPodcasts by remember { mutableStateOf<List<PodcastItem>>(emptyList()) }

    val featuredPodcasts =
        remember(homePage, selectedChip) {
            if (selectedChip == null) {
                cachedPodcasts = emptyList()
                emptyList()
            } else {
                val newPodcasts =
                    homePage
                        ?.sections
                        ?.flatMap { it.items }
                        ?.filterIsInstance<EpisodeItem>()
                        ?.mapNotNull { episode ->
                            episode.podcast?.let { podcast ->
                                PodcastItem(
                                    id = podcast.id,
                                    title = podcast.name,
                                    author = episode.author,
                                    episodeCountText = null,
                                    thumbnail = episode.thumbnail,
                                    playEndpoint = null,
                                    shuffleEndpoint = null,
                                )
                            }
                        }?.distinctBy { it.id }
                        ?.shuffled()
                        ?.take(10)
                        ?: emptyList()

                // Only update cache if we got valid data; keep old data during refresh
                if (newPodcasts.isNotEmpty()) {
                    cachedPodcasts = newPodcasts
                }
                cachedPodcasts
            }
        }

    val scope = rememberCoroutineScope()
    // Track randomization job
    var randomizeJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    val lazylistState = com.metrolist.music.ui.utils.TabStates.list("home/list")
    val backStackEntry by navController.currentBackStackEntryAsState()
    val scrollToTop =
        backStackEntry?.savedStateHandle?.getStateFlow("scrollToTop", false)?.collectAsStateWithLifecycle()

    var randomSeed by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }

    // The mood chips (Energize, Commute...) stay hidden until the list is pulled down again
    // while it is already at the top; refreshing or reopening the tab hides them again.
    var showChips by rememberSaveable { mutableStateOf(false) }
    val revealChipsConnection =
        remember(lazylistState) {
            object : NestedScrollConnection {
                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (!showChips && source == NestedScrollSource.UserInput && available.y > 0f &&
                        !lazylistState.canScrollBackward
                    ) {
                        showChips = true
                        // This pull only shows the chips; the next one refreshes.
                        return available
                    }
                    return Offset.Zero
                }
            }
        }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            randomSeed = System.currentTimeMillis()
            if (selectedChip == null) showChips = false
            // Like opening the app again: every sideways row starts from its beginning.
            com.metrolist.music.ui.utils.TabStates.scrollRowsToStart("home", except = setOf("home/list"))
        }
    }

    LaunchedEffect(scrollToTop?.value) {
        if (scrollToTop?.value == true) {
            // Like opening Home again: no chip filter, chips hidden, back at the top.
            selectedChip?.let { viewModel.toggleChip(it) }
            showChips = false
            lazylistState.animateScrollToItem(0)
            backStackEntry?.savedStateHandle?.set("scrollToTop", false)
        }
    }

    LaunchedEffect(Unit) {
        snapshotFlow {
            lazylistState.layoutInfo.visibleItemsInfo
                .lastOrNull()
                ?.index
        }.collect { lastVisibleIndex ->
            val len = lazylistState.layoutInfo.totalItemsCount
            if (lastVisibleIndex != null && lastVisibleIndex >= len - 3) {
                viewModel.loadMoreYouTubeItems(homePage?.continuation)
            }
        }
    }

    if (selectedChip != null) {
        BackHandler {
            // if a chip is selected, go back to the normal homepage first
            viewModel.toggleChip(selectedChip)
        }
    }

    val artistNameAliases = LocalArtistNameAliases.current
    val andSeparator = " ${stringResource(R.string.and)} "
    val ytGridItem: @Composable (YTItem) -> Unit = { item ->
        HomeCoverCard(
            title =
                if (item is ArtistItem) {
                    ArtistNameAliases.resolve(artistNameAliases, item.id, item.title)
                } else {
                    item.title
                },
            subtitle =
                when (item) {
                    is SongItem ->
                        item.artists.joinToArtistString(andSeparator) { ArtistNameAliases.resolve(artistNameAliases, it.id, it.name) }
                    is AlbumItem ->
                        joinByBullet(
                            item.artists?.joinToArtistString(andSeparator) { ArtistNameAliases.resolve(artistNameAliases, it.id, it.name) },
                            item.year?.toString(),
                        ).ifBlank { stringResource(R.string.library_kind_album) }
                    is ArtistItem -> stringResource(R.string.library_kind_artist)
                    is PlaylistItem ->
                        joinByBullet(item.author?.let { ArtistNameAliases.resolve(artistNameAliases, it.id, it.name) }, item.songCountText)
                    is PodcastItem ->
                        joinByBullet(item.author?.let { ArtistNameAliases.resolve(artistNameAliases, it.id, it.name) }, item.episodeCountText)
                    is EpisodeItem ->
                        joinByBullet(
                            item.author?.let { ArtistNameAliases.resolve(artistNameAliases, it.id, it.name) },
                            makeTimeString(item.duration?.times(1000L)),
                        )
                },
            centered = item is ArtistItem,
            clickModifier =
                Modifier
                    .combinedClickable(
                        onClick = {
                            when (item) {
                                is SongItem -> {
                                    if (!isListenTogetherGuest) {
                                        playerConnection.playQueue(
                                            if (autoRadioQueue) {
                                                YouTubeQueue(
                                                    item.endpoint ?: WatchEndpoint(
                                                        videoId = item.id,
                                                    ),
                                                    item.toMediaMetadata(),
                                                )
                                            } else {
                                                ListQueue(
                                                    title = item.title,
                                                    items = listOf(item.toMediaItem())
                                                )
                                            }
                                        )
                                    }
                                }

                                is AlbumItem -> {
                                    navController.navigate("album/${item.id}")
                                }

                                is ArtistItem -> {
                                    navController.navigate("artist/${item.id}")
                                }

                                is PlaylistItem -> {
                                    navController.navigate("online_playlist/${item.id}")
                                }

                                is PodcastItem -> {
                                    navController.navigate("online_podcast/${item.id}")
                                }

                                is EpisodeItem -> {
                                    if (!isListenTogetherGuest) {
                                        playerConnection.playQueue(
                                            ListQueue(
                                                title = item.title,
                                                items = listOf(item.toMediaMetadata().toMediaItem()),
                                            ),
                                        )
                                    }
                                }
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                when (item) {
                                    is SongItem -> {
                                        YouTubeSongMenu(
                                            song = item,
                                            onDismiss = menuState::dismiss,
                                        )
                                    }

                                    is AlbumItem -> {
                                        YouTubeAlbumMenu(
                                            albumItem = item,
                                            onDismiss = menuState::dismiss,
                                        )
                                    }

                                    is ArtistItem -> {
                                        YouTubeArtistMenu(
                                            artist = item,
                                            onDismiss = menuState::dismiss,
                                        )
                                    }

                                    is PlaylistItem -> {
                                        YouTubePlaylistMenu(
                                            playlist = item,
                                            coroutineScope = scope,
                                            onDismiss = menuState::dismiss,
                                        )
                                    }

                                    is PodcastItem -> {
                                        YouTubePlaylistMenu(
                                            playlist = item.asPlaylistItem(),
                                            coroutineScope = scope,
                                            onDismiss = menuState::dismiss,
                                        )
                                    }

                                    is EpisodeItem -> {
                                        YouTubeSongMenu(
                                            song = item.asSongItem(),
                                            onDismiss = menuState::dismiss,
                                        )
                                    }
                                }
                            }
                        },
                    ),
        ) { size, shape ->
            HomeItemCover(
                item.thumbnail,
                size,
                shape,
                isActive = item.id in listOf(mediaMetadata?.album?.id, mediaMetadata?.id),
                isPlaying = isPlaying,
                modifier = Modifier.coverSource(item),
            )
        }
    }

    val homeSections =
        remember(
            randomizeHomeOrder,
            homeOrder,
            randomSeed,
            selectedChip,
            speedDialItems,
            quickPicks,
            dailyDiscover,
            keepListening,
            accountPlaylists,
            forgottenFavorites,
            communityPlaylists,
            similarRecommendations,
            homePage?.sections,
            explorePage?.moodAndGenres,
            newForYou,
            artistSpotlights,
            newFromArtists,
            vibes,
        ) {
            val list = mutableListOf<HomeSection>()
            val chipActive = selectedChip != null

            // Our own sections; each one hides itself when it has nothing to show.
            if (!chipActive) {
                list.add(HomeSection.QuickPicks)
                list.add(HomeSection.AlbumsForYou)
                list.add(HomeSection.Recents)
                list.add(HomeSection.ForgottenFavorites)
            }
            if (!chipActive && communityPlaylists?.isNotEmpty() == true) list.add(HomeSection.FromTheCommunity)
            if (!chipActive && dailyDiscover?.isNotEmpty() == true) list.add(HomeSection.DailyDiscover)
            if (!chipActive && keepListening?.isNotEmpty() == true) list.add(HomeSection.KeepListening)
            if (!chipActive && accountPlaylists?.isNotEmpty() == true) list.add(HomeSection.AccountPlaylists)
            if (!chipActive && newForYou?.isNotEmpty() == true) list.add(HomeSection.NewForYou)
            if (!chipActive && artistSpotlights?.isNotEmpty() == true) list.add(HomeSection.ArtistSpotlight)
            if (!chipActive && newFromArtists?.isNotEmpty() == true) list.add(HomeSection.NewFromArtists)
            if (!chipActive && vibes?.isNotEmpty() == true) list.add(HomeSection.MoodSongs)

            if (!chipActive) {
                similarRecommendations?.indices?.forEach { i ->
                    list.add(HomeSection.SimilarRecommendation(i))
                }
            }

            homePage?.sections?.indices?.forEach { i ->
                list.add(HomeSection.HomePageSection(i))
            }

            if (explorePage?.moodAndGenres != null) list.add(HomeSection.MoodAndGenres)

            if (randomizeHomeOrder) {
                // Every section takes part, so the page really changes on each refresh (before,
                // our own sections always stayed on top and the shuffle was hard to notice).
                list.sortedByDescending { section ->
                    // Use a stable seed for each section based on the session seed + section ID hash
                    // This ensures the weight for a specific section remains constant during a session (until refresh)
                    // even if other sections appear/disappear, preventing jumping.
                    val sectionRandom = Random(randomSeed + section.id.hashCode())

                    // Flatten the base values to allow for more overlap and variation
                    // All "main" sections start closer together
                    val base =
                        when (section) {
                            HomeSection.SpeedDial,
                            HomeSection.QuickPicks,
                            HomeSection.DailyDiscover,
                            HomeSection.NewForYou,
                            -> 500

                            // Top tier starts equal

                            HomeSection.KeepListening,
                            HomeSection.AccountPlaylists,
                            HomeSection.ForgottenFavorites,
                            HomeSection.FromTheCommunity,
                            HomeSection.AlbumsForYou,
                            HomeSection.Recents,
                            HomeSection.ArtistSpotlight,
                            HomeSection.NewFromArtists,
                            HomeSection.MoodSongs,
                            -> 300

                            // Middle tier starts equal

                            else -> 100 // Bottom tier
                        }

                    val modifier =
                        when (section) {
                            // Top tier: High variance to allow shuffling among themselves
                            // Range: [500-200, 500+400] = [300, 900]
                            HomeSection.SpeedDial,
                            HomeSection.QuickPicks,
                            HomeSection.DailyDiscover,
                            HomeSection.NewForYou,
                            -> sectionRandom.nextInt(-200, 400)

                            // Middle tier: Can jump up to challenge top tier, or drop lower
                            // Range: [300-100, 300+400] = [200, 700]
                            // This allows them to occasionally appear above a "bad roll" top tier item
                            HomeSection.KeepListening,
                            HomeSection.AccountPlaylists,
                            HomeSection.ForgottenFavorites,
                            HomeSection.FromTheCommunity,
                            HomeSection.AlbumsForYou,
                            HomeSection.Recents,
                            HomeSection.ArtistSpotlight,
                            HomeSection.NewFromArtists,
                            HomeSection.MoodSongs,
                            -> sectionRandom.nextInt(-100, 400)

                            // Bottom tier: Standard variance
                            else -> sectionRandom.nextInt(-50, 50)
                        }
                    base + modifier
                }
            } else {
                // The order chosen under Content > Edit home screen; rows of one kind keep their own order.
                list.sortedWith(
                    compareBy<HomeSection> { homeOrder.indexOf(it.layoutId) }
                        .thenBy {
                            when (it) {
                                is HomeSection.SimilarRecommendation -> it.index
                                is HomeSection.HomePageSection -> it.index
                                else -> 0
                            }
                        },
                )
            }
        }

    // Back to the first column only when the songs really change (not when coming back to Home).
    var quickPicksSeen by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(quickPicks) {
        val hash = quickPicks?.hashCode() ?: 0
        if (quickPicksSeen != 0 && quickPicksSeen != hash) quickPicksLazyGridState.scrollToItem(0)
        quickPicksSeen = hash
    }

    var forgottenSeen by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(forgottenFavorites) {
        val hash = forgottenFavorites?.hashCode() ?: 0
        if (forgottenSeen != 0 && forgottenSeen != hash) forgottenFavoritesLazyGridState.scrollToItem(0)
        forgottenSeen = hash
    }

    PullToRefreshBox(
        state = pullRefreshState,
        isRefreshing = isRefreshing,
        onRefresh = viewModel::refresh,
        indicator = {
            RefreshIndicator(
                isRefreshing = isRefreshing,
                state = pullRefreshState,
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(LocalPlayerAwareWindowInsets.current.asPaddingValues()),
            )
        },
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopStart,
        ) {
            val horizontalLazyGridItemWidthFactor = if (maxWidth * 0.475f >= 320.dp) 0.475f else 0.9f
            val horizontalLazyGridItemWidth = maxWidth * horizontalLazyGridItemWidthFactor
            val quickPicksSnapLayoutInfoProvider =
                remember(quickPicksLazyGridState) {
                    SnapLayoutInfoProvider(
                        lazyGridState = quickPicksLazyGridState,
                        positionInLayout = { layoutSize, itemSize ->
                            (layoutSize * horizontalLazyGridItemWidthFactor / 2f - itemSize / 2f)
                        },
                    )
                }
            val forgottenFavoritesSnapLayoutInfoProvider =
                remember(forgottenFavoritesLazyGridState) {
                    SnapLayoutInfoProvider(
                        lazyGridState = forgottenFavoritesLazyGridState,
                        positionInLayout = { layoutSize, itemSize ->
                            (layoutSize * horizontalLazyGridItemWidthFactor / 2f - itemSize / 2f)
                        },
                    )
                }

            LazyColumn(
                state = lazylistState,
                // A little extra room at the end, so the last section (Moods and genres) clears
                // the mini player, or the bottom bar when nothing is playing.
                contentPadding =
                    LocalPlayerAwareWindowInsets.current
                        .add(WindowInsets(bottom = 24.dp))
                        .asPaddingValues(),
                modifier = Modifier.nestedScroll(revealChipsConnection),
            ) {
                // The chips row stays in the list so that hiding it (on refresh) can slide it back up
                // smoothly instead of making it vanish at once.
                val chipsVisible = showChips || selectedChip != null
                item(key = "mood_chips") {
                    AnimatedVisibility(
                        visible = chipsVisible,
                        enter = expandVertically(tween(200), expandFrom = Alignment.Top) + fadeIn(tween(200)),
                        exit = shrinkVertically(tween(250), shrinkTowards = Alignment.Top) +
                            slideOutVertically(tween(250)) { -it } + fadeOut(tween(200)),
                    ) {
                        ChipsRow(
                            chips = homePage?.chips?.map { it to it.title } ?: emptyList(),
                            currentValue = selectedChip,
                            onValueUpdate = {
                                viewModel.toggleChip(it)
                            },
                        )
                    }
                }

                if (selectedChip == null && com.metrolist.music.ui.screens.wrapped.WrapAvailability.isAvailable()) {
                    item(key = "wrap_card") {
                        com.metrolist.music.ui.screens.wrapped.WrapHomeCard(onClick = { navController.navigate("wrapped") })
                    }
                }

                if (chipsVisible && isLoading && homePage?.chips.isNullOrEmpty()) {
                    item(key = "chips_shimmer") {
                        ShimmerHost(showGradient = false) {
                            LazyRow(
                                state = com.metrolist.music.ui.utils.TabStates.list("home/chips_shimmer"),
                                contentPadding =
                                    WindowInsets.systemBars
                                        .only(WindowInsetsSides.Horizontal)
                                        .asPaddingValues(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                items(5) {
                                    TextPlaceholder(
                                        height = 30.dp,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.width(72.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Show podcast sections FIRST when podcast chip is selected (fixed at top)
                if (selectedChip?.title?.contains("Podcast", ignoreCase = true) == true) {
                    // Show "Your Shows" section from official API
                    if (savedPodcastShows.isNotEmpty()) {
                        item(key = "00_your_shows_title") {
                            NavigationTitle(
                                title = stringResource(R.string.your_shows),
                                onClick = {
                                    navController.navigate("youtube_browse/FEmusic_library_non_music_audio_list")
                                },
                            )
                        }

                        item(key = "00_your_shows_list") {
                            HomeSnapRow(
                                stateKey = "home/00_your_shows_list",
                                contentPadding = HomeRowPadding,
                                horizontalArrangement = Arrangement.spacedBy(HomeRowSpacing),
                            ) {
                                items(savedPodcastShows.distinctBy { it.id }, key = { "home_saved_podcast_${it.id}" }) { podcast ->
                                    ytGridItem(podcast)
                                }
                            }
                        }
                    }

                    // Show "Episodes for Later" section from official API
                    if (episodesForLater.isNotEmpty()) {
                        item(key = "00_episodes_for_later_title") {
                            NavigationTitle(
                                title = stringResource(R.string.episodes_for_later),
                                onClick = {
                                    navController.navigate("online_playlist/SE")
                                },
                            )
                        }

                        item(key = "00_episodes_for_later_list") {
                            HomeSnapRow(
                                stateKey = "home/00_episodes_for_later_list",
                                contentPadding = HomeRowPadding,
                                horizontalArrangement = Arrangement.spacedBy(HomeRowSpacing),
                            ) {
                                items(episodesForLater.distinctBy { it.id }, key = { "home_episode_later_${it.id}" }) { episode ->
                                    ytGridItem(episode)
                                }
                            }
                        }
                    }

                    // Show Podcast Channels row if we have any (extracted from episodes)
                    // Only show if "Your Shows" from official API is empty (to avoid duplicates)
                    if (featuredPodcasts.isNotEmpty() && savedPodcastShows.isEmpty()) {
                        item(key = "0_podcast_channels_title") {
                            NavigationTitle(
                                title = stringResource(R.string.podcast_channels),
                            )
                        }

                        item(key = "0_podcast_channels_list") {
                            HomeSnapRow(
                                stateKey = "home/0_podcast_channels_list",
                                contentPadding = HomeRowPadding,
                                horizontalArrangement = Arrangement.spacedBy(HomeRowSpacing),
                            ) {
                                items(featuredPodcasts.distinctBy { it.id }, key = { "home_featured_podcast_${it.id}" }) { podcast ->
                                    ytGridItem(podcast)
                                }
                            }
                        }
                    }

                    // Render the regular sections from the chip (episodes grouped by category)
                    // Use key prefix "1_" to ensure episodes sort after channels "0_"
                    // Skip sections that duplicate official API sections (Your Shows, Episodes for Later)
                    homeSections.filterIsInstance<HomeSection.HomePageSection>().forEach { section ->
                        val sectionData = homePage?.sections?.getOrNull(section.index)
                        // Skip if this section duplicates an official API section
                        val skipTitles = listOf("your shows", "episodes for later", "podcast channels", "new episodes")
                        if (sectionData?.title?.lowercase()?.let { title -> skipTitles.any { title.contains(it) } } == true) {
                            return@forEach
                        }
                        sectionData?.let {
                            item(key = "1_chip_section_title_${section.index}") {
                                NavigationTitle(
                                    title = sectionData.title,
                                    label = sectionData.label,
                                    thumbnail =
                                        sectionData.thumbnail?.let { thumbnailUrl ->
                                            {
                                                val shape =
                                                    RoundedCornerShape(
                                                            ThumbnailCornerRadius,
                                                        )
                                                AsyncImage(
                                                    model = thumbnailUrl,
                                                    contentDescription = null,
                                                    modifier =
                                                        Modifier
                                                            .size(ListThumbnailSize)
                                                            .clip(shape),
                                                )
                                            }
                                        },
                                    onClick =
                                        sectionData.endpoint?.let { endpoint ->
                                            {
                                                when {
                                                    endpoint.browseId == "FEmusic_moods_and_genres" -> {
                                                        navController.openSearchTab()
                                                    }

                                                    endpoint.params != null -> {
                                                        navController.navigate(
                                                            "youtube_browse/${endpoint.browseId}?params=${endpoint.params}",
                                                        )
                                                    }

                                                    else -> {
                                                        navController.navigate("browse/${endpoint.browseId}")
                                                    }
                                                }
                                            }
                                        },
                                )
                            }

                            item(key = "1_chip_section_list_${section.index}") {
                                HomeSnapRow(
                                    stateKey = "home/1_chip_section_list_${section.index}",
                                    contentPadding = HomeRowPadding,
                                    horizontalArrangement = Arrangement.spacedBy(HomeRowSpacing),
                                ) {
                                    items(sectionData.items.distinctBy { it.id }, key = { "home_chip_section_${it.id}" }) { item ->
                                        ytGridItem(item)
                                    }
                                }
                            }
                        }
                    }
                }

                homeSections.forEach { section ->
                    when (section) {
                        HomeSection.SpeedDial -> {
                            speedDialItems.takeIf { it.isNotEmpty() }?.let { items ->
                                item(key = "speed_dial_title") {
                                    NavigationTitle(
                                        title = stringResource(R.string.speed_dial),
                                    )
                                }

                                item(key = "speed_dial_list") {
                                    val targetItemSize = 160.dp
                                    val availableWidth = maxWidth - 32.dp
                                    val columns = (availableWidth / targetItemSize).toInt().coerceAtLeast(3)
                                    val rows =
                                        if (columns >= 6) {
                                            1
                                        } else if (columns >= 4) {
                                            2
                                        } else {
                                            3
                                        }
                                    val itemsPerPage = columns * rows
                                    val itemWidth = availableWidth / columns

                                    val pagerState = rememberPagerState(pageCount = { (items.size + itemsPerPage - 1) / itemsPerPage })

                                    Column(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth(),
                                    ) {
                                        HorizontalPager(
                                            state = pagerState,
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            pageSpacing = 16.dp,
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .height(itemWidth * rows),
                                        ) { page ->
                                            val pageStartIndex = page * itemsPerPage
                                            val pageItems = items.drop(pageStartIndex).take(itemsPerPage)

                                            Column(modifier = Modifier.fillMaxSize()) {
                                                for (row in 0 until rows) {
                                                    Row(modifier = Modifier.fillMaxWidth()) {
                                                        for (col in 0 until columns) {
                                                            val itemIndex = row * columns + col

                                                            val isRandomizeSlot = (page == 0 && itemIndex == itemsPerPage - 1)

                                                            if (isRandomizeSlot) {
                                                                Box(
                                                                    modifier =
                                                                        Modifier
                                                                            .width(itemWidth)
                                                                            .height(itemWidth)
                                                                            .padding(4.dp),
                                                                ) {
                                                                    RandomizeGridItem(
                                                                        isLoading = isRandomizing,
                                                                        onClick = {
                                                                            if (isRandomizing) {
                                                                                randomizeJob?.cancel()
                                                                            } else if (!isListenTogetherGuest) {
                                                                                randomizeJob =
                                                                                    scope.launch {
                                                                                        val randomItem = viewModel.getRandomItem()
                                                                                        if (randomItem != null) {
                                                                                            when (randomItem) {
                                                                                                is SongItem -> {
                                                                                                    playerConnection.playQueue(
                                                                                                        if (autoRadioQueue) {
                                                                                                            YouTubeQueue(
                                                                                                                randomItem.endpoint
                                                                                                                    ?: WatchEndpoint(
                                                                                                                        videoId = randomItem.id,
                                                                                                                    ),
                                                                                                                randomItem.toMediaMetadata(),
                                                                                                            )
                                                                                                        } else {
                                                                                                            ListQueue(
                                                                                                                title = randomItem.title,
                                                                                                                items = listOf(randomItem.toMediaItem())
                                                                                                            )
                                                                                                        }
                                                                                                    )
                                                                                                }

                                                                                                is AlbumItem -> {
                                                                                                    navController.navigate(
                                                                                                        "album/${randomItem.id}",
                                                                                                    )
                                                                                                }

                                                                                                is ArtistItem -> {
                                                                                                    navController.navigate(
                                                                                                        "artist/${randomItem.id}",
                                                                                                    )
                                                                                                }

                                                                                                is PlaylistItem -> {
                                                                                                    navController.navigate(
                                                                                                        "online_playlist/${randomItem.id}",
                                                                                                    )
                                                                                                }

                                                                                                is PodcastItem -> {
                                                                                                    navController.navigate(
                                                                                                        "online_podcast/${randomItem.id}",
                                                                                                    )
                                                                                                }

                                                                                                is EpisodeItem -> {
                                                                                                    playerConnection.playQueue(
                                                                                                        ListQueue(
                                                                                                            title = randomItem.title,
                                                                                                            items =
                                                                                                                listOf(
                                                                                                                    randomItem
                                                                                                                        .toMediaMetadata()
                                                                                                                        .toMediaItem(),
                                                                                                                ),
                                                                                                        ),
                                                                                                    )
                                                                                                }
                                                                                            }
                                                                                        }
                                                                                    }
                                                                            }
                                                                        },
                                                                    )
                                                                }
                                                            } else if (itemIndex < pageItems.size) {
                                                                val item = pageItems[itemIndex]
                                                                val isPinned by database.speedDialDao
                                                                    .isPinned(
                                                                        item.id,
                                                                    ).collectAsStateWithLifecycle(initialValue = false)

                                                                Box(
                                                                    modifier =
                                                                        Modifier
                                                                            .width(itemWidth)
                                                                            .height(itemWidth)
                                                                            .padding(4.dp),
                                                                ) {
                                                                    SpeedDialGridItem(
                                                                        item = item,
                                                                        isPinned = isPinned,
                                                                        isActive =
                                                                            item.id in listOf(mediaMetadata?.album?.id, mediaMetadata?.id),
                                                                        isPlaying = isPlaying,
                                                                        modifier =
                                                                            Modifier
                                                                                .fillMaxSize()
                                                                                .combinedClickable(
                                                                                    onClick = {
                                                                                        when (item) {
                                                                                            is SongItem -> {
                                                                                                if (!isListenTogetherGuest) {
                                                                                                    playerConnection.playQueue(
                                                                                                        if (autoRadioQueue) {
                                                                                                            YouTubeQueue(
                                                                                                                item.endpoint
                                                                                                                    ?: WatchEndpoint(
                                                                                                                        videoId = item.id,
                                                                                                                    ),
                                                                                                                item.toMediaMetadata(),
                                                                                                            )
                                                                                                        } else {
                                                                                                            ListQueue(
                                                                                                                title = item.title,
                                                                                                                items = listOf(item.toMediaItem())
                                                                                                            )
                                                                                                        }
                                                                                                    )
                                                                                                }
                                                                                            }

                                                                                            is AlbumItem -> {
                                                                                                navController.navigate("album/${item.id}")
                                                                                            }

                                                                                            is ArtistItem -> {
                                                                                                navController.navigate("artist/${item.id}")
                                                                                            }

                                                                                            is PlaylistItem -> {
                                                                                                val rawType =
                                                                                                    pinnedSpeedDialItems
                                                                                                        .find {
                                                                                                            it.id ==
                                                                                                                item.id
                                                                                                        }?.type
                                                                                                if (rawType == "LOCAL_PLAYLIST") {
                                                                                                    navController.navigate(
                                                                                                        "local_playlist/${item.id}",
                                                                                                    )
                                                                                                } else {
                                                                                                    navController.navigate(
                                                                                                        "online_playlist/${item.id}",
                                                                                                    )
                                                                                                }
                                                                                            }

                                                                                            is PodcastItem -> {
                                                                                                navController.navigate(
                                                                                                    "online_podcast/${item.id}",
                                                                                                )
                                                                                            }

                                                                                            is EpisodeItem -> {
                                                                                                if (!isListenTogetherGuest) {
                                                                                                    playerConnection.playQueue(
                                                                                                        ListQueue(
                                                                                                            title = item.title,
                                                                                                            items =
                                                                                                                listOf(
                                                                                                                    item
                                                                                                                        .toMediaMetadata()
                                                                                                                        .toMediaItem(),
                                                                                                                ),
                                                                                                        ),
                                                                                                    )
                                                                                                }
                                                                                            }
                                                                                        }
                                                                                    },
                                                                                    onLongClick = {
                                                                                        haptic.performHapticFeedback(
                                                                                            HapticFeedbackType.LongPress,
                                                                                        )
                                                                                        menuState.show {
                                                                                            when (item) {
                                                                                                is SongItem -> {
                                                                                                    YouTubeSongMenu(
                                                                                                        song = item,
                                                                                                        onDismiss = menuState::dismiss,
                                                                                                    )
                                                                                                }

                                                                                                is AlbumItem -> {
                                                                                                    YouTubeAlbumMenu(
                                                                                                        albumItem = item,
                                                                                                        onDismiss = menuState::dismiss,
                                                                                                    )
                                                                                                }

                                                                                                is ArtistItem -> {
                                                                                                    YouTubeArtistMenu(
                                                                                                        artist = item,
                                                                                                        onDismiss = menuState::dismiss,
                                                                                                    )
                                                                                                }

                                                                                                is PlaylistItem -> {
                                                                                                    YouTubePlaylistMenu(
                                                                                                        playlist = item,
                                                                                                        coroutineScope = scope,
                                                                                                        onDismiss = menuState::dismiss,
                                                                                                    )
                                                                                                }

                                                                                                is PodcastItem -> {
                                                                                                    YouTubePlaylistMenu(
                                                                                                        playlist = item.asPlaylistItem(),
                                                                                                        coroutineScope = scope,
                                                                                                        onDismiss = menuState::dismiss,
                                                                                                    )
                                                                                                }

                                                                                                is EpisodeItem -> {
                                                                                                    YouTubeSongMenu(
                                                                                                        song = item.asSongItem(),
                                                                                                        onDismiss = menuState::dismiss,
                                                                                                    )
                                                                                                }
                                                                                            }
                                                                                        }
                                                                                    },
                                                                                ),
                                                                    )
                                                                }
                                                            } else {
                                                                Spacer(modifier = Modifier.width(itemWidth))
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (pagerState.pageCount > 1) {
                                            Row(
                                                modifier =
                                                    Modifier
                                                        .height(24.dp)
                                                        .fillMaxWidth(),
                                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                repeat(pagerState.pageCount) { iteration ->
                                                    val color =
                                                        if (pagerState.currentPage == iteration) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                                        }
                                                    Box(
                                                        modifier =
                                                            Modifier
                                                                .padding(4.dp)
                                                                .clip(CircleShape)
                                                                .background(color)
                                                                .size(8.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HomeSection.QuickPicks -> {
                            // Quick Picks: the songs of the old speed dial (topped up to 20), above Recents.
                            if (selectedChip == null && quickPickSongs.isNotEmpty()) {
                                item(key = "quick_picks_title") {
                                    NavigationTitle(title = stringResource(R.string.quick_picks))
                                }
                                item(key = "quick_picks_rows") {
                                    HomeSongRows(
                                        entries = quickPickSongs,
                                        state = quickPicksLazyGridState,
                                        itemWidth = horizontalLazyGridItemWidth,
                                        itemWidthFactor = horizontalLazyGridItemWidthFactor,
                                        key = { "home_quick_${it.id}" },
                                    ) { song, itemModifier ->
                                        YouTubeListItem(
                                            item = song,
                                            isActive = song.id == mediaMetadata?.id,
                                            isPlaying = isPlaying,
                                            isSwipeable = false,
                                            trailingContent = {
                                                IconButton(
                                                    onClick = {
                                                        menuState.show {
                                                            YouTubeSongMenu(song = song, onDismiss = menuState::dismiss)
                                                        }
                                                    },
                                                ) {
                                                    Icon(painter = painterResource(R.drawable.more_vert), contentDescription = null)
                                                }
                                            },
                                            modifier =
                                                itemModifier.combinedClickable(
                                                    onClick = {
                                                        if (isListenTogetherGuest) return@combinedClickable
                                                        if (song.id == mediaMetadata?.id) {
                                                            playerConnection.togglePlayPause()
                                                        } else {
                                                            playerConnection.playQueue(
                                                                ListQueue(
                                                                    title = context.getString(R.string.quick_picks),
                                                                    items = quickPickSongs.map { it.toMediaItem() },
                                                                    startIndex = quickPickSongs.indexOf(song),
                                                                ),
                                                            )
                                                        }
                                                    },
                                                    onLongClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        menuState.show {
                                                            YouTubeSongMenu(song = song, onDismiss = menuState::dismiss)
                                                        }
                                                    },
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                        HomeSection.NewForYou -> {
                            val songs = newForYou.orEmpty()
                            if (selectedChip == null && songs.isNotEmpty()) {
                                item(key = "new_for_you_title") {
                                    NavigationTitle(
                                        title = stringResource(R.string.home_new_for_you),
                                        label = stringResource(R.string.home_new_for_you_label),
                                    )
                                }
                                item(key = "new_for_you_rows") {
                                    YouTubeSongRows(
                                        songs = songs,
                                        queueTitle = stringResource(R.string.home_new_for_you),
                                        state = com.metrolist.music.ui.utils.TabStates.grid("home/new_for_you_rows"),
                                    )
                                }
                            }
                        }
                        HomeSection.ArtistSpotlight -> {
                            val spotlights = artistSpotlights.orEmpty()
                            if (selectedChip == null && spotlights.isNotEmpty()) {
                                item(key = "artist_spotlight_title") {
                                    NavigationTitle(title = stringResource(R.string.home_artist_spotlight))
                                }
                                item(key = "artist_spotlight_row") {
                                    HomeSnapRow(
                                        stateKey = "home/artist_spotlight_row",
                                        contentPadding = HomeRowPadding,
                                        horizontalArrangement = Arrangement.spacedBy(HomeRowSpacing),
                                    ) {
                                        items(spotlights, key = { "home_spotlight_${it.artist.id}" }) { spotlight ->
                                            ArtistSpotlightCard(
                                                spotlight = spotlight,
                                                onOpen = { navController.navigate("artist/${spotlight.artist.id}") },
                                                onPlay = {
                                                    if (!isListenTogetherGuest) {
                                                        val endpoint = spotlight.artist.radioEndpoint ?: spotlight.artist.shuffleEndpoint
                                                        if (endpoint != null) {
                                                            playerConnection.playQueue(YouTubeQueue(endpoint))
                                                        } else {
                                                            playerConnection.playQueue(
                                                                ListQueue(
                                                                    title = spotlight.artist.title,
                                                                    items = spotlight.songs.map { it.toMediaItem() },
                                                                ),
                                                            )
                                                        }
                                                    }
                                                },
                                                onSongClick = { song ->
                                                    if (!isListenTogetherGuest) {
                                                        playerConnection.playQueue(
                                                            ListQueue(
                                                                title = spotlight.artist.title,
                                                                items = spotlight.songs.map { it.toMediaItem() },
                                                                startIndex = spotlight.songs.indexOf(song),
                                                            ),
                                                        )
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.NewFromArtists -> {
                            val albums = newFromArtists.orEmpty()
                            if (selectedChip == null && albums.isNotEmpty()) {
                                item(key = "new_from_artists_title") {
                                    NavigationTitle(title = stringResource(R.string.home_new_from_artists))
                                }
                                item(key = "new_from_artists_row") {
                                    HomeSnapRow(
                                        stateKey = "home/new_from_artists_row",
                                        contentPadding = HomeRowPadding,
                                        horizontalArrangement = Arrangement.spacedBy(HomeRowSpacing),
                                    ) {
                                        items(albums, key = { "home_new_from_${it.id}" }) { album ->
                                            ytGridItem(album)
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.MoodSongs -> {
                            // One column of four songs per vibe; the title names the vibe in view.
                            val vibeList = vibes.orEmpty()
                            if (selectedChip == null && vibeList.isNotEmpty()) {
                                item(key = "mood_songs") {
                                    val vibeState = com.metrolist.music.ui.utils.TabStates.grid("home/vibe_rows")
                                    val columns = remember(vibeList) { vibeList.map { it.songs.take(4) } }
                                    val currentVibe by remember(vibeList, vibeState) {
                                        derivedStateOf {
                                            val closest =
                                                vibeState.layoutInfo.visibleItemsInfo
                                                    .minByOrNull { kotlin.math.abs(it.offset.x) }
                                                    ?.index ?: vibeState.firstVisibleItemIndex
                                            vibeList.getOrNull(closest / 4) ?: vibeList.first()
                                        }
                                    }
                                    Column {
                                        NavigationTitle(
                                            title = stringResource(R.string.home_todays_vibe) + " · " + currentVibe.title,
                                        )
                                        YouTubeSongRows(
                                            songs = columns.flatten(),
                                            queueTitle = stringResource(R.string.home_todays_vibe),
                                            state = vibeState,
                                            queueFor = { index ->
                                                val vibe = vibeList[index / 4]
                                                vibe.title to vibe.songs
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        HomeSection.AlbumsForYou -> {
                            // Albums for You: albums of the songs the user plays, mixed with YouTube's suggestions.
                            val forYouAlbums = albumsForYou.orEmpty()
                            if (selectedChip == null && forYouAlbums.isNotEmpty()) {
                                item(key = "albums_for_you_title") {
                                    NavigationTitle(title = stringResource(R.string.albums_for_you))
                                }
                                item(key = "albums_for_you_row") {
                                    HomeSnapRow(
                                        stateKey = "home/albums_for_you_row",
                                        contentPadding = HomeRowPadding,
                                        horizontalArrangement = Arrangement.spacedBy(HomeRowSpacing),
                                    ) {
                                        items(forYouAlbums, key = { "for_you_${it.id}" }) { album ->
                                            HomeCoverCard(
                                                title = album.title,
                                                subtitle =
                                                    album.artists?.joinToString { it.name }?.takeIf { it.isNotBlank() }
                                                        ?: stringResource(R.string.library_kind_album),
                                                onClick = { navController.navigate("album/${album.id}") },
                                            ) { size, shape ->
                                                AsyncImage(
                                                    model = album.thumbnail,
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier =
                                                        Modifier
                                                            .albumCoverSource(album.id, album.thumbnail)
                                                            .size(size)
                                                            .clip(shape)
                                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.Recents -> {
                            if (selectedChip == null && recentSongs.isNotEmpty()) {
                                item(key = "recents_title") {
                                    NavigationTitle(title = stringResource(R.string.home_recents))
                                }
                                item(key = "recents_songs") {
                                    // Four songs per column; the columns snap like pages.
                                    val recentsSnap =
                                        remember(recentsLazyGridState) {
                                            SnapLayoutInfoProvider(
                                                lazyGridState = recentsLazyGridState,
                                                positionInLayout = { layoutSize, itemSize ->
                                                    (layoutSize * horizontalLazyGridItemWidthFactor / 2f - itemSize / 2f)
                                                },
                                            )
                                        }
                                    LazyHorizontalGrid(
                                        state = recentsLazyGridState,
                                        rows = GridCells.Fixed(minOf(4, recentSongs.size)),
                                        flingBehavior = rememberSnapFlingBehavior(recentsSnap),
                                        contentPadding =
                                            WindowInsets.systemBars
                                                .only(WindowInsetsSides.Horizontal)
                                                .asPaddingValues(),
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .height(ListItemHeight * minOf(4, recentSongs.size)),
                                    ) {
                                        items(recentSongs, key = { "home_recent_${it.id}" }) { song ->
                                            SongListItem(
                                                song = song,
                                                showInLibraryIcon = true,
                                                isActive = song.id == mediaMetadata?.id,
                                                isPlaying = isPlaying,
                                                isSwipeable = false,
                                                trailingContent = {
                                                    IconButton(
                                                        onClick = {
                                                            menuState.show {
                                                                SongMenu(originalSong = song, onDismiss = menuState::dismiss)
                                                            }
                                                        },
                                                    ) {
                                                        Icon(painter = painterResource(R.drawable.more_vert), contentDescription = null)
                                                    }
                                                },
                                                modifier =
                                                    Modifier
                                                        .width(horizontalLazyGridItemWidth)
                                                        .combinedClickable(
                                                            onClick = {
                                                                if (isListenTogetherGuest) return@combinedClickable
                                                                if (song.id == mediaMetadata?.id) {
                                                                    playerConnection.togglePlayPause()
                                                                } else {
                                                                    playerConnection.playQueue(
                                                                        ListQueue(
                                                                            title = context.getString(R.string.home_recents),
                                                                            items = recentSongs.map { it.toMediaItem() },
                                                                            startIndex = recentSongs.indexOf(song),
                                                                        ),
                                                                    )
                                                                }
                                                            },
                                                            onLongClick = {
                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                menuState.show {
                                                                    SongMenu(originalSong = song, onDismiss = menuState::dismiss)
                                                                }
                                                            },
                                                        ),
                                            )
                                        }
                                    }
                                }
                                if (recentCollections.isNotEmpty()) {
                                    item(key = "recents_collections") {
                                        HomeSnapRow(
                                            stateKey = "home/recents_collections",
                                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(HomeRowSpacing),
                                        ) {
                                            items(recentCollections, key = { it.key }) { item ->
                                                RecentCollectionCard(
                                                    item = item,
                                                    onClick = {
                                                        when (item) {
                                                            is RecentCollection.AlbumItem -> navController.navigate("album/${item.album.id}")
                                                            is RecentCollection.ArtistItem -> navController.navigate("artist/${item.artist.id}")
                                                            is RecentCollection.PlaylistItem ->
                                                                navController.navigate("local_playlist/${item.playlist.id}")
                                                        }
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.FromTheCommunity -> {
                            communityPlaylists?.takeIf { it.isNotEmpty() }?.let { playlists ->
                                item(key = "community_playlists_title") {
                                    NavigationTitle(
                                        title = stringResource(R.string.from_the_community),
                                    )
                                }

                                item(key = "community_playlists_content") {
                                    HomeSnapRow(
                                        stateKey = "home/community_playlists_content",
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    ) {
                                        items(playlists) { item ->
                                            CommunityPlaylistCard(
                                                item = item,
                                                onClick = {
                                                    navController.navigate("online_playlist/${item.playlist.id.removePrefix("VL")}")
                                                },
                                                onSongClick = { song ->
                                                    if (!isListenTogetherGuest) {
                                                        playerConnection.playQueue(
                                                            YouTubeQueue(
                                                                song.endpoint ?: WatchEndpoint(videoId = song.id),
                                                                song.toMediaMetadata(),
                                                            ),
                                                        )
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HomeSection.DailyDiscover -> {
                            dailyDiscover?.takeIf { it.isNotEmpty() }?.let { discoverList ->
                                item(key = "daily_discover_title") {
                                    val title = stringResource(R.string.your_daily_discover)
                                    NavigationTitle(
                                        title = title,
                                    )
                                }

                                item(key = "daily_discover_content") {
                                    Box(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .height(340.dp)
                                                .padding(horizontal = 16.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        val carouselState = rememberCarouselState { discoverList.size }
                                        HorizontalMultiBrowseCarousel(
                                            state = carouselState,
                                            preferredItemWidth = 320.dp,
                                            itemSpacing = 16.dp,
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .height(320.dp),
                                        ) { i ->
                                            val item = discoverList[i]
                                            DailyDiscoverCard(
                                                dailyDiscover = item,
                                                onClick = {
                                                    if (!isListenTogetherGuest) {
                                                        val song = item.recommendation as? SongItem
                                                        val mediaMetadata = song?.toMediaMetadata()
                                                        if (mediaMetadata != null) {
                                                            playerConnection.playQueue(
                                                                if (autoRadioQueue) {
                                                                    YouTubeQueue(
                                                                        song.endpoint ?: WatchEndpoint(videoId = song.id),
                                                                        mediaMetadata,
                                                                    )
                                                                } else {
                                                                    ListQueue(
                                                                        title = song.title,
                                                                        items = listOf(song.toMediaItem())
                                                                    )
                                                                }
                                                            )
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.maskClip(MaterialTheme.shapes.extraLarge),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HomeSection.KeepListening -> {
                            keepListening?.takeIf { it.isNotEmpty() }?.let { keepListening ->
                                item(key = "keep_listening_title") {
                                    NavigationTitle(
                                        title = stringResource(R.string.keep_listening),
                                    )
                                }

                                item(key = "keep_listening_list") {
                                    // Songs, albums and artists in rows of four that snap by column,
                                    // like Quick picks and Recents.
                                    val entries = keepListening.distinctBy { it.id }
                                    val keepSongs = entries.filterIsInstance<Song>()
                                    HomeSongRows(
                                        entries = entries,
                                        state = com.metrolist.music.ui.utils.TabStates.grid("home/keep_listening_rows"),
                                        itemWidth = horizontalLazyGridItemWidth,
                                        itemWidthFactor = horizontalLazyGridItemWidthFactor,
                                        key = { "home_keep_listening_${it.id}" },
                                    ) { entry, itemModifier ->
                                        when (entry) {
                                            is Song ->
                                                SongListItem(
                                                    song = entry,
                                                    showInLibraryIcon = true,
                                                    isActive = entry.id == mediaMetadata?.id,
                                                    isPlaying = isPlaying,
                                                    isSwipeable = false,
                                                    trailingContent = {
                                                        IconButton(
                                                            onClick = {
                                                                menuState.show {
                                                                    SongMenu(originalSong = entry, onDismiss = menuState::dismiss)
                                                                }
                                                            },
                                                        ) {
                                                            Icon(painter = painterResource(R.drawable.more_vert), contentDescription = null)
                                                        }
                                                    },
                                                    modifier =
                                                        itemModifier.combinedClickable(
                                                            onClick = {
                                                                if (isListenTogetherGuest) return@combinedClickable
                                                                if (entry.id == mediaMetadata?.id) {
                                                                    playerConnection.togglePlayPause()
                                                                } else {
                                                                    playerConnection.playQueue(
                                                                        ListQueue(
                                                                            title = context.getString(R.string.keep_listening),
                                                                            items = keepSongs.map { it.toMediaItem() },
                                                                            startIndex = keepSongs.indexOf(entry),
                                                                        ),
                                                                    )
                                                                }
                                                            },
                                                            onLongClick = {
                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                menuState.show {
                                                                    SongMenu(originalSong = entry, onDismiss = menuState::dismiss)
                                                                }
                                                            },
                                                        ),
                                                )
                                            is Album ->
                                                AlbumListItem(
                                                    album = entry,
                                                    isActive = entry.id == mediaMetadata?.album?.id,
                                                    isPlaying = isPlaying,
                                                    trailingContent = {
                                                        IconButton(
                                                            onClick = {
                                                                menuState.show {
                                                                    AlbumMenu(originalAlbum = entry, onDismiss = menuState::dismiss)
                                                                }
                                                            },
                                                        ) {
                                                            Icon(painter = painterResource(R.drawable.more_vert), contentDescription = null)
                                                        }
                                                    },
                                                    modifier =
                                                        itemModifier.combinedClickable(
                                                            onClick = { navController.navigate("album/${entry.id}") },
                                                            onLongClick = {
                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                menuState.show {
                                                                    AlbumMenu(originalAlbum = entry, onDismiss = menuState::dismiss)
                                                                }
                                                            },
                                                        ),
                                                )
                                            is Artist ->
                                                ArtistListItem(
                                                    artist = entry,
                                                    trailingContent = {
                                                        IconButton(
                                                            onClick = {
                                                                menuState.show {
                                                                    ArtistMenu(
                                                                        originalArtist = entry,
                                                                        coroutineScope = scope,
                                                                        onDismiss = menuState::dismiss,
                                                                    )
                                                                }
                                                            },
                                                        ) {
                                                            Icon(painter = painterResource(R.drawable.more_vert), contentDescription = null)
                                                        }
                                                    },
                                                    modifier =
                                                        itemModifier.combinedClickable(
                                                            onClick = { navController.navigate("artist/${entry.id}") },
                                                            onLongClick = {
                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                menuState.show {
                                                                    ArtistMenu(
                                                                        originalArtist = entry,
                                                                        coroutineScope = scope,
                                                                        onDismiss = menuState::dismiss,
                                                                    )
                                                                }
                                                            },
                                                        ),
                                                )
                                            is Playlist -> {}
                                        }
                                    }
                                }
                            }
                        }

                        HomeSection.AccountPlaylists -> {
                            accountPlaylists?.takeIf { it.isNotEmpty() }?.let { accountPlaylists ->
                                item(key = "account_playlists_title") {
                                    NavigationTitle(
                                        label = stringResource(R.string.mixes),
                                        title = accountName,
                                        thumbnail = {
                                            if (url != null) {
                                                AsyncImage(
                                                    model =
                                                        ImageRequest
                                                            .Builder(LocalContext.current)
                                                            .data(url)
                                                            .diskCachePolicy(CachePolicy.ENABLED)
                                                            .diskCacheKey(url)
                                                            .crossfade(false)
                                                            .build(),
                                                    placeholder = painterResource(id = R.drawable.person),
                                                    error = painterResource(id = R.drawable.person),
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier =
                                                        Modifier
                                                            .size(ListThumbnailSize)
                                                            .clip(CircleShape),
                                                )
                                            } else {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.person),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(ListThumbnailSize),
                                                )
                                            }
                                        },
                                        onClick = {
                                            navController.navigate("account")
                                        },
                                    )
                                }

                                item(key = "account_playlists_list") {
                                    HomeSnapRow(
                                        stateKey = "home/account_playlists_list",
                                        contentPadding = HomeRowPadding,
                                        horizontalArrangement = Arrangement.spacedBy(HomeRowSpacing),
                                    ) {
                                        items(
                                            items = accountPlaylists.distinctBy { it.id },
                                            key = { "home_account_playlist_${it.id}" },
                                        ) { item ->
                                            ytGridItem(item)
                                        }
                                    }
                                }
                            }
                        }

                        HomeSection.ForgottenFavorites -> {
                            // Forgotten Favorites, in the same rows.
                            val forgottenSongs = forgottenFavorites.orEmpty().distinctBy { it.id }.take(HomeRowsCount)
                            if (selectedChip == null && forgottenSongs.isNotEmpty()) {
                                item(key = "forgotten_favorites_title") {
                                    NavigationTitle(title = stringResource(R.string.forgotten_favorites))
                                }
                                item(key = "forgotten_favorites_rows") {
                                    HomeSongRows(
                                        entries = forgottenSongs,
                                        state = forgottenFavoritesLazyGridState,
                                        itemWidth = horizontalLazyGridItemWidth,
                                        itemWidthFactor = horizontalLazyGridItemWidthFactor,
                                        key = { "home_forgotten_${it.id}" },
                                    ) { song, itemModifier ->
                                        SongListItem(
                                            song = song,
                                            showInLibraryIcon = true,
                                            isActive = song.id == mediaMetadata?.id,
                                            isPlaying = isPlaying,
                                            isSwipeable = false,
                                            trailingContent = {
                                                IconButton(
                                                    onClick = {
                                                        menuState.show {
                                                            SongMenu(originalSong = song, onDismiss = menuState::dismiss)
                                                        }
                                                    },
                                                ) {
                                                    Icon(painter = painterResource(R.drawable.more_vert), contentDescription = null)
                                                }
                                            },
                                            modifier =
                                                itemModifier.combinedClickable(
                                                    onClick = {
                                                        if (isListenTogetherGuest) return@combinedClickable
                                                        if (song.id == mediaMetadata?.id) {
                                                            playerConnection.togglePlayPause()
                                                        } else {
                                                            playerConnection.playQueue(
                                                                ListQueue(
                                                                    title = context.getString(R.string.forgotten_favorites),
                                                                    items = forgottenSongs.map { it.toMediaItem() },
                                                                    startIndex = forgottenSongs.indexOf(song),
                                                                ),
                                                            )
                                                        }
                                                    },
                                                    onLongClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        menuState.show {
                                                            SongMenu(originalSong = song, onDismiss = menuState::dismiss)
                                                        }
                                                    },
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                        is HomeSection.SimilarRecommendation -> {
                            val recommendation = similarRecommendations?.getOrNull(section.index)
                            recommendation?.let {
                                item(key = "similar_to_title_${section.index}") {
                                    NavigationTitle(
                                        label = stringResource(R.string.similar_to),
                                        title = recommendation.title.title,
                                        thumbnail =
                                            recommendation.title.thumbnailUrl?.let { thumbnailUrl ->
                                                {
                                                    val shape =
                                                        RoundedCornerShape(
                                                                ThumbnailCornerRadius,
                                                            )
                                                    AsyncImage(
                                                        model = thumbnailUrl,
                                                        contentDescription = null,
                                                        modifier =
                                                            Modifier
                                                                .size(ListThumbnailSize)
                                                                .clip(shape),
                                                    )
                                                }
                                            },
                                        onClick = {
                                            when (recommendation.title) {
                                                is Song -> {
                                                    navController.navigate("album/${recommendation.title.album!!.id}")
                                                }

                                                is Album -> {
                                                    navController.navigate("album/${recommendation.title.id}")
                                                }

                                                is Artist -> {
                                                    navController.navigate("artist/${recommendation.title.id}")
                                                }

                                                is Playlist -> {}
                                            }
                                        },
                                    )
                                }

                                // Songs as playable rows of four; albums, artists and playlists as cards below.
                                val similarItems = recommendation.items.distinctBy { it.id }
                                val similarSongs = similarItems.filterIsInstance<SongItem>()
                                val showSongRows = similarSongs.size >= 4
                                val similarCards = if (showSongRows) similarItems.filterNot { it is SongItem } else similarItems
                                if (showSongRows) {
                                    item(key = "similar_to_songs_${section.index}") {
                                        YouTubeSongRows(
                                            songs = similarSongs,
                                            queueTitle = recommendation.title.title,
                                            state = com.metrolist.music.ui.utils.TabStates.grid("home/similar_to_songs_${section.index}"),
                                        )
                                    }
                                }
                                if (similarCards.isNotEmpty()) {
                                    item(key = "similar_to_list_${section.index}") {
                                        HomeSnapRow(
                                            stateKey = "home/similar_to_list_${section.index}",
                                            contentPadding = HomeRowPadding,
                                            horizontalArrangement = Arrangement.spacedBy(HomeRowSpacing),
                                        ) {
                                            items(similarCards, key = { "home_similar_${it.id}" }) { item ->
                                                ytGridItem(item)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        is HomeSection.HomePageSection -> {
                            // Skip HomePageSection rendering when podcast chip is selected
                            // Podcast sections are handled separately with special UI
                            if (selectedChip?.title?.contains("Podcast", ignoreCase = true) == true) {
                                return@forEach
                            }
                            val sectionData = homePage?.sections?.getOrNull(section.index)
                            sectionData?.let {
                                // Check if section contains songs for Play All functionality
                                val sectionSongs = sectionData.items.filterIsInstance<SongItem>()
                                val hasPlayableSongs = sectionSongs.isNotEmpty()
                                // Check if this section contains ONLY songs (like Quick picks, Trending songs)
                                val isSongsOnlySection =
                                    sectionData.items.isNotEmpty() &&
                                        sectionData.items.all { it is SongItem }

                                item(key = "home_section_title_${section.index}") {
                                    NavigationTitle(
                                        title = sectionData.title,
                                        label = sectionData.label,
                                        thumbnail =
                                            sectionData.thumbnail?.let { thumbnailUrl ->
                                                {
                                                    val shape =
                                                        RoundedCornerShape(
                                                                ThumbnailCornerRadius,
                                                            )
                                                    AsyncImage(
                                                        model = thumbnailUrl,
                                                        contentDescription = null,
                                                        modifier =
                                                            Modifier
                                                                .size(ListThumbnailSize)
                                                                .clip(shape),
                                                    )
                                                }
                                            },
                                        onClick =
                                            sectionData.endpoint?.let { endpoint ->
                                                {
                                                    when {
                                                        endpoint.browseId == "FEmusic_moods_and_genres" -> {
                                                            navController.openSearchTab()
                                                        }

                                                        // Handle podcast-related browse endpoints
                                                        endpoint.browseId.startsWith("FEmusic_library_non_music_audio") ||
                                                            endpoint.browseId.startsWith("FEmusic_non_music_audio") -> {
                                                            navController.navigate("youtube_browse/${endpoint.browseId}")
                                                        }

                                                        endpoint.params != null -> {
                                                            navController.navigate(
                                                                "youtube_browse/${endpoint.browseId}?params=${endpoint.params}",
                                                            )
                                                        }

                                                        else -> {
                                                            navController.navigate("browse/${endpoint.browseId}")
                                                        }
                                                    }
                                                }
                                            },
                                    )
                                }

                                if (isSongsOnlySection) {
                                    // Render songs as a horizontal scrollable list (like Quick picks in YouTube Music)
                                    item(key = "home_section_list_${section.index}") {
                                        // Snaps column by column, the same as Quick picks.
                                        HomeSongRows(
                                            entries = sectionSongs.distinctBy { it.id },
                                            state = com.metrolist.music.ui.utils.TabStates.grid("home/section_${section.index}_grid"),
                                            itemWidth = horizontalLazyGridItemWidth,
                                            itemWidthFactor = horizontalLazyGridItemWidthFactor,
                                            key = { "home_section_${section.index}_song_${it.id}" },
                                        ) { song, itemModifier ->
                                            YouTubeListItem(
                                                item = song,
                                                isActive = song.id == mediaMetadata?.id,
                                                isPlaying = isPlaying,
                                                isSwipeable = false,
                                                trailingContent = {
                                                    IconButton(
                                                        onClick = {
                                                            menuState.show {
                                                                YouTubeSongMenu(
                                                                    song = song,
                                                                    onDismiss = menuState::dismiss,
                                                                )
                                                            }
                                                        },
                                                    ) {
                                                        Icon(
                                                            painter = painterResource(R.drawable.more_vert),
                                                            contentDescription = null,
                                                        )
                                                    }
                                                },
                                                modifier =
                                                    itemModifier
                                                        .combinedClickable(
                                                            onClick = {
                                                                if (!isListenTogetherGuest) {
                                                                    playerConnection.playQueue(
                                                                        if (autoRadioQueue) {
                                                                            YouTubeQueue(
                                                                                song.endpoint ?: WatchEndpoint(videoId = song.id),
                                                                                song.toMediaMetadata(),
                                                                            )
                                                                        } else {
                                                                            ListQueue(
                                                                                title = song.title,
                                                                                items = listOf(song.toMediaItem())
                                                                            )
                                                                        }
                                                                    )
                                                                }
                                                            },
                                                            onLongClick = {
                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                menuState.show {
                                                                    YouTubeSongMenu(
                                                                        song = song,
                                                                        onDismiss = menuState::dismiss,
                                                                    )
                                                                }
                                                            },
                                                        ),
                                            )
                                        }
                                    }
                                } else {
                                    // Render mixed content as horizontal grid items (albums, playlists, artists, etc.)
                                    item(key = "home_section_list_${section.index}") {
                                        HomeSnapRow(
                                            stateKey = "home/home_section_list_${section.index}",
                                            contentPadding = HomeRowPadding,
                                            horizontalArrangement = Arrangement.spacedBy(HomeRowSpacing),
                                        ) {
                                            items(
                                                items = sectionData.items.distinctBy { it.id },
                                                key = { "home_section_${section.index}_item_${it.id}" },
                                            ) { item ->
                                                ytGridItem(item)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HomeSection.MoodAndGenres -> {
                            // Skip MoodAndGenres when podcast chip is selected
                            if (selectedChip?.title?.contains("Podcast", ignoreCase = true) == true) {
                                return@forEach
                            }
                            explorePage?.moodAndGenres?.let { moodAndGenres ->
                                item(key = "mood_and_genres_title") {
                                    NavigationTitle(
                                        title = stringResource(R.string.mood_and_genres),
                                        onClick = {
                                            navController.openSearchTab()
                                        },
                                    )
                                }
                                item(key = "mood_and_genres_list") {
                                    // The same colored tiles as the Genres page in Search, two rows
                                    // that scroll sideways.
                                    // A fling moves one column and settles it at the row's start,
                                    // never half way between two columns.
                                    val pageBackground = MaterialTheme.colorScheme.background
                                    val moodsGridState = com.metrolist.music.ui.utils.TabStates.grid("home/mood_and_genres_list")
                                    val moodsSnap =
                                        remember(moodsGridState) {
                                            SnapLayoutInfoProvider(
                                                lazyGridState = moodsGridState,
                                                positionInLayout = { _, _ -> 0f },
                                            )
                                        }
                                    LazyHorizontalGrid(
                                        state = moodsGridState,
                                        rows = GridCells.Fixed(2),
                                        flingBehavior = rememberSnapFlingBehavior(moodsSnap),
                                        contentPadding = PaddingValues(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.height(84.dp * 2 + 12.dp),
                                    ) {
                                        items(moodAndGenres.distinctBy { "${it.title}_${it.endpoint.browseId}_${it.endpoint.params}" }, key = { "${it.title}_${it.endpoint.browseId}_${it.endpoint.params}" }) {
                                            com.metrolist.music.ui.screens.search.GenreTile(
                                                title = it.title,
                                                stripeColor = androidx.compose.ui.graphics.Color(it.stripeColor),
                                                pageBackground = pageBackground,
                                                onClick = {
                                                    navController.navigate(
                                                        "youtube_browse/${it.endpoint.browseId}?params=${it.endpoint.params}",
                                                    )
                                                },
                                                modifier = Modifier.width(170.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Only show shimmer during initial loading, not for pagination
                if (isLoading && homePage?.sections.isNullOrEmpty()) {
                    item(key = "loading_shimmer") {
                        ShimmerHost(
                        ) {
                            repeat(2) {
                                TextPlaceholder(
                                    height = 36.dp,
                                    modifier =
                                        Modifier
                                            .padding(12.dp)
                                            .width(250.dp),
                                )
                                LazyRow(
                                    contentPadding = HomeRowPadding,
                                    horizontalArrangement = Arrangement.spacedBy(HomeRowSpacing),
                                ) {
                                    items(4) {
                                        HomeCoverCardPlaceholder()
                                    }
                                }
                            }

                            TextPlaceholder(
                                height = 36.dp,
                                modifier =
                                    Modifier
                                        .padding(vertical = 12.dp, horizontal = 12.dp)
                                        .width(250.dp),
                            )
                            repeat(4) {
                                Row {
                                    repeat(2) {
                                        TextPlaceholder(
                                            height = 48.dp,
                                            shape = RoundedCornerShape(6.dp),
                                            modifier =
                                                Modifier
                                                    .padding(horizontal = 12.dp)
                                                    .width(200.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // The old shuffle: a random Home item, played as a radio.
            suspend fun playLuckyItem() {
                if (allLocalItems.isEmpty() && allYtItems.isEmpty()) return
                val local =
                    when {
                        allLocalItems.isNotEmpty() && allYtItems.isNotEmpty() -> Random.nextFloat() < 0.5
                        allLocalItems.isNotEmpty() -> true
                        else -> false
                    }
                if (local) {
                    when (val luckyItem = allLocalItems.random()) {
                        is Song -> {
                            playerConnection.playQueue(YouTubeQueue.radio(luckyItem.toMediaMetadata()))
                        }

                        is Album -> {
                            val albumWithSongs =
                                withContext(Dispatchers.IO) {
                                    database.albumWithSongs(luckyItem.id).first()
                                }
                            albumWithSongs?.let {
                                playerConnection.playQueue(LocalAlbumRadio(it))
                            }
                        }

                        is Artist -> {}

                        is Playlist -> {}
                    }
                } else {
                    when (val luckyItem = allYtItems.random()) {
                        is SongItem -> {
                            playerConnection.playQueue(YouTubeQueue.radio(luckyItem.toMediaMetadata()))
                        }

                        is AlbumItem -> {
                            playerConnection.playQueue(YouTubeAlbumRadio(luckyItem.playlistId))
                        }

                        is ArtistItem -> {
                            luckyItem.radioEndpoint?.let {
                                playerConnection.playQueue(YouTubeQueue(it))
                            }
                        }

                        is PlaylistItem -> {
                            luckyItem.playEndpoint?.let {
                                playerConnection.playQueue(YouTubeQueue(it))
                            }
                        }

                        is PodcastItem -> {
                            luckyItem.playEndpoint?.let {
                                playerConnection.playQueue(YouTubeQueue(it))
                            }
                        }

                        is EpisodeItem -> {
                            playerConnection.playQueue(
                                ListQueue(
                                    title = luckyItem.title,
                                    items = listOf(luckyItem.toMediaMetadata().toMediaItem()),
                                ),
                            )
                        }
                    }
                }
            }

            HideOnScrollFAB(
                visible = allLocalItems.isNotEmpty() || allYtItems.isNotEmpty() ||
                    !newForYou.isNullOrEmpty() || !dailyDiscover.isNullOrEmpty(),
                lazyListState = lazylistState,
                icon = R.drawable.shuffle,
                onClick = {
                    if (!isListenTogetherGuest) {
                        // Most taps play new discoveries: songs never played and not in the
                        // library. If there are not enough good ones, play as before.
                        val discoveryPool =
                            (
                                newForYou.orEmpty() +
                                    dailyDiscover.orEmpty().mapNotNull { it.recommendation as? SongItem }
                            ).distinctBy { it.id }
                        val tryDiscoveries =
                            discoveryPool.isNotEmpty() && Random.nextFloat() < DISCOVERY_SHUFFLE_CHANCE
                        scope.launch(Dispatchers.Main) {
                            if (tryDiscoveries) {
                                val fresh =
                                    withContext(Dispatchers.IO) {
                                        discoveryPool.filter { item ->
                                            val song = database.song(item.id).first()?.song
                                            song == null ||
                                                (song.totalPlayTime == 0L && song.inLibrary == null && !song.liked)
                                        }
                                    }.shuffled().take(25)
                                if (fresh.size >= MIN_DISCOVERY_SONGS) {
                                    playerConnection.playQueue(
                                        ListQueue(
                                            title = context.getString(R.string.discovery_shuffle),
                                            items = fresh.map { it.toMediaMetadata().toMediaItem() },
                                        ),
                                    )
                                    return@launch
                                }
                            }
                            playLuckyItem()
                        }
                    }
                },
            )
        }
    }
}

private const val DISCOVERY_SHUFFLE_CHANCE = 0.75f
private const val MIN_DISCOVERY_SONGS = 3



/** An album, artist or playlist played lately, for the row under the recent songs on Home. */
sealed class RecentCollection(val key: String, val time: Long) {
    class AlbumItem(val album: AlbumEntity, val artistName: String?, time: Long) : RecentCollection("album_${album.id}", time)

    class ArtistItem(val artist: ArtistEntity, time: Long) : RecentCollection("artist_${artist.id}", time)

    class PlaylistItem(val playlist: Playlist, time: Long) : RecentCollection("playlist_${playlist.id}", time)
}

/** Albums and artists from the latest plays, plus the playlists played lately, newest first. */
fun buildRecentCollections(
    events: List<EventWithSong>,
    playlists: List<Pair<String, Long>>,
    savedPlaylists: List<Playlist>,
): List<RecentCollection> {
    val seen = HashSet<String>()
    val items = ArrayList<RecentCollection>()
    events.forEach { event ->
        val time = event.event.timestamp.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val song = event.song
        song.album?.let { album ->
            if (seen.add("album_${album.id}")) {
                items += RecentCollection.AlbumItem(album, song.orderedArtists.firstOrNull()?.name, time)
            }
        }
        song.orderedArtists.firstOrNull()?.let { artist ->
            if (seen.add("artist_${artist.id}")) items += RecentCollection.ArtistItem(artist, time)
        }
    }
    val byId = savedPlaylists.associateBy { it.id }
    playlists.forEach { (id, time) ->
        val playlist = byId[id] ?: return@forEach
        if (seen.add("playlist_$id")) items += RecentCollection.PlaylistItem(playlist, time)
    }
    return items.sortedByDescending { it.time }
}

/** How many songs the four-row sections (Quick Picks, Recents, Forgotten Favorites) show. */
private const val HomeRowsCount = 20

@Composable
private fun RecentCollectionCard(
    item: RecentCollection,
    onClick: () -> Unit,
) {
    HomeCoverCard(
        title =
            when (item) {
                is RecentCollection.AlbumItem -> item.album.title
                is RecentCollection.ArtistItem -> item.artist.name
                is RecentCollection.PlaylistItem -> item.playlist.playlist.name
            },
        subtitle =
            when (item) {
                is RecentCollection.AlbumItem -> item.artistName ?: stringResource(R.string.library_kind_album)
                is RecentCollection.ArtistItem -> stringResource(R.string.library_kind_artist)
                is RecentCollection.PlaylistItem -> "${item.playlist.songCount} ${stringResource(R.string.songs)}"
            },
        onClick = onClick,
    ) { size, shape ->
        when (item) {
            is RecentCollection.PlaylistItem -> PlaylistCover(playlist = item.playlist, size = size, corner = 20.dp)
            else -> {
                val url =
                    when (item) {
                        is RecentCollection.AlbumItem -> item.album.thumbnailUrl
                        is RecentCollection.ArtistItem -> item.artist.thumbnailUrl
                        else -> null
                    }
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .then(
                                if (item is RecentCollection.AlbumItem) {
                                    Modifier.albumCoverSource(item.album.id, url)
                                } else {
                                    Modifier
                                },
                            ).size(size)
                            .clip(shape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                )
            }
        }
    }
}

/** Side padding and gap shared by every card row on Home. */
private val HomeRowPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)
private val HomeRowSpacing = 14.dp
private val HomeCoverSize = 150.dp
private val HomeCoverShape = RoundedCornerShape(20.dp)

/** Height of one [HomeCoverCard]: the cover, the gap, two lines of text and the room under them. */
@Composable
private fun homeCoverCardHeight(): Dp =
    with(LocalDensity.current) {
        HomeCoverSize + 8.dp +
            MaterialTheme.typography.titleSmall.lineHeight.toDp() +
            MaterialTheme.typography.bodySmall.lineHeight.toDp() + 8.dp
    }

/**
 * A square cover with a title and a subtitle under it, as in the Recents row. Every card row on
 * Home uses it, so they all share one size, corner and text style. Pass [onClick] for a plain tap,
 * or [clickModifier] for a tap and a long press.
 */
@Composable
private fun HomeCoverCard(
    title: String,
    subtitle: String?,
    onClick: (() -> Unit)? = null,
    clickModifier: Modifier = Modifier,
    centered: Boolean = false,
    cover: @Composable (Dp, Shape) -> Unit,
) {
    val size = HomeCoverSize
    val textAlign = if (centered) TextAlign.Center else TextAlign.Start
    Column(
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        modifier =
            Modifier
                .width(size)
                .clip(RoundedCornerShape(16.dp))
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else clickModifier)
                // Room under the text so the rounded corner never cuts into it.
                .padding(bottom = 8.dp),
    ) {
        cover(size, HomeCoverShape)
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        )
        Text(
            text = subtitle.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        )
    }
}

/** The cover of a [HomeCoverCard], with the playing bars over it while it plays. */
@Composable
private fun HomeItemCover(
    url: String?,
    size: Dp,
    shape: Shape,
    isActive: Boolean,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        ItemThumbnail(
            thumbnailUrl = url,
            isActive = isActive,
            isPlaying = isPlaying,
            shape = shape,
        )
    }
}

/** A grey stand-in for a [HomeCoverCard] while Home loads. */
@Composable
private fun HomeCoverCardPlaceholder() {
    Column(modifier = Modifier.width(HomeCoverSize)) {
        Spacer(
            Modifier
                .size(HomeCoverSize)
                .clip(HomeCoverShape)
                .background(MaterialTheme.colorScheme.onSurface),
        )
        Spacer(Modifier.height(8.dp))
        TextPlaceholder()
        TextPlaceholder()
    }
}

/** A sideways row of cards that always comes to rest with a whole card at the left edge. */
@Composable
private fun HomeSnapRow(
    stateKey: String,
    contentPadding: PaddingValues,
    horizontalArrangement: Arrangement.Horizontal,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    val state = com.metrolist.music.ui.utils.TabStates.list(stateKey)
    LazyRow(
        state = state,
        contentPadding = contentPadding,
        horizontalArrangement = horizontalArrangement,
        flingBehavior =
            androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(
                lazyListState = state,
                snapPosition = androidx.compose.foundation.gestures.snapping.SnapPosition.Start,
            ),
        content = content,
    )
}

/** Songs in rows of four that scroll sideways and snap by column, as in the Recents section. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun <T : Any> HomeSongRows(
    entries: List<T>,
    state: LazyGridState,
    itemWidth: Dp,
    itemWidthFactor: Float,
    key: (T) -> Any,
    itemContent: @Composable (T, Modifier) -> Unit,
) {
    val snap =
        remember(state, itemWidthFactor) {
            SnapLayoutInfoProvider(
                lazyGridState = state,
                positionInLayout = { layoutSize, itemSize ->
                    (layoutSize * itemWidthFactor / 2f - itemSize / 2f)
                },
            )
        }
    val rows = minOf(4, entries.size)
    LazyHorizontalGrid(
        state = state,
        rows = GridCells.Fixed(rows),
        flingBehavior = rememberSnapFlingBehavior(snap),
        contentPadding =
            WindowInsets.systemBars
                .only(WindowInsetsSides.Horizontal)
                .asPaddingValues(),
        modifier =
            Modifier
                .fillMaxWidth()
                .height(ListItemHeight * rows),
    ) {
        items(entries, key = key) { entry ->
            itemContent(entry, Modifier.width(itemWidth))
        }
    }
}

/**
 * YouTube songs in rows of four that snap by column. Tapping one plays the whole list from it;
 * long press or the dots open the song menu.
 */
@Composable
internal fun YouTubeSongRows(
    songs: List<SongItem>,
    queueTitle: String,
    state: LazyGridState,
    // The queue title and songs to play for the song at an index; by default the whole list.
    queueFor: ((Int) -> Pair<String, List<SongItem>>)? = null,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val listenTogetherManager = LocalListenTogetherManager.current
    val isListenTogetherGuest = listenTogetherManager?.let { it.isInRoom && !it.isHost } ?: false
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsStateWithLifecycle()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val widthFactor = if (maxWidth * 0.475f >= 320.dp) 0.475f else 0.9f
        HomeSongRows(
            entries = songs.withIndex().toList(),
            state = state,
            itemWidth = maxWidth * widthFactor,
            itemWidthFactor = widthFactor,
            key = { "yt_song_rows_${it.index}_${it.value.id}" },
        ) { indexed, itemModifier ->
            val song = indexed.value
            YouTubeListItem(
                item = song,
                isActive = song.id == mediaMetadata?.id,
                isPlaying = isPlaying,
                isSwipeable = false,
                trailingContent = {
                    IconButton(
                        onClick = {
                            menuState.show {
                                YouTubeSongMenu(song = song, onDismiss = menuState::dismiss)
                            }
                        },
                    ) {
                        Icon(painter = painterResource(R.drawable.more_vert), contentDescription = null)
                    }
                },
                modifier =
                    itemModifier.combinedClickable(
                        onClick = {
                            if (isListenTogetherGuest) return@combinedClickable
                            if (song.id == mediaMetadata?.id) {
                                playerConnection.togglePlayPause()
                            } else {
                                val (title, queueSongs) = queueFor?.invoke(indexed.index) ?: (queueTitle to songs)
                                playerConnection.playQueue(
                                    ListQueue(
                                        title = title,
                                        items = queueSongs.map { it.toMediaItem() },
                                        startIndex = queueSongs.indexOfFirst { it.id == song.id }.coerceAtLeast(0),
                                    ),
                                )
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                YouTubeSongMenu(song = song, onDismiss = menuState::dismiss)
                            }
                        },
                    ),
            )
        }
    }
}

/** A big card for one artist: their picture, name, a few top songs and a radio play button. */
@Composable
private fun ArtistSpotlightCard(
    spotlight: com.metrolist.music.viewmodels.ArtistSpotlight,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onSongClick: (SongItem) -> Unit,
) {
    Box(
        modifier =
            Modifier
                .width(300.dp)
                .height(260.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(onClick = onOpen),
    ) {
        AsyncImage(
            model = spotlight.artist.thumbnail?.resize(600, 600),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // Dark at the bottom so the name and songs stay readable on any picture.
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.35f to Color.Black.copy(alpha = 0.15f),
                            1f to Color.Black.copy(alpha = 0.85f),
                        ),
                    ),
        )
        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = spotlight.artist.title,
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable(onClick = onPlay),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.play),
                        contentDescription = stringResource(R.string.play),
                        tint = Color.Black,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            spotlight.songs.take(3).forEach { song ->
                Text(
                    text = song.title,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onSongClick(song) }
                            .padding(vertical = 3.dp),
                )
            }
        }
    }
}

/** Moods and genres live on the Search tab now; the arrow and the YouTube link open that tab. */
private fun NavController.openSearchTab() {
    navigate(Screens.Search.route) {
        popUpTo(graph.startDestinationId) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
