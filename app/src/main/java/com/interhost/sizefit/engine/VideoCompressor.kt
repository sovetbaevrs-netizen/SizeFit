package com.interhost.sizefit.engine

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.interhost.sizefit.model.ProcessedFileResult
import com.interhost.sizefit.model.VideoQualityPreset
import com.interhost.sizefit.util.FileUtils
import java.io.File
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object VideoCompressor {

    @OptIn(UnstableApi::class)
    suspend fun compressVideo(
        context: Context,
        uri: Uri,
        originalName: String,
        originalSizeBytes: Long,
        preset: VideoQualityPreset,
        onProgress: (percent: Int) -> Unit
    ): ProcessedFileResult = suspendCancellableCoroutine { cont ->
        val mainHandler = Handler(Looper.getMainLooper())
        val base = FileUtils.baseNameWithoutExtension(originalName)
        val outName = "${base}_sizefit.mp4"
        val outFile = File.createTempFile("video_", ".mp4", FileUtils.getOutputCacheDir(context)).also { it.delete() }

        mainHandler.post {
            if (!cont.isActive) return@post
            try {
            val videoSettings = VideoEncoderSettings.Builder()
                .setBitrate(preset.targetVideoBitrate)
                .build()

            val encoderFactory = DefaultEncoderFactory.Builder(context)
                .setRequestedVideoEncoderSettings(videoSettings)
                .build()

            val presentation = Presentation.createForHeight(preset.maxHeight)
            val effects = Effects(
                emptyList(),
                listOf<Effect>(presentation)
            )
            val editedMediaItem = EditedMediaItem.Builder(MediaItem.fromUri(uri))
                .setEffects(effects)
                .build()

            val progressHolder = ProgressHolder()
            lateinit var pollRunnable: Runnable

            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setEncoderFactory(encoderFactory)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        mainHandler.removeCallbacks(pollRunnable)
                        onProgress(100)
                        if (cont.isActive && outFile.length() > 0) {
                            cont.resume(
                                ProcessedFileResult(
                                    outputFile = outFile,
                                    displayName = outName,
                                    mimeType = "video/mp4",
                                    originalSizeBytes = if (originalSizeBytes > 0) originalSizeBytes else outFile.length(),
                                    compressedSizeBytes = outFile.length(),
                                    isImage = false,
                                    isVideo = true
                                )
                            )
                        } else {
                            outFile.delete()
                            if (cont.isActive) cont.resumeWithException(IllegalStateException("Empty video export"))
                        }
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        mainHandler.removeCallbacks(pollRunnable)
                        outFile.delete()
                        if (cont.isActive) {
                            cont.resumeWithException(exportException)
                        }
                    }
                })
                .build()

            pollRunnable = object : Runnable {
                override fun run() {
                    if (!cont.isActive) return
                    val state = transformer.getProgress(progressHolder)
                    if (state != Transformer.PROGRESS_STATE_UNAVAILABLE) {
                        onProgress(progressHolder.progress.coerceIn(0, 99))
                    }
                    mainHandler.postDelayed(this, 300)
                }
            }

            cont.invokeOnCancellation {
                mainHandler.post {
                    mainHandler.removeCallbacks(pollRunnable)
                    transformer.cancel()
                    outFile.delete()
                }
            }

            transformer.start(editedMediaItem, outFile.absolutePath)
            mainHandler.post(pollRunnable)
            } catch (e: Exception) {
                outFile.delete()
                if (cont.isActive) cont.resumeWithException(e)
            }
        }
    }
}
