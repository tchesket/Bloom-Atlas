package com.example

import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomArmPose
import com.example.ui.components.BlossomCameraProjector
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.SitUpBend
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaCamera3D
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Sitting partly up on her back ([SitUpBend]), like an exam table's backrest rising under her. The renderer bends where
 * she is drawn above her hips along a smooth arc; her vulva, hips and legs stay. Her arms are posed in her upper body's
 * frame and written pre-bent, so the bend carries them rigidly with her chest, while a hand at her vulva or on the
 * table stays where it was.
 */
class BlossomSitUpTest {

    private val full = SitUpBend.ANGLE
    private val st = DynamicGlMesh.FLOATS_PER_VERTEX

    @Test
    fun itIsOffByDefaultAndOnlyActsOnHerBack() {
        assertEquals(0f, VulvaDeformationState().sitUp, 0f)
        assertEquals(0f, SitUpBend.angle(VulvaDeformationState()), 0f)
        assertEquals(full, SitUpBend.angle(VulvaDeformationState(sitUp = 1f)), 0f)
        assertEquals(full * 0.5f, SitUpBend.angle(VulvaDeformationState(sitUp = 0.5f)), 1e-6f)
        assertEquals(full, SitUpBend.angle(VulvaDeformationState(sitUp = 3f)), 0f)
        assertEquals("never on all fours", 0f, SitUpBend.angle(VulvaDeformationState(sitUp = 1f, allFoursMode = true)), 0f)
        assertEquals(40.0, Math.toDegrees(full.toDouble()), 0.2)
    }

    @Test
    fun herVulvaHipsAndLegsNeverMove() {
        val points = listOf(
            floatArrayOf(0f, 0.04f, 0.12f), floatArrayOf(0f, -0.72f, 0.02f), floatArrayOf(0f, 0.72f, 0.28f),
            floatArrayOf(0.94f, 0.72f, -0.20f), floatArrayOf(-0.94f, 0.72f, -0.20f), floatArrayOf(1.2f, -2.5f, 1.8f),
            floatArrayOf(1.75f, -5.39f, -1.03f), floatArrayOf(0f, SitUpBend.Y0, -1.1f)
        )
        for (p in points) assertArrayEquals(p, SitUpBend.bend(p[0], p[1], p[2], full), 0f)
    }

    @Test
    fun theBendIsSmoothAndUndoesExactly() {
        val top = SitUpBend.Y0 + SitUpBend.LENGTH
        for (angle in floatArrayOf(0.2f, full)) {
            var y = -1f
            while (y <= 8f) {
                for (z in floatArrayOf(-1.1f, -0.25f, 0.3f, 1.0f)) {
                    val q = SitUpBend.bend(0.3f, y, z, angle)
                    val back = FloatArray(3)
                    SitUpBend.unbend(q[0], q[1], q[2], angle, back)
                    assertArrayEquals("unbend(bend) at ($y, $z)", floatArrayOf(0.3f, y, z), back, 2e-4f)
                    val u = FloatArray(3)
                    SitUpBend.upper(0.3f, y, z, angle, u)
                    SitUpBend.upperInverse(u[0], u[1], u[2], angle, back)
                    assertArrayEquals("upperInverse(upper) at ($y, $z)", floatArrayOf(0.3f, y, z), back, 2e-4f)
                    if (y >= top) assertArrayEquals("past the arc it is one rigid turn", u, q, 2e-5f)
                    // No jumps or folds: a small step along her body moves the drawn point by about that step.
                    val q2 = SitUpBend.bend(0.3f, y + 0.01f, z, angle)
                    val step = hypot((q2[1] - q[1]).toDouble(), (q2[2] - q[2]).toDouble())
                    assertTrue("step at ($y, $z): $step", step in 0.006..0.016)
                }
                y += 0.05f
            }
        }
        // Along her body's neutral line the bend keeps lengths: her belly is not stretched.
        var len = 0.0
        var prev = SitUpBend.bend(0f, SitUpBend.Y0, SitUpBend.PIVOT_Z, full)
        var y = SitUpBend.Y0 + 0.01f
        while (y <= top + 0.0001f) {
            val q = SitUpBend.bend(0f, y, SitUpBend.PIVOT_Z, full)
            len += hypot((q[1] - prev[1]).toDouble(), (q[2] - prev[2]).toDouble())
            prev = q
            y += 0.01f
        }
        assertEquals(SitUpBend.LENGTH.toDouble(), len, 0.01)
    }

    @Test
    fun herUpperBodyTurnsUpByTheFullAngleAsOnePiece() {
        val a = SitUpBend.bend(0f, 4.0f, 0.3f, full)
        val b = SitUpBend.bend(0f, 4.5f, 0.3f, full)
        assertEquals(0.5, hypot((b[1] - a[1]).toDouble(), (b[2] - a[2]).toDouble()), 1e-4)
        assertEquals(40.1, Math.toDegrees(atan2((b[2] - a[2]).toDouble(), (b[1] - a[1]).toDouble())), 0.2)
        // Her face rises well up off the table.
        val face = SitUpBend.bend(0f, 6.4f, -0.82f, full)
        assertTrue("face lifted: ${face[2]}", face[2] > 1.5f)
    }

    @Test
    fun aCameraOnHerUpperBodyFollowsHerAndOneOnHerVulvaStays() {
        val faceCam = VulvaCamera3D(yawDeg = 0f, pitchDeg = 4f, zoom = 0.8f, targetY = 6.40f, targetZ = -0.82f)
        val moved = SitUpBend.follow(faceCam, full)
        val t = SitUpBend.bend(0f, 6.40f, -0.82f, full)
        assertEquals(t[1], moved.targetY, 1e-5f)
        assertEquals(t[2], moved.targetZ, 1e-5f)
        assertEquals(4f - Math.toDegrees(full.toDouble()).toFloat(), moved.pitchDeg, 1e-3f)
        assertEquals(faceCam.zoom, moved.zoom, 0f)
        val examCam = VulvaCamera3D()
        assertEquals(examCam, SitUpBend.follow(examCam, full))
        assertEquals(faceCam, SitUpBend.follow(faceCam, 0f))
        assertEquals(faceCam.copy(allFours = true), SitUpBend.follow(faceCam.copy(allFours = true), full))
    }

    @Test
    fun touchesProjectHerUpperBodyWhereItIsDrawn() {
        val cam = VulvaCamera3D(yawDeg = 0f, pitchDeg = -30f, zoom = 0.3f, targetY = 3.0f, targetZ = 1.0f)
        val plain = BlossomCameraProjector(cam, 0.6f)
        val sat = BlossomCameraProjector(cam, 0.6f, sitUpAngle = full)
        val face = floatArrayOf(0f, 6.2f, -0.5f)
        val a = sat.projectUnclamped(face)!!
        val b = plain.projectUnclamped(SitUpBend.bend(face[0], face[1], face[2], full))!!
        assertEquals(b.x, a.x, 1e-6f)
        assertEquals(b.y, a.y, 1e-6f)
        val vulva = floatArrayOf(0f, 0.04f, 0.12f)
        assertEquals(plain.projectUnclamped(vulva)!!.y, sat.projectUnclamped(vulva)!!.y, 0f)
    }

    @Test
    fun retargetingKeepsHerArmBonesTheirLength() {
        for (side in floatArrayOf(-1f, 1f)) {
            val sol = BlossomArmIkRig.solveSideArmIk(side, 1f, 0f)
            val sat = BlossomArmIkRig.retargetForSitUp(sol, full)
            assertEquals((sol.elbow - sol.shoulder).len(), (sat.elbow - sat.shoulder).len(), 1e-4f)
            assertEquals((sol.wrist - sol.elbow).len(), (sat.wrist - sat.elbow).len(), 1e-4f)
            assertEquals("the shoulder stays on her body", 0f, (sat.shoulder - sol.shoulder).len(), 0f)
        }
    }

    /** The centre of one hand's vertices ([side] -1 left, +1 right) where the renderer draws them, sat up by [angle]. */
    private fun drawnHand(mesh: DynamicGlMesh, side: Float, angle: Float): FloatArray {
        val d = mesh.vertexData
        val q = FloatArray(3)
        val sum = DoubleArray(3)
        var n = 0
        for (v in 0 until mesh.vertexCount) {
            if (d[v * st] * side <= 0f) continue
            SitUpBend.bend(d[v * st], d[v * st + 1], d[v * st + 2], angle, q)
            for (k in 0 until 3) sum[k] += q[k].toDouble()
            n++
        }
        return FloatArray(3) { (sum[it] / n).toFloat() }
    }

    private fun dist(a: FloatArray, b: FloatArray): Float {
        val dx = a[0] - b[0]
        val dy = a[1] - b[1]
        val dz = a[2] - b[2]
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    @Test
    fun aHandAtHerVulvaOrOnTheTableStaysAndOneOnHerChestRisesWithHer() {
        val scene = VulvaAnatomySceneMesh()
        fun hands(s: VulvaDeformationState, side: Float): Pair<FloatArray, FloatArray> {
            scene.update(s, includeLithotomyBody = true)
            val flat = drawnHand(scene.blossomPalmsMesh, side, 0f)
            scene.update(s.copy(sitUp = 1f), includeLithotomyBody = true)
            val sat = drawnHand(scene.blossomPalmsMesh, side, full)
            return flat to sat
        }
        // Resting hands lie on the table by her hips. Her straight arms cannot reach them once her shoulders rise, so
        // they slide a little toward her head along the table, staying on it.
        for (side in floatArrayOf(-1f, 1f)) {
            val (flat, sat) = hands(VulvaDeformationState(), side)
            assertEquals("resting hand $side stays on the table", flat[2], sat[2], 0.01f)
            assertEquals("and beside her hip", flat[0], sat[0], 0.01f)
            assertTrue("sliding only a little toward her head: ${sat[1] - flat[1]}", sat[1] - flat[1] in 0f..0.45f)
        }
        // A hand rubbing her clitoris stays at her vulva.
        val rub = VulvaDeformationState(rightArmPose = BlossomArmPose.RUB_CLITORIS, rightArmProgress = 1f)
        val (rubFlat, rubSat) = hands(rub, 1f)
        assertTrue("rubbing hand moved ${dist(rubFlat, rubSat)}", dist(rubFlat, rubSat) < 0.06f)
        // A hand resting on her upper chest rises with her chest as one piece.
        val chest = VulvaDeformationState(rightArmPose = BlossomArmPose.UPPER_CHEST_REST, rightArmProgress = 1f)
        val (chestFlat, chestSat) = hands(chest, 1f)
        val carried = FloatArray(3)
        SitUpBend.upper(chestFlat[0], chestFlat[1], chestFlat[2], full, carried)
        assertTrue("chest hand ${dist(carried, chestSat)} from where her chest carried it", dist(carried, chestSat) < 0.06f)
        assertTrue("and it rose: ${chestSat[2]} > ${chestFlat[2] + 1f}", chestSat[2] > chestFlat[2] + 1f)
    }

    @Test
    fun herVulvaAndLegsAreBuiltTheSameSittingUp() {
        val a = VulvaAnatomySceneMesh()
        a.update(VulvaDeformationState(), includeLithotomyBody = true)
        val b = VulvaAnatomySceneMesh()
        b.update(VulvaDeformationState(sitUp = 1f), includeLithotomyBody = true)
        val pa = a.blossomVulvaPatchMesh.vertexData.copyOf(a.blossomVulvaPatchMesh.vertexCount * st)
        val pb = b.blossomVulvaPatchMesh.vertexData.copyOf(b.blossomVulvaPatchMesh.vertexCount * st)
        assertArrayEquals(pa, pb, 0f)
        // The body mesh only changes where her arms are (her shoulders and arms take the arm's new pose): her torso
        // below the shoulders and her legs are not bent on the CPU, the bend is the shader's.
        val da = a.blossomBodyMesh.vertexData
        val db = b.blossomBodyMesh.vertexData
        var changedTorso = 0
        for (v in 0 until a.blossomBodyMesh.vertexCount) {
            if (kotlin.math.abs(da[v * st]) > 1.6f || da[v * st + 1] > 3.0f) continue
            for (k in 0 until 3) if (da[v * st + k] != db[v * st + k]) { changedTorso++; break }
        }
        assertEquals("torso and leg vertices rewritten", 0, changedTorso)
    }

    /** Her fingernails are written with her arms, in her upper body's frame; her toenails, in the same mesh, stay on her feet. */
    @Test
    fun herToenailsStayOnHerFeetSittingUp() {
        fun toenails(scene: VulvaAnatomySceneMesh, s: VulvaDeformationState): FloatArray {
            scene.update(s, includeLithotomyBody = true)
            val m = scene.blossomNailsMesh
            val from = m.vertexCount / 2
            return FloatArray(3 * (m.vertexCount - from)) { m.vertexBuffer.get((from + it / 3) * st + it % 3) }
        }
        val scene = VulvaAnatomySceneMesh()
        val flat = toenails(scene, VulvaDeformationState())
        for (sitUp in listOf(0.3f, 0.6f, 1f, 0.4f, 0f))
            org.junit.Assert.assertArrayEquals("sitting up $sitUp", flat, toenails(scene, VulvaDeformationState(sitUp = sitUp)), 1e-4f)
        org.junit.Assert.assertArrayEquals("built sitting up", flat, toenails(VulvaAnatomySceneMesh(), VulvaDeformationState(sitUp = 1f)), 1e-4f)
    }
}
