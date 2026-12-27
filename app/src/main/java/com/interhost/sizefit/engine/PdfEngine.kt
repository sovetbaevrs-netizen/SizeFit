package com.interhost.sizefit.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import com.interhost.sizefit.model.CompressionPreset
import com.interhost.sizefit.model.PdfPageSize
import com.interhost.sizefit.model.ProcessedFileResult
import com.interhost.sizefit.model.SelectedFile
import com.interhost.sizefit.util.FileUtils
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import java.io.File
import java.util.Collections
import java.util.IdentityHashMap
import kotlin.math.min
import kotlin.math.roundToInt

object PdfEngine {
    private fun memory(context: Context) = MemoryUsageSetting.setupTempFileOnly().setTempDir(FileUtils.getOutputCacheDir(context))
    private fun init(context: Context) = PDFBoxResourceLoader.init(context.applicationContext)
    private fun input(context: Context, uri: Uri): File {
        val f = File.createTempFile("pdf_input_", ".pdf", FileUtils.getOutputCacheDir(context))
        try {
            requireNotNull(context.contentResolver.openInputStream(uri)).use { src ->
                f.outputStream().use { src.copyTo(it) }
            }
            return f
        } catch (e: Exception) { f.delete(); throw e }
    }
    private fun output(context: Context) = File.createTempFile("pdf_output_", ".pdf", FileUtils.getOutputCacheDir(context))
    private fun result(f: File, name: String, sourceBytes: Long, pages: Int) =
        ProcessedFileResult(f, name, "application/pdf", sourceBytes.takeIf { it > 0 } ?: f.length(), f.length(), false, pageCount = pages)

    fun imagesToPdf(context: Context, files: List<SelectedFile>, preset: CompressionPreset, pageSize: PdfPageSize,
                    onProgress: (Int, Int) -> Unit = { _, _ -> }): ProcessedFileResult {
        require(files.isNotEmpty())
        init(context)
        val f = output(context)
        try {
            PDDocument(memory(context)).use { doc ->
                files.forEachIndexed { i, selected ->
                    val decoded = requireNotNull(ImageCompressor.decodeWithExifRotation(context, selected.uri, preset.maxDimensionPx))
                    val bitmap = if (decoded.hasAlpha()) {
                        Bitmap.createBitmap(decoded.width, decoded.height, Bitmap.Config.ARGB_8888).also {
                            Canvas(it).apply { drawColor(Color.WHITE); drawBitmap(decoded, 0f, 0f, null) }
                            decoded.recycle()
                        }
                    } else decoded
                    try {
                        val img = JPEGFactory.createFromImage(doc, bitmap, preset.jpegQuality / 100f)
                        val portrait = bitmap.height >= bitmap.width
                        val rect = if (pageSize == PdfPageSize.A4) {
                            if (portrait) PDRectangle.A4 else PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width)
                        } else PDRectangle(bitmap.width.toFloat(), bitmap.height.toFloat())
                        val margin = if (pageSize == PdfPageSize.A4) 16f else 0f
                        val scale = min((rect.width - 2 * margin) / bitmap.width, (rect.height - 2 * margin) / bitmap.height)
                        val w = bitmap.width * scale
                        val h = bitmap.height * scale
                        val page = PDPage(rect)
                        doc.addPage(page)
                        PDPageContentStream(doc, page).use { cs ->
                            cs.drawImage(img, (rect.width - w) / 2, (rect.height - h) / 2, w, h)
                        }
                    } finally { bitmap.recycle() }
                    onProgress(i + 1, files.size)
                }
                doc.save(f)
            }
            return result(f, "SizeFit_${System.currentTimeMillis()}.pdf", files.sumOf { it.sizeBytes }, files.size)
        } catch (e: Exception) { f.delete(); throw e }
    }

    fun getPdfPageCount(context: Context, uri: Uri): Int {
        init(context)
        val f = runCatching { input(context, uri) }.getOrNull() ?: return 0
        return try {
            PDDocument.load(f, memory(context)).use { it.numberOfPages }
        } catch (_: Exception) { 0 } finally { f.delete() }
    }

    // Preserve original page objects, text, fonts, links and forms. Only replace safe
    // opaque image XObjects when a newly encoded image is actually smaller.
    private fun compressImages(doc: PDDocument, resources: PDResources?, preset: CompressionPreset,
                               seen: MutableSet<Any>) {
        if (resources == null || !seen.add(resources.cosObject)) return
        for (name in resources.xObjectNames.toList()) {
            val x = resources.getXObject(name)
            when (x) {
                is PDFormXObject -> compressImages(doc, x.resources, preset, seen)
                is PDImageXObject -> {
                    // Optional JPEG2000 codec is not distributed by PDFBox-Android.
                    // Preserve such streams verbatim rather than attempting to decode them.
                    if (x.stream.filters?.contains(com.tom_roush.pdfbox.cos.COSName.JPX_DECODE) == true) continue
                    // Keep masks, indexed/CMYK and unusual colour spaces untouched.
                    if (x.isStencil || x.mask != null || x.softMask != null ||
                        x.colorKeyMask != null || x.colorSpace?.name !in setOf("DeviceRGB", "DeviceGray")) continue
                    if (x.width.toLong() * x.height > 16000000L) continue
                    val bmp = x.image ?: continue
                    try {
                        val scale = min(1f, preset.maxDimensionPx.toFloat() / maxOf(bmp.width, bmp.height))
                        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bmp,
                            (bmp.width * scale).roundToInt().coerceAtLeast(1),
                            (bmp.height * scale).roundToInt().coerceAtLeast(1), true) else bmp
                        try {
                            val replacement = JPEGFactory.createFromImage(doc, scaled, preset.jpegQuality / 100f)
                            if (replacement.stream.length < x.stream.length) resources.put(name, replacement)
                        } finally { if (scaled !== bmp) scaled.recycle() }
                    } finally { bmp.recycle() }
                }
            }
        }
    }

    fun compressPdf(context: Context, uri: Uri, originalName: String, originalSizeBytes: Long,
                    preset: CompressionPreset, onProgress: (Int, Int) -> Unit = { _, _ -> }): ProcessedFileResult {
        init(context)
        val source = input(context, uri)
        val f = output(context)
        try {
            var count = 0
            PDDocument.load(source, memory(context)).use { doc ->
                count = doc.numberOfPages
                require(count > 0)
                if (doc.signatureDictionaries.isNotEmpty() || doc.isEncrypted) {
                    source.copyTo(f, overwrite = true)
                } else {
                    val seen = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>())
                    doc.pages.forEachIndexed { i, page ->
                        compressImages(doc, page.resources, preset, seen)
                        onProgress(i + 1, count)
                    }
                    doc.save(f)
                    if (f.length() >= source.length()) source.copyTo(f, overwrite = true)
                }
            }
            return result(f, "${FileUtils.baseNameWithoutExtension(originalName)}_compressed.pdf", source.length(), count)
        } catch (e: Exception) { f.delete(); throw e } finally { source.delete() }
    }

    fun mergePdfs(context: Context, files: List<SelectedFile>, preset: CompressionPreset,
                  onProgress: (Int, Int) -> Unit = { _, _ -> }): ProcessedFileResult {
        init(context)
        require(files.size >= 2)
        val f = output(context)
        val sources = mutableListOf<File>()
        try {
            val merger = PDFMergerUtility()
            files.forEachIndexed { i, selected ->
                val src = input(context, selected.uri)
                sources.add(src)
                merger.addSource(src)
                onProgress(i + 1, files.size)
            }
            merger.destinationFileName = f.absolutePath
            merger.mergeDocuments(memory(context))
            val count = PDDocument.load(f, memory(context)).use { it.numberOfPages }
            return result(f, "SizeFit_merged_${System.currentTimeMillis()}.pdf", sources.sumOf { it.length() }, count)
        } catch (e: Exception) { f.delete(); throw e } finally { sources.forEach { it.delete() } }
    }
}
