package com.example

import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FreeLegPose
import com.example.ui.components.FreePosition
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Dragging a slider off all fours poses her several times over to find her ground: where her skin is drawn is worked
 * out again only for the skin that moved ([com.example.ui.components.FreeDrawnSkin]), and is exactly the same.
 */
class BlossomFreeSpeedTest {
    /** Most times a slider step may work out her whole skin: it is 3.1 lying and under 1 otherwise; it was 12 and 6. */
    private val MOST = 4f
    private val free = APP_DEFAULTS.copy(
        vulvaRealism = VulvaRealism.DEFAULT.copy(pelvisJoint = true, freePose = true), allFoursMode = true)

    /** [pos]'s starting pose, both hips [k] small slider steps further bent. */
    private fun step(pos: FreePosition, k: Int): VulvaDeformationState {
        val s = pos.start()
        val h = s.leftHipDeg + 0.2f * k
        return free.copy(freeLegPose = s.copy(leftHipDeg = h, rightHipDeg = h))
    }

    @Test
    fun aSliderStepDoesNotWorkOutHerSkinOverAndOver() {
        // Each step poses her several times and asks up to four times each where all her skin is. Counted, not timed:
        // the same on every machine.
        val report = StringBuilder()
        var ok = true
        for (pos in FreePosition.values()) {
            if (pos == FreePosition.ALL_FOURS) continue
            val sc = VulvaAnatomySceneMesh()
            for (k in 0..2) sc.update(step(pos, k), includeLithotomyBody = true)
            val before = sc.freeSupport.drawn.workedOut
            for (k in 3..7) sc.update(step(pos, k), includeLithotomyBody = true)
            val times = (sc.freeSupport.drawn.workedOut - before) / 5f / sc.blossomBodyMesh.vertexCount
            report.append("$pos: her whole skin %.2f times a step\n".format(times))
            if (times > MOST) ok = false
        }
        assertTrue(report.toString(), ok)
    }

    @Test
    fun onlySkinThatMovedIsWorkedOutAgain() {
        val sc = VulvaAnatomySceneMesh()
        val s = step(FreePosition.ON_SIDE, 0)
        sc.update(s, includeLithotomyBody = true)
        val pose = FreeLegPose.of(s)!!
        val skin = sc.freeSupport.drawn
        skin.refresh(pose)
        assertEquals("nothing moved", 0, skin.refresh(pose))
        val b = sc.blossomBodyMesh.vertexBuffer
        val o = 5000 * DynamicGlMesh.FLOATS_PER_VERTEX
        b.put(o, b.get(o) + 0.01f)
        assertEquals("one point moved", 1, skin.refresh(pose))
        assertEquals("another hip bend moves her whole pelvis", true,
            skin.refresh(pose.copy(leftHipDeg = 60f, rightHipDeg = 60f)) > sc.blossomBodyMesh.vertexCount / 2)
    }

    @Test
    fun theSkinKeptIsExactlyTheSkinDrawn() {
        // Dragged through every position with her back and neck bent too: bit for bit what each point alone gives.
        val sc = VulvaAnatomySceneMesh()
        val q = FloatArray(3)
        for (pos in FreePosition.values()) {
            val at = pos.start()
            for (p in listOf(at, at.copy(leftHipDeg = at.leftHipDeg + 6f), at.copy(archDeg = -20f, twistDeg = 15f), at.copy(kneeDeg = 40f))) {
                val s = free.copy(freeLegPose = p)
                sc.update(s, includeLithotomyBody = true)
                val pose = FreeLegPose.of(s)!!
                val skin = sc.freeSupport.drawn
                skin.refresh(pose)
                for (v in 0 until sc.blossomBodyMesh.vertexCount) {
                    sc.freeSupport.drawnBody(pose, v, q)
                    for (k in 0..2) assertEquals("$pos $p, vertex $v", q[k].toRawBits(), skin.points[3 * v + k].toRawBits())
                }
            }
        }
    }
}
