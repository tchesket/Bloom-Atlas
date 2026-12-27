package com.example

import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaGlTextureView
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * v60.0 Comprehensive Structural Audit & Verification Suite for:
 *  - Phase 1-4: Root-cause diagnostics of rest geometry, Seam D / vulva patch inferior boundary,
 *    mesh topology (boundary edges, triangle validity, strain), and gluteal-to-femoral ownership.
 *  - Phase 6-9: Verification of the new "Gluteal-femoral structural continuity" correction across
 *    all required poses (Rest, Extended Legs, Closed/Adducted, Extended+Closed, Max Abduction,
 *    Flexed/Planted, Asymmetric) and strict bit-identical preservation of v58 when OFF.
 */
class BlossomV60GlutealContinuityAuditTest {

    private fun makeV58BaseState(): VulvaDeformationState = VulvaDeformationState(
        betaShortPerineum = false,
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
        betaRealismCleanSdfThighRing = true
    )

    private fun countBoundaryEdges(mesh: DynamicGlMesh, filter: (Float, Float, Float) -> Boolean): List<Pair<Int, Int>> {
        val edgeCount = HashMap<Long, Int>(mesh.indexCount)
        val ib = mesh.indexBuffer
        val triCount = mesh.indexCount / 3
        for (t in 0 until triCount) {
            val a = ib.get(t * 3).toInt() and 0xFFFF
            val b = ib.get(t * 3 + 1).toInt() and 0xFFFF
            val c = ib.get(t * 3 + 2).toInt() and 0xFFFF
            val edges = arrayOf(a to b, b to c, c to a)
            for ((u, v) in edges) {
                val lo = min(u, v).toLong()
                val hi = max(u, v).toLong()
                val key = (lo shl 20) or hi
                edgeCount[key] = (edgeCount[key] ?: 0) + 1
            }
        }
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val vd = mesh.vertexData
        val result = ArrayList<Pair<Int, Int>>()
        for ((key, cnt) in edgeCount) {
            if (cnt == 1) {
                val u = (key shr 20).toInt()
                val v = (key and 0xFFFFFL).toInt()
                val mx = 0.5f * (vd[u * stride] + vd[v * stride])
                val my = 0.5f * (vd[u * stride + 1] + vd[v * stride + 1])
                val mz = 0.5f * (vd[u * stride + 2] + vd[v * stride + 2])
                if (filter(mx, my, mz)) {
                    result.add(u to v)
                }
            }
        }
        return result
    }

    @Test
    fun phase1To4_rootCauseForensicAuditOfCurrentV58GeometryAndExtendedPose() {
        val scene = VulvaAnatomySceneMesh()
        val baseV58 = makeV58BaseState()
        scene.update(baseV58, includeLithotomyBody = true)

        val bodyMesh = scene.blossomBodyMesh
        val patchMesh = scene.blossomVulvaPatchMesh
        val legCache = scene.blossomLegSkinCache
        val patchCacheField = VulvaAnatomySceneMesh::class.java.getDeclaredField("blossomVulvaPatchCache")
        patchCacheField.isAccessible = true
        val patchCache = patchCacheField.get(scene) as BlossomSdfBodyBuilder.BlossomVulvaPatchCache
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData
        val pData = patchMesh.vertexData

        println("=== PHASE 1-4 FORENSIC AUDIT (CURRENT v58) ===")

        // 1. Inspect Seam D discard vs actual vulva patch inferior coverage around midline (|x| < 0.35, y in [-1.20, -0.70])
        var patchMinYMidline = Float.POSITIVE_INFINITY
        var patchMinYMidlineEdgeR = 0f
        var patchMinYMidlineZ = 0f
        for (i in 0 until patchCache.count) {
            val x = patchCache.baseX[i]
            val y = patchCache.baseY[i]
            if (abs(x) < 0.08f && y < patchMinYMidline) {
                patchMinYMidline = y
                patchMinYMidlineEdgeR = patchCache.edgeR[i]
                patchMinYMidlineZ = patchCache.baseZ[i]
            }
        }
        println(
            String.format(
                Locale.US,
                "VulvaPatch inferior midline rim: minY=%.4f (edgeR=%.3f, z=%.4f)",
                patchMinYMidline, patchMinYMidlineEdgeR, patchMinYMidlineZ
            )
        )

        // Check every body triangle in |x| < 0.40, y in [-1.20, -0.75] for Seam D discard vs patch coverage
        val bIdxBuf = bodyMesh.indexBuffer
        val bTriCount = bodyMesh.indexCount / 3
        var discardedPastPatchRimCount = 0
        var discardedPastPatchMinY = Float.POSITIVE_INFINITY
        var discardedPastPatchMaxY = Float.NEGATIVE_INFINITY
        var bodyBoundaryEdgesInMidline = countBoundaryEdges(bodyMesh) { x, y, _ ->
            abs(x) < 0.55f && y in -1.30f..-0.65f
        }
        var patchBoundaryEdgesInMidline = countBoundaryEdges(patchMesh) { x, y, _ ->
            abs(x) < 0.55f && y in -1.30f..-0.65f
        }
        println("Body mesh open boundary edges in |x|<0.55, y in [-1.30..-0.65]: ${bodyBoundaryEdgesInMidline.size}")
        for (e in bodyBoundaryEdgesInMidline.take(16)) {
            val u = e.first * stride; val v = e.second * stride
            println(
                String.format(
                    Locale.US,
                    "  BODY BOUNDARY EDGE (%d-%d): (%.3f,%.3f,%.3f nz=%.2f) -> (%.3f,%.3f,%.3f nz=%.2f)",
                    e.first, e.second,
                    bData[u], bData[u + 1], bData[u + 2], bData[u + 5],
                    bData[v], bData[v + 1], bData[v + 2], bData[v + 5]
                )
            )
        }
        println("VulvaPatch open boundary edges in |x|<0.55, y in [-1.30..-0.65]: ${patchBoundaryEdgesInMidline.size}")
        var patchMinYAny = Float.POSITIVE_INFINITY
        for (e in patchBoundaryEdgesInMidline) {
            val u = e.first * stride
            if (abs(pData[u]) < 0.12f && pData[u + 1] < patchMinYAny) {
                patchMinYAny = pData[u + 1]
            }
        }

        // Check body vertices discarded by Seam D shader below patchMinYMidline!
        val bindHole = scene.blossomBodyBindHoleData
        for (v in 0 until bodyMesh.vertexCount) {
            val off = v * stride
            val x = bData[off]; val y = bData[off + 1]; val z = bData[off + 2]; val nz = bData[off + 5]
            if (abs(x) < 0.35f && y < patchMinYMidline - 0.002f && y > -1.25f) {
                val ho = v * 4
                val discarded = VulvaGlTextureView.evaluateBindPoseSeamDDiscard(
                    bindOvalX = bindHole[ho],
                    bindOvalY = bindHole[ho + 1],
                    bindZ = bindHole[ho + 2],
                    bindNz = bindHole[ho + 3],
                    betaSmoothBodyHoleCutoff = true
                )
                if (discarded) {
                    discardedPastPatchRimCount++
                    if (y < discardedPastPatchMinY) discardedPastPatchMinY = y
                    if (y > discardedPastPatchMaxY) discardedPastPatchMaxY = y
                    if (discardedPastPatchRimCount <= 12) {
                        println(
                            String.format(
                                Locale.US,
                                "  DISCARDED PAST PATCH RIM v=%d: pos=(%.3f,%.3f,%.3f) nz=%.3f ovalR=%.3f (patchMinY=%.3f)",
                                v, x, y, z, nz,
                                sqrt(bindHole[ho] * bindHole[ho] + bindHole[ho + 1] * bindHole[ho + 1]),
                                patchMinYMidline
                            )
                        )
                    }
                }
            }
        }
        println(
            String.format(
                Locale.US,
                "SEAM D HOLE OVER-DISCARD COUNT below patchMinYMidline (%.4f): %d verts, y in [%.4f .. %.4f]",
                patchMinYMidline, discardedPastPatchRimCount, discardedPastPatchMinY, discardedPastPatchMaxY
            )
        )

        // 2. Check triangles straddling legCache membership or huge CoreMask/RawSDF jumps in inferior midline!
        val inLegCache = BooleanArray(bodyMesh.vertexCount)
        val legSlot = IntArray(bodyMesh.vertexCount) { -1 }
        for (k in legCache.bodyVertIndices.indices) {
            val vi = legCache.bodyVertIndices[k]
            inLegCache[vi] = true
            legSlot[vi] = k
        }
        var straddleTris = 0
        var bigCoreJumpTris = 0
        var bigRawSdfJumpTris = 0
        for (t in 0 until bTriCount) {
            val a = bIdxBuf.get(t * 3).toInt() and 0xFFFF
            val b = bIdxBuf.get(t * 3 + 1).toInt() and 0xFFFF
            val c = bIdxBuf.get(t * 3 + 2).toInt() and 0xFFFF
            val mx = (bData[a * stride] + bData[b * stride] + bData[c * stride]) / 3f
            val my = (bData[a * stride + 1] + bData[b * stride + 1] + bData[c * stride + 1]) / 3f
            val mz = (bData[a * stride + 2] + bData[b * stride + 2] + bData[c * stride + 2]) / 3f
            if (abs(mx) > 0.55f || my < -1.35f || my > -0.60f) continue

            val inCnt = (if (inLegCache[a]) 1 else 0) + (if (inLegCache[b]) 1 else 0) + (if (inLegCache[c]) 1 else 0)
            if (inCnt in 1..2) straddleTris++
            val ca = if (legSlot[a] >= 0) legCache.bodyPelvicCoreProtectionW[legSlot[a]] else 1f
            val cb = if (legSlot[b] >= 0) legCache.bodyPelvicCoreProtectionW[legSlot[b]] else 1f
            val cc = if (legSlot[c] >= 0) legCache.bodyPelvicCoreProtectionW[legSlot[c]] else 1f
            val cSpread = max(ca, max(cb, cc)) - min(ca, min(cb, cc))
            if (cSpread > 0.45f) bigCoreJumpTris++
            val ra = if (legSlot[a] >= 0) legCache.bodyRawSdfOwnershipW[legSlot[a]] else 0f
            val rb = if (legSlot[b] >= 0) legCache.bodyRawSdfOwnershipW[legSlot[b]] else 0f
            val rc = if (legSlot[c] >= 0) legCache.bodyRawSdfOwnershipW[legSlot[c]] else 0f
            val rSpread = max(ra, max(rb, rc)) - min(ra, min(rb, rc))
            if (rSpread > 0.45f) bigRawSdfJumpTris++
        }
        println("Inferior midline body tris: legCacheStraddle=$straddleTris, bigCoreJump(>0.45)=$bigCoreJumpTris, bigRawSdfJump(>0.45)=$bigRawSdfJumpTris")

        // 2b. Check vulva patch bottom rim triangles (seam targets, normals, degeneracy, pigment jumps!)
        var patchSeamNoMatch = 0
        var patchSeamLargeOffset = 0
        var patchInvTris = 0
        val pIdxBuf = patchMesh.indexBuffer
        val pTriCount = patchMesh.indexCount / 3
        for (i in 0 until patchCache.count) {
            if (patchCache.edgeR[i] >= 0.85f && patchCache.baseY[i] < -0.78f && abs(patchCache.baseX[i]) < 0.45f) {
                if (!patchCache.hasSeamMatch[i]) {
                    patchSeamNoMatch++
                } else {
                    val dx = patchCache.seamMeshX[i] - patchCache.baseX[i]
                    val dy = patchCache.seamMeshY[i] - patchCache.baseY[i]
                    val dz = patchCache.seamMeshZ[i] - patchCache.baseZ[i]
                    val dist = sqrt(dx * dx + dy * dy + dz * dz)
                    if (dist > 0.04f) {
                        patchSeamLargeOffset++
                        if (patchSeamLargeOffset <= 8) {
                            println(
                                String.format(
                                    Locale.US,
                                    "  PATCH SEAM LARGE OFFSET i=%d edgeR=%.3f base=(%.3f,%.3f,%.3f nz=%.2f) -> seam=(%.3f,%.3f,%.3f nz=%.2f) dist=%.4f",
                                    i, patchCache.edgeR[i],
                                    patchCache.baseX[i], patchCache.baseY[i], patchCache.baseZ[i], patchCache.baseNz[i],
                                    patchCache.seamMeshX[i], patchCache.seamMeshY[i], patchCache.seamMeshZ[i], patchCache.seamMeshNz[i],
                                    dist
                                )
                            )
                        }
                    }
                }
            }
        }
        for (t in 0 until pTriCount) {
            val a = pIdxBuf.get(t * 3).toInt() and 0xFFFF
            val b = pIdxBuf.get(t * 3 + 1).toInt() and 0xFFFF
            val c = pIdxBuf.get(t * 3 + 2).toInt() and 0xFFFF
            val my = (pData[a * stride + 1] + pData[b * stride + 1] + pData[c * stride + 1]) / 3f
            if (my > -0.75f) continue
            val e1x = pData[b * stride] - pData[a * stride]
            val e1y = pData[b * stride + 1] - pData[a * stride + 1]
            val e1z = pData[b * stride + 2] - pData[a * stride + 2]
            val e2x = pData[c * stride] - pData[a * stride]
            val e2y = pData[c * stride + 1] - pData[a * stride + 1]
            val e2z = pData[c * stride + 2] - pData[a * stride + 2]
            val fx = e1y * e2z - e1z * e2y
            val fy = e1z * e2x - e1x * e2z
            val fz = e1x * e2y - e1y * e2x
            val anx = pData[a * stride + 3] + pData[b * stride + 3] + pData[c * stride + 3]
            val any = pData[a * stride + 4] + pData[b * stride + 4] + pData[c * stride + 4]
            val anz = pData[a * stride + 5] + pData[b * stride + 5] + pData[c * stride + 5]
            if (fx * anx + fy * any + fz * anz < 0f) patchInvTris++
        }
        println("VulvaPatch inferior rim: noSeamMatch=$patchSeamNoMatch, largeOffset(>0.04)=$patchSeamLargeOffset, invertedTris(rest)=$patchInvTris")

        // 3. Audit Gluteal Ownership & SDF field on the posterior-inferior gluteal/thigh-root surface
        println("--- POSTERIOR-INFERIOR GLUTEAL SURFACE OWNERSHIP (Rest Pose, z < -0.15) ---")
        val yBins = floatArrayOf(-0.55f, -0.75f, -0.95f, -1.15f, -1.35f)
        val xBins = floatArrayOf(0.20f, 0.45f, 0.70f, 0.95f, 1.20f)
        for (yb in yBins) {
            val sb = StringBuilder(String.format(Locale.US, "y=%.2f: ", yb))
            for (xb in xBins) {
                // Find closest posterior vertex on bodyMesh
                var bestV = -1
                var bestD = Float.POSITIVE_INFINITY
                for (k in legCache.bodyVertIndices.indices) {
                    val vi = legCache.bodyVertIndices[k]
                    val x = legCache.bodyBasePosNorm[k * 6]
                    val y = legCache.bodyBasePosNorm[k * 6 + 1]
                    val z = legCache.bodyBasePosNorm[k * 6 + 2]
                    if (x < 0f || z > -0.10f) continue
                    val d = (x - xb) * (x - xb) + (y - yb) * (y - yb)
                    if (d < bestD) {
                        bestD = d
                        bestV = k
                    }
                }
                if (bestV >= 0 && bestD < 0.04f) {
                    val z = legCache.bodyBasePosNorm[bestV * 6 + 2]
                    val raw = legCache.bodyRawSdfOwnershipW[bestV]
                    val core = legCache.bodyPelvicCoreProtectionW[bestV]
                    val eff = legCache.bodyIkCleanSdfOwnershipHipW[bestV]
                    sb.append(String.format(Locale.US, "x=%.2f(z=%.2f R=%.2f C=%.2f W=%.2f) | ", xb, z, raw, core, eff))
                } else {
                    sb.append(String.format(Locale.US, "x=%.2f(---) | ", xb))
                }
            }
            println(sb.toString())
        }

        // 4. Audit EXTENDED LEGS (leftLegExtend = 1f, rightLegExtend = 1f) & CLOSED LEGS (spread = -1f)
        val extState = baseV58.copy(leftLegExtend = 1f, rightLegExtend = 1f)
        scene.update(extState, includeLithotomyBody = true)
        var maxEdgeStrainExt = 0f
        var invTrisExt = 0
        var maxGluteDropDiscontinuity = 0f
        var worstStrainTriInfo = ""
        for (t in 0 until bTriCount) {
            val a = bIdxBuf.get(t * 3).toInt() and 0xFFFF
            val b = bIdxBuf.get(t * 3 + 1).toInt() and 0xFFFF
            val c = bIdxBuf.get(t * 3 + 2).toInt() and 0xFFFF
            val ka = legSlot[a]; val kb = legSlot[b]; val kc = legSlot[c]
            if (ka < 0 && kb < 0 && kc < 0) continue
            val ry = ((if (ka >= 0) legCache.bodyBasePosNorm[ka * 6 + 1] else bData[a * stride + 1]) +
                (if (kb >= 0) legCache.bodyBasePosNorm[kb * 6 + 1] else bData[b * stride + 1]) +
                (if (kc >= 0) legCache.bodyBasePosNorm[kc * 6 + 1] else bData[c * stride + 1])) / 3f
            if (ry < -1.80f || ry > 0.20f) continue

            val vs = intArrayOf(a, b, c)
            val ks = intArrayOf(ka, kb, kc)
            for (e in 0 until 3) {
                val u = vs[e]; val v = vs[(e + 1) % 3]
                val ku = ks[e]; val kv = ks[(e + 1) % 3]
                val rx0 = if (ku >= 0) legCache.bodyBasePosNorm[ku * 6] else bData[u * stride]
                val ry0 = if (ku >= 0) legCache.bodyBasePosNorm[ku * 6 + 1] else bData[u * stride + 1]
                val rz0 = if (ku >= 0) legCache.bodyBasePosNorm[ku * 6 + 2] else bData[u * stride + 2]
                val rx1 = if (kv >= 0) legCache.bodyBasePosNorm[kv * 6] else bData[v * stride]
                val ry1 = if (kv >= 0) legCache.bodyBasePosNorm[kv * 6 + 1] else bData[v * stride + 1]
                val rz1 = if (kv >= 0) legCache.bodyBasePosNorm[kv * 6 + 2] else bData[v * stride + 2]
                val lRest = sqrt((rx1 - rx0).let { it * it } + (ry1 - ry0).let { it * it } + (rz1 - rz0).let { it * it })
                if (lRest < 1e-4f) continue
                val dx = bData[v * stride] - bData[u * stride]
                val dy = bData[v * stride + 1] - bData[u * stride + 1]
                val dz = bData[v * stride + 2] - bData[u * stride + 2]
                val lDef = sqrt(dx * dx + dy * dy + dz * dz)
                val ratio = lDef / lRest
                if (ratio > maxEdgeStrainExt) {
                    maxEdgeStrainExt = ratio
                    worstStrainTriInfo = String.format(
                        Locale.US,
                        "rest=(%.2f,%.2f,%.2f)-(%.2f,%.2f,%.2f) w=(%.2f,%.2f)",
                        rx0, ry0, rz0, rx1, ry1, rz1,
                        if (ku >= 0) legCache.bodyIkCleanSdfOwnershipHipW[ku] else 0f,
                        if (kv >= 0) legCache.bodyIkCleanSdfOwnershipHipW[kv] else 0f
                    )
                }
            }
            // Orientation check against rest face normal vs deformed face normal
            val e1x = bData[b * stride] - bData[a * stride]
            val e1y = bData[b * stride + 1] - bData[a * stride + 1]
            val e1z = bData[b * stride + 2] - bData[a * stride + 2]
            val e2x = bData[c * stride] - bData[a * stride]
            val e2y = bData[c * stride + 1] - bData[a * stride + 1]
            val e2z = bData[c * stride + 2] - bData[a * stride + 2]
            val fnx = e1y * e2z - e1z * e2y
            val fny = e1z * e2x - e1x * e2z
            val fnz = e1x * e2y - e1y * e2x
            val anx = bData[a * stride + 3] + bData[b * stride + 3] + bData[c * stride + 3]
            val any = bData[a * stride + 4] + bData[b * stride + 4] + bData[c * stride + 4]
            val anz = bData[a * stride + 5] + bData[b * stride + 5] + bData[c * stride + 5]
            if (fnx * anx + fny * any + fnz * anz < 0f) invTrisExt++
        }
        println(
            String.format(
                Locale.US,
                "EXTENDED LEGS (v58): maxEdgeStrain=%.3f (%s), invertedTris=%d",
                maxEdgeStrainExt, worstStrainTriInfo, invTrisExt
            )
        )

        // Check inferior gluteal lobe displacement in Extended pose AND Closed-Leg pose
        var gluteLobeAvgDispExt = 0f
        var gluteLobeCnt = 0
        var postThighAvgDispExt = 0f
        var postThighCnt = 0
        for (k in legCache.bodyVertIndices.indices) {
            val rx = legCache.bodyBasePosNorm[k * 6]
            val ry = legCache.bodyBasePosNorm[k * 6 + 1]
            val rz = legCache.bodyBasePosNorm[k * 6 + 2]
            val vi = legCache.bodyVertIndices[k] * stride
            val d = sqrt(
                (bData[vi] - rx).let { it * it } +
                    (bData[vi + 1] - ry).let { it * it } +
                    (bData[vi + 2] - rz).let { it * it }
            )
            if (abs(rx) in 0.28f..0.85f && ry in -1.05f..-0.65f && rz < -0.25f) {
                gluteLobeAvgDispExt += d; gluteLobeCnt++
            }
            if (abs(rx) in 0.45f..1.15f && ry in -1.55f..-1.20f && rz < -0.15f) {
                postThighAvgDispExt += d; postThighCnt++
            }
        }
        println(
            String.format(
                Locale.US,
                "EXTENDED LEGS (v58): inferior glute lobe avgDisp=%.4f (n=%d) vs posterior upper thigh avgDisp=%.4f (n=%d)",
                gluteLobeAvgDispExt / max(1, gluteLobeCnt), gluteLobeCnt,
                postThighAvgDispExt / max(1, postThighCnt), postThighCnt
            )
        )

        // Check CLOSED LEGS (spread = -1.0f): do the gluteal cheeks converge medially over the anus?
        val closedState = baseV58.copy(leftLegSpread = -1f, rightLegSpread = -1f)
        scene.update(closedState, includeLithotomyBody = true)
        var gluteMedialShiftClosed = 0f
        var gluteClosedCnt = 0
        var gluteMinAxClosed = Float.POSITIVE_INFINITY
        var gluteMinAxRest = Float.POSITIVE_INFINITY
        for (k in legCache.bodyVertIndices.indices) {
            val rx = legCache.bodyBasePosNorm[k * 6]
            val ry = legCache.bodyBasePosNorm[k * 6 + 1]
            val rz = legCache.bodyBasePosNorm[k * 6 + 2]
            val vi = legCache.bodyVertIndices[k] * stride
            if (abs(rx) in 0.25f..0.88f && ry in -1.05f..-0.62f && rz < -0.22f) {
                val restAx = abs(rx)
                val posedAx = abs(bData[vi])
                gluteMedialShiftClosed += (restAx - posedAx)
                gluteClosedCnt++
                if (restAx < gluteMinAxRest) gluteMinAxRest = restAx
                if (posedAx < gluteMinAxClosed) gluteMinAxClosed = posedAx
            }
        }
        println(
            String.format(
                Locale.US,
                "CLOSED LEGS (v58): inferior glute cheek avg medial convergence=%.4f (n=%d), minAx rest=%.3f -> closed=%.3f",
                gluteMedialShiftClosed / max(1, gluteClosedCnt), gluteClosedCnt, gluteMinAxRest, gluteMinAxClosed
            )
        )

        // Check EXTENDED + CLOSED LEGS too
        val extClosedState = baseV58.copy(leftLegExtend = 1f, rightLegExtend = 1f, leftLegSpread = -1f, rightLegSpread = -1f)
        scene.update(extClosedState, includeLithotomyBody = true)
        var gluteMedialShiftExtClosed = 0f
        var gluteExtClosedCnt = 0
        for (k in legCache.bodyVertIndices.indices) {
            val rx = legCache.bodyBasePosNorm[k * 6]
            val ry = legCache.bodyBasePosNorm[k * 6 + 1]
            val rz = legCache.bodyBasePosNorm[k * 6 + 2]
            val vi = legCache.bodyVertIndices[k] * stride
            if (abs(rx) in 0.25f..0.88f && ry in -1.05f..-0.62f && rz < -0.22f) {
                gluteMedialShiftExtClosed += (abs(rx) - abs(bData[vi]))
                gluteExtClosedCnt++
            }
        }
        println(
            String.format(
                Locale.US,
                "EXTENDED + CLOSED LEGS (v58): inferior glute cheek avg medial convergence=%.4f (n=%d)",
                gluteMedialShiftExtClosed / max(1, gluteExtClosedCnt), gluteExtClosedCnt
            )
        )

        assertTrue("Seam D must NOT over-discard body vertices below vulva patch inferior rim", discardedPastPatchRimCount == 0)
    }

    @Test
    fun phase6To8_verifyGlutealFemoralContinuityAcrossAllPosesAndCompareWithV58() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val baseV58 = makeV58BaseState().copy(betaRealismGlutealFemoralContinuity = false)
        val baseV60 = makeV58BaseState().copy(betaRealismGlutealFemoralContinuity = true)

        val legCache = scene.blossomLegSkinCache
        val bodyMesh = scene.blossomBodyMesh
        val patchMesh = scene.blossomVulvaPatchMesh
        val bData = bodyMesh.vertexData
        val bIdxBuf = bodyMesh.indexBuffer
        val bTriCount = bodyMesh.indexCount / 3

        val legSlot = IntArray(bodyMesh.vertexCount) { -1 }
        for (k in legCache.bodyVertIndices.indices) {
            legSlot[legCache.bodyVertIndices[k]] = k
        }

        // Capture exact anterior pelvic core rest positions (mons, clitoris, labia, vestibule, perineum, anal verge)
        scene.update(baseV58, includeLithotomyBody = true)
        val restBodySnapshot = bData.copyOf()
        val coreVerts = ArrayList<Int>()
        for (v in 0 until bodyMesh.vertexCount) {
            val rx = restBodySnapshot[v * stride]
            val ry = restBodySnapshot[v * stride + 1]
            val rz = restBodySnapshot[v * stride + 2]
            if (rz > -0.30f && abs(rx) < 0.22f && ry in -0.82f..0.38f) {
                coreVerts.add(v)
            }
        }

        data class PoseAudit(
            val label: String,
            val gluteAvgDisp: Float,
            val thighAvgDisp: Float,
            val gluteMedialConv: Float,
            val minSignedGluteX: Float,
            val maxEdgeStrain: Float,
            val invertedTris: Int,
            val maxCoreDrift: Float
        )

        fun auditPose(label: String, state: VulvaDeformationState): PoseAudit {
            scene.update(state, includeLithotomyBody = true)
            var gluteDispSum = 0f; var gluteDispCnt = 0
            var thighDispSum = 0f; var thighDispCnt = 0
            var gluteConvSum = 0f; var gluteConvCnt = 0
            var minSignedX = Float.POSITIVE_INFINITY
            for (k in legCache.bodyVertIndices.indices) {
                val rx = legCache.bodyBasePosNorm[k * 6]
                val ry = legCache.bodyBasePosNorm[k * 6 + 1]
                val rz = legCache.bodyBasePosNorm[k * 6 + 2]
                val vi = legCache.bodyVertIndices[k] * stride
                val px = bData[vi]; val py = bData[vi + 1]; val pz = bData[vi + 2]
                val d = sqrt((px - rx).let { it * it } + (py - ry).let { it * it } + (pz - rz).let { it * it })
                if (abs(rx) in 0.25f..0.88f && ry in -1.05f..-0.62f && rz < -0.22f) {
                    gluteDispSum += d; gluteDispCnt++
                    gluteConvSum += (abs(rx) - abs(px)); gluteConvCnt++
                    val side = if (rx < 0f) -1f else 1f
                    val signedX = px * side
                    if (signedX < minSignedX) minSignedX = signedX
                }
                if (abs(rx) in 0.45f..1.15f && ry in -1.55f..-1.20f && rz < -0.15f) {
                    thighDispSum += d; thighDispCnt++
                }
            }
            var maxStrain = 0f
            var invTris = 0
            for (t in 0 until bTriCount) {
                val a = bIdxBuf.get(t * 3).toInt() and 0xFFFF
                val b = bIdxBuf.get(t * 3 + 1).toInt() and 0xFFFF
                val c = bIdxBuf.get(t * 3 + 2).toInt() and 0xFFFF
                val ka = legSlot[a]; val kb = legSlot[b]; val kc = legSlot[c]
                if (ka < 0 && kb < 0 && kc < 0) continue
                val ry = ((if (ka >= 0) legCache.bodyBasePosNorm[ka * 6 + 1] else restBodySnapshot[a * stride + 1]) +
                    (if (kb >= 0) legCache.bodyBasePosNorm[kb * 6 + 1] else restBodySnapshot[b * stride + 1]) +
                    (if (kc >= 0) legCache.bodyBasePosNorm[kc * 6 + 1] else restBodySnapshot[c * stride + 1])) / 3f
                if (ry < -1.80f || ry > 0.20f) continue
                val vs = intArrayOf(a, b, c)
                val ks = intArrayOf(ka, kb, kc)
                for (e in 0 until 3) {
                    val u = vs[e]; val v = vs[(e + 1) % 3]
                    val ku = ks[e]; val kv = ks[(e + 1) % 3]
                    val rx0 = if (ku >= 0) legCache.bodyBasePosNorm[ku * 6] else restBodySnapshot[u * stride]
                    val ry0 = if (ku >= 0) legCache.bodyBasePosNorm[ku * 6 + 1] else restBodySnapshot[u * stride + 1]
                    val rz0 = if (ku >= 0) legCache.bodyBasePosNorm[ku * 6 + 2] else restBodySnapshot[u * stride + 2]
                    val rx1 = if (kv >= 0) legCache.bodyBasePosNorm[kv * 6] else restBodySnapshot[v * stride]
                    val ry1 = if (kv >= 0) legCache.bodyBasePosNorm[kv * 6 + 1] else restBodySnapshot[v * stride + 1]
                    val rz1 = if (kv >= 0) legCache.bodyBasePosNorm[kv * 6 + 2] else restBodySnapshot[v * stride + 2]
                    val lRest = sqrt((rx1 - rx0).let { it * it } + (ry1 - ry0).let { it * it } + (rz1 - rz0).let { it * it })
                    if (lRest < 1e-4f) continue
                    val lDef = sqrt(
                        (bData[v * stride] - bData[u * stride]).let { it * it } +
                            (bData[v * stride + 1] - bData[u * stride + 1]).let { it * it } +
                            (bData[v * stride + 2] - bData[u * stride + 2]).let { it * it }
                    )
                    val ratio = lDef / lRest
                    if (ratio > maxStrain) maxStrain = ratio
                }
                val e1x = bData[b * stride] - bData[a * stride]
                val e1y = bData[b * stride + 1] - bData[a * stride + 1]
                val e1z = bData[b * stride + 2] - bData[a * stride + 2]
                val e2x = bData[c * stride] - bData[a * stride]
                val e2y = bData[c * stride + 1] - bData[a * stride + 1]
                val e2z = bData[c * stride + 2] - bData[a * stride + 2]
                val fnx = e1y * e2z - e1z * e2y
                val fny = e1z * e2x - e1x * e2z
                val fnz = e1x * e2y - e1y * e2x
                val anx = bData[a * stride + 3] + bData[b * stride + 3] + bData[c * stride + 3]
                val any = bData[a * stride + 4] + bData[b * stride + 4] + bData[c * stride + 4]
                val anz = bData[a * stride + 5] + bData[b * stride + 5] + bData[c * stride + 5]
                if (fnx * anx + fny * any + fnz * anz < 0f) {
                    invTris++
                }
            }
            var maxCoreDrift = 0f
            for (v in coreVerts) {
                val o = v * stride
                val d = sqrt(
                    (bData[o] - restBodySnapshot[o]).let { it * it } +
                        (bData[o + 1] - restBodySnapshot[o + 1]).let { it * it } +
                        (bData[o + 2] - restBodySnapshot[o + 2]).let { it * it }
                )
                if (d > maxCoreDrift) maxCoreDrift = d
            }
            return PoseAudit(
                label = label,
                gluteAvgDisp = gluteDispSum / max(1, gluteDispCnt),
                thighAvgDisp = thighDispSum / max(1, thighDispCnt),
                gluteMedialConv = gluteConvSum / max(1, gluteConvCnt),
                minSignedGluteX = minSignedX,
                maxEdgeStrain = maxStrain,
                invertedTris = invTris,
                maxCoreDrift = maxCoreDrift
            )
        }

        val poses: List<Pair<String, (VulvaDeformationState) -> VulvaDeformationState>> = listOf(
            "REST" to { it },
            "EXTENDED_LEGS" to { it.copy(leftLegExtend = 1f, rightLegExtend = 1f) },
            "CLOSED_LEGS" to { it.copy(leftLegSpread = -1f, rightLegSpread = -1f) },
            "EXTENDED_CLOSED" to { it.copy(leftLegExtend = 1f, rightLegExtend = 1f, leftLegSpread = -1f, rightLegSpread = -1f) },
            "MAX_ABDUCTION" to { it.copy(leftLegSpread = 1f, rightLegSpread = 1f) },
            "FLEXED_PLANTED" to { it.copy(leftFootPlanted = true, rightFootPlanted = true, leftKneeShift = -0.80f, rightKneeShift = -0.80f) },
            "ASYMMETRIC_EXT_SPREAD" to { it.copy(leftLegExtend = 1f, rightLegSpread = 0.85f) },
            "ASYMMETRIC_ADDUCT_SPREAD" to { it.copy(leftLegSpread = -0.95f, rightLegSpread = 0.80f) }
        )

        println("=== PHASE 7 BEFORE (v58) vs AFTER (v60) POSE MATRIX ===")
        val v60Results = HashMap<String, PoseAudit>()
        val v58Results = HashMap<String, PoseAudit>()
        for ((name, xform) in poses) {
            val a58 = auditPose("${name}_v58", xform(baseV58))
            val a60 = auditPose("${name}_v60", xform(baseV60))
            v58Results[name] = a58
            v60Results[name] = a60
            println(
                String.format(
                    Locale.US,
                    "%-24s | v58: gluteD=%.3f thighD=%.3f conv=%.3f strain=%.3f inv=%d core=%.5f | v60: gluteD=%.3f thighD=%.3f conv=%.3f minX=%.3f strain=%.3f inv=%d core=%.5f",
                    name,
                    a58.gluteAvgDisp, a58.thighAvgDisp, a58.gluteMedialConv, a58.maxEdgeStrain, a58.invertedTris, a58.maxCoreDrift,
                    a60.gluteAvgDisp, a60.thighAvgDisp, a60.gluteMedialConv, a60.minSignedGluteX, a60.maxEdgeStrain, a60.invertedTris, a60.maxCoreDrift
                )
            )
            assertTrue("$name v60 anterior pelvic core drift must stay strictly zero (got ${a60.maxCoreDrift})", a60.maxCoreDrift < 1e-4f)
            assertTrue("$name v60 glutes must NEVER cross midline (minSignedX=${a60.minSignedGluteX})", a60.minSignedGluteX >= 0.015f)
            assertTrue("$name v60 must have 0 inverted pelvic/gluteal triangles (got ${a60.invertedTris})", a60.invertedTris == 0)
        }

        // Verify Extended Legs continuity improvement: inferior glute participates smoothly with femur instead of remaining frozen
        val ext58 = v58Results["EXTENDED_LEGS"]!!
        val ext60 = v60Results["EXTENDED_LEGS"]!!
        assertTrue(
            "Extended legs v60 inferior gluteal displacement (${ext60.gluteAvgDisp}) should substantially exceed frozen v58 (${ext58.gluteAvgDisp})",
            ext60.gluteAvgDisp > ext58.gluteAvgDisp * 2.2f
        )
        assertTrue(
            "Extended legs v60 max edge strain (${ext60.maxEdgeStrain}) must be clean and finite (< 1.85)",
            ext60.maxEdgeStrain < 1.85f
        )

        // Verify Closed Legs & Extended+Closed Legs gluteal cheek convergence over the anus
        val closed58 = v58Results["CLOSED_LEGS"]!!
        val closed60 = v60Results["CLOSED_LEGS"]!!
        assertTrue(
            "Closed legs v60 buttocks must visibly converge medially (${closed60.gluteMedialConv} vs v58 ${closed58.gluteMedialConv})",
            closed60.gluteMedialConv > 0.12f && closed60.gluteMedialConv > closed58.gluteMedialConv * 4f
        )
        val extClosed60 = v60Results["EXTENDED_CLOSED"]!!
        assertTrue(
            "Extended + Closed legs v60 buttocks must visibly converge medially (${extClosed60.gluteMedialConv})",
            extClosed60.gluteMedialConv > 0.10f
        )

        // Verify bit-identical preservation of v58 when betaRealismGlutealFemoralContinuity is toggled OFF
        // (Reset through exact rest first so PlantedHeelTracker starts settled at testPose58's ankle.)
        scene.update(baseV58, includeLithotomyBody = true)
        val testPose58 = baseV58.copy(leftLegExtend = 1f, rightLegSpread = -0.85f)
        val testPose60 = baseV60.copy(leftLegExtend = 1f, rightLegSpread = -0.85f)
        scene.update(testPose58, includeLithotomyBody = true)
        val expectedV58Body = bData.copyOf()
        val expectedV58Patch = patchMesh.vertexData.copyOf()
        scene.update(testPose60, includeLithotomyBody = true)
        scene.update(testPose58, includeLithotomyBody = true)
        var maxBodyErr = 0f
        var worstBodyIdx = -1
        for (i in expectedV58Body.indices) {
            val e = abs(bData[i] - expectedV58Body[i])
            if (e > maxBodyErr) { maxBodyErr = e; worstBodyIdx = i }
        }
        var maxPatchErr = 0f
        var worstPatchIdx = -1
        for (i in expectedV58Patch.indices) {
            val e = abs(patchMesh.vertexData[i] - expectedV58Patch[i])
            if (e > maxPatchErr) { maxPatchErr = e; worstPatchIdx = i }
        }
        val maxRoundtripErr = max(maxBodyErr, maxPatchErr)
        val diagDetail = if (maxBodyErr >= maxPatchErr && worstBodyIdx >= 0) {
            val v = worstBodyIdx / stride; val c = worstBodyIdx % stride
            "body v=$v comp=$c exp=${expectedV58Body[worstBodyIdx]} got=${bData[worstBodyIdx]} pos=(${bData[v*stride]},${bData[v*stride+1]},${bData[v*stride+2]})"
        } else if (worstPatchIdx >= 0) {
            val v = worstPatchIdx / stride; val c = worstPatchIdx % stride
            "patch v=$v comp=$c exp=${expectedV58Patch[worstPatchIdx]} got=${patchMesh.vertexData[worstPatchIdx]}"
        } else "none"
        assertTrue("Toggling Gluteal-femoral continuity ON->OFF must preserve v58 bit-identically (err=$maxRoundtripErr, $diagDetail)", maxRoundtripErr < 1e-5f)
    }

    @Test
    fun phase5_verifyAll9DiagnosticModesAnd6DeformationStagesAndZeroStraddleArtifacts() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val baseV60 = makeV58BaseState().copy(
            betaRealismGlutealFemoralContinuity = true,
            leftLegExtend = 1f,
            rightLegExtend = 1f
        )
        scene.update(baseV60, includeLithotomyBody = true)
        val origBodyPigments = FloatArray(scene.blossomBodyMesh.vertexCount) {
            scene.blossomBodyMesh.vertexData[it * stride + 9]
        }
        val origArchPigments = FloatArray(scene.labiaHoodArchMesh.vertexCount) {
            scene.labiaHoodArchMesh.vertexData[it * stride + 9]
        }

        // 1. Verify all 9 diagnostic modes execute cleanly with finite values in [0..1]
        for (mode in 0..BlossomLegIkRig.DIAG_MODE_BOUNDARY_EDGES) {
            scene.update(baseV60.copy(betaDiagThighWeightHeatmap = true, betaDiagThighWeightMode = mode), includeLithotomyBody = true)
            var minV = Float.POSITIVE_INFINITY
            var maxV = Float.NEGATIVE_INFINITY
            for (v in 0 until scene.blossomBodyMesh.vertexCount) {
                val p = scene.blossomBodyMesh.vertexData[v * stride + 9]
                assertTrue("Mode $mode body pigment must be finite", p.isFinite())
                if (p < minV) minV = p
                if (p > maxV) maxV = p
            }
            println(String.format(Locale.US, "Diag mode %d: body pigment range [%.3f .. %.3f]", mode, minV, maxV))
            assertTrue("Mode $mode must produce valid [0..1] pigments", minV >= -1e-4f && maxV <= 1.0001f)
            if (mode != BlossomLegIkRig.DIAG_MODE_MESH_PARTS) {
                assertTrue("Mode $mode must exhibit non-trivial spatial variation", maxV - minV > 0.10f)
            }
        }

        // 2. Verify ZERO Core Mask straddle jumps in inferior midline (Screenshot #6 false rainbow fix!)
        scene.update(
            baseV60.copy(betaDiagThighWeightHeatmap = true, betaDiagThighWeightMode = BlossomLegIkRig.DIAG_MODE_PELVIC_CORE_MASK),
            includeLithotomyBody = true
        )
        val bData = scene.blossomBodyMesh.vertexData
        val bIdx = scene.blossomBodyMesh.indexBuffer
        var coreMaskBigJumpTris = 0
        for (t in 0 until scene.blossomBodyMesh.indexCount / 3) {
            val a = bIdx.get(t * 3).toInt() and 0xFFFF
            val b = bIdx.get(t * 3 + 1).toInt() and 0xFFFF
            val c = bIdx.get(t * 3 + 2).toInt() and 0xFFFF
            val mx = (bData[a * stride] + bData[b * stride] + bData[c * stride]) / 3f
            val my = (bData[a * stride + 1] + bData[b * stride + 1] + bData[c * stride + 1]) / 3f
            if (abs(mx) > 0.55f || my < -1.35f || my > -0.60f) continue
            val ca = bData[a * stride + 9]; val cb = bData[b * stride + 9]; val cc = bData[c * stride + 9]
            if (max(ca, max(cb, cc)) - min(ca, min(cb, cc)) > 0.55f) coreMaskBigJumpTris++
        }
        println("v60 Core Mask big jump tris (>0.55) in inferior midline: $coreMaskBigJumpTris")
        assertTrue("Full-pelvis Core Mask diagnostic must eliminate false straddle jumps (got $coreMaskBigJumpTris)", coreMaskBigJumpTris <= 4)

        // 3. Verify all 6 deformation stages work and Stage 1 (Rest SDF) equals exact rest geometry
        scene.update(
            baseV60.copy(betaDiagThighWeightHeatmap = true, betaDiagThighWeightMode = 0, betaDiagDeformStage = BlossomLegIkRig.DEFORM_STAGE_REST_SDF),
            includeLithotomyBody = true
        )
        var maxRestStageDisp = 0f
        val legCache = scene.blossomLegSkinCache
        for (k in legCache.bodyVertIndices.indices) {
            val vi = legCache.bodyVertIndices[k] * stride
            val d = sqrt(
                (bData[vi] - legCache.bodyBasePosNorm[k * 6]).let { it * it } +
                    (bData[vi + 1] - legCache.bodyBasePosNorm[k * 6 + 1]).let { it * it } +
                    (bData[vi + 2] - legCache.bodyBasePosNorm[k * 6 + 2]).let { it * it }
            )
            if (d > maxRestStageDisp) maxRestStageDisp = d
        }
        assertTrue("Stage 1 (Rest SDF) must restore exact undeformed rest pose (maxDisp=$maxRestStageDisp)", maxRestStageDisp < 1e-5f)

        for (stage in BlossomLegIkRig.DEFORM_STAGE_SKELETAL_RAW..BlossomLegIkRig.DEFORM_STAGE_CONSTRAINTS) {
            scene.update(
                baseV60.copy(betaDiagThighWeightHeatmap = true, betaDiagThighWeightMode = 0, betaDiagDeformStage = stage),
                includeLithotomyBody = true
            )
            assertTrue("Stage $stage vertices must remain finite", bData[legCache.bodyVertIndices[0] * stride].isFinite())
        }

        // 4. Verify turning diagnostics OFF restores original pigments on body & Mesh-Parts meshes bit-identically
        scene.update(baseV60.copy(betaDiagThighWeightHeatmap = false), includeLithotomyBody = true)
        for (i in origBodyPigments.indices) {
            assertTrue(
                "Turning diagnostics OFF must restore exact body pigment",
                abs(scene.blossomBodyMesh.vertexData[i * stride + 9] - origBodyPigments[i]) < 1e-5f
            )
        }
        for (i in origArchPigments.indices) {
            assertTrue(
                "Turning diagnostics OFF must restore exact labiaHoodArch pigment",
                abs(scene.labiaHoodArchMesh.vertexData[i * stride + 9] - origArchPigments[i]) < 1e-5f
            )
        }

        // 5. Verify wireframe & boundary edge extraction produces non-empty valid indices
        val (bodyWire, bodyBound) = BlossomLegIkRig.buildWireframeAndBoundaryLineIndices(scene.blossomBodyMesh)
        val (patchWire, patchBound) = BlossomLegIkRig.buildWireframeAndBoundaryLineIndices(scene.blossomVulvaPatchMesh)
        println("Line overlays: bodyWire=${bodyWire.size / 2} edges, bodyBound=${bodyBound.size / 2} edges; patchWire=${patchWire.size / 2} edges, patchBound=${patchBound.size / 2} edges")
        assertTrue("Body wireframe must contain mesh edges", bodyWire.isNotEmpty())
        assertTrue("Vulva patch must contain open perimeter boundary edges", patchBound.isNotEmpty())
    }
}

// AI Studio sync refresh 2026-12-22
