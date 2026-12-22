package com.example

import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class BlossomV57RootCauseAuditTest {

    private fun coupledKneeShift(spread: Float): Float =
        if (spread < -0.25f) {
            (((spread + 0.25f) / (BlossomSdfBodyBuilder.MANUAL_MIN_LEG_SPREAD + 0.25f)).coerceIn(0f, 1f)) * -1.08f
        } else {
            0f
        }

    private data class FemurFrame(
        val hx: Float, val hy: Float, val hz: Float,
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
        return FemurFrame(ax, ay, az, len, uFx, uFy, uFz, uBx, uBy, uBz, rlx / rlLen, rly / rlLen, rlz / rlLen)
    }

    @Test
    fun benchmarkV57SdfOwnershipAcrossAllPoses() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bodyCount = scene.blossomBodyMesh.vertexCount

        val baseOff = VulvaDeformationState(
            betaRealismHipThighSwing = true,
            betaRealismFullFrontThigh = true,
            betaRealismDynamicCreases = false,
            betaRealismProximalMedialThighVolume = false,
            betaRealismSdfThighOwnership = false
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
                    if (lat < -0.10f && abs(back) < abs(lat) * 1.25f) medialVerts[s].add(i)
                }
            }
        }

        // 1. Print weight comparison across proximal medial stations
        println("=== [V57 WEIGHT FIELD] v51 base wHip vs v57 SDF ownership ===")
        for (s in 0..7) {
            var sumBase = 0f; var sumSdf = 0f; var maxBoost = 0f
            for (v in medialVerts[s]) {
                val o = v * stride
                val x = bodyRest[o]; val y = bodyRest[o + 1]; val z = bodyRest[o + 2]
                val wB = BlossomSdfBodyBuilder.evaluateFullFrontThighHipWeight(x, y, z)
                val wS = BlossomSdfBodyBuilder.evaluateSdfThighPelvisHipWeight(x, y, z)
                sumBase += wB; sumSdf += wS
                maxBoost = max(maxBoost, wS - wB)
            }
            val n = medialVerts[s].size.coerceAtLeast(1).toFloat()
            println("  h=%.2f: avgW %.3f -> %.3f (avgDelta +%5.3f, maxDelta +%5.3f)".format(
                stations[s], sumBase / n, sumSdf / n, (sumSdf - sumBase) / n, maxBoost
            ))
        }

        // Build triangle adjacency for wireframe/inversion audit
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
            if (cx in 0.16f..1.05f && cy in -1.45f..0.25f && cz > -0.45f) roiTriIndices.add(t)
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
                val o0 = pCache.seamTriA[i] * stride; val o1 = pCache.seamTriB[i] * stride; val o2 = pCache.seamTriC[i] * stride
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
                val o0 = bodyZoneTris[ti] * stride; val o1 = bodyZoneTris[ti + 1] * stride; val o2 = bodyZoneTris[ti + 2] * stride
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
            var invFaces = 0; var maxDihedral = 0f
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

        data class StationMetric(val area: Float, val medR: Float, val minX: Float, val avgKeyholeX: Float)
        // Collect the exact proximal keyhole wall vertices (rest ax 0.35..0.75, y -1.25..-0.40, z -0.25..+0.45)
        val keyholeVerts = ArrayList<Int>()
        for (i in 0 until bodyCount) {
            val o = i * stride
            val rx = bodyRest[o]; val ry = bodyRest[o + 1]; val rz = bodyRest[o + 2]
            if (rx in 0.35f..0.75f && ry in -1.25f..-0.40f && rz in -0.25f..0.45f) {
                keyholeVerts.add(i)
            }
        }

        fun measureStation(vData: FloatArray, frame: FemurFrame, sIdx: Int): StationMetric {
            val verts = stationVerts[sIdx]; val mVerts = medialVerts[sIdx]
            val bins = 24; val binSum = FloatArray(bins); val binCnt = IntArray(bins)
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
            }
            var area = 0f
            val dTheta = (2.0 * Math.PI / bins).toFloat()
            for (bi in 0 until bins) if (binCnt[bi] > 0) { val r = binSum[bi] / binCnt[bi]; area += 0.5f * r * r * dTheta }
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
            var khSum = 0f
            for (v in keyholeVerts) khSum += vData[v * stride]
            return StationMetric(area, medSum / mVerts.size.coerceAtLeast(1), minX, khSum / keyholeVerts.size.coerceAtLeast(1))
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
            DiagPose("SYM_ADDUCT_100", -1.00f, -1.00f, -1.15f, -1.15f),
            DiagPose("ASYM_R_ADDUCT_088", 0.60f, -0.88f, 0f, coupledKneeShift(-0.88f)),
            DiagPose("FLEX_ADDUCT_PLANTED", 0.25f, -0.75f, 0f, -1.15f, lPlanted = false, rPlanted = true),
            DiagPose("ABDUCT_060", 0.60f, 0.60f, 0f, 0f),
            DiagPose("EXTEND_100_ADDUCT", -0.60f, -0.60f, 0f, 0f, lExt = 1.0f, rExt = 1.0f)
        )
        data class Cfg(val label: String, val sdfOn: Boolean, val proxOn: Boolean, val str: Float, val sup: Float, val fem: Float)
        val cfgs = listOf(
            Cfg("V51_OFF", false, false, 0f, 0f, 0f),
            Cfg("V55_DEF(55/0/0)", false, true, 0.55f, 0f, 0f),
            Cfg("V56_MAX(100/100/100)", false, true, 1.0f, 1.0f, 1.0f),
            Cfg("V57_SDF_ONLY", true, false, 0f, 0f, 0f),
            Cfg("V57_SDF+V55(55/0/0)", true, true, 0.55f, 0f, 0f),
            Cfg("V57_SDF+MAX", true, true, 1.0f, 1.0f, 1.0f)
        )

        val cache = scene.blossomLegSkinCache
        println("\n=== [V57 BENCHMARK] SDF OWNERSHIP VS V56 ACROSS ALL 8 POSES ===")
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
            var offPatch: FloatArray? = null
            var baseZFlips = 0
            var baseRoiInv = 0
            var baseKhX = 0f
            var baseH26R = 0f
            var baseH30R = 0f
            var baseH34X = 0f
            var v55KhX = 0f
            for (cfg in cfgs) {
                scene.update(
                    poseBase.copy(
                        betaRealismSdfThighOwnership = cfg.sdfOn,
                        betaRealismProximalMedialThighVolume = cfg.proxOn,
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
                if (cfg.label == "V51_OFF") {
                    offPatch = pData
                    baseZFlips = zFlips
                    baseRoiInv = roiInv
                }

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
                var worstMid = Float.POSITIVE_INFINITY
                for (k in cache.bodyVertIndices.indices) {
                    val vi = cache.bodyVertIndices[k]
                    if (abs(bodyRest[vi * stride]) < 0.14f) continue
                    val sx = bData[vi * stride] * cache.bodySides[k]
                    if (sx < worstMid) worstMid = sx
                }

                val m22 = measureStation(bData, frameR, 2)
                val m26 = measureStation(bData, frameR, 3)
                val m30 = measureStation(bData, frameR, 4)
                val m34 = measureStation(bData, frameR, 5)
                if (cfg.label == "V51_OFF") {
                    baseKhX = m26.avgKeyholeX
                    baseH26R = m26.medR
                    baseH30R = m30.medR
                    baseH34X = m34.minX
                } else if (cfg.label.startsWith("V55_DEF")) {
                    v55KhX = m26.avgKeyholeX
                }
                println(
                    "  %-20s | gap=%.5f zFlip=%2d roiInv=%2d dih=%4.1f° core=%.5f mid=%.3f | khX=%.3f | h22(r=%.3f) h26(r=%.3f,a=%.2f) h30(r=%.3f,a=%.2f) h34(x=%.3f)".format(
                        cfg.label, seamGap, zFlips, roiInv, roiDih, maxCoreDrift, worstMid,
                        m26.avgKeyholeX, m22.medR, m26.medR, m26.area, m30.medR, m30.area, m34.minX
                    )
                )

                // Hard invariants across all 8 poses & all v57 configurations
                org.junit.Assert.assertTrue("${p.name}/${cfg.label}: Seam D gap $seamGap > 0.001", seamGap <= 0.001f)
                org.junit.Assert.assertTrue("${p.name}/${cfg.label}: Core drift $maxCoreDrift > 1e-4", maxCoreDrift <= 1e-4f)
                val minMid = if (p.name.startsWith("ASYM_") || p.name == "FLEX_ADDUCT_PLANTED") -0.10f else 0.015f
                org.junit.Assert.assertTrue("${p.name}/${cfg.label}: Midline clearance $worstMid < $minMid", worstMid >= minMid)
                if (cfg.label == "V57_SDF_ONLY" || cfg.label.startsWith("V57_SDF+V55")) {
                    org.junit.Assert.assertTrue(
                        "${p.name}/${cfg.label}: zFlips $zFlips > baseline $baseZFlips",
                        zFlips <= baseZFlips
                    )
                    org.junit.Assert.assertTrue(
                        "${p.name}/${cfg.label}: roiInv $roiInv > baseline $baseRoiInv",
                        roiInv <= baseRoiInv
                    )
                }
                if (p.name == "SYM_ADDUCT_088" || p.name == "FLEX_ADDUCT_PLANTED") {
                    if (cfg.label == "V57_SDF_ONLY") {
                        org.junit.Assert.assertTrue(
                            "${p.name}/V57_SDF_ONLY khX=${m26.avgKeyholeX} should tighten vs base=$baseKhX",
                            m26.avgKeyholeX <= baseKhX - 0.075f
                        )
                        org.junit.Assert.assertTrue(
                            "${p.name}/V57_SDF_ONLY h26 medR=${m26.medR} should increase vs base=$baseH26R",
                            m26.medR >= baseH26R + 0.045f
                        )
                        org.junit.Assert.assertTrue(
                            "${p.name}/V57_SDF_ONLY h30 medR=${m30.medR} should increase vs base=$baseH30R",
                            m30.medR >= baseH30R + 0.075f
                        )
                        org.junit.Assert.assertTrue(
                            "${p.name}/V57_SDF_ONLY h34 minX=${m34.minX} should tighten vs base=$baseH34X",
                            m34.minX <= baseH34X - 0.11f
                        )
                    } else if (cfg.label.startsWith("V57_SDF+V55")) {
                        org.junit.Assert.assertTrue(
                            "${p.name}/V57_SDF+V55 khX=${m26.avgKeyholeX} should tighten vs v55=$v55KhX",
                            m26.avgKeyholeX <= v55KhX - 0.060f
                        )
                    }
                }
            }
        }
    }

    @Test
    fun verifyBitIdenticalV56PreservationAndDiagHeatmapRoundtrip() {
        val scene = VulvaAnatomySceneMesh()
        val poseV56 = VulvaDeformationState(
            leftLegSpread = -0.88f,
            rightLegSpread = -0.88f,
            betaRealismHipThighSwing = true,
            betaRealismFullFrontThigh = true,
            betaRealismDynamicCreases = false,
            betaRealismProximalMedialThighVolume = true,
            betaRealismProximalMedialThighVolumeStrength = 0.55f,
            betaRealismProximalMedialSuperiorReach = 0.40f,
            betaRealismProximalMedialFemoralInfluence = 0.50f,
            betaRealismSdfThighOwnership = false,
            betaDiagThighWeightHeatmap = false
        )
        scene.update(poseV56, includeLithotomyBody = true)
        val bodyBefore = scene.blossomBodyMesh.vertexData.copyOf()
        val patchBefore = scene.blossomVulvaPatchMesh.vertexData.copyOf()

        // Toggle BOTH SDF ownership and diagnostic weight heatmap ON
        scene.update(
            poseV56.copy(
                betaRealismSdfThighOwnership = true,
                betaDiagThighWeightHeatmap = true
            ),
            includeLithotomyBody = true
        )
        // Confirm heatmap actually wrote valid [0, 1] weights into pigment channel
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        var hasHighWeight = false
        for (i in 0 until scene.blossomBodyMesh.vertexCount) {
            val p = scene.blossomBodyMesh.vertexData[i * stride + 9]
            org.junit.Assert.assertTrue("Heatmap pigment out of [0,1]: $p", p in 0f..1f)
            if (p > 0.90f) hasHighWeight = true
        }
        org.junit.Assert.assertTrue("Expected high femoral weights in diagnostic heatmap", hasHighWeight)

        // Toggle BOTH back OFF -> must restore v56 geometry AND original pigments bit-identically!
        scene.update(poseV56, includeLithotomyBody = true)
        val bodyAfter = scene.blossomBodyMesh.vertexData
        val patchAfter = scene.blossomVulvaPatchMesh.vertexData
        org.junit.Assert.assertArrayEquals("Body mesh must match v56 bit-identically after OFF->ON->OFF", bodyBefore, bodyAfter, 0f)
        org.junit.Assert.assertArrayEquals("Vulva patch must match v56 bit-identically after OFF->ON->OFF", patchBefore, patchAfter, 0f)

        // Verify session state defaults & disableAllBetaToggles()
        val session = com.example.ui.components.BlossomViewportSessionState()
        org.junit.Assert.assertTrue("betaRealismSdfThighOwnership should default ON in UI session", session.betaRealismSdfThighOwnership)
        org.junit.Assert.assertFalse("betaDiagThighWeightHeatmap should default OFF in UI session", session.betaDiagThighWeightHeatmap)
        session.betaDiagThighWeightHeatmap = true
        session.disableAllBetaToggles()
        org.junit.Assert.assertFalse(session.betaRealismSdfThighOwnership)
        org.junit.Assert.assertFalse(session.betaDiagThighWeightHeatmap)
    }
}
// AI Studio sync refresh 2026-12-22
