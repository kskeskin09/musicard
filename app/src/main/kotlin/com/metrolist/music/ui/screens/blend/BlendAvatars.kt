/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.blend

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.metrolist.music.R
import com.metrolist.music.blend.TasteAvatar
import com.metrolist.music.blend.TasteBlend
import com.metrolist.music.ui.component.CroppedProfileImage
import com.metrolist.music.ui.component.ProfileCrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private val AvatarSize = 46.dp
private val AvatarStep = 32.dp
private const val BEAM_MS = 750
private const val BEAM_DELAY_MS = 200L

/** How much of the outline the light covers, and in how many pieces it fades out behind. */
private const val BEAM_LENGTH = 0.32f
private const val BEAM_PIECES = 24

/**
 * The way of the light around the avatars, 0 to 1. It runs once each time the page comes into
 * view: opened, returned to, or brought back from the background. Kept by the page, so scrolling
 * the cover away and back doesn't start it again.
 */
@Composable
fun rememberAvatarBeam(ready: Boolean): Animatable<Float, *> {
    val beam = remember { Animatable(1f) }
    var visits by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        visits++
        onPauseOrDispose { }
    }
    LaunchedEffect(visits, ready) {
        if (!ready || visits == 0) return@LaunchedEffect
        beam.snapTo(0f)
        delay(BEAM_DELAY_MS)
        beam.animateTo(1f, tween(BEAM_MS, easing = FastOutSlowInEasing))
    }
    return beam
}

/** The two friends' pictures, one over the other, on the corner of their playlist's cover. */
@Composable
fun BlendAvatars(
    blend: TasteBlend,
    beam: Animatable<Float, *>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // Mine as it is now; the one from when the playlist was made until that is known.
    val mine by produceState(blend.myAvatar, blend.myAvatar) {
        value =
            try {
                TasteAvatar.mine(context) ?: value
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                value
            }
    }
    Box(
        modifier
            .size(AvatarStep + AvatarSize, AvatarSize)
            .avatarBeam(beam)
            .clickable(
                interactionSource = null,
                indication = null,
                onClickLabel = stringResource(R.string.blend_open_story),
                onClick = onClick,
            ),
    ) {
        Avatar(mine, blend.myName, Color(0xFFFF5F6D), Modifier)
        Avatar(blend.friendAvatar, blend.friendName, Color(0xFF7B2FF7), Modifier.offset(x = AvatarStep))
    }
}

@Composable
private fun Avatar(
    avatar: TasteAvatar?,
    name: String,
    color: Color,
    modifier: Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(AvatarSize).clip(CircleShape).background(color),
    ) {
        // Seen when there is no picture, or while it can't be loaded.
        Text(name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp)
        // Tiny, so read right here: the letter doesn't show first.
        val photo = remember(avatar?.photo) { avatar?.photo?.let(TasteAvatar::photoBitmap)?.asImageBitmap() }
        if (photo != null) {
            Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else if (avatar?.url != null) {
            CroppedProfileImage(
                url = avatar.url,
                crop = ProfileCrop(avatar.zoom, avatar.offsetX, avatar.offsetY),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** A thin rim around both circles and the light that shoots along its outer edge. */
private fun Modifier.avatarBeam(beam: Animatable<Float, *>) =
    drawWithCache {
        val circle = size.height
        val left = Path().apply { addOval(Rect(0f, 0f, circle, circle)) }
        val right = Path().apply { addOval(Rect(size.width - circle, 0f, size.width, circle)) }
        val outline = PathMeasure().apply { setPath(Path().apply { op(left, right, PathOperation.Union) }, false) }
        val rim = Stroke(2.dp.toPx())
        // Only the front is round: round ends inside the fading tail would show as beads.
        val core = Stroke(2.5.dp.toPx())
        val tip = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round)
        val piece = Path()
        onDrawWithContent {
            drawContent()
            // Like two coins: the lower one's rim ends where the upper one lies on it.
            clipPath(right, ClipOp.Difference) { drawPath(left, Color.Black.copy(alpha = 0.55f), style = rim) }
            drawPath(right, Color.Black.copy(alpha = 0.55f), style = rim)
            val progress = beam.value
            if (progress <= 0f || progress >= 1f) return@onDrawWithContent
            val length = outline.length
            // The head goes all the way round and the tail follows it out.
            val head = progress * (1 + BEAM_LENGTH)
            for (i in 0 until BEAM_PIECES) {
                val from = (head - BEAM_LENGTH * (BEAM_PIECES - i) / BEAM_PIECES).coerceIn(0f, 1f)
                val to = (head - BEAM_LENGTH * (BEAM_PIECES - i - 1) / BEAM_PIECES).coerceIn(0f, 1f)
                if (to <= from) continue
                piece.reset()
                outline.getSegment(from * length, to * length, piece, true)
                val strength = (i + 1f) / BEAM_PIECES
                drawPath(piece, Color(0xFFFF7BD5).copy(alpha = 0.35f * strength), style = Stroke(13.dp.toPx() * strength))
                drawPath(piece, Color(0xFFFFC46B).copy(alpha = 0.7f * strength), style = Stroke(6.dp.toPx() * strength))
                drawPath(piece, Color.White.copy(alpha = strength), style = if (i == BEAM_PIECES - 1) tip else core)
            }
        }
    }
