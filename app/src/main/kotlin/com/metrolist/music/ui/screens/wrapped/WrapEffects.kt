/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.FileProvider
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.metrolist.music.R
import com.metrolist.music.ui.utils.resize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin

/** Bold display face for Wrap titles and big numbers (Archivo Black, SIL Open Font License). */
internal val WrapDisplayFont = FontFamily(Font(R.font.wrap_display, FontWeight.Black))

/** True while the card is the one on screen; entrance animations and counters run then. */
internal val LocalWrapActive = compositionLocalOf { true }

/**
 * Hands out the entrance order of the elements on one card, so they come in one after another.
 * Null turns entrance animations off (inside panels, rows and the share picture).
 */
internal class RevealOrder {
    private var next = 0

    fun take(): Int = next++
}

internal val LocalReveal = compositionLocalOf<RevealOrder?> { null }

/** Fades and slides an element in once its card is on screen, after the elements before it. */
@Composable
internal fun Modifier.reveal(): Modifier {
    val order = LocalReveal.current ?: return this
    val index = remember { order.take() }
    return revealAt(delayMs = 120 + index * 90)
}

/** Like [reveal] with a fixed delay; [fromScale] below 1 makes the element pop in. */
@Composable
internal fun Modifier.revealAt(
    delayMs: Int,
    fromScale: Float = 1f,
): Modifier {
    val active = LocalWrapActive.current
    val progress = remember { Animatable(0f) }
    LaunchedEffect(active) {
        if (active) {
            delay(delayMs.toLong())
            progress.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        } else {
            progress.snapTo(0f)
        }
    }
    return graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * 28f * density
        if (fromScale != 1f) {
            val scale = fromScale + (1f - fromScale) * p
            scaleX = scale
            scaleY = scale
        }
    }
}

/** Counts from 0 up to [target] once the card is on screen. */
@Composable
internal fun countUp(
    target: Long,
    delayMs: Int = 250,
    durationMs: Int = 1_400,
): Long {
    val active = LocalWrapActive.current
    val progress = remember { Animatable(0f) }
    LaunchedEffect(active, target) {
        if (active) {
            progress.snapTo(0f)
            delay(delayMs.toLong())
            progress.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing))
        } else {
            progress.snapTo(0f)
        }
    }
    return (target * progress.value).roundToLong()
}

private val ConfettiColors =
    listOf(Color(0xFFFFD166), Color(0xFFFF5F6D), Color(0xFF7BDFF2), Color(0xFFB388FF), Color(0xFF6EE7B7), Color.White)

/** A short burst of confetti from the middle of the element, [delayMs] after its card shows. */
@Composable
internal fun Modifier.confetti(delayMs: Int): Modifier {
    val active = LocalWrapActive.current
    val progress = remember { Animatable(0f) }
    val pieces =
        remember {
            val random = kotlin.random.Random(42)
            List(46) {
                val angle = (-170f + random.nextFloat() * 160f) * PI.toFloat() / 180f
                floatArrayOf(
                    cos(angle), // direction x
                    sin(angle), // direction y
                    260f + random.nextFloat() * 420f, // speed dp/s
                    random.nextFloat() * 360f, // start rotation
                    -540f + random.nextFloat() * 1080f, // spin deg/s
                    random.nextInt(ConfettiColors.size).toFloat(),
                )
            }
        }
    LaunchedEffect(active) {
        progress.snapTo(0f)
        if (active) {
            delay(delayMs.toLong())
            progress.animateTo(1f, tween(2_200, easing = LinearEasing))
        }
    }
    return drawWithContent {
        drawContent()
        val p = progress.value
        if (p <= 0f || p >= 1f) return@drawWithContent
        val t = p * 2.2f
        val origin = Offset(size.width / 2f, size.height / 2f)
        val gravity = 900f * density
        val fade = if (p > 0.7f) (1f - p) / 0.3f else 1f
        pieces.forEach { c ->
            val speed = c[2] * density
            val position =
                Offset(
                    origin.x + c[0] * speed * t,
                    origin.y + c[1] * speed * t + 0.5f * gravity * t * t,
                )
            rotate(c[3] + c[4] * t, position) {
                drawRect(
                    color = ConfettiColors[c[5].toInt()].copy(alpha = fade),
                    topLeft = Offset(position.x - 3f * density, position.y - 5f * density),
                    size = Size(6f * density, 10f * density),
                )
            }
        }
    }
}

/**
 * Three background colours taken from a cover: deep, vivid and soft, darkened so white text
 * stays readable. Null when the cover can't be loaded.
 */
internal suspend fun coverColors(
    context: Context,
    url: String,
): List<Color>? =
    withContext(Dispatchers.IO) {
        val request =
            ImageRequest
                .Builder(context)
                .data(url.resize(160, 160))
                .size(160, 160)
                .allowHardware(false)
                .build()
        val bitmap = runCatching { context.imageLoader.execute(request).image?.toBitmap() }.getOrNull() ?: return@withContext null
        val palette = withContext(Dispatchers.Default) { Palette.from(bitmap).maximumColorCount(16).generate() }
        val dominant = palette.dominantSwatch ?: return@withContext null
        val deep = palette.darkVibrantSwatch ?: palette.darkMutedSwatch ?: dominant
        val vivid = palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: dominant
        val soft = palette.mutedSwatch ?: palette.lightMutedSwatch ?: dominant
        listOf(
            lerp(Color(deep.rgb), Color.Black, 0.55f),
            lerp(Color(vivid.rgb), Color.Black, 0.3f),
            lerp(Color(soft.rgb), Color.Black, 0.4f),
        )
    }

internal fun traitIcon(trait: ListenerTrait): Int =
    when (trait) {
        ListenerTrait.NIGHT_OWL -> R.drawable.bedtime
        ListenerTrait.EARLY_BIRD -> R.drawable.wrap_sunny
        ListenerTrait.WEEKENDER -> R.drawable.wrap_celebration
        ListenerTrait.EXPLORER -> R.drawable.explore_outlined
        ListenerTrait.LOYAL_FAN -> R.drawable.favorite
        ListenerTrait.REPEATER -> R.drawable.repeat
        ListenerTrait.MARATHONER -> R.drawable.wrap_run
        ListenerTrait.STEADY -> R.drawable.streak_flame
        ListenerTrait.GENRE_TRAVELER -> R.drawable.language
        ListenerTrait.MUSIC_LOVER -> R.drawable.headphones
    }

/** Saves [bitmap] to the share cache and opens the share sheet. */
internal suspend fun shareImage(
    context: Context,
    bitmap: Bitmap,
    fileName: String,
) {
    val uri =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "images").apply { mkdirs() }
            val file = File(dir, fileName)
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", file)
        }
    val intent =
        Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    context.startActivity(Intent.createChooser(intent, null))
}
