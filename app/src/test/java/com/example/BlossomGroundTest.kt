package com.example

import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FluidGround
import com.example.ui.components.FreeArm
import com.example.ui.components.FreeLegPose
import com.example.ui.components.Ground
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/** What a free pose rests on ([Ground]): on all fours exactly the exam table the old constants describe. */
class BlossomGroundTest {

    @Test
    fun allFoursIsTheExamTable() {
        val g = Ground.ALL_FOURS
        assertTrue(g.isAllFours)
        assertEquals(0f, g.upX, 0f)
        assertEquals(BlossomBodyBuilder.ALL_FOURS_UP_Y, g.upY, 1e-6f)
        assertEquals(BlossomBodyBuilder.ALL_FOURS_UP_Z, g.upZ, 1e-6f)
        assertEquals(0f, g.fwdX, 1e-6f)
        assertEquals(BlossomBodyBuilder.ALL_FOURS_FWD_Y, g.fwdY, 1e-5f)
        assertEquals(BlossomBodyBuilder.ALL_FOURS_FWD_Z, g.fwdZ, 1e-5f)
        assertEquals(1f, g.sideX, 1e-5f)
        // clear() is the old height above the table along its up direction.
        for (y in listOf(-6f, -2f, 0.72f, 3f, 7f)) for (z in listOf(1f, 2.5f, 3.5f)) {
            val old = (BlossomBodyBuilder.allFoursTableSurfaceZ(y) - z) * -BlossomBodyBuilder.ALL_FOURS_UP_Z
            assertEquals(old, g.clear(0.3f, y, z), 2e-4f)
        }
        val r = FloatArray(9)
        g.turnFromAllFours(r)
        for (i in 0..8) assertEquals(if (i % 4 == 0) 1f else 0f, r[i], 0f)
        assertTrue(FreeLegPose().ground.isAllFours)
        assertSame(FluidGround.ALL_FOURS, FluidGround.forGround(g))
    }

    @Test
    fun anyGroundHasAFrameAndLifts() {
        for (g in listOf(Ground(0f, 0.91f, -0.42f, 2f), Ground(0f, 0.08f, 1f, 1f), Ground(0.98f, 0.14f, 0.13f, 0.5f))) {
            assertFalse(g.isAllFours)
            // Up, forward and side are a right-handed orthonormal frame, forward toward her head.
            fun dot(a: FloatArray, b: FloatArray) = a[0]*b[0] + a[1]*b[1] + a[2]*b[2]
            val u = floatArrayOf(g.upX, g.upY, g.upZ); val f = floatArrayOf(g.fwdX, g.fwdY, g.fwdZ); val s = floatArrayOf(g.sideX, g.sideY, g.sideZ)
            assertEquals(1f, sqrt(dot(u, u)), 1e-5f); assertEquals(1f, sqrt(dot(f, f)), 1e-5f); assertEquals(1f, sqrt(dot(s, s)), 1e-5f)
            assertEquals(0f, dot(u, f), 1e-5f); assertEquals(0f, dot(u, s), 1e-5f); assertEquals(0f, dot(f, s), 1e-5f)
            assertTrue(g.fwdY > 0f)
            // Lift: a point below comes up to the asked height along up; a point above stays.
            val out = FloatArray(3)
            g.lift(0.2f, -1f, 3f, 0.05f, out)
            assertTrue(abs(g.clear(out[0], out[1], out[2]) - maxOf(0.05f, g.clear(0.2f, -1f, 3f))) < 1e-4f)
            // The turn from the table's frame takes the table's up onto this ground's up.
            val r = FloatArray(9)
            g.turnFromAllFours(r)
            val a = Ground.ALL_FOURS
            val tu = floatArrayOf(r[0]*a.upX + r[1]*a.upY + r[2]*a.upZ, r[3]*a.upX + r[4]*a.upY + r[5]*a.upZ, r[6]*a.upX + r[7]*a.upY + r[8]*a.upZ)
            for (k in 0..2) assertEquals(u[k], tu[k], 1e-5f)
        }
    }

    /**
     * A ground that is the table in all but name (one float step higher) takes the general path everywhere ([Ground.lift]
     * along its up, not the table's "z no further than" form). With her back straight her skin is then where the table
     * puts it, slid along the table at most: as high above it within 0.009 and no further sideways than 0.001. The 0.009
     * is the 0.006 the table keeps skin above itself, which a ground does not (what carries her touches it, [FreeSupport]),
     * and 0.003 of the toes' clear test, measured along up instead of along z, turning a foot a little.
     */
    @Test
    fun theGeneralGroundRuleDrawsHerAsTheTableDoes() {
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val af = APP_DEFAULTS.copy(vulvaRealism = VulvaRealism.DEFAULT.copy(pelvisJoint = true, freePose = true), allFoursMode = true)
        val a = Ground.ALL_FOURS
        val nearHeight = Math.nextUp(a.height)
        assertFalse(FreeLegPose(groundHeight = nearHeight).ground.isAllFours)
        for (p in listOf(FreeLegPose(), FreeLegPose(20f, 82f), FreeLegPose(56f, 56f, 7f, 0f),
                FreeLegPose(leftArm = FreeArm(0f, 20f, 10f, 0f), rightArm = FreeArm(60f, 10f, 40f, 0f)))) {
            val m1 = VulvaAnatomySceneMesh().also { it.update(af.copy(freeLegPose = p), includeLithotomyBody = true) }
            val m2 = VulvaAnatomySceneMesh().also { it.update(af.copy(freeLegPose = p.copy(groundHeight = nearHeight)), includeLithotomyBody = true) }
            for ((name, pair) in listOf("body" to (m1.blossomBodyMesh to m2.blossomBodyMesh), "patch" to (m1.blossomVulvaPatchMesh to m2.blossomVulvaPatchMesh),
                    "hands" to (m1.blossomHandsMesh to m2.blossomHandsMesh), "toes" to (m1.blossomToesMesh to m2.blossomToesMesh),
                    "nails" to (m1.blossomNailsMesh to m2.blossomNailsMesh))) {
                for (v in 0 until pair.first.vertexCount) {
                    val dx = pair.second.vertexBuffer.get(v * st) - pair.first.vertexBuffer.get(v * st)
                    val dy = pair.second.vertexBuffer.get(v * st + 1) - pair.first.vertexBuffer.get(v * st + 1)
                    val dz = pair.second.vertexBuffer.get(v * st + 2) - pair.first.vertexBuffer.get(v * st + 2)
                    assertTrue("$p $name $v height above the table moved ${dy * a.upY + dz * a.upZ}", abs(dy * a.upY + dz * a.upZ) <= 0.009f)
                    assertTrue("$p $name $v moved sideways $dx", abs(dx) <= 0.001f)
                }
            }
        }
    }
}
