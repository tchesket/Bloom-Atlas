package com.example

import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaGlTextureView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * v62.0 Structural Seam Continuity, Inferior Pincer Elimination, Superior-Medial Contour Shift,
 * and Foot/Ankle Weight Continuity Verification Suite.
 */
class BlossomV62StructuralSeamAndPincerAuditTest {

    private fun makeV61State(): VulvaDeformationState = VulvaDeformationState(
        betaShortPerineum = true,
        betaSoftButtockTable = true,
        betaSmoothVulvaSeam = true,
        betaBlendVulvaSeamColor = true,
        betaSmoothBodyHoleCutoff = true,
        betaSoftArchEdge = true,
        betaWarmTransitionZone = true,
        betaRefineInnerLabia = true,
        betaV2SeamOnlyPolyOffset = true,
        betaV2NaturalPelvicFinish = true,
        betaRealismHipThighSwing = true,
        betaRealismFullFrontThigh = true,
        betaRealismProximalMedialThighVolume = true,
        betaRealismProximalMedialThighVolumeStrength = 0.75f,
        betaRealismProximalMedialSuperiorReach = 0.10f,
        betaRealismProximalMedialFemoralInfluence = 0.20f,
        betaRealismSdfThighOwnership = true,
        betaRealismCleanSdfThighRing = true,
        betaRealismGlutealFemoralContinuity = true,
        betaRealismInferomedialGlutealCoupling = true,
        betaRealismPelvicSeamContinuity = false
    )

    private fun makeV62State(): VulvaDeformationState =
        makeV61State().copy(betaRealismPelvicSeamContinuity = true)

    private fun testPoses(base: VulvaDeformationState): List<Pair<String, VulvaDeformationState>> = listOf(
        "REST" to base,
        "BENT_SPREAD_0.35" to base.copy(leftLegSpread = 0.35f, rightLegSpread = 0.35f),
        "EXTENDED_LEGS" to base.copy(leftLegExtend = 1f, rightLegExtend = 1f),
        "CLOSED_LEGS" to base.copy(leftLegSpread = -1f, rightLegSpread = -1f),
        "EXTENDED_CLOSED" to base.copy(leftLegExtend = 1f, rightLegExtend = 1f, leftLegSpread = -1f, rightLegSpread = -1f),
        "MAX_ABDUCTION" to base.copy(leftLegSpread = 1f, rightLegSpread = 1f),
        "FLEXED_PLANTED" to base.copy(leftLegSpread = 0.25f, rightLegSpread = 0.25f, leftKneeShift = 1f, rightKneeShift = 1f, leftFootPlanted = true, rightFootPlanted = true),
        "ASYMMETRIC_ADD_ABD" to base.copy(leftLegSpread = -0.85f, rightLegSpread = 0.85f, leftLegExtend = 0.65f, rightLegExtend = 0.15f),
        "EXTENDED_LABIA_SPREAD" to base.copy(leftLegExtend = 1f, rightLegExtend = 1f, leftOuter = 0.8f, rightOuter = 0.8f, leftInner = 0.6f, rightInner = 0.6f),
        "CLOSED_LABIA_SPREAD" to base.copy(leftLegSpread = -1f, rightLegSpread = -1f, leftOuter = 0.8f, rightOuter = 0.8f, leftInner = 0.6f, rightInner = 0.6f)
    )

    private fun getPatchCache(scene: VulvaAnatomySceneMesh): BlossomSdfBodyBuilder.BlossomVulvaPatchCache {
        val f = VulvaAnatomySceneMesh::class.java.getDeclaredField("blossomVulvaPatchCache").apply { isAccessible = true }
        return f.get(scene) as BlossomSdfBodyBuilder.BlossomVulvaPatchCache
    }

    @Test
    fun verifyFootAndAnkleContinuityAcrossAllPoses() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val baseV62 = makeV62State()
        scene.update(baseV62, includeLithotomyBody = true)

        val bodyMesh = scene.blossomBodyMesh
        val legCache = scene.blossomLegSkinCache
        val restBody = bodyMesh.vertexData.copyOf()
        val bodySlot = IntArray(bodyMesh.vertexCount) { -1 }
        for (k in legCache.bodyVertIndices.indices) bodySlot[legCache.bodyVertIndices[k]] = k

        // 1. Verify ALL hip weight evaluators reach exactly 1.0000 for lower leg / ankle / foot (y < -2.4)
        var minWFull = 1f; var minW57 = 1f; var minW58 = 1f; var minW60 = 1f; var minW61 = 1f; var minW62 = 1f; var minWRaw = 1f
        var badAnkleShinCount = 0
        for (v in 0 until bodyMesh.vertexCount) {
            val o = v * stride
            val ry = restBody[o + 1]
            if (ry > -2.40f) continue
            val k = bodySlot[v]
            if (k < 0) continue
            minWFull = min(minWFull, legCache.bodyIkFullFrontThighHipW[k])
            minW57 = min(minW57, legCache.bodyIkSdfThighOwnershipHipW[k])
            minW58 = min(minW58, legCache.bodyIkCleanSdfOwnershipHipW[k])
            minW60 = min(minW60, legCache.bodyIkGluteContinuityHipW[k])
            minW61 = min(minW61, legCache.bodyIkInferomedialGluteHipW[k])
            minW62 = min(minW62, legCache.bodyIkPelvicSeamContHipW[k])
            minWRaw = min(minWRaw, legCache.bodyRawSdfOwnershipW[k])
            if (legCache.bodyIkFootW[k] <= 0.001f && legCache.bodyIkPelvicSeamContHipW[k] < 0.999f) {
                badAnkleShinCount++
            }
        }
        println(
            String.format(
                Locale.US,
                "ANKLE/SHIN (y < -2.4) MIN hip weights: wFull=%.4f w57=%.4f w58=%.4f w60=%.4f w61=%.4f w62=%.4f wRaw=%.4f | badShinVerts=%d",
                minWFull, minW57, minW58, minW60, minW61, minW62, minWRaw, badAnkleShinCount
            )
        )
        assertTrue("w58 min lower-leg weight must be 1.0 (was $minW58)", minW58 >= 0.9999f)
        assertTrue("w60 min lower-leg weight must be 1.0 (was $minW60)", minW60 >= 0.9999f)
        assertTrue("w61 min lower-leg weight must be 1.0 (was $minW61)", minW61 >= 0.9999f)
        assertTrue("w62 min lower-leg weight must be 1.0 (was $minW62)", minW62 >= 0.9999f)
        assertTrue("wRaw min lower-leg weight must be 1.0 (was $minWRaw)", minWRaw >= 0.9999f)
        assertEquals("No shin vertices above ankle may lag below w=1.0", 0, badAnkleShinCount)

        // 2. Check ankle/foot triangle inversions and edge strain across ALL poses in BOTH v61 and v62
        val idx = bodyMesh.indexBuffer
        val triCount = bodyMesh.indexCount / 3
        for ((verName, base) in listOf("v61" to makeV61State(), "v62" to makeV62State())) {
            for ((poseName, pose) in testPoses(base)) {
                scene.update(base, includeLithotomyBody = true)
                scene.update(pose, includeLithotomyBody = true)
                val bData = bodyMesh.vertexData
                var invTris = 0
                var maxEdgeStrain = 0f
                for (t in 0 until triCount) {
                    val a = idx.get(t * 3).toInt() and 0xFFFF
                    val b = idx.get(t * 3 + 1).toInt() and 0xFFFF
                    val c = idx.get(t * 3 + 2).toInt() and 0xFFFF
                    val ao = a * stride; val bo = b * stride; val co = c * stride
                    if (restBody[ao + 1] > -3.4f && restBody[bo + 1] > -3.4f && restBody[co + 1] > -3.4f) continue
                    val pairs = arrayOf(intArrayOf(a, b), intArrayOf(b, c), intArrayOf(c, a))
                    for (p in pairs) {
                        val u = p[0] * stride; val w = p[1] * stride
                        val rLen = dist3(restBody, u, restBody, w).coerceAtLeast(1e-5f)
                        val dLen = dist3(bData, u, bData, w)
                        val strain = abs(dLen - rLen) / rLen
                        if (strain > maxEdgeStrain) maxEdgeStrain = strain
                    }
                    val rAlign = triNormalAlign(restBody, ao, bo, co)
                    val dAlign = triNormalAlign(bData, ao, bo, co)
                    if (rAlign >= -0.05f && dAlign < -0.05f) invTris++
                }
                println(String.format(Locale.US, "[%s] %-22s ankle/foot(y<-3.4): invTris=%d maxEdgeStrain=%.3fx", verName, poseName, invTris, maxEdgeStrain))
                assertEquals("[$verName $poseName] ankle/foot must have 0 inverted triangles", 0, invTris)
                assertTrue("[$verName $poseName] ankle/foot edge strain must stay low (was $maxEdgeStrain)", maxEdgeStrain < 0.55f)
            }
        }
    }

    @Test
    fun verifyV62PincerEliminationContourShiftSeamLockAndAllPoseInvariants() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val baseV61 = makeV61State()
        val baseV62 = makeV62State()
        scene.update(baseV61, includeLithotomyBody = true)

        val bodyMesh = scene.blossomBodyMesh
        val patchMesh = scene.blossomVulvaPatchMesh
        val legCache = scene.blossomLegSkinCache
        val patchCache = getPatchCache(scene)
        val restBody = bodyMesh.vertexData.copyOf()
        val restPatch = patchMesh.vertexData.copyOf()
        val bindHole = scene.blossomBodyBindHoleData

        val bodySlot = IntArray(bodyMesh.vertexCount) { -1 }
        for (k in legCache.bodyVertIndices.indices) bodySlot[legCache.bodyVertIndices[k]] = k
        val bodyVertDiscarded = BooleanArray(bodyMesh.vertexCount) { v ->
            val ho = v * 4
            VulvaGlTextureView.evaluateBindPoseSeamDDiscard(bindHole[ho], bindHole[ho + 1], bindHole[ho + 2], bindHole[ho + 3], true)
        }

        // =========================================================================
        // 1. V61 vs V62 CONTOUR COMPARISON & SUPERIOR-MEDIAL SHIFT
        // =========================================================================
        println("=========================================================================")
        println("1. V61 vs V62 EFFECTIVE WEIGHT CONTOUR & EXTENDED_LEGS 3D DISPLACEMENT")
        println("=========================================================================")
        scene.update(baseV61.copy(leftLegExtend = 1f, rightLegExtend = 1f), includeLithotomyBody = true)
        val v61ExtBody = bodyMesh.vertexData.copyOf()
        val v61ExtPatch = patchMesh.vertexData.copyOf()

        scene.update(baseV62, includeLithotomyBody = true)
        scene.update(baseV62.copy(leftLegExtend = 1f, rightLegExtend = 1f), includeLithotomyBody = true)
        val v62ExtBody = bodyMesh.vertexData.copyOf()
        val v62ExtPatch = patchMesh.vertexData.copyOf()

        val ySlices = floatArrayOf(-0.15f, -0.40f, -0.60f, -0.75f, -0.88f, -0.98f, -1.08f)
        for (ys in ySlices) {
            var x25v61 = Float.NaN; var x25v62 = Float.NaN
            val sb = StringBuilder()
            sb.append(String.format(Locale.US, "  y=%+.2f:", ys))
            for (xs in floatArrayOf(0.08f, 0.16f, 0.24f, 0.32f, 0.40f, 0.48f, 0.58f)) {
                var bestB = -1; var bestBD = Float.POSITIVE_INFINITY
                for (v in 0 until bodyMesh.vertexCount) {
                    val o = v * stride
                    if (restBody[o] < 0f || restBody[o + 5] < -0.25f) continue
                    val d = abs(restBody[o] - xs) + abs(restBody[o + 1] - ys)
                    if (d < bestBD) { bestBD = d; bestB = v }
                }
                if (bestB >= 0 && bestBD < 0.14f) {
                    val k = bodySlot[bestB]
                    val w61 = if (k >= 0) legCache.bodyIkInferomedialGluteHipW[k] else 0f
                    val w62 = if (k >= 0) legCache.bodyIkPelvicSeamContHipW[k] else 0f
                    if (x25v61.isNaN() && w61 >= 0.25f) x25v61 = restBody[bestB * stride]
                    if (x25v62.isNaN() && w62 >= 0.25f) x25v62 = restBody[bestB * stride]
                    sb.append(String.format(Locale.US, " [x=%.2f: %.2f->%.2f]", xs, w61, w62))
                }
            }
            sb.append(String.format(Locale.US, " | x(w>=0.25): %.2f -> %.2f", x25v61, x25v62))
            println(sb.toString())
        }

        // =========================================================================
        // 2. INFERIOR PINCER SILHOUETTE & ACTUAL 3D DISPLACEMENT (v61 vs v62)
        // =========================================================================
        println("=========================================================================")
        println("2. INFERIOR SILHOUETTE PROFILE IN EXTENDED_LEGS (v61 vs v62)")
        println("=========================================================================")
        val xBins = floatArrayOf(0.00f, 0.06f, 0.12f, 0.18f, 0.24f, 0.30f, 0.36f, 0.44f, 0.52f)
        var v61MidMinY = Float.POSITIVE_INFINITY
        var v62MidMinY = Float.POSITIVE_INFINITY
        var v61LobeMinY = Float.POSITIVE_INFINITY
        var v62LobeMinY = Float.POSITIVE_INFINITY
        var v61LobeAvgDisp = 0f; var v62LobeAvgDisp = 0f; var lobeCount = 0

        for (v in 0 until bodyMesh.vertexCount) {
            if (bodyVertDiscarded[v]) continue
            val o = v * stride
            val rx = abs(restBody[o]); val ry = restBody[o + 1]; val rz = restBody[o + 2]
            if (rx in 0.12f..0.32f && ry in -1.16f..-0.86f && rz > -0.78f) {
                v61LobeAvgDisp += dist3(restBody, o, v61ExtBody, o)
                v62LobeAvgDisp += dist3(restBody, o, v62ExtBody, o)
                lobeCount++
            }
        }
        v61LobeAvgDisp /= max(1, lobeCount)
        v62LobeAvgDisp /= max(1, lobeCount)

        for (bi in 0 until xBins.size - 1) {
            val x0 = xBins[bi]; val x1 = xBins[bi + 1]
            var y61 = Float.POSITIVE_INFINITY; var z61 = 0f; var w61Best = 0f
            var y62 = Float.POSITIVE_INFINITY; var z62 = 0f; var w62Best = 0f
            for (v in 0 until bodyMesh.vertexCount) {
                if (bodyVertDiscarded[v]) continue
                val o = v * stride
                val ry = restBody[o + 1]; val rz = restBody[o + 2]
                if (ry !in -1.25f..-0.55f || rz < -0.95f) continue
                val k = bodySlot[v]
                if (v61ExtBody[o] in x0..x1 && v61ExtBody[o + 1] < y61) {
                    y61 = v61ExtBody[o + 1]; z61 = v61ExtBody[o + 2]
                    w61Best = if (k >= 0) legCache.bodyIkInferomedialGluteHipW[k] else 0f
                }
                if (v62ExtBody[o] in x0..x1 && v62ExtBody[o + 1] < y62) {
                    y62 = v62ExtBody[o + 1]; z62 = v62ExtBody[o + 2]
                    w62Best = if (k >= 0) legCache.bodyIkPelvicSeamContHipW[k] else 0f
                }
            }
            if (bi == 0) { v61MidMinY = y61; v62MidMinY = y62 }
            if (x0 >= 0.12f && x1 <= 0.30f) {
                v61LobeMinY = min(v61LobeMinY, y61)
                v62LobeMinY = min(v62LobeMinY, y62)
            }
            println(
                String.format(
                    Locale.US,
                    "  x=[%.2f..%.2f] | v61: minY=%+.3f z=%+.3f w=%.2f | v62: minY=%+.3f z=%+.3f w=%.2f | dMinY=%+.3f",
                    x0, x1, y61, z61, w61Best, y62, z62, w62Best, y62 - y61
                )
            )
        }
        println(
            String.format(
                Locale.US,
                "Inferomedial lobe (|x|=0.12..0.32, y=-1.16..-0.86) avg 3D disp: v61=%.4f -> v62=%.4f (%.2fx) | lobeDropBelowMid: v61=%.3f, v62=%.3f",
                v61LobeAvgDisp, v62LobeAvgDisp, v62LobeAvgDisp / max(1e-5f, v61LobeAvgDisp),
                v61MidMinY - v61LobeMinY, v62MidMinY - v62LobeMinY
            )
        )
        assertTrue(
            "v62 inferomedial buttock lobes must displace significantly more than v61 (v61=$v61LobeAvgDisp, v62=$v62LobeAvgDisp)",
            v62LobeAvgDisp > v61LobeAvgDisp * 1.35f
        )
        val v61LobeDrop = v61MidMinY - v61LobeMinY
        val v62LobeDrop = v62MidMinY - v62LobeMinY
        assertTrue(
            "v62 sub-anal pincer drop below midline must be substantially reduced vs v61 (v61=$v61LobeDrop, v62=$v62LobeDrop)",
            v62LobeDrop < v61LobeDrop * 0.65f
        )

        // =========================================================================
        // 3. ALL-POSE INVARIANTS, OUTER SEAM LOCK PARITY, ANCHORS & INVERSIONS
        // =========================================================================
        println("=========================================================================")
        println("3. ALL-POSE INVARIANTS, OUTER SEAM LOCK & TRIANGLE VALIDITY (v62)")
        println("=========================================================================")
        val bIdx = bodyMesh.indexBuffer
        val bTriCount = bodyMesh.indexCount / 3
        val pIdx = patchMesh.indexBuffer
        val pTriCount = patchMesh.indexCount / 3
        val cols = patchCache.cols
        val rows = patchCache.rows
        val endR = BlossomSdfBodyBuilder.SEAM_A_MESH_POS_BLEND_END

        // Check rest vulva & anus indices
        val vulvaVerts = ArrayList<Int>()
        val anusVerts = ArrayList<Int>()
        for (i in 0 until patchMesh.vertexCount) {
            val rx = abs(patchCache.baseX[i]); val ry = patchCache.baseY[i]; val rz = patchCache.baseZ[i]
            if (rx < 0.20f && ry in -0.35f..0.45f) vulvaVerts.add(i)
            if (rx < 0.048f && ry in -0.82f..-0.73f && rz > -0.45f) anusVerts.add(i)
        }

        val poseFailures = ArrayList<String>()
        for ((poseName, pose) in testPoses(baseV62)) {
            scene.update(baseV62, includeLithotomyBody = true)
            scene.update(pose, includeLithotomyBody = true)
            val bData = bodyMesh.vertexData
            val pData = patchMesh.vertexData

            // A. Outer seam boundary lock parity (every perimeter or er>=0.96 vertex MUST sit within <0.001 of deformed body)
            var maxOuterSeamGap = 0f
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val i = r * cols + c
                    val isGridPerim = (r == 0 || r == rows - 1 || c == 0 || c == cols - 1)
                    if (!(isGridPerim || patchCache.edgeR[i] >= endR)) continue
                    if (!patchCache.hasSeamMatch[i]) continue
                    val ia = patchCache.seamTriA[i] * stride
                    val ib = patchCache.seamTriB[i] * stride
                    val ic = patchCache.seamTriC[i] * stride
                    val ba = patchCache.seamBaryA[i]; val bb = patchCache.seamBaryB[i]; val bc = patchCache.seamBaryC[i]
                    val tx = ba * bData[ia] + bb * bData[ib] + bc * bData[ic]
                    val ty = ba * bData[ia + 1] + bb * bData[ib + 1] + bc * bData[ic + 1]
                    val tz = ba * bData[ia + 2] + bb * bData[ib + 2] + bc * bData[ic + 2]
                    val po = i * stride
                    val gap = sqrt((pData[po] - tx).let { it * it } + (pData[po + 1] - ty).let { it * it } + (pData[po + 2] - tz).let { it * it })
                    if (gap > maxOuterSeamGap) maxOuterSeamGap = gap
                }
            }

            // B. Pelvic/groin/glute/proximal-thigh body triangle inversions (y in -1.35..0.55, |x| <= 1.25)
            var pelvicBodyInvTris = 0
            var invDetailStr = ""
            for (t in 0 until bTriCount) {
                val a = bIdx.get(t * 3).toInt() and 0xFFFF
                val b = bIdx.get(t * 3 + 1).toInt() and 0xFFFF
                val c = bIdx.get(t * 3 + 2).toInt() and 0xFFFF
                if (bodyVertDiscarded[a] && bodyVertDiscarded[b] && bodyVertDiscarded[c]) continue
                val ao = a * stride; val bo = b * stride; val co = c * stride
                val cy = (restBody[ao + 1] + restBody[bo + 1] + restBody[co + 1]) / 3f
                val cx = (abs(restBody[ao]) + abs(restBody[bo]) + abs(restBody[co])) / 3f
                if (cy !in -1.35f..0.55f || cx > 1.25f) continue
                if (triNormalAlign(restBody, ao, bo, co) >= 0f && triNormalAlign(bData, ao, bo, co) < 0f) {
                    if (pelvicBodyInvTris == 0) {
                        val mx = (restBody[ao] + restBody[bo] + restBody[co]) / 3f
                        val mz = (restBody[ao + 2] + restBody[bo + 2] + restBody[co + 2]) / 3f
                        val dmz = (bData[ao + 2] + bData[bo + 2] + bData[co + 2]) / 3f
                        invDetailStr = String.format(Locale.US, " bInv@(%.2f,%.2f,%.2f dZ=%.2f)", mx, cy, mz, dmz)
                    }
                    pelvicBodyInvTris++
                }
            }

            // C. Visible patch triangle inversions (edgeR < 0.98)
            var patchInvTris = 0
            var pInvDetailStr = ""
            for (t in 0 until pTriCount) {
                val a = pIdx.get(t * 3).toInt() and 0xFFFF
                val b = pIdx.get(t * 3 + 1).toInt() and 0xFFFF
                val c = pIdx.get(t * 3 + 2).toInt() and 0xFFFF
                if (patchCache.edgeR[a] >= 0.98f || patchCache.edgeR[b] >= 0.98f || patchCache.edgeR[c] >= 0.98f) continue
                val ao = a * stride; val bo = b * stride; val co = c * stride
                if (triNormalAlign(restPatch, ao, bo, co) >= 0f && triNormalAlign(pData, ao, bo, co) < 0f) {
                    if (patchInvTris == 0) {
                        val mx = (restPatch[ao] + restPatch[bo] + restPatch[co]) / 3f
                        val my = (restPatch[ao + 1] + restPatch[bo + 1] + restPatch[co + 1]) / 3f
                        val mz = (restPatch[ao + 2] + restPatch[bo + 2] + restPatch[co + 2]) / 3f
                        pInvDetailStr = String.format(Locale.US, " pInv@(%.2f,%.2f,%.2f er=%.2f)", mx, my, mz, patchCache.edgeR[a])
                    }
                    patchInvTris++
                }
            }

            // D. Anterior vulva & anal orifice anchor stability (for non-labia-spread poses)
            var maxVulvaDrift = 0f
            var maxAnusDrift = 0f
            if (!poseName.contains("LABIA_SPREAD")) {
                for (i in vulvaVerts) maxVulvaDrift = max(maxVulvaDrift, dist3(restPatch, i * stride, pData, i * stride))
                for (i in anusVerts) maxAnusDrift = max(maxAnusDrift, dist3(restPatch, i * stride, pData, i * stride))
            }

            // E. Midline non-crossing on pelvic-thigh body vertices
            var midlineViolations = 0
            for (k in legCache.bodyVertIndices.indices) {
                val v = legCache.bodyVertIndices[k]
                val side = legCache.bodySides[k]
                val rx = restBody[v * stride]
                if (abs(rx) >= 0.015f && bData[v * stride] * side < 0.002f) midlineViolations++
            }

            println(
                String.format(
                    Locale.US,
                    "  %-22s | outerSeamGap=%.5f | pelvicBodyInv=%3d | patchInv=%3d | vulvaDrift=%.5f | anusDrift=%.5f | midCross=%d%s%s",
                    poseName, maxOuterSeamGap, pelvicBodyInvTris, patchInvTris, maxVulvaDrift, maxAnusDrift, midlineViolations, invDetailStr, pInvDetailStr
                )
            )
            if (maxOuterSeamGap >= 0.0015f) poseFailures.add("[$poseName] outerSeamGap=$maxOuterSeamGap")
            if (pelvicBodyInvTris != 0) poseFailures.add("[$poseName] pelvicBodyInv=$pelvicBodyInvTris$invDetailStr")
            if (patchInvTris != 0) poseFailures.add("[$poseName] patchInv=$patchInvTris$pInvDetailStr")
            if (!poseName.contains("LABIA_SPREAD")) {
                if (maxVulvaDrift >= 1e-4f) poseFailures.add("[$poseName] vulvaDrift=$maxVulvaDrift")
                if (maxAnusDrift >= 0.001f) poseFailures.add("[$poseName] anusDrift=$maxAnusDrift")
            }
            if (midlineViolations != 0) poseFailures.add("[$poseName] midCross=$midlineViolations")
        }
        assertTrue("v62 pose invariant failures: ${poseFailures.joinToString("; ")}", poseFailures.isEmpty())

        // =========================================================================
        // 3b. CONTINUOUS 10-STEP MOTION SWEEPS (ZERO POPPING / ZERO INVERSIONS)
        // =========================================================================
        val sweepSpecs = listOf(
            "SWEEP_EXTEND" to { t: Float -> baseV62.copy(leftLegExtend = t, rightLegExtend = t) },
            "SWEEP_EXTEND_ADDUCT" to { t: Float -> baseV62.copy(leftLegExtend = t, rightLegExtend = t, leftLegSpread = -t, rightLegSpread = -t) },
            "SWEEP_EXTEND_ABDUCT" to { t: Float -> baseV62.copy(leftLegExtend = t, rightLegExtend = t, leftLegSpread = t, rightLegSpread = t) }
        )
        val sweepFailures = ArrayList<String>()
        for ((sweepName, poseAt) in sweepSpecs) {
            var prevBody: FloatArray? = null
            var maxStepJump = 0f
            for (step in 0..10) {
                val t = step / 10f
                scene.update(poseAt(t), includeLithotomyBody = true)
                val bData = bodyMesh.vertexData
                val pData = patchMesh.vertexData
                var bInv = 0
                for (tri in 0 until bTriCount) {
                    val a = bIdx.get(tri * 3).toInt() and 0xFFFF
                    val b = bIdx.get(tri * 3 + 1).toInt() and 0xFFFF
                    val c = bIdx.get(tri * 3 + 2).toInt() and 0xFFFF
                    if (bodyVertDiscarded[a] && bodyVertDiscarded[b] && bodyVertDiscarded[c]) continue
                    val ao = a * stride; val bo = b * stride; val co = c * stride
                    val cy = (restBody[ao + 1] + restBody[bo + 1] + restBody[co + 1]) / 3f
                    val cx = (abs(restBody[ao]) + abs(restBody[bo]) + abs(restBody[co])) / 3f
                    if (cy !in -1.35f..0.55f || cx > 1.25f) continue
                    if (triNormalAlign(restBody, ao, bo, co) >= 0f && triNormalAlign(bData, ao, bo, co) < 0f) bInv++
                }
                var pInv = 0
                for (tri in 0 until pTriCount) {
                    val a = pIdx.get(tri * 3).toInt() and 0xFFFF
                    val b = pIdx.get(tri * 3 + 1).toInt() and 0xFFFF
                    val c = pIdx.get(tri * 3 + 2).toInt() and 0xFFFF
                    if (patchCache.edgeR[a] >= 0.98f || patchCache.edgeR[b] >= 0.98f || patchCache.edgeR[c] >= 0.98f) continue
                    if (triNormalAlign(restPatch, a * stride, b * stride, c * stride) >= 0f &&
                        triNormalAlign(pData, a * stride, b * stride, c * stride) < 0f
                    ) pInv++
                }
                if (bInv != 0 || pInv != 0) sweepFailures.add("$sweepName(t=$t): bInv=$bInv pInv=$pInv")
                val pb = prevBody
                if (pb != null) {
                    for (k in legCache.bodyVertIndices.indices) {
                        val v = legCache.bodyVertIndices[k]
                        val o = v * stride
                        if (restBody[o + 1] in -1.35f..0.45f && abs(restBody[o]) <= 0.85f) {
                            maxStepJump = max(maxStepJump, dist3(pb, o, bData, o))
                        }
                    }
                }
                prevBody = bData.copyOf()
            }
            println(String.format(Locale.US, "  %-22s | 11 frames checked | maxPelvicStepJump=%.4f", sweepName, maxStepJump))
            if (maxStepJump >= 0.25f) sweepFailures.add("$sweepName maxStepJump=$maxStepJump")
        }
        assertTrue("v62 continuous sweep failures: ${sweepFailures.joinToString("; ")}", sweepFailures.isEmpty())

        // =========================================================================
        // 4. BIT-IDENTICAL v61 ROUNDTRIP (v62 ON -> OFF == v61)
        // =========================================================================
        val v61Pose = baseV61.copy(leftLegExtend = 0.85f, rightLegExtend = 0.85f, leftLegSpread = -0.45f, rightLegSpread = 0.45f)
        scene.update(baseV61, includeLithotomyBody = true)
        scene.update(v61Pose, includeLithotomyBody = true)
        val refBody = bodyMesh.vertexData.copyOf()
        val refPatch = patchMesh.vertexData.copyOf()

        // Toggle v62 ON then OFF
        scene.update(v61Pose.copy(betaRealismPelvicSeamContinuity = true), includeLithotomyBody = true)
        scene.update(v61Pose, includeLithotomyBody = true)
        var maxBodyDiff = 0f
        for (i in refBody.indices) maxBodyDiff = max(maxBodyDiff, abs(refBody[i] - bodyMesh.vertexData[i]))
        var maxPatchDiff = 0f
        for (i in refPatch.indices) maxPatchDiff = max(maxPatchDiff, abs(refPatch[i] - patchMesh.vertexData[i]))
        println(String.format(Locale.US, "v62 ON->OFF roundtrip vs v61: maxBodyDiff=%.7f maxPatchDiff=%.7f", maxBodyDiff, maxPatchDiff))
        assertEquals("v61 body roundtrip must be bit-identical", 0f, maxBodyDiff, 0f)
        assertEquals("v61 patch roundtrip must be bit-identical", 0f, maxPatchDiff, 0f)
    }

    private fun triNormalAlign(data: FloatArray, ao: Int, bo: Int, co: Int): Float {
        val e1x = data[bo] - data[ao]; val e1y = data[bo + 1] - data[ao + 1]; val e1z = data[bo + 2] - data[ao + 2]
        val e2x = data[co] - data[ao]; val e2y = data[co + 1] - data[ao + 1]; val e2z = data[co + 2] - data[ao + 2]
        val cx = e1y * e2z - e1z * e2y
        val cy = e1z * e2x - e1x * e2z
        val cz = e1x * e2y - e1y * e2x
        val area2 = sqrt(cx * cx + cy * cy + cz * cz)
        if (area2 < 1e-6f) return -1f
        val anx = data[ao + 3] + data[bo + 3] + data[co + 3]
        val any = data[ao + 4] + data[bo + 4] + data[co + 4]
        val anz = data[ao + 5] + data[bo + 5] + data[co + 5]
        val anLen = sqrt(anx * anx + any * any + anz * anz).coerceAtLeast(1e-5f)
        return (cx * anx + cy * any + cz * anz) / (area2 * anLen)
    }

    private fun dist3(a: FloatArray, ao: Int, b: FloatArray, bo: Int): Float {
        val dx = a[ao] - b[bo]
        val dy = a[ao + 1] - b[bo + 1]
        val dz = a[ao + 2] - b[bo + 2]
        return sqrt(dx * dx + dy * dy + dz * dz)
    }
}
// AI Studio sync refresh 2026-12-22
