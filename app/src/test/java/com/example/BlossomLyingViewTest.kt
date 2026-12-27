package com.example

import androidx.compose.ui.geometry.Offset
import com.example.ui.components.BackArm
import com.example.ui.components.BlossomTouchHitResolver
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FreeArm
import com.example.ui.components.LyingBack
import com.example.ui.components.LyingBend
import com.example.ui.components.SitUpBend
import com.example.ui.components.TouchTargetZone
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaCamera3D
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.frameBlossomFullBody
import com.example.ui.components.withBackArm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.min

/** Touches, dots and views find her where she lies with her lower back bent on her back ([LyingBend]). */
class BlossomLyingViewTest {
    private val st = DynamicGlMesh.FLOATS_PER_VERTEX
    private val backs = listOf(LyingBack(20f, 0f, 0f), LyingBack(-30f, 0f, 0f), LyingBack(0f, 20f, 0f), LyingBack(0f, -20f, 10f), LyingBack(0f, 0f, 20f), LyingBack(10f, -10f, -15f))
    private val sitUps = listOf(0f, 1f)
    private val cam = VulvaCamera3D(yawDeg = 0f, pitchDeg = 12f, zoom = 0.2f, targetY = 1.5f, targetZ = 0f)
    private val straightOn = BlossomTouchHitResolver.posedProjector(cam, 0.86f, VulvaDeformationState())

    /** Where a point of her as she lies straight is drawn; [head]: on her head. */
    private fun drawn(p: FloatArray, back: LyingBack, sitUp: Float, head: Boolean): FloatArray {
        val b = LyingBend.of(back)!!; val q = p.copyOf()
        if (head) b.neck?.draw(q[0], q[1], q[2], 0f, q)
        b.bend(q[0], q[1], q[2], q)
        SitUpBend.bend(q[0], q[1], q[2], SitUpBend.ANGLE * sitUp, q)
        return q
    }

    @Test
    fun pointsProjectWhereSheIsDrawn() {
        for (back in backs) for (sitUp in sitUps) {
            val projector = BlossomTouchHitResolver.posedProjector(cam, 0.86f, VulvaDeformationState(sitUp = sitUp, lyingBack = back))
            for (p in listOf(floatArrayOf(0.7f, 3.9f, 0.1f), floatArrayOf(-0.5f, 2.2f, 0f), floatArrayOf(0f, 0.04f, 0.12f), floatArrayOf(1f, -3f, 0.5f))) {
                val at = projector.projectUnclamped(p)!!; val to = straightOn.projectUnclamped(drawn(p, back, sitUp, false))!!
                assertEquals("$back", to.x, at.x, 1e-5f); assertEquals("$back", to.y, at.y, 1e-5f)
            }
            val chin = floatArrayOf(0f, 5.7f, -0.1f)
            val at = projector.projectUnclamped(chin[0], chin[1], chin[2], headRigid = 1f)!!; val to = straightOn.projectUnclamped(drawn(chin, back, sitUp, true))!!
            assertEquals("$back her face goes with her neck", to.x, at.x, 1e-5f); assertEquals("$back", to.y, at.y, 1e-5f)
        }
    }

    /** A finger on her drawn hand finds it, a ready-made or a dragged one. */
    @Test
    fun aTouchFindsTheHandWhereItIsDrawn() {
        val report = StringBuilder()
        for (back in backs) for (sitUp in sitUps) for (side in listOf(-1f, 1f)) for (arm in listOf(null, BackArm(FreeArm(90f, 60f, 20f)))) {
            val s = APP_DEFAULTS.copy(sitUp = sitUp, lyingBack = back).withBackArm(side, arm)
            val scene = VulvaAnatomySceneMesh()
            scene.update(s, includeLithotomyBody = true)
            val m = scene.blossomPalmsMesh; val sum = FloatArray(3); val q = FloatArray(3); var n = 0
            for (i in 0 until m.vertexCount) {
                for (c in 0..2) q[c] = m.vertexBuffer.get(i * st + c)
                // Each hand's own half of the mesh.
                if ((i < m.vertexCount / 2) != (side < 0f)) continue
                LyingBend.of(s)!!.chest(q[0], q[1], q[2], q)
                SitUpBend.bend(q[0], q[1], q[2], SitUpBend.angle(s), q)
                for (c in 0..2) sum[c] += q[c]
                n++
            }
            val at = straightOn.projectUnclamped(floatArrayOf(sum[0] / n, sum[1] / n, sum[2] / n))!!
            val hit = BlossomTouchHitResolver.resolveTouchZone(Offset(at.x, at.y), cam, 0.86f, s, showFullBody = true)
            val want = if (side < 0f) TouchTargetZone.LEFT_HAND else TouchTargetZone.RIGHT_HAND
            if (hit.zone != want) report.append("$back sitting up $sitUp side $side $arm: ${hit.zone}\n")
        }
        assertEquals("", report.toString())
    }

    private val faceView = VulvaCamera3D(yawDeg = 0f, pitchDeg = 4f, zoom = 0.80f, targetY = 6.40f, targetZ = -0.82f)
    private val chestView = VulvaCamera3D(yawDeg = 0f, pitchDeg = 6f, zoom = 0.37f, targetY = 4.54f, targetZ = -0.82f)
    private val wideViews = listOf(VulvaCamera3D(yawDeg = 0f, pitchDeg = 13f, zoom = 0.140f, targetY = 1.05f, targetZ = -0.62f),
        VulvaCamera3D(yawDeg = -46f, pitchDeg = 17f, zoom = 0.160f, targetY = 1.05f, targetZ = -0.62f), VulvaCamera3D(yawDeg = 46f, pitchDeg = 17f, zoom = 0.160f, targetY = 1.05f, targetZ = -0.62f))

    /** The views of her face and chest look at them where they are, from the side they did; the others stay. */
    @Test
    fun theViewsOfHerUpperBodyGoWithHer() {
        val report = StringBuilder()
        for (back in backs) {
            val b = LyingBend.of(back)!!
            for (v in wideViews + VulvaCamera3D()) assertEquals(v, b.follow(v))
            assertEquals(faceView.copy(allFours = true), b.follow(faceView.copy(allFours = true)))
            for (sitUp in sitUps) for (v in listOf(faceView, chestView)) {
                val s = VulvaDeformationState(sitUp = sitUp, lyingBack = back); val face = v === faceView
                val was = SitUpBend.follow(v, SitUpBend.angle(s)); val now = SitUpBend.follow(b.follow(v), SitUpBend.angle(s))
                val before = BlossomTouchHitResolver.posedProjector(was, 0.6f, s.copy(lyingBack = null))
                val after = BlossomTouchHitResolver.posedProjector(now, 0.6f, s)
                for (p in if (face) listOf(floatArrayOf(0f, 6.4f, -0.1f), floatArrayOf(0f, 5.75f, -0.15f)) else listOf(floatArrayOf(0f, 4.4f, -0.4f))) {
                    val h = if (face) 1f else 0f
                    val a = before.projectUnclamped(p[0], p[1], p[2], h)!!; val c = after.projectUnclamped(p[0], p[1], p[2], h)!!
                    // The view does not roll with a lean, so her chin swings a little to the side under her face.
                    if (abs(a.x - c.x) > (if (p[1] == 5.75f) 0.22f else 0.13f) || abs(a.y - c.y) > 0.09f || abs(a.depth - c.depth) > 0.15f * a.depth)
                        report.append("$back sitting up $sitUp ${if (face) "face" else "chest"}: %.2f %.2f at %.1f to %.2f %.2f at %.1f\n".format(a.x, a.y, a.depth, c.x, c.y, c.depth))
                }
            }
        }
        assertEquals("", report.toString())
    }

    /** The wide views show all of her: her head, elbows and hands. */
    @Test
    fun theWideViewsShowAllOfHer() {
        for (back in backs) for (sitUp in sitUps) for (view in wideViews) for (aspect in listOf(0.5f, 1f)) {
            val s = VulvaDeformationState(sitUp = sitUp, lyingBack = back)
            val c = frameBlossomFullBody(view, aspect, false, false, SitUpBend.angle(s), LyingBend.of(s))
            val projector = BlossomTouchHitResolver.posedProjector(c, aspect, s)
            var edge = 1f
            for (p in listOf(floatArrayOf(0f, 7.6f, -0.9f), floatArrayOf(0.9f, 6.9f, -1f), floatArrayOf(-0.9f, 6.9f, -1f), floatArrayOf(2.5f, -0.4f, -1f), floatArrayOf(-2.5f, -0.4f, -1f), floatArrayOf(1.7f, -5.5f, -1f), floatArrayOf(-1.7f, -5.5f, -1f))) {
                val at = projector.projectUnclamped(p[0], p[1], p[2], if (p[1] > 6f) 1f else 0f)!!
                edge = min(edge, min(min(at.x, 1f - at.x), min(at.y, 1f - at.y)))
            }
            assertTrue("$back sitting up $sitUp ${view.yawDeg} at $aspect: $edge", edge > 0.015f)
        }
    }
}
