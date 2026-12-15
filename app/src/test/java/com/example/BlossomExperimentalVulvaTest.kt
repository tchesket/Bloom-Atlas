package com.example

import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.vulvaTissueReleaseDampingRatio
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Experimental vulva pass (Beta Lab "Experimental vulva"). The switch is off by default and, while
 * off, every vulva mesh must be bit-identical to the default state's.
 */
class BlossomExperimentalVulvaTest {

    @Test
    fun experimentalVulvaIsOffByDefault() {
        assertFalse(VulvaDeformationState().betaVulvaExperimental)
        val session = BlossomViewportSessionState()
        assertFalse(session.betaVulvaExperimental)
        session.betaVulvaExperimental = true
        session.disableAllBetaToggles()
        assertFalse("All off must clear the experimental switch", session.betaVulvaExperimental)
    }

    @Test
    fun flagOffMeshesMatchDefaultAndToggleBackRestoresThem() {
        val scene = VulvaAnatomySceneMesh()
        val base = VulvaDeformationState()
        scene.update(base, includeLithotomyBody = true)
        val patch = scene.blossomVulvaPatchMesh.vertexData.copyOf()
        val arch = scene.labiaHoodArchMesh.vertexData.copyOf()
        val glans = scene.glansMesh.vertexData.copyOf()

        scene.update(base.copy(betaVulvaExperimental = true), includeLithotomyBody = true)
        scene.update(base.copy(betaVulvaExperimental = false), includeLithotomyBody = true)
        assertTrue("patch must return to baseline", patch.contentEquals(scene.blossomVulvaPatchMesh.vertexData))
        assertTrue("arch must return to baseline", arch.contentEquals(scene.labiaHoodArchMesh.vertexData))
        assertTrue("glans must return to baseline", glans.contentEquals(scene.glansMesh.vertexData))
    }

    /** Highest arch (hood/labia sheet) z within [radius] of (x, y) in plan view, or -inf if none. */
    private fun archTopZ(scene: VulvaAnatomySceneMesh, x: Float, y: Float, radius: Float): Float {
        val d = scene.labiaHoodArchMesh.vertexData
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        var best = Float.NEGATIVE_INFINITY
        var i = 0
        while (i + 2 < d.size) {
            val dx = d[i] - x; val dy = d[i + 1] - y
            if (dx * dx + dy * dy < radius * radius && d[i + 2] > best) best = d[i + 2]
            i += n
        }
        return best
    }

    /** Glans apex (front-most vertex): x, y, z. */
    private fun glansApex(scene: VulvaAnatomySceneMesh): FloatArray {
        val d = scene.glansMesh.vertexData
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        var bi = 0
        var i = 0
        while (i + 2 < d.size) { if (d[i + 2] > d[bi + 2]) bi = i; i += n }
        return floatArrayOf(d[bi], d[bi + 1], d[bi + 2])
    }

    private val hoodState = VulvaDeformationState(
        betaV2NonInvertingLabiaFold = true,
        betaV2BalancedUpperVulvaDepthWithCrest = true,
        betaVulvaExperimental = true
    )

    @Test
    fun hoodCoversUpperGlansAtRestAndUncoversItWhenRetracted() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(hoodState.copy(hoodRetract = 0f), includeLithotomyBody = true)
        val d = scene.glansMesh.vertexData
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        val apex = glansApex(scene)
        val topY = (0 until d.size / n).maxOf { d[it * n + 1] }
        var checked = 0
        var covered = 0
        for (k in 0 until d.size / n) {
            val x = d[k * n]; val y = d[k * n + 1]; val z = d[k * n + 2]
            if (kotlin.math.abs(x) < 0.006f && y > apex[1] && y < apex[1] + 0.8f * (topY - apex[1])) {
                checked++
                if (archTopZ(scene, x, y, 0.008f) > z) covered++
            }
        }
        assertTrue("need glans samples in the upper half", checked > 0)
        assertEquals("hood must cover the upper half of the glans at rest", checked, covered)

        scene.update(hoodState.copy(hoodRetract = 1f), includeLithotomyBody = true)
        val apexR = glansApex(scene)
        assertTrue("retracted hood must leave the glans apex exposed",
            archTopZ(scene, apexR[0], apexR[1], 0.008f) < apexR[2])
    }

    @Test
    fun labiaFreeEdgeIsDarkerAndOuterFaceDrierWithFlagOn() {
        val scene = VulvaAnatomySceneMesh()
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        val r = ((scene.archRows - 1) * 0.75f).toInt() // a mid-labia row on the right side
        fun rowStats(st: VulvaDeformationState): FloatArray {
            scene.update(st, includeLithotomyBody = true)
            val d = scene.labiaHoodArchMesh.vertexData
            var maxPig = 0f
            for (c in 0 until scene.archCols) maxPig = maxOf(maxPig, d[(r * scene.archCols + c) * n + 9])
            // outer face, short of the outer seam where the sheet takes the body's own wetness
            val cs = (scene.archCols / 2) until (scene.archCols * 4 / 5)
            val outerWet = cs.map { d[(r * scene.archCols + it) * n + 7] }.average().toFloat()
            return floatArrayOf(maxPig, outerWet)
        }
        val off = rowStats(hoodState.copy(betaVulvaExperimental = false))
        val on = rowStats(hoodState)
        assertTrue("free edge must be more pigmented: off=${off[0]} on=${on[0]}", on[0] > off[0] + 0.05f)
        assertTrue("outer face must be drier: off=${off[1]} on=${on[1]}", on[1] < off[1])
    }

    /** Outer labia (left) along y = 0: peak heightfield lift, and how far the crest stands above its medial side. */
    private fun majora(scene: VulvaAnatomySceneMesh, st: VulvaDeformationState): FloatArray {
        var peak = -9f
        var peakX = 0f
        var x = -0.6f
        while (x < -0.02f) {
            val d = scene.evaluateVulvaDetailForTest(x, 0f, st)[0]
            if (d > peak) { peak = d; peakX = x }
            x += 0.005f
        }
        return floatArrayOf(peak, peak - scene.evaluateVulvaDetailForTest(peakX + 0.10f, 0f, st)[0])
    }

    /** Mid-labia arch row (right side): how far the inner labia's crest stands above the sheet's outer seam. */
    private fun minoraRimOverOuter(scene: VulvaAnatomySceneMesh, st: VulvaDeformationState): Float {
        scene.update(st, includeLithotomyBody = true)
        val a = scene.labiaHoodArchMesh.vertexData
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        val r = ((scene.archRows - 1) * 0.75f).toInt()
        var top = -9f
        for (c in 0 until scene.archCols) top = maxOf(top, a[(r * scene.archCols + c) * n + 2])
        return top - a[(r * scene.archCols + scene.archCols - 1) * n + 2]
    }

    @Test
    fun spreadKeepsOuterLabiaVolumeAndInnerLabiaDistinct() {
        val scene = VulvaAnatomySceneMesh()
        val sp = 0.8f
        val spread = hoodState.copy(leftOuter = sp, rightOuter = sp, leftInner = sp, rightInner = sp)
        val rest = majora(scene, hoodState)
        val open = majora(scene, spread)
        assertTrue("outer labia keep their height: rest=${rest[0]} open=${open[0]}", open[0] >= 0.85f * rest[0])
        assertTrue("outer labia keep a medial roll: rest=${rest[1]} open=${open[1]}", open[1] >= 0.5f * rest[1])
        val rimOff = minoraRimOverOuter(scene, spread.copy(betaVulvaExperimental = false))
        val rimOn = minoraRimOverOuter(scene, spread)
        assertTrue("inner labia stand clear of the outer labia: off=$rimOff on=$rimOn", rimOn >= rimOff + 0.010f)
    }

    /** Highest inner-labia crest over the mid-labia arch row (right side). */
    private fun minoraCrestZ(scene: VulvaAnatomySceneMesh): Float {
        val a = scene.labiaHoodArchMesh.vertexData
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        val r = ((scene.archRows - 1) * 0.75f).toInt()
        var top = -9f
        for (c in 0 until scene.archCols) top = maxOf(top, a[(r * scene.archCols + c) * n + 2])
        return top
    }

    @Test
    fun arousalSwellsTheLabiaAndTracksLiveEngorgement() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(hoodState.copy(clitoralEngorgement = 0f), includeLithotomyBody = true)
        val calm = minoraCrestZ(scene)
        // engorgement alone changing must still reshape the labia (not just the glans)
        scene.update(hoodState.copy(clitoralEngorgement = 0.5f), includeLithotomyBody = true)
        val aroused = minoraCrestZ(scene)
        assertTrue("labia must swell with arousal: calm=$calm aroused=$aroused", aroused > calm + 0.004f)

        scene.update(hoodState.copy(betaVulvaExperimental = false, clitoralEngorgement = 0f), includeLithotomyBody = true)
        val offCalm = minoraCrestZ(scene)
        scene.update(hoodState.copy(betaVulvaExperimental = false, clitoralEngorgement = 0.5f), includeLithotomyBody = true)
        assertEquals("flag off: labia unchanged by engorgement", offCalm, minoraCrestZ(scene), 0f)
    }

    /** Peak overshoot of a unit release simulated with the given damping ratio (unit stiffness). */
    private fun simulatedOvershoot(zeta: Float): Float {
        var x = 1.0; var v = 0.0; var minX = 1.0
        val k = 1.0; val c = 2.0 * zeta; val dt = 0.001
        repeat(20000) { v += (-k * x - c * v) * dt; x += v * dt; if (x < minX) minX = x }
        return (-minX).toFloat().coerceAtLeast(0f)
    }

    @Test
    fun releaseSpringFollowsThroughWithFlagOn() {
        val norm = 0.57f / 0.40f // default resistance over the curve reference
        val off = simulatedOvershoot(vulvaTissueReleaseDampingRatio(norm, experimental = false))
        val on = simulatedOvershoot(vulvaTissueReleaseDampingRatio(norm, experimental = true))
        assertEquals("flag off keeps the shipped damping", 0.76f + 0.06f * 1.425f, vulvaTissueReleaseDampingRatio(norm, false), 1e-6f)
        assertTrue("flag on must visibly follow through: off=$off on=$on", on >= 0.08f && on > 2f * off)
    }
}
