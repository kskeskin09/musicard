/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.theme

import android.content.Context
import androidx.compose.animation.core.animateFloat
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavBackStackEntry
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Turns a color taken from cover art into a calm background color: less saturated, and kept in a
 * lightness range that suits the theme (a little darker in dark mode, a little lighter in light
 * mode). White text stays readable on both.
 */
fun albumBackgroundColor(
    base: Color,
    darkTheme: Boolean,
): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(base.toArgb(), hsl)
    hsl[1] = (hsl[1] * 0.8f).coerceAtMost(0.55f)
    hsl[2] = if (darkTheme) hsl[2].coerceIn(0.18f, 0.28f) else hsl[2].coerceIn(0.34f, 0.44f)
    return Color(ColorUtils.HSLToColor(hsl))
}

/**
 * Player buttons in "Background color" mode: a light tint of the song's color for the filled
 * buttons and a deep shade of it for their icons. Light enough to stand out on the album
 * background, the glass cover and the light theme alike.
 */
fun playerButtonAccent(
    base: Color,
    darkPlayer: Boolean = true,
): Pair<Color, Color> {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(base.toArgb(), hsl)
    val saturation = (hsl[1] * 0.9f).coerceIn(0.25f, 0.6f)
    fun shade(lightness: Float) = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], saturation, lightness)))
    // Dark player: a brightened shade for the buttons, a deep one for their icons. Light player:
    // a darkened (still colorful) shade for the buttons, a very light one for their icons.
    return if (darkPlayer) shade(0.8f) to shade(0.16f) else shade(0.32f) to shade(0.94f)
}

/** Colors already read from covers, so a page opened again (or prefetched) starts in its color. */
private val coverColorCache = android.util.LruCache<String, Color>(200)

/** The dominant color of the image at [url], or null while it loads or if it can't be read. */
@Composable
fun rememberCoverColor(url: String?): Color? {
    val context = LocalContext.current
    var color by remember(url) { mutableStateOf(url?.let { coverColorCache.get(it) }) }
    LaunchedEffect(url) {
        if (url == null || color != null) return@LaunchedEffect
        color = loadCoverColor(context, url)
    }
    return color
}

/**
 * Like [rememberCoverColor], for the color a whole page is tinted with. A page usually learns its
 * cover only after its data has loaded, and then the cover still has to be read, so the color the
 * page had last time is saved (per page, and per [variant] of it such as a chosen period) and
 * returned until the current one is known. The page then opens in its color right away.
 */
@Composable
fun rememberPageCoverColor(
    url: String?,
    variant: String? = null,
): Color? {
    val context = LocalContext.current
    val loaded = rememberCoverColor(url)
    val entry = LocalViewModelStoreOwner.current as? NavBackStackEntry
    val pageKey =
        remember(entry, variant) {
            entry?.let {
                buildString {
                    append(it.destination.route)
                    it.destination.arguments.keys.forEach { name ->
                        @Suppress("DEPRECATION")
                        append('|').append(it.arguments?.get(name))
                    }
                    if (variant != null) append('#').append(variant)
                }
            }
        }
    var last by remember(pageKey) {
        mutableStateOf(
            pageKey?.let { key ->
                val prefs = context.getSharedPreferences(PAGE_COLOR_PREFS, Context.MODE_PRIVATE)
                if (prefs.contains(key)) Color(prefs.getInt(key, 0)) else null
            },
        )
    }
    LaunchedEffect(pageKey, loaded) {
        if (pageKey == null || loaded == null || loaded == last) return@LaunchedEffect
        last = loaded
        val prefs = context.getSharedPreferences(PAGE_COLOR_PREFS, Context.MODE_PRIVATE)
        prefs
            .edit()
            .apply { if (prefs.all.size > PAGE_COLOR_LIMIT) clear() }
            .putInt(pageKey, loaded.toArgb())
            .apply()
    }
    return loaded ?: last
}

private const val PAGE_COLOR_PREFS = "page_colors_v2"
private const val PAGE_COLOR_LIMIT = 400

/** Reads the cover color of [url] in the background so a page opened from this card starts tinted. */
@Composable
fun PrefetchCoverColor(url: String?) {
    val context = LocalContext.current
    LaunchedEffect(url) {
        if (url == null || coverColorCache.get(url) != null) return@LaunchedEffect
        loadCoverColor(context, url)
    }
}

/**
 * The page tint for [target]: jumps straight to the color when it is known right away (or within
 * a moment of opening the page), and only fades when the color arrives later.
 *
 * Returned as a state, to be read while drawing: a page read it while composing, so the whole page
 * was built again on every frame of the fade, right while it was opening.
 */
@Composable
fun rememberPageTint(target: Color, ready: Boolean): State<Color> {
    // While the page is opening the tint follows the target directly; after that it fades.
    var fading by remember { mutableStateOf(false) }
    val animatable = remember { androidx.compose.animation.Animatable(target) }
    val latestTarget by androidx.compose.runtime.rememberUpdatedState(target)
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(450)
        if (!fading) {
            animatable.snapTo(latestTarget)
            fading = true
        }
    }
    LaunchedEffect(target, ready) {
        if (!fading) {
            if (ready) {
                animatable.snapTo(target)
                fading = true
            }
            return@LaunchedEffect
        }
        animatable.animateTo(target, androidx.compose.animation.core.tween(600))
    }
    return remember { derivedStateOf { if (fading) animatable.value else latestTarget } }
}

private suspend fun loadCoverColor(
    context: Context,
    url: String,
): Color? {
    val request =
        ImageRequest
            .Builder(context)
            .data(url)
            .size(100, 100)
            .allowHardware(false)
            .build()
    val bitmap = runCatching { context.imageLoader.execute(request) }.getOrNull()?.image?.toBitmap() ?: return null
    return withContext(Dispatchers.Default) {
        val palette =
            Palette
                .from(bitmap)
                .maximumColorCount(8)
                .resizeBitmapArea(100 * 100)
                .generate()
        matchCoverColorfulness(
            Color(palette.rankedColors(1, android.graphics.Color.DKGRAY).first()),
            palette,
        )
    }.also { coverColorCache.put(url, it) }
}

/**
 * The color ranking above always prefers a colorful swatch, even when it is only a small detail
 * of the cover (a gold logo on a grey poster turns the whole page olive). So the color is
 * desaturated to match how colorful the cover is overall: a black-and-white cover gives a neutral
 * grey, a muted one a muted color, and a colorful one keeps its color.
 */
private fun matchCoverColorfulness(
    picked: Color,
    palette: Palette,
): Color {
    val swatches = palette.swatches
    val total = swatches.sumOf { it.population }
    if (total == 0) return picked
    // Population-weighted chroma (0..1) of the whole cover.
    val colorfulness =
        swatches.sumOf { swatch ->
            val r = android.graphics.Color.red(swatch.rgb)
            val g = android.graphics.Color.green(swatch.rgb)
            val b = android.graphics.Color.blue(swatch.rgb)
            (maxOf(r, g, b) - minOf(r, g, b)) / 255.0 * swatch.population
        } / total
    val keep = ((colorfulness - 0.04) / 0.12).toFloat().coerceIn(0f, 1f)
    if (keep >= 1f) return picked
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(picked.toArgb(), hsl)
    hsl[1] *= keep
    return Color(ColorUtils.HSLToColor(hsl))
}

/**
 * The even page color taken from a cover: a calm version of it, deep enough in dark mode and a
 * clear wash in light mode, with the text still readable on top.
 */
fun pageTintFor(
    cover: Color?,
    pageBackground: Color,
): Color {
    cover ?: return pageBackground
    val dark = pageBackground.luminance() < 0.5f
    return if (dark) {
        albumBackgroundColor(cover, true)
    } else {
        lerp(pageBackground, albumBackgroundColor(cover, false), 0.42f)
    }
}

/** The page color for the cover at [url], ready on the first frame when it is already known. */
@Composable
fun rememberCoverPageTint(url: String?): State<Color> {
    val pageBackground = MaterialTheme.colorScheme.background
    val cover = rememberPageCoverColor(url)
    return rememberPageTint(target = pageTintFor(cover, pageBackground), ready = cover != null)
}

/** A step lighter (dark mode) or darker (light mode) than [base], clearly set apart from it. */
fun raisedPageColor(base: Color): Color =
    if (base.luminance() < 0.5f) lerp(base, Color.White, 0.14f) else lerp(base, Color.Black, 0.09f)

/** The raised color of the page the content sits on; set by pages that are tinted. */
val LocalPageRaisedColor = compositionLocalOf<State<Color>?> { null }

/** Color of the playing song's row and of the round buttons on a page. */
@Composable
fun pageRaisedColor(): Color = LocalPageRaisedColor.current?.value ?: raisedPageColor(MaterialTheme.colorScheme.background)

/** Fills the page with its [tint], following it without composing the page again. */
fun Modifier.pageTintBackground(tint: State<Color>): Modifier = drawBehind { drawRect(tint.value) }

/** Gives everything inside the raised color that belongs to a page tinted [tint]. */
@Composable
fun TintedPageColors(
    tint: State<Color>,
    glassUrl: String? = null,
    content: @Composable () -> Unit,
) {
    PageFadeColors.Register(tint, glassUrl)
    val raised = remember(tint) { derivedStateOf { raisedPageColor(tint.value) } }
    CompositionLocalProvider(LocalPageRaisedColor provides raised, content = content)
}

/**
 * The color of the cover-tinted page on screen, so the fade toward the tab bar and the mini
 * player can use it instead of the plain background. The page shown last wins while two pages
 * are on screen during a page change.
 */
object PageFadeColors {
    private class Entry(tint: State<Color>, glassUrl: String?) {
        var tint by mutableStateOf(tint)
        val color: Color get() = tint.value

        // The cover blurred behind the page when it uses the Glass background.
        var glassUrl by mutableStateOf(glassUrl)

        // Set once the page starts going away (it was shown and is now being left).
        var leaving by mutableStateOf(false)

        // How far the page is shown (0..1), following its own enter / exit animation, so the
        // colors change together with the page instead of before it.
        var shownState by mutableStateOf<State<Float>?>(null)
        val shown: Float get() = shownState?.value ?: 1f

        // The page's animation is heading away from the screen (also while a back gesture drags it).
        var exiting by mutableStateOf(false)

        val goingAway: Boolean get() = leaving || exiting
    }

    private val entries = mutableStateListOf<Entry>()

    val current: Color?
        get() = entries.lastOrNull { !it.goingAway }?.color

    /**
     * The page color on screen right now, blended with [fallback] (the color used when no
     * tinted page is shown) as far as the pages are shown during a page change. [map] turns a
     * page color into the wanted shade (for example the raised color) before blending.
     */
    fun blend(
        fallback: Color,
        map: (Color) -> Color = { it },
    ): Color {
        val shown = entries.lastOrNull { !it.goingAway }
        val leaving = entries.lastOrNull { it.goingAway }
        return when {
            shown != null -> lerp(leaving?.color?.let(map) ?: fallback, map(shown.color), shown.shown)
            leaving != null -> lerp(fallback, map(leaving.color), leaving.shown)
            else -> fallback
        }
    }

    /** The cover behind the page on screen when it uses the Glass background, else null. */
    val currentGlassUrl: String? by derivedStateOf {
        val shown = entries.lastOrNull { !it.goingAway }
        val leaving = entries.lastOrNull { it.goingAway }
        // A glass can't be blended, so it switches halfway through the page change.
        when {
            shown != null && (leaving == null || shown.shown >= 0.5f) -> shown.glassUrl
            leaving != null && leaving.shown >= 0.5f -> leaving.glassUrl
            else -> shown?.glassUrl
        }
    }

    @Composable
    fun Register(
        tint: State<Color>,
        glassUrl: String? = null,
    ) {
        val entry = remember { Entry(tint, glassUrl) }
        val transition = com.metrolist.music.ui.utils.LocalNavAnimatedScope.current?.transition
        val shownState =
            transition?.animateFloat(
                transitionSpec = { androidx.compose.animation.core.tween(200) },
                label = "pageShown",
            ) { if (it == androidx.compose.animation.EnterExitState.Visible) 1f else 0f }
        val exiting = transition != null && transition.targetState != androidx.compose.animation.EnterExitState.Visible
        SideEffect {
            entry.tint = tint
            entry.glassUrl = glassUrl
            entry.shownState = shownState
            entry.exiting = exiting
        }
        val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
        // The whole app's lifecycle. The page also pauses when the app goes to the background
        // (home, recents), and that must not count as leaving the page: the mini player and the
        // bottom fade would flash the plain theme color while the app slides away and back.
        val appLifecycle =
            androidx.compose.ui.platform.LocalView.current
                .findViewTreeLifecycleOwner()
                ?.lifecycle
        DisposableEffect(entry, lifecycle, appLifecycle) {
            entries.add(entry)
            val observer =
                androidx.lifecycle.LifecycleEventObserver { _, event ->
                    when (event) {
                        androidx.lifecycle.Lifecycle.Event.ON_RESUME -> entry.leaving = false
                        // The app is already out of RESUMED when its own pause reaches the page,
                        // so only a pause while the app stays on screen is a page change.
                        androidx.lifecycle.Lifecycle.Event.ON_PAUSE ->
                            if (appLifecycle == null ||
                                (
                                    appLifecycle !== lifecycle &&
                                        appLifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
                                )
                            ) {
                                entry.leaving = true
                            }
                        else -> Unit
                    }
                }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                entries.remove(entry)
            }
        }
    }
}
