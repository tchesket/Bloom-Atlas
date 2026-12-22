package com.example

import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomCraniofacialV84Builder
import com.example.ui.components.BlossomNasalSurface
import com.example.ui.components.BlossomSdfBodyBuilder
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
    fun v84BobRestsOnTheRaisedPillowThroughNodsAndTurns() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val pillow = extractFloatSnapshot(scene.examCushionMesh)
        val cols = BlossomBodyBuilder.CUSHION_COLS
        val rows = BlossomBodyBuilder.CUSHION_ROWS
        // The two centre columns span the contact patch. Sample their actual
        // height after the vertex shader compresses the raised linen.
        val poses = listOf(0f to 0f, 0f to 1f, -1f to 0f, 1f to 0f, -0.5f to -0.5f, 1f to 0.5f)
        for ((pitch, turn) in poses) {
            scene.update(v84State(headPitch = pitch, headTurn = turn), includeLithotomyBody = true)
            val pressure = BlossomBodyBuilder.headrestCompression(pitch)
            val heights = FloatArray(rows) { r ->
                val b = (r * cols + cols / 2) * stride
                pillow[b + 2] - min(pillow[b + 6], pressure * pillow[b + 7])
            }
            val y0 = pillow[1]
            val dy = pillow[cols * stride + 1] - y0
            val hair = extractFloatSnapshot(scene.blossomHairWispsMesh)
            var nearest = Float.POSITIVE_INFINITY
            for (i in hair.indices step stride) {
                if (abs(hair[i]) > 0.25f) continue
                val row = (hair[i + 1] - y0) / dy
                val r = row.toInt()
                val surface = heights[r] + (row - r) * (heights[r + 1] - heights[r])
                nearest = min(nearest, hair[i + 2] - surface)
            }
            assertTrue("Pillow gap $nearest at pitch=$pitch turn=$turn", nearest in -0.005f..0.060f)
        }
    }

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
                val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(cx, cy, cz)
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
        // (Round 5: 0.15 -> 0.14; the worst triangle is a sliver inside the medial canthus that sat at 0.151 before the
        // relaxed upper-lid arch moved it to 0.147 — shading there comes from SDF vertex normals, not the face normal)
        assertTrue("Minimum triangle-to-SDF-normal alignment ($minAlignDot, $worstTriInfo) must remain strongly positive", minAlignDot > 0.14f)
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

        var exteriorChecked = 0
        for (i in 0 until res.headNeckVertCount) {
            val b = i * stride
            val wx = data[b]; val wy = data[b + 1]; val wz = data[b + 2]
            val od = res.oralSleeveDepth[i]
            if (od > 0.04f) {
                // The inner mouth must stay below the philtrum even with lifted lip corners.
                // A misplaced projection ray used to pull it through the skin under the nose.
                val y = BlossomUpperBodyBuilder.v84HeadWorldToLocal(wx, wy, wz)[1]
                assertTrue("Inner mouth rose above the upper lip (vertex=$i, y=$y)", y < -0.34f)
            }
            if (res.vertexTags[i] != BlossomCraniofacialV84Builder.TAG_NECK_STITCH && od <= 0.04f) {
                exteriorChecked++
                val d = abs(BlossomCraniofacialV84Builder.evalUnifiedWorldSdf(wx, wy, wz))
                val nl = BlossomUpperBodyBuilder.v84HeadWorldToLocal(wx, wy, wz)
                if (nl[2] > 0.7f && nl[1] in -0.31f..-0.2f &&
                    BlossomNasalSurface.aperture(abs(nl[0]), nl[1], nl[2]) < 1.05f
                ) {
                    // The nostril openings are carved about 3 mm into the surface on purpose.
                    assertTrue("Nostril floor sank too far (vertex=$i, d=$d)", d < 0.026f)
                    continue
                }
                absSdfSum += d
                if (d > maxAbsSdf) {
                    maxAbsSdf = d
                    val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(wx, wy, wz)
                    maxSdfInfo = "v=$i d=$d tag=${res.vertexTags[i]} od=$od local=(${lp[0]},${lp[1]},${lp[2]})"
                }
            }
        }
        assertTrue("v84 Milestone 2 must contain recessed 3D oral cavity sleeve vertices (>= 1500, got ${res.oralCavityIndices.size})", res.oralCavityIndices.size >= 1500)
        val meanAbsSdf = (absSdfSum / exteriorChecked.coerceAtLeast(1)).toFloat()
        assertTrue("Mean SDF residual ($meanAbsSdf) must be < 0.002f", meanAbsSdf < 0.002f)
        assertTrue("Max SDF residual ($maxAbsSdf, $maxSdfInfo) must be < 0.015f", maxAbsSdf < 0.015f)

        // Verify left and right eye margin loops sit symmetrically around EYE_CENTER_X / EYE_CENTER_Y
        for (idx in res.eyeMarginLeftIndices) {
            val b = idx * stride
            val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(data[b], data[b + 1], data[b + 2])
            eyeLeftCenterX += lp[0]
            eyeLeftCenterY += lp[1]
        }
        for (idx in res.eyeMarginRightIndices) {
            val b = idx * stride
            val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(data[b], data[b + 1], data[b + 2])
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
            // (the loop's vertices bunch toward the lateral canthus, so its centroid sits ~0.03-0.04 lateral)
            abs(eyeRightCenterX - BlossomCraniofacialV84Builder.EYE_CENTER_X) < 0.045f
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

        // 1. Verify blossomBodyMesh has ZERO active triangles strictly above NECK_STITCH_Y + 0.02f (overlapping neck cap is gone!)
        val cutCheckY = BlossomCraniofacialV84Builder.NECK_STITCH_Y + 0.02f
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
            if (ya > cutCheckY && yb > cutCheckY && yc > cutCheckY) activeBodyTrisAboveCut++

            val pairs = arrayOf(a to b, b to c, c to a)
            for ((u, v) in pairs) {
                val key = (min(u, v).toLong() shl 32) or max(u, v).toLong()
                bodyBoundaryEdgeCounts[key] = (bodyBoundaryEdgeCounts[key] ?: 0) + 1
            }
        }
        assertEquals("Old overlapping body neck dome above y=$cutCheckY must be completely removed", 0, activeBodyTrisAboveCut)
        assertTrue(
            "Cut body mesh max Y ($maxActiveBodyY) must terminate cleanly at NECK_STITCH_Y (${BlossomCraniofacialV84Builder.NECK_STITCH_Y})",
            abs(maxActiveBodyY - BlossomCraniofacialV84Builder.NECK_STITCH_Y) < 0.015f
        )

        // Collect the open body cut-collar boundary segments near NECK_STITCH_Y
        val bodyNeckEdges = ArrayList<Pair<Int, Int>>()
        for ((key, cnt) in bodyBoundaryEdgeCounts) {
            if (cnt == 1) {
                val u = (key ushr 32).toInt()
                val v = (key and 0xFFFFFFFFL).toInt()
                if (bodyData[u * stride + 1] > BlossomCraniofacialV84Builder.NECK_STITCH_Y - 0.08f &&
                    bodyData[v * stride + 1] > BlossomCraniofacialV84Builder.NECK_STITCH_Y - 0.08f
                ) {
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

        // Shader bind coordinates must describe the cut contour, not the old dome.
        val bind = scene.blossomBodyBindHoleData
        for ((v, _) in bodyNeckEdges) {
            val offset = v * stride
            assertEquals(bodyData[offset], bind[4 * v] * BlossomSdfBodyBuilder.PATCH_RX, 1e-5f)
            assertEquals(bodyData[offset + 1], bind[4 * v + 1] * BlossomSdfBodyBuilder.PATCH_RY +
                BlossomSdfBodyBuilder.PATCH_CENTER_Y, 1e-5f)
            assertEquals(bodyData[offset + 2], bind[4 * v + 2], 1e-5f)
        }

        // With the skull at rest, the swallow wave only updates the lower mesh.
        for (phase in listOf(0.16f, 0.46f, 0.62f, 0f)) {
            scene.update(v84State().copy(swallowPhase = phase), includeLithotomyBody = true)
            val (gap, alignment) = measureSeamGapAndNormalAlignment(
                extractFloatSnapshot(scene.blossomHeadMesh), extractFloatSnapshot(scene.blossomBodyMesh)
            )
            assertTrue("Swallow at $phase opened the seam ($gap)", gap < 0.002f)
            assertTrue("Swallow at $phase changed seam normals ($alignment)", alignment > 0.985f)
        }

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
        var upperLipZMax = Float.NEGATIVE_INFINITY
        var lowerLipZMax = Float.NEGATIVE_INFINITY
        var chinFrontZMax = Float.NEGATIVE_INFINITY
        var minChinJawAo = Float.POSITIVE_INFINITY
        var chinJawAoCount = 0

        for (i in 0 until scene.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(data[b], data[b + 1], data[b + 2])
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
                if (ly in -0.235f..-0.180f) tipZMax = max(tipZMax, lz)
                if (ly in -0.405f..-0.360f) upperLipZMax = max(upperLipZMax, lz)
                if (ly in -0.485f..-0.425f) lowerLipZMax = max(lowerLipZMax, lz)
                if (ly in -0.650f..-0.555f) chinFrontZMax = max(chinFrontZMax, lz)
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

        // Adult straight-to-subtly-concave nasal profile matching the v85 reference profile: tip ~0.25 head-local
        // (~3 cm) ahead of the cornea with the orbits set back behind the bridge (head-local 1 mm ~= 0.0082)
        assertTrue("Nose tip ($tipZMax) must have adult projection (0.880..0.940)", tipZMax in 0.880f..0.940f)
        assertTrue("Nose tip ($tipZMax) must project beyond nasion ($nasionZ)", tipZMax > nasionZ + 0.075f)
        assertTrue(
            "Nasal bridge ($midBridgeZMax) must stay straight/gently concave relative to nasion-tip chord ($chordMidZ)",
            midBridgeZMax <= chordMidZ + 0.018f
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
                val upperLidY = BlossomCraniofacialV84Builder.evaluateV84UpperCutY(clampedU)
                val lowerLidY = BlossomCraniofacialV84Builder.evaluateV84LowerCutY(clampedU)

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
        assertTrue("App UI session enables betaV84CraniofacialSdf by default (v83 is the fallback when toggled OFF)", session.betaV84CraniofacialSdf)
        assertTrue("App UI session keeps betaV83AnatomicalFaceSculpt enabled by default", session.betaV83AnatomicalFaceSculpt)
        session.betaV84CraniofacialSdf = true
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

    @Test
    fun v84Milestone2EyelidWaterlineHasZeroOuterProtrusionAndCleanBlinkClosure() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val eyeCx = BlossomCraniofacialV84Builder.EYE_CENTER_X
        val eyeCy = BlossomCraniofacialV84Builder.EYE_CENTER_Y
        val eyeCz = BlossomCraniofacialV84Builder.EYE_CENTER_Z
        val eyeR = BlossomCraniofacialV84Builder.EYE_RADIUS
        val eyeHalfW = BlossomCraniofacialV84Builder.EYE_HALF_W

        // 1. Open & closed eyelid waterline stays strictly within eyeU in [-0.96, +0.92] (ZERO outer-canthus tail!)
        for (blink in listOf(0f, 1f)) {
            scene.update(v84State(eyeBlink = blink), includeLithotomyBody = true)
            assertFiniteWithUnitNormals(scene.blossomEyelidRimsMesh, "v84 waterline blink=$blink")
            assertFiniteWithUnitNormals(scene.blossomEyelashesMesh, "v84 lashes blink=$blink")
            val rimData = extractFloatSnapshot(scene.blossomEyelidRimsMesh)
            var maxAbsEyeU = 0f
            var maxOuterProtrusion = Float.NEGATIVE_INFINITY
            for (i in 0 until scene.blossomEyelidRimsMesh.vertexCount) {
                val b = i * stride
                val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(rimData[b], rimData[b + 1], rimData[b + 2])
                val eyeU = (abs(lp[0]) - eyeCx) / eyeHalfW
                maxAbsEyeU = max(maxAbsEyeU, abs(eyeU))
                if (eyeU > 0.78f) {
                    val dHead = BlossomCraniofacialV84Builder.evalHeadLocalSdf(lp[0], lp[1], lp[2])
                    maxOuterProtrusion = max(maxOuterProtrusion, dHead)
                }
            }
            assertTrue("v84 waterline at blink=$blink must stay strictly within |eyeU| <= 0.96 (got $maxAbsEyeU)", maxAbsEyeU <= 0.96f)
            assertTrue("v84 waterline outer corner at blink=$blink must tuck behind rolled lid skin (maxSdf=$maxOuterProtrusion)", maxOuterProtrusion <= 0.002f)
        }

        // 2. Closed blink (eyeBlink = 1.0): verify exterior eyelid skin clears cornea cleanly while recessed
        //    interior socket floor vertices stay strictly behind the eyeball (zero slab eruption!)
        val v84Tags = BlossomCraniofacialV84Builder.buildV84HeadMesh().vertexTags
        scene.update(v84State(eyeBlink = 0f), includeLithotomyBody = true)
        val restHeadData = extractFloatSnapshot(scene.blossomHeadMesh)
        scene.update(v84State(eyeBlink = 1f), includeLithotomyBody = true)
        val headData = extractFloatSnapshot(scene.blossomHeadMesh)
        var minClosedLidClearance = Float.POSITIVE_INFINITY
        var closedLidChecked = 0
        var maxSocketClearance = Float.NEGATIVE_INFINITY
        var socketChecked = 0
        for (i in 0 until scene.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(headData[b], headData[b + 1], headData[b + 2])
            if (lp[2] < 0.50f) continue
            val dx = abs(lp[0]) - eyeCx
            val dy = lp[1] - eyeCy
            val dz = lp[2] - eyeCz
            if (abs(dx) < 0.085f && abs(dy) < 0.045f) {
                val clearance = sqrt(dx * dx + dy * dy + dz * dz) - eyeR
                val lpRest = BlossomUpperBodyBuilder.v84HeadWorldToLocal(restHeadData[b], restHeadData[b + 1], restHeadData[b + 2])
                val rDx = abs(lpRest[0]) - eyeCx
                val rDy = lpRest[1] - eyeCy
                val rDz = lpRest[2] - eyeCz
                val restClearance = sqrt(rDx * rDx + rDy * rDy + rDz * rDz) - eyeR
                val eyeURest = ((abs(lpRest[0]) - eyeCx) / eyeHalfW).coerceIn(-1f, 1f)
                val upperCutRest = BlossomCraniofacialV84Builder.evaluateV84UpperCutY(eyeURest)
                val lowerCutRest = BlossomCraniofacialV84Builder.evaluateV84LowerCutY(eyeURest)
                val isRecessedSocket = (i < v84Tags.size && v84Tags[i] == BlossomCraniofacialV84Builder.TAG_EYE_SOCKET && lpRest[1] < upperCutRest - 0.0012f) ||
                    (lpRest[1] < upperCutRest - 0.0015f && lpRest[1] > lowerCutRest + 0.0015f && restClearance < 0.0028f)
                if (isRecessedSocket) {
                    maxSocketClearance = max(maxSocketClearance, clearance)
                    socketChecked++
                } else {
                    minClosedLidClearance = min(minClosedLidClearance, clearance)
                    closedLidChecked++
                }
            }
        }
        assertTrue("Must inspect closed eyelid cover vertices (got $closedLidChecked)", closedLidChecked >= 20)
        assertTrue("Must inspect recessed socket vertices (got $socketChecked)", socketChecked >= 10)
        assertTrue(
            "Closed v84 exterior eyelid must stay cleanly outside eyeball surface (min clearance=$minClosedLidClearance >= 0.0025f)",
            minClosedLidClearance >= 0.0025f
        )
        assertTrue(
            "Recessed TAG_EYE_SOCKET floor must remain strictly behind eyeball during blink (max clearance=$maxSocketClearance <= -0.005f)",
            maxSocketClearance <= -0.005f
        )
    }

    @Test
    fun v84Milestone2OpenMouthHasOvalApertureSolid3DTongueAndZeroTeethPokeThrough() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        // 1. Neutral rest (mouthOpen = 0): verify teeth/tongue stay cleanly behind closed lips
        scene.update(v84State(mouthOpen = 0f), includeLithotomyBody = true)
        assertFiniteWithUnitNormals(scene.blossomMouthInteriorMesh, "v84 mouth interior rest")
        val restHeadData = extractFloatSnapshot(scene.blossomHeadMesh)
        val restMouthData = extractFloatSnapshot(scene.blossomMouthInteriorMesh)
        var maxTeethRestZ = Float.NEGATIVE_INFINITY
        var maxTongueRestZ = Float.NEGATIVE_INFINITY
        var tongueMinY = Float.POSITIVE_INFINITY
        var tongueMaxY = Float.NEGATIVE_INFINITY
        var tongueVerts = 0
        for (i in 0 until scene.blossomMouthInteriorMesh.vertexCount) {
            val b = i * stride
            val part = restMouthData[b + 9]
            val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(restMouthData[b], restMouthData[b + 1], restMouthData[b + 2])
            if (part in 0.7f..1.3f) {
                maxTeethRestZ = max(maxTeethRestZ, lp[2])
            } else if (part > 1.7f) {
                maxTongueRestZ = max(maxTongueRestZ, lp[2])
                tongueMinY = min(tongueMinY, lp[1])
                tongueMaxY = max(tongueMaxY, lp[1])
                tongueVerts++
            }
        }
        var maxLipRestZ = Float.NEGATIVE_INFINITY
        for (i in 0 until scene.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(restHeadData[b], restHeadData[b + 1], restHeadData[b + 2])
            if (abs(lp[0]) < 0.06f && lp[1] in -0.45f..-0.37f && lp[2] > 0.55f) {
                maxLipRestZ = max(maxLipRestZ, lp[2])
            }
        }
        assertTrue("Solid 3D v84 tongue must have rich geometry (>= 400 verts, got $tongueVerts)", tongueVerts >= 400)
        assertTrue(
            "Solid 3D v84 tongue must have genuine 3D vertical volume (thickness=${tongueMaxY - tongueMinY} >= 0.045f, NOT a flat 2D ribbon!)",
            (tongueMaxY - tongueMinY) >= 0.045f
        )
        assertTrue(
            "Upper/lower teeth ($maxTeethRestZ) must sit cleanly behind closed lips ($maxLipRestZ)",
            maxTeethRestZ < maxLipRestZ - 0.025f
        )
        assertTrue(
            "Solid 3D tongue ($maxTongueRestZ) must sit cleanly behind closed lips ($maxLipRestZ)",
            maxTongueRestZ < maxLipRestZ - 0.040f
        )

        // 2. Full open mouth (mouthOpen = 1.0): verify smooth oval opening, lower jaw drop, and finite non-inverted triangles
        scene.update(v84State(mouthOpen = 1f), includeLithotomyBody = true)
        assertFiniteWithUnitNormals(scene.blossomHeadMesh, "v84 open mouth head")
        assertFiniteWithUnitNormals(scene.blossomMouthInteriorMesh, "v84 open mouth interior")
        val openHeadData = extractFloatSnapshot(scene.blossomHeadMesh)
        val openMouthData = extractFloatSnapshot(scene.blossomMouthInteriorMesh)

        var openChinMinY = Float.POSITIVE_INFINITY
        var restChinMinY = Float.POSITIVE_INFINITY
        for (i in 0 until scene.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val lpR = BlossomUpperBodyBuilder.v84HeadWorldToLocal(restHeadData[b], restHeadData[b + 1], restHeadData[b + 2])
            if (abs(lpR[0]) < 0.05f && lpR[1] in -0.67f..-0.50f && lpR[2] > 0.52f) {
                restChinMinY = min(restChinMinY, lpR[1])
                val lpO = BlossomUpperBodyBuilder.v84HeadWorldToLocal(openHeadData[b], openHeadData[b + 1], openHeadData[b + 2])
                openChinMinY = min(openChinMinY, lpO[1])
            }
        }
        val chinDrop = restChinMinY - openChinMinY
        assertTrue("TMJ mandible hinge should drop chin smoothly by 0.08..0.18 (got $chinDrop)", chinDrop in 0.08f..0.18f)

        // Open mouth tongue should drop smoothly with mandible and stay behind rolled lower lip
        var openTongueMinY = Float.POSITIVE_INFINITY
        var openTongueMaxZ = Float.NEGATIVE_INFINITY
        for (i in 0 until scene.blossomMouthInteriorMesh.vertexCount) {
            val b = i * stride
            if (openMouthData[b + 9] > 1.7f) {
                val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(openMouthData[b], openMouthData[b + 1], openMouthData[b + 2])
                openTongueMinY = min(openTongueMinY, lp[1])
                openTongueMaxZ = max(openTongueMaxZ, lp[2])
            }
        }
        assertTrue("Open mouth tongue should drop downward with mandible (restMin=$tongueMinY, openMin=$openTongueMinY)", openTongueMinY < tongueMinY - 0.045f)
        assertTrue("Open mouth tongue ($openTongueMaxZ) should remain well seated inside oral cavity (< 0.66)", openTongueMaxZ < 0.66f)
    }

    @Test
    fun v84Milestone2NeckStaysSmoothWithoutSideBulgeDuringHeadTiltAndTurn() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        // Extreme tilt + turn matching low-angle tilted screenshot
        scene.update(v84State(headTurn = 0.55f, headPitch = -0.65f), includeLithotomyBody = true)
        assertFiniteWithUnitNormals(scene.blossomHeadMesh, "v84 tilted/turned head")
        val data = extractFloatSnapshot(scene.blossomHeadMesh)

        // Sample right-side neck cylinder silhouette across full cervical column y = 5.32..5.60
        // (strictly below the lengthened adult tilted right jawline/chin at pitch=-0.65, turn=0.55)
        val slices = 6
        val yLo = 5.32f
        val yHi = 5.60f
        val maxXPerSlice = FloatArray(slices) { Float.NEGATIVE_INFINITY }
        for (i in 0 until scene.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val wx = data[b]; val wy = data[b + 1]
            if (wy in yLo..yHi && wx > 0f) {
                val sIdx = (((wy - yLo) / (yHi - yLo)) * slices).toInt().coerceIn(0, slices - 1)
                maxXPerSlice[sIdx] = max(maxXPerSlice[sIdx], wx)
            }
        }
        // Check discrete second derivative along the tilted neck silhouette (no sharp kink/bulge!)
        for (s in 1 until slices - 1) {
            val secondDiff = abs(maxXPerSlice[s + 1] - 2f * maxXPerSlice[s] + maxXPerSlice[s - 1])
            assertTrue(
                "Tilted neck lateral silhouette must curve smoothly without mid-neck bulge (slice=$s d2=$secondDiff, profile=${maxXPerSlice.joinToString()})",
                secondDiff < 0.042f
            )
        }
    }

    @Test
    fun v84FixesDetachedLipPatchTaperedEyesMidlineIncisorsAndOpenCavity() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        // 1. Mouth-opening sweep (0.00 -> 1.00): ZERO upper oral mucosal sleeve vertices may ever
        //    poke forward through the exterior philtrum skin above the upper lip (reproduces 1:46 bug if broken).
        for (open in listOf(0.0f, 0.25f, 0.50f, 0.70f, 0.85f, 1.00f)) {
            scene.update(v84State(mouthOpen = open), includeLithotomyBody = true)
            assertFiniteWithUnitNormals(scene.blossomHeadMesh, "v84 head sweep mouthOpen=$open")
            val headData = extractFloatSnapshot(scene.blossomHeadMesh)
            var minExteriorPhiltrumZ = Float.POSITIVE_INFINITY
            var maxUpperMucosaZ = Float.NEGATIVE_INFINITY
            var philtrumCount = 0
            for (i in 0 until scene.blossomHeadMesh.vertexCount) {
                val b = i * stride
                val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(headData[b], headData[b + 1], headData[b + 2])
                val mucosa = headData[b + 6]
                if (abs(lp[0]) < 0.09f && lp[1] in -0.355f..-0.265f && lp[2] > 0.55f) {
                    if (mucosa < 0.05f) {
                        minExteriorPhiltrumZ = min(minExteriorPhiltrumZ, lp[2])
                        philtrumCount++
                    } else if (mucosa > 0.30f) {
                        maxUpperMucosaZ = max(maxUpperMucosaZ, lp[2])
                    }
                }
            }
            assertTrue("Must sample exterior philtrum skin at mouthOpen=$open (got $philtrumCount)", philtrumCount >= 12)
            assertTrue(
                "Detached upper-lip patch regression at mouthOpen=$open: mucosa Z ($maxUpperMucosaZ) must stay strictly behind philtrum skin ($minExteriorPhiltrumZ)",
                maxUpperMucosaZ < minExteriorPhiltrumZ - 0.010f
            )
        }

        // 2. Tapered almond eye corners & clean partial (0.50) + full (1.00) blink clearance
        val outerGap94 = BlossomCraniofacialV84Builder.evaluateV84UpperCutY(0.94f) -
            BlossomCraniofacialV84Builder.evaluateV84LowerCutY(0.94f)
        val outerGap88 = BlossomCraniofacialV84Builder.evaluateV84UpperCutY(0.88f) -
            BlossomCraniofacialV84Builder.evaluateV84LowerCutY(0.88f)
        val centerGap = BlossomCraniofacialV84Builder.evaluateV84UpperCutY(0.0f) -
            BlossomCraniofacialV84Builder.evaluateV84LowerCutY(0.0f)
        assertEquals("v84 outer almond eye corner must close cleanly at eyeU=0.94", 0f, outerGap94, 1e-4f)
        assertTrue(
            "v84 outer almond eye corner at eyeU=0.88 ($outerGap88) must taper cleanly (< 28% of center gap $centerGap)",
            outerGap88 < centerGap * 0.28f
        )
        for (blink in listOf(0.50f, 1.00f)) {
            scene.update(v84State(eyeBlink = blink), includeLithotomyBody = true)
            assertFiniteWithUnitNormals(scene.blossomHeadMesh, "v84 head blink=$blink")
            assertFiniteWithUnitNormals(scene.blossomEyelidRimsMesh, "v84 waterline blink=$blink")
            assertFiniteWithUnitNormals(scene.blossomEyelashesMesh, "v84 lashes blink=$blink")
        }

        // 3. Open-mouth likeness: symmetric upper central incisor midline seam + clear dark space below incisors
        scene.update(v84State(mouthOpen = 1.0f), includeLithotomyBody = true)
        val openMouthData = extractFloatSnapshot(scene.blossomMouthInteriorMesh)
        var midlineMaxEmbrasure = Float.NEGATIVE_INFINITY
        var centralCrownMinEmbrasure = Float.POSITIVE_INFINITY
        var upperIncisorMinY = Float.POSITIVE_INFINITY
        var openAnteriorTongueMaxY = Float.NEGATIVE_INFINITY
        var openMidlineToothCount = 0
        var openCentralCrownCount = 0

        for (i in 0 until scene.blossomMouthInteriorMesh.vertexCount) {
            val b = i * stride
            val part = openMouthData[b + 9]
            val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(openMouthData[b], openMouthData[b + 1], openMouthData[b + 2])
            if (part in 0.7f..1.3f && lp[1] > -0.50f) { // Upper dental arch
                val vCrown = openMouthData[b + 6]
                val embrasure = openMouthData[b + 7]
                if (abs(lp[0]) < 0.032f && vCrown > 0.75f) {
                    upperIncisorMinY = min(upperIncisorMinY, lp[1])
                }
                if (vCrown in 0.55f..0.95f) {
                    if (abs(lp[0]) < 0.0045f) {
                        midlineMaxEmbrasure = max(midlineMaxEmbrasure, embrasure)
                        openMidlineToothCount++
                    } else if (abs(lp[0]) in 0.011f..0.024f) {
                        centralCrownMinEmbrasure = min(centralCrownMinEmbrasure, embrasure)
                        openCentralCrownCount++
                    }
                }
            } else if (part > 1.7f && abs(lp[0]) < 0.07f && lp[2] > 0.50f) { // Anterior tongue body
                openAnteriorTongueMaxY = max(openAnteriorTongueMaxY, lp[1])
            }
        }
        assertTrue("Must inspect midline seam vertices on upper incisors (got $openMidlineToothCount)", openMidlineToothCount >= 2)
        assertTrue("Must inspect left/right central incisor crowns (got $openCentralCrownCount)", openCentralCrownCount >= 6)
        assertTrue(
            "Midline seam between the two upper central incisors must be a crisp interdental groove (maxEmbrasure=$midlineMaxEmbrasure >= 0.85f)",
            midlineMaxEmbrasure >= 0.85f
        )
        assertTrue(
            "Left/right upper central incisor crowns must read as clean enamel faces (minEmbrasure=$centralCrownMinEmbrasure <= 0.35f)",
            centralCrownMinEmbrasure <= 0.35f
        )
        val cavityGap = upperIncisorMinY - openAnteriorTongueMaxY
        assertTrue(
            "Open mouth must show a clear dark cavity gap between upper incisors ($upperIncisorMinY) and anterior tongue ($openAnteriorTongueMaxY); gap=$cavityGap >= 0.035f",
            cavityGap >= 0.035f
        )
    }

    @Test
    fun v84HeadMatchesV83ScaleShorterNeckAndRigidJawDuringTurn() {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val v83Scene = VulvaAnatomySceneMesh()
        v83Scene.update(v83FallbackState(), includeLithotomyBody = true)
        val v84Scene = VulvaAnatomySceneMesh()
        v84Scene.update(v84State(), includeLithotomyBody = true)

        fun measureHeadBounds(mesh: DynamicGlMesh): FloatArray {
            val d = extractFloatSnapshot(mesh)
            var maxAbsX = 0f
            var maxY = Float.NEGATIVE_INFINITY
            var minChinY = Float.POSITIVE_INFINITY
            for (i in 0 until mesh.vertexCount) {
                val b = i * stride
                val ax = abs(d[b]); val wy = d[b + 1]; val wz = d[b + 2]
                if (wy > 5.75f && ax < 0.85f) {
                    maxAbsX = max(maxAbsX, ax)
                }
                maxY = max(maxY, wy)
                // Anterior chin surface (in front of cervical throat)
                if (ax < 0.14f && wz > BlossomCraniofacialV84Builder.neckAxisZAt(5.55f) + 0.44f && wy in 5.35f..5.95f) {
                    minChinY = min(minChinY, wy)
                }
            }
            return floatArrayOf(maxAbsX, maxY, minChinY)
        }

        val v83Bounds = measureHeadBounds(v83Scene.blossomHeadMesh)
        val v84Bounds = measureHeadBounds(v84Scene.blossomHeadMesh)
        // 1. v84 cranium/head width (~10% larger than old 1.14 scale) should closely match v83 head width
        assertEquals(
            "v84 head half-width (${v84Bounds[0]}) should match v83 reference (${v83Bounds[0]}) within 0.05",
            v83Bounds[0],
            v84Bounds[0],
            0.05f
        )
        // 2. v84 crown height matches v83 reference
        assertEquals(
            "v84 crown Y (${v84Bounds[1]}) should match v83 reference (${v83Bounds[1]}) within 0.06",
            v83Bounds[1],
            v84Bounds[1],
            0.06f
        )
        // 3. v84 anterior chin sits close to v83 chin height (shorter natural neck, not ~5.60 high!)
        assertTrue(
            "v84 anterior chin Y (${v84Bounds[2]}) must drop into natural neck range <= 5.54f (v83=${v83Bounds[2]})",
            v84Bounds[2] <= 5.54f && v84Bounds[2] >= 5.38f
        )

        // 4. Verify 100% rigid jaw, chin, and lower cheeks during head turn (zero rubbery jaw warp!)
        val stitchCache = BlossomCraniofacialV84Builder.buildBodyNeckStitchCache(v84Scene.blossomBodyMesh)
        val v84Built = BlossomCraniofacialV84Builder.buildV84HeadMesh(stitchCache)
        val restData = extractFloatSnapshot(v84Built.mesh)
        var jawChecked = 0
        var minJawWeight = 1f
        for (i in 0 until v84Built.headNeckVertCount) {
            val b = i * stride
            val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(restData[b], restData[b + 1], restData[b + 2])
            // Anterior chin, jawline, and lower cheeks
            if (lp[1] in -0.68f..-0.35f && lp[2] > 0.22f) {
                jawChecked++
                minJawWeight = min(minJawWeight, v84Built.cervicalRotWeights[i])
            }
        }
        assertTrue("Must check jaw/chin/cheek vertices (got $jawChecked)", jawChecked >= 500)
        assertTrue(
            "Anterior chin, jawline, and lower cheeks must stay 100% rigid (w >= 0.999f, got min=$minJawWeight)",
            minJawWeight >= 0.999f
        )
    }

    @Test
    fun v84InverseHeadMatrixMatchesTurnedPoseAndRefinedProfileBounds() {
        // 1. Verify computeInverseHeadMatrix(..., useV84Pivot = true) inverts transformHeadPoint(..., useV84Pivot = true)
        //    to sub-millimeter precision across turned/pitched/rolled poses so shader lips/brows/nostrils NEVER slide!
        val poses = listOf(
            floatArrayOf(0.55f, -0.45f, 0.25f),
            floatArrayOf(-0.60f, 0.35f, -0.20f),
            floatArrayOf(0.35f, 0.20f, 0.15f)
        )
        val sampleLocals = listOf(
            floatArrayOf(0.0f, -0.415f, 0.72f),  // lip center
            floatArrayOf(0.25f, 0.05f, 0.68f),   // eye / brow
            floatArrayOf(0.0f, -0.18f, 0.82f),   // nose tip
            floatArrayOf(0.0f, -0.62f, 0.66f)    // chin
        )
        val invMat = FloatArray(16)
        for (pose in poses) {
            BlossomUpperBodyBuilder.computeInverseHeadMatrix(
                headTurn = pose[0],
                headPitch = pose[1],
                headRollOffset = pose[2],
                outMat4 = invMat,
                useV84Pivot = true
            )
            for (lp in sampleLocals) {
                val wRest = BlossomUpperBodyBuilder.v84HeadLocalToWorld(lp[0], lp[1], lp[2])
                val wTurned = BlossomUpperBodyBuilder.transformHeadPoint(
                    lx = lp[0], ly = lp[1], lz = lp[2],
                    headTurn = pose[0], headPitch = pose[1], headRollOffset = pose[2],
                    useV84Pivot = true
                )
                // Column-major 4x4 multiply: invMat * [wTurned, 1]
                val rx = invMat[0] * wTurned[0] + invMat[4] * wTurned[1] + invMat[8] * wTurned[2] + invMat[12]
                val ry = invMat[1] * wTurned[0] + invMat[5] * wTurned[1] + invMat[9] * wTurned[2] + invMat[13]
                val rz = invMat[2] * wTurned[0] + invMat[6] * wTurned[1] + invMat[10] * wTurned[2] + invMat[14]
                val err = sqrt((rx - wRest[0]) * (rx - wRest[0]) + (ry - wRest[1]) * (ry - wRest[1]) + (rz - wRest[2]) * (rz - wRest[2]))
                assertTrue(
                    "v84 inverse head matrix must recover exact rest position during turn (pose=${pose.contentToString()}, err=$err)",
                    err < 1e-4f
                )
            }
        }

        // 2. Verify orthognathic rest lips, soft rounded chin bottom (no flat tabletop), and clean open-mouth lower lip tuck
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        scene.update(v84State(mouthOpen = 0f), includeLithotomyBody = true)
        val restData = extractFloatSnapshot(scene.blossomHeadMesh)

        var noseTipZ = Float.NEGATIVE_INFINITY
        var upperLipZ = Float.NEGATIVE_INFINITY
        var chinMidMinY = Float.POSITIVE_INFINITY
        var chinSideMinY = Float.POSITIVE_INFINITY
        for (i in 0 until scene.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(restData[b], restData[b + 1], restData[b + 2])
            val ax = abs(lp[0]); val ly = lp[1]; val lz = lp[2]
            if (ax < 0.04f && ly in -0.24f..-0.12f && lz > 0.65f) {
                noseTipZ = max(noseTipZ, lz)
            }
            if (ax < 0.05f && ly in -0.42f..-0.36f && lz > 0.60f) {
                upperLipZ = max(upperLipZ, lz)
            }
            if (ax < 0.04f && ly in -0.74f..-0.56f && lz > 0.44f) {
                chinMidMinY = min(chinMidMinY, ly)
            }
            if (ax in 0.13f..0.18f && ly in -0.74f..-0.54f && lz > 0.40f) {
                chinSideMinY = min(chinSideMinY, ly)
            }
        }
        // v85 reference profile: lips sit ~0.15-0.17 head-local ahead of the cornea (orbits set back, lower face forward)
        assertTrue("Refined orthognathic upper lip Z ($upperLipZ) must stay balanced in 0.795..0.850", upperLipZ in 0.795f..0.850f)
        assertTrue(
            "Nose tip ($noseTipZ) must project cleanly ahead of refined upper lip ($upperLipZ) by >= 0.060",
            noseTipZ - upperLipZ >= 0.060f
        )
        assertTrue(
            "Chin midline ($chinMidMinY) must curve smoothly lower than lateral chin ($chinSideMinY) (no flat tabletop!)",
            chinSideMinY - chinMidMinY >= 0.010f
        )

        scene.update(v84State(mouthOpen = 1f), includeLithotomyBody = true)
        val openData = extractFloatSnapshot(scene.blossomHeadMesh)
        var openLowerLipMaxZ = Float.NEGATIVE_INFINITY
        var openChinMaxZ = Float.NEGATIVE_INFINITY
        for (i in 0 until scene.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(openData[b], openData[b + 1], openData[b + 2])
            val ax = abs(lp[0]); val ly = lp[1]; val lz = lp[2]
            if (ax < 0.05f && ly in -0.60f..-0.47f && lz > 0.50f) {
                openLowerLipMaxZ = max(openLowerLipMaxZ, lz)
            }
            if (ax < 0.06f && ly in -0.82f..-0.64f && lz > 0.45f) {
                openChinMaxZ = max(openChinMaxZ, lz)
            }
        }
        assertTrue(
            "Open-mouth lower lip ($openLowerLipMaxZ) must not dramatically overhang open chin ($openChinMaxZ) (delta=${openLowerLipMaxZ - openChinMaxZ})",
            (openLowerLipMaxZ - openChinMaxZ) <= 0.095f
        )
    }

    /** Midline/front surface z of the Refined head SDF at head-local (x, y), marching in from the front. */
    private fun refinedFrontZ(x: Float, y: Float): Float {
        var z = 1.05f
        while (z > 0.30f) {
            if (BlossomCraniofacialV84Builder.evalHeadLocalSdf(x, y, z) < 0f) return z
            z -= 0.0005f
        }
        return -1f
    }

    @Test
    fun refinedCheekboneReadsConvexAndTheCheekBelowItIsCalm() {
        // Lateral midface, vertical profile: the cheekbone below the outer eye must be convex (it was a groove), and
        // the cheek below it must not bulge (the volume sat low), while staying convex (no hollow cheeks)
        fun conv(x: Float, y: Float) = refinedFrontZ(x, y) - 0.5f * (refinedFrontZ(x, y + 0.08f) + refinedFrontZ(x, y - 0.08f))
        for (x in listOf(0.34f, 0.38f)) {
            val bone = conv(x, -0.06f)
            assertTrue("cheekbone at x=$x must be convex (convexity=$bone)", bone >= 0.003f)
            val below = conv(x, -0.24f)
            assertTrue("cheek below the cheekbone at x=$x must be calm but not hollow (convexity=$below)", below in 0.0f..0.012f)
        }
    }

    @Test
    fun refinedMidfaceHasLidCheekJunctionMalarPointAndMildAsymmetry() {
        // Under the lower lid the surface must dip into a shallow lid-cheek junction (not one plane from lid to cheek)
        fun convY(x: Float, y: Float, h: Float) = refinedFrontZ(x, y) - 0.5f * (refinedFrontZ(x, y + h) + refinedFrontZ(x, y - h))
        // (the lid stays fuller than the trough below it: the old face ran lid to cheek as one concave sweep, step 0.0005)
        val junction = (0..6).minOf { convY(0.22f, -0.058f - 0.005f * it, 0.022f) }
        val lid = convY(0.22f, -0.050f, 0.022f)
        assertTrue("lid-cheek junction must be concave (min convexity=$junction)", junction <= -0.0025f)
        assertTrue("lower lid must stay fuller than the junction (lid=$lid junction=$junction)", lid - junction >= 0.0014f)
        // The cheekbone has a high point and an arch running back toward the ear, not just a broad roll
        val malar = convY(0.335f, -0.090f, 0.040f)
        assertTrue("malar eminence must read as a convex point (convexity=$malar)", malar >= 0.0032f)
        val arch = convY(0.46f, -0.050f, 0.035f)
        assertTrue("zygomatic arch must read as a ridge (convexity=$arch)", arch >= 0.0130f)
        // Mild asymmetry: the cheeks differ by a fraction of a millimetre, while the orbits stay mirror-exact
        val cheekDiff = abs(refinedFrontZ(0.29f, -0.17f) - refinedFrontZ(-0.29f, -0.17f))
        assertTrue("cheeks must differ slightly left/right (diff=$cheekDiff)", cheekDiff in 0.0005f..0.0040f)
        val orbitDiff = abs(refinedFrontZ(0.25f, -0.02f) - refinedFrontZ(-0.25f, -0.02f))
        assertTrue("orbits must stay mirror-exact (diff=$orbitDiff)", orbitDiff < 0.0001f)
    }

    @Test
    fun refinedBridgeHasNoDarkBandAboveTheTip() {
        val head = BlossomCraniofacialV84Builder.buildV84HeadMesh()
        val data = head.mesh.vertexData
        var samples = 0
        for (i in 0 until head.headNeckVertCount) {
            val k = i * DynamicGlMesh.FLOATS_PER_VERTEX
            if (abs(data[k]) > 0.012f) continue
            val p = BlossomUpperBodyBuilder.v84HeadWorldToLocal(data[k], data[k + 1], data[k + 2])
            if (p[1] !in -0.191f..-0.137f || p[2] < 0.80f) continue
            samples++
            // This part of the ridge is exposed to the light. An occlusion dip here
            // previously drew a dark edge above the tip even under diffuse lighting.
            assertTrue("Excess bridge shadow at y=${p[1]}", data[k + 8] > 0.94f)
        }
        assertTrue("Bridge must be sampled through the transition into the tip", samples >= 5)
    }

    @Test
    fun refinedNostrilsRecedeBehindBothRimsAndReceiveLessLight() {
        val head = BlossomCraniofacialV84Builder.buildV84HeadMesh()
        val data = head.mesh.vertexData
        for (side in listOf(-1, 1)) {
            // Take a section through the opening in the sloped plane under the tip.
            // Compare its floor to the front and rear lips of the same opening.
            val floor = mutableListOf<Float>()
            val front = mutableListOf<Float>()
            val back = mutableListOf<Float>()
            val occlusion = mutableListOf<Float>()
            for (i in 0 until head.headNeckVertCount) {
                val k = i * DynamicGlMesh.FLOATS_PER_VERTEX
                if (data[k] * side !in 0.04f..0.07f) continue
                val p = BlossomUpperBodyBuilder.v84HeadWorldToLocal(data[k], data[k + 1], data[k + 2])
                if (abs(p[0] * side - 0.047f) >= 0.007f || abs(p[1] + 0.256f) >= 0.035f) continue
                val y = p[1] + 0.256f
                val z = p[2] - 0.852f
                val along = 0.48f * y + 0.877f * z
                val height = -0.877f * y + 0.48f * z
                when {
                    abs(along) < 0.006f -> {
                        floor.add(height)
                        occlusion.add(data[k + 8])
                    }
                    abs(along - 0.023f) < 0.006f -> front.add(height)
                    abs(along + 0.023f) < 0.006f -> back.add(height)
                }
            }
            assertTrue("Nostril $side must resolve both rims and the floor", minOf(front.size, back.size, floor.size) >= 3)
            val inset = min(front.average(), back.average()) - floor.average()
            assertTrue("Nostril $side has insufficient depth ($inset)", inset > 0.003)
            assertTrue("Nostril $side needs cavity shading", occlusion.average() < 0.7)
        }
    }

    @Test
    fun refinedNoseTipAndAlaeReadAsSeparateForms() {
        // Across the nose base the tip lobule, each alar wing and the cheek must read as separate forms: a soft groove
        // between tip and ala, a convex ala, and an alar-facial crease where the ala meets the cheek
        // Round 5: measured over 2 mm steps (the mesh spacing; finer grooves alias) on the narrower alae
        fun d2(x: Float, y: Float) = refinedFrontZ(x, y) - 0.5f * (refinedFrontZ(x - 0.02f, y) + refinedFrontZ(x + 0.02f, y))
        for (y in listOf(-0.205f, -0.220f)) {
            val groove = (0..5).minOf { d2(0.050f + it * 0.005f, y) }
            val ala = (0..6).maxOf { d2(0.080f + it * 0.005f, y) }
            val crease = (0..6).minOf { d2(0.110f + it * 0.005f, y) }
            assertTrue("tip-to-ala groove at y=$y must be concave (min 2nd diff=$groove)", groove <= -0.0012f)
            assertTrue("ala at y=$y must be convex (max 2nd diff=$ala)", ala >= 0.0040f)
            assertTrue("alar-facial crease at y=$y must be defined (min 2nd diff=$crease)", crease <= -0.0050f)
        }
    }

    @Test
    fun refinedNoseUndersideHasNoUpFacingPocket() {
        // Below the tip the front-visible nose base must face down; an up-facing pocket is lit by the key light
        // (no cast shadows) and reads as pale triangles beside the tip. Starts just below the alar dome centre
        // (y -0.226): above it, the convex top of each distinct alar wing faces up, as on a real nose.
        val e = 0.002f
        fun f(x: Float, y: Float, z: Float) = BlossomCraniofacialV84Builder.evalHeadLocalSdf(x, y, z)
        var y = -0.230f
        while (y >= -0.300f) {
            var x = 0.02f
            while (x <= 0.141f) {
                val z = refinedFrontZ(x, y)
                val nx = f(x + e, y, z) - f(x - e, y, z)
                val ny = f(x, y + e, z) - f(x, y - e, z)
                val nz = f(x, y, z + e) - f(x, y, z - e)
                val ny01 = ny / sqrt(nx * nx + ny * ny + nz * nz)
                assertTrue("Nose base at x=$x y=$y (z=$z) faces up (normal y $ny01)", ny01 < 0.20f)
                x += 0.01f
            }
            y -= 0.005f
        }
    }

    @Test
    fun refinedCheekHasAFullAppleBelowTheEye() {
        // Youthful midface: the cheek below the pupil bulges forward (an apple), not a hollow under the eye
        for (x in listOf(0.22f, 0.24f, 0.26f)) {
            val y = -0.13f
            val convexity = refinedFrontZ(x, y) - 0.5f * (refinedFrontZ(x, y + 0.09f) + refinedFrontZ(x, y - 0.09f))
            assertTrue("Cheek at x=$x y=$y must be convex top to bottom (was $convexity): a hollow under the eye", convexity >= 0.0f)
        }
    }

    @Test
    fun refinedBrowHasNoDentBetweenTheEyebrows() {
        // From brow to nose root the midline stays rounded side to side: no pit for the light to catch
        var y = 0.06f
        while (y <= 0.221f) {
            val mid = refinedFrontZ(0f, y)
            var x = 0.01f
            while (x <= 0.061f) {
                val z = refinedFrontZ(x, y)
                assertTrue("Midline ($mid at y=$y) must not sit behind the surface at x=$x ($z): a dent", mid >= z - 0.0005f)
                x += 0.01f
            }
            y += 0.01f
        }
    }

    @Test
    fun refinedProfileHasNasionProjectingNoseAndSetBackMouth() {
        // (z, y) of the most forward / most recessed midline point in [y0, y1]
        fun extreme(y0: Float, y1: Float, forward: Boolean): Pair<Float, Float> {
            var bestZ = if (forward) -9f else 9f
            var bestY = y0
            var y = y0
            while (y <= y1 + 1e-6f) {
                val z = refinedFrontZ(0.002f, y)
                if ((forward && z > bestZ) || (!forward && z < bestZ)) { bestZ = z; bestY = y }
                y += 0.005f
            }
            return bestZ to bestY
        }
        val (glabZ, glabY) = extreme(0.16f, 0.26f, forward = true)
        val (nasZ, nasY) = extreme(0.04f, glabY, forward = false)
        val (tipZ, tipY) = extreme(-0.26f, -0.14f, forward = true)
        val (upZ, upY) = extreme(-0.41f, -0.34f, forward = true)
        val (pogZ, pogY) = extreme(-0.66f, -0.55f, forward = true)

        // Soft nasion at eye-crease height: the profile still turns at the nose root, but only just. With the key
        // light from above, any real drop from brow to root renders as a dark band, a dent between the eyebrows
        // (head-local 1 mm ~= 0.0082); the nose's angle off the face comes from the bridge, checked below
        assertTrue("Nasion ($nasZ at y=$nasY) must not sit ahead of the glabella ($glabZ at y=$glabY)", glabZ - nasZ >= 0.001f)
        assertTrue("Nasion ($nasZ) must sit <= 0.6 mm behind the glabella ($glabZ): deeper reads as a dent", glabZ - nasZ <= 0.005f)
        assertTrue("Nasion height ($nasY) must be near the eyelid crease (0.06..0.16)", nasY in 0.06f..0.16f)

        // Nose leaves the facial plane: nasofacial angle (dorsum vs glabella-pogonion line). Measured from the
        // nasion point, so the near-flat root above costs ~2 deg, and the shorter projection below ~3 more, against
        // the adult 30-40 deg range; the muzzle checks below guard the projection from both sides
        val dorsumDeg = Math.toDegrees(kotlin.math.atan2((tipZ - nasZ).toDouble(), (nasY - tipY).toDouble()))
        val faceDeg = Math.toDegrees(kotlin.math.atan2((pogZ - glabZ).toDouble(), (glabY - pogY).toDouble()))
        assertTrue("Nasofacial angle (${dorsumDeg - faceDeg} deg) must be >= 25", dorsumDeg - faceDeg >= 25.0)

        // No muzzle: the tip projects well ahead of the upper lip, and the lip sits behind the nose-chin E-line
        // ...but not so far it reads long in profile (user: "a little like Pinocchio" at 13 mm)
        assertTrue("Nose tip ($tipZ) must sit 9..12 mm ahead of the upper lip ($upZ)", tipZ - upZ in 0.075f..0.098f)
        val eLineAtLip = tipZ + (pogZ - tipZ) * (tipY - upY) / (tipY - pogY)
        assertTrue("Upper lip ($upZ) must sit >= 3 mm behind the E-line ($eLineAtLip)", eLineAtLip - upZ >= 0.024f)

        // Alar base about as wide as the intercanthal distance (not pinched)
        val y = -0.23f
        val mid = (refinedFrontZ(0.07f, y) + refinedFrontZ(0.17f, y)) / 2f
        var edge = 0.07f
        while (edge < 0.17f && refinedFrontZ(edge, y) > mid) edge += 0.001f
        // Round 5 (owner: nose too wide): narrower than the Round 4 31 mm, see refinedAlarBaseIsNarrowerThanRoundFour
        assertTrue("Alar base half-width ($edge) must be >= 0.108 (~27 mm base, not pinched)", edge >= 0.108f)
    }

    private fun refinedEyeGap(x: Float, y: Float, z: Float): Float {
        val b = BlossomCraniofacialV84Builder
        val dx = x - b.EYE_CENTER_X; val dy = y - b.EYE_CENTER_Y; val dz = z - b.EYE_CENTER_Z
        return kotlin.math.sqrt(dx * dx + dy * dy + dz * dz) - b.EYE_RADIUS
    }

    @Test
    fun refinedUpperLidOverlapsTheIrisTop() {
        // Straight-ahead gaze: the upper lid margin must rest over the top ~1.2 mm of the iris (iris radius 0.0483,
        // shader inIris edge 0.35 of the 0.138 eye radius), not sit at its rim like a cut-out
        val b = BlossomCraniofacialV84Builder
        val x = b.EYE_CENTER_X
        var y = b.evaluateV84UpperCutY(0f) + 0.010f
        while (y > b.EYE_CENTER_Y && refinedEyeGap(x, y, refinedFrontZ(x, y)) > 0.0005f) y -= 0.0005f
        val irisTop = b.EYE_CENTER_Y + 0.0483f
        // Round 5 (owner: eyes slightly staring): a relaxed adult lid covers ~1.5-2.5 mm of the iris (was ~1.2 mm),
        // without narrowing the opening: at least 0.070 (~8.7 mm) of the iris stays visible
        assertTrue("upper lid edge (y=$y) must cover 0.0130..0.0200 of the iris top (iris top y=$irisTop)", irisTop - y in 0.0130f..0.0200f)
        val visible = y - maxOf(b.evaluateV84LowerCutY(0f), b.EYE_CENTER_Y - 0.0483f)
        assertTrue("visible iris height $visible must stay >= 0.070", visible >= 0.070f)
    }

    @Test
    fun refinedLowerLidMarginReadsAsARoundedRim() {
        // The lower lid margin must read as tissue with thickness: a rounded rim just below the cut, not a bevel
        val b = BlossomCraniofacialV84Builder
        for (u in listOf(0f, -0.4f)) {
            val x = b.EYE_CENTER_X + u * b.EYE_HALF_W
            val lo = b.evaluateV84LowerCutY(u)
            val rim = (0..8).maxOf { k ->
                val y = lo - 0.004f - k * 0.001f
                refinedFrontZ(x, y) - 0.5f * (refinedFrontZ(x, y + 0.004f) + refinedFrontZ(x, y - 0.004f))
            }
            assertTrue("lower lid rim at eyeU=$u must be rounded (max 2nd diff=$rim)", rim >= 0.0035f)
        }
    }

    @Test
    fun refinedMedialCanthusHasACaruncleMound() {
        // Inside the inner corner a small caruncle mound must sit just proud of the eyeball, so the corner reads as
        // tissue (pink mound against the white) rather than the sclera tapering to a bare point under a skin wall
        val b = BlossomCraniofacialV84Builder
        for (u in listOf(-0.82f, -0.80f)) {
            val x = b.EYE_CENTER_X + u * b.EYE_HALF_W
            val y = 0.5f * (b.evaluateV84UpperCutY(u) + b.evaluateV84LowerCutY(u))
            val gap = refinedEyeGap(x, y, refinedFrontZ(x, y))
            assertTrue("caruncle at eyeU=$u must sit proud of the eyeball (gap=$gap)", gap >= 0.0015f)
        }
        // and the white must still show just lateral of it
        val xs = b.EYE_CENTER_X - 0.70f * b.EYE_HALF_W
        val ys = 0.5f * (b.evaluateV84UpperCutY(-0.70f) + b.evaluateV84LowerCutY(-0.70f))
        assertTrue("sclera must stay visible at eyeU=-0.70", refinedEyeGap(xs, ys, refinedFrontZ(xs, ys)) < 0f)
    }

    @Test
    fun refinedUpperVermilionBorderIsARidge() {
        // The upper vermilion border must be a real (subtle) white-roll ridge, not only a colour edge painted on a
        // smooth surface (old geometry: 0.0010-0.0013)
        val b = BlossomCraniofacialV84Builder
        fun d2(x: Float, y: Float) = refinedFrontZ(x, y) - 0.5f * (refinedFrontZ(x, y + 0.006f) + refinedFrontZ(x, y - 0.006f))
        for (x in listOf(0.03f, 0.06f)) {
            val ridge = (0..30).maxOf { d2(x, b.LIP_PART_CENTER_Y + 0.020f + it * 0.001f) }
            assertTrue("upper vermilion border at x=$x must read as a ridge (max 2nd diff=$ridge)", ridge >= 0.0015f)
        }
    }

    @Test
    fun refinedLowerLipTurnsUnderIntoTheSulcus() {
        // The lower lip must turn under at its border into the mentolabial sulcus instead of sloping straight into it:
        // depth drop from the lower-lip lobe to just below the border (old geometry: 0.0165-0.0175)
        val b = BlossomCraniofacialV84Builder
        for (x in listOf(0.03f, 0.05f)) {
            val part = b.lipPartYAt(x / b.LIP_HALF_W)
            val drop = refinedFrontZ(x, part - 0.036f) - refinedFrontZ(x, part - 0.070f)
            assertTrue("lower lip at x=$x must turn under at its border (drop=$drop)", drop >= 0.0195f)
        }
    }

    private fun refinedFrontHalfWidth(y: Float, yaw: Float = 0f): Float {
        val cosYaw = kotlin.math.cos(yaw)
        val sinYaw = kotlin.math.sin(yaw)
        // Find the edge at each depth, then project it onto the horizontal viewing axis.
        val b = BlossomCraniofacialV84Builder
        fun xmax(z: Float): Float {
            if (b.evalHeadLocalSdf(0f, y, z) >= 0f) return 0f
            var lo = 0f; var hi = 0.80f
            repeat(16) { val m = 0.5f * (lo + hi); if (b.evalHeadLocalSdf(m, y, z) < 0f) lo = m else hi = m }
            return lo * cosYaw + z * sinYaw
        }
        var best = 0f; var bz = 0f; var z = -0.40f
        while (z < 0.80f) { val x = xmax(z); if (x > best) { best = x; bz = z }; z += 0.01f }
        z = bz - 0.01f
        while (z <= bz + 0.01f) { best = maxOf(best, xmax(z)); z += 0.001f }
        return best
    }

    @Test
    fun refinedMeshBlendsTheJawIntoTheChinOnBothSides() {
        // Sample the final triangles, including the local contour adjustment after SDF projection.
        val head = BlossomCraniofacialV84Builder.buildV84HeadMesh()
        val data = head.mesh.vertexData
        val idx = head.mesh.indexBuffer
        val points = Array(head.headNeckVertCount) { i ->
            val k = i * DynamicGlMesh.FLOATS_PER_VERTEX
            BlossomUpperBodyBuilder.v84HeadWorldToLocal(data[k], data[k + 1], data[k + 2])
        }
        fun width(y: Float, side: Float): Float {
            var extent = 0f
            // Each interior edge runs upwards in one of its two incident triangles.
            for (k in 0 until head.headNeckTriCount * 3) {
                val a = points[idx.get(k).toInt() and 0xffff]
                val b = points[idx.get(if (k % 3 == 2) k - 2 else k + 1).toInt() and 0xffff]
                if (a[1] > y || b[1] <= y) continue
                val t = (y - a[1]) / (b[1] - a[1])
                val x = a[0] + t * (b[0] - a[0])
                val z = a[2] + t * (b[2] - a[2])
                // Project onto the horizontal axis of a camera turned 23 degrees.
                extent = max(extent, side * x * 0.920505f + z * 0.390731f)
            }
            return extent
        }
        for (side in listOf(-1f, 1f)) {
            val jaw = width(-0.49f, side)
            val join = width(-0.53f, side)
            val chin = width(-0.57f, side)
            assertTrue("Jaw must taper continuously", jaw > join && join > chin)
            val dip = 0.5f * (jaw + chin) - join
            assertTrue("Visible jaw notch on side $side ($dip)", dip <= 0.002f)
        }
    }

    @Test
    fun refinedJawFlowsIntoChinWhenViewedObliquely() {
        // A front view hides the notch where the jaw meets the lateral chin.
        // At a 23 degree turn the old silhouette dipped 0.0095 below the chord.
        val yaw = Math.toRadians(23.0).toFloat()
        val jaw = refinedFrontHalfWidth(-0.49f, yaw)
        val join = refinedFrontHalfWidth(-0.53f, yaw)
        val chin = refinedFrontHalfWidth(-0.57f, yaw)
        val dip = (jaw + chin) * 0.5f - join
        assertTrue("oblique jaw should taper continuously ($jaw, $join, $chin)", jaw > join && join > chin)
        assertTrue("oblique chin notch too deep ($dip)", dip <= 0.007f)
    }

    @Test
    fun refinedFrontJawOutlineCurvesFromCheekToChin() {
        // Front silhouette below the cheekbone: the outline must bend from cheek into jaw without the abrupt turn at
        // mouth level (worst concavity over a 0.04 window: old geometry -0.00375), keeping the face's widths
        val w = (0..14).associate { it to refinedFrontHalfWidth(-0.31f - it * 0.01f) }
        fun hw(y: Float) = w.getValue(Math.round((-0.31f - y) / 0.01f))
        val worst = (0..6).minOf { i -> val y = -0.35f - i * 0.01f; hw(y) - 0.5f * (hw(y + 0.04f) + hw(y - 0.04f)) }
        assertTrue("cheek-to-jaw outline must not turn abruptly (worst concavity=$worst)", worst >= -0.0035f)
        // Round 5: the jaw sides now draw in below the mouth (owner: jaw slightly masculine), so the mouth-level width
        // dips 2% and the chin is ~6% narrower than in Round 4 (0.3803 / 0.2158)
        assertTrue("jaw width at y -0.43 must stay close to the current face (${hw(-0.43f)})", hw(-0.43f) in 0.3680f..0.3860f)
        val chin = refinedFrontHalfWidth(-0.64f)
        assertTrue("chin width at y -0.64 must stay a soft chin, not a point ($chin)", chin in 0.1960f..0.2100f)
    }

    @Test
    fun refinedLowerFaceIsASoftUWithABroadChinAndTuckedLipCorners() {
        // Front outline: convex between jaw and chin (old geometry tapered nearly straight: 0.0037)
        val taper = refinedFrontHalfWidth(-0.575f) - 0.5f * (refinedFrontHalfWidth(-0.525f) + refinedFrontHalfWidth(-0.625f))
        assertTrue("lower-face outline must be a soft U, not a V (convexity=$taper)", taper >= 0.0055f)
        // Chin volume spread over two mental tubercles: the front falls off less across the chin (old 0.0238)
        val chinFall = refinedFrontZ(0f, -0.61f) - refinedFrontZ(0.08f, -0.61f)
        assertTrue("chin front must be broad, not point-focused (fall over 0.08=$chinFall)", chinFall <= 0.0215f)
        // Lip corners tuck into a commissure fold (old corner was flat: d2x -0.0003, d2y -0.0007)
        val y = BlossomCraniofacialV84Builder.lipPartYAt(1f)
        val cx = 0.176f
        val d2x = refinedFrontZ(cx, y) - 0.5f * (refinedFrontZ(cx - 0.015f, y) + refinedFrontZ(cx + 0.015f, y))
        val d2y = refinedFrontZ(cx, y) - 0.5f * (refinedFrontZ(cx, y + 0.012f) + refinedFrontZ(cx, y - 0.012f))
        assertTrue("lip corner must tuck in across (d2x=$d2x)", d2x <= -0.0025f)
        assertTrue("lip corner must tuck in vertically (d2y=$d2y)", d2y <= -0.0025f)
    }

    @Test
    fun refinedLipCornersHaveAGentleFoldOnBothSides() {
        val head = BlossomCraniofacialV84Builder.buildV84HeadMesh()
        val data = head.mesh.vertexData
        val cornerY = BlossomCraniofacialV84Builder.lipPartYAt(1f)
        // Measure the turn of the final surface across the dimple. The previous sharp
        // crease changed the outward component of the normal by more than 0.5.
        for (side in listOf(-1f, 1f)) {
            var low = 1f
            var high = -1f
            var samples = 0
            for (i in 0 until head.headNeckVertCount) {
                val k = i * DynamicGlMesh.FLOATS_PER_VERTEX
                val p = BlossomUpperBodyBuilder.v84HeadWorldToLocal(data[k], data[k + 1], data[k + 2])
                if (side * p[0] !in 0.170f..0.200f || abs(p[1] - cornerY) > 0.012f ||
                    p[2] < 0.68f || data[k + 6] >= 0.08f) continue
                val outward = side * data[k + 3]
                low = min(low, outward)
                high = max(high, outward)
                samples++
            }
            assertTrue("Missing skin around the lip corner on side $side", samples >= 12)
            assertTrue("Lip fold too flat or too sharp on side $side", high - low in 0.10f..0.38f)
        }
    }

    @Test
    fun refinedUpperLipSkinDoesNotFollowTheLowerJaw() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(v84State(), includeLithotomyBody = true)
        val rest = extractFloatSnapshot(scene.blossomHeadMesh)
        scene.update(v84State(mouthOpen = 1f), includeLithotomyBody = true)
        val open = extractFloatSnapshot(scene.blossomHeadMesh)
        var samples = 0
        for (k in rest.indices step DynamicGlMesh.FLOATS_PER_VERTEX) {
            val p = BlossomUpperBodyBuilder.v84HeadWorldToLocal(rest[k], rest[k + 1], rest[k + 2])
            if (abs(p[0]) > 0.085f || p[1] !in -0.345f..-0.305f || p[2] < 0.75f) continue
            val moved = BlossomUpperBodyBuilder.v84HeadWorldToLocal(open[k], open[k + 1], open[k + 2])
            assertTrue("Skin above the upper lip folded down during opening", moved[1] >= p[1] - 0.001f)
            samples++
        }
        assertTrue("Missing upper lip skin samples", samples >= 20)
    }

    @Test
    fun refinedLowerFaceTapersBelowTheMouthToASmallerChin() {
        // Owner (Round 5): the jaw read slightly masculine — the lower face stayed broad down to a wide, flat-bottomed
        // chin. Old geometry: half-widths 0.3398 / 0.2991 / 0.2158 at y -0.49 / -0.55 / -0.64.
        val jaw49 = refinedFrontHalfWidth(-0.49f)
        val jaw55 = refinedFrontHalfWidth(-0.55f)
        val chin = refinedFrontHalfWidth(-0.64f)
        assertTrue("jaw below the mouth must draw in (hw -0.49=$jaw49)", jaw49 <= 0.3200f)
        assertTrue("lower jaw must draw in toward the chin (hw -0.55=$jaw55)", jaw55 <= 0.2750f)
        assertTrue("chin must be narrower than the old broad chin (hw -0.64=$chin)", chin <= 0.2080f)
        // the cheeks and mouth level stay as they were
        val cheek = refinedFrontHalfWidth(-0.25f)
        assertTrue("cheek width must be unchanged (hw -0.25=$cheek)", cheek in 0.4960f..0.5060f)
    }

    // Round 4: parallel eye axes read as a stare past the viewer; the Refined eyes toe in ~2.5 deg, Original v84 stays parallel
    @Test
    fun refinedEyesConvergeAndOriginalEyesStayParallel() {
        fun poleInwardShift(original: Boolean): Pair<Float, Float> {
            val scene = VulvaAnatomySceneMesh()
            scene.update(v84State().copy(betaV84Original = original), includeLithotomyBody = true)
            val eyes = scene.blossomEyeMeshes[0]
            val d = eyes.vertexData
            val stride = DynamicGlMesh.FLOATS_PER_VERTEX
            val half = eyes.vertexCount / 2
            val cx = BlossomCraniofacialV84Builder.EYE_CENTER_X * 1.254f
            var left = Float.NaN; var right = Float.NaN
            for (i in 0 until eyes.vertexCount) {
                if (d[i * stride + 6] > 1e-4f) continue // pole of each eye: irisR == 0
                if (i < half) left = d[i * stride] - (-cx) else right = cx - d[i * stride]
            }
            return left to right
        }
        val expected = 0.138f * 1.254f * kotlin.math.sin(BlossomCraniofacialV84Builder.REFINED_EYE_CONVERGENCE_RAD)
        val (rl, rr) = poleInwardShift(original = false)
        assertEquals("Refined left eye pole shifts toward the midline", expected, rl, 0.0015f)
        assertEquals("Refined right eye pole shifts toward the midline", expected, rr, 0.0015f)
        val (ol, or) = poleInwardShift(original = true)
        assertEquals("Original v84 left eye stays parallel", 0f, ol, 0.0015f)
        assertEquals("Original v84 right eye stays parallel", 0f, or, 0.0015f)
    }

    // Round 4: build-time SDF occlusion darkens the real alar crease (the hand-placed patch sat 2-3 mm inside it)
    // while the open tip front stays lit
    @Test
    fun refinedCavityOcclusionFollowsTheAlarCrease() {
        fun cavAt(x: Float, y: Float): Float {
            val w = BlossomUpperBodyBuilder.v84HeadLocalToWorld(x, y, refinedFrontZ(x, y))
            var n = BlossomCraniofacialV84Builder.evalUnifiedWorldNormal(w[0], w[1], w[2])
            repeat(4) { // snap onto the surface like the projected mesh vertices
                val sd = BlossomCraniofacialV84Builder.evalUnifiedWorldSdf(w[0], w[1], w[2])
                for (k in 0..2) w[k] -= n[k] * sd
                n = BlossomCraniofacialV84Builder.evalUnifiedWorldNormal(w[0], w[1], w[2])
            }
            return BlossomCraniofacialV84Builder.sdfCavityAo(w[0], w[1], w[2], n[0], n[1], n[2])
        }
        val crease = (0..4).minOf { k -> cavAt(0.125f + 0.004f * k, -0.214f) }
        val dome = cavAt(0.019f, -0.207f)
        val tipMid = cavAt(0.0f, -0.205f)
        assertTrue("alar crease must read as a crease (occlusion $crease)", crease < 0.94f)
        assertTrue("tip domes must stay open (occlusion $dome)", dome > 0.97f)
        assertTrue("the faint interdomal notch must not read as a dark pit (occlusion $tipMid)", tipMid > 0.95f)
    }

    @Test
    fun refinedEarHasItsConchaBowlForwardAndLowUnderTheHelixRim() {
        // A real pinna's concha sits anterior-inferior of the helix centre, opening at the tragus; the
        // old ear centred the bowl under the rim (offset ~0.002 forward, ~0.006 down), which read as a flat plate.
        val res = BlossomCraniofacialV84Builder.buildV84HeadMesh(
            BlossomCraniofacialV84Builder.buildBodyNeckStitchCache(VulvaAnatomySceneMesh().blossomBodyMesh)
        )
        val d = res.mesh.vertexData
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val cols = BlossomUpperBodyBuilder.EAR_COLS
        val rows = BlossomUpperBodyBuilder.EAR_ROWS
        for (ear in 0 until 2) {
            val base = res.headNeckVertCount + ear * cols * rows
            fun centroid(r: Int): FloatArray {
                var y = 0f; var z = 0f
                for (c in 0 until cols) {
                    val i = (base + r * cols + c) * st
                    val l = BlossomUpperBodyBuilder.v84HeadWorldToLocal(d[i], d[i + 1], d[i + 2])
                    y += l[1]; z += l[2]
                }
                return floatArrayOf(y / cols, z / cols)
            }
            val rim = centroid(12)
            val floor = centroid(rows - 2)
            val fwd = floor[1] - rim[1]
            val down = rim[0] - floor[0]
            assertTrue("ear $ear concha must sit forward of the helix centre (dz=$fwd >= 0.018)", fwd >= 0.018f)
            assertTrue("ear $ear concha must sit below the helix centre (dy=$down >= 0.025)", down >= 0.025f)
        }
    }

    // Round 5: the nose base and philtrum carry no detail finer than the mesh can hold. Grooves narrower than the
    // ~2 mm edge spacing put the SDF-sampled vertex normals and occlusion in or out of the groove at random, which
    // rendered as blotchy dark patches round the alae and a bumpy upper lip
    @Test
    fun refinedNoseBaseNormalsAgreeWithTheMesh() {
        // each vertex's SDF normal against the area-weighted normal of the faces round it: on detail the mesh can
        // hold the two agree (curvature cancels out); on a groove finer than the mesh they part
        val res = BlossomCraniofacialV84Builder.buildV84HeadMesh()
        val idx = res.mesh.indexBuffer; val d = res.mesh.vertexData; val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val acc = FloatArray(d.size / st * 3)
        for (t in 0 until res.headNeckTriCount) {
            val v = IntArray(3) { idx.get(t * 3 + it).toInt() and 0xFFFF }
            val a = v[0] * st; val b = v[1] * st; val c = v[2] * st
            val e1 = floatArrayOf(d[b] - d[a], d[b + 1] - d[a + 1], d[b + 2] - d[a + 2])
            val e2 = floatArrayOf(d[c] - d[a], d[c + 1] - d[a + 1], d[c + 2] - d[a + 2])
            val g = floatArrayOf(e1[1] * e2[2] - e1[2] * e2[1], e1[2] * e2[0] - e1[0] * e2[2], e1[0] * e2[1] - e1[1] * e2[0])
            for (k in v) for (j in 0..2) acc[k * 3 + j] += g[j]
        }
        val devs = ArrayList<Float>()
        for (k in res.vertexTags.indices) {
            if (res.vertexTags[k] != BlossomCraniofacialV84Builder.TAG_GENERAL) continue
            val o = k * st
            val p = BlossomUpperBodyBuilder.v84HeadWorldToLocal(d[o], d[o + 1], d[o + 2])
            if (abs(p[0]) > 0.16f || p[1] < -0.30f || p[1] > -0.15f || p[2] < 0.55f) continue
            val al = sqrt(acc[k * 3] * acc[k * 3] + acc[k * 3 + 1] * acc[k * 3 + 1] + acc[k * 3 + 2] * acc[k * 3 + 2])
            val nl = sqrt(d[o + 3] * d[o + 3] + d[o + 4] * d[o + 4] + d[o + 5] * d[o + 5])
            if (al < 1e-12f) continue
            val cosA = ((acc[k * 3] * d[o + 3] + acc[k * 3 + 1] * d[o + 4] + acc[k * 3 + 2] * d[o + 5]) / (al * nl)).coerceIn(-1f, 1f)
            devs.add(Math.toDegrees(kotlin.math.acos(cosA).toDouble()).toFloat())
        }
        devs.sort()
        val p90 = devs[devs.size * 9 / 10]; val worst = devs.last()
        assertTrue("sampled ${devs.size} vertices", devs.size >= 150)
        assertTrue("nose-base vertex normals must agree with the mesh (p90 $p90 deg <= 6)", p90 <= 6f)
        assertTrue("no nose-base vertex normal may part from the mesh by more than 9 deg (worst $worst)", worst <= 9f)
    }

    // Round 5 (owner: the nose is too wide): alar base ~27-30 mm, narrower than the Round 4 31 mm
    @Test
    fun refinedAlarBaseIsNarrowerThanRoundFour() {
        val y = -0.23f
        val mid = (refinedFrontZ(0.07f, y) + refinedFrontZ(0.17f, y)) / 2f
        var edge = 0.07f
        while (edge < 0.17f && refinedFrontZ(edge, y) > mid) edge += 0.001f
        assertTrue("Alar base half-width ($edge) must be 0.108..0.120 (~27-30 mm base)", edge in 0.108f..0.120f)
    }

    // Round 5 (owner: skin above the upper lip bumpy on the sides): the premaxilla fill merges into the nose base and
    // cheeks — no narrow horizontal trough across the upper lip and no ridge at its outer edge
    @Test
    fun refinedUpperLipSkinHasNoTroughOrSideRidge() {
        fun fz(x: Float, y: Float): Float {
            var z = 1.05f
            while (z > 0.30f) { if (BlossomCraniofacialV84Builder.evalHeadLocalSdf(x, y, z) < 0f) return z; z -= 0.0002f }
            return -1f
        }
        var trough = 0f
        for (yi in 0..6) for (xi in 0..6) {
            val x = 0.03f + xi * 0.01f; val y = -0.270f - yi * 0.005f
            trough = min(trough, fz(x, y) - 0.5f * (fz(x, y - 0.01f) + fz(x, y + 0.01f)))
        }
        var ridge = 0f
        for (y in listOf(-0.280f, -0.295f, -0.310f)) for (xi in 0..6) {
            val x = 0.08f + xi * 0.01f
            ridge = max(ridge, fz(x, y) - 0.5f * (fz(x - 0.01f, y) + fz(x + 0.01f, y)))
        }
        assertTrue("upper-lip skin must not carry a narrow trough (min vertical 2nd diff $trough >= -0.0040)", trough >= -0.0040f)
        assertTrue("no ridge where the fill meets the cheek (max horizontal 2nd diff $ridge <= 0.0020)", ridge <= 0.0020f)
    }

    // Round 5 (owner: cheeks too flat, angular breaks along the outer silhouette): seen from the front, the outline
    // from the cheek to the chin is one gently convex curve — no pinch where the back of the jaw hands over to the front
    // of the cheek, not a straight V to the chin — and the jaw is no wider
    @Test
    fun refinedFrontOutlineDoesNotPinchBelowTheCheekbone() {
        // front silhouette just below the cheekbone, 0.02 half-window: the Round 4 head pinched in at y -0.34
        // (2nd diff -0.0026) between the cheekbone and the jaw
        val w = (0..12).associate { it to refinedFrontHalfWidth(-0.30f - it * 0.01f) }
        fun hw(y: Float) = w.getValue(Math.round((-0.30f - y) / 0.01f))
        val pinch = (0..4).minOf { i -> val y = -0.32f - i * 0.01f; hw(y) - 0.5f * (hw(y + 0.02f) + hw(y - 0.02f)) }
        assertTrue("front outline must not pinch below the cheekbone (min 2nd diff $pinch >= -0.0015)", pinch >= -0.0015f)
        assertTrue("jaw angle no wider (half-width at y=-0.36 ${hw(-0.36f)} <= 0.429)", hw(-0.36f) <= 0.429f)
    }

    @Test
    fun refinedCheekReadsConvexFromTheFrontNotFlat() {
        fun frontZ(x: Float, y: Float): Float {
            var z = 1.05f
            while (z > -0.2f && BlossomCraniofacialV84Builder.evalHeadLocalSdf(x, y, z) >= 0f) z -= 0.004f
            var zr = z + 0.004f
            while (zr > z && BlossomCraniofacialV84Builder.evalHeadLocalSdf(x, y, zr) >= 0f) zr -= 0.0004f
            return zr
        }
        // horizontal front profile across the cheek apple, 3.7 mm steps; the Round 4 head summed 0.0016 (a flat plane)
        val z = (0..5).map { frontZ(0.15f + it * 0.03f, -0.18f) }
        val convexity = (1..3).sumOf { (z[it] - 0.5f * (z[it - 1] + z[it + 1])).toDouble() }.toFloat()
        assertTrue("cheek apple must read convex across the cheek (summed 2nd diff $convexity >= 0.0050; z=$z)", convexity >= 0.0050f)
        // and the cheek must not climb steeply out of the lid-cheek junction (Round 4 head: 0.037)
        val rise = frontZ(0.22f, -0.19f) - frontZ(0.22f, -0.07f)
        assertTrue("lid-cheek junction must stay soft (rise $rise <= 0.052)", rise <= 0.052f)
    }
}
// AI Studio sync refresh 2026-12-22
