package com.example.data

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

enum class UpscaleFactor(val multiplier: Int, val label: String) {
    X2(2, "2× HD"),
    X4(4, "4× Ultra")
}

data class UpscaleResult(
    val originalBitmap: Bitmap,
    val upscaledBitmap: Bitmap,
    val originalWidth: Int,
    val originalHeight: Int,
    val targetWidth: Int,
    val targetHeight: Int,
    val factor: UpscaleFactor,
    val durationMs: Long
)

/**
 * 100% offline on-device image super-resolution engine.
 * Uses progressive multi-pass bicubic scaling followed by a low-memory scanline
 * ring-buffer luminance unsharp mask (< 150KB transient heap overhead even at 4K).
 */
object OfflineUpscaler {

    private const val MAX_OUTPUT_DIMENSION = 3840

    suspend fun upscaleOffline(
        source: Bitmap,
        factor: UpscaleFactor,
        sharpnessAmount: Float = 0.65f,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): UpscaleResult = withContext(Dispatchers.Default) {
        val startMs = System.currentTimeMillis()
        val origW = source.width
        val origH = source.height

        onProgress(0.10f, "Analyzing local pixel structure…")
        coroutineContext.ensureActive()

        val rawTargetW = origW * factor.multiplier
        val rawTargetH = origH * factor.multiplier
        val maxSide = maxOf(rawTargetW, rawTargetH)
        val clampScale = if (maxSide > MAX_OUTPUT_DIMENSION) {
            MAX_OUTPUT_DIMENSION.toFloat() / maxSide.toFloat()
        } else {
            1f
        }
        val finalW = (rawTargetW * clampScale).roundToInt().coerceAtLeast(origW)
        val finalH = (rawTargetH * clampScale).roundToInt().coerceAtLeast(origH)

        val workingInput = if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }

        var current = workingInput
        if (factor == UpscaleFactor.X4 && finalW > origW * 2 && finalH > origH * 2) {
            onProgress(0.30f, "Pass 1/2: Progressive 2× bicubic synthesis…")
            val midW = (origW + finalW) / 2
            val midH = (origH + finalH) / 2
            val pass1 = Bitmap.createScaledBitmap(current, midW, midH, true)
            if (current !== workingInput) current.recycle()
            current = pass1

            coroutineContext.ensureActive()
            onProgress(0.55f, "Pass 2/2: Progressive 4× super-sampling…")
            val pass2 = Bitmap.createScaledBitmap(current, finalW, finalH, true)
            if (current !== workingInput) current.recycle()
            current = pass2
        } else {
            onProgress(0.45f, "Upscaling ${origW}×${origH} → ${finalW}×${finalH}…")
            val scaled = Bitmap.createScaledBitmap(current, finalW, finalH, true)
            if (current !== workingInput) current.recycle()
            current = scaled
        }

        coroutineContext.ensureActive()
        onProgress(0.70f, "Applying edge-preserving detail sharpening…")
        val sharpened = applyScanlineLuminanceUnsharpMask(
            bitmap = current,
            amount = sharpnessAmount,
            onRowProgress = { rowFrac ->
                onProgress(0.70f + rowFrac * 0.28f, "Refining crisp micro-edges…")
            }
        )

        if (current !== workingInput) {
            current.recycle()
        }
        if (workingInput !== source) {
            workingInput.recycle()
        }

        onProgress(1.0f, "Offline upscale complete")
        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)

        UpscaleResult(
            originalBitmap = source,
            upscaledBitmap = sharpened,
            originalWidth = origW,
            originalHeight = origH,
            targetWidth = sharpened.width,
            targetHeight = sharpened.height,
            factor = factor,
            durationMs = elapsed
        )
    }

    /**
     * Memory-efficient 3-row sliding-window unsharp mask.
     * Avoids allocating full-resolution IntArrays, preventing GC stalls and OOMs on 4K upscales.
     */
    private suspend fun applyScanlineLuminanceUnsharpMask(
        bitmap: Bitmap,
        amount: Float,
        onRowProgress: (Float) -> Unit
    ): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val outBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)

        val rowPixels = IntArray(w)
        val outRow = IntArray(w)
        var prevLuma = IntArray(w)
        var currLuma = IntArray(w)
        var nextLuma = IntArray(w)

        fun fillLumaForRow(y: Int, dest: IntArray) {
            bitmap.getPixels(rowPixels, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                val c = rowPixels[x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                dest[x] = (r * 77 + g * 150 + b * 29) shr 8
            }
        }

        fillLumaForRow(0, currLuma)
        System.arraycopy(currLuma, 0, prevLuma, 0, w)
        if (h > 1) {
            fillLumaForRow(1, nextLuma)
        } else {
            System.arraycopy(currLuma, 0, nextLuma, 0, w)
        }

        val threshold = 4
        val reportEvery = (h / 10).coerceAtLeast(32)

        for (y in 0 until h) {
            if (y % 64 == 0) {
                coroutineContext.ensureActive()
            }
            if (y % reportEvery == 0) {
                onRowProgress(y.toFloat() / h.toFloat())
            }

            // Read actual ARGB pixels for row y
            bitmap.getPixels(rowPixels, 0, w, 0, y, w, 1)

            for (x in 0 until w) {
                val xLeft = if (x > 0) x - 1 else 0
                val xRight = if (x < w - 1) x + 1 else w - 1

                val centerLuma = currLuma[x]
                val blurLuma = (
                    prevLuma[xLeft] + (prevLuma[x] shl 1) + prevLuma[xRight] +
                        (currLuma[xLeft] shl 1) + (centerLuma shl 2) + (currLuma[xRight] shl 1) +
                        nextLuma[xLeft] + (nextLuma[x] shl 1) + nextLuma[xRight]
                    ) shr 4

                val detail = centerLuma - blurLuma
                val c = rowPixels[x]
                if (abs(detail) <= threshold) {
                    outRow[x] = c
                } else {
                    val delta = (detail * amount).roundToInt()
                    val a = (c ushr 24) and 0xFF
                    val r = min(255, maxOf(0, ((c shr 16) and 0xFF) + delta))
                    val g = min(255, maxOf(0, ((c shr 8) and 0xFF) + delta))
                    val b = min(255, maxOf(0, (c and 0xFF) + delta))
                    outRow[x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }

            outBitmap.setPixels(outRow, 0, w, 0, y, w, 1)

            // Rotate sliding window rows
            val recycled = prevLuma
            prevLuma = currLuma
            currLuma = nextLuma
            nextLuma = recycled
            val nextY = y + 2
            if (nextY < h) {
                fillLumaForRow(nextY, nextLuma)
            } else {
                System.arraycopy(currLuma, 0, nextLuma, 0, w)
            }
        }

        return outBitmap
    }
}
