/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.PI
import kotlin.math.sin

/**
 * The Wrap background: a gradient with large, blurred colour blobs that drift slowly, plus a few
 * soft bubbles that float upwards. Each card gets its own colours, layout and pace.
 *
 * The blobs are drawn as radial gradients, so they look soft on every Android version; from
 * Android 12 a real blur is added on top. Every motion uses whole cycles of one loop, so the
 * animation never jumps when it restarts.
 */
@Composable
internal fun WrapBubbles(
    colors: List<Color>,
    seed: Int,
    modifier: Modifier = Modifier,
    blobScale: Float = 1f,
    loopMs: Int = 60_000,
    animated: Boolean = true,
    blurred: Boolean = true,
) {
    val blobs =
        remember(seed) {
            val random = kotlin.random.Random(seed * 7919 + 13)
            List(5) { i ->
                Blob(
                    paletteIndex = i * 2 + seed,
                    x = 0.1f + random.nextFloat() * 0.8f,
                    y = 0.08f + random.nextFloat() * 0.84f,
                    radiusDp = 130f + random.nextFloat() * 120f,
                    alpha = 0.45f + random.nextFloat() * 0.3f,
                    driftX = 0.12f + random.nextFloat() * 0.14f,
                    driftY = 0.06f + random.nextFloat() * 0.1f,
                    cyclesX = 1 + random.nextInt(2),
                    cyclesY = 1 + random.nextInt(2),
                    phase = random.nextFloat(),
                )
            }
        }
    val palette = colors + colors.map { lerp(it, Color.White, 0.35f) }
    val bubbles =
        remember(seed) {
            val random = kotlin.random.Random(seed * 104729 + 7)
            List(9 + seed % 5) {
                Bubble(
                    x = random.nextFloat(),
                    y = random.nextFloat(),
                    radiusDp = 10f + random.nextFloat() * 30f,
                    alpha = 0.10f + random.nextFloat() * 0.14f,
                    rise = 1 + random.nextInt(2),
                    phase = random.nextFloat(),
                )
            }
        }
    // Moves only while asked to and while the app is in front; a paused field keeps its place.
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val running = animated && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val loopDuration = loopMs + (seed % 4) * (loopMs / 10)
    val clock = remember { Animatable(0f) }
    LaunchedEffect(running, loopDuration) {
        if (!running) return@LaunchedEffect
        while (true) {
            val remaining = ((1f - clock.value) * loopDuration).toInt().coerceAtLeast(1)
            clock.animateTo(1f, tween(remaining, easing = LinearEasing))
            clock.snapTo(0f)
        }
    }
    val canBlur = blurred && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(Brush.linearGradient(colors, start = Offset.Zero, end = Offset(600f, 2400f))),
    ) {
        Canvas(
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(if (canBlur) Modifier.blur(36.dp, BlurredEdgeTreatment.Rectangle) else Modifier),
        ) {
            val time = clock.value
            val turn = 2f * PI.toFloat()
            blobs.forEach { b ->
                val radius = b.radiusDp * density * blobScale
                val color = palette[b.paletteIndex % palette.size]
                val center =
                    Offset(
                        (b.x + b.driftX * sin(turn * (time * b.cyclesX + b.phase))) * size.width,
                        (b.y + b.driftY * sin(turn * (time * b.cyclesY + b.phase + 0.25f))) * size.height,
                    )
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            0f to color.copy(alpha = b.alpha),
                            0.55f to color.copy(alpha = b.alpha * 0.55f),
                            1f to color.copy(alpha = 0f),
                            center = center,
                            radius = radius,
                        ),
                    radius = radius,
                    center = center,
                )
            }
        }
        Canvas(
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(if (canBlur) Modifier.blur(3.dp, BlurredEdgeTreatment.Rectangle) else Modifier),
        ) {
            val time = clock.value
            val turn = 2f * PI.toFloat()
            bubbles.forEach { b ->
                val radius = b.radiusDp * density * blobScale.coerceAtLeast(0.6f)
                // Rises over the card and wraps around, with a gentle side-to-side sway.
                val y = (((b.y - time * b.rise) % 1f + 1f) % 1f * 1.3f - 0.15f) * size.height
                val x = (b.x + 0.035f * sin(turn * (time * 3f + b.phase))) * size.width
                val center = Offset(x, y)
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            0f to Color.White.copy(alpha = b.alpha * 1.4f),
                            0.7f to Color.White.copy(alpha = b.alpha),
                            1f to Color.White.copy(alpha = 0f),
                            center = center,
                            radius = radius,
                        ),
                    radius = radius,
                    center = center,
                )
            }
        }
    }
}

private class Blob(
    val paletteIndex: Int,
    val x: Float,
    val y: Float,
    val radiusDp: Float,
    val alpha: Float,
    val driftX: Float,
    val driftY: Float,
    val cyclesX: Int,
    val cyclesY: Int,
    val phase: Float,
)

private class Bubble(
    val x: Float,
    val y: Float,
    val radiusDp: Float,
    val alpha: Float,
    val rise: Int,
    val phase: Float,
)
