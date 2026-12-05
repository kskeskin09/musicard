/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import coil3.imageLoader
import androidx.compose.runtime.SideEffect
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.metrolist.music.LocalListenTogetherManager
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.constants.CropAlbumArtKey
import com.metrolist.music.constants.HidePlayerThumbnailKey
import com.metrolist.music.constants.PlayerBackgroundStyle
import com.metrolist.music.constants.PlayerBackgroundStyleKey
import com.metrolist.music.constants.PlayerHorizontalPadding
import com.metrolist.music.constants.SeekExtraSeconds
import com.metrolist.music.constants.SwipeThumbnailKey
import com.metrolist.music.constants.ThumbnailCornerRadius
import com.metrolist.music.listentogether.RoomRole
import com.metrolist.music.ui.component.CastButton
import com.metrolist.music.utils.rememberEnumPreference
import com.metrolist.music.utils.rememberPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Pre-calculated thumbnail dimensions to avoid repeated calculations during recomposition.
 * All values are computed once and cached.
 */
@Immutable
data class ThumbnailDimensions(
    val itemWidth: Dp,
    val containerSize: Dp,
    val thumbnailSize: Dp,
    val cornerRadius: Dp
)

private val CompactThumbnailCornerRadius = 20.dp
private const val PausedThumbnailScale = 0.93f

/**
 * Cached media items data to prevent recalculation on every recomposition.
 */
@Immutable
data class MediaItemsData(
    val items: List<MediaItem>,
    val currentIndex: Int
)

/**
 * Calculate thumbnail dimensions once based on container size.
 * This function is marked as @Stable to indicate it produces stable results.
 * In landscape mode, uses the smaller dimension (height) to ensure square thumbnail fits.
 */
@Stable
private fun calculateThumbnailDimensions(
    containerWidth: Dp,
    containerHeight: Dp = containerWidth,
    horizontalPadding: Dp = PlayerHorizontalPadding,
    cornerRadius: Dp = 6.dp,
    isLandscape: Boolean = false,
    fitHeight: Boolean = false,
): ThumbnailDimensions {
    // In landscape, use height as the constraining dimension for a square thumbnail
    val effectiveSize = when {
        isLandscape -> minOf(containerWidth, containerHeight) - (horizontalPadding * 2)
        fitHeight -> minOf(containerWidth - (horizontalPadding * 2), containerHeight)
        else -> containerWidth - (horizontalPadding * 2)
    }
    return ThumbnailDimensions(
        itemWidth = containerWidth,
        containerSize = containerWidth,
        thumbnailSize = effectiveSize,
        cornerRadius = cornerRadius
    )
}

/**
 * Get media items for the thumbnail carousel.
 * Calculates previous, current, and next items based on shuffle mode.
 */
@Stable
private fun getMediaItems(
    player: Player,
    swipeThumbnail: Boolean
): MediaItemsData {
    val timeline = player.currentTimeline
    val currentIndex = player.currentMediaItemIndex
    val shuffleModeEnabled = player.shuffleModeEnabled
    
    val currentMediaItem = try {
        player.currentMediaItem
    } catch (e: Exception) { null }
    
    val previousMediaItem = if (swipeThumbnail && !timeline.isEmpty) {
        val previousIndex = timeline.getPreviousWindowIndex(
            currentIndex,
            Player.REPEAT_MODE_OFF,
            shuffleModeEnabled
        )
        if (previousIndex != C.INDEX_UNSET) {
            try { player.getMediaItemAt(previousIndex) } catch (e: Exception) { null }
        } else null
    } else null

    val nextMediaItem = if (swipeThumbnail && !timeline.isEmpty) {
        val nextIndex = timeline.getNextWindowIndex(
            currentIndex,
            Player.REPEAT_MODE_OFF,
            shuffleModeEnabled
        )
        if (nextIndex != C.INDEX_UNSET) {
            try { player.getMediaItemAt(nextIndex) } catch (e: Exception) { null }
        } else null
    } else null

    val items = listOfNotNull(previousMediaItem, currentMediaItem, nextMediaItem)
    val currentMediaIndex = items.indexOf(currentMediaItem)
    
    return MediaItemsData(items, currentMediaIndex)
}

/**
 * Get text color based on player background style.
 * Computed once per background style change.
 */
@Stable
@Composable
private fun getTextColor(playerBackground: PlayerBackgroundStyle): Color {
    return when (playerBackground) {
        PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.onBackground
        PlayerBackgroundStyle.BLUR -> Color.White
        PlayerBackgroundStyle.GRADIENT -> Color.White
    }
}

/**
 * Shared with the edge-to-edge art: the art carousel's scroll state and each item's artwork, so
 * that art can slide along with the (invisible) carousel when songs change.
 */
class ThumbnailCarousel {
    var gridState by mutableStateOf<androidx.compose.foundation.lazy.grid.LazyGridState?>(null)
    var artworks by mutableStateOf<List<String?>>(emptyList())
    var keys by mutableStateOf<List<String>>(emptyList())

    /** Where the carousel is, in items (2.5 = halfway between the third and fourth art). */
    fun position(): Float {
        val state = gridState ?: return 0f
        val width = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.width ?: return state.firstVisibleItemIndex.toFloat()
        if (width <= 0) return state.firstVisibleItemIndex.toFloat()
        return state.firstVisibleItemIndex + state.firstVisibleItemScrollOffset / width.toFloat()
    }
}

/**
 * Whether song changes slide the art (Appearance > Song change animation), unless battery
 * optimization turns that off right now.
 */
@Composable
fun rememberSongChangeSlide(): Boolean {
    val pref by rememberPreference(com.metrolist.music.constants.SongChangeAnimationKey, defaultValue = true)
    return pref && !com.metrolist.music.utils.LocalBatterySaver.current.songChangeAnimation
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Thumbnail(
    sliderPositionProvider: () -> Long?,
    modifier: Modifier = Modifier,
    isPlayerExpanded: () -> Boolean = { true },
    isLandscape: Boolean = false,
    isListenTogetherGuest: Boolean = false,
    // Card layout: no "Now playing" header, art fits the given height, rounder corners,
    // and the art shrinks slightly while paused.
    compact: Boolean = false,
    isPlaying: Boolean = true,
    // Overrides the art's corner radius frame by frame (read only while drawing).
    cornerRadiusProvider: (() -> Dp)? = null,
    carousel: ThumbnailCarousel? = null,
    // Holding the cover (the playing song's menu).
    onLongPress: (() -> Unit)? = null,
    // Color of the header texts; by default white / the theme's text color.
    textColor: Color? = null,
    // Where the "+5 sec" / "-5 sec" label goes. Given: the caller draws it (the big player draws
    // it outside, so it also shows over edge-to-edge art). Not given: drawn here over the art.
    seekLabel: SeekLabelState? = null,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current
    val swipeScope = androidx.compose.runtime.rememberCoroutineScope()

    // Collect states
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val error by playerConnection.error.collectAsState()
    val queueTitle by playerConnection.queueTitle.collectAsStateWithLifecycle()
    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsStateWithLifecycle()
    val canSkipNext by playerConnection.canSkipNext.collectAsStateWithLifecycle()

    // Preferences - computed once
    // Disable swipe for Listen Together guests
    val swipeThumbnailPref by rememberPreference(SwipeThumbnailKey, true)
    val swipeThumbnail = swipeThumbnailPref && !isListenTogetherGuest
    val hidePlayerThumbnail by rememberPreference(HidePlayerThumbnailKey, false)
    val cropAlbumArt by rememberPreference(CropAlbumArtKey, true)
    val playerBackground by rememberEnumPreference(
        key = PlayerBackgroundStyleKey,
        defaultValue = PlayerBackgroundStyle.DEFAULT
    )
    
    // Pre-calculate text color based on background style
    val textBackgroundColor = textColor ?: getTextColor(playerBackground)
    
    // Grid state
    
    // Calculate media items data - memoized
    val mediaItemsData by remember(
        playerConnection.player.currentMediaItemIndex,
        playerConnection.player.shuffleModeEnabled,
        swipeThumbnail,
        mediaMetadata
    ) {
        derivedStateOf {
            getMediaItems(playerConnection.player, swipeThumbnail)
        }
    }
    
    val mediaItems = mediaItemsData.items
    val currentMediaIndex = mediaItemsData.currentIndex
    // Starts on the current song's art, so opening the player shows it right away.
    val thumbnailLazyGridState = rememberLazyGridState(initialFirstVisibleItemIndex = currentMediaIndex.coerceAtLeast(0))
    val slide = rememberSongChangeSlide()
    val artworks =
        remember(mediaItems, mediaMetadata?.id, mediaMetadata?.thumbnailUrl) {
            mediaItems.map { item ->
                if (item.mediaId == mediaMetadata?.id && !mediaMetadata?.thumbnailUrl.isNullOrBlank()) {
                    mediaMetadata?.thumbnailUrl
                } else {
                    item.mediaMetadata.artworkUri?.toString()
                }
            }
        }
    if (carousel != null) {
        SideEffect {
            carousel.gridState = thumbnailLazyGridState
            carousel.artworks = artworks
            carousel.keys = mediaItems.map { it.mediaId }
        }
    }
    // Loads the neighbouring songs' art ahead of time, so a song change shows the new art at
    // once instead of waiting for it to download.
    LaunchedEffect(artworks, currentMediaIndex) {
        val loader = context.imageLoader
        for (offset in listOf(1, -1, 2)) {
            val url = artworks.getOrNull(currentMediaIndex + offset) ?: continue
            loader.enqueue(ImageRequest.Builder(context).data(url).build())
        }
    }

    // Snap behavior - created once per grid state
    val thumbnailSnapLayoutInfoProvider = remember(thumbnailLazyGridState) {
        ThumbnailSnapLayoutInfoProvider(
            lazyGridState = thumbnailLazyGridState,
            positionInLayout = { layoutSize, itemSize ->
                (layoutSize / 2f - itemSize / 2f)
            },
            velocityThreshold = 500f
        )
    }


    // Handle swipe to change song. Checked when a scroll the user started by dragging comes to
    // rest: reading the offset while the fling settles could miss the last frame (the scroll is
    // already over by then), which left the next song's art on screen without changing the song.
    val latestCurrentMediaIndex by rememberUpdatedState(currentMediaIndex)
    val latestCanSkipNext by rememberUpdatedState(canSkipNext)
    val latestCanSkipPrevious by rememberUpdatedState(canSkipPrevious)
    LaunchedEffect(thumbnailLazyGridState, swipeThumbnail) {
        if (!swipeThumbnail) return@LaunchedEffect
        var userDragged = false
        launch {
            thumbnailLazyGridState.interactionSource.interactions.collect { interaction ->
                if (interaction is DragInteraction.Start) userDragged = true
            }
        }
        snapshotFlow { thumbnailLazyGridState.isScrollInProgress }.collect { inProgress ->
            if (inProgress || !userDragged) return@collect
            userDragged = false
            val layoutInfo = thumbnailLazyGridState.layoutInfo
            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
            val settled =
                layoutInfo.visibleItemsInfo
                    .minByOrNull { abs(it.offset.x + it.size.width / 2 - viewportCenter) }
                    ?.index ?: return@collect
            val current = latestCurrentMediaIndex
            if (current < 0) return@collect
            if (settled > current && latestCanSkipNext) {
                swipeScope.swipeToSong(playerConnection.player, next = true)
            } else if (settled < current && latestCanSkipPrevious) {
                swipeScope.swipeToSong(playerConnection.player, next = false)
            }
        }
    }

    // Slide to the new song's art when the song changes. The grid keeps the art that was showing
    // in place while the list around it is rebuilt, so this starts from the previous song. If the
    // user already swiped to the new art there is nothing left to do.
    var shownMediaId by remember { mutableStateOf(mediaMetadata?.id) }
    LaunchedEffect(mediaMetadata, canSkipPrevious, canSkipNext, playerConnection.player.currentMediaItemIndex) {
        val index = currentMediaIndex
        if (index !in mediaItems.indices) return@LaunchedEffect
        val previousId = shownMediaId
        val currentId = mediaItems[index].mediaId
        shownMediaId = currentId
        val settledKey =
            thumbnailLazyGridState.layoutInfo.visibleItemsInfo
                .firstOrNull()
                ?.key
                ?.takeIf { thumbnailLazyGridState.firstVisibleItemScrollOffset == 0 }
        try {
            // Same song as before (the player was just opened, or only the queue changed): jump
            // straight to its art. Animating here made the art slide in every time the player
            // was expanded, as if the song had changed.
            if (settledKey == currentId || previousId == currentId) {
                thumbnailLazyGridState.scrollToItem(index)
                return@LaunchedEffect
            }
            val from = mediaItems.indexOfFirst { it.mediaId == previousId }
            if (from >= 0 && from != index && settledKey == previousId) {
                thumbnailLazyGridState.scrollToItem(from)
            }
            if (slide) {
                thumbnailLazyGridState.animateScrollToItem(index)
            } else {
                thumbnailLazyGridState.scrollToItem(index)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            thumbnailLazyGridState.scrollToItem(index)
        }
    }

    // Seek label ("+5 sec" / "-5 sec") shown after a double-tap seek
    val ownSeekLabel = remember { SeekLabelState() }
    val seekLabelState = seekLabel ?: ownSeekLabel

    Box(
        modifier = modifier
            .graphicsLayer {
                // Use hardware layer for entire Thumbnail to ensure smooth 120Hz animations
                compositingStrategy = CompositingStrategy.Offscreen
            }
    ) {
        // Error view
        AnimatedVisibility(
            visible = error != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .padding(32.dp)
                .align(Alignment.Center),
        ) {
            error?.let { playbackError ->
                PlaybackError(
                    error = playbackError,
                    retry = playerConnection.player::prepare,
                )
            }
        }

        // Main thumbnail view
        AnimatedVisibility(
            visible = error == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .fillMaxSize()
                .then(if (!isLandscape && !compact) Modifier.statusBarsPadding() else Modifier),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (isLandscape) Arrangement.Center else Arrangement.Top
            ) {
                // Now Playing header - hide in landscape mode
                if (!isLandscape && !compact) {
                    ThumbnailHeader(
                        queueTitle = queueTitle,
                        albumTitle = mediaMetadata?.album?.title,
                        textColor = textBackgroundColor
                    )
                }
                
                // Thumbnail content
                BoxWithConstraints(
                    contentAlignment = Alignment.Center,
                    modifier = if (isLandscape) {
                        Modifier.weight(1f, false)
                    } else {
                        Modifier.fillMaxSize()
                    }
                ) {
                    // Calculate dimensions once per size change, considering landscape mode
                    val dimensions = remember(maxWidth, maxHeight, isLandscape, compact) {
                        calculateThumbnailDimensions(
                            containerWidth = maxWidth,
                            containerHeight = maxHeight,
                            cornerRadius = if (compact) CompactThumbnailCornerRadius else 6.dp,
                            isLandscape = isLandscape,
                            fitHeight = compact,
                        )
                    }

                    // Remember the onSeek callback to prevent recomposition
                    val onSeekCallback = remember(seekLabelState) {
                        { direction: String, showEffect: Boolean ->
                            if (showEffect) seekLabelState.show(direction)
                        }
                    }
                    
                    // Derive scroll enabled state to prevent unnecessary recomposition
                    val isScrollEnabled by remember(swipeThumbnail, slide) {
                        derivedStateOf { swipeThumbnail && slide && isPlayerExpanded() }
                    }
                    
                    LazyHorizontalGrid(
                        state = thumbnailLazyGridState,
                        rows = GridCells.Fixed(1),
                        flingBehavior = rememberSnapFlingBehavior(thumbnailSnapLayoutInfoProvider),
                        userScrollEnabled = isScrollEnabled,
                        modifier = (if (isLandscape) {
                            Modifier.size(dimensions.thumbnailSize + (PlayerHorizontalPadding * 2))
                        } else {
                            Modifier.fillMaxSize()
                        }).pointerInput(slide, swipeThumbnail) {
                            // No slide: the carousel doesn't move under the finger; a sideways
                            // swipe changes the song and the new art simply replaces the old.
                            if (slide || !swipeThumbnail) return@pointerInput
                            var dragged = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { dragged = 0f },
                                onDragEnd = {
                                    val threshold = size.width / 5f
                                    val forward = if (layoutDirection == LayoutDirection.Rtl) dragged > 0 else dragged < 0
                                    if (abs(dragged) > threshold) {
                                        if (forward && latestCanSkipNext) {
                                            swipeScope.swipeToSong(playerConnection.player, next = true)
                                        } else if (!forward && latestCanSkipPrevious) {
                                            swipeScope.swipeToSong(playerConnection.player, next = false)
                                        }
                                    }
                                },
                            ) { change, amount ->
                                change.consume()
                                dragged += amount
                            }
                        }
                    ) {
                        items(
                            items = mediaItems,
                            key = { item -> 
                                item.mediaId.ifEmpty { "unknown_${item.hashCode()}" }
                            }
                        ) { item ->
                            ThumbnailItem(
                                item = item,
                                dimensions = dimensions,
                                hidePlayerThumbnail = hidePlayerThumbnail,
                                cropAlbumArt = cropAlbumArt,
                                textBackgroundColor = textBackgroundColor,
                                layoutDirection = layoutDirection,
                                onSeek = onSeekCallback,
                                playerConnection = playerConnection,
                                context = context,
                                isLandscape = isLandscape,
                                isListenTogetherGuest = isListenTogetherGuest,
                                currentMediaId = mediaMetadata?.id,
                                currentMediaThumbnail = mediaMetadata?.thumbnailUrl,
                                // Every cover (also the ones swiped in) uses the paused size, so a swiped-in
                                // cover doesn't arrive big and then shrink.
                                shrink = compact && !isPlaying,
                                cornerRadiusProvider = cornerRadiusProvider,
                                onLongPress = onLongPress,
                            )
                        }
                    }
                }
            }
        }

        // Double-tap seek label near the top of the art (the caller draws it when it passed one).
        if (seekLabel == null) {
            SeekLabel(
                state = ownSeekLabel,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = SeekLabelTopPadding),
            )
        }
    }
}

/**
 * Header component showing "Now Playing" and queue/album title.
 */
@Composable
private fun ThumbnailHeader(
    queueTitle: String?,
    albumTitle: String?,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    val listenTogetherManager = LocalListenTogetherManager.current
    val listenTogetherRoleState = listenTogetherManager?.role?.collectAsStateWithLifecycle(initialValue = RoomRole.NONE)
    val isListenTogetherGuest = listenTogetherRoleState?.value == RoomRole.GUEST
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 48.dp)
        ) {
            // Listen Together indicator
            if (listenTogetherRoleState?.value != RoomRole.NONE) {
                Text(
                    text = stringResource(if (listenTogetherRoleState?.value == RoomRole.HOST) R.string.listen_together_hosting else R.string.listen_together_listening),
                    style = MaterialTheme.typography.titleMedium,
                    color = textColor
                )
            } else {
                Text(
                    text = stringResource(R.string.now_playing),
                    style = MaterialTheme.typography.titleMedium,
                    color = textColor
                )
            }
            val playingFrom = queueTitle ?: albumTitle
            if (!playingFrom.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = playingFrom,
                    style = MaterialTheme.typography.titleMedium,
                    color = textColor.copy(alpha = 0.8f),
                    maxLines = 1,
                    modifier = Modifier.basicMarquee()
                )
            }
        }
    }
}

/**
 * Individual thumbnail item in the carousel.
 */
@Composable
private fun ThumbnailItem(
    item: MediaItem,
    dimensions: ThumbnailDimensions,
    hidePlayerThumbnail: Boolean,
    cropAlbumArt: Boolean,
    textBackgroundColor: Color,
    layoutDirection: LayoutDirection,
    onSeek: (String, Boolean) -> Unit,
    playerConnection: com.metrolist.music.playback.PlayerConnection,
    context: android.content.Context,
    isLandscape: Boolean = false,
    isListenTogetherGuest: Boolean = false,
    currentMediaId: String? = null,
    currentMediaThumbnail: String? = null,
    shrink: Boolean = false,
    cornerRadiusProvider: (() -> Dp)? = null,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val artScale by animateFloatAsState(
        targetValue = if (shrink) PausedThumbnailScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "artScale",
    )
    val incrementalSeekSkipEnabled by rememberPreference(SeekExtraSeconds, defaultValue = false)
    val doubleTapSeek by rememberPreference(com.metrolist.music.constants.DoubleTapSeekKey, defaultValue = true)
    val showCastButtonOnArt by rememberPreference(com.metrolist.music.constants.ShowCastButtonOnArtKey, defaultValue = false)
    var skipMultiplier by remember { mutableIntStateOf(1) }
    var lastTapTime by remember { mutableLongStateOf(0L) }
    // Read through state so a new lambda doesn't restart the tap detection.
    val hasLongPress = onLongPress != null
    val currentOnLongPress by rememberUpdatedState(onLongPress)

    Box(
        modifier = modifier
            .then(
                if (isLandscape) {
                    Modifier.size(dimensions.thumbnailSize + (PlayerHorizontalPadding * 2))
                } else {
                    Modifier
                        .width(dimensions.itemWidth)
                        .fillMaxSize()
                }
            )
            .padding(horizontal = PlayerHorizontalPadding)
            .graphicsLayer {
                // Render entire thumbnail item on separate hardware layer for smooth animations
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .pointerInput(doubleTapSeek, hasLongPress) {
                // Double-tap seek can be turned off in the settings; then no taps are waited for.
                if (!doubleTapSeek && !hasLongPress) return@pointerInput
                detectTapGestures(
                    onLongPress = if (hasLongPress) { _ -> currentOnLongPress?.invoke() } else null,
                    onDoubleTap = if (!doubleTapSeek) null else doubleTap@{ offset ->
                        if (isListenTogetherGuest) return@doubleTap
                        // Only the outer thirds seek; taps near the middle do nothing.
                        val third = size.width / 3f
                        if (offset.x > third && offset.x < size.width - third) return@doubleTap

                        val currentPosition = playerConnection.player.currentPosition
                        val duration = playerConnection.player.duration

                        val now = System.currentTimeMillis()
                        if (incrementalSeekSkipEnabled && now - lastTapTime < 1000) {
                            skipMultiplier++
                        } else {
                            skipMultiplier = 1
                        }
                        lastTapTime = now

                        val skipAmount = 5000 * skipMultiplier

                        val isLeftSide = (layoutDirection == LayoutDirection.Ltr && offset.x < size.width / 2) ||
                                (layoutDirection == LayoutDirection.Rtl && offset.x > size.width / 2)

                        if (isLeftSide) {
                            playerConnection.player.seekTo((currentPosition - skipAmount).coerceAtLeast(0))
                            onSeek(context.getString(R.string.seek_backward_short, skipAmount / 1000), true)
                        } else {
                            playerConnection.player.seekTo((currentPosition + skipAmount).coerceAtMost(duration))
                            onSeek(context.getString(R.string.seek_forward_short, skipAmount / 1000), true)
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = artScale
                    scaleY = artScale
                }
                .size(dimensions.thumbnailSize)
                .then(
                    if (cornerRadiusProvider != null) {
                        Modifier.graphicsLayer {
                            shape = RoundedCornerShape(cornerRadiusProvider())
                            clip = true
                        }
                    } else {
                        Modifier.clip(RoundedCornerShape(dimensions.cornerRadius))
                    },
                )
        ) {
            if (hidePlayerThumbnail) {
                HiddenThumbnailPlaceholder(textBackgroundColor = textBackgroundColor)
            } else {
                val artworkUriToUse = if (item.mediaId == currentMediaId && !currentMediaThumbnail.isNullOrBlank()) {
                    currentMediaThumbnail
                } else {
                    item.mediaMetadata.artworkUri?.toString()
                }

                ThumbnailImage(
                    artworkUri = artworkUriToUse,
                    cropArtwork = cropAlbumArt
                )
            }
        }

        // Cast button at the art's top-right corner, only when turned on in the settings
        // (otherwise Cast is in the player menu). It sits outside the scaled art, so it
        // stays in the same spot whether the song is playing or paused.
        if (showCastButtonOnArt) {
            Box(modifier = Modifier.size(dimensions.thumbnailSize)) {
                CastButton(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 6.dp, y = (-6).dp),
                    tintColor = textBackgroundColor
                )
            }
        }
    }
}

/**
 * Placeholder shown when thumbnail is hidden.
 */
@Composable
private fun HiddenThumbnailPlaceholder(
    textBackgroundColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.small_icon),
            contentDescription = stringResource(R.string.hide_player_thumbnail),
            tint = textBackgroundColor.copy(alpha = 0.7f),
            modifier = Modifier.size(120.dp)
        )
    }
}

/**
 * Actual thumbnail image with caching and hardware layer rendering.
 */
@Composable
private fun ThumbnailImage(
    artworkUri: String?,
    cropArtwork: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                // Use offscreen compositing for hardware acceleration during animations
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(artworkUri)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .networkCachePolicy(CachePolicy.ENABLED)
                .build(),
            contentDescription = null,
            contentScale = if (cropArtwork) ContentScale.Crop else ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/** The "+5 sec" / "-5 sec" label of a double-tap seek; each seek shows it again. */
class SeekLabelState {
    var text by mutableStateOf("")
        private set
    var visible by mutableStateOf(false)
    var shownAt by mutableLongStateOf(0L)
        private set

    fun show(label: String) {
        text = label
        visible = true
        shownAt = System.nanoTime()
    }
}

/** Space between the top of the art and the seek label. */
val SeekLabelTopPadding = 20.dp

/**
 * Soft label after a double-tap seek: fades in quickly, stays a moment, fades out. A new seek
 * (also a faster "+10 sec" one) keeps it up and starts the moment again.
 */
@Composable
fun SeekLabel(
    state: SeekLabelState,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(state.shownAt) {
        if (state.visible) {
            delay(900)
            state.visible = false
        }
    }
    AnimatedVisibility(
        visible = state.visible,
        enter = fadeIn(androidx.compose.animation.core.tween(120)),
        exit = fadeOut(androidx.compose.animation.core.tween(350)),
        modifier = modifier,
    ) {
        Text(
            text = state.text,
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .background(Color.Black.copy(alpha = 0.32f), RoundedCornerShape(50))
                .padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

/**
 * Swiping the art changes the song but not whether it plays, like the mini player: a paused
 * player stays paused on the new song, which starts from the beginning.
 */
private fun kotlinx.coroutines.CoroutineScope.swipeToSong(player: Player, next: Boolean) {
    val wasPlaying = player.playWhenReady
    if (next) player.seekToNext() else player.seekToPreviousMediaItem()
    if (player.playWhenReady != wasPlaying) player.playWhenReady = wasPlaying
    if (wasPlaying) return
    // Playback can be started again while the new song loads; keep it paused for that moment.
    val target = player.currentMediaItemIndex
    launch {
        val until = System.currentTimeMillis() + 500
        while (System.currentTimeMillis() < until) {
            if (player.currentMediaItemIndex != target) return@launch
            if (player.playWhenReady) player.playWhenReady = false
            delay(50)
        }
    }
}
