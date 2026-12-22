package com.example

import com.example.ui.components.BlossomArmPose
import com.example.ui.components.BlossomClitoralRubTempo
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class BlossomClitoralRubContactTest {
    @Test
    fun clitoralRubTempoStartsSlowAndBuildsToAFastPlateau() {
        val ang = 1.3f
        val start = BlossomClitoralRubTempo.angularSpeed(0f, ang)
        val end = BlossomClitoralRubTempo.angularSpeed(BlossomClitoralRubTempo.RAMP_SEC, ang)
        assertTrue("rub must start slowly (start=$start rad/s <= 3.0)", start <= 3.0f)
        assertTrue("rub must build to a fast rhythm (end=$end rad/s >= 9.0)", end >= 9.0f)
        var prev = start
        var t = 0f
        while (t <= BlossomClitoralRubTempo.RAMP_SEC + 10f) {
            val w = BlossomClitoralRubTempo.angularSpeed(t, ang)
            assertTrue("tempo must never slow down while rubbing continues (t=$t, $w < $prev)", w >= prev - 1e-5f)
            assertTrue("tempo must change gradually (t=$t, step ${w - prev})", w - prev <= 0.25f)
            prev = w
            t += 0.25f
        }
        assertEquals(end, BlossomClitoralRubTempo.angularSpeed(BlossomClitoralRubTempo.RAMP_SEC + 30f, ang), 1e-4f)
        assertTrue(BlossomClitoralRubTempo.stimulusLevel(0f) in 0.45f..0.70f)
        assertEquals(1f, BlossomClitoralRubTempo.stimulusLevel(BlossomClitoralRubTempo.RAMP_SEC), 1e-4f)
    }

    @Test
    fun clitoralRubFingerPadsPressIntoTheHoodAndPushTheSkinAhead() {
        val scene = VulvaAnatomySceneMesh()
        val ang = 0.6f
        val rubbing = VulvaDeformationState(
            rightArmPose = BlossomArmPose.RUB_CLITORIS,
            rightArmProgress = 1f,
            clitoralRubAngleRad = ang,
            clitoralRubRadiusScale = 1f
        )
        val resting = VulvaDeformationState(clitoralRubAngleRad = ang)
        scene.update(rubbing, includeLithotomyBody = true)
        val target = scene.computeClitoralRubTarget(rubbing)
        val span = VulvaAnatomySceneMesh.RUB_PAD_HALF_SPAN_X
        // Round 5: the hood skin now travels with the fingers, so compare against the rest skin at the point it was
        // dragged from (the dent and the ridge are what is left)
        fun drop(x: Float, y: Float): Float {
            val m = VulvaAnatomySceneMesh
            val gx = x / m.RUB_DRAG_SIGMA_X
            val gy = (y - m.RUB_DRAG_CENTRE_Y) / m.RUB_DRAG_SIGMA_Y
            val g = kotlin.math.exp(-(gx * gx + gy * gy))
            val fx = x - kotlin.math.cos(ang) * 0.036f * m.RUB_DRAG_GAIN * g
            val fy = y - kotlin.math.sin(ang) * 0.044f * m.RUB_DRAG_GAIN * g
            return scene.sampleBodySurfaceZForTest(fx, fy, resting) - scene.sampleBodySurfaceZForTest(x, y, rubbing)
        }
        for (side in listOf(-1f, 1f)) {
            val d = drop(target.x + side * span, target.y)
            assertTrue("pad ${if (side < 0) "index" else "middle"} must dent the skin (drop=$d >= 0.004)", d >= 0.004f)
        }
        // Stroke direction at angle a is (-sin a * 0.036, cos a * 0.044): skin bunches up just ahead of the pads.
        val tx = -kotlin.math.sin(ang) * 0.036f
        val ty = kotlin.math.cos(ang) * 0.044f
        val tl = sqrt(tx * tx + ty * ty)
        val lead = VulvaAnatomySceneMesh.RUB_BUNCH_LEAD
        val ahead = -drop(target.x + tx / tl * lead, target.y + ty / tl * lead)
        assertTrue("skin ahead of the stroke must bunch up (rise=$ahead >= 0.0015)", ahead >= 0.0015f)
        // Away from the hand the skin is untouched
        assertEquals(0f, drop(0.30f, -0.10f), 1e-5f)
        // The pads sit on the pressed surface instead of hovering above it
        val glansTop = scene.glansMesh.vertexData[2]
        val surf = maxOf(scene.sampleBodySurfaceZForTest(target.x, target.y, rubbing), glansTop)
        assertTrue("pad midpoint must touch the pressed skin (hover=${target.z - surf} <= 0.0045)", target.z - surf <= 0.0045f)
    }

    @Test
    fun clitoralRubDragsTheHoodAndLabiaTopsWithTheFingers() {
        // Round 5 (owner: the rub did not deform the labia / hood): the skin under the pads must travel with the stroke,
        // so the hood fold and the tops of the labia minora slide with the fingers; the outer labia stay put
        val scene = VulvaAnatomySceneMesh()
        val rubbing = VulvaDeformationState(
            rightArmPose = BlossomArmPose.RUB_CLITORIS,
            rightArmProgress = 1f,
            clitoralRubAngleRad = 0f, // fingers offset 0.036 toward +x
            clitoralRubRadiusScale = 1f
        )
        val resting = VulvaDeformationState(clitoralRubAngleRad = 0f)
        scene.update(rubbing, includeLithotomyBody = true)
        // material pattern (mucosa + pigment) along a row; the dent and ridge change only height, so the pattern's
        // best-matching shift is the skin's own travel
        fun row(y: Float, s: VulvaDeformationState) = (0..240).map { i ->
            val v = scene.evaluateVulvaDetailForTest(-0.12f + i * 0.001f, y, s); v[1] + v[4]
        }
        fun travel(y: Float): Float {
            val a = row(y, resting); val b = row(y, rubbing)
            var best = 0; var bestErr = Double.MAX_VALUE
            for (k in -30..30) {
                var e = 0.0; var n = 0
                for (i in 40..200) { val j = i + k; if (j in a.indices) { val d = (b[j] - a[i]).toDouble(); e += d * d; n++ } }
                if (e / n < bestErr) { bestErr = e / n; best = k }
            }
            return best * 0.001f
        }
        val hood = travel(0.27f)
        assertTrue("hood skin must travel with the fingers (shift=$hood >= 0.012)", hood >= 0.012f)
        val labiaTops = travel(0.17f)
        assertTrue("tops of the labia must be tugged a little (shift=$labiaTops >= 0.003)", labiaTops >= 0.003f)
        val lower = travel(-0.10f)
        assertTrue("the lower labia must stay put (shift=$lower <= 0.002)", kotlin.math.abs(lower) <= 0.002f)
    }
}
// AI Studio sync refresh 2026-12-22
