package com.example

import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomCameraProjector
import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.FreeLegPose
import com.example.ui.components.FreePosition
import com.example.ui.components.FreeSupport
import com.example.ui.components.Ground
import com.example.ui.components.LegControls
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaCamera3D
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Standing, the camera sees her; sitting, her legs stay on the floor whatever the sliders say. */
class BlossomSittingAndUprightTest {
    private val base = APP_DEFAULTS.copy(vulvaRealism = VulvaRealism.DEFAULT.copy(pelvisJoint = true, freePose = true), allFoursMode = true)
    private val scene = VulvaAnatomySceneMesh()

    private fun posed(p: FreeLegPose): FreeLegPose {
        val s = base.copy(freeLegPose = p)
        scene.update(s, includeLithotomyBody = true)
        return FreeLegPose.of(s)!!
    }

    @Test
    fun aLevelGroundHasAForwardAndTheCameraSeesHerStanding() {
        val g = Ground(0f, 1f, 0f, 2f)
        assertEquals("forward is her front", 1f, g.fwdZ, 1e-5f)
        assertEquals(1f, abs(g.sideX), 1e-5f)
        for (yaw in listOf(0f, 90f, 180f, 270f)) {
            val cam = VulvaCamera3D(yawDeg = yaw, pitchDeg = 5f, zoom = 0.2f, targetY = 1f, allFours = true, ground = FreePosition.STANDING.start().ground)
            val at = BlossomCameraProjector(cam, 0.5f).projectUnclamped(0f, 1f, 0f)
            assertNotNull("yaw $yaw", at)
            assertTrue("yaw $yaw finite", at!!.x.isFinite() && at.y.isFinite())
        }
    }

    @Test
    fun tippingThroughUprightNeverSpinsTheView() {
        // From all fours to 35 degrees past upright, a degree at a time, straight and tipped a little sideways.
        for (sideways in listOf(0f, 0.02f, -0.02f, 0.2f)) {
            var last: Ground? = null
            for (d in 13..125) {
                val a = Math.toRadians(d.toDouble()).toFloat()
                val g = Ground(sideways, sin(a), -cos(a), 1f)
                last?.let {
                    val dot = it.fwdX * g.fwdX + it.fwdY * g.fwdY + it.fwdZ * g.fwdZ
                    assertTrue("at $d degrees, sideways $sideways: $dot", dot > 0.995f)
                }
                last = g
            }
        }
    }

    @Test
    fun sittingHerLegsNeverGoThroughTheFloor() {
        val sit = FreePosition.SITTING.start()
        val straight = FreePosition.SITTING.hipMin
        val bent = FreePosition.SITTING.hipMax
        val mid = 0.5f * (straight + bent)
        val poses = listOf(
            sit, sit.copy(leftHipDeg = mid, rightHipDeg = mid), sit.copy(leftHipDeg = bent, rightHipDeg = bent),
            sit.copy(leftHipDeg = bent), sit.copy(rightHipDeg = mid, outwardDeg = 45f), sit.copy(leftHipDeg = bent, rightHipDeg = bent, outwardDeg = 2f),
            // What used to go through: legs asked below the floor, and knees bent into it.
            sit.copy(leftHipDeg = 12f, rightHipDeg = 45f), sit.copy(kneeDeg = 90f), sit.copy(leftHipDeg = 45f, rightHipDeg = 45f, kneeDeg = 90f),
            sit.copy(leftHipDeg = bent, rightHipDeg = bent, archDeg = -30f), sit.copy(leftHipDeg = mid, archDeg = 20f), sit.copy(rightHipDeg = mid, twistDeg = 20f),
            sit.copy(leftHipDeg = mid, leanDeg = 20f)
        )
        val report = StringBuilder()
        var ok = true
        for (p in poses) {
            val f = posed(p)
            val legs = BlossomLegIkRig.freePoseLegs(base.copy(freeLegPose = p))
            fun clear(v: BlossomArmIkRig.Vec3) = f.back?.clear(v.x, v.y, v.z) ?: f.ground.clear(v.x, v.y, v.z)
            val knee = minOf(clear(legs.left.knee), clear(legs.right.knee))
            val ankle = minOf(clear(legs.left.ankle), clear(legs.right.ankle))
            val high = maxOf(clear(legs.left.ankle), clear(legs.right.ankle))
            val push = scene.freeSupport.largestPush
            report.append("$p: knee %.2f ankle %.2f to %.2f push %.3f up %.2f\n".format(knee, ankle, high, push, f.ground.upY))
            if (knee < 0.33f || ankle < 0.20f || high > 0.32f || push > 0.12f || f.ground.upY < 0.95f) ok = false
            if (!FreeSupport.settled(scene.freeSupport.lowest(f))) { ok = false; report.append("  not resting on the floor\n") }
        }
        assertTrue(report.toString(), ok)
    }

    @Test
    fun sittingALegSlidesFromStraightToKneeUpWithoutJumping() {
        val sit = FreePosition.SITTING.start()
        val height = posed(sit).groundHeight
        var last: BlossomLegIkRig.SideLegIkSolution? = null
        var lastKnee = -1f
        for (i in 0..60) {
            val hip = LegControls.hipDeg(1f - i / 60f, FreePosition.SITTING)
            val leg = BlossomLegIkRig.freePoseLegs(base.copy(freeLegPose = sit.copy(leftHipDeg = hip, rightHipDeg = hip, groundHeight = height))).left
            val knee = leg.freeAngles!![1]
            assertTrue("the knee bends as it comes up: $knee after $lastKnee", knee >= lastKnee - 1e-3f)
            last?.let {
                assertTrue("knee moves ${(leg.knee - it.knee).len()} at $hip", (leg.knee - it.knee).len() < 0.08f)
                assertTrue("ankle moves ${(leg.ankle - it.ankle).len()} at $hip", (leg.ankle - it.ankle).len() < 0.25f)
            }
            last = leg; lastKnee = knee
        }
        assertTrue("straight out at first", BlossomLegIkRig.freePoseLegs(base.copy(freeLegPose = sit.copy(groundHeight = height))).left.freeAngles!![1] < 5f)
        assertTrue("a real knee bend at the end: $lastKnee", lastKnee > 60f)
    }

    @Test
    fun theLegSlidersCoverEachPositionsOwnRange() {
        for (p in LegControls.ALPHA_POSITIONS + FreePosition.ALL_FOURS) {
            val s = p.start()
            assertEquals("$p", p.hipMin, s.copy(leftHipDeg = LegControls.hipDeg(1f, p)).leftHipDeg, 1e-4f)
            assertEquals("$p", p.hipMax, s.copy(leftHipDeg = LegControls.hipDeg(0f, p)).leftHipDeg, 1e-4f)
            assertEquals("$p", 0.3f, LegControls.straightness(LegControls.hipDeg(0.3f, p), p), 1e-5f)
        }
        assertEquals("sitting starts with her legs straight out", 1f,
            LegControls.straightness(FreePosition.SITTING.start().leftHipDeg, FreePosition.SITTING), 1e-5f)
    }
}
