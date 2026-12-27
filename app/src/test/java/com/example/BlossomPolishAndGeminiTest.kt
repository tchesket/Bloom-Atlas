package com.example

import com.example.data.ai.FirebaseAiBlossomGeminiBackend
import com.example.data.repository.UserPreferencesState
import com.example.ui.components.BlossomUpperBodyBuilder
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Focused regression suite covering:
 * - Gemini backend model/budget/failover configuration
 * - Axillary (armpit) smooth geometry & shading continuity
 * - Enhanced areola micro-relief & Montgomery tubercle geometry
 * - Secondary head-coupled hair sway (crown anchored + bit-identical rest)
 * - Upgraded hand & finger anatomy (vertex counts, sculpted normals, soft curl)
 * - Extra Beta Options gating defaults
 */
class BlossomPolishAndGeminiTest {

    @Test
    fun geminiBackend_usesGenerousThinkingBudgetAndValidFailoverModels() {
        assertEquals("gemini-4-hydrogen", FirebaseAiBlossomGeminiBackend.DEFAULT_GEMINI_MODEL_ID)
        assertEquals("gemini-3.5-flash-lite", FirebaseAiBlossomGeminiBackend.FALLBACK_GEMINI_MODEL_ID)
        assertTrue(
            "Structured output budget must leave ample headroom for thinking + JSON",
            FirebaseAiBlossomGeminiBackend.STRUCTURED_MAX_OUTPUT_TOKENS >= 2048
        )
        assertTrue(
            "Connection test output budget must leave ample headroom for thinking + reply",
            FirebaseAiBlossomGeminiBackend.CONNECTION_TEST_MAX_OUTPUT_TOKENS >= 2048
        )
    }

    @Test
    fun extraBetaOptions_defaultsOffWhileShowHeartRateRemainsToggleable() {
        val prefs = UserPreferencesState()
        assertFalse(prefs.showExtraBetaOptions)

        val session = BlossomViewportSessionState()
        val initialHr = session.betaLife2ShowHeartRate
        session.betaLife2ShowHeartRate = !initialHr
        assertEquals(!initialHr, session.betaLife2ShowHeartRate)
    }

    @Test
    fun handsAndNails_preserveExactVertexCountsAndUnitSculptedNormals() {
        val hands = BlossomUpperBodyBuilder.buildBlossomHandsMesh()
        val (nails, _) = BlossomUpperBodyBuilder.buildBlossomNailsMesh()

        assertEquals(8640, hands.vertexCount)
        assertEquals(1600, nails.vertexCount)

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        fun verifyUnitNormals(label: String, mesh: DynamicGlMesh) {
            val d = mesh.vertexData
            for (v in 0 until mesh.vertexCount) {
                val o = v * stride
                for (k in 0 until stride) {
                    assertTrue("$label v=$v ch=$k must be finite", d[o + k].isFinite())
                }
                val nx = d[o + 3]
                val ny = d[o + 4]
                val nz = d[o + 5]
                val len = sqrt(nx * nx + ny * ny + nz * nz)
                assertTrue("$label v=$v normal must be unit length (len=$len)", abs(len - 1f) < 1e-3f)
            }
        }
        verifyUnitNormals("hands", hands)
        verifyUnitNormals("nails", nails)
    }

    @Test
    fun armpitAreolaAndHairSway_maintainAnatomicalContinuityAndExactRestIdentity() {
        val scene = VulvaAnatomySceneMesh()
        val baseState = VulvaDeformationState(
            betaV84CraniofacialSdf = true,
            betaV83AnatomicalFaceSculpt = true,
            hairSwayX = 0f,
            hairSwayY = 0f
        )
        scene.update(baseState, includeLithotomyBody = true)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        // 1. Areola detail & finite unit normals on rendered breasts mesh
        val breasts = scene.blossomBreastsMesh
        val bd = breasts.vertexData
        var maxAreolaPigment = 0f
        var areolaCount = 0
        for (v in 0 until breasts.vertexCount) {
            val o = v * stride
            val p = bd[o + 9]
            if (p > maxAreolaPigment) maxAreolaPigment = p
            if (p > 0.25f) areolaCount++
            val len = sqrt(bd[o + 3] * bd[o + 3] + bd[o + 4] * bd[o + 4] + bd[o + 5] * bd[o + 5])
            assertTrue("Breast v=$v normal must be unit length (len=$len)", abs(len - 1f) < 1e-3f)
        }
        assertTrue("Areola must carry clear anatomical pigmentation (max=$maxAreolaPigment)", maxAreolaPigment > 0.45f)
        assertTrue("Areola region must span dense mesh vertices (count=$areolaCount)", areolaCount > 300)

        // 2. Axillary vault smoothness & soft AO (no dark crease pinch)
        val body = scene.blossomBodyMesh
        val d = body.vertexData
        var axillaCount = 0
        var minAxillaAo = 1f
        for (v in 0 until body.vertexCount) {
            val o = v * stride
            val ax = abs(d[o])
            val y = d[o + 1]
            val z = d[o + 2]
            if (ax in 0.72f..1.18f && y in 3.55f..4.35f && z > -0.85f) {
                axillaCount++
                val ao = d[o + 8]
                if (ao < minAxillaAo) minAxillaAo = ao
                val len = sqrt(d[o + 3] * d[o + 3] + d[o + 4] * d[o + 4] + d[o + 5] * d[o + 5])
                assertTrue("Axilla vertex normal must be unit length (len=$len)", abs(len - 1f) < 1e-3f)
            }
        }
        assertTrue("Should sample axillary vault vertices (count=$axillaCount)", axillaCount > 40)
        assertTrue(
            "Axillary vault baked AO must remain soft without dark smudge pinch (minAo=$minAxillaAo)",
            minAxillaAo >= 0.65f
        )

        // 3. Hair sway: crown stays anchored, lower locks (blossomHairWispsMesh) subtly sway, neutral restores bit-identically
        val restCap = scene.blossomHairMesh.vertexData.copyOf()
        val restLocks = scene.blossomHairWispsMesh.vertexData.copyOf()
        val vCount = scene.blossomHairWispsMesh.vertexCount

        scene.update(baseState.copy(hairSwayX = 0.14f, hairSwayY = 0.05f), includeLithotomyBody = true)
        val swayedLocks = scene.blossomHairWispsMesh.vertexData

        var maxCrownDrift = 0f
        var maxLowerDrift = 0f
        for (v in 0 until vCount) {
            val o = v * stride
            val rx = restLocks[o]
            val ry = restLocks[o + 1]
            val rz = restLocks[o + 2]
            val dx = swayedLocks[o] - rx
            val dy = swayedLocks[o + 1] - ry
            val dz = swayedLocks[o + 2] - rz
            val dist = sqrt(dx * dx + dy * dy + dz * dz)
            if (ry > 6.50f) {
                if (dist > maxCrownDrift) maxCrownDrift = dist
            } else if (ry < 5.75f) {
                if (dist > maxLowerDrift) maxLowerDrift = dist
            }
            val nLen = sqrt(
                swayedLocks[o + 3] * swayedLocks[o + 3] +
                    swayedLocks[o + 4] * swayedLocks[o + 4] +
                    swayedLocks[o + 5] * swayedLocks[o + 5]
            )
            assertTrue("Swayed hair normal must remain unit length (len=$nLen)", abs(nLen - 1f) < 1e-3f)
        }
        assertTrue("Crown hair must stay anchored (maxCrownDrift=$maxCrownDrift)", maxCrownDrift < 1e-4f)
        assertTrue(
            "Free-draping lower hair must subtly sway (maxLowerDrift=$maxLowerDrift)",
            maxLowerDrift in 0.015f..0.22f
        )

        scene.update(baseState, includeLithotomyBody = true)
        var maxRestoreErr = 0f
        for (i in restCap.indices) {
            val err = abs(scene.blossomHairMesh.vertexData[i] - restCap[i])
            if (err > maxRestoreErr) maxRestoreErr = err
        }
        for (i in restLocks.indices) {
            val err = abs(scene.blossomHairWispsMesh.vertexData[i] - restLocks[i])
            if (err > maxRestoreErr) maxRestoreErr = err
        }
        assertTrue("Neutral sway must restore exact rest hair (< 1e-5, got $maxRestoreErr)", maxRestoreErr < 1e-5f)
    }
}
// AI Studio sync refresh 2026-12-22
