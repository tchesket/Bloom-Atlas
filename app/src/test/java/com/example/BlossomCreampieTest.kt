package com.example

import com.example.ui.components.AllFoursPelvis
import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomCanalToyBuilder
import com.example.ui.components.BlossomCreampieBuilder
import com.example.ui.components.CreampieFlow
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FluidGround
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class BlossomCreampieTest {

    /** Measured along her pelvis as modelled; [BlossomPelvisJointTest] checks it all turns with the pelvis joint. */
    private val base = VulvaDeformationState(vulvaRealism = JOINT_OFF)
    private val st = DynamicGlMesh.FLOATS_PER_VERTEX

    /** Runs one go at 60 frames a second: (amount, front) at the end, and the time the run stopped creeping. */
    private fun simulate(seconds: Float, allFours: Boolean = false): Triple<Float, Float, Float> {
        var amount = 0f
        var front = 0f
        var lastMove = 0f
        var t = 0f
        val dt = 1f / 60f
        while (t < seconds) {
            t += dt
            amount = maxOf(amount, BlossomCreampieBuilder.amountAt(t))
            val next = BlossomCreampieBuilder.advanceFront(front, amount, BlossomCreampieBuilder.pulseAt(t), dt, allFours)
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
        // One load reaches about two thirds of the way; it takes a second load to reach the cleft.
        assertTrue("one load reaches part of the way down: $front", front in 0.6f..0.72f)
        assertTrue("never past what there is to feed it", front <= BlossomCreampieBuilder.reachFor(amount) + 1e-5f)
        assertTrue("two loads reach all the way", BlossomCreampieBuilder.reachFor(1.9f) >= 1f)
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
        assertEquals("the film on her and the flight off her", 2, scene.blossomCreampieMeshes.size)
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
            if (d[i + 9] == BlossomCreampieBuilder.ZONE_SPURT) continue
            val skin = scene.sampleBodySurfaceZForTest(x, y, s)
            assertTrue("never under the skin at ($x, $y): ${z - skin}", z >= skin + 0.002f)
            assertTrue("never floats off it: ${z - skin}", z <= skin + 0.06f)
            if (d[i + 9] == BlossomCreampieBuilder.ZONE_POOL) {
                poolCount++
                lowestPoolY = minOf(lowestPoolY, y)
                assertTrue("the pool stays round the opening: ($x, $y)", abs(x) < 0.07f && y in -0.42f..-0.18f)
            } else if (d[i + 9] == BlossomCreampieBuilder.ZONE_RUN) {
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
    fun loadsStackUpToFiveEachClearlyMoreThanTheLast() {
        assertEquals(1f, BlossomCreampieBuilder.sizeFor(1f), 1e-6f)
        for (k in 1..4) {
            val step = BlossomCreampieBuilder.sizeFor(k + 1f) - BlossomCreampieBuilder.sizeFor(k.toFloat())
            assertTrue("load ${k + 1} reads as clearly more than $k: +$step", step >= 0.4f)
        }
        assertEquals("no more than five", BlossomCreampieBuilder.sizeFor(5f), BlossomCreampieBuilder.sizeFor(7f), 0f)
        assertEquals(5, BlossomCreampieBuilder.MAX_LOADS)
        // From the second load on, one more stream down her buttocks for each load.
        assertEquals(listOf(0, 1, 2, 3, 4), (1..5).map { BlossomCreampieBuilder.branchCount(it * 0.97f) })
        assertTrue("full, the run reaches further", BlossomCreampieBuilder.runEndY(4.9f) < BlossomCreampieBuilder.RUN_END_Y - 0.05f)
        val scene = VulvaAnatomySceneMesh()
        fun poolSpan(amount: Float): Float {
            scene.update(base.copy(creampieAmount = amount, creampieFront = 0.9f), includeLithotomyBody = true)
            val d = scene.blossomCreampieMeshes[0].vertexData
            var lo = Float.POSITIVE_INFINITY
            var hi = Float.NEGATIVE_INFINITY
            for (v in 0 until 21 * 9) { lo = minOf(lo, d[v * st]); hi = maxOf(hi, d[v * st]) }
            return hi - lo
        }
        val spans = (1..5).map { poolSpan(it * 0.97f) }
        for (k in 0 until 4) assertTrue("the pool grows with each load: $spans", spans[k + 1] > spans[k] * 1.08f)
    }

    @Test
    fun fullTheStreamsRunDownHerButtocksOnTheSkin() {
        val scene = VulvaAnatomySceneMesh()
        val s = base.copy(creampieAmount = 4.9f, creampieFront = 1f, creampiePulse = 0.5f, creampiePhase = 1f)
        scene.update(s, includeLithotomyBody = true)
        val d = scene.blossomCreampieMeshes[0].vertexData
        var branchVerts = 0
        var maxOut = 0f
        var lowest = Float.POSITIVE_INFINITY
        for (v in 0 until BlossomCreampieBuilder.VERTEX_COUNT) {
            val i = v * st
            if (d[i + 9] != BlossomCreampieBuilder.ZONE_BRANCH) continue
            branchVerts++
            val x = d[i]; val y = d[i + 1]; val z = d[i + 2]
            assertTrue("finite", x.isFinite() && y.isFinite() && z.isFinite())
            val skin = scene.sampleBodySurfaceZForTest(x, y, s)
            assertTrue("a stream never sinks under the skin at ($x, $y): ${z - skin}", z >= skin + 0.002f)
            assertTrue("nor floats off it: ${z - skin}", z <= skin + 0.06f)
            maxOut = maxOf(maxOut, abs(x))
            lowest = minOf(lowest, y)
        }
        assertEquals(4 * 7 * 30, branchVerts)
        assertTrue("they run out over the cheeks: $maxOut", maxOut > 0.10f)
        assertTrue("and down past the anus: $lowest", lowest < -1.0f)
    }

    @Test
    fun aLoadLeftAloneSeepsOutButAPenisDeepInHerHoldsItIn() {
        fun run(flow: CreampieFlow, seconds: Float, penetration: Float, speed: Float = 0f) {
            var t = 0f
            while (t < seconds) { flow.step(1f / 60f, penetration, speed); t += 1f / 60f }
        }
        val alone = CreampieFlow().apply { beginLoad(); deposit(1f, intoHer = true) }
        run(alone, 60f, 0f)
        assertTrue("left alone it comes out: ${alone.out}", alone.out in 0.9f..1.0001f)

        val held = CreampieFlow().apply { beginLoad(); deposit(1f, intoHer = true) }
        run(held, 30f, 1f)
        assertTrue("deep in her he holds it in: ${held.out}", held.out < 0.3f)
        val before = held.out
        var swell = 0f
        var tb = 0f
        while (tb < 2.6f) { held.step(1f / 60f, if (tb < 0.6f) 0.2f else 0f, 0f); swell = maxOf(swell, held.pulse); tb += 1f / 60f }
        assertTrue("drawn back, a gush comes out: ${held.out - before}", held.out - before > 0.15f)
        assertTrue("and the pool swells with it: $swell", swell > 0.3f)

        val pumped = CreampieFlow().apply { beginLoad(); deposit(1f, intoHer = true) }
        val still = CreampieFlow().apply { beginLoad(); deposit(1f, intoHer = true) }
        run(pumped, 10f, 0.6f, speed = 1.2f)
        run(still, 10f, 0.6f)
        assertTrue("thrusting pumps some out round him: ${pumped.out} > ${still.out}", pumped.out > still.out * 1.5f)
    }

    @Test
    fun fiveLoadsOverflowAndEachLevelEndsDistinct() {
        val full = CreampieFlow()
        repeat(5) { full.beginLoad(); full.deposit(1f, intoHer = true) }
        full.beginLoad()
        assertEquals("capped at five", 5, full.loads)
        var t = 0f
        while (t < 3f) { full.step(1f / 60f, 0f, 0f); t += 1f / 60f }
        assertTrue("five in her pour out fast: ${full.out}", full.out > 1.5f)
        val finals = (1..5).map { n ->
            val f = CreampieFlow()
            repeat(n) { f.beginLoad(); f.deposit(1f, intoHer = true) }
            var tt = 0f
            while (tt < 70f) { f.step(1f / 60f, 0f, 0f); tt += 1f / 60f }
            f.out
        }
        for (n in 1..5) assertEquals("level $n ends near $n: $finals", n.toFloat(), finals[n - 1], 0.12f)
        // A spurt that misses her (the tip out in front of her) lands on her straight away.
        val outside = CreampieFlow()
        outside.deposit(0.4f, intoHer = false)
        assertEquals(0.4f, outside.out, 1e-6f)
        assertEquals(0f, outside.inside, 1e-6f)
    }

    @Test
    fun aSpurtFliesFromTheTipToHerAndADropHangsAfter() {
        val mesh = BlossomCreampieBuilder.createFlightMesh()
        val rest = floatArrayOf(0f, -0.31f, 0.05f)
        fun spurt(t: Float, inside: Boolean) = BlossomCreampieBuilder.Spurt(
            tipX = 0f, tipY = -0.33f, tipZ = 0.30f, dirX = 0f, dirY = 0.14f, dirZ = -0.99f,
            landX = 0f, landY = -0.31f, landZ = 0.05f, inside = inside, t = t,
            spurtTimes = BlossomCanalToyBuilder.THROB_TIMES, spurtSizes = BlossomCanalToyBuilder.SPURT_SHARES
        )
        fun spurtVerts(sp: BlossomCreampieBuilder.Spurt?): List<FloatArray> {
            BlossomCreampieBuilder.updateFlight(mesh, sp, null, FluidGround.ON_BACK, rest)
            val d = mesh.vertexData
            return (0 until BlossomCreampieBuilder.FLIGHT_VERTEX_COUNT).map { it * st }
                .filter { d[it + 9] == BlossomCreampieBuilder.ZONE_SPURT }
                .map { floatArrayOf(d[it], d[it + 1], d[it + 2]) }
        }
        fun spread(vs: List<FloatArray>) = vs.maxOf { it[2] } - vs.minOf { it[2] }
        assertTrue("nothing flies without a spurt", spread(spurtVerts(null)) < 1e-6f)
        val flying = spurtVerts(spurt(0.06f, inside = false))
        assertTrue("a rope spans from the tip toward her: ${spread(flying)}", spread(flying) > 0.08f)
        flying.forEach { v -> assertTrue("between tip and landing: ${v[2]}", v[2] in 0.0f..0.32f && v.all { it.isFinite() }) }
        assertTrue("inside her nothing shows", spread(spurtVerts(spurt(0.06f, inside = true))) < 1e-6f)
        val drop = spurtVerts(spurt(6f, inside = false)).filter { abs(it[2] - 0.30f) < 0.03f }
        assertTrue("a drop hangs at the tip afterwards", drop.size > 20)
        assertTrue("and it is gone after a while", spread(spurtVerts(spurt(25f, inside = false))) < 1e-6f)
    }

    @Test
    fun onAllFoursItRunsDownOverHerClitorisAndDripsToTheTable() {
        // On all fours one load left alone runs all the way to where her skin turns under.
        val (_, oneLoad, _) = simulate(BlossomCreampieBuilder.DURATION_SEC, allFours = true)
        assertTrue("one load reaches the drip point: $oneLoad", oneLoad >= BlossomCreampieBuilder.DRIP_FRONT)

        val scene = VulvaAnatomySceneMesh()
        val pose = base.copy(allFoursMode = true)
        val s = pose.copy(creampieAmount = 1f, creampieFront = 1f, creampiePulse = 0f, creampiePhase = 10f)
        scene.update(s, includeLithotomyBody = true)
        assertEquals(2, scene.blossomCreampieMeshes.size)
        fun height(y: Float, z: Float) = y * BlossomBodyBuilder.ALL_FOURS_UP_Y + z * BlossomBodyBuilder.ALL_FOURS_UP_Z
        fun forward(y: Float, z: Float) = y * BlossomBodyBuilder.ALL_FOURS_FWD_Y + z * BlossomBodyBuilder.ALL_FOURS_FWD_Z

        // The film lies on the skin in its rest shape, and the renderer turns it with her; turned the same way here,
        // the run's centre line goes downhill the whole way, from the opening over her clitoris.
        val film = scene.blossomCreampieMeshes[0].vertexData
        var runRows = 0
        var prevH = Float.POSITIVE_INFINITY
        var firstH = 0f
        for (v in 0 until BlossomCreampieBuilder.VERTEX_COUNT) {
            val i = v * st
            val x = film[i]; val y = film[i + 1]; val z = film[i + 2]
            val skin = scene.sampleBodySurfaceZForTest(x, y, s)
            assertTrue("never under the skin at ($x, $y): ${z - skin}", z >= skin + 0.002f)
            assertTrue("never floats off it: ${z - skin}", z <= skin + 0.06f)
            // The run's centre column, row by row.
            if (film[i + 9] != BlossomCreampieBuilder.ZONE_RUN || film[i + 6] != 0.5f) continue
            val p = AllFoursPelvis.surface(x, y, z)
            val h = height(p[1], p[2])
            if (runRows == 0) firstH = h
            assertTrue("row $runRows runs downhill: $h after $prevH", h <= prevH + 1e-3f)
            prevH = h
            runRows++
        }
        assertEquals(52, runRows)
        assertTrue("it falls a few centimetres down her: ${firstH - prevH}", firstH - prevH > 0.3f)

        // The drip hangs straight down from the run's end, and nothing of it is above her.
        val flight = scene.blossomCreampieMeshes[1]
        fun dripVerts(): List<FloatArray> {
            val d = flight.vertexData
            return (0 until BlossomCreampieBuilder.FLIGHT_VERTEX_COUNT).map { it * st }
                .filter { d[it + 9] == BlossomCreampieBuilder.ZONE_DRIP && d[it + 8] > 0f }
                .map { floatArrayOf(d[it], d[it + 1], d[it + 2]) }
        }
        val hanging = dripVerts()
        assertTrue("a drip hangs from her", hanging.size > 50)
        val top = hanging.maxBy { height(it[1], it[2]) }
        val topH = height(top[1], top[2])
        assertTrue("it hangs from the bottom of her vulva: $topH", topH < firstH)
        for (v in hanging) {
            assertTrue("straight down: ${abs(v[0] - top[0])}", abs(v[0] - top[0]) < 0.05f)
            assertTrue("straight down: ${abs(forward(v[1], v[2]) - forward(top[1], top[2]))}",
                abs(forward(v[1], v[2]) - forward(top[1], top[2])) < 0.05f)
        }

        // A little later a drop has let go and is falling to the table, straight down.
        val period = BlossomCreampieBuilder.dripPeriod(1f)
        scene.update(s.copy(creampiePhase = 10f + period * 0.78f + 0.1f), includeLithotomyBody = true)
        val falling = dripVerts()
        val lowest = falling.minBy { height(it[1], it[2]) }
        assertTrue("a drop falls below her: ${topH - height(lowest[1], lowest[2])}", topH - height(lowest[1], lowest[2]) > 0.3f)
        assertEquals("straight down", forward(top[1], top[2]), forward(lowest[1], lowest[2]), 0.05f)
        falling.forEach { assertTrue("never up: ${height(it[1], it[2])}", height(it[1], it[2]) <= topH + 0.02f) }

        // After a few drops there is a puddle on the table under her.
        scene.update(s.copy(creampiePhase = 10f + period * 3.5f), includeLithotomyBody = true)
        val d = flight.vertexData
        var table = 0
        for (v in 0 until BlossomCreampieBuilder.FLIGHT_VERTEX_COUNT) {
            val i = v * st
            if (d[i + 9] != BlossomCreampieBuilder.ZONE_TABLE || d[i + 8] <= 0f) continue
            table++
            val h = FluidGround.ALL_FOURS.height(d[i + 1], d[i + 2])
            assertTrue("the puddle lies on the table: $h", h in -0.001f..0.03f)
            assertEquals("under the drip", forward(top[1], top[2]), forward(d[i + 1], d[i + 2]), 0.25f)
        }
        assertTrue("a puddle has formed", table > 50)

        // Back on her back: the old course, down the perineum, and no drip.
        scene.update(s.copy(allFoursMode = false, creampiePhase = 40f), includeLithotomyBody = true)
        assertTrue("no drip on her back", dripVerts().isEmpty())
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
// AI Studio sync refresh 2026-12-22
