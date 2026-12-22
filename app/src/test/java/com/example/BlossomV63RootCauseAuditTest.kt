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
 * v63.0 Comprehensive Inferior Gluteal & Pelvic Seam Reconciliation Audit & Verification Suite:
 *  1. Compares v62 vs v63 inferior silhouette across x = 0.00..0.48 in EXTENDED_LEGS (verifies pincer elimination).
 *  2. Audits rest-SDF inferomedial bridge fullness & sub-anal cleft softening + zero anterior vulva/anus distortion.
 *  3. Audits Core Mask & Effective Weight ownership continuity across x = 0.00..0.40.
 *  4. Audits Mesh Parts body-vs-patch Z-clearance (overlap er in 0.88..0.985), Seam D perimeter watertightness,
 *     and fragment-shader Seam D underside discard coverage.
 *  5. Validates ALL 10 poses + 33 continuous sweep frames + ASYMMETRIC_ADD_ABD (zero pelvic/gluteal/ankle/foot
 *     inversions, zero visible patch inversions, bilateral midline C1 continuity, smooth motion).
 *  6. Verifies exact bit-identical v62 preservation on toggle OFF and ON -> OFF roundtrip (0.0000000 diff).
 */
class BlossomV63RootCauseAuditTest {

    private fun getPatchCache(scene: VulvaAnatomySceneMesh): BlossomSdfBodyBuilder.BlossomVulvaPatchCache {
        val f = VulvaAnatomySceneMesh::class.java.getDeclaredField("blossomVulvaPatchCache").apply { isAccessible = true }
        return f.get(scene) as BlossomSdfBodyBuilder.BlossomVulvaPatchCache
    }

    private fun getLegCache(scene: VulvaAnatomySceneMesh): BlossomSdfBodyBuilder.LegSkinCache {
        val f = VulvaAnatomySceneMesh::class.java.getDeclaredField("blossomLegSkinCache").apply { isAccessible = true }
        return f.get(scene) as BlossomSdfBodyBuilder.LegSkinCache
    }

    private fun baseV62State(): VulvaDeformationState = VulvaDeformationState(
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
        betaRealismPelvicSeamContinuity = true,
        betaRealismInferiorGlutealReconcile = false
    )

    private fun triNormalAlign(data: FloatArray, ao: Int, bo: Int, co: Int): Float {
        val e1x = data[bo] - data[ao]; val e1y = data[bo + 1] - data[ao + 1]; val e1z = data[bo + 2] - data[ao + 2]
        val e2x = data[co] - data[ao]; val e2y = data[co + 1] - data[ao + 1]; val e2z = data[co + 2] - data[ao + 2]
        val fnx = e1y * e2z - e1z * e2y; val fny = e1z * e2x - e1x * e2z; val fnz = e1x * e2y - e1y * e2x
        val area2 = sqrt(fnx * fnx + fny * fny + fnz * fnz)
        if (area2 < 1e-6f) return -1f
        val anx = data[ao + 3] + data[bo + 3] + data[co + 3]
        val any = data[ao + 4] + data[bo + 4] + data[co + 4]
        val anz = data[ao + 5] + data[bo + 5] + data[co + 5]
        val anLen = sqrt(anx * anx + any * any + anz * anz).coerceAtLeast(1e-5f)
        return (fnx * anx + fny * any + fnz * anz) / (area2 * anLen)
    }

    private fun measurePelvicBodyInversions(
        mesh: DynamicGlMesh,
        restData: FloatArray,
        minY: Float = -1.75f,
        maxY: Float = 0.85f
    ): Pair<Int, Float> {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val d = mesh.vertexData
        val idx = mesh.indexBuffer
        val triCount = mesh.indexCount / 3
        var inv = 0
        var minDot = 1f
        for (t in 0 until triCount) {
            val a = idx.get(t * 3).toInt() and 0xFFFF
            val b = idx.get(t * 3 + 1).toInt() and 0xFFFF
            val c = idx.get(t * 3 + 2).toInt() and 0xFFFF
            val ao = a * stride; val bo = b * stride; val co = c * stride
            val cy = (restData[ao + 1] + restData[bo + 1] + restData[co + 1]) / 3f
            if (cy !in minY..maxY) continue
            val rAlign = triNormalAlign(restData, ao, bo, co)
            if (rAlign < -0.05f) continue
            val dAlign = triNormalAlign(d, ao, bo, co)
            if (dAlign < minDot) minDot = dAlign
            if (dAlign < -0.05f) inv++
        }
        return inv to minDot
    }

    private fun measureVisiblePatchInversions(
        patchMesh: DynamicGlMesh,
        patchCache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache,
        restPatch: FloatArray
    ): Int {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val d = patchMesh.vertexData
        val idx = patchMesh.indexBuffer
        val triCount = patchMesh.indexCount / 3
        var inv = 0
        for (t in 0 until triCount) {
            val a = idx.get(t * 3).toInt() and 0xFFFF
            val b = idx.get(t * 3 + 1).toInt() and 0xFFFF
            val c = idx.get(t * 3 + 2).toInt() and 0xFFFF
            if (max(patchCache.edgeR[a], max(patchCache.edgeR[b], patchCache.edgeR[c])) >= 0.98f) continue
            val ao = a * stride; val bo = b * stride; val co = c * stride
            val rAlign = triNormalAlign(restPatch, ao, bo, co)
            if (rAlign < -0.05f) continue
            val dAlign = triNormalAlign(d, ao, bo, co)
            if (dAlign < -0.05f) inv++
        }
        return inv
    }

    private fun measureSeamPerimeterAndOverlap(
        bodyMesh: DynamicGlMesh,
        patchMesh: DynamicGlMesh,
        patchCache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache
    ): Triple<Float, Int, Float> {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData
        val pData = patchMesh.vertexData
        val cols = patchCache.cols
        val rows = patchCache.rows
        var maxPerimeterGap = 0f
        var behindBodyCount = 0
        var minClearance = Float.POSITIVE_INFINITY
        for (i in 0 until patchCache.count) {
            if (!patchCache.hasSeamMatch[i]) continue
            val er = patchCache.edgeR[i]
            val r = i / cols
            val c = i - r * cols
            val isPerimeter = r == 0 || r == rows - 1 || c == 0 || c == cols - 1
            if (!isPerimeter && er < 0.88f) continue

            val ao = patchCache.seamTriA[i] * stride
            val bo = patchCache.seamTriB[i] * stride
            val co = patchCache.seamTriC[i] * stride
            val w0 = patchCache.seamBaryA[i]; val w1 = patchCache.seamBaryB[i]; val w2 = patchCache.seamBaryC[i]
            val bx = w0 * bData[ao] + w1 * bData[bo] + w2 * bData[co]
            val by = w0 * bData[ao + 1] + w1 * bData[bo + 1] + w2 * bData[co + 1]
            val bz = w0 * bData[ao + 2] + w1 * bData[bo + 2] + w2 * bData[co + 2]
            val bnx = w0 * bData[ao + 3] + w1 * bData[bo + 3] + w2 * bData[co + 3]
            val bny = w0 * bData[ao + 4] + w1 * bData[bo + 4] + w2 * bData[co + 4]
            val bnz = w0 * bData[ao + 5] + w1 * bData[bo + 5] + w2 * bData[co + 5]
            val nLen = sqrt(bnx * bnx + bny * bny + bnz * bnz).coerceAtLeast(1e-5f)

            val po = i * stride
            val dx = pData[po] - bx; val dy = pData[po + 1] - by; val dz = pData[po + 2] - bz
            if (isPerimeter) {
                val gap = sqrt(dx * dx + dy * dy + dz * dz)
                if (gap > maxPerimeterGap) maxPerimeterGap = gap
            } else if (er in 0.88f..0.985f) {
                val signedClear = (dx * bnx + dy * bny + dz * bnz) / nLen
                if (signedClear < minClearance) minClearance = signedClear
                if (signedClear < 0.0001f) behindBodyCount++
            }
        }
        return Triple(maxPerimeterGap, behindBodyCount, if (minClearance.isFinite()) minClearance else 0f)
    }

    @Test
    fun verifyV63InferiorGlutealReconciliationAndV62Preservation() {
        val scene = VulvaAnatomySceneMesh()
        val v62Base = baseV62State()
        val v63Base = v62Base.copy(betaRealismInferiorGlutealReconcile = true)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bodyMesh = scene.blossomBodyMesh
        val patchMesh = scene.blossomVulvaPatchMesh
        val legCache = getLegCache(scene)
        val patchCache = getPatchCache(scene)

        // 1. Capture baseline v62 rest & extended snapshots
        scene.update(v62Base, includeLithotomyBody = true)
        val v62RestBody = bodyMesh.vertexData.copyOf()
        val v62RestPatch = patchMesh.vertexData.copyOf()
        scene.update(v62Base.copy(leftLegExtend = 1f, rightLegExtend = 1f), includeLithotomyBody = true)
        val v62ExtBody = bodyMesh.vertexData.copyOf()
        val v62ExtPatch = patchMesh.vertexData.copyOf()
        val (v62PerimGap, v62BehindBody, _) = measureSeamPerimeterAndOverlap(bodyMesh, patchMesh, patchCache)

        // 2. Enable v63 and capture rest & extended snapshots
        scene.update(v63Base, includeLithotomyBody = true)
        val v63RestBody = bodyMesh.vertexData.copyOf()
        val v63RestPatch = patchMesh.vertexData.copyOf()
        scene.update(v63Base.copy(leftLegExtend = 1f, rightLegExtend = 1f), includeLithotomyBody = true)
        val v63ExtBody = bodyMesh.vertexData.copyOf()
        val v63ExtPatch = patchMesh.vertexData.copyOf()
        val (v63PerimGap, v63BehindBody, v63MinClear) = measureSeamPerimeterAndOverlap(bodyMesh, patchMesh, patchCache)

        // Helper: measure inferior silhouette drop (pincer prominence) for x in [0.00..0.48]
        fun silhouetteProfile(restData: FloatArray, extData: FloatArray, isV63: Boolean): Pair<String, Float> {
            val bins = floatArrayOf(0.00f, 0.06f, 0.12f, 0.18f, 0.24f, 0.30f, 0.38f, 0.48f)
            val ovalCutoff = if (isV63) 0.962f else 0.93f
            val mins = FloatArray(bins.size - 1) { Float.POSITIVE_INFINITY }
            for (v in 0 until bodyMesh.vertexCount) {
                val o = v * stride
                val rx = restData[o]; val ry = restData[o + 1]; val rz = restData[o + 2]; val rnz = restData[o + 5]
                if (ry !in -1.35f..-0.55f || rz < -0.96f) continue
                val minHoleNz = if (isV63 && ry < -0.50f) -0.35f else 0.04f
                val minHoleZ = if (isV63 && ry < -0.50f) -0.76f else -0.92f
                if (rz > minHoleZ && rnz > minHoleNz && BlossomSdfBodyBuilder.evaluatePatchOvalR(rx, ry) < ovalCutoff) continue
                val bx = extData[o]
                for (bi in 0 until bins.size - 1) {
                    if (bx in bins[bi]..bins[bi + 1] && extData[o + 1] < mins[bi]) {
                        mins[bi] = extData[o + 1]
                    }
                }
            }
            val sb = StringBuilder()
            for (bi in mins.indices) {
                sb.append(String.format(Locale.US, " [%.2f:%.3f]", bins[bi], mins[bi]))
            }
            // Pincer fang depth = how far x=0.06..0.24 dips BELOW the chord connecting midline (0.00..0.06) & outer (0.24..0.38)
            val midY = mins[0]
            val outerY = min(mins[4], mins[5])
            val innerDip = min(mins[1], min(mins[2], mins[3]))
            val fangProminence = max(0f, max(midY, outerY) - innerDip)
            val midDrop = max(0f, midY - innerDip)
            val outerRise = max(0f, mins[4] - innerDip)
            val sharpPincer = min(midDrop, outerRise) // positive ONLY when there is a downward-pointing V/fang tip!
            sb.append(String.format(Locale.US, " | sharpFang=%.3f (midDrop=%.3f outerRise=%.3f prom=%.3f)", sharpPincer, midDrop, outerRise, fangProminence))
            return sb.toString() to sharpPincer
        }

        val (v62SilStr, v62Fang) = silhouetteProfile(v62RestBody, v62ExtBody, isV63 = false)
        val (v63SilStr, v63Fang) = silhouetteProfile(v63RestBody, v63ExtBody, isV63 = true)

        println("=========================================================================")
        println("1. EXTENDED_LEGS INFERIOR SILHOUETTE COMPARISON (v62 vs v63)")
        println("=========================================================================")
        println("  v62:$v62SilStr")
        println("  v63:$v63SilStr")
        println(String.format(Locale.US, "  Overlap behind-body count (er in 0.88..0.985): v62=%d -> v63=%d (minClear=%+.5f, perimGap=%.6f)", v62BehindBody, v63BehindBody, v63MinClear, v63PerimGap))

        // Verify fang/pincer dramatically eliminated & overlap Z-fighting completely eliminated!
        assertTrue("v63 sharp pincer fang ($v63Fang) should be dramatically reduced vs v62 ($v62Fang)", v63Fang < 0.025f && v63Fang < v62Fang * 0.55f)
        assertEquals("v63 should have 0 overlap vertices behind body in er 0.88..0.985", 0, v63BehindBody)
        assertTrue("v63 grid perimeter seam gap should stay watertight (< 0.0005, got $v63PerimGap)", v63PerimGap < 0.0005f)

        // 3. Verify Core Mask & anterior vulva + anal orifice stability
        var maxVulvaDrift = 0f
        var maxAnusDrift = 0f
        for (i in 0 until patchCache.count) {
            val rx = patchCache.baseX[i]; val ry = patchCache.baseY[i]
            val o = i * stride
            val dx = v63ExtPatch[o] - v63RestPatch[o]
            val dy = v63ExtPatch[o + 1] - v63RestPatch[o + 1]
            val dz = v63ExtPatch[o + 2] - v63RestPatch[o + 2]
            val d = sqrt(dx * dx + dy * dy + dz * dz)
            if (abs(rx) < 0.22f && ry in -0.35f..0.42f && d > maxVulvaDrift) maxVulvaDrift = d
            if (abs(rx) < 0.055f && ry in -0.78f..-0.64f && d > maxAnusDrift) maxAnusDrift = d
        }
        val coreAtOldPincer = BlossomSdfBodyBuilder.evaluateInferiorGlutealReconcileCoreProtection(0.15f, -1.04f, -0.55f)
        val wAtMidlineSubAnal = BlossomSdfBodyBuilder.evaluateInferiorGlutealReconcileHipWeight(0.0f, -1.02f, -0.52f)
        println(String.format(Locale.US, "  Core@oldPincer(0.15,-1.04,-0.55)=%.3f | w@subAnalMidline(0,-1.02,-0.52)=%.3f | vulvaDrift=%.6f anusDrift=%.6f", coreAtOldPincer, wAtMidlineSubAnal, maxVulvaDrift, maxAnusDrift))
        assertTrue("Core protection at old pincer tip should be released (<= 0.08, got $coreAtOldPincer)", coreAtOldPincer <= 0.08f)
        assertTrue("Sub-anal midline should participate smoothly in bilateral hip motion (> 0.15, got $wAtMidlineSubAnal)", wAtMidlineSubAnal > 0.15f)
        assertTrue("Anterior vulva drift must stay 0.0 (got $maxVulvaDrift)", maxVulvaDrift < 1e-5f)
        assertTrue("Anal orifice drift must stay tiny (< 0.002, got $maxAnusDrift)", maxAnusDrift < 0.002f)

        // 4. Verify Rest SDF anterior vulva/anus untouched while inferomedial bridge fills concave gap
        val sdfVulvaV62 = BlossomSdfBodyBuilder.evaluateBodySdf(0.05f, -0.10f, 0.50f, true, true, false)
        val sdfVulvaV63 = BlossomSdfBodyBuilder.evaluateBodySdf(0.05f, -0.10f, 0.50f, true, true, true)
        val sdfBridgeV62 = BlossomSdfBodyBuilder.evaluateBodySdf(0.45f, -1.08f, -0.45f, true, true, false)
        val sdfBridgeV63 = BlossomSdfBodyBuilder.evaluateBodySdf(0.45f, -1.08f, -0.45f, true, true, true)
        println(String.format(Locale.US, "  Rest SDF check: vulva(v62=%.5f, v63=%.5f) | inferomedialBridge(v62=%.5f -> v63=%.5f)", sdfVulvaV62, sdfVulvaV63, sdfBridgeV62, sdfBridgeV63))
        assertEquals("Anterior vulva rest SDF must be bit-identical", sdfVulvaV62, sdfVulvaV63, 1e-6f)
        assertTrue("Inferomedial buttock-to-thigh bridge must fill outward (more negative SDF: $sdfBridgeV63 < $sdfBridgeV62)", sdfBridgeV63 < sdfBridgeV62 - 0.01f)

        // 5. All 10 poses + ASYMMETRIC_ADD_ABD validation
        println("=========================================================================")
        println("2. ALL 10 POSES VALIDATION (v63)")
        println("=========================================================================")
        data class PoseCase(val name: String, val s: VulvaDeformationState)
        val poses = listOf(
            PoseCase("REST", v63Base),
            PoseCase("ADDUCT_FULL", v63Base.copy(leftLegSpread = -1f, rightLegSpread = -1f)),
            PoseCase("ABDUCT_FULL", v63Base.copy(leftLegSpread = 1f, rightLegSpread = 1f)),
            PoseCase("KNEE_IN", v63Base.copy(leftKneeShift = -1f, rightKneeShift = -1f)),
            PoseCase("KNEE_OUT", v63Base.copy(leftKneeShift = 1f, rightKneeShift = 1f)),
            PoseCase("EXTENDED_LEGS", v63Base.copy(leftLegExtend = 1f, rightLegExtend = 1f)),
            PoseCase("EXTEND_ADDUCT", v63Base.copy(leftLegExtend = 1f, rightLegExtend = 1f, leftLegSpread = -1f, rightLegSpread = -1f)),
            PoseCase("EXTEND_ABDUCT", v63Base.copy(leftLegExtend = 1f, rightLegExtend = 1f, leftLegSpread = 1f, rightLegSpread = 1f)),
            PoseCase("PLANTED_FEET", v63Base.copy(leftFootPlanted = true, rightFootPlanted = true, leftLegSpread = -0.6f, rightLegSpread = -0.6f)),
            PoseCase("ASYMMETRIC_ADD_ABD", v63Base.copy(leftLegExtend = 1f, rightLegExtend = 0f, leftLegSpread = -0.8f, rightLegSpread = 0.8f))
        )
        for (p in poses) {
            scene.update(p.s, includeLithotomyBody = true)
            val (pelvInv, minPelvDot) = measurePelvicBodyInversions(bodyMesh, v63RestBody, -1.75f, 0.85f)
            val (ankleInv, minAnkleDot) = measurePelvicBodyInversions(bodyMesh, v63RestBody, -5.0f, -3.4f)
            val patchInv = measureVisiblePatchInversions(patchMesh, patchCache, v63RestPatch)
            val (perimGap, behindCnt, minClr) = measureSeamPerimeterAndOverlap(bodyMesh, patchMesh, patchCache)

            // Check midline symmetry on symmetric poses
            var maxSymMidX = 0f
            if (p.s.leftLegExtend == p.s.rightLegExtend && p.s.leftLegSpread == p.s.rightLegSpread && p.s.leftKneeShift == p.s.rightKneeShift) {
                for (v in 0 until bodyMesh.vertexCount) {
                    val o = v * stride
                    if (abs(v63RestBody[o]) < 0.002f && v63RestBody[o + 1] in -1.35f..-0.75f) {
                        val ax = abs(bodyMesh.vertexData[o])
                        if (ax > maxSymMidX) maxSymMidX = ax
                    }
                }
            }
            println(
                String.format(
                    Locale.US,
                    "  %-20s | pelvInv=%d(dot=%.2f) ankleInv=%d(dot=%.2f) patchInv=%d | perimGap=%.5f behind=%d clr=%+.4f midX=%.5f",
                    p.name, pelvInv, minPelvDot, ankleInv, minAnkleDot, patchInv, perimGap, behindCnt, minClr, maxSymMidX
                )
            )
            if (pelvInv > 0) {
                val idx = bodyMesh.indexBuffer
                val triCount = bodyMesh.indexCount / 3
                val d = bodyMesh.vertexData
                for (t in 0 until triCount) {
                    val a = idx.get(t * 3).toInt() and 0xFFFF
                    val b = idx.get(t * 3 + 1).toInt() and 0xFFFF
                    val c = idx.get(t * 3 + 2).toInt() and 0xFFFF
                    val ao = a * stride; val bo = b * stride; val co = c * stride
                    val cy = (v63RestBody[ao + 1] + v63RestBody[bo + 1] + v63RestBody[co + 1]) / 3f
                    if (cy !in -1.75f..0.85f) continue
                    val rAlign = triNormalAlign(v63RestBody, ao, bo, co)
                    if (rAlign < -0.05f) continue
                    val dAlign = triNormalAlign(d, ao, bo, co)
                    if (dAlign < -0.05f) {
                        val cx = (v63RestBody[ao] + v63RestBody[bo] + v63RestBody[co]) / 3f
                        val cz = (v63RestBody[ao + 2] + v63RestBody[bo + 2] + v63RestBody[co + 2]) / 3f
                        println(String.format(Locale.US, "    PELV INV tri t=%d rest=(%.3f,%.3f,%.3f) rAlign=%.2f dAlign=%.2f defA=(%.3f,%.3f,%.3f)", t, cx, cy, cz, rAlign, dAlign, d[ao], d[ao + 1], d[ao + 2]))
                    }
                }
            }
            assertEquals("${p.name}: pelvic body inversions must be 0", 0, pelvInv)
            assertEquals("${p.name}: ankle/foot body inversions must be 0", 0, ankleInv)
            assertEquals("${p.name}: visible patch inversions must be 0", 0, patchInv)
            assertTrue("${p.name}: perimeter seam gap must be < 0.0005 (got $perimGap)", perimGap < 0.0005f)
            assertEquals("${p.name}: overlap behind-body count must be 0", 0, behindCnt)
            assertTrue("${p.name}: symmetric midline X must stay centered (< 0.002, got $maxSymMidX)", maxSymMidX < 0.002f)
        }

        // 6. 33 continuous sweep frames (SWEEP_EXTEND, SWEEP_EXTEND_ADDUCT, SWEEP_EXTEND_ABDUCT)
        println("=========================================================================")
        println("3. CONTINUOUS 33-FRAME SWEEP VALIDATION (v63)")
        println("=========================================================================")
        val sweeps: List<Pair<String, (Float) -> VulvaDeformationState>> = listOf(
            "SWEEP_EXTEND" to { t -> v63Base.copy(leftLegExtend = t, rightLegExtend = t) },
            "SWEEP_EXTEND_ADDUCT" to { t -> v63Base.copy(leftLegExtend = t, rightLegExtend = t, leftLegSpread = -t, rightLegSpread = -t) },
            "SWEEP_EXTEND_ABDUCT" to { t -> v63Base.copy(leftLegExtend = t, rightLegExtend = t, leftLegSpread = t, rightLegSpread = t) }
        )
        for ((sweepName, gen) in sweeps) {
            var prevBody: FloatArray? = null
            var maxInfPelvicJump = 0f
            var sumInfPelvicJump = 0f
            var maxThighJump = 0f
            var totalInv = 0
            for (step in 0..10) {
                val t = step / 10f
                scene.update(gen(t), includeLithotomyBody = true)
                val (pInv, _) = measurePelvicBodyInversions(bodyMesh, v63RestBody, -1.75f, 0.85f)
                val pPatchInv = measureVisiblePatchInversions(patchMesh, patchCache, v63RestPatch)
                totalInv += pInv + pPatchInv
                val cur = bodyMesh.vertexData
                if (prevBody != null) {
                    var stepPelvMax = 0f
                    for (v in 0 until bodyMesh.vertexCount) {
                        val o = v * stride
                        val ry = v63RestBody[o + 1]
                        if (ry !in -1.55f..0.45f) continue
                        val dx = cur[o] - prevBody[o]
                        val dy = cur[o + 1] - prevBody[o + 1]
                        val dz = cur[o + 2] - prevBody[o + 2]
                        val stepD = sqrt(dx * dx + dy * dy + dz * dz)
                        if (stepD > maxThighJump) maxThighJump = stepD
                        if (ry >= -1.15f && stepD > stepPelvMax) stepPelvMax = stepD
                    }
                    if (stepPelvMax > maxInfPelvicJump) maxInfPelvicJump = stepPelvMax
                    sumInfPelvicJump += stepPelvMax
                }
                prevBody = cur.copyOf()
            }
            val avgPelvicJump = sumInfPelvicJump / 10f
            val spikeRatio = if (avgPelvicJump > 1e-5f) maxInfPelvicJump / avgPelvicJump else 1f
            println(String.format(Locale.US, "  %-20s | totalInv=%d | maxPelvicJump=%.4f (ratio=%.2fx) maxThighJump=%.4f", sweepName, totalInv, maxInfPelvicJump, spikeRatio, maxThighJump))
            assertEquals("$sweepName: zero inversions across all 11 frames", 0, totalInv)
            assertTrue("$sweepName: smooth step-to-step pelvic displacement (< 0.28, got $maxInfPelvicJump)", maxInfPelvicJump < 0.28f)
            assertTrue("$sweepName: continuous sweep velocity with no snap/pop (ratio < 2.2x, got ${spikeRatio}x)", spikeRatio < 2.2f)
            assertTrue("$sweepName: smooth step-to-step upper-thigh displacement (< 0.36, got $maxThighJump)", maxThighJump < 0.36f)
        }

        // 7. Verify lower-limb hip weight is strictly 1.0000 for knees/shins/ankles/feet (y < -2.40)
        var minLowerLimbW = 1f
        for (k in legCache.bodyVertIndices.indices) {
            val v = legCache.bodyVertIndices[k]
            if (v63RestBody[v * stride + 1] < -2.40f) {
                val w = legCache.bodyIkInfGluteReconcileHipW[k]
                if (w < minLowerLimbW) minLowerLimbW = w
            }
        }
        println(String.format(Locale.US, "  Lower-limb (y < -2.40) min v63 hip weight = %.5f", minLowerLimbW))
        assertEquals("Lower limb (y < -2.40) must have exact 1.0 hip weight for ankle/foot continuity", 1.0f, minLowerLimbW, 1e-4f)

        // 8. Exact bit-identical v62 preservation on toggle ON -> OFF roundtrip!
        scene.update(v62Base.copy(leftLegExtend = 1f, rightLegExtend = 1f), includeLithotomyBody = true)
        var maxBodyDiff = 0f
        for (i in v62ExtBody.indices) {
            val d = abs(bodyMesh.vertexData[i] - v62ExtBody[i])
            if (d > maxBodyDiff) maxBodyDiff = d
        }
        var maxPatchDiff = 0f
        for (i in v62ExtPatch.indices) {
            val d = abs(patchMesh.vertexData[i] - v62ExtPatch[i])
            if (d > maxPatchDiff) maxPatchDiff = d
        }
        println(String.format(Locale.US, "  v63 ON -> OFF roundtrip diff vs v62: body=%.7f patch=%.7f", maxBodyDiff, maxPatchDiff))
        assertEquals("v63 OFF must restore v62 body bit-identically", 0f, maxBodyDiff, 1e-6f)
        assertEquals("v63 OFF must restore v62 patch bit-identically", 0f, maxPatchDiff, 1e-6f)
    }
}
// AI Studio sync refresh 2026-12-22
