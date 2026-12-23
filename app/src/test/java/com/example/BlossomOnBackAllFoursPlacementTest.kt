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
 * Beta Lab "All-fours pelvis on back" ([OnBackTilt.allFoursPlacement]): on her back her pelvis is the all-fours one
 * (the vulva, perineum, anus, cleft and canal, [AllFoursPelvis] with her legs open), tipped back down about her hips by
 * the arch she has on all fours ([AllFoursPelvis.ARCH_OUT]) and kept over her pelvis only
 * ([AllFoursPelvis.onBackKeep]): her arms, waist, thighs and back lie as they do without the switch. The shader runs
 * its all-fours pelvis warp on her back for this; everything placed on the skin or in the canal on the CPU follows the
 * same placement.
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

    /** Where all fours puts a rest point (legs open), tipped back down by the arch. */
    private fun tipped(x: Float, y: Float, z: Float): FloatArray {
        val q = AllFoursPelvis.surface(x, y, z, 0f, 0f)
        return floatArrayOf(q[0], AllFoursPelvis.archOutY(q[1], q[2]), AllFoursPelvis.archOutZ(q[1], q[2]))
    }

    @Test
    fun herPelvisIsTheAllFoursOneTippedBackDownAndTheRestOfHerStaysPut() {
        // Over her pelvis the skin is where all fours puts it with her legs open, tipped back down about her hips.
        val pelvis = listOf(
            floatArrayOf(0f, 0.04f, 0.12f), floatArrayOf(0.2f, -0.3f, 0.05f), floatArrayOf(0f, -0.72f, 0.02f),
            floatArrayOf(-0.45f, 0.5f, 0.2f), floatArrayOf(0.45f, -0.4f, -0.5f)
        )
        for (p in pelvis) {
            assertEquals(1f, AllFoursPelvis.onBackKeep(p[0], p[1], p[2]), 0f)
            assertArrayEquals(tipped(p[0], p[1], p[2]), OnBackTilt.surface(on, p[0], p[1], p[2]), 1e-5f)
            assertArrayEquals(tipped(p[0], p[1], p[2]), OnBackTilt.surface(both, p[0], p[1], p[2]), 1e-5f)
            assertArrayEquals(OnBackTilt.surface(p[0], p[1], p[2]), OnBackTilt.surface(exam, p[0], p[1], p[2]), 0f)
            assertArrayEquals(p, OnBackTilt.surface(off, p[0], p[1], p[2]), 0f)
        }
        // Her arm at her side, her waist, the outside of her hip, her inner thigh and her thigh toward the knee stay
        // exactly where they lie without the switch (the all-fours shape alone moved them by 2 to 5 cm: wider arms, a
        // pinched waist, ridges down her inner thighs).
        val still = listOf(
            floatArrayOf(2.0f, 0.2f, -0.6f), floatArrayOf(0.9f, 2.2f, 0.1f), floatArrayOf(1.6f, -0.3f, -0.3f),
            floatArrayOf(1.2f, -2.6f, 0.9f), floatArrayOf(-2.1f, -1.0f, -0.7f), floatArrayOf(1.15f, -1.2f, 0.3f)
        )
        for (p in still) assertArrayEquals(p, OnBackTilt.surface(on, p[0], p[1], p[2]), 0f)
        // Where her buttocks rest on the table they keep almost all of their rest shape.
        val seat = floatArrayOf(0.5f, -0.2f, -1.12f)
        val moved = OnBackTilt.surface(on, seat[0], seat[1], seat[2])
        val d = sqrt((moved[0]-seat[0])*(moved[0]-seat[0]) + (moved[1]-seat[1])*(moved[1]-seat[1]) +
            (moved[2]-seat[2])*(moved[2]-seat[2]))
        assertTrue("buttock on the table moved $d", d < 0.05f)
        // The tip is the arch: well under a right angle, about the leg rig's hip pivot.
        assertTrue(AllFoursPelvis.ARCH_OUT in 0.1f..0.4f)
    }

    @Test
    fun thePelvisNeverFoldsTheSkinWhereItMeetsTheRestOfHer() {
        // Across the band where her pelvis hands over to the rest of her body, no triangle turns inside out: each
        // placed triangle faces the way its rest and all-fours selves, blended by the same share, face.
        val scene = VulvaAnatomySceneMesh()
        scene.update(on, includeLithotomyBody = true)
        var band = 0
        for (mesh in listOf(scene.blossomBodyMesh, scene.blossomVulvaPatchMesh)) {
            val d = mesh.vertexData
            val n = mesh.vertexCount
            val rest = FloatArray(n * 3)
            val tip = FloatArray(n * 3)
            val put = FloatArray(n * 3)
            val keep = FloatArray(n)
            for (i in 0 until n) {
                val x = d[i * st]; val y = d[i * st + 1]; val z = d[i * st + 2]
                rest[i*3] = x; rest[i*3+1] = y; rest[i*3+2] = z
                val t = tipped(x, y, z)
                val p = OnBackTilt.surface(on, x, y, z)
                for (k in 0 until 3) { tip[i*3+k] = t[k]; put[i*3+k] = p[k] }
                keep[i] = AllFoursPelvis.onBackKeep(x, y, z)
            }
            fun normal(v: FloatArray, a: Int, b: Int, c: Int): FloatArray {
                val ux = v[b*3]-v[a*3]; val uy = v[b*3+1]-v[a*3+1]; val uz = v[b*3+2]-v[a*3+2]
                val wx = v[c*3]-v[a*3]; val wy = v[c*3+1]-v[a*3+1]; val wz = v[c*3+2]-v[a*3+2]
                return floatArrayOf(uy*wz-uz*wy, uz*wx-ux*wz, ux*wy-uy*wx)
            }
            fun unit(v: FloatArray): FloatArray {
                val l = sqrt(v[0]*v[0]+v[1]*v[1]+v[2]*v[2]).coerceAtLeast(1e-12f)
                return floatArrayOf(v[0]/l, v[1]/l, v[2]/l)
            }
            val ints = mesh.intIndexBuffer
            fun index(j: Int) = if (mesh.usesIntIndices) ints!!.get(j) else mesh.indexBuffer.get(j).toInt() and 0xFFFF
            var t = 0
            while (t + 2 < mesh.indexCount) {
                val a = index(t); val b = index(t + 1); val c = index(t + 2)
                t += 3
                val w = (keep[a] + keep[b] + keep[c]) / 3f
                if (w <= 0.001f || w >= 0.999f) continue
                band++
                val nr = unit(normal(rest, a, b, c))
                val nt = unit(normal(tip, a, b, c))
                val expect = floatArrayOf(nr[0] + w*(nt[0]-nr[0]), nr[1] + w*(nt[1]-nr[1]), nr[2] + w*(nt[2]-nr[2]))
                val np = normal(put, a, b, c)
                val dot = np[0]*expect[0] + np[1]*expect[1] + np[2]*expect[2]
                assertTrue("triangle at rest (${rest[a*3]}, ${rest[a*3+1]}, ${rest[a*3+2]}) folds over", dot >= 0f)
            }
        }
        assertTrue("the band was checked: $band triangles", band > 500)
    }

    /** Column [axis] of the placement's Jacobian at (x, y, z), by central differences. */
    private fun diff(x: Float, y: Float, z: Float, h: Float, axis: Int): FloatArray {
        val a = OnBackTilt.surface(on, x + if (axis == 0) h else 0f, y + if (axis == 1) h else 0f, z + if (axis == 2) h else 0f)
        val b = OnBackTilt.surface(on, x - if (axis == 0) h else 0f, y - if (axis == 1) h else 0f, z - if (axis == 2) h else 0f)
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
        assertTrue("toward her feet: ${ny / len}", ny / len < -0.4f)
        assertTrue("and up toward the foot of the table: ${nz / len}", nz / len > 0.4f)
        val aboveLevel = Math.toDegrees(atan2((nz / len).toDouble(), (-ny / len).toDouble()))
        assertTrue("faces her feet between 35 and 65 degrees above level: $aboveLevel", aboveLevel in 35.0..65.0)

        // The canal: toward her head and down toward the table, the all-fours mount tipped back down by the arch.
        val cy = AllFoursPelvis.archOutDirY(BlossomBodyBuilder.ALL_FOURS_FWD_Y, BlossomBodyBuilder.ALL_FOURS_FWD_Z)
        val cz = AllFoursPelvis.archOutDirZ(BlossomBodyBuilder.ALL_FOURS_FWD_Y, BlossomBodyBuilder.ALL_FOURS_FWD_Z)
        val below = Math.toDegrees(atan2(-cz.toDouble(), cy.toDouble()))
        assertTrue("canal toward her head: $cy", cy > 0.8f)
        assertTrue("canal 20 to 40 degrees below level, toward the table: $below", below in 20.0..40.0)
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
    fun whatSitsInTheCanalSitsWhereItDoesOnAllFoursTippedBackByTheArch() {
        // The canal hangs on the same rigid mount as on all fours, tipped back down with her pelvis by the arch: the
        // speculum and the vibrator land exactly where they do there, tipped (to within the small difference in her
        // rest skin between the two poses), and every item points along the tipped canal. (The dildo and the penis
        // are not given the all-fours half turn on her back, so their grip sits on the other side of the axis.)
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
            assertEquals("item $k axis y",
                AllFoursPelvis.archOutDirY(BlossomBodyBuilder.ALL_FOURS_FWD_Y, BlossomBodyBuilder.ALL_FOURS_FWD_Z), a.axisY, 1e-4f)
            assertEquals("item $k axis z",
                AllFoursPelvis.archOutDirZ(BlossomBodyBuilder.ALL_FOURS_FWD_Y, BlossomBodyBuilder.ALL_FOURS_FWD_Z), a.axisZ, 1e-4f)
            val by = AllFoursPelvis.archOutY(b.gripY, b.gripZ)
            val bz = AllFoursPelvis.archOutZ(b.gripY, b.gripZ)
            val dist = sqrt((a.gripX - b.gripX) * (a.gripX - b.gripX) + (a.gripY - by) * (a.gripY - by) +
                (a.gripZ - bz) * (a.gripZ - bz))
            assertTrue("item $k grip ${"%.4f".format(dist)} from where it is on all fours, tipped", dist < if (k < 2) 0.003f else 0.06f)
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
        // On all fours the all-fours pelvis; on her back the placement (the same pelvis, tipped back down).
        fun place(x: Float, y: Float, z: Float) = if (s.allFoursMode) AllFoursPelvis.surface(x, y, z) else OnBackTilt.surface(s, x, y, z)
        val t = place(0f, ry, scene.sampleBodySurfaceZForTest(0f, ry, s))
        var worst = 0f
        for (mesh in listOf(scene.blossomBodyMesh, scene.blossomVulvaPatchMesh)) {
            val d = mesh.vertexData
            for (v in 0 until mesh.vertexCount) {
                val q = place(d[v * st], d[v * st + 1], d[v * st + 2])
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
        val seat = OnBackTilt.surface(on, 0f, plugOff.cy, plugOff.cz)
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
        val o = OnBackTilt.surface(on, 0f, VulvaAnatomySceneMesh.URETHRA_Y, zRest)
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
        assertArrayEquals(OnBackTilt.surface(on, 0f, -0.21f, -0.10f),
            VulvaAnatomySceneMesh.computeLandmark3D("ext_introitus", on), 1e-6f)
    }

    @Test
    fun touchesFindTheVulvaWhereItIsPlaced() {
        val cam = VulvaCamera3D(yawDeg = 0f, pitchDeg = -50f, zoom = 1.0f, targetY = -1.0f, targetZ = -0.1f)
        val projector = BlossomCameraProjector(cam, aspect = 0.6f)
        val frame = BlossomTouchHitResolver.buildProjectedVulvaFrame(projector, on)
        assertNotNull(frame)
        val center = projector.projectUnclamped(OnBackTilt.surface(on, 0f, 0.04f, 0.12f))!!
        assertEquals(center.x, frame!!.center.x, 1e-5f)
        assertEquals(center.y, frame.center.y, 1e-5f)
        // From her feet the clitoris is above the opening on the screen, as on an exam table.
        val hood = projector.projectUnclamped(VulvaAnatomySceneMesh.computeLandmark3D("ext_hood", on))!!
        val introitus = projector.projectUnclamped(VulvaAnatomySceneMesh.computeLandmark3D("ext_introitus", on))!!
        assertTrue("hood above the opening on screen: ${hood.y} < ${introitus.y}", hood.y < introitus.y)
    }
}
