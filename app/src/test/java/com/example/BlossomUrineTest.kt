package com.example

import com.example.ui.components.AllFoursPelvis
import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomUrineBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FluidGround
import com.example.ui.components.PelvisJoint
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlossomUrineTest {

    /** Measured along her pelvis as modelled; [BlossomPelvisJointTest] checks it all turns with the pelvis joint. */
    private val base = VulvaDeformationState(vulvaRealism = JOINT_OFF)
    private val st = DynamicGlMesh.FLOATS_PER_VERTEX

    @Test
    fun itStartsTapersInSpurtsAndStops() {
        assertEquals(0f, BlossomUrineBuilder.flowAt(0f), 1e-6f)
        assertTrue(BlossomUrineBuilder.flowAt(2f) > 0.8f)
        assertTrue(BlossomUrineBuilder.flowAt(6.8f) < BlossomUrineBuilder.flowAt(4f))
        // Spurts: the flow drops to nothing between them.
        var minSpurt = 1f
        var maxSpurt = 0f
        var t = 7.0f
        while (t < BlossomUrineBuilder.DURATION_SEC) {
            minSpurt = minOf(minSpurt, BlossomUrineBuilder.flowAt(t)); maxSpurt = maxOf(maxSpurt, BlossomUrineBuilder.flowAt(t))
            t += 0.01f
        }
        assertTrue("spurts: $minSpurt..$maxSpurt", minSpurt < 0.02f && maxSpurt > 0.2f)
        assertEquals(0f, BlossomUrineBuilder.flowAt(BlossomUrineBuilder.DURATION_SEC + 0.1f), 0f)
    }

    @Test
    fun theStreamLeavesTheOpeningAndLandsOnTheMattressBetweenHerThighs() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(base, includeLithotomyBody = true)
        assertTrue("nothing while she is not urinating", scene.blossomUrineMeshes.isEmpty())
        scene.update(base.copy(urineFlow = 1f, urinePhase = 1.3f, urinePuddle = 0.5f), includeLithotomyBody = true)
        val mesh = scene.blossomUrineMeshes.single()
        val d = mesh.vertexData
        for (k in 0 until mesh.vertexCount * st) assertTrue("finite", d[k].isFinite())
        // The first ring sits on the urethral opening; the last ring is down on the mattress, toward her feet.
        val first = 0
        val last = (56 - 1) * 9 * st
        assertEquals(0f, d[first], 0.03f)
        assertEquals(VulvaAnatomySceneMesh.URETHRA_Y, d[first + 1], 0.03f)
        assertTrue("toward her feet: ${d[last + 1]}", d[last + 1] < -0.8f)
        assertEquals(BlossomBodyBuilder.mattressSurfaceZ(d[last + 1]), d[last + 2], 0.05f)
        // Stopping clears it once the puddle has soaked away.
        scene.update(base, includeLithotomyBody = true)
        assertTrue(scene.blossomUrineMeshes.isEmpty())
    }

    @Test
    fun withThePelvisJointTheStreamStartsAtTheTurnedOpeningAndStillLands() {
        val scene = VulvaAnatomySceneMesh()
        val on = VulvaDeformationState(vulvaRealism = VulvaRealism.DEFAULT, urineFlow = 1f, urinePhase = 1.3f, urinePuddle = 0.5f)
        assertTrue("the app starts with it on", on.vulvaRealism.pelvisJoint)
        val last = (56 - 1) * 9 * st
        scene.update(on, includeLithotomyBody = true)
        val d = scene.blossomUrineMeshes.single().vertexData
        val zRest = scene.sampleBodySurfaceZForTest(0f, VulvaAnatomySceneMesh.URETHRA_Y, on) + 0.004f
        val o = PelvisJoint.onBack(0f, VulvaAnatomySceneMesh.URETHRA_Y, zRest)
        assertEquals(o[1], d[1], 0.03f)
        assertEquals(o[2], d[2], 0.03f)
        assertEquals("on the mattress", BlossomBodyBuilder.mattressSurfaceZ(d[last + 1]), d[last + 2], 0.06f)
        scene.update(on.copy(allFoursMode = true), includeLithotomyBody = true)
        val a = scene.blossomUrineMeshes.single().vertexData
        assertEquals("on the table", 0f, FluidGround.ALL_FOURS.height(a[last + 1], a[last + 2]), 0.06f)
    }

    @Test
    fun onAllFoursTheStreamFallsBackFromHerToTheTableNeverUp() {
        val scene = VulvaAnatomySceneMesh()
        val s = base.copy(allFoursMode = true, urineFlow = 1f, urinePhase = 1.3f, urinePuddle = 0.5f)
        scene.update(s, includeLithotomyBody = true)
        val mesh = scene.blossomUrineMeshes.single()
        val d = mesh.vertexData
        for (k in 0 until mesh.vertexCount * st) assertTrue("finite", d[k].isFinite())
        val rows = 56
        val cols = 9
        fun ring(r: Int, k: Int) = (0 until cols).sumOf { d[(r * cols + it) * st + k].toDouble() }.toFloat() / cols
        // Height and forward as she is posed: up and forward along the table.
        fun height(r: Int) = ring(r, 1) * BlossomBodyBuilder.ALL_FOURS_UP_Y + ring(r, 2) * BlossomBodyBuilder.ALL_FOURS_UP_Z
        fun forward(r: Int) = ring(r, 1) * BlossomBodyBuilder.ALL_FOURS_FWD_Y + ring(r, 2) * BlossomBodyBuilder.ALL_FOURS_FWD_Z
        // It leaves the urethral opening where it is in the pose.
        val zRest = scene.sampleBodySurfaceZForTest(0f, VulvaAnatomySceneMesh.URETHRA_Y, s) + 0.004f
        val o = AllFoursPelvis.surface(0f, VulvaAnatomySceneMesh.URETHRA_Y, zRest)
        assertEquals(o[1], ring(0, 1), 0.03f)
        assertEquals(o[2], ring(0, 2), 0.03f)
        // It falls the whole way, every ring lower than the one before, and goes back past her knees' side.
        for (r in 1 until rows) assertTrue("ring $r falls: ${height(r)} < ${height(r - 1)}", height(r) < height(r - 1))
        assertTrue("it drops most of a metre: ${height(0) - height(rows - 1)}", height(0) - height(rows - 1) > 2.5f)
        assertTrue("back, away from her head: ${forward(rows - 1)} < ${forward(0)}", forward(rows - 1) < forward(0))
        // It lands on the table, and the puddle lies on it.
        assertEquals(0f, FluidGround.ALL_FOURS.height(ring(rows - 1, 1), ring(rows - 1, 2)), 0.03f)
        for (v in rows * cols until mesh.vertexCount) {
            val h = FluidGround.ALL_FOURS.height(d[v * st + 1], d[v * st + 2])
            assertTrue("the puddle lies on the table: $h", h in -0.001f..0.02f)
        }
        // Back on her back, it falls to the mattress again.
        scene.update(s.copy(allFoursMode = false), includeLithotomyBody = true)
        val back = scene.blossomUrineMeshes.single().vertexData
        val last = (rows - 1) * cols * st
        assertEquals(BlossomBodyBuilder.mattressSurfaceZ(back[last + 1]), back[last + 2], 0.05f)
    }
}
// AI Studio sync refresh 2026-12-22
