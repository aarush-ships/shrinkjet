package com.aarush.shrinkjet.engine

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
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
import com.aarush.shrinkjet.domain.BitrateCalculator
import com.aarush.shrinkjet.domain.TrimRangeMs
import com.aarush.shrinkjet.domain.VideoMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class CompressionOutcome(
    val outputUri: Uri,
    val outputSizeBytes: Long,
    val inputSizeBytes: Long,
    val usedCodec: String,
    val fallbackUsed: Boolean
)

@OptIn(UnstableApi::class)
class Media3CompressionEngine(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())

    fun extractMetadata(uri: Uri): VideoMetadata {
        var displayName = "video.mp4"
        var sizeBytes = 0L
        var mediaStoreDateTaken: Long? = null

        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE, MediaStore.Video.Media.DATE_TAKEN),
            null, null, null
        )?.use { c ->
            if (c.moveToFirst()) {
                val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                val dIdx = c.getColumnIndex(MediaStore.Video.Media.DATE_TAKEN)
                if (nIdx >= 0 && !c.isNull(nIdx)) displayName = c.getString(nIdx)
                if (sIdx >= 0 && !c.isNull(sIdx)) sizeBytes = c.getLong(sIdx)
                if (dIdx >= 0 && !c.isNull(dIdx)) mediaStoreDateTaken = c.getLong(dIdx).takeIf { it > 0L }
            }
        }

        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            val dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val rw = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1280
            val rh = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 720
            val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val br = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0
            val dt = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)
            val loc = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)
            val (w, h) = if (rot == 90 || rot == 270) rh to rw else rw to rh
            VideoMetadata(displayName, sizeBytes, dur, w, h, br, mediaStoreDateTaken ?: parseIsoDateMs(dt), loc)
        } finally {
            r.release()
        }
    }

    suspend fun compress(
        inputUri: Uri,
        targetSizeBytes: Long,
        trimRange: TrimRangeMs?,
        preferHevc: Boolean,
        preserveMetadata: Boolean,
        onProgress: (Int) -> Unit
    ): CompressionOutcome {
        val meta = withContext(Dispatchers.IO) { extractMetadata(inputUri) }
        val activeDur = trimRange?.durationMs?.takeIf { it > 0L } ?: meta.durationMs
        val tempOut = File(context.cacheDir, "shrinkjet_${System.currentTimeMillis()}.mp4")

        try {
            var codec = if (preferHevc) "HEVC" else "H.264"
            var fallback = false
            try {
                runTransformer(inputUri, tempOut, meta, activeDur, targetSizeBytes, trimRange, preferHevc, onProgress)
            } catch (e: ExportException) {
                if (!preferHevc) throw e
                tempOut.delete()
                codec = "H.264"
                fallback = true
                onProgress(0)
                runTransformer(inputUri, tempOut, meta, activeDur, targetSizeBytes, trimRange, false, onProgress)
            }

            val finalUri = withContext(Dispatchers.IO) {
                saveAtomicallyToMediaStore(tempOut, meta.displayName, if (preserveMetadata) meta.dateTakenMs else null)
            }
            return CompressionOutcome(finalUri, tempOut.length(), meta.sizeBytes, codec, fallback)
        } finally {
            tempOut.delete()
        }
    }

    private suspend fun runTransformer(
        inputUri: Uri,
        outputFile: File,
        meta: VideoMetadata,
        activeDur: Long,
        targetSizeBytes: Long,
        trimRange: TrimRangeMs?,
        useHevc: Boolean,
        onProgress: (Int) -> Unit
    ) {
        val plan = BitrateCalculator.calculate(activeDur, targetSizeBytes, meta.width, meta.height, useHevc = useHevc)
        val itemBuilder = MediaItem.Builder().setUri(inputUri)
        if (trimRange != null && trimRange.durationMs > 0L && (trimRange.startMs > 0L || trimRange.endMs < meta.durationMs)) {
            itemBuilder.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(trimRange.startMs.coerceAtLeast(0L))
                    .setEndPositionMs(trimRange.endMs.coerceAtMost(meta.durationMs))
                    .build()
            )
        }

        val effects = mutableListOf<Effect>()
        if (plan.targetHeight < meta.height) effects.add(Presentation.createForHeight(plan.targetHeight))

        val edited = EditedMediaItem.Builder(itemBuilder.build())
            .setEffects(Effects(emptyList(), effects))
            .build()

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(plan.videoBitrateBps).build())
            .setEnableFallback(true)
            .build()

        val mime = if (useHevc) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264

        suspendCancellableCoroutine<Unit> { cont ->
            val holder = ProgressHolder()
            var tx: Transformer? = null
            val poll = object : Runnable {
                override fun run() {
                    val active = tx ?: return
                    if (active.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(holder.progress.coerceIn(0, 99))
                    }
                    if (cont.isActive) mainHandler.postDelayed(this, 250L)
                }
            }
            mainHandler.post {
                val instance = Transformer.Builder(context)
                    .setVideoMimeType(mime)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(encoderFactory)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            mainHandler.removeCallbacks(poll)
                            onProgress(100)
                            if (cont.isActive) cont.resume(Unit)
                        }
                        override fun onError(composition: Composition, exportResult: ExportResult, err: ExportException) {
                            mainHandler.removeCallbacks(poll)
                            if (cont.isActive) cont.resumeWithException(err)
                        }
                    })
                    .build()
                tx = instance
                instance.start(edited, outputFile.absolutePath)
                mainHandler.postDelayed(poll, 250L)
            }
            cont.invokeOnCancellation {
                mainHandler.post {
                    mainHandler.removeCallbacks(poll)
                    tx?.cancel()
                }
            }
        }
    }

    private fun saveAtomicallyToMediaStore(tempFile: File, originalName: String, dateTakenMs: Long?): Uri {
        val base = originalName.substringBeforeLast('.').ifBlank { "video" }
        val outName = "${base}_shrinkjet_${System.currentTimeMillis()}.mp4"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, outName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ShrinkJet")
                put(MediaStore.Video.Media.IS_PENDING, 1)
                if (dateTakenMs != null) put(MediaStore.Video.Media.DATE_TAKEN, dateTakenMs)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("MediaStore insert failed")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(tempFile).use { it.copyTo(out) }
                } ?: error("MediaStore stream open failed")

                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                if (resolver.update(uri, values, null, null) != 1) error("MediaStore publish failed")
                return uri
            } catch (t: Throwable) {
                // Don't leave a hidden, half-written pending entry behind in the gallery.
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
        }

        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "ShrinkJet").apply { mkdirs() }
        val dest = File(dir, outName)
        try {
            FileInputStream(tempFile).use { input -> FileOutputStream(dest).use { input.copyTo(it) } }
        } catch (t: Throwable) {
            dest.delete()
            throw t
        }
        if (dateTakenMs != null) dest.setLastModified(dateTakenMs)
        return Uri.fromFile(dest)
    }

    private fun parseIsoDateMs(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        for (pattern in listOf("yyyyMMdd'T'HHmmss.SSS'Z'", "yyyyMMdd'T'HHmmss'Z'")) {
            runCatching {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
                return fmt.parse(raw)?.time
            }
        }
        return null
    }
}
