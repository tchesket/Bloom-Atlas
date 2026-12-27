package com.example

import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomArmPose
import com.example.ui.components.BlossomEventGestureController
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.PEAK_EPISODE_TRIGGER_BPM
import com.example.ui.components.PEAK_PRE_EVENT_DURATION_MS
import com.example.ui.components.PEAK_PRE_EVENT_TARGET_BPM
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaGlTextureView
import com.example.ui.components.computePreEventHeartRateBpm
import com.example.ui.components.resolveSideArmPoseTransition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

class BlossomClitoralRubTest {

    @Test
    fun clitoralRubIkPreservesBoneLengthsAndOrthonormalFrameAcrossFullReachAndCircle() {
        val reaches = listOf(0.0f, 0.25f, 0.55f, 0.72f, 0.88f, 1.0f)
        val angles = listOf(0f, (0.5 * PI).toFloat(), PI.toFloat(), (1.5 * PI).toFloat())
        for (side in listOf(-1f, 1f)) {
            for (p in reaches) {
                for (ang in angles) {
                    val scale = if (p >= 0.70f) 1f else 0f
                    val sol = BlossomArmIkRig.solveSideArmPose(
                        side = side,
                        pose = BlossomArmPose.RUB_CLITORIS,
                        poseProgress = p,
                        ctx = BlossomArmIkRig.ArmPoseContext(
                            clitoralRubAngleRad = ang,
                            clitoralRubRadiusScale = scale
                        )
                    )
                    val upperLen = (sol.elbow - sol.shoulder).len()
                    val forearmLen = (sol.wrist - sol.elbow).len()
                    assertTrue(
                        "Upper arm length drifted at side=$side p=$p ang=$ang: $upperLen",
                        abs(upperLen - BlossomArmIkRig.UPPER_ARM_LEN) < 0.0025f
                    )
                    assertTrue(
                        "Forearm length drifted at side=$side p=$p ang=$ang: $forearmLen",
                        abs(forearmLen - BlossomArmIkRig.FOREARM_LEN) < 0.0025f
                    )
                    val det = sol.poseHand.axisX.cross(sol.poseHand.axisY).dot(sol.poseHand.axisZ)
                    assertTrue(
                        "Hand frame must remain right-handed orthonormal at side=$side p=$p: $det",
                        det in 0.99f..1.01f
                    )
                }
            }
        }
    }

    @Test
    fun clitoralRubTargetsTraceSmallCirclesCenteredOverClitoralHood() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(VulvaDeformationState(), includeLithotomyBody = true)

        fun targetAt(ang: Float): BlossomArmIkRig.Vec3 = scene.computeClitoralRubTarget(
            VulvaDeformationState(
                rightArmPose = BlossomArmPose.RUB_CLITORIS,
                rightArmProgress = 1f,
                clitoralRubAngleRad = ang,
                clitoralRubRadiusScale = 1f
            ),
            includeLithotomy = true
        )

        val east = targetAt(0f)
        val north = targetAt((0.5 * PI).toFloat())
        val west = targetAt(PI.toFloat())
        val south = targetAt((1.5 * PI).toFloat())

        for ((label, pt) in listOf("east" to east, "north" to north, "west" to west, "south" to south)) {
            assertTrue("$label X=${pt.x} must stay centered in small circle over clitoral hood", abs(pt.x) <= 0.042f)
            assertTrue("$label Y=${pt.y} must stay over dorsal clitoral hood / glans region", pt.y in 0.23f..0.33f)
            assertTrue("$label Z=${pt.z} must be finite and anterior to table", pt.z.isFinite() && pt.z > 0.05f)
        }

        assertTrue("Horizontal circular span expected: east.x=${east.x}, west.x=${west.x}", east.x - west.x > 0.055f)
        assertTrue("Vertical circular span expected: north.y=${north.y}, south.y=${south.y}", north.y - south.y > 0.070f)

        val palm0 = BlossomArmIkRig.resolveArmPoseTargetWorldPoint(
            side = 1f,
            targetPose = BlossomArmPose.RUB_CLITORIS,
            deform = VulvaDeformationState(
                rightArmPose = BlossomArmPose.RUB_CLITORIS,
                rightArmProgress = 1f,
                clitoralRubAngleRad = 0f,
                clitoralRubRadiusScale = 1f
            )
        )
        val palmPi = BlossomArmIkRig.resolveArmPoseTargetWorldPoint(
            side = 1f,
            targetPose = BlossomArmPose.RUB_CLITORIS,
            deform = VulvaDeformationState(
                rightArmPose = BlossomArmPose.RUB_CLITORIS,
                rightArmProgress = 1f,
                clitoralRubAngleRad = PI.toFloat(),
                clitoralRubRadiusScale = 1f
            )
        )
        assertTrue("Hand target should move smoothly during circular rub", abs(palm0[0] - palmPi[0]) > 0.02f)
    }

    @Test
    fun sceneMeshUpdateProducesValidFiniteUnitNormalsAcrossRubCycleAndRestReturn() {
        val scene = VulvaAnatomySceneMesh()
        val states = listOf(
            VulvaDeformationState(rightArmPose = BlossomArmPose.RUB_CLITORIS, rightArmProgress = 0.55f),
            VulvaDeformationState(rightArmPose = BlossomArmPose.RUB_CLITORIS, rightArmProgress = 1f, clitoralRubAngleRad = 0f, clitoralRubRadiusScale = 1f),
            VulvaDeformationState(rightArmPose = BlossomArmPose.RUB_CLITORIS, rightArmProgress = 1f, clitoralRubAngleRad = 2.1f, clitoralRubRadiusScale = 1f),
            VulvaDeformationState(rightArmPose = BlossomArmPose.RUB_CLITORIS, rightArmProgress = 1f, clitoralRubAngleRad = 4.4f, clitoralRubRadiusScale = 1f),
            VulvaDeformationState(rightArmPose = BlossomArmPose.REST, rightArmProgress = 0f, clitoralRubAngleRad = 4.4f, clitoralRubRadiusScale = 0f)
        )
        for ((idx, state) in states.withIndex()) {
            scene.update(state, includeLithotomyBody = true)
            for (mesh in listOf(scene.blossomBodyMesh, scene.blossomPalmsMesh, scene.blossomHandsMesh, scene.blossomNailsMesh)) {
                val data = mesh.vertexData
                for (v in 0 until mesh.vertexCount) {
                    val base = v * DynamicGlMesh.FLOATS_PER_VERTEX
                    val nx = data[base + 3]
                    val ny = data[base + 4]
                    val nz = data[base + 5]
                    assertTrue("State $idx vertex $v position must be finite", data[base].isFinite() && data[base + 1].isFinite() && data[base + 2].isFinite())
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz)
                    assertTrue("State $idx vertex $v normal length invalid: $nLen", abs(nLen - 1f) < 0.02f)
                }
            }
        }
    }

    @Test
    fun continuousClitoralRubEscalatesHeartRateTo136PreEventAndReleasesAt152() {
        var bpm = VulvaGlTextureView.RESTING_HEART_RATE_BPM
        var elapsedSec = 0f
        var triggerSec = -1f
        val dtSec = 0.065f
        while (elapsedSec < 45f) {
            bpm = VulvaGlTextureView.stepHeartRateBpm(
                currentBpm = bpm,
                dtSec = dtSec,
                targetSensitivityGain = 1.0f,
                activeDrive = 1.0f,
                secondsSinceLastStim = 0f
            )
            elapsedSec += dtSec
            if (triggerSec < 0f && bpm >= PEAK_EPISODE_TRIGGER_BPM) {
                triggerSec = elapsedSec
                break
            }
        }
        assertTrue(
            "Continuous clitoral rubbing (sensitivity=1.0) must trigger 136 BPM climax sequence within 45s (triggered at ${triggerSec}s, bpm=$bpm)",
            triggerSec in 15f..42f && bpm >= PEAK_EPISODE_TRIGGER_BPM
        )

        // Pre-event sequence climbs smoothly from 136 BPM -> 152 BPM over PEAK_PRE_EVENT_DURATION_MS while rubbing continues
        val preEndBpm = computePreEventHeartRateBpm(PEAK_EPISODE_TRIGGER_BPM, PEAK_PRE_EVENT_DURATION_MS)
        assertEquals(PEAK_PRE_EVENT_TARGET_BPM, preEndBpm, 0.01f)

        // Event gesture auto-controller must treat the rubbing arm as user-owned so it is NOT interrupted during Phase 1
        val controller = BlossomEventGestureController()
        val startOut = controller.onEventStarted(
            leftCurrentPose = BlossomArmPose.REST,
            rightCurrentPose = BlossomArmPose.RUB_CLITORIS,
            twoHandSpreadActive = false,
            enabled = true,
            rng = Random(42L)
        )
        assertNull("Auto gestures must not override user-requested RUB_CLITORIS right arm during pre-event", startOut.rightCommand)
        assertTrue("Rubbing right arm must stay userOwned during pre-event", controller.userOwnedRight)

        // When Phase 1 finishes (152 BPM reached), arm cleanly transitions back to REST
        val (nextLeft, nextRight, nextTwoHand) = resolveSideArmPoseTransition(
            currentLeft = BlossomArmPose.REST,
            currentRight = BlossomArmPose.RUB_CLITORIS,
            currentTwoHandActive = false,
            isLeft = false,
            targetPose = BlossomArmPose.REST
        )
        assertEquals(BlossomArmPose.REST, nextLeft)
        assertEquals(BlossomArmPose.REST, nextRight)
        assertFalse(nextTwoHand)
    }
}
// AI Studio sync refresh 2026-12-22
