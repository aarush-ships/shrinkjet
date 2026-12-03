package com.aarush.shrinkjet

import com.aarush.shrinkjet.domain.BitrateCalculator
import com.aarush.shrinkjet.domain.CompressionPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BitrateCalculatorTest {
    @Test
    fun calculatesWithinTargetBudgetAndDownscalesWhenNeeded() {
        val plan = BitrateCalculator.calculate(
            durationMs = 120_000L,
            targetSizeBytes = 10L * 1_048_576L,
            sourceWidth = 1920,
            sourceHeight = 1080,
            sourceFps = 30f,
            useHevc = false
        )
        assertTrue(plan.videoBitrateBps >= BitrateCalculator.MIN_VIDEO_BITRATE_BPS)
        assertTrue(plan.targetHeight <= 720)
        assertTrue(plan.estimatedOutputBytes <= 10_600_000L)
    }

    @Test
    fun respectsMinimumBitrateFloorOnVeryLongClips() {
        val plan = BitrateCalculator.calculate(
            durationMs = 3_600_000L,
            targetSizeBytes = 5L * 1_048_576L,
            sourceWidth = 1920,
            sourceHeight = 1080
        )
        assertEquals(BitrateCalculator.MIN_VIDEO_BITRATE_BPS, plan.videoBitrateBps)
        assertEquals(480, plan.targetHeight)
    }

    @Test
    fun presetTargetBytesComputesHalfSize() {
        val half = BitrateCalculator.targetBytesForPreset(CompressionPreset.HALF_SIZE, 20_000_000L, 10f)
        assertEquals(10_000_000L, half)
    }
}
