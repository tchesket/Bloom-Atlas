package com.example.ui.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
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

    // Exact stitch plane on the smooth mid-lower cervical column (strictly below jaw/submental floor
    // and strictly above clavicles/trapezius flare).
    internal const val NECK_STITCH_Y = 5.18f
    private const val BODY_NECK_CUT_Y = 5.162f

    // Subdivision depth: 516 base quads -> 2,064 -> 8,256 -> 33,024 quads (~33,121 head+neck verts).
    private const val SUBDIV_LEVELS = 3

    // Milestone 1 eye & mouth landmark coordinates locked to Blossom's live eye/lash/rim/shader frame
    // so Milestone 1 neutral facial structure evaluates cleanly with zero floating accessories.
    internal const val EYE_CENTER_X = 0.256f
    internal const val EYE_CENTER_Y = 0.038f
    internal const val EYE_CENTER_Z = 0.528f
    internal const val EYE_RADIUS = 0.136f
    internal const val EYE_HALF_W = BlossomUpperBodyBuilder.V83_EYE_HALF_W // 0.126f
    internal const val LIP_HALF_W = 0.158f
    internal const val LIP_PART_CENTER_Y = -0.414f

    // Anatomical topology vertex tags preserved through Catmull-Clark subdivision for Milestone 2/3 & tests.
    internal const val TAG_GENERAL = 0
    internal const val TAG_NECK_STITCH = 1
    internal const val TAG_EYE_LOOP = 2
    internal const val TAG_EYE_MARGIN = 3
    internal const val TAG_EYE_SOCKET = 4
    internal const val TAG_MOUTH_LOOP = 5
    internal const val TAG_LIP_FISSURE = 6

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
        val lipFissureIndices: IntArray
    )

    internal class BodyNeckStitchCache(
        val baseBodyIndices: ShortArray,
        val v84BodyIndices: ShortArray,
        val modifiedBodyVertIndices: IntArray,
        val baseBodyVertData: FloatArray,
        val v84BodyVertData: FloatArray,
        val orderedLoopVerts: IntArray,
        val orderedLoopAngles: FloatArray,
        val orderedLoopPosNormMat: FloatArray // 10 floats per ordered boundary vertex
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
    private fun evalOpenCervicalColumnSdf(wx: Float, wy: Float, wz: Float): Float {
        val ax = abs(wx)
        val tRaw = (wy - 4.84f) / 0.94f
        val tClamp = tRaw.coerceIn(0f, 1f)
        val neckWaist = -0.022f * sin(tClamp * PI.toFloat())
        val neckLordosisZ = 0.018f * sin(tClamp * PI.toFloat())

        // Continue the cervical axis smoothly upward into the skull base (y = 6.26)
        val zTopExt = Z_NECK_BASE + (Z_NECK_TOP - Z_NECK_BASE) * ((6.26f - 4.84f) / 0.94f)
        val rAtY = if (wy <= 5.78f) {
            0.355f + (0.335f - 0.355f) * tClamp
        } else {
            0.335f - 0.032f * smoothStep(5.78f, 6.26f, wy)
        }
        val zCenterAtY = Z_NECK_BASE + (zTopExt - Z_NECK_BASE) * ((wy.coerceIn(4.84f, 6.26f) - 4.84f) / (6.26f - 4.84f)) + neckLordosisZ
        val dyCap = max(4.84f - wy, wy - 6.26f)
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
     * Proportions and contours calibrated directly to the 4-panel reference render:
     *  - Soft feminine heart-to-oval frontal silhouette (delicate cheekbone taper -> graceful rounded jaw -> petite chin)
     *  - Smooth convex forehead -> soft nasion -> straight/gently-concave delicate nose -> softly projecting lips -> recessed rounded chin
     *  - Continuous 3D cheek wrapping around maxilla & zygoma (no planar mask slab)
     *  - Integrated 3D orbital sockets & soft eyeball-conforming eyelid blend (no hard Z-clamp)
     */
    internal fun evalHeadLocalSdf(lx: Float, ly: Float, lz: Float): Float {
        val ax = abs(lx)

        // ---------------------------------------------------------------------
        // LAYER 1: 3D CRANIOFACIAL SKELETAL FOUNDATION
        // ---------------------------------------------------------------------
        // 1A. Neurocranium (oval cranial vault fitting existing hair cap cleanly)
        val dCranium = sdEllipsoid(
            px = ax,
            py = ly - 0.170f,
            pz = lz + 0.055f,
            rx = 0.602f,
            ry = 0.755f,
            rz = 0.728f
        )

        // 1B. Frontal dome / smooth gently convex forehead
        val dFrontal = sdEllipsoid(
            px = ax,
            py = ly - 0.305f,
            pz = lz - 0.135f,
            rx = 0.535f,
            ry = 0.455f,
            rz = 0.562f
        )

        var dSkull = smin(dCranium, dFrontal, 0.135f)

        // Subtle temple plane narrowing just lateral to the outer brow/forehead (refined feminine upper face)
        if (ly in -0.04f..0.46f && ax > 0.36f && lz > -0.15f) {
            val templeMask = exp(-(((ly - 0.20f) / 0.19f).let { it * it } + ((lz - 0.22f) / 0.26f).let { it * it })) *
                smoothStep(0.38f, 0.58f, ax)
            dSkull += 0.022f * templeMask
        }

        // 1C. Bilateral Zygomatic Arch & Malar Prominence (true 3D curved cheekbone wrapping into 3/4 view)
        val dZygoma = sdCapsule(
            px = ax, py = ly, pz = lz,
            ax0 = 0.300f, ay0 = -0.112f, az0 = 0.452f,
            ax1 = 0.470f, ay1 = -0.058f, az1 = 0.065f,
            r0 = 0.190f, r1 = 0.145f
        )

        // 1D. Maxilla & Cylindrical Dental Arch (midface & mouth sit on a true rounded 3D cylinder!)
        val dMaxilla = sdEllipsoid(
            px = ax,
            py = ly + 0.335f,
            pz = lz - 0.255f,
            rx = 0.338f,
            ry = 0.245f,
            rz = 0.472f
        )

        // 1E. True 3D Tapered Feminine Mandible Arch + Delicate Rounded Chin Symphysis
        // Sweeps smoothly from sub-auricular ramus -> soft rounded gonial curve -> slender mandibular body -> petite chin
        val dRamus = sdCapsule(
            px = ax, py = ly, pz = lz,
            ax0 = 0.440f, ay0 = -0.220f, az0 = -0.020f,
            ax1 = 0.402f, ay1 = -0.435f, az1 = 0.105f,
            r0 = 0.125f, r1 = 0.118f
        )
        val dMandibleBody = sdCapsule(
            px = ax, py = ly, pz = lz,
            ax0 = 0.402f, ay0 = -0.435f, az0 = 0.105f,
            ax1 = 0.222f, ay1 = -0.588f, az1 = 0.410f,
            r0 = 0.118f, r1 = 0.112f
        )
        val dChinArm = sdCapsule(
            px = ax, py = ly, pz = lz,
            ax0 = 0.222f, ay0 = -0.588f, az0 = 0.410f,
            ax1 = 0.000f, ay1 = -0.625f, az1 = 0.585f,
            r0 = 0.112f, r1 = 0.108f
        )
        val dChinDome = sdEllipsoid(
            px = ax,
            py = ly + 0.618f,
            pz = lz - 0.568f,
            rx = 0.168f,
            ry = 0.108f,
            rz = 0.146f
        )

        var dMandible = smin(dRamus, dMandibleBody, 0.085f)
        dMandible = smin(dMandible, dChinArm, 0.085f)
        dMandible = smin(dMandible, dChinDome, 0.075f)

        // Submental floor wedge connecting left/right mandibular bodies cleanly under the tongue/floor of mouth
        val dSubmentalCore = sdEllipsoid(
            px = ax,
            py = ly + 0.555f,
            pz = lz - 0.245f,
            rx = 0.345f,
            ry = 0.145f,
            rz = 0.335f
        )
        dMandible = smin(dMandible, dSubmentalCore, 0.085f)

        // Unite skeletal foundation with generous smooth soft-tissue cheek/buccal cohesion
        var dHead = smin(dSkull, dZygoma, 0.155f)
        dHead = smin(dHead, dMaxilla, 0.150f)
        dHead = smin(dHead, dMandible, 0.135f)

        // Soft youthful cheek cushion (malar apple sweeping gracefully down toward mouth corner)
        if (lz > 0.18f && ly in -0.50f..0.05f && ax in 0.14f..0.58f) {
            val dCheekPad = sdEllipsoid(
                px = ax - 0.295f,
                py = ly + 0.185f,
                pz = lz - 0.445f,
                rx = 0.185f,
                ry = 0.175f,
                rz = 0.148f
            )
            dHead = smin(dHead, dCheekPad, 0.125f)
        }

        // Gentle sub-malar cheek refinement (prevents puffy lower cheeks while keeping soft feminine fullness)
        if (lz > 0.08f && ly in -0.58f..-0.18f && ax in 0.24f..0.54f) {
            val subMalar = exp(-(((ax - 0.375f) / 0.115f).let { it * it } + ((ly + 0.365f) / 0.125f).let { it * it })) *
                smoothStep(0.10f, 0.40f, lz)
            dHead += 0.011f * subMalar
        }

        // Clean taut submental trim strictly underneath the jawline so profile & low-angle stay crisp (never saggy!)
        if (ly < -0.60f && lz > 0.02f) {
            val chinCurveY = -0.728f + 0.085f * smoothStep(0.14f, 0.44f, ax) + 0.058f * smoothStep(0.56f, 0.08f, lz)
            val subTrimPlane = chinCurveY - ly
            val subTrimZone = smoothStep(-0.02f, 0.24f, lz)
            if (subTrimZone > 0.001f) {
                dHead = smax(dHead, subTrimPlane - 0.025f * (1f - subTrimZone), 0.052f)
            }
        }

        // ---------------------------------------------------------------------
        // LAYER 2: INTEGRATED 3D ORBITAL CAVITIES & SMOOTH EYEBALL-CONFORMING LIDS
        // ---------------------------------------------------------------------
        if (lz > 0.28f && ly in -0.14f..0.28f && ax in 0.04f..0.50f) {
            // 2A. Soft supraorbital brow fullness (follows Blossom's brow arch cleanly)
            val browArchY = 0.158f + 0.030f * exp(-((ax - 0.305f) / 0.104f).let { it * it }) -
                0.034f * smoothStep(0.335f, 0.465f, ax)
            val browRidge = exp(-((ly - browArchY) / 0.046f).let { it * it }) *
                smoothStep(0.06f, 0.15f, ax) * (1f - smoothStep(0.39f, 0.49f, ax)) *
                smoothStep(0.42f, 0.62f, lz)
            dHead -= 0.014f * browRidge

            // 2B. Anatomically continuous 3D orbital socket bowl (medial canthus -> upper sulcus -> lower rim)
            val dOrbitBowl = sdEllipsoid(
                px = ax - 0.248f,
                py = ly - 0.046f,
                pz = lz - 0.655f,
                rx = 0.172f,
                ry = 0.095f,
                rz = 0.125f
            )
            // Softly carve the orbital concavity into the skull (smooth subtraction = smax(dHead, -dOrbitBowl, k))
            dHead = smax(dHead, -(dOrbitBowl + 0.010f), 0.068f)

            // Extra gentle medial-orbital hollow (nasion-to-inner-canthus transition)
            val dMedialHollow = sdEllipsoid(
                px = ax - 0.118f,
                py = ly - 0.052f,
                pz = lz - 0.695f,
                rx = 0.062f,
                ry = 0.062f,
                rz = 0.078f
            )
            dHead = smax(dHead, -(dMedialHollow + 0.008f), 0.048f)

            // 2C. Smooth 3D eyeball-conforming tarsal eyelid hood (replaces v83's discontinuous safeRE Z-clamp!)
            val eyeU = ((ax - EYE_CENTER_X) / EYE_HALF_W).coerceIn(-1.45f, 1.45f)
            val clampedU = eyeU.coerceIn(-1f, 1f)
            val upperLidY = BlossomUpperBodyBuilder.evaluateUpperLidY(clampedU, betaV83AnatomicalFaceSculpt = true)
            val lowerLidY = BlossomUpperBodyBuilder.evaluateLowerLidY(clampedU, betaV83AnatomicalFaceSculpt = true)

            val dxE = ax - EYE_CENTER_X
            val dyE = ly - EYE_CENTER_Y
            val dzE = lz - EYE_CENTER_Z
            val distEye = sqrt(dxE * dxE + dyE * dyE + dzE * dzE)

            // Smooth eyelid tissue shell wrapping organically over the eyeball curvature (r = 0.1468)
            val dLidShell = distEye - (EYE_RADIUS + 0.0108f)
            val lidEnv = exp(-((dxE / 0.165f).let { it * it } + ((dyE - 0.006f) / 0.092f).let { it * it })) *
                smoothStep(0.44f, 0.58f, lz)
            if (lidEnv > 0.005f) {
                val dLidWrapped = smin(dHead, dLidShell, 0.032f)
                dHead = dHead * (1f - lidEnv) + dLidWrapped * lidEnv
            }

            // Soft natural upper-eyelid supratarsal crease fold (delicate indentation above upper lid)
            val creaseY = upperLidY + 0.031f
            val creaseEnv = exp(-((ly - creaseY) / 0.0145f).let { it * it }) *
                smoothStep(1.04f, 0.56f, abs(eyeU)) * smoothStep(0.50f, 0.62f, lz)
            dHead += 0.0058f * creaseEnv

            // Delicate lower-eyelid roll (pretarsal fullness) blending smoothly into malar cheek
            val lowerRollY = lowerLidY - 0.018f
            val lowerRollEnv = exp(-((ly - lowerRollY) / 0.017f).let { it * it }) *
                smoothStep(1.02f, 0.45f, abs(eyeU)) * smoothStep(0.50f, 0.62f, lz)
            dHead -= 0.0040f * lowerRollEnv

            // 2D. Smooth almond palpebral fissure aperture (C-infinity recess behind eyeball surface, zero steep cliff!)
            val horizAp = smoothStep(1.04f, 0.78f, abs(eyeU))
            val insideUpper = smoothStep(upperLidY + 0.014f, upperLidY - 0.012f, ly)
            val insideLower = smoothStep(lowerLidY - 0.012f, lowerLidY + 0.012f, ly)
            val insideAp = horizAp * insideUpper * insideLower * smoothStep(0.50f, 0.60f, lz)
            if (insideAp > 0.001f) {
                dHead += 0.024f * insideAp
            }
        }

        // ---------------------------------------------------------------------
        // LAYER 3: SCULPTED 3D FEMININE NOSE (ZERO STEPPED BRIDGE!)
        // ---------------------------------------------------------------------
        if (lz > 0.35f && ly in -0.32f..0.14f && ax < 0.22f) {
            // Subtle nasion dip at root of nose (continuous curve from forehead into dorsum)
            val nasionDip = exp(-((ax / 0.068f).let { it * it } + ((ly - 0.062f) / 0.044f).let { it * it })) *
                smoothStep(0.52f, 0.68f, lz)
            dHead += 0.011f * nasionDip

            // Continuous straight-to-subtly-concave nasal dorsum capsule (nasion -> supratip)
            // Subtle gentle curve along y gives the exact delicate feminine profile from bottom-left reference!
            val bridgeT = ((0.055f - ly) / 0.238f).coerceIn(0f, 1f)
            val gentleBridgeSway = -0.0080f * sin(bridgeT * PI.toFloat())
            val dDorsum = sdCapsule(
                px = ax, py = ly, pz = lz - gentleBridgeSway,
                ax0 = 0.0f, ay0 = 0.048f, az0 = 0.652f,
                ax1 = 0.0f, ay1 = -0.184f, az1 = 0.812f,
                r0 = 0.044f, r1 = 0.040f
            )

            // Solid triangular nasal pyramid root connecting dorsum seamlessly back into maxilla (zero hollow pocket)
            val dNoseBase = sdCapsule(
                px = ax * 0.82f, py = ly, pz = lz,
                ax0 = 0.0f, ay0 = 0.015f, az0 = 0.565f,
                ax1 = 0.0f, ay1 = -0.212f, az1 = 0.725f,
                r0 = 0.092f, r1 = 0.084f
            )

            // Refined, gently upturned feminine nasal tip
            val dNoseTip = sdEllipsoid(
                px = ax,
                py = ly + 0.194f,
                pz = lz - 0.826f,
                rx = 0.046f,
                ry = 0.042f,
                rz = 0.046f
            )

            // Delicate columella curving cleanly back into subnasale (~102 deg nasolabial angle)
            val dColumella = sdCapsule(
                px = ax, py = ly, pz = lz,
                ax0 = 0.0f, ay0 = -0.208f, az0 = 0.818f,
                ax1 = 0.0f, ay1 = -0.260f, az1 = 0.714f,
                r0 = 0.025f, r1 = 0.023f
            )

            // Soft bilateral alar wings (nasal lobules)
            val dAla = sdEllipsoid(
                px = ax - 0.068f,
                py = ly + 0.224f,
                pz = lz - 0.750f,
                rx = 0.044f,
                ry = 0.036f,
                rz = 0.042f
            )

            var dNose = smin(dDorsum, dNoseBase, 0.045f)
            dNose = smin(dNose, dNoseTip, 0.036f)
            dNose = smin(dNose, dColumella, 0.024f)
            dNose = smin(dNose, dAla, 0.028f)

            // Union entire 3D nasal assembly smoothly onto facial skeleton
            dHead = smin(dHead, dNose, 0.046f)

            // Subtle alar-cheek crease framing the outer nasal wing cleanly
            val alarCrease = exp(-(((ax - 0.114f) / 0.016f).let { it * it } + ((ly + 0.222f) / 0.034f).let { it * it })) *
                smoothStep(0.64f, 0.74f, lz)
            dHead += 0.0065f * alarCrease

            // True 3D carved oblique teardrop nostril cavities tucked neatly under the alar rims
            val dNostril = sdCapsule(
                px = ax, py = ly, pz = lz,
                ax0 = 0.042f, ay0 = -0.242f, az0 = 0.756f,
                ax1 = 0.024f, ay1 = -0.212f, az1 = 0.788f,
                r0 = 0.0145f, r1 = 0.0115f
            )
            dHead = smax(dHead, -dNostril, 0.0085f)
        }

        // ---------------------------------------------------------------------
        // LAYER 4: PHILTRUM, ROLLED 3D LIPS & MENTOLABIAL SULCUS
        // ---------------------------------------------------------------------
        if (lz > 0.36f && ly in -0.64f..-0.25f && ax < 0.28f) {
            // Subtle concave philtrum dimple flanked by delicate philtral columns
            val philtrumDimple = exp(-((ax / 0.024f).let { it * it } + ((ly + 0.312f) / 0.046f).let { it * it })) *
                smoothStep(0.64f, 0.74f, lz)
            val philtrumRidge = exp(-(((ax - 0.036f) / 0.017f).let { it * it } + ((ly + 0.320f) / 0.044f).let { it * it })) *
                smoothStep(0.64f, 0.74f, lz)
            dHead += 0.0075f * philtrumDimple - 0.0038f * philtrumRidge

            val lipU = (ax / LIP_HALF_W).coerceIn(0f, 1.45f)
            val lipSpan = (1f - (lipU * lipU).coerceAtMost(1f)).let { s -> sqrt(s) }
            val lipPartY = LIP_PART_CENTER_Y + 0.0115f * lipU * lipU
            // Lip Z curves cleanly backward along the cylindrical dental arch toward the mouth corners!
            val lipArchZ = 0.728f - 0.094f * lipU * lipU

            // Upper lip rolled pillow with subtle Cupid's bow arch & central tubercle (orthognathic lead!)
            val cupidPeak = 0.0125f * exp(-(((ax - 0.044f) / 0.036f).let { it * it })) -
                0.0055f * exp(-((ax / 0.026f).let { it * it }))
            val uLipCenterY = lipPartY + (0.022f + 0.010f * lipSpan) + cupidPeak * 0.45f
            val uLipRadY = 0.020f + 0.017f * lipSpan
            val uLipRadZ = 0.018f + 0.017f * lipSpan
            val uLipZCenter = lipArchZ + 0.014f * lipSpan + 0.007f * exp(-((ax / 0.040f).let { it * it }))
            val dyUL = (ly - uLipCenterY) / uLipRadY
            val dzUL = (lz - uLipZCenter) / uLipRadZ
            val dUpperLip = (sqrt(dyUL * dyUL + dzUL * dzUL) - 1f) * min(uLipRadY, uLipRadZ) +
                max(0f, ax - (LIP_HALF_W - 0.008f)) * 0.90f

            // Lower lip plush balanced pillow (gently recessed ~0.016 behind upper lip in profile!)
            val lLipCenterY = lipPartY - (0.025f + 0.014f * lipSpan)
            val lLipRadY = 0.020f + 0.021f * lipSpan
            val lLipRadZ = 0.016f + 0.017f * lipSpan
            val lLipZCenter = lipArchZ - 0.007f + 0.007f * lipSpan
            val dyLL = (ly - lLipCenterY) / lLipRadY
            val dzLL = (lz - lLipZCenter) / lLipRadZ
            val dLowerLip = (sqrt(dyLL * dyLL + dzLL * dzLL) - 1f) * min(lLipRadY, lLipRadZ) +
                max(0f, ax - (LIP_HALF_W - 0.012f)) * 0.90f

            val dLips = smin(dUpperLip, dLowerLip, 0.032f)
            dHead = smin(dHead, dLips, 0.036f)

            // Crisp, smooth horizontal oral parting crease + subtle modiolus corner dimples (zero overhang!)
            val lipLineCrease = exp(-((ly - lipPartY) / 0.0185f).let { it * it }) *
                smoothStep(1.06f, 0.72f, lipU) * smoothStep(0.56f, 0.72f, lz)
            val cornerDimple = exp(-(((ax - (LIP_HALF_W + 0.006f)) / 0.028f).let { it * it } + ((ly - lipPartY) / 0.026f).let { it * it })) *
                smoothStep(0.54f, 0.68f, lz)
            dHead += 0.0042f * lipLineCrease + 0.0046f * cornerDimple

            // Soft natural mentolabial sulcus between lower lip and petite rounded chin dome
            val mentolabial = exp(-((ax / 0.135f).let { it * it } + ((ly + 0.525f) / 0.038f).let { it * it })) *
                smoothStep(0.58f, 0.72f, lz)
            dHead += 0.0105f * mentolabial
        }

        // Subtle preauricular ear seat recess so the sculpted 3D bilateral ears hug cleanly
        if (ax > 0.50f && ly in -0.26f..0.14f && lz in -0.28f..0.12f) {
            val earSeat = exp(-(((ly + 0.055f) / 0.15f).let { it * it } + ((lz + 0.085f) / 0.14f).let { it * it })) *
                smoothStep(0.50f, 0.60f, ax)
            dHead -= 0.006f * earSeat
        }

        return dHead
    }

    /**
     * Evaluates the unified world-space Craniofacial + Cervical Signed Distance Field.
     *  - Below `wy = 5.26f`: equals [BlossomSdfBodyBuilder.evaluateBodySdf] identically!
     *  - `wy in 5.26..5.56f`: transitions smoothly from full body SDF to open-top cervical column
     *    (identical geometry on the neck!).
     *  - Above `wy = 5.38f`: smooth-unions the 3D craniofacial SDF directly with the continuous
     *    cervical column via an anatomically modulated cervicomental blend radius `k`.
     */
    internal fun evalUnifiedWorldSdf(wx: Float, wy: Float, wz: Float): Float {
        // Exact body SDF on the lower/mid neck stitch zone
        val tOpen = smoothStep(5.26f, 5.56f, wy)
        val dCervical = if (tOpen <= 0.0001f) {
            BlossomSdfBodyBuilder.evaluateBodySdf(wx, wy, wz)
        } else if (tOpen >= 0.9999f) {
            evalOpenCervicalColumnSdf(wx, wy, wz)
        } else {
            val dBody = BlossomSdfBodyBuilder.evaluateBodySdf(wx, wy, wz)
            val dOpen = evalOpenCervicalColumnSdf(wx, wy, wz)
            dBody * (1f - tOpen) + dOpen * tOpen
        }

        // Strictly below head/chin influence: exact body SDF (zero distortion on lower neck stitch!)
        if (wy < 5.30f) return dCervical

        val local = BlossomUpperBodyBuilder.headWorldToLocal(wx, wy, wz)
        val lx = local[0]
        val ly = local[1]
        val lz = local[2]
        // Scale head-local SDF into world units (HEAD_SCALE = 1.14f) so smin blend radii are metric-consistent!
        val dHeadWorld = evalHeadLocalSdf(lx, ly, lz) * BlossomUpperBodyBuilder.HEAD_SCALE

        // Anatomically graded cervicomental / nuchal smooth-union radius:
        // - Crisp, clean ~112 deg anterior cervicomental curve under the chin (k ~ 0.082)
        // - Smooth lateral jaw-to-SCM neck curve (k ~ 0.118)
        // - Generous smooth posterior occipital-to-nuchal transition (k ~ 0.165)
        val frontW = smoothStep(-0.18f, 0.25f, lz)
        val sideW = smoothStep(0.18f, 0.44f, abs(lx)) * (1f - 0.45f * frontW)
        val kCervico = (0.165f * (1f - frontW) + 0.082f * frontW + 0.028f * sideW).coerceIn(0.075f, 0.175f)

        val dUnion = smin(dHeadWorld, dCervical, kCervico)
        // Smoothly fade in head contribution over wy = 5.30..5.40 so wy <= 5.30 is 100% pure body SDF
        val headInfluence = smoothStep(5.30f, 5.40f, wy)
        return dCervical * (1f - headInfluence) + dUnion * headInfluence
    }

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
        val neckT: FloatArray, // 0f at stitch ring r=0 -> 1f at upper jaw/face (for smooth cervical skinning)
        val quads: IntArray    // 4 vertex indices per quad in strict outward CCW order
    ) {
        val vertCount: Int get() = vx.size
        val quadCount: Int get() = quads.size / 4
    }

    private fun buildAnatomicalBaseCage(): QuadMesh {
        // Non-uniform front-focused monotonic azimuths around circumference (c = 0 back, c = 12 front midline)
        // Strictly symmetric across x = 0: phi[12 - k] == -phi[12 + k]
        val halfDeg = floatArrayOf(
            0.0f,   // c=12: front midline (x = 0)
            8.5f,   // c=13 / c=11: nasal sidewall / medial eye cutout border (~lx = 0.087)
            25.5f,  // c=14 / c=10: mouth cutout outer corner (~lx = 0.205) / inner-mid eye
            38.0f,  // c=15 / c=9: outer-mid eye / cheek apple
            51.0f,  // c=16 / c=8: lateral eye cutout border (~lx = 0.455)
            66.0f,  // c=17 / c=7: lateral zygoma / temple / jaw angle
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

        val vListX = ArrayList<Float>(1024)
        val vListY = ArrayList<Float>(1024)
        val vListZ = ArrayList<Float>(1024)
        val vTags = ArrayList<Int>(1024)
        val vNeckT = ArrayList<Float>(1024)

        fun addVert(wx: Float, wy: Float, wz: Float, tag: Int, nT: Float): Int {
            val id = vListX.size
            vListX.add(wx)
            vListY.add(wy)
            vListZ.add(wz)
            vTags.add(tag)
            vNeckT.add(nT)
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
            -1.08f, -0.98f, -0.88f, -0.78f, -0.68f, // r=0..4 (computed directly in world neck coords below!)
            -0.635f, // r=5: chin apex / mandibular border
            -0.535f, // r=6: mentolabial / lower mouth cutout border
            -0.414f, // r=7: lip parting centerline
            -0.295f, // r=8: philtrum / upper mouth cutout border
            -0.185f, // r=9: nasal tip / malar cheek
            -0.062f, // r=10: lower orbital rim / bottom of eye cutout
            0.038f,  // r=11: eye centerline
            0.148f,  // r=12: supraorbital / top of eye cutout
            0.275f,  // r=13: lower forehead / above brow
            0.420f,  // r=14: mid forehead
            0.562f,  // r=15: upper forehead / hairline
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
            return 0.585f * (1f - 0.28f * lowerT) * sqrt((1f - 0.62f * upperT * upperT).coerceAtLeast(0.25f))
        }
        fun evalBaseShellRz(ly: Float): Float {
            val lowerT = smoothStep(0.05f, -0.68f, ly)
            val upperT = smoothStep(0.28f, 0.72f, ly)
            return 0.715f * (1f - 0.14f * lowerT) * sqrt((1f - 0.56f * upperT * upperT).coerceAtLeast(0.28f))
        }
        fun evalBaseFrontShellZ(lx: Float, ly: Float, cosP: Float): Float {
            val rz = evalBaseShellRz(ly)
            val noseHint = exp(-((lx / 0.145f).let { it * it } + ((ly + 0.180f) / 0.155f).let { it * it })) *
                smoothStep(0.45f, 0.90f, cosP)
            val lipHint = exp(-((lx / 0.180f).let { it * it } + ((ly + 0.414f) / 0.092f).let { it * it })) *
                smoothStep(0.55f, 0.90f, cosP)
            return cosP * rz - 0.02f + 0.20f * noseHint + 0.105f * lipHint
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
                    // Place continuous neck rings strictly monotonically below r=5 (front ~5.64, back ~5.76)
                    val tRow = r.toFloat() / 4f
                    val backLift = 0.08f * smoothStep(0.15f, -0.85f, cosP) * tRow
                    val wy = NECK_STITCH_Y + (5.52f - NECK_STITCH_Y) * tRow + backLift
                    val zAxis = neckAxisZAt(wy)
                    // Subtle forward flare at r=4 toward the submental / chin arch
                    val subFlare = if (r == 4) 0.10f * smoothStep(0.15f, 0.95f, cosP) else 0f
                    val radX = 0.34f + (if (r == 4) 0.05f else 0f)
                    val radZ = 0.34f + subFlare
                    val wx = sinP * radX
                    val wz = zAxis + cosP * radZ
                    val tag = if (r == 0) TAG_NECK_STITCH else TAG_GENERAL
                    val nT = (r.toFloat() / 4.5f).coerceIn(0f, 1f)
                    cylIds[r][c] = addVert(wx, wy, wz, tag, nT)
                } else {
                    // Place craniofacial rings cleanly around the unified convex oval skull + nose/lip envelope
                    val ly = localRowY[r]
                    val rx = evalBaseShellRx(ly)
                    val lx = sinP * rx
                    val lz = evalBaseFrontShellZ(lx, ly, cosP)
                    val wPt = BlossomUpperBodyBuilder.headLocalToWorld(lx, ly, lz)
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
                val wPt = BlossomUpperBodyBuilder.headLocalToWorld(lx, ly, lz)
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
            ringTags: IntArray, // length 3: outer -> mid -> inner margin
            capTag: Int,
            evalRingLocalPos: (ringIdx: Int, pIdx: Int, perimeterLen: Int) -> FloatArray,
            evalInteriorLocalPos: (ix: Int, iy: Int) -> FloatArray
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
            for (ring in 0 until 3) {
                val curRing = IntArray(perimeterLen)
                for (i in 0 until perimeterLen) {
                    val lp = evalRingLocalPos(ring, i, perimeterLen)
                    val wPt = BlossomUpperBodyBuilder.headLocalToWorld(lp[0], lp[1], lp[2])
                    curRing[i] = addVert(wPt[0], wPt[1], wPt[2], ringTags[ring], 1f)
                }
                for (i in 0 until perimeterLen) {
                    val iNext = (i + 1) % perimeterLen
                    // CCW outward: prev[i] -> prev[iNext] -> cur[iNext] -> cur[i]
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
                    val wPt = BlossomUpperBodyBuilder.headLocalToWorld(lp[0], lp[1], lp[2])
                    capGrid[ix][iy] = addVert(wPt[0], wPt[1], wPt[2], capTag, 1f)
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
            val ringScales = floatArrayOf(1.18f, 1.07f, 0.98f)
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
                        0 -> Triple(-0.74f, false, false)
                        1 -> Triple(-0.26f, false, false)
                        2 -> Triple(0.26f, false, false)
                        3 -> Triple(0.74f, false, false)
                        4 -> Triple(1.00f, false, true)
                        5 -> Triple(0.74f, true, false)
                        6 -> Triple(0.26f, true, false)
                        7 -> Triple(-0.26f, true, false)
                        8 -> Triple(-0.74f, true, false)
                        else -> Triple(-1.00f, true, true) // pIdx == 9
                    }
                    // For left eye (side < 0), +X is medial (-1), -X is lateral (+1)
                    val eyeU = if (side > 0f) uRaw else -uRaw
                    val sc = ringScales[ring]
                    val lx = side * (EYE_CENTER_X + eyeU * EYE_HALF_W * sc)
                    val uY = BlossomUpperBodyBuilder.evaluateUpperLidY(eyeU, betaV83AnatomicalFaceSculpt = true)
                    val lY = BlossomUpperBodyBuilder.evaluateLowerLidY(eyeU, betaV83AnatomicalFaceSculpt = true)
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
                    val lx = side * (EYE_CENTER_X + eyeU * EYE_HALF_W * 0.60f)
                    val uY = BlossomUpperBodyBuilder.evaluateUpperLidY(eyeU, betaV83AnatomicalFaceSculpt = true)
                    val lY = BlossomUpperBodyBuilder.evaluateLowerLidY(eyeU, betaV83AnatomicalFaceSculpt = true)
                    val ly = 0.5f * (uY + lY)
                    val lz = evalBaseFeatureZ(lx, ly)
                    floatArrayOf(lx, ly, lz)
                }
            )
        }
        insertEyeLoops(side = -1f, c0 = 8)
        insertEyeLoops(side = +1f, c0 = 13)

        // 3B. Concentric Symmetric Mouth / Orbicularis Oris Loops (4x2 block -> P=12 vertices per ring)
        // Strictly nested inside mouth cutout [c=10..14, r=6..8] and lying smoothly on evalBaseFeatureZ -> zero cliff!
        val mouthRingX = floatArrayOf(1.06f, 0.96f, 0.86f)
        val mouthRingY = floatArrayOf(0.064f, 0.038f, 0.014f)
        insertConcentricFeatureLoops(
            c0 = 10,
            r0 = 6,
            w = 4,
            h = 2,
            ringTags = intArrayOf(TAG_MOUTH_LOOP, TAG_MOUTH_LOOP, TAG_LIP_FISSURE),
            capTag = TAG_LIP_FISSURE,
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
                val partY = LIP_PART_CENTER_Y + 0.0115f * lipU * lipU
                val span = sqrt((1f - lipU * lipU).coerceAtLeast(0f))
                val dy = mouthRingY[ring] * (0.35f + 0.65f * span)
                val ly = when {
                    isCorner -> partY
                    isUpper -> partY + dy
                    else -> partY - dy * 1.12f
                }
                val lz = evalBaseFeatureZ(lx, ly)
                floatArrayOf(lx, ly, lz)
            },
            evalInteriorLocalPos = { ix, _ ->
                // ix = 1, 2, 3 -> uX = -0.42, 0.0, +0.42 right along the lip parting crease
                val uX = (ix - 2) * 0.42f
                val lx = uX * LIP_HALF_W * 0.80f
                val lipU = abs(uX)
                val ly = LIP_PART_CENTER_Y + 0.0115f * lipU * lipU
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
        val fTag = IntArray(qCount)

        for (q in 0 until qCount) {
            val b = q * 4
            val v0 = quads[b]; val v1 = quads[b + 1]; val v2 = quads[b + 2]; val v3 = quads[b + 3]
            fx[q] = 0.25f * (src.vx[v0] + src.vx[v1] + src.vx[v2] + src.vx[v3])
            fy[q] = 0.25f * (src.vy[v0] + src.vy[v1] + src.vy[v2] + src.vy[v3])
            fz[q] = 0.25f * (src.vz[v0] + src.vz[v1] + src.vz[v2] + src.vz[v3])
            fNeckT[q] = 0.25f * (src.neckT[v0] + src.neckT[v1] + src.neckT[v2] + src.neckT[v3])
            val t0 = src.tags[v0]; val t1 = src.tags[v1]; val t2 = src.tags[v2]; val t3 = src.tags[v3]
            fTag[q] = when {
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

        // Copy face points
        for (q in 0 until qCount) {
            val dst = vCount + q
            outX[dst] = fx[q]; outY[dst] = fy[q]; outZ[dst] = fz[q]
            outTags[dst] = fTag[q]
            outNeckT[dst] = fNeckT[q]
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

        return QuadMesh(outX, outY, outZ, outTags, outNeckT, outQuads)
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
            val verts = intArrayOf(i0, i1, i2, i3)
            for (v in verts) {
                val o = v * 3
                out[o] += nx; out[o + 1] += ny; out[o + 2] += nz
            }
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
        for (i in 0 until n) {
            if (mesh.neckT[i] < 0.38f) continue
            val lp = BlossomUpperBodyBuilder.headWorldToLocal(mesh.vx[i], mesh.vy[i], mesh.vz[i])
            val anchorY = lp[1].coerceIn(-0.42f, 0.18f)
            val wAnchor = BlossomUpperBodyBuilder.headLocalToWorld(0f, anchorY, 0.02f)
            var rx = mesh.vx[i] - wAnchor[0]
            var ry = mesh.vy[i] - wAnchor[1]
            var rz = mesh.vz[i] - wAnchor[2]
            val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-5f)
            rx /= rLen; ry /= rLen; rz /= rLen
            val o = i * 3
            val bx = rays[o] * 0.50f + rx * 0.50f
            val by = rays[o + 1] * 0.50f + ry * 0.50f
            val bz = rays[o + 2] * 0.50f + rz * 0.50f
            val bLen = sqrt(bx * bx + by * by + bz * bz).coerceAtLeast(1e-5f)
            rays[o] = bx / bLen; rays[o + 1] = by / bLen; rays[o + 2] = bz / bLen
        }
        val tmp = FloatArray(n * 3)
        val deg = IntArray(n)
        val quads = mesh.quads
        val qCount = mesh.quadCount
        repeat(3) {
            tmp.fill(0f); deg.fill(0)
            for (q in 0 until qCount) {
                val b = q * 4
                val v0 = quads[b]; val v1 = quads[b + 1]; val v2 = quads[b + 2]; val v3 = quads[b + 3]
                val pairs = intArrayOf(v0, v1, v1, v2, v2, v3, v3, v0)
                for (p in 0 until 8 step 2) {
                    val a = pairs[p]; val c = pairs[p + 1]
                    val ao = a * 3; val co = c * 3
                    tmp[ao] += rays[co]; tmp[ao + 1] += rays[co + 1]; tmp[ao + 2] += rays[co + 2]; deg[a]++
                    tmp[co] += rays[ao]; tmp[co + 1] += rays[ao + 1]; tmp[co + 2] += rays[ao + 2]; deg[c]++
                }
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
     * non-crossing outward ray field:
     *  - Lower cervical rings (`neckT < 0.38f`) trace horizontally/radially inward from outside the
     *    neck envelope at fixed `wy`, guaranteeing strictly monotonic neck rows with zero overhang.
     *  - Craniofacial vertices trace inward from strictly outside the SDF (`t = tStart > 0`) along
     *    their smooth outward ray to the FIRST zero-crossing (`d <= 0`) and bisect to `< 0.0001`
     *    precision. Tracing outside-in completely avoids interior medial-axis gradient reversals
     *    (chin/lips/nose) and guarantees zero folded rows and exact orthognathic lip/nose projection.
     */
    private fun projectOntoUnifiedSdf(
        mesh: QuadMesh,
        rays: FloatArray,
        tStart: Float = 0.36f,
        tMin: Float = -0.32f
    ) {
        val vx = mesh.vx; val vy = mesh.vy; val vz = mesh.vz
        val tags = mesh.tags; val neckT = mesh.neckT

        for (i in vx.indices) {
            if (tags[i] == TAG_NECK_STITCH || neckT[i] < 0.58f) {
                // Outside-in horizontal radial trace + bisection at fixed wy -> exact monotonic neck & trapezius contour!
                val fixedY = if (tags[i] == TAG_NECK_STITCH) NECK_STITCH_Y else vy[i].coerceAtLeast(NECK_STITCH_Y + 0.005f)
                val zAxis = neckAxisZAt(fixedY)
                val rx = vx[i]
                val rz = vz[i] - zAxis
                val rLen = sqrt(rx * rx + rz * rz).coerceAtLeast(1e-5f)
                val ux = rx / rLen
                val uz = rz / rLen
                val useBodyOnly = tags[i] == TAG_NECK_STITCH

                fun evalRad(r: Float): Float {
                    val px = r * ux
                    val pz = zAxis + r * uz
                    return if (useBodyOnly) {
                        BlossomSdfBodyBuilder.evaluateBodySdf(px, fixedY, pz)
                    } else {
                        evalUnifiedWorldSdf(px, fixedY, pz)
                    }
                }

                val rOut = max(1.05f, rLen + 0.16f)
                var dPrev = evalRad(rOut)
                var rCur = rOut
                var crossed = false
                var steps = 0
                while (rCur > 0.14f && steps < 64) {
                    steps++
                    val step = (dPrev * 0.68f).coerceIn(0.010f, 0.080f)
                    val rNext = (rCur - step).coerceAtLeast(0.14f)
                    val dNext = evalRad(rNext)
                    if (dNext <= 0f) {
                        // Exact binary bisection on [rNext (inside), rCur (outside)]
                        var lo = rNext
                        var hi = rCur
                        repeat(12) {
                            val mid = 0.5f * (lo + hi)
                            if (evalRad(mid) <= 0f) lo = mid else hi = mid
                        }
                        rCur = 0.5f * (lo + hi)
                        crossed = true
                        break
                    }
                    rCur = rNext
                    dPrev = dNext
                }
                if (!crossed) rCur = rLen.coerceIn(0.18f, 0.95f)
                vx[i] = rCur * ux
                vy[i] = fixedY
                vz[i] = zAxis + rCur * uz
            } else {
                // Outside-in sphere-trace + bisection along smooth outward craniofacial ray
                val o = i * 3
                val rayX = rays[o]
                val rayY = rays[o + 1]
                val rayZ = rays[o + 2]
                val x0 = vx[i]; val y0 = vy[i]; val z0 = vz[i]

                fun evalT(t: Float): Float {
                    val py = (y0 + rayY * t).coerceAtLeast(NECK_STITCH_Y + 0.005f)
                    return evalUnifiedWorldSdf(x0 + rayX * t, py, z0 + rayZ * t)
                }

                // Ensure starting point is strictly outside the SDF (d > 0)
                var tHi = tStart
                var dHi = evalT(tHi)
                var expand = 0
                while (dHi <= 0f && expand < 4) {
                    tHi += 0.12f
                    dHi = evalT(tHi)
                    expand++
                }

                var tCur = tHi
                var dCur = dHi
                var bestT = tHi
                var bestAbsD = abs(dHi)
                var steps = 0
                while (tCur > tMin && steps < 64) {
                    steps++
                    // Conservative Lipschitz step (lips/nostrils/sockets have slightly >1 gradient near blends)
                    val step = (dCur * 0.60f).coerceIn(0.008f, 0.065f)
                    val tNext = (tCur - step).coerceAtLeast(tMin)
                    val dNext = evalT(tNext)
                    val absNext = abs(dNext)
                    if (absNext < bestAbsD) {
                        bestAbsD = absNext
                        bestT = tNext
                    }
                    if (dNext <= 0f) {
                        // Exact binary bisection on [tNext (inside), tCur (outside)]
                        var lo = tNext
                        var hi = tCur
                        repeat(12) {
                            val mid = 0.5f * (lo + hi)
                            if (evalT(mid) <= 0f) lo = mid else hi = mid
                        }
                        bestT = 0.5f * (lo + hi)
                        break
                    }
                    tCur = tNext
                    dCur = dNext
                }

                vx[i] = x0 + rayX * bestT
                vy[i] = (y0 + rayY * bestT).coerceAtLeast(NECK_STITCH_Y + 0.005f)
                vz[i] = z0 + rayZ * bestT
            }
        }
    }

    /**
     * Tangential-only Laplacian relaxation preserving exact SDF zero-isosurface silhouette while
     * guaranteeing smooth, well-shaped quads with zero folded rows or pinched valence stars.
     */
    private fun relaxTangential(mesh: QuadMesh, rays: FloatArray, passes: Int) {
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
                // Accumulate quad-edge neighbors symmetrically
                sumX[v0] += mesh.vx[v1] + mesh.vx[v3]; sumY[v0] += mesh.vy[v1] + mesh.vy[v3]; sumZ[v0] += mesh.vz[v1] + mesh.vz[v3]; deg[v0] += 2
                sumX[v1] += mesh.vx[v2] + mesh.vx[v0]; sumY[v1] += mesh.vy[v2] + mesh.vy[v0]; sumZ[v1] += mesh.vz[v2] + mesh.vz[v0]; deg[v1] += 2
                sumX[v2] += mesh.vx[v3] + mesh.vx[v1]; sumY[v2] += mesh.vy[v3] + mesh.vy[v1]; sumZ[v2] += mesh.vz[v3] + mesh.vz[v1]; deg[v2] += 2
                sumX[v3] += mesh.vx[v0] + mesh.vx[v2]; sumY[v3] += mesh.vy[v0] + mesh.vy[v2]; sumZ[v3] += mesh.vz[v0] + mesh.vz[v2]; deg[v3] += 2
            }

            val meshNorm = computeQuadVertexNormals(mesh)
            for (i in 0 until n) {
                val tag = mesh.tags[i]
                if (tag == TAG_NECK_STITCH || deg[i] == 0) continue
                // Lighter relaxation on crisp eyelid margins & lip fissure so anatomical loops stay locked
                val weight = when (tag) {
                    TAG_EYE_MARGIN, TAG_LIP_FISSURE -> 0.12f
                    TAG_EYE_LOOP, TAG_MOUTH_LOOP -> 0.22f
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
                // Keep lower neck elevation strictly monotonic above the trapezius flare
                if (mesh.neckT[i] >= 0.58f) {
                    mesh.vy[i] += (dy - dotN * ny) * weight
                }
                mesh.vz[i] += (dz - dotN * nz) * weight
                if (mesh.vy[i] < NECK_STITCH_Y + 0.005f) mesh.vy[i] = NECK_STITCH_Y + 0.005f
            }
            projectOntoUnifiedSdf(mesh, rays, tStart = 0.045f, tMin = -0.045f)
        }
    }

    /**
     * Builds the complete v84 Milestone 1 Head+Neck + Ears mesh, projected onto the unified 3D
     * craniofacial-cervical SDF, and optionally snapped 1-to-1 onto [bodyStitchCache]'s cut neck
     * loop so the head-to-neck-to-body manifold has zero gap and zero overlap.
     */
    fun buildV84HeadMesh(bodyStitchCache: BodyNeckStitchCache? = null): HeadV84Result {
        var qMesh = buildAnatomicalBaseCage()
        repeat(SUBDIV_LEVELS) {
            qMesh = subdivideCatmullClark(qMesh)
        }

        // Compute smooth non-crossing outward rays ONCE on the un-creased subdivided cage, then
        // project onto the unified 3D craniofacial-cervical SDF + tangential relaxation.
        val smoothRays = computeSmoothProjectionRays(qMesh)
        projectOntoUnifiedSdf(qMesh, smoothRays)
        relaxTangential(qMesh, smoothRays, passes = 2)

        val headVerts = qMesh.vertCount
        val headQuadCount = qMesh.quadCount
        val headTriCount = headQuadCount * 2
        val headTriIndices = headTriCount * 3

        // Include Blossom's existing sculpted bilateral ears cleanly on the lateral temple
        val earCols = BlossomUpperBodyBuilder.EAR_COLS
        val earRows = BlossomUpperBodyBuilder.EAR_ROWS
        val vertsPerEar = earCols * earRows
        val trisPerEar = (earCols - 1) * (earRows - 1) * 6
        val totalVerts = headVerts + vertsPerEar * 2
        val totalIndices = headTriIndices + trisPerEar * 2

        val mesh = DynamicGlMesh(totalVerts, totalIndices)
        val indices = ShortArray(totalIndices)
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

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
                indices[outI++] = i0.toShort(); indices[outI++] = i1.toShort(); indices[outI++] = i2.toShort()
                indices[outI++] = i0.toShort(); indices[outI++] = i2.toShort(); indices[outI++] = i3.toShort()
            } else {
                indices[outI++] = i0.toShort(); indices[outI++] = i1.toShort(); indices[outI++] = i3.toShort()
                indices[outI++] = i1.toShort(); indices[outI++] = i2.toShort(); indices[outI++] = i3.toShort()
            }
        }

        // Collect topological feature index lists & smooth cervical rotation weights
        val stitchList = ArrayList<Int>(256)
        val eyeLeftList = ArrayList<Int>(128)
        val eyeRightList = ArrayList<Int>(128)
        val lipList = ArrayList<Int>(192)
        val cervicalWeights = FloatArray(totalVerts) { 1f }

        val zAxisStitch = neckAxisZAt(NECK_STITCH_Y)
        val wBodyAtStitch = smoothStep(4.92f, 5.72f, NECK_STITCH_Y)

        for (i in 0 until headVerts) {
            var wx = qMesh.vx[i]
            var wy = qMesh.vy[i]
            var wz = qMesh.vz[i]
            val tag = qMesh.tags[i]

            if (tag == TAG_NECK_STITCH) stitchList.add(i)
            else if (tag == TAG_EYE_MARGIN) {
                if (wx < 0f) eyeLeftList.add(i) else eyeRightList.add(i)
            } else if (tag == TAG_LIP_FISSURE) {
                lipList.add(i)
            }

            // Analytical SDF gradient normal (C-infinity smooth, zero valence-star pinches!)
            val norm = evalUnifiedWorldNormal(wx, wy, wz, eps = 0.0085f)
            var nx = norm[0]
            var ny = norm[1]
            var nz = norm[2]

            // Evaluate anatomical material attributes harmonized seamlessly with BlossomSdfBodyBuilder on neck
            val local = BlossomUpperBodyBuilder.headWorldToLocal(wx, wy, wz)
            val lx = local[0]; val ly = local[1]; val lz = local[2]
            val ax = abs(lx)

            var mucosa = 0f
            var wetness = 0.018f
            var ao = 1f
            var pigment = 0.008f

            if (lz > 0.25f && wy > 5.46f) {
                // Lips, nostrils, eye sockets, eyelid crease subtle anatomical vertex material cues
                val lipU = (ax / LIP_HALF_W).coerceIn(0f, 1.5f)
                val lipSpan = sqrt((1f - (lipU * lipU).coerceAtMost(1f)).coerceAtLeast(0f))
                val lipPartY = LIP_PART_CENTER_Y + 0.0115f * lipU * lipU
                val upperRim = lipPartY + 0.036f * (0.28f + 0.72f * lipSpan)
                val lowerRim = lipPartY - 0.054f * (0.22f + 0.78f * lipSpan)
                val lipMask = smoothStep(lowerRim - 0.008f, lowerRim + 0.006f, ly) *
                    (1f - smoothStep(upperRim - 0.006f, upperRim + 0.008f, ly)) *
                    smoothStep(1.04f, 0.80f, lipU) * smoothStep(0.54f, 0.68f, lz)
                mucosa = (lipMask * 0.25f).coerceIn(0f, 0.34f)
                wetness = (0.018f + lipMask * 0.020f).coerceIn(0.016f, 0.052f)

                val eyeU = ((ax - EYE_CENTER_X) / EYE_HALF_W).coerceIn(-1.45f, 1.45f)
                val uLidY = BlossomUpperBodyBuilder.evaluateUpperLidY(eyeU.coerceIn(-1f, 1f), betaV83AnatomicalFaceSculpt = true)
                val lLidY = BlossomUpperBodyBuilder.evaluateLowerLidY(eyeU.coerceIn(-1f, 1f), betaV83AnatomicalFaceSculpt = true)
                val creaseAo = exp(-((ly - (uLidY + 0.031f)) / 0.0115f).let { it * it }) *
                    smoothStep(0.98f, 0.42f, abs(eyeU)) * 0.17f
                val nostrilAo = exp(-(((ax - 0.038f) / 0.019f).let { it * it } + ((ly + 0.236f) / 0.016f).let { it * it })) *
                    smoothStep(0.66f, 0.78f, lz) * 0.36f
                val alarAo = exp(-(((ax - 0.112f) / 0.018f).let { it * it } + ((ly + 0.222f) / 0.032f).let { it * it })) *
                    smoothStep(0.64f, 0.75f, lz) * 0.14f
                val lipLineAo = exp(-((ly - lipPartY) / 0.0062f).let { it * it }) * lipSpan * smoothStep(0.56f, 0.72f, lz) * 0.30f
                val mentoAo = exp(-((ax / 0.135f).let { it * it } + ((ly + 0.525f) / 0.035f).let { it * it })) *
                    smoothStep(0.56f, 0.72f, lz) * 0.075f
                val socketDark = if (tag == TAG_EYE_SOCKET && ly in (lLidY - 0.01f)..(uLidY + 0.01f)) 0.28f else 0f
                ao = (1f - creaseAo - nostrilAo - alarAo - lipLineAo - mentoAo - socketDark).coerceIn(0.22f, 1f)
            }

            // Smoothly blend material attributes on the cervical column (wy <= 5.56) into exact BlossomSdfBodyBuilder material!
            val bodyMatBlend = 1f - smoothStep(5.22f, 5.56f, wy)
            if (bodyMatBlend > 0.001f) {
                val (bodyAo, bodyPigment) = BlossomSdfBodyBuilder.evaluateBodyMaterial(wx, wy, wz, nx, ny, nz)
                mucosa *= (1f - bodyMatBlend)
                wetness = wetness * (1f - bodyMatBlend) + 0.055f * bodyMatBlend
                ao = ao * (1f - bodyMatBlend) + bodyAo * bodyMatBlend
                pigment = pigment * (1f - bodyMatBlend) + bodyPigment * bodyMatBlend
            }

            // Exact 1-to-1 boundary weld onto cut blossomBodyMesh contour polygon at y = NECK_STITCH_Y
            if (tag == TAG_NECK_STITCH && bodyStitchCache != null && bodyStitchCache.orderedLoopVerts.size >= 3) {
                val phi = atan2(wx, wz - zAxisStitch)
                val snapped = sampleBodyStitchContour(bodyStitchCache, phi)
                wx = snapped[0]; wy = snapped[1]; wz = snapped[2]
                nx = snapped[3]; ny = snapped[4]; nz = snapped[5]
                mucosa = snapped[6]; wetness = snapped[7]; ao = snapped[8]; pigment = snapped[9]
            }

            // Cervical rotation weight:
            // - At y = NECK_STITCH_Y (neckT = 0): exact match to blossomBodyMesh cervical weight (wBodyAtStitch)!
            // - Smoothly ramps up along the neck rings (neckT: 0 -> 1) to 1.0 rigid head rotation on jaw/chin/face/cranium!
            cervicalWeights[i] = if (tag == TAG_NECK_STITCH) {
                0f // sentinel 0f -> exact body stitch weight in applyHeadTurn!
            } else {
                smoothStep(0.0f, 0.96f, qMesh.neckT[i]).coerceIn(0f, 1f)
            }

            val dst = i * stride
            data[dst] = wx; data[dst + 1] = wy; data[dst + 2] = wz
            data[dst + 3] = nx; data[dst + 4] = ny; data[dst + 5] = nz
            data[dst + 6] = mucosa
            data[dst + 7] = wetness
            data[dst + 8] = ao
            data[dst + 9] = pigment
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
            vertexTags = qMesh.tags,
            cervicalRotWeights = cervicalWeights,
            neckStitchIndices = stitchList.toIntArray(),
            eyeMarginLeftIndices = eyeLeftList.toIntArray(),
            eyeMarginRightIndices = eyeRightList.toIntArray(),
            lipFissureIndices = lipList.toIntArray()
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
    fun buildBodyNeckStitchCache(bodyMesh: DynamicGlMesh): BodyNeckStitchCache {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData
        val vCount = bodyMesh.vertexCount
        val iCount = bodyMesh.indexCount

        val baseIndices = ShortArray(iCount)
        bodyMesh.indexBuffer.position(0)
        bodyMesh.indexBuffer.get(baseIndices)
        bodyMesh.indexBuffer.position(0)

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

        // Remove all triangles where ALL 3 vertices are above the cut; mark boundary vertices in straddling tris
        val v84Indices = baseIndices.copyOf()
        val isBoundaryCollarVert = BooleanArray(vCount)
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
            } else if (a0 || a1 || a2) {
                if (a0) isBoundaryCollarVert[i0] = true
                if (a1) isBoundaryCollarVert[i1] = true
                if (a2) isBoundaryCollarVert[i2] = true
            }
            t += 3
        }

        val modVertList = ArrayList<Int>(64)
        for (v in 0 until vCount) {
            if (isBoundaryCollarVert[v]) modVertList.add(v)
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
            orderedLoopPosNormMat = orderedAttr
        )
    }

    /**
     * Samples the exact piecewise-linear edge of `blossomBodyMesh`'s cut boundary polygon at azimuth
     * [phi], returning `[wx, wy, wz, nx, ny, nz, mucosa, wetness, ao, pigment]`.
     */
    private fun sampleBodyStitchContour(cache: BodyNeckStitchCache, phi: Float): FloatArray {
        val angles = cache.orderedLoopAngles
        val attr = cache.orderedLoopPosNormMat
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val n = angles.size

        // Find enclosing cyclic segment [i0, i1]
        var i0 = n - 1
        var i1 = 0
        for (i in 0 until n - 1) {
            if (phi >= angles[i] && phi <= angles[i + 1]) {
                i0 = i
                i1 = i + 1
                break
            }
        }
        val a0 = angles[i0]
        var a1 = angles[i1]
        var p = phi
        if (i1 == 0) {
            a1 += 2f * PI.toFloat()
            if (p < a0) p += 2f * PI.toFloat()
        }
        val span = (a1 - a0).coerceAtLeast(1e-5f)
        val t = ((p - a0) / span).coerceIn(0f, 1f)

        val o0 = i0 * stride
        val o1 = i1 * stride
        val out = FloatArray(stride)
        for (k in 0 until stride) {
            out[k] = attr[o0 + k] * (1f - t) + attr[o1 + k] * t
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
        val earCenterY = -0.055f
        val earCenterZ = -0.085f
        val earBaseAx = 0.580f // snugly seated into v84 lateral temple surface
        var idxOut = headTriIndices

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
            for (r in 0 until earRows) {
                val v = r.toFloat() / (earRows - 1)
                val radBack = 0.56f + 0.44f * sin(smoothStep(0.0f, 0.48f, v) * (PI.toFloat() * 0.5f))
                val radFront = 1.0f - 0.975f * smoothStep(0.48f, 1.0f, v)
                val radProfile = if (v <= 0.48f) radBack else radFront
                val backSweep = smoothStep(0.0f, 0.48f, v)
                val helixRoll = exp(-((v - 0.50f) / 0.085f).let { it * it })
                val scaphaDip = exp(-((v - 0.63f) / 0.068f).let { it * it })
                val antihelixRidge = exp(-((v - 0.74f) / 0.062f).let { it * it })
                val conchaBowl = smoothStep(0.76f, 0.96f, v)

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

                    val pinnaFlare = 0.048f + 0.060f * postW * (0.55f + 0.45f * (1f - lowerLobeW * 0.55f)) +
                        0.020f * lowerLobeW * (1f - antW * 0.6f)
                    val helixMask = 1f - lowerLobeW * 0.72f - antW * 0.45f * smoothStep(0.25f, -0.65f, sinA)
                    val antihelixMask = smoothStep(-0.62f, 0.45f, sinA) * (1f - antW * 0.75f)
                    val scaphaMask = smoothStep(-0.45f, 0.65f, sinA) * (1f - antW * 0.80f)
                    val tragusMask = exp(-((sinA + 0.20f) / 0.24f).let { it * it }) *
                        smoothStep(0.35f, 0.90f, cosA) * exp(-((v - 0.74f) / 0.11f).let { it * it })
                    val lobePlump = lowerLobeW * exp(-((v - 0.56f) / 0.18f).let { it * it }) * 0.022f

                    val baseLat = if (v <= 0.48f) pinnaFlare * (0.04f + 0.96f * backSweep)
                    else pinnaFlare * (1f - 0.68f * conchaBowl)
                    val reliefLat = 0.021f * helixRoll * helixMask.coerceIn(0.15f, 1f) -
                        0.024f * scaphaDip * scaphaMask.coerceIn(0f, 1f) +
                        0.020f * antihelixRidge * antihelixMask.coerceIn(0f, 1f) +
                        0.024f * tragusMask + lobePlump

                    val skullCurveAx = -0.020f * (uAnt * uAnt + uUp * uUp) / (0.19f * 0.19f)
                    val lxLocal = side * (earBaseAx + skullCurveAx + baseLat + reliefLat)
                    val lyLocal = earCenterY + uUp * cosTilt - uAnt * sinTilt
                    val lzLocal = earCenterZ + uUp * sinTilt + uAnt * cosTilt

                    val pBase = (r * earCols + c) * 3
                    earLocal[pBase] = lxLocal; earLocal[pBase + 1] = lyLocal; earLocal[pBase + 2] = lzLocal

                    val earMucosa = (0.032f + 0.042f * helixRoll + 0.038f * lobePlump / 0.022f + 0.028f * conchaBowl).coerceIn(0f, 0.14f)
                    val backCreaseAo = 1f - 0.18f * (1f - smoothStep(0.0f, 0.28f, v))
                    val scaphaAo = 1f - 0.18f * scaphaDip * scaphaMask.coerceIn(0f, 1f)
                    val conchaAo = 1f - 0.42f * conchaBowl - 0.18f * smoothStep(0.90f, 1.0f, v)
                    val earAo = (backCreaseAo * scaphaAo * conchaAo).coerceIn(0.32f, 1f)
                    val earPigment = (0.010f + 0.014f * conchaBowl).coerceIn(0f, 0.08f)

                    val wPt = BlossomUpperBodyBuilder.headLocalToWorld(lxLocal, lyLocal, lzLocal)
                    val dst = (baseVert + r * earCols + c) * stride
                    data[dst] = wPt[0]; data[dst + 1] = wPt[1]; data[dst + 2] = wPt[2]
                    data[dst + 6] = earMucosa; data[dst + 7] = 0.030f
                    data[dst + 8] = earAo; data[dst + 9] = earPigment
                }
            }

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

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun smoothBell(x: Float, low: Float, high: Float, feather: Float): Float {
        return smoothStep(low - feather, low + feather, x) * (1f - smoothStep(high - feather, high + feather, x))
    }
}
