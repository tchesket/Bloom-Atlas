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
 * Procedural 3D fitted lingerie bra mesh generator for Blossom.
 *
 * Builds a single unified, outward-CCW 16-bit mesh containing four seamlessly joined parts:
 *  1. Left & right sweetheart/demi cups dynamically conforming to Blossom's live
 *     `blossomBreastsMesh` (adapts automatically to breastSize, betaBreastSizeBoost,
 *     manual breast shifts, and arm-spread cleavage compression with zero poke-through).
 *  2. Contoured center sternum gore bridge with subtle 3D satin center-knot accent.
 *  3. 360-degree wrap-around underbust band & back wings raycast onto Blossom's arm-free
 *     ribcage SDF (`evaluateTorsoChestSdf`) and clamped cleanly above the mattress surface.
 *  4. Left & right contoured elastic shoulder straps arching smoothly from each cup apex
 *     over the clavicle/trapezius shoulder ridge down into the back band.
 *
 * Vertex `aMat` layout for `materialType = 9.0f` (`PASS J` in `VulvaGlRenderer`):
 *  - `aMat.x`: local fabric U (`0..1` medial->lateral on cups, across width on band/gore/straps)
 *  - `aMat.y`: local fabric V (`0..1` underwire->sweetheart neckline on cups, bottom->top on band,
 *              front-to-back on straps)
 *  - `aMat.z`: baked contact AO (`0.55..1.0`)
 *  - `aMat.w`: part ID (`0.0` = molded satin cup + scalloped lace neckline, `1.0` = center gore & bow,
 *              `2.0` = underbust band & back wings, `3.0` = shoulder straps & gold strap ring)
 */
internal object BlossomBraBuilder {

    const val CUP_COLS = 36
    const val CUP_ROWS = 26
    const val GORE_COLS = 12
    const val GORE_ROWS = 14
    const val BAND_COLS = 72
    const val BAND_ROWS = 12
    const val STRAP_COLS = 8
    const val STRAP_ROWS = 36

    const val PART_CUP = 0.0f
    const val PART_GORE = 1.0f
    const val PART_BAND = 2.0f
    const val PART_STRAP = 3.0f

    private const val VERTS_PER_CUP = CUP_COLS * CUP_ROWS
    private const val VERTS_GORE = GORE_COLS * GORE_ROWS
    private const val VERTS_BAND = BAND_COLS * BAND_ROWS
    private const val VERTS_PER_STRAP = STRAP_COLS * STRAP_ROWS

    const val LEFT_CUP_VERT_START = 0
    const val RIGHT_CUP_VERT_START = LEFT_CUP_VERT_START + VERTS_PER_CUP
    const val GORE_VERT_START = RIGHT_CUP_VERT_START + VERTS_PER_CUP
    const val BAND_VERT_START = GORE_VERT_START + VERTS_GORE
    const val LEFT_STRAP_VERT_START = BAND_VERT_START + VERTS_BAND
    const val RIGHT_STRAP_VERT_START = LEFT_STRAP_VERT_START + VERTS_PER_STRAP
    const val TOTAL_VERTS = RIGHT_STRAP_VERT_START + VERTS_PER_STRAP

    private const val TRIS_PER_CUP = (CUP_COLS - 1) * (CUP_ROWS - 1) * 6
    private const val TRIS_GORE = (GORE_COLS - 1) * (GORE_ROWS - 1) * 6
    private const val TRIS_BAND = (BAND_COLS - 1) * (BAND_ROWS - 1) * 6
    private const val TRIS_PER_STRAP = (STRAP_COLS - 1) * (STRAP_ROWS - 1) * 6
    const val TOTAL_INDICES = TRIS_PER_CUP * 2 + TRIS_GORE + TRIS_BAND + TRIS_PER_STRAP * 2

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge0 == edge1) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun createEmptyBraMesh(): DynamicGlMesh {
        val mesh = DynamicGlMesh(TOTAL_VERTS, TOTAL_INDICES)
        mesh.setIndices(buildBraIndices())
        return mesh
    }

    private fun buildBraIndices(): ShortArray {
        val indices = ShortArray(TOTAL_INDICES)
        var out = 0

        fun emitGrid(baseVert: Int, cols: Int, rows: Int, flipWinding: Boolean) {
            for (r in 0 until rows - 1) {
                for (c in 0 until cols - 1) {
                    val i0 = (baseVert + r * cols + c).toShort()
                    val i1 = (baseVert + r * cols + c + 1).toShort()
                    val i2 = (baseVert + (r + 1) * cols + c).toShort()
                    val i3 = (baseVert + (r + 1) * cols + c + 1).toShort()
                    if (flipWinding) {
                        indices[out++] = i0; indices[out++] = i2; indices[out++] = i1
                        indices[out++] = i1; indices[out++] = i2; indices[out++] = i3
                    } else {
                        indices[out++] = i0; indices[out++] = i1; indices[out++] = i2
                        indices[out++] = i1; indices[out++] = i3; indices[out++] = i2
                    }
                }
            }
        }

        // Left cup: cu runs medial->lateral (-X), cv runs bottom->top (+Y) -> flip winding for +Z outward
        emitGrid(LEFT_CUP_VERT_START, CUP_COLS, CUP_ROWS, flipWinding = true)
        // Right cup: cu runs medial->lateral (+X), cv runs bottom->top (+Y) -> standard CCW for +Z outward
        emitGrid(RIGHT_CUP_VERT_START, CUP_COLS, CUP_ROWS, flipWinding = false)
        // Center gore: left->right (+X), bottom->top (+Y) -> standard CCW
        emitGrid(GORE_VERT_START, GORE_COLS, GORE_ROWS, flipWinding = false)
        // Underbust band: theta 0..2PI (+X at front), bottom->top (+Y) -> standard CCW
        emitGrid(BAND_VERT_START, BAND_COLS, BAND_ROWS, flipWinding = false)
        // Shoulder straps: B = T x N across width, T along front->shoulder->back -> standard CCW
        emitGrid(LEFT_STRAP_VERT_START, STRAP_COLS, STRAP_ROWS, flipWinding = false)
        emitGrid(RIGHT_STRAP_VERT_START, STRAP_COLS, STRAP_ROWS, flipWinding = false)

        return indices
    }

    /**
     * Exact inverse of BlossomUpperBodyBuilder's squircle `(u, v) -> (ex, ey)` and cubic center
     * clustering `u = 0.46 * uRaw + 0.54 * uRaw^3`, then bilinearly samples the live posed
     * `blossomBreastsMesh` position `(px, py, pz)` and outward normal `(nx, ny, nz)`.
     */
    private fun sampleLiveBreastSurface(
        breastsData: FloatArray,
        sideOffsetVerts: Int,
        exIn: Float,
        eyIn: Float,
        outPosNorm: FloatArray
    ) {
        val r2 = exIn * exIn + eyIn * eyIn
        val clampScale = if (r2 > 0.94f * 0.94f) 0.94f / sqrt(r2) else 1f
        val ex = exIn * clampScale
        val ey = eyIn * clampScale

        // Exact inverse of Shirley-Chiu / elliptical disc mapping:
        // ex = u * sqrt(1 - 0.5*v^2), ey = v * sqrt(1 - 0.5*u^2)
        val ex2 = ex * ex
        val ey2 = ey * ey
        val twoSqrt2 = 2.8284271f
        val a1 = (2f + ex2 - ey2 + ex * twoSqrt2).coerceAtLeast(0f)
        val a2 = (2f + ex2 - ey2 - ex * twoSqrt2).coerceAtLeast(0f)
        val b1 = (2f - ex2 + ey2 + ey * twoSqrt2).coerceAtLeast(0f)
        val b2 = (2f - ex2 + ey2 - ey * twoSqrt2).coerceAtLeast(0f)
        val u = (0.5f * (sqrt(a1) - sqrt(a2))).coerceIn(-0.999f, 0.999f)
        val v = (0.5f * (sqrt(b1) - sqrt(b2))).coerceIn(-0.999f, 0.999f)

        fun invertCubic(target: Float): Float {
            var r = target
            for (it in 0 until 5) {
                val f = 0.46f * r + 0.54f * r * r * r - target
                val df = 0.46f + 1.62f * r * r
                r -= f / df
            }
            return r.coerceIn(-1f, 1f)
        }

        val uRaw = invertCubic(u)
        val vRaw = invertCubic(v)

        val cols = BlossomUpperBodyBuilder.BREAST_COLS
        val rows = BlossomUpperBodyBuilder.BREAST_ROWS
        val fc = ((uRaw * 0.5f + 0.5f) * (cols - 1)).coerceIn(0f, (cols - 1).toFloat())
        val fr = ((vRaw * 0.5f + 0.5f) * (rows - 1)).coerceIn(0f, (rows - 1).toFloat())
        val c0 = fc.toInt().coerceIn(0, cols - 2)
        val r0 = fr.toInt().coerceIn(0, rows - 2)
        val tx = (fc - c0).coerceIn(0f, 1f)
        val ty = (fr - r0).coerceIn(0f, 1f)

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val i00 = (sideOffsetVerts + r0 * cols + c0) * stride
        val i10 = (sideOffsetVerts + r0 * cols + (c0 + 1)) * stride
        val i01 = (sideOffsetVerts + (r0 + 1) * cols + c0) * stride
        val i11 = (sideOffsetVerts + (r0 + 1) * cols + (c0 + 1)) * stride

        val w00 = (1f - tx) * (1f - ty)
        val w10 = tx * (1f - ty)
        val w01 = (1f - tx) * ty
        val w11 = tx * ty

        outPosNorm[0] = breastsData[i00] * w00 + breastsData[i10] * w10 + breastsData[i01] * w01 + breastsData[i11] * w11
        outPosNorm[1] = breastsData[i00 + 1] * w00 + breastsData[i10 + 1] * w10 + breastsData[i01 + 1] * w01 + breastsData[i11 + 1] * w11
        outPosNorm[2] = breastsData[i00 + 2] * w00 + breastsData[i10 + 2] * w10 + breastsData[i01 + 2] * w01 + breastsData[i11 + 2] * w11

        var nx = breastsData[i00 + 3] * w00 + breastsData[i10 + 3] * w10 + breastsData[i01 + 3] * w01 + breastsData[i11 + 3] * w11
        var ny = breastsData[i00 + 4] * w00 + breastsData[i10 + 4] * w10 + breastsData[i01 + 4] * w01 + breastsData[i11 + 4] * w11
        var nz = breastsData[i00 + 5] * w00 + breastsData[i10 + 5] * w10 + breastsData[i01 + 5] * w01 + breastsData[i11 + 5] * w11
        val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
        nx /= nLen; ny /= nLen; nz /= nLen
        outPosNorm[3] = nx; outPosNorm[4] = ny; outPosNorm[5] = nz
    }

    /**
     * Evaluates the sweetheart/demi bra cup `(ex, ey)` coordinates inside Blossom's unit breast
     * disk for a given `(cu, cv)` in `[0, 1]^2` (`cu = 0` medial gore -> `cu = 1` lateral wing;
     * `cv = 0` underwire -> `cv = 1` sweetheart neckline).
     */
    internal fun evaluateCupDiskCoords(side: Float, cu: Float, cv: Float): FloatArray {
        val s = cu * 2f - 1f // -1 = medial sternum edge, +1 = lateral underarm wing

        // Bottom underwire follows the inframammary crease smoothly from medial gore to lateral wing
        val mBot = -0.80f + (0.86f - (-0.80f)) * cu
        val eyBot = -0.84f * sqrt((1f - 0.66f * s * s).coerceAtLeast(0.05f)) - 0.03f

        // Upper neckline sweeps from flattering sweetheart plunge at medial gore, comfortably over
        // the full areola/nipple dome, up to the upper-outer strap apex, then gracefully to the wing
        val mTop = -0.78f + (0.86f - (-0.78f)) * cu
        val peakT = exp(-((s - 0.48f) / 0.62f).let { it * it })
        val plungeDrop = smoothStep(0.16f, -1.0f, s).pow(1.35f)
        val wingDrop = smoothStep(0.48f, 1.0f, s).pow(1.55f)
        val eyTop = 0.25f + 0.36f * peakT - 0.43f * plungeDrop - 0.46f * wingDrop

        // Slight inward curve at mid-cup keeps cup edges taut and flush with the breast contour
        val m = mBot + (mTop - mBot) * cv
        val ey = eyBot + (eyTop - eyBot) * cv
        var ex = m * side
        var eyClamped = ey
        val r = sqrt(ex * ex + eyClamped * eyClamped)
        if (r > 0.90f) {
            val sc = 0.90f / r
            ex *= sc
            eyClamped *= sc
        }
        return floatArrayOf(ex, eyClamped)
    }

    private fun evalTorsoSpineZ(y: Float): Float {
        val yc = y.coerceIn(-1.04f, 4.98f)
        val matY = BlossomBodyBuilder.mattressSurfaceZ(yc)
        val upperFill = smoothStep(0.62f, 3.20f, yc)
        val perinealRollZ = -0.34f * smoothStep(-0.34f, -1.04f, yc)
        val thoraxSettle = -0.14f * smoothStep(3.35f, 4.92f, yc)
        return (matY + 0.56f) + 0.14f * upperFill + perinealRollZ + thoraxSettle
    }

    private fun evalTorsoRz(y: Float): Float {
        val yc = y.coerceIn(-1.04f, 4.98f)
        val lowerBellyFull = 0.18f * exp(-((yc - 1.38f) / 0.86f).let { it * it })
        val waistDepthDip = -0.045f * exp(-((yc - 2.48f) / 0.56f).let { it * it })
        val thoraxArchDepth = 0.175f * exp(-((yc - 3.68f) / 0.88f).let { it * it })
        val upperChestTaper = -0.22f * smoothStep(4.08f, 4.98f, yc)
        val pelvicDepthTaper = 1f - 0.30f * smoothStep(-0.30f, -1.04f, yc)
        return ((0.62f + lowerBellyFull + waistDepthDip + thoraxArchDepth + upperChestTaper) * pelvicDepthTaper).coerceAtLeast(0.32f)
    }

    /**
     * Evaluates torso/shoulder SDF for bra band & strap projection. Strictly uses the arm-free
     * chest SDF below the shoulder (`y < 4.72f`) and smoothly blends in the trapezius ridge from
     * `evaluateBodySdf` over the top of the shoulder (`|x| < 1.18f`, `y >= 4.72f`) so straps never
     * clip the trapezius and never snap onto the arms.
     */
    private fun evalBraTorsoSdf(x: Float, y: Float, z: Float): Float {
        val dChest = BlossomSdfBodyBuilder.evaluateTorsoChestSdf(x, y, z)
        if (y > 4.65f && abs(x) < 1.22f) {
            val trapW = smoothStep(4.65f, 4.86f, y) * (1f - smoothStep(1.02f, 1.22f, abs(x)))
            if (trapW > 0.001f) {
                val dBody = BlossomSdfBodyBuilder.evaluateBodySdf(x, y, z)
                return dChest * (1f - trapW) + min(dChest, dBody) * trapW
            }
        }
        return dChest
    }

    private fun evalBraTorsoNormal(x: Float, y: Float, z: Float, outN: FloatArray) {
        val eps = 0.016f
        val dx = evalBraTorsoSdf(x + eps, y, z) - evalBraTorsoSdf(x - eps, y, z)
        val dy = evalBraTorsoSdf(x, y + eps, z) - evalBraTorsoSdf(x, y - eps, z)
        val dz = evalBraTorsoSdf(x, y, z + eps) - evalBraTorsoSdf(x, y, z - eps)
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
        outN[0] = dx / len
        outN[1] = dy / len
        outN[2] = dz / len
    }

    private fun pushOutsideBraTorso(pt: FloatArray, clearance: Float, outN: FloatArray, iterations: Int = 3) {
        for (it in 0 until iterations) {
            val d = evalBraTorsoSdf(pt[0], pt[1], pt[2])
            evalBraTorsoNormal(pt[0], pt[1], pt[2], outN)
            if (d >= clearance) break
            val push = (clearance - d) * 1.04f
            pt[0] += outN[0] * push
            pt[1] += outN[1] * push
            pt[2] += outN[2] * push
        }
        val matZ = BlossomBodyBuilder.mattressSurfaceZ(pt[1]) + clearance
        if (pt[2] < matZ) {
            pt[2] = matZ
        }
    }

    /**
     * Radially raycasts from `(0, y, zSpine)` along direction `(sin(theta)*rx, 0, cos(theta)*rz)`
     * onto Blossom's arm-free torso SDF, returning surface point + outward normal offset by `clearance`.
     */
    private fun sampleTorsoBandPoint(
        theta: Float,
        y: Float,
        clearance: Float,
        outPos: FloatArray,
        outNorm: FloatArray
    ) {
        val zSpine = evalTorsoSpineZ(y)
        val rx = BlossomSdfBodyBuilder.torsoRxAt(y)
        val rz = evalTorsoRz(y)
        val dirX = rx * sin(theta)
        val dirZ = rz * cos(theta)
        val dirLen = sqrt(dirX * dirX + dirZ * dirZ).coerceAtLeast(1e-5f)
        val ux = dirX / dirLen
        val uz = dirZ / dirLen

        var r = max(rx, rz) + 0.55f
        for (step in 0 until 32) {
            val px = r * ux
            val pz = zSpine + r * uz
            val d = evalBraTorsoSdf(px, y, pz)
            if (abs(d) < 0.0008f) break
            r = (r - d.coerceIn(-0.18f, 0.34f)).coerceAtLeast(0.10f)
        }
        val sx = r * ux
        val sz = zSpine + r * uz
        evalBraTorsoNormal(sx, y, sz, outNorm)
        outPos[0] = sx + outNorm[0] * clearance
        outPos[1] = y + outNorm[1] * clearance * 0.25f
        outPos[2] = sz + outNorm[2] * clearance
        val minZ = BlossomBodyBuilder.mattressSurfaceZ(outPos[1]) + 0.003f
        if (outPos[2] < minZ) {
            outPos[2] = minZ
        }
    }

    private fun recomputeGridNormals(
        data: FloatArray,
        baseVert: Int,
        cols: Int,
        rows: Int,
        flipWinding: Boolean,
        wrapU: Boolean = false
    ) {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        for (r in 0 until rows) {
            val rPrev = max(0, r - 1)
            val rNext = min(rows - 1, r + 1)
            for (c in 0 until cols) {
                val cPrev = if (wrapU && c == 0) cols - 2 else max(0, c - 1)
                val cNext = if (wrapU && c == cols - 1) 1 else min(cols - 1, c + 1)
                val iL = (baseVert + r * cols + cPrev) * stride
                val iR = (baseVert + r * cols + cNext) * stride
                val iD = (baseVert + rPrev * cols + c) * stride
                val iU = (baseVert + rNext * cols + c) * stride

                val tx = data[iR] - data[iL]
                val ty = data[iR + 1] - data[iL + 1]
                val tz = data[iR + 2] - data[iL + 2]
                val bx = data[iU] - data[iD]
                val by = data[iU + 1] - data[iD + 1]
                val bz = data[iU + 2] - data[iD + 2]

                var nx = ty * bz - tz * by
                var ny = tz * bx - tx * bz
                var nz = tx * by - ty * bx
                if (flipWinding) {
                    nx = -nx; ny = -ny; nz = -nz
                }
                val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                val dst = (baseVert + r * cols + c) * stride
                data[dst + 3] = nx / len
                data[dst + 4] = ny / len
                data[dst + 5] = nz / len
            }
        }
    }

    /**
     * Rebuilds Blossom's fitted 3D bra mesh from her live posed `blossomBreastsMesh` so cups,
     * gore, underbust band, and shoulder straps conform smoothly to every breast size & pose.
     */
    fun updateBraMesh(
        braMesh: DynamicGlMesh,
        breastsMesh: DynamicGlMesh
    ) {
        val data = braMesh.vertexData
        val breastsData = breastsMesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val vertsPerBreastSide = BlossomUpperBodyBuilder.BREAST_COLS * BlossomUpperBodyBuilder.BREAST_ROWS

        val sample = FloatArray(6)
        val nbr = FloatArray(6)
        val tmpPos = FloatArray(3)
        val tmpNrm = FloatArray(3)

        // Track key live anchor coordinates from both cups so gore, band, and straps weld seamlessly!
        val leftMedialX = FloatArray(CUP_ROWS)
        val leftMedialY = FloatArray(CUP_ROWS)
        val leftMedialZ = FloatArray(CUP_ROWS)
        val rightMedialX = FloatArray(CUP_ROWS)
        val rightMedialY = FloatArray(CUP_ROWS)
        val rightMedialZ = FloatArray(CUP_ROWS)

        val leftStrapApex = FloatArray(3)
        val rightStrapApex = FloatArray(3)
        var minUnderwireY = Float.POSITIVE_INFINITY
        var wingBotY = 3.16f
        var wingTopY = 3.68f

        // ---------------------------------------------------------------------
        // 1. LEFT & RIGHT MOLDED SWEETHEART / DEMI BRA CUPS
        // ---------------------------------------------------------------------
        for (sideIdx in 0..1) {
            val side = if (sideIdx == 0) -1f else 1f
            val cupBaseVert = if (sideIdx == 0) LEFT_CUP_VERT_START else RIGHT_CUP_VERT_START
            val breastOffset = sideIdx * vertsPerBreastSide

            for (r in 0 until CUP_ROWS) {
                val cv = r.toFloat() / (CUP_ROWS - 1)
                for (c in 0 until CUP_COLS) {
                    val cu = c.toFloat() / (CUP_COLS - 1)
                    val disk = evaluateCupDiskCoords(side, cu, cv)
                    val ex = disk[0]
                    val ey = disk[1]

                    sampleLiveBreastSurface(breastsData, breastOffset, ex, ey, sample)
                    val bx = sample[0]; val by = sample[1]; val bz = sample[2]
                    val bnx = sample[3]; val bny = sample[4]; val bnz = sample[5]

                    // Smoothly mold across the central nipple peak so the bra reads as sleek padded satin
                    // while strictly staying outside the live nipple surface (zero poke-through!)
                    val centerDist = sqrt(ex * ex + ey * ey)
                    var moldLift = 0f
                    if (centerDist < 0.30f) {
                        val tapR = 0.058f
                        var avgDot = 0f
                        val taps = arrayOf(
                            ex + tapR to ey,
                            ex - tapR to ey,
                            ex to ey + tapR,
                            ex to ey - tapR
                        )
                        for ((tx, ty) in taps) {
                            sampleLiveBreastSurface(breastsData, breastOffset, tx, ty, nbr)
                            val dot = (nbr[0] - bx) * bnx + (nbr[1] - by) * bny + (nbr[2] - bz) * bnz
                            avgDot += dot
                        }
                        avgDot *= 0.25f
                        // Gently fill around the areola groove (positive avgDot) without ever dipping inward
                        moldLift = max(0f, avgDot * 0.55f) * (1f - smoothStep(0.14f, 0.30f, centerDist))
                    }

                    // Fabric thickness + molded cup loft + subtle rolled hem along underwire & neckline
                    val cupLoft = 0.028f + 0.008f * sin(cv * PI.toFloat())
                    val underwireBead = 0.006f * (1f - smoothStep(0.0f, 0.09f, cv))
                    val necklineHem = 0.004f * smoothStep(0.86f, 1.0f, cv)
                    val totalOffset = cupLoft + moldLift + underwireBead + necklineHem

                    tmpPos[0] = bx + bnx * totalOffset
                    tmpPos[1] = by + bny * totalOffset
                    tmpPos[2] = bz + bnz * totalOffset

                    // Ensure cup perimeter clears ribcage cleanly even at minimal breast size
                    if (cv < 0.14f || cu < 0.10f || cu > 0.90f) {
                        val dTorso = evalBraTorsoSdf(tmpPos[0], tmpPos[1], tmpPos[2])
                        if (dTorso < 0.022f) {
                            evalBraTorsoNormal(tmpPos[0], tmpPos[1], tmpPos[2], tmpNrm)
                            val push = (0.022f - dTorso) * 1.04f
                            tmpPos[0] += tmpNrm[0] * push
                            tmpPos[1] += tmpNrm[1] * push
                            tmpPos[2] += tmpNrm[2] * push
                        }
                    }

                    // Contact AO: subtle crease shading along the underwire & medial cleavage
                    val underAo = 1f - 0.18f * (1f - smoothStep(0.0f, 0.14f, cv))
                    val cleaveAo = 1f - 0.12f * (1f - smoothStep(0.0f, 0.18f, cu))
                    val ao = (underAo * cleaveAo).coerceIn(0.66f, 1.0f)

                    val dst = (cupBaseVert + r * CUP_COLS + c) * stride
                    data[dst] = tmpPos[0]
                    data[dst + 1] = tmpPos[1]
                    data[dst + 2] = tmpPos[2]
                    data[dst + 3] = bnx
                    data[dst + 4] = bny
                    data[dst + 5] = bnz
                    data[dst + 6] = cu
                    data[dst + 7] = cv
                    data[dst + 8] = ao
                    data[dst + 9] = PART_CUP

                    if (c == 0) {
                        if (sideIdx == 0) {
                            leftMedialX[r] = tmpPos[0]; leftMedialY[r] = tmpPos[1]; leftMedialZ[r] = tmpPos[2]
                        } else {
                            rightMedialX[r] = tmpPos[0]; rightMedialY[r] = tmpPos[1]; rightMedialZ[r] = tmpPos[2]
                        }
                    }
                    if (r == 0) {
                        minUnderwireY = min(minUnderwireY, tmpPos[1])
                    }
                    if (sideIdx == 1 && c == CUP_COLS - 1) {
                        if (r == 0) wingBotY = tmpPos[1]
                        if (r == CUP_ROWS - 1) wingTopY = tmpPos[1]
                    }
                    // Strap attachment sits at upper-outer cup peak (s = +0.48 -> cu = 0.74, top row)
                    if (r == CUP_ROWS - 2 && c == ((CUP_COLS - 1) * 0.74f).toInt()) {
                        if (sideIdx == 0) {
                            leftStrapApex[0] = tmpPos[0]; leftStrapApex[1] = tmpPos[1]; leftStrapApex[2] = tmpPos[2]
                        } else {
                            rightStrapApex[0] = tmpPos[0]; rightStrapApex[1] = tmpPos[1]; rightStrapApex[2] = tmpPos[2]
                        }
                    }
                }
            }

            recomputeGridNormals(data, cupBaseVert, CUP_COLS, CUP_ROWS, flipWinding = (sideIdx == 0))
        }

        // ---------------------------------------------------------------------
        // 2. CENTER STERNUM GORE BRIDGE + 3D SATIN BOW ACCENT
        // ---------------------------------------------------------------------
        for (r in 0 until GORE_ROWS) {
            val gv = r.toFloat() / (GORE_ROWS - 1)
            val cupRowF = gv * (CUP_ROWS - 1)
            val cr0 = cupRowF.toInt().coerceIn(0, CUP_ROWS - 2)
            val crt = (cupRowF - cr0).coerceIn(0f, 1f)

            val lx = leftMedialX[cr0] * (1f - crt) + leftMedialX[cr0 + 1] * crt
            val ly = leftMedialY[cr0] * (1f - crt) + leftMedialY[cr0 + 1] * crt
            val lz = leftMedialZ[cr0] * (1f - crt) + leftMedialZ[cr0 + 1] * crt
            val rx = rightMedialX[cr0] * (1f - crt) + rightMedialX[cr0 + 1] * crt
            val ry = rightMedialY[cr0] * (1f - crt) + rightMedialY[cr0 + 1] * crt
            val rz = rightMedialZ[cr0] * (1f - crt) + rightMedialZ[cr0 + 1] * crt

            // Slight overlap into both medial cup edges so there is zero hairline crack
            val lxPad = lx - 0.014f
            val rxPad = rx + 0.014f

            for (c in 0 until GORE_COLS) {
                val gu = c.toFloat() / (GORE_COLS - 1)
                val gx = lxPad + (rxPad - lxPad) * gu
                // Gentle V-dip at the upper sweetheart neckline center
                val centerArc = sin(gu * PI.toFloat())
                val gy = (ly + (ry - ly) * gu) - 0.035f * centerArc * gv
                val edgeZ = lz + (rz - lz) * gu

                val chest = BlossomSdfBodyBuilder.sampleTorsoChestWallWrapped(gx, gy)
                val sternumMinZ = chest.z + 0.024f
                // Subtle 3D satin center bow knot right at top-center of gore
                val bowDx = (gu - 0.5f) / 0.22f
                val bowDy = (gv - 0.78f) / 0.16f
                val bowRelief = 0.013f * exp(-(bowDx * bowDx + bowDy * bowDy))
                val gz = max(sternumMinZ, edgeZ - 0.012f * centerArc) + bowRelief

                val dst = (GORE_VERT_START + r * GORE_COLS + c) * stride
                data[dst] = gx
                data[dst + 1] = gy
                data[dst + 2] = gz
                data[dst + 6] = gu
                data[dst + 7] = gv
                data[dst + 8] = (0.84f + 0.12f * centerArc).coerceIn(0.75f, 1.0f)
                data[dst + 9] = PART_GORE
            }
        }
        recomputeGridNormals(data, GORE_VERT_START, GORE_COLS, GORE_ROWS, flipWinding = false)

        // ---------------------------------------------------------------------
        // 3. 360-DEGREE WRAP-AROUND UNDERBUST BAND & SIDE/BACK WINGS
        // ---------------------------------------------------------------------
        val frontBandBotY = (minUnderwireY - 0.155f).coerceIn(2.60f, 2.88f)
        val frontBandTopY = (minUnderwireY + 0.10f).coerceIn(2.90f, 3.22f)
        val backBandBotY = 3.18f
        val backBandTopY = 3.52f
        val safeWingTopY = wingTopY.coerceIn(3.52f, 3.88f)
        val safeWingBotY = min(wingBotY, frontBandBotY + 0.22f).coerceIn(2.85f, 3.25f)

        val leftBackBandAnchor = FloatArray(3)
        val rightBackBandAnchor = FloatArray(3)

        for (r in 0 until BAND_ROWS) {
            val bv = r.toFloat() / (BAND_ROWS - 1)
            val edgeBead = 0.004f * (1f - sin(bv * PI.toFloat()))
            for (c in 0 until BAND_COLS) {
                val bu = c.toFloat() / (BAND_COLS - 1)
                val theta = bu * 2f * PI.toFloat() // 0 = front sternum, PI/2 = right wing, PI = center back
                val cosT = cos(theta)
                val absSinT = abs(sin(theta))

                // Smooth height contour: low under front underwires -> sweeps gracefully up under the
                // lateral cup wings -> tapers smoothly into classic bra back strap height
                val backW = smoothStep(0.15f, -0.55f, cosT)
                val wingBell = exp(-((absSinT - 0.94f) / 0.28f).let { it * it }) * smoothStep(-0.45f, 0.35f, cosT)

                val yBot = frontBandBotY * (1f - backW) + backBandBotY * backW +
                    (safeWingBotY - frontBandBotY) * 0.45f * wingBell
                val yTopBase = frontBandTopY * (1f - backW) + backBandTopY * backW
                val yTop = yTopBase + (safeWingTopY - yTopBase) * wingBell
                val y = yBot + (yTop - yBot) * bv

                // Slight extra clearance at front/side overlap with lower cup edges so band sits cleanly
                val clearance = 0.022f + edgeBead
                sampleTorsoBandPoint(theta, y, clearance, tmpPos, tmpNrm)

                val ao = (0.86f + 0.10f * sin(bv * PI.toFloat()) - 0.10f * backW).coerceIn(0.68f, 0.98f)
                val dst = (BAND_VERT_START + r * BAND_COLS + c) * stride
                data[dst] = tmpPos[0]
                data[dst + 1] = tmpPos[1]
                data[dst + 2] = tmpPos[2]
                data[dst + 3] = tmpNrm[0]
                data[dst + 4] = tmpNrm[1]
                data[dst + 5] = tmpNrm[2]
                data[dst + 6] = bu
                data[dst + 7] = bv
                data[dst + 8] = ao
                data[dst + 9] = PART_BAND

                // Record back strap anchor points on upper back band (~34 deg off spine on each side)
                if (r == BAND_ROWS - 2) {
                    if (abs(theta - (PI.toFloat() - 0.52f)) < (PI.toFloat() / BAND_COLS) * 1.1f) {
                        rightBackBandAnchor[0] = tmpPos[0]
                        rightBackBandAnchor[1] = tmpPos[1]
                        rightBackBandAnchor[2] = tmpPos[2]
                    }
                    if (abs(theta - (PI.toFloat() + 0.52f)) < (PI.toFloat() / BAND_COLS) * 1.1f) {
                        leftBackBandAnchor[0] = tmpPos[0]
                        leftBackBandAnchor[1] = tmpPos[1]
                        leftBackBandAnchor[2] = tmpPos[2]
                    }
                }
            }
        }
        recomputeGridNormals(data, BAND_VERT_START, BAND_COLS, BAND_ROWS, flipWinding = false, wrapU = true)

        // ---------------------------------------------------------------------
        // 4. LEFT & RIGHT CONTOURED ELASTIC SHOULDER STRAPS
        // ---------------------------------------------------------------------
        val spinePts = Array(STRAP_ROWS) { FloatArray(3) }
        val spineNrms = Array(STRAP_ROWS) { FloatArray(3) }

        for (sideIdx in 0..1) {
            val side = if (sideIdx == 0) -1f else 1f
            val strapBaseVert = if (sideIdx == 0) LEFT_STRAP_VERT_START else RIGHT_STRAP_VERT_START
            val frontAnchor = if (sideIdx == 0) leftStrapApex else rightStrapApex
            val backAnchor = if (sideIdx == 0) leftBackBandAnchor else rightBackBandAnchor

            // Build smooth spine from cup apex -> anterior clavicle -> over trapezius shoulder arch -> back band
            val p0x = frontAnchor[0]; val p0y = frontAnchor[1] - 0.02f; val p0z = frontAnchor[2]
            val shX = side * 0.88f
            val shY = 4.94f
            val shSpineZ = evalTorsoSpineZ(shY)
            // Control points for anterior ascent (t in 0..0.52) and posterior descent (t in 0.52..1.0)
            val pFrontMidX = p0x * 0.45f + shX * 0.55f
            val pFrontMidY = p0y * 0.42f + shY * 0.58f
            val frontMidChest = BlossomSdfBodyBuilder.sampleTorsoChestWallWrapped(pFrontMidX, pFrontMidY)
            val pFrontMidZ = frontMidChest.z + 0.045f

            val pTopZ = shSpineZ + 0.06f
            val pBackMidX = shX * 0.52f + backAnchor[0] * 0.48f
            val pBackMidY = shY * 0.50f + backAnchor[1] * 0.50f
            val pBackMidZ = BlossomBodyBuilder.mattressSurfaceZ(pBackMidY) + 0.030f

            for (r in 0 until STRAP_ROWS) {
                val t = r.toFloat() / (STRAP_ROWS - 1)
                if (t <= 0.54f) {
                    val u = t / 0.54f
                    val omu = 1f - u
                    tmpPos[0] = omu * omu * p0x + 2f * omu * u * pFrontMidX + u * u * shX
                    tmpPos[1] = omu * omu * p0y + 2f * omu * u * pFrontMidY + u * u * shY
                    tmpPos[2] = omu * omu * p0z + 2f * omu * u * pFrontMidZ + u * u * pTopZ
                } else {
                    val u = (t - 0.54f) / 0.46f
                    val omu = 1f - u
                    tmpPos[0] = omu * omu * shX + 2f * omu * u * pBackMidX + u * u * backAnchor[0]
                    tmpPos[1] = omu * omu * shY + 2f * omu * u * pBackMidY + u * u * backAnchor[1]
                    tmpPos[2] = omu * omu * pTopZ + 2f * omu * u * pBackMidZ + u * u * backAnchor[2]
                }

                // Keep front start welded tightly to cup apex, smoothly projecting the rest onto torso/shoulder SDF
                val sdfWeight = smoothStep(0.02f, 0.14f, t) * (1f - 0.65f * smoothStep(0.90f, 1.0f, t))
                if (sdfWeight > 0.001f) {
                    val origX = tmpPos[0]; val origY = tmpPos[1]; val origZ = tmpPos[2]
                    // Project toward surface then push cleanly outside by strap clearance
                    for (it in 0 until 6) {
                        val d = evalBraTorsoSdf(tmpPos[0], tmpPos[1], tmpPos[2])
                        evalBraTorsoNormal(tmpPos[0], tmpPos[1], tmpPos[2], tmpNrm)
                        val delta = (0.024f - d).coerceIn(-0.16f, 0.22f)
                        tmpPos[0] += tmpNrm[0] * delta
                        tmpPos[1] += tmpNrm[1] * delta
                        tmpPos[2] += tmpNrm[2] * delta
                    }
                    tmpPos[0] = origX + (tmpPos[0] - origX) * sdfWeight
                    tmpPos[1] = origY + (tmpPos[1] - origY) * sdfWeight
                    tmpPos[2] = origZ + (tmpPos[2] - origZ) * sdfWeight
                    pushOutsideBraTorso(tmpPos, clearance = 0.022f, outN = tmpNrm, iterations = 2)
                } else {
                    evalBraTorsoNormal(tmpPos[0], tmpPos[1], tmpPos[2], tmpNrm)
                }

                spinePts[r][0] = tmpPos[0]; spinePts[r][1] = tmpPos[1]; spinePts[r][2] = tmpPos[2]
                spineNrms[r][0] = tmpNrm[0]; spineNrms[r][1] = tmpNrm[1]; spineNrms[r][2] = tmpNrm[2]
            }

            // Light 2-pass smoothing on interior spine points so strap arcs like real elastic over the collarbone
            for (pass in 0 until 2) {
                for (r in 1 until STRAP_ROWS - 1) {
                    for (k in 0..2) {
                        spinePts[r][k] = spinePts[r - 1][k] * 0.24f + spinePts[r][k] * 0.52f + spinePts[r + 1][k] * 0.24f
                    }
                    pushOutsideBraTorso(spinePts[r], clearance = 0.022f, outN = spineNrms[r], iterations = 2)
                }
            }

            val strapHalfW = 0.056f
            val strapCrown = 0.008f
            for (r in 0 until STRAP_ROWS) {
                val t = r.toFloat() / (STRAP_ROWS - 1)
                val rPrev = max(0, r - 1)
                val rNext = min(STRAP_ROWS - 1, r + 1)
                var tx = spinePts[rNext][0] - spinePts[rPrev][0]
                var ty = spinePts[rNext][1] - spinePts[rPrev][1]
                var tz = spinePts[rNext][2] - spinePts[rPrev][2]
                val tLen = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-5f)
                tx /= tLen; ty /= tLen; tz /= tLen

                // Re-orthogonalize outward normal N against strap tangent T
                var nx = spineNrms[r][0]; var ny = spineNrms[r][1]; var nz = spineNrms[r][2]
                val nDotT = nx * tx + ny * ty + nz * tz
                nx -= tx * nDotT; ny -= ty * nDotT; nz -= tz * nDotT
                val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                nx /= nLen; ny /= nLen; nz /= nLen

                // Lateral binormal B = T x N guarantees B x T = +N (exact outward CCW on both sides!)
                var bx = ty * nz - tz * ny
                var by = tz * nx - tx * nz
                var bz = tx * ny - ty * nx
                val bLen = sqrt(bx * bx + by * by + bz * bz).coerceAtLeast(1e-5f)
                bx /= bLen; by /= bLen; bz /= bLen

                // Subtle flare right at cup apex join
                val widthHere = strapHalfW * (1f + 0.16f * (1f - smoothStep(0.0f, 0.10f, t)))

                for (c in 0 until STRAP_COLS) {
                    val su = c.toFloat() / (STRAP_COLS - 1)
                    val s = su * 2f - 1f
                    val crown = strapCrown * (1f - s * s).coerceAtLeast(0f)

                    tmpPos[0] = spinePts[r][0] + bx * (s * widthHere) + nx * crown
                    tmpPos[1] = spinePts[r][1] + by * (s * widthHere) + ny * crown
                    tmpPos[2] = spinePts[r][2] + bz * (s * widthHere) + nz * crown

                    // Guarantee strap edges stay outside clavicle/trapezius SDF and above mattress
                    if (t > 0.08f) {
                        val dEdge = evalBraTorsoSdf(tmpPos[0], tmpPos[1], tmpPos[2])
                        if (dEdge < 0.016f) {
                            val push = (0.016f - dEdge) * 1.05f
                            tmpPos[0] += nx * push
                            tmpPos[1] += ny * push
                            tmpPos[2] += nz * push
                        }
                    }
                    val minZ = BlossomBodyBuilder.mattressSurfaceZ(tmpPos[1]) + 0.018f
                    if (tmpPos[2] < minZ) {
                        tmpPos[2] = minZ
                    }

                    var vnx = nx + bx * (s * 0.28f)
                    var vny = ny + by * (s * 0.28f)
                    var vnz = nz + bz * (s * 0.28f)
                    val vnLen = sqrt(vnx * vnx + vny * vny + vnz * vnz).coerceAtLeast(1e-5f)
                    vnx /= vnLen; vny /= vnLen; vnz /= vnLen

                    val edgeShade = 0.88f + 0.12f * (1f - s * s)
                    val dst = (strapBaseVert + r * STRAP_COLS + c) * stride
                    data[dst] = tmpPos[0]
                    data[dst + 1] = tmpPos[1]
                    data[dst + 2] = tmpPos[2]
                    data[dst + 3] = vnx
                    data[dst + 4] = vny
                    data[dst + 5] = vnz
                    data[dst + 6] = su
                    data[dst + 7] = t
                    data[dst + 8] = (0.90f * edgeShade).coerceIn(0.74f, 1.0f)
                    data[dst + 9] = PART_STRAP
                }
            }
        }

        braMesh.commitVertices()
    }
}
// AI Studio sync refresh 2026-12-22
