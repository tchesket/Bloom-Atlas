package com.example

import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class BlossomButtPlugTest {

    private fun extractFloatSnapshot(mesh: DynamicGlMesh): FloatArray {
        val count = mesh.vertexCount * DynamicGlMesh.FLOATS_PER_VERTEX
        val out = FloatArray(count)
        val buf = mesh.vertexBuffer.duplicate()
        buf.position(0)
        buf.get(out)
        return out
    }

    private fun assertValidMesh(mesh: DynamicGlMesh, label: String) {
        assertTrue("$label must have vertices", mesh.vertexCount > 0)
        assertTrue("$label must have triangle indices", mesh.indexCount > 0 && mesh.indexCount % 3 == 0)
        val data = mesh.vertexData
        for (v in 0 until mesh.vertexCount) {
            val base = v * DynamicGlMesh.FLOATS_PER_VERTEX
            for (k in 0 until DynamicGlMesh.FLOATS_PER_VERTEX) {
                assertTrue("$label vert $v field $k must be finite", data[base + k].isFinite())
            }
            val nx = data[base + 3]
            val ny = data[base + 4]
            val nz = data[base + 5]
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            assertTrue("$label vert $v normal length $len should be ~1", len in 0.90f..1.10f)
        }
        val idxBuf = mesh.indexBuffer.duplicate()
        idxBuf.position(0)
        for (i in 0 until mesh.indexCount) {
            val idx = idxBuf.get().toInt() and 0xFFFF
            assertTrue("$label index $idx out of bounds (${mesh.vertexCount})", idx in 0 until mesh.vertexCount)
        }
    }

    @Test
    fun buttPlugDefaultsOffAndRestoresSceneBitIdenticallyWhenRemoved() {
        val session = BlossomViewportSessionState()
        assertFalse(session.showButtPlug)
        val restState = VulvaDeformationState()
        assertFalse(restState.showButtPlug)

        val scene = VulvaAnatomySceneMesh()
        scene.update(restState, includeLithotomyBody = true)
        assertTrue(scene.blossomClothingMeshes.isEmpty())
        val baseBody = extractFloatSnapshot(scene.blossomBodyMesh)
        val basePatch = extractFloatSnapshot(scene.blossomVulvaPatchMesh)

        scene.update(restState.copy(showButtPlug = true), includeLithotomyBody = true)
        assertEquals(1, scene.blossomClothingMeshes.size)
        val plugMesh = scene.blossomButtPlugMesh
        assertNotNull(plugMesh)
        assertValidMesh(plugMesh!!, "butt_plug_lithotomy")

        scene.update(restState.copy(showButtPlug = false), includeLithotomyBody = true)
        assertTrue(scene.blossomClothingMeshes.isEmpty())
        assertArrayEquals(baseBody, extractFloatSnapshot(scene.blossomBodyMesh), 0f)
        assertArrayEquals(basePatch, extractFloatSnapshot(scene.blossomVulvaPatchMesh), 0f)
    }

    @Test
    fun buttPlugRadiallyStretchesAnusAndWorksWithPantiesInBothViews() {
        val scene = VulvaAnatomySceneMesh()
        val restState = VulvaDeformationState(showButtPlug = false)
        val plugState = VulvaDeformationState(showButtPlug = true)

        // Compare anal orifice & perianal sphincter cuff at resting anus center (0f, -0.86f)
        val restCenter = scene.evaluateVulvaDetailForTest(0f, -0.86f, restState)
        val plugCenter = scene.evaluateVulvaDetailForTest(0f, -0.86f, plugState)
        assertTrue(
            "Inserted butt plug must deepen stretched anal canal (rest dz=${restCenter[0]}, plug dz=${plugCenter[0]})",
            plugCenter[0] < restCenter[0] - 0.04f
        )

        // Stretched anus expands outward radially past r = 0.095f where un-stretched anus already faded out
        val restOuterRing = scene.evaluateVulvaDetailForTest(0.098f, -0.86f, restState)
        val plugOuterRing = scene.evaluateVulvaDetailForTest(0.098f, -0.86f, plugState)
        assertTrue(
            "Stretched anal cuff at x=0.098 must expose stretched mucosa (rest=${restOuterRing[1]}, plug=${plugOuterRing[1]})",
            plugOuterRing[1] > restOuterRing[1] + 0.15f
        )
        assertTrue(
            "Stretched anal cuff must visibly raise/cup around the plug neck (rest dz=${restOuterRing[0]}, plug dz=${plugOuterRing[0]})",
            plugOuterRing[0] > restOuterRing[0] + 0.008f
        )

        // Combined clothing overlay (Panties + Bra + Butt Plug) in Full Body mode
        scene.update(
            VulvaDeformationState(showBra = true, showPanties = true, showButtPlug = true),
            includeLithotomyBody = true
        )
        assertEquals(3, scene.blossomClothingMeshes.size)
        assertValidMesh(scene.blossomButtPlugMesh!!, "butt_plug_with_panties")
        assertValidMesh(scene.blossomPantiesMesh!!, "panties_over_butt_plug")

        // Standalone Exam Pelvis mode also updates plug cleanly
        scene.update(VulvaDeformationState(showButtPlug = true), includeLithotomyBody = false)
        assertValidMesh(scene.blossomButtPlugMesh!!, "butt_plug_exam_pelvis")
    }
}
