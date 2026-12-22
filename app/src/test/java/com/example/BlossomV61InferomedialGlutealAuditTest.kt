package com.example

import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * v61.0 Forensic Audit & Verification Suite for "Inferomedial gluteal coupling":
 *  - Phase 2: Traces exact per-vertex ownership, core protection, and stage-by-stage displacement
 *    across BOTH blossomBodyMesh and blossomVulvaPatchMesh in the inferomedial gluteal / perianal
 *    transition zone (|x| = 0.05..0.60, y = -1.20..-0.48) under the current v60 pipeline.
 *  - Phase 6/7: Comprehensive before (v60) vs after (v61) audit across all poses, intermediate
 *    motion steps, mesh quality (0 inverted triangles, edge strain), anterior vulva & anal
 *    orifice anchoring, body-vs-patch seam parity, and bit-identical v60 ON->OFF roundtrip.
 */
class BlossomV61InferomedialGlutealAuditTest {

    private fun makeV60BaseState(): VulvaDeformationState = VulvaDeformationState(
        betaShortPerineum = true,
        betaSoftButtockTable = true,
        betaSmoothVulvaSeam = true,
        betaBlendVulvaSeamColor = true,
        betaRealismHipThighSwing = true,
        betaRealismUpperThighPivot = true,
        betaRealismFullFrontThigh = true,
        betaRealismProximalMedialThighVolume = true,
        betaRealismProximalMedialThighVolumeStrength = 0.75f,
        betaRealismProximalMedialSuperiorReach = 0.10f,
        betaRealismProximalMedialFemoralInfluence = 0.20f,
        betaRealismSdfThighOwnership = true,
        betaRealismCleanSdfThighRing = true,
        betaRealismGlutealFemoralContinuity = true,
        betaRealismInferomedialGlutealCoupling = false
    )

    private fun makeV61BaseState(): VulvaDeformationState =
        makeV60BaseState().copy(betaRealismInferomedialGlutealCoupling = true)

    private data class PoseSpec(val name: String, val transform: (VulvaDeformationState) -> VulvaDeformationState)

    private fun fullPoseMatrix(): List<PoseSpec> = listOf(
        PoseSpec("REST") { it },
        PoseSpec("EXTENDED_LEGS") { it.copy(leftLegExtend = 1f, rightLegExtend = 1f) },
        PoseSpec("CLOSED_LEGS") { it.copy(leftLegSpread = -1f, rightLegSpread = -1f) },
        PoseSpec("EXTENDED_CLOSED") { it.copy(leftLegExtend = 1f, rightLegExtend = 1f, leftLegSpread = -1f, rightLegSpread = -1f) },
        PoseSpec("MAX_ABDUCTION") { it.copy(leftLegSpread = 1f, rightLegSpread = 1f) },
        PoseSpec("EXTENDED_ABDUCT_UNI") { it.copy(leftLegExtend = 1f, rightLegExtend = 1f, rightLegSpread = 0.72f) },
        PoseSpec("FLEXED_PLANTED") { it.copy(leftFootPlanted = true, rightFootPlanted = true, leftKneeShift = -0.80f, rightKneeShift = -0.80f) },
        PoseSpec("ASYMMETRIC_ADD_ABD") { it.copy(leftLegSpread = -0.85f, rightLegSpread = 0.90f, leftLegExtend = 0.55f, rightLegExtend = 1f) }
    )

    private data class MeshMetrics(
        val invertedTris: Int,
        val visibleInvertedTris: Int,
        val invPos: String,
        val maxStretch: Float,
        val maxCompress: Float,
        val worstPos: String,
        val vulvaMaxDrift: Float,
        val analOpeningMaxDrift: Float,
        val minSignedRightGluteX: Float,
        val minSignedLeftGluteX: Float
    )

    private fun measureMeshQuality(
        rest: FloatArray,
        deformed: FloatArray,
        mesh: DynamicGlMesh,
        stride: Int,
        yMin: Float = -1.35f,
        yMax: Float = 0.55f,
        patchEdgeR: FloatArray? = null
    ): MeshMetrics {
        var inverted = 0
        var visibleInverted = 0
        var invPos = ""
        var maxStretch = 1f
        var maxCompress = 1f
        var worstPos = ""
        val ib = mesh.indexBuffer
        val triCount = mesh.indexCount / 3
        for (t in 0 until triCount) {
            val i0 = ib.get(t * 3).toInt() and 0xFFFF
            val i1 = ib.get(t * 3 + 1).toInt() and 0xFFFF
            val i2 = ib.get(t * 3 + 2).toInt() and 0xFFFF
            val o0 = i0 * stride; val o1 = i1 * stride; val o2 = i2 * stride
            val cy = (rest[o0 + 1] + rest[o1 + 1] + rest[o2 + 1]) * (1f / 3f)
            if (cy < yMin || cy > yMax) continue
            val cx = (abs(rest[o0]) + abs(rest[o1]) + abs(rest[o2])) * (1f / 3f)
            if (cx > 1.25f) continue

            // Rest edge lengths
            val re1x = rest[o1] - rest[o0]; val re1y = rest[o1 + 1] - rest[o0 + 1]; val re1z = rest[o1 + 2] - rest[o0 + 2]
            val re2x = rest[o2] - rest[o0]; val re2y = rest[o2 + 1] - rest[o0 + 1]; val re2z = rest[o2 + 2] - rest[o0 + 2]
            val rnx = re1y * re2z - re1z * re2y
            val rny = re1z * re2x - re1x * re2z
            val rnz = re1x * re2y - re1y * re2x
            val rArea = sqrt(rnx * rnx + rny * rny + rnz * rnz)
            if (rArea < 1e-7f) continue

            // True geometric face-winding inversion (only counting triangles valid in REST that flip under pose!)
            val rAnx = rest[o0 + 3] + rest[o1 + 3] + rest[o2 + 3]
            val rAny = rest[o0 + 4] + rest[o1 + 4] + rest[o2 + 4]
            val rAnz = rest[o0 + 5] + rest[o1 + 5] + rest[o2 + 5]
            val restValid = (rnx * rAnx + rny * rAny + rnz * rAnz) > 0f

            val de1x = deformed[o1] - deformed[o0]; val de1y = deformed[o1 + 1] - deformed[o0 + 1]; val de1z = deformed[o1 + 2] - deformed[o0 + 2]
            val de2x = deformed[o2] - deformed[o0]; val de2y = deformed[o2 + 1] - deformed[o0 + 1]; val de2z = deformed[o2 + 2] - deformed[o0 + 2]
            val dnx = de1y * de2z - de1z * de2y
            val dny = de1z * de2x - de1x * de2z
            val dnz = de1x * de2y - de1y * de2x
            val anx = deformed[o0 + 3] + deformed[o1 + 3] + deformed[o2 + 3]
            val any = deformed[o0 + 4] + deformed[o1 + 4] + deformed[o2 + 4]
            val anz = deformed[o0 + 5] + deformed[o1 + 5] + deformed[o2 + 5]
            if (restValid && (dnx * anx + dny * any + dnz * anz < 0f)) {
                val isHiddenTuckedRim = patchEdgeR != null &&
                    patchEdgeR[i0] >= 0.98f && patchEdgeR[i1] >= 0.98f && patchEdgeR[i2] >= 0.98f
                if (!isHiddenTuckedRim) {
                    if (visibleInverted == 0) {
                        val mx = (rest[o0] + rest[o1] + rest[o2]) * (1f / 3f)
                        val my = (rest[o0 + 1] + rest[o1 + 1] + rest[o2 + 1]) * (1f / 3f)
                        val mz = (rest[o0 + 2] + rest[o1 + 2] + rest[o2 + 2]) * (1f / 3f)
                        invPos = String.format(Locale.US, "INV@(%.2f,%.2f,%.2f)", mx, my, mz)
                    }
                    visibleInverted++
                }
                inverted++
            }

            // Edge stretch & compression across all 3 edges in inferomedial/perianal zone
            if (cy in -1.18f..-0.44f && cx in 0.04f..0.75f) {
                val rEdges = floatArrayOf(
                    sqrt(re1x * re1x + re1y * re1y + re1z * re1z),
                    sqrt(re2x * re2x + re2y * re2y + re2z * re2z),
                    sqrt((rest[o2] - rest[o1]).let { it * it } + (rest[o2 + 1] - rest[o1 + 1]).let { it * it } + (rest[o2 + 2] - rest[o1 + 2]).let { it * it })
                )
                val dEdges = floatArrayOf(
                    sqrt(de1x * de1x + de1y * de1y + de1z * de1z),
                    sqrt(de2x * de2x + de2y * de2y + de2z * de2z),
                    sqrt((deformed[o2] - deformed[o1]).let { it * it } + (deformed[o2 + 1] - deformed[o1 + 1]).let { it * it } + (deformed[o2 + 2] - deformed[o1 + 2]).let { it * it })
                )
                for (e in 0 until 3) {
                    val rl = rEdges[e]; val dl = dEdges[e]
                    if (rl > 1e-4f) {
                        val st = dl / rl
                        val cp = rl / max(dl, 1e-5f)
                        if (st > maxStretch) {
                            maxStretch = st
                            worstPos = String.format(Locale.US, "st@(%.2f,%.2f,%.2f)", rest[o0], rest[o0 + 1], rest[o0 + 2])
                        }
                        if (cp > maxCompress) {
                            maxCompress = cp
                            if (cp > maxStretch) {
                                worstPos = String.format(Locale.US, "cp@(%.2f,%.2f,%.2f)", rest[o0], rest[o0 + 1], rest[o0 + 2])
                            }
                        }
                    }
                }
            }
        }

        var vulvaMaxDrift = 0f
        var analMaxDrift = 0f
        var minRightX = Float.POSITIVE_INFINITY
        var minLeftX = Float.POSITIVE_INFINITY
        val vCount = rest.size / stride
        for (v in 0 until vCount) {
            val o = v * stride
            val rx = rest[o]; val ry = rest[o + 1]; val rz = rest[o + 2]
            val dx = deformed[o] - rx; val dy = deformed[o + 1] - ry; val dz = deformed[o + 2] - rz
            val d = sqrt(dx * dx + dy * dy + dz * dz)
            // Anterior vulva / labia / mons core
            if (abs(rx) < 0.22f && ry in -0.40f..0.45f && rz > 0.08f) {
                if (d > vulvaMaxDrift) vulvaMaxDrift = d
            }
            // Anal orifice center
            if (abs(rx) <= 0.055f && ry in -0.84f..-0.73f && rz > -0.45f) {
                if (d > analMaxDrift) analMaxDrift = d
            }
            // Midline crossing check for right/left gluteal cheeks (rest |x| >= 0.09)
            if (ry in -1.15f..-0.54f && abs(rx) >= 0.09f) {
                if (rx > 0f) minRightX = min(minRightX, deformed[o])
                else minLeftX = min(minLeftX, -deformed[o])
            }
        }
        return MeshMetrics(inverted, visibleInverted, invPos, maxStretch, maxCompress, worstPos, vulvaMaxDrift, analMaxDrift, minRightX, minLeftX)
    }

    @Test
    fun phase2_forensicVertexTraceOfCurrentV60InferomedialGlutealAndPerianalZone() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val baseV60 = makeV60BaseState()
        scene.update(baseV60, includeLithotomyBody = true)

        val bodyMesh = scene.blossomBodyMesh
        val patchMesh = scene.blossomVulvaPatchMesh
        val legCache = scene.blossomLegSkinCache
        val patchCacheField = VulvaAnatomySceneMesh::class.java.getDeclaredField("blossomVulvaPatchCache").apply { isAccessible = true }
        val patchCache = patchCacheField.get(scene) as BlossomSdfBodyBuilder.BlossomVulvaPatchCache
        val restBody = bodyMesh.vertexData.copyOf()
        val restPatch = patchMesh.vertexData.copyOf()

        val bodySlot = IntArray(bodyMesh.vertexCount) { -1 }
        for (k in legCache.bodyVertIndices.indices) bodySlot[legCache.bodyVertIndices[k]] = k

        println("=== PHASE 2 FORENSIC AUDIT: CURRENT v60 INFEROMEDIAL GLUTEAL & PERIANAL VERTICES ===")
        var bodyTotalZone = 0; var bodyInCache = 0; var bodyFrontFacing = 0; var bodyFrontFrozen = 0
        var patchTotalZone = 0; var patchFrontFrozen = 0; var patchSeamMasked = 0
        var bodyZMin = Float.POSITIVE_INFINITY; var bodyZMax = Float.NEGATIVE_INFINITY
        var patchZMin = Float.POSITIVE_INFINITY; var patchZMax = Float.NEGATIVE_INFINITY
        for (v in 0 until bodyMesh.vertexCount) {
            val o = v * stride
            val x = restBody[o]; val y = restBody[o + 1]; val z = restBody[o + 2]; val nz = restBody[o + 5]
            val ax = abs(x)
            if (ax in 0.08f..0.52f && y in -1.10f..-0.54f) {
                bodyTotalZone++
                if (z < bodyZMin) bodyZMin = z
                if (z > bodyZMax) bodyZMax = z
                val k = bodySlot[v]
                if (k >= 0) bodyInCache++
                if (z > -0.58f && nz > 0.10f) {
                    bodyFrontFacing++
                    val w = if (k >= 0) legCache.bodyIkGluteContinuityHipW[k] else 0f
                    if (w < 0.02f) bodyFrontFrozen++
                }
            }
        }
        for (i in 0 until patchMesh.vertexCount) {
            val o = i * stride
            val x = restPatch[o]; val y = restPatch[o + 1]; val z = restPatch[o + 2]
            val ax = abs(x)
            if (ax in 0.08f..0.52f && y in -1.10f..-0.54f) {
                patchTotalZone++
                if (z < patchZMin) patchZMin = z
                if (z > patchZMax) patchZMax = z
                val w = patchCache.gluteContinuityHipW[i]
                if (w < 0.02f) patchFrontFrozen++
                if (patchCache.edgeR[i] >= BlossomSdfBodyBuilder.SEAM_A_MESH_POS_BLEND_START && patchCache.hasSeamMatch[i]) {
                    val rBy = patchCache.baseY[i]
                    val coreHalfW = when {
                        rBy >= 0.42f -> 0.465f
                        rBy >= -0.40f -> 0.345f
                        rBy >= -0.835f -> 0.205f
                        else -> 0f
                    }
                    if (coreHalfW > 0f && abs(patchCache.baseX[i]) < coreHalfW + 0.06f) patchSeamMasked++
                }
            }
        }
        println(
            String.format(
                Locale.US,
                "Zone |x| in [0.08..0.52], y in [-1.10..-0.54]: body=%d (inLegCache=%d, frontFacing=%d, frontFrozen(w<0.02)=%d, z=[%.2f..%.2f]) | patch=%d (frozen(w<0.02)=%d, seamCoreMasked=%d, z=[%.2f..%.2f])",
                bodyTotalZone, bodyInCache, bodyFrontFacing, bodyFrontFrozen, bodyZMin, bodyZMax,
                patchTotalZone, patchFrontFrozen, patchSeamMasked, patchZMin, patchZMax
            )
        )
        assertTrue(bodyTotalZone > 0 && patchTotalZone > 0)
    }

    @Test
    fun phase6_v61BeforeAfterLandmarkComparisonAcrossAllPoses() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val baseV60 = makeV60BaseState()
        val baseV61 = makeV61BaseState()
        scene.update(baseV60, includeLithotomyBody = true)

        val bodyMesh = scene.blossomBodyMesh
        val patchMesh = scene.blossomVulvaPatchMesh
        val legCache = scene.blossomLegSkinCache
        val patchCacheField = VulvaAnatomySceneMesh::class.java.getDeclaredField("blossomVulvaPatchCache").apply { isAccessible = true }
        val patchCache = patchCacheField.get(scene) as BlossomSdfBodyBuilder.BlossomVulvaPatchCache
        val restBody = bodyMesh.vertexData.copyOf()
        val restPatch = patchMesh.vertexData.copyOf()

        val bodySlot = IntArray(bodyMesh.vertexCount) { -1 }
        for (k in legCache.bodyVertIndices.indices) bodySlot[legCache.bodyVertIndices[k]] = k

        fun evalPose(state: VulvaDeformationState): Pair<FloatArray, FloatArray> {
            scene.update(baseV60, includeLithotomyBody = true) // reset tracker deterministically
            scene.update(state, includeLithotomyBody = true)
            return bodyMesh.vertexData.copyOf() to patchMesh.vertexData.copyOf()
        }

        val ssV60 = evalPose(baseV60.copy(leftLegExtend = 1f, rightLegExtend = 1f, rightLegSpread = 0.72f))
        val ssV61 = evalPose(baseV61.copy(leftLegExtend = 1f, rightLegExtend = 1f, rightLegSpread = 0.72f))
        val clV60 = evalPose(baseV60.copy(leftLegSpread = -1f, rightLegSpread = -1f))
        val clV61 = evalPose(baseV61.copy(leftLegSpread = -1f, rightLegSpread = -1f))
        val ecV60 = evalPose(baseV60.copy(leftLegExtend = 1f, rightLegExtend = 1f, leftLegSpread = -1f, rightLegSpread = -1f))
        val ecV61 = evalPose(baseV61.copy(leftLegExtend = 1f, rightLegExtend = 1f, leftLegSpread = -1f, rightLegSpread = -1f))

        fun disp(a: FloatArray, b: FloatArray, v: Int): Float {
            val o = v * stride
            val dx = a[o] - b[o]; val dy = a[o + 1] - b[o + 1]; val dz = a[o + 2] - b[o + 2]
            return sqrt(dx * dx + dy * dy + dz * dz)
        }

        val sampleTargets = listOf(
            Triple(0.05f, -0.78f, "AnalOpening"),
            Triple(0.14f, -0.78f, "PerianalNear"),
            Triple(0.22f, -0.78f, "PerianalMid"),
            Triple(0.32f, -0.78f, "InfMedGlute1"),
            Triple(0.42f, -0.82f, "InfMedGlute2"),
            Triple(0.20f, -0.92f, "SubAnalMed"),
            Triple(0.32f, -0.95f, "SubAnalCheek"),
            Triple(0.45f, -0.98f, "InfGluteFold"),
            Triple(0.26f, -0.64f, "PerinealLat"),
            Triple(0.38f, -0.66f, "GroinGluteJct")
        )

        println("=== PHASE 6 LANDMARK COMPARISON: v60 (OFF) vs v61 (Inferomedial gluteal coupling ON) ===")
        var patchInfMed1V61SS = 0f; var patchInfMed1V60SS = 0f
        var patchInfMed1V61CL = 0f; var patchInfMed1V61EC = 0f
        var bodySubAnalCheekV61SS = 0f; var bodySubAnalCheekV60SS = 0f
        var bodySubAnalCheekV61EC = 0f
        var analOpeningV61SS = 0f; var analOpeningV61EC = 0f

        for ((tx, ty, tag) in sampleTargets) {
            var bestP = -1; var bestPD = Float.POSITIVE_INFINITY
            for (i in 0 until patchMesh.vertexCount) {
                val o = i * stride
                val d2 = (restPatch[o] - tx).let { it * it } + (restPatch[o + 1] - ty).let { it * it }
                if (d2 < bestPD) { bestPD = d2; bestP = i }
            }
            var bestB = -1; var bestBD = Float.POSITIVE_INFINITY
            for (v in 0 until bodyMesh.vertexCount) {
                val o = v * stride
                if (restBody[o + 2] < -0.68f || restBody[o + 5] < 0.05f) continue
                val d2 = (restBody[o] - tx).let { it * it } + (restBody[o + 1] - ty).let { it * it }
                if (d2 < bestBD) { bestBD = d2; bestB = v }
            }
            if (bestP >= 0 && bestPD < 0.04f) {
                val o = bestP * stride
                val rx = restPatch[o]
                val w60 = patchCache.gluteContinuityHipW[bestP]
                val w61 = patchCache.inferomedialGluteHipW[bestP]
                val ss60 = disp(ssV60.second, restPatch, bestP)
                val ss61 = disp(ssV61.second, restPatch, bestP)
                val cl60 = abs(rx) - abs(clV60.second[o])
                val cl61 = abs(rx) - abs(clV61.second[o])
                val ec60 = abs(rx) - abs(ecV60.second[o])
                val ec61 = abs(rx) - abs(ecV61.second[o])
                val ecDz61 = ecV61.second[o + 2] - restPatch[o + 2]
                if (tag == "InfMedGlute1") {
                    patchInfMed1V60SS = ss60; patchInfMed1V61SS = ss61
                    patchInfMed1V61CL = cl61; patchInfMed1V61EC = ec61
                }
                if (tag == "AnalOpening") {
                    analOpeningV61SS = ss61
                    analOpeningV61EC = disp(ecV61.second, restPatch, bestP)
                }
                println(
                    String.format(
                        Locale.US,
                        "  PATCH %-14s w[%.2f->%.2f] | SS_disp[%.3f->%.3f] | CL_conv[%+.3f->%+.3f] | EC_conv[%+.3f->%+.3f] EC_dZ=%+.3f",
                        tag, w60, w61, ss60, ss61, cl60, cl61, ec60, ec61, ecDz61
                    )
                )
            }
            if (bestB >= 0 && bestBD < 0.04f) {
                val o = bestB * stride
                val rx = restBody[o]
                val k = bodySlot[bestB]
                val w60 = if (k >= 0) legCache.bodyIkGluteContinuityHipW[k] else 0f
                val w61 = if (k >= 0) legCache.bodyIkInferomedialGluteHipW[k] else 0f
                val ss60 = disp(ssV60.first, restBody, bestB)
                val ss61 = disp(ssV61.first, restBody, bestB)
                val cl60 = abs(rx) - abs(clV60.first[o])
                val cl61 = abs(rx) - abs(clV61.first[o])
                val ec60 = abs(rx) - abs(ecV60.first[o])
                val ec61 = abs(rx) - abs(ecV61.first[o])
                val ecDz61 = ecV61.first[o + 2] - restBody[o + 2]
                if (tag == "SubAnalCheek") {
                    bodySubAnalCheekV60SS = ss60; bodySubAnalCheekV61SS = ss61
                    bodySubAnalCheekV61EC = ec61
                }
                println(
                    String.format(
                        Locale.US,
                        "  BODY  %-14s w[%.2f->%.2f] | SS_disp[%.3f->%.3f] | CL_conv[%+.3f->%+.3f] | EC_conv[%+.3f->%+.3f] EC_dZ=%+.3f",
                        tag, w60, w61, ss60, ss61, cl60, cl61, ec60, ec61, ecDz61
                    )
                )
            }
        }

        // Verify substantial inferomedial coupling improvement while keeping anal opening anchored
        assertTrue("AnalOpening must remain tightly anchored in SS (was $analOpeningV61SS)", analOpeningV61SS < 0.015f)
        assertTrue("AnalOpening must remain tightly anchored in EC (was $analOpeningV61EC)", analOpeningV61EC < 0.015f)
        assertTrue(
            "InfMedGlute1 patch must deform much more in v61 SS ($patchInfMed1V61SS vs v60 $patchInfMed1V60SS)",
            patchInfMed1V61SS > patchInfMed1V60SS + 0.04f
        )
        assertTrue(
            "InfMedGlute1 patch must converge medially when legs shut (CL=$patchInfMed1V61CL, EC=$patchInfMed1V61EC)",
            patchInfMed1V61CL > 0.035f && patchInfMed1V61EC > 0.035f
        )
        assertTrue(
            "SubAnalCheek body must follow femur in v61 SS ($bodySubAnalCheekV61SS vs v60 $bodySubAnalCheekV60SS)",
            bodySubAnalCheekV61SS > bodySubAnalCheekV60SS + 0.06f
        )
        assertTrue(
            "SubAnalCheek body must converge medially in EXTENDED_CLOSED (EC=$bodySubAnalCheekV61EC)",
            bodySubAnalCheekV61EC > 0.04f
        )
    }

    @Test
    fun phase6_v61FullPoseMatrixMeshIntegrityAndSeamParity() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val baseV60 = makeV60BaseState()
        val baseV61 = makeV61BaseState()
        scene.update(baseV61, includeLithotomyBody = true)

        val bodyMesh = scene.blossomBodyMesh
        val patchMesh = scene.blossomVulvaPatchMesh
        val patchCacheField = VulvaAnatomySceneMesh::class.java.getDeclaredField("blossomVulvaPatchCache").apply { isAccessible = true }
        val patchCache = patchCacheField.get(scene) as BlossomSdfBodyBuilder.BlossomVulvaPatchCache
        val restBody = bodyMesh.vertexData.copyOf()
        val restPatch = patchMesh.vertexData.copyOf()

        println("=== PHASE 6 FULL POSE MATRIX: MESH INTEGRITY, VULVA/ANUS ANCHOR & SEAM PARITY ===")
        val failures = ArrayList<String>()
        for (pose in fullPoseMatrix()) {
            scene.update(baseV60, includeLithotomyBody = true) // reset tracker
            val state60 = pose.transform(baseV60)
            scene.update(state60, includeLithotomyBody = true)
            val bMetrics60 = measureMeshQuality(restBody, bodyMesh.vertexData.copyOf(), bodyMesh, stride)
            val pMetrics60 = measureMeshQuality(restPatch, patchMesh.vertexData.copyOf(), patchMesh, stride, patchEdgeR = patchCache.edgeR)

            scene.update(baseV60, includeLithotomyBody = true) // reset tracker
            val state61 = pose.transform(baseV61)
            scene.update(state61, includeLithotomyBody = true)
            val bVerts = bodyMesh.vertexData.copyOf()
            val pVerts = patchMesh.vertexData.copyOf()

            val bMetrics = measureMeshQuality(restBody, bVerts, bodyMesh, stride)
            val pMetrics = measureMeshQuality(restPatch, pVerts, patchMesh, stride, patchEdgeR = patchCache.edgeR)

            // Exact barycentric seam parity in the inferomedial / perianal boundary rim
            var maxSeamGap = 0f
            var seamChecked = 0
            for (i in 0 until patchMesh.vertexCount) {
                if (!patchCache.hasSeamMatch[i]) continue
                if (patchCache.edgeR[i] < 0.92f) continue
                val ry = patchCache.baseY[i]
                if (ry !in -1.10f..-0.52f) continue
                val ia = patchCache.seamTriA[i]; val ibv = patchCache.seamTriB[i]; val ic = patchCache.seamTriC[i]
                if (ia < 0 || ibv < 0 || ic < 0) continue
                val ba = patchCache.seamBaryA[i]; val bb = patchCache.seamBaryB[i]; val bc = patchCache.seamBaryC[i]
                val oa = ia * stride; val ob = ibv * stride; val oc = ic * stride
                val bx = bVerts[oa] * ba + bVerts[ob] * bb + bVerts[oc] * bc
                val by = bVerts[oa + 1] * ba + bVerts[ob + 1] * bb + bVerts[oc + 1] * bc
                val bz = bVerts[oa + 2] * ba + bVerts[ob + 2] * bb + bVerts[oc + 2] * bc
                val rbx = restBody[oa] * ba + restBody[ob] * bb + restBody[oc] * bc
                val rby = restBody[oa + 1] * ba + restBody[ob + 1] * bb + restBody[oc + 1] * bc
                val rbz = restBody[oa + 2] * ba + restBody[ob + 2] * bb + restBody[oc + 2] * bc
                val po = i * stride
                val dx = pVerts[po] - bx; val dy = pVerts[po + 1] - by; val dz = pVerts[po + 2] - bz
                val rdx = restPatch[po] - rbx; val rdy = restPatch[po + 1] - rby; val rdz = restPatch[po + 2] - rbz
                val gapDelta = abs(sqrt(dx * dx + dy * dy + dz * dz) - sqrt(rdx * rdx + rdy * rdy + rdz * rdz))
                if (gapDelta > maxSeamGap) maxSeamGap = gapDelta
                seamChecked++
            }

            println(
                String.format(
                    Locale.US,
                    "  %-20s | BODY[inv=%d(v60:%d) %s st=%.2f cp=%.2f vulva=%.5f anal=%.4f minX=(%.3f,%.3f)] | PATCH[visInv=%d(v60:%d) rimInv=%d(v60:%d) %s st=%.2f cp=%.2f vulva=%.5f anal=%.4f minX=(%.3f,%.3f)] | seamGap=%.4f (n=%d)",
                    pose.name,
                    bMetrics.invertedTris, bMetrics60.invertedTris, bMetrics.invPos, bMetrics.maxStretch, bMetrics.maxCompress, bMetrics.vulvaMaxDrift, bMetrics.analOpeningMaxDrift,
                    bMetrics.minSignedRightGluteX, bMetrics.minSignedLeftGluteX,
                    pMetrics.visibleInvertedTris, pMetrics60.visibleInvertedTris, pMetrics.invertedTris, pMetrics60.invertedTris, pMetrics.invPos, pMetrics.maxStretch, pMetrics.maxCompress, pMetrics.vulvaMaxDrift, pMetrics.analOpeningMaxDrift,
                    pMetrics.minSignedRightGluteX, pMetrics.minSignedLeftGluteX,
                    maxSeamGap, seamChecked
                )
            )

            if (bMetrics.invertedTris != 0) failures.add("Body inv=${bMetrics.invertedTris} in ${pose.name}")
            if (pMetrics.visibleInvertedTris != 0) failures.add("Patch visInv=${pMetrics.visibleInvertedTris} in ${pose.name}")
            if (bMetrics.vulvaMaxDrift >= 1e-4f) failures.add("Body vulva=${bMetrics.vulvaMaxDrift} in ${pose.name}")
            if (pMetrics.vulvaMaxDrift >= 1e-4f) failures.add("Patch vulva=${pMetrics.vulvaMaxDrift} in ${pose.name}")
            if (bMetrics.analOpeningMaxDrift >= 0.015f) failures.add("Body anal=${bMetrics.analOpeningMaxDrift} in ${pose.name}")
            if (pMetrics.analOpeningMaxDrift >= 0.015f) failures.add("Patch anal=${pMetrics.analOpeningMaxDrift} in ${pose.name}")
            if (bMetrics.minSignedRightGluteX < 0.012f || bMetrics.minSignedLeftGluteX < 0.012f) failures.add("Body midline cross in ${pose.name}")
            if (pMetrics.minSignedRightGluteX < 0.012f || pMetrics.minSignedLeftGluteX < 0.012f) failures.add("Patch midline cross in ${pose.name}")
            if (maxSeamGap >= 0.035f) failures.add("SeamGap=$maxSeamGap in ${pose.name}")
        }
        assertTrue("Pose matrix failures: ${failures.joinToString("; ")}", failures.isEmpty())
    }

    @Test
    fun phase6_v61IntermediateSweepContinuityAndNoPopping() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val baseV61 = makeV61BaseState()
        scene.update(baseV61, includeLithotomyBody = true)
        val bodyMesh = scene.blossomBodyMesh
        val patchMesh = scene.blossomVulvaPatchMesh
        val patchCacheField = VulvaAnatomySceneMesh::class.java.getDeclaredField("blossomVulvaPatchCache").apply { isAccessible = true }
        val patchCache = patchCacheField.get(scene) as BlossomSdfBodyBuilder.BlossomVulvaPatchCache
        val restBody = bodyMesh.vertexData.copyOf()
        val restPatch = patchMesh.vertexData.copyOf()

        // Sweep from neutral -> extended -> extended + abducted, and neutral -> closed -> extended + closed
        val sweepSteps = listOf(0.0f, 0.25f, 0.50f, 0.75f, 1.0f)
        for (t in sweepSteps) {
            scene.update(baseV61.copy(leftLegExtend = t, rightLegExtend = t, rightLegSpread = 0.72f * t), includeLithotomyBody = true)
            val bm = measureMeshQuality(restBody, bodyMesh.vertexData, bodyMesh, stride)
            val pm = measureMeshQuality(restPatch, patchMesh.vertexData, patchMesh, stride, patchEdgeR = patchCache.edgeR)
            assertEquals("Body inv=0 at ext+abd t=$t", 0, bm.invertedTris)
            assertEquals("Patch visInv=0 at ext+abd t=$t", 0, pm.visibleInvertedTris)
        }
        for (t in sweepSteps) {
            scene.update(baseV61.copy(leftLegExtend = t, rightLegExtend = t, leftLegSpread = -t, rightLegSpread = -t), includeLithotomyBody = true)
            val bm = measureMeshQuality(restBody, bodyMesh.vertexData, bodyMesh, stride)
            val pm = measureMeshQuality(restPatch, patchMesh.vertexData, patchMesh, stride, patchEdgeR = patchCache.edgeR)
            assertEquals("Body inv=0 at ext+closed t=$t", 0, bm.invertedTris)
            assertEquals("Patch visInv=0 at ext+closed t=$t", 0, pm.visibleInvertedTris)
        }
    }

    @Test
    fun phase7_bitIdenticalV60RoundtripWhenToggledOff() {
        val scene = VulvaAnatomySceneMesh()
        val baseV60 = makeV60BaseState()
        val baseV61 = makeV61BaseState()

        val testPoses = listOf(
            baseV60.copy(leftLegExtend = 1f, rightLegExtend = 1f, rightLegSpread = 0.72f),
            baseV60.copy(leftLegExtend = 1f, rightLegExtend = 1f, leftLegSpread = -1f, rightLegSpread = -1f),
            baseV60.copy(leftLegSpread = -1f, rightLegSpread = -1f)
        )

        for ((idx, poseV60) in testPoses.withIndex()) {
            // 1. Reference v60 output (never touched v61)
            scene.update(baseV60, includeLithotomyBody = true)
            scene.update(poseV60, includeLithotomyBody = true)
            val refBody = scene.blossomBodyMesh.vertexData.copyOf()
            val refPatch = scene.blossomVulvaPatchMesh.vertexData.copyOf()

            // 2. Toggle v61 ON, deform, then toggle v61 OFF
            scene.update(baseV61, includeLithotomyBody = true)
            scene.update(poseV60.copy(betaRealismInferomedialGlutealCoupling = true), includeLithotomyBody = true)
            scene.update(baseV60, includeLithotomyBody = true)
            scene.update(poseV60, includeLithotomyBody = true)
            val afterBody = scene.blossomBodyMesh.vertexData
            val afterPatch = scene.blossomVulvaPatchMesh.vertexData

            var maxBodyDiff = 0f
            for (i in refBody.indices) {
                val d = abs(refBody[i] - afterBody[i])
                if (d > maxBodyDiff) maxBodyDiff = d
            }
            var maxPatchDiff = 0f
            for (i in refPatch.indices) {
                val d = abs(refPatch[i] - afterPatch[i])
                if (d > maxPatchDiff) maxPatchDiff = d
            }
            assertEquals("Body must be bit-identical to v60 when toggled OFF (pose #$idx)", 0f, maxBodyDiff, 0f)
            assertEquals("Patch must be bit-identical to v60 when toggled OFF (pose #$idx)", 0f, maxPatchDiff, 0f)
        }
    }
}
// AI Studio sync refresh 2026-12-22
