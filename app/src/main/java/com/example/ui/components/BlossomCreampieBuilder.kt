package com.example.ui.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The "Creampie" action: semen seeping from the vaginal opening.
 *
 * She lies on her back, so what comes out collects in the lower vestibule and at the fourchette, then runs down the
 * midline over the perineum, past the anus and into the cleft toward the sheet. The pool and the run sit on the skin
 * (their heights are measured from the surface the caller samples), drawn as a thick, pearly, translucent liquid.
 *
 * [amount] (0..[MAX_LOADS], about 1 a load) is how much has come out of her so far; [front] (0..1) is how far down
 * its course the run's leading edge has crept; [pulse] (0..1) swells the pool while a gush is pushing out; [phase]
 * (seconds) moves the slow sheen. The more loads, the bigger the pool, the wider and longer the run, and from the
 * second load on, streams branch off it below the anus and run down over her buttocks (one more for each load).
 *
 * A penis coming adds the spurts from its tip ([Spurt]): a rope from the tip to her while it is out in front of her,
 * and a drop that wells at the tip afterwards.
 */
internal object BlossomCreampieBuilder {

    const val ZONE_POOL = 0f
    const val ZONE_RUN = 1f
    const val ZONE_SPURT = 2f
    const val ZONE_BRANCH = 3f

    /** The pool's centre, low in the vestibule just inside the fourchette, and the run's course (rest y, units). */
    const val POOL_Y = -0.285f
    const val RUN_START_Y = -0.315f
    const val RUN_END_Y = -0.97f

    /** How much further down the run reaches when she is full (rest y, units, at five loads). */
    private const val RUN_EXTRA_FULL = 0.06f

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

    /**
     * The streams down her buttocks: where along the full run each leaves it (0..1), which side it runs to, how far
     * out it gets (units across), how long it is (units down) and how much must have come out before it starts.
     */
    private val BRANCH_Q = floatArrayOf(0.58f, 0.66f, 0.74f, 0.82f)
    private val BRANCH_SIDE = floatArrayOf(-1f, 1f, 1f, -1f)
    private val BRANCH_SPREAD = floatArrayOf(0.15f, 0.19f, 0.12f, 0.23f)
    private val BRANCH_LEN = floatArrayOf(0.19f, 0.23f, 0.17f, 0.21f)
    private val BRANCH_AT = floatArrayOf(1.45f, 2.45f, 3.35f, 4.2f)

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

    /** How far down its course the run can reach with [amount] out (0..1): about two thirds for one load, all for two. */
    fun reachFor(amount: Float): Float = (0.12f + 0.55f * amount).coerceIn(0f, 1f)

    /**
     * The run's leading edge after [dt] seconds, from [front]: it creeps down at a few millimetres a second, only
     * as far as there is fluid to feed it, slower as it thins, faster while a gush or an overflow pushes it.
     */
    fun advanceFront(front: Float, amount: Float, pulse: Float, dt: Float): Float {
        val reach = reachFor(amount)
        if (front >= reach) return front
        val speed = 0.016f + 0.045f * smoothStep(0f, 0.25f, reach - front) + 0.03f * pulse
        return min(reach, front + speed * dt)
    }

    val VERTEX_COUNT = POOL_COLS * POOL_ROWS + RUN_COLS * RUN_ROWS + 4 * BRANCH_COLS * BRANCH_ROWS +
        ROPE_COLS * ROPE_ROWS + BEAD_COLS * BEAD_ROWS
    val INDEX_COUNT = ((POOL_COLS - 1) * (POOL_ROWS - 1) + (RUN_COLS - 1) * (RUN_ROWS - 1) +
        4 * (BRANCH_COLS - 1) * (BRANCH_ROWS - 1) + (ROPE_COLS - 1) * (ROPE_ROWS - 1) + (BEAD_COLS - 1) * (BEAD_ROWS - 1)) * 6

    /** First vertex of each part: the run, the four streams, the rope and the drop. */
    private val RUN_BASE = POOL_COLS * POOL_ROWS
    private val BRANCH_BASE = RUN_BASE + RUN_COLS * RUN_ROWS
    private val ROPE_BASE = BRANCH_BASE + 4 * BRANCH_COLS * BRANCH_ROWS
    private val BEAD_BASE = ROPE_BASE + ROPE_COLS * ROPE_ROWS

    fun createEmptyMesh(): DynamicGlMesh {
        val mesh = DynamicGlMesh(VERTEX_COUNT, INDEX_COUNT)
        val idx = ShortArray(INDEX_COUNT)
        var n = 0
        var base = 0
        val grids = listOf(POOL_COLS to POOL_ROWS, RUN_COLS to RUN_ROWS) + List(4) { BRANCH_COLS to BRANCH_ROWS } +
            listOf(ROPE_COLS to ROPE_ROWS, BEAD_COLS to BEAD_ROWS)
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
    fun runEndY(amount: Float): Float = RUN_END_Y - RUN_EXTRA_FULL * smoothStep(1.5f, 4.5f, amount)

    /** How many streams run down her buttocks with [amount] out (each one at least started). */
    fun branchCount(amount: Float): Int = BRANCH_AT.count { amount > it }

    /** Where the run's centre line sits across the midline at [y]: a slight wander, held to the middle in the cleft. */
    fun runCenterX(y: Float): Float {
        val hold = 1f - 0.7f * smoothStep(-0.62f, -0.78f, y)
        return (0.007f * sin(y * 13f + 0.8f) + 0.004f * sin(y * 31f + 2.1f)) * hold
    }

    /** The run's half-width at [q] (0 at the fourchette, 1 at its leading edge) for [amount]: beaded, with a bulb at the front. */
    fun runHalfWidth(q: Float, amount: Float, front: Float): Float {
        val a = sizeFor(amount)
        val along = q * front * (RUN_START_Y - RUN_END_Y)
        val beads = 1f + 0.13f * sin(along * 83f + 0.6f) * sin(along * 29f + 1.9f) + 0.05f * sin(along * 211f)
        val bulb = 1f + 0.40f * exp(-((1f - q) / 0.07f).let { it * it }) * smoothStep(0.02f, 0.10f, front)
        return (0.008f + 0.012f * a) * (1f - 0.30f * q / (1f + 0.25f * (a - 1f).coerceAtLeast(0f))) * beads * bulb
    }

    /**
     * A penis coming: where its tip (the opening at its end) is, [tipX]..[tipZ], the way it points ([dirX]..[dirZ],
     * unit, into her), whether the tip is inside her, and [t], seconds since he started to come (each spurt leaves
     * at [spurtTimes] with its share [spurtSizes]). [landX]..[landZ] is where a rope from a tip out in front of her
     * lands: the opening.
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
     * Builds the pool, the run and the streams on the skin, and any spurt. [surfaceZ] gives the skin's height at
     * (x, y). With nothing out the pool collapses to a point inside the opening and the run and streams to nothing.
     */
    fun updateMesh(
        mesh: DynamicGlMesh, amount: Float, front: Float, pulse: Float, phase: Float,
        spurt: Spurt? = null, surfaceZ: (Float, Float) -> Float
    ) {
        val d = mesh.vertexData
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val amt = amount.coerceIn(0f, MAX_LOADS.toFloat())
        val a = sizeFor(amt)
        val twoPi = 2f * PI.toFloat()

        // The pool: a soft, uneven blob filling the bottom of the vestibule and welling over the fourchette.
        val swell = 1f + 0.28f * pulse
        val prx = (0.018f + 0.020f * a) * swell
        val pry = (0.034f + 0.040f * a) * swell
        val ph = (0.006f + 0.011f * a + 0.007f * pulse) * if (amt > 0.002f) 1f else 0f
        val pcy = POOL_Y - 0.010f * a
        for (r in 0 until POOL_ROWS) {
            val q = r.toFloat() / (POOL_ROWS - 1)
            for (c in 0 until POOL_COLS) {
                val ang = (c % (POOL_COLS - 1)).toFloat() / (POOL_COLS - 1) * twoPi
                val edge = 1f + 0.10f * sin(ang * 3f + 0.9f + phase * 0.15f) + 0.06f * sin(ang * 5f + 2.3f)
                // Longer toward her feet, where it spills over the fourchette.
                val down = if (sin(ang) < 0f) 1f + 0.35f * -sin(ang) else 1f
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

        // The run: a beaded rivulet from the fourchette down the midline, its rounded leading edge at [front].
        val f = front.coerceIn(0f, 1f)
        val endY = runEndY(amt)
        val len = (RUN_START_Y - endY) * f
        val on = f > 0.002f && amt > 0.002f
        for (r in 0 until RUN_ROWS) {
            val q = r.toFloat() / (RUN_ROWS - 1)
            val y = RUN_START_Y - len * q
            val hw = if (on) runHalfWidth(q, amt, f) else 0f
            stripRow(d, RUN_BASE + r * RUN_COLS, RUN_COLS, runCenterX(y), y, hw, q, 0.55f, ZONE_RUN, surfaceZ)
        }
        computeNormals(d, RUN_BASE, RUN_COLS, RUN_ROWS, wrapCols = false)

        // The streams: from the second load on, rivulets leave the run below the anus and run down and out over
        // her buttocks, each creeping out as more comes out of her.
        val fullLen = RUN_START_Y - endY
        for (b in 0 until 4) {
            val q0 = BRANCH_Q[b]
            val g = if (on) {
                ((amt - BRANCH_AT[b]) / 0.7f).coerceIn(0f, 1f) * smoothStep(q0, min(1f, q0 + 0.08f), f)
            } else 0f
            val y0 = RUN_START_Y - fullLen * q0
            val x0 = runCenterX(y0)
            val base = BRANCH_BASE + b * BRANCH_COLS * BRANCH_ROWS
            val bl = BRANCH_LEN[b] * g
            for (r in 0 until BRANCH_ROWS) {
                val q = r.toFloat() / (BRANCH_ROWS - 1)
                val tq = q * g
                val y = y0 - BRANCH_LEN[b] * tq
                val out = 1f - (1f - tq) * (1f - tq)
                val x = x0 + BRANCH_SIDE[b] * BRANCH_SPREAD[b] * out + 0.006f * sin(tq * 17f + b * 1.7f)
                val along = q * bl
                val beads = 1f + 0.14f * sin(along * 91f + b) * sin(along * 33f + 0.4f * b)
                val bulb = 1f + 0.45f * exp(-((1f - q) / 0.09f).let { it * it }) * smoothStep(0.02f, 0.12f, g)
                val hw = if (g > 0.002f) (0.0055f + 0.0035f * a) * (1f - 0.35f * q) * beads * bulb else 0f
                stripRow(d, base + r * BRANCH_COLS, BRANCH_COLS, x, y, hw, q, 0.6f, ZONE_BRANCH, surfaceZ, lift = 0.0015f)
            }
            computeNormals(d, base, BRANCH_COLS, BRANCH_ROWS, wrapCols = false)
        }

        buildSpurt(d, spurt, surfaceZ(0f, POOL_Y) + FILM)
        mesh.commitVertices()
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

    /** The spurt's rope (while one flies from a tip out in front of her) and the drop at the tip; else collapsed away. */
    private fun buildSpurt(d: FloatArray, sp: Spurt?, restZ: Float) {
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        fun collapse(base: Int, count: Int) {
            for (v in 0 until count) {
                val i = (base + v) * st
                d[i] = 0f; d[i + 1] = POOL_Y; d[i + 2] = restZ
                d[i + 3] = 0f; d[i + 4] = 0f; d[i + 5] = 1f
                d[i + 6] = 0f; d[i + 7] = 0f; d[i + 8] = 0f; d[i + 9] = ZONE_SPURT
            }
        }
        // The rope: the latest spurt still in the air, only while the tip is out of her.
        var k = -1
        if (sp != null && !sp.inside && sp.t >= 0f) {
            for (i in sp.spurtTimes.indices) if (sp.t >= sp.spurtTimes[i] && sp.t - sp.spurtTimes[i] < ROPE_SEC) k = i
        }
        if (k < 0 || sp == null) {
            collapse(ROPE_BASE, ROPE_COLS * ROPE_ROWS)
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
                // It sags a little under its own weight on the way.
                val sag = 0.25f * span * s * (1f - s) * smoothStep(0f, 0.2f, age)
                val px = sp.tipX + ex * s
                val py = sp.tipY + ey * s
                val pz = sp.tipZ + ez * s - sag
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
            collapse(BEAD_BASE, BEAD_COLS * BEAD_ROWS)
            return
        }
        val rb = 0.0030f + 0.0042f * bead
        val hang = 1f + 0.9f * smoothStep(4f, 12f, sp.t)
        val cx = sp.tipX + sp.dirX * rb * 0.35f
        val cy = sp.tipY + sp.dirY * rb * 0.35f
        val cz = sp.tipZ + sp.dirZ * rb * 0.35f - rb * 0.55f * hang
        val twoPi = 2f * PI.toFloat()
        for (r in 0 until BEAD_ROWS) {
            val q = r.toFloat() / (BEAD_ROWS - 1)
            val phi = q * PI.toFloat()
            for (c in 0 until BEAD_COLS) {
                val th = c.toFloat() / (BEAD_COLS - 1) * twoPi
                val nx = sin(phi) * cos(th)
                val ny = sin(phi) * sin(th)
                val nz = cos(phi)
                // Pear-shaped: drawn out downward as it hangs.
                val zs = if (nz < 0f) hang else 1f
                val i = (BEAD_BASE + r * BEAD_COLS + c) * st
                d[i] = cx + nx * rb; d[i + 1] = cy + ny * rb; d[i + 2] = cz + nz * rb * zs
                d[i + 3] = nx; d[i + 4] = ny; d[i + 5] = nz
                d[i + 6] = c.toFloat() / (BEAD_COLS - 1); d[i + 7] = q
                d[i + 8] = 0.9f; d[i + 9] = ZONE_SPURT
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
