package com.example

import com.example.ui.components.BlossomCraniofacialV84FeaturesBuilder
import com.example.ui.components.BlossomCraniofacialV84OriginalFeaturesBuilder
import com.example.ui.components.BlossomUpperBodyBuilder
import com.example.ui.components.headOriginalUniform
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

/** Beta Heads picker: "Original v84" (builders as at commit 1d9e4d2) alongside today's refined v84. */
class BlossomHeadV84OriginalTest {

    private fun snapshot(mesh: DynamicGlMesh): FloatArray {
        val out = FloatArray(mesh.vertexCount * DynamicGlMesh.FLOATS_PER_VERTEX)
        val buf = mesh.vertexBuffer.duplicate(); buf.position(0); buf.get(out)
        return out
    }

    private fun indices(mesh: DynamicGlMesh): ShortArray {
        val out = ShortArray(mesh.indexCount)
        val buf = mesh.indexBuffer.duplicate(); buf.position(0); buf.get(out)
        return out
    }

    private fun v83Only() = v84(false).copy(betaV84CraniofacialSdf = false)

    private fun maxAbsDiff(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size) return Float.POSITIVE_INFINITY
        var m = 0f
        for (i in a.indices) m = max(m, abs(a[i] - b[i]))
        return m
    }

    private fun assertFinite(mesh: DynamicGlMesh, label: String) {
        val d = snapshot(mesh)
        assertTrue("$label should have vertices", mesh.vertexCount > 0)
        for (i in d.indices) assertTrue("$label value $i must be finite", d[i].isFinite())
    }

    private fun v84(original: Boolean, mouthOpen: Float = 0f, portrait: Boolean = false) = VulvaDeformationState(
        betaClassicFacePolish = true,
        betaV81EyelidAndEyeRealism = true,
        betaV81NoseAndLipMouth = true,
        betaV81FacialContourAndSkin = true,
        betaV82FacialSculptAndNose = true,
        betaV82EyelidEyeIntegration = true,
        betaV82OpenMouthAndSkin = true,
        betaV83AnatomicalFaceSculpt = true,
        betaV84CraniofacialSdf = true,
        betaV84Original = original,
        betaV5PortraitFace = portrait,
        betaSmoothNeckSeam = true,
        mouthOpen = mouthOpen
    )

    @Test
    fun originalHeadDiffersFromRefined() {
        val refined = VulvaAnatomySceneMesh().also { it.update(v84(false), includeLithotomyBody = true) }
        val original = VulvaAnatomySceneMesh().also { it.update(v84(true), includeLithotomyBody = true) }
        val d = maxAbsDiff(snapshot(refined.blossomHeadMesh), snapshot(original.blossomHeadMesh))
        assertTrue("Original v84 head must differ from refined (max diff $d)", d > 1e-4f)
    }

    @Test
    fun switchingBackRestoresRefinedExactly() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(v84(false), includeLithotomyBody = true)
        val head0 = snapshot(scene.blossomHeadMesh)
        val hair0 = snapshot(scene.blossomHairMesh)
        val lashes0 = snapshot(scene.blossomEyelashesMesh)
        repeat(2) {
            scene.update(v84(true), includeLithotomyBody = true)
            scene.update(v84(false), includeLithotomyBody = true)
            assertArrayEquals("refined head restored exactly", head0, snapshot(scene.blossomHeadMesh), 0f)
            assertArrayEquals("refined hair restored exactly", hair0, snapshot(scene.blossomHairMesh), 0f)
            assertArrayEquals("refined lashes restored exactly", lashes0, snapshot(scene.blossomEyelashesMesh), 0f)
        }
    }

    @Test
    fun portraitFaceOverridesOriginalLikeRefined() {
        val a = VulvaAnatomySceneMesh().also { it.update(v84(false, portrait = true), includeLithotomyBody = true) }
        val b = VulvaAnatomySceneMesh().also { it.update(v84(true, portrait = true), includeLithotomyBody = true) }
        assertArrayEquals(snapshot(a.blossomHeadMesh), snapshot(b.blossomHeadMesh), 0f)
    }

    @Test
    fun originalWithMouthOpenIsFinite() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(v84(true, mouthOpen = 0.5f), includeLithotomyBody = true)
        assertFinite(scene.blossomHeadMesh, "original head")
        assertFinite(scene.blossomHairMesh, "original hair")
        assertFinite(scene.blossomHairWispsMesh, "original hair locks")
        assertFinite(scene.blossomEyelashesMesh, "original lashes")
        assertFinite(scene.blossomMouthInteriorMesh, "original mouth interior")
    }

    @Test
    fun upperLashLengths() {
        assertEquals(0.0320f, BlossomUpperBodyBuilder.v84UpperLashLength(1f, 1f, original = true), 1e-6f)
        assertEquals(0.0620f, BlossomUpperBodyBuilder.v84UpperLashLength(1f, 1f, original = false), 1e-6f)
    }

    @Test
    fun lowerLashLengths() {
        assertEquals(0.0050f, BlossomUpperBodyBuilder.v84LowerLashLength(1f, 1f, original = true), 1e-6f)
        assertEquals(0.0150f, BlossomUpperBodyBuilder.v84LowerLashLength(1f, 1f, original = false), 1e-6f)
    }

    @Test
    fun originalBlinkUsesOriginalWaterlineClosedPose() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(v84(true), includeLithotomyBody = true)
        val rims = scene.blossomEyelidRimsMesh
        val expected = BlossomCraniofacialV84OriginalFeaturesBuilder.buildV84EyelidWaterlineClosedPose(rims).first
        val refinedClosed = BlossomCraniofacialV84FeaturesBuilder.buildV84EyelidWaterlineClosedPose(rims).first
        assertTrue("precondition: original and refined closed waterlines differ", maxAbsDiff(expected, refinedClosed) > 1e-4f)
        assertArrayEquals(expected, scene.blossomHeadRigCache.eyelidRimsClosedPosNorm, 0f)
    }

    @Test
    fun originalShadingUniformOnlyWhenV84HeadIsShown() {
        assertEquals(1f, headOriginalUniform(v84(true), legsMode = true), 0f)
        assertEquals(0f, headOriginalUniform(v84(false), legsMode = true), 0f)
        assertEquals(0f, headOriginalUniform(v84(true), legsMode = false), 0f)
        assertEquals(0f, headOriginalUniform(v84(true, portrait = true), legsMode = true), 0f)
        assertEquals(0f, headOriginalUniform(v84(true).copy(betaV84CraniofacialSdf = false), legsMode = true), 0f)
    }

    @Test
    fun switchingAcrossAllHeadsLeavesNoStaleBodyStitchOrMeshes() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(v84(false), includeLithotomyBody = true)
        val head0 = snapshot(scene.blossomHeadMesh)
        val body0 = snapshot(scene.blossomBodyMesh)
        val bodyIdx0 = indices(scene.blossomBodyMesh)
        val hair0 = snapshot(scene.blossomHairMesh)
        scene.update(v84(true), includeLithotomyBody = true)
        assertTrue("Original differs within the same scene", maxAbsDiff(head0, snapshot(scene.blossomHeadMesh)) > 1e-4f)
        scene.update(v83Only(), includeLithotomyBody = true)
        val v83Fresh = VulvaAnatomySceneMesh().also { it.update(v83Only(), includeLithotomyBody = true) }
        assertArrayEquals("v83 after Original == fresh v83 head", snapshot(v83Fresh.blossomHeadMesh), snapshot(scene.blossomHeadMesh), 0f)
        assertArrayEquals("v83 after Original == fresh v83 body", snapshot(v83Fresh.blossomBodyMesh), snapshot(scene.blossomBodyMesh), 0f)
        assertTrue("v83 after Original == fresh v83 body indices", indices(v83Fresh.blossomBodyMesh).contentEquals(indices(scene.blossomBodyMesh)))
        scene.update(v84(false), includeLithotomyBody = true)
        assertArrayEquals("refined head restored", head0, snapshot(scene.blossomHeadMesh), 0f)
        assertArrayEquals("refined body restored", body0, snapshot(scene.blossomBodyMesh), 0f)
        assertTrue("refined body indices restored", bodyIdx0.contentEquals(indices(scene.blossomBodyMesh)))
        assertArrayEquals("refined hair restored", hair0, snapshot(scene.blossomHairMesh), 0f)
    }

    @Test
    fun switchingWithMouthOpenStaysFinite() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(v84(false, mouthOpen = 0.5f), includeLithotomyBody = true)
        scene.update(v84(true, mouthOpen = 0.5f), includeLithotomyBody = true)
        assertFinite(scene.blossomHeadMesh, "original head after switching with mouth open")
        assertFinite(scene.blossomMouthInteriorMesh, "original mouth interior after switching")
        scene.update(v84(false, mouthOpen = 0.5f), includeLithotomyBody = true)
        assertFinite(scene.blossomHeadMesh, "refined head after switching back with mouth open")
        assertFalse(scene.blossomHeadMesh.vertexCount == 0)
    }
}
// AI Studio sync refresh 2026-12-22
