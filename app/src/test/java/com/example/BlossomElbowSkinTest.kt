package com.example

import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomArmPose
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BlossomElbowSkinTest {

    /**
     * The forearm's roll off a pure elbow bend is spread along the forearm, so it must change smoothly however the arm
     * moves: a jump (the angle wrapping past a half turn) spins the forearm's skin in a single frame.
     */
    @Test
    fun theForearmsRollChangesSmoothlyThroughEveryArmMotion() {
        var worstStep = 0f
        var worstAbs = 0f
        for (side in listOf(-1f, 1f)) {
            for (pose in BlossomArmPose.values()) {
                var prev = Float.NaN
                for (i in 0..50) {
                    val tau = BlossomArmIkRig.elbowTwistAngle(BlossomArmIkRig.solveSideArmPose(side, pose, i / 50f))
                    if (!prev.isNaN()) worstStep = maxOf(worstStep, abs(tau - prev))
                    worstAbs = maxOf(worstAbs, abs(tau))
                    prev = tau
                }
            }
            val active = BlossomArmPose.values().filter { it != BlossomArmPose.REST }
            val ctx = BlossomArmIkRig.ArmPoseContext()
            for (from in active) for (to in active) {
                if (from == to) continue
                var prev = Float.NaN
                for (i in 0..20) {
                    val sol = BlossomArmIkRig.solveBlendedSideArmTransition(side, from, to, i / 20f, ctx)
                    val tau = BlossomArmIkRig.elbowTwistAngle(sol)
                    if (!prev.isNaN()) worstStep = maxOf(worstStep, abs(tau - prev))
                    worstAbs = maxOf(worstAbs, abs(tau))
                    prev = tau
                }
            }
        }
        println("ELBOW_ROLL worstStep=%.3f worstAbs=%.3f".format(worstStep, worstAbs))
        assertTrue("The forearm's roll jumps by $worstStep between nearby arm positions", worstStep < 0.5f)
        assertTrue("The forearm's roll reaches $worstAbs, near a half turn", worstAbs < 2.6f)
    }

    /** A sharply bent elbow (a hand over her mouth, on the way and held) keeps its skin from turning inside out. */
    @Test
    fun aHandOverTheMouthBendsTheElbowWithoutTurningItsSkinInsideOut() {
        val scene = VulvaAnatomySceneMesh()
        val m = scene.blossomBodyMesh
        val s = DynamicGlMesh.FLOATS_PER_VERTEX
        for (p in floatArrayOf(0.5f, 0.75f, 1f)) {
            scene.update(
                VulvaDeformationState(
                    leftArmPose = BlossomArmPose.HAND_OVER_MOUTH, leftArmProgress = p,
                    rightArmPose = BlossomArmPose.HAND_OVER_MOUTH, rightArmProgress = p
                ),
                includeLithotomyBody = true
            )
            val elbow = BlossomArmIkRig.solveSideArmPose(1f, BlossomArmPose.HAND_OVER_MOUTH, p).elbow
            val d = m.vertexData
            var inverted = 0
            for (t in 0 until m.indexCount / 3) {
                val a = index(m, 3 * t); val b = index(m, 3 * t + 1); val c = index(m, 3 * t + 2)
                val ax = d[a * s]; val ay = d[a * s + 1]; val az = d[a * s + 2]
                if (ax < 0f) continue
                val ex = ax - elbow.x; val ey = ay - elbow.y; val ez = az - elbow.z
                if (ex * ex + ey * ey + ez * ez > 1.6f * 1.6f) continue
                val ux = d[b * s] - ax; val uy = d[b * s + 1] - ay; val uz = d[b * s + 2] - az
                val vx = d[c * s] - ax; val vy = d[c * s + 1] - ay; val vz = d[c * s + 2] - az
                val gx = uy * vz - uz * vy; val gy = uz * vx - ux * vz; val gz = ux * vy - uy * vx
                val nx = d[a * s + 3] + d[b * s + 3] + d[c * s + 3]
                val ny = d[a * s + 4] + d[b * s + 4] + d[c * s + 4]
                val nz = d[a * s + 5] + d[b * s + 5] + d[c * s + 5]
                if (gx * nx + gy * ny + gz * nz < 0f) inverted++
            }
            println("ELBOW_INVERTED p=$p inverted=$inverted")
            assertTrue("$inverted triangles at the elbow turned inside out (hand over mouth, p=$p)", inverted <= 40)
        }
    }

    private fun index(m: DynamicGlMesh, i: Int): Int =
        if (m.usesIntIndices) m.intIndexBuffer!!.get(i) else (m.indexBuffer.get(i).toInt() and 0xffff)
}
// AI Studio sync refresh 2026-12-22
