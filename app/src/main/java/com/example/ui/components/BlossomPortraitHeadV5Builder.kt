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
 * v78.0 Precision-Calibrated Procedural Portrait Head, Deeply Seated Almond Eyes, Soft Button Nose,
 * Sculpted Taut Jawline & Rounded U-Chin (100% procedural Kotlin — zero imported meshes/textures).
 *
 * Calibrated directly to Blossom's front portrait and true side profile:
 * - Delicate balanced feminine heart-oval silhouette (`ax ~ 0.548` cheeks -> smooth rounded jaw
 *   `ax ~ 0.425` at mouth level -> petite softly rounded U-chin -> crisp taut under-chin shelf).
 * - Deeply seated harmonious almond blue eyes (`V5_EYE_CENTER_X = 0.224`, classic 1-eye-width rule,
 *   `V5_EYE_RADIUS = 0.124`) with a HARD geometric skin-containment clamp outside the almond opening
 *   so eyeball sclera can NEVER poke out the outer canthus at any angle.
 * - Petite softly rounded button nose (convex vertical forehead -> clean nasion hollow -> slender
 *   gentle bridge -> broad spherical button tip -> full rounded alar wings & tucked oval nostrils;
 *   eliminates the sharp conical beak in 3/4 views).
 * - Golden-ratio facial thirds (`eyes +0.048`, `noseTip -0.172`, `lips -0.392`, `chin -0.685`)
 *   paired with per-pixel fragment-shader eyebrows, Cupid's-bow lips, freckles, and blush in Pass A.
 */
internal object BlossomPortraitHeadV5Builder {

    // Deeply seated classic 1-eye-width portrait eyes (cornea apex lz = 0.612, safely behind brow & nose)
    const val V5_EYE_CENTER_X = 0.224f
    const val V5_EYE_CENTER_Y = 0.048f
    const val V5_EYE_CENTER_Z = 0.488f
    const val V5_EYE_RADIUS = 0.124f
    const val V5_EYE_HALF_W = 0.112f
    const val V5_EYE_WRAP_R = V5_EYE_RADIUS + 0.0155f

    // Harmonious plush dusty-rose lips (golden-ratio facial thirds, front corners under medial iris)
    const val V5_LIP_HALF_W = 0.190f
    const val V5_LIP_PART_CENTER_Y = -0.392f
    const val V5_LIP_SURFACE_Z = 0.720f

    // Clean cranial/facial envelope queried by V5 hair for exact clearance with zero temple clipping
    fun skullShellRadiusLocal(dx: Float, dy: Float, dz: Float): Float {
        val ax = abs(dx)
        val upperW = smoothStep(-0.10f, 0.45f, dy)
        val backFull = 1f + 0.115f * exp(-((dy - 0.12f) / 0.52f).let { it * it }) * smoothStep(0.05f, 0.78f, -dz)
        val crownLift = 1f + 0.032f * smoothStep(0.32f, 0.94f, dy)
        // Delicate feminine width in front (0.556), fuller rounded parietal cranium behind (0.600)
        val rx = (0.556f + 0.044f * smoothStep(0.18f, -0.45f, dz)) * (1f - 0.040f * smoothStep(0.10f, -0.60f, dy))
        val ry = (0.875f + 0.048f * upperW) * crownLift
        val rz = (0.710f + 0.068f * smoothStep(0.10f, -0.55f, dz)) * backFull
        val invR = sqrt((dx / rx) * (dx / rx) + (dy / ry) * (dy / ry) + (dz / rz) * (dz / rz)).coerceAtLeast(1e-4f)
        val earClear = 0.014f * smoothStep(0.72f, 0.97f, ax) * exp(-((dy + 0.07f) / 0.22f).let { it * it }) * smoothStep(0.25f, -0.35f, dz)
        val foreheadClear = 0.024f * smoothStep(0.28f, 0.75f, dz) * smoothBell(dy, 0.24f, 0.72f, 0.14f)
        return (1f / invR) + earClear + foreheadClear
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun smoothBell(x: Float, lo: Float, hi: Float, feather: Float): Float =
        smoothStep(lo - feather, lo + feather, x) * (1f - smoothStep(hi - feather, hi + feather, x))

    private fun almondSpan(u: Float): Float {
        val s = (1f - u * u).coerceAtLeast(0f)
        return sqrt(s) * (0.64f + 0.36f * s)
    }

    /**
     * Expressive open almond upper eyelid margin matching the front portrait:
     * inner canthus (+0.032) -> graceful arch peak (+0.104 near u = -0.08, gently overlapping
     * the top ~13% of the vivid sapphire iris) -> softly lifted outer canthus (+0.048).
     */
    fun evaluateUpperLidY(eyeU: Float): Float {
        val u = eyeU.coerceIn(-1f, 1f)
        val baseTilt = 0.040f + 0.0080f * u
        val archBias = 1f - 0.08f * u
        return baseTilt + 0.0635f * archBias * almondSpan(u)
    }

    /**
     * Smooth open lower eyelid margin gently grazing the lower edge of the iris.
     */
    fun evaluateLowerLidY(eyeU: Float): Float {
        val u = eyeU.coerceIn(-1f, 1f)
        val baseTilt = 0.040f + 0.0080f * u
        return baseTilt - (0.0465f + 0.0030f * u) * almondSpan(u)
    }

    /**
     * Sleek, softly arched natural chestnut eyebrow curve sitting close above the orbital rim
     * (shared identically with Pass A's per-pixel eyebrow shader so zero vertex-aliasing dots occur).
     */
    fun evaluateBrowArchY(ax: Float): Float {
        val archPeak = 0.041f * exp(-((ax - 0.278f) / 0.112f).let { it * it })
        val medialDrop = -0.011f * smoothStep(0.165f, 0.088f, ax)
        val tailDrop = -0.030f * smoothStep(0.295f, 0.415f, ax)
        return 0.140f + archPeak + medialDrop + tailDrop
    }

    /**
     * Clean-sheet procedural portrait head mesh with exact vertex & index counts matching
     * [BlossomUpperBodyBuilder.HEAD_COLS] * [BlossomUpperBodyBuilder.HEAD_ROWS] + bilateral 3D ears.
     */
    fun buildPortraitHeadMesh(
        buildIndices: (Int, Int) -> ShortArray,
        computeNormals: (FloatArray, Int, Int, Boolean, Boolean) -> Unit
    ): DynamicGlMesh {
        val cols = BlossomUpperBodyBuilder.HEAD_COLS
        val rows = BlossomUpperBodyBuilder.HEAD_ROWS
        val headVerts = cols * rows
        val headTriIndices = (cols - 1) * (rows - 1) * 6
        val vertsPerEar = BlossomUpperBodyBuilder.EAR_COLS * BlossomUpperBodyBuilder.EAR_ROWS
        val trisPerEar = (BlossomUpperBodyBuilder.EAR_COLS - 1) * (BlossomUpperBodyBuilder.EAR_ROWS - 1) * 6
        val totalVerts = headVerts + vertsPerEar * 2
        val totalIndices = headTriIndices + trisPerEar * 2

        val mesh = DynamicGlMesh(totalVerts, totalIndices)
        val combinedIndices = ShortArray(totalIndices)
        val headIndices = buildIndices(cols, rows)
        System.arraycopy(headIndices, 0, combinedIndices, 0, headIndices.size)

        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        for (r in 0 until rows) {
            // Bottom-to-top (theta = PI -> 0) for strictly outward CCW normals
            val vRaw = 1f - (r.toFloat() / (rows - 1))
            val vCentered = vRaw * 2f - 1f
            // Cluster gently toward mid-face (eyes/nose/lips) while preserving crisp chin & brow detail
            val vCluster = 0.65f * vCentered + 0.35f * vCentered * vCentered * vCentered
            val theta = ((vCluster + 1f) * 0.5f).coerceIn(0.004f, 0.996f) * PI.toFloat()
            val sinT = sin(theta)
            val cosT = cos(theta)

            for (c in 0 until cols) {
                val uRaw = (c.toFloat() / (cols - 1)) * 2f - 1f
                // Balanced horizontal clustering: dense eyes/nose/lips + smooth cheek/jaw silhouette
                val uCluster = 0.62f * uRaw + 0.38f * uRaw * uRaw * uRaw
                val phi = uCluster * PI.toFloat()
                val sinP = sin(phi)
                val cosP = cos(phi)
                val frontW = smoothStep(-0.12f, 0.48f, cosP)
                val sideW = smoothStep(0.32f, 0.88f, abs(sinP))
                val rearW = smoothStep(0.06f, 0.78f, -cosP)

                // =============================================================
                // 1. DELICATE BALANCED FEMININE HEART-OVAL SKULL & SCULPTED JAW
                // =============================================================
                val yScale = 0.855f + 0.068f * smoothStep(-0.28f, 0.44f, cosT)
                var ly = cosT * yScale

                // Delicate balanced silhouette matching front reference:
                //  - Refined cheekbones (0.548 — eliminates bloated wide upper cheeks!)
                //  - Gentle continuous taper through mouth/jaw angle (~0.425 at ly=-0.39)
                //  - Softly rounded U-shaped chin (~0.17 at ly=-0.66 — eliminates pinched alien V-chin!)
                val lowerT = smoothStep(0.02f, -0.74f, ly)
                val jawTaper = 1f - 0.195f * lowerT.pow(1.95f) * (0.45f + 0.55f * frontW)
                val chinRoundSupport = 1f + 0.055f * exp(-((ly + 0.58f) / 0.13f).let { it * it }) * frontW
                val templeSoft = 1f - 0.022f * exp(-((ly - 0.24f) / 0.24f).let { it * it }) * sideW
                val craniumBackX = 1f + 0.072f * exp(-((ly - 0.14f) / 0.46f).let { it * it }) * rearW
                val craniumBackZ = 1f + 0.115f * exp(-((ly - 0.12f) / 0.50f).let { it * it }) * rearW

                var lx = sinT * sinP * 0.548f * jawTaper * chinRoundSupport * templeSoft * craniumBackX
                var lz = sinT * cosP * 0.708f * craniumBackZ

                // Anterior orthognathic facial scaffold calibrated to true side profile!
                if (cosP > -0.08f) {
                    val axPre = abs(lx)
                    val antW = smoothStep(-0.04f, 0.54f, cosP)

                    // Smooth gently convex vertical forehead (curves cleanly down to glabella)
                    val foreheadConvex = 0.076f * smoothStep(0.14f, 0.42f, ly) *
                        (1f - 0.30f * smoothStep(0.68f, 0.92f, ly)) * exp(-((axPre / 0.44f).let { it * it })) * antW

                    // Subtle youthful cheek fullness (soft natural curves, NO bulging lateral lumps!)
                    val malarSupport = 0.036f * exp(-(((axPre - 0.255f) / 0.185f).let { it * it } +
                        ((ly + 0.085f) / 0.175f).let { it * it })) * antW
                    val midCheekFlow = 0.030f * exp(-(((axPre - 0.235f) / 0.175f).let { it * it } +
                        ((ly + 0.245f) / 0.160f).let { it * it })) * antW

                    // Soft maxillary curve behind philtrum & lips
                    val maxillaCurve = 0.046f * exp(-((axPre / 0.245f).let { it * it } +
                        ((ly + 0.375f) / 0.165f).let { it * it })) * antW

                    // Crisp, petite, softly rounded chin scaffold sitting right on the nose-to-chin E-line!
                    // Peaks smoothly at ly = -0.615 (lz ~ 0.675), then turns cleanly underneath at ly = -0.705
                    // to create a taut horizontal under-chin plane (eliminates the sagging bullfrog jaw-neck melt!)
                    val chinScaffold = 0.188f * smoothStep(-0.26f, -0.57f, ly) *
                        (1f - smoothStep(-0.645f, -0.745f, ly)) *
                        exp(-((axPre / 0.235f).let { it * it })) * antW

                    // Taut diagonal feminine mandibular border sweeping from below ear to rounded chin
                    val jawCurveY = -0.635f + 0.285f * smoothStep(0.08f, 0.44f, axPre)
                    val mandibleSweep = 0.034f * exp(-((ly - jawCurveY) / 0.078f).let { it * it }) *
                        smoothStep(0.50f, 0.10f, axPre) * smoothStep(-0.06f, 0.42f, cosP)

                    // Crisp under-jaw tuck strictly below the mandibular border for sculpted side-profile cervicomental angle!
                    val underJawTuck = -0.062f * smoothStep(jawCurveY - 0.015f, jawCurveY - 0.125f, ly) *
                        smoothStep(-0.08f, 0.46f, cosP) * smoothStep(0.52f, 0.06f, axPre)

                    lx += (if (sinP >= 0f) 1f else -1f) * (malarSupport * 0.08f + mandibleSweep * 0.14f)
                    lz += foreheadConvex + malarSupport * 0.82f + midCheekFlow * 0.78f +
                        maxillaCurve + chinScaffold + mandibleSweep * 0.78f + underJawTuck
                }

                // Crisp submental-to-neck weld starts cleanly underneath the taut under-chin shelf (theta > 0.842*PI)
                val submentalLin = smoothStep(0.842f * PI.toFloat(), 0.986f * PI.toFloat(), theta)
                val submentalT = submentalLin * submentalLin

                val ax = abs(lx)
                var dzFace = 0f
                var faceMucosa = 0f
                var faceWetness = 0.026f
                var faceAo = 1f
                val facePigment = 0.008f // ZERO vertex-baked brow/lash pigment -> crisp per-pixel shader rendering!

                // Pre-compute eye aperture coordinates for both relief & hard sclera-containment guarantee
                val eyeU = ((ax - V5_EYE_CENTER_X) / V5_EYE_HALF_W).coerceIn(-1.35f, 1.35f)
                val upperLidY = evaluateUpperLidY(eyeU)
                val lowerLidY = evaluateLowerLidY(eyeU)
                val inUpper = smoothStep(upperLidY + 0.003f, upperLidY - 0.011f, ly)
                val inLower = smoothStep(lowerLidY - 0.003f, lowerLidY + 0.011f, ly)
                val eyeOpening = if (cosP > 0.12f && submentalT < 0.45f) {
                    inUpper * inLower * smoothStep(0.98f, 0.72f, abs(eyeU))
                } else 0f

                if (cosP > 0.10f && submentalT < 0.48f) {
                    val fW = smoothStep(0.10f, 0.48f, cosP) * (1f - submentalT)

                    // =========================================================
                    // 2. CLEAN ORBITAL PLANES & EXPRESSIVE ALMOND EYELIDS
                    // =========================================================
                    val browArchY = evaluateBrowArchY(ax)
                    // Subtle, ultra-smooth orbital brow plane (NO lumpy horizontal brow sausage!)
                    val browBone = 0.012f * exp(-(((ax - 0.245f) / 0.185f).let { it * it } +
                        ((ly - (browArchY + 0.006f)) / 0.072f).let { it * it }))
                    val glabellaSoft = 0.010f * exp(-((ax / 0.078f).let { it * it } +
                        ((ly - 0.150f) / 0.056f).let { it * it }))

                    // Smooth, clean orbital bowl centered on V5_EYE_CENTER_X/Y (restrained laterally so temple never caves!)
                    val dxOrb = (ax - V5_EYE_CENTER_X) / 0.145f
                    val dyOrb = (ly - (V5_EYE_CENTER_Y + 0.006f)) / 0.108f
                    val orbR2 = dxOrb * dxOrb + dyOrb * dyOrb
                    val orbitalBowl = -0.044f * exp(-orbR2 * 1.55f)

                    // Soft youthful cheek apple & subtle smooth lower-eyelid transition
                    val cheekApple = 0.022f * exp(-(((ax - 0.278f) / 0.130f).let { it * it } +
                        ((ly + 0.088f) / 0.108f).let { it * it }))
                    val subtleUnderEye = -0.0032f * exp(-(((ax - 0.218f) / 0.095f).let { it * it } +
                        ((ly + 0.042f) / 0.028f).let { it * it }))

                    val eyeSpan = smoothStep(1.04f, 0.58f, abs(eyeU))

                    // Spherical eyelid skin wrap snugly around the seated eyeball
                    val dxE = ax - V5_EYE_CENTER_X
                    val dyE = ly - V5_EYE_CENTER_Y
                    val radE2 = dxE * dxE + dyE * dyE
                    val lidBandW = smoothStep(1.22f, 0.72f, abs(eyeU)) *
                        smoothStep(lowerLidY - 0.055f, lowerLidY - 0.008f, ly) *
                        (1f - smoothStep(upperLidY + 0.038f, upperLidY + 0.082f, ly)) *
                        (1f - eyeOpening)

                    var eyelidSphTargetDelta = 0f
                    if (lidBandW > 0.001f && radE2 < (V5_EYE_WRAP_R + 0.032f).let { it * it }) {
                        val wrapR = V5_EYE_WRAP_R + 0.002f * smoothStep(upperLidY - 0.005f, upperLidY + 0.024f, ly)
                        if (radE2 < wrapR * wrapR) {
                            val sphereZ = V5_EYE_CENTER_Z + sqrt(wrapR * wrapR - radE2)
                            val preZ = lz + (browBone + glabellaSoft + orbitalBowl + cheekApple + subtleUnderEye) * fW
                            eyelidSphTargetDelta = (sphereZ - preZ) * lidBandW * 0.92f
                        }
                    }

                    // Crisp delicate supratarsal eyelid crease + gentle tarsal roll + smooth lower-lid cushion
                    val upperCreaseY = upperLidY + 0.030f
                    val upperCrease = -0.0095f * exp(-((ly - upperCreaseY) / 0.0105f).let { it * it }) *
                        smoothStep(1.00f, 0.42f, abs(eyeU))
                    val upperLidPlump = 0.0068f * exp(-((ly - (upperLidY + 0.013f)) / 0.012f).let { it * it }) * eyeSpan
                    val lowerLidCushion = 0.0058f * exp(-((ly - (lowerLidY - 0.012f)) / 0.014f).let { it * it }) * eyeSpan

                    // Deep recessed aperture pocket strictly inside open almond margins
                    val eyeRecess = -0.150f * eyeOpening

                    // =========================================================
                    // 3. PETITE SOFT ROUNDED BUTTON NOSE (ZERO SHARP CONE/BEAK!)
                    // =========================================================
                    // Clean feminine nasion dip between the eyes
                    val nasionDip = -0.056f * exp(-((ax / 0.072f).let { it * it } +
                        ((ly - 0.092f) / 0.052f).let { it * it }))

                    // Slender straight-slightly-concave feminine bridge (gentle projection, NOT a beak!)
                    val bridgeT = ((0.064f - ly) / 0.232f).coerceIn(0f, 1f)
                    val bridgeProfile = smoothStep(0.080f, 0.024f, ly) * (1f - smoothStep(-0.150f, -0.205f, ly))
                    // Smooth feminine concavity curving gently into the broad rounded button tip
                    val bridgeHeight = 0.020f + 0.068f * bridgeT.pow(1.22f)
                    val bridgeWidth = 0.042f + 0.016f * bridgeT
                    val noseBridge = bridgeHeight * bridgeProfile * exp(-((ax / bridgeWidth).let { it * it }))

                    // BROAD, PLUMP, SPHERICAL BUTTON NASAL TIP (super-Gaussian dome -> genuinely round in 3/4 & side!)
                    val tipR2 = (ax / 0.068f).let { it * it } + ((ly + 0.172f) / 0.054f).let { it * it }
                    val tipDome = if (tipR2 < 1.0f) (1.0f - tipR2).pow(0.72f) else 0f
                    val tipLobule = 0.056f * tipDome + 0.032f * exp(-tipR2 * 1.15f)

                    // Rounded infratip & short smooth columella (~102° feminine nasolabial angle)
                    val columellaCurve = 0.032f * exp(-((ax / 0.040f).let { it * it } +
                        ((ly + 0.212f) / 0.028f).let { it * it }))

                    // Full softly rounded alar wings blending organically into the cheeks
                    val alarWing = 0.044f * exp(-(((ax - 0.082f) / 0.048f).let { it * it } +
                        ((ly + 0.204f) / 0.040f).let { it * it }))
                    val alarCheekGroove = -0.0082f * exp(-(((ax - 0.128f) / 0.024f).let { it * it } +
                        ((ly + 0.208f) / 0.034f).let { it * it }))

                    // Clean tucked oval nostrils on underside of alae
                    val nostrilHollow = -0.030f * exp(-(((ax - 0.050f) / 0.021f).let { it * it } +
                        ((ly + 0.228f) / 0.015f).let { it * it }))

                    // =========================================================
                    // 4. CONCAVE PHILTRUM, PLUSH CUPID'S-BOW LIPS & ROUNDED CHIN
                    // =========================================================
                    val philtrumHollow = -0.0125f * exp(-((ax / 0.026f).let { it * it } +
                        ((ly + 0.295f) / 0.046f).let { it * it }))
                    val philtrumCols = 0.0085f * exp(-(((ax - 0.038f) / 0.016f).let { it * it } +
                        ((ly + 0.298f) / 0.042f).let { it * it }))

                    val lipU = (ax / V5_LIP_HALF_W).coerceIn(0f, 1.45f)
                    val lipSpan = smoothStep(1.03f, 0.34f, lipU)
                    val lipCenterSpan = smoothStep(0.95f, 0.08f, lipU)

                    // Serene natural lip parting curve
                    val lipPartY = V5_LIP_PART_CENTER_Y + 0.0110f * lipU * lipU

                    // Sculpted Cupid's bow + central tubercle matching front reference
                    val cupidBow = 0.0115f * exp(-(((ax - 0.044f) / 0.032f).let { it * it })) -
                        0.0075f * exp(-((ax / 0.024f).let { it * it }))
                    val upperLipTopY = lipPartY + (0.0475f + cupidBow) * (0.28f + 0.72f * (1f - lipU * lipU).coerceAtLeast(0f).pow(0.72f))
                    val lowerLipBotY = lipPartY - 0.0695f * (0.26f + 0.74f * (1f - lipU * lipU).coerceAtLeast(0f).pow(0.66f))

                    // True plump 3D vermilion pillows (matching side profile E-line & front fullness!)
                    val uLipH = (upperLipTopY - lipPartY).coerceAtLeast(0.010f)
                    val uLipT = ((ly - lipPartY) / uLipH).coerceIn(0f, 1f)
                    val inUpperLip = smoothStep(lipPartY - 0.003f, lipPartY + 0.007f, ly) *
                        (1f - smoothStep(upperLipTopY - 0.005f, upperLipTopY + 0.006f, ly)) * lipSpan
                    val upperLipVol = 0.042f * sin(uLipT * PI.toFloat()).coerceAtLeast(0f).pow(0.74f) * inUpperLip * (0.56f + 0.44f * lipCenterSpan)
                    val upperTubercle = 0.010f * exp(-((ax / 0.036f).let { it * it } + ((ly - (lipPartY + 0.016f)) / 0.016f).let { it * it }))
                    val vermilionRidge = 0.0065f * exp(-((ly - upperLipTopY) / 0.0070f).let { it * it }) * lipCenterSpan

                    val lLipH = (lipPartY - lowerLipBotY).coerceAtLeast(0.012f)
                    val lLipT = ((lipPartY - ly) / lLipH).coerceIn(0f, 1f)
                    val inLowerLip = smoothStep(lipPartY + 0.003f, lipPartY - 0.007f, ly) *
                        (1f - smoothStep(lowerLipBotY + 0.007f, lowerLipBotY - 0.007f, ly)) * lipSpan
                    val lowerLipVol = 0.046f * sin(lLipT * PI.toFloat()).coerceAtLeast(0f).pow(0.72f) * inLowerLip * (0.54f + 0.46f * lipCenterSpan)

                    val lipCrease = -0.026f * exp(-((ly - lipPartY) / 0.0065f).let { it * it }) * lipSpan
                    val cornerDimple = -0.0125f * exp(-(((ax - (V5_LIP_HALF_W + 0.004f)) / 0.028f).let { it * it } +
                        ((ly - (lipPartY + 0.002f)) / 0.024f).let { it * it }))

                    // Crisp mentolabial sulcus & petite softly rounded U-chin pillow
                    val mentolabialDip = -0.026f * exp(-((ax / 0.130f).let { it * it } +
                        ((ly + 0.506f) / 0.036f).let { it * it }))
                    val chinButton = 0.058f * exp(-((ax / 0.162f).let { it * it } +
                        ((ly + 0.616f) / 0.082f).let { it * it }))

                    dzFace += (browBone + glabellaSoft + orbitalBowl + cheekApple + subtleUnderEye +
                        upperCrease + upperLidPlump + lowerLidCushion + eyeRecess +
                        nasionDip + noseBridge + tipLobule + columellaCurve + alarWing + alarCheekGroove + nostrilHollow +
                        philtrumHollow + philtrumCols + upperLipVol + upperTubercle + vermilionRidge + lowerLipVol +
                        lipCrease + cornerDimple + mentolabialDip + chinButton) * fW + eyelidSphTargetDelta

                    // =========================================================
                    // 5. CLEAN PORTRAIT MATERIAL ATTRIBUTES (PER-PIXEL BROWS & LIPS IN PASS A!)
                    // =========================================================
                    val lipColorMask = max(inUpperLip, inLowerLip).coerceIn(0f, 1f)
                    val innerCanthusPink = exp(-(((ax - (V5_EYE_CENTER_X - V5_EYE_HALF_W + 0.004f)) / 0.016f).let { it * it } +
                        ((ly - 0.032f) / 0.014f).let { it * it })) * 0.34f
                    val cheekBlushHint = exp(-(((ax - 0.278f) / 0.145f).let { it * it } +
                        ((ly + 0.085f) / 0.105f).let { it * it })) * 0.050f

                    faceMucosa = (lipColorMask * 0.54f + innerCanthusPink + cheekBlushHint).coerceIn(0f, 0.62f)
                    faceWetness = (0.024f + lipColorMask * 0.042f + innerCanthusPink * 0.07f).coerceIn(0.022f, 0.14f)

                    // Sculptural micro-AO: nostrils, alar fold, lip seam, supratarsal crease, submental shadow
                    val nostrilAo = exp(-(((ax - 0.050f) / 0.022f).let { it * it } + ((ly + 0.228f) / 0.017f).let { it * it })) * 0.56f
                    val alarAo = exp(-(((ax - 0.126f) / 0.024f).let { it * it } + ((ly + 0.208f) / 0.032f).let { it * it })) * 0.18f
                    val lipLineAo = exp(-((ly - lipPartY) / 0.0090f).let { it * it }) * lipSpan * 0.38f
                    val cornerAo = exp(-(((ax - (V5_LIP_HALF_W + 0.002f)) / 0.022f).let { it * it } +
                        ((ly - lipPartY) / 0.020f).let { it * it })) * 0.22f
                    val mentoAo = exp(-((ax / 0.125f).let { it * it } + ((ly + 0.506f) / 0.034f).let { it * it })) * 0.13f
                    val upperCreaseAo = exp(-((ly - upperCreaseY) / 0.0115f).let { it * it }) * smoothStep(0.98f, 0.42f, abs(eyeU)) * 0.20f
                    val socketSoftAo = exp(-(((ax - (V5_EYE_CENTER_X - 0.068f)) / 0.068f).let { it * it } +
                        ((ly - 0.095f) / 0.046f).let { it * it })) * 0.10f
                    val eyePocketAo = eyeOpening * 0.38f

                    faceAo = (1f - (nostrilAo + alarAo + lipLineAo + cornerAo + mentoAo +
                        upperCreaseAo + socketSoftAo + eyePocketAo) * fW).coerceIn(0.28f, 1f)
                }

                // Soft under-chin / neck shading for crisp sculpted jawline separation
                val jawLineY = -0.640f + 0.285f * smoothStep(0.08f, 0.44f, ax)
                val underJawShade = smoothStep(jawLineY, jawLineY - 0.11f, ly) * smoothStep(-0.15f, 0.55f, cosP) * 0.16f
                val neckShadow = smoothStep(-0.74f, -0.92f, ly) * 0.09f
                faceAo = (faceAo - underJawShade - neckShadow).coerceIn(0.28f, 1f)

                var finalZ = lz + dzFace

                // =============================================================
                // HARD MATHEMATICAL ZERO-POKE EYEBALL CONTAINMENT GUARANTEE!
                // Everywhere outside the open almond eye aperture, clamp head skin
                // strictly in front of the entire eyeball sphere so grey sclera can
                // NEVER poke through the outer corner, temple, or eyelids!
                // =============================================================
                if (cosP > 0.08f && submentalT < 0.45f) {
                    val dxC = ax - V5_EYE_CENTER_X
                    val dyC = ly - V5_EYE_CENTER_Y
                    val r2C = dxC * dxC + dyC * dyC
                    val safeR = V5_EYE_RADIUS + 0.022f
                    val marginFade = 1f - smoothStep(0.02f, 0.24f, eyeOpening)
                    if (marginFade > 0.001f && r2C < safeR * safeR) {
                        val minSafeZ = V5_EYE_CENTER_Z + sqrt(safeR * safeR - r2C)
                        val clampedZ = max(finalZ, minSafeZ)
                        finalZ = finalZ + (clampedZ - finalZ) * marginFade
                    }
                }

                val worldPt = BlossomUpperBodyBuilder.headLocalToWorld(lx, ly, finalZ)

                // Exact seamless SDF neck cylinder weld matching blossomBodyMesh
                if (submentalT > 0.0001f) {
                    val targetWy = 5.46f - 0.22f * smoothStep(0.842f * PI.toFloat(), 0.996f * PI.toFloat(), theta)
                    val neckAxisZ = BlossomBodyBuilder.mattressSurfaceZ(targetWy) + 0.905f
                    val targetRad = 0.295f - 0.115f * smoothStep(0.880f * PI.toFloat(), 0.996f * PI.toFloat(), theta)
                    val targetWx = sinP * targetRad
                    val targetWz = neckAxisZ + cosP * targetRad
                    worldPt[0] = worldPt[0] * (1f - submentalT) + targetWx * submentalT
                    worldPt[1] = worldPt[1] * (1f - submentalT) + targetWy * submentalT
                    worldPt[2] = worldPt[2] * (1f - submentalT) + targetWz * submentalT
                }

                val idx = (r * cols + c) * stride
                data[idx] = worldPt[0]
                data[idx + 1] = worldPt[1]
                data[idx + 2] = worldPt[2]
                data[idx + 6] = faceMucosa
                data[idx + 7] = faceWetness
                data[idx + 8] = faceAo
                data[idx + 9] = facePigment
            }
        }

        computeNormals(data, cols, rows, false, true)

        // Blend lower neck collar normals smoothly into SDF body normals
        for (r in 0 until rows) {
            val vRaw = 1f - (r.toFloat() / (rows - 1))
            val vCentered = vRaw * 2f - 1f
            val vCluster = 0.65f * vCentered + 0.35f * vCentered * vCentered * vCentered
            val theta = ((vCluster + 1f) * 0.5f).coerceIn(0.004f, 0.996f) * PI.toFloat()
            val nBlend = smoothStep(0.89f * PI.toFloat(), 0.985f * PI.toFloat(), theta)
            if (nBlend > 0.001f) {
                for (c in 0 until cols) {
                    val idx = (r * cols + c) * stride
                    val sdfNorm = BlossomSdfBodyBuilder.evaluateBodyNormal(data[idx], data[idx + 1], data[idx + 2], eps = 0.018f)
                    val mx = data[idx + 3] * (1f - nBlend) + sdfNorm[0] * nBlend
                    val my = data[idx + 4] * (1f - nBlend) + sdfNorm[1] * nBlend
                    val mz = data[idx + 5] * (1f - nBlend) + sdfNorm[2] * nBlend
                    val len = sqrt(mx * mx + my * my + mz * mz).coerceAtLeast(1e-5f)
                    data[idx + 3] = mx / len
                    data[idx + 4] = my / len
                    data[idx + 5] = mz / len
                }
            }
        }

        // =====================================================================
        // 6. DELICATE SNUG BILATERAL 3D EARS (tucked neatly against slimmer skull)
        // =====================================================================
        val earCols = BlossomUpperBodyBuilder.EAR_COLS
        val earRows = BlossomUpperBodyBuilder.EAR_ROWS
        val earSides = floatArrayOf(-1f, +1f)
        val tiltRad = 0.20f
        val cosTilt = cos(tiltRad)
        val sinTilt = sin(tiltRad)
        val earCenterY = -0.055f
        val earCenterZ = -0.088f
        val earBaseAx = 0.520f
        var idxOut = headTriIndices

        for ((earIdx, side) in earSides.withIndex()) {
            val baseVert = headVerts + earIdx * vertsPerEar
            for (r in 0 until earRows - 1) {
                for (c in 0 until earCols - 1) {
                    val i0 = (baseVert + r * earCols + c).toShort()
                    val i1 = (baseVert + r * earCols + c + 1).toShort()
                    val i2 = (baseVert + (r + 1) * earCols + c).toShort()
                    val i3 = (baseVert + (r + 1) * earCols + c + 1).toShort()
                    if (side > 0f) {
                        combinedIndices[idxOut++] = i0; combinedIndices[idxOut++] = i2; combinedIndices[idxOut++] = i1
                        combinedIndices[idxOut++] = i1; combinedIndices[idxOut++] = i2; combinedIndices[idxOut++] = i3
                    } else {
                        combinedIndices[idxOut++] = i0; combinedIndices[idxOut++] = i1; combinedIndices[idxOut++] = i2
                        combinedIndices[idxOut++] = i1; combinedIndices[idxOut++] = i3; combinedIndices[idxOut++] = i2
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
                    val cosA = cos(ang)
                    val sinA = sin(ang)
                    val upperW = smoothStep(-0.20f, 0.70f, sinA)
                    val lowerLobeW = smoothStep(0.10f, -0.85f, sinA)
                    val postW = smoothStep(0.25f, -0.78f, cosA)
                    val antW = smoothStep(-0.10f, 0.85f, cosA)

                    val aAxis = if (cosA >= 0f) 0.080f * (1f - 0.22f * lowerLobeW) else 0.120f * (0.76f + 0.30f * upperW - 0.24f * lowerLobeW)
                    val bAxis = if (sinA >= 0f) 0.180f else 0.162f
                    val lobeWaist = 1f - 0.09f * exp(-((sinA + 0.52f) / 0.24f).let { it * it }) * postW
                    val uAnt = cosA * aAxis * radProfile * lobeWaist
                    val uUp = sinA * bAxis * radProfile

                    val pinnaFlare = (0.044f + 0.052f * postW * (0.55f + 0.45f * (1f - lowerLobeW * 0.55f)) +
                        0.018f * lowerLobeW * (1f - antW * 0.6f)) * 0.70f
                    val helixMask = 1f - lowerLobeW * 0.72f - antW * 0.45f * smoothStep(0.25f, -0.65f, sinA)
                    val antihelixMask = smoothStep(-0.62f, 0.45f, sinA) * (1f - antW * 0.75f)
                    val scaphaMask = smoothStep(-0.45f, 0.65f, sinA) * (1f - antW * 0.80f)
                    val tragusMask = exp(-((sinA + 0.20f) / 0.24f).let { it * it }) *
                        smoothStep(0.35f, 0.90f, cosA) * exp(-((v - 0.74f) / 0.11f).let { it * it })
                    val lobePlump = lowerLobeW * exp(-((v - 0.56f) / 0.18f).let { it * it }) * 0.017f

                    val baseLat = if (v <= 0.48f) pinnaFlare * (0.04f + 0.96f * backSweep) else pinnaFlare * (1f - 0.68f * conchaBowl)
                    val reliefLat = 0.017f * helixRoll * helixMask.coerceIn(0.15f, 1f) -
                        0.019f * scaphaDip * scaphaMask.coerceIn(0f, 1f) +
                        0.016f * antihelixRidge * antihelixMask.coerceIn(0f, 1f) +
                        0.019f * tragusMask + lobePlump
                    val skullCurveAx = -0.018f * (uAnt * uAnt + uUp * uUp) / (0.19f * 0.19f)

                    val lxLocal = side * (earBaseAx + skullCurveAx + baseLat + reliefLat)
                    val lyLocal = earCenterY + uUp * cosTilt - uAnt * sinTilt
                    val lzLocal = earCenterZ + uUp * sinTilt + uAnt * cosTilt

                    val pBase = (r * earCols + c) * 3
                    earLocal[pBase] = lxLocal; earLocal[pBase + 1] = lyLocal; earLocal[pBase + 2] = lzLocal

                    val earMucosa = (0.028f + 0.036f * helixRoll + 0.030f * lobePlump / 0.017f).coerceIn(0f, 0.12f)
                    val earAo = ((1f - 0.16f * (1f - smoothStep(0.0f, 0.28f, v))) *
                        (1f - 0.16f * scaphaDip * scaphaMask.coerceIn(0f, 1f)) *
                        (1f - 0.38f * conchaBowl - 0.16f * smoothStep(0.90f, 1.0f, v))).coerceIn(0.32f, 1f)

                    val wPt = BlossomUpperBodyBuilder.headLocalToWorld(lxLocal, lyLocal, lzLocal)
                    val dst = (baseVert + r * earCols + c) * stride
                    data[dst] = wPt[0]; data[dst + 1] = wPt[1]; data[dst + 2] = wPt[2]
                    data[dst + 6] = earMucosa; data[dst + 7] = 0.026f; data[dst + 8] = earAo; data[dst + 9] = 0.008f
                }
            }

            val signFlip = if (side > 0f) 1f else -1f
            for (r in 0 until earRows) {
                val rPrev = max(0, r - 1)
                val rNext = min(earRows - 1, r + 1)
                for (c in 0 until earCols) {
                    val cPrev = if (c == 0) earCols - 2 else c - 1
                    val cNext = if (c == earCols - 1) 1 else c + 1
                    val iL = (r * earCols + cPrev) * 3
                    val iR = (r * earCols + cNext) * 3
                    val iD = (rPrev * earCols + c) * 3
                    val iU = (rNext * earCols + c) * 3
                    val dcx = earLocal[iR] - earLocal[iL]; val dcy = earLocal[iR + 1] - earLocal[iL + 1]; val dcz = earLocal[iR + 2] - earLocal[iL + 2]
                    val drx = earLocal[iU] - earLocal[iD]; val dry = earLocal[iU + 1] - earLocal[iD + 1]; val drz = earLocal[iU + 2] - earLocal[iD + 2]
                    var nx = (dry * dcz - drz * dcy) * signFlip
                    var ny = (drz * dcx - drx * dcz) * signFlip
                    var nz = (drx * dcy - dry * dcx) * signFlip
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz)
                    if (nLen > 1e-5f) {
                        nx /= nLen; ny /= nLen; nz /= nLen
                    } else {
                        nx = side; ny = 0f; nz = 0f
                    }
                    val wN = BlossomUpperBodyBuilder.headNormalToWorld(nx, ny, nz)
                    val dst = (baseVert + r * earCols + c) * stride
                    data[dst + 3] = wN[0]; data[dst + 4] = wN[1]; data[dst + 5] = wN[2]
                }
            }
        }

        mesh.setIndices(combinedIndices)
        mesh.commitVertices()
        return mesh
    }

    /**
     * Builds deeply seated portrait eyeballs calibrated to [V5_EYE_CENTER_X], [V5_EYE_CENTER_Y],
     * [V5_EYE_CENTER_Z], and [V5_EYE_RADIUS] (`alpha <= 0.48*PI` so lateral sclera stays strictly
     * inside the orbital containment envelope with ZERO outer-canthus poke-through!).
     */
    fun buildPortraitEyesMesh(): DynamicGlMesh {
        val cols = 28
        val rows = 20
        val vertsPerEye = cols * rows
        val trisPerEye = (cols - 1) * (rows - 1) * 6

        val mesh = DynamicGlMesh(vertsPerEye * 2, trisPerEye * 2)
        val indices = ShortArray(trisPerEye * 2)
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val sides = floatArrayOf(-1f, +1f)

        var outIdx = 0
        for ((eyeIndex, side) in sides.withIndex()) {
            val baseVert = eyeIndex * vertsPerEye
            for (r in 0 until rows - 1) {
                for (c in 0 until cols - 1) {
                    val i0 = (baseVert + r * cols + c).toShort()
                    val i1 = (baseVert + r * cols + c + 1).toShort()
                    val i2 = (baseVert + (r + 1) * cols + c).toShort()
                    val i3 = (baseVert + (r + 1) * cols + c + 1).toShort()
                    indices[outIdx++] = i0; indices[outIdx++] = i2; indices[outIdx++] = i1
                    indices[outIdx++] = i1; indices[outIdx++] = i2; indices[outIdx++] = i3
                }
            }

            val cx = side * V5_EYE_CENTER_X
            for (r in 0 until rows) {
                val v = r.toFloat() / (rows - 1)
                val alpha = v * (0.45f * PI.toFloat())
                val sinA = sin(alpha)
                val cosA = cos(alpha)

                for (c in 0 until cols) {
                    val u = c.toFloat() / (cols - 1)
                    val phi = u * (2f * PI.toFloat())
                    val cosP = cos(phi)
                    val sinP = sin(phi)

                    val lnx = sinA * cosP
                    val lny = sinA * sinP
                    val lnz = cosA

                    val lx = cx + lnx * V5_EYE_RADIUS
                    val ly = V5_EYE_CENTER_Y + lny * V5_EYE_RADIUS
                    val lz = V5_EYE_CENTER_Z + lnz * V5_EYE_RADIUS

                    val wPt = BlossomUpperBodyBuilder.headLocalToWorld(lx, ly, lz)
                    val wN = BlossomUpperBodyBuilder.headNormalToWorld(lnx, lny, lnz)

                    val irisR = sinA
                    val upperLidShadow = 1f - smoothStep(-0.02f, 0.44f, lny) * 0.28f
                    val lowerLidShadow = 1f - smoothStep(-0.26f, -0.62f, lny) * 0.08f
                    val cornerCanthusShadow = 1f - smoothStep(0.46f, 0.86f, abs(lnx)) * 0.14f
                    val eyeLidAo = (upperLidShadow * lowerLidShadow * cornerCanthusShadow).coerceIn(0.58f, 1f)

                    val idx = (baseVert + r * cols + c) * stride
                    data[idx] = wPt[0]; data[idx + 1] = wPt[1]; data[idx + 2] = wPt[2]
                    data[idx + 3] = wN[0]; data[idx + 4] = wN[1]; data[idx + 5] = wN[2]
                    data[idx + 6] = irisR
                    data[idx + 7] = phi / (2f * PI.toFloat())
                    data[idx + 8] = eyeLidAo
                    data[idx + 9] = lny * 0.5f + 0.5f
                }
            }
        }

        mesh.setIndices(indices)
        mesh.commitVertices()
        return mesh
    }
}
// AI Studio sync refresh 2026-12-22
