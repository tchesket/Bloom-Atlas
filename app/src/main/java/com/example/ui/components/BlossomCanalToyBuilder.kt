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
 * a slim vibrator, a tampon and a dildo shaped like a penis. Each is a body of revolution on the axis; the tampon
 * also has its string.
 *
 * [insert] runs from 0 (tip just past the opening) to 1 (fully in). The canal wall and the opening stretch round
 * whatever is in them ([wallAt], [openingRadius]).
 */
internal object BlossomCanalToyBuilder {

    const val NONE = 0
    const val VIBRATOR = 1
    const val TAMPON = 2
    const val DILDO = 3
    /** A lifelike penis: the dildo's sculpted shape in living skin, which throbs as it comes (see [PENIS_THROB]). */
    const val PENIS = 4

    /** Material zones (vMat.w) for the renderer's toy pass. */
    const val ZONE_SILICONE = 0f
    const val ZONE_TRIM = 1f
    const val ZONE_COTTON = 2f
    const val ZONE_STRING = 3f
    const val ZONE_GLANS = 4f
    const val ZONE_SCROTUM = 5f
    /** The penis: shaft skin, glans, scrotum, and the smoother, pinker inner skin between the glans and the scar. */
    const val ZONE_SKIN = 6f
    const val ZONE_PENIS_GLANS = 7f
    const val ZONE_PENIS_SCROTUM = 8f
    const val ZONE_INNER_SKIN = 9f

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

    /**
     * Dildo, sculpted on a penis: about 14 cm long and 2.6 cm across the shaft. A glans wider than the shaft with a
     * slanted rim, a notch under it at the frenulum and a slit at its tip; a shaft with the urethral ridge underneath,
     * a shallow groove along the top, a dorsal vein and branching side veins, thickening toward its root; the root
     * ends flat, flush with the back of the scrotum hanging under it. The root and scrotum never go in.
     */
    const val DILDO_LEN = 1.25f
    const val DILDO_R = 0.118f
    private const val DILDO_TIP = 0.10f
    private const val DILDO_GLANS = 0.26f
    private const val DILDO_BASE = 0.30f
    private const val DILDO_END = 0.04f
    /** How far the veins and ridges stand out from the profile at most, as a share of its radius. */
    private const val DILDO_MAX_GAIN = 0.14f
    /** Scrotum: its centre forward of the base and down under the shaft, and its half-sizes along, across and down. */
    private const val SAC_BACK = 0.135f
    private const val SAC_DOWN = 0.135f
    private const val SAC_RA = 0.13f
    private const val SAC_RU = 0.165f
    private const val SAC_RV = 0.125f

    /** Clearance kept between the canal wall and the item. */
    const val WALL_CLEAR = 0.006f

    private const val VIB_COLS = 33
    private const val VIB_ROWS = 80
    private const val TAMP_COLS = 33
    private const val TAMP_ROWS = 44
    private const val STRING_COLS = 7
    private const val STRING_ROWS = 40
    private const val DILDO_COLS = 97
    private const val DILDO_ROWS = 110
    private const val SAC_COLS = 45
    private const val SAC_ROWS = 31

    private fun grids(kind: Int): IntArray = when (kind) {
        VIBRATOR -> intArrayOf(VIB_COLS, VIB_ROWS)
        DILDO, PENIS -> intArrayOf(DILDO_COLS, DILDO_ROWS, SAC_COLS, SAC_ROWS)
        else -> intArrayOf(TAMP_COLS, TAMP_ROWS, STRING_COLS, STRING_ROWS)
    }

    /** Where the scene last built the item (render thread → touch handling); null while there is none. */
    @Volatile
    var publishedAnchor: BlossomSpeculumBuilder.SpeculumAnchor? = null

    fun length(kind: Int): Float = when (kind) {
        VIBRATOR -> VIB_LEN
        DILDO, PENIS -> DILDO_LEN
        else -> TAMP_LEN
    }

    fun radius(kind: Int): Float = when (kind) {
        VIBRATOR -> VIB_R
        DILDO, PENIS -> DILDO_R
        else -> TAMP_R
    }

    /** The items that stir her when moved (the tampon does not). */
    fun isToy(kind: Int): Boolean = kind == VIBRATOR || isPenisShaped(kind)

    /** The dildo and the penis share the sculpted shape (and its grip). */
    fun isPenisShaped(kind: Int): Boolean = kind == DILDO || kind == PENIS

    /** How much the penis swells at the height of a throb (share of its radius). */
    const val PENIS_THROB = 0.045f
    /** Where the circumcision scar runs round the shaft, back from the tip. */
    private const val PENIS_SCAR = DILDO_GLANS + 0.065f
    /** Length over which the penis's root rounds off. */
    private const val PENIS_ROOT = 0.11f

    /**
     * Tip depth past the opening: barely in at 0; at 1 the vibrator or dildo is deep in the (tented) canal and the
     * tampon is wholly inside.
     */
    fun tipDepth(kind: Int, insert: Float): Float {
        if (kind == PENIS) return 0.10f + 0.62f * insert.coerceIn(PENIS_HOVER, PENIS_MAX_INSERT)
        val i = insert.coerceIn(0f, 1f)
        return if (kind == TAMPON) 0.08f + 0.46f * i else 0.10f + 0.62f * i
    }

    /**
     * The penis travels further than the other items. It starts out in front of her ([PENIS_HOVER]: its tip a couple
     * of centimetres off the opening, the gap between them plain to see), and it can be pushed on past 1 until its
     * tip presses on the cervix ([PENIS_CERVIX_INSERT]) and pushes the vault back a little ([PENIS_MAX_INSERT]).
     */
    const val PENIS_HOVER = -0.55f
    const val PENIS_CERVIX_INSERT = 1.07f
    const val PENIS_MAX_INSERT = 1.22f

    /** Where the penis's tip meets the opening (its tip depth is 0 there). */
    const val PENIS_AT_OPENING = -0.10f / 0.62f

    fun minInsert(kind: Int): Float = if (kind == PENIS) PENIS_HOVER else 0f
    fun maxInsert(kind: Int): Float = if (kind == PENIS) PENIS_MAX_INSERT else 1f

    /** Where an item starts when it is picked: barely in, except the penis, which hovers in front of her. */
    fun startInsert(kind: Int): Float = if (kind == PENIS) PENIS_HOVER else 0f

    /** Whether any of the item is inside her. */
    fun isInside(kind: Int, insert: Float): Boolean = tipDepth(kind, insert) > 0f

    /**
     * How much of a push gets through as the penis goes in (0..1, 1 = all of it): a little resistance from the moment
     * its tip meets the opening until the rim of the glans is past it, when she gives; then none, until its tip
     * presses on the cervix and the vault has to be pushed back.
     */
    fun penisPushGive(insert: Float): Float {
        val tip = tipDepth(PENIS, insert)
        val entry = smoothStep(-0.012f, 0.03f, tip) * (1f - smoothStep(0.17f, 0.27f, tip))
        val cervix = smoothStep(PENIS_CERVIX_INSERT - 0.02f, PENIS_CERVIX_INSERT + 0.04f, insert)
        return (1f - 0.58f * entry) * (1f - 0.55f * cervix)
    }

    /** Insertion of [kind] after a drag change of [delta]: within the item's own travel, pushes in met by [penisPushGive]. */
    fun applyDrag(kind: Int, insert: Float, delta: Float): Float {
        val lo = minInsert(kind)
        val hi = maxInsert(kind)
        val d = if (kind == PENIS && delta > 0f) delta * penisPushGive(insert) else delta
        return (insert.coerceIn(lo, hi) + d).coerceIn(lo, hi)
    }

    /** The item's radius [s] back from its tip (0 past either end), the same all round. */
    fun profileR(kind: Int, s: Float): Float {
        val len = length(kind)
        if (s < 0f || s > len) return 0f
        val r = radius(kind)
        if (kind == PENIS) return penisR(s)
        if (isPenisShaped(kind)) return dildoR(s)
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
            k = max(k, if (s > len - end) 0.08f else 0f)
        }
        return r * k
    }

    /**
     * Dildo profile: a rounded glans swelling to its rim, the groove behind the rim, a shaft that thickens a little
     * toward its root, the root widening slightly, and a flat base.
     */
    private fun dildoR(s: Float): Float {
        val r = DILDO_R
        if (s < DILDO_TIP) {
            val q = s / DILDO_TIP
            return r * 0.90f * sqrt(max(0f, q * (2f - q)))
        }
        if (s < DILDO_GLANS) {
            // The glans widens to the rim (corona) just before the groove.
            val q = (s - DILDO_TIP) / (DILDO_GLANS - DILDO_TIP)
            val rim = exp(-((q - 0.85f) / 0.12f) * ((q - 0.85f) / 0.12f))
            val groove = exp(-((q - 1.0f) / 0.07f) * ((q - 1.0f) / 0.07f))
            return r * (0.90f + 0.14f * q + 0.07f * rim - 0.15f * groove)
        }
        val root0 = DILDO_LEN - 0.12f
        if (s < root0) {
            val q = (s - DILDO_GLANS) / (root0 - DILDO_GLANS)
            val groove = exp(-(q / 0.03f) * (q / 0.03f))
            return r * (0.94f + 0.08f * smoothStep(0f, 0.5f, q) - 0.035f * groove)
        }
        val end0 = DILDO_LEN - DILDO_END
        if (s < end0) return r * (1.02f + 0.08f * smoothStep(root0, end0, s))
        val q = ((s - end0) / DILDO_END).coerceIn(0f, 1f)
        return r * 1.10f * sqrt(max(0f, 1f - q * q))
    }

    /** The penis's profile: the dildo's, but its root rounds off softly over [PENIS_ROOT] instead of a flat base. */
    private fun penisR(s: Float): Float {
        val end0 = DILDO_LEN - PENIS_ROOT
        if (s < end0) return dildoR(s)
        val q = ((s - end0) / PENIS_ROOT).coerceIn(0f, 1f)
        return dildoR(end0) * sqrt(max(0f, 1f - q * q))
    }

    /** How far the dildo droops (down in v) at [s]: straight where it can go in, bending gently toward its root. */
    private fun dildoBend(s: Float): Float {
        val q = ((s - 0.55f) / (DILDO_LEN - 0.55f)).coerceIn(0f, 1f)
        return -0.07f * q * q
    }

    /** One vein: a raised line along the shaft at angle [path], from [s0] to [s1], [w] wide (radians). */
    private fun vein(s: Float, phi: Float, path: Float, w: Float, s0: Float, s1: Float, h: Float): Float {
        if (s < s0 || s > s1) return 0f
        val d = angleDiff(phi, path) / w
        val along = smoothStep(s0, s0 + 0.08f, s) * (1f - smoothStep(s1 - 0.08f, s1, s))
        return h * exp(-d * d) * along
    }

    /**
     * The dildo's surface relief at (s, phi), as a radius gain: veins and ridges along the shaft, the frenulum, the
     * notch under the rim and the slit at the tip. phi = pi/2 is the top (toward her front wall).
     */
    private fun dildoSurface(s: Float, phi: Float): Float {
        val pi = PI.toFloat()
        val dUnder = angleDiff(phi, -0.5f * pi)
        val dTop = angleDiff(phi, 0.5f * pi)
        var g = 0f
        // The slit at the tip, running top to bottom.
        if (s < 0.035f) {
            val c = cos(phi) / 0.10f
            g -= 0.22f * exp(-c * c) * (1f - s / 0.035f)
        }
        // The rim dips into a notch underneath, where the frenulum runs back from it.
        val notch = exp(-(dUnder / 0.38f) * (dUnder / 0.38f))
        val rimS = (s - (DILDO_GLANS - 0.035f)) / 0.03f
        g -= 0.06f * notch * exp(-rimS * rimS)
        val fren = exp(-(dUnder / 0.14f) * (dUnder / 0.14f)) * smoothStep(DILDO_TIP, DILDO_TIP + 0.05f, s) *
            (1f - smoothStep(DILDO_GLANS - 0.04f, DILDO_GLANS + 0.06f, s))
        g += 0.04f * fren
        val shaft = smoothStep(DILDO_GLANS + 0.01f, DILDO_GLANS + 0.08f, s) * (1f - smoothStep(DILDO_LEN - 0.10f, DILDO_LEN - 0.04f, s))
        if (shaft > 0f) {
            // The urethral ridge along the underside, and a shallow groove along the top between the two bodies.
            g += 0.055f * exp(-(dUnder / 0.32f) * (dUnder / 0.32f)) * shaft
            g -= 0.025f * exp(-(dTop / 0.22f) * (dTop / 0.22f)) * shaft
            // The dorsal vein, a little off the top line, and branching side veins that come and go.
            var v = vein(s, phi, 0.5f * pi + 0.20f * sin(s * 3.7f), 0.105f, DILDO_GLANS + 0.04f, DILDO_LEN - 0.06f, 0.12f)
            v += vein(s, phi, 0.30f + 0.22f * sin(s * 4.3f + 0.5f), 0.098f, DILDO_GLANS + 0.10f, 1.05f, 0.11f)
            v += vein(s, phi, 2.80f + 0.24f * sin(s * 3.9f + 1.7f), 0.105f, DILDO_GLANS + 0.06f, 1.15f, 0.11f)
            v += vein(s, phi, -0.42f + 0.16f * sin(s * 5.1f + 2.2f), 0.084f, 0.55f, DILDO_LEN - 0.08f, 0.09f)
            v += vein(s, phi, 3.62f + 0.18f * sin(s * 4.7f), 0.084f, 0.48f, 1.10f, 0.09f)
            // Branches crossing between them.
            val b1 = ((s - 0.62f) / 0.28f).coerceIn(0f, 1f)
            v += vein(s, phi, 0.30f + 0.22f * sin(s * 4.3f + 0.5f) + 1.05f * b1, 0.070f, 0.62f, 0.90f, 0.08f)
            val b2 = ((s - 0.78f) / 0.25f).coerceIn(0f, 1f)
            v += vein(s, phi, 2.80f + 0.24f * sin(s * 3.9f + 1.7f) - 0.95f * b2, 0.070f, 0.78f, 1.03f, 0.08f)
            g += min(v, 0.12f) * shaft
        }
        return g
    }

    private fun angleDiff(a: Float, b: Float): Float {
        val twoPi = 2f * PI.toFloat()
        var d = (a - b) % twoPi
        if (d > PI.toFloat()) d -= twoPi
        if (d < -PI.toFloat()) d += twoPi
        return d
    }

    /**
     * The canal wall round the item at depth [a]: writes the radius it is held at (clearance included) into
     * `out[0]` and how strongly it is held into `out[1]` (1 along the item, fading past its ends).
     */
    fun wallAt(kind: Int, insert: Float, a: Float, out: FloatArray) {
        val tip = tipDepth(kind, insert)
        val back = tip - length(kind)
        val r = radius(kind)
        // The dildo's veins and ridges stand proud of its profile.
        val relief = if (isPenisShaped(kind)) 1f + DILDO_MAX_GAIN else 1f
        when {
            tip <= 0f -> {
                // Not yet in her (the penis hovering in front of her): nothing holds the canal or the opening.
                out[0] = 0.55f * r + WALL_CLEAR
                out[1] = 0f
            }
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
                out[0] = max(profileR(kind, tip - a) * relief, 0.55f * r) + WALL_CLEAR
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
    fun updateMesh(
        mesh: DynamicGlMesh, kind: Int, frame: BlossomSpeculumBuilder.SpeculumFrame, insert: Float, buzz: Float, stain: Float = 0f,
        wet: Float = 0f, wetReach: Float = 0f, throb: Float = 0f
    ) {
        val d = mesh.vertexData
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val tip = tipDepth(kind, insert)
        val len = length(kind)
        val shaking = kind == VIBRATOR && buzz != 0f
        val ja = if (shaking) 0.0025f * sin(buzz * 33.1f) else 0f
        val ju = if (shaking) 0.0040f * sin(buzz * 91.7f) else 0f
        val jv = if (shaking) 0.0040f * cos(buzz * 57.3f) else 0f
        val g = grids(kind)
        val cols = g[0]
        val rows = g[1]
        val twoPi = 2f * PI.toFloat()
        for (r in 0 until rows) {
            val t = r.toFloat() / (rows - 1)
            val s = t * len
            val base = profileR(kind, s)
            // The part that has been inside her carries her wetness (see [wetAt]).
            val wetHere = wetAt(kind, s, wet, wetReach)
            val zone = when {
                kind == TAMPON -> ZONE_COTTON
                kind == DILDO -> if (s < DILDO_GLANS) ZONE_GLANS else ZONE_SILICONE
                kind == PENIS -> when {
                    s < DILDO_GLANS -> ZONE_PENIS_GLANS
                    s < PENIS_SCAR -> ZONE_INNER_SKIN
                    else -> ZONE_SKIN
                }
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
                if (isPenisShaped(kind)) rr *= 1f + dildoSurface(s, phi)
                if (kind == PENIS) {
                    // The faint ridge of the circumcision scar, and the swell of each throb (less in the glans).
                    rr *= 1f + 0.012f * exp(-((s - PENIS_SCAR) / 0.012f).let { it * it }) +
                        PENIS_THROB * throb.coerceIn(0f, 1f) * (if (s < DILDO_GLANS) 0.6f else 1f)
                }
                val bend = if (isPenisShaped(kind)) dildoBend(s) else 0f
                put(d, (r * cols + c) * st, frame, tip - s + ja, rr * cos(phi) + ju, rr * sin(phi) + jv + bend,
                    c.toFloat() / (cols - 1), t, zone)
                // The tampon carries how much blood it has picked up (the renderer stains it from the tip back);
                // everything else how wet it is from her.
                d[(r * cols + c) * st + 8] = if (kind == TAMPON) stain.coerceIn(0f, 1f) else wetHere
            }
        }
        computeGridNormals(d, 0, cols, rows)
        if (kind == TAMPON) buildString(d, cols * rows, frame, tip - len + 0.01f)
        if (isPenisShaped(kind)) {
            buildSac(d, cols * rows, frame, tip - len + SAC_BACK, -SAC_DOWN + dildoBend(len - SAC_BACK),
                if (kind == PENIS) ZONE_PENIS_SCROTUM else ZONE_SCROTUM)
        }
        mesh.commitVertices()
    }

    /**
     * The scrotum: one sac hanging under the dildo's root, two testicles filling out its lower half on either side
     * of the seam (raphe) down its middle, fuller and lower where it hangs.
     */
    private fun buildSac(d: FloatArray, base: Int, frame: BlossomSpeculumBuilder.SpeculumFrame, ac: Float, vc: Float, zone: Float) {
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val twoPi = 2f * PI.toFloat()
        for (r in 0 until SAC_ROWS) {
            val th = r.toFloat() / (SAC_ROWS - 1) * PI.toFloat()
            val ct = cos(th)
            val sth = sin(th)
            for (c in 0 until SAC_COLS) {
                val phi = (c % (SAC_COLS - 1)).toFloat() / (SAC_COLS - 1) * twoPi
                val cp = cos(phi)
                val sp = sin(phi)
                val un = sth * cp
                val low = smoothStep(0.1f, -0.7f, sth * sp)
                // Two lobes low down either side, the seam between them, and the sag.
                var k = 1f + 0.11f * low * (exp(-((un - 0.52f) / 0.30f) * ((un - 0.52f) / 0.30f)) +
                    exp(-((un + 0.52f) / 0.30f) * ((un + 0.52f) / 0.30f)))
                k *= 1f - 0.10f * low * exp(-(un / 0.10f) * (un / 0.10f))
                val sag = if (sp < 0f) 1f + 0.16f * -sp * sth else 1f
                put(d, (base + r * SAC_COLS + c) * st, frame, ac + SAC_RA * ct * k, SAC_RU * un * k,
                    vc + SAC_RV * sth * sp * k * sag, c.toFloat() / (SAC_COLS - 1), r.toFloat() / (SAC_ROWS - 1), zone)
                d[(base + r * SAC_COLS + c) * st + 8] = 0f
            }
        }
        computeGridNormals(d, base, SAC_COLS, SAC_ROWS)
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
        if (kind != TAMPON) {
            val sGrip = if (isPenisShaped(kind)) DILDO_LEN - DILDO_BASE else VIB_LEN - 0.12f
            val a = tipDepth(kind, insert) - sGrip
            val v = if (isPenisShaped(kind)) dildoBend(sGrip) else 0f
            gx = frame.cx
            gy = frame.cy + frame.dy * a + frame.e2y * v
            gz = frame.cz + frame.dz * a + frame.e2z * v
        } else {
            // The string's last ring, averaged.
            val base = (TAMP_COLS * TAMP_ROWS + (STRING_ROWS - 1) * STRING_COLS) * st
            gx = d[base]; gy = d[base + 1]; gz = d[base + 2]
        }
        return BlossomSpeculumBuilder.SpeculumAnchor(
            gripX = gx, gripY = gy, gripZ = gz,
            axisX = 0f, axisY = frame.dy, axisZ = frame.dz,
            radius = if (kind == TAMPON) 0.14f else 0.16f
        )
    }

    /**
     * Where her hand holds the vibrator or dildo (world position): partway along the shaft, so the hand stays just
     * outside her body (within her reach) through the whole stroke. Writes x, y, z into [out]; false for the tampon.
     */
    fun handGrip(kind: Int, frame: BlossomSpeculumBuilder.SpeculumFrame, insert: Float, out: FloatArray): Boolean {
        if (!isToy(kind)) return false
        val sGrip = handGripS(kind)
        val a = tipDepth(kind, insert) - sGrip
        val v = if (isPenisShaped(kind)) dildoBend(sGrip) else 0f
        out[0] = frame.cx
        out[1] = frame.cy + frame.dy * a + frame.e2y * v
        out[2] = frame.cz + frame.dz * a + frame.e2z * v
        return true
    }

    /** How far back from the tip her hand holds the toy: near its base, just in front of the dildo's scrotum. */
    fun handGripS(kind: Int): Float = if (isPenisShaped(kind)) 0.86f else 0.88f

    /**
     * How wet the item is [s] back from its tip (0..1): [wet] over the length that has been inside her ([wetReach],
     * the deepest its tip has gone past the opening), thinning out over the last few millimetres. The tampon soaks up
     * blood instead.
     */
    fun wetAt(kind: Int, s: Float, wet: Float, wetReach: Float): Float {
        if (kind == TAMPON || wet <= 0f || wetReach <= 0f) return 0f
        return wet.coerceIn(0f, 1f) * (1f - smoothStep(wetReach - 0.03f, wetReach + 0.05f, s))
    }

    /** Times (s from the start) of the penis's throbs as it comes, and how strong each is. */
    val THROB_TIMES = floatArrayOf(0f, 0.75f, 1.5f, 2.3f, 3.2f, 4.2f)
    private val THROB_SIZES = floatArrayOf(1f, 0.95f, 0.85f, 0.7f, 0.5f, 0.32f)

    /** Each throb's spurt as its share of the load (they add up to one load). */
    val SPURT_SHARES: FloatArray = THROB_SIZES.sum().let { total -> FloatArray(THROB_SIZES.size) { THROB_SIZES[it] / total } }

    /** How swollen the penis is [t] seconds after it starts to come (0..1): a quick swell at each throb, weakening. */
    fun penisThrobAt(t: Float): Float {
        var v = 0f
        for (i in THROB_TIMES.indices) {
            val d = (t - THROB_TIMES[i]) / 0.13f
            v = max(v, THROB_SIZES[i] * exp(-d * d))
        }
        return v
    }

    /** How much wetter a stroke leaves it: [travel] is how far in or out it has moved (insertion units) while in her. */
    fun wetAfter(wet: Float, travel: Float): Float = (wet + abs(travel) * 0.16f * (1f - 0.35f * wet)).coerceIn(0f, 1f)

    /** Where the scene last put her grip on the toy (render thread → touch handling); null without a toy. */
    @Volatile
    var publishedHandGrip: FloatArray? = null

    /** Insertion after a drag change of [delta]. */
    fun applyDrag(insert: Float, delta: Float): Float = (insert.coerceIn(0f, 1f) + delta).coerceIn(0f, 1f)

    /**
     * Stimulus from the vibrator or dildo: deeper and faster is more, and deep, vigorous use (or a running vibrator
     * held deep) reaches full stimulation, enough to take her to climax. While the vibrator vibrates it counts as
     * full motion even when held still. The tampon gives none.
     */
    fun stimulusLevel(kind: Int, insert: Float, speedPerSec: Float, vibrating: Boolean): Float {
        if (!isToy(kind) || !isInside(kind, insert)) return 0f
        val motion = if (vibrating) 1f else min(1f, abs(speedPerSec) * 0.6f)
        return (0.36f + 0.44f * insert.coerceIn(0f, 1f) + 0.30f * motion).coerceIn(0f, 1f)
    }

    /**
     * How deep the penis is, as a share of how far it can go (0 at the opening or outside, 1 pressed on the cervix):
     * what her legs and the semen inside her respond to.
     */
    fun penetration(kind: Int, insert: Float): Float {
        if (!isToy(kind)) return 0f
        val tip = tipDepth(kind, insert)
        return (tip / tipDepth(PENIS, PENIS_MAX_INSERT)).coerceIn(0f, 1f)
    }

    private fun put(d: FloatArray, i: Int, f: BlossomSpeculumBuilder.SpeculumFrame, a: Float, u: Float, v: Float, mu: Float, mv: Float, zone: Float) {
        d[i] = f.cx + (if (f.flip) -u else u)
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

/**
 * Counts the penis's thrusts in her: a stroke is in past [deep] and back out past [out]. Enough of them in quick
 * succession ([strokesToFinish] within [windowMs]) and he comes; then the count starts again.
 */
internal class PenisStrokeCounter(
    val strokesToFinish: Int = 8,
    val windowMs: Long = 12_000L,
    val deep: Float = 0.55f,
    val out: Float = 0.25f
) {
    private val times = ArrayDeque<Long>()
    private var wasDeep = false

    /** Feeds the insertion each frame; true at the stroke that makes him come. */
    fun onInsert(insert: Float, nowMs: Long): Boolean {
        if (insert > deep) {
            wasDeep = true
        } else if (wasDeep && insert < out) {
            wasDeep = false
            times.addLast(nowMs)
        }
        while (times.isNotEmpty() && nowMs - times.first() > windowMs) times.removeFirst()
        if (times.size >= strokesToFinish) {
            times.clear()
            return true
        }
        return false
    }

    /** Strokes counted in the current run. */
    val strokes: Int get() = times.size
}

/**
 * How close the penis is to coming, and what the phone does about it.
 *
 * Quick, full thrusts in her build him up ([PenisStrokeCounter] counts them); the stroke that finishes the count
 * makes him ready, and he comes as he next pushes in deep, or a moment later wherever he is. While he is moved the
 * phone buzzes, lightly at first and hard just before he comes ([buzz]); held still or let go, the buzz dies away
 * within a fraction of a second. As he comes the phone gives two or three short, hard pulses, in time with his first
 * throbs ([COME_PULSE_TIMINGS]).
 */
/** Ten quick taps in a row on the penis make him come, wherever he is (each tap within [GAP_MS] of the last). */
internal class PenisTapTrigger {
    var taps = 0
        private set
    private var lastMs = Long.MIN_VALUE / 2

    /** Counts a tap; true on the tenth in a row, which starts the count again. */
    fun onTap(nowMs: Long): Boolean {
        taps = if (nowMs - lastMs <= GAP_MS) taps + 1 else 1
        lastMs = nowMs
        if (taps >= TAPS_TO_COME) {
            taps = 0
            return true
        }
        return false
    }

    companion object {
        const val TAPS_TO_COME = 10
        const val GAP_MS = 700L
    }
}

internal class PenisArousal(val counter: PenisStrokeCounter = PenisStrokeCounter()) {
    /** How close he is (0..1). */
    var level = 0f
        private set
    /** How much he is being moved just now (0..1). */
    var motion = 0f
        private set
    private var readySinceMs = -1L

    /** Whether he will come at the next deep push. */
    val ready: Boolean get() = readySinceMs >= 0L

    /**
     * Feeds a frame: the insertion, its speed (insertion per second), the frame time, the clock, and whether he may
     * come now (not too soon after the last time, and room in her for more). True on the frame he comes.
     */
    /** He comes now (ten taps): back to calm, as after any other time. */
    fun forceCome() {
        level = 0f
        readySinceMs = -1L
    }

    fun step(insert: Float, speedPerSec: Float, dtSec: Float, nowMs: Long, mayCome: Boolean): Boolean {
        val dt = dtSec.coerceIn(0f, 0.1f)
        val inside = BlossomCanalToyBuilder.isInside(BlossomCanalToyBuilder.PENIS, insert)
        if (counter.onInsert(insert, nowMs) && mayCome && readySinceMs < 0L) readySinceMs = nowMs
        var came = false
        if (readySinceMs >= 0L) {
            if (!mayCome) {
                readySinceMs = -1L
            } else if (insert > counter.deep || nowMs - readySinceMs > READY_MAX_MS) {
                came = true
                readySinceMs = -1L
            }
        }
        // Each counted stroke brings him closer, and so does being deep in her; ready, he is at the edge.
        val target = if (readySinceMs >= 0L) {
            1f
        } else {
            ((counter.strokes + (if (inside) 0.7f * insert.coerceIn(0f, 1f) else 0f)) / counter.strokesToFinish).coerceIn(0f, 0.97f)
        }
        level += (target - level) * min(1f, dt * (if (target > level) 3.5f else 0.7f))
        if (came) level = 0f
        // Only movement in her counts, and it fades fast once he is still.
        val m = if (inside) min(1f, abs(speedPerSec) / MOTION_FULL_SPEED) else 0f
        motion = if (m > motion) motion + (m - motion) * min(1f, dt * 30f) else motion * exp(-dt / MOTION_FADE_SEC)
        if (motion < 0.004f) motion = 0f
        return came
    }

    /** How hard the phone should buzz now (0..1): light while he is far off, strong at the edge, nothing when still. */
    val buzz: Float
        get() = if (motion <= 0f) 0f else (motion * (BUZZ_FLOOR + (1f - BUZZ_FLOOR) * level * level * level)).coerceIn(0f, 1f)

    companion object {
        /** Insertion speed (per second) that counts as full movement. */
        const val MOTION_FULL_SPEED = 0.9f
        /** How quickly the buzz dies away once he is still (time constant, s). */
        const val MOTION_FADE_SEC = 0.08f
        /** The buzz while he is far from coming, at full movement. */
        const val BUZZ_FLOOR = 0.12f
        /** Ready, he comes at the next deep push or after this long. */
        const val READY_MAX_MS = 900L

        /** The pulses as he comes (vibration waveform, ms on and off): in time with his first throbs. */
        val COME_PULSE_TIMINGS_3 = longArrayOf(0L, 120L, 630L, 110L, 640L, 95L)
        val COME_PULSE_AMPS_3 = intArrayOf(0, 255, 0, 250, 0, 225)
        val COME_PULSE_TIMINGS_2 = longArrayOf(0L, 130L, 620L, 115L)
        val COME_PULSE_AMPS_2 = intArrayOf(0, 255, 0, 240)
    }
}

/**
 * When the penis pushing on her cervix makes her moan: the moment its tip reaches the cervix on the way in, or a firm
 * push on into it while it is there, at most once every [COOLDOWN_MS]. [step] gives the moan's strength (0.55..1).
 */
internal class PenisCervixPress {
    private var last = Float.NaN
    private var push = 0f
    private var lastMs = Long.MIN_VALUE / 2

    fun step(insert: Float, dtSec: Float, nowMs: Long): Float? {
        val prev = last
        last = insert
        if (prev.isNaN()) return null
        val at = BlossomCanalToyBuilder.PENIS_CERVIX_INSERT
        push = push * exp(-dtSec.coerceAtLeast(0f) / 0.4f) + if (insert > at) max(0f, insert - prev) else 0f
        if (nowMs - lastMs < COOLDOWN_MS) return null
        val strength = when {
            prev < at && insert >= at -> 0.70f + min(0.30f, (insert - prev) * 6f)
            push > FIRM_PUSH -> min(1f, 0.55f + 4f * push)
            else -> return null
        }
        push = 0f
        lastMs = nowMs
        return strength
    }

    companion object {
        const val COOLDOWN_MS = 1_300L
        const val FIRM_PUSH = 0.05f
    }
}
// AI Studio sync refresh 2026-12-22
