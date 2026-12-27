/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.metrolist.music.LocalNavController
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.constants.AccountNameKey
import com.metrolist.music.constants.InnerTubeCookieKey
import com.metrolist.music.extensions.isSyncEnabled
import com.metrolist.music.extensions.toMediaItem
import com.metrolist.music.playback.queues.ListQueue
import com.metrolist.music.ui.utils.resize
import com.metrolist.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.border
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.isSystemInDarkTheme
import com.metrolist.music.constants.AppLogoKey
import com.metrolist.music.constants.LogoThemeKey
import com.metrolist.music.utils.AppLogo
import com.metrolist.music.utils.LogoTheme
import com.metrolist.music.utils.rememberEnumPreference
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay

/** The start card has nothing to share and the summary has its own Share button (Kerem's rule). */
private val WrapPage.hasShareButton: Boolean get() = this != WrapPage.INTRO && this != WrapPage.SUMMARY

private val PageColors =
    mapOf(
        WrapPage.INTRO to listOf(0xFFFF5F6D, 0xFF7B2FF7, 0xFF1B0B3A),
        WrapPage.MINUTES to listOf(0xFF0F3D3E, 0xFF11998E, 0xFF38EF7D),
        WrapPage.TOP_SONGS to listOf(0xFF1A1A2E, 0xFF3A1C71, 0xFFD76D77),
        WrapPage.GENRES to listOf(0xFFC31432, 0xFF5B0E3A, 0xFF240B36),
        WrapPage.TOP_ARTIST to listOf(0xFF2B1055, 0xFF4B3A9E, 0xFF7597DE),
        WrapPage.ALBUMS to listOf(0xFF0F2027, 0xFF2C5364, 0xFF43CEA2),
        WrapPage.HOURS to listOf(0xFF0B0B1E, 0xFF1E3C72, 0xFF2A5298),
        WrapPage.MONTHS to listOf(0xFFF7971E, 0xFFD9480F, 0xFF4A1204),
        WrapPage.DISCOVERIES to listOf(0xFF134E5E, 0xFF3D8070, 0xFF71B280),
        WrapPage.LISTENER to listOf(0xFF141E30, 0xFF243B55, 0xFF6A3093),
        WrapPage.SUMMARY to listOf(0xFFFF5F6D, 0xFF7B2FF7, 0xFF11998E),
    ).mapValues { (_, list) -> list.map { Color(it) } }

@Composable
fun WrappedScreen(viewModel: WrapViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val navController = LocalNavController.current
    val playerConnection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()
    val audio = remember(playerConnection) { playerConnection?.let { WrapAudio(it.service, scope, viewModel.repository) } }
    val lifecycleOwner = LocalLifecycleOwner.current

    // The app's own music pauses while Wrap plays its card songs, and comes back afterwards.
    DisposableEffect(playerConnection, audio) {
        val mainPlayer = playerConnection?.player
        val resumeMain = mainPlayer?.isPlaying == true
        mainPlayer?.pause()
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> audio?.pause()
                    Lifecycle.Event.ON_RESUME -> audio?.resume()
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            audio?.release()
            if (mainPlayer != null && resumeMain && mainPlayer.playbackState != androidx.media3.common.Player.STATE_IDLE) {
                mainPlayer.play()
            }
        }
    }

    LaunchedEffect(state) {
        (state as? WrapUiState.Ready)?.let { viewModel.repository.markOpened(it.stats.year) }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black),
    ) {
        when (val current = state) {
            is WrapUiState.Ready -> WrapStory(current, audio, viewModel, onClose = { navController.navigateUp() })
            else -> {
                WrapBackground(WrapPage.INTRO)
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (current is WrapUiState.Loading) {
                        CircularProgressIndicator(color = Color.White)
                        Spacer(Modifier.height(16.dp))
                    }
                    Text(
                        text = stringResource(if (current is WrapUiState.Loading) R.string.wrap_loading else R.string.wrap_empty),
                        color = Color.White,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                CloseButton(Modifier.align(Alignment.TopEnd)) { navController.navigateUp() }
            }
        }
    }
}

@Composable
private fun CloseButton(
    modifier: Modifier,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 8.dp, end = 4.dp),
    ) {
        Icon(painterResource(R.drawable.close), contentDescription = stringResource(R.string.close), tint = Color.White)
    }
}

@Composable
private fun WrapStory(
    ready: WrapUiState.Ready,
    audio: WrapAudio?,
    viewModel: WrapViewModel,
    onClose: () -> Unit,
) {
    val pages = ready.pages
    val pagerState = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    // A song picked by tapping on the top songs card replaces that card's song.
    val picked = remember { mutableStateMapOf<WrapPage, WrapSong>() }
    val context = LocalContext.current
    val view = LocalView.current
    // Each card's bubbles take their colours from the cover of the card's own song. A song the
    // user taps later doesn't change them (Kerem asked for this).
    val coverPalettes = remember { mutableStateMapOf<WrapPage, List<Color>>() }

    LaunchedEffect(ready) {
        pages.forEach { page ->
            val url = ready.songs[page]?.thumbnailUrl ?: return@forEach
            launch { coverColors(context, url)?.let { coverPalettes[page] = it } }
        }
    }

    // Each card stays at most CARD_MS, then the story moves on by itself. The timer starts over on
    // every card, and holds while a swipe is under way or the app is in the background.
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val currentPage = pagerState.currentPage
    val cardProgress = remember(currentPage) { Animatable(0f) }
    val timerRunning = lifecycleState.isAtLeast(Lifecycle.State.RESUMED) && !pagerState.isScrollInProgress
    LaunchedEffect(cardProgress, timerRunning) {
        if (!timerRunning) return@LaunchedEffect
        val left = ((1f - cardProgress.value) * CARD_MS).toInt()
        if (left > 0) cardProgress.animateTo(1f, tween(left, easing = LinearEasing))
        if (currentPage < pages.lastIndex) {
            // Runs on its own scope: the swipe pauses this timer, which must not stop the swipe.
            scope.launch { pagerState.animateScrollToPage(currentPage + 1) }
        }
    }

    LaunchedEffect(pagerState, audio) {
        var first = true
        snapshotFlow { pagerState.currentPage }.collect { index ->
            if (!first) view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            first = false
            val page = pages[index]
            audio?.play(picked[page] ?: ready.songs[page])
            pages.getOrNull(index + 1)?.let { next -> audio?.preload(ready.songs[next]) }
        }
    }

    VerticalPager(state = pagerState, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1) { index ->
        val page = pages[index]
        val layer = rememberGraphicsLayer()
        CompositionLocalProvider(
            LocalWrapActive provides (pagerState.currentPage == index),
            LocalReveal provides remember(index) { RevealOrder() },
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                layer.record { this@drawWithContent.drawContent() }
                                drawLayer(layer)
                            }.pointerInput(index) {
                                detectTapGestures { offset ->
                                    scope.launch {
                                        if (offset.x < size.width / 3f) {
                                            if (index > 0) pagerState.animateScrollToPage(index - 1)
                                        } else if (index < pages.lastIndex) {
                                            pagerState.animateScrollToPage(index + 1)
                                        }
                                    }
                                }
                            },
                ) {
                    WrapBackground(page, coverPalettes[page])
                    Column(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                                .padding(horizontal = 22.dp),
                    ) {
                        Spacer(Modifier.height(64.dp))
                        Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            PageContent(
                                page = page,
                                ready = ready,
                                viewModel = viewModel,
                                onStart = { scope.launch { pagerState.animateScrollToPage(1) } },
                                onPickSong = { song ->
                                    picked[page] = song
                                    audio?.play(song)
                                },
                                onPlayTop = {
                                    audio?.pause()
                                    onClose()
                                },
                            )
                        }
                        // Room for the share button below every card but the intro and the summary.
                        Spacer(Modifier.height(if (page.hasShareButton) 64.dp else 16.dp))
                    }
                }
                if (page.hasShareButton) {
                    // Sits outside the recorded layer, so it isn't part of the shared picture.
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.BottomStart)
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                                .padding(start = 18.dp, bottom = 14.dp)
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.2f))
                                .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                                .clickable {
                                    scope.launch {
                                        val bitmap = layer.toImageBitmap().asAndroidBitmap()
                                        shareImage(context, bitmap, "musicard-wrap-${ready.stats.year}-${page.name.lowercase()}.png")
                                    }
                                },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painterResource(R.drawable.share),
                            contentDescription = stringResource(R.string.wrap_share),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            pages.indices.forEach { i ->
                // Cards already seen are white, cards to come are gray, and the card on screen
                // fills from gray to white as its time runs out.
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = if (i < currentPage) 1f else 0.3f))
                            .drawBehind {
                                if (i == currentPage) {
                                    drawRect(Color.White, size = size.copy(width = size.width * cardProgress.value))
                                }
                            },
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.wrap_title, ready.stats.year),
                color = Color.White.copy(alpha = 0.85f),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onClose) {
                Icon(painterResource(R.drawable.close), contentDescription = stringResource(R.string.close), tint = Color.White)
            }
        }
    }
}

@Composable
private fun WrapBackground(
    page: WrapPage,
    cover: List<Color>? = null,
) {
    val target = cover ?: PageColors.getValue(page)
    val colors = target.mapIndexed { i, color -> animateColorAsState(color, tween(900), label = "wrap_bg_$i").value }
    // Only the card on screen moves; the cards kept ready on either side stay still.
    WrapBubbles(colors = colors, seed = page.ordinal, loopMs = 120_000, animated = LocalWrapActive.current)
}

@Composable
private fun Cover(
    url: String?,
    sizeDp: Int,
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier = Modifier,
) {
    AsyncImage(
        model = url?.resize(sizeDp * 3, sizeDp * 3),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier =
            modifier
                .reveal()
                .size(sizeDp.dp)
                .clip(shape)
                .background(Color.White.copy(alpha = 0.15f)),
    )
}

@Composable
private fun Label(text: String) {
    Text(
        text.uppercase(),
        color = Color.White.copy(alpha = 0.75f),
        fontSize = 12.sp,
        letterSpacing = 2.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.reveal(),
    )
}

@Composable
private fun Title(
    text: String,
    size: Int = 26,
) {
    Text(
        text,
        color = Color.White,
        fontFamily = WrapDisplayFont,
        fontSize = size.sp,
        lineHeight = (size * 1.2).sp,
        modifier = Modifier.reveal(),
    )
}

@Composable
private fun Body(
    text: String,
    alpha: Float = 0.85f,
) {
    Text(text, color = Color.White.copy(alpha = alpha), fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.reveal())
}

@Composable
private fun Panel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            modifier
                .reveal()
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color.Black.copy(alpha = 0.25f))
                .padding(12.dp),
    ) {
        CompositionLocalProvider(LocalReveal provides null) { content() }
    }
}

private fun formatNumber(value: Long): String = NumberFormat.getIntegerInstance().format(value)

@Composable
private fun durationText(ms: Long): String {
    val minutes = ms / 60_000
    return if (minutes >= 60) {
        stringResource(R.string.wrap_duration_hm, (minutes / 60).toInt(), (minutes % 60).toInt())
    } else {
        stringResource(R.string.wrap_duration_m, minutes.toInt())
    }
}

private fun dayText(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault()))

@Composable
private fun SongRow(
    rank: Int,
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    round: Boolean = false,
    modifier: Modifier = Modifier.reveal(),
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(vertical = 5.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalReveal provides null) {
        Text("$rank", color = Color.White.copy(alpha = 0.7f), fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.width(26.dp))
        Cover(thumbnailUrl, 46, if (round) CircleShape else RoundedCornerShape(10.dp))
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        }
    }
}

@Composable
private fun ColumnScope.PageContent(
    page: WrapPage,
    ready: WrapUiState.Ready,
    viewModel: WrapViewModel,
    onStart: () -> Unit,
    onPickSong: (WrapSong) -> Unit,
    onPlayTop: () -> Unit,
) {
    val stats = ready.stats
    when (page) {
        WrapPage.INTRO -> IntroPage(stats, onStart)
        WrapPage.MINUTES -> MinutesPage(stats)
        WrapPage.TOP_SONGS -> TopSongsPage(stats, onPickSong)
        WrapPage.GENRES -> GenresPage(stats)
        WrapPage.TOP_ARTIST -> TopArtistPage(stats)
        WrapPage.ALBUMS -> AlbumsPage(stats)
        WrapPage.HOURS -> HoursPage(stats)
        WrapPage.MONTHS -> MonthsPage(stats)
        WrapPage.DISCOVERIES -> DiscoveriesPage(stats)
        WrapPage.LISTENER -> ListenerPage(stats)
        WrapPage.SUMMARY -> SummaryPage(stats, viewModel, onPlayTop)
    }
}

@Composable
private fun ColumnScope.IntroPage(
    stats: WrapStats,
    onStart: () -> Unit,
) {
    val accountName by rememberPreference(AccountNameKey, "")
    val firstName = accountName.trim().substringBefore(' ')
    Spacer(Modifier.height(56.dp))
    // The launcher logo and colours the user picked in Settings > Appearance > Logo.
    val appLogo by rememberEnumPreference(AppLogoKey, defaultValue = AppLogo.SINGLE_NOTE)
    val logoTheme by rememberEnumPreference(LogoThemeKey, defaultValue = LogoTheme.BLACK)
    val (logoBackground, logoGlyph) = logoTheme.colors(isSystemInDarkTheme())
    Box(
        modifier =
            Modifier
                .reveal()
                .size(76.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(logoBackground)
                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(22.dp)),
        contentAlignment = Alignment.Center,
    ) {
        // The glyph sits in a 108dp adaptive canvas, so it's drawn larger than the tile, as launchers do.
        Icon(painterResource(appLogo.glyph), contentDescription = null, tint = logoGlyph, modifier = Modifier.requiredSize(114.dp))
    }
    Spacer(Modifier.height(10.dp))
    Label("Musicard")
    Text(
        text = "Wrap\n${stats.year}",
        color = Color.White,
        fontFamily = WrapDisplayFont,
        fontSize = 64.sp,
        lineHeight = 70.sp,
        modifier = Modifier.reveal(),
    )
    Spacer(Modifier.height(22.dp))
    Title(
        if (firstName.isNotEmpty()) stringResource(R.string.wrap_intro_greeting, firstName) else stringResource(R.string.wrap_intro_greeting_no_name),
        22,
    )
    Spacer(Modifier.height(8.dp))
    Body(stringResource(R.string.wrap_intro_subtitle))
    stats.firstDataDay?.takeIf { it.isAfter(LocalDate.of(stats.year, 2, 1)) }?.let {
        Spacer(Modifier.height(6.dp))
        Body(stringResource(R.string.wrap_intro_since, dayText(it)), alpha = 0.7f)
    }
    Spacer(Modifier.weight(1f))
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White)
                .clickable(onClick = onStart)
                .padding(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(R.string.wrap_start), color = Color(0xFF111111), fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

@Composable
private fun MinutesPage(stats: WrapStats) {
    val minutes = stats.totalMs / 60_000
    val hours = minutes / 60
    Spacer(Modifier.height(24.dp))
    Label(stringResource(R.string.wrap_minutes_label))
    Text(
        formatNumber(countUp(minutes)),
        color = Color.White,
        fontFamily = WrapDisplayFont,
        fontSize = 58.sp,
        lineHeight = 66.sp,
        maxLines = 1,
        modifier = Modifier.reveal(),
    )
    Title(stringResource(R.string.wrap_minutes_unit), 24)
    Spacer(Modifier.height(6.dp))
    Body(
        if (hours >= 24) {
            stringResource(R.string.wrap_minutes_equals, (hours / 24).toInt(), (hours % 24).toInt())
        } else {
            stringResource(R.string.wrap_minutes_equals_hours, hours.toInt())
        },
    )
    Spacer(Modifier.height(14.dp))
    val tiles =
        listOf(
            formatNumber(stats.plays.toLong()) to stringResource(R.string.wrap_stat_plays),
            formatNumber(stats.distinctSongs.toLong()) to stringResource(R.string.wrap_stat_songs),
            formatNumber(stats.distinctArtists.toLong()) to stringResource(R.string.wrap_stat_artists),
            durationText(stats.averageDailyMs) to stringResource(R.string.wrap_stat_daily),
        )
    tiles.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
            row.forEach { (value, label) ->
                Panel(Modifier.weight(1f)) {
                    Text(value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    Text(label, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                }
            }
        }
    }
    stats.topDay?.let { day ->
        Panel { Body(stringResource(R.string.wrap_top_day, dayText(day), durationText(stats.topDayMs))) }
    }
}

/**
 * The top 5 as a countdown. Each song comes in at the top and pushes the ones before it down:
 * #5, then #4 above it, and so on; #1 arrives last with its big cover, pushing the rest further
 * down, and a burst of confetti.
 */
@Composable
private fun TopSongsPage(
    stats: WrapStats,
    onPick: (WrapSong) -> Unit,
) {
    val top = stats.topSongs.take(5)
    val first = top.firstOrNull() ?: return
    val active = LocalWrapActive.current
    val step = 600L
    // How many songs are showing, counted from the bottom of the list.
    var shown by remember { mutableIntStateOf(0) }
    LaunchedEffect(active) {
        shown = 0
        if (active) {
            delay(400)
            for (count in 1..top.size) {
                shown = count
                delay(step)
            }
        }
    }
    val firstDelay = (400 + (top.size - 1) * step).toInt()
    val enterSpec = tween<IntSize>(480, easing = FastOutSlowInEasing)
    CompositionLocalProvider(LocalReveal provides null) {
        Text(
            stringResource(R.string.wrap_top_songs_label).uppercase(),
            color = Color.White.copy(alpha = 0.75f),
            fontSize = 12.sp,
            letterSpacing = 2.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.revealAt(delayMs = 100),
        )
        Spacer(Modifier.height(12.dp))
        AnimatedVisibility(
            visible = shown >= top.size,
            enter = expandVertically(enterSpec, expandFrom = Alignment.Top) + fadeIn(tween(420)) + scaleIn(tween(520), initialScale = 0.6f),
            exit = ExitTransition.None,
        ) {
            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                Box(modifier = Modifier.confetti(delayMs = firstDelay + 200).clickable { onPick(first.song) }) {
                    Cover(first.song.thumbnailUrl, 150, RoundedCornerShape(18.dp))
                }
                Spacer(Modifier.height(10.dp))
                Title(first.song.title, 24)
                Body("${first.song.artistNames} · ${stringResource(R.string.wrap_plays_count, first.plays)} · ${durationText(first.ms)}")
            }
        }
        top.drop(1).forEachIndexed { i, item ->
            val rank = i + 2
            AnimatedVisibility(
                visible = shown >= top.size - rank + 1,
                enter = expandVertically(enterSpec, expandFrom = Alignment.Top) + fadeIn(tween(420)),
                exit = ExitTransition.None,
            ) {
                SongRow(
                    rank = rank,
                    title = item.song.title,
                    subtitle = "${item.song.artistNames} · ${stringResource(R.string.wrap_plays_count, item.plays)}",
                    thumbnailUrl = item.song.thumbnailUrl,
                    modifier = Modifier,
                    onClick = { onPick(item.song) },
                )
            }
        }
    }
}

@Composable
private fun GenresPage(stats: WrapStats) {
    Spacer(Modifier.height(24.dp))
    Label(stringResource(R.string.wrap_genres_label))
    Spacer(Modifier.height(6.dp))
    Body(stringResource(R.string.wrap_genres_title))
    Title(stats.genres.first().name, 38)
    Spacer(Modifier.height(14.dp))
    val max = stats.genres.first().percent.coerceAtLeast(1)
    stats.genres.forEachIndexed { i, genre ->
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(vertical = 8.dp)) {
            Text("${i + 1}", color = Color.White.copy(alpha = 0.7f), fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.width(26.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(genre.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 5.dp)) {
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White.copy(alpha = 0.15f)),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth(genre.percent.toFloat() / max)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.White),
                        )
                    }
                    Text(
                        if (Locale.getDefault().language == "tr") "%${genre.percent}" else "${genre.percent}%",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(48.dp),
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    Panel { Body(stringResource(R.string.wrap_genres_note)) }
}

@Composable
private fun ColumnScope.TopArtistPage(stats: WrapStats) {
    val top = stats.topArtists.first()
    Label(stringResource(R.string.wrap_top_artist_label))
    Spacer(Modifier.height(14.dp))
    Cover(
        top.artist.thumbnailUrl ?: top.songs.firstOrNull()?.song?.thumbnailUrl,
        150,
        CircleShape,
        Modifier.align(Alignment.CenterHorizontally),
    )
    Spacer(Modifier.height(10.dp))
    Text(
        top.artist.name,
        color = Color.White,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    Text(
        stringResource(R.string.wrap_artist_summary, stringResource(R.string.wrap_minutes_short, formatNumber(top.ms / 60_000)), top.distinctSongs),
        color = Color.White.copy(alpha = 0.85f),
        fontSize = 14.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(10.dp))
    stats.topArtists.drop(1).forEachIndexed { i, artist ->
        SongRow(
            rank = i + 2,
            title = artist.artist.name,
            subtitle = stringResource(R.string.wrap_minutes_short, formatNumber(artist.ms / 60_000)),
            thumbnailUrl = artist.artist.thumbnailUrl ?: artist.songs.firstOrNull()?.song?.thumbnailUrl,
            round = true,
        )
    }
}

@Composable
private fun AlbumsPage(stats: WrapStats) {
    val top = stats.topAlbums.first()
    Label(stringResource(R.string.wrap_albums_label))
    Spacer(Modifier.height(12.dp))
    Cover(top.thumbnailUrl, 140, RoundedCornerShape(18.dp))
    Spacer(Modifier.height(10.dp))
    Title(top.title, 24)
    Body("${top.artistName} · ${stringResource(R.string.wrap_minutes_short, formatNumber(top.ms / 60_000))}")
    Spacer(Modifier.height(8.dp))
    stats.topAlbums.drop(1).forEachIndexed { i, album ->
        SongRow(
            rank = i + 2,
            title = album.title,
            subtitle = "${album.artistName} · ${stringResource(R.string.wrap_minutes_short, formatNumber(album.ms / 60_000))}",
            thumbnailUrl = album.thumbnailUrl,
        )
    }
}

@Composable
private fun Bars(
    values: List<Long>,
    highlighted: Set<Int>,
    height: Int,
    labels: List<String>,
) {
    val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Row(
        modifier = Modifier.fillMaxWidth().height(height.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        values.forEachIndexed { i, v ->
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight((v.toFloat() / max).coerceAtLeast(0.03f))
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(Color.White.copy(alpha = if (i in highlighted) 1f else 0.35f)),
            )
        }
    }
    Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        labels.forEach { Text(it, color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp) }
    }
}

@Composable
private fun HoursPage(stats: WrapStats) {
    val start = stats.peakHourStart ?: 0
    val titleRes =
        when (start) {
            in 5..10 -> R.string.wrap_hours_title_morning
            in 11..16 -> R.string.wrap_hours_title_afternoon
            in 17..20 -> R.string.wrap_hours_title_evening
            else -> R.string.wrap_hours_title_night
        }
    Label(stringResource(R.string.wrap_hours_label))
    Spacer(Modifier.height(6.dp))
    Title(stringResource(titleRes))
    Body(stringResource(R.string.wrap_hours_peak, "%02d:00".format(start), "%02d:00".format((start + 2) % 24)))
    Spacer(Modifier.height(14.dp))
    Bars(stats.hourMs, setOf(start, (start + 1) % 24), 140, listOf("00", "06", "12", "18", "23"))
    Spacer(Modifier.height(20.dp))
    Label(stringResource(R.string.wrap_weekdays_label))
    Spacer(Modifier.height(8.dp))
    val favorite = stats.favoriteWeekday
    Bars(
        stats.weekdayMs,
        favorite?.let { setOf(it.value - 1) } ?: emptySet(),
        60,
        DayOfWeek.entries.map { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) },
    )
    favorite?.let {
        Spacer(Modifier.height(12.dp))
        Panel { Body(stringResource(R.string.wrap_favorite_day, it.getDisplayName(TextStyle.FULL, Locale.getDefault()))) }
    }
}

@Composable
private fun MonthsPage(stats: WrapStats) {
    val locale = Locale.getDefault()
    Label(stringResource(R.string.wrap_months_label))
    Spacer(Modifier.height(6.dp))
    stats.peakMonth?.let {
        Title(stringResource(R.string.wrap_peak_month, Month.of(it).getDisplayName(TextStyle.FULL_STANDALONE, locale)))
    }
    Spacer(Modifier.height(10.dp))
    Bars(
        stats.monthMs,
        stats.peakMonth?.let { setOf(it - 1) } ?: emptySet(),
        100,
        listOf(1, 4, 7, 10, 12).map { Month.of(it).getDisplayName(TextStyle.SHORT_STANDALONE, locale) },
    )
    Spacer(Modifier.height(12.dp))
    Panel {
        Text(
            stringResource(R.string.wrap_streak_days, countUp(stats.longestStreak.days.toLong(), delayMs = 500).toInt()),
            color = Color.White,
            fontFamily = WrapDisplayFont,
            fontSize = 34.sp,
        )
        Body(stringResource(R.string.wrap_streak_text))
    }
    if (stats.seasonSongs.isNotEmpty()) {
        Spacer(Modifier.height(14.dp))
        Label(stringResource(R.string.wrap_seasons_label))
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            WrapSeason.entries.forEach { season ->
                val song = stats.seasonSongs[season] ?: return@forEach
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    AsyncImage(
                        model = song.song.thumbnailUrl?.resize(240, 240),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.15f)),
                    )
                    Text(
                        stringResource(
                            when (season) {
                                WrapSeason.WINTER -> R.string.wrap_season_winter
                                WrapSeason.SPRING -> R.string.wrap_season_spring
                                WrapSeason.SUMMER -> R.string.wrap_season_summer
                                WrapSeason.AUTUMN -> R.string.wrap_season_autumn
                            },
                        ),
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Text(song.song.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun DiscoveriesPage(stats: WrapStats) {
    Label(stringResource(R.string.wrap_discoveries_label))
    Text(
        formatNumber(countUp(stats.newSongs.toLong())),
        color = Color.White,
        fontFamily = WrapDisplayFont,
        fontSize = 58.sp,
        lineHeight = 66.sp,
        maxLines = 1,
        modifier = Modifier.reveal(),
    )
    Title(stringResource(R.string.wrap_new_songs_text), 22)
    Body(stringResource(R.string.wrap_new_artists, stats.newArtists))
    stats.newSongsRanked.firstOrNull()?.let { discovery ->
        Spacer(Modifier.height(12.dp))
        Panel {
            Body(stringResource(R.string.wrap_discovery_of_year), alpha = 0.75f)
            Spacer(Modifier.height(6.dp))
            InfoSong(
                discovery.song,
                stats.discoveryFirstPlayed?.let { stringResource(R.string.wrap_discovery_detail, dayText(it), discovery.plays) }
                    ?: discovery.song.artistNames,
            )
        }
    }
    stats.firstSong?.let { song ->
        Spacer(Modifier.height(10.dp))
        Panel {
            Body(
                stringResource(
                    R.string.wrap_first_song,
                    stats.firstSongTime?.format(DateTimeFormatter.ofPattern("d MMMM HH:mm", Locale.getDefault())) ?: "",
                ),
                alpha = 0.75f,
            )
            Spacer(Modifier.height(6.dp))
            InfoSong(song, song.artistNames)
        }
    }
    if (stats.likedCount > 0) {
        Spacer(Modifier.height(10.dp))
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.favorite), contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Body(stringResource(R.string.wrap_liked, stats.likedCount))
            }
        }
    }
}

@Composable
private fun InfoSong(
    song: WrapSong,
    subtitle: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Cover(song.thumbnailUrl, 46, RoundedCornerShape(10.dp))
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(song.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TraitBadge(
    trait: ListenerTrait,
    sizeDp: Int,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0.1f))))
                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(traitIcon(trait)), contentDescription = null, tint = Color.White, modifier = Modifier.size((sizeDp * 0.5f).dp))
    }
}

private fun traitName(trait: ListenerTrait): Int =
    when (trait) {
        ListenerTrait.NIGHT_OWL -> R.string.wrap_type_night_owl
        ListenerTrait.EARLY_BIRD -> R.string.wrap_type_early_bird
        ListenerTrait.WEEKENDER -> R.string.wrap_type_weekender
        ListenerTrait.EXPLORER -> R.string.wrap_type_explorer
        ListenerTrait.LOYAL_FAN -> R.string.wrap_type_loyal_fan
        ListenerTrait.REPEATER -> R.string.wrap_type_repeater
        ListenerTrait.MARATHONER -> R.string.wrap_type_marathoner
        ListenerTrait.STEADY -> R.string.wrap_type_steady
        ListenerTrait.GENRE_TRAVELER -> R.string.wrap_type_genre_traveler
        ListenerTrait.MUSIC_LOVER -> R.string.wrap_type_music_lover
    }

private fun combinedName(
    time: ListenerTrait,
    core: ListenerTrait,
): Int? =
    when (time to core) {
        ListenerTrait.NIGHT_OWL to ListenerTrait.EXPLORER -> R.string.wrap_type_night_owl_explorer
        ListenerTrait.EARLY_BIRD to ListenerTrait.EXPLORER -> R.string.wrap_type_early_bird_explorer
        ListenerTrait.WEEKENDER to ListenerTrait.EXPLORER -> R.string.wrap_type_weekender_explorer
        ListenerTrait.NIGHT_OWL to ListenerTrait.LOYAL_FAN -> R.string.wrap_type_night_owl_loyal_fan
        ListenerTrait.EARLY_BIRD to ListenerTrait.LOYAL_FAN -> R.string.wrap_type_early_bird_loyal_fan
        ListenerTrait.WEEKENDER to ListenerTrait.LOYAL_FAN -> R.string.wrap_type_weekender_loyal_fan
        ListenerTrait.NIGHT_OWL to ListenerTrait.REPEATER -> R.string.wrap_type_night_owl_repeater
        ListenerTrait.EARLY_BIRD to ListenerTrait.REPEATER -> R.string.wrap_type_early_bird_repeater
        ListenerTrait.WEEKENDER to ListenerTrait.REPEATER -> R.string.wrap_type_weekender_repeater
        ListenerTrait.NIGHT_OWL to ListenerTrait.MARATHONER -> R.string.wrap_type_night_owl_marathoner
        ListenerTrait.EARLY_BIRD to ListenerTrait.MARATHONER -> R.string.wrap_type_early_bird_marathoner
        ListenerTrait.WEEKENDER to ListenerTrait.MARATHONER -> R.string.wrap_type_weekender_marathoner
        ListenerTrait.NIGHT_OWL to ListenerTrait.STEADY -> R.string.wrap_type_night_owl_steady
        ListenerTrait.EARLY_BIRD to ListenerTrait.STEADY -> R.string.wrap_type_early_bird_steady
        ListenerTrait.WEEKENDER to ListenerTrait.STEADY -> R.string.wrap_type_weekender_steady
        ListenerTrait.NIGHT_OWL to ListenerTrait.GENRE_TRAVELER -> R.string.wrap_type_night_owl_genre_traveler
        ListenerTrait.EARLY_BIRD to ListenerTrait.GENRE_TRAVELER -> R.string.wrap_type_early_bird_genre_traveler
        ListenerTrait.WEEKENDER to ListenerTrait.GENRE_TRAVELER -> R.string.wrap_type_weekender_genre_traveler
        else -> null
    }

@Composable
private fun listenerTitle(profile: ListenerProfile): String {
    val secondary = profile.secondary
    if (profile.combined && secondary != null) {
        combinedName(profile.primary.trait, secondary.trait)?.let { return stringResource(it) }
    }
    return stringResource(traitName(profile.primary.trait))
}

@Composable
private fun ruleText(result: TraitResult): String {
    val percent = (result.value * 100).toInt()
    return when (result.trait) {
        ListenerTrait.NIGHT_OWL -> stringResource(R.string.wrap_rule_night_owl, percent)
        ListenerTrait.EARLY_BIRD -> stringResource(R.string.wrap_rule_early_bird, percent)
        ListenerTrait.WEEKENDER -> stringResource(R.string.wrap_rule_weekender, "%.1f".format(result.value))
        ListenerTrait.EXPLORER -> stringResource(R.string.wrap_rule_explorer, percent)
        ListenerTrait.LOYAL_FAN -> stringResource(R.string.wrap_rule_loyal_fan, percent)
        ListenerTrait.REPEATER -> stringResource(R.string.wrap_rule_repeater, percent)
        ListenerTrait.MARATHONER -> stringResource(R.string.wrap_rule_marathoner, durationText((result.value * 3_600_000).toLong()))
        ListenerTrait.STEADY -> stringResource(R.string.wrap_rule_steady, result.value.toInt())
        ListenerTrait.GENRE_TRAVELER -> stringResource(R.string.wrap_rule_genre_traveler, result.value.toInt())
        ListenerTrait.MUSIC_LOVER -> stringResource(R.string.wrap_rule_music_lover)
    }
}

@Composable
private fun ListenerPage(stats: WrapStats) {
    val profile = stats.listener
    Spacer(Modifier.height(24.dp))
    Label(stringResource(R.string.wrap_listener_label))
    Spacer(Modifier.height(18.dp))
    val badges = if (profile.combined && profile.secondary != null) listOf(profile.primary.trait, profile.secondary.trait) else listOf(profile.primary.trait)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        badges.forEachIndexed { i, trait ->
            TraitBadge(trait, 84, Modifier.revealAt(delayMs = 200 + i * 180, fromScale = 0.5f))
        }
    }
    Spacer(Modifier.height(10.dp))
    Text(
        listenerTitle(profile),
        color = Color.White,
        fontFamily = WrapDisplayFont,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        modifier = Modifier.revealAt(delayMs = 650, fromScale = 0.85f),
    )
    Spacer(Modifier.height(14.dp))
    listOfNotNull(profile.primary, profile.secondary).forEach { result ->
        Panel(Modifier.padding(bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(traitIcon(result.trait)), contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(traitName(result.trait)), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Body(ruleText(result))
        }
    }
}

private fun turkishYear(year: Int): String {
    val units = year % 10
    val tens = (year / 10) % 10
    val suffix =
        if (units != 0) {
            when (units) {
                1, 2, 7, 8 -> "de"
                3, 4, 5 -> "te"
                else -> "da"
            }
        } else {
            when (tens) {
                2, 5, 8 -> "de"
                4, 6 -> "ta"
                7 -> "te"
                else -> "da"
            }
        }
    return "$year'$suffix"
}

@Composable
private fun ColumnScope.SummaryPage(
    stats: WrapStats,
    viewModel: WrapViewModel,
    onPlayTop: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playerConnection = LocalPlayerConnection.current
    val playlistState by viewModel.playlistState.collectAsState()
    val cookie by rememberPreference(InnerTubeCookieKey, "")
    val layer = rememberGraphicsLayer()
    val colors = PageColors.getValue(WrapPage.SUMMARY)
    val playlistName =
        stringResource(
            R.string.wrap_playlist_name,
            if (Locale.getDefault().language == "tr") turkishYear(stats.year) else stats.year.toString(),
        )

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(colors))
                .padding(16.dp),
    ) {
        Label("Musicard " + stringResource(R.string.wrap_title, stats.year))
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cover(stats.topSongs.firstOrNull()?.song?.thumbnailUrl, 76, RoundedCornerShape(14.dp))
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Body(stringResource(R.string.wrap_summary_type), alpha = 0.7f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(traitIcon(stats.listener.primary.trait)), contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(listenerTitle(stats.listener), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Panel(Modifier.weight(1f)) {
                Text(stringResource(R.string.wrap_summary_minutes), color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp)
                Text(formatNumber(stats.totalMs / 60_000), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 21.sp)
            }
            stats.genres.firstOrNull()?.let { genre ->
                Panel(Modifier.weight(1f)) {
                    Text(stringResource(R.string.wrap_summary_genre), color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp)
                    Text(genre.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            SummaryList(stringResource(R.string.wrap_summary_songs), stats.topSongs.take(5).map { it.song.title }, Modifier.weight(1f))
            SummaryList(stringResource(R.string.wrap_summary_artists), stats.topArtists.take(5).map { it.artist.name }, Modifier.weight(1f))
        }
    }

    // The shared picture: a full 9:16 story, drawn off screen into a layer and never shown here.
    Box(Modifier.size(0.dp)) {
        Box(
            modifier =
                Modifier
                    .requiredSize(360.dp, 640.dp)
                    .drawWithContent { layer.record { this@drawWithContent.drawContent() } },
        ) {
            CompositionLocalProvider(LocalReveal provides null, LocalWrapActive provides true) {
                StoryImage(stats)
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black.copy(alpha = 0.25f))
                .padding(10.dp),
    ) {
        Box(
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(colors)),
            contentAlignment = Alignment.Center,
        ) {
            Text("TOP\n100", color = Color.White, fontFamily = WrapDisplayFont, fontSize = 12.sp, lineHeight = 13.sp, textAlign = TextAlign.Center)
        }
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(playlistName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(stringResource(R.string.wrap_playlist_meta, stats.topSongs.size), color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
        }
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallButton(
            text =
                stringResource(
                    when (playlistState) {
                        WrapPlaylistState.IDLE -> R.string.wrap_playlist_save
                        WrapPlaylistState.SAVING -> R.string.wrap_playlist_saving
                        WrapPlaylistState.SAVED -> R.string.wrap_playlist_saved
                    },
                ),
            modifier = Modifier.weight(1f),
        ) {
            scope.launch {
                val sync = cookie.isNotEmpty() && withContext(Dispatchers.IO) { context.isSyncEnabled() }
                viewModel.savePlaylist(playlistName, sync)
            }
        }
        SmallButton(text = stringResource(R.string.wrap_play_top), modifier = Modifier.weight(1f)) {
            scope.launch {
                val items =
                    withContext(Dispatchers.IO) {
                        val ids = stats.topSongs.map { it.song.id }
                        val byId = ids.chunked(500).flatMap { viewModel.songsByIds(it) }.associateBy { it.id }
                        ids.mapNotNull { byId[it]?.toMediaItem() }
                    }
                if (items.isNotEmpty() && playerConnection != null) {
                    onPlayTop()
                    playerConnection.playQueue(ListQueue(title = playlistName, items = items))
                }
            }
        }
    }
    Spacer(Modifier.weight(1f))
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White)
                .clickable {
                    scope.launch {
                        shareImage(context, layer.toImageBitmap().asAndroidBitmap(), "musicard-wrap-${stats.year}.png")
                    }
                }.padding(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(R.string.wrap_share), color = Color(0xFF111111), fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun SummaryList(
    title: String,
    items: List<String>,
    modifier: Modifier,
) {
    Column(modifier = modifier) {
        Text(title, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
        items.forEachIndexed { i, item ->
            Text("${i + 1}  $item", color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SmallButton(
    text: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(22.dp))
                .background(Color.White.copy(alpha = 0.18f))
                .clickable(onClick = onClick)
                .padding(vertical = 11.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun StoryImage(stats: WrapStats) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(PageColors.getValue(WrapPage.SUMMARY), start = Offset.Zero, end = Offset(900f, 1800f))),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val random = kotlin.random.Random(stats.year)
            repeat(14) {
                drawCircle(
                    Color.White.copy(alpha = 0.06f + random.nextFloat() * 0.1f),
                    (10f + random.nextFloat() * 40f) * density,
                    Offset(random.nextFloat() * size.width, random.nextFloat() * size.height),
                )
            }
        }
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 34.dp)) {
            Label("Musicard")
            Text(stringResource(R.string.wrap_title, stats.year), color = Color.White, fontFamily = WrapDisplayFont, fontSize = 40.sp)
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Cover(stats.topSongs.firstOrNull()?.song?.thumbnailUrl, 104, RoundedCornerShape(18.dp))
                Column(modifier = Modifier.padding(start = 14.dp)) {
                    Body(stringResource(R.string.wrap_summary_type), alpha = 0.75f)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(traitIcon(stats.listener.primary.trait)), contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(listenerTitle(stats.listener), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 26.sp)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Panel(Modifier.weight(1f)) {
                    Text(stringResource(R.string.wrap_summary_minutes), color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                    Text(formatNumber(stats.totalMs / 60_000), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                }
                stats.genres.firstOrNull()?.let { genre ->
                    Panel(Modifier.weight(1f)) {
                        Text(stringResource(R.string.wrap_summary_genre), color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                        Text(genre.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            StoryList(stringResource(R.string.wrap_summary_songs), stats.topSongs.take(5).map { it.song.title })
            Spacer(Modifier.height(14.dp))
            StoryList(stringResource(R.string.wrap_summary_artists), stats.topArtists.take(5).map { it.artist.name })
        }
    }
}

@Composable
private fun StoryList(
    title: String,
    items: List<String>,
) {
    Text(title, color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
    items.forEachIndexed { i, item ->
        Text(
            "${i + 1}  $item",
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

/** How long a Wrap card stays before the story moves on by itself (Kerem asked for 15 s). */
private const val CARD_MS = 15_000
