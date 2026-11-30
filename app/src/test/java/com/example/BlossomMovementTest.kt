package com.example

import com.example.ui.components.ArmMovement
import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.CameraAnglePreset
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class BlossomMovementTest {
    @Test fun mixedArmCommandsAndFullBodyDefault() {
        val session = BlossomViewportSessionState()
        val camera = CameraAnglePreset.FULL_LEGS.resolveCamera(true)
        assertEquals(CameraAnglePreset.FULL_LEGS.ordinal, session.activePresetOrdinal)
        assertEquals(camera.zoom, session.camZoom, 0f)
        session.blossomSpreadPoseActive = true
        session.rightHand.requested = ArmMovement.BREAST_HOLD
        assertEquals(ArmMovement.SINGLE_SPREAD, session.leftHand.requested)
        assertTrue(session.blossomSpreadPoseActive)
        session.blossomSpreadPoseActive = false
        assertEquals(ArmMovement.REST, session.leftHand.requested)
        assertEquals(ArmMovement.REST, session.rightHand.requested)
    }

    @Test fun oneHandReachesBothLiveSurfaceTargets() {
        val scene = VulvaAnatomySceneMesh()
        for (side in listOf(-1f, 1f)) {
            for (spread in listOf(0f, 0.4f, 0.6f)) {
                val pose = VulvaDeformationState(leftOuter = spread, rightOuter = spread,
                    leftInner = spread, rightInner = spread, selfSpreadPose = 1f)
                val near = scene.computeOuterLabiaContactTarget(side, pose, true)
                val far = scene.computeOuterLabiaContactTarget(-side, pose, true)
                val sol = BlossomArmIkRig.solveSideArmIk(side, 1f, spread, contactTarget = near,
                    movement = ArmMovement.SINGLE_SPREAD, oppositeTarget = far)
                fun pad(index: Int): BlossomArmIkRig.Vec3 {
                    val flex = BlossomArmIkRig.resolveLocalFingerFlexWithThighClearance(index, side, sol, false)
                    return BlossomArmIkRig.evaluateFingerPadContactPoint(side, sol.restHand, sol.poseHand,
                        sol.fingerCurlWeight, index, flex)
                }
                val index = pad(1)
                val middle = pad(2)
                assertTrue("Fingers must straddle the midline", index.x * middle.x < 0f)
                for (target in listOf(near, far)) {
                    val error = minOf((index - target).len(), (middle - target).len())
                    assertTrue("side=$side spread=$spread pad error=$error", error < 0.045f)
                }
            }
        }
    }

    @Test fun frontWedgeMovesWhileCentralSeamStaysPinnedAndToggleRestoresPose() {
        val scene = VulvaAnatomySceneMesh()
        val body = scene.blossomBodyMesh
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val rest = body.vertexData.copyOf()
        val pose = VulvaDeformationState(leftLegSpread = 0.8f, rightLegSpread = 0.8f,
            betaRealismHipThighSwing = true, betaRealismUpperThighPivot = true)
        scene.update(pose, true)
        val original = body.vertexData.copyOf()
        scene.update(pose.copy(frontThighFollow = true), true)
        var wedge = 0
        var moving = 0
        var seam = 0
        for (i in 0 until body.vertexCount) {
            val b = i * stride
            val x = abs(rest[b])
            val y = rest[b + 1]
            val z = rest[b + 2]
            val dx = x / BlossomSdfBodyBuilder.PATCH_RX
            val dy = (y - BlossomSdfBodyBuilder.PATCH_CENTER_Y) / BlossomSdfBodyBuilder.PATCH_RY
            val r = sqrt(dx * dx + dy * dy)
            if (r <= 1.05f && z > 0.3f) {
                seam++
                for (axis in 0..2) assertEquals(original[b + axis], body.vertexData[b + axis], 1e-6f)
            }
            if (x in 0.7f..1.35f && y in -0.4f..0.4f && z > 0.45f) {
                wedge++
                if (abs(body.vertexData[b] - original[b]) > 0.01f) moving++
            }
        }
        assertTrue("sampled seam=$seam wedge=$wedge moved=$moving",
            seam > 0 && wedge > 10 && moving > wedge / 2)
        scene.update(pose, true)
        assertArrayEquals(original, body.vertexData, 1e-6f)
    }
}
