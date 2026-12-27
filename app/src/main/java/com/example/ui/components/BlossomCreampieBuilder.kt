package com.example.ui.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The "Creampie" action: semen seeping from the vaginal opening.
 *
 * On her back what comes out collects in the lower vestibule and at the fourchette, then runs down the midline over
 * the perineum, past the anus and into the cleft toward the sheet. On all fours her vulva hangs nearly upright,
 * facing back, with the opening above the clitoris, so it collects at the front of the opening, runs down the
 * vestibule over the clitoris to where the skin turns under, and drips from there to the table ([Drip]).
 *
 * Two meshes. The film ([createEmptyMesh]: the pool, the run and the streams) lies on the skin in its rest shape
 * (heights measured from the surface the caller samples), so the renderer carries it through the same pelvis turn
 * as the skin on all fours. The flight ([createFlightMesh]: a spurt's rope and the drop at the tip, the drip, a
 * falling drop and the puddle under her) is built where it is in the pose, falling the pose's way down. Both are
 * drawn as a thick, pearly, translucent liquid.
 *
 * [amount] (0..[MAX_LOADS], about 1 a load) is how much has come out of her so far; [front] (0..1) is how far down
 * its course the run's leading edge has crept; [pulse] (0..1) swells the pool while a gush is pushing out; [phase]
 * (seconds) moves the slow sheen. The more loads, the bigger the pool, the wider and longer the run, and from the
 * second load on, streams branch off it (one more for each load): on her back down over her buttocks below the
 * anus, on all fours down over her labia.
 *
 * A penis coming adds the spurts from its tip ([Spurt]): a rope from the tip to her while it is out of her, and a
 * drop that wells at the tip afterwards.
 */
internal object BlossomCreampieBuilder {

    const val ZONE_POOL = 0f
    const val ZONE_RUN = 1f
    const val ZONE_SPURT = 2f
    const val ZONE_BRANCH = 3f
    const val ZONE_DRIP = 4f
    const val ZONE_TABLE = 5f

    /** The pool's centre, low in the vestibule just inside the fourchette, and the run's course (rest y, units). */
    const val POOL_Y = -0.285f
    const val RUN_START_Y = -0.315f
    const val RUN_END_Y = -0.97f

    /**
     * On all fours: the pool's centre at the front of the opening (its low side then), and the run's course down
     * the vestibule over the clitoris to where the skin turns under, below the hood (rest y, units).
     */
    const val POOL_Y_ALL_FOURS = -0.135f
    const val RUN_START_Y_ALL_FOURS = -0.105f
    const val RUN_END_Y_ALL_FOURS = 0.45f

    /** How much further down the run reaches when she is full (rest y, units, at five loads), on her back and on all fours. */
    private const val RUN_EXTRA_FULL = 0.06f
    private const val RUN_EXTRA_FULL_ALL_FOURS = 0.03f

    /** Height above the skin of the thinnest film, so it never fights the skin for depth. */
    private const val FILM = 0.0028f

    private const val POOL_COLS = 21
    private const val POOL_ROWS = 9
    private const val RUN_COLS = 9
    private const val RUN_ROWS = 52
    private const val BRANCH_COLS = 7
    private const val BRANCH_ROWS = 30
    private const val ROPE_COLS = 9
    private const val ROPE_ROWS = 20
    private const val BEAD_COLS = 11
    private const val BEAD_ROWS = 8
    private const val DRIP_COLS = 9
    private const val DRIP_ROWS = 18
    private const val DROP_COLS = 9
    private const val DROP_ROWS = 7
    private const val TABLE_COLS = 25
    private const val TABLE_ROWS = 5

    /**
     * The streams: where along the full run each leaves it (0..1), which side it runs to, how far out it gets
     * (units across), how long it is (units down) and how much must have come out before it starts. On all fours
     * they keep closer in ([BRANCH_SPREAD_ALL_FOURS] of the way), down the grooves beside the inner labia.
     */
    private val BRANCH_Q = floatArrayOf(0.58f, 0.66f, 0.74f, 0.82f)
    private val BRANCH_SIDE = floatArrayOf(-1f, 1f, 1f, -1f)
    private val BRANCH_SPREAD = floatArrayOf(0.15f, 0.19f, 0.12f, 0.23f)
    private val BRANCH_LEN = floatArrayOf(0.19f, 0.23f, 0.17f, 0.21f)
    private val BRANCH_AT = floatArrayOf(1.45f, 2.45f, 3.35f, 4.2f)
    private const val BRANCH_SPREAD_ALL_FOURS = 0.6f

    /** How long one load takes to seep out on its own (s), and the gushes in it (s from when it was left in her). */
    const val DURATION_SEC = 48f
    private val GUSH_TIMES = floatArrayOf(0.4f, 3.8f, 8.2f, 13.5f, 20.5f, 29f, 39f)
    private val GUSH_SIZES = floatArrayOf(0.26f, 0.20f, 0.15f, 0.12f, 0.10f, 0.08f, 0.06f)

    /** How much of a load left alone in her has come out [t] seconds in (0..~0.97): each gush over about a second. */
    fun amountAt(t: Float): Float {
        var a = 0f
        for (i in GUSH_TIMES.indices) a += GUSH_SIZES[i] * smoothStep(GUSH_TIMES[i], GUSH_TIMES[i] + 1.1f, t)
        return a
    }

    /** How hard a gush is pushing at [t] (0..1): a quick swell and a slower ebb after each one starts. */
    fun pulseAt(t: Float): Float {
        var p = 0f
        for (i in GUSH_TIMES.indices) {
            val d = t - GUSH_TIMES[i]
            if (d < 0f || d > 2.4f) continue
            val w = smoothStep(0f, 0.35f, d) * (1f - smoothStep(0.5f, 2.4f, d))
            p = max(p, w * (0.55f + 1.7f * GUSH_SIZES[i]))
        }
        return p.coerceIn(0f, 1f)
    }

    /**
     * How far down its course the run can reach with [amount] out (0..1): on her back about two thirds for one
     * load, all for two. On all fours it runs down a nearly upright surface, so one load reaches the drip point.
     */
    fun reachFor(amount: Float, allFours: Boolean = false): Float =
        if (allFours) (0.40f + 0.65f * amount).coerceIn(0f, 1f) else (0.12f + 0.55f * amount).coerceIn(0f, 1f)

    /**
     * The run's leading edge after [dt] seconds, from [front]: it creeps down at a few millimetres a second, only
     * as far as there is fluid to feed it, slower as it thins, faster while a gush or an overflow pushes it, and
     * half as fast again on all fours, where it runs straight down.
     */
    fun advanceFront(front: Float, amount: Float, pulse: Float, dt: Float, allFours: Boolean = false): Float {
        val reach = reachFor(amount, allFours)
        if (front >= reach) return front
        val speed = (0.016f + 0.045f * smoothStep(0f, 0.25f, reach - front) + 0.03f * pulse) * if (allFours) 1.5f else 1f
        return min(reach, front + speed * dt)
    }

    /** The film's vertices and indices: the pool, the run and the four streams. */
    val VERTEX_COUNT = POOL_COLS * POOL_ROWS + RUN_COLS * RUN_ROWS + 4 * BRANCH_COLS * BRANCH_ROWS
    val INDEX_COUNT = ((POOL_COLS - 1) * (POOL_ROWS - 1) + (RUN_COLS - 1) * (RUN_ROWS - 1) +
        4 * (BRANCH_COLS - 1) * (BRANCH_ROWS - 1)) * 6

    /** First vertex of each part of the film: the run and the four streams. */
    private val RUN_BASE = POOL_COLS * POOL_ROWS
    private val BRANCH_BASE = RUN_BASE + RUN_COLS * RUN_ROWS

    /** The flight's grids: the rope, the drop at the tip, the drip, a falling drop and the puddle under her. */
    private val FLIGHT_GRIDS = listOf(
        ROPE_COLS to ROPE_ROWS, BEAD_COLS to BEAD_ROWS, DRIP_COLS to DRIP_ROWS, DROP_COLS to DROP_ROWS,
        TABLE_COLS to TABLE_ROWS
    )
    val FLIGHT_VERTEX_COUNT = FLIGHT_GRIDS.sumOf { it.first * it.second }
    private val FLIGHT_INDEX_COUNT = FLIGHT_GRIDS.sumOf { (it.first - 1) * (it.second - 1) } * 6
    private const val ROPE_BASE = 0
    private val BEAD_BASE = ROPE_BASE + ROPE_COLS * ROPE_ROWS
    private val DRIP_BASE = BEAD_BASE + BEAD_COLS * BEAD_ROWS
    private val DROP_BASE = DRIP_BASE + DRIP_COLS * DRIP_ROWS
    private val TABLE_BASE = DROP_BASE + DROP_COLS * DROP_ROWS

    /** The film: the pool, the run and the streams, on the skin. */
    fun createEmptyMesh(): DynamicGlMesh =
        gridMesh(VERTEX_COUNT, INDEX_COUNT, listOf(POOL_COLS to POOL_ROWS, RUN_COLS to RUN_ROWS) + List(4) { BRANCH_COLS to BRANCH_ROWS })

    /** The flight: what is off the skin (the rope, the drops and the puddle under her), built where it is in the pose. */
    fun createFlightMesh(): DynamicGlMesh = gridMesh(FLIGHT_VERTEX_COUNT, FLIGHT_INDEX_COUNT, FLIGHT_GRIDS)

    private fun gridMesh(vertexCount: Int, indexCount: Int, grids: List<Pair<Int, Int>>): DynamicGlMesh {
        val mesh = DynamicGlMesh(vertexCount, indexCount)
        val idx = ShortArray(indexCount)
        var n = 0
        var base = 0
        for ((cols, rows) in grids) {
            for (r in 0 until rows - 1) {
                for (c in 0 until cols - 1) {
                    val i0 = (base + r * cols + c).toShort()
                    val i1 = (base + r * cols + c + 1).toShort()
                    val i2 = (base + (r + 1) * cols + c).toShort()
                    val i3 = (base + (r + 1) * cols + c + 1).toShort()
                    idx[n++] = i0; idx[n++] = i1; idx[n++] = i2
                    idx[n++] = i1; idx[n++] = i3; idx[n++] = i2
                }
            }
            base += cols * rows
        }
        mesh.setIndices(idx)
        return mesh
    }

    /** Most loads that stack up in her at once (a penis can leave up to five, each adding to the last). */
    const val MAX_LOADS = 5

    /**
     * How big the pool and run are for [amount] (up to [MAX_LOADS], about 1 a load): the square root of the first
     * load, then the same step for each one after it, so every extra load reads as clearly more (1, 1.42, 1.84 ...).
     */
    fun sizeFor(amount: Float): Float {
        val a = amount.coerceIn(0f, MAX_LOADS.toFloat())
        return sqrt(min(a, 1f)) + LOAD_STEP * max(0f, a - 1f)
    }

    private const val LOAD_STEP = 0.42f

    /** How far down (rest y) the run's course ends with [amount] out: further once she is full. */
    fun runEndY(amount: Float, allFours: Boolean = false): Float =
        if (allFours) RUN_END_Y_ALL_FOURS + RUN_EXTRA_FULL_ALL_FOURS * smoothStep(1.5f, 4.5f, amount)
        else RUN_END_Y - RUN_EXTRA_FULL * smoothStep(1.5f, 4.5f, amount)

    /** Where the run starts (rest y): below the opening, which is toward her feet on her back and her front on all fours. */
    fun runStartY(allFours: Boolean): Float = if (allFours) RUN_START_Y_ALL_FOURS else RUN_START_Y

    /** Where the run's leading edge is (rest y) with [amount] out and [front] of its course crept. */
    fun runFrontY(amount: Float, front: Float, allFours: Boolean = false): Float {
        val start = runStartY(allFours)
        return start + (runEndY(amount, allFours) - start) * front.coerceIn(0f, 1f)
    }

    /** How many streams branch off the run with [amount] out (each one at least started). */
    fun branchCount(amount: Float): Int = BRANCH_AT.count { amount > it }

    /** Where the run's centre line sits across the midline at [y]: a slight wander, held to the middle in the cleft. */
    fun runCenterX(y: Float): Float {
        val hold = 1f - 0.7f * smoothStep(-0.62f, -0.78f, y)
        return (0.007f * sin(y * 13f + 0.8f) + 0.004f * sin(y * 31f + 2.1f)) * hold
    }

    /**
     * The run's half-width at [q] (0 at the fourchette, 1 at its leading edge) for [amount]: beaded, with a bulb at
     * the front. [course] is the length of its whole course (rest units).
     */
    fun runHalfWidth(q: Float, amount: Float, front: Float, course: Float = RUN_START_Y - RUN_END_Y): Float {
        val a = sizeFor(amount)
        val along = q * front * course
        val beads = 1f + 0.13f * sin(along * 83f + 0.6f) * sin(along * 29f + 1.9f) + 0.05f * sin(along * 211f)
        val bulb = 1f + 0.40f * exp(-((1f - q) / 0.07f).let { it * it }) * smoothStep(0.02f, 0.10f, front)
        return (0.008f + 0.012f * a) * (1f - 0.30f * q / (1f + 0.25f * (a - 1f).coerceAtLeast(0f))) * beads * bulb
    }

    /**
     * A penis coming: where its tip (the opening at its end) is, [tipX]..[tipZ], the way it points ([dirX]..[dirZ],
     * unit, into her), whether the tip is inside her, and [t], seconds since he started to come (each spurt leaves
     * at [spurtTimes] with its share [spurtSizes]). [landX]..[landZ] is where a rope from a tip out of her lands:
     * the opening. All in the pose's space, like the rest of the flight.
     */
    class Spurt(
        val tipX: Float, val tipY: Float, val tipZ: Float,
        val dirX: Float, val dirY: Float, val dirZ: Float,
        val landX: Float, val landY: Float, val landZ: Float,
        val inside: Boolean, val t: Float,
        val spurtTimes: FloatArray, val spurtSizes: FloatArray
    )

    /** How long a spurt's rope takes from tip to her and is gone (s). */
    const val ROPE_SEC = 0.34f

    /** How big the drop at the tip is [t] seconds after he started to come (0..1): wells up, lingers, then drips off. */
    fun beadAt(t: Float): Float = if (t < 0f) 0f else smoothStep(0.3f, 2.2f, t) * (1f - smoothStep(14f, 20f, t))

    /**
     * Dripping off her on all fours, from where the run has reached ([ax]..[az], in the pose, on the film's surface)
     * straight down, for [time] seconds since it started; [amount] is what has come out of her and [pulse] how hard
     * a gush is pushing now.
     */
    class Drip(val ax: Float, val ay: Float, val az: Float, val amount: Float, val pulse: Float, val time: Float)

    /** The run must have crept this far ([front]) before it drips off her on all fours. */
    const val DRIP_FRONT = 0.97f

    /** Seconds between drops at one load (a little quicker with more), and when in each the drop lets go (0..1). */
    private const val DRIP_PERIOD_SEC = 3.2f
    private const val DRIP_LET_GO = 0.78f

    /** Seconds between drops with [amount] out. */
    fun dripPeriod(amount: Float): Float = DRIP_PERIOD_SEC / (0.8f + 0.2f * sizeFor(amount))

    /** How many drops fall in all with [amount] out before what is left just hangs there. */
    fun dropsFor(amount: Float): Int = (4f + 6f * amount.coerceIn(0f, MAX_LOADS.toFloat())).toInt()

    /** How long the strand hangs before a drop lets go (units, longer with more out and while a gush pushes). */
    fun dripLength(amount: Float, pulse: Float): Float =
        (0.06f + 0.10f * (sizeFor(amount) - 1f).coerceAtLeast(0f)) * (1f + 0.35f * pulse.coerceIn(0f, 1f))

    /** The drop at the bottom of the strand when it lets go (radius, units). */
    fun dropRadius(amount: Float): Float = 0.013f + 0.005f * sizeFor(amount)

    /**
     * Builds the film: the pool, the run and the streams on the skin, in its rest shape. [surfaceZ] gives the skin's
     * height at (x, y). On all fours ([allFours]) it runs the other way along the vulva, toward her front. With
     * nothing out the pool collapses to a point inside the opening and the run and streams to nothing.
     */
    fun updateMesh(
        mesh: DynamicGlMesh, amount: Float, front: Float, pulse: Float, phase: Float, allFours: Boolean = false,
        surfaceZ: (Float, Float) -> Float
    ) {
        val d = mesh.vertexData
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val amt = amount.coerceIn(0f, MAX_LOADS.toFloat())
        val a = sizeFor(amt)
        val twoPi = 2f * PI.toFloat()
        // Which way is downhill along her rest-shape midline: toward her feet on her back, her front on all fours.
        val downhill = if (allFours) 1f else -1f

        // The pool: a soft, uneven blob filling the low end of the vestibule and welling over its rim.
        val swell = 1f + 0.28f * pulse
        val prx = (0.018f + 0.020f * a) * swell
        val pry = (0.034f + 0.040f * a) * swell
        val ph = (0.006f + 0.011f * a + 0.007f * pulse) * if (amt > 0.002f) 1f else 0f
        val pcy = (if (allFours) POOL_Y_ALL_FOURS else POOL_Y) + downhill * 0.010f * a
        for (r in 0 until POOL_ROWS) {
            val q = r.toFloat() / (POOL_ROWS - 1)
            for (c in 0 until POOL_COLS) {
                val ang = (c % (POOL_COLS - 1)).toFloat() / (POOL_COLS - 1) * twoPi
                val edge = 1f + 0.10f * sin(ang * 3f + 0.9f + phase * 0.15f) + 0.06f * sin(ang * 5f + 2.3f)
                // Longer downhill, where it spills over the rim.
                val down = if (sin(ang) * downhill > 0f) 1f + 0.35f * abs(sin(ang)) else 1f
                val x = cos(ang) * prx * q * edge
                val y = pcy + sin(ang) * pry * q * edge * down
                val hq = (1f - q * q).coerceAtLeast(0f).toDouble().pow(0.6).toFloat()
                // Like a liquid it fills the groove between the labia to a rounded level set from the floor of the
                // groove (its midline) and thins to a film where the walls rise above that. Toward its rim the level
                // comes back down to the skin, so the rim never stands off where the skin falls away to the side.
                val skin = surfaceZ(x, y)
                val level = skin + (surfaceZ(0f, y) - skin) * smoothStep(0f, 0.35f, hq) + ph * hq
                val z = max(skin + FILM, level)
                val i = (r * POOL_COLS + c) * st
                d[i] = x; d[i + 1] = y; d[i + 2] = z
                d[i + 6] = c.toFloat() / (POOL_COLS - 1); d[i + 7] = q
                d[i + 8] = ((z - skin) / (0.006f + 0.02f * a + 0.006f * pulse)).coerceIn(0f, 1f); d[i + 9] = ZONE_POOL
            }
        }
        computeNormals(d, 0, POOL_COLS, POOL_ROWS, wrapCols = true)

        // The run: a beaded rivulet from below the opening down the midline, its rounded leading edge at [front].
        val f = front.coerceIn(0f, 1f)
        val start = runStartY(allFours)
        val course = abs(runEndY(amt, allFours) - start)
        val len = course * f
        val on = f > 0.002f && amt > 0.002f
        for (r in 0 until RUN_ROWS) {
            val q = r.toFloat() / (RUN_ROWS - 1)
            val y = start + downhill * len * q
            val hw = if (on) runHalfWidth(q, amt, f, course) else 0f
            stripRow(d, RUN_BASE + r * RUN_COLS, RUN_COLS, runCenterX(y), y, hw, q, 0.55f, ZONE_RUN, surfaceZ)
        }
        computeNormals(d, RUN_BASE, RUN_COLS, RUN_ROWS, wrapCols = false)

        // The streams: from the second load on, rivulets leave the run and run on down and out (on her back over
        // her buttocks below the anus, on all fours down beside the inner labia), each creeping on as more comes out.
        val spread = if (allFours) BRANCH_SPREAD_ALL_FOURS else 1f
        for (b in 0 until 4) {
            val q0 = BRANCH_Q[b]
            val g = if (on) {
                ((amt - BRANCH_AT[b]) / 0.7f).coerceIn(0f, 1f) * smoothStep(q0, min(1f, q0 + 0.08f), f)
            } else 0f
            val y0 = start + downhill * course * q0
            val x0 = runCenterX(y0)
            val base = BRANCH_BASE + b * BRANCH_COLS * BRANCH_ROWS
            val bl = BRANCH_LEN[b] * g
            for (r in 0 until BRANCH_ROWS) {
                val q = r.toFloat() / (BRANCH_ROWS - 1)
                val tq = q * g
                val y = y0 + downhill * BRANCH_LEN[b] * tq
                val out = 1f - (1f - tq) * (1f - tq)
                val x = x0 + BRANCH_SIDE[b] * BRANCH_SPREAD[b] * spread * out + 0.006f * sin(tq * 17f + b * 1.7f)
                val along = q * bl
                val beads = 1f + 0.14f * sin(along * 91f + b) * sin(along * 33f + 0.4f * b)
                val bulb = 1f + 0.45f * exp(-((1f - q) / 0.09f).let { it * it }) * smoothStep(0.02f, 0.12f, g)
                val hw = if (g > 0.002f) (0.0055f + 0.0035f * a) * (1f - 0.35f * q) * beads * bulb else 0f
                stripRow(d, base + r * BRANCH_COLS, BRANCH_COLS, x, y, hw, q, 0.6f, ZONE_BRANCH, surfaceZ, lift = 0.0015f)
            }
            computeNormals(d, base, BRANCH_COLS, BRANCH_ROWS, wrapCols = false)
        }
        mesh.commitVertices()
    }

    /** Where the drip hangs from, in rest shape (x, y, z): the bottom of the run's rounded leading edge, on the film. */
    fun dripAnchorRest(amount: Float, front: Float, allFours: Boolean, surfaceZ: (Float, Float) -> Float): FloatArray {
        val amt = amount.coerceIn(0f, MAX_LOADS.toFloat())
        val y = runFrontY(amt, front, allFours)
        val x = runCenterX(y)
        val start = runStartY(allFours)
        val thick = runHalfWidth(1f, amt, front, abs(runEndY(amt, allFours) - start)) * 0.55f * 0.3f
        return floatArrayOf(x, y, surfaceZ(x, y) + FILM + thick)
    }

    /**
     * One row across a rivulet centred at ([cx], [y]) with half-width [hw]: the skin across it fitted from three
     * samples, a rounded profile [thickK] times its width high, rounded closed at its leading edge. [lift] raises it
     * a little more where the skin curves sharply across it (over the buttocks), so the fit never dips under it.
     */
    private fun stripRow(
        d: FloatArray, base: Int, cols: Int, cx: Float, y: Float, hw: Float, q: Float, thickK: Float, zone: Float,
        surfaceZ: (Float, Float) -> Float, lift: Float = 0f
    ) {
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val tip = sqrt((1f - smoothStep(0.90f, 1f, q)).coerceAtLeast(0f)).coerceAtLeast(0.08f)
        val w = hw * tip
        val thick = w * thickK
        val s0 = surfaceZ(cx - w, y)
        val s1 = surfaceZ(cx, y)
        val s2 = surfaceZ(cx + w, y)
        for (c in 0 until cols) {
            val u = c.toFloat() / (cols - 1) * 2f - 1f
            val skin = s1 + 0.5f * u * (s2 - s0) + 0.5f * u * u * (s2 + s0 - 2f * s1)
            val hProfile = (1f - u * u).coerceAtLeast(0f).toDouble().pow(0.7).toFloat()
            val i = (base + c) * st
            d[i] = cx + w * u; d[i + 1] = y; d[i + 2] = skin + FILM + lift + thick * hProfile
            d[i + 6] = (u + 1f) * 0.5f; d[i + 7] = q
            d[i + 8] = (hProfile * min(1f, thick / 0.012f)).coerceIn(0f, 1f); d[i + 9] = zone
        }
    }

    /**
     * Builds the flight, where it is in the pose: the spurt's rope (while one flies from a tip out of her) and the
     * drop at the tip, and on all fours the [drip] off her, a drop falling from it and the puddle it leaves on
     * [ground]. What is not showing collapses to [rest] (a point at the opening, so it never shows).
     */
    fun updateFlight(mesh: DynamicGlMesh, spurt: Spurt?, drip: Drip?, ground: FluidGround, rest: FloatArray) {
        val d = mesh.vertexData
        buildSpurt(d, spurt, ground, rest)
        buildDrip(d, drip, ground, rest)
        mesh.commitVertices()
    }

    private fun collapse(d: FloatArray, base: Int, count: Int, rest: FloatArray, zone: Float) {
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        for (v in 0 until count) {
            val i = (base + v) * st
            d[i] = rest[0]; d[i + 1] = rest[1]; d[i + 2] = rest[2]
            d[i + 3] = 0f; d[i + 4] = 0f; d[i + 5] = 1f
            d[i + 6] = 0f; d[i + 7] = 0f; d[i + 8] = 0f; d[i + 9] = zone
        }
    }

    /** The spurt's rope (while one flies from a tip out of her) and the drop at the tip; else collapsed away. */
    private fun buildSpurt(d: FloatArray, sp: Spurt?, ground: FluidGround, rest: FloatArray) {
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val gy = ground.downY
        val gz = ground.downZ
        // The rope: the latest spurt still in the air, only while the tip is out of her.
        var k = -1
        if (sp != null && !sp.inside && sp.t >= 0f) {
            for (i in sp.spurtTimes.indices) if (sp.t >= sp.spurtTimes[i] && sp.t - sp.spurtTimes[i] < ROPE_SEC) k = i
        }
        if (k < 0 || sp == null) {
            collapse(d, ROPE_BASE, ROPE_COLS * ROPE_ROWS, rest, ZONE_SPURT)
        } else {
            val age = sp.t - sp.spurtTimes[k]
            val size = sp.spurtSizes[k]
            // The head flies to her in a tenth of a second; the tail leaves the tip a little after and follows it.
            val head = smoothStep(0f, 0.10f, age)
            val tail = smoothStep(0.08f + 0.10f * size, ROPE_SEC, age)
            val r0 = 0.0042f * sqrt(size.coerceIn(0.1f, 1f))
            val ex = sp.landX - sp.tipX
            val ey = sp.landY - sp.tipY
            val ez = sp.landZ - sp.tipZ
            val span = sqrt(ex * ex + ey * ey + ez * ez).coerceAtLeast(1e-4f)
            // A frame round the course for the tube's ring.
            var ux = ey * 0f - ez * 1f
            var uy = ez * 0f - ex * 0f
            var uz = ex * 1f - ey * 0f
            var ul = sqrt(ux * ux + uy * uy + uz * uz)
            if (ul < 1e-5f) { ux = 1f; uy = 0f; uz = 0f; ul = 1f }
            ux /= ul; uy /= ul; uz /= ul
            val tx = ex / span; val ty = ey / span; val tz = ez / span
            val vx = ty * uz - tz * uy; val vy = tz * ux - tx * uz; val vz = tx * uy - ty * ux
            val twoPi = 2f * PI.toFloat()
            for (r in 0 until ROPE_ROWS) {
                val q = r.toFloat() / (ROPE_ROWS - 1)
                val s = tail + (head - tail) * q
                // It sags a little under its own weight on the way, the pose's way down.
                val sag = 0.25f * span * s * (1f - s) * smoothStep(0f, 0.2f, age)
                val px = sp.tipX + ex * s
                val py = sp.tipY + ey * s + gy * sag
                val pz = sp.tipZ + ez * s + gz * sag
                // Thicker at the head, thinning toward the tail; a bead or two along it.
                val rr = r0 * (0.55f + 0.45f * q) * (1f + 0.25f * sin(q * 19f + k * 2.3f)) *
                    (if (r == 0 || r == ROPE_ROWS - 1) 0.15f else 1f) * smoothStep(0f, 0.02f, head - tail)
                for (c in 0 until ROPE_COLS) {
                    val th = c.toFloat() / (ROPE_COLS - 1) * twoPi
                    val nx = cos(th) * ux + sin(th) * vx
                    val ny = cos(th) * uy + sin(th) * vy
                    val nz = cos(th) * uz + sin(th) * vz
                    val i = (ROPE_BASE + r * ROPE_COLS + c) * st
                    d[i] = px + nx * rr; d[i + 1] = py + ny * rr; d[i + 2] = pz + nz * rr
                    d[i + 3] = nx; d[i + 4] = ny; d[i + 5] = nz
                    d[i + 6] = c.toFloat() / (ROPE_COLS - 1); d[i + 7] = q
                    d[i + 8] = 0.95f; d[i + 9] = ZONE_SPURT
                }
            }
        }
        // The drop: wells at the tip after he comes and hangs from it while it is out of her.
        val bead = if (sp != null && !sp.inside) beadAt(sp.t) else 0f
        if (sp == null || bead <= 0.01f) {
            collapse(d, BEAD_BASE, BEAD_COLS * BEAD_ROWS, rest, ZONE_SPURT)
            return
        }
        val rb = 0.0030f + 0.0042f * bead
        val hang = 1f + 0.9f * smoothStep(4f, 12f, sp.t)
        val cx = sp.tipX + sp.dirX * rb * 0.35f
        val cy = sp.tipY + sp.dirY * rb * 0.35f + gy * rb * 0.55f * hang
        val cz = sp.tipZ + sp.dirZ * rb * 0.35f + gz * rb * 0.55f * hang
        // Its frame: w straight up, v square to it and to x.
        val wy = -gy; val wz = -gz
        val vy = wz; val vz = -wy
        val twoPi = 2f * PI.toFloat()
        for (r in 0 until BEAD_ROWS) {
            val q = r.toFloat() / (BEAD_ROWS - 1)
            val phi = q * PI.toFloat()
            for (c in 0 until BEAD_COLS) {
                val th = c.toFloat() / (BEAD_COLS - 1) * twoPi
                val nu = sin(phi) * cos(th)
                val nv = sin(phi) * sin(th)
                val nw = cos(phi)
                // Pear-shaped: drawn out downward as it hangs.
                val ws = if (nw < 0f) hang else 1f
                val ny = nv * vy + nw * wy
                val nz = nv * vz + nw * wz
                val i = (BEAD_BASE + r * BEAD_COLS + c) * st
                d[i] = cx + nu * rb; d[i + 1] = cy + (nv * vy + nw * ws * wy) * rb; d[i + 2] = cz + (nv * vz + nw * ws * wz) * rb
                d[i + 3] = nu; d[i + 4] = ny; d[i + 5] = nz
                d[i + 6] = c.toFloat() / (BEAD_COLS - 1); d[i + 7] = q
                d[i + 8] = 0.9f; d[i + 9] = ZONE_SPURT
            }
        }
    }

    /**
     * The drip on all fours: a strand hanging straight down from the run's leading edge with a drop swelling at its
     * end, which lets go every [dripPeriod] seconds and falls to [ground], leaving a growing puddle under her. Once
     * the [dropsFor] drops are spent, a short strand and a small drop are left hanging.
     */
    private fun buildDrip(d: FloatArray, drip: Drip?, ground: FluidGround, rest: FloatArray) {
        if (drip == null || drip.amount <= 0.002f) {
            collapse(d, DRIP_BASE, DRIP_COLS * DRIP_ROWS, rest, ZONE_DRIP)
            collapse(d, DROP_BASE, DROP_COLS * DROP_ROWS, rest, ZONE_DRIP)
            collapse(d, TABLE_BASE, TABLE_COLS * TABLE_ROWS, rest, ZONE_TABLE)
            return
        }
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val gy = ground.downY
        val gz = ground.downZ
        val a = sizeFor(drip.amount)
        val period = dripPeriod(drip.amount)
        val total = dropsFor(drip.amount)
        val lMax = dripLength(drip.amount, drip.pulse)
        val rDrop = dropRadius(drip.amount)
        val stub = 0.25f * lMax
        val t = drip.time.coerceAtLeast(0f)
        val cycles = t / period
        val k = floor(cycles).toInt()
        val c = cycles - k
        val spent = k >= total
        // Where the strand is in its cycle: growing toward the drop letting go, then snapped back to a stub.
        val grow = if (spent) 0f else smoothStep(0f, DRIP_LET_GO, c).pow(0.8f)
        val length = if (spent) stub else if (c < DRIP_LET_GO) stub + (lMax - stub) * grow else stub
        val bulb = rDrop * if (spent) 0.6f else if (c < DRIP_LET_GO) 0.5f + 0.5f * grow else 0.5f
        // How far the anchor is above the ground, and so how long a drop takes to fall to it.
        val fall = (ground.height(drip.ay, drip.az) - lMax - rDrop).coerceAtLeast(0.01f)
        val tHit = sqrt(2f * fall / 89f)
        val falling = !spent && c >= DRIP_LET_GO && (c - DRIP_LET_GO) * period < tHit
        val landed = min(total, k + if (!spent && c >= DRIP_LET_GO && (c - DRIP_LET_GO) * period >= tHit) 1 else 0)

        // The strand and its drop: a surface of revolution round the line straight down from the anchor.
        val rTop = 0.010f + 0.004f * a
        val rNeck = 0.0040f
        val sc = length + bulb
        val sEnd = length + 2f * bulb
        fun radius(s: Float): Float {
            val strand = if (s <= sc) rTop + (rNeck - rTop) * smoothStep(0f, sc, s).pow(0.6f) else 0f
            val ds = s - sc
            val ball = sqrt((bulb * bulb - ds * ds).coerceAtLeast(0f))
            return max(strand, ball)
        }
        // Ring frame round down: x, and v square to it and to down.
        val vy = gz
        val vz = -gy
        val twoPi = 2f * PI.toFloat()
        for (r in 0 until DRIP_ROWS) {
            val q = r.toFloat() / (DRIP_ROWS - 1)
            val s = sEnd * q
            val rr = if (r == DRIP_ROWS - 1) 0f else radius(s)
            val e = sEnd * 0.01f + 1e-5f
            val slope = (radius(s + e) - radius((s - e).coerceAtLeast(0f))) / (s + e - (s - e).coerceAtLeast(0f))
            val py = drip.ay + gy * s
            val pz = drip.az + gz * s
            val nl = 1f / sqrt(1f + slope * slope)
            for (cc in 0 until DRIP_COLS) {
                val th = cc.toFloat() / (DRIP_COLS - 1) * twoPi
                val ca = cos(th)
                val sa = sin(th)
                val i = (DRIP_BASE + r * DRIP_COLS + cc) * st
                d[i] = drip.ax + rr * ca; d[i + 1] = py + rr * sa * vy; d[i + 2] = pz + rr * sa * vz
                // Outward from the axis, tipped back up the axis where the profile widens downward.
                d[i + 3] = ca * nl; d[i + 4] = (sa * vy - slope * gy) * nl; d[i + 5] = (sa * vz - slope * gz) * nl
                d[i + 6] = cc.toFloat() / (DRIP_COLS - 1); d[i + 7] = q
                d[i + 8] = 0.9f; d[i + 9] = ZONE_DRIP
            }
        }

        // A drop on its way down, from where the strand's end was when it let go.
        if (!falling) {
            collapse(d, DROP_BASE, DROP_COLS * DROP_ROWS, rest, ZONE_DRIP)
        } else {
            val tf = (c - DRIP_LET_GO) * period
            val sDrop = lMax + rDrop + 0.5f * 89f * tf * tf
            val cy = drip.ay + gy * sDrop
            val cz = drip.az + gz * sDrop
            val rd = rDrop * 0.92f
            for (r in 0 until DROP_ROWS) {
                val q = r.toFloat() / (DROP_ROWS - 1)
                val phi = q * PI.toFloat()
                for (cc in 0 until DROP_COLS) {
                    val th = cc.toFloat() / (DROP_COLS - 1) * twoPi
                    val nu = sin(phi) * cos(th)
                    val nv = sin(phi) * sin(th)
                    val nd = -cos(phi)
                    // A little drawn out along its fall.
                    val ds = 1.15f
                    val i = (DROP_BASE + r * DROP_COLS + cc) * st
                    d[i] = drip.ax + nu * rd
                    d[i + 1] = cy + (nv * vy + nd * ds * gy) * rd
                    d[i + 2] = cz + (nv * vz + nd * ds * gz) * rd
                    d[i + 3] = nu; d[i + 4] = nv * vy + nd * gy; d[i + 5] = nv * vz + nd * gz
                    d[i + 6] = cc.toFloat() / (DROP_COLS - 1); d[i + 7] = q
                    d[i + 8] = 0.95f; d[i + 9] = ZONE_DRIP
                }
            }
        }

        // The puddle the drops leave on the ground straight below the anchor, spreading with each one.
        if (landed <= 0) {
            collapse(d, TABLE_BASE, TABLE_COLS * TABLE_ROWS, rest, ZONE_TABLE)
            return
        }
        val pr = min(0.30f, 0.035f * sqrt(landed.toFloat()) * (rDrop / 0.018f).pow(1.5f))
        val h0 = ground.height(drip.ay, drip.az)
        val py0 = drip.ay + gy * h0
        for (r in 0 until TABLE_ROWS) {
            val q = r.toFloat() / (TABLE_ROWS - 1)
            for (cc in 0 until TABLE_COLS) {
                val th = (cc % (TABLE_COLS - 1)).toFloat() / (TABLE_COLS - 1) * twoPi
                val edge = 1f + 0.16f * sin(th * 3f + 0.7f + landed * 0.9f) + 0.09f * sin(th * 5f + 2.1f)
                val x = drip.ax + pr * q * edge * cos(th)
                val y = py0 + pr * q * edge * sin(th) * ground.alongY
                // A thick blob, domed, thinning to a film at its rim.
                val film = 0.003f + 0.012f * (1f - q * q) * min(1f, pr / 0.08f)
                val i = (TABLE_BASE + r * TABLE_COLS + cc) * st
                d[i] = x; d[i + 1] = y - film * gy; d[i + 2] = ground.surfaceZ(y) - film * gz
                d[i + 3] = 0f; d[i + 4] = -gy; d[i + 5] = -gz
                d[i + 6] = cc.toFloat() / (TABLE_COLS - 1); d[i + 7] = q
                d[i + 8] = (0.85f * (1f - q * q)).coerceIn(0f, 1f); d[i + 9] = ZONE_TABLE
            }
        }
    }

    /** Smooth normals across a [cols] x [rows] grid from its positions, turned to face up off the skin (+z). */
    private fun computeNormals(d: FloatArray, base: Int, cols: Int, rows: Int, wrapCols: Boolean) {
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        fun p(r: Int, c: Int, k: Int) = d[(base + r * cols + c) * st + k]
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val c0: Int
                val c1: Int
                if (wrapCols) {
                    c0 = if (c == 0) cols - 2 else c - 1
                    c1 = if (c == cols - 1) 1 else c + 1
                } else {
                    c0 = max(c - 1, 0); c1 = min(c + 1, cols - 1)
                }
                val r0 = max(r - 1, 0)
                val r1 = min(r + 1, rows - 1)
                val ux = p(r, c1, 0) - p(r, c0, 0); val uy = p(r, c1, 1) - p(r, c0, 1); val uz = p(r, c1, 2) - p(r, c0, 2)
                val vx = p(r1, c, 0) - p(r0, c, 0); val vy = p(r1, c, 1) - p(r0, c, 1); val vz = p(r1, c, 2) - p(r0, c, 2)
                var nx = uy * vz - uz * vy
                var ny = uz * vx - ux * vz
                var nz = ux * vy - uy * vx
                var l = sqrt(nx * nx + ny * ny + nz * nz)
                if (l < 1e-9f) { nx = 0f; ny = 0f; nz = 1f; l = 1f }
                if (nz < 0f) l = -l
                val i = (base + r * cols + c) * st
                d[i + 3] = nx / l; d[i + 4] = ny / l; d[i + 5] = nz / l
            }
        }
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

/**
 * Where the semen is: [inside] her (loads) and [out] on her skin (loads, what the pool, run and streams show).
 *
 * Left alone it seeps out of her in gushes that get smaller (the [BlossomCreampieBuilder.pulseAt] schedule from the
 * last load). A penis in her holds most of it in, the deeper the more: only a little leaks round the shaft, his
 * thrusts pump some out, and drawing him back lets a gush go. More than she can hold pours straight out, so five
 * loads in her overflow fast. [pulse] (0..1) is how hard it is pushing out now, for the pool's swell.
 */
internal class CreampieFlow {
    var inside = 0f
        private set
    var out = 0f
        private set
    var loads = 0
        private set
    var pulse = 0f
        private set
    private var sinceLoadSec = 99f
    private var lastOpen = 1f
    private var gush = 0f

    /** A new load starts: [loads] goes up (it is the count that the cap of [BlossomCreampieBuilder.MAX_LOADS] counts). */
    fun beginLoad() {
        loads = min(BlossomCreampieBuilder.MAX_LOADS, loads + 1)
        sinceLoadSec = 0f
    }

    /** [amount] of semen (loads) left in her when [intoHer], else landing on her at the opening. */
    fun deposit(amount: Float, intoHer: Boolean) {
        if (amount <= 0f) return
        if (intoHer) inside += amount else out += amount
    }

    /** How open her opening is to let it out with [penetration] (0..1) of a penis in her: 1 empty, 0.08 deep. */
    fun openness(penetration: Float): Float = 1f - 0.92f * smoothStep(0f, 0.35f, penetration)

    /** How much she holds before it pours out (loads), less with a penis taking up the room. */
    fun capacity(penetration: Float): Float = 3.2f - 1.6f * penetration.coerceIn(0f, 1f)

    /** Moves it on [dt] seconds with [penetration] (0..1) of a penis in her moving at [speed] (insertion/s). */
    fun step(dt: Float, penetration: Float, speed: Float) {
        sinceLoadSec += dt
        val open = openness(penetration)
        if (open - lastOpen > 0.01f) gush = min(1f, gush + (open - lastOpen) * 2.2f * min(1f, inside))
        lastOpen = open
        gush *= exp(-dt / 0.9f)
        val contraction = BlossomCreampieBuilder.pulseAt(sinceLoadSec)
        val over = max(0f, inside - capacity(penetration))
        val pump = 0.12f * abs(speed) * inside * (1f - open)
        val rate = inside * (0.045f + 0.30f * contraction + 0.8f * gush) * open + 0.9f * over + pump
        val flow = min(inside, rate * dt)
        inside -= flow
        out += flow
        val target = (contraction * open + gush + 0.6f * min(1f, over) + min(0.5f, pump * 2f)).coerceIn(0f, 1f) *
            smoothStep(0f, 0.15f, inside + 0.05f * out)
        pulse += (target - pulse) * min(1f, dt * 6f)
    }

    /** Wiped away: nothing left in her or on her. */
    fun clear() {
        inside = 0f; out = 0f; loads = 0; pulse = 0f; sinceLoadSec = 99f; lastOpen = 1f; gush = 0f
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
// AI Studio sync refresh 2026-12-22
