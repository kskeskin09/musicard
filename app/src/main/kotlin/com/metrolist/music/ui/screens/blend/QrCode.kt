/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.blend

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.ByteMatrix
import com.google.zxing.qrcode.encoder.Encoder
import kotlinx.coroutines.delay
import kotlin.math.floor

internal fun qrMatrix(text: String): ByteMatrix =
    // A screen has no dirt or folds, so the lowest error correction is enough and keeps the
    // squares large. Compact mode packs the capital letters of the code tighter than the address.
    Encoder.encode(text, ErrorCorrectionLevel.L, mapOf(EncodeHintType.QR_COMPACT to true)).matrix

private const val FIRST_CODE_MS = 650L
private const val OTHER_CODE_MS = 450L

/**
 * Draws [texts] as QR codes, one after the other in a loop when there are several. Needs a white
 * frame around it (the quiet zone) to be readable.
 */
@Composable
internal fun QrCode(
    texts: List<String>,
    modifier: Modifier = Modifier,
) {
    val matrices = remember(texts) { texts.map(::qrMatrix) }
    var shown by remember(texts) { mutableIntStateOf(0) }
    if (texts.size > 1) {
        LaunchedEffect(texts) {
            while (true) {
                delay(if (shown == 0) FIRST_CODE_MS else OTHER_CODE_MS)
                shown = (shown + 1) % texts.size
            }
        }
    }
    val matrix = matrices[shown]
    Canvas(modifier) {
        // Whole pixels per square, so every line is equally sharp.
        val cell = floor(size.minDimension / matrix.width).coerceAtLeast(1f)
        val inset = Offset((size.width - cell * matrix.width) / 2, (size.height - cell * matrix.height) / 2)
        for (y in 0 until matrix.height) {
            var x = 0
            while (x < matrix.width) {
                if (matrix.get(x, y).toInt() != 1) {
                    x++
                    continue
                }
                val start = x
                while (x < matrix.width && matrix.get(x, y).toInt() == 1) x++
                drawRect(Color.Black, inset + Offset(start * cell, y * cell), Size((x - start) * cell, cell))
            }
        }
    }
}
