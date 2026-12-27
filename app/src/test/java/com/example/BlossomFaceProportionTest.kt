package com.example

import com.example.ui.components.BlossomCraniofacialV84Builder
import com.example.ui.components.BlossomUpperBodyBuilder
import com.example.ui.components.DynamicGlMesh
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class BlossomFaceProportionTest {
    @Test
    fun faceStepSlimsTheNoseWithoutAMuzzleAndLeavesEyesLipsAndNeck() {
        val mesh = BlossomCraniofacialV84Builder.buildV84HeadMesh().mesh
        val rest = mesh.vertexData.copyOf()
        BlossomUpperBodyBuilder.applyAstraFace(mesh)
        val data = mesh.vertexData
        var tipLift = 0f
        var chinLift = 0f
        var tips = 0
        var chins = 0
        for (k in rest.indices step DynamicGlMesh.FLOATS_PER_VERTEX) {
            val p = BlossomUpperBodyBuilder.v84HeadWorldToLocal(rest[k], rest[k + 1], rest[k + 2])
            val q = BlossomUpperBodyBuilder.v84HeadWorldToLocal(data[k], data[k + 1], data[k + 2])
            val length = sqrt(data[k + 3] * data[k + 3] + data[k + 4] * data[k + 4] + data[k + 5] * data[k + 5])
            assertEquals("normal must stay unit length", 1f, length, 0.01f)
            val lips = abs(p[0]) < 0.11f && p[1] in -0.50f..-0.36f
            if (p[1] > 0f || p[2] < 0.15f || lips) {
                for (c in 0..2) assertEquals("moved a fixed point at ${p.toList()}", p[c], q[c], 1e-4f)
            }
            if (abs(p[0]) < 0.03f && p[1] in -0.24f..-0.20f && p[2] > 0.85f) { tipLift += q[1] - p[1]; tips++ }
            if (abs(p[0]) < 0.05f && p[1] in -0.70f..-0.665f && p[2] > 0.50f) { chinLift += q[1] - p[1]; chins++ }
        }
        assertTrue("missing nose or chin samples ($tips, $chins)", tips > 5 && chins > 5)
        assertEquals(BlossomUpperBodyBuilder.NOSE_LIFT, tipLift / tips, 0.002f)
        // The chin is shorter, but a long upper lip above it would read as a muzzle.
        assertTrue("nose base must stay close to the lip", tipLift / tips <= 0.012f)
        assertTrue("chin must be a little shorter (${chinLift / chins})", chinLift / chins in 0.018f..0.025f)
    }
}
// AI Studio sync refresh 2026-12-22
