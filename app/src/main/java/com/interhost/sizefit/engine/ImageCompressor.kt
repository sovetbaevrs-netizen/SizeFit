package com.interhost.sizefit.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.interhost.sizefit.model.OutputImageFormat
import com.interhost.sizefit.model.ProcessedFileResult
import com.interhost.sizefit.util.FileUtils
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

object ImageCompressor {

    /**
     * Compresses an image from [uri] to fit at or below [targetSizeBytes] in [format].
     * Uses binary search on lossy quality first, then progressive downscaling if needed.
     */
    fun compressToTargetSize(
        context: Context,
        uri: Uri,
        originalName: String,
        originalSizeBytes: Long,
        targetSizeBytes: Long,
        format: OutputImageFormat
    ): ProcessedFileResult {
        var bitmap = decodeWithExifRotation(context, uri, maxDimension = 3000)
            ?: throw IllegalStateException("Cannot decode image")

        val compressFormat = when (format) {
            OutputImageFormat.JPEG -> Bitmap.CompressFormat.JPEG
            OutputImageFormat.PNG -> Bitmap.CompressFormat.PNG
            OutputImageFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
        }

        val safeTarget = targetSizeBytes.coerceAtLeast(10 * 1024L)
        var bestBytes = encodeBitmap(bitmap, compressFormat, if (format == OutputImageFormat.PNG) 100 else 92)
        var currentBitmap = bitmap

        if (bestBytes.size > safeTarget) {
            if (format == OutputImageFormat.PNG) {
                // PNG ignores quality; downscale iteratively until it fits or hits min size.
                var attempts = 0
                while (bestBytes.size > safeTarget && attempts < 10) {
                    val ratio = sqrt(safeTarget.toDouble() / bestBytes.size.toDouble())
                        .coerceIn(0.45, 0.9)
                    val newW = (currentBitmap.width * ratio).roundToInt().coerceAtLeast(200)
                    val newH = (currentBitmap.height * ratio).roundToInt().coerceAtLeast(200)
                    if (newW == currentBitmap.width && newH == currentBitmap.height) break
                    val scaled = Bitmap.createScaledBitmap(currentBitmap, newW, newH, true)
                    if (currentBitmap !== bitmap) currentBitmap.recycle()
                    currentBitmap = scaled
                    bestBytes = encodeBitmap(currentBitmap, compressFormat, 100)
                    attempts++
                }
            } else {
                // Lossy formats (JPEG / WebP): try binary search on quality first, then scale down.
                var attempts = 0
                while (bestBytes.size > safeTarget && attempts < 8) {
                    val fitted = binarySearchQuality(currentBitmap, compressFormat, safeTarget)
                    if (fitted != null) {
                        bestBytes = fitted
                        break
                    }
                    // Even at minimum acceptable quality it's still too big -> scale down
                    val lowBytes = encodeBitmap(currentBitmap, compressFormat, 25)
                    bestBytes = lowBytes
                    if (lowBytes.size <= safeTarget) break

                    val ratio = sqrt(safeTarget.toDouble() / lowBytes.size.toDouble())
                        .coerceIn(0.5, 0.88)
                    val newW = (currentBitmap.width * ratio).roundToInt().coerceAtLeast(240)
                    val newH = (currentBitmap.height * ratio).roundToInt().coerceAtLeast(240)
                    if (newW == currentBitmap.width && newH == currentBitmap.height) break
                    val scaled = Bitmap.createScaledBitmap(currentBitmap, newW, newH, true)
                    if (currentBitmap !== bitmap) currentBitmap.recycle()
                    currentBitmap = scaled
                    attempts++
                }
            }
        }

        val finalWidth = currentBitmap.width
        val finalHeight = currentBitmap.height

        if (currentBitmap !== bitmap) currentBitmap.recycle()
        bitmap.recycle()

        val baseName = FileUtils.baseNameWithoutExtension(originalName)
        val outName = "${baseName}_sizefit.${format.extension}"
        val outFile = File(FileUtils.getOutputCacheDir(context), "${System.currentTimeMillis()}_$outName")
        FileOutputStream(outFile).use { it.write(bestBytes) }

        return ProcessedFileResult(
            outputFile = outFile,
            displayName = outName,
            mimeType = format.mimeType,
            originalSizeBytes = if (originalSizeBytes > 0) originalSizeBytes else bestBytes.size.toLong(),
            compressedSizeBytes = outFile.length(),
            isImage = true,
            sourceUri = uri,
            widthPx = finalWidth,
            heightPx = finalHeight
        )
    }

    private fun binarySearchQuality(
        bitmap: Bitmap,
        format: Bitmap.CompressFormat,
        targetBytes: Long
    ): ByteArray? {
        var low = 20
        var high = 95
        var bestUnderTarget: ByteArray? = null

        while (low <= high) {
            val mid = (low + high) / 2
            val bytes = encodeBitmap(bitmap, format, mid)
            if (bytes.size <= targetBytes) {
                bestUnderTarget = bytes
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return bestUnderTarget
    }

    private fun encodeBitmap(
        bitmap: Bitmap,
        format: Bitmap.CompressFormat,
        quality: Int
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        bitmap.compress(format, quality, baos)
        return baos.toByteArray()
    }

    fun decodeWithExifRotation(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val maxSide = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxSide / sampleSize > maxDimension * 1.5) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val rawBitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null

        val rotation = readExifRotation(context, uri)
        val rotated = if (rotation != 0) {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
                .also { if (it !== rawBitmap) rawBitmap.recycle() }
        } else {
            rawBitmap
        }

        val curMax = max(rotated.width, rotated.height)
        return if (curMax > maxDimension) {
            val scale = maxDimension.toFloat() / curMax.toFloat()
            val newW = (rotated.width * scale).roundToInt().coerceAtLeast(1)
            val newH = (rotated.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(rotated, newW, newH, true)
                .also { if (it !== rotated) rotated.recycle() }
        } else {
            rotated
        }
    }

    private fun readExifRotation(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val exif = ExifInterface(input)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        } catch (_: Exception) {
            0
        }
    }
}
