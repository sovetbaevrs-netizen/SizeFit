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

        require(targetSizeBytes > 0)
        val safeTarget = targetSizeBytes.coerceAtLeast(10 * 1024L)
        var current = bitmap
        var bestBytes: ByteArray
        var finalWidth: Int
        var finalHeight: Int
        try {
            while (true) {
                bestBytes = if (format == OutputImageFormat.PNG)
                    encodeBitmap(current, compressFormat, 100)
                else binarySearchQuality(current, compressFormat, safeTarget)
                    ?: encodeBitmap(current, compressFormat, 20)
                if (bestBytes.size <= safeTarget) break
                check(current.width > 1 || current.height > 1) { "Cannot reach requested size" }
                val (w, h) = ScaleMath.next(current.width, current.height, bestBytes.size.toLong(), safeTarget)
                val next = Bitmap.createScaledBitmap(current, w, h, true)
                if (next !== current) current.recycle()
                current = next
            }
            finalWidth = current.width
            finalHeight = current.height
        } finally {
            if (!current.isRecycled) current.recycle()
        }
        val baseName = FileUtils.baseNameWithoutExtension(originalName)
        val outName = "${baseName}_sizefit.${format.extension}"
        val outFile = File.createTempFile("image_", ".${format.extension}", FileUtils.getOutputCacheDir(context))
        try { FileOutputStream(outFile).use { it.write(bestBytes) } }
        catch (e: Exception) { outFile.delete(); throw e }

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
        check(bitmap.compress(format, quality, baos)) { "Image encoding failed" }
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

        val orientation = readExifOrientation(context, uri)
        val rotated = if (orientation in 2..8) {
            val matrix = Matrix().apply {
                when (orientation) {
                    2 -> setScale(-1f, 1f)
                    3 -> setRotate(180f)
                    4 -> setScale(1f, -1f)
                    5 -> { setRotate(90f); postScale(-1f, 1f) }
                    6 -> setRotate(90f)
                    7 -> { setRotate(-90f); postScale(-1f, 1f) }
                    8 -> setRotate(-90f)
                }
            }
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

    private fun readExifOrientation(context: Context, uri: Uri): Int =
        runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
}
