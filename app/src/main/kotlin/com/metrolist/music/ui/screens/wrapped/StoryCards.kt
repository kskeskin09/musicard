/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped

import java.util.Locale
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.ui.utils.resize
import kotlinx.coroutines.launch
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

/** One full-screen card of a story (Wrap, or a shared taste playlist's match). */
internal class StoryCard(
    /** Used in the name of the shared picture. */
    val name: String,
    /** Background colours until the song's cover has loaded, or when it has none. */
    val colors: List<Color>,
    val seed: Int,
    val song: WrapSong?,
    val hasShareButton: Boolean,
)

internal class StoryControls(
    val goTo: (Int) -> Unit,
    /** Plays another song on this card. */
    val pickSong: (WrapSong) -> Unit,
)

/**
 * The players for a story's songs. The app's own music pauses while the story is open and comes
 * back afterwards.
 */
@Composable
internal fun rememberStoryAudio(repository: WrapRepository): WrapAudio? {
    val playerConnection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()
    val audio = remember(playerConnection) { playerConnection?.let { WrapAudio(it.service, scope, repository) } }
    val lifecycleOwner = LocalLifecycleOwner.current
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
    return audio
}

@Composable
internal fun CloseButton(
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

/**
 * Full-screen cards, one under the other. Each plays its own song, shows for at most [CARD_MS]
 * and then moves on; tapping the left third goes back, the rest goes forward.
 */
@Composable
internal fun StoryCards(
    cards: List<StoryCard>,
    title: String,
    shareName: String,
    audio: WrapAudio?,
    onClose: () -> Unit,
    content: @Composable ColumnScope.(index: Int, controls: StoryControls) -> Unit,
) {
    val pagerState = rememberPagerState { cards.size }
    val scope = rememberCoroutineScope()
    // A song picked by tapping on a card replaces that card's song.
    val picked = remember { mutableStateMapOf<Int, WrapSong>() }
    val context = LocalContext.current
    val view = LocalView.current
    // Each card's bubbles take their colours from the cover of the card's own song. A song the
    // user taps later doesn't change them (Kerem asked for this).
    val coverPalettes = remember { mutableStateMapOf<Int, List<Color>>() }
    val songs = cards.map { it.song }

    LaunchedEffect(songs) {
        songs.forEachIndexed { index, song ->
            val url = song?.thumbnailUrl ?: return@forEachIndexed
            launch { coverColors(context, url)?.let { coverPalettes[index] = it } }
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
        if (currentPage < cards.lastIndex) {
            // Runs on its own scope: the swipe pauses this timer, which must not stop the swipe.
            scope.launch { pagerState.animateScrollToPage(currentPage + 1) }
        }
    }

    LaunchedEffect(pagerState, audio, songs) {
        var first = true
        snapshotFlow { pagerState.currentPage }.collect { index ->
            if (!first) view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            first = false
            audio?.play(picked[index] ?: songs[index])
            audio?.preload(songs.getOrNull(index + 1))
        }
    }

    VerticalPager(state = pagerState, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1) { index ->
        val card = cards[index]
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
                                        } else if (index < cards.lastIndex) {
                                            pagerState.animateScrollToPage(index + 1)
                                        }
                                    }
                                }
                            },
                ) {
                    StoryBackground(coverPalettes[index] ?: card.colors, card.seed)
                    Column(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                                .padding(horizontal = 22.dp),
                    ) {
                        Spacer(Modifier.height(64.dp))
                        Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            content(
                                index,
                                StoryControls(
                                    goTo = { target -> scope.launch { pagerState.animateScrollToPage(target) } },
                                    pickSong = { song ->
                                        picked[index] = song
                                        audio?.play(song)
                                    },
                                ),
                            )
                        }
                        // Room for the share button below every card but the intro and the summary.
                        Spacer(Modifier.height(if (card.hasShareButton) 64.dp else 16.dp))
                    }
                }
                if (card.hasShareButton) {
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
                                        shareImage(context, bitmap, "$shareName-${card.name}.png")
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
            cards.indices.forEach { i ->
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
                text = title,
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
internal fun StoryBackground(
    target: List<Color>,
    seed: Int,
) {
    val colors = target.mapIndexed { i, color -> animateColorAsState(color, tween(900), label = "wrap_bg_$i").value }
    // Only the card on screen moves; the cards kept ready on either side stay still.
    WrapBubbles(colors = colors, seed = seed, loopMs = 120_000, animated = LocalWrapActive.current)
}

@Composable
internal fun Cover(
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
internal fun Label(text: String) {
    Text(
        text.uppercase(Locale.getDefault()),
        color = Color.White.copy(alpha = 0.75f),
        fontSize = 12.sp,
        letterSpacing = 2.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.reveal(),
    )
}

@Composable
internal fun Title(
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
internal fun Body(
    text: String,
    alpha: Float = 0.85f,
) {
    Text(text, color = Color.White.copy(alpha = alpha), fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.reveal())
}

@Composable
internal fun Panel(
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

/** How long a card stays before the story moves on by itself (Kerem asked for 15 s). */
private const val CARD_MS = 15_000
