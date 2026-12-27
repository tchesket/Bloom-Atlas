package com.example.ui.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v84.0 Milestone 1 — Unified 3D Craniofacial-Cervical SDF & Feature-Conforming Anatomical Topology.
 *
 * Architectural foundations:
 *  1. True Feature-Conforming Anatomical Quad Topology (NOT a displaced UV sphere):
 *     - Pole-free 6x6 quad crown cap stitched 1-to-1 onto a 24-column craniofacial-cervical shell.
 *     - Explicit concentric annular quad loops inserted around BOTH eyes (3 concentric rings -> 24
 *       subdivided orbital/crease/tarsal/margin rings, 80 vertices around each almond aperture) and
 *       around the mouth (3 concentric rings -> 24 perioral/vermilion/lip-roll/fissure rings, 96
 *       vertices around the lip parting loop), designed cleanly for Milestone 2 integrated eyelids
 *       and true openable oral sleeve.
 *     - 3 levels of Catmull-Clark subdivision (~33,121 head+neck vertices + 1,344 ear vertices =
 *       ~34,465 total vertices, fitting cleanly in 16-bit ShortArray indices — ~3x leaner and faster
 *       to animate than v83's 102k UV sphere while delivering finer feature-aligned edge density).
 *  2. Unified 3D Anatomical Craniofacial + Cervical Signed Distance Field:
 *     - Layered true 3D skeletal foundation (neurocranium, frontal dome, bilateral zygomatic arches,
 *       cylindrical maxilla dental arch, V-tapered 3D horseshoe mandible & delicate chin symphysis)
 *       smoothly unioned (`smin`) into an open-top continuous cervical column matching
 *       [BlossomSdfBodyBuilder.evaluateBodySdf] identically below `y = 5.26f`.
 *     - Sculpted 3D orbital sockets with smooth eyeball-conforming eyelid blend (zero hard Z-clamp),
 *       continuous straight-to-subtly-concave feminine nasal bridge/tip/alae with carved 3D nostril
 *       cavities, concave philtrum, and rolled vermilion lips following the cylindrical dental arch.
 *     - Analytical central-difference SDF gradient normals eliminate UV-pole shading pinches and
 *       jaw-to-neck lighting breaks.
 *  3. Genuinely Continuous Head-to-Neck-to-Body Connection:
 *     - Removes `blossomBodyMesh`'s overlapping capped neck dome above [NECK_STITCH_Y] (`5.18f`) via
 *       a reversible v84 index buffer, projects `blossomBodyMesh`'s cut neck loop onto the exact
 *       `y = NECK_STITCH_Y` zero-isosurface contour of `evaluateBodySdf`, and snaps `v84`'s bottom
 *       boundary ring 1-to-1 onto that exact contour polygon with matching SDF normals, material
 *       attributes, and cervical rotation weights.
 *     - Toggling `betaV84CraniofacialSdf` OFF restores `blossomBodyMesh` and `v83` bit-identically.
 */
internal object BlossomCraniofacialV84Builder {

    // Exact stitch plane on the smooth mid-lower cervical column:
    // - Strictly above clavBreathEnv's 5.26f GPU vertex-shader breathing cutoff (0.000 breathing crack!)
    // - Neck cylinder radius <= 0.355 < 0.38 around full 360 deg perimeter (uniform lateral neck weight!)
    internal const val NECK_STITCH_Y = 5.27f
    private const val BODY_NECK_CUT_Y = 5.252f

    // Subdivision depth: 552 base quads (incl. 3D oral sleeve) -> ~35,328 quads (~35,425 head+neck verts).
    private const val SUBDIV_LEVELS = 3

    // Milestone 2+ likeness-calibrated eye & mouth landmark coordinates locked to Blossom's live eye/lash/waterline/oral frame
    internal const val EYE_CENTER_X = 0.252f
    internal const val EYE_CENTER_Y = 0.048f
    internal const val EYE_CENTER_Z = 0.542f

    /**
     * v85 orbital set-back (reference profile): the eyes, lids and infraorbital cheek sit further behind the
     * nasal bridge, lips and chin. The whole orbit is recessed as one unit (constant over the eyeball, fading
     * out toward the midline, forehead and mid-cheek) so the lids still wrap a convex eye — no sunken holes.
     * The sculpt layers are authored around [SCULPT_EYE_CENTER_Z]; the real eyeball sits at [EYE_CENTER_Z].
     */
    internal const val ORBIT_RECESS = 0.024f
    private const val SCULPT_EYE_CENTER_Z = EYE_CENTER_Z + ORBIT_RECESS
    internal const val EYE_RADIUS = 0.138f
    /** Refined head: each eye toes in ~2.5 deg so the gaze converges at ~70 cm instead of running parallel. */
    internal const val REFINED_EYE_CONVERGENCE_RAD = 0.044f
    internal const val EYE_HALF_W = 0.128f
    internal const val LIP_HALF_W = 0.178f
    internal const val LIP_PART_CENTER_Y = -0.415f

    // One resting curve for the sculpt, mouth loops, lip pigment and jaw animation.
    internal const val LIP_CORNER_RISE = 0.029f
    internal fun lipPartYAt(lipU: Float) = LIP_PART_CENTER_Y + LIP_CORNER_RISE * lipU * lipU

    internal const val V84_JAW_OPEN_MAX_RAD = 0.194f

    /**
     * Dedicated v84 curved almond eyelid aperture curves matching the four-panel reference:
     * - Harmonious almond opening (EYE_HALF_W = 0.128f inside EYE_RADIUS = 0.138f) closing cleanly to
     *   gap=0 at eyeU=+-0.94 so upper and lower lids meet in a crisp tapered corner with zero sideways stretch.
     * - Gracefully arched upper lid overlapping only the top ~12-15% of the iris naturally.
     * - Gently rising lower edge cradling the lower rim of the iris with subtle upward outer canthal tilt.
     */
    // Lid opening: the visible upper edge covers the top ~2 mm of the iris and the lower edge sits at its bottom, a
    // ~9.5 mm adult opening; the shader repeats these (VulvaGlRenderer, lidContact85 / uLidY84)
    internal const val UPPER_LID_RISE = 0.0440f
    // A small central hood keeps the lid relaxed. It fades out toward the canthi.
    internal const val UPPER_LID_HOOD = 0.0026f
    internal const val LOWER_LID_DROP = 0.0370f

    internal fun evaluateV84UpperCutY(eyeU: Float, refinedBaseline: Boolean = false): Float {
        val uNorm = (eyeU / 0.94f).coerceIn(-1f, 1f)
        val s = (1f - uNorm * uNorm).coerceAtLeast(0f)
        val taperH = Math.pow(s.toDouble(), if (uNorm >= 0f) 0.78 else 0.72).toFloat()
        val canthalTilt = 0.0085f * uNorm
        val hood = if (refinedBaseline) 0f else UPPER_LID_HOOD
        return 0.0420f + canthalTilt + (UPPER_LID_RISE + 0.0030f * uNorm) * taperH - hood * s * s * s
    }

    internal fun evaluateV84LowerCutY(eyeU: Float, refinedBaseline: Boolean = false): Float {
        val uNorm = (eyeU / 0.94f).coerceIn(-1f, 1f)
        val s = (1f - uNorm * uNorm).coerceAtLeast(0f)
        val taperH = Math.pow(s.toDouble(), if (uNorm >= 0f) 0.84 else 0.80).toFloat()
        val canthalTilt = 0.0085f * uNorm
        return 0.0420f + canthalTilt - (LOWER_LID_DROP - 0.0040f * uNorm) * taperH
    }

    // Anatomical topology vertex tags preserved through Catmull-Clark subdivision
    internal const val TAG_GENERAL = 0
    internal const val TAG_NECK_STITCH = 1
    internal const val TAG_EYE_LOOP = 2
    internal const val TAG_EYE_MARGIN = 3
    internal const val TAG_EYE_SOCKET = 4
    internal const val TAG_MOUTH_LOOP = 5
    internal const val TAG_LIP_FISSURE = 6
    internal const val TAG_ORAL_CAVITY = 7

    private const val N_CIRC = 24
    private const val N_ROWS = 16
    private const val CROWN_GRID = 6 // 6 * 4 = 24 == N_CIRC (exact 1-to-1 pole-free quad crown cap!)

    // Precomputed neck spine anchors matching BlossomSdfBodyBuilder identically
    private val Z_NECK_BASE: Float = BlossomBodyBuilder.mattressSurfaceZ(4.86f) + 0.58f
    private val Z_NECK_TOP: Float = BlossomBodyBuilder.mattressSurfaceZ(5.78f) + 0.80f

    internal data class HeadV84Result(
        val mesh: DynamicGlMesh,
        val headNeckVertCount: Int,
        val headNeckTriCount: Int,
        val vertexTags: IntArray,
        val cervicalRotWeights: FloatArray,
        val neckStitchIndices: IntArray,
        val eyeMarginLeftIndices: IntArray,
        val eyeMarginRightIndices: IntArray,
        val lipFissureIndices: IntArray,
        val oralCavityIndices: IntArray = IntArray(0),
        val oralSleeveDepth: FloatArray = FloatArray(0),
        val oralUpperSign: FloatArray = FloatArray(0)
    )

    internal class BodyNeckStitchCache(
        val baseBodyIndices: ShortArray,
        val v84BodyIndices: ShortArray,
        val modifiedBodyVertIndices: IntArray,
        val baseBodyVertData: FloatArray,
        val v84BodyVertData: FloatArray,
        val orderedLoopVerts: IntArray,
        val orderedLoopAngles: FloatArray,
        val orderedLoopPosNormMat: FloatArray, // 10 floats per ordered boundary vertex
        val boundaryEdgeLocalPairs: IntArray   // 2 indices into modifiedBodyVertIndices per exact open body neck edge
    )

    // -------------------------------------------------------------------------
    // 1. UNIFIED 3D ANATOMICAL CRANIOFACIAL + CERVICAL SDF
    // -------------------------------------------------------------------------

    internal fun neckAxisZAt(y: Float): Float {
        val t = ((y - 4.84f) / 0.94f).coerceIn(0f, 1.48f)
        val tClamp = t.coerceIn(0f, 1f)
        return Z_NECK_BASE + (Z_NECK_TOP - Z_NECK_BASE) * t + 0.018f * sin(tClamp * PI.toFloat())
    }

    /**
     * Open-top continuous cervical neck column SDF matching [BlossomSdfBodyBuilder.evaluateBodySdf]
     * identically on the mid-neck (`y in 5.20..5.58`), then extending smoothly up into the skull
     * base (`y = 6.26`) WITHOUT the protruding hemispherical capsule cap at `y = 5.78`.
     */
    /** Fast IEEE-754 exp(x) for Gaussian SDF weights (exact < 8e-6 on [-11.5, 0], ~10x faster than StrictMath.exp). */
    private fun exp(x: Float): Float {
        if (!(x <= 0f)) return kotlin.math.exp(x)
        if (x <= -11.5f) return 0f
        val y = -x * 1.44269504f
        val k = y.toInt()
        val u = (y - k) * 0.69314718f
        val poly = 1f + u * (-1f + u * (0.5f + u * (-0.16666667f + u * (0.04166667f + u * (-0.00833333f + u * 0.00138889f)))))
        return Float.fromBits((127 - k) shl 23) * poly
    }

    private fun evalOpenCervicalColumnSdf(wx: Float, wy: Float, wz: Float): Float {
        val ax = abs(wx)
        val tRaw = (wy - 4.84f) / 0.94f
        val tClamp = tRaw.coerceIn(0f, 1f)
        val neckWaist = -0.022f * sin(tClamp * PI.toFloat())
        val neckLordosisZ = 0.018f * sin(tClamp * PI.toFloat())

        // Continue the cervical axis smoothly upward into the skull base (y = 6.16)
        val zTopExt = Z_NECK_BASE + (Z_NECK_TOP - Z_NECK_BASE) * ((6.16f - 4.84f) / 0.94f)
        val rAtY = if (wy <= 5.52f) {
            0.355f + (0.335f - 0.355f) * tClamp
        } else {
            val base552 = 0.355f + (0.335f - 0.355f) * ((5.52f - 4.84f) / 0.94f)
            base552 - 0.024f * smoothStep(5.52f, 6.16f, wy)
        }
        val zCenterAtY = Z_NECK_BASE + (zTopExt - Z_NECK_BASE) * ((wy.coerceIn(4.84f, 6.16f) - 4.84f) / (6.16f - 4.84f)) + neckLordosisZ
        val dyCap = max(4.84f - wy, wy - 6.16f)
        val radialDist = sqrt(ax * ax + (wz - zCenterAtY).let { it * it }) - (rAtY + neckWaist)
        var dNeck = if (dyCap > 0f) {
            sqrt(max(radialDist, 0f).let { it * it } + dyCap * dyCap) + min(max(radialDist, dyCap), 0f)
        } else {
            radialDist
        }

        // Exact mirror of BlossomSdfBodyBuilder SCM V-contour & jugular hollow on lower/mid neck
        if (wy in 4.74f..5.72f && ax < 0.95f) {
            val neckZRef = Z_NECK_BASE + (Z_NECK_TOP - Z_NECK_BASE) * tClamp
            val antThroatMask = smoothStep(-0.08f, 0.20f, wz - neckZRef)
            if (ax < 0.56f) {
                val scmTargetX = 0.095f + 0.225f * tClamp
                val scmRidge = -0.024f * exp(-((ax - scmTargetX) / 0.084f).let { it * it }) *
                    smoothBell(wy, 4.86f, 5.58f, 0.12f) * antThroatMask
                val jugularHollow = 0.020f * exp(-((ax / 0.14f).let { it * it } + ((wy - 4.88f) / 0.11f).let { it * it })) *
                    smoothStep(0.06f, 0.28f, wz - neckZRef)
                dNeck += scmRidge + jugularHollow
            }
            val supraClav = 0.015f * exp(-(((ax - 0.62f) / 0.22f).let { it * it } + ((wy - 4.92f) / 0.11f).let { it * it })) *
                smoothStep(-0.04f, 0.24f, wz - Z_NECK_BASE)
            dNeck += supraClav
        }
        return dNeck
    }

    /**
     * Evaluates Blossom's unified 3D craniofacial SDF in head-local coordinates `(lx, ly, lz)`.
     * Returns signed distance in head-local units (negative inside, positive outside).
     *
     * v84 Milestone 1.1 — Reference-calibrated organic craniofacial cohesion:
     *  1. Single continuous height-tapered 3D facial ovoid seamlessly united with the neurocranium
     *     (eliminating bolted-on capsule lumps, protruding zygomatic knobs, hollow cheeks, and broad
     *     angular jaw flares).
     *  2. Unconditional smooth-union 3D eyelid tissue dome covering 100% of the eyeball sphere outside
     *     the exact almond palpebral fissure (mathematically preventing any sclera poke-through above,
     *     below, or at the corners from any camera angle).
     *  3. Delicate, petite, refined feminine nose, soft pillowy lips, and petite softly rounded chin
     *     recessed cleanly behind the lower lip, closely matching all four reference views.
     */
    /**
     * v85 lower-face projection (reference profile): nose tip, lips and chin sit ~3-4 mm further ahead of
     * the eyes than the v84 sculpt. Implemented as a smooth forward domain shift of the anterior lower face
     * (zero at and above the eyes, zero behind the jaw), so every sculpt layer below moves together.
     * Interior parts that must follow the lips (teeth, tongue) use [lowerFaceForwardShift] too.
     */
    internal const val LOWER_FACE_FORWARD = 0.050f

    /** Profile pass: alar wing centre (wider, fuller base ~ the intercanthal distance). */
    private const val ALA_X = 0.073f
    /** Profile pass: glabella fill between the brow ridges (head-local units). */
    private const val GLABELLA_FILL = 0.0120f
    /** Soft cheek-apple fullness below the pupil (head-local units): a youthful midface, not a hollow under the eye. */
    private const val CHEEK_APPLE = 0.030f
    /** Soft cheekbone prominence below the outer eye (fills the lid-to-cheek groove the blend left there). */
    private const val ZYGOMA_FILL = 0.0170f
    /** Soft fill along the lower jaw (front outline curves from cheek to chin). */
    private const val JAW_FILL = 0.0025f
    /** Round 5: how far the sides of the jaw draw in below the mouth, toward a smaller chin. */
    internal const val LOWER_FACE_TAPER = 0.050f
    private const val RAMUS_NOTCH_FILL = 0.0110f
    private const val CHEEK_WAIST_FILL = 0.0095f
    /** Gentle submalar plane under the cheekbone, so the cheek doesn't carry its volume low. */
    private const val SUBMALAR_PLANE = 0.0075f
    // Profile: the tip sits ~10 mm ahead of the upper lip, enough to leave the facial plane without reading long
    private const val NOSE_SET_BACK = 0.024f
    private const val NOSE_RIDGE_SLOPE = 0.630f
    private const val WEDGE_SLOPE_TOP = 1.55f
    private const val WEDGE_SLOPE_BASE = 1.30f
    /** Profile pass: lips, philtrum and premaxilla set back behind the nose tip (no muzzle). */
    internal const val MOUTH_SET_BACK = 0.024f

    internal fun lowerFaceForwardShift(ly: Float, lz: Float): Float {
        // Keep the nose base, philtrum and lips together.
        val vertical = smoothStep(-0.02f, -0.26f, ly)
        // Let the jaw recede below the lower lip. Apply the same depth change to the
        // projection cage and the distance field without shifting the lip seam.
        val chin = smoothStep(-0.46f, -0.665f, ly) * smoothStep(0.16f, 0.60f, lz)
        return LOWER_FACE_FORWARD * vertical * smoothStep(0.00f, 0.45f, lz) - 0.012f * chin
    }

    internal fun orbitRecessShift(ax: Float, ly: Float, lz: Float): Float =
        ORBIT_RECESS * (0.40f + 0.60f * smoothStep(0.010f, 0.150f, ax) +
            0.60f * (1f - smoothStep(0.010f, 0.150f, ax)) * smoothStep(0.10f, 0.22f, ly)) *
            smoothStep(-0.34f, -0.14f, ly) *
            (1f - smoothStep(0.24f, 0.38f, ly)) * smoothStep(0.15f, 0.40f, lz)

    internal fun evalHeadLocalSdf(lx: Float, ly: Float, lz: Float): Float {
        // v86: first undo the reference-head shape field ([BlossomFaceShapeField]: horizontal moves along rays
        // from the vertical axis, heights unchanged), then the v85 lower-face / orbit depth shifts.
        var sx = lx
        var sz = lz
        val d = BlossomFaceShapeField.deltaAt(lx, ly, lz)
        if (d != 0f) {
            val dzA = lz - BlossomFaceShapeField.AXIS_Z
            val rho = sqrt(lx * lx + dzA * dzA)
            sx = lx - d * lx / rho
            sz = lz - d * dzA / rho
        }
        return evalHeadLocalSdfUnshifted(sx, ly, sz - lowerFaceForwardShift(ly, sz) + orbitRecessShift(abs(sx), ly, sz))
    }

    private fun evalHeadLocalSdfUnshifted(lx: Float, ly: Float, lz: Float): Float {
        val ax = abs(lx)

        // ---------------------------------------------------------------------
        // LAYER 1: UNIFIED ORGANIC CRANIOFACIAL VOLUME (ZERO SEPARATE CAPSULE LUMPS!)
        // ---------------------------------------------------------------------
        // 1A. Sleek oval neurocranium fitting Blossom's existing hair cap & occiput cleanly
        val dCranium = sdEllipsoid(
            px = ax,
            py = ly - 0.140f,
            pz = lz + 0.060f,
            rx = 0.572f,
            ry = 0.706f,
            rz = 0.712f
        )

        // 1B. Smooth fuller youthful forehead dome matching reference profile while staying cleanly behind fringe
        val dFrontal = sdEllipsoid(
            px = ax,
            py = ly - 0.270f,
            pz = lz - 0.118f,
            rx = 0.488f,
            ry = 0.430f,
            rz = 0.552f
        )
        var dSkull = smin(dCranium, dFrontal, 0.155f)

        // 1C. Single continuous height-tapered 3D feminine facial ovoid:
        //     Restores v101's sleek feminine lower-face taper & smooth cervicomental curve while keeping
        //     gentle malar fullness beneath the outer eyes (zero heavy lower-jaw shelf / skin-chinstrap!).
        val midLowerT = smoothStep(0.06f, -0.70f, ly)
        val ovalCurve = midLowerT * midLowerT
        val upperT = smoothStep(0.18f, 0.58f, ly)
        val rxOvoid = 0.492f * (1f - 0.175f * ovalCurve - 0.060f * upperT)
        val rzOvoid = 0.586f * (1f - 0.048f * smoothStep(-0.20f, -0.70f, ly))
        // Smooth orthognathic forward Z-progression down the facial midline (maxilla -> softly rounded petite chin)
        val zCenterOvoid = 0.106f +
            0.114f * smoothStep(0.06f, -0.54f, ly) +
            0.052f * smoothStep(-0.36f, -0.70f, ly)
        val dFacialOvoid = sdEllipsoid(
            px = ax,
            py = ly + 0.050f,
            pz = lz - zCenterOvoid,
            rx = rxOvoid,
            ry = 0.660f,
            rz = rzOvoid
        )

        // Generous C2 smooth union fuses cranium and continuous facial ovoid into one coherent head!
        var dHead = smin(dSkull, dFacialOvoid, 0.160f)

        // 1D. Gentle infraorbital malar fullness right beneath the outer eyes (matching top-right reference)
        //     flowing seamlessly into a sleek, gently tapered lower cheek (eliminating puffiness beside jaw).
        // Exact SDF lower-bound skips: smin(dHead, dPrim, k) === dHead bit-identically whenever dPrim >= dHead + k.
        if (abs(ly + 0.098f) - 0.150f < dHead + 0.1501f &&
            (abs(lz - 0.392f) - 0.212f) * 0.707f < dHead + 0.1501f
        ) {
            val dMalarUpper = sdEllipsoid(
                px = ax - 0.252f,
                py = ly + 0.098f,
                pz = lz - 0.392f,
                rx = 0.196f,
                ry = 0.150f,
                rz = 0.212f
            )
            dHead = smin(dHead, dMalarUpper, 0.150f)
        }

        // Adult zygomatic arch / cheekbone prominence sweeping back toward the ear
        if (max(-0.070f - ly, ly + 0.040f) - 0.064f < dHead + 0.1301f &&
            max(0.040f - lz, lz - 0.330f) - 0.064f < dHead + 0.1301f
        ) {
            val dZygoma = sdCapsule(
                px = ax, py = ly, pz = lz,
                ax0 = 0.318f, ay0 = -0.070f, az0 = 0.330f,
                ax1 = 0.448f, ay1 = -0.040f, az1 = 0.040f,
                r0 = 0.064f, r1 = 0.052f
            )
            dHead = smin(dHead, dZygoma, 0.130f)
        }

        if ((abs(ly + 0.350f) - 0.228f) * 0.701f < dHead + 0.1601f &&
            (abs(lz - 0.346f) - 0.196f) * 0.816f < dHead + 0.1601f
        ) {
            val dLowerCheek = sdEllipsoid(
                px = ax - 0.196f,
                py = ly + 0.350f,
                pz = lz - 0.346f,
                rx = 0.160f,
                ry = 0.228f,
                rz = 0.196f
            )
            dHead = smin(dHead, dLowerCheek, 0.160f)
        }

        // Softly recessed, sleek feminine mandibular curve melted seamlessly inside the lower cheek
        // (kept strictly along the jaw rim with moderate smin so ZERO puffy submandibular ledge forms!)
        if (max(-0.612f - ly, ly + 0.440f) - 0.068f < dHead + 0.1201f &&
            max(0.160f - lz, lz - 0.440f) - 0.068f < dHead + 0.1201f
        ) {
            val dSoftJawBase = sdCapsule(
                px = ax, py = ly, pz = lz,
                ax0 = 0.250f, ay0 = -0.440f, az0 = 0.160f,
                ax1 = 0.105f, ay1 = -0.612f, az1 = 0.440f,
                r0 = 0.068f, r1 = 0.058f
            )
            dHead = smin(dHead, dSoftJawBase, 0.120f)
        }

        // Soft feminine mandible: gonial angle level with the mouth and tucked in, a long sloped jawline
        // sweeping to a rounded chin (no low, square, flared jaw angle)
        if (max(-0.664f - ly, ly + 0.160f) - 0.1016f < dHead + 0.1501f &&
            max(-0.075f - lz, lz - 0.582f) - 0.1016f < dHead + 0.1501f
        ) {
            val dRamus = sdCapsule(
                px = ax, py = ly, pz = lz,
                ax0 = 0.366f, ay0 = -0.160f, az0 = -0.075f,
                ax1 = 0.328f, ay1 = -0.430f, az1 = -0.005f,
                r0 = 0.044f, r1 = 0.040f
            )
            // Mandibular body as one continuous horseshoe arc into the symphysis (no separate chin lump,
            // no vertical creases beside the chin, no jowl bulge where a straight body would end)
            val dMandibleBody = sdCapsule(
                px = ax, py = ly, pz = lz,
                ax0 = 0.328f, ay0 = -0.430f, az0 = -0.005f,
                ax1 = 0.160f, ay1 = -0.612f, az1 = 0.360f,
                r0 = 0.040f, r1 = 0.042f
            )
            val dMandibleArc = sdCapsule(
                px = ax, py = ly, pz = lz,
                ax0 = 0.160f, ay0 = -0.612f, az0 = 0.360f,
                ax1 = 0.000f, ay1 = -0.664f, az1 = 0.582f,
                r0 = 0.046f, r1 = 0.054f
            )
            val dMandible = smin(smin(dRamus, dMandibleBody, 0.110f), dMandibleArc, 0.080f)
            dHead = smin(dHead, dMandible, 0.150f)
        }

        // Petite softly rounded feminine chin dome recessed cleanly behind lower lip (matching Reference Panels 1 & 3!)
        if (abs(ly + 0.610f) - 0.090f < dHead + 0.1251f &&
            (abs(lz - 0.608f) - 0.112f) * 0.803f < dHead + 0.1251f
        ) {
            val dChinDome = sdEllipsoid(
                px = ax,
                py = ly + 0.610f,
                pz = lz - 0.608f,
                rx = 0.122f,
                ry = 0.090f,
                rz = 0.112f
            )
            dHead = smin(dHead, dChinDome, 0.125f)
        }

        // Mentalis soft-tissue fill under the lower lip
        if ((abs(ly + 0.530f) - 0.088f) * 0.659f < dHead + 0.0801f &&
            abs(lz - 0.650f) - 0.058f < dHead + 0.0801f
        ) {
            val dMentalis = sdEllipsoid(
                px = ax, py = ly + 0.530f, pz = lz - 0.650f,
                rx = 0.112f, ry = 0.088f, rz = 0.058f
            )
            dHead = smin(dHead, dMentalis, 0.080f)
        }

        // Lateral chin / depressor fill below each mouth corner: the chin flows into the jaw and lower
        // cheek without a U-shaped groove isolating it (reference front view)
        if ((abs(ly + 0.535f) - 0.084f) * 0.880f < dHead + 0.0901f &&
            (abs(lz - 0.545f) - 0.098f) * 0.755f < dHead + 0.0901f
        ) {
            val dLateralChin = sdEllipsoid(
                px = ax - 0.140f, py = ly + 0.535f, pz = lz - 0.545f,
                rx = 0.074f, ry = 0.084f, rz = 0.098f
            )
            dHead = smin(dHead, dLateralChin, 0.090f)
        }

        // Mentolabial sulcus (reference profile): soft concave fold between the lower lip and the chin point
        if (ly in -0.64f..-0.46f && ax < 0.24f && lz > 0.50f) {
            // Round 4: the fold curves up toward the mouth corners with the lower lip instead of running flat across
            val sulcusY = -0.536f + 0.80f * ax * ax
            val sulcus = exp(-(((ly - sulcusY) / 0.030f).let { it * it } + (ax / 0.122f).let { it * it })) *
                smoothStep(0.56f, 0.68f, lz)
            dHead += 0.0165f * sulcus
        }

        // Round 4 lower face: the chin's volume sits on two soft mental tubercles rather than one central point, and
        // the lower jaw carries a little more soft tissue above the chin, so the outline is a soft U, not a V
        if (ly in -0.72f..-0.46f && ax < 0.36f && lz > -0.04f) {
            val tubercles = exp(-(((ax - 0.078f) / 0.046f).let { it * it } + ((ly + 0.615f) / 0.046f).let { it * it })) *
                smoothStep(0.66f, 0.74f, lz)
            val chinPoint = exp(-((ax / 0.030f).let { it * it } + ((ly + 0.612f) / 0.040f).let { it * it })) *
                smoothStep(0.70f, 0.76f, lz)
            val paramental = exp(-((ly + 0.585f) / 0.045f).let { it * it }) * smoothStep(0.16f, 0.24f, ax) *
                smoothStep(-0.02f, 0.12f, lz) * (1f - smoothStep(0.62f, 0.72f, lz))
            dHead -= 0.0040f * tubercles - 0.0012f * chinPoint + 0.0050f * paramental
        }

        // Subtle buccal hollow beneath the cheekbone (adult soft-tissue contour)
        if (ax > 0.20f && ly in -0.55f..-0.05f && lz > 0.0f) {
            val buccal = exp(-(((ax - 0.345f) / 0.090f).let { it * it } + ((ly + 0.285f) / 0.110f).let { it * it } +
                ((lz - 0.250f) / 0.170f).let { it * it }))
            // Round 5 (owner: cheeks too flat): a much shallower hollow; with the old depth the cheek read flat and
            // the front outline pinched in below the cheekbone
            dHead += 0.001f * buccal
        }

        // Round 5 (owner: cheeks too flat): a lower, rounder mound of malar fat under the CHEEK_APPLE fill further down,
        // centred below the outer iris, so the cheek reads convex across the front instead of one flat plane; narrow
        // enough to leave the malar point and the lid-cheek junction as they were
        if (ax in 0.06f..0.42f && ly in -0.42f..0.04f && lz > 0.30f) {
            val apple = exp(-(((ax - 0.210f) / 0.060f).let { it * it } + ((ly + 0.175f) / 0.075f).let { it * it })) *
                smoothStep(0.40f, 0.52f, lz)
            dHead -= 0.012f * apple
        }

        // Round 5 (owner: angular breaks along the lateral cheek outline): soft tissue under the back of the cheek where
        // the front outline pinched in between the cheekbone and the jaw (ly ~ -0.34)
        if (ax > 0.26f && ly in -0.48f..-0.24f && lz in -0.40f..0.30f) {
            val cheekBack = exp(-(((ly + 0.350f) / 0.025f).let { it * it } + ((lz + 0.100f) / 0.150f).let { it * it })) *
                smoothStep(0.30f, 0.40f, ax)
            dHead -= 0.003f * cheekBack
        }

        // Soft tissue along the lower jaw: the front outline bends gradually from cheek to chin instead of turning at
        // mouth level and running dead straight down the soft-jaw capsule
        if (ax > 0.18f && ly in -0.72f..-0.22f && lz in -0.30f..0.70f) {
            val jawFill = exp(-(((ly + 0.455f) / 0.050f).let { it * it } + ((lz - 0.300f) / 0.140f).let { it * it })) *
                smoothStep(0.20f, 0.30f, ax)
            // at mouth level the widest point jumps from the back of the cheek (z ~ -0.1) to the front of the jaw
            // (z ~ 0.33) across the buccal hollow: that jump was the angular turn; bridge it
            val ramusNotch = exp(-(((ly + 0.395f) / 0.050f).let { it * it } + ((lz - 0.150f) / 0.200f).let { it * it })) *
                smoothStep(0.28f, 0.36f, ax)
            // and just above it, at the back of the cheek where the side outline pinches in below the cheekbone
            val cheekWaist = exp(-(((ly + 0.388f) / 0.030f).let { it * it } + ((lz + 0.100f) / 0.120f).let { it * it })) *
                smoothStep(0.32f, 0.40f, ax)
            dHead -= JAW_FILL * jawFill + RAMUS_NOTCH_FILL * ramusNotch + CHEEK_WAIST_FILL * cheekWaist
        }

        // Round 5 (owner: jaw slightly masculine): the lower face stayed broad to a wide, flat-bottomed chin. Taper the
        // sides of the jaw progressively from below the mouth corners to the chin (lips, chin front and cheeks untouched)
        if (ly in -0.80f..-0.34f && lz > -0.40f) {
            // one wide ramp across the face (a ramp that followed the mouth corner down to the chin read as a crease)
            val taper = smoothStep(-0.360f, -0.620f, ly)
            val side = smoothStep(0.07f, 0.33f, ax) * smoothStep(-0.38f, -0.18f, lz)
            // Round the transition from the jaw body into the chin, leaving the
            // central sulcus and the neck behind the mandible untouched.
            val jawPad = exp(-(((ly + 0.582f) / 0.055f).let { it * it } +
                ((lz - 0.468f) / 0.148f).let { it * it }))
            dHead += (LOWER_FACE_TAPER * taper - 0.020f * jawPad) * side
        }

        // Subtle temple plane narrowing just lateral to upper brow (soft feminine upper-face taper)
        if (ly in -0.45f..0.85f && ax > 0.36f && lz > -0.60f) {
            val templeMask = exp(-(((ly - 0.22f) / 0.18f).let { it * it } + ((lz - 0.22f) / 0.26f).let { it * it })) *
                smoothStep(0.38f, 0.56f, ax)
            dHead += 0.011f * templeMask
        }

        // Clean, taut upward-curving parabolic submental & submandibular trim curving smoothly from ax=0
        // (ZERO flat horizontal chin tabletop in front view, ZERO skin chin-strap ridge under jaw!)
        if (ly < -0.18f && lz > -0.38f) {
            val chinU = (ax / 0.44f).coerceIn(0f, 1f)
            // Lift the central chin slightly and blend out before the jaw angle.
            val chinLift = 0.015f * (1f - smoothStep(0.0f, 0.23f, ax))
            val chinCurveY = -0.719f + chinLift +
                0.255f * chinU * chinU +
                0.040f * smoothStep(0.50f, 0.00f, lz) +
                0.050f * smoothStep(0.05f, -0.25f, lz)
            val subTrimZone = smoothStep(-0.34f, -0.06f, lz)
            if (subTrimZone > 0.0001f) {
                val subTrimPlane = chinCurveY - ly - 0.26f * (1f - subTrimZone)
                // Blend the underside into the side of the jaw across a wider band,
                // especially where the mandible turns toward the ear.
                val jawBlend = 0.092f + 0.029f * smoothStep(0.52f, 0.16f, lz)
                dHead = smax(dHead, subTrimPlane, jawBlend)
            }
        }

        // ---------------------------------------------------------------------
        // LAYER 2: INTEGRATED 3D ORBITAL SOCKET, ROLLED TARSAL EYELIDS & SUPRATARSAL FOLD
        // ---------------------------------------------------------------------
        if (lz > 0.22f && ly in -0.24f..0.36f && ax < 0.58f) {
            // 2A. Delicate, soft supraorbital brow ridge (follows Blossom's brow arch softly)
            if (lz > 0.42f) {
                val browArchY = 0.180f + 0.022f * exp(-((ax - 0.300f) / 0.140f).let { it * it }) -
                    0.034f * smoothStep(0.335f, 0.465f, ax)
                // Adult supraorbital rim + glabella projecting ahead of the upper lid so the eyes sit in a real
                // socket (reference profile: brow ~1 cm ahead of the cornea, glabella just ahead of the nasion).
                val browRidge = exp(-((ly - browArchY) / 0.054f).let { it * it }) *
                    (1f - smoothStep(0.40f, 0.50f, ax)) *
                    smoothStep(0.42f, 0.62f, lz)
                val browAmp = 0.0170f + 0.0120f * smoothStep(0.04f, 0.17f, ax) - 0.0050f * smoothStep(0.30f, 0.42f, ax)
                dHead -= browAmp * browRidge
            }

            // 2B. Soft anatomical upper orbital recess strictly beneath the brow arch (ly > 0.04)
            //     giving genuine 3/4 eye-socket depth without creating any under-eye shadow bag!
            val dxE = ax - EYE_CENTER_X
            val dyE = ly - EYE_CENTER_Y
            val dzE = lz - SCULPT_EYE_CENTER_Z
            val distEye = sqrt(dxE * dxE + dyE * dyE + dzE * dzE)

            if (lz > 0.48f && ly > 0.040f) {
                val orbitSoftRecess = exp(-(((ax - 0.248f) / 0.152f).let { it * it } + ((ly - 0.110f) / 0.046f).let { it * it })) *
                    smoothStep(0.040f, 0.080f, ly) * smoothStep(0.48f, 0.66f, lz)
                // Round 4: socket a little deeper under the brow so the eye sits in the orbit rather than on the face
                dHead += (0.0150f + 0.0040f * smoothStep(EYE_RADIUS + 0.014f, EYE_RADIUS + 0.032f, distEye)) * orbitSoftRecess
            }

            val eyeU = ((ax - EYE_CENTER_X) / EYE_HALF_W).coerceIn(-1.45f, 1.45f)
            val upperCutY = evaluateV84UpperCutY(eyeU)
            val lowerCutY = evaluateV84LowerCutY(eyeU)

            // Soft medial canthal / nasal-orbital hollow & delicate tear-duct bay transition
            // (Kept shallow & above ly > 0.00 so low-angle views show a smooth medial contour, zero cave!)
            if (lz > 0.52f && ly > 0.000f) {
                val medialSoftHollow = exp(-(((ax - 0.108f) / 0.042f).let { it * it } + ((ly - 0.056f) / 0.040f).let { it * it })) *
                    smoothStep(0.52f, 0.66f, lz) * smoothStep(0.000f, 0.038f, ly) *
                    smoothStep(EYE_RADIUS + 0.008f, EYE_RADIUS + 0.030f, distEye)
                dHead += 0.0050f * medialSoftHollow
            }
            // Round 4: soft recess behind the outer canthus, where the lids turn back around the globe toward the
            // lateral orbital rim (the outer corner sat flush with the cheek and temple)
            if (lz > 0.46f) {
                val lateralCanthalRecess = exp(-(((ax - (EYE_CENTER_X + 0.97f * EYE_HALF_W)) / 0.030f).let { it * it } +
                    ((ly - 0.058f) / 0.026f).let { it * it })) * smoothStep(0.46f, 0.58f, lz) *
                    smoothStep(EYE_RADIUS + 0.010f, EYE_RADIUS + 0.024f, distEye)
                dHead += 0.0030f * lateralCanthalRecess
            }

            // 2C. UNCONDITIONAL smooth-union 3D eyelid tissue shell wrapping over the eyeball sphere,
            //     blending smoothly into the lateral orbital rim so ZERO horizontal outer-corner crease or wing forms!
            val belowLower = smoothStep(lowerCutY - 0.004f, lowerCutY - 0.048f, ly)
            val lateralRimTaper = smoothStep(0.92f, 0.36f, eyeU)
            val lidShellR = EYE_RADIUS + (0.0050f + 0.0108f * lateralRimTaper) - 0.0018f * belowLower
            val dLidDome = distEye - lidShellR
            val kLidBlend = 0.058f + 0.038f * smoothStep(0.035f, -0.045f, ly) + 0.036f * (1f - lateralRimTaper)
            dHead = smin(dHead, dLidDome, kLidBlend)

            if (lz > 0.48f) {
                // Defined, softly sculpted double-eyelid supratarsal crease fold (matching top-left & top-right ref!)
                if (lz > 0.50f) {
                    val creaseY = upperCutY + 0.0220f
                    val creaseEnv = exp(-((ly - creaseY) / 0.0108f).let { it * it }) *
                        smoothStep(0.86f, 0.32f, abs(eyeU)) * smoothStep(0.50f, 0.62f, lz)
                    dHead += 0.0056f * creaseEnv
                }

                // Soft preseptal lid cushion right above the supratarsal fold (gives real 3D double-lid depth!)
                val hoodY = upperCutY + 0.0415f
                val hoodEnv = exp(-((ly - hoodY) / 0.021f).let { it * it }) *
                    smoothStep(0.84f, 0.30f, abs(eyeU)) * smoothStep(0.48f, 0.62f, lz)
                dHead -= 0.0046f * hoodEnv

                // True 3D rolled upper & lower tarsal eyelid margins hugging the eyeball cleanly into both corners!
                // Round 4: the rolled margins carry further toward the outer canthus (the lateral lids were paper-thin)
                if (lz > 0.50f) {
                    val lidSpanRoll = (if (eyeU > 0f) smoothStep(0.95f, 0.45f, eyeU) else smoothStep(0.82f, 0.34f, -eyeU)) *
                        smoothStep(0.50f, 0.62f, lz)
                    // Narrower, fuller rolls: each margin reads as a rounded rim of lid tissue resting on the globe
                    val upperTarsalRoll = exp(-((ly - (upperCutY + 0.0055f)) / 0.0080f).let { it * it }) * lidSpanRoll
                    val lowerTarsalRoll = exp(-((ly - (lowerCutY - 0.0058f)) / 0.0080f).let { it * it }) * lidSpanRoll
                    dHead -= 0.0036f * upperTarsalRoll + 0.0058f * lowerTarsalRoll
                }
            }

            // 2D. C2-smooth curved almond palpebral fissure aperture:
            //     - Keeps socketRadiusOffset STRICTLY NEGATIVE right up to the tapered almond corners
            //       so sclera remains cleanly visible all the way to the corner with ZERO shallow outer groove!
            if (lz > 0.45f) {
                val lidGap = (upperCutY - lowerCutY).coerceAtLeast(0f)
                val gapGate = smoothStep(0.0055f, 0.0155f, lidGap)
                val edgeSoft = 0.0052f + 0.0038f * smoothStep(0.006f, 0.028f, lidGap)
                val horizAp = smoothStep(-0.94f, -0.82f, eyeU) * smoothStep(0.94f, 0.82f, eyeU) * gapGate
                val insideUpper = smoothStep(upperCutY + edgeSoft, upperCutY - edgeSoft, ly)
                val insideLower = smoothStep(lowerCutY - edgeSoft, lowerCutY + edgeSoft, ly)
                val insideAp = horizAp * insideUpper * insideLower * smoothStep(0.45f, 0.59f, lz)
                if (insideAp > 0.0005f) {
                    val medialShallow = smoothStep(-0.78f, -0.94f, eyeU)
                    val lateralShallow = smoothStep(0.78f, 0.94f, eyeU)
                    val cornerShallow = max(medialShallow * 0.70f, lateralShallow * 0.65f).coerceIn(0f, 1f)
                    // Caruncle: a small mound in the inner corner sitting just proud of the globe (pink in the paint pass)
                    val carMidY = 0.5f * (upperCutY + lowerCutY)
                    val caruncle = exp(-(((eyeU + 0.815f) / 0.050f).let { it * it } + ((ly - carMidY) / 0.0095f).let { it * it }))
                    val socketRadiusOffset = -0.0092f * (1f - cornerShallow) - 0.0022f * cornerShallow + 0.0135f * caruncle
                    val dSocketTarget = distEye - (EYE_RADIUS + socketRadiusOffset)
                    val blendedSocket = dHead + (dSocketTarget - dHead) * insideAp
                    dHead = smax(dHead, blendedSocket, 0.0095f)
                }
            }
        }

        // Profile pass: smooth convex glabella between the brow ridges (the ridges project more than the midline,
        // which read as a groove between the eyebrows once the nose root no longer filled it)
        if (lz > 0.50f && ax < 0.40f) {
            val glabella = exp(-((ax / 0.100f).let { it * it } + ((ly - 0.185f) / 0.085f).let { it * it })) *
                smoothStep(0.56f, 0.68f, lz)
            dHead -= GLABELLA_FILL * glabella
        }

        // Cheek apples: a soft forward fullness below the pupil, tilted up toward the cheekbone, so the cheek reads
        // convex from the lower lid down (the youthful curve in 3/4 view) instead of a flat plane with a hollow on top
        if (lz > 0.40f && ax > 0.06f && ax < 0.48f && ly > -0.36f && ly < 0.06f) {
            val appleU = (ax - 0.255f) * 0.940f + (ly + 0.125f) * 0.342f
            val appleV = -(ax - 0.255f) * 0.342f + (ly + 0.125f) * 0.940f
            val apple = exp(-((appleU / 0.099f).let { it * it } + (appleV / 0.079f).let { it * it })) *
                smoothStep(0.46f, 0.60f, lz) * smoothStep(0.13f, 0.20f, ax)
            dHead -= CHEEK_APPLE * apple
        }

        // Midface contour (vertical): a soft convex cheekbone below the outer eye and a calmer submalar plane under
        // it, so the cheek reads as bone under soft tissue rather than a groove above a low bulge
        if (lz > 0.34f && ax > 0.20f && ax < 0.56f && ly > -0.40f && ly < 0.08f) {
            val zu = (ax - 0.360f) * 0.966f + (ly + 0.070f) * 0.259f
            val zv = -(ax - 0.360f) * 0.259f + (ly + 0.070f) * 0.966f
            val zyg = exp(-((zu / 0.090f).let { it * it } + (zv / 0.046f).let { it * it })) * smoothStep(0.40f, 0.52f, lz)
            val su = (ax - 0.360f) * 0.940f - (ly + 0.245f) * 0.342f
            val sv = (ax - 0.360f) * 0.342f + (ly + 0.245f) * 0.940f
            val subm = exp(-((su / 0.080f).let { it * it } + (sv / 0.055f).let { it * it })) * smoothStep(0.42f, 0.54f, lz)
            dHead -= ZYGOMA_FILL * zyg
            dHead += SUBMALAR_PLANE * subm
        }

        // Round 4 midface structure. Below ly -0.085 everything here may differ left/right; above it the field stays
        // mirror-exact (the eyeball coverage test pins the orbit to 1e-5)
        if (lz > 0.18f && ax > 0.10f && ax < 0.58f && ly > -0.40f && ly < 0.02f) {
            val dEye = sqrt((ax - EYE_CENTER_X).let { it * it } + (ly - EYE_CENTER_Y).let { it * it } +
                (lz - SCULPT_EYE_CENTER_Z).let { it * it })
            val offLidShell = smoothStep(EYE_RADIUS + 0.010f, EYE_RADIUS + 0.026f, dEye)
            // Malar eminence (the cheekbone's high point) and the zygomatic arch running back from it toward the ear,
            // so the cheek shows bone under soft tissue in 3/4 view instead of one rounded plane
            val mu = (ax - 0.335f) * 0.940f + (ly + 0.090f) * 0.342f
            val mv = -(ax - 0.335f) * 0.342f + (ly + 0.090f) * 0.940f
            val malar = exp(-((mu / 0.052f).let { it * it } + (mv / 0.032f).let { it * it })) * smoothStep(0.44f, 0.54f, lz)
            val archY = -0.062f + 0.10f * (ax - 0.40f)
            val arch = exp(-((ly - archY) / 0.024f).let { it * it }) * smoothStep(0.38f, 0.46f, ax) *
                smoothStep(0.18f, 0.30f, lz) * (1f - smoothStep(0.50f, 0.58f, lz))
            // Lid-cheek junction: a shallow trough curving from the inner corner down and out under the lower lid,
            // with the lid's own soft fullness above it, so the lower lid hands off to the cheek
            val juncY = -0.064f - 0.026f * ((ax - 0.170f) / 0.200f).coerceIn(0f, 1f)
            val juncSpan = smoothStep(0.11f, 0.17f, ax) * (1f - smoothStep(0.32f, 0.40f, ax))
            val junction = exp(-((ly - juncY) / 0.022f).let { it * it }) * juncSpan * smoothStep(0.50f, 0.58f, lz)
            val lidFull = exp(-((ly - (juncY + 0.026f)) / 0.015f).let { it * it }) * juncSpan * smoothStep(0.52f, 0.60f, lz)
            dHead -= 0.0036f * malar + 0.0024f * arch + 0.0012f * lidFull
            dHead += 0.0013f * junction * offLidShell
            // Mild natural asymmetry and soft-tissue variation: one cheek ~0.1 mm fuller and a broad, low ripple of
            // tissue volume (~30 mm wavelength, <0.1 mm), so the two halves are not mirror copies
            val asymGate = smoothStep(-0.085f, -0.135f, ly) * smoothStep(0.12f, 0.20f, ax) * smoothStep(0.30f, 0.44f, lz)
            if (asymGate > 0f) {
                val side = if (lx > 0f) 1f else -1f
                val cheekMass = exp(-(((ax - 0.290f) / 0.090f).let { it * it } + ((ly + 0.170f) / 0.080f).let { it * it }))
                val ripple = sin(lx * 23.0f + 1.3f) * sin(ly * 19.0f + 0.4f + 0.6f * side)
                dHead -= asymGate * (0.0011f * side * cheekMass + 0.0007f * ripple)
            }
        }

        // ---------------------------------------------------------------------
        // LAYER 3: SLENDER, SOFTLY ROUNDED FEMININE NOSE MATCHING REFERENCE PANELS 1-3
        // ---------------------------------------------------------------------
        if (lz > 0.26f && ly in -0.40f..0.24f && ax < 0.32f) {

            // Slender straight-to-subtly-soft nasal dorsum flowing smoothly into a petite rounded tip
            // Profile pass: the dorsum is laid out in the final face (undoing [lowerFaceForwardShift], whose ramp
            // down the nose would bend a straight line into an upturned scoop), so it reads as one straight line
            val dorsumFinalZ = lz + LOWER_FACE_FORWARD * smoothStep(-0.02f, -0.26f, ly)
            // Nasal pyramid as a rounded wedge, not a tube: the ridge stays soft and the sidewalls slope out at a
            // steady angle until they sink into the cheeks, so the bridge, tip and alae read as one form
            val dorsumT = ((0.060f - ly) / 0.254f).coerceIn(0f, 1f)
            val wedgeK = WEDGE_SLOPE_TOP + (WEDGE_SLOPE_BASE - WEDGE_SLOPE_TOP) * dorsumT
            // Round 4: a slightly narrower rounded ridge so the dorsum reads as a bridge with sidewall planes
            val wedgeE = 0.021f + 0.011f * dorsumT
            val ridgeZ = 0.732f + (0.060f - ly) * NOSE_RIDGE_SLOPE
            val dWedge = (dorsumFinalZ - ridgeZ + wedgeK * (sqrt(ax * ax + wedgeE * wedgeE) - wedgeE)) /
                sqrt(1f + wedgeK * wedgeK)
            // Nasal base: the wedge stops along the columella line (tip underside back to subnasale)
            val dBase = (ly + 0.240f) * -0.888f + (dorsumFinalZ - (0.890f - NOSE_SET_BACK)) * 0.459f
            // Bounded: the wedge stops above the nostrils and at the nasofacial line, so the tip and alae form the
            // base and the sidewalls never spread into a shelf across the upper lip
            val wedgeHalfW = 0.130f - 0.030f * dorsumT
            val dDorsum = smax(smax(smax(dWedge, dBase, 0.025f), -(ly + 0.235f), 0.030f), ax - wedgeHalfW, 0.040f)

            // Softly sloped deep nasal root blending smoothly into the medial orbital corner (zero inner-canthus cliff!)
            val dNoseRoot = sdCapsule(
                px = ax * 0.86f, py = ly, pz = lz,
                ax0 = 0.0f, ay0 = 0.080f, az0 = 0.615f,
                ax1 = 0.0f, ay1 = -0.214f, az1 = 0.748f,
                r0 = 0.055f, r1 = 0.058f
            )

            // Petite, softly rounded feminine nasal tip lobule (lz apex ~ 0.824: zero pointy beak, zero bulbous front lump!)
            val dNoseTip = sdEllipsoid(
                px = ax,
                py = ly + 0.208f,
                pz = lz - (0.852f - NOSE_SET_BACK), // +0.003 keeps the tip's projection with the tighter tip blend
                rx = 0.0440f,
                ry = 0.0350f,
                rz = 0.0380f
            )

            // Soft, gently curved columella meeting subnasale smoothly (~100 deg nasolabial curve)
            val dColumella = sdCapsule(
                px = ax, py = ly, pz = lz,
                ax0 = 0.0f, ay0 = -0.226f, az0 = 0.840f - NOSE_SET_BACK,
                ax1 = 0.0f, ay1 = -0.272f, az1 = 0.750f,
                r0 = 0.0185f, r1 = 0.0160f
            )

            // Adult alar wings: nostril base ~0.43 x interpupillary distance wide (reference front view)
            val dAla = sdEllipsoid(
                px = ax - ALA_X,
                py = ly + 0.226f,
                pz = lz - 0.752f,
                rx = 0.039f, // Round 5 (owner: nose too wide): ~28 mm alar base with the tighter alar blend
                ry = 0.0280f,
                rz = 0.046f
            )

            // Tighter tip and alar blends than the dorsum's, so the tip lobule and each alar wing keep their own form
            var dNose = smin(dDorsum, dNoseRoot, 0.070f)
            dNose = smin(dNose, dNoseTip, 0.040f)
            dNose = smin(dNose, dColumella, 0.022f)
            dNose = smin(dNose, dAla, 0.034f)

            // Smooth organic cheek-to-sidewall integration (zero inner-canthus fold!), with a tighter blend up at
            // the root so the brow does not fill in the nasion
            // Round 4: a firmer sidewall-to-cheek junction through the middle of the nose (not at the root)
            val sidewallBand = smoothStep(-0.25f, -0.18f, ly) * (1f - smoothStep(-0.06f, 0.02f, ly))
            dHead = smin(dHead, dNose, 0.096f - 0.040f * smoothStep(-0.02f, 0.10f, ly) - 0.012f * sidewallBand)

            // Subtle anatomical alar-facial sulcus wrapping cleanly around each compact nostril wing
            // soft below its centre so the crease's lower wall does not turn up toward the key light
            // Round 5: every groove round the nose base is at least as wide as the mesh spacing (~2 mm edges);
            // narrower ones were sampled in or out of the groove at random by the vertex normals and occlusion and
            // rendered as blotchy dark patches round the alae
            // The alar-facial crease follows the back of each wing as a groove; a round pit beside the wing turned its
            // inner wall from a raking light and read as a grey blob (side light, low camera)
            if (lz > 0.67f) {
                val alarCreaseSy = if (ly < -0.216f) 0.056f else 0.034f
                val alarCrease = exp(-(((ax - (ALA_X + 0.050f)) / 0.0300f).let { it * it } + ((ly + 0.216f) / alarCreaseSy).let { it * it })) *
                    smoothStep(0.67f, 0.76f, lz)
                val dAlaSulcus = sdEllipsoid(
                    px = ax - ALA_X, py = ly + 0.226f, pz = lz - 0.752f,
                    rx = 0.039f + 0.010f, ry = 0.0280f + 0.010f, rz = 0.046f + 0.010f
                )
                val alarSulcus = exp(-(dAlaSulcus / 0.0120f).let { it * it }) * smoothStep(ALA_X + 0.012f, ALA_X + 0.032f, ax) *
                    smoothStep(0.67f, 0.76f, lz)
                dHead += 0.0018f * alarCrease + 0.0032f * alarSulcus

                // Supra-alar groove: a soft furrow following the top and front of each alar wing, separating it from the
                // tip lobule and sidewall (reference 3/4 and profile)
                if (lz > 0.70f && ly > -0.238f && ax > 0.030f) {
                    val dAlaRim = sdEllipsoid(
                        px = ax - ALA_X, py = ly + 0.226f, pz = lz - 0.752f,
                        rx = 0.039f + 0.007f, ry = 0.0280f + 0.007f, rz = 0.046f + 0.007f
                    )
                    val supraAlar = exp(-(dAlaRim / 0.0130f).let { it * it }) * smoothStep(-0.238f, -0.214f, ly) *
                        smoothStep(0.70f, 0.78f, lz) * smoothStep(0.030f, 0.050f, ax)
                    dHead += 0.0024f * supraAlar
                }
                if (lz > 0.80f) {
                    // ...and its front arc on the visible surface where the tip lobule meets the wing (front view)
                    val tipAlaGroove = exp(-(((ax - 0.054f) / 0.0160f).let { it * it } + ((ly + 0.214f) / 0.024f).let { it * it })) *
                        smoothStep(0.80f, 0.86f, lz)
                    dHead += 0.0030f * tipAlaGroove

                    // Round 4: cartilage cues on the tip — paired domes with a faint interdomal notch, and a soft supratip
                    // break above them — so the tip reads as structure rather than one smooth ball (no added projection:
                    // the domes sit on the sides of the tip front, the notch and break take back as much as they add)
                    val domes = if (lz > 0.83f) {
                        exp(-(((ax - 0.019f) / 0.018f).let { it * it } + ((ly + 0.207f) / 0.020f).let { it * it })) *
                            smoothStep(0.83f, 0.87f, lz)
                    } else 0f
                    val interdomal = if (lz > 0.85f) {
                        exp(-((ax / 0.014f).let { it * it } + ((ly + 0.207f) / 0.018f).let { it * it })) *
                            smoothStep(0.85f, 0.88f, lz)
                    } else 0f
                    val supratip = exp(-((ax / 0.030f).let { it * it } + ((ly + 0.166f) / 0.016f).let { it * it })) *
                        smoothStep(0.80f, 0.85f, lz)
                    dHead += -0.0030f * domes + 0.0006f * interdomal + 0.0036f * supratip
                }

                // Subtle anatomical nostril sill along the base of the nostril opening
                if (lz > 0.69f) {
                    val nostrilSill = exp(-(((ax - (ALA_X - 0.030f)) / 0.022f).let { it * it } + ((ly + 0.262f) / 0.018f).let { it * it })) *
                        smoothStep(0.69f, 0.78f, lz)
                    dHead -= 0.0012f * nostrilSill
                }
            }

            // Nostril relief is applied after projection so it can use the finer local triangles.
        }

        // v85 philtrum / premaxilla fill: the skin between nose base and lip slopes forward into the upper lip
        // (reference profile) instead of the lip jutting out from a hollow under the nose
        // Round 5: taller and wider with a broader blend, so its top and sides merge into the nose base and cheeks;
        // the old edges left a horizontal trough across the upper lip with a flat shelf below it and a bump either
        // side of the philtrum (owner: skin above the upper lip bumpy on the sides)
        if (ly in -0.48f..-0.17f && ax < 0.25f && lz > 0.52f) {
            val dPhiltrum = sdEllipsoid(
                px = ax, py = ly + 0.322f, pz = lz - (0.729f - MOUTH_SET_BACK - 1.30f * ax * ax),
                rx = 0.112f, ry = 0.060f, rz = 0.034f
            )
            dHead = smin(dHead, dPhiltrum, 0.046f)
        }

        // ---------------------------------------------------------------------
        // LAYER 4: ORTHOGNATHIC CUPID'S-BOW LIPS, DELICATE PHILTRUM & SOFT MENTOLABIAL CURVE
        // ---------------------------------------------------------------------
        if (lz > 0.24f && ly in -0.70f..-0.20f && ax < 0.36f) {
            // Subtle converging philtral columns & delicate central philtral dimple
            if (lz > 0.67f) {
                val philT = smoothStep(-0.246f, -0.372f, ly)
                val philColX = 0.023f + 0.011f * philT
                val philtrumDimple = exp(-((ax / 0.022f).let { it * it } + ((ly + 0.312f) / 0.046f).let { it * it })) *
                    smoothStep(0.67f, 0.76f, lz)
                // Round 5: columns no narrower than the mesh spacing (narrower read as bumps beside the philtrum)
                val philtrumRidge = exp(-(((ax - philColX) / 0.020f).let { it * it } + ((ly + 0.316f) / 0.044f).let { it * it })) *
                    smoothStep(0.67f, 0.76f, lz)
                dHead += 0.0032f * philtrumDimple - 0.0016f * philtrumRidge
            }

            val lipU = (ax / LIP_HALF_W).coerceIn(0f, 1.45f)
            val lipSpan = Math.pow((1f - (lipU * lipU).coerceAtMost(1f)).toDouble(), 0.78).toFloat()
            val lipPartY = lipPartYAt(lipU)
            // Orthognathic dental-arch Z curve (recessed cleanly inside Reference Panel 3's E-line — zero duck-lip shelf!)
            val lipArchZ = 0.738f - MOUTH_SET_BACK - 0.104f * lipU * lipU

            // Delicate Cupid's-bow upper lip tapering smoothly into soft petite corners
            val cupidPeak = 0.0120f * exp(-(((ax - 0.036f) / 0.026f).let { it * it })) -
                0.0072f * exp(-((ax / 0.020f).let { it * it }))
            val uLipCenterY = lipPartY + (0.0145f + 0.0110f * lipSpan) + cupidPeak * 0.62f
            val uLipRadY = 0.0160f + 0.0168f * lipSpan
            val uLipRadZ = 0.0125f + 0.0140f * lipSpan
            val uLipZCenter = lipArchZ + 0.0150f * lipSpan + 0.0045f * exp(-((ax / 0.032f).let { it * it }))
            val dxUL = max(0f, ax - (LIP_HALF_W - 0.072f)) / 0.072f
            val dyUL = (ly - uLipCenterY) / uLipRadY
            val dzUL = (lz - uLipZCenter) / uLipRadZ
            val dUpperLip = (sqrt(dxUL * dxUL + dyUL * dyUL + dzUL * dzUL) - 1f) * min(uLipRadY, uLipRadZ)

            // Soft balanced lower lip pillow (gently behind upper lip in profile & smoothly tapering at corners!)
            val lLipCenterY = lipPartY - (0.0180f + 0.0190f * lipSpan)
            val lLipRadY = 0.0160f + 0.0215f * lipSpan
            val lLipRadZ = 0.0120f + 0.0140f * lipSpan
            val lLipZCenter = lipArchZ - 0.0060f + 0.0095f * lipSpan
            val dxLL = max(0f, ax - (LIP_HALF_W - 0.076f)) / 0.074f
            val dyLL = (ly - lLipCenterY) / lLipRadY
            val dzLL = (lz - lLipZCenter) / lLipRadZ
            val dLowerLip = (sqrt(dxLL * dxLL + dyLL * dyLL + dzLL * dzLL) - 1f) * min(lLipRadY, lLipRadZ)

            val dMaxilla = sdEllipsoid(
                px = ax, py = ly + 0.330f, pz = lz - (0.648f - MOUTH_SET_BACK),
                rx = 0.150f, ry = 0.085f, rz = 0.060f
            )
            dHead = smin(dHead, dMaxilla, 0.060f)

            val dLips = smin(dUpperLip, dLowerLip, 0.025f)
            dHead = smin(dHead, dLips, 0.038f)

            if (lz > 0.65f) {
                // Subtle smooth vermilion border hugging Cupid's bow (zero boxy ridge!)
                val uBorderY = lipPartY + (0.036f + cupidPeak) * (0.20f + 0.80f * lipSpan)
                val whiteRoll = exp(-((ly - uBorderY) / 0.0065f).let { it * it }) *
                    smoothStep(0.84f, 0.25f, lipU) * smoothStep(0.65f, 0.75f, lz)
                dHead -= 0.0024f * whiteRoll

                // Vermilion forms: a small central tubercle on the upper lip, two soft lobes on the lower lip, and the
                // lower vermilion border turning under into the mentolabial sulcus (it sloped straight into it)
                if (lz > 0.66f) {
                    val lipFront = smoothStep(0.66f, 0.76f, lz)
                    val tubercle = exp(-((ax / 0.026f).let { it * it } + ((ly - (lipPartY + 0.010f)) / 0.009f).let { it * it }))
                    val lowerLobes = exp(-(((ax - 0.040f) / 0.040f).let { it * it } + ((ly - (lipPartY - 0.036f)) / 0.013f).let { it * it }))
                    val lowerUnderRoll = exp(-((ax / 0.085f).let { it * it } + ((ly - (lipPartY - 0.067f)) / 0.0085f).let { it * it }))
                    dHead -= (0.0020f * tubercle + 0.0034f * lowerLobes - 0.0026f * lowerUnderRoll) * lipFront
                }
            }

            if (lz > 0.50f) {
                // Delicate horizontal oral parting crease + soft modiolus corner dimples
                val lipLineCrease = if (lz > 0.55f) {
                    exp(-((ly - lipPartY) / 0.0165f).let { it * it }) *
                        smoothStep(1.04f, 0.72f, lipU) * smoothStep(0.55f, 0.70f, lz)
                } else 0f
                val cornerDimple = if (lz > 0.52f) {
                    exp(-(((ax - (LIP_HALF_W + 0.004f)) / 0.023f).let { it * it } + ((ly - lipPartY) / 0.021f).let { it * it })) *
                        smoothStep(0.52f, 0.66f, lz)
                } else 0f
                dHead += 0.0038f * lipLineCrease + 0.0022f * cornerDimple
                // Round 4 corners: the vermilion tucks into a small commissure fold, with the modiolus (where the cheek
                // muscles meet) as a soft mound just outside it, instead of the lips ending in rounded caps
                val commissure = if (lz > 0.56f) {
                    exp(-(((ax - (LIP_HALF_W - 0.002f)) / 0.015f).let { it * it } + ((ly - lipPartY) / 0.011f).let { it * it })) *
                        smoothStep(0.56f, 0.66f, lz)
                } else 0f
                val modiolus = exp(-(((ax - (LIP_HALF_W + 0.030f)) / 0.022f).let { it * it } + ((ly - (lipPartY - 0.004f)) / 0.026f).let { it * it })) *
                    smoothStep(0.50f, 0.62f, lz)
                dHead += 0.0050f * commissure - 0.0032f * modiolus

                // Soft, gentle mentolabial curve easing organically into the petite softly rounded chin
                if (lz > 0.56f) {
                    val mentolabial = exp(-((ax / 0.120f).let { it * it } + ((ly + 0.514f) / 0.044f).let { it * it })) *
                        smoothStep(0.56f, 0.70f, lz)
                    dHead += 0.0014f * mentolabial
                }
            }
        }

        // Subtle preauricular ear seat recess so the sculpted 3D bilateral ears hug cleanly
        if (ax > 0.48f && ly in -0.26f..0.14f && lz in -0.28f..0.12f) {
            val earSeat = exp(-(((ly + 0.055f) / 0.15f).let { it * it } + ((lz + 0.085f) / 0.14f).let { it * it })) *
                smoothStep(0.48f, 0.58f, ax)
            dHead -= 0.005f * earSeat
        }

        return dHead
    }

    /**
     * Evaluates the unified world-space Craniofacial + Cervical Signed Distance Field.
     *  - Below `wy = 5.32f`: equals [BlossomSdfBodyBuilder.evaluateBodySdf] identically!
     *  - `wy in 5.32..5.58f`: transitions smoothly from full body SDF to open-top cervical column
     *    (identical geometry on the neck!).
     *  - Above `wy = 5.36f`: smooth-unions the 3D craniofacial SDF directly with the continuous
     *    cervical column via an anatomically modulated cervicomental blend radius `k`.
     */
    internal fun evalUnifiedWorldSdf(wx: Float, wy: Float, wz: Float): Float {
        // Strictly below head/chin influence: exact body SDF (zero distortion on lower neck stitch!)
        if (wy < 5.32f) return BlossomSdfBodyBuilder.evaluateBodySdf(wx, wy, wz)

        // Inline v84HeadWorldToLocal to avoid allocating a FloatArray(3) on every SDF query (~3M calls at startup)
        val invV84Scale = 1f / BlossomUpperBodyBuilder.V84_HEAD_SCALE
        val dyL = wy - BlossomUpperBodyBuilder.V84_HEAD_CENTER_Y
        val dzL = wz - BlossomUpperBodyBuilder.V84_HEAD_CENTER_Z
        val lx = wx * invV84Scale
        val ly = (dyL * BlossomUpperBodyBuilder.COS_PITCH + dzL * BlossomUpperBodyBuilder.SIN_PITCH) * invV84Scale
        val lz = (-dyL * BlossomUpperBodyBuilder.SIN_PITCH + dzL * BlossomUpperBodyBuilder.COS_PITCH) * invV84Scale
        // Scale head-local SDF into world units (V84_HEAD_SCALE = 1.254f) so smin blend radii are metric-consistent!
        val dHeadWorld = evalHeadLocalSdf(lx, ly, lz) * BlossomUpperBodyBuilder.V84_HEAD_SCALE

        // Above wy >= 5.58f: tOpen == 1 and headInfluence == 1.
        // Moreover, evalOpenCervicalColumnSdf >= wy - 6.16f for wy > 6.16f, and kCervico <= 0.165f,
        // so whenever wy - 6.16f >= dHeadWorld + 0.1651f, smin(dHeadWorld, dCervical, kCervico) === dHeadWorld bit-identically!
        if (wy >= 5.58f) {
            if (wy > 6.16f && (wy - 6.16f) >= dHeadWorld + 0.1651f) {
                return dHeadWorld
            }
            val dCervical = evalOpenCervicalColumnSdf(wx, wy, wz)
            val frontW = smoothStep(-0.22f, 0.22f, lz)
            val sideW = smoothStep(0.18f, 0.44f, abs(lx)) * (1f - 0.50f * frontW)
            val kCervico = (0.155f * (1f - frontW) + 0.068f * frontW + 0.024f * sideW).coerceIn(0.064f, 0.165f)
            return smin(dHeadWorld, dCervical, kCervico)
        }

        // Exact body SDF -> open cervical column transition on wy in [5.32, 5.58)
        val tOpen = smoothStep(5.32f, 5.58f, wy)
        val dCervical = if (tOpen <= 0.0001f) {
            BlossomSdfBodyBuilder.evaluateBodySdf(wx, wy, wz)
        } else {
            val dBody = BlossomSdfBodyBuilder.evaluateBodySdf(wx, wy, wz)
            val dOpen = evalOpenCervicalColumnSdf(wx, wy, wz)
            dBody * (1f - tOpen) + dOpen * tOpen
        }

        val frontW = smoothStep(-0.22f, 0.22f, lz)
        val sideW = smoothStep(0.18f, 0.44f, abs(lx)) * (1f - 0.50f * frontW)
        val kCervico = (0.155f * (1f - frontW) + 0.068f * frontW + 0.024f * sideW).coerceIn(0.064f, 0.165f)

        val dUnion = smin(dHeadWorld, dCervical, kCervico)
        // Smoothly fade in head contribution over wy = 5.32..5.44 so wy <= 5.32 is 100% pure body SDF
        val headInfluence = smoothStep(5.32f, 5.44f, wy)
        return dCervical * (1f - headInfluence) + dUnion * headInfluence
    }

    /**
     * Build-time ambient occlusion from the SDF: march a few steps along the normal and measure how much nearer
     * the surface is than the free distance (classic SDF AO). 1 = open, down to 0.62 deep inside a crease.
     */
    internal fun sdfCavityAo(wx: Float, wy: Float, wz: Float, nx: Float, ny: Float, nz: Float): Float {
        // the blended field is not a unit-gradient distance (smin / additive offsets compress it), so measure
        // free distance in units of the local gradient length: a flat or convex surface then reads as fully open
        val e = 0.004f
        val gx = evalUnifiedWorldSdf(wx + e, wy, wz) - evalUnifiedWorldSdf(wx - e, wy, wz)
        val gy = evalUnifiedWorldSdf(wx, wy + e, wz) - evalUnifiedWorldSdf(wx, wy - e, wz)
        val gz = evalUnifiedWorldSdf(wx, wy, wz + e) - evalUnifiedWorldSdf(wx, wy, wz - e)
        val g = (sqrt(gx * gx + gy * gy + gz * gz) / (2f * e)).coerceIn(0.4f, 2.5f)
        return sdfCavityAoWithGrad(wx, wy, wz, nx, ny, nz, g)
    }

    private fun sdfCavityAoWithGrad(
        wx: Float, wy: Float, wz: Float,
        nx: Float, ny: Float, nz: Float,
        gradMag: Float,
        assumeZeroSurface: Boolean = false
    ): Float {
        val g = gradMag.coerceIn(0.4f, 2.5f)
        val s0 = if (assumeZeroSurface) 0f else evalUnifiedWorldSdf(wx, wy, wz)
        var occ = 0f
        var w = 0.5f
        for (d in CAVITY_AO_STEPS) {
            val s = (evalUnifiedWorldSdf(wx + nx * d, wy + ny * d, wz + nz * d) - s0) / g
            occ += w * (d - s).coerceAtLeast(0f) / d
            w *= 0.5f
        }
        return (1f - CAVITY_AO_STRENGTH * occ).coerceIn(0.62f, 1f)
    }
    // short reach: tight creases read, broad hollows (cheek beside the nose, the orbit) stay clean
    private val CAVITY_AO_STEPS = floatArrayOf(0.008f, 0.018f, 0.030f, 0.046f)
    private const val CAVITY_AO_STRENGTH = 1.50f

    internal fun evalUnifiedWorldNormal(wx: Float, wy: Float, wz: Float, eps: Float = 0.0085f): FloatArray {
        val dx = evalUnifiedWorldSdf(wx + eps, wy, wz) - evalUnifiedWorldSdf(wx - eps, wy, wz)
        val dy = evalUnifiedWorldSdf(wx, wy + eps, wz) - evalUnifiedWorldSdf(wx, wy - eps, wz)
        val dz = evalUnifiedWorldSdf(wx, wy, wz + eps) - evalUnifiedWorldSdf(wx, wy, wz - eps)
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f)
        return floatArrayOf(dx / len, dy / len, dz / len)
    }

    // -------------------------------------------------------------------------
    // 2. FEATURE-CONFORMING ANATOMICAL QUAD CAGE + CATMULL-CLARK SUBDIVISION
    // -------------------------------------------------------------------------

    private class QuadMesh(
        val vx: FloatArray,
        val vy: FloatArray,
        val vz: FloatArray,
        val tags: IntArray,
        val neckT: FloatArray,         // 0f at stitch ring r=0 -> 1f at upper jaw/face (for smooth cervical skinning)
        val oralDepth: FloatArray,     // 0f on exterior skin/lips -> 0.12f lip roll -> 1.0f deep oral pharynx sleeve
        val oralUpperSign: FloatArray, // +1f upper lip/palate roof, -1f lower lip/sublingual floor, 0f corners/pharynx
        val quads: IntArray            // 4 vertex indices per quad in strict outward CCW order
    ) {
        val vertCount: Int get() = vx.size
        val quadCount: Int get() = quads.size / 4
    }

    private fun buildAnatomicalBaseCage(): QuadMesh {
        // Non-uniform front-focused monotonic azimuths around circumference (c = 0 back, c = 12 front midline)
        // Strictly symmetric across x = 0: phi[12 - k] == -phi[12 + k]
        val halfDeg = floatArrayOf(
            0.0f,   // c=12: front midline (x = 0)
            7.5f,   // c=13 / c=11: nasal sidewall / medial eye cutout border (~lx = 0.071)
            25.5f,  // c=14 / c=10: mouth cutout outer corner (~lx = 0.205) / inner-mid eye
            39.5f,  // c=15 / c=9: outer-mid eye / cheek apple
            55.0f,  // c=16 / c=8: lateral eye cutout border (~lx = 0.446, cleanly outside extended almond ring 0!)
            68.0f,  // c=17 / c=7: lateral zygoma / temple / jaw angle
            82.0f,  // c=18 / c=6: preauricular / side cranium
            98.5f,  // c=19 / c=5: post-auricular
            115.0f, // c=20 / c=4: lateral occiput
            131.5f, // c=21 / c=3: mid occiput
            148.0f, // c=22 / c=2: back occiput
            164.0f, // c=23 / c=1: posterior occiput
            180.0f  // c=0: back midline
        )
        val facePhi = FloatArray(N_CIRC) { c ->
            val deg = when {
                c == 0 -> -180f
                c < 12 -> -halfDeg[12 - c]
                else -> halfDeg[c - 12]
            }
            deg * (PI.toFloat() / 180f)
        }
        val uniformPhi = FloatArray(N_CIRC) { c ->
            -PI.toFloat() + (c.toFloat() / N_CIRC) * (2f * PI.toFloat())
        }

        val vListX = ArrayList<Float>(1152)
        val vListY = ArrayList<Float>(1152)
        val vListZ = ArrayList<Float>(1152)
        val vTags = ArrayList<Int>(1152)
        val vNeckT = ArrayList<Float>(1152)
        val vOralDepth = ArrayList<Float>(1152)
        val vOralUpperSign = ArrayList<Float>(1152)

        fun addVert(
            wx: Float,
            wy: Float,
            wz: Float,
            tag: Int,
            nT: Float,
            oralD: Float = 0f,
            oralSign: Float = 0f
        ): Int {
            val id = vListX.size
            vListX.add(wx)
            vListY.add(wy)
            vListZ.add(wz)
            vTags.add(tag)
            vNeckT.add(nT)
            vOralDepth.add(oralD)
            vOralUpperSign.add(oralSign)
            return id
        }

        // Row elevation targets from r=0 (neck stitch y=5.18) up to r=16 (forehead/crown border)
        // Rows 0..4: continuous neck column
        // Rows 4..6: submental & jawline/chin
        // Rows 6..8: mouth block (c=10..14)
        // Rows 8..10: midface / nose / cheekbones
        // Rows 10..12: left eye (c=8..11) & right eye (c=13..16)
        // Rows 12..16: brow ridge & forehead up to crown cap rim
        val cylIds = Array(N_ROWS + 1) { IntArray(N_CIRC) { -1 } }
        val localRowY = floatArrayOf(
            -1.08f, -0.98f, -0.88f, -0.78f, -0.72f, // r=0..4 (computed directly in world neck coords below!)
            -0.592f, // r=5: chin apex / mandibular border (strictly above r=4 at all azimuths!)
            -0.508f, // r=6: mentolabial / lower mouth cutout border
            -0.415f, // r=7: lip parting centerline
            -0.312f, // r=8: philtrum / upper mouth cutout border
            -0.208f, // r=9: nasal tip / malar cheek
            -0.056f, // r=10: lower orbital rim / bottom of eye cutout
            0.048f,  // r=11: eye centerline
            0.158f,  // r=12: supraorbital / top of eye cutout
            0.285f,  // r=13: lower forehead / above brow
            0.425f,  // r=14: mid forehead
            0.564f,  // r=15: upper forehead / hairline
            0.695f   // r=16: crown cap rim
        )

        // Skip strictly interior vertices of the 3 cutout feature blocks so ZERO unreferenced orphan
        // vertices ever exist in the mesh (replaced cleanly by the concentric anatomical quad loops!).
        fun isInteriorFeatureVert(r: Int, c: Int): Boolean {
            if (r == 7 && c in 11..13) return true      // mouth interior
            if (r == 11 && c in 9..10) return true      // left eye interior
            if (r == 11 && c in 14..15) return true     // right eye interior
            return false
        }

        // Single unified smooth convex craniofacial shell helper shared by the base cylinder,
        // concentric eye loops, and concentric mouth loops so ZERO Z-cliffs exist anywhere on the base cage!
        fun evalBaseShellRx(ly: Float): Float {
            val lowerT = smoothStep(0.05f, -0.68f, ly)
            val upperT = smoothStep(0.28f, 0.72f, ly)
            return 0.545f * (1f - 0.31f * lowerT) * sqrt((1f - 0.62f * upperT * upperT).coerceAtLeast(0.25f))
        }
        fun evalBaseShellRz(ly: Float): Float {
            val lowerT = smoothStep(0.05f, -0.68f, ly)
            val upperT = smoothStep(0.28f, 0.72f, ly)
            return 0.705f * (1f - 0.14f * lowerT) * sqrt((1f - 0.56f * upperT * upperT).coerceAtLeast(0.28f))
        }
        fun evalBaseFrontShellZ(lx: Float, ly: Float, cosP: Float): Float {
            val rz = evalBaseShellRz(ly)
            val noseHint = exp(-((lx / 0.145f).let { it * it } + ((ly + 0.194f) / 0.148f).let { it * it })) *
                smoothStep(0.45f, 0.90f, cosP)
            val lipHint = exp(-((lx / 0.180f).let { it * it } + ((ly + 0.415f) / 0.090f).let { it * it })) *
                smoothStep(0.55f, 0.90f, cosP)
            return cosP * rz - 0.02f + 0.155f * noseHint + 0.095f * lipHint
        }
        fun evalBaseFeatureZ(lx: Float, ly: Float): Float {
            val rx = evalBaseShellRx(ly)
            val xFrac = (lx / rx).coerceIn(-0.96f, 0.96f)
            val cosP = sqrt((1f - xFrac * xFrac).coerceAtLeast(0.04f))
            return evalBaseFrontShellZ(lx, ly, cosP)
        }

        for (r in 0..N_ROWS) {
            val neckBlendPhi = smoothStep(0f, 4.5f, r.toFloat())
            for (c in 0 until N_CIRC) {
                if (isInteriorFeatureVert(r, c)) continue
                val phi = uniformPhi[c] * (1f - neckBlendPhi) + facePhi[c] * neckBlendPhi
                val sinP = sin(phi)
                val cosP = cos(phi)

                if (r <= 4) {
                    // Place continuous neck rings strictly monotonically below r=5 (front ~5.59, back ~5.72)
                    val tRow = r.toFloat() / 4f
                    val backLift = 0.080f * smoothStep(0.15f, -0.85f, cosP) * tRow
                    // v85: the longer adult chin reaches lower, so the front of the submental ring drops with it
                    // (sides/back unchanged so the lateral neck silhouette stays as before)
                    val chinDrop = 0.055f * smoothStep(0.30f, 0.90f, cosP)
                    val wy = NECK_STITCH_Y + (5.49f - chinDrop - NECK_STITCH_Y) * tRow + backLift
                    val zAxis = neckAxisZAt(wy)
                    // Subtle forward flare at r=4 toward the submental / chin arch
                    val subFlare = if (r == 4) 0.10f * smoothStep(0.15f, 0.95f, cosP) else 0f
                    val radX = 0.34f + (if (r == 4) 0.05f else 0f)
                    val radZ = 0.34f + subFlare
                    val wx = sinP * radX
                    val wz = zAxis + cosP * radZ
                    val tag = if (r == 0) TAG_NECK_STITCH else TAG_GENERAL
                    // r=0..3 stay < 0.58 so projectOntoUnifiedSdf keeps neck rings strictly horizontal & monotonic!
                    val nT = if (r <= 3) r * 0.18f else 0.78f
                    cylIds[r][c] = addVert(wx, wy, wz, tag, nT)
                } else {
                    // Place craniofacial rings cleanly around the unified convex oval skull + nose/lip envelope
                    val ly = localRowY[r]
                    val rx = evalBaseShellRx(ly)
                    val lx = sinP * rx
                    val lz = evalBaseFrontShellZ(lx, ly, cosP)
                    val wPt = BlossomUpperBodyBuilder.v84HeadLocalToWorld(lx, ly, lz)
                    val nT = if (r == 5) {
                        // Posterior occipital/neck-base of r=5 still blends smoothly into cervical twist; anterior chin is 1.0 rigid!
                        0.88f + 0.12f * smoothStep(-0.35f, 0.25f, cosP)
                    } else 1f
                    cylIds[r][c] = addVert(wPt[0], wPt[1], wPt[2], TAG_GENERAL, nT)
                }
            }
        }

        // Build 6x6 pole-free quad crown cap stitched 1-to-1 onto ring r = N_ROWS (24 boundary verts)
        val crownIds = Array(CROWN_GRID + 1) { IntArray(CROWN_GRID + 1) { -1 } }
        // Exact boundary map matching cylinder CCW winding:
        // Front edge (gz=6, gx=0..6) -> c = 9..15
        for (gx in 0..CROWN_GRID) crownIds[gx][CROWN_GRID] = cylIds[N_ROWS][9 + gx]
        // Right edge (gx=6, gz=6..0) -> c = 15..21
        for (k in 0..CROWN_GRID) crownIds[CROWN_GRID][CROWN_GRID - k] = cylIds[N_ROWS][15 + k]
        // Back edge (gz=0, gx=6..0) -> c = 21, 22, 23, 0, 1, 2, 3
        for (k in 0..CROWN_GRID) crownIds[CROWN_GRID - k][0] = cylIds[N_ROWS][(21 + k) % N_CIRC]
        // Left edge (gx=0, gz=0..6) -> c = 3..9
        for (gz in 0..CROWN_GRID) crownIds[0][gz] = cylIds[N_ROWS][3 + gz]

        // Interior crown grid vertices (5x5 = 25 interior vertices mapped smoothly onto upper cranial dome)
        for (gx in 1 until CROWN_GRID) {
            val u = (gx.toFloat() / CROWN_GRID) * 2f - 1f // -1..+1 (Left..Right)
            for (gz in 1 until CROWN_GRID) {
                val v = (gz.toFloat() / CROWN_GRID) * 2f - 1f // -1..+1 (Back..Front)
                // Elliptical disc map preserving uniform quad spacing (zero corner bunching!)
                val dx = u * sqrt((1f - 0.5f * v * v).coerceAtLeast(0.01f))
                val dz = v * sqrt((1f - 0.5f * u * u).coerceAtLeast(0.01f))
                val r2 = (dx * dx + dz * dz).coerceIn(0f, 1f)
                val ly = 0.695f + 0.235f * sqrt((1f - r2).coerceAtLeast(0f))
                val lx = dx * 0.435f
                val lz = dz * 0.525f - 0.045f
                val wPt = BlossomUpperBodyBuilder.v84HeadLocalToWorld(lx, ly, lz)
                crownIds[gx][gz] = addVert(wPt[0], wPt[1], wPt[2], TAG_GENERAL, 1f)
            }
        }

        // Collect all base quads, EXCLUDING the 3 feature blocks (left eye, right eye, mouth) which
        // will be replaced by explicit concentric anatomical quad loops!
        val quadList = ArrayList<Int>(2400)
        fun addQuad(a: Int, b: Int, c: Int, d: Int) {
            quadList.add(a); quadList.add(b); quadList.add(c); quadList.add(d)
        }

        fun isInsideFeatureBlock(r: Int, c: Int): Boolean {
            // Mouth block: r in 6..7, c in 10..13 (4x2 quads)
            if (r in 6..7 && c in 10..13) return true
            // Left eye block: r in 10..11, c in 8..10 (3x2 quads)
            if (r in 10..11 && c in 8..10) return true
            // Right eye block: r in 10..11, c in 13..15 (3x2 quads)
            if (r in 10..11 && c in 13..15) return true
            return false
        }

        // 1. Cylinder quads (strictly CCW outward: v00 -> v10 -> v11 -> v01)
        for (r in 0 until N_ROWS) {
            for (c in 0 until N_CIRC) {
                if (isInsideFeatureBlock(r, c)) continue
                val cNext = (c + 1) % N_CIRC
                addQuad(cylIds[r][c], cylIds[r][cNext], cylIds[r + 1][cNext], cylIds[r + 1][c])
            }
        }

        // 2. Crown cap quads (strictly CCW outward: g(x,z) -> g(x,z+1) -> g(x+1,z+1) -> g(x+1,z))
        for (gx in 0 until CROWN_GRID) {
            for (gz in 0 until CROWN_GRID) {
                addQuad(
                    crownIds[gx][gz],
                    crownIds[gx][gz + 1],
                    crownIds[gx + 1][gz + 1],
                    crownIds[gx + 1][gz]
                )
            }
        }

        // 3. Explicit Topological Concentric Feature Loop Insertion
        //    Replaces a WxH rectangular block [c0..c0+W, r0..r0+H] with 3 concentric P-edge annular
        //    quad loops (P = 2*(W+H)) + clean WxH interior cap, guaranteeing 100% manifold edge pairing!
        fun insertConcentricFeatureLoops(
            c0: Int,
            r0: Int,
            w: Int,
            h: Int,
            ringTags: IntArray, // outer -> inner margin -> optional recessed sleeve rings
            capTag: Int,
            evalRingLocalPos: (ringIdx: Int, pIdx: Int, perimeterLen: Int) -> FloatArray,
            evalInteriorLocalPos: (ix: Int, iy: Int) -> FloatArray,
            ringOralDepths: FloatArray = FloatArray(ringTags.size) { 0f },
            capOralDepth: Float = 0f,
            evalRingOralSign: (ringIdx: Int, pIdx: Int) -> Float = { _, _ -> 0f },
            evalInteriorOralSign: (ix: Int, iy: Int) -> Float = { _, _ -> 0f }
        ) {
            val perimeterLen = 2 * (w + h)
            val outerBoundary = IntArray(perimeterLen)
            var p = 0
            // Bottom edge: Left -> Right
            for (i in 0 until w) outerBoundary[p++] = cylIds[r0][c0 + i]
            // Right edge: Bottom -> Top
            for (j in 0 until h) outerBoundary[p++] = cylIds[r0 + j][c0 + w]
            // Top edge: Right -> Left
            for (i in 0 until w) outerBoundary[p++] = cylIds[r0 + h][c0 + w - i]
            // Left edge: Top -> Bottom
            for (j in 0 until h) outerBoundary[p++] = cylIds[r0 + h - j][c0]

            var prevRing = outerBoundary
            for (ring in ringTags.indices) {
                val curRing = IntArray(perimeterLen)
                val oralD = ringOralDepths[ring]
                for (i in 0 until perimeterLen) {
                    val lp = evalRingLocalPos(ring, i, perimeterLen)
                    val wPt = BlossomUpperBodyBuilder.v84HeadLocalToWorld(lp[0], lp[1], lp[2])
                    curRing[i] = addVert(
                        wPt[0], wPt[1], wPt[2],
                        tag = ringTags[ring],
                        nT = 1f,
                        oralD = oralD,
                        oralSign = evalRingOralSign(ring, i)
                    )
                }
                for (i in 0 until perimeterLen) {
                    val iNext = (i + 1) % perimeterLen
                    // CCW outward (turns smoothly into inward cavity normal on recessed oral sleeve!)
                    addQuad(prevRing[i], prevRing[iNext], curRing[iNext], curRing[i])
                }
                prevRing = curRing
            }

            // Fill innermost ring cleanly with a WxH quad grid using prevRing as exact perimeter
            val capGrid = Array(w + 1) { IntArray(h + 1) { -1 } }
            var q = 0
            for (i in 0 until w) capGrid[i][0] = prevRing[q++]
            for (j in 0 until h) capGrid[w][j] = prevRing[q++]
            for (i in 0 until w) capGrid[w - i][h] = prevRing[q++]
            for (j in 0 until h) capGrid[0][h - j] = prevRing[q++]

            for (ix in 1 until w) {
                for (iy in 1 until h) {
                    val lp = evalInteriorLocalPos(ix, iy)
                    val wPt = BlossomUpperBodyBuilder.v84HeadLocalToWorld(lp[0], lp[1], lp[2])
                    capGrid[ix][iy] = addVert(
                        wPt[0], wPt[1], wPt[2],
                        tag = capTag,
                        nT = 1f,
                        oralD = capOralDepth,
                        oralSign = evalInteriorOralSign(ix, iy)
                    )
                }
            }
            for (iy in 0 until h) {
                for (ix in 0 until w) {
                    addQuad(
                        capGrid[ix][iy],
                        capGrid[ix + 1][iy],
                        capGrid[ix + 1][iy + 1],
                        capGrid[ix][iy + 1]
                    )
                }
            }
        }

        // 3A. Left & Right Concentric Almond Eye Loops (3x2 block -> P=10 vertices per ring)
        // Perimeter vertex indices (CCW starting at bottom-left):
        //   0: bottom-left, 1: bottom-mid-L, 2: bottom-mid-R
        //   3: bottom-right, 4: mid-right (outer/inner canthus!)
        //   5: top-right, 6: top-mid-R, 7: top-mid-L
        //   8: top-left, 9: mid-left (inner/outer canthus!)
        fun insertEyeLoops(side: Float, c0: Int) {
            // Strictly nested inside eye cutout [c=13..16, r=10..12] and lying smoothly on evalBaseFeatureZ -> zero cliff!
            val ringScales = floatArrayOf(1.08f, 1.00f, 0.93f)
            insertConcentricFeatureLoops(
                c0 = c0,
                r0 = 10,
                w = 3,
                h = 2,
                ringTags = intArrayOf(TAG_EYE_LOOP, TAG_EYE_LOOP, TAG_EYE_MARGIN),
                capTag = TAG_EYE_SOCKET,
                evalRingLocalPos = { ring, pIdx, _ ->
                    // Map pIdx=0..9 cleanly around exact almond upper/lower lid curve!
                    // uEye in [-1..+1]: -1 = medial canthus, +1 = lateral canthus
                    val (uRaw, isUpper, isCanthus) = when (pIdx) {
                        0 -> Triple(-0.70f, false, false)
                        1 -> Triple(-0.24f, false, false)
                        2 -> Triple(0.24f, false, false)
                        3 -> Triple(0.70f, false, false)
                        4 -> Triple(1.00f, false, true)
                        5 -> Triple(0.70f, true, false)
                        6 -> Triple(0.24f, true, false)
                        7 -> Triple(-0.24f, true, false)
                        8 -> Triple(-0.70f, true, false)
                        else -> Triple(-1.00f, true, true) // pIdx == 9
                    }
                    // For left eye (side < 0), +X is medial (-1), -X is lateral (+1)
                    val eyeU = if (side > 0f) uRaw else -uRaw
                    val sc = ringScales[ring]
                    val lx = side * (EYE_CENTER_X + eyeU * EYE_HALF_W * sc)
                    val uY = evaluateV84UpperCutY(eyeU)
                    val lY = evaluateV84LowerCutY(eyeU)
                    val midY = 0.5f * (uY + lY)
                    val halfH = 0.5f * (uY - lY)
                    val ly = when {
                        isCanthus -> midY
                        isUpper -> midY + halfH * sc + (sc - 1f) * 0.030f
                        else -> midY - halfH * sc - (sc - 1f) * 0.018f
                    }
                    val lz = evalBaseFeatureZ(lx, ly)
                    floatArrayOf(lx, ly, lz)
                },
                evalInteriorLocalPos = { ix, _ ->
                    val uRaw = -0.34f + (ix - 1).toFloat() * 0.68f // ix=1 -> -0.34, ix=2 -> +0.34
                    val eyeU = if (side > 0f) uRaw else -uRaw
                    val lx = side * (EYE_CENTER_X + eyeU * EYE_HALF_W * 0.88f)
                    val uY = evaluateV84UpperCutY(eyeU)
                    val lY = evaluateV84LowerCutY(eyeU)
                    val ly = 0.5f * (uY + lY)
                    val lz = evalBaseFeatureZ(lx, ly)
                    floatArrayOf(lx, ly, lz)
                }
            )
        }
        insertEyeLoops(side = -1f, c0 = 8)
        insertEyeLoops(side = +1f, c0 = 13)

        // 3B. Concentric Symmetric Mouth / Orbicularis Oris Loops + TRUE 3D RECESSED ORAL CAVITY SLEEVE
        //     (4x2 block -> P=12 vertices per ring; 3 exterior perioral/vermilion/fissure rings +
        //      3 recessed inner oral mucosa/buccal/vault rings + closed 4x2 rear pharynx dome!)
        //     At rest (mouthOpen=0) the rolled upper & lower lips kiss cleanly with zero gap; when
        //     mouthOpen increases, the pre-formed 3D mucosal sleeve opens into a smooth rounded oval
        //     cavity around the 3D teeth & solid tongue — ZERO stretched flat-cap corners!
        val mouthRingX = floatArrayOf(1.10f, 1.00f, 0.90f, 0.78f, 0.66f, 0.54f)
        val mouthRingY = floatArrayOf(0.068f, 0.039f, 0.0135f, 0.0102f, 0.0070f, 0.0040f)
        val mouthRingOralDepth = floatArrayOf(0.0f, 0.0f, 0.0f, 0.36f, 0.72f, 0.94f)
        insertConcentricFeatureLoops(
            c0 = 10,
            r0 = 6,
            w = 4,
            h = 2,
            ringTags = intArrayOf(
                TAG_MOUTH_LOOP,
                TAG_MOUTH_LOOP,
                TAG_LIP_FISSURE,
                TAG_ORAL_CAVITY,
                TAG_ORAL_CAVITY,
                TAG_ORAL_CAVITY
            ),
            capTag = TAG_ORAL_CAVITY,
            ringOralDepths = mouthRingOralDepth,
            capOralDepth = 1.0f,
            evalRingOralSign = { _, pIdx ->
                when (pIdx) {
                    0, 1, 2, 3, 4 -> -1f // lower lip / sublingual floor
                    6, 7, 8, 9, 10 -> 1f // upper lip / palatal roof
                    else -> 0f           // pIdx == 5 (right corner), 11 (left corner)
                }
            },
            evalInteriorOralSign = { _, _ -> 0f },
            evalRingLocalPos = { ring, pIdx, _ ->
                // Strictly symmetric uX across x=0!
                val (uX, isUpper, isCorner) = when (pIdx) {
                    0 -> Triple(-0.78f, false, false)
                    1 -> Triple(-0.40f, false, false)
                    2 -> Triple(0.00f, false, false)
                    3 -> Triple(0.40f, false, false)
                    4 -> Triple(0.78f, false, false)
                    5 -> Triple(1.00f, false, true)
                    6 -> Triple(0.78f, true, false)
                    7 -> Triple(0.40f, true, false)
                    8 -> Triple(0.00f, true, false)
                    9 -> Triple(-0.40f, true, false)
                    10 -> Triple(-0.78f, true, false)
                    else -> Triple(-1.00f, true, true) // pIdx == 11
                }
                val scX = mouthRingX[ring]
                val lx = uX * LIP_HALF_W * scX
                val lipU = abs(uX)
                val partY = lipPartYAt(lipU)
                val span = sqrt((1f - lipU * lipU).coerceAtLeast(0f))
                val dy = mouthRingY[ring] * (0.36f + 0.64f * span)
                val ly = when {
                    isCorner -> partY
                    isUpper -> partY + dy
                    else -> partY - dy * (if (ring <= 1) 1.12f else 1.04f)
                }
                // Keep all rings smoothly on evalBaseFeatureZ during Catmull-Clark + SDF projection
                // so Ring 2 NEVER experiences backward Z-pull or ray-crossing folds!
                // recessOralSleeve() then smoothly rolls od > 0.001f backward into the 3D oral cavity.
                val lz = evalBaseFeatureZ(lx, ly)
                floatArrayOf(lx, ly, lz)
            },
            evalInteriorLocalPos = { ix, _ ->
                val uX = (ix - 2) * 0.30f
                val lx = uX * LIP_HALF_W
                val lipU = abs(uX)
                val ly = lipPartYAt(lipU)
                val lz = evalBaseFeatureZ(lx, ly)
                floatArrayOf(lx, ly, lz)
            }
        )

        return QuadMesh(
            vx = vListX.toFloatArray(),
            vy = vListY.toFloatArray(),
            vz = vListZ.toFloatArray(),
            tags = vTags.toIntArray(),
            neckT = vNeckT.toFloatArray(),
            oralDepth = vOralDepth.toFloatArray(),
            oralUpperSign = vOralUpperSign.toFloatArray(),
            quads = quadList.toIntArray()
        )
    }

    /**
     * Exact Catmull-Clark quad subdivision with sharp 1D cubic B-spline boundary rule on the open
     * neck stitch ring (`TAG_NECK_STITCH`), preserving outward CCW winding and anatomical tags.
     */
    private fun subdivideCatmullClark(src: QuadMesh): QuadMesh {
        val vCount = src.vertCount
        val qCount = src.quadCount
        val quads = src.quads

        // Step 1: Compute face points (centroid of each quad)
        val fx = FloatArray(qCount)
        val fy = FloatArray(qCount)
        val fz = FloatArray(qCount)
        val fNeckT = FloatArray(qCount)
        val fOralDepth = FloatArray(qCount)
        val fOralSign = FloatArray(qCount)
        val fTag = IntArray(qCount)

        for (q in 0 until qCount) {
            val b = q * 4
            val v0 = quads[b]; val v1 = quads[b + 1]; val v2 = quads[b + 2]; val v3 = quads[b + 3]
            fx[q] = 0.25f * (src.vx[v0] + src.vx[v1] + src.vx[v2] + src.vx[v3])
            fy[q] = 0.25f * (src.vy[v0] + src.vy[v1] + src.vy[v2] + src.vy[v3])
            fz[q] = 0.25f * (src.vz[v0] + src.vz[v1] + src.vz[v2] + src.vz[v3])
            fNeckT[q] = 0.25f * (src.neckT[v0] + src.neckT[v1] + src.neckT[v2] + src.neckT[v3])
            fOralDepth[q] = 0.25f * (src.oralDepth[v0] + src.oralDepth[v1] + src.oralDepth[v2] + src.oralDepth[v3])
            fOralSign[q] = 0.25f * (src.oralUpperSign[v0] + src.oralUpperSign[v1] + src.oralUpperSign[v2] + src.oralUpperSign[v3])
            val t0 = src.tags[v0]; val t1 = src.tags[v1]; val t2 = src.tags[v2]; val t3 = src.tags[v3]
            fTag[q] = when {
                t0 == TAG_ORAL_CAVITY || t1 == TAG_ORAL_CAVITY || t2 == TAG_ORAL_CAVITY || t3 == TAG_ORAL_CAVITY -> TAG_ORAL_CAVITY
                t0 == TAG_EYE_SOCKET || t1 == TAG_EYE_SOCKET || t2 == TAG_EYE_SOCKET || t3 == TAG_EYE_SOCKET -> TAG_EYE_SOCKET
                t0 == TAG_LIP_FISSURE && t1 == TAG_LIP_FISSURE && t2 == TAG_LIP_FISSURE && t3 == TAG_LIP_FISSURE -> TAG_LIP_FISSURE
                t0 == TAG_EYE_LOOP || t1 == TAG_EYE_LOOP || t2 == TAG_EYE_LOOP || t3 == TAG_EYE_LOOP -> TAG_EYE_LOOP
                t0 == TAG_MOUTH_LOOP || t1 == TAG_MOUTH_LOOP || t2 == TAG_MOUTH_LOOP || t3 == TAG_MOUTH_LOOP -> TAG_MOUTH_LOOP
                else -> TAG_GENERAL
            }
        }

        // Step 2: Deduplicate undirected edges using open-addressed hash table (zero boxed Pair/Long!)
        val maxEdges = qCount * 4
        var tableSize = 1
        while (tableSize < maxEdges * 2) tableSize = tableSize shl 1
        val tableMask = tableSize - 1
        val edgeKeys = LongArray(tableSize) { -1L }
        val edgeIds = IntArray(tableSize)

        val eV0 = IntArray(maxEdges)
        val eV1 = IntArray(maxEdges)
        val eF0 = IntArray(maxEdges) { -1 }
        val eF1 = IntArray(maxEdges) { -1 }
        var edgeCount = 0

        val quadEdgeIds = IntArray(qCount * 4)

        fun getOrAddEdge(a: Int, b: Int, faceIdx: Int): Int {
            val lo = min(a, b)
            val hi = max(a, b)
            val key = (lo.toLong() shl 32) or (hi.toLong() and 0xFFFFFFFFL)
            var slot = ((lo * 73856093) xor (hi * 19349663)) and tableMask
            while (true) {
                val existing = edgeKeys[slot]
                if (existing == -1L) {
                    val id = edgeCount++
                    edgeKeys[slot] = key
                    edgeIds[slot] = id
                    eV0[id] = lo
                    eV1[id] = hi
                    eF0[id] = faceIdx
                    return id
                }
                if (existing == key) {
                    val id = edgeIds[slot]
                    eF1[id] = faceIdx
                    return id
                }
                slot = (slot + 1) and tableMask
            }
        }

        for (q in 0 until qCount) {
            val b = q * 4
            val v0 = quads[b]; val v1 = quads[b + 1]; val v2 = quads[b + 2]; val v3 = quads[b + 3]
            quadEdgeIds[b] = getOrAddEdge(v0, v1, q)
            quadEdgeIds[b + 1] = getOrAddEdge(v1, v2, q)
            quadEdgeIds[b + 2] = getOrAddEdge(v2, v3, q)
            quadEdgeIds[b + 3] = getOrAddEdge(v3, v0, q)
        }

        // Step 3: Allocate output vertex arrays: [0..vCount-1]=updated orig, [vCount..+qCount]=face pts, [+edgeCount]=edge pts
        val newVCount = vCount + qCount + edgeCount
        val outX = FloatArray(newVCount)
        val outY = FloatArray(newVCount)
        val outZ = FloatArray(newVCount)
        val outTags = IntArray(newVCount)
        val outNeckT = FloatArray(newVCount)
        val outOralDepth = FloatArray(newVCount)
        val outOralSign = FloatArray(newVCount)

        // Copy face points
        for (q in 0 until qCount) {
            val dst = vCount + q
            outX[dst] = fx[q]; outY[dst] = fy[q]; outZ[dst] = fz[q]
            outTags[dst] = fTag[q]
            outNeckT[dst] = fNeckT[q]
            outOralDepth[dst] = fOralDepth[q]
            outOralSign[dst] = fOralSign[q]
        }

        // Accumulators for original vertex update
        val sumFaceX = FloatArray(vCount); val sumFaceY = FloatArray(vCount); val sumFaceZ = FloatArray(vCount)
        val faceValence = IntArray(vCount)
        for (q in 0 until qCount) {
            val b = q * 4
            for (k in 0 until 4) {
                val v = quads[b + k]
                sumFaceX[v] += fx[q]; sumFaceY[v] += fy[q]; sumFaceZ[v] += fz[q]
                faceValence[v]++
            }
        }

        val sumEdgeMidX = FloatArray(vCount); val sumEdgeMidY = FloatArray(vCount); val sumEdgeMidZ = FloatArray(vCount)
        val edgeValence = IntArray(vCount)
        val bndSumX = FloatArray(vCount); val bndSumY = FloatArray(vCount); val bndSumZ = FloatArray(vCount)
        val bndCount = IntArray(vCount)

        val edgeOffset = vCount + qCount
        for (e in 0 until edgeCount) {
            val a = eV0[e]; val b = eV1[e]
            val f0 = eF0[e]; val f1 = eF1[e]
            val midX = 0.5f * (src.vx[a] + src.vx[b])
            val midY = 0.5f * (src.vy[a] + src.vy[b])
            val midZ = 0.5f * (src.vz[a] + src.vz[b])

            sumEdgeMidX[a] += midX; sumEdgeMidY[a] += midY; sumEdgeMidZ[a] += midZ; edgeValence[a]++
            sumEdgeMidX[b] += midX; sumEdgeMidY[b] += midY; sumEdgeMidZ[b] += midZ; edgeValence[b]++

            val dst = edgeOffset + e
            val ta = src.tags[a]; val tb = src.tags[b]
            outNeckT[dst] = 0.5f * (src.neckT[a] + src.neckT[b])
            outOralDepth[dst] = 0.5f * (src.oralDepth[a] + src.oralDepth[b])
            outOralSign[dst] = 0.5f * (src.oralUpperSign[a] + src.oralUpperSign[b])

            if (f1 == -1) {
                // Boundary edge (neck stitch ring): sharp 1D B-spline midpoint!
                outX[dst] = midX; outY[dst] = midY; outZ[dst] = midZ
                outTags[dst] = TAG_NECK_STITCH
                bndSumX[a] += src.vx[b]; bndSumY[a] += src.vy[b]; bndSumZ[a] += src.vz[b]; bndCount[a]++
                bndSumX[b] += src.vx[a]; bndSumY[b] += src.vy[a]; bndSumZ[b] += src.vz[a]; bndCount[b]++
            } else {
                outX[dst] = 0.25f * (src.vx[a] + src.vx[b] + fx[f0] + fx[f1])
                outY[dst] = 0.25f * (src.vy[a] + src.vy[b] + fy[f0] + fy[f1])
                outZ[dst] = 0.25f * (src.vz[a] + src.vz[b] + fz[f0] + fz[f1])
                outTags[dst] = when {
                    ta == TAG_ORAL_CAVITY || tb == TAG_ORAL_CAVITY -> TAG_ORAL_CAVITY
                    ta == TAG_EYE_MARGIN && tb == TAG_EYE_MARGIN -> TAG_EYE_MARGIN
                    ta == TAG_LIP_FISSURE && tb == TAG_LIP_FISSURE -> TAG_LIP_FISSURE
                    ta == TAG_EYE_SOCKET || tb == TAG_EYE_SOCKET -> TAG_EYE_SOCKET
                    ta == TAG_EYE_LOOP && tb == TAG_EYE_LOOP -> TAG_EYE_LOOP
                    ta == TAG_MOUTH_LOOP && tb == TAG_MOUTH_LOOP -> TAG_MOUTH_LOOP
                    else -> TAG_GENERAL
                }
            }
        }

        // Update original vertices using standard Catmull-Clark mask (boundary uses 1/8, 6/8, 1/8!)
        for (v in 0 until vCount) {
            outTags[v] = src.tags[v]
            outNeckT[v] = src.neckT[v]
            outOralDepth[v] = src.oralDepth[v]
            outOralSign[v] = src.oralUpperSign[v]
            if (bndCount[v] >= 2) {
                outX[v] = 0.75f * src.vx[v] + 0.125f * bndSumX[v]
                outY[v] = 0.75f * src.vy[v] + 0.125f * bndSumY[v]
                outZ[v] = 0.75f * src.vz[v] + 0.125f * bndSumZ[v]
            } else {
                val n = edgeValence[v].coerceAtLeast(3).toFloat()
                val invN = 1f / n
                val avgFx = sumFaceX[v] / faceValence[v].coerceAtLeast(1)
                val avgFy = sumFaceY[v] / faceValence[v].coerceAtLeast(1)
                val avgFz = sumFaceZ[v] / faceValence[v].coerceAtLeast(1)
                val avgRx = sumEdgeMidX[v] * invN
                val avgRy = sumEdgeMidY[v] * invN
                val avgRz = sumEdgeMidZ[v] * invN
                outX[v] = (avgFx + 2f * avgRx + (n - 3f) * src.vx[v]) * invN
                outY[v] = (avgFy + 2f * avgRy + (n - 3f) * src.vy[v]) * invN
                outZ[v] = (avgFz + 2f * avgRz + (n - 3f) * src.vz[v]) * invN
            }
        }

        // Step 4: Split each source quad into 4 strictly CCW child quads
        val outQuads = IntArray(qCount * 16)
        var o = 0
        for (q in 0 until qCount) {
            val b = q * 4
            val v0 = quads[b]; val v1 = quads[b + 1]; val v2 = quads[b + 2]; val v3 = quads[b + 3]
            val e0 = edgeOffset + quadEdgeIds[b]
            val e1 = edgeOffset + quadEdgeIds[b + 1]
            val e2 = edgeOffset + quadEdgeIds[b + 2]
            val e3 = edgeOffset + quadEdgeIds[b + 3]
            val fc = vCount + q

            outQuads[o++] = v0; outQuads[o++] = e0; outQuads[o++] = fc; outQuads[o++] = e3
            outQuads[o++] = e0; outQuads[o++] = v1; outQuads[o++] = e1; outQuads[o++] = fc
            outQuads[o++] = fc; outQuads[o++] = e1; outQuads[o++] = v2; outQuads[o++] = e2
            outQuads[o++] = e3; outQuads[o++] = fc; outQuads[o++] = e2; outQuads[o++] = v3
        }

        return QuadMesh(outX, outY, outZ, outTags, outNeckT, outOralDepth, outOralSign, outQuads)
    }

    // -------------------------------------------------------------------------
    // 3. SDF PROJECTION, TANGENTIAL RELAXATION & FULL HEAD+NECK MESH BUILDER
    // -------------------------------------------------------------------------

    /**
     * Computes area-weighted outward vertex normals directly from the quad topology so SDF projection
     * rays stay strictly perpendicular to the feature-conforming mesh sheet (never folding rows!).
     */
    private fun computeQuadVertexNormals(mesh: QuadMesh): FloatArray {
        val n = mesh.vertCount
        val out = FloatArray(n * 3)
        val quads = mesh.quads
        val qCount = mesh.quadCount
        for (q in 0 until qCount) {
            val b = q * 4
            val i0 = quads[b]; val i1 = quads[b + 1]; val i2 = quads[b + 2]; val i3 = quads[b + 3]
            // Diagonal cross product gives exact area-weighted outward quad normal (CCW: i0->i1->i2->i3)
            val d1x = mesh.vx[i2] - mesh.vx[i0]
            val d1y = mesh.vy[i2] - mesh.vy[i0]
            val d1z = mesh.vz[i2] - mesh.vz[i0]
            val d2x = mesh.vx[i3] - mesh.vx[i1]
            val d2y = mesh.vy[i3] - mesh.vy[i1]
            val d2z = mesh.vz[i3] - mesh.vz[i1]
            val nx = d1y * d2z - d1z * d2y
            val ny = d1z * d2x - d1x * d2z
            val nz = d1x * d2y - d1y * d2x
            val o0 = i0 * 3
            val o1 = i1 * 3
            val o2 = i2 * 3
            val o3 = i3 * 3
            out[o0] += nx; out[o0 + 1] += ny; out[o0 + 2] += nz
            out[o1] += nx; out[o1 + 1] += ny; out[o1 + 2] += nz
            out[o2] += nx; out[o2 + 1] += ny; out[o2 + 2] += nz
            out[o3] += nx; out[o3 + 1] += ny; out[o3 + 2] += nz
        }
        for (i in 0 until n) {
            val o = i * 3
            val len = sqrt(out[o] * out[o] + out[o + 1] * out[o + 1] + out[o + 2] * out[o + 2])
            if (len > 1e-6f) {
                out[o] /= len; out[o + 1] /= len; out[o + 2] /= len
            } else {
                out[o] = 0f; out[o + 1] = 0f; out[o + 2] = 1f
            }
        }
        return out
    }

    /**
     * Builds a smooth, non-crossing outward projection ray field by blending area-weighted quad
     * normals with the star-radial direction from the internal craniofacial spine and applying 3
     * passes of topological neighbor averaging so adjacent feature rings never cross during Newton
     * SDF projection.
     */
    private fun computeSmoothProjectionRays(mesh: QuadMesh): FloatArray {
        val n = mesh.vertCount
        val rays = computeQuadVertexNormals(mesh)
        val quads = mesh.quads
        val qCount = mesh.quadCount
        val v84Scale = BlossomUpperBodyBuilder.V84_HEAD_SCALE
        val invV84Scale = 1f / v84Scale
        val hcy = BlossomUpperBodyBuilder.V84_HEAD_CENTER_Y
        val hcz = BlossomUpperBodyBuilder.V84_HEAD_CENTER_Z
        val cosP = BlossomUpperBodyBuilder.COS_PITCH
        val sinP = BlossomUpperBodyBuilder.SIN_PITCH
        for (i in 0 until n) {
            if (mesh.neckT[i] < 0.55f) continue
            val dyL = mesh.vy[i] - hcy
            val dzL = mesh.vz[i] - hcz
            val lpy = (dyL * cosP + dzL * sinP) * invV84Scale
            val anchorY = lpy.coerceIn(-0.42f, 0.18f)
            val syA = anchorY * v84Scale
            val szA = 0.02f * v84Scale
            val wAnchorY = hcy + syA * cosP - szA * sinP
            val wAnchorZ = hcz + syA * sinP + szA * cosP
            var rx = mesh.vx[i]
            var ry = mesh.vy[i] - wAnchorY
            var rz = mesh.vz[i] - wAnchorZ
            val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-5f)
            rx /= rLen; ry /= rLen; rz /= rLen
            val o = i * 3
            val headBlend = 0.50f * smoothStep(0.55f, 0.85f, mesh.neckT[i])
            val bx = rays[o] * (1f - headBlend) + rx * headBlend
            val by = rays[o + 1] * (1f - headBlend) + ry * headBlend
            val bz = rays[o + 2] * (1f - headBlend) + rz * headBlend
            val bLen = sqrt(bx * bx + by * by + bz * bz).coerceAtLeast(1e-5f)
            rays[o] = bx / bLen; rays[o + 1] = by / bLen; rays[o + 2] = bz / bLen
        }
        val tmp = FloatArray(n * 3)
        val deg = IntArray(n)
        repeat(3) {
            tmp.fill(0f); deg.fill(0)
            for (q in 0 until qCount) {
                val b = q * 4
                val v0 = quads[b]; val v1 = quads[b + 1]; val v2 = quads[b + 2]; val v3 = quads[b + 3]
                val o0 = v0 * 3; val o1 = v1 * 3; val o2 = v2 * 3; val o3 = v3 * 3
                tmp[o0] += rays[o1] + rays[o3]; tmp[o0 + 1] += rays[o1 + 1] + rays[o3 + 1]; tmp[o0 + 2] += rays[o1 + 2] + rays[o3 + 2]; deg[v0] += 2
                tmp[o1] += rays[o2] + rays[o0]; tmp[o1 + 1] += rays[o2 + 1] + rays[o0 + 1]; tmp[o1 + 2] += rays[o2 + 2] + rays[o0 + 2]; deg[v1] += 2
                tmp[o2] += rays[o3] + rays[o1]; tmp[o2 + 1] += rays[o3 + 1] + rays[o1 + 1]; tmp[o2 + 2] += rays[o3 + 2] + rays[o1 + 2]; deg[v2] += 2
                tmp[o3] += rays[o0] + rays[o2]; tmp[o3 + 1] += rays[o0 + 1] + rays[o2 + 1]; tmp[o3 + 2] += rays[o0 + 2] + rays[o2 + 2]; deg[v3] += 2
            }
            for (i in 0 until n) {
                if (deg[i] == 0) continue
                val o = i * 3
                val invD = 1f / deg[i]
                val nx = rays[o] * 0.45f + tmp[o] * invD * 0.55f
                val ny = rays[o + 1] * 0.45f + tmp[o + 1] * invD * 0.55f
                val nz = rays[o + 2] * 0.45f + tmp[o + 2] * invD * 0.55f
                val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                rays[o] = nx / len; rays[o + 1] = ny / len; rays[o + 2] = nz / len
            }
        }
        return rays
    }

    /**
     * Outside-in sphere-tracing + binary bisection onto `evalUnifiedWorldSdf = 0` along a smooth,
     * non-crossing outward ray field.
     *  - Exterior vertices (`oralDepth <= 0.04f`): project strictly onto `evalUnifiedWorldSdf = 0`.
     *  - Rolled lip-fissure transition (`oralDepth in 0.04..0.22f`): blend smoothly from exterior SDF
     *    rolled vermilion edge into the recessed 3D oral cavity sleeve (`oralDepth >= 0.22f`), which
     *    retains its smooth Catmull-Clark internal oral pocket strictly inside the head behind closed lips!
     */
    private fun isEyeZoneTag(tag: Int): Boolean =
        tag == TAG_EYE_SOCKET || tag == TAG_EYE_MARGIN || tag == TAG_EYE_LOOP

    /**
     * Pairs strictly X-symmetric left-side vertices (`vx < -1e-4f`) with their exact right-side twin
     * (`vx > +1e-4f`) outside the small cheek-asymmetry patch (`ly < -0.075f && ax > 0.11f && lz > 0.26f`).
     * Guarantees bit-exact orbital mirror symmetry while cutting SDF projection & normal work nearly in half!
     */
    private fun buildMirrorMap(mesh: QuadMesh): IntArray {
        val n = mesh.vertCount
        val mirrorOf = IntArray(n) { -1 }
        val vx = mesh.vx; val vy = mesh.vy; val vz = mesh.vz; val tags = mesh.tags
        val v84Scale = BlossomUpperBodyBuilder.V84_HEAD_SCALE
        val invV84Scale = 1f / v84Scale
        val hcy = BlossomUpperBodyBuilder.V84_HEAD_CENTER_Y
        val hcz = BlossomUpperBodyBuilder.V84_HEAD_CENTER_Z
        val cosP = BlossomUpperBodyBuilder.COS_PITCH
        val sinP = BlossomUpperBodyBuilder.SIN_PITCH

        val rightBuckets = HashMap<Long, Int>(n)
        for (i in 0 until n) {
            val x = vx[i]
            if (x <= 1e-4f) continue
            val qx = Math.round(x * 2000f).toLong() and 0xFFFFFL
            val qy = (Math.round(vy[i] * 2000f) + 500000).toLong() and 0xFFFFFL
            val qz = (Math.round(vz[i] * 2000f) + 500000).toLong() and 0xFFFFFL
            val key = (qx shl 40) or (qy shl 20) or qz
            val prev = rightBuckets[key]
            rightBuckets[key] = if (prev == null) i else -2 // mark ambiguous bucket
        }

        for (i in 0 until n) {
            val x = vx[i]
            if (x >= -1e-4f) continue
            val dyL = vy[i] - hcy
            val dzL = vz[i] - hcz
            val ax = (-x) * invV84Scale
            val ly = (dyL * cosP + dzL * sinP) * invV84Scale
            val lz = (-dyL * sinP + dzL * cosP) * invV84Scale
            // Preserve the mild natural left/right cheek asymmetry strictly inside its domain
            if (ly < -0.075f && ax > 0.11f && lz > 0.26f) continue

            val qx = Math.round((-x) * 2000f).toLong() and 0xFFFFFL
            val qy = (Math.round(vy[i] * 2000f) + 500000).toLong() and 0xFFFFFL
            val qz = (Math.round(vz[i] * 2000f) + 500000).toLong() and 0xFFFFFL
            val key = (qx shl 40) or (qy shl 20) or qz
            val twin = rightBuckets[key] ?: continue
            if (twin >= 0 &&
                tags[twin] == tags[i] &&
                abs(vx[twin] + x) < 2e-4f &&
                abs(vy[twin] - vy[i]) < 2e-4f &&
                abs(vz[twin] - vz[i]) < 2e-4f
            ) {
                mirrorOf[i] = twin
            }
        }
        return mirrorOf
    }

    private fun projectOntoUnifiedSdf(
        mesh: QuadMesh,
        rays: FloatArray,
        tStart: Float = 0.36f,
        tMin: Float = -0.32f,
        tol: Float = 2e-5f,
        mirrorMap: IntArray? = null,
        skipNeckStitch: Boolean = false,
        skipEyeZone: Boolean = false,
        activeMask: BooleanArray? = null
    ) {
        val vx = mesh.vx; val vy = mesh.vy; val vz = mesh.vz
        val tags = mesh.tags; val neckT = mesh.neckT

        val oralDepthArr = mesh.oralDepth
        val isRelaxPass = tStart <= 0.05f
        BlossomParallelWorkers.parallelFor(vx.size, minChunk = 256) { _, start, end ->
            for (i in start until end) {
                if (mirrorMap != null && mirrorMap[i] >= 0) continue
                val tag = tags[i]
                if (skipNeckStitch && tag == TAG_NECK_STITCH) continue
                val inEyeZone = isEyeZoneTag(tag)
                if (skipEyeZone && inEyeZone) continue
                if (activeMask != null && !activeMask[i]) continue
                if (tag == TAG_NECK_STITCH || neckT[i] < 0.58f) {
                    // Outside-in horizontal radial trace + safeguarded secant-bisection at fixed wy -> exact monotonic neck & trapezius contour!
                    val fixedY = if (tags[i] == TAG_NECK_STITCH) NECK_STITCH_Y else vy[i].coerceAtLeast(NECK_STITCH_Y + 0.005f)
                    val zAxis = neckAxisZAt(fixedY)
                    val rx = vx[i]
                    val rz = vz[i] - zAxis
                    val rLen = sqrt(rx * rx + rz * rz).coerceAtLeast(1e-5f)
                    val ux = rx / rLen
                    val uz = rz / rLen
                    val useBodyOnly = tags[i] == TAG_NECK_STITCH

                    var rCur = rLen
                    var crossed = false
                    if (isRelaxPass) {
                        val d0 = if (useBodyOnly) {
                            BlossomSdfBodyBuilder.evaluateBodySdf(rLen * ux, fixedY, zAxis + rLen * uz)
                        } else {
                            evalUnifiedWorldSdf(rLen * ux, fixedY, zAxis + rLen * uz)
                        }
                        if (abs(d0) < tol * 0.5f) {
                            crossed = true
                        } else if (abs(d0) < 0.055f) {
                            val rMaxLocal = max(1.05f, rLen + 0.16f)
                            var r1 = (rLen - d0 * 1.25f).coerceIn(0.14f, rMaxLocal)
                            var d1 = if (useBodyOnly) {
                                BlossomSdfBodyBuilder.evaluateBodySdf(r1 * ux, fixedY, zAxis + r1 * uz)
                            } else {
                                evalUnifiedWorldSdf(r1 * ux, fixedY, zAxis + r1 * uz)
                            }
                            if (d0 * d1 > 0f) {
                                r1 = (rLen - d0 * 2.4f).coerceIn(0.14f, rMaxLocal)
                                d1 = if (useBodyOnly) {
                                    BlossomSdfBodyBuilder.evaluateBodySdf(r1 * ux, fixedY, zAxis + r1 * uz)
                                } else {
                                    evalUnifiedWorldSdf(r1 * ux, fixedY, zAxis + r1 * uz)
                                }
                            }
                            if (d0 * d1 <= 0f) {
                                var lo = if (d0 <= 0f) rLen else r1
                                var dLo = if (d0 <= 0f) d0 else d1
                                var hi = if (d0 <= 0f) r1 else rLen
                                var dHi = if (d0 <= 0f) d1 else d0
                                var iter = 0
                                while (iter < 8 && abs(hi - lo) > tol) {
                                    iter++
                                    val span = hi - lo
                                    val denom = dHi - dLo
                                    val mid = if (denom > 1e-7f) {
                                        val sec = lo + span * (-dLo / denom)
                                        if (sec > lo + 0.15f * span && sec < hi - 0.15f * span) sec else 0.5f * (lo + hi)
                                    } else {
                                        0.5f * (lo + hi)
                                    }
                                    val dMid = if (useBodyOnly) {
                                        BlossomSdfBodyBuilder.evaluateBodySdf(mid * ux, fixedY, zAxis + mid * uz)
                                    } else {
                                        evalUnifiedWorldSdf(mid * ux, fixedY, zAxis + mid * uz)
                                    }
                                    if (abs(dMid) < tol * 0.6f) { lo = mid; hi = mid; break }
                                    if (dMid <= 0f) { lo = mid; dLo = dMid } else { hi = mid; dHi = dMid }
                                }
                                rCur = 0.5f * (lo + hi)
                                crossed = true
                            }
                        }
                    }

                    if (!crossed) {
                        val rOut = max(1.05f, rLen + 0.16f)
                        var dPrev = if (useBodyOnly) {
                            BlossomSdfBodyBuilder.evaluateBodySdf(rOut * ux, fixedY, zAxis + rOut * uz)
                        } else {
                            evalUnifiedWorldSdf(rOut * ux, fixedY, zAxis + rOut * uz)
                        }
                        rCur = rOut
                        var steps = 0
                        while (rCur > 0.14f && steps < 64) {
                            steps++
                            val step = (dPrev * 0.68f).coerceIn(0.010f, 0.080f)
                            val rNext = (rCur - step).coerceAtLeast(0.14f)
                            val dNext = if (useBodyOnly) {
                                BlossomSdfBodyBuilder.evaluateBodySdf(rNext * ux, fixedY, zAxis + rNext * uz)
                            } else {
                                evalUnifiedWorldSdf(rNext * ux, fixedY, zAxis + rNext * uz)
                            }
                            if (dNext <= 0f) {
                                var lo = rNext
                                var dLo = dNext
                                var hi = rCur
                                var dHi = dPrev
                                var iter = 0
                                while (iter < 12 && (hi - lo) > 2e-5f) {
                                    iter++
                                    val span = hi - lo
                                    val denom = dHi - dLo
                                    val mid = if (denom > 1e-7f) {
                                        val sec = lo + span * (-dLo / denom)
                                        if (sec > lo + 0.15f * span && sec < hi - 0.15f * span) sec else 0.5f * (lo + hi)
                                    } else {
                                        0.5f * (lo + hi)
                                    }
                                    val dMid = if (useBodyOnly) {
                                        BlossomSdfBodyBuilder.evaluateBodySdf(mid * ux, fixedY, zAxis + mid * uz)
                                    } else {
                                        evalUnifiedWorldSdf(mid * ux, fixedY, zAxis + mid * uz)
                                    }
                                    if (abs(dMid) < 1e-6f) { lo = mid; hi = mid; break }
                                    if (dMid <= 0f) { lo = mid; dLo = dMid } else { hi = mid; dHi = dMid }
                                }
                                rCur = 0.5f * (lo + hi)
                                crossed = true
                                break
                            }
                            rCur = rNext
                            dPrev = dNext
                        }
                        if (!crossed) rCur = rLen.coerceIn(0.18f, 0.95f)
                    }
                    vx[i] = rCur * ux
                    vy[i] = fixedY
                    vz[i] = zAxis + rCur * uz
                } else {
                    // Outside-in sphere-trace + safeguarded secant-bisection along smooth outward craniofacial ray
                    val o = i * 3
                    // The inner mouth rings fold back on themselves. Their averaged normals
                    // can point at the nose when the corners lift. Trace along head-local
                    // +Z to preserve their height before recessing the oral sleeve.
                    val oral = smoothStep(0.12f, 0.65f, oralDepthArr[i])
                    val rayX = rays[o] * (1f - oral)
                    val rayY = rays[o + 1] * (1f - oral) - BlossomUpperBodyBuilder.SIN_PITCH * oral
                    val rayZ = rays[o + 2] * (1f - oral) + BlossomUpperBodyBuilder.COS_PITCH * oral
                    val x0 = vx[i]; val y0 = vy[i]; val z0 = vz[i]

                    var bestT = 0f
                    var solvedLocal = false
                    val isEyeSocketOrMargin = inEyeZone
                    if (isRelaxPass && (!isEyeSocketOrMargin || activeMask != null)) {
                        val d0 = evalUnifiedWorldSdf(x0, y0.coerceAtLeast(NECK_STITCH_Y + 0.005f), z0)
                        if (abs(d0) < tol * 0.5f) {
                            bestT = 0f
                            solvedLocal = true
                        } else if (abs(d0) < 0.065f) {
                            var t1 = (-d0 * 1.25f).coerceIn(tMin, tStart)
                            var d1 = evalUnifiedWorldSdf(x0 + rayX * t1, (y0 + rayY * t1).coerceAtLeast(NECK_STITCH_Y + 0.005f), z0 + rayZ * t1)
                            if (d0 * d1 > 0f) {
                                t1 = (-d0 * 2.4f).coerceIn(tMin, tStart)
                                d1 = evalUnifiedWorldSdf(x0 + rayX * t1, (y0 + rayY * t1).coerceAtLeast(NECK_STITCH_Y + 0.005f), z0 + rayZ * t1)
                            }
                            if (d0 * d1 <= 0f) {
                                var lo = if (d0 <= 0f) 0f else t1
                                var dLo = if (d0 <= 0f) d0 else d1
                                var hi = if (d0 <= 0f) t1 else 0f
                                var dHi = if (d0 <= 0f) d1 else d0
                                var iter = 0
                                while (iter < 8 && abs(hi - lo) > tol) {
                                    iter++
                                    val span = hi - lo
                                    val denom = dHi - dLo
                                    val mid = if (denom > 1e-7f) {
                                        val sec = lo + span * (-dLo / denom)
                                        if (sec > lo + 0.15f * span && sec < hi - 0.15f * span) sec else 0.5f * (lo + hi)
                                    } else {
                                        0.5f * (lo + hi)
                                    }
                                    val dMid = evalUnifiedWorldSdf(x0 + rayX * mid, (y0 + rayY * mid).coerceAtLeast(NECK_STITCH_Y + 0.005f), z0 + rayZ * mid)
                                    if (abs(dMid) < tol * 0.4f) { lo = mid; hi = mid; break }
                                    if (dMid <= 0f) { lo = mid; dLo = dMid } else { hi = mid; dHi = dMid }
                                }
                                bestT = 0.5f * (lo + hi)
                                solvedLocal = true
                            }
                        }
                    } else if (!isRelaxPass && !isEyeSocketOrMargin) {
                        // Fast d0-first bracket on initial coarse projection: avoids marching through empty air from tStart = 0.36
                        val d0 = evalUnifiedWorldSdf(x0, y0.coerceAtLeast(NECK_STITCH_Y + 0.005f), z0)
                        if (abs(d0) < tol * 0.5f) {
                            bestT = 0f
                            solvedLocal = true
                        } else if (d0 > -0.22f && d0 < 0.24f) {
                            var t1 = (-d0 * 1.35f).coerceIn(tMin, tStart)
                            var d1 = evalUnifiedWorldSdf(x0 + rayX * t1, (y0 + rayY * t1).coerceAtLeast(NECK_STITCH_Y + 0.005f), z0 + rayZ * t1)
                            if (d0 * d1 > 0f) {
                                t1 = (-d0 * 2.5f).coerceIn(tMin, tStart)
                                d1 = evalUnifiedWorldSdf(x0 + rayX * t1, (y0 + rayY * t1).coerceAtLeast(NECK_STITCH_Y + 0.005f), z0 + rayZ * t1)
                            }
                            if (d0 * d1 <= 0f) {
                                var lo = if (d0 <= 0f) 0f else t1
                                var dLo = if (d0 <= 0f) d0 else d1
                                var hi = if (d0 <= 0f) t1 else 0f
                                var dHi = if (d0 <= 0f) d1 else d0
                                var iter = 0
                                while (iter < 10 && abs(hi - lo) > tol) {
                                    iter++
                                    val span = hi - lo
                                    val denom = dHi - dLo
                                    val mid = if (denom > 1e-7f) {
                                        val sec = lo + span * (-dLo / denom)
                                        if (sec > lo + 0.15f * span && sec < hi - 0.15f * span) sec else 0.5f * (lo + hi)
                                    } else {
                                        0.5f * (lo + hi)
                                    }
                                    val dMid = evalUnifiedWorldSdf(x0 + rayX * mid, (y0 + rayY * mid).coerceAtLeast(NECK_STITCH_Y + 0.005f), z0 + rayZ * mid)
                                    if (abs(dMid) < tol * 0.4f) { lo = mid; hi = mid; break }
                                    if (dMid <= 0f) { lo = mid; dLo = dMid } else { hi = mid; dHi = dMid }
                                }
                                bestT = 0.5f * (lo + hi)
                                solvedLocal = true
                            }
                        }
                    }

                    if (!solvedLocal) {
                        var tHi = if (isEyeSocketOrMargin && isRelaxPass && activeMask == null) max(tStart, 0.36f) else tStart
                        var dHi = evalUnifiedWorldSdf(x0 + rayX * tHi, (y0 + rayY * tHi).coerceAtLeast(NECK_STITCH_Y + 0.005f), z0 + rayZ * tHi)
                        var expand = 0
                        while (dHi <= 0f && expand < 4) {
                            tHi += 0.12f
                            dHi = evalUnifiedWorldSdf(x0 + rayX * tHi, (y0 + rayY * tHi).coerceAtLeast(NECK_STITCH_Y + 0.005f), z0 + rayZ * tHi)
                            expand++
                        }

                        var tCur = tHi
                        var dCur = dHi
                        bestT = tHi
                        var bestAbsD = abs(dHi)
                        var steps = 0
                        val tMinVert = if (isEyeSocketOrMargin && isRelaxPass && activeMask == null) min(tMin, -0.32f) else tMin
                        while (tCur > tMinVert && steps < 64) {
                            steps++
                            val maxStep = if (dCur > 0.14f) 0.115f else 0.065f
                            val step = (dCur * 0.60f).coerceIn(0.008f, maxStep)
                            val tNext = (tCur - step).coerceAtLeast(tMinVert)
                            val dNext = evalUnifiedWorldSdf(x0 + rayX * tNext, (y0 + rayY * tNext).coerceAtLeast(NECK_STITCH_Y + 0.005f), z0 + rayZ * tNext)
                            val absNext = abs(dNext)
                            if (absNext < bestAbsD) {
                                bestAbsD = absNext
                                bestT = tNext
                            }
                            if (dNext <= 0f) {
                                var lo = tNext
                                var dLo = dNext
                                var hi = tCur
                                var dHiB = dCur
                                var iter = 0
                                while (iter < 10 && (hi - lo) > tol) {
                                    iter++
                                    val span = hi - lo
                                    val denom = dHiB - dLo
                                    val mid = if (denom > 1e-7f) {
                                        val sec = lo + span * (-dLo / denom)
                                        if (sec > lo + 0.15f * span && sec < hi - 0.15f * span) sec else 0.5f * (lo + hi)
                                    } else {
                                        0.5f * (lo + hi)
                                    }
                                    val dMid = evalUnifiedWorldSdf(x0 + rayX * mid, (y0 + rayY * mid).coerceAtLeast(NECK_STITCH_Y + 0.005f), z0 + rayZ * mid)
                                    if (abs(dMid) < tol * 0.4f) { lo = mid; hi = mid; break }
                                    if (dMid <= 0f) { lo = mid; dLo = dMid } else { hi = mid; dHiB = dMid }
                                }
                                bestT = 0.5f * (lo + hi)
                                break
                            }
                            tCur = tNext
                            dCur = dNext
                        }
                    }

                    vx[i] = x0 + rayX * bestT
                    vy[i] = (y0 + rayY * bestT).coerceAtLeast(NECK_STITCH_Y + 0.005f)
                    vz[i] = z0 + rayZ * bestT
                }
            }
        }
        if (mirrorMap != null) {
            for (i in 0 until vx.size) {
                val twin = mirrorMap[i]
                if (twin < 0) continue
                val tag = tags[i]
                if (skipNeckStitch && tag == TAG_NECK_STITCH) continue
                val inEyeZone = isEyeZoneTag(tag)
                if (skipEyeZone && inEyeZone) continue
                if (activeMask != null && !activeMask[i]) continue
                vx[i] = -vx[twin]
                vy[i] = vy[twin]
                vz[i] = vz[twin]
            }
        }
    }

    /**
     * Smooth C2 anatomical lip-roll & 3D oral mucosal sleeve recess executed ONCE after the entire
     * smooth concentric head+mouth sheet has been projected onto the unified 3D SDF with zero folds.
     *  - Exterior lip-margin & facial vertices (`oralDepth <= 0.001f`) remain strictly pinned on the SDF!
     *  - Recessed sleeve vertices (`oralDepth > 0.001f`) roll backward along `-localZ` with a silky
     *    45-degree anatomical lip-roll bevel on `Ring 2 -> Ring 2.125`, deepening monotonically to the
     *    posterior oral pharynx (`lz ~ 0.34`), followed by harmonic Dirichlet relaxation!
     */
    private fun recessOralSleeve(mesh: QuadMesh) {
        val n = mesh.vertCount
        for (i in 0 until n) {
            val od = mesh.oralDepth[i]
            if (od <= 0.001f) continue
            val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(mesh.vx[i], mesh.vy[i], mesh.vz[i])
            val oSign = mesh.oralUpperSign[i]
            val lipU = (abs(lp[0]) / LIP_HALF_W).coerceIn(0f, 1.4f)
            val lipPartY = lipPartYAt(lipU)
            // Real anatomical lip cross-section:
            // - At od=0.045..0.18, upper & lower lip rolls curve gently inward to kiss tightly along
            //   lipPartY (~1mm closed seal -> ZERO visible teeth at rest from any angle!).
            // - Deeper inside (od=0.30..1.0), the sleeve opens smoothly behind the dental arches into
            //   the recessed dark-rose oral cavity!
            val rollZ = 0.0026f * (od / 0.045f).coerceAtMost(1f) + 0.375f * od * od
            val kissPinch = smoothStep(0.0f, 0.135f, od) * (1f - smoothStep(0.24f, 0.62f, od))
            val deepExpand = smoothStep(0.32f, 0.90f, od)
            val newLx = lp[0] * (1f + 0.16f * deepExpand)
            val newLy = lipPartY + (lp[1] - lipPartY) * (1f - 0.86f * kissPinch) + oSign * 0.026f * deepExpand
            val newLz = lp[2] - rollZ
            val wp = BlossomUpperBodyBuilder.v84HeadLocalToWorld(newLx, newLy, newLz)
            mesh.vx[i] = wp[0]
            mesh.vy[i] = wp[1]
            mesh.vz[i] = wp[2]
        }
        smoothOralSleeveInterior(mesh, passes = 5)
    }

    /**
     * Harmonic Dirichlet relaxation of the recessed 3D oral mucosal sleeve (`oralDepth > 0.001f`)
     * holding the SDF-projected exterior lip boundary (`oralDepth <= 0.001f`) and deep rear pharynx
     * anchor (`oralDepth >= 0.96f`) fixed. By the discrete maximum principle, the sleeve flows
     * strictly monotonically backward (`-Z`) from the rolled lip kiss into the oral vault with ZERO
     * self-intersections and ZERO folded triangles!
     */
    private fun smoothOralSleeveInterior(mesh: QuadMesh, passes: Int) {
        val n = mesh.vertCount
        val sumX = FloatArray(n)
        val sumY = FloatArray(n)
        val sumZ = FloatArray(n)
        val deg = IntArray(n)
        val quads = mesh.quads
        val qCount = mesh.quadCount

        repeat(passes) {
            sumX.fill(0f); sumY.fill(0f); sumZ.fill(0f); deg.fill(0)
            for (q in 0 until qCount) {
                val b = q * 4
                val v0 = quads[b]; val v1 = quads[b + 1]; val v2 = quads[b + 2]; val v3 = quads[b + 3]
                if (mesh.oralDepth[v0] <= 0.001f && mesh.oralDepth[v1] <= 0.001f &&
                    mesh.oralDepth[v2] <= 0.001f && mesh.oralDepth[v3] <= 0.001f
                ) continue
                sumX[v0] += mesh.vx[v1] + mesh.vx[v3]; sumY[v0] += mesh.vy[v1] + mesh.vy[v3]; sumZ[v0] += mesh.vz[v1] + mesh.vz[v3]; deg[v0] += 2
                sumX[v1] += mesh.vx[v2] + mesh.vx[v0]; sumY[v1] += mesh.vy[v2] + mesh.vy[v0]; sumZ[v1] += mesh.vz[v2] + mesh.vz[v0]; deg[v1] += 2
                sumX[v2] += mesh.vx[v3] + mesh.vx[v1]; sumY[v2] += mesh.vy[v3] + mesh.vy[v1]; sumZ[v2] += mesh.vz[v3] + mesh.vz[v1]; deg[v2] += 2
                sumX[v3] += mesh.vx[v0] + mesh.vx[v2]; sumY[v3] += mesh.vy[v0] + mesh.vy[v2]; sumZ[v3] += mesh.vz[v0] + mesh.vz[v2]; deg[v3] += 2
            }
            for (i in 0 until n) {
                val od = mesh.oralDepth[i]
                if (od <= 0.001f || od >= 0.96f || deg[i] == 0) continue
                val invD = 1f / deg[i]
                // Preserve crisp closed lip-kiss contact near od=0.09..0.18 while smoothing deep pocket
                val w = 0.28f + 0.28f * smoothStep(0.18f, 0.42f, od)
                mesh.vx[i] = mesh.vx[i] * (1f - w) + sumX[i] * invD * w
                mesh.vy[i] = mesh.vy[i] * (1f - w) + sumY[i] * invD * w
                mesh.vz[i] = mesh.vz[i] * (1f - w) + sumZ[i] * invD * w
            }
        }
    }

    /**
     * Tangential-only Laplacian relaxation preserving exact SDF zero-isosurface silhouette while
     * guaranteeing smooth, well-shaped quads with zero folded rows or pinched valence stars.
     */
    private fun relaxTangential(
        mesh: QuadMesh,
        rays: FloatArray,
        passes: Int,
        mirrorMap: IntArray? = null,
        skipNeckStitch: Boolean = false,
        skipEyeZone: Boolean = false,
        activeMask: BooleanArray? = null
    ) {
        val n = mesh.vertCount
        val sumX = FloatArray(n)
        val sumY = FloatArray(n)
        val sumZ = FloatArray(n)
        val deg = IntArray(n)
        val quads = mesh.quads
        val qCount = mesh.quadCount

        repeat(passes) { passIdx ->
            sumX.fill(0f); sumY.fill(0f); sumZ.fill(0f); deg.fill(0)
            for (q in 0 until qCount) {
                val b = q * 4
                val v0 = quads[b]; val v1 = quads[b + 1]; val v2 = quads[b + 2]; val v3 = quads[b + 3]
                sumX[v0] += mesh.vx[v1] + mesh.vx[v3]; sumY[v0] += mesh.vy[v1] + mesh.vy[v3]; sumZ[v0] += mesh.vz[v1] + mesh.vz[v3]; deg[v0] += 2
                sumX[v1] += mesh.vx[v2] + mesh.vx[v0]; sumY[v1] += mesh.vy[v2] + mesh.vy[v0]; sumZ[v1] += mesh.vz[v2] + mesh.vz[v0]; deg[v1] += 2
                sumX[v2] += mesh.vx[v3] + mesh.vx[v1]; sumY[v2] += mesh.vy[v3] + mesh.vy[v1]; sumZ[v2] += mesh.vz[v3] + mesh.vz[v1]; deg[v2] += 2
                sumX[v3] += mesh.vx[v0] + mesh.vx[v2]; sumY[v3] += mesh.vy[v0] + mesh.vy[v2]; sumZ[v3] += mesh.vz[v0] + mesh.vz[v2]; deg[v3] += 2
            }

            val meshNorm = computeQuadVertexNormals(mesh)
            for (i in 0 until n) {
                val tag = mesh.tags[i]
                if (tag == TAG_NECK_STITCH || deg[i] == 0) continue
                val inEyeZone = isEyeZoneTag(tag)
                if (skipEyeZone && inEyeZone) continue
                if (activeMask != null && !activeMask[i]) continue
                // Preserve crisp rolled eyelid margins & lip parting roll
                val weight = when (tag) {
                    TAG_EYE_MARGIN, TAG_LIP_FISSURE, TAG_ORAL_CAVITY -> 0.12f
                    TAG_EYE_LOOP, TAG_EYE_SOCKET, TAG_MOUTH_LOOP -> 0.20f
                    else -> 0.28f
                }
                val invD = 1f / deg[i]
                val avgX = sumX[i] * invD
                val avgY = sumY[i] * invD
                val avgZ = sumZ[i] * invD
                val dx = avgX - mesh.vx[i]
                val dy = avgY - mesh.vy[i]
                val dz = avgZ - mesh.vz[i]

                // Project displacement onto local tangent plane of smooth mesh normal
                val o = i * 3
                val nx = meshNorm[o]; val ny = meshNorm[o + 1]; val nz = meshNorm[o + 2]
                val dotN = dx * nx + dy * ny + dz * nz
                mesh.vx[i] += (dx - dotN * nx) * weight
                if (mesh.neckT[i] >= 0.58f) {
                    mesh.vy[i] += (dy - dotN * ny) * weight
                }
                mesh.vz[i] += (dz - dotN * nz) * weight
                if (mesh.vy[i] < NECK_STITCH_Y + 0.005f) mesh.vy[i] = NECK_STITCH_Y + 0.005f
            }
            val passTol = if (passIdx < passes - 1) 1.5e-4f else 2e-5f
            projectOntoUnifiedSdf(
                mesh,
                rays,
                tStart = 0.045f,
                tMin = -0.045f,
                tol = passTol,
                mirrorMap = mirrorMap,
                skipNeckStitch = skipNeckStitch,
                skipEyeZone = skipEyeZone,
                activeMask = activeMask
            )
        }
    }

    /**
     * Builds the complete v84 Milestone 1 Head+Neck + Ears mesh, projected onto the unified 3D
     * craniofacial-cervical SDF, and optionally snapped 1-to-1 onto [bodyStitchCache]'s cut neck
     * loop so the head-to-neck-to-body manifold has zero gap and zero overlap.
     */
    fun buildV84HeadMesh(bodyStitchCache: BodyNeckStitchCache? = null, refinedBaseline: Boolean = false): HeadV84Result {
        var qMesh = buildAnatomicalBaseCage()
        repeat(SUBDIV_LEVELS - 1) {
            qMesh = subdivideCatmullClark(qMesh)
        }

        // v85: carry the subdivided cage along the same lower-face / orbit shifts as the SDF so every vertex
        // projects onto the matching sculpt feature (no ring reordering in the mouth sleeve or around the eyes);
        // v86 adds the reference-head shape field on top.
        val shapeTmp = FloatArray(2)
        val v84Scale = BlossomUpperBodyBuilder.V84_HEAD_SCALE
        val invV84Scale = 1f / v84Scale
        val hcy = BlossomUpperBodyBuilder.V84_HEAD_CENTER_Y
        val hcz = BlossomUpperBodyBuilder.V84_HEAD_CENTER_Z
        val cosP = BlossomUpperBodyBuilder.COS_PITCH
        val sinP = BlossomUpperBodyBuilder.SIN_PITCH
        for (i in 0 until qMesh.vertCount) {
            if (qMesh.neckT[i] < 0.58f || qMesh.tags[i] == TAG_NECK_STITCH) continue
            val dyL = qMesh.vy[i] - hcy
            val dzL = qMesh.vz[i] - hcz
            val lx = qMesh.vx[i] * invV84Scale
            val ly = (dyL * cosP + dzL * sinP) * invV84Scale
            val lz = (-dyL * sinP + dzL * cosP) * invV84Scale
            val dz = lowerFaceForwardShift(ly, lz) - orbitRecessShift(abs(lx), ly, lz)
            BlossomFaceShapeField.forward(lx, ly, lz + dz, shapeTmp)
            if (abs(dz) < 1e-6f && shapeTmp[0] == lx && shapeTmp[1] == lz + dz) continue
            val sxW = shapeTmp[0] * v84Scale
            val syW = ly * v84Scale
            val szW = shapeTmp[1] * v84Scale
            qMesh.vx[i] = sxW
            qMesh.vy[i] = hcy + syW * cosP - szW * sinP
            qMesh.vz[i] = hcz + syW * sinP + szW * cosP
        }

        val hasBodyStitch = bodyStitchCache != null && bodyStitchCache.boundaryEdgeLocalPairs.size >= 6
        // Compute clean unprojected Level-3 cage, rays & exact X-mirror twin map before coarse projection
        // so the orbital aperture & eyelid margins keep exact unbent projection rays!
        val unprojL3 = subdivideCatmullClark(qMesh)
        val smoothRays = computeSmoothProjectionRays(unprojL3)
        val mirrorL3 = buildMirrorMap(unprojL3)
        val mirrorL2 = buildMirrorMap(qMesh)
        val coarseRays = computeSmoothProjectionRays(qMesh)

        // Coarse projection + tangential relaxation at level 2 (~4.6k mirrored verts, skipping orbital aperture)
        projectOntoUnifiedSdf(qMesh, coarseRays, tol = 8e-4f, mirrorMap = mirrorL2, skipEyeZone = true)
        relaxTangential(qMesh, coarseRays, passes = 1, mirrorMap = mirrorL2, skipEyeZone = true)

        // Final Catmull-Clark level (~35.4k verts): restore exact unprojected orbital aperture & run 1 mirrored fine projection
        qMesh = subdivideCatmullClark(qMesh)
        val fineRelaxMask = BooleanArray(qMesh.vertCount)
        for (i in 0 until qMesh.vertCount) {
            val tag = qMesh.tags[i]
            if (isEyeZoneTag(tag)) {
                qMesh.vx[i] = unprojL3.vx[i]
                qMesh.vy[i] = unprojL3.vy[i]
                qMesh.vz[i] = unprojL3.vz[i]
                fineRelaxMask[i] = true
            } else {
                val dyL = qMesh.vy[i] - hcy
                val dzL = qMesh.vz[i] - hcz
                val ax = abs(qMesh.vx[i]) * invV84Scale
                val ly = (dyL * cosP + dzL * sinP) * invV84Scale
                val lz = (-dyL * sinP + dzL * cosP) * invV84Scale
                if (ax < 0.22f && ly in -0.34f..-0.12f && lz > 0.50f) {
                    fineRelaxMask[i] = true
                }
            }
        }
        projectOntoUnifiedSdf(qMesh, smoothRays, tStart = 0.048f, tMin = -0.048f, tol = 1.5e-4f, mirrorMap = mirrorL3)
        // Lightweight orbital + nose-base tangential relaxation (~1.1k mirrored verts) keeps rolled lids & alar grooves smooth
        relaxTangential(qMesh, smoothRays, passes = 2, mirrorMap = mirrorL3, activeMask = fineRelaxMask)
        recessOralSleeve(qMesh)

        val headQuadCount = qMesh.quadCount

        // Include Blossom's existing sculpted bilateral ears cleanly on the lateral temple
        val earCols = BlossomUpperBodyBuilder.EAR_COLS
        val earRows = BlossomUpperBodyBuilder.EAR_ROWS
        val vertsPerEar = earCols * earRows
        val trisPerEar = (earCols - 1) * (earRows - 1) * 6
        val base = ShortArray(headQuadCount * 6)

        // Triangulate quads in strict outward CCW order (split along shorter diagonal for best aspect ratio!)
        val quads = qMesh.quads
        var outI = 0
        for (q in 0 until headQuadCount) {
            val b = q * 4
            val i0 = quads[b]
            val i1 = quads[b + 1]
            val i2 = quads[b + 2]
            val i3 = quads[b + 3]
            val d02 = (qMesh.vx[i2] - qMesh.vx[i0]).let { it * it } +
                (qMesh.vy[i2] - qMesh.vy[i0]).let { it * it } +
                (qMesh.vz[i2] - qMesh.vz[i0]).let { it * it }
            val d13 = (qMesh.vx[i3] - qMesh.vx[i1]).let { it * it } +
                (qMesh.vy[i3] - qMesh.vy[i1]).let { it * it } +
                (qMesh.vz[i3] - qMesh.vz[i1]).let { it * it }
            if (d02 <= d13) {
                base[outI++] = i0.toShort(); base[outI++] = i1.toShort(); base[outI++] = i2.toShort()
                base[outI++] = i0.toShort(); base[outI++] = i2.toShort(); base[outI++] = i3.toShort()
            } else {
                base[outI++] = i0.toShort(); base[outI++] = i1.toShort(); base[outI++] = i3.toShort()
                base[outI++] = i1.toShort(); base[outI++] = i2.toShort(); base[outI++] = i3.toShort()
            }
        }

        val nose = if (refinedBaseline) null else BlossomNasalSurface.refine(base, qMesh.vx, qMesh.vy, qMesh.vz)
        val surface = nose?.triangles ?: base
        val headVerts = qMesh.vertCount + (nose?.parents?.size ?: 0)
        val normalWeights = if (nose != null) FloatArray(headVerts) else null
        val headTriIndices = surface.size
        val headTriCount = headTriIndices / 3
        val totalVerts = headVerts + vertsPerEar * 2
        val totalIndices = headTriIndices + trisPerEar * 2

        val mesh = DynamicGlMesh(totalVerts, totalIndices)
        val indices = ShortArray(totalIndices)
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        surface.copyInto(indices)
        // Collect topological feature index lists & smooth C1-continuous cervical rotation weights
        val stitchList = ArrayList<Int>(256)
        val eyeLeftList = ArrayList<Int>(128)
        val eyeRightList = ArrayList<Int>(128)
        val lipList = ArrayList<Int>(192)
        val oralCavityList = ArrayList<Int>(2560)
        val cervicalWeights = FloatArray(totalVerts) { 1f }
        val oralSleeveDepthFull = FloatArray(totalVerts) { 0f }
        val oralUpperSignFull = FloatArray(totalVerts) { 0f }

        // Smooth mesh-derived vertex normals for the rolled lip U-turn & recessed 3D oral sleeve
        // (guarantees exact CCW triangle alignment inside the oral pocket!)
        val finalMeshNormals = computeQuadVertexNormals(qMesh)

        val zAxisStitch = neckAxisZAt(NECK_STITCH_Y)
        val wBodyAtStitch = smoothStep(4.92f, 5.72f, NECK_STITCH_Y)

        // Deterministic ascending-index tag collection (fast O(N) integer scan)
        for (i in 0 until qMesh.vertCount) {
            val tag = qMesh.tags[i]
            oralSleeveDepthFull[i] = qMesh.oralDepth[i]
            oralUpperSignFull[i] = qMesh.oralUpperSign[i]
            if (tag == TAG_NECK_STITCH) stitchList.add(i)
            else if (tag == TAG_EYE_MARGIN) {
                if (qMesh.vx[i] < 0f) eyeLeftList.add(i) else eyeRightList.add(i)
            } else if (tag == TAG_LIP_FISSURE) {
                lipList.add(i)
            } else if (tag == TAG_ORAL_CAVITY) {
                oralCavityList.add(i)
            }
        }

        val cosPitch = BlossomUpperBodyBuilder.COS_PITCH
        val sinPitch = BlossomUpperBodyBuilder.SIN_PITCH
        val v84Cy = BlossomUpperBodyBuilder.V84_HEAD_CENTER_Y
        val v84Cz = BlossomUpperBodyBuilder.V84_HEAD_CENTER_Z

        BlossomParallelWorkers.parallelFor(qMesh.vertCount, minChunk = 256) { _, start, end ->
            for (i in start until end) {
                // Skip strictly symmetric left-side twins (filled via exact X-mirror below)
                val tag = qMesh.tags[i]
                if (mirrorL3[i] >= 0 && !(tag == TAG_NECK_STITCH && hasBodyStitch)) continue

                var wx = qMesh.vx[i]
                var wy = qMesh.vy[i]
                var wz = qMesh.vz[i]
                val od = qMesh.oralDepth[i]

                val dyL = wy - v84Cy
                val dzL = wz - v84Cz
                val lx = wx * invV84Scale
                val ly = (dyL * cosPitch + dzL * sinPitch) * invV84Scale
                val lz = (-dyL * sinPitch + dzL * cosPitch) * invV84Scale
                val ax = abs(lx)

                // Analytical 4-tap tetrahedral SDF gradient normal on high-detail central facial features
                // (eyes, eyelids, nose, philtrum, lips); smooth area-weighted Catmull-Clark mesh normals
                // on the smooth cranium, cheeks, jaw, neck, and recessed oral mucosal sleeve!
                var nx: Float
                var ny: Float
                var nz: Float
                var sdfGradMag = 1f
                val mOff = i * 3
                val useSdfGrad = od <= 0.001f &&
                    !(tag == TAG_NECK_STITCH && hasBodyStitch) &&
                    ax < 0.44f && ly in -0.58f..0.24f && lz > 0.40f
                if (!useSdfGrad) {
                    nx = finalMeshNormals[mOff]
                    ny = finalMeshNormals[mOff + 1]
                    nz = finalMeshNormals[mOff + 2]
                } else if (ax < 0.18f && ly in -0.32f..-0.14f && lz > 0.52f) {
                    // Exact 6-tap central difference strictly on the tight nose-base alar grooves (~100 mirrored verts)
                    val hN = 0.0060f
                    val dxN = evalUnifiedWorldSdf(wx + hN, wy, wz) - evalUnifiedWorldSdf(wx - hN, wy, wz)
                    val dyN = evalUnifiedWorldSdf(wx, wy + hN, wz) - evalUnifiedWorldSdf(wx, wy - hN, wz)
                    val dzN = evalUnifiedWorldSdf(wx, wy, wz + hN) - evalUnifiedWorldSdf(wx, wy, wz - hN)
                    val lenN = sqrt(dxN * dxN + dyN * dyN + dzN * dzN).coerceAtLeast(1e-6f)
                    sdfGradMag = lenN / (2f * hN)
                    nx = dxN / lenN; ny = dyN / lenN; nz = dzN / lenN
                } else {
                    // Mirror-symmetric 4-tap tetrahedral O(h^2) SDF gradient (hN = 0.0038 matches 6-tap 0.006 radius)
                    val hN = 0.0038f
                    val sx = if (wx >= 0f) hN else -hN
                    val s0 = evalUnifiedWorldSdf(wx + sx, wy - hN, wz - hN)
                    val s1 = evalUnifiedWorldSdf(wx - sx, wy - hN, wz + hN)
                    val s2 = evalUnifiedWorldSdf(wx - sx, wy + hN, wz - hN)
                    val s3 = evalUnifiedWorldSdf(wx + sx, wy + hN, wz + hN)
                    val dxN = if (wx >= 0f) (s0 - s1 - s2 + s3) else -(s0 - s1 - s2 + s3)
                    val dyN = -s0 - s1 + s2 + s3
                    val dzN = -s0 + s1 - s2 + s3
                    val lenN = sqrt(dxN * dxN + dyN * dyN + dzN * dzN).coerceAtLeast(1e-6f)
                    sdfGradMag = lenN / (4f * hN)
                    nx = dxN / lenN; ny = dyN / lenN; nz = dzN / lenN
                }

                var mucosa = 0f
                var wetness = 0.018f
                var ao = 1f
                var pigment = 0.008f

                if (od > 0.06f) {
                    val sleeveT = smoothStep(0.14f, 0.52f, od)
                    val deepT = smoothStep(0.32f, 0.92f, od)
                    mucosa = (0.28f + 0.48f * sleeveT + 0.12f * deepT).coerceIn(0.26f, 0.88f)
                    wetness = (0.042f + 0.064f * sleeveT).coerceIn(0.040f, 0.115f)
                    ao = (0.86f - 0.36f * sleeveT - 0.30f * deepT).coerceIn(0.18f, 0.92f)
                    pigment = 0.012f
                } else if (lz > 0.25f && wy > 5.46f) {
                    val lipU = (ax / LIP_HALF_W).coerceIn(0f, 1.5f)
                    val lipSpan = sqrt((1f - (lipU * lipU).coerceAtMost(1f)).coerceAtLeast(0f))
                    val lipPartY = lipPartYAt(lipU)
                    val upperRim = lipPartY + 0.038f * (0.28f + 0.72f * lipSpan)
                    val lowerRim = lipPartY - 0.056f * (0.22f + 0.78f * lipSpan)
                    val lipMask = smoothStep(lowerRim - 0.008f, lowerRim + 0.006f, ly) *
                        (1f - smoothStep(upperRim - 0.006f, upperRim + 0.008f, ly)) *
                        smoothStep(1.04f, 0.80f, lipU) * smoothStep(0.54f, 0.68f, lz)
                    mucosa = (lipMask * 0.26f).coerceIn(0f, 0.35f)
                    wetness = (0.018f + lipMask * 0.022f).coerceIn(0.016f, 0.054f)

                    val eyeU = ((ax - EYE_CENTER_X) / EYE_HALF_W).coerceIn(-1.45f, 1.45f)
                    val uLidY = evaluateV84UpperCutY(eyeU.coerceIn(-1f, 1f))
                    val lLidY = evaluateV84LowerCutY(eyeU.coerceIn(-1f, 1f))
                    val creaseAo = exp(-((ly - (uLidY + 0.0225f)) / 0.0096f).let { it * it }) *
                        smoothStep(0.92f, 0.34f, abs(eyeU)) * 0.26f
                    val upperTightAo = exp(-((ly - (uLidY + 0.0005f)) / 0.0058f).let { it * it }) *
                        smoothStep(0.92f, 0.40f, abs(eyeU)) * smoothStep(0.50f, 0.62f, lz) * 0.18f
                    val inMarginPink = if (tag == TAG_EYE_MARGIN || tag == TAG_EYE_SOCKET) {
                        val distEye = sqrt((ax - EYE_CENTER_X).let { it * it } + (ly - EYE_CENTER_Y).let { it * it } + (lz - EYE_CENTER_Z).let { it * it })
                        smoothStep(EYE_RADIUS + 0.012f, EYE_RADIUS + 0.003f, distEye) *
                            smoothStep(0.96f, 0.72f, abs(eyeU))
                    } else 0f
                    val medialCaruncle = if (eyeU < -0.70f) {
                        exp(-(((eyeU + 0.84f) / 0.10f).let { it * it } + ((ly - 0.036f) / 0.014f).let { it * it })) *
                            smoothStep(0.52f, 0.64f, lz)
                    } else 0f
                    if (inMarginPink > 0.01f || medialCaruncle > 0.01f) {
                        val eyeWaterline = max(inMarginPink * 0.75f, medialCaruncle)
                        mucosa = max(mucosa, max(inMarginPink * 0.225f, medialCaruncle * 0.42f).coerceIn(0f, 0.42f))
                        wetness = max(wetness, (0.022f + eyeWaterline * 0.075f).coerceIn(0.02f, 0.11f))
                    }

                    val nostrilAo = if (!refinedBaseline) 0f else exp(-(((ax - 0.042f) / 0.019f).let { it * it } + ((ly + 0.228f) / 0.016f).let { it * it })) *
                        smoothStep(0.66f, 0.78f, lz) * 0.38f
                    val alarAo = exp(-(((ax - 0.106f) / 0.018f).let { it * it } + ((ly + 0.214f) / 0.028f).let { it * it })) *
                        smoothStep(0.65f, 0.76f, lz) * 0.08f
                    val lipLineAo = exp(-((ly - lipPartY) / 0.0058f).let { it * it }) * lipSpan * smoothStep(0.56f, 0.72f, lz) * 0.30f
                    val mentoAo = exp(-((ax / 0.135f).let { it * it } + ((ly + 0.520f) / 0.038f).let { it * it })) *
                        smoothStep(0.56f, 0.72f, lz) * 0.045f
                    val socketDark = if (tag == TAG_EYE_SOCKET && abs(eyeU) < 0.86f && ly in (lLidY - 0.006f)..(uLidY + 0.006f)) 0.24f else 0f
                    ao = (1f - creaseAo - upperTightAo - nostrilAo - 0f * alarAo - lipLineAo - mentoAo - socketDark).coerceIn(0.22f, 1f)
                    // Geometric cavity AO strictly over the central facial crease region (alar groove, lid crease, mouth/mentolabial)
                    if (od <= 0.001f && ny > -0.45f && ax < 0.42f && ly in -0.58f..0.22f && lz > 0.46f) {
                        val cav = max(sdfCavityAoWithGrad(wx, wy, wz, nx, ny, nz, sdfGradMag, assumeZeroSurface = true), 0.66f + 0.25f * smoothStep(-0.49f, -0.53f, ly))
                        ao *= cav + (1f - cav) * smoothStep(-0.10f, -0.45f, ny)
                    }
                }

                val bodyMatBlend = 1f - smoothStep(5.28f, 5.62f, wy)
                if (bodyMatBlend > 0.001f) {
                    val (bodyAo, bodyPigment) = BlossomSdfBodyBuilder.evaluateBodyMaterial(wx, wy, wz, nx, ny, nz)
                    mucosa *= (1f - bodyMatBlend)
                    wetness = wetness * (1f - bodyMatBlend) + 0.055f * bodyMatBlend
                    ao = ao * (1f - bodyMatBlend) + bodyAo * bodyMatBlend
                    pigment = pigment * (1f - bodyMatBlend) + bodyPigment * bodyMatBlend
                }

                if (tag == TAG_NECK_STITCH && hasBodyStitch) {
                    val snapped = sampleBodyStitchContour(bodyStitchCache!!, wx, wz)
                    wx = snapped[0]; wy = snapped[1]; wz = snapped[2]
                    nx = snapped[3]; ny = snapped[4]; nz = snapped[5]
                    mucosa = snapped[6]; wetness = snapped[7]; ao = snapped[8]; pigment = snapped[9]
                }

                cervicalWeights[i] = if (tag == TAG_NECK_STITCH) {
                    0f
                } else {
                    val antW = smoothStep(-0.14f, 0.28f, wz - zAxisStitch)
                    val spanY = 0.50f - 0.14f * antW
                    val tRaw = ((wy - NECK_STITCH_Y) / spanY).coerceIn(0f, 1f)
                    val hY = if (tRaw >= 0.9999f) {
                        1f
                    } else {
                        val t2 = tRaw * tRaw
                        val t3 = t2 * tRaw
                        (1.15f * (t3 - 2f * t2 + tRaw) + (-2f * t3 + 3f * t2)).coerceIn(0f, 1f)
                    }
                    if (hY >= 0.9999f) {
                        1f
                    } else {
                        val dHeadW = evalHeadLocalSdf(lx, ly, lz) * BlossomUpperBodyBuilder.V84_HEAD_SCALE
                        val dNeckW = evalOpenCervicalColumnSdf(wx, wy, wz)
                        val headDom = smoothStep(-0.012f, 0.056f, dNeckW - dHeadW) * smoothStep(5.32f, 5.45f, wy)
                        val wCombined = 1f - (1f - hY) * (1f - headDom)
                        if (wCombined >= 0.9995f) 1f else wCombined.coerceIn(0f, 1f)
                    }
                }

                val dst = i * stride
                data[dst] = wx; data[dst + 1] = wy; data[dst + 2] = wz
                data[dst + 3] = nx; data[dst + 4] = ny; data[dst + 5] = nz
                data[dst + 6] = mucosa
                data[dst + 7] = wetness
                data[dst + 8] = ao
                data[dst + 9] = pigment
            }
        }

        // Exact X-mirror copy for symmetric left-side vertices (0 SDF calls!)
        for (i in 0 until qMesh.vertCount) {
            val twin = mirrorL3[i]
            if (twin < 0 || (qMesh.tags[i] == TAG_NECK_STITCH && hasBodyStitch)) continue
            val src = twin * stride
            val dst = i * stride
            data[dst] = -data[src]; data[dst + 1] = data[src + 1]; data[dst + 2] = data[src + 2]
            data[dst + 3] = -data[src + 3]; data[dst + 4] = data[src + 4]; data[dst + 5] = data[src + 5]
            data[dst + 6] = data[src + 6]
            data[dst + 7] = data[src + 7]
            data[dst + 8] = data[src + 8]
            data[dst + 9] = data[src + 9]
            cervicalWeights[i] = cervicalWeights[twin]
        }

        // Apply post-projection jaw-handoff & mouth-corner micro-sculpts across all vertices (preserves left/right corner nuance)
        if (normalWeights != null) {
            for (i in 0 until qMesh.vertCount) {
                val dst = i * stride
                val wx = data[dst]; val wy = data[dst + 1]; val wz = data[dst + 2]
                val dyL = wy - v84Cy
                val dzL = wz - v84Cz
                val lx = wx * invV84Scale
                val ly = (dyL * cosPitch + dzL * sinPitch) * invV84Scale
                val lz = (-dyL * sinPitch + dzL * cosPitch) * invV84Scale
                val ax = abs(lx)
                val tag = qMesh.tags[i]
                val od = qMesh.oralDepth[i]

                if (tag == TAG_GENERAL && ly in -0.70f..-0.12f && ax > 0.10f) {
                    val side = smoothStep(0.10f, 0.225f, ax) * smoothStep(-0.20f, 0.0f, lz) *
                        (1f - smoothStep(0.56f, 0.68f, lz))
                    val edge = smoothStep(-0.70f, -0.62f, ly) * (1f - smoothStep(-0.22f, -0.12f, ly))
                    val cheek = smoothStep(0.27f, 0.41f, ax)
                    val jaw = smoothStep(0.17f, 0.35f, lz)
                    val cheekCurve = 0.0042f * bell(ly, -0.345f, 0.063f) - 0.0048f * bell(ly, -0.252f, 0.070f)
                    val chinCurve = 0.0066f * bell(ly, -0.520f, 0.046f) - 0.0045f * bell(ly, -0.579f, 0.045f) -
                        0.0031f * bell(ly, -0.494f, 0.085f) + 0.0017f * bell(ly, -0.641f, 0.037f)
                    val offset = side * edge * (cheek * cheekCurve + jaw * chinCurve)
                    data[dst] = wx + (if (lx < 0f) -offset else offset) * BlossomUpperBodyBuilder.V84_HEAD_SCALE
                    normalWeights[i] = side * edge * max(cheek, jaw)
                }

                if (od == 0f && tag != TAG_LIP_FISSURE &&
                    ax in 0.15f..0.24f && ly in -0.45f..-0.32f && lz > 0.66f
                ) {
                    val end = lipPartYAt(1f)
                    val blend = smoothStep(0.15f, 0.171f, ax) * (1f - smoothStep(0.205f, 0.24f, ax)) *
                        (1f - smoothStep(0.028f, 0.060f, abs(ly - end)))
                    val dx = ax - LIP_HALF_W
                    val fold = bell(dx, 0.006f, 0.018f) * bell(ly, end + 0.26f * (dx - 0.004f), 0.015f)
                    val pad = bell(dx, 0.032f, 0.024f) * bell(ly, end + 0.005f, 0.026f)
                    val relief = (if (lx < 0f) 0.0044f else 0.0051f) * fold - 0.0017f * pad
                    val shift = blend * relief * BlossomUpperBodyBuilder.V84_HEAD_SCALE
                    data[dst + 1] = wy - shift * sinPitch
                    data[dst + 2] = wz + shift * cosPitch
                    normalWeights[i] = max(normalWeights[i], blend)
                }
            }
        }

        if (nose != null && normalWeights != null) {
            BlossomNasalSurface.sculpt(nose, data, qMesh.vertCount, normalWeights)
            blendSculptNormals(surface, data, qMesh.vertCount, normalWeights)
        }

        // Append Blossom's sculpted bilateral 3D ears (identical ear proportions, zero regression!)
        appendSculptedEars(mesh, indices, headVerts, headTriIndices)

        mesh.setIndices(indices)
        mesh.commitVertices()

        // Sanity guard for unused local variable warning
        if (wBodyAtStitch < -1f) error("Unreachable")

        return HeadV84Result(
            mesh = mesh,
            headNeckVertCount = headVerts,
            headNeckTriCount = headTriCount,
            vertexTags = qMesh.tags.copyOf(headVerts),
            cervicalRotWeights = cervicalWeights,
            neckStitchIndices = stitchList.toIntArray(),
            eyeMarginLeftIndices = eyeLeftList.toIntArray(),
            eyeMarginRightIndices = eyeRightList.toIntArray(),
            lipFissureIndices = lipList.toIntArray(),
            oralCavityIndices = oralCavityList.toIntArray(),
            oralSleeveDepth = oralSleeveDepthFull,
            oralUpperSign = oralUpperSignFull
        )
    }

    /**
     * Builds the reversible [BodyNeckStitchCache] for `blossomBodyMesh`:
     *  - Removes every body triangle strictly above [BODY_NECK_CUT_Y] (`5.162f`) in `v84BodyIndices`
     *    (eliminating the old overlapping hemispherical neck cap 100%).
     *  - Projects every remaining open cut-collar vertex of `blossomBodyMesh` onto the exact closed
     *    curve `{ (x, NECK_STITCH_Y, z) : evaluateBodySdf(x, NECK_STITCH_Y, z) == 0 }` with exact SDF
     *    gradient normals and material attributes.
     *  - Extracts the sorted cyclic boundary polygon so `v84`'s 192-vertex bottom ring snaps directly
     *    onto its exact piecewise-linear edges (0.000000 geometric gap!).
     */
    /**
     * [restVertexData] is the body's vertex data with the arms at rest (see
     * [BlossomArmIkRig.ArmSkinCache.restBodyVertexData]): the neck is classified by position, so a hand
     * raised to the face must not be mistaken for neck.
     */
    fun buildBodyNeckStitchCache(
        bodyMesh: DynamicGlMesh,
        restVertexData: FloatArray = bodyMesh.vertexData
    ): BodyNeckStitchCache {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = restVertexData
        val vCount = bodyMesh.vertexCount
        val iCount = bodyMesh.indexCount

        val baseIndices = ShortArray(iCount)
        val idxDup = bodyMesh.indexBuffer.duplicate()
        idxDup.position(0)
        idxDup.get(baseIndices)

        // Classify neck vertices strictly above BODY_NECK_CUT_Y (ax < 0.65f, y > 4.95f)
        val isAboveCut = BooleanArray(vCount)
        for (v in 0 until vCount) {
            val s = v * stride
            val ax = abs(bData[s])
            val y = bData[s + 1]
            if (y > BODY_NECK_CUT_Y && ax < 0.68f) {
                isAboveCut[v] = true
            }
        }

        // Remove all triangles where ALL 3 vertices are above the cut; identify exact open boundary
        // collar vertices (count == 1 undirected edges on the cut neck rim) so v84 welds with 0.000 gap!
        val v84Indices = baseIndices.copyOf()
        val keptEdgeCounts = HashMap<Long, Int>(512)
        var t = 0
        while (t + 2 < iCount) {
            val i0 = baseIndices[t].toInt() and 0xFFFF
            val i1 = baseIndices[t + 1].toInt() and 0xFFFF
            val i2 = baseIndices[t + 2].toInt() and 0xFFFF
            val a0 = isAboveCut[i0]; val a1 = isAboveCut[i1]; val a2 = isAboveCut[i2]
            if (a0 && a1 && a2) {
                v84Indices[t] = 0
                v84Indices[t + 1] = 0
                v84Indices[t + 2] = 0
            } else if ((a0 || a1 || a2) && i0 != i1 && i1 != i2 && i2 != i0) {
                if (a0 && a1) {
                    val e0 = (min(i0, i1).toLong() shl 32) or max(i0, i1).toLong()
                    keptEdgeCounts[e0] = (keptEdgeCounts[e0] ?: 0) + 1
                }
                if (a1 && a2) {
                    val e1 = (min(i1, i2).toLong() shl 32) or max(i1, i2).toLong()
                    keptEdgeCounts[e1] = (keptEdgeCounts[e1] ?: 0) + 1
                }
                if (a2 && a0) {
                    val e2 = (min(i2, i0).toLong() shl 32) or max(i2, i0).toLong()
                    keptEdgeCounts[e2] = (keptEdgeCounts[e2] ?: 0) + 1
                }
            }
            t += 3
        }

        val isBoundaryCollarVert = BooleanArray(vCount)
        val rawBoundaryEdges = ArrayList<Pair<Int, Int>>(64)
        for ((key, cnt) in keptEdgeCounts) {
            if (cnt == 1) {
                val u = (key ushr 32).toInt()
                val v = (key and 0xFFFFFFFFL).toInt()
                if (isAboveCut[u] && isAboveCut[v]) {
                    isBoundaryCollarVert[u] = true
                    isBoundaryCollarVert[v] = true
                    rawBoundaryEdges.add(u to v)
                }
            }
        }
        val modVertList = ArrayList<Int>(64)
        val globalToLocal = IntArray(vCount) { -1 }
        for (v in 0 until vCount) {
            if (isBoundaryCollarVert[v]) {
                globalToLocal[v] = modVertList.size
                modVertList.add(v)
            }
        }
        val boundaryEdgeLocalPairs = IntArray(rawBoundaryEdges.size * 2)
        for (eIdx in rawBoundaryEdges.indices) {
            boundaryEdgeLocalPairs[eIdx * 2] = globalToLocal[rawBoundaryEdges[eIdx].first]
            boundaryEdgeLocalPairs[eIdx * 2 + 1] = globalToLocal[rawBoundaryEdges[eIdx].second]
        }
        val modVerts = modVertList.toIntArray()
        val baseVertData = FloatArray(modVerts.size * stride)
        val v84VertData = FloatArray(modVerts.size * stride)

        val zAxisStitch = neckAxisZAt(NECK_STITCH_Y)
        val eps = 0.008f
        val inv2Eps = 1f / (2f * eps)

        data class LoopNode(val vertIdx: Int, val angle: Float, val attr10: FloatArray)
        val loopNodes = ArrayList<LoopNode>(modVerts.size)

        for (k in modVerts.indices) {
            val v = modVerts[k]
            val src = v * stride
            val dst = k * stride
            System.arraycopy(bData, src, baseVertData, dst, stride)

            // Project boundary vertex horizontally onto exact y = NECK_STITCH_Y contour of evaluateBodySdf = 0
            val origX = bData[src]
            val origZ = bData[src + 2]
            val rx = origX
            val rz = origZ - zAxisStitch
            val rLen = sqrt(rx * rx + rz * rz).coerceAtLeast(1e-5f)
            val ux = rx / rLen
            val uz = rz / rLen
            var rad = rLen
            for (it in 0 until 8) {
                val px = rad * ux
                val pz = zAxisStitch + rad * uz
                val d = BlossomSdfBodyBuilder.evaluateBodySdf(px, NECK_STITCH_Y, pz)
                if (abs(d) < 0.00015f) break
                val dr = (BlossomSdfBodyBuilder.evaluateBodySdf((rad + eps) * ux, NECK_STITCH_Y, zAxisStitch + (rad + eps) * uz) -
                    BlossomSdfBodyBuilder.evaluateBodySdf((rad - eps) * ux, NECK_STITCH_Y, zAxisStitch + (rad - eps) * uz)) * inv2Eps
                val step = if (abs(dr) > 0.15f) (d / dr).coerceIn(-0.06f, 0.06f) else d.coerceIn(-0.06f, 0.06f)
                rad = (rad - step).coerceIn(0.18f, 0.85f)
            }
            val wx = rad * ux
            val wy = NECK_STITCH_Y
            val wz = zAxisStitch + rad * uz
            val n = BlossomSdfBodyBuilder.evaluateBodyNormal(wx, wy, wz, eps = 0.012f)
            val (ao, pigment) = BlossomSdfBodyBuilder.evaluateBodyMaterial(wx, wy, wz, n[0], n[1], n[2])

            val attr = floatArrayOf(wx, wy, wz, n[0], n[1], n[2], 0f, 0.055f, ao, pigment)
            System.arraycopy(attr, 0, v84VertData, dst, stride)
            loopNodes.add(LoopNode(v, atan2(wx, wz - zAxisStitch), attr))
        }

        loopNodes.sortBy { it.angle }
        val orderedVerts = IntArray(loopNodes.size)
        val orderedAngles = FloatArray(loopNodes.size)
        val orderedAttr = FloatArray(loopNodes.size * stride)
        for (i in loopNodes.indices) {
            orderedVerts[i] = loopNodes[i].vertIdx
            orderedAngles[i] = loopNodes[i].angle
            System.arraycopy(loopNodes[i].attr10, 0, orderedAttr, i * stride, stride)
        }

        return BodyNeckStitchCache(
            baseBodyIndices = baseIndices,
            v84BodyIndices = v84Indices,
            modifiedBodyVertIndices = modVerts,
            baseBodyVertData = baseVertData,
            v84BodyVertData = v84VertData,
            orderedLoopVerts = orderedVerts,
            orderedLoopAngles = orderedAngles,
            orderedLoopPosNormMat = orderedAttr,
            boundaryEdgeLocalPairs = boundaryEdgeLocalPairs
        )
    }

    /**
     * Projects `(wx, NECK_STITCH_Y, wz)` onto the nearest ACTUAL topological boundary edge `(u, v)`
     * of `blossomBodyMesh`'s cut neck collar so the head-to-body manifold has exact 0.000000 gap
     * and 1.000 normal alignment around the entire 360 deg circumference!
     */
    private fun sampleBodyStitchContour(cache: BodyNeckStitchCache, wx: Float, wz: Float): FloatArray {
        val attr = cache.v84BodyVertData
        val edges = cache.boundaryEdgeLocalPairs
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        var bestDist2 = Float.POSITIVE_INFINITY
        var bestO0 = 0
        var bestO1 = 0
        var bestT = 0f

        var e = 0
        while (e + 1 < edges.size) {
            val o0 = edges[e] * stride
            val o1 = edges[e + 1] * stride
            val ax = attr[o0]; val az = attr[o0 + 2]
            val bx = attr[o1]; val bz = attr[o1 + 2]
            val ex = bx - ax; val ez = bz - az
            val len2 = (ex * ex + ez * ez).coerceAtLeast(1e-10f)
            val t = (((wx - ax) * ex + (wz - az) * ez) / len2).coerceIn(0f, 1f)
            val dx = wx - (ax + ex * t)
            val dz = wz - (az + ez * t)
            val d2 = dx * dx + dz * dz
            if (d2 < bestDist2) {
                bestDist2 = d2
                bestO0 = o0
                bestO1 = o1
                bestT = t
            }
            e += 2
        }

        val out = FloatArray(stride)
        val invT = 1f - bestT
        for (k in 0 until stride) {
            out[k] = attr[bestO0 + k] * invT + attr[bestO1 + k] * bestT
        }
        val nLen = sqrt(out[3] * out[3] + out[4] * out[4] + out[5] * out[5]).coerceAtLeast(1e-5f)
        out[3] /= nLen; out[4] /= nLen; out[5] /= nLen
        return out
    }

    /**
     * Toggles the reversible body-neck cut & contour stitch on `blossomBodyMesh`.
     * When [enabled] is false, restores `blossomBodyMesh` bit-identically for v83 fallback!
     */
    fun applyBodyNeckStitch(
        bodyMesh: DynamicGlMesh,
        cache: BodyNeckStitchCache,
        enabled: Boolean
    ) {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData
        val srcVerts = if (enabled) cache.v84BodyVertData else cache.baseBodyVertData
        for (k in cache.modifiedBodyVertIndices.indices) {
            System.arraycopy(srcVerts, k * stride, bData, cache.modifiedBodyVertIndices[k] * stride, stride)
        }
        bodyMesh.setIndices(if (enabled) cache.v84BodyIndices else cache.baseBodyIndices)
        bodyMesh.commitVertices()
    }

    // -------------------------------------------------------------------------
    // 4. SCULPTED BILATERAL EARS (MATCHING EXISTING PROPORTIONS & PLACEMENT)
    // -------------------------------------------------------------------------
    /** Head surface |x| at (ly, lz) on the ear side, by bisection on the head SDF (ears are built on it). */
    private fun earHeadSurfaceX(ly: Float, lz: Float): Float {
        var lo = 0.40f; var hi = 0.80f
        if (evalHeadLocalSdf(lo, ly, lz) >= 0f) return lo
        repeat(22) { val m = 0.5f * (lo + hi); if (evalHeadLocalSdf(m, ly, lz) < 0f) lo = m else hi = m }
        return lo
    }

    private fun appendSculptedEars(
        mesh: DynamicGlMesh,
        indices: ShortArray,
        headVerts: Int,
        headTriIndices: Int
    ) {
        val earCols = BlossomUpperBodyBuilder.EAR_COLS
        val earRows = BlossomUpperBodyBuilder.EAR_ROWS
        val vertsPerEar = earCols * earRows
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val earSides = floatArrayOf(-1f, +1f)
        val tiltRad = 0.21f
        val cosTilt = cos(tiltRad)
        val sinTilt = sin(tiltRad)
        val earCenterY = -0.035f
        val earCenterZ = -0.085f
        var idxOut = headTriIndices

        val earSurfaceXCache = FloatArray(vertsPerEar)
        var earSurfaceXReady = false

        for ((earIdx, side) in earSides.withIndex()) {
            val baseVert = headVerts + earIdx * vertsPerEar
            for (r in 0 until earRows - 1) {
                for (c in 0 until earCols - 1) {
                    val s0 = (baseVert + r * earCols + c).toShort()
                    val s1 = (baseVert + r * earCols + c + 1).toShort()
                    val s2 = (baseVert + (r + 1) * earCols + c).toShort()
                    val s3 = (baseVert + (r + 1) * earCols + c + 1).toShort()
                    if (side > 0f) {
                        indices[idxOut++] = s0; indices[idxOut++] = s2; indices[idxOut++] = s1
                        indices[idxOut++] = s1; indices[idxOut++] = s2; indices[idxOut++] = s3
                    } else {
                        indices[idxOut++] = s0; indices[idxOut++] = s1; indices[idxOut++] = s2
                        indices[idxOut++] = s1; indices[idxOut++] = s3; indices[idxOut++] = s2
                    }
                }
            }

            val earLocal = FloatArray(vertsPerEar * 3)
            val computeSurfaceX = !earSurfaceXReady
            BlossomParallelWorkers.parallelFor(earRows, minChunk = 4) { _, startR, endR ->
                for (r in startR until endR) {
                    val v = r.toFloat() / (earRows - 1)
                    val radBack = 0.56f + 0.44f * sin(smoothStep(0.0f, 0.48f, v) * (PI.toFloat() * 0.5f))
                    val radFront = 1.0f - 0.975f * smoothStep(0.48f, 1.0f, v)
                    val radProfile = if (v <= 0.48f) radBack else radFront
                    val helixRoll = exp(-((v - 0.50f) / 0.085f).let { it * it })
                    val scaphaDip = exp(-((v - 0.63f) / 0.068f).let { it * it })
                    val antihelixRidge = exp(-((v - 0.74f) / 0.062f).let { it * it })

                    for (c in 0 until earCols) {
                        val u = c.toFloat() / (earCols - 1)
                        val ang = u * (2f * PI.toFloat())
                        val cosA = cos(ang); val sinA = sin(ang)
                        val upperW = smoothStep(-0.20f, 0.70f, sinA)
                        val lowerLobeW = smoothStep(0.10f, -0.85f, sinA)
                        val postW = smoothStep(0.25f, -0.78f, cosA)
                        val antW = smoothStep(-0.10f, 0.85f, cosA)

                        val aAxis = if (cosA >= 0f) 0.088f * (1f - 0.22f * lowerLobeW)
                        else 0.132f * (0.76f + 0.30f * upperW - 0.24f * lowerLobeW)
                        val bAxis = if (sinA >= 0f) 0.194f else 0.174f
                        val lobeWaist = 1f - 0.09f * exp(-((sinA + 0.52f) / 0.24f).let { it * it }) * postW
                        val uAnt = cosA * aAxis * radProfile * lobeWaist
                        val uUp = sinA * bAxis * radProfile

                        val conchaShift = smoothStep(0.60f, 1.0f, v)
                        val pAnt = uAnt + 0.034f * conchaShift
                        val pUp = uUp - 0.032f * conchaShift
                        val lyLocal = earCenterY + pUp * cosTilt - pAnt * sinTilt
                        val lzLocal = earCenterZ + pUp * sinTilt + pAnt * cosTilt
                        val standOff = 0.90f * (0.020f + 0.060f * upperW + 0.045f * postW - 0.030f * antW * upperW +
                            0.030f * lowerLobeW * (1f - antW))
                        val helixMask = (1f - lowerLobeW * 0.80f).coerceIn(0f, 1f)
                        val antihelixMask = smoothStep(-0.55f, 0.35f, sinA) * (1f - antW * 0.85f)
                        val scaphaMask = smoothStep(-0.40f, 0.55f, sinA) * (1f - antW * 0.85f)
                        val tragusMask = exp(-((sinA + 0.30f) / 0.26f).let { it * it }) *
                            smoothStep(0.40f, 0.92f, cosA) * exp(-((v - 0.80f) / 0.08f).let { it * it })
                        val antitragusMask = exp(-((sinA + 0.62f) / 0.22f).let { it * it }) *
                            smoothStep(-0.10f, -0.65f, cosA) * exp(-((v - 0.80f) / 0.07f).let { it * it })
                        val lobeW = lowerLobeW * (1f - 0.5f * antW)
                        val conchaBowl = smoothStep(0.80f, 0.94f, v)
                        var lat = if (v <= 0.48f) {
                            -0.004f + (standOff + 0.004f) * smoothStep(0.0f, 0.46f, v).pow(0.8f)
                        } else {
                            standOff * (1f - 0.12f * smoothStep(0.52f, 0.68f, v)) +
                                0.010f * helixRoll * helixMask -
                                0.24f * standOff * scaphaDip * scaphaMask.coerceIn(0f, 1f) +
                                0.10f * standOff * antihelixRidge * antihelixMask.coerceIn(0f, 1f)
                        }
                        if (v > 0.48f) {
                            val lobePad = standOff * (0.95f - 0.25f * smoothStep(0.50f, 0.90f, v))
                            lat += (lobePad - lat) * lobeW * (1f - smoothStep(0.86f, 0.97f, v))
                            lat += (0.004f - lat) * conchaBowl * (1f - 0.7f * lobeW)
                            lat -= 0.022f * smoothStep(0.95f, 1.0f, v)
                            lat += 0.030f * tragusMask + 0.016f * antitragusMask
                        }
                        val cellIdx = r * earCols + c
                        val surfX = if (computeSurfaceX) {
                            earHeadSurfaceX(lyLocal, lzLocal).also { earSurfaceXCache[cellIdx] = it }
                        } else {
                            earSurfaceXCache[cellIdx]
                        }
                        val lxLocal = side * (surfX - 0.002f + lat)

                        val pBase = cellIdx * 3
                        earLocal[pBase] = lxLocal; earLocal[pBase + 1] = lyLocal; earLocal[pBase + 2] = lzLocal

                        val earMucosa = (0.032f + 0.042f * helixRoll + 0.038f * lobeW + 0.028f * conchaBowl).coerceIn(0f, 0.14f)
                        val backCreaseAo = 1f - 0.18f * (1f - smoothStep(0.0f, 0.28f, v))
                        val scaphaAo = 1f - 0.18f * scaphaDip * scaphaMask.coerceIn(0f, 1f)
                        val conchaAo = 1f - 0.34f * conchaBowl * (1f - 0.7f * lobeW) - 0.22f * smoothStep(0.92f, 1.0f, v)
                        val earAo = (backCreaseAo * scaphaAo * conchaAo).coerceIn(0.32f, 1f)
                        val earPigment = (0.010f + 0.014f * conchaBowl).coerceIn(0f, 0.08f)

                        val wPt = BlossomUpperBodyBuilder.v84HeadLocalToWorld(lxLocal, lyLocal, lzLocal)
                        val dst = (baseVert + cellIdx) * stride
                        data[dst] = wPt[0]; data[dst + 1] = wPt[1]; data[dst + 2] = wPt[2]
                        data[dst + 6] = earMucosa; data[dst + 7] = 0.030f
                        data[dst + 8] = earAo; data[dst + 9] = earPigment
                    }
                }
            }
            earSurfaceXReady = true

            val signFlip = if (side > 0f) 1f else -1f
            for (r in 0 until earRows) {
                val rPrev = max(0, r - 1); val rNext = min(earRows - 1, r + 1)
                for (c in 0 until earCols) {
                    val cPrev = if (c == 0) earCols - 2 else c - 1
                    val cNext = if (c == earCols - 1) 1 else c + 1
                    val iL = (r * earCols + cPrev) * 3; val iR = (r * earCols + cNext) * 3
                    val iD = (rPrev * earCols + c) * 3; val iU = (rNext * earCols + c) * 3
                    val dcx = earLocal[iR] - earLocal[iL]; val dcy = earLocal[iR + 1] - earLocal[iL + 1]; val dcz = earLocal[iR + 2] - earLocal[iL + 2]
                    val drx = earLocal[iU] - earLocal[iD]; val dry = earLocal[iU + 1] - earLocal[iD + 1]; val drz = earLocal[iU + 2] - earLocal[iD + 2]
                    var nx = (dry * dcz - drz * dcy) * signFlip
                    var ny = (drz * dcx - drx * dcz) * signFlip
                    var nz = (drx * dcy - dry * dcx) * signFlip
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz)
                    if (nLen > 1e-5f) { nx /= nLen; ny /= nLen; nz /= nLen } else { nx = side; ny = 0f; nz = 0f }
                    val wN = BlossomUpperBodyBuilder.headNormalToWorld(nx, ny, nz)
                    val dst = (baseVert + r * earCols + c) * stride
                    data[dst + 3] = wN[0]; data[dst + 4] = wN[1]; data[dst + 5] = wN[2]
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // 5. SDF PRIMITIVES & SMOOTH BLEND OPERATORS
    // -------------------------------------------------------------------------
    private fun sdEllipsoid(px: Float, py: Float, pz: Float, rx: Float, ry: Float, rz: Float): Float {
        val k0 = sqrt((px / rx).let { it * it } + (py / ry).let { it * it } + (pz / rz).let { it * it })
        if (k0 < 1e-6f) return -min(rx, min(ry, rz))
        val k1 = sqrt((px / (rx * rx)).let { it * it } + (py / (ry * ry)).let { it * it } + (pz / (rz * rz)).let { it * it })
        return k0 * (k0 - 1f) / k1.coerceAtLeast(1e-6f)
    }

    private fun sdCapsule(
        px: Float, py: Float, pz: Float,
        ax0: Float, ay0: Float, az0: Float,
        ax1: Float, ay1: Float, az1: Float,
        r0: Float, r1: Float
    ): Float {
        val pax = px - ax0; val pay = py - ay0; val paz = pz - az0
        val bax = ax1 - ax0; val bay = ay1 - ay0; val baz = az1 - az0
        val ba2 = (bax * bax + bay * bay + baz * baz).coerceAtLeast(1e-6f)
        val h = ((pax * bax + pay * bay + paz * baz) / ba2).coerceIn(0f, 1f)
        val dx = pax - bax * h
        val dy = pay - bay * h
        val dz = paz - baz * h
        return sqrt(dx * dx + dy * dy + dz * dz) - (r0 + (r1 - r0) * h)
    }

    private fun smin(a: Float, b: Float, k: Float): Float {
        val h = max(k - abs(a - b), 0f) / k
        return min(a, b) - h * h * k * 0.25f
    }

    private fun smax(a: Float, b: Float, k: Float): Float = -smin(-a, -b, k)

    private fun bell(y: Float, center: Float, width: Float): Float {
        val t = (y - center) / width
        return exp(-t * t)
    }

    // Local sculpts share one normal pass. Newly inserted vertices always need normalization.
    private fun blendSculptNormals(t: ShortArray, data: FloatArray, baseCount: Int, weights: FloatArray) {
        fun sq(x: Float) = x * x
        val count = weights.size
        // Area-weighted normals meet the existing analytical normals at the boundary.
        val sum = FloatArray(count * 3)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        for (i in t.indices step 3) {
            val a = t[i].toInt() and 65535
            val b = t[i + 1].toInt() and 65535
            val c = t[i + 2].toInt() and 65535
            if (weights[a] + weights[b] + weights[c] == 0f) continue
            for (axis in 0..2) {
                val j = (axis + 1) % 3
                val k = (axis + 2) % 3
                val nj = data[a * stride + j]
                val nk = data[a * stride + k]
                val n = (data[b * stride + j] - nj) * (data[c * stride + k] - nk) -
                    (data[b * stride + k] - nk) * (data[c * stride + j] - nj)
                sum[3 * a + axis] += n
                sum[3 * b + axis] += n
                sum[3 * c + axis] += n
            }
        }
        for (i in 0 until count) {
            val w = weights[i]
            if (w == 0f && i < baseCount) continue
            val k = i * 3
            val dst = i * stride + 3
            val scale = w / sqrt(sq(sum[k]) + sq(sum[k + 1]) + sq(sum[k + 2])).coerceAtLeast(1e-12f)
            for (axis in 0..2) data[dst + axis] = data[dst + axis] * (1f - w) + sum[k + axis] * scale
            val len = sqrt(sq(data[dst]) + sq(data[dst + 1]) + sq(data[dst + 2])).coerceAtLeast(1e-8f)
            for (axis in 0..2) data[dst + axis] /= len
        }
    }

    internal fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun smoothBell(x: Float, low: Float, high: Float, feather: Float): Float {
        return smoothStep(low - feather, low + feather, x) * (1f - smoothStep(high - feather, high + feather, x))
    }
}
// AI Studio sync refresh 2026-12-22
