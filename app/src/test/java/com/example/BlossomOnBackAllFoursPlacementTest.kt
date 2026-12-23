package com.example

import com.example.ui.components.AllFoursPelvis
import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomCameraProjector
import com.example.ui.components.BlossomCanalToyBuilder
import com.example.ui.components.BlossomSpeculumBuilder
import com.example.ui.components.BlossomTouchHitResolver
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.OnBackTilt
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaCamera3D
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Beta Lab "All-fours placement on back" ([OnBackTilt.allFoursPlacement]): on her back the vulva, perineum and canal
 * sit where the all-fours pose puts them ([AllFoursPelvis], legs open). The shader runs its all-fours pelvis warp on
 * her back; everything placed on the skin or in the canal on the CPU follows the same placement.
 */
class BlossomOnBackAllFoursPlacementTest {

    private val off = VulvaDeformationState(vulvaRealism = VulvaRealism.DEFAULT)
    private val on = off.copy(vulvaRealism = VulvaRealism.DEFAULT.copy(onBackAllFoursPlacement = true))
    private val exam = off.copy(vulvaRealism = VulvaRealism.DEFAULT.copy(onBackExamAngle = true))
    private val both = off.copy(
        vulvaRealism = VulvaRealism.DEFAULT.copy(onBackExamAngle = true, onBackAllFoursPlacement = true)
    )
    private val st = DynamicGlMesh.FLOATS_PER_VERTEX

    private fun copyOf(mesh: DynamicGlMesh) = mesh.vertexData.copyOf(mesh.vertexCount * st)

    @Test
    fun itIsOffByDefaultOnlyActsOnHerBackAndWinsOverTheExamAngle() {
        assertFalse(VulvaRealism.DEFAULT.onBackAllFoursPlacement)
        assertTrue(VulvaRealism.ALL.onBackAllFoursPlacement)
        assertFalse(OnBackTilt.allFoursPlacement(off))
        assertTrue(OnBackTilt.allFoursPlacement(on))
        assertTrue(OnBackTilt.active(on))
        assertFalse("all fours keeps its own pelvis", OnBackTilt.allFoursPlacement(on.copy(allFoursMode = true)))
        assertFalse(OnBackTilt.active(on.copy(allFoursMode = true)))
        assertEquals(0, OnBackTilt.mode(off))
        assertEquals(1, OnBackTilt.mode(exam))
        assertEquals(2, OnBackTilt.mode(on))
        // With both on, the placement wins and the exam turn stands aside.
        assertEquals(2, OnBackTilt.mode(both))
        assertFalse(OnBackTilt.examAngle(both))
        assertTrue(OnBackTilt.examAngle(exam))
    }

    @Test
    fun theSkinMovesExactlyAsOnAllFoursWithHerLegsOpen() {
        val points = listOf(
            floatArrayOf(0f, 0.04f, 0.12f), floatArrayOf(0.2f, -0.3f, 0.05f), floatArrayOf(0f, -0.72f, 0.02f),
            floatArrayOf(-0.6f, 0.5f, 0.2f), floatArrayOf(0f, 0.72f, 0.28f), floatArrayOf(0.9f, -0.4f, -0.5f)
        )
        for (p in points) {
            val placed = AllFoursPelvis.surface(p[0], p[1], p[2], 0f, 0f)
            assertArrayEquals(placed, OnBackTilt.surface(on, p[0], p[1], p[2]), 0f)
            assertArrayEquals(placed, OnBackTilt.surface(both, p[0], p[1], p[2]), 0f)
            assertArrayEquals(OnBackTilt.surface(p[0], p[1], p[2]), OnBackTilt.surface(exam, p[0], p[1], p[2]), 0f)
            assertArrayEquals(p, OnBackTilt.surface(off, p[0], p[1], p[2]), 0f)
        }
    }

    /** Column [axis] of the placement's Jacobian at (x, y, z), by central differences. */
    private fun diff(x: Float, y: Float, z: Float, h: Float, axis: Int): FloatArray {
        val a = AllFoursPelvis.surface(x + if (axis == 0) h else 0f, y + if (axis == 1) h else 0f, z + if (axis == 2) h else 0f)
        val b = AllFoursPelvis.surface(x - if (axis == 0) h else 0f, y - if (axis == 1) h else 0f, z - if (axis == 2) h else 0f)
        return floatArrayOf((a[0] - b[0]) / (2f * h), (a[1] - b[1]) / (2f * h), (a[2] - b[2]) / (2f * h))
    }

    @Test
    fun theVulvaFacesHerFeetAndTheCanalRunsTowardHerHead() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(on, includeLithotomyBody = true)
        // The vestibule faces the ceiling at rest; placed, the skin there faces her feet and still a little up.
        val y = VulvaAnatomySceneMesh.CANAL_OPENING_Y + 0.08f
        val z = scene.sampleBodySurfaceZForTest(0f, y, on)
        val ex = diff(0f, y, z, 0.004f, 0)
        val ey = diff(0f, y, z, 0.004f, 1)
        val nx = ex[1] * ey[2] - ex[2] * ey[1]
        val ny = ex[2] * ey[0] - ex[0] * ey[2]
        val nz = ex[0] * ey[1] - ex[1] * ey[0]
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        assertTrue("toward her feet: ${ny / len}", ny / len < -0.6f)
        assertTrue("still a little up: ${nz / len}", nz / len > 0.2f)
        val aboveLevel = Math.toDegrees(atan2((nz / len).toDouble(), (-ny / len).toDouble()))
        assertTrue("faces her feet between 20 and 50 degrees above level: $aboveLevel", aboveLevel in 20.0..50.0)

        // The canal: toward her head, a little toward the table (the all-fours mount, as seen on her back).
        assertTrue(BlossomBodyBuilder.ALL_FOURS_FWD_Y > 0.9f)
        assertTrue(BlossomBodyBuilder.ALL_FOURS_FWD_Z in -0.4f..0f)
        // And the vulva sits lower and nearer her feet, close above the anus, as it does on all fours.
        val opening = OnBackTilt.surface(on, 0f, VulvaAnatomySceneMesh.CANAL_OPENING_Y,
            scene.sampleBodySurfaceZForTest(0f, VulvaAnatomySceneMesh.CANAL_OPENING_Y, on))
        assertTrue("nearer her feet: ${opening[1]}", opening[1] < VulvaAnatomySceneMesh.CANAL_OPENING_Y - 0.5f)
    }

    @Test
    fun theMeshesStayInTheirRestShapeForTheShaderToPlace() {
        val shown = off.copy(vulvaRealism = off.vulvaRealism.copy(vaginalCanal = true))
        val a = VulvaAnatomySceneMesh()
        a.update(shown, includeLithotomyBody = true)
        val b = VulvaAnatomySceneMesh()
        b.update(shown.copy(vulvaRealism = shown.vulvaRealism.copy(onBackAllFoursPlacement = true)), includeLithotomyBody = true)
        assertArrayEquals(copyOf(a.blossomVulvaPatchMesh), copyOf(b.blossomVulvaPatchMesh), 0f)
        assertArrayEquals(copyOf(a.labiaHoodArchMesh), copyOf(b.labiaHoodArchMesh), 0f)
        assertArrayEquals(copyOf(a.glansMesh), copyOf(b.glansMesh), 0f)
        assertArrayEquals(copyOf(a.blossomBodyMesh), copyOf(b.blossomBodyMesh), 0f)
        // The canal is built along the all-fours axis, so the rigid all-fours turn lays it toward her head.
        assertFalse(copyOf(a.vaginalCanalMesh).contentEquals(copyOf(b.vaginalCanalMesh)))
    }

    @Test
    fun whatSitsInTheCanalSitsWhereItDoesOnAllFours() {
        // The canal hangs on the same rigid mount as on all fours: the speculum and the vibrator land exactly where
        // they do there (to within the small difference in her rest skin between the two poses), and every item
        // points toward her head and a little toward the table. (The dildo and the penis are not given the
        // all-fours half turn on her back, so their grip sits on the other side of the axis.)
        val onScene = VulvaAnatomySceneMesh()
        val afScene = VulvaAnatomySceneMesh()
        val af = off.copy(allFoursMode = true)
        fun anchors(scene: VulvaAnatomySceneMesh, s: VulvaDeformationState): List<BlossomSpeculumBuilder.SpeculumAnchor> {
            scene.update(s.copy(showSpeculum = true, speculumInsert = 0.6f), includeLithotomyBody = true)
            val list = mutableListOf(BlossomSpeculumBuilder.publishedAnchor!!)
            for (toy in intArrayOf(BlossomCanalToyBuilder.VIBRATOR, BlossomCanalToyBuilder.DILDO, BlossomCanalToyBuilder.PENIS)) {
                scene.update(s.copy(canalToy = toy, canalToyInsert = 0.5f), includeLithotomyBody = true)
                list.add(BlossomCanalToyBuilder.publishedAnchor!!)
            }
            return list
        }
        val placed = anchors(onScene, on)
        val allFours = anchors(afScene, af)
        for (k in placed.indices) {
            val a = placed[k]
            val b = allFours[k]
            assertEquals("item $k axis x", 0f, a.axisX, 1e-5f)
            assertEquals("item $k axis y", BlossomBodyBuilder.ALL_FOURS_FWD_Y, a.axisY, 1e-4f)
            assertEquals("item $k axis z", BlossomBodyBuilder.ALL_FOURS_FWD_Z, a.axisZ, 1e-4f)
            val dist = sqrt((a.gripX - b.gripX) * (a.gripX - b.gripX) + (a.gripY - b.gripY) * (a.gripY - b.gripY) +
                (a.gripZ - b.gripZ) * (a.gripZ - b.gripZ))
            assertTrue("item $k grip ${"%.4f".format(dist)} from where it is on all fours", dist < if (k < 2) 0.003f else 0.06f)
        }
    }

    /** The placed midline (y, z) from just behind the clitoris back past the anus, from the rest skin at x = 0. */
    private fun placedMidline(scene: VulvaAnatomySceneMesh, s: VulvaDeformationState): List<FloatArray> {
        val out = ArrayList<FloatArray>()
        var y = 0.30f
        while (y >= -1.0f) {
            val p = OnBackTilt.surface(s, 0f, y, scene.sampleBodySurfaceZForTest(0f, y, s))
            out.add(floatArrayOf(p[1], p[2]))
            y -= 0.01f
        }
        return out
    }

    @Test
    fun seenFromHerFeetNothingOnTheMidlineHangsOverTheVulvaPerineumOrAnus() {
        // From the foot of the table, level and from up to 40 degrees above, every point of the midline from the
        // clitoris back past the anus is in plain sight: no fold of the vulva or the perineum hangs over what lies
        // below it. (Below the perineum the skin turns to face her feet and the table, as it does on all fours.)
        val scene = VulvaAnatomySceneMesh()
        scene.update(on, includeLithotomyBody = true)
        val prof = placedMidline(scene, on)
        for (deg in intArrayOf(0, 20, 40)) {
            val vy = -kotlin.math.cos(Math.toRadians(deg.toDouble())).toFloat()
            val vz = kotlin.math.sin(Math.toRadians(deg.toDouble())).toFloat()
            for (i in prof.indices) {
                val p = prof[i]
                for (j in 0 until prof.size - 1) {
                    if (j == i || j == i - 1) continue
                    val a = prof[j]
                    val b = prof[j + 1]
                    val ey = b[0] - a[0]
                    val ez = b[1] - a[1]
                    val den = vy * ez - vz * ey
                    if (abs(den) < 1e-9f) continue
                    val qy = a[0] - p[0]
                    val qz = a[1] - p[1]
                    val t = (qy * ez - qz * ey) / den
                    val u = (qy * vz - qz * vy) / den
                    assertFalse(
                        "seen from $deg degrees, the midline at (${p[0]}, ${p[1]}) is hidden behind (${a[0]}, ${a[1]})",
                        t > 1e-4f && u in 0f..1f
                    )
                }
            }
        }
    }

    /** How far skin stands in front of the placed midline point at rest [ry], seen along [view], within [side]. */
    private fun inFront(scene: VulvaAnatomySceneMesh, s: VulvaDeformationState, ry: Float, view: FloatArray, side: Float): Float {
        val t = AllFoursPelvis.surface(0f, ry, scene.sampleBodySurfaceZForTest(0f, ry, s))
        var worst = 0f
        for (mesh in listOf(scene.blossomBodyMesh, scene.blossomVulvaPatchMesh)) {
            val d = mesh.vertexData
            for (v in 0 until mesh.vertexCount) {
                val q = AllFoursPelvis.surface(d[v * st], d[v * st + 1], d[v * st + 2])
                val dx = q[0] - t[0]
                val dy = q[1] - t[1]
                val dz = q[2] - t[2]
                val along = dx * view[0] + dy * view[1] + dz * view[2]
                if (along <= 0f) continue
                val r2 = dx * dx + dy * dy + dz * dz
                // The skin right round the point (its own dimple) is not in front of it.
                if (sqrt((r2 - along * along).coerceAtLeast(0f)) < side && sqrt(r2) > 0.12f && along > worst) worst = along
            }
        }
        return worst
    }

    @Test
    fun theButtocksStandNoFurtherInFrontOfTheAnusThanOnAllFours() {
        // Either side of the cleft the cheeks rise round the anus. Seen from her feet (level, and from 20 and 40
        // degrees above) they stand no further in front of it than they do on all fours, whose buttocks were shaped
        // against the old overhang; and straight down the midline nothing stands in front of it at all.
        val placed = VulvaAnatomySceneMesh()
        placed.update(on, includeLithotomyBody = true)
        val af = off.copy(allFoursMode = true)
        val allFours = VulvaAnatomySceneMesh()
        allFours.update(af, includeLithotomyBody = true)
        val views = listOf(floatArrayOf(0f, -1f, 0f), floatArrayOf(0f, -0.94f, 0.34f), floatArrayOf(0f, -0.766f, 0.643f))
        for (ry in floatArrayOf(-0.72f, -0.65f, -0.55f, -0.40f)) for (view in views) {
            assertEquals("midline in front of rest y $ry along ${view.toList()}", 0f, inFront(placed, on, ry, view, 0.03f), 0f)
            val cheeks = inFront(placed, on, ry, view, 0.08f)
            val cheeksAf = inFront(allFours, af, ry, view, 0.08f)
            assertTrue("cheeks at rest y $ry along ${view.toList()}: $cheeks vs $cheeksAf on all fours", cheeks <= cheeksAf + 0.01f)
        }
    }

    @Test
    fun thePlugUrineAndLandmarksFollowThePlacedSkin() {
        val scene = VulvaAnatomySceneMesh()
        // The plug sits in the placed anus, along the placed surface, pointing out of her toward her feet.
        val plugOff = scene.computeButtPlugAnchor(off.copy(showButtPlug = true), includeLithotomy = true)
        val plugOn = scene.computeButtPlugAnchor(on.copy(showButtPlug = true), includeLithotomy = true)
        val seat = AllFoursPelvis.surface(0f, plugOff.cy, plugOff.cz)
        assertEquals(seat[1], plugOn.cy, 1e-5f)
        assertEquals(seat[2], plugOn.cz, 1e-5f)
        assertEquals(1f, sqrt(plugOn.ny * plugOn.ny + plugOn.nz * plugOn.nz), 1e-4f)
        assertTrue("out of her body, toward her feet: (${plugOn.ny}, ${plugOn.nz})", plugOn.ny < -0.5f)

        // The stream leaves the placed urethral opening and still falls onto the mattress.
        val pee = on.copy(urineFlow = 1f, urinePhase = 1.3f, urinePuddle = 0.5f)
        scene.update(pee, includeLithotomyBody = true)
        val cols = 9
        val rows = 56
        fun ring(d: FloatArray, r: Int, k: Int) = (0 until cols).sumOf { d[(r * cols + it) * st + k].toDouble() }.toFloat() / cols
        val zRest = scene.sampleBodySurfaceZForTest(0f, VulvaAnatomySceneMesh.URETHRA_Y, pee) + 0.004f
        val o = AllFoursPelvis.surface(0f, VulvaAnatomySceneMesh.URETHRA_Y, zRest)
        val d = scene.blossomUrineMeshes.single().vertexData
        assertEquals(o[1], ring(d, 0, 1), 0.03f)
        assertEquals(o[2], ring(d, 0, 2), 0.03f)
        for (r in 1 until rows) assertTrue("ring $r falls", ring(d, r, 2) < ring(d, r - 1, 2) + 0.02f || r < rows / 3)
        // Switching from the exam angle to the placement while she pees moves the stream to the placed opening.
        val peeExam = pee.copy(vulvaRealism = exam.vulvaRealism)
        scene.update(peeExam, includeLithotomyBody = true)
        val oExam = OnBackTilt.surface(0f, VulvaAnatomySceneMesh.URETHRA_Y, zRest)
        assertEquals(oExam[1], ring(scene.blossomUrineMeshes.single().vertexData, 0, 1), 0.03f)
        scene.update(pee, includeLithotomyBody = true)
        assertEquals(o[1], ring(scene.blossomUrineMeshes.single().vertexData, 0, 1), 0.03f)

        // Labels follow the skin.
        assertArrayEquals(AllFoursPelvis.surface(0f, -0.21f, -0.10f),
            VulvaAnatomySceneMesh.computeLandmark3D("ext_introitus", on), 1e-6f)
    }

    @Test
    fun touchesFindTheVulvaWhereItIsPlaced() {
        val cam = VulvaCamera3D(yawDeg = 0f, pitchDeg = -50f, zoom = 1.0f, targetY = -1.0f, targetZ = -0.1f)
        val projector = BlossomCameraProjector(cam, aspect = 0.6f)
        val frame = BlossomTouchHitResolver.buildProjectedVulvaFrame(projector, on)
        assertNotNull(frame)
        val center = projector.projectUnclamped(AllFoursPelvis.surface(0f, 0.04f, 0.12f))!!
        assertEquals(center.x, frame!!.center.x, 1e-5f)
        assertEquals(center.y, frame.center.y, 1e-5f)
        // From her feet the clitoris is above the opening on the screen, as on an exam table.
        val hood = projector.projectUnclamped(VulvaAnatomySceneMesh.computeLandmark3D("ext_hood", on))!!
        val introitus = projector.projectUnclamped(VulvaAnatomySceneMesh.computeLandmark3D("ext_introitus", on))!!
        assertTrue("hood above the opening on screen: ${hood.y} < ${introitus.y}", hood.y < introitus.y)
    }
}
