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
 * Procedural 3D tailored lingerie geometry builder (form-fitting molded-cup Bra with wraparound
 * underband & shoulder straps, and hourglass bikini Panties) for Blossom.
 *
 * Design principles:
 *  - **Strict zero-clipping guarantee**: Bra cups sample and cushion the live deformed
 *    [BlossomUpperBodyBuilder.BlossomBreastsCache] / breast mesh (`>= +0.015f` outward along the
 *    local breast normal across all breast sizes, boosts, arm squeezes, and manual breast drags).
 *    Bra underband and straps conform directly onto the arm-free torso / trapezius SDF.
 *  - **Live skeletal/tissue conformability for Panties**: Rest positions conform to the exact
 *    pelvic SDF + vulva anterior surface (with natural tension bridging across the labial cleft so
 *    fabric spans softly from outer lip to outer lip), while per-vertex barycentric surface
 *    bindings onto `blossomBodyMesh` and `blossomVulvaPatchMesh` track hip/thigh spread,
 *    gluteal elasticity, and labial spreading cleanly in real time.
 *  - **Consistent outward CCW winding & shared breathing alignment**: Every sub-grid uses verified
 *    outward normals and vertex attribute channels `aMat` (`u, v, ao, zoneId`: `0=microfiber`,
 *    `1=elastic trim`, `2=lace trim`, `3=shoulder strap / clasp`) rendered in `VulvaGlRenderer`
 *    Pass I with synchronized thoracic/abdominal breathing & shoulder relaxation.
 */
internal object BlossomClothingBuilder {

    // -------------------------------------------------------------------------
    // MATERIAL ZONE IDS (vMat.w in Fragment Shader PASS I)
    // -------------------------------------------------------------------------
    private const val ZONE_BODY_FABRIC = 0.0f
    private const val ZONE_ELASTIC_TRIM = 1.0f
    private const val ZONE_LACE_TRIM = 2.0f
    private const val ZONE_STRAP_CLASP = 3.0f
    private const val ZONE_PLUG_SILICONE = 4.0f
    private const val ZONE_PLUG_JEWEL = 5.0f

    // -------------------------------------------------------------------------
    // BRA MESH DIMENSIONS & STRUCTURAL CONSTANTS
    // -------------------------------------------------------------------------
    const val CUP_COLS = 33
    const val CUP_ROWS = 29
    const val BAND_COLS = 89
    const val BAND_ROWS = 9
    const val STRAP_COLS = 7
    const val STRAP_ROWS = 36

    private const val CUP_VERTS_PER_SIDE = CUP_COLS * CUP_ROWS
    private const val CUP_INDICES_PER_SIDE = (CUP_COLS - 1) * (CUP_ROWS - 1) * 6
    private const val BAND_VERTS = BAND_COLS * BAND_ROWS
    private const val BAND_INDICES = (BAND_COLS - 1) * (BAND_ROWS - 1) * 6
    private const val STRAP_VERTS_PER_SIDE = STRAP_COLS * STRAP_ROWS
    private const val STRAP_INDICES_PER_SIDE = (STRAP_COLS - 1) * (STRAP_ROWS - 1) * 6

    const val BRA_VERTEX_COUNT =
        CUP_VERTS_PER_SIDE * 2 + BAND_VERTS + STRAP_VERTS_PER_SIDE * 2
    const val BRA_INDEX_COUNT =
        CUP_INDICES_PER_SIDE * 2 + BAND_INDICES + STRAP_INDICES_PER_SIDE * 2

    // -------------------------------------------------------------------------
    // PANTIES MESH DIMENSIONS (SEAMLESS HOURGLASS SHEET + HIP SIDE SEAM WELD)
    // -------------------------------------------------------------------------
    const val PANTY_COLS = 65
    const val PANTY_ROWS = 73
    const val PANTY_SIDE_SEAM_ROWS = 10 // Rows 0..10 (front hip) weld onto rows 72..62 (back hip)

    const val PANTY_VERTEX_COUNT = PANTY_COLS * PANTY_ROWS
    const val PANTY_INDEX_COUNT = (PANTY_COLS - 1) * (PANTY_ROWS - 1) * 6

    // -------------------------------------------------------------------------
    // 3D CONTOURED BUTT PLUG MESH DIMENSIONS (TEARDROP SILICONE + CRYSTAL GEM BASE)
    // -------------------------------------------------------------------------
    const val PLUG_RADIAL_COLS = 49 // wraps smoothly around 0..2*PI
    const val PLUG_PROFILE_ROWS = 44
    const val PLUG_VERTEX_COUNT = PLUG_RADIAL_COLS * PLUG_PROFILE_ROWS
    const val PLUG_INDEX_COUNT = (PLUG_RADIAL_COLS - 1) * (PLUG_PROFILE_ROWS - 1) * 6
    const val PLUG_GEM_EXPOSED_OFFSET = 0.096f

    data class ButtPlugAnchor(
        val cx: Float,
        val cy: Float,
        val cz: Float,
        val nx: Float,
        val ny: Float,
        val nz: Float
    )

    private const val BIND_TYPE_NONE = 0
    private const val BIND_TYPE_BODY_TRI = 1
    private const val BIND_TYPE_PATCH_CELL = 2

    // -------------------------------------------------------------------------
    // DATA CACHES
    // -------------------------------------------------------------------------
    class BraCupSampleCache(val side: Float) {
        val count = CUP_VERTS_PER_SIDE
        val gridC0 = IntArray(count)
        val gridR0 = IntArray(count)
        val fracC = FloatArray(count)
        val fracR = FloatArray(count)
        val uCoord = FloatArray(count)
        val vCoord = FloatArray(count)
        val zoneId = FloatArray(count)
        val ao = FloatArray(count)
        val clearance = FloatArray(count)
        // Stored shoulder-strap anchor lookup (column closest to apex on top edge r = CUP_ROWS - 1)
        val strapAnchorCol: Int
        init {
            // Find cup column corresponding to tLat = +0.26f on left-to-right grid
            var bestC = CUP_COLS / 2
            var bestDist = Float.POSITIVE_INFINITY
            for (c in 0 until CUP_COLS) {
                val uNorm = c.toFloat() / (CUP_COLS - 1)
                val tLat = (uNorm * 2f - 1f) * side
                val d = abs(tLat - 0.26f)
                if (d < bestDist) {
                    bestDist = d
                    bestC = c
                }
            }
            strapAnchorCol = bestC
        }
    }

    class BlossomBraCache(
        val leftCup: BraCupSampleCache,
        val rightCup: BraCupSampleCache,
        val bandRestVertexData: FloatArray,
        val bandRestTopFrontY: FloatArray,
        val strapRestVertexData: FloatArray,
        val leftGoreCol: Int,
        val rightGoreCol: Int
    )

    class BlossomPantiesCache {
        val count = PANTY_VERTEX_COUNT
        val uNorm = FloatArray(count)
        val vNorm = FloatArray(count)
        val restPos = FloatArray(count * 3)
        val restNormal = FloatArray(count * 3)
        val matChannels = FloatArray(count * 4) // u, v, ao, zoneId
        val clearance = FloatArray(count)
        val isAnteriorVulvaZone = BooleanArray(count)

        // Live body/patch deformation bindings
        val bindType = IntArray(count)
        val bindTriA = IntArray(count)
        val bindTriB = IntArray(count)
        val bindTriC = IntArray(count)
        val bindW0 = FloatArray(count)
        val bindW1 = FloatArray(count)
        val bindW2 = FloatArray(count)
        val bindRestRefPos = FloatArray(count * 3)
        val bindRestRefNormal = FloatArray(count * 3)

        // Bilinear lookup coordinates in blossomVulvaPatchMesh (128x144)
        val patchC0 = IntArray(count)
        val patchR0 = IntArray(count)
        val patchFc = FloatArray(count)
        val patchFr = FloatArray(count)

        // Working scratch buffer for frame updates
        val scratchBuf = FloatArray(count * DynamicGlMesh.FLOATS_PER_VERTEX)
    }

    // -------------------------------------------------------------------------
    // BRA BUILDER & LIVE UPDATER
    // -------------------------------------------------------------------------
    fun createEmptyBraMesh(): DynamicGlMesh {
        val mesh = DynamicGlMesh(BRA_VERTEX_COUNT, BRA_INDEX_COUNT)
        mesh.setIndices(buildBraIndices())
        return mesh
    }

    fun buildBraCache(): BlossomBraCache {
        val leftCup = buildCupSampleCache(-1f)
        val rightCup = buildCupSampleCache(+1f)

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bandData = FloatArray(BAND_VERTS * stride)
        val bandTopY = FloatArray(BAND_COLS)

        // Continuous wraparound center gore + underband + back band (phi in -PI .. +PI, 0 = sternum front)
        for (c in 0 until BAND_COLS) {
            val fracU = c.toFloat() / (BAND_COLS - 1)
            val phi = (-PI + fracU * 2.0 * PI).toFloat()
            val absPhi = abs(phi)
            bandTopY[c] = computeBandTopY(absPhi)
            val yBot = computeBandBotY(absPhi)
            val yTop = bandTopY[c]

            for (r in 0 until BAND_ROWS) {
                val fracV = r.toFloat() / (BAND_ROWS - 1)
                val y = yBot + (yTop - yBot) * fracV

                // Elliptical torso SDF raymarch around circumference at height y
                val sample = sampleTorsoWrapAtAngle(phi, y)

                // Trim classification: top elastic & bottom underband channels + ribbed back strap
                val isGore = absPhi < 0.24f
                val isBorderTrim = fracV < 0.22f || fracV > 0.80f
                val zone = when {
                    isGore && fracV > 0.72f -> ZONE_ELASTIC_TRIM
                    isBorderTrim -> ZONE_ELASTIC_TRIM
                    absPhi > 1.35f -> ZONE_ELASTIC_TRIM
                    else -> ZONE_BODY_FABRIC
                }
                val aoBase = (0.76f + 0.22f * max(0f, sample.nz * 0.5f + 0.5f)).coerceIn(0.62f, 1.0f)
                val bandClearance = if (absPhi in 0.16f..0.82f && fracV > 0.45f) {
                    // Tucked cleanly underneath molded bra cup bottom rim so cups sit visually outside band
                    0.0115f
                } else {
                    0.0155f
                }

                val idx = (r * BAND_COLS + c) * stride
                bandData[idx] = sample.x + sample.nx * bandClearance
                bandData[idx + 1] = sample.y + sample.ny * bandClearance
                bandData[idx + 2] = sample.z + sample.nz * bandClearance
                bandData[idx + 3] = sample.nx
                bandData[idx + 4] = sample.ny
                bandData[idx + 5] = sample.nz
                bandData[idx + 6] = fracU * 4.0f
                bandData[idx + 7] = fracV
                bandData[idx + 8] = aoBase
                bandData[idx + 9] = zone
            }
        }
        computeGridNormals(bandData, BAND_COLS, BAND_ROWS, flipNormals = false, wrapU = true)

        // Left & Right Shoulder Straps curving smoothly from anterior upper pectoral -> trapezius -> posterior scapula
        val strapData = FloatArray(STRAP_VERTS_PER_SIDE * 2 * stride)
        val tmpSideStrap = FloatArray(STRAP_VERTS_PER_SIDE * stride)
        for (sideIdx in 0..1) {
            val side = if (sideIdx == 0) -1f else 1f
            for (r in 0 until STRAP_ROWS) {
                val fracV = r.toFloat() / (STRAP_ROWS - 1) // 0=anterior cup apex -> 1=posterior back band
                // Arc over shoulder crest around vertical shoulder core
                val alpha = 0.16f + fracV * 2.74f
                val frontX = 0.72f + 0.20f * smoothStep(0f, 0.45f, fracV)
                val backX = frontX - 0.22f * smoothStep(0.55f, 1.0f, fracV)
                val centerX = side * (frontX * (1f - smoothStep(0.50f, 0.95f, fracV)) +
                    backX * smoothStep(0.50f, 0.95f, fracV))

                for (c in 0 until STRAP_COLS) {
                    val uNorm = c.toFloat() / (STRAP_COLS - 1)
                    // Cross-section runs anatomical left-to-right (+X) on both shoulders for consistent CCW winding
                    val edgeT = uNorm * 2f - 1f
                    val halfWidth = 0.056f
                    val sampleX = (centerX + edgeT * halfWidth).coerceIn(-1.08f, 1.08f)
                    val s = sampleShoulderStrapArc(sampleX, alpha, fracV)

                    // Bevelled edge profile hugs skin closely at strap edges with soft central cushion
                    val centerArch = 1f - edgeT * edgeT
                    val lift = 0.0135f + 0.0055f * centerArch
                    val edgeAo = (0.78f + 0.20f * sqrt(centerArch.coerceAtLeast(0.05f))).coerceIn(0.68f, 1.0f)

                    val idx = (r * STRAP_COLS + c) * stride
                    tmpSideStrap[idx] = s.x + s.nx * lift
                    tmpSideStrap[idx + 1] = s.y + s.ny * lift
                    tmpSideStrap[idx + 2] = s.z + s.nz * lift
                    tmpSideStrap[idx + 3] = s.nx
                    tmpSideStrap[idx + 4] = s.ny
                    tmpSideStrap[idx + 5] = s.nz
                    tmpSideStrap[idx + 6] = uNorm
                    tmpSideStrap[idx + 7] = fracV
                    tmpSideStrap[idx + 8] = edgeAo
                    tmpSideStrap[idx + 9] = ZONE_STRAP_CLASP
                }
            }
            computeGridNormals(tmpSideStrap, STRAP_COLS, STRAP_ROWS, flipNormals = false, wrapU = false)
            // Keep posterior normal sign on back side & flip winding cleanly via top-to-bottom check:
            // Note anterior fracV rises +Y (dV = +Y, dU = +X -> (+X) x (+Y) = +Z outward),
            // crest wraps +Y -> -Z (dV = -Z, dU = +X -> (+X) x (-Z) = +Y outward upward),
            // back descends -Y (dV = -Y, dU = +X -> (+X) x (-Y) = -Z outward backward!)
            // That means ALL 3 segments (anterior, crest, back) maintain exact +outward normal automatically!
            System.arraycopy(tmpSideStrap, 0, strapData, sideIdx * STRAP_VERTS_PER_SIDE * stride, tmpSideStrap.size)
        }

        // Locate medial gore columns for aligning anterior cup attachment
        val leftGoreCol = ((0.5f - 0.14f / (2.0f * PI.toFloat())) * (BAND_COLS - 1)).toInt().coerceIn(0, BAND_COLS - 1)
        val rightGoreCol = ((0.5f + 0.14f / (2.0f * PI.toFloat())) * (BAND_COLS - 1)).toInt().coerceIn(0, BAND_COLS - 1)

        return BlossomBraCache(
            leftCup = leftCup,
            rightCup = rightCup,
            bandRestVertexData = bandData,
            bandRestTopFrontY = bandTopY,
            strapRestVertexData = strapData,
            leftGoreCol = leftGoreCol,
            rightGoreCol = rightGoreCol
        )
    }

    private fun buildCupSampleCache(side: Float): BraCupSampleCache {
        val cache = BraCupSampleCache(side)
        val colsMinus1 = (BlossomUpperBodyBuilder.BREAST_COLS - 1).toFloat()
        val rowsMinus1 = (BlossomUpperBodyBuilder.BREAST_ROWS - 1).toFloat()

        for (r in 0 until CUP_ROWS) {
            val v = r.toFloat() / (CUP_ROWS - 1)
            for (c in 0 until CUP_COLS) {
                val u = c.toFloat() / (CUP_COLS - 1)
                // Always sweep left-to-right (+X) across grid columns so CCW winding points +Z on both cups
                val xNormWorld = u * 2f - 1f
                // Lateral normalized parameter in [-1 = medial sternum gore, +1 = lateral wing]
                val mU = xNormWorld * side
                val ex = (xNormWorld * 0.76f)
                val maxEy = sqrt((0.88f * 0.88f - ex * ex).coerceAtLeast(0.04f))

                val eyBottom = (-0.82f * (1f - 0.46f * mU * mU)).coerceAtLeast(-maxEy)
                val apexPeak = exp(-((mU - 0.26f) / 0.36f).let { it * it })
                val centerFull = exp(-((mU + 0.04f) / 0.56f).let { it * it })
                val latCut = smoothStep(0.32f, 1.0f, mU)
                val medCut = smoothStep(-0.14f, -1.0f, mU)
                val desiredTop = (0.40f * centerFull + 0.24f * apexPeak - 0.22f * latCut - 0.32f * medCut)
                    .coerceIn(-0.16f, 0.62f)
                val eyTop = min(desiredTop, maxEy).coerceAtLeast(eyBottom + 0.14f)

                val ey = eyBottom + (eyTop - eyBottom) * v

                // Exact closed-form squircle inverse (ex, ey) -> (uRaw, vRaw) on BreastSideCache grid
                val (uRaw, vRaw) = invertBreastSquircle(ex, ey)
                val cF = ((uRaw + 1f) * 0.5f * colsMinus1).coerceIn(0f, colsMinus1 - 0.001f)
                val rF = ((vRaw + 1f) * 0.5f * rowsMinus1).coerceIn(0f, rowsMinus1 - 0.001f)
                val c0 = cF.toInt()
                val r0 = rF.toInt()

                val idx = r * CUP_COLS + c
                cache.gridC0[idx] = c0
                cache.gridR0[idx] = r0
                cache.fracC[idx] = cF - c0
                cache.fracR[idx] = rF - r0
                cache.uCoord[idx] = u
                cache.vCoord[idx] = v

                val isUnderwire = v < 0.095f
                val isLaceNeckline = v > 0.83f
                cache.zoneId[idx] = when {
                    isUnderwire -> ZONE_ELASTIC_TRIM
                    isLaceNeckline -> ZONE_LACE_TRIM
                    else -> ZONE_BODY_FABRIC
                }
                // Soft rim tucking keeps fabric kissed cleanly to skin at edges while comfortably cushioning apex
                val borderTouch = smoothStep(0f, 0.12f, v) *
                    (1f - smoothStep(0.88f, 1.0f, v)) *
                    (1f - smoothStep(0.80f, 1.0f, abs(mU)))
                cache.clearance[idx] = 0.0145f + 0.0065f * borderTouch
                val underwireShadow = 1f - 0.12f * exp(-((v - 0.04f) / 0.06f).let { it * it })
                cache.ao[idx] = (0.86f + 0.14f * sin(v * PI.toFloat() * 0.85f)) * underwireShadow
            }
        }
        return cache
    }

    fun updateBraMesh(
        braMesh: DynamicGlMesh,
        cache: BlossomBraCache,
        breastsMesh: DynamicGlMesh,
        state: VulvaDeformationState
    ) {
        val dst = braMesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = breastsMesh.vertexData
        val bCols = BlossomUpperBodyBuilder.BREAST_COLS
        val bRows = BlossomUpperBodyBuilder.BREAST_ROWS
        val vertsPerBreast = bCols * bRows

        // Copy pre-projected band & straps into destination (straps anchor will snap seamlessly to cup apex)
        val bandStartVert = CUP_VERTS_PER_SIDE * 2
        System.arraycopy(cache.bandRestVertexData, 0, dst, bandStartVert * stride, cache.bandRestVertexData.size)

        val strapStartVert = bandStartVert + BAND_VERTS
        System.arraycopy(cache.strapRestVertexData, 0, dst, strapStartVert * stride, cache.strapRestVertexData.size)

        val cupBuf = FloatArray(CUP_VERTS_PER_SIDE * stride)
        val rawPts = FloatArray(CUP_VERTS_PER_SIDE * 3)
        val rawNrm = FloatArray(CUP_VERTS_PER_SIDE * 3)

        fun updateCup(cupCache: BraCupSampleCache, breastSideOffset: Int, dstVertOffset: Int, strapDstVertOffset: Int) {
            // 1. Sample exact deformed breast surface points & normals from blossomBreastsMesh
            for (i in 0 until cupCache.count) {
                val c0 = cupCache.gridC0[i]
                val r0 = cupCache.gridR0[i]
                val fc = cupCache.fracC[i]
                val fr = cupCache.fracR[i]

                val i00 = (breastSideOffset + r0 * bCols + c0) * stride
                val i10 = (breastSideOffset + r0 * bCols + (c0 + 1)) * stride
                val i01 = (breastSideOffset + (r0 + 1) * bCols + c0) * stride
                val i11 = (breastSideOffset + (r0 + 1) * bCols + (c0 + 1)) * stride

                val px = bilerp(bData[i00], bData[i10], bData[i01], bData[i11], fc, fr)
                val py = bilerp(bData[i00 + 1], bData[i10 + 1], bData[i01 + 1], bData[i11 + 1], fc, fr)
                val pz = bilerp(bData[i00 + 2], bData[i10 + 2], bData[i01 + 2], bData[i11 + 2], fc, fr)

                var nx = bilerp(bData[i00 + 3], bData[i10 + 3], bData[i01 + 3], bData[i11 + 3], fc, fr)
                var ny = bilerp(bData[i00 + 4], bData[i10 + 4], bData[i01 + 4], bData[i11 + 4], fc, fr)
                var nz = bilerp(bData[i00 + 5], bData[i10 + 5], bData[i01 + 5], bData[i11 + 5], fc, fr)
                val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                nx /= nLen; ny /= nLen; nz /= nLen

                val pOff = i * 3
                rawPts[pOff] = px; rawPts[pOff + 1] = py; rawPts[pOff + 2] = pz
                rawNrm[pOff] = nx; rawNrm[pOff + 1] = ny; rawNrm[pOff + 2] = nz
            }

            // 2. Soft molded-cup apex smoothing (turns sharp nipple peak into smooth lined cup curve
            //    by allowing ONLY positive outward lift >= skin + clearance — zero inward penetration!)
            val clearBase = cupCache.clearance
            val moldPts = FloatArray(cupCache.count * 3)
            for (r in 0 until CUP_ROWS) {
                val rPrev = max(0, r - 1)
                val rNext = min(CUP_ROWS - 1, r + 1)
                for (c in 0 until CUP_COLS) {
                    val cPrev = max(0, c - 1)
                    val cNext = min(CUP_COLS - 1, c + 1)
                    val i = r * CUP_COLS + c
                    val pOff = i * 3
                    // Wide neighborhood baseline for smooth padded cup bridge around nipple center
                    val iL = (r * CUP_COLS + cPrev) * 3
                    val iR = (r * CUP_COLS + cNext) * 3
                    val iD = (rPrev * CUP_COLS + c) * 3
                    val iU = (rNext * CUP_COLS + c) * 3
                    val avgX = 0.25f * (rawPts[iL] + rawPts[iR] + rawPts[iD] + rawPts[iU])
                    val avgY = 0.25f * (rawPts[iL + 1] + rawPts[iR + 1] + rawPts[iD + 1] + rawPts[iU + 1])
                    val avgZ = 0.25f * (rawPts[iL + 2] + rawPts[iR + 2] + rawPts[iD + 2] + rawPts[iU + 2])

                    val nx = rawNrm[pOff]; val ny = rawNrm[pOff + 1]; val nz = rawNrm[pOff + 2]
                    val projAvg = (avgX - rawPts[pOff]) * nx + (avgY - rawPts[pOff + 1]) * ny + (avgZ - rawPts[pOff + 2]) * nz
                    // Never dip closer than clearance[i]; lift gentle hollows smoothly around nipple papilla
                    val finalOff = clearBase[i] + max(0f, projAvg * 0.55f)

                    moldPts[pOff] = rawPts[pOff] + nx * finalOff
                    moldPts[pOff + 1] = rawPts[pOff + 1] + ny * finalOff
                    moldPts[pOff + 2] = rawPts[pOff + 2] + nz * finalOff
                }
            }

            // 2 lightweight tangential smoothing passes inside interior (keeping outer rim skin-locked)
            val tmpSmooth = FloatArray(moldPts.size)
            repeat(2) {
                System.arraycopy(moldPts, 0, tmpSmooth, 0, moldPts.size)
                for (r in 1 until CUP_ROWS - 1) {
                    val v = r.toFloat() / (CUP_ROWS - 1)
                    val vMask = smoothStep(0.05f, 0.22f, v) * (1f - smoothStep(0.78f, 0.95f, v))
                    for (c in 1 until CUP_COLS - 1) {
                        val u = c.toFloat() / (CUP_COLS - 1)
                        val w = vMask * smoothStep(0.05f, 0.20f, u) * (1f - smoothStep(0.80f, 0.95f, u)) * 0.42f
                        if (w <= 0.001f) continue
                        val i = r * CUP_COLS + c
                        val p = i * 3
                        val avgX = 0.25f * (tmpSmooth[p - 3] + tmpSmooth[p + 3] + tmpSmooth[p - CUP_COLS * 3] + tmpSmooth[p + CUP_COLS * 3])
                        val avgY = 0.25f * (tmpSmooth[p - 2] + tmpSmooth[p + 4] + tmpSmooth[p - CUP_COLS * 3 + 1] + tmpSmooth[p + CUP_COLS * 3 + 1])
                        val avgZ = 0.25f * (tmpSmooth[p - 1] + tmpSmooth[p + 5] + tmpSmooth[p - CUP_COLS * 3 + 2] + tmpSmooth[p + CUP_COLS * 3 + 2])
                        var sx = tmpSmooth[p] + (avgX - tmpSmooth[p]) * w
                        var sy = tmpSmooth[p + 1] + (avgY - tmpSmooth[p + 1]) * w
                        var sz = tmpSmooth[p + 2] + (avgZ - tmpSmooth[p + 2]) * w

                        // Enforce strict non-penetration along surface normal!
                        val nx = rawNrm[p]; val ny = rawNrm[p + 1]; val nz = rawNrm[p + 2]
                        val dot = (sx - rawPts[p]) * nx + (sy - rawPts[p + 1]) * ny + (sz - rawPts[p + 2]) * nz
                        val minOff = clearBase[i]
                        if (dot < minOff) {
                            val fix = minOff - dot
                            sx += nx * fix; sy += ny * fix; sz += nz * fix
                        }
                        moldPts[p] = sx; moldPts[p + 1] = sy; moldPts[p + 2] = sz
                    }
                }
            }

            // Write cup vertices & compute crisp grid normals
            for (i in 0 until cupCache.count) {
                val p = i * 3
                val out = i * stride
                cupBuf[out] = moldPts[p]
                cupBuf[out + 1] = moldPts[p + 1]
                cupBuf[out + 2] = moldPts[p + 2]
                cupBuf[out + 3] = rawNrm[p]
                cupBuf[out + 4] = rawNrm[p + 1]
                cupBuf[out + 5] = rawNrm[p + 2]
                cupBuf[out + 6] = cupCache.uCoord[i]
                cupBuf[out + 7] = cupCache.vCoord[i]
                cupBuf[out + 8] = cupCache.ao[i]
                cupBuf[out + 9] = cupCache.zoneId[i]
            }
            computeGridNormals(cupBuf, CUP_COLS, CUP_ROWS, flipNormals = false, wrapU = false)
            System.arraycopy(cupBuf, 0, dst, dstVertOffset * stride, cupBuf.size)

            // 3. Smoothly pull anterior end of corresponding shoulder strap (fracV = 0..0.48) onto the live cup apex
            //    so breast sizing / manual drags never detach the shoulder strap from the cup!
            val apexCupCol = cupCache.strapAnchorCol
            val apexCupIdx = ((CUP_ROWS - 1) * CUP_COLS + apexCupCol) * stride
            val apexRestRow = 0
            val restStrapAnchorIdx = (strapDstVertOffset + apexRestRow * STRAP_COLS + STRAP_COLS / 2) * stride
            val deltaAx = cupBuf[apexCupIdx] - dst[restStrapAnchorIdx]
            val deltaAy = cupBuf[apexCupIdx + 1] - dst[restStrapAnchorIdx + 1]
            val deltaAz = cupBuf[apexCupIdx + 2] - dst[restStrapAnchorIdx + 2]
            if (abs(deltaAx) + abs(deltaAy) + abs(deltaAz) > 1e-4f) {
                for (r in 0 until STRAP_ROWS) {
                    val fracV = r.toFloat() / (STRAP_ROWS - 1)
                    val wFollow = 1f - smoothStep(0.0f, 0.50f, fracV)
                    if (wFollow <= 1e-4f) continue
                    for (c in 0 until STRAP_COLS) {
                        val sIdx = (strapDstVertOffset + r * STRAP_COLS + c) * stride
                        dst[sIdx] += deltaAx * wFollow
                        dst[sIdx + 1] += deltaAy * wFollow
                        dst[sIdx + 2] += deltaAz * wFollow
                    }
                }
            }
        }

        updateCup(cache.leftCup, 0, 0, strapStartVert)
        updateCup(cache.rightCup, vertsPerBreast, CUP_VERTS_PER_SIDE, strapStartVert + STRAP_VERTS_PER_SIDE)

        // Ensure anterior center gore clears fuller breasts gently if breasts squeeze inward cleanly
        if (state.breastSize > 0.55f || state.betaBreastSizeBoost > 0.05f ||
            abs(state.leftBreastX) > 0.05f || abs(state.rightBreastX) > 0.05f ||
            state.selfSpreadPose > 0.05f
        ) {
            val leftApex = BlossomUpperBodyBuilder.evaluateBreastDomeTarget(
                side = -1f,
                breastSize = state.breastSize,
                breastBoost = state.betaBreastSizeBoost,
                shiftX = state.leftBreastX,
                shiftY = state.leftBreastY
            )
            val rightApex = BlossomUpperBodyBuilder.evaluateBreastDomeTarget(
                side = 1f,
                breastSize = state.breastSize,
                breastBoost = state.betaBreastSizeBoost,
                shiftX = state.rightBreastX,
                shiftY = state.rightBreastY
            )
            // Keep center gore crisp between the medial cup edges
            for (c in 0 until BAND_COLS) {
                val fracU = c.toFloat() / (BAND_COLS - 1)
                val phi = (-PI + fracU * 2.0 * PI).toFloat()
                if (abs(phi) >= 0.22f) continue
                val goreLift = 0.008f * max(0f, (leftApex.moundHeightZ + rightApex.moundHeightZ) * 0.5f - 0.30f)
                for (r in 0 until BAND_ROWS) {
                    val vIdx = (bandStartVert + r * BAND_COLS + c) * stride
                    dst[vIdx + 2] += goreLift
                }
            }
        }

        braMesh.commitVertices()
    }

    private fun buildBraIndices(): ShortArray {
        val out = ShortArray(BRA_INDEX_COUNT)
        var k = 0
        fun emitGrid(baseVert: Int, cols: Int, rows: Int) {
            for (r in 0 until rows - 1) {
                for (c in 0 until cols - 1) {
                    val i0 = (baseVert + r * cols + c).toShort()
                    val i1 = (baseVert + r * cols + c + 1).toShort()
                    val i2 = (baseVert + (r + 1) * cols + c).toShort()
                    val i3 = (baseVert + (r + 1) * cols + c + 1).toShort()
                    out[k++] = i0; out[k++] = i1; out[k++] = i2
                    out[k++] = i1; out[k++] = i3; out[k++] = i2
                }
            }
        }
        emitGrid(0, CUP_COLS, CUP_ROWS)
        emitGrid(CUP_VERTS_PER_SIDE, CUP_COLS, CUP_ROWS)
        emitGrid(CUP_VERTS_PER_SIDE * 2, BAND_COLS, BAND_ROWS)
        val strapBase = CUP_VERTS_PER_SIDE * 2 + BAND_VERTS
        emitGrid(strapBase, STRAP_COLS, STRAP_ROWS)
        emitGrid(strapBase + STRAP_VERTS_PER_SIDE, STRAP_COLS, STRAP_ROWS)
        return out
    }

    private fun computeBandBotY(absPhi: Float): Float {
        // Slightly dips under breasts, softly rises smoothly on the back
        val frontToSide = smoothStep(0.18f, 0.90f, absPhi)
        val sideToBack = smoothStep(1.25f, 2.15f, absPhi)
        return 2.96f - 0.04f * frontToSide + 0.30f * sideToBack
    }

    private fun computeBandTopY(absPhi: Float): Float {
        val goreMask = 1f - smoothStep(0.08f, 0.28f, absPhi)
        val wingSwirl = smoothStep(0.68f, 1.35f, absPhi) * (1f - smoothStep(1.55f, 2.25f, absPhi))
        val backMask = smoothStep(1.60f, 2.35f, absPhi)
        return 3.24f + 0.34f * goreMask + 0.38f * wingSwirl + 0.42f * backMask
    }

    // -------------------------------------------------------------------------
    // PANTIES BUILDER & LIVE UPDATER
    // -------------------------------------------------------------------------
    fun createEmptyPantiesMesh(): DynamicGlMesh {
        val mesh = DynamicGlMesh(PANTY_VERTEX_COUNT, PANTY_INDEX_COUNT)
        mesh.setIndices(buildGridIndices(PANTY_COLS, PANTY_ROWS, flipWinding = true))
        return mesh
    }

    fun buildPantiesCache(
        bodyMesh: DynamicGlMesh,
        legCache: BlossomSdfBodyBuilder.LegSkinCache,
        patchCache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache,
        lut: BlossomSdfBodyBuilder.AnteriorSurfaceLut
    ): BlossomPantiesCache {
        val cache = BlossomPantiesCache()

        val sideVMax = PANTY_SIDE_SEAM_ROWS.toFloat() / (PANTY_ROWS - 1) // ~0.1389f
        val gussetV = 0.46f

        for (r in 0 until PANTY_ROWS) {
            val v = r.toFloat() / (PANTY_ROWS - 1)
            for (c in 0 until PANTY_COLS) {
                val u = c.toFloat() / (PANTY_COLS - 1)
                val uSigned = u * 2f - 1f
                val i = r * PANTY_COLS + c
                cache.uNorm[i] = uSigned
                cache.vNorm[i] = v

                val (rx, ry, rz) = computeRestPantySurfaceTarget(
                    uSigned = uSigned,
                    vNorm = v,
                    sideVMax = sideVMax,
                    gussetV = gussetV,
                    lut = lut
                )
                cache.restPos[i * 3] = rx
                cache.restPos[i * 3 + 1] = ry
                cache.restPos[i * 3 + 2] = rz

                // Determine anterior vulva bridge membership (for live labia clearance + soft tension bridge)
                val ovalR = BlossomSdfBodyBuilder.evaluatePatchOvalR(rx, ry)
                cache.isAnteriorVulvaZone[i] = ovalR < 0.88f && rz > -0.45f

                // Material zones: top elastic waistband + lace scallop border + leg-opening elastic trim + gusset
                val isWaistBand = v < 0.055f || v > 0.945f
                val isUpperLaceBorder = !isWaistBand && (v < 0.115f || v > 0.895f)
                val isLegTrim = v in sideVMax..(1f - sideVMax) && abs(uSigned) > 0.88f
                val zone = when {
                    isWaistBand -> ZONE_ELASTIC_TRIM
                    isUpperLaceBorder -> ZONE_LACE_TRIM
                    isLegTrim -> ZONE_ELASTIC_TRIM
                    else -> ZONE_BODY_FABRIC
                }

                // Clearance cleanly outside underlying skin (slightly taller across central gusset/mons cushion)
                val centerBump = 1f - smoothStep(0.35f, 0.95f, abs(uSigned))
                val isBorder = v < 0.03f || v > 0.97f || (v in sideVMax..(1f - sideVMax) && abs(uSigned) > 0.94f)
                cache.clearance[i] = if (isBorder) 0.0155f else (0.0175f + 0.0045f * centerBump)

                val gussetShadow = 1f - 0.14f * exp(-((v - gussetV) / 0.14f).let { it * it })
                val ao = (0.88f + 0.12f * centerBump) * gussetShadow
                val mOff = i * 4
                cache.matChannels[mOff] = u
                cache.matChannels[mOff + 1] = v
                cache.matChannels[mOff + 2] = ao.coerceIn(0.60f, 1.0f)
                cache.matChannels[mOff + 3] = zone
            }
        }

        // Apply rest anterior bridge + offset normals cleanly and record initial normals
        val tmpBuf = cache.scratchBuf
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        for (i in 0 until PANTY_VERTEX_COUNT) {
            val out = i * stride
            val pOff = i * 3
            tmpBuf[out] = cache.restPos[pOff]
            tmpBuf[out + 1] = cache.restPos[pOff + 1]
            tmpBuf[out + 2] = cache.restPos[pOff + 2]
        }
        computeGridNormals(tmpBuf, PANTY_COLS, PANTY_ROWS, flipNormals = true, wrapU = false)
        smoothPantiesSideSeamNormals(tmpBuf)
        for (i in 0 until PANTY_VERTEX_COUNT) {
            val out = i * stride
            val pOff = i * 3
            cache.restNormal[pOff] = tmpBuf[out + 3]
            cache.restNormal[pOff + 1] = tmpBuf[out + 4]
            cache.restNormal[pOff + 2] = tmpBuf[out + 5]
        }

        // Bind each rest panty vertex cleanly to nearest rest body triangle OR anterior vulva patch cell
        bindPantiesToBodyAndPatch(cache, bodyMesh, legCache, patchCache)
        return cache
    }

    /**
     * Computes an anatomical hourglass-bikini brief target on the rest pelvic SDF:
     *  - Top edges (`v in 0..sideVMax` and `v in (1-sideVMax)..1`) meet **identically** at the
     *    left & right hip side seams (`phi = +/- PI/2`, zero seam gap!).
     *  - Front (`v = 0..0.46`) curves gracefully down along the inguinal crease (`|x| = 0.25..1.58`)
     *    over mons & labia majora into the perineal gusset (`y = -0.68`).
     *  - Back (`v = 0.46..1.00`) hugs the perineal cleft & gluteal curve cleanly back up to sacral waist.
     */
    private fun computeRestPantySurfaceTarget(
        uSigned: Float,
        vNorm: Float,
        sideVMax: Float,
        gussetV: Float,
        lut: BlossomSdfBodyBuilder.AnteriorSurfaceLut
    ): Triple<Float, Float, Float> {
        val absU = abs(uSigned)
        val sideSign = if (uSigned < 0f) -1f else 1f

        val topYFrontMid = 0.96f
        val topYBackMid = 0.90f
        val hipSideTopY = 1.05f
        val hipSideBotY = 0.62f

        // Compute normalized radial cross-section target (phi, yTarget, lateralHalfW)
        if (vNorm <= sideVMax + 1e-4f) {
            // Front hip side-band region: angle phi sweeps across front half (-PI/2 .. +PI/2)
            val s = (vNorm / sideVMax).coerceIn(0f, 1f)
            val yTop = topYFrontMid + (hipSideTopY - topYFrontMid) * (absU * absU)
            val yBot = (0.36f + 0.14f * (1f - s)) * (1f - absU * absU) + hipSideBotY * (absU * absU)
            val yVal = yTop + (yBot - yTop) * s
            val phi = uSigned * (PI.toFloat() * 0.5f)
            val sPt = samplePelvisWrapAtAngle(phi, yVal)
            val zVal = maybeLiftWithLut(sPt.x, yVal, sPt.z, lut, isFront = true)
            return Triple(sPt.x, yVal, zVal)
        }
        if (vNorm >= 1f - sideVMax - 1e-4f) {
            // Back hip side-band region: shares EXACT (phi = +/-PI/2, yTop -> yBot) at absU = 1!
            val s = ((1f - vNorm) / sideVMax).coerceIn(0f, 1f)
            val yTop = topYBackMid + (hipSideTopY - topYBackMid) * (absU * absU)
            val yBot = (0.28f + 0.16f * (1f - s)) * (1f - absU * absU) + hipSideBotY * (absU * absU)
            val yVal = yTop + (yBot - yTop) * s
            val phi = sideSign * (PI.toFloat() - 0.5f * PI.toFloat() * absU)
            val sPt = samplePelvisWrapAtAngle(phi, yVal)
            return Triple(sPt.x, yVal, sPt.z)
        }

        if (vNorm <= gussetV) {
            // Front tapering bikini panel down groin crease into perineal gusset (t = 0 -> 1)
            val t = ((vNorm - sideVMax) / (gussetV - sideVMax)).coerceIn(0f, 1f)
            // Centerline traces anterior mons -> fourchette -> inferior perineum
            val centerY = 0.36f * (1f - t) + (-0.68f) * t - 0.08f * sin(t * PI.toFloat())
            // Lateral leg-opening border follows smooth concave bikini arch from hipSideBotY down into gusset
            val borderY = hipSideBotY * Math.pow((1f - t).toDouble(), 1.45).toFloat() + (-0.70f) * (1f - Math.pow((1f - t).toDouble(), 1.45).toFloat())
            val yVal = centerY + (borderY - centerY) * (absU * absU)

            // Half-width shrinks cleanly from full lateral hip (phi=PI/2, ~1.60) down to gusset (0.25f)
            val halfSpan = 0.25f + (1.55f - 0.25f) * Math.pow((1f - t).toDouble(), 1.65).toFloat()
            val targetX = uSigned * halfSpan
            val phiMax = 0.34f + (PI.toFloat() * 0.5f - 0.34f) * Math.pow((1f - t).toDouble(), 1.55).toFloat()

            // Blend smoothly between front-angular sample (upper front) and inferior-raymarch sample (gusset)
            val gussetMix = smoothStep(0.35f, 0.95f, t)
            val phiPt = samplePelvisWrapAtAngle(uSigned * phiMax, yVal)

            // Under-perineum ray from pelvis core outward toward bottom-front (-Y, -Z)
            val infDirPitch = -0.35f - 1.25f * gussetMix // swings downward/backward smoothly
            val infPt = samplePelvisRayFromCore(targetX, infDirPitch, yVal)

            val wx = phiPt.x * (1f - gussetMix) + infPt.x * gussetMix
            val wy = yVal * (1f - gussetMix) + infPt.y * gussetMix
            var wz = phiPt.z * (1f - gussetMix) + infPt.z * gussetMix
            if (gussetMix < 0.75f) {
                val bridgeZ = computeAnteriorVulvaBridgeZ(wx, wy, lut)
                if (bridgeZ > wz) {
                    wz += (bridgeZ - wz) * (1f - gussetMix / 0.75f)
                }
            }
            return Triple(wx, wy, wz)
        } else {
            // Back gluteal panel rising from perineal gusset (sB = 0) up across buttocks to sacral band (sB = 1)
            val sB = ((vNorm - gussetV) / ((1f - sideVMax) - gussetV)).coerceIn(0f, 1f)
            val centerY = -0.68f * (1f - sB) + 0.28f * sB
            val borderY = -0.70f * (1f - smoothStep(0.10f, 1.0f, sB)) + hipSideBotY * smoothStep(0.10f, 1.0f, sB)
            val yVal = centerY + (borderY - centerY) * (absU * absU * 0.65f)

            val halfSpan = 0.25f + (1.42f - 0.25f) * smoothStep(0.05f, 0.96f, sB)
            val targetX = uSigned * halfSpan

            // Posterior wrap angle around glutes: midline (PI) sweeping out toward hip side (PI/2)
            val spanAngle = 0.24f + (PI.toFloat() * 0.5f - 0.24f) * smoothStep(0.04f, 0.98f, sB)
            val phi = sideSign * (PI.toFloat() - spanAngle * absU)
            val backPt = samplePelvisWrapAtAngle(phi, yVal)

            val lowerGussetMix = 1f - smoothStep(0.0f, 0.42f, sB)
            val infPitch = -1.60f - 0.95f * sB
            val infPt = samplePelvisRayFromCore(targetX, infPitch, yVal)

            val wx = backPt.x * (1f - lowerGussetMix) + infPt.x * lowerGussetMix
            val wy = yVal * (1f - lowerGussetMix) + infPt.y * lowerGussetMix
            val wz = backPt.z * (1f - lowerGussetMix) + infPt.z * lowerGussetMix
            return Triple(wx, wy, wz)
        }
    }

    private fun maybeLiftWithLut(
        x: Float,
        y: Float,
        sdfZ: Float,
        lut: BlossomSdfBodyBuilder.AnteriorSurfaceLut,
        isFront: Boolean
    ): Float {
        if (!isFront || y > 1.04f || y < -1.16f || abs(x) > 0.68f) return sdfZ
        return max(sdfZ, computeAnteriorVulvaBridgeZ(x, y, lut))
    }

    /**
     * Evaluates a smooth tension-bridged cloth height across the vulvar vestibule & cleft so cotton
     * underwear fabric stretches naturally across the labia majora mounds without sinking inside
     * the introitus or slit.
     */
    private fun computeAnteriorVulvaBridgeZ(
        x: Float,
        y: Float,
        lut: BlossomSdfBodyBuilder.AnteriorSurfaceLut
    ): Float {
        val rawZ = lut.sampleZ(x, y)
        if (y < -0.58f || y > 0.52f || abs(x) > 0.28f) return rawZ
        val zL = lut.sampleZ(-0.22f, y)
        val zR = lut.sampleZ(0.22f, y)
        val t = ((x + 0.22f) / 0.44f).coerceIn(0f, 1f)
        val linear = zL + (zR - zL) * t
        val arch = 0.012f * sin(t * PI.toFloat())
        val bridgeW = (1f - smoothStep(0.14f, 0.28f, abs(x))) * smoothBell(y, -0.54f, 0.46f, 0.10f)
        return max(rawZ, rawZ + (linear + arch - rawZ) * bridgeW)
    }

    private fun bindPantiesToBodyAndPatch(
        cache: BlossomPantiesCache,
        bodyMesh: DynamicGlMesh,
        legCache: BlossomSdfBodyBuilder.LegSkinCache,
        patchCache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache
    ) {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        // Build clean unposed rest-pose copy of pelvic vertex positions & normals even if legs are currently posed
        val vertCount = bodyMesh.vertexCount
        val bRest = FloatArray(vertCount * 6)
        val liveB = bodyMesh.vertexData
        for (v in 0 until vertCount) {
            val src = v * stride
            val dst = v * 6
            bRest[dst] = liveB[src]
            bRest[dst + 1] = liveB[src + 1]
            bRest[dst + 2] = liveB[src + 2]
            bRest[dst + 3] = liveB[src + 3]
            bRest[dst + 4] = liveB[src + 4]
            bRest[dst + 5] = liveB[src + 5]
        }
        val legIdx = legCache.bodyVertIndices
        val legBase = legCache.bodyBasePosNorm
        for (k in legIdx.indices) {
            val v = legIdx[k]
            if (v in 0 until vertCount) {
                val src = k * 6
                val dst = v * 6
                bRest[dst] = legBase[src]
                bRest[dst + 1] = legBase[src + 1]
                bRest[dst + 2] = legBase[src + 2]
                bRest[dst + 3] = legBase[src + 3]
                bRest[dst + 4] = legBase[src + 4]
                bRest[dst + 5] = legBase[src + 5]
            }
        }
        val triCount = bodyMesh.indexCount / 3

        val boxMinX = -2.10f
        val boxMaxX = 2.10f
        val boxMinY = -1.45f
        val boxMaxY = 1.45f

        val triA = IntArray(triCount)
        val triB = IntArray(triCount)
        val triC = IntArray(triCount)
        val triMinX = FloatArray(triCount)
        val triMaxX = FloatArray(triCount)
        val triMinY = FloatArray(triCount)
        val triMaxY = FloatArray(triCount)
        var selCount = 0

        val useInt = bodyMesh.usesIntIndices
        val sBuf = if (!useInt) bodyMesh.indexBuffer else null
        val iBuf = if (useInt) bodyMesh.intIndexBuffer else null
        sBuf?.position(0)
        iBuf?.position(0)

        for (t in 0 until triCount) {
            val a = if (useInt) iBuf!!.get() else (sBuf!!.get().toInt() and 0xFFFF)
            val b = if (useInt) iBuf!!.get() else (sBuf!!.get().toInt() and 0xFFFF)
            val c = if (useInt) iBuf!!.get() else (sBuf!!.get().toInt() and 0xFFFF)

            val ao = a * 6; val bo = b * 6; val co = c * 6
            val ax = bRest[ao]; val ay = bRest[ao + 1]
            val bx = bRest[bo]; val by = bRest[bo + 1]
            val cx = bRest[co]; val cy = bRest[co + 1]

            val minX = min(ax, min(bx, cx))
            val maxX = max(ax, max(bx, cx))
            val minY = min(ay, min(by, cy))
            val maxY = max(ay, max(by, cy))
            if (maxX < boxMinX || minX > boxMaxX || maxY < boxMinY || minY > boxMaxY) continue

            // Ignore triangles in resting outer hands/arms corridor (ax > 2.04)
            if (minX > 1.98f) continue

            triA[selCount] = a; triB[selCount] = b; triC[selCount] = c
            triMinX[selCount] = minX - 0.08f; triMaxX[selCount] = maxX + 0.08f
            triMinY[selCount] = minY - 0.08f; triMaxY[selCount] = maxY + 0.08f
            selCount++
        }
        sBuf?.position(0)
        iBuf?.position(0)

        // Spatial 12x10 bucket grid over pelvis box for instant triangle queries
        val gridX = 12
        val gridY = 10
        val invSpanX = gridX / (boxMaxX - boxMinX)
        val invSpanY = gridY / (boxMaxY - boxMinY)
        val cellCounts = IntArray(gridX * gridY)
        for (t in 0 until selCount) {
            val ix0 = ((triMinX[t] - boxMinX) * invSpanX).toInt().coerceIn(0, gridX - 1)
            val ix1 = ((triMaxX[t] - boxMinX) * invSpanX).toInt().coerceIn(0, gridX - 1)
            val iy0 = ((triMinY[t] - boxMinY) * invSpanY).toInt().coerceIn(0, gridY - 1)
            val iy1 = ((triMaxY[t] - boxMinY) * invSpanY).toInt().coerceIn(0, gridY - 1)
            for (iy in iy0..iy1) {
                val rowOff = iy * gridX
                for (ix in ix0..ix1) cellCounts[rowOff + ix]++
            }
        }
        val cellOffsets = IntArray(gridX * gridY + 1)
        var total = 0
        for (idx in 0 until gridX * gridY) {
            cellOffsets[idx] = total
            total += cellCounts[idx]
            cellCounts[idx] = 0
        }
        cellOffsets[gridX * gridY] = total
        val cellTris = IntArray(total)
        for (t in 0 until selCount) {
            val ix0 = ((triMinX[t] - boxMinX) * invSpanX).toInt().coerceIn(0, gridX - 1)
            val ix1 = ((triMaxX[t] - boxMinX) * invSpanX).toInt().coerceIn(0, gridX - 1)
            val iy0 = ((triMinY[t] - boxMinY) * invSpanY).toInt().coerceIn(0, gridY - 1)
            val iy1 = ((triMaxY[t] - boxMinY) * invSpanY).toInt().coerceIn(0, gridY - 1)
            for (iy in iy0..iy1) {
                val rowOff = iy * gridX
                for (ix in ix0..ix1) {
                    val cell = rowOff + ix
                    cellTris[cellOffsets[cell] + cellCounts[cell]++] = t
                }
            }
        }

        val pCols = BlossomSdfBodyBuilder.VULVA_PATCH_COLS
        val pRows = BlossomSdfBodyBuilder.VULVA_PATCH_ROWS
        val baryOut = FloatArray(4)

        for (i in 0 until cache.count) {
            val pOff = i * 3
            val px = cache.restPos[pOff]
            val py = cache.restPos[pOff + 1]
            val pz = cache.restPos[pOff + 2]
            val pnx = cache.restNormal[pOff]
            val pny = cache.restNormal[pOff + 1]
            val pnz = cache.restNormal[pOff + 2]

            if (cache.isAnteriorVulvaZone[i]) {
                // Map directly into the regular 128x144 vulvaPatchMesh coordinates for live patch tracking
                val ex = (px / BlossomSdfBodyBuilder.PATCH_RX).coerceIn(-0.98f, 0.98f)
                val ey = ((py - BlossomSdfBodyBuilder.PATCH_CENTER_Y) / BlossomSdfBodyBuilder.PATCH_RY)
                    .coerceIn(-0.98f, 0.98f)
                val cF = ((ex + 1f) * 0.5f * (pCols - 1)).coerceIn(0f, (pCols - 2).toFloat())
                val rF = ((ey + 1f) * 0.5f * (pRows - 1)).coerceIn(0f, (pRows - 2).toFloat())
                val c0 = cF.toInt()
                val r0 = rF.toInt()
                val fc = cF - c0
                val fr = rF - r0
                val i00 = r0 * pCols + c0
                val i10 = r0 * pCols + c0 + 1
                val i01 = (r0 + 1) * pCols + c0
                val i11 = (r0 + 1) * pCols + c0 + 1

                cache.bindType[i] = BIND_TYPE_PATCH_CELL
                cache.patchC0[i] = c0; cache.patchR0[i] = r0
                cache.patchFc[i] = fc; cache.patchFr[i] = fr
                cache.bindRestRefPos[pOff] = bilerp(patchCache.baseX[i00], patchCache.baseX[i10], patchCache.baseX[i01], patchCache.baseX[i11], fc, fr)
                cache.bindRestRefPos[pOff + 1] = bilerp(patchCache.baseY[i00], patchCache.baseY[i10], patchCache.baseY[i01], patchCache.baseY[i11], fc, fr)
                cache.bindRestRefPos[pOff + 2] = bilerp(patchCache.baseZ[i00], patchCache.baseZ[i10], patchCache.baseZ[i01], patchCache.baseZ[i11], fc, fr)
                continue
            }

            // Query closest triangle on unposed rest body vertices
            val ix = ((px - boxMinX) * invSpanX).toInt().coerceIn(0, gridX - 1)
            val iy = ((py - boxMinY) * invSpanY).toInt().coerceIn(0, gridY - 1)
            var bestScore = Float.POSITIVE_INFINITY
            var bestA = 0; var bestB = 0; var bestC = 0
            var bestW0 = 1f; var bestW1 = 0f; var bestW2 = 0f

            for (dy in -1..1) {
                val cy = iy + dy
                if (cy !in 0 until gridY) continue
                for (dx in -1..1) {
                    val cx = ix + dx
                    if (cx !in 0 until gridX) continue
                    val cell = cy * gridX + cx
                    for (k in cellOffsets[cell] until cellOffsets[cell + 1]) {
                        val t = cellTris[k]
                        val a = triA[t]; val b = triB[t]; val c = triC[t]
                        val ao = a * 6; val bo = b * 6; val co = c * 6

                        // Skip triangles facing sharply opposite to panty outward normal (prevents interior side capture)
                        val anx = bRest[ao + 3] + bRest[bo + 3] + bRest[co + 3]
                        val any = bRest[ao + 4] + bRest[bo + 4] + bRest[co + 4]
                        val anz = bRest[ao + 5] + bRest[bo + 5] + bRest[co + 5]
                        if (anx * pnx + any * pny + anz * pnz < -0.15f) continue

                        val d2 = closestPointOnTriangle3D(
                            px, py, pz,
                            bRest[ao], bRest[ao + 1], bRest[ao + 2],
                            bRest[bo], bRest[bo + 1], bRest[bo + 2],
                            bRest[co], bRest[co + 1], bRest[co + 2],
                            baryOut
                        )
                        if (d2 < bestScore) {
                            bestScore = d2
                            bestA = a; bestB = b; bestC = c
                            bestW0 = baryOut[0]; bestW1 = baryOut[1]; bestW2 = baryOut[2]
                        }
                    }
                }
            }

            if (bestScore < 0.25f) {
                cache.bindType[i] = BIND_TYPE_BODY_TRI
                cache.bindTriA[i] = bestA
                cache.bindTriB[i] = bestB
                cache.bindTriC[i] = bestC
                cache.bindW0[i] = bestW0
                cache.bindW1[i] = bestW1
                cache.bindW2[i] = bestW2

                val ao = bestA * 6; val bo = bestB * 6; val co = bestC * 6
                cache.bindRestRefPos[pOff] = bRest[ao] * bestW0 + bRest[bo] * bestW1 + bRest[co] * bestW2
                cache.bindRestRefPos[pOff + 1] = bRest[ao + 1] * bestW0 + bRest[bo + 1] * bestW1 + bRest[co + 1] * bestW2
                cache.bindRestRefPos[pOff + 2] = bRest[ao + 2] * bestW0 + bRest[bo + 2] * bestW1 + bRest[co + 2] * bestW2

                val rnx = bRest[ao + 3] * bestW0 + bRest[bo + 3] * bestW1 + bRest[co + 3] * bestW2
                val rny = bRest[ao + 4] * bestW0 + bRest[bo + 4] * bestW1 + bRest[co + 4] * bestW2
                val rnz = bRest[ao + 5] * bestW0 + bRest[bo + 5] * bestW1 + bRest[co + 5] * bestW2
                val nLen = sqrt(rnx * rnx + rny * rny + rnz * rnz).coerceAtLeast(1e-5f)
                cache.bindRestRefNormal[pOff] = rnx / nLen
                cache.bindRestRefNormal[pOff + 1] = rny / nLen
                cache.bindRestRefNormal[pOff + 2] = rnz / nLen
            } else {
                cache.bindType[i] = BIND_TYPE_NONE
            }
        }
    }

    fun updatePantiesMesh(
        pantiesMesh: DynamicGlMesh,
        cache: BlossomPantiesCache,
        bodyMesh: DynamicGlMesh,
        vulvaPatchMesh: DynamicGlMesh,
        glansMesh: DynamicGlMesh,
        state: VulvaDeformationState,
        lut: BlossomSdfBodyBuilder.AnteriorSurfaceLut,
        includeLithotomyBody: Boolean,
        plugAnchor: ButtPlugAnchor? = null
    ) {
        val dst = pantiesMesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData
        val pData = vulvaPatchMesh.vertexData
        val pCols = BlossomSdfBodyBuilder.VULVA_PATCH_COLS
        val work = cache.scratchBuf
        val glansApexZ = if (glansMesh.vertexCount > 0) glansMesh.vertexData[2] + 0.018f else Float.NEGATIVE_INFINITY

        val outerSpread = max(state.leftOuter, state.rightOuter).coerceIn(0f, 1f)
        val spreadLiftZ = outerSpread * 0.012f + state.selfSpreadPose * 0.006f

        for (i in 0 until cache.count) {
            val pOff = i * 3
            val mOff = i * 4
            val vNorm = cache.vNorm[i]

            var px: Float
            var py: Float
            var pz: Float
            var nx = cache.restNormal[pOff]
            var ny = cache.restNormal[pOff + 1]
            var nz = cache.restNormal[pOff + 2]

            if (!includeLithotomyBody) {
                // Standalone pelvis mode (Full Body: Off): project front panel directly over pelvis curve
                val rx = cache.restPos[pOff]
                val ry = cache.restPos[pOff + 1]
                val baseZ = if (vNorm < 0.50f) {
                    max(
                        computeAnteriorVulvaBridgeZ(rx, ry, lut),
                        0.09f - 0.28f * rx * rx - 0.22f * max(0f, -ry - 0.54f).let { it * it } -
                            0.12f * max(0f, ry - 0.72f).let { it * it }
                    )
                } else {
                    cache.restPos[pOff + 2]
                }
                px = rx
                py = ry
                pz = baseZ
            } else {
                val rx = cache.restPos[pOff]
                val ry = cache.restPos[pOff + 1]
                val rz = cache.restPos[pOff + 2]

                when (cache.bindType[i]) {
                    BIND_TYPE_BODY_TRI -> {
                        val a = cache.bindTriA[i]; val b = cache.bindTriB[i]; val c = cache.bindTriC[i]
                        val w0 = cache.bindW0[i]; val w1 = cache.bindW1[i]; val w2 = cache.bindW2[i]
                        val ao = a * stride; val bo = b * stride; val co = c * stride

                        val curRefX = bData[ao] * w0 + bData[bo] * w1 + bData[co] * w2
                        val curRefY = bData[ao + 1] * w0 + bData[bo + 1] * w1 + bData[co + 1] * w2
                        val curRefZ = bData[ao + 2] * w0 + bData[bo + 2] * w1 + bData[co + 2] * w2

                        px = rx + (curRefX - cache.bindRestRefPos[pOff])
                        py = ry + (curRefY - cache.bindRestRefPos[pOff + 1])
                        pz = rz + (curRefZ - cache.bindRestRefPos[pOff + 2])

                        // Safety clamp: ensure fabric stays strictly outside moving body triangle normal plane
                        var bnx = bData[ao + 3] * w0 + bData[bo + 3] * w1 + bData[co + 3] * w2
                        var bny = bData[ao + 4] * w0 + bData[bo + 4] * w1 + bData[co + 4] * w2
                        var bnz = bData[ao + 5] * w0 + bData[bo + 5] * w1 + bData[co + 5] * w2
                        val bLen = sqrt(bnx * bnx + bny * bny + bnz * bnz).coerceAtLeast(1e-5f)
                        bnx /= bLen; bny /= bLen; bnz /= bLen
                        val signedDot = (px - curRefX) * bnx + (py - curRefY) * bny + (pz - curRefZ) * bnz
                        if (signedDot < 0f) {
                            px -= bnx * signedDot
                            py -= bny * signedDot
                            pz -= bnz * signedDot
                        }
                        nx = (nx * 0.55f + bnx * 0.45f)
                        ny = (ny * 0.55f + bny * 0.45f)
                        nz = (nz * 0.55f + bnz * 0.45f)
                        val oLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                        nx /= oLen; ny /= oLen; nz /= oLen
                    }
                    BIND_TYPE_PATCH_CELL -> {
                        val c0 = cache.patchC0[i]; val r0 = cache.patchR0[i]
                        val fc = cache.patchFc[i]; val fr = cache.patchFr[i]
                        val i00 = (r0 * pCols + c0) * stride
                        val i10 = (r0 * pCols + c0 + 1) * stride
                        val i01 = ((r0 + 1) * pCols + c0) * stride
                        val i11 = ((r0 + 1) * pCols + c0 + 1) * stride

                        val patchX = bilerp(pData[i00], pData[i10], pData[i01], pData[i11], fc, fr)
                        val patchY = bilerp(pData[i00 + 1], pData[i10 + 1], pData[i01 + 1], pData[i11 + 1], fc, fr)
                        val patchZ = bilerp(pData[i00 + 2], pData[i10 + 2], pData[i01 + 2], pData[i11 + 2], fc, fr)

                        px = rx + (patchX - cache.bindRestRefPos[pOff]) * 0.55f
                        py = ry + (patchY - cache.bindRestRefPos[pOff + 1]) * 0.55f
                        val bridgeZ = computeAnteriorVulvaBridgeZ(px, py, lut) + spreadLiftZ
                        var baseFrontZ = max(max(rz + spreadLiftZ, patchZ), bridgeZ)
                        val glansDist = sqrt((px / 0.14f).let { it * it } + ((py - 0.25f) / 0.20f).let { it * it })
                        if (glansDist < 1f && glansApexZ > baseFrontZ) {
                            val hoodEnv = 1f - smoothStep(0.18f, 1f, glansDist)
                            baseFrontZ += (glansApexZ - baseFrontZ) * hoodEnv
                        }
                        pz = baseFrontZ
                    }
                    else -> {
                        px = rx; py = ry; pz = rz
                    }
                }
            }

            // If a butt plug is inserted alongside panties, smoothly tent back-gusset fabric over the external base/gem
            if (state.showButtPlug && plugAnchor != null) {
                val dx = px - plugAnchor.cx
                val dy = py - plugAnchor.cy
                val dz = pz - plugAnchor.cz
                val axial = dx * plugAnchor.nx + dy * plugAnchor.ny + dz * plugAnchor.nz
                val rx = dx - plugAnchor.nx * axial
                val ry = dy - plugAnchor.ny * axial
                val rz = dz - plugAnchor.nz * axial
                val radial2 = rx * rx + ry * ry + rz * rz
                if (radial2 < 0.084f && axial > -0.05f) {
                    val radialEnv = exp(-radial2 / (0.145f * 0.145f))
                    val targetAxial = 0.008f + (PLUG_GEM_EXPOSED_OFFSET + 0.014f) * radialEnv
                    if (axial < targetAxial) {
                        val lift = targetAxial - axial
                        px += plugAnchor.nx * lift
                        py += plugAnchor.ny * lift
                        pz += plugAnchor.nz * lift
                    }
                }
            }

            // Apply positive clothing thickness clearance outward along surface normal
            val off = cache.clearance[i]
            val wIdx = i * stride
            work[wIdx] = px + nx * off
            work[wIdx + 1] = py + ny * off
            work[wIdx + 2] = pz + nz * off
            work[wIdx + 3] = nx
            work[wIdx + 4] = ny
            work[wIdx + 5] = nz
            work[wIdx + 6] = cache.matChannels[mOff]
            work[wIdx + 7] = cache.matChannels[mOff + 1]
            work[wIdx + 8] = cache.matChannels[mOff + 2]
            work[wIdx + 9] = cache.matChannels[mOff + 3]
        }

        // Exact lateral hip side-seam weld (back side rows weld onto front side rows so 0.000mm gap at hip!)
        for (s in 0..PANTY_SIDE_SEAM_ROWS) {
            val frontRow = s
            val backRow = PANTY_ROWS - 1 - s
            for (edgeCol in intArrayOf(0, PANTY_COLS - 1)) {
                val fIdx = (frontRow * PANTY_COLS + edgeCol) * stride
                val bIdx = (backRow * PANTY_COLS + edgeCol) * stride
                val mx = 0.5f * (work[fIdx] + work[bIdx])
                val my = 0.5f * (work[fIdx + 1] + work[bIdx + 1])
                val mz = 0.5f * (work[fIdx + 2] + work[bIdx + 2])
                work[fIdx] = mx; work[fIdx + 1] = my; work[fIdx + 2] = mz
                work[bIdx] = mx; work[bIdx + 1] = my; work[bIdx + 2] = mz
            }
        }

        computeGridNormals(work, PANTY_COLS, PANTY_ROWS, flipNormals = true, wrapU = false)
        smoothPantiesSideSeamNormals(work)
        System.arraycopy(work, 0, dst, 0, work.size)
        pantiesMesh.commitVertices()
    }

    fun createEmptyButtPlugMesh(): DynamicGlMesh {
        val mesh = DynamicGlMesh(PLUG_VERTEX_COUNT, PLUG_INDEX_COUNT)
        mesh.setIndices(buildGridIndices(PLUG_RADIAL_COLS, PLUG_PROFILE_ROWS, flipWinding = false))
        return mesh
    }

    private fun evaluateButtPlugProfile(t: Float): Triple<Float, Float, Float> {
        val x = t.coerceIn(0f, 1f)
        // Profile runs smoothly from internal bullet tip (s = -0.285f, r ~ 0) through swollen bulb,
        // cinched anal sphincter neck (s = 0.0f, r = 0.068f), flared contoured flange base (s = +0.052f, r = 0.148f),
        // bezel recess, and faceted rose crystal gem dome (s = +0.096f).
        return when {
            x <= 0.08f -> {
                val u = x / 0.08f
                val theta = u * (PI.toFloat() * 0.5f)
                val s = -0.285f + 0.048f * (1f - cos(theta))
                val r = max(0.0012f, 0.068f * sin(theta))
                Triple(s, r, ZONE_PLUG_SILICONE)
            }
            x <= 0.36f -> {
                val u = (x - 0.08f) / 0.28f
                val s = -0.237f + 0.117f * u
                val swell = sin(u * (PI.toFloat() * 0.5f))
                val r = 0.068f + 0.062f * swell
                Triple(s, r, ZONE_PLUG_SILICONE)
            }
            x <= 0.62f -> {
                val u = (x - 0.36f) / 0.26f
                val w = smoothStep(0f, 1f, u)
                val s = -0.120f + 0.120f * u
                val r = 0.130f - 0.062f * w
                Triple(s, r, ZONE_PLUG_SILICONE)
            }
            x <= 0.78f -> {
                val u = (x - 0.62f) / 0.16f
                val w = smoothStep(0f, 1f, u)
                val s = 0.0f + 0.052f * u
                val r = 0.068f + 0.082f * w
                Triple(s, r, ZONE_PLUG_SILICONE)
            }
            x <= 0.85f -> {
                val u = (x - 0.78f) / 0.07f
                val theta = u * (PI.toFloat() * 0.5f)
                val s = 0.052f + 0.017f * sin(theta)
                val r = 0.150f - 0.052f * (1f - cos(theta))
                Triple(s, r, ZONE_PLUG_SILICONE)
            }
            x <= 0.93f -> {
                val u = (x - 0.85f) / 0.08f
                val s = 0.069f + 0.022f * smoothStep(0f, 1f, u)
                val r = 0.098f - 0.036f * u
                Triple(s, r, ZONE_PLUG_JEWEL)
            }
            else -> {
                val u = (x - 0.93f) / 0.07f
                val s = 0.091f + 0.005f * (1f - u * u)
                val r = max(0.0012f, 0.062f * (1f - u))
                Triple(s, r, ZONE_PLUG_JEWEL)
            }
        }
    }

    /**
     * Generates/repositions Blossom's 3D contoured butt plug cleanly anchored into the stretched
     * anal sphincter ring with lubricated neck seating and a sparkling faceted crystal jewel base.
     */
    fun updateButtPlugMesh(
        plugMesh: DynamicGlMesh,
        anchor: ButtPlugAnchor
    ) {
        val dst = plugMesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        // Build right-handed orthonormal local frame around outward anal axis (nx, ny, nz)
        var upX = if (abs(anchor.ny) < 0.88f) 0f else 1f
        var upY = if (abs(anchor.ny) < 0.88f) 1f else 0f
        var upZ = 0f
        // uAxis = normalize(up x N), vAxis = normalize(N x uAxis) -> uAxis x vAxis = +N
        var ux = upY * anchor.nz - upZ * anchor.ny
        var uy = upZ * anchor.nx - upX * anchor.nz
        var uz = upX * anchor.ny - upY * anchor.nx
        val uLen = sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(1e-6f)
        ux /= uLen; uy /= uLen; uz /= uLen
        val vx = anchor.ny * uz - anchor.nz * uy
        val vy = anchor.nz * ux - anchor.nx * uz
        val vz = anchor.nx * uy - anchor.ny * ux

        for (r in 0 until PLUG_PROFILE_ROWS) {
            val t = r.toFloat() / (PLUG_PROFILE_ROWS - 1)
            val (s, rawRadius, zone) = evaluateButtPlugProfile(t)
            val ax = anchor.cx + anchor.nx * s
            val ay = anchor.cy + anchor.ny * s
            val az = anchor.cz + anchor.nz * s
            val isFacetZone = zone > (ZONE_PLUG_SILICONE + 0.5f)
            for (c in 0 until PLUG_RADIAL_COLS) {
                val uNorm = c.toFloat() / (PLUG_RADIAL_COLS - 1)
                val phi = uNorm * (2f * PI.toFloat())
                // Subtle 12-crown crystal facet modulation on exposed gem bevel (seam-continuous c=0..48)
                val facetScale = if (isFacetZone && rawRadius > 0.02f && t < 0.94f) {
                    val crown = abs(cos(phi * 6f))
                    0.965f + 0.035f * crown
                } else {
                    1f
                }
                val rad = rawRadius * facetScale
                val cosP = cos(phi)
                val sinP = sin(phi)
                val rx = ux * cosP + vx * sinP
                val ry = uy * cosP + vy * sinP
                val rz = uz * cosP + vz * sinP

                val out = (r * PLUG_RADIAL_COLS + c) * stride
                dst[out] = ax + rx * rad
                dst[out + 1] = ay + ry * rad
                dst[out + 2] = az + rz * rad
                dst[out + 6] = uNorm
                dst[out + 7] = t
                dst[out + 8] = if (t < 0.58f) 0.58f + 0.42f * t else 0.96f
                dst[out + 9] = zone
            }
        }
        computeGridNormals(dst, PLUG_RADIAL_COLS, PLUG_PROFILE_ROWS, flipNormals = false, wrapU = true)
        // Stabilize pole vertices with clean exact axial normals (ZERO pole dimpling)
        for (c in 0 until PLUG_RADIAL_COLS) {
            val tipOut = c * stride
            dst[tipOut + 3] = -anchor.nx; dst[tipOut + 4] = -anchor.ny; dst[tipOut + 5] = -anchor.nz
            val capOut = ((PLUG_PROFILE_ROWS - 1) * PLUG_RADIAL_COLS + c) * stride
            dst[capOut + 3] = anchor.nx; dst[capOut + 4] = anchor.ny; dst[capOut + 5] = anchor.nz
        }
        plugMesh.commitVertices()
    }

    private fun smoothPantiesSideSeamNormals(data: FloatArray) {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        for (s in 0..PANTY_SIDE_SEAM_ROWS) {
            val frontRow = s
            val backRow = PANTY_ROWS - 1 - s
            for (edgeCol in intArrayOf(0, PANTY_COLS - 1)) {
                val fIdx = (frontRow * PANTY_COLS + edgeCol) * stride
                val bIdx = (backRow * PANTY_COLS + edgeCol) * stride
                var nx = 0.5f * (data[fIdx + 3] + data[bIdx + 3])
                var ny = 0.5f * (data[fIdx + 4] + data[bIdx + 4])
                var nz = 0.5f * (data[fIdx + 5] + data[bIdx + 5])
                val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                nx /= len; ny /= len; nz /= len
                data[fIdx + 3] = nx; data[fIdx + 4] = ny; data[fIdx + 5] = nz
                data[bIdx + 3] = nx; data[bIdx + 4] = ny; data[bIdx + 5] = nz
            }
        }
    }

    // -------------------------------------------------------------------------
    // SDF SAMPLERS (ARM-FREE TORSO FOR BRA, FULL PELVIS SDF FOR PANTIES)
    // -------------------------------------------------------------------------
    private data class SdfRaySample(
        val x: Float,
        val y: Float,
        val z: Float,
        val nx: Float,
        val ny: Float,
        val nz: Float
    )

    private fun torsoSpineZ(y: Float): Float {
        val yc = y.coerceIn(-1.04f, 4.98f)
        val matY = BlossomBodyBuilder.mattressSurfaceZ(yc)
        val upperFill = smoothStep(0.62f, 3.20f, yc)
        val perinealRollZ = -0.34f * smoothStep(-0.34f, -1.04f, yc)
        val thoraxSettle = -0.14f * smoothStep(3.35f, 4.92f, yc)
        return (matY + 0.56f) + 0.14f * upperFill + perinealRollZ + thoraxSettle
    }

    private fun sampleTorsoWrapAtAngle(phi: Float, y: Float): SdfRaySample {
        val yc = y.coerceIn(-1.04f, 4.98f)
        val zSpine = torsoSpineZ(yc)
        val rx = BlossomSdfBodyBuilder.torsoRxAt(yc)
        val ux = sin(phi)
        val uz = cos(phi)
        var r = max(rx, 0.90f) + 0.45f
        for (step in 0 until 40) {
            val px = r * ux
            val pz = zSpine + r * uz
            val d = BlossomSdfBodyBuilder.evaluateTorsoChestSdf(px, yc, pz)
            if (abs(d) < 0.0005f) break
            r = (r - d.coerceIn(-0.16f, 0.28f)).coerceAtLeast(0.08f)
        }
        val px = r * ux
        val pz = zSpine + r * uz
        val eps = 0.014f
        val dx = BlossomSdfBodyBuilder.evaluateTorsoChestSdf(px + eps, yc, pz) -
            BlossomSdfBodyBuilder.evaluateTorsoChestSdf(px - eps, yc, pz)
        val dy = BlossomSdfBodyBuilder.evaluateTorsoChestSdf(px, yc + eps, pz) -
            BlossomSdfBodyBuilder.evaluateTorsoChestSdf(px, yc - eps, pz)
        val dz = BlossomSdfBodyBuilder.evaluateTorsoChestSdf(px, yc, pz + eps) -
            BlossomSdfBodyBuilder.evaluateTorsoChestSdf(px, yc, pz - eps)
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f)
        return SdfRaySample(px, yc, pz, dx / len, dy / len, dz / len)
    }

    private fun sampleShoulderStrapArc(x: Float, alpha: Float, fracV: Float): SdfRaySample {
        val pivotY = 3.72f
        val pivotZ = torsoSpineZ(4.42f) - 0.14f
        val dirY = sin(alpha)
        val dirZ = cos(alpha)
        var r = 1.55f
        // On shoulder trapezius crest (ax <= 1.08), full body SDF gives exact trapezius surface (clean of arms!)
        val sdfEval: (Float, Float, Float) -> Float = { sx, sy, sz ->
            if (fracV in 0.25f..0.72f) {
                BlossomSdfBodyBuilder.evaluateBodySdf(sx, sy, sz)
            } else {
                BlossomSdfBodyBuilder.evaluateTorsoChestSdf(sx, sy, sz)
            }
        }
        for (step in 0 until 42) {
            val py = pivotY + r * dirY
            val pz = pivotZ + r * dirZ
            val d = sdfEval(x, py, pz)
            if (abs(d) < 0.0005f) break
            r = (r - d.coerceIn(-0.15f, 0.26f)).coerceAtLeast(0.18f)
        }
        val py = pivotY + r * dirY
        val pz = pivotZ + r * dirZ
        val eps = 0.014f
        val dx = sdfEval(x + eps, py, pz) - sdfEval(x - eps, py, pz)
        val dy = sdfEval(x, py + eps, pz) - sdfEval(x, py - eps, pz)
        val dz = sdfEval(x, py, pz + eps) - sdfEval(x, py, pz - eps)
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f)
        return SdfRaySample(x, py, pz, dx / len, dy / len, dz / len)
    }

    private fun samplePelvisWrapAtAngle(phi: Float, y: Float): SdfRaySample {
        val yc = y.coerceIn(-1.05f, 1.35f)
        val zSpine = torsoSpineZ(yc) - 0.06f * smoothStep(0.15f, -0.85f, yc)
        val ux = sin(phi)
        val uz = cos(phi)
        var r = 2.15f
        for (step in 0 until 44) {
            val px = r * ux
            val pz = zSpine + r * uz
            val d = BlossomSdfBodyBuilder.evaluateBodySdf(px, yc, pz)
            if (abs(d) < 0.0005f) break
            r = (r - d.coerceIn(-0.16f, 0.28f)).coerceAtLeast(0.10f)
        }
        val px = r * ux
        val pz = zSpine + r * uz
        val eps = 0.014f
        val dx = BlossomSdfBodyBuilder.evaluateBodySdf(px + eps, yc, pz) -
            BlossomSdfBodyBuilder.evaluateBodySdf(px - eps, yc, pz)
        val dy = BlossomSdfBodyBuilder.evaluateBodySdf(px, yc + eps, pz) -
            BlossomSdfBodyBuilder.evaluateBodySdf(px, yc - eps, pz)
        val dz = BlossomSdfBodyBuilder.evaluateBodySdf(px, yc, pz + eps) -
            BlossomSdfBodyBuilder.evaluateBodySdf(px, yc, pz - eps)
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f)
        return SdfRaySample(px, yc, pz, dx / len, dy / len, dz / len)
    }

    private fun samplePelvisRayFromCore(x: Float, pitchRad: Float, targetYHint: Float): SdfRaySample {
        val coreY = -0.18f + 0.15f * targetYHint.coerceIn(-0.8f, 0.8f)
        val coreZ = torsoSpineZ(coreY) - 0.14f
        val dirY = sin(pitchRad)
        val dirZ = cos(pitchRad)
        var r = 1.25f
        for (step in 0 until 44) {
            val py = coreY + r * dirY
            val pz = coreZ + r * dirZ
            val d = BlossomSdfBodyBuilder.evaluateBodySdf(x, py, pz)
            if (abs(d) < 0.0005f) break
            r = (r - d.coerceIn(-0.14f, 0.24f)).coerceAtLeast(0.10f)
        }
        val py = coreY + r * dirY
        val pz = coreZ + r * dirZ
        val eps = 0.014f
        val dx = BlossomSdfBodyBuilder.evaluateBodySdf(x + eps, py, pz) -
            BlossomSdfBodyBuilder.evaluateBodySdf(x - eps, py, pz)
        val dy = BlossomSdfBodyBuilder.evaluateBodySdf(x, py + eps, pz) -
            BlossomSdfBodyBuilder.evaluateBodySdf(x, py - eps, pz)
        val dz = BlossomSdfBodyBuilder.evaluateBodySdf(x, py, pz + eps) -
            BlossomSdfBodyBuilder.evaluateBodySdf(x, py, pz - eps)
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f)
        return SdfRaySample(x, py, pz, dx / len, dy / len, dz / len)
    }

    // -------------------------------------------------------------------------
    // SHARED GEOMETRY & MATH PRIMITIVES
    // -------------------------------------------------------------------------
    private fun invertBreastSquircle(ex: Float, ey: Float): Pair<Float, Float> {
        val r2 = (ex * ex + ey * ey).coerceAtMost(0.995f)
        val s = ex * ex - ey * ey
        val disc = ((2f + s) * (2f + s) - 4f * (r2 + s)).coerceAtLeast(0f)
        val u2 = ((2f + s - sqrt(disc)) * 0.5f).coerceIn(0f, 1f)
        val v2 = (u2 - s).coerceIn(0f, 1f)
        val u = if (ex < 0f) -sqrt(u2) else sqrt(u2)
        val v = if (ey < 0f) -sqrt(v2) else sqrt(v2)
        return invertWarpScalar(u) to invertWarpScalar(v)
    }

    private fun invertWarpScalar(target: Float): Float {
        var t = target.coerceIn(-1f, 1f)
        for (k in 0 until 6) {
            val f = 0.46f * t + 0.54f * t * t * t - target
            val fp = 0.46f + 1.62f * t * t
            t = (t - f / fp).coerceIn(-1f, 1f)
        }
        return t
    }

    private fun bilerp(v00: Float, v10: Float, v01: Float, v11: Float, fx: Float, fy: Float): Float {
        val a = v00 + (v10 - v00) * fx
        val b = v01 + (v11 - v01) * fx
        return a + (b - a) * fy
    }

    private fun closestPointOnTriangle3D(
        px: Float, py: Float, pz: Float,
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        cx: Float, cy: Float, cz: Float,
        outBary: FloatArray
    ): Float {
        val abx = bx - ax; val aby = by - ay; val abz = bz - az
        val acx = cx - ax; val acy = cy - ay; val acz = cz - az
        val apx = px - ax; val apy = py - ay; val apz = pz - az

        val d1 = abx * apx + aby * apy + abz * apz
        val d2 = acx * apx + acy * apy + acz * apz
        if (d1 <= 0f && d2 <= 0f) {
            outBary[0] = 1f; outBary[1] = 0f; outBary[2] = 0f
            return apx * apx + apy * apy + apz * apz
        }

        val bpx = px - bx; val bpy = py - by; val bpz = pz - bz
        val d3 = abx * bpx + aby * bpy + abz * bpz
        val d4 = acx * bpx + acy * bpy + acz * bpz
        if (d3 >= 0f && d4 <= d3) {
            outBary[0] = 0f; outBary[1] = 1f; outBary[2] = 0f
            return bpx * bpx + bpy * bpy + bpz * bpz
        }

        val vc = d1 * d4 - d3 * d2
        if (vc <= 0f && d1 >= 0f && d3 <= 0f) {
            val v = d1 / (d1 - d3).coerceAtLeast(1e-8f)
            outBary[0] = 1f - v; outBary[1] = v; outBary[2] = 0f
            val dx = apx - abx * v; val dy = apy - aby * v; val dz = apz - abz * v
            return dx * dx + dy * dy + dz * dz
        }

        val cpx = px - cx; val cpy = py - cy; val cpz = pz - cz
        val d5 = abx * cpx + aby * cpy + abz * cpz
        val d6 = acx * cpx + acy * cpy + acz * cpz
        if (d6 >= 0f && d5 <= d6) {
            outBary[0] = 0f; outBary[1] = 0f; outBary[2] = 1f
            return cpx * cpx + cpy * cpy + cpz * cpz
        }

        val vb = d5 * d2 - d1 * d6
        if (vb <= 0f && d2 >= 0f && d6 <= 0f) {
            val w = d2 / (d2 - d6).coerceAtLeast(1e-8f)
            outBary[0] = 1f - w; outBary[1] = 0f; outBary[2] = w
            val dx = apx - acx * w; val dy = apy - acy * w; val dz = apz - acz * w
            return dx * dx + dy * dy + dz * dz
        }

        val va = d3 * d6 - d5 * d4
        if (va <= 0f && (d4 - d3) >= 0f && (d5 - d6) >= 0f) {
            val w = (d4 - d3) / ((d4 - d3) + (d5 - d6)).coerceAtLeast(1e-8f)
            outBary[0] = 0f; outBary[1] = 1f - w; outBary[2] = w
            val dx = bpx - (cx - bx) * w; val dy = bpy - (cy - by) * w; val dz = bpz - (cz - bz) * w
            return dx * dx + dy * dy + dz * dz
        }

        val denom = 1f / (va + vb + vc).coerceAtLeast(1e-8f)
        val v = vb * denom
        val w = vc * denom
        val u = 1f - v - w
        outBary[0] = u; outBary[1] = v; outBary[2] = w
        val dx = px - (ax * u + bx * v + cx * w)
        val dy = py - (ay * u + by * v + cy * w)
        val dz = pz - (az * u + bz * v + cz * w)
        return dx * dx + dy * dy + dz * dz
    }

    private fun buildGridIndices(cols: Int, rows: Int, flipWinding: Boolean = false): ShortArray {
        val out = ShortArray((cols - 1) * (rows - 1) * 6)
        var k = 0
        for (r in 0 until rows - 1) {
            for (c in 0 until cols - 1) {
                val i0 = (r * cols + c).toShort()
                val i1 = (r * cols + c + 1).toShort()
                val i2 = ((r + 1) * cols + c).toShort()
                val i3 = ((r + 1) * cols + c + 1).toShort()
                if (flipWinding) {
                    out[k++] = i0; out[k++] = i2; out[k++] = i1
                    out[k++] = i1; out[k++] = i2; out[k++] = i3
                } else {
                    out[k++] = i0; out[k++] = i1; out[k++] = i2
                    out[k++] = i1; out[k++] = i3; out[k++] = i2
                }
            }
        }
        return out
    }

    private fun computeGridNormals(
        data: FloatArray,
        cols: Int,
        rows: Int,
        flipNormals: Boolean,
        wrapU: Boolean
    ) {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val sign = if (flipNormals) -1f else 1f
        for (r in 0 until rows) {
            val rPrev = max(0, r - 1)
            val rNext = min(rows - 1, r + 1)
            for (c in 0 until cols) {
                val cPrev = if (wrapU && c == 0) cols - 2 else max(0, c - 1)
                val cNext = if (wrapU && c == cols - 1) 1 else min(cols - 1, c + 1)

                val iL = (r * cols + cPrev) * stride
                val iR = (r * cols + cNext) * stride
                val iD = (rPrev * cols + c) * stride
                val iU = (rNext * cols + c) * stride

                val tx = data[iR] - data[iL]
                val ty = data[iR + 1] - data[iL + 1]
                val tz = data[iR + 2] - data[iL + 2]

                val bx = data[iU] - data[iD]
                val by = data[iU + 1] - data[iD + 1]
                val bz = data[iU + 2] - data[iD + 2]

                var nx = (ty * bz - tz * by) * sign
                var ny = (tz * bx - tx * bz) * sign
                var nz = (tx * by - ty * bx) * sign

                val len = sqrt(nx * nx + ny * ny + nz * nz)
                if (len > 1e-5f) {
                    nx /= len; ny /= len; nz /= len
                } else {
                    nx = 0f; ny = 0f; nz = 1f
                }

                val idx = (r * cols + c) * stride
                data[idx + 3] = nx; data[idx + 4] = ny; data[idx + 5] = nz
            }
        }
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun smoothBell(x: Float, lo: Float, hi: Float, edge: Float): Float =
        smoothStep(lo - edge, lo + edge, x) * (1f - smoothStep(hi - edge, hi + edge, x))
}
