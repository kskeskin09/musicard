/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

@file:OptIn(ExperimentalSharedTransitionApi::class, androidx.compose.animation.ExperimentalAnimationApi::class)

package com.metrolist.music.ui.utils

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.currentCompositeKeyHashCode
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.metrolist.innertube.models.AlbumItem
import com.metrolist.innertube.models.PlaylistItem
import com.metrolist.innertube.models.YTItem
import com.metrolist.music.db.entities.Playlist
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.ui.Modifier
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDeepLink
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable as navComposable

/** The shared-transition area around the app's pages (set around the NavHost). */
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

/** The page's own enter / exit animation, for elements that travel between pages. */
val LocalNavAnimatedScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Album covers seen on cards, so the album page can show the cover on its first frame. */
object AlbumCoverPreviewCache {
    private val covers = android.util.LruCache<String, String>(300)

    operator fun get(albumId: String): String? = covers.get(albumId)

    fun put(
        albumId: String,
        url: String?,
    ) {
        if (url != null) covers.put(albumId, url)
    }
}

/** Covers of YouTube playlists seen on cards, for the first frame of their page. */
object PlaylistCoverPreviewCache {
    private val covers = android.util.LruCache<String, String>(300)

    operator fun get(playlistId: String): String? = covers.get(playlistId.removePrefix("VL"))

    fun put(
        playlistId: String,
        url: String?,
    ) {
        if (url != null) covers.put(playlistId.removePrefix("VL"), url)
    }
}

fun albumCoverKey(albumId: String): String = "album_cover_$albumId"

/** [playlistId] is the id in the route of the playlist's page (YouTube's own, or the local one). */
fun playlistCoverKey(playlistId: String): String = "playlist_cover_${playlistId.removePrefix("VL")}"

/** The cover key of a library playlist, by the page a tap on it opens. */
fun playlistCoverKey(playlist: Playlist): String {
    val browseId = playlist.playlist.browseId
    val opensOnline = !playlist.playlist.isEditable && playlist.songCount == 0 && browseId != null
    return playlistCoverKey(if (opensOnline) browseId!! else playlist.id)
}

/**
 * The cover key of a list without a cover of its own on its card (Liked, Top, Downloaded…), by the
 * [route] of its page. The card's icon turns into the page's cover while it grows.
 */
fun listCoverKey(route: String): String = "$ListCoverPrefix$route"

private const val ListCoverPrefix = "list_cover_"

/**
 * Knows which cover card was tapped, so exactly that one travels to the page it opens. The same
 * album or playlist is often on a page more than once, and preparing every cover on screen for the
 * trip would cost time while scrolling, so only the few covers next to the finger are prepared.
 */
object CoverSources {
    class Source(
        val page: String,
        val key: String,
        val slot: Long,
    ) {
        var coordinates: LayoutCoordinates? = null
    }

    private val sources = ArrayList<Source>()

    // For each page (by its back stack entry) the covers last touched: cover key to its place.
    // Kept while other pages are open on top, so the cover also finds its way back.
    private val touched = mutableStateMapOf<String, Map<String, Long>>()
    private val pages = ArrayDeque<String>()

    fun add(source: Source) {
        sources.add(source)
    }

    fun remove(source: Source) {
        sources.remove(source)
    }

    fun isTouched(source: Source): Boolean = touched[source.page]?.get(source.key) == source.slot

    /** A finger went down at [position] in [root]. */
    fun onDown(
        root: LayoutCoordinates,
        position: Offset,
    ) {
        if (!root.isAttached) return
        sources
            .mapNotNull { source ->
                val coordinates = source.coordinates?.takeIf { it.isAttached } ?: return@mapNotNull null
                val bounds = root.localBoundingBoxOf(coordinates)
                if (bounds.isEmpty) null else source to distance(bounds, position)
            }.groupBy { it.first.page }
            .forEach { (page, near) ->
                val nearest = near.sortedBy { it.second }.distinctBy { it.first.key }.take(MAX_PREPARED)
                touched[page] = nearest.associate { it.first.key to it.first.slot }
                pages.remove(page)
                pages.addLast(page)
            }
        while (pages.size > MAX_PAGES) touched.remove(pages.removeFirst())
    }

    private fun distance(
        bounds: Rect,
        position: Offset,
    ): Float {
        val dx = maxOf(bounds.left - position.x, position.x - bounds.right, 0f)
        val dy = maxOf(bounds.top - position.y, position.y - bounds.bottom, 0f)
        return dx * dx + dy * dy
    }

    private const val MAX_PREPARED = 4
    private const val MAX_PAGES = 30
}

/** Tells [CoverSources] where the finger goes down; put around all pages. */
fun Modifier.trackCoverTouches(): Modifier =
    composed {
        val root = remember { arrayOfNulls<LayoutCoordinates>(1) }
        onPlaced { root[0] = it }.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                root[0]?.let { CoverSources.onDown(it, down.position) }
            }
        }
    }

/**
 * For the cover on a card: once the card is tapped, the cover grows from it into its place on the
 * page that opens (see [sharedCoverTarget]), and shrinks back on the way out.
 */
@Composable
fun Modifier.sharedCoverSource(key: String?): Modifier {
    if (key == null || LocalSharedTransitionScope.current == null) return this
    val page = (LocalViewModelStoreOwner.current as? NavBackStackEntry)?.id ?: return this
    val slot = currentCompositeKeyHashCode
    val source = remember(page, key, slot) { CoverSources.Source(page, key, slot) }
    DisposableEffect(source) {
        CoverSources.add(source)
        onDispose { CoverSources.remove(source) }
    }
    val touched by remember(source) { derivedStateOf { CoverSources.isTouched(source) } }
    val placed = onPlaced { source.coordinates = it }
    return if (touched) placed.sharedCoverTarget(key) else placed
}

/**
 * Lets a cover on an opening page join the trip only once its counterpart on the page being left
 * knows that it is leaving. A cover inside a list learns that a frame late, and with two covers both
 * claiming to be the destination Compose mixes up their places: going back, the cover first shot up
 * off the screen and then fell down onto its card.
 */
private class CoverArrival(
    private val key: String,
    private val page: AnimatedVisibilityScope,
) {
    var visible by mutableStateOf(page.transition.targetState == EnterExitState.Visible)

    private val before = all[key].orEmpty().filter { it.page !== page }
    private val counterpartLeaves by derivedStateOf { before.none { it.visible } }
    private var joined = false

    /** Once on its way it stays so, also when a back gesture is given up halfway. */
    val ready: Boolean
        get() {
            if (!joined) joined = counterpartLeaves
            return joined
        }

    init {
        all[key] = all[key].orEmpty() + this
    }

    fun leave() {
        visible = false
        val left = all[key].orEmpty() - this
        if (left.isEmpty()) all.remove(key) else all[key] = left
    }

    companion object {
        private val all = HashMap<String, List<CoverArrival>>()
    }
}

/** For the cover on a page: the place a tapped card's cover with the same [key] grows into. */
@Composable
fun Modifier.sharedCoverTarget(key: String): Modifier {
    val sharedScope = LocalSharedTransitionScope.current ?: return this
    val animatedScope = LocalNavAnimatedScope.current ?: return this
    val arrival = remember(key, animatedScope) { CoverArrival(key, animatedScope) }
    DisposableEffect(arrival) {
        onDispose { arrival.leave() }
    }
    val visible = animatedScope.transition.targetState == EnterExitState.Visible
    SideEffect { arrival.visible = visible }
    if (!arrival.ready) return this
    return with(sharedScope) {
        val state = rememberSharedContentState(key = key)
        if (key.startsWith(ListCoverPrefix)) {
            // The card shows an icon, the page covers: one fades into the other on the way.
            this@sharedCoverTarget.sharedBounds(
                sharedContentState = state,
                animatedVisibilityScope = animatedScope,
                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillBounds),
            )
        } else {
            this@sharedCoverTarget.sharedElement(
                sharedContentState = state,
                animatedVisibilityScope = animatedScope,
            )
        }
    }
}

/** [sharedCoverSource] for an album's card, whose cover the album page also shows at once. */
@Composable
fun Modifier.albumCoverSource(
    albumId: String,
    thumbnailUrl: String?,
): Modifier {
    AlbumCoverPreviewCache.put(albumId, thumbnailUrl)
    return sharedCoverSource(albumCoverKey(albumId))
}

/** [sharedCoverSource] for YouTube's albums and playlists; other items stay as they are. */
@Composable
fun Modifier.coverSource(item: YTItem): Modifier =
    when (item) {
        is AlbumItem -> albumCoverSource(item.id, item.thumbnail)
        is PlaylistItem -> {
            PlaylistCoverPreviewCache.put(item.id, item.thumbnail)
            sharedCoverSource(playlistCoverKey(item.id))
        }
        else -> this
    }

/** Navigation's composable, also handing the page's animation to [LocalNavAnimatedScope]. */
fun NavGraphBuilder.composable(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    deepLinks: List<NavDeepLink> = emptyList(),
    enterTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition?)? = null,
    exitTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition?)? = null,
    popEnterTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition?)? = enterTransition,
    popExitTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition?)? = exitTransition,
    content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    navComposable(
        route = route,
        arguments = arguments,
        deepLinks = deepLinks,
        enterTransition = enterTransition,
        exitTransition = exitTransition,
        popEnterTransition = popEnterTransition,
        popExitTransition = popExitTransition,
    ) { entry: NavBackStackEntry ->
        // The page's insets depend on the current route (top bar or not), which changes the moment
        // another page is opened. A page that is leaving keeps the insets it had, so it doesn't
        // jump up while it animates out.
        // "Leaving" is read from the same back stack state the insets are worked out from, so it
        // switches in the very same frame (the page transition itself only starts a frame later).
        val insets = com.metrolist.music.LocalPlayerAwareWindowInsets.current
        val held = remember { arrayOf(insets) }
        val navController = com.metrolist.music.LocalNavController.current
        val currentEntry by navController.currentBackStackEntryAsState()
        val leaving =
            (currentEntry != null && currentEntry?.id != entry.id) ||
                transition.targetState == androidx.compose.animation.EnterExitState.PostExit
        if (!leaving) held[0] = insets
        CompositionLocalProvider(
            LocalNavAnimatedScope provides this,
            com.metrolist.music.LocalPlayerAwareWindowInsets provides (if (leaving) held[0] else insets),
        ) {
            content(entry)
        }
    }
}
