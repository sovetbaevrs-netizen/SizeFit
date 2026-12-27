package com.interhost.sizefit.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.interhost.sizefit.model.ProcessedFileResult
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

object FileUtils {

    fun getOutputCacheDir(context: Context): File {
        return File(context.cacheDir, "sizefit").apply { mkdirs() }
    }

    fun getDisplayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull()?.takeIf { it.isNotBlank() }?.take(255)
            ?: uri.lastPathSegment?.substringAfterLast('/')?.take(255)
            ?: "file_${System.currentTimeMillis()}"
    }

    fun getFileSize(context: Context, uri: Uri): Long {
        val size = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null }
        }.getOrNull()
        return if (size != null && size >= 0) size else runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        }.getOrDefault(0L).coerceAtLeast(0L)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.2f MB", mb)
    }

    fun baseNameWithoutExtension(fileName: String): String {
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        return base.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").trim('.', ' ').take(90).ifBlank { "file" }
    }

    fun saveToDevice(context: Context, result: ProcessedFileResult): String? {
        return try {
            val folderName = when {
                result.isImage -> "Pictures/SizeFit"
                result.isVideo -> "Movies/SizeFit"
                else -> "Download/SizeFit"
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, result.displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, result.mimeType)
                    val relPath = when {
                        result.isImage -> "${Environment.DIRECTORY_PICTURES}/SizeFit"
                        result.isVideo -> "${Environment.DIRECTORY_MOVIES}/SizeFit"
                        else -> "${Environment.DIRECTORY_DOWNLOADS}/SizeFit"
                    }
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val collection = when {
                    result.isImage -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    result.isVideo -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
                }
                val uri = context.contentResolver.insert(collection, values) ?: return null
                try {
                    requireNotNull(context.contentResolver.openOutputStream(uri)).use { out ->
                        FileInputStream(result.outputFile).use { input -> input.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    check(context.contentResolver.update(uri, values, null, null) > 0)
                    folderName
                } catch (e: Exception) {
                    runCatching { context.contentResolver.delete(uri, null, null) }
                    throw e
                }
            } else {
                val baseDir = when {
                    result.isImage -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                    result.isVideo -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                    else -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                }
                val targetDir = File(baseDir, "SizeFit").apply { mkdirs() }
                val dest = File(targetDir, result.displayName).let {
                    if (it.exists()) File(targetDir, "${System.currentTimeMillis()}_${result.displayName}") else it
                }
                FileInputStream(result.outputFile).use { input ->
                    FileOutputStream(dest).use { out ->
                        input.copyTo(out)
                    }
                }
                android.media.MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(result.mimeType), null)
                folderName
            }
        } catch (_: Exception) {
            null
        }
    }

    fun shareResults(context: Context, results: List<ProcessedFileResult>, chooserTitle: String) {
        if (results.isEmpty()) return
        val authority = "${context.packageName}.fileprovider"
        val uris = results.map {
            FileProvider.getUriForFile(context, authority, it.outputFile)
        }
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = results.first().mimeType
                putExtra(Intent.EXTRA_STREAM, uris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            val commonMime = if (results.all { it.isImage }) "image/*" else if (results.all { it.mimeType == results.first().mimeType }) results.first().mimeType else "*/*"
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = commonMime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val clip = android.content.ClipData.newUri(context.contentResolver, "SizeFit", uris.first())
        uris.drop(1).forEach { clip.addItem(android.content.ClipData.Item(it)) }
        intent.clipData = clip
        val chooser = Intent.createChooser(intent, chooserTitle)
        if (context !is android.app.Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
