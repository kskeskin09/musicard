/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import sh.calvin.reorderable.ReorderableItem
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.wrapContentWidth
import com.metrolist.music.ui.component.PlayingIndicatorBox
import com.metrolist.music.ui.component.InterludeDots
import com.metrolist.music.ui.component.bottomEdgeBlur
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.playback.ShuffleMode
import com.metrolist.music.ui.utils.fadingEdge
import com.metrolist.music.extensions.metadata
import com.metrolist.music.extensions.toggleRepeatMode
import com.metrolist.music.models.MediaMetadata
import com.metrolist.music.playback.karaoke.Karaoke
import kotlinx.coroutines.launch
import com.metrolist.music.lyrics.WordTimestamp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.animation.animateColorAsState
import com.metrolist.music.utils.rememberPreference
import com.metrolist.music.utils.dataStore
import com.metrolist.music.utils.get
import com.metrolist.music.utils.safeDataStoreEdit
import com.metrolist.music.constants.RespectAgentPositioningKey
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.interaction.MutableInteractionSource
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.foundation.lazy.LazyListState
import com.metrolist.music.lyrics.lyricsTextLooksSynced
import com.metrolist.music.lyrics.LyricsUtils
import com.metrolist.music.lyrics.LyricsEntry
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.lerp
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.metrolist.music.constants.LyricStyle
import com.metrolist.music.constants.LyricStyleKey
import com.metrolist.music.constants.LyricsBlurKey
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.offset
import kotlin.math.ceil
import androidx.compose.ui.draw.blur
import com.metrolist.music.constants.LyricsTextPositionKey
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.withTransform
import com.metrolist.music.constants.PlayerHorizontalPadding
import com.metrolist.music.ui.screens.settings.LyricsPosition
import com.metrolist.music.utils.rememberEnumPreference
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.foundation.interaction.DragInteraction
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.drop

internal const val LyricsPage = 0
internal const val UpNextPage = 1

// Last page of the player's bottom card while the app runs (loaded from settings once).
private object PlayerCardPageMemory {
    var page: Int? = null
}
private val CardBottomFade = 72.dp

/**
 * Card at the bottom of the portrait player. It reaches the bottom edge of the screen.
 * Page 0 shows the synced lyrics; swiping left shows the upcoming songs at the same size.
 */
@Composable
fun PlayerBottomCard(
    mediaMetadata: MediaMetadata?,
    positionProvider: () -> Long,
    isPlayerExpanded: Boolean,
    isPlaying: Boolean,
    // The player's text color. It fades to the new song's color, so the lists read it only while
    // drawing; read any earlier, every row and line would be rebuilt on each frame of that fade.
    contentColor: () -> Color,
    isListenTogetherGuest: Boolean,
    sleepTimerEnabled: Boolean,
    onSleepTimerClick: () -> Unit,
    onLyricsMenuClick: () -> Unit,
    onOpenFullQueue: () -> Unit,
    onOpenFullLyrics: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    // Reports the shown page (LyricsPage or UpNextPage), e.g. for dragging the card open.
    onPageChanged: (Int) -> Unit = {},
    // How far the card is opened toward full screen (0..1); its corners straighten out with it.
    expandFraction: () -> Float = { 0f },
    // Distance (px) the card's top travels up while it opens.
    openTravelPx: () -> Float = { 0f },
    // Room kept free at the bottom of the fully opened card for the playback controls.
    openBottomPadding: Dp = 0.dp,
    // Height (px) at the bottom of the opened card covered by the controls panel; the lyrics and
    // the list fade out above it instead of showing behind the controls.
    openBottomCoverPx: () -> Float = { 0f },
    // Pulling down at the top of the opened lyrics / list goes back to the player.
    onPullDownClose: () -> Unit = {},
    // Opacity of the Lyrics / Up next row and its buttons; they hide with the playback controls.
    headerAlpha: () -> Float = { 1f },
    // Whether the opened lyrics stopped following the song after a manual scroll.
    followState: LyricsFollowState? = null,
    // Opens the song menu for a song in the Up next list.
    onQueueSongMoreClick: (androidx.media3.common.Timeline.Window) -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // The card is removed while the player is collapsed to the mini player, so the last chosen
    // page (mini lyrics or mini Up next) is kept here and in settings, and shown again on reopen.
    val initialPage =
        remember {
            (
                PlayerCardPageMemory.page
                    ?: context.dataStore.get(com.metrolist.music.constants.PlayerCardPageKey, LyricsPage)
            ).coerceIn(LyricsPage, UpNextPage)
        }
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { 2 })
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val playerConnection = LocalPlayerConnection.current
    val currentLyrics = playerConnection?.currentLyrics?.collectAsStateWithLifecycle()?.value
    var showSourceDialog by remember { mutableStateOf(false) }
    if (showSourceDialog && mediaMetadata != null) {
        com.metrolist.music.ui.menu.LyricsSourceDialog(
            mediaMetadata = mediaMetadata,
            currentProvider = currentLyrics?.provider,
            onDismiss = { showSourceDialog = false },
        )
    }
    val latestOnPageChanged by rememberUpdatedState(onPageChanged)
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            latestOnPageChanged(page)
            if (PlayerCardPageMemory.page != page) {
                PlayerCardPageMemory.page = page
                context.safeDataStoreEdit { it[com.metrolist.music.constants.PlayerCardPageKey] = page }
            }
        }
    }
    val headerColor = contentColor()
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    // The opening is read only while measuring and drawing: reading it here would rebuild the whole
    // card (both pages, every row) on every frame of the drag.
    val latestExpandFraction by rememberUpdatedState(expandFraction)
    val fullyOpen by remember { derivedStateOf { latestExpandFraction() >= 1f } }

    Column(
        modifier =
            modifier
                .cardFrame(contentColor) { expandFraction().coerceIn(0f, 1f) },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    // Opened, the row moves down below the art and title header and stays usable.
                    .layout { measurable, constraints ->
                        val top = ((statusTop + OpenHeaderHeight) * expandFraction().coerceIn(0f, 1f)).roundToPx()
                        val placeable = measurable.measure(constraints.offset(vertical = -top))
                        layout(placeable.width, placeable.height + top) { placeable.place(0, top) }
                    }
                    // While the row hides it gives its height to the lyrics below, so they move up
                    // into its place, and it slides down a little as it fades.
                    .layout { measurable, constraints ->
                        val a = headerAlpha().coerceIn(0f, 1f)
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, (placeable.height * a).roundToInt()) { placeable.place(0, 0) }
                    }.padding(start = 18.dp, end = 16.dp, top = CardHeaderTopPadding)
                    .height(CardHeaderRowHeight)
                    .graphicsLayer {
                        val a = headerAlpha()
                        alpha = a
                        translationY = (1f - a) * 10.dp.toPx()
                        // Hidden, the row is moved away so it doesn't catch touches.
                        if (a == 0f) translationY = -100_000f
                    },
        ) {
            listOf(R.string.lyrics, R.string.up_next).forEachIndexed { page, label ->
                val selected = pagerState.currentPage == page
                Text(
                    text = stringResource(label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = headerColor.copy(alpha = if (selected) 1f else 0.5f),
                    maxLines = 1,
                    softWrap = false,
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { coroutineScope.launch { pagerState.animateScrollToPage(page) } }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                )
                if (page == LyricsPage) Spacer(Modifier.width(8.dp))
            }

            Spacer(Modifier.weight(1f))

            // Both pages have the same number of buttons, so these stay in place and only change.
            Crossfade(targetState = pagerState.currentPage, label = "cardActions") { page ->
                if (page == LyricsPage) {
                    LyricsActions(contentColor = headerColor, onMoreClick = onLyricsMenuClick)
                } else {
                    UpNextActions(
                        contentColor = headerColor,
                        isListenTogetherGuest = isListenTogetherGuest,
                        sleepTimerEnabled = sleepTimerEnabled,
                        onSleepTimerClick = onSleepTimerClick,
                        onMoreClick = onMoreClick,
                    )
                }
            }
        }

        // Where the opened lyrics come from; tap to pick another source. On its own line under the
        // buttons, as next to them there is only room for a few letters.
        val opening by remember { derivedStateOf { latestExpandFraction() > 0f } }
        val provider = currentLyrics?.provider
        if (opening && pagerState.currentPage == LyricsPage && provider != null && provider != "Unknown") {
            Text(
                text = provider,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = headerColor.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .align(Alignment.End)
                        // Comes with the opening card, and hides with the row above.
                        .layout { measurable, constraints ->
                            val shown = expandFraction().coerceIn(0f, 1f) * headerAlpha().coerceIn(0f, 1f)
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, (placeable.height * shown).roundToInt()) { placeable.place(0, 0) }
                        }.graphicsLayer {
                            val a = (expandFraction() * 2f - 1f).coerceIn(0f, 1f) * headerAlpha()
                            alpha = a
                            if (a == 0f) translationY = -100_000f
                        }.padding(end = 16.dp, top = 4.dp, bottom = 2.dp)
                        .widthIn(max = 220.dp)
                        .clip(RoundedCornerShape(50))
                        .background(headerColor.copy(alpha = 0.12f))
                        .clickable { showSourceDialog = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        // The vocal slider slides open over the small lyrics. Opened, it is above the progress bar
        // instead (see Player.kt), so its place here closes while the card opens.
        val isKaraokeOn by Karaoke.isOn.collectAsStateWithLifecycle()
        KaraokePanel(
            visible = isKaraokeOn && pagerState.currentPage == LyricsPage && !fullyOpen,
            songId = mediaMetadata?.id,
            contentColor = headerColor,
            modifier =
                Modifier
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val closed = 1f - expandFraction().coerceIn(0f, 1f)
                        val placeable = measurable.measure(constraints)
                        val height = (placeable.height * closed).roundToInt()
                        layout(placeable.width, height) { placeable.place(0, height - placeable.height) }
                    }.graphicsLayer { alpha = (1f - expandFraction() * 2f).coerceIn(0f, 1f) }
                    .padding(horizontal = 24.dp),
        )

        val pullDownConnection = rememberPullDownToClose(enabled = { expandFraction() >= 1f }, onClose = onPullDownClose)
        // The Up next list's bottom edge follows the Edge effect setting (Blackout, Blur or
        // Nothing); the lyrics keep their own fade and blur settings.
        val oldEdgeBlackout by rememberPreference(com.metrolist.music.constants.MiniPlayerBlackoutKey, true)
        val oldEdgeBlur by rememberPreference(com.metrolist.music.constants.MiniPlayerBlurKey, false)
        val edgeEffect by rememberEnumPreference(
            com.metrolist.music.constants.MiniPlayerEdgeEffectKey,
            com.metrolist.music.constants.MiniPlayerEdgeEffect.fromOld(oldEdgeBlackout, oldEdgeBlur),
        )
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
        ) { page ->
            val pageEdge =
                if (page == LyricsPage) com.metrolist.music.constants.MiniPlayerEdgeEffect.BLACKOUT else edgeEffect
            // Tapping the lyrics or swiping up on either page opens its full-screen view.
            // Dragging the card up is handled by the player around the card, which stays put
            // while the card grows (see BottomSheetPlayer).
            val pageVisible by remember(page) {
                derivedStateOf { page == pagerState.settledPage || pagerState.isScrollInProgress }
            }
            // The lyrics skip the way in between while they are out of sight: they stay as they
            // are until the card has fully opened or closed.
            val settledFraction = remember { floatArrayOf(0f) }
            val lyricsFraction by remember {
                derivedStateOf {
                    val at = latestExpandFraction()
                    if (at <= 0f || at >= 1f) settledFraction[0] = at
                    if (pageVisible) at else settledFraction[0]
                }
            }
            val cardBottomFadePx = with(LocalDensity.current) { CardBottomFade.toPx() }
            val pageModifier =
                Modifier
                    .fillMaxSize()
                    // Lyrics and the up-next list fade out toward the bottom of the card (and, once
                    // opened, under the header at the top). This is a single gradient mask drawn
                    // with the page, much cheaper than a real blur.
                    .bottomEdgeBlur(
                        // Not for the page that is out of sight.
                        enabled =
                            pageEdge == com.metrolist.music.constants.MiniPlayerEdgeEffect.BLUR &&
                                pageVisible,
                        moving = { latestExpandFraction().let { it > 0f && it < 1f } },
                        startFromBottomPx = { openBottomCoverPx() + cardBottomFadePx },
                    ).graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        if (pageEdge != com.metrolist.music.constants.MiniPlayerEdgeEffect.BLACKOUT) return@drawWithContent
                        // Fades out toward the bottom: over the card's last 72 dp when small, and
                        // just above the controls panel once opened.
                        val cover = openBottomCoverPx()
                        val fadePx = CardBottomFade.toPx()
                        val end = size.height - cover
                        drawRect(
                            brush =
                                Brush.verticalGradient(
                                    0f to Color.Black,
                                    1f to Color.Transparent,
                                    startY = end - fadePx,
                                    endY = end,
                                ),
                            blendMode = BlendMode.DstIn,
                        )
                    }.nestedScroll(pullDownConnection)
            when (page) {
                LyricsPage ->
                    Box(
                        modifier =
                            pageModifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onOpenFullLyrics,
                            ),
                    ) {
                        InlineLyricsView(
                            mediaMetadata = mediaMetadata,
                            showLyrics = isPlayerExpanded && pagerState.currentPage == LyricsPage,
                            positionProvider = positionProvider,
                            compactColor = contentColor,
                            isPlaying = isPlaying,
                            isVisible = { pageVisible },
                            expandFraction = { lyricsFraction },
                            openBottomPadding = openBottomPadding,
                            followState = followState,
                        )
                        TouchShieldUnderControls(openBottomCoverPx)
                    }

                else ->
                    Box(modifier = pageModifier) {
                        Column {
                            NextChangeLine(contentColor)
                            UpNextList(
                                contentColor = contentColor,
                                isListenTogetherGuest = isListenTogetherGuest,
                                expandFraction = expandFraction,
                                isVisible = { pageVisible },
                                openBottomPadding = openBottomPadding,
                                // The card's header takes part of the way it opens.
                                openGrowthPx = {
                                    with(density) { openTravelPx() - (statusTop + OpenHeaderHeight).toPx() }
                                        .coerceAtLeast(0f)
                                },
                                onSongMoreClick = onQueueSongMoreClick,
                            )
                        }
                        TouchShieldUnderControls(openBottomCoverPx)
                    }
            }
        }
    }
}

/** On its own, so the color fade of a new song doesn't rebuild the list below it. */
@Composable
private fun NextChangeLine(contentColor: () -> Color) {
    NextChangeStatus(
        contentColor = contentColor(),
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
    )
}

/**
 * The card's background, thin border and rounded top corners, which straighten out as it opens.
 */
private fun Modifier.cardFrame(
    contentColor: () -> Color,
    fraction: () -> Float,
): Modifier =
    graphicsLayer {
        val corner = 28.dp * (1f - fraction())
        shape = RoundedCornerShape(topStart = corner, topEnd = corner)
        clip = true
    }.drawWithContent {
        drawRect(contentColor().copy(alpha = 0.08f))
        drawContent()
        val line = 1.dp.toPx()
        val outer = CornerRadius(28.dp.toPx() * (1f - fraction()))
        val inner = CornerRadius((outer.x - line).coerceAtLeast(0f))
        val border =
            Path().apply {
                fillType = PathFillType.EvenOdd
                addRoundRect(RoundRect(Rect(0f, 0f, size.width, size.height), topLeft = outer, topRight = outer))
                addRoundRect(
                    RoundRect(Rect(line, line, size.width - line, size.height - line), topLeft = inner, topRight = inner),
                )
            }
        drawPath(border, contentColor().copy(alpha = 0.10f))
    }

/**
 * The opened lyrics and list carry on under the playback controls, hidden by the fade. This
 * covers that strip so a tap next to the progress bar or between the buttons doesn't reach a song
 * or line nobody can see; the last tappable row is the faded one just above the controls.
 * Touches are only taken, not consumed, so dragging the player keeps working.
 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.TouchShieldUnderControls(coverPx: () -> Float) {
    Box(
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .layout { measurable, constraints ->
                    val h = coverPx().roundToInt().coerceIn(0, constraints.maxHeight)
                    val placeable =
                        measurable.measure(androidx.compose.ui.unit.Constraints.fixed(constraints.maxWidth, h))
                    layout(constraints.maxWidth, h) { placeable.place(0, 0) }
                }.pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent()
                    }
                },
    )
}

@Composable
private fun UpNextActions(
    contentColor: Color,
    isListenTogetherGuest: Boolean,
    sleepTimerEnabled: Boolean,
    onSleepTimerClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val shuffleMode by playerConnection.shuffleMode.collectAsStateWithLifecycle(ShuffleMode.OFF)
    val repeatMode by playerConnection.repeatMode.collectAsStateWithLifecycle()

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerPillButton(
            icon = if (shuffleMode == ShuffleMode.TEMPO) R.drawable.player_shuffle_tempo else R.drawable.player_shuffle,
            contentDescription = stringResource(shuffleMode.label),
            active = shuffleMode != ShuffleMode.OFF,
            enabled = !isListenTogetherGuest,
            contentColor = contentColor,
            onClick = playerConnection.service::cycleShuffleMode,
        )
        PlayerPillButton(
            icon = if (repeatMode == Player.REPEAT_MODE_ONE) R.drawable.player_repeat_one else R.drawable.player_repeat,
            contentDescription = null,
            active = repeatMode != Player.REPEAT_MODE_OFF,
            enabled = !isListenTogetherGuest,
            contentColor = contentColor,
            onClick = { playerConnection.player.toggleRepeatMode() },
        )
        PlayerPillButton(
            icon = R.drawable.player_sleep,
            contentDescription = stringResource(R.string.sleep_timer),
            active = sleepTimerEnabled,
            enabled = !isListenTogetherGuest,
            contentColor = contentColor,
            onClick = onSleepTimerClick,
        )
        PlayerPillButton(
            icon = R.drawable.player_more,
            contentDescription = stringResource(R.string.more_options),
            active = false,
            enabled = true,
            contentColor = contentColor,
            onClick = onMoreClick,
        )
    }
}

/**
 * Small round toggle. Inactive it is a faint tint of [contentColor]; active it is filled with
 * [contentColor] and the icon takes the background color.
 */
@Composable
fun PlayerPillButton(
    icon: Int,
    contentDescription: String?,
    active: Boolean,
    enabled: Boolean,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeIconColor: Color = Color.Black.copy(alpha = 0.75f),
    size: Dp = 34.dp,
    iconSize: Dp = 18.dp,
) {
    val background by animateColorAsState(
        targetValue = if (active) contentColor.copy(alpha = 0.92f) else contentColor.copy(alpha = 0.12f),
        label = "pillBackground",
    )
    val iconColor by animateColorAsState(
        targetValue = if (active) activeIconColor else contentColor,
        label = "pillIcon",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(size)
                .clip(CircleShape)
                .background(background)
                .clickable(enabled = enabled, onClick = onClick)
                .alpha(if (enabled) 1f else 0.4f),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            tint = iconColor,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun UpNextList(
    contentColor: () -> Color,
    isListenTogetherGuest: Boolean,
    expandFraction: () -> Float,
    // False while the lyrics page is shown instead.
    isVisible: () -> Boolean = { true },
    openBottomPadding: Dp,
    // How much taller (px) this list is in the opened card than in the small one.
    openGrowthPx: () -> Float = { 0f },
    onSongMoreClick: (androidx.media3.common.Timeline.Window) -> Unit = {},
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val queueWindows by playerConnection.queueWindows.collectAsStateWithLifecycle()
    val currentWindowIndex by playerConnection.currentWindowIndex.collectAsStateWithLifecycle()
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsStateWithLifecycle()

    // The last few played songs and the current one sit above the next song; the list opens
    // with the next song at the top, and scrolling up shows the ones before it.
    val hasCurrent = currentWindowIndex in queueWindows.indices
    val historyStart = if (hasCurrent) (currentWindowIndex - UpNextHistoryCount).coerceAtLeast(0) else 0
    val shown =
        remember(queueWindows, currentWindowIndex) {
            if (hasCurrent) queueWindows.subList(historyStart, queueWindows.size) else queueWindows
        }
    // Index (in [shown]) of the next song: everything above it is history plus the current song.
    val nextIndex = if (hasCurrent) currentWindowIndex - historyStart + 1 else 0

    if (shown.isEmpty()) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(WindowInsets.navigationBars.asPaddingValues()),
        ) {
            Text(
                text = stringResource(R.string.up_next_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor().copy(alpha = 0.7f),
            )
        }
        return
    }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = nextIndex.coerceAtMost(shown.lastIndex))
    // When the song changes, the new next song slides back to the top.
    val currentKey: Any? = if (hasCurrent) queueWindows[currentWindowIndex].uid else null
    val nextKey: Any? = shown.getOrNull(nextIndex)?.uid
    val appliedCurrent = remember { arrayOf(currentKey) }
    LaunchedEffect(currentKey) {
        if (appliedCurrent[0] == currentKey) return@LaunchedEffect
        appliedCurrent[0] = currentKey
        val target = nextIndex.coerceIn(0, shown.lastIndex)
        // Nobody sees the slide while the lyrics are shown.
        if (isVisible()) listState.glideTo(target) { 0 } else listState.requestScrollToItem(target)
    }
    // A lazy list keeps its place by song. When the order changes under the same song (shuffle,
    // a song added or removed), the list must show the new next song, not follow the old one.
    val seenKeys = remember { arrayOf(currentKey, nextKey) }
    SideEffect {
        if (seenKeys[0] == currentKey && seenKeys[1] != nextKey) {
            listState.requestScrollToItem(nextIndex.coerceIn(0, shown.lastIndex))
        }
        seenKeys[0] = currentKey
        seenKeys[1] = nextKey
    }
    // Holding a song picks it up; dropping it moves it in the queue. While dragging, the list
    // shows the moved order; the player is updated once the song is dropped.
    var dragOrder by remember { mutableStateOf<List<androidx.media3.common.Timeline.Window>?>(null) }
    var dragMove by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val displayed = dragOrder ?: shown
    val reorderState =
        sh.calvin.reorderable.rememberReorderableLazyListState(lazyListState = listState) { from, to ->
            // Only upcoming songs can be moved, and only among themselves.
            if (to.index < nextIndex || from.index < nextIndex) return@rememberReorderableLazyListState
            val list = (dragOrder ?: shown).toMutableList()
            list.add(to.index, list.removeAt(from.index))
            dragOrder = list
            dragMove = (dragMove?.first ?: from.index) to to.index
        }
    // After looking around (for example up at the songs played before), the list goes back to the
    // next song when the card is made small again or after five seconds without a touch.
    val latestExpandFraction by rememberUpdatedState(expandFraction)
    val upNextOpen by remember { derivedStateOf { latestExpandFraction() >= 1f } }
    val nextTarget by rememberUpdatedState(nextIndex.coerceIn(0, shown.lastIndex))
    LaunchedEffect(listState, upNextOpen) {
        if (!upNextOpen) {
            if (listState.firstVisibleItemIndex != nextTarget || listState.firstVisibleItemScrollOffset != 0) {
                listState.glideTo(nextTarget) { 0 }
            }
            return@LaunchedEffect
        }
        // The slide back is itself a scroll, so it runs on its own: it must not be cancelled by
        // the scrolling it starts (which is what kept the list from coming back before).
        var waiting: kotlinx.coroutines.Job? = null
        var gliding = false
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (gliding) return@collect
            waiting?.cancel()
            if (!scrolling) {
                waiting =
                    launch {
                        delay(AutoReturnMillis)
                        // Not while a song is being held to move it.
                        if (reorderState.isAnyItemDragging) return@launch
                        if (listState.firstVisibleItemIndex != nextTarget || listState.firstVisibleItemScrollOffset != 0) {
                            gliding = true
                            try {
                                listState.glideTo(nextTarget) { 0 }
                            } finally {
                                gliding = false
                            }
                        }
                    }
            }
        }
    }

    LaunchedEffect(reorderState.isAnyItemDragging) {
        if (reorderState.isAnyItemDragging) return@LaunchedEffect
        val move = dragMove
        if (move != null) {
            val fromWindow = shown.getOrNull(move.first)
            val toWindow = shown.getOrNull(move.second)
            if (fromWindow != null && toWindow != null && move.first != move.second) {
                val player = playerConnection.player
                if (!player.shuffleModeEnabled) {
                    player.moveMediaItem(fromWindow.firstPeriodIndex, toWindow.firstPeriodIndex)
                } else {
                    val order = queueWindows.map { it.firstPeriodIndex }.toMutableList()
                    val fromPos = historyStart + move.first
                    val toPos = historyStart + move.second
                    if (fromPos in order.indices && toPos in order.indices) {
                        order.add(toPos, order.removeAt(fromPos))
                        player.setShuffleOrder(
                            androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder(order.toIntArray(), System.currentTimeMillis()),
                        )
                    }
                }
            }
        }
        dragMove = null
        dragOrder = null
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val openness = remember { { latestExpandFraction().coerceIn(0f, 1f) } }
    val latestGrowth by rememberUpdatedState(openGrowthPx)
    // The songs that come into view while the card opens are prepared beforehand, one per frame
    // once the player has settled. Opening then only uncovers them instead of building them.
    var preparedRows by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        delay(PrepareRowsAfterMillis)
        while (preparedRows < MaxPreparedRows) {
            androidx.compose.runtime.withFrameNanos { }
            preparedRows++
        }
    }
    val upcomingCount by rememberUpdatedState(shown.size - nextIndex)
    // Whether the list was measured at its opened height, see below.
    val prepared = remember { booleanArrayOf(false) }
    val listPadding =
        remember(navBottom, openBottomPadding) {
            CardListPadding(
                side = 8.dp,
                top = { 4.dp },
                bottom = {
                    if (prepared[0]) openBottomPadding else lerp(12.dp + navBottom, openBottomPadding, openness())
                },
            )
        }
    val currentOnMore by rememberUpdatedState(onSongMoreClick)
    val latestOnMore = remember { { window: androidx.media3.common.Timeline.Window -> currentOnMore(window) } }
    LazyColumn(
        state = listState,
        // Scrollable only once the card is fully opened; in the small card it just shows what's next.
        userScrollEnabled = upNextOpen,
        contentPadding = listPadding,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier =
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .layout { measurable, constraints ->
                    val height = constraints.maxHeight
                    val openHeight = height + (latestGrowth() * (1f - openness())).roundToInt()
                    val rowHeight = UpNextRowHeight.toPx()
                    // With too few songs left to fill the opened list, the songs before them move
                    // in from above as it grows, so its height has to follow the card.
                    val fills = upcomingCount * rowHeight + openBottomPadding.toPx() >= openHeight
                    prepared[0] = fills
                    val listHeight =
                        if (fills) minOf(openHeight, height + (preparedRows * rowHeight).roundToInt()) else height
                    val placeable = measurable.measure(constraints.copy(minHeight = listHeight, maxHeight = listHeight))
                    layout(placeable.width, height) { placeable.place(0, 0) }
                },
    ) {
        itemsIndexed(
            items = displayed,
            key = { _, window -> "${window.uid}_${window.firstPeriodIndex}" },
        ) { index, window ->
            val latest = window.mediaItem.metadata ?: return@itemsIndexed
            // The same song often comes back as a new object when the song or the queue changes.
            // Keeping the first one lets rows that look the same be skipped.
            val held = remember { arrayOf(latest) }
            if (held[0] != latest) held[0] = latest
            val latestWindow = rememberUpdatedState(window)
            val isCurrent = hasCurrent && index == nextIndex - 1
            val upcoming = index >= nextIndex
            ReorderableItem(
                state = reorderState,
                key = "${window.uid}_${window.firstPeriodIndex}",
                enabled = upcoming && !isListenTogetherGuest,
            ) { isDragging ->
                UpNextItem(
                    metadata = held[0],
                    window = latestWindow,
                    contentColor = contentColor,
                    isListenTogetherGuest = isListenTogetherGuest,
                    isCurrent = isCurrent,
                    isPlaying = isCurrent && isPlaying,
                    played = hasCurrent && index < nextIndex - 1,
                    removable = upcoming && !isListenTogetherGuest && !isDragging,
                    dragging = isDragging,
                    openness = openness,
                    dragModifier =
                        if (upcoming && !isListenTogetherGuest && upNextOpen) {
                            Modifier.longPressDraggableHandle()
                        } else {
                            Modifier
                        },
                    onMoreClick = latestOnMore,
                )
            }
        }
    }
}

/** One song of the Up next list; skipped as long as nothing about it changes. */
@Composable
private fun UpNextItem(
    metadata: MediaMetadata,
    window: androidx.compose.runtime.State<androidx.media3.common.Timeline.Window>,
    contentColor: () -> Color,
    isListenTogetherGuest: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    played: Boolean,
    removable: Boolean,
    dragging: Boolean,
    openness: () -> Float,
    dragModifier: Modifier,
    onMoreClick: (androidx.media3.common.Timeline.Window) -> Unit,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    SwipeToRemoveBox(
        enabled = removable,
        contentColor = contentColor,
        onRemove = {
            val player = playerConnection.player
            val at = window.value.firstPeriodIndex
            if (at in 0 until player.mediaItemCount && player.getMediaItemAt(at).mediaId == window.value.mediaItem.mediaId) {
                player.removeMediaItem(at)
            }
        },
    ) {
        UpNextRow(
            metadata = metadata,
            contentColor = contentColor,
            enabled = !isListenTogetherGuest && !isCurrent,
            isCurrent = isCurrent,
            isPlaying = isPlaying,
            openness = openness,
            played = played,
            dragging = dragging,
            dragModifier = dragModifier,
            onMoreClick = if (isListenTogetherGuest) null else { { onMoreClick(window.value) } },
            onClick = {
                val castHandler = runCatching { playerConnection.service.castConnectionHandler }.getOrNull()
                if (castHandler != null && castHandler.isCasting.value) {
                    val navigated = castHandler.navigateToMediaIfInQueue(window.value.mediaItem.mediaId)
                    if (!navigated) playerConnection.player.seekToDefaultPosition(window.value.firstPeriodIndex)
                } else {
                    playerConnection.player.seekToDefaultPosition(window.value.firstPeriodIndex)
                    playerConnection.player.playWhenReady = true
                }
            },
        )
    }
}

/**
 * Swipe an upcoming song to the left to take it out of the queue. Like the swipe that adds a song
 * to the queue: a pill grows out of the uncovered side, first its icon, then its label once the
 * swipe is far enough to count, with a tick at that point. Let go there and the row slides out.
 */
@Composable
private fun SwipeToRemoveBox(
    enabled: Boolean,
    contentColor: () -> Color,
    onRemove: () -> Unit,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val offset = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val widthPx = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val threshold = with(density) { 150.dp.toPx() }
    val maxDrag = with(density) { 190.dp.toPx() }
    val gapPx = with(density) { 12.dp.toPx() }
    var armed by remember { mutableStateOf(false) }
    val latestOnRemove by rememberUpdatedState(onRemove)

    fun dragBy(delta: Float) {
        offset.floatValue = (offset.floatValue + delta).coerceIn(-maxDrag, 0f)
        val nowArmed = -offset.floatValue >= threshold
        if (nowArmed != armed) {
            armed = nowArmed
            if (nowArmed) view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

    fun settle() {
        val remove = -offset.floatValue >= threshold
        armed = false
        scope.launch {
            androidx.compose.animation.core.animate(
                initialValue = offset.floatValue,
                targetValue = if (remove) -widthPx.intValue.toFloat() else 0f,
                animationSpec = tween(if (remove) 180 else 300),
            ) { value, _ -> offset.floatValue = value }
            if (remove) latestOnRemove()
        }
    }

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .onSizeChanged { widthPx.intValue = it.width }
                // Only a swipe to the left belongs to the row. A swipe to the right is left
                // untouched so the Lyrics / Up next pager gets it and goes back to the lyrics
                // (a plain draggable took every sideways swipe on a song, so once on Up next the
                // only way back was outside the list).
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var started = false
                        val slop =
                            awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                                if (over < 0f || offset.floatValue < 0f) {
                                    change.consume()
                                    started = true
                                    dragBy(over)
                                }
                            }
                        if (slop == null || !started) return@awaitEachGesture
                        horizontalDrag(slop.id) { change ->
                            dragBy(change.positionChange().x)
                            change.consume()
                        }
                        settle()
                    }
                },
    ) {
        val value = -offset.floatValue
        if (value > 0f) {
            val pillWidthPx = (value - gapPx * 2).coerceAtLeast(0f)
            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier.matchParentSize().padding(horizontal = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier =
                        Modifier
                            .width(with(density) { pillWidthPx.toDp() })
                            .height(44.dp)
                            .clip(RoundedCornerShape(50))
                            .background(contentColor().copy(alpha = 0.92f)),
                ) {
                    if (pillWidthPx > with(density) { 28.dp.toPx() }) {
                        Icon(
                            painter = painterResource(R.drawable.delete),
                            contentDescription = null,
                            tint = Color.Black.copy(alpha = 0.75f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    androidx.compose.animation.AnimatedVisibility(visible = value >= threshold * 0.8f) {
                        Text(
                            text = stringResource(R.string.remove_from_queue),
                            color = Color.Black.copy(alpha = 0.75f),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationX = offset.floatValue },
        ) {
            content()
        }
    }
}

private const val UpNextHistoryCount = 10

// One song in the Up next list with the space to the next one: 44 dp cover, 6 dp above and below.
private val UpNextRowHeight = 58.dp
private const val PrepareRowsAfterMillis = 700L
private const val MaxPreparedRows = 14

/**
 * The card gets a little wider while it opens (12 dp on each side, see BottomSheetPlayer). The
 * song texts take that room in a few steps, so they aren't laid out again on every frame.
 */
private fun Modifier.widenInSteps(openness: () -> Float): Modifier =
    layout { measurable, constraints ->
        val at = openness()
        val grown = (12.dp.toPx() * at).roundToInt() * 2
        val left = if (at >= 1f) 0 else grown % 6.dp.roundToPx().coerceAtLeast(1)
        val width = (constraints.maxWidth - left).coerceAtLeast(0)
        val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
        layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(0, 0) }
    }

@Composable
private fun UpNextRow(
    metadata: MediaMetadata,
    contentColor: () -> Color,
    enabled: Boolean,
    onClick: () -> Unit,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    openness: () -> Float = { 1f },
    played: Boolean = false,
    dragging: Boolean = false,
    dragModifier: Modifier = Modifier,
    onMoreClick: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .then(
                    when {
                        dragging -> Modifier.background(contentColor().copy(alpha = 0.16f))
                        // No tint on the playing row: scrolled just past it, its edge showed as a
                        // faint line at the top of the list. The moving bars on its cover remain.
                        else -> Modifier
                    },
                ).then(dragModifier)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .alpha(if (played) 0.6f else 1f),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp)),
        ) {
            AsyncImage(
                model = metadata.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (isCurrent) {
                // The same three moving bars as everywhere else a song is playing.
                PlayingIndicatorBox(
                    isActive = true,
                    playWhenReady = isPlaying,
                    color = Color.White,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.4f)),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f).widenInSteps(openness)) {
            BasicText(
                text = metadata.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = { contentColor() },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                text = metadata.artists.joinToString { it.name },
                style = MaterialTheme.typography.bodyMedium,
                color = { contentColor().copy(alpha = 0.7f) },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onMoreClick != null) {
            androidx.compose.material3.IconButton(
                onClick = onMoreClick,
                modifier = Modifier.size(40.dp),
            ) {
                androidx.compose.foundation.Image(
                    painter = painterResource(R.drawable.more_vert),
                    contentDescription = null,
                    modifier =
                        Modifier.size(22.dp).graphicsLayer {
                            colorFilter = ColorFilter.tint(contentColor().copy(alpha = 0.8f))
                        },
                )
            }
        }
    }
}

/**
 * Small-screen lyrics for the bottom card: the current line bold and bright, the others dimmed.
 * Word/syllable timed lines light up word by word, and duet agents (v1/v2) align left/right
 * like in the full lyrics view.
 *
 * While the card is opened toward full screen ([expandFraction] 0..1) the text grows and moves
 * toward the size, spacing and position it has in the full-screen lyrics, so the two views
 * line up when one fades into the other.
 */
@Composable
fun CompactLyrics(
    lyrics: String,
    positionProvider: () -> Long,
    // Read only while drawing, as it fades when the song changes.
    color: () -> Color,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    // False while another page is shown instead; the lyrics then keep up without animating.
    isVisible: () -> Boolean = { true },
    expandFraction: () -> Float = { 0f },
    openBottomPadding: Dp = 0.dp,
    followState: LyricsFollowState? = null,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val currentSong by playerConnection.currentSong.collectAsStateWithLifecycle()
    val lyricsOffset = currentSong?.song?.lyricsOffset ?: 0
    val respectAgentPositioning by rememberPreference(RespectAgentPositioningKey, true)
    val lyricsTextPosition by rememberEnumPreference(LyricsTextPositionKey, LyricsPosition.CENTER)
    val modern = rememberEnumPreference(LyricStyleKey, LyricStyle.CLASSIC).value == LyricStyle.MODERN
    // "Enlarge current line in mini lyrics": off keeps the current line at the size of the others
    // (still bold and bright).
    val enlargeCurrent by rememberPreference(com.metrolist.music.constants.MiniLyricsEnlargeCurrentKey, true)
    val lyricsBlurPreference by rememberPreference(LyricsBlurKey, false)
    val lyricsBlur = lyricsBlurPreference && !com.metrolist.music.utils.LocalBatterySaver.current.blur
    val lyricsBlurKeepNeighbors by rememberPreference(com.metrolist.music.constants.LyricsBlurKeepNeighborsKey, true)
    val lyricsBlurStrength by rememberPreference(com.metrolist.music.constants.LyricsBlurStrengthKey, 1f)
    val parsed = rememberParsedLyrics(lyrics)
    val synced = parsed.synced
    val allLines = parsed.lines
    val lines = remember(allLines) { allLines.filter { it.text.isNotBlank() } }
    // Romanized lines ("Romanize current track" in the lyrics menu, languages from the lyrics
    // settings), worked out in the background like the full lyrics view does.
    val romanizeList by rememberPreference(com.metrolist.music.constants.LyricsRomanizeList, "")
    val romanizeCyrillicByLine by rememberPreference(com.metrolist.music.constants.LyricsRomanizeCyrillicByLineKey, false)
    val romanizeLanguages =
        remember(romanizeList) {
            if (romanizeList.isEmpty()) {
                com.metrolist.music.ui.screens.settings.defaultList
            } else {
                romanizeList.split(",").mapNotNull { entry ->
                    val parts = entry.split(":")
                    if (parts.size == 2) parts[0] to parts[1].toBoolean() else null
                }
            }.filter { it.second }.map { it.first }
        }
    val romanizeOn = currentSong?.romanizeLyrics == true && romanizeLanguages.isNotEmpty()
    LaunchedEffect(lines, romanizeOn, romanizeLanguages, romanizeCyrillicByLine) {
        if (!romanizeOn) {
            lines.forEach { it.romanizedTextFlow.value = null }
            return@LaunchedEffect
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            lines.forEach { entry ->
                entry.romanizedTextFlow.value =
                    LyricsUtils.romanize(
                        text = parsed.text,
                        line = entry.text,
                        enabledLanguages = romanizeLanguages,
                        romanizeCyrillicByLine = romanizeCyrillicByLine,
                    )?.takeIf { it.isNotBlank() && it != entry.text }
            }
        }
    }
    // Instrumental breaks, found the same way as in the full lyrics view.
    val gaps = remember(allLines, synced) { if (synced) findInterludes(allLines) else emptyList() }
    val cardItems =
        remember(lines, gaps) {
            buildList {
                lines.indices.forEach { index ->
                    add(CompactItem.Line(index))
                    gaps.filter { it.afterLine == index }.forEach { add(CompactItem.Dots(it)) }
                }
            }
        }
    val hasWordTimings = remember(lines) { lines.any { !it.words.isNullOrEmpty() } }
    // AI translation (the switch in the lyrics menu) works on these lines too.
    CompactLyricsTranslations(lines)

    var position by remember { mutableLongStateOf(positionProvider() + lyricsOffset) }
    val activeGap by remember(gaps) {
        derivedStateOf { gaps.firstOrNull { position >= it.startMs && position <= it.endMs - InterludeEndLeadMs } }
    }
    if (synced) {
        LaunchedEffect(lines, isPlaying, lyricsOffset) {
            // The player's position only changes in steps (about every 100 ms), which made the word
            // sweep move in jerks. While playing, the position is carried forward with the frame
            // clock between those steps, so the sweep moves on every frame.
            var lastSample = Long.MIN_VALUE
            var anchorPos = 0L
            var anchorFrameMs = 0L
            while (isActive) {
                // While the audio output changes the song is held for a moment; the lyrics wait too.
                val smooth =
                    isPlaying && isVisible() && (hasWordTimings || activeGap != null) &&
                        !com.metrolist.music.ui.component.AudioOutputChoice.switching.value
                if (smooth) {
                    androidx.compose.runtime.withFrameMillis { frameMs ->
                        val sample = positionProvider() + lyricsOffset
                        if (sample != lastSample) {
                            lastSample = sample
                            anchorPos = sample
                            anchorFrameMs = frameMs
                        }
                        val predicted = anchorPos + (frameMs - anchorFrameMs).coerceIn(0L, 400L)
                        // Never step back a little when a fresh sample lands behind the estimate;
                        // a real seek (a bigger jump) is followed at once.
                        position =
                            if (predicted < position && position - predicted < 250L) position else predicted
                    }
                } else {
                    lastSample = Long.MIN_VALUE
                    position = positionProvider() + lyricsOffset
                    // While paused it still notices a seek (for example back to the start).
                    val wait = if (!isPlaying) 250L else 150L
                    if (isVisible()) {
                        delay(wait)
                    } else {
                        // Up to date at once when the lyrics come into view.
                        kotlinx.coroutines.withTimeoutOrNull(wait) { snapshotFlow { isVisible() }.first { it } }
                    }
                }
            }
        }
    }
    val currentIndex by remember(lines, synced, gaps) {
        derivedStateOf {
            if (!synced) return@derivedStateOf -1
            // The dots leave a moment before the next line starts; in that moment the next line is
            // already the current one, so the line before the break doesn't light up again.
            val endingGap = gaps.firstOrNull { position > it.endMs - InterludeEndLeadMs && position < it.endMs }
            if (endingGap != null) {
                (endingGap.afterLine + 1).coerceAtMost(lines.lastIndex)
            } else {
                // A background line shares its main line's start, so the main line stays the
                // current one and keeps its word-by-word sweep.
                LyricsUtils.findCurrentMainLineIndex(lines, position)
            }
        }
    }

    // During a break the dots move to the top, otherwise the current line does.
    val scrollTarget by remember(cardItems) {
        derivedStateOf {
            val gap = activeGap
            if (gap != null) {
                cardItems.indexOfFirst { it is CompactItem.Dots && it.gap == gap }
            } else if (currentIndex < 0) {
                // Before the first line (for example right after going back to the start): the
                // top of the lyrics, without waiting for the first line to begin.
                if (cardItems.isEmpty()) -1 else 0
            } else {
                cardItems.indexOfFirst { it is CompactItem.Line && it.index == currentIndex }
            }
        }
    }

    // The opening is read only while measuring and drawing, never here: rebuilding every line on
    // every frame made dragging the card open stutter.
    val latestExpandFraction by rememberUpdatedState(expandFraction)
    val openness = remember { { latestExpandFraction().coerceIn(0f, 1f) } }
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val windowHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    // Where the full-screen lyrics put their lines, measured from the top of this list once the
    // card covers the screen: the first line near the top, the current line 35% down.
    // Opened, the list starts below the art header and the Lyrics / Up next row; the current
    // line sits about a third of the way down the visible lyrics.
    val fullLyricsHeight = windowHeight - statusTop - OpenHeaderHeight - CardHeaderHeight - openBottomPadding
    val fullAnchorDrop = (fullLyricsHeight * FullLyricsAnchorRatio).coerceAtLeast(0.dp)
    // How far below the top of the list the current line sits (0 in the small card).
    val anchorPx = { with(density) { (fullAnchorDrop * openness()).roundToPx() } }

    val listState = rememberLazyListState()
    // Fully opened, the lyrics can be scrolled and tapped. While the user scrolls, following the
    // song pauses until the re-sync button is tapped.
    val interactive by remember { derivedStateOf { openness() >= 1f } }
    val atRest = remember { derivedStateOf { openness().let { it <= 0f || it >= 1f } } }
    // Shared with the player, which shows the re-sync button above the controls.
    val follow = followState ?: remember { LyricsFollowState() }
    var followPaused by follow::paused
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect {
            if (it is DragInteraction.Start) followPaused = true
        }
    }
    val appliedAnchor = remember { intArrayOf(0) }
    FollowAnchor(anchorPx) { anchor ->
        if (anchor != appliedAnchor[0]) {
            appliedAnchor[0] = anchor
            if (scrollTarget >= 0) listState.requestScrollToItem(scrollTarget, -anchor)
        }
    }
    LaunchedEffect(interactive) {
        if (!interactive) followPaused = false
    }
    // After the user scrolls the lyrics, they find the current line again by themselves once the
    // list has been left alone for five seconds.
    // In the player, the follow state is shared and the lyrics come back together with the hiding
    // controls, five seconds after the last touch, so this timer is only for other callers.
    LaunchedEffect(followPaused) {
        if (!followPaused || followState != null) return@LaunchedEffect
        snapshotFlow { listState.isScrollInProgress }.collectLatest { scrolling ->
            if (!scrolling) {
                delay(AutoReturnMillis)
                followPaused = false
            }
        }
    }
    val returning = remember { booleanArrayOf(false) }
    if (followPaused) returning[0] = true
    LaunchedEffect(scrollTarget, followPaused) {
        if (scrollTarget < 0 || followPaused) return@LaunchedEffect
        if (!isVisible()) {
            returning[0] = false
            listState.requestScrollToItem(scrollTarget, -appliedAnchor[0])
            return@LaunchedEffect
        }
        val visible = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == scrollTarget }
        if (returning[0]) {
            // Back from the user's own scrolling: a quick glide that slows down as it arrives.
            returning[0] = false
            listState.glideTo(scrollTarget) { appliedAnchor[0] }
        } else if (visible != null) {
            // A visible slide (a little slower than the default), like the full lyrics view. The
            // lines grow and shrink while it runs, so each frame aims at where the line is now.
            listState.scroll {
                var done = 0f
                Animatable(0f).animateTo(1f, tween(LineScrollMillis, easing = FastOutSlowInEasing)) {
                    val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == scrollTarget }
                    if (item != null && done < 1f) {
                        val remaining = (item.offset - appliedAnchor[0]).toFloat()
                        scrollBy(remaining * ((value - done) / (1f - done)))
                    }
                    done = value
                }
            }
        } else {
            listState.animateScrollToItem(scrollTarget, -appliedAnchor[0])
        }
        // The card may have been dragged meanwhile; make sure the line ends where it belongs.
        val settled = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == scrollTarget }
        if (settled == null || settled.offset != appliedAnchor[0]) {
            listState.requestScrollToItem(scrollTarget, -appliedAnchor[0])
        }
    }

    val typography = MaterialTheme.typography
    val compactStyles =
        remember(typography, enlargeCurrent) {
            val shared =
                TextStyle(
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    lineHeightStyle =
                        LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.Both,
                        ),
                )
            CompactStyles(
                active =
                    (if (enlargeCurrent) typography.titleLarge else typography.bodyLarge)
                        .copy(fontWeight = FontWeight.Bold)
                        .merge(shared),
                inactive = typography.bodyLarge.copy(fontWeight = FontWeight.Medium).merge(shared),
                background = typography.bodyMedium.copy(fontStyle = FontStyle.Italic).merge(shared),
            )
        }
    val preferredBias =
        when (lyricsTextPosition) {
            LyricsPosition.LEFT -> -1f
            LyricsPosition.CENTER -> 0f
            LyricsPosition.RIGHT -> 1f
        }

    val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()

    // Height of the lyrics area. Below the last line there is always enough empty room for it to
    // reach the current-line spot (the top in the small card, about a third down when opened), so
    // the last lines keep moving up like the others and the lines already sung leave the view
    // instead of staying visible above them.
    val viewportHeightPx = remember { intArrayOf(0) }
    val listPadding =
        remember(density, navBottom, openBottomPadding, fullAnchorDrop) {
            val top = { lerp(2.dp, 8.dp, openness()) }
            CardListPadding(
                top = top,
                bottom = {
                    val endRoom = with(density) { (viewportHeightPx[0] - anchorPx()).toDp() } - top()
                    maxOf(lerp(16.dp + navBottom, openBottomPadding, openness()), endRoom)
                },
            )
        }

    Box(modifier = modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        userScrollEnabled = interactive,
        contentPadding = listPadding,
        modifier =
            Modifier
                .fillMaxSize()
                // Noted before the list is measured, which uses it for the room below the last line.
                .layout { measurable, constraints ->
                    viewportHeightPx[0] = constraints.maxHeight
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                },
    ) {
        items(cardItems) { item ->
            when (item) {
                is CompactItem.Dots -> {
                    val gap = item.gap
                    val agent = gap.nextAgent.takeIf { respectAgentPositioning }
                    val compactBias =
                        when (agent) {
                            "v2" -> 1f
                            "v1000" -> 0f
                            else -> -1f
                        }
                    val fullBias =
                        when (agent) {
                            "v1" -> -1f
                            "v2" -> 1f
                            "v1000" -> 0f
                            else -> preferredBias
                        }
                    AnimatedVisibility(
                        visible = activeGap == gap,
                        enter = expandVertically() + fadeIn(),
                        exit = fadeOut() + shrinkVertically(),
                        modifier =
                            Modifier
                                .layout { measurable, constraints ->
                                    val side = cardSidePadding(openness()).roundToPx()
                                    val placeable = measurable.measure(constraints.offset(horizontal = -2 * side))
                                    layout(constraints.maxWidth, placeable.height) { placeable.place(side, 0) }
                                }.fillMaxWidth(),
                    ) {
                        val fraction = openness()
                        val progress =
                            ((position - gap.startMs).toFloat() / (gap.endMs - InterludeEndLeadMs - gap.startMs).coerceAtLeast(1L))
                                .coerceIn(0f, 1f)
                        InterludeDots(
                            progress = progress,
                            positionMs = position,
                            color = color(),
                            dotSize = lerp(10.dp, 14.dp, fraction),
                            modifier =
                                Modifier
                                    .padding(top = lerp(8.dp, 34.dp, fraction), bottom = lerp(8.dp, 18.dp, fraction))
                                    .fillMaxWidth()
                                    .wrapContentWidth(BiasAlignment.Horizontal(lerp(compactBias, fullBias, fraction))),
                        )
                    }
                }

                is CompactItem.Line -> {
                    val index = item.index
                    val line = lines[index]
                    // While the card opens the text is laid out only at a few sizes (steps) and
                    // scaled in between, so a frame costs a redraw instead of new text layouts.
                    val step by remember(index) { derivedStateOf { lineStep(openness(), index) } }
                    // Background vocals light up together with the line they belong to.
                    // Derived, so a change of line rebuilds only the two lines it is about.
                    val active by remember(index, lines, gaps, synced) {
                        derivedStateOf {
                            synced && activeGap == null &&
                                (index == currentIndex || (line.isBackground && LyricsUtils.isPairedBackground(lines, index, currentIndex)))
                        }
                    }
                    val agent = line.agent.takeIf { respectAgentPositioning }
                    val compactBias =
                        when {
                            line.isBackground -> 0f
                            agent == "v2" -> 1f
                            agent == "v1000" -> 0f
                            else -> -1f
                        }
                    val fullBias =
                        when {
                            agent == "v1" -> -1f
                            agent == "v2" -> 1f
                            agent == "v1000" -> 0f
                            line.isBackground -> 0f
                            else -> preferredBias
                        }
                    val biasAt: (Float) -> Float = { lerp(compactBias, fullBias, it) }
                    val textAlign =
                        when (if (step < 0.5f) compactBias else fullBias) {
                            -1f -> TextAlign.Start
                            1f -> TextAlign.End
                            else -> TextAlign.Center
                        }
                    // The line that becomes current grows and brightens smoothly (and the previous
                    // one shrinks back), instead of switching size at once.
                    val activenessState = animateFloatAsState(
                        targetValue = if (active) 1f else 0f,
                        animationSpec = tween(LineScrollMillis, easing = FastOutSlowInEasing),
                        label = "lineActiveness",
                    )
                    // Like the opening of the card: laid out at a few sizes and scaled in between.
                    val level by remember(activenessState) {
                        derivedStateOf { ceil(activenessState.value * LevelSteps) / LevelSteps }
                    }
                    val moving =
                        remember(activenessState) {
                            derivedStateOf { !atRest.value || activenessState.value.let { it > 0f && it < 1f } }
                        }
                    // The full-screen lyrics draw every line bold at this size.
                    val fullSize = if (line.isBackground) FullLyricsTextSize * 0.7f else FullLyricsTextSize
                    val compactStyleAt: (Float) -> TextStyle = { level ->
                        when {
                            line.isBackground -> compactStyles.background
                            else -> lerp(compactStyles.inactive, compactStyles.active, level)
                        }
                    }
                    // The line's style at a given activeness (0 = like the other lines, 1 = current).
                    val styleAt: (Float) -> TextStyle = { level ->
                        val compactStyle = compactStyleAt(level)
                        if (step == 0f) {
                            compactStyle
                        } else {
                            lerp(
                                compactStyle,
                                compactStyle.copy(
                                    fontSize = fullSize.sp,
                                    lineHeight = (fullSize * FullLyricsLineSpacing).sp,
                                    letterSpacing = (-0.5).sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                step,
                            )
                        }
                    }
                    val style = styleAt(level)
                    val compactDim = if (line.isBackground) 0.4f else 0.5f
                    val fullDim = {
                        when {
                            line.isBackground -> 0.5f
                            // Modern: every other line shares one soft gray.
                            modern -> 0.34f
                            !synced -> 0.2f
                            // Before the first line, an empty "current line" sits just above it, so
                            // the first line reads as the next one and the rest fade as usual.
                            else ->
                                when (abs(index - currentIndex)) {
                                    0, 1, 2 -> 0.2f
                                    3 -> 0.15f
                                    4 -> 0.1f
                                    else -> 0.08f
                                }
                        }
                    }
                    val dimAlpha = { lerp(compactDim, fullDim(), openness()) }
                    // Lyrics blur: lines get softer the farther they are from the current one. It
                    // switches off while the lyrics no longer follow the song (after a manual
                    // scroll) and comes back once they are re-synced.
                    // Only the change of line is animated. Opening the card applies at once, so
                    // the blur is at its full level the moment the lyrics grow, instead of
                    // lagging behind the growing text.
                    val blurOn = lyricsBlur && synced && !followPaused
                    val away = {
                        activeGap.let { gap ->
                            // During a break the dots count as the current line, so one line
                            // above and one below them stay clear, like around a sung line.
                            if (gap != null) {
                                if (index <= gap.afterLine) gap.afterLine - index + 1 else index - gap.afterLine
                            } else {
                                abs(index - currentIndex)
                            }
                        }
                    }
                    // Opened, the text is much larger, so the same look needs a wider blur. The
                    // lines right next to the current one stay easy to read unless that is
                    // switched off in the settings.
                    val blurRadius =
                        if (!lyricsBlur) {
                            null
                        } else {
                            rememberLineBlur(index, step, lyricsBlurStrength) {
                                if (!blurOn) {
                                    Offset.Zero
                                } else {
                                    val steps = away()
                                    val small = LyricsBlurStep.value * steps.coerceAtMost(LyricsBlurMaxSteps)
                                    val keep = steps <= 1 && lyricsBlurKeepNeighbors
                                    Offset(small, if (keep) small else small * FullLyricsBlurScale)
                                }
                            }
                        }
                    val words = line.words
                    // Word-timed lines show the same text whether they are sweeping or not, so a
                    // line that stops being current never wraps differently once its fade ends.
                    val shownText = remember(line) { if (words.isNullOrEmpty()) line.text else wordsLineText(words) }
                    // While a line grows or shrinks, its text can wrap onto one more (or one less)
                    // row at some point, which made its height, and every line after it, jump in
                    // the middle of the slide: the new line overshot and slid back. The height now
                    // moves evenly from the size the line has at rest to the size it ends with.
                    val rowWidth = remember { intArrayOf(0) }
                    val textModifier =
                        Modifier
                            .fillMaxWidth()
                            .wrapContentWidth(BiasAlignment.Horizontal(biasAt(step)))
                            .noteWidth(rowWidth)
                    val heightBetween: ((Int, Float) -> Float)? =
                        if (line.isBackground) {
                            null
                        } else {
                            { width, at ->
                                val within = androidx.compose.ui.unit.Constraints(maxWidth = width)
                                val rest = textMeasurer.measure(shownText, styleAt(0f), constraints = within).size.height
                                val current = textMeasurer.measure(shownText, styleAt(1f), constraints = within).size.height
                                rest + (current - rest) * at
                            }
                        }
                    val topGap: (Float) -> Dp = {
                        lerp(5.dp, if (line.isBackground) 0.dp else FullLineGap + 12.dp, it)
                    }
                    val bottomGap: (Float) -> Dp = { lerp(5.dp, if (line.isBackground) 2.dp else 12.dp, it) }
                    val sweeping = synced && !words.isNullOrEmpty() && (active || level > 0f)
                    val textAlpha = {
                        if (!synced) 1f else dimAlpha().let { it + (1f - it) * activenessState.value }
                    }
                    Box(
                        modifier =
                            Modifier
                                .growWithCard(
                                    step = step,
                                    openness = openness,
                                    moving = { moving.value },
                                    textSizeAt = { active, at ->
                                        lerp(compactStyleAt(active).fontSize.value, fullSize, at)
                                    },
                                    level = level,
                                    levelNow = { activenessState.value },
                                    heightBetween = heightBetween,
                                    // The current line grows a touch in the opened lyrics (where all
                                    // lines share one size): noticeable, but not obvious.
                                    growAt = { active, at -> if (modern) 1f else 1f + 0.045f * active * at },
                                    topGap = topGap,
                                    bottomGap = bottomGap,
                                    biasAt = biasAt,
                                    textWidth = rowWidth,
                                    // The sweeping line has its own two shades, drawn in the text.
                                    alpha = if (sweeping) null else textAlpha,
                                )
                                .lineBlur(blurRadius)
                                .then(
                                    if (interactive && synced) {
                                        // Tapping a line jumps the song there.
                                        Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                playerConnection.player.seekTo((line.time - lyricsOffset).coerceAtLeast(0L))
                                                followPaused = false
                                            }
                                    } else {
                                        Modifier
                                    },
                                ).padding(
                                    top = topGap(step),
                                    bottom = bottomGap(step),
                                ),
                    ) {
                        // A line that stops being current keeps its word fill while it fades, so
                        // the part not sung yet never lights up for a moment.
                        if (sweeping && words != null) {
                            SweepingWordsLine(
                                words = words,
                                sungAlpha = { if (active) 1f else activenessState.value },
                                positionMsProvider = { position },
                                color = color,
                                dimAlpha = dimAlpha,
                                style = style,
                                textAlign = textAlign,
                                liftSungPart = modern,
                                modifier = textModifier,
                            )
                        } else {
                            BasicText(
                                text = shownText,
                                style = style.copy(textAlign = textAlign),
                                // While the line grows or moves, its layer carries the opacity.
                                color = { if (moving.value) color() else color().copy(alpha = textAlpha()) },
                                modifier = textModifier,
                            )
                        }
                    }
                    // Under the line: its romanized form, then its translation.
                    val romanized by line.romanizedTextFlow.collectAsStateWithLifecycle()
                    romanized?.let { text ->
                        val romanizedWidth = remember { intArrayOf(0) }
                        BasicText(
                            text = text,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = lerp(14f, 18f, step).sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = textAlign,
                            ),
                            color = { color().copy(alpha = if (active) 0.8f else 0.5f) },
                            modifier =
                                Modifier
                                    .growWithCard(
                                        step = step,
                                        openness = openness,
                                        moving = { !atRest.value },
                                        textSizeAt = { _, at -> lerp(14f, 18f, at) },
                                        bottomGap = { lerp(2.dp, 4.dp, it) },
                                        biasAt = biasAt,
                                        textWidth = romanizedWidth,
                                    ).fillMaxWidth()
                                    // Blurred together with its own line.
                                    .lineBlur(blurRadius)
                                    .wrapContentWidth(BiasAlignment.Horizontal(biasAt(step)))
                                    .noteWidth(romanizedWidth)
                                    .padding(bottom = lerp(2.dp, 4.dp, step)),
                        )
                    }
                    val translated by line.translatedTextFlow.collectAsStateWithLifecycle()
                    translated?.takeIf { it.isNotBlank() }?.let { text ->
                        val translatedWidth = remember { intArrayOf(0) }
                        BasicText(
                            text = text,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = lerp(14f, 18f, step).sp, textAlign = textAlign),
                            color = { color().copy(alpha = if (active) 0.75f else 0.5f) },
                            modifier =
                                Modifier
                                    .growWithCard(
                                        step = step,
                                        openness = openness,
                                        moving = { !atRest.value },
                                        textSizeAt = { _, at -> lerp(14f, 18f, at) },
                                        bottomGap = { lerp(4.dp, 8.dp, it) },
                                        biasAt = biasAt,
                                        textWidth = translatedWidth,
                                    ).fillMaxWidth()
                                    // Blurred together with its own line.
                                    .lineBlur(blurRadius)
                                    .wrapContentWidth(BiasAlignment.Horizontal(biasAt(step)))
                                    .noteWidth(translatedWidth)
                                    .padding(bottom = lerp(4.dp, 8.dp, step)),
                        )
                    }
                }
            }
        }
    }
    }
}

private const val AutoReturnMillis = 5000L

/** Side margin of the lyrics, from the small card (0) to the opened one (1). */
private fun cardSidePadding(at: Float): Dp = lerp(24.dp, PlayerHorizontalPadding, at)

/** List padding that follows the card while it opens; it is read only when the list is measured. */
private class CardListPadding(
    private val side: Dp = 0.dp,
    private val top: () -> Dp,
    private val bottom: () -> Dp,
) : PaddingValues {
    override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp = side

    override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp = side

    override fun calculateTopPadding(): Dp = top()

    override fun calculateBottomPadding(): Dp = bottom()
}

/**
 * Hands on where the current line sits, before this frame's layout, so the lines follow the finger
 * without lagging. On its own, so that only this runs again on every frame.
 */
@Composable
private fun FollowAnchor(
    anchorPx: () -> Int,
    onAnchor: (Int) -> Unit,
) {
    val anchor = anchorPx()
    SideEffect { onAnchor(anchor) }
}

// Sizes a line's text is laid out at while the card opens (besides the small one).
private const val LineSteps = 5

/**
 * The step (0..1) a line is laid out at when the card is opened by [openness]. Rounded up, so in
 * between the text is scaled down a little and stays sharp. Neighbouring lines change step at
 * slightly different moments, which spreads the work over several frames.
 */
private fun lineStep(
    openness: Float,
    index: Int,
): Float =
    when {
        openness <= 0f -> 0f
        openness >= 1f -> 1f
        else -> ceil((openness - (index % 4) * 0.012f).coerceAtLeast(0f) * LineSteps) / LineSteps
    }

/** Keeps the width of the text itself for [growWithCard]. */
private fun Modifier.noteWidth(into: IntArray): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        into[0] = placeable.width
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }

/**
 * Shows a lyric line that is laid out at [step] and [level] at the exact size and place it has when
 * the card is opened by [openness] and the line is [levelNow] current. In between, the finished line
 * is kept as a picture and only scaled and moved. Gaps, side margin and position in the row follow
 * exactly.
 */
private fun Modifier.growWithCard(
    step: Float,
    openness: () -> Float,
    // Whether the card or the line is on its way; the line is a picture then, with [alpha] on it.
    moving: () -> Boolean,
    // Text size when the line is this much current (0..1) and the card this far open.
    textSizeAt: (Float, Float) -> Float,
    level: Float = 0f,
    levelNow: () -> Float = { 0f },
    // Text height for a row width while the line is on its way to being current. The text can wrap
    // onto one more (or one less) row then; the height still moves evenly from start to end, or
    // every line after it would jump.
    heightBetween: ((Int, Float) -> Float)? = null,
    growAt: (Float, Float) -> Float = { _, _ -> 1f },
    topGap: (Float) -> Dp = { 0.dp },
    bottomGap: (Float) -> Dp,
    biasAt: (Float) -> Float,
    textWidth: IntArray,
    alpha: (() -> Float)? = null,
): Modifier =
    layout { measurable, constraints ->
        val at = openness()
        val active = levelNow()
        val still = !moving()
        val innerWidth = (constraints.maxWidth - 2 * cardSidePadding(step).roundToPx()).coerceAtLeast(0)
        val bleedX = LineBlurBleed.roundToPx()
        val bleedY = LineLayerBleed.roundToPx()
        val placeable =
            measurable.measure(androidx.compose.ui.unit.Constraints.fixedWidth(innerWidth + 2 * bleedX))
        val innerHeight = placeable.height - 2 * bleedY
        val grow = growAt(active, at)
        if (still && grow == 1f) {
            return@layout layout(constraints.maxWidth, innerHeight) {
                // In a layer at rest too: a line that got its layer only when it starts to move could
                // miss from that one frame.
                placeable.placeWithLayer(cardSidePadding(step).roundToPx() - bleedX, -bleedY) {}
            }
        }
        // Whole pixels at both ends of the way, where the line has to sit exactly as when it rests.
        val exact = at <= 0f || at >= 1f
        val side = cardSidePadding(at).let { if (exact) it.roundToPx().toFloat() else it.toPx() }
        val top = topGap(at).let { if (exact) it.roundToPx().toFloat() else it.toPx() }
        val bottom = bottomGap(at).let { if (exact) it.roundToPx().toFloat() else it.toPx() }
        val size = textSizeAt(active, at)
        val scale = if (still) 1f else size / textSizeAt(level, step)
        val drawnHeight = (innerHeight - topGap(step).roundToPx() - bottomGap(step).roundToPx()) * scale
        val textHeight =
            if (heightBetween != null && active > 0f && active < 1f) {
                heightBetween(innerWidth, active) * size / textSizeAt(active, step)
            } else {
                drawnHeight
            }
        val height = (textHeight + top + bottom).roundToInt()
        layout(constraints.maxWidth, height) {
            placeable.placeWithLayer(0, 0) {
                val rowWidth = constraints.maxWidth - 2 * side
                val stepLeft = (biasAt(step) + 1f) / 2f * (innerWidth - textWidth[0])
                val left = side + (biasAt(at) + 1f) / 2f * (rowWidth - textWidth[0] * scale)
                val x = left - (bleedX + stepLeft) * scale
                val y = top + (textHeight - drawnHeight) / 2f - (bleedY + topGap(step).roundToPx()) * scale
                // Grows around the middle of the line, at the side its text is aligned to.
                val pivotX = side + (biasAt(at) + 1f) / 2f * rowWidth
                val pivotY = height / 2f
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                scaleX = scale * grow
                scaleY = scale * grow
                translationX = pivotX + (x - pivotX) * grow
                translationY = pivotY + (y - pivotY) * grow
                this.alpha = if (still) 1f else alpha?.invoke() ?: 1f
                // Without [alpha] the line is redrawn on every frame, so a picture of it is no use, and
                // turning into one could make it miss from a frame.
                compositingStrategy =
                    if (still || alpha == null) CompositingStrategy.Auto else CompositingStrategy.Offscreen
            }
        }
        // Room around the line inside its picture, so its blur isn't cut off.
    }.padding(horizontal = LineBlurBleed, vertical = LineLayerBleed)

// Sizes a line's text is laid out at while it becomes the current one (besides the resting one).
private const val LevelSteps = 4

private class ParsedLyrics(
    val text: String,
    val synced: Boolean,
    val lines: List<LyricsEntry>,
)

private fun parseCardLyrics(text: String): ParsedLyrics {
    val synced = lyricsTextLooksSynced(text)
    val lines =
        if (synced) {
            LyricsUtils.parseLyrics(text)
        } else {
            text.lines().filter { it.isNotBlank() }.map { LyricsEntry(0L, it.trim()) }
        }
    return ParsedLyrics(text, synced, lines)
}

/**
 * The lines of [lyrics]. When the song changes, they are read in the background, so the animations
 * of the new song don't have to wait for them.
 */
@Composable
private fun rememberParsedLyrics(lyrics: String): ParsedLyrics {
    var parsed by remember { mutableStateOf(parseCardLyrics(lyrics)) }
    LaunchedEffect(lyrics) {
        if (parsed.text != lyrics) {
            parsed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { parseCardLyrics(lyrics) }
        }
    }
    return parsed
}

/**
 * Blur radius of a line. [target] gives it for the small (x) and the opened card (y) in dp; only a
 * change of that is animated. It moves in small steps, since every new radius blurs the line again.
 */
@Composable
private fun rememberLineBlur(
    index: Int,
    step: Float,
    strength: Float,
    target: () -> Offset,
): () -> Dp {
    val latestTarget by rememberUpdatedState(target)
    val radii = remember(index) { Animatable(target(), Offset.VectorConverter) }
    LaunchedEffect(radii) {
        snapshotFlow { latestTarget() }.collectLatest {
            radii.animateTo(it, tween(LineScrollMillis, easing = FastOutSlowInEasing))
        }
    }
    val radius =
        remember(radii, step, strength) {
            derivedStateOf {
                val now = radii.value.let { lerp(it.x, it.y, step) } * strength
                if (radii.isRunning) (now / LineBlurStep).roundToInt() * LineBlurStep else now
            }
        }
    return remember(radius) { { radius.value.dp } }
}

private const val LineBlurStep = 0.4f

/** A word-timed line's text, built the same way [SweepingWordsLine] builds it. */
private fun wordsLineText(words: List<WordTimestamp>): String =
    buildString {
        words.forEach { word ->
            append(word.text)
            if (word.hasTrailingSpace) append(' ')
        }
    }

/** Quick at first, slowing down as it arrives. */
private val GlideEasing = androidx.compose.animation.core.CubicBezierEasing(0.15f, 0.85f, 0.25f, 1f)

/**
 * Slides the list so that item [index] ends [anchorPx] below the top: fast at first, then slowing
 * to a stop. Each frame aims at where the item is now (sizes may change while it runs), and an
 * item that is off screen is reached by an estimate that sharpens once it comes into view.
 */
private suspend fun LazyListState.glideTo(
    index: Int,
    millis: Int = 520,
    anchorPx: () -> Int,
) {
    scroll {
        var done = 0f
        Animatable(0f).animateTo(1f, tween(millis, easing = GlideEasing)) {
            if (done < 1f) {
                val remaining = distanceTo(index, anchorPx())
                scrollBy(remaining * ((value - done) / (1f - done)))
            }
            done = value
        }
    }
    val settled = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    if (settled == null || settled.offset != anchorPx()) requestScrollToItem(index, -anchorPx())
}

private fun LazyListState.distanceTo(
    index: Int,
    anchorPx: Int,
): Float {
    val info = layoutInfo
    val items = info.visibleItemsInfo
    items.firstOrNull { it.index == index }?.let { return (it.offset - anchorPx).toFloat() }
    if (items.isEmpty()) return 0f
    val average = items.sumOf { it.size }.toFloat() / items.size + info.mainAxisItemSpacing
    val reference = if (index < items.first().index) items.first() else items.last()
    return reference.offset + (index - reference.index) * average - anchorPx
}

/** Whether the opened lyrics stopped following the song because the user scrolled them. */
@Stable
class LyricsFollowState {
    var paused by mutableStateOf(false)
}

private class CompactStyles(
    val active: TextStyle,
    val inactive: TextStyle,
    val background: TextStyle,
)

private val CardHeaderTopPadding = 2.dp
private val CardHeaderRowHeight = 40.dp
private val CardHeaderHeight = CardHeaderTopPadding + CardHeaderRowHeight

// Layout of the full-screen lyrics (FullScreenLyrics in Player.kt and ExperimentalLyrics), which the
// card lyrics grow into: its header takes 60 dp under the status bar, the first line starts 40 dp
// below that, the current line sits 35% down, and lines are 36 sp with 16 dp between them.
private val FullLyricsTop = 60.dp
private val FullLyricsTopPadding = 40.dp
private val FullLineGap = 16.dp
private const val FullLyricsAnchorRatio = 0.35f
private const val FullLyricsTextSize = 36f
private const val FullLyricsLineSpacing = 1.3f

private data class Interlude(
    val afterLine: Int,
    val startMs: Long,
    val endMs: Long,
    val nextAgent: String?,
)

private sealed interface CompactItem {
    data class Line(val index: Int) : CompactItem

    data class Dots(val gap: Interlude) : CompactItem
}

/**
 * Finds breaks longer than [InterludeMinMs] between lines. [lines] includes blank lines; the
 * returned [Interlude.afterLine] counts only the non-blank lines (the ones shown on the card).
 */
private fun findInterludes(lines: List<LyricsEntry>): List<Interlude> {
    val result = mutableListOf<Interlude>()
    var shownIndex = -1
    lines.forEachIndexed { i, entry ->
        if (entry.text.isBlank()) return@forEachIndexed
        shownIndex++
        // A break always runs up to the next line that has text. Ending it at a blank line in
        // between made the next line count as current too early, drop back and flash.
        val next = (i + 1..lines.lastIndex).firstOrNull { lines[it].text.isNotBlank() } ?: return@forEachIndexed
        val currentEnd =
            when {
                !entry.words.isNullOrEmpty() -> (entry.words.last().endTime * 1000).toLong()
                next > i + 1 -> lines[i + 1].time
                else -> null
            }
        val nextStart = lines[next].time
        if (currentEnd != null && nextStart - currentEnd > InterludeMinMs) {
            result.add(Interlude(shownIndex, currentEnd, nextStart, lines[next].agent))
        }
    }
    return result
}

private const val InterludeMinMs = 4000L
private const val InterludeEndLeadMs = 650L
private const val LineScrollMillis = 650

// Height of the opened card's header (art and title) below the status bar.
private val OpenHeaderHeight = 64.dp

/**
 * Pulling down past the top of a list (by hand) calls [onClose] once the pull is long enough.
 */
@Composable
private fun rememberPullDownToClose(
    enabled: () -> Boolean,
    onClose: () -> Unit,
): NestedScrollConnection {
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnClose by rememberUpdatedState(onClose)
    val thresholdPx = with(LocalDensity.current) { 96.dp.toPx() }
    return remember {
        object : NestedScrollConnection {
            var pulled = 0f

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (latestEnabled() && source == NestedScrollSource.UserInput && available.y > 0f) {
                    pulled += available.y
                    if (pulled > thresholdPx) {
                        pulled = Float.NEGATIVE_INFINITY
                        latestOnClose()
                    }
                } else if (consumed.y != 0f && pulled >= 0f) {
                    pulled = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                pulled = 0f
                return Velocity.Zero
            }
        }
    }
}

/**
 * One word-timed line. The dim text is drawn first, then the bright text is revealed across
 * each word from left to right in step with the word's own duration, with a soft leading edge
 * (the same sweep the full-screen lyrics use). The position is read only while drawing, so
 * playback progress redraws the line without recomposing it.
 */
@Composable
internal fun SweepingWordsLine(
    words: List<WordTimestamp>,
    positionMsProvider: () -> Long,
    // Both read only while drawing.
    color: () -> Color,
    dimAlpha: () -> Float,
    style: TextStyle,
    textAlign: TextAlign,
    modifier: Modifier = Modifier,
    // Modern lyric style: the letters being sung right now rise and grow a little.
    liftSungPart: Boolean = false,
    // Opacity of the sung part on top of the dim text; below 1 while the line fades out.
    sungAlpha: () -> Float = { 1f },
) {
    val built =
        remember(words) {
            val sb = StringBuilder()
            val ranges =
                words.map { word ->
                    val start = sb.length
                    sb.append(word.text)
                    val end = sb.length
                    if (word.hasTrailingSpace) sb.append(' ')
                    start until end
                }
            sb.toString() to ranges
        }
    // Set together with the text layout, so the sweep never draws a frame without it.
    var laidOut by remember { mutableStateOf<LetterBoxes?>(null) }
    val edgeWidthPx = with(LocalDensity.current) { SweepEdgeWidth.toPx() }

    BasicText(
        text = built.first,
        style = style.copy(textAlign = textAlign),
        color = { color().copy(alpha = dimAlpha()) },
        onTextLayout = { laidOut = LetterBoxes(it) },
        modifier =
            modifier
                .drawWithContent {
                    val letters = laidOut
                    if (letters == null) {
                        drawContent()
                        return@drawWithContent
                    }
                    val textLayout = letters.layout
                    val color = color()
                    val positionSec = positionMsProvider() / 1000.0
                    val sung = sungAlpha().coerceIn(0f, 1f)
                    val bright = color.copy(alpha = sung)
                    val lifted = if (liftSungPart) liftedLetters(letters, words, built.second, positionSec) else emptyList()
                    val liftedPath = Path()
                    lifted.forEach { liftedPath.addRect(it.box) }
                    val drawSweep: DrawScope.() -> Unit = {
                    this@drawWithContent.drawContent()
                    val sungPath = Path()
                    words.forEachIndexed { index, word ->
                        val range = built.second[index]
                        if (range.isEmpty()) return@forEachIndexed
                        val duration = (word.endTime - word.startTime).coerceAtLeast(0.05)
                        val progress = ((positionSec - word.startTime) / duration).coerceIn(0.0, 1.0).toFloat()
                        if (progress <= 0f) return@forEachIndexed
                        val firstLine = letters.row(range.first)
                        val lastLine = letters.row(range.last)
                        if (progress >= 1f || firstLine != lastLine) {
                            // Fully sung (or wrapped across lines): reveal character by character.
                            val revealed = if (progress >= 1f) range.count() else (range.count() * progress).toInt()
                            for (offset in range.first until range.first + revealed) sungPath.addRect(letters.cell(offset))
                        } else {
                            val left = letters.cell(range.first).left
                            val right = letters.cell(range.last).right
                            val fillX = left + (right - left) * progress
                            val top = letters.cell(range.first).top
                            val bottom = letters.cell(range.first).bottom
                            // Only the part already sung lights up: fully bright behind a soft edge
                            // that trails the fill point, so nothing ahead of it brightens early.
                            // The whole word is one clip and the soft edge is a gradient. Thin
                            // clips (the edge used to be cut into eight strips, each under a pixel
                            // wide while a word was just starting) are not reliable on every
                            // phone: some ignore them and draw the whole line bright for a moment.
                            if (fillX - left >= 1f && right - left >= 1f) {
                                val edgeEnd = fillX
                                val edgeStart = (fillX - edgeWidthPx).coerceAtLeast(left).coerceAtMost(edgeEnd - 0.5f)
                                clipRect(left, top, right, bottom) {
                                    // alpha = 1f on purpose: left out, the text keeps the alpha of the
                                    // dim draw just before (they share one paint), so the glow showed
                                    // grey and only turned white once the whole word was sung.
                                    drawText(
                                        textLayoutResult = textLayout,
                                        alpha = 1f,
                                        brush =
                                            Brush.horizontalGradient(
                                                0f to bright,
                                                1f to color.copy(alpha = 0f),
                                                startX = edgeStart,
                                                endX = edgeEnd,
                                            ),
                                    )
                                }
                            }
                        }
                    }
                    // Never clip to an empty (or too small) path: some phones ignore such a clip,
                    // and the text then draws its first row in full, which showed as the whole
                    // row lighting up for a moment.
                    val sungBounds = if (sungPath.isEmpty) Rect.Zero else sungPath.getBounds()
                    if (sungBounds.width >= 1f && sungBounds.height >= 1f) {
                        clipPath(sungPath) {
                            drawText(textLayoutResult = textLayout, color = bright)
                        }
                    }
                    }
                    // Only cut the lifted letters out when there are any (classic style has none,
                    // and then nothing is clipped at all).
                    if (liftedPath.isEmpty) {
                        drawSweep()
                    } else {
                        clipPath(liftedPath, clipOp = ClipOp.Difference) { drawSweep() }
                    }
                    // The lifted letters are drawn on their own: dim first, then the sung part.
                    lifted.forEach { letter ->
                        val box = letter.box
                        withTransform({
                            translate(top = -box.height * LiftRise * letter.amount)
                            val grow = 1f + LiftGrow * letter.amount
                            scale(
                                scaleX = grow,
                                scaleY = grow,
                                pivot = Offset(box.center.x, box.bottom - box.height * 0.22f),
                            )
                            clipRect(box.left, box.top, box.right, box.bottom)
                        }) {
                            drawText(textLayout, color = color.copy(alpha = dimAlpha()))
                            // The sung part of the letter: one gradient, never thin strips (see above).
                            val edgeEnd = letter.fillX.coerceAtMost(letter.wordRight)
                            if (edgeEnd - box.left >= 1f) {
                                val edgeStart = (letter.fillX - edgeWidthPx).coerceAtLeast(letter.wordLeft).coerceAtMost(edgeEnd - 0.5f)
                                drawText(
                                    textLayoutResult = textLayout,
                                    alpha = 1f,
                                    brush =
                                        Brush.horizontalGradient(
                                            0f to bright,
                                            1f to color.copy(alpha = 0f),
                                            startX = edgeStart,
                                            endX = edgeEnd,
                                        ),
                                )
                            }
                        }
                    }
                },
    )
}

/**
 * Where the letters of a laid out line are. Asking the text for them is slow and the sweep needs
 * them on every frame, so each one is looked up once.
 */
private class LetterBoxes(
    val layout: TextLayoutResult,
) {
    val count = layout.layoutInput.text.length
    private val cells = arrayOfNulls<Rect>(count)
    private val rows = IntArray(count) { layout.getLineForOffset(it) }

    fun row(offset: Int): Int = rows[offset]

    /** The letter's left and right edge, at the full height of its row. */
    fun cell(offset: Int): Rect =
        cells[offset] ?: run {
            val box = layout.getBoundingBox(offset)
            Rect(box.left, layout.getLineTop(rows[offset]), box.right, layout.getLineBottom(rows[offset]))
                .also { cells[offset] = it }
        }

}

private class LiftedLetter(
    val box: Rect,
    // 0..1: how far the letter is raised.
    val amount: Float,
    // Where the word's fill has reached; it keeps moving past the word's end for a moment so the
    // last letters settle back down instead of dropping at once.
    val fillX: Float,
    val wordLeft: Float,
    val wordRight: Float,
)

private const val LiftGrow = 0.12f

private const val LiftRise = 0.05f

/**
 * The letters around the point being sung, for the modern lyric style. A letter starts to rise
 * just before the fill reaches it, stays up while the next couple of letters are sung and then
 * settles back, so the raised part travels through each word with the voice.
 */
private fun liftedLetters(
    letters: LetterBoxes,
    words: List<WordTimestamp>,
    ranges: List<IntRange>,
    positionSec: Double,
): List<LiftedLetter> {
    val result = ArrayList<LiftedLetter>()
    words.forEachIndexed { index, word ->
        val range = ranges[index]
        if (range.isEmpty() || range.last >= letters.count) return@forEachIndexed
        val firstLine = letters.row(range.first)
        if (firstLine != letters.row(range.last)) return@forEachIndexed
        val duration = (word.endTime - word.startTime).coerceAtLeast(0.05)
        val progress = ((positionSec - word.startTime) / duration).toFloat()
        if (progress <= -0.2f) return@forEachIndexed
        val left = letters.cell(range.first).left
        val right = letters.cell(range.last).right
        val width = right - left
        if (width <= 0f) return@forEachIndexed
        val top = letters.cell(range.first).top
        val bottom = letters.cell(range.first).bottom
        val em = bottom - top
        // After the word ends the fill point carries on at the same speed, but never slower than
        // about three letters a second, so a long held note does not keep its end raised.
        val overshoot = (progress - 1f).coerceAtLeast(0f)
        val fillX =
            if (overshoot > 0f) {
                right + maxOf(width * overshoot, (overshoot * duration).toFloat() * em * 1.6f)
            } else {
                left + width * progress
            }
        if (fillX - right > em * 1.5f) return@forEachIndexed
        for (offset in range) {
            val box = letters.cell(offset)
            val behind = (fillX - box.center.x) / em
            val amount =
                when {
                    behind < -0.25f -> 0f
                    behind < 0.2f -> (behind + 0.25f) / 0.45f
                    behind < 0.7f -> 1f
                    behind < 1.5f -> (1.5f - behind) / 0.8f
                    else -> 0f
                }
            if (amount <= 0f) continue
            // Smoothstep, so letters ease in and out of the raised position.
            val eased = amount * amount * (3f - 2f * amount)
            result += LiftedLetter(Rect(box.left, top, box.right, bottom), eased, fillX, left, right)
        }
    }
    return result
}

private val SweepEdgeWidth = 14.dp
private val LyricsBlurStep = 1.3.dp

// Room the line blur gets past the sides of a line, so it can spread out there.
private val LineBlurBleed = 40.dp
private val LineLayerBleed = 24.dp

/**
 * Blurs a lyric line (or its romanized / translated text) by [radius] (null: never). The blur layer reaches
 * LineBlurBleed past both sides while the text keeps its place and width, so blurred text fades
 * out on every side instead of stopping at a hard edge. Put it before any clip.
 */
private fun Modifier.lineBlur(radius: (() -> Dp)?): Modifier =
    layout { measurable, constraints ->
        val bleed = LineBlurBleed.roundToPx()
        val placeable =
            measurable.measure(
                constraints.copy(
                    minWidth = constraints.minWidth + 2 * bleed,
                    maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth + 2 * bleed else constraints.maxWidth,
                ),
            )
        layout((placeable.width - 2 * bleed).coerceAtLeast(0), placeable.height) {
            placeable.place(-bleed, 0)
        }
    }.then(
        if (radius == null) {
            Modifier
        } else {
            // Like Modifier.blur with unbounded edges, but read only while drawing.
            Modifier.graphicsLayer {
                val px = radius().toPx()
                renderEffect = if (px > 0f) BlurEffect(px, px, TileMode.Decal) else null
            }
        },
    )
        .padding(horizontal = LineBlurBleed)
private const val LyricsBlurMaxSteps = 5
private const val FullLyricsBlurScale = 2.25f

/**
 * Hooks the card's lyric lines up to the AI translation: loads saved translations, translates when
 * the switch in the lyrics menu is turned on and clears them when it is turned off.
 */
@Composable
private fun CompactLyricsTranslations(lines: List<LyricsEntry>) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    val database = com.metrolist.music.LocalDatabase.current
    val scope = rememberCoroutineScope()
    val currentSong by playerConnection.currentSong.collectAsStateWithLifecycle(initialValue = null)
    val lyricsEntity by playerConnection.currentLyrics.collectAsStateWithLifecycle(initialValue = null)
    val openRouterApiKey by rememberPreference(com.metrolist.music.constants.OpenRouterApiKey, "")
    val deeplApiKey by rememberPreference(com.metrolist.music.constants.DeeplApiKey, "")
    val aiProvider by rememberPreference(com.metrolist.music.constants.AiProviderKey, "OpenRouter")
    val openRouterBaseUrl by rememberPreference(
        com.metrolist.music.constants.OpenRouterBaseUrlKey,
        com.metrolist.music.constants.OpenRouterDefaultBaseUrl,
    )
    val openRouterModel by rememberPreference(
        com.metrolist.music.constants.OpenRouterModelKey,
        com.metrolist.music.constants.OpenRouterDefaultModel,
    )
    val translateLanguageSetting by rememberPreference(com.metrolist.music.constants.TranslateLanguageKey, com.metrolist.music.constants.SYSTEM_DEFAULT)
    val translateLanguage = com.metrolist.music.utils.resolveTranslateLanguage(translateLanguageSetting)
    val translateMode by rememberPreference(com.metrolist.music.constants.TranslateModeKey, "Literal")
    val deeplFormality by rememberPreference(com.metrolist.music.constants.DeeplFormalityKey, "default")
    val aiSystemPrompt by rememberPreference(com.metrolist.music.constants.AiSystemPromptKey, "")
    val autoTranslate by rememberPreference(com.metrolist.music.constants.AutoLyricsTranslationKey, false)

    LaunchedEffect(currentSong?.id) {
        com.metrolist.music.lyrics.LyricsTranslationHelper.currentSongId = currentSong?.id
    }
    // Automatic translation (AI settings): lyrics in another language than the target are
    // translated on their own. Lyrics already in the target language are left alone, and so is a
    // song whose translation was switched off by hand in the lyrics menu.
    LaunchedEffect(autoTranslate, lines, lyricsEntity, translateLanguage, translateMode, currentSong?.id) {
        val songId = currentSong?.id ?: return@LaunchedEffect
        val entity = lyricsEntity ?: return@LaunchedEffect
        if (!autoTranslate || lines.isEmpty() || entity.id != songId) return@LaunchedEffect
        if (songId in com.metrolist.music.lyrics.LyricsTranslationHelper.autoTranslateDismissed) return@LaunchedEffect
        val alreadyTranslated =
            entity.translatedLyrics.isNotBlank() &&
                entity.translationLanguage == translateLanguage &&
                entity.translationMode == translateMode
        if (alreadyTranslated) return@LaunchedEffect
        val effectiveApiKey = if (aiProvider == "DeepL") deeplApiKey else openRouterApiKey
        if (effectiveApiKey.isBlank()) return@LaunchedEffect
        // A moment to settle (the lyrics of a new song arrive in steps).
        kotlinx.coroutines.delay(800)
        val language =
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                com.metrolist.music.lyrics.LyricsLanguageGuess.guess(lines.joinToString("\n") { it.text })
            }
        val target = translateLanguage.substringBefore('-').substringBefore('_').lowercase()
        if (language == target) return@LaunchedEffect
        if (!com.metrolist.music.lyrics.LyricsTranslationHelper.claimAutoTranslation(songId)) return@LaunchedEffect
        com.metrolist.music.lyrics.LyricsTranslationHelper.triggerManualTranslation()
    }

    androidx.compose.runtime.DisposableEffect(Unit) {
        com.metrolist.music.lyrics.LyricsTranslationHelper.setCompositionActive(true)
        onDispose {
            com.metrolist.music.lyrics.LyricsTranslationHelper.setCompositionActive(false)
        }
    }
    LaunchedEffect(lines, lyricsEntity, translateLanguage, translateMode) {
        if (lines.isNotEmpty() && lyricsEntity != null) {
            com.metrolist.music.lyrics.LyricsTranslationHelper.loadTranslationsFromDatabase(
                lyrics = lines,
                lyricsEntity = lyricsEntity,
                targetLanguage = translateLanguage,
                mode = translateMode,
            )
        }
    }
    LaunchedEffect(
        lines, aiProvider, openRouterApiKey, deeplApiKey, openRouterBaseUrl, openRouterModel,
        translateLanguage, translateMode, deeplFormality, aiSystemPrompt, currentSong?.id,
    ) {
        com.metrolist.music.lyrics.LyricsTranslationHelper.manualTrigger.collect {
            val effectiveApiKey = if (aiProvider == "DeepL") deeplApiKey else openRouterApiKey
            if (effectiveApiKey.isBlank()) {
                android.widget.Toast
                    .makeText(context, context.getString(R.string.ai_api_key_required), android.widget.Toast.LENGTH_SHORT)
                    .show()
            } else if (lines.isNotEmpty()) {
                com.metrolist.music.lyrics.LyricsTranslationHelper.translateLyrics(
                    lyrics = lines,
                    targetLanguage = translateLanguage,
                    apiKey = openRouterApiKey,
                    baseUrl = openRouterBaseUrl,
                    model = openRouterModel,
                    mode = translateMode,
                    scope = scope,
                    context = context,
                    provider = aiProvider,
                    deeplApiKey = deeplApiKey,
                    deeplFormality = deeplFormality,
                    useStreaming = true,
                    songId = currentSong?.id ?: "",
                    database = database,
                    systemPrompt = aiSystemPrompt,
                )
            }
        }
    }
    // Problems (no key, network, a refused request) are shown instead of failing silently.
    LaunchedEffect(Unit) {
        com.metrolist.music.lyrics.LyricsTranslationHelper.status.drop(1).collect { status ->
            if (status is com.metrolist.music.lyrics.LyricsTranslationHelper.TranslationStatus.Error) {
                android.widget.Toast.makeText(context, status.message, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
    LaunchedEffect(lines) {
        com.metrolist.music.lyrics.LyricsTranslationHelper.clearTranslationsTrigger.collect {
            lines.forEach { it.translatedTextFlow.value = null }
        }
    }
}
