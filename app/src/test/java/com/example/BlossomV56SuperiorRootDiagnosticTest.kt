package com.example

import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * v56.0 Superior Medial Thigh Root Diagnostic & 3-Parameter Verification Suite.
 *
 * Inspects weight fields (wHip vs wHipEff), correction masks, cross-sectional volume & frontal
 * silhouette concavity, femur flexion/adduction kinematics, wireframe / backface-culling-disabled
 * continuity, Seam D lock, pelvic protection, and independent slider behavior across neutral,
 * symmetric adduction, asymmetric adduction, and combined hip flexion + adduction poses.
 *
 * Keeps `betaRealismDynamicCreases = false` throughout so shading never obscures contour.
 */
class BlossomV56SuperiorRootDiagnosticTest {

    private fun coupledKneeShift(spread: Float): Float =
        if (spread < -0.25f) {
            (((spread + 0.25f) / (BlossomSdfBodyBuilder.MANUAL_MIN_LEG_SPREAD + 0.25f)).coerceIn(0f, 1f)) * -1.08f
        } else {
            0f
        }

    private data class FemurFrame(
        val hx: Float, val hy: Float, val hz: Float,
        val kx: Float, val ky: Float, val kz: Float,
        val fLen: Float,
        val uFx: Float, val uFy: Float, val uFz: Float,
        val uBackX: Float, val uBackY: Float, val uBackZ: Float,
        val uLatX: Float, val uLatY: Float, val uLatZ: Float
    )

    private fun buildRightFemurFrame(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float): FemurFrame {
        val dx = bx - ax; val dy = by - ay; val dz = bz - az
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
        val uFx = dx / len; val uFy = dy / len; val uFz = dz / len
        val rbx = uFx * uFz; val rby = uFy * uFz; val rbz = uFz * uFz - 1f
        val rbLen = sqrt(rbx * rbx + rby * rby + rbz * rbz).coerceAtLeast(1e-5f)
        val uBx = rbx / rbLen; val uBy = rby / rbLen; val uBz = rbz / rbLen
        var rlx = uFy * uBz - uFz * uBy
        var rly = uFz * uBx - uFx * uBz
        var rlz = uFx * uBy - uFy * uBx
        if (rlx < 0f) { rlx = -rlx; rly = -rly; rlz = -rlz }
        val rlLen = sqrt(rlx * rlx + rly * rly + rlz * rlz).coerceAtLeast(1e-5f)
        return FemurFrame(
            ax, ay, az, bx, by, bz, len,
            uFx, uFy, uFz,
            uBx, uBy, uBz,
            rlx / rlLen, rly / rlLen, rlz / rlLen
        )
    }

    @Test
    fun v56SessionDefaultsPreserveV55ConfigurationAndPersistThreeSliders() {
        val session = BlossomViewportSessionState()
        assertTrue(session.betaRealismProximalMedialThighVolume)
        assertEquals(0.75f, session.betaRealismProximalMedialThighVolumeStrength, 1e-6f)
        assertEquals(0.10f, session.betaRealismProximalMedialSuperiorReach, 1e-6f)
        assertEquals(0.20f, session.betaRealismProximalMedialFemoralInfluence, 1e-6f)

        val baseDeform = VulvaDeformationState()
        assertFalse(baseDeform.betaRealismProximalMedialThighVolume)
        assertEquals(0.55f, baseDeform.betaRealismProximalMedialThighVolumeStrength, 1e-6f)
        assertEquals(0.0f, baseDeform.betaRealismProximalMedialSuperiorReach, 1e-6f)
        assertEquals(0.0f, baseDeform.betaRealismProximalMedialFemoralInfluence, 1e-6f)

        session.betaRealismProximalMedialThighVolumeStrength = 0.68f
        session.betaRealismProximalMedialSuperiorReach = 0.74f
        session.betaRealismProximalMedialFemoralInfluence = 0.62f
        session.disableAllBetaToggles()
        assertFalse(session.betaRealismProximalMedialThighVolume)
        assertEquals(0.68f, session.betaRealismProximalMedialThighVolumeStrength, 1e-6f)
        assertEquals(0.74f, session.betaRealismProximalMedialSuperiorReach, 1e-6f)
        assertEquals(0.62f, session.betaRealismProximalMedialFemoralInfluence, 1e-6f)
    }

    @Test
    fun v56ThreeParameterIndependenceSuperiorConcavityFixAndWireframeSafety() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bodyCount = scene.blossomBodyMesh.vertexCount

        val baseOff = VulvaDeformationState(
            betaRealismHipThighSwing = true,
            betaRealismFullFrontThigh = true,
            betaRealismDynamicCreases = false,
            betaRealismProximalMedialThighVolume = false
        )

        scene.update(baseOff, includeLithotomyBody = true)
        val bodyRest = scene.blossomBodyMesh.vertexData.copyOf()
        val patchRest = scene.blossomVulvaPatchMesh.vertexData.copyOf()

        val restPair = BlossomLegIkRig.solveLegPairIk(
            leftSpread = 0f, rightSpread = 0f,
            leftKneeShift = 0f, rightKneeShift = 0f,
            useFullFrontThigh = true
        )
        val restFrame = buildRightFemurFrame(
            restPair.right.hip.x, restPair.right.hip.y, restPair.right.hip.z,
            restPair.right.knee.x, restPair.right.knee.y, restPair.right.knee.z
        )
        val restProxCtx = BlossomLegIkRig.buildProximalMedialSideContext(restPair.right)

        val stations = floatArrayOf(0.14f, 0.18f, 0.22f, 0.26f, 0.30f, 0.34f, 0.40f, 0.48f, 0.78f)
        val stationVerts = Array(stations.size) { ArrayList<Int>() }
        val medialVerts = Array(stations.size) { ArrayList<Int>() }

        for (i in 0 until bodyCount) {
            val o = i * stride
            val x = bodyRest[o]; val y = bodyRest[o + 1]; val z = bodyRest[o + 2]
            if (x <= 0.12f || y > 0.75f || y < -2.75f) continue
            if (BlossomSdfBodyBuilder.isRestingHandOrDistalForearm(abs(x), y, z)) continue
            val dx = x - restFrame.hx; val dy = y - restFrame.hy; val dz = z - restFrame.hz
            val h = (dx * restFrame.uFx + dy * restFrame.uFy + dz * restFrame.uFz) / restFrame.fLen
            val px = dx - restFrame.uFx * (h * restFrame.fLen)
            val py = dy - restFrame.uFy * (h * restFrame.fLen)
            val pz = dz - restFrame.uFz * (h * restFrame.fLen)
            val lat = px * restFrame.uLatX + py * restFrame.uLatY + pz * restFrame.uLatZ
            val back = px * restFrame.uBackX + py * restFrame.uBackY + pz * restFrame.uBackZ
            if (sqrt(lat * lat + back * back) > 1.35f) continue
            for (s in stations.indices) {
                if (abs(h - stations[s]) <= 0.028f) {
                    stationVerts[s].add(i)
                    if (lat < -0.10f && abs(back) < abs(lat) * 1.25f) {
                        medialVerts[s].add(i)
                    }
                }
            }
        }

        // 1. Inspect weight field boost from Parameter #3 (Proximal femoral influence)
        println("=== [V56 WEIGHT FIELD] base wHip vs wHipEff (femoralInfluence = 100%) ===")
        for (s in 0..7) {
            val mv = medialVerts[s]
            var sumBase = 0f; var sumEff = 0f; var maxBoost = 0f
            for (v in mv) {
                val o = v * stride
                val x = bodyRest[o]; val y = bodyRest[o + 1]; val z = bodyRest[o + 2]
                val dx = x - restFrame.hx; val dy = y - restFrame.hy; val dz = z - restFrame.hz
                val h = (dx * restFrame.uFx + dy * restFrame.uFy + dz * restFrame.uFz) / restFrame.fLen
                val wBase = BlossomSdfBodyBuilder.evaluateFullFrontThighHipWeight(x, y, z)
                val wEff0 = BlossomLegIkRig.evaluateEffectiveProximalHipWeight(x, y, z, wBase, h, restProxCtx, 0f)
                assertEquals("femoralInfluence=0 must be bit-identical", wBase, wEff0, 0f)
                val wEff1 = BlossomLegIkRig.evaluateEffectiveProximalHipWeight(x, y, z, wBase, h, restProxCtx, 1f)
                sumBase += wBase; sumEff += wEff1
                maxBoost = max(maxBoost, wEff1 - wBase)
            }
            val n = mv.size.coerceAtLeast(1).toFloat()
            println("  h=%.2f: avgW %.3f -> %.3f (avgDelta +%5.3f, maxDelta +%5.3f)".format(
                stations[s], sumBase / n, sumEff / n, (sumEff - sumBase) / n, maxBoost
            ))
        }

        // Build body triangle adjacency for wireframe & backface-culling-disabled verification
        val idxBuf = scene.blossomBodyMesh.indexBuffer
        val triCount = scene.blossomBodyMesh.indexCount / 3
        val allTris = IntArray(triCount * 3)
        idxBuf.position(0)
        for (i in allTris.indices) allTris[i] = idxBuf.get().toInt() and 0xFFFF
        idxBuf.position(0)

        val roiTriIndices = ArrayList<Int>()
        for (t in 0 until triCount) {
            val a = allTris[t * 3]; val b = allTris[t * 3 + 1]; val c = allTris[t * 3 + 2]
            val cx = (bodyRest[a * stride] + bodyRest[b * stride] + bodyRest[c * stride]) / 3f
            val cy = (bodyRest[a * stride + 1] + bodyRest[b * stride + 1] + bodyRest[c * stride + 1]) / 3f
            val cz = (bodyRest[a * stride + 2] + bodyRest[b * stride + 2] + bodyRest[c * stride + 2]) / 3f
            if (cx in 0.16f..1.05f && cy in -1.45f..0.25f && cz > -0.40f) roiTriIndices.add(t)
        }
        val edgeToTris = HashMap<Long, MutableList<Int>>()
        fun edgeKey(u: Int, v: Int): Long = (min(u, v).toLong() shl 32) or max(u, v).toLong()
        for (t in roiTriIndices) {
            val a = allTris[t * 3]; val b = allTris[t * 3 + 1]; val c = allTris[t * 3 + 2]
            edgeToTris.getOrPut(edgeKey(a, b)) { ArrayList(2) }.add(t)
            edgeToTris.getOrPut(edgeKey(b, c)) { ArrayList(2) }.add(t)
            edgeToTris.getOrPut(edgeKey(c, a)) { ArrayList(2) }.add(t)
        }

        val bodyZoneTris = scene.blossomLegSkinCache.fullFrontNormalTris
        val patchCacheField = VulvaAnatomySceneMesh::class.java.getDeclaredField("blossomVulvaPatchCache")
        patchCacheField.isAccessible = true
        val pCache = patchCacheField.get(scene) as BlossomSdfBodyBuilder.BlossomVulvaPatchCache

        fun measureSeamDGap(): Float {
            val bData = scene.blossomBodyMesh.vertexData
            val pData = scene.blossomVulvaPatchMesh.vertexData
            var maxGap = 0f
            for (i in 0 until pCache.count) {
                if (pCache.edgeR[i] < 0.999f || !pCache.hasSeamMatch[i]) continue
                val o0 = pCache.seamTriA[i] * stride
                val o1 = pCache.seamTriB[i] * stride
                val o2 = pCache.seamTriC[i] * stride
                val b0 = pCache.seamBaryA[i]; val b1 = pCache.seamBaryB[i]; val b2 = pCache.seamBaryC[i]
                val tx = b0 * bData[o0] + b1 * bData[o1] + b2 * bData[o2]
                val ty = b0 * bData[o0 + 1] + b1 * bData[o1 + 1] + b2 * bData[o2 + 1]
                val tz = b0 * bData[o0 + 2] + b1 * bData[o1 + 2] + b2 * bData[o2 + 2]
                val po = i * stride
                val d = sqrt((pData[po] - tx).let { it * it } + (pData[po + 1] - ty).let { it * it } + (pData[po + 2] - tz).let { it * it })
                if (d > maxGap) maxGap = d
            }
            return maxGap
        }

        fun countZoneFlips(vData: FloatArray): Int {
            var flipped = 0
            var ti = 0
            while (ti + 2 < bodyZoneTris.size) {
                val o0 = bodyZoneTris[ti] * stride
                val o1 = bodyZoneTris[ti + 1] * stride
                val o2 = bodyZoneTris[ti + 2] * stride
                ti += 3
                val e1x = vData[o1] - vData[o0]; val e1y = vData[o1 + 1] - vData[o0 + 1]; val e1z = vData[o1 + 2] - vData[o0 + 2]
                val e2x = vData[o2] - vData[o0]; val e2y = vData[o2 + 1] - vData[o0 + 1]; val e2z = vData[o2 + 2] - vData[o0 + 2]
                val fx = e1y * e2z - e1z * e2y; val fy = e1z * e2x - e1x * e2z; val fz = e1x * e2y - e1y * e2x
                val fLen = sqrt(fx * fx + fy * fy + fz * fz)
                if (fLen < 1e-7f) continue
                val anx = vData[o0 + 3] + vData[o1 + 3] + vData[o2 + 3]
                val any = vData[o0 + 4] + vData[o1 + 4] + vData[o2 + 4]
                val anz = vData[o0 + 5] + vData[o1 + 5] + vData[o2 + 5]
                val aLen = sqrt(anx * anx + any * any + anz * anz).coerceAtLeast(1e-6f)
                if ((fx * anx + fy * any + fz * anz) / (fLen * aLen) < 0.05f) flipped++
            }
            return flipped
        }

        fun inspectRoiWireframe(vData: FloatArray): Pair<Int, Float> {
            var invFaces = 0
            var maxDihedral = 0f
            val fNorms = HashMap<Int, FloatArray>(roiTriIndices.size)
            for (t in roiTriIndices) {
                val oa = allTris[t * 3] * stride; val ob = allTris[t * 3 + 1] * stride; val oc = allTris[t * 3 + 2] * stride
                val e1x = vData[ob] - vData[oa]; val e1y = vData[ob + 1] - vData[oa + 1]; val e1z = vData[ob + 2] - vData[oa + 2]
                val e2x = vData[oc] - vData[oa]; val e2y = vData[oc + 1] - vData[oa + 1]; val e2z = vData[oc + 2] - vData[oa + 2]
                val fx = e1y * e2z - e1z * e2y; val fy = e1z * e2x - e1x * e2z; val fz = e1x * e2y - e1y * e2x
                val fLen = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-7f)
                val ux = fx / fLen; val uy = fy / fLen; val uz = fz / fLen
                fNorms[t] = floatArrayOf(ux, uy, uz)
                val anx = vData[oa + 3] + vData[ob + 3] + vData[oc + 3]
                val any = vData[oa + 4] + vData[ob + 4] + vData[oc + 4]
                val anz = vData[oa + 5] + vData[ob + 5] + vData[oc + 5]
                val aLen = sqrt(anx * anx + any * any + anz * anz).coerceAtLeast(1e-6f)
                if ((ux * anx + uy * any + uz * anz) / aLen < 0.05f) invFaces++
            }
            for ((_, tList) in edgeToTris) {
                if (tList.size == 2) {
                    val n0 = fNorms[tList[0]] ?: continue
                    val n1 = fNorms[tList[1]] ?: continue
                    val dot = (n0[0] * n1[0] + n0[1] * n1[1] + n0[2] * n1[2]).coerceIn(-1f, 1f)
                    val deg = Math.toDegrees(acos(dot.toDouble())).toFloat()
                    if (deg > maxDihedral) maxDihedral = deg
                }
            }
            return invFaces to maxDihedral
        }

        data class StationMetric(val area: Float, val medR: Float, val minX: Float, val latR: Float)
        fun measureStation(vData: FloatArray, frame: FemurFrame, sIdx: Int): StationMetric {
            val verts = stationVerts[sIdx]
            val mVerts = medialVerts[sIdx]
            val bins = 24
            val binSum = FloatArray(bins); val binCnt = IntArray(bins)
            var latSum = 0f; var latCnt = 0
            for (v in verts) {
                val o = v * stride
                val dx = vData[o] - frame.hx; val dy = vData[o + 1] - frame.hy; val dz = vData[o + 2] - frame.hz
                val along = dx * frame.uFx + dy * frame.uFy + dz * frame.uFz
                val px = dx - frame.uFx * along; val py = dy - frame.uFy * along; val pz = dz - frame.uFz * along
                val lat = px * frame.uLatX + py * frame.uLatY + pz * frame.uLatZ
                val back = px * frame.uBackX + py * frame.uBackY + pz * frame.uBackZ
                val r = sqrt(lat * lat + back * back)
                var ang = atan2(back, lat)
                if (ang < 0f) ang += (2.0 * Math.PI).toFloat()
                val bi = ((ang / (2.0 * Math.PI).toFloat()) * bins).toInt().coerceIn(0, bins - 1)
                binSum[bi] += r; binCnt[bi]++
                if (lat > 0f && abs(back) < abs(lat) * 0.8f) { latSum += r; latCnt++ }
            }
            var area = 0f
            val dTheta = (2.0 * Math.PI / bins).toFloat()
            for (bi in 0 until bins) {
                if (binCnt[bi] > 0) {
                    val r = binSum[bi] / binCnt[bi]
                    area += 0.5f * r * r * dTheta
                }
            }
            var medSum = 0f; var minX = Float.POSITIVE_INFINITY
            for (v in mVerts) {
                val o = v * stride
                val x = vData[o]; val y = vData[o + 1]; val z = vData[o + 2]
                val dx = x - frame.hx; val dy = y - frame.hy; val dz = z - frame.hz
                val along = dx * frame.uFx + dy * frame.uFy + dz * frame.uFz
                val px = dx - frame.uFx * along; val py = dy - frame.uFy * along; val pz = dz - frame.uFz * along
                val lat = px * frame.uLatX + py * frame.uLatY + pz * frame.uLatZ
                medSum += (-lat)
                if (x < minX) minX = x
            }
            return StationMetric(area, medSum / mVerts.size.coerceAtLeast(1), minX, if (latCnt > 0) latSum / latCnt else 0f)
        }

        data class DiagPose(
            val name: String,
            val lSpread: Float, val rSpread: Float,
            val lKnee: Float, val rKnee: Float,
            val lPlanted: Boolean = false, val rPlanted: Boolean = false,
            val lExt: Float = 0f, val rExt: Float = 0f
        )

        val poses = listOf(
            DiagPose("NEUTRAL", 0f, 0f, 0f, 0f),
            DiagPose("SYM_ADDUCT_045", -0.45f, -0.45f, coupledKneeShift(-0.45f), coupledKneeShift(-0.45f)),
            DiagPose("SYM_ADDUCT_088", -0.88f, -0.88f, coupledKneeShift(-0.88f), coupledKneeShift(-0.88f)),
            DiagPose("ASYM_R_ADDUCT_088", 0.60f, -0.88f, 0f, coupledKneeShift(-0.88f)),
            DiagPose("FLEX_ADDUCT_PLANTED", 0.25f, -0.75f, 0f, -1.15f, lPlanted = false, rPlanted = true),
            DiagPose("EXTEND_100_ADDUCT", -0.60f, -0.60f, 0f, 0f, lExt = 1.0f, rExt = 1.0f)
        )

        data class ParamConfig(val label: String, val on: Boolean, val str: Float, val sup: Float, val fem: Float)
        val configs = listOf(
            ParamConfig("OFF", false, 0f, 0f, 0f),
            ParamConfig("V55_DEF(55/0/0)", true, 0.55f, 0f, 0f),
            ParamConfig("SUP_ONLY(55/100/0)", true, 0.55f, 1.0f, 0f),
            ParamConfig("FEM_ONLY(0/0/100)", true, 0f, 0f, 1.0f),
            ParamConfig("BALANCED(55/75/75)", true, 0.55f, 0.75f, 0.75f),
            ParamConfig("MAX_ALL(100/100/100)", true, 1.0f, 1.0f, 1.0f)
        )

        val cache = scene.blossomLegSkinCache
        println("\n=== [V56 MULTI-CONFIG DIAGNOSTIC COMPARISON] ===")
        for (p in poses) {
            scene.update(baseOff, includeLithotomyBody = true)
            val poseBase = baseOff.copy(
                leftLegSpread = p.lSpread, rightLegSpread = p.rSpread,
                leftKneeShift = p.lKnee, rightKneeShift = p.rKnee,
                leftFootPlanted = p.lPlanted, rightFootPlanted = p.rPlanted,
                leftLegExtend = p.lExt, rightLegExtend = p.rExt
            )
            val solR = BlossomLegIkRig.solveLegPairIk(
                leftSpread = p.lSpread, rightSpread = p.rSpread,
                leftKneeShift = p.lKnee, rightKneeShift = p.rKnee,
                leftFootPlanted = p.lPlanted, rightFootPlanted = p.rPlanted,
                useFullFrontThigh = true,
                leftExtend = p.lExt, rightExtend = p.rExt
            ).right
            val frameR = buildRightFemurFrame(solR.hip.x, solR.hip.y, solR.hip.z, solR.knee.x, solR.knee.y, solR.knee.z)

            println("\n-- POSE ${p.name} --")
            var offBody: FloatArray? = null
            var offPatch: FloatArray? = null
            var baseFlips = 0
            var baseRoiInv = 0
            var v55M26: StationMetric? = null
            var v55M30: StationMetric? = null
            var v55M34: StationMetric? = null
            var v55M48: StationMetric? = null
            var supM26: StationMetric? = null
            var supM30: StationMetric? = null
            var supM48: StationMetric? = null
            var femM26: StationMetric? = null
            var femM30: StationMetric? = null
            var femM34: StationMetric? = null
            var balM26: StationMetric? = null
            var balM30: StationMetric? = null
            var balM34: StationMetric? = null
            var offM26: StationMetric? = null
            var offM30: StationMetric? = null
            var offM34: StationMetric? = null
            var offM78: StationMetric? = null

            for (cfg in configs) {
                scene.update(
                    poseBase.copy(
                        betaRealismProximalMedialThighVolume = cfg.on,
                        betaRealismProximalMedialThighVolumeStrength = cfg.str,
                        betaRealismProximalMedialSuperiorReach = cfg.sup,
                        betaRealismProximalMedialFemoralInfluence = cfg.fem
                    ),
                    includeLithotomyBody = true
                )
                val bData = scene.blossomBodyMesh.vertexData.copyOf()
                val pData = scene.blossomVulvaPatchMesh.vertexData.copyOf()
                val seamGap = measureSeamDGap()
                val zFlips = countZoneFlips(bData)
                val (roiInv, roiDih) = inspectRoiWireframe(bData)

                if (cfg.label == "OFF") {
                    offBody = bData; offPatch = pData
                    baseFlips = zFlips; baseRoiInv = roiInv
                }

                // Core vulva/mons/perineum/anus drift check
                var maxCoreDrift = 0f
                val refPatch = offPatch!!
                for (v in 0 until scene.blossomVulvaPatchMesh.vertexCount) {
                    val po = v * stride
                    val rx = patchRest[po]; val ry = patchRest[po + 1]
                    if (abs(rx) < 0.20f && ry in -0.95f..0.70f) {
                        val d = sqrt(
                            (pData[po] - refPatch[po]).let { it * it } +
                                (pData[po + 1] - refPatch[po + 1]).let { it * it } +
                                (pData[po + 2] - refPatch[po + 2]).let { it * it }
                        )
                        if (d > maxCoreDrift) maxCoreDrift = d
                    }
                }

                // Midline interpenetration check
                var worstMidline = Float.POSITIVE_INFINITY
                for (k in cache.bodyVertIndices.indices) {
                    val vi = cache.bodyVertIndices[k]
                    val rx = bodyRest[vi * stride]
                    if (abs(rx) < 0.14f) continue
                    val signedX = bData[vi * stride] * cache.bodySides[k]
                    if (signedX < worstMidline) worstMidline = signedX
                }

                val m22 = measureStation(bData, frameR, 2)
                val m26 = measureStation(bData, frameR, 3)
                val m30 = measureStation(bData, frameR, 4)
                val m34 = measureStation(bData, frameR, 5)
                val m48 = measureStation(bData, frameR, 7)
                val m78 = measureStation(bData, frameR, 8)

                println(
                    "  %-20s | gap=%.5f zFlip=%2d roiInv=%2d dih=%4.1f° core=%.5f mid=%.3f | h22(r=%.3f) h26(r=%.3f,x=%.3f,a=%.2f) h30(r=%.3f,x=%.3f,a=%.2f) h34(r=%.3f,x=%.3f) h48(r=%.3f)".format(
                        cfg.label, seamGap, zFlips, roiInv, roiDih, maxCoreDrift, worstMidline,
                        m22.medR, m26.medR, m26.minX, m26.area,
                        m30.medR, m30.minX, m30.area,
                        m34.medR, m34.minX, m48.medR
                    )
                )

                // Hard invariants for EVERY config and EVERY pose
                assertTrue("${p.name} ${cfg.label} Seam D gap <= 0.001f (got $seamGap)", seamGap <= 0.001f)
                assertTrue("${p.name} ${cfg.label} central vulva/perineum core drift <= 1e-4f (got $maxCoreDrift)", maxCoreDrift <= 1e-4f)
                val minMid = if (p.name.startsWith("ASYM_") || p.name == "FLEX_ADDUCT_PLANTED") -0.10f else 0.015f
                assertTrue("${p.name} ${cfg.label} midline clearance >= $minMid (got $worstMidline)", worstMidline >= minMid)
                assertTrue("${p.name} ${cfg.label} zone flips <= baseline ($baseFlips, got $zFlips)", zFlips <= baseFlips)
                assertTrue("${p.name} ${cfg.label} ROI inverted faces <= baseline ($baseRoiInv, got $roiInv)", roiInv <= baseRoiInv)

                if (cfg.label == "OFF") { offM26 = m26; offM30 = m30; offM34 = m34; offM78 = m78 }
                if (cfg.label == "V55_DEF(55/0/0)") { v55M26 = m26; v55M30 = m30; v55M34 = m34; v55M48 = m48 }
                if (cfg.label == "SUP_ONLY(55/100/0)") { supM26 = m26; supM30 = m30; supM48 = m48 }
                if (cfg.label == "FEM_ONLY(0/0/100)") { femM26 = m26; femM30 = m30; femM34 = m34 }
                if (cfg.label == "BALANCED(55/75/75)") { balM26 = m26; balM30 = m30; balM34 = m34 }

                // Strict localization: lateral hip and distal knee stay unchanged across all configs
                assertTrue(
                    "${p.name} ${cfg.label} lateral thigh radius at h=0.30 unchanged",
                    abs(m30.latR - offM30!!.latR) < 0.005f
                )
                assertTrue(
                    "${p.name} ${cfg.label} distal knee h=0.78 unchanged",
                    abs(m78.medR - offM78!!.medR) < 0.008f
                )
            }

            // Parameter #2 independence: Superior correction reach fills h=0.26..0.30 WITHOUT enlarging mid-thigh h=0.48!
            if (p.name in setOf("SYM_ADDUCT_088", "ASYM_R_ADDUCT_088", "FLEX_ADDUCT_PLANTED")) {
                assertTrue(
                    "${p.name} Superior reach must increase h=0.26 medR over v55 default (${v55M26!!.medR} -> ${supM26!!.medR})",
                    supM26!!.medR > v55M26!!.medR + 0.020f
                )
                assertTrue(
                    "${p.name} Superior reach must increase h=0.30 medR over v55 default (${v55M30!!.medR} -> ${supM30!!.medR})",
                    supM30!!.medR > v55M30!!.medR + 0.018f
                )
                assertTrue(
                    "${p.name} Superior reach must NOT enlarge mid-thigh h=0.48 (${v55M48!!.medR} vs ${supM48!!.medR})",
                    abs(supM48!!.medR - v55M48!!.medR) < 0.008f
                )
                // Parameter #3 independence: Proximal femoral influence ALONE (str=0, sup=0) increases h=0.26..0.30 medial follow-through!
                assertTrue(
                    "${p.name} Proximal femoral influence alone must increase h=0.30 medR (${offM30!!.medR} -> ${femM30!!.medR})",
                    femM30!!.medR > offM30!!.medR + 0.025f
                )
                assertTrue(
                    "${p.name} Proximal femoral influence alone must pull h=0.34 minX inward (${offM34!!.minX} -> ${femM34!!.minX})",
                    femM34!!.minX < offM34!!.minX - 0.035f
                )
                // Combined balanced preset significantly restores superior root contour & area over v55 default!
                assertTrue(
                    "${p.name} Balanced v56 must beat v55 default at h=0.26 medR (${v55M26!!.medR} -> ${balM26!!.medR})",
                    balM26!!.medR > v55M26!!.medR + 0.030f
                )
                assertTrue(
                    "${p.name} Balanced v56 must beat v55 default at h=0.30 medR (${v55M30!!.medR} -> ${balM30!!.medR})",
                    balM30!!.medR > v55M30!!.medR + 0.035f
                )
                assertTrue(
                    "${p.name} Balanced v56 must narrow h=0.34 angular notch minX (${v55M34!!.minX} -> ${balM34!!.minX})",
                    balM34!!.minX < v55M34!!.minX - 0.025f
                )
            }
            if (p.name == "NEUTRAL") {
                // In NEUTRAL rest, Parameter #3 alone (str=0, sup=0, fem=100%) must have ZERO displacement
                assertEquals("NEUTRAL fem-only h=0.30 medR unchanged", offM30!!.medR, femM30!!.medR, 1e-4f)
                assertEquals("NEUTRAL fem-only h=0.26 medR unchanged", offM26!!.medR, femM26!!.medR, 1e-4f)
            }
        }

        // Exact bit-identical roundtrip revert: v55 default (55/0/0) -> v56 max (100/100/100) -> v55 default (55/0/0)
        val asymPose = baseOff.copy(
            leftLegSpread = 0.60f, rightLegSpread = -0.88f,
            leftKneeShift = 0f, rightKneeShift = coupledKneeShift(-0.88f),
            betaRealismProximalMedialThighVolume = true,
            betaRealismProximalMedialThighVolumeStrength = 0.55f,
            betaRealismProximalMedialSuperiorReach = 0f,
            betaRealismProximalMedialFemoralInfluence = 0f
        )
        scene.update(asymPose, includeLithotomyBody = true)
        val refV55Body = scene.blossomBodyMesh.vertexData.copyOf()
        val refV55Patch = scene.blossomVulvaPatchMesh.vertexData.copyOf()

        scene.update(
            asymPose.copy(
                betaRealismProximalMedialThighVolumeStrength = 1.0f,
                betaRealismProximalMedialSuperiorReach = 1.0f,
                betaRealismProximalMedialFemoralInfluence = 1.0f
            ),
            includeLithotomyBody = true
        )
        scene.update(asymPose, includeLithotomyBody = true)
        var maxRevertBody = 0f
        for (i in refV55Body.indices) maxRevertBody = max(maxRevertBody, abs(scene.blossomBodyMesh.vertexData[i] - refV55Body[i]))
        var maxRevertPatch = 0f
        for (i in refV55Patch.indices) maxRevertPatch = max(maxRevertPatch, abs(scene.blossomVulvaPatchMesh.vertexData[i] - refV55Patch[i]))
        assertEquals("Reverting v56 sliders back to v55 default must be bit-identical on body", 0f, maxRevertBody, 0f)
        assertEquals("Reverting v56 sliders back to v55 default must be bit-identical on patch", 0f, maxRevertPatch, 0f)
    }
}
// AI Studio sync refresh 2026-12-22
