package com.interhost.sizefit.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.interhost.sizefit.model.CompressionPreset
import com.interhost.sizefit.model.PdfPageSize
import com.interhost.sizefit.model.ProcessedFileResult
import com.interhost.sizefit.model.SelectedFile
import com.interhost.sizefit.util.FileUtils
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

object PdfEngine {

    private const val A4_WIDTH_PT = 595
    private const val A4_HEIGHT_PT = 842

    /**
     * Converts multiple selected images into a single compressed PDF file.
     */
    fun imagesToPdf(
        context: Context,
        files: List<SelectedFile>,
        preset: CompressionPreset,
        pageSize: PdfPageSize,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): ProcessedFileResult {
        val pdfDocument = PdfDocument()
        var totalInputBytes = 0L

        try {
            files.forEachIndexed { index, selectedFile ->
                totalInputBytes += selectedFile.sizeBytes
                val decoded = ImageCompressor.decodeWithExifRotation(
                    context,
                    selectedFile.uri,
                    maxDimension = preset.maxDimensionPx
                ) ?: throw IllegalStateException("Cannot decode ${selectedFile.name}")

                // Re-encode through JPEG to apply compression preset inside the PDF page
                val jpegBytes = ByteArrayOutputStream().use { out ->
                    decoded.compress(Bitmap.CompressFormat.JPEG, preset.jpegQuality, out)
                    out.toByteArray()
                }
                decoded.recycle()

                val compressedBitmap = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)

                val pageWidth: Int
                val pageHeight: Int
                val drawRect: RectF

                if (pageSize == PdfPageSize.A4) {
                    val isLandscape = compressedBitmap.width > compressedBitmap.height
                    pageWidth = if (isLandscape) A4_HEIGHT_PT else A4_WIDTH_PT
                    pageHeight = if (isLandscape) A4_WIDTH_PT else A4_HEIGHT_PT
                    val margin = 16f
                    val availW = pageWidth - margin * 2
                    val availH = pageHeight - margin * 2
                    val scale = min(availW / compressedBitmap.width, availH / compressedBitmap.height)
                    val dstW = compressedBitmap.width * scale
                    val dstH = compressedBitmap.height * scale
                    val left = (pageWidth - dstW) / 2f
                    val top = (pageHeight - dstH) / 2f
                    drawRect = RectF(left, top, left + dstW, top + dstH)
                } else {
                    pageWidth = compressedBitmap.width.coerceAtLeast(1)
                    pageHeight = compressedBitmap.height.coerceAtLeast(1)
                    drawRect = RectF(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat())
                }

                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index + 1).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas: Canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(compressedBitmap, null, drawRect, null)
                pdfDocument.finishPage(page)
                compressedBitmap.recycle()

                onProgress(index + 1, files.size)
            }

            val outName = "SizeFit_${System.currentTimeMillis()}.pdf"
            val outFile = File(FileUtils.getOutputCacheDir(context), outName)
            FileOutputStream(outFile).use { pdfDocument.writeTo(it) }

            return ProcessedFileResult(
                outputFile = outFile,
                displayName = outName,
                mimeType = "application/pdf",
                originalSizeBytes = if (totalInputBytes > 0) totalInputBytes else outFile.length(),
                compressedSizeBytes = outFile.length(),
                isImage = false,
                pageCount = files.size
            )
        } finally {
            pdfDocument.close()
        }
    }

    /**
     * Reads page count for a PDF Uri.
     */
    fun getPdfPageCount(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { it.pageCount }
            } ?: 0
        } catch (_: Exception) {
            0
        }
    }

    /**
     * Compresses an existing PDF by rasterizing pages at reduced DPI and re-encoding as JPEG.
     */
    fun compressPdf(
        context: Context,
        uri: Uri,
        originalName: String,
        originalSizeBytes: Long,
        preset: CompressionPreset,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): ProcessedFileResult {
        val tempInput = File(FileUtils.getOutputCacheDir(context), "tmp_in_${System.currentTimeMillis()}.pdf")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempInput).use { out -> input.copyTo(out) }
        } ?: throw IllegalStateException("Cannot read PDF")

        val pfd = ParcelFileDescriptor.open(tempInput, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = PdfRenderer(pfd)
        val pdfDocument = PdfDocument()

        try {
            val pageCount = renderer.pageCount
            for (i in 0 until pageCount) {
                val page = renderer.openPage(i)
                val targetScale = when (preset) {
                    CompressionPreset.SMALL -> 1.15f
                    CompressionPreset.MEDIUM -> 1.5f
                    CompressionPreset.HIGH -> 2.0f
                }
                val renderW = (page.width * targetScale).roundToInt().coerceIn(300, preset.maxDimensionPx)
                val renderH = (page.height * targetScale).roundToInt().coerceIn(300, preset.maxDimensionPx)

                val renderBitmap = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
                val bgCanvas = Canvas(renderBitmap)
                bgCanvas.drawColor(Color.WHITE)
                page.render(renderBitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                val origPageW = page.width
                val origPageH = page.height
                page.close()

                val jpegBytes = ByteArrayOutputStream().use { out ->
                    renderBitmap.compress(Bitmap.CompressFormat.JPEG, preset.jpegQuality, out)
                    out.toByteArray()
                }
                renderBitmap.recycle()

                val jpegBitmap = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
                val pageInfo = PdfDocument.PageInfo.Builder(origPageW, origPageH, i + 1).create()
                val outPage = pdfDocument.startPage(pageInfo)
                outPage.canvas.drawColor(Color.WHITE)
                outPage.canvas.drawBitmap(
                    jpegBitmap,
                    null,
                    RectF(0f, 0f, origPageW.toFloat(), origPageH.toFloat()),
                    null
                )
                pdfDocument.finishPage(outPage)
                jpegBitmap.recycle()

                onProgress(i + 1, pageCount)
            }

            val base = FileUtils.baseNameWithoutExtension(originalName)
            val outName = "${base}_compressed.pdf"
            val outFile = File(FileUtils.getOutputCacheDir(context), "${System.currentTimeMillis()}_$outName")
            FileOutputStream(outFile).use { pdfDocument.writeTo(it) }

            return ProcessedFileResult(
                outputFile = outFile,
                displayName = outName,
                mimeType = "application/pdf",
                originalSizeBytes = if (originalSizeBytes > 0) originalSizeBytes else tempInput.length(),
                compressedSizeBytes = outFile.length(),
                isImage = false,
                pageCount = renderer.pageCount
            )
        } finally {
            pdfDocument.close()
            renderer.close()
            pfd.close()
            tempInput.delete()
        }
    }

    /**
     * Merges multiple PDF files into a single PDF document offline.
     */
    fun mergePdfs(
        context: Context,
        files: List<SelectedFile>,
        preset: CompressionPreset,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): ProcessedFileResult {
        val outDoc = PdfDocument()
        val tempFiles = mutableListOf<File>()
        var totalInputBytes = 0L
        var outPageNumber = 1

        try {
            files.forEachIndexed { fileIdx, selectedFile ->
                totalInputBytes += selectedFile.sizeBytes
                val tempIn = File(
                    FileUtils.getOutputCacheDir(context),
                    "tmp_merge_${fileIdx}_${System.currentTimeMillis()}.pdf"
                )
                tempFiles.add(tempIn)
                context.contentResolver.openInputStream(selectedFile.uri)?.use { input ->
                    FileOutputStream(tempIn).use { out -> input.copyTo(out) }
                } ?: throw IllegalStateException("Cannot read ${selectedFile.name}")

                ParcelFileDescriptor.open(tempIn, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val targetScale = when (preset) {
                            CompressionPreset.SMALL -> 1.15f
                            CompressionPreset.MEDIUM -> 1.5f
                            CompressionPreset.HIGH -> 2.0f
                        }
                        for (p in 0 until renderer.pageCount) {
                            val page = renderer.openPage(p)
                            val origW = page.width
                            val origH = page.height
                            val renderW = (origW * targetScale).roundToInt().coerceIn(300, preset.maxDimensionPx)
                            val renderH = (origH * targetScale).roundToInt().coerceIn(300, preset.maxDimensionPx)

                            val bmp = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            page.close()

                            val jpegBytes = ByteArrayOutputStream().use { out ->
                                bmp.compress(Bitmap.CompressFormat.JPEG, preset.jpegQuality, out)
                                out.toByteArray()
                            }
                            bmp.recycle()

                            val pageBmp = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
                            val info = PdfDocument.PageInfo.Builder(origW, origH, outPageNumber++).create()
                            val outPage = outDoc.startPage(info)
                            outPage.canvas.drawColor(Color.WHITE)
                            outPage.canvas.drawBitmap(
                                pageBmp,
                                null,
                                RectF(0f, 0f, origW.toFloat(), origH.toFloat()),
                                null
                            )
                            outDoc.finishPage(outPage)
                            pageBmp.recycle()
                        }
                    }
                }
                onProgress(fileIdx + 1, files.size)
            }

            val outName = "SizeFit_merged_${System.currentTimeMillis()}.pdf"
            val outFile = File(FileUtils.getOutputCacheDir(context), outName)
            FileOutputStream(outFile).use { outDoc.writeTo(it) }

            return ProcessedFileResult(
                outputFile = outFile,
                displayName = outName,
                mimeType = "application/pdf",
                originalSizeBytes = if (totalInputBytes > 0) totalInputBytes else outFile.length(),
                compressedSizeBytes = outFile.length(),
                isImage = false,
                pageCount = outPageNumber - 1
            )
        } finally {
            outDoc.close()
            tempFiles.forEach { it.delete() }
        }
    }
}
