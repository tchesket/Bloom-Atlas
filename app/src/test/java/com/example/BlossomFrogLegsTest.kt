package com.example

import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomCameraProjector
import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomTouchHitResolver
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.TouchTargetZone
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaCamera3D
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Frog-leg exam legs on her back ([VulvaDeformationState.frogLegs]): the heels draw up together near the midline with
 * the soles turned toward each other, and the knees fall open toward the table.
 */
class BlossomFrogLegsTest {

    private fun frogPair(fullFrontThigh: Boolean, spread: Float = 0f, kneeShift: Float = 0f, frog: Float = 1f) =
        BlossomLegIkRig.solveLegPairIk(spread, spread, kneeShift, kneeShift, useFullFrontThigh = fullFrontThigh, frog = frog)

    @Test
    fun itIsOffByDefaultAndAllFoursIgnoresIt() {
        assertEquals(0f, VulvaDeformationState().frogLegs, 0f)
        assertEquals(0f, BlossomViewportSessionState().frogLegs, 0f)
        val kneel = BlossomLegIkRig.solveLegPairIk(0f, 0f, 0f, 0f, useFullFrontThigh = true, allFoursMode = true)
        val kneelFrog = BlossomLegIkRig.solveLegPairIk(0f, 0f, 0f, 0f, useFullFrontThigh = true, allFoursMode = true, frog = 1f)
        for ((a, b) in listOf(kneel.left to kneelFrog.left, kneel.right to kneelFrog.right)) {
            assertEquals(a.knee, b.knee)
            assertEquals(a.ankle, b.ankle)
            assertEquals(a.poseFoot.axisZ, b.poseFoot.axisZ)
        }
    }

    @Test
    fun theHeelsComeUpTogetherAndTheKneesFallOpen() {
        for (fft in listOf(false, true)) {
            val rest = frogPair(fft, frog = 0f)
            val frog = frogPair(fft)
            for (side in listOf(frog.left, frog.right)) {
                val s = side.side
                val restSide = if (s < 0f) rest.left else rest.right
                assertTrue("knee falls out to the side ($fft): ${side.knee}", side.knee.x * s > 2.8f)
                assertTrue("knee stays above the table ($fft): ${side.knee}", side.knee.z > BlossomBodyBuilder.MATTRESS_TOP_Z + 0.8f)
                assertTrue("knee drops toward the table ($fft): ${side.knee} vs ${restSide.knee}", side.knee.z < restSide.knee.z - 0.8f)
                assertTrue("heel near the midline ($fft): ${side.ankle}", abs(side.ankle.x) < 0.75f)
                assertTrue("heel drawn up toward her ($fft): ${side.ankle} vs ${restSide.ankle}", side.ankle.y > restSide.ankle.y + 0.8f)
                assertEquals("femur keeps its length", restSide.femurLength, side.femurLength, 2e-3f)
                assertEquals("shin keeps its length", restSide.shinLength, side.shinLength, 2e-3f)
            }
            assertTrue("the heels do not pass through each other ($fft)", frog.right.ankle.x - frog.left.ankle.x > 0.5f)
            assertTrue("the legs keep clear of each other ($fft): ${frog.minSurfaceSeparation}", frog.minSurfaceSeparation > 0f)
        }
    }

    @Test
    fun theSolesTurnToFaceEachOther() {
        for (fft in listOf(false, true)) {
            val frog = frogPair(fft)
            for (side in listOf(frog.left, frog.right)) {
                // axisZ is the top of the foot: it faces outward, so the sole faces the other foot.
                assertTrue("top of the foot faces outward ($fft): ${side.poseFoot.axisZ}", side.poseFoot.axisZ.x * side.side > 0.6f)
            }
        }
    }

    @Test
    fun aSqueezeStillBringsTheKneesUpAndIn() {
        val open = frogPair(true)
        val squeeze = frogPair(true, kneeShift = -1f)
        assertTrue("knee comes in: ${squeeze.right.knee} vs ${open.right.knee}", squeeze.right.knee.x < open.right.knee.x - 0.4f)
        assertTrue("knee comes up: ${squeeze.right.knee} vs ${open.right.knee}", squeeze.right.knee.z > open.right.knee.z + 0.2f)
        assertTrue("left knee mirrors it", squeeze.left.knee.x > open.left.knee.x + 0.4f)
    }

    @Test
    fun touchingAFrogKneeTouchesThatLeg() {
        val cam = VulvaCamera3D(yawDeg = 0f, pitchDeg = 13f, zoom = 0.140f, targetY = 1.05f, targetZ = -0.62f)
        val aspect = 0.86f
        val projector = BlossomCameraProjector(cam, aspect)
        for (fft in listOf(false, true)) {
            val deform = VulvaDeformationState(frogLegs = 1f, betaRealismFullFrontThigh = fft)
            val pair = frogPair(fft)
            for ((sol, zone) in listOf(pair.left to TouchTargetZone.LEFT_LEG, pair.right to TouchTargetZone.RIGHT_LEG)) {
                val k = sol.knee
                val s = projector.projectUnclamped(k.x, k.y, k.z)!!.toOffset()
                assertEquals("frog knee $k ($fft)", zone, BlossomTouchHitResolver.resolveTouchZone(s, cam, aspect, deform, showFullBody = true).zone)
            }
        }
    }

    /**
     * The skin behind the hip, where the thigh meets the buttock, stays a smooth surface in frog legs. When the thigh
     * turned fully outward on its own axis, that skin was dragged inward against the buttock and folded into a sharp
     * crease, which showed as a thin bright line beside the buttocks.
     */
    @Test
    fun theSkinWhereTheThighMeetsTheButtockDoesNotCrease() {
        val state = VulvaDeformationState()
        val rest = VulvaAnatomySceneMesh().also { it.update(state, includeLithotomyBody = true) }.blossomBodyMesh
        val frog = VulvaAnatomySceneMesh().also { it.update(state.copy(frogLegs = 1f), includeLithotomyBody = true) }.blossomBodyMesh
        val restCos = normalAgreement(rest, rest)
        val frogCos = normalAgreement(rest, frog)
        val s = DynamicGlMesh.FLOATS_PER_VERTEX
        var worst = 1f
        var checked = 0
        for (v in 0 until rest.vertexCount) {
            val x = abs(rest.vertexData[v * s])
            val y = rest.vertexData[v * s + 1]
            val z = rest.vertexData[v * s + 2]
            if (x < 0.2f || x > 1.6f || y > 0.4f || y < -1.6f || z > -0.3f || restCos[v] < 0.9f) continue
            checked++
            worst = minOf(worst, frogCos[v])
        }
        assertTrue("enough skin behind the hips: $checked", checked > 500)
        assertTrue("the shading normals follow the surface behind the hips (worst cos $worst)", worst > 0.8f)
    }

    /** For each vertex, the cosine between its stored normal in [posed] and the surface normal around it there. */
    private fun normalAgreement(topology: DynamicGlMesh, posed: DynamicGlMesh): FloatArray {
        val s = DynamicGlMesh.FLOATS_PER_VERTEX
        val d = posed.vertexData
        val idx = IntArray(topology.indexCount)
        if (topology.usesIntIndices) {
            val ib = topology.intIndexBuffer!!.duplicate(); ib.position(0); for (k in idx.indices) idx[k] = ib.get()
        } else {
            val ib = topology.indexBuffer.duplicate(); ib.position(0); for (k in idx.indices) idx[k] = ib.get().toInt() and 0xFFFF
        }
        val g = FloatArray(posed.vertexCount * 3)
        for (t in 0 until idx.size / 3) {
            val i0 = idx[t * 3]; val i1 = idx[t * 3 + 1]; val i2 = idx[t * 3 + 2]
            val ux = d[i1 * s] - d[i0 * s]; val uy = d[i1 * s + 1] - d[i0 * s + 1]; val uz = d[i1 * s + 2] - d[i0 * s + 2]
            val vx = d[i2 * s] - d[i0 * s]; val vy = d[i2 * s + 1] - d[i0 * s + 1]; val vz = d[i2 * s + 2] - d[i0 * s + 2]
            val nx = uy * vz - uz * vy; val ny = uz * vx - ux * vz; val nz = ux * vy - uy * vx
            for (v in intArrayOf(i0, i1, i2)) { g[v * 3] += nx; g[v * 3 + 1] += ny; g[v * 3 + 2] += nz }
        }
        return FloatArray(posed.vertexCount) { v ->
            val nx = d[v * s + 3]; val ny = d[v * s + 4]; val nz = d[v * s + 5]
            val gl = sqrt(g[v * 3] * g[v * 3] + g[v * 3 + 1] * g[v * 3 + 1] + g[v * 3 + 2] * g[v * 3 + 2]).coerceAtLeast(1e-12f)
            val nl = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-12f)
            (nx * g[v * 3] + ny * g[v * 3 + 1] + nz * g[v * 3 + 2]) / (gl * nl)
        }
    }
}
