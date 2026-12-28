/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.blend

import android.content.Context
import android.util.AttributeSet
import com.google.zxing.BarcodeFormat
import com.google.zxing.Result
import com.google.zxing.ResultPoint
import com.journeyapps.barcodescanner.BarcodeCallback
import com.journeyapps.barcodescanner.BarcodeResult
import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.metrolist.music.R
import com.metrolist.music.blend.TasteScan

/** The scanner page. Its own class so the manifest can let it turn with the phone. */
class TasteScannerActivity : CaptureActivity() {
    override fun initializeContent(): DecoratedBarcodeView {
        setContentView(R.layout.taste_scanner)
        return findViewById(R.id.taste_scanner)
    }
}

/** Where the library stops at the first QR code, this keeps reading until the photo is in too. */
class TasteScannerView
@JvmOverloads
constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : DecoratedBarcodeView(context, attrs) {
    private var giveUpOnPhoto: Runnable? = null

    override fun decodeSingle(callback: BarcodeCallback) {
        val scan = TasteScan()
        var finished = false

        fun finish() {
            if (finished) return
            finished = true
            giveUpOnPhoto?.let(::removeCallbacks)
            barcodeView.stopDecoding()
            callback.barcodeResult(BarcodeResult(Result(scan.text, null, null, BarcodeFormat.QR_CODE), null))
        }

        decodeContinuous(
            object : BarcodeCallback {
                override fun barcodeResult(result: BarcodeResult) {
                    scan.add(result.text ?: return)
                    if (scan.isComplete) {
                        finish()
                    } else if (scan.text != null && giveUpOnPhoto == null) {
                        setStatusText(context.getString(R.string.blend_scan_photo))
                        giveUpOnPhoto = Runnable { finish() }.also { postDelayed(it, PHOTO_WAIT_MS) }
                    }
                }

                override fun possibleResultPoints(resultPoints: List<ResultPoint>) = callback.possibleResultPoints(resultPoints)
            },
        )
    }

    override fun onDetachedFromWindow() {
        giveUpOnPhoto?.let(::removeCallbacks)
        super.onDetachedFromWindow()
    }

    private companion object {
        /** After this the playlist is made without the photo. */
        const val PHOTO_WAIT_MS = 8_000L
    }
}
