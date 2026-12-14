package com.example

import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertFalse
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
}
