package com.example

import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlossomLabiaPerfAuditTest {

    @Test
    fun verifyUpdatedBetaSliderDefaults() {
        val session = BlossomViewportSessionState()
        assertEquals(0.75f, session.betaRealismProximalMedialThighVolumeStrength, 1e-5f)
        assertEquals(0.10f, session.betaRealismProximalMedialSuperiorReach, 1e-5f)
        assertEquals(0.20f, session.betaRealismProximalMedialFemoralInfluence, 1e-5f)
        assertEquals(0.65f, session.betaRealismDynamicCreasesStrength, 1e-5f)
    }

    @Test
    fun profileLabiaSpreadVsBreastTouchPerformance() {
        val scene = VulvaAnatomySceneMesh()
        val baseDefaults = VulvaDeformationState(
            betaSmoothVulvaSeam = true,
            betaBlendVulvaSeamColor = true,
            betaSmoothBodyHoleCutoff = true,
            betaV3OrganicContinuity = true,
            betaV3ContinuityStrength = 0.50f,
            betaV3SoftPigmentation = true,
            betaV3PigmentStrength = 0.50f,
            betaV3AnatomicalAsymmetry = true,
            betaV3AsymmetryStrength = 0.85f,
            betaV3RegionalSurfaceDetail = true,
            betaV3SurfaceStrength = 0.36f,
            betaV3LabialVestibuleBlend = true,
            betaV3LabialBlendStrength = 0.75f,
            betaV3IntricateLabiaFolds = true,
            betaV3LabiaFoldsStrength = 0.65f,
            betaV3MedialRootContinuity = true,
            betaV3MedialRootStrength = 0.75f,
            betaV3HoodMonsBlend = true,
            betaV3HoodMonsStrength = 0.75f,
            betaV3HoodMonsUpperBlend = true,
            betaV3HoodMonsUpperStrength = 0.75f,
            betaV3IntroitusRoundness = 0.53f,
            betaRealismHipThighSwing = true,
            betaRealismFullFrontThigh = true,
            betaRealismProximalMedialThighVolume = true,
            betaRealismProximalMedialThighVolumeStrength = 0.75f,
            betaRealismProximalMedialSuperiorReach = 0.10f,
            betaRealismProximalMedialFemoralInfluence = 0.20f,
            betaRealismSdfThighOwnership = true,
            betaRealismCleanSdfThighRing = true,
            betaRealismDynamicCreases = true,
            betaRealismDynamicCreasesStrength = 0.65f
        )

        // Warmup JIT
        scene.update(baseDefaults, includeLithotomyBody = true)
        for (k in 0 until 8) {
            val t = (k + 1) * 0.05f
            scene.update(baseDefaults.copy(leftOuter = t, rightOuter = t, leftInner = t * 0.6f, rightInner = t * 0.6f), includeLithotomyBody = true)
        }
        scene.update(baseDefaults.copy(leftLegSpread = -0.88f, rightLegSpread = -0.88f), includeLithotomyBody = true)
        for (k in 0 until 8) {
            val t = (k + 1) * 0.05f
            scene.update(
                baseDefaults.copy(
                    leftLegSpread = -0.88f, rightLegSpread = -0.88f,
                    leftOuter = t, rightOuter = t, leftInner = t * 0.6f, rightInner = t * 0.6f
                ),
                includeLithotomyBody = true
            )
        }

        val iters = 20

        // 1. Breast drag
        scene.update(baseDefaults, includeLithotomyBody = true)
        val tBreast0 = System.nanoTime()
        for (k in 0 until iters) {
            val bx = (k % 10) * 0.05f - 0.25f
            scene.update(baseDefaults.copy(leftBreastX = bx, leftBreastY = bx * 0.5f), includeLithotomyBody = true)
        }
        val breastMs = (System.nanoTime() - tBreast0) / 1e6 / iters

        // 2. Labia spread with legs at rest (0.0)
        scene.update(baseDefaults, includeLithotomyBody = true)
        val tRest0 = System.nanoTime()
        for (k in 0 until iters) {
            val t = 0.10f + (k % 10) * 0.07f
            scene.update(baseDefaults.copy(leftOuter = t, rightOuter = t, leftInner = t * 0.6f, rightInner = t * 0.6f), includeLithotomyBody = true)
        }
        val labiaRestMs = (System.nanoTime() - tRest0) / 1e6 / iters

        // 3. Labia spread with legs CLOSED (-0.88)
        scene.update(baseDefaults.copy(leftLegSpread = -0.88f, rightLegSpread = -0.88f), includeLithotomyBody = true)
        val tClosed0 = System.nanoTime()
        for (k in 0 until iters) {
            val t = 0.10f + (k % 10) * 0.07f
            scene.update(
                baseDefaults.copy(
                    leftLegSpread = -0.88f, rightLegSpread = -0.88f,
                    leftOuter = t, rightOuter = t, leftInner = t * 0.6f, rightInner = t * 0.6f
                ),
                includeLithotomyBody = true
            )
        }
        val labiaClosedMs = (System.nanoTime() - tClosed0) / 1e6 / iters

        // Verify finite positions and predominantly outward (+Z) normals on closed-leg spread vulva & arch meshes
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        var patchPosNz = 0
        val pData = scene.blossomVulvaPatchMesh.vertexData
        for (i in 0 until scene.blossomVulvaPatchMesh.vertexCount) {
            val off = i * stride
            assertTrue("Vulva patch vertex $i must be finite", pData[off].isFinite() && pData[off + 1].isFinite() && pData[off + 2].isFinite())
            assertTrue("Vulva patch normal $i must be finite", pData[off + 3].isFinite() && pData[off + 4].isFinite() && pData[off + 5].isFinite())
            if (pData[off + 5] > 0f) patchPosNz++
        }
        assertTrue("Vulva patch normals must predominantly face +Z", patchPosNz > scene.blossomVulvaPatchMesh.vertexCount * 8 / 10)

        var archPosNz = 0
        val aData = scene.labiaHoodArchMesh.vertexData
        for (i in 0 until scene.labiaHoodArchMesh.vertexCount) {
            val off = i * stride
            assertTrue("Arch vertex $i must be finite", aData[off].isFinite() && aData[off + 1].isFinite() && aData[off + 2].isFinite())
            assertTrue("Arch normal $i must be finite", aData[off + 3].isFinite() && aData[off + 4].isFinite() && aData[off + 5].isFinite())
            if (aData[off + 5] > 0f) archPosNz++
        }
        assertTrue("Arch normals must predominantly face +Z", archPosNz > scene.labiaHoodArchMesh.vertexCount * 7 / 10)

        // 4. Labia spread with legs OPEN (+0.85)
        scene.update(baseDefaults.copy(leftLegSpread = 0.85f, rightLegSpread = 0.85f), includeLithotomyBody = true)
        val tOpen0 = System.nanoTime()
        for (k in 0 until iters) {
            val t = 0.10f + (k % 10) * 0.07f
            scene.update(
                baseDefaults.copy(
                    leftLegSpread = 0.85f, rightLegSpread = 0.85f,
                    leftOuter = t, rightOuter = t, leftInner = t * 0.6f, rightInner = t * 0.6f
                ),
                includeLithotomyBody = true
            )
        }
        val labiaOpenMs = (System.nanoTime() - tOpen0) / 1e6 / iters

        // 5. Sub-component timings for legs CLOSED (-0.88)
        val patchCacheField = VulvaAnatomySceneMesh::class.java.getDeclaredField("blossomVulvaPatchCache")
        patchCacheField.isAccessible = true
        val pCache = patchCacheField.get(scene) as BlossomSdfBodyBuilder.BlossomVulvaPatchCache
        val closedPair = BlossomLegIkRig.solveLegPairIk(
            leftSpread = -0.88f, rightSpread = -0.88f,
            leftKneeShift = 0f, rightKneeShift = 0f,
            useFullFrontThigh = true
        )
        val tApplyPatch0 = System.nanoTime()
        for (k in 0 until iters) {
            BlossomLegIkRig.applyFullFrontThighToVulvaPatch(
                vulvaPatchMesh = scene.blossomVulvaPatchMesh,
                cache = pCache,
                pairSol = closedPair,
                commitPatch = false,
                proximalMedialVolumeStrength = 0.75f,
                proximalMedialSuperiorReach = 0.10f,
                proximalMedialFemoralInfluence = 0.20f,
                useSdfThighOwnership = true,
                useCleanSdfThighRing = true
            )
        }
        val applyPatchMs = (System.nanoTime() - tApplyPatch0) / 1e6 / iters

        val tSeam0 = System.nanoTime()
        for (k in 0 until iters) {
            BlossomLegIkRig.reconstructVulvaPatchSeamFromDeformedBody(
                bodyMesh = scene.blossomBodyMesh,
                vulvaPatchMesh = scene.blossomVulvaPatchMesh,
                cache = pCache,
                seamSmoothActive = true,
                commitPatch = false
            )
        }
        val seamMs = (System.nanoTime() - tSeam0) / 1e6 / iters

        // Count active vertices in patch
        var hipNonZero = 0
        var seamMatch = 0
        for (i in 0 until pCache.count) {
            if (pCache.cleanSdfOwnershipHipW[i] > 0.0001f || pCache.sdfThighOwnershipHipW[i] > 0.0001f || pCache.fullFrontThighHipW[i] > 0.0001f) hipNonZero++
            if (pCache.edgeR[i] >= BlossomSdfBodyBuilder.SEAM_A_MESH_POS_BLEND_START && pCache.hasSeamMatch[i]) seamMatch++
        }

        val mPatch = VulvaAnatomySceneMesh::class.java.getDeclaredMethod("updateBlossomVulvaPatch", VulvaDeformationState::class.java, Boolean::class.javaPrimitiveType)
        mPatch.isAccessible = true
        val mGlans = VulvaAnatomySceneMesh::class.java.getDeclaredMethod("updateClitoralGlans", VulvaDeformationState::class.java, Boolean::class.javaPrimitiveType)
        mGlans.isAccessible = true
        val mArch = VulvaAnatomySceneMesh::class.java.getDeclaredMethod("updateContinuousLabiaHoodArch", VulvaDeformationState::class.java, Boolean::class.javaPrimitiveType)
        mArch.isAccessible = true
        val sampleState = baseDefaults.copy(leftLegSpread = -0.88f, rightLegSpread = -0.88f, leftOuter = 0.45f, rightOuter = 0.45f, leftInner = 0.30f, rightInner = 0.30f)

        val tPatch0 = System.nanoTime()
        for (k in 0 until iters) mPatch.invoke(scene, sampleState, false)
        val patchMs = (System.nanoTime() - tPatch0) / 1e6 / iters

        val tGlans0 = System.nanoTime()
        for (k in 0 until iters) mGlans.invoke(scene, sampleState, true)
        val glansMs = (System.nanoTime() - tGlans0) / 1e6 / iters

        val tArch0 = System.nanoTime()
        for (k in 0 until iters) mArch.invoke(scene, sampleState, true)
        val archMs = (System.nanoTime() - tArch0) / 1e6 / iters

        println("=== LABIA SPREAD PERF AUDIT (avg ms/frame over $iters iters) ===")
        println("  Breast drag                : %.3f ms".format(breastMs))
        println("  Labia spread (legs REST)   : %.3f ms".format(labiaRestMs))
        println("  Labia spread (legs OPEN)   : %.3f ms".format(labiaOpenMs))
        println("  Labia spread (legs CLOSED) : %.3f ms".format(labiaClosedMs))
        println("  Sub: updateVulvaPatch      : %.3f ms".format(patchMs))
        println("  Sub: updateClitoralGlans   : %.3f ms".format(glansMs))
        println("  Sub: updateLabiaHoodArch   : %.3f ms (verts=%d)".format(archMs, scene.labiaHoodArchMesh.vertexCount))
        println("  Sub: applyFullFrontPatch   : %.3f ms (hipNonZero=%d / %d)".format(applyPatchMs, hipNonZero, pCache.count))
        println("  Sub: reconstructSeamD      : %.3f ms (seamMatch=%d / %d)".format(seamMs, seamMatch, pCache.count))

        assertTrue(
            "Labia spread (legs CLOSED) regressed above 55 ms/frame (was %.2f ms)".format(labiaClosedMs),
            labiaClosedMs < 55.0
        )
    }
}
// AI Studio sync refresh 2026-12-22
