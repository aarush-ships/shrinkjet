package com.aarush.shrinkjet.domain

import android.net.Uri
import java.util.UUID

enum class CompressionPreset(val label: String, val targetMb: Float? = null, val ratio: Float? = null) {
    DISCORD_10("10 MB", targetMb = 10f),
    WHATSAPP_16("16 MB", targetMb = 16f),
    DISCORD_25("25 MB", targetMb = 25f),
    HALF_SIZE("50%", ratio = 0.50f),
    CUSTOM("Custom")
}

data class TrimRangeMs(val startMs: Long, val endMs: Long) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

data class VideoMetadata(
    val displayName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val bitrateBps: Int,
    val dateTakenMs: Long?,
    val locationIso6709: String?
)

enum class JobStatus { QUEUED, RUNNING, COMPLETED, FAILED }

data class VideoJob(
    val id: String = UUID.randomUUID().toString(),
    val inputUri: Uri,
    val metadata: VideoMetadata,
    val trimRange: TrimRangeMs = TrimRangeMs(0L, metadata.durationMs),
    val status: JobStatus = JobStatus.QUEUED,
    val progress: Int = 0,
    val outputUri: Uri? = null,
    val outputSizeBytes: Long? = null,
    val usedCodec: String? = null,
    val fallbackUsed: Boolean = false,
    val errorMessage: String? = null
) {
    val activeDurationMs: Long
        get() = trimRange.durationMs.takeIf { it > 0L } ?: metadata.durationMs

    val reductionPercent: Int?
        get() {
            val out = outputSizeBytes ?: return null
            if (metadata.sizeBytes <= 0L) return null
            return (((metadata.sizeBytes - out).toDouble() / metadata.sizeBytes) * 100.0).toInt()
        }
}
