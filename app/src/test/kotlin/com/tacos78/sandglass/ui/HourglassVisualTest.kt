package com.tacos78.sandglass.ui

import androidx.compose.runtime.mutableFloatStateOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HourglassVisualTest {
    @Test
    fun isPouringOnlyWhenRunningBetweenZeroAndOne() {
        assertFalse(isPouring(running = false, remainingFraction = 0.5f))
        assertFalse(isPouring(running = false, remainingFraction = 1f))
        assertFalse(isPouring(running = false, remainingFraction = 0f))
        assertFalse(isPouring(running = true, remainingFraction = 0f))
        assertFalse(isPouring(running = true, remainingFraction = 1f))
        assertFalse(isPouring(running = true, remainingFraction = -0.1f))
        assertFalse(isPouring(running = true, remainingFraction = 1.2f))
        assertTrue(isPouring(running = true, remainingFraction = 0.5f))
        assertTrue(isPouring(running = true, remainingFraction = 0.001f))
        assertTrue(isPouring(running = true, remainingFraction = 0.999f))
    }

    @Test
    fun resolveGrainPhaseReadsLatestStateValueOnlyWhilePouring() {
        val phaseState = mutableFloatStateOf(0.15f)
        assertEquals(0.15f, resolveGrainPhase(pouring = true, phaseState = phaseState)!!, 0.0001f)

        phaseState.floatValue = 0.72f
        assertEquals(0.72f, resolveGrainPhase(pouring = true, phaseState = phaseState)!!, 0.0001f)

        assertNull(resolveGrainPhase(pouring = false, phaseState = phaseState))
        assertNull(resolveGrainPhase(pouring = true, phaseState = null))
    }

    @Test
    fun returnsNullWhenElapsedIsAtOrBelowThreshold() {
        assertNull(
            computeLowerSandGeometry(
                elapsed = 0f,
                midY = 100f,
                glassBottom = 200f,
                bulbHalf = 40f,
                neckHalf = 5f,
            ),
        )
        assertNull(
            computeLowerSandGeometry(
                elapsed = 0.001f,
                midY = 100f,
                glassBottom = 200f,
                bulbHalf = 40f,
                neckHalf = 5f,
            ),
        )
    }

    @Test
    fun anchorsBaseAtGlassBottomWithBulbHalfWidth() {
        val geometry = computeLowerSandGeometry(
            elapsed = 0.25f,
            midY = 100f,
            glassBottom = 200f,
            bulbHalf = 40f,
            neckHalf = 5f,
        )
        assertNotNull(geometry)
        assertEquals(200f, geometry!!.baseY, 0.0001f)
        assertEquals(40f, geometry.baseHalf, 0.0001f)
    }

    @Test
    fun fillsUpwardFromBottomAsElapsedIncreases() {
        val midY = 100f
        val glassBottom = 200f
        val bulbHalf = 40f
        val neckHalf = 5f

        val start = computeLowerSandGeometry(0.01f, midY, glassBottom, bulbHalf, neckHalf)!!
        val middle = computeLowerSandGeometry(0.50f, midY, glassBottom, bulbHalf, neckHalf)!!
        val end = computeLowerSandGeometry(1.00f, midY, glassBottom, bulbHalf, neckHalf)!!

        // At 1% elapsed, sand sits near the bottom of the lower bulb rather than hanging from midY.
        val startHeight = start.baseY - start.surfaceY
        val middleHeight = middle.baseY - middle.surfaceY
        val endHeight = end.baseY - end.surfaceY

        assertTrue("Expected small sand layer at 1% elapsed, got $startHeight", startHeight < 10f)
        assertTrue(middleHeight > startHeight)
        assertTrue(endHeight > middleHeight)
        assertTrue("Expected nearly full lower chamber at 100% elapsed, got $endHeight", endHeight > 90f)

        // Surface rises monotonically (smaller Y) and mound stays within the lower chamber.
        assertTrue(start.surfaceY > middle.surfaceY)
        assertTrue(middle.surfaceY > end.surfaceY)
        assertTrue(end.moundPeakY >= midY)
        assertTrue(end.moundPeakY <= end.surfaceY)
    }
}
