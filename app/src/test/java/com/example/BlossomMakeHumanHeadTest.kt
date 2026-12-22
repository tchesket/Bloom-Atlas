package com.example

import com.example.ui.components.BlossomArmPose
import com.example.ui.components.BlossomCraniofacialV84Builder
import com.example.ui.components.BlossomUpperBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.MakeHumanHeadAssets
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.eyeSphereCentres
import com.example.ui.components.fitMakeHumanToEyes
import com.example.ui.components.makeHumanTexMode
import com.example.ui.components.placeMakeHuman
import com.example.ui.components.sphereFitCentre
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class BlossomMakeHumanHeadTest {
    private val assetDir = File("src/main/assets/heads/makehuman")

    @Before fun useRepoAssets() {
        MakeHumanHeadAssets.resetForTest()
        MakeHumanHeadAssets.opener = { name -> File(assetDir, name).inputStream() }
    }

    @Test fun assetsLoadAndAreWellFormed() {
        val h = MakeHumanHeadAssets.head()!!
        assertTrue(h.vertexCount in 12_000..20_000)
        assertEquals(h.vertexCount * 3, h.normals.size); assertEquals(h.vertexCount * 2, h.uvs.size)
        assertTrue(h.indices.all { it in 0 until h.vertexCount }); assertEquals(0, h.indices.size % 3)
        assertTrue(h.uvs.all { it in 0f..1f }); assertTrue(h.positions.all { it.isFinite() })
        assertEquals(250, MakeHumanHeadAssets.lashes()!!.vertexCount)
        val m = MakeHumanHeadAssets.meta()!!
        assertTrue(m.eyeCentreL[0] > 0f && m.eyeCentreR[0] < 0f)
        assertTrue(m.skinMeanRgb.all { it > 0.05f && it < 1f })
        assertTrue(MakeHumanHeadAssets.available())
    }

    @Test fun parseRejectsTruncatedMesh() {
        val bytes = File(assetDir, "head.bin").readBytes()
        assertThrows(IllegalArgumentException::class.java) { MakeHumanHeadAssets.parseMesh(bytes.copyOf(bytes.size - 7)) }
    }

    @Test fun unsetOpenerMeansUnavailable() {
        MakeHumanHeadAssets.resetForTest(); MakeHumanHeadAssets.opener = null
        assertFalse(MakeHumanHeadAssets.available())
    }

    @Test fun sphereFitFindsCentre() {
        val pts = FloatArray(200 * 3)
        for (i in 0 until 200) {
            val t = i * 0.731f; val p = i * 0.377f
            pts[i * 3] = 0.25f + 0.14f * sin(t) * cos(p)
            pts[i * 3 + 1] = 6.2f + 0.14f * sin(t) * sin(p)
            pts[i * 3 + 2] = 0.9f + 0.14f * cos(t)
        }
        val c = sphereFitCentre(pts)
        assertEquals(0.25f, c[0], 1e-4f); assertEquals(6.2f, c[1], 1e-4f); assertEquals(0.9f, c[2], 1e-4f)
    }

    // ---- Task 3: the MakeHuman head in the scene ----

    private val stride = DynamicGlMesh.FLOATS_PER_VERTEX

    private fun state(mh: Boolean, headTurn: Float = 0f, headPitch: Float = 0f, mouthOpen: Float = 0f, eyeBlink: Float = 0f) =
        VulvaDeformationState(
            betaClassicFacePolish = true,
            betaV81EyelidAndEyeRealism = true,
            betaV81NoseAndLipMouth = true,
            betaV81FacialContourAndSkin = true,
            betaV82FacialSculptAndNose = true,
            betaV82EyelidEyeIntegration = true,
            betaV82OpenMouthAndSkin = true,
            betaV83AnatomicalFaceSculpt = true,
            betaV84CraniofacialSdf = true,
            betaMakeHumanHead = mh,
            betaSmoothNeckSeam = true,
            headTurn = headTurn,
            headPitch = headPitch,
            mouthOpen = mouthOpen,
            eyeBlink = eyeBlink
        )

    private fun scene(s: VulvaDeformationState) = VulvaAnatomySceneMesh().also { it.update(s, includeLithotomyBody = true) }

    private fun snap(m: DynamicGlMesh): FloatArray {
        val out = FloatArray(m.vertexCount * stride)
        val b = m.vertexBuffer.duplicate(); b.position(0); b.get(out); return out
    }

    private fun idx(m: DynamicGlMesh): IntArray = if (m.usesIntIndices) {
        IntArray(m.indexCount).also { val b = m.intIndexBuffer!!.duplicate(); b.position(0); b.get(it) }
    } else {
        ShortArray(m.indexCount).also { val b = m.indexBuffer.duplicate(); b.position(0); b.get(it) }.map { it.toInt() and 0xFFFF }.toIntArray()
    }

    private fun sideCentre(m: DynamicGlMesh, positive: Boolean): FloatArray {
        val pts = ArrayList<Float>()
        for (i in 0 until m.vertexCount) {
            val x = m.vertexData[i * stride]
            if ((x > 0f) == positive) for (k in 0..2) pts.add(m.vertexData[i * stride + k])
        }
        return sphereFitCentre(pts.toFloatArray())
    }

    /** Distance from (x,y,z) to the closed polyline through ring points (3 floats each, in order). */
    private fun distToRing(ring: FloatArray, x: Float, y: Float, z: Float): Float {
        val n = ring.size / 3
        var best = Float.POSITIVE_INFINITY
        for (i in 0 until n) {
            val j = (i + 1) % n
            val ax = ring[i * 3]; val ay = ring[i * 3 + 1]; val az = ring[i * 3 + 2]
            val ex = ring[j * 3] - ax; val ey = ring[j * 3 + 1] - ay; val ez = ring[j * 3 + 2] - az
            val l2 = (ex * ex + ey * ey + ez * ez).coerceAtLeast(1e-12f)
            val t = (((x - ax) * ex + (y - ay) * ey + (z - az) * ez) / l2).coerceIn(0f, 1f)
            val dx = x - ax - ex * t; val dy = y - ay - ey * t; val dz = z - az - ez * t
            best = minOf(best, sqrt(dx * dx + dy * dy + dz * dz))
        }
        return best
    }

    @Test fun fittedEyeCentresMatchV84Eyes() {
        val eyes = BlossomUpperBodyBuilder.buildBlossomEyesMesh(betaV84CraniofacialSdf = true)
        val l = sideCentre(eyes, true); val r = sideCentre(eyes, false)
        val m = MakeHumanHeadAssets.meta()!!
        val fit = fitMakeHumanToEyes(m, l, r)
        assertTrue("scale ${fit.scale}", fit.scale in 1.0f..1.2f)
        for ((mc, wc) in listOf(m.eyeCentreL to l, m.eyeCentreR to r)) {
            assertEquals(wc[0], fit.scale * mc[0] + fit.tx, 1e-3f)
            assertEquals(wc[1], fit.scale * mc[1] + fit.ty, 1e-3f)
            assertEquals(wc[2], fit.scale * mc[2] + fit.tz, 1e-3f)
        }
    }

    private fun widthAt(m: DynamicGlMesh, y0: Float, y1: Float): Float {
        var w = 0f
        for (i in 0 until m.vertexCount) {
            val y = m.vertexData[i * stride + 1]
            if (y > y0 && y < y1) w = maxOf(w, 2f * abs(m.vertexData[i * stride]))
        }
        return w
    }

    @Test fun placedHeadIsRefinedSizedWithSocketsOnV84Eyes() {
        val eyes = BlossomUpperBodyBuilder.buildBlossomEyesMesh(betaV84CraniofacialSdf = true)
        val l = sideCentre(eyes, true); val r = sideCentre(eyes, false)
        val m = MakeHumanHeadAssets.meta()!!
        val pl = placeMakeHuman(m, l, r)
        for ((mc, wc) in listOf(m.eyeCentreL to l, m.eyeCentreR to r)) {
            val q = pl.apply(mc[0], mc[1], mc[2])
            for (k in 0..2) assertEquals("socket centre on v84 eye", wc[k], q[k], 1e-3f)
        }
        val mh = scene(state(true)); val refined = scene(state(false))
        val wMh = widthAt(mh.blossomHeadMesh, 6.30f, 6.45f); val wRef = widthAt(refined.blossomHeadMesh, 6.30f, 6.45f)
        assertTrue("head width at the eyes $wMh within 5% of Refined $wRef", abs(wMh / wRef - 1f) < 0.05f)
        // Neck behind the jaw (z < -1.05) stays close to the body's neck ring: no flare into a thick neck.
        val ringMat = mh.v84BodyNeckStitchCache!!.orderedLoopPosNormMat
        var ringW = 0f
        for (i in 0 until ringMat.size / stride) ringW = maxOf(ringW, 2f * abs(ringMat[i * stride]))
        var neckW = 0f
        val hd = mh.blossomHeadMesh.vertexData
        for (i in 0 until mh.blossomHeadMesh.vertexCount) {
            val b = i * stride
            if (hd[b + 1] > 5.45f && hd[b + 1] < 5.55f && hd[b + 2] < -1.05f) neckW = maxOf(neckW, 2f * abs(hd[b]))
        }
        assertTrue("neck width $neckW at most 1.3x the body ring $ringW", neckW < ringW * 1.3f)
        val eyeR = sideCentre(mh.blossomEyesMesh, true)
        assertEquals("eyes stay on their pivots", l[0], eyeR[0], 1e-3f)
        assertEquals("eyeball scaled to the socket", pl.eyeScale, eyeRadius(mh.blossomEyesMesh, eyeR) / eyeRadius(eyes, l), 0.01f)
    }

    private fun eyeRadius(m: DynamicGlMesh, c: FloatArray): Float {
        var sum = 0.0; var n = 0
        for (i in 0 until m.vertexCount) {
            val b = i * stride
            if ((m.vertexData[b] > 0f) != (c[0] > 0f)) continue
            val dx = m.vertexData[b] - c[0]; val dy = m.vertexData[b + 1] - c[1]; val dz = m.vertexData[b + 2] - c[2]
            sum += sqrt(dx * dx + dy * dy + dz * dz); n++
        }
        return (sum / n).toFloat()
    }

    @Test fun neckRingLiesOnBodyRing() {
        val sc = scene(state(true))
        val res = sc.mhHeadResult!!
        assertTrue("MakeHuman head is the shown head", sc.blossomHeadMesh === res.mesh)
        val mat = sc.v84BodyNeckStitchCache!!.orderedLoopPosNormMat
        val ring = FloatArray(mat.size / stride * 3) { mat[(it / 3) * stride + it % 3] }
        val d = res.mesh.vertexData
        assertTrue(res.neckStitchIndices.size >= 24)
        for (v in res.neckStitchIndices) {
            assertEquals("loop vertex $v on body ring", 0f, distToRing(ring, d[v * stride], d[v * stride + 1], d[v * stride + 2]), 1e-4f)
        }
        for (i in 0 until res.mesh.vertexCount) {
            assertTrue("vertex $i above the neck cut", d[i * stride + 1] >= BlossomCraniofacialV84Builder.NECK_STITCH_Y - 0.01f)
            val nx = d[i * stride + 3]; val ny = d[i * stride + 4]; val nz = d[i * stride + 5]
            assertEquals("unit normal $i", 1f, sqrt(nx * nx + ny * ny + nz * nz), 1e-3f)
        }
    }

    @Test fun makeHumanStaysAttachedWhenTurnedAndTalking() {
        val sc = scene(state(true))
        sc.update(state(true, headTurn = 0.6f, headPitch = 0.5f, mouthOpen = 1f), includeLithotomyBody = true)
        val loopVerts = sc.v84BodyNeckStitchCache!!.orderedLoopVerts
        val b = snap(sc.blossomBodyMesh)
        val ring = FloatArray(loopVerts.size * 3) { b[loopVerts[it / 3] * stride + it % 3] }
        val h = snap(sc.blossomHeadMesh)
        assertTrue(h.all { it.isFinite() })
        // Same posed limit as the v84 seam test (the neck ring itself moves ~0.05 under pitch; Refined measures 0.0035 here).
        for (v in sc.mhHeadResult!!.neckStitchIndices) {
            assertEquals("posed loop vertex $v on body ring", 0f, distToRing(ring, h[v * stride], h[v * stride + 1], h[v * stride + 2]), 5e-3f)
        }
    }

    @Test fun makeHumanIgnoresBlinkAndMouthOpen() {
        val a = scene(state(true))
        val b = scene(state(true, mouthOpen = 1f, eyeBlink = 1f).copy(betaRealismSoftRestingEyes = true))
        assertArrayEquals(snap(a.blossomHeadMesh), snap(b.blossomHeadMesh), 0f)
        assertArrayEquals("lashes stay rigid (no v84 lid pose)", snap(a.blossomEyelashesMesh), snap(b.blossomEyelashesMesh), 0f)
    }

    @Test fun switchingRefinedMakeHumanRefinedRestoresRefinedExactly() {
        val sc = scene(state(false))
        sc.update(state(true), includeLithotomyBody = true)
        assertTrue(sc.blossomHeadMesh === sc.mhHeadResult!!.mesh)
        sc.update(state(false), includeLithotomyBody = true)
        val fresh = scene(state(false))
        assertArrayEquals("body", snap(fresh.blossomBodyMesh), snap(sc.blossomBodyMesh), 0f)
        assertArrayEquals("body indices", idx(fresh.blossomBodyMesh), idx(sc.blossomBodyMesh))
        assertArrayEquals("head", snap(fresh.blossomHeadMesh), snap(sc.blossomHeadMesh), 0f)
        assertArrayEquals("hair", snap(fresh.blossomHairMesh), snap(sc.blossomHairMesh), 0f)
        assertArrayEquals("lashes", snap(fresh.blossomEyelashesMesh), snap(sc.blossomEyelashesMesh), 0f)
    }

    @Test fun makeHumanWithoutAssetsFallsBackToRefined() {
        MakeHumanHeadAssets.resetForTest(); MakeHumanHeadAssets.opener = null
        val mh = scene(state(true))
        val refined = scene(state(false))
        assertArrayEquals(snap(refined.blossomHeadMesh), snap(mh.blossomHeadMesh), 0f)
        assertTrue(abs(mh.blossomHeadMesh.vertexCount - refined.blossomHeadMesh.vertexCount) == 0)
    }

    // ---- Task 4: hair fitted to the MakeHuman head ----

    /**
     * Share of [hair] vertices (every 5th, within 0.2 of the head) whose signed distance to the head (nearest vertex +
     * its normal) is < 0.004. Farther vertices are hanging hair, where that sign means nothing.
     */
    private fun clippingShare(hair: DynamicGlMesh, head: DynamicGlMesh): Float {
        val h = head.vertexData; val d = hair.vertexData
        var clipped = 0; var n = 0
        var i = 0
        while (i < hair.vertexCount) {
            val x = d[i * stride]; val y = d[i * stride + 1]; val z = d[i * stride + 2]
            var best = Float.POSITIVE_INFINITY; var bj = 0
            for (j in 0 until head.vertexCount) {
                val dx = x - h[j * stride]; val dy = y - h[j * stride + 1]; val dz = z - h[j * stride + 2]
                val q = dx * dx + dy * dy + dz * dz
                if (q < best) { best = q; bj = j }
            }
            val b = bj * stride
            if (best <= 0.04f) {
                val sd = (x - h[b]) * h[b + 3] + (y - h[b + 1]) * h[b + 4] + (z - h[b + 2]) * h[b + 5]
                if (sd < 0.004f) clipped++
                n++
            }
            i += 5
        }
        return clipped.toFloat() / n
    }

    @Test fun hairDoesNotClipMakeHumanHead() {
        val sc = scene(state(true))
        assertTrue("MakeHuman head shown", sc.blossomHeadMesh === sc.mhHeadResult!!.mesh)
        val share = clippingShare(sc.blossomHairMesh, sc.blossomHeadMesh)
        assertTrue("hair vertices inside the head: ${share * 100}%", share <= 0.01f)
        val locks = clippingShare(sc.blossomHairWispsMesh, sc.blossomHeadMesh)
        assertTrue("hair locks inside the head: ${locks * 100}%", locks <= 0.01f)
    }

    // ---- Task 5: texture mode ----

    @Test fun texModeOnlyForShownMakeHumanMeshes() {
        val on = state(true)
        assertEquals(1f, makeHumanTexMode(isHeadMesh = true, isLashMesh = false, deform = on, legsMode = true))
        assertEquals(2f, makeHumanTexMode(isHeadMesh = false, isLashMesh = true, deform = on, legsMode = true))
        assertEquals(0f, makeHumanTexMode(isHeadMesh = false, isLashMesh = false, deform = on, legsMode = true))
        assertEquals(0f, makeHumanTexMode(true, false, on, legsMode = false))
        assertEquals(0f, makeHumanTexMode(true, false, on.copy(betaV5PortraitFace = true), true))
        assertEquals(0f, makeHumanTexMode(true, false, on.copy(betaV84CraniofacialSdf = false), true))
        assertEquals(0f, makeHumanTexMode(false, true, state(false), true))
    }

    @Test
    fun switchingHeadsMidArmMovementLeavesTheArmAsAFreshSceneWould() {
        // A head's body-neck stitch is built the first time that head is shown. On the device that can happen
        // while a hand is raised to the face, so start at rest, raise the hand, then switch.
        val classic = state(false).copy(betaV84CraniofacialSdf = false)
        val refined = state(false)
        val legacy = state(false).copy(betaV84Original = true)
        val mh = state(true)
        for (progress in floatArrayOf(0.6f, 1f)) for ((label, from, to) in listOf(
            Triple("classic->refined", classic, refined), Triple("classic->mh", classic, mh), Triple("refined->legacy", refined, legacy))) {
            val posed = { s: VulvaDeformationState -> s.copy(rightArmPose = BlossomArmPose.HAND_OVER_MOUTH, rightArmProgress = progress) }
            val switched = scene(from).also {
                it.update(posed(from), includeLithotomyBody = true)
                it.update(posed(to), includeLithotomyBody = true)
            }
            val fresh = scene(posed(to))
            for ((part, pick) in listOf<Pair<String, (VulvaAnatomySceneMesh) -> DynamicGlMesh>>(
                "body" to { it.blossomBodyMesh }, "hands" to { it.blossomHandsMesh }, "palms" to { it.blossomPalmsMesh })) {
                val a = snap(pick(switched)); val b = snap(pick(fresh))
                assertEquals("$label $part vertex count", b.size, a.size)
                var worst = 0f
                for (v in 0 until a.size / stride) for (c in 0..2) worst = maxOf(worst, kotlin.math.abs(a[v * stride + c] - b[v * stride + c]))
                assertTrue("$label@$progress $part: max vertex gap $worst", worst < 1e-3f)
                assertArrayEquals("$label $part indices", idx(pick(fresh)), idx(pick(switched)))
            }
        }
    }

    @Test
    fun throatAndChinKeepTheirFittedShape() {
        // Owner device check: the neck join sheared the throat back into a straight slope from chin to neck.
        // The join may reshape only the base of the neck: in front of the eyes, from the throat up to the lips,
        // the head keeps the fitted MakeHuman shape.
        val asset = MakeHumanHeadAssets.head()!!
        val (eyeL, eyeR) = eyeSphereCentres(BlossomUpperBodyBuilder.buildBlossomEyesMesh(betaV84CraniofacialSdf = true))
        val placement = placeMakeHuman(MakeHumanHeadAssets.meta()!!, eyeL, eyeR)
        val head = scene(state(true)).blossomHeadMesh.vertexData
        var worst = 0f; var worstY = 0f; var checked = 0
        for (v in 0 until asset.vertexCount) {
            val q = placement.apply(asset.positions[v * 3], asset.positions[v * 3 + 1], asset.positions[v * 3 + 2])
            if (q[1] < 5.52f || q[1] > 5.95f || q[2] < -0.2f) continue
            checked++
            for (c in 0..2) {
                val gap = kotlin.math.abs(head[v * stride + c] - q[c])
                if (gap > worst) { worst = gap; worstY = q[1] }
            }
        }
        assertTrue("checked $checked", checked > 50)
        assertTrue("throat/chin moved by $worst at y $worstY", worst < 0.01f)
    }
}
// AI Studio sync refresh 2026-12-22
