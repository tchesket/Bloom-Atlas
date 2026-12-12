package com.example

import com.example.ui.components.BlossomButtPlugBuilder
import com.example.ui.components.BlossomButtPlugDrag
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlossomButtPlugDragTest {

    @Test
    fun pullingThePlugSlidesItOutAlongItsAxisAndStretchesTheRingToTheBulb() {
        val scene = VulvaAnatomySceneMesh()
        val seated = VulvaDeformationState(showButtPlug = true)
        val pulled = seated.copy(buttPlugWithdraw = 1f)
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val capRow = (BlossomButtPlugBuilder.PLUG_PROFILE_ROWS - 1) * BlossomButtPlugBuilder.PLUG_RADIAL_COLS * st

        scene.update(seated, includeLithotomyBody = true)
        val a0 = scene.computeButtPlugAnchor(seated)
        val cap0 = scene.blossomButtPlugMesh!!.vertexData.copyOfRange(capRow, capRow + 3)
        scene.update(pulled, includeLithotomyBody = true)
        val cap1 = scene.blossomButtPlugMesh!!.vertexData.copyOfRange(capRow, capRow + 3)
        val moved = floatArrayOf(cap1[0] - cap0[0], cap1[1] - cap0[1], cap1[2] - cap0[2])
        val along = moved[0] * a0.nx + moved[1] * a0.ny + moved[2] * a0.nz
        assertEquals("jewel base must slide out by the full travel", BlossomButtPlugBuilder.WITHDRAW_TRAVEL, along, 0.004f)

        assertEquals(0.068f, BlossomButtPlugBuilder.radiusAtSphincter(0f), 1e-4f)
        assertEquals(0.130f, BlossomButtPlugBuilder.radiusAtSphincter(1f), 1e-4f)
        var prev = 0f
        for (i in 0..20) {
            val r = BlossomButtPlugBuilder.radiusAtSphincter(i / 20f)
            assertTrue("ring radius must grow as the bulb comes out", r >= prev - 1e-6f)
            prev = r
        }

        // The raised sphincter cuff rides outward with the bulb: the old cuff site sinks into the widened ring
        fun lift(x: Float) = scene.sampleBodySurfaceZForTest(x, -0.86f, pulled) - scene.sampleBodySurfaceZForTest(x, -0.86f, seated)
        val cuffOut = 0.80f * 0.118f + BlossomButtPlugBuilder.radiusAtSphincter(1f) - BlossomButtPlugBuilder.radiusAtSphincter(0f)
        assertTrue("cuff must ride out to the bulb radius (lift at $cuffOut = ${lift(cuffOut)})", lift(cuffOut) >= 0.008f)
        assertTrue("ring must open past the old cuff (lift at 0.07 = ${lift(0.07f)})", lift(0.07f) <= -0.010f)
        // ...but stays a ring round the bulb on the tilted skin: the perineum above it must not bulge up into a ledge
        val perineum = scene.sampleBodySurfaceZForTest(0f, -0.66f, pulled) - scene.sampleBodySurfaceZForTest(0f, -0.66f, seated)
        assertTrue("perineum above the ring must not rise when the plug is drawn out (lift = $perineum)", perineum <= 0.010f)
    }

    @Test
    fun dragControllerResistsNearTheBulbSettlesBackInAndDrivesStimulus() {
        // Equal drags move it less once the ring is stretched over the bulb
        val early = BlossomButtPlugDrag.applyDrag(0.05f, 0.1f) - 0.05f
        val late = BlossomButtPlugDrag.applyDrag(0.80f, 0.1f) - 0.80f
        assertTrue("drag out must withdraw ($early)", early > 0f)
        assertTrue("resistance must grow near the bulb ($late < $early)", late < early * 0.8f)
        assertEquals(1f, BlossomButtPlugDrag.applyDrag(0.95f, 5f), 0f)
        assertEquals(0f, BlossomButtPlugDrag.applyDrag(0.20f, -5f), 0f)

        // Released, the sphincter draws it back in within a second and a half
        var w = 1f
        var t = 0f
        while (t < 1.5f) { w = BlossomButtPlugDrag.settle(w, 0.016f); t += 0.016f }
        assertEquals(0f, w, 1e-4f)

        val still = BlossomButtPlugDrag.stimulusLevel(0.1f, 0f)
        val stretched = BlossomButtPlugDrag.stimulusLevel(0.9f, 0f)
        val moving = BlossomButtPlugDrag.stimulusLevel(0.1f, 2f)
        assertTrue("stretch must stimulate more ($stretched > $still)", stretched > still + 0.2f)
        assertTrue("movement must stimulate more ($moving > $still)", moving > still + 0.1f)
        assertTrue(stretched <= 1f && moving <= 1f && still >= 0.2f)
    }
}
