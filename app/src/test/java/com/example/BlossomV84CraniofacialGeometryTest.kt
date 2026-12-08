package com.example

import com.example.ui.components.BlossomCraniofacialV84Builder
import com.example.ui.components.BlossomUpperBodyBuilder
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class BlossomV84CraniofacialGeometryTest {

    private fun extractFloatSnapshot(mesh: DynamicGlMesh): FloatArray {
        val count = mesh.vertexCount * DynamicGlMesh.FLOATS_PER_VERTEX
        val out = FloatArray(count)
        val buf = mesh.vertexBuffer.duplicate()
        buf.position(0)
        buf.get(out)
        return out
    }

    private fun extractShortIndices(mesh: DynamicGlMesh): ShortArray {
        val out = ShortArray(mesh.indexCount)
        val buf = mesh.indexBuffer.duplicate()
        buf.position(0)
        buf.get(out)
        return out
    }

    private fun assertFiniteWithUnitNormals(mesh: DynamicGlMesh, label: String) {
        val data = extractFloatSnapshot(mesh)
        assertTrue("$label should have vertices", mesh.vertexCount > 0)
        for (i in 0 until mesh.vertexCount) {
            val base = i * DynamicGlMesh.FLOATS_PER_VERTEX
            for (k in 0 until DynamicGlMesh.FLOATS_PER_VERTEX) {
                assertTrue("$label vertex $i field $k must be finite", data[base + k].isFinite())
            }
            val nx = data[base + 3]
            val ny = data[base + 4]
            val nz = data[base + 5]
            val nLen = sqrt(nx * nx + ny * ny + nz * nz)
            assertTrue("$label vertex $i normal length $nLen should be ~1", nLen in 0.92f..1.08f)
        }
    }

    private fun v83FallbackState(
        headTurn: Float = 0f,
        headPitch: Float = 0f,
        mouthOpen: Float = 0f,
        eyeBlink: Float = 0f,
        betaSmoothNeckSeam: Boolean = true
    ) = VulvaDeformationState(
        betaClassicFacePolish = true,
        betaV81EyelidAndEyeRealism = true,
        betaV81NoseAndLipMouth = true,
        betaV81FacialContourAndSkin = true,
        betaV82FacialSculptAndNose = true,
        betaV82EyelidEyeIntegration = true,
        betaV82OpenMouthAndSkin = true,
        betaV83AnatomicalFaceSculpt = true,
        betaV84CraniofacialSdf = false,
        betaSmoothNeckSeam = betaSmoothNeckSeam,
        headTurn = headTurn,
        headPitch = headPitch,
        mouthOpen = mouthOpen,
        eyeBlink = eyeBlink
    )

    private fun v84State(
        headTurn: Float = 0f,
        headPitch: Float = 0f,
        mouthOpen: Float = 0f,
        eyeBlink: Float = 0f,
        betaSmoothNeckSeam: Boolean = true
    ) = v83FallbackState(
        headTurn = headTurn,
        headPitch = headPitch,
        mouthOpen = mouthOpen,
        eyeBlink = eyeBlink,
        betaSmoothNeckSeam = betaSmoothNeckSeam
    ).copy(
        betaV84CraniofacialSdf = true
    )

    @Test
    fun v84TopologyIsManifoldWithFeatureConformingEyeMouthAndNeckLoops() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(v84State(), includeLithotomyBody = true)
        val stitchCache = BlossomCraniofacialV84Builder.buildBodyNeckStitchCache(
            // Build fresh neutral body to inspect raw v84 HeadV84Result topology directly
            VulvaAnatomySceneMesh().blossomBodyMesh
        )
        val res = BlossomCraniofacialV84Builder.buildV84HeadMesh(stitchCache)
        val mesh = res.mesh
        assertFiniteWithUnitNormals(mesh, "v84 head+neck mesh")

        // Fits cleanly in 16-bit ShortArray indices (~34.5k verts vs v83's 102k) for fast real-time animation
        assertFalse("v84 head mesh should fit in 16-bit indices for real-time efficiency", mesh.usesIntIndices)
        assertTrue(
            "v84 head+neck vertex count (${res.headNeckVertCount}) should be ~30k-40k",
            res.headNeckVertCount in 25000..45000
        )
        assertTrue("v84 total vertex count (${mesh.vertexCount}) must fit in 16-bit ShortArray", mesh.vertexCount < 65000)

        // Verify explicit feature-conforming loops exist with rich vertex resolution
        assertTrue("Left eye margin loop should have >= 64 vertices (${res.eyeMarginLeftIndices.size})", res.eyeMarginLeftIndices.size >= 64)
        assertTrue("Right eye margin loop should have >= 64 vertices (${res.eyeMarginRightIndices.size})", res.eyeMarginRightIndices.size >= 64)
        assertEquals("Left and right eye margin loops must be symmetric in vertex count", res.eyeMarginLeftIndices.size, res.eyeMarginRightIndices.size)
        assertTrue("Lip fissure loop should have >= 64 vertices (${res.lipFissureIndices.size})", res.lipFissureIndices.size >= 64)
        assertEquals("Neck stitch ring should have 192 subdivided vertices", 192, res.neckStitchIndices.size)

        // Verify strict 2-manifoldness & consistent outward half-edge winding across ALL head+neck triangles
        val indices = extractShortIndices(mesh)
        val directedEdges = HashMap<Long, Int>(res.headNeckTriCount * 3)
        val undirectedCounts = HashMap<Long, Int>(res.headNeckTriCount * 2)
        val data = extractFloatSnapshot(mesh)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        var degenerateTris = 0
        var invertedTris = 0
        var minAlignDot = Float.POSITIVE_INFINITY
        var worstTriInfo = ""

        for (t in 0 until res.headNeckTriCount) {
            val a = indices[t * 3].toInt() and 0xFFFF
            val b = indices[t * 3 + 1].toInt() and 0xFFFF
            val c = indices[t * 3 + 2].toInt() and 0xFFFF
            assertTrue("Triangle $t indices must stay inside headNeckVertCount", a < res.headNeckVertCount && b < res.headNeckVertCount && c < res.headNeckVertCount)
            assertTrue("Triangle $t must have 3 distinct vertices", a != b && b != c && c != a)

            val pairs = arrayOf(a to b, b to c, c to a)
            for ((u, v) in pairs) {
                val dirKey = (u.toLong() shl 32) or (v.toLong() and 0xFFFFFFFFL)
                val prev = directedEdges[dirKey] ?: 0
                assertEquals("Duplicate directed half-edge ($u -> $v) indicates flipped/non-manifold face at tri $t", 0, prev)
                directedEdges[dirKey] = prev + 1

                val lo = min(u, v).toLong()
                val hi = max(u, v).toLong()
                val undirKey = (lo shl 32) or hi
                undirectedCounts[undirKey] = (undirectedCounts[undirKey] ?: 0) + 1
            }

            // Geometric face normal vs average analytical SDF vertex normal -> catches ANY folded row or inverted triangle!
            val ba = a * stride; val bb = b * stride; val bc = c * stride
            val e1x = data[bb] - data[ba]; val e1y = data[bb + 1] - data[ba + 1]; val e1z = data[bb + 2] - data[ba + 2]
            val e2x = data[bc] - data[ba]; val e2y = data[bc + 1] - data[ba + 1]; val e2z = data[bc + 2] - data[ba + 2]
            val gnx = e1y * e2z - e1z * e2y
            val gny = e1z * e2x - e1x * e2z
            val gnz = e1x * e2y - e1y * e2x
            val area2 = sqrt(gnx * gnx + gny * gny + gnz * gnz)
            if (area2 < 1e-9f) {
                degenerateTris++
                continue
            }
            val avgNx = data[ba + 3] + data[bb + 3] + data[bc + 3]
            val avgNy = data[ba + 4] + data[bb + 4] + data[bc + 4]
            val avgNz = data[ba + 5] + data[bb + 5] + data[bc + 5]
            val avgLen = sqrt(avgNx * avgNx + avgNy * avgNy + avgNz * avgNz).coerceAtLeast(1e-6f)
            val alignDot = (gnx * avgNx + gny * avgNy + gnz * avgNz) / (area2 * avgLen)
            if (alignDot < minAlignDot) {
                minAlignDot = alignDot
                val cx = (data[ba] + data[bb] + data[bc]) / 3f
                val cy = (data[ba + 1] + data[bb + 1] + data[bc + 1]) / 3f
                val cz = (data[ba + 2] + data[bb + 2] + data[bc + 2]) / 3f
                val lp = BlossomUpperBodyBuilder.headWorldToLocal(cx, cy, cz)
                worstTriInfo = "tri=$t dot=$alignDot world=($cx,$cy,$cz) local=(${lp[0]},${lp[1]},${lp[2]}) tags=(${res.vertexTags[a]},${res.vertexTags[b]},${res.vertexTags[c]})"
            }
            if (alignDot <= 0f) {
                invertedTris++
            }
        }

        // Check every undirected edge has count 2 (interior) or count 1 ONLY on the open TAG_NECK_STITCH boundary ring
        var boundaryEdgeCount = 0
        var nonManifoldEdgeCount = 0
        var strayHoleBoundaryEdges = 0
        for ((key, count) in undirectedCounts) {
            val u = (key ushr 32).toInt()
            val v = (key and 0xFFFFFFFFL).toInt()
            when (count) {
                2 -> {
                    val forward = directedEdges[(u.toLong() shl 32) or v.toLong()] ?: 0
                    val reverse = directedEdges[(v.toLong() shl 32) or u.toLong()] ?: 0
                    assertTrue("Interior edge ($u,$v) must have opposite half-edges (f=$forward, r=$reverse)", forward == 1 && reverse == 1)
                }
                1 -> {
                    boundaryEdgeCount++
                    if (res.vertexTags[u] != BlossomCraniofacialV84Builder.TAG_NECK_STITCH ||
                        res.vertexTags[v] != BlossomCraniofacialV84Builder.TAG_NECK_STITCH
                    ) {
                        strayHoleBoundaryEdges++
                    }
                }
                else -> nonManifoldEdgeCount++
            }
        }

        assertEquals("Zero non-manifold edges allowed", 0, nonManifoldEdgeCount)
        assertEquals("Zero unintended holes/cracks outside neck stitch ring allowed", 0, strayHoleBoundaryEdges)
        assertEquals("Open neck stitch boundary must have exactly 192 edges", 192, boundaryEdgeCount)
        assertEquals("Zero degenerate triangles allowed in v84 head+neck mesh", 0, degenerateTris)
        assertEquals("Zero inverted/folded triangles allowed ($worstTriInfo)", 0, invertedTris)
        assertTrue("Minimum triangle-to-SDF-normal alignment ($minAlignDot, $worstTriInfo) must remain strongly positive", minAlignDot > 0.15f)
    }

    @Test
    fun v84ProjectsTightlyOntoUnifiedSdfWithCleanBilateralSymmetry() {
        val stitchCache = BlossomCraniofacialV84Builder.buildBodyNeckStitchCache(VulvaAnatomySceneMesh().blossomBodyMesh)
        val res = BlossomCraniofacialV84Builder.buildV84HeadMesh(stitchCache)
        val data = extractFloatSnapshot(res.mesh)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        var absSdfSum = 0.0
        var maxAbsSdf = 0f
        var maxSdfInfo = ""
        var eyeLeftCenterX = 0f
        var eyeRightCenterX = 0f
        var eyeLeftCenterY = 0f
        var eyeRightCenterY = 0f

        for (i in 0 until res.headNeckVertCount) {
            val b = i * stride
            val wx = data[b]; val wy = data[b + 1]; val wz = data[b + 2]
            if (res.vertexTags[i] != BlossomCraniofacialV84Builder.TAG_NECK_STITCH) {
                val d = abs(BlossomCraniofacialV84Builder.evalUnifiedWorldSdf(wx, wy, wz))
                absSdfSum += d
                if (d > maxAbsSdf) {
                    maxAbsSdf = d
                    val lp = BlossomUpperBodyBuilder.headWorldToLocal(wx, wy, wz)
                    maxSdfInfo = "v=$i d=$d tag=${res.vertexTags[i]} local=(${lp[0]},${lp[1]},${lp[2]})"
                }
            }
        }
        val meanAbsSdf = (absSdfSum / (res.headNeckVertCount - res.neckStitchIndices.size)).toFloat()
        assertTrue("Mean SDF residual ($meanAbsSdf) must be < 0.002f", meanAbsSdf < 0.002f)
        assertTrue("Max SDF residual ($maxAbsSdf, $maxSdfInfo) must be < 0.015f", maxAbsSdf < 0.015f)

        // Verify left and right eye margin loops sit symmetrically around EYE_CENTER_X / EYE_CENTER_Y
        for (idx in res.eyeMarginLeftIndices) {
            val b = idx * stride
            val lp = BlossomUpperBodyBuilder.headWorldToLocal(data[b], data[b + 1], data[b + 2])
            eyeLeftCenterX += lp[0]
            eyeLeftCenterY += lp[1]
        }
        for (idx in res.eyeMarginRightIndices) {
            val b = idx * stride
            val lp = BlossomUpperBodyBuilder.headWorldToLocal(data[b], data[b + 1], data[b + 2])
            eyeRightCenterX += lp[0]
            eyeRightCenterY += lp[1]
        }
        eyeLeftCenterX /= res.eyeMarginLeftIndices.size
        eyeLeftCenterY /= res.eyeMarginLeftIndices.size
        eyeRightCenterX /= res.eyeMarginRightIndices.size
        eyeRightCenterY /= res.eyeMarginRightIndices.size

        assertEquals(
            "Eye margin loops must be bilaterally symmetric in X (L=$eyeLeftCenterX, R=$eyeRightCenterX)",
            -eyeLeftCenterX,
            eyeRightCenterX,
            0.004f
        )
        assertEquals(
            "Eye margin loops must be bilaterally symmetric in Y (L=$eyeLeftCenterY, R=$eyeRightCenterY)",
            eyeLeftCenterY,
            eyeRightCenterY,
            0.004f
        )
        assertTrue(
            "Right eye margin loop X ($eyeRightCenterX) should center around EYE_CENTER_X (${BlossomCraniofacialV84Builder.EYE_CENTER_X})",
            abs(eyeRightCenterX - BlossomCraniofacialV84Builder.EYE_CENTER_X) < 0.035f
        )
    }

    @Test
    fun v84AchievesGenuineHeadToNeckToBodyGeometricContinuityAtRestAndDuringHeadTurn() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(v84State(), includeLithotomyBody = true)
        assertFiniteWithUnitNormals(scene.blossomHeadMesh, "v84 scene head mesh")
        assertFiniteWithUnitNormals(scene.blossomBodyMesh, "v84 stitched body mesh")

        val bodyData = extractFloatSnapshot(scene.blossomBodyMesh)
        val bodyIdx = extractShortIndices(scene.blossomBodyMesh)
        val headData = extractFloatSnapshot(scene.blossomHeadMesh)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        // 1. Verify blossomBodyMesh has ZERO active triangles strictly above y = 5.20f (overlapping neck cap is gone!)
        var activeBodyTrisAboveCut = 0
        var maxActiveBodyY = Float.NEGATIVE_INFINITY
        val bodyBoundaryEdgeCounts = HashMap<Long, Int>()
        val bodyVertUsed = BooleanArray(scene.blossomBodyMesh.vertexCount)
        var t = 0
        while (t + 2 < bodyIdx.size) {
            val a = bodyIdx[t].toInt() and 0xFFFF
            val b = bodyIdx[t + 1].toInt() and 0xFFFF
            val c = bodyIdx[t + 2].toInt() and 0xFFFF
            t += 3
            if (a == b || b == c || c == a) continue
            bodyVertUsed[a] = true; bodyVertUsed[b] = true; bodyVertUsed[c] = true
            val ya = bodyData[a * stride + 1]
            val yb = bodyData[b * stride + 1]
            val yc = bodyData[c * stride + 1]
            maxActiveBodyY = max(maxActiveBodyY, max(ya, max(yb, yc)))
            if (ya > 5.20f && yb > 5.20f && yc > 5.20f) activeBodyTrisAboveCut++

            val pairs = arrayOf(a to b, b to c, c to a)
            for ((u, v) in pairs) {
                val key = (min(u, v).toLong() shl 32) or max(u, v).toLong()
                bodyBoundaryEdgeCounts[key] = (bodyBoundaryEdgeCounts[key] ?: 0) + 1
            }
        }
        assertEquals("Old overlapping body neck dome above y=5.20 must be completely removed", 0, activeBodyTrisAboveCut)
        assertTrue(
            "Cut body mesh max Y ($maxActiveBodyY) must terminate cleanly at NECK_STITCH_Y (${BlossomCraniofacialV84Builder.NECK_STITCH_Y})",
            abs(maxActiveBodyY - BlossomCraniofacialV84Builder.NECK_STITCH_Y) < 0.015f
        )

        // Collect the open body cut-collar boundary segments near y = 5.18f
        val bodyNeckEdges = ArrayList<Pair<Int, Int>>()
        for ((key, cnt) in bodyBoundaryEdgeCounts) {
            if (cnt == 1) {
                val u = (key ushr 32).toInt()
                val v = (key and 0xFFFFFFFFL).toInt()
                if (bodyData[u * stride + 1] > 5.10f && bodyData[v * stride + 1] > 5.10f) {
                    bodyNeckEdges.add(u to v)
                }
            }
        }
        assertTrue("Body neck cut collar must form a closed boundary loop (>= 24 edges, got ${bodyNeckEdges.size})", bodyNeckEdges.size >= 24)

        // Helper measuring max distance & min normal alignment from v84's bottom stitch ring to body cut-collar polygon
        fun measureSeamGapAndNormalAlignment(curHeadData: FloatArray, curBodyData: FloatArray): Pair<Float, Float> {
            var maxGap = 0f
            var minNormalDot = Float.POSITIVE_INFINITY
            var stitchVertsChecked = 0
            for (i in 0 until scene.blossomHeadMesh.vertexCount) {
                val b = i * stride
                val hy = curHeadData[b + 1]
                // Bottom stitch ring lies right around y = 5.18 (at rest) or near body collar when posed
                // Check all head vertices whose rest Y is at NECK_STITCH_Y via headData
                if (abs(headData[b + 1] - BlossomCraniofacialV84Builder.NECK_STITCH_Y) < 0.002f) {
                    stitchVertsChecked++
                    val hx = curHeadData[b]; val hz = curHeadData[b + 2]
                    val hnx = curHeadData[b + 3]; val hny = curHeadData[b + 4]; val hnz = curHeadData[b + 5]
                    var bestDist = Float.POSITIVE_INFINITY
                    var bestDot = -1f
                    for ((u, v) in bodyNeckEdges) {
                        val bu = u * stride; val bv = v * stride
                        val ax = curBodyData[bu]; val ay = curBodyData[bu + 1]; val az = curBodyData[bu + 2]
                        val bx = curBodyData[bv]; val by = curBodyData[bv + 1]; val bz = curBodyData[bv + 2]
                        val ex = bx - ax; val ey = by - ay; val ez = bz - az
                        val len2 = (ex * ex + ey * ey + ez * ez).coerceAtLeast(1e-10f)
                        val s = (((hx - ax) * ex + (hy - ay) * ey + (hz - az) * ez) / len2).coerceIn(0f, 1f)
                        val px = ax + ex * s; val py = ay + ey * s; val pz = az + ez * s
                        val dx = hx - px; val dy = hy - py; val dz = hz - pz
                        val dist = sqrt(dx * dx + dy * dy + dz * dz)
                        if (dist < bestDist) {
                            bestDist = dist
                            val bnx = curBodyData[bu + 3] * (1f - s) + curBodyData[bv + 3] * s
                            val bny = curBodyData[bu + 4] * (1f - s) + curBodyData[bv + 4] * s
                            val bnz = curBodyData[bu + 5] * (1f - s) + curBodyData[bv + 5] * s
                            val bnLen = sqrt(bnx * bnx + bny * bny + bnz * bnz).coerceAtLeast(1e-6f)
                            bestDot = (hnx * bnx + hny * bny + hnz * bnz) / bnLen
                        }
                    }
                    maxGap = max(maxGap, bestDist)
                    minNormalDot = min(minNormalDot, bestDot)
                }
            }
            assertEquals("Must verify all 192 v84 neck stitch vertices", 192, stitchVertsChecked)
            return maxGap to minNormalDot
        }

        // Rest seam continuity check
        val (restGap, restNormDot) = measureSeamGapAndNormalAlignment(headData, bodyData)
        assertTrue("Rest head-to-body neck seam gap ($restGap) must be < 0.002f", restGap < 0.002f)
        assertTrue("Rest head-to-body neck seam normals ($restNormDot) must align closely (> 0.985)", restNormDot > 0.985f)

        // Live animation check: strong headTurn + backward/forward pitch must NOT crack the neck stitch!
        for ((turn, pitch) in listOf(0.65f to -0.35f, -0.75f to 0.40f)) {
            scene.update(v84State(headTurn = turn, headPitch = pitch), includeLithotomyBody = true)
            assertFiniteWithUnitNormals(scene.blossomHeadMesh, "v84 posed head ($turn, $pitch)")
            val posedHead = extractFloatSnapshot(scene.blossomHeadMesh)
            val posedBody = extractFloatSnapshot(scene.blossomBodyMesh)
            val (posedGap, posedDot) = measureSeamGapAndNormalAlignment(posedHead, posedBody)
            assertTrue(
                "Posed head-to-body neck seam gap ($posedGap) at turn=$turn,pitch=$pitch must remain closed (< 0.005f)",
                posedGap < 0.005f
            )
            assertTrue(
                "Posed head-to-body neck seam normals ($posedDot) at turn=$turn,pitch=$pitch must stay smooth (> 0.96)",
                posedDot > 0.96f
            )
        }
    }

    @Test
    fun v84MatchesReferenceNeutralProportionsSmoothProfileAndCleanSubmentalContour() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(v84State(), includeLithotomyBody = true)
        val data = extractFloatSnapshot(scene.blossomHeadMesh)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        var maxCheekW = 0f
        var maxJawW = 0f
        var maxChinBandW = 0f
        var nasionZSum = 0f; var nasionN = 0
        var midBridgeZMax = Float.NEGATIVE_INFINITY
        var tipZMax = Float.NEGATIVE_INFINITY
        var nostrilZMin = Float.POSITIVE_INFINITY
        var alarZMax = Float.NEGATIVE_INFINITY
        var upperLipZMax = Float.NEGATIVE_INFINITY
        var lowerLipZMax = Float.NEGATIVE_INFINITY
        var chinFrontZMax = Float.NEGATIVE_INFINITY
        var minChinJawAo = Float.POSITIVE_INFINITY
        var chinJawAoCount = 0

        for (i in 0 until scene.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val lp = BlossomUpperBodyBuilder.headWorldToLocal(data[b], data[b + 1], data[b + 2])
            val ax = abs(lp[0])
            val ly = lp[1]
            val lz = lp[2]
            val ao = data[b + 8]

            // Frontal facial silhouette taper (lz > 0.14 excludes lateral ear tragus): cheeks -> jaw -> chin
            if (lz > 0.14f) {
                if (ly in -0.18f..0.02f) maxCheekW = max(maxCheekW, ax)
                if (ly in -0.52f..-0.36f) maxJawW = max(maxJawW, ax)
                if (ly in -0.66f..-0.54f && lz > 0.16f) maxChinBandW = max(maxChinBandW, ax)
            }

            // Midline sagittal profile
            if (ax < 0.032f && lz > 0.42f) {
                if (ly in 0.03f..0.075f) {
                    nasionZSum += lz
                    nasionN++
                }
                if (ly in -0.09f..-0.02f) midBridgeZMax = max(midBridgeZMax, lz)
                if (ly in -0.220f..-0.165f) tipZMax = max(tipZMax, lz)
                if (ly in -0.408f..-0.360f) upperLipZMax = max(upperLipZMax, lz)
                if (ly in -0.490f..-0.432f) lowerLipZMax = max(lowerLipZMax, lz)
                if (ly in -0.660f..-0.560f) chinFrontZMax = max(chinFrontZMax, lz)
            }

            // Nostril cavity vs alar rim
            if (abs(ax - 0.038f) < 0.018f && abs(ly + 0.224f) < 0.018f && lz > 0.50f) {
                nostrilZMin = min(nostrilZMin, lz)
            }
            if (abs(ax - 0.068f) < 0.020f && abs(ly + 0.206f) < 0.018f && lz > 0.50f) {
                alarZMax = max(alarZMax, lz)
            }

            // Chin/jaw underside AO cleanliness (no dark collar artifact)
            if (ax < 0.42f && ly in -0.82f..-0.52f && lz > 0.12f) {
                minChinJawAo = min(minChinJawAo, ao)
                chinJawAoCount++
            }
        }

        assertTrue("Must sample nasion midline", nasionN > 0)
        val nasionZ = nasionZSum / nasionN
        val chordMidZ = nasionZ + (tipZMax - nasionZ) * ((0.055f - (-0.055f)) / (0.055f - (-0.194f)))

        // Heart-oval taper matching reference (cheeks > jaw > chin; soft feminine oval without broad blocky jaw)
        val jawToCheekRatio = maxJawW / maxCheekW
        assertTrue(
            "Heart-oval taper: cheek ($maxCheekW) > jaw ($maxJawW) > chin ($maxChinBandW), ratio=$jawToCheekRatio",
            maxCheekW in 0.48f..0.58f && maxJawW <= 0.475f && maxCheekW > maxJawW && maxJawW > maxChinBandW && jawToCheekRatio in 0.70f..0.86f
        )

        // Delicate petite straight-to-subtly-concave nasal profile
        assertTrue("Nose tip ($tipZMax) must be petite and refined (0.805..0.865)", tipZMax in 0.805f..0.865f)
        assertTrue("Nose tip ($tipZMax) must project beyond nasion ($nasionZ)", tipZMax > nasionZ + 0.075f)
        assertTrue(
            "Nasal bridge ($midBridgeZMax) must stay straight/gently concave relative to nasion-tip chord ($chordMidZ)",
            midBridgeZMax <= chordMidZ + 0.018f
        )
        assertTrue(
            "3D carved nostrils ($nostrilZMin) must recess behind alar wing ($alarZMax)",
            nostrilZMin < alarZMax - 0.008f
        )

        // Orthognathic lip & recessed petite chin sagittal hierarchy
        assertTrue(
            "Upper lip ($upperLipZMax) must project slightly ahead of lower lip ($lowerLipZMax)",
            upperLipZMax > lowerLipZMax + 0.004f
        )
        assertTrue(
            "Petite rounded chin ($chinFrontZMax) must recess cleanly behind lower lip ($lowerLipZMax)",
            chinFrontZMax < lowerLipZMax - 0.010f
        )

        // Clean bright AO around chin/jaw underside
        assertTrue("Must sample chin/jaw underside AO", chinJawAoCount > 40)
        assertTrue("Chin/jaw underside AO ($minChinJawAo) must remain bright (>= 0.85f)", minChinJawAo >= 0.85f)
    }

    @Test
    fun v84EyeballsStrictlyContainedOutsideAlmondApertureAndExposedInside() {
        val eyeCx = BlossomCraniofacialV84Builder.EYE_CENTER_X
        val eyeCy = BlossomCraniofacialV84Builder.EYE_CENTER_Y
        val eyeCz = BlossomCraniofacialV84Builder.EYE_CENTER_Z
        val eyeR = BlossomCraniofacialV84Builder.EYE_RADIUS
        val eyeHalfW = BlossomCraniofacialV84Builder.EYE_HALF_W

        var outsideChecked = 0
        var insideChecked = 0
        var worstOutsideSdf = Float.NEGATIVE_INFINITY
        var worstOutsideInfo = ""
        var minInsideSdf = Float.POSITIVE_INFINITY

        // Sample dense anterior hemisphere of the right eyeball (and symmetric left eyeball)
        for (iy in -24..24) {
            val ny = iy / 24f * 0.92f
            for (ix in -24..24) {
                val nx = ix / 24f * 0.92f
                val r2 = nx * nx + ny * ny
                if (r2 >= 0.92f * 0.92f) continue
                val nz = sqrt(1f - r2)
                if (nz < 0.35f) continue

                val lx = eyeCx + nx * eyeR
                val ly = eyeCy + ny * eyeR
                val lz = eyeCz + nz * eyeR
                val eyeU = (lx - eyeCx) / eyeHalfW
                val clampedU = eyeU.coerceIn(-1f, 1f)
                val upperLidY = BlossomUpperBodyBuilder.evaluateUpperLidY(clampedU, betaV83AnatomicalFaceSculpt = true)
                val lowerLidY = BlossomUpperBodyBuilder.evaluateLowerLidY(clampedU, betaV83AnatomicalFaceSculpt = true)

                val dR = BlossomCraniofacialV84Builder.evalHeadLocalSdf(lx, ly, lz)
                val dL = BlossomCraniofacialV84Builder.evalHeadLocalSdf(-lx, ly, lz)
                assertEquals("Eyeball SDF coverage must be symmetric L/R", dR, dL, 1e-5f)

                val clearlyOutside = abs(eyeU) > 1.02f || ly > upperLidY + 0.016f || ly < lowerLidY - 0.015f
                val clearlyInside = abs(eyeU) < 0.45f && ly < upperLidY - 0.016f && ly > lowerLidY + 0.016f

                if (clearlyOutside) {
                    outsideChecked++
                    if (dR > worstOutsideSdf) {
                        worstOutsideSdf = dR
                        worstOutsideInfo = "local=($lx,$ly,$lz) eyeU=$eyeU upper=$upperLidY lower=$lowerLidY d=$dR"
                    }
                } else if (clearlyInside) {
                    insideChecked++
                    minInsideSdf = min(minInsideSdf, dR)
                }
            }
        }

        assertTrue("Must sample >= 200 exterior eyeball points (got $outsideChecked)", outsideChecked >= 200)
        assertTrue("Must sample >= 30 interior iris/pupil points (got $insideChecked)", insideChecked >= 30)
        assertTrue(
            "ZERO sclera penetration allowed outside almond fissure (worst d=$worstOutsideSdf, $worstOutsideInfo must be <= -0.008f)",
            worstOutsideSdf <= -0.008f
        )
        assertTrue(
            "Iris & central sclera must be cleanly exposed inside almond fissure (min d=$minInsideSdf must be >= 0.004f)",
            minInsideSdf >= 0.004f
        )
    }

    @Test
    fun v84PreservesExactV83BitIdenticalFallbackWhenToggledOffInBetaLab() {
        assertFalse(
            "VulvaDeformationState default keeps betaV84CraniofacialSdf false so legacy tests stay isolated",
            VulvaDeformationState().betaV84CraniofacialSdf
        )
        val session = BlossomViewportSessionState()
        assertTrue("App UI session enables betaV84CraniofacialSdf by default for Milestone 1 evaluation", session.betaV84CraniofacialSdf)
        session.disableAllBetaToggles()
        assertFalse("disableAllBetaToggles clears betaV84CraniofacialSdf", session.betaV84CraniofacialSdf)

        // Capture pure v83 baseline snapshots (head + body vertices AND indices)
        val baselineScene = VulvaAnatomySceneMesh()
        baselineScene.update(v83FallbackState(), includeLithotomyBody = true)
        val v83HeadVerts = extractFloatSnapshot(baselineScene.blossomHeadMesh)
        val v83HeadCount = baselineScene.blossomHeadMesh.vertexCount
        val v83BodyVerts = extractFloatSnapshot(baselineScene.blossomBodyMesh)
        val v83BodyIndices = extractShortIndices(baselineScene.blossomBodyMesh)

        // Toggle v84 ON, verify geometry switches cleanly, then toggle v84 OFF and verify bit-identical v83 restoration!
        val toggleScene = VulvaAnatomySceneMesh()
        toggleScene.update(v84State(), includeLithotomyBody = true)
        assertTrue(
            "v84 active head vertex count (${toggleScene.blossomHeadMesh.vertexCount}) must differ from v83 ($v83HeadCount)",
            toggleScene.blossomHeadMesh.vertexCount != v83HeadCount
        )
        val v84BodyIndices = extractShortIndices(toggleScene.blossomBodyMesh)
        assertFalse("v84 must modify body indices to remove overlapping neck dome", v83BodyIndices.contentEquals(v84BodyIndices))

        // Switch back to v83 fallback
        toggleScene.update(v83FallbackState(), includeLithotomyBody = true)
        assertEquals("Restored v83 head vertex count must match exactly", v83HeadCount, toggleScene.blossomHeadMesh.vertexCount)
        assertArrayEquals(
            "Restored v83 head vertices must be bit-identical to pure v83 baseline",
            v83HeadVerts,
            extractFloatSnapshot(toggleScene.blossomHeadMesh),
            0f
        )
        assertArrayEquals(
            "Restored v83 body vertices must be bit-identical to pure v83 baseline",
            v83BodyVerts,
            extractFloatSnapshot(toggleScene.blossomBodyMesh),
            0f
        )
        assertArrayEquals(
            "Restored v83 body indices must be bit-identical to pure v83 baseline",
            v83BodyIndices,
            extractShortIndices(toggleScene.blossomBodyMesh)
        )
    }
}
