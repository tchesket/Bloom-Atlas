package com.example

import com.example.ui.components.BlossomCanalToyBuilder
import com.example.ui.components.BlossomSpeculumBuilder
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class BlossomCanalToyTest {

    private val base = VulvaDeformationState(vulvaRealism = VulvaRealism.DEFAULT)
    private val st = DynamicGlMesh.FLOATS_PER_VERTEX
    private val vib = BlossomCanalToyBuilder.VIBRATOR
    private val tamp = BlossomCanalToyBuilder.TAMPON
    private val dildo = BlossomCanalToyBuilder.DILDO

    private fun toy(kind: Int, insert: Float, buzz: Float = 0f) =
        base.copy(canalToy = kind, canalToyInsert = insert, canalToyBuzz = buzz)

    private fun copyOf(mesh: DynamicGlMesh) = mesh.vertexData.copyOf(mesh.vertexCount * st)

    /** The canal frame as the scene sets it: centred on the mouth ring, axis running back and a little up. */
    private class Frame(val cx: Float, val cy: Float, val cz: Float) {
        val inv = 1f / sqrt(1f + VulvaAnatomySceneMesh.CANAL_UP_TILT * VulvaAnatomySceneMesh.CANAL_UP_TILT)
        val dy = VulvaAnatomySceneMesh.CANAL_UP_TILT * inv
        val dz = -inv
        fun a(y: Float, z: Float) = (y - cy) * dy + (z - cz) * dz
        fun v(y: Float, z: Float) = (y - cy) * (-dz) + (z - cz) * dy
    }

    private fun frameOf(scene: VulvaAnatomySceneMesh): Frame {
        val d = scene.vaginalCanalMesh.vertexData
        var x = 0f
        var z = 0f
        val n = VulvaAnatomySceneMesh.CANAL_SEGMENTS
        for (c in 0 until n) {
            val i = (VulvaAnatomySceneMesh.CANAL_COLS + c) * st
            x += d[i]; z += d[i + 2]
        }
        return Frame(x / n, VulvaAnatomySceneMesh.CANAL_OPENING_Y, z / n)
    }

    @Test
    fun noItemByDefaultAndAHiddenItemChangesNothing() {
        val session = BlossomViewportSessionState()
        assertEquals(BlossomCanalToyBuilder.NONE, session.canalToy)
        assertFalse(session.vibratorOn)
        assertFalse(session.showItemsMenu)
        assertEquals(BlossomCanalToyBuilder.NONE, VulvaDeformationState().canalToy)

        val scene = VulvaAnatomySceneMesh()
        scene.update(base, includeLithotomyBody = true)
        val patch = copyOf(scene.blossomVulvaPatchMesh)
        val canal = copyOf(scene.vaginalCanalMesh)
        // Leftover insertion and buzz values with no item change nothing.
        scene.update(base.copy(canalToyInsert = 0.7f, canalToyBuzz = 3f), includeLithotomyBody = true)
        assertTrue(scene.blossomCanalToyMeshes.isEmpty())
        assertNull(BlossomCanalToyBuilder.publishedAnchor)
        assertArrayEquals(patch, copyOf(scene.blossomVulvaPatchMesh), 0f)
        assertArrayEquals(canal, copyOf(scene.vaginalCanalMesh), 0f)

        // Adding and removing one leaves the vulva as it was.
        scene.update(toy(vib, 0.5f), includeLithotomyBody = true)
        assertEquals(1, scene.blossomCanalToyMeshes.size)
        assertNotNull(BlossomCanalToyBuilder.publishedAnchor)
        scene.update(base, includeLithotomyBody = true)
        assertTrue(scene.blossomCanalToyMeshes.isEmpty())
        assertNull(BlossomCanalToyBuilder.publishedAnchor)
        assertArrayEquals(patch, copyOf(scene.blossomVulvaPatchMesh), 0f)
    }

    @Test
    fun itemsShowTheCanalAndBuildFiniteMeshes() {
        val scene = VulvaAnatomySceneMesh()
        val off = VulvaRealism.DEFAULT.copy(vaginalCanal = false)
        for (kind in intArrayOf(vib, tamp, dildo)) {
            for (insert in floatArrayOf(0f, 0.5f, 1f)) {
                scene.update(toy(kind, insert).copy(vulvaRealism = off), includeLithotomyBody = true)
                assertTrue("kind $kind shows the canal", scene.vaginalCanalVisible)
                val mesh = scene.blossomCanalToyMeshes.single()
                assertTrue(mesh.indexCount > 0 && mesh.indexCount % 3 == 0)
                val d = mesh.vertexData
                for (k in 0 until mesh.vertexCount * st) assertTrue("kind $kind vertex data must be finite", d[k].isFinite())
            }
        }
        // The speculum takes the canal over: no item is built alongside it.
        scene.update(toy(vib, 0.5f).copy(showSpeculum = true, speculumInsert = 0.5f), includeLithotomyBody = true)
        assertTrue(scene.blossomCanalToyMeshes.isEmpty())
        assertEquals(1, scene.blossomSpeculumMeshes.size)
    }

    @Test
    fun theCanalWallClearsTheItem() {
        val scene = VulvaAnatomySceneMesh()
        val n = VulvaAnatomySceneMesh.CANAL_SEGMENTS
        for (kind in intArrayOf(vib, tamp, dildo)) {
            for (insert in floatArrayOf(0.2f, 0.6f, 1f)) {
                scene.update(toy(kind, insert), includeLithotomyBody = true)
                val f = frameOf(scene)
                val canal = scene.vaginalCanalMesh.vertexData
                val tip = BlossomCanalToyBuilder.tipDepth(kind, insert)
                val back = tip - BlossomCanalToyBuilder.length(kind)
                var worst = 1f
                var where = ""
                var checked = 0
                for (j in 1..VulvaAnatomySceneMesh.CANAL_TUBE_RINGS) {
                    val row = 1 + j
                    for (c in 0 until n) {
                        val i = (row * VulvaAnatomySceneMesh.CANAL_COLS + c) * st
                        val a = f.a(canal[i + 1], canal[i + 2])
                        if (a < 0.12f || a > tip - 0.03f || a < back + 0.03f) continue
                        val u = canal[i] - f.cx
                        val v = f.v(canal[i + 1], canal[i + 2])
                        val r = BlossomCanalToyBuilder.profileR(kind, tip - a)
                        val m = sqrt(u * u + v * v) - r
                        if (m < worst) { worst = m; where = "a=$a u=$u v=$v r=$r" }
                        checked++
                    }
                }
                assertTrue("wall points checked for kind $kind at $insert", checked > 30)
                assertTrue("kind $kind at $insert: the wall cuts ${-worst} into the item at $where", worst > -0.002f)
            }
        }
    }

    @Test
    fun theOpeningHoldsRoundTheItemAndClosesBehindTheTampon() {
        // Wherever the item passes through the opening, the opening is held at least as wide as the item there.
        for (kind in intArrayOf(vib, tamp, dildo)) {
            for (insert in floatArrayOf(0f, 0.3f, 0.6f)) {
                val here = BlossomCanalToyBuilder.profileR(kind, BlossomCanalToyBuilder.tipDepth(kind, insert))
                assertTrue("kind $kind at $insert", BlossomCanalToyBuilder.openingRadius(kind, insert) >= here)
            }
        }
        assertTrue(BlossomCanalToyBuilder.openingRadius(vib, 1f) >= BlossomCanalToyBuilder.VIB_R)
        assertEquals("fully in, the tampon leaves the opening shut", 0f, BlossomCanalToyBuilder.openingRadius(tamp, 1f), 0f)
        assertTrue(BlossomCanalToyBuilder.tipDepth(vib, 1f) < VulvaAnatomySceneMesh.CANAL_LENGTH_TOY - 0.05f)
        assertTrue(BlossomCanalToyBuilder.tipDepth(tamp, 1f) < VulvaAnatomySceneMesh.CANAL_LENGTH - 0.05f)
        assertTrue(BlossomCanalToyBuilder.tipDepth(dildo, 1f) < VulvaAnatomySceneMesh.CANAL_LENGTH_TOY - 0.05f)
        // They go in well past where the canal ends at rest.
        assertTrue(BlossomCanalToyBuilder.tipDepth(dildo, 1f) > VulvaAnatomySceneMesh.CANAL_LENGTH)
    }

    /** A ring's mean radius about its own centre (the root droops off the canal's axis). */
    private fun ringRadius(d: FloatArray, cols: Int, row: Int, f: Frame): Float {
        var cx = 0f
        var cv = 0f
        for (c in 0 until cols - 1) {
            val i = (row * cols + c) * st
            cx += d[i]; cv += f.v(d[i + 1], d[i + 2])
        }
        cx /= (cols - 1); cv /= (cols - 1)
        var sum = 0f
        for (c in 0 until cols - 1) {
            val i = (row * cols + c) * st
            val dx = d[i] - cx
            val v = f.v(d[i + 1], d[i + 2]) - cv
            sum += sqrt(dx * dx + v * v)
        }
        return sum / (cols - 1)
    }

    @Test
    fun thePenisIsTheDildoShapeInSkinAndThrobsAsItComes() {
        val penis = BlossomCanalToyBuilder.PENIS
        assertTrue(BlossomCanalToyBuilder.isToy(penis) && BlossomCanalToyBuilder.isPenisShaped(penis))
        assertEquals(BlossomCanalToyBuilder.stimulusLevel(dildo, 0.7f, 1.5f, false), BlossomCanalToyBuilder.stimulusLevel(penis, 0.7f, 1.5f, false), 0f)
        assertEquals(BlossomCanalToyBuilder.handGripS(dildo), BlossomCanalToyBuilder.handGripS(penis), 0f)
        val scene = VulvaAnatomySceneMesh()
        scene.update(toy(dildo, 0.6f), includeLithotomyBody = true)
        val f = frameOf(scene)
        val dil = copyOf(scene.blossomCanalToyMeshes.single())
        scene.update(toy(penis, 0.6f), includeLithotomyBody = true)
        val pen = copyOf(scene.blossomCanalToyMeshes.single())
        val cols = 97
        val rows = 110
        val zones = HashSet<Float>()
        for (v in 0 until pen.size / st) zones += pen[v * st + 9]
        assertEquals("skin, glans, scrotum and the inner skin behind the glans",
            setOf(BlossomCanalToyBuilder.ZONE_SKIN, BlossomCanalToyBuilder.ZONE_PENIS_GLANS, BlossomCanalToyBuilder.ZONE_PENIS_SCROTUM,
                BlossomCanalToyBuilder.ZONE_INNER_SKIN), zones)
        // The glans is at the tip, the inner skin just behind it, and skin from there on.
        assertEquals(BlossomCanalToyBuilder.ZONE_PENIS_GLANS, pen[(5 * cols) * st + 9], 0f)
        assertEquals(BlossomCanalToyBuilder.ZONE_SKIN, pen[(60 * cols) * st + 9], 0f)
        // Mid-shaft it is the dildo's shape; at the root it rounds off instead of ending in a flat base.
        assertEquals(ringRadius(dil, cols, 60, f), ringRadius(pen, cols, 60, f), 1e-5f)
        assertTrue("rounded root", ringRadius(pen, cols, rows - 3, f) < 0.7f * ringRadius(dil, cols, rows - 3, f))
        // A throb swells it a few per cent.
        scene.update(toy(penis, 0.6f).copy(canalToyThrob = 1f), includeLithotomyBody = true)
        val swollen = ringRadius(scene.blossomCanalToyMeshes.single().vertexData, cols, 60, f) / ringRadius(pen, cols, 60, f)
        assertEquals(1f + BlossomCanalToyBuilder.PENIS_THROB, swollen, 0.004f)
        // Its throbs: strong at once, weakening, over in about five seconds.
        assertEquals(1f, BlossomCanalToyBuilder.penisThrobAt(0f), 1e-4f)
        assertTrue(BlossomCanalToyBuilder.penisThrobAt(0.4f) < 0.05f)
        assertTrue(BlossomCanalToyBuilder.penisThrobAt(3.2f) < BlossomCanalToyBuilder.penisThrobAt(0.75f))
        assertTrue(BlossomCanalToyBuilder.penisThrobAt(6f) < 1e-3f)
    }

    @Test
    fun quickThrustsMakeHimComeAndSlowOnesDoNot() {
        fun strokesEvery(ms: Long, count: Int): Int {
            val c = com.example.ui.components.PenisStrokeCounter()
            var came = 0
            var t = 0L
            repeat(count) {
                // In deep, then back out: one stroke.
                if (c.onInsert(0.8f, t + ms / 3)) came++
                if (c.onInsert(0.1f, t + ms)) came++
                t += ms
            }
            return came
        }
        assertEquals("eight quick strokes", 1, strokesEvery(900L, 8))
        assertEquals("not seven", 0, strokesEvery(900L, 7))
        assertEquals("sixteen quick strokes, twice", 2, strokesEvery(900L, 16))
        assertEquals("slow strokes never", 0, strokesEvery(2200L, 30))
        // Shallow strokes do not count.
        val c = com.example.ui.components.PenisStrokeCounter()
        var t = 0L
        repeat(20) { c.onInsert(0.45f, t); c.onInsert(0.1f, t + 400); t += 800 }
        assertEquals(0, c.strokes)
    }

    @Test
    fun itemsGetWetterWithEachStrokeOnlyWhereTheyHaveBeenInside() {
        var wet = 0f
        var last = 0f
        repeat(6) {
            wet = BlossomCanalToyBuilder.wetAfter(wet, 0.8f)
            assertTrue("wetter each stroke", wet > last)
            last = wet
        }
        assertTrue("well wet after a few strokes: $wet", wet > 0.6f && wet <= 1f)
        assertEquals(0f, BlossomCanalToyBuilder.wetAt(tamp, 0.1f, 1f, 0.5f), 0f)
        assertEquals(0.8f, BlossomCanalToyBuilder.wetAt(dildo, 0.1f, 0.8f, 0.5f), 1e-6f)
        assertEquals(0f, BlossomCanalToyBuilder.wetAt(dildo, 0.6f, 0.8f, 0.5f), 0f)
        // On the mesh: wet at the tip, dry at the base and on the scrotum.
        val scene = VulvaAnatomySceneMesh()
        scene.update(toy(BlossomCanalToyBuilder.PENIS, 0.3f).copy(canalToyWet = 0.9f, canalToyWetReach = 0.5f), includeLithotomyBody = true)
        val d = scene.blossomCanalToyMeshes.single().vertexData
        assertEquals(0.9f, d[(3 * 97) * st + 8], 1e-4f)
        assertEquals(0f, d[(105 * 97) * st + 8], 0f)
        assertEquals(0f, d[(97 * 110 + 200) * st + 8], 0f)
        // The vibrator too.
        scene.update(toy(vib, 0.3f).copy(canalToyWet = 0.5f, canalToyWetReach = 0.4f), includeLithotomyBody = true)
        assertEquals(0.5f, scene.blossomCanalToyMeshes.single().vertexData[(2 * 33) * st + 8], 1e-4f)
    }

    @Test
    fun theToysStirHerEnoughToClimaxAndTheTamponDoesNot() {
        for (ins in floatArrayOf(0f, 0.5f, 1f)) {
            assertEquals(0f, BlossomCanalToyBuilder.stimulusLevel(tamp, ins, 1f, false), 0f)
            // Held still and off: more the deeper it is.
            assertEquals(0.36f + 0.44f * ins, BlossomCanalToyBuilder.stimulusLevel(vib, ins, 0f, false), 1e-6f)
            // The dildo stirs her exactly as the vibrator does when it is switched off.
            assertEquals(BlossomCanalToyBuilder.stimulusLevel(vib, ins, 0.7f, false), BlossomCanalToyBuilder.stimulusLevel(dildo, ins, 0.7f, false), 0f)
            // Far more than the speculum's mild, clinical share.
            assertTrue(BlossomCanalToyBuilder.stimulusLevel(vib, ins, 0.5f, false) > 2.5f * BlossomSpeculumBuilder.stimulusLevel(ins, 0.5f))
        }
        // Deep and vigorous, or a running vibrator held deep: full stimulation (climax needs about 0.9).
        assertEquals(1f, BlossomCanalToyBuilder.stimulusLevel(dildo, 0.8f, 2f, false), 1e-6f)
        assertEquals(1f, BlossomCanalToyBuilder.stimulusLevel(vib, 0.8f, 0f, true), 1e-6f)
    }

    @Test
    fun vibratingShakesOnlyTheVibrator() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(toy(vib, 0.6f), includeLithotomyBody = true)
        val patch = copyOf(scene.blossomVulvaPatchMesh)
        val canal = copyOf(scene.vaginalCanalMesh)
        val still = copyOf(scene.blossomCanalToyMeshes.single())
        scene.update(toy(vib, 0.6f, buzz = 3.7f), includeLithotomyBody = true)
        val shaken = copyOf(scene.blossomCanalToyMeshes.single())
        assertFalse("the vibrator shakes", still.contentEquals(shaken))
        assertArrayEquals(patch, copyOf(scene.blossomVulvaPatchMesh), 0f)
        assertArrayEquals(canal, copyOf(scene.vaginalCanalMesh), 0f)
        var maxMove = 0f
        for (k in 0 until still.size / st) {
            for (axis in 0..2) maxMove = maxOf(maxMove, kotlin.math.abs(still[k * st + axis] - shaken[k * st + axis]))
        }
        assertTrue("a fraction of a millimetre: $maxMove", maxMove > 0f && maxMove < 0.008f)

        // The tampon never shakes.
        scene.update(toy(tamp, 0.6f), includeLithotomyBody = true)
        val t0 = copyOf(scene.blossomCanalToyMeshes.single())
        scene.update(toy(tamp, 0.6f, buzz = 3.7f), includeLithotomyBody = true)
        assertArrayEquals(t0, copyOf(scene.blossomCanalToyMeshes.single()), 0f)
    }

    @Test
    fun theTamponStringHangsDownOutsideTheBody() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(toy(tamp, 1f), includeLithotomyBody = true)
        val anchor = BlossomCanalToyBuilder.publishedAnchor
        assertNotNull(anchor)
        val f = frameOf(scene)
        // Its end is outside the body, below the opening.
        assertTrue("string end outside: a=${f.a(anchor!!.gripY, anchor.gripZ)}", f.a(anchor.gripY, anchor.gripZ) < -0.1f)
        assertTrue("string end below the opening: y=${anchor.gripY}", anchor.gripY < VulvaAnatomySceneMesh.CANAL_OPENING_Y - 0.3f)
    }

    @Test
    fun theDildoLooksLikeAPenisAndItsBaseStaysOutside() {
        val r = BlossomCanalToyBuilder.DILDO_R
        // A glans with a raised rim and the groove behind it.
        var rim = 0f
        var s = 0.10f
        while (s < 0.26f) { rim = maxOf(rim, BlossomCanalToyBuilder.profileR(dildo, s)); s += 0.002f }
        val groove = BlossomCanalToyBuilder.profileR(dildo, 0.262f)
        val shaft = BlossomCanalToyBuilder.profileR(dildo, 0.70f)
        assertTrue("rim $rim stands proud of the groove $groove", rim > groove * 1.12f)
        assertTrue("and of the shaft $shaft", rim > shaft)
        // Smooth all along: no steps between rows.
        // (past the first few millimetres, where the rounded tip rises steeply)
        var prev = BlossomCanalToyBuilder.profileR(dildo, 0.03f)
        s = 0.032f
        while (s <= BlossomCanalToyBuilder.DILDO_LEN - 0.01f) {
            val cur = BlossomCanalToyBuilder.profileR(dildo, s)
            assertTrue("step of ${cur - prev} at $s", kotlin.math.abs(cur - prev) < 0.012f)
            prev = cur
            s += 0.002f
        }
        assertEquals("closed at the bottom", 0f, BlossomCanalToyBuilder.profileR(dildo, BlossomCanalToyBuilder.DILDO_LEN), 1e-3f)
        // The base and scrotum never reach the opening, however far it goes in.
        // (the scrotum's front is about 0.27 from the base end)
        assertTrue(BlossomCanalToyBuilder.tipDepth(dildo, 1f) - (BlossomCanalToyBuilder.DILDO_LEN - 0.27f) < -0.2f)
        // The scrotum hangs below the shaft at its base.
        val scene = VulvaAnatomySceneMesh()
        scene.update(toy(dildo, 0.5f), includeLithotomyBody = true)
        val m = scene.blossomCanalToyMeshes.single()
        var ballY = 0f
        var balls = 0
        var shaftY = 0f
        var shaftN = 0
        for (k in 0 until m.vertexCount) {
            val zone = m.vertexData[k * st + 9]
            if (zone == BlossomCanalToyBuilder.ZONE_SCROTUM) { ballY += m.vertexData[k * st + 1]; balls++ }
            if (zone == BlossomCanalToyBuilder.ZONE_SILICONE) { shaftY += m.vertexData[k * st + 1]; shaftN++ }
        }
        assertTrue("the scrotum: $balls vertices", balls > 1000)
        assertTrue("hanging below the shaft: ${ballY / balls} vs ${shaftY / shaftN}", ballY / balls < shaftY / shaftN - 0.1f)
    }

    @Test
    fun theTamponStainShowsOnlyOnTheTampon() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(toy(tamp, 0.6f), includeLithotomyBody = true)
        val clean = copyOf(scene.blossomCanalToyMeshes.single())
        scene.update(toy(tamp, 0.6f).copy(canalToyStain = 0.44f), includeLithotomyBody = true)
        val stained = copyOf(scene.blossomCanalToyMeshes.single())
        var cottonStained = 0
        for (k in 0 until clean.size / st) {
            for (axis in 0..5) assertEquals("the stain moves nothing", clean[k * st + axis], stained[k * st + axis], 0f)
            if (stained[k * st + 9] == BlossomCanalToyBuilder.ZONE_COTTON) {
                assertEquals(0.44f, stained[k * st + 8], 0f)
                cottonStained++
            }
        }
        assertTrue(cottonStained > 100)
        // The vibrator and dildo carry no stain (that channel holds her wetness on them, none while they are dry).
        scene.update(toy(dildo, 0.6f).copy(canalToyStain = 0.44f), includeLithotomyBody = true)
        val d = scene.blossomCanalToyMeshes.single()
        for (k in 0 until d.vertexCount) assertEquals(0f, d.vertexData[k * st + 8], 0f)
    }

    @Test
    fun onAllFoursThePenisComesFromBehindWithHisBallsHangingTowardTheTable() {
        fun centroids(allFours: Boolean): Triple<FloatArray, FloatArray, FloatArray> {
            val scene = VulvaAnatomySceneMesh()
            scene.update(
                base.copy(canalToy = BlossomCanalToyBuilder.PENIS, canalToyInsert = BlossomCanalToyBuilder.PENIS_HOVER, allFoursMode = allFours),
                includeLithotomyBody = true
            )
            val mesh = scene.blossomCanalToyMeshes.single()
            val d = mesh.vertexData
            val st = DynamicGlMesh.FLOATS_PER_VERTEX
            val sums = Array(3) { FloatArray(4) }
            for (v in 0 until d.size / st) {
                val z = d[v * st + 9]
                val k = when (z) {
                    BlossomCanalToyBuilder.ZONE_PENIS_GLANS -> 0
                    BlossomCanalToyBuilder.ZONE_SKIN -> 1
                    BlossomCanalToyBuilder.ZONE_PENIS_SCROTUM -> 2
                    else -> -1
                }
                if (k < 0) continue
                for (a in 0..2) sums[k][a] += d[v * st + a]
                sums[k][3] += 1f
            }
            val c = sums.map { s -> FloatArray(3) { s[it] / s[3].coerceAtLeast(1f) } }
            return Triple(c[0], c[1], c[2])
        }
        val (glans, shaft, balls) = centroids(allFours = true)
        // Out of her along the shaft, against the all-fours view (which looks from behind her toward her head).
        var oy = shaft[1] - glans[1]
        var oz = shaft[2] - glans[2]
        val n = sqrt(oy * oy + oz * oz)
        oy /= n; oz /= n
        val towardViewer = -(oy * 0.9723873f + oz * -0.23337296f)
        assertTrue("from behind: $towardViewer", towardViewer > 0.87f)
        // The balls sit on the table side of the shaft (gravity on all fours is toward +z, the table).
        val by = balls[1] - shaft[1]
        val bz = balls[2] - shaft[2]
        val along = by * oy + bz * oz
        val perpZ = bz - along * oz
        assertTrue("balls hang toward the table: $perpZ", perpZ > 0.02f)
        // Lying back nothing changes: the shaft still comes in almost straight into her.
        val (g0, s0, _) = centroids(allFours = false)
        assertTrue("lying back unchanged", (s0[2] - g0[2]) > 0.9f * sqrt((s0[1] - g0[1]) * (s0[1] - g0[1]) + (s0[2] - g0[2]) * (s0[2] - g0[2])))
    }
}
// AI Studio sync refresh 2026-12-22
