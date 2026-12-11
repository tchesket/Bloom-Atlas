package com.example

import com.example.ui.components.MakeHumanHeadAssets
import com.example.ui.components.sphereFitCentre
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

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
}
