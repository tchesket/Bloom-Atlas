package com.example

import com.example.ui.components.AllFoursSupport
import com.example.ui.components.BlossomArmIkRig.Vec3
import com.example.ui.components.BlossomUpperBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class BlossomAllFoursFaceTest {

    private val c = 0.9723873f
    private val s = 0.23337296f

    private fun turn(q: Vec3, a: Float, f0: Float, h0: Float): Vec3 {
        val y = q.y - (c * f0 - s * h0)
        val z = q.z - (-s * f0 - c * h0)
        return Vec3(q.x, q.y + (cos(a) - 1f) * y + sin(a) * z, q.z + (cos(a) - 1f) * z - sin(a) * y)
    }

    // The upper-back turn, which is complete this far up her body.
    private fun spineTurned(p: Vec3, level: Float) = turn(p, AllFoursSupport.spine(level), 1.5f, 0.2f)

    // Her head lifted as one piece: the full neck angle about the neck pivot (table f 5.3, h -0.12).
    private fun turnedAsOnePiece(p: Vec3, level: Float) = spineTurned(turn(p, AllFoursSupport.neck(level), 5.3f, -0.12f), level)

    private fun dist(a: Vec3, b: Vec3) = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y) + (a.z - b.z) * (a.z - b.z))

    @Test
    fun liftingHerHeadOnAllFoursTurnsHerFaceAsOnePiece() {
        for (pitch in listOf(0f, 0.85f)) for (mouth in listOf(0f, 0.7f)) {
            val scene = VulvaAnatomySceneMesh()
            scene.update(
                VulvaDeformationState(allFoursMode = true, supportLevel = 1f, headPitch = pitch, mouthOpen = mouth, betaV84CraniofacialSdf = true),
                includeLithotomyBody = true
            )
            val head = scene.blossomHeadMesh
            val rig = scene.blossomHeadRigCache
            val rigid = rig.headCervicalRotWeights
            assertEquals(head.vertexCount, rigid.size)
            var face = 0
            var worst = 0f
            for (i in 0 until head.vertexCount) {
                val r = i * 6
                val local = BlossomUpperBodyBuilder.v84HeadWorldToLocal(rig.headRestPosNorm[r], rig.headRestPosNorm[r + 1], rig.headRestPosNorm[r + 2])
                // The front of her face, forehead to chin.
                if (abs(local[0]) > 0.3f || local[2] < 0.3f || local[1] !in -0.7f..0.4f) continue
                face++
                val o = i * DynamicGlMesh.FLOATS_PER_VERTEX
                val p = Vec3(head.vertexData[o], head.vertexData[o + 1], head.vertexData[o + 2])
                worst = maxOf(worst, dist(AllFoursSupport.posed(p, 1f, rigid[i]), turnedAsOnePiece(p, 1f)))
            }
            assertTrue("too few face vertices: $face", face > 2000)
            assertTrue("head pitch $pitch, mouth $mouth: her face bends by %.2f cm".format(worst * 11f), worst < 0.002f)
        }
    }

    @Test
    fun theNeckBetweenHerShouldersAndJawStillBendsGradually() {
        val neck = Vec3(0f, 5.3f, -0.6f)
        val bent = AllFoursSupport.posed(neck, 1f, 0f)
        assertTrue(dist(bent, turnedAsOnePiece(neck, 1f)) > 0.03f)
        assertTrue(dist(bent, spineTurned(neck, 1f)) > 0.03f)
    }
}
// AI Studio sync refresh 2026-12-22
