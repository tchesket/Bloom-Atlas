package com.example

import com.example.ui.components.BlossomCanalToyBuilder
import com.example.ui.components.BlossomSpeculumBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.OnBackTilt
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Beta Lab "On-back exam angle" ([OnBackTilt]): on her back the vulva, perineum and canal turn toward her feet. The
 * shader turns the skin and the canal; everything placed on the skin or in the canal on the CPU follows the same turn.
 */
class BlossomOnBackExamAngleTest {

    private val off = VulvaDeformationState(vulvaRealism = VulvaRealism.DEFAULT)
    private val on = off.copy(vulvaRealism = VulvaRealism.DEFAULT.copy(onBackExamAngle = true))
    private val st = DynamicGlMesh.FLOATS_PER_VERTEX

    private fun copyOf(mesh: DynamicGlMesh) = mesh.vertexData.copyOf(mesh.vertexCount * st)

    @Test
    fun itIsOffByDefaultAndOnlyActsOnHerBack() {
        assertFalse(VulvaRealism.DEFAULT.onBackExamAngle)
        assertFalse(OnBackTilt.active(off))
        assertTrue(OnBackTilt.active(on))
        assertFalse("all fours keeps its own pelvis", OnBackTilt.active(on.copy(allFoursMode = true)))
    }

    @Test
    fun theTurnIsWholeOverTheVulvaAndOpeningAndNoneAtTheMonsThighsAndTable() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(on, includeLithotomyBody = true)
        // The whole vulva and the vaginal opening turn by the full angle, so the canal (turned rigidly) meets them.
        var y = VulvaAnatomySceneMesh.CANAL_OPENING_Y - 0.16f
        while (y <= 0.18f) {
            for (x in floatArrayOf(0f, 0.12f, 0.22f)) {
                val z = scene.sampleBodySurfaceZForTest(x, y, on)
                assertEquals("full turn at ($x, $y)", 1f, OnBackTilt.weight(x, y, z), 1e-6f)
            }
            y += 0.02f
        }
        assertEquals("the mons stays", 0f, OnBackTilt.weight(0f, 0.72f, 0.28f), 0f)
        assertEquals("the thighs stay", 0f, OnBackTilt.weight(1.0f, -0.2f, 0f), 0f)
        assertEquals("what lies on the table stays", 0f, OnBackTilt.weight(0f, -0.6f, -1.05f), 0f)
        assertEquals("far behind, the buttocks stay", 0f, OnBackTilt.weight(0f, -1.6f, -0.3f), 0f)
    }

    @Test
    fun theCanalRunsUpTowardHerBackAndTheVulvaFacesHerFeet() {
        val inv = 1f / sqrt(1f + VulvaAnatomySceneMesh.CANAL_UP_TILT * VulvaAnatomySceneMesh.CANAL_UP_TILT)
        val dy = VulvaAnatomySceneMesh.CANAL_UP_TILT * inv
        val dz = -inv
        // About 42 degrees from straight down, toward her head: into her, up toward the sacrum.
        assertEquals(0.743f, OnBackTilt.turnDirY(dy, dz), 0.005f)
        assertEquals(-0.669f, OnBackTilt.turnDirZ(dy, dz), 0.005f)
        // The vestibule, facing the ceiling at rest, faces her feet about 50 degrees above level.
        val ny = OnBackTilt.turnDirY(0f, 1f)
        val nz = OnBackTilt.turnDirZ(0f, 1f)
        assertTrue("toward her feet: $ny", ny < -0.6f)
        assertEquals(50.0, Math.toDegrees(atan2(nz.toDouble(), -ny.toDouble())), 0.5)
        // And the vulva sits lower: the opening drops by more than 1.5 cm.
        val zOpen = VulvaAnatomySceneMesh().let {
            it.update(on, includeLithotomyBody = true)
            it.sampleBodySurfaceZForTest(0f, VulvaAnatomySceneMesh.CANAL_OPENING_Y, on)
        }
        val turned = OnBackTilt.surface(0f, VulvaAnatomySceneMesh.CANAL_OPENING_Y, zOpen)
        assertTrue("lower: ${turned[2]} < ${zOpen - 0.15f}", turned[2] < zOpen - 0.15f)
    }

    @Test
    fun theSkinTurnFoldsNothing() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(on, includeLithotomyBody = true)
        val h = 0.002f
        for (mesh in listOf(scene.blossomBodyMesh, scene.blossomVulvaPatchMesh, scene.glansMesh, scene.labiaHoodArchMesh)) {
            val d = mesh.vertexData
            var minDet = Float.MAX_VALUE
            for (v in 0 until mesh.vertexCount) {
                val x = d[v * st]; val y = d[v * st + 1]; val z = d[v * st + 2]
                if (OnBackTilt.weight(x, y, z) <= 0f && OnBackTilt.weight(x, y - h, z) <= 0f &&
                    OnBackTilt.weight(x, y, z - h) <= 0f && OnBackTilt.weight(abs(x) - h, y, z) <= 0f
                ) continue
                val px = diff(x, y, z, h, 0); val py = diff(x, y, z, h, 1); val pz = diff(x, y, z, h, 2)
                val det = px[0] * (py[1] * pz[2] - py[2] * pz[1]) - py[0] * (px[1] * pz[2] - px[2] * pz[1]) +
                    pz[0] * (px[1] * py[2] - px[2] * py[1])
                if (det < minDet) minDet = det
            }
            assertTrue("no fold or pinch in the turned skin: $minDet", minDet > 0.3f)
        }
    }

    @Test
    fun theTurnedPerineumNeverOverhangsTheAnus() {
        // Seen from her feet nothing may hang over what lies below it: down the midline, from the back of the opening
        // past the anus, the turned profile only moves toward her feet or straight down (40 degrees leaves 0.06 mm of
        // slack here; 50 would undercut the perineum by half a millimetre).
        val scene = VulvaAnatomySceneMesh()
        scene.update(on, includeLithotomyBody = true)
        val mesh = scene.blossomVulvaPatchMesh
        val d = mesh.vertexData
        val bins = 22
        val top = arrayOfNulls<FloatArray>(bins)
        for (v in 0 until mesh.vertexCount) {
            val x = d[v * st]; val y = d[v * st + 1]; val z = d[v * st + 2]
            if (abs(x) > 0.02f || y > -0.40f || y <= -0.95f) continue
            val b = ((-0.40f - y) / 0.025f).toInt().coerceIn(0, bins - 1)
            val t = top[b]
            if (t == null || z > t[2]) top[b] = floatArrayOf(x, y, z)
        }
        var prevY = Float.NaN
        var seen = 0
        for (p in top) {
            if (p == null) continue
            val q = OnBackTilt.surface(p[0], p[1], p[2])
            if (!prevY.isNaN()) assertTrue("overhang at rest y ${p[1]}: ${q[1]} > $prevY", q[1] <= prevY + 0.003f)
            prevY = q[1]
            seen++
        }
        assertTrue("sampled the midline: $seen", seen > 15)
    }

    /** Column [axis] of the turn's Jacobian at (x, y, z), by central differences. */
    private fun diff(x: Float, y: Float, z: Float, h: Float, axis: Int): FloatArray {
        val a = OnBackTilt.surface(x + if (axis == 0) h else 0f, y + if (axis == 1) h else 0f, z + if (axis == 2) h else 0f)
        val b = OnBackTilt.surface(x - if (axis == 0) h else 0f, y - if (axis == 1) h else 0f, z - if (axis == 2) h else 0f)
        return floatArrayOf((a[0] - b[0]) / (2f * h), (a[1] - b[1]) / (2f * h), (a[2] - b[2]) / (2f * h))
    }

    @Test
    fun theMeshesStayInTheirRestShapeForTheShaderToTurn() {
        val shown = off.copy(vulvaRealism = off.vulvaRealism.copy(vaginalCanal = true))
        val a = VulvaAnatomySceneMesh()
        a.update(shown, includeLithotomyBody = true)
        val b = VulvaAnatomySceneMesh()
        b.update(shown.copy(vulvaRealism = shown.vulvaRealism.copy(onBackExamAngle = true)), includeLithotomyBody = true)
        assertArrayEquals(copyOf(a.blossomVulvaPatchMesh), copyOf(b.blossomVulvaPatchMesh), 0f)
        assertArrayEquals(copyOf(a.labiaHoodArchMesh), copyOf(b.labiaHoodArchMesh), 0f)
        assertArrayEquals(copyOf(a.glansMesh), copyOf(b.glansMesh), 0f)
        assertArrayEquals(copyOf(a.vaginalCanalMesh), copyOf(b.vaginalCanalMesh), 0f)
        assertArrayEquals(copyOf(a.blossomBodyMesh), copyOf(b.blossomBodyMesh), 0f)
    }

    private fun turnedAnchor(a: BlossomSpeculumBuilder.SpeculumAnchor) = floatArrayOf(
        a.gripX, OnBackTilt.turnY(a.gripY, a.gripZ), OnBackTilt.turnZ(a.gripY, a.gripZ),
        a.axisX, OnBackTilt.turnDirY(a.axisY, a.axisZ), OnBackTilt.turnDirZ(a.axisY, a.axisZ)
    )

    private fun anchorOf(a: BlossomSpeculumBuilder.SpeculumAnchor) =
        floatArrayOf(a.gripX, a.gripY, a.gripZ, a.axisX, a.axisY, a.axisZ)

    @Test
    fun whatSitsInTheCanalTurnsRigidlyWithIt() {
        val scene = VulvaAnatomySceneMesh()
        val spec = off.copy(showSpeculum = true, speculumInsert = 0.6f)
        scene.update(spec, includeLithotomyBody = true)
        val specOff = BlossomSpeculumBuilder.publishedAnchor!!
        scene.update(spec.copy(vulvaRealism = on.vulvaRealism), includeLithotomyBody = true)
        assertArrayEquals(turnedAnchor(specOff), anchorOf(BlossomSpeculumBuilder.publishedAnchor!!), 2e-4f)

        for (toy in intArrayOf(BlossomCanalToyBuilder.VIBRATOR, BlossomCanalToyBuilder.DILDO, BlossomCanalToyBuilder.PENIS)) {
            val s = off.copy(canalToy = toy, canalToyInsert = 0.5f)
            scene.update(s, includeLithotomyBody = true)
            val toyOff = BlossomCanalToyBuilder.publishedAnchor!!
            scene.update(s.copy(vulvaRealism = on.vulvaRealism), includeLithotomyBody = true)
            assertArrayEquals("toy $toy", turnedAnchor(toyOff), anchorOf(BlossomCanalToyBuilder.publishedAnchor!!), 2e-4f)
        }
    }

    @Test
    fun thePlugUrineAndLandmarksFollowTheTurnedSkin() {
        val scene = VulvaAnatomySceneMesh()
        // The plug sits in the turned anus, along the turned surface.
        val plugOff = scene.computeButtPlugAnchor(off.copy(showButtPlug = true), includeLithotomy = true)
        val plugOn = scene.computeButtPlugAnchor(on.copy(showButtPlug = true), includeLithotomy = true)
        val seat = OnBackTilt.surface(0f, plugOff.cy, plugOff.cz)
        assertEquals(seat[1], plugOn.cy, 1e-5f)
        assertEquals(seat[2], plugOn.cz, 1e-5f)
        assertEquals(1f, sqrt(plugOn.ny * plugOn.ny + plugOn.nz * plugOn.nz), 1e-4f)
        // The turn fades out over the perineum, so the skin round the anus turns less than the vulva and faces up
        // more: the plug still points out of her, toward the ceiling and her feet, never into the table.
        assertTrue("out of her body: (${plugOn.ny}, ${plugOn.nz})", plugOn.ny < 0f && plugOn.nz > 0.5f)

        // The stream leaves the turned urethral opening and still lands on the mattress.
        val pee = on.copy(urineFlow = 1f, urinePhase = 1.3f, urinePuddle = 0.5f)
        scene.update(pee, includeLithotomyBody = true)
        val d = scene.blossomUrineMeshes.single().vertexData
        val cols = 9
        val rows = 56
        fun ring(r: Int, k: Int) = (0 until cols).sumOf { d[(r * cols + it) * st + k].toDouble() }.toFloat() / cols
        val zRest = scene.sampleBodySurfaceZForTest(0f, VulvaAnatomySceneMesh.URETHRA_Y, pee) + 0.004f
        val o = OnBackTilt.surface(0f, VulvaAnatomySceneMesh.URETHRA_Y, zRest)
        assertEquals(o[1], ring(0, 1), 0.03f)
        assertEquals(o[2], ring(0, 2), 0.03f)
        for (r in 1 until rows) assertTrue("ring $r falls", ring(r, 2) < ring(r - 1, 2) + 0.02f || r < rows / 3)
        // Switching it off again while she pees moves the stream back to the shipped opening.
        scene.update(pee.copy(vulvaRealism = off.vulvaRealism), includeLithotomyBody = true)
        val back = scene.blossomUrineMeshes.single().vertexData
        assertEquals(VulvaAnatomySceneMesh.URETHRA_Y, (0 until cols).sumOf { back[it * st + 1].toDouble() }.toFloat() / cols, 0.03f)

        // Labels follow the skin.
        val introitus = VulvaAnatomySceneMesh.computeLandmark3D("ext_introitus", on)
        assertArrayEquals(OnBackTilt.surface(0f, -0.21f, -0.10f), introitus, 1e-6f)
        assertArrayEquals(floatArrayOf(0f, 0.72f, 0.28f), VulvaAnatomySceneMesh.computeLandmark3D("ext_mons", on), 0f)
    }
}
