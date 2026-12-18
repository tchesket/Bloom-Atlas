package com.example

import com.example.ui.components.BlossomCreampieBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class BlossomCreampieTest {

    private val base = VulvaDeformationState(vulvaRealism = VulvaRealism.DEFAULT)
    private val st = DynamicGlMesh.FLOATS_PER_VERTEX

    /** Runs one go at 60 frames a second: (amount, front) at the end, and the time the run stopped creeping. */
    private fun simulate(seconds: Float): Triple<Float, Float, Float> {
        var amount = 0f
        var front = 0f
        var lastMove = 0f
        var t = 0f
        val dt = 1f / 60f
        while (t < seconds) {
            t += dt
            amount = maxOf(amount, BlossomCreampieBuilder.amountAt(t))
            val next = BlossomCreampieBuilder.advanceFront(front, amount, BlossomCreampieBuilder.pulseAt(t), dt)
            assertTrue("the run never creeps back up", next >= front)
            if (next > front) lastMove = t
            front = next
        }
        return Triple(amount, front, lastMove)
    }

    @Test
    fun itComesOutInGushesThatGetSmaller() {
        assertEquals(0f, BlossomCreampieBuilder.amountAt(0f), 1e-6f)
        var prev = 0f
        var t = 0f
        var maxPulse = 0f
        while (t < BlossomCreampieBuilder.DURATION_SEC + 2f) {
            val a = BlossomCreampieBuilder.amountAt(t)
            assertTrue("what has come out never goes back in", a >= prev - 1e-6f)
            prev = a
            val p = BlossomCreampieBuilder.pulseAt(t)
            assertTrue(p in 0f..1f)
            maxPulse = maxOf(maxPulse, p)
            t += 0.01f
        }
        assertTrue("it all comes out: $prev", prev in 0.9f..1f)
        assertTrue("the gushes swell the pool", maxPulse > 0.8f)
        // The first gush is the biggest; between gushes nothing is pushing.
        val first = BlossomCreampieBuilder.amountAt(2f)
        val second = BlossomCreampieBuilder.amountAt(6f) - first
        assertTrue("first $first > second $second", first > second && second > 0f)
        assertEquals(0f, BlossomCreampieBuilder.pulseAt(3.2f), 1e-6f)
    }

    @Test
    fun theRunCreepsDownSlowlyAndStopsWhenItRunsOut() {
        val (amount, front, lastMove) = simulate(BlossomCreampieBuilder.DURATION_SEC + 20f)
        assertTrue("it reaches most of the way down: $front", front > 0.9f)
        assertTrue("never past what there is to feed it", front <= (amount * 1.25f - 0.08f).coerceIn(0f, 1f) + 1e-5f)
        // A few millimetres a second: the 7 cm course takes most of half a minute, not a second.
        val (_, frontAt5, _) = simulate(5f)
        assertTrue("slow at first: $frontAt5", frontAt5 in 0.05f..0.45f)
        assertTrue("it stops creeping once it is all out: $lastMove", lastMove < BlossomCreampieBuilder.DURATION_SEC + 10f)
    }

    @Test
    fun itSitsOnTheSkinAndFlowsDownhillOnHer() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(base, includeLithotomyBody = true)
        assertTrue("nothing until it starts", scene.blossomCreampieMeshes.isEmpty())
        val s = base.copy(creampieAmount = 0.8f, creampieFront = 0.85f, creampiePulse = 0.3f, creampiePhase = 2f)
        scene.update(s, includeLithotomyBody = true)
        assertEquals(1, scene.blossomCreampieMeshes.size)
        val d = scene.blossomCreampieMeshes[0].vertexData
        val n = BlossomCreampieBuilder.VERTEX_COUNT
        var poolCount = 0
        var lowestPoolY = Float.POSITIVE_INFINITY
        var runFrontY = Float.POSITIVE_INFINITY
        for (v in 0 until n) {
            val i = v * st
            val x = d[i]; val y = d[i + 1]; val z = d[i + 2]
            assertTrue("finite", x.isFinite() && y.isFinite() && z.isFinite())
            val nl = sqrt(d[i + 3] * d[i + 3] + d[i + 4] * d[i + 4] + d[i + 5] * d[i + 5])
            assertEquals("unit normal", 1f, nl, 1e-3f)
            assertTrue("faces up off the skin", d[i + 5] >= -1e-4f)
            assertTrue("thickness 0..1", d[i + 8] in 0f..1f)
            val skin = scene.sampleBodySurfaceZForTest(x, y, s)
            assertTrue("never under the skin at ($x, $y): ${z - skin}", z >= skin + 0.002f)
            assertTrue("never floats off it: ${z - skin}", z <= skin + 0.06f)
            if (d[i + 9] == BlossomCreampieBuilder.ZONE_POOL) {
                poolCount++
                lowestPoolY = minOf(lowestPoolY, y)
                assertTrue("the pool stays round the opening: ($x, $y)", abs(x) < 0.07f && y in -0.42f..-0.18f)
            } else {
                runFrontY = minOf(runFrontY, y)
                assertTrue("the run keeps to the midline: $x", abs(x) < 0.05f)
            }
        }
        assertTrue(poolCount > 0)
        val expectFront = BlossomCreampieBuilder.RUN_START_Y - (BlossomCreampieBuilder.RUN_START_Y - BlossomCreampieBuilder.RUN_END_Y) * 0.85f
        assertEquals("the run's leading edge is where it has crept to", expectFront, runFrontY, 1e-4f)
        // Downhill: along its course the skin under the run's centre falls toward the sheet (gravity is -z).
        val top = scene.sampleBodySurfaceZForTest(0f, BlossomCreampieBuilder.RUN_START_Y, s)
        val mid = scene.sampleBodySurfaceZForTest(0f, (BlossomCreampieBuilder.RUN_START_Y + expectFront) * 0.5f, s)
        val end = scene.sampleBodySurfaceZForTest(0f, expectFront, s)
        assertTrue("runs downhill: $top > $mid > $end", top > mid && mid > end)

        // Wiped: gone.
        scene.update(base, includeLithotomyBody = true)
        assertTrue(scene.blossomCreampieMeshes.isEmpty())
    }

    @Test
    fun loadsStackUpToThreeEachAddingMore() {
        assertEquals(1f, BlossomCreampieBuilder.sizeFor(1f), 1e-6f)
        assertTrue(BlossomCreampieBuilder.sizeFor(2f) > 1.15f && BlossomCreampieBuilder.sizeFor(3f) > BlossomCreampieBuilder.sizeFor(2f))
        assertEquals("no more than three", BlossomCreampieBuilder.sizeFor(3f), BlossomCreampieBuilder.sizeFor(5f), 0f)
        assertTrue("but it does not flood", BlossomCreampieBuilder.sizeFor(3f) < 1.5f)
        val scene = VulvaAnatomySceneMesh()
        fun poolSpan(amount: Float): Float {
            scene.update(base.copy(creampieAmount = amount, creampieFront = 0.9f), includeLithotomyBody = true)
            val d = scene.blossomCreampieMeshes[0].vertexData
            var lo = Float.POSITIVE_INFINITY
            var hi = Float.NEGATIVE_INFINITY
            for (v in 0 until 21 * 9) { lo = minOf(lo, d[v * st]); hi = maxOf(hi, d[v * st]) }
            return hi - lo
        }
        val one = poolSpan(0.97f)
        val two = poolSpan(1.94f)
        val three = poolSpan(2.91f)
        assertTrue("more with each load: $one < $two < $three", one < two && two < three)
    }

    @Test
    fun aFreshGushSwellsThePool() {
        val scene = VulvaAnatomySceneMesh()
        fun poolHeight(pulse: Float): Float {
            val s = base.copy(creampieAmount = 0.5f, creampieFront = 0.3f, creampiePulse = pulse)
            scene.update(s, includeLithotomyBody = true)
            val d = scene.blossomCreampieMeshes[0].vertexData
            var h = 0f
            for (v in 0 until 21 * 9) {
                val i = v * st
                h = maxOf(h, d[i + 2] - scene.sampleBodySurfaceZForTest(d[i], d[i + 1], s))
            }
            return h
        }
        val calm = poolHeight(0f)
        val gush = poolHeight(1f)
        assertTrue("gush $gush > calm $calm", gush > calm * 1.2f)
    }
}
