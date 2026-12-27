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

class BlossomV58OwnershipAuditTest {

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
    fun auditAndBenchmarkV58CleanAnatomicalThighPelvisRing() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val baseOff = VulvaDeformationState(
            betaRealismHipThighSwing = true,
            betaRealismFullFrontThigh = true,
            betaRealismDynamicCreases = false,
            betaRealismProximalMedialThighVolume = false,
            betaRealismSdfThighOwnership = true,
            betaRealismCleanSdfThighRing = false
        )
        scene.update(baseOff, includeLithotomyBody = true)
        val bRest = scene.blossomBodyMesh.vertexData.copyOf()
        val pRest = scene.blossomVulvaPatchMesh.vertexData.copyOf()
        val bCount = scene.blossomBodyMesh.vertexCount

        val restPair = BlossomLegIkRig.solveLegPairIk(
            leftSpread = 0f, rightSpread = 0f,
            leftKneeShift = 0f, rightKneeShift = 0f,
            useFullFrontThigh = true
        )
        val rf = buildRightFemurFrame(
            restPair.right.hip.x, restPair.right.hip.y, restPair.right.hip.z,
            restPair.right.knee.x, restPair.right.knee.y, restPair.right.knee.z
        )

        // 1. Circumferential 50% contour smoothness around the right upper thigh (-180..+180 deg)
        println("=== [V58 AUDIT 1] CIRCUMFERENTIAL 50% CONTOUR (v51 vs v57 vs v58 Clean Ring) ===")
        println("angle(deg) | sector      | v51 h50 | v57 h50 | v58 h50 | v58 (ax, y, z)      | rawSdf h50")
        val nBins = 18
        val v57H50 = FloatArray(nBins) { Float.NaN }
        val v58H50 = FloatArray(nBins) { Float.NaN }
        for (bi in 0 until nBins) {
            val degCenter = -180f + (bi + 0.5f) * (360f / nBins)
            val sectorName = when {
                degCenter in -25f..25f -> "ANTERIOR"
                degCenter in 25f..70f -> "ANT-LAT"
                degCenter in 70f..115f -> "LATERAL"
                degCenter in 115f..160f -> "POST-LAT"
                degCenter in -70f..-25f -> "ANT-MED"
                degCenter in -115f..-70f -> "MEDIAL"
                degCenter in -160f..-115f -> "POST-MED"
                else -> "POSTERIOR"
            }
            var bestV51Err = 9f; var bestV51H = Float.NaN
            var bestV57Err = 9f; var bestV57H = Float.NaN
            var bestV58Err = 9f; var bestV58H = Float.NaN; var v58Pt = ""
            var bestRawErr = 9f; var bestRawH = Float.NaN
            for (i in 0 until bCount) {
                val o = i * stride
                val x = bRest[o]; val y = bRest[o + 1]; val z = bRest[o + 2]
                if (x <= 0.14f || y > 1.40f || y < -2.20f) continue
                if (BlossomSdfBodyBuilder.isRestingHandOrDistalForearm(abs(x), y, z)) continue
                val dx = x - rf.hx; val dy = y - rf.hy; val dz = z - rf.hz
                val h = (dx * rf.uFx + dy * rf.uFy + dz * rf.uFz) / rf.fLen
                if (h < -0.25f || h > 0.65f) continue
                val px = dx - rf.uFx * (h * rf.fLen)
                val py = dy - rf.uFy * (h * rf.fLen)
                val pz = dz - rf.uFz * (h * rf.fLen)
                val lat = px * rf.uLatX + py * rf.uLatY + pz * rf.uLatZ
                val ant = -(px * rf.uBackX + py * rf.uBackY + pz * rf.uBackZ)
                val r = sqrt(lat * lat + ant * ant)
                if (r < 0.25f || r > 1.25f) continue
                val deg = Math.toDegrees(atan2(lat.toDouble(), ant.toDouble())).toFloat()
                var dAng = abs(deg - degCenter)
                if (dAng > 180f) dAng = 360f - dAng
                if (dAng > 11f) continue

                val w51 = BlossomSdfBodyBuilder.evaluateFullFrontThighHipWeight(x, y, z)
                val w57 = BlossomSdfBodyBuilder.evaluateSdfThighPelvisHipWeight(x, y, z)
                val w58 = BlossomSdfBodyBuilder.evaluateCleanSdfThighPelvisHipWeight(x, y, z)
                val sdfDiff = BlossomSdfBodyBuilder.evaluatePelvisVsUpperLegSdfDiff(x, y, z)

                if (abs(w51 - 0.50f) < bestV51Err) { bestV51Err = abs(w51 - 0.50f); bestV51H = h }
                if (abs(w57 - 0.50f) < bestV57Err) { bestV57Err = abs(w57 - 0.50f); bestV57H = h }
                if (abs(w58 - 0.50f) < bestV58Err) {
                    bestV58Err = abs(w58 - 0.50f); bestV58H = h
                    v58Pt = "(%.2f,%+.2f,%+.2f)".format(x, y, z)
                }
                if (abs(sdfDiff) < bestRawErr) { bestRawErr = abs(sdfDiff); bestRawH = h }
            }
            v57H50[bi] = bestV57H
            v58H50[bi] = bestV58H
            println("%+6.1f deg | %-11s | %+.3f   | %+.3f   | %+.3f   | %-19s | %+.3f".format(
                degCenter, sectorName, bestV51H, bestV57H, bestV58H, v58Pt, bestRawH
            ))
        }

        var v57MaxJump = 0f
        var v58MaxJump = 0f
        var v57Tv = 0f
        var v58Tv = 0f
        for (bi in 0 until nBins) {
            val nxt = (bi + 1) % nBins
            val j57 = abs(v57H50[nxt] - v57H50[bi])
            val j58 = abs(v58H50[nxt] - v58H50[bi])
            if (j57 > v57MaxJump) v57MaxJump = j57
            if (j58 > v58MaxJump) v58MaxJump = j58
            v57Tv += j57
            v58Tv += j58
        }
        println("CIRCUMFERENTIAL SMOOTHNESS: v57 maxJump=%.3f TV=%.3f | v58 maxJump=%.3f TV=%.3f".format(
            v57MaxJump, v57Tv, v58MaxJump, v58Tv
        ))

        // 2. Anterior-Medial groin monotonicity grid (v58 clean weight vs v57)
        println("\n=== [V58 AUDIT 2] ANTERIOR-MEDIAL GROIN SLICE (v58 w / v57 w) ===")
        val ys = floatArrayOf(0.50f, 0.25f, 0.00f, -0.20f, -0.40f, -0.60f, -0.80f, -1.00f)
        val axs = floatArrayOf(0.25f, 0.35f, 0.45f, 0.55f, 0.65f, 0.75f, 0.85f, 1.00f, 1.20f)
        print("  y \\ ax |")
        for (ax in axs) print("  ax=%.2f    |".format(ax))
        println()
        val prevW58 = FloatArray(axs.size) { -1f }
        var maxV58Reversal = 0f
        var maxV57Reversal = 0f
        val prevW57 = FloatArray(axs.size) { -1f }
        for (ty in ys) {
            print(" %+5.2f  |".format(ty))
            for (ci in axs.indices) {
                val tax = axs[ci]
                var bestD = 9f; var bestI = -1
                for (i in 0 until bCount) {
                    val o = i * stride
                    val x = bRest[o]; val y = bRest[o + 1]; val z = bRest[o + 2]
                    if (x < 0f || z < 0.22f) continue
                    val dxA = abs(x - tax); val dyA = abs(y - ty)
                    if (dxA > 0.045f || dyA > 0.065f) continue
                    val d = dxA + dyA
                    if (d < bestD) { bestD = d; bestI = i }
                }
                if (bestI >= 0) {
                    val o = bestI * stride
                    val x = bRest[o]; val y = bRest[o + 1]; val z = bRest[o + 2]
                    val w58 = BlossomSdfBodyBuilder.evaluateCleanSdfThighPelvisHipWeight(x, y, z)
                    val w57 = BlossomSdfBodyBuilder.evaluateSdfThighPelvisHipWeight(x, y, z)
                    if (prevW58[ci] >= 0f && w58 < prevW58[ci]) maxV58Reversal = max(maxV58Reversal, prevW58[ci] - w58)
                    if (prevW57[ci] >= 0f && w57 < prevW57[ci]) maxV57Reversal = max(maxV57Reversal, prevW57[ci] - w57)
                    prevW58[ci] = w58
                    prevW57[ci] = w57
                    print(" %.2f/%.2f  |".format(w58, w57))
                } else {
                    print("    ---    |")
                }
            }
            println()
        }
        println("ANTERIOR-MEDIAL DOWNWARD WEIGHT REVERSAL: v57 maxDrop=%.3f | v58 maxDrop=%.3f".format(
            maxV57Reversal, maxV58Reversal
        ))

        // 3. Stage-by-stage post-constraint audit on SYM_ADDUCT_088
        println("\n=== [V58 AUDIT 3] DOWNSTREAM CONSTRAINT STAGE IMPACT (SYM_ADDUCT_088, v58 Clean Ring) ===")
        val stageMasks = listOf(
            "NONE (pure IK)" to 0,
            "+CONTACT" to BlossomLegIkRig.STAGE_CONTACT,
            "+MIDLINE" to (BlossomLegIkRig.STAGE_CONTACT or BlossomLegIkRig.STAGE_MIDLINE),
            "+ENVELOPE" to (BlossomLegIkRig.STAGE_CONTACT or BlossomLegIkRig.STAGE_MIDLINE or BlossomLegIkRig.STAGE_ENVELOPE),
            "+MATTRESS" to (BlossomLegIkRig.STAGE_CONTACT or BlossomLegIkRig.STAGE_MIDLINE or BlossomLegIkRig.STAGE_ENVELOPE or BlossomLegIkRig.STAGE_MATTRESS),
            "ALL (+NORMALS)" to BlossomLegIkRig.STAGE_ALL
        )
        val stagePair = BlossomLegIkRig.solveLegPairIk(
            leftSpread = -0.88f, rightSpread = -0.88f,
            leftKneeShift = coupledKneeShift(-0.88f), rightKneeShift = coupledKneeShift(-0.88f),
            useFullFrontThigh = true
        )
        var prevStageData: FloatArray? = null
        val patchCacheField = VulvaAnatomySceneMesh::class.java.getDeclaredField("blossomVulvaPatchCache")
        patchCacheField.isAccessible = true
        val pCache = patchCacheField.get(scene) as BlossomSdfBodyBuilder.BlossomVulvaPatchCache
        for ((sName, sMask) in stageMasks) {
            BlossomLegIkRig.applyTwoBoneIkLegPose(
                bodyMesh = scene.blossomBodyMesh,
                toesMesh = scene.blossomToesMesh,
                nailsMesh = scene.blossomNailsMesh,
                cache = scene.blossomLegSkinCache,
                pairSol = stagePair,
                includeToesAndNails = false,
                commitBody = false,
                leftToeWiggle = 0f,
                rightToeWiggle = 0f,
                useFullFrontThigh = true,
                vulvaPatchMesh = scene.blossomVulvaPatchMesh,
                vulvaPatchCache = pCache,
                stageMask = sMask,
                useSdfThighOwnership = true,
                useCleanSdfThighRing = true
            )
            val cur = scene.blossomBodyMesh.vertexData.copyOf()
            var maxDeltaMed = 0f
            var worstMidX = Float.POSITIVE_INFINITY
            for (k in scene.blossomLegSkinCache.bodyVertIndices.indices) {
                val vi = scene.blossomLegSkinCache.bodyVertIndices[k]
                val o = vi * stride
                val rx = bRest[o]; val ry = bRest[o + 1]; val rz = bRest[o + 2]
                if (rx in 0.25f..0.85f && ry in -1.35f..0.25f && rz > -0.35f) {
                    if (prevStageData != null) {
                        val d = sqrt(
                            (cur[o] - prevStageData!![o]).let { it * it } +
                                (cur[o + 1] - prevStageData!![o + 1]).let { it * it } +
                                (cur[o + 2] - prevStageData!![o + 2]).let { it * it }
                        )
                        if (d > maxDeltaMed) maxDeltaMed = d
                    }
                }
                if (scene.blossomLegSkinCache.bodySides[k] > 0f && scene.blossomLegSkinCache.bodyIkCleanSdfOwnershipHipW[k] > 0.05f) {
                    if (cur[o] < worstMidX) worstMidX = cur[o]
                }
            }
            println("  %-16s | maxMedialDeltaFromPrev=%.4f | worstRightMidX=%+.4f".format(sName, maxDeltaMed, worstMidX))
            prevStageData = cur
        }

        // 4. Full 8-pose safety & quality benchmark (v57 vs v58 Clean Ring)
        val idxBuf = scene.blossomBodyMesh.indexBuffer
        val triCount = scene.blossomBodyMesh.indexCount / 3
        val allTris = IntArray(triCount * 3)
        idxBuf.position(0)
        for (i in allTris.indices) allTris[i] = idxBuf.get().toInt() and 0xFFFF
        idxBuf.position(0)
        val roiTriIndices = ArrayList<Int>()
        for (t in 0 until triCount) {
            val a = allTris[t * 3]; val b = allTris[t * 3 + 1]; val c = allTris[t * 3 + 2]
            val cx = (bRest[a * stride] + bRest[b * stride] + bRest[c * stride]) / 3f
            val cy = (bRest[a * stride + 1] + bRest[b * stride + 1] + bRest[c * stride + 1]) / 3f
            val cz = (bRest[a * stride + 2] + bRest[b * stride + 2] + bRest[c * stride + 2]) / 3f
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
        val keyholeVerts = ArrayList<Int>()
        for (i in 0 until bCount) {
            val o = i * stride
            val rx = bRest[o]; val ry = bRest[o + 1]; val rz = bRest[o + 2]
            if (rx in 0.35f..0.75f && ry in -1.25f..-0.40f && rz in -0.25f..0.45f) keyholeVerts.add(i)
        }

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

        data class PoseSpec(val name: String, val lSp: Float, val rSp: Float, val lK: Float, val rK: Float, val planted: Boolean, val ext: Float)
        val poses = listOf(
            PoseSpec("NEUTRAL", 0f, 0f, 0f, 0f, false, 0f),
            PoseSpec("SYM_ADDUCT_045", -0.45f, -0.45f, coupledKneeShift(-0.45f), coupledKneeShift(-0.45f), false, 0f),
            PoseSpec("SYM_ADDUCT_088", -0.88f, -0.88f, coupledKneeShift(-0.88f), coupledKneeShift(-0.88f), false, 0f),
            PoseSpec("SYM_ADDUCT_100", -1.00f, -1.00f, coupledKneeShift(-1.00f), coupledKneeShift(-1.00f), false, 0f),
            PoseSpec("ASYM_R_ADDUCT_088", 0.35f, -0.88f, 0f, coupledKneeShift(-0.88f), false, 0f),
            PoseSpec("FLEX_ADDUCT_PLANTED", -0.70f, -0.85f, -0.85f, -0.95f, true, 0f),
            PoseSpec("ABDUCT_060", 0.60f, 0.60f, 0f, 0f, false, 0f),
            PoseSpec("EXTEND_100_ADDUCT", -0.65f, -0.65f, 0f, 0f, false, 1.0f)
        )

        println("\n=== [V58 AUDIT 4] 8-POSE SAFETY & QUALITY BENCHMARK (v57 vs v58 Clean Ring) ===")
        for (p in poses) {
            val basePose = VulvaDeformationState(
                leftLegSpread = p.lSp, rightLegSpread = p.rSp,
                leftKneeShift = p.lK, rightKneeShift = p.rK,
                leftFootPlanted = p.planted, rightFootPlanted = p.planted,
                leftLegExtend = p.ext, rightLegExtend = p.ext,
                betaRealismHipThighSwing = true,
                betaRealismFullFrontThigh = true,
                betaRealismDynamicCreases = false,
                betaRealismProximalMedialThighVolume = true,
                betaRealismProximalMedialThighVolumeStrength = 0.55f,
                betaRealismProximalMedialSuperiorReach = 0.0f,
                betaRealismProximalMedialFemoralInfluence = 0.0f,
                betaRealismSdfThighOwnership = true,
                betaRealismCleanSdfThighRing = false
            )
            scene.update(basePose, includeLithotomyBody = true)
            val v57Body = scene.blossomBodyMesh.vertexData.copyOf()
            val v57Flips = countZoneFlips(v57Body)
            val (v57Inv, v57Dih) = inspectRoiWireframe(v57Body)
            var v57Kh = 0f
            for (v in keyholeVerts) v57Kh += v57Body[v * stride]
            v57Kh /= keyholeVerts.size

            val v58Pose = basePose.copy(betaRealismCleanSdfThighRing = true)
            scene.update(v58Pose, includeLithotomyBody = true)
            val v58Body = scene.blossomBodyMesh.vertexData.copyOf()
            val v58Patch = scene.blossomVulvaPatchMesh.vertexData.copyOf()
            val v58Flips = countZoneFlips(v58Body)
            val (v58Inv, v58Dih) = inspectRoiWireframe(v58Body)
            val seamGap = measureSeamDGap()
            var coreDrift = 0f
            for (i in 0 until pCache.count) {
                val po = i * stride
                val rx = pRest[po]; val ry = pRest[po + 1]
                // Strict stationary anatomical core: labia majora/minora, vestibule, perineum, anus
                val inCore = (abs(rx) <= 0.24f && ry in -0.84f..0.38f) || (abs(rx) <= 0.16f && ry in -0.96f..0.46f)
                if (inCore) {
                    val d = sqrt(
                        (v58Patch[po] - rx).let { it * it } +
                            (v58Patch[po + 1] - ry).let { it * it } +
                            (v58Patch[po + 2] - pRest[po + 2]).let { it * it }
                    )
                    if (d > coreDrift) coreDrift = d
                }
            }
            var worstMid = Float.POSITIVE_INFINITY
            val bIdx = scene.blossomLegSkinCache.bodyVertIndices
            val bSides = scene.blossomLegSkinCache.bodySides
            val bCleanW = scene.blossomLegSkinCache.bodyIkCleanSdfOwnershipHipW
            for (k in bIdx.indices) {
                if (bCleanW[k] > 0.05f) {
                    val sx = v58Body[bIdx[k] * stride] * bSides[k]
                    if (sx < worstMid) worstMid = sx
                }
            }
            var v58Kh = 0f
            for (v in keyholeVerts) v58Kh += v58Body[v * stride]
            v58Kh /= keyholeVerts.size

            println(
                "  %-20s | khX %.4f->%.4f (d=%+.4f) | flips %d->%d | roiInv %d->%d | dih %.1f->%.1f | seam %.5f | core %.5f | mid %+.4f".format(
                    p.name, v57Kh, v58Kh, v58Kh - v57Kh, v57Flips, v58Flips, v57Inv, v58Inv, v57Dih, v58Dih, seamGap, coreDrift, worstMid
                )
            )
            assertTrue("Seam D gap regression in ${p.name}: $seamGap", seamGap <= 0.001f)
            assertTrue("Core drift regression in ${p.name}: $coreDrift", coreDrift <= 1e-4f)
            val minMid = if (p.name.startsWith("ASYM_")) -0.10f else 0.015f
            assertTrue("Midline crossing regression in ${p.name}: $worstMid", worstMid >= minMid)
            assertTrue("Zone flips regression in ${p.name}: v58=$v58Flips > v57=$v57Flips", v58Flips <= v57Flips)
            assertTrue("ROI inverted faces regression in ${p.name}: v58=$v58Inv > v57=$v57Inv", v58Inv <= v57Inv)
        }

        // 5. Bit-identical v57 preservation when betaRealismCleanSdfThighRing == false
        // Return to rest first so PlantedHeelTracker's decaying exit offset from FLEX_ADDUCT_PLANTED resets cleanly
        scene.update(baseOff, includeLithotomyBody = true)
        val v57VerifyPose = VulvaDeformationState(
            leftLegSpread = -0.88f, rightLegSpread = -0.88f,
            leftKneeShift = coupledKneeShift(-0.88f), rightKneeShift = coupledKneeShift(-0.88f),
            betaRealismHipThighSwing = true,
            betaRealismFullFrontThigh = true,
            betaRealismProximalMedialThighVolume = true,
            betaRealismSdfThighOwnership = true,
            betaRealismCleanSdfThighRing = false
        )
        scene.update(v57VerifyPose, includeLithotomyBody = true)
        val snapA = scene.blossomBodyMesh.vertexData.copyOf()
        scene.update(v57VerifyPose.copy(betaRealismCleanSdfThighRing = true), includeLithotomyBody = true)
        scene.update(v57VerifyPose, includeLithotomyBody = true)
        val snapB = scene.blossomBodyMesh.vertexData.copyOf()
        var maxRevertDiff = 0f
        var worstRevertIdx = -1
        for (i in snapA.indices) {
            val d = abs(snapA[i] - snapB[i])
            if (d > maxRevertDiff) {
                maxRevertDiff = d
                worstRevertIdx = i
            }
        }
        if (maxRevertDiff > 1e-6f && worstRevertIdx >= 0) {
            val vi = worstRevertIdx / stride
            val slot = worstRevertIdx % stride
            println("REVERT DIFF: v=$vi slot=$slot pos=(%.3f,%.3f,%.3f) A=%.5f B=%.5f".format(
                bRest[vi * stride], bRest[vi * stride + 1], bRest[vi * stride + 2], snapA[worstRevertIdx], snapB[worstRevertIdx]
            ))
        }
        assertEquals("v57 toggle roundtrip must be bit-identical", 0f, maxRevertDiff, 1e-6f)

        // 6. Verify all 4 diagnostic modes & exact pigment restoration on toggle OFF
        val naturalBodyPigment = FloatArray(bCount) { scene.blossomBodyMesh.vertexData[it * stride + 9] }
        val naturalPatchPigment = FloatArray(scene.blossomVulvaPatchMesh.vertexCount) { scene.blossomVulvaPatchMesh.vertexData[it * stride + 9] }
        for (mode in 0..3) {
            scene.update(
                v57VerifyPose.copy(
                    betaRealismCleanSdfThighRing = true,
                    betaRealismProximalMedialFemoralInfluence = 0.75f,
                    betaDiagThighWeightHeatmap = true,
                    betaDiagThighWeightMode = mode
                ),
                includeLithotomyBody = true
            )
            var minV = 9f; var maxV = -9f; var midCount = 0
            for (k in scene.blossomLegSkinCache.bodyVertIndices.indices) {
                val v = scene.blossomBodyMesh.vertexData[scene.blossomLegSkinCache.bodyVertIndices[k] * stride + 9]
                if (v < minV) minV = v
                if (v > maxV) maxV = v
                if (v in 0.10f..0.90f) midCount++
            }
            println("  DIAG MODE $mode: body range=[%.3f..%.3f], transitionVerts=%d".format(minV, maxV, midCount))
            assertTrue("Diag mode $mode min out of [0,1]: $minV", minV >= -1e-5f)
            assertTrue("Diag mode $mode max out of [0,1]: $maxV", maxV <= 1.0001f)
            assertTrue("Diag mode $mode must produce non-trivial field", maxV - minV > 0.45f)
            assertTrue("Diag mode $mode must have smooth transition band", midCount > 40)
        }
        // Toggle heatmap OFF -> verify exact natural pigment restoration
        scene.update(
            v57VerifyPose.copy(
                betaRealismCleanSdfThighRing = false,
                betaRealismProximalMedialFemoralInfluence = 0.0f,
                betaDiagThighWeightHeatmap = false
            ),
            includeLithotomyBody = true
        )
        var maxPigmentErr = 0f
        for (i in 0 until bCount) {
            maxPigmentErr = max(maxPigmentErr, abs(scene.blossomBodyMesh.vertexData[i * stride + 9] - naturalBodyPigment[i]))
        }
        for (i in naturalPatchPigment.indices) {
            maxPigmentErr = max(maxPigmentErr, abs(scene.blossomVulvaPatchMesh.vertexData[i * stride + 9] - naturalPatchPigment[i]))
        }
        assertEquals("Diagnostic heatmap OFF must restore exact natural pigments", 0f, maxPigmentErr, 1e-6f)

        // Contour smoothness & monotonicity gates
        assertTrue("v58 circumferential maxJump ($v58MaxJump) must strictly beat v57 ($v57MaxJump)", v58MaxJump < v57MaxJump * 0.50f)
        assertTrue("v58 circumferential TV ($v58Tv) must strictly beat v57 ($v57Tv)", v58Tv < v57Tv * 0.70f)
        assertTrue("v58 anterior-medial downward weight reversal ($maxV58Reversal) must stay tiny (<0.05)", maxV58Reversal < 0.05f)
    }
}
// AI Studio sync refresh 2026-12-22
