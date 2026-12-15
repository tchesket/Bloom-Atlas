package com.example

import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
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
}
