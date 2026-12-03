package com.aarush.shrinkjet.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.aarush.shrinkjet.domain.TrimRangeMs
import com.aarush.shrinkjet.engine.Media3CompressionEngine

class CompressionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uriStr = inputData.getString(KEY_INPUT_URI) ?: return Result.failure()
        val targetBytes = inputData.getLong(KEY_TARGET_BYTES, 16L * 1024L * 1024L)
        val trimStart = inputData.getLong(KEY_TRIM_START_MS, 0L)
        val trimEnd = inputData.getLong(KEY_TRIM_END_MS, 0L)
        val preferHevc = inputData.getBoolean(KEY_PREFER_HEVC, false)
        val preserveMeta = inputData.getBoolean(KEY_PRESERVE_META, true)

        setForeground(buildForegroundInfo(0))
        val engine = Media3CompressionEngine(applicationContext)
        val trim = if (trimEnd > trimStart) TrimRangeMs(trimStart, trimEnd) else null

        return try {
            val outcome = engine.compress(
                inputUri = Uri.parse(uriStr),
                targetSizeBytes = targetBytes,
                trimRange = trim,
                preferHevc = preferHevc,
                preserveMetadata = preserveMeta
            ) { pct ->
                setProgressAsync(workDataOf(KEY_PROGRESS to pct))
                setForegroundAsync(buildForegroundInfo(pct))
            }

            Result.success(
                workDataOf(
                    KEY_OUTPUT_URI to outcome.outputUri.toString(),
                    KEY_OUTPUT_BYTES to outcome.outputSizeBytes,
                    KEY_USED_CODEC to outcome.usedCodec,
                    KEY_FALLBACK_USED to outcome.fallbackUsed
                )
            )
        } catch (t: Throwable) {
            Result.failure(workDataOf(KEY_ERROR to (t.message ?: "Compression failed")))
        }
    }

    private fun buildForegroundInfo(progress: Int): ForegroundInfo {
        val mgr = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            mgr.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Video Compression", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("ShrinkJet compressing video")
            .setContentText("$progress% complete")
            .setOngoing(true)
            .setProgress(100, progress, false)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIF_ID, notif)
        }
    }

    companion object {
        const val CHANNEL_ID = "shrinkjet_compress"
        const val NOTIF_ID = 4102
        const val KEY_INPUT_URI = "input_uri"
        const val KEY_TARGET_BYTES = "target_bytes"
        const val KEY_TRIM_START_MS = "trim_start_ms"
        const val KEY_TRIM_END_MS = "trim_end_ms"
        const val KEY_PREFER_HEVC = "prefer_hevc"
        const val KEY_PRESERVE_META = "preserve_meta"
        const val KEY_PROGRESS = "progress"
        const val KEY_OUTPUT_URI = "output_uri"
        const val KEY_OUTPUT_BYTES = "output_bytes"
        const val KEY_USED_CODEC = "used_codec"
        const val KEY_FALLBACK_USED = "fallback_used"
        const val KEY_ERROR = "error"
    }
}
