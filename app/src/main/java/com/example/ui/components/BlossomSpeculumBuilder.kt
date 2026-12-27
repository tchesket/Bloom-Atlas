package com.example.ui.components

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Clear plastic duckbill speculum for Blossom, set into the vaginal canal along the canal's own axis.
 *
 * Frame: the canal's opening centre ([SpeculumFrame.cx], [SpeculumFrame.cy], [SpeculumFrame.cz]) and its axis d,
 * which runs into the body. "a" is depth along d (0 at the opening), "u" is across (x) and "v" is toward the front
 * wall (e2). The blades lie with their width across and part front-to-back, as in an exam: the upper blade hinges
 * at its outer end, so the tips fan apart while the opening itself stretches only a little.
 *
 * [insert] runs from 0 (tips just past the opening) to 1 (tips at the vault, beside the cervix); the blades open
 * over the last stretch of travel.
 */
internal object BlossomSpeculumBuilder {

    const val ZONE_CLEAR = 10.0f
    const val ZONE_LIGHT = 11.0f

    /** Tip depth past the opening when first added, and at full insertion (the canal is 0.62 long). */
    const val MIN_IN = 0.09f
    const val MAX_IN = 0.58f

    /** Blades: length (about 8 cm), half-width, wall thickness, trough depth and the gap between them when shut. */
    const val BLADE_LEN = 0.74f
    const val BLADE_HALF_W = 0.075f
    const val BLADE_THICK = 0.012f
    const val BLADE_SAG = 0.022f
    const val BLADE_GAP = 0.004f
    private const val TIP_R = 0.07f

    /** How far each blade swings out about its hinge when fully open (radians). */
    const val UPPER_OPEN = 0.26f
    const val LOWER_OPEN = 0.06f

    /** Insertion at which the blades start to part, and where they are fully open. */
    const val OPEN_START = 0.60f
    const val OPEN_END = 1.0f

    /** Clearance kept between the canal walls and the blades. */
    const val WALL_CLEAR = 0.011f
    const val EDGE_CLEAR = 0.006f

    private const val HANDLE_LEN = 0.60f
    private const val HANDLE_TILT = 0.33f
    private const val LEVER_LEN = 0.26f
    /** The thumb lever runs out and down behind the handle; pressing it down swings the upper blade open. */
    private const val LEVER_TILT = 2.67f
    /** The clear collar the blades hinge on, just outside the opening: half-sizes across and up/down, tube radius. */
    private const val COLLAR_HALF_U = 0.094f
    private const val COLLAR_HALF_V = 0.056f
    private const val COLLAR_R = 0.0085f

    /** Intensity of the built-in light on the skin pass. */
    const val LIGHT_INTENSITY = 1.0f

    private const val SECTION_HALF = 15
    private const val BLADE_COLS = SECTION_HALF * 2 + 1
    private const val BLADE_ROWS = 36
    private const val HANDLE_COLS = 25
    private const val HANDLE_ROWS = 40
    private const val LIGHT_COLS = 17
    private const val LIGHT_ROWS = 6
    private const val LEVER_COLS = 13
    private const val LEVER_ROWS = 22
    private const val COLLAR_COLS = 9
    private const val COLLAR_ROWS = 49

    private val GRIDS = intArrayOf(
        BLADE_COLS, BLADE_ROWS, BLADE_COLS, BLADE_ROWS, HANDLE_COLS, HANDLE_ROWS,
        LIGHT_COLS, LIGHT_ROWS, LEVER_COLS, LEVER_ROWS, COLLAR_COLS, COLLAR_ROWS
    )
    val VERTEX_COUNT: Int = (0 until GRIDS.size / 2).sumOf { GRIDS[it * 2] * GRIDS[it * 2 + 1] }
    val INDEX_COUNT: Int = (0 until GRIDS.size / 2).sumOf { (GRIDS[it * 2] - 1) * (GRIDS[it * 2 + 1] - 1) * 6 }

    data class SpeculumFrame(
        val cx: Float,
        val cy: Float,
        val cz: Float,
        val dy: Float,
        val dz: Float,
        /**
         * Turned half round the axis (x and e2 both reversed): on all fours an item's underside (a scrotum) then
         * hangs toward the table rather than up into her.
         */
        val flip: Boolean = false
    ) {
        val e2y: Float get() = if (flip) dz else -dz
        val e2z: Float get() = if (flip) -dy else dy
    }

    /** Where touch can take hold of the speculum (its outer end, by the handle) and the screen-travel axis. */
    data class SpeculumAnchor(
        val gripX: Float,
        val gripY: Float,
        val gripZ: Float,
        val axisX: Float,
        val axisY: Float,
        val axisZ: Float,
        val radius: Float
    )

    /** Where the scene last built the speculum (render thread → touch handling); null while it is hidden. */
    @Volatile
    var publishedAnchor: SpeculumAnchor? = null

    fun tipDepth(insert: Float): Float = MIN_IN + (MAX_IN - MIN_IN) * insert.coerceIn(0f, 1f)

    fun proximalDepth(insert: Float): Float = tipDepth(insert) - BLADE_LEN

    fun openFraction(insert: Float): Float = smoothStep(OPEN_START, OPEN_END, insert.coerceIn(0f, 1f))

    fun upperAngle(insert: Float): Float = UPPER_OPEN * openFraction(insert)

    fun lowerAngle(insert: Float): Float = LOWER_OPEN * openFraction(insert)

    /** Blade half-width at [l] along a blade from its hinge (rounded off at the tip). */
    fun halfWidthAt(l: Float): Float {
        val q = (l - (BLADE_LEN - TIP_R)) / TIP_R
        if (q <= 0f) return BLADE_HALF_W
        return BLADE_HALF_W * max(0.06f, sqrt(max(0f, 1f - q * q)))
    }

    /** Depth the upper and lower blade tips reach (they swing back a little as they open). */
    fun upperTipDepth(insert: Float): Float = proximalDepth(insert) + BLADE_LEN * cos(upperAngle(insert))

    fun lowerTipDepth(insert: Float): Float = proximalDepth(insert) + BLADE_LEN * cos(lowerAngle(insert))

    /**
     * The lumen the blades hold open at depth [a]: writes (blade half-width, outer top at the blade's centre, outer
     * top at its edges, outer bottom at the centre, outer bottom at the edges) into [out], all in v. Past a tip that
     * blade's values are carried on from the tip, so callers can fade the hold out smoothly.
     */
    fun sectionAt(insert: Float, a: Float, out: FloatArray) {
        val ap = proximalDepth(insert)
        val au = upperAngle(insert)
        val al = lowerAngle(insert)
        val aU = min(a, upperTipDepth(insert))
        val aL = min(a, lowerTipDepth(insert))
        val lu = max(0f, (aU - ap) / cos(au))
        val ll = max(0f, (aL - ap) / cos(al))
        val riseU = max(0f, aU - ap) * tan(au)
        val dropL = max(0f, aL - ap) * tan(al)
        // The wall drapes over the rounded tips rather than wrapping them: its width stops narrowing halfway round.
        val lMax = BLADE_LEN - 0.5f * TIP_R
        out[0] = max(halfWidthAt(min(lu, lMax)), halfWidthAt(min(ll, lMax)))
        out[2] = BLADE_GAP + BLADE_THICK + riseU
        out[1] = out[2] + BLADE_SAG
        out[4] = -(BLADE_GAP + BLADE_THICK + dropL)
        out[3] = out[4] - BLADE_SAG
    }

    /** How strongly the blades hold the canal wall at depth [a]: 1 along them, fading out past the tips. */
    fun wallHold(insert: Float, a: Float): Float {
        if (a < 0f) return 1f
        val tip = max(upperTipDepth(insert), lowerTipDepth(insert))
        if (a <= tip) return 1f
        // Parted blades keep the vault beyond their tips spread too, out to the cervix.
        val k = (a - tip) / (0.05f + 0.20f * openFraction(insert))
        return fastExp(-k * k)
    }

    fun createEmptySpeculumMesh(): DynamicGlMesh {
        val mesh = DynamicGlMesh(VERTEX_COUNT, INDEX_COUNT)
        val idx = ShortArray(INDEX_COUNT)
        var k = 0
        var base = 0
        for (g in 0 until GRIDS.size / 2) {
            val cols = GRIDS[g * 2]
            val rows = GRIDS[g * 2 + 1]
            for (r in 0 until rows - 1) {
                for (c in 0 until cols - 1) {
                    val i0 = (base + r * cols + c).toShort()
                    val i1 = (base + r * cols + c + 1).toShort()
                    val i2 = (base + (r + 1) * cols + c).toShort()
                    val i3 = (base + (r + 1) * cols + c + 1).toShort()
                    idx[k++] = i0; idx[k++] = i1; idx[k++] = i2
                    idx[k++] = i1; idx[k++] = i3; idx[k++] = i2
                }
            }
            base += cols * rows
        }
        mesh.setIndices(idx)
        return mesh
    }

    /** Light position (xyz), beam axis (xyz) and intensity, for the skin pass. */
    fun writeLight(frame: SpeculumFrame, insert: Float, on: Boolean, out: FloatArray) {
        val a = proximalDepth(insert) + 0.03f
        val v = -(BLADE_GAP + BLADE_SAG * 0.5f) - 0.02f
        out[0] = frame.cx
        out[1] = frame.cy + frame.dy * a + frame.e2y * v
        out[2] = frame.cz + frame.dz * a + frame.e2z * v
        out[3] = 0f; out[4] = frame.dy; out[5] = frame.dz
        out[6] = if (on) LIGHT_INTENSITY else 0f
    }

    fun anchorFor(frame: SpeculumFrame, insert: Float): SpeculumAnchor {
        val a = proximalDepth(insert) - 0.02f
        val v = -(BLADE_GAP + BLADE_SAG + BLADE_THICK) - 0.08f
        return SpeculumAnchor(
            gripX = frame.cx,
            gripY = frame.cy + frame.dy * a + frame.e2y * v,
            gripZ = frame.cz + frame.dz * a + frame.e2z * v,
            axisX = 0f,
            axisY = frame.dy,
            axisZ = frame.dz,
            radius = 0.14f
        )
    }

    fun updateSpeculumMesh(mesh: DynamicGlMesh, frame: SpeculumFrame, insert: Float) {
        val d = mesh.vertexData
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val ap = proximalDepth(insert)
        val au = upperAngle(insert)
        val al = -lowerAngle(insert)
        var base = 0
        // Blades: a loop around the section (inner face across, then the outer face back), rows from hinge to tip.
        for (blade in 0..1) {
            val upper = blade == 0
            val sign = if (upper) 1f else -1f
            val ang = if (upper) au else al
            val ca = cos(ang)
            val sa = sin(ang)
            val vh = sign * BLADE_GAP
            for (r in 0 until BLADE_ROWS) {
                val t = r.toFloat() / (BLADE_ROWS - 1)
                val l = BLADE_LEN * sin(t * PI.toFloat() * 0.5f)
                val hw = halfWidthAt(l)
                for (c in 0 until BLADE_COLS) {
                    val cc = c % (BLADE_COLS - 1)
                    val outer = cc >= SECTION_HALF
                    val k = if (outer) cc - SECTION_HALF else cc
                    var sAcross = -1f + 2f * k / (SECTION_HALF - 1)
                    if (outer) sAcross = -sAcross
                    // The trough flattens as the tip rounds off, so the end is a thin rounded lip, not a pinched point.
                    val trough = BLADE_SAG * (hw / BLADE_HALF_W) * (1f - sAcross * sAcross)
                    val off = trough + (if (outer) BLADE_THICK else 0f)
                    val lv = sign * off
                    val pa = ap + l * ca - lv * sa
                    val pv = vh + l * sa + lv * ca
                    val pu = sAcross * hw
                    put(d, (base + r * BLADE_COLS + c) * st, frame, pa, pu, pv, c.toFloat() / (BLADE_COLS - 1), t, ZONE_CLEAR)
                }
            }
            computeGridNormals(d, base, BLADE_COLS, BLADE_ROWS, wrapU = true)
            base += BLADE_COLS * BLADE_ROWS
        }

        // Handle: an oval clear tube hanging from the lower blade's outer end, down and out of the body.
        val cl = cos(al)
        val sl = sin(al)
        val hA0 = -sin(HANDLE_TILT)
        val hV0 = -cos(HANDLE_TILT)
        val hA = hA0 * cl - hV0 * sl
        val hV = hA0 * sl + hV0 * cl
        // In-plane perpendicular to the handle (in a, v), and across (u).
        val pA = -hV
        val pV = hA
        // The handle hangs from just under the lower blade, clear of the view down between the blades.
        val rootA = ap - 0.012f
        val rootV = -(BLADE_GAP + BLADE_SAG + BLADE_THICK) - 0.030f
        // A rounded-rectangle grip, a little wider toward its end, ribbed where the fingers hold it.
        tube(
            d, base, frame, HANDLE_COLS, HANDLE_ROWS, rootA, rootV, hA, hV, pA, pV, HANDLE_LEN, 0.044f, 0.028f, ZONE_CLEAR,
            squareness = 0.55f, flare = 0.14f, ribs = 9, ribFrom = 0.38f
        )
        base += HANDLE_COLS * HANDLE_ROWS

        // Light module, seated a little way down inside the handle.
        tube(
            d, base, frame, LIGHT_COLS, LIGHT_ROWS, rootA + hA * 0.07f, rootV + hV * 0.07f, hA, hV, pA, pV,
            0.070f, 0.020f, 0.014f, ZONE_LIGHT
        )
        base += LIGHT_COLS * LIGHT_ROWS

        // Thumb lever: from the top of the collar, where the upper blade hinges, out and down behind the handle,
        // turning with the upper blade; its lower half carries the ratchet teeth that hold the blades open.
        val cu = cos(au)
        val su = sin(au)
        val lA0 = -sin(LEVER_TILT)
        val lV0 = cos(LEVER_TILT)
        val lA = lA0 * cu - lV0 * su
        val lV = lA0 * su + lV0 * cu
        tube(
            d, base, frame, LEVER_COLS, LEVER_ROWS, ap - 0.012f, COLLAR_HALF_V, lA, lV, -lV, lA,
            LEVER_LEN, 0.026f, 0.007f, ZONE_CLEAR,
            squareness = 0.7f, flare = 0.45f, ribs = 7, ribFrom = 0.45f
        )
        base += LEVER_COLS * LEVER_ROWS

        // Collar: a clear rounded-rectangle ring round the blade roots, which the light shines in through.
        collar(d, base, frame, ap - 0.008f)
        mesh.commitVertices()
    }

    /**
     * A capped tube from (a0, v0) along (da, dv) with half-sizes [ru] across and [rp] in-plane. [squareness] squares
     * the section toward a rounded rectangle, [flare] widens it toward the end, and [ribs] raised ridges run round
     * it from [ribFrom] of the way along.
     */
    private fun tube(
        d: FloatArray, base: Int, frame: SpeculumFrame, cols: Int, rows: Int,
        a0: Float, v0: Float, da: Float, dv: Float, pa: Float, pv: Float,
        len: Float, ru: Float, rp: Float, zone: Float,
        squareness: Float = 0f, flare: Float = 0f, ribs: Int = 0, ribFrom: Float = 0f
    ) {
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        for (r in 0 until rows) {
            val t = r.toFloat() / (rows - 1)
            // Rounded ends: the section shrinks to a point over the first and last few percent.
            val e = min(t, 1f - t) / 0.12f
            val cap = if (e >= 1f) 1f else sqrt(max(0f, 1f - (1f - e) * (1f - e)))
            val ca = a0 + da * len * t
            val cv = v0 + dv * len * t
            var grow = 1f + flare * t
            if (ribs > 0 && t > ribFrom && t < 0.94f) {
                val q = (t - ribFrom) / (0.94f - ribFrom) * ribs
                val f = q - kotlin.math.floor(q)
                grow *= 1f + 0.09f * max(0f, 1f - kotlin.math.abs(f - 0.5f) * 4f)
            }
            for (c in 0 until cols) {
                val phi = (c % (cols - 1)).toFloat() / (cols - 1) * 2f * PI.toFloat()
                val cph = cos(phi)
                val sph = sin(phi)
                // Superellipse: pushes the section's sides out toward a rounded rectangle.
                val ex = 1f - 0.5f * squareness
                val qu = kotlin.math.sign(cph) * kotlin.math.abs(cph).pow(ex)
                val qp = kotlin.math.sign(sph) * kotlin.math.abs(sph).pow(ex)
                val pu = qu * ru * cap * grow
                val pp = qp * rp * cap * grow
                put(d, (base + r * cols + c) * st, frame, ca + pa * pp, pu, cv + pv * pp, c.toFloat() / (cols - 1), t, zone)
            }
        }
        computeGridNormals(d, base, cols, rows, wrapU = true)
    }

    /** The collar ring at depth [a]: a rounded rectangle round the blade roots, swept with a round tube. */
    private fun collar(d: FloatArray, base: Int, frame: SpeculumFrame, a: Float) {
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val twoPi = 2f * PI.toFloat()
        fun loopU(th: Float): Float { val c = cos(th); return COLLAR_HALF_U * kotlin.math.sign(c) * kotlin.math.abs(c).pow(0.45f) }
        fun loopV(th: Float): Float { val s = sin(th); return COLLAR_HALF_V * kotlin.math.sign(s) * kotlin.math.abs(s).pow(0.45f) }
        for (r in 0 until COLLAR_ROWS) {
            val th = r.toFloat() / (COLLAR_ROWS - 1) * twoPi
            val u0 = loopU(th)
            val v0 = loopV(th)
            // Outward normal of the loop in (u, v), from its tangent.
            val du = loopU(th + 0.01f) - loopU(th - 0.01f)
            val dv = loopV(th + 0.01f) - loopV(th - 0.01f)
            val tl = sqrt(du * du + dv * dv).coerceAtLeast(1e-6f)
            val nu = dv / tl
            val nv = -du / tl
            for (c in 0 until COLLAR_COLS) {
                val phi = (c % (COLLAR_COLS - 1)).toFloat() / (COLLAR_COLS - 1) * twoPi
                val ra = cos(phi) * COLLAR_R * 1.4f
                val rn = sin(phi) * COLLAR_R
                put(
                    d, (base + r * COLLAR_COLS + c) * st, frame, a + ra, u0 + nu * rn, v0 + nv * rn,
                    c.toFloat() / (COLLAR_COLS - 1), r.toFloat() / (COLLAR_ROWS - 1), ZONE_CLEAR
                )
            }
        }
        computeGridNormals(d, base, COLLAR_COLS, COLLAR_ROWS, wrapU = true)
    }

    private fun put(d: FloatArray, i: Int, f: SpeculumFrame, a: Float, u: Float, v: Float, mu: Float, mv: Float, zone: Float) {
        d[i] = f.cx + u
        d[i + 1] = f.cy + f.dy * a + f.e2y * v
        d[i + 2] = f.cz + f.dz * a + f.e2z * v
        d[i + 6] = mu
        d[i + 7] = mv
        d[i + 8] = 1f
        d[i + 9] = zone
    }

    private fun computeGridNormals(data: FloatArray, base: Int, cols: Int, rows: Int, wrapU: Boolean) {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        for (r in 0 until rows) {
            val rPrev = max(0, r - 1)
            val rNext = min(rows - 1, r + 1)
            for (c in 0 until cols) {
                val cPrev = if (wrapU && c == 0) cols - 2 else max(0, c - 1)
                val cNext = if (wrapU && c == cols - 1) 1 else min(cols - 1, c + 1)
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
                val len = sqrt(nx * nx + ny * ny + nz * nz)
                if (len > 1e-7f) {
                    nx /= len; ny /= len; nz /= len
                } else {
                    nx = 0f; ny = 0f; nz = 1f
                }
                val idx = (base + r * cols + c) * stride
                data[idx + 3] = nx; data[idx + 4] = ny; data[idx + 5] = nz
            }
        }
    }

    private fun fastExp(x: Float): Float = kotlin.math.exp(x)

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Insertion change for a finger drag, given the screen travel of the grip over full insertion (+ = deeper). */
    fun dragToInsertDelta(dragX: Float, dragY: Float, travelX: Float, travelY: Float): Float =
        -BlossomButtPlugDrag.dragToWithdrawDelta(dragX, dragY, -travelX, -travelY)

    /** Insertion after a drag change of [delta]: pushing deeper against the opening blades takes a little more. */
    fun applyDrag(insert: Float, delta: Float): Float {
        val i = insert.coerceIn(0f, 1f)
        val gain = if (delta > 0f) 1f - 0.35f * openFraction(i) else 1f
        return (i + delta * gain).coerceIn(0f, 1f)
    }

    /** Her response to the speculum, as a share of the butt plug's: a mild, clinical feeling. */
    const val AROUSAL_SHARE = 0.3f

    /** Stimulus while it is moved: [AROUSAL_SHARE] of the plug's for the same depth and speed (insert/s). */
    fun stimulusLevel(insert: Float, speedPerSec: Float): Float {
        val motion = min(1f, kotlin.math.abs(speedPerSec) * 0.6f)
        return AROUSAL_SHARE * (0.30f + 0.48f * insert.coerceIn(0f, 1f) + 0.22f * motion)
    }

    /** Where the blade tips reach the cervix. */
    const val CERVIX_REACH = 0.92f
}

/**
 * When she catches her breath at the speculum: a quick push deeper, the blades starting to open, or the tips
 * reaching the cervix. Drawing it out and slow, small moves do nothing, and it can't repeat within
 * [COOLDOWN_MS]. [step] gives the strength (0.5..1) of a flinch, or null.
 */
internal class BlossomSpeculumFlinch {
    private var last = Float.NaN
    private var push = 0f
    private var lastFlinchMs = Long.MIN_VALUE / 2

    fun step(insert: Float, dtSec: Float, nowMs: Long): Float? {
        val prev = last
        last = insert
        if (prev.isNaN()) return null
        // Recent inward travel, fading over about half a second.
        push = push * kotlin.math.exp(-dtSec.coerceAtLeast(0f) / PUSH_FADE_SEC) + max(0f, insert - prev)
        if (nowMs - lastFlinchMs < COOLDOWN_MS) return null
        val strength = when {
            prev < BlossomSpeculumBuilder.CERVIX_REACH && insert >= BlossomSpeculumBuilder.CERVIX_REACH -> 1f
            prev < BlossomSpeculumBuilder.OPEN_START && insert >= BlossomSpeculumBuilder.OPEN_START -> 0.85f
            push > QUICK_PUSH -> min(0.9f, 0.5f + push)
            else -> return null
        }
        push = 0f
        lastFlinchMs = nowMs
        return strength
    }

    companion object {
        const val COOLDOWN_MS = 2_400L
        const val QUICK_PUSH = 0.12f
        const val PUSH_FADE_SEC = 0.45f
    }
}
// AI Studio sync refresh 2026-12-22
