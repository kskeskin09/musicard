/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.blend

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.utils.parseCookieString
import com.metrolist.music.constants.InnerTubeCookieKey
import com.metrolist.music.constants.ProfileImageOffsetXKey
import com.metrolist.music.constants.ProfileImageOffsetYKey
import com.metrolist.music.constants.ProfileImageUrlKey
import com.metrolist.music.constants.ProfileImageZoomKey
import com.metrolist.music.ui.component.profileTravel
import com.metrolist.music.utils.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import kotlin.math.roundToInt

/**
 * A profile picture as friends pass it on: the address of a picture on the internet with its
 * framing, or a photo from the phone made small enough for a few QR codes.
 */
@Serializable
data class TasteAvatar(
    val url: String? = null,
    val zoom: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    /** The small photo, already framed, as Base64 text. */
    val photo: String? = null,
    /** Tells which photo belongs to a code; also there while the photo itself is still missing. */
    val photoHash: Int? = null,
) {
    val isCropped get() = zoom != 1f || offsetX != 0f || offsetY != 0f

    val isComplete get() = url != null || photo != null

    companion object {
        private const val MAX_PHOTO_BYTES = 740
        private const val PHOTO_SIZE = 80
        private const val SOURCE_SIZE = 480

        fun ofPhoto(bytes: ByteArray) =
            TasteAvatar(
                photo = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes),
                photoHash = TasteCode.photoHash(bytes),
            )

        fun photoBytes(photo: String): ByteArray? = runCatching { Base64.getUrlDecoder().decode(photo) }.getOrNull()

        /** The small photo of a friend; null for anything that isn't a small picture. */
        fun photoBitmap(photo: String): Bitmap? {
            val bytes = photoBytes(photo) ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth !in 1..512 || bounds.outHeight !in 1..512) return null
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }

        /** The picture my profile shows: the YouTube one while signed in, my own otherwise. */
        suspend fun mine(context: Context): TasteAvatar? {
            val prefs = context.dataStore.data.first()
            val signedIn = "SAPISID" in parseCookieString(prefs[InnerTubeCookieKey].orEmpty())
            val avatar =
                if (signedIn) {
                    TasteAvatar(url = YouTube.accountInfo().getOrNull()?.thumbnailUrl)
                } else {
                    TasteAvatar(
                        url = prefs[ProfileImageUrlKey]?.trim(),
                        zoom = prefs[ProfileImageZoomKey] ?: 1f,
                        offsetX = prefs[ProfileImageOffsetXKey] ?: 0f,
                        offsetY = prefs[ProfileImageOffsetYKey] ?: 0f,
                    )
                }
            val url = avatar.url?.ifBlank { null } ?: return null
            return if (TasteCode.fitsAsLink(url, avatar.isCropped)) avatar else shrink(context, url, avatar)
        }

        private suspend fun shrink(
            context: Context,
            url: String,
            crop: TasteAvatar,
        ): TasteAvatar? =
            withContext(Dispatchers.Default) {
                val request =
                    ImageRequest
                        .Builder(context)
                        .data(url)
                        .size(SOURCE_SIZE)
                        .allowHardware(false)
                        .build()
                val source = context.imageLoader.execute(request).image?.toBitmap() ?: return@withContext null
                // The same framing CroppedProfileImage shows, in the picture's own pixels.
                val short = minOf(source.width, source.height)
                val side = short / crop.zoom
                val (travelX, travelY) = profileTravel(short.toFloat(), source.width.toFloat() / source.height, crop.zoom)
                val left = (source.width - side) / 2 - crop.offsetX * travelX / crop.zoom
                val top = (source.height - side) / 2 - crop.offsetY * travelY / crop.zoom
                val frame = Rect(left.roundToInt(), top.roundToInt(), (left + side).roundToInt(), (top + side).roundToInt())
                encode(source, frame)?.let(::ofPhoto)
            }

        /** The best looking version of the [frame] of [source] that is small enough. */
        internal fun encode(
            source: Bitmap,
            frame: Rect,
        ): ByteArray? {
            for (size in listOf(PHOTO_SIZE, PHOTO_SIZE * 3 / 4, PHOTO_SIZE / 2)) {
                // Halved step by step first: scaling a lot in one go leaves jagged edges.
                var picture = Bitmap.createBitmap(source, frame.left.coerceAtLeast(0), frame.top.coerceAtLeast(0), frame.fitWidth(source), frame.fitHeight(source))
                while (picture.width >= size * 2 && picture.height >= size * 2) picture = scaled(picture, picture.width / 2, picture.height / 2)
                picture = scaled(picture, size, size)
                for (quality in 80 downTo 5 step 5) {
                    val out = ByteArrayOutputStream()
                    @Suppress("DEPRECATION")
                    val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
                    picture.compress(format, quality, out)
                    onlyPicture(out.toByteArray())?.takeIf { it.size <= MAX_PHOTO_BYTES }?.let { return it }
                }
            }
            return null
        }

        /** Android adds a color profile of over 500 bytes to every WebP; this leaves just the picture in. */
        private fun onlyPicture(webp: ByteArray): ByteArray? {
            val data = ByteBuffer.wrap(webp).order(ByteOrder.LITTLE_ENDIAN)
            var at = 12 // "RIFF", the size and "WEBP"
            while (at + 8 <= webp.size) {
                val size = data.getInt(at + 4)
                val next = at + 8 + size + size % 2
                if (String(webp, at, 4, Charsets.US_ASCII) == "VP8 ") {
                    if (next > webp.size) return null
                    return ByteBuffer
                        .allocate(12 + next - at)
                        .order(ByteOrder.LITTLE_ENDIAN)
                        .put("RIFF".toByteArray())
                        .putInt(4 + next - at)
                        .put("WEBP".toByteArray())
                        .put(webp, at, next - at)
                        .array()
                }
                if (size < 0) return null
                at = next
            }
            return null
        }

        private fun Rect.fitWidth(source: Bitmap) = width().coerceIn(1, source.width - left.coerceAtLeast(0))

        private fun Rect.fitHeight(source: Bitmap) = height().coerceIn(1, source.height - top.coerceAtLeast(0))

        private fun scaled(
            source: Bitmap,
            width: Int,
            height: Int,
        ): Bitmap {
            val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            Canvas(result).run {
                // No see-through corners: they would cost room in the code.
                drawColor(android.graphics.Color.WHITE)
                drawBitmap(source, null, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            return result
        }
    }
}
