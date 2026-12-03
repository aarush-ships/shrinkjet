package com.aarush.shrinkjet.domain

import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class BitratePlan(
    val videoBitrateBps: Int,
    val audioBitrateBps: Int,
    val targetHeight: Int,
    val estimatedOutputBytes: Long,
    val bitsPerPixel: Double
)

object BitrateCalculator {
    const val CONTAINER_OVERHEAD_RATIO = 0.02
    const val MIN_VIDEO_BITRATE_BPS = 250_000
    const val MAX_VIDEO_BITRATE_BPS = 25_000_000
    private const val MIN_BPP = 0.07
    private const val HEVC_EFFICIENCY_GAIN = 1.4
    private val DOWNSCALE_TIERS = listOf(1080, 720, 480)

    fun calculate(
        durationMs: Long,
        targetSizeBytes: Long,
        sourceWidth: Int,
        sourceHeight: Int,
        sourceFps: Float = 30f,
        useHevc: Boolean = false
    ): BitratePlan {
        val durationSec = durationMs.coerceAtLeast(1_000L) / 1000.0
        val usableBytes = targetSizeBytes.coerceAtLeast(1L) * (1.0 - CONTAINER_OVERHEAD_RATIO)
        val totalBitrateBps = ((usableBytes * 8.0) / durationSec).roundToLong()

        val audioBitrateBps = when {
            totalBitrateBps < 600_000L -> 64_000
            totalBitrateBps < 1_500_000L -> 96_000
            else -> 128_000
        }

        val videoBitrateBps = (totalBitrateBps - audioBitrateBps)
            .coerceIn(MIN_VIDEO_BITRATE_BPS.toLong(), MAX_VIDEO_BITRATE_BPS.toLong())
            .toInt()

        val safeWidth = sourceWidth.coerceAtLeast(16)
        val safeHeight = sourceHeight.coerceAtLeast(16)
        val fps = sourceFps.coerceIn(15f, 120f).toDouble()
        val effectiveBitrate = if (useHevc) videoBitrateBps * HEVC_EFFICIENCY_GAIN else videoBitrateBps.toDouble()

        val targetHeight = selectTargetHeight(safeWidth, safeHeight, fps, effectiveBitrate)
        val scaledWidth = scaledWidthForHeight(safeWidth, safeHeight, targetHeight)
        val bpp = effectiveBitrate / (scaledWidth.toDouble() * targetHeight.toDouble() * fps)

        val estimatedPayloadBytes = ((videoBitrateBps.toLong() + audioBitrateBps.toLong()) * durationSec) / 8.0
        val estimatedOutputBytes = (estimatedPayloadBytes / (1.0 - CONTAINER_OVERHEAD_RATIO)).roundToLong()

        return BitratePlan(videoBitrateBps, audioBitrateBps, targetHeight, estimatedOutputBytes, bpp)
    }

    fun targetBytesForPreset(preset: CompressionPreset, sourceSizeBytes: Long, customTargetMb: Float): Long {
        val bytesPerMb = 1_048_576.0
        return when (preset) {
            CompressionPreset.HALF_SIZE -> (sourceSizeBytes * (preset.ratio ?: 0.5f)).roundToLong().coerceAtLeast(524_288L)
            CompressionPreset.CUSTOM -> (customTargetMb.coerceAtLeast(1f) * bytesPerMb).roundToLong()
            else -> ((preset.targetMb ?: 16f) * bytesPerMb).roundToLong()
        }
    }

    private fun selectTargetHeight(srcW: Int, srcH: Int, fps: Double, effBitrate: Double): Int {
        if (bppForHeight(srcW, srcH, srcH, fps, effBitrate) >= MIN_BPP) return srcH
        val candidates = DOWNSCALE_TIERS.filter { it < srcH }
        if (candidates.isEmpty()) return srcH
        return candidates.firstOrNull { bppForHeight(srcW, srcH, it, fps, effBitrate) >= MIN_BPP } ?: candidates.last()
    }

    private fun bppForHeight(srcW: Int, srcH: Int, targetH: Int, fps: Double, effBitrate: Double): Double {
        val w = scaledWidthForHeight(srcW, srcH, targetH)
        return effBitrate / (w.toDouble() * targetH.toDouble() * fps)
    }

    private fun scaledWidthForHeight(srcW: Int, srcH: Int, targetH: Int): Int {
        val raw = (srcW * (targetH.toDouble() / srcH.toDouble())).roundToInt()
        return (raw - (raw % 2)).coerceAtLeast(16)
    }
}
