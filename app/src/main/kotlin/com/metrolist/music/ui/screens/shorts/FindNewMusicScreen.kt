/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.shorts

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.metrolist.music.LocalDatabase
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.constants.DoubleTapSeekKey
import com.metrolist.music.constants.LyricStyle
import com.metrolist.music.constants.LyricStyleKey
import com.metrolist.music.constants.MiniLyricsEnlargeCurrentKey
import com.metrolist.music.constants.MiniPlayerBackgroundStyle
import com.metrolist.music.constants.MiniPlayerBackgroundStyleKey
import com.metrolist.music.constants.PlayerCardBackground
import com.metrolist.music.constants.PlayerCardBackgroundKey
import com.metrolist.music.constants.SeekExtraSeconds
import com.metrolist.music.db.entities.LyricsEntity
import com.metrolist.music.lyrics.LyricsEntry
import com.metrolist.music.lyrics.LyricsUtils
import com.metrolist.music.lyrics.lyricsTextLooksSynced
import com.metrolist.music.models.MediaMetadata
import com.metrolist.music.ui.component.StyledSlider
import com.metrolist.music.ui.menu.AddToPlaylistDialog
import com.metrolist.music.ui.player.DefaultAlbumBackground
import com.metrolist.music.ui.player.GlassCoverBackground
import com.metrolist.music.ui.player.MiniGlassBackground
import com.metrolist.music.ui.player.PlayerLikeButton
import com.metrolist.music.ui.player.SeekLabel
import com.metrolist.music.ui.player.SeekLabelState
import com.metrolist.music.ui.player.SweepingWordsLine
import com.metrolist.music.ui.player.albumBackgroundBrush
import com.metrolist.music.ui.theme.albumBackgroundColor
import com.metrolist.music.ui.theme.rememberCoverColor
import com.metrolist.music.ui.utils.resize
import com.metrolist.music.utils.LocalBatterySaver
import com.metrolist.music.utils.makeTimeString
import com.metrolist.music.utils.rememberEnumPreference
import com.metrolist.music.utils.rememberPreference
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FindNewMusicViewModel
@Inject
constructor(
    val repository: FindNewMusicRepository,
) : ViewModel()

/**
 * "Find New Musics": song shorts, swiped up and down. Each page shows the cover, the song's
 * progress, a like button, its name and artist, and three lines of lyrics. Songs start at their
 * most replayed part. The app's own music pauses while the shorts are open and comes back after.
 */
@Composable
fun FindNewMusicScreen(viewModel: FindNewMusicViewModel = hiltViewModel()) {
    val repository = viewModel.repository
    val playerConnection = LocalPlayerConnection.current
    val service = playerConnection?.service
    val songs by repository.songs.collectAsState()
    val state by repository.state.collectAsState()
    val lyrics by repository.lyrics.collectAsState()
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val navController = com.metrolist.music.LocalNavController.current

    val initialPage = remember { songs.indexOfFirst { it.id == repository.currentId }.coerceAtLeast(0) }
    val pagerState = rememberPagerState(initialPage = initialPage) { songs.size }
    val audio =
        remember(service) {
            service?.let {
                ShortsAudio(it, scope, repository) {
                    scope.launch {
                        if (pagerState.currentPage < pagerState.pageCount - 1) {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    }
                }
            }
        }

    LaunchedEffect(Unit) { repository.ensureLoaded() }

    // The app's own music pauses while the shorts play, and comes back once they are closed;
    // pausing a short never brings it back. The notification keeps showing that song, paused.
    // Pressing play there (or on headphones) closes the shorts and plays it.
    DisposableEffect(playerConnection, audio) {
        val mainPlayer = playerConnection?.player
        val resumeMain = mainPlayer?.isPlaying == true
        service?.shortsOpen = true
        mainPlayer?.pause()
        var closing = false
        val mainListener =
            object : Player.Listener {
                override fun onPlayWhenReadyChanged(
                    playWhenReady: Boolean,
                    reason: Int,
                ) {
                    if (!playWhenReady || closing) return
                    closing = true
                    audio?.pauseForApp()
                    if (navController.currentDestination?.route == "find_new_music") navController.navigateUp()
                }
            }
        mainPlayer?.addListener(mainListener)
        val window = (context as? android.app.Activity)?.window
        val insets = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val lightBars = insets?.isAppearanceLightStatusBars
        insets?.isAppearanceLightStatusBars = false
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> audio?.pauseForApp()
                    Lifecycle.Event.ON_RESUME -> audio?.resumeForApp()
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            mainPlayer?.removeListener(mainListener)
            service?.shortsOpen = false
            lifecycleOwner.lifecycle.removeObserver(observer)
            audio?.let { repository.savePosition(it.currentId, it.positionMs) }
            repository.onClosed()
            audio?.release()
            if (lightBars != null) insets?.isAppearanceLightStatusBars = lightBars
            if (mainPlayer != null && resumeMain && !mainPlayer.playWhenReady && mainPlayer.playbackState != Player.STATE_IDLE) {
                mainPlayer.play()
            }
        }
    }

    // The page that has settled plays; the one after it waits ready.
    LaunchedEffect(audio, songs.isNotEmpty()) {
        if (songs.isEmpty()) return@LaunchedEffect
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val list = repository.songs.value
            val song = list.getOrNull(page) ?: return@collect
            val resumeAt = repository.savedPositionMs.takeIf { song.id == repository.currentId && it >= 0 }
            repository.onSongShown(page, service)
            audio?.play(song, resumeAt)
            audio?.preload(list.getOrNull(page + 1))
        }
    }
    // More songs arrived while on the last page: get the next one ready.
    LaunchedEffect(songs.size) {
        audio?.preload(songs.getOrNull(pagerState.settledPage + 1))
    }

    val notPlaying = remember { kotlinx.coroutines.flow.MutableStateFlow(false) }
    val isPlaying by (audio?.isPlaying ?: notPlaying).collectAsState()
    val position = remember { mutableLongStateOf(0L) }
    val duration = remember { mutableLongStateOf(0L) }
    LaunchedEffect(audio, isPlaying) {
        audio ?: return@LaunchedEffect
        while (isActive) {
            if (isPlaying) {
                androidx.compose.runtime.withFrameMillis { }
            } else {
                delay(200)
            }
            position.longValue = audio.positionMs
            duration.longValue = audio.durationMs
        }
    }

    val shownSong = songs.getOrNull(pagerState.currentPage)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        ShortsBackground(shownSong?.thumbnailUrl)
        when {
            songs.isNotEmpty() ->
                VerticalPager(
                    state = pagerState,
                    key = { songs.getOrNull(it)?.id ?: it },
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val song = songs[page]
                    val playingThis = audio?.currentId == song.id
                    ShortsPage(
                        song = song,
                        lyrics = lyrics[song.id],
                        isCurrent = playingThis,
                        isPlaying = playingThis && isPlaying,
                        positionMs = { if (playingThis) position.longValue else 0L },
                        durationMs = if (playingThis && duration.longValue > 0) duration.longValue else song.duration * 1000L,
                        onTogglePause = { if (playingThis) audio?.togglePause() },
                        onSeek = { if (playingThis) audio?.seekTo(it) },
                    )
                }

            state == FindNewMusicRepository.State.EMPTY ->
                Text(
                    text = stringResource(R.string.find_new_music_empty),
                    color = Color.White,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                )

            else -> CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center))
        }
    }
}

/** The page behind the shorts follows the player background: the blurred cover (Glass) or one color. */
@Composable
private fun ShortsBackground(thumbnailUrl: String?) {
    val cardBackgroundPreference by rememberEnumPreference(PlayerCardBackgroundKey, PlayerCardBackground.CLASSIC)
    val glass = cardBackgroundPreference == PlayerCardBackground.GLASS && !LocalBatterySaver.current.blur
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val coverColor = rememberCoverColor(thumbnailUrl)
    val color by androidx.compose.animation.animateColorAsState(
        targetValue = coverColor?.let { albumBackgroundColor(it, darkTheme) } ?: DefaultAlbumBackground,
        animationSpec = tween(800),
        label = "shortsBackground",
    )
    Box(Modifier.fillMaxSize().background(albumBackgroundBrush(color)))
    if (glass) GlassCoverBackground(thumbnailUrl = thumbnailUrl)
}

@Composable
private fun ShortsPage(
    song: MediaMetadata,
    lyrics: String?,
    isCurrent: Boolean,
    isPlaying: Boolean,
    positionMs: () -> Long,
    durationMs: Long,
    onTogglePause: () -> Unit,
    onSeek: (Long) -> Unit,
) {
    val database = LocalDatabase.current
    val service = LocalPlayerConnection.current?.service
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current
    val dbSong by database.song(song.id).collectAsState(initial = null)
    val liked = dbSong?.song?.liked == true
    val currentLiked = androidx.compose.runtime.rememberUpdatedState(liked)
    var heartBurst by remember { mutableIntStateOf(0) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    val doubleTapSeek by rememberPreference(DoubleTapSeekKey, defaultValue = true)
    val incrementalSeek by rememberPreference(SeekExtraSeconds, defaultValue = false)
    val seekLabel = remember { SeekLabelState() }
    var skipMultiplier by remember { mutableIntStateOf(1) }
    var lastSeekTap by remember { mutableLongStateOf(0L) }
    val coverScale by animateFloatAsState(
        targetValue = if (isCurrent && !isPlaying) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 300f),
        label = "shortsCoverScale",
    )

    AddToPlaylistDialog(
        isVisible = showAddToPlaylist,
        onGetSong = {
            database.withTransaction { insert(song) }
            listOf(song.id)
        },
        onGetSongIds = { listOf(song.id) },
        onDismiss = { showAddToPlaylist = false },
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 28.dp)
                .padding(top = 12.dp, bottom = 14.dp),
    ) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            val side = minOf(maxWidth, maxHeight)
            Box(
                modifier =
                    Modifier
                        .widthIn(max = side)
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .graphicsLayer {
                            scaleX = coverScale
                            scaleY = coverScale
                        }.clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .pointerInput(doubleTapSeek, isCurrent) {
                            // One tap pauses or resumes. Two taps like the song (a heart pops up);
                            // with double-tap seek on, two taps near the left or right edge seek.
                            detectTapGestures(
                                onTap = { onTogglePause() },
                                onDoubleTap = { offset ->
                                    val third = size.width / 3f
                                    val nearEdge = offset.x <= third || offset.x >= size.width - third
                                    if (doubleTapSeek && isCurrent && nearEdge) {
                                        val now = System.currentTimeMillis()
                                        skipMultiplier = if (incrementalSeek && now - lastSeekTap < 1000) skipMultiplier + 1 else 1
                                        lastSeekTap = now
                                        val skip = 5000L * skipMultiplier
                                        val back =
                                            (layoutDirection == LayoutDirection.Ltr && offset.x < size.width / 2) ||
                                                (layoutDirection == LayoutDirection.Rtl && offset.x > size.width / 2)
                                        if (back) {
                                            onSeek(positionMs() - skip)
                                            seekLabel.show(context.getString(R.string.seek_backward_short, (skip / 1000).toInt()))
                                        } else {
                                            onSeek(positionMs() + skip)
                                            seekLabel.show(context.getString(R.string.seek_forward_short, (skip / 1000).toInt()))
                                        }
                                    } else {
                                        // Only adds the like; a song already liked stays liked.
                                        if (!currentLiked.value) service?.toggleLikeSong(song)
                                        heartBurst++
                                    }
                                },
                            )
                        },
            ) {
                AsyncImage(
                    model = song.thumbnailUrl?.resize(1080, 1080),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                SeekLabel(seekLabel, Modifier.align(Alignment.TopCenter).padding(top = 16.dp))
                LikeBurst(heartBurst, Modifier.align(Alignment.Center))
            }
        }

        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    color = Color.White,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.artists.joinToString { it.name },
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.padding(start = 12.dp))
            PlayerLikeButton(
                liked = liked,
                contentColor = Color.White,
                onClick = { service?.toggleLikeSong(song) },
                onLongClick = { showAddToPlaylist = true },
            )
        }

        Spacer(Modifier.height(8.dp))
        ShortsProgress(positionMs = positionMs, durationMs = durationMs, enabled = isCurrent, onSeek = onSeek)

        Spacer(Modifier.height(16.dp))
        ShortsLyricsBox(
            lyrics = lyrics,
            thumbnailUrl = song.thumbnailUrl,
            positionMs = positionMs,
            isCurrent = isCurrent,
        )
    }
}

/** A big heart that pops up on the cover and fades away, each time [count] goes up. */
@Composable
private fun LikeBurst(
    count: Int,
    modifier: Modifier = Modifier,
) {
    if (count == 0) return
    val scale = remember { androidx.compose.animation.core.Animatable(0f) }
    val alpha = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(count) {
        alpha.snapTo(1f)
        scale.snapTo(0.4f)
        scale.animateTo(1.15f, tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        scale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 400f))
        delay(350)
        launch { scale.animateTo(1.25f, tween(260)) }
        alpha.animateTo(0f, tween(260))
    }
    androidx.compose.material3.Icon(
        painter = androidx.compose.ui.res.painterResource(R.drawable.favorite),
        contentDescription = null,
        tint = com.metrolist.music.ui.theme.likedTint(Color.White),
        modifier =
            modifier
                .padding(24.dp)
                .fillMaxSize(0.38f)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                    this.alpha = alpha.value
                },
    )
}

/** The song's progress like in the player; it can be dragged to another moment. */
@Composable
private fun ShortsProgress(
    positionMs: () -> Long,
    durationMs: Long,
    enabled: Boolean,
    onSeek: (Long) -> Unit,
) {
    var dragPosition by remember { mutableStateOf<Float?>(null) }
    val durationValue = durationMs.coerceAtLeast(1L).toFloat()
    val shownPosition = dragPosition ?: positionMs().toFloat().coerceIn(0f, durationValue)
    StyledSlider(
        value = shownPosition,
        valueRange = 0f..durationValue,
        onValueChange = { dragPosition = it },
        onValueChangeFinished = {
            dragPosition?.let { onSeek(it.toLong()) }
            dragPosition = null
        },
        enabled = enabled,
        colors =
            SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                disabledThumbColor = Color.White,
                disabledActiveTrackColor = Color.White,
                disabledInactiveTrackColor = Color.White.copy(alpha = 0.25f),
            ),
        modifier = Modifier.fillMaxWidth(),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(makeTimeString(shownPosition.toLong()), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
        Text(makeTimeString(durationMs), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
    }
}

/**
 * Three lines of lyrics (the previous, the current and the next) in a box styled like the mini
 * player. The current line is bold and bright, and larger when "Enlarge current line" is on.
 */
@Composable
private fun ShortsLyricsBox(
    lyrics: String?,
    thumbnailUrl: String?,
    positionMs: () -> Long,
    isCurrent: Boolean,
) {
    val miniBackground by rememberEnumPreference(MiniPlayerBackgroundStyleKey, MiniPlayerBackgroundStyle.DEFAULT)
    val cardBackgroundPreference by rememberEnumPreference(PlayerCardBackgroundKey, PlayerCardBackground.CLASSIC)
    val glass = cardBackgroundPreference == PlayerCardBackground.GLASS && !LocalBatterySaver.current.blur
    val followBackground = miniBackground == MiniPlayerBackgroundStyle.BLUR
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val coverColor = rememberCoverColor(if (followBackground && !glass) thumbnailUrl else null)
    val albumColor = coverColor?.let { albumBackgroundColor(it, darkTheme) } ?: DefaultAlbumBackground
    val textColor = if (followBackground) Color.White else MaterialTheme.colorScheme.onSurface
    val outline = if (followBackground) Color.White else MaterialTheme.colorScheme.outline
    val shape = RoundedCornerShape(24.dp)

    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .fillMaxWidth()
                .height(LyricsBoxHeight)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, outline.copy(alpha = 0.3f), shape),
    ) {
        if (followBackground) {
            if (glass) {
                MiniGlassBackground(thumbnailUrl)
            } else {
                Box(Modifier.fillMaxSize().background(albumBackgroundBrush(albumColor)))
            }
        }
        when (lyrics) {
            null ->
                Text("…", color = textColor.copy(alpha = 0.5f), fontSize = 18.sp)

            // "No lyrics for this song" is on: show nothing.
            "" -> Unit

            LyricsEntity.LYRICS_NOT_FOUND ->
                Text(
                    text = stringResource(R.string.lyrics_not_found),
                    color = textColor.copy(alpha = 0.6f),
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )

            else -> ThreeLineLyrics(lyrics, positionMs, isCurrent, textColor)
        }
    }
}

@Composable
private fun ThreeLineLyrics(
    lyrics: String,
    positionMs: () -> Long,
    isCurrent: Boolean,
    color: Color,
) {
    val modern = rememberEnumPreference(LyricStyleKey, LyricStyle.CLASSIC).value == LyricStyle.MODERN
    val enlargeCurrent by rememberPreference(MiniLyricsEnlargeCurrentKey, true)
    val synced = remember(lyrics) { lyricsTextLooksSynced(lyrics) }
    val lines =
        remember(lyrics) {
            val all =
                if (synced) {
                    LyricsUtils.parseLyrics(lyrics)
                } else {
                    lyrics.lines().filter { it.isNotBlank() }.map { LyricsEntry(0L, it.trim()) }
                }
            all.filter { it.text.isNotBlank() && !it.isBackground }
        }
    var currentIndex by remember(lines) { mutableIntStateOf(-1) }
    if (synced && isCurrent) {
        LaunchedEffect(lines) {
            while (isActive) {
                currentIndex = LyricsUtils.findCurrentMainLineIndex(lines, positionMs())
                delay(100)
            }
        }
    }
    val typography = MaterialTheme.typography
    val activeStyle = (if (enlargeCurrent) typography.titleLarge else typography.bodyLarge).copy(fontWeight = FontWeight.Bold)
    val otherStyle = typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
    val dim = if (modern) 0.4f else 0.5f

    // Every line moves on its own: when a line ends it slides up and shrinks into the previous
    // line's place, the next one grows into the middle, and a new line comes in from below.
    val center = if (synced) currentIndex else 0
    val first = (center - 2).coerceAtLeast(0)
    val last = (center + 2).coerceAtMost(lines.lastIndex)
    val smallScale = (otherStyle.fontSize.value / activeStyle.fontSize.value).coerceIn(0.5f, 1f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize().clipToBounds().padding(horizontal = 18.dp),
    ) {
        for (index in first..last) {
            key(index) {
                ShortsLyricLine(
                    line = lines[index],
                    slot = index - center,
                    active = synced && index == center,
                    sweep = synced && isCurrent && index == center,
                    positionMs = positionMs,
                    style = activeStyle,
                    restWeight = otherStyle.fontWeight ?: FontWeight.Medium,
                    smallScale = smallScale,
                    color = color,
                    dim = if (synced) dim else 0.85f,
                    modern = modern,
                )
            }
        }
    }
}

/**
 * One lyric line in the shorts box. [slot] is its place: -1 above, 0 in the middle, 1 below,
 * further away hidden. Moving to another place slides it there while it grows or shrinks.
 */
@Composable
private fun ShortsLyricLine(
    line: LyricsEntry,
    slot: Int,
    active: Boolean,
    sweep: Boolean,
    positionMs: () -> Long,
    style: androidx.compose.ui.text.TextStyle,
    restWeight: FontWeight,
    smallScale: Float,
    color: Color,
    dim: Float,
    modern: Boolean,
) {
    val place by animateFloatAsState(
        targetValue = slot.toFloat(),
        animationSpec = tween(LineChangeMillis, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "shortsLyricPlace",
    )
    val density = androidx.compose.ui.platform.LocalDensity.current
    val spacingPx = with(density) { LineSpacing.toPx() }
    val layer =
        Modifier.fillMaxWidth().graphicsLayer {
            val away = kotlin.math.abs(place)
            val nearness = (1f - away).coerceIn(0f, 1f)
            translationY = place * spacingPx
            val scale = smallScale + (1f - smallScale) * nearness
            scaleX = scale
            scaleY = scale
            alpha =
                if (away <= 1f) {
                    if (sweep) 1f else dim + (1f - dim) * nearness
                } else {
                    (dim * (2f - away)).coerceAtLeast(0f)
                }
        }
    val words = line.words
    if (sweep && !words.isNullOrEmpty()) {
        SweepingWordsLine(
            words = words,
            positionMsProvider = positionMs,
            color = { color },
            dimAlpha = { dim },
            style = style,
            textAlign = TextAlign.Center,
            liftSungPart = modern,
            modifier = layer,
        )
    } else {
        Text(
            text = line.text,
            style = if (active) style else style.copy(fontWeight = restWeight),
            color = color,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = layer,
        )
    }
}

private val LyricsBoxHeight = 150.dp
private const val LineChangeMillis = 380
private val LineSpacing = 44.dp
