package com.example

import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomArmPose
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BlossomArmpitSkinTest {

    /**
     * With an arm raised, the hollow of the armpit is smoothed and re-lit from its own surface. Its normals must face
     * the way its triangles do: normals turned inward by the fold lit a pale, arrow-shaped patch in the hollow.
     */
    @Test
    fun aRaisedArmLeavesTheArmpitSmoothAndLitFromOutside() {
        val scene = VulvaAnatomySceneMesh()
        val m = scene.blossomBodyMesh
        val s = DynamicGlMesh.FLOATS_PER_VERTEX
        scene.update(VulvaDeformationState(), includeLithotomyBody = true)
        val rest = m.vertexData.copyOf()
        for (pose in listOf(BlossomArmPose.HAND_OVER_MOUTH, BlossomArmPose.UPPER_CHEST_REST, BlossomArmPose.GRAB_BREAST)) {
            for (p in floatArrayOf(0.5f, 1f)) {
                scene.update(
                    VulvaDeformationState(leftArmPose = pose, leftArmProgress = p, rightArmPose = pose, rightArmProgress = p),
                    includeLithotomyBody = true
                )
                val d = m.vertexData
                var inverted = 0
                var counted = 0
                for (t in 0 until m.indexCount / 3) {
                    val a = index(m, 3 * t); val b = index(m, 3 * t + 1); val c = index(m, 3 * t + 2)
                    if (BlossomArmIkRig.armpitRelaxMask(abs(rest[a * s]), rest[a * s + 1], rest[a * s + 2]) < 0.2f) continue
                    counted++
                    val ax = d[a * s]; val ay = d[a * s + 1]; val az = d[a * s + 2]
                    val ux = d[b * s] - ax; val uy = d[b * s + 1] - ay; val uz = d[b * s + 2] - az
                    val vx = d[c * s] - ax; val vy = d[c * s + 1] - ay; val vz = d[c * s + 2] - az
                    val gx = uy * vz - uz * vy; val gy = uz * vx - ux * vz; val gz = ux * vy - uy * vx
                    val nx = d[a * s + 3] + d[b * s + 3] + d[c * s + 3]
                    val ny = d[a * s + 4] + d[b * s + 4] + d[c * s + 4]
                    val nz = d[a * s + 5] + d[b * s + 5] + d[c * s + 5]
                    if (gx * nx + gy * ny + gz * nz < 0f) inverted++
                }
                println("ARMPIT_INVERTED pose=$pose p=$p inverted=$inverted of $counted")
                assertTrue("no armpit triangles found", counted > 50)
                assertTrue("$inverted armpit triangles lit from inside ($pose, p=$p)", inverted <= 6)
            }
        }
    }

    private fun index(m: DynamicGlMesh, i: Int): Int =
        if (m.usesIntIndices) m.intIndexBuffer!!.get(i) else (m.indexBuffer.get(i).toInt() and 0xffff)
}
// AI Studio sync refresh 2026-12-22
