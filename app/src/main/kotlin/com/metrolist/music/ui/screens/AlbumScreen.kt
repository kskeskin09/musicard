/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens

import com.metrolist.music.ui.utils.rememberCoverRequest
import com.metrolist.music.ui.utils.sharedCoverTarget
import com.metrolist.music.ui.utils.albumCoverKey
import com.metrolist.music.ui.component.pageTopBarBackground
import com.metrolist.music.ui.component.pageTopBarGlass
import com.metrolist.music.ui.theme.pageTintBackground
import com.metrolist.music.ui.component.collapsingTitleAnchor
import com.metrolist.music.ui.utils.AlbumCoverPreviewCache
import com.metrolist.music.ui.component.ListPlayButton
import androidx.compose.foundation.background
import androidx.compose.material3.TopAppBarDefaults
import com.metrolist.music.ui.theme.rememberCoverPageTint
import com.metrolist.music.ui.theme.TintedPageColors
import com.metrolist.music.ui.theme.pageRaisedColor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachReversed
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.exoplayer.offline.Download
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.metrolist.music.ui.component.ShuffleModeButton
import com.metrolist.music.ui.component.shuffleAwareStartIndex
import com.metrolist.music.extensions.toMediaItem
import com.metrolist.music.playback.queues.ListQueue
import com.metrolist.music.LocalDatabase
import com.metrolist.music.LocalDownloadUtil
import com.metrolist.music.LocalListenTogetherManager
import com.metrolist.music.LocalPlayerAwareWindowInsets
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.constants.HideExplicitKey
import com.metrolist.music.constants.HideVideoSongsKey
import com.metrolist.music.db.entities.Album
import com.metrolist.music.playback.queues.LocalAlbumRadio
import com.metrolist.music.ui.component.ClickableArtistText
import com.metrolist.music.ui.component.IconButton
import com.metrolist.music.ui.component.LocalMenuState
import com.metrolist.music.ui.component.NavigationTitle
import com.metrolist.music.ui.component.SongListItem
import com.metrolist.music.ui.component.YouTubeGridItem
import com.metrolist.music.ui.menu.AlbumMenu
import com.metrolist.music.ui.menu.SelectionSongMenu
import com.metrolist.music.ui.menu.SongMenu
import com.metrolist.music.ui.menu.YouTubeAlbumMenu
import com.metrolist.music.ui.utils.backToMain
import com.metrolist.music.ui.utils.resize
import com.metrolist.music.utils.makeTimeString
import com.metrolist.music.utils.rememberPreference
import com.metrolist.music.viewmodels.AlbumViewModel

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AlbumScreen(
    navController: NavController,
    viewModel: AlbumViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val database = LocalDatabase.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val playerConnection = LocalPlayerConnection.current ?: return
    val listenTogetherManager = LocalListenTogetherManager.current
    val isListenTogetherGuest = listenTogetherManager?.let { it.isInRoom && !it.isHost } ?: false

    val scope = rememberCoroutineScope()

    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsStateWithLifecycle()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()

    val playlistId by viewModel.playlistId.collectAsStateWithLifecycle()
    val albumWithSongs by viewModel.albumWithSongs.collectAsStateWithLifecycle()
    val otherVersions by viewModel.otherVersions.collectAsStateWithLifecycle()
    val hideExplicit by rememberPreference(key = HideExplicitKey, defaultValue = false)
    val hideVideoSongs by rememberPreference(key = HideVideoSongsKey, defaultValue = false)

    val filteredSongs =
        remember(albumWithSongs, hideExplicit, hideVideoSongs) {
            var songs = albumWithSongs?.songs ?: emptyList()
            if (hideExplicit) {
                songs = songs.filter { !it.song.explicit }
            }
            if (hideVideoSongs) {
                songs = songs.filter { !it.song.isVideo }
            }
            songs
        }

    var inSelectMode by rememberSaveable { mutableStateOf(false) }
    val selection =
        rememberSaveable(
            saver =
                listSaver<MutableList<String>, String>(
                    save = { it.toList() },
                    restore = { it.toMutableStateList() },
                ),
        ) { mutableStateListOf() }
    val onExitSelectionMode = {
        inSelectMode = false
        selection.clear()
    }
    if (inSelectMode) {
        BackHandler(onBack = onExitSelectionMode)
    }

    LaunchedEffect(filteredSongs) {
        selection.fastForEachReversed { songId ->
            if (filteredSongs.find { it.id == songId } == null) {
                selection.remove(songId)
            }
        }
    }

    val downloadUtil = LocalDownloadUtil.current
    var downloadState by remember {
        mutableIntStateOf(Download.STATE_STOPPED)
    }

    LaunchedEffect(albumWithSongs) {
        val songs = albumWithSongs?.songs?.map { it.id }
        if (songs.isNullOrEmpty()) return@LaunchedEffect
        downloadUtil.downloads.collect { downloads ->
            downloadState =
                if (songs.all { downloads[it]?.state == Download.STATE_COMPLETED }) {
                    Download.STATE_COMPLETED
                } else if (songs.all {
                        downloads[it]?.state == Download.STATE_QUEUED ||
                            downloads[it]?.state == Download.STATE_DOWNLOADING ||
                            downloads[it]?.state == Download.STATE_COMPLETED
                    }
                ) {
                    Download.STATE_DOWNLOADING
                } else {
                    Download.STATE_STOPPED
                }
        }
    }

    // "Glass" page background: the blurred cover behind the whole page.
    val pageGlass = com.metrolist.music.ui.component.rememberPageGlass()
    val pageGlassUrl = albumWithSongs?.album?.thumbnailUrl

    // The page takes the color of the album cover.
    val tint = rememberCoverPageTint(albumWithSongs?.album?.thumbnailUrl)

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .pageTintBackground(tint),
    ) {
        if (pageGlass) com.metrolist.music.ui.component.PageGlassBackground(pageGlassUrl)
    TintedPageColors(tint, glassUrl = if (pageGlass) pageGlassUrl else null) {
            val albumListState = androidx.compose.foundation.lazy.rememberLazyListState()
            val titleState = com.metrolist.music.ui.component.rememberCollapsingTitleState(albumListState)
            LazyColumn(
                state = albumListState,
                contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
            ) {
                val albumWithSongs = albumWithSongs
                if (albumWithSongs != null && albumWithSongs.songs.isNotEmpty()) {
                    item(key = "album_header") {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp, bottom = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // Album cover, as large as a playlist's cover
                            com.metrolist.music.ui.component.PageCoverFrame(
                                sharedElement = Modifier.sharedCoverTarget(albumCoverKey(viewModel.albumId)),
                                color = MaterialTheme.colorScheme.surface,
                            ) {
                                // The small cover (already loaded) under the sharp one while it loads.
                                AsyncImage(
                                    model = rememberCoverRequest(AlbumCoverPreviewCache[viewModel.albumId] ?: albumWithSongs.album.thumbnailUrl),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                AsyncImage(
                                    model = albumWithSongs.album.thumbnailUrl?.resize(1080, 1080),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            Spacer(modifier = Modifier.height(20.dp))

                            // Album Name
                            Text(
                                text = albumWithSongs.album.title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 32.dp).collapsingTitleAnchor(titleState),
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            // Artist Names - Below the album name
                            ClickableArtistText(
                                artists = albumWithSongs.artists,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Normal,
                                    textAlign = TextAlign.Center,
                                ),
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = Int.MAX_VALUE,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            // Year · song count · length
                            val totalDuration = albumWithSongs.songs.sumOf { it.song.duration }
                            val nSongs = pluralStringResource(R.plurals.n_song, albumWithSongs.songs.size, albumWithSongs.songs.size)
                            val durationText = if (totalDuration > 0) makeTimeString(totalDuration * 1000L) else null
                            Text(
                                text = listOfNotNull(albumWithSongs.album.year?.toString(), nSongs, durationText).joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f),
                            )

                            Spacer(modifier = Modifier.height(24.dp))

                            // Action Buttons Row
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // Play Button - Larger primary circular button
                                ListPlayButton(
                                    onPlay = {
                                        if (!isListenTogetherGuest) {
                                            playerConnection.playQueue(
                                                LocalAlbumRadio(
                                                    albumWithSongs,
                                                    startIndex =
                                                        shuffleAwareStartIndex(
                                                            playerConnection.player.shuffleModeEnabled,
                                                            albumWithSongs.songs.size,
                                                        ),
                                                ),
                                                keepShuffle = true,
                                            )
                                            playerConnection.service.getAutomix(playlistId)
                                        }
                                    },
                                )

                                // Shuffle on / off (the same switch as in Up next; it does not start playback).
                                ShuffleModeButton()

                                Spacer(Modifier.weight(1f))

                                // Like Button - Smaller secondary button
                                Surface(
                                    onClick = {
                                        database.query {
                                            update(albumWithSongs.album.toggleLike())
                                        }
                                    },
                                    shape = CircleShape,
                                    color = pageRaisedColor(),
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painter =
                                                painterResource(
                                                    if (albumWithSongs.album.bookmarkedAt !=
                                                        null
                                                    ) {
                                                        R.drawable.favorite
                                                    } else {
                                                        R.drawable.favorite_border
                                                    },
                                                ),
                                            contentDescription = null,
                                            tint =
                                                if (albumWithSongs.album.bookmarkedAt != null) {
                                                    com.metrolist.music.ui.theme.likedTint(MaterialTheme.colorScheme.onBackground)
                                                } else {
                                                    MaterialTheme.colorScheme.onBackground
                                                },
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                }

                                // Menu Button - Smaller secondary button
                                Surface(
                                    onClick = {
                                        menuState.show {
                                            AlbumMenu(
                                                originalAlbum =
                                                    Album(
                                                        albumWithSongs.album,
                                                        albumWithSongs.artists,
                                                    ),
                                                onDismiss = menuState::dismiss,
                                            )
                                        }
                                    },
                                    shape = CircleShape,
                                    color = pageRaisedColor(),
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.more_vert),
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (filteredSongs.isNotEmpty()) {
                        itemsIndexed(
                            items = filteredSongs,
                            key = { index, song -> "${song.id}_$index" },
                        ) { index, song ->
                            val onCheckedChange: (Boolean) -> Unit = {
                                if (it) {
                                    selection.add(song.id)
                                } else {
                                    selection.remove(song.id)
                                }
                            }

                            SongListItem(
                                song = song,
                                albumIndex = index + 1,
                                isActive = song.id == mediaMetadata?.id,
                                isPlaying = isPlaying,
                                showInLibraryIcon = true,
                                trailingContent = {
                                    if (inSelectMode) {
                                        Checkbox(
                                            checked = song.id in selection,
                                            onCheckedChange = onCheckedChange,
                                        )
                                    } else {
                                        IconButton(
                                            onClick = {
                                                menuState.show {
                                                    SongMenu(
                                                        originalSong = song,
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
                                    }
                                },
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .animateItem()
                                        .combinedClickable(
                                            onClick = {
                                                if (inSelectMode) {
                                                    onCheckedChange(song.id !in selection)
                                                } else if (!isListenTogetherGuest) {
                                                    if (song.id == mediaMetadata?.id) {
                                                        playerConnection.togglePlayPause()
                                                    } else {
                                                        playerConnection.playQueue(
                                                            LocalAlbumRadio(albumWithSongs, startIndex = index),
                                                        )
                                                        playerConnection.service.getAutomix(playlistId)
                                                    }
                                                }
                                            },
                                            onLongClick = {
                                                if (!inSelectMode) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    inSelectMode = true
                                                    onCheckedChange(true)
                                                }
                                            },
                                        ),
                            )
                        }
                    }

                    if (otherVersions.isNotEmpty()) {
                        item(key = "other_versions_title") {
                            NavigationTitle(
                                title = stringResource(R.string.other_versions),
                                modifier = Modifier.animateItem(),
                            )
                        }
                        item(key = "other_versions_list") {
                            LazyRow(
                                contentPadding = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal).asPaddingValues(),
                            ) {
                                items(
                                    items = otherVersions.distinctBy { it.id },
                                    key = { "album_other_${it.id}" },
                                ) { item ->
                                    YouTubeGridItem(
                                        item = item,
                                        isActive = mediaMetadata?.album?.id == item.id,
                                        isPlaying = isPlaying,
                                        coroutineScope = scope,
                                        modifier =
                                            Modifier
                                                .combinedClickable(
                                                    onClick = { navController.navigate("album/${item.id}") },
                                                    onLongClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        menuState.show {
                                                            YouTubeAlbumMenu(
                                                                albumItem = item,
                                                                onDismiss = menuState::dismiss,
                                                            )
                                                        }
                                                    },
                                                ).animateItem(),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Until the album is loaded, the cover from the tapped card already sits in
                    // its place, so it can grow straight into it.
                    val previewCover = AlbumCoverPreviewCache[viewModel.albumId]
                    if (previewCover != null) {
                        item(key = "album_header") {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp, bottom = 20.dp),
                            ) {
                                com.metrolist.music.ui.component.PageCoverFrame(
                                    sharedElement = Modifier.sharedCoverTarget(albumCoverKey(viewModel.albumId)),
                                    color = MaterialTheme.colorScheme.surface,
                                ) {
                                    AsyncImage(
                                        model = rememberCoverRequest(previewCover),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }
                    item(key = "loading") {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            ContainedLoadingIndicator()
                        }
                    }
                }
            }

            // An edge-to-edge cover shows through the top bar until the title scrolls under it.
            val pageOverCover = com.metrolist.music.ui.component.rememberPageEdgeToEdgeCover() && !titleState.titleHidden
            if (pageGlass) {
                com.metrolist.music.ui.component.PageGlassBackground(
                    pageGlassUrl,
                    modifier = Modifier.pageTopBarGlass(pageOverCover),
                    topBarOnly = true,
                )
            }
            TopAppBar(
                modifier = Modifier.pageTopBarBackground(tint, pageGlass, pageOverCover),
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        scrolledContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                    ),
                title = {
                    if (inSelectMode) {
                        Text(pluralStringResource(R.plurals.n_selected, selection.size, selection.size))
                    } else {
                        com.metrolist.music.ui.component.CollapsingTopBarTitle(albumWithSongs?.album?.title.orEmpty(), titleState)
                    }
                },
                navigationIcon = {
                    if (inSelectMode) {
                        IconButton(onClick = onExitSelectionMode) {
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = null,
                            )
                        }
                    } else {
                        IconButton(
                            onClick = { navController.navigateUp() },
                            onLongClick = { navController.backToMain() },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.arrow_back),
                                contentDescription = null,
                            )
                        }
                    }
                },
                actions = {
                    if (inSelectMode) {
                        Checkbox(
                            checked = selection.size == filteredSongs.size && selection.isNotEmpty(),
                            onCheckedChange = {
                                if (selection.size == filteredSongs.size) {
                                    selection.clear()
                                } else {
                                    selection.clear()
                                    selection.addAll(filteredSongs.map { it.id })
                                }
                            },
                        )
                        IconButton(
                            enabled = selection.isNotEmpty(),
                            onClick = {
                                menuState.show {
                                    SelectionSongMenu(
                                        songSelection =
                                            selection.mapNotNull { songId ->
                                                filteredSongs.find { it.id == songId }
                                            },
                                        onDismiss = menuState::dismiss,
                                        clearAction = onExitSelectionMode,
                                    )
                                }
                            },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.more_vert),
                                contentDescription = null,
                            )
                        }
                    }
                },
            )
    }
    }
}
