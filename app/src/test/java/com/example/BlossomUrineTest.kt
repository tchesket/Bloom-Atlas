package com.example

import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomUrineBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlossomUrineTest {

    private val base = VulvaDeformationState(vulvaRealism = VulvaRealism.DEFAULT)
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
}
