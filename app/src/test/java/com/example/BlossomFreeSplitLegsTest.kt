package com.example

import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.FreeLegPose
import com.example.ui.components.FreePosition
import com.example.ui.components.LegControls
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** A free pose's two legs turn outward and bend at the knee each by its own angle ([FreeLegPose.outwardOf]). */
class BlossomFreeSplitLegsTest {
    private fun legs(p: FreeLegPose) = BlossomLegIkRig.freePoseLegs(APP_DEFAULTS.copy(
        vulvaRealism = VulvaRealism.DEFAULT.copy(pelvisJoint = true, freePose = true), allFoursMode = true, freeLegPose = p))

    @Test
    fun oneLegTurnedOutOrBentLeavesTheOtherAsItWas() {
        val both = FreeLegPose(40f, 40f, 10f, 50f)
        val split = both.withOutward(1f, 30f).withKnee(1f, 80f)
        assertEquals(10f, split.outwardOf(-1f), 1e-4f)
        assertEquals(30f, split.outwardOf(1f), 1e-4f)
        assertEquals(50f, split.kneeOf(-1f), 1e-4f)
        assertEquals(80f, split.kneeOf(1f), 1e-4f)
        val s = legs(split)
        val left = legs(both).left
        val right = legs(FreeLegPose(40f, 40f, 30f, 80f)).right
        for ((name, got, want) in listOf(Triple("left knee", s.left.knee, left.knee), Triple("left ankle", s.left.ankle, left.ankle),
            Triple("right knee", s.right.knee, right.knee), Triple("right ankle", s.right.ankle, right.ankle))) {
            assertEquals(name, 0f, (got - want).len(), 1e-3f)
        }
    }

    @Test
    fun eachLegStaysWithinTheSlidersRanges() {
        val p = FreeLegPose().withOutward(-1f, 90f).withOutward(1f, -20f).withKnee(-1f, 200f).withKnee(1f, -5f)
        assertEquals(FreeLegPose.OUTWARD_MAX, p.outwardOf(-1f), 1e-4f)
        assertEquals(FreeLegPose.OUTWARD_MIN, p.outwardOf(1f), 1e-4f)
        assertEquals(FreeLegPose.KNEE_MAX, p.kneeOf(-1f), 1e-4f)
        assertEquals(0f, p.kneeOf(1f), 1e-4f)
        // The shared slider still moves both; neither leaves its range.
        val wide = p.copy(outwardDeg = 45f)
        assertEquals(FreeLegPose.OUTWARD_MAX, wide.outwardOf(-1f), 1e-4f)
        assertEquals(23.5f, wide.outwardOf(1f), 1e-4f)
    }

    @Test
    fun aSplitPoseIsItsOwnPoseAndKeepsItsLegsWithoutTheAlpha() {
        val p = FreeLegPose().withOutward(1f, 25f).withKnee(-1f, 20f)
        assertNotEquals(p, FreeLegPose(outwardDeg = p.outwardDeg, kneeDeg = p.kneeDeg))
        assertEquals(p, p.copy())
        assertEquals(p.hashCode(), p.copy().hashCode())
        assertEquals(p, LegControls.legsOnly(p.copy(archDeg = 10f)))
    }

    @Test
    fun standingEachFootIsWhereItsOwnKneePutsIt() {
        // The leg she stands on and the raised one: the raised knee bends alone, so her standing foot does not move.
        val base = FreePosition.STANDING.start().copy(rightHipDeg = 60f)
        val bent = base.withKnee(1f, 80f)
        val a = legs(base)
        val b = legs(bent)
        assertEquals("her standing knee", 0f, (a.left.knee - b.left.knee).len(), 1e-3f)
        assertEquals("her standing ankle", 0f, (a.left.ankle - b.left.ankle).len(), 1e-3f)
        assert((a.right.ankle - b.right.ankle).len() > 1f) { "her raised ankle moved ${(a.right.ankle - b.right.ankle).len()}" }
    }
}
