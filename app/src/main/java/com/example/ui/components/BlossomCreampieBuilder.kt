package com.example.ui.components

import kotlin.math.PI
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
 * [amount] (0..1) is how much has come out so far; [front] (0..1) is how far down its course the run's leading edge
 * has crept; [pulse] (0..1) swells the pool while a fresh gush is pushing out; [phase] (seconds) moves the slow sheen.
 */
internal object BlossomCreampieBuilder {

    const val ZONE_POOL = 0f
    const val ZONE_RUN = 1f

    /** The pool's centre, low in the vestibule just inside the fourchette, and the run's course (rest y, units). */
    const val POOL_Y = -0.285f
    const val RUN_START_Y = -0.315f
    const val RUN_END_Y = -0.97f

    /** Height above the skin of the thinnest film, so it never fights the skin for depth. */
    private const val FILM = 0.0028f

    private const val POOL_COLS = 21
    private const val POOL_ROWS = 9
    private const val RUN_COLS = 9
    private const val RUN_ROWS = 52

    /** How long one go lasts before the last of it has come out (s), and the gushes in it (s from the start). */
    const val DURATION_SEC = 48f
    private val GUSH_TIMES = floatArrayOf(0.4f, 3.8f, 8.2f, 13.5f, 20.5f, 29f, 39f)
    private val GUSH_SIZES = floatArrayOf(0.26f, 0.20f, 0.15f, 0.12f, 0.10f, 0.08f, 0.06f)

    /** How much has come out [t] seconds in (0..~0.97): each gush pushes out over about a second. */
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
     * The run's leading edge after [dt] seconds, from [front]: it creeps down at a few millimetres a second, only
     * as far as there is fluid to feed it, slower as it thins.
     */
    fun advanceFront(front: Float, amount: Float, pulse: Float, dt: Float): Float {
        val reach = (amount * 1.25f - 0.08f).coerceIn(0f, 1f)
        if (front >= reach) return front
        val speed = 0.016f + 0.045f * smoothStep(0f, 0.25f, reach - front) + 0.03f * pulse
        return min(reach, front + speed * dt)
    }

    val VERTEX_COUNT = POOL_COLS * POOL_ROWS + RUN_COLS * RUN_ROWS
    val INDEX_COUNT = ((POOL_COLS - 1) * (POOL_ROWS - 1) + (RUN_COLS - 1) * (RUN_ROWS - 1)) * 6

    fun createEmptyMesh(): DynamicGlMesh {
        val mesh = DynamicGlMesh(VERTEX_COUNT, INDEX_COUNT)
        val idx = ShortArray(INDEX_COUNT)
        var n = 0
        var base = 0
        for ((cols, rows) in listOf(POOL_COLS to POOL_ROWS, RUN_COLS to RUN_ROWS)) {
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

    /** Most loads that stack up in her at once (a penis can leave up to three, each adding to the last). */
    const val MAX_LOADS = 3

    /**
     * How big the pool and run are for [amount] (up to [MAX_LOADS], about 1 a load): the square root of the first
     * load, then half as fast for each one after it, so three loads fill out the pool and run without flooding.
     */
    fun sizeFor(amount: Float): Float {
        val a = amount.coerceIn(0f, MAX_LOADS.toFloat())
        return sqrt(min(a, 1f)) + 0.5f * max(0f, sqrt(a) - 1f)
    }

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
        return (0.008f + 0.012f * a) * (1f - 0.30f * q) * beads * bulb
    }

    /**
     * Builds the pool and the run on the skin. [surfaceZ] gives the skin's height at (x, y). With nothing out the
     * pool collapses to a point inside the opening and the run to nothing.
     */
    fun updateMesh(
        mesh: DynamicGlMesh, amount: Float, front: Float, pulse: Float, phase: Float,
        surfaceZ: (Float, Float) -> Float
    ) {
        val d = mesh.vertexData
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val amt = amount.coerceIn(0f, MAX_LOADS.toFloat())
        val a = sizeFor(amt)
        val twoPi = 2f * PI.toFloat()

        // The pool: a soft, uneven blob filling the bottom of the vestibule and welling over the fourchette.
        val swell = 1f + 0.28f * pulse
        val prx = (0.018f + 0.022f * a) * swell
        val pry = (0.034f + 0.042f * a) * swell
        val ph = (0.006f + 0.012f * a + 0.007f * pulse) * if (amt > 0.002f) 1f else 0f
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
        val base = POOL_COLS * POOL_ROWS
        val f = front.coerceIn(0f, 1f)
        val len = (RUN_START_Y - RUN_END_Y) * f
        val across = FloatArray(3)
        for (r in 0 until RUN_ROWS) {
            val q = r.toFloat() / (RUN_ROWS - 1)
            val y = RUN_START_Y - len * q
            val cx = runCenterX(y)
            val hw = if (f > 0.002f && amt > 0.002f) runHalfWidth(q, amt, f) else 0f
            // A rounded tip: the last rows close in on the centre line.
            val tip = sqrt((1f - smoothStep(0.90f, 1f, q)).coerceAtLeast(0f)).coerceAtLeast(0.08f)
            val w = hw * tip
            val thick = w * 0.55f
            // The skin across the run: three samples, fitted with a parabola.
            across[0] = surfaceZ(cx - w, y); across[1] = surfaceZ(cx, y); across[2] = surfaceZ(cx + w, y)
            for (c in 0 until RUN_COLS) {
                val u = c.toFloat() / (RUN_COLS - 1) * 2f - 1f
                val skin = across[1] + 0.5f * u * (across[2] - across[0]) + 0.5f * u * u * (across[2] + across[0] - 2f * across[1])
                val hProfile = (1f - u * u).coerceAtLeast(0f).toDouble().pow(0.7).toFloat()
                val i = (base + r * RUN_COLS + c) * st
                d[i] = cx + w * u; d[i + 1] = y; d[i + 2] = skin + FILM + thick * hProfile
                d[i + 6] = (u + 1f) * 0.5f; d[i + 7] = q
                d[i + 8] = (hProfile * min(1f, thick / 0.012f)).coerceIn(0f, 1f); d[i + 9] = ZONE_RUN
            }
        }
        computeNormals(d, base, RUN_COLS, RUN_ROWS, wrapCols = false)
        mesh.commitVertices()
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
