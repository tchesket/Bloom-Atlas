package com.example.ui.components

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The "Urinate" action: a stream from the urethral opening and the puddle it leaves on what she is on.
 *
 * On her back the stream leaves the opening angled toward her feet and a little up, arcs, and falls under gravity
 * (down toward the mattress, -z) onto the mattress between her thighs. On all fours the same way out points back
 * past her and a little down, and it falls toward the table (its [FluidGround]) between her lower legs. [flow]
 * (0..1) sets how hard it runs, and so how far it reaches and how thick it is; [phase] (seconds) animates its wobble
 * and pulsing; [puddle] (0..1) is how much has pooled where it lands.
 */
internal object BlossomUrineBuilder {

    const val ZONE_STREAM = 0f
    const val ZONE_PUDDLE = 1f

    /** Gravity, model units/s² (1 unit is about 11 cm), and the stream's speed at no and full flow (units/s). */
    private const val GRAVITY = 89f
    private const val SPEED_MIN = 5f
    private const val SPEED_MAX = 13f
    /**
     * Its direction as it leaves, in the space it is built in: toward her feet (-y) and up off her body (+z). On all
     * fours that is back past her and about 17 degrees below level.
     */
    private const val DIR_Y = -0.86f
    private const val DIR_Z = 0.51f
    /** Stream radius at full flow (about 2.4 mm), and the puddle's full radius (about 9 cm). */
    private const val STREAM_R = 0.022f
    private const val PUDDLE_R = 0.80f

    private const val STREAM_COLS = 9
    private const val STREAM_ROWS = 56
    private const val PUDDLE_COLS = 41
    private const val PUDDLE_ROWS = 7

    /** The flow through the steady middle of a go, where the puddle forms. */
    const val STEADY_FLOW = 0.92f

    /** How long one go lasts (s). */
    const val DURATION_SEC = 8.6f

    /** Flow (0..1) [t] seconds in: a quick start, a steady stream, a taper, then three weakening spurts. */
    fun flowAt(t: Float): Float = when {
        t < 0f -> 0f
        t < 5.5f -> smoothStep(0f, 0.5f, t) * (0.92f + 0.08f * sin(t * 2.1f))
        t < 7.0f -> 0.92f - 0.57f * smoothStep(5.5f, 7.0f, t)
        t < DURATION_SEC -> {
            val k = (t - 7.0f) / 0.4f
            val spurt = sin((k - kotlin.math.floor(k)) * PI.toFloat())
            0.35f * spurt * (1f - (t - 7.0f) / (DURATION_SEC - 7.0f))
        }
        else -> 0f
    }

    val VERTEX_COUNT = STREAM_COLS * STREAM_ROWS + PUDDLE_COLS * PUDDLE_ROWS
    val INDEX_COUNT = ((STREAM_COLS - 1) * (STREAM_ROWS - 1) + (PUDDLE_COLS - 1) * (PUDDLE_ROWS - 1)) * 6

    fun createEmptyMesh(): DynamicGlMesh {
        val mesh = DynamicGlMesh(VERTEX_COUNT, INDEX_COUNT)
        val idx = ShortArray(INDEX_COUNT)
        var n = 0
        var base = 0
        for ((cols, rows) in listOf(STREAM_COLS to STREAM_ROWS, PUDDLE_COLS to PUDDLE_ROWS)) {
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

    /**
     * Where the stream lands for a flow, leaving the opening at ([y0], [z0]) and falling toward [ground]: the time,
     * then the landing point's y (and its z, when [out] has room for it).
     */
    fun landing(y0: Float, z0: Float, flow: Float, ground: FluidGround, out: FloatArray) {
        val speed = SPEED_MIN + (SPEED_MAX - SPEED_MIN) * flow.coerceIn(0f, 1f)
        val vy = DIR_Y * speed
        val vz = DIR_Z * speed
        val gy = GRAVITY * ground.downY
        val gz = GRAVITY * ground.downZ
        var t = 0f
        var y = y0
        var z = z0
        val dt = 0.002f
        while (t < 1.5f) {
            y = y0 + vy * t + 0.5f * gy * t * t
            z = z0 + vz * t + 0.5f * gz * t * t
            if (t > 0.01f && ground.height(y, z) <= 0f) break
            t += dt
        }
        out[0] = t
        out[1] = y
        if (out.size > 2) out[2] = z
    }

    /**
     * Builds the stream from the opening at ([x0], [y0], [z0]) and the puddle on [ground] round [puddleY]. With no
     * flow the stream collapses to a point at the opening (the renderer draws nothing there worth seeing); with no
     * puddle the puddle does too.
     */
    fun updateMesh(
        mesh: DynamicGlMesh, x0: Float, y0: Float, z0: Float, flow: Float, phase: Float, puddle: Float, puddleY: Float,
        ground: FluidGround
    ) {
        val d = mesh.vertexData
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val f = flow.coerceIn(0f, 1f)
        val speed = SPEED_MIN + (SPEED_MAX - SPEED_MIN) * f
        val vy = DIR_Y * speed
        val vz = DIR_Z * speed
        val gy = GRAVITY * ground.downY
        val gz = GRAVITY * ground.downZ
        val land = FloatArray(2)
        landing(y0, z0, f, ground, land)
        val tEnd = land[0]
        val twoPi = 2f * PI.toFloat()
        val r0 = if (f > 0.01f) STREAM_R * (0.45f + 0.55f * f) else 0f
        for (r in 0 until STREAM_ROWS) {
            val q = r.toFloat() / (STREAM_ROWS - 1)
            val t = q * tEnd
            val py = y0 + vy * t + 0.5f * gy * t * t
            val pz = z0 + vz * t + 0.5f * gz * t * t
            // It wobbles more the further it has flown, and pulses along its length.
            val wob = q * q * 0.05f
            val px = x0 + wob * sin(phase * 23f - q * 9f) + 0.6f * wob * sin(phase * 37f + q * 4f)
            val pulse = 0.78f + 0.22f * sin(phase * 41f - q * 26f)
            val rr = r0 * pulse * (1f - 0.35f * q) * smoothStep(0f, 0.03f, q + 0.004f)
            // Tangent (dy, dz) and the perpendicular in the y-z plane.
            val ty = vy + gy * t
            val tz = vz + gz * t
            val tl = sqrt(ty * ty + tz * tz).coerceAtLeast(1e-5f)
            val ny = -tz / tl
            val nz = ty / tl
            for (c in 0 until STREAM_COLS) {
                val a = (c % (STREAM_COLS - 1)).toFloat() / (STREAM_COLS - 1) * twoPi
                val ca = cos(a)
                val sa = sin(a)
                val i = (r * STREAM_COLS + c) * st
                d[i] = px + rr * ca
                d[i + 1] = py + rr * sa * ny
                d[i + 2] = pz + rr * sa * nz
                d[i + 3] = ca; d[i + 4] = sa * ny; d[i + 5] = sa * nz
                d[i + 6] = c.toFloat() / (STREAM_COLS - 1); d[i + 7] = q; d[i + 8] = f; d[i + 9] = ZONE_STREAM
            }
        }
        // The puddle: an uneven pool on the surface round where it lands, spreading toward her feet.
        val base = STREAM_COLS * STREAM_ROWS
        val pr = PUDDLE_R * sqrt(puddle.coerceIn(0f, 1f))
        for (r in 0 until PUDDLE_ROWS) {
            val q = r.toFloat() / (PUDDLE_ROWS - 1)
            for (c in 0 until PUDDLE_COLS) {
                val a = (c % (PUDDLE_COLS - 1)).toFloat() / (PUDDLE_COLS - 1) * twoPi
                val edge = 1f + 0.14f * sin(a * 3f + 1.3f) + 0.08f * sin(a * 7f + 0.4f) + 0.05f * sin(a * 11f + 2.2f)
                val rx = pr * q * edge
                val rs = pr * q * edge * (1.25f + 0.25f * -sin(a).coerceAtMost(0f))
                val x = x0 + rx * cos(a)
                // The pool stays where the steady stream first landed ([puddleY]); it does not follow the stream.
                // Across it is x; along it is the surface's own way toward her head, its centre a little toward her feet.
                val y = puddleY + (rs * sin(a) - 0.12f * pr) * ground.alongY
                // A film a fraction of a millimetre above the surface, slightly domed.
                val film = 0.004f + 0.004f * (1f - q * q) * min(1f, pr / 0.2f)
                val i = (base + r * PUDDLE_COLS + c) * st
                d[i] = x; d[i + 1] = y - film * ground.downY; d[i + 2] = ground.surfaceZ(y) - film * ground.downZ
                d[i + 3] = 0f; d[i + 4] = -ground.downY; d[i + 5] = -ground.downZ
                d[i + 6] = c.toFloat() / (PUDDLE_COLS - 1); d[i + 7] = q; d[i + 8] = max(f, 0.3f); d[i + 9] = ZONE_PUDDLE
            }
        }
        mesh.commitVertices()
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
// AI Studio sync refresh 2026-12-22
