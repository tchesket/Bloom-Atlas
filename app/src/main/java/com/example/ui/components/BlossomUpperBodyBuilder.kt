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
 * High-resolution upper-body anatomical & facial geometry builders for Blossom v4.1:
 *  1. 10 Proportionate Relaxed 3D Fingers & Thumbs (exact outward CCW winding on both hands)
 *  2. Live-Deformable Soft Rounded Medium Breasts (exact outward CCW winding -> exact skin-tone
 *     match with body, natural supine teardrop contour, soft feathered areolae, rounded 3D nipples)
 *  3. Sculptural Realistic Feminine Head & Face (96x88 bottom-to-top outward CCW mesh -> seamless
 *     skin lighting & neck join, calm serene almond blue eyes, soft eyebrows, dainty nose & lips)
 *  4. Glossy Natural Sapphire-Blue 3D Eyes (calm relaxed gaze, upper eyelids grazing upper iris)
 *  5. Stylish Layered Dark-Brown / Soft-Black Pixie Haircut (dimensional crown + 24 sweeping locks)
 */
internal object BlossomUpperBodyBuilder {

    // Classical adult female head (1.14x scale -> naturally balanced shoulder-to-head oval proportion) resting elevated on ergonomic pillow
    const val HEAD_CENTER_Y = 6.42f
    val HEAD_CENTER_Z: Float = BlossomBodyBuilder.mattressSurfaceZ(HEAD_CENTER_Y) + 1.25f
    internal const val HEAD_SCALE = 1.14f
    // v84 craniofacial SDF head frame (+10% scale to match v83 head-to-body proportion & natural neck length)
    internal const val V84_HEAD_SCALE = HEAD_SCALE * 1.10f
    const val V84_HEAD_CENTER_Y = 6.39f
    val V84_HEAD_CENTER_Z: Float = BlossomBodyBuilder.mattressSurfaceZ(V84_HEAD_CENTER_Y) + 1.22f
    private const val HEAD_PITCH_RAD = 0.09f
    internal val COS_PITCH = cos(HEAD_PITCH_RAD)
    internal val SIN_PITCH = sin(HEAD_PITCH_RAD)

    // Natural closer-set chest patch with soft cleavage valley (|x| >= 0.065),
    // staying strictly inside the ribcage away from upper arms (|x| <= 1.35), and starting cleanly below the collarbone (y <= 4.53)
    const val BREAST_CENTER_AX = 0.59f
    const val BREAST_CENTER_Y = 3.68f
    const val BREAST_FOOTPRINT_R = 0.76f
    private const val BREAST_MEDIAL_R = 0.525f
    private const val BREAST_LATERAL_R = 0.76f
    private const val BREAST_VERTICAL_R = 0.85f
    const val BREAST_COLS = 64
    const val BREAST_ROWS = 60

    internal fun headLocalToWorld(lx: Float, ly: Float, lz: Float): FloatArray {
        val sx = lx * HEAD_SCALE
        val sy = ly * HEAD_SCALE
        val sz = lz * HEAD_SCALE
        val wy = HEAD_CENTER_Y + sy * COS_PITCH - sz * SIN_PITCH
        val wz = HEAD_CENTER_Z + sy * SIN_PITCH + sz * COS_PITCH
        return floatArrayOf(sx, wy, wz)
    }

    internal fun headWorldToLocal(wx: Float, wy: Float, wz: Float): FloatArray {
        val dy = wy - HEAD_CENTER_Y
        val dz = wz - HEAD_CENTER_Z
        val sy = dy * COS_PITCH + dz * SIN_PITCH
        val sz = -dy * SIN_PITCH + dz * COS_PITCH
        return floatArrayOf(wx / HEAD_SCALE, sy / HEAD_SCALE, sz / HEAD_SCALE)
    }

    internal fun v84HeadLocalToWorld(lx: Float, ly: Float, lz: Float): FloatArray {
        val sx = lx * V84_HEAD_SCALE
        val sy = ly * V84_HEAD_SCALE
        val sz = lz * V84_HEAD_SCALE
        val wy = V84_HEAD_CENTER_Y + sy * COS_PITCH - sz * SIN_PITCH
        val wz = V84_HEAD_CENTER_Z + sy * SIN_PITCH + sz * COS_PITCH
        return floatArrayOf(sx, wy, wz)
    }

    internal fun v84HeadWorldToLocal(wx: Float, wy: Float, wz: Float): FloatArray {
        val dy = wy - V84_HEAD_CENTER_Y
        val dz = wz - V84_HEAD_CENTER_Z
        val sy = dy * COS_PITCH + dz * SIN_PITCH
        val sz = -dy * SIN_PITCH + dz * COS_PITCH
        return floatArrayOf(wx / V84_HEAD_SCALE, sy / V84_HEAD_SCALE, sz / V84_HEAD_SCALE)
    }

    /** One-time adjustment to the restored Refined mesh, before the face rig is captured. */
    internal fun applyAstraFace(mesh: DynamicGlMesh) {
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        for (i in data.indices step stride) {
            val side = if (data[i] < 0f) -1f else 1f
            val ax = abs(data[i]) / V84_HEAD_SCALE
            if (ax !in 0.12f..0.60f) continue
            val dy = data[i + 1] - V84_HEAD_CENTER_Y
            val dz = data[i + 2] - V84_HEAD_CENTER_Z
            val y = (dy * COS_PITCH + dz * SIN_PITCH) / V84_HEAD_SCALE
            val z = (dz * COS_PITCH - dy * SIN_PITCH) / V84_HEAD_SCALE
            if (y !in -0.68f..-0.04f || z < 0.18f) continue

            // Keep the nose, lip seal, sockets and neck fixed. A broad cheek
            // highlight comes from the new surface slope, with no added blush.
            val front = smoothStep(0.18f, 0.54f, z) * smoothStep(0.12f, 0.23f, ax) *
                (1f - smoothStep(0.46f, 0.60f, ax))
            val xBell = (ax - 0.294f) / 0.144f
            val yBell = (y + 0.192f) / 0.111f
            val cheek = 0.016f * exp(-xBell * xBell - yBell * yBell) * front *
                smoothStep(-0.37f, -0.29f, y) * (1f - smoothStep(-0.10f, -0.04f, y))
            val jaw = 0.009f * smoothBell(y, -0.54f, -0.38f, 0.12f) *
                smoothStep(0.23f, 0.41f, ax) * smoothStep(0.18f, 0.40f, z)
            if (cheek == 0f && jaw == 0f) continue
            data[i] -= side * jaw * V84_HEAD_SCALE
            data[i + 1] -= cheek * V84_HEAD_SCALE * SIN_PITCH
            data[i + 2] += cheek * V84_HEAD_SCALE * COS_PITCH
            val normalZ = data[i + 5] * COS_PITCH - data[i + 4] * SIN_PITCH
            val nx = data[i + 3] + side * normalZ * 2f * cheek * xBell / 0.144f
            val slope = normalZ * 2f * cheek * yBell / 0.111f
            val ny = data[i + 4] + slope * COS_PITCH
            val nz = data[i + 5] + slope * SIN_PITCH
            val inv = 1f / sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            data[i + 3] = nx * inv
            data[i + 4] = ny * inv
            data[i + 5] = nz * inv
        }
        softenFaceProportions(data)
        mesh.commitVertices()
    }

    /** How far the nose tip rises (head-local). VulvaGlRenderer moves the nostril shading by the same amount. */
    internal const val NOSE_LIFT = 0.006f

    /**
     * Slimmer nose and a shorter, rounder chin. The mouth does not move, so the nose base must stay low: a long upper
     * lip over a short chin reads as a muzzle. Smooth displacement of a head-local point; zero at the eyes, the lips,
     * the ears and the neck join, so the lid, mouth and neck rigs keep their coordinates.
     */
    private fun faceProportionShift(x: Float, y: Float, z: Float, out: FloatArray) {
        val ax = abs(x)
        val nose = smoothStep(-0.02f, -0.225f, y) * smoothStep(-0.350f, -0.262f, y) *
            (1f - smoothStep(0.12f, 0.27f, ax)) * smoothStep(0.60f, 0.76f, z)
        val chinFront = smoothStep(0.16f, 0.46f, z)
        val chin = smoothStep(-0.515f, -0.655f, y) * chinFront
        val round = smoothStep(-0.515f, -0.605f, y) * smoothStep(-0.760f, -0.660f, y) * smoothStep(0.05f, 0.18f, ax) * chinFront
        out[0] = -0.13f * x * nose + (if (x < 0f) -1f else 1f) * 0.011f * round
        out[1] = NOSE_LIFT * nose + 0.023f * chin
        out[2] = 0f
    }

    private fun softenFaceProportions(data: FloatArray) {
        val p = FloatArray(3)
        val d = FloatArray(3)
        val j = FloatArray(9)
        val h = 0.002f
        for (i in data.indices step DynamicGlMesh.FLOATS_PER_VERTEX) {
            val dy = data[i + 1] - V84_HEAD_CENTER_Y
            val dz = data[i + 2] - V84_HEAD_CENTER_Z
            p[0] = data[i] / V84_HEAD_SCALE
            p[1] = (dy * COS_PITCH + dz * SIN_PITCH) / V84_HEAD_SCALE
            p[2] = (dz * COS_PITCH - dy * SIN_PITCH) / V84_HEAD_SCALE
            if (p[1] > -0.015f || p[2] < 0.155f) continue
            // Rows of the Jacobian, then its cofactors: they carry the normal through the bend.
            for (c in 0..2) {
                val keep = p[c]
                p[c] = keep + h
                faceProportionShift(p[0], p[1], p[2], d)
                for (r in 0..2) j[r * 3 + c] = d[r]
                p[c] = keep - h
                faceProportionShift(p[0], p[1], p[2], d)
                for (r in 0..2) j[r * 3 + c] = (j[r * 3 + c] - d[r]) / (2f * h) + if (r == c) 1f else 0f
                p[c] = keep
            }
            faceProportionShift(p[0], p[1], p[2], d)
            if (d[0] == 0f && d[1] == 0f && d[2] == 0f) continue
            val w = v84HeadLocalToWorld(p[0] + d[0], p[1] + d[1], p[2] + d[2])
            data[i] = w[0]
            data[i + 1] = w[1]
            data[i + 2] = w[2]
            val nx = data[i + 3]
            val ny = data[i + 4] * COS_PITCH + data[i + 5] * SIN_PITCH
            val nz = data[i + 5] * COS_PITCH - data[i + 4] * SIN_PITCH
            val n = headNormalToWorld(
                (j[4] * j[8] - j[5] * j[7]) * nx + (j[5] * j[6] - j[3] * j[8]) * ny + (j[3] * j[7] - j[4] * j[6]) * nz,
                (j[2] * j[7] - j[1] * j[8]) * nx + (j[0] * j[8] - j[2] * j[6]) * ny + (j[1] * j[6] - j[0] * j[7]) * nz,
                (j[1] * j[5] - j[2] * j[4]) * nx + (j[2] * j[3] - j[0] * j[5]) * ny + (j[0] * j[4] - j[1] * j[3]) * nz
            )
            data[i + 3] = n[0]
            data[i + 4] = n[1]
            data[i + 5] = n[2]
        }
    }

    internal fun headNormalToWorld(nx: Float, ny: Float, nz: Float): FloatArray {
        val wy = ny * COS_PITCH - nz * SIN_PITCH
        val wz = ny * SIN_PITCH + nz * COS_PITCH
        val len = sqrt(nx * nx + wy * wy + wz * wz).coerceAtLeast(1e-5f)
        return floatArrayOf(nx / len, wy / len, wz / len)
    }

    /**
     * Transforms a head-local point `(lx, ly, lz)` into live posed world space matching
     * [applyHeadTurn] exactly (used by 3D touch hit resolution for the lower mouth & chin).
     */
    internal fun transformHeadPoint(
        lx: Float,
        ly: Float,
        lz: Float,
        headTurn: Float,
        headPitch: Float = 0f,
        headRollOffset: Float = 0f,
        useV84Pivot: Boolean = false
    ): FloatArray {
        val wPt = if (useV84Pivot) v84HeadLocalToWorld(lx, ly, lz) else headLocalToWorld(lx, ly, lz)
        val turn = headTurn.coerceIn(-1f, 1f)
        val pitch = headPitch.coerceIn(-1f, 1f)
        val rollExtra = headRollOffset.coerceIn(-0.12f, 0.12f)
        if (abs(turn) < 1e-4f && abs(pitch) < 1e-4f && abs(rollExtra) < 1e-4f) {
            return wPt
        }
        val pivotY = if (useV84Pivot) V84_HEAD_CENTER_Y - 0.42f else HEAD_CENTER_Y - 0.18f
        val pivotZ = if (useV84Pivot) {
            BlossomCraniofacialV84Builder.neckAxisZAt(pivotY) + 0.04f
        } else {
            HEAD_CENTER_Z - 0.22f
        }
        val fullPitch = if (pitch >= 0f) pitch * 0.21f else pitch * 0.34f
        val fullYaw = turn * 0.488f
        val fullRoll = -turn * 0.068f + rollExtra

        val cp = cos(fullPitch); val sp = sin(fullPitch)
        val cy = cos(fullYaw); val sy = sin(fullYaw)
        val cr = cos(fullRoll); val sr = sin(fullRoll)

        val rx = wPt[0]
        val ry = wPt[1] - pivotY
        val rz = wPt[2] - pivotZ

        val x0 = rx
        val y0 = ry * cp - rz * sp
        val z0 = ry * sp + rz * cp

        val x1 = x0 * cy + z0 * sy
        val y1 = y0
        val z1 = -x0 * sy + z0 * cy

        val x2 = x1 * cr - y1 * sr
        val y2 = x1 * sr + y1 * cr
        return floatArrayOf(x2, pivotY + y2, pivotZ + z1)
    }

    internal data class BlossomFingerSpec(
        val rootAx: Float,
        val rootY: Float,
        val rootZ: Float,
        val length: Float,
        val rLat: Float,
        val rZ: Float,
        val yawOut: Float,
        val archLift: Float,
        val tipCurlDown: Float,
        val isThumb: Boolean = false
    )

    internal val BLOSSOM_FINGER_SPECS: List<BlossomFingerSpec> by lazy {
        val zPalm = BlossomBodyBuilder.mattressSurfaceZ(0.00f) + 0.185f
        // Graceful, proportionate slender adult feminine digits with natural arch & slight finger convergence
        listOf(
            BlossomFingerSpec(rootAx = 2.162f, rootY = 0.112f, rootZ = zPalm - 0.011f, length = 0.602f, rLat = 0.074f, rZ = 0.063f, yawOut = -0.41f, archLift = 0.009f, tipCurlDown = 0.010f, isThumb = true),
            BlossomFingerSpec(rootAx = 2.234f, rootY = -0.462f, rootZ = zPalm + 0.007f, length = 0.632f, rLat = 0.068f, rZ = 0.059f, yawOut = -0.036f, archLift = 0.012f, tipCurlDown = 0.014f),
            BlossomFingerSpec(rootAx = 2.370f, rootY = -0.500f, rootZ = zPalm + 0.010f, length = 0.702f, rLat = 0.070f, rZ = 0.061f, yawOut = 0.004f, archLift = 0.014f, tipCurlDown = 0.016f),
            BlossomFingerSpec(rootAx = 2.506f, rootY = -0.466f, rootZ = zPalm + 0.007f, length = 0.628f, rLat = 0.066f, rZ = 0.058f, yawOut = 0.042f, archLift = 0.012f, tipCurlDown = 0.015f),
            BlossomFingerSpec(rootAx = 2.634f, rootY = -0.412f, rootZ = zPalm + 0.002f, length = 0.505f, rLat = 0.059f, rZ = 0.052f, yawOut = 0.096f, archLift = 0.010f, tipCurlDown = 0.013f)
        )
    }

    /** How far the palm's little-finger edge narrows toward the knuckles, to meet the pinky's outer side. */
    private const val PINKY_EDGE_TAPER = 0.066f

    /** The Astra palm reaches further along the pinky, so its edge needs less narrowing to meet the finger. */
    private const val ASTRA_PINKY_REACH = 0.088f
    private const val ASTRA_PINKY_EDGE_TAPER = 0.030f
    /** Outer half-width of the index and little finger where they leave the palm, relative to the shaft. */
    private const val ASTRA_INDEX_EDGE = 1.05f
    private const val ASTRA_PINKY_EDGE = 0.90f

    /** Where the nail plate starts and ends along the digit: the Astra nail covers the outer half of the last joint. */
    private fun nailSpan(isThumb: Boolean, astra: Boolean): Pair<Float, Float> = when {
        astra && isThumb -> Pair(0.778f, 0.972f)
        astra -> Pair(0.804f, 0.976f)
        isThumb -> Pair(0.762f, 0.956f)
        else -> Pair(0.778f, 0.962f)
    }

    /** How far the Astra cuticle's corners sit beyond its middle, as a share of the digit's length. */
    private const val ASTRA_CUTICLE_CURVE = 0.032f
    private const val ASTRA_NAIL_TIP_CURVE = 0.010f

    const val PALM_COLS = 37
    const val PALM_ROWS = 22
    // Fine enough round and along each finger for the knuckles, joint creases and nail folds modelled below to show
    // (at 16 x 18 they fell between rows and the fingers read as smooth, faceted tubes).
    const val FINGER_COLS = 24
    const val FINGER_ROWS = 36
    const val NAIL_COLS = 10
    /** Her fingernails come first in the nails mesh, her toenails after them. */
    val FINGERNAIL_VERTS: Int by lazy { BLOSSOM_FINGER_SPECS.size * 2 * NAIL_COLS * NAIL_ROWS }
    const val NAIL_ROWS = 8

    // Precomputed finger cross-section trig & squircle tables (bit-identical to per-vertex evaluation)
    private val FINGER_COS_PHI = FloatArray(FINGER_COLS) { c ->
        cos((c.toFloat() / (FINGER_COLS - 1)) * (2f * PI.toFloat()))
    }
    private val FINGER_SIN_PHI = FloatArray(FINGER_COLS) { c ->
        sin((c.toFloat() / (FINGER_COLS - 1)) * (2f * PI.toFloat()))
    }
    private val FINGER_SQ_COS_PHI = FloatArray(FINGER_COLS) { c ->
        val cosPhi = FINGER_COS_PHI[c]
        val cSign = if (cosPhi >= 0f) 1f else -1f
        cSign * Math.pow(abs(cosPhi).toDouble().coerceAtLeast(1e-5), 0.92).toFloat()
    }
    private val FINGER_CAP_ANGLES_DEG = floatArrayOf(20f, 40f, 60f, 78f, 90f)

    // Precomputed static per-vertex nail cross-section & material tables (bit-identical to per-frame trig/pow)
    private class StaticNailTable(isThumb: Boolean, astra: Boolean = false) {
        val rowS = FloatArray(NAIL_ROWS)
        // Per vertex, because the Astra cuticle and free edge curve across the plate.
        val along = FloatArray(NAIL_ROWS * NAIL_COLS)
        val radScale = FloatArray(NAIL_ROWS * NAIL_COLS)
        val radialW = FloatArray(NAIL_ROWS * NAIL_COLS)
        val fwdW = FloatArray(NAIL_ROWS * NAIL_COLS)
        val shaftFlat = FloatArray(NAIL_ROWS * NAIL_COLS)
        val cosPhi = FloatArray(NAIL_ROWS * NAIL_COLS)
        val sinPhi = FloatArray(NAIL_ROWS * NAIL_COLS)
        val shapedCos = FloatArray(NAIL_ROWS * NAIL_COLS)
        val plateLift = FloatArray(NAIL_ROWS * NAIL_COLS)
        val nailAo = FloatArray(NAIL_ROWS * NAIL_COLS)
        val vAttr = FloatArray(NAIL_ROWS * NAIL_COLS)
        val uAttr = FloatArray(NAIL_ROWS * NAIL_COLS)

        init {
            val nailArcHalf = (if (astra) (if (isThumb) 0.300f else 0.272f) else if (isThumb) 0.335f else 0.285f) * PI.toFloat()
            val (nailStart, nailEnd) = nailSpan(isThumb, astra)
            for (r in 0 until NAIL_ROWS) {
                val v = r.toFloat() / (NAIL_ROWS - 1)
                rowS[r] = nailStart + v * (nailEnd - nailStart)
                // Graceful slightly tapered oval-almond nail plate silhouette (snug cuticle base -> gentle free-edge taper)
                val vCentered = v * 2f - 1f
                val cuticleNarrow = 1f - 0.14f * (1f - smoothStep(0f, 0.26f, v))
                val tipTaper = 1f - (if (astra) 0.08f else 0.20f) * smoothStep(0.66f, 1.0f, v)
                val almondWidth = sqrt((1f - vCentered * vCentered * 0.36f).coerceAtLeast(0.30f)) * cuticleNarrow * tipTaper
                val sinV = sin(v * PI.toFloat()).coerceAtLeast(0.14f)
                val longArch = sin(v * PI.toFloat())
                val cutAo = 0.16f * (1f - smoothStep(0f, 0.22f, v))
                for (c in 0 until NAIL_COLS) {
                    val u = c.toFloat() / (NAIL_COLS - 1)
                    val uCentered = u * 2f - 1f
                    val s = rowS[r] + (if (astra) uCentered * uCentered *
                        (ASTRA_CUTICLE_CURVE * (1f - v) * (1f - v) - ASTRA_NAIL_TIP_CURVE * v * v) else 0f)
                    val (scale, tipAngle) = fingerRadiusProfile(s, isThumb, astra)
                    val sectionW = smoothStep(0.08f, 0.24f, s) * (1f - smoothStep(0.84f, 0.96f, s))
                    val phi = (PI.toFloat() * 0.5f) - uCentered * nailArcHalf * almondWidth
                    val cp = cos(phi)
                    val sp = sin(phi)
                    val cSign = if (cp >= 0f) 1f else -1f
                    val sqCos = cSign * Math.pow(abs(cp).toDouble().coerceAtLeast(1e-5), 0.92).toFloat()
                    val idx = r * NAIL_COLS + c
                    along[idx] = s - rowS[r]
                    radScale[idx] = scale
                    radialW[idx] = cos(tipAngle * 0.58f)
                    fwdW[idx] = sin(tipAngle * 0.58f)
                    shaftFlat[idx] = 1f - 0.052f * sectionW * (1f - smoothStep(0.72f, 0.86f, s))
                    cosPhi[idx] = cp
                    sinPhi[idx] = sp
                    shapedCos[idx] = cp * (1f - 0.36f * sectionW) + sqCos * (0.36f * sectionW)
                    val cArch = cos(uCentered * PI.toFloat() * 0.46f)
                    val edgeBevel = sinV * cArch
                    plateLift[idx] = 0.0036f * (0.36f + 0.50f * edgeBevel + 0.22f * longArch * cArch)
                    nailAo[idx] = (0.85f + 0.15f * cos(uCentered * PI.toFloat() * 0.45f) - cutAo).coerceIn(0.60f, 1f)
                    vAttr[idx] = v
                    uAttr[idx] = u
                }
            }
        }
    }

    private val NAIL_TABLE_THUMB by lazy { StaticNailTable(isThumb = true) }
    private val NAIL_TABLE_FINGER by lazy { StaticNailTable(isThumb = false) }
    private val ASTRA_NAIL_TABLE_THUMB by lazy { StaticNailTable(isThumb = true, astra = true) }
    private val ASTRA_NAIL_TABLE_FINGER by lazy { StaticNailTable(isThumb = false, astra = true) }

    // Per-thread cache of rest-hand-space finger & fingernail geometry keyed by (flex, floorClampW).
    // Eliminates ~4,500 body-SDF normal evaluations + spine integrations per frame whenever finger flex is steady!
    private class FingerAndNailRestCache {
        val totalFingers = 10
        val fingerVertsPerDigit = FINGER_COLS * FINGER_ROWS
        val nailVertsPerDigit = NAIL_COLS * NAIL_ROWS
        val fingerStrideFloats = fingerVertsPerDigit * DynamicGlMesh.FLOATS_PER_VERTEX
        val nailStrideFloats = nailVertsPerDigit * DynamicGlMesh.FLOATS_PER_VERTEX
        val fingerRestData = FloatArray(totalFingers * fingerStrideFloats)
        val nailRestData = FloatArray(totalFingers * nailStrideFloats)
        val fingerValid = BooleanArray(totalFingers)
        val astraFinger = BooleanArray(totalFingers)
        val nailValid = BooleanArray(totalFingers)
        val astraNail = BooleanArray(totalFingers)
        val lastFingerFlex = arrayOfNulls<BlossomArmIkRig.FingerFlexPose>(totalFingers)
        val lastFingerFloorClampW = FloatArray(totalFingers) { Float.NaN }
        val lastNailFlex = arrayOfNulls<BlossomArmIkRig.FingerFlexPose>(totalFingers)
        val resolvedFlex = arrayOfNulls<BlossomArmIkRig.FingerFlexPose>(totalFingers)
        val tmp6 = FloatArray(6)
    }

    private val handRestCacheLocal = object : ThreadLocal<FingerAndNailRestCache>() {
        override fun initialValue(): FingerAndNailRestCache = FingerAndNailRestCache()
    }

    internal data class ArticulatedFingerSpine(
        val cx: Float,
        val cy: Float,
        val cz: Float,
        val tanX: Float,
        val tanY: Float,
        val tanZ: Float,
        val latX: Float,
        val latY: Float,
        val latZ: Float,
        val dorsX: Float,
        val dorsY: Float,
        val dorsZ: Float
    )

    /**
     * Evaluates a realistic hinged phalanx skeleton in rest hand space:
     *  - Fingers: 3 straight rigid phalanx bones meeting at crisp MCP (s=0.12), PIP (s=0.48), and DIP (s=0.75) knuckles
     *  - Thumb: 2 straight rigid phalanx bones (CMC/MCP @ s=0.14, IP @ s=0.58) with true opposable pronation roll (~42-56 deg)
     *    so the thumbpad opposes naturally toward the fingers and the thumbnail sits dorso-medially!
     */
    internal fun evaluateArticulatedFingerSpine(
        spec: BlossomFingerSpec,
        side: Float,
        s: Float,
        flex: BlossomArmIkRig.FingerFlexPose
    ): ArticulatedFingerSpine {
        val effectiveYaw = spec.yawOut + flex.splayRad
        val fwdX = side * sin(effectiveYaw)
        val fwdY = -cos(effectiveYaw)
        val baseLatX = side * cos(effectiveYaw)
        val baseLatY = sin(effectiveYaw)

        // Thumb naturally pronates (opposes) around its long axis so its pad faces inward toward the index finger
        val thumbRoll = if (spec.isThumb) flex.rollRad else 0f
        // Moderate opposition flexion plane so thumb curves gently anteriorly/medially without folding sideways into palm
        val flexPlaneRoll = if (spec.isThumb) thumbRoll * 0.28f else 0f
        val cFP = cos(flexPlaneRoll)
        val sFP = sin(flexPlaneRoll)
        // Flexion "down" direction in rest hand space (for fingers: (0,0,-1); for thumb: tilted medially-inward!)
        val flexDownX = baseLatX * sFP
        val flexDownY = baseLatY * sFP
        val flexDownZ = -cFP
        // Orthogonal dorsal axis in the flexion plane
        val flexUpX = -flexDownX
        val flexUpY = -flexDownY
        val flexUpZ = -flexDownZ
        // Orthogonal lateral axis perpendicular to the flexion plane
        val flexLatX = baseLatX * cFP
        val flexLatY = baseLatY * cFP
        val flexLatZ = sFP

        fun jointPitchAt(u: Float): Float {
            return if (spec.isThumb) {
                val cmcW = smoothStep(0.08f, 0.22f, u)
                val ipW = smoothStep(0.51f, 0.65f, u)
                flex.mcpFlexRad * cmcW + flex.pipFlexRad * ipW
            } else {
                // Crisp narrow hinge windows -> straight rigid proximal, middle, & distal phalanx bones!
                val mcpW = smoothStep(0.07f, 0.17f, u)
                val pipW = smoothStep(0.43f, 0.53f, u)
                val dipW = smoothStep(0.70f, 0.80f, u)
                flex.mcpFlexRad * mcpW + flex.pipFlexRad * pipW + flex.dipFlexRad * dipW
            }
        }

        // Integrate rigid-phalanx spine with fine steps so crisp hinges stay accurate
        val alongRoot = if (spec.isThumb) -0.105f else -0.125f
        val totalLen = spec.length - alongRoot
        val steps = 24
        val ds = s / steps

        var cx = side * spec.rootAx + fwdX * alongRoot
        var cy = spec.rootY + fwdY * alongRoot
        var cz = spec.rootZ
        for (k in 0 until steps) {
            val sMid = (k + 0.5f) * ds
            val pitch = jointPitchAt(sMid)
            val segLen = totalLen * ds
            val cosP = cos(pitch)
            val sinP = sin(pitch)
            cx += (fwdX * cosP + flexDownX * sinP) * segLen
            cy += (fwdY * cosP + flexDownY * sinP) * segLen
            cz += (flexDownZ * sinP) * segLen
        }

        // Exact orthonormal (tan, lat, dors) frame at parameter s
        val pitchAtS = jointPitchAt(s)
        val cosP = cos(pitchAtS)
        val sinP = sin(pitchAtS)

        val tanX = fwdX * cosP + flexDownX * sinP
        val tanY = fwdY * cosP + flexDownY * sinP
        val tanZ = flexDownZ * sinP

        val unrolledDorsX = flexUpX * cosP + fwdX * sinP
        val unrolledDorsY = flexUpY * cosP + fwdY * sinP
        val unrolledDorsZ = flexUpZ * cosP

        // Remaining axial pronation roll on the thumb so thumbnail faces dorso-medially and pad opposes the fingers
        val remRoll = thumbRoll - flexPlaneRoll
        val cR = cos(remRoll)
        val sR = sin(remRoll)
        val latX = flexLatX * cR + unrolledDorsX * sR
        val latY = flexLatY * cR + unrolledDorsY * sR
        val latZ = flexLatZ * cR + unrolledDorsZ * sR
        val dorsX = unrolledDorsX * cR - flexLatX * sR
        val dorsY = unrolledDorsY * cR - flexLatY * sR
        val dorsZ = unrolledDorsZ * cR - flexLatZ * sR

        val restArchScale = 1f - smoothStep(0f, 0.45f, abs(flex.pipFlexRad) + abs(flex.mcpFlexRad)) * 0.72f
        val restArchZ = (spec.archLift * sin(s * PI.toFloat()) - spec.tipCurlDown * smoothStep(0.36f, 1.0f, s)) * restArchScale
        val medialCurve = if (spec.isThumb) {
            0.018f * smoothStep(0.28f, 1.0f, s)
        } else {
            -0.010f * smoothStep(0.32f, 1.0f, s)
        }

        cx += baseLatX * medialCurve
        cy += baseLatY * medialCurve
        cz += restArchZ

        return ArticulatedFingerSpine(
            cx = cx, cy = cy, cz = cz,
            tanX = tanX, tanY = tanY, tanZ = tanZ,
            latX = latX, latY = latY, latZ = latZ,
            dorsX = dorsX, dorsY = dorsY, dorsZ = dorsZ
        )
    }

    private fun fingerTipStartS(isThumb: Boolean): Float = if (isThumb) 0.905f else 0.915f

    internal fun fingerRowParameterS(r: Int, rows: Int, isThumb: Boolean): Float {
        val tipStart = fingerTipStartS(isThumb)
        val shaftLastRow = rows - 6 // 5 smooth hemisphere cap rings across the rounded fingertip
        if (r <= shaftLastRow) {
            return (r.toFloat() / shaftLastRow) * tipStart
        }
        val deg = FINGER_CAP_ANGLES_DEG[(r - shaftLastRow - 1).coerceIn(0, FINGER_CAP_ANGLES_DEG.lastIndex)]
        val rad = deg * (PI.toFloat() / 180f)
        return tipStart + sin(rad) * (1f - tipStart)
    }

    internal fun fingerRadiusProfile(s: Float, isThumb: Boolean = false, astra: Boolean = false): Pair<Float, Float> {
        // True plump hemispherical rounded human fingertip dome (never pointy/cone-tipped!)
        val tipStart = fingerTipStartS(isThumb)
        val tipAngle: Float
        val tipScale: Float
        if (s <= tipStart) {
            tipAngle = 0f
            tipScale = 1f
        } else {
            val uCap = ((s - tipStart) / (1f - tipStart)).coerceIn(0f, 1f)
            tipAngle = kotlin.math.asin(uCap)
            tipScale = sqrt((1f - uCap * uCap).coerceAtLeast(0f)).coerceAtLeast(0.012f)
        }

        // Gently tuck the buried proximal open ring (s < 0.10) inward so the finger root stays
        // 100% enclosed inside the palm shell from every front, side, and oblique angle while
        // keeping full natural knuckle-web flare where each digit emerges (s ~ 0.12..0.24).
        val rootCapTuck = 0.72f + 0.28f * smoothStep(0.0f, 0.10f, s)
        val rootFlare = if (isThumb) {
            (1f + 0.32f * (1f - smoothStep(0.09f, 0.42f, s))) * rootCapTuck
        } else {
            (1f + 0.16f * (1f - smoothStep(0f, 0.22f, s))) * rootCapTuck
        }
        val distalTaper = 1f - (if (isThumb) 0.180f else 0.245f) * smoothStep(0.14f, 0.88f, s)
        val jointProfile = if (astra) {
            // Low, broad joints on nearly straight shafts. Each swelling spans the whole
            // knuckle, so the outline does not read as a string of beads.
            if (isThumb) {
                (1f - 0.022f * exp(-((s - 0.36f) / 0.115f).let { it * it })) *
                    (1f + 0.046f * exp(-((s - 0.58f) / 0.078f).let { it * it })) *
                    (1f + 0.082f * exp(-((s - 0.83f) / 0.105f).let { it * it }))
            } else {
                (1f - 0.022f * exp(-((s - 0.30f) / 0.100f).let { it * it })) *
                    (1f - 0.020f * exp(-((s - 0.63f) / 0.070f).let { it * it })) *
                    (1f + 0.046f * exp(-((s - 0.48f) / 0.070f).let { it * it })) *
                    (1f + 0.024f * exp(-((s - 0.75f) / 0.055f).let { it * it })) *
                    (1f + 0.074f * exp(-((s - 0.865f) / 0.090f).let { it * it }))
            }
        } else if (isThumb) {
            // Sculpted thumb IP condyle at s=0.58 + sleek proximal phalanx waist + plump opposable thumbpad
            val proxWaist = 1f - 0.056f * exp(-((s - 0.36f) / 0.088f).let { it * it })
            val ipJoint = 1f + 0.106f * exp(-((s - 0.58f) / 0.054f).let { it * it })
            val padFull = 1f + 0.082f * exp(-((s - 0.83f) / 0.105f).let { it * it })
            proxWaist * ipJoint * padFull
        } else {
            // Slender feminine phalanx waisting between knuckles + crisp PIP (s=0.48) & DIP (s=0.75) condyles + teardrop pad
            val proxWaist = 1f - 0.068f * exp(-((s - 0.30f) / 0.076f).let { it * it })
            val midWaist = 1f - 0.058f * exp(-((s - 0.62f) / 0.060f).let { it * it })
            val pipJoint = 1f + 0.118f * exp(-((s - 0.48f) / 0.044f).let { it * it })
            val dipJoint = 1f + 0.084f * exp(-((s - 0.75f) / 0.042f).let { it * it })
            val padFull = 1f + 0.080f * exp(-((s - 0.865f) / 0.085f).let { it * it })
            proxWaist * midWaist * pipJoint * dipJoint * padFull
        }
        return Pair(rootFlare * distalTaper * jointProfile * tipScale, tipAngle)
    }

    // -------------------------------------------------------------------------
    // 1A. HIGH-RESOLUTION SCULPTED PARAMETRIC PALMS (37x22 PER HAND, OUTWARD CCW)
    //     Replaces coarse voxelized SDF palm lumps with flat anatomical dorsum,
    //     4 delicate MCP knuckles, concave palmar cup, thenar/hypothenar pads,
    //     and seamless wrist-collar blending!
    // -------------------------------------------------------------------------
    private class PalmRestCache(
        val restData: FloatArray,
        val sides: FloatArray,
        val wristBlend: FloatArray
    )

    private val palmRestCache: PalmRestCache by lazy { buildPalmRestCache(relaxedKnuckleOutline = false) }
    private val palmRestCacheRelaxed: PalmRestCache by lazy { buildPalmRestCache(relaxedKnuckleOutline = true) }

    private val astraPalm by lazy { buildPalmRestCache(astra = true) }
    private val astraRelaxedPalm by lazy { buildPalmRestCache(relaxedKnuckleOutline = true, astra = true) }

    private fun buildPalmRestCache(relaxedKnuckleOutline: Boolean = false, astra: Boolean = false): PalmRestCache {
        val cols = PALM_COLS
        val rows = PALM_ROWS
        val vertsPerPalm = cols * rows
        val totalVerts = vertsPerPalm * 2
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val restData = FloatArray(totalVerts * stride)
        val sideArr = FloatArray(totalVerts)
        val wristBlendArr = FloatArray(totalVerts)

        val zWrist = BlossomBodyBuilder.mattressSurfaceZ(0.42f) + 0.195f
        val zPalm = BlossomBodyBuilder.mattressSurfaceZ(0.00f) + 0.185f
        val floorZ = BlossomBodyBuilder.MATTRESS_TOP_Z + 0.015f
        val sides = floatArrayOf(-1f, +1f)
        val sideBuf = FloatArray(vertsPerPalm * stride)
        // Position the metacarpal heads under the actual four finger roots.
        // Use the same transverse spacing for the web valleys on both hands.
        val fingers = BLOSSOM_FINGER_SPECS.filterNot { it.isThumb }
        val knuckleX = FloatArray(fingers.size) { fingers[it].rootAx }
        val webX = FloatArray(fingers.size - 1) { (knuckleX[it] + knuckleX[it + 1]) * 0.5f }

        for ((handIdx, side) in sides.withIndex()) {
            val baseVert = handIdx * vertsPerPalm
            for (r in 0 until rows) {
                val s = r.toFloat() / (rows - 1)
                val capT = smoothStep(0.84f, 1.0f, s)
                val capAngle = capT * (PI.toFloat() * 0.5f)
                val capScale = cos(capAngle).coerceAtLeast(0.03f)
                val wristTuck = 0.955f + 0.045f * smoothStep(0.0f, 0.12f, s)

                val cxAx = 2.345f + 0.095f * smoothStep(0.0f, 0.85f, s)
                val cyBase = 0.48f - s * 1.035f
                val czBase = zWrist * (1f - s) + (zPalm + 0.004f) * s

                // Proportionate adult feminine palm silhouette (wrist locked flush to forearm -> fuller natural metacarpal fan -> rounded knuckle web)
                val wristPinch = 0.001f * exp(-((s - 0.12f) / 0.10f).let { it * it })
                val relaxedDistalTaper = if (relaxedKnuckleOutline) 0.014f * smoothStep(0.62f, 0.94f, s) else 0f
                val halfW = (0.228f + wristPinch + 0.077f * smoothStep(0.14f, 0.72f, s) - (0.026f + relaxedDistalTaper) * smoothStep(0.72f, 0.94f, s)) * wristTuck * capScale
                val halfZ = (0.162f - 0.038f * smoothStep(0.04f, 0.44f, s) - 0.016f * smoothStep(0.56f, 0.90f, s)) * wristTuck * capScale
                val flatMix = smoothStep(0.16f, 0.46f, s)

                for (c in 0 until cols) {
                    val u = c.toFloat() / (cols - 1)
                    val phi = u * (2f * PI.toFloat())
                    val cosPhi = cos(phi)
                    val sinPhi = sin(phi)

                    val cSign = if (cosPhi >= 0f) 1f else -1f
                    val sSign = if (sinPhi >= 0f) 1f else -1f
                    val sqExpW = if (relaxedKnuckleOutline) 0.90 + 0.07 * smoothStep(0.50f, 0.88f, s) else 0.90
                    val sqW = cSign * Math.pow(abs(cosPhi).toDouble().coerceAtLeast(1e-5), sqExpW).toFloat()
                    val sqZ = sSign * Math.pow(abs(sinPhi).toDouble().coerceAtLeast(1e-5), 0.91).toFloat()
                    val latShape = cosPhi * (1f - flatMix) + sqW * flatMix
                    val zShape = sinPhi * (1f - flatMix) + sqZ * flatMix

                    var localLat = halfW * latShape
                    var localZ = halfZ * zShape
                    val palmEnv = (1f - capT) * smoothStep(0.04f, 0.22f, s)

                    // 1. Natural curved distal MCP knuckle arch aligned cleanly with index-middle-ring-pinky roots (zero pinky notch!)
                    val archDist = cosPhi + 0.18f
                    val baseKnuckleSlantY = (0.018f * archDist * archDist + 0.014f * cosPhi + 0.046f * smoothStep(0.25f, 0.95f, cosPhi)) *
                        smoothStep(0.46f, 0.94f, s)
                    val relaxedKnuckleRoundY = if (relaxedKnuckleOutline) {
                        val distalEnv = smoothStep(0.50f, 0.95f, s)
                        // Softens the straight distal palm edge across the MCP row into a graceful convex arch
                        (0.024f * smoothStep(0.12f, 0.94f, cosPhi) +
                            0.016f * smoothStep(-0.18f, -0.94f, cosPhi)) * distalEnv
                    } else 0f
                    // Carry the little-finger side on past the pinky's first ring, as the palm does under the
                    // other three. It used to close level with that ring and leave the finger's open end showing.
                    val pinkyReach = if (astra) ASTRA_PINKY_REACH * smoothStep(0.52f, 0.88f, s) * smoothStep(0.16f, 0.86f, cosPhi) else 0f
                    val knuckleSlantY = baseKnuckleSlantY + relaxedKnuckleRoundY - pinkyReach
                    if (relaxedKnuckleOutline) {
                        // Gentle transverse metacarpal arch softening the back-of-hand silhouette near the knuckles
                        localZ += 0.008f * (1f - cosPhi * cosPhi) * smoothStep(0.50f, 0.88f, s) * (1f - capT)
                    }

                    // 2. v67.0 Refined fleshy Thenar Eminence + smooth 1st interosseous (thumb-to-index) web bridge & subtle carpal heel
                    val thenarS = exp(-((s - 0.35f) / 0.20f).let { it * it })
                    val thenarRad = smoothStep(-0.06f, -0.84f, cosPhi)
                    val thenarPalmar = smoothStep(0.12f, -0.78f, sinPhi)
                    val thumbWebS = exp(-((s - 0.62f) / 0.17f).let { it * it })
                    val thumbWebRad = smoothStep(-0.30f, -0.92f, cosPhi)
                    val thumbWebBridge = thumbWebS * thumbWebRad * palmEnv
                    localLat -= (0.055f * thenarS * thenarRad + 0.029f * thumbWebS * thumbWebRad) * palmEnv
                    localZ -= 0.039f * thenarS * thenarRad * thenarPalmar * palmEnv
                    // Gentle dorsal hollow over the 1st dorsal interosseous web + subtle dorsal ulnar styloid accent at wrist
                    localZ -= 0.0052f * thumbWebBridge * smoothStep(0.12f, 0.85f, sinPhi)
                    val ulnarStyloid = exp(-((s - 0.09f) / 0.065f).let { it * it }) *
                        smoothStep(0.45f, 0.92f, cosPhi) * smoothStep(0.05f, 0.78f, sinPhi)
                    localZ += 0.0055f * ulnarStyloid
                    localLat += 0.0045f * ulnarStyloid
                    // Sweep the ulnar edge inward above the shorter fifth metacarpal.
                    localLat -= 0.022f * smoothBell(s, 0.39f, 0.70f, 0.20f) * smoothStep(0.18f, 0.96f, cosPhi)
                    // Then run it on into the pinky's outer side: it stood ~5 mm proud of the pinky where the finger
                    // starts and dropped inside it a little further on, a ledge at the pinky's root.
                    val edgeTaper = if (astra) ASTRA_PINKY_EDGE_TAPER else PINKY_EDGE_TAPER
                    localLat -= edgeTaper * smoothStep(0.60f, 0.86f, s) * smoothStep(0.40f, 0.95f, cosPhi)
                    if (astra) {
                        localLat -= 0.016f * smoothBell(s, 0.55f, 0.68f, 0.14f) * smoothStep(0.30f, 0.95f, cosPhi)
                        // Meet the outer sides of the pinky and index finger along their length, not at an angle.
                        localLat -= 0.0305f * exp(-((s - 0.753f) / 0.073f).let { it * it }) * smoothStep(0.40f, 0.95f, cosPhi)
                        localLat += 0.018f * exp(-((s - 0.765f) / 0.058f).let { it * it }) * smoothStep(-0.35f, -0.95f, cosPhi)
                    }

                    // 3. Sculpted Hypothenar heel pad (ulnar-palmar border) & distal metacarpal ball
                    val hypoS = exp(-((s - 0.40f) / 0.22f).let { it * it })
                    val hypoUlnar = smoothStep(0.16f, 0.84f, cosPhi) * smoothStep(0.05f, -0.75f, sinPhi)
                    val distalBall = exp(-((s - 0.78f) / 0.11f).let { it * it }) * smoothStep(-0.10f, -0.82f, sinPhi) *
                        (1f - smoothStep(0.75f, 1.0f, abs(cosPhi)))
                    localZ -= (0.019f * hypoS * hypoUlnar + 0.017f * distalBall) * palmEnv

                    // 4. Refined concave palmar hollow framed between thenar, hypothenar, and metacarpal ball
                    val palmCup = exp(-((s - 0.55f) / 0.18f).let { it * it }) *
                        exp(-(cosPhi / 0.44f).let { it * it }) *
                        smoothStep(-0.22f, -0.88f, sinPhi)
                    localZ += 0.012f * palmCup * palmEnv

                    // 5. v71.0 Sculpted back of hand (dorsum) with 4 delicate MCP knuckles, scalloped interdigital valleys & dorsal metacarpal extensor tendons
                    val dorsMask = smoothStep(0.22f, 0.88f, sinPhi) * palmEnv
                    var dorsalTendonRidge = 0f
                    val handX = cxAx + localLat
                    val distal = exp(-((s - 0.865f) / 0.095f).let { it * it })
                    var webInset = 0f
                    for (mid in webX) {
                        val valley = exp(-((handX - mid) / 0.040f).let { it * it })
                        webInset += valley * distal
                    }
                    val interdigitalValley = webInset * palmEnv
                    if (dorsMask > 0.001f) {
                        val tendonSpan = smoothBell(s, 0.26f, 0.76f, 0.16f)
                        var knuckleLift = 0f
                        for (i in knuckleX.indices) {
                            val dx = (handX - knuckleX[i]) / 0.064f
                            val dy = (cyBase + knuckleSlantY - fingers[i].rootY - 0.093f) / 0.106f
                            knuckleLift += exp(-(dx * dx + dy * dy))
                            val ray = (knuckleX[i] - 2.44f) * (0.52f + 0.48f * smoothStep(0.18f, 0.82f, s))
                            dorsalTendonRidge += exp(-((localLat - ray) / 0.036f).let { it * it }) * tendonSpan
                        }
                        // Round 11: knuckles and extensor tendons a little prouder, so the back of the hand is not a smooth mitt.
                        localZ += (0.037f * knuckleLift + 0.016f * dorsalTendonRidge -
                            0.012f * interdigitalValley - 0.009f * smoothStep(0.22f, 0.72f, s)) * dorsMask
                    }

                    val palmarFace = smoothStep(-0.18f, -0.82f, sinPhi) * palmEnv
                    val thenarCrease = exp(-((s - (0.32f + 0.26f * (cosPhi + 0.46f).coerceIn(0f, 1f))) / 0.032f).let { it * it }) *
                        smoothStep(0.12f, -0.58f, cosPhi) * palmarFace
                    val headCrease = exp(-((s - (0.56f - 0.05f * cosPhi)) / 0.030f).let { it * it }) *
                        (1f - smoothStep(0.54f, 0.90f, abs(cosPhi + 0.08f))) * palmarFace
                    val heartCrease = exp(-((s - (0.69f - 0.07f * cosPhi)) / 0.028f).let { it * it }) *
                        smoothStep(-0.42f, 0.24f, cosPhi) * (1f - smoothStep(0.68f, 0.94f, cosPhi)) * palmarFace
                    localZ += (0.0022f * thenarCrease + 0.0018f * headCrease + 0.0018f * heartCrease)

                    val px = side * (cxAx + localLat)
                    var py = cyBase + knuckleSlantY + 0.039f * webInset
                    if (astra) {
                        // Taper the palm before the finger shafts emerge. Keep the
                        // webs proximal to the knuckles and arch the little-finger edge.
                        val taper = smoothStep(0.68f, 0.91f, s)
                        localZ *= 1f - 0.235f * taper
                        py += taper * (0.016f + 0.012f * smoothStep(0.1f, 0.85f, cosPhi))
                        py += 0.012f * webInset
                    }
                    var pz = czBase + localZ
                    if (pz < floorZ) pz = floorZ

                    val palmCreaseAo = 0.095f * thenarCrease + 0.075f * headCrease + 0.075f * heartCrease
                    val tendonFlankAo = (0.032f * (1f - dorsalTendonRidge.coerceIn(0f, 1f)) *
                        smoothBell(s, 0.24f, 0.72f, 0.10f) * (1f - smoothStep(0.55f, 0.88f, abs(cosPhi))) * dorsMask)

                    val palmAo = (1f - 0.15f * palmCup - 0.08f * smoothStep(0.20f, 0.90f, -sinPhi) -
                        0.082f * interdigitalValley * dorsMask - 0.054f * thumbWebBridge * smoothStep(0.05f, 0.80f, sinPhi) -
                        palmCreaseAo - tendonFlankAo).coerceIn(0.66f, 1f)
                    val palmWarmHeel = (thenarS * thenarRad * thenarPalmar + hypoS * hypoUlnar * 0.75f + distalBall * 0.65f) * palmEnv * 0.062f
                    val palmPigment = (0.042f + 0.048f * smoothStep(0.30f, 0.90f, sinPhi) * smoothStep(0.64f, 0.86f, s) +
                        palmWarmHeel).coerceIn(0f, 0.26f)

                    val lIdx = (r * cols + c) * stride
                    sideBuf[lIdx] = px
                    sideBuf[lIdx + 1] = py
                    sideBuf[lIdx + 2] = pz
                    sideBuf[lIdx + 6] = 0.0f // skin
                    sideBuf[lIdx + 7] = 0.042f // satin skin sheen
                    sideBuf[lIdx + 8] = palmAo
                    sideBuf[lIdx + 9] = palmPigment

                    val globalVert = baseVert + r * cols + c
                    sideArr[globalVert] = side
                    // Match exact wrist blend window of BlossomArmIkRig (WRIST_Y +- 0.28) so wrist collar NEVER separates!
                    wristBlendArr[globalVert] = smoothStep(BlossomArmIkRig.WRIST_Y + 0.28f, BlossomArmIkRig.WRIST_Y - 0.28f, py)
                }
            }

            // Compute smooth wrapped normals (dP/dc x dP/dr is outward for side=+1, inward for side=-1)
            val flipSign = if (side < 0f) -1f else 1f
            for (r in 0 until rows) {
                val rPrev = max(0, r - 1)
                val rNext = min(rows - 1, r + 1)
                val s = r.toFloat() / (rows - 1)
                val wristNormBlend = 1f - smoothStep(0.08f, 0.31f, s)
                for (c in 0 until cols) {
                    val cPrev = if (c == 0) cols - 2 else c - 1
                    val cNext = if (c == cols - 1) 1 else c + 1
                    val iL = (r * cols + cPrev) * stride
                    val iR = (r * cols + cNext) * stride
                    val iD = (rPrev * cols + c) * stride
                    val iU = (rNext * cols + c) * stride

                    val tx = sideBuf[iR] - sideBuf[iL]
                    val ty = sideBuf[iR + 1] - sideBuf[iL + 1]
                    val tz = sideBuf[iR + 2] - sideBuf[iL + 2]
                    val bx = sideBuf[iU] - sideBuf[iD]
                    val by = sideBuf[iU + 1] - sideBuf[iD + 1]
                    val bz = sideBuf[iU + 2] - sideBuf[iD + 2]

                    var nx = (ty * bz - tz * by) * flipSign
                    var ny = (tz * bx - tx * bz) * flipSign
                    var nz = (tx * by - ty * bx) * flipSign
                    val len = sqrt(nx * nx + ny * ny + nz * nz)
                    if (len > 1e-5f) {
                        nx /= len; ny /= len; nz /= len
                    } else {
                        nx = 0f; ny = -1f; nz = 0f
                    }

                    val lIdx = (r * cols + c) * stride
                    if (wristNormBlend > 0.001f) {
                        val sdfN = BlossomSdfBodyBuilder.evaluateBodyNormal(sideBuf[lIdx], sideBuf[lIdx + 1], sideBuf[lIdx + 2], eps = 0.018f)
                        val mx = nx * (1f - wristNormBlend) + sdfN[0] * wristNormBlend
                        val my = ny * (1f - wristNormBlend) + sdfN[1] * wristNormBlend
                        val mz = nz * (1f - wristNormBlend) + sdfN[2] * wristNormBlend
                        val mLen = sqrt(mx * mx + my * my + mz * mz).coerceAtLeast(1e-5f)
                        nx = mx / mLen; ny = my / mLen; nz = mz / mLen
                    }
                    sideBuf[lIdx + 3] = nx
                    sideBuf[lIdx + 4] = ny
                    sideBuf[lIdx + 5] = nz
                    if (astra) {
                        // The closing rows curve back inside the finger bases.
                        // Retain their own normals as the palm turns under.
                        val under = smoothStep(0.87f, 0.94f, s) *
                            smoothStep(zPalm + 0.04f, zPalm, sideBuf[lIdx + 2])
                        blendAstraPalm(sideBuf, lIdx, 1f - under)
                    }
                }
            }

            System.arraycopy(sideBuf, 0, restData, baseVert * stride, sideBuf.size)
        }

        return PalmRestCache(restData = restData, sides = sideArr, wristBlend = wristBlendArr)
    }

    // Sample the same knuckle slopes on the palm and the overlapping digit
    // rings in hand-local space. Keep the sides of each web and the tips free.
    private fun blendAstraPalm(data: FloatArray, i: Int, weight: Float = 1f) {
        val x = abs(data[i])
        val y = data[i + 1]
        val thumb = x < 2.18f && y > -0.24f
        val littleFinger = smoothStep(2.49f, 2.66f, x)
        val band = if (thumb) smoothBell(y, -0.065f, 0.07f, 0.11f)
            else smoothBell(y, -0.58f, -0.32f + 0.078f * littleFinger, 0.095f)
        if (band == 0f) return
        val h = (data[i + 2] - BLOSSOM_FINGER_SPECS[2].rootZ) / 0.068f
        val w = band * weight * smoothStep(0.04f, 0.53f, abs(h))
        if (w == 0f) return
        val side = if (data[i] < 0f) -1f else 1f
        var across = 0f
        for (k in 1..4) {
            val d = (x - BLOSSOM_FINGER_SPECS[k].rootAx) / 0.065f
            across += d * exp(-d * d)
        }
        val slopeX = if (thumb) -0.48f else 0.47f * across + (x - 2.44f) * 0.72f
        val slopeY = if (thumb) 0.02f else -0.26f
        blendDigitNormal(data, i, side * slopeX, slopeY, h, w)
    }

    fun buildBlossomPalmsMesh(): DynamicGlMesh {
        val cols = PALM_COLS
        val rows = PALM_ROWS
        val vertsPerPalm = cols * rows
        val trisPerPalm = (cols - 1) * (rows - 1) * 6
        val mesh = DynamicGlMesh(vertsPerPalm * 2, trisPerPalm * 2)
        val indices = ShortArray(trisPerPalm * 2)
        val sides = floatArrayOf(-1f, +1f)
        var idxOut = 0
        for ((handIdx, side) in sides.withIndex()) {
            val baseVert = handIdx * vertsPerPalm
            for (r in 0 until rows - 1) {
                for (c in 0 until cols - 1) {
                    val i0 = (baseVert + r * cols + c).toShort()
                    val i1 = (baseVert + r * cols + c + 1).toShort()
                    val i2 = (baseVert + (r + 1) * cols + c).toShort()
                    val i3 = (baseVert + (r + 1) * cols + c + 1).toShort()
                    if (side > 0f) {
                        indices[idxOut++] = i0; indices[idxOut++] = i1; indices[idxOut++] = i2
                        indices[idxOut++] = i1; indices[idxOut++] = i3; indices[idxOut++] = i2
                    } else {
                        indices[idxOut++] = i0; indices[idxOut++] = i2; indices[idxOut++] = i1
                        indices[idxOut++] = i1; indices[idxOut++] = i2; indices[idxOut++] = i3
                    }
                }
            }
        }
        mesh.setIndices(indices)
        val leftRest = BlossomArmIkRig.solveSideArmIk(-1f, 0f, 0f)
        val rightRest = BlossomArmIkRig.solveSideArmIk(+1f, 0f, 0f)
        updateArticulatedPalmsMesh(mesh, leftRest, rightRest)
        return mesh
    }

    /**
     * Real-time 60 FPS update of Blossom's sculpted high-resolution parametric palms,
     * seamlessly matching the volume-preserving wrist blend of [BlossomArmIkRig].
     */
    fun updateArticulatedPalmsMesh(
        palmsMesh: DynamicGlMesh,
        leftSol: BlossomArmIkRig.SideArmIkSolution,
        rightSol: BlossomArmIkRig.SideArmIkSolution,
        relaxedHands: Boolean = false,
        astraHands: Boolean = false
    ) {
        val cache = when {
            astraHands && relaxedHands -> astraRelaxedPalm
            astraHands -> astraPalm
            relaxedHands -> palmRestCacheRelaxed
            else -> palmRestCache
        }
        val src = cache.restData
        val dst = palmsMesh.vertexData
        val sides = cache.sides
        val wHand = cache.wristBlend
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val totalVerts = palmsMesh.vertexCount

        if (!leftSol.isActivePose && !rightSol.isActivePose) {
            System.arraycopy(src, 0, dst, 0, src.size)
            palmsMesh.commitVertices()
            return
        }

        val leftTwistedForearm = leftSol.poseForearm.rotatedAroundY(leftSol.wristTwistRad)
        val rightTwistedForearm = rightSol.poseForearm.rotatedAroundY(rightSol.wristTwistRad)

        // Precompute constant wrist-blend delta-rotation columns once per side outside the vertex loop
        val lFor0 = if (leftSol.isActivePose) BlossomArmIkRig.rotWorldAxis(leftSol.restForearm, leftTwistedForearm, 1f, 0f, 0f) else BlossomArmIkRig.Vec3(1f, 0f, 0f)
        val lFor1 = if (leftSol.isActivePose) BlossomArmIkRig.rotWorldAxis(leftSol.restForearm, leftTwistedForearm, 0f, 1f, 0f) else BlossomArmIkRig.Vec3(0f, 1f, 0f)
        val lHd0 = if (leftSol.isActivePose) BlossomArmIkRig.rotWorldAxis(leftSol.restHand, leftSol.poseHand, 1f, 0f, 0f) else BlossomArmIkRig.Vec3(1f, 0f, 0f)
        val lHd1 = if (leftSol.isActivePose) BlossomArmIkRig.rotWorldAxis(leftSol.restHand, leftSol.poseHand, 0f, 1f, 0f) else BlossomArmIkRig.Vec3(0f, 1f, 0f)

        val rFor0 = if (rightSol.isActivePose) BlossomArmIkRig.rotWorldAxis(rightSol.restForearm, rightTwistedForearm, 1f, 0f, 0f) else BlossomArmIkRig.Vec3(1f, 0f, 0f)
        val rFor1 = if (rightSol.isActivePose) BlossomArmIkRig.rotWorldAxis(rightSol.restForearm, rightTwistedForearm, 0f, 1f, 0f) else BlossomArmIkRig.Vec3(0f, 1f, 0f)
        val rHd0 = if (rightSol.isActivePose) BlossomArmIkRig.rotWorldAxis(rightSol.restHand, rightSol.poseHand, 1f, 0f, 0f) else BlossomArmIkRig.Vec3(1f, 0f, 0f)
        val rHd1 = if (rightSol.isActivePose) BlossomArmIkRig.rotWorldAxis(rightSol.restHand, rightSol.poseHand, 0f, 1f, 0f) else BlossomArmIkRig.Vec3(0f, 1f, 0f)
        val tmp6 = FloatArray(6)

        for (i in 0 until totalVerts) {
            val base = i * stride
            val px = src[base]; val py = src[base + 1]; val pz = src[base + 2]
            val nx = src[base + 3]; val ny = src[base + 4]; val nz = src[base + 5]
            val isLeft = sides[i] < 0f
            val sol = if (isLeft) leftSol else rightSol
            val tHand = wHand[i]

            if (!sol.isActivePose) {
                dst[base] = px; dst[base + 1] = py; dst[base + 2] = pz
                dst[base + 3] = nx; dst[base + 4] = ny; dst[base + 5] = nz
            } else if (tHand < 0.999f) {
                val for0 = if (isLeft) lFor0 else rFor0
                val for1 = if (isLeft) lFor1 else rFor1
                val hd0 = if (isLeft) lHd0 else rHd0
                val hd1 = if (isLeft) lHd1 else rHd1
                BlossomArmIkRig.applyBlendedJointTransformPrecomputed(
                    px, py, pz, nx, ny, nz,
                    sol.restHand.origin.x, sol.restHand.origin.y, sol.restHand.origin.z,
                    sol.wrist.x, sol.wrist.y, sol.wrist.z,
                    for0.x, for0.y, for0.z, hd0.x, hd0.y, hd0.z,
                    for1.x, for1.y, for1.z, hd1.x, hd1.y, hd1.z,
                    tHand, tmp6
                )
                val wnx = tmp6[3]; val wny = tmp6[4]; val wnz = tmp6[5]
                val invNLen = 1f / sqrt(wnx * wnx + wny * wny + wnz * wnz).coerceAtLeast(1e-5f)
                val outPy = tmp6[1]
                var outPz = tmp6[2]
                if (sol.isAllFours) {
                    val maxZ = sol.tableLimitZ(outPy, 0.004f)
                    if (outPz > maxZ) outPz = maxZ
                }
                dst[base] = tmp6[0]; dst[base + 1] = outPy; dst[base + 2] = outPz
                dst[base + 3] = wnx * invNLen; dst[base + 4] = wny * invNLen; dst[base + 5] = wnz * invNLen
            } else {
                BlossomArmIkRig.transformPointAndNormalBetweenFrames(sol.restHand, sol.poseHand, px, py, pz, nx, ny, nz, tmp6)
                val wnx = tmp6[3]; val wny = tmp6[4]; val wnz = tmp6[5]
                val invNLen = 1f / sqrt(wnx * wnx + wny * wny + wnz * wnz).coerceAtLeast(1e-5f)
                val outPy = tmp6[1]
                var outPz = tmp6[2]
                if (sol.isAllFours) {
                    val maxZ = sol.tableLimitZ(outPy, 0.004f)
                    if (outPz > maxZ) outPz = maxZ
                }
                dst[base] = tmp6[0]; dst[base + 1] = outPy; dst[base + 2] = outPz
                dst[base + 3] = wnx * invNLen; dst[base + 4] = wny * invNLen; dst[base + 5] = wnz * invNLen
            }
            dst[base + 6] = src[base + 6]
            dst[base + 7] = src[base + 7]
            dst[base + 8] = src[base + 8]
            dst[base + 9] = src[base + 9]
        }
        palmsMesh.commitVertices()
    }

    // -------------------------------------------------------------------------
    // 1B. 10 PROPORTIONATE ARTICULATED 3D FINGERS & THUMBS (OUTWARD CCW BOTH HANDS)
    // -------------------------------------------------------------------------
    fun buildBlossomHandsMesh(): DynamicGlMesh {
        val fingerSpecs = BLOSSOM_FINGER_SPECS
        val cols = FINGER_COLS
        val rows = FINGER_ROWS
        val vertsPerFinger = cols * rows
        val trisPerFinger = (cols - 1) * (rows - 1) * 6
        val totalFingers = fingerSpecs.size * 2

        val mesh = DynamicGlMesh(vertsPerFinger * totalFingers, trisPerFinger * totalFingers)
        val indices = ShortArray(trisPerFinger * totalFingers)

        var fingerIdx = 0
        var idxOut = 0
        val sides = floatArrayOf(-1f, +1f)
        for (side in sides) {
            for (specIdx in fingerSpecs.indices) {
                val baseVert = fingerIdx * vertsPerFinger
                for (r in 0 until rows - 1) {
                    for (c in 0 until cols - 1) {
                        val i0 = (baseVert + r * cols + c).toShort()
                        val i1 = (baseVert + r * cols + c + 1).toShort()
                        val i2 = (baseVert + (r + 1) * cols + c).toShort()
                        val i3 = (baseVert + (r + 1) * cols + c + 1).toShort()
                        if (side > 0f) {
                            indices[idxOut++] = i0; indices[idxOut++] = i1; indices[idxOut++] = i2
                            indices[idxOut++] = i1; indices[idxOut++] = i3; indices[idxOut++] = i2
                        } else {
                            indices[idxOut++] = i0; indices[idxOut++] = i2; indices[idxOut++] = i1
                            indices[idxOut++] = i1; indices[idxOut++] = i2; indices[idxOut++] = i3
                        }
                    }
                }
                fingerIdx++
            }
        }
        mesh.setIndices(indices)

        // Populate resting hand geometry via the shared articulated solver
        val leftRest = BlossomArmIkRig.solveSideArmIk(-1f, 0f, 0f)
        val rightRest = BlossomArmIkRig.solveSideArmIk(+1f, 0f, 0f)
        updateArticulatedHandsInternal(mesh, leftRest, rightRest)
        return mesh
    }

    /**
     * Real-time 60 FPS update of all 10 multi-joint articulated fingers and 10 matching glossy
     * 3D fingernails driven by Blossom's 2-bone arm IK solution.
     */
    fun updateArticulatedHandsAndFingernails(
        handsMesh: DynamicGlMesh,
        nailsMesh: DynamicGlMesh,
        leftSol: BlossomArmIkRig.SideArmIkSolution,
        rightSol: BlossomArmIkRig.SideArmIkSolution,
        relaxedHands: Boolean = false,
        commitNails: Boolean = true,
        astraHands: Boolean = false
    ) {
        val cache = handRestCacheLocal.get()!!
        val fingerSpecs = BLOSSOM_FINGER_SPECS
        val flexArr = cache.resolvedFlex
        var idx = 0
        for (sideIdx in 0..1) {
            val side = if (sideIdx == 0) -1f else +1f
            val sol = if (sideIdx == 0) leftSol else rightSol
            for (specIdx in fingerSpecs.indices) {
                flexArr[idx++] = BlossomArmIkRig.resolveLocalFingerFlexWithThighClearance(specIdx, side, sol, relaxedHands)
            }
        }
        updateArticulatedHandsInternal(handsMesh, leftSol, rightSol, relaxedHands, flexArr, astraHands)
        updateArticulatedFingernailsInternal(nailsMesh, leftSol, rightSol, relaxedHands, commitNails, flexArr, astraHands)
    }

    private fun updateArticulatedHandsInternal(
        mesh: DynamicGlMesh,
        leftSol: BlossomArmIkRig.SideArmIkSolution,
        rightSol: BlossomArmIkRig.SideArmIkSolution,
        relaxedHands: Boolean = false,
        preResolvedFlex: Array<BlossomArmIkRig.FingerFlexPose?>? = null,
        astraHands: Boolean = false
    ) {
        val floorZ = BlossomBodyBuilder.MATTRESS_TOP_Z + 0.015f
        val fingerSpecs = BLOSSOM_FINGER_SPECS
        val cols = FINGER_COLS
        val rows = FINGER_ROWS
        val vertsPerFinger = cols * rows
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val cache = handRestCacheLocal.get()!!
        val restData = cache.fingerRestData
        val digitFloats = cache.fingerStrideFloats
        val tmp6 = cache.tmp6

        var fingerIdx = 0
        for (sideIdx in 0..1) {
            val side = if (sideIdx == 0) -1f else +1f
            val sol = if (sideIdx == 0) leftSol else rightSol
            val isResting = !sol.isActivePose
            val floorClampW = 1f - smoothStep(0f, 0.10f, sol.poseProgress)

            for (specIdx in fingerSpecs.indices) {
                val spec = fingerSpecs[specIdx]
                val flex = preResolvedFlex?.get(fingerIdx)
                    ?: BlossomArmIkRig.resolveLocalFingerFlexWithThighClearance(specIdx, side, sol, relaxedHands)
                val digitBaseFloat = fingerIdx * digitFloats

                val needRebuildRest = !cache.fingerValid[fingerIdx] ||
                    cache.astraFinger[fingerIdx] != astraHands ||
                    cache.lastFingerFlex[fingerIdx] != flex ||
                    cache.lastFingerFloorClampW[fingerIdx] != floorClampW

                if (needRebuildRest) {
                    val invRLat = 1f / spec.rLat
                    val invRZ = 1f / spec.rZ
                    val bendBoost = 1f + 0.60f * (abs(flex.pipFlexRad) / 1.4f).coerceIn(0f, 1f)
                    val bendWrinkleDamp = 1.0f - 0.35f * (bendBoost - 1.0f).coerceIn(0f, 0.6f)
                    val jointRelief = if (astraHands) 0.35f else 1f
                    val (nailStart, nailEnd) = nailSpan(spec.isThumb, astraHands)
                    for (r in 0 until rows) {
                        val s = fingerRowParameterS(r, rows, spec.isThumb)
                        val (radScale, tipAngle) = fingerRadiusProfile(s, spec.isThumb, astraHands)
                        val spine = evaluateArticulatedFingerSpine(spec, side, s, flex)
                        val radialW = cos(tipAngle)
                        val fwdW = sin(tipAngle)
                        val rootBlend = if (astraHands) 1f - smoothStep(0.11f, 0.41f, s)
                            else 1f - smoothStep(0f, 0.24f, s)
                        val rootPad = if (astraHands) smoothStep(0f, 0.09f, s) * rootBlend else 0f
                        // The hand's two outer edges run straight from the palm into the index and little fingers,
                        // without the flare that suits the webs between them.
                        val outerEdge = if (astraHands && specIdx == 1) -1f else if (astraHands && specIdx == 4) 1f else 0f
                        val outerRoot = if (outerEdge == 0f) 1f else {
                            val webFlare = (1f + 0.16f * (1f - smoothStep(0f, 0.22f, s))) *
                                (0.72f + 0.28f * smoothStep(0f, 0.10f, s)) * (1f + 0.055f * rootPad)
                            val straight = if (specIdx == 1) ASTRA_INDEX_EDGE else ASTRA_PINKY_EDGE
                            1f + (straight / webFlare - 1f) * (1f - smoothStep(0.10f, 0.36f, s))
                        }

                        // v71.0 Sculpted anatomical dorsal knuckle contours + double-band skin wrinkle creases aligned to exact rigid hinges
                        val pipCrease = if (spec.isThumb) {
                            exp(-((s - 0.58f) / 0.036f).let { it * it })
                        } else {
                            exp(-((s - 0.48f) / 0.034f).let { it * it })
                        }
                        val pipWrinklePair = if (spec.isThumb) {
                            exp(-((s - 0.555f) / 0.015f).let { it * it }) + exp(-((s - 0.605f) / 0.015f).let { it * it })
                        } else {
                            exp(-((s - 0.456f) / 0.014f).let { it * it }) + exp(-((s - 0.504f) / 0.014f).let { it * it })
                        }
                        val dipCrease = if (spec.isThumb) {
                            0f
                        } else {
                            exp(-((s - 0.75f) / 0.030f).let { it * it })
                        }
                        val dipWrinklePair = if (spec.isThumb) {
                            0f
                        } else {
                            exp(-((s - 0.730f) / 0.013f).let { it * it }) + exp(-((s - 0.770f) / 0.013f).let { it * it })
                        }

                        val sectionW = smoothStep(0.08f, 0.24f, s) * (1f - smoothStep(0.84f, 0.96f, s))
                        val shaftFlat = 1f - 0.064f * sectionW * (1f - smoothStep(0.72f, 0.86f, s))
                        val padPlump = 0.87f + 0.21f * smoothStep(0.70f, 0.94f, s)
                        // Fleshy palmar phalangeal fat pads between flexion creases + crisp MCP palmar digital crease
                        val mcpPalmCrease = if (spec.isThumb) 0f else exp(-((s - 0.205f) / 0.022f).let { it * it })
                        val phalanxPillows = if (spec.isThumb) {
                            0.0028f * exp(-((s - 0.37f) / 0.11f).let { it * it }) +
                                0.0052f * exp(-((s - 0.82f) / 0.11f).let { it * it })
                        } else {
                            0.0026f * exp(-((s - 0.33f) / 0.085f).let { it * it }) +
                                0.0028f * exp(-((s - 0.615f) / 0.075f).let { it * it }) +
                                0.0054f * exp(-((s - 0.875f) / 0.082f).let { it * it })
                        }
                        // Lateral condylar flare at PIP & DIP (bony collateral prominence without thickening shaft)
                        val latCondyleFlare = 1f + (0.042f * pipCrease + 0.028f * dipCrease) * jointRelief
                        val rowNailBell = smoothBell(s, 0.78f, 0.955f, 0.036f)
                        val rowCuticleRim = exp(-((s - 0.768f) / 0.015f).let { it * it })
                        val rowInterAoScale = 0.24f * (1f - smoothStep(0.08f, 0.62f, s))
                        val rowTipBlushScale = smoothStep(0.66f, 0.96f, s)
                        val rowKnuckleDorsAo = 0.115f * pipCrease + 0.088f * dipCrease + 0.060f * pipWrinklePair + 0.044f * dipWrinklePair
                        val rowKnucklePalmAo = 0.145f * pipCrease + 0.112f * dipCrease + 0.105f * mcpPalmCrease
                        val rowKnucklePig = pipCrease * 0.082f + dipCrease * 0.062f
                        val latRad = spec.rLat * radScale * latCondyleFlare
                        val dorsRad = spec.rZ * radScale
                        val radOverRLat = radialW * invRLat
                        val radOverRZ = radialW * invRZ
                        val fwdOverRLat = fwdW * invRLat
                        val rowLatBlend = 0.42f * sectionW
                        val rowOneMinusLatBlend = 1f - rowLatBlend
                        val rowOff = digitBaseFloat + r * cols * stride

                        for (c in 0 until cols) {
                            val cosPhi = FINGER_COS_PHI[c]
                            val sinPhi = FINGER_SIN_PHI[c]
                            val absCosPhi = abs(cosPhi)

                            // The Astra bed follows its shorter plate and curved cuticle.
                            var nailBellS = rowNailBell
                            var cuticleRimS = rowCuticleRim
                            if (astraHands) {
                                val across = (absCosPhi / 0.76f).coerceAtMost(1f)
                                val cuticle = nailStart + ASTRA_CUTICLE_CURVE * across * across
                                nailBellS = if (s > 0.72f) smoothBell(s, cuticle, nailEnd - 0.006f, 0.032f) else 0f
                                cuticleRimS = if (s > 0.72f) exp(-((s - cuticle + 0.012f) / 0.017f).let { it * it }) else 0f
                            }

                            // Recessed dorsal nail bed framed by soft raised lateral nail walls (paronychia) & proximal cuticle lip (eponychium)
                            val nailMask = nailBellS * smoothStep(0.48f, 0.92f, sinPhi) *
                                (1f - smoothStep(0.52f, 0.84f, absCosPhi))
                            val paronychiaWall = nailBellS * smoothStep(0.28f, 0.78f, sinPhi) *
                                exp(-((absCosPhi - 0.63f) / 0.11f).let { it * it })
                            val eponychiumLip = cuticleRimS * smoothStep(0.45f, 0.92f, sinPhi) *
                                (1f - smoothStep(0.54f, 0.82f, absCosPhi))
                            val nailFold = (paronychiaWall + eponychiumLip * 0.90f).coerceIn(0f, 1.25f)
                            val nailIndent = -0.0036f * nailMask + 0.0018f * paronychiaWall + 0.0021f * eponychiumLip

                            // Subtle anatomical D/squircle phalanx cross-section (flatter lateral/dorsal planes + plump palmar pads)
                            val sqCos = FINGER_SQ_COS_PHI[c]
                            val shapedCos = cosPhi * rowOneMinusLatBlend + sqCos * rowLatBlend

                            var localLat = latRad * shapedCos * (1f + 0.055f * rootPad)
                            if (outerRoot != 1f) localLat *= 1f + (outerRoot - 1f) * smoothStep(0.10f, 0.80f, cosPhi * outerEdge)
                            var localDors = dorsRad * sinPhi + nailIndent
                            if (sinPhi < 0f) {
                                // Plump phalangeal fat pads + crisp indented MCP/PIP/DIP palmar flexion creases
                                val palmarCreaseIndent = (0.0038f * pipCrease + 0.0028f * dipCrease + 0.0024f * mcpPalmCrease) *
                                    (0.75f + 0.34f * bendBoost) * (-sinPhi)
                                val padOut = phalanxPillows * smoothStep(0.18f, 0.92f, -sinPhi) * (1f - smoothStep(0.65f, 0.95f, absCosPhi))
                                localDors = localDors * padPlump - padOut + palmarCreaseIndent
                            } else {
                                // Flattened dorsal phalanx shaft + distinct dorsal bony knuckle condyles & double-band skin-wrinkle folds
                                val knuckleCreaseDip = -(0.0020f * pipWrinklePair + 0.0014f * dipWrinklePair) *
                                    bendWrinkleDamp * smoothStep(0.32f, 0.92f, sinPhi) *
                                    (1f - smoothStep(0.54f, 0.88f, absCosPhi))
                                localDors = localDors * shaftFlat +
                                    (0.0068f * pipCrease * bendBoost + 0.0044f * dipCrease * bendBoost) * sinPhi * (0.4f + 0.6f * jointRelief) +
                                    knuckleCreaseDip
                            }

                            // Continue each metacarpal onto its proximal phalanx.
                            // All offsets vanish before the first bending joint.
                            if (rootPad > 0f) {
                                localDors += rootPad * sinPhi * (if (spec.isThumb) 0.012f else 0.016f)
                            }
                            val px = spine.cx + spine.latX * localLat + spine.dorsX * localDors
                            val py = spine.cy + spine.latY * localLat + spine.dorsY * localDors
                            var pz = spine.cz + spine.latZ * localLat + spine.dorsZ * localDors
                            if (floorClampW > 0.001f && pz < floorZ) {
                                pz = pz + (floorZ - pz) * floorClampW
                            }

                            val cW = cosPhi * radOverRLat
                            val sW = sinPhi * radOverRZ
                            var nx = spine.latX * cW + spine.dorsX * sW + spine.tanX * fwdOverRLat
                            var ny = spine.latY * cW + spine.dorsY * sW + spine.tanY * fwdOverRLat
                            var nz = spine.latZ * cW + spine.dorsZ * sW + spine.tanZ * fwdOverRLat
                            val invNLen = 1f / sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                            nx *= invNLen; ny *= invNLen; nz *= invNLen

                            val interdigitalAo = 1f - absCosPhi * rowInterAoScale * (1f - 0.5f * rootPad)
                            val padAo = 1f - smoothStep(0.10f, 0.85f, -sinPhi) * 0.22f
                            val knuckleAo = 1f - rowKnuckleDorsAo * smoothStep(0.22f, 0.90f, sinPhi) -
                                rowKnucklePalmAo * smoothStep(0.20f, 0.85f, -sinPhi) -
                                0.095f * nailFold
                            val ao = (interdigitalAo * padAo * knuckleAo).coerceIn(0.35f, 1f)
                            val tipBlush = rowTipBlushScale * (0.102f + 0.052f * smoothStep(0.05f, 0.85f, -sinPhi))
                            val pigment = (0.048f + tipBlush + rowKnucklePig * smoothStep(0.2f, 0.9f, sinPhi)).coerceIn(0f, 1f)

                            val rIdx = rowOff + c * stride
                            restData[rIdx] = px; restData[rIdx + 1] = py; restData[rIdx + 2] = pz
                            restData[rIdx + 3] = nx; restData[rIdx + 4] = ny; restData[rIdx + 5] = nz
                            restData[rIdx + 6] = nailMask * 0.16f
                            restData[rIdx + 7] = 0.054f
                            restData[rIdx + 8] = ao
                            restData[rIdx + 9] = pigment
                        }
                    }

                    // Recompute true cached finite-difference surface normals across each finger grid so
                    // sculpted knuckles, dorsal wrinkles, palmar pads, flexion creases & nail folds catch real light!
                    for (r in 0 until rows) {
                        val s = fingerRowParameterS(r, rows, spec.isThumb)
                        val rootBlend = if (astraHands) 1f - smoothStep(0.11f, 0.41f, s)
                            else 1f - smoothStep(0f, 0.24f, s)
                        val tipKeepAnalytic = smoothStep(0.955f, 0.995f, s)
                        val rPrev = if (r > 0) r - 1 else 0
                        val rNext = if (r < rows - 1) r + 1 else rows - 1
                        val rowOff = digitBaseFloat + r * cols * stride
                        val prevRowOff = digitBaseFloat + rPrev * cols * stride
                        val nextRowOff = digitBaseFloat + rNext * cols * stride
                        for (c in 0 until cols) {
                            val rIdx = rowOff + c * stride
                            var nx = restData[rIdx + 3]
                            var ny = restData[rIdx + 4]
                            var nz = restData[rIdx + 5]
                            if (tipKeepAnalytic < 0.999f) {
                                val cPrev = if (c == 0) cols - 2 else c - 1
                                val cNext = if (c == cols - 1) 1 else c + 1
                                val iL = rowOff + cPrev * stride
                                val iR = rowOff + cNext * stride
                                val iD = prevRowOff + c * stride
                                val iU = nextRowOff + c * stride
                                val tx = restData[iR] - restData[iL]
                                val ty = restData[iR + 1] - restData[iL + 1]
                                val tz = restData[iR + 2] - restData[iL + 2]
                                val bx = restData[iU] - restData[iD]
                                val by = restData[iU + 1] - restData[iD + 1]
                                val bz = restData[iU + 2] - restData[iD + 2]
                                var gnx = (ty * bz - tz * by) * side
                                var gny = (tz * bx - tx * bz) * side
                                var gnz = (tx * by - ty * bx) * side
                                val gLen = sqrt(gnx * gnx + gny * gny + gnz * gnz)
                                if (gLen > 1e-6f) {
                                    gnx /= gLen; gny /= gLen; gnz /= gLen
                                    // Blend 82% true sculpted geometry normal with 18% smooth analytic normal for silky shading
                                    val geoW = 0.82f * (1f - tipKeepAnalytic)
                                    val mx = nx * (1f - geoW) + gnx * geoW
                                    val my = ny * (1f - geoW) + gny * geoW
                                    val mz = nz * (1f - geoW) + gnz * geoW
                                    val invM = 1f / sqrt(mx * mx + my * my + mz * mz).coerceAtLeast(1e-5f)
                                    nx = mx * invM; ny = my * invM; nz = mz * invM
                                }
                            }
                            if (!astraHands && rootBlend > 0.001f) {
                                val sdfNorm = BlossomSdfBodyBuilder.evaluateBodyNormal(
                                    restData[rIdx], restData[rIdx + 1], restData[rIdx + 2], eps = 0.016f
                                )
                                val invRoot = 1f - rootBlend
                                val mx = nx * invRoot + sdfNorm[0] * rootBlend
                                val my = ny * invRoot + sdfNorm[1] * rootBlend
                                val mz = nz * invRoot + sdfNorm[2] * rootBlend
                                val invMLen = 1f / sqrt(mx * mx + my * my + mz * mz).coerceAtLeast(1e-5f)
                                nx = mx * invMLen; ny = my * invMLen; nz = mz * invMLen
                            }
                            restData[rIdx + 3] = nx
                            restData[rIdx + 4] = ny
                            restData[rIdx + 5] = nz
                            if (astraHands && rootBlend > 0f) blendAstraPalm(restData, rIdx, rootBlend)
                        }
                    }

                    cache.fingerValid[fingerIdx] = true
                    cache.astraFinger[fingerIdx] = astraHands
                    cache.lastFingerFlex[fingerIdx] = flex
                    cache.lastFingerFloorClampW[fingerIdx] = floorClampW
                }

                // Map cleanly from cached rest-hand frame into live posed 2-bone IK hand frame (or direct copy at rest)
                if (isResting) {
                    System.arraycopy(restData, digitBaseFloat, data, digitBaseFloat, digitFloats)
                } else {
                    val restHand = sol.restHand
                    val poseHand = sol.poseHand
                    var vOff = digitBaseFloat
                    val vEnd = digitBaseFloat + digitFloats
                    while (vOff < vEnd) {
                        BlossomArmIkRig.transformPointAndNormalBetweenFrames(
                            restHand, poseHand,
                            restData[vOff], restData[vOff + 1], restData[vOff + 2],
                            restData[vOff + 3], restData[vOff + 4], restData[vOff + 5],
                            tmp6
                        )
                        val wnx = tmp6[3]; val wny = tmp6[4]; val wnz = tmp6[5]
                        val invWnLen = 1f / sqrt(wnx * wnx + wny * wny + wnz * wnz).coerceAtLeast(1e-5f)
                        val outPy = tmp6[1]
                        var outPz = tmp6[2]
                        if (sol.isAllFours) {
                            val maxZ = sol.tableLimitZ(outPy, 0.004f)
                            if (outPz > maxZ) outPz = maxZ
                        }
                        data[vOff] = tmp6[0]; data[vOff + 1] = outPy; data[vOff + 2] = outPz
                        data[vOff + 3] = wnx * invWnLen; data[vOff + 4] = wny * invWnLen; data[vOff + 5] = wnz * invWnLen
                        data[vOff + 6] = restData[vOff + 6]
                        data[vOff + 7] = restData[vOff + 7]
                        data[vOff + 8] = restData[vOff + 8]
                        data[vOff + 9] = restData[vOff + 9]
                        vOff += stride
                    }
                }
                fingerIdx++
            }
        }
        mesh.commitVertices()
    }

    private fun updateArticulatedFingernailsInternal(
        nailsMesh: DynamicGlMesh,
        leftSol: BlossomArmIkRig.SideArmIkSolution,
        rightSol: BlossomArmIkRig.SideArmIkSolution,
        relaxedHands: Boolean = false,
        commitNails: Boolean = true,
        preResolvedFlex: Array<BlossomArmIkRig.FingerFlexPose?>? = null,
        astraHands: Boolean = false
    ) {
        val nailCols = NAIL_COLS
        val nailRows = NAIL_ROWS
        val fingerSpecs = BLOSSOM_FINGER_SPECS
        val data = nailsMesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val cache = handRestCacheLocal.get()!!
        val restData = cache.nailRestData
        val digitFloats = cache.nailStrideFloats
        val tmp6 = cache.tmp6
        val thumbTable = if (astraHands) ASTRA_NAIL_TABLE_THUMB else NAIL_TABLE_THUMB
        val fingerTable = if (astraHands) ASTRA_NAIL_TABLE_FINGER else NAIL_TABLE_FINGER

        var nailIdx = 0
        for (sideIdx in 0..1) {
            val side = if (sideIdx == 0) -1f else +1f
            val sol = if (sideIdx == 0) leftSol else rightSol
            val isResting = !sol.isActivePose

            for (specIdx in fingerSpecs.indices) {
                val spec = fingerSpecs[specIdx]
                val flex = preResolvedFlex?.get(nailIdx)
                    ?: BlossomArmIkRig.resolveLocalFingerFlexWithThighClearance(specIdx, side, sol, relaxedHands)
                val digitBaseFloat = nailIdx * digitFloats

                val needRebuildRest = !cache.nailValid[nailIdx] || cache.astraNail[nailIdx] != astraHands ||
                    cache.lastNailFlex[nailIdx] != flex
                if (needRebuildRest) {
                    val tbl = if (spec.isThumb) thumbTable else fingerTable
                    val invRLat = 1f / spec.rLat
                    val invRZ = 1f / spec.rZ
                    val digitLength = spec.length + if (spec.isThumb) 0.105f else 0.125f
                    for (r in 0 until nailRows) {
                        val spine = evaluateArticulatedFingerSpine(spec, side, tbl.rowS[r], flex)
                        val tblRowBase = r * nailCols
                        val outRowBase = digitBaseFloat + tblRowBase * stride

                        for (c in 0 until nailCols) {
                            val tIdx = tblRowBase + c
                            val cp = tbl.cosPhi[tIdx]
                            val sp = tbl.sinPhi[tIdx]
                            val cW = cp * (tbl.radialW[tIdx] * invRLat)
                            val sW = sp * (tbl.radialW[tIdx] * invRZ)
                            val fwdOverRLat = tbl.fwdW[tIdx] * invRLat
                            var nx = spine.latX * cW + spine.dorsX * sW + spine.tanX * fwdOverRLat
                            var ny = spine.latY * cW + spine.dorsY * sW + spine.tanY * fwdOverRLat
                            var nz = spine.latZ * cW + spine.dorsZ * sW + spine.tanZ * fwdOverRLat
                            val invNLen = 1f / sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                            nx *= invNLen; ny *= invNLen; nz *= invNLen

                            // The plate lies past the last joint, so the bone is straight under it.
                            val fwd = tbl.along[tIdx] * digitLength
                            val plateLift = tbl.plateLift[tIdx]
                            val localLat = spec.rLat * tbl.radScale[tIdx] * tbl.shapedCos[tIdx]
                            val localDors = spec.rZ * tbl.radScale[tIdx] * tbl.shaftFlat[tIdx] * sp

                            val rIdx = outRowBase + c * stride
                            restData[rIdx] = spine.cx + spine.tanX * fwd + spine.latX * localLat + spine.dorsX * localDors + nx * plateLift
                            restData[rIdx + 1] = spine.cy + spine.tanY * fwd + spine.latY * localLat + spine.dorsY * localDors + ny * plateLift
                            restData[rIdx + 2] = spine.cz + spine.tanZ * fwd + spine.latZ * localLat + spine.dorsZ * localDors + nz * plateLift
                            restData[rIdx + 3] = nx; restData[rIdx + 4] = ny; restData[rIdx + 5] = nz
                            restData[rIdx + 6] = tbl.vAttr[tIdx]
                            restData[rIdx + 7] = tbl.uAttr[tIdx]
                            restData[rIdx + 8] = tbl.nailAo[tIdx]
                            restData[rIdx + 9] = 0.0f // fingernail
                        }
                    }
                    cache.nailValid[nailIdx] = true
                    cache.astraNail[nailIdx] = astraHands
                    cache.lastNailFlex[nailIdx] = flex
                }

                if (isResting) {
                    System.arraycopy(restData, digitBaseFloat, data, digitBaseFloat, digitFloats)
                } else {
                    val restHand = sol.restHand
                    val poseHand = sol.poseHand
                    var vOff = digitBaseFloat
                    val vEnd = digitBaseFloat + digitFloats
                    while (vOff < vEnd) {
                        BlossomArmIkRig.transformPointAndNormalBetweenFrames(
                            restHand, poseHand,
                            restData[vOff], restData[vOff + 1], restData[vOff + 2],
                            restData[vOff + 3], restData[vOff + 4], restData[vOff + 5],
                            tmp6
                        )
                        val wnx = tmp6[3]; val wny = tmp6[4]; val wnz = tmp6[5]
                        val invWnLen = 1f / sqrt(wnx * wnx + wny * wny + wnz * wnz).coerceAtLeast(1e-5f)
                        val outPy = tmp6[1]
                        var outPz = tmp6[2]
                        if (sol.isAllFours) {
                            val maxZ = sol.tableLimitZ(outPy, 0.006f)
                            if (outPz > maxZ) outPz = maxZ
                        }
                        data[vOff] = tmp6[0]; data[vOff + 1] = outPy; data[vOff + 2] = outPz
                        data[vOff + 3] = wnx * invWnLen; data[vOff + 4] = wny * invWnLen; data[vOff + 5] = wnz * invWnLen
                        data[vOff + 6] = restData[vOff + 6]
                        data[vOff + 7] = restData[vOff + 7]
                        data[vOff + 8] = restData[vOff + 8]
                        data[vOff + 9] = restData[vOff + 9]
                        vOff += stride
                    }
                }
                nailIdx++
            }
        }
        if (commitNails) {
            nailsMesh.commitVertices()
        }
    }

    // -------------------------------------------------------------------------
    // 1B. 20 SCULPTED 3D KERATIN FINGERNAILS (10) & TOENAILS (10) — OUTWARD CCW!
    //     Returns Pair(nailsMesh, toeNailStartVert) so fingernails track arms & toenails track legs!
    // -------------------------------------------------------------------------
    fun buildBlossomNailsMesh(): Pair<DynamicGlMesh, Int> {
        val nailCols = NAIL_COLS
        val nailRows = NAIL_ROWS
        val vertsPerNail = nailCols * nailRows
        val trisPerNail = (nailCols - 1) * (nailRows - 1) * 6

        val fingerSpecs = BLOSSOM_FINGER_SPECS
        val toeSpecs = BlossomSdfBodyBuilder.BLOSSOM_TOE_SPECS
        val totalNails = (fingerSpecs.size + toeSpecs.size) * 2
        val toeNailStartVert = FINGERNAIL_VERTS

        val mesh = DynamicGlMesh(vertsPerNail * totalNails, trisPerNail * totalNails)
        val indices = ShortArray(trisPerNail * totalNails)
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val sides = floatArrayOf(-1f, +1f)

        var nailIdx = 0
        var idxOut = 0

        fun emitNailIndices(baseVert: Int, side: Float) {
            for (r in 0 until nailRows - 1) {
                for (c in 0 until nailCols - 1) {
                    val i0 = (baseVert + r * nailCols + c).toShort()
                    val i1 = (baseVert + r * nailCols + c + 1).toShort()
                    val i2 = (baseVert + (r + 1) * nailCols + c).toShort()
                    val i3 = (baseVert + (r + 1) * nailCols + c + 1).toShort()
                    // d/dc = +lat, d/dr = +fwd -> side=+1 needs fwd x lat (+Z); side=-1 needs lat x fwd (+Z)
                    if (side > 0f) {
                        indices[idxOut++] = i0; indices[idxOut++] = i2; indices[idxOut++] = i1
                        indices[idxOut++] = i1; indices[idxOut++] = i2; indices[idxOut++] = i3
                    } else {
                        indices[idxOut++] = i0; indices[idxOut++] = i1; indices[idxOut++] = i2
                        indices[idxOut++] = i1; indices[idxOut++] = i3; indices[idxOut++] = i2
                    }
                }
            }
        }

        // Part 1: Reserve index topology for 10 Curved Almond Fingernails (vertices filled via articulated solver below)
        for (side in sides) {
            for (specIdx in fingerSpecs.indices) {
                emitNailIndices(nailIdx * vertsPerNail, side)
                nailIdx++
            }
        }
        val leftRest = BlossomArmIkRig.solveSideArmIk(-1f, 0f, 0f)
        val rightRest = BlossomArmIkRig.solveSideArmIk(+1f, 0f, 0f)
        updateArticulatedFingernailsInternal(mesh, leftRest, rightRest)

        // Part 2: 10 Sculpted Natural Flush Toenails seated cleanly on upgraded distal toes
        for (side in sides) {
            for ((specIdx, spec) in toeSpecs.withIndex()) {
                val baseVert = nailIdx * vertsPerNail
                val isHallux = specIdx == 0
                emitNailIndices(baseVert, side)

                val fwdX = side * sin(spec.yawOut)
                val fwdY = -cos(spec.yawOut)
                val latX = side * cos(spec.yawOut)
                val latY = sin(spec.yawOut)

                val (nailStart, nailEnd) = BlossomSdfBodyBuilder.toenailSpan(isHallux)
                val toeArcHalf = (if (isHallux) 0.290f else 0.262f) * PI.toFloat()

                for (r in 0 until nailRows) {
                    val v = r.toFloat() / (nailRows - 1)
                    val vCentered = v * 2f - 1f
                    // Real toenails are gently squared-oval (especially hallux) rather than narrow points
                    val toePlateWidth = sqrt((1f - vCentered * vCentered * (if (isHallux) 0.16f else 0.24f)).coerceAtLeast(0.45f)) *
                        (1f - 0.10f * (1f - smoothStep(0f, 0.28f, v)))

                    for (c in 0 until nailCols) {
                        val u = c.toFloat() / (nailCols - 1)
                        val uCentered = u * 2f - 1f
                        // Curved cuticle and a barely rounded free edge, as on the fingernails
                        val s = nailStart + v * (nailEnd - nailStart) +
                            BlossomSdfBodyBuilder.toenailCuticleCurve(uCentered) * (1f - v) * (1f - v) -
                            0.012f * uCentered * uCentered * v * v

                        // Match shared hemispherical rounded toe profile so toenails stay 100% flush with distal tips
                        val (radScale, tipAngle) = BlossomSdfBodyBuilder.toeRadiusProfile(s, spec, isHallux)

                        val along = -0.095f + s * (spec.length + 0.095f)
                        val curlZ = spec.archLift * sin(s * PI.toFloat()) -
                            (if (isHallux) 0.018f else 0.030f) * smoothStep(0.42f, 0.94f, s)
                        val medialCurve = -0.022f * smoothStep(0.28f, 1.0f, s) * when (specIdx) {
                            0 -> 0.10f
                            1 -> 0.32f
                            2 -> 0.58f
                            3 -> 0.85f
                            else -> 1.15f
                        }

                        val cx = side * spec.rootAx + fwdX * along + latX * medialCurve
                        val cy = spec.rootY + fwdY * along + latY * medialCurve
                        val cz = spec.rootZ + curlZ

                        val phi = (PI.toFloat() * 0.5f) - uCentered * toeArcHalf * toePlateWidth
                        val cosP = cos(phi)
                        val sinP = sin(phi)

                        val radialW = cos(tipAngle * 0.50f)
                        val fwdW = sin(tipAngle * 0.50f)
                        var nx = latX * (cosP * radialW / spec.rLat) + fwdX * (fwdW / spec.rLat)
                        var ny = latY * (cosP * radialW / spec.rLat) + fwdY * (fwdW / spec.rLat)
                        var nz = sinP * radialW / spec.rZ
                        val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                        nx /= nLen; ny /= nLen; nz /= nLen

                        val toeSectionW = smoothStep(0.10f, 0.28f, s) * (1f - smoothStep(0.82f, 0.94f, s))
                        val cSignT = if (cosP >= 0f) 1f else -1f
                        val sqCosT = cSignT * Math.pow(abs(cosP).toDouble().coerceAtLeast(1e-5), 0.90).toFloat()
                        val shapedCosT = cosP * (1f - 0.34f * toeSectionW) + sqCosT * (0.34f * toeSectionW)
                        val halluxBroad = if (isHallux) 1f + 0.055f * smoothStep(0.55f, 0.85f, s) else 1f
                        val dorsalToeFlat = if (isHallux) {
                            1f - 0.060f * smoothStep(0.45f, 0.84f, s)
                        } else {
                            1f - 0.035f * toeSectionW
                        }

                        val edgeBevel = sin(v * PI.toFloat()).coerceAtLeast(0.18f) * cos(uCentered * PI.toFloat() * 0.45f)
                        val plateLift = 0.0056f * (0.50f + 0.50f * edgeBevel)
                        val localLat = spec.rLat * radScale * shapedCosT * halluxBroad
                        val localZ = spec.rZ * radScale * sinP * dorsalToeFlat

                        val px = cx + latX * localLat + nx * plateLift
                        val py = cy + latY * localLat + ny * plateLift
                        val pz = cz + localZ + nz * plateLift

                        val nailAo = (0.85f + 0.15f * cos(uCentered * PI.toFloat() * 0.45f) -
                            0.14f * (1f - smoothStep(0f, 0.22f, v))).coerceIn(0.60f, 1f)

                        val vIdx = (baseVert + r * nailCols + c) * stride
                        data[vIdx] = px; data[vIdx + 1] = py; data[vIdx + 2] = pz
                        data[vIdx + 3] = nx; data[vIdx + 4] = ny; data[vIdx + 5] = nz
                        data[vIdx + 6] = v
                        data[vIdx + 7] = u
                        data[vIdx + 8] = nailAo
                        data[vIdx + 9] = 1.0f // toenail
                    }
                }
                nailIdx++
            }
        }

        mesh.setIndices(indices)
        mesh.commitVertices()
        return Pair(mesh, toeNailStartVert)
    }

    // -------------------------------------------------------------------------
    // 2. LIVE-DEFORMABLE SOFT ROUNDED MEDIUM BREASTS (EXACT OUTWARD CCW WINDING!)
    // -------------------------------------------------------------------------
    class BreastSideCache(val side: Float, val cols: Int, val rows: Int) {
        val count = cols * rows
        val baseX = FloatArray(count)
        val baseY = FloatArray(count)
        val baseZ = FloatArray(count)
        val baseNx = FloatArray(count)
        val baseNy = FloatArray(count)
        val baseNz = FloatArray(count)
        val baseAo = FloatArray(count)
        val basePigment = FloatArray(count)
        val localEx = FloatArray(count)
        val localEy = FloatArray(count)
        val edgeR = FloatArray(count)

        // Lazily populated static edgeR tables & per-side dirty tracking (zero visual change)
        internal var staticEdgeTablesReady = false
        internal val softShiftW = FloatArray(count)
        internal val collarBias = FloatArray(count)
        internal val normalBlend = FloatArray(count)
        internal val collarFade = FloatArray(count)
        internal var lastCollarSizeNorm = Float.NaN
        internal var lastCollarEffectiveBoost = Float.NaN
        internal var lastRenderedShiftX = Float.NaN
        internal var lastRenderedShiftY = Float.NaN
        internal var lastRenderedSizeNorm = Float.NaN
        internal var lastRenderedBoostFrac = Float.NaN
        internal var lastRenderedArmSqueeze = Float.NaN
        internal var lastAsymmetry = false
        internal var lastChestBlend = false
        internal var lastAllFours = false
    }

    class BlossomBreastsCache(
        val left: BreastSideCache,
        val right: BreastSideCache
    ) {
        internal val scratchSideBuf = FloatArray(max(left.count, right.count) * DynamicGlMesh.FLOATS_PER_VERTEX)
        internal val upperDomeLut = FloatArray(BREAST_DOME_LUT_STEPS + 1)
        internal val lowerDomeLut = FloatArray(BREAST_DOME_LUT_STEPS + 1)
        internal var lastDomeLutSizeNorm = Float.NaN
    }

    private const val BREAST_DOME_LUT_STEPS = 512

    fun buildBreastsCache(): BlossomBreastsCache {
        fun sampleSide(side: Float): BreastSideCache {
            val cache = BreastSideCache(side, BREAST_COLS, BREAST_ROWS)
            val cx = side * BREAST_CENTER_AX
            val cy = BREAST_CENTER_Y

            for (r in 0 until BREAST_ROWS) {
                val vRaw = (r.toFloat() / (BREAST_ROWS - 1)) * 2f - 1f
                // Tight radial center clustering (~1mm vertex spacing across areola & nipple papilla!)
                val v = 0.46f * vRaw + 0.54f * vRaw * vRaw * vRaw
                for (c in 0 until BREAST_COLS) {
                    val uRaw = (c.toFloat() / (BREAST_COLS - 1)) * 2f - 1f
                    val u = 0.46f * uRaw + 0.54f * uRaw * uRaw * uRaw

                    val ex = u * sqrt((1f - 0.5f * v * v).coerceAtLeast(0.0001f))
                    val ey = v * sqrt((1f - 0.5f * u * u).coerceAtLeast(0.0001f))
                    val edgeR = sqrt(ex * ex + ey * ey).coerceIn(0f, 1f)

                    // Unwarped C1-continuous medial-to-lateral footprint mapped smoothly onto the arm-free ribcage
                    // (preserves exact unpinched v6.2 breast geometry while eliminating all armpit arm-snapping artifacts!)
                    val latBlend = smoothStep(-0.35f, 0.35f, ex * side)
                    val rxHere = BREAST_MEDIAL_R * (1f - latBlend) + BREAST_LATERAL_R * latBlend
                    val xRaw = cx + ex * rxHere
                    val y = cy + ey * BREAST_VERTICAL_R
                    val sample = BlossomSdfBodyBuilder.sampleTorsoChestWallWrapped(xRaw, y)

                    val idx = r * BREAST_COLS + c
                    cache.baseX[idx] = sample.x
                    cache.baseY[idx] = y
                    cache.baseZ[idx] = sample.z
                    cache.baseNx[idx] = sample.nx
                    cache.baseNy[idx] = sample.ny
                    cache.baseNz[idx] = sample.nz
                    cache.baseAo[idx] = sample.ao
                    cache.basePigment[idx] = sample.pigment
                    cache.localEx[idx] = ex
                    cache.localEy[idx] = ey
                    cache.edgeR[idx] = edgeR
                }
            }
            return cache
        }
        return BlossomBreastsCache(left = sampleSide(-1f), right = sampleSide(+1f))
    }

    /**
     * Exact CCW outward winding (i0, i1, i2), (i1, i3, i2) so gl_FrontFacing == true across
     * the entire breast surface and lighting/skin color matches the torso 100% seamlessly!
     */
    fun buildBreastsIndices(): ShortArray {
        val cols = BREAST_COLS
        val rows = BREAST_ROWS
        val vertsPerSide = cols * rows
        val trisPerSide = (cols - 1) * (rows - 1) * 6
        val indices = ShortArray(trisPerSide * 2)
        var out = 0
        for (sideIdx in 0..1) {
            val base = sideIdx * vertsPerSide
            for (r in 0 until rows - 1) {
                for (c in 0 until cols - 1) {
                    val i0 = (base + r * cols + c).toShort()
                    val i1 = (base + r * cols + c + 1).toShort()
                    val i2 = (base + (r + 1) * cols + c).toShort()
                    val i3 = (base + (r + 1) * cols + c + 1).toShort()
                    indices[out++] = i0; indices[out++] = i1; indices[out++] = i2
                    indices[out++] = i1; indices[out++] = i3; indices[out++] = i2
                }
            }
        }
        return indices
    }

    /**
     * Real-time 60 FPS update of Blossom's soft anatomical breasts with true 3D (X, Y, AND Z) volume scaling:
     *  - Preserves the natural medium teardrop silhouette at default `breastSize = 0.50`
     *  - Expands width, upper/lower vertical fullness, roundness, and natural sternum cleavage at Large (`1.00`)
     *    instead of stretching into a pointy Z-only cone
     *  - Gently tucks lateral breast tissue medially when Blossom brings her arms forward in the spread pose
     *    so large breasts clear upper arms cleanly and naturally deepen cleavage!
     */
    fun updateBlossomBreastsMesh(
        mesh: DynamicGlMesh,
        cache: BlossomBreastsCache,
        state: VulvaDeformationState,
        computeNormals: (FloatArray, Int, Int, Boolean, Boolean) -> Unit
    ): Int {
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val sideBuf = cache.scratchSideBuf

        val sizeNorm = state.breastSize.coerceIn(0f, 1f)
        val largeT = smoothStep(0.45f, 1.0f, sizeNorm)
        val armSqueeze = state.selfSpreadPose.coerceIn(0f, 1f) * smoothStep(0.24f, 1.0f, sizeNorm)

        // Compute local supine reclining gravity factor directly from Blossom's exam-table torso slope at breast level
        val epsY = 0.05f
        val reclineSlope = (BlossomBodyBuilder.mattressSurfaceZ(BREAST_CENTER_Y + epsY) -
            BlossomBodyBuilder.mattressSurfaceZ(BREAST_CENTER_Y - epsY)) / (2f * epsY)
        val supineCos = (1f / sqrt(1f + reclineSlope * reclineSlope)).coerceIn(0f, 1f)
        // Larger breasts have greater soft-tissue mobility under supine gravity; arm-spread naturally yields tissue inward
        val gravityMobility = supineCos * (0.22f + 0.78f * sizeNorm) * (1f - 0.65f * armSqueeze)

        // True 3D volume-proportional scaling: X/Y base footprint AND Z projection grow together harmoniously!
        val supineFlattenZ = 1f - 0.13f * gravityMobility
        val supineBroaden = 1f / sqrt(supineFlattenZ)
        val allFours = state.allFoursMode
        val allFoursMobility = if (allFours) (0.28f + 0.72f * sizeNorm) else 0f
        val effGravityZ = if (allFours) 1f + 0.24f * allFoursMobility else supineFlattenZ
        val effGravityBroaden = if (allFours) 1f - 0.07f * allFoursMobility else supineBroaden
        val effSupineLatMob = if (allFours) 0f else gravityMobility
        // Beta slider (betaBreastSizeBoost): scales breast size 0%..+50% at every setting except the most petite (sizeNorm <= 0.08)
        val boostFrac = state.betaBreastSizeBoost.coerceIn(0f, 0.50f)
        val effectiveBoost = boostFrac * smoothStep(0.08f, 0.28f, sizeNorm)
        val boostXY = 1f + effectiveBoost * 0.56f
        val boostZ = 1f + effectiveBoost * 1.03f
        val sizeBloom = ((sizeNorm - 0.45f) / 0.55f).coerceIn(0f, 1f)
        val footprintScaleX = (0.72f + sizeNorm * 0.48f) * (0.95f + 0.05f * effGravityBroaden) * boostXY
        val footprintScaleY = (0.72f + sizeNorm * 0.48f) * (0.95f + 0.05f * effGravityBroaden) * boostXY
        val moundZScale = (0.60f + sizeNorm * 0.52f) * effGravityZ * boostZ

        // Default outer seam-guarantee collar envelope (reaches exact zero cleanly by edgeR <= 0.925)
        // while letting the continuous cos^p teardrop dome govern the entire organic side profile!
        val collarStart = (0.50f + 0.18f * sizeNorm + effectiveBoost * 0.14f).coerceAtMost(0.75f)
        val collarEnd = (0.84f + 0.06f * sizeNorm + effectiveBoost * 0.06f).coerceAtMost(0.925f)
        val collarPow = (1.35f - 0.20f * sizeNorm).toDouble()

        // Rebuild 512-step cos^p dome LUTs only when breastSize changes (max interp error < 1e-5)
        if (cache.lastDomeLutSizeNorm != sizeNorm) {
            val upperPow = (2.05f - 0.12f * sizeNorm).toDouble()
            val lowerPow = (1.46f - 0.16f * sizeNorm).toDouble()
            val uLut = cache.upperDomeLut
            val lLut = cache.lowerDomeLut
            for (k in 0..BREAST_DOME_LUT_STEPS) {
                val r = k.toDouble() / BREAST_DOME_LUT_STEPS
                val c = cos(r * (PI * 0.5)).coerceAtLeast(0.0)
                uLut[k] = Math.pow(c, upperPow).toFloat()
                lLut[k] = Math.pow(c, lowerPow).toFloat()
            }
            cache.lastDomeLutSizeNorm = sizeNorm
        }
        val upperDomeLut = cache.upperDomeLut
        val lowerDomeLut = cache.lowerDomeLut
        val areolaScale = 0.86f + 0.24f * sizeNorm
        val areolaOuterR = 0.164f * areolaScale
        val areolaCushionOuterR = 0.152f * areolaScale
        val areolaInnerR = 0.094f * areolaScale
        val areolaCullR = max(areolaOuterR * 1.07f + 0.01f, 0.14f)

        var updatedMask = 0

        fun updateSide(sideCache: BreastSideCache, shiftX: Float, shiftY: Float, sideOffsetVerts: Int, sideBit: Int) {
            if (sideCache.lastRenderedShiftX == shiftX &&
                sideCache.lastRenderedShiftY == shiftY &&
                sideCache.lastRenderedSizeNorm == sizeNorm &&
                sideCache.lastRenderedBoostFrac == boostFrac &&
                sideCache.lastRenderedArmSqueeze == armSqueeze &&
                sideCache.lastAsymmetry == state.astra.asymmetry &&
                sideCache.lastChestBlend == state.astra.chestBlend &&
                sideCache.lastAllFours == allFours
            ) {
                return
            }
            updatedMask = updatedMask or sideBit
            sideCache.lastRenderedShiftX = shiftX
            sideCache.lastRenderedShiftY = shiftY
            sideCache.lastRenderedSizeNorm = sizeNorm
            sideCache.lastRenderedBoostFrac = boostFrac
            sideCache.lastRenderedArmSqueeze = armSqueeze
            sideCache.lastAsymmetry = state.astra.asymmetry
            sideCache.lastAllFours = allFours
            val blendChest = state.astra.chestBlend
            val blendChanged = sideCache.lastChestBlend != blendChest
            sideCache.lastChestBlend = blendChest

            if (blendChanged || !sideCache.staticEdgeTablesReady) {
                val eArr = sideCache.edgeR
                val sW = sideCache.softShiftW
                val cB = sideCache.collarBias
                val nB = sideCache.normalBlend
                for (i in 0 until sideCache.count) {
                    val e = eArr[i]
                    val t = 1f - smoothStep(0.0f, 0.86f, e)
                    sW[i] = t * t * (3f - 2f * t)
                    cB[i] = 0.0028f * smoothStep(0.58f, 0.78f, e) * (1f - smoothStep(0.85f, 0.91f, e)) -
                        0.0068f * smoothStep(0.89f, 1.0f, e)
                    nB[i] = if (blendChest) {
                        val lower = smoothStep(0f, -0.65f, sideCache.localEy[i])
                        smoothStep(0.42f + 0.14f * lower, 0.90f, e)
                    } else smoothStep(0.60f, 0.88f, e)
                }
                sideCache.staticEdgeTablesReady = true
            }

            if (blendChanged || sideCache.lastCollarSizeNorm != sizeNorm || sideCache.lastCollarEffectiveBoost != effectiveBoost) {
                val eArr = sideCache.edgeR
                val cF = sideCache.collarFade
                for (i in 0 until sideCache.count) {
                    val e = eArr[i]
                    cF[i] = when {
                        blendChest -> {
                            // A gradual upper attachment and a shorter, fuller lower fold.
                            // Anchor both to the chest wall, independent of manual drag.
                            val lower = smoothStep(0.02f, -0.58f, sideCache.localEy[i])
                            val start = 0.40f + 0.12f * sizeNorm + 0.045f * effectiveBoost + 0.10f * lower
                            1f - smoothStep(start, 0.975f - 0.065f * lower, e)
                        }
                        e <= collarStart -> 1f
                        e >= collarEnd -> 0f
                        else -> Math.pow((1f - smoothStep(collarStart, collarEnd, e)).toDouble(), collarPow).toFloat()
                    }
                }
                sideCache.lastCollarSizeNorm = sizeNorm
                sideCache.lastCollarEffectiveBoost = effectiveBoost
            }

            val side = sideCache.side
            val sx = shiftX.coerceIn(-1f, 1f) * (0.20f + 0.08f * sizeNorm)
            val sy = shiftY.coerceIn(-1f, 1f) * (0.18f + 0.07f * sizeNorm)
            val medialGather = (-sx * side).coerceIn(-0.14f, 0.22f)
            val liftFullness = (sy * 0.15f).coerceIn(-0.04f, 0.05f)
            val manualMedialT = (medialGather / 0.22f).coerceIn(0f, 1f)

            // Natural closer-set sit with realistic lateral supine settle as size increases
            // Keep the footprint fixed. Offset the mound and its landmarks
            // together, in local coordinates, before gravity and interaction.
            val bias = if (state.astra.asymmetry) side else 0f
            val apexEx = side * (-0.018f + 0.148f * effSupineLatMob - 0.062f * armSqueeze - 0.065f * manualMedialT)
            val apexEy = -(0.085f + 0.055f * sizeNorm) - 0.018f * bias
            val areolaX = 0.98f - 0.035f * bias
            val areolaY = 1.02f - 0.016f * bias
            val latBlendApex = smoothStep(-0.35f, 0.35f, apexEx * side)
            val rxWorldAtApex = BREAST_MEDIAL_R * (1f - latBlendApex) + BREAST_LATERAL_R * latBlendApex
            val areolaLatComp = 1f / (1f + 0.06f * effSupineLatMob * largeT)
            val rxWorldScale = rxWorldAtApex * areolaLatComp

            val medialSpread = (0.88f + 0.14f * sizeNorm + 0.14f * (armSqueeze + manualMedialT)) * footprintScaleX
            val lateralSpread = (0.90f + 0.14f * effSupineLatMob - 0.09f * armSqueeze) * footprintScaleX
            val upperSpread = (1.14f + 0.10f * sizeNorm) * footprintScaleY
            val lowerSpread = (0.86f + 0.14f * sizeNorm) * footprintScaleY
            val moundBaseAmp = 0.485f * moundZScale * (1f + 0.021f * bias) + medialGather * 0.16f + liftFullness
            val latDrapeNorm = (0.035f + 0.085f * effSupineLatMob - 0.075f * armSqueeze - 0.07f * manualMedialT).coerceIn(-0.04f, 0.15f)
            val sideLatDrape = side * latDrapeNorm
            val nySizeTerm = 0.006f + 0.014f * sizeNorm
            val pzShiftCoeff = medialGather * 0.06f - abs(sx) * 0.025f
            val supineLatBase = side * (0.006f + 0.076f * effSupineLatMob)
            // The lower pole's drag along her body: toward her feet on her back (the table's slope), but toward her
            // head on all fours, where her chest is lower than her hips and gravity runs a little up her body
            // (ALL_FOURS_UP has y = -0.233) while the breasts hang to the table.
            val lowerGravBase = if (allFours) 0.010f + 0.024f * sizeNorm else -(0.018f + 0.026f * sizeNorm)
            val upperSlopeGain = 0.08f + 0.05f * effSupineLatMob
            val medialSupineGain = 0.14f * effSupineLatMob * (1f - armSqueeze)
            val lowerPlushGain = 0.04f + 0.07f * sizeNorm
            val latGravGain = 0.04f + 0.14f * effSupineLatMob
            val medCompGain = 0.14f * (armSqueeze + manualMedialT)
            val tailAmp = 0.034f * moundZScale

            val exArr = sideCache.localEx
            val eyArr = sideCache.localEy
            val edgeRArr = sideCache.edgeR
            val collarFadeArr = sideCache.collarFade
            val softShiftWArr = sideCache.softShiftW
            val collarBiasArr = sideCache.collarBias
            val baseXArr = sideCache.baseX
            val baseYArr = sideCache.baseY
            val baseZArr = sideCache.baseZ
            val baseNxArr = sideCache.baseNx
            val baseNyArr = sideCache.baseNy
            val baseNzArr = sideCache.baseNz
            val baseAoArr = sideCache.baseAo
            val basePigArr = sideCache.basePigment

            for (i in 0 until sideCache.count) {
                val ex = exArr[i]
                val ey = eyArr[i]
                val edgeR = edgeRArr[i]
                val collarFade = collarFadeArr[i]
                val softShiftW = softShiftWArr[i]

                val roundedDome: Float
                val moundHeight: Float
                val areolaMask: Float
                val areolaCushion: Float
                val basalGroove: Float
                val nippleDome: Float
                val nippleMask: Float
                val nippleRimAo: Float

                if (collarFade > 0f) {
                    val dxRel = ex - apexEx
                    val dyRel = ey - apexEy
                    val dxLatBlend = smoothStep(-0.36f, 0.36f, dxRel * side)
                    val dyUpBlend = smoothStep(-0.38f, 0.38f, dyRel)
                    val spreadX = medialSpread + (lateralSpread - medialSpread) * dxLatBlend
                    val spreadY = lowerSpread + (upperSpread - lowerSpread) * dyUpBlend
                    val dxA = dxRel / spreadX
                    val dyA = dyRel / spreadY
                    val rawRDome = sqrt(dxA * dxA + dyA * dyA)
                    val rDome = (rawRDome + 0.07f * smoothStep(0.68f, 0.90f, edgeR)).coerceIn(0f, 1f)

                    val lutF = rDome * BREAST_DOME_LUT_STEPS
                    val lutIdx = lutF.toInt().coerceAtMost(BREAST_DOME_LUT_STEPS - 1)
                    val lutFrac = lutF - lutIdx
                    val lowerHalfT = smoothStep(0.32f, -0.34f, dyRel)
                    val domeVal = when {
                        lowerHalfT <= 0f -> upperDomeLut[lutIdx] + (upperDomeLut[lutIdx + 1] - upperDomeLut[lutIdx]) * lutFrac
                        lowerHalfT >= 1f -> lowerDomeLut[lutIdx] + (lowerDomeLut[lutIdx + 1] - lowerDomeLut[lutIdx]) * lutFrac
                        else -> {
                            val uV = upperDomeLut[lutIdx] + (upperDomeLut[lutIdx + 1] - upperDomeLut[lutIdx]) * lutFrac
                            val lV = lowerDomeLut[lutIdx] + (lowerDomeLut[lutIdx + 1] - lowerDomeLut[lutIdx]) * lutFrac
                            uV + (lV - uV) * lowerHalfT
                        }
                    }
                    roundedDome = if (blendChest) {
                        // Keep the apex in place. Ease out of the mound before
                        // the perimeter, with a longer tail toward the axilla.
                        val d2 = rawRDome * rawRDome
                        val ramp = 1f / (1f + d2 * (2.45f + 4.2f * d2))
                        val lower = smoothStep(-0.04f, -0.55f, ey)
                        val blend = smoothStep(0.05f, 0.45f, rawRDome) * (0.96f - 0.68f * lower)
                        (domeVal + (ramp - domeVal) * blend) * collarFade
                    } else domeVal * collarFade

                    val exSide = ex * side
                    val tailOfSpence = tailAmp *
                        smoothStep(-0.08f, 0.48f, exSide) * smoothStep(0.02f, 0.52f, ey) *
                        (1f - smoothStep(0.60f, 0.87f, edgeR)) * collarFade

                    val upperSlopeSoften = 1f - upperSlopeGain * smoothStep(0.14f, 0.86f, ey)
                    val medialSupineSlope = 1f - medialSupineGain * smoothStep(0.12f, -0.56f, exSide)
                    val lowerPlush = 1f + lowerPlushGain * smoothStep(-0.02f, -0.44f, ey) * (1f - smoothStep(0.46f, 0.82f, edgeR))
                    val lateralGravityFull = 1f + latGravGain * smoothStep(0.00f, 0.42f, exSide) * (1f - smoothStep(0.48f, 0.84f, edgeR))
                    val medialCompressFull = 1f + medCompGain *
                        smoothStep(0.14f, -0.58f, exSide) * (1f - smoothStep(0.52f, 0.84f, edgeR))

                    moundHeight = moundBaseAmp *
                        roundedDome * upperSlopeSoften * medialSupineSlope * lowerPlush * lateralGravityFull * medialCompressFull + tailOfSpence

                    val relWx = dxRel * rxWorldScale
                    val relWy = dyRel * BREAST_VERTICAL_R
                    val dist2Apex = relWx * relWx + relWy * relWy
                    if (dist2Apex < areolaCullR * areolaCullR) {
                        val distApexWorld = sqrt(dist2Apex)
                        val ang = kotlin.math.atan2(relWy, relWx)
                        val organicEdge = 1f +
                            0.036f * sin(ang * 3f + side * 1.15f) +
                            0.022f * cos(ang * 5f - side * 0.72f) +
                            0.011f * sin(ang * 7f + side * 2.10f)
                        val distOrg = sqrt((relWx * areolaX).let { it * it } + (relWy * areolaY).let { it * it }) / organicEdge

                        areolaMask = (1f - smoothStep(areolaInnerR, areolaOuterR, distOrg)) * collarFade
                        // Subtle sculpted 3D Montgomery tubercle domes scattered organically around the mid-areola ring
                        val ringEnv = smoothStep(0.050f, 0.068f, distApexWorld) *
                            (1f - smoothStep(areolaOuterR * 0.68f, areolaOuterR * 0.96f, distOrg))
                        val tubWave1 = (0.5f + 0.5f * sin(ang * 9f + side * 1.7f + distApexWorld * 38f)) *
                            (0.5f + 0.5f * cos(distApexWorld * 145f - ang * 2f + side * 0.9f))
                        val tubWave2 = (0.5f + 0.5f * sin(ang * 13f - side * 2.3f - distApexWorld * 52f)) *
                            (0.5f + 0.5f * sin(distApexWorld * 195f + ang * 3f - side * 1.4f))
                        val tubLobe = smoothStep(0.58f, 0.90f, tubWave1) * 0.0020f +
                            smoothStep(0.64f, 0.92f, tubWave2) * 0.0013f
                        areolaCushion = (0.0054f * (1f - smoothStep(0.024f, areolaCushionOuterR, distOrg)) +
                            tubLobe * ringEnv) * collarFade
                        val bgD = (distApexWorld - 0.044f) / 0.0125f
                        basalGroove = if (bgD * bgD < 16f) -0.0036f * exp(-(bgD * bgD)) * collarFade else 0f

                        val nipT = distApexWorld * (1f / 0.038f)
                        nippleDome = if (nipT < 1f) {
                            val roundedCrown = Math.pow((1.0 - Math.pow(nipT.toDouble(), 2.4)), 0.56).toFloat()
                            val crownPebble = 1f + 0.022f * sin(ang * 5f + side * 0.8f) *
                                cos(nipT * 4.5f) * smoothStep(0.10f, 0.68f, nipT) * (1f - smoothStep(0.75f, 0.98f, nipT))
                            0.0355f * roundedCrown * crownPebble * collarFade
                        } else {
                            0f
                        }
                        nippleMask = if (distApexWorld < 0.044f) (1f - smoothStep(0.026f, 0.044f, distApexWorld)) * collarFade else 0f
                        val rimD = (distApexWorld - 0.042f) / 0.0135f
                        nippleRimAo = if (rimD * rimD < 16f) exp(-(rimD * rimD)) * 0.145f * collarFade else 0f
                    } else {
                        areolaMask = 0f
                        areolaCushion = 0f
                        basalGroove = 0f
                        nippleDome = 0f
                        nippleMask = 0f
                        nippleRimAo = 0f
                    }
                } else {
                    roundedDome = 0f
                    moundHeight = 0f
                    areolaMask = 0f
                    areolaCushion = 0f
                    basalGroove = 0f
                    nippleDome = 0f
                    nippleMask = 0f
                    nippleRimAo = 0f
                }

                val totalLift = moundHeight + areolaCushion + basalGroove + nippleDome + collarBiasArr[i]

                // True tangential X/Y radial tissue expansion as size grows toward Full (wider cleavage/ribcage + fuller lower drape)
                val bloomMask = if (roundedDome > 0f && sizeBloom > 0f) roundedDome * (1f - smoothStep(0.62f, 0.88f, edgeR)) else 0f
                val bloomX = if (bloomMask > 0f) ex * 0.155f * sizeBloom * bloomMask else 0f
                val bloomY = if (bloomMask > 0f) (ey * 0.115f - 0.072f * smoothStep(0.22f, -0.68f, ey)) * sizeBloom * bloomMask else 0f

                // Moderate natural lateral settle & gentle lower drape
                val lateralTuckMask = if (roundedDome > 0f) smoothStep(-0.15f, 0.75f, ex * side) * roundedDome else 0f
                val supineLateralShiftX = if (roundedDome > 0f) {
                    supineLatBase * roundedDome * (0.45f + 0.55f * smoothStep(-0.25f, 0.55f, ex * side))
                } else 0f
                val armTuckX = if (roundedDome > 0f && armSqueeze > 0f) {
                    -side * (0.145f * armSqueeze * lateralTuckMask + 0.065f * armSqueeze * roundedDome)
                } else 0f
                val lowerGravityY = if (roundedDome > 0f) {
                    lowerGravBase * roundedDome * (0.45f + 0.55f * smoothStep(0.15f, -0.70f, ey))
                } else 0f

                // Follow local curved ribcage normal cleanly with subtle natural outward orientation
                val nxB = baseNxArr[i] * 0.42f + sideLatDrape * softShiftW
                val nyB = baseNyArr[i] * 0.28f - nySizeTerm * softShiftW
                val nzB = (baseNzArr[i] * 0.58f + 0.42f).coerceAtLeast(0.52f)
                val invDirLen = 1f / sqrt(nxB * nxB + nyB * nyB + nzB * nzB).coerceAtLeast(1e-5f)
                val liftScaled = totalLift * invDirLen

                var px = baseXArr[i] + nxB * liftScaled + sx * softShiftW + bloomX + supineLateralShiftX + armTuckX
                val py = baseYArr[i] + nyB * liftScaled + sy * softShiftW + bloomY + lowerGravityY
                var pz = baseZArr[i] + nzB * liftScaled +
                    pzShiftCoeff * softShiftW +
                    0.038f * armSqueeze * lateralTuckMask

                // Preserve clean non-crossing midline valley even when fuller or pushed inward manually / by arm-spread
                val signedPx = px * side
                val minMidGap = 0.052f
                if (signedPx < 0.115f && roundedDome > 0.01f) {
                    val delta = signedPx - minMidGap
                    val clamped = minMidGap + 0.5f * (delta + sqrt(delta * delta + 0.0014f))
                    px = side * clamped
                    val pressDepth = (0.115f - signedPx).coerceAtLeast(0f)
                    pz += pressDepth * 0.048f * roundedDome
                }

                // Pure torso-matched AO across the breast & chest-wall boundary
                val ao = (baseAoArr[i] * (1f - nippleRimAo)).coerceIn(0.24f, 1f)

                // Exact torso skin wetness match (0.055f) at outer collar, darker matte natural v6.3 areola & nipple finish
                val mucosa = (areolaMask * 0.14f + nippleMask * 0.10f).coerceIn(0f, 0.26f)
                val wetness = (0.055f - areolaMask * 0.028f - nippleMask * 0.006f).coerceIn(0.020f, 0.055f)
                val pigment = (basePigArr[i] + areolaMask * 0.56f + nippleMask * 0.34f).coerceIn(0f, 0.94f)

                val idx = i * stride
                sideBuf[idx] = px; sideBuf[idx + 1] = py; sideBuf[idx + 2] = pz
                sideBuf[idx + 6] = mucosa
                sideBuf[idx + 7] = wetness
                sideBuf[idx + 8] = ao
                sideBuf[idx + 9] = pigment
            }

            computeNormals(sideBuf, sideCache.cols, sideCache.rows, false, false)

            // Smooth normal convergence into the analytical ribcage normals BEFORE the outer skirt tucks in (0.60..0.88)
            val nBlendArr = sideCache.normalBlend
            for (i in 0 until sideCache.count) {
                val nBlend = nBlendArr[i]
                if (nBlend > 0.001f) {
                    val idx = i * stride
                    val invB = 1f - nBlend
                    val mx = sideBuf[idx + 3] * invB + baseNxArr[i] * nBlend
                    val my = sideBuf[idx + 4] * invB + baseNyArr[i] * nBlend
                    val mz = sideBuf[idx + 5] * invB + baseNzArr[i] * nBlend
                    val invLen = 1f / sqrt(mx * mx + my * my + mz * mz).coerceAtLeast(1e-5f)
                    sideBuf[idx + 3] = mx * invLen
                    sideBuf[idx + 4] = my * invLen
                    sideBuf[idx + 5] = mz * invLen
                }
            }

            System.arraycopy(sideBuf, 0, data, sideOffsetVerts * stride, sideCache.count * stride)
        }

        updateSide(cache.left, state.leftBreastX, state.leftBreastY, 0, 1)
        updateSide(cache.right, state.rightBreastX, state.rightBreastY, cache.left.count, 2)
        if (updatedMask != 0) {
            mesh.commitVertices()
        }
        return updatedMask
    }

    internal data class BreastDomeSurfaceTarget(
        val apexX: Float,
        val apexY: Float,
        val apexZ: Float,
        val chestWallZ: Float,
        val radiusXY: Float,
        val moundHeightZ: Float
    )

    /**
     * Evaluates the live world-space breast apex, chest-wall Z, horizontal footprint radius,
     * and dome Z height for `side` (`-1` left, `+1` right), matching [updateBlossomBreastsMesh]
     * across `breastSize` (`0..1`), `betaBreastSizeBoost` (`0..0.5`), and live breast shift.
     */
    internal fun evaluateBreastDomeTarget(
        side: Float,
        breastSize: Float = 0.50f,
        breastBoost: Float = 0f,
        shiftX: Float = 0f,
        shiftY: Float = 0f,
        asymmetry: Boolean = false
    ): BreastDomeSurfaceTarget {
        val sizeNorm = breastSize.coerceIn(0f, 1f)
        val epsY = 0.05f
        val reclineSlope = (BlossomBodyBuilder.mattressSurfaceZ(BREAST_CENTER_Y + epsY) -
            BlossomBodyBuilder.mattressSurfaceZ(BREAST_CENTER_Y - epsY)) / (2f * epsY)
        val supineCos = (1f / sqrt(1f + reclineSlope * reclineSlope)).coerceIn(0f, 1f)
        val gravityMobility = supineCos * (0.22f + 0.78f * sizeNorm)
        val supineFlattenZ = 1f - 0.13f * gravityMobility
        val supineBroaden = 1f / sqrt(supineFlattenZ)
        val boostFrac = breastBoost.coerceIn(0f, 0.50f)
        val effectiveBoost = boostFrac * smoothStep(0.08f, 0.28f, sizeNorm)
        val boostXY = 1f + effectiveBoost * 0.56f
        val boostZ = 1f + effectiveBoost * 1.03f
        val footprintScale = (0.72f + sizeNorm * 0.48f) * (0.95f + 0.05f * supineBroaden) * boostXY
        val moundZScale = (0.60f + sizeNorm * 0.52f) * supineFlattenZ * boostZ

        val sx = shiftX.coerceIn(-1f, 1f) * (0.20f + 0.08f * sizeNorm)
        val sy = shiftY.coerceIn(-1f, 1f) * (0.18f + 0.07f * sizeNorm)
        val medialGather = (-sx * side).coerceIn(-0.14f, 0.22f)
        val liftFullness = (sy * 0.15f).coerceIn(-0.04f, 0.05f)

        val apexEx = side * (-0.018f + 0.148f * gravityMobility)
        val bias = if (asymmetry) side else 0f
        val apexEy = -(0.085f + 0.055f * sizeNorm) - 0.018f * bias
        val latBlendApex = smoothStep(-0.35f, 0.35f, apexEx * side)
        val rxWorld = BREAST_MEDIAL_R * (1f - latBlendApex) + BREAST_LATERAL_R * latBlendApex
        val baseX = side * BREAST_CENTER_AX + apexEx * rxWorld
        val baseY = BREAST_CENTER_Y + apexEy * BREAST_VERTICAL_R
        val wall = BlossomSdfBodyBuilder.sampleTorsoChestWallWrapped(baseX, baseY)
        val moundH = (0.485f * moundZScale * (1f + 0.021f * bias) + medialGather * 0.16f + liftFullness + 0.032f).coerceAtLeast(0.16f)
        val supineLatShiftX = side * (0.006f + 0.076f * gravityMobility) * 0.65f
        val lowerGravY = -(0.018f + 0.026f * sizeNorm) * 0.55f

        val apexX = wall.x + wall.nx * moundH * 0.42f + sx + supineLatShiftX
        val apexY = baseY + wall.ny * moundH * 0.28f + sy + lowerGravY
        val apexZ = wall.z + max(wall.nz, 0.58f) * moundH + medialGather * 0.06f
        val radiusXY = (0.52f * footprintScale).coerceIn(0.36f, 0.92f)
        return BreastDomeSurfaceTarget(
            apexX = apexX,
            apexY = apexY,
            apexZ = apexZ,
            chestWallZ = wall.z,
            radiusXY = radiusXY,
            moundHeightZ = moundH
        )
    }

    /**
     * Evaluates the smooth anterior Z height of the breast dome at `(wx, wy)` for live arm & hand
     * clearance checks (returns `chestWallZ` outside the breast mound).
     */
    internal fun evaluateBreastSurfaceZAt(
        wx: Float,
        wy: Float,
        target: BreastDomeSurfaceTarget
    ): Float {
        val dx = (wx - target.apexX) / (target.radiusXY * 1.18f).coerceAtLeast(0.25f)
        val dy = (wy - target.apexY) / (target.radiusXY * 1.12f).coerceAtLeast(0.25f)
        val r = sqrt(dx * dx + dy * dy).coerceIn(0f, 1f)
        val cosDome = cos(r * (PI.toFloat() * 0.5f)).coerceAtLeast(0f)
        val domeFrac = Math.pow(cosDome.toDouble(), 1.55).toFloat()
        return target.chestWallZ + (target.apexZ - target.chestWallZ) * domeFrac
    }

    /**
     * Evaluates the live world-space center of Blossom's lips (`origin`) plus outward face normal
     * (`forward`) and head-up direction (`up`), tracking live `headTurn`, `headPitch`, and `headRollOffset`.
     */
    internal fun evaluateMouthFrameWorld(
        headTurn: Float = 0f,
        headPitch: Float = 0f,
        headRollOffset: Float = 0f
    ): Triple<BlossomArmIkRig.Vec3, BlossomArmIkRig.Vec3, BlossomArmIkRig.Vec3> {
        val cArr = transformHeadPoint(0f, -0.440f, 0.775f, headTurn, headPitch, headRollOffset)
        val fArr = transformHeadPoint(0f, -0.440f, 0.975f, headTurn, headPitch, headRollOffset)
        val uArr = transformHeadPoint(0f, -0.240f, 0.775f, headTurn, headPitch, headRollOffset)
        val origin = BlossomArmIkRig.Vec3(cArr[0], cArr[1], cArr[2])
        val forward = BlossomArmIkRig.Vec3(fArr[0] - cArr[0], fArr[1] - cArr[1], fArr[2] - cArr[2]).normalized()
        val up = BlossomArmIkRig.Vec3(uArr[0] - cArr[0], uArr[1] - cArr[1], uArr[2] - cArr[2]).normalized()
        return Triple(origin, forward, up)
    }

    // -------------------------------------------------------------------------
    // 3. SCULPTURAL REALISTIC FEMININE HEAD & FACE (120x108, OUTWARD CCW!)
    //    theta runs BOTTOM-TO-TOP (PI -> 0) so d/dc=+X, d/dr=+Y => +Z OUTWARD!
    // -------------------------------------------------------------------------
    internal const val HEAD_COLS = 120
    internal const val HEAD_ROWS = 108
    internal const val V83_HEAD_COLS = 340
    internal const val V83_HEAD_ROWS = 300
    internal const val EAR_COLS = 28
    internal const val EAR_ROWS = 24

    internal fun evaluateHeadRowTheta(
        r: Int,
        rows: Int,
        betaV83AnatomicalFaceSculpt: Boolean = false
    ): Float {
        val vRaw = 1f - (r.toFloat() / (rows - 1))
        val vCentered = vRaw * 2f - 1f
        if (betaV83AnatomicalFaceSculpt) {
            // Smooth C-infinity strictly monotonic vertical warp packing ~1.5x finer row density
            // across eyebrows, almond eyes, nose wings/nostrils, philtrum, lips, and chin!
            val dx = vCentered - 0.05f
            val dx2 = dx * dx
            val fVal = 0.44f * vCentered + 0.24f * dx2 * dx + 0.32f * dx2 * dx2 * dx
            val tNorm = ((fVal + 1.1262401f) / 2.0196200f).coerceIn(0.004f, 0.996f)
            return tNorm * PI.toFloat()
        }
        val vCluster = 0.66f * vCentered + 0.34f * vCentered * vCentered * vCentered
        return ((vCluster + 1f) * 0.5f).coerceIn(0.004f, 0.996f) * PI.toFloat()
    }

    fun buildBlossomHeadMesh(
        buildIndices: (Int, Int) -> ShortArray,
        computeNormals: (FloatArray, Int, Int, Boolean, Boolean) -> Unit,
        betaV4FacialStructure: Boolean = false,
        betaV4EyesAndEyelids: Boolean = false,
        betaV4MouthAndJaw: Boolean = false,
        betaV5PortraitFace: Boolean = false,
        betaClassicFacePolish: Boolean = false,
        betaV81EyelidAndEyeRealism: Boolean = false,
        betaV81NoseAndLipMouth: Boolean = false,
        betaV81FacialContourAndSkin: Boolean = false,
        betaV82FacialSculptAndNose: Boolean = false,
        betaV82EyelidEyeIntegration: Boolean = false,
        betaV83AnatomicalFaceSculpt: Boolean = false
    ): DynamicGlMesh {
        if (betaV5PortraitFace) {
            return BlossomPortraitHeadV5Builder.buildPortraitHeadMesh(buildIndices, computeNormals)
        }
        val polish = betaClassicFacePolish
        val useV4Eyes = betaV4EyesAndEyelids
        val v83Face = betaV83AnatomicalFaceSculpt
        val v81Eyes = betaV81EyelidAndEyeRealism && !betaV4EyesAndEyelids
        val v82Eyes = (betaV82EyelidEyeIntegration || v83Face) && !betaV4EyesAndEyelids
        val v81NoseLip = betaV81NoseAndLipMouth
        val v81Contour = betaV81FacialContourAndSkin
        val v82Sculpt = betaV82FacialSculptAndNose || v83Face
        val cols = if (v83Face) V83_HEAD_COLS else HEAD_COLS
        val rows = if (v83Face) V83_HEAD_ROWS else HEAD_ROWS
        val headVerts = cols * rows
        val headTriIndices = (cols - 1) * (rows - 1) * 6
        val vertsPerEar = EAR_COLS * EAR_ROWS
        val trisPerEar = (EAR_COLS - 1) * (EAR_ROWS - 1) * 6
        val totalVerts = headVerts + vertsPerEar * 2
        val totalIndices = headTriIndices + trisPerEar * 2
        val mesh = DynamicGlMesh(totalVerts, totalIndices)
        val combinedShortIndices = if (!mesh.usesIntIndices) ShortArray(totalIndices) else null
        val combinedIntIndices = if (mesh.usesIntIndices) IntArray(totalIndices) else null
        if (combinedIntIndices != null) {
            var k = 0
            for (r in 0 until rows - 1) {
                val rowBase = r * cols
                val nextRowBase = (r + 1) * cols
                for (c in 0 until cols - 1) {
                    val i0 = rowBase + c
                    val i1 = i0 + 1
                    val i2 = nextRowBase + c
                    val i3 = i2 + 1
                    combinedIntIndices[k++] = i0
                    combinedIntIndices[k++] = i1
                    combinedIntIndices[k++] = i2
                    combinedIntIndices[k++] = i1
                    combinedIntIndices[k++] = i3
                    combinedIntIndices[k++] = i2
                }
            }
        } else {
            val headIndices = buildIndices(cols, rows)
            System.arraycopy(headIndices, 0, combinedShortIndices!!, 0, headIndices.size)
        }

        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        for (r in 0 until rows) {
            // Run v from 0 (neck/chin bottom, theta = PI) UP to 1 (crown top, theta = 0) -> strictly +Y!
            val theta = evaluateHeadRowTheta(r, rows, betaV83AnatomicalFaceSculpt = v83Face)
            val sinT = sin(theta)
            val cosT = cos(theta)

            for (c in 0 until cols) {
                // v83 concentrates ~1.5x finer horizontal spacing across anterior eyes, nostrils, philtrum & lips
                // while keeping back-of-head/hair skull contour identical!
                val uRaw = (c.toFloat() / (cols - 1)) * 2f - 1f
                val uRaw2 = uRaw * uRaw
                val uCluster = if (v83Face) {
                    0.42f * uRaw + 0.24f * uRaw2 * uRaw + 0.34f * uRaw2 * uRaw2 * uRaw
                } else {
                    0.62f * uRaw + 0.38f * uRaw2 * uRaw
                }
                val phi = uCluster * PI.toFloat()
                val sinP = sin(phi)
                val cosP = cos(phi)

                // v72.0 / v76.0 / v83.0 Classic soft feminine heart-oval skull & bone structure
                val yScale = 0.885f + 0.068f * smoothStep(-0.35f, 0.35f, cosT)
                val rawY = cosT * yScale
                val frontFace = smoothStep(-0.12f, 0.48f, cosP)

                val lowerFaceT = smoothStep(0.08f, -0.78f, rawY)
                // v83 pre-regression baseline feminine oval skull & bone structure
                val jawAngleAmp = if (betaV5PortraitFace) 0.018f else if (v83Face) 0.012f else if (v82Sculpt) 0.024f else 0.056f
                val jawAngle = 1f + jawAngleAmp * exp(-((rawY + 0.44f) / 0.24f).let { it * it }) *
                    smoothStep(if (v83Face) 0.36f else 0.38f, 0.86f, abs(sinP)) * smoothStep(-0.32f, 0.34f, cosP)
                val jawTaper = if (v83Face) {
                    1f - 0.285f * lowerFaceT * lowerFaceT * (0.46f + 0.54f * frontFace)
                } else {
                    val jawTaperAmp = if (betaV5PortraitFace) 0.332f else if (v82Sculpt) 0.314f else 0.278f
                    1f - jawTaperAmp * lowerFaceT * lowerFaceT * (0.46f + 0.54f * frontFace)
                }
                val chinRound = 1f - (if (betaV5PortraitFace) 0.055f else if (v83Face) 0.044f else if (v82Sculpt) 0.058f else 0.072f) *
                    smoothStep(if (v83Face) -0.56f else -0.54f, if (v83Face) -0.84f else -0.84f, rawY) * frontFace
                val templeHollow = 1f - (if (v83Face) 0.024f else 0.032f) * exp(-((rawY - 0.22f) / 0.30f).let { it * it }) * smoothStep(0.40f, 0.88f, abs(sinP))
                val alienMidfaceTrim = if (v83Face) {
                    1f - 0.052f * smoothStep(-0.18f, 0.36f, cosP) * smoothBell(rawY, -0.30f, 0.14f, 0.22f)
                } else 1f
                val cheekPlaneSlim = if (v83Face) {
                    1f - 0.026f * exp(-((rawY + 0.24f) / 0.24f).let { it * it }) * smoothStep(0.42f, 0.88f, abs(sinP)) * frontFace
                } else if (betaV5PortraitFace) {
                    1f - 0.032f * exp(-((rawY + 0.16f) / 0.24f).let { it * it }) * smoothStep(0.46f, 0.90f, abs(sinP)) * frontFace
                } else if (v82Sculpt) {
                    1f - 0.028f * exp(-((rawY + 0.14f) / 0.25f).let { it * it }) * smoothStep(0.44f, 0.90f, abs(sinP)) * frontFace
                } else {
                    1f - 0.022f * exp(-((rawY + 0.06f) / 0.24f).let { it * it }) * smoothStep(0.48f, 0.90f, abs(sinP)) * frontFace
                }
                val craniumBackFull = 1f + 0.07f * exp(-((rawY - 0.16f) / 0.48f).let { it * it }) * smoothStep(0.10f, 0.80f, -cosP)

                var lx = sinT * sinP * 0.624f * jawAngle * jawTaper * chinRound * templeHollow * alienMidfaceTrim * cheekPlaneSlim
                var ly = if (v83Face) {
                    val chinFloorT = smoothStep(-0.54f, -0.88f, rawY)
                    val lateralJawSweep = 0.040f * smoothStep(0.34f, 0.88f, abs(sinP)) * smoothStep(-0.36f, 0.42f, cosP) *
                        smoothStep(-0.34f, -0.74f, rawY)
                    val organicSubmentalLift = 0.042f * smoothStep(0.755f * PI.toFloat(), 0.905f * PI.toFloat(), theta) *
                        (1f - smoothStep(0.60f, 0.92f, cosP) * (1f - smoothStep(0.815f * PI.toFloat(), 0.905f * PI.toFloat(), theta)))
                    rawY + 0.112f * chinFloorT * chinFloorT + lateralJawSweep + organicSubmentalLift
                } else {
                    rawY
                }
                var lz = sinT * cosP * 0.745f * craniumBackFull

                // Orthognathic anterior facial scaffold counteracting spherical sin(theta) Z-collapse in midface, maxilla & chin!
                if (cosP > 0f) {
                    val axPre = abs(lx)
                    val antPlaneW = smoothStep(0.04f, 0.60f, cosP)
                    if (v83Face) {
                        val foreheadPlane = 0.008f * smoothStep(0.24f, 0.72f, ly) * cosP * cosP
                        val maxillaArchZ = 0.048f * exp(-((axPre / 0.295f).let { it * it } + ((ly + 0.400f) / 0.175f).let { it * it })) * antPlaneW
                        val chinOrthoZ = 0.122f * smoothStep(-0.42f, -0.60f, rawY) *
                            (1f - smoothStep(-0.62f, -0.78f, rawY)) * exp(-((axPre / 0.225f).let { it * it })) * antPlaneW
                        val jawLineY = -0.615f + 0.285f * smoothStep(0.06f, 0.44f, axPre)
                        val mandibleBody = 0.015f * exp(-((ly - jawLineY) / 0.112f).let { it * it }) *
                            smoothStep(0.52f, 0.12f, axPre) * smoothStep(-0.10f, 0.44f, cosP)
                        val malarArch = 0.034f * exp(-(((axPre - 0.278f) / 0.178f).let { it * it } + ((ly + 0.064f) / 0.152f).let { it * it })) *
                            smoothStep(0.04f, 0.56f, cosP)
                        lx += (if (sinP >= 0f) 1f else -1f) * (mandibleBody * 0.10f)
                        lz += foreheadPlane + maxillaArchZ + chinOrthoZ + mandibleBody * 0.66f + malarArch * 0.92f
                    } else {
                        // v82 gently softens forehead profile curve while preserving Classic head height & bangs fit
                        val foreheadPlane = (if (betaV5PortraitFace) 0.024f else if (v82Sculpt) 0.006f else -0.018f) * smoothStep(0.24f, 0.72f, ly) * cosP * cosP
                        // v82 eases maxillary carrier so side-profile lips sit organically without protruding shelf
                        val maxillaArchZ = (if (betaV5PortraitFace) 0.022f else if (v82Sculpt) 0.020f else if (polish) 0.030f else 0.044f) *
                            exp(-((axPre / 0.30f).let { it * it } + ((ly + 0.40f) / 0.205f).let { it * it })) * antPlaneW
                        // v82 refines chin & under-chin sweep into a crisp ~105° feminine cervicomental angle (ZERO heavy sag!)
                        val chinOrthoZ = if (betaV5PortraitFace) {
                            0.152f * smoothStep(-0.26f, -0.66f, rawY) *
                                (1f - smoothStep(-0.67f, -0.82f, rawY)) * exp(-((axPre / 0.27f).let { it * it })) * antPlaneW
                        } else if (v82Sculpt) {
                            0.148f * smoothStep(-0.24f, -0.64f, rawY) *
                                (1f - smoothStep(-0.64f, -0.79f, rawY)) * exp(-((axPre / 0.28f).let { it * it })) * antPlaneW
                        } else if (v81Contour) {
                            0.158f * smoothStep(-0.24f, -0.65f, rawY) *
                                (1f - smoothStep(-0.65f, -0.82f, rawY)) * exp(-((axPre / 0.35f).let { it * it })) * antPlaneW
                        } else {
                            0.164f * smoothStep(-0.24f, -0.66f, rawY) *
                                (1f - smoothStep(-0.68f, -0.87f, rawY)) * exp(-((axPre / 0.43f).let { it * it })) * antPlaneW
                        }
                        // Sculpted mandibular body border curving smoothly from soft gonial angle forward into the rounded chin
                        val jawLineY = -0.68f + 0.24f * smoothStep(0.08f, 0.46f, axPre)
                        val mandibleBody = (if (betaV5PortraitFace) 0.017f else if (v82Sculpt) 0.018f else if (v81Contour) 0.024f else 0.028f) *
                            exp(-((ly - jawLineY) / 0.102f).let { it * it }) *
                            smoothStep(0.56f, 0.14f, axPre) * smoothStep(-0.08f, 0.44f, cosP)
                        // Graceful high anterior malar/zygomatic cheekbone support matching reference portraits
                        val malarArch = (if (betaV5PortraitFace) 0.032f else if (v82Sculpt) 0.034f else if (v81Contour) 0.035f else 0.030f) *
                            exp(-(((axPre - (if (v82Sculpt) 0.314f else 0.328f)) / 0.172f).let { it * it } +
                                ((ly + (if (v82Sculpt) 0.044f else 0.056f)) / 0.146f).let { it * it })) *
                            smoothStep(0.06f, 0.52f, cosP)
                        lx += (if (sinP >= 0f) 1f else -1f) * (mandibleBody * (if (v82Sculpt) 0.16f else 0.22f) + malarArch * 0.20f)
                        lz += foreheadPlane + maxillaArchZ + chinOrthoZ + mandibleBody * 0.78f + malarArch * 0.90f
                    }
                }

                // Smooth C2 submental floor mask easing gradually beneath chin pogonion into the neck cylinder (zero flat shelf or double-chin!)
                val submentalT = if (v83Face) {
                    val subLin = smoothStep(0.790f * PI.toFloat(), 0.965f * PI.toFloat(), theta)
                    subLin * (0.25f + 0.75f * subLin)
                } else {
                    val subStart = if (betaV5PortraitFace) 0.812f * PI.toFloat() else if (v82Sculpt) 0.796f * PI.toFloat() else if (v81Contour) 0.818f * PI.toFloat() else 0.835f * PI.toFloat()
                    val submentalLin = smoothStep(subStart, 0.985f * PI.toFloat(), theta)
                    submentalLin * submentalLin
                }

                val ax = abs(lx)
                var dzFace = 0f
                var faceMucosa = 0f
                var faceWetness = 0.030f
                var faceAo = 1f
                var facePigment = 0.008f

                if (cosP > 0.12f && submentalT < 0.45f) {
                    val fW = smoothStep(0.12f, 0.52f, cosP) * (1f - submentalT)

                    // 1. Youthful Feminine 3D Facial Planes
                    val zygomaCheek = (if (v83Face) 0.036f else if (betaV5PortraitFace) 0.047f else if (v82Sculpt) 0.044f else if (betaV4FacialStructure) 0.050f else if (v81Contour) 0.048f else 0.043f) *
                        exp(-(((ax - (if (v83Face) 0.292f else if (betaV5PortraitFace) 0.324f else if (v82Sculpt) 0.315f else 0.334f)) / (if (v83Face) 0.168f else 0.144f)).let { it * it } +
                            ((ly + (if (v83Face) 0.058f else if (betaV5PortraitFace) 0.054f else if (v82Sculpt) 0.045f else 0.064f)) / (if (v83Face) 0.140f else 0.118f)).let { it * it }))
                    val anteriorCheekApple = if (v83Face) {
                        0.0165f * exp(-(((ax - 0.220f) / 0.132f).let { it * it } + ((ly + 0.118f) / 0.118f).let { it * it }))
                    } else 0f
                    val malarLightShelf = (if (v83Face) 0.0140f else if (betaV5PortraitFace) 0.0165f else if (v82Sculpt) 0.0155f else if (betaV4FacialStructure) 0.0175f else if (v81Contour) 0.0160f else 0.0125f) *
                        exp(-(((ax - (if (v83Face) 0.258f else if (v82Sculpt) 0.270f else 0.282f)) / (if (v83Face) 0.132f else 0.110f)).let { it * it } +
                            ((ly + (if (v83Face) 0.064f else if (v82Sculpt) 0.048f else 0.058f)) / (if (v83Face) 0.092f else 0.072f)).let { it * it }))
                    val subMalarRoll = (if (v83Face) -0.0068f else if (betaV5PortraitFace) -0.0110f else if (v82Sculpt) -0.0095f else if (betaV4FacialStructure) -0.0082f else if (v81Contour) -0.0078f else -0.0056f) *
                        exp(-(((ax - (if (v83Face) 0.368f else 0.386f)) / (if (v83Face) 0.136f else 0.112f)).let { it * it } + ((ly + (if (v83Face) 0.224f else 0.200f)) / (if (v83Face) 0.128f else 0.106f)).let { it * it }))
                    val cheekSoftFull = (if (v83Face) 0.0160f else if (betaV5PortraitFace) 0.010f else if (v82Sculpt) 0.014f else if (v81Contour) 0.020f else 0.023f) *
                        exp(-(((ax - (if (v83Face) 0.246f else 0.258f)) / (if (v83Face) 0.156f else 0.144f)).let { it * it } + ((ly + (if (v83Face) 0.232f else 0.232f)) / (if (v83Face) 0.146f else 0.136f)).let { it * it }))
                    val buccalSoftHollow = (if (v83Face) -0.0055f else if (betaV5PortraitFace) -0.0130f else if (v82Sculpt) -0.0098f else if (betaV4FacialStructure) -0.0085f else if (v81Contour) -0.0072f else -0.0058f) *
                        exp(-(((ax - 0.304f) / (if (v83Face) 0.138f else 0.122f)).let { it * it } + ((ly + 0.365f) / (if (v83Face) 0.132f else 0.118f)).let { it * it }))
                    val chinForm = if (v83Face) {
                        0.052f * exp(-((ax / 0.134f).let { it * it } + ((ly + 0.610f) / 0.084f).let { it * it }))
                    } else if (betaV5PortraitFace) {
                        0.072f * exp(-((ax / 0.125f).let { it * it } + ((ly + 0.665f) / 0.088f).let { it * it }))
                    } else if (v82Sculpt) {
                        0.062f * exp(-((ax / 0.136f).let { it * it } + ((ly + 0.668f) / 0.086f).let { it * it }))
                    } else {
                        (if (betaV4FacialStructure) 0.057f else if (v81Contour) 0.056f else 0.053f) *
                            exp(-((ax / (if (v81Contour) 0.154f else 0.162f)).let { it * it } + ((ly + (if (v81Contour) 0.684f else 0.690f)) / 0.092f).let { it * it }))
                    }
                    val jawRimDef = (if (v83Face) 0.014f else if (betaV5PortraitFace) 0.014f else if (v82Sculpt) 0.020f else if (betaV4FacialStructure) 0.034f else if (v81Contour) 0.032f else 0.029f) *
                        exp(-(((ax - (if (v83Face) 0.232f else 0.248f)) / (if (v83Face) 0.144f else 0.130f)).let { it * it } + ((ly + (if (v83Face) 0.562f else 0.586f)) / (if (v83Face) 0.094f else 0.080f)).let { it * it }))
                    val browArchY = evaluateBrowArchY(ax, betaV5PortraitFace = betaV5PortraitFace, betaV83AnatomicalFaceSculpt = v83Face)
                    val browBone = (if (v83Face) 0.0220f else if (betaV5PortraitFace) 0.028f else if (v82Sculpt) 0.032f else if (betaV4FacialStructure) 0.038f else if (v81Contour) 0.037f else 0.035f) *
                        exp(-(((ax - 0.256f) / (if (v83Face) 0.205f else 0.200f)).let { it * it } + ((ly - browArchY) / (if (v83Face) 0.076f else 0.064f)).let { it * it }))
                    val orbitalRimSup = (if (v83Face) 0.0080f else if (betaV5PortraitFace) 0.0085f else if (v82Sculpt) 0.0110f else if (betaV4FacialStructure) 0.0130f else if (v81Contour) 0.0125f else 0.0095f) *
                        exp(-(((ax - 0.264f) / 0.160f).let { it * it } + ((ly - (browArchY - 0.024f)) / (if (v83Face) 0.044f else 0.035f)).let { it * it }))
                    val glabellaBridge = (if (v83Face) 0.0160f else if (betaV5PortraitFace) 0.016f else 0.020f) *
                        exp(-((ax / (if (v83Face) 0.098f else 0.088f)).let { it * it } + ((ly - (if (v83Face) 0.142f else 0.138f)) / (if (v83Face) 0.074f else 0.064f)).let { it * it }))
                    val tearTrough = (if (v83Face) -0.0045f else if (betaV5PortraitFace) -0.0065f else if (v82Sculpt) -0.0065f else if (betaV4FacialStructure) -0.0088f else if (v81Contour) -0.0085f else -0.0110f) *
                        exp(-(((ax - 0.244f) / 0.136f).let { it * it } + ((ly + 0.058f) / 0.050f).let { it * it }))
                    val nasolabialSoft = (if (v83Face) 0.0045f else if (betaV5PortraitFace) 0.0045f else if (v82Sculpt) 0.0052f else if (betaV4FacialStructure) 0.0080f else if (v81Contour) 0.0078f else 0.0098f) *
                        exp(-(((ax - 0.180f) / 0.104f).let { it * it } + ((ly + 0.296f) / 0.122f).let { it * it }))
                    dzFace += (zygomaCheek + anteriorCheekApple + malarLightShelf + subMalarRoll + cheekSoftFull + buccalSoftHollow +
                        chinForm + jawRimDef + browBone + orbitalRimSup + glabellaBridge + tearTrough + nasolabialSoft) * fW

                    // 2. Seated Almond Eyes with Clean Silky Eyelids & Seamless Continuous Canthus Corners
                    val exEye = (ax - 0.256f) / (if (v83Face) 0.146f else 0.142f)
                    val eyEye = (ly - 0.036f) / (if (v83Face) 0.088f else 0.086f)
                    val orbitR2 = exEye * exEye * 0.54f + eyEye * eyEye * 0.48f
                    val lateralOrbitGuard = if (useV4Eyes || polish || v81Eyes || v82Eyes) (1f - (if (v83Face) 0.52f else if (v82Eyes || v81Eyes) 0.48f else 0.42f) * smoothStep(0.30f, 0.41f, ax)) else 1f
                    val orbitHollow = (if (v83Face) -0.068f else if (betaV5PortraitFace) -0.072f else if (v82Eyes) -0.076f else -0.082f) * exp(-orbitR2 * 1.48f) * lateralOrbitGuard
                    val outerCanthusWrap = if (useV4Eyes || polish || v81Eyes || v82Eyes) {
                        (if (v83Face) 0.038f else if (v82Eyes || v81Eyes) 0.038f else if (polish && !useV4Eyes) 0.032f else 0.036f) *
                            exp(-(((ax - (if (v83Face) 0.392f else 0.394f)) / 0.064f).let { it * it } + ((ly - 0.042f) / 0.068f).let { it * it }))
                    } else 0f

                    val eyeHalfWHead = if (v83Face) V83_EYE_HALF_W else 0.126f
                    val eyeU = ((ax - 0.256f) / eyeHalfWHead).coerceIn(-1.25f, 1.25f)
                    val upperLidY = evaluateUpperLidY(eyeU, betaV5PortraitFace = betaV5PortraitFace, betaV82EyelidEyeIntegration = v82Eyes, betaV83AnatomicalFaceSculpt = v83Face)
                    val lowerLidY = evaluateLowerLidY(eyeU, betaV5PortraitFace = betaV5PortraitFace, betaV82EyelidEyeIntegration = v82Eyes, betaV83AnatomicalFaceSculpt = v83Face)
                    val useSmoothAperture = useV4Eyes || v81Eyes || v82Eyes
                    val insideAperture = if (v83Face) {
                        val horizApW = 1f - smoothStep(0.86f, 0.98f, abs(eyeU))
                        if (horizApW > 0.001f) {
                            val apSoft = 0.0085f
                            val apPad = 0.0036f
                            smoothStep(lowerLidY - apPad - apSoft, lowerLidY - apPad + apSoft, ly) *
                                (1f - smoothStep(upperLidY + apPad - apSoft, upperLidY + apPad + apSoft, ly)) * horizApW
                        } else 0f
                    } else if (abs(eyeU) < (if (useSmoothAperture) 0.995f else 0.985f)) {
                        val apSoft = if (useSmoothAperture) 0.0070f else 0.0056f
                        val apPad = if (useV4Eyes) 0.0038f else if (v82Eyes) 0.0030f else if (v81Eyes) 0.0034f else 0f
                        smoothStep(lowerLidY - apPad - apSoft, lowerLidY - apPad + apSoft, ly) *
                            (1f - smoothStep(upperLidY + apPad - apSoft, upperLidY + apPad + apSoft, ly))
                    } else 0f

                    val apertureRecess = (if (v83Face) -0.142f else if (useV4Eyes) -0.142f else if (v82Eyes) -0.144f else if (v81Eyes) -0.140f else -0.126f) * insideAperture
                    val lidSpanW = smoothStep(1.04f, 0.52f, abs(eyeU))
                    val upperLidRim = (if (v83Face) 0.0f else if (betaV5PortraitFace) 0.0085f else if (v82Eyes) 0.0095f else if (v81Eyes) 0.0125f else 0.0155f) *
                        exp(-((ly - (upperLidY + 0.0075f)) / 0.0115f).let { it * it }) * lidSpanW
                    val lowerLidRim = (if (v83Face) 0.0f else if (betaV5PortraitFace) 0.0062f else if (v82Eyes) 0.0068f else if (v81Eyes) 0.0092f else 0.0110f) *
                        exp(-((ly - (lowerLidY - 0.0068f)) / 0.0105f).let { it * it }) * lidSpanW
                    val upperLidFold = (if (v83Face) 0.0300f else if (betaV5PortraitFace) 0.032f else if (v82Eyes) 0.034f else if (v81Eyes) 0.038f else 0.043f) *
                        exp(-((ly - (upperLidY + 0.0180f)) / (if (v83Face) 0.0195f else 0.0168f)).let { it * it }) * smoothStep(1.05f, 0.46f, abs(eyeU))
                    val upperCrease = (if (v83Face) -0.0205f else if (betaV5PortraitFace) -0.0205f else if (v82Eyes) -0.0220f else if (v81Eyes) -0.0255f else -0.0285f) *
                        exp(-((ly - (upperLidY + (if (v83Face) 0.0320f else 0.0360f))) / 0.0115f).let { it * it }) *
                        smoothStep(if (v83Face) 0.98f else 1.02f, if (v83Face) 0.42f else 0.46f, abs(eyeU))
                    val lowerLidMargin = (if (v83Face) 0.0175f else if (betaV5PortraitFace) 0.0175f else if (v82Eyes) 0.0190f else if (v81Eyes) 0.0235f else 0.0265f) *
                        exp(-((ly - (lowerLidY - 0.0150f)) / (if (v83Face) 0.0185f else 0.0156f)).let { it * it }) * smoothStep(1.04f, 0.50f, abs(eyeU))
                    val innerCanthusAx = 0.135f
                    val innerCanthusMask = exp(-(((ax - innerCanthusAx) / 0.021f).let { it * it } + ((ly - 0.030f) / 0.016f).let { it * it }))
                    val innerCanthusPocket = (if (v83Face) -0.0125f else -0.0155f) * innerCanthusMask
                    dzFace += (orbitHollow + outerCanthusWrap + apertureRecess + upperLidRim + lowerLidRim + upperLidFold +
                        upperCrease + lowerLidMargin + innerCanthusPocket) * fW

                    // Clean, coherent feminine eyebrows + refined upper lash tight-line
                    val lashThick = 0.0072f + 0.0024f * smoothStep(-0.20f, 0.88f, eyeU)
                    val lashLine = exp(-((ly - (upperLidY + 0.0024f)) / lashThick).let { it * it }) * smoothStep(1.00f, 0.58f, abs(eyeU))
                    val lowerLash = exp(-((ly - (lowerLidY - 0.0020f)) / 0.0046f).let { it * it }) * smoothStep(0.80f, 0.30f, abs(eyeU)) *
                        (if (v83Face) 0.06f else if (betaV5PortraitFace) 0.14f else if (v82Eyes) 0.10f else 0.055f)
                    val browThickness = (if (betaV5PortraitFace) 0.0172f else 0.0158f) * (1f - 0.50f * smoothStep(0.285f, 0.468f, ax))
                    val browMask = exp(-((ly - browArchY) / browThickness).let { it * it }) *
                        smoothStep(0.092f, 0.145f, ax) * (1f - smoothStep(0.405f, 0.474f, ax))

                    // 3. Natural Petite Feminine Nose (reverted to pre-regression v83 baseline)
                    val alarCreaseMask: Float
                    val nostrilAx: Float
                    val nostrilYCenter: Float
                    if (v83Face) {
                        val nasionDip = -0.0125f * exp(-((ax / 0.068f).let { it * it } + ((ly - 0.068f) / 0.052f).let { it * it }))
                        val tNose = ((0.068f - ly) / 0.262f).coerceIn(0f, 1f)
                        val bridgeW = 0.030f + 0.014f * smoothStep(0.068f, -0.194f, ly)
                        val bridgeSpan = smoothStep(0.112f, 0.044f, ly) * (1f - smoothStep(-0.180f, -0.248f, ly))
                        val dorsalProfile = 0.022f + 0.044f * tNose * (0.82f + 0.18f * tNose)
                        val noseBridge = dorsalProfile * exp(-((ax / bridgeW).let { it * it })) * bridgeSpan
                        val nasalSidewallBlend = 0.0085f * exp(-(((ax - 0.066f) / 0.058f).let { it * it })) * smoothBell(ly, -0.212f, 0.042f, 0.072f)
                        val noseTip = 0.044f * exp(-((ax / 0.064f).let { it * it } + ((ly + 0.194f) / 0.056f).let { it * it }))
                        val infratipRound = 0.0160f * exp(-((ax / 0.052f).let { it * it } + ((ly + 0.212f) / 0.032f).let { it * it }))
                        val noseTipFacet = 0.0038f * exp(-(((ax - 0.020f) / 0.026f).let { it * it } + ((ly + 0.194f) / 0.026f).let { it * it }))
                        val noseAla = 0.038f * exp(-(((ax - 0.061f) / 0.032f).let { it * it } + ((ly + 0.208f) / 0.034f).let { it * it }))
                        alarCreaseMask = exp(-(((ax - 0.088f) / 0.018f).let { it * it } + ((ly + 0.208f) / 0.034f).let { it * it }))
                        val alarCrease = -0.0115f * alarCreaseMask
                        nostrilAx = 0.035f
                        nostrilYCenter = 0.222f
                        val ndx = ax - nostrilAx
                        val ndy = ly + nostrilYCenter
                        val nRotU = ndx * 0.883f - ndy * 0.469f
                        val nRotV = ndx * 0.469f + ndy * 0.883f
                        val nostrilMask = exp(-((nRotU / 0.0155f).let { it * it } + (nRotV / 0.0095f).let { it * it }))
                        val nostrilCut = -0.0315f * nostrilMask
                        val columella = 0.0185f * exp(-((ax / 0.0200f).let { it * it } + ((ly + 0.222f) / 0.022f).let { it * it }))
                        val infraTipUndercut = -0.0055f * exp(-((ax / 0.052f).let { it * it } + ((ly + 0.240f) / 0.022f).let { it * it }))
                        val nostrilSill = 0.0078f * exp(-(((ax - nostrilAx) / 0.024f).let { it * it } + ((ly + 0.244f) / 0.014f).let { it * it }))
                        val philtrumDimple = -0.0068f * exp(-((ax / 0.025f).let { it * it })) * smoothBell(ly, -0.354f, -0.256f, 0.028f)
                        val philtralCols = 0.0052f * exp(-(((ax - 0.033f) / 0.017f).let { it * it })) * smoothBell(ly, -0.358f, -0.260f, 0.026f)
                        dzFace += (nasionDip + noseBridge + nasalSidewallBlend + noseTip + infratipRound + noseTipFacet + noseAla +
                            alarCrease + nostrilCut + columella + infraTipUndercut + nostrilSill + philtrumDimple + philtralCols) * fW
                    } else {
                        val nasionDip = (if (v82Sculpt) -0.0138f else if (betaV5PortraitFace || polish) -0.0105f else if (betaV4FacialStructure) -0.0135f else -0.0165f) *
                            exp(-((ax / 0.066f).let { it * it } + ((ly - 0.068f) / 0.048f).let { it * it }))
                        val bridgeW = if (v82Sculpt) {
                            0.044f + 0.0110f * smoothStep(0.068f, -0.200f, ly)
                        } else if (betaV5PortraitFace) {
                            0.047f + 0.0135f * smoothStep(0.068f, -0.20f, ly)
                        } else if (polish) {
                            0.052f + 0.0160f * smoothStep(0.068f, -0.205f, ly)
                        } else if (betaV4FacialStructure) {
                            0.059f + 0.0185f * smoothStep(0.068f, -0.21f, ly)
                        } else {
                            0.046f + 0.0135f * smoothStep(0.068f, -0.21f, ly)
                        }
                        val bridgeSpan = smoothBell(ly, -0.222f, 0.075f, if (v82Sculpt || betaV5PortraitFace || betaV4FacialStructure || polish) 0.068f else 0.056f)
                        val bridgeProfile = if (v82Sculpt) {
                            0.036f + 0.044f * smoothStep(0.068f, -0.205f, ly)
                        } else if (betaV5PortraitFace) {
                            0.044f + 0.038f * smoothStep(0.068f, -0.20f, ly)
                        } else if (polish) {
                            0.040f + 0.042f * smoothStep(0.068f, -0.205f, ly)
                        } else if (betaV4FacialStructure) {
                            0.036f + 0.047f * smoothStep(0.068f, -0.21f, ly)
                        } else {
                            0.045f + 0.068f * smoothStep(0.068f, -0.21f, ly)
                        }
                        val supratipBreak = (if (v82Sculpt) -0.0055f else if (betaV5PortraitFace || polish) -0.0042f else if (betaV4FacialStructure) -0.0048f else -0.0078f) *
                            exp(-((ax / 0.058f).let { it * it } + ((ly + 0.165f) / 0.036f).let { it * it }))
                        val noseBridge = bridgeProfile * exp(-((ax / bridgeW).let { it * it })) * bridgeSpan
                        val nasalSidewallBlend = if (v82Sculpt) {
                            0.0075f * exp(-(((ax - 0.080f) / 0.064f).let { it * it })) * smoothBell(ly, -0.232f, 0.040f, 0.074f)
                        } else if (betaV5PortraitFace) {
                            0.0065f * exp(-(((ax - 0.086f) / 0.068f).let { it * it })) * smoothBell(ly, -0.235f, 0.040f, 0.075f)
                        } else if (polish) {
                            0.0110f * exp(-(((ax - 0.086f) / 0.066f).let { it * it })) * smoothBell(ly, -0.238f, 0.042f, 0.074f)
                        } else if (betaV4FacialStructure) {
                            0.023f * exp(-(((ax - 0.088f) / 0.060f).let { it * it })) * smoothBell(ly, -0.240f, 0.045f, 0.072f)
                        } else 0f
                        val noseTip = if (v82Sculpt) {
                            0.066f * exp(-((ax / 0.072f).let { it * it } + ((ly + 0.210f) / 0.058f).let { it * it }))
                        } else if (betaV5PortraitFace) {
                            0.056f * exp(-((ax / 0.074f).let { it * it } + ((ly + 0.212f) / 0.058f).let { it * it }))
                        } else if (v81NoseLip) {
                            0.060f * exp(-((ax / 0.088f).let { it * it } + ((ly + 0.214f) / 0.066f).let { it * it }))
                        } else if (polish) {
                            0.056f * exp(-((ax / 0.080f).let { it * it } + ((ly + 0.214f) / 0.062f).let { it * it }))
                        } else if (betaV4FacialStructure) {
                            0.070f * exp(-((ax / 0.092f).let { it * it } + ((ly + 0.222f) / 0.069f).let { it * it }))
                        } else {
                            0.089f * exp(-((ax / 0.070f).let { it * it } + ((ly + 0.216f) / 0.054f).let { it * it }))
                        }
                        val noseTipFacet = if (v82Sculpt) {
                            0.0055f * exp(-(((ax - 0.024f) / 0.030f).let { it * it } + ((ly + 0.210f) / 0.029f).let { it * it }))
                        } else if (betaV5PortraitFace) {
                            0.0048f * exp(-(((ax - 0.022f) / 0.026f).let { it * it } + ((ly + 0.214f) / 0.026f).let { it * it }))
                        } else if (v81NoseLip) {
                            0.0046f * exp(-(((ax - 0.026f) / 0.033f).let { it * it } + ((ly + 0.215f) / 0.031f).let { it * it }))
                        } else if (polish) {
                            0.0055f * exp(-(((ax - 0.024f) / 0.030f).let { it * it } + ((ly + 0.215f) / 0.028f).let { it * it }))
                        } else if (betaV4FacialStructure) {
                            0.0062f * exp(-(((ax - 0.026f) / 0.030f).let { it * it } + ((ly + 0.224f) / 0.030f).let { it * it }))
                        } else {
                            0.0090f * exp(-(((ax - 0.021f) / 0.023f).let { it * it } + ((ly + 0.218f) / 0.025f).let { it * it }))
                        }
                        val noseAla = if (v82Sculpt) {
                            0.050f * exp(-(((ax - 0.080f) / 0.038f).let { it * it } + ((ly + 0.240f) / 0.036f).let { it * it }))
                        } else if (betaV5PortraitFace) {
                            0.044f * exp(-(((ax - 0.081f) / 0.042f).let { it * it } + ((ly + 0.238f) / 0.039f).let { it * it }))
                        } else if (v81NoseLip) {
                            0.052f * exp(-(((ax - 0.087f) / 0.044f).let { it * it } + ((ly + 0.242f) / 0.040f).let { it * it }))
                        } else if (polish) {
                            0.049f * exp(-(((ax - 0.085f) / 0.044f).let { it * it } + ((ly + 0.242f) / 0.040f).let { it * it }))
                        } else if (betaV4FacialStructure) {
                            0.056f * exp(-(((ax - 0.092f) / 0.048f).let { it * it } + ((ly + 0.246f) / 0.043f).let { it * it }))
                        } else {
                            0.052f * exp(-(((ax - 0.086f) / 0.040f).let { it * it } + ((ly + 0.244f) / 0.037f).let { it * it }))
                        }
                        val alarCreaseAx = if (v82Sculpt) 0.118f else if (betaV5PortraitFace) 0.120f else if (betaV4FacialStructure) 0.132f else if (v81NoseLip) 0.128f else if (polish) 0.126f else 0.125f
                        alarCreaseMask = exp(-(((ax - alarCreaseAx) / (if (v82Sculpt) 0.019f else if (v81NoseLip) 0.021f else if (betaV4FacialStructure || betaV5PortraitFace || polish) 0.023f else 0.0185f)).let { it * it } + ((ly + 0.238f) / 0.040f).let { it * it }))
                        val alarCrease = (if (v82Sculpt) -0.0165f else if (betaV5PortraitFace) -0.0110f else if (v81NoseLip) -0.0155f else if (polish) -0.0125f else if (betaV4FacialStructure) -0.0145f else -0.0235f) * alarCreaseMask
                        nostrilAx = if (v82Sculpt) 0.046f else if (betaV5PortraitFace) 0.047f else if (betaV4FacialStructure) 0.054f else if (v81NoseLip || polish) 0.049f else 0.050f
                        nostrilYCenter = if (v82Sculpt) 0.260f else if (betaV5PortraitFace) 0.258f else if (v81NoseLip || polish) 0.264f else 0.268f
                        val nostrilCut = (if (v82Sculpt) -0.0360f else if (betaV5PortraitFace) -0.0265f else if (v81NoseLip) -0.0325f else if (polish) -0.0280f else if (betaV4FacialStructure) -0.0335f else -0.0305f) *
                            exp(-(((ax - nostrilAx) / (if (v82Sculpt) 0.0190f else if (v81NoseLip) 0.0205f else if (betaV5PortraitFace || polish) 0.0215f else if (betaV4FacialStructure) 0.024f else 0.0215f)).let { it * it } +
                                ((ly + nostrilYCenter) / (if (v82Sculpt) 0.0170f else if (v81NoseLip) 0.0185f else 0.0195f)).let { it * it }))
                        val columella = (if (v82Sculpt) 0.0220f else if (v81NoseLip) 0.0195f else if (betaV5PortraitFace || polish) 0.0175f else if (betaV4FacialStructure) 0.0215f else 0.0190f) *
                            exp(-((ax / 0.0200f).let { it * it } + ((ly + (if (v82Sculpt) 0.258f else if (betaV5PortraitFace) 0.256f else 0.264f)) / 0.021f).let { it * it }))
                        val infraTipUndercut = (if (v82Sculpt) -0.0128f else if (v81NoseLip) -0.0118f else if (betaV5PortraitFace || polish) -0.0105f else if (betaV4FacialStructure) -0.0125f else -0.0145f) *
                            exp(-((ax / 0.068f).let { it * it } + ((ly + 0.272f) / 0.021f).let { it * it }))
                        val nostrilSill = (if (v82Sculpt) 0.0096f else if (v81NoseLip) 0.0092f else 0.0075f) * exp(-(((ax - nostrilAx) / 0.026f).let { it * it } + ((ly + 0.280f) / 0.013f).let { it * it }))
                        val philtrumDimple = (if (v82Sculpt) -0.0078f else if (betaV5PortraitFace) -0.0044f else if (polish) -0.0065f else if (betaV4FacialStructure) -0.0052f else -0.0148f) *
                            exp(-((ax / (if (v82Sculpt) 0.026f else if (betaV4FacialStructure || betaV5PortraitFace || polish) 0.030f else 0.025f)).let { it * it })) * smoothBell(ly, -0.390f, -0.292f, 0.028f)
                        val philtralCols = (if (v82Sculpt) 0.0062f else if (betaV5PortraitFace) 0.0038f else if (polish) 0.0052f else if (betaV4FacialStructure) 0.0044f else 0.0118f) *
                            exp(-(((ax - 0.036f) / 0.0180f).let { it * it })) * smoothBell(ly, -0.394f, -0.296f, 0.024f)
                        dzFace += (nasionDip + noseBridge + nasalSidewallBlend + supratipBreak + noseTip + noseTipFacet + noseAla +
                            alarCrease + nostrilCut + columella + infraTipUndercut + nostrilSill + philtrumDimple + philtralCols) * fW
                    }

                    // 4. Soft Pillowy Neutral Rose-Mauve Lips (reverted to pre-regression v83 baseline)
                    val lipHalfW = if (v83Face) 0.158f else if (betaV5PortraitFace) 0.166f else if (v82Sculpt) 0.168f else if (polish || betaV4MouthAndJaw) 0.178f else 0.186f
                    val lipU = (ax / lipHalfW).coerceIn(0f, 1.35f)
                    val lipSpan = smoothStep(1.02f, 0.46f, lipU)
                    val gentleCornerCurve = (if (v83Face) 0.0115f else if (betaV5PortraitFace) 0.0175f else if (v82Sculpt) 0.0155f else 0.0140f) * lipU * lipU
                    val cupidDip = if (v83Face) {
                        -0.0088f * exp(-((ax / 0.022f).let { it * it })) +
                            0.0114f * exp(-(((ax - 0.037f) / 0.022f).let { it * it }))
                    } else {
                        (if (betaV5PortraitFace) -0.0068f else if (v82Sculpt) -0.0066f else if (polish) -0.0062f else -0.0074f) * exp(-((ax / 0.028f).let { it * it })) +
                            (if (betaV5PortraitFace) 0.0082f else if (v82Sculpt) 0.0086f else if (polish) 0.0078f else 0.0092f) * exp(-(((ax - 0.042f) / 0.028f).let { it * it }))
                    }
                    val lipPartY = (if (v83Face) -0.414f else -0.440f) + gentleCornerCurve
                    val upperLipY = (if (v83Face) -0.386f else -0.408f) + cupidDip + gentleCornerCurve * 0.34f
                    val lowerLipY = (if (v83Face) -0.452f else -0.474f) + gentleCornerCurve * 0.42f

                    val upperLipVol = (if (v83Face) 0.038f else if (betaV5PortraitFace) 0.036f else if (v82Sculpt) 0.035f else if (polish) 0.032f else if (betaV4MouthAndJaw) 0.055f else 0.048f) *
                        exp(-((ly - upperLipY) / (if (v83Face) 0.0275f else if (v82Sculpt || betaV5PortraitFace || betaV4MouthAndJaw || polish) 0.0225f else 0.0195f)).let { it * it }) * lipSpan
                    val upperTubercle = (if (v83Face) 0.0115f else if (betaV5PortraitFace) 0.0135f else if (v82Sculpt) 0.0125f else if (polish) 0.0105f else if (betaV4MouthAndJaw) 0.0195f else 0.0165f) *
                        exp(-((ax / (if (v83Face) 0.035f else 0.034f)).let { it * it } + ((ly + (if (v83Face) 0.394f else 0.422f)) / 0.0195f).let { it * it }))
                    val upperSideLobes = (if (v83Face) 0.0072f else if (betaV5PortraitFace) 0.0068f else if (v82Sculpt) 0.0065f else if (polish) 0.0058f else if (betaV4MouthAndJaw) 0.0092f else 0.0076f) *
                        exp(-(((ax - (if (v83Face) 0.054f else 0.064f)) / (if (v83Face) 0.038f else 0.038f)).let { it * it } + ((ly + (if (v83Face) 0.388f else 0.415f)) / 0.0205f).let { it * it }))
                    val lowerLipVol = (if (v83Face) 0.040f else if (betaV5PortraitFace) 0.046f else if (v82Sculpt) 0.044f else if (polish) 0.042f else if (betaV4MouthAndJaw) 0.068f else 0.060f) *
                        exp(-((ly - lowerLipY) / (if (v83Face) 0.0280f else if (v82Sculpt || betaV5PortraitFace || betaV4MouthAndJaw || polish) 0.0270f else 0.0240f)).let { it * it }) * smoothStep(0.94f, 0.36f, lipU)
                    val lowerLipPillows = (if (v83Face) 0.0115f else if (betaV5PortraitFace) 0.0125f else if (v82Sculpt) 0.0130f else if (polish) 0.0105f else if (betaV4MouthAndJaw) 0.0175f else 0.0140f) *
                        exp(-(((ax - (if (v83Face) 0.034f else 0.038f)) / (if (v83Face) 0.036f else 0.036f)).let { it * it } + ((ly + (if (v83Face) 0.450f else 0.472f)) / 0.0215f).let { it * it }))
                    val upperVermilionRidge = (if (v83Face) 0.0038f else if (betaV5PortraitFace) 0.0070f else if (v82Sculpt) 0.0062f else if (polish) 0.0052f else if (betaV4MouthAndJaw) 0.0128f else 0.0112f) *
                        exp(-((ly - (upperLipY + 0.0155f)) / 0.0088f).let { it * it }) * smoothStep(0.90f, 0.30f, lipU)
                    val lowerVermilionRidge = (if (v83Face) 0.0028f else if (betaV5PortraitFace) 0.0052f else if (v82Sculpt) 0.0046f else if (polish) 0.0040f else if (betaV4MouthAndJaw) 0.0092f else 0.0076f) *
                        exp(-((ly - (lowerLipY - 0.0195f)) / 0.0092f).let { it * it }) * smoothStep(0.84f, 0.26f, lipU)
                    val lipPartGroove = (if (v83Face) -0.0185f else if (betaV5PortraitFace) -0.0225f else if (v82Sculpt) -0.0215f else if (polish) -0.0205f else if (betaV4MouthAndJaw) -0.0320f else -0.0275f) *
                        exp(-((ly - lipPartY) / 0.0078f).let { it * it }) * smoothStep(0.96f, 0.46f, lipU)
                    val cornerDimpleAx = if (v83Face) 0.156f else if (betaV5PortraitFace) 0.160f else if (v82Sculpt) 0.164f else if (polish || betaV4MouthAndJaw) 0.174f else 0.180f
                    val cornerDimpleMask = exp(-(((ax - cornerDimpleAx) / 0.024f).let { it * it } + ((ly + (if (v83Face) 0.404f else 0.425f)) / 0.022f).let { it * it }))
                    val cornerDimple = (if (v83Face) -0.0125f else if (betaV5PortraitFace) -0.0165f else if (v82Sculpt) -0.0160f else if (polish) -0.0155f else -0.0230f) * cornerDimpleMask
                    val mentolabialMask = exp(-((ax / (if (v83Face) 0.120f else 0.118f)).let { it * it } + ((ly + (if (v83Face) 0.525f else 0.558f)) / (if (v83Face) 0.046f else 0.040f)).let { it * it }))
                    val mentolabialDip = (if (v83Face) -0.0145f else if (betaV5PortraitFace) -0.0205f else if (v82Sculpt) -0.0185f else if (polish) -0.0200f else -0.0315f) * mentolabialMask
                    dzFace += (upperLipVol + upperTubercle + upperSideLobes + lowerLipVol + lowerLipPillows +
                        upperVermilionRidge + lowerVermilionRidge + lipPartGroove + cornerDimple + mentolabialDip) * fW

                    // Crisp, clearly separated vermilion lip border + natural healthy rose-peach tint + warm inner canthus & cheeks
                    val rawUpperMask = exp(-((ly - upperLipY) / (if (v82Sculpt || betaV5PortraitFace || betaV4MouthAndJaw || polish) 0.0205f else 0.0185f)).let { it * it }) * lipSpan
                    val rawLowerMask = exp(-((ly - lowerLipY) / (if (v82Sculpt || betaV5PortraitFace || betaV4MouthAndJaw || polish) 0.0250f else 0.0230f)).let { it * it }) * smoothStep(0.94f, 0.36f, lipU)
                    val rawLipMask = max(rawUpperMask, rawLowerMask).coerceIn(0f, 1f)
                    val lipColorMask = smoothStep(0.26f, 0.60f, rawLipMask)
                    val lipCoreBoost = smoothStep(0.44f, 0.85f, rawLipMask)
                    val cheekWarmth = (if (v82Sculpt) 0.028f else if (betaV5PortraitFace || polish) 0.038f else 0.026f) *
                        exp(-(((ax - 0.305f) / 0.158f).let { it * it } + ((ly + 0.092f) / 0.132f).let { it * it }))

                    // Classic HD polish lowers vertex lip mucosa & wetness (satin instead of glossy plastic!) so per-pixel Pass A paints razor-clean Cupid's-bow lips
                    faceMucosa = if (polish || v82Sculpt) {
                        (lipColorMask * 0.30f + cheekWarmth + innerCanthusMask * 0.26f).coerceIn(0f, 0.45f)
                    } else {
                        (lipColorMask * 0.68f + lipCoreBoost * 0.17f + cheekWarmth + innerCanthusMask * 0.28f).coerceIn(0f, 0.85f)
                    }
                    faceWetness = if (v83Face) {
                        (0.018f + lipColorMask * 0.020f + innerCanthusMask * 0.026f).coerceIn(0.016f, 0.052f)
                    } else if (polish || v82Sculpt) {
                        (0.025f + lipColorMask * 0.028f + innerCanthusMask * 0.035f).coerceIn(0.022f, 0.070f)
                    } else {
                        (0.028f + lipColorMask * (if (betaV5PortraitFace) 0.056f else 0.078f) +
                            lipCoreBoost * (if (betaV5PortraitFace) 0.032f else 0.044f)).coerceIn(0.024f, 0.150f)
                    }
                    val nostrilAo = if (v83Face) {
                        val ndx = ax - nostrilAx
                        val ndy = ly + nostrilYCenter
                        val nRotU = ndx * 0.883f - ndy * 0.469f
                        val nRotV = ndx * 0.469f + ndy * 0.883f
                        exp(-((nRotU / 0.019f).let { it * it } + (nRotV / 0.012f).let { it * it })) * 0.38f
                    } else {
                        exp(-(((ax - nostrilAx) / 0.021f).let { it * it } + ((ly + (if (v82Sculpt) 0.260f else if (betaV5PortraitFace) 0.258f else if (polish) 0.264f else 0.266f)) / 0.018f).let { it * it })) * (if (v82Sculpt) 0.44f else if (polish) 0.40f else 0.46f)
                    }
                    val alarAo = alarCreaseMask * (if (v83Face) 0.16f else if (v82Sculpt) 0.20f else if (betaV5PortraitFace || polish) 0.18f else 0.26f)
                    val underNoseAo = exp(-((ax / (if (v83Face) 0.062f else 0.068f)).let { it * it } + ((ly + (if (v83Face) 0.246f else 0.276f)) / 0.019f).let { it * it })) * (if (v83Face) 0.085f else if (polish || v82Sculpt) 0.10f else 0.16f)
                    val lipLineAo = exp(-((ly - lipPartY) / 0.0058f).let { it * it }) * lipSpan * (if (polish || v82Sculpt) 0.34f else if (betaV5PortraitFace) 0.48f else 0.58f)
                    val cornerAo = cornerDimpleMask * (if (v83Face) 0.14f else if (betaV5PortraitFace || polish || v82Sculpt) 0.20f else 0.32f)
                    val mentolabialAo = mentolabialMask * (if (v83Face) 0.085f else if (betaV5PortraitFace || polish || v82Sculpt) 0.12f else 0.19f)
                    val canthusAo = innerCanthusMask * 0.20f
                    val creaseAo = exp(-((ly - (upperLidY + (if (v83Face) 0.0320f else 0.0360f))) / 0.0115f).let { it * it }) *
                        smoothStep(if (v83Face) 0.98f else 1.00f, if (v83Face) 0.42f else 0.46f, abs(eyeU)) * (if (v83Face) 0.20f else if (v82Eyes) 0.24f else if (betaV5PortraitFace || polish) 0.28f else 0.38f)
                    val orbitShadowAo = exp(-orbitR2 * 1.85f) * (if (v83Face) 0.055f else if (betaV5PortraitFace || polish || v82Eyes) 0.10f else 0.125f)
                    // Classic HD polish renders silky feathered brows 100% per-pixel in Pass A (ZERO broken vertex-grid dots!)
                    val browDarkAo = if (polish || v82Eyes) 0f else browMask * (if (betaV5PortraitFace) 0.24f else 0.28f)
                    // In v83, the crisp dark lash tightline comes cleanly from the 44x6 parametric eyelid rim + 3D lashes (zero blurry head-grid smear!)
                    val lashDarkAo = if (v83Face) 0f else (lashLine * 0.68f + lowerLash * 0.14f).coerceIn(0f, 0.72f)
                    faceAo = (1f - nostrilAo - alarAo - underNoseAo - lipLineAo - cornerAo - mentolabialAo -
                        canthusAo - creaseAo - orbitShadowAo - browDarkAo - lashDarkAo).coerceIn(0.16f, 1f)
                    // Clean separation: brows stay in 0.08..0.54 (hair-matched) while upper lashes reach 0.72..0.92 (dark tight-line)!
                    val browPigment = if (polish || v82Eyes) 0f else (browMask * 0.52f).coerceAtMost(0.53f)
                    val lashPigment = if (v83Face) 0f else (lashLine * 0.88f + lowerLash * 0.16f)
                    facePigment = (0.008f + max(browPigment, lashPigment) + (if (polish || v82Sculpt) 0f else lipColorMask * 0.06f)).coerceIn(0f, 0.96f)

                    // Smooth outer-canthus sclera containment for Classic HD polish & v81/v82/v83 eyelids (eliminates jagged side-profile white-eye stepping!)
                    if (polish || v81Eyes || v82Eyes) {
                        val dxE = ax - 0.256f
                        val dyE = ly - 0.038f
                        val r2E = dxE * dxE + dyE * dyE
                        val safeRE = (if (useV4Eyes) BlossomFaceHairV4Builder.V4_EYE_RADIUS else 0.136f) +
                            (if (v83Face) 0.0108f else if (v82Eyes) 0.0155f else if (v81Eyes) 0.017f else 0.015f)
                        val eyeCz = if (useV4Eyes) BlossomFaceHairV4Builder.V4_EYE_CENTER_Z else 0.528f
                        val outsideAp = 1f - smoothStep(if (v83Face) 0.01f else 0.04f, if (v83Face) 0.28f else 0.30f, insideAperture)
                        if (outsideAp > 0.001f && r2E < safeRE * safeRE) {
                            val minZ = eyeCz + sqrt(safeRE * safeRE - r2E)
                            val curZ = lz + dzFace
                            if (curZ < minZ) {
                                val deltaPush = minZ - curZ
                                val smoothPush = if (v83Face) deltaPush * smoothStep(0f, 0.008f, deltaPush) else deltaPush
                                dzFace += smoothPush * outsideAp
                            }
                        }
                    }
                }

                // 5. Subtle preauricular temple seat (sculpted 3D bilateral ears attach cleanly right here!)
                val earRegion = smoothStep(0.76f, 0.96f, abs(sinP)) * smoothBell(ly, -0.26f, 0.14f, 0.08f) * (1f - submentalT)
                if (earRegion > 0.001f) {
                    val earSeat = 0.010f * earRegion * exp(-((cosP + 0.10f) / 0.24f).let { it * it })
                    lx += (if (sinP >= 0f) 1f else -1f) * earSeat
                    faceAo *= (1f - 0.12f * earRegion * exp(-((cosP + 0.10f) / 0.18f).let { it * it }))
                }

                // Soft natural ambient occlusion gently transitioning under the jaw onto the neck
                // (v83 keeps chin & jawline AO bright and clean, avoiding any muddy dark under-chin band!)
                if (submentalT > 0.001f) {
                    val subAoDip = if (v83Face) 0.025f * smoothStep(0.88f * PI.toFloat(), 0.98f * PI.toFloat(), theta) else 0.14f * submentalT
                    faceAo *= (1f - subAoDip)
                }

                lz += dzFace

                val worldPt = headLocalToWorld(lx, ly, lz)
                // Smoothly curve submental underside directly into Blossom's exact world-space SDF neck cylinder
                // (continuous gentle chin-to-neck sweep from low/extreme angles while tucking row 0 strictly inside neck R < 0.24!)
                if (submentalT > 0.001f) {
                    val zNeckBase = BlossomBodyBuilder.mattressSurfaceZ(4.86f) + 0.58f
                    val zNeckTop = BlossomBodyBuilder.mattressSurfaceZ(5.78f) + 0.80f
                    val targetWy = if (v83Face) {
                        5.71f - 0.27f * smoothStep(0.855f * PI.toFloat(), 0.996f * PI.toFloat(), theta)
                    } else {
                        5.66f - 0.26f * smoothStep(0.86f * PI.toFloat(), 0.996f * PI.toFloat(), theta)
                    }
                    val neckT = ((targetWy - 4.84f) / 0.94f).coerceIn(0f, 1f)
                    val neckAxisZ = zNeckBase + (zNeckTop - zNeckBase) * neckT + 0.018f * sin(neckT * PI.toFloat())
                    val targetRad = if (v83Face) {
                        0.285f - 0.108f * smoothStep(0.865f * PI.toFloat(), 0.996f * PI.toFloat(), theta)
                    } else {
                        0.305f - 0.120f * smoothStep(0.875f * PI.toFloat(), 0.996f * PI.toFloat(), theta)
                    }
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

        // v83: 2-pass curvature-preserving anterior facial micro-smoothing eliminates ALL micro-angularity & bumpy Gaussian seams
        // while keeping eye sockets, nostril cavities, lip crease, and back-of-head/hair cranium 100% crisp and untouched!
        if (v83Face) {
            val posTmp = FloatArray(headVerts * 3)
            repeat(2) {
                for (v in 0 until headVerts) {
                    val s = v * stride
                    val d = v * 3
                    posTmp[d] = data[s]; posTmp[d + 1] = data[s + 1]; posTmp[d + 2] = data[s + 2]
                }
                for (r in 2 until rows - 2) {
                    val thetaR = evaluateHeadRowTheta(r, rows, betaV83AnatomicalFaceSculpt = true)
                    val rowMask = smoothStep(0.92f * PI.toFloat(), 0.78f * PI.toFloat(), thetaR) *
                        smoothStep(0.14f * PI.toFloat(), 0.28f * PI.toFloat(), thetaR)
                    if (rowMask < 0.01f) continue
                    for (c in 1 until cols - 1) {
                        val vIdx = r * cols + c
                        val s = vIdx * stride
                        val lp = headWorldToLocal(posTmp[vIdx * 3], posTmp[vIdx * 3 + 1], posTmp[vIdx * 3 + 2])
                        val frontMask = smoothStep(-0.10f, 0.25f, lp[2])
                        if (frontMask < 0.01f) continue
                        val axS = abs(lp[0])
                        val lyS = lp[1]
                        // Gently attenuate smoothing inside eye aperture, nostril pits, lip parting crease & nose tip dome to preserve organic projection
                        val nearEyeAp = exp(-(((axS - 0.256f) / 0.132f).let { it * it } + ((lyS - 0.038f) / 0.068f).let { it * it }))
                        val nearNostril = exp(-(((axS - 0.035f) / 0.024f).let { it * it } + ((lyS + 0.222f) / 0.020f).let { it * it }))
                        val nearNoseTip = 0.52f * exp(-((axS / 0.052f).let { it * it } + ((lyS + 0.194f) / 0.046f).let { it * it }))
                        val nearLipPart = exp(-((axS / 0.162f).let { it * it } + ((lyS + 0.414f) / 0.015f).let { it * it }))
                        val featureProtect = (1f - 0.78f * max(max(nearEyeAp, nearNostril), max(nearLipPart, nearNoseTip))).coerceIn(0.18f, 1f)
                        val w = 0.36f * rowMask * frontMask * featureProtect

                        val iL = (r * cols + (c - 1)) * 3
                        val iR = (r * cols + (c + 1)) * 3
                        val iD = ((r - 1) * cols + c) * 3
                        val iU = ((r + 1) * cols + c) * 3
                        val avgX = 0.25f * (posTmp[iL] + posTmp[iR] + posTmp[iD] + posTmp[iU])
                        val avgY = 0.25f * (posTmp[iL + 1] + posTmp[iR + 1] + posTmp[iD + 1] + posTmp[iU + 1])
                        val avgZ = 0.25f * (posTmp[iL + 2] + posTmp[iR + 2] + posTmp[iD + 2] + posTmp[iU + 2])
                        val p0 = vIdx * 3
                        data[s] = posTmp[p0] * (1f - w) + avgX * w
                        data[s + 1] = posTmp[p0 + 1] * (1f - w) + avgY * w
                        data[s + 2] = posTmp[p0 + 2] * (1f - w) + avgZ * w
                    }
                }
            }
        }

        // Bottom-to-top v parameterization means tx x bx = (+X) x (+Y) = +Z OUTWARD!
        computeNormals(data, cols, rows, false, true)

        // Smoothly blend the tucked submental/neck-socket collar into SDF neck normals so low-angle shading stays clean & crease-free
        for (r in 0 until rows) {
            val theta = evaluateHeadRowTheta(r, rows, betaV83AnatomicalFaceSculpt = v83Face)
            val nBlend = smoothStep(if (v83Face) 0.875f * PI.toFloat() else 0.89f * PI.toFloat(), 0.985f * PI.toFloat(), theta)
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

        // ---------------------------------------------------------------------
        // 6. SCULPTED REALISTIC BILATERAL 3D EARS (HELIX, SCAPHA, ANTIHELIX, CONCHA, TRAGUS & EARLOBE)
        //    Appended cleanly after HEAD_COLS * HEAD_ROWS so they share Pass A skin lighting,
        //    rotate 100% rigidly with applyHeadTurn, and reconstruct cleanly via uInvHeadMatrix.
        // ---------------------------------------------------------------------
        val earSides = floatArrayOf(-1f, +1f)
        val tiltRad = 0.21f // ~12 deg natural posterior anatomical inclination
        val cosTilt = cos(tiltRad)
        val sinTilt = sin(tiltRad)
        val earCenterY = -0.055f
        val earCenterZ = -0.085f
        val earBaseAx = 0.592f // tucked ~0.025 inside lateral skull temple surface -> zero root gap
        var idxOut = headTriIndices

        for ((earIdx, side) in earSides.withIndex()) {
            val baseVert = headVerts + earIdx * vertsPerEar
            for (r in 0 until EAR_ROWS - 1) {
                for (c in 0 until EAR_COLS - 1) {
                    val i0 = baseVert + r * EAR_COLS + c
                    val i1 = baseVert + r * EAR_COLS + c + 1
                    val i2 = baseVert + (r + 1) * EAR_COLS + c
                    val i3 = baseVert + (r + 1) * EAR_COLS + c + 1
                    if (combinedIntIndices != null) {
                        if (side > 0f) {
                            combinedIntIndices[idxOut++] = i0; combinedIntIndices[idxOut++] = i2; combinedIntIndices[idxOut++] = i1
                            combinedIntIndices[idxOut++] = i1; combinedIntIndices[idxOut++] = i2; combinedIntIndices[idxOut++] = i3
                        } else {
                            combinedIntIndices[idxOut++] = i0; combinedIntIndices[idxOut++] = i1; combinedIntIndices[idxOut++] = i2
                            combinedIntIndices[idxOut++] = i1; combinedIntIndices[idxOut++] = i3; combinedIntIndices[idxOut++] = i2
                        }
                    } else {
                        val s0 = i0.toShort(); val s1 = i1.toShort(); val s2 = i2.toShort(); val s3 = i3.toShort()
                        if (side > 0f) {
                            // Right ear (+X): outward normal = dP/dr x dP/dc -> (i0, i2, i1), (i1, i2, i3)
                            combinedShortIndices!![idxOut++] = s0; combinedShortIndices[idxOut++] = s2; combinedShortIndices[idxOut++] = s1
                            combinedShortIndices[idxOut++] = s1; combinedShortIndices[idxOut++] = s2; combinedShortIndices[idxOut++] = s3
                        } else {
                            // Left ear (-X): outward normal = dP/dc x dP/dr -> (i0, i1, i2), (i1, i3, i2)
                            combinedShortIndices!![idxOut++] = s0; combinedShortIndices[idxOut++] = s1; combinedShortIndices[idxOut++] = s2
                            combinedShortIndices[idxOut++] = s1; combinedShortIndices[idxOut++] = s3; combinedShortIndices[idxOut++] = s2
                        }
                    }
                }
            }

            // Store ear-local positions to compute smooth wrapped outward normals before converting to world
            val earLocal = FloatArray(vertsPerEar * 3)
            for (r in 0 until EAR_ROWS) {
                val v = r.toFloat() / (EAR_ROWS - 1)
                // Radial profile from tucked posterior root collar (v=0) -> outer helix rim (v=0.48) ->
                // recessed concha bowl (v=0.88) -> closed acoustic meatus pole (v=1.0)
                val radBack = 0.56f + 0.44f * sin(smoothStep(0.0f, 0.48f, v) * (PI.toFloat() * 0.5f))
                val radFront = 1.0f - 0.975f * smoothStep(0.48f, 1.0f, v)
                val radProfile = if (v <= 0.48f) radBack else radFront

                // Lateral outward projection (head-local |lx| offset from earBaseAx)
                val backSweep = smoothStep(0.0f, 0.48f, v)
                val helixRoll = exp(-((v - 0.50f) / 0.085f).let { it * it })
                val scaphaDip = exp(-((v - 0.63f) / 0.068f).let { it * it })
                val antihelixRidge = exp(-((v - 0.74f) / 0.062f).let { it * it })
                val conchaBowl = smoothStep(0.76f, 0.96f, v)

                for (c in 0 until EAR_COLS) {
                    val u = c.toFloat() / (EAR_COLS - 1)
                    val ang = u * (2f * PI.toFloat())
                    val cosA = cos(ang) // +1 anterior (cheek), -1 posterior (back)
                    val sinA = sin(ang) // +1 superior (top helix), -1 inferior (earlobe)

                    // Organic adult female auricle outline: fuller rounded upper pinna, graceful C-curve rear,
                    // narrower plump rounded earlobe (lobule) below, smooth cheek-side preauricular border
                    val upperW = smoothStep(-0.20f, 0.70f, sinA)
                    val lowerLobeW = smoothStep(0.10f, -0.85f, sinA)
                    val postW = smoothStep(0.25f, -0.78f, cosA)
                    val antW = smoothStep(-0.10f, 0.85f, cosA)

                    val aAxis = if (cosA >= 0f) {
                        0.088f * (1f - 0.22f * lowerLobeW) // anterior reach toward cheek
                    } else {
                        0.132f * (0.76f + 0.30f * upperW - 0.24f * lowerLobeW) // posterior helix sweep
                    }
                    val bAxis = if (sinA >= 0f) {
                        0.194f // superior helix height (aligns near brow/upper lid)
                    } else {
                        0.174f // inferior earlobe height (aligns near nose base)
                    }
                    // Subtle mid-ear waist tuck just above the earlobe (intertragic contour)
                    val lobeWaist = 1f - 0.09f * exp(-((sinA + 0.52f) / 0.24f).let { it * it }) * postW

                    val uAnt = cosA * aAxis * radProfile * lobeWaist
                    val uUp = sinA * bAxis * radProfile

                    // Anatomical lateral flare: flares gently backward/outward (~18 deg) posteriorly,
                    // stays snug anteriorly against cheek/temple, soft plump lobe at bottom (V5 tucks ears more delicately!)
                    val earFlareScale = if (betaV5PortraitFace) 0.76f else 1.0f
                    val pinnaFlare = (0.052f + 0.066f * postW * (0.55f + 0.45f * (1f - lowerLobeW * 0.55f)) +
                        0.022f * lowerLobeW * (1f - antW * 0.6f)) * earFlareScale
                    val helixMask = 1f - lowerLobeW * 0.72f - antW * 0.45f * smoothStep(0.25f, -0.65f, sinA)
                    val antihelixMask = smoothStep(-0.62f, 0.45f, sinA) * (1f - antW * 0.75f)
                    val scaphaMask = smoothStep(-0.45f, 0.65f, sinA) * (1f - antW * 0.80f)
                    // Delicate anterior tragus flap projecting softly over front of concha
                    val tragusMask = exp(-((sinA + 0.20f) / 0.24f).let { it * it }) *
                        smoothStep(0.35f, 0.90f, cosA) *
                        exp(-((v - 0.74f) / 0.11f).let { it * it })
                    // Plump soft rounded earlobe pillow
                    val lobePlump = lowerLobeW * exp(-((v - 0.56f) / 0.18f).let { it * it }) * 0.022f

                    val baseLat = if (v <= 0.48f) {
                        pinnaFlare * (0.04f + 0.96f * backSweep)
                    } else {
                        pinnaFlare * (1f - 0.68f * conchaBowl)
                    }
                    val reliefLat = 0.021f * helixRoll * helixMask.coerceIn(0.15f, 1f) -
                        0.024f * scaphaDip * scaphaMask.coerceIn(0f, 1f) +
                        0.020f * antihelixRidge * antihelixMask.coerceIn(0f, 1f) +
                        0.024f * tragusMask +
                        lobePlump

                    // Curve base skull contour slightly so anterior/posterior root hugs curved cranium
                    val skullCurveAx = -0.020f * (uAnt * uAnt + uUp * uUp) / (0.19f * 0.19f)
                    val lxLocal = side * (earBaseAx + skullCurveAx + baseLat + reliefLat)
                    val lyLocal = earCenterY + uUp * cosTilt - uAnt * sinTilt
                    val lzLocal = earCenterZ + uUp * sinTilt + uAnt * cosTilt

                    val pBase = (r * EAR_COLS + c) * 3
                    earLocal[pBase] = lxLocal
                    earLocal[pBase + 1] = lyLocal
                    earLocal[pBase + 2] = lzLocal

                    // Natural anatomical ear material shading (soft translucent warmth + deep concha/scapha AO)
                    val earMucosa = (0.032f + 0.042f * helixRoll + 0.038f * lobePlump / 0.022f + 0.028f * conchaBowl).coerceIn(0f, 0.14f)
                    val earWetness = 0.030f
                    val backCreaseAo = 1f - 0.18f * (1f - smoothStep(0.0f, 0.28f, v))
                    val scaphaAo = 1f - 0.18f * scaphaDip * scaphaMask.coerceIn(0f, 1f)
                    val conchaAo = 1f - 0.42f * conchaBowl - 0.18f * smoothStep(0.90f, 1.0f, v)
                    val earAo = (backCreaseAo * scaphaAo * conchaAo).coerceIn(0.32f, 1f)
                    val earPigment = (0.010f + 0.014f * conchaBowl).coerceIn(0f, 0.08f)

                    val wPt = headLocalToWorld(lxLocal, lyLocal, lzLocal)
                    val dst = (baseVert + r * EAR_COLS + c) * stride
                    data[dst] = wPt[0]
                    data[dst + 1] = wPt[1]
                    data[dst + 2] = wPt[2]
                    data[dst + 6] = earMucosa
                    data[dst + 7] = earWetness
                    data[dst + 8] = earAo
                    data[dst + 9] = earPigment
                }
            }

            // Compute smooth wrapped normals matching exact per-side outward CCW triangle winding
            val signFlip = if (side > 0f) 1f else -1f
            for (r in 0 until EAR_ROWS) {
                val rPrev = max(0, r - 1)
                val rNext = min(EAR_ROWS - 1, r + 1)
                for (c in 0 until EAR_COLS) {
                    val cPrev = if (c == 0) EAR_COLS - 2 else c - 1
                    val cNext = if (c == EAR_COLS - 1) 1 else c + 1
                    val iL = (r * EAR_COLS + cPrev) * 3
                    val iR = (r * EAR_COLS + cNext) * 3
                    val iD = (rPrev * EAR_COLS + c) * 3
                    val iU = (rNext * EAR_COLS + c) * 3

                    val dcx = earLocal[iR] - earLocal[iL]
                    val dcy = earLocal[iR + 1] - earLocal[iL + 1]
                    val dcz = earLocal[iR + 2] - earLocal[iL + 2]
                    val drx = earLocal[iU] - earLocal[iD]
                    val dry = earLocal[iU + 1] - earLocal[iD + 1]
                    val drz = earLocal[iU + 2] - earLocal[iD + 2]

                    // dP/dr x dP/dc for right ear (+1), dP/dc x dP/dr for left ear (-1)
                    var nx = (dry * dcz - drz * dcy) * signFlip
                    var ny = (drz * dcx - drx * dcz) * signFlip
                    var nz = (drx * dcy - dry * dcx) * signFlip
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz)
                    if (nLen > 1e-5f) {
                        nx /= nLen; ny /= nLen; nz /= nLen
                    } else {
                        nx = side; ny = 0f; nz = 0f
                    }
                    val wN = headNormalToWorld(nx, ny, nz)
                    val dst = (baseVert + r * EAR_COLS + c) * stride
                    data[dst + 3] = wN[0]
                    data[dst + 4] = wN[1]
                    data[dst + 5] = wN[2]
                }
            }
        }

        if (combinedIntIndices != null) {
            mesh.setIntIndices(combinedIntIndices)
        } else {
            mesh.setIndices(combinedShortIndices!!)
        }
        mesh.commitVertices()
        return mesh
    }

    // -------------------------------------------------------------------------
    // 4. NATURAL DEEPER-SET SAPPHIRE-BLUE 3D EYES (SEATED CALMLY BEHIND EYELIDS)
    // -------------------------------------------------------------------------
    fun buildBlossomEyesMesh(
        betaV4EyesAndEyelids: Boolean = false,
        betaV5PortraitFace: Boolean = false,
        betaV84CraniofacialSdf: Boolean = false,
        convergenceRad: Float = 0f
    ): DynamicGlMesh {
        if (betaV5PortraitFace) {
            return BlossomPortraitHeadV5Builder.buildPortraitEyesMesh()
        }
        val useV84Eyes = betaV84CraniofacialSdf && !betaV4EyesAndEyelids
        val cols = 28
        val rows = 20
        val vertsPerEye = cols * rows
        val trisPerEye = (cols - 1) * (rows - 1) * 6

        val mesh = DynamicGlMesh(vertsPerEye * 2, trisPerEye * 2)
        val indices = ShortArray(trisPerEye * 2)
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        val eyeRadius = if (betaV4EyesAndEyelids) {
            BlossomFaceHairV4Builder.V4_EYE_RADIUS
        } else if (useV84Eyes) {
            BlossomCraniofacialV84Builder.EYE_RADIUS
        } else 0.136f
        val eyeCenterY = if (useV84Eyes) BlossomCraniofacialV84Builder.EYE_CENTER_Y else 0.038f
        val eyeCenterZ = if (betaV4EyesAndEyelids) {
            BlossomFaceHairV4Builder.V4_EYE_CENTER_Z
        } else if (useV84Eyes) {
            BlossomCraniofacialV84Builder.EYE_CENTER_Z
        } else 0.528f
        val eyeCenterXAbs = if (useV84Eyes) BlossomCraniofacialV84Builder.EYE_CENTER_X else 0.256f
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
                    // Verified strictly CCW outward: d/dr(+X) x d/dc(+Y) = +Z
                    indices[outIdx++] = i0; indices[outIdx++] = i2; indices[outIdx++] = i1
                    indices[outIdx++] = i1; indices[outIdx++] = i2; indices[outIdx++] = i3
                }
            }

            val cx = side * eyeCenterXAbs
            // Inward toe-in so both eyes fixate a point at conversational distance (parallel axes read as a stare past the viewer)
            val toeIn = -side * convergenceRad
            val cT = cos(toeIn); val sT = sin(toeIn)
            for (r in 0 until rows) {
                val v = r.toFloat() / (rows - 1)
                val alpha = v * (0.66f * PI.toFloat())
                val sinA = sin(alpha)
                val cosA = cos(alpha)

                for (c in 0 until cols) {
                    val u = c.toFloat() / (cols - 1)
                    val phi = u * (2f * PI.toFloat())
                    val cosP = cos(phi)
                    val sinP = sin(phi)

                    val lnx0 = sinA * cosP
                    val lny = sinA * sinP
                    val lnz0 = cosA
                    val lnx = lnx0 * cT + lnz0 * sT
                    val lnz = -lnx0 * sT + lnz0 * cT

                    val lx = cx + lnx * eyeRadius
                    val ly = eyeCenterY + lny * eyeRadius
                    val lz = eyeCenterZ + lnz * eyeRadius

                    val wPt = if (useV84Eyes) v84HeadLocalToWorld(lx, ly, lz) else headLocalToWorld(lx, ly, lz)
                    val wN = headNormalToWorld(lnx, lny, lnz)

                    val irisR = sinA
                    // v74.0 Balanced eyelid/corner AO (prevents double-darkened grey/blue sclera corners while keeping natural socket grounding)
                    val upperLidShadow = 1f - smoothStep(-0.04f, 0.48f, lny) * 0.26f
                    val lowerLidShadow = 1f - smoothStep(-0.22f, -0.62f, lny) * 0.10f
                    val cornerCanthusShadow = 1f - smoothStep(0.46f, 0.88f, abs(lnx0)) * 0.13f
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

    // -------------------------------------------------------------------------
    // 5. SOFT CHIN-TO-COLLARBONE LAYERED DARK-BROWN / SOFT-BLACK BOB (CAP + 30 LOCKS)
    // -------------------------------------------------------------------------
    fun buildBlossomHairMesh(
        betaSoftHair: Boolean = false,
        v83CleanFraming: Boolean = false
    ): DynamicGlMesh {
        val capCols = 72
        val capRows = 48
        val capVerts = capCols * capRows
        val capIndices = (capCols - 1) * (capRows - 1) * 6

        data class LockSpec(
            val p0: FloatArray,
            val p1: FloatArray,
            val p2: FloatArray,
            val halfW: Float,
            val thick: Float,
            val shadeBias: Float
        )

        // v72.0 Sleek, naturally flowing ear-clearing collarbone/pillow-framing under-locks
        // (side locks drape cleanly outside/anterior to the ear helix & taper into staggered soft collarbone ends!)
        val locks = listOf(
            // 4 Soft, naturally parted side-swept fringe under-locks tucked cleanly under feathered curtain bangs
            LockSpec(floatArrayOf(0.18f, 0.89f, 0.38f), floatArrayOf(-0.14f, 0.72f, 0.62f), floatArrayOf(-0.58f, 0.30f, 0.44f), 0.130f, 0.014f, 0.16f),
            LockSpec(floatArrayOf(0.12f, 0.90f, 0.39f), floatArrayOf(-0.34f, 0.64f, 0.56f), floatArrayOf(-0.68f, 0.04f, 0.34f), 0.124f, 0.014f, 0.13f),
            LockSpec(floatArrayOf(0.22f, 0.88f, 0.38f), floatArrayOf(0.46f, 0.60f, 0.50f), floatArrayOf(0.68f, 0.04f, 0.34f), 0.126f, 0.014f, 0.15f),
            LockSpec(floatArrayOf(0.06f, 0.93f, 0.32f), floatArrayOf(-0.38f, 0.72f, 0.48f), floatArrayOf(-0.70f, 0.16f, 0.30f), 0.122f, 0.015f, 0.19f),

            // 10 Graceful ear-clearing inward-curving cheek/jaw/collarbone framing locks (staggered soft tips, zero ear poke-through!)
            LockSpec(floatArrayOf(-0.32f, 0.80f, 0.28f), floatArrayOf(-0.72f, 0.12f, 0.26f), floatArrayOf(-0.56f, -0.78f, 0.16f), 0.124f, 0.017f, 0.15f),
            LockSpec(floatArrayOf(-0.40f, 0.74f, 0.10f), floatArrayOf(-0.76f, -0.02f, -0.10f), floatArrayOf(-0.64f, -0.96f, -0.10f), 0.132f, 0.019f, 0.12f),
            LockSpec(floatArrayOf(-0.36f, 0.78f, 0.24f), floatArrayOf(-0.73f, 0.04f, 0.20f), floatArrayOf(-0.58f, -0.88f, 0.08f), 0.120f, 0.017f, 0.19f),
            LockSpec(floatArrayOf(-0.26f, 0.86f, 0.08f), floatArrayOf(-0.75f, 0.20f, 0.04f), floatArrayOf(-0.66f, -1.04f, -0.14f), 0.130f, 0.019f, 0.16f),
            LockSpec(floatArrayOf(-0.44f, 0.62f, -0.04f), floatArrayOf(-0.77f, -0.14f, -0.18f), floatArrayOf(-0.70f, -1.14f, -0.24f), 0.136f, 0.020f, 0.10f),

            LockSpec(floatArrayOf(0.30f, 0.80f, 0.28f), floatArrayOf(0.72f, 0.12f, 0.26f), floatArrayOf(0.56f, -0.78f, 0.16f), 0.124f, 0.017f, 0.15f),
            LockSpec(floatArrayOf(0.38f, 0.74f, 0.10f), floatArrayOf(0.76f, -0.02f, -0.10f), floatArrayOf(0.64f, -0.96f, -0.10f), 0.132f, 0.019f, 0.12f),
            LockSpec(floatArrayOf(0.30f, 0.78f, 0.24f), floatArrayOf(0.73f, 0.08f, 0.20f), floatArrayOf(0.58f, -0.88f, 0.08f), 0.120f, 0.017f, 0.19f),
            LockSpec(floatArrayOf(0.26f, 0.86f, 0.08f), floatArrayOf(0.75f, 0.20f, 0.04f), floatArrayOf(0.66f, -1.04f, -0.14f), 0.130f, 0.019f, 0.16f),
            LockSpec(floatArrayOf(0.44f, 0.62f, -0.04f), floatArrayOf(0.77f, -0.14f, -0.18f), floatArrayOf(0.70f, -1.14f, -0.24f), 0.136f, 0.020f, 0.10f),

            // 10 Soft pillow-draping nape under-locks resting smoothly behind neck & onto upper trapezius/pillow
            LockSpec(floatArrayOf(-0.52f, 0.32f, -0.18f), floatArrayOf(-0.76f, -0.36f, -0.24f), floatArrayOf(-0.74f, -1.18f, -0.32f), 0.146f, 0.021f, 0.13f),
            LockSpec(floatArrayOf(-0.44f, 0.20f, -0.32f), floatArrayOf(-0.72f, -0.50f, -0.38f), floatArrayOf(-0.74f, -1.26f, -0.44f), 0.148f, 0.021f, 0.09f),
            LockSpec(floatArrayOf(-0.34f, 0.06f, -0.46f), floatArrayOf(-0.60f, -0.62f, -0.50f), floatArrayOf(-0.68f, -1.32f, -0.52f), 0.144f, 0.020f, 0.12f),
            LockSpec(floatArrayOf(-0.50f, 0.46f, -0.12f), floatArrayOf(-0.76f, -0.20f, -0.18f), floatArrayOf(-0.72f, -1.14f, -0.26f), 0.142f, 0.020f, 0.18f),
            LockSpec(floatArrayOf(-0.56f, 0.12f, -0.08f), floatArrayOf(-0.74f, -0.46f, -0.14f), floatArrayOf(-0.66f, -1.12f, -0.20f), 0.136f, 0.019f, 0.16f),

            LockSpec(floatArrayOf(0.52f, 0.32f, -0.18f), floatArrayOf(0.76f, -0.36f, -0.24f), floatArrayOf(0.74f, -1.18f, -0.32f), 0.146f, 0.021f, 0.13f),
            LockSpec(floatArrayOf(0.44f, 0.20f, -0.32f), floatArrayOf(0.72f, -0.50f, -0.38f), floatArrayOf(0.74f, -1.26f, -0.44f), 0.148f, 0.021f, 0.09f),
            LockSpec(floatArrayOf(0.34f, 0.06f, -0.46f), floatArrayOf(0.60f, -0.62f, -0.50f), floatArrayOf(0.68f, -1.32f, -0.52f), 0.144f, 0.020f, 0.12f),
            LockSpec(floatArrayOf(0.50f, 0.46f, -0.12f), floatArrayOf(0.76f, -0.20f, -0.18f), floatArrayOf(0.72f, -1.14f, -0.26f), 0.142f, 0.020f, 0.18f),
            LockSpec(floatArrayOf(0.56f, 0.12f, -0.08f), floatArrayOf(0.74f, -0.46f, -0.14f), floatArrayOf(0.66f, -1.12f, -0.20f), 0.136f, 0.019f, 0.16f),

            // 6 Layered dimensional crown volume locks (gives natural cohesive crown silhouette from every angle)
            LockSpec(floatArrayOf(0.14f, 1.01f, 0.08f), floatArrayOf(-0.22f, 0.92f, 0.38f), floatArrayOf(-0.56f, 0.56f, 0.40f), 0.136f, 0.024f, 0.22f),
            LockSpec(floatArrayOf(0.24f, 0.99f, 0.02f), floatArrayOf(0.54f, 0.78f, 0.24f), floatArrayOf(0.73f, 0.32f, 0.18f), 0.134f, 0.023f, 0.16f),
            LockSpec(floatArrayOf(-0.08f, 1.01f, -0.08f), floatArrayOf(-0.50f, 0.76f, 0.16f), floatArrayOf(-0.73f, 0.22f, 0.10f), 0.134f, 0.023f, 0.14f),
            LockSpec(floatArrayOf(0.06f, 1.04f, -0.14f), floatArrayOf(-0.36f, 0.90f, -0.04f), floatArrayOf(-0.70f, 0.42f, -0.12f), 0.136f, 0.023f, 0.18f),
            LockSpec(floatArrayOf(0.12f, 1.02f, -0.16f), floatArrayOf(0.46f, 0.84f, -0.04f), floatArrayOf(0.72f, 0.36f, -0.12f), 0.134f, 0.023f, 0.15f),
            LockSpec(floatArrayOf(-0.02f, 1.04f, 0.14f), floatArrayOf(0.28f, 0.94f, 0.36f), floatArrayOf(0.58f, 0.58f, 0.38f), 0.132f, 0.023f, 0.20f)
        )

        val lockCols = 11
        val lockRows = 18
        val vertsPerLock = lockCols * lockRows
        val trisPerLock = (lockCols - 1) * (lockRows - 1) * 6

        val totalVerts = capVerts + locks.size * vertsPerLock
        val totalIndices = capIndices + locks.size * trisPerLock
        val mesh = DynamicGlMesh(totalVerts, totalIndices)
        val indices = ShortArray(totalIndices)
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        var idxOut = 0
        for (r in 0 until capRows - 1) {
            for (c in 0 until capCols - 1) {
                val i0 = (r * capCols + c).toShort()
                val i1 = (r * capCols + c + 1).toShort()
                val i2 = ((r + 1) * capCols + c).toShort()
                val i3 = ((r + 1) * capCols + c + 1).toShort()
                indices[idxOut++] = i0; indices[idxOut++] = i2; indices[idxOut++] = i1
                indices[idxOut++] = i1; indices[idxOut++] = i2; indices[idxOut++] = i3
            }
        }

        // Part A: v72.0 Natural Proportionate Feminine Hairline Cap (anterior column clustering -> silky curved hairline, zero giant bald dome!)
        for (r in 0 until capRows) {
            val v = r.toFloat() / (capRows - 1)
            for (c in 0 until capCols) {
                val uRaw = (c.toFloat() / (capCols - 1)) * 2f - 1f
                // Cluster columns gently toward the forehead hairline (phi = 0) while preserving smooth side-to-nape spacing
                val uCluster = 0.84f * uRaw + 0.16f * uRaw * uRaw * uRaw
                val phi = uCluster * PI.toFloat()
                val sinP = sin(phi)
                val cosP = cos(phi)

                val frontMask = smoothStep(-0.18f, 0.78f, cosP)
                val backMask = smoothStep(0.05f, 0.85f, -cosP)
                val rearNapeMask = smoothStep(0.42f, 1.00f, -cosP)
                val trueNapeMask = smoothStep(0.62f, 1.00f, -cosP)
                val lateralJawTrim = smoothStep(0.42f, 0.92f, abs(sinP)) * (1f - frontMask * 0.80f) * (1f - smoothStep(0.25f, 0.85f, -cosP))
                val earArchRelief = smoothStep(0.72f, 0.96f, abs(sinP)) * exp(-((cosP + 0.06f) / 0.24f).let { it * it }) * (1f - trueNapeMask)
                // v74.0 / v83 Soft natural feminine forehead hairline (v83 eliminates jagged center V-cutout!)
                val partPeak = exp(-((sinP - 0.20f) / 0.34f).let { it * it }) * frontMask
                val templeSweep = smoothStep(0.22f, 0.84f, abs(sinP - 0.14f)) * frontMask
                val hairlineBreakup = (0.0075f * sin(phi * 11.0f + 0.6f) + 0.0044f * cos(phi * 23.0f - 0.9f)) * frontMask
                val frontRecess = if (v83CleanFraming) {
                    0.186f + 0.006f * exp(-((sinP - 0.06f) / 0.44f).let { it * it }) * frontMask -
                        0.018f * smoothStep(0.30f, 0.86f, abs(sinP)) * frontMask +
                        (0.0022f * sin(phi * 13.0f + 0.4f)) * frontMask
                } else {
                    0.206f + 0.022f * partPeak - 0.020f * templeSweep + hairlineBreakup
                }
                val maxTheta = 0.585f * PI.toFloat() -
                    frontRecess * PI.toFloat() * frontMask -
                    0.072f * PI.toFloat() * lateralJawTrim -
                    0.022f * PI.toFloat() * earArchRelief +
                    0.155f * PI.toFloat() * rearNapeMask

                val theta = (0.008f + v * (maxTheta / PI.toFloat())).coerceAtMost(0.83f) * PI.toFloat()
                val sinT = sin(theta)
                val cosT = cos(theta)

                // Fuller natural crown loft with gentle root-lift off the part line so hair never looks glued tight to skull
                val crownPartLift = 0.016f * (1f - exp(-((sinP - 0.18f) / 0.24f).let { it * it })) * (1f - smoothStep(0.28f, 0.78f, v))
                val crownVolume = 0.116f * (1f - smoothStep(0.24f, 0.88f, v)) + 0.046f * smoothStep(0.18f, 0.80f, v) + crownPartLift
                // Taper hairline flush right onto the scalp at v -> 1 (zero lifted cap shelf!)
                val edgeTaper = 1f - (0.96f + 0.035f * frontMask) * smoothStep(0.66f, 1.0f, v)
                val strandRib = (0.0042f * sin(phi * 24f + v * 4.0f) + 0.0024f * cos(phi * 42f - v * 5.6f)) * (if (v83CleanFraming) 0.58f else 1f)
                val loft = (crownVolume * edgeTaper + strandRib * (1f - smoothStep(0.72f, 1.0f, v))).coerceAtLeast(0.0008f)

                val craniumBack = 1f + 0.095f * backMask * sinT
                val pillowFan = 0.084f * smoothStep(0.62f, 0.94f, v) * trueNapeMask * (1f - 0.45f * smoothStep(0.86f, 1.0f, v))
                val sideHemTuck = -0.016f * smoothStep(0.68f, 1.0f, v) * (1f - frontMask) * (1f - trueNapeMask * 0.70f)
                val lowerDrapeT = smoothStep(0.52f * PI.toFloat(), 0.82f * PI.toFloat(), theta)
                val drapeSinX = sinT + (1f - sinT) * 0.34f * lowerDrapeT * abs(sinP) * trueNapeMask
                val lx = drapeSinX * sinP * (0.686f + loft + pillowFan + sideHemTuck)
                val ly = cosT * (0.978f + loft * 0.88f) - 0.095f * smoothStep(0.66f, 1.0f, v) * trueNapeMask
                val lz = sinT * cosP * (0.778f * craniumBack + loft)

                val wPt = headLocalToWorld(lx, ly, lz)
                val minCapHairZ = BlossomBodyBuilder.mattressSurfaceZ(wPt[1]) + 0.03f
                if (wPt[2] < minCapHairZ) wPt[2] = minCapHairZ
                // Beta 6 adds finer strand-direction normal detail along the cap without altering silhouette
                val strandNormRib = if (betaSoftHair) {
                    0.068f * cos(phi * 28f + v * 3.8f) + 0.042f * sin(phi * 54f - v * 4.6f)
                } else {
                    0.042f * cos(phi * 20f + v * 4.0f)
                }
                val lnx = sinT * sinP + strandNormRib * cosP
                val lny = cosT
                val lnz = sinT * cosP - strandNormRib * sinP
                val wN = headNormalToWorld(lnx, lny, lnz)

                val strandShade = if (betaSoftHair) {
                    (0.5f + 0.32f * sin(phi * 28f + v * 3.8f) + 0.18f * cos(phi * 54f - v * 4.6f)).coerceIn(0f, 1f)
                } else {
                    0.5f + 0.5f * sin(phi * 26f + v * 5.0f)
                }
                val ao = (0.78f + 0.22f * (1f - smoothStep(0.62f, 1.0f, v)) * (0.78f + 0.22f * strandShade)).coerceIn(0.45f, 1f)

                val idx = (r * capCols + c) * stride
                data[idx] = wPt[0]; data[idx + 1] = wPt[1]; data[idx + 2] = wPt[2]
                data[idx + 3] = wN[0]; data[idx + 4] = wN[1]; data[idx + 5] = wN[2]
                data[idx + 6] = v
                data[idx + 7] = strandShade
                data[idx + 8] = ao
                data[idx + 9] = 0.08f
            }
        }

        // Part B: 30 Volumetric Sculpted Layered Bob Hair Under-Locks (verified outward CCW winding!)
        for ((lockIdx, lock) in locks.withIndex()) {
            val baseVert = capVerts + lockIdx * vertsPerLock
            for (r in 0 until lockRows - 1) {
                for (c in 0 until lockCols - 1) {
                    val i0 = (baseVert + r * lockCols + c).toShort()
                    val i1 = (baseVert + r * lockCols + c + 1).toShort()
                    val i2 = (baseVert + (r + 1) * lockCols + c).toShort()
                    val i3 = (baseVert + (r + 1) * lockCols + c + 1).toShort()
                    // B = T x O => d/dc(B) x d/dr(T) = B x T = +O (OUTWARD CCW!)
                    indices[idxOut++] = i0; indices[idxOut++] = i1; indices[idxOut++] = i2
                    indices[idxOut++] = i1; indices[idxOut++] = i3; indices[idxOut++] = i2
                }
            }

            // Deterministic per-lock subtle strand color/highlight variation (strictly Beta 6)
            val lockColorJitter = if (betaSoftHair) {
                0.085f * sin(lockIdx * 2.17f + 0.6f) + 0.045f * cos(lockIdx * 3.91f)
            } else 0f

            for (r in 0 until lockRows) {
                val t = r.toFloat() / (lockRows - 1)
                val omt = 1f - t
                val cx = omt * omt * lock.p0[0] + 2f * omt * t * lock.p1[0] + t * t * lock.p2[0]
                val cy = omt * omt * lock.p0[1] + 2f * omt * t * lock.p1[1] + t * t * lock.p2[1]
                val cz = omt * omt * lock.p0[2] + 2f * omt * t * lock.p1[2] + t * t * lock.p2[2]

                var tx = 2f * omt * (lock.p1[0] - lock.p0[0]) + 2f * t * (lock.p2[0] - lock.p1[0])
                var ty = 2f * omt * (lock.p1[1] - lock.p0[1]) + 2f * t * (lock.p2[1] - lock.p1[1])
                var tz = 2f * omt * (lock.p1[2] - lock.p0[2]) + 2f * t * (lock.p2[2] - lock.p1[2])
                val tLen = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-5f)
                tx /= tLen; ty /= tLen; tz /= tLen

                val drapeW = smoothStep(-0.15f, -0.85f, cy)
                var ox = cx * (1f - 0.45f * drapeW)
                var oy = (cy - 0.12f) * (1f - drapeW) + 0.06f * drapeW
                var oz = cz * (1f - drapeW) + 0.92f * drapeW
                val oDotT = ox * tx + oy * ty + oz * tz
                ox -= tx * oDotT; oy -= ty * oDotT; oz -= tz * oDotT
                val oLen = sqrt(ox * ox + oy * oy + oz * oz).coerceAtLeast(1e-5f)
                ox /= oLen; oy /= oLen; oz /= oLen

                val bx = ty * oz - tz * oy
                val by = tz * ox - tx * oz
                val bz = tx * oy - ty * ox

                // v74.0 Fuller 3D rounded under-lock volume with smooth natural layered tips (never flat paper strips!)
                val rootEnv = 0.68f + 0.32f * smoothStep(0.0f, 0.18f, t)
                val tipWidthFade = if (betaSoftHair) {
                    1f - 0.80f * smoothStep(0.54f, 1.0f, t)
                } else {
                    1f - 0.78f * smoothStep(0.52f, 1.0f, t)
                }
                val curW = lock.halfW * 1.08f * rootEnv * (0.90f + 0.14f * sin(t * PI.toFloat())) * tipWidthFade
                val tipThickFade = if (betaSoftHair) {
                    1f - 0.88f * smoothStep(0.50f, 1.0f, t)
                } else {
                    1f - 0.86f * smoothStep(0.50f, 1.0f, t)
                }
                val curThick = lock.thick * 0.60f * rootEnv * (0.52f + 0.48f * sin(t * PI.toFloat())) * tipThickFade
                val tipZone = smoothStep(0.68f, 1.0f, t)

                for (c in 0 until lockCols) {
                    val u = (c.toFloat() / (lockCols - 1)) * 2f - 1f
                    val arch = cos(u * (PI.toFloat() * 0.5f))
                    // Beta 6: subtle organic strand-end variation at lock tips
                    val tipIrregular = if (betaSoftHair && tipZone > 0.001f) {
                        (0.020f * sin(u * 4.8f + lockIdx * 1.73f) + 0.011f * cos(u * 9.1f - lockIdx * 2.41f)) * tipZone
                    } else 0f
                    val lx = cx + bx * (u * curW) + ox * (arch * curThick) + tx * tipIrregular
                    val ly = cy + by * (u * curW) + oy * (arch * curThick) + ty * tipIrregular
                    val lz = cz + bz * (u * curW) + oz * (arch * curThick) + tz * tipIrregular

                    // Tubular 3D strand-clump normals so each lock reads as rounded layered hair mass
                    val strandRipple = if (betaSoftHair) {
                        (0.16f * sin(u * 13.5f + lockIdx * 1.3f) + 0.08f * cos(u * 23.0f - lockIdx * 2.1f)) * arch
                    } else 0f
                    val lnx = ox * (0.76f * arch + 0.24f) + bx * (u * 0.60f + strandRipple)
                    val lny = oy * (0.76f * arch + 0.24f) + by * (u * 0.60f + strandRipple)
                    val lnz = oz * (0.76f * arch + 0.24f) + bz * (u * 0.60f + strandRipple)

                    val wPt = headLocalToWorld(lx, ly, lz)
                    val minHairZ = BlossomBodyBuilder.mattressSurfaceZ(wPt[1]) + 0.03f
                    if (wPt[2] < minHairZ) wPt[2] = minHairZ
                    val wN = headNormalToWorld(lnx, lny, lnz)

                    val strandRibVal = if (betaSoftHair) {
                        (0.5f + 0.34f * cos(u * PI.toFloat()) + 0.16f * sin(u * 13.5f + lockIdx * 1.3f)).coerceIn(0f, 1f)
                    } else {
                        0.5f + 0.5f * cos(u * PI.toFloat())
                    }
                    val idx = (baseVert + r * lockCols + c) * stride
                    data[idx] = wPt[0]; data[idx + 1] = wPt[1]; data[idx + 2] = wPt[2]
                    data[idx + 3] = wN[0]; data[idx + 4] = wN[1]; data[idx + 5] = wN[2]
                    data[idx + 6] = t
                    data[idx + 7] = strandRibVal
                    data[idx + 8] = (0.70f + 0.30f * arch).coerceIn(0.52f, 1f)
                    data[idx + 9] = (lock.shadeBias + lockColorJitter).coerceIn(0.02f, 0.44f)
                }
            }
        }

        mesh.setIndices(indices)
        mesh.commitVertices()
        return mesh
    }

    // -------------------------------------------------------------------------
    // 5B. V74.0 VOLUMETRIC MULTI-TIER LAYERED HAIR LOCK CARDS,
    //     PARTED CROWN VOLUME, FEATHERED CURTAIN BANGS & SUNLIT FLYAWAYS
    //     112 sculpted, S-waved 3D rounded ribbons arranged across 5 depth tiers:
    //       - Tier 1 (16): Part-line & crown root-lift dimensional volume locks
    //       - Tier 2 (26): Lush forehead hairline softeners, curtain bangs & temple wisps
    //       - Tier 3 (32): Multi-depth staggered cheekbone/jaw/collarbone wave clusters
    //       - Tier 4 (22): Lush pillow-fanned cascading nape & back wave locks
    //       - Tier 5 (16): Airy backlit crown, temple & outer-silhouette flyaway halo
    //     vMat.w encodes tierType + seed: [0..1) = airy wisp/flyaway,
    //     [1..2) = dense sculpted volumetric lock card with feathered needle tips.
    // -------------------------------------------------------------------------
    fun buildBlossomHairWispsMesh(v83CleanFraming: Boolean = false): DynamicGlMesh {
        data class WispSpec(
            val p0: FloatArray,
            val p1: FloatArray,
            val p2: FloatArray,
            val halfW: Float,
            val archLoft: Float,
            val waveAmp: Float,
            val isVolumetricLock: Boolean,
            val seed: Float
        )

        val tier2Bangs = if (v83CleanFraming) {
            // v83 Clean Soft Feathered Forehead Bangs matching the 4-panel reference portrait:
            // continuous gentle arc across x = -0.48..+0.48 (y = 0.36..0.44 center -> 0.24..0.30 temples)
            // completely eliminating the giant jagged mountain-peak cutout in the center forehead!
            listOf(
                // 10 evenly-spaced primary volumetric soft fringe locks spanning full forehead smoothly
                WispSpec(floatArrayOf(0.02f, 0.91f, 0.45f), floatArrayOf(-0.02f, 0.66f, 0.70f), floatArrayOf(-0.04f, 0.40f, 0.72f), 0.116f, 0.021f, 0.006f, true, 0.11f),
                WispSpec(floatArrayOf(0.08f, 0.91f, 0.45f), floatArrayOf(0.10f, 0.66f, 0.70f), floatArrayOf(0.10f, 0.39f, 0.71f), 0.114f, 0.021f, 0.006f, true, 0.42f),
                WispSpec(floatArrayOf(-0.06f, 0.91f, 0.45f), floatArrayOf(-0.14f, 0.65f, 0.69f), floatArrayOf(-0.18f, 0.39f, 0.70f), 0.114f, 0.021f, 0.006f, true, 0.73f),
                WispSpec(floatArrayOf(0.14f, 0.90f, 0.44f), floatArrayOf(0.22f, 0.64f, 0.67f), floatArrayOf(0.24f, 0.38f, 0.68f), 0.112f, 0.022f, 0.006f, true, 0.16f),
                WispSpec(floatArrayOf(-0.12f, 0.90f, 0.44f), floatArrayOf(-0.26f, 0.63f, 0.66f), floatArrayOf(-0.32f, 0.37f, 0.65f), 0.112f, 0.022f, 0.007f, true, 0.23f),
                WispSpec(floatArrayOf(0.20f, 0.89f, 0.43f), floatArrayOf(0.34f, 0.62f, 0.63f), floatArrayOf(0.38f, 0.35f, 0.61f), 0.110f, 0.022f, 0.007f, true, 0.67f),
                WispSpec(floatArrayOf(-0.18f, 0.89f, 0.43f), floatArrayOf(-0.38f, 0.60f, 0.61f), floatArrayOf(-0.46f, 0.32f, 0.57f), 0.108f, 0.022f, 0.008f, true, 0.61f),
                WispSpec(floatArrayOf(0.24f, 0.88f, 0.42f), floatArrayOf(0.46f, 0.56f, 0.56f), floatArrayOf(0.56f, 0.24f, 0.49f), 0.106f, 0.022f, 0.008f, true, 0.37f),
                WispSpec(floatArrayOf(-0.24f, 0.87f, 0.42f), floatArrayOf(-0.48f, 0.54f, 0.54f), floatArrayOf(-0.62f, 0.18f, 0.45f), 0.104f, 0.022f, 0.008f, true, 0.85f),
                WispSpec(floatArrayOf(0.28f, 0.86f, 0.41f), floatArrayOf(0.56f, 0.46f, 0.49f), floatArrayOf(0.70f, -0.02f, 0.36f), 0.096f, 0.020f, 0.008f, true, 0.49f),
                // 8 soft overlapping wispy fringe layers feathering the bang tips cleanly
                WispSpec(floatArrayOf(0.00f, 0.87f, 0.50f), floatArrayOf(0.03f, 0.60f, 0.72f), floatArrayOf(0.03f, 0.36f, 0.73f), 0.086f, 0.014f, 0.005f, false, 0.35f),
                WispSpec(floatArrayOf(-0.08f, 0.87f, 0.50f), floatArrayOf(-0.10f, 0.60f, 0.71f), floatArrayOf(-0.11f, 0.37f, 0.72f), 0.084f, 0.014f, 0.005f, false, 0.59f),
                WispSpec(floatArrayOf(0.10f, 0.87f, 0.49f), floatArrayOf(0.16f, 0.59f, 0.70f), floatArrayOf(0.17f, 0.36f, 0.70f), 0.084f, 0.014f, 0.005f, false, 0.81f),
                WispSpec(floatArrayOf(-0.14f, 0.86f, 0.49f), floatArrayOf(-0.22f, 0.58f, 0.68f), floatArrayOf(-0.26f, 0.35f, 0.67f), 0.082f, 0.014f, 0.006f, false, 0.27f),
                WispSpec(floatArrayOf(0.16f, 0.86f, 0.48f), floatArrayOf(0.28f, 0.58f, 0.66f), floatArrayOf(0.32f, 0.34f, 0.64f), 0.082f, 0.014f, 0.006f, false, 0.93f),
                WispSpec(floatArrayOf(-0.20f, 0.85f, 0.48f), floatArrayOf(-0.34f, 0.56f, 0.63f), floatArrayOf(-0.40f, 0.31f, 0.60f), 0.078f, 0.013f, 0.006f, false, 0.48f),
                WispSpec(floatArrayOf(0.22f, 0.85f, 0.47f), floatArrayOf(0.40f, 0.55f, 0.60f), floatArrayOf(0.46f, 0.30f, 0.56f), 0.078f, 0.013f, 0.006f, false, 0.53f),
                WispSpec(floatArrayOf(0.05f, 0.86f, 0.51f), floatArrayOf(-0.04f, 0.60f, 0.72f), floatArrayOf(-0.04f, 0.37f, 0.73f), 0.082f, 0.013f, 0.005f, false, 0.31f),
                // 8 soft temple-framing cheek wisps tucked neatly beside the face
                WispSpec(floatArrayOf(-0.26f, 0.76f, 0.53f), floatArrayOf(-0.48f, 0.48f, 0.54f), floatArrayOf(-0.66f, 0.16f, 0.43f), 0.066f, 0.012f, 0.006f, false, 0.44f),
                WispSpec(floatArrayOf(0.30f, 0.76f, 0.51f), floatArrayOf(0.50f, 0.48f, 0.51f), floatArrayOf(0.67f, 0.14f, 0.41f), 0.066f, 0.012f, 0.006f, false, 0.78f),
                WispSpec(floatArrayOf(-0.44f, 0.60f, 0.38f), floatArrayOf(-0.66f, 0.24f, 0.39f), floatArrayOf(-0.71f, -0.14f, 0.34f), 0.062f, 0.012f, 0.007f, false, 0.82f),
                WispSpec(floatArrayOf(-0.38f, 0.68f, 0.44f), floatArrayOf(-0.61f, 0.34f, 0.45f), floatArrayOf(-0.69f, 0.00f, 0.38f), 0.056f, 0.011f, 0.006f, false, 0.28f),
                WispSpec(floatArrayOf(0.44f, 0.60f, 0.38f), floatArrayOf(0.66f, 0.24f, 0.39f), floatArrayOf(0.71f, -0.14f, 0.34f), 0.062f, 0.012f, 0.007f, false, 0.91f),
                WispSpec(floatArrayOf(0.38f, 0.68f, 0.44f), floatArrayOf(0.61f, 0.34f, 0.45f), floatArrayOf(0.69f, 0.00f, 0.38f), 0.056f, 0.011f, 0.006f, false, 0.52f),
                WispSpec(floatArrayOf(-0.32f, 0.72f, 0.45f), floatArrayOf(-0.59f, 0.28f, 0.45f), floatArrayOf(-0.67f, -0.30f, 0.35f), 0.060f, 0.012f, 0.007f, false, 0.64f),
                WispSpec(floatArrayOf(0.32f, 0.72f, 0.45f), floatArrayOf(0.59f, 0.28f, 0.45f), floatArrayOf(0.67f, -0.30f, 0.35f), 0.060f, 0.012f, 0.007f, false, 0.19f)
            )
        } else {
            listOf(
                // --- Tier 2 (26): Lush Overlapping Forehead Curtain Bangs, Organic Hairline Feathering & Temple Wisps ---
                // (Softly drapes across the entire forehead arc y=0.30..0.66 so ZERO sharp bald cutout line ever shows!)
                WispSpec(floatArrayOf(0.18f, 0.90f, 0.44f), floatArrayOf(-0.06f, 0.64f, 0.69f), floatArrayOf(-0.38f, 0.32f, 0.64f), 0.118f, 0.026f, 0.012f, true, 0.11f),
                WispSpec(floatArrayOf(0.12f, 0.92f, 0.44f), floatArrayOf(-0.24f, 0.58f, 0.65f), floatArrayOf(-0.58f, 0.18f, 0.50f), 0.116f, 0.026f, 0.014f, true, 0.23f),
                WispSpec(floatArrayOf(0.16f, 0.88f, 0.47f), floatArrayOf(0.00f, 0.62f, 0.71f), floatArrayOf(-0.20f, 0.38f, 0.70f), 0.108f, 0.022f, 0.011f, true, 0.42f),
                WispSpec(floatArrayOf(0.04f, 0.89f, 0.48f), floatArrayOf(-0.16f, 0.62f, 0.69f), floatArrayOf(-0.44f, 0.34f, 0.62f), 0.098f, 0.020f, 0.011f, true, 0.73f),
                WispSpec(floatArrayOf(0.22f, 0.88f, 0.47f), floatArrayOf(0.08f, 0.63f, 0.71f), floatArrayOf(-0.06f, 0.40f, 0.71f), 0.096f, 0.019f, 0.010f, true, 0.16f),
                WispSpec(floatArrayOf(0.20f, 0.90f, 0.45f), floatArrayOf(0.34f, 0.63f, 0.65f), floatArrayOf(0.56f, 0.32f, 0.54f), 0.112f, 0.025f, 0.012f, true, 0.67f),
                WispSpec(floatArrayOf(0.24f, 0.89f, 0.43f), floatArrayOf(0.48f, 0.56f, 0.56f), floatArrayOf(0.68f, 0.12f, 0.42f), 0.110f, 0.025f, 0.014f, true, 0.37f),
                WispSpec(floatArrayOf(0.28f, 0.86f, 0.43f), floatArrayOf(0.58f, 0.46f, 0.50f), floatArrayOf(0.73f, -0.08f, 0.36f), 0.096f, 0.022f, 0.012f, true, 0.49f),
                WispSpec(floatArrayOf(0.18f, 0.88f, 0.48f), floatArrayOf(0.24f, 0.62f, 0.68f), floatArrayOf(0.44f, 0.38f, 0.61f), 0.102f, 0.021f, 0.010f, true, 0.85f),
                WispSpec(floatArrayOf(-0.10f, 0.86f, 0.51f), floatArrayOf(-0.40f, 0.52f, 0.58f), floatArrayOf(-0.70f, 0.02f, 0.40f), 0.104f, 0.024f, 0.014f, true, 0.61f),
                // Center & brow-grazing feathery side-swept fringe wisps (completely dissolves forehead hairline arc!)
                WispSpec(floatArrayOf(0.14f, 0.85f, 0.51f), floatArrayOf(-0.08f, 0.56f, 0.72f), floatArrayOf(-0.30f, 0.28f, 0.66f), 0.078f, 0.015f, 0.012f, false, 0.35f),
                WispSpec(floatArrayOf(0.19f, 0.84f, 0.51f), floatArrayOf(0.06f, 0.56f, 0.72f), floatArrayOf(-0.12f, 0.34f, 0.72f), 0.072f, 0.014f, 0.011f, false, 0.59f),
                WispSpec(floatArrayOf(0.21f, 0.84f, 0.50f), floatArrayOf(0.26f, 0.56f, 0.68f), floatArrayOf(0.48f, 0.26f, 0.56f), 0.078f, 0.015f, 0.012f, false, 0.81f),
                WispSpec(floatArrayOf(0.08f, 0.86f, 0.50f), floatArrayOf(-0.24f, 0.54f, 0.68f), floatArrayOf(-0.52f, 0.24f, 0.56f), 0.080f, 0.016f, 0.012f, false, 0.27f),
                WispSpec(floatArrayOf(0.20f, 0.87f, 0.49f), floatArrayOf(0.14f, 0.60f, 0.71f), floatArrayOf(0.32f, 0.36f, 0.66f), 0.074f, 0.014f, 0.010f, false, 0.93f),
                WispSpec(floatArrayOf(-0.02f, 0.85f, 0.52f), floatArrayOf(-0.18f, 0.56f, 0.70f), floatArrayOf(-0.42f, 0.30f, 0.62f), 0.068f, 0.013f, 0.011f, false, 0.48f),
                WispSpec(floatArrayOf(-0.04f, 0.82f, 0.52f), floatArrayOf(-0.22f, 0.58f, 0.67f), floatArrayOf(-0.48f, 0.34f, 0.58f), 0.076f, 0.013f, 0.010f, false, 0.53f),
                WispSpec(floatArrayOf(0.16f, 0.83f, 0.50f), floatArrayOf(0.28f, 0.60f, 0.66f), floatArrayOf(0.48f, 0.38f, 0.58f), 0.074f, 0.013f, 0.010f, false, 0.31f),
                // Delicate feathered forehead-corner & temple baby hairs
                WispSpec(floatArrayOf(-0.24f, 0.76f, 0.55f), floatArrayOf(-0.48f, 0.48f, 0.56f), floatArrayOf(-0.68f, 0.16f, 0.44f), 0.066f, 0.013f, 0.010f, false, 0.44f),
                WispSpec(floatArrayOf(0.32f, 0.76f, 0.52f), floatArrayOf(0.52f, 0.48f, 0.52f), floatArrayOf(0.69f, 0.14f, 0.42f), 0.066f, 0.013f, 0.010f, false, 0.78f),
                WispSpec(floatArrayOf(-0.44f, 0.60f, 0.38f), floatArrayOf(-0.67f, 0.24f, 0.40f), floatArrayOf(-0.72f, -0.14f, 0.34f), 0.062f, 0.012f, 0.011f, false, 0.82f),
                WispSpec(floatArrayOf(-0.38f, 0.68f, 0.44f), floatArrayOf(-0.62f, 0.34f, 0.46f), floatArrayOf(-0.70f, 0.00f, 0.39f), 0.056f, 0.011f, 0.010f, false, 0.28f),
                WispSpec(floatArrayOf(0.44f, 0.60f, 0.38f), floatArrayOf(0.67f, 0.24f, 0.40f), floatArrayOf(0.72f, -0.14f, 0.34f), 0.062f, 0.012f, 0.011f, false, 0.91f),
                WispSpec(floatArrayOf(0.38f, 0.68f, 0.44f), floatArrayOf(0.62f, 0.34f, 0.46f), floatArrayOf(0.70f, 0.00f, 0.39f), 0.056f, 0.011f, 0.010f, false, 0.52f),
                WispSpec(floatArrayOf(-0.32f, 0.72f, 0.46f), floatArrayOf(-0.60f, 0.28f, 0.46f), floatArrayOf(-0.68f, -0.30f, 0.36f), 0.060f, 0.012f, 0.012f, false, 0.64f),
                WispSpec(floatArrayOf(0.32f, 0.72f, 0.46f), floatArrayOf(0.60f, 0.28f, 0.46f), floatArrayOf(0.68f, -0.30f, 0.36f), 0.060f, 0.012f, 0.012f, false, 0.19f)
            )
        }

        val wisps = listOf(
            // --- Tier 1 (16): Fuller Part-Line & Crown Root-Lift Volumetric Arches ---
            WispSpec(floatArrayOf(0.20f, 1.02f, 0.16f), floatArrayOf(-0.20f, 1.00f, 0.48f), floatArrayOf(-0.60f, 0.56f, 0.48f), 0.122f, 0.038f, 0.015f, true, 0.07f),
            WispSpec(floatArrayOf(0.18f, 1.05f, 0.04f), floatArrayOf(-0.30f, 0.98f, 0.34f), floatArrayOf(-0.70f, 0.44f, 0.34f), 0.128f, 0.040f, 0.016f, true, 0.19f),
            WispSpec(floatArrayOf(0.16f, 1.07f, -0.08f), floatArrayOf(-0.36f, 0.95f, 0.14f), floatArrayOf(-0.77f, 0.34f, 0.16f), 0.132f, 0.038f, 0.015f, true, 0.31f),
            WispSpec(floatArrayOf(0.12f, 1.08f, -0.18f), floatArrayOf(-0.40f, 0.93f, -0.06f), floatArrayOf(-0.79f, 0.30f, -0.10f), 0.130f, 0.036f, 0.014f, true, 0.44f),
            WispSpec(floatArrayOf(0.24f, 1.01f, 0.16f), floatArrayOf(0.54f, 0.88f, 0.38f), floatArrayOf(0.76f, 0.38f, 0.32f), 0.120f, 0.038f, 0.015f, true, 0.56f),
            WispSpec(floatArrayOf(0.24f, 1.04f, 0.02f), floatArrayOf(0.60f, 0.85f, 0.22f), floatArrayOf(0.81f, 0.28f, 0.18f), 0.126f, 0.038f, 0.016f, true, 0.68f),
            WispSpec(floatArrayOf(0.20f, 1.07f, -0.10f), floatArrayOf(0.58f, 0.87f, 0.04f), floatArrayOf(0.82f, 0.26f, -0.02f), 0.130f, 0.036f, 0.015f, true, 0.79f),
            WispSpec(floatArrayOf(0.14f, 1.09f, -0.22f), floatArrayOf(0.52f, 0.89f, -0.14f), floatArrayOf(0.80f, 0.28f, -0.18f), 0.128f, 0.034f, 0.014f, true, 0.88f),
            WispSpec(floatArrayOf(-0.02f, 1.08f, 0.14f), floatArrayOf(-0.44f, 0.89f, 0.40f), floatArrayOf(-0.75f, 0.30f, 0.34f), 0.116f, 0.036f, 0.017f, true, 0.24f),
            WispSpec(floatArrayOf(0.06f, 1.09f, 0.18f), floatArrayOf(0.40f, 0.93f, 0.44f), floatArrayOf(0.72f, 0.44f, 0.40f), 0.114f, 0.035f, 0.016f, true, 0.63f),
            // Extra upper-crown lift & top-temple rounding layers (breaks any flat skull silhouette in front & 3/4 views!)
            WispSpec(floatArrayOf(0.14f, 1.09f, 0.22f), floatArrayOf(-0.14f, 1.02f, 0.52f), floatArrayOf(-0.52f, 0.62f, 0.52f), 0.112f, 0.034f, 0.014f, true, 0.13f),
            WispSpec(floatArrayOf(0.22f, 1.07f, 0.20f), floatArrayOf(0.44f, 0.94f, 0.46f), floatArrayOf(0.70f, 0.48f, 0.40f), 0.110f, 0.034f, 0.014f, true, 0.51f),
            WispSpec(floatArrayOf(0.04f, 1.11f, 0.04f), floatArrayOf(-0.46f, 0.96f, 0.24f), floatArrayOf(-0.80f, 0.20f, 0.18f), 0.120f, 0.036f, 0.016f, true, 0.72f),
            WispSpec(floatArrayOf(0.16f, 1.10f, 0.02f), floatArrayOf(0.54f, 0.92f, 0.24f), floatArrayOf(0.82f, 0.18f, 0.18f), 0.120f, 0.036f, 0.016f, true, 0.37f),
            WispSpec(floatArrayOf(-0.10f, 1.10f, -0.10f), floatArrayOf(-0.56f, 0.88f, 0.04f), floatArrayOf(-0.83f, 0.10f, -0.02f), 0.124f, 0.034f, 0.015f, true, 0.84f),
            WispSpec(floatArrayOf(0.24f, 1.09f, -0.12f), floatArrayOf(0.62f, 0.84f, 0.02f), floatArrayOf(0.84f, 0.08f, -0.04f), 0.124f, 0.034f, 0.015f, true, 0.29f)
        ) + tier2Bangs + listOf(

            // --- Tier 3 (32): Multi-Depth Staggered Cheekbone, Jaw & Collarbone Volumetric Wave Layers ---
            // Left side (16): inner cheek-huggers, mid wavy bob layers & outer voluminous contour curls
            WispSpec(floatArrayOf(-0.34f, 0.80f, 0.30f), floatArrayOf(-0.76f, 0.12f, 0.30f), floatArrayOf(-0.56f, -0.86f, 0.22f), 0.098f, 0.026f, 0.016f, true, 0.15f),
            WispSpec(floatArrayOf(-0.42f, 0.74f, 0.16f), floatArrayOf(-0.81f, -0.04f, 0.16f), floatArrayOf(-0.64f, -1.04f, 0.08f), 0.102f, 0.028f, 0.017f, true, 0.29f),
            WispSpec(floatArrayOf(-0.30f, 0.84f, 0.26f), floatArrayOf(-0.77f, 0.22f, 0.24f), floatArrayOf(-0.60f, -0.74f, 0.20f), 0.094f, 0.025f, 0.015f, true, 0.43f),
            WispSpec(floatArrayOf(-0.48f, 0.56f, 0.06f), floatArrayOf(-0.82f, -0.18f, 0.04f), floatArrayOf(-0.69f, -1.16f, -0.08f), 0.102f, 0.028f, 0.016f, true, 0.57f),
            WispSpec(floatArrayOf(-0.36f, 0.74f, 0.34f), floatArrayOf(-0.72f, 0.04f, 0.34f), floatArrayOf(-0.54f, -0.66f, 0.28f), 0.072f, 0.016f, 0.014f, false, 0.71f),
            WispSpec(floatArrayOf(-0.46f, 0.66f, 0.10f), floatArrayOf(-0.81f, -0.08f, 0.10f), floatArrayOf(-0.66f, -1.06f, 0.00f), 0.098f, 0.026f, 0.016f, true, 0.84f),
            WispSpec(floatArrayOf(-0.52f, 0.46f, -0.02f), floatArrayOf(-0.82f, -0.28f, -0.04f), floatArrayOf(-0.73f, -1.22f, -0.14f), 0.098f, 0.026f, 0.015f, true, 0.35f),
            WispSpec(floatArrayOf(-0.40f, 0.68f, 0.24f), floatArrayOf(-0.77f, -0.14f, 0.20f), floatArrayOf(-0.60f, -1.10f, 0.12f), 0.070f, 0.016f, 0.015f, false, 0.94f),
            WispSpec(floatArrayOf(-0.38f, 0.76f, 0.28f), floatArrayOf(-0.74f, -0.10f, 0.26f), floatArrayOf(-0.52f, -1.12f, 0.20f), 0.066f, 0.015f, 0.016f, false, 0.22f),
            WispSpec(floatArrayOf(-0.44f, 0.62f, 0.14f), floatArrayOf(-0.79f, -0.24f, 0.12f), floatArrayOf(-0.62f, -1.24f, 0.02f), 0.068f, 0.015f, 0.016f, false, 0.66f),
            // Additional staggered cheek-framing & outer bob bounce layers (left)
            WispSpec(floatArrayOf(-0.26f, 0.88f, 0.34f), floatArrayOf(-0.74f, 0.28f, 0.34f), floatArrayOf(-0.62f, -0.48f, 0.28f), 0.096f, 0.028f, 0.015f, true, 0.12f),
            WispSpec(floatArrayOf(-0.38f, 0.82f, 0.18f), floatArrayOf(-0.85f, 0.10f, 0.18f), floatArrayOf(-0.72f, -0.78f, 0.12f), 0.104f, 0.032f, 0.018f, true, 0.48f),
            WispSpec(floatArrayOf(-0.44f, 0.72f, 0.02f), floatArrayOf(-0.86f, -0.12f, 0.02f), floatArrayOf(-0.76f, -0.96f, -0.06f), 0.106f, 0.030f, 0.017f, true, 0.76f),
            WispSpec(floatArrayOf(-0.34f, 0.74f, 0.36f), floatArrayOf(-0.68f, -0.02f, 0.36f), floatArrayOf(-0.48f, -0.54f, 0.32f), 0.074f, 0.018f, 0.014f, true, 0.39f),
            WispSpec(floatArrayOf(-0.46f, 0.58f, 0.22f), floatArrayOf(-0.78f, -0.22f, 0.20f), floatArrayOf(-0.56f, -0.94f, 0.18f), 0.084f, 0.022f, 0.016f, true, 0.62f),
            WispSpec(floatArrayOf(-0.50f, 0.50f, 0.08f), floatArrayOf(-0.84f, -0.34f, 0.08f), floatArrayOf(-0.68f, -1.08f, 0.02f), 0.088f, 0.024f, 0.016f, true, 0.89f),

            // Right side (16): mirrored organic asymmetry with staggered tip lengths & layered depth
            WispSpec(floatArrayOf(0.34f, 0.80f, 0.30f), floatArrayOf(0.76f, 0.12f, 0.30f), floatArrayOf(0.56f, -0.88f, 0.22f), 0.098f, 0.026f, 0.016f, true, 0.19f),
            WispSpec(floatArrayOf(0.42f, 0.74f, 0.16f), floatArrayOf(0.81f, -0.04f, 0.16f), floatArrayOf(0.64f, -1.06f, 0.08f), 0.102f, 0.028f, 0.017f, true, 0.33f),
            WispSpec(floatArrayOf(0.31f, 0.83f, 0.26f), floatArrayOf(0.77f, 0.22f, 0.25f), floatArrayOf(0.60f, -0.76f, 0.20f), 0.094f, 0.025f, 0.015f, true, 0.47f),
            WispSpec(floatArrayOf(0.48f, 0.56f, 0.06f), floatArrayOf(0.82f, -0.18f, 0.04f), floatArrayOf(0.69f, -1.18f, -0.08f), 0.102f, 0.028f, 0.016f, true, 0.63f),
            WispSpec(floatArrayOf(0.36f, 0.74f, 0.34f), floatArrayOf(0.72f, 0.04f, 0.34f), floatArrayOf(0.54f, -0.68f, 0.28f), 0.072f, 0.016f, 0.014f, false, 0.76f),
            WispSpec(floatArrayOf(0.46f, 0.66f, 0.10f), floatArrayOf(0.81f, -0.08f, 0.10f), floatArrayOf(0.66f, -1.08f, 0.00f), 0.098f, 0.026f, 0.016f, true, 0.89f),
            WispSpec(floatArrayOf(0.52f, 0.46f, -0.02f), floatArrayOf(0.82f, -0.28f, -0.04f), floatArrayOf(0.73f, -1.24f, -0.14f), 0.098f, 0.026f, 0.015f, true, 0.41f),
            WispSpec(floatArrayOf(0.40f, 0.68f, 0.24f), floatArrayOf(0.77f, -0.14f, 0.20f), floatArrayOf(0.60f, -1.12f, 0.12f), 0.070f, 0.016f, 0.015f, false, 0.06f),
            WispSpec(floatArrayOf(0.38f, 0.76f, 0.28f), floatArrayOf(0.74f, -0.10f, 0.26f), floatArrayOf(0.52f, -1.14f, 0.20f), 0.066f, 0.015f, 0.016f, false, 0.58f),
            WispSpec(floatArrayOf(0.44f, 0.62f, 0.14f), floatArrayOf(0.79f, -0.24f, 0.12f), floatArrayOf(0.62f, -1.26f, 0.02f), 0.068f, 0.015f, 0.016f, false, 0.81f),
            // Additional staggered cheek-framing & outer bob bounce layers (right)
            WispSpec(floatArrayOf(0.26f, 0.88f, 0.34f), floatArrayOf(0.74f, 0.28f, 0.34f), floatArrayOf(0.62f, -0.50f, 0.28f), 0.096f, 0.028f, 0.015f, true, 0.25f),
            WispSpec(floatArrayOf(0.38f, 0.82f, 0.18f), floatArrayOf(0.85f, 0.10f, 0.18f), floatArrayOf(0.72f, -0.80f, 0.12f), 0.104f, 0.032f, 0.018f, true, 0.54f),
            WispSpec(floatArrayOf(0.44f, 0.72f, 0.02f), floatArrayOf(0.86f, -0.12f, 0.02f), floatArrayOf(0.76f, -0.98f, -0.06f), 0.106f, 0.030f, 0.017f, true, 0.83f),
            WispSpec(floatArrayOf(0.34f, 0.74f, 0.36f), floatArrayOf(0.68f, -0.02f, 0.36f), floatArrayOf(0.48f, -0.56f, 0.32f), 0.074f, 0.018f, 0.014f, true, 0.44f),
            WispSpec(floatArrayOf(0.46f, 0.58f, 0.22f), floatArrayOf(0.78f, -0.22f, 0.20f), floatArrayOf(0.56f, -0.96f, 0.18f), 0.084f, 0.022f, 0.016f, true, 0.70f),
            WispSpec(floatArrayOf(0.50f, 0.50f, 0.08f), floatArrayOf(0.84f, -0.34f, 0.08f), floatArrayOf(0.68f, -1.10f, 0.02f), 0.088f, 0.024f, 0.016f, true, 0.92f),

            // --- Tier 4 (22): Lush Layered Back & Pillow-Fanned Nape Wave Locks ---
            WispSpec(floatArrayOf(-0.52f, 0.24f, -0.16f), floatArrayOf(-0.80f, -0.40f, -0.22f), floatArrayOf(-0.82f, -1.26f, -0.30f), 0.106f, 0.024f, 0.015f, true, 0.14f),
            WispSpec(floatArrayOf(-0.44f, 0.12f, -0.30f), floatArrayOf(-0.76f, -0.56f, -0.36f), floatArrayOf(-0.84f, -1.34f, -0.42f), 0.110f, 0.024f, 0.015f, true, 0.38f),
            WispSpec(floatArrayOf(-0.56f, 0.04f, -0.02f), floatArrayOf(-0.78f, -0.52f, -0.04f), floatArrayOf(-0.76f, -1.24f, -0.14f), 0.100f, 0.022f, 0.014f, true, 0.72f),
            WispSpec(floatArrayOf(-0.34f, 0.00f, -0.44f), floatArrayOf(-0.66f, -0.66f, -0.48f), floatArrayOf(-0.78f, -1.40f, -0.50f), 0.108f, 0.022f, 0.014f, true, 0.22f),
            WispSpec(floatArrayOf(-0.48f, 0.38f, -0.08f), floatArrayOf(-0.80f, -0.26f, -0.14f), floatArrayOf(-0.80f, -1.20f, -0.24f), 0.102f, 0.024f, 0.015f, true, 0.55f),
            WispSpec(floatArrayOf(-0.54f, -0.12f, -0.16f), floatArrayOf(-0.80f, -0.72f, -0.24f), floatArrayOf(-0.86f, -1.36f, -0.32f), 0.086f, 0.018f, 0.014f, false, 0.87f),
            WispSpec(floatArrayOf(-0.40f, -0.10f, -0.38f), floatArrayOf(-0.70f, -0.76f, -0.44f), floatArrayOf(-0.82f, -1.44f, -0.46f), 0.088f, 0.018f, 0.014f, false, 0.65f),
            WispSpec(floatArrayOf(-0.24f, -0.06f, -0.50f), floatArrayOf(-0.52f, -0.76f, -0.54f), floatArrayOf(-0.68f, -1.42f, -0.54f), 0.100f, 0.020f, 0.013f, true, 0.09f),
            // Back-mid depth wave clusters (left)
            WispSpec(floatArrayOf(-0.46f, 0.54f, -0.18f), floatArrayOf(-0.84f, -0.14f, -0.22f), floatArrayOf(-0.84f, -1.04f, -0.28f), 0.104f, 0.026f, 0.016f, true, 0.43f),
            WispSpec(floatArrayOf(-0.36f, 0.36f, -0.34f), floatArrayOf(-0.74f, -0.36f, -0.38f), floatArrayOf(-0.80f, -1.16f, -0.44f), 0.106f, 0.024f, 0.015f, true, 0.77f),
            WispSpec(floatArrayOf(-0.20f, 0.24f, -0.48f), floatArrayOf(-0.54f, -0.48f, -0.52f), floatArrayOf(-0.64f, -1.24f, -0.54f), 0.102f, 0.022f, 0.014f, true, 0.31f),

            WispSpec(floatArrayOf(0.52f, 0.24f, -0.16f), floatArrayOf(0.80f, -0.40f, -0.22f), floatArrayOf(0.82f, -1.28f, -0.30f), 0.106f, 0.024f, 0.015f, true, 0.21f),
            WispSpec(floatArrayOf(0.44f, 0.12f, -0.30f), floatArrayOf(0.76f, -0.56f, -0.36f), floatArrayOf(0.84f, -1.36f, -0.42f), 0.110f, 0.024f, 0.015f, true, 0.54f),
            WispSpec(floatArrayOf(0.56f, 0.04f, -0.02f), floatArrayOf(0.78f, -0.52f, -0.04f), floatArrayOf(0.76f, -1.26f, -0.14f), 0.100f, 0.022f, 0.014f, true, 0.79f),
            WispSpec(floatArrayOf(0.34f, 0.00f, -0.44f), floatArrayOf(0.66f, -0.66f, -0.48f), floatArrayOf(0.78f, -1.42f, -0.50f), 0.108f, 0.022f, 0.014f, true, 0.30f),
            WispSpec(floatArrayOf(0.48f, 0.38f, -0.08f), floatArrayOf(0.80f, -0.26f, -0.14f), floatArrayOf(0.80f, -1.22f, -0.24f), 0.102f, 0.024f, 0.015f, true, 0.62f),
            WispSpec(floatArrayOf(0.54f, -0.12f, -0.16f), floatArrayOf(0.80f, -0.72f, -0.24f), floatArrayOf(0.86f, -1.38f, -0.32f), 0.086f, 0.018f, 0.014f, false, 0.93f),
            WispSpec(floatArrayOf(0.40f, -0.10f, -0.38f), floatArrayOf(0.70f, -0.76f, -0.44f), floatArrayOf(0.82f, -1.46f, -0.46f), 0.088f, 0.018f, 0.014f, false, 0.48f),
            WispSpec(floatArrayOf(0.24f, -0.06f, -0.50f), floatArrayOf(0.52f, -0.76f, -0.54f), floatArrayOf(0.68f, -1.44f, -0.54f), 0.100f, 0.020f, 0.013f, true, 0.17f),
            // Back-mid depth wave clusters (right)
            WispSpec(floatArrayOf(0.46f, 0.54f, -0.18f), floatArrayOf(0.84f, -0.14f, -0.22f), floatArrayOf(0.84f, -1.06f, -0.28f), 0.104f, 0.026f, 0.016f, true, 0.49f),
            WispSpec(floatArrayOf(0.36f, 0.36f, -0.34f), floatArrayOf(0.74f, -0.36f, -0.38f), floatArrayOf(0.80f, -1.18f, -0.44f), 0.106f, 0.024f, 0.015f, true, 0.85f),
            WispSpec(floatArrayOf(0.20f, 0.24f, -0.48f), floatArrayOf(0.54f, -0.48f, -0.52f), floatArrayOf(0.64f, -1.26f, -0.54f), 0.102f, 0.022f, 0.014f, true, 0.36f),

            // --- Tier 5 (16): Airy Crown, Outer-Silhouette & Collarbone Softening Flyaway Wisps ---
            WispSpec(floatArrayOf(0.16f, 1.08f, 0.15f), floatArrayOf(-0.28f, 1.04f, 0.42f), floatArrayOf(-0.66f, 0.56f, 0.44f), 0.056f, 0.013f, 0.012f, false, 0.26f),
            WispSpec(floatArrayOf(0.22f, 1.07f, 0.06f), floatArrayOf(0.58f, 0.88f, 0.28f), floatArrayOf(0.80f, 0.34f, 0.22f), 0.056f, 0.013f, 0.012f, false, 0.41f),
            WispSpec(floatArrayOf(-0.06f, 1.09f, -0.06f), floatArrayOf(-0.56f, 0.88f, 0.16f), floatArrayOf(-0.80f, 0.24f, 0.12f), 0.054f, 0.013f, 0.012f, false, 0.68f),
            WispSpec(floatArrayOf(0.08f, 1.10f, -0.10f), floatArrayOf(0.48f, 0.96f, 0.04f), floatArrayOf(0.78f, 0.38f, -0.04f), 0.054f, 0.013f, 0.012f, false, 0.86f),
            WispSpec(floatArrayOf(-0.48f, 0.64f, 0.18f), floatArrayOf(-0.80f, -0.04f, 0.14f), floatArrayOf(-0.78f, -0.92f, 0.02f), 0.052f, 0.012f, 0.014f, false, 0.12f),
            WispSpec(floatArrayOf(0.48f, 0.64f, 0.18f), floatArrayOf(0.80f, -0.04f, 0.14f), floatArrayOf(0.78f, -0.92f, 0.02f), 0.052f, 0.012f, 0.014f, false, 0.59f),
            WispSpec(floatArrayOf(-0.54f, 0.14f, -0.10f), floatArrayOf(-0.84f, -0.48f, -0.18f), floatArrayOf(-0.88f, -1.22f, -0.26f), 0.054f, 0.012f, 0.015f, false, 0.34f),
            WispSpec(floatArrayOf(0.54f, 0.14f, -0.10f), floatArrayOf(0.84f, -0.48f, -0.18f), floatArrayOf(0.88f, -1.22f, -0.26f), 0.054f, 0.012f, 0.015f, false, 0.77f),
            WispSpec(floatArrayOf(-0.44f, 0.42f, 0.24f), floatArrayOf(-0.70f, -0.32f, 0.20f), floatArrayOf(-0.56f, -1.06f, 0.14f), 0.046f, 0.011f, 0.016f, false, 0.45f),
            WispSpec(floatArrayOf(0.44f, 0.42f, 0.24f), floatArrayOf(0.70f, -0.32f, 0.20f), floatArrayOf(0.56f, -1.06f, 0.14f), 0.046f, 0.011f, 0.016f, false, 0.90f),
            WispSpec(floatArrayOf(-0.18f, 0.96f, 0.34f), floatArrayOf(-0.50f, 0.66f, 0.48f), floatArrayOf(-0.72f, 0.04f, 0.36f), 0.050f, 0.012f, 0.013f, false, 0.33f),
            WispSpec(floatArrayOf(0.26f, 0.94f, 0.32f), floatArrayOf(0.56f, 0.62f, 0.44f), floatArrayOf(0.73f, 0.00f, 0.34f), 0.050f, 0.012f, 0.013f, false, 0.71f),
            // Delicate silhouette-breaking cheek & upper-crown stray wisps
            WispSpec(floatArrayOf(0.08f, 1.12f, 0.10f), floatArrayOf(-0.34f, 1.06f, 0.32f), floatArrayOf(-0.76f, 0.42f, 0.28f), 0.042f, 0.011f, 0.015f, false, 0.18f),
            WispSpec(floatArrayOf(0.20f, 1.11f, 0.08f), floatArrayOf(0.52f, 1.00f, 0.28f), floatArrayOf(0.84f, 0.32f, 0.20f), 0.042f, 0.011f, 0.015f, false, 0.64f),
            WispSpec(floatArrayOf(-0.42f, 0.28f, 0.30f), floatArrayOf(-0.74f, -0.26f, 0.28f), floatArrayOf(-0.52f, -0.84f, 0.26f), 0.042f, 0.010f, 0.016f, false, 0.51f),
            WispSpec(floatArrayOf(0.42f, 0.28f, 0.30f), floatArrayOf(0.74f, -0.26f, 0.28f), floatArrayOf(0.52f, -0.84f, 0.26f), 0.042f, 0.010f, 0.016f, false, 0.87f)
        )

        val wispCols = 7
        val wispRows = 16
        val vertsPerWisp = wispCols * wispRows
        val trisPerWisp = (wispCols - 1) * (wispRows - 1) * 6

        val mesh = DynamicGlMesh(wisps.size * vertsPerWisp, wisps.size * trisPerWisp)
        val indices = ShortArray(wisps.size * trisPerWisp)
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        var idxOut = 0

        for ((wispIdx, wisp) in wisps.withIndex()) {
            val baseVert = wispIdx * vertsPerWisp
            for (r in 0 until wispRows - 1) {
                for (c in 0 until wispCols - 1) {
                    val i0 = (baseVert + r * wispCols + c).toShort()
                    val i1 = (baseVert + r * wispCols + c + 1).toShort()
                    val i2 = (baseVert + (r + 1) * wispCols + c).toShort()
                    val i3 = (baseVert + (r + 1) * wispCols + c + 1).toShort()
                    // B = T x O => d/dc(B) x d/dr(T) = B x T = +O (OUTWARD CCW!)
                    indices[idxOut++] = i0; indices[idxOut++] = i1; indices[idxOut++] = i2
                    indices[idxOut++] = i1; indices[idxOut++] = i3; indices[idxOut++] = i2
                }
            }

            val wavePhase = wisp.seed * 6.2831853f + wispIdx * 0.73f
            val encodedSeed = (if (wisp.isVolumetricLock) 1.0f else 0.0f) + wisp.seed.coerceIn(0.02f, 0.96f)

            for (r in 0 until wispRows) {
                val t = r.toFloat() / (wispRows - 1)
                val omt = 1f - t
                val cx = omt * omt * wisp.p0[0] + 2f * omt * t * wisp.p1[0] + t * t * wisp.p2[0]
                val cy = omt * omt * wisp.p0[1] + 2f * omt * t * wisp.p1[1] + t * t * wisp.p2[1]
                val cz = omt * omt * wisp.p0[2] + 2f * omt * t * wisp.p1[2] + t * t * wisp.p2[2]

                var tx = 2f * omt * (wisp.p1[0] - wisp.p0[0]) + 2f * t * (wisp.p2[0] - wisp.p1[0])
                var ty = 2f * omt * (wisp.p1[1] - wisp.p0[1]) + 2f * t * (wisp.p2[1] - wisp.p1[1])
                var tz = 2f * omt * (wisp.p1[2] - wisp.p0[2]) + 2f * t * (wisp.p2[2] - wisp.p1[2])
                val tLen = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-5f)
                tx /= tLen; ty /= tLen; tz /= tLen

                val drapeW = smoothStep(-0.15f, -0.85f, cy)
                var ox = cx * (1f - 0.45f * drapeW)
                var oy = (cy - 0.10f) * (1f - drapeW) + 0.08f * drapeW
                var oz = cz * (1f - drapeW) + 0.92f * drapeW
                val oDotT = ox * tx + oy * ty + oz * tz
                ox -= tx * oDotT; oy -= ty * oDotT; oz -= tz * oDotT
                val oLen = sqrt(ox * ox + oy * oy + oz * oz).coerceAtLeast(1e-5f)
                ox /= oLen; oy /= oLen; oz /= oLen

                val bx = ty * oz - tz * oy
                val by = tz * ox - tx * oz
                val bz = tx * oy - ty * ox

                // Organic multi-harmonic S-wave drape along each lock (softer & cleaner in v83!)
                val sWaveEnv = sin(t * PI.toFloat())
                val effWaveAmp = if (v83CleanFraming) wisp.waveAmp * 0.58f else wisp.waveAmp
                val sWaveOffset = effWaveAmp * (sin(t * 5.0f + wavePhase) + 0.30f * cos(t * 8.4f - wavePhase * 0.7f)) * sWaveEnv
                val sWaveLoft = effWaveAmp * 0.42f * cos(t * 4.2f + wavePhase * 1.3f) * sWaveEnv

                // Sculpted silhouette taper: grounded root, lush 3D mid-shaft volume, feathery tapered tips
                val rootEnv = (if (wisp.isVolumetricLock) 0.68f else 0.56f) +
                    (if (wisp.isVolumetricLock) 0.32f else 0.44f) * smoothStep(0.0f, 0.18f, t)
                val tipEnv = 1f - (if (wisp.isVolumetricLock) 0.66f else 0.80f) * smoothStep(0.62f, 1.0f, t)
                val curW = wisp.halfW * rootEnv * (0.88f + 0.18f * sWaveEnv) * tipEnv
                val curLoft = wisp.archLoft * (0.20f + 0.80f * sWaveEnv)

                for (c in 0 until wispCols) {
                    val u01 = c.toFloat() / (wispCols - 1)
                    val u = u01 * 2f - 1f
                    val arch = cos(u * (PI.toFloat() * 0.5f))

                    val bPos = u * curW + sWaveOffset
                    val oPos = arch * curLoft + sWaveLoft
                    val lx = cx + bx * bPos + ox * oPos
                    val ly = cy + by * bPos + oy * oPos
                    val lz = cz + bz * bPos + oz * oPos

                    // Rounded tubular 3D normals across card width so each hair lock catches volumetric light!
                    val lnx = ox * (0.78f * arch + 0.22f) + bx * (u * 0.56f)
                    val lny = oy * (0.78f * arch + 0.22f) + by * (u * 0.56f)
                    val lnz = oz * (0.78f * arch + 0.22f) + bz * (u * 0.56f)

                    val wPt = headLocalToWorld(lx, ly, lz)
                    val minWispZ = BlossomBodyBuilder.mattressSurfaceZ(wPt[1]) + 0.036f
                    if (wPt[2] < minWispZ) wPt[2] = minWispZ
                    val wN = headNormalToWorld(lnx, lny, lnz)

                    val idx = (baseVert + r * wispCols + c) * stride
                    data[idx] = wPt[0]; data[idx + 1] = wPt[1]; data[idx + 2] = wPt[2]
                    data[idx + 3] = wN[0]; data[idx + 4] = wN[1]; data[idx + 5] = wN[2]
                    data[idx + 6] = t
                    data[idx + 7] = u01
                    data[idx + 8] = ((if (wisp.isVolumetricLock) 0.66f else 0.76f) + 0.30f * arch - 0.07f * (1f - t)).coerceIn(0.54f, 1f)
                    data[idx + 9] = encodedSeed
                }
            }
        }

        mesh.setIndices(indices)
        mesh.commitVertices()
        return mesh
    }

    // -------------------------------------------------------------------------
    // 5C. V27.0 BETA REALISM: 3D CURVED UPPER & LOWER EYELASH FANS
    //     Anchored flush onto the sculpted upper & lower eyelid margins of
    //     blossomHeadMesh; animated cleanly across blink & gaze-tracking states.
    // -------------------------------------------------------------------------
    private const val LASH_COLS = 28
    private const val LASH_ROWS = 6
    private const val LASH_UPPER_U_MIN = -0.82f
    private const val LASH_UPPER_U_MAX = 0.94f
    private const val LASH_LOWER_U_MIN = -0.68f
    private const val LASH_LOWER_U_MAX = 0.82f

    internal const val V83_EYE_HALF_W = 0.126f

    // Shared v73.0 almond-tapered eyelid & feminine eyebrow curves (100% locked across head, blink rig & 3D lashes!)
    private fun eyeAlmondSpan(eyeU: Float): Float {
        val u = eyeU.coerceIn(-1f, 1f)
        val span = (1f - u * u).coerceAtLeast(0f)
        return sqrt(span) * (0.58f + 0.42f * span)
    }

    internal fun evaluateUpperLidY(
        eyeU: Float,
        betaV5PortraitFace: Boolean = false,
        betaV82EyelidEyeIntegration: Boolean = false,
        betaV83AnatomicalFaceSculpt: Boolean = false
    ): Float {
        if (betaV5PortraitFace) {
            return BlossomPortraitHeadV5Builder.evaluateUpperLidY(eyeU)
        }
        val u = eyeU.coerceIn(-1f, 1f)
        if (betaV83AnatomicalFaceSculpt) {
            val canthalTilt = 0.0075f * u
            val archH = 0.0575f + 0.0060f * u
            return 0.036f + canthalTilt + archH * eyeAlmondSpan(u)
        }
        val canthalTilt = (if (betaV82EyelidEyeIntegration) 0.0115f else 0.0065f) * u
        val archH = if (betaV82EyelidEyeIntegration) (0.052f + 0.007f * u) else (0.054f + 0.008f * u)
        return 0.036f + canthalTilt + archH * eyeAlmondSpan(u)
    }

    internal fun evaluateLowerLidY(
        eyeU: Float,
        betaV5PortraitFace: Boolean = false,
        betaV82EyelidEyeIntegration: Boolean = false,
        betaV83AnatomicalFaceSculpt: Boolean = false
    ): Float {
        if (betaV5PortraitFace) {
            return BlossomPortraitHeadV5Builder.evaluateLowerLidY(eyeU)
        }
        val u = eyeU.coerceIn(-1f, 1f)
        if (betaV83AnatomicalFaceSculpt) {
            val canthalTilt = 0.0075f * u
            val lowerDip = 0.0295f - 0.0040f * u
            return 0.036f + canthalTilt - lowerDip * eyeAlmondSpan(u)
        }
        val canthalTilt = (if (betaV82EyelidEyeIntegration) 0.0115f else 0.0065f) * u
        val lowerDip = if (betaV82EyelidEyeIntegration) (0.030f - 0.004f * u) else (0.035f - 0.005f * u)
        return 0.036f + canthalTilt - lowerDip * eyeAlmondSpan(u)
    }

    private fun evaluateBrowArchY(
        ax: Float,
        betaV5PortraitFace: Boolean = false,
        betaV83AnatomicalFaceSculpt: Boolean = false
    ): Float =
        if (betaV5PortraitFace) {
            BlossomPortraitHeadV5Builder.evaluateBrowArchY(ax)
        } else if (betaV83AnatomicalFaceSculpt) {
            0.158f + 0.030f * exp(-((ax - 0.305f) / 0.104f).let { it * it }) - 0.034f * smoothStep(0.335f, 0.465f, ax)
        } else {
            0.156f + 0.032f * exp(-((ax - 0.325f) / 0.105f).let { it * it }) - 0.044f * smoothStep(0.340f, 0.478f, ax)
        }

    // Beta Heads picker "Original v84": lash lengths and lid cut curves as at commit 1d9e4d2
    internal fun v84UpperLashLength(edgeEnv: Float, outerFlare: Float, original: Boolean): Float =
        if (original) 0.0095f + 0.0225f * edgeEnv * outerFlare else 0.0180f + 0.0440f * edgeEnv * outerFlare

    internal fun v84LowerLashLength(edgeEnv: Float, uRise: Float, original: Boolean): Float =
        if (original) 0.0018f + 0.0032f * edgeEnv * (0.76f + 0.24f * uRise) else 0.0040f + 0.0110f * edgeEnv * (0.76f + 0.24f * uRise)

    private fun v84UpperCutY(u: Float, original: Boolean, refinedBaseline: Boolean = false): Float =
        if (original) BlossomCraniofacialV84OriginalBuilder.evaluateV84UpperCutY(u) else BlossomCraniofacialV84Builder.evaluateV84UpperCutY(u, refinedBaseline)

    private fun v84LowerCutY(u: Float, original: Boolean, refinedBaseline: Boolean = false): Float =
        if (original) BlossomCraniofacialV84OriginalBuilder.evaluateV84LowerCutY(u) else BlossomCraniofacialV84Builder.evaluateV84LowerCutY(u, refinedBaseline)

    private fun evaluateLashPointLocal(
        side: Float,
        isUpper: Boolean,
        eyeU: Float,
        t: Float,
        rootLz: Float,
        closedPose: Boolean,
        betaV4EyesAndEyelids: Boolean = false,
        betaV5PortraitFace: Boolean = false,
        betaV82EyelidEyeIntegration: Boolean = false,
        betaV83AnatomicalFaceSculpt: Boolean = false,
        betaV84CraniofacialSdf: Boolean = false,
        v84Original: Boolean = false,
        v84RefinedBaseline: Boolean = false
    ): FloatArray {
        val useV4Eyes = betaV4EyesAndEyelids || betaV5PortraitFace
        val v84Lash = betaV84CraniofacialSdf && !useV4Eyes
        val v83Lash = (betaV83AnatomicalFaceSculpt || betaV84CraniofacialSdf) && !useV4Eyes
        val eyeCenterXAbs = if (betaV5PortraitFace) {
            BlossomPortraitHeadV5Builder.V5_EYE_CENTER_X
        } else if (v84Lash) {
            BlossomCraniofacialV84Builder.EYE_CENTER_X
        } else 0.256f
        val eyeCenterX = side * eyeCenterXAbs
        val eyeCenterY = if (betaV5PortraitFace) {
            BlossomPortraitHeadV5Builder.V5_EYE_CENTER_Y
        } else if (v84Lash) {
            BlossomCraniofacialV84Builder.EYE_CENTER_Y
        } else 0.038f
        val eyeCenterZ = if (betaV5PortraitFace) {
            BlossomPortraitHeadV5Builder.V5_EYE_CENTER_Z
        } else if (useV4Eyes) {
            BlossomFaceHairV4Builder.V4_EYE_CENTER_Z
        } else if (v84Lash) {
            BlossomCraniofacialV84Builder.EYE_CENTER_Z
        } else 0.528f
        val eyeWrapR = if (betaV5PortraitFace) {
            BlossomPortraitHeadV5Builder.V5_EYE_WRAP_R
        } else if (useV4Eyes) {
            BlossomFaceHairV4Builder.V4_EYE_WRAP_R
        } else if (v84Lash) {
            BlossomCraniofacialV84Builder.EYE_RADIUS + 0.0168f
        } else (0.136f + (if (v83Lash) 0.0150f else if (betaV82EyelidEyeIntegration) 0.017f else 0.024f))

        val clampedU = if (v84Lash) eyeU.coerceIn(-0.92f, 0.92f) else eyeU.coerceIn(-0.98f, 0.98f)
        val upperLidY = if (v84Lash) {
            v84UpperCutY(clampedU, v84Original, v84RefinedBaseline)
        } else {
            evaluateUpperLidY(clampedU, betaV5PortraitFace = betaV5PortraitFace, betaV82EyelidEyeIntegration = betaV82EyelidEyeIntegration, betaV83AnatomicalFaceSculpt = v83Lash)
        }
        val lowerLidY = if (v84Lash) {
            v84LowerCutY(clampedU, v84Original, v84RefinedBaseline)
        } else {
            evaluateLowerLidY(clampedU, betaV5PortraitFace = betaV5PortraitFace, betaV82EyelidEyeIntegration = betaV82EyelidEyeIntegration, betaV83AnatomicalFaceSculpt = v83Lash)
        }
        val seamY = lowerLidY + 0.0018f

        val eyeHalfW = if (betaV5PortraitFace) {
            BlossomPortraitHeadV5Builder.V5_EYE_HALF_W
        } else if (v84Lash) {
            BlossomCraniofacialV84Builder.EYE_HALF_W
        } else if (v83Lash) V83_EYE_HALF_W else 0.126f
        val baseLx = side * (eyeCenterXAbs + clampedU * eyeHalfW)
        val baseLy = if (isUpper) {
            if (closedPose) seamY + 0.001f else upperLidY + (if (v84Lash) 0.0004f else if (v83Lash) 0.0010f else if (useV4Eyes) 0.0018f else 0.0028f)
        } else {
            lowerLidY - (if (v84Lash) 0.0006f else if (v83Lash) 0.0010f else if (useV4Eyes) 0.0016f else 0.0024f)
        }

        // Ensure root stays flush with the eyelid rim and safely outside the cornea sphere when closed
        var baseLz = rootLz
        if (closedPose) {
            val dxE = baseLx - eyeCenterX
            val dyE = baseLy - eyeCenterY
            val rad2 = dxE * dxE + dyE * dyE
            val wrapR = eyeWrapR + if (v84Lash) (if (isUpper) 0.0012f else 0.0006f) else (if (isUpper) 0.0025f else 0.0012f)
            if (rad2 < wrapR * wrapR) {
                val sphZ = eyeCenterZ + sqrt(wrapR * wrapR - rad2)
                baseLz = if (betaV5PortraitFace || v83Lash) sphZ else max(baseLz, sphZ)
            }
        }

        // Delicate, softly feathered feminine lashes framing upper almond curve (zero stiff spikes from below!)
        val edgeEnv = if (v84Lash) {
            smoothStep(-0.90f, -0.26f, clampedU) * (1f - smoothStep(0.70f, 0.92f, clampedU))
        } else {
            smoothStep(-0.88f, -0.30f, clampedU) * (1f - smoothStep(0.78f, 0.98f, clampedU))
        }
        val outerFlare = 0.72f + (if (betaV5PortraitFace) 0.54f else if (v84Lash) 0.34f else if (v83Lash) 0.44f else 0.40f) * smoothStep(-0.20f, 0.64f, clampedU)
        val lashLen = if (isUpper) {
            if (betaV5PortraitFace) {
                0.0145f + 0.044f * edgeEnv * outerFlare
            } else if (v84Lash) {
                // Adult upper lashes: ~5 mm medially rising to ~9-10 mm at the outer third
                v84UpperLashLength(edgeEnv, outerFlare, v84Original)
            } else if (v83Lash) {
                0.0135f + 0.032f * edgeEnv * outerFlare
            } else {
                0.0125f + 0.034f * edgeEnv * outerFlare
            }
        } else {
            if (betaV5PortraitFace) {
                0.0038f + 0.0072f * edgeEnv * (0.76f + 0.24f * smoothStep(-0.15f, 0.50f, clampedU))
            } else if (v84Lash) {
                v84LowerLashLength(edgeEnv, smoothStep(-0.15f, 0.50f, clampedU), v84Original)
            } else if (v83Lash) {
                0.0022f + 0.0038f * edgeEnv * (0.76f + 0.24f * smoothStep(-0.15f, 0.50f, clampedU))
            } else {
                0.0028f + 0.0052f * edgeEnv * (0.76f + 0.24f * smoothStep(-0.15f, 0.50f, clampedU))
            }
        }

        // Graceful forward-sweeping curl (natural side-profile arc, never sticking straight up from below!)
        val splayX = side * ((if (v83Lash) 0.22f else 0.14f) + (if (v83Lash) 0.34f else 0.28f) * clampedU) * lashLen * t * (0.65f + 0.35f * t)
        val curlY: Float
        val projZ: Float
        if (isUpper) {
            if (!closedPose) {
                projZ = lashLen * (if (v84Lash && v84Original) (0.92f * t - 0.10f * t * t) else if (v84Lash) (0.86f * t - 0.16f * t * t) else if (v83Lash) (0.90f * t - 0.12f * t * t) else if (betaV82EyelidEyeIntegration) (0.76f * t - 0.18f * t * t) else (0.88f * t - 0.16f * t * t))
                curlY = lashLen * (if (v84Lash && v84Original) (0.04f * t + 0.22f * t * t) else if (v84Lash) (0.08f * t + 0.46f * t * t) else if (v83Lash) (0.10f * t + 0.28f * t * t) else if (betaV82EyelidEyeIntegration) (0.30f * t + 0.66f * t * t) else (0.22f * t + 0.62f * t * t))
            } else {
                projZ = lashLen * (0.90f * t - 0.10f * t * t)
                curlY = -lashLen * (0.26f * t + 0.30f * t * t)
            }
        } else {
            projZ = lashLen * (0.84f * t - 0.10f * t * t)
            // Keep the roots at the waterline and fan the lower tips below it.
            curlY = if (v84Lash && !v84Original && !v84RefinedBaseline) {
                -lashLen * (0.57f * t + 0.37f * t * t)
            } else {
                -lashLen * (0.32f * t + 0.18f * t * t)
            }
        }

        return floatArrayOf(baseLx + splayX, baseLy + curlY, baseLz + projZ)
    }

    fun buildBlossomEyelashesMesh(
        headMesh: DynamicGlMesh,
        betaV4EyesAndEyelids: Boolean = false,
        betaV5PortraitFace: Boolean = false,
        betaV82EyelidEyeIntegration: Boolean = false,
        betaV83AnatomicalFaceSculpt: Boolean = false,
        betaV84CraniofacialSdf: Boolean = false,
        v84Original: Boolean = false,
        v84RefinedBaseline: Boolean = false
    ): DynamicGlMesh {
        val useV4Eyes = betaV4EyesAndEyelids || betaV5PortraitFace
        val v84Lash = betaV84CraniofacialSdf && !useV4Eyes
        val v83Lash = (betaV83AnatomicalFaceSculpt || betaV84CraniofacialSdf) && !useV4Eyes
        val vertsPerStrip = LASH_COLS * LASH_ROWS
        val trisPerStrip = (LASH_COLS - 1) * (LASH_ROWS - 1) * 6
        val stripCount = 4
        val mesh = DynamicGlMesh(stripCount * vertsPerStrip, stripCount * trisPerStrip)
        val indices = ShortArray(stripCount * trisPerStrip)
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        // Collect anterior head-local eye-area vertices once so each lash root anchors flush on the outer eyelid margin
        val headData = headMesh.vertexData
        val headLocalPts = ArrayList<FloatArray>(640)
        if (!useV4Eyes) {
            for (i in 0 until headMesh.vertexCount) {
                val s = i * stride
                val lp = if (v84Lash) {
                    v84HeadWorldToLocal(headData[s], headData[s + 1], headData[s + 2])
                } else {
                    headWorldToLocal(headData[s], headData[s + 1], headData[s + 2])
                }
                if (lp[2] > 0.48f && abs(lp[0]) in 0.08f..0.46f && lp[1] in -0.10f..0.22f) {
                    headLocalPts.add(lp)
                }
            }
        }

        fun sampleLidSurfaceZ(lx: Float, ly: Float, side: Float, isUpper: Boolean): Float {
            if (betaV5PortraitFace) {
                val dxE = lx - side * BlossomPortraitHeadV5Builder.V5_EYE_CENTER_X
                val dyE = ly - BlossomPortraitHeadV5Builder.V5_EYE_CENTER_Y
                val rimR = BlossomPortraitHeadV5Builder.V5_EYE_WRAP_R
                val rad2 = (dxE * dxE + dyE * dyE).coerceAtMost(rimR * rimR - 0.0004f)
                val sphZ = BlossomPortraitHeadV5Builder.V5_EYE_CENTER_Z + sqrt((rimR * rimR - rad2).coerceAtLeast(0.0004f))
                return sphZ + (if (isUpper) 0.0018f else 0.0010f)
            }
            if (useV4Eyes) {
                // Exact parametric lock onto the sculpted eyelid rim crest (ZERO float, ZERO clipping!)
                val dxE = lx - side * BlossomFaceHairV4Builder.V4_EYE_CENTER_X
                val dyE = ly - BlossomFaceHairV4Builder.V4_EYE_CENTER_Y
                val rimR = BlossomFaceHairV4Builder.V4_EYE_RADIUS + 0.026f
                val rad2 = (dxE * dxE + dyE * dyE).coerceAtMost(rimR * rimR - 0.0004f)
                val sphZ = BlossomFaceHairV4Builder.V4_EYE_CENTER_Z + sqrt((rimR * rimR - rad2).coerceAtLeast(0.0004f))
                return sphZ + (if (isUpper) 0.0032f else 0.0014f)
            }
            if (v84Lash) {
                // Exact lock onto v84 rolled tarsal margin crest (flush with zero floating gap or outer tail!)
                val dxE = lx - side * BlossomCraniofacialV84Builder.EYE_CENTER_X
                val dyE = ly - BlossomCraniofacialV84Builder.EYE_CENTER_Y
                val rimR = BlossomCraniofacialV84Builder.EYE_RADIUS + 0.0154f
                val rad2 = (dxE * dxE + dyE * dyE).coerceAtMost(rimR * rimR - 0.0004f)
                val sphZ = BlossomCraniofacialV84Builder.EYE_CENTER_Z + sqrt((rimR * rimR - rad2).coerceAtLeast(0.0004f))
                return sphZ + (if (isUpper) 0.0005f else 0.0002f)
            }
            if (v83Lash) {
                // Exact parametric lock onto the sculpted v83 eyelid rim crest (ZERO gap, ZERO head-vertex jitter!)
                val dxE = lx - side * 0.256f
                val dyE = ly - 0.038f
                val rimR = BlossomFaceHairV4Builder.CLASSIC_EYE_RADIUS + 0.0172f
                val rad2 = (dxE * dxE + dyE * dyE).coerceAtMost(rimR * rimR - 0.0004f)
                val sphZ = BlossomFaceHairV4Builder.CLASSIC_EYE_CENTER_Z + sqrt((rimR * rimR - rad2).coerceAtLeast(0.0004f))
                return sphZ + (if (isUpper) 0.0018f else 0.0005f)
            }
            // Sample strictly along the outer tarsal margin (ignoring recessed eye-aperture vertices that cause clipping!)
            val queryLy = if (isUpper) ly + 0.0055f else ly - 0.0045f
            val dxE = lx - side * 0.256f
            val dyE = ly - 0.038f
            val minWrapR = 0.136f + 0.015f
            val rad2 = dxE * dxE + dyE * dyE
            val floorZ = if (rad2 < minWrapR * minWrapR) {
                0.528f + sqrt(minWrapR * minWrapR - rad2)
            } else {
                0.55f
            }
            var bestZ = floorZ
            var bestD2 = Float.MAX_VALUE
            var sumW = 0f
            var sumZ = 0f
            for (k in headLocalPts.indices) {
                val p = headLocalPts[k]
                // Reject recessed aperture vertices so lashes never dip inward or clip through the lid rim
                if (p[2] < floorZ - 0.014f) continue
                val dx = p[0] - lx
                val dy = p[1] - queryLy
                val d2 = dx * dx + dy * dy
                if (d2 < bestD2) {
                    bestD2 = d2
                    bestZ = p[2]
                }
                if (d2 < 0.0016f) {
                    val w = 1f / (d2 + 0.00005f)
                    sumW += w
                    sumZ += p[2] * w
                }
            }
            val sampled = if (sumW > 0f) sumZ / sumW else bestZ
            return max(sampled - 0.0008f, floorZ)
        }

        data class LashStripCfg(val side: Float, val isUpper: Boolean)
        val strips = listOf(
            LashStripCfg(side = -1f, isUpper = true),
            LashStripCfg(side = 1f, isUpper = true),
            LashStripCfg(side = -1f, isUpper = false),
            LashStripCfg(side = 1f, isUpper = false)
        )

        var idxOut = 0
        for ((stripIdx, cfg) in strips.withIndex()) {
            val baseVert = stripIdx * vertsPerStrip
            val uMin = if (v84Lash) (if (cfg.isUpper) -0.88f else -0.82f) else (if (cfg.isUpper) LASH_UPPER_U_MIN else LASH_LOWER_U_MIN)
            val uMax = if (v84Lash) (if (cfg.isUpper) 0.88f else 0.82f) else (if (cfg.isUpper) LASH_UPPER_U_MAX else LASH_LOWER_U_MAX)
            val localGrid = Array(LASH_ROWS) { Array(LASH_COLS) { FloatArray(3) } }

            val rawRootZ = FloatArray(LASH_COLS)
            val eyeUArr = FloatArray(LASH_COLS)
            for (c in 0 until LASH_COLS) {
                val u01 = c.toFloat() / (LASH_COLS - 1)
                val eyeU = uMin + (uMax - uMin) * u01
                eyeUArr[c] = eyeU
                val lidY = if (cfg.isUpper) {
                    if (v84Lash) v84UpperCutY(eyeU, v84Original, v84RefinedBaseline) + 0.0012f
                    else evaluateUpperLidY(eyeU, betaV5PortraitFace = betaV5PortraitFace, betaV82EyelidEyeIntegration = betaV82EyelidEyeIntegration, betaV83AnatomicalFaceSculpt = v83Lash) + 0.0020f
                } else {
                    if (v84Lash) v84LowerCutY(eyeU, v84Original, v84RefinedBaseline) - 0.0010f
                    else evaluateLowerLidY(eyeU, betaV5PortraitFace = betaV5PortraitFace, betaV82EyelidEyeIntegration = betaV82EyelidEyeIntegration, betaV83AnatomicalFaceSculpt = v83Lash) - 0.0018f
                }
                val eyeCxAbs = if (betaV5PortraitFace) {
                    BlossomPortraitHeadV5Builder.V5_EYE_CENTER_X
                } else if (v84Lash) {
                    BlossomCraniofacialV84Builder.EYE_CENTER_X
                } else 0.256f
                val eyeHalfW = if (betaV5PortraitFace) {
                    BlossomPortraitHeadV5Builder.V5_EYE_HALF_W
                } else if (v84Lash) {
                    BlossomCraniofacialV84Builder.EYE_HALF_W
                } else if (v83Lash) V83_EYE_HALF_W else 0.126f
                val rootLx = cfg.side * (eyeCxAbs + eyeU * eyeHalfW)
                rawRootZ[c] = sampleLidSurfaceZ(rootLx, lidY, cfg.side, cfg.isUpper)
            }
            // Two-pass smoothing along the eyelid curve eliminates any polygonal Z step or clipping artifact
            val smoothRootZ = rawRootZ.copyOf()
            repeat(2) {
                val prev = smoothRootZ.copyOf()
                for (c in 1 until LASH_COLS - 1) {
                    smoothRootZ[c] = 0.25f * prev[c - 1] + 0.50f * prev[c] + 0.25f * prev[c + 1]
                }
            }

            for (c in 0 until LASH_COLS) {
                val eyeU = eyeUArr[c]
                val rootLz = smoothRootZ[c]
                for (r in 0 until LASH_ROWS) {
                    val t = r.toFloat() / (LASH_ROWS - 1)
                    val pt = evaluateLashPointLocal(
                        side = cfg.side,
                        isUpper = cfg.isUpper,
                        eyeU = eyeU,
                        t = t,
                        rootLz = rootLz,
                        closedPose = false,
                        betaV4EyesAndEyelids = betaV4EyesAndEyelids,
                        betaV5PortraitFace = betaV5PortraitFace,
                        betaV82EyelidEyeIntegration = betaV82EyelidEyeIntegration,
                        betaV83AnatomicalFaceSculpt = v83Lash,
                        betaV84CraniofacialSdf = v84Lash,
                        v84Original = v84Original,
                        v84RefinedBaseline = v84RefinedBaseline
                    )
                    localGrid[r][c] = pt
                }
            }

            // Determine consistent CCW winding so geometric face normals strictly align with outward anterior normals (+Z)
            val p00 = localGrid[0][LASH_COLS / 2]
            val p10 = localGrid[0][LASH_COLS / 2 + 1]
            val p01 = localGrid[1][LASH_COLS / 2]
            val eCx = p10[0] - p00[0]; val eCy = p10[1] - p00[1]; val eCz = p10[2] - p00[2]
            val eRx = p01[0] - p00[0]; val eRy = p01[1] - p00[1]; val eRz = p01[2] - p00[2]
            val crossX = eCy * eRz - eCz * eRy
            val crossY = eCz * eRx - eCx * eRz
            val crossZ = eCx * eRy - eCy * eRx
            val desiredOutY = if (cfg.isUpper) 0.55f else -0.55f
            val flipWinding = (crossZ * 0.85f + crossY * desiredOutY) < 0f

            for (r in 0 until LASH_ROWS - 1) {
                for (c in 0 until LASH_COLS - 1) {
                    val i0 = (baseVert + r * LASH_COLS + c).toShort()
                    val i1 = (baseVert + r * LASH_COLS + c + 1).toShort()
                    val i2 = (baseVert + (r + 1) * LASH_COLS + c).toShort()
                    val i3 = (baseVert + (r + 1) * LASH_COLS + c + 1).toShort()
                    if (!flipWinding) {
                        indices[idxOut++] = i0; indices[idxOut++] = i1; indices[idxOut++] = i2
                        indices[idxOut++] = i1; indices[idxOut++] = i3; indices[idxOut++] = i2
                    } else {
                        indices[idxOut++] = i0; indices[idxOut++] = i2; indices[idxOut++] = i1
                        indices[idxOut++] = i1; indices[idxOut++] = i2; indices[idxOut++] = i3
                    }
                }
            }

            for (r in 0 until LASH_ROWS) {
                val t = r.toFloat() / (LASH_ROWS - 1)
                val rPrev = (r - 1).coerceAtLeast(0)
                val rNext = (r + 1).coerceAtMost(LASH_ROWS - 1)
                for (c in 0 until LASH_COLS) {
                    val u01 = c.toFloat() / (LASH_COLS - 1)
                    val cPrev = (c - 1).coerceAtLeast(0)
                    val cNext = (c + 1).coerceAtMost(LASH_COLS - 1)

                    val pL = localGrid[r][cPrev]
                    val pR = localGrid[r][cNext]
                    val pD = localGrid[rPrev][c]
                    val pU = localGrid[rNext][c]
                    val dcx = pR[0] - pL[0]; val dcy = pR[1] - pL[1]; val dcz = pR[2] - pL[2]
                    val drx = pU[0] - pD[0]; val dry = pU[1] - pD[1]; val drz = pU[2] - pD[2]
                    var nx = dcy * drz - dcz * dry
                    var ny = dcz * drx - dcx * drz
                    var nz = dcx * dry - dcy * drx
                    if (flipWinding) {
                        nx = -nx; ny = -ny; nz = -nz
                    }
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                    nx /= nLen; ny /= nLen; nz /= nLen

                    val pt = localGrid[r][c]
                    val wPt = if (v84Lash) {
                        v84HeadLocalToWorld(pt[0], pt[1], pt[2])
                    } else {
                        headLocalToWorld(pt[0], pt[1], pt[2])
                    }
                    val wN = headNormalToWorld(nx, ny, nz)
                    val idx = (baseVert + r * LASH_COLS + c) * stride
                    data[idx] = wPt[0]; data[idx + 1] = wPt[1]; data[idx + 2] = wPt[2]
                    data[idx + 3] = wN[0]; data[idx + 4] = wN[1]; data[idx + 5] = wN[2]
                    data[idx + 6] = t
                    data[idx + 7] = u01
                    data[idx + 8] = (0.72f + 0.28f * t).coerceIn(0.65f, 1f)
                    data[idx + 9] = if (cfg.isUpper) 1.0f else 0.0f
                }
            }
        }

        mesh.setIndices(indices)
        mesh.commitVertices()
        return mesh
    }

    // -------------------------------------------------------------------------
    // 6. PERSISTENT HEAD TURN + SUBTLE DOWNWARD NOD + NATURAL EYELID BLINK RIG
    //    Disjoint from ArmSkinCache (ax >= 1.12) & LegSkinCache (y <= 0.44)!
    // -------------------------------------------------------------------------
    class HeadRigCache(
        val headRestPosNorm: FloatArray,
        val eyesRestPosNorm: FloatArray,
        val hairRestPosNorm: FloatArray,
        val neckBodyIndices: IntArray,
        val neckRestPosNorm: FloatArray,
        val neckWeights: FloatArray,
        val blinkVertIndices: IntArray,
        val blinkClosedPosNorm: FloatArray,
        val blinkVertIsRight: BooleanArray,
        val smileMorphIndices: IntArray,
        val smileMorphDeltaPosNorm: FloatArray,
        val browMorphIndices: IntArray,
        val browMorphDeltaPosNorm: FloatArray,
        val lipSoftMorphIndices: IntArray,
        val lipSoftMorphDeltaPosNorm: FloatArray,
        val upperLidLiftIndices: IntArray,
        val upperLidLiftIsRight: BooleanArray,
        val upperLidLiftDeltaPosNorm: FloatArray,
        val swallowJawIndices: IntArray,
        val swallowJawDeltaPosNorm: FloatArray,
        val nostrilMorphIndices: IntArray,
        val nostrilMorphDeltaPosNorm: FloatArray,
        val throatNeckLocalIndices: IntArray,
        val throatNeckY: FloatArray,
        val throatNeckWeights: FloatArray,
        val mouthOpenIndices: IntArray,
        val mouthOpenDeltaPosNorm: FloatArray,
        val mouthOpenBaseMat: FloatArray,
        val mouthOpenTargetMat: FloatArray,
        val hairWispsRestPosNorm: FloatArray = FloatArray(0),
        val lashRestPosNorm: FloatArray = FloatArray(0),
        val lashClosedPosNorm: FloatArray = FloatArray(0),
        val lashVertIsRight: BooleanArray = BooleanArray(0),
        val lashVertIsUpper: BooleanArray = BooleanArray(0),
        val useV4EyesAndEyelids: Boolean = false,
        val useV4MouthAndJaw: Boolean = false,
        val eyelidRimsRestPosNorm: FloatArray = FloatArray(0),
        val eyelidRimsClosedPosNorm: FloatArray = FloatArray(0),
        val eyelidRimsIsRight: BooleanArray = BooleanArray(0),
        val eyelidRimsIsUpper: BooleanArray = BooleanArray(0),
        val mouthInteriorRestPosNorm: FloatArray = FloatArray(0),
        val mouthInteriorOpenPosNorm: FloatArray = FloatArray(0),
        val useV5PortraitFace: Boolean = false,
        val useV84CraniofacialSdf: Boolean = false,
        val mouthOpenSlitDeltaPos: FloatArray = FloatArray(0),
        val headCervicalRotWeights: FloatArray = FloatArray(0),
        val blinkIsSocketRecessed: BooleanArray = BooleanArray(0),
        val blinkHorizWeights: FloatArray = FloatArray(0)
    ) {
        // Reusable scratch buffers (eliminates per-frame copyOf() heap allocations on blinks/gaze/turns)
        internal val headWorkScratch = FloatArray(headRestPosNorm.size)
        internal val neckWorkScratch = FloatArray(neckRestPosNorm.size)
        internal val eyesWorkScratch = FloatArray(eyesRestPosNorm.size)
        internal val lashWorkScratch = FloatArray(lashRestPosNorm.size)
        internal val eyelidRimsWorkScratch = FloatArray(eyelidRimsRestPosNorm.size)
        internal val mouthInteriorWorkScratch = FloatArray(mouthInteriorRestPosNorm.size)
        internal val tmp6 = FloatArray(6)
        internal val headSparseDirtyMask = BooleanArray(headRestPosNorm.size / 6)
        internal val headSparseDirtyList = IntArray(headRestPosNorm.size / 6)
        internal var lastHeadMorphMask: Int = 0
        internal val hairFlowLut = FloatArray(129 * 9)

        // Per-submesh dirty tracking so blinks/saccades/morphs skip untouched hair & 18k-vert body VBO commits
        internal var lastCallModifiedBody: Boolean = false
        internal var headDirty: Boolean = true
        internal var mouthMatDirty: Boolean = true
        internal var eyesDirty: Boolean = true
        internal var lashesDirty: Boolean = true
        internal var eyelidRimsDirty: Boolean = true
        internal var mouthInteriorDirty: Boolean = true
        internal var hairDirty: Boolean = true
        internal var neckDirty: Boolean = true

        internal var lastHeadTurn: Float = Float.NaN
        internal var lastHeadPitch: Float = Float.NaN
        internal var lastHeadRoll: Float = Float.NaN
        internal var lastHeadBlinkL: Float = Float.NaN
        internal var lastHeadBlinkR: Float = Float.NaN
        internal var lastHeadUpLift: Float = Float.NaN
        internal var lastHeadWarmth: Float = Float.NaN
        internal var lastHeadBrow: Float = Float.NaN
        internal var lastHeadLipSoft: Float = Float.NaN
        internal var lastHeadSwallowJaw: Float = Float.NaN
        internal var lastHeadNostril: Float = Float.NaN
        internal var lastHeadMouthOpen: Float = Float.NaN
        internal var lastMouthMatOpenW: Float = Float.NaN

        internal var lastEyesTurn: Float = Float.NaN
        internal var lastEyesPitch: Float = Float.NaN
        internal var lastEyesRoll: Float = Float.NaN
        internal var lastEyesGazeX: Float = Float.NaN
        internal var lastEyesGazeY: Float = Float.NaN

        internal var lastLashTurn: Float = Float.NaN
        internal var lastLashPitch: Float = Float.NaN
        internal var lastLashRoll: Float = Float.NaN
        internal var lastLashBlinkL: Float = Float.NaN
        internal var lastLashBlinkR: Float = Float.NaN
        internal var lastLashUpLift: Float = Float.NaN

        internal var lastRimTurn: Float = Float.NaN
        internal var lastRimPitch: Float = Float.NaN
        internal var lastRimRoll: Float = Float.NaN
        internal var lastRimBlinkL: Float = Float.NaN
        internal var lastRimBlinkR: Float = Float.NaN
        internal var lastRimUpLift: Float = Float.NaN

        internal var lastMouthIntTurn: Float = Float.NaN
        internal var lastMouthIntPitch: Float = Float.NaN
        internal var lastMouthIntRoll: Float = Float.NaN
        internal var lastMouthIntOpen: Float = Float.NaN

        internal var lastHairTurn: Float = Float.NaN
        internal var lastHairPitch: Float = Float.NaN
        internal var lastHairRoll: Float = Float.NaN
        internal var lastHairSwayX: Float = Float.NaN
        internal var lastHairSwayY: Float = Float.NaN

        internal var lastNeckTurn: Float = Float.NaN
        internal var lastNeckPitch: Float = Float.NaN
        internal var lastNeckRoll: Float = Float.NaN
        internal var lastNeckSwallowP: Float = Float.NaN

        internal fun invalidateHeadAndNeck() {
            headDirty = true
            mouthMatDirty = true
            neckDirty = true
            eyelidRimsDirty = true
            mouthInteriorDirty = true
            lastHeadMorphMask = 0
        }

        internal fun invalidateHair() {
            hairDirty = true
        }
    }

    fun buildHeadRigCache(
        bodyMesh: DynamicGlMesh,
        headMesh: DynamicGlMesh,
        eyesMesh: DynamicGlMesh,
        hairMesh: DynamicGlMesh,
        hairWispsMesh: DynamicGlMesh? = null,
        eyelashesMesh: DynamicGlMesh? = null,
        betaV4EyesAndEyelids: Boolean = false,
        betaV4MouthAndJaw: Boolean = false,
        betaV5PortraitFace: Boolean = false,
        betaV81EyelidAndEyeRealism: Boolean = false,
        betaV81NoseAndLipMouth: Boolean = false,
        betaV82EyelidEyeIntegration: Boolean = false,
        betaV82OpenMouthAndSkin: Boolean = false,
        betaV83AnatomicalFaceSculpt: Boolean = false,
        betaV84CraniofacialSdf: Boolean = false,
        v84Original: Boolean = false,
        v84RefinedBaseline: Boolean = false,
        v84HeadCervicalWeights: FloatArray = FloatArray(0),
        v84OralSleeveDepth: FloatArray = FloatArray(0),
        v84OralUpperSign: FloatArray = FloatArray(0),
        v84VertexTags: IntArray = IntArray(0),
        eyelidRimsMesh: DynamicGlMesh? = null,
        mouthInteriorMesh: DynamicGlMesh? = null,
        mouthInteriorJawWeights: FloatArray = FloatArray(0)
    ): HeadRigCache {
        val useV4Eyes = betaV4EyesAndEyelids || betaV5PortraitFace
        val useV84Face = betaV84CraniofacialSdf && !betaV5PortraitFace
        val useV83Face = (betaV83AnatomicalFaceSculpt || betaV84CraniofacialSdf) && !betaV5PortraitFace
        val useClassicV83Eyelids = useV83Face && !useV4Eyes
        val useClassicV82Eyelids = (betaV82EyelidEyeIntegration || useV83Face) && !useV4Eyes
        val useClassicV81Eyelids = (betaV81EyelidAndEyeRealism || betaV82EyelidEyeIntegration || useV83Face) && !useV4Eyes
        val useEyelidRims = useV4Eyes || useClassicV81Eyelids
        val useV4Mouth = betaV4MouthAndJaw || betaV5PortraitFace
        val useV82Mouth = (betaV82OpenMouthAndSkin || useV83Face) && !betaV5PortraitFace
        val useV81Mouth = (betaV81NoseAndLipMouth || betaV82OpenMouthAndSkin || useV83Face) && !betaV5PortraitFace
        val useMouthInterior = useV4Mouth || useV81Mouth
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        fun copyPosNorm(mesh: DynamicGlMesh): FloatArray {
            val src = mesh.vertexData
            val out = FloatArray(mesh.vertexCount * 6)
            for (i in 0 until mesh.vertexCount) {
                val s = i * stride
                val d = i * 6
                out[d] = src[s]; out[d + 1] = src[s + 1]; out[d + 2] = src[s + 2]
                out[d + 3] = src[s + 3]; out[d + 4] = src[s + 4]; out[d + 5] = src[s + 5]
            }
            return out
        }

        val headRest = copyPosNorm(headMesh)

        // Precompute sparse upper-eyelid blink targets in world space wrapping cleanly over both eyeballs
        // with strictly monotonic vertical row order (zero fold-over, zero eyeball/iris bleed-through!).
        val eyeCenterXAbs = if (betaV5PortraitFace) {
            BlossomPortraitHeadV5Builder.V5_EYE_CENTER_X
        } else if (useV84Face && !useV4Eyes) {
            BlossomCraniofacialV84Builder.EYE_CENTER_X
        } else 0.256f
        val eyeRadius = if (betaV5PortraitFace) {
            BlossomPortraitHeadV5Builder.V5_EYE_RADIUS
        } else if (useV4Eyes) {
            BlossomFaceHairV4Builder.V4_EYE_RADIUS
        } else if (useV84Face) {
            BlossomCraniofacialV84Builder.EYE_RADIUS
        } else 0.136f
        val eyeWrapR = if (betaV5PortraitFace) {
            BlossomPortraitHeadV5Builder.V5_EYE_WRAP_R
        } else if (useV84Face && !useV4Eyes) {
            eyeRadius + 0.0176f
        } else {
            eyeRadius + if (useV4Eyes) 0.020f else 0.024f
        }
        val eyeCenterY = if (betaV5PortraitFace) {
            BlossomPortraitHeadV5Builder.V5_EYE_CENTER_Y
        } else if (useV84Face && !useV4Eyes) {
            BlossomCraniofacialV84Builder.EYE_CENTER_Y
        } else 0.038f
        val eyeCenterZ = if (betaV5PortraitFace) {
            BlossomPortraitHeadV5Builder.V5_EYE_CENTER_Z
        } else if (useV4Eyes) {
            BlossomFaceHairV4Builder.V4_EYE_CENTER_Z
        } else if (useV84Face) {
            BlossomCraniofacialV84Builder.EYE_CENTER_Z
        } else 0.528f
        val blinkIdxBuf = IntArray(headMesh.vertexCount)
        val blinkPosBuf = FloatArray(headMesh.vertexCount * 6)
        val blinkRightBuf = BooleanArray(headMesh.vertexCount)
        val blinkSocketRecessedBuf = BooleanArray(headMesh.vertexCount)
        val blinkHorizWBuf = FloatArray(headMesh.vertexCount)
        var blinkCount = 0

        val lidLiftIdxBuf = IntArray(headMesh.vertexCount)
        val lidLiftRightBuf = BooleanArray(headMesh.vertexCount)
        val lidLiftDeltaBuf = FloatArray(headMesh.vertexCount * 6)
        var lidLiftCount = 0

        val rigHeadScale = if (useV84Face && !useV4Eyes) V84_HEAD_SCALE else HEAD_SCALE
        fun localDeltaToWorldPre(dlx: Float, dly: Float, dlz: Float): FloatArray {
            val sx = dlx * rigHeadScale
            val sy = dly * rigHeadScale
            val sz = dlz * rigHeadScale
            return floatArrayOf(sx, sy * COS_PITCH - sz * SIN_PITCH, sy * SIN_PITCH + sz * COS_PITCH)
        }

        for (i in 0 until headMesh.vertexCount) {
            val s = i * 6
            val local = if (useV84Face && !useV4Eyes) {
                v84HeadWorldToLocal(headRest[s], headRest[s + 1], headRest[s + 2])
            } else {
                headWorldToLocal(headRest[s], headRest[s + 1], headRest[s + 2])
            }
            val lx = local[0]
            val ly = local[1]
            val lz = local[2]
            if (lz < 0.30f) continue

            val side = if (lx >= 0f) 1f else -1f
            val ax = abs(lx)
            val eyeHalfW = if (betaV5PortraitFace) {
                BlossomPortraitHeadV5Builder.V5_EYE_HALF_W
            } else if (useV84Face && !useV4Eyes) {
                BlossomCraniofacialV84Builder.EYE_HALF_W
            } else if (useClassicV83Eyelids) V83_EYE_HALF_W else 0.126f
            val eyeU = (ax - eyeCenterXAbs) / eyeHalfW
            if (abs(eyeU) >= 1.08f) continue

            val clampedU = eyeU.coerceIn(-1f, 1f)
            val upperLidY = if (useV84Face) {
                v84UpperCutY(clampedU, v84Original, v84RefinedBaseline)
            } else {
                evaluateUpperLidY(clampedU, betaV5PortraitFace = betaV5PortraitFace, betaV82EyelidEyeIntegration = useClassicV82Eyelids, betaV83AnatomicalFaceSculpt = useClassicV83Eyelids)
            }
            val lowerLidY = if (useV84Face) {
                v84LowerCutY(clampedU, v84Original, v84RefinedBaseline)
            } else {
                evaluateLowerLidY(clampedU, betaV5PortraitFace = betaV5PortraitFace, betaV82EyelidEyeIntegration = useClassicV82Eyelids, betaV83AnatomicalFaceSculpt = useClassicV83Eyelids)
            }
            val lidTop = upperLidY + 0.068f
            val lidBot = lowerLidY - 0.012f
            if (ly <= lidBot || ly >= lidTop) continue

            val horizW = if (useV84Face) {
                smoothStep(1.02f, 0.88f, abs(eyeU))
            } else {
                smoothStep(1.08f, 0.78f, abs(eyeU))
            }
            if (horizW <= 0.002f) continue

            val seamY = lowerLidY + (if (useV84Face) 0.0008f else 0.002f)
            val targetLy: Float
            var targetLz = lz
            var useSphereNormalW = 0f
            var isSocketRecessedVert = false

            val dxEyeRest = lx - side * eyeCenterXAbs
            val dyEyeRest = ly - eyeCenterY
            val dzEyeRest = lz - eyeCenterZ
            val distEyeRest = sqrt(dxEyeRest * dxEyeRest + dyEyeRest * dyEyeRest + dzEyeRest * dzEyeRest)
            val vTag = if (useV84Face && i < v84VertexTags.size) v84VertexTags[i] else -1
            val isV84RecessedSocket = useV84Face && (
                (vTag == BlossomCraniofacialV84Builder.TAG_EYE_SOCKET && ly < upperLidY - 0.0012f) ||
                    (ly < upperLidY - 0.0015f && ly > lowerLidY + 0.0015f && distEyeRest < eyeRadius + 0.0028f)
                )

            if (isV84RecessedSocket) {
                // CRITICAL FIX: Recessed socket floor vertices inside the open eye aperture MUST remain
                // strictly BEHIND the eyeball sphere at ALL blink values (0..1)! Never advance them in +Z
                // ahead of the cornea (which caused the dark pink-brown recessed bowl to erupt through the
                // iris/sclera during partial blinks and downward gaze tracking!).
                isSocketRecessedVert = true
                val tBelow = ((ly - lidBot) / (upperLidY - lidBot).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
                val closedLy = lidBot + tBelow * (seamY - lidBot)
                targetLy = ly * (1f - horizW) + closedLy * horizW
                val dxEye = lx - side * eyeCenterXAbs
                val dyEye = targetLy - eyeCenterY
                val rad2 = dxEye * dxEye + dyEye * dyEye
                val recessR = (eyeRadius - 0.0072f).coerceAtLeast(0.08f)
                val maxRecessZ = if (rad2 < recessR * recessR) {
                    eyeCenterZ + sqrt(recessR * recessR - rad2)
                } else {
                    lz
                }
                targetLz = min(lz, maxRecessZ)
                val outerCornerW = if (useV84Face && !v84RefinedBaseline) {
                    smoothStep(0.64f, 0.70f, eyeU)
                } else {
                    smoothStep(0.67f, 0.75f, eyeU)
                }
                if (useV84Face && !v84Original && distEyeRest > eyeRadius && outerCornerW > 0f) {
                    // Refined v84: at the outer corner some socket vertices are visible tissue lying in front of
                    // the eyeball. Recessing them sank them through it and a dark sliver of eyeball showed past
                    // the closed corner, so they keep their rest distance from the eye centre instead. Only the
                    // outer corner: the central socket keeps recessing behind the eyeball as before.
                    val shellR2 = distEyeRest * distEyeRest
                    if (rad2 < shellR2) {
                        val shellZ = eyeCenterZ + sqrt(shellR2 - rad2)
                        if (shellZ > targetLz) targetLz += (shellZ - targetLz) * outerCornerW
                    }
                }
            } else if (ly >= upperLidY - (if (useV84Face) 0.0015f else 0f)) {
                val tAbove = ((ly - upperLidY) / (lidTop - upperLidY).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
                val tClosed = tAbove * (0.84f + 0.16f * tAbove)
                val closedLy = seamY + tClosed * (lidTop - seamY)
                targetLy = ly * (1f - horizW) + closedLy * horizW

                val dxEye = lx - side * eyeCenterXAbs
                val dyEye = targetLy - eyeCenterY
                val rad2 = dxEye * dxEye + dyEye * dyEye
                val wrapW = horizW * (1f - smoothStep(0.74f, 1.0f, tAbove))
                if (rad2 < eyeWrapR * eyeWrapR && wrapW > 0.001f) {
                    val sphereZ = eyeCenterZ + sqrt(eyeWrapR * eyeWrapR - rad2)
                    val blendedZ = lz * (1f - wrapW) + sphereZ * wrapW
                    targetLz = if (betaV5PortraitFace || useV84Face) {
                        if (useV84Face) {
                            val clearGate = smoothStep(0.92f, 0.52f, abs(eyeU))
                            val clearR = eyeRadius + 0.0055f + 0.0095f * clearGate
                            val minClearZ = if (rad2 < clearR * clearR) eyeCenterZ + sqrt(clearR * clearR - rad2) else blendedZ
                            blendedZ + (max(blendedZ, minClearZ) - blendedZ) * clearGate
                        } else blendedZ
                    } else max(lz, blendedZ)
                    useSphereNormalW = wrapW * (if (useV84Face) smoothStep(0.94f, 0.58f, abs(eyeU)) else 1f)
                }
            } else {
                val tBelow = ((ly - lidBot) / (upperLidY - lidBot).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
                val closedLy = lidBot + tBelow * (seamY - lidBot)
                targetLy = if (useV84Face) {
                    // Exterior lower-lid skin margin stays calm & stationary (tiny natural 0.0012f upward meet)
                    ly + (seamY - ly).coerceIn(-0.0015f, 0.0020f) * horizW * smoothStep(0.55f, 1.0f, tBelow)
                } else {
                    ly * (1f - horizW) + closedLy * horizW
                }

                if (useV84Face && v84Original) {
                    // Original v84 (1d9e4d2): no lower-lid clearance pass
                } else if (useV84Face) {
                    // Lower-lid margin skin just below the closing seam is rolled slightly into the eye socket at
                    // rest (hidden behind the cornea). When the lid closes it must sit outside the eyeball so no
                    // sclera sliver shows along the closed lash line.
                    val dxEye = lx - side * eyeCenterXAbs
                    val dyEye = targetLy - eyeCenterY
                    val rad2 = dxEye * dxEye + dyEye * dyEye
                    val clearR = eyeRadius + 0.0036f
                    if (rad2 < clearR * clearR && lz > eyeCenterZ) {
                        val minZ = eyeCenterZ + sqrt(clearR * clearR - rad2)
                        if (lz < minZ) targetLz = lz + (minZ - lz) * horizW
                    }
                } else {
                    val dxEye = lx - side * eyeCenterXAbs
                    val dyEye = targetLy - eyeCenterY
                    val rad2 = dxEye * dxEye + dyEye * dyEye
                    val innerWrapR = eyeWrapR - 0.002f * (1f - tBelow)
                    val wrapW = horizW * smoothStep(0.0f, 0.10f, tBelow)
                    if (rad2 < innerWrapR * innerWrapR && wrapW > 0.001f) {
                        val sphereZ = eyeCenterZ + sqrt(innerWrapR * innerWrapR - rad2)
                        val blendedZ = lz * (1f - wrapW) + sphereZ * wrapW
                        targetLz = if (betaV5PortraitFace) blendedZ else max(lz, blendedZ)
                        useSphereNormalW = wrapW
                    }
                }
            }

            val closedW = if (useV84Face && !useV4Eyes) {
                v84HeadLocalToWorld(lx, targetLy, targetLz)
            } else {
                headLocalToWorld(lx, targetLy, targetLz)
            }
            var cnx = headRest[s + 3]
            var cny = headRest[s + 4]
            var cnz = headRest[s + 5]
            if (useSphereNormalW > 0.001f) {
                val dxEye = lx - side * eyeCenterXAbs
                val dyEye = targetLy - eyeCenterY
                val dzEye = (targetLz - eyeCenterZ).coerceAtLeast(0.04f)
                val sphereWorldN = headNormalToWorld(dxEye, dyEye, dzEye)
                val blendN = useSphereNormalW * (if (betaV5PortraitFace || useV84Face) 0.90f else 0.82f)
                cnx = cnx * (1f - blendN) + sphereWorldN[0] * blendN
                cny = cny * (1f - blendN) + sphereWorldN[1] * blendN
                cnz = cnz * (1f - blendN) + sphereWorldN[2] * blendN
                val nLen = sqrt(cnx * cnx + cny * cny + cnz * cnz).coerceAtLeast(1e-5f)
                cnx /= nLen; cny /= nLen; cnz /= nLen
            }

            blinkIdxBuf[blinkCount] = i
            blinkRightBuf[blinkCount] = lx >= 0f
            blinkSocketRecessedBuf[blinkCount] = isSocketRecessedVert
            blinkHorizWBuf[blinkCount] = horizW
            val d = blinkCount * 6
            blinkPosBuf[d] = closedW[0]; blinkPosBuf[d + 1] = closedW[1]; blinkPosBuf[d + 2] = closedW[2]
            blinkPosBuf[d + 3] = cnx; blinkPosBuf[d + 4] = cny; blinkPosBuf[d + 5] = cnz
            blinkCount++

            // Subtle upper-eyelid tracking lift for gentle upward gaze (zero fold-over, fades smoothly at rim & crease)
            if (ly >= upperLidY) {
                val tAbove = ((ly - upperLidY) / (lidTop - upperLidY).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
                val liftEnv = horizW * (1f - smoothStep(0.18f, 0.96f, tAbove)) * smoothStep(0.0f, 0.14f, tAbove + 0.08f)
                if (liftEnv > 0.01f) {
                    val dlyUp = 0.0082f * liftEnv
                    val dlzBack = -0.0024f * liftEnv
                    val dwUp = localDeltaToWorldPre(0f, dlyUp, dlzBack)
                    val dnwUp = localDeltaToWorldPre(0f, 0.03f * liftEnv, 0f)
                    lidLiftIdxBuf[lidLiftCount] = i
                    lidLiftRightBuf[lidLiftCount] = lx >= 0f
                    val ld = lidLiftCount * 6
                    lidLiftDeltaBuf[ld] = dwUp[0]; lidLiftDeltaBuf[ld + 1] = dwUp[1]; lidLiftDeltaBuf[ld + 2] = dwUp[2]
                    lidLiftDeltaBuf[ld + 3] = dnwUp[0]; lidLiftDeltaBuf[ld + 4] = dnwUp[1]; lidLiftDeltaBuf[ld + 5] = dnwUp[2]
                    lidLiftCount++
                }
            }
        }

        // Capture upper cervical neck vertices in blossomBodyMesh (strictly ax < 0.58, y >= 4.92 -> 100% disjoint from arms & legs)
        val bData = bodyMesh.vertexData
        val nVerts = bodyMesh.vertexCount
        val idxBuf = IntArray(nVerts)
        val wBuf = FloatArray(nVerts)
        var count = 0
        for (i in 0 until nVerts) {
            val base = i * stride
            val ax = abs(bData[base])
            val y = bData[base + 1]
            if (y in 4.92f..6.05f && ax < 0.58f) {
                val w = smoothStep(4.92f, 5.72f, y) * (1f - smoothStep(0.38f, 0.58f, ax))
                if (w > 0.002f) {
                    idxBuf[count] = i
                    wBuf[count] = w
                    count++
                }
            }
        }
        val neckIndices = idxBuf.copyOf(count)
        val neckWeights = wBuf.copyOf(count)
        val neckRest = FloatArray(count * 6)
        val throatLocalIdxBuf = IntArray(count)
        val throatYBuf = FloatArray(count)
        val throatWBuf = FloatArray(count)
        var throatCount = 0
        for (k in 0 until count) {
            val s = neckIndices[k] * stride
            val d = k * 6
            val nxPos = bData[s]
            val nyPos = bData[s + 1]
            val nzPos = bData[s + 2]
            val nnx = bData[s + 3]
            val nny = bData[s + 4]
            val nnz = bData[s + 5]
            neckRest[d] = nxPos; neckRest[d + 1] = nyPos; neckRest[d + 2] = nzPos
            neckRest[d + 3] = nnx; neckRest[d + 4] = nny; neckRest[d + 5] = nnz
            // Capture anterior mid-throat vertices strictly for subtle swallowing wave (0 on breasts/back/face)
            val axT = abs(nxPos)
            if (nyPos in 5.04f..5.74f && axT < 0.24f && nnz > 0.35f) {
                val tw = (1f - smoothStep(0.06f, 0.24f, axT)) *
                    smoothStep(0.35f, 0.72f, nnz) *
                    smoothStep(5.04f, 5.14f, nyPos) *
                    (1f - smoothStep(5.64f, 5.74f, nyPos))
                if (tw > 0.005f) {
                    throatLocalIdxBuf[throatCount] = k
                    throatYBuf[throatCount] = nyPos
                    // Only the lower mesh receives the swallow wave. Bring it to
                    // zero before the welded ring, even on a stationary head.
                    throatWBuf[throatCount] = if (useV84Face && v84HeadCervicalWeights.size == headMesh.vertexCount) {
                        tw * (1f - smoothStep(5.14f, BlossomCraniofacialV84Builder.NECK_STITCH_Y, nyPos))
                    } else tw
                    throatCount++
                }
            }
        }

        // Precompute sparse subtle facial expression morph targets (all strictly localized to anterior face
        // above jaw rim y > 5.81 -> 100% disjoint from neck seam beta and zero overhead when weights are 0f!)
        val smileIdxBuf = IntArray(headMesh.vertexCount)
        val smileDeltaBuf = FloatArray(headMesh.vertexCount * 6)
        var smileCount = 0

        val browIdxBuf = IntArray(headMesh.vertexCount)
        val browDeltaBuf = FloatArray(headMesh.vertexCount * 6)
        var browCount = 0

        val lipSoftIdxBuf = IntArray(headMesh.vertexCount)
        val lipSoftDeltaBuf = FloatArray(headMesh.vertexCount * 6)
        var lipSoftCount = 0
        val mouthOpenIdxBuf = IntArray(headMesh.vertexCount)
        val mouthOpenDeltaBuf = FloatArray(headMesh.vertexCount * 6)
        val mouthOpenSlitDeltaBuf = if (useV83Face) FloatArray(headMesh.vertexCount * 3) else FloatArray(0)
        val mouthOpenBaseMatBuf = FloatArray(headMesh.vertexCount * 3)
        val mouthOpenTargetMatBuf = FloatArray(headMesh.vertexCount * 3)
        var mouthOpenCount = 0

        val swallowJawIdxBuf = IntArray(headMesh.vertexCount)
        val swallowJawDeltaBuf = FloatArray(headMesh.vertexCount * 6)
        var swallowJawCount = 0

        val nostrilIdxBuf = IntArray(headMesh.vertexCount)
        val nostrilDeltaBuf = FloatArray(headMesh.vertexCount * 6)
        var nostrilCount = 0

        fun localDeltaToWorld(dlx: Float, dly: Float, dlz: Float): FloatArray {
            val sx = dlx * rigHeadScale
            val sy = dly * rigHeadScale
            val sz = dlz * rigHeadScale
            return floatArrayOf(sx, sy * COS_PITCH - sz * SIN_PITCH, sy * SIN_PITCH + sz * COS_PITCH)
        }

        for (i in 0 until headMesh.vertexCount) {
            val s = i * 6
            val wy = headRest[s + 1]
            if (wy <= (if (useV84Face) 5.30f else 5.58f)) continue
            val local = if (useV84Face && !useV4Eyes) {
                v84HeadWorldToLocal(headRest[s], wy, headRest[s + 2])
            } else {
                headWorldToLocal(headRest[s], wy, headRest[s + 2])
            }
            val lx = local[0]
            val ly = local[1]
            val lz = local[2]
            if (lz < 0.28f) continue
            val ax = abs(lx)
            val side = if (lx >= 0f) 1f else -1f

            if (wy > (if (useV84Face) 5.54f else 5.81f)) {
                // 1. v74.0 Serene natural micro-smile warmth (aligned to narrower mouth corners ax=0.178, gentle apple lift without wide stretching)
                if (ly in -0.58f..0.06f && ax < 0.48f) {
                    val cornerW = exp(-(((ax - 0.178f) / 0.072f).let { it * it } + ((ly + 0.432f) / 0.058f).let { it * it }))
                    val midLipEase = exp(-((ax / 0.118f).let { it * it } + ((ly + 0.440f) / 0.044f).let { it * it })) * 0.20f
                    val cheekW = exp(-(((ax - 0.310f) / 0.125f).let { it * it } + ((ly + 0.152f) / 0.110f).let { it * it }))
                    val lowerEyeWarm = exp(-(((ax - 0.274f) / 0.094f).let { it * it } + ((ly + 0.014f) / 0.024f).let { it * it })) *
                        smoothStep(0.015f, -0.008f, ly)
                    val dlx = side * (0.0052f * cornerW + 0.0036f * cheekW)
                    val dly = 0.0160f * cornerW + 0.0030f * midLipEase + 0.0094f * cheekW + 0.0046f * lowerEyeWarm
                    val dlz = -0.0054f * cornerW + 0.0058f * cheekW + 0.0020f * lowerEyeWarm
                    if (abs(dlx) + abs(dly) + abs(dlz) > 1e-4f) {
                        val dw = localDeltaToWorld(dlx, dly, dlz)
                        val dnw = localDeltaToWorld(0f, 0.06f * cheekW - 0.05f * cornerW, 0.04f * cheekW)
                        smileIdxBuf[smileCount] = i
                        val d = smileCount * 6
                        smileDeltaBuf[d] = dw[0]; smileDeltaBuf[d + 1] = dw[1]; smileDeltaBuf[d + 2] = dw[2]
                        smileDeltaBuf[d + 3] = dnw[0]; smileDeltaBuf[d + 4] = dnw[1]; smileDeltaBuf[d + 5] = dnw[2]
                        smileCount++
                    }
                }

                // 2. Subtle expressive brow lift / gentle thoughtful soften (strictly above upper eyelid crease!)
                if (ly in 0.105f..0.34f && ax < 0.49f) {
                    val browArchY = evaluateBrowArchY(ax, betaV5PortraitFace = betaV5PortraitFace, betaV83AnatomicalFaceSculpt = useV83Face)
                    val browEnv = exp(-((ly - browArchY) / 0.056f).let { it * it }) *
                        smoothStep(0.04f, 0.12f, ax) * (1f - smoothStep(0.40f, 0.49f, ax)) *
                        smoothStep(0.105f, 0.135f, ly)
                    val innerBrowAccent = exp(-(((ax - 0.165f) / 0.085f).let { it * it })) * browEnv
                    val dlx = side * (-0.0040f * innerBrowAccent)
                    val dly = 0.0180f * browEnv + 0.0100f * innerBrowAccent
                    val dlz = 0.0038f * browEnv
                    if (abs(dlx) + abs(dly) + abs(dlz) > 1e-4f) {
                        val dw = localDeltaToWorld(dlx, dly, dlz)
                        val dnw = localDeltaToWorld(0f, -0.05f * browEnv, 0.02f * browEnv)
                        browIdxBuf[browCount] = i
                        val d = browCount * 6
                        browDeltaBuf[d] = dw[0]; browDeltaBuf[d + 1] = dw[1]; browDeltaBuf[d + 2] = dw[2]
                        browDeltaBuf[d + 3] = dnw[0]; browDeltaBuf[d + 4] = dnw[1]; browDeltaBuf[d + 5] = dnw[2]
                        browCount++
                    }
                }

                // 3. Ultra-subtle relaxed breath-part / lip ease on lower lip & chin cushion
                if (ly in -0.56f..-0.40f && ax < 0.22f) {
                    val lowerLipEase = exp(-((ax / 0.145f).let { it * it } + ((ly + 0.472f) / 0.044f).let { it * it })) *
                        smoothStep(-0.415f, -0.446f, ly)
                    val dly = -0.0072f * lowerLipEase
                    val dlz = 0.0038f * lowerLipEase
                    if (abs(dly) + abs(dlz) > 1e-4f) {
                        val dw = localDeltaToWorld(0f, dly, dlz)
                        val dnw = localDeltaToWorld(0f, -0.04f * lowerLipEase, 0.02f * lowerLipEase)
                        lipSoftIdxBuf[lipSoftCount] = i
                        val d = lipSoftCount * 6
                        lipSoftDeltaBuf[d] = dw[0]; lipSoftDeltaBuf[d + 1] = dw[1]; lipSoftDeltaBuf[d + 2] = dw[2]
                        lipSoftDeltaBuf[d + 3] = dnw[0]; lipSoftDeltaBuf[d + 4] = dnw[1]; lipSoftDeltaBuf[d + 5] = dnw[2]
                        lipSoftCount++
                    }
                }

                // 4. Tab 3 Lifelike+: Ultra-subtle swallow jaw/chin ease & quiet lip seal (strictly wy > 5.81)
                if (ly in -0.68f..-0.40f && ax < 0.28f) {
                    val chinEaseW = exp(-((ax / 0.165f).let { it * it } + ((ly + 0.565f) / 0.080f).let { it * it }))
                    val lipSealW = exp(-((ax / 0.140f).let { it * it } + ((ly + 0.468f) / 0.036f).let { it * it }))
                    val dlyS = 0.0042f * lipSealW - 0.0052f * chinEaseW
                    val dlzS = -0.0050f * chinEaseW - 0.0018f * lipSealW
                    if (abs(dlyS) + abs(dlzS) > 1e-4f) {
                        val dw = localDeltaToWorld(0f, dlyS, dlzS)
                        val dnw = localDeltaToWorld(0f, -0.03f * chinEaseW, 0.02f * chinEaseW)
                        swallowJawIdxBuf[swallowJawCount] = i
                        val d = swallowJawCount * 6
                        swallowJawDeltaBuf[d] = dw[0]; swallowJawDeltaBuf[d + 1] = dw[1]; swallowJawDeltaBuf[d + 2] = dw[2]
                        swallowJawDeltaBuf[d + 3] = dnw[0]; swallowJawDeltaBuf[d + 4] = dnw[1]; swallowJawDeltaBuf[d + 5] = dnw[2]
                        swallowJawCount++
                    }
                }

                // 5. Tab 3 Lifelike+: Whisper-soft nasal alar wing flare synced with breathing (noseAla centered at ax=0.090, ly=-0.244)
                if (ly in -0.31f..-0.17f && ax in 0.032f..0.165f && lz > 0.38f) {
                    val alarW = exp(-(((ax - 0.092f) / 0.046f).let { it * it } + ((ly + 0.244f) / 0.042f).let { it * it })) *
                        smoothStep(0.032f, 0.056f, ax)
                    val dlxN = side * 0.0054f * alarW
                    val dlyN = 0.0022f * alarW
                    val dlzN = 0.0020f * alarW
                    if (abs(dlxN) + abs(dlyN) + abs(dlzN) > 1e-4f) {
                        val dw = localDeltaToWorld(dlxN, dlyN, dlzN)
                        val dnw = localDeltaToWorld(side * 0.035f * alarW, 0.015f * alarW, 0f)
                        nostrilIdxBuf[nostrilCount] = i
                        val d = nostrilCount * 6
                        nostrilDeltaBuf[d] = dw[0]; nostrilDeltaBuf[d + 1] = dw[1]; nostrilDeltaBuf[d + 2] = dw[2]
                        nostrilDeltaBuf[d + 3] = dnw[0]; nostrilDeltaBuf[d + 4] = dnw[1]; nostrilDeltaBuf[d + 5] = dnw[2]
                        nostrilCount++
                    }
                }
            }

            // 6. Sculpted Open-Mouth Morph
            //    - v76.0 (betaV5PortraitFace): True elliptical cosine OVAL aperture (ZERO rectangular cutout!),
            //      deep oral pocket strictly BEHIND the V5 3D upper/lower teeth & tongue, and rounded oval chin!
            //    - v75.0 (betaV4MouthAndJaw): Preserved intact as A/B fallback!
            if (betaV5PortraitFace) {
                if (ly in -0.88f..-0.24f && ax < 0.38f && lz > 0.12f) {
                    val lipHalfW = BlossomPortraitHeadV5Builder.V5_LIP_HALF_W
                    val lipCenterY = BlossomPortraitHeadV5Builder.V5_LIP_PART_CENTER_Y
                    val lipU = (ax / lipHalfW).coerceIn(0f, 1.50f)
                    val uOval = (ax / 0.172f).coerceIn(0f, 1f)
                    val ovalArc = Math.pow(cos(uOval * (PI.toFloat() * 0.5f)).coerceAtLeast(0f).toDouble(), 1.60).toFloat()
                    val lipPartY = lipCenterY + 0.0110f * lipU * lipU
                    val dyFromSlit = ly - lipPartY
                    val neckFade = smoothStep(5.52f, 5.70f, wy) * smoothStep(0.14f, 0.34f, lz)

                    // Inner oral cavity pushes deeply backward (-0.255f Z) strictly BEHIND the V5 3D teeth (z ~ 0.624f)
                    // within a strictly elliptical cosine-rounded oval window (zero rectangular corners!)
                    val cavVertHalf = 0.015f + 0.023f * ovalArc
                    val slitApertureW = exp(-((dyFromSlit / cavVertHalf).let { it * it })) *
                        ovalArc * smoothStep(0.42f, 0.56f, lz) * neckFade

                    val upperLiftW = smoothStep(0.005f, 0.022f, dyFromSlit) *
                        exp(-(((dyFromSlit - 0.028f) / 0.032f).let { it * it })) * ovalArc *
                        smoothStep(0.42f, 0.56f, lz) * neckFade

                    val belowSlitW = smoothStep(0.003f, -0.022f, dyFromSlit)
                    val jawOvalBell = exp(-((ax / 0.265f).let { it * it }))
                    val jawBottomFade = smoothStep(-0.87f, -0.68f, ly)
                    val jawWeight = (belowSlitW * jawOvalBell * jawBottomFade * neckFade).coerceIn(0f, 1f)

                    val lowerLipPillowW = smoothStep(-0.005f, -0.022f, dyFromSlit) *
                        exp(-(((dyFromSlit + 0.036f) / 0.026f).let { it * it })) * ovalArc *
                        smoothStep(0.42f, 0.56f, lz) * neckFade

                    val cornerInW = exp(-(((ax - (lipHalfW - 0.015f)) / 0.050f).let { it * it } + ((ly - lipCenterY) / 0.054f).let { it * it })) *
                        smoothStep(0.40f, 0.56f, lz) * neckFade

                    val hinged = if (jawWeight > 0.001f) {
                        BlossomFaceHairV5Builder.rotateLocalAroundV5JawHinge(
                            lx = lx,
                            ly = ly,
                            lz = lz,
                            angleRad = BlossomFaceHairV5Builder.V5_JAW_OPEN_MAX_RAD * jawWeight
                        )
                    } else null
                    val jawDly = if (hinged != null) hinged[1] - ly else 0f
                    val jawDlz = if (hinged != null) hinged[2] - lz else 0f

                    val dlxM = -side * 0.018f * cornerInW
                    val dlyM = 0.017f * upperLiftW + jawDly - 0.010f * slitApertureW * smoothStep(0.006f, -0.012f, dyFromSlit)
                    val dlzM = -0.255f * slitApertureW + jawDlz + 0.010f * upperLiftW + 0.010f * lowerLipPillowW

                    if (abs(dlxM) + abs(dlyM) + abs(dlzM) > 1e-4f || slitApertureW > 0.04f) {
                        val dw = localDeltaToWorld(dlxM, dlyM, dlzM)
                        val dnw = localDeltaToWorld(
                            -side * 0.045f * cornerInW,
                            0.08f * upperLiftW - 0.09f * jawWeight + 0.045f * lowerLipPillowW,
                            -0.18f * slitApertureW
                        )
                        mouthOpenIdxBuf[mouthOpenCount] = i
                        val d = mouthOpenCount * 6
                        mouthOpenDeltaBuf[d] = dw[0]; mouthOpenDeltaBuf[d + 1] = dw[1]; mouthOpenDeltaBuf[d + 2] = dw[2]
                        mouthOpenDeltaBuf[d + 3] = dnw[0]; mouthOpenDeltaBuf[d + 4] = dnw[1]; mouthOpenDeltaBuf[d + 5] = dnw[2]

                        val mIdx = mouthOpenCount * 3
                        val vOff = i * stride
                        val baseMucosa = headMesh.vertexData[vOff + 6]
                        val baseWetness = headMesh.vertexData[vOff + 7]
                        val baseAo = headMesh.vertexData[vOff + 8]
                        mouthOpenBaseMatBuf[mIdx] = baseMucosa
                        mouthOpenBaseMatBuf[mIdx + 1] = baseWetness
                        mouthOpenBaseMatBuf[mIdx + 2] = baseAo
                        val cavMask = smoothStep(0.10f, 0.50f, slitApertureW)
                        val innerLipWet = (upperLiftW + lowerLipPillowW).coerceIn(0f, 1f) * 0.028f
                        mouthOpenTargetMatBuf[mIdx] = (baseMucosa + 0.24f * cavMask).coerceIn(0f, 0.78f)
                        mouthOpenTargetMatBuf[mIdx + 1] = (baseWetness + 0.045f * cavMask + innerLipWet).coerceIn(0f, 0.16f)
                        mouthOpenTargetMatBuf[mIdx + 2] = (baseAo * (1f - 0.94f * cavMask)).coerceIn(0.04f, 1f)
                        mouthOpenCount++
                    }
                }
            } else if (useV84Face && v84OralSleeveDepth.size == headMesh.vertexCount && v84OralUpperSign.size == headMesh.vertexCount) {
                // v84.0 Milestone 2 — True 3D Openable Oral-Sleeve & Hinged TMJ Mandible Rig:
                // - Uses the head mesh's real recessed 6-ring 3D mucosal sleeve (`v84OralSleeveDepth`,
                //   `v84OralUpperSign`) with continuous anatomical orbicularis-oris corner blending
                //   (`splitHalf(ax)` widens seamlessly at the modiolus -> ZERO corner shear/flaps!).
                // - Entire rolled upper lip + upper oral mucosa lifts cohesively as an arch to reveal
                //   the crisp curved ivory upper dental arch cleanly (matching Reference Panel 4!).
                // - Lower lip, chin, anterior mandible & lower oral floor hinge smoothly down & back
                //   around the anatomical TMJ pivot (`V84_JAW_OPEN_MAX_RAD`) into a rounded oval U-curve!
                val od = v84OralSleeveDepth[i]
                val oSign = v84OralUpperSign[i]
                if ((ly in -0.92f..-0.28f && ax < 0.48f && lz > 0.02f) || od > 0.001f) {
                    val lipHalfW = if (v84Original) BlossomCraniofacialV84OriginalBuilder.LIP_HALF_W else BlossomCraniofacialV84Builder.LIP_HALF_W
                    val lipU = (ax / lipHalfW).coerceIn(0f, 1.50f)
                    val uOval = (ax / (lipHalfW + 0.002f)).coerceIn(0f, 1f)
                    val ovalArc = Math.pow(cos(uOval * (PI.toFloat() * 0.5f)).coerceAtLeast(0f).toDouble(), 1.06).toFloat()
                    val lipPartY = if (v84Original) {
                        BlossomCraniofacialV84OriginalBuilder.LIP_PART_CENTER_Y + 0.0115f * lipU * lipU
                    } else {
                        BlossomCraniofacialV84Builder.lipPartYAt(lipU)
                    }
                    val dyFromSlit = ly - lipPartY
                    // Smooth submental-to-neck transition so mandible swings down gracefully without a 90-deg throat notch
                    val neckFade = smoothStep(5.30f, 5.47f, wy) * smoothStep(0.02f, 0.36f, lz)

                    // Exact topological upper/lower lip & sleeve split:
                    // - Every vertex on the concentric mouth rings (`abs(oSign) > 0.02` OR `od > 0.001`)
                    //   follows its exact topological `oSign` (+1 upper lip/roof, -1 lower lip/floor, 0 corners)
                    //   so Ring 2 (`od=0`) and Ring 2.125 (`od>0`) NEVER disagree or stretch across the opening!
                    // - Exterior cheek/chin vertices outside the mouth loops (`oSign == 0, od == 0`) use
                    //   a smooth, corner-widened vertical blend `belowExt` so cheeks & modiolus stretch cleanly!
                    val isSleeve = smoothStep(0.002f, 0.05f, od)
                    val cornerRamp = smoothStep(0.108f, 0.190f, ax)
                    val splitHalf = 0.012f + 0.102f * cornerRamp * cornerRamp
                    val belowExt = smoothStep(splitHalf, -splitHalf, dyFromSlit)
                    val belowTopo = smoothStep(0.65f, -0.65f, oSign)
                    // Subdivision carries fractional lip signs into the surrounding skin.
                    // Away from the seam, those weights pulled the philtrum down with the jaw
                    // and pinched the skin beside the corners when the mouth opened.
                    val seamWeight = if (!v84Original && !v84RefinedBaseline) {
                        1f - smoothStep(0.036f, 0.072f, abs(dyFromSlit))
                    } else 1f
                    val topoTrust = max(isSleeve, seamWeight * smoothStep(0.05f, 0.35f, abs(oSign)))
                    val finalBelowW = belowExt * (1f - topoTrust) + belowTopo * topoTrust

                    val aboveExt = 1f - belowExt
                    val aboveTopo = smoothStep(-0.65f, 0.65f, oSign)
                    val finalAboveW = aboveExt * (1f - topoTrust) + aboveTopo * topoTrust

                    // Cohesive, fold-proof upper-lip arch lift (restrained so upper lip never flares outward in profile)
                    val upperVertEnv = (1f - smoothStep(0.022f, 0.148f, dyFromSlit.coerceAtLeast(0f)))
                    val upperHorizEnv = exp(-((ax / 0.132f).let { it * it })) * smoothStep(0.23f, 0.12f, ax)
                    val upperLiftExt = finalAboveW * upperVertEnv * (0.55f * ovalArc + 0.45f * upperHorizEnv) * smoothStep(0.42f, 0.56f, lz) * neckFade
                    val upperLiftSleeve = aboveTopo * ovalArc * (1f - smoothStep(0.28f, 0.82f, od))
                    val upperLiftW = (upperLiftExt * (1f - isSleeve) + upperLiftSleeve * isSleeve).coerceIn(0f, 1f)

                    // Upper inner-sleeve palatal roof clearance:
                    // Shallow rolled underside (od <= 0.10) follows the rolled upper lip smoothly inward (-Z),
                    // while deeper upper palatal mucosa (od >= 0.10) tucks STRICTLY BEHIND the upper dental arch
                    // and concave philtrum skin (never lifting into the philtrum or poking through exterior skin!).
                    val palateClearW = if (od > 0.004f && oSign > 0.02f) {
                        smoothStep(0.004f, 0.18f, od) * smoothStep(0.02f, 0.45f, oSign) * (1f - smoothStep(0.76f, 1.0f, od))
                    } else 0f
                    val palateLiftY = if (palateClearW > 0.001f) {
                        val deepRoofGate = smoothStep(0.14f, 0.42f, od)
                        val targetRoofY = -0.358f - 0.018f * (1f - ovalArc)
                        (targetRoofY - ly).coerceAtLeast(0f) * palateClearW * deepRoofGate
                    } else 0f
                    val palateBackZ = -0.056f * palateClearW * smoothStep(0.008f, 0.18f, od)

                    // Smooth corner mucosa rounding (`oSign ~ 0`, `od > 0.01`) so lateral buccal wall tucks cleanly
                    // behind the corner lip roll with zero vertical slit/notch from front or 3/4 views
                    val cornerBuccalW = (1f - abs(oSign)).coerceIn(0f, 1f) * smoothStep(0.008f, 0.16f, od) * (1f - smoothStep(0.74f, 1.0f, od))
                    val cornerBuccalBackZ = -0.044f * cornerBuccalW

                    // True anatomical TMJ jaw hinge carrying lower lip, chin, anterior mandible & lower oral floor
                    // Broadened lateral oval bell (0.395) keeps the open chin softly oval instead of pinching into a V!
                    val jawOvalBell = exp(-((ax / 0.395f).let { it * it }))
                    val jawBottomFade = smoothStep(-0.90f, -0.68f, ly)
                    val sleeveDepthDamp = 1f - 0.48f * smoothStep(0.58f, 1.0f, od)
                    val extJawEnv = jawOvalBell * jawBottomFade * neckFade
                    val sleeveJawEnv = (0.48f + 0.52f * ovalArc) * sleeveDepthDamp
                    val jawWeight = (finalBelowW * (extJawEnv * (1f - isSleeve) + sleeveJawEnv * isSleeve)).coerceIn(0f, 1f)

                    // Gentle lower-lip tuck hugging the curved lower dental arch (eliminates profile shovel overhang!)
                    val lowerLipPillowW = finalBelowW * (1f - isSleeve) *
                        exp(-(((dyFromSlit + 0.028f) / 0.030f).let { it * it })) * ovalArc *
                        smoothStep(0.44f, 0.58f, lz) * neckFade

                    // Soft natural commissure rounding pulling corners gently inward into Reference Panel 4's rounded oval
                    val cornerExtW = exp(-(((ax - 0.142f) / 0.044f).let { it * it } + ((ly + 0.415f) / 0.054f).let { it * it })) *
                        smoothStep(0.38f, 0.56f, lz) * neckFade
                    val cornerInW = (cornerExtW * (1f - isSleeve) + cornerBuccalW * isSleeve).coerceIn(0f, 1f)

                    val hinged = if (jawWeight > 0.001f) {
                        BlossomFaceHairV4Builder.rotateLocalAroundJawHinge(
                            lx = lx,
                            ly = ly,
                            lz = lz,
                            angleRad = BlossomCraniofacialV84Builder.V84_JAW_OPEN_MAX_RAD * jawWeight
                        )
                    } else null
                    val jawDly = if (hinged != null) hinged[1] - ly else 0f
                    val jawDlz = if (hinged != null) hinged[2] - lz else 0f

                    // Gentle submental stretch ease so underside of chin glides smoothly into the throat without a sharp notch
                    val submentalEaseZ = if (isSleeve < 0.05f && ly < -0.52f && lz < 0.56f) {
                        0.022f * smoothStep(0.56f, 0.18f, lz) * smoothStep(-0.52f, -0.68f, ly) * jawWeight
                    } else 0f

                    // Subtle lower oral floor recession strictly behind the lower dental arch & solid 3D tongue
                    val lowerFloorDropY = if (od > 0.15f && oSign < -0.15f) {
                        -0.024f * smoothStep(0.15f, 0.58f, od) * smoothStep(-0.15f, -0.75f, oSign) * (1f - smoothStep(0.75f, 1.0f, od))
                    } else 0f

                    val dlxM = -side * 0.012f * cornerInW
                    var dlyM = 0.025f * upperLiftW + palateLiftY + jawDly + lowerFloorDropY
                    var dlzM = jawDlz - 0.003f * upperLiftW * (1f - isSleeve) - 0.010f * lowerLipPillowW + submentalEaseZ + palateBackZ + cornerBuccalBackZ

                    // Hard geometric invariant: upper & corner oral mucosal sleeve (od > 0.002, oSign >= -0.05) MUST
                    // stay strictly below the philtrum hollow AND strictly behind the curved exterior philtrum/cheek
                    // skin envelope so ZERO vertex or 1-pixel corner speck can ever pop through at any mouthOpen!
                    if (od > 0.002f && oSign >= -0.05f) {
                        val maxSafeRoofY = -0.358f - 0.028f * (1f - ovalArc)
                        if (ly + dlyM > maxSafeRoofY) {
                            dlyM = (maxSafeRoofY - ly).coerceAtLeast(0f)
                        }
                        val sleeveRecessT = smoothStep(0.002f, 0.22f, od)
                        val maxSafeSleeveZ = 0.682f - 1.25f * ax * ax - 0.064f * sleeveRecessT
                        if (lz + dlzM > maxSafeSleeveZ) {
                            dlzM = maxSafeSleeveZ - lz
                        }
                    }

                    if (abs(dlxM) + abs(dlyM) + abs(dlzM) > 1e-4f || od > 0.04f) {
                        val dw = localDeltaToWorld(dlxM, dlyM, dlzM)
                        val dnw = localDeltaToWorld(
                            -side * 0.035f * cornerInW,
                            0.070f * upperLiftW - 0.055f * jawWeight + 0.055f * lowerLipPillowW,
                            0.022f * lowerLipPillowW
                        )
                        mouthOpenIdxBuf[mouthOpenCount] = i
                        val d = mouthOpenCount * 6
                        mouthOpenDeltaBuf[d] = dw[0]; mouthOpenDeltaBuf[d + 1] = dw[1]; mouthOpenDeltaBuf[d + 2] = dw[2]
                        mouthOpenDeltaBuf[d + 3] = dnw[0]; mouthOpenDeltaBuf[d + 4] = dnw[1]; mouthOpenDeltaBuf[d + 5] = dnw[2]

                        val mIdx = mouthOpenCount * 3
                        val vOff = i * stride
                        val baseMucosa = headMesh.vertexData[vOff + 6]
                        val baseWetness = headMesh.vertexData[vOff + 7]
                        val baseAo = headMesh.vertexData[vOff + 8]
                        mouthOpenBaseMatBuf[mIdx] = baseMucosa
                        mouthOpenBaseMatBuf[mIdx + 1] = baseWetness
                        mouthOpenBaseMatBuf[mIdx + 2] = baseAo
                        // Preserve bright plush outer lips (od <= 0.04); deepen warm moist shadow strictly inside the 3D oral sleeve
                        val deepSleeveMask = smoothStep(0.06f, 0.42f, od)
                        val innerLipWet = (upperLiftW + lowerLipPillowW).coerceIn(0f, 1f) * 0.024f
                        mouthOpenTargetMatBuf[mIdx] = (baseMucosa + 0.18f * deepSleeveMask).coerceIn(0f, 0.84f)
                        mouthOpenTargetMatBuf[mIdx + 1] = (baseWetness + 0.038f * deepSleeveMask + innerLipWet).coerceIn(0f, 0.16f)
                        mouthOpenTargetMatBuf[mIdx + 2] = (baseAo * (1f - 0.62f * deepSleeveMask)).coerceIn(0.08f, 1f)
                        mouthOpenCount++
                    }
                }
            } else if (useV83Face) {
                // v83.0 True TMJ Hinged Mandible & Plush Rounded Oval Open Mouth:
                // - Full chin + mandible rotate cleanly DOWN & BACKWARD (-Z) around the TMJ hinge as one rigid rounded jaw
                //   (ZERO frozen chin tip / ZERO horizontal chin knife spike in side view!)
                // - Smooth cosine-oval oral opening with warm soft burgundy cavity (never pitch-black #000000!)
                // - Full, plush upper & lower lip rolls preserved from both front and side profiles
                if (ly in -0.84f..-0.29f && ax < 0.44f && lz > 0.14f) {
                    val lipHalfW = 0.158f
                    val lipU = (ax / lipHalfW).coerceIn(0f, 1.50f)
                    val uOval = (ax / 0.156f).coerceIn(0f, 1f)
                    val ovalArc = Math.pow(cos(uOval * (PI.toFloat() * 0.5f)).coerceAtLeast(0f).toDouble(), 1.05).toFloat()
                    val lipPartY = -0.414f + 0.0115f * lipU * lipU
                    val dyFromSlit = ly - lipPartY
                    // Anchor strictly at the posterior neck cylinder (lz < 0.24) & throat (wy < 5.46) so the ENTIRE anterior
                    // rounded chin tip rotates cleanly down & backward (-Z) with zero knife spike!
                    val neckFade = smoothStep(5.46f, 5.59f, wy) * smoothStep(0.18f, 0.42f, lz)

                    // CRITICAL (v83 340x300): TRUE FLAT-BOTTOMED U-SHAPED ORAL CAVITY POCKET!
                    // A flat-top plateau holds slitApertureW == 1.0 (lz ~= 0.24) across BOTH the upper-back and
                    // lower-back corners while belowSlitW completes its 0->1 jaw drop STRICTLY INSIDE the flat plateau
                    // (+0.0022..-0.0038). Thus the mesh forms a horizontal roof, a vertical back wall at lz ~= 0.24
                    // all the way down to ly ~= -0.535, and a horizontal floor strictly BELOW the 3D tongue —
                    // completely eliminating the diagonal V-wedge skin wall inside the open mouth!
                    val plateauHalf = 0.0072f + 0.0024f * ovalArc
                    val slitBand = 1f - smoothStep(plateauHalf * 0.72f, plateauHalf * 1.48f, abs(dyFromSlit))
                    val slitApertureW = slitBand * ovalArc * smoothStep(0.44f, 0.58f, lz) * neckFade

                    // Soft natural upper-lip arch lift framing upper teeth tips cleanly from in front (ZERO teeth poke-through!)
                    val upperLiftW = smoothStep(0.0075f, 0.0165f, dyFromSlit) *
                        exp(-(((dyFromSlit - 0.025f) / 0.030f).let { it * it })) * ovalArc *
                        smoothStep(0.42f, 0.56f, lz) * neckFade

                    // True anatomical TMJ jaw hinge completing 0->1 STRICTLY inside the recessed slit plateau (+0.0022..-0.0038)
                    val belowSlitW = smoothStep(0.0022f, -0.0038f, dyFromSlit)
                    val jawOvalBell = exp(-((ax / 0.285f).let { it * it }))
                    val jawBottomFade = smoothStep(-0.84f, -0.71f, ly)
                    val jawWeight = (belowSlitW * jawOvalBell * jawBottomFade * neckFade).coerceIn(0f, 1f)

                    // Plush lower-lip roll staying full, thick, and strictly IN FRONT of recessed tongue around bottom of oval opening
                    val lowerLipPillowW = smoothStep(-0.0105f, -0.0175f, dyFromSlit) *
                        exp(-(((dyFromSlit + 0.035f) / 0.024f).let { it * it })) * ovalArc *
                        smoothStep(0.42f, 0.56f, lz) * neckFade

                    // Subtle natural corner rounding into an expressive oval speech/gasp shape
                    val cornerInW = exp(-(((ax - 0.156f) / 0.050f).let { it * it } + ((ly + 0.410f) / 0.054f).let { it * it })) *
                        smoothStep(0.40f, 0.56f, lz) * neckFade

                    val hinged = if (jawWeight > 0.001f) {
                        BlossomFaceHairV4Builder.rotateLocalAroundJawHinge(
                            lx = lx,
                            ly = ly,
                            lz = lz,
                            angleRad = BlossomFaceHairV4Builder.V83_JAW_OPEN_MAX_RAD * jawWeight
                        )
                    } else null
                    val jawDly = if (hinged != null) hinged[1] - ly else 0f
                    val jawDlz = if (hinged != null) hinged[2] - lz else 0f

                    val dlxM = -side * 0.008f * cornerInW
                    val dlyM = 0.023f * upperLiftW + jawDly
                    val dlzM = jawDlz + 0.014f * upperLiftW + 0.030f * lowerLipPillowW
                    val slitDlz = -0.460f * slitApertureW

                    if (abs(dlxM) + abs(dlyM) + abs(dlzM) + abs(slitDlz) > 1e-4f || slitApertureW > 0.04f) {
                        val dw = localDeltaToWorld(dlxM, dlyM, dlzM)
                        val slitDw = localDeltaToWorld(0f, 0f, slitDlz)
                        val dnw = localDeltaToWorld(
                            -side * 0.040f * cornerInW,
                            0.08f * upperLiftW - 0.07f * jawWeight + 0.070f * lowerLipPillowW,
                            -0.16f * slitApertureW
                        )
                        mouthOpenIdxBuf[mouthOpenCount] = i
                        val d = mouthOpenCount * 6
                        mouthOpenDeltaBuf[d] = dw[0]; mouthOpenDeltaBuf[d + 1] = dw[1]; mouthOpenDeltaBuf[d + 2] = dw[2]
                        mouthOpenDeltaBuf[d + 3] = dnw[0]; mouthOpenDeltaBuf[d + 4] = dnw[1]; mouthOpenDeltaBuf[d + 5] = dnw[2]
                        val s3 = mouthOpenCount * 3
                        mouthOpenSlitDeltaBuf[s3] = slitDw[0]
                        mouthOpenSlitDeltaBuf[s3 + 1] = slitDw[1]
                        mouthOpenSlitDeltaBuf[s3 + 2] = slitDw[2]

                        val mIdx = mouthOpenCount * 3
                        val vOff = i * stride
                        val baseMucosa = headMesh.vertexData[vOff + 6]
                        val baseWetness = headMesh.vertexData[vOff + 7]
                        val baseAo = headMesh.vertexData[vOff + 8]
                        mouthOpenBaseMatBuf[mIdx] = baseMucosa
                        mouthOpenBaseMatBuf[mIdx + 1] = baseWetness
                        mouthOpenBaseMatBuf[mIdx + 2] = baseAo
                        // Warm deep shadowed oral pocket across ALL recessed roof, back wall, and oral floor vertices — ZERO bright skin shelf inside mouth!
                        val strictCavMask = smoothStep(0.06f, 0.42f, slitApertureW)
                        val innerLipWet = (upperLiftW + lowerLipPillowW).coerceIn(0f, 1f) * 0.020f
                        mouthOpenTargetMatBuf[mIdx] = (baseMucosa + 0.36f * strictCavMask).coerceIn(0f, 0.85f)
                        mouthOpenTargetMatBuf[mIdx + 1] = (baseWetness + 0.048f * strictCavMask + innerLipWet).coerceIn(0f, 0.16f)
                        mouthOpenTargetMatBuf[mIdx + 2] = (baseAo * (1f - 0.86f * strictCavMask)).coerceIn(0.12f, 1f)
                        mouthOpenCount++
                    }
                }
            } else if (useV82Mouth) {
                // v82.0 Integrated Natural Oval Open Mouth:
                // - Smooth cosine-oval aperture (zero boxy corners!)
                // - Deep -0.310 oral cavity strictly behind 3D upper teeth, moist pink tongue & oral vault
                // - Moderate natural TMJ jaw hinge (0.148 rad) with clean chin/neck clearance (ZERO horizontal chin cut!)
                // - Zero AO darkening on outer lower lip (ZERO dark brown lower-lip smear!)
                if (ly in -0.82f..-0.30f && ax < 0.40f && lz > 0.14f) {
                    val lipHalfW = 0.168f
                    val lipU = (ax / lipHalfW).coerceIn(0f, 1.50f)
                    val uOval = (ax / 0.162f).coerceIn(0f, 1f)
                    val ovalArc = Math.pow(cos(uOval * (PI.toFloat() * 0.5f)).coerceAtLeast(0f).toDouble(), 1.45).toFloat()
                    val lipPartY = -0.440f + 0.0155f * lipU * lipU
                    val dyFromSlit = ly - lipPartY
                    // Strictly anchor submental neck collar well below chin so mandible drops smoothly without ever slicing the chin
                    val neckFade = smoothStep(5.58f, 5.76f, wy) * smoothStep(0.16f, 0.36f, lz)

                    // Inner oval cavity recesses deeply (-0.310) strictly BEHIND 3D upper teeth, tongue & vault
                    val cavVertHalf = 0.013f + 0.020f * ovalArc
                    val slitApertureW = exp(-((dyFromSlit / cavVertHalf).let { it * it })) *
                        ovalArc * smoothStep(0.44f, 0.56f, lz) * neckFade

                    // Soft natural upper-lip lift framing the upper front teeth cleanly
                    val upperLiftW = smoothStep(0.004f, 0.022f, dyFromSlit) *
                        exp(-(((dyFromSlit - 0.028f) / 0.032f).let { it * it })) * ovalArc *
                        smoothStep(0.42f, 0.56f, lz) * neckFade

                    // Anatomical TMJ jaw hinge coupling lower lip + rounded chin smoothly (staying cleanly above neck collar!)
                    val belowSlitW = smoothStep(0.002f, -0.022f, dyFromSlit)
                    val jawOvalBell = exp(-((ax / 0.255f).let { it * it }))
                    val jawBottomFade = smoothStep(-0.79f, -0.58f, ly)
                    val jawWeight = (belowSlitW * jawOvalBell * jawBottomFade * neckFade).coerceIn(0f, 1f)

                    // Plush lower-lip roll staying full, continuous, and gently rounded around the bottom of the oval opening
                    val lowerLipPillowW = smoothStep(-0.006f, -0.024f, dyFromSlit) *
                        exp(-(((dyFromSlit + 0.036f) / 0.025f).let { it * it })) * ovalArc *
                        smoothStep(0.42f, 0.56f, lz) * neckFade

                    // Gentle inward corner rounding into natural oval speech/gasp shape
                    val cornerInW = exp(-(((ax - 0.158f) / 0.050f).let { it * it } + ((ly + 0.436f) / 0.056f).let { it * it })) *
                        smoothStep(0.40f, 0.56f, lz) * neckFade

                    val hinged = if (jawWeight > 0.001f) {
                        BlossomFaceHairV4Builder.rotateLocalAroundJawHinge(
                            lx = lx,
                            ly = ly,
                            lz = lz,
                            angleRad = BlossomFaceHairV4Builder.V82_JAW_OPEN_MAX_RAD * jawWeight
                        )
                    } else null
                    val jawDly = if (hinged != null) hinged[1] - ly else 0f
                    val jawDlz = if (hinged != null) hinged[2] - lz else 0f

                    val dlxM = -side * 0.014f * cornerInW
                    val dlyM = 0.022f * upperLiftW + jawDly - 0.008f * slitApertureW * smoothStep(0.006f, -0.012f, dyFromSlit)
                    val dlzM = -0.310f * slitApertureW + jawDlz + 0.012f * upperLiftW + 0.014f * lowerLipPillowW

                    if (abs(dlxM) + abs(dlyM) + abs(dlzM) > 1e-4f || slitApertureW > 0.04f) {
                        val dw = localDeltaToWorld(dlxM, dlyM, dlzM)
                        val dnw = localDeltaToWorld(
                            -side * 0.042f * cornerInW,
                            0.08f * upperLiftW - 0.08f * jawWeight + 0.055f * lowerLipPillowW,
                            -0.18f * slitApertureW
                        )
                        mouthOpenIdxBuf[mouthOpenCount] = i
                        val d = mouthOpenCount * 6
                        mouthOpenDeltaBuf[d] = dw[0]; mouthOpenDeltaBuf[d + 1] = dw[1]; mouthOpenDeltaBuf[d + 2] = dw[2]
                        mouthOpenDeltaBuf[d + 3] = dnw[0]; mouthOpenDeltaBuf[d + 4] = dnw[1]; mouthOpenDeltaBuf[d + 5] = dnw[2]

                        val mIdx = mouthOpenCount * 3
                        val vOff = i * stride
                        val baseMucosa = headMesh.vertexData[vOff + 6]
                        val baseWetness = headMesh.vertexData[vOff + 7]
                        val baseAo = headMesh.vertexData[vOff + 8]
                        mouthOpenBaseMatBuf[mIdx] = baseMucosa
                        mouthOpenBaseMatBuf[mIdx + 1] = baseWetness
                        mouthOpenBaseMatBuf[mIdx + 2] = baseAo
                        // CRITICAL: Only darken vertices strictly inside the deeply recessed oral slit — NEVER the outer lower lip or chin!
                        val strictCavMask = smoothStep(0.32f, 0.72f, slitApertureW) * smoothStep(-0.026f, -0.004f, dyFromSlit)
                        val innerLipWet = (upperLiftW + lowerLipPillowW).coerceIn(0f, 1f) * 0.018f
                        mouthOpenTargetMatBuf[mIdx] = (baseMucosa + 0.22f * strictCavMask).coerceIn(0f, 0.76f)
                        mouthOpenTargetMatBuf[mIdx + 1] = (baseWetness + 0.042f * strictCavMask + innerLipWet).coerceIn(0f, 0.15f)
                        mouthOpenTargetMatBuf[mIdx + 2] = (baseAo * (1f - 0.90f * strictCavMask)).coerceIn(0.06f, 1f)
                        mouthOpenCount++
                    }
                }
            } else if (betaV4MouthAndJaw || useV81Mouth) {
                if (ly in -0.86f..-0.30f && ax < 0.42f && lz > 0.12f) {
                    val lipHalfW = if (useV81Mouth) 0.178f else 0.184f
                    val lipU = (ax / lipHalfW).coerceIn(0f, 1.45f)
                    val lipSpan = smoothStep(1.04f, 0.30f, lipU)
                    val lipPartY = -0.440f + 0.0140f * lipU * lipU
                    val dyFromSlit = ly - lipPartY
                    // Keep submental-to-neck seam smoothly anchored so jaw drops naturally without tearing throat
                    val neckFade = smoothStep(5.54f, 5.72f, wy) * smoothStep(0.14f, 0.34f, lz)

                    // Inner oral aperture recesses cleanly behind the 3D upper/lower teeth & tongue meshes!
                    // For Classic v81, deeper -0.195f pocket guarantees zero head-membrane clipping in front of teeth/tongue!
                    val slitSigma = if (useV81Mouth) 0.0305f else 0.0285f
                    val slitApertureW = exp(-((dyFromSlit / slitSigma).let { it * it })) *
                        smoothStep(0.92f, 0.22f, lipU) * smoothStep(0.46f, 0.56f, lz) * neckFade
                    // Full-thickness upper-lip parting lift & soft eversion (preserves cupid's bow & plump rim)
                    val upperLiftW = smoothStep(0.004f, 0.024f, dyFromSlit) *
                        exp(-(((dyFromSlit - 0.030f) / 0.034f).let { it * it })) * lipSpan *
                        smoothStep(0.42f, 0.56f, lz) * neckFade
                    // True anatomical TMJ hinged mandible & lower-lip rotation around (JAW_PIVOT_Y = -0.14, JAW_PIVOT_Z = 0.08)
                    val belowSlitW = smoothStep(0.002f, -0.026f, dyFromSlit)
                    val jawCheekFade = 1f - smoothStep(0.19f, 0.40f, ax)
                    val jawBottomFade = smoothStep(-0.85f, -0.66f, ly)
                    val jawWeight = (belowSlitW * jawCheekFade * jawBottomFade * neckFade).coerceIn(0f, 1f)
                    val lowerLipPillowW = smoothStep(-0.005f, -0.024f, dyFromSlit) *
                        exp(-(((dyFromSlit + 0.038f) / 0.026f).let { it * it })) * smoothStep(0.92f, 0.30f, lipU) *
                        smoothStep(0.44f, 0.56f, lz) * neckFade
                    // Smooth unpinched mouth-corner rounding as jaw hinges open
                    val cornerInW = exp(-(((ax - 0.168f) / 0.056f).let { it * it } + ((ly + 0.436f) / 0.064f).let { it * it })) *
                        smoothStep(0.40f, 0.54f, lz) * neckFade

                    val hinged = if (jawWeight > 0.001f) {
                        BlossomFaceHairV4Builder.rotateLocalAroundJawHinge(
                            lx = lx,
                            ly = ly,
                            lz = lz,
                            angleRad = BlossomFaceHairV4Builder.JAW_OPEN_MAX_RAD * jawWeight
                        )
                    } else {
                        null
                    }
                    val jawDly = if (hinged != null) hinged[1] - ly else 0f
                    val jawDlz = if (hinged != null) hinged[2] - lz else 0f

                    val dlxM = -side * 0.011f * cornerInW
                    val dlyM = (if (useV81Mouth) 0.022f else 0.020f) * upperLiftW + jawDly -
                        0.012f * slitApertureW * smoothStep(0.008f, -0.014f, dyFromSlit)
                    val recessDepth = if (useV81Mouth) -0.195f else -0.152f
                    val dlzM = recessDepth * slitApertureW + jawDlz +
                        (if (useV81Mouth) 0.016f else 0.014f) * upperLiftW +
                        (if (useV81Mouth) 0.015f else 0.012f) * lowerLipPillowW

                    if (abs(dlxM) + abs(dlyM) + abs(dlzM) > 1e-4f || slitApertureW > 0.04f) {
                        val dw = localDeltaToWorld(dlxM, dlyM, dlzM)
                        val dnw = localDeltaToWorld(
                            -side * 0.04f * cornerInW,
                            0.09f * upperLiftW - 0.11f * jawWeight + 0.06f * lowerLipPillowW,
                            -0.16f * slitApertureW
                        )
                        mouthOpenIdxBuf[mouthOpenCount] = i
                        val d = mouthOpenCount * 6
                        mouthOpenDeltaBuf[d] = dw[0]; mouthOpenDeltaBuf[d + 1] = dw[1]; mouthOpenDeltaBuf[d + 2] = dw[2]
                        mouthOpenDeltaBuf[d + 3] = dnw[0]; mouthOpenDeltaBuf[d + 4] = dnw[1]; mouthOpenDeltaBuf[d + 5] = dnw[2]

                        val mIdx = mouthOpenCount * 3
                        val vOff = i * stride
                        val baseMucosa = headMesh.vertexData[vOff + 6]
                        val baseWetness = headMesh.vertexData[vOff + 7]
                        val baseAo = headMesh.vertexData[vOff + 8]
                        mouthOpenBaseMatBuf[mIdx] = baseMucosa
                        mouthOpenBaseMatBuf[mIdx + 1] = baseWetness
                        mouthOpenBaseMatBuf[mIdx + 2] = baseAo
                        // Deeply shadow the recessed oral cavity wall behind the 3D teeth & tongue while keeping plump satin lip rolls
                        val cavMask = smoothStep(0.12f, 0.56f, slitApertureW)
                        val innerLipWet = (upperLiftW + lowerLipPillowW).coerceIn(0f, 1f) * (if (useV81Mouth) 0.018f else 0.032f)
                        mouthOpenTargetMatBuf[mIdx] = (baseMucosa + 0.26f * cavMask).coerceIn(0f, 0.78f)
                        mouthOpenTargetMatBuf[mIdx + 1] = (baseWetness + 0.050f * cavMask + innerLipWet).coerceIn(0f, 0.18f)
                        mouthOpenTargetMatBuf[mIdx + 2] = (baseAo * (1f - 0.92f * cavMask)).coerceIn(0.05f, 1f)
                        mouthOpenCount++
                    }
                }
            } else if (ly in -0.78f..-0.32f && ax < 0.28f && lz > 0.30f) {
                val lipU = (ax / 0.186f).coerceIn(0f, 1.35f)
                val lipSpan = smoothStep(1.02f, 0.34f, lipU)
                val lipPartY = -0.440f + 0.0140f * lipU * lipU
                val dyFromSlit = ly - lipPartY
                // Stay strictly on the anterior lower face/chin, fading cleanly to 0 before the submental neck seam
                val neckFade = smoothStep(5.58f, 5.72f, wy) * smoothStep(0.30f, 0.46f, lz)

                // Tight inner mucosal opening recessed cleanly BEHIND the preserved thick upper & lower lip rolls
                val slitApertureW = exp(-((dyFromSlit / 0.0270f).let { it * it })) * smoothStep(0.88f, 0.24f, lipU) * neckFade
                // Subtle upper dental arch shelf sitting slightly forward inside the upper third of the recessed opening
                val upperDentalShelf = exp(-(((dyFromSlit - 0.0115f) / 0.0082f).let { it * it })) *
                    smoothStep(0.70f, 0.16f, lipU) * slitApertureW
                // Full-thickness upper-lip parting lift & slight outward vermilion roll (never thins out!)
                val upperLiftW = smoothStep(0.005f, 0.024f, dyFromSlit) *
                    exp(-(((dyFromSlit - 0.032f) / 0.035f).let { it * it })) * lipSpan * neckFade
                // Full-thickness lower-lip pillow preservation & natural mandible/chin downward drop
                val lowerLipRollW = smoothStep(-0.005f, -0.024f, dyFromSlit) *
                    exp(-(((dyFromSlit + 0.038f) / 0.027f).let { it * it })) * smoothStep(0.92f, 0.32f, lipU) * neckFade
                val lowerDropW = smoothStep(-0.004f, -0.024f, dyFromSlit) *
                    exp(-((ax / 0.188f).let { it * it })) *
                    smoothStep(-0.77f, -0.58f, ly) * neckFade
                // Smooth unpinched rounding of mouth corners for a soft lifelike parted-lip gasp/speech shape
                val cornerInW = exp(-(((ax - 0.166f) / 0.058f).let { it * it } + ((ly + 0.435f) / 0.068f).let { it * it })) * neckFade

                val dlxM = -side * 0.0105f * cornerInW
                // Pull the lower inner mucosal wall gently down with the opening jaw so the oral cavity opens cleanly
                val dlyM = 0.024f * upperLiftW - 0.064f * lowerDropW - 0.015f * slitApertureW * smoothStep(0.008f, -0.012f, dyFromSlit)
                val dlzM = -0.094f * slitApertureW + 0.022f * upperDentalShelf +
                    0.016f * upperLiftW + 0.013f * lowerLipRollW - 0.009f * lowerDropW

                if (abs(dlxM) + abs(dlyM) + abs(dlzM) > 1e-4f || slitApertureW > 0.04f) {
                    val dw = localDeltaToWorld(dlxM, dlyM, dlzM)
                    val dnw = localDeltaToWorld(
                        -side * 0.04f * cornerInW,
                        0.10f * upperLiftW - 0.12f * lowerDropW + 0.06f * lowerLipRollW,
                        -0.14f * slitApertureW + 0.08f * upperDentalShelf
                    )
                    mouthOpenIdxBuf[mouthOpenCount] = i
                    val d = mouthOpenCount * 6
                    mouthOpenDeltaBuf[d] = dw[0]; mouthOpenDeltaBuf[d + 1] = dw[1]; mouthOpenDeltaBuf[d + 2] = dw[2]
                    mouthOpenDeltaBuf[d + 3] = dnw[0]; mouthOpenDeltaBuf[d + 4] = dnw[1]; mouthOpenDeltaBuf[d + 5] = dnw[2]

                    val mIdx = mouthOpenCount * 3
                    val vOff = i * stride
                    val baseMucosa = headMesh.vertexData[vOff + 6]
                    val baseWetness = headMesh.vertexData[vOff + 7]
                    val baseAo = headMesh.vertexData[vOff + 8]
                    mouthOpenBaseMatBuf[mIdx] = baseMucosa
                    mouthOpenBaseMatBuf[mIdx + 1] = baseWetness
                    mouthOpenBaseMatBuf[mIdx + 2] = baseAo
                    // Shade deep inner cavity richly dark while keeping wet inner lip rolls & subtle upper dental catchlight
                    val cavMask = smoothStep(0.14f, 0.62f, slitApertureW)
                    val dentalMask = smoothStep(0.28f, 0.78f, upperDentalShelf)
                    val innerLipWet = (upperLiftW + lowerLipRollW).coerceIn(0f, 1f) * 0.028f
                    mouthOpenTargetMatBuf[mIdx] = (baseMucosa + 0.24f * cavMask - 0.34f * dentalMask).coerceIn(0f, 0.74f)
                    mouthOpenTargetMatBuf[mIdx + 1] = (baseWetness + 0.055f * cavMask + innerLipWet).coerceIn(0f, 0.16f)
                    val deepCavAo = baseAo * (1f - 0.88f * cavMask)
                    mouthOpenTargetMatBuf[mIdx + 2] = (deepCavAo + 0.32f * dentalMask * (1f - deepCavAo)).coerceIn(0.08f, 1f)
                    mouthOpenCount++
                }
            }
        }

        // Precompute v27.0 layered hair wisps & blink-synchronized 3D eyelash open/closed rig caches
        val hairWispsRest = if (hairWispsMesh != null) copyPosNorm(hairWispsMesh) else FloatArray(0)
        val lashRest = if (eyelashesMesh != null) copyPosNorm(eyelashesMesh) else FloatArray(0)
        val lashClosed = FloatArray(lashRest.size)
        val lashIsRight = BooleanArray(eyelashesMesh?.vertexCount ?: 0)
        val lashIsUpper = BooleanArray(eyelashesMesh?.vertexCount ?: 0)
        if (eyelashesMesh != null && eyelashesMesh.vertexCount > 0) {
            val lData = eyelashesMesh.vertexData
            val vertsPerStrip = LASH_COLS * LASH_ROWS
            for (stripIdx in 0 until 4) {
                val baseVert = stripIdx * vertsPerStrip
                if (baseVert + vertsPerStrip > eyelashesMesh.vertexCount) break
                val side = if (stripIdx == 1 || stripIdx == 3) 1f else -1f
                val isUpper = stripIdx < 2
                val v84LashRig = useV84Face && !useV4Eyes
                val uMin = if (v84LashRig) (if (isUpper) -0.88f else -0.82f) else (if (isUpper) LASH_UPPER_U_MIN else LASH_LOWER_U_MIN)
                val uMax = if (v84LashRig) (if (isUpper) 0.88f else 0.82f) else (if (isUpper) LASH_UPPER_U_MAX else LASH_LOWER_U_MAX)
                val closedGrid = Array(LASH_ROWS) { Array(LASH_COLS) { FloatArray(3) } }

                for (c in 0 until LASH_COLS) {
                    val u01 = c.toFloat() / (LASH_COLS - 1)
                    val eyeU = uMin + (uMax - uMin) * u01
                    val rootVert = baseVert + c
                    val rs = rootVert * 6
                    val rootLocal = if (v84LashRig) {
                        v84HeadWorldToLocal(lashRest[rs], lashRest[rs + 1], lashRest[rs + 2])
                    } else {
                        headWorldToLocal(lashRest[rs], lashRest[rs + 1], lashRest[rs + 2])
                    }
                    for (r in 0 until LASH_ROWS) {
                        val t = r.toFloat() / (LASH_ROWS - 1)
                        closedGrid[r][c] = evaluateLashPointLocal(
                            side = side,
                            isUpper = isUpper,
                            eyeU = eyeU,
                            t = t,
                            rootLz = rootLocal[2],
                            closedPose = true,
                            betaV4EyesAndEyelids = betaV4EyesAndEyelids,
                            betaV5PortraitFace = betaV5PortraitFace,
                            betaV82EyelidEyeIntegration = useClassicV82Eyelids,
                            betaV83AnatomicalFaceSculpt = useClassicV83Eyelids,
                            betaV84CraniofacialSdf = v84LashRig,
                            v84Original = v84Original,
                            v84RefinedBaseline = v84RefinedBaseline
                        )
                    }
                }

                // Match the strip's exact fixed index-buffer triangle winding so vertex normals always align with CCW faces
                val idxBuf = eyelashesMesh.indexBuffer
                val stripFirstIdx = stripIdx * (LASH_ROWS - 1) * (LASH_COLS - 1) * 6
                val secondVert = idxBuf.get(stripFirstIdx + 1).toInt() and 0xFFFF
                val stripFlipWinding = secondVert != (baseVert + 1)

                for (r in 0 until LASH_ROWS) {
                    val rPrev = (r - 1).coerceAtLeast(0)
                    val rNext = (r + 1).coerceAtMost(LASH_ROWS - 1)
                    for (c in 0 until LASH_COLS) {
                        val cPrev = (c - 1).coerceAtLeast(0)
                        val cNext = (c + 1).coerceAtMost(LASH_COLS - 1)
                        val pL = closedGrid[r][cPrev]; val pR = closedGrid[r][cNext]
                        val pD = closedGrid[rPrev][c]; val pU = closedGrid[rNext][c]
                        val dcx = pR[0] - pL[0]; val dcy = pR[1] - pL[1]; val dcz = pR[2] - pL[2]
                        val drx = pU[0] - pD[0]; val dry = pU[1] - pD[1]; val drz = pU[2] - pD[2]
                        var nx = dcy * drz - dcz * dry
                        var ny = dcz * drx - dcx * drz
                        var nz = dcx * dry - dcy * drx
                        if (stripFlipWinding) {
                            nx = -nx; ny = -ny; nz = -nz
                        }
                        val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                        nx /= nLen; ny /= nLen; nz /= nLen

                        val vIdx = baseVert + r * LASH_COLS + c
                        val pt = closedGrid[r][c]
                        val wPt = if (v84LashRig) {
                            v84HeadLocalToWorld(pt[0], pt[1], pt[2])
                        } else {
                            headLocalToWorld(pt[0], pt[1], pt[2])
                        }
                        val wN = headNormalToWorld(nx, ny, nz)
                        val d = vIdx * 6
                        lashClosed[d] = wPt[0]; lashClosed[d + 1] = wPt[1]; lashClosed[d + 2] = wPt[2]
                        lashClosed[d + 3] = wN[0]; lashClosed[d + 4] = wN[1]; lashClosed[d + 5] = wN[2]
                        lashIsRight[vIdx] = side > 0f
                        lashIsUpper[vIdx] = lData[vIdx * stride + 9] > 0.5f
                    }
                }
            }
        }

        // Precompute smooth parametric 3D eyelid rims open/closed poses & 3D mouth interior rest/hinged-open poses
        val eyelidRimsRest = if (eyelidRimsMesh != null && useEyelidRims) {
            copyPosNorm(eyelidRimsMesh)
        } else FloatArray(0)
        val (eyelidRimsClosed, eyelidRimsIsRight, eyelidRimsIsUpper) = if (eyelidRimsMesh != null && useEyelidRims) {
            if (betaV5PortraitFace) {
                BlossomFaceHairV5Builder.buildV5EyelidRimsClosedPose(eyelidRimsMesh)
            } else if (useV84Face && !useV4Eyes && v84Original) {
                BlossomCraniofacialV84OriginalFeaturesBuilder.buildV84EyelidWaterlineClosedPose(eyelidRimsMesh)
            } else if (useV84Face && !useV4Eyes) {
                BlossomCraniofacialV84FeaturesBuilder.buildV84EyelidWaterlineClosedPose(eyelidRimsMesh, refinedBaseline = v84RefinedBaseline)
            } else if (useClassicV81Eyelids) {
                BlossomFaceHairV4Builder.buildEyelidRimsClosedPose(
                    eyelidRimsMesh = eyelidRimsMesh,
                    eyeCenterZ = BlossomFaceHairV4Builder.CLASSIC_EYE_CENTER_Z,
                    eyeRadius = BlossomFaceHairV4Builder.CLASSIC_EYE_RADIUS,
                    v81RefinedWrap = true,
                    v82Seamless = useClassicV82Eyelids,
                    v83Anatomical = useClassicV83Eyelids
                )
            } else {
                BlossomFaceHairV4Builder.buildEyelidRimsClosedPose(eyelidRimsMesh)
            }
        } else Triple(FloatArray(0), BooleanArray(0), BooleanArray(0))

        val mouthIntRest = if (mouthInteriorMesh != null && useMouthInterior) {
            copyPosNorm(mouthInteriorMesh)
        } else FloatArray(0)
        val mouthIntOpen = if (mouthInteriorMesh != null && useMouthInterior && mouthInteriorJawWeights.size == mouthInteriorMesh.vertexCount) {
            if (betaV5PortraitFace) {
                BlossomFaceHairV5Builder.buildV5MouthInteriorOpenPose(mouthInteriorMesh, mouthInteriorJawWeights)
            } else if (useV84Face && !useV4Mouth) {
                BlossomCraniofacialV84FeaturesBuilder.buildV84MouthInteriorOpenPose(mouthInteriorMesh, mouthInteriorJawWeights)
            } else {
                BlossomFaceHairV4Builder.buildMouthInteriorOpenPose(
                    mouthMesh = mouthInteriorMesh,
                    jawWeights = mouthInteriorJawWeights,
                    v82IntegratedMouth = useV82Mouth,
                    v83AlignedMouth = useV83Face
                )
            }
        } else FloatArray(0)

        return HeadRigCache(
            headRestPosNorm = headRest,
            eyesRestPosNorm = copyPosNorm(eyesMesh),
            hairRestPosNorm = copyPosNorm(hairMesh),
            neckBodyIndices = neckIndices,
            neckRestPosNorm = neckRest,
            neckWeights = neckWeights,
            blinkVertIndices = blinkIdxBuf.copyOf(blinkCount),
            blinkClosedPosNorm = blinkPosBuf.copyOf(blinkCount * 6),
            blinkVertIsRight = blinkRightBuf.copyOf(blinkCount),
            smileMorphIndices = smileIdxBuf.copyOf(smileCount),
            smileMorphDeltaPosNorm = smileDeltaBuf.copyOf(smileCount * 6),
            browMorphIndices = browIdxBuf.copyOf(browCount),
            browMorphDeltaPosNorm = browDeltaBuf.copyOf(browCount * 6),
            lipSoftMorphIndices = lipSoftIdxBuf.copyOf(lipSoftCount),
            lipSoftMorphDeltaPosNorm = lipSoftDeltaBuf.copyOf(lipSoftCount * 6),
            upperLidLiftIndices = lidLiftIdxBuf.copyOf(lidLiftCount),
            upperLidLiftIsRight = lidLiftRightBuf.copyOf(lidLiftCount),
            upperLidLiftDeltaPosNorm = lidLiftDeltaBuf.copyOf(lidLiftCount * 6),
            swallowJawIndices = swallowJawIdxBuf.copyOf(swallowJawCount),
            swallowJawDeltaPosNorm = swallowJawDeltaBuf.copyOf(swallowJawCount * 6),
            nostrilMorphIndices = nostrilIdxBuf.copyOf(nostrilCount),
            nostrilMorphDeltaPosNorm = nostrilDeltaBuf.copyOf(nostrilCount * 6),
            throatNeckLocalIndices = throatLocalIdxBuf.copyOf(throatCount),
            throatNeckY = throatYBuf.copyOf(throatCount),
            throatNeckWeights = throatWBuf.copyOf(throatCount),
            mouthOpenIndices = mouthOpenIdxBuf.copyOf(mouthOpenCount),
            mouthOpenDeltaPosNorm = mouthOpenDeltaBuf.copyOf(mouthOpenCount * 6),
            mouthOpenBaseMat = mouthOpenBaseMatBuf.copyOf(mouthOpenCount * 3),
            mouthOpenTargetMat = mouthOpenTargetMatBuf.copyOf(mouthOpenCount * 3),
            hairWispsRestPosNorm = hairWispsRest,
            lashRestPosNorm = lashRest,
            lashClosedPosNorm = lashClosed,
            lashVertIsRight = lashIsRight,
            lashVertIsUpper = lashIsUpper,
            useV4EyesAndEyelids = useEyelidRims,
            useV4MouthAndJaw = useMouthInterior,
            eyelidRimsRestPosNorm = eyelidRimsRest,
            eyelidRimsClosedPosNorm = eyelidRimsClosed,
            eyelidRimsIsRight = eyelidRimsIsRight,
            eyelidRimsIsUpper = eyelidRimsIsUpper,
            mouthInteriorRestPosNorm = mouthIntRest,
            mouthInteriorOpenPosNorm = mouthIntOpen,
            useV5PortraitFace = betaV5PortraitFace,
            useV84CraniofacialSdf = useV84Face && !useV4Eyes,
            mouthOpenSlitDeltaPos = if (useV83Face && !useV84Face) mouthOpenSlitDeltaBuf.copyOf(mouthOpenCount * 3) else FloatArray(0),
            headCervicalRotWeights = if (betaV84CraniofacialSdf && v84HeadCervicalWeights.size == headMesh.vertexCount) {
                v84HeadCervicalWeights
            } else FloatArray(0),
            blinkIsSocketRecessed = if (useV84Face) blinkSocketRecessedBuf.copyOf(blinkCount) else BooleanArray(0),
            blinkHorizWeights = if (useV84Face) blinkHorizWBuf.copyOf(blinkCount) else FloatArray(0)
        )
    }

    /**
     * Computes the exact column-major 4x4 inverse rigid head rotation matrix matching [applyHeadTurn]
     * so GPU fragment-space procedural facial & hair textures (freckles, lip micro-texture, brow hairs,
     * hairline shadow, hair strand fibers & scalp part) remain 100% locked to Blossom's moving head.
     */
    fun computeInverseHeadMatrix(
        headTurn: Float,
        headPitch: Float = 0f,
        headRollOffset: Float = 0f,
        outMat4: FloatArray,
        useV84Pivot: Boolean = false
    ) {
        val turn = headTurn.coerceIn(-1f, 1f)
        val pitch = headPitch.coerceIn(-1f, 1f)
        val rollExtra = headRollOffset.coerceIn(-0.12f, 0.12f)
        if (abs(turn) < 1e-4f && abs(pitch) < 1e-4f && abs(rollExtra) < 1e-4f) {
            outMat4[0] = 1f; outMat4[1] = 0f; outMat4[2] = 0f; outMat4[3] = 0f
            outMat4[4] = 0f; outMat4[5] = 1f; outMat4[6] = 0f; outMat4[7] = 0f
            outMat4[8] = 0f; outMat4[9] = 0f; outMat4[10] = 1f; outMat4[11] = 0f
            outMat4[12] = 0f; outMat4[13] = 0f; outMat4[14] = 0f; outMat4[15] = 1f
            return
        }
        val pivotY = if (useV84Pivot) V84_HEAD_CENTER_Y - 0.42f else HEAD_CENTER_Y - 0.18f
        val pivotZ = if (useV84Pivot) {
            BlossomCraniofacialV84Builder.neckAxisZAt(pivotY) + 0.04f
        } else {
            HEAD_CENTER_Z - 0.22f
        }
        val fullPitch = if (pitch >= 0f) pitch * 0.21f else pitch * 0.34f
        val fullYaw = turn * 0.488f
        val fullRoll = -turn * 0.068f + rollExtra

        // Forward rotation is R = Rz(fullRoll) * Ry(fullYaw) * Rx(fullPitch).
        // Exact inverse rotation is R^-1 = Rx(-fullPitch) * Ry(-fullYaw) * Rz(-fullRoll).
        val cp = cos(-fullPitch); val sp = sin(-fullPitch)
        val cy = cos(-fullYaw); val sy = sin(-fullYaw)
        val cr = cos(-fullRoll); val sr = sin(-fullRoll)

        fun applyInvRot(vx: Float, vy: Float, vz: Float, colOffset: Int) {
            // 1. Rz(-roll)
            val x1 = vx * cr - vy * sr
            val y1 = vx * sr + vy * cr
            val z1 = vz
            // 2. Ry(-yaw)
            val x0 = x1 * cy + z1 * sy
            val y0 = y1
            val z0 = -x1 * sy + z1 * cy
            // 3. Rx(-pitch)
            val rx = x0
            val ry = y0 * cp - z0 * sp
            val rz = y0 * sp + z0 * cp
            outMat4[colOffset] = rx
            outMat4[colOffset + 1] = ry
            outMat4[colOffset + 2] = rz
            outMat4[colOffset + 3] = 0f
        }

        applyInvRot(1f, 0f, 0f, 0)
        applyInvRot(0f, 1f, 0f, 4)
        applyInvRot(0f, 0f, 1f, 8)
        // Translation column: pivot - R^-1 * pivot (pivotX = 0)
        val rpX = outMat4[4] * pivotY + outMat4[8] * pivotZ
        val rpY = outMat4[5] * pivotY + outMat4[9] * pivotZ
        val rpZ = outMat4[6] * pivotY + outMat4[10] * pivotZ
        outMat4[12] = -rpX
        outMat4[13] = pivotY - rpY
        outMat4[14] = pivotZ - rpZ
        outMat4[15] = 1f
    }

    /**
     * Smoothly rotates Blossom's head, eyes, layered hair, and upper neck side-to-side (`headTurn` in `-1f..+1f`),
     * nods gently downward (`headPitch` in `0f..1f` -> 0..12 deg chin-tuck nod), smoothly blinks upper eyelids
     * (`eyeBlink` in `0f..1f`), and optionally applies Lifelike Beta eye microsaccades (`eyeGazeX/Y`), subtle
     * pillow roll (`headRollOffset`), and delicate facial micro-expressions (`faceWarmth`, `faceBrow`, `faceLipSoft`).
     */
    fun applyHeadTurn(
        bodyMesh: DynamicGlMesh,
        headMesh: DynamicGlMesh,
        eyesMesh: DynamicGlMesh,
        hairMesh: DynamicGlMesh,
        cache: HeadRigCache,
        headTurn: Float,
        headPitch: Float = 0f,
        eyeBlink: Float = 0f,
        eyeGazeX: Float = 0f,
        eyeGazeY: Float = 0f,
        headRollOffset: Float = 0f,
        faceWarmth: Float = 0f,
        faceBrow: Float = 0f,
        faceLipSoft: Float = 0f,
        eyeBlinkRightOffset: Float = 0f,
        eyelidGazeTrack: Float = 0f,
        swallowPhase: Float = 0f,
        nostrilBreath: Float = 0f,
        mouthOpen: Float = 0f,
        hairWispsMesh: DynamicGlMesh? = null,
        eyelashesMesh: DynamicGlMesh? = null,
        eyelidRimsMesh: DynamicGlMesh? = null,
        mouthInteriorMesh: DynamicGlMesh? = null,
        softRestingEyes: Boolean = false,
        commitBody: Boolean = true,
        hairSwayX: Float = 0f,
        hairSwayY: Float = 0f
    ) {
        val turn = headTurn.coerceIn(-1f, 1f)
        val pitch = headPitch.coerceIn(-1f, 1f)
        val swayX = hairSwayX.coerceIn(-0.40f, 0.40f)
        val swayY = hairSwayY.coerceIn(-0.40f, 0.40f)
        val gazeX = eyeGazeX.coerceIn(-1f, 1f)
        val gazeY = eyeGazeY.coerceIn(-1f, 1f)
        val lidTrackW = eyelidGazeTrack.coerceIn(0f, 1f)
        val (effBlinkL, effBlinkR) = BlossomBlinkController.computeEffectiveEyeBlinks(
            eyeBlink = eyeBlink,
            eyeBlinkRightOffset = eyeBlinkRightOffset,
            eyeGazeY = gazeY,
            eyelidGazeTrack = lidTrackW,
            softRestingEyes = softRestingEyes,
            useV84CraniofacialSdf = cache.useV84CraniofacialSdf
        )
        val upTrackLift = if (lidTrackW > 1e-4f && gazeY > 0f) {
            (gazeY * 0.90f * lidTrackW).coerceIn(0f, 1f)
        } else {
            0f
        }
        val rollExtra = headRollOffset.coerceIn(-0.12f, 0.12f)
        val warmth = faceWarmth.coerceIn(0f, 1f)
        val brow = faceBrow.coerceIn(-1f, 1f)
        val lipSoft = faceLipSoft.coerceIn(0f, 1f)
        val swallowP = swallowPhase.coerceIn(0f, 1f)
        val hasSwallow = swallowP > 0.001f && swallowP < 0.999f
        val swallowJawW = if (hasSwallow) {
            sin(smoothStep(0.04f, 0.62f, swallowP) * PI.toFloat()) * 0.85f
        } else {
            0f
        }
        val nostrilW = nostrilBreath.coerceIn(0f, 1f)
        val mouthOpenW = mouthOpen.coerceIn(0f, 1f)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val activeHeadScale = if (cache.useV84CraniofacialSdf) V84_HEAD_SCALE else HEAD_SCALE
        val activeHeadCy = if (cache.useV84CraniofacialSdf) V84_HEAD_CENTER_Y else HEAD_CENTER_Y
        val activeHeadCz = if (cache.useV84CraniofacialSdf) V84_HEAD_CENTER_Z else HEAD_CENTER_Z
        // For v84, anchor head-turn pivot directly on the anatomical atlanto-occipital cervical spine axis
        // so yaw twists the neck cleanly in place without pendulum swing and pitch/roll bend naturally.
        val pivotY = if (cache.useV84CraniofacialSdf) V84_HEAD_CENTER_Y - 0.42f else HEAD_CENTER_Y - 0.18f
        val pivotZ = if (cache.useV84CraniofacialSdf) {
            BlossomCraniofacialV84Builder.neckAxisZAt(pivotY) + 0.04f
        } else {
            HEAD_CENTER_Z - 0.22f
        }

        // Per-submesh dirty checks: idle blinks, saccades, nostril flare & mouth morphs skip untouched hair & body VBOs
        val needMouthMat = cache.mouthMatDirty || mouthOpenW != cache.lastMouthMatOpenW
        val needHead = cache.headDirty || needMouthMat ||
            turn != cache.lastHeadTurn || pitch != cache.lastHeadPitch || rollExtra != cache.lastHeadRoll ||
            effBlinkL != cache.lastHeadBlinkL || effBlinkR != cache.lastHeadBlinkR ||
            upTrackLift != cache.lastHeadUpLift || warmth != cache.lastHeadWarmth ||
            brow != cache.lastHeadBrow || lipSoft != cache.lastHeadLipSoft ||
            swallowJawW != cache.lastHeadSwallowJaw || nostrilW != cache.lastHeadNostril ||
            mouthOpenW != cache.lastHeadMouthOpen
        val needEyes = cache.eyesDirty ||
            turn != cache.lastEyesTurn || pitch != cache.lastEyesPitch || rollExtra != cache.lastEyesRoll ||
            gazeX != cache.lastEyesGazeX || gazeY != cache.lastEyesGazeY
        val hasLashes = eyelashesMesh != null && cache.lashRestPosNorm.isNotEmpty()
        val needLashes = hasLashes && (
            cache.lashesDirty ||
                turn != cache.lastLashTurn || pitch != cache.lastLashPitch || rollExtra != cache.lastLashRoll ||
                effBlinkL != cache.lastLashBlinkL || effBlinkR != cache.lastLashBlinkR ||
                upTrackLift != cache.lastLashUpLift
            )
        val hasEyelidRims = eyelidRimsMesh != null && cache.eyelidRimsRestPosNorm.isNotEmpty()
        val needEyelidRims = hasEyelidRims && (
            cache.eyelidRimsDirty ||
                turn != cache.lastRimTurn || pitch != cache.lastRimPitch || rollExtra != cache.lastRimRoll ||
                effBlinkL != cache.lastRimBlinkL || effBlinkR != cache.lastRimBlinkR ||
                upTrackLift != cache.lastRimUpLift
            )
        val hasMouthInterior = mouthInteriorMesh != null && cache.mouthInteriorRestPosNorm.isNotEmpty()
        val needMouthInterior = hasMouthInterior && (
            cache.mouthInteriorDirty ||
                turn != cache.lastMouthIntTurn || pitch != cache.lastMouthIntPitch || rollExtra != cache.lastMouthIntRoll ||
                mouthOpenW != cache.lastMouthIntOpen
            )
        val needHair = cache.hairDirty ||
            turn != cache.lastHairTurn || pitch != cache.lastHairPitch || rollExtra != cache.lastHairRoll ||
            swayX != cache.lastHairSwayX || swayY != cache.lastHairSwayY
        val needNeck = cache.neckDirty ||
            turn != cache.lastNeckTurn || pitch != cache.lastNeckPitch || rollExtra != cache.lastNeckRoll ||
            swallowP != cache.lastNeckSwallowP

        cache.lastCallModifiedBody = needNeck
        if (!needHead && !needEyes && !needLashes && !needEyelidRims && !needMouthInterior && !needHair && !needNeck) {
            return
        }

        // Update oral-cavity shading materials cleanly (restored bit-identically when mouthOpenW == 0f)
        if (needMouthMat && cache.mouthOpenIndices.isNotEmpty()) {
            val hData = headMesh.vertexData
            val mIdx = cache.mouthOpenIndices
            val mBase = cache.mouthOpenBaseMat
            val mTgt = cache.mouthOpenTargetMat
            for (k in mIdx.indices) {
                val dst = mIdx[k] * stride
                val m = k * 3
                hData[dst + 6] = mBase[m] + (mTgt[m] - mBase[m]) * mouthOpenW
                hData[dst + 7] = mBase[m + 1] + (mTgt[m + 1] - mBase[m + 1]) * mouthOpenW
                hData[dst + 8] = mBase[m + 2] + (mTgt[m + 2] - mBase[m + 2]) * mouthOpenW
            }
        }
        cache.mouthMatDirty = false
        cache.lastMouthMatOpenW = mouthOpenW

        val hasFacialMorph = warmth > 1e-4f || abs(brow) > 1e-4f || lipSoft > 1e-4f ||
            swallowJawW > 1e-4f || nostrilW > 1e-4f || mouthOpenW > 1e-4f
        val hasBlink = (effBlinkL > 1e-4f || effBlinkR > 1e-4f) && cache.blinkVertIndices.isNotEmpty()
        val hasLidLift = upTrackLift > 1e-4f && cache.upperLidLiftIndices.isNotEmpty()

        var currMorphMask = 0
        if (warmth > 1e-4f && cache.smileMorphIndices.isNotEmpty()) currMorphMask = currMorphMask or 1
        if (abs(brow) > 1e-4f && cache.browMorphIndices.isNotEmpty()) currMorphMask = currMorphMask or 2
        if (lipSoft > 1e-4f && cache.lipSoftMorphIndices.isNotEmpty()) currMorphMask = currMorphMask or 4
        if (swallowJawW > 1e-4f && cache.swallowJawIndices.isNotEmpty()) currMorphMask = currMorphMask or 8
        if (nostrilW > 1e-4f && cache.nostrilMorphIndices.isNotEmpty()) currMorphMask = currMorphMask or 16
        if (mouthOpenW > 1e-4f && cache.mouthOpenIndices.isNotEmpty()) currMorphMask = currMorphMask or 32
        if (hasLidLift) currMorphMask = currMorphMask or 64
        if (hasBlink) currMorphMask = currMorphMask or 128

        val headPoseUnchanged = !cache.headDirty &&
            turn == cache.lastHeadTurn && pitch == cache.lastHeadPitch && rollExtra == cache.lastHeadRoll
        val useSparseHeadUpdate = needHead && headPoseUnchanged && cache.headRestPosNorm.isNotEmpty()
        var sparseDirtyCount = 0

        // Build rest-space head buffer with live eyelid blink, tracking & optional Lifelike micro-expressions
        val headWork = if (useSparseHeadUpdate) {
            val buf = cache.headWorkScratch
            val rest = cache.headRestPosNorm
            val dirtyMask = cache.headSparseDirtyMask
            val dirtyList = cache.headSparseDirtyList
            val unionMask = cache.lastHeadMorphMask or currMorphMask
            fun collectDirty(indices: IntArray) {
                for (k in indices.indices) {
                    val vIdx = indices[k]
                    if (vIdx < dirtyMask.size && !dirtyMask[vIdx]) {
                        dirtyMask[vIdx] = true
                        dirtyList[sparseDirtyCount++] = vIdx
                    }
                }
            }
            if ((unionMask and 1) != 0) collectDirty(cache.smileMorphIndices)
            if ((unionMask and 2) != 0) collectDirty(cache.browMorphIndices)
            if ((unionMask and 4) != 0) collectDirty(cache.lipSoftMorphIndices)
            if ((unionMask and 8) != 0) collectDirty(cache.swallowJawIndices)
            if ((unionMask and 16) != 0) collectDirty(cache.nostrilMorphIndices)
            if ((unionMask and 32) != 0 || needMouthMat) collectDirty(cache.mouthOpenIndices)
            if ((unionMask and 64) != 0) collectDirty(cache.upperLidLiftIndices)
            if ((unionMask and 128) != 0) collectDirty(cache.blinkVertIndices)

            // Reset ONLY the affected vertices from headRestPosNorm instead of copying all ~231k floats
            for (k in 0 until sparseDirtyCount) {
                val h = dirtyList[k] * 6
                buf[h] = rest[h]; buf[h + 1] = rest[h + 1]; buf[h + 2] = rest[h + 2]
                buf[h + 3] = rest[h + 3]; buf[h + 4] = rest[h + 4]; buf[h + 5] = rest[h + 5]
            }
            if (hasFacialMorph) {
                fun applySparseMorph(indices: IntArray, deltas: FloatArray, weight: Float) {
                    if (abs(weight) <= 1e-4f || indices.isEmpty()) return
                    for (k in indices.indices) {
                        val h = indices[k] * 6
                        val d = k * 6
                        buf[h] += deltas[d] * weight
                        buf[h + 1] += deltas[d + 1] * weight
                        buf[h + 2] += deltas[d + 2] * weight
                        val nx = buf[h + 3] + deltas[d + 3] * weight
                        val ny = buf[h + 4] + deltas[d + 4] * weight
                        val nz = buf[h + 5] + deltas[d + 5] * weight
                        val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                        buf[h + 3] = nx / nLen
                        buf[h + 4] = ny / nLen
                        buf[h + 5] = nz / nLen
                    }
                }
                applySparseMorph(cache.smileMorphIndices, cache.smileMorphDeltaPosNorm, warmth)
                applySparseMorph(cache.browMorphIndices, cache.browMorphDeltaPosNorm, brow)
                applySparseMorph(cache.lipSoftMorphIndices, cache.lipSoftMorphDeltaPosNorm, lipSoft)
                applySparseMorph(cache.swallowJawIndices, cache.swallowJawDeltaPosNorm, swallowJawW)
                applySparseMorph(cache.nostrilMorphIndices, cache.nostrilMorphDeltaPosNorm, nostrilW)
                applySparseMorph(cache.mouthOpenIndices, cache.mouthOpenDeltaPosNorm, mouthOpenW)
                if (mouthOpenW > 1e-4f && cache.mouthOpenSlitDeltaPos.isNotEmpty()) {
                    val slitW = smoothStep(0f, 0.30f, mouthOpenW)
                    val mIdx = cache.mouthOpenIndices
                    val sDelta = cache.mouthOpenSlitDeltaPos
                    for (k in mIdx.indices) {
                        val h = mIdx[k] * 6
                        val s3 = k * 3
                        buf[h] += sDelta[s3] * slitW
                        buf[h + 1] += sDelta[s3 + 1] * slitW
                        buf[h + 2] += sDelta[s3 + 2] * slitW
                    }
                }
            }
            if (hasLidLift) {
                val lIdx = cache.upperLidLiftIndices
                val lRight = cache.upperLidLiftIsRight
                val lDelta = cache.upperLidLiftDeltaPosNorm
                for (k in lIdx.indices) {
                    val sideBlink = if (lRight[k]) effBlinkR else effBlinkL
                    val w = upTrackLift * (1f - sideBlink)
                    if (w <= 1e-4f) continue
                    val h = lIdx[k] * 6
                    val d = k * 6
                    buf[h] += lDelta[d] * w
                    buf[h + 1] += lDelta[d + 1] * w
                    buf[h + 2] += lDelta[d + 2] * w
                    val nx = buf[h + 3] + lDelta[d + 3] * w
                    val ny = buf[h + 4] + lDelta[d + 4] * w
                    val nz = buf[h + 5] + lDelta[d + 5] * w
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                    buf[h + 3] = nx / nLen
                    buf[h + 4] = ny / nLen
                    buf[h + 5] = nz / nLen
                }
            }
            if (hasBlink) {
                val bIdx = cache.blinkVertIndices
                val bRight = cache.blinkVertIsRight
                val bClosed = cache.blinkClosedPosNorm
                val isV84Blink = cache.useV84CraniofacialSdf && cache.blinkIsSocketRecessed.size == bIdx.size
                val bRecessed = cache.blinkIsSocketRecessed
                val bHorizW = cache.blinkHorizWeights
                val v84EyeCxAbs = BlossomCraniofacialV84Builder.EYE_CENTER_X
                val v84EyeCy = BlossomCraniofacialV84Builder.EYE_CENTER_Y
                val v84EyeCz = BlossomCraniofacialV84Builder.EYE_CENTER_Z
                val v84EyeR = BlossomCraniofacialV84Builder.EYE_RADIUS
                val arcScaleZ = 0.0062f * activeHeadScale
                val arcWy = -arcScaleZ * SIN_PITCH
                val arcWz = arcScaleZ * COS_PITCH
                for (k in bIdx.indices) {
                    val vBlink = if (bRight[k]) effBlinkR else effBlinkL
                    if (vBlink <= 1e-4f) continue
                    val h = bIdx[k] * 6
                    val b = k * 6
                    if (isV84Blink && bRecessed[k]) {
                        buf[h] = buf[h] + (bClosed[b] - buf[h]) * vBlink
                        buf[h + 1] = buf[h + 1] + (bClosed[b + 1] - buf[h + 1]) * vBlink
                        buf[h + 2] = buf[h + 2] + (bClosed[b + 2] - buf[h + 2]) * vBlink
                    } else {
                        val dyTravel = abs(bClosed[b + 1] - buf[h + 1]) + abs(bClosed[b + 2] - buf[h + 2])
                        val arcW = (4f * vBlink * (1f - vBlink)) * (dyTravel / (0.048f * activeHeadScale)).coerceIn(0f, 1f)
                        var wx = buf[h] + (bClosed[b] - buf[h]) * vBlink
                        var wy = buf[h + 1] + (bClosed[b + 1] - buf[h + 1]) * vBlink + arcWy * arcW
                        var wz = buf[h + 2] + (bClosed[b + 2] - buf[h + 2]) * vBlink + arcWz * arcW
                        if (isV84Blink && dyTravel > 0.004f) {
                            val side = if (bRight[k]) 1f else -1f
                            val hw = bHorizW[k]
                            val dyL = wy - activeHeadCy
                            val dzL = wz - activeHeadCz
                            val lx = wx / activeHeadScale
                            val ly = (dyL * COS_PITCH + dzL * SIN_PITCH) / activeHeadScale
                            var lz = (-dyL * SIN_PITCH + dzL * COS_PITCH) / activeHeadScale
                            val dxE = lx - side * v84EyeCxAbs
                            val dyE = ly - v84EyeCy
                            val rad2 = dxE * dxE + dyE * dyE
                            val clearR = v84EyeR + 0.0080f + 0.0068f * hw * vBlink
                            if (rad2 < clearR * clearR && lz > v84EyeCz) {
                                val minLz = v84EyeCz + sqrt(clearR * clearR - rad2)
                                if (lz < minLz) {
                                    lz = lz + (minLz - lz) * hw
                                    val sxW = lx * activeHeadScale
                                    val syW = ly * activeHeadScale
                                    val szW = lz * activeHeadScale
                                    wx = sxW
                                    wy = activeHeadCy + syW * COS_PITCH - szW * SIN_PITCH
                                    wz = activeHeadCz + syW * SIN_PITCH + szW * COS_PITCH
                                }
                            }
                        }
                        buf[h] = wx
                        buf[h + 1] = wy
                        buf[h + 2] = wz
                    }
                    val nx = buf[h + 3] + (bClosed[b + 3] - buf[h + 3]) * vBlink
                    val ny = buf[h + 4] + (bClosed[b + 4] - buf[h + 4]) * vBlink
                    val nz = buf[h + 5] + (bClosed[b + 5] - buf[h + 5]) * vBlink
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                    buf[h + 3] = nx / nLen
                    buf[h + 4] = ny / nLen
                    buf[h + 5] = nz / nLen
                }
            }
            buf
        } else if (needHead && (hasBlink || hasLidLift || hasFacialMorph)) {
            val buf = cache.headWorkScratch
            System.arraycopy(cache.headRestPosNorm, 0, buf, 0, buf.size)
            if (hasFacialMorph) {
                fun applySparseMorph(indices: IntArray, deltas: FloatArray, weight: Float) {
                    if (abs(weight) <= 1e-4f || indices.isEmpty()) return
                    for (k in indices.indices) {
                        val h = indices[k] * 6
                        val d = k * 6
                        buf[h] += deltas[d] * weight
                        buf[h + 1] += deltas[d + 1] * weight
                        buf[h + 2] += deltas[d + 2] * weight
                        val nx = buf[h + 3] + deltas[d + 3] * weight
                        val ny = buf[h + 4] + deltas[d + 4] * weight
                        val nz = buf[h + 5] + deltas[d + 5] * weight
                        val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                        buf[h + 3] = nx / nLen
                        buf[h + 4] = ny / nLen
                        buf[h + 5] = nz / nLen
                    }
                }
                applySparseMorph(cache.smileMorphIndices, cache.smileMorphDeltaPosNorm, warmth)
                applySparseMorph(cache.browMorphIndices, cache.browMorphDeltaPosNorm, brow)
                applySparseMorph(cache.lipSoftMorphIndices, cache.lipSoftMorphDeltaPosNorm, lipSoft)
                applySparseMorph(cache.swallowJawIndices, cache.swallowJawDeltaPosNorm, swallowJawW)
                applySparseMorph(cache.nostrilMorphIndices, cache.nostrilMorphDeltaPosNorm, nostrilW)
                applySparseMorph(cache.mouthOpenIndices, cache.mouthOpenDeltaPosNorm, mouthOpenW)
                if (mouthOpenW > 1e-4f && cache.mouthOpenSlitDeltaPos.isNotEmpty()) {
                    // Fast ease-out Z-recess clears the thin inner mouth slit behind upper teeth immediately as lips part
                    val slitW = smoothStep(0f, 0.30f, mouthOpenW)
                    val mIdx = cache.mouthOpenIndices
                    val sDelta = cache.mouthOpenSlitDeltaPos
                    for (k in mIdx.indices) {
                        val h = mIdx[k] * 6
                        val s3 = k * 3
                        buf[h] += sDelta[s3] * slitW
                        buf[h + 1] += sDelta[s3 + 1] * slitW
                        buf[h + 2] += sDelta[s3 + 2] * slitW
                    }
                }
            }
            if (hasLidLift) {
                val lIdx = cache.upperLidLiftIndices
                val lRight = cache.upperLidLiftIsRight
                val lDelta = cache.upperLidLiftDeltaPosNorm
                for (k in lIdx.indices) {
                    val sideBlink = if (lRight[k]) effBlinkR else effBlinkL
                    val w = upTrackLift * (1f - sideBlink)
                    if (w <= 1e-4f) continue
                    val h = lIdx[k] * 6
                    val d = k * 6
                    buf[h] += lDelta[d] * w
                    buf[h + 1] += lDelta[d + 1] * w
                    buf[h + 2] += lDelta[d + 2] * w
                    val nx = buf[h + 3] + lDelta[d + 3] * w
                    val ny = buf[h + 4] + lDelta[d + 4] * w
                    val nz = buf[h + 5] + lDelta[d + 5] * w
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                    buf[h + 3] = nx / nLen
                    buf[h + 4] = ny / nLen
                    buf[h + 5] = nz / nLen
                }
            }
            if (hasBlink) {
                val bIdx = cache.blinkVertIndices
                val bRight = cache.blinkVertIsRight
                val bClosed = cache.blinkClosedPosNorm
                val isV84Blink = cache.useV84CraniofacialSdf && cache.blinkIsSocketRecessed.size == bIdx.size
                val bRecessed = cache.blinkIsSocketRecessed
                val bHorizW = cache.blinkHorizWeights
                val v84EyeCxAbs = BlossomCraniofacialV84Builder.EYE_CENTER_X
                val v84EyeCy = BlossomCraniofacialV84Builder.EYE_CENTER_Y
                val v84EyeCz = BlossomCraniofacialV84Builder.EYE_CENTER_Z
                val v84EyeR = BlossomCraniofacialV84Builder.EYE_RADIUS
                // v74.0 Smooth spherical-arc chord lift during partial blink/wink (0 at open=0 & closed=1; prevents inward lid collapse over cornea!)
                val arcScaleZ = 0.0062f * activeHeadScale
                val arcWy = -arcScaleZ * SIN_PITCH
                val arcWz = arcScaleZ * COS_PITCH
                for (k in bIdx.indices) {
                    val vBlink = if (bRight[k]) effBlinkR else effBlinkL
                    if (vBlink <= 1e-4f) continue
                    val h = bIdx[k] * 6
                    val b = k * 6
                    if (isV84Blink && bRecessed[k]) {
                        // Recessed eye-socket vertices stay strictly behind the eyeball at every blink fraction (zero +Z chord arc!)
                        buf[h] = buf[h] + (bClosed[b] - buf[h]) * vBlink
                        buf[h + 1] = buf[h + 1] + (bClosed[b + 1] - buf[h + 1]) * vBlink
                        buf[h + 2] = buf[h + 2] + (bClosed[b + 2] - buf[h + 2]) * vBlink
                    } else {
                        val dyTravel = abs(bClosed[b + 1] - buf[h + 1]) + abs(bClosed[b + 2] - buf[h + 2])
                        val arcW = (4f * vBlink * (1f - vBlink)) * (dyTravel / (0.048f * activeHeadScale)).coerceIn(0f, 1f)
                        var wx = buf[h] + (bClosed[b] - buf[h]) * vBlink
                        var wy = buf[h + 1] + (bClosed[b + 1] - buf[h + 1]) * vBlink + arcWy * arcW
                        var wz = buf[h + 2] + (bClosed[b + 2] - buf[h + 2]) * vBlink + arcWz * arcW
                        // Exact mid-blink spherical clearance over the v84 eyeball so the descending upper lid
                        // glides smoothly around the curved cornea with ZERO clipping at blink = 0.25..0.95!
                        if (isV84Blink && dyTravel > 0.004f) {
                            val side = if (bRight[k]) 1f else -1f
                            val hw = bHorizW[k]
                            val dyL = wy - activeHeadCy
                            val dzL = wz - activeHeadCz
                            val lx = wx / activeHeadScale
                            val ly = (dyL * COS_PITCH + dzL * SIN_PITCH) / activeHeadScale
                            var lz = (-dyL * SIN_PITCH + dzL * COS_PITCH) / activeHeadScale
                            val dxE = lx - side * v84EyeCxAbs
                            val dyE = ly - v84EyeCy
                            val rad2 = dxE * dxE + dyE * dyE
                            val clearR = v84EyeR + 0.0080f + 0.0068f * hw * vBlink
                            if (rad2 < clearR * clearR && lz > v84EyeCz) {
                                val minLz = v84EyeCz + sqrt(clearR * clearR - rad2)
                                if (lz < minLz) {
                                    lz = lz + (minLz - lz) * hw
                                    val sxW = lx * activeHeadScale
                                    val syW = ly * activeHeadScale
                                    val szW = lz * activeHeadScale
                                    wx = sxW
                                    wy = activeHeadCy + syW * COS_PITCH - szW * SIN_PITCH
                                    wz = activeHeadCz + syW * SIN_PITCH + szW * COS_PITCH
                                }
                            }
                        }
                        buf[h] = wx
                        buf[h + 1] = wy
                        buf[h + 2] = wz
                    }
                    val nx = buf[h + 3] + (bClosed[b + 3] - buf[h + 3]) * vBlink
                    val ny = buf[h + 4] + (bClosed[b + 4] - buf[h + 4]) * vBlink
                    val nz = buf[h + 5] + (bClosed[b + 5] - buf[h + 5]) * vBlink
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                    buf[h + 3] = nx / nLen
                    buf[h + 4] = ny / nLen
                    buf[h + 5] = nz / nLen
                }
            }
            buf
        } else {
            cache.headRestPosNorm
        }

        // Build optional rest-space anterior throat swallow wave buffer (zero copy & bit-identical when swallowPhase == 0f)
        val neckWork = if (needNeck && hasSwallow && cache.throatNeckLocalIndices.isNotEmpty()) {
            val buf = cache.neckWorkScratch
            System.arraycopy(cache.neckRestPosNorm, 0, buf, 0, buf.size)
            val riseT = smoothStep(0f, 0.34f, swallowP)
            val fallT = smoothStep(0.32f, 0.86f, swallowP)
            val crestY = 5.30f + 0.22f * riseT - 0.42f * fallT
            val swallowEnv = smoothStep(0f, 0.14f, swallowP) * (1f - smoothStep(0.78f, 1.0f, swallowP))
            val dirVel = if (swallowP < 0.34f) 1.0f else -0.68f
            val tIdx = cache.throatNeckLocalIndices
            val tY = cache.throatNeckY
            val tW = cache.throatNeckWeights
            for (t in tIdx.indices) {
                val dyCrest = (tY[t] - crestY) / 0.105f
                val wave = exp(-(dyCrest * dyCrest)) * tW[t] * swallowEnv
                if (wave <= 1e-4f) continue
                val d = tIdx[t] * 6
                buf[d + 1] += dirVel * 0.0065f * wave
                buf[d + 2] += 0.0145f * wave
                val nx = buf[d + 3]
                val ny = buf[d + 4] - dyCrest * 0.08f * wave
                val nz = buf[d + 5]
                val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                buf[d + 3] = nx / nLen
                buf[d + 4] = ny / nLen
                buf[d + 5] = nz / nLen
            }
            buf
        } else {
            cache.neckRestPosNorm
        }

        // Build rest-space eyes buffer with optional Lifelike eye microsaccade/gaze rotation (zero per-vertex allocs)
        val hasEyeGaze = abs(gazeX) > 1e-4f || abs(gazeY) > 1e-4f
        val eyesWork = if (needEyes && hasEyeGaze && eyesMesh.vertexCount > 0) {
            val src = cache.eyesRestPosNorm
            val buf = cache.eyesWorkScratch
            val halfVerts = eyesMesh.vertexCount / 2
            val gazeYaw = gazeX * 0.165f // up to +/- 9.5 deg subtle natural gaze shift
            val gazePitch = -gazeY * 0.115f // up to +/- 6.6 deg vertical gaze shift
            val cyG = cos(gazeYaw); val syG = sin(gazeYaw)
            val cpG = cos(gazePitch); val spG = sin(gazePitch)
            val eyeCxAbs = if (cache.useV5PortraitFace) {
                BlossomPortraitHeadV5Builder.V5_EYE_CENTER_X
            } else if (cache.useV84CraniofacialSdf) {
                BlossomCraniofacialV84Builder.EYE_CENTER_X
            } else 0.256f
            val eyeCenterY = if (cache.useV5PortraitFace) {
                BlossomPortraitHeadV5Builder.V5_EYE_CENTER_Y
            } else if (cache.useV84CraniofacialSdf) {
                BlossomCraniofacialV84Builder.EYE_CENTER_Y
            } else 0.038f
            val eyeCenterZ = if (cache.useV5PortraitFace) {
                BlossomPortraitHeadV5Builder.V5_EYE_CENTER_Z
            } else if (cache.useV84CraniofacialSdf) {
                BlossomCraniofacialV84Builder.EYE_CENTER_Z
            } else if (cache.useV4EyesAndEyelids) {
                BlossomFaceHairV4Builder.V4_EYE_CENTER_Z
            } else 0.528f
            for (i in 0 until eyesMesh.vertexCount) {
                val side = if (i < halfVerts) -1f else 1f
                val eyeCx = side * eyeCxAbs
                val s = i * 6
                // Inline scalar equivalent of headWorldToLocal -> rotate -> headLocalToWorld
                val dyL = src[s + 1] - activeHeadCy
                val dzL = src[s + 2] - activeHeadCz
                val lPtX = src[s] / activeHeadScale
                val lPtY = (dyL * COS_PITCH + dzL * SIN_PITCH) / activeHeadScale
                val lPtZ = (-dyL * SIN_PITCH + dzL * COS_PITCH) / activeHeadScale
                val rx = lPtX - eyeCx
                val ry = lPtY - eyeCenterY
                val rz = lPtZ - eyeCenterZ
                val y0 = ry * cpG - rz * spG
                val z0 = ry * spG + rz * cpG
                val x1 = rx * cyG + z0 * syG
                val z1 = -rx * syG + z0 * cyG
                val sxW = (eyeCx + x1) * activeHeadScale
                val syW = (eyeCenterY + y0) * activeHeadScale
                val szW = (eyeCenterZ + z1) * activeHeadScale
                val wPtY = activeHeadCy + syW * COS_PITCH - szW * SIN_PITCH
                val wPtZ = activeHeadCz + syW * SIN_PITCH + szW * COS_PITCH

                // Rotate rest world normal in head-local frame (inline headNormalToWorld)
                val wnx = src[s + 3]; val wny = src[s + 4]; val wnz = src[s + 5]
                val lny = wny * COS_PITCH + wnz * SIN_PITCH
                val lnz = -wny * SIN_PITCH + wnz * COS_PITCH
                val ny0 = lny * cpG - lnz * spG
                val nz0 = lny * spG + lnz * cpG
                val nx1 = wnx * cyG + nz0 * syG
                val nz1 = -wnx * syG + nz0 * cyG
                val wnyW = ny0 * COS_PITCH - nz1 * SIN_PITCH
                val wnzW = ny0 * SIN_PITCH + nz1 * COS_PITCH
                val wnLen = sqrt(nx1 * nx1 + wnyW * wnyW + wnzW * wnzW).coerceAtLeast(1e-5f)

                buf[s] = sxW; buf[s + 1] = wPtY; buf[s + 2] = wPtZ
                buf[s + 3] = nx1 / wnLen; buf[s + 4] = wnyW / wnLen; buf[s + 5] = wnzW / wnLen
            }
            buf
        } else {
            cache.eyesRestPosNorm
        }

        // Build rest-space 3D eyelash buffer synchronized with blink & upward-gaze lid lift (zero drift!)
        val lashWork = if (needLashes && (hasBlink || hasLidLift)) {
            val src = cache.lashRestPosNorm
            val closed = cache.lashClosedPosNorm
            val buf = cache.lashWorkScratch
            System.arraycopy(src, 0, buf, 0, buf.size)
            val vCount = eyelashesMesh.vertexCount
            val liftSy = 0.0080f * activeHeadScale
            val liftSz = -0.0022f * activeHeadScale
            val liftWy = liftSy * COS_PITCH - liftSz * SIN_PITCH
            val liftWz = liftSy * SIN_PITCH + liftSz * COS_PITCH
            val arcLashScaleZ = 0.0062f * activeHeadScale
            val arcLashWy = -arcLashScaleZ * SIN_PITCH
            val arcLashWz = arcLashScaleZ * COS_PITCH
            for (i in 0 until vCount) {
                val sideBlink = if (cache.lashVertIsRight[i]) effBlinkR else effBlinkL
                val isUpper = cache.lashVertIsUpper[i]
                val s = i * 6
                if (isUpper && upTrackLift > 1e-4f) {
                    val liftW = upTrackLift * (1f - sideBlink)
                    buf[s + 1] += liftWy * liftW
                    buf[s + 2] += liftWz * liftW
                }
                if (sideBlink > 1e-4f) {
                    val arcW = if (isUpper) 4f * sideBlink * (1f - sideBlink) else 0f
                    var wx = buf[s] + (closed[s] - buf[s]) * sideBlink
                    var wy = buf[s + 1] + (closed[s + 1] - buf[s + 1]) * sideBlink + arcLashWy * arcW
                    var wz = buf[s + 2] + (closed[s + 2] - buf[s + 2]) * sideBlink + arcLashWz * arcW
                    if (cache.useV84CraniofacialSdf && isUpper) {
                        val side = if (cache.lashVertIsRight[i]) 1f else -1f
                        val dyL = wy - activeHeadCy
                        val dzL = wz - activeHeadCz
                        val lx = wx / activeHeadScale
                        val ly = (dyL * COS_PITCH + dzL * SIN_PITCH) / activeHeadScale
                        var lz = (-dyL * SIN_PITCH + dzL * COS_PITCH) / activeHeadScale
                        val dxE = lx - side * BlossomCraniofacialV84Builder.EYE_CENTER_X
                        val dyE = ly - BlossomCraniofacialV84Builder.EYE_CENTER_Y
                        val rad2 = dxE * dxE + dyE * dyE
                        val lashClearR = BlossomCraniofacialV84Builder.EYE_RADIUS + 0.0156f
                        if (rad2 < lashClearR * lashClearR && lz > BlossomCraniofacialV84Builder.EYE_CENTER_Z) {
                            val minLz = BlossomCraniofacialV84Builder.EYE_CENTER_Z + sqrt(lashClearR * lashClearR - rad2)
                            if (lz < minLz) {
                                lz = minLz
                                val syW = ly * activeHeadScale
                                val szW = lz * activeHeadScale
                                wy = activeHeadCy + syW * COS_PITCH - szW * SIN_PITCH
                                wz = activeHeadCz + syW * SIN_PITCH + szW * COS_PITCH
                            }
                        }
                    }
                    buf[s] = wx
                    buf[s + 1] = wy
                    buf[s + 2] = wz
                    val nx = buf[s + 3] + (closed[s + 3] - buf[s + 3]) * sideBlink
                    val ny = buf[s + 4] + (closed[s + 4] - buf[s + 4]) * sideBlink
                    val nz = buf[s + 5] + (closed[s + 5] - buf[s + 5]) * sideBlink
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                    buf[s + 3] = nx / nLen
                    buf[s + 4] = ny / nLen
                    buf[s + 5] = nz / nLen
                }
            }
            buf
        } else {
            cache.lashRestPosNorm
        }

        // Build rest-space 3D eyelid-rim buffer synchronized with blink & upward-gaze lid lift
        val eyelidRimsWork = if (needEyelidRims && (hasBlink || hasLidLift)) {
            val src = cache.eyelidRimsRestPosNorm
            val closed = cache.eyelidRimsClosedPosNorm
            val buf = cache.eyelidRimsWorkScratch
            System.arraycopy(src, 0, buf, 0, buf.size)
            val vCount = eyelidRimsMesh.vertexCount
            val liftSy = 0.0080f * activeHeadScale
            val liftSz = -0.0022f * activeHeadScale
            val liftWy = liftSy * COS_PITCH - liftSz * SIN_PITCH
            val liftWz = liftSy * SIN_PITCH + liftSz * COS_PITCH
            val arcRimScaleZ = 0.0062f * activeHeadScale
            val arcRimWy = -arcRimScaleZ * SIN_PITCH
            val arcRimWz = arcRimScaleZ * COS_PITCH
            for (i in 0 until vCount) {
                val sideBlink = if (cache.eyelidRimsIsRight[i]) effBlinkR else effBlinkL
                val isUpper = cache.eyelidRimsIsUpper[i]
                val s = i * 6
                if (isUpper && upTrackLift > 1e-4f) {
                    val liftW = upTrackLift * (1f - sideBlink)
                    buf[s + 1] += liftWy * liftW
                    buf[s + 2] += liftWz * liftW
                }
                if (sideBlink > 1e-4f) {
                    val arcW = if (isUpper) 4f * sideBlink * (1f - sideBlink) else 0f
                    var wx = buf[s] + (closed[s] - buf[s]) * sideBlink
                    var wy = buf[s + 1] + (closed[s + 1] - buf[s + 1]) * sideBlink + arcRimWy * arcW
                    var wz = buf[s + 2] + (closed[s + 2] - buf[s + 2]) * sideBlink + arcRimWz * arcW
                    if (cache.useV84CraniofacialSdf && isUpper) {
                        val side = if (cache.eyelidRimsIsRight[i]) 1f else -1f
                        val dyL = wy - activeHeadCy
                        val dzL = wz - activeHeadCz
                        val lx = wx / activeHeadScale
                        val ly = (dyL * COS_PITCH + dzL * SIN_PITCH) / activeHeadScale
                        var lz = (-dyL * SIN_PITCH + dzL * COS_PITCH) / activeHeadScale
                        val dxE = lx - side * BlossomCraniofacialV84Builder.EYE_CENTER_X
                        val dyE = ly - BlossomCraniofacialV84Builder.EYE_CENTER_Y
                        val rad2 = dxE * dxE + dyE * dyE
                        val rimClearR = BlossomCraniofacialV84Builder.EYE_RADIUS + 0.0038f
                        if (rad2 < rimClearR * rimClearR && lz > BlossomCraniofacialV84Builder.EYE_CENTER_Z) {
                            val minLz = BlossomCraniofacialV84Builder.EYE_CENTER_Z + sqrt(rimClearR * rimClearR - rad2)
                            if (lz < minLz) {
                                lz = minLz
                                val syW = ly * activeHeadScale
                                val szW = lz * activeHeadScale
                                wy = activeHeadCy + syW * COS_PITCH - szW * SIN_PITCH
                                wz = activeHeadCz + syW * SIN_PITCH + szW * COS_PITCH
                            }
                        }
                    }
                    buf[s] = wx
                    buf[s + 1] = wy
                    buf[s + 2] = wz
                    val nx = buf[s + 3] + (closed[s + 3] - buf[s + 3]) * sideBlink
                    val ny = buf[s + 4] + (closed[s + 4] - buf[s + 4]) * sideBlink
                    val nz = buf[s + 5] + (closed[s + 5] - buf[s + 5]) * sideBlink
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                    buf[s + 3] = nx / nLen
                    buf[s + 4] = ny / nLen
                    buf[s + 5] = nz / nLen
                }
            }
            buf
        } else {
            cache.eyelidRimsRestPosNorm
        }

        // Build rest-space 3D mouth-interior buffer hinged around anatomical TMJ when mouth opens
        val mouthInteriorWork = if (needMouthInterior && mouthOpenW > 1e-4f && cache.mouthInteriorOpenPosNorm.size == cache.mouthInteriorRestPosNorm.size) {
            val src = cache.mouthInteriorRestPosNorm
            val open = cache.mouthInteriorOpenPosNorm
            val buf = cache.mouthInteriorWorkScratch
            val vCount = mouthInteriorMesh.vertexCount
            for (i in 0 until vCount) {
                val s = i * 6
                buf[s] = src[s] + (open[s] - src[s]) * mouthOpenW
                buf[s + 1] = src[s + 1] + (open[s + 1] - src[s + 1]) * mouthOpenW
                buf[s + 2] = src[s + 2] + (open[s + 2] - src[s + 2]) * mouthOpenW
                val nx = src[s + 3] + (open[s + 3] - src[s + 3]) * mouthOpenW
                val ny = src[s + 4] + (open[s + 4] - src[s + 4]) * mouthOpenW
                val nz = src[s + 5] + (open[s + 5] - src[s + 5]) * mouthOpenW
                val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                buf[s + 3] = nx / nLen
                buf[s + 4] = ny / nLen
                buf[s + 5] = nz / nLen
            }
            buf
        } else {
            cache.mouthInteriorRestPosNorm
        }

        fun restoreMesh(mesh: DynamicGlMesh, rest: FloatArray) {
            val dst = mesh.vertexData
            val vCount = mesh.vertexCount
            if (vCount >= 4096) {
                BlossomParallelWorkers.parallelFor(vCount, minChunk = 1024) { _, start, end ->
                    for (i in start until end) {
                        val s = i * 6
                        val d = i * stride
                        dst[d] = rest[s]; dst[d + 1] = rest[s + 1]; dst[d + 2] = rest[s + 2]
                        dst[d + 3] = rest[s + 3]; dst[d + 4] = rest[s + 4]; dst[d + 5] = rest[s + 5]
                    }
                }
            } else {
                for (i in 0 until vCount) {
                    val s = i * 6
                    val d = i * stride
                    dst[d] = rest[s]; dst[d + 1] = rest[s + 1]; dst[d + 2] = rest[s + 2]
                    dst[d + 3] = rest[s + 3]; dst[d + 4] = rest[s + 4]; dst[d + 5] = rest[s + 5]
                }
            }
            mesh.commitVertices()
        }

        fun markSubmeshesClean() {
            if (needHead) {
                cache.headDirty = false
                cache.lastHeadMorphMask = currMorphMask
                cache.lastHeadTurn = turn; cache.lastHeadPitch = pitch; cache.lastHeadRoll = rollExtra
                cache.lastHeadBlinkL = effBlinkL; cache.lastHeadBlinkR = effBlinkR
                cache.lastHeadUpLift = upTrackLift; cache.lastHeadWarmth = warmth
                cache.lastHeadBrow = brow; cache.lastHeadLipSoft = lipSoft
                cache.lastHeadSwallowJaw = swallowJawW; cache.lastHeadNostril = nostrilW
                cache.lastHeadMouthOpen = mouthOpenW
            }
            if (needEyes) {
                cache.eyesDirty = false
                cache.lastEyesTurn = turn; cache.lastEyesPitch = pitch; cache.lastEyesRoll = rollExtra
                cache.lastEyesGazeX = gazeX; cache.lastEyesGazeY = gazeY
            }
            if (needLashes) {
                cache.lashesDirty = false
                cache.lastLashTurn = turn; cache.lastLashPitch = pitch; cache.lastLashRoll = rollExtra
                cache.lastLashBlinkL = effBlinkL; cache.lastLashBlinkR = effBlinkR
                cache.lastLashUpLift = upTrackLift
            }
            if (needEyelidRims) {
                cache.eyelidRimsDirty = false
                cache.lastRimTurn = turn; cache.lastRimPitch = pitch; cache.lastRimRoll = rollExtra
                cache.lastRimBlinkL = effBlinkL; cache.lastRimBlinkR = effBlinkR
                cache.lastRimUpLift = upTrackLift
            }
            if (needMouthInterior) {
                cache.mouthInteriorDirty = false
                cache.lastMouthIntTurn = turn; cache.lastMouthIntPitch = pitch; cache.lastMouthIntRoll = rollExtra
                cache.lastMouthIntOpen = mouthOpenW
            }
            if (needHair) {
                cache.hairDirty = false
                cache.lastHairTurn = turn; cache.lastHairPitch = pitch; cache.lastHairRoll = rollExtra
                cache.lastHairSwayX = swayX; cache.lastHairSwayY = swayY
            }
            if (needNeck) {
                cache.neckDirty = false
                cache.lastNeckTurn = turn; cache.lastNeckPitch = pitch; cache.lastNeckRoll = rollExtra
                cache.lastNeckSwallowP = swallowP
            }
        }

        if (abs(turn) < 1e-4f && abs(pitch) < 1e-4f && abs(rollExtra) < 1e-4f &&
            abs(swayX) < 1e-4f && abs(swayY) < 1e-4f
        ) {
            if (needHead) {
                if (useSparseHeadUpdate) {
                    val dst = headMesh.vertexData
                    val dirtyList = cache.headSparseDirtyList
                    val dirtyMask = cache.headSparseDirtyMask
                    for (k in 0 until sparseDirtyCount) {
                        val vIdx = dirtyList[k]
                        dirtyMask[vIdx] = false
                        val s = vIdx * 6
                        val d = vIdx * stride
                        dst[d] = headWork[s]; dst[d + 1] = headWork[s + 1]; dst[d + 2] = headWork[s + 2]
                        dst[d + 3] = headWork[s + 3]; dst[d + 4] = headWork[s + 4]; dst[d + 5] = headWork[s + 5]
                    }
                    headMesh.commitVerticesSparse(dirtyList, sparseDirtyCount)
                } else {
                    restoreMesh(headMesh, headWork)
                }
            }
            if (needEyes) restoreMesh(eyesMesh, eyesWork)
            if (needHair) {
                restoreMesh(hairMesh, cache.hairRestPosNorm)
                if (hairWispsMesh != null && cache.hairWispsRestPosNorm.isNotEmpty()) {
                    restoreMesh(hairWispsMesh, cache.hairWispsRestPosNorm)
                }
            }
            if (needLashes) {
                restoreMesh(eyelashesMesh, lashWork)
            }
            if (needEyelidRims) {
                restoreMesh(eyelidRimsMesh, eyelidRimsWork)
            }
            if (needMouthInterior) {
                restoreMesh(mouthInteriorMesh, mouthInteriorWork)
            }
            if (needNeck) {
                val bData = bodyMesh.vertexData
                for (k in cache.neckBodyIndices.indices) {
                    val s = k * 6
                    val d = cache.neckBodyIndices[k] * stride
                    bData[d] = neckWork[s]
                    bData[d + 1] = neckWork[s + 1]
                    bData[d + 2] = neckWork[s + 2]
                    bData[d + 3] = neckWork[s + 3]
                    bData[d + 4] = neckWork[s + 4]
                    bData[d + 5] = neckWork[s + 5]
                }
                if (commitBody) bodyMesh.commitVertices()
            }
            markSubmeshesClean()
            return
        }

        // +pitch (0..1): 0..12 deg downward chin-tuck nod; -pitch (-1..0): 0..-19.5 deg backward head tilt
        val fullPitch = if (pitch >= 0f) pitch * 0.21f else pitch * 0.34f
        val fullYaw = turn * 0.488f // +/- 28 deg natural comfortable cervical rotation
        val fullRoll = -turn * 0.068f + rollExtra // +/- 3.9 deg gentle headrest pillow roll + optional subtle tilt

        fun rotatePointAndNormalTrig(
            px: Float, py: Float, pz: Float,
            nx: Float, ny: Float, nz: Float,
            cp: Float, sp: Float, cy: Float, sy: Float, cr: Float, sr: Float,
            out: FloatArray
        ) {
            val rx = px
            val ry = py - pivotY
            val rz = pz - pivotZ

            // 1. Subtle downward nod around +X (+pitch moves anterior +Z face downward -Y)
            val x0 = rx
            val y0 = ry * cp - rz * sp
            val z0 = ry * sp + rz * cp

            // 2. Yaw around +Y (+yaw turns face toward +X), then subtle roll around +Z
            val x1 = x0 * cy + z0 * sy
            val y1 = y0
            val z1 = -x0 * sy + z0 * cy

            val x2 = x1 * cr - y1 * sr
            val y2 = x1 * sr + y1 * cr
            val z2 = z1

            val nx0 = nx
            val ny0 = ny * cp - nz * sp
            val nz0 = ny * sp + nz * cp

            val nx1 = nx0 * cy + nz0 * sy
            val ny1 = ny0
            val nz1 = -nx0 * sy + nz0 * cy

            var nx2 = nx1 * cr - ny1 * sr
            var ny2 = nx1 * sr + ny1 * cr
            var nz2 = nz1
            val nLen = sqrt(nx2 * nx2 + ny2 * ny2 + nz2 * nz2).coerceAtLeast(1e-5f)
            nx2 /= nLen; ny2 /= nLen; nz2 /= nLen

            out[0] = x2
            out[1] = pivotY + y2
            out[2] = pivotZ + z2
            out[3] = nx2
            out[4] = ny2
            out[5] = nz2
        }

        val tmp = cache.tmp6

        if (needHead || needEyes || needLashes || needEyelidRims || needMouthInterior) {
            // Precompute rigid head 3x3 rotation matrix ONCE instead of 3 sequential rotations per vertex (~7,500+ verts)
            val cpFull = cos(fullPitch); val spFull = sin(fullPitch)
            val cyFull = cos(fullYaw); val syFull = sin(fullYaw)
            val crFull = cos(fullRoll); val srFull = sin(fullRoll)
            val m00 = cyFull * crFull
            val m01 = spFull * syFull * crFull - cpFull * srFull
            val m02 = cpFull * syFull * crFull + spFull * srFull
            val m10 = cyFull * srFull
            val m11 = spFull * syFull * srFull + cpFull * crFull
            val m12 = cpFull * syFull * srFull - spFull * crFull
            val m20 = -syFull
            val m21 = spFull * cyFull
            val m22 = cpFull * cyFull

            fun applyRigid(mesh: DynamicGlMesh, rest: FloatArray) {
                val dst = mesh.vertexData
                val vCount = mesh.vertexCount
                if (vCount >= 2048) {
                    BlossomParallelWorkers.parallelFor(vCount, minChunk = 1024) { _, start, end ->
                        for (i in start until end) {
                            val s = i * 6
                            val d = i * stride
                            val rx = rest[s]
                            val ry = rest[s + 1] - pivotY
                            val rz = rest[s + 2] - pivotZ
                            dst[d] = rx * m00 + ry * m01 + rz * m02
                            dst[d + 1] = pivotY + rx * m10 + ry * m11 + rz * m12
                            dst[d + 2] = pivotZ + rx * m20 + ry * m21 + rz * m22
                            val nx = rest[s + 3]; val ny = rest[s + 4]; val nz = rest[s + 5]
                            val nx2 = nx * m00 + ny * m01 + nz * m02
                            val ny2 = nx * m10 + ny * m11 + nz * m12
                            val nz2 = nx * m20 + ny * m21 + nz * m22
                            val nLenSq = nx2 * nx2 + ny2 * ny2 + nz2 * nz2
                            if (abs(nLenSq - 1f) > 1e-4f) {
                                val invLen = 1f / sqrt(nLenSq).coerceAtLeast(1e-5f)
                                dst[d + 3] = nx2 * invLen
                                dst[d + 4] = ny2 * invLen
                                dst[d + 5] = nz2 * invLen
                            } else {
                                dst[d + 3] = nx2
                                dst[d + 4] = ny2
                                dst[d + 5] = nz2
                            }
                        }
                    }
                } else {
                    for (i in 0 until vCount) {
                        val s = i * 6
                        val d = i * stride
                        val rx = rest[s]
                        val ry = rest[s + 1] - pivotY
                        val rz = rest[s + 2] - pivotZ
                        dst[d] = rx * m00 + ry * m01 + rz * m02
                        dst[d + 1] = pivotY + rx * m10 + ry * m11 + rz * m12
                        dst[d + 2] = pivotZ + rx * m20 + ry * m21 + rz * m22
                        val nx = rest[s + 3]; val ny = rest[s + 4]; val nz = rest[s + 5]
                        val nx2 = nx * m00 + ny * m01 + nz * m02
                        val ny2 = nx * m10 + ny * m11 + nz * m12
                        val nz2 = nx * m20 + ny * m21 + nz * m22
                        val nLenSq = nx2 * nx2 + ny2 * ny2 + nz2 * nz2
                        if (abs(nLenSq - 1f) > 1e-4f) {
                            val invLen = 1f / sqrt(nLenSq).coerceAtLeast(1e-5f)
                            dst[d + 3] = nx2 * invLen
                            dst[d + 4] = ny2 * invLen
                            dst[d + 5] = nz2 * invLen
                        } else {
                            dst[d + 3] = nx2
                            dst[d + 4] = ny2
                            dst[d + 5] = nz2
                        }
                    }
                }
                mesh.commitVertices()
            }

            if (needHead) {
                val cervW = cache.headCervicalRotWeights
                val hasCervical = cervW.size == headMesh.vertexCount
                if (useSparseHeadUpdate) {
                    val dst = headMesh.vertexData
                    val dirtyList = cache.headSparseDirtyList
                    val dirtyMask = cache.headSparseDirtyMask
                    val wBodyYAtStitch = smoothStep(4.92f, 5.72f, BlossomCraniofacialV84Builder.NECK_STITCH_Y)
                    val yawAbsH = abs(fullYaw)
                    val extHeadH = (-fullPitch).coerceAtLeast(0f)
                    for (k in 0 until sparseDirtyCount) {
                        val i = dirtyList[k]
                        dirtyMask[i] = false
                        val s = i * 6
                        val d = i * stride
                        val w = if (hasCervical) cervW[i] else 1f
                        if (w >= 0.9999f) {
                            val rx = headWork[s]
                            val ry = headWork[s + 1] - pivotY
                            val rz = headWork[s + 2] - pivotZ
                            dst[d] = rx * m00 + ry * m01 + rz * m02
                            dst[d + 1] = pivotY + rx * m10 + ry * m11 + rz * m12
                            dst[d + 2] = pivotZ + rx * m20 + ry * m21 + rz * m22
                            val nx = headWork[s + 3]; val ny = headWork[s + 4]; val nz = headWork[s + 5]
                            val nx2 = nx * m00 + ny * m01 + nz * m02
                            val ny2 = nx * m10 + ny * m11 + nz * m12
                            val nz2 = nx * m20 + ny * m21 + nz * m22
                            val nLenSq = nx2 * nx2 + ny2 * ny2 + nz2 * nz2
                            if (abs(nLenSq - 1f) > 1e-4f) {
                                val invLen = 1f / sqrt(nLenSq).coerceAtLeast(1e-5f)
                                dst[d + 3] = nx2 * invLen
                                dst[d + 4] = ny2 * invLen
                                dst[d + 5] = nz2 * invLen
                            } else {
                                dst[d + 3] = nx2
                                dst[d + 4] = ny2
                                dst[d + 5] = nz2
                            }
                        } else {
                            val rx = headWork[s]
                            val ry = headWork[s + 1]
                            val rz = headWork[s + 2]
                            val ax = abs(rx)
                            val wBodyStitch = wBodyYAtStitch * (1f - smoothStep(0.38f, 0.58f, ax))
                            val pBase = wBodyStitch * 0.55f
                            val yBase = wBodyStitch * 0.72f
                            val rBase = wBodyStitch * 0.65f
                            val pRad = fullPitch * (pBase + (1f - pBase) * w)
                            val yRad = fullYaw * (yBase + (1f - yBase) * w)
                            val rRad = fullRoll * (rBase + (1f - rBase) * w)
                            rotatePointAndNormalTrig(
                                rx, ry, rz,
                                headWork[s + 3], headWork[s + 4], headWork[s + 5],
                                cos(pRad), sin(pRad), cos(yRad), sin(yRad), cos(rRad), sin(rRad), tmp
                            )
                            if ((yawAbsH > 0.01f || extHeadH > 0.01f) && ry in 4.92f..5.74f) {
                                val neckT = ((ry - 4.86f) / 0.90f).coerceIn(0f, 1f)
                                val scmX = 0.095f + 0.225f * neckT
                                val scmBand = exp(-((ax - scmX) / 0.088f).let { it * it }) *
                                    smoothBell(ry, 4.94f, 5.62f, 0.11f) * smoothStep(0.05f, 0.65f, tmp[5])
                                val isContralateral = (fullYaw > 0f && rx < 0f) || (fullYaw < 0f && rx > 0f)
                                val scmDrive = (if (isContralateral) (yawAbsH / 0.55f).coerceIn(0f, 1f) * 0.009f else 0f) +
                                    (extHeadH / 0.45f).coerceIn(0f, 1f) * 0.0045f
                                if (scmDrive > 1e-4f && scmBand > 1e-3f) {
                                    val wScm = wBodyStitch + (1f - wBodyStitch) * w
                                    val baseDrive = (if (isContralateral) (yawAbsH / 0.55f).coerceIn(0f, 1f) * 0.015f else 0f) +
                                        (extHeadH / 0.45f).coerceIn(0f, 1f) * 0.008f
                                    val baseLift = baseDrive * smoothStep(0.02f, 0.30f, wBodyStitch)
                                    val topLift = scmDrive * smoothStep(0.05f, 0.35f, wScm)
                                    val lift = scmBand * (baseLift + (topLift - baseLift) * smoothStep(0f, 0.55f, w))
                                    tmp[2] += lift
                                    val nShiftX = (if (rx >= 0f) 1f else -1f) * (ax - scmX) * (-1.4f) * lift
                                    val nx = tmp[3] + nShiftX; val ny = tmp[4]; val nz = tmp[5]
                                    val invLen = 1f / sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                                    tmp[3] = nx * invLen; tmp[4] = ny * invLen; tmp[5] = nz * invLen
                                }
                            }
                            dst[d] = tmp[0]; dst[d + 1] = tmp[1]; dst[d + 2] = tmp[2]
                            dst[d + 3] = tmp[3]; dst[d + 4] = tmp[4]; dst[d + 5] = tmp[5]
                        }
                    }
                    headMesh.commitVerticesSparse(dirtyList, sparseDirtyCount)
                } else if (hasCervical) {
                    // v84 continuous head-to-neck-to-body cervical twist (parallelized across worker threads):
                    // - Vertices on face/jaw/cranium/ears (w >= 0.9999f) use exact rigid head rotation
                    // - Vertices on the continuous neck column blend smoothly down to the EXACT body-mesh
                    //   cervical rotation at y = NECK_STITCH_Y (zero crack, zero shear during turns/nods!)
                    val wBodyYAtStitch = smoothStep(4.92f, 5.72f, BlossomCraniofacialV84Builder.NECK_STITCH_Y)
                    val yawAbsH = abs(fullYaw)
                    val extHeadH = (-fullPitch).coerceAtLeast(0f)
                    val dst = headMesh.vertexData
                    BlossomParallelWorkers.parallelFor(headMesh.vertexCount, minChunk = 1024) { _, start, end ->
                        val workerTmp = FloatArray(6)
                        for (i in start until end) {
                            val s = i * 6
                            val d = i * stride
                            val w = cervW[i]
                            if (w >= 0.9999f) {
                                val rx = headWork[s]
                                val ry = headWork[s + 1] - pivotY
                                val rz = headWork[s + 2] - pivotZ
                                dst[d] = rx * m00 + ry * m01 + rz * m02
                                dst[d + 1] = pivotY + rx * m10 + ry * m11 + rz * m12
                                dst[d + 2] = pivotZ + rx * m20 + ry * m21 + rz * m22
                                val nx = headWork[s + 3]; val ny = headWork[s + 4]; val nz = headWork[s + 5]
                                val nx2 = nx * m00 + ny * m01 + nz * m02
                                val ny2 = nx * m10 + ny * m11 + nz * m12
                                val nz2 = nx * m20 + ny * m21 + nz * m22
                                val nLenSq = nx2 * nx2 + ny2 * ny2 + nz2 * nz2
                                if (abs(nLenSq - 1f) > 1e-4f) {
                                    val invLen = 1f / sqrt(nLenSq).coerceAtLeast(1e-5f)
                                    dst[d + 3] = nx2 * invLen
                                    dst[d + 4] = ny2 * invLen
                                    dst[d + 5] = nz2 * invLen
                                } else {
                                    dst[d + 3] = nx2
                                    dst[d + 4] = ny2
                                    dst[d + 5] = nz2
                                }
                                continue
                            } else {
                                val rx = headWork[s]
                                val ry = headWork[s + 1]
                                val rz = headWork[s + 2]
                                val ax = abs(rx)
                                // Algebraically identical to blossomBodyMesh neckWeights at y = NECK_STITCH_Y (w = 0)!
                                val wBodyStitch = wBodyYAtStitch * (1f - smoothStep(0.38f, 0.58f, ax))
                                val pBase = wBodyStitch * 0.55f
                                val yBase = wBodyStitch * 0.72f
                                val rBase = wBodyStitch * 0.65f
                                val pRad = fullPitch * (pBase + (1f - pBase) * w)
                                val yRad = fullYaw * (yBase + (1f - yBase) * w)
                                val rRad = fullRoll * (rBase + (1f - rBase) * w)
                                rotatePointAndNormalTrig(
                                    rx, ry, rz,
                                    headWork[s + 3], headWork[s + 4], headWork[s + 5],
                                    cos(pRad), sin(pRad), cos(yRad), sin(yRad), cos(rRad), sin(rRad), workerTmp
                                )
                                // Identical dynamic contralateral SCM tendon lift on lower-mid neck (fades cleanly to 0 toward jaw)
                                if ((yawAbsH > 0.01f || extHeadH > 0.01f) && ry in 4.92f..5.74f) {
                                    val neckT = ((ry - 4.86f) / 0.90f).coerceIn(0f, 1f)
                                    val scmX = 0.095f + 0.225f * neckT
                                    val scmBand = exp(-((ax - scmX) / 0.088f).let { it * it }) *
                                        smoothBell(ry, 4.94f, 5.62f, 0.11f) * smoothStep(0.05f, 0.65f, workerTmp[5])
                                    val isContralateral = (fullYaw > 0f && rx < 0f) || (fullYaw < 0f && rx > 0f)
                                    val scmDrive = (if (isContralateral) (yawAbsH / 0.55f).coerceIn(0f, 1f) * 0.009f else 0f) +
                                        (extHeadH / 0.45f).coerceIn(0f, 1f) * 0.0045f
                                    if (scmDrive > 1e-4f && scmBand > 1e-3f) {
                                        val wScm = wBodyStitch + (1f - wBodyStitch) * w
                                        // Match the lower mesh at the stitch, then ease back to
                                        // the existing upper-neck response before the jaw.
                                        val baseDrive = (if (isContralateral) (yawAbsH / 0.55f).coerceIn(0f, 1f) * 0.015f else 0f) +
                                            (extHeadH / 0.45f).coerceIn(0f, 1f) * 0.008f
                                        val baseLift = baseDrive * smoothStep(0.02f, 0.30f, wBodyStitch)
                                        val topLift = scmDrive * smoothStep(0.05f, 0.35f, wScm)
                                        val lift = scmBand * (baseLift + (topLift - baseLift) * smoothStep(0f, 0.55f, w))
                                        workerTmp[2] += lift
                                        val nShiftX = (if (rx >= 0f) 1f else -1f) * (ax - scmX) * (-1.4f) * lift
                                        val nx = workerTmp[3] + nShiftX; val ny = workerTmp[4]; val nz = workerTmp[5]
                                        val invLen = 1f / sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                                        workerTmp[3] = nx * invLen; workerTmp[4] = ny * invLen; workerTmp[5] = nz * invLen
                                    }
                                }
                            }
                            dst[d] = workerTmp[0]; dst[d + 1] = workerTmp[1]; dst[d + 2] = workerTmp[2]
                            dst[d + 3] = workerTmp[3]; dst[d + 4] = workerTmp[4]; dst[d + 5] = workerTmp[5]
                        }
                    }
                    headMesh.commitVertices()
                } else {
                    applyRigid(headMesh, headWork)
                }
            }
            if (needEyes) applyRigid(eyesMesh, eyesWork)
            if (needLashes) applyRigid(eyelashesMesh, lashWork)
            if (needEyelidRims) applyRigid(eyelidRimsMesh, eyelidRimsWork)
            if (needMouthInterior) applyRigid(mouthInteriorMesh, mouthInteriorWork)
        }

        // Hair (and v27.0 layered wisps) follow full head turn & nod on crown/face-framing locks and soften on pillow tips
        if (needHair) {
            // Precompute 129-entry 3x3 rotation matrix LUT across hairW in [0.52, 1.00]
            // (replaces ~200,000 per-vertex trig calls across hairMesh + hairWispsMesh with exact LUT interpolation, max err < 3e-6)
            val lut = cache.hairFlowLut
            for (k in 0..128) {
                val hairW = 0.52f + 0.48f * (k * (1f / 128f))
                val pRad = fullPitch * hairW
                val yRad = fullYaw * hairW
                val rRad = fullRoll * hairW
                val cp = cos(pRad); val sp = sin(pRad)
                val cy = cos(yRad); val sy = sin(yRad)
                val cr = cos(rRad); val sr = sin(rRad)
                val o = k * 9
                lut[o] = cy * cr
                lut[o + 1] = sp * sy * cr - cp * sr
                lut[o + 2] = cp * sy * cr + sp * sr
                lut[o + 3] = cy * sr
                lut[o + 4] = sp * sy * sr + cp * cr
                lut[o + 5] = cp * sy * sr - sp * cr
                lut[o + 6] = -sy
                lut[o + 7] = sp * cy
                lut[o + 8] = cp * cy
            }
            val hasSway = abs(swayX) > 1e-4f || abs(swayY) > 1e-4f
            fun applyHairFlow(mesh: DynamicGlMesh, rest: FloatArray, floorOffset: Float, swayGain: Float) {
                val hDst = mesh.vertexData
                val vCount = mesh.vertexCount
                BlossomParallelWorkers.parallelFor(vCount, minChunk = 1024) { _, start, end ->
                    for (i in start until end) {
                        val s = i * 6
                        val d = i * stride
                        val restY = rest[s + 1]
                        val rx = rest[s]
                        val ry = restY - pivotY
                        val rz = rest[s + 2] - pivotZ
                        val r00: Float; val r01: Float; val r02: Float
                        val r10: Float; val r11: Float; val r12: Float
                        val r20: Float; val r21: Float; val r22: Float
                        if (restY >= 5.85f) {
                            val o = 128 * 9
                            r00 = lut[o]; r01 = lut[o + 1]; r02 = lut[o + 2]
                            r10 = lut[o + 3]; r11 = lut[o + 4]; r12 = lut[o + 5]
                            r20 = lut[o + 6]; r21 = lut[o + 7]; r22 = lut[o + 8]
                        } else if (restY <= 5.05f) {
                            r00 = lut[0]; r01 = lut[1]; r02 = lut[2]
                            r10 = lut[3]; r11 = lut[4]; r12 = lut[5]
                            r20 = lut[6]; r21 = lut[7]; r22 = lut[8]
                        } else {
                            val f = smoothStep(5.05f, 5.85f, restY) * 128f
                            val k0 = f.toInt().coerceIn(0, 127)
                            val frac = f - k0
                            val o0 = k0 * 9
                            val o1 = o0 + 9
                            r00 = lut[o0] + (lut[o1] - lut[o0]) * frac
                            r01 = lut[o0 + 1] + (lut[o1 + 1] - lut[o0 + 1]) * frac
                            r02 = lut[o0 + 2] + (lut[o1 + 2] - lut[o0 + 2]) * frac
                            r10 = lut[o0 + 3] + (lut[o1 + 3] - lut[o0 + 3]) * frac
                            r11 = lut[o0 + 4] + (lut[o1 + 4] - lut[o0 + 4]) * frac
                            r12 = lut[o0 + 5] + (lut[o1 + 5] - lut[o0 + 5]) * frac
                            r20 = lut[o0 + 6] + (lut[o1 + 6] - lut[o0 + 6]) * frac
                            r21 = lut[o0 + 7] + (lut[o1 + 7] - lut[o0 + 7]) * frac
                            r22 = lut[o0 + 8] + (lut[o1 + 8] - lut[o0 + 8]) * frac
                        }
                        var x2 = rx * r00 + ry * r01 + rz * r02
                        var y2 = pivotY + rx * r10 + ry * r11 + rz * r12
                        var z2 = pivotZ + rx * r20 + ry * r21 + rz * r22
                        var nTiltX = 0f
                        var nTiltY = 0f
                        if (hasSway) {
                            // Keep crown/scalp 100% anchored while lower face-framing locks & pillow tips softly lag and sway
                            val crownDrop = smoothStep(6.46f, 5.18f, restY)
                            if (crownDrop > 1e-4f) {
                                val absRx = abs(rx)
                                val strandFree = crownDrop * (0.40f + 0.60f * smoothStep(0.16f, 0.72f, absRx))
                                val lockVar = 0.84f + 0.16f * sin(rx * 7.2f + restY * 3.1f)
                                val w = strandFree * lockVar * swayGain
                                val dxS = swayX * w * 0.165f
                                val dyS = (swayY * 0.115f - abs(swayX) * 0.022f) * w
                                val sideSign = if (rx >= 0f) 1f else -1f
                                val dzS = (swayY * 0.052f + swayX * sideSign * 0.030f) * w
                                x2 += dxS
                                y2 += dyS
                                z2 += dzS
                                nTiltX = dxS * 0.55f
                                nTiltY = dyS * 0.55f
                            }
                        }
                        val minHairZ = BlossomBodyBuilder.mattressSurfaceZ(y2) + floorOffset
                        hDst[d] = x2
                        hDst[d + 1] = y2
                        hDst[d + 2] = if (z2 < minHairZ) minHairZ else z2
                        val nx = rest[s + 3]; val ny = rest[s + 4]; val nz = rest[s + 5]
                        val nx2 = nx * r00 + ny * r01 + nz * r02 + nTiltX
                        val ny2 = nx * r10 + ny * r11 + nz * r12 + nTiltY
                        val nz2 = nx * r20 + ny * r21 + nz * r22
                        val nLenSq = nx2 * nx2 + ny2 * ny2 + nz2 * nz2
                        if (abs(nLenSq - 1f) > 1e-4f) {
                            val invLen = 1f / sqrt(nLenSq).coerceAtLeast(1e-5f)
                            hDst[d + 3] = nx2 * invLen
                            hDst[d + 4] = ny2 * invLen
                            hDst[d + 5] = nz2 * invLen
                        } else {
                            hDst[d + 3] = nx2
                            hDst[d + 4] = ny2
                            hDst[d + 5] = nz2
                        }
                    }
                }
                mesh.commitVertices()
            }
            applyHairFlow(hairMesh, cache.hairRestPosNorm, floorOffset = 0.03f, swayGain = 1.0f)
            if (hairWispsMesh != null && cache.hairWispsRestPosNorm.isNotEmpty()) {
                applyHairFlow(hairWispsMesh, cache.hairWispsRestPosNorm, floorOffset = 0.036f, swayGain = 1.28f)
            }
        }

        // Smooth cervical twist, nod, and dynamic contralateral SCM tendon coupling across neck vertices
        if (needNeck) {
            val bData = bodyMesh.vertexData
            val nRest = neckWork
            val yawAbs = abs(fullYaw)
            val extHead = (-fullPitch).coerceAtLeast(0f) // head tilting back slightly elongates anterior throat & SCM
            for (k in cache.neckBodyIndices.indices) {
                val s = k * 6
                val d = cache.neckBodyIndices[k] * stride
                val w = cache.neckWeights[k]
                val rx = nRest[s]
                val ry = nRest[s + 1]
                val rz = nRest[s + 2]
                val pRad = fullPitch * w * 0.55f
                val yRad = fullYaw * w * 0.72f
                val rRad = fullRoll * w * 0.65f
                rotatePointAndNormalTrig(
                    rx, ry, rz,
                    nRest[s + 3], nRest[s + 4], nRest[s + 5],
                    cos(pRad), sin(pRad), cos(yRad), sin(yRad), cos(rRad), sin(rRad), tmp
                )
                // v67.0 Dynamic contralateral SCM contour & smooth submental throat stretch (strictly zero at rest!)
                if ((yawAbs > 0.01f || extHead > 0.01f) && ry in 4.92f..5.74f) {
                    val neckT = ((ry - 4.86f) / 0.90f).coerceIn(0f, 1f)
                    val ax = abs(rx)
                    val scmX = 0.095f + 0.225f * neckT
                    val scmBand = exp(-((ax - scmX) / 0.088f).let { it * it }) *
                        smoothBell(ry, 4.94f, 5.62f, 0.11f) * smoothStep(0.05f, 0.65f, tmp[5])
                    // Turning head right (fullYaw > 0) engages LEFT SCM (rx < 0) and vice versa
                    val isContralateral = (fullYaw > 0f && rx < 0f) || (fullYaw < 0f && rx > 0f)
                    val scmDrive = (if (isContralateral) (yawAbs / 0.55f).coerceIn(0f, 1f) * 0.015f else 0f) +
                        (extHead / 0.45f).coerceIn(0f, 1f) * 0.008f
                    if (scmDrive > 1e-4f && scmBand > 1e-3f) {
                        val lift = scmDrive * scmBand * smoothStep(0.02f, 0.30f, w)
                        tmp[2] += lift
                        // Subtle normal inflection along the tensed SCM tendon without any crease
                        val nShiftX = (if (rx >= 0f) 1f else -1f) * (ax - scmX) * (-1.4f) * lift
                        val nx = tmp[3] + nShiftX; val ny = tmp[4]; val nz = tmp[5]
                        val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                        tmp[3] = nx / nLen; tmp[4] = ny / nLen; tmp[5] = nz / nLen
                    }
                }
                bData[d] = tmp[0]; bData[d + 1] = tmp[1]; bData[d + 2] = tmp[2]
                bData[d + 3] = tmp[3]; bData[d + 4] = tmp[4]; bData[d + 5] = tmp[5]
            }
            if (commitBody) bodyMesh.commitVertices()
        }
        markSubmeshesClean()
    }

    // -------------------------------------------------------------------------
    // 7. TEMPORARY INDEPENDENT BETA REFINEMENTS (NECK SEAM & SOFTENED HAIR)
    //    Stores exact immutable baseline backups so each toggle can be cleanly undone!
    // -------------------------------------------------------------------------
    class HeadNeckHairBetaCache(
        val baseHeadVertexData: FloatArray,
        val neckBodyIndices: IntArray,
        val baseNeckBodyData: FloatArray,
        val baseHairVertexData: FloatArray
    ) {
        var betaHeadVertexData: FloatArray? = null
        var betaNeckBodyData: FloatArray? = null
        var betaHairVertexData: FloatArray? = null
    }

    fun buildHeadNeckHairBetaCache(
        bodyMesh: DynamicGlMesh,
        headMesh: DynamicGlMesh,
        hairMesh: DynamicGlMesh
    ): HeadNeckHairBetaCache {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData
        val idxBuf = IntArray(bodyMesh.vertexCount)
        var count = 0
        for (i in 0 until bodyMesh.vertexCount) {
            val base = i * stride
            val ax = abs(bData[base])
            val y = bData[base + 1]
            // Superset of HeadRigCache (y in 4.92..6.05) extended down to lower neck base (y >= 4.66, ax < 0.62)
            // so Beta 5 can feather neck AO & normals ~2x farther below the jaw without touching breasts, chest, face, eyes or hair!
            if (y in 4.66f..6.05f && ax < 0.62f) {
                idxBuf[count++] = i
            }
        }
        val neckIndices = idxBuf.copyOf(count)
        val baseNeckData = FloatArray(count * stride)
        for (k in 0 until count) {
            System.arraycopy(bData, neckIndices[k] * stride, baseNeckData, k * stride, stride)
        }
        return HeadNeckHairBetaCache(
            baseHeadVertexData = headMesh.vertexData.copyOf(),
            neckBodyIndices = neckIndices,
            baseNeckBodyData = baseNeckData,
            baseHairVertexData = hairMesh.vertexData.copyOf()
        )
    }

    /**
     * Beta 5 (Smooth Neck Seam): widens the jaw-to-neck feather ~2x across the submental underside
     * (`theta >= 0.765*PI`, `wy <= 5.86f`) and down the full neck (`y in 4.68..6.05`, `ax < 0.60`),
     * smoothly matching AO, wetness, pigment & normals so the pale band under the chin disappears.
     * Eyes, face above jaw rim (`y > 5.88`), hair, and body/breasts below neck stay 100% untouched.
     */
    fun applyNeckSeamBeta(
        bodyMesh: DynamicGlMesh,
        headMesh: DynamicGlMesh,
        headRigCache: HeadRigCache,
        betaCache: HeadNeckHairBetaCache,
        enabled: Boolean,
        betaV83AnatomicalFaceSculpt: Boolean = false,
        betaV84CraniofacialSdf: Boolean = false
    ) {
        // v84 has a genuinely continuous stitched head-to-neck manifold (zero UV-row neck seam hack needed!)
        if (betaV84CraniofacialSdf) return
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        if (enabled && (betaCache.betaHeadVertexData == null || betaCache.betaNeckBodyData == null)) {
            val headCopy = betaCache.baseHeadVertexData.copyOf()
            val cols = if (betaV83AnatomicalFaceSculpt) V83_HEAD_COLS else HEAD_COLS
            val rows = if (betaV83AnatomicalFaceSculpt) V83_HEAD_ROWS else HEAD_ROWS
            if (headMesh.vertexCount >= cols * rows) {
                // Step 1: Feather submental AO, wetness, pigment & normals smoothly from jaw rim right into SDF neck
                for (r in 0 until rows) {
                    val theta = evaluateHeadRowTheta(r, rows, betaV83AnatomicalFaceSculpt = betaV83AnatomicalFaceSculpt)
                    if (theta < 0.765f * PI.toFloat()) continue

                    val thetaMat = smoothStep(0.765f * PI.toFloat(), 0.915f * PI.toFloat(), theta)
                    val thetaNorm = smoothStep(0.770f * PI.toFloat(), 0.925f * PI.toFloat(), theta)
                    val filletBell = sin(smoothStep(0.78f * PI.toFloat(), 0.96f * PI.toFloat(), theta) * PI.toFloat())

                    for (c in 0 until cols) {
                        val idx = (r * cols + c) * stride
                        val wx = headCopy[idx]
                        var wy = headCopy[idx + 1]
                        val wz = headCopy[idx + 2]
                        if (wy > 5.86f) continue

                        val baseNy = headCopy[idx + 4]
                        val downMask = smoothStep(0.18f, -0.28f, baseNy)
                        val yGuard = 1f - smoothStep(5.74f, 5.86f, wy)
                        val matBlend = (thetaMat * (0.45f + 0.55f * downMask) * yGuard).coerceIn(0f, 1f)
                        val normBlend = (thetaNorm * (0.40f + 0.60f * downMask) * yGuard).coerceIn(0f, 1f)

                        // Gentle downward fillet ease strictly under the jaw (skipped in v83 to preserve crisp taut submental floor!)
                        if (!betaV83AnatomicalFaceSculpt && filletBell > 0.001f && yGuard > 0.001f) {
                            wy -= 0.036f * filletBell * yGuard * smoothStep(-0.15f, 0.55f, headCopy[idx + 5])
                            headCopy[idx + 1] = wy
                        }

                        var nx = headCopy[idx + 3]
                        var ny = headCopy[idx + 4]
                        var nz = headCopy[idx + 5]
                        if (normBlend > 0.001f) {
                            val sdfNorm = BlossomSdfBodyBuilder.evaluateBodyNormal(wx, wy, wz, eps = 0.026f)
                            nx = nx * (1f - normBlend) + sdfNorm[0] * normBlend
                            ny = ny * (1f - normBlend) + sdfNorm[1] * normBlend
                            nz = nz * (1f - normBlend) + sdfNorm[2] * normBlend
                            val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                            nx /= nLen; ny /= nLen; nz /= nLen
                            headCopy[idx + 3] = nx
                            headCopy[idx + 4] = ny
                            headCopy[idx + 5] = nz
                        }

                        if (matBlend > 0.001f) {
                            val (sdfAo, sdfPigment) = BlossomSdfBodyBuilder.evaluateBodyMaterial(wx, wy, wz, nx, ny, nz)
                            // Match the softened upper-neck AO curve seamlessly (v83 keeps chin/jaw AO bright & clean, zero dark ring!)
                            val softNeckAo = if (betaV83AnatomicalFaceSculpt) {
                                (sdfAo + (0.94f - sdfAo).coerceAtLeast(0f) * 0.72f).coerceIn(0.90f, 0.97f)
                            } else {
                                (sdfAo + (0.875f - sdfAo).coerceAtLeast(0f) * 0.48f).coerceIn(0.79f, 0.91f)
                            }
                            headCopy[idx + 7] = headCopy[idx + 7] * (1f - matBlend) + 0.055f * matBlend
                            headCopy[idx + 8] = headCopy[idx + 8] * (1f - matBlend) + softNeckAo * matBlend
                            headCopy[idx + 9] = headCopy[idx + 9] * (1f - matBlend) + sdfPigment * matBlend
                        }
                    }
                }
            }
            betaCache.betaHeadVertexData = headCopy

            // Step 2: Feather under-chin AO & neck normals ~2x farther down the neck (y = 4.68..5.92)
            val neckCopy = betaCache.baseNeckBodyData.copyOf()
            for (k in betaCache.neckBodyIndices.indices) {
                val d = k * stride
                val ax = abs(neckCopy[d])
                val y = neckCopy[d + 1]
                val neckFade = smoothStep(4.70f, 5.38f, y) * (1f - smoothStep(0.38f, 0.60f, ax))
                if (neckFade > 0.001f) {
                    val baseAo = neckCopy[d + 8]
                    val liftedAo = baseAo + (0.90f - baseAo).coerceAtLeast(0f) * 0.56f * neckFade
                    neckCopy[d + 8] = liftedAo.coerceIn(0.14f, 1f)

                    // Smooth, wide anterior neck normal feather flowing seamlessly out from under the chin
                    val nz = neckCopy[d + 5]
                    val wideNormalEase = smoothStep(4.92f, 5.62f, y) * (1f - smoothStep(5.76f, 6.02f, y)) *
                        smoothStep(0.10f, 0.68f, nz) * (1f - smoothStep(0.38f, 0.60f, ax))
                    if (wideNormalEase > 0.001f) {
                        val nx = neckCopy[d + 3]
                        val ny = neckCopy[d + 4] - 0.085f * wideNormalEase
                        val nzz = nz
                        val nLen = sqrt(nx * nx + ny * ny + nzz * nzz).coerceAtLeast(1e-5f)
                        neckCopy[d + 3] = nx / nLen
                        neckCopy[d + 4] = ny / nLen
                        neckCopy[d + 5] = nzz / nLen
                    }
                }
            }
            betaCache.betaNeckBodyData = neckCopy
        }

        val srcHead = if (enabled) betaCache.betaHeadVertexData!! else betaCache.baseHeadVertexData
        System.arraycopy(srcHead, 0, headMesh.vertexData, 0, srcHead.size)
        headMesh.commitVertices()

        val srcNeck = if (enabled) betaCache.betaNeckBodyData!! else betaCache.baseNeckBodyData
        val bData = bodyMesh.vertexData
        for (k in betaCache.neckBodyIndices.indices) {
            System.arraycopy(srcNeck, k * stride, bData, betaCache.neckBodyIndices[k] * stride, stride)
        }
        bodyMesh.commitVertices()

        // Keep HeadRigCache rest pose in sync so head turn, nod & blink compose seamlessly
        for (i in 0 until headMesh.vertexCount) {
            val s = i * stride
            val d = i * 6
            headRigCache.headRestPosNorm[d] = srcHead[s]
            headRigCache.headRestPosNorm[d + 1] = srcHead[s + 1]
            headRigCache.headRestPosNorm[d + 2] = srcHead[s + 2]
            headRigCache.headRestPosNorm[d + 3] = srcHead[s + 3]
            headRigCache.headRestPosNorm[d + 4] = srcHead[s + 4]
            headRigCache.headRestPosNorm[d + 5] = srcHead[s + 5]
        }
        val inNeckBeta = BooleanArray(bodyMesh.vertexCount)
        for (k in betaCache.neckBodyIndices.indices) {
            inNeckBeta[betaCache.neckBodyIndices[k]] = true
        }
        for (k in headRigCache.neckBodyIndices.indices) {
            val vIdx = headRigCache.neckBodyIndices[k]
            if (!inNeckBeta[vIdx]) continue
            val s = vIdx * stride
            val d = k * 6
            headRigCache.neckRestPosNorm[d] = bData[s]
            headRigCache.neckRestPosNorm[d + 1] = bData[s + 1]
            headRigCache.neckRestPosNorm[d + 2] = bData[s + 2]
            headRigCache.neckRestPosNorm[d + 3] = bData[s + 3]
            headRigCache.neckRestPosNorm[d + 4] = bData[s + 4]
            headRigCache.neckRestPosNorm[d + 5] = bData[s + 5]
        }
        headRigCache.invalidateHeadAndNeck()
    }

    /**
     * Beta 6 (Softened Hair): swaps Blossom's hair vertex buffer cleanly between the exact
     * immutable baseline hair mesh and the lazily-cached softened fringe/temple/nape variant.
     */
    fun applyHairBeta(
        hairMesh: DynamicGlMesh,
        headRigCache: HeadRigCache,
        betaCache: HeadNeckHairBetaCache,
        enabled: Boolean
    ) {
        if (enabled && betaCache.betaHairVertexData == null) {
            betaCache.betaHairVertexData = buildBlossomHairMesh(betaSoftHair = true).vertexData.copyOf()
        }
        val src = if (enabled) betaCache.betaHairVertexData!! else betaCache.baseHairVertexData
        System.arraycopy(src, 0, hairMesh.vertexData, 0, src.size)
        hairMesh.commitVertices()

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        for (i in 0 until hairMesh.vertexCount) {
            val s = i * stride
            val d = i * 6
            headRigCache.hairRestPosNorm[d] = src[s]
            headRigCache.hairRestPosNorm[d + 1] = src[s + 1]
            headRigCache.hairRestPosNorm[d + 2] = src[s + 2]
            headRigCache.hairRestPosNorm[d + 3] = src[s + 3]
            headRigCache.hairRestPosNorm[d + 4] = src[s + 4]
            headRigCache.hairRestPosNorm[d + 5] = src[s + 5]
        }
        headRigCache.invalidateHair()
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun smoothBell(x: Float, low: Float, high: Float, feather: Float): Float {
        return smoothStep(low - feather, low + feather, x) * (1f - smoothStep(high - feather, high + feather, x))
    }
}
// AI Studio sync refresh 2026-12-22
