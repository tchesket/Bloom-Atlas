package com.example.ui.components

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Her rectum: the anal canal from just under the anus, about 3.5 cm, closed to a puckered slit by the sphincters;
 * the anorectal bend, where the puborectalis sling pulls it forward; then the rectum, wider (its ampulla) and
 * climbing along the hollow of the sacrum toward the head for about 10 cm more, with three crescent folds (the
 * transverse folds) jutting in from alternate sides.
 *
 * It is built in the body's rest frame from the anus point and its outward normal, with the mouth tucked just under
 * the skin so the anus closes over it. A plug in her holds the anal canal open round it ([plugRadius]). Vertex
 * attributes are the skin shader's: mucosa, wetness, ambient occlusion, pigment.
 */
internal object BlossomRectumBuilder {
    const val SEGMENTS = 32
    const val COLS = SEGMENTS + 1
    const val RINGS = 64
    const val VERTEX_COUNT = COLS * RINGS
    const val INDEX_COUNT = (COLS - 1) * (RINGS - 1) * 6

    /** Lengths along it (units, about 11 cm each): the anal canal, and the whole. */
    const val ANAL_CANAL = 0.32f
    const val LENGTH = 1.25f
    /** How far under the skin its mouth sits, so the anus closes over it. */
    const val MOUTH_DEPTH = 0.018f
    /** Where the three transverse folds are (units along it), and the side each juts from (+1 front, -1 back). */
    val FOLD_AT = floatArrayOf(0.62f, 0.86f, 1.07f)
    val FOLD_SIDE = floatArrayOf(-1f, 1f, -1f)

    fun createEmptyMesh(): DynamicGlMesh {
        val mesh = DynamicGlMesh(VERTEX_COUNT, INDEX_COUNT)
        val idx = ShortArray(INDEX_COUNT)
        var n = 0
        for (r in 0 until RINGS - 1) {
            for (c in 0 until COLS - 1) {
                val i0 = (r * COLS + c).toShort()
                val i1 = (r * COLS + c + 1).toShort()
                val i2 = ((r + 1) * COLS + c).toShort()
                val i3 = ((r + 1) * COLS + c + 1).toShort()
                idx[n++] = i0; idx[n++] = i2; idx[n++] = i1
                idx[n++] = i1; idx[n++] = i2; idx[n++] = i3
            }
        }
        mesh.setIndices(idx)
        return mesh
    }

    /**
     * Which way it runs at [s] units in, in the (y, z) plane: in along the anus's inward normal ([iny], [inz]) through
     * the anal canal, bending back at the anorectal angle, then up the sacral hollow toward the head.
     */
    fun directionAt(s: Float, iny: Float, inz: Float, out: FloatArray) {
        // After the bend it runs mostly back (-z), then climbs toward the head (+y) as it follows the sacrum.
        val bend = smoothStep(ANAL_CANAL - 0.06f, ANAL_CANAL + 0.16f, s)
        val climb = smoothStep(0.7f, LENGTH, s)
        var y = iny + (0.30f - iny) * bend
        var z = inz + (-0.95f - inz) * bend
        y += (0.85f - y) * climb * 0.8f
        z += (-0.52f - z) * climb * 0.8f
        val l = sqrt(y * y + z * z).coerceAtLeast(1e-5f)
        out[0] = y / l; out[1] = z / l
    }

    /**
     * Its half-widths at [s] units in: across her (x) and front to back, before the folds. Puckered nearly shut in
     * the anal canal, widening into the ampulla, a little narrower again higher up.
     */
    fun halfWidths(s: Float, plugRadius: Float, out: FloatArray) {
        val amp = smoothStep(ANAL_CANAL - 0.02f, ANAL_CANAL + 0.22f, s) * (1f - 0.30f * smoothStep(0.85f, LENGTH, s))
        var rx = 0.022f + (0.15f - 0.022f) * amp
        var ry = 0.008f + (0.12f - 0.008f) * amp
        if (plugRadius > 0f && s < ANAL_CANAL + 0.10f) {
            // Held round the plug through the canal, easing off just past it.
            val hold = 1f - smoothStep(ANAL_CANAL - 0.04f, ANAL_CANAL + 0.10f, s)
            rx = max(rx, plugRadius * hold + rx * (1f - hold))
            ry = max(ry, plugRadius * hold + ry * (1f - hold))
        }
        // Its mouth closes in to the anus.
        val mouth = smoothStep(0f, 0.05f, s)
        out[0] = rx * (0.55f + 0.45f * mouth)
        out[1] = ry * (0.55f + 0.45f * mouth)
    }

    /**
     * Builds it from the anus at ([ax], [ay], [az]) whose outward normal is (0, [ny], [nz]); [plugRadius] is the
     * radius of a plug held in the anal canal (0 without one).
     */
    fun update(mesh: DynamicGlMesh, ax: Float, ay: Float, az: Float, ny: Float, nz: Float, plugRadius: Float) {
        val d = mesh.vertexData
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val iny = -ny
        val inz = -nz
        // March the centre line.
        var py = ay + iny * MOUTH_DEPTH
        var pz = az + inz * MOUTH_DEPTH
        val dir = FloatArray(2)
        val hw = FloatArray(2)
        val ds = LENGTH / (RINGS - 1)
        val twoPi = 2f * PI.toFloat()
        for (r in 0 until RINGS) {
            val s = r * ds
            directionAt(s, iny, inz, dir)
            halfWidths(s, plugRadius, hw)
            // The ring's frame: across her (x), and front-to-back (b) square to the run in the (y, z) plane.
            val ty = dir[0]; val tz = dir[1]
            val by = -tz; val bz = ty
            // The sphincters pucker the canal into radial folds; the ampulla's wall lies in soft folds that smooth out.
            val pucker = 1f - smoothStep(ANAL_CANAL - 0.10f, ANAL_CANAL + 0.04f, s)
            for (c in 0 until COLS) {
                val th = (c % SEGMENTS).toFloat() / SEGMENTS * twoPi
                val cx = cos(th); val sb = sin(th)
                var k = 1f - 0.30f * pucker * (0.5f + 0.5f * cos(th * 8f)) + 0.05f * (1f - pucker) * sin(th * 5f + s * 9f)
                // The transverse folds: crescents jutting in from one side, about a third of the way across.
                for (f in FOLD_AT.indices) {
                    val g = (s - FOLD_AT[f]) / 0.035f
                    val side = (0.5f + 0.5f * sb * FOLD_SIDE[f]).let { it * it }
                    k -= 0.34f * exp(-g * g) * side
                }
                val rxk = hw[0] * k
                val ryk = hw[1] * k
                val i = (r * COLS + c) * st
                d[i] = ax + cx * rxk
                d[i + 1] = py + by * sb * ryk
                d[i + 2] = pz + bz * sb * ryk
                // Pink, wet mucosa past the anal verge; darker in its depths.
                d[i + 6] = smoothStep(0.02f, 0.14f, s)
                d[i + 7] = 0.85f
                d[i + 8] = (0.85f - 0.45f * smoothStep(0.05f, 0.6f, s)).coerceIn(0.3f, 1f)
                d[i + 9] = 0.55f * (1f - smoothStep(0.03f, 0.16f, s))
            }
            if (r < RINGS - 1) {
                py += ty * ds
                pz += tz * ds
            }
        }
        // Close its far end: the last ring gathers to the centre line.
        computeNormals(d)
        mesh.commitVertices()
    }

    /** Normals facing in toward the lumen (it is seen from inside). */
    private fun computeNormals(d: FloatArray) {
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        for (r in 0 until RINGS) {
            val r0 = max(r - 1, 0)
            val r1 = min(r + 1, RINGS - 1)
            for (c in 0 until COLS) {
                val c0 = if (c == 0) SEGMENTS - 1 else c - 1
                val c1 = if (c == SEGMENTS) 1 else c + 1
                val iL = (r * COLS + c0) * st; val iR = (r * COLS + c1) * st
                val iD = (r0 * COLS + c) * st; val iU = (r1 * COLS + c) * st
                val ux = d[iR] - d[iL]; val uy = d[iR + 1] - d[iL + 1]; val uz = d[iR + 2] - d[iL + 2]
                val vx = d[iU] - d[iD]; val vy = d[iU + 1] - d[iD + 1]; val vz = d[iU + 2] - d[iD + 2]
                var nx = uy * vz - uz * vy
                var nyy = uz * vx - ux * vz
                var nzz = ux * vy - uy * vx
                val l = sqrt(nx * nx + nyy * nyy + nzz * nzz)
                if (l < 1e-9f) { nx = 0f; nyy = 0f; nzz = 1f } else { nx /= l; nyy /= l; nzz /= l }
                val i = (r * COLS + c) * st
                d[i + 3] = nx; d[i + 4] = nyy; d[i + 5] = nzz
            }
        }
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
