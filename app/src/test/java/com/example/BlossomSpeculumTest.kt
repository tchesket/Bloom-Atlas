package com.example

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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

class BlossomSpeculumTest {

    /** Measured along her pelvis as modelled; [BlossomPelvisJointTest] checks it all turns with the pelvis joint. */
    private val base = VulvaDeformationState(vulvaRealism = JOINT_OFF)
    private fun spec(insert: Float, light: Boolean = true) =
        base.copy(showSpeculum = true, speculumInsert = insert, speculumLight = light)

    private val st = DynamicGlMesh.FLOATS_PER_VERTEX
    /** Vertices in the two blades (the first two grids of the speculum mesh). */
    private val bladeVerts = 2 * 31 * 36

    private fun copyOf(mesh: DynamicGlMesh) = mesh.vertexData.copyOf(mesh.vertexCount * st)

    /** The canal frame as the scene sets it: centred on the mouth ring, axis climbing back into the body. */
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

    private fun deepestBladeDepth(scene: VulvaAnatomySceneMesh): Float {
        val f = frameOf(scene)
        val d = scene.blossomSpeculumMeshes.single().vertexData
        var deepest = -1f
        for (k in 0 until bladeVerts) deepest = max(deepest, f.a(d[k * st + 1], d[k * st + 2]))
        return deepest
    }

    @Test
    fun speculumIsOffByDefaultAndBuildsNothingWhileHidden() {
        val session = BlossomViewportSessionState()
        assertFalse(session.showSpeculum)
        assertTrue("the light starts on", session.speculumLight)
        assertFalse(VulvaDeformationState().showSpeculum)

        val scene = VulvaAnatomySceneMesh()
        scene.update(base, includeLithotomyBody = true)
        val patch = copyOf(scene.blossomVulvaPatchMesh)
        val canal = copyOf(scene.vaginalCanalMesh)
        // An insertion value left over while the speculum is hidden changes nothing.
        scene.update(base.copy(speculumInsert = 0.7f, speculumLight = false), includeLithotomyBody = true)
        assertTrue(scene.blossomSpeculumMeshes.isEmpty())
        assertNull(BlossomSpeculumBuilder.publishedAnchor)
        assertArrayEquals(FloatArray(7), scene.speculumLight, 0f)
        assertArrayEquals(patch, copyOf(scene.blossomVulvaPatchMesh), 0f)
        assertArrayEquals(canal, copyOf(scene.vaginalCanalMesh), 0f)

        // Removing it again clears the mesh, the grip and the light.
        scene.update(spec(0.5f), includeLithotomyBody = true)
        assertEquals(1, scene.blossomSpeculumMeshes.size)
        assertNotNull(BlossomSpeculumBuilder.publishedAnchor)
        scene.update(base, includeLithotomyBody = true)
        assertTrue(scene.blossomSpeculumMeshes.isEmpty())
        assertNull(BlossomSpeculumBuilder.publishedAnchor)
        assertArrayEquals(FloatArray(7), scene.speculumLight, 0f)
        assertArrayEquals(patch, copyOf(scene.blossomVulvaPatchMesh), 0f)
    }

    @Test
    fun theSpeculumShowsTheCanalEvenWithItsSwitchOff() {
        val scene = VulvaAnatomySceneMesh()
        val off = JOINT_OFF.copy(vaginalCanal = false)
        scene.update(base.copy(vulvaRealism = off), includeLithotomyBody = true)
        assertFalse(scene.vaginalCanalVisible)
        scene.update(spec(0f).copy(vulvaRealism = off), includeLithotomyBody = true)
        assertTrue(scene.vaginalCanalVisible)
        assertTrue(scene.vaginalCanalMesh in scene.blossomSkinMeshes)
        assertEquals(1, scene.blossomSpeculumMeshes.size)
    }

    @Test
    fun itStartsBarelyInAndGoesAllTheWayToTheVault() {
        assertTrue(BlossomSpeculumBuilder.MIN_IN < 0.15f)
        assertTrue(BlossomSpeculumBuilder.MAX_IN > 0.5f && BlossomSpeculumBuilder.MAX_IN < VulvaAnatomySceneMesh.CANAL_LENGTH)
        val scene = VulvaAnatomySceneMesh()
        val depths = floatArrayOf(0f, 0.5f, 1f).map { i ->
            scene.update(spec(i), includeLithotomyBody = true)
            val mesh = scene.blossomSpeculumMeshes.single()
            assertTrue(mesh.indexCount > 0 && mesh.indexCount % 3 == 0)
            val d = mesh.vertexData
            for (k in 0 until mesh.vertexCount * st) assertTrue("speculum vertex data must be finite", d[k].isFinite())
            deepestBladeDepth(scene)
        }
        assertTrue("barely in at first: ${depths[0]}", depths[0] < 0.12f)
        assertTrue("deeper as it goes in: $depths", depths[0] < depths[1] && depths[1] < depths[2])
        assertTrue("reaches the vault at full insertion: ${depths[2]}", depths[2] > 0.5f)
        assertTrue("but stops short of the canal's end: ${depths[2]}", depths[2] < VulvaAnatomySceneMesh.CANAL_LENGTH)
    }

    @Test
    fun theBladesStayShutUntilLateThenPart() {
        val shut = FloatArray(5)
        val half = FloatArray(5)
        val full = FloatArray(5)
        BlossomSpeculumBuilder.sectionAt(0f, 0.05f, shut)
        BlossomSpeculumBuilder.sectionAt(0.5f, 0.3f, half)
        assertEquals(0f, BlossomSpeculumBuilder.openFraction(BlossomSpeculumBuilder.OPEN_START), 0f)
        assertEquals(shut[1] - shut[3], half[1] - half[3], 1e-5f)
        val tip = BlossomSpeculumBuilder.tipDepth(1f)
        BlossomSpeculumBuilder.sectionAt(1f, tip - 0.08f, full)
        assertTrue("open blades hold the far canal wide: ${full[1] - full[3]} vs ${shut[1] - shut[3]}",
            full[1] - full[3] > 2.5f * (shut[1] - shut[3]))
        // The upper blade opens far more than the lower one (it lifts the front wall).
        assertTrue(full[2] - shut[2] > 3f * (shut[4] - full[4]))
    }

    @Test
    fun theCanalWallsClearTheBlades() {
        val scene = VulvaAnatomySceneMesh()
        val n = VulvaAnatomySceneMesh.CANAL_SEGMENTS
        val ringU = FloatArray(n)
        val ringV = FloatArray(n)
        for (insert in floatArrayOf(0.3f, 0.8f, 1f)) {
            scene.update(spec(insert), includeLithotomyBody = true)
            val f = frameOf(scene)
            val canal = scene.vaginalCanalMesh.vertexData
            val blade = scene.blossomSpeculumMeshes.single().vertexData
            val tip = min(BlossomSpeculumBuilder.upperTipDepth(insert), BlossomSpeculumBuilder.lowerTipDepth(insert))
            var worst = 1f
            var where = ""
            var checked = 0
            for (k in 0 until bladeVerts) {
                val y = blade[k * st + 1]
                val z = blade[k * st + 2]
                val a = f.a(y, z)
                if (a < 0.13f || a > tip - 0.03f) continue
                val j = (a / VulvaAnatomySceneMesh.CANAL_LENGTH * VulvaAnatomySceneMesh.CANAL_TUBE_RINGS).roundToInt()
                    .coerceIn(1, VulvaAnatomySceneMesh.CANAL_TUBE_RINGS)
                val row = 1 + j
                for (c in 0 until n) {
                    val i = (row * VulvaAnatomySceneMesh.CANAL_COLS + c) * st
                    ringU[c] = canal[i] - f.cx
                    ringV[c] = f.v(canal[i + 1], canal[i + 2])
                }
                val m = insideMargin(blade[k * st] - f.cx, f.v(y, z), ringU, ringV)
                if (m < worst) { worst = m; where = "a=$a u=${blade[k * st] - f.cx} v=${f.v(y, z)} k=$k" }
                checked++
            }
            assertTrue("blade points checked at $insert", checked > 200)
            assertTrue("at insertion $insert a blade pokes ${-worst} through the canal wall at $where", worst > -0.002f)
        }
    }

    /** Signed distance from (pu, pv) to the ring polygon: + inside, - outside. */
    private fun insideMargin(pu: Float, pv: Float, u: FloatArray, v: FloatArray): Float {
        var inside = false
        var best = Float.MAX_VALUE
        val n = u.size
        for (c in 0 until n) {
            val c2 = (c + 1) % n
            val ax = u[c]; val ay = v[c]; val bx = u[c2]; val by = v[c2]
            if ((ay > pv) != (by > pv) && pu < ax + (pv - ay) * (bx - ax) / (by - ay)) inside = !inside
            val ex = bx - ax; val ey = by - ay
            val t = (((pu - ax) * ex + (pv - ay) * ey) / max(1e-12f, ex * ex + ey * ey)).coerceIn(0f, 1f)
            val dx = pu - (ax + t * ex); val dy = pv - (ay + t * ey)
            best = min(best, sqrt(dx * dx + dy * dy))
        }
        return if (inside) best else -best
    }

    @Test
    fun theOpeningStretchesRoundTheBlades() {
        val scene = VulvaAnatomySceneMesh()
        val spread = base.copy(leftInner = 0.6f, rightInner = 0.6f, leftOuter = 0.4f, rightOuter = 0.4f)
        scene.update(spread, includeLithotomyBody = true)
        val bare = scene.vaginalCanalCut.copyOf()
        val sec = FloatArray(5)
        for (insert in floatArrayOf(0f, 1f)) {
            scene.update(spec(insert), includeLithotomyBody = true)
            val cut = scene.vaginalCanalCut
            BlossomSpeculumBuilder.sectionAt(insert, 0f, sec)
            assertTrue("cut half-width ${cut[0]} wraps the blades ${sec[0]}", cut[0] >= sec[0] + BlossomSpeculumBuilder.EDGE_CLEAR)
            assertTrue("cut half-height ${cut[1]} wraps the blades", cut[1] >= 0.95f * max(sec[1], -sec[3]))
            assertTrue("wider than without the speculum: ${cut[0]} vs ${bare[0]}", cut[0] > bare[0])
            assertTrue("taller than without the speculum: ${cut[1]} vs ${bare[1]}", cut[1] > bare[1])
        }
    }

    @Test
    fun theBladesPartTheLabiaLocallyAndLeaveTheSpreadAlone() {
        val scene = VulvaAnatomySceneMesh()
        val st = spec(0.5f)
        // Skin beside the opening is carried out past the blades on both sides...
        assertTrue(scene.labiaPullForwardForTest(-0.08f, -0.17f, st)[0] < -0.13f)
        assertTrue(scene.labiaPullForwardForTest(0.08f, -0.17f, st)[0] > 0.13f)
        // ...while skin up by the clitoris barely moves.
        assertEquals(-0.08f, scene.labiaPullForwardForTest(-0.08f, 0.25f, st)[0], 0.005f)
        // No speculum, no parting; and labia already spread wide need no help from the blades.
        assertArrayEquals(floatArrayOf(-0.08f, -0.17f), scene.labiaPullForwardForTest(-0.08f, -0.17f, base), 0f)
        val wide = st.copy(leftInner = 0.6f, rightInner = 0.6f)
        assertArrayEquals(floatArrayOf(-0.08f, -0.17f), scene.labiaPullForwardForTest(-0.08f, -0.17f, wide), 1e-6f)
        // The spread itself is never overridden: a spread the hands make still shows as such.
        scene.update(st.copy(leftInner = 0.3f, rightInner = 0.3f), includeLithotomyBody = true)
        val more = copyOf(scene.blossomVulvaPatchMesh)
        scene.update(st, includeLithotomyBody = true)
        assertFalse(more.contentEquals(copyOf(scene.blossomVulvaPatchMesh)))
    }

    @Test
    fun theLightToggleOnlySwitchesTheLight() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(spec(0.7f, light = true), includeLithotomyBody = true)
        val on = scene.speculumLight.copyOf()
        val mesh = copyOf(scene.blossomSpeculumMeshes.single())
        assertEquals(BlossomSpeculumBuilder.LIGHT_INTENSITY, on[6], 0f)
        val dirLen = sqrt(on[3] * on[3] + on[4] * on[4] + on[5] * on[5])
        assertEquals(1f, dirLen, 1e-4f)
        assertTrue("the light shines into the body", on[5] < 0f)
        scene.update(spec(0.7f, light = false), includeLithotomyBody = true)
        assertEquals(0f, scene.speculumLight[6], 0f)
        assertArrayEquals(on.copyOf(6), scene.speculumLight.copyOf(6), 0f)
        assertArrayEquals(mesh, copyOf(scene.blossomSpeculumMeshes.single()), 0f)
    }

    @Test
    fun theCervixShowsAtTheEndWithTheBladesOpen() {
        val scene = VulvaAnatomySceneMesh()
        val lastTube = 1 + VulvaAnatomySceneMesh.CANAL_TUBE_RINGS
        val vault = lastTube + 4
        fun widthOf(row: Int): Float {
            val d = scene.vaginalCanalMesh.vertexData
            var lo = 1f; var hi = -1f
            for (c in 0 until VulvaAnatomySceneMesh.CANAL_SEGMENTS) {
                val x = d[(row * VulvaAnatomySceneMesh.CANAL_COLS + c) * st]
                lo = min(lo, x); hi = max(hi, x)
            }
            return hi - lo
        }
        fun depthOf(row: Int): Float {
            val f = frameOf(scene)
            val d = scene.vaginalCanalMesh.vertexData
            var sum = 0f
            for (c in 0 until VulvaAnatomySceneMesh.CANAL_SEGMENTS) {
                val i = (row * VulvaAnatomySceneMesh.CANAL_COLS + c) * st
                sum += f.a(d[i + 1], d[i + 2])
            }
            return sum / VulvaAnatomySceneMesh.CANAL_SEGMENTS
        }
        val canalOn = base.copy(leftInner = 0.6f, rightInner = 0.6f, leftOuter = 0.4f, rightOuter = 0.4f)
        scene.update(canalOn, includeLithotomyBody = true)
        val bareVaultWidth = widthOf(vault)
        scene.update(spec(1f), includeLithotomyBody = true)
        assertTrue("the vault is spread wider: ${widthOf(vault)} vs $bareVaultWidth", widthOf(vault) > 1.3f * bareVaultWidth)
        // The fornix ring runs deeper than the cervix's face, so the cervix stands into the canal as a knob.
        val fornix = depthOf(lastTube + 5)
        val os = depthOf(VulvaAnatomySceneMesh.CANAL_ROWS - 1)
        assertTrue("cervix face $os stands forward of the fornix $fornix", fornix - os > 0.03f)
        // A round knob that fits inside the lumen the blades hold open (about 1.5 cm across), ringed by the fornix.
        val knob = widthOf(lastTube + 7)
        assertTrue("cervix width $knob", knob in 0.12f..0.2f)
        assertTrue("the fornix ring is wider than the knob", widthOf(lastTube + 5) > knob)
    }

    @Test
    fun aDragAlongTheGripsTravelInsertsIt() {
        val tx = 30f
        val ty = -220f
        assertEquals(1f, BlossomSpeculumBuilder.dragToInsertDelta(tx, ty, tx, ty), 1e-4f)
        assertEquals(-1f, BlossomSpeculumBuilder.dragToInsertDelta(-tx, -ty, tx, ty), 1e-4f)
        assertEquals(0f, BlossomSpeculumBuilder.dragToInsertDelta(-ty, tx, tx, ty), 1e-4f)
        assertEquals(1f, BlossomSpeculumBuilder.applyDrag(0.95f, 0.5f), 0f)
        assertEquals(0f, BlossomSpeculumBuilder.applyDrag(0.1f, -1f), 0f)
        assertEquals(0.25f, BlossomSpeculumBuilder.applyDrag(0.2f, 0.05f), 1e-6f)
        val late = BlossomSpeculumBuilder.applyDrag(0.9f, 0.05f) - 0.9f
        assertTrue("pushing the opening blades deeper takes more: $late", late < 0.045f && late > 0f)
        assertEquals(0.85f, BlossomSpeculumBuilder.applyDrag(0.9f, -0.05f), 1e-6f)
    }

    @Test
    fun theGripSitsOutsideTheBodyByTheHandle() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(spec(0f), includeLithotomyBody = true)
        val f = frameOf(scene)
        val a0 = BlossomSpeculumBuilder.publishedAnchor!!
        assertTrue("grip outside the opening", f.a(a0.gripY, a0.gripZ) < 0f)
        assertTrue("grip below the canal axis, by the handle", f.v(a0.gripY, a0.gripZ) < -0.05f)
        assertEquals(1f, sqrt(a0.axisX * a0.axisX + a0.axisY * a0.axisY + a0.axisZ * a0.axisZ), 1e-4f)
        assertTrue("axis points into the body", a0.axisZ < 0f)
        scene.update(spec(1f), includeLithotomyBody = true)
        val a1 = BlossomSpeculumBuilder.publishedAnchor!!
        val moved = f.a(a1.gripY, a1.gripZ) - f.a(a0.gripY, a0.gripZ)
        assertEquals(BlossomSpeculumBuilder.MAX_IN - BlossomSpeculumBuilder.MIN_IN, moved, 0.01f)
        assertTrue(abs(a1.gripX - a0.gripX) < 1e-4f)
    }
}
// AI Studio sync refresh 2026-12-22
