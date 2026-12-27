package com.example

import com.example.ui.components.BlossomArmPose
import com.example.ui.components.BlossomCameraProjector
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaCamera3D
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.frameBlossomFullBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan

class BlossomBodyPresentationTest {
    @Test
    fun fullBodyPresetsFitTheRestingMeshAcrossLensesAndScreenShapes() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(
            VulvaDeformationState(betaV84CraniofacialSdf = true, betaSmoothNeckSeam = true),
            includeLithotomyBody = true
        )
        val meshes = with(scene) {
            listOf(blossomHairMesh, blossomHairWispsMesh, blossomHeadMesh, blossomBodyMesh,
                blossomHandsMesh, blossomPalmsMesh, blossomToesMesh)
        }
        for (yaw in listOf(-46f, 0f, 46f)) {
            for (fov in listOf(22f, 40f, 68f)) {
                val base = VulvaCamera3D(
                    yawDeg = yaw, pitchDeg = if (yaw == 0f) 13f else 17f,
                    targetY = 1.05f, targetZ = -0.62f, fovDeg = fov
                )
                for (aspect in listOf(0.45f, 0.86f, 1.9f)) {
                    val camera = frameBlossomFullBody(base, aspect, false, false)
                    val projector = BlossomCameraProjector(camera, aspect)
                    var top = 1f
                    var bottom = 0f
                    var lateral = 0f
                    for (mesh in meshes) {
                        val vertices = mesh.vertexData
                        for (i in 0 until mesh.vertexCount) {
                            val j = i * DynamicGlMesh.FLOATS_PER_VERTEX
                            val point = checkNotNull(projector.projectUnclamped(vertices[j], vertices[j + 1], vertices[j + 2]))
                            top = min(top, point.y)
                            bottom = max(bottom, point.y)
                            lateral = max(lateral, abs(point.x - 0.5f))
                        }
                    }
                    val label = "yaw=$yaw lens=$fov aspect=$aspect top=$top bottom=$bottom lateral=$lateral"
                    assertTrue(label, top >= 0.035f && bottom <= 0.965f && lateral < 0.47f)
                    if (aspect >= 0.86f) {
                        assertTrue(label, bottom - top >= 0.87f)
                        assertEquals(label, 1f, top + bottom, 0.025f)
                    }
                }
            }
        }
    }

    @Test
    fun overlaysReserveSpaceAndOffAxisTouchProjectionUsesTheActiveLens() {
        val base = VulvaCamera3D(yawDeg = 46f, pitchDeg = 17f, targetY = 1.05f, targetZ = -0.62f, fovDeg = 68f)
        val cam = frameBlossomFullBody(base, 0.86f, true, true)
        val projector = BlossomCameraProjector(cam, 0.86f)
        val center = checkNotNull(projector.projectUnclamped(cam.targetX, cam.targetY, cam.targetZ))
        assertEquals(0.5f, center.x, 1e-5f)
        assertEquals(0.5f, center.y, 1e-5f)
        val halfHeight = center.depth * tan(Math.toRadians(34.0)).toFloat()
        assertEquals(0.5f, projector.projectRadiusY(halfHeight, center.depth), 1e-5f)
        val foot = checkNotNull(projector.projectUnclamped(1.75f, -5.62f, -1.03f))
        assertTrue(foot.y < 0.87f)
        val elbow = checkNotNull(projector.projectUnclamped(2.54f, 2.28f, -1.28f))
        assertTrue(elbow.x < 0.85f)
    }

    @Test
    fun shadowAnchorsFollowEachElbowAndReturnToRest() {
        val scene = VulvaAnatomySceneMesh()
        val rest = VulvaDeformationState()
        scene.update(rest, includeLithotomyBody = true)
        val rig = scene.blossomArmSkinCache
        val left = rig.lastLeftElbowPos
        val right = rig.lastRightElbowPos
        scene.update(
            rest.copy(leftArmPose = BlossomArmPose.UPPER_CHEST_REST, leftArmProgress = 1f),
            includeLithotomyBody = true
        )
        assertTrue((left - rig.lastLeftElbowPos).len() > 0.05f)
        assertTrue((right - rig.lastRightElbowPos).len() < 1e-4f)
        scene.update(rest, includeLithotomyBody = true)
        assertTrue((left - rig.lastLeftElbowPos).len() < 1e-4f)
    }
}
// AI Studio sync refresh 2026-12-22
