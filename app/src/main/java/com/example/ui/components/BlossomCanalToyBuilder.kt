package com.example.ui.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Items that sit in the vaginal canal like the speculum, in the canal's own frame
 * ([BlossomSpeculumBuilder.SpeculumFrame]: depth a along the canal axis, u across, v toward the front wall):
 * a slim vibrator and a tampon. Each is a smooth body of revolution on the axis; the tampon also has its string.
 *
 * [insert] runs from 0 (tip just past the opening) to 1 (fully in). The canal wall and the opening stretch round
 * whatever is in them ([wallAt], [openingRadius]).
 */
internal object BlossomCanalToyBuilder {

    const val NONE = 0
    const val VIBRATOR = 1
    const val TAMPON = 2

    /** Material zones (vMat.w) for the renderer's toy pass. */
    const val ZONE_SILICONE = 0f
    const val ZONE_TRIM = 1f
    const val ZONE_COTTON = 2f
    const val ZONE_STRING = 3f

    /** Vibrator: about 13 cm long and 2 cm across, a rounded tip, a raised control band and a rounded end. */
    const val VIB_LEN = 1.20f
    const val VIB_R = 0.088f
    private const val VIB_TIP = 0.11f
    private const val VIB_END = 0.07f
    private const val VIB_BAND_AT = 0.34f
    private const val VIB_BAND_W = 0.035f

    /** Tampon: about 4.6 cm long and 1.3 cm across, spiral-grooved cotton, and a string about 11 cm long. */
    const val TAMP_LEN = 0.42f
    const val TAMP_R = 0.058f
    private const val TAMP_TIP = 0.07f
    private const val TAMP_END = 0.05f
    private const val STRING_R = 0.0055f
    private const val STRING_LEN = 1.0f

    /** Clearance kept between the canal wall and the item. */
    const val WALL_CLEAR = 0.006f

    private const val VIB_COLS = 33
    private const val VIB_ROWS = 80
    private const val TAMP_COLS = 33
    private const val TAMP_ROWS = 44
    private const val STRING_COLS = 7
    private const val STRING_ROWS = 40

    private fun grids(kind: Int): IntArray =
        if (kind == VIBRATOR) intArrayOf(VIB_COLS, VIB_ROWS) else intArrayOf(TAMP_COLS, TAMP_ROWS, STRING_COLS, STRING_ROWS)

    /** Where the scene last built the item (render thread → touch handling); null while there is none. */
    @Volatile
    var publishedAnchor: BlossomSpeculumBuilder.SpeculumAnchor? = null

    fun length(kind: Int): Float = if (kind == VIBRATOR) VIB_LEN else TAMP_LEN

    fun radius(kind: Int): Float = if (kind == VIBRATOR) VIB_R else TAMP_R

    /** Tip depth past the opening: barely in at 0; at 1 the vibrator is well in and the tampon is wholly inside. */
    fun tipDepth(kind: Int, insert: Float): Float {
        val i = insert.coerceIn(0f, 1f)
        return if (kind == VIBRATOR) 0.10f + 0.40f * i else 0.08f + 0.46f * i
    }

    /** The item's radius [s] back from its tip (0 past either end). */
    fun profileR(kind: Int, s: Float): Float {
        val len = length(kind)
        if (s < 0f || s > len) return 0f
        val r = radius(kind)
        val tip = if (kind == VIBRATOR) VIB_TIP else TAMP_TIP
        val end = if (kind == VIBRATOR) VIB_END else TAMP_END
        var k = 1f
        if (s < tip) {
            val q = s / tip
            k = sqrt(max(0f, q * (2f - q)))
        }
        if (s > len - end) {
            val q = (s - (len - end)) / end
            k = min(k, sqrt(max(0f, 1f - q * q)))
        }
        if (kind == VIBRATOR) {
            // A slight taper toward the tip and the raised control band toward the outer end.
            k *= 0.93f + 0.07f * smoothStep(VIB_TIP, 0.48f, s)
            val b = (s - (len - VIB_BAND_AT)) / VIB_BAND_W
            if (abs(b) < 1f) k *= 1f + 0.06f * (1f - b * b)
        } else {
            // The withdrawal end narrows to where the string is sewn in.
            k = max(k, if (s > len - end) 0.20f else 0f)
        }
        return r * k
    }

    /**
     * The canal wall round the item at depth [a]: writes the radius it is held at (clearance included) into
     * `out[0]` and how strongly it is held into `out[1]` (1 along the item, fading past its ends).
     */
    fun wallAt(kind: Int, insert: Float, a: Float, out: FloatArray) {
        val tip = tipDepth(kind, insert)
        val back = tip - length(kind)
        val r = radius(kind)
        when {
            a > tip -> {
                // The wall drapes on past the rounded tip.
                val k = (a - tip) / 0.05f
                out[0] = 0.55f * r + WALL_CLEAR
                out[1] = exp(-k * k)
            }
            a < back -> {
                // Wholly inside (the tampon): the canal closes again behind it.
                val k = (back - a) / 0.04f
                out[0] = max(profileR(kind, length(kind) - 0.02f), 0.2f * r) + WALL_CLEAR
                out[1] = exp(-k * k)
            }
            else -> {
                out[0] = max(profileR(kind, tip - a), 0.55f * r) + WALL_CLEAR
                out[1] = 1f
            }
        }
    }

    /** How wide the opening is held (radius, clearance included), or 0 when nothing passes through it. */
    fun openingRadius(kind: Int, insert: Float): Float {
        if (kind == NONE) return 0f
        val out = FloatArray(2)
        wallAt(kind, insert, 0f, out)
        return if (out[1] < 0.3f) 0f else out[0] * smoothStep(0.3f, 0.8f, out[1])
    }

    fun createEmptyMesh(kind: Int): DynamicGlMesh {
        val g = grids(kind)
        var vCount = 0
        var iCount = 0
        for (k in 0 until g.size / 2) {
            vCount += g[k * 2] * g[k * 2 + 1]
            iCount += (g[k * 2] - 1) * (g[k * 2 + 1] - 1) * 6
        }
        val mesh = DynamicGlMesh(vCount, iCount)
        val idx = ShortArray(iCount)
        var n = 0
        var base = 0
        for (k in 0 until g.size / 2) {
            val cols = g[k * 2]
            val rows = g[k * 2 + 1]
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
     * Builds [kind] at [insert] in [frame]. [buzz] (any value; changes each frame while it vibrates, 0 when still)
     * shakes the vibrator by a fraction of a millimetre.
     */
    fun updateMesh(mesh: DynamicGlMesh, kind: Int, frame: BlossomSpeculumBuilder.SpeculumFrame, insert: Float, buzz: Float) {
        val d = mesh.vertexData
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val tip = tipDepth(kind, insert)
        val len = length(kind)
        val shaking = kind == VIBRATOR && buzz != 0f
        val ja = if (shaking) 0.0025f * sin(buzz * 33.1f) else 0f
        val ju = if (shaking) 0.0040f * sin(buzz * 91.7f) else 0f
        val jv = if (shaking) 0.0040f * cos(buzz * 57.3f) else 0f
        val cols = if (kind == VIBRATOR) VIB_COLS else TAMP_COLS
        val rows = if (kind == VIBRATOR) VIB_ROWS else TAMP_ROWS
        val twoPi = 2f * PI.toFloat()
        for (r in 0 until rows) {
            val t = r.toFloat() / (rows - 1)
            val s = t * len
            val base = profileR(kind, s)
            val zone = when {
                kind == TAMPON -> ZONE_COTTON
                s > len - VIB_END * 0.75f -> ZONE_TRIM
                abs(s - (len - VIB_BAND_AT)) < VIB_BAND_W -> ZONE_TRIM
                else -> ZONE_SILICONE
            }
            for (c in 0 until cols) {
                val phi = (c % (cols - 1)).toFloat() / (cols - 1) * twoPi
                var rr = base
                if (kind == TAMPON && s > TAMP_TIP * 0.6f && s < len - TAMP_END * 0.5f) {
                    // Spiral grooves pressed into the cotton.
                    val q = phi / twoPi * 6f + s * 9f
                    val f = q - kotlin.math.floor(q) - 0.5f
                    rr -= 0.0035f * exp(-f * f * 60f)
                }
                put(d, (r * cols + c) * st, frame, tip - s + ja, rr * cos(phi) + ju, rr * sin(phi) + jv,
                    c.toFloat() / (cols - 1), t, zone)
            }
        }
        computeGridNormals(d, 0, cols, rows)
        if (kind == TAMPON) buildString(d, cols * rows, frame, tip - len + 0.01f)
        mesh.commitVertices()
    }

    /** The string: out along the axis from the tampon's end, then hanging down under its own weight once outside. */
    private fun buildString(d: FloatArray, base: Int, frame: BlossomSpeculumBuilder.SpeculumFrame, a0: Float) {
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        // Straight down in the canal's (a, v) plane.
        val downA = -frame.dy
        val downV = -frame.e2y
        var pa = a0
        var pv = 0f
        var ha = -1f
        var hv = 0f
        val step = STRING_LEN / (STRING_ROWS - 1)
        val twoPi = 2f * PI.toFloat()
        for (r in 0 until STRING_ROWS) {
            val na = -hv
            val nv = ha
            for (c in 0 until STRING_COLS) {
                val phi = (c % (STRING_COLS - 1)).toFloat() / (STRING_COLS - 1) * twoPi
                val off = STRING_R * sin(phi)
                put(d, (base + r * STRING_COLS + c) * st, frame, pa + na * off, STRING_R * cos(phi) + 0.01f * sin(r * 0.21f),
                    pv + nv * off, c.toFloat() / (STRING_COLS - 1), r.toFloat() / (STRING_ROWS - 1), ZONE_STRING)
            }
            // Outside the body the string bends down toward the vertical.
            if (pa < 0f) {
                val k = min(1f, 0.35f + 0.6f * min(1f, -pa / 0.12f))
                ha += (downA - ha) * k * 0.35f
                hv += (downV - hv) * k * 0.35f
                val hl = sqrt(ha * ha + hv * hv).coerceAtLeast(1e-6f)
                ha /= hl; hv /= hl
            }
            pa += ha * step
            pv += hv * step
        }
        computeGridNormals(d, base, STRING_COLS, STRING_ROWS)
    }

    /** Where touch takes hold: the vibrator's outer end, or the end of the tampon's string. */
    fun anchorFor(kind: Int, frame: BlossomSpeculumBuilder.SpeculumFrame, insert: Float, mesh: DynamicGlMesh): BlossomSpeculumBuilder.SpeculumAnchor {
        val d = mesh.vertexData
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val gx: Float
        val gy: Float
        val gz: Float
        if (kind == VIBRATOR) {
            val a = tipDepth(kind, insert) - VIB_LEN + 0.12f
            gx = frame.cx
            gy = frame.cy + frame.dy * a
            gz = frame.cz + frame.dz * a
        } else {
            // The string's last ring, averaged.
            val base = (TAMP_COLS * TAMP_ROWS + (STRING_ROWS - 1) * STRING_COLS) * st
            gx = d[base]; gy = d[base + 1]; gz = d[base + 2]
        }
        return BlossomSpeculumBuilder.SpeculumAnchor(
            gripX = gx, gripY = gy, gripZ = gz,
            axisX = 0f, axisY = frame.dy, axisZ = frame.dz,
            radius = if (kind == VIBRATOR) 0.16f else 0.14f
        )
    }

    /** Insertion after a drag change of [delta]. */
    fun applyDrag(insert: Float, delta: Float): Float = (insert.coerceIn(0f, 1f) + delta).coerceIn(0f, 1f)

    /**
     * Stimulus from the vibrator, the same as the butt plug's for the same depth and motion; while it vibrates it
     * counts as full motion even when held still. The tampon gives none.
     */
    fun stimulusLevel(kind: Int, insert: Float, speedPerSec: Float, vibrating: Boolean): Float {
        if (kind != VIBRATOR) return 0f
        val motion = if (vibrating) 1f else min(1f, abs(speedPerSec) * 0.6f)
        return (0.30f + 0.48f * insert.coerceIn(0f, 1f) + 0.22f * motion).coerceIn(0f, 1f)
    }

    private fun put(d: FloatArray, i: Int, f: BlossomSpeculumBuilder.SpeculumFrame, a: Float, u: Float, v: Float, mu: Float, mv: Float, zone: Float) {
        d[i] = f.cx + u
        d[i + 1] = f.cy + f.dy * a + f.e2y * v
        d[i + 2] = f.cz + f.dz * a + f.e2z * v
        d[i + 6] = mu
        d[i + 7] = mv
        d[i + 8] = 1f
        d[i + 9] = zone
    }

    /** Normals of a grid that wraps round in u (column 0 and the last column coincide). */
    private fun computeGridNormals(data: FloatArray, base: Int, cols: Int, rows: Int) {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        for (r in 0 until rows) {
            val rPrev = max(0, r - 1)
            val rNext = min(rows - 1, r + 1)
            for (c in 0 until cols) {
                val cPrev = if (c == 0) cols - 2 else c - 1
                val cNext = if (c == cols - 1) 1 else c + 1
                val iL = (base + r * cols + cPrev) * stride
                val iR = (base + r * cols + cNext) * stride
                val iD = (base + rPrev * cols + c) * stride
                val iU = (base + rNext * cols + c) * stride
                val tx = data[iR] - data[iL]
                val ty = data[iR + 1] - data[iL + 1]
                val tz = data[iR + 2] - data[iL + 2]
                val bx = data[iU] - data[iD]
                val by = data[iU + 1] - data[iD + 1]
                val bz = data[iU + 2] - data[iD + 2]
                var nx = ty * bz - tz * by
                var ny = tz * bx - tx * bz
                var nz = tx * by - ty * bx
                val l = sqrt(nx * nx + ny * ny + nz * nz)
                if (l > 1e-7f) {
                    nx /= l; ny /= l; nz /= l
                } else {
                    nx = 0f; ny = 0f; nz = 1f
                }
                val idx = (base + r * cols + c) * stride
                data[idx + 3] = nx; data[idx + 4] = ny; data[idx + 5] = nz
            }
        }
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
