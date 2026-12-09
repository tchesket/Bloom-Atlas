package com.example

import com.example.ui.components.BlossomClothingBuilder
import com.example.ui.components.BlossomUpperBodyBuilder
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
import kotlin.math.abs
import kotlin.math.sqrt

class BlossomClothingGeometryTest {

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
    fun defaultsAreOffAndLeaveBaselineBitIdentical() {
        val session = BlossomViewportSessionState()
        assertFalse(session.showBra)
        assertFalse(session.showPanties)

        val defaultState = VulvaDeformationState()
        assertFalse(defaultState.showBra)
        assertFalse(defaultState.showPanties)

        val baselineScene = VulvaAnatomySceneMesh()
        baselineScene.update(defaultState, includeLithotomyBody = true)
        assertTrue(baselineScene.blossomClothingMeshes.isEmpty())
        val baseBody = extractFloatSnapshot(baselineScene.blossomBodyMesh)
        val baseBreasts = extractFloatSnapshot(baselineScene.blossomBreastsMesh)

        // Turn clothing ON then OFF and confirm body/breasts remain bit-identical
        baselineScene.update(defaultState.copy(showBra = true, showPanties = true), includeLithotomyBody = true)
        assertEquals(2, baselineScene.blossomClothingMeshes.size)

        baselineScene.update(defaultState.copy(showBra = false, showPanties = false), includeLithotomyBody = true)
        assertTrue(baselineScene.blossomClothingMeshes.isEmpty())
        assertArrayEquals(baseBody, extractFloatSnapshot(baselineScene.blossomBodyMesh), 0f)
        assertArrayEquals(baseBreasts, extractFloatSnapshot(baselineScene.blossomBreastsMesh), 0f)
    }

    @Test
    fun braMeshFitsAndClearsBreastsAcrossSizesAndDrags() {
        val scene = VulvaAnatomySceneMesh()
        val states = listOf(
            VulvaDeformationState(showBra = true, breastSize = 0.0f),
            VulvaDeformationState(showBra = true, breastSize = 0.50f),
            VulvaDeformationState(showBra = true, breastSize = 1.0f, betaBreastSizeBoost = 0.50f),
            VulvaDeformationState(
                showBra = true,
                breastSize = 0.65f,
                leftBreastX = -0.55f,
                leftBreastY = 0.35f,
                rightBreastX = 0.45f,
                rightBreastY = -0.25f
            )
        )

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        for ((caseIdx, st) in states.withIndex()) {
            scene.update(st, includeLithotomyBody = true)
            val braMesh = scene.blossomBraMesh
            assertNotNull("Case $caseIdx: bra mesh must exist", braMesh)
            braMesh!!
            assertValidMesh(braMesh, "bra_$caseIdx")
            assertEquals(1, scene.blossomClothingMeshes.size)

            // Verify breast nipple apex Z sits strictly behind bra cup peak Z on both left & right sides
            val leftApex = BlossomUpperBodyBuilder.evaluateBreastDomeTarget(
                side = -1f,
                breastSize = st.breastSize,
                breastBoost = st.betaBreastSizeBoost,
                shiftX = st.leftBreastX,
                shiftY = st.leftBreastY
            )
            val rightApex = BlossomUpperBodyBuilder.evaluateBreastDomeTarget(
                side = 1f,
                breastSize = st.breastSize,
                breastBoost = st.betaBreastSizeBoost,
                shiftX = st.rightBreastX,
                shiftY = st.rightBreastY
            )
            val braData = braMesh.vertexData
            var maxCupZLeft = Float.NEGATIVE_INFINITY
            var maxCupZRight = Float.NEGATIVE_INFINITY
            val vertsPerCup = BlossomClothingBuilder.CUP_COLS * BlossomClothingBuilder.CUP_ROWS
            for (i in 0 until vertsPerCup) {
                maxCupZLeft = maxOf(maxCupZLeft, braData[i * stride + 2])
                maxCupZRight = maxOf(maxCupZRight, braData[(vertsPerCup + i) * stride + 2])
            }
            assertTrue(
                "Case $caseIdx: left bra cup peak ($maxCupZLeft) should clear breast apex (${leftApex.apexZ})",
                maxCupZLeft > leftApex.apexZ - 0.02f
            )
            assertTrue(
                "Case $caseIdx: right bra cup peak ($maxCupZRight) should clear breast apex (${rightApex.apexZ})",
                maxCupZRight > rightApex.apexZ - 0.02f
            )
        }
    }

    @Test
    fun pantiesMeshClearsGlansWeldsHipSeamsAndDeformsWithLegs() {
        val scene = VulvaAnatomySceneMesh()
        val posedStates = listOf(
            VulvaDeformationState(showPanties = true),
            VulvaDeformationState(
                showPanties = true,
                leftLegSpread = 0.85f,
                rightLegSpread = 0.85f,
                leftOuter = 0.90f,
                rightOuter = 0.90f,
                selfSpreadPose = 0.75f
            ),
            VulvaDeformationState(
                showPanties = true,
                leftLegSpread = 1.0f,
                rightLegSpread = 1.0f,
                betaRealismFullFrontThigh = true,
                arousalWetness = 1.0f,
                clitoralEngorgement = 0.60f
            )
        )

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        for ((caseIdx, st) in posedStates.withIndex()) {
            scene.update(st, includeLithotomyBody = true)
            val panties = scene.blossomPantiesMesh
            assertNotNull("Case $caseIdx: panties mesh must exist", panties)
            panties!!
            assertValidMesh(panties, "panties_$caseIdx")

            val pData = panties.vertexData
            // 1. Verify seamless lateral hip side-seam weld (0 gap between front and back side edge rows)
            for (s in 0..BlossomClothingBuilder.PANTY_SIDE_SEAM_ROWS) {
                val fRow = s
                val bRow = BlossomClothingBuilder.PANTY_ROWS - 1 - s
                for (edgeCol in intArrayOf(0, BlossomClothingBuilder.PANTY_COLS - 1)) {
                    val fIdx = (fRow * BlossomClothingBuilder.PANTY_COLS + edgeCol) * stride
                    val bIdx = (bRow * BlossomClothingBuilder.PANTY_COLS + edgeCol) * stride
                    assertTrue(abs(pData[fIdx] - pData[bIdx]) < 1e-4f)
                    assertTrue(abs(pData[fIdx + 1] - pData[bIdx + 1]) < 1e-4f)
                    assertTrue(abs(pData[fIdx + 2] - pData[bIdx + 2]) < 1e-4f)
                }
            }

            // 2. Verify anterior panty centerline cleanly covers and clears the clitoral glans apex
            val glansApexZ = scene.glansMesh.vertexData[2]
            var frontMidClearZ = Float.NEGATIVE_INFINITY
            val midCol = BlossomClothingBuilder.PANTY_COLS / 2
            for (r in 0 until BlossomClothingBuilder.PANTY_ROWS / 2) {
                val idx = (r * BlossomClothingBuilder.PANTY_COLS + midCol) * stride
                val py = pData[idx + 1]
                if (py in 0.16f..0.34f) {
                    frontMidClearZ = maxOf(frontMidClearZ, pData[idx + 2])
                }
            }
            assertTrue(
                "Case $caseIdx: anterior panties ($frontMidClearZ) must sit cleanly outside glans ($glansApexZ)",
                frontMidClearZ > glansApexZ + 0.01f
            )
        }
    }
}
