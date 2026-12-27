package com.example.ui.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Clinical staging constants, shared reclining table surface curve, and draped exam cushion
 * builder (with integrated ergonomic headrest bolster) for Blossom's full head-to-toe figure.
 */
internal object BlossomBodyBuilder {

    const val BLOSSOM_MILESTONE_TAG = "Blossom Beta v1"

    const val CUSHION_COLS = 64
    const val CUSHION_ROWS = 96

    // Balanced anatomical perineal elevation above table (-1.14): vulva sits naturally nestled near mattress & between thighs
    const val MATTRESS_TOP_Z = -1.14f

    // All-Fours examination table plane (gently sloped parallel to Blossom's canonical reclining spine
    // so that in the All-Fours camera view the exam table is perfectly horizontal and both knees & palms
    // rest flush on the exact same flat surface).
    const val ALL_FOURS_TABLE_Z0 = 3.54f
    const val ALL_FOURS_TABLE_SLOPE = -0.24f
    // Exact unit basis vectors of the All-Fours table frame in canonical world coordinates:
    //  UP  = normalize(0,  slope, -1)  (exact outward normal of z = z0 + slope*(y - 0.72) toward -Z)
    //  FWD = normalize(0,  1,  slope)  (points along table from behind her toward her head)
    const val ALL_FOURS_UP_Y = -0.23337296f
    const val ALL_FOURS_UP_Z = -0.9723873f
    const val ALL_FOURS_FWD_Y = 0.9723873f
    const val ALL_FOURS_FWD_Z = -0.23337296f

    /**
     * Exact flat All-Fours clinical exam table top surface Z(y) in canonical body coordinates.
     * Blossom's knees, shins, insteps, and palms rest on the `-Z` side (`z <= allFoursTableSurfaceZ(y)`).
     */
    fun allFoursTableSurfaceZ(y: Float): Float =
        ALL_FOURS_TABLE_Z0 + ALL_FOURS_TABLE_SLOPE * (y - 0.72f)

    /**
     * C1-continuous clinical reclining exam table surface height Z(y).
     * Matches v3.1 identically for y <= 3.00 so the calibrated lower body is unchanged,
     * then transitions smoothly into a gently inclined upper-back support plane.
     */
    fun mattressSurfaceZ(y: Float): Float {
        if (y <= 0.72f) return MATTRESS_TOP_Z
        val yRec = y - 0.72f
        if (y <= 3.00f) {
            return MATTRESS_TOP_Z - 0.16f * yRec - 0.014f * yRec * yRec
        }
        val zAt3 = MATTRESS_TOP_Z - 0.16f * 2.28f - 0.014f * 2.28f * 2.28f
        val dy = y - 3.00f
        // Exact C1 analytic integral of slope(t) = -0.06 - 0.16384 * exp(-0.42 * t)
        return zAt3 - 0.06f * dy - (0.16384f / 0.42f) * (1f - exp(-0.42f * dy))
    }

    // -------------------------------------------------------------------------
    // FULL-LENGTH DARK DRAPED CLINICAL EXAM TABLE MATTRESS + HEADREST PILLOW
    // -------------------------------------------------------------------------
    // The back of the Refined bob travels farther into the pillow during a
    // backward nod than it lifts during a forward nod (see applyHeadTurn).
    internal fun headrestCompression(headPitch: Float): Float {
        val pitch = headPitch.coerceIn(-1f, 1f)
        // The contact point rolls over the curve of the bob. Interpolating
        // linearly between the end poses clips the hair midway through a nod.
        val travel = if (pitch < 0f) 0.348f + 0.180f * pitch else 0.202f - 0.088f * pitch
        return 0.378f - pitch * travel
    }

    fun buildExamCushionMesh(
        buildIndices: (Int, Int) -> ShortArray,
        computeNormals: (FloatArray, Int, Int, Boolean, Boolean) -> Unit
    ): DynamicGlMesh {
        val cols = CUSHION_COLS
        val rows = CUSHION_ROWS
        val mesh = DynamicGlMesh(cols * rows, (cols - 1) * (rows - 1) * 6)
        mesh.setIndices(buildIndices(cols, rows))

        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        for (r in 0 until rows) {
            val v = r.toFloat() / (rows - 1)
            // y spans cleanly past fully extended toes (-7.65) through the crown of Blossom's head (+8.55)
            val y = -7.65f + v * 16.20f

            // Generous clinical exam mattress width supporting comfortably spread feet, reclining arms, shoulders, and headrest
            val lowerSpreadExtra = 0.42f * (1f - smoothStep(-0.80f, 1.20f, y))
            val seatHalfW = (2.94f + lowerSpreadExtra) - 0.12f * smoothStep(0.60f, 5.00f, y) - 0.24f * smoothStep(5.80f, 8.10f, y)
            val topEndT = smoothStep(0.955f, 1.0f, v)
            val botEndT = 1f - smoothStep(0.0f, 0.045f, v)
            val endScale = min(
                cos(topEndT * (PI.toFloat() * 0.5f)).coerceAtLeast(0.03f),
                cos(botEndT * (PI.toFloat() * 0.5f)).coerceAtLeast(0.03f)
            )
            val halfW = seatHalfW * endScale
            val halfThick = 0.28f * endScale

            val surfaceZ = mattressSurfaceZ(y)
            val centerZ = surfaceZ - halfThick

            for (c in 0 until cols) {
                val u = (c.toFloat() / (cols - 1)) * 2f - 1f
                val theta = u * PI.toFloat()
                val sinT = sin(theta)
                val cosT = cos(theta)

                val flatX = if (sinT >= 0f) {
                    Math.pow(sinT.toDouble(), 0.68).toFloat()
                } else {
                    -Math.pow((-sinT).toDouble(), 0.68).toFloat()
                }
                val flatZ = if (cosT >= 0f) {
                    Math.pow(cosT.toDouble(), 0.46).toFloat()
                } else {
                    -Math.pow((-cosT).toDouble(), 0.46).toFloat()
                }

                val x = halfW * flatX
                val ax = abs(x)
                val isTopFace = smoothStep(-0.10f, 0.45f, cosT)

                // Soft weight indentations beneath stationary torso regions (dynamic foot/calf shadows are shader-driven from solved leg IK)
                val buttockIndent = 0.085f * exp(-(((ax - 0.80f) / 0.86f).let { it * it } + ((y + 0.68f) / 0.80f).let { it * it })) * isTopFace
                val backIndent = 0.065f * exp(-((ax / 1.24f).let { it * it } + ((y - 2.30f) / 1.95f).let { it * it })) * isTopFace
                val shoulderIndent = 0.056f * exp(-(((ax - 1.05f) / 0.90f).let { it * it } + ((y - 4.70f) / 0.75f).let { it * it })) * isTopFace

                // Integrated soft ergonomic clinical headrest pillow gently elevating & cradling Blossom's head
                val pillowX = ax / 1.50f
                val pillowY = (y - 6.56f) / 0.90f
                val pillowBase = exp(-(pillowX * pillowX * pillowX * pillowX * 0.72f + pillowY * pillowY * 1.38f)) * isTopFace
                val headCup = exp(-((ax / 0.68f).let { it * it } + ((y - 6.54f) / 0.64f).let { it * it })) * isTopFace
                val headrestLift = (0.58f * pillowBase - 0.14f * headCup).coerceAtLeast(0f)

                val drapeFold = (0.020f * sin(y * 2.9f + ax * 1.8f) + 0.011f * cos(y * 6.8f - x * 2.4f)) *
                    smoothStep(1.45f, 2.55f, ax)

                val z = centerZ + halfThick * flatZ - buttockIndent - backIndent - shoulderIndent +
                    headrestLift + drapeFold

                val buttockShadow = exp(-(((ax - 0.78f) / 0.96f).let { it * it } + ((y + 0.68f) / 0.88f).let { it * it })) * 0.54f
                val waistShadow = exp(-((ax / 1.38f).let { it * it } + ((y - 2.30f) / 2.00f).let { it * it })) * 0.42f
                val shoulderShadow = exp(-((ax / 1.72f).let { it * it } + ((y - 4.75f) / 0.85f).let { it * it })) * 0.46f
                val armShadow = exp(-(((ax - 2.08f) / 0.52f).let { it * it } + ((y - 2.20f) / 2.55f).let { it * it })) * 0.42f
                val headShadow = exp(-((ax / 0.84f).let { it * it } + ((y - 6.76f) / 0.80f).let { it * it })) * 0.52f
                // Foot & lower-leg shadows are evaluated dynamically in VulvaGlRenderer from solved leg IK joints
                // so vacated rest positions never retain a stale dark stain.
                val maxContactShadow = max(
                    max(buttockShadow, waistShadow),
                    max(max(shoulderShadow, armShadow), headShadow)
                )
                val undersideAo = 1f - 0.48f * smoothStep(0.10f, 0.85f, -cosT)
                val ao = ((1f - maxContactShadow * isTopFace) * undersideAo).coerceIn(0.16f, 1f)

                val idx = (r * cols + c) * stride
                data[idx] = x
                data[idx + 1] = y
                data[idx + 2] = z
                // Store the available cushion height and pressure footprint once.
                // The vertex shader compresses only the raised portion of the pillow.
                data[idx + 6] = headrestLift
                data[idx + 7] = if (headrestLift > 0f) {
                    val dx = x / 0.92f
                    val dy = (y - 6.54f) / 0.84f
                    exp(-dx * dx - dy * dy) * isTopFace
                } else 0f
                data[idx + 8] = ao
                data[idx + 9] = (0.5f + drapeFold * 14f + pillowBase * 0.16f).coerceIn(0f, 1f)
            }
        }

        computeNormals(data, cols, rows, false, true)
        mesh.commitVertices()
        return mesh
    }

    /**
     * Builds the flat clinical exam table cushion positioned beneath Blossom's knees, shins, insteps,
     * and planted palms for the All-Fours examination position. The top surface sits flush at
     * [allFoursTableSurfaceZ] with outward normals pointing upward toward Blossom (`ALL_FOURS_UP`).
     */
    fun buildAllFoursExamCushionMesh(
        buildIndices: (Int, Int) -> ShortArray,
        computeNormals: (FloatArray, Int, Int, Boolean, Boolean) -> Unit
    ): DynamicGlMesh {
        val cols = CUSHION_COLS
        val rows = CUSHION_ROWS
        val mesh = DynamicGlMesh(cols * rows, (cols - 1) * (rows - 1) * 6)
        mesh.setIndices(buildIndices(cols, rows))

        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        for (r in 0 until rows) {
            val v = r.toFloat() / (rows - 1)
            // Spans comfortably past planted toes (-6.90) through past planted fingertips (+8.30)
            val y = -6.90f + v * 15.20f
            val baseHalfW = 3.22f
            val topEndT = smoothStep(0.955f, 1.0f, v)
            val botEndT = 1f - smoothStep(0.0f, 0.045f, v)
            val endScale = min(
                cos(topEndT * (PI.toFloat() * 0.5f)).coerceAtLeast(0.03f),
                cos(botEndT * (PI.toFloat() * 0.5f)).coerceAtLeast(0.03f)
            )
            val halfW = baseHalfW * endScale
            val halfThick = 0.28f * endScale

            val surfaceZ = allFoursTableSurfaceZ(y)
            // Cushion thickness extends downward into +Z so the -Z face sits flush at surfaceZ
            val centerZ = surfaceZ + halfThick

            for (c in 0 until cols) {
                val u = (c.toFloat() / (cols - 1)) * 2f - 1f
                val theta = u * PI.toFloat()
                val sinT = sin(theta)
                val cosT = cos(theta)

                val flatX = if (sinT >= 0f) {
                    Math.pow(sinT.toDouble(), 0.68).toFloat()
                } else {
                    -Math.pow((-sinT).toDouble(), 0.68).toFloat()
                }
                val flatZ = if (cosT >= 0f) {
                    Math.pow(cosT.toDouble(), 0.46).toFloat()
                } else {
                    -Math.pow((-cosT).toDouble(), 0.46).toFloat()
                }

                val x = halfW * flatX
                val ax = abs(x)
                // Top surface in All Fours is the -Z side (cosT -> -1)
                val isTopFace = smoothStep(0.10f, -0.45f, cosT)
                val drapeFold = (0.016f * sin(y * 2.8f + ax * 1.7f) + 0.009f * cos(y * 6.4f - x * 2.3f)) *
                    smoothStep(1.65f, 2.75f, ax)
                val z = centerZ + halfThick * flatZ - drapeFold * isTopFace

                // Gentle underside shading on the +Z bottom face; contact shadows on top are driven dynamically in shader
                val undersideAo = 1f - 0.46f * smoothStep(0.10f, 0.85f, cosT)
                val ao = undersideAo.coerceIn(0.22f, 1f)

                val idx = (r * cols + c) * stride
                data[idx] = x
                data[idx + 1] = y
                data[idx + 2] = z
                data[idx + 6] = 0f
                data[idx + 7] = 0f
                data[idx + 8] = ao
                data[idx + 9] = (0.5f + drapeFold * 14f).coerceIn(0f, 1f)
            }
        }

        computeNormals(data, cols, rows, false, true)
        mesh.commitVertices()
        return mesh
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
// AI Studio sync refresh 2026-12-22
