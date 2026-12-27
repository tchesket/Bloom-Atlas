package com.example

import com.example.data.repository.UserPreferencesState
import com.example.ui.components.BlossomCameraProjector
import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.FreeArm
import com.example.ui.components.FreeLegPose
import com.example.ui.components.FreePosition
import com.example.ui.components.LegControls
import com.example.ui.components.OnBackLegs
import com.example.ui.components.VulvaCamera3D
import com.example.ui.components.VulvaRealism
import com.example.ui.components.hipOf
import com.example.ui.components.withHip
import com.example.ui.viewmodel.AtlasUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Movements menu's leg sliders ([LegControls]) and the free movement alpha around them. */
class BlossomLegControlsTest {

    private val onBack = APP_DEFAULTS.copy(vulvaRealism = VulvaRealism.DEFAULT)
    private val allFours = APP_DEFAULTS.copy(vulvaRealism = LegControls.adjusting(VulvaRealism.DEFAULT), allFoursMode = true)

    @Test
    fun leftIsTheLegOnTheLeftOfTheScreenInBothPositions() {
        for (af in listOf(false, true)) {
            // Each position's opening view: from her feet, straight on.
            val cam = VulvaCamera3D(yawDeg = 0f, pitchDeg = if (af) -3f else -35f, zoom = 0.3f, targetY = 0f, targetZ = 0f, allFours = af)
            val projector = BlossomCameraProjector(cam, 1f)
            val legs = BlossomLegIkRig.freePoseLegs(if (af) allFours else onBack)
            fun knee(left: Boolean) = (if (LegControls.side(left, af) < 0f) legs.left else legs.right).knee
                .let { projector.projectUnclamped(it.x, it.y, it.z)!!.x }
            assertTrue("all fours $af: left ${knee(true)} right ${knee(false)}", knee(true) < knee(false))
        }
    }

    @Test
    fun anAllFoursLegSliderBendsOnlyItsOwnLegOverTheWholeRange() {
        for (side in listOf(-1f, 1f)) {
            val p = FreeLegPose().withHip(side, 40f)
            assertEquals(40f, p.hipOf(side), 0f)
            assertEquals(FreeLegPose().hipOf(-side), p.hipOf(-side), 0f)
        }
        assertEquals(FreeLegPose.HIP_MAX, LegControls.hipDeg(0f), 1e-4f)
        assertEquals(FreeLegPose.HIP_MIN, LegControls.hipDeg(1f), 1e-4f)
        for (d in listOf(12f, 35f, 82f, 90f)) assertEquals(d, LegControls.hipDeg(LegControls.straightness(d)), 1e-3f)
    }

    @Test
    fun theOnBackSlidersShareTheLegsWithoutEverAskingForBothAtOnce() {
        val rest = OnBackLegs(0f, 0f, 0f, 0f)
        assertEquals(OnBackLegs(0.7f, 0f, 0f, 0f), rest.withLeg(-1f, 0.7f))
        assertEquals(OnBackLegs(0f, 0.7f, 0f, 0f), rest.withLeg(1f, 0.7f))
        assertEquals(OnBackLegs(0f, 0f, -0.4f, 0f), rest.withApart(-0.4f))
        assertEquals(OnBackLegs(0f, 0f, 0f, 0.3f), rest.withKneesOut(0.3f))
        // Straightening a leg brings the knees back in by as much as it needs, and the other way round.
        val out = rest.withKneesOut(1f).withLeg(-1f, 0.25f)
        assertEquals(OnBackLegs(0.25f, 0f, 0f, 0.75f), out)
        assertEquals(OnBackLegs(0.5f, 0.1f, 0f, 0.5f), OnBackLegs(0.9f, 0.1f, 0f, 0f).withKneesOut(0.5f))
        // Held to the ranges dragging has.
        assertEquals(-0.88f, rest.withApart(-5f).apart, 0f)
        assertEquals(1f, rest.withApart(5f).apart, 0f)
        assertEquals(1f, rest.withLeg(1f, 3f).right, 0f)
        assertEquals(0f, rest.withKneesOut(-1f).kneesOut, 0f)
    }

    @Test
    fun theOnBackSlidersMoveHerLegsInSmallStepsAndKeepHerFeetOnTheBed() {
        fun legs(l: OnBackLegs) = BlossomLegIkRig.solveLegPairIk(
            leftSpread = l.apart, rightSpread = l.apart, leftKneeShift = 0f, rightKneeShift = 0f,
            useFullFrontThigh = true, leftExtend = l.left, rightExtend = l.right, frog = l.kneesOut
        )
        for (apart in listOf(-0.88f, 0f, 1f)) for (start in listOf(0f, 0.5f, 1f)) {
            var pose = OnBackLegs(0f, 0f, apart, start)
            var before = legs(pose)
            for (i in 1..20) {
                pose = pose.withLeg(-1f, i / 20f)
                val now = legs(pose)
                for ((a, b) in listOf(before.left.knee to now.left.knee, before.left.ankle to now.left.ankle)) {
                    assertTrue("apart $apart, knees out $start, straight ${i / 20f}: moved ${(a - b).len()}", (a - b).len() < 0.35f)
                }
                assertTrue("her ankle stays above the bed", now.left.ankle.z > com.example.ui.components.BlossomBodyBuilder.mattressSurfaceZ(now.left.ankle.y))
                before = now
            }
        }
    }

    @Test
    fun theLegSlidersWorkAfterAllOffInTheBetaLab() {
        val session = BlossomViewportSessionState()
        session.disableAllBetaToggles()
        val s = APP_DEFAULTS.copy(vulvaRealism = LegControls.adjusting(session.vulvaRealism), allFoursMode = true)
        assertNotNull("her legs follow the sliders", FreeLegPose.of(s))
    }

    @Test
    fun draggingAKneeOnAllFoursStillMovesHerLegsWhileTheyAreAdjusted() {
        val p = FreeLegPose(outwardDeg = 20f)
        assertTrue(LegControls.dragged(p, 0.2f).outwardDeg > 23f)
        assertTrue(LegControls.dragged(p, -0.2f).outwardDeg < 17f)
        assertEquals(FreeLegPose.OUTWARD_MAX, LegControls.dragged(p, 9f).outwardDeg, 0f)
        assertEquals(FreeLegPose.OUTWARD_MIN, LegControls.dragged(p, -9f).outwardDeg, 0f)
        assertEquals("only outward changes", p, LegControls.dragged(p, 0.2f).copy(outwardDeg = 20f))
    }

    @Test
    fun theFirstTouchOnAllFoursStartsFromWhereHerKneesAre() {
        assertEquals(FreeLegPose(), LegControls.start(0f, 0f))
        for (spread in listOf(-0.38f, -0.18f, 0.25f, 0.4f, 0.55f)) {
            val leg = BlossomLegIkRig.freePoseLegs(
                APP_DEFAULTS.copy(allFoursMode = true, leftLegSpread = spread, rightLegSpread = spread)
            ).right
            val thigh = leg.knee - leg.hip
            val outward = Math.toDegrees(kotlin.math.asin(thigh.x / thigh.len()).toDouble()).toFloat()
            assertEquals("spread $spread", outward, LegControls.start(spread, spread).outwardDeg, 3f)
        }
    }

    @Test
    fun withTheAlphaOffOnlyHerLegsStayAdjusted() {
        val legs = FreeLegPose(30f, 60f, 20f, 40f)
        val bent = legs.copy(archDeg = 10f, leanDeg = 5f, twistDeg = -5f, leftArm = FreeArm(), rightArm = FreeArm())
        assertEquals(legs, LegControls.legsOnly(bent))
        assertEquals(legs, LegControls.legsOnly(legs))
        // From an alpha position there is nothing to keep: its angles belong to another ground.
        for (p in FreePosition.values().filter { it != FreePosition.ALL_FOURS }) {
            assertEquals(p.name, FreeLegPose(), LegControls.legsOnly(p.start()))
        }
    }

    @Test
    fun theAlphaLeavesLyingOnHerBackToTheRealPosition() {
        assertEquals(
            listOf(FreePosition.KNEELING_UP, FreePosition.STANDING, FreePosition.SITTING, FreePosition.ON_SIDE),
            LegControls.ALPHA_POSITIONS
        )
    }

    @Test
    fun theAppStartsWithThePelvisJointOnAndTheAlphaOff() {
        assertTrue(BlossomViewportSessionState().vulvaRealism.pelvisJoint)
        assertFalse(BlossomViewportSessionState().vulvaRealism.freePose)
        assertFalse(UserPreferencesState().freeMovementAlphaEnabled)
        assertFalse(AtlasUiState().freeMovementAlphaEnabled)
        // Adjusting her legs is a pose, not one of the Beta Lab's switches.
        assertEquals(VulvaRealism.DEFAULT.enabledCount, LegControls.adjusting(VulvaRealism.DEFAULT).enabledCount)
    }
}
