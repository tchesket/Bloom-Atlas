package com.example

import com.example.ui.components.LegJiggle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Her buttocks lag behind her legs as they move ([LegJiggle]): a kick to their springs, which then settle. */
class BlossomLegJiggleTest {
    private val still = LegJiggle.Legs(0f, 0f, 0f, 0f, 0f, 0f, 0f)
    private fun kick(was: LegJiggle.Legs, now: LegJiggle.Legs) = FloatArray(4).also { LegJiggle.kick(was, now, it) }

    @Test
    fun legsThatDoNotMoveDoNotKick() {
        for (k in kick(still, still)) assertEquals(0f, k, 0f)
        val posed = LegJiggle.Legs(40f, 10f, 0.5f, 0.2f, 0.3f, 0.6f, 0.1f)
        for (k in kick(posed, posed)) assertEquals(0f, k, 0f)
    }

    @Test
    fun aLegGoingUpLeavesItsButtockBehindTowardHerFeet() {
        val k = kick(still, still.copy(leftRaise = 2f))
        assertTrue("left buttock back toward her feet: ${k[1]}", k[1] < 0f)
        assertEquals("the other buttock stays", 0f, k[3], 0f)
        val down = kick(still.copy(rightRaise = 30f), still.copy(rightRaise = 28f))
        assertTrue("coming down it lags the other way: ${down[3]}", down[3] > 0f)
    }

    @Test
    fun aLegGoingOutLeavesItsButtockBehindTowardHerMiddle() {
        val k = kick(still, still.copy(leftSpread = 0.05f, rightSpread = 0.05f))
        // Her left is -x: the left buttock lags toward +x, the right toward -x.
        assertTrue("left: ${k[0]}", k[0] > 0f)
        assertTrue("right: ${k[2]}", k[2] < 0f)
        assertEquals("alike", k[0], -k[2], 1e-6f)
        val frog = kick(still, still.copy(frog = 0.05f))
        assertTrue("frog legs fall out too: ${frog[0]}, ${frog[2]}", frog[0] > 0f && frog[2] < 0f)
    }

    @Test
    fun aJumpKicksNoMoreThanTheLimit() {
        val k = kick(still, LegJiggle.Legs(90f, 90f, 1f, 1f, 1f, 1f, 1f))
        for (v in k) assertTrue("$v", abs(v) <= LegJiggle.MAX)
    }
}
