package com.interhost.sizefit.model

import android.net.Uri
import java.io.File

enum class Screen {
    HOME,
    HISTORY,
    SETTINGS,
    COMPRESS_IMAGE,
    IMAGES_TO_PDF,
    COMPRESS_PDF,
    MERGE_PDF,
    COMPRESS_VIDEO
}

enum class VideoQualityPreset(val maxHeight: Int, val targetVideoBitrate: Int) {
    P720(maxHeight = 720, targetVideoBitrate = 2_000_000),
    P480(maxHeight = 480, targetVideoBitrate = 1_000_000)
}

enum class AppLanguage(val code: String) {
    SYSTEM(""),
    EN("en"),
    RU("ru"),
    KK("kk")
}

enum class OutputImageFormat(val label: String, val extension: String, val mimeType: String) {
    JPEG("JPEG", "jpg", "image/jpeg"),
    WEBP("WebP", "webp", "image/webp"),
    PNG("PNG", "png", "image/png")
}

enum class CompressionPreset(val jpegQuality: Int, val maxDimensionPx: Int) {
    SMALL(jpegQuality = 55, maxDimensionPx = 1240),
    MEDIUM(jpegQuality = 72, maxDimensionPx = 1654),
    HIGH(jpegQuality = 86, maxDimensionPx = 2200)
}

enum class PdfPageSize {
    A4,
    FIT_IMAGE
}

data class SelectedFile(
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
    val pageCount: Int = 1
)

data class ProcessedFileResult(
    val outputFile: File,
    val displayName: String,
    val mimeType: String,
    val originalSizeBytes: Long,
    val compressedSizeBytes: Long,
    val isImage: Boolean,
    val isVideo: Boolean = false,
    val sourceUri: Uri? = null,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val pageCount: Int = 1
) {
    val savedBytes: Long
        get() = (originalSizeBytes - compressedSizeBytes).coerceAtLeast(0L)

    val savedPercent: Int
        get() = if (originalSizeBytes <= 0L) 0
        else (((originalSizeBytes - compressedSizeBytes).toDouble() / originalSizeBytes.toDouble()) * 100.0)
            .toInt()
            .coerceIn(0, 99)
}

data class RecentHistoryItem(
    val fileName: String,
    val tool: String,
    val originalSizeBytes: Long,
    val finalSizeBytes: Long,
    val timestampMs: Long
)

