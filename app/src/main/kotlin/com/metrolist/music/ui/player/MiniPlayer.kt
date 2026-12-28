/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Performance optimized MiniPlayer - prevents unnecessary recomposition
 */

package com.metrolist.music.ui.player

import androidx.compose.ui.draw.drawBehind
import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.Stable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.metrolist.music.LocalDatabase
import com.metrolist.music.LocalListenTogetherManager
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.constants.CropAlbumArtKey
import com.metrolist.music.constants.DarkModeKey
import com.metrolist.music.constants.MiniPlayerHeight
import com.metrolist.music.constants.SwipeSensitivityKey
import com.metrolist.music.constants.SwipeThumbnailKey
import com.metrolist.music.constants.ThumbnailCornerRadius
import com.metrolist.music.db.entities.ArtistEntity
import com.metrolist.music.listentogether.ListenTogetherManager
import com.metrolist.music.models.MediaMetadata
import com.metrolist.music.playback.CastConnectionHandler
import com.metrolist.music.playback.PlayerConnection
import com.metrolist.music.ui.screens.settings.DarkMode
import com.metrolist.music.ui.utils.resize
import com.metrolist.music.utils.joinToArtistString
import com.metrolist.music.utils.rememberEnumPreference
import com.metrolist.music.utils.rememberPreference
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.absoluteValue
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import com.metrolist.music.ui.component.GlassCoverScale
import com.metrolist.music.ui.component.Icon as MIcon
import androidx.compose.ui.draw.blur
import com.metrolist.music.constants.MiniPlayerBackgroundStyle
import com.metrolist.music.constants.MiniPlayerBackgroundStyleKey
import com.metrolist.music.constants.PlayerCardBackground
import com.metrolist.music.constants.PlayerCardBackgroundKey
import com.metrolist.music.ui.theme.albumBackgroundColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.flow.first
import com.metrolist.music.extensions.metadata
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.runtime.withFrameNanos
import com.metrolist.music.constants.MiniPlayerCoverShape
import com.metrolist.music.constants.MiniPlayerCoverShapeKey
import com.metrolist.music.constants.MiniPlayerProgressLocation
import com.metrolist.music.constants.MiniPlayerProgressLocationKey
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.metrolist.music.ui.theme.PlayerColorExtractor
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.metrolist.music.LocalNavController

/**
 * Stable wrapper for progress state - reads values only during draw phase
 * This prevents recomposition when position/duration change
 */
@Stable
class ProgressState(
    private val positionState: MutableLongState,
    private val durationState: MutableLongState,
) {
    val progress: Float
        get() {
            val duration = durationState.longValue
            return if (duration > 0) (positionState.longValue.toFloat() / duration).coerceIn(0f, 1f) else 0f
        }

    val positionMs: Long get() = positionState.longValue
    val durationMs: Long get() = durationState.longValue
}

@Composable
fun MiniPlayer(
    positionState: MutableLongState,
    durationState: MutableLongState,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
) {
    // Create stable progress state - doesn't cause recomposition on position changes
    val progressState = remember { ProgressState(positionState, durationState) }

    NewMiniPlayer(
        progressState = progressState,
        modifier = modifier,
        onClick = onClick,
        onLongClick = onLongClick,
    )
}

// ============================================================================
// NEW MINI PLAYER DESIGN
// ============================================================================

@Composable
private fun NewMiniPlayer(
    progressState: ProgressState,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
) {
    val playerConnection = LocalPlayerConnection.current ?: return

    // Theme settings - these rarely change
    val miniPlayerBackground by rememberEnumPreference(
        MiniPlayerBackgroundStyleKey,
        defaultValue = MiniPlayerBackgroundStyle.DEFAULT,
    )
    // Follow background (stored as BLUR): the mini player takes the player's own background, the
    // glass cover or the album color. Older choices (transparent, gradient, black) follow the theme.
    val playerCardBackgroundPreference by rememberEnumPreference(
        PlayerCardBackgroundKey,
        defaultValue = PlayerCardBackground.CLASSIC,
    )
    val playerCardBackground =
        if (com.metrolist.music.utils.LocalBatterySaver.current.blur) PlayerCardBackground.CLASSIC else playerCardBackgroundPreference
    val followBackground = miniPlayerBackground == MiniPlayerBackgroundStyle.BLUR
    // Follow page background: the pill takes the background of the page on screen (its raised
    // color, or its glass), and the theme's colors on other pages.
    val followPage = miniPlayerBackground == MiniPlayerBackgroundStyle.PAGE
    val pageGlassUrl = if (followPage) com.metrolist.music.ui.theme.PageFadeColors.currentGlassUrl else null
    val context = LocalContext.current
    var gradientColors by remember { mutableStateOf<List<Color>>(emptyList()) }
    val isSystemInDarkTheme = isSystemInDarkTheme()
    val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)
    val progressLocation by rememberEnumPreference(
        MiniPlayerProgressLocationKey,
        defaultValue = MiniPlayerProgressLocation.BOTTOM,
    )
    val coverShape by rememberEnumPreference(MiniPlayerCoverShapeKey, defaultValue = MiniPlayerCoverShape.SQUARE)
    val useDarkTheme =
        remember(darkTheme, isSystemInDarkTheme) {
            if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
        }

    // Player states - only collect what's needed at this level
    val playbackState by playerConnection.playbackState.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val canSkipNext by playerConnection.canSkipNext.collectAsStateWithLifecycle()
    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsStateWithLifecycle()

    // Cast state - safely access castConnectionHandler to prevent crashes during service lifecycle changes
    val castHandler =
        remember(playerConnection) {
            try {
                playerConnection.service.castConnectionHandler
            } catch (e: Exception) {
                null
            }
        }
    val isCasting by castHandler?.isCasting?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    // The song swiped in looks the way the current one does: small, dim and with the play icon
    // while paused, so it doesn't arrive big and then shrink.
    val miniIsPlaying by playerConnection.isPlaying.collectAsState()
    val miniCastIsPlaying by castHandler?.castIsPlaying?.collectAsState() ?: remember { mutableStateOf(false) }
    val swipePreviewPaused = !(if (isCasting) miniCastIsPlaying else miniIsPlaying) || playbackState == Player.STATE_ENDED

    // Swipe settings
    val swipeSensitivity by rememberPreference(SwipeSensitivityKey, 0.73f)
    val swipeThumbnailPref by rememberPreference(SwipeThumbnailKey, true)

    // Disable swipe for Listen Together guests
    val listenTogetherManager = LocalListenTogetherManager.current
    val isListenTogetherGuest = listenTogetherManager?.let { it.isInRoom && !it.isHost } ?: false
    val swipeThumbnail = swipeThumbnailPref && !isListenTogetherGuest

    val layoutDirection = LocalLayoutDirection.current
    val coroutineScope = rememberCoroutineScope()

    val windowInfo = LocalWindowInfo.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val isTabletLandscape =
        remember(windowInfo.containerSize.width, configuration.orientation) {
            (windowInfo.containerSize.width / density.density) >= 600f && configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }

    // Swipe animation state
    val offsetXAnimatable = remember { Animatable(0f) }
    // Width of the sliding part, and the songs on either side shown while swiping.
    var swipeWidthPx by remember { mutableFloatStateOf(0f) }
    val currentMediaId by rememberUpdatedState(mediaMetadata?.id)
    // Set while a swipe lands: the id of the song we swiped away from. Once the current song is no
    // longer that one, everything is drawn at offset 0 in the very same frame. Otherwise the side
    // previews (already moved on to the song after the new one) would flash for a frame before the
    // offset is reset.
    var landingFromId by remember { mutableStateOf<String?>(null) }
    fun swipeOffset(): Float {
        val from = landingFromId
        return if (from != null && currentMediaId != from) 0f else offsetXAnimatable.value
    }
    val previousMetadata =
        remember(mediaMetadata?.id) {
            runCatching {
                val player = playerConnection.player
                player.previousMediaItemIndex.takeIf { it != -1 }?.let { player.getMediaItemAt(it).metadata }
            }.getOrNull()
        }
    val nextMetadata =
        remember(mediaMetadata?.id) {
            runCatching {
                val player = playerConnection.player
                player.nextMediaItemIndex.takeIf { it != -1 }?.let { player.getMediaItemAt(it).metadata }
            }.getOrNull()
        }
    // The neighbours' covers are loaded ahead at the size the mini player shows, so when a swipe
    // lands the new cover is already in memory and doesn't blink while it loads.
    LaunchedEffect(previousMetadata?.id, nextMetadata?.id) {
        listOfNotNull(previousMetadata, nextMetadata).forEach { m ->
            m.thumbnailUrl?.resize(120, 120)?.let { url ->
                context.imageLoader.enqueue(ImageRequest.Builder(context).data(url).build())
            }
        }
    }
    var dragStartTime by remember { mutableLongStateOf(0L) }
    var totalDragDistance by remember { mutableFloatStateOf(0f) }

    val animationSpec =
        remember {
            spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)
        }

    val autoSwipeThreshold =
        remember(swipeSensitivity) {
            (600 / (1f + kotlin.math.exp(-(-11.44748 * swipeSensitivity + 9.04945)))).roundToInt()
        }

    LaunchedEffect(mediaMetadata?.id, miniPlayerBackground, playerCardBackground) {
        gradientColors = emptyList()
        if (miniPlayerBackground == MiniPlayerBackgroundStyle.BLUR && playerCardBackground == PlayerCardBackground.CLASSIC) {
            val url = mediaMetadata?.thumbnailUrl
            if (url != null) {
                withContext(Dispatchers.IO) {
                    val request = ImageRequest.Builder(context)
                        .data(url)
                        .size(100, 100)
                        .allowHardware(false)
                        .build()
                    val result = runCatching { context.imageLoader.execute(request) }.getOrNull()
                    val bitmap = result?.image?.toBitmap()
                    if (bitmap != null) {
                        val palette = withContext(Dispatchers.Default) {
                            Palette.from(bitmap)
                                .maximumColorCount(8)
                                .resizeBitmapArea(100 * 100)
                                .generate()
                        }
                        val extracted = PlayerColorExtractor.extractGradientColors(
                            palette = palette,
                            fallbackColor = 0xFF000000.toInt(),
                        )
                        withContext(Dispatchers.Main) {
                            gradientColors = extracted
                        }
                    } else {
                        withContext(Dispatchers.Main) {
                            gradientColors = emptyList()
                        }
                    }
                }
            }
        } else {
            gradientColors = emptyList()
        }
    }

    // Memoize colors
    val appDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val albumColor = androidx.compose.animation.animateColorAsState(
        targetValue = gradientColors.firstOrNull()?.let { albumBackgroundColor(it, appDarkTheme) } ?: DefaultAlbumBackground,
        animationSpec = androidx.compose.animation.core.tween(800),
        label = "miniAlbumColor",
    )
    // Follows the page change frame by frame, so the pill keeps the page's color while that page
    // is still on screen and turns into the next page's color as it slides in. Read while drawing,
    // so the mini player isn't built again on every frame.
    val pillColor = MaterialTheme.colorScheme.surfaceContainer
    val themePillColor: () -> Color = {
        if (followPage) {
            com.metrolist.music.ui.theme.PageFadeColors.blend(
                fallback = pillColor,
                map = { com.metrolist.music.ui.theme.raisedPageColor(it) },
            )
        } else {
            pillColor
        }
    }
    val backgroundColor: () -> Color = {
        when {
            // On a cover-tinted page (stats, playlists, albums) the pill takes the page's raised color.
            !followBackground -> themePillColor()
            playerCardBackground == PlayerCardBackground.GLASS -> DefaultAlbumBackground
            else -> albumColor.value
        }
    }
    // Both player backgrounds are mid-dark, so the text and buttons on them are white.
    val forceLightColors = followBackground && !useDarkTheme

    val primaryColor = if (forceLightColors) Color.White else MaterialTheme.colorScheme.primary
    val outlineColor = if (forceLightColors) Color.White else MaterialTheme.colorScheme.outline
    val onSurfaceColor = if (forceLightColors) Color.White else MaterialTheme.colorScheme.onSurface
    val errorColor = if (forceLightColors) Color(0xFFFF6B6B) else MaterialTheme.colorScheme.error

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(MiniPlayerHeight)
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 12.dp)
                .let { baseModifier ->
                    if (swipeThumbnail) {
                        baseModifier.pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    dragStartTime = System.currentTimeMillis()
                                    totalDragDistance = 0f
                                },
                                onDragCancel = {
                                    coroutineScope.launch {
                                        offsetXAnimatable.animateTo(0f, animationSpec)
                                    }
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    val adjustedDragAmount =
                                        if (layoutDirection == LayoutDirection.Rtl) -dragAmount else dragAmount
                                    val canSkipPrevious = playerConnection.player.previousMediaItemIndex != -1
                                    val canSkipNext = playerConnection.player.nextMediaItemIndex != -1
                                    val tryingToSwipeRight = adjustedDragAmount > 0
                                    val tryingToSwipeLeft = adjustedDragAmount < 0
                                    val allowLeft = tryingToSwipeLeft && canSkipNext
                                    val allowRight = tryingToSwipeRight && canSkipPrevious

                                    val canReturnToCenter =
                                        (tryingToSwipeRight && !canSkipPrevious && offsetXAnimatable.value < 0) ||
                                            (tryingToSwipeLeft && !canSkipNext && offsetXAnimatable.value > 0)

                                    if (allowLeft || allowRight || canReturnToCenter) {
                                        totalDragDistance += kotlin.math.abs(adjustedDragAmount)
                                        coroutineScope.launch {
                                            offsetXAnimatable.snapTo(offsetXAnimatable.value + adjustedDragAmount)
                                        }
                                    }
                                },
                                onDragEnd = {
                                    val dragDuration = System.currentTimeMillis() - dragStartTime
                                    val velocity = if (dragDuration > 0) totalDragDistance / dragDuration else 0f
                                    val currentOffset = offsetXAnimatable.value
                                    val minDistanceThreshold = 50f
                                    val velocityThreshold = (swipeSensitivity * -8.25f) + 8.5f

                                    val shouldChangeSong =
                                        (kotlin.math.abs(currentOffset) > minDistanceThreshold && velocity > velocityThreshold) ||
                                            (kotlin.math.abs(currentOffset) > autoSwipeThreshold)

                                    val canSkipPrevious = playerConnection.player.previousMediaItemIndex != -1
                                    val canSkipNext = playerConnection.player.nextMediaItemIndex != -1
                                    val goPrevious = shouldChangeSong && currentOffset > 0 && canSkipPrevious
                                    val goNext = shouldChangeSong && currentOffset <= 0 && canSkipNext
                                    coroutineScope.launch {
                                        if ((goPrevious || goNext) && swipeWidthPx > 0f) {
                                            // The other song slides all the way in, then becomes the current
                                            // one; the offset goes back to 0 once it is showing, so nothing jumps.
                                            val oldId = currentMediaId
                                            landingFromId = oldId
                                            offsetXAnimatable.animateTo(
                                                if (goPrevious) swipeWidthPx else -swipeWidthPx,
                                                androidx.compose.animation.core.tween(160),
                                            )
                                            if (goPrevious) {
                                                playerConnection.player.seekToPreviousMediaItem()
                                            } else {
                                                playerConnection.player.seekToNext()
                                            }
                                            kotlinx.coroutines.withTimeoutOrNull(600) {
                                                androidx.compose.runtime.snapshotFlow { currentMediaId }.first { it != oldId }
                                            }
                                            offsetXAnimatable.snapTo(0f)
                                            landingFromId = null
                                        } else {
                                            if (goPrevious) playerConnection.player.seekToPreviousMediaItem()
                                            if (goNext) playerConnection.player.seekToNext()
                                            offsetXAnimatable.animateTo(0f, animationSpec)
                                        }
                                    }
                                },
                            )
                        }
                    } else {
                        baseModifier
                    }
                },
    ) {
        val interactionSource = remember { MutableInteractionSource() }
        Box(
            modifier =
                Modifier
                    .then(if (isTabletLandscape) Modifier.width(500.dp).align(Alignment.Center) else Modifier.fillMaxWidth())
                    .height(64.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .drawBehind { drawRect(backgroundColor()) }
                    .border(1.dp, outlineColor.copy(alpha = 0.3f), RoundedCornerShape(32.dp))
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onLongClick = onLongClick,
                        onClick = onClick,
                    )
                    // Thin, display-only progress line hugging the bottom edge of the pill. No track
                    // is drawn, so at 0 the pill looks plain. Progress is read while drawing only.
                    .drawWithContent {
                        drawContent()
                        if (progressLocation != MiniPlayerProgressLocation.BOTTOM) return@drawWithContent
                        val progress = progressState.progress
                        if (progress <= 0f) return@drawWithContent
                        val inset = 32.dp.toPx()
                        val stroke = 2.5.dp.toPx()
                        val end = size.width - inset
                        if (end <= inset) return@drawWithContent
                        val y = size.height - stroke / 2f
                        drawLine(
                            color = onSurfaceColor.copy(alpha = 0.85f),
                            start = Offset(inset, y),
                            end = Offset(inset + (end - inset) * progress, y),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round,
                        )
                    },
        ) {
            if (pageGlassUrl != null) {
                PageAlignedGlass(pageGlassUrl)
            }
            if (followBackground) {
                if (playerCardBackground == PlayerCardBackground.GLASS) {
                    MiniGlassBackground(mediaMetadata?.thumbnailUrl)
                } else {
                    Box(Modifier.fillMaxSize().background(albumBackgroundBrush(albumColor.value)))
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                // The swipe area below clips its content, so it keeps a little room around the
                // cover (moved here from this padding) for the ring of "Album cover surround".
                modifier = Modifier.fillMaxSize().padding(start = 10.dp - MiniCoverRingRoom, end = 8.dp, top = 4.dp, bottom = 4.dp),
            ) {
                // Swiping moves only the cover and the song info, both ways; the pill, the progress
                // line and the buttons stay put and switch to the new song once it changes. The
                // next (or previous) song's cover and info slide in from the other side.
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clipToBounds()
                            .onSizeChanged { swipeWidthPx = it.width.toFloat() },
                ) {
                Box(modifier = Modifier.fillMaxSize().padding(start = MiniCoverRingRoom)) {
                    MiniSwipePreview(
                        metadata = previousMetadata,
                        onSurfaceColor = onSurfaceColor,
                        paused = swipePreviewPaused,
                        coverShape = coverShape,
                        modifier =
                            Modifier.graphicsLayer {
                                val offset = swipeOffset()
                                translationX = offset - size.width - MiniCoverRingRoom.toPx()
                                alpha = if (offset > 0f) 1f else 0f
                            },
                    )
                    MiniSwipePreview(
                        metadata = nextMetadata,
                        onSurfaceColor = onSurfaceColor,
                        paused = swipePreviewPaused,
                        coverShape = coverShape,
                        modifier =
                            Modifier.graphicsLayer {
                                val offset = swipeOffset()
                                // The swipe ends at -(width + ring room), so the next song lands
                                // exactly where the current cover sits, not 6 dp to its left.
                                translationX = offset + size.width + MiniCoverRingRoom.toPx()
                                alpha = if (offset < 0f) 1f else 0f
                            },
                    )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer { translationX = swipeOffset() },
                ) {
                // Album art: tap to play / pause - isolated composable
                NewMiniPlayerPlayButton(
                    progressState = progressState,
                    playbackState = playbackState,
                    isCasting = isCasting,
                    castHandler = castHandler,
                    playerConnection = playerConnection,
                    mediaMetadata = mediaMetadata,
                    primaryColor = primaryColor,
                    outlineColor = outlineColor,
                    onSurfaceColor = onSurfaceColor,
                    listenTogetherManager = listenTogetherManager,
                    coverShape = coverShape,
                    progressLocation = progressLocation,
                )

                Spacer(modifier = Modifier.width(12.dp))

                // Song info - isolated composable
                NewMiniPlayerSongInfo(
                    mediaMetadata = mediaMetadata,
                    onSurfaceColor = onSurfaceColor,
                    errorColor = errorColor,
                    modifier = Modifier.weight(1f),
                )
                }
                }
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Cast indicator
                if (isCasting) {
                    Icon(
                        painter = painterResource(R.drawable.cast_connected),
                        contentDescription = "Casting",
                        tint = primaryColor,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                }

// Artist button: opens the artist's page
                mediaMetadata?.artists?.firstOrNull { it.id != null }?.id?.let { artistId ->
                    ArtistButton(
                        artistId = artistId,
                        onSurfaceColor = onSurfaceColor,
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

// Favorite button - isolated composable
                mediaMetadata?.let { FavoriteButton(
                    songId = it.id,
                    errorColor = errorColor,
                    outlineColor = outlineColor,
                    onSurfaceColor = onSurfaceColor,
                )
                }
            }
        }
    }
}

/**
 * Play button with circular progress indicator
 * Uses drawWithContent to update progress without recomposition
 */
@Composable
private fun NewMiniPlayerPlayButton(
    progressState: ProgressState,
    playbackState: Int,
    isCasting: Boolean,
    castHandler: CastConnectionHandler?,
    playerConnection: PlayerConnection,
    mediaMetadata: MediaMetadata?,
    primaryColor: Color,
    outlineColor: Color,
    onSurfaceColor: Color,
    listenTogetherManager: ListenTogetherManager?,
    coverShape: MiniPlayerCoverShape,
    progressLocation: MiniPlayerProgressLocation,
) {
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val castIsPlaying by castHandler?.castIsPlaying?.collectAsState() ?: remember { mutableStateOf(false) }
    val effectiveIsPlaying = if (isCasting) castIsPlaying else isPlaying
    val isListenTogetherGuest = listenTogetherManager?.let { it.isInRoom && !it.isHost } ?: false
    val isMuted by playerConnection.isMuted.collectAsStateWithLifecycle()

    val haptic = LocalHapticFeedback.current
    val artShape = miniCoverShape(coverShape)
    // The art shrinks a little while the song is paused.
    val pausedLook = isListenTogetherGuest && isMuted ||
        (!isListenTogetherGuest && (!effectiveIsPlaying || playbackState == Player.STATE_ENDED))
    val artScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pausedLook) 0.88f else 1f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.7f, stiffness = 400f),
        label = "miniArtScale",
    )

    // Disc: the cover turns with the song's position, so pausing stops it where it is, playing
    // goes on from there and every song starts upright. Each frame reads the player directly
    // (the shared position only updates every 100 ms, which would make the turn stutter).
    val discAngle = remember { mutableFloatStateOf(0f) }
    val isDisc = coverShape == MiniPlayerCoverShape.DISC
    LaunchedEffect(isDisc, effectiveIsPlaying, isCasting, mediaMetadata?.id) {
        if (!isDisc) return@LaunchedEffect
        while (true) {
            val position: Long
            val duration: Long
            if (isCasting) {
                position = progressState.positionMs
                duration = progressState.durationMs
            } else {
                position = runCatching { playerConnection.player.currentPosition }.getOrDefault(0L)
                duration = runCatching { playerConnection.player.duration }.getOrDefault(0L)
                    .takeIf { it > 0L } ?: progressState.durationMs
            }
            discAngle.floatValue = miniDiscAngle(position, duration)
            if (!effectiveIsPlaying) break
            withFrameNanos { }
        }
    }

    val ringColor = onSurfaceColor.copy(alpha = 0.85f)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(46.dp)
                .graphicsLayer {
                    scaleX = artScale
                    scaleY = artScale
                }.then(
                    if (progressLocation == MiniPlayerProgressLocation.COVER_SURROUND) {
                        Modifier.coverProgressRing(
                            round = coverShape != MiniPlayerCoverShape.SQUARE,
                            color = ringColor,
                            progress = { progressState.progress },
                        )
                    } else {
                        Modifier
                    },
                ),
    ) {
        // Thumbnail with play/pause overlay
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .fillMaxSize()
                    .clip(artShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (isListenTogetherGuest) {
                            playerConnection.toggleMute()
                            return@clickable
                        }
                        if (isCasting) {
                            if (castIsPlaying) castHandler?.pause() else castHandler?.play()
                        } else if (playbackState == Player.STATE_ENDED) {
                            playerConnection.player.seekTo(0, 0)
                            playerConnection.player.playWhenReady = true
                        } else {
                            playerConnection.togglePlayPause()
                        }
                    },
        ) {
            mediaMetadata?.let { metadata ->
                val thumbnailUrl =
                    remember(metadata.thumbnailUrl) {
                        metadata.thumbnailUrl?.resize(120, 120)
                    }
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .then(
                                if (isDisc) Modifier.graphicsLayer { rotationZ = discAngle.floatValue } else Modifier,
                            ).clip(artShape),
                )
            }

            // Paused (or muted guest): the art dims and shows the play icon
            if (isListenTogetherGuest && isMuted ||
                (!isListenTogetherGuest && (!effectiveIsPlaying || playbackState == Player.STATE_ENDED))
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.5f), artShape),
                )
                Icon(
                    painter =
                        painterResource(
                            if (isListenTogetherGuest) {
                                if (isMuted) R.drawable.volume_off else R.drawable.volume_up
                            } else if (playbackState == Player.STATE_ENDED) {
                                R.drawable.replay
                            } else {
                                R.drawable.player_play
                            },
                        ),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/**
 * Song info display - title and artist
 */
@Composable
private fun NewMiniPlayerSongInfo(
    mediaMetadata: MediaMetadata?,
    onSurfaceColor: Color,
    errorColor: Color,
    modifier: Modifier = Modifier,
) {
    val error by LocalPlayerConnection.current?.error?.collectAsState() ?: remember { mutableStateOf(null) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
    ) {
        mediaMetadata?.let { metadata ->
            Text(
                text = metadata.title,
                color = onSurfaceColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                modifier = Modifier.basicMarquee(iterations = 1, initialDelayMillis = 3000, velocity = 30.dp),
            )
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (metadata.explicit) MIcon.Explicit()
                 if (metadata.artists.any { it.name.isNotBlank() }) {
                     Text(
                         text = metadata.artists.joinToArtistString(" ${stringResource(R.string.and)} ") { it.name },
                         color = onSurfaceColor.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier.basicMarquee(iterations = 1, initialDelayMillis = 3000, velocity = 30.dp),
                    )
                }
            }

            AnimatedVisibility(visible = error != null, enter = fadeIn(), exit = fadeOut()) {
                Text(
                    text = stringResource(R.string.error_playing),
                    color = errorColor,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ============================================================================
// ISOLATED BUTTON COMPOSABLES - Prevent parent recomposition
// ============================================================================

@Composable
private fun FavoriteButton(
    songId: String,
    errorColor: Color,
    outlineColor: Color,
    onSurfaceColor: Color,
) {
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val librarySong by database.song(songId).collectAsStateWithLifecycle(initialValue = null)
    // For episodes, show saved state (inLibrary); for songs, show liked state
    val isEpisode = librarySong?.song?.isEpisode == true
    val isLiked = if (isEpisode) librarySong?.song?.inLibrary != null else librarySong?.song?.liked == true

    val view = androidx.compose.ui.platform.LocalView.current
    // Same as the player's heart: liking by tap makes it grow a little, wobble once and settle.
    val scale = remember { androidx.compose.animation.core.Animatable(1f) }
    val rotation = remember { androidx.compose.animation.core.Animatable(0f) }
    var tapped by remember { mutableStateOf(false) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    val unlikeGuard = com.metrolist.music.ui.component.rememberUnlikeGuard(isLiked)
    val crackShake = com.metrolist.music.ui.component.rememberCrackShake(unlikeGuard)
    com.metrolist.music.ui.menu.AddToPlaylistDialog(
        isVisible = showAddToPlaylist,
        onGetSong = { listOf(songId) },
        onGetSongIds = { listOf(songId) },
        onDismiss = { showAddToPlaylist = false },
    )
    LaunchedEffect(isLiked) {
        if (!isLiked && tapped) {
            // The like is removed: the heart pulls back in and settles.
            scale.animateTo(0.7f, androidx.compose.animation.core.tween(120))
            scale.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 400f))
        }
        if (isLiked && tapped) {
            launch {
                scale.animateTo(1.2f, androidx.compose.animation.core.tween(160, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                scale.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 300f))
            }
            rotation.animateTo(
                0f,
                androidx.compose.animation.core.keyframes {
                    durationMillis = 520
                    -9f at 110
                    8f at 240
                    -4f at 360
                    2f at 450
                },
            )
        }
        tapped = false
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .combinedClickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onLongClick = {
                        // Holding the heart opens "Add to playlist".
                        view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                        showAddToPlaylist = true
                    },
                ) {
                    if (unlikeGuard.onTap(isLiked)) {
                        tapped = true
                        view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                        playerConnection.service.toggleLike()
                    } else {
                        // Re-Like Protection: the first tap only cracks the heart.
                        view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    }
                },
    ) {
        // Liked songs show a filled heart in the text color, like in the player.
        Icon(
            painter = painterResource(unlikeGuard.icon(isLiked)),
            contentDescription = null,
            tint = if (isLiked) com.metrolist.music.ui.theme.likedTint(onSurfaceColor) else onSurfaceColor.copy(alpha = 0.8f),
            modifier =
                Modifier
                    .size(26.dp)
                    .graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                        rotationZ = rotation.value + crackShake.value
                    },
        )
    }
}

@Composable
private fun ArtistButton(
    artistId: String,
    onSurfaceColor: Color,
) {
    val navController = LocalNavController.current
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable { navController.navigate("artist/$artistId") { launchSingleTop = true } },
    ) {
        Icon(
            painter = painterResource(R.drawable.artist),
            contentDescription = stringResource(R.string.open_artist),
            tint = onSurfaceColor.copy(alpha = 0.8f),
            modifier = Modifier.size(26.dp),
        )
    }
}

/**
 * The page's glass background, lined up with the page behind the mini player: the same blurred
 * cover drawn at screen size and shifted so the pill shows exactly the part of the page it covers
 * (the colors around it), instead of the whole cover squeezed into the pill.
 */
@Composable
private fun PageAlignedGlass(url: String) {
    var origin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    // The page's glass fills the window, so the window size is the size it is drawn at.
    val rootView = androidx.compose.ui.platform.LocalView.current.rootView
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInWindow() }
            .clipToBounds(),
    ) {
        com.metrolist.music.ui.component.PageGlassBackground(
            url = url,
            modifier =
                Modifier.layout { measurable, constraints ->
                    val placeable =
                        measurable.measure(
                            androidx.compose.ui.unit.Constraints.fixed(
                                rootView.width.coerceAtLeast(1),
                                rootView.height.coerceAtLeast(1),
                            ),
                        )
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.place(-origin.x.roundToInt(), -origin.y.roundToInt())
                    }
                },
        )
    }
}

/** The glass player background (the blurred, darkened cover) at mini player size. */
@Composable
internal fun MiniGlassBackground(thumbnailUrl: String?) {
    val context = LocalContext.current
    // Modifier.blur needs Android 12; older versions stretch a tiny image instead.
    val canBlur = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
    androidx.compose.animation.Crossfade(targetState = thumbnailUrl, animationSpec = androidx.compose.animation.core.tween(800), label = "miniGlass") { url ->
        Box(Modifier.fillMaxSize()) {
            if (url != null) {
                val imageSize = if (canBlur) 96 else 6
                AsyncImage(
                    model =
                        ImageRequest
                            .Builder(context)
                            .data(url)
                            .size(imageSize, imageSize)
                            .allowHardware(false)
                            .build(),
                    contentDescription = null,
                    // Fills the background with the cover only slightly stretched instead of zoomed in.
                    contentScale = GlassCoverScale,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .blur(40.dp),
                )
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.36f)))
            }
        }
    }
}

/** The cover and title of the song next to the current one, shown while the mini player is swiped. */
@Composable
private fun MiniSwipePreview(
    metadata: MediaMetadata?,
    onSurfaceColor: Color,
    paused: Boolean,
    coverShape: MiniPlayerCoverShape,
    modifier: Modifier = Modifier,
) {
    if (metadata == null) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxSize(),
    ) {
        // Same image (and size) as the mini player's own cover, so the two share one cached copy
        // and the cover doesn't reload when the swiped-in song becomes the current one.
        val thumbnailUrl = remember(metadata.thumbnailUrl) { metadata.thumbnailUrl?.resize(120, 120) }
        // Same size, scale and paused look as the mini player's own cover.
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(46.dp)
                    .graphicsLayer {
                        val artScale = if (paused) 0.88f else 1f
                        scaleX = artScale
                        scaleY = artScale
                    }.clip(miniCoverShape(coverShape)),
        ) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (paused) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)))
                Icon(
                    painter = painterResource(R.drawable.player_play),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.Center, modifier = Modifier.weight(1f)) {
            Text(
                text = metadata.title,
                color = onSurfaceColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
            if (metadata.artists.any { it.name.isNotBlank() }) {
                Text(
                    text = metadata.artists.joinToString { it.name },
                    color = onSurfaceColor.copy(alpha = 0.7f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}

/** Room kept left of the mini player cover for the ring of "Album cover surround". */
private val MiniCoverRingRoom = 6.dp

private val MiniSquareCoverShape = RoundedCornerShape(10.dp)

private fun miniCoverShape(shape: MiniPlayerCoverShape): Shape =
    if (shape == MiniPlayerCoverShape.SQUARE) MiniSquareCoverShape else CircleShape

private const val MiniDiscBaseTurnMs = 20_000L
private const val MiniDiscMaxAdjustMs = 3_000L

/**
 * How long one turn of the disc takes for a song. About 20 s, nudged by at most 3 s so that a
 * whole number of turns fits the song and the disc is upright again exactly when it ends. When
 * no nudge that small fits, it stays at 20 s.
 */
internal fun miniDiscTurnMs(durationMs: Long): Long {
    if (durationMs <= 0L) return MiniDiscBaseTurnMs
    val turns = durationMs.toDouble() / MiniDiscBaseTurnMs
    return listOf(floor(turns).toLong(), ceil(turns).toLong())
        .filter { it >= 1L }
        .map { durationMs / it }
        .filter { abs(it - MiniDiscBaseTurnMs) <= MiniDiscMaxAdjustMs }
        .minByOrNull { abs(it - MiniDiscBaseTurnMs) }
        ?: MiniDiscBaseTurnMs
}

/** The disc's angle (clockwise, 0 = upright) at a position in the song. */
internal fun miniDiscAngle(positionMs: Long, durationMs: Long): Float {
    val turn = miniDiscTurnMs(durationMs)
    val pos = positionMs.coerceAtLeast(0L)
    return (pos % turn).toFloat() / turn * 360f
}

/**
 * Song progress as a ring just outside the cover (so the visible cover stays the same size).
 * It starts at the top centre and runs clockwise, following the cover's rounded square or circle.
 * Progress is read while drawing only.
 */
private fun Modifier.coverProgressRing(
    round: Boolean,
    color: Color,
    progress: () -> Float,
): Modifier =
    drawWithCache {
        val stroke = 2.5.dp.toPx()
        val offset = 2.dp.toPx() + stroke / 2f
        val left = -offset
        val top = -offset
        val right = size.width + offset
        val bottom = size.height + offset
        val path = Path()
        val cx = size.width / 2f
        if (round) {
            path.moveTo(cx, top)
            path.arcTo(Rect(left, top, right, bottom), -90f, 180f, false)
            path.arcTo(Rect(left, top, right, bottom), 90f, 180f, false)
        } else {
            val r = 10.dp.toPx() + offset
            val d = 2f * r
            path.moveTo(cx, top)
            path.lineTo(right - r, top)
            path.arcTo(Rect(right - d, top, right, top + d), -90f, 90f, false)
            path.lineTo(right, bottom - r)
            path.arcTo(Rect(right - d, bottom - d, right, bottom), 0f, 90f, false)
            path.lineTo(left + r, bottom)
            path.arcTo(Rect(left, bottom - d, left + d, bottom), 90f, 90f, false)
            path.lineTo(left, top + r)
            path.arcTo(Rect(left, top, left + d, top + d), 180f, 90f, false)
            path.lineTo(cx, top)
        }
        val measure = PathMeasure()
        measure.setPath(path, false)
        val length = measure.length
        val segment = Path()
        val ringStroke = Stroke(width = stroke, cap = StrokeCap.Round)
        onDrawWithContent {
            drawContent()
            val p = progress()
            if (p <= 0f || length <= 0f) return@onDrawWithContent
            segment.reset()
            measure.getSegment(0f, length * p, segment, true)
            drawPath(segment, color = color, style = ringStroke)
        }
    }
