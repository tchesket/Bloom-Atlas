package com.example

import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * v51.0 Quantitative Geometry Audit — measures ACTUAL posed triangles, Seam D separation
 * (vertex, edge midpoint, triangle interior), vBodyBindHole discard cliffs, triangle
 * inversions/compression/altitude, normal-vs-geometric-face alignment, and oblique inferior
 * raycast mesh identification BEFORE modifying deformation code.
 */
class BlossomV51GeometryAuditTest {

    private fun closestPointOnTriangleSq(
        px: Float, py: Float, pz: Float,
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        cx: Float, cy: Float, cz: Float,
        outClosest: FloatArray
    ): Float {
        val abx = bx - ax; val aby = by - ay; val abz = bz - az
        val acx = cx - ax; val acy = cy - ay; val acz = cz - az
        val apx = px - ax; val apy = py - ay; val apz = pz - az
        val d1 = abx * apx + aby * apy + abz * apz
        val d2 = acx * apx + acy * apy + acz * apz
        if (d1 <= 0f && d2 <= 0f) {
            outClosest[0] = ax; outClosest[1] = ay; outClosest[2] = az
            return apx * apx + apy * apy + apz * apz
        }
        val bpx = px - bx; val bpy = py - by; val bpz = pz - bz
        val d3 = abx * bpx + aby * bpy + abz * bpz
        val d4 = acx * bpx + acy * bpy + acz * bpz
        if (d3 >= 0f && d4 <= d3) {
            outClosest[0] = bx; outClosest[1] = by; outClosest[2] = bz
            return bpx * bpx + bpy * bpy + bpz * bpz
        }
        val vc = d1 * d4 - d3 * d2
        if (vc <= 0f && d1 >= 0f && d3 <= 0f) {
            val v = d1 / (d1 - d3).coerceAtLeast(1e-8f)
            val qx = ax + abx * v; val qy = ay + aby * v; val qz = az + abz * v
            outClosest[0] = qx; outClosest[1] = qy; outClosest[2] = qz
            val dx = qx - px; val dy = qy - py; val dz = qz - pz
            return dx * dx + dy * dy + dz * dz
        }
        val cpx = px - cx; val cpy = py - cy; val cpz = pz - cz
        val d5 = abx * cpx + aby * cpy + abz * cpz
        val d6 = acx * cpx + acy * cpy + acz * cpz
        if (d6 >= 0f && d5 <= d6) {
            outClosest[0] = cx; outClosest[1] = cy; outClosest[2] = cz
            return cpx * cpx + cpy * cpy + cpz * cpz
        }
        val vb = d5 * d2 - d1 * d6
        if (vb <= 0f && d2 >= 0f && d6 <= 0f) {
            val w = d2 / (d2 - d6).coerceAtLeast(1e-8f)
            val qx = ax + acx * w; val qy = ay + acy * w; val qz = az + acz * w
            outClosest[0] = qx; outClosest[1] = qy; outClosest[2] = qz
            val dx = qx - px; val dy = qy - py; val dz = qz - pz
            return dx * dx + dy * dy + dz * dz
        }
        val va = d3 * d6 - d5 * d4
        if (va <= 0f && (d4 - d3) >= 0f && (d5 - d6) >= 0f) {
            val w = (d4 - d3) / ((d4 - d3) + (d5 - d6)).coerceAtLeast(1e-8f)
            val qx = bx + (cx - bx) * w; val qy = by + (cy - by) * w; val qz = bz + (cz - bz) * w
            outClosest[0] = qx; outClosest[1] = qy; outClosest[2] = qz
            val dx = qx - px; val dy = qy - py; val dz = qz - pz
            return dx * dx + dy * dy + dz * dz
        }
        val denom = 1f / (va + vb + vc).coerceAtLeast(1e-8f)
        val v = vb * denom
        val w = vc * denom
        val qx = ax + abx * v + acx * w
        val qy = ay + aby * v + acy * w
        val qz = az + abz * v + acz * w
        outClosest[0] = qx; outClosest[1] = qy; outClosest[2] = qz
        val dx = qx - px; val dy = qy - py; val dz = qz - pz
        return dx * dx + dy * dy + dz * dz
    }

    private fun triAreaAndNormal(
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        cx: Float, cy: Float, cz: Float,
        outN: FloatArray
    ): Float {
        val e1x = bx - ax; val e1y = by - ay; val e1z = bz - az
        val e2x = cx - ax; val e2y = cy - ay; val e2z = cz - az
        val nx = e1y * e2z - e1z * e2y
        val ny = e1z * e2x - e1x * e2z
        val nz = e1x * e2y - e1y * e2x
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        if (len > 1e-8f) {
            outN[0] = nx / len; outN[1] = ny / len; outN[2] = nz / len
        } else {
            outN[0] = 0f; outN[1] = 0f; outN[2] = 0f
        }
        return 0.5f * len
    }

    @Test
    fun auditCurrentMainPelvisAndInnerThighGeometry() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val baseState = VulvaDeformationState(betaRealismHipThighSwing = true, betaRealismFullFrontThigh = true)
        scene.update(baseState, includeLithotomyBody = true)

        val bodyCount = scene.blossomBodyMesh.vertexCount
        val bodyRest = scene.blossomBodyMesh.vertexData.copyOf()
        val bodyIdxBuf = scene.blossomBodyMesh.indexBuffer
        val bodyTriCount = scene.blossomBodyMesh.indexCount / 3
        val bodyTris = IntArray(bodyTriCount * 3)
        bodyIdxBuf.position(0)
        for (i in bodyTris.indices) bodyTris[i] = bodyIdxBuf.get().toInt() and 0xFFFF
        bodyIdxBuf.position(0)

        val patchCount = scene.blossomVulvaPatchMesh.vertexCount
        val patchRest = scene.blossomVulvaPatchMesh.vertexData.copyOf()
        val patchIdxBuf = scene.blossomVulvaPatchMesh.indexBuffer
        val patchTriCount = scene.blossomVulvaPatchMesh.indexCount / 3
        val patchTris = IntArray(patchTriCount * 3)
        patchIdxBuf.position(0)
        for (i in patchTris.indices) patchTris[i] = patchIdxBuf.get().toInt() and 0xFFFF
        patchIdxBuf.position(0)

        val bindHole = scene.blossomBodyBindHoleData

        // 1. Inspect rest-pose vBodyBindHole discard boundary around the anus / lower pelvis (y < -0.60)
        var holeNzCrossTris = 0
        var holeNzCrossRecessedTris = 0
        var minCrossY = Float.POSITIVE_INFINITY
        var maxCrossY = Float.NEGATIVE_INFINITY
        var worstCrossInfo = ""
        var worstCrossZDiff = 0f
        for (t in 0 until bodyTriCount) {
            val a = bodyTris[t * 3]; val b = bodyTris[t * 3 + 1]; val c = bodyTris[t * 3 + 2]
            fun isHole(v: Int): Boolean {
                val h = v * 4
                val ox = bindHole[h]; val oy = bindHole[h + 1]; val hz = bindHole[h + 2]; val hw = bindHole[h + 3]
                val r = sqrt(ox * ox + oy * oy)
                return hz > -0.92f && hw > 0.04f && r < 0.89f
            }
            val ha = isHole(a); val hb = isHole(b); val hc = isHole(c)
            if ((ha || hb || hc) && !(ha && hb && hc)) {
                val ay = bodyRest[a * stride + 1]; val by = bodyRest[b * stride + 1]; val cy = bodyRest[c * stride + 1]
                val avgY = (ay + by + cy) / 3f
                val avgX = (bodyRest[a * stride] + bodyRest[b * stride] + bodyRest[c * stride]) / 3f
                val avgZ = (bodyRest[a * stride + 2] + bodyRest[b * stride + 2] + bodyRest[c * stride + 2]) / 3f
                val minNz = min(bindHole[a * 4 + 3], min(bindHole[b * 4 + 3], bindHole[c * 4 + 3]))
                val maxNz = max(bindHole[a * 4 + 3], max(bindHole[b * 4 + 3], bindHole[c * 4 + 3]))
                if (minNz <= 0.04f && maxNz > 0.04f && avgY < -0.55f) {
                    holeNzCrossTris++
                    if (avgY < minCrossY) minCrossY = avgY
                    if (avgY > maxCrossY) maxCrossY = avgY
                    val sdf = BlossomSdfBodyBuilder.evaluateBodySdf(avgX, avgY, avgZ, betaShortPerineum = true, betaSoftButtockTable = true)
                    if (abs(sdf) > 0.015f) {
                        holeNzCrossRecessedTris++
                        if (abs(sdf) > worstCrossZDiff) {
                            worstCrossZDiff = abs(sdf)
                            worstCrossInfo = "pos=(%.3f,%.3f,%.3f) sdf=%.4f nz=[%.3f..%.3f]".format(avgX, avgY, avgZ, sdf, minNz, maxNz)
                        }
                    }
                }
            }
        }
        println("AUDIT_HOLE_NZ_CLIFF crossTris=$holeNzCrossTris recessedTris=$holeNzCrossRecessedTris yRange=[$minCrossY..$maxCrossY] worst=$worstCrossInfo")

        // 2. Inspect bottom of vulva patch (y < -0.75) vs body mesh at rest
        val patchCache = BlossomSdfBodyBuilder.buildVulvaPatchCache()
        var bottomEdgeCount = 0
        var bottomEdgeMaxGap = 0f
        var bottomEdgeWorst = ""
        val pelvicBodyTris = ArrayList<Int>()
        for (t in 0 until bodyTriCount) {
            val a = bodyTris[t * 3]; val b = bodyTris[t * 3 + 1]; val c = bodyTris[t * 3 + 2]
            val avgX = (bodyRest[a * stride] + bodyRest[b * stride] + bodyRest[c * stride]) / 3f
            val avgY = (bodyRest[a * stride + 1] + bodyRest[b * stride + 1] + bodyRest[c * stride + 1]) / 3f
            if (abs(avgX) < 1.35f && avgY in -1.90f..1.20f) pelvicBodyTris.add(t)
        }
        val tmpClosest = FloatArray(3)
        for (i in 0 until patchCount) {
            val er = patchCache.edgeR[i]
            val o = i * stride
            val px = patchRest[o]; val py = patchRest[o + 1]; val pz = patchRest[o + 2]
            if (er >= 0.96f && py < -0.70f) {
                bottomEdgeCount++
                var bestD2 = Float.POSITIVE_INFINITY
                var bestPt = ""
                for (t in pelvicBodyTris) {
                    val a = bodyTris[t * 3]; val b = bodyTris[t * 3 + 1]; val c = bodyTris[t * 3 + 2]
                    val d2 = closestPointOnTriangleSq(
                        px, py, pz,
                        bodyRest[a * stride], bodyRest[a * stride + 1], bodyRest[a * stride + 2],
                        bodyRest[b * stride], bodyRest[b * stride + 1], bodyRest[b * stride + 2],
                        bodyRest[c * stride], bodyRest[c * stride + 1], bodyRest[c * stride + 2],
                        tmpClosest
                    )
                    if (d2 < bestD2) {
                        bestD2 = d2
                        bestPt = "body(%.3f,%.3f,%.3f)".format(tmpClosest[0], tmpClosest[1], tmpClosest[2])
                    }
                }
                val d = sqrt(bestD2)
                if (d > bottomEdgeMaxGap) {
                    bottomEdgeMaxGap = d
                    bottomEdgeWorst = "patch(%.3f,%.3f,%.3f) er=%.3f -> %s gap=%.4f".format(px, py, pz, er, bestPt, d)
                }
            }
        }
        println("AUDIT_REST_BOTTOM_PATCH count=$bottomEdgeCount maxGap=%.4f worst=%s".format(bottomEdgeMaxGap, bottomEdgeWorst))

        // 3. Audit poses: Rest, Wide, Asym, Squeeze -0.55, Deep Squeeze -0.88, Peak -1.00, Glute Pull + Asym
        data class AuditPose(val name: String, val state: VulvaDeformationState)
        val poses = listOf(
            AuditPose("REST", baseState),
            AuditPose("WIDE_085", baseState.copy(leftLegSpread = 0.85f, rightLegSpread = 0.85f)),
            AuditPose("ASYM_R_WIDE", baseState.copy(leftLegSpread = -0.15f, rightLegSpread = 0.85f)),
            AuditPose("SQUEEZE_055", baseState.copy(leftLegSpread = -0.55f, rightLegSpread = -0.55f)),
            AuditPose("SQUEEZE_088", baseState.copy(leftLegSpread = -0.88f, rightLegSpread = -0.88f)),
            AuditPose("PEAK_100", baseState.copy(leftLegSpread = -1.00f, rightLegSpread = -1.00f)),
            AuditPose("PLANTED_SHIFT", baseState.copy(leftLegSpread = 0.10f, rightLegSpread = 0.10f, leftFootPlanted = true, rightFootPlanted = true, leftKneeShift = -0.75f, rightKneeShift = 0.75f)),
            AuditPose("GLUTE_AND_WIDE", baseState.copy(leftLegSpread = 0.70f, rightLegSpread = 0.70f, leftGluteX = 0.85f, rightGluteX = -0.85f))
        )

        val nRest = FloatArray(3)
        val nPose = FloatArray(3)
        for (ap in poses) {
            scene.update(ap.state, includeLithotomyBody = true)
            val bData = scene.blossomBodyMesh.vertexData
            val pData = scene.blossomVulvaPatchMesh.vertexData

            // A. Seam D vertex & edge-midpoint separation (patch outer skirt edgeR >= 0.94 vs pelvic body triangles)
            var maxVertGap = 0f
            var sumVertGapSq = 0.0
            var vertSamples = 0
            var worstVertInfo = ""
            var maxMidGap = 0f
            var worstMidInfo = ""
            var maxSignedSep = 0f
            var minSignedSep = 0f

            for (i in 0 until patchCount) {
                val er = patchCache.edgeR[i]
                if (er < 0.94f) continue
                val o = i * stride
                val px = pData[o]; val py = pData[o + 1]; val pz = pData[o + 2]
                val pnx = pData[o + 3]; val pny = pData[o + 4]; val pnz = pData[o + 5]
                var bestD2 = Float.POSITIVE_INFINITY
                var bestCx = 0f; var bestCy = 0f; var bestCz = 0f
                for (t in pelvicBodyTris) {
                    val a = bodyTris[t * 3]; val b = bodyTris[t * 3 + 1]; val c = bodyTris[t * 3 + 2]
                    val d2 = closestPointOnTriangleSq(
                        px, py, pz,
                        bData[a * stride], bData[a * stride + 1], bData[a * stride + 2],
                        bData[b * stride], bData[b * stride + 1], bData[b * stride + 2],
                        bData[c * stride], bData[c * stride + 1], bData[c * stride + 2],
                        tmpClosest
                    )
                    if (d2 < bestD2) {
                        bestD2 = d2
                        bestCx = tmpClosest[0]; bestCy = tmpClosest[1]; bestCz = tmpClosest[2]
                    }
                }
                val d = sqrt(bestD2)
                val signed = (px - bestCx) * pnx + (py - bestCy) * pny + (pz - bestCz) * pnz
                if (signed > maxSignedSep) maxSignedSep = signed
                if (signed < minSignedSep) minSignedSep = signed
                sumVertGapSq += d * d
                vertSamples++
                if (d > maxVertGap) {
                    maxVertGap = d
                    worstVertInfo = "p(%.3f,%.3f,%.3f)->b(%.3f,%.3f,%.3f) s=%.4f w=%.2f".format(
                        px, py, pz, bestCx, bestCy, bestCz, signed,
                        BlossomSdfBodyBuilder.evaluateFullFrontThighHipWeight(patchRest[o], patchRest[o + 1], patchRest[o + 2])
                    )
                }
            }
            val rmsVertGap = sqrt(sumVertGapSq / vertSamples.coerceAtLeast(1)).toFloat()

            // Edge midpoint error on outer seam triangles
            for (t in 0 until patchTriCount) {
                val a = patchTris[t * 3]; val b = patchTris[t * 3 + 1]; val c = patchTris[t * 3 + 2]
                if (patchCache.edgeR[a] < 0.94f && patchCache.edgeR[b] < 0.94f && patchCache.edgeR[c] < 0.94f) continue
                val mx = (pData[a * stride] + pData[b * stride] + pData[c * stride]) / 3f
                val my = (pData[a * stride + 1] + pData[b * stride + 1] + pData[c * stride + 1]) / 3f
                val mz = (pData[a * stride + 2] + pData[b * stride + 2] + pData[c * stride + 2]) / 3f
                var bestD2 = Float.POSITIVE_INFINITY
                for (bt in pelvicBodyTris) {
                    val ba = bodyTris[bt * 3]; val bb = bodyTris[bt * 3 + 1]; val bc = bodyTris[bt * 3 + 2]
                    val d2 = closestPointOnTriangleSq(
                        mx, my, mz,
                        bData[ba * stride], bData[ba * stride + 1], bData[ba * stride + 2],
                        bData[bb * stride], bData[bb * stride + 1], bData[bb * stride + 2],
                        bData[bc * stride], bData[bc * stride + 1], bData[bc * stride + 2],
                        tmpClosest
                    )
                    if (d2 < bestD2) bestD2 = d2
                }
                val d = sqrt(bestD2)
                if (d > maxMidGap) {
                    maxMidGap = d
                    worstMidInfo = "triCenter(%.3f,%.3f,%.3f) d=%.4f".format(mx, my, mz, d)
                }
            }

            // B. Triangle distortion, flips, compression, altitude & normal-vs-face alignment on BODY (pelvic/upper-thigh zone)
            var bodyFlips = 0
            var bodyMinAreaRatio = Float.POSITIVE_INFINITY
            var bodyMaxAreaRatio = 0f
            var bodyMinNormFaceDot = 1f
            var bodySevereComp = 0
            var bodyWorstInfo = ""
            var bodyWorstNormInfo = ""
            for (t in pelvicBodyTris) {
                val a = bodyTris[t * 3]; val b = bodyTris[t * 3 + 1]; val c = bodyTris[t * 3 + 2]
                val area0 = triAreaAndNormal(
                    bodyRest[a * stride], bodyRest[a * stride + 1], bodyRest[a * stride + 2],
                    bodyRest[b * stride], bodyRest[b * stride + 1], bodyRest[b * stride + 2],
                    bodyRest[c * stride], bodyRest[c * stride + 1], bodyRest[c * stride + 2],
                    nRest
                )
                if (area0 < 1e-6f) continue
                val area1 = triAreaAndNormal(
                    bData[a * stride], bData[a * stride + 1], bData[a * stride + 2],
                    bData[b * stride], bData[b * stride + 1], bData[b * stride + 2],
                    bData[c * stride], bData[c * stride + 1], bData[c * stride + 2],
                    nPose
                )
                val ratio = area1 / area0
                if (ratio < bodyMinAreaRatio) {
                    bodyMinAreaRatio = ratio
                    val cx = (bData[a * stride] + bData[b * stride] + bData[c * stride]) / 3f
                    val cy = (bData[a * stride + 1] + bData[b * stride + 1] + bData[c * stride + 1]) / 3f
                    val cz = (bData[a * stride + 2] + bData[b * stride + 2] + bData[c * stride + 2]) / 3f
                    bodyWorstInfo = "ratio=%.3f@(%.2f,%.2f,%.2f)".format(ratio, cx, cy, cz)
                }
                if (ratio > bodyMaxAreaRatio) bodyMaxAreaRatio = ratio
                if (ratio < 0.20f) bodySevereComp++

                // Compare geometric face normal vs average vertex normal (catches inverted triangles AND shading-normal kinks!)
                val avgNx = (bData[a * stride + 3] + bData[b * stride + 3] + bData[c * stride + 3]) / 3f
                val avgNy = (bData[a * stride + 4] + bData[b * stride + 4] + bData[c * stride + 4]) / 3f
                val avgNz = (bData[a * stride + 5] + bData[b * stride + 5] + bData[c * stride + 5]) / 3f
                val nLen = sqrt(avgNx * avgNx + avgNy * avgNy + avgNz * avgNz).coerceAtLeast(1e-5f)
                val nfDot = (nPose[0] * avgNx + nPose[1] * avgNy + nPose[2] * avgNz) / nLen
                if (nfDot < 0f) bodyFlips++
                if (nfDot < bodyMinNormFaceDot) {
                    bodyMinNormFaceDot = nfDot
                    val cx = (bData[a * stride] + bData[b * stride] + bData[c * stride]) / 3f
                    val cy = (bData[a * stride + 1] + bData[b * stride + 1] + bData[c * stride + 1]) / 3f
                    val cz = (bData[a * stride + 2] + bData[b * stride + 2] + bData[c * stride + 2]) / 3f
                    bodyWorstNormInfo = "dot=%.3f@(%.2f,%.2f,%.2f)".format(nfDot, cx, cy, cz)
                }
            }

            // C. Triangle distortion & flips on PATCH
            var patchFlips = 0
            var patchMinAreaRatio = Float.POSITIVE_INFINITY
            var patchMaxAreaRatio = 0f
            var patchMinNormFaceDot = 1f
            var patchWorstInfo = ""
            for (t in 0 until patchTriCount) {
                val a = patchTris[t * 3]; val b = patchTris[t * 3 + 1]; val c = patchTris[t * 3 + 2]
                val area0 = triAreaAndNormal(
                    patchRest[a * stride], patchRest[a * stride + 1], patchRest[a * stride + 2],
                    patchRest[b * stride], patchRest[b * stride + 1], patchRest[b * stride + 2],
                    patchRest[c * stride], patchRest[c * stride + 1], patchRest[c * stride + 2],
                    nRest
                )
                if (area0 < 1e-7f) continue
                val area1 = triAreaAndNormal(
                    pData[a * stride], pData[a * stride + 1], pData[a * stride + 2],
                    pData[b * stride], pData[b * stride + 1], pData[b * stride + 2],
                    pData[c * stride], pData[c * stride + 1], pData[c * stride + 2],
                    nPose
                )
                val ratio = area1 / area0
                if (ratio < patchMinAreaRatio) {
                    patchMinAreaRatio = ratio
                    val cx = (pData[a * stride] + pData[b * stride] + pData[c * stride]) / 3f
                    val cy = (pData[a * stride + 1] + pData[b * stride + 1] + pData[c * stride + 1]) / 3f
                    val cz = (pData[a * stride + 2] + pData[b * stride + 2] + pData[c * stride + 2]) / 3f
                    patchWorstInfo = "ratio=%.3f@(%.2f,%.2f,%.2f)".format(ratio, cx, cy, cz)
                }
                if (ratio > patchMaxAreaRatio) patchMaxAreaRatio = ratio
                val avgNx = (pData[a * stride + 3] + pData[b * stride + 3] + pData[c * stride + 3]) / 3f
                val avgNy = (pData[a * stride + 4] + pData[b * stride + 4] + pData[c * stride + 4]) / 3f
                val avgNz = (pData[a * stride + 5] + pData[b * stride + 5] + pData[c * stride + 5]) / 3f
                val nLen = sqrt(avgNx * avgNx + avgNy * avgNy + avgNz * avgNz).coerceAtLeast(1e-5f)
                val nfDot = (nPose[0] * avgNx + nPose[1] * avgNy + nPose[2] * avgNz) / nLen
                if (nfDot < 0f) patchFlips++
                if (nfDot < patchMinNormFaceDot) patchMinNormFaceDot = nfDot
            }

            println(
                "AUDIT_POSE [%-14s] seamMax=%.4f seamRms=%.4f triMidMax=%.4f signed=[%.4f..%.4f] | BODY flips=%d comp<0.2=%d area=[%.3f..%.2f](%s) nfDot=%.3f(%s) | PATCH flips=%d area=[%.3f..%.2f](%s) nfDot=%.3f | worstSeam=%s".format(
                    ap.name, maxVertGap, rmsVertGap, maxMidGap, minSignedSep, maxSignedSep,
                    bodyFlips, bodySevereComp, bodyMinAreaRatio, bodyMaxAreaRatio, bodyWorstInfo,
                    bodyMinNormFaceDot, bodyWorstNormInfo,
                    patchFlips, patchMinAreaRatio, patchMaxAreaRatio, patchWorstInfo, patchMinNormFaceDot,
                    worstVertInfo
                )
            )
        }
    }

    @Test
    fun diagnoseExactArtifactsAndStageIsolation() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val baseState = VulvaDeformationState(betaRealismHipThighSwing = true, betaRealismFullFrontThigh = true)
        scene.update(baseState, includeLithotomyBody = true)

        val bodyRest = scene.blossomBodyMesh.vertexData.copyOf()
        val bodyIdxBuf = scene.blossomBodyMesh.indexBuffer
        val bodyTriCount = scene.blossomBodyMesh.indexCount / 3
        val bodyTris = IntArray(bodyTriCount * 3)
        bodyIdxBuf.position(0)
        for (i in bodyTris.indices) bodyTris[i] = bodyIdxBuf.get().toInt() and 0xFFFF
        bodyIdxBuf.position(0)

        val patchRest = scene.blossomVulvaPatchMesh.vertexData.copyOf()
        val patchIdxBuf = scene.blossomVulvaPatchMesh.indexBuffer
        val patchTriCount = scene.blossomVulvaPatchMesh.indexCount / 3
        val patchTris = IntArray(patchTriCount * 3)
        patchIdxBuf.position(0)
        for (i in patchTris.indices) patchTris[i] = patchIdxBuf.get().toInt() and 0xFFFF
        patchIdxBuf.position(0)
        val patchCache = BlossomSdfBodyBuilder.buildVulvaPatchCache()
        val bindHole = scene.blossomBodyBindHoleData

        // 1. Pinpoint WHERE the 447 flipped patch triangles are at REST
        val nPose = FloatArray(3)
        var minFlipX = Float.POSITIVE_INFINITY; var maxFlipX = Float.NEGATIVE_INFINITY
        var minFlipY = Float.POSITIVE_INFINITY; var maxFlipY = Float.NEGATIVE_INFINITY
        var minFlipEr = Float.POSITIVE_INFINITY; var maxFlipEr = Float.NEGATIVE_INFINITY
        var flipSamples = 0
        val flipExamples = ArrayList<String>()
        for (t in 0 until patchTriCount) {
            val a = patchTris[t * 3]; val b = patchTris[t * stride.coerceAtMost(1) * 0 + t * 3 + 1]; val c = patchTris[t * 3 + 2]
            triAreaAndNormal(
                patchRest[a * stride], patchRest[a * stride + 1], patchRest[a * stride + 2],
                patchRest[b * stride], patchRest[b * stride + 1], patchRest[b * stride + 2],
                patchRest[c * stride], patchRest[c * stride + 1], patchRest[c * stride + 2],
                nPose
            )
            val avgNx = (patchRest[a * stride + 3] + patchRest[b * stride + 3] + patchRest[c * stride + 3]) / 3f
            val avgNy = (patchRest[a * stride + 4] + patchRest[b * stride + 4] + patchRest[c * stride + 4]) / 3f
            val avgNz = (patchRest[a * stride + 5] + patchRest[b * stride + 5] + patchRest[c * stride + 5]) / 3f
            val nLen = sqrt(avgNx * avgNx + avgNy * avgNy + avgNz * avgNz).coerceAtLeast(1e-5f)
            val nfDot = (nPose[0] * avgNx + nPose[1] * avgNy + nPose[2] * avgNz) / nLen
            if (nfDot < 0f) {
                val cx = (patchRest[a * stride] + patchRest[b * stride] + patchRest[c * stride]) / 3f
                val cy = (patchRest[a * stride + 1] + patchRest[b * stride + 1] + patchRest[c * stride + 1]) / 3f
                val cz = (patchRest[a * stride + 2] + patchRest[b * stride + 2] + patchRest[c * stride + 2]) / 3f
                val er = (patchCache.edgeR[a] + patchCache.edgeR[b] + patchCache.edgeR[c]) / 3f
                minFlipX = min(minFlipX, cx); maxFlipX = max(maxFlipX, cx)
                minFlipY = min(minFlipY, cy); maxFlipY = max(maxFlipY, cy)
                minFlipEr = min(minFlipEr, er); maxFlipEr = max(maxFlipEr, er)
                if (flipExamples.size < 8) {
                    flipExamples.add("(%.3f,%.3f,%.3f,er=%.3f,dot=%.2f)".format(cx, cy, cz, er, nfDot))
                }
                flipSamples++
            }
        }
        println("DIAG_PATCH_FLIPS count=$flipSamples x=[%.3f..%.3f] y=[%.3f..%.3f] er=[%.3f..%.3f] ex=%s".format(
            minFlipX, maxFlipX, minFlipY, maxFlipY, minFlipEr, maxFlipEr, flipExamples.joinToString(" ")
        ))

        // 2. Pinpoint WHERE triMidMax = 0.0216 occurs at REST
        val pelvicBodyTris = ArrayList<Int>()
        for (t in 0 until bodyTriCount) {
            val a = bodyTris[t * 3]; val b = bodyTris[t * 3 + 1]; val c = bodyTris[t * 3 + 2]
            val avgX = (bodyRest[a * stride] + bodyRest[b * stride] + bodyRest[c * stride]) / 3f
            val avgY = (bodyRest[a * stride + 1] + bodyRest[b * stride + 1] + bodyRest[c * stride + 1]) / 3f
            if (abs(avgX) < 1.35f && avgY in -1.90f..1.20f) pelvicBodyTris.add(t)
        }
        val tmpClosest = FloatArray(3)
        val worstMids = ArrayList<Pair<Float, String>>()
        for (t in 0 until patchTriCount) {
            val a = patchTris[t * 3]; val b = patchTris[t * 3 + 1]; val c = patchTris[t * 3 + 2]
            if (patchCache.edgeR[a] < 0.94f && patchCache.edgeR[b] < 0.94f && patchCache.edgeR[c] < 0.94f) continue
            val mx = (patchRest[a * stride] + patchRest[b * stride] + patchRest[c * stride]) / 3f
            val my = (patchRest[a * stride + 1] + patchRest[b * stride + 1] + patchRest[c * stride + 1]) / 3f
            val mz = (patchRest[a * stride + 2] + patchRest[b * stride + 2] + patchRest[c * stride + 2]) / 3f
            var bestD2 = Float.POSITIVE_INFINITY
            for (bt in pelvicBodyTris) {
                val ba = bodyTris[bt * 3]; val bb = bodyTris[bt * 3 + 1]; val bc = bodyTris[bt * 3 + 2]
                val d2 = closestPointOnTriangleSq(
                    mx, my, mz,
                    bodyRest[ba * stride], bodyRest[ba * stride + 1], bodyRest[ba * stride + 2],
                    bodyRest[bb * stride], bodyRest[bb * stride + 1], bodyRest[bb * stride + 2],
                    bodyRest[bc * stride], bodyRest[bc * stride + 1], bodyRest[bc * stride + 2],
                    tmpClosest
                )
                if (d2 < bestD2) bestD2 = d2
            }
            val d = sqrt(bestD2)
            if (d > 0.008f) {
                worstMids.add(d to "er=(%.2f,%.2f,%.2f) pos=(%.3f,%.3f,%.3f) d=%.4f".format(
                    patchCache.edgeR[a], patchCache.edgeR[b], patchCache.edgeR[c], mx, my, mz, d
                ))
            }
        }
        worstMids.sortByDescending { it.first }
        println("DIAG_REST_TRI_MID_GAPS over0.008=${worstMids.size} top5=${worstMids.take(5).joinToString(" | ") { it.second }}")

        // 3. Inspect EVERY triangle in bodyRest around the sub-anal / inner-posterior thigh junction
        //    (x in -0.85..0.85, y in -1.55..-0.75, z in -1.05..-0.10) — check rest silhouette step/shelf & hole-cliff!
        println("DIAG_SUBANAL_PROFILE (rest body surface Z/Y slice at x = 0.00, 0.20, 0.35, 0.50, 0.65, 0.80):")
        for (xq in floatArrayOf(0.00f, 0.20f, 0.35f, 0.50f, 0.65f, 0.80f)) {
            val sb = StringBuilder("  x=%.2f:".format(xq))
            for (yq in floatArrayOf(-0.75f, -0.85f, -0.95f, -1.05f, -1.15f, -1.25f, -1.35f, -1.50f)) {
                var minZ = Float.POSITIVE_INFINITY
                var maxZ = Float.NEGATIVE_INFINITY
                var maxW = 0f
                for (v in 0 until scene.blossomBodyMesh.vertexCount) {
                    val o = v * stride
                    val vx = bodyRest[o]; val vy = bodyRest[o + 1]; val vz = bodyRest[o + 2]
                    if (abs(vx - xq) < 0.06f && abs(vy - yq) < 0.06f) {
                        if (vz < minZ) minZ = vz
                        if (vz > maxZ) maxZ = vz
                        val w = BlossomSdfBodyBuilder.evaluateFullFrontThighHipWeight(vx, vy, vz)
                        if (w > maxW) maxW = w
                    }
                }
                if (minZ <= maxZ) {
                    sb.append(" y=%.2f[z=%.2f..%.2f,w=%.2f]".format(yq, minZ, maxZ, maxW))
                } else {
                    sb.append(" y=%.2f[GAP]".format(yq))
                }
            }
            println(sb.toString())
        }

        // 4. Inspect EXACT silhouette from an oblique inferior view matching Screenshot_20261130_204205:
        //    Compare REST vs WIDE_085 vs ASYM_R_WIDE vs SQUEEZE_055 on the body mesh & patch mesh!
        //    Check where triangles in the lower-inner thigh (x in -0.95..-0.15, y in -1.65..-0.70) show a sharp
        //    step in Y(x) or Z(x) along the lower silhouette border!
        for ((label, st) in listOf(
            "REST" to baseState,
            "WIDE_085" to baseState.copy(leftLegSpread = 0.85f, rightLegSpread = 0.85f),
            "SQUEEZE_055" to baseState.copy(leftLegSpread = -0.55f, rightLegSpread = -0.55f),
            "FULL_FRONT_OFF_WIDE" to baseState.copy(betaRealismFullFrontThigh = false, leftLegSpread = 0.85f, rightLegSpread = 0.85f)
        )) {
            scene.update(st, includeLithotomyBody = true)
            val bData = scene.blossomBodyMesh.vertexData
            // Inspect posterior-inferior underside profile along x = 0.0..1.0 (min Y for z < -0.25, and min Z for y in -1.35..-0.75)
            val sb = StringBuilder("DIAG_UNDERSIDE [%-19s]".format(label))
            for (xi in 0..10) {
                val x0 = xi * 0.08f
                val x1 = x0 + 0.08f
                var minYInBand = Float.POSITIVE_INFINITY
                var minYRestX = 0f; var minYRestY = 0f; var minYRestZ = 0f; var minYW = 0f
                for (v in 0 until scene.blossomBodyMesh.vertexCount) {
                    val o = v * stride
                    val px = bData[o]; val py = bData[o + 1]; val pz = bData[o + 2]
                    // Look at underside surface visible from below-front (z in -0.95..-0.15, y in -1.55..-0.60)
                    if (px in x0..x1 && py in -1.55f..-0.60f && pz in -0.95f..-0.15f) {
                        if (py < minYInBand) {
                            minYInBand = py
                            minYRestX = bodyRest[o]; minYRestY = bodyRest[o + 1]; minYRestZ = bodyRest[o + 2]
                            minYW = BlossomSdfBodyBuilder.evaluateFullFrontThighHipWeight(minYRestX, minYRestY, minYRestZ)
                        }
                    }
                }
                if (minYInBand < 0f) {
                    sb.append(" x=%.2f->y=%.2f(w=%.2f)".format(x0 + 0.04f, minYInBand, minYW))
                } else {
                    sb.append(" x=%.2f->NONE".format(x0 + 0.04f))
                }
            }
            println(sb.toString())
        }

        // 5. Inspect the 16 flipped BODY triangles in PEAK_100: EXACT rest pos, posed pos, wHip, & stage isolation!
        scene.update(baseState.copy(leftLegSpread = -1.00f, rightLegSpread = -1.00f), includeLithotomyBody = true)
        val bPeak = scene.blossomBodyMesh.vertexData
        val flipList = ArrayList<String>()
        for (t in pelvicBodyTris) {
            val a = bodyTris[t * 3]; val b = bodyTris[t * 3 + 1]; val c = bodyTris[t * 3 + 2]
            triAreaAndNormal(
                bPeak[a * stride], bPeak[a * stride + 1], bPeak[a * stride + 2],
                bPeak[b * stride], bPeak[b * stride + 1], bPeak[b * stride + 2],
                bPeak[c * stride], bPeak[c * stride + 1], bPeak[c * stride + 2],
                nPose
            )
            val avgNx = (bPeak[a * stride + 3] + bPeak[b * stride + 3] + bPeak[c * stride + 3]) / 3f
            val avgNy = (bPeak[a * stride + 4] + bPeak[b * stride + 4] + bPeak[c * stride + 4]) / 3f
            val avgNz = (bPeak[a * stride + 5] + bPeak[b * stride + 5] + bPeak[c * stride + 5]) / 3f
            val nLen = sqrt(avgNx * avgNx + avgNy * avgNy + avgNz * avgNz).coerceAtLeast(1e-5f)
            val nfDot = (nPose[0] * avgNx + nPose[1] * avgNy + nPose[2] * avgNz) / nLen
            if (nfDot < 0.10f) {
                val rx = (bodyRest[a * stride] + bodyRest[b * stride] + bodyRest[c * stride]) / 3f
                val ry = (bodyRest[a * stride + 1] + bodyRest[b * stride + 1] + bodyRest[c * stride + 1]) / 3f
                val rz = (bodyRest[a * stride + 2] + bodyRest[b * stride + 2] + bodyRest[c * stride + 2]) / 3f
                val px = (bPeak[a * stride] + bPeak[b * stride] + bPeak[c * stride]) / 3f
                val py = (bPeak[a * stride + 1] + bPeak[b * stride + 1] + bPeak[c * stride + 1]) / 3f
                val pz = (bPeak[a * stride + 2] + bPeak[b * stride + 2] + bPeak[c * stride + 2]) / 3f
                val wa = BlossomSdfBodyBuilder.evaluateFullFrontThighHipWeight(bodyRest[a * stride], bodyRest[a * stride + 1], bodyRest[a * stride + 2])
                val wb = BlossomSdfBodyBuilder.evaluateFullFrontThighHipWeight(bodyRest[b * stride], bodyRest[b * stride + 1], bodyRest[b * stride + 2])
                val wc = BlossomSdfBodyBuilder.evaluateFullFrontThighHipWeight(bodyRest[c * stride], bodyRest[c * stride + 1], bodyRest[c * stride + 2])
                if (flipList.size < 10) {
                    flipList.add("dot=%.2f rest=(%.2f,%.2f,%.2f) pose=(%.2f,%.2f,%.2f) w=(%.2f,%.2f,%.2f)".format(
                        nfDot, rx, ry, rz, px, py, pz, wa, wb, wc
                    ))
                }
            }
        }
        println("DIAG_PEAK_BODY_FLIPS sample=${flipList.joinToString(" | ")}")
    }

    @Test
    fun diagnoseStep2ObliqueAndStages() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val baseState = VulvaDeformationState(betaRealismHipThighSwing = true, betaRealismFullFrontThigh = true)
        scene.update(baseState, includeLithotomyBody = true)

        val bodyRest = scene.blossomBodyMesh.vertexData.copyOf()
        val bodyIdxBuf = scene.blossomBodyMesh.indexBuffer
        val bodyTriCount = scene.blossomBodyMesh.indexCount / 3
        val bodyTris = IntArray(bodyTriCount * 3)
        bodyIdxBuf.position(0)
        for (i in bodyTris.indices) bodyTris[i] = bodyIdxBuf.get().toInt() and 0xFFFF
        bodyIdxBuf.position(0)

        val patchRest = scene.blossomVulvaPatchMesh.vertexData.copyOf()
        val patchIdxBuf = scene.blossomVulvaPatchMesh.indexBuffer
        val patchTriCount = scene.blossomVulvaPatchMesh.indexCount / 3
        val patchTris = IntArray(patchTriCount * 3)
        patchIdxBuf.position(0)
        for (i in patchTris.indices) patchTris[i] = patchIdxBuf.get().toInt() and 0xFFFF
        patchIdxBuf.position(0)

        val patchCache = BlossomSdfBodyBuilder.buildVulvaPatchCache()
        val bindHole = scene.blossomBodyBindHoleData

        // 1. Breakdown of rest patch flips by zone AND inspect sampleBodySurfacePoint misses!
        var missCount = 0
        var missMinY = Float.POSITIVE_INFINITY
        var missMaxY = Float.NEGATIVE_INFINITY
        var missMinAx = Float.POSITIVE_INFINITY
        var missMaxAx = Float.NEGATIVE_INFINITY
        for (i in 0 until patchCache.count) {
            val z = patchCache.baseZ[i]
            val nz = patchCache.baseNz[i]
            if (z < -0.95f || nz < 0.02f) {
                missCount++
                val y = patchCache.baseY[i]
                val ax = abs(patchCache.baseX[i])
                if (y < missMinY) missMinY = y
                if (y > missMaxY) missMaxY = y
                if (ax < missMinAx) missMinAx = ax
                if (ax > missMaxAx) missMaxAx = ax
            }
        }
        println("DIAG_PATCH_RAY_MISSES count=$missCount y=[%.3f..%.3f] ax=[%.3f..%.3f]".format(missMinY, missMaxY, missMinAx, missMaxAx))

        val nPose = FloatArray(3)
        var flipRimBottom = 0
        var flipRimOther = 0
        var flipInterior = 0
        var flipAnus = 0
        val bottomRimFlipEx = ArrayList<String>()
        val interiorFlipEx = ArrayList<String>()
        for (t in 0 until patchTriCount) {
            val a = patchTris[t * 3]; val b = patchTris[t * 3 + 1]; val c = patchTris[t * 3 + 2]
            triAreaAndNormal(
                patchRest[a * stride], patchRest[a * stride + 1], patchRest[a * stride + 2],
                patchRest[b * stride], patchRest[b * stride + 1], patchRest[b * stride + 2],
                patchRest[c * stride], patchRest[c * stride + 1], patchRest[c * stride + 2],
                nPose
            )
            val avgNx = (patchRest[a * stride + 3] + patchRest[b * stride + 3] + patchRest[c * stride + 3]) / 3f
            val avgNy = (patchRest[a * stride + 4] + patchRest[b * stride + 4] + patchRest[c * stride + 4]) / 3f
            val avgNz = (patchRest[a * stride + 5] + patchRest[b * stride + 5] + patchRest[c * stride + 5]) / 3f
            val nLen = sqrt(avgNx * avgNx + avgNy * avgNy + avgNz * avgNz).coerceAtLeast(1e-5f)
            val nfDot = (nPose[0] * avgNx + nPose[1] * avgNy + nPose[2] * avgNz) / nLen
            if (nfDot < 0f) {
                val cx = (patchRest[a * stride] + patchRest[b * stride] + patchRest[c * stride]) / 3f
                val cy = (patchRest[a * stride + 1] + patchRest[b * stride + 1] + patchRest[c * stride + 1]) / 3f
                val cz = (patchRest[a * stride + 2] + patchRest[b * stride + 2] + patchRest[c * stride + 2]) / 3f
                val er = (patchCache.edgeR[a] + patchCache.edgeR[b] + patchCache.edgeR[c]) / 3f
                val baseY = (patchCache.baseY[a] + patchCache.baseY[b] + patchCache.baseY[c]) / 3f
                if (er >= 0.85f && baseY < -0.78f) {
                    flipRimBottom++
                    if (bottomRimFlipEx.size < 5) bottomRimFlipEx.add("baseY=%.3f->pos(%.3f,%.3f,%.3f,er=%.2f)".format(baseY, cx, cy, cz, er))
                } else if (er >= 0.85f) {
                    flipRimOther++
                } else if (cy < -0.68f) {
                    flipAnus++
                } else {
                    flipInterior++
                    if (interiorFlipEx.size < 5) interiorFlipEx.add("pos(%.3f,%.3f,%.3f,er=%.2f,dot=%.2f)".format(cx, cy, cz, er, nfDot))
                }
            }
        }
        println("DIAG_PATCH_FLIP_ZONES rimBottom=$flipRimBottom rimOther=$flipRimOther anus=$flipAnus interior=$flipInterior | rimEx=${bottomRimFlipEx.joinToString(" ")} | intEx=${interiorFlipEx.joinToString(" ")}")

        // 2. Detailed SDF contour along posterior-inferior inner thigh at REST (checking where the ~90-deg step/ledge lives!)
        //    For each x from 0.00 to 1.05 (step 0.05), find the lowest y (yMin) of the body mesh for z in [-0.75..-0.20],
        //    AND also find the posterior-most z (zMin) and anterior-most z (zMax) at y = -0.85, -0.95, -1.05, -1.15, -1.25.
        println("DIAG_REST_LOWER_EDGE_X (body mesh lowest-Y boundary & dominant SDF component at z in -0.75..-0.15):")
        for (xi in 0..20) {
            val xq = xi * 0.05f
            // Ray-march vertically upward from y = -1.70 along z slices to find exact SDF=0 underside boundary
            var lowestY = Float.POSITIVE_INFINITY
            var lowestZ = 0f
            for (zi in 0..12) {
                val zq = -0.75f + zi * 0.05f
                var yHit = Float.POSITIVE_INFINITY
                for (yi in 0..120) {
                    val yq = -1.70f + yi * 0.01f
                    if (BlossomSdfBodyBuilder.evaluateBodySdf(xq, yq, zq, betaShortPerineum = true, betaSoftButtockTable = true) <= 0f) {
                        yHit = yq
                        break
                    }
                }
                if (yHit < lowestY) {
                    lowestY = yHit
                    lowestZ = zq
                }
            }
            val wAtHit = BlossomSdfBodyBuilder.evaluateFullFrontThighHipWeight(xq, lowestY, lowestZ)
            println("  x=%.2f -> undersideY=%.3f (at z=%.2f) wHip=%.2f".format(xq, lowestY, lowestZ, wAtHit))
        }

        // 3. Oblique inferior raycast matching Screenshot_20261130_204205_Bloom_Atlas:
        //    Camera is at (camX, camY, camZ) looking upward/back at (0.05, -0.92, -0.35):
        //    In the screenshot, the vulva is top-center, anus below it, anatomical right leg (screen left, +X or -X)
        //    extends down-left, mattress is behind/below (-Z). That corresponds to camera at approximately
        //    (-1.4, -2.5, +1.5) or (+1.4, -2.5, +1.5) looking toward (0.0, -0.90, -0.35).
        //    Let's trace a 40x24 orthographic/perspective grid from cam = (-1.15, -2.15, 1.35) looking at (0.05, -0.92, -0.40)
        //    and print an ASCII mesh-ID map: '.' = background, 'B' = body (non-discarded), 'P' = vulva patch, 'H' = discarded body hole!
        fun renderObliqueAscii(label: String, state: VulvaDeformationState) {
            scene.update(state, includeLithotomyBody = true)
            val bData = scene.blossomBodyMesh.vertexData
            val pData = scene.blossomVulvaPatchMesh.vertexData
            val camX = -0.95f; val camY = -2.25f; val camZ = 1.25f
            val tgtX = 0.08f; val tgtY = -0.95f; val tgtZ = -0.42f
            var fx = tgtX - camX; var fy = tgtY - camY; var fz = tgtZ - camZ
            val fLen = sqrt(fx * fx + fy * fy + fz * fz)
            fx /= fLen; fy /= fLen; fz /= fLen
            // Up hint = (0, 1, 0.3)
            var rx = fy * 0.3f - fz * 1f; var ry = fz * 0f - fx * 0.3f; var rz = fx * 1f - fy * 0f
            val rLen = sqrt(rx * rx + ry * ry + rz * rz)
            rx /= rLen; ry /= rLen; rz /= rLen
            val ux = ry * fz - rz * fy; val uy = rz * fx - rx * fz; val uz = rx * fy - ry * fx

            // Collect candidate triangles in view box
            val bCand = ArrayList<Int>()
            for (t in 0 until bodyTriCount) {
                val a = bodyTris[t * 3]; val b = bodyTris[t * 3 + 1]; val c = bodyTris[t * 3 + 2]
                val my = (bData[a * stride + 1] + bData[b * stride + 1] + bData[c * stride + 1]) / 3f
                val mx = (bData[a * stride] + bData[b * stride] + bData[c * stride]) / 3f
                if (my in -2.10f..0.30f && abs(mx) < 1.60f) bCand.add(t)
            }
            val pCand = ArrayList<Int>()
            for (t in 0 until patchTriCount) {
                val a = patchTris[t * 3]; val b = patchTris[t * 3 + 1]; val c = patchTris[t * 3 + 2]
                val my = (pData[a * stride + 1] + pData[b * stride + 1] + pData[c * stride + 1]) / 3f
                if (my < 0.25f) pCand.add(t)
            }

            fun rayTri(
                ox: Float, oy: Float, oz: Float,
                dx: Float, dy: Float, dz: Float,
                x0: Float, y0: Float, z0: Float,
                x1: Float, y1: Float, z1: Float,
                x2: Float, y2: Float, z2: Float,
                baryOut: FloatArray
            ): Float {
                val e1x = x1 - x0; val e1y = y1 - y0; val e1z = z1 - z0
                val e2x = x2 - x0; val e2y = y2 - y0; val e2z = z2 - z0
                val px = dy * e2z - dz * e2y; val py = dz * e2x - dx * e2z; val pz = dx * e2y - dy * e2x
                val det = e1x * px + e1y * py + e1z * pz
                if (abs(det) < 1e-7f) return Float.POSITIVE_INFINITY
                val inv = 1f / det
                val tx = ox - x0; val ty = oy - y0; val tz = oz - z0
                val u = (tx * px + ty * py + tz * pz) * inv
                if (u < 0f || u > 1f) return Float.POSITIVE_INFINITY
                val qx = ty * e1z - tz * e1y; val qy = tz * e1x - tx * e1z; val qz = tx * e1y - ty * e1x
                val v = (dx * qx + dy * qy + dz * qz) * inv
                if (v < 0f || u + v > 1f) return Float.POSITIVE_INFINITY
                val tHit = (e2x * qx + e2y * qy + e2z * qz) * inv
                if (tHit <= 0.05f) return Float.POSITIVE_INFINITY
                baryOut[0] = 1f - u - v; baryOut[1] = u; baryOut[2] = v
                return tHit
            }

            val cols = 44
            val rows = 20
            val bary = FloatArray(3)
            var holeDiscardsVisible = 0
            var patchBackfaceHits = 0
            println("OBLIQUE_VIEW [$label]: (B=body, P=patchFront, p=patchBackface, H=holeDiscardedToBg, .=bg)")
            for (row in 0 until rows) {
                val vNdc = 1f - 2f * (row.toFloat() / (rows - 1))
                val line = CharArray(cols) { '.' }
                for (col in 0 until cols) {
                    val uNdc = -1f + 2f * (col.toFloat() / (cols - 1))
                    var dx = fx + rx * (uNdc * 0.42f) + ux * (vNdc * 0.28f)
                    var dy = fy + ry * (uNdc * 0.42f) + uy * (vNdc * 0.28f)
                    var dz = fz + rz * (uNdc * 0.42f) + uz * (vNdc * 0.28f)
                    val dLen = sqrt(dx * dx + dy * dy + dz * dz)
                    dx /= dLen; dy /= dLen; dz /= dLen

                    var bestT = Float.POSITIVE_INFINITY
                    var hitChar = '.'
                    var hitDiscardedBody = false
                    for (t in bCand) {
                        val a = bodyTris[t * 3]; val b = bodyTris[t * 3 + 1]; val c = bodyTris[t * 3 + 2]
                        val th = rayTri(
                            camX, camY, camZ, dx, dy, dz,
                            bData[a * stride], bData[a * stride + 1], bData[a * stride + 2],
                            bData[b * stride], bData[b * stride + 1], bData[b * stride + 2],
                            bData[c * stride], bData[c * stride + 1], bData[c * stride + 2],
                            bary
                        )
                        if (th < bestT) {
                            // Evaluate interpolated vBodyBindHole discard rule
                            val w0 = bary[0]; val w1 = bary[1]; val w2 = bary[2]
                            val hx = w0 * bindHole[a * 4] + w1 * bindHole[b * 4] + w2 * bindHole[c * 4]
                            val hy = w0 * bindHole[a * 4 + 1] + w1 * bindHole[b * 4 + 1] + w2 * bindHole[c * 4 + 1]
                            val hz = w0 * bindHole[a * 4 + 2] + w1 * bindHole[b * 4 + 2] + w2 * bindHole[c * 4 + 2]
                            val hw = w0 * bindHole[a * 4 + 3] + w1 * bindHole[b * 4 + 3] + w2 * bindHole[c * 4 + 3]
                            val hOvalR = sqrt(hx * hx + hy * hy)
                            val discarded = hz > -0.92f && hw > 0.04f && hOvalR < 0.89f
                            if (discarded) {
                                hitDiscardedBody = true
                            } else {
                                bestT = th
                                hitChar = 'B'
                            }
                        }
                    }
                    for (t in pCand) {
                        val a = patchTris[t * 3]; val b = patchTris[t * 3 + 1]; val c = patchTris[t * 3 + 2]
                        val th = rayTri(
                            camX, camY, camZ, dx, dy, dz,
                            pData[a * stride], pData[a * stride + 1], pData[a * stride + 2],
                            pData[b * stride], pData[b * stride + 1], pData[b * stride + 2],
                            pData[c * stride], pData[c * stride + 1], pData[c * stride + 2],
                            bary
                        )
                        if (th < bestT) {
                            bestT = th
                            val w0 = bary[0]; val w1 = bary[1]; val w2 = bary[2]
                            val pnx = w0 * pData[a * stride + 3] + w1 * pData[b * stride + 3] + w2 * pData[c * stride + 3]
                            val pny = w0 * pData[a * stride + 4] + w1 * pData[b * stride + 4] + w2 * pData[c * stride + 4]
                            val pnz = w0 * pData[a * stride + 5] + w1 * pData[b * stride + 5] + w2 * pData[c * stride + 5]
                            val facing = pnx * (-dx) + pny * (-dy) + pnz * (-dz)
                            hitChar = if (facing >= 0f) 'P' else 'p'
                        }
                    }
                    if (hitChar == '.' && hitDiscardedBody) {
                        hitChar = 'H'
                        holeDiscardsVisible++
                    }
                    if (hitChar == 'p') patchBackfaceHits++
                    line[col] = hitChar
                }
                println("  ${String(line)}")
            }
            println("OBLIQUE_SUMMARY [$label] holeDiscardsToBg=$holeDiscardsVisible patchBackfaceHits=$patchBackfaceHits")
        }

        renderObliqueAscii("REST", baseState)
        renderObliqueAscii("WIDE_085", baseState.copy(leftLegSpread = 0.85f, rightLegSpread = 0.85f))
        renderObliqueAscii("SQUEEZE_055", baseState.copy(leftLegSpread = -0.55f, rightLegSpread = -0.55f))

        // 4. Stage isolation on SQUEEZE_088 & PEAK_100: check how much each stage moves vertices & affects minAreaRatio/flips!
        val pairPeak = BlossomLegIkRig.solveLegPairIk(
            leftSpread = -1.00f, rightSpread = -1.00f,
            leftKneeShift = 0f, rightKneeShift = 0f,
            useFullFrontThigh = true
        )
        val lSol = pairPeak.left; val rSol = pairPeak.right
        val lId0 = com.example.ui.components.BlossomArmIkRig.rotWorldAxis(lSol.restFemur, lSol.restFemur, 1f, 0f, 0f)
        val lId1 = com.example.ui.components.BlossomArmIkRig.rotWorldAxis(lSol.restFemur, lSol.restFemur, 0f, 1f, 0f)
        val lF0 = com.example.ui.components.BlossomArmIkRig.rotWorldAxis(lSol.restFemur, lSol.poseFemur, 1f, 0f, 0f)
        val lF1 = com.example.ui.components.BlossomArmIkRig.rotWorldAxis(lSol.restFemur, lSol.poseFemur, 0f, 1f, 0f)
        val rId0 = com.example.ui.components.BlossomArmIkRig.rotWorldAxis(rSol.restFemur, rSol.restFemur, 1f, 0f, 0f)
        val rId1 = com.example.ui.components.BlossomArmIkRig.rotWorldAxis(rSol.restFemur, rSol.restFemur, 0f, 1f, 0f)
        val rF0 = com.example.ui.components.BlossomArmIkRig.rotWorldAxis(rSol.restFemur, rSol.poseFemur, 1f, 0f, 0f)
        val rF1 = com.example.ui.components.BlossomArmIkRig.rotWorldAxis(rSol.restFemur, rSol.poseFemur, 0f, 1f, 0f)
        val tmp6 = FloatArray(6)
        val hipOnlyVerts = bodyRest.copyOf()
        for (v in 0 until scene.blossomBodyMesh.vertexCount) {
            val o = v * stride
            val x = bodyRest[o]; val y = bodyRest[o + 1]; val z = bodyRest[o + 2]
            val nx = bodyRest[o + 3]; val ny = bodyRest[o + 4]; val nz = bodyRest[o + 5]
            val w = BlossomSdfBodyBuilder.evaluateFullFrontThighHipWeight(x, y, z)
            if (w <= 0.0001f || y < -2.0f) continue
            val isL = x < 0f
            val sol = if (isL) lSol else rSol
            com.example.ui.components.BlossomArmIkRig.applyBlendedJointTransformPrecomputed(
                x, y, z, nx, ny, nz,
                sol.hip.x, sol.hip.y, sol.hip.z, sol.hip.x, sol.hip.y, sol.hip.z,
                if (isL) lId0.x else rId0.x, if (isL) lId0.y else rId0.y, if (isL) lId0.z else rId0.z,
                if (isL) lF0.x else rF0.x, if (isL) lF0.y else rF0.y, if (isL) lF0.z else rF0.z,
                if (isL) lId1.x else rId1.x, if (isL) lId1.y else rId1.y, if (isL) lId1.z else rId1.z,
                if (isL) lF1.x else rF1.x, if (isL) lF1.y else rF1.y, if (isL) lF1.z else rF1.z,
                w, tmp6
            )
            hipOnlyVerts[o] = tmp6[0]; hipOnlyVerts[o + 1] = tmp6[1]; hipOnlyVerts[o + 2] = tmp6[2]
            hipOnlyVerts[o + 3] = tmp6[3]; hipOnlyVerts[o + 4] = tmp6[4]; hipOnlyVerts[o + 5] = tmp6[5]
        }
        // Check flips & minAreaRatio & minNfDot on hipOnlyVerts (pure Stage 1!) vs full PEAK_100
        var s1Flips = 0
        var s1MinArea = Float.POSITIVE_INFINITY
        var s1MinNfDot = 1f
        val n0 = FloatArray(3)
        val n1 = FloatArray(3)
        for (t in 0 until bodyTriCount) {
            val a = bodyTris[t * 3]; val b = bodyTris[t * 3 + 1]; val c = bodyTris[t * 3 + 2]
            val ay = (bodyRest[a * stride + 1] + bodyRest[b * stride + 1] + bodyRest[c * stride + 1]) / 3f
            val ax = (bodyRest[a * stride] + bodyRest[b * stride] + bodyRest[c * stride]) / 3f
            if (abs(ax) >= 1.35f || ay !in -1.90f..1.20f) continue
            val a0 = triAreaAndNormal(
                bodyRest[a * stride], bodyRest[a * stride + 1], bodyRest[a * stride + 2],
                bodyRest[b * stride], bodyRest[b * stride + 1], bodyRest[b * stride + 2],
                bodyRest[c * stride], bodyRest[c * stride + 1], bodyRest[c * stride + 2], n0
            )
            if (a0 < 1e-6f) continue
            val a1 = triAreaAndNormal(
                hipOnlyVerts[a * stride], hipOnlyVerts[a * stride + 1], hipOnlyVerts[a * stride + 2],
                hipOnlyVerts[b * stride], hipOnlyVerts[b * stride + 1], hipOnlyVerts[b * stride + 2],
                hipOnlyVerts[c * stride], hipOnlyVerts[c * stride + 1], hipOnlyVerts[c * stride + 2], n1
            )
            val r = a1 / a0
            if (r < s1MinArea) s1MinArea = r
            val avgNx = (hipOnlyVerts[a * stride + 3] + hipOnlyVerts[b * stride + 3] + hipOnlyVerts[c * stride + 3]) / 3f
            val avgNy = (hipOnlyVerts[a * stride + 4] + hipOnlyVerts[b * stride + 4] + hipOnlyVerts[c * stride + 4]) / 3f
            val avgNz = (hipOnlyVerts[a * stride + 5] + hipOnlyVerts[b * stride + 5] + hipOnlyVerts[c * stride + 5]) / 3f
            val nLen = sqrt(avgNx * avgNx + avgNy * avgNy + avgNz * avgNz).coerceAtLeast(1e-5f)
            val dot = (n1[0] * avgNx + n1[1] * avgNy + n1[2] * avgNz) / nLen
            if (dot < 0f) s1Flips++
            if (dot < s1MinNfDot) s1MinNfDot = dot
        }
        println("STAGE_ISO_PEAK100 [STAGE1_HIP_ONLY] flips=$s1Flips minArea=%.3f minNfDot=%.3f (vs FULL_PIPELINE flips=16 minArea=0.404 minNfDot=-0.119)".format(s1MinArea, s1MinNfDot))
    }

    /**
     * Strict v51.0 Section 12 pass/fail regression suite verifying every pelvic, Seam D, and
     * upper-inner-thigh geometry invariant across neutral rest, gradual abduction/adduction,
     * asymmetric spread, peak squeeze, planted-foot knee shift, tremor, glute elasticity + spread,
     * leg extension, return-to-neutral, stage isolation, and Beta toggle combinations.
     */
    @Test
    fun v51PelvicInnerThighGeometryRegressionSuite() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val baseState = VulvaDeformationState(
            betaSmoothVulvaSeam = true,
            betaBlendVulvaSeamColor = true,
            betaSmoothBodyHoleCutoff = true,
            betaRealismHipThighSwing = true,
            betaRealismFullFrontThigh = true
        )
        scene.update(baseState, includeLithotomyBody = true)

        val bodyMesh = scene.blossomBodyMesh
        val patchMesh = scene.blossomVulvaPatchMesh
        val patchCacheField = VulvaAnatomySceneMesh::class.java.getDeclaredField("blossomVulvaPatchCache")
        patchCacheField.isAccessible = true
        val patchCache = patchCacheField.get(scene) as BlossomSdfBodyBuilder.BlossomVulvaPatchCache
        val restBody = bodyMesh.vertexData.copyOf()
        val restPatch = patchMesh.vertexData.copyOf()

        val bIdxBuf = bodyMesh.indexBuffer
        val bodyTriCount = bodyMesh.indexCount / 3
        val bodyTris = IntArray(bodyMesh.indexCount) { bIdxBuf.get(it).toInt() and 0xFFFF }
        val pIdxBuf = patchMesh.indexBuffer
        val patchTriCount = patchMesh.indexCount / 3
        val patchTris = IntArray(patchMesh.indexCount) { pIdxBuf.get(it).toInt() and 0xFFFF }

        // 1. Verify 100% persistent barycentric Seam D attachment validity & 0 ray misses on rest body
        var attachedCount = 0
        var invalidAttach = 0
        for (i in 0 until patchCache.count) {
            if (patchCache.edgeR[i] < BlossomSdfBodyBuilder.SEAM_TARGET_MIN_EDGE_R) continue
            if (!patchCache.hasSeamMatch[i]) {
                invalidAttach++
                continue
            }
            attachedCount++
            val a = patchCache.seamTriA[i]
            val b = patchCache.seamTriB[i]
            val c = patchCache.seamTriC[i]
            val wSum = patchCache.seamBaryA[i] + patchCache.seamBaryB[i] + patchCache.seamBaryC[i]
            if (a !in 0 until bodyMesh.vertexCount ||
                b !in 0 until bodyMesh.vertexCount ||
                c !in 0 until bodyMesh.vertexCount ||
                abs(wSum - 1f) > 1e-3f
            ) {
                invalidAttach++
            }
        }
        org.junit.Assert.assertTrue("Expected > 1000 attached outer-skirt patch vertices (got $attachedCount)", attachedCount > 1000)
        org.junit.Assert.assertEquals("All outer-skirt patch vertices must have valid normalized barycentric attachments", 0, invalidAttach)

        // 2. Verify zero recessed body triangles straddling vBodyBindHole.w == 0.04 cliff
        val bindHole = scene.blossomBodyBindHoleData
        var recessedCliffTris = 0
        for (t in 0 until bodyTriCount) {
            val a = bodyTris[t * 3]; val b = bodyTris[t * 3 + 1]; val c = bodyTris[t * 3 + 2]
            val ra = sqrt(bindHole[a * 4] * bindHole[a * 4] + bindHole[a * 4 + 1] * bindHole[a * 4 + 1])
            val rb = sqrt(bindHole[b * 4] * bindHole[b * 4] + bindHole[b * 4 + 1] * bindHole[b * 4 + 1])
            val rc = sqrt(bindHole[c * 4] * bindHole[c * 4] + bindHole[c * 4 + 1] * bindHole[c * 4 + 1])
            if (minOf(ra, rb, rc) >= 0.89f) continue
            val wa = bindHole[a * 4 + 3]; val wb = bindHole[b * 4 + 3]; val wc = bindHole[c * 4 + 3]
            if (minOf(wa, wb, wc) < 0.04f && maxOf(wa, wb, wc) >= 0.04f) {
                val mx = (restBody[a * stride] + restBody[b * stride] + restBody[c * stride]) / 3f
                val my = (restBody[a * stride + 1] + restBody[b * stride + 1] + restBody[c * stride + 1]) / 3f
                val mz = (restBody[a * stride + 2] + restBody[b * stride + 2] + restBody[c * stride + 2]) / 3f
                if (BlossomSdfBodyBuilder.evaluateBodySdf(mx, my, mz) < -0.015f) {
                    recessedCliffTris++
                }
            }
        }
        org.junit.Assert.assertEquals("Zero recessed body triangles may straddle the Seam D hole nz=0.04 cliff", 0, recessedCliffTris)

        // Precompute rest triangle areas & normals in pelvic/upper-thigh ROI
        val bodyRoiTris = ArrayList<Int>(4096)
        val bodyRestArea = HashMap<Int, Float>(4096)
        val tmpN0 = FloatArray(3)
        val tmpN1 = FloatArray(3)
        for (t in 0 until bodyTriCount) {
            val a = bodyTris[t * 3]; val b = bodyTris[t * 3 + 1]; val c = bodyTris[t * 3 + 2]
            val mx = (restBody[a * stride] + restBody[b * stride] + restBody[c * stride]) / 3f
            val my = (restBody[a * stride + 1] + restBody[b * stride + 1] + restBody[c * stride + 1]) / 3f
            if (abs(mx) < 1.35f && my in -1.90f..1.20f) {
                val area = triAreaAndNormal(
                    restBody[a * stride], restBody[a * stride + 1], restBody[a * stride + 2],
                    restBody[b * stride], restBody[b * stride + 1], restBody[b * stride + 2],
                    restBody[c * stride], restBody[c * stride + 1], restBody[c * stride + 2],
                    tmpN0
                )
                if (area > 1e-6f) {
                    bodyRoiTris.add(t)
                    bodyRestArea[t] = area
                }
            }
        }

        val patchOuterTris = ArrayList<Int>(4096)
        val patchRestArea = HashMap<Int, Float>(4096)
        for (t in 0 until patchTriCount) {
            val a = patchTris[t * 3]; val b = patchTris[t * 3 + 1]; val c = patchTris[t * 3 + 2]
            val er = (patchCache.edgeR[a] + patchCache.edgeR[b] + patchCache.edgeR[c]) / 3f
            if (er >= 0.72f) {
                val area = triAreaAndNormal(
                    restPatch[a * stride], restPatch[a * stride + 1], restPatch[a * stride + 2],
                    restPatch[b * stride], restPatch[b * stride + 1], restPatch[b * stride + 2],
                    restPatch[c * stride], restPatch[c * stride + 1], restPatch[c * stride + 2],
                    tmpN0
                )
                if (area > 1e-7f) {
                    patchOuterTris.add(t)
                    patchRestArea[t] = area
                }
            }
        }

        data class PoseSpec(
            val name: String,
            val state: VulvaDeformationState,
            val hasGluteShift: Boolean = false
        )

        val poses = listOf(
            PoseSpec("REST", baseState),
            PoseSpec("ABDUCT_030", baseState.copy(leftLegSpread = 0.30f, rightLegSpread = 0.30f)),
            PoseSpec("ABDUCT_060", baseState.copy(leftLegSpread = 0.60f, rightLegSpread = 0.60f)),
            PoseSpec("ABDUCT_085", baseState.copy(leftLegSpread = 0.85f, rightLegSpread = 0.85f)),
            PoseSpec("ADDUCT_030", baseState.copy(leftLegSpread = -0.30f, rightLegSpread = -0.30f)),
            PoseSpec("ADDUCT_055", baseState.copy(leftLegSpread = -0.55f, rightLegSpread = -0.55f)),
            PoseSpec("ADDUCT_088", baseState.copy(leftLegSpread = -0.88f, rightLegSpread = -0.88f)),
            PoseSpec("PEAK_100", baseState.copy(leftLegSpread = -1.00f, rightLegSpread = -1.00f)),
            PoseSpec("ASYM_LR", baseState.copy(leftLegSpread = -0.15f, rightLegSpread = 0.85f)),
            PoseSpec("ASYM_RL", baseState.copy(leftLegSpread = 0.85f, rightLegSpread = -0.15f)),
            PoseSpec("PLANTED_SHIFT", baseState.copy(leftLegSpread = -0.55f, rightLegSpread = -0.55f, leftKneeShift = -0.60f, rightKneeShift = -0.60f, leftFootPlanted = true, rightFootPlanted = true)),
            PoseSpec("TREMOR", baseState.copy(leftLegSpread = -0.78f, rightLegSpread = -0.72f, leftKneeShift = -0.45f, rightKneeShift = -0.38f)),
            PoseSpec("GLUTE_AND_WIDE", baseState.copy(leftLegSpread = 0.70f, rightLegSpread = 0.70f, leftGluteX = 0.85f, rightGluteX = -0.85f, leftGluteY = 0.25f, rightGluteY = 0.25f), hasGluteShift = true),
            PoseSpec("LEG_EXTEND_ASYM", baseState.copy(leftLegSpread = 0.45f, rightLegSpread = -0.35f, leftLegExtend = 0.75f, rightLegExtend = 0.35f))
        )

        val failures = ArrayList<String>()
        for (p in poses) {
            scene.update(p.state, includeLithotomyBody = true)
            val bData = bodyMesh.vertexData
            val pData = patchMesh.vertexData

            // 3a. Seam D outer-ring exact barycentric separation & triangle-interior midpoint deviation
            var seamMax = 0f
            var seamSqSum = 0.0
            var seamCnt = 0
            for (i in 0 until patchCache.count) {
                if (patchCache.edgeR[i] < 0.96f || !patchCache.hasSeamMatch[i]) continue
                val ao = patchCache.seamTriA[i] * stride
                val bo = patchCache.seamTriB[i] * stride
                val co = patchCache.seamTriC[i] * stride
                val w0 = patchCache.seamBaryA[i]; val w1 = patchCache.seamBaryB[i]; val w2 = patchCache.seamBaryC[i]
                val bx = w0 * bData[ao] + w1 * bData[bo] + w2 * bData[co]
                val by = w0 * bData[ao + 1] + w1 * bData[bo + 1] + w2 * bData[co + 1]
                val bz = w0 * bData[ao + 2] + w1 * bData[bo + 2] + w2 * bData[co + 2]
                val po = i * stride
                val dx = pData[po] - bx; val dy = pData[po + 1] - by; val dz = pData[po + 2] - bz
                val d = sqrt(dx * dx + dy * dy + dz * dz)
                if (d > seamMax) seamMax = d
                seamSqSum += d * d
                seamCnt++
            }
            val seamRms = sqrt(seamSqSum / seamCnt.coerceAtLeast(1)).toFloat()

            // Outer patch triangle-interior midpoint deviation against rendered anterior pelvic body triangles
            var maxTriMidGap = 0f
            val tmpClosest = FloatArray(3)
            for (t in patchOuterTris) {
                val a = patchTris[t * 3]; val b = patchTris[t * 3 + 1]; val c = patchTris[t * 3 + 2]
                if (minOf(patchCache.edgeR[a], patchCache.edgeR[b], patchCache.edgeR[c]) < 0.96f) continue
                val mx = (pData[a * stride] + pData[b * stride] + pData[c * stride]) / 3f
                val my = (pData[a * stride + 1] + pData[b * stride + 1] + pData[c * stride + 1]) / 3f
                val mz = (pData[a * stride + 2] + pData[b * stride + 2] + pData[c * stride + 2]) / 3f
                var bestD2 = Float.POSITIVE_INFINITY
                for (bt in bodyRoiTris) {
                    val ba = bodyTris[bt * 3] * stride
                    val bb = bodyTris[bt * 3 + 1] * stride
                    val bc = bodyTris[bt * 3 + 2] * stride
                    val dxA = mx - bData[ba]; val dyA = my - bData[ba + 1]; val dzA = mz - bData[ba + 2]
                    if (dxA * dxA + dyA * dyA + dzA * dzA > 0.09f) continue
                    val d2 = closestPointOnTriangleSq(
                        mx, my, mz,
                        bData[ba], bData[ba + 1], bData[ba + 2],
                        bData[bb], bData[bb + 1], bData[bb + 2],
                        bData[bc], bData[bc + 1], bData[bc + 2],
                        tmpClosest
                    )
                    if (d2 < bestD2) bestD2 = d2
                }
                val gap = sqrt(bestD2)
                if (gap > maxTriMidGap) maxTriMidGap = gap
            }

            // 3b. Body ROI triangle flips, area distortion & normal-vs-face alignment
            var bodyFlips = 0
            var bodyMinArea = Float.POSITIVE_INFINITY
            var bodyMaxArea = 0f
            var bodyMinNfDot = 1f
            for (t in bodyRoiTris) {
                val a = bodyTris[t * 3]; val b = bodyTris[t * 3 + 1]; val c = bodyTris[t * 3 + 2]
                val area = triAreaAndNormal(
                    bData[a * stride], bData[a * stride + 1], bData[a * stride + 2],
                    bData[b * stride], bData[b * stride + 1], bData[b * stride + 2],
                    bData[c * stride], bData[c * stride + 1], bData[c * stride + 2],
                    tmpN1
                )
                val ratio = area / bodyRestArea[t]!!
                if (ratio < bodyMinArea) bodyMinArea = ratio
                if (ratio > bodyMaxArea) bodyMaxArea = ratio
                val avgNx = (bData[a * stride + 3] + bData[b * stride + 3] + bData[c * stride + 3]) / 3f
                val avgNy = (bData[a * stride + 4] + bData[b * stride + 4] + bData[c * stride + 4]) / 3f
                val avgNz = (bData[a * stride + 5] + bData[b * stride + 5] + bData[c * stride + 5]) / 3f
                val nLen = sqrt(avgNx * avgNx + avgNy * avgNy + avgNz * avgNz).coerceAtLeast(1e-5f)
                val dot = (tmpN1[0] * avgNx + tmpN1[1] * avgNy + tmpN1[2] * avgNz) / nLen
                if (dot < 0f) bodyFlips++
                if (dot < bodyMinNfDot) bodyMinNfDot = dot
            }

            // 3c. Outer-skirt patch flips & area ratio
            var outerPatchFlips = 0
            var patchMinArea = Float.POSITIVE_INFINITY
            var patchMaxArea = 0f
            for (t in patchOuterTris) {
                val a = patchTris[t * 3]; val b = patchTris[t * 3 + 1]; val c = patchTris[t * 3 + 2]
                val area = triAreaAndNormal(
                    pData[a * stride], pData[a * stride + 1], pData[a * stride + 2],
                    pData[b * stride], pData[b * stride + 1], pData[b * stride + 2],
                    pData[c * stride], pData[c * stride + 1], pData[c * stride + 2],
                    tmpN1
                )
                val ratio = area / patchRestArea[t]!!
                if (ratio < patchMinArea) patchMinArea = ratio
                if (ratio > patchMaxArea) patchMaxArea = ratio
                val avgNx = (pData[a * stride + 3] + pData[b * stride + 3] + pData[c * stride + 3]) / 3f
                val avgNy = (pData[a * stride + 4] + pData[b * stride + 4] + pData[c * stride + 4]) / 3f
                val avgNz = (pData[a * stride + 5] + pData[b * stride + 5] + pData[c * stride + 5]) / 3f
                val nLen = sqrt(avgNx * avgNx + avgNy * avgNy + avgNz * avgNz).coerceAtLeast(1e-5f)
                val dot = (tmpN1[0] * avgNx + tmpN1[1] * avgNy + tmpN1[2] * avgNz) / nLen
                if (dot < 0f) outerPatchFlips++
            }

            // 3d. Protected anatomical core drift (non-glute poses)
            var maxCoreDrift = 0f
            if (!p.hasGluteShift) {
                for (i in 0 until patchCache.count) {
                    val rx = patchCache.baseX[i]; val ry = patchCache.baseY[i]
                    val inCore = when {
                        ry >= 0.42f -> abs(rx) <= 0.46f
                        ry >= -0.40f -> abs(rx) <= 0.34f
                        ry >= -0.82f -> abs(rx) <= 0.20f
                        else -> false
                    }
                    if (!inCore) continue
                    val o = i * stride
                    val dx = pData[o] - restPatch[o]
                    val dy = pData[o + 1] - restPatch[o + 1]
                    val dz = pData[o + 2] - restPatch[o + 2]
                    val d = sqrt(dx * dx + dy * dy + dz * dz)
                    if (d > maxCoreDrift) maxCoreDrift = d
                }
            }

            // 3e. Bone-length preservation
            val pair = BlossomLegIkRig.solveLegPairIk(
                leftSpread = p.state.leftLegSpread,
                rightSpread = p.state.rightLegSpread,
                leftKneeShift = p.state.leftKneeShift,
                rightKneeShift = p.state.rightKneeShift,
                leftExtend = p.state.leftLegExtend,
                rightExtend = p.state.rightLegExtend,
                useFullFrontThigh = true
            )
            fun dist3(a: com.example.ui.components.BlossomArmIkRig.Vec3, b: com.example.ui.components.BlossomArmIkRig.Vec3): Float =
                sqrt(((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y) + (a.z - b.z) * (a.z - b.z)).toDouble()).toFloat()
            val maxBoneErr = maxOf(
                abs(dist3(pair.left.hip, pair.left.knee) - BlossomLegIkRig.FEMUR_LENGTH_FULL),
                abs(dist3(pair.right.hip, pair.right.knee) - BlossomLegIkRig.FEMUR_LENGTH_FULL),
                abs(dist3(pair.left.knee, pair.left.ankle) - BlossomLegIkRig.SHIN_LENGTH),
                abs(dist3(pair.right.knee, pair.right.ankle) - BlossomLegIkRig.SHIN_LENGTH)
            )

            println(
                "V51_REG [%-15s] seamMax=%.4f rms=%.4f triMid=%.4f | bodyFlips=%d area=[%.3f..%.2f] nfDot=%.3f | patchOuterFlips=%d area=[%.3f..%.2f] | coreDrift=%.5f boneErr=%.6f".format(
                    p.name, seamMax, seamRms, maxTriMidGap,
                    bodyFlips, bodyMinArea, bodyMaxArea, bodyMinNfDot,
                    outerPatchFlips, patchMinArea, patchMaxArea,
                    maxCoreDrift, maxBoneErr
                )
            )

            val isExtended = p.state.leftLegExtend > 0.1f || p.state.rightLegExtend > 0.1f
            val minAreaLim = if (isExtended) 0.15f else 0.22f
            val maxAreaLim = if (isExtended) 6.00f else 2.20f
            val minNfLim = if (isExtended) 0.20f else 0.35f
            if (seamMax > 0.0015f) failures.add("${p.name}: seamMax=$seamMax > 0.0015")
            if (seamRms > 0.0005f) failures.add("${p.name}: seamRms=$seamRms > 0.0005")
            if (maxTriMidGap > 0.008f) failures.add("${p.name}: maxTriMidGap=$maxTriMidGap > 0.008")
            if (bodyFlips != 0) failures.add("${p.name}: bodyFlips=$bodyFlips != 0")
            if (bodyMinArea < minAreaLim) failures.add("${p.name}: bodyMinArea=$bodyMinArea < $minAreaLim")
            if (bodyMaxArea > maxAreaLim) failures.add("${p.name}: bodyMaxArea=$bodyMaxArea > $maxAreaLim")
            if (bodyMinNfDot < minNfLim) failures.add("${p.name}: bodyMinNfDot=$bodyMinNfDot < $minNfLim")
            if (!p.hasGluteShift && outerPatchFlips != 0) failures.add("${p.name}: outerPatchFlips=$outerPatchFlips != 0")
            if (patchMinArea < 0.25f) failures.add("${p.name}: patchMinArea=$patchMinArea < 0.25")
            if (patchMaxArea > 2.20f) failures.add("${p.name}: patchMaxArea=$patchMaxArea > 2.20")
            if (!p.hasGluteShift && maxCoreDrift > 1e-4f) failures.add("${p.name}: maxCoreDrift=$maxCoreDrift > 1e-4")
            if (maxBoneErr > 1e-4f) failures.add("${p.name}: maxBoneErr=$maxBoneErr > 1e-4")
        }

        // 4. Verify exact return-to-neutral after extreme poses
        scene.update(baseState, includeLithotomyBody = true)
        var maxBodyReturnErr = 0f
        for (i in 0 until bodyMesh.vertexCount) {
            val o = i * stride
            val d = sqrt(
                (bodyMesh.vertexData[o] - restBody[o]).let { it * it } +
                    (bodyMesh.vertexData[o + 1] - restBody[o + 1]).let { it * it } +
                    (bodyMesh.vertexData[o + 2] - restBody[o + 2]).let { it * it }
            )
            if (d > maxBodyReturnErr) maxBodyReturnErr = d
        }
        var maxPatchReturnErr = 0f
        for (i in 0 until patchMesh.vertexCount) {
            val o = i * stride
            val d = sqrt(
                (patchMesh.vertexData[o] - restPatch[o]).let { it * it } +
                    (patchMesh.vertexData[o + 1] - restPatch[o + 1]).let { it * it } +
                    (patchMesh.vertexData[o + 2] - restPatch[o + 2]).let { it * it }
            )
            if (d > maxPatchReturnErr) maxPatchReturnErr = d
        }
        if (maxBodyReturnErr > 1e-4f) failures.add("RETURN_TO_NEUTRAL: maxBodyReturnErr=$maxBodyReturnErr > 1e-4")
        if (maxPatchReturnErr > 1e-4f) failures.add("RETURN_TO_NEUTRAL: maxPatchReturnErr=$maxPatchReturnErr > 1e-4")

        // 5. Verify Beta toggle combinations refresh persistent barycentric attachments cleanly with 0 flips
        val betaCombos = listOf(
            "SEAM_A_OFF" to baseState.copy(betaSmoothVulvaSeam = false, leftLegSpread = -0.55f, rightLegSpread = 0.70f),
            "SHORT_PERINEUM_ON" to baseState.copy(betaShortPerineum = true, leftLegSpread = -0.65f, rightLegSpread = -0.65f),
            "SOFT_BUTT_ON" to baseState.copy(betaSoftButtockTable = true, leftLegSpread = 0.75f, rightLegSpread = -0.45f),
            "BOTH_PELVIS_BETAS" to baseState.copy(betaShortPerineum = true, betaSoftButtockTable = true, leftLegSpread = -0.88f, rightLegSpread = -0.88f),
            "FULL_FRONT_OFF" to baseState.copy(betaRealismFullFrontThigh = false, leftLegSpread = -0.55f, rightLegSpread = 0.75f)
        )
        for ((label, st) in betaCombos) {
            scene.update(st, includeLithotomyBody = true)
            val bData = bodyMesh.vertexData
            val pData = patchMesh.vertexData
            var flips = 0
            for (t in bodyRoiTris) {
                val a = bodyTris[t * 3]; val b = bodyTris[t * 3 + 1]; val c = bodyTris[t * 3 + 2]
                triAreaAndNormal(
                    bData[a * stride], bData[a * stride + 1], bData[a * stride + 2],
                    bData[b * stride], bData[b * stride + 1], bData[b * stride + 2],
                    bData[c * stride], bData[c * stride + 1], bData[c * stride + 2],
                    tmpN1
                )
                val avgNx = (bData[a * stride + 3] + bData[b * stride + 3] + bData[c * stride + 3]) / 3f
                val avgNy = (bData[a * stride + 4] + bData[b * stride + 4] + bData[c * stride + 4]) / 3f
                val avgNz = (bData[a * stride + 5] + bData[b * stride + 5] + bData[c * stride + 5]) / 3f
                val nLen = sqrt(avgNx * avgNx + avgNy * avgNy + avgNz * avgNz).coerceAtLeast(1e-5f)
                if ((tmpN1[0] * avgNx + tmpN1[1] * avgNy + tmpN1[2] * avgNz) / nLen < 0f) flips++
            }
            if (flips != 0) failures.add("BETA[$label]: bodyFlips=$flips != 0")
            if (st.betaSmoothVulvaSeam && st.betaRealismFullFrontThigh) {
                var seamMax = 0f
                for (i in 0 until patchCache.count) {
                    if (patchCache.edgeR[i] < 0.96f || !patchCache.hasSeamMatch[i]) continue
                    val ao = patchCache.seamTriA[i] * stride
                    val bo = patchCache.seamTriB[i] * stride
                    val co = patchCache.seamTriC[i] * stride
                    val w0 = patchCache.seamBaryA[i]; val w1 = patchCache.seamBaryB[i]; val w2 = patchCache.seamBaryC[i]
                    val dx = pData[i * stride] - (w0 * bData[ao] + w1 * bData[bo] + w2 * bData[co])
                    val dy = pData[i * stride + 1] - (w0 * bData[ao + 1] + w1 * bData[bo + 1] + w2 * bData[co + 1])
                    val dz = pData[i * stride + 2] - (w0 * bData[ao + 2] + w1 * bData[bo + 2] + w2 * bData[co + 2])
                    val d = sqrt(dx * dx + dy * dy + dz * dz)
                    if (d > seamMax) seamMax = d
                }
                if (seamMax > 0.0015f) failures.add("BETA[$label]: seamMax=$seamMax > 0.0015")
            }
        }

        // 6. Verify stage isolation masks via BlossomLegIkRig.stageMask at PEAK_100
        scene.update(baseState, includeLithotomyBody = true)
        val pairPeak = BlossomLegIkRig.solveLegPairIk(-1.00f, -1.00f, 0f, 0f, useFullFrontThigh = true)
        val stages = listOf(
            "HIP_ONLY" to 0,
            "PLUS_CONTACT" to BlossomLegIkRig.STAGE_CONTACT,
            "PLUS_MIDLINE" to (BlossomLegIkRig.STAGE_CONTACT or BlossomLegIkRig.STAGE_MIDLINE),
            "PLUS_ENVELOPE" to (BlossomLegIkRig.STAGE_CONTACT or BlossomLegIkRig.STAGE_MIDLINE or BlossomLegIkRig.STAGE_ENVELOPE),
            "PLUS_MATTRESS" to (BlossomLegIkRig.STAGE_CONTACT or BlossomLegIkRig.STAGE_MIDLINE or BlossomLegIkRig.STAGE_ENVELOPE or BlossomLegIkRig.STAGE_MATTRESS),
            "FULL_WITH_GEOM_NORMALS" to BlossomLegIkRig.STAGE_ALL
        )
        for ((sName, mask) in stages) {
            BlossomLegIkRig.applyTwoBoneIkLegPose(
                bodyMesh = bodyMesh,
                toesMesh = scene.blossomToesMesh,
                nailsMesh = scene.blossomNailsMesh,
                cache = scene.blossomLegSkinCache,
                pairSol = pairPeak,
                includeToesAndNails = false,
                commitBody = true,
                leftToeWiggle = 0f,
                rightToeWiggle = 0f,
                useFullFrontThigh = true,
                vulvaPatchMesh = patchMesh,
                vulvaPatchCache = patchCache,
                stageMask = mask
            )
            var sFlips = 0
            var sMinNf = 1f
            val bData = bodyMesh.vertexData
            for (t in bodyRoiTris) {
                val a = bodyTris[t * 3]; val b = bodyTris[t * 3 + 1]; val c = bodyTris[t * 3 + 2]
                triAreaAndNormal(
                    bData[a * stride], bData[a * stride + 1], bData[a * stride + 2],
                    bData[b * stride], bData[b * stride + 1], bData[b * stride + 2],
                    bData[c * stride], bData[c * stride + 1], bData[c * stride + 2],
                    tmpN1
                )
                val avgNx = (bData[a * stride + 3] + bData[b * stride + 3] + bData[c * stride + 3]) / 3f
                val avgNy = (bData[a * stride + 4] + bData[b * stride + 4] + bData[c * stride + 4]) / 3f
                val avgNz = (bData[a * stride + 5] + bData[b * stride + 5] + bData[c * stride + 5]) / 3f
                val nLen = sqrt(avgNx * avgNx + avgNy * avgNy + avgNz * avgNz).coerceAtLeast(1e-5f)
                val dot = (tmpN1[0] * avgNx + tmpN1[1] * avgNy + tmpN1[2] * avgNz) / nLen
                if (dot < 0f) sFlips++
                if (dot < sMinNf) sMinNf = dot
            }
            println("V51_STAGE [%-22s] flips=%d minNfDot=%.3f".format(sName, sFlips, sMinNf))
            if (sFlips != 0) failures.add("STAGE[$sName]: flips=$sFlips != 0")
            if (sMinNf < 0.35f) failures.add("STAGE[$sName]: minNfDot=$sMinNf < 0.35")
        }

        org.junit.Assert.assertTrue("v51 geometry regression failures:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}


// AI Studio sync refresh 2026-12-22
