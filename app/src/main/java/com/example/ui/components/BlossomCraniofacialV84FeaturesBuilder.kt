package com.example.ui.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v84.0 Milestone 2 — Precision Anatomical Eyelid Waterline/Caruncle & 3D Oral Interior Builder.
 *
 * Strictly isolated to `betaV84CraniofacialSdf` so `v83` remains 100% bit-identical when toggled
 * off in Beta Lab:
 *  1. [buildV84EyelidWaterlineMesh] / [buildV84EyelidWaterlineClosedPose]:
 *     Replaces the legacy protruding `v83EyelidRimsMesh` (which extended to `maxU = 1.02` and poked
 *     past `v84`'s lateral canthus). Strictly bounded to `eyeU in [-0.95, +0.90]` and tucked flush
 *     inside `v84`'s rolled 3D tarsal lid margins (`R <= EYE_RADIUS + 0.0115f < lidShellR`), adding
 *     a realistic moist pink inner waterline & soft medial lacrimal caruncle with ZERO outer tail!
 *  2. [buildV84MouthInteriorMesh] / [buildV84MouthInteriorOpenPose]:
 *     Calibrated directly to `v84`'s true 3D rolled-lip & recessed oral-sleeve topology:
 *      - Warm dark-rose curved palatal/pharyngeal vault enclosing the deep oral cavity.
 *      - High-resolution curved upper dental arch (44x10) with realistic feminine tooth proportions
 *        (gently prominent central incisors, delicate laterals & canines, scalloped pink gumline
 *        tucked cleanly beneath the lifted upper lip so natural ivory teeth read clearly when open).
 *      - Curved lower dental arch (40x10) rotating cleanly with the TMJ mandible.
 *      - SOLID, CLOSED, PLUMP 3D ORGANIC TONGUE (full 360-deg dorsal + ventral + rounded tip +
 *        sublingual floor volume — NEVER a floating 2D polygon ribbon!) resting naturally on the
 *        lower oral floor behind the lower incisors and rolled lower lip.
 */
internal object BlossomCraniofacialV84FeaturesBuilder {

    private const val WATERLINE_COLS = 36
    private const val WATERLINE_ROWS = 7

    private const val EYE_CX = BlossomCraniofacialV84Builder.EYE_CENTER_X
    private const val EYE_CY = BlossomCraniofacialV84Builder.EYE_CENTER_Y
    private const val EYE_CZ = BlossomCraniofacialV84Builder.EYE_CENTER_Z
    private const val EYE_R = BlossomCraniofacialV84Builder.EYE_RADIUS
    private const val EYE_HALF_W = BlossomCraniofacialV84Builder.EYE_HALF_W

    // -------------------------------------------------------------------------
    // 1. PRECISION v84 INNER WATERLINE & MEDIAL LACRIMAL CARUNCLE COLLAR
    //    Strictly inside eyeU in [-0.95, +0.90] & flush behind v84 rolled lid skin
    // -------------------------------------------------------------------------

    private fun evaluateWaterlinePointLocal(
        side: Float,
        isUpper: Boolean,
        eyeU: Float,
        v: Float, // 0=tucked moist inner waterline hugging eyeball -> 0.45=rolled margin edge -> 1.0=tucked inside head lid skin
        closedPose: Boolean,
        refinedBaseline: Boolean = false
    ): FloatArray {
        val uMaxClamp = if (closedPose) 0.78f else 0.84f
        val u = eyeU.coerceIn(-0.92f, uMaxClamp)
        val upperY = BlossomCraniofacialV84Builder.evaluateV84UpperCutY(u, refinedBaseline)
        val lowerY = BlossomCraniofacialV84Builder.evaluateV84LowerCutY(u, refinedBaseline)
        val seamY = lowerY + 0.0012f

        val lx = side * (EYE_CX + u * EYE_HALF_W)
        // Taper smoothly into both tapered almond canthi (upperY & lowerY naturally converge to 0 at u=+-0.94!)
        val outerTaper = smoothStep(uMaxClamp + 0.01f, 0.48f, u)
        val innerTaper = smoothStep(-0.93f, -0.68f, u)
        val spanTaper = outerTaper * innerTaper

        val baseMarginY = if (isUpper) {
            if (closedPose) seamY - 0.0012f else upperY - 0.0004f
        } else {
            lowerY + 0.0004f
        }
        val dirY = if (isUpper) 1f else -1f
        val thickSpan = (if (isUpper) 0.0094f else 0.0086f) * (0.14f + 0.86f * spanTaper)
        val yCurve = if (v < 0.30f) {
            val tIn = v / 0.30f
            -0.0015f * (1f - tIn) * spanTaper
        } else {
            val tOut = (v - 0.30f) / 0.70f
            thickSpan * (0.30f * tOut * tOut + 0.70f * tOut)
        }
        val ly = baseMarginY + dirY * yCurve

        val dxE = lx - side * EYE_CX
        val dyE = ly - EYE_CY
        val rad2 = dxE * dxE + dyE * dyE

        // Hug eyeball cleanly at v=0, crest softly at v=0.38, then tuck strictly BEHIND v84 lid skin
        // When closed, retract cleanly behind the closed upper lid so ZERO outer-corner wing peeks out!
        val crestBoost = sin(smoothStep(0.0f, 0.92f, v) * PI.toFloat()) *
            (if (isUpper) 0.0044f else 0.0038f) * (0.14f + 0.86f * spanTaper) * (if (closedPose) 0.40f else 1f)
        val closedRetract = if (closedPose) -0.0034f - 0.0068f * smoothStep(0.46f, 0.78f, u) else 0f
        val outerRetract = -0.0046f * smoothStep(0.50f, 1.0f, v) - 0.0058f * (1f - outerTaper) + closedRetract
        // Subtle anatomical medial caruncle pillow filling the inner tear-duct cleanly from front & below
        val caruncleBoost = if (!closedPose && u < -0.66f) {
            0.0034f * exp(-((u + 0.84f) / 0.10f).let { it * it }) * sin(v * PI.toFloat())
        } else 0f
        val minWrapR = if (closedPose) EYE_R - 0.0024f else EYE_R + 0.0008f - 0.0006f * smoothStep(0.70f, 0.84f, u)
        val wrapR = (EYE_R + 0.0026f + crestBoost + outerRetract + caruncleBoost).coerceAtLeast(minWrapR)
        val safeRad2 = rad2.coerceAtMost(wrapR * wrapR - 0.0003f)
        val lz = EYE_CZ + sqrt((wrapR * wrapR - safeRad2).coerceAtLeast(0.0003f))
        return floatArrayOf(lx, ly, lz)
    }

    fun buildV84EyelidWaterlineMesh(refinedBaseline: Boolean = false): DynamicGlMesh {
        val vertsPerStrip = WATERLINE_COLS * WATERLINE_ROWS
        val trisPerStrip = (WATERLINE_COLS - 1) * (WATERLINE_ROWS - 1) * 6
        val mesh = DynamicGlMesh(vertsPerStrip * 4, trisPerStrip * 4)
        val indices = ShortArray(trisPerStrip * 4)
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        data class StripCfg(val side: Float, val isUpper: Boolean)
        val strips = listOf(
            StripCfg(-1f, true),
            StripCfg(-1f, false),
            StripCfg(+1f, true),
            StripCfg(+1f, false)
        )

        var idxOut = 0
        for (sIdx in strips.indices) {
            val cfg = strips[sIdx]
            val baseVert = sIdx * vertsPerStrip
            val grid = Array(WATERLINE_ROWS) { Array(WATERLINE_COLS) { FloatArray(3) } }
            for (r in 0 until WATERLINE_ROWS) {
                val v = r.toFloat() / (WATERLINE_ROWS - 1)
                for (c in 0 until WATERLINE_COLS) {
                    val u01 = c.toFloat() / (WATERLINE_COLS - 1)
                    val eyeU = -0.92f + 1.76f * u01 // [-0.92 .. +0.84]: strictly inside outer canthus!
                    grid[r][c] = evaluateWaterlinePointLocal(cfg.side, cfg.isUpper, eyeU, v, closedPose = false, refinedBaseline = refinedBaseline)
                }
            }

            // Ensure outward +Z CCW winding on every strip
            val midR = WATERLINE_ROWS / 2
            val midC = WATERLINE_COLS / 2
            val p00 = grid[midR][midC]
            val p10 = grid[midR][midC + 1]
            val p01 = grid[midR + 1][midC]
            val cz = (p10[0] - p00[0]) * (p01[1] - p00[1]) - (p10[1] - p00[1]) * (p01[0] - p00[0])
            val flipWinding = cz < 0f

            for (r in 0 until WATERLINE_ROWS - 1) {
                for (c in 0 until WATERLINE_COLS - 1) {
                    val i0 = (baseVert + r * WATERLINE_COLS + c).toShort()
                    val i1 = (baseVert + r * WATERLINE_COLS + c + 1).toShort()
                    val i2 = (baseVert + (r + 1) * WATERLINE_COLS + c).toShort()
                    val i3 = (baseVert + (r + 1) * WATERLINE_COLS + c + 1).toShort()
                    if (!flipWinding) {
                        indices[idxOut++] = i0; indices[idxOut++] = i1; indices[idxOut++] = i2
                        indices[idxOut++] = i1; indices[idxOut++] = i3; indices[idxOut++] = i2
                    } else {
                        indices[idxOut++] = i0; indices[idxOut++] = i2; indices[idxOut++] = i1
                        indices[idxOut++] = i1; indices[idxOut++] = i2; indices[idxOut++] = i3
                    }
                }
            }

            for (r in 0 until WATERLINE_ROWS) {
                val rPrev = max(0, r - 1)
                val rNext = min(WATERLINE_ROWS - 1, r + 1)
                val v = r.toFloat() / (WATERLINE_ROWS - 1)
                for (c in 0 until WATERLINE_COLS) {
                    val cPrev = max(0, c - 1)
                    val cNext = min(WATERLINE_COLS - 1, c + 1)
                    val u01 = c.toFloat() / (WATERLINE_COLS - 1)
                    val eyeU = -0.92f + 1.76f * u01

                    val pL = grid[r][cPrev]; val pR = grid[r][cNext]
                    val pD = grid[rPrev][c]; val pU = grid[rNext][c]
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

                    val pt = grid[r][c]
                    val wPt = BlossomUpperBodyBuilder.v84HeadLocalToWorld(pt[0], pt[1], pt[2])
                    val wN = BlossomUpperBodyBuilder.headNormalToWorld(nx, ny, nz)

                    // Natural moist pink inner waterline & soft lacrimal caruncle; subtle tightline on upper rim
                    val innerWaterlineW = (1f - smoothStep(0.08f, 0.56f, v)) * smoothStep(0.88f, 0.55f, eyeU)
                    val caruncleW = (1f - smoothStep(-0.88f, -0.68f, eyeU)) * (1f - smoothStep(0.25f, 0.78f, v))
                    val upperTightlineW = if (cfg.isUpper) {
                        smoothStep(0.18f, 0.44f, v) * (1f - smoothStep(0.56f, 0.85f, v)) *
                            smoothStep(0.86f, 0.48f, abs(eyeU))
                    } else 0f

                    val mucosa = (innerWaterlineW * (if (cfg.isUpper) 0.24f else 0.36f) + caruncleW * 0.46f).coerceIn(0f, 0.62f)
                    val wetness = (0.025f + innerWaterlineW * 0.16f + caruncleW * 0.14f).coerceIn(0.02f, 0.28f)
                    val ao = (0.94f - upperTightlineW * 0.46f - (1f - smoothStep(0.0f, 0.22f, v)) * 0.12f).coerceIn(0.36f, 0.98f)
                    val pigment = (0.012f + upperTightlineW * 0.55f).coerceIn(0.01f, 0.62f)

                    val dst = (baseVert + r * WATERLINE_COLS + c) * stride
                    data[dst] = wPt[0]; data[dst + 1] = wPt[1]; data[dst + 2] = wPt[2]
                    data[dst + 3] = wN[0]; data[dst + 4] = wN[1]; data[dst + 5] = wN[2]
                    data[dst + 6] = mucosa
                    data[dst + 7] = wetness
                    data[dst + 8] = ao
                    data[dst + 9] = pigment
                }
            }
        }

        mesh.setIndices(indices)
        mesh.commitVertices()
        return mesh
    }

    fun buildV84EyelidWaterlineClosedPose(
        waterlineMesh: DynamicGlMesh,
        refinedBaseline: Boolean = false
    ): Triple<FloatArray, BooleanArray, BooleanArray> {
        val vertsPerStrip = WATERLINE_COLS * WATERLINE_ROWS
        val vCount = waterlineMesh.vertexCount
        val closed = FloatArray(vCount * 6)
        val isRight = BooleanArray(vCount)
        val isUpper = BooleanArray(vCount)

        data class StripCfg(val side: Float, val upper: Boolean)
        val strips = listOf(
            StripCfg(-1f, true),
            StripCfg(-1f, false),
            StripCfg(+1f, true),
            StripCfg(+1f, false)
        )
        val idxBuf = waterlineMesh.indexBuffer
        val trisPerStrip = (WATERLINE_COLS - 1) * (WATERLINE_ROWS - 1) * 6

        for (sIdx in strips.indices) {
            val cfg = strips[sIdx]
            val baseVert = sIdx * vertsPerStrip
            val grid = Array(WATERLINE_ROWS) { Array(WATERLINE_COLS) { FloatArray(3) } }
            for (r in 0 until WATERLINE_ROWS) {
                val v = r.toFloat() / (WATERLINE_ROWS - 1)
                for (c in 0 until WATERLINE_COLS) {
                    val u01 = c.toFloat() / (WATERLINE_COLS - 1)
                    val eyeU = -0.92f + 1.695f * u01 // [-0.92 .. +0.775]: strictly monotonic & tucked behind closed outer lid!
                    grid[r][c] = evaluateWaterlinePointLocal(cfg.side, cfg.upper, eyeU, v, closedPose = true, refinedBaseline = refinedBaseline)
                }
            }
            val secondVert = idxBuf.get(sIdx * trisPerStrip + 1).toInt() and 0xFFFF
            val flipWinding = secondVert != (baseVert + 1)

            for (r in 0 until WATERLINE_ROWS) {
                val rPrev = max(0, r - 1)
                val rNext = min(WATERLINE_ROWS - 1, r + 1)
                for (c in 0 until WATERLINE_COLS) {
                    val cPrev = max(0, c - 1)
                    val cNext = min(WATERLINE_COLS - 1, c + 1)
                    val pL = grid[r][cPrev]; val pR = grid[r][cNext]
                    val pD = grid[rPrev][c]; val pU = grid[rNext][c]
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

                    val vIdx = baseVert + r * WATERLINE_COLS + c
                    val pt = grid[r][c]
                    val wPt = BlossomUpperBodyBuilder.v84HeadLocalToWorld(pt[0], pt[1], pt[2])
                    val wN = BlossomUpperBodyBuilder.headNormalToWorld(nx, ny, nz)
                    val d = vIdx * 6
                    closed[d] = wPt[0]; closed[d + 1] = wPt[1]; closed[d + 2] = wPt[2]
                    closed[d + 3] = wN[0]; closed[d + 4] = wN[1]; closed[d + 5] = wN[2]
                    isRight[vIdx] = cfg.side > 0f
                    isUpper[vIdx] = cfg.upper
                }
            }
        }
        return Triple(closed, isRight, isUpper)
    }

    // -------------------------------------------------------------------------
    // 2. HIGH-REALISM v84 3D ORAL INTERIOR:
    //    Warm Palatal Vault + Sculpted Feminine Upper/Lower Dental Arches +
    //    SOLID CLOSED 3D ORGANIC TONGUE WITH VENTRAL UNDERSIDE & SUBLINGUAL FLOOR
    // -------------------------------------------------------------------------

    fun buildV84MouthInteriorMesh(refinedBaseline: Boolean = false): BlossomFaceHairV4Builder.MouthInteriorBuildResult {
        val vaultCols = 20; val vaultRows = 14
        val upperCols = 56; val upperRows = 10
        val lowerCols = 40; val lowerRows = 10
        // Closed 3D organic tongue: 32 circumferential columns (wrapping 360 deg dorsal -> lateral -> ventral -> lateral -> dorsal)
        // x 20 longitudinal rows (deep pharyngeal root -> plump rounded anterior tip -> sublingual closure!)
        val tongueCols = 32; val tongueRows = 20

        val vVault = vaultCols * vaultRows
        val vUpper = upperCols * upperRows
        val vLower = lowerCols * lowerRows
        val vTongue = tongueCols * tongueRows

        val tVault = (vaultCols - 1) * (vaultRows - 1) * 6
        val tUpper = (upperCols - 1) * (upperRows - 1) * 6
        val tLower = (lowerCols - 1) * (lowerRows - 1) * 6
        val tTongue = (tongueCols - 1) * (tongueRows - 1) * 6

        val totalVerts = vVault + vUpper + vLower + vTongue
        val totalIndices = tVault + tUpper + tLower + tTongue
        val mesh = DynamicGlMesh(totalVerts, totalIndices)
        val indices = ShortArray(totalIndices)
        val data = mesh.vertexData
        val jawWeights = FloatArray(totalVerts)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        var idxOut = 0

        fun emitGridPart(
            baseVert: Int,
            cols: Int,
            rows: Int,
            grid: Array<Array<FloatArray>>,
            mat0: Array<FloatArray>,
            mat1: Array<FloatArray>,
            mat2: Array<FloatArray>,
            mat3: Float,
            jawWGrid: Array<FloatArray>,
            desiredOutDir: FloatArray,
            wrapCols: Boolean = false
        ) {
            val shapeTmp = FloatArray(2)
            val midR = rows / 2
            val midC = if (wrapCols) 0 else cols / 2
            val p00 = grid[midR][midC]
            val p10 = grid[midR][(midC + 1).coerceAtMost(cols - 1)]
            val p01 = grid[(midR + 1).coerceAtMost(rows - 1)][midC]
            val eCx = p10[0] - p00[0]; val eCy = p10[1] - p00[1]; val eCz = p10[2] - p00[2]
            val eRx = p01[0] - p00[0]; val eRy = p01[1] - p00[1]; val eRz = p01[2] - p00[2]
            val cx = eCy * eRz - eCz * eRy
            val cy = eCz * eRx - eCx * eRz
            val cz = eCx * eRy - eCy * eRx
            val flipWinding = (cx * desiredOutDir[0] + cy * desiredOutDir[1] + cz * desiredOutDir[2]) < 0f

            for (r in 0 until rows - 1) {
                for (c in 0 until cols - 1) {
                    val i0 = (baseVert + r * cols + c).toShort()
                    val i1 = (baseVert + r * cols + c + 1).toShort()
                    val i2 = (baseVert + (r + 1) * cols + c).toShort()
                    val i3 = (baseVert + (r + 1) * cols + c + 1).toShort()
                    if (!flipWinding) {
                        indices[idxOut++] = i0; indices[idxOut++] = i1; indices[idxOut++] = i2
                        indices[idxOut++] = i1; indices[idxOut++] = i3; indices[idxOut++] = i2
                    } else {
                        indices[idxOut++] = i0; indices[idxOut++] = i2; indices[idxOut++] = i1
                        indices[idxOut++] = i1; indices[idxOut++] = i2; indices[idxOut++] = i3
                    }
                }
            }

            for (r in 0 until rows) {
                val rPrev = max(0, r - 1)
                val rNext = min(rows - 1, r + 1)
                for (c in 0 until cols) {
                    val cPrev = if (wrapCols && c == 0) cols - 2 else max(0, c - 1)
                    val cNext = if (wrapCols && c == cols - 1) 1 else min(cols - 1, c + 1)
                    val pL = grid[r][cPrev]; val pR = grid[r][cNext]
                    val pD = grid[rPrev][c]; val pU = grid[rNext][c]
                    val dcx = pR[0] - pL[0]; val dcy = pR[1] - pL[1]; val dcz = pR[2] - pL[2]
                    val drx = pU[0] - pD[0]; val dry = pU[1] - pD[1]; val drz = pU[2] - pD[2]
                    var nx = dcy * drz - dcz * dry
                    var ny = dcz * drx - dcx * drz
                    var nz = dcx * dry - dcy * drx
                    if (flipWinding) {
                        nx = -nx; ny = -ny; nz = -nz
                    }
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz)
                    if (nLen > 1e-5f) {
                        nx /= nLen; ny /= nLen; nz /= nLen
                    } else {
                        nx = desiredOutDir[0]; ny = desiredOutDir[1]; nz = desiredOutDir[2]
                    }

                    val pt = grid[r][c]
                    // Follow the v85 forward-projected lips so teeth/tongue keep their depth behind them
                    val ptZ = pt[2] + BlossomCraniofacialV84Builder.lowerFaceForwardShift(pt[1], pt[2])
                    // ...and the v86 reference-head shape field around the mouth
                    BlossomFaceShapeField.forward(pt[0], pt[1], ptZ, shapeTmp)
                    val wPt = BlossomUpperBodyBuilder.v84HeadLocalToWorld(shapeTmp[0], pt[1], shapeTmp[1])
                    val wN = BlossomUpperBodyBuilder.headNormalToWorld(nx, ny, nz)
                    val vIdx = baseVert + r * cols + c
                    val dst = vIdx * stride
                    data[dst] = wPt[0]; data[dst + 1] = wPt[1]; data[dst + 2] = wPt[2]
                    data[dst + 3] = wN[0]; data[dst + 4] = wN[1]; data[dst + 5] = wN[2]
                    data[dst + 6] = mat0[r][c]
                    data[dst + 7] = mat1[r][c]
                    data[dst + 8] = mat2[r][c]
                    data[dst + 9] = mat3
                    jawWeights[vIdx] = jawWGrid[r][c]
                }
            }
        }

        // --- Part 1: Warm Recessed Curved Oral Vault / Palate Dome ---
        // Seated cleanly behind the dental arches & solid tongue inside v84's oral cavity sleeve
        val vaultGrid = Array(vaultRows) { Array(vaultCols) { FloatArray(3) } }
        val vaultM0 = Array(vaultRows) { FloatArray(vaultCols) }
        val vaultM1 = Array(vaultRows) { FloatArray(vaultCols) }
        val vaultM2 = Array(vaultRows) { FloatArray(vaultCols) }
        val vaultJaw = Array(vaultRows) { FloatArray(vaultCols) }
        for (r in 0 until vaultRows) {
            val v = r.toFloat() / (vaultRows - 1) // 0=floor -> 1=palate roof
            val yNorm = v * 2f - 1f
            for (c in 0 until vaultCols) {
                val u = c.toFloat() / (vaultCols - 1)
                val xNorm = u * 2f - 1f
                val rad = sqrt((xNorm * xNorm + yNorm * yNorm).coerceAtMost(1.5f))
                val ovalXMod = 0.68f + 0.32f * cos(yNorm * 1.15f)
                val lx = xNorm * 0.140f * ovalXMod
                val ly = -0.456f + yNorm * 0.112f
                val lz = 0.335f + 0.175f * smoothStep(0.18f, 1.12f, rad)
                vaultGrid[r][c] = floatArrayOf(lx, ly, lz)
                vaultM0[r][c] = v
                vaultM1[r][c] = u
                vaultM2[r][c] = (0.36f + 0.30f * smoothStep(0.25f, 1.0f, rad)).coerceIn(0.32f, 0.70f)
                // Gently stretch lower oral floor with jaw so floor stays closed behind lower lip
                vaultJaw[r][c] = (1f - smoothStep(0.05f, 0.45f, v)) * 0.55f
            }
        }
        emitGridPart(0, vaultCols, vaultRows, vaultGrid, vaultM0, vaultM1, vaultM2, 0.0f, vaultJaw, floatArrayOf(0f, 0f, 1f))

        // --- Part 2: Sculpted Curved Upper Dental Arch (10 anatomically proportioned feminine teeth + gumline) ---
        // Seated naturally behind v84's upper lip (central labial face lz ~ 0.680 << upper lip lz ~ 0.748,
        // incisal tips at ly ~ -0.422 so natural white upper teeth frame the open mouth just like the reference!)
        val upperGrid = Array(upperRows) { Array(upperCols) { FloatArray(3) } }
        val upperM0 = Array(upperRows) { FloatArray(upperCols) } // 0=upper gum -> 1=incisal biting edge
        val upperM1 = Array(upperRows) { FloatArray(upperCols) } // interdental embrasure factor
        val upperM2 = Array(upperRows) { FloatArray(upperCols) } // AO
        val upperJaw = Array(upperRows) { FloatArray(upperCols) { 0f } }
        for (r in 0 until upperRows) {
            val v = r.toFloat() / (upperRows - 1)
            for (c in 0 until upperCols) {
                val u = c.toFloat() / (upperCols - 1)
                val uS = u * 2f - 1f // -1..+1 across arch
                val absU = abs(uS)
                val archAng = uS * 1.18f
                val archRx = 0.126f
                val archRz = 0.118f

                // Anatomical feminine tooth spacing with TWO symmetric upper central incisors meeting
                // cleanly at a crisp midline seam (uS = 0 -> toothPhase = 0.5 -> inTooth = 1.0)!
                val warpedU = uS * (0.86f + 0.14f * smoothStep(0.16f, 0.65f, absU))
                val toothPhase = warpedU * 4.6f + 0.5f
                val inTooth = abs(toothPhase - floor(toothPhase + 0.5f)) * 2f // 0=tooth center, 1=interdental seam
                val toothCrownW = smoothStep(0.18f, 0.42f, v)
                val midlineAccent = exp(-((uS / 0.032f).let { it * it }))

                val isV2Mouth = !refinedBaseline
                // Soft scalloped individual tooth crowns + refined porcelain midline & interdental embrasures
                val embrasureNotch = smoothStep(if (isV2Mouth) 0.58f else 0.64f, 1.0f, inTooth)
                val interdentalGroove = -((if (isV2Mouth) 0.0056f else 0.0038f) + (if (isV2Mouth) 0.0026f else 0.0018f) * midlineAccent) * embrasureNotch * toothCrownW
                val toothConvexZ = (if (isV2Mouth) 0.0048f else 0.0034f) * (1f - inTooth * inTooth) * sin(smoothStep(0.20f, 1.0f, v) * PI.toFloat())
                // Slight natural incisal edge bevel curving inward cleanly at the biting edge (v -> 1)
                val tipTuckZ = -0.0056f * smoothStep(0.76f, 1.0f, v)

                // Natural smile-arc tooth lengths (slightly more compact so a crisp dark oral cavity space
                // opens cleanly beneath the upper central incisors, matching Reference Panel 4!):
                val centralBoost = 0.0052f * exp(-((absU - 0.11f) / 0.13f).let { it * it })
                val canineBoost = 0.0028f * exp(-((absU - 0.48f) / 0.10f).let { it * it })
                val incisalEmbrasureScallop = -((if (isV2Mouth) 0.0050f else 0.0034f) + (if (isV2Mouth) 0.0022f else 0.0016f) * midlineAccent) * smoothStep(if (isV2Mouth) 0.56f else 0.62f, 1.0f, inTooth) * smoothStep(0.62f, 1.0f, v)

                val lx = sin(archAng) * archRx
                val baseLz = 0.548f + cos(archAng) * archRz
                val lz = baseLz + toothConvexZ + interdentalGroove + tipTuckZ

                val gumTopY = -0.352f + 0.011f * uS * uS
                val toothLen = (0.059f + centralBoost + canineBoost - 0.010f * uS * uS + incisalEmbrasureScallop)
                val ly = gumTopY - v * toothLen

                upperGrid[r][c] = floatArrayOf(lx, ly, lz)
                upperM0[r][c] = v
                upperM1[r][c] = (inTooth * (1f + (if (isV2Mouth) 0.32f else 0.25f) * midlineAccent * smoothStep(0.68f, 1.0f, inTooth))).coerceIn(0f, 1f)
                upperM2[r][c] = (0.96f - 0.26f * uS * uS - ((if (isV2Mouth) 0.16f else 0.11f) + (if (isV2Mouth) 0.09f else 0.07f) * midlineAccent) * embrasureNotch * toothCrownW).coerceIn(0.46f, 0.98f)
            }
        }
        emitGridPart(vVault, upperCols, upperRows, upperGrid, upperM0, upperM1, upperM2, 1.0f, upperJaw, floatArrayOf(0f, 0f, 1f))

        // --- Part 3: Sculpted Curved Lower Dental Arch (very subtle peek behind lower lip when open, hidden at rest!) ---
        val lowerGrid = Array(lowerRows) { Array(lowerCols) { FloatArray(3) } }
        val lowerM0 = Array(lowerRows) { FloatArray(lowerCols) }
        val lowerM1 = Array(lowerRows) { FloatArray(lowerCols) }
        val lowerM2 = Array(lowerRows) { FloatArray(lowerCols) }
        // Jaw weight 0.90 rotates the lower arch naturally down with the mandible so lower incisors
        // remain subtly tucked behind the soft rounded lower lip (matching Reference Panel 4!)
        val lowerJaw = Array(lowerRows) { FloatArray(lowerCols) { 0.90f } }
        for (r in 0 until lowerRows) {
            val v = r.toFloat() / (lowerRows - 1) // 0=lower gum base -> 1=biting tip
            for (c in 0 until lowerCols) {
                val u = c.toFloat() / (lowerCols - 1)
                val uS = u * 2f - 1f
                val archAng = uS * 1.15f
                val archRx = 0.110f
                val archRz = 0.104f

                // 10 narrower natural lower anterior teeth (lower incisors are slimmer than upper centrals)
                val toothPhase = uS * 5.2f + 0.5f
                val inTooth = abs(toothPhase - floor(toothPhase + 0.5f)) * 2f
                val isV2Mouth = !refinedBaseline
                val toothCrownW = smoothStep(0.18f, 0.44f, v)
                val embrasureNotch = smoothStep(if (isV2Mouth) 0.60f else 0.66f, 1.0f, inTooth)
                val interdentalGroove = -(if (isV2Mouth) 0.0040f else 0.0026f) * embrasureNotch * toothCrownW
                val toothConvexZ = (if (isV2Mouth) 0.0034f else 0.0022f) * (1f - inTooth * inTooth) * sin(smoothStep(0.20f, 1.0f, v) * PI.toFloat())
                val tipTuckZ = -0.0040f * smoothStep(0.76f, 1.0f, v)

                val lx = sin(archAng) * archRx
                // Sits naturally behind upper arch (healthy slight overjet) and well behind closed lips
                val baseLz = 0.536f + cos(archAng) * archRz
                val lz = baseLz + toothConvexZ + interdentalGroove + tipTuckZ

                // Resting biting edge at ly = -0.460 (safely below closed lip part -0.415);
                // at mouthOpen = 1.0, only a soft subtle hint of lower incisors peeks behind the rolled lower lip!
                val gumBotY = -0.502f + 0.010f * uS * uS
                val toothLen = 0.042f - 0.006f * uS * uS - (if (isV2Mouth) 0.0028f else 0.0018f) * embrasureNotch * smoothStep(0.70f, 1.0f, v)
                val ly = gumBotY + v * toothLen

                lowerGrid[r][c] = floatArrayOf(lx, ly, lz)
                lowerM0[r][c] = v
                lowerM1[r][c] = inTooth
                // Soft shadowed lower-enamel AO so bottom teeth remain understated and never glare stark white
                lowerM2[r][c] = (0.56f - 0.24f * uS * uS - (if (isV2Mouth) 0.18f else 0.10f) * embrasureNotch * toothCrownW).coerceIn(0.26f, 0.60f)
            }
        }
        emitGridPart(vVault + vUpper, lowerCols, lowerRows, lowerGrid, lowerM0, lowerM1, lowerM2, 1.0f, lowerJaw, floatArrayOf(0f, 0f, 1f))

        // --- Part 4: SOLID, CLOSED, PLUMP 3D ORGANIC TONGUE + SUBLINGUAL FLOOR CUSHION ---
        // Full 360-deg closed anatomical cross-section (theta=0 dorsal midline -> +PI/2 right edge ->
        // PI ventral sublingual floor -> -PI/2 left edge -> 0 dorsal midline) so the tongue NEVER
        // appears as a thin floating polygon chip from ANY camera angle!
        val tongueGrid = Array(tongueRows) { Array(tongueCols) { FloatArray(3) } }
        val tongueM0 = Array(tongueRows) { FloatArray(tongueCols) } // lateral 0..1 (0.5 = dorsal midline for shader sulcus!)
        val tongueM1 = Array(tongueRows) { FloatArray(tongueCols) } // longitudinal 0=root -> 1=tip
        val tongueM2 = Array(tongueRows) { FloatArray(tongueCols) } // AO
        val tongueJaw = Array(tongueRows) { FloatArray(tongueCols) }

        val isV2Tongue = !refinedBaseline
        for (r in 0 until tongueRows) {
            val tLen = r.toFloat() / (tongueRows - 1) // 0=deep pharyngeal root -> 1=organic rounded anterior tip cap
            val tipT = smoothStep(if (isV2Tongue) 0.72f else 0.76f, 1.0f, tLen)
            val tipDome = if (isV2Tongue) {
                Math.pow((1.0 - Math.pow(tipT.toDouble(), 2.35)).coerceAtLeast(0.0004), 0.40).toFloat()
            } else {
                Math.pow((1.0 - Math.pow(tipT.toDouble(), 2.8)).coerceAtLeast(0.0004), 0.34).toFloat()
            }
            val halfW = if (isV2Tongue) {
                0.094f * (0.98f - 0.18f * smoothStep(0.24f, 0.88f, tLen)) * tipDome
            } else {
                0.118f * (0.96f - 0.10f * smoothStep(0.35f, 0.88f, tLen)) * tipDome
            }
            val halfH = (if (isV2Tongue) 0.033f else 0.036f) * (0.88f + 0.12f * sin(tLen * PI.toFloat())) *
                (0.44f + 0.56f * (1f - smoothStep(0.62f, 1.0f, tLen))) * tipDome

            // Dorsal body sits comfortably below the dark cavity crescent beneath the upper incisors,
            // with anterior tip tucked slightly behind the subtle lower dental arch so teeth & tongue never collide
            val zProgress = tLen - 0.14f * smoothStep(0.68f, 1.0f, tLen)
            val spineZ = 0.352f + 0.272f * zProgress
            val spineY = -0.464f + 0.015f * sin(tLen * PI.toFloat() * 0.85f) - 0.024f * smoothStep(0.64f, 1.0f, tLen)

            // Posterior root anchors gently toward pharynx (0.62), anterior body/tip moves with mandible (0.86)
            val rowJawW = 0.62f + 0.24f * smoothStep(0.10f, 0.72f, tLen)

            for (c in 0 until tongueCols) {
                val uWrap = c.toFloat() / (tongueCols - 1) // 0..1 -> 0..2*PI
                val theta = uWrap * (2f * PI.toFloat())
                // theta=0 is top dorsal midline; theta=PI is ventral sublingual floor
                val sinT = sin(theta) // -1 (left) .. +1 (right)
                val cosT = cos(theta) // +1 (dorsal top) .. -1 (ventral bottom)

                val dorsalW = smoothStep(-0.15f, 0.65f, cosT)
                val ventralW = smoothStep(0.15f, -0.65f, cosT)
                // Natural central median lingual sulcus on dorsal body, fading cleanly out before the rounded tip
                val sulcus = -(if (isV2Tongue) 0.0052f else 0.0040f) * dorsalW * exp(-((sinT / 0.25f).let { it * it })) *
                    (1f - smoothStep(if (isV2Tongue) 0.50f else 0.48f, if (isV2Tongue) 0.78f else 0.80f, tLen))
                // Slightly flatter ventral underside seated cleanly onto sublingual floor
                val yOffset = if (cosT >= 0f) {
                    cosT * halfH + sulcus
                } else {
                    cosT * (halfH * 0.88f) - 0.010f * ventralW * (1f - smoothStep(0.68f, 1.0f, tLen))
                }
                val lx = sinT * halfW
                val ly = spineY + yOffset
                // Organic curved anterior arc in Z matching tongue tip anatomy
                val lz = spineZ - (if (isV2Tongue) 0.013f else 0.009f) * sinT * sinT * smoothStep(if (isV2Tongue) 0.46f else 0.50f, 1.0f, tLen)

                tongueGrid[r][c] = floatArrayOf(lx, ly, lz)
                // Soften m0 toward neutral off-center near tip so shader sulcus line never cuts a V into the tip
                val tipSulcusFade = 1f - smoothStep(if (isV2Tongue) 0.50f else 0.50f, if (isV2Tongue) 0.78f else 0.80f, tLen)
                tongueM0[r][c] = 0.5f + (0.5f * sinT) * tipSulcusFade + 0.35f * (1f - tipSulcusFade)
                tongueM1[r][c] = tLen               // 0=deep base -> 1=front bright tip!
                val sulcusAo = 1f - (if (isV2Tongue) 0.14f else 0.10f) * dorsalW * exp(-((sinT / 0.24f).let { it * it })) * tipSulcusFade
                val depthAo = 0.54f + 0.42f * smoothStep(0.08f, 0.86f, tLen)
                val sideShadeAo = 0.60f + 0.40f * dorsalW
                tongueM2[r][c] = (depthAo * sulcusAo * sideShadeAo).coerceIn(0.32f, 0.96f)
                tongueJaw[r][c] = rowJawW
            }
        }
        // At midR, midC=0 (dorsal midline): eC is +X, eR is +Z -> eC x eR = (0, -1, 0), desired dorsal out is (0, +1, 0)
        emitGridPart(
            vVault + vUpper + vLower,
            tongueCols,
            tongueRows,
            tongueGrid,
            tongueM0,
            tongueM1,
            tongueM2,
            2.0f,
            tongueJaw,
            floatArrayOf(0f, 1f, 0f),
            wrapCols = true
        )

        mesh.setIndices(indices)
        mesh.commitVertices()
        return BlossomFaceHairV4Builder.MouthInteriorBuildResult(mesh = mesh, jawWeights = jawWeights)
    }

    /**
     * Precomputes exact hinged jaw-open positions & normals for [buildV84MouthInteriorMesh]
     * at `mouthOpen = 1.0f`, rotating the lower dental arch & solid 3D tongue smoothly around
     * the anatomical TMJ hinge so the tongue rests naturally on the lower oral floor behind the
     * rolled lower lip and below the ivory upper dental arch (matching the bottom-right reference!).
     */
    fun buildV84MouthInteriorOpenPose(
        mouthMesh: DynamicGlMesh,
        jawWeights: FloatArray
    ): FloatArray {
        val vCount = mouthMesh.vertexCount
        val out = FloatArray(vCount * 6)
        val src = mouthMesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val maxJawRad = BlossomCraniofacialV84Builder.V84_JAW_OPEN_MAX_RAD

        for (i in 0 until vCount) {
            val s = i * stride
            val d = i * 6
            val jw = jawWeights[i]
            if (jw <= 1e-4f) {
                out[d] = src[s]; out[d + 1] = src[s + 1]; out[d + 2] = src[s + 2]
                out[d + 3] = src[s + 3]; out[d + 4] = src[s + 4]; out[d + 5] = src[s + 5]
            } else {
                val ang = maxJawRad * jw
                val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(src[s], src[s + 1], src[s + 2])
                val rp = BlossomFaceHairV4Builder.rotateLocalAroundJawHinge(lp[0], lp[1], lp[2], ang)
                // Relax broad U-rounded tongue cleanly onto open mandibular floor behind lower lip
                if (src[s + 9] > 1.5f) {
                    val tipT = src[s + 7].coerceIn(0f, 1f)
                    rp[1] += 0.002f * (1f - 0.50f * tipT)
                    rp[2] += 0.008f * tipT
                }
                val wp = BlossomUpperBodyBuilder.v84HeadLocalToWorld(rp[0], rp[1], rp[2])

                val wnx = src[s + 3]; val wny = src[s + 4]; val wnz = src[s + 5]
                val lny = wny * BlossomUpperBodyBuilder.COS_PITCH + wnz * BlossomUpperBodyBuilder.SIN_PITCH
                val lnz = -wny * BlossomUpperBodyBuilder.SIN_PITCH + wnz * BlossomUpperBodyBuilder.COS_PITCH
                val c = cos(ang); val sn = sin(ang)
                val rny = lny * c - lnz * sn
                val rnz = lny * sn + lnz * c
                val wN = BlossomUpperBodyBuilder.headNormalToWorld(wnx, rny, rnz)

                out[d] = wp[0]; out[d + 1] = wp[1]; out[d + 2] = wp[2]
                out[d + 3] = wN[0]; out[d + 4] = wN[1]; out[d + 5] = wN[2]
            }
        }
        return out
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
// AI Studio sync refresh 2026-12-22
