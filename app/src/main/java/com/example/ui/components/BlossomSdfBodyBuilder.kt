package com.example.ui.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Unified Smooth-Min Signed Distance Field (SDF) + Surface Nets 3D lower-body generator for Blossom.
 *
 * Architectural purpose:
 *  - Fuses the reclining torso (lower ribcage, hourglass waist, rounded abdomen, navel, hips),
 *    dual-hemisphere buttocks, two-bone bent legs (thighs, sculpted knees, calves, slender ankles),
 *    and flat-resting sculpted feet into ONE unbroken watertight manifold using cubic polynomial
 *    smooth-min blending (`smin`).
 *  - Eliminates all separate-mesh Z-buffer intersection seams across the hips, inguinal folds,
 *    gluteal-to-posterior-thigh junction, and ankles.
 *  - Pairs with an ultra-high-resolution (128x144, ~0.5mm center spacing) deformable anterior
 *    vulva/perineum/anus patch projected directly onto the exact SDF=0 surface with matched
 *    analytical SDF gradient normals for a completely invisible skin transition.
 */
internal object BlossomSdfBodyBuilder {

    const val VULVA_PATCH_COLS = 128
    const val VULVA_PATCH_ROWS = 144

    // Elliptical patch footprint on the anterior pelvis (covers mons +0.72 through lower gluteal-cleft anus -0.86 at 100% detail!)
    const val PATCH_CENTER_Y = -0.06f
    const val PATCH_RX = 0.64f
    const val PATCH_RY = 1.02f
    // v64.0 Modest anterior anal shift (+0.068 units -> anusCenterY = -0.714 with betaShortPerineum)
    // reducing fourchette-to-anus distance from 0.334 (~3.9cm) to 0.266 (~3.1cm anatomical norm)
    const val V64_PERINEAL_EXTRA_SHIFT_Y = 0.068f

    // Seam A (Geometry) constants — betaSmoothVulvaSeam
    const val SEAM_A_COLLAR_RECESS_START = 0.70f
    const val SEAM_A_COLLAR_RECESS_END = 0.84f
    const val SEAM_A_COLLAR_RECESS_DEPTH = 0.088f
    const val SEAM_A_PERIANAL_RECESS_DEPTH = 0.042f
    const val SEAM_A_BODY_SMOOTH_INNER = 0.84f
    const val SEAM_A_BODY_SMOOTH_FADE_START = 1.12f
    const val SEAM_A_BODY_SMOOTH_OUTER = 1.26f
    const val SEAM_A_BODY_SMOOTH_PASSES = 2
    const val SEAM_A_BODY_SMOOTH_LAMBDA = 0.42f
    const val SEAM_A_POS_FEATHER_START = 0.58f
    const val SEAM_A_POS_FEATHER_END = 0.84f
    const val SEAM_A_ANUS_PROTECT_FADE_START = 0.84f
    const val SEAM_A_ANUS_PROTECT_FADE_END = 0.95f
    const val SEAM_A_MESH_POS_BLEND_START = 0.80f
    const val SEAM_A_MESH_POS_BLEND_END = 0.96f
    const val SEAM_A_NORMAL_BLEND_START = 0.56f
    const val SEAM_A_NORMAL_BLEND_END = 0.84f
    const val SEAM_A_MESH_NORMAL_BLEND_START = 0.80f
    const val SEAM_A_MESH_NORMAL_BLEND_END = 0.96f
    const val SEAM_TARGET_MIN_EDGE_R = 0.70f
    const val SEAM_TRI_MIN_NZ_SUM = 0.02f
    const val SEAM_RAY_MAX_DIST = 0.065f

    // Seam B (Color) constants — betaBlendVulvaSeamColor (widens fade across outer ~40% of patch radius)
    const val SEAM_B_MAT_FEATHER_START = 0.56f
    const val SEAM_B_MAT_FEATHER_END = 0.96f
    const val SEAM_B_ANUS_MAT_FADE_START = 0.84f
    const val SEAM_B_ANUS_MAT_FADE_END = 0.95f
    const val SEAM_B_BODY_MAT_BLEND_START = 0.72f
    const val SEAM_B_BODY_MAT_BLEND_END = 0.96f
    const val BODY_BASE_WETNESS = 0.055f

    private const val MIN_X = -2.96f
    private const val MAX_X = 2.96f
    private const val MIN_Y = -5.92f
    private const val MAX_Y = 6.32f
    private const val MIN_Z = -2.45f
    private const val MAX_Z = 2.40f
    private const val STEP = 0.082f

    private const val LUT_SIZE = 65
    private const val LUT_MIN_X = -0.72f
    private const val LUT_MAX_X = 0.72f
    private const val LUT_MIN_Y = -1.22f
    private const val LUT_MAX_Y = 1.08f

    class AnteriorSurfaceLut(
        val size: Int,
        val zValues: FloatArray,
        val aoValues: FloatArray,
        val pigmentValues: FloatArray
    ) {
        private val invSpanX = 1f / (LUT_MAX_X - LUT_MIN_X)
        private val invSpanY = 1f / (LUT_MAX_Y - LUT_MIN_Y)
        private val maxIdxF = (size - 1).toFloat()
        private val maxIdx0 = size - 2

        private fun sampleBilinear(table: FloatArray, x: Float, y: Float): Float {
            val u = ((x - LUT_MIN_X) * invSpanX).coerceIn(0f, 1f) * maxIdxF
            val v = ((y - LUT_MIN_Y) * invSpanY).coerceIn(0f, 1f) * maxIdxF
            val ix0 = u.toInt().coerceIn(0, maxIdx0)
            val iy0 = v.toInt().coerceIn(0, maxIdx0)
            val fx = u - ix0
            val fy = v - iy0
            val r0 = iy0 * size + ix0
            val r1 = r0 + size
            val v0 = table[r0] + (table[r0 + 1] - table[r0]) * fx
            val v1 = table[r1] + (table[r1 + 1] - table[r1]) * fx
            return v0 + (v1 - v0) * fy
        }

        fun sampleZ(x: Float, y: Float): Float = sampleBilinear(zValues, x, y)
        fun sampleAo(x: Float, y: Float): Float = sampleBilinear(aoValues, x, y)
        fun samplePigment(x: Float, y: Float): Float = sampleBilinear(pigmentValues, x, y)

        /** Samples Z (returned) and optionally AO/pigment into [outAoPig] sharing a single bilinear index lookup. */
        fun sampleZAndMat(x: Float, y: Float, needMat: Boolean, outAoPig: FloatArray): Float {
            val u = ((x - LUT_MIN_X) * invSpanX).coerceIn(0f, 1f) * maxIdxF
            val v = ((y - LUT_MIN_Y) * invSpanY).coerceIn(0f, 1f) * maxIdxF
            val ix0 = u.toInt().coerceIn(0, maxIdx0)
            val iy0 = v.toInt().coerceIn(0, maxIdx0)
            val fx = u - ix0
            val fy = v - iy0
            val r0 = iy0 * size + ix0
            val r1 = r0 + size
            val z0 = zValues[r0] + (zValues[r0 + 1] - zValues[r0]) * fx
            val z1 = zValues[r1] + (zValues[r1 + 1] - zValues[r1]) * fx
            if (needMat) {
                val a0 = aoValues[r0] + (aoValues[r0 + 1] - aoValues[r0]) * fx
                val a1 = aoValues[r1] + (aoValues[r1 + 1] - aoValues[r1]) * fx
                outAoPig[0] = a0 + (a1 - a0) * fy
                val p0 = pigmentValues[r0] + (pigmentValues[r0 + 1] - pigmentValues[r0]) * fx
                val p1 = pigmentValues[r1] + (pigmentValues[r1 + 1] - pigmentValues[r1]) * fx
                outAoPig[1] = p0 + (p1 - p0) * fy
            }
            return z0 + (z1 - z0) * fy
        }
    }

    fun buildAnteriorSurfaceLut(
        betaShortPerineum: Boolean = false,
        betaSoftButtockTable: Boolean = false,
        betaInferiorGlutealReconcile: Boolean = false,
        betaPerinealProportion: Boolean = false
    ): AnteriorSurfaceLut {
        val count = LUT_SIZE * LUT_SIZE
        val zTable = FloatArray(count)
        val aoTable = FloatArray(count)
        val pigmentTable = FloatArray(count)
        BlossomParallelWorkers.parallelFor(LUT_SIZE, minChunk = 8) { _, startJ, endJ ->
            for (j in startJ until endJ) {
                val y = LUT_MIN_Y + (j.toFloat() / (LUT_SIZE - 1)) * (LUT_MAX_Y - LUT_MIN_Y)
                for (i in 0 until LUT_SIZE) {
                    val x = LUT_MIN_X + (i.toFloat() / (LUT_SIZE - 1)) * (LUT_MAX_X - LUT_MIN_X)
                    val s = sampleBodySurfacePoint(
                        x = x,
                        y = y,
                        betaShortPerineum = betaShortPerineum,
                        betaSoftButtockTable = betaSoftButtockTable,
                        betaInferiorGlutealReconcile = betaInferiorGlutealReconcile,
                        betaPerinealProportion = betaPerinealProportion
                    )
                    val idx = j * LUT_SIZE + i
                    zTable[idx] = s.z
                    aoTable[idx] = s.ao
                    pigmentTable[idx] = s.pigment
                }
            }
        }
        return AnteriorSurfaceLut(LUT_SIZE, zTable, aoTable, pigmentTable)
    }

    /**
     * Effective inferior vertical half-span of the vulva patch as a function of normalized |ex|.
     * At the midline (|ex| = 0), the pelvis underside wraps cleanly around y ~ -0.96 whereas
     * laterally (|ex| >= 0.45) the inner thighs extend down to y ~ -1.08. Conforming the inferior
     * patch boundary to this real pelvic contour ensures 100% of patch vertices hit the valid
     * anterior-inferior body surface (0 ray misses, 0 folded rim triangles) while keeping the
     * anus and perineum strictly inside the patch.
     */
    internal fun inferiorPatchRyAt(absEx: Float, edgeR: Float = 1f): Float {
        val lat = smoothStep(0.06f, 0.62f, absEx)
        val rimRy = 0.908f + (PATCH_RY - 0.908f) * lat
        val outerFade = smoothStep(0.62f, 0.96f, edgeR)
        return PATCH_RY + (rimRy - PATCH_RY) * outerFade
    }

    internal fun evaluatePatchOvalR(x: Float, y: Float): Float {
        val ex = x / PATCH_RX
        val rawEy = (y - PATCH_CENTER_Y) / PATCH_RY
        val rawR = sqrt(ex * ex + rawEy * rawEy)
        val ry = if (y < PATCH_CENTER_Y) inferiorPatchRyAt(abs(ex), rawR) else PATCH_RY
        val ey = (y - PATCH_CENTER_Y) / ry
        return sqrt(ex * ex + ey * ey)
    }

    fun evaluateVulvaPatchMatMask(
        x: Float,
        y: Float,
        betaShortPerineum: Boolean = false,
        betaBlendVulvaSeamColor: Boolean = false,
        betaPerinealProportion: Boolean = false
    ): Float {
        val ex = x / PATCH_RX
        val rawEy = (y - PATCH_CENTER_Y) / PATCH_RY
        if (ex * ex + rawEy * rawEy <= SEAM_B_MAT_FEATHER_START * SEAM_B_MAT_FEATHER_START) {
            return 1f
        }
        val edgeR = evaluatePatchOvalR(x, y).coerceIn(0f, 1f)
        val anusCenterY = (if (betaShortPerineum) -0.782f else -0.86f) +
            (if (betaPerinealProportion) V64_PERINEAL_EXTRA_SHIFT_Y else 0f)
        val anusProtect = exp(-((x / 0.17f).let { it * it } + ((y - anusCenterY) / 0.16f).let { it * it }))
        val matFeather = if (betaBlendVulvaSeamColor) {
            1f - quinticStep(SEAM_B_MAT_FEATHER_START, SEAM_B_MAT_FEATHER_END, edgeR)
        } else {
            1f - smoothStep(0.62f, 0.90f, edgeR)
        }
        val anusMatProtect = if (betaBlendVulvaSeamColor) {
            anusProtect * (1f - quinticStep(SEAM_B_ANUS_MAT_FADE_START, SEAM_B_ANUS_MAT_FADE_END, edgeR))
        } else {
            anusProtect
        }
        return (matFeather + (1f - matFeather) * anusMatProtect * 0.82f).coerceIn(0f, 1f)
    }

    class BlossomVulvaPatchCache(
        val cols: Int,
        val rows: Int
    ) {
        val count = cols * rows
        val baseX = FloatArray(count)
        val baseY = FloatArray(count)
        val baseZ = FloatArray(count)
        val baseNx = FloatArray(count)
        val baseNy = FloatArray(count)
        val baseNz = FloatArray(count)
        val baseAo = FloatArray(count)
        val basePigment = FloatArray(count)
        val edgeR = FloatArray(count)

        // Exact body-triangle 3D seam targets & persistent barycentric attachments (v51.0)
        // populated against blossomBodyMesh so posed leg + glute deformations reconstruct the
        // outer Seam D perimeter directly from the final deformed body triangle surface!
        val seamMeshX = FloatArray(count)
        val seamMeshY = FloatArray(count)
        val seamMeshZ = FloatArray(count)
        val seamMeshNx = FloatArray(count)
        val seamMeshNy = FloatArray(count)
        val seamMeshNz = FloatArray(count)
        val seamMeshAo = FloatArray(count)
        val seamMeshPigment = FloatArray(count)
        val seamTriA = IntArray(count)
        val seamTriB = IntArray(count)
        val seamTriC = IntArray(count)
        val seamBaryA = FloatArray(count)
        val seamBaryB = FloatArray(count)
        val seamBaryC = FloatArray(count)
        val hasSeamMatch = BooleanArray(count)

        // Exact rest-pelvis posed snapshot (6 floats/vert: x,y,z,nx,ny,nz) populated by updateBlossomVulvaPatch
        // so v48.0+ betaRealismFullFrontThigh can co-deform the outer peripheral thigh-skirt of the patch
        // and restore bit-identically when toggled OFF or returned to neutral.
        val posedRestPosNorm = FloatArray(count * 6)
        var hasPosedRestSnapshot: Boolean = false

        /**
         * A raised leg turned some of the patch's points ([LegRaiseSkin.turnPatch]) since it was last posed in full: the next
         * pose rewrites every point from [posedRestPosNorm], not only the thigh skirt, or they would be turned again.
         */
        var raiseTurned: Boolean = false

        // v58.0 Rest-space cached thigh-pelvis ownership & diagnostic fields (zero per-frame SDF cost!)
        val fullFrontThighHipW = FloatArray(count)
        val sdfThighOwnershipHipW = FloatArray(count)
        val cleanSdfOwnershipHipW = FloatArray(count)
        val rawSdfOwnershipW = FloatArray(count)
        val pelvicCoreProtectionW = FloatArray(count)
        // v60.0 Rest-space cached gluteal-femoral structural continuity ownership & depth-aware core mask
        val gluteContinuityHipW = FloatArray(count)
        val gluteContinuityCoreProtW = FloatArray(count)
        val gluteBridgeOwnW = FloatArray(count)
        // v61.0 Rest-space cached inferomedial gluteal & perianal soft-tissue coupling weights
        val inferomedialGluteHipW = FloatArray(count)
        val inferomedialCoreProtW = FloatArray(count)
        var inferomedialNormalTris: IntArray = IntArray(0)
        var inferomedialNormalVerts: IntArray = IntArray(0)
        var inferomedialNormalBlendW: FloatArray = FloatArray(0)
        // v62.0 Rest-space cached pelvic-thigh seam & root continuity weights + zero-alloc normal lists
        val pelvicSeamContHipW = FloatArray(count)
        val pelvicSeamContCoreProtW = FloatArray(count)
        var pelvicSeamNormalTris: IntArray = IntArray(0)
        var pelvicSeamNormalVerts: IntArray = IntArray(0)
        var pelvicSeamNormalBlendW: FloatArray = FloatArray(0)
        // v63.0 Rest-space cached inferior gluteal & pelvic seam reconciliation weights + zero-alloc normal lists
        val infGluteReconcileHipW = FloatArray(count)
        val infGluteReconcileCoreProtW = FloatArray(count)
        var infGluteReconcileNormalTris: IntArray = IntArray(0)
        var infGluteReconcileNormalVerts: IntArray = IntArray(0)
        var infGluteReconcileNormalBlendW: FloatArray = FloatArray(0)
        // v64.0 Rest-space cached refined core-mask & gluteal-continuity weights + zero-alloc normal lists
        val v64RefinedHipW = FloatArray(count)
        val v64RefinedCoreProtW = FloatArray(count)
        var v64RefinedNormalTris: IntArray = IntArray(0)
        var v64RefinedNormalVerts: IntArray = IntArray(0)
        var v64RefinedNormalBlendW: FloatArray = FloatArray(0)
        // v65.0 Rest-space cached inferomedial gluteal volumetric displacement & normal lists (zero per-frame SDF cost!)
        val v65InfGluteVolDx = FloatArray(count)
        val v65InfGluteVolDy = FloatArray(count)
        val v65InfGluteVolDz = FloatArray(count)
        val v65InfGluteVolW = FloatArray(count)
        var v65InfGluteVolNormalTris: IntArray = IntArray(0)
        var v65InfGluteVolNormalVerts: IntArray = IntArray(0)
        var v65InfGluteVolNormalBlendW: FloatArray = FloatArray(0)
        // v66.0 Rest-space cached distributed gluteal volumetric displacement & normal lists (zero per-frame SDF cost!)
        val v66DistGluteVolDx = FloatArray(count)
        val v66DistGluteVolDy = FloatArray(count)
        val v66DistGluteVolDz = FloatArray(count)
        val v66DistGluteVolW = FloatArray(count)
        var v66DistGluteVolNormalTris: IntArray = IntArray(0)
        var v66DistGluteVolNormalVerts: IntArray = IntArray(0)
        var v66DistGluteVolNormalBlendW: FloatArray = FloatArray(0)
        val normalAccNx = FloatArray(count)
        val normalAccNy = FloatArray(count)
        val normalAccNz = FloatArray(count)
        var activeHipVertIndices: IntArray = IntArray(0)
        var hasOwnershipCache: Boolean = false

        // v59.0 Cached static per-vertex seam masks & blended rest attributes (rebuilt only on beta toggle change)
        val cachedVMask = FloatArray(count)
        val cachedMatMask = FloatArray(count)
        val cachedNormalBlend = FloatArray(count)
        val cachedPx = FloatArray(count)
        val cachedPy = FloatArray(count)
        val cachedBaseZ = FloatArray(count)
        val cachedBaseAo = FloatArray(count)
        val cachedBasePigment = FloatArray(count)
        val cachedBaseNx = FloatArray(count)
        val cachedBaseNy = FloatArray(count)
        val cachedBaseNz = FloatArray(count)
        var cachedStaticBlendKey: Int = -1

        fun copyFrom(src: BlossomVulvaPatchCache) {
            System.arraycopy(src.baseX, 0, baseX, 0, count)
            System.arraycopy(src.baseY, 0, baseY, 0, count)
            System.arraycopy(src.baseZ, 0, baseZ, 0, count)
            System.arraycopy(src.baseNx, 0, baseNx, 0, count)
            System.arraycopy(src.baseNy, 0, baseNy, 0, count)
            System.arraycopy(src.baseNz, 0, baseNz, 0, count)
            System.arraycopy(src.baseAo, 0, baseAo, 0, count)
            System.arraycopy(src.basePigment, 0, basePigment, 0, count)
            System.arraycopy(src.edgeR, 0, edgeR, 0, count)
            System.arraycopy(src.seamMeshX, 0, seamMeshX, 0, count)
            System.arraycopy(src.seamMeshY, 0, seamMeshY, 0, count)
            System.arraycopy(src.seamMeshZ, 0, seamMeshZ, 0, count)
            System.arraycopy(src.seamMeshNx, 0, seamMeshNx, 0, count)
            System.arraycopy(src.seamMeshNy, 0, seamMeshNy, 0, count)
            System.arraycopy(src.seamMeshNz, 0, seamMeshNz, 0, count)
            System.arraycopy(src.seamMeshAo, 0, seamMeshAo, 0, count)
            System.arraycopy(src.seamMeshPigment, 0, seamMeshPigment, 0, count)
            System.arraycopy(src.seamTriA, 0, seamTriA, 0, count)
            System.arraycopy(src.seamTriB, 0, seamTriB, 0, count)
            System.arraycopy(src.seamTriC, 0, seamTriC, 0, count)
            System.arraycopy(src.seamBaryA, 0, seamBaryA, 0, count)
            System.arraycopy(src.seamBaryB, 0, seamBaryB, 0, count)
            System.arraycopy(src.seamBaryC, 0, seamBaryC, 0, count)
            System.arraycopy(src.hasSeamMatch, 0, hasSeamMatch, 0, count)
            System.arraycopy(src.posedRestPosNorm, 0, posedRestPosNorm, 0, count * 6)
            hasPosedRestSnapshot = src.hasPosedRestSnapshot
            raiseTurned = src.raiseTurned
            System.arraycopy(src.fullFrontThighHipW, 0, fullFrontThighHipW, 0, count)
            System.arraycopy(src.sdfThighOwnershipHipW, 0, sdfThighOwnershipHipW, 0, count)
            System.arraycopy(src.cleanSdfOwnershipHipW, 0, cleanSdfOwnershipHipW, 0, count)
            System.arraycopy(src.rawSdfOwnershipW, 0, rawSdfOwnershipW, 0, count)
            System.arraycopy(src.pelvicCoreProtectionW, 0, pelvicCoreProtectionW, 0, count)
            System.arraycopy(src.gluteContinuityHipW, 0, gluteContinuityHipW, 0, count)
            System.arraycopy(src.gluteContinuityCoreProtW, 0, gluteContinuityCoreProtW, 0, count)
            System.arraycopy(src.gluteBridgeOwnW, 0, gluteBridgeOwnW, 0, count)
            System.arraycopy(src.inferomedialGluteHipW, 0, inferomedialGluteHipW, 0, count)
            System.arraycopy(src.inferomedialCoreProtW, 0, inferomedialCoreProtW, 0, count)
            inferomedialNormalTris = src.inferomedialNormalTris.copyOf()
            inferomedialNormalVerts = src.inferomedialNormalVerts.copyOf()
            inferomedialNormalBlendW = src.inferomedialNormalBlendW.copyOf()
            System.arraycopy(src.pelvicSeamContHipW, 0, pelvicSeamContHipW, 0, count)
            System.arraycopy(src.pelvicSeamContCoreProtW, 0, pelvicSeamContCoreProtW, 0, count)
            pelvicSeamNormalTris = src.pelvicSeamNormalTris.copyOf()
            pelvicSeamNormalVerts = src.pelvicSeamNormalVerts.copyOf()
            pelvicSeamNormalBlendW = src.pelvicSeamNormalBlendW.copyOf()
            System.arraycopy(src.infGluteReconcileHipW, 0, infGluteReconcileHipW, 0, count)
            System.arraycopy(src.infGluteReconcileCoreProtW, 0, infGluteReconcileCoreProtW, 0, count)
            infGluteReconcileNormalTris = src.infGluteReconcileNormalTris.copyOf()
            infGluteReconcileNormalVerts = src.infGluteReconcileNormalVerts.copyOf()
            infGluteReconcileNormalBlendW = src.infGluteReconcileNormalBlendW.copyOf()
            System.arraycopy(src.v64RefinedHipW, 0, v64RefinedHipW, 0, count)
            System.arraycopy(src.v64RefinedCoreProtW, 0, v64RefinedCoreProtW, 0, count)
            v64RefinedNormalTris = src.v64RefinedNormalTris.copyOf()
            v64RefinedNormalVerts = src.v64RefinedNormalVerts.copyOf()
            v64RefinedNormalBlendW = src.v64RefinedNormalBlendW.copyOf()
            System.arraycopy(src.v65InfGluteVolDx, 0, v65InfGluteVolDx, 0, count)
            System.arraycopy(src.v65InfGluteVolDy, 0, v65InfGluteVolDy, 0, count)
            System.arraycopy(src.v65InfGluteVolDz, 0, v65InfGluteVolDz, 0, count)
            System.arraycopy(src.v65InfGluteVolW, 0, v65InfGluteVolW, 0, count)
            v65InfGluteVolNormalTris = src.v65InfGluteVolNormalTris.copyOf()
            v65InfGluteVolNormalVerts = src.v65InfGluteVolNormalVerts.copyOf()
            v65InfGluteVolNormalBlendW = src.v65InfGluteVolNormalBlendW.copyOf()
            System.arraycopy(src.v66DistGluteVolDx, 0, v66DistGluteVolDx, 0, count)
            System.arraycopy(src.v66DistGluteVolDy, 0, v66DistGluteVolDy, 0, count)
            System.arraycopy(src.v66DistGluteVolDz, 0, v66DistGluteVolDz, 0, count)
            System.arraycopy(src.v66DistGluteVolW, 0, v66DistGluteVolW, 0, count)
            v66DistGluteVolNormalTris = src.v66DistGluteVolNormalTris.copyOf()
            v66DistGluteVolNormalVerts = src.v66DistGluteVolNormalVerts.copyOf()
            v66DistGluteVolNormalBlendW = src.v66DistGluteVolNormalBlendW.copyOf()
            activeHipVertIndices = src.activeHipVertIndices.copyOf()
            hasOwnershipCache = src.hasOwnershipCache
            cachedStaticBlendKey = -1
        }
    }

    data class SdfSurfaceSample(
        val z: Float,
        val nx: Float,
        val ny: Float,
        val nz: Float,
        val ao: Float,
        val pigment: Float
    )

    fun mattressSurfaceZ(y: Float): Float = BlossomBodyBuilder.mattressSurfaceZ(y)

    /**
     * Evaluates the exact signed distance (negative inside, positive outside) to Blossom's
     * single unified reclining full body (feet, legs, buttocks, pelvis, abdomen, ribcage,
     * feminine shoulders, reclining arms & palms, and slender neck).
     */
    fun evaluateBodySdf(
        x: Float,
        y: Float,
        z: Float,
        betaShortPerineum: Boolean = false,
        betaSoftButtockTable: Boolean = false,
        betaInferiorGlutealReconcile: Boolean = false,
        betaPerinealProportion: Boolean = false,
        supineContact: Boolean = true
    ): Float {
        val ax = abs(x)

        // ---------------------------------------------------------------------
        // 1. CONTINUOUS RECLINING TORSO (PELVIS -> ABDOMEN -> WAIST -> RIBCAGE -> SHOULDERS)
        // ---------------------------------------------------------------------
        val yc = y.coerceIn(-1.04f, 4.98f)
        val matY = mattressSurfaceZ(yc)
        val upperFill = smoothStep(0.62f, 3.20f, yc)
        // Smooth organic posterior roll across the perineum into the gluteal cleft (zero protruding pouch!)
        val perinealRollZ = -0.34f * smoothStep(-0.34f, -1.04f, yc)
        // Gentle upper-thoracic settling onto exam table while preserving true bony ribcage elevation
        val thoraxSettle = -0.14f * smoothStep(3.35f, 4.92f, yc)
        val zSpineSupine = (matY + 0.56f) + 0.14f * upperFill + perinealRollZ + thoraxSettle
        // When mattress compression is released (All Fours), anterior-only fullness (lower belly and
        // ribcage arch) and supine thoracic table-settling must not mirror symmetrically out the back.
        val postBackUnload = if (!supineContact) smoothStep(0.08f, -0.32f, z - zSpineSupine) else 0f
        val zSpine = zSpineSupine - thoraxSettle * 0.65f * postBackUnload

        val rxTorso = torsoRxAt(yc)

        // Realistic supine AP depth: soft lower abdomen settling into slender waist, rising cleanly into bony ribcage!
        val lowerBellyFull = 0.18f * exp(-((yc - 1.38f) / 0.86f).let { it * it }) * (1f - 0.88f * postBackUnload)
        val waistDepthDip = -0.045f * exp(-((yc - 2.48f) / 0.56f).let { it * it })
        val thoraxArchDepth = 0.175f * exp(-((yc - 3.68f) / 0.88f).let { it * it }) * (1f - 0.58f * postBackUnload)
        val upperChestTaper = -0.22f * smoothStep(4.08f, 4.98f, yc)
        val pelvicDepthTaper = 1f - 0.30f * smoothStep(-0.30f, -1.04f, yc)
        val rzTorso = ((0.62f + lowerBellyFull + waistDepthDip + thoraxArchDepth + upperChestTaper) * pelvicDepthTaper).coerceAtLeast(0.32f)

        // Rounded capsule-capped super-elliptic torso column.
        // v35.0 Smooth lower-pelvic basin rounding: keeps the entire anterior vulva/perineum/anus
        // footprint (z > -0.52 and inner oval) 100% unchanged, while curving the lower-posterior and
        // lateral underside smoothly upward off matPlane so dTorso's bottom cap never forms a flat
        // squared horizontal shelf at y = -1.04..-1.20 beneath the buttock cheeks.
        val capR = 0.16f
        val patchOvalR = sqrt(
            (ax / PATCH_RX).let { it * it } +
                ((y - PATCH_CENTER_Y) / PATCH_RY).let { it * it }
        )
        val outsidePatchRim = max(
            smoothStep(1.04f, 1.24f, patchOvalR),
            smoothStep(-0.74f, -0.94f, z)
        )
        val postBackFactor = smoothStep(-0.52f, -0.98f, z) * outsidePatchRim
        val postCapLift = smoothStep(-0.38f, -1.00f, y) * postBackFactor
        // Keep lateral posterior buttock-underside arch strictly posterior (z < -0.62) so it rounds
        // the buttock underside off the table without carving a 90-deg notch at the inner-thigh root.
        val latArchLift = 0.36f * smoothStep(0.42f, 1.02f, ax) * smoothStep(-0.62f, -0.92f, z) * outsidePatchRim
        // v51.0 Groin/pelvic-underside arch rounding: starts strictly behind the anterior sub-anal
        // skin (z < -0.48..-0.72) so the anterior perineum/anus underside stays solid down to y ~ -0.96
        // (eliminating vulva-patch ray misses & folded bottom rim) while still tucking the posterior
        // underside smoothly upward with zero overhanging lobes or horns.
        val bottomCapTuck = 0.19f * smoothStep(-0.46f, -0.70f, z) * (1f - 0.20f * smoothStep(0.45f, 0.90f, ax))
        val zSpineEff = zSpine + 0.24f * postCapLift
        val rzTorsoEff = (rzTorso * (1f - 0.52f * postCapLift)).coerceAtLeast(0.16f)
        val yTorsoMin = -1.04f + latArchLift + bottomCapTuck + 0.28f * postBackFactor
        val dRadTorso = sdEllipse2D(ax, z - zSpineEff, (rxTorso - capR).coerceAtLeast(0.14f), (rzTorsoEff - capR).coerceAtLeast(0.08f))
        val dyTorso = max(y - 4.98f, yTorsoMin - y)
        var dTorso = sqrt(max(dRadTorso, 0f).let { it * it } + max(dyTorso, 0f).let { it * it }) +
            min(max(dRadTorso, dyTorso), 0f) - capR

        // Asymmetric anterior supine soft-tissue contours (costal arch, soft hypogastrium, oblique/iliac flow, calibrated clavicles)
        if (y > 0.15f && y < 5.14f && ax < 1.65f) {
            val frontW = smoothStep(-0.08f, 0.34f, z - zSpine)
            if (frontW > 0.001f) {
                val navelDx = x / 0.075f
                val navelDy = (y - 2.02f) / 0.095f
                val navelR2 = navelDx * navelDx + navelDy * navelDy
                val navelDimple = 0.056f * exp(-navelR2 * 2.0f)
                val navelHood = -0.018f * exp(-((x / 0.105f).let { it * it } + ((y - 2.13f) / 0.056f).let { it * it }))
                val lineaAlba = 0.018f * exp(-((x / 0.085f).let { it * it })) * smoothBell(y, 1.35f, 3.05f, 0.26f)
                // Soft lower-abdominal (hypogastric) feminine fullness + subtle semilunar oblique border + smooth iliac flow
                val hypogastricSoft = -0.022f * exp(-((ax / 0.56f).let { it * it } + ((y - 1.32f) / 0.42f).let { it * it }))
                // The rectus widens toward the costal margin. Blend its edge
                // into the oblique plane without horizontal muscle divisions.
                val rectusEdge = 0.33f + 0.18f * smoothStep(1.30f, 2.94f, y)
                val rectusBand = smoothBell(y, 1.53f, 2.83f, 0.38f)
                val semilunarSoft = rectusBand * (
                    0.028f * exp(-((ax - rectusEdge) / 0.145f).let { it * it }) -
                    0.020f * exp(-((ax - 0.51f * rectusEdge) / 0.205f).let { it * it })
                )
                val iliacCrest = -0.044f * exp(-(((ax - 1.12f) / 0.38f).let { it * it } + ((y - 1.06f) / 0.48f).let { it * it }))
                // Anatomical costal arch (inverted-V lower rib border from xiphoid down to 10th rib) + subtle epigastric settling
                val costalY = 3.24f - 0.52f * smoothStep(0.08f, 0.96f, ax)
                val costalArch = -0.026f * exp(-((y - costalY) / 0.16f).let { it * it }) * smoothBell(ax, 0.14f, 1.04f, 0.18f)
                val epigastricDip = 0.022f * exp(-((x / 0.24f).let { it * it } + ((y - 2.94f) / 0.24f).let { it * it }))
                // Calibrated sternum midline, graceful S-curved feminine collarbones, infraclavicular hollow & subtle upper pectoral plane above breasts
                val sternalHollow = 0.022f * exp(-((x / 0.15f).let { it * it })) * smoothBell(y, 3.32f, 4.62f, 0.24f)
                val pecSweepY = 4.26f + 0.20f * smoothStep(0.22f, 1.16f, ax)
                val pecUpperPlane = -0.017f * exp(-((y - pecSweepY) / 0.165f).let { it * it }) * smoothBell(ax, 0.22f, 1.18f, 0.18f)
                val deltoPecGroove = 0.014f * exp(-(((ax - 1.16f) / 0.10f).let { it * it } + ((y - 4.48f) / 0.19f).let { it * it }))
                val sternalNotch = 0.038f * exp(-((x / 0.14f).let { it * it } + ((y - 4.82f) / 0.11f).let { it * it }))
                dTorso += (navelDimple + navelHood + lineaAlba + hypogastricSoft + semilunarSoft + iliacCrest +
                    costalArch + epigastricDip + sternalHollow + collarboneDistance(ax, y) + pecUpperPlane + deltoPecGroove + sternalNotch) * frontW
            }
            val backW = smoothStep(0.10f, 0.48f, zSpine - z)
            if (backW > 0.001f) {
                val spineGroove = 0.030f * exp(-((x / 0.15f).let { it * it })) * smoothStep(0.25f, 4.65f, y)
                dTorso += (spineGroove + upperBackRelief(ax, y)) * backW
            }
        }

        // ---------------------------------------------------------------------
        // 2. DUAL-HEMISPHERE GLUTEAL MASS (SEAMLESSLY FUSED WITH PELVIS & THIGHS)
        // ---------------------------------------------------------------------
        // Exact lower-bound skip: dGlute >= (|y + 0.46| - 0.56) * (0.52 / 0.56).
        // Whenever dGlute >= dTorso + 0.36, smin(dTorso, dGlute, 0.36) === dTorso bit-identically!
        var dPelvis = if ((abs(y + 0.46f) - 0.56f) * 0.9285f >= dTorso + 0.3601f) {
            dTorso
        } else {
            val dGlute = sdEllipsoid(
                px = ax - 0.78f,
                py = y - (-0.46f),
                pz = z - (-0.59f),
                rx = 0.86f,
                ry = 0.56f,
                rz = 0.52f
            )
            smin(dTorso, dGlute, 0.36f)
        }
        // Natural gluteal cleft cradling the lower anus (-0.86 baseline, -0.782 betaShortPerineum, -0.714 v64 perineal proportion)
        val extraPerinealY = if (betaPerinealProportion) V64_PERINEAL_EXTRA_SHIFT_Y else 0f
        val cleftShiftY = (if (betaShortPerineum) 0.078f else 0f) + extraPerinealY
        if (y < -0.42f + cleftShiftY) {
            val cleftMask = smoothStep(-0.42f + cleftShiftY, -0.88f + cleftShiftY, y) *
                (1f - smoothStep(0.16f, 0.42f, z + 0.42f))
            if (cleftMask > 1e-6f) {
                val cleftIndent = if (betaInferiorGlutealReconcile) {
                    // v63.0 Soften & broaden the sub-anal intergluteal cleft strictly below the anus (y < -0.84 + extraPerinealY)
                    // so the lower underside rounds smoothly into an arch instead of carving twin steep steps across 1.7 voxels.
                    val subAnalCleftT = smoothStep(-0.84f + extraPerinealY, -1.06f + extraPerinealY, y) * smoothStep(-0.78f, -0.44f, z)
                    val cleftSigma = 0.105f + 0.055f * subAnalCleftT
                    val cleftAmp = 0.095f * (1f - 0.56f * subAnalCleftT)
                    cleftAmp * exp(-((x / cleftSigma).let { it * it })) * cleftMask
                } else {
                    0.095f * exp(-((x / 0.105f).let { it * it })) * cleftMask
                }
                dPelvis += cleftIndent
            }
        }

        // v63.0 Smooth inferomedial gluteal-to-proximal-medial-thigh soft-tissue bridge filling the concave
        // hollow between the bottom of dGlute (y ~ -1.02) and dAdductorRoot (ax >= 0.64), strictly below the
        // anus and behind the anterior vulva/perineum (0 change on anterior vulva, labia, perineum, or anus!).
        if (betaInferiorGlutealReconcile && y in -1.44f..-0.76f && ax in 0.04f..1.18f && z in -0.96f..-0.14f) {
            val bridgeZone = smoothStep(-0.78f, -0.94f, y) *
                (1f - smoothStep(-1.14f, -1.42f, y)) *
                smoothStep(-0.16f, -0.36f, z) *
                (1f - smoothStep(-0.74f, -0.94f, z)) *
                smoothStep(0.04f, 0.20f, ax) *
                (1f - smoothStep(0.74f, 1.14f, ax))
            if (bridgeZone > 1e-4f) {
                val dInfGluteBridge = sdCapsule(
                    ax, y, z,
                    0.22f, -0.92f, -0.54f,
                    0.58f, -1.10f, -0.36f,
                    0.21f, 0.24f
                )
                val dPelvisBridged = smin(dPelvis, dInfGluteBridge, 0.24f)
                dPelvis += (dPelvisBridged - dPelvis) * bridgeZone
            }
        }

        // Beta 2: Soft natural infragluteal fold under each buttock cheek that fades smoothly toward
        // the outer thigh (posterior-inferior only; no squared shelf against the mattress)
        if (betaSoftButtockTable && y in -1.34f..-0.62f && ax in 0.16f..1.38f && z < -0.10f) {
            val foldAboveMat = if (!supineContact) 1f else smoothStep(mattressSurfaceZ(y) + 0.04f, mattressSurfaceZ(y) + 0.18f, z)
            val foldY = -0.96f + 0.11f * smoothStep(0.28f, 1.12f, ax)
            val foldBand = exp(-((y - foldY) / 0.105f).let { it * it })
            val foldLat = smoothBell(ax, 0.26f, 1.08f, 0.22f)
            val foldPost = 1f - smoothStep(-0.46f, -0.10f, z)
            dPelvis += 0.028f * foldBand * foldLat * foldPost * foldAboveMat
        }

        // ---------------------------------------------------------------------
        // 3 & 4. TWO-BONE SCULPTED LEGS + ANATOMICAL SCULPTED FEET
        // Exact lower-bound skip: above the hip no leg reaches higher than the top of the femur's sphere at the hip
        // pivot (HIP_PIVOT_Y + 0.72 = 0.98, with margin for its bulges: [LEG_SKIP_TOP_Y]), so for y > 0.68f,
        // dFullLimb >= y - LEG_SKIP_TOP_Y. Whenever y - LEG_SKIP_TOP_Y >= dPelvis + 0.4201f,
        // smin(dPelvis, dFullLimb, 0.42f) === dPelvis bit-identically! (The bound was once y - 0.671f; the thigh has
        // since grown past it, and skipping it from there left a 2 mm step round the front of each hip at y = 1.09,
        // whose seam vertices took normals pointing up her body: four dark dots on each hip.)
        // ---------------------------------------------------------------------
        var dBody = if (y > 0.68f && (y - LEG_SKIP_TOP_Y) >= dPelvis + 0.4201f) {
            dPelvis
        } else {
            val kx = KNEE_BIND_AX; val ky = KNEE_BIND_Y; val kz = KNEE_BIND_Z
            val dFemur = thighDistance(ax, y, z)

            // 3B. Smooth buttock-to-upper-hamstring saddle rounding each cheek organically into the upper posterior thigh
            val dGluteBridge = glutealBridgeDistance(ax, y, z)

            // 3B-ii. v51.0 Medial upper-thigh adductor/gracilis root
            val dAdductorRoot = sdCapsule(
                ax, y, z,
                0.64f, -1.00f, -0.44f,
                1.18f, -1.32f, 0.08f,
                0.27f, 0.25f
            )

            // 3D. Tibia + sleek bone-aligned gastrocnemius calf contour tapering smoothly to slender ankle
            val hTib = (((ax - kx) * TIB_DX + (y - ky) * TIB_DY + (z - kz) * TIB_DZ) / TIB_LEN2).coerceIn(0f, 1f)
            val tpx = ax - (kx + TIB_DX * hTib)
            val tpy = y - (ky + TIB_DY * hTib)
            val tpz = z - (kz + TIB_DZ * hTib)
            val tDist = sqrt(tpx * tpx + tpy * tpy + tpz * tpz)
            // The muscle sits in the upper half behind the bone, the inner head a little lower and fuller than the
            // outer one; below it the leg narrows early to the ankle and the shin stays nearly straight.
            val calfBelly = exp(-((hTib - 0.33f) / 0.20f).let { it * it })
            var rTib = 0.44f - 0.200f * smoothStep(0.18f, 0.86f, hTib) + 0.030f * calfBelly
            if (calfBelly > 0.001f && tDist > 1e-4f) {
                val postFactor = ((tpy * TIB_POST_Y + tpz * TIB_POST_Z) / tDist).coerceIn(-1f, 1f)
                val inner = smoothStep(0.35f, -0.35f, tpx / tDist)
                val head = exp(-((hTib - 0.30f - 0.07f * inner) / (0.17f + 0.02f * inner)).let { it * it })
                rTib += max(0f, postFactor) * (0.088f + 0.014f * inner) * head - max(0f, -postFactor) * 0.018f * calfBelly
            }
            val dTibia = tDist - rTib

            val dUpperLeg = smin(smin(dFemur, dGluteBridge, 0.36f), dAdductorRoot, 0.28f)
            var dLeg = smin(dUpperLeg, dTibia, 0.16f)

            // 3C. v67.0 Anatomically sculpted knee (exact lower-bound skip outside knee region)
            val patYRel = y - ky
            if ((abs(patYRel) - 0.275f) * 0.574f < dLeg + 0.1251f) {
                val patShieldTaper = 0.86f + 0.28f * smoothStep(-0.16f, 0.14f, patYRel)
                val dPatella = sdEllipsoid(
                    px = (ax - kx) / patShieldTaper,
                    py = patYRel,
                    pz = z - (kz + 0.338f),
                    rx = 0.255f,
                    ry = 0.275f,
                    rz = 0.158f
                )
                dLeg = smin(dLeg, dPatella, 0.125f)
            }
            if (max(PAT_TENDON_Y1 - y, y - (ky - 0.13f)) - 0.142f < dLeg + 0.1301f) {
                val dPatellarTendon = sdCapsule(
                    ax, y, z,
                    kx, ky - 0.13f, kz + 0.310f,
                    PAT_TENDON_X1, PAT_TENDON_Y1, PAT_TENDON_Z1,
                    0.142f, 0.124f
                )
                dLeg = smin(dLeg, dPatellarTendon, 0.130f)
            }

            if (y in (ky - 0.52f)..(ky + 0.56f) && z > kz - 0.20f) {
                val antMask = smoothStep(kz - 0.16f, kz + 0.14f, z)
                val paraMed = exp(-(((ax - (kx - 0.23f)) / 0.140f).let { it * it } + ((y - (ky - 0.09f)) / 0.185f).let { it * it }))
                val paraLat = exp(-(((ax - (kx + 0.24f)) / 0.145f).let { it * it } + ((y - (ky - 0.07f)) / 0.190f).let { it * it }))
                val supraRecess = exp(-(((ax - kx) / 0.22f).let { it * it } + ((y - (ky + 0.26f)) / 0.18f).let { it * it }))
                val vmoTeardrop = exp(-(((ax - (kx - 0.17f)) / 0.17f).let { it * it } + ((y - (ky + 0.34f)) / 0.21f).let { it * it }))
                val medCondyle = exp(-(((ax - (kx - 0.24f)) / 0.16f).let { it * it } + ((y - (ky + 0.04f)) / 0.16f).let { it * it }))
                dLeg += (0.025f * paraMed + 0.029f * paraLat + 0.015f * supraRecess -
                    0.027f * vmoTeardrop - 0.021f * medCondyle) * antMask
            }

            // 4. ANATOMICAL SCULPTED FEET (exact lower-bound skip: for y > -3.595, dFoot >= (y + 3.595) * 0.828 - 0.156)
            var dFullLimb = if (y > -3.595f && (y + 3.595f) * 0.828f - 0.156f >= dLeg + 0.1251f) {
                dLeg
            } else {
                val dMedialMalleolus = sdEllipsoid(
                    px = ax - 1.565f,
                    py = y - (-4.16f),
                    pz = z - (-0.855f),
                    rx = 0.118f,
                    ry = 0.134f,
                    rz = 0.118f
                )
                val dLateralMalleolus = sdEllipsoid(
                    px = ax - 1.795f,
                    py = y - (-4.26f),
                    pz = z - (-0.895f),
                    rx = 0.114f,
                    ry = 0.130f,
                    rz = 0.114f
                )
                val dAchilles = sdCapsule(
                    ax, y, z,
                    1.735f, -3.667f, -0.367f,
                    1.68f, -4.10f, -0.96f,
                    0.070f, 0.108f
                )
                val dHeel = sdEllipsoid(
                    px = ax - 1.68f,
                    py = y - (-4.06f),
                    pz = z - (-0.97f),
                    rx = 0.190f,
                    ry = 0.210f,
                    rz = 0.174f
                )
                val dInstep = sdCapsule(
                    ax, y, z,
                    1.68f, -4.22f, -0.89f,
                    1.81f, -4.88f, -0.972f,
                    0.194f, 0.178f
                )
                val dCenterMetatarsal = sdCapsule(
                    ax, y, z,
                    1.76f, -4.56f, -0.955f,
                    1.90f, -5.14f, -1.022f,
                    0.168f, 0.132f
                )
                val dMedialRay = sdCapsule(
                    ax, y, z,
                    1.71f, -4.64f, -0.985f,
                    1.70f, -5.22f, -1.032f,
                    0.156f, 0.126f
                )
                val dLateralRay = sdCapsule(
                    ax, y, z,
                    1.84f, -4.60f, -0.990f,
                    2.08f, -5.04f, -1.045f,
                    0.146f, 0.108f
                )
                val dMetatarsalPad = sdCapsule(
                    ax, y, z,
                    1.70f, -5.21f, -1.032f,
                    2.08f, -5.03f, -1.045f,
                    0.124f, 0.104f
                )
                val dArchCut = sdEllipsoid(
                    px = ax - 1.555f,
                    py = y - (-4.68f),
                    pz = z - (-1.20f),
                    rx = 0.195f,
                    ry = 0.36f,
                    rz = 0.122f
                )
                var dFoot = smin(dHeel, dInstep, 0.11f)
                dFoot = smin(dFoot, dAchilles, 0.11f)
                dFoot = smin(dFoot, dMedialMalleolus, 0.095f)
                dFoot = smin(dFoot, dLateralMalleolus, 0.095f)
                val dForefootRays = smin(smin(dMedialRay, dCenterMetatarsal, 0.14f), dLateralRay, 0.14f)
                dFoot = smin(dFoot, dForefootRays, 0.13f)
                dFoot = smin(dFoot, dMetatarsalPad, 0.115f)
                dFoot = smax(dFoot, -dArchCut, 0.060f)
                smin(dLeg, dFoot, 0.125f)
            }

            if (y in -4.32f..-3.65f && z < -0.58f) {
                val retroMed = exp(-(((ax - 1.535f) / 0.115f).let { it * it } + ((y + 3.96f) / 0.19f).let { it * it } + ((z + 0.84f) / 0.16f).let { it * it }))
                val retroLat = exp(-(((ax - 1.825f) / 0.115f).let { it * it } + ((y + 3.98f) / 0.19f).let { it * it } + ((z + 0.86f) / 0.16f).let { it * it }))
                dFullLimb += 0.019f * (retroMed + retroLat)
            }
            smin(dPelvis, dFullLimb, 0.42f)
        }

        // ---------------------------------------------------------------------
        // 5 & 6. SHOULDERS, ARMS, NECK + UNIFIED FUSION (WITH EXACT LOWER-BOUND SKIPS)
        // ---------------------------------------------------------------------
        val zShoulder = BlossomArmIkRig.SHOULDER_Z
        val zNeckBase = Z_NECK_BASE_CONST
        val zNeckTop = Z_NECK_TOP_CONST

        // Anatomical anterior axillary fold (exact capsule Y lower-bound skip)
        if (max(4.28f - y, y - 4.45f) - 0.19f < dBody + 0.2201f) {
            val dPecAxilla = sdCapsule(
                ax, y, z,
                0.84f, 4.28f, zShoulder + 0.20f,
                1.34f, 4.45f, zShoulder + 0.05f,
                0.19f, 0.18f
            )
            dBody = smin(dBody, dPecAxilla, 0.22f)
        }

        // Shoulder & arm chain (exact lower-bound skip for legs/feet/pelvis: for y < -0.27, dShoulderArm >= (-0.265 - y)*0.473 - 0.153)
        // Smooth C1 fillet across the true axillary vault (y = 3.38..4.26) eliminates the pinched V-crease at the armpit apex
        // while staying at 0.002f below y = 3.38 so mid-ribcage/forearm separation remains completely clean.
        val kArmTorso = 0.002f + 0.23f * smoothStep(3.38f, 4.26f, y)
        if (!(y < -0.27f && (-0.265f - y) * 0.473f - 0.153f >= dBody + kArmTorso + 0.0001f)) {
            val dArmChain = armDistance(ax, y, z, zShoulder)
            val dShoulderArm = if (4.21f - y >= min(dBody + kArmTorso, dArmChain) + 0.2401f) {
                dArmChain
            } else {
                val dTrapezius = trapeziusDistance(ax, y, z, zNeckBase, zShoulder)
                smin(dTrapezius, dArmChain, 0.24f)
            }
            dBody = smin(dBody, dShoulderArm, kArmTorso)
        }

        // Classical-length graceful feminine cervical neck (exact lower-bound skip below chest: for y < 4.74, dNeck >= 4.485 - y)
        if (!(y < 4.74f && 4.485f - y >= dBody + 0.1701f)) {
            val neckTClamp = ((y - 4.84f) / 0.94f).coerceIn(0f, 1f)
            val neckWaist = -0.022f * sin(neckTClamp * PI.toFloat())
            val neckLordosisZ = 0.018f * sin(neckTClamp * PI.toFloat())
            var dNeck = sdCapsule(
                ax, y, z - neckLordosisZ,
                0f, 4.84f, zNeckBase,
                0f, 5.78f, zNeckTop,
                0.355f, 0.335f
            ) - neckWaist
            if (y in 4.74f..5.72f && ax < 0.95f) {
                val neckZRef = zNeckBase + (zNeckTop - zNeckBase) * neckTClamp
                val antThroatMask = smoothStep(-0.08f, 0.20f, z - neckZRef)
                if (ax < 0.56f) {
                    val scmTargetX = 0.095f + 0.225f * neckTClamp
                    val scmRidge = -0.024f * exp(-((ax - scmTargetX) / 0.084f).let { it * it }) *
                        smoothBell(y, 4.86f, 5.58f, 0.12f) * antThroatMask
                    val jugularHollow = 0.020f * exp(-((ax / 0.14f).let { it * it } + ((y - 4.88f) / 0.11f).let { it * it })) *
                        smoothStep(0.06f, 0.28f, z - neckZRef)
                    val base = smoothBell(y, 4.85f, 5.09f, 0.12f) * antThroatMask
                    val insertion = exp(-((ax - (scmTargetX + 0.085f)) / 0.138f).let { it * it })
                    val throat = exp(-(ax / 0.105f).let { it * it }) * smoothStep(4.90f, 5.08f, y)
                    dNeck += scmRidge + jugularHollow - base * (0.038f * insertion + 0.012f * throat)
                }
                val supraClav = 0.015f * exp(-(((ax - 0.62f) / 0.22f).let { it * it } + ((y - 4.92f) / 0.11f).let { it * it })) *
                    smoothStep(-0.04f, 0.24f, z - zNeckBase)
                dNeck += supraClav
            }
            dBody = smin(dBody, dNeck, 0.17f)
        }

        return if (supineContact) applySupineContact(dBody, ax, y, z, betaSoftButtockTable) else dBody
    }

    // The reclining spine defines the bind frame. Only this contact operation clips its surface.
    private fun applySupineContact(
        dBody: Float, ax: Float, y: Float, z: Float, betaSoftButtockTable: Boolean
    ): Float {
        val matPlane = (mattressSurfaceZ(y) + 0.005f) - z
        val matBlendK = if (betaSoftButtockTable && y in -1.42f..0.24f && ax < 1.72f) {
            val buttockTableZone = smoothBell(y, -1.06f, -0.08f, 0.34f) * (1f - smoothStep(1.22f, 1.72f, ax))
            0.12f + 0.18f * buttockTableZone
        } else {
            0.12f
        }
        return smax(dBody, matPlane, matBlendK)
    }

    internal data class BodySdfBreakdown(
        val dTorso: Float,
        val yTorsoMin: Float,
        val dyTorso: Float,
        val dRadTorso: Float,
        val outsidePatchRim: Float,
        val postBackFactor: Float,
        val dGlute: Float,
        val dGluteBridge: Float,
        val dFemur: Float,
        val dPelvis: Float,
        val dBodyPreMat: Float,
        val matPlane: Float,
        val matBlendK: Float,
        val dBodyFinal: Float
    )

    /**
     * Read-only diagnostic mirror of [evaluateBodySdf] in the pelvic/buttock/upper-thigh region
     * returning each individual SDF term so unit tests can back-project visible silhouette edges
     * directly to the exact owning geometric surface.
     */
    internal fun evaluateBodySdfBreakdown(
        x: Float,
        y: Float,
        z: Float,
        betaShortPerineum: Boolean = false,
        betaSoftButtockTable: Boolean = false
    ): BodySdfBreakdown {
        val ax = abs(x)
        val yc = y.coerceIn(-1.04f, 4.98f)
        val rxTorso = torsoRxAt(yc)
        val matY = mattressSurfaceZ(yc)
        val upperFill = smoothStep(0.62f, 3.20f, yc)
        val perinealRollZ = -0.34f * smoothStep(-0.34f, -1.04f, yc)
        val thoraxSettle = -0.14f * smoothStep(3.35f, 4.92f, yc)
        val zSpine = (matY + 0.56f) + 0.14f * upperFill + perinealRollZ + thoraxSettle
        val lowerBellyFull = 0.18f * exp(-((yc - 1.38f) / 0.86f).let { it * it })
        val waistDepthDip = -0.045f * exp(-((yc - 2.48f) / 0.56f).let { it * it })
        val thoraxArchDepth = 0.175f * exp(-((yc - 3.68f) / 0.88f).let { it * it })
        val upperChestTaper = -0.22f * smoothStep(4.08f, 4.98f, yc)
        val pelvicDepthTaper = 1f - 0.30f * smoothStep(-0.30f, -1.04f, yc)
        val rzTorso = ((0.62f + lowerBellyFull + waistDepthDip + thoraxArchDepth + upperChestTaper) * pelvicDepthTaper).coerceAtLeast(0.32f)

        val capR = 0.16f
        val patchOvalR = sqrt(
            (ax / PATCH_RX).let { it * it } +
                ((y - PATCH_CENTER_Y) / PATCH_RY).let { it * it }
        )
        val outsidePatchRim = max(
            smoothStep(1.04f, 1.24f, patchOvalR),
            smoothStep(-0.74f, -0.94f, z)
        )
        val postBackFactor = smoothStep(-0.52f, -0.98f, z) * outsidePatchRim
        val postCapLift = smoothStep(-0.38f, -1.00f, y) * postBackFactor
        val latArchLift = 0.36f * smoothStep(0.42f, 1.02f, ax) * smoothStep(-0.62f, -0.92f, z) * outsidePatchRim
        val bottomCapTuck = 0.19f * smoothStep(-0.46f, -0.70f, z) * (1f - 0.20f * smoothStep(0.45f, 0.90f, ax))
        val zSpineEff = zSpine + 0.24f * postCapLift
        val rzTorsoEff = (rzTorso * (1f - 0.52f * postCapLift)).coerceAtLeast(0.16f)
        val yTorsoMin = -1.04f + latArchLift + bottomCapTuck + 0.28f * postBackFactor
        val dRadTorso = sdEllipse2D(ax, z - zSpineEff, (rxTorso - capR).coerceAtLeast(0.14f), (rzTorsoEff - capR).coerceAtLeast(0.08f))
        val dyTorso = max(y - 4.98f, yTorsoMin - y)
        val dTorso = sqrt(max(dRadTorso, 0f).let { it * it } + max(dyTorso, 0f).let { it * it }) +
            min(max(dRadTorso, dyTorso), 0f) - capR

        val dGlute = sdEllipsoid(
            px = ax - 0.78f,
            py = y - (-0.46f),
            pz = z - (-0.59f),
            rx = 0.86f,
            ry = 0.56f,
            rz = 0.52f
        )
        val cleftShiftY = if (betaShortPerineum) 0.078f else 0f
        val cleftMask = smoothStep(-0.42f + cleftShiftY, -0.88f + cleftShiftY, y) *
            (1f - smoothStep(0.16f, 0.42f, z + 0.42f))
        val cleftIndent = 0.095f * exp(-((x / 0.105f).let { it * it })) * cleftMask
        var dPelvis = smin(dTorso, dGlute, 0.36f) + cleftIndent
        if (betaSoftButtockTable && y in -1.34f..-0.62f && ax in 0.16f..1.38f && z < -0.10f) {
            val foldAboveMat = smoothStep(mattressSurfaceZ(y) + 0.04f, mattressSurfaceZ(y) + 0.18f, z)
            val foldY = -0.96f + 0.11f * smoothStep(0.28f, 1.12f, ax)
            val foldBand = exp(-((y - foldY) / 0.105f).let { it * it })
            val foldLat = smoothBell(ax, 0.26f, 1.08f, 0.22f)
            val foldPost = 1f - smoothStep(-0.46f, -0.10f, z)
            dPelvis += 0.028f * foldBand * foldLat * foldPost * foldAboveMat
        }

        val dFemur = thighDistance(ax, y, z)
        val dGluteBridge = glutealBridgeDistance(ax, y, z)
        val dAdductorRoot = sdCapsule(ax, y, z, 0.64f, -1.00f, -0.44f, 1.18f, -1.32f, 0.08f, 0.27f, 0.25f)
        val dBodyPreMat = smin(dPelvis, smin(smin(dFemur, dGluteBridge, 0.36f), dAdductorRoot, 0.28f), 0.42f)
        val matPlane = (mattressSurfaceZ(y) + 0.005f) - z
        val matBlendK = if (betaSoftButtockTable && y in -1.42f..0.24f && ax < 1.72f) {
            val buttockTableZone = smoothBell(y, -1.06f, -0.08f, 0.34f) * (1f - smoothStep(1.22f, 1.72f, ax))
            0.12f + 0.18f * buttockTableZone
        } else 0.12f
        val dBodyFinal = evaluateBodySdf(x, y, z, betaShortPerineum, betaSoftButtockTable)
        return BodySdfBreakdown(
            dTorso = dTorso,
            yTorsoMin = yTorsoMin,
            dyTorso = dyTorso,
            dRadTorso = dRadTorso,
            outsidePatchRim = outsidePatchRim,
            postBackFactor = postBackFactor,
            dGlute = dGlute,
            dGluteBridge = dGluteBridge,
            dFemur = dFemur,
            dPelvis = dPelvis,
            dBodyPreMat = dBodyPreMat,
            matPlane = matPlane,
            matBlendK = matBlendK,
            dBodyFinal = dBodyFinal
        )
    }

    /**
     * Exact half-width of Blossom's continuous torso/ribcage cross-section at vertical coordinate [y].
     */
    fun torsoRxAt(y: Float): Float {
        val yc = y.coerceIn(-1.04f, 4.98f)
        val hipFlare = 0.405f * exp(-((yc - 0.18f) / 1.08f).let { it * it })
        val iliacFull = 0.125f * exp(-((yc - 0.96f) / 0.62f).let { it * it })
        val waistPinch = -0.275f * exp(-((yc - 2.44f) / 0.66f).let { it * it })
        val lowerRibTaper = -0.130f * smoothStep(2.50f, 3.20f, yc) * (1f - smoothStep(3.65f, 4.18f, yc))
        val ribCage = 0.065f * exp(-((yc - 4.02f) / 0.62f).let { it * it })
        val shoulderSpan = 0.05f * exp(-((yc - 4.46f) / 0.44f).let { it * it })
        val shoulderTopTaper = 1f - 0.70f * smoothStep(4.54f, 4.98f, yc)
        val pelvicBaseTaper = 1f - 0.44f * smoothStep(-0.22f, -1.04f, yc)
        return ((1.36f + hipFlare + iliacFull + waistPinch + lowerRibTaper + ribCage + shoulderSpan) *
            pelvicBaseTaper * shoulderTopTaper).coerceAtLeast(0.36f)
    }

    /**
     * Evaluates ONLY Blossom's ribcage/torso + anterior axillary fold SDF (strictly excluding arms),
     * ensuring breast patch projection stays smoothly anchored to the chest wall and NEVER snaps
     * across the open armpit gap onto the inner upper arm!
     */
    fun evaluateTorsoChestSdf(x: Float, y: Float, z: Float): Float {
        val ax = abs(x)
        val yc = y.coerceIn(-1.04f, 4.98f)
        val matY = mattressSurfaceZ(yc)
        val upperFill = smoothStep(0.62f, 3.20f, yc)
        val perinealRollZ = -0.34f * smoothStep(-0.34f, -1.04f, yc)
        val thoraxSettle = -0.14f * smoothStep(3.35f, 4.92f, yc)
        val zSpine = (matY + 0.56f) + 0.14f * upperFill + perinealRollZ + thoraxSettle

        val rxTorso = torsoRxAt(yc)
        val lowerBellyFull = 0.18f * exp(-((yc - 1.38f) / 0.86f).let { it * it })
        val waistDepthDip = -0.045f * exp(-((yc - 2.48f) / 0.56f).let { it * it })
        val thoraxArchDepth = 0.175f * exp(-((yc - 3.68f) / 0.88f).let { it * it })
        val upperChestTaper = -0.22f * smoothStep(4.08f, 4.98f, yc)
        val pelvicDepthTaper = 1f - 0.30f * smoothStep(-0.30f, -1.04f, yc)
        val rzTorso = ((0.62f + lowerBellyFull + waistDepthDip + thoraxArchDepth + upperChestTaper) * pelvicDepthTaper).coerceAtLeast(0.32f)

        val capR = 0.16f
        val dRadTorso = sdEllipse2D(ax, z - zSpine, (rxTorso - capR).coerceAtLeast(0.14f), (rzTorso - capR).coerceAtLeast(0.14f))
        val dyTorso = max(y - 4.98f, -1.04f - y)
        var dTorso = sqrt(max(dRadTorso, 0f).let { it * it } + max(dyTorso, 0f).let { it * it }) +
            min(max(dRadTorso, dyTorso), 0f) - capR

        if (y > 0.15f && y < 5.14f && ax < 1.65f) {
            val frontW = smoothStep(-0.08f, 0.34f, z - zSpine)
            if (frontW > 0.001f) {
                val costalY = 3.24f - 0.52f * smoothStep(0.08f, 0.96f, ax)
                val costalArch = -0.026f * exp(-((y - costalY) / 0.16f).let { it * it }) * smoothBell(ax, 0.14f, 1.04f, 0.18f)
                val epigastricDip = 0.022f * exp(-((x / 0.24f).let { it * it } + ((y - 2.94f) / 0.24f).let { it * it }))
                val sternalHollow = 0.022f * exp(-((x / 0.15f).let { it * it })) * smoothBell(y, 3.32f, 4.62f, 0.24f)
                val pecSweepY = 4.26f + 0.20f * smoothStep(0.22f, 1.16f, ax)
                val pecUpperPlane = -0.017f * exp(-((y - pecSweepY) / 0.165f).let { it * it }) * smoothBell(ax, 0.22f, 1.18f, 0.18f)
                val deltoPecGroove = 0.014f * exp(-(((ax - 1.16f) / 0.10f).let { it * it } + ((y - 4.48f) / 0.19f).let { it * it }))
                val sternalNotch = 0.038f * exp(-((x / 0.14f).let { it * it } + ((y - 4.82f) / 0.11f).let { it * it }))
                dTorso += (costalArch + epigastricDip + sternalHollow + collarboneDistance(ax, y) + pecUpperPlane + deltoPecGroove + sternalNotch) * frontW
            }
        }

        val zShoulder = BlossomArmIkRig.SHOULDER_Z
        val dPecAxilla = sdCapsule(
            ax, y, z,
            0.84f, 4.28f, zShoulder + 0.20f,
            1.34f, 4.45f, zShoulder + 0.05f,
            0.19f, 0.18f
        )
        var dChest = smin(dTorso, dPecAxilla, 0.18f)
        val matPlane = (mattressSurfaceZ(y) + 0.005f) - z
        dChest = smax(dChest, matPlane, 0.12f)
        return dChest
    }

    /**
     * Evaluates a smooth, C1-continuous `[0, 1]` arm-skinning ownership weight comparing Blossom's
     * exact arm-chain SDF (`deltoid + upperArm + forearm + palm`) against her torso/ribcage/trapezius SDF.
     *
     * Eliminates hard geometric cutoffs across the medial-posterior upper arm so ZERO upper-arm
     * vertices are left pinned to the exam table when lifting the arms, while keeping the torso,
     * breasts, neck, and legs 100% anchored.
     */
    /**
     * Identifies strictly vertices belonging to Blossom's resting distal forearm, wrist, or
     * palm core below `y <= 0.44f` (anatomically located at `ax >= 2.10, z <= -0.77, y >= -0.34`),
     * sitting cleanly across the ~0.35-unit air gap from the outer upper thigh/hip/glute
     * (`ax <= 1.72` whenever `z < -0.66`). Shared identically by [buildLegSkinCache],
     * [evaluateArmVsTorsoWeight], and [BlossomArmIkRig.buildArmSkinCache] so arm and leg
     * ownership stay 100% disjoint with ZERO clipping of outer upper-thigh skin.
     */
    internal fun isRestingHandOrDistalForearm(ax: Float, y: Float, z: Float): Boolean =
        y in -0.50f..0.44f && ax > 2.04f && z < -0.66f

    // Keep the collarbone wider than a voxel. The medial head rises out of the
    // sternal notch, dips and then turns up again towards the acromion.
    private fun collarboneDistance(ax: Float, y: Float): Float {
        if (y < 4.05f || ax > 1.46f) return 0f
        val sweep = smoothStep(0.17f, 0.83f, ax)
        val height = 4.755f - 0.092f * sweep + 0.062f * smoothStep(0.81f, 1.24f, ax)
        val dy = y - height
        val span = smoothBell(ax, 0.16f, 1.25f, 0.16f)
        val ridge = -0.047f * exp(-(dy / 0.108f).let { it * it })
        val hollow = 0.026f * exp(-((dy - 0.17f) / 0.135f).let { it * it })
        val lowerPlane = 0.013f * exp(-((dy + 0.18f) / 0.148f).let { it * it })
        return span * (ridge + (hollow + lowerPlane) * smoothStep(0.15f, 0.44f, ax))
    }

    /**
     * Shoulder blades, the long muscles beside the spine and the hollow between them (negative = outward).
     * The blades fade out at the waist; the spinal muscles run on down the small of the back and end above the
     * pelvis: nothing below y = 1.50 changes.
     */
    private fun upperBackRelief(ax: Float, y: Float): Float {
        if (y < 1.50f || y > 4.95f || ax > 1.30f) return 0f
        fun g(v: Float) = exp(-v * v)
        // The blade's inner border runs slightly outward on its way down to the lower tip.
        val border = 0.36f + 0.17f * smoothStep(4.45f, 3.35f, y)
        val blade = smoothStep(border - 0.14f, border + 0.22f, ax) * (1f - smoothStep(0.78f, 1.14f, ax)) *
            smoothStep(3.22f, 3.62f, y) * (1f - smoothStep(4.20f, 4.66f, y))
        val borderHollow = g((ax - (border - 0.08f)) / 0.13f) * smoothBell(y, 3.55f, 4.30f, 0.26f)
        val belowBlade = g((ax - 0.62f) / 0.26f) * g((y - 3.12f) / 0.22f)
        val column = g((ax - 0.25f) / 0.17f) * smoothBell(y, 2.15f, 3.40f, 0.60f)
        val relief = -0.036f * blade + 0.009f * borderHollow + 0.008f * belowBlade - 0.013f * column
        return relief * smoothStep(1.50f, 2.20f, y) * (1f - smoothStep(4.70f, 4.95f, y))
    }

    private fun trapeziusDistance(ax: Float, y: Float, z: Float, neckZ: Float, shoulderZ: Float): Float {
        // Shallow concave slope between the base of the neck and the shoulder cap.
        // Leave the stitched ring at y=5.27 and its normal samples untouched.
        val drop = if (y > 4.60f && y < 5.21f) {
            0.058f * smoothBell(ax, 0.58f, 1.07f, 0.25f) * smoothBell(y, 4.75f, 5.06f, 0.15f)
        } else 0f
        return sdCapsule(
            ax, y + drop, z,
            0.30f, 5.10f, neckZ - 0.10f,
            1.28f, 4.54f, shoulderZ - 0.05f,
            0.25f, 0.27f
        )
    }

    // The arm rig derives skinning weights from the same surface as the mesher.
    private fun armDistance(ax: Float, y: Float, z: Float, zShoulder: Float): Float {
        val zElbow = BlossomArmIkRig.ELBOW_Z
        val zWrist = BlossomArmIkRig.WRIST_Z
        val zPalm = BlossomArmIkRig.PALM_TIP_Z
        // Deltoid cap at the shoulder joint.
        val dDeltoid = sdEllipsoid(
            px = ax - 1.29f,
            py = y - 4.50f,
            pz = z - zShoulder,
            rx = 0.26f,
            ry = 0.36f,
            rz = 0.30f
        )
        // Upper arm and forearm axes follow the skeleton in its resting pose.
        val uax0 = BlossomArmIkRig.SHOULDER_AX
        val uay0 = BlossomArmIkRig.SHOULDER_Y
        val uaz0 = zShoulder
        val uax1 = BlossomArmIkRig.ELBOW_AX
        val uay1 = BlossomArmIkRig.ELBOW_Y
        val hUpperArm = (((ax - uax0) * ARM_UA_DX + (y - uay0) * ARM_UA_DY + (z - uaz0) * ARM_UA_DZ) / ARM_UA_LEN2).coerceIn(0f, 1f)
        val uapx = ax - (uax0 + ARM_UA_DX * hUpperArm)
        val uapy = y - (uay0 + ARM_UA_DY * hUpperArm)
        val uapz = z - (uaz0 + ARM_UA_DZ * hUpperArm)
        val uaDist = sqrt(uapx * uapx + uapy * uapy + uapz * uapz)
        val bicepFullness = exp(-((hUpperArm - 0.44f) / 0.27f).let { it * it })
        val rUpperArm = 0.328f - 0.036f * smoothStep(0.32f, 1.0f, hUpperArm) + 0.022f * bicepFullness
        val upperPlane = if (hUpperArm > 0f && hUpperArm < 1f) {
            val deltoid = smoothBell(hUpperArm, 0.17f, 0.26f, 0.09f)
            val belly = smoothBell(hUpperArm, 0.32f, 0.69f, 0.18f)
            val lateral = (uapx / rUpperArm).coerceIn(-1f, 1f)
            val front = (uapz / rUpperArm).coerceIn(-1f, 1f)
            // The deltoid ends in a shallow dip on the outside. Below it the biceps sits low on the
            // front and the triceps higher on the back, so the arm is not the same all the way round.
            val insertion = exp(-((hUpperArm - 0.40f) / 0.085f).let { it * it }) * lateral.coerceAtLeast(0f)
            val biceps = exp(-((hUpperArm - 0.58f) / 0.150f).let { it * it }) * front.coerceAtLeast(0f)
            val triceps = exp(-((hUpperArm - 0.45f) / 0.170f).let { it * it }) * (-front).coerceAtLeast(0f)
            0.032f * deltoid * lateral + 0.024f * deltoid * front - 0.012f * belly - 0.015f * insertion +
                0.034f * biceps * front.coerceAtLeast(0f) + 0.030f * triceps * (-front).coerceAtLeast(0f)
        } else 0f
        val dUpperArm = uaDist - rUpperArm - upperPlane

        // Progressively flatten the forearm towards the wrist.
        val hForearm = (((ax - uax1) * ARM_FA_DX + (y - uay1) * ARM_FA_DY + (z - zElbow) * ARM_FA_DZ) / ARM_FA_LEN2).coerceIn(0f, 1f)
        val fapx = ax - (uax1 + ARM_FA_DX * hForearm)
        val fapy = y - (uay1 + ARM_FA_DY * hForearm)
        val fapz = z - (zElbow + ARM_FA_DZ * hForearm)
        val faDist = sqrt(fapx * fapx + fapy * fapy + fapz * fapz)
        val forearmBelly = exp(-((hForearm - 0.21f) / 0.26f).let { it * it })
        val rForearmBase = 0.292f - 0.064f * smoothStep(0.12f, 0.98f, hForearm) + 0.034f * forearmBelly
        val distalOvalW = smoothStep(0.38f, 1.0f, hForearm)
        val rForearm = if (distalOvalW > 0.001f && faDist > 1e-4f) {
            val zComp = abs(fapz / faDist)
            rForearmBase * (1f - 0.32f * distalOvalW * zComp * zComp)
        } else {
            rForearmBase
        }
        val forearmPlane = if (hForearm > 0f && hForearm < 0.50f) {
            val radial = ((fapx + 0.38f * fapz) / rForearmBase).coerceIn(-1f, 1f)
            0.017f * radial * smoothBell(hForearm, 0.19f, 0.34f, 0.18f)
        } else 0f
        val dForearm = faDist - rForearm - forearmPlane

        // The separate palm mesh wraps around this carpal core.
        val dWristBridge = sdEllipsoid(
            px = ax - 2.365f,
            py = y - 0.26f,
            pz = z - (zWrist * 0.5f + zPalm * 0.5f),
            rx = 0.190f,
            ry = 0.195f,
            rz = 0.130f
        )
        val dPalmCore = sdEllipsoid(
            px = ax - 2.415f,
            py = y - (-0.02f),
            pz = z - zPalm,
            rx = 0.185f,
            ry = 0.245f,
            rz = 0.116f
        )
        val dPalm = smin(dPalmCore, dWristBridge, 0.085f)
        var dArmChain = smin(
            smin(dDeltoid, dUpperArm, 0.24f),
            smin(dForearm, dPalm, 0.090f),
            0.12f
        )
        val dy = y - uay1
        val bendSpan = 0.56f
        if (abs(dy) < bendSpan && abs(ax - uax1) < 0.75f && abs(z - zElbow) < 0.68f) {
            val t = (dy + bendSpan) / (2f * bendSpan)
            val upperRun = bendSpan * t * t
            val lowerRun = dy - upperRun
            val dx = ax - uax1 - upperRun * ARM_UA_SLOPE_X - lowerRun * ARM_FA_SLOPE_X
            val dz = z - zElbow - upperRun * ARM_UA_SLOPE_Z - lowerRun * ARM_FA_SLOPE_Z
            val slope = t * ARM_UA_SLOPE_X + (1f - t) * ARM_FA_SLOPE_X
            val radial = sqrt(dx * dx / (1f + slope * slope) + dz * dz)
            val side = (abs(dx) / 0.30f).coerceAtMost(1f)
            val epicondyle = exp(-((dy + 0.18f * dx) / 0.165f).let { it * it }) * side * side
            val crease = exp(-((dy + 0.32f * dx) / 0.20f).let { it * it }) *
                smoothStep(0.08f, 0.28f, dz)
            val elbow = radial - 0.293f - 0.016f * epicondyle + 0.005f * crease
            dArmChain += (elbow - dArmChain) * (1f - smoothStep(0.07f, bendSpan, abs(dy)))
        }
        if ((abs(y - 2.26f) - 0.180f) * 0.805f < dArmChain + 0.1401f) {
            val dOlecranon = sdEllipsoid(
                px = ax - 2.28f,
                py = y - 2.26f,
                pz = z - (zElbow - 0.15f),
                rx = 0.155f,
                ry = 0.180f,
                rz = 0.145f
            )
            dArmChain = smin(dArmChain, dOlecranon, 0.14f)
        }
        return dArmChain
    }

    fun evaluateArmVsTorsoWeight(x: Float, y: Float, z: Float): Float {
        val ax = abs(x)
        if (ax < 0.96f || y < -0.85f || y > 5.04f) return 0f
        // Strictly disjoint from LegSkinCache via the shared resting-hand corridor
        if (y <= 0.44f && !isRestingHandOrDistalForearm(ax, y, z)) return 0f

        // Exact Torso + Anterior Axillary Fold + Trapezius SDF (matching evaluateBodySdf)
        val yc = y.coerceIn(-1.04f, 4.98f)
        val matY = mattressSurfaceZ(yc)
        val upperFill = smoothStep(0.62f, 3.20f, yc)
        val perinealRollZ = -0.34f * smoothStep(-0.34f, -1.04f, yc)
        val thoraxSettle = -0.14f * smoothStep(3.35f, 4.92f, yc)
        val zSpine = (matY + 0.56f) + 0.14f * upperFill + perinealRollZ + thoraxSettle

        val rxTorso = torsoRxAt(yc)

        val lowerBellyFull = 0.18f * exp(-((yc - 1.38f) / 0.86f).let { it * it })
        val waistDepthDip = -0.045f * exp(-((yc - 2.48f) / 0.56f).let { it * it })
        val thoraxArchDepth = 0.175f * exp(-((yc - 3.68f) / 0.88f).let { it * it })
        val upperChestTaper = -0.22f * smoothStep(4.08f, 4.98f, yc)
        val pelvicDepthTaper = 1f - 0.30f * smoothStep(-0.30f, -1.04f, yc)
        val rzTorso = ((0.62f + lowerBellyFull + waistDepthDip + thoraxArchDepth + upperChestTaper) * pelvicDepthTaper).coerceAtLeast(0.32f)

        val capR = 0.16f
        val dRadTorso = sdEllipse2D(ax, z - zSpine, (rxTorso - capR).coerceAtLeast(0.14f), (rzTorso - capR).coerceAtLeast(0.14f))
        val dyTorso = max(y - 4.98f, -1.04f - y)
        val dTorso = sqrt(max(dRadTorso, 0f).let { it * it } + max(dyTorso, 0f).let { it * it }) +
            min(max(dRadTorso, dyTorso), 0f) - capR

        val zShoulder = BlossomArmIkRig.SHOULDER_Z
        val zNeckBase = mattressSurfaceZ(4.86f) + 0.58f

        val dTrapezius = trapeziusDistance(ax, y, z, zNeckBase, zShoulder)
        val dPecAxilla = sdCapsule(
            ax, y, z,
            0.84f, 4.28f, zShoulder + 0.20f,
            1.34f, 4.45f, zShoulder + 0.05f,
            0.19f, 0.18f
        )
        val dArmChain = armDistance(ax, y, z, zShoulder)

        val dTorsoAnchor = min(min(dTorso, dTrapezius), dPecAxilla)
        // Smooth SDF ownership transition across true axilla/shoulder crease (wide 0.34f blend at shoulder/axilla,
        // tightening smoothly to 0.12f below y=2.60 where forearm & wrist sit across open air from the hip,
        // preventing tiny residual torso-tether drag on the medial wrist collar during cross-body reaches!)
        val sdfBand = 0.12f + 0.22f * smoothStep(2.60f, 3.55f, y)
        val sdfWeight = smoothStep(+sdfBand, -sdfBand, dArmChain - dTorsoAnchor)
        val trapGuard = 1f - smoothStep(4.62f, 5.00f, y) * (1f - smoothStep(1.26f, 1.56f, ax))
        val farFade = 1f - smoothStep(0.30f, 0.60f, dArmChain)
        return (sdfWeight * trapGuard * farFade).coerceIn(0f, 1f)
    }

    /**
     * Exact central-difference gradient normal on the SDF surface.
     */
    fun evaluateBodyNormal(
        x: Float,
        y: Float,
        z: Float,
        eps: Float = 0.014f,
        betaShortPerineum: Boolean = false,
        betaSoftButtockTable: Boolean = false,
        betaInferiorGlutealReconcile: Boolean = false,
        betaPerinealProportion: Boolean = false,
        supineContact: Boolean = true
    ): FloatArray {
        val dx = evaluateBodySdf(x + eps, y, z, betaShortPerineum, betaSoftButtockTable, betaInferiorGlutealReconcile, betaPerinealProportion, supineContact) -
            evaluateBodySdf(x - eps, y, z, betaShortPerineum, betaSoftButtockTable, betaInferiorGlutealReconcile, betaPerinealProportion, supineContact)
        val dy = evaluateBodySdf(x, y + eps, z, betaShortPerineum, betaSoftButtockTable, betaInferiorGlutealReconcile, betaPerinealProportion, supineContact) -
            evaluateBodySdf(x, y - eps, z, betaShortPerineum, betaSoftButtockTable, betaInferiorGlutealReconcile, betaPerinealProportion, supineContact)
        val dz = evaluateBodySdf(x, y, z + eps, betaShortPerineum, betaSoftButtockTable, betaInferiorGlutealReconcile, betaPerinealProportion, supineContact) -
            evaluateBodySdf(x, y, z - eps, betaShortPerineum, betaSoftButtockTable, betaInferiorGlutealReconcile, betaPerinealProportion, supineContact)
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        return if (len > 1e-6f) {
            floatArrayOf(dx / len, dy / len, dz / len)
        } else {
            floatArrayOf(0f, 0f, 1f)
        }
    }

    /**
     * Contact AO where the dorsal torso, buttocks and feet rest on the dark exam mattress in the
     * On Back rest shape. One factor of [evaluateBodyMaterial]; [BlossomMattressContact] lifts it
     * again in poses where nothing rests on that skin.
     */
    fun mattressContactAo(x: Float, y: Float, z: Float, nz: Float, betaSoftButtockTable: Boolean): Float {
        val ax = abs(x)
        val buttockTableZone = if (betaSoftButtockTable && y in -1.42f..0.24f && ax < 1.72f) {
            smoothBell(y, -1.06f, -0.08f, 0.34f) * (1f - smoothStep(1.22f, 1.72f, ax))
        } else 0f
        val matAoSpan = 0.24f + 0.10f * buttockTableZone
        val matContact = (1f - smoothStep(0.02f, matAoSpan, z - mattressSurfaceZ(y))) * smoothStep(0.10f, 0.72f, -nz)
        return 1f - (0.34f - 0.05f * buttockTableZone) * matContact
    }

    /**
     * The soft shadow in the fold under each buttock where it rolls onto the table in the On Back rest shape (one
     * factor of [evaluateBodyMaterial]). Like [mattressContactAo] it belongs to that pose: [BlossomMattressContact]
     * lifts it on all fours, where that skin forms the tops of the buttocks.
     */
    fun infraglutealFoldAo(x: Float, y: Float, z: Float, betaSoftButtockTable: Boolean): Float {
        val ax = abs(x)
        if (!betaSoftButtockTable || y !in INFRAGLUTEAL_FOLD_Y || ax !in INFRAGLUTEAL_FOLD_AX || z >= INFRAGLUTEAL_FOLD_TOP_Z) return 1f
        val foldAboveMat = smoothStep(mattressSurfaceZ(y) + 0.04f, mattressSurfaceZ(y) + 0.18f, z)
        val foldY = -0.96f + 0.11f * smoothStep(0.28f, 1.12f, ax)
        return 1f - 0.13f *
            exp(-((y - foldY) / 0.100f).let { it * it }) *
            smoothBell(ax, 0.26f, 1.08f, 0.22f) *
            (1f - smoothStep(-0.46f, -0.10f, z)) *
            foldAboveMat
    }

    internal val INFRAGLUTEAL_FOLD_Y = -1.32f..-0.62f
    internal val INFRAGLUTEAL_FOLD_AX = 0.16f..1.38f
    internal const val INFRAGLUTEAL_FOLD_TOP_Z = -0.10f

    /**
     * Evaluates consistent anatomical ambient occlusion and subtle skin pigment across the
     * unified SDF body so BOTH the Surface Nets mesh and the Ultra-HD vulva patch match 100%.
     */
    fun evaluateBodyMaterial(
        x: Float,
        y: Float,
        z: Float,
        nx: Float,
        ny: Float,
        nz: Float,
        betaShortPerineum: Boolean = false,
        betaSoftButtockTable: Boolean = false,
        betaPerinealProportion: Boolean = false
    ): Pair<Float, Float> {
        val ax = abs(x)
        val cushionAo = mattressContactAo(x, y, z, nz, betaSoftButtockTable)

        // Navel cavity AO & subtle pigment
        // (centred on the shader's navel opening, and lighter: the shader draws the cavity's own shade)
        val navelDx = x / 0.072f
        val navelDy = (y - 2.05f) / 0.092f
        val navelR2 = navelDx * navelDx + navelDy * navelDy
        val frontW = smoothStep(0.15f, 0.70f, nz)
        val navelAo = 1f - 0.24f * exp(-navelR2 * 2.4f) * frontW

        // Gluteal cleft AO
        val cleftShiftY = (if (betaShortPerineum) 0.078f else 0f) + (if (betaPerinealProportion) V64_PERINEAL_EXTRA_SHIFT_Y else 0f)
        // Only in the cleft itself: full depth at the anus as before, gone just above where the cheeks meet. It used to run
        // on up the lower back as a deep line (plainest on all fours, where that skin faces up).
        val cleftMask = smoothStep(-0.70f + cleftShiftY, -0.86f + cleftShiftY, y) *
            (1f - smoothStep(0.05f, 0.45f, z + 0.35f))
        val cleftAo = 1f - 0.44f * exp(-((x / 0.11f).let { it * it })) * cleftMask

        // Beta 2: Subtle soft AO along the infragluteal fold under each buttock (fades smoothly outward)
        val infraglutealAo = infraglutealFoldAo(x, y, z, betaSoftButtockTable)

        // Subtle oblique inguinal crease tint & AO
        val ingLineY = 0.36f + (ax - 0.40f) * 0.74f
        val ingDip = exp(-((y - ingLineY) / 0.15f).let { it * it }) * smoothBell(ax, 0.42f, 1.24f, 0.24f) * frontW
        val ingAo = 1f - 0.08f * ingDip

        // Back-of-knee popliteal crease AO (aligned to shared KNEE_BIND_*)
        val popDx = (ax - (KNEE_BIND_AX - 0.04f)) / 0.36f
        val popDy = (y - (KNEE_BIND_Y + 0.04f)) / 0.34f
        val popDz = (z - (KNEE_BIND_Z - 0.46f)) / 0.36f
        val popMask = exp(-(popDx * popDx + popDy * popDy + popDz * popDz)) * smoothStep(0.05f, 0.65f, -nz)
        val popAo = 1f - 0.26f * popMask

        // Subtle upper-body & joint anatomical AO (soft axillary folds, clavicles, suprasternal notch, under-chin, true v6.1 elbow, knee & ankle hollows)
        val axillaAo = 1f - 0.085f * exp(-(((ax - 1.24f) / 0.28f).let { it * it } + ((y - 4.18f) / 0.36f).let { it * it }))
        val notchAo = 1f - 0.15f * exp(-((x / 0.14f).let { it * it } + ((y - 4.82f) / 0.11f).let { it * it })) * frontW
        val supraClavAo = 1f - 0.10f * exp(-(((ax - 0.62f) / 0.34f).let { it * it } + ((y - 4.86f) / 0.10f).let { it * it })) * frontW
        val underChinAo = 1f - 0.26f * exp(-((x / 0.38f).let { it * it } + ((y - 5.44f) / 0.22f).let { it * it })) * frontW
        // Aligned to exact v6.1 anterior cubital crease (ax=2.26, y=2.28)
        val cubitalLineY = 2.28f - (ax - 2.26f) * 0.12f
        val elbowAo = 1f - 0.15f * exp(-(((ax - 2.26f) / 0.24f).let { it * it } + ((y - cubitalLineY) / 0.15f).let { it * it })) * frontW
        // Gentle parapatellar & retromalleolar joint contour AO (aligned to shared KNEE_BIND_*)
        val paraKneeAo = 1f - 0.065f * (
            exp(-(((ax - (KNEE_BIND_AX - 0.24f)) / 0.16f).let { it * it } + ((y - (KNEE_BIND_Y - 0.08f)) / 0.22f).let { it * it })) +
                exp(-(((ax - (KNEE_BIND_AX + 0.24f)) / 0.16f).let { it * it } + ((y - (KNEE_BIND_Y - 0.08f)) / 0.22f).let { it * it }))
            ) * smoothStep(KNEE_BIND_Z - 0.22f, KNEE_BIND_Z + 0.12f, z)
        val ankleHollowAo = 1f - 0.10f * (
            exp(-(((ax - 1.535f) / 0.13f).let { it * it } + ((y + 3.96f) / 0.22f).let { it * it })) +
                exp(-(((ax - 1.825f) / 0.13f).let { it * it } + ((y + 3.98f) / 0.22f).let { it * it }))
            ) * (1f - smoothStep(-0.92f, -0.56f, z))

        val ao = (cushionAo * navelAo * cleftAo * infraglutealAo * ingAo * popAo * axillaAo * notchAo * supraClavAo *
            underChinAo * elbowAo * paraKneeAo * ankleHollowAo).coerceIn(0.14f, 1f)

        val kneeWarm = exp(-(((ax - KNEE_BIND_AX) / 0.42f).let { it * it } + ((y - KNEE_BIND_Y) / 0.42f).let { it * it } + ((z - (KNEE_BIND_Z + 0.04f)) / 0.42f).let { it * it })) * 0.09f
        val shoulderWarm = exp(-(((ax - 1.32f) / 0.40f).let { it * it } + ((y - 4.50f) / 0.40f).let { it * it })) * 0.05f
        val elbowWarm = exp(-(((ax - 2.28f) / 0.30f).let { it * it } + ((y - 2.26f) / 0.30f).let { it * it })) * 0.055f * (1f - frontW * 0.55f)
        val ankleWarm = exp(-(((ax - 1.68f) / 0.34f).let { it * it } + ((y + 4.18f) / 0.32f).let { it * it })) * 0.045f
        val toeWarm = smoothStep(-5.15f, -5.65f, y) * 0.09f
        val pigment = (ingDip * 0.08f + exp(-navelR2 * 2.0f) * 0.08f * frontW +
            kneeWarm + shoulderWarm + elbowWarm + ankleWarm + toeWarm).coerceIn(0f, 1f)

        return Pair(ao, pigment)
    }

    /**
     * Exact ray-march + Newton-Raphson front-surface sampler on the unified SDF body
     * for any (x, y) inside the anterior vulva/perineum/anus region.
     */
    fun sampleBodySurfacePoint(
        x: Float,
        y: Float,
        betaShortPerineum: Boolean = false,
        betaSoftButtockTable: Boolean = false,
        betaInferiorGlutealReconcile: Boolean = false,
        betaPerinealProportion: Boolean = false
    ): SdfSurfaceSample {
        // Start comfortably in front of the anterior pelvis & inner thighs and sphere-trace backward along -Z
        var z = 1.40f
        for (step in 0 until 40) {
            val d = evaluateBodySdf(x, y, z, betaShortPerineum, betaSoftButtockTable, betaInferiorGlutealReconcile, betaPerinealProportion)
            if (abs(d) < 0.0006f) break
            z -= d.coerceIn(-0.22f, 0.38f)
            if (z < -1.30f) {
                z = -1.12f
                break
            }
        }
        // 5 Newton-Raphson polish iterations along Z for < 0.0001mm surface precision
        for (it in 0 until 5) {
            val d = evaluateBodySdf(x, y, z, betaShortPerineum, betaSoftButtockTable, betaInferiorGlutealReconcile, betaPerinealProportion)
            if (abs(d) < 0.0001f) break
            val dz = (evaluateBodySdf(x, y, z + 0.006f, betaShortPerineum, betaSoftButtockTable, betaInferiorGlutealReconcile, betaPerinealProportion) -
                evaluateBodySdf(x, y, z - 0.006f, betaShortPerineum, betaSoftButtockTable, betaInferiorGlutealReconcile, betaPerinealProportion)) / 0.012f
            if (abs(dz) > 0.10f) {
                z -= (d / dz).coerceIn(-0.08f, 0.08f)
            } else {
                z -= d * 0.5f
            }
        }
        val n = evaluateBodyNormal(
            x = x,
            y = y,
            z = z,
            betaShortPerineum = betaShortPerineum,
            betaSoftButtockTable = betaSoftButtockTable,
            betaInferiorGlutealReconcile = betaInferiorGlutealReconcile,
            betaPerinealProportion = betaPerinealProportion
        )
        val (ao, pigment) = evaluateBodyMaterial(
            x = x,
            y = y,
            z = z,
            nx = n[0],
            ny = n[1],
            nz = n[2],
            betaShortPerineum = betaShortPerineum,
            betaSoftButtockTable = betaSoftButtockTable,
            betaPerinealProportion = betaPerinealProportion
        )
        return SdfSurfaceSample(z, n[0], n[1], n[2], ao, pigment)
    }

    /**
     * Exact ray-march + Newton-Raphson front-surface sampler strictly on Blossom's ribcage/chest wall
     * (excluding the arm chain so breast patch edges never snap onto the inner upper arm across the armpit!).
     */
    fun sampleTorsoChestSurfacePoint(x: Float, y: Float): SdfSurfaceSample {
        var z = 1.40f
        for (step in 0 until 40) {
            val d = evaluateTorsoChestSdf(x, y, z)
            if (abs(d) < 0.0006f) break
            z -= d.coerceIn(-0.22f, 0.38f)
            if (z < -1.80f) {
                z = mattressSurfaceZ(y) + 0.04f
                break
            }
        }
        for (it in 0 until 5) {
            val d = evaluateTorsoChestSdf(x, y, z)
            if (abs(d) < 0.0001f) break
            val dz = (evaluateTorsoChestSdf(x, y, z + 0.006f) - evaluateTorsoChestSdf(x, y, z - 0.006f)) / 0.012f
            if (abs(dz) > 0.10f) {
                z -= (d / dz).coerceIn(-0.08f, 0.08f)
            } else {
                z -= d * 0.5f
            }
        }
        val eps = 0.014f
        val dx = evaluateTorsoChestSdf(x + eps, y, z) - evaluateTorsoChestSdf(x - eps, y, z)
        val dy = evaluateTorsoChestSdf(x, y + eps, z) - evaluateTorsoChestSdf(x, y - eps, z)
        val dz = evaluateTorsoChestSdf(x, y, z + eps) - evaluateTorsoChestSdf(x, y, z - eps)
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f)
        val nx = dx / len
        val ny = dy / len
        val nz = dz / len
        val (ao, pigment) = evaluateBodyMaterial(x, y, z, nx, ny, nz)
        return SdfSurfaceSample(z, nx, ny, nz, ao, pigment)
    }

    data class WrappedChestSample(
        val x: Float,
        val y: Float,
        val z: Float,
        val nx: Float,
        val ny: Float,
        val nz: Float,
        val ao: Float,
        val pigment: Float
    )

    /**
     * Smooth C1 radial-elliptical projection of unwarped breast patch coordinates `(xRaw, y)`
     * strictly onto Blossom's arm-free torso/ribcage SDF (`evaluateTorsoChestSdf`):
     *  - Exact 1:1 `(x == xRaw)` across the entire breast interior (`|xRaw| <= 0.78 * rxTorso`)
     *    so the breast dome keeps its exact unpinched, unwarped anatomical shape.
     *  - Smooth C1 wrap around the curved lateral ribcage for the outer collar (`|xRaw| > 0.78 * rxTorso`),
     *    eliminating all armpit arm-snapping triangles AND hard lateral clamp ridges!
     */
    fun sampleTorsoChestWallWrapped(xRaw: Float, y: Float): WrappedChestSample {
        val yc = y.coerceIn(-1.04f, 4.98f)
        val matY = mattressSurfaceZ(yc)
        val upperFill = smoothStep(0.62f, 3.20f, yc)
        val perinealRollZ = -0.34f * smoothStep(-0.34f, -1.04f, yc)
        val thoraxSettle = -0.14f * smoothStep(3.35f, 4.92f, yc)
        val zSpine = (matY + 0.56f) + 0.14f * upperFill + perinealRollZ + thoraxSettle

        val rxTorso = torsoRxAt(yc)
        val lowerBellyFull = 0.18f * exp(-((yc - 1.38f) / 0.86f).let { it * it })
        val waistDepthDip = -0.045f * exp(-((yc - 2.48f) / 0.56f).let { it * it })
        val thoraxArchDepth = 0.175f * exp(-((yc - 3.68f) / 0.88f).let { it * it })
        val upperChestTaper = -0.22f * smoothStep(4.08f, 4.98f, yc)
        val pelvicDepthTaper = 1f - 0.30f * smoothStep(-0.30f, -1.04f, yc)
        val rzTorso = ((0.62f + lowerBellyFull + waistDepthDip + thoraxArchDepth + upperChestTaper) * pelvicDepthTaper).coerceAtLeast(0.32f)

        val side = if (xRaw >= 0f) 1f else -1f
        val u = (abs(xRaw) / rxTorso.coerceAtLeast(0.36f)).coerceAtLeast(0f)
        val uSplit = 0.78f
        val theta = if (u <= uSplit) {
            asin(u)
        } else {
            val theta0 = asin(uSplit)
            val slope0 = 1f / sqrt(1f - uSplit * uSplit)
            val thetaMax = 1.22f
            val room = thetaMax - theta0
            theta0 + room * tanh((u - uSplit) * (slope0 / room))
        }

        // Elliptical ray from (0, y, zSpine) passing directly through (side * rx * sin(theta), y, zSpine + rz * cos(theta))
        val dirX = side * rxTorso * sin(theta)
        val dirZ = rzTorso * cos(theta)
        val dirLen = sqrt(dirX * dirX + dirZ * dirZ).coerceAtLeast(1e-5f)
        val ux = dirX / dirLen
        val uz = dirZ / dirLen

        var r = max(rxTorso, rzTorso) + 0.65f
        for (step in 0 until 42) {
            val px = r * ux
            val pz = zSpine + r * uz
            val d = evaluateTorsoChestSdf(px, y, pz)
            if (abs(d) < 0.0005f) break
            r = (r - d.coerceIn(-0.18f, 0.34f)).coerceAtLeast(0.08f)
        }
        for (it in 0 until 5) {
            val px = r * ux
            val pz = zSpine + r * uz
            val d = evaluateTorsoChestSdf(px, y, pz)
            if (abs(d) < 0.0001f) break
            val dr = (evaluateTorsoChestSdf((r + 0.006f) * ux, y, zSpine + (r + 0.006f) * uz) -
                evaluateTorsoChestSdf((r - 0.006f) * ux, y, zSpine + (r - 0.006f) * uz)) / 0.012f
            if (abs(dr) > 0.10f) {
                r = (r - (d / dr).coerceIn(-0.08f, 0.08f)).coerceAtLeast(0.08f)
            } else {
                r = (r - d * 0.5f).coerceAtLeast(0.08f)
            }
        }

        val px = r * ux
        val pz = zSpine + r * uz
        val eps = 0.014f
        val dx = evaluateTorsoChestSdf(px + eps, y, pz) - evaluateTorsoChestSdf(px - eps, y, pz)
        val dy = evaluateTorsoChestSdf(px, y + eps, pz) - evaluateTorsoChestSdf(px, y - eps, pz)
        val dz = evaluateTorsoChestSdf(px, y, pz + eps) - evaluateTorsoChestSdf(px, y, pz - eps)
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f)
        val nx = dx / len
        val ny = dy / len
        val nz = dz / len
        val (ao, pigment) = evaluateBodyMaterial(px, y, pz, nx, ny, nz)
        return WrappedChestSample(px, y, pz, nx, ny, nz, ao, pigment)
    }

    /**
     * Extracts Blossom's single continuous watertight 3D lower body using two-pass narrow-band
     * Surface Nets + tangential Laplacian smoothing + exact SDF projection & gradient normals.
     */
    fun buildUnifiedBodyMesh(): DynamicGlMesh {
        val nx = ((MAX_X - MIN_X) / STEP).toInt()
        val ny = ((MAX_Y - MIN_Y) / STEP).toInt()
        val nz = ((MAX_Z - MIN_Z) / STEP).toInt()
        val gx = nx + 1
        val gy = ny + 1
        val gz = nz + 1

        // Pass 1: 2x coarse grid evaluation to skip empty air/deep interior quickly
        val cStep = STEP * 2f
        val cnx = (nx + 1) / 2 + 1
        val cny = (ny + 1) / 2 + 1
        val cnz = (nz + 1) / 2 + 1
        val coarse = FloatArray(cnx * cny * cnz)
        BlossomParallelWorkers.parallelFor(cnz, minChunk = 2) { _, startCk, endCk ->
            for (ck in startCk until endCk) {
                val pz = MIN_Z + ck * cStep
                val kOff = ck * cny * cnx
                for (cj in 0 until cny) {
                    val py = MIN_Y + cj * cStep
                    val jOff = kOff + cj * cnx
                    for (ci in 0 until cnx) {
                        val px = MIN_X + ci * cStep
                        coarse[jOff + ci] = evaluateBodySdf(px, py, pz)
                    }
                }
            }
        }

        // Pass 2: Evaluate fine SDF only within narrow band around surface (|coarse| < 0.44)
        val grid = FloatArray(gx * gy * gz)
        val bandThreshold = cStep * 2.4f
        BlossomParallelWorkers.parallelFor(gz, minChunk = 4) { _, startK, endK ->
            for (k in startK until endK) {
                val pz = MIN_Z + k * STEP
                val ck = (k / 2).coerceAtMost(cnz - 1)
                val ck1 = min(ck + 1, cnz - 1)
                val kOff = k * gy * gx
                for (j in 0 until gy) {
                    val py = MIN_Y + j * STEP
                    val cj = (j / 2).coerceAtMost(cny - 1)
                    val cj1 = min(cj + 1, cny - 1)
                    val jOff = kOff + j * gx
                    for (i in 0 until gx) {
                        val ci = (i / 2).coerceAtMost(cnx - 1)
                        val ci1 = min(ci + 1, cnx - 1)
                        val cVal = coarse[(ck * cny + cj) * cnx + ci]
                        val nearSurface = abs(cVal) < bandThreshold ||
                            abs(coarse[(ck * cny + cj) * cnx + ci1]) < bandThreshold ||
                            abs(coarse[(ck * cny + cj1) * cnx + ci]) < bandThreshold ||
                            abs(coarse[(ck1 * cny + cj) * cnx + ci]) < bandThreshold
                        grid[jOff + i] = if (nearSurface) {
                            evaluateBodySdf(MIN_X + i * STEP, py, pz)
                        } else {
                            cVal
                        }
                    }
                }
            }
        }

        fun gIdx(i: Int, j: Int, k: Int): Int = (k * gy + j) * gx + i
        fun cIdx(i: Int, j: Int, k: Int): Int = (k * ny + j) * nx + i

        // Step 3: Emit 1 Surface Nets vertex per sign-changing cell
        val cellVert = IntArray(nx * ny * nz) { -1 }
        val vxList = FloatArrayList(12000)
        val vyList = FloatArrayList(12000)
        val vzList = FloatArrayList(12000)

        val edgeA = intArrayOf(0, 2, 4, 6, 0, 1, 4, 5, 0, 1, 2, 3)
        val edgeB = intArrayOf(1, 3, 5, 7, 2, 3, 6, 7, 4, 5, 6, 7)
        val cornerDx = intArrayOf(0, 1, 0, 1, 0, 1, 0, 1)
        val cornerDy = intArrayOf(0, 0, 1, 1, 0, 0, 1, 1)
        val cornerDz = intArrayOf(0, 0, 0, 0, 1, 1, 1, 1)
        val cv = FloatArray(8)

        for (k in 0 until nz) {
            val z0 = MIN_Z + k * STEP
            for (j in 0 until ny) {
                val y0 = MIN_Y + j * STEP
                for (i in 0 until nx) {
                    val v0 = grid[gIdx(i, j, k)]
                    val v1 = grid[gIdx(i + 1, j, k)]
                    val v2 = grid[gIdx(i, j + 1, k)]
                    val v3 = grid[gIdx(i + 1, j + 1, k)]
                    val v4 = grid[gIdx(i, j, k + 1)]
                    val v5 = grid[gIdx(i + 1, j, k + 1)]
                    val v6 = grid[gIdx(i, j + 1, k + 1)]
                    val v7 = grid[gIdx(i + 1, j + 1, k + 1)]

                    var insideCount = 0
                    if (v0 < 0f) insideCount++
                    if (v1 < 0f) insideCount++
                    if (v2 < 0f) insideCount++
                    if (v3 < 0f) insideCount++
                    if (v4 < 0f) insideCount++
                    if (v5 < 0f) insideCount++
                    if (v6 < 0f) insideCount++
                    if (v7 < 0f) insideCount++
                    if (insideCount == 0 || insideCount == 8) continue

                    cv[0] = v0; cv[1] = v1; cv[2] = v2; cv[3] = v3
                    cv[4] = v4; cv[5] = v5; cv[6] = v6; cv[7] = v7

                    var sx = 0f
                    var sy = 0f
                    var sz = 0f
                    var crossCount = 0
                    for (e in 0 until 12) {
                        val a = edgeA[e]
                        val b = edgeB[e]
                        val da = cv[a]
                        val db = cv[b]
                        if ((da < 0f) != (db < 0f)) {
                            val t = (da / (da - db)).coerceIn(0.05f, 0.95f)
                            sx += cornerDx[a] + (cornerDx[b] - cornerDx[a]) * t
                            sy += cornerDy[a] + (cornerDy[b] - cornerDy[a]) * t
                            sz += cornerDz[a] + (cornerDz[b] - cornerDz[a]) * t
                            crossCount++
                        }
                    }
                    val invC = 1f / crossCount.coerceAtLeast(1)
                    val x0 = MIN_X + i * STEP
                    val vId = vxList.size
                    vxList.add(x0 + sx * invC * STEP)
                    vyList.add(y0 + sy * invC * STEP)
                    vzList.add(z0 + sz * invC * STEP)
                    cellVert[cIdx(i, j, k)] = vId
                }
            }
        }

        val vCount = vxList.size
        val vx = vxList.toTrimmedArray()
        val vy = vyList.toTrimmedArray()
        val vz = vzList.toTrimmedArray()

        // Step 4: Collect consistently-oriented outward quads around every sign-changing interior edge
        val quadList = IntArrayList(vCount * 4)

        // X-axis interior edges: (i, j, k) -> (i+1, j, k)
        for (k in 1 until nz) {
            for (j in 1 until ny) {
                for (i in 0 until nx) {
                    val d0 = grid[gIdx(i, j, k)]
                    val d1 = grid[gIdx(i + 1, j, k)]
                    if ((d0 < 0f) == (d1 < 0f)) continue
                    val q00 = cellVert[cIdx(i, j - 1, k - 1)]
                    val q10 = cellVert[cIdx(i, j, k - 1)]
                    val q11 = cellVert[cIdx(i, j, k)]
                    val q01 = cellVert[cIdx(i, j - 1, k)]
                    if (q00 < 0 || q10 < 0 || q11 < 0 || q01 < 0) continue
                    if (d0 < 0f) {
                        quadList.add4(q00, q10, q11, q01)
                    } else {
                        quadList.add4(q00, q01, q11, q10)
                    }
                }
            }
        }

        // Y-axis interior edges: (i, j, k) -> (i, j+1, k)
        for (k in 1 until nz) {
            for (j in 0 until ny) {
                for (i in 1 until nx) {
                    val d0 = grid[gIdx(i, j, k)]
                    val d1 = grid[gIdx(i, j + 1, k)]
                    if ((d0 < 0f) == (d1 < 0f)) continue
                    val q00 = cellVert[cIdx(i - 1, j, k - 1)]
                    val q01 = cellVert[cIdx(i - 1, j, k)]
                    val q11 = cellVert[cIdx(i, j, k)]
                    val q10 = cellVert[cIdx(i, j, k - 1)]
                    if (q00 < 0 || q01 < 0 || q11 < 0 || q10 < 0) continue
                    if (d0 < 0f) {
                        quadList.add4(q00, q01, q11, q10)
                    } else {
                        quadList.add4(q00, q10, q11, q01)
                    }
                }
            }
        }

        // Z-axis interior edges: (i, j, k) -> (i, j, k+1)
        for (k in 0 until nz) {
            for (j in 1 until ny) {
                for (i in 1 until nx) {
                    val d0 = grid[gIdx(i, j, k)]
                    val d1 = grid[gIdx(i, j, k + 1)]
                    if ((d0 < 0f) == (d1 < 0f)) continue
                    val q00 = cellVert[cIdx(i - 1, j - 1, k)]
                    val q10 = cellVert[cIdx(i, j - 1, k)]
                    val q11 = cellVert[cIdx(i, j, k)]
                    val q01 = cellVert[cIdx(i - 1, j, k)]
                    if (q00 < 0 || q10 < 0 || q11 < 0 || q01 < 0) continue
                    if (d0 < 0f) {
                        quadList.add4(q00, q10, q11, q01)
                    } else {
                        quadList.add4(q00, q01, q11, q10)
                    }
                }
            }
        }

        val quadCount = quadList.size / 4
        val quads = quadList.data

        // Step 5: Two passes of neighbor Laplacian smoothing + exact SDF=0 Newton projection!
        // Removes every trace of voxel stair-stepping while keeping exact sculpted anatomical shape!
        val accX = FloatArray(vCount)
        val accY = FloatArray(vCount)
        val accZ = FloatArray(vCount)
        val accN = IntArray(vCount)

        repeat(2) {
            accX.fill(0f)
            accY.fill(0f)
            accZ.fill(0f)
            accN.fill(0)
            for (q in 0 until quadCount) {
                val base = q * 4
                val a = quads[base]
                val b = quads[base + 1]
                val c = quads[base + 2]
                val d = quads[base + 3]

                accX[a] += vx[b] + vx[d]; accY[a] += vy[b] + vy[d]; accZ[a] += vz[b] + vz[d]; accN[a] += 2
                accX[b] += vx[a] + vx[c]; accY[b] += vy[a] + vy[c]; accZ[b] += vz[a] + vz[c]; accN[b] += 2
                accX[c] += vx[b] + vx[d]; accY[c] += vy[b] + vy[d]; accZ[c] += vz[b] + vz[d]; accN[c] += 2
                accX[d] += vx[c] + vx[a]; accY[d] += vy[c] + vy[a]; accZ[d] += vz[c] + vz[a]; accN[d] += 2
            }
            BlossomParallelWorkers.parallelFor(vCount, minChunk = 512) { _, startV, endV ->
                val epsN = 0.016f
                for (v in startV until endV) {
                    val cnt = accN[v]
                    if (cnt > 0) {
                        val inv = 1f / cnt
                        var px = vx[v] * 0.55f + (accX[v] * inv) * 0.45f
                        var py = vy[v] * 0.55f + (accY[v] * inv) * 0.45f
                        var pz = vz[v] * 0.55f + (accZ[v] * inv) * 0.45f
                        // Project back onto exact SDF = 0 isosurface
                        val dVal = evaluateBodySdf(px, py, pz)
                        val gdx = evaluateBodySdf(px + epsN, py, pz) - evaluateBodySdf(px - epsN, py, pz)
                        val gdy = evaluateBodySdf(px, py + epsN, pz) - evaluateBodySdf(px, py - epsN, pz)
                        val gdz = evaluateBodySdf(px, py, pz + epsN) - evaluateBodySdf(px, py, pz - epsN)
                        val gLen = sqrt(gdx * gdx + gdy * gdy + gdz * gdz).coerceAtLeast(1e-6f)
                        val stepBack = dVal.coerceIn(-0.06f, 0.06f)
                        px -= (gdx / gLen) * stepBack
                        py -= (gdy / gLen) * stepBack
                        pz -= (gdz / gLen) * stepBack
                        vx[v] = px
                        vy[v] = py
                        vz[v] = pz
                    }
                }
            }
        }

        // Step 6: Compute exact analytical SDF normals + body materials and filter interior vulva-core quads
        val vNx = FloatArray(vCount)
        val vNy = FloatArray(vCount)
        val vNz = FloatArray(vCount)
        val insideVulvaCore = BooleanArray(vCount)

        BlossomParallelWorkers.parallelFor(vCount, minChunk = 512) { _, startV, endV ->
            for (v in startV until endV) {
                val px = vx[v]
                val py = vy[v]
                val pz = vz[v]
                val axV = abs(px)
                val axillaSmoothW = if (py in 3.46f..4.46f && axV in 1.04f..1.86f) {
                    smoothBell(py, 3.62f, 4.28f, 0.16f) * smoothBell(axV, 1.16f, 1.70f, 0.14f)
                } else 0f
                val epsN = 0.014f + 0.018f * axillaSmoothW
                val gdx = evaluateBodySdf(px + epsN, py, pz) - evaluateBodySdf(px - epsN, py, pz)
                val gdy = evaluateBodySdf(px, py + epsN, pz) - evaluateBodySdf(px, py - epsN, pz)
                val gdz = evaluateBodySdf(px, py, pz + epsN) - evaluateBodySdf(px, py, pz - epsN)
                val gLen = sqrt(gdx * gdx + gdy * gdy + gdz * gdz).coerceAtLeast(1e-6f)
                val n0 = gdx / gLen
                val n1 = gdy / gLen
                val n2 = gdz / gLen
                vNx[v] = n0
                vNy[v] = n1
                vNz[v] = n2

                val ovalR = evaluatePatchOvalR(px, py)
                // Smoothly recess the SDF body collar behind the Ultra-HD vulva patch across ovalR < 0.94,
                // fading smoothly to zero as nz -> 0.14 so NO recessed vertex ever crosses the vBodyBindHole.w == 0.04
                // discard boundary on the inferior underside below the anus.
                val isAnteriorFace = pz > -0.85f && n2 > 0.08f
                val nzRecessFade = smoothStep(0.14f, 0.36f, n2)
                if (isAnteriorFace && ovalR < 0.94f && nzRecessFade > 1e-4f) {
                    val collarRecess = 0.090f * (1f - smoothStep(0.76f, 0.94f, ovalR)) * nzRecessFade
                    vx[v] = px - n0 * collarRecess
                    vy[v] = py - n1 * collarRecess
                    vz[v] = pz - n2 * collarRecess
                }
                // Omit quads strictly inside the recessed vulva & perianal core
                insideVulvaCore[v] = ovalR < 0.80f && isAnteriorFace && n2 > 0.14f
            }
        }

        val triIndices = ShortArrayList(quadCount * 6)
        for (q in 0 until quadCount) {
            val base = q * 4
            val a = quads[base]
            val b = quads[base + 1]
            val c = quads[base + 2]
            val d = quads[base + 3]
            if (insideVulvaCore[a] && insideVulvaCore[b] && insideVulvaCore[c] && insideVulvaCore[d]) {
                continue
            }
            // Split along shorter diagonal for cleaner organic shading
            val dAC = sqDist(vx[a], vy[a], vz[a], vx[c], vy[c], vz[c])
            val dBD = sqDist(vx[b], vy[b], vz[b], vx[d], vy[d], vz[d])
            if (dAC <= dBD) {
                triIndices.add6(a, b, c, a, c, d)
            } else {
                triIndices.add6(a, b, d, b, c, d)
            }
        }

        val mesh = DynamicGlMesh(vCount, triIndices.size)
        mesh.setIndices(triIndices.toTrimmedArray())

        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        BlossomParallelWorkers.parallelFor(vCount, minChunk = 512) { _, startV, endV ->
            for (v in startV until endV) {
                val px = vx[v]
                val py = vy[v]
                val pz = vz[v]
                val nxV = vNx[v]
                val nyV = vNy[v]
                val nzV = vNz[v]
                val (ao, pigment) = evaluateBodyMaterial(px, py, pz, nxV, nyV, nzV)

                val idx = v * stride
                data[idx] = px
                data[idx + 1] = py
                data[idx + 2] = pz
                data[idx + 3] = nxV
                data[idx + 4] = nyV
                data[idx + 5] = nzV
                data[idx + 6] = 0f
                data[idx + 7] = 0.055f
                data[idx + 8] = ao
                data[idx + 9] = pigment
            }
        }

        mesh.commitVertices()
        return mesh
    }

    internal const val TOE_COLS = 16
    internal const val TOE_ROWS = 14

    internal data class BlossomToeSpec(
        val rootAx: Float,
        val rootY: Float,
        val rootZ: Float,
        val length: Float,
        val rLat: Float,
        val rZ: Float,
        val yawOut: Float,
        val archLift: Float
    )

    // Gracefully clustered feminine Egyptian toe cascade (natural hallux -> gently curled lesser toes, ZERO splayed pegs!)
    internal val BLOSSOM_TOE_SPECS: List<BlossomToeSpec> = listOf(
        // Round 11: shorter, stubbier lesser toes and a broader hallux; the old lengths (0.405..0.215) read as fingers.
        BlossomToeSpec(rootAx = 1.676f, rootY = -5.22f, rootZ = -1.034f, length = 0.350f, rLat = 0.083f, rZ = 0.066f, yawOut = 0.085f, archLift = 0.012f),
        BlossomToeSpec(rootAx = 1.812f, rootY = -5.19f, rootZ = -1.040f, length = 0.300f, rLat = 0.052f, rZ = 0.050f, yawOut = 0.105f, archLift = 0.022f),
        BlossomToeSpec(rootAx = 1.918f, rootY = -5.14f, rootZ = -1.044f, length = 0.262f, rLat = 0.049f, rZ = 0.047f, yawOut = 0.115f, archLift = 0.022f),
        BlossomToeSpec(rootAx = 2.018f, rootY = -5.08f, rootZ = -1.048f, length = 0.222f, rLat = 0.046f, rZ = 0.044f, yawOut = 0.095f, archLift = 0.019f),
        BlossomToeSpec(rootAx = 2.114f, rootY = -5.01f, rootZ = -1.052f, length = 0.182f, rLat = 0.043f, rZ = 0.040f, yawOut = 0.045f, archLift = 0.015f)
    )

    /** Where a toenail starts and ends along its toe, at the middle of the plate. */
    internal fun toenailSpan(isHallux: Boolean): Pair<Float, Float> = if (isHallux) Pair(0.665f, 0.930f) else Pair(0.700f, 0.930f)

    /** Extra start along the toe for the corners of the cuticle, so it curves; [across] runs 0 (middle) to 1 (edge). */
    internal fun toenailCuticleCurve(across: Float): Float = 0.042f * across * across

    internal fun toeTipStartS(spec: BlossomToeSpec, isHallux: Boolean): Float {
        val totalLen = spec.length + 0.095f
        // Slightly oblate blunt-hemispherical human toe pad (never pointy!)
        val tipCapLen = spec.rLat * (if (isHallux) 0.90f else 0.95f)
        return (1f - tipCapLen / totalLen).coerceIn(0.80f, 0.90f)
    }

    internal fun toeRowParameterS(r: Int, rows: Int, spec: BlossomToeSpec, isHallux: Boolean): Float {
        val tipStart = toeTipStartS(spec, isHallux)
        val shaftLastRow = rows - 6 // 5 smooth hemisphere cap rings across the rounded tip
        if (r <= shaftLastRow) {
            return (r.toFloat() / shaftLastRow) * tipStart
        }
        val capAnglesDeg = floatArrayOf(20f, 40f, 60f, 78f, 90f)
        val deg = capAnglesDeg[(r - shaftLastRow - 1).coerceIn(0, capAnglesDeg.lastIndex)]
        val rad = deg * (PI.toFloat() / 180f)
        return tipStart + sin(rad) * (1f - tipStart)
    }

    internal fun toeRadiusProfile(s: Float, spec: BlossomToeSpec, isHallux: Boolean): Pair<Float, Float> {
        val tipStart = toeTipStartS(spec, isHallux)
        val tipAngle: Float
        val tipScale: Float
        if (s <= tipStart) {
            tipAngle = 0f
            tipScale = 1f
        } else {
            val uCap = ((s - tipStart) / (1f - tipStart)).coerceIn(0f, 1f)
            tipAngle = asin(uCap)
            tipScale = sqrt((1f - uCap * uCap).coerceAtLeast(0f)).coerceAtLeast(0.015f)
        }
        val rootFlare = 1f + (if (isHallux) 0.16f else 0.12f) * (1f - smoothStep(0.0f, 0.22f, s))
        val phalanxNeck = 1f - 0.085f * exp(-((s - 0.34f) / 0.15f).let { it * it })
        val ipKnuckle = 1f + (if (isHallux) 0.055f else 0.072f) * exp(-((s - 0.50f) / 0.09f).let { it * it })
        val distalPad = 1f + (if (isHallux) 0.085f else 0.115f) * exp(-((s - 0.76f) / 0.14f).let { it * it })
        return Pair(rootFlare * phalanxNeck * ipKnuckle * distalPad * tipScale, tipAngle)
    }

    /**
     * Builds all 10 individually sculpted anatomical 3D toes (5 per foot: Hallux through 5th toe)
     * in a single lightweight [DynamicGlMesh], seamlessly rooted along the oblique metatarsal line
     * with realistic interphalangeal knuckles, plump rounded toe tips, and recessed dorsal nailbeds.
     */
    fun buildBlossomToesMesh(): DynamicGlMesh {
        val toeSpecs = BLOSSOM_TOE_SPECS

        val cols = TOE_COLS
        val rows = TOE_ROWS
        val vertsPerToe = cols * rows
        val trisPerToe = (cols - 1) * (rows - 1) * 6
        val totalToes = toeSpecs.size * 2

        val mesh = DynamicGlMesh(vertsPerToe * totalToes, trisPerToe * totalToes)
        val indices = ShortArray(trisPerToe * totalToes)
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val floorZ = BlossomBodyBuilder.MATTRESS_TOP_Z + 0.012f

        var toeIndex = 0
        var idxOut = 0
        val sides = floatArrayOf(-1f, +1f)

        for (side in sides) {
            for ((specIdx, spec) in toeSpecs.withIndex()) {
                val baseVert = toeIndex * vertsPerToe
                val isHallux = specIdx == 0

                // Emit strictly outward CCW grid indices for both left (+1) and right (-1) feet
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

                val (nailStart, nailEnd) = toenailSpan(isHallux)

                // Forward & lateral unit vectors in world space for this toe
                val fwdX = side * sin(spec.yawOut)
                val fwdY = -cos(spec.yawOut)
                val latX = side * cos(spec.yawOut)
                val latY = sin(spec.yawOut)

                for (r in 0 until rows) {
                    val s = toeRowParameterS(r, rows, spec, isHallux)

                    // True plump hemispherical rounded toe tip dome + sculpted IP knuckle & toe pad
                    val (radScale, tipAngle) = toeRadiusProfile(s, spec, isHallux)

                    val along = -0.095f + s * (spec.length + 0.095f)
                    // Natural gentle plantar toe arch: lesser toes curve slightly downward at the IP joint onto plump soft toe pads
                    val curlZ = spec.archLift * sin(s * PI.toFloat()) -
                        (if (isHallux) 0.018f else 0.030f) * smoothStep(0.42f, 0.94f, s)
                    // Subtle natural medial nestling of lesser toes (4th & 5th tuck gently toward hallux)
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

                    for (c in 0 until cols) {
                        val u = c.toFloat() / (cols - 1)
                        val phi = u * (2f * PI.toFloat())
                        val cosP = cos(phi)
                        val sinP = sin(phi)

                        // v71.0 Sculpted dorsal nailbed fold + anatomical IP joint crease contour, under the nail plate
                        val nailFrom = nailStart + toenailCuticleCurve((abs(cosP) / 0.76f).coerceAtMost(1f))
                        val nailMask = smoothBell(s, nailFrom, nailEnd, 0.05f) * smoothStep(0.45f, 0.92f, sinP) *
                            (1f - smoothStep(0.55f, 0.88f, abs(cosP)))
                        val cuticleRimT = exp(-((s - nailFrom + 0.005f) / 0.022f).let { it * it }) * smoothStep(0.45f, 0.90f, sinP) *
                            (1f - smoothStep(0.55f, 0.86f, abs(cosP)))
                        val nailFoldT = (smoothBell(s, nailFrom, nailEnd, 0.05f) * smoothStep(0.32f, 0.78f, sinP) *
                            exp(-((abs(cosP) - 0.62f) / 0.13f).let { it * it }) + cuticleRimT * 0.85f).coerceIn(0f, 1.2f)
                        val nailIndent = -0.0044f * nailMask - 0.0014f * nailFoldT
                        val ipBand = exp(-((s - 0.50f) / 0.068f).let { it * it })
                        val ipCreaseDip = -0.0012f * (exp(-((s - 0.475f) / 0.018f).let { it * it }) +
                            exp(-((s - 0.525f) / 0.018f).let { it * it })) * smoothStep(0.35f, 0.92f, sinP)
                        val knuckleBump = (if (isHallux) 0.0038f else 0.0050f) * ipBand * smoothStep(0.20f, 0.90f, sinP) + ipCreaseDip

                        // Anatomical toe cross-section: broader, gently flatter hallux & subtly side-flattened lesser toes (matches toenails!)
                        val toeSectionW = smoothStep(0.10f, 0.28f, s) * (1f - smoothStep(0.82f, 0.94f, s))
                        val cSignT = if (cosP >= 0f) 1f else -1f
                        val sqCosT = cSignT * Math.pow(abs(cosP).toDouble().coerceAtLeast(1e-5), 0.90).toFloat()
                        val shapedCosT = cosP * (1f - 0.34f * toeSectionW) + sqCosT * (0.34f * toeSectionW)
                        val halluxBroad = if (isHallux) 1f + 0.055f * smoothStep(0.55f, 0.85f, s) else 1f
                        val dorsalToeFlat = if (isHallux) {
                            1f - 0.064f * smoothStep(0.45f, 0.84f, s)
                        } else {
                            1f - 0.038f * toeSectionW
                        }

                        val localLat = spec.rLat * radScale * shapedCosT * halluxBroad
                        var localZ = spec.rZ * radScale * sinP * (if (sinP >= 0f) dorsalToeFlat else 1f) + nailIndent + knuckleBump
                        // Soft plantar toe pad resting gently against the exam cushion
                        if (sinP < 0f) {
                            localZ *= (0.82f + 0.12f * smoothStep(0.60f, 0.90f, s))
                        }

                        val px = cx + latX * localLat
                        val py = cy + latY * localLat
                        val pz = (cz + localZ).coerceAtLeast(floorZ)

                        // Exact analytic outward hemispherical dome normal (smoothly rotates to pure forward at tip apex — zero pinch!)
                        val radialW = cos(tipAngle)
                        val fwdW = sin(tipAngle)
                        var nx = latX * (cosP * radialW / spec.rLat) + fwdX * (fwdW / spec.rLat)
                        var ny = latY * (cosP * radialW / spec.rLat) + fwdY * (fwdW / spec.rLat)
                        var nz = sinP * radialW / spec.rZ
                        val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                        nx /= nLen; ny /= nLen; nz /= nLen

                        val rootBlend = 1f - smoothStep(0.0f, 0.28f, s)
                        if (rootBlend > 0.001f) {
                            val sdfNorm = evaluateBodyNormal(px, py, pz, eps = 0.016f)
                            val mx = nx * (1f - rootBlend) + sdfNorm[0] * rootBlend
                            val my = ny * (1f - rootBlend) + sdfNorm[1] * rootBlend
                            val mz = nz * (1f - rootBlend) + sdfNorm[2] * rootBlend
                            val mLen = sqrt(mx * mx + my * my + mz * mz).coerceAtLeast(1e-5f)
                            nx = mx / mLen; ny = my / mLen; nz = mz / mLen
                        }

                        // Soft interdigital crevice shadow + crisp IP knuckle & cuticle crease AO + mattress contact shadow
                        val interdigitalAo = 1f - abs(cosP) * 0.27f * (1f - smoothStep(0.10f, 0.62f, s))
                        val ipCreaseAo = 1f - 0.095f * ipBand * smoothStep(0.25f, 0.90f, sinP) - 0.068f * nailFoldT
                        val soleAo = 1f - smoothStep(0.10f, 0.80f, -sinP) * 0.34f
                        var ao = (interdigitalAo * ipCreaseAo * soleAo).coerceIn(0.34f, 1f)
                        val wetness = (0.054f + nailMask * 0.24f).coerceIn(0f, 0.48f)
                        var pigment = (0.082f + smoothStep(0.58f, 0.96f, s) * 0.102f +
                            ipBand * 0.055f * smoothStep(0.25f, 0.90f, sinP) + nailMask * 0.14f).coerceIn(0f, 1f)
                        // Start each toe in the foot's own tone, so no ring shows where it comes out of the forefoot.
                        val footTone = 1f - smoothStep(0.26f, 0.62f, s)
                        if (footTone > 0.001f) {
                            val (footAo, footPigment) = evaluateBodyMaterial(px, py, pz, nx, ny, nz)
                            ao += (footAo * (1f - 0.09f * abs(cosP)) - ao) * footTone
                            pigment += (footPigment - pigment) * footTone
                        }

                        val vIdx = (baseVert + r * cols + c) * stride
                        data[vIdx] = px
                        data[vIdx + 1] = py
                        data[vIdx + 2] = pz
                        data[vIdx + 3] = nx
                        data[vIdx + 4] = ny
                        data[vIdx + 5] = nz
                        data[vIdx + 6] = nailMask * 0.16f // gentle natural rosy nail tint
                        data[vIdx + 7] = wetness
                        data[vIdx + 8] = ao
                        data[vIdx + 9] = pigment
                    }
                }
                toeIndex++
            }
        }

        mesh.setIndices(indices)
        mesh.commitVertices()
        return mesh
    }

    /**
     * Precomputes the ultra-high-resolution (128x144) clustered elliptical anterior pelvic patch
     * projected with <0.0001mm precision onto Blossom's exact unified SDF body surface.
     */
    fun buildVulvaPatchCache(): BlossomVulvaPatchCache {
        val cols = VULVA_PATCH_COLS
        val rows = VULVA_PATCH_ROWS
        val cache = BlossomVulvaPatchCache(cols, rows)

        BlossomParallelWorkers.parallelFor(rows, minChunk = 8) { _, startR, endR ->
            for (r in startR until endR) {
                val vRaw = (r.toFloat() / (rows - 1)) * 2f - 1f
                // Non-linear vertical concentration over labia, clitoral hood, vestibule & anus
                val v = 0.56f * vRaw + 0.44f * vRaw * vRaw * vRaw
                for (c in 0 until cols) {
                    val uRaw = (c.toFloat() / (cols - 1)) * 2f - 1f
                    // Strong horizontal concentration across labia majora, sulcus & inner vestibule (~0.5mm spacing!)
                    val u = 0.42f * uRaw + 0.58f * uRaw * uRaw * uRaw

                    val ex = u * sqrt((1f - 0.5f * v * v).coerceAtLeast(0.0001f))
                    val ey = v * sqrt((1f - 0.5f * u * u).coerceAtLeast(0.0001f))
                    val edgeR = sqrt(ex * ex + ey * ey).coerceIn(0f, 1f)

                    val x = ex * PATCH_RX
                    val ryEff = if (ey < 0f) inferiorPatchRyAt(abs(ex), edgeR) else PATCH_RY
                    val y = PATCH_CENTER_Y + ey * ryEff
                    val sample = sampleBodySurfacePoint(x, y)

                    val idx = r * cols + c
                    cache.baseX[idx] = x
                    cache.baseY[idx] = y
                    cache.baseZ[idx] = sample.z
                    cache.baseNx[idx] = sample.nx
                    cache.baseNy[idx] = sample.ny
                    cache.baseNz[idx] = sample.nz
                    cache.baseAo[idx] = sample.ao
                    cache.basePigment[idx] = sample.pigment
                    cache.edgeR[idx] = edgeR
                }
            }
        }
        return cache
    }

    /**
     * Real-time 60 FPS update of Blossom's Ultra-HD deformable vulva patch with zero-seam
     * normal, height, AO, and pigment matching onto the unified SDF body.
     */
    fun interface VulvaDetailEvaluator {
        fun evaluate(x: Float, y: Float): VulvaSurfaceSample
    }

    internal interface IndexedVulvaDetailEvaluator : VulvaDetailEvaluator {
        fun evaluateForWorker(workerIdx: Int, x: Float, y: Float): VulvaSurfaceSample
        override fun evaluate(x: Float, y: Float): VulvaSurfaceSample = evaluateForWorker(0, x, y)
    }

    fun updateBlossomVulvaPatch(
        mesh: DynamicGlMesh,
        cache: BlossomVulvaPatchCache,
        detailEvaluator: VulvaDetailEvaluator,
        computeNormals: (FloatArray, Int, Int, Boolean, Boolean) -> Unit,
        leftGluteX: Float = 0f,
        leftGluteY: Float = 0f,
        rightGluteX: Float = 0f,
        rightGluteY: Float = 0f,
        betaShortPerineum: Boolean = false,
        betaSmoothVulvaSeam: Boolean = false,
        betaBlendVulvaSeamColor: Boolean = false,
        commitPatch: Boolean = true,
        betaPerinealProportion: Boolean = false
    ) {
        val data = mesh.vertexData
        val cols = cache.cols
        val rows = cache.rows
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val lx = leftGluteX.coerceIn(-1f, 1f)
        val ly = leftGluteY.coerceIn(-1f, 1f)
        val rx = rightGluteX.coerceIn(-1f, 1f)
        val ry = rightGluteY.coerceIn(-1f, 1f)
        val hasGluteShift = abs(lx) > 1e-4f || abs(ly) > 1e-4f || abs(rx) > 1e-4f || abs(ry) > 1e-4f
        val blendKey = (if (betaShortPerineum) 1 else 0) or
            (if (betaSmoothVulvaSeam) 2 else 0) or
            (if (betaBlendVulvaSeamColor) 4 else 0) or
            (if (betaPerinealProportion) 8 else 0)
        val cVMask = cache.cachedVMask
        val cMatMask = cache.cachedMatMask
        val cNormBlend = cache.cachedNormalBlend
        val cPx = cache.cachedPx
        val cPy = cache.cachedPy
        val cBaseZ = cache.cachedBaseZ
        val cBaseAo = cache.cachedBaseAo
        val cBasePigment = cache.cachedBasePigment
        val cBaseNx = cache.cachedBaseNx
        val cBaseNy = cache.cachedBaseNy
        val cBaseNz = cache.cachedBaseNz

        if (cache.cachedStaticBlendKey != blendKey) {
            val anusCenterY = (if (betaShortPerineum) -0.782f else -0.86f) + (if (betaPerinealProportion) V64_PERINEAL_EXTRA_SHIFT_Y else 0f)
            BlossomParallelWorkers.parallelFor(cache.count, minChunk = 1024) { _, startI, endI ->
                for (i in startI until endI) {
                    val x = cache.baseX[i]
                    val y = cache.baseY[i]
                    val edgeR = cache.edgeR[i]

                    val anusProtect = exp(-((x / 0.17f).let { it * it } + ((y - anusCenterY) / 0.16f).let { it * it }))
                    val posFeather = if (betaSmoothVulvaSeam) {
                        1f - quinticStep(SEAM_A_POS_FEATHER_START, SEAM_A_POS_FEATHER_END, edgeR)
                    } else {
                        1f - smoothStep(0.68f, 0.92f, edgeR)
                    }
                    val anusPosProtect = if (betaSmoothVulvaSeam) {
                        anusProtect * (1f - quinticStep(SEAM_A_ANUS_PROTECT_FADE_START, SEAM_A_ANUS_PROTECT_FADE_END, edgeR))
                    } else {
                        anusProtect
                    }
                    cVMask[i] = (posFeather + (1f - posFeather) * anusPosProtect * 0.75f).coerceIn(0f, 1f)

                    val matFeather = if (betaBlendVulvaSeamColor) {
                        1f - quinticStep(SEAM_B_MAT_FEATHER_START, SEAM_B_MAT_FEATHER_END, edgeR)
                    } else {
                        1f - smoothStep(0.62f, 0.90f, edgeR)
                    }
                    val anusMatProtect = if (betaBlendVulvaSeamColor) {
                        anusProtect * (1f - quinticStep(SEAM_B_ANUS_MAT_FADE_START, SEAM_B_ANUS_MAT_FADE_END, edgeR))
                    } else {
                        anusProtect
                    }
                    cMatMask[i] = (matFeather + (1f - matFeather) * anusMatProtect * 0.82f).coerceIn(0f, 1f)

                    var px = x
                    var py = y
                    var baseZ = cache.baseZ[i]
                    var baseAo = cache.baseAo[i]
                    var basePigment = cache.basePigment[i]
                    if (betaSmoothVulvaSeam) {
                        if (edgeR >= SEAM_A_MESH_POS_BLEND_START && cache.hasSeamMatch[i]) {
                            val seamBlend = quinticStep(SEAM_A_MESH_POS_BLEND_START, SEAM_A_MESH_POS_BLEND_END, edgeR)
                            px = x * (1f - seamBlend) + cache.seamMeshX[i] * seamBlend
                            py = y * (1f - seamBlend) + cache.seamMeshY[i] * seamBlend
                            baseZ = baseZ * (1f - seamBlend) + cache.seamMeshZ[i] * seamBlend
                        }
                    } else {
                        val overlapBias = 0.0012f * smoothStep(0.82f, 0.90f, edgeR) * (1f - smoothStep(0.93f, 0.96f, edgeR)) -
                            0.0024f * smoothStep(0.95f, 1.00f, edgeR)
                        baseZ += overlapBias
                    }
                    if (betaBlendVulvaSeamColor && edgeR >= SEAM_B_BODY_MAT_BLEND_START && cache.hasSeamMatch[i]) {
                        val matSeamBlend = quinticStep(SEAM_B_BODY_MAT_BLEND_START, SEAM_B_BODY_MAT_BLEND_END, edgeR)
                        baseAo = baseAo * (1f - matSeamBlend) + cache.seamMeshAo[i] * matSeamBlend
                        basePigment = basePigment * (1f - matSeamBlend) + cache.seamMeshPigment[i] * matSeamBlend
                    }
                    cPx[i] = px
                    cPy[i] = py
                    cBaseZ[i] = baseZ
                    cBaseAo[i] = baseAo
                    cBasePigment[i] = basePigment

                    val anusNormProt = exp(-((x / 0.16f).let { it * it } + ((y - anusCenterY) / 0.15f).let { it * it }))
                    cNormBlend[i] = if (betaSmoothVulvaSeam) {
                        val pFade = anusNormProt * (1f - quinticStep(SEAM_A_ANUS_PROTECT_FADE_START, SEAM_A_ANUS_PROTECT_FADE_END, edgeR))
                        (quinticStep(SEAM_A_NORMAL_BLEND_START, SEAM_A_NORMAL_BLEND_END, edgeR) * (1f - pFade * 0.85f)).coerceIn(0f, 1f)
                    } else {
                        (smoothStep(0.66f, 0.93f, edgeR) * (1f - anusNormProt * 0.82f)).coerceIn(0f, 1f)
                    }
                    var bnx = cache.baseNx[i]
                    var bny = cache.baseNy[i]
                    var bnz = cache.baseNz[i]
                    if (betaSmoothVulvaSeam && edgeR >= SEAM_A_MESH_NORMAL_BLEND_START && cache.hasSeamMatch[i]) {
                        val seamNBlend = quinticStep(SEAM_A_MESH_NORMAL_BLEND_START, SEAM_A_MESH_NORMAL_BLEND_END, edgeR)
                        bnx = bnx * (1f - seamNBlend) + cache.seamMeshNx[i] * seamNBlend
                        bny = bny * (1f - seamNBlend) + cache.seamMeshNy[i] * seamNBlend
                        bnz = bnz * (1f - seamNBlend) + cache.seamMeshNz[i] * seamNBlend
                        val sLen = sqrt(bnx * bnx + bny * bny + bnz * bnz).coerceAtLeast(1e-5f)
                        bnx /= sLen; bny /= sLen; bnz /= sLen
                    }
                    cBaseNx[i] = bnx
                    cBaseNy[i] = bny
                    cBaseNz[i] = bnz
                }
            }
            cache.cachedStaticBlendKey = blendKey
        }

        val baseXArr = cache.baseX
        val baseYArr = cache.baseY
        val baseZArr = cache.baseZ
        val indexedEval = detailEvaluator as? IndexedVulvaDetailEvaluator
        if (indexedEval != null) {
            BlossomParallelWorkers.parallelFor(cache.count, minChunk = 1024) { workerIdx, startI, endI ->
                for (i in startI until endI) {
                    val vMask = cVMask[i]
                    val matMask = cMatMask[i]
                    val d = if (vMask > 1e-6f || matMask > 1e-6f) indexedEval.evaluateForWorker(workerIdx, baseXArr[i], baseYArr[i]) else null

                    var px = cPx[i]
                    var py = cPy[i]
                    var finalPz = cBaseZ[i] + (d?.dz ?: 0f) * vMask
                    val baseAo = cBaseAo[i]
                    val basePigment = cBasePigment[i]

                    if (hasGluteShift && baseYArr[i] < -0.34f) {
                        val gw = gluteElasticWeight(baseXArr[i], baseYArr[i], baseZArr[i])
                        if (gw > 0.002f) {
                            val side = if (baseXArr[i] >= 0f) 1f else -1f
                            val gx = if (side < 0f) lx else rx
                            val gy = if (side < 0f) ly else ry
                            val compressMag = (abs(gx) + abs(gy)).coerceIn(0f, 1.4f)
                            px += gx * 0.068f * gw
                            py += gy * 0.064f * gw
                            val gdz = (-0.015f * compressMag + 0.020f * (-gx * side)) * gw
                            finalPz = max(finalPz + gdz, mattressSurfaceZ(py) + 0.008f)
                        }
                    }

                    val mucosa = ((d?.mucosa ?: 0f) * matMask).coerceIn(0f, 1f)
                    val wetness = (BODY_BASE_WETNESS + (d?.wetness ?: 0f) * matMask).coerceIn(0f, 1f)
                    val detailAo = 1f - (1f - (d?.ao ?: 1f)) * matMask
                    val ao = (baseAo * detailAo).coerceIn(0.06f, 1f)
                    val pigment = (basePigment + (d?.pigment ?: 0f) * matMask).coerceIn(0f, 1f)

                    val vIdx = i * stride
                    data[vIdx] = px
                    data[vIdx + 1] = py
                    data[vIdx + 2] = finalPz
                    data[vIdx + 6] = mucosa
                    data[vIdx + 7] = wetness
                    data[vIdx + 8] = ao
                    data[vIdx + 9] = pigment
                }
            }
        } else {
            for (i in 0 until cache.count) {
                val vMask = cVMask[i]
                val matMask = cMatMask[i]
                val d = if (vMask > 1e-6f || matMask > 1e-6f) detailEvaluator.evaluate(baseXArr[i], baseYArr[i]) else null

                var px = cPx[i]
                var py = cPy[i]
                var finalPz = cBaseZ[i] + (d?.dz ?: 0f) * vMask
                val baseAo = cBaseAo[i]
                val basePigment = cBasePigment[i]

                if (hasGluteShift && baseYArr[i] < -0.34f) {
                    val gw = gluteElasticWeight(baseXArr[i], baseYArr[i], baseZArr[i])
                    if (gw > 0.002f) {
                        val side = if (baseXArr[i] >= 0f) 1f else -1f
                        val gx = if (side < 0f) lx else rx
                        val gy = if (side < 0f) ly else ry
                        val compressMag = (abs(gx) + abs(gy)).coerceIn(0f, 1.4f)
                        px += gx * 0.068f * gw
                        py += gy * 0.064f * gw
                        val gdz = (-0.015f * compressMag + 0.020f * (-gx * side)) * gw
                        finalPz = max(finalPz + gdz, mattressSurfaceZ(py) + 0.008f)
                    }
                }

                val mucosa = ((d?.mucosa ?: 0f) * matMask).coerceIn(0f, 1f)
                val wetness = (BODY_BASE_WETNESS + (d?.wetness ?: 0f) * matMask).coerceIn(0f, 1f)
                val detailAo = 1f - (1f - (d?.ao ?: 1f)) * matMask
                val ao = (baseAo * detailAo).coerceIn(0.06f, 1f)
                val pigment = (basePigment + (d?.pigment ?: 0f) * matMask).coerceIn(0f, 1f)

                val vIdx = i * stride
                data[vIdx] = px
                data[vIdx + 1] = py
                data[vIdx + 2] = finalPz
                data[vIdx + 6] = mucosa
                data[vIdx + 7] = wetness
                data[vIdx + 8] = ao
                data[vIdx + 9] = pigment
            }
        }

        computeNormals(data, cols, rows, false, false)

        val restSnap = cache.posedRestPosNorm
        val needOwnershipEval = !cache.hasOwnershipCache
        val fullW = cache.fullFrontThighHipW
        val sdfW = cache.sdfThighOwnershipHipW
        val cleanW = cache.cleanSdfOwnershipHipW
        val rawW = cache.rawSdfOwnershipW
        val coreW = cache.pelvicCoreProtectionW
        val gluteContW = cache.gluteContinuityHipW
        val gluteCoreW = cache.gluteContinuityCoreProtW
        val gluteBridgeW = cache.gluteBridgeOwnW
        val inferoGluteW = cache.inferomedialGluteHipW
        val inferoCoreW = cache.inferomedialCoreProtW
        val seamContW = cache.pelvicSeamContHipW
        val seamContCoreW = cache.pelvicSeamContCoreProtW
        val infGluteRecW = cache.infGluteReconcileHipW
        val infGluteRecCoreW = cache.infGluteReconcileCoreProtW
        val v64RefW = cache.v64RefinedHipW
        val v64RefCoreW = cache.v64RefinedCoreProtW
        val v65VolDx = cache.v65InfGluteVolDx
        val v65VolDy = cache.v65InfGluteVolDy
        val v65VolDz = cache.v65InfGluteVolDz
        val v65VolW = cache.v65InfGluteVolW
        val v66VolDx = cache.v66DistGluteVolDx
        val v66VolDy = cache.v66DistGluteVolDy
        val v66VolDz = cache.v66DistGluteVolDz
        val v66VolW = cache.v66DistGluteVolW

        // Fused parallel outer-skirt normal matching + rest snapshot + lazy ownership cache build
        BlossomParallelWorkers.parallelFor(cache.count, minChunk = 1024) { _, startI, endI ->
            val v65Tmp4 = if (needOwnershipEval) FloatArray(4) else null
            for (i in startI until endI) {
                val vIdx = i * stride
                val normalBlend = cNormBlend[i]
                if (normalBlend > 0.001f) {
                    var bnx = cBaseNx[i]
                    var bny = cBaseNy[i]
                    var bnz = cBaseNz[i]
                    if (hasGluteShift && baseYArr[i] < -0.34f) {
                        val gw = gluteElasticWeight(baseXArr[i], baseYArr[i], baseZArr[i])
                        if (gw > 0.002f) {
                            val side = if (baseXArr[i] >= 0f) 1f else -1f
                            val gx = if (side < 0f) lx else rx
                            val gy = if (side < 0f) ly else ry
                            bnx += gx * 0.08f * gw
                            bny += gy * 0.08f * gw
                            val bInvLen = 1f / sqrt(bnx * bnx + bny * bny + bnz * bnz).coerceAtLeast(1e-5f)
                            bnx *= bInvLen; bny *= bInvLen; bnz *= bInvLen
                        }
                    }
                    val invB = 1f - normalBlend
                    val mx = data[vIdx + 3] * invB + bnx * normalBlend
                    val my = data[vIdx + 4] * invB + bny * normalBlend
                    val mz = data[vIdx + 5] * invB + bnz * normalBlend
                    val len = sqrt(mx * mx + my * my + mz * mz)
                    if (len > 1e-5f) {
                        val invLen = 1f / len
                        data[vIdx + 3] = mx * invLen
                        data[vIdx + 4] = my * invLen
                        data[vIdx + 5] = mz * invLen
                    } else {
                        data[vIdx + 3] = bnx
                        data[vIdx + 4] = bny
                        data[vIdx + 5] = bnz
                    }
                }
                val dst = i * 6
                val rx = data[vIdx]
                val ry = data[vIdx + 1]
                val rz = data[vIdx + 2]
                val rnx = data[vIdx + 3]
                val rny = data[vIdx + 4]
                val rnz = data[vIdx + 5]
                restSnap[dst] = rx
                restSnap[dst + 1] = ry
                restSnap[dst + 2] = rz
                restSnap[dst + 3] = rnx
                restSnap[dst + 4] = rny
                restSnap[dst + 5] = rnz
                if (needOwnershipEval && v65Tmp4 != null) {
                    val fw = evaluateFullFrontThighHipWeight(rx, ry, rz)
                    val sw = evaluateSdfThighPelvisHipWeight(rx, ry, rz)
                    val cw = evaluateCleanSdfThighPelvisHipWeight(rx, ry, rz)
                    val gw = evaluateGlutealFemoralContinuityHipWeight(rx, ry, rz)
                    val iw = evaluateInferomedialGlutealHipWeight(rx, ry, rz)
                    val vw = evaluatePelvicSeamContinuityHipWeight(rx, ry, rz)
                    val rw = evaluateInferiorGlutealReconcileHipWeight(rx, ry, rz)
                    val r64 = evaluateV64RefinedHipWeight(rx, ry, rz, betaPerinealProportion)
                    fullW[i] = fw
                    sdfW[i] = sw
                    cleanW[i] = cw
                    gluteContW[i] = gw
                    inferoGluteW[i] = iw
                    seamContW[i] = vw
                    infGluteRecW[i] = rw
                    v64RefW[i] = r64
                    rawW[i] = evaluateRawSdfThighOwnership(rx, ry, rz)
                    coreW[i] = evaluateAnatomicalPelvicCoreProtection(rx, ry, rz)
                    gluteCoreW[i] = evaluateGlutealContinuityCoreProtection(rx, ry, rz)
                    gluteBridgeW[i] = evaluateGlutealFemoralBridgeOwnership(rx, ry, rz)
                    inferoCoreW[i] = evaluateInferomedialGlutealCoreProtection(rx, ry, rz)
                    seamContCoreW[i] = evaluatePelvicSeamContinuityCoreProtection(rx, ry, rz)
                    infGluteRecCoreW[i] = evaluateInferiorGlutealReconcileCoreProtection(rx, ry, rz)
                    v64RefCoreW[i] = evaluateV64RefinedCoreProtection(rx, ry, rz, betaPerinealProportion)
                    evaluateV65InferomedialGlutealVolumeDisplacement(
                        rx, ry, rz, rnx, rny, rnz, betaPerinealProportion, v65Tmp4
                    )
                    v65VolDx[i] = v65Tmp4[0]
                    v65VolDy[i] = v65Tmp4[1]
                    v65VolDz[i] = v65Tmp4[2]
                    v65VolW[i] = v65Tmp4[3]
                    evaluateV66DistributedGlutealVolumeDisplacement(
                        rx, ry, rz, rnx, rny, rnz, betaPerinealProportion, v65Tmp4
                    )
                    v66VolDx[i] = v65Tmp4[0]
                    v66VolDy[i] = v65Tmp4[1]
                    v66VolDz[i] = v65Tmp4[2]
                    v66VolW[i] = v65Tmp4[3]
                }
            }
        }
        cache.hasPosedRestSnapshot = true
        // The patch is built afresh: nothing of it is turned.
        cache.raiseTurned = false
        if (needOwnershipEval) {
            val edgeRs = cache.edgeR
            val hasSeam = cache.hasSeamMatch
            var activeCount = 0
            for (i in 0 until cache.count) {
                if (fullW[i] > 0.0001f || sdfW[i] > 0.0001f || cleanW[i] > 0.0001f ||
                    gluteContW[i] > 0.0001f || inferoGluteW[i] > 0.0001f || seamContW[i] > 0.0001f ||
                    infGluteRecW[i] > 0.0001f || v64RefW[i] > 0.0001f || v65VolW[i] > 0.0001f ||
                    v66VolW[i] > 0.0001f ||
                    (edgeRs[i] >= SEAM_A_MESH_POS_BLEND_START && hasSeam[i])
                ) {
                    activeCount++
                }
            }
            val activeIdx = IntArray(activeCount)
            var ak = 0
            for (i in 0 until cache.count) {
                if (fullW[i] > 0.0001f || sdfW[i] > 0.0001f || cleanW[i] > 0.0001f ||
                    gluteContW[i] > 0.0001f || inferoGluteW[i] > 0.0001f || seamContW[i] > 0.0001f ||
                    infGluteRecW[i] > 0.0001f || v64RefW[i] > 0.0001f || v65VolW[i] > 0.0001f ||
                    v66VolW[i] > 0.0001f ||
                    (edgeRs[i] >= SEAM_A_MESH_POS_BLEND_START && hasSeam[i])
                ) {
                    activeIdx[ak++] = i
                }
            }
            cache.activeHipVertIndices = activeIdx

            // v61.0–v64.0 Precompute compact active triangle/vertex lists for zero-allocation patch normals
            fun buildPatchNormalLists(hipW: FloatArray): Triple<IntArray, IntArray, FloatArray> {
                val ib = mesh.indexBuffer
                val triCount = mesh.indexCount / 3
                var nTriCount = 0
                for (t in 0 until triCount) {
                    val a = ib.get(t * 3).toInt() and 0xFFFF
                    val b = ib.get(t * 3 + 1).toInt() and 0xFFFF
                    val c = ib.get(t * 3 + 2).toInt() and 0xFFFF
                    if (hipW[a] > 0.005f || hipW[b] > 0.005f || hipW[c] > 0.005f) nTriCount++
                }
                val nTris = IntArray(nTriCount * 3)
                var nt = 0
                for (t in 0 until triCount) {
                    val a = ib.get(t * 3).toInt() and 0xFFFF
                    val b = ib.get(t * 3 + 1).toInt() and 0xFFFF
                    val c = ib.get(t * 3 + 2).toInt() and 0xFFFF
                    if (hipW[a] > 0.005f || hipW[b] > 0.005f || hipW[c] > 0.005f) {
                        nTris[nt++] = a
                        nTris[nt++] = b
                        nTris[nt++] = c
                    }
                }
                var nVertCount = 0
                for (i in 0 until cache.count) {
                    if (hipW[i] > 0.005f) nVertCount++
                }
                val nVerts = IntArray(nVertCount)
                val nBlend = FloatArray(nVertCount)
                var nv = 0
                for (i in 0 until cache.count) {
                    val wi = hipW[i]
                    if (wi > 0.005f) {
                        val rimLock = if (hasSeam[i] && edgeRs[i] >= SEAM_A_MESH_POS_BLEND_START) {
                            val rt = ((edgeRs[i] - SEAM_A_MESH_POS_BLEND_START) / (SEAM_A_MESH_POS_BLEND_END - SEAM_A_MESH_POS_BLEND_START)).coerceIn(0f, 1f)
                            rt * rt * rt * (rt * (rt * 6f - 15f) + 10f)
                        } else {
                            0f
                        }
                        nVerts[nv] = i
                        nBlend[nv] = (smoothStep(0.005f, 0.09f, wi) * 0.88f * (1f - 0.80f * rimLock)).coerceIn(0f, 1f)
                        nv++
                    }
                }
                return Triple(nTris, nVerts, nBlend)
            }
            val (iTris, iVerts, iBlend) = buildPatchNormalLists(inferoGluteW)
            cache.inferomedialNormalTris = iTris
            cache.inferomedialNormalVerts = iVerts
            cache.inferomedialNormalBlendW = iBlend
            val (sTris, sVerts, sBlend) = buildPatchNormalLists(seamContW)
            cache.pelvicSeamNormalTris = sTris
            cache.pelvicSeamNormalVerts = sVerts
            cache.pelvicSeamNormalBlendW = sBlend
            val (rTris, rVerts, rBlend) = buildPatchNormalLists(infGluteRecW)
            cache.infGluteReconcileNormalTris = rTris
            cache.infGluteReconcileNormalVerts = rVerts
            cache.infGluteReconcileNormalBlendW = rBlend
            val (v64Tris, v64Verts, v64Blend) = buildPatchNormalLists(v64RefW)
            cache.v64RefinedNormalTris = v64Tris
            cache.v64RefinedNormalVerts = v64Verts
            cache.v64RefinedNormalBlendW = v64Blend
            val v65CombinedW = FloatArray(cache.count) { idx -> max(v64RefW[idx], v65VolW[idx]) }
            val (v65Tris, v65Verts, v65Blend) = buildPatchNormalLists(v65CombinedW)
            cache.v65InfGluteVolNormalTris = v65Tris
            cache.v65InfGluteVolNormalVerts = v65Verts
            cache.v65InfGluteVolNormalBlendW = v65Blend
            val v66CombinedW = FloatArray(cache.count) { idx -> max(v64RefW[idx], v66VolW[idx]) }
            val (v66Tris, v66Verts, v66Blend) = buildPatchNormalLists(v66CombinedW)
            cache.v66DistGluteVolNormalTris = v66Tris
            cache.v66DistGluteVolNormalVerts = v66Verts
            cache.v66DistGluteVolNormalBlendW = v66Blend
            cache.hasOwnershipCache = true
        }

        if (commitPatch) {
            mesh.commitVertices()
        }
    }

    // -------------------------------------------------------------------------
    // LOCALIZED REVERSIBLE PELVIS/BUTTOCK/SEAM BETA CACHE (INSTANT 60 FPS TOGGLE)
    // -------------------------------------------------------------------------
    class PelvisBetaCache(
        val bodyVertIndices: IntArray,
        val baselineVertData: FloatArray,   // 8 floats/vert: x,y,z,nx,ny,nz,ao,pigment (exact backup!)
        val unrecessedPos: FloatArray,      // 3 floats/vert: exact SDF=0 position prior to collar recess
        val ovalR: FloatArray,
        val isAnteriorCollar: BooleanArray,
        val inButtockZone: BooleanArray,
        val smoothNeighborOffsets: IntArray, // CSR offsets (length = bodyVertIndices.size + 1) for un-recessed rim smoothing
        val smoothNeighborVerts: IntArray,   // Body vertex indices of 1-ring neighbors for Seam A rim smoothing
        val infGluteSmoothOffsets: IntArray = IntArray(0), // v63.0 CSR offsets for inferior buttock/cleft underside smoothing
        val infGluteSmoothVerts: IntArray = IntArray(0)
    )

    fun buildPelvisBetaCache(bodyMesh: DynamicGlMesh): PelvisBetaCache {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData
        val vCount = bodyMesh.vertexCount

        val idxBuf = IntArray(vCount)
        val ovalBuf = FloatArray(vCount)
        val antBuf = BooleanArray(vCount)
        val buttockBuf = BooleanArray(vCount)
        var count = 0

        for (i in 0 until vCount) {
            val base = i * stride
            val x = bData[base]
            val y = bData[base + 1]
            val z = bData[base + 2]
            val nz = bData[base + 5]
            val ax = abs(x)

            val rOval = evaluatePatchOvalR(x, y)
            val isAnt = z > -0.92f && nz > 0.04f && rOval < 1.30f
            val inButtock = y in -1.44f..0.26f && ax < 1.74f && z < 0.30f

            if (isAnt || inButtock) {
                idxBuf[count] = i
                ovalBuf[count] = rOval
                antBuf[count] = isAnt
                buttockBuf[count] = inButtock
                count++
            }
        }

        val indices = idxBuf.copyOf(count)
        val ovalR = ovalBuf.copyOf(count)
        val isAntCollar = antBuf.copyOf(count)
        val inButtock = buttockBuf.copyOf(count)
        val baseline = FloatArray(count * 8)
        val unrecessed = FloatArray(count * 3)

        val vertToCache = IntArray(vCount) { -1 }
        for (k in 0 until count) {
            vertToCache[indices[k]] = k
            val src = indices[k] * stride
            val x = bData[src]; val y = bData[src + 1]; val z = bData[src + 2]
            val nx = bData[src + 3]; val ny = bData[src + 4]; val nz = bData[src + 5]
            val ao = bData[src + 8]; val pig = bData[src + 9]

            val bOff = k * 8
            baseline[bOff] = x; baseline[bOff + 1] = y; baseline[bOff + 2] = z
            baseline[bOff + 3] = nx; baseline[bOff + 4] = ny; baseline[bOff + 5] = nz
            baseline[bOff + 6] = ao; baseline[bOff + 7] = pig

            var ux = x; var uy = y; var uz = z
            if (isAntCollar[k] && ovalR[k] < 0.94f && z > -0.85f && nz > 0.08f) {
                val oldRecess = 0.090f * (1f - smoothStep(0.76f, 0.94f, ovalR[k]))
                ux += nx * oldRecess
                uy += ny * oldRecess
                uz += nz * oldRecess
                // 2 Newton polish steps back onto baseline SDF=0
                for (it in 0 until 2) {
                    val d = evaluateBodySdf(ux, uy, uz)
                    if (abs(d) < 0.0003f) break
                    val n = evaluateBodyNormal(ux, uy, uz, eps = 0.014f)
                    val step = d.coerceIn(-0.04f, 0.04f)
                    ux -= n[0] * step; uy -= n[1] * step; uz -= n[2] * step
                }
            }
            val uOff = k * 3
            unrecessed[uOff] = ux; unrecessed[uOff + 1] = uy; unrecessed[uOff + 2] = uz
        }

        // Precompute 1-ring neighbors (excluding deeply recessed inner vertices) for anterior rim smoothing
        // AND v63.0 inferior buttock/cleft underside smoothing (reconciles coarse voxel facets under cleft).
        val maxDeg = 12
        val nbMat = IntArray(count * maxDeg)
        val nbDeg = IntArray(count)
        val igMat = IntArray(count * maxDeg)
        val igDeg = IntArray(count)
        val inInfGluteSmooth = BooleanArray(count)
        for (k in 0 until count) {
            if (!inButtock[k]) continue
            if (isAntCollar[k] && ovalR[k] < SEAM_A_BODY_SMOOTH_INNER) continue
            val uOff = k * 3
            val ux = unrecessed[uOff]; val uy = unrecessed[uOff + 1]; val uz = unrecessed[uOff + 2]
            if (uy in -1.36f..-0.78f && abs(ux) < 0.92f && uz in -0.94f..-0.16f) {
                inInfGluteSmooth[k] = true
            }
        }
        fun addNeighbor(cacheK: Int, nbBodyVert: Int) {
            val nbK = vertToCache[nbBodyVert]
            val nbRecessed = nbK >= 0 && isAntCollar[nbK] && ovalR[nbK] < SEAM_A_BODY_SMOOTH_INNER
            if (nbRecessed) return
            if (isAntCollar[cacheK] && ovalR[cacheK] >= SEAM_A_BODY_SMOOTH_INNER && ovalR[cacheK] < SEAM_A_BODY_SMOOTH_OUTER) {
                val deg = nbDeg[cacheK]
                val rowOff = cacheK * maxDeg
                var dup = false
                for (d in 0 until deg) {
                    if (nbMat[rowOff + d] == nbBodyVert) {
                        dup = true
                        break
                    }
                }
                if (!dup && deg < maxDeg) {
                    nbMat[rowOff + deg] = nbBodyVert
                    nbDeg[cacheK] = deg + 1
                }
            }
            if (inInfGluteSmooth[cacheK]) {
                val deg = igDeg[cacheK]
                val rowOff = cacheK * maxDeg
                var dup = false
                for (d in 0 until deg) {
                    if (igMat[rowOff + d] == nbBodyVert) {
                        dup = true
                        break
                    }
                }
                if (!dup && deg < maxDeg) {
                    igMat[rowOff + deg] = nbBodyVert
                    igDeg[cacheK] = deg + 1
                }
            }
        }
        val idxBufMesh = bodyMesh.indexBuffer.duplicate()
        val triCount = bodyMesh.indexCount / 3
        idxBufMesh.position(0)
        for (t in 0 until triCount) {
            val a = idxBufMesh.get().toInt() and 0xFFFF
            val b = idxBufMesh.get().toInt() and 0xFFFF
            val c = idxBufMesh.get().toInt() and 0xFFFF
            val ka = vertToCache[a]
            val kb = vertToCache[b]
            val kc = vertToCache[c]
            if (ka >= 0) { addNeighbor(ka, b); addNeighbor(ka, c) }
            if (kb >= 0) { addNeighbor(kb, a); addNeighbor(kb, c) }
            if (kc >= 0) { addNeighbor(kc, a); addNeighbor(kc, b) }
        }
        idxBufMesh.position(0)

        val nbOffsets = IntArray(count + 1)
        var totalNb = 0
        val igOffsets = IntArray(count + 1)
        var totalIg = 0
        for (k in 0 until count) {
            nbOffsets[k] = totalNb
            totalNb += nbDeg[k]
            igOffsets[k] = totalIg
            totalIg += igDeg[k]
        }
        nbOffsets[count] = totalNb
        igOffsets[count] = totalIg
        val nbVerts = IntArray(totalNb)
        val igVerts = IntArray(totalIg)
        for (k in 0 until count) {
            val deg = nbDeg[k]
            if (deg > 0) {
                System.arraycopy(nbMat, k * maxDeg, nbVerts, nbOffsets[k], deg)
            }
            val gDeg = igDeg[k]
            if (gDeg > 0) {
                System.arraycopy(igMat, k * maxDeg, igVerts, igOffsets[k], gDeg)
            }
        }

        return PelvisBetaCache(
            bodyVertIndices = indices,
            baselineVertData = baseline,
            unrecessedPos = unrecessed,
            ovalR = ovalR,
            isAnteriorCollar = isAntCollar,
            inButtockZone = inButtock,
            smoothNeighborOffsets = nbOffsets,
            smoothNeighborVerts = nbVerts,
            infGluteSmoothOffsets = igOffsets,
            infGluteSmoothVerts = igVerts
        )
    }

    /**
     * Applies any independent combination of the pelvis/buttock/seam Beta refinements cleanly and reversibly
     * to ONLY the pelvic/buttock/patch-seam region of Blossom's body mesh and vulva patch cache,
     * keeping legs, vulva design, and everything above the pelvis 100% untouched.
     * Restores the exact immutable baseline backup whenever all toggles are OFF.
     */
    fun applyPelvisBetaRefinements(
        bodyMesh: DynamicGlMesh,
        pelvisCache: PelvisBetaCache,
        legCache: LegSkinCache,
        gluteCache: GluteSkinCache,
        patchCache: BlossomVulvaPatchCache,
        baselinePatchCache: BlossomVulvaPatchCache,
        betaShortPerineum: Boolean,
        betaSoftButtockTable: Boolean,
        betaSmoothVulvaSeam: Boolean,
        betaBlendVulvaSeamColor: Boolean = false,
        betaInferiorGlutealReconcile: Boolean = false,
        betaPerinealProportion: Boolean = false
    ) {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData
        val indices = pelvisCache.bodyVertIndices
        val baseline = pelvisCache.baselineVertData
        val unrecessed = pelvisCache.unrecessedPos
        val ovalRs = pelvisCache.ovalR
        val isAnts = pelvisCache.isAnteriorCollar
        val inButtocks = pelvisCache.inButtockZone

        val bodyChanged = betaShortPerineum || betaSoftButtockTable || betaSmoothVulvaSeam || betaInferiorGlutealReconcile || betaPerinealProportion
        val sdfChanged = betaShortPerineum || betaSoftButtockTable || betaInferiorGlutealReconcile || betaPerinealProportion
        val anusCenterY = (if (betaShortPerineum) -0.782f else -0.86f) + (if (betaPerinealProportion) V64_PERINEAL_EXTRA_SHIFT_Y else 0f)
        val inPelvis = BooleanArray(bodyMesh.vertexCount)
        for (k in indices.indices) {
            inPelvis[indices[k]] = true
        }

        // 1. Update ONLY pelvic/buttock/collar vertices of blossomBodyMesh (parallelized)
        BlossomParallelWorkers.parallelFor(indices.size, minChunk = 256) { _, startK, endK ->
            for (k in startK until endK) {
                val dst = indices[k] * stride
                val bOff = k * 8
                val touchesButtock = sdfChanged && inButtocks[k]
                val touchesSeam = betaSmoothVulvaSeam && isAnts[k]
                if (!bodyChanged || (!touchesButtock && !touchesSeam)) {
                    bData[dst] = baseline[bOff]
                    bData[dst + 1] = baseline[bOff + 1]
                    bData[dst + 2] = baseline[bOff + 2]
                    bData[dst + 3] = baseline[bOff + 3]
                    bData[dst + 4] = baseline[bOff + 4]
                    bData[dst + 5] = baseline[bOff + 5]
                    bData[dst + 8] = baseline[bOff + 6]
                    bData[dst + 9] = baseline[bOff + 7]
                    continue
                }

                val uOff = k * 3
                var px = unrecessed[uOff]
                var py = unrecessed[uOff + 1]
                var pz = unrecessed[uOff + 2]
                var nx = baseline[bOff + 3]
                var ny = baseline[bOff + 4]
                var nz = baseline[bOff + 5]
                var ao = baseline[bOff + 6]
                var pig = baseline[bOff + 7]

                if (sdfChanged && inButtocks[k]) {
                    // Smooth damped projection onto toggled pelvic/buttock SDF
                    for (it in 0 until 4) {
                        val dVal = evaluateBodySdf(px, py, pz, betaShortPerineum, betaSoftButtockTable, betaInferiorGlutealReconcile, betaPerinealProportion)
                        if (abs(dVal) < 0.0004f) break
                        val norm = evaluateBodyNormal(px, py, pz, eps = 0.015f, betaShortPerineum, betaSoftButtockTable, betaInferiorGlutealReconcile, betaPerinealProportion)
                        val step = dVal.coerceIn(-0.07f, 0.07f)
                        px -= norm[0] * step
                        py -= norm[1] * step
                        pz -= norm[2] * step
                    }
                    val finalNorm = evaluateBodyNormal(px, py, pz, eps = 0.014f, betaShortPerineum, betaSoftButtockTable, betaInferiorGlutealReconcile, betaPerinealProportion)
                    nx = finalNorm[0]; ny = finalNorm[1]; nz = finalNorm[2]
                    val mat = evaluateBodyMaterial(px, py, pz, nx, ny, nz, betaShortPerineum, betaSoftButtockTable, betaPerinealProportion)
                    ao = mat.first; pig = mat.second
                }

                if (isAnts[k]) {
                    val rOval = ovalRs[k]
                    val nzRecessFade = smoothStep(0.14f, 0.36f, nz)
                    if (betaSmoothVulvaSeam) {
                        // Seam A: Pull inner recess strictly inside [0.70..0.84] AND fade smoothly to 0 as nz -> 0.14
                        // so EVERY body triangle touching the outer rim (edgeR >= 0.86) OR crossing vBodyBindHole.w == 0.04
                        // below the anus has all 3 vertices 100% un-recessed on SDF=0!
                        val baseRecess = if (rOval < SEAM_A_COLLAR_RECESS_END) {
                            SEAM_A_COLLAR_RECESS_DEPTH * (1f - quinticStep(SEAM_A_COLLAR_RECESS_START, SEAM_A_COLLAR_RECESS_END, rOval))
                        } else 0f
                        val perianalClear = if (rOval < SEAM_A_COLLAR_RECESS_END && abs(px) < 0.22f && py < -0.64f) {
                            val ovalFade = 1f - quinticStep(0.74f, SEAM_A_COLLAR_RECESS_END, rOval)
                            SEAM_A_PERIANAL_RECESS_DEPTH * ovalFade *
                                exp(-((px / 0.13f).let { it * it } + ((py - anusCenterY) / 0.12f).let { it * it }))
                        } else 0f
                        val recess = max(baseRecess, perianalClear) * nzRecessFade
                        if (recess > 1e-5f) {
                            px -= nx * recess; py -= ny * recess; pz -= nz * recess
                        } else if (!sdfChanged && rOval < SEAM_A_BODY_SMOOTH_OUTER) {
                            val dVal = evaluateBodySdf(px, py, pz)
                            if (abs(dVal) > 0.0002f) {
                                val step = dVal.coerceIn(-0.02f, 0.02f)
                                px -= nx * step; py -= ny * step; pz -= nz * step
                            }
                            val n = evaluateBodyNormal(px, py, pz, eps = 0.014f)
                            nx = n[0]; ny = n[1]; nz = n[2]
                            val mat = evaluateBodyMaterial(px, py, pz, nx, ny, nz)
                            ao = mat.first; pig = mat.second
                        }
                    } else if (rOval < 0.94f && baseline[bOff + 2] > -0.85f && baseline[bOff + 5] > 0.08f) {
                        val recess = 0.090f * (1f - smoothStep(0.76f, 0.94f, rOval)) * nzRecessFade
                        px -= nx * recess; py -= ny * recess; pz -= nz * recess
                    }
                }

                bData[dst] = px
                bData[dst + 1] = py
                bData[dst + 2] = pz
                bData[dst + 3] = nx
                bData[dst + 4] = ny
                bData[dst + 5] = nz
                bData[dst + 8] = ao
                bData[dst + 9] = pig
            }
        }

        // 1B. Seam A (Geometry) + v63.0 Inferior Gluteal Underside: local Laplacian smoothing + exact SDF=0 projection
        // passes (runs ONLY on toggle change, zero per-frame cost!).
        if (betaSmoothVulvaSeam || betaInferiorGlutealReconcile) {
            val tmpX = FloatArray(indices.size)
            val tmpY = FloatArray(indices.size)
            val tmpZ = FloatArray(indices.size)
            val touched = BooleanArray(indices.size)
            // Lookup tables so any 1-ring boundary neighbor outside pelvisCache is ALWAYS read
            // from its immutable unposed rest buffer (never from live posed leg/glute bData!).
            val legIdxMap = IntArray(bodyMesh.vertexCount) { -1 }
            val legIdxRef = legCache.bodyVertIndices
            val legBaseRef = legCache.bodyBasePosNorm
            for (li in legIdxRef.indices) {
                legIdxMap[legIdxRef[li]] = li
            }
            val gluteIdxMap = IntArray(bodyMesh.vertexCount) { -1 }
            val gluteIdxRef = gluteCache.bodyVertIndices
            val gluteRestRef = gluteCache.bodyRestPosNorm
            for (gi in gluteIdxRef.indices) {
                gluteIdxMap[gluteIdxRef[gi]] = gi
            }

            if (betaSmoothVulvaSeam) {
                val nbOffsets = pelvisCache.smoothNeighborOffsets
                val nbVerts = pelvisCache.smoothNeighborVerts
                repeat(SEAM_A_BODY_SMOOTH_PASSES) {
                    BlossomParallelWorkers.parallelFor(indices.size, minChunk = 256) { _, startK, endK ->
                        for (k in startK until endK) {
                            val start = nbOffsets[k]
                            val end = nbOffsets[k + 1]
                            if (end <= start) {
                                touched[k] = false
                                continue
                            }
                            val rOval = ovalRs[k]
                            val inRamp = quinticStep(SEAM_A_BODY_SMOOTH_INNER, 0.90f, rOval)
                            val outRamp = 1f - quinticStep(SEAM_A_BODY_SMOOTH_FADE_START, SEAM_A_BODY_SMOOTH_OUTER, rOval)
                            val w = SEAM_A_BODY_SMOOTH_LAMBDA * inRamp * outRamp
                            if (w < 1e-4f) {
                                touched[k] = false
                                continue
                            }
                            var sx = 0f; var sy = 0f; var sz = 0f
                            for (e in start until end) {
                                val nbVert = nbVerts[e]
                                if (inPelvis[nbVert]) {
                                    val nbOff = nbVert * stride
                                    sx += bData[nbOff]
                                    sy += bData[nbOff + 1]
                                    sz += bData[nbOff + 2]
                                } else {
                                    val lSlot = legIdxMap[nbVert]
                                    if (lSlot >= 0) {
                                        val off = lSlot * 6
                                        sx += legBaseRef[off]
                                        sy += legBaseRef[off + 1]
                                        sz += legBaseRef[off + 2]
                                    } else {
                                        val gSlot = gluteIdxMap[nbVert]
                                        if (gSlot >= 0) {
                                            val off = gSlot * 6
                                            sx += gluteRestRef[off]
                                            sy += gluteRestRef[off + 1]
                                            sz += gluteRestRef[off + 2]
                                        } else {
                                            val nbOff = nbVert * stride
                                            sx += bData[nbOff]
                                            sy += bData[nbOff + 1]
                                            sz += bData[nbOff + 2]
                                        }
                                    }
                                }
                            }
                            val invDeg = 1f / (end - start)
                            val dst = indices[k] * stride
                            var px = bData[dst] * (1f - w) + (sx * invDeg) * w
                            var py = bData[dst + 1] * (1f - w) + (sy * invDeg) * w
                            var pz = bData[dst + 2] * (1f - w) + (sz * invDeg) * w

                            // Project smoothly back onto exact SDF=0 isosurface
                            for (it in 0 until 2) {
                                val dVal = evaluateBodySdf(px, py, pz, betaShortPerineum, betaSoftButtockTable, betaInferiorGlutealReconcile, betaPerinealProportion)
                                if (abs(dVal) < 0.0002f) break
                                val nrm = evaluateBodyNormal(px, py, pz, eps = 0.014f, betaShortPerineum, betaSoftButtockTable, betaInferiorGlutealReconcile, betaPerinealProportion)
                                val step = dVal.coerceIn(-0.04f, 0.04f)
                                px -= nrm[0] * step; py -= nrm[1] * step; pz -= nrm[2] * step
                            }
                            tmpX[k] = px; tmpY[k] = py; tmpZ[k] = pz
                            touched[k] = true
                        }
                    }
                    BlossomParallelWorkers.parallelFor(indices.size, minChunk = 256) { _, startK, endK ->
                        for (k in startK until endK) {
                            if (!touched[k]) continue
                            val dst = indices[k] * stride
                            val px = tmpX[k]; val py = tmpY[k]; val pz = tmpZ[k]
                            val nrm = evaluateBodyNormal(px, py, pz, eps = 0.014f, betaShortPerineum, betaSoftButtockTable, betaInferiorGlutealReconcile, betaPerinealProportion)
                            val mat = evaluateBodyMaterial(px, py, pz, nrm[0], nrm[1], nrm[2], betaShortPerineum, betaSoftButtockTable, betaPerinealProportion)
                            bData[dst] = px
                            bData[dst + 1] = py
                            bData[dst + 2] = pz
                            bData[dst + 3] = nrm[0]
                            bData[dst + 4] = nrm[1]
                            bData[dst + 5] = nrm[2]
                            bData[dst + 8] = mat.first
                            bData[dst + 9] = mat.second
                        }
                    }
                }
            }

            // v63.0 Two tangential Laplacian + SDF=0 projection passes on the inferior buttock/cleft underside
            // to smooth coarse polygonal Surface Nets facets below the anus without touching the anterior vulva!
            if (betaInferiorGlutealReconcile && pelvisCache.infGluteSmoothOffsets.size == indices.size + 1) {
                val igOffsets = pelvisCache.infGluteSmoothOffsets
                val igVerts = pelvisCache.infGluteSmoothVerts
                repeat(2) {
                    BlossomParallelWorkers.parallelFor(indices.size, minChunk = 256) { _, startK, endK ->
                        for (k in startK until endK) {
                            val start = igOffsets[k]
                            val end = igOffsets[k + 1]
                            if (end <= start) {
                                touched[k] = false
                                continue
                            }
                            val dst = indices[k] * stride
                            val cx = bData[dst]; val cy = bData[dst + 1]; val cz = bData[dst + 2]
                            val yRamp = smoothStep(-0.78f, -0.92f, cy) * (1f - smoothStep(-1.22f, -1.36f, cy))
                            val xRamp = 1f - smoothStep(0.62f, 0.90f, abs(cx))
                            val zRamp = smoothStep(-0.18f, -0.34f, cz) * (1f - smoothStep(-0.78f, -0.94f, cz))
                            val w = 0.38f * yRamp * xRamp * zRamp
                            if (w < 1e-4f) {
                                touched[k] = false
                                continue
                            }
                            var sx = 0f; var sy = 0f; var sz = 0f
                            for (e in start until end) {
                                val nbVert = igVerts[e]
                                if (inPelvis[nbVert]) {
                                    val nbOff = nbVert * stride
                                    sx += bData[nbOff]; sy += bData[nbOff + 1]; sz += bData[nbOff + 2]
                                } else {
                                    val lSlot = legIdxMap[nbVert]
                                    if (lSlot >= 0) {
                                        val off = lSlot * 6
                                        sx += legBaseRef[off]; sy += legBaseRef[off + 1]; sz += legBaseRef[off + 2]
                                    } else {
                                        val nbOff = nbVert * stride
                                        sx += bData[nbOff]; sy += bData[nbOff + 1]; sz += bData[nbOff + 2]
                                    }
                                }
                            }
                            val invDeg = 1f / (end - start)
                            var px = cx * (1f - w) + (sx * invDeg) * w
                            var py = cy * (1f - w) + (sy * invDeg) * w
                            var pz = cz * (1f - w) + (sz * invDeg) * w
                            for (it in 0 until 2) {
                                val dVal = evaluateBodySdf(px, py, pz, betaShortPerineum, betaSoftButtockTable, true, betaPerinealProportion)
                                if (abs(dVal) < 0.0002f) break
                                val nrm = evaluateBodyNormal(px, py, pz, eps = 0.014f, betaShortPerineum, betaSoftButtockTable, true, betaPerinealProportion)
                                val step = dVal.coerceIn(-0.04f, 0.04f)
                                px -= nrm[0] * step; py -= nrm[1] * step; pz -= nrm[2] * step
                            }
                            tmpX[k] = px; tmpY[k] = py; tmpZ[k] = pz
                            touched[k] = true
                        }
                    }
                    BlossomParallelWorkers.parallelFor(indices.size, minChunk = 256) { _, startK, endK ->
                        for (k in startK until endK) {
                            if (!touched[k]) continue
                            val dst = indices[k] * stride
                            val px = tmpX[k]; val py = tmpY[k]; val pz = tmpZ[k]
                            val nrm = evaluateBodyNormal(px, py, pz, eps = 0.014f, betaShortPerineum, betaSoftButtockTable, true, betaPerinealProportion)
                            val mat = evaluateBodyMaterial(px, py, pz, nrm[0], nrm[1], nrm[2], betaShortPerineum, betaSoftButtockTable, betaPerinealProportion)
                            bData[dst] = px; bData[dst + 1] = py; bData[dst + 2] = pz
                            bData[dst + 3] = nrm[0]; bData[dst + 4] = nrm[1]; bData[dst + 5] = nrm[2]
                            bData[dst + 8] = mat.first; bData[dst + 9] = mat.second
                        }
                    }
                }
            }
        }

        // Sync ONLY vertices actually owned by pelvisCache (freshly written in unposed rest state!)
        // into glute & leg skin caches. NEVER copy non-pelvis vertices from bData, because bData holds
        // live posed leg/glute positions whenever Blossom's legs or buttocks are posed during a toggle!
        val gluteIdx = gluteCache.bodyVertIndices
        val gluteRest = gluteCache.bodyRestPosNorm
        for (k in gluteIdx.indices) {
            val vIdx = gluteIdx[k]
            if (!inPelvis[vIdx]) continue
            val src = vIdx * stride
            val dst = k * 6
            gluteRest[dst] = bData[src]; gluteRest[dst + 1] = bData[src + 1]; gluteRest[dst + 2] = bData[src + 2]
            gluteRest[dst + 3] = bData[src + 3]; gluteRest[dst + 4] = bData[src + 4]; gluteRest[dst + 5] = bData[src + 5]
        }
        val legIdx = legCache.bodyVertIndices
        val legBase = legCache.bodyBasePosNorm
        val legFullW = legCache.bodyIkFullFrontThighHipW
        val legSdfW = legCache.bodyIkSdfThighOwnershipHipW
        val legCleanSdfW = legCache.bodyIkCleanSdfOwnershipHipW
        val legRawSdfW = legCache.bodyRawSdfOwnershipW
        val legCoreProtW = legCache.bodyPelvicCoreProtectionW
        val legGluteContW = legCache.bodyIkGluteContinuityHipW
        val legGluteCoreProtW = legCache.bodyGluteContinuityCoreProtW
        val legGluteBridgeOwnW = legCache.bodyGluteBridgeOwnW
        val legInferoGluteW = legCache.bodyIkInferomedialGluteHipW
        val legInferoCoreProtW = legCache.bodyInferomedialCoreProtW
        val legSeamContW = legCache.bodyIkPelvicSeamContHipW
        val legSeamContCoreProtW = legCache.bodyPelvicSeamContCoreProtW
        val legInfGluteRecW = legCache.bodyIkInfGluteReconcileHipW
        val legInfGluteRecCoreProtW = legCache.bodyInfGluteReconcileCoreProtW
        val legV64RefW = legCache.bodyIkV64RefinedHipW
        val legV64RefCoreProtW = legCache.bodyV64RefinedCoreProtW
        val legV65VolDx = legCache.bodyV65InfGluteVolDx
        val legV65VolDy = legCache.bodyV65InfGluteVolDy
        val legV65VolDz = legCache.bodyV65InfGluteVolDz
        val legV65VolW = legCache.bodyV65InfGluteVolW
        val legV66VolDx = legCache.bodyV66DistGluteVolDx
        val legV66VolDy = legCache.bodyV66DistGluteVolDy
        val legV66VolDz = legCache.bodyV66DistGluteVolDz
        val legV66VolW = legCache.bodyV66DistGluteVolW
        val legV65Tmp4 = FloatArray(4)
        val legFullHFem = legCache.bodyIkFullFrontThighHFem
        val fdxF = KNEE_BIND_AX - HIP_FULL_FRONT_AX
        val fdyF = KNEE_BIND_Y - HIP_FULL_FRONT_Y
        val fdzF = KNEE_BIND_Z - HIP_FULL_FRONT_Z
        val fLenF2 = fdxF * fdxF + fdyF * fdyF + fdzF * fdzF
        for (k in legIdx.indices) {
            val vIdx = legIdx[k]
            if (!inPelvis[vIdx]) continue
            val src = vIdx * stride
            val dst = k * 6
            val lx = bData[src]; val ly = bData[src + 1]; val lz = bData[src + 2]
            legBase[dst] = lx; legBase[dst + 1] = ly; legBase[dst + 2] = lz
            legBase[dst + 3] = bData[src + 3]; legBase[dst + 4] = bData[src + 4]; legBase[dst + 5] = bData[src + 5]
            // Keep full-front-thigh, v57/v58 SDF ownership, v60–v64 continuity weights strictly in sync with rest pelvis!
            legFullW[k] = evaluateFullFrontThighHipWeight(lx, ly, lz)
            if (legSdfW.isNotEmpty()) {
                legSdfW[k] = evaluateSdfThighPelvisHipWeight(lx, ly, lz)
            }
            if (legCleanSdfW.isNotEmpty()) {
                legCleanSdfW[k] = evaluateCleanSdfThighPelvisHipWeight(lx, ly, lz)
            }
            if (legRawSdfW.isNotEmpty()) {
                legRawSdfW[k] = evaluateRawSdfThighOwnership(lx, ly, lz)
            }
            if (legCoreProtW.isNotEmpty()) {
                legCoreProtW[k] = evaluateAnatomicalPelvicCoreProtection(lx, ly, lz)
            }
            if (legGluteContW.isNotEmpty()) {
                legGluteContW[k] = evaluateGlutealFemoralContinuityHipWeight(lx, ly, lz)
            }
            if (legGluteCoreProtW.isNotEmpty()) {
                legGluteCoreProtW[k] = evaluateGlutealContinuityCoreProtection(lx, ly, lz)
            }
            if (legGluteBridgeOwnW.isNotEmpty()) {
                legGluteBridgeOwnW[k] = evaluateGlutealFemoralBridgeOwnership(lx, ly, lz)
            }
            if (legInferoGluteW.isNotEmpty()) {
                legInferoGluteW[k] = evaluateInferomedialGlutealHipWeight(lx, ly, lz)
            }
            if (legInferoCoreProtW.isNotEmpty()) {
                legInferoCoreProtW[k] = evaluateInferomedialGlutealCoreProtection(lx, ly, lz)
            }
            if (legSeamContW.isNotEmpty()) {
                legSeamContW[k] = evaluatePelvicSeamContinuityHipWeight(lx, ly, lz)
            }
            if (legSeamContCoreProtW.isNotEmpty()) {
                legSeamContCoreProtW[k] = evaluatePelvicSeamContinuityCoreProtection(lx, ly, lz)
            }
            if (legInfGluteRecW.isNotEmpty()) {
                legInfGluteRecW[k] = evaluateInferiorGlutealReconcileHipWeight(lx, ly, lz)
            }
            if (legInfGluteRecCoreProtW.isNotEmpty()) {
                legInfGluteRecCoreProtW[k] = evaluateInferiorGlutealReconcileCoreProtection(lx, ly, lz)
            }
            if (legV64RefW.isNotEmpty()) {
                legV64RefW[k] = evaluateV64RefinedHipWeight(lx, ly, lz, betaPerinealProportion)
            }
            if (legV64RefCoreProtW.isNotEmpty()) {
                legV64RefCoreProtW[k] = evaluateV64RefinedCoreProtection(lx, ly, lz, betaPerinealProportion)
            }
            if (legV65VolW.isNotEmpty()) {
                evaluateV65InferomedialGlutealVolumeDisplacement(
                    lx, ly, lz, bData[src + 3], bData[src + 4], bData[src + 5], betaPerinealProportion, legV65Tmp4
                )
                legV65VolDx[k] = legV65Tmp4[0]
                legV65VolDy[k] = legV65Tmp4[1]
                legV65VolDz[k] = legV65Tmp4[2]
                legV65VolW[k] = legV65Tmp4[3]
            }
            if (legV66VolW.isNotEmpty()) {
                evaluateV66DistributedGlutealVolumeDisplacement(
                    lx, ly, lz, bData[src + 3], bData[src + 4], bData[src + 5], betaPerinealProportion, legV65Tmp4
                )
                legV66VolDx[k] = legV65Tmp4[0]
                legV66VolDy[k] = legV65Tmp4[1]
                legV66VolDz[k] = legV65Tmp4[2]
                legV66VolW[k] = legV65Tmp4[3]
            }
            legFullHFem[k] = ((abs(lx) - HIP_FULL_FRONT_AX) * fdxF + (ly - HIP_FULL_FRONT_Y) * fdyF + (lz - HIP_FULL_FRONT_Z) * fdzF) / fLenF2
        }

        BlossomLegIkRig.invalidateDiagTopologyCache(legCache)
        bodyMesh.commitVertices()

        // 2. Refresh vulva patch base cache (instant copy when OFF, localized lower-region resample when SDF changed)
        patchCache.copyFrom(baselinePatchCache)
        if (sdfChanged) {
            BlossomParallelWorkers.parallelFor(patchCache.count, minChunk = 512) { _, startI, endI ->
                for (i in startI until endI) {
                    val py = patchCache.baseY[i]
                    if (py < 0.24f) {
                        val sample = sampleBodySurfacePoint(
                            x = patchCache.baseX[i],
                            y = py,
                            betaShortPerineum = betaShortPerineum,
                            betaSoftButtockTable = betaSoftButtockTable,
                            betaInferiorGlutealReconcile = betaInferiorGlutealReconcile,
                            betaPerinealProportion = betaPerinealProportion
                        )
                        patchCache.baseZ[i] = sample.z
                        patchCache.baseNx[i] = sample.nx
                        patchCache.baseNy[i] = sample.ny
                        patchCache.baseNz[i] = sample.nz
                        patchCache.baseAo[i] = sample.ao
                        patchCache.basePigment[i] = sample.pigment
                    }
                }
            }
        }

        // 3. Always refresh persistent 3D barycentric body-triangle seam attachments against current rest bodyMesh
        // so both Seam A/B rest matching AND v51.0 deformed Seam D reconstruction stay exact for every Beta combo!
        populateVulvaPatchSeamTargets(bodyMesh, patchCache)
        patchCache.hasOwnershipCache = false
        patchCache.cachedStaticBlendKey = -1
    }

    /**
     * Exact 3D Möller–Trumbore normal-ray intersection + closest-triangle barycentric fallback against
     * the actual rendered anterior seam-collar triangles of [bodyMesh] for every outer patch vertex
     * (`edgeR >= SEAM_TARGET_MIN_EDGE_R`). Stores both rest-space seam targets AND persistent
     * `(seamTriA/B/C, seamBaryA/B/C)` attachments so posed leg + glute deformations reconstruct
     * exact Seam D positions & normals directly from the deformed body mesh!
     */
    internal fun populateVulvaPatchSeamTargets(
        bodyMesh: DynamicGlMesh,
        patchCache: BlossomVulvaPatchCache
    ) {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData
        val idxBuf = bodyMesh.indexBuffer.duplicate()
        val triCount = bodyMesh.indexCount / 3

        val boxMinX = -PATCH_RX - 0.18f
        val boxMaxX = PATCH_RX + 0.18f
        val boxMinY = PATCH_CENTER_Y - PATCH_RY - 0.18f
        val boxMaxY = PATCH_CENTER_Y + PATCH_RY + 0.18f

        val triA = IntArray(triCount)
        val triB = IntArray(triCount)
        val triC = IntArray(triCount)
        val triMinX = FloatArray(triCount)
        val triMaxX = FloatArray(triCount)
        val triMinY = FloatArray(triCount)
        val triMaxY = FloatArray(triCount)
        val triMinZ = FloatArray(triCount)
        val triMaxZ = FloatArray(triCount)
        var selCount = 0

        idxBuf.position(0)
        for (t in 0 until triCount) {
            val a = idxBuf.get().toInt() and 0xFFFF
            val b = idxBuf.get().toInt() and 0xFFFF
            val c = idxBuf.get().toInt() and 0xFFFF

            val ao = a * stride; val bo = b * stride; val co = c * stride
            val az = bData[ao + 2]; val bz = bData[bo + 2]; val cz = bData[co + 2]
            if (az < -1.05f && bz < -1.05f && cz < -1.05f) continue
            val anz = bData[ao + 5]; val bnz = bData[bo + 5]; val cnz = bData[co + 5]
            if (anz + bnz + cnz < SEAM_TRI_MIN_NZ_SUM) continue

            val ax = bData[ao]; val ay = bData[ao + 1]
            val bx = bData[bo]; val by = bData[bo + 1]
            val cx = bData[co]; val cy = bData[co + 1]

            val minX = min(ax, min(bx, cx))
            val maxX = max(ax, max(bx, cx))
            val minY = min(ay, min(by, cy))
            val maxY = max(ay, max(by, cy))
            if (maxX < boxMinX || minX > boxMaxX || maxY < boxMinY || minY > boxMaxY) continue

            triA[selCount] = a; triB[selCount] = b; triC[selCount] = c
            triMinX[selCount] = minX - 0.06f
            triMaxX[selCount] = maxX + 0.06f
            triMinY[selCount] = minY - 0.06f
            triMaxY[selCount] = maxY + 0.06f
            triMinZ[selCount] = min(az, min(bz, cz)) - 0.08f
            triMaxZ[selCount] = max(az, max(bz, cz)) + 0.08f
            selCount++
        }
        idxBuf.position(0)

        // Lightweight 8x8 spatial hash over patch XY footprint for sub-millisecond toggle latency
        val gridN = 8
        val invSpanX = gridN / (boxMaxX - boxMinX)
        val invSpanY = gridN / (boxMaxY - boxMinY)
        val cellCounts = IntArray(gridN * gridN)
        for (t in 0 until selCount) {
            val ix0 = ((triMinX[t] - boxMinX) * invSpanX).toInt().coerceIn(0, gridN - 1)
            val ix1 = ((triMaxX[t] - boxMinX) * invSpanX).toInt().coerceIn(0, gridN - 1)
            val iy0 = ((triMinY[t] - boxMinY) * invSpanY).toInt().coerceIn(0, gridN - 1)
            val iy1 = ((triMaxY[t] - boxMinY) * invSpanY).toInt().coerceIn(0, gridN - 1)
            for (iy in iy0..iy1) {
                val rowOff = iy * gridN
                for (ix in ix0..ix1) cellCounts[rowOff + ix]++
            }
        }
        val cellOffsets = IntArray(gridN * gridN + 1)
        var totalRefs = 0
        for (c in 0 until gridN * gridN) {
            cellOffsets[c] = totalRefs
            totalRefs += cellCounts[c]
            cellCounts[c] = 0
        }
        cellOffsets[gridN * gridN] = totalRefs
        val cellTris = IntArray(totalRefs)
        for (t in 0 until selCount) {
            val ix0 = ((triMinX[t] - boxMinX) * invSpanX).toInt().coerceIn(0, gridN - 1)
            val ix1 = ((triMaxX[t] - boxMinX) * invSpanX).toInt().coerceIn(0, gridN - 1)
            val iy0 = ((triMinY[t] - boxMinY) * invSpanY).toInt().coerceIn(0, gridN - 1)
            val iy1 = ((triMaxY[t] - boxMinY) * invSpanY).toInt().coerceIn(0, gridN - 1)
            for (iy in iy0..iy1) {
                val rowOff = iy * gridN
                for (ix in ix0..ix1) {
                    val cell = rowOff + ix
                    cellTris[cellOffsets[cell] + cellCounts[cell]++] = t
                }
            }
        }

        BlossomParallelWorkers.parallelFor(patchCache.count, minChunk = 512) { _, startI, endI ->
            val baryOut = FloatArray(3)
            for (i in startI until endI) {
                val edgeR = patchCache.edgeR[i]
                if (edgeR < SEAM_TARGET_MIN_EDGE_R) {
                    patchCache.hasSeamMatch[i] = false
                    continue
                }
                val ox = patchCache.baseX[i]
                val oy = patchCache.baseY[i]
                val oz = patchCache.baseZ[i]
                val dx = patchCache.baseNx[i]
                val dy = patchCache.baseNy[i]
                val dz = patchCache.baseNz[i]

                val ix = ((ox - boxMinX) * invSpanX).toInt().coerceIn(0, gridN - 1)
                val iy = ((oy - boxMinY) * invSpanY).toInt().coerceIn(0, gridN - 1)
                val cell = iy * gridN + ix
                val cStart = cellOffsets[cell]
                val cEnd = cellOffsets[cell + 1]

                var bestRayAbsT = Float.POSITIVE_INFINITY
                var rayFound = false
                var bestX = ox; var bestY = oy; var bestZ = oz
                var bestNx = dx; var bestNy = dy; var bestNz = dz
                var bestAo = patchCache.baseAo[i]; var bestPig = patchCache.basePigment[i]
                var bestTriA = 0; var bestTriB = 0; var bestTriC = 0
                var bestW0 = 1f; var bestW1 = 0f; var bestW2 = 0f

                // Pass 1: Exact Möller–Trumbore ray-triangle intersection along surface normal D
                for (ci in cStart until cEnd) {
                    val t = cellTris[ci]
                    if (ox < triMinX[t] || ox > triMaxX[t] || oy < triMinY[t] || oy > triMaxY[t] || oz < triMinZ[t] || oz > triMaxZ[t]) continue

                    val ao = triA[t] * stride
                    val bo = triB[t] * stride
                    val co = triC[t] * stride
                    val x0 = bData[ao]; val y0 = bData[ao + 1]; val z0 = bData[ao + 2]
                    val e1x = bData[bo] - x0; val e1y = bData[bo + 1] - y0; val e1z = bData[bo + 2] - z0
                    val e2x = bData[co] - x0; val e2y = bData[co + 1] - y0; val e2z = bData[co + 2] - z0

                    val pvx = dy * e2z - dz * e2y
                    val pvy = dz * e2x - dx * e2z
                    val pvz = dx * e2y - dy * e2x
                    val det = e1x * pvx + e1y * pvy + e1z * pvz
                    if (abs(det) < 1e-7f) continue

                    val invDet = 1f / det
                    val tvx = ox - x0; val tvy = oy - y0; val tvz = oz - z0
                    val u = (tvx * pvx + tvy * pvy + tvz * pvz) * invDet
                    if (u < -0.02f || u > 1.02f) continue

                    val qvx = tvy * e1z - tvz * e1y
                    val qvy = tvz * e1x - tvx * e1z
                    val qvz = tvx * e1y - tvy * e1x
                    val v = (dx * qvx + dy * qvy + dz * qvz) * invDet
                    val w = 1f - u - v
                    if (v < -0.02f || w < -0.02f) continue

                    val rayT = (e2x * qvx + e2y * qvy + e2z * qvz) * invDet
                    val absT = abs(rayT)
                    if (absT < SEAM_RAY_MAX_DIST && absT < bestRayAbsT) {
                        val cu = u.coerceIn(0f, 1f)
                        val cv = v.coerceIn(0f, 1f)
                        val cw = w.coerceIn(0f, 1f)
                        val wSum = (cu + cv + cw).coerceAtLeast(1e-6f)
                        val nw0 = cw / wSum; val nw1 = cu / wSum; val nw2 = cv / wSum

                        bestRayAbsT = absT
                        bestTriA = triA[t]; bestTriB = triB[t]; bestTriC = triC[t]
                        bestW0 = nw0; bestW1 = nw1; bestW2 = nw2
                        bestX = nw0 * x0 + nw1 * bData[bo] + nw2 * bData[co]
                        bestY = nw0 * y0 + nw1 * bData[bo + 1] + nw2 * bData[co + 1]
                        bestZ = nw0 * z0 + nw1 * bData[bo + 2] + nw2 * bData[co + 2]
                        var tnx = nw0 * bData[ao + 3] + nw1 * bData[bo + 3] + nw2 * bData[co + 3]
                        var tny = nw0 * bData[ao + 4] + nw1 * bData[bo + 4] + nw2 * bData[co + 4]
                        var tnz = nw0 * bData[ao + 5] + nw1 * bData[bo + 5] + nw2 * bData[co + 5]
                        val nLen = sqrt(tnx * tnx + tny * tny + tnz * tnz).coerceAtLeast(1e-5f)
                        tnx /= nLen; tny /= nLen; tnz /= nLen
                        bestNx = tnx; bestNy = tny; bestNz = tnz
                        bestAo = nw0 * bData[ao + 8] + nw1 * bData[bo + 8] + nw2 * bData[co + 8]
                        bestPig = nw0 * bData[ao + 9] + nw1 * bData[bo + 9] + nw2 * bData[co + 9]
                        rayFound = true
                    }
                }

                // Pass 2: Guaranteed closest-triangle 3D barycentric projection fallback (0% dropouts on steep rims!)
                if (!rayFound) {
                    var bestDistSq = Float.POSITIVE_INFINITY
                    val useCell = cEnd > cStart
                    val iterCount = if (useCell) cEnd - cStart else selCount
                    for (k in 0 until iterCount) {
                        val t = if (useCell) cellTris[cStart + k] else k
                        val ao = triA[t] * stride
                        val bo = triB[t] * stride
                        val co = triC[t] * stride
                        val distSq = closestPointOnTriangleBarycentric(
                            ox, oy, oz,
                            bData[ao], bData[ao + 1], bData[ao + 2],
                            bData[bo], bData[bo + 1], bData[bo + 2],
                            bData[co], bData[co + 1], bData[co + 2],
                            baryOut
                        )
                        if (distSq < bestDistSq) {
                            bestDistSq = distSq
                            val nw0 = baryOut[0]; val nw1 = baryOut[1]; val nw2 = baryOut[2]
                            bestTriA = triA[t]; bestTriB = triB[t]; bestTriC = triC[t]
                            bestW0 = nw0; bestW1 = nw1; bestW2 = nw2
                            bestX = nw0 * bData[ao] + nw1 * bData[bo] + nw2 * bData[co]
                            bestY = nw0 * bData[ao + 1] + nw1 * bData[bo + 1] + nw2 * bData[co + 1]
                            bestZ = nw0 * bData[ao + 2] + nw1 * bData[bo + 2] + nw2 * bData[co + 2]
                            var tnx = nw0 * bData[ao + 3] + nw1 * bData[bo + 3] + nw2 * bData[co + 3]
                            var tny = nw0 * bData[ao + 4] + nw1 * bData[bo + 4] + nw2 * bData[co + 4]
                            var tnz = nw0 * bData[ao + 5] + nw1 * bData[bo + 5] + nw2 * bData[co + 5]
                            val nLen = sqrt(tnx * tnx + tny * tny + tnz * tnz).coerceAtLeast(1e-5f)
                            tnx /= nLen; tny /= nLen; tnz /= nLen
                            bestNx = tnx; bestNy = tny; bestNz = tnz
                            bestAo = nw0 * bData[ao + 8] + nw1 * bData[bo + 8] + nw2 * bData[co + 8]
                            bestPig = nw0 * bData[ao + 9] + nw1 * bData[bo + 9] + nw2 * bData[co + 9]
                            rayFound = true
                        }
                    }
                }

                if (rayFound) {
                    patchCache.seamMeshX[i] = bestX
                    patchCache.seamMeshY[i] = bestY
                    patchCache.seamMeshZ[i] = bestZ
                    patchCache.seamMeshNx[i] = bestNx
                    patchCache.seamMeshNy[i] = bestNy
                    patchCache.seamMeshNz[i] = bestNz
                    patchCache.seamMeshAo[i] = bestAo
                    patchCache.seamMeshPigment[i] = bestPig
                    patchCache.seamTriA[i] = bestTriA
                    patchCache.seamTriB[i] = bestTriB
                    patchCache.seamTriC[i] = bestTriC
                    patchCache.seamBaryA[i] = bestW0
                    patchCache.seamBaryB[i] = bestW1
                    patchCache.seamBaryC[i] = bestW2
                    patchCache.hasSeamMatch[i] = true
                } else {
                    patchCache.hasSeamMatch[i] = false
                }
            }
        }
    }

    /**
     * Exact closest point on 3D triangle (A, B, C) to point P; writes normalized barycentric weights
     * (wA, wB, wC) into [baryOut] and returns squared Euclidean distance.
     */
    private fun closestPointOnTriangleBarycentric(
        px: Float, py: Float, pz: Float,
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        cx: Float, cy: Float, cz: Float,
        baryOut: FloatArray
    ): Float {
        val abx = bx - ax; val aby = by - ay; val abz = bz - az
        val acx = cx - ax; val acy = cy - ay; val acz = cz - az
        val apx = px - ax; val apy = py - ay; val apz = pz - az

        val d1 = abx * apx + aby * apy + abz * apz
        val d2 = acx * apx + acy * apy + acz * apz
        if (d1 <= 0f && d2 <= 0f) {
            baryOut[0] = 1f; baryOut[1] = 0f; baryOut[2] = 0f
            return apx * apx + apy * apy + apz * apz
        }

        val bpx = px - bx; val bpy = py - by; val bpz = pz - bz
        val d3 = abx * bpx + aby * bpy + abz * bpz
        val d4 = acx * bpx + acy * bpy + acz * bpz
        if (d3 >= 0f && d4 <= d3) {
            baryOut[0] = 0f; baryOut[1] = 1f; baryOut[2] = 0f
            return bpx * bpx + bpy * bpy + bpz * bpz
        }

        val vc = d1 * d4 - d3 * d2
        if (vc <= 0f && d1 >= 0f && d3 <= 0f) {
            val v = d1 / (d1 - d3).coerceAtLeast(1e-8f)
            baryOut[0] = 1f - v; baryOut[1] = v; baryOut[2] = 0f
            val qx = ax + abx * v - px; val qy = ay + aby * v - py; val qz = az + abz * v - pz
            return qx * qx + qy * qy + qz * qz
        }

        val cpx = px - cx; val cpy = py - cy; val cpz = pz - cz
        val d5 = abx * cpx + aby * cpy + abz * cpz
        val d6 = acx * cpx + acy * cpy + acz * cpz
        if (d6 >= 0f && d5 <= d6) {
            baryOut[0] = 0f; baryOut[1] = 0f; baryOut[2] = 1f
            return cpx * cpx + cpy * cpy + cpz * cpz
        }

        val vb = d5 * d2 - d1 * d6
        if (vb <= 0f && d2 >= 0f && d6 <= 0f) {
            val w = d2 / (d2 - d6).coerceAtLeast(1e-8f)
            baryOut[0] = 1f - w; baryOut[1] = 0f; baryOut[2] = w
            val qx = ax + acx * w - px; val qy = ay + acy * w - py; val qz = az + acz * w - pz
            return qx * qx + qy * qy + qz * qz
        }

        val va = d3 * d6 - d5 * d4
        if (va <= 0f && (d4 - d3) >= 0f && (d5 - d6) >= 0f) {
            val w = (d4 - d3) / ((d4 - d3) + (d5 - d6)).coerceAtLeast(1e-8f)
            baryOut[0] = 0f; baryOut[1] = 1f - w; baryOut[2] = w
            val qx = bx + (cx - bx) * w - px; val qy = by + (cy - by) * w - py; val qz = bz + (cz - bz) * w - pz
            return qx * qx + qy * qy + qz * qz
        }

        val denom = 1f / (va + vb + vc).coerceAtLeast(1e-8f)
        val v = vb * denom
        val w = vc * denom
        val u = 1f - v - w
        baryOut[0] = u; baryOut[1] = v; baryOut[2] = w
        val qx = ax + abx * v + acx * w - px
        val qy = ay + aby * v + acy * w - py
        val qz = az + abz * v + acz * w - pz
        return qx * qx + qy * qy + qz * qz
    }

    // -------------------------------------------------------------------------
    // 60 FPS HIP-SOCKET ARTICULATED LEG-SPREAD SKINNING (BODY + TOES + TOENAILS)
    // -------------------------------------------------------------------------
    // Single shared bind-leg joint definition (+X half-space; mirrored in -X for left leg).
    // v34.0 proportions: fixed hip/ankle/heel, total length (6.5525), and original +Z knee bend plane,
    // with femur:shin = 1.10 (L1 = 3.4322, L2 = 3.1202) consumed identically by SDF, skinning, 2-bone IK,
    // touch hit testing, and dynamic kneecap shader shading!
    const val HIP_PIVOT_AX = 1.12f
    const val HIP_PIVOT_Y = 0.26f
    const val HIP_PIVOT_Z = -0.22f
    /** No leg reaches higher than this (the femur's sphere at the hip pivot tops out at 0.98): the body SDF's leg skip. */
    private const val LEG_SKIP_TOP_Y = 1.10f

    // v46.0 Beta ("Natural upper-thigh hip pivot"): anatomical hip-socket pivot positioned directly
    // behind the oblique inguinal crease / hip-bone junction so legs swing from the real hip-bone
    // instead of forming a secondary lower pivot bulge below the groin. Strictly gated behind Beta ON.
    const val HIP_UPPER_PIVOT_AX = 1.12f
    const val HIP_UPPER_PIVOT_Y = 0.80f
    const val HIP_UPPER_PIVOT_Z = -0.20f

    // v48.0 Beta ("Full front-thigh hip mobility"): true anatomical medial acetabulum hip-socket
    // pivot (~57% of pelvic half-width, behind the inguinal ligament) so both inner and outer upper
    // thighs swing cleanly together when legs close shut or spread wide. Strictly gated behind Beta ON.
    const val HIP_FULL_FRONT_AX = 0.94f
    const val HIP_FULL_FRONT_Y = 0.72f
    const val HIP_FULL_FRONT_Z = -0.20f

    const val KNEE_BIND_AX = 1.88425f
    const val KNEE_BIND_Y = -2.51391f
    const val KNEE_BIND_Z = 1.65127f

    const val ANKLE_BIND_AX = 1.68f
    const val ANKLE_BIND_Y = -4.24f
    const val ANKLE_BIND_Z = -0.94f

    const val HEEL_BIND_AX = 1.68f
    const val HEEL_BIND_Y = -4.06f

    const val MAX_LEG_SPREAD_RAD = 0.25f
    const val MANUAL_MIN_LEG_SPREAD = -0.88f
    const val PEAK_MIN_LEG_SPREAD = -1.00f

    // Precomputed compile-time constant bone frames & neck anchors hoisted out of evaluateBodySdf / armDistance
    private const val FEM_DX = KNEE_BIND_AX - HIP_PIVOT_AX
    private const val FEM_DY = KNEE_BIND_Y - HIP_PIVOT_Y
    private const val FEM_DZ = KNEE_BIND_Z - HIP_PIVOT_Z
    private const val FEM_LEN2 = FEM_DX * FEM_DX + FEM_DY * FEM_DY + FEM_DZ * FEM_DZ
    private val FEM_LEN = sqrt(FEM_LEN2).coerceAtLeast(1e-5f)
    private val FEM_UFX = FEM_DX / FEM_LEN
    private val FEM_UFY = FEM_DY / FEM_LEN
    private val FEM_UFZ = FEM_DZ / FEM_LEN
    private val FEM_UBACK_X: Float
    private val FEM_UBACK_Y: Float
    private val FEM_UBACK_Z: Float
    private val FEM_ULAT_X: Float
    private val FEM_ULAT_Y: Float
    private val FEM_ULAT_Z: Float

    private const val TIB_DX = ANKLE_BIND_AX - KNEE_BIND_AX
    private const val TIB_DY = ANKLE_BIND_Y - KNEE_BIND_Y
    private const val TIB_DZ = ANKLE_BIND_Z - KNEE_BIND_Z
    private const val TIB_LEN2 = TIB_DX * TIB_DX + TIB_DY * TIB_DY + TIB_DZ * TIB_DZ
    private val TIB_LEN = sqrt(TIB_LEN2).coerceAtLeast(1e-5f)
    private val PAT_TENDON_X1 = KNEE_BIND_AX + (TIB_DX / TIB_LEN) * 0.52f
    private val PAT_TENDON_Y1 = KNEE_BIND_Y + (TIB_DY / TIB_LEN) * 0.52f - 0.04f
    private val PAT_TENDON_Z1 = KNEE_BIND_Z + (TIB_DZ / TIB_LEN) * 0.52f + 0.255f
    private val TIB_SAG_LEN = sqrt(TIB_DY * TIB_DY + TIB_DZ * TIB_DZ).coerceAtLeast(1e-5f)
    private val TIB_POST_Y = -TIB_DZ / TIB_SAG_LEN
    private val TIB_POST_Z = TIB_DY / TIB_SAG_LEN

    private val Z_NECK_BASE_CONST = mattressSurfaceZ(4.86f) + 0.58f
    private val Z_NECK_TOP_CONST = mattressSurfaceZ(5.78f) + 0.80f

    private val ARM_UA_DX = BlossomArmIkRig.ELBOW_AX - BlossomArmIkRig.SHOULDER_AX
    private val ARM_UA_DY = BlossomArmIkRig.ELBOW_Y - BlossomArmIkRig.SHOULDER_Y
    private val ARM_UA_DZ = BlossomArmIkRig.ELBOW_Z - BlossomArmIkRig.SHOULDER_Z
    private val ARM_UA_LEN2 = ARM_UA_DX * ARM_UA_DX + ARM_UA_DY * ARM_UA_DY + ARM_UA_DZ * ARM_UA_DZ
    private val ARM_UA_SLOPE_X = ARM_UA_DX / ARM_UA_DY
    private val ARM_UA_SLOPE_Z = ARM_UA_DZ / ARM_UA_DY

    private val ARM_FA_DX = BlossomArmIkRig.WRIST_AX - BlossomArmIkRig.ELBOW_AX
    private val ARM_FA_DY = BlossomArmIkRig.WRIST_Y - BlossomArmIkRig.ELBOW_Y
    private val ARM_FA_DZ = BlossomArmIkRig.WRIST_Z - BlossomArmIkRig.ELBOW_Z
    private val ARM_FA_LEN2 = ARM_FA_DX * ARM_FA_DX + ARM_FA_DY * ARM_FA_DY + ARM_FA_DZ * ARM_FA_DZ
    private val ARM_FA_SLOPE_X = ARM_FA_DX / ARM_FA_DY
    private val ARM_FA_SLOPE_Z = ARM_FA_DZ / ARM_FA_DY

    init {
        val rawBackX = FEM_UFX * FEM_UFZ
        val rawBackY = FEM_UFY * FEM_UFZ
        val rawBackZ = FEM_UFZ * FEM_UFZ - 1f
        val rawBackLen = sqrt(rawBackX * rawBackX + rawBackY * rawBackY + rawBackZ * rawBackZ).coerceAtLeast(1e-5f)
        FEM_UBACK_X = rawBackX / rawBackLen
        FEM_UBACK_Y = rawBackY / rawBackLen
        FEM_UBACK_Z = rawBackZ / rawBackLen
        val rawLatX = FEM_UFY * FEM_UBACK_Z - FEM_UFZ * FEM_UBACK_Y
        val rawLatY = FEM_UFZ * FEM_UBACK_X - FEM_UFX * FEM_UBACK_Z
        val rawLatZ = FEM_UFX * FEM_UBACK_Y - FEM_UFY * FEM_UBACK_X
        val rawLatLen = sqrt(rawLatX * rawLatX + rawLatY * rawLatY + rawLatZ * rawLatZ).coerceAtLeast(1e-5f)
        FEM_ULAT_X = rawLatX / rawLatLen
        FEM_ULAT_Y = rawLatY / rawLatLen
        FEM_ULAT_Z = rawLatZ / rawLatLen
    }

    /**
     * Shared v48.0 C1-smooth upper-thigh + inner-thigh skinning weight evaluated IDENTICALLY on both
     * `blossomBodyMesh` and the peripheral outer skin skirt of `blossomVulvaPatchMesh`.
     *
     * Shrinks the stationary pelvic anchor from the oversized `0.64 x 1.02` patch oval directly down
     * to the true anatomical groin crease / labia majora / mons / perineum / anus contour so:
     *  - Labia majora, labia minora, clitoral hood/glans, vestibule, mons/pubic hair, perineum, and
     *    anus stay 100% stationary (`w == 0`) with ZERO drift or clipping.
     *  - The ENTIRE upper-inner and upper-front thigh moves continuously with the femur in both
     *    wide spreads and closed-shut squeezes, with ZERO Seam D gap and ZERO triangle foldover.
     */
    internal fun evaluateFullFrontThighHipWeight(x: Float, y: Float, z: Float): Float {
        if (y > 1.42f) return 0f
        val ax = abs(x)
        if (isRestingHandOrDistalForearm(ax, y, z)) return 0f
        if (y > 0.44f && evaluateArmVsTorsoWeight(x, y, z) > 0.001f) return 0f

        // Anatomical groin-crease half-width tightly framing outer labia majora & mons above
        // y = -0.36f, tapering smoothly inward below the posterior labial commissure to protect
        // the narrow perineum & anus (|x| <= 0.20f) while freeing the inner-upper thigh beside them.
        val groinT = ((y + 0.66f) / 1.54f).coerceIn(0f, 1f)
        val groinLineX = 0.35f + 0.19f * groinT * groinT + 0.04f * groinT
        val belowLabia = smoothStep(-0.36f, -0.74f, y)
        val baseAnchorRx = groinLineX * (1f - belowLabia) + 0.20f * belowLabia

        // Strictly C1-smooth, bounded-gradient lateral ramp (v51.0): keeps crisp v48 anterior
        // front-thigh mobility while widening smoothly along the inferior-posterior inner thigh
        // where hip lever arm is longest so dx'/dx stays strictly positive at full -1.00 peak adduction.
        val postInferiorEase = belowLabia * smoothStep(0.52f, 0.05f, z)
        val lateralSpan = 0.70f + 0.28f * postInferiorEase
        val lateralT = ((ax - baseAnchorRx) / lateralSpan).coerceIn(0f, 1f)
        val lateralGuard = lateralT * lateralT * (3f - 2f * lateralT)

        // Below the anus, smoothly release inner-posterior thigh tissue via C1 probabilistic union
        // (a + b - a*b) instead of a C0 max() cliff, keeping |x| <= 0.18 strictly stationary.
        val belowAnusFree = smoothStep(-1.02f, -1.66f, y) * smoothStep(0.18f, 0.86f, ax)
        val pelvicAnchorGuard = lateralGuard + belowAnusFree * (1f - lateralGuard)

        // Oblique anatomical inguinal crease from beside mons (+0.46) up to iliac hip-bone (+1.14)
        val fullYInguinal = 0.46f + 0.68f * smoothStep(0.50f, 1.68f, ax)
        val upperPelvisGuard = smoothStep(fullYInguinal + 0.30f, fullYInguinal - 0.30f, y)

        // Gentle C1 posterior buttock mattress ease over a wide vertical ramp (no vertical shear cliff!)
        val postButtockAnchor = smoothStep(-0.48f, -0.86f, z) *
            smoothStep(-1.28f, -0.44f, y) *
            (1f - smoothStep(0.95f, 1.56f, ax))
        val buttockMul = 1f - 0.36f * postButtockAnchor

        val upperW = upperPelvisGuard * pelvicAnchorGuard * buttockMul
        val lowerLimbFull = smoothStep(-1.26f, -2.02f, y)
        val w = (upperW + lowerLimbFull * (1f - upperW)).coerceIn(0f, 1f)
        return if (w > 0.001f) w else 0f
    }

    /**
     * Allocation-free exact SDF competition `dUpperLeg - dPelvis` mirroring [evaluateBodySdf] in the
     * pelvic/gluteal/proximal-thigh region (`ax = abs(x)`). Negative values indicate femur, glute-hamstring
     * bridge, or proximal adductor-root ownership; positive values indicate torso/pelvis/glute-cheek ownership.
     */
    internal fun evaluatePelvisVsUpperLegSdfDiff(ax: Float, y: Float, z: Float): Float {
        val yc = y.coerceIn(-1.04f, 4.98f)
        val rxTorso = torsoRxAt(yc)
        val matY = mattressSurfaceZ(yc)
        val upperFill = smoothStep(0.62f, 3.20f, yc)
        val perinealRollZ = -0.34f * smoothStep(-0.34f, -1.04f, yc)
        val thoraxSettle = -0.14f * smoothStep(3.35f, 4.92f, yc)
        val zSpine = (matY + 0.56f) + 0.14f * upperFill + perinealRollZ + thoraxSettle
        val lowerBellyFull = 0.18f * exp(-((yc - 1.38f) / 0.86f).let { it * it })
        val waistDepthDip = -0.045f * exp(-((yc - 2.48f) / 0.56f).let { it * it })
        val thoraxArchDepth = 0.175f * exp(-((yc - 3.68f) / 0.88f).let { it * it })
        val upperChestTaper = -0.22f * smoothStep(4.08f, 4.98f, yc)
        val pelvicDepthTaper = 1f - 0.30f * smoothStep(-0.30f, -1.04f, yc)
        val rzTorso = ((0.62f + lowerBellyFull + waistDepthDip + thoraxArchDepth + upperChestTaper) * pelvicDepthTaper).coerceAtLeast(0.32f)

        val capR = 0.16f
        val patchOvalR = sqrt((ax / PATCH_RX).let { it * it } + ((y - PATCH_CENTER_Y) / PATCH_RY).let { it * it })
        val outsidePatchRim = max(smoothStep(1.04f, 1.24f, patchOvalR), smoothStep(-0.74f, -0.94f, z))
        val postBackFactor = smoothStep(-0.52f, -0.98f, z) * outsidePatchRim
        val postCapLift = smoothStep(-0.38f, -1.00f, y) * postBackFactor
        val latArchLift = 0.36f * smoothStep(0.42f, 1.02f, ax) * smoothStep(-0.62f, -0.92f, z) * outsidePatchRim
        val bottomCapTuck = 0.19f * smoothStep(-0.46f, -0.70f, z) * (1f - 0.20f * smoothStep(0.45f, 0.90f, ax))
        val zSpineEff = zSpine + 0.24f * postCapLift
        val rzTorsoEff = (rzTorso * (1f - 0.52f * postCapLift)).coerceAtLeast(0.16f)
        val yTorsoMin = -1.04f + latArchLift + bottomCapTuck + 0.28f * postBackFactor
        val dRadTorso = sdEllipse2D(ax, z - zSpineEff, (rxTorso - capR).coerceAtLeast(0.14f), (rzTorsoEff - capR).coerceAtLeast(0.08f))
        val dyTorso = max(y - 4.98f, yTorsoMin - y)
        val dTorso = sqrt(max(dRadTorso, 0f).let { it * it } + max(dyTorso, 0f).let { it * it }) +
            min(max(dRadTorso, dyTorso), 0f) - capR

        val dGlute = sdEllipsoid(
            px = ax - 0.78f,
            py = y - (-0.46f),
            pz = z - (-0.59f),
            rx = 0.86f,
            ry = 0.56f,
            rz = 0.52f
        )
        val cleftMask = smoothStep(-0.42f, -0.88f, y) * (1f - smoothStep(0.16f, 0.42f, z + 0.42f))
        val cleftIndent = 0.095f * exp(-((ax / 0.105f).let { it * it })) * cleftMask
        val dPelvis = smin(dTorso, dGlute, 0.36f) + cleftIndent

        val dFemur = thighDistance(ax, y, z)
        val dGluteBridge = glutealBridgeDistance(ax, y, z)
        val dAdductorRoot = sdCapsule(ax, y, z, 0.64f, -1.00f, -0.44f, 1.18f, -1.32f, 0.08f, 0.27f, 0.25f)
        val dUpperLeg = smin(smin(dFemur, dGluteBridge, 0.36f), dAdductorRoot, 0.28f)
        return dUpperLeg - dPelvis
    }

    /**
     * v57.0 Geometry-aware SDF thigh-vs-pelvis ownership weight (analogous to [evaluateArmVsTorsoWeight]).
     *
     * Derives smooth C1 femoral ownership directly from the relative 3D SDF contributions of
     * `dUpperLeg` (`dFemur + dGluteBridge + dAdductorRoot`) vs `dPelvis` (`dTorso + dGlute`), resolving
     * the excessive pelvic pinning caused by [evaluateFullFrontThighHipWeight]'s wide `0.70..0.98`
     * horizontal-X ramp on proximal medial thigh & adductor-root vertices while strictly preserving
     * central pelvic core anchoring (vulva/labia/clitoris/mons/perineum/anus == 0.0), posterior
     * buttock stability, lateral hip mobility, and foldover-free C1 gradients across all poses.
     */
    private fun c1BoundedRamp(t: Float, a0: Float = 0.12f, a1: Float = 0.24f): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        val slope = 1f / (1f - 0.5f * (a0 + a1))
        return when {
            t < a0 -> slope * (t * t) / (2f * a0)
            t > 1f - a1 -> {
                val u = 1f - t
                1f - slope * (u * u) / (2f * a1)
            }
            else -> slope * (t - 0.5f * a0)
        }
    }

    internal fun evaluateSdfThighPelvisHipWeight(x: Float, y: Float, z: Float): Float {
        if (y > 1.42f) return 0f
        val ax = abs(x)
        if (isRestingHandOrDistalForearm(ax, y, z)) return 0f
        if (y > 0.44f && evaluateArmVsTorsoWeight(x, y, z) > 0.001f) return 0f

        // 1. Strict anatomical pelvic-core boundary identical to v51.0: vulva, labia majora/minora,
        //    clitoris, vestibule, mons pubis, perineum, and anus remain strictly stationary (w == 0).
        val groinT = ((y + 0.66f) / 1.54f).coerceIn(0f, 1f)
        val groinLineX = 0.35f + 0.19f * groinT * groinT + 0.04f * groinT
        val belowLabia = smoothStep(-0.36f, -0.74f, y)
        val baseAnchorRx = groinLineX * (1f - belowLabia) + 0.20f * belowLabia
        val coreClear = (ax - baseAnchorRx).coerceAtLeast(0f)

        val basePostEase = belowLabia * smoothStep(0.52f, 0.05f, z)
        val baseLateralT = (coreClear / (0.70f + 0.28f * basePostEase)).coerceIn(0f, 1f)
        val baseLateralGuard = baseLateralT * baseLateralT * (3f - 2f * baseLateralT)

        // 2. 3D SDF competitive ownership (dUpperLeg - dPelvis): smoothly tightens the medial
        //    transition span where 3D SDF geometry is femur/adductor-dominant (dUpperLeg < dPelvis),
        //    paired with a C1 bounded-slope ramp (max derivative ~1.25 vs cubic smoothstep's 1.50).
        //    Preserves exact v51.0 core-border behavior (coreClear <= 0.03 -> 0.00000 core drift)
        //    and eases smoothly in the deep inferior-posterior crease (y < -0.78, z < +0.28) so
        //    both adduction (dx'/dx) and hip extension (dz'/dz) remain strictly fold-free.
        val coreFade = smoothStep(0.03f, 0.14f, coreClear)
        val lateralGuard = if (coreFade > 1e-4f) {
            val sdfDiff = evaluatePelvisVsUpperLegSdfDiff(ax, y, z)
            val sdfBandT = ((0.24f - sdfDiff) / 1.32f).coerceIn(0f, 1f)
            val sdfOwn = sdfBandT * sdfBandT * (3f - 2f * sdfBandT)
            val postInferiorEase = belowLabia * smoothStep(0.76f, -0.34f, z)
            val infExtGuard = smoothStep(-0.76f, -1.28f, y)
            val baseSpan = 0.62f + 0.28f * postInferiorEase + 0.08f * infExtGuard
            val sdfShorten = 0.28f * (1f - 0.50f * infExtGuard) * sdfOwn
            val effSpan = baseSpan * (1f - sdfShorten)
            val sdfLateral = c1BoundedRamp(coreClear / effSpan, a0 = 0.14f, a1 = 0.26f)
            baseLateralGuard + (sdfLateral - baseLateralGuard).coerceAtLeast(0f) * coreFade
        } else {
            baseLateralGuard
        }

        val belowAnusFree = smoothStep(-1.02f, -1.66f, y) * smoothStep(0.20f, 0.86f, ax)
        val pelvicAnchorGuard = lateralGuard + belowAnusFree * (1f - lateralGuard)

        // 3. Oblique anatomical inguinal crease from beside mons (+0.46) up to iliac crest (+1.14)
        val fullYInguinal = 0.46f + 0.68f * smoothStep(0.50f, 1.68f, ax)
        val upperPelvisGuard = smoothStep(fullYInguinal + 0.30f, fullYInguinal - 0.30f, y)

        // 4. Gentle C1 posterior buttock-on-mattress ease
        val postButtockAnchor = smoothStep(-0.48f, -0.86f, z) *
            smoothStep(-1.28f, -0.44f, y) *
            (1f - smoothStep(0.95f, 1.56f, ax))
        val buttockMul = 1f - 0.36f * postButtockAnchor

        val upperW = upperPelvisGuard * pelvicAnchorGuard * buttockMul
        val lowerLimbFull = smoothStep(-1.26f, -2.02f, y)
        val w = (upperW + lowerLimbFull * (1f - upperW)).coerceIn(0f, 1f)
        return if (w > 0.001f) w else 0f
    }

    /**
     * v58.0 Pure raw 3D SDF thigh-vs-pelvis ownership field (`0.0` = pelvis/torso/glute, `1.0` = femur/
     * glute-bridge/adductor-root, `0.5` = exact `dUpperLeg == dPelvis` isosurface), completely free of
     * any legacy `groinLineX`/`belowLabia`/`baseAnchorRx` coordinate masks.
     */
    internal fun evaluateRawSdfThighOwnership(x: Float, y: Float, z: Float): Float {
        if (y > 1.56f) return 0f
        val ax = abs(x)
        if (isRestingHandOrDistalForearm(ax, y, z)) return 0f
        if (y > 0.44f && evaluateArmVsTorsoWeight(x, y, z) > 0.001f) return 0f
        val sdfDiff = evaluatePelvisVsUpperLegSdfDiff(ax, y, z)
        val raw = smoothStep(0.45f, -0.45f, sdfDiff)
        // Lower-limb continuity floor below mid-thigh so knee, shin, ankle & foot stay strictly 1.0
        val lowerLimbFull = smoothStep(-1.52f, -2.28f, y)
        return (raw + lowerLimbFull * (1f - raw)).coerceIn(0f, 1f)
    }

    /**
     * v58.0 Signed distance (in world units) outside the narrow stationary anatomical pelvic core:
     *  - `<= 0` strictly inside the protected core (mons pubis, clitoris, labia majora/minora,
     *    vestibule, perineum, anus, medial gluteal cleft, and lower abdomen above the oblique
     *    inguinal ligament).
     *  - `> 0` Euclidean clearance outside the core boundary into the proximal thigh.
     *
     * Uses a single C1-smooth tapered midline capsule (`y = -0.88` anus to `y = +0.42` mons) smoothly
     * joined (`smin`) with the straight oblique inguinal ligament plane — eliminating the legacy
     * `groinLineX`/`belowLabia`/`baseAnchorRx` step transitions and vertical X-walls.
     */
    internal fun evaluateAnatomicalPelvicCoreSignedDist(ax: Float, y: Float, z: Float): Float {
        // Tapered midline anatomical core capsule: anus/gluteal cleft (r=0.275 at y=-0.96) -> labia majora
        // (r=0.365 at y=0.00) -> mons base (r=0.420 at y=+0.42). Below y=-0.96 the capsule closes
        // in a smooth semicircle directly underneath the anus, freeing the inner thigh cleanly while
        // preventing posterior cleft foldover and guaranteeing strict zero core drift.
        val tCore = ((y + 0.96f) / 1.38f).coerceIn(0f, 1f)
        val cy = -0.96f + 1.38f * tCore
        val rCore = 0.275f + 0.100f * tCore + 0.045f * tCore * tCore
        val dyCore = y - cy
        val dMidCore = sqrt(ax * ax + dyCore * dyCore) - rCore

        // Straight oblique inguinal ligament plane running from pubic tubercle (ax=0.38, y=+0.38)
        // up to outer iliac hip crest (ax=1.65, y=+1.09); normalized by 1/sqrt(1 + 0.56^2) = 0.873.
        val yInguinal = 0.38f + 0.56f * (ax - 0.38f).coerceAtLeast(0f)
        val dBelowInguinal = (yInguinal - y) * 0.873f

        // Smooth union of protected regions (= smin of signed clearances outside each protected region)
        // rounds the mons-to-inguinal corner cleanly with zero Cartesian L-kink.
        return smin(dMidCore, dBelowInguinal, 0.18f)
    }

    /**
     * v58.0 Diagnostic & architectural pelvic-core protection mask (`1.0` = strictly stationary
     * anatomical pelvic core/torso, `0.0` = unprotected femoral region).
     */
    internal fun evaluateAnatomicalPelvicCoreProtection(x: Float, y: Float, z: Float): Float {
        if (y > 1.50f) return 1f
        val ax = abs(x)
        if (isRestingHandOrDistalForearm(ax, y, z)) return 1f
        if (y > 0.44f && evaluateArmVsTorsoWeight(x, y, z) > 0.001f) return 1f
        val sCore = evaluateAnatomicalPelvicCoreSignedDist(ax, y, z)
        return (1f - smoothStep(0.0f, 0.18f, sCore)).coerceIn(0f, 1f)
    }

    /**
     * v58.0 Clean Geometry-Aware SDF Thigh-Pelvis Ownership weight.
     *
     * Composes the true 3D SDF competition (`dPelvis - dUpperLeg`) and the narrow anatomical pelvic
     * core signed distance (`sCore`) purely in 3D signed-distance space (`smin`), then maps the
     * unified signed distance through a single bounded-slope C1 ramp.
     *
     * Completely removes the legacy `groinLineX`, `belowLabia`, `baseAnchorRx`, `coreClear`,
     * `postInferiorEase`, `infExtGuard`, `belowAnusFree`, `buttockMul`, and `lowerLimbFull` product
     * hacks that caused the scalloped U-shaped dips and weight reversals on the upper-inner thigh,
     * producing a single smooth, monotonic circumferential transition ring around the upper thigh
     * root (inguinal crease -> outer labia/perineum -> infragluteal fold) with strict zero core drift.
     */
    internal fun evaluateCleanSdfThighPelvisHipWeight(x: Float, y: Float, z: Float): Float {
        if (y > 1.48f) return 0f
        val ax = abs(x)
        if (isRestingHandOrDistalForearm(ax, y, z)) return 0f
        if (y > 0.44f && evaluateArmVsTorsoWeight(x, y, z) > 0.001f) return 0f

        val sCore = evaluateAnatomicalPelvicCoreSignedDist(ax, y, z)
        if (sCore <= 0f) return 0f

        // True 1-Lipschitz 3D SDF competition distance: since |grad(dPelvis)| <= 1 and
        // |grad(dUpperLeg)| <= 1, 0.5 * (dPelvis - dUpperLeg) has |grad(sSdf)| <= 1 everywhere!
        // Positive = femur/glute-bridge/adductor-root side; negative = torso/glute-cheek side.
        // Bias +0.15 + bandWidth 0.56 centers the 50% contour along the anatomical upper-thigh ring
        // while keeping spatial weight gradients physically smooth across deep adduction & extension.
        val sSdf = 0.5f * (-evaluatePelvisVsUpperLegSdfDiff(ax, y, z)) + 0.15f
        val sCombined = smin(sSdf, sCore, 0.15f)
        if (sCombined <= 0f) return 0f

        // Single uniform-width C1 bounded-slope ramp across the smooth 3D anatomical junction ring.
        // Because |grad(sCombined)| <= 1, bandWidth directly bounds max |grad(w)| everywhere!
        val bandWidth = 0.56f
        val baseW = c1BoundedRamp(sCombined / bandWidth, a0 = 0.14f, a1 = 0.24f)
        // Strictly 0 across pelvis/groin/buttock (y > -1.52); guarantees lower shin, ankle & foot stay 1.0000
        // so the shin-to-foot IK transition never shears or stretches when femur SDF grows distant at the ankle!
        val lowerLimbFull = smoothStep(-1.52f, -2.28f, y)
        val w = baseW + lowerLimbFull * (1f - baseW)
        return if (w > 0.001f) w.coerceIn(0f, 1f) else 0f
    }

    /**
     * v60.0 Depth-aware narrow anatomical pelvic core signed distance for "Gluteal-femoral structural
     * continuity":
     *  - Anteriorly (`z > -0.34`): strictly protects mons pubis, clitoris, labia majora/minora,
     *    vestibule, perineum, and anal verge identically to v58 (0.00000 drift!).
     *  - Posteriorly & inferiorly behind/below the anal verge (`z < -0.44` or `y < -0.92`): smoothly
     *    tapers the midline radius down to a thin sagittal gluteal-cleft septum (`r -> 0.065`) so the
     *    inferior-medial gluteal cheeks are NOT frozen stationary and can deform continuously with
     *    the femur during leg extension and converge medially over the anus during leg closing!
     */
    internal fun evaluateGlutealContinuityCoreSignedDist(ax: Float, y: Float, z: Float): Float {
        val tCore = ((y + 0.96f) / 1.38f).coerceIn(0f, 1f)
        val cy = -0.96f + 1.38f * tCore
        val baseRCore = 0.275f + 0.100f * tCore + 0.045f * tCore * tCore
        // Wide C1-smooth posterior & sub-anal depth release: keeps anterior vulva, labia, perineum,
        // and anal verge (|x| <= 0.16, z > -0.56) strictly pinned (0.00000 drift), while tapering the
        // posterior gluteal-cleft core smoothly down to a thin sagittal septum (r -> 0.085) with
        // bounded spatial gradient so diagnostic Core Mask contours stay completely smooth.
        val postDepthRelease = smoothStep(-0.34f, -0.80f, z) * (1f - smoothStep(-0.32f, 0.14f, y))
        val subAnalRelease = smoothStep(-0.84f, -1.16f, y) * smoothStep(-0.16f, -0.58f, z)
        val release = postDepthRelease + subAnalRelease * (1f - postDepthRelease)
        val rCore = baseRCore * (1f - release) + 0.085f * release
        val dyCore = y - cy
        val dMidCore = sqrt(ax * ax + dyCore * dyCore) - rCore

        // Anteriorly: oblique inguinal ligament; Posteriorly: sacral-iliac upper gluteal origin
        val postUpperFactor = smoothStep(-0.24f, -0.72f, z)
        val yInguinal = 0.38f + 0.56f * (ax - 0.38f).coerceAtLeast(0f)
        val ySacralOrigin = -0.10f + 0.62f * smoothStep(0.14f, 1.32f, ax)
        val yUpperBound = yInguinal * (1f - postUpperFactor) + ySacralOrigin * postUpperFactor
        val dBelowUpper = (yUpperBound - y) * 0.873f

        return smin(dMidCore, dBelowUpper, 0.20f)
    }

    internal fun evaluateGlutealContinuityCoreProtection(x: Float, y: Float, z: Float): Float {
        if (y > 1.50f) return 1f
        val ax = abs(x)
        if (isRestingHandOrDistalForearm(ax, y, z)) return 1f
        if (y > 0.44f && evaluateArmVsTorsoWeight(x, y, z) > 0.001f) return 1f
        val sCore = evaluateGlutealContinuityCoreSignedDist(ax, y, z)
        // Wide 0.30-unit C1 transition band guarantees bounded triangle-edge gradients (< 0.48)
        return (1f - smoothStep(0.0f, 0.30f, sCore)).coerceIn(0f, 1f)
    }

    /**
     * v60.0 Gluteal-to-femoral continuous SDF bridge ownership (`0.0` = upper sacral/pelvic origin,
     * `0.5` = gluteal-femoral bridge continuum, `1.0` = posterior upper femur/hamstring).
     * Replaces the rigid 100%-pelvis assignment of `dGlute` with a continuous gluteus-maximus-to-
     * hamstring signed-distance transition so the inferior buttocks flow smoothly into the upper thighs
     * without twin detached stationary lobes.
     */
    internal fun evaluateGlutealFemoralBridgeOwnership(x: Float, y: Float, z: Float): Float {
        if (y > 1.56f) return 0f
        val ax = abs(x)
        if (isRestingHandOrDistalForearm(ax, y, z)) return 0f
        if (y > 0.44f && evaluateArmVsTorsoWeight(x, y, z) > 0.001f) return 0f

        val rawLegSdf = evaluateRawSdfThighOwnership(x, y, z)
        // Continuous inferior-gluteal to posterior-hamstring bridge capsule (spans from the inferior
        // buttock cheek `(0.42, -0.78, -0.70)` into the upper posterior femur `(1.06, -1.28, -0.16)`).
        val dGluteBridgeCont = sdCapsule(ax, y, z, 0.42f, -0.78f, -0.70f, 1.06f, -1.28f, -0.16f, 0.56f, 0.50f)
        val dSacralOrigin = sdEllipsoid(ax - 0.54f, y - (-0.16f), z - (-0.66f), 0.62f, 0.42f, 0.42f)
        val bridgeT = smoothStep(0.42f, -0.42f, dGluteBridgeCont - dSacralOrigin)
        // Posterior/inferior blend mask: strictly preserves anterior v58 field while coupling the
        // posterior-inferior gluteal mass smoothly into the femoral continuum.
        val postZone = smoothStep(-0.14f, -0.46f, z) * smoothStep(0.18f, -0.48f, y)
        val combined = rawLegSdf + (bridgeT - rawLegSdf).coerceAtLeast(0f) * postZone
        return combined.coerceIn(0f, 1f)
    }

    /**
     * v60.0 "Gluteal-femoral structural continuity" hip skinning weight.
     *
     * Preserves v58's clean anterior-medial inguinal/adductor transition ring and strict zero core
     * drift on the vulva/mons/labia/perineum/anal verge, while establishing continuous C1 gluteal-to-
     * hamstring ownership across the posterior-inferior buttocks:
     *  - Smoothly rises from 0 at the sacral origin & narrow midline septum across the inferior
     *    gluteal cheeks into the upper posterior thigh.
     *  - Biomechanically bounds the rigid hip-extension pitch component on the deep posterior
     *    mattress-resting buttock (`z < -0.50, y > -1.20`) so rigid X-pitch around the anterior hip
     *    pivot NEVER drives posterior glute tissue upward (+Y) into the sacrum or through the
     *    mattress (-Z) during full leg extension — while [BlossomLegIkRig.applyGlutealFemoralContinuityPoseDelta]
     *    drives the true anatomical inferior unfolding and medial gluteal-cleft closure!
     */
    internal fun evaluateGlutealFemoralContinuityHipWeight(x: Float, y: Float, z: Float): Float {
        if (y > 1.48f) return 0f
        val ax = abs(x)
        if (isRestingHandOrDistalForearm(ax, y, z)) return 0f
        if (y > 0.44f && evaluateArmVsTorsoWeight(x, y, z) > 0.001f) return 0f

        val sCore = evaluateGlutealContinuityCoreSignedDist(ax, y, z)
        if (sCore <= 0f) return 0f

        // Anteriorly: exact v58 1-Lipschitz SDF competition distance.
        // Posteriorly/inferiorly: gently lifts the rigid ownership floor across the inferior gluteal
        // bridge so posterior gluteal vertices participate cleanly in leg kinematics without creating
        // a steep vertical pitch-inversion gradient (dy'/dy < 0) on the back of the buttock.
        val baseSdf = 0.5f * (-evaluatePelvisVsUpperLegSdfDiff(ax, y, z)) + 0.15f
        val dGluteBridgeCont = sdCapsule(ax, y, z, 0.42f, -0.78f, -0.70f, 1.06f, -1.28f, -0.16f, 0.56f, 0.50f)
        val dSacralOrigin = sdEllipsoid(ax - 0.54f, y - (-0.16f), z - (-0.66f), 0.62f, 0.42f, 0.42f)
        val postBridgeSdf = 0.5f * (dSacralOrigin - dGluteBridgeCont) + 0.12f
        val postBlend = smoothStep(-0.22f, -0.62f, z) * smoothStep(0.10f, -0.56f, y)
        val sSdf = baseSdf + (postBridgeSdf - baseSdf).coerceAtLeast(0f) * (0.20f * postBlend)

        val sCombined = smin(sSdf, sCore, 0.20f)
        val postMattressEase = smoothStep(-0.24f, -0.90f, z) * smoothStep(-0.18f, -1.16f, y)
        val bandWidth = 0.56f + 0.44f * postMattressEase
        var w = if (sCombined > 0f) {
            c1BoundedRamp(sCombined / bandWidth, a0 = 0.14f, a1 = 0.24f)
        } else {
            0f
        }

        // Biomechanical supine mattress pitch limiter: smoothly bounds rigid X-pitch on the deep
        // posterior buttock behind the hip pivot (z < -0.34, y > -1.46) so hip extension NEVER
        // overtakes upper gluteal vertices (dy'/dy > 0 everywhere) or slams through the mattress.
        val deepBackPitchDamp = smoothStep(-0.34f, -0.84f, z) * smoothStep(-1.46f, -0.68f, y)
        w *= (1f - 0.58f * deepBackPitchDamp)

        // Smooth lightweight posterior gluteal cheek baseline (max 0.08, strictly gated by sCore > 0):
        // ensures every posterior buttock cheek vertex enters legCache smoothly with zero interior
        // w==0 cutoff cliff, enabling seamless C1 adduction closure & extension streamlining!
        val gluteBase = 0.08f * smoothStep(0f, 0.38f, sCore) *
            smoothStep(-0.26f, -0.68f, z) *
            smoothStep(0.08f, -0.46f, y) *
            (1f - smoothStep(-1.02f, -1.34f, y))
        w = w + gluteBase * (1f - w)
        // Strictly 0 across pelvis/groin/buttock (y > -1.52); guarantees knee, shin, ankle & foot stay 1.0000
        val lowerLimbFull = smoothStep(-1.52f, -2.28f, y)
        w = w + lowerLimbFull * (1f - w)
        return if (w > 0.001f) w.coerceIn(0f, 1f) else 0f
    }

    /**
     * v65.0 Precomputed localized 3D volumetric displacement field for the bilateral inferomedial
     * gluteal region (lower-inner buttocks, soft-tissue walls bordering the intergluteal cleft,
     * lower gluteal contour, and smooth transition into the proximal posteromedial thigh).
     *
     * Computes anatomically directed displacement from local surface normals `(nx, ny, nz)` and
     * anatomical coordinates (never a single uniform global axis shift) while keeping:
     *  - Exact `0.00000` displacement on the anterior vulva, clitoris, labia, fourchette, mons,
     *    and anal verge (`sCore <= 0`).
     *  - Strict midline clearance (cannot cross `x = 0` or invert triangles).
     *  - Clean mattress clearance along the posterior table plane.
     *
     * Writes `(dx, dy, dz, weight)` at full `100%` intensity into [out4].
     */
    internal fun evaluateV65InferomedialGlutealVolumeDisplacement(
        x: Float,
        y: Float,
        z: Float,
        nx: Float,
        ny: Float,
        nz: Float,
        betaPerinealProportion: Boolean = false,
        out4: FloatArray
    ) {
        out4[0] = 0f; out4[1] = 0f; out4[2] = 0f; out4[3] = 0f
        if (y > -0.32f || y < -1.80f || z > 0.26f) return
        val ax = abs(x)
        if (ax > 1.54f) return
        if (isRestingHandOrDistalForearm(ax, y, z)) return

        val sCore = evaluateV64RefinedCoreSignedDist(ax, y, z, betaPerinealProportion)
        if (sCore <= 0f) return

        val perShift = if (betaPerinealProportion) V64_PERINEAL_EXTRA_SHIFT_Y else 0f
        val coreFade = quinticStep(0.0f, 0.34f, sCore)
        val matClear = smoothStep(mattressSurfaceZ(y) + 0.015f, mattressSurfaceZ(y) + 0.16f, z)
        if (coreFade <= 1e-4f || matClear <= 1e-4f) return

        // Primary inferomedial gluteal cushion lobe: lower-inner cheek & cleft wall lateral/posterolateral to anus
        val yPrimary = smoothStep(-0.36f + perShift, -0.78f + perShift, y) *
            (1f - smoothStep(-1.12f, -1.62f, y))
        val axPrimary = smoothStep(0.075f, 0.28f, ax) * (1f - smoothStep(0.86f, 1.44f, ax))
        val zPrimary = smoothStep(0.22f, -0.22f, z) * matClear
        val wPrimary = coreFade * yPrimary * axPrimary * zPrimary

        // Inferior gluteal-to-proximal-posteromedial-thigh flow lobe: broad continuous transition into upper hamstring/adductor
        val yFlow = smoothStep(-0.72f + perShift * 0.5f, -1.08f, y) *
            (1f - smoothStep(-1.32f, -1.76f, y))
        val axFlow = smoothStep(0.14f, 0.38f, ax) * (1f - smoothStep(0.94f, 1.50f, ax))
        val zFlow = smoothStep(0.22f, -0.18f, z) * matClear
        val wFlow = coreFade * yFlow * axFlow * zFlow

        val wVol = (1f - (1f - wPrimary) * (1f - 0.72f * wFlow)).coerceIn(0f, 1f)
        if (wVol <= 1e-4f) return

        val side = if (x >= 0f) 1f else -1f
        val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
        val unx = nx / nLen
        val uny = ny / nLen
        val unz = nz / nLen

        // 1. Outward local surface-normal convex inflation (bounded single-envelope amplitude prevents gradient folding)
        val normalAmp = 0.112f * wVol
        val unzSafe = if (unz < 0f) unz * 0.25f else unz
        var dx = unx * normalAmp
        var dy = uny * normalAmp
        var dz = unzSafe * normalAmp

        // 2. Anterior-inferior inferomedial cheek-wall projection framing the intergluteal cleft
        val wallLat = 1f - smoothStep(0.64f, 1.20f, ax)
        val wallDepth = smoothStep(-0.96f, -0.26f, z) * smoothStep(0.20f, -0.20f, z)
        val wallMask = wPrimary * wallLat * wallDepth
        dz += 0.155f * wallMask
        dy -= 0.042f * wallMask * smoothStep(-0.68f + perShift, -1.06f, y)

        // 3. Medial sagittal-plane fullness extending gluteal tissue gently toward the cleft (strictly non-crossing!)
        val medialMask = wPrimary * smoothStep(0.12f, 0.32f, ax) * (1f - smoothStep(0.60f, 1.10f, ax))
        val thighMedTail = wFlow * smoothStep(0.20f, 0.44f, ax) * (1f - smoothStep(0.78f, 1.24f, ax))
        val desiredMedPull = 0.054f * medialMask + 0.022f * thighMedTail
        dx -= side * desiredMedPull

        // 4. Smooth posteromedial thigh continuity bridge so the fuller lower cheek flows into upper hamstring
        val tailOnly = wFlow * (1f - 0.50f * wPrimary)
        dz += 0.056f * tailOnly * smoothStep(-0.88f, -0.24f, z)

        // Hard mathematical midline safety clamp: never push a vertex past max(0.045, ax * 0.64) toward x = 0
        val newSignedAx = (x + dx) * side
        val minSafeAx = max(0.045f, ax * 0.64f)
        if (newSignedAx < minSafeAx && ax >= minSafeAx) {
            dx = side * minSafeAx - x
        } else if (newSignedAx < ax * 0.76f && ax < minSafeAx) {
            dx = side * (ax * 0.76f) - x
        }

        // Mattress floor safety clamp
        val matMinZ = mattressSurfaceZ(y + dy) + 0.015f
        if (z + dz < matMinZ && z >= matMinZ) {
            dz = matMinZ - z
        }

        out4[0] = dx
        out4[1] = dy
        out4[2] = dz
        out4[3] = wVol
    }

    /**
     * v66.0 Precomputed **distributed** 3D volumetric displacement field for the bilateral
     * inferomedial gluteal region and its oblique continuation into the proximal posterior
     * and medial thighs (replaces v65's narrow frontal cheek strip with overlapping broad
     * C2 compact-support ellipsoidal lobes).
     *
     * Key structural differences from v65:
     *  - **Eliminates twin vertical ridges / isolated lobes**: Broad C2 quintic core release
     *    (`0..0.52f`) + three overlapping rounded 3D volumetric lobes spanning the full lower-inner
     *    gluteal dome (`ax` out to `1.78`, `y` from `-0.18` down to `-2.12`) distribute displacement
     *    across the surrounding gluteal mass and proximal thigh rather than concentrating `+Z`
     *    displacement in a narrow strip at `ax = 0.25..0.68`.
     *  - **Eliminates horizontal inferior cutoff & narrow parallel-sided notch**: The medial cleft
     *    contour `cleftArchAx(y)` widens organically below the anus into a curved anatomical arch,
     *    and the inferior contour slopes obliquely laterally into the upper hamstring/adductor
     *    instead of terminating along a flat horizontal `y = const` plane.
     *  - **C∞-smooth pelvis-local anatomical direction**: Blends local surface normal (with a smooth
     *    C∞ mattress-side attenuation — zero `unz = 0` slope kink!) with a continuous pelvis-local
     *    radial vector from the deep ischial/gluteal core anchor so the silhouette rounds coherently
     *    from frontal, inferior, posterior, lateral, and oblique viewpoints.
     *  - **Zero anterior vulva / anal-verge drift** (`sCore <= 0 -> exact 0.00000`) and smooth C∞
     *    exponential midline & mattress safety cushions (zero hard-clamp creases).
     */
    internal fun evaluateV66DistributedGlutealVolumeDisplacement(
        x: Float,
        y: Float,
        z: Float,
        nx: Float,
        ny: Float,
        nz: Float,
        betaPerinealProportion: Boolean = false,
        out4: FloatArray
    ) {
        out4[0] = 0f; out4[1] = 0f; out4[2] = 0f; out4[3] = 0f
        if (y > -0.14f || y < -2.18f || z > 0.34f) return
        val ax = abs(x)
        if (ax > 1.88f) return
        if (isRestingHandOrDistalForearm(ax, y, z)) return

        val sCore = evaluateV64RefinedCoreSignedDist(ax, y, z, betaPerinealProportion)
        if (sCore <= 0f) return

        val perShift = if (betaPerinealProportion) V64_PERINEAL_EXTRA_SHIFT_Y else 0f
        // v71.0 Perianal cheek continuity: preserve ultra-smooth 0.54f core fade span (low edge strain, zero ridge!)
        // while keeping a broad, gentle Z & Y transition along the perianal/gluteal band so the rounded inner
        // buttock cheek flows seamlessly across the orange vulva patch -> blue body seam with 0 inversions at 100%.
        val perianalBand = quinticStep(-0.38f + perShift * 0.40f, -0.74f + perShift * 0.40f, y)
        val coreFade = quinticStep(0.0f, 0.54f, sCore)
        val matZ = mattressSurfaceZ(y)
        val matClear = quinticStep(matZ + 0.015f, matZ + 0.22f, z)
        // Strict anterior decay above the perineum (0.000000 anterior vulva drift), smoothly broadened along
        // the perianal cheek walls so front-facing orange-patch cheek tissue joins the blue glute dome fold-free.
        val zFrontTop = 0.12f + 0.025f * perianalBand
        val zFrontFull = -0.32f + 0.025f * perianalBand
        val zFrontTaper = quinticStep(zFrontTop, zFrontFull, z) * (1f - quinticStep(-0.46f + perShift * 0.30f, -0.30f + perShift * 0.30f, y))
        if (coreFade <= 1e-4f || matClear <= 1e-4f || zFrontTaper <= 1e-4f) return

        // Curved medial intergluteal arch (v71.0): starts softly beside the perianal cleft wall (ax ~ 0.12)
        // and opens gradually downward below the anus into a broad rounded cheek-to-thigh arch.
        val subAnalDrop = ((-0.74f + perShift) - y).coerceAtLeast(0f)
        val cleftArchAx = 0.12f + 0.28f * quinticStep(0.0f, 0.86f, subAnalDrop)
        val medialArchGate = quinticStep(cleftArchAx - 0.02f, cleftArchAx + 0.38f, ax)

        // Oblique curved inferior contour: sweeps broadly down and outward into the upper thigh (ZERO cutoff shelf!)
        val obliqueInfCenterY = -0.96f - 0.66f * quinticStep(0.10f, 1.42f, ax) + perShift * 0.26f
        val obliqueInfTaper = 1f - quinticStep(obliqueInfCenterY - 0.20f, obliqueInfCenterY - 0.76f, y)

        // Lobe A: Broad rounded cheek dome raised superiorly to fill alongside the perianal region
        // and flow continuously across the orange-patch / blue-body boundary (ax ~ 0.14..1.78)
        val dxA = (ax - 0.72f) / 1.04f
        val dyA = (y - (-0.82f + perShift * 0.44f)) / 0.78f
        val dzA = (z - (-0.44f)) / 0.76f
        val rA = sqrt(dxA * dxA + dyA * dyA + dzA * dzA)
        val wDome = coreFade * quinticStep(1.34f, 0.0f, rA) * medialArchGate * obliqueInfTaper * zFrontTaper * matClear

        // Lobe B: Broad outward gluteal-to-upper-thigh flow bridge (distributes volume smoothly into upper thighs,
        // eliminating any isolated sub-anal bulge!)
        val dxB = (ax - 1.06f) / 1.08f
        val dyB = (y - (-1.16f + perShift * 0.16f)) / 0.86f
        val dzB = (z - (-0.40f)) / 0.74f
        val rB = sqrt(dxB * dxB + dyB * dyB + dzB * dzB)
        val wThighBridge = coreFade * quinticStep(1.32f, 0.0f, rB) *
            quinticStep(cleftArchAx, cleftArchAx + 0.48f, ax) * zFrontTaper * matClear

        // Lobe C: Smooth perianal inner-cheek dome flanking both sides of the anus across the orange vulva patch
        // and seamlessly merging into Lobe A (extends cheek volume UPWARD alongside the perianal region!)
        val dxC = (ax - 0.42f) / 0.64f
        val dyC = (y - (-0.74f + perShift * 0.50f)) / 0.60f
        val dzC = (z - (-0.34f)) / 0.62f
        val rC = sqrt(dxC * dxC + dyC * dyC + dzC * dzC)
        val wCleftCushion = coreFade * quinticStep(1.28f, 0.0f, rC) *
            quinticStep(cleftArchAx - 0.01f, cleftArchAx + 0.32f, ax) * obliqueInfTaper * zFrontTaper * matClear

        // Smooth C2 probabilistic union across all three overlapping volumetric fields
        val wVol = (1f - (1f - wDome) * (1f - 0.84f * wThighBridge) * (1f - 0.50f * wCleftCushion)).coerceIn(0f, 1f)
        if (wVol <= 1e-4f) return

        val side = if (x >= 0f) 1f else -1f
        val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
        val unxRaw = nx / nLen
        val uny = ny / nLen
        val unz = nz / nLen

        // C∞-smooth damping of inward-pointing X normals along the steep inner perianal cleft wall so
        // 100% rest volume inflates plushly forward (+Z) and smoothly outward without folding/inverting triangles
        val inwardCleftDamp = 0.22f + 0.78f * quinticStep(0.14f, 0.44f, ax)
        val unx = if (unxRaw * side < 0f) unxRaw * inwardCleftDamp else unxRaw

        // C∞-smooth mattress-side attenuation of negative Z normals (NO C1 kink at unz = 0!)
        val unzSmooth = unz * (0.49f + 0.51f * quinticStep(-0.78f, 0.31f, unz))

        // Pelvis-local anatomical radial direction outward from the deep inner ischial/gluteal core anchor
        val radX = side * (ax - 0.24f)
        val radY = y - (-0.38f + perShift * 0.40f)
        val radZ = z - (-0.86f)
        val radLen = sqrt(radX * radX + radY * radY + radZ * radZ).coerceAtLeast(1e-4f)
        val urx = radX / radLen
        val ury = radY / radLen
        val urz = (radZ / radLen).coerceAtLeast(0f)

        // Blend local surface normal (56%) + pelvis-local anatomical radial vector (44%) for coherent 3D cheek inflation
        val bdx = 0.56f * unx + 0.44f * urx
        val bdy = 0.56f * uny + 0.44f * ury
        val bdz = 0.56f * unzSmooth + 0.44f * urz
        val bdLen = sqrt(bdx * bdx + bdy * bdy + bdz * bdz).coerceAtLeast(1e-4f)
        val dirX = bdx / bdLen
        val dirY = bdy / bdLen
        val dirZ = bdz / bdLen

        // Distributed smooth volumetric magnitude across broad C-shaped cheek + perianal + upper-thigh support
        val domeAmp = (0.146f * wDome +
            0.096f * wThighBridge * (1f - 0.46f * wDome) +
            0.056f * wCleftCushion * (1f - 0.45f * wDome))
        var dx = dirX * domeAmp
        var dy = dirY * domeAmp
        var dz = dirZ * domeAmp

        // Broad anterior-inferior rounded cheek fullness so the cheek reads continuous from beside the anus out into upper thigh
        val fullnessMask = (0.70f * wDome + 0.42f * wCleftCushion * (1f - 0.46f * wDome) + 0.38f * wThighBridge * (1f - 0.60f * wDome)) *
            quinticStep(-0.98f, -0.28f, z)
        dz += 0.066f * fullnessMask
        dy -= 0.014f * fullnessMask * quinticStep(-0.56f + perShift, -1.06f, y)

        // Broad C-shaped outward cheek-to-thigh sweep: blends the lower-inner buttock cheek seamlessly outward
        // into the adjacent proximal inner thigh across both orange-patch and blue-body surfaces
        val cheekWrapY = quinticStep(-0.42f + perShift, -0.76f, y) * (1f - quinticStep(-1.10f, -1.46f, y))
        val cheekWrapLat = quinticStep(0.16f, 0.48f, ax) * (1f - quinticStep(0.98f, 1.56f, ax))
        val cheekWrapZ = quinticStep(-0.96f, -0.32f, z) * quinticStep(0.08f, -0.24f, z) * zFrontTaper
        val cheekWrap = coreFade * matClear * cheekWrapY * cheekWrapLat * cheekWrapZ
        if (cheekWrap > 1e-4f) {
            dx += side * (0.056f * cheekWrap * quinticStep(0.20f, 0.64f, ax))
            dz += 0.028f * cheekWrap
            dy -= 0.006f * cheekWrap * quinticStep(-0.74f + perShift, -1.16f, y)
        }

        // C∞-smooth exponential midline safety cushion (allows inner perianal cheek walls to frame closely without crossing x = 0)
        val newSignedAx = (x + dx) * side
        val minSafeAx = max(0.042f, ax * 0.72f)
        val cushionX = 0.040f
        val xTop = minSafeAx + cushionX
        if (newSignedAx < xTop && ax >= minSafeAx) {
            val over = ((newSignedAx - xTop) / cushionX).coerceAtLeast(-10f)
            val smoothAx = minSafeAx + cushionX * exp(over)
            dx = side * smoothAx - x
        } else if (newSignedAx < ax * 0.80f && ax < minSafeAx) {
            dx = side * (ax * 0.80f) - x
        }

        // C∞-smooth exponential mattress floor cushion (zero flat hard-clamp crease!)
        val matMinZ = mattressSurfaceZ(y + dy) + 0.016f
        val cushionZ = 0.060f
        val zTop = matMinZ + cushionZ
        if (z + dz < zTop && z >= matMinZ) {
            val over = ((z + dz - zTop) / cushionZ).coerceAtLeast(-10f)
            val smoothZ = matMinZ + cushionZ * exp(over)
            dz = smoothZ - z
        } else if (z + dz < matMinZ) {
            dz = (matMinZ - z).coerceAtLeast(0f)
        }

        out4[0] = dx
        out4[1] = dy
        out4[2] = dz
        out4[3] = wVol
    }

    /**
     * v61.0 Anatomically-localized pelvic core signed distance for "Inferomedial gluteal coupling":
     *  - Preserves exact v58/v60 anterior vulva, clitoris, labia majora/minora, vestibule, and mons
     *    pubis pinning above `y = -0.42` (0.00000 drift!).
     *  - Below the posterior labial commissure (`y < -0.42`), tapers the central midline anchor radius
     *    smoothly down to the actual anal orifice (`r = 0.062` centered at `y = -0.74..-0.88`) across
     *    ALL depths (both front-facing perianal/inferomedial buttock skin at `z = -0.50..+0.06` AND
     *    posterior gluteal cheeks at `z < -0.50`).
     *  - Keeps the anal opening itself anchored while freeing surrounding perianal skin and the
     *    inferomedial buttocks to deform continuously with hip flexion, extension, abduction, and
     *    adduction (allowing the buttocks to close together smoothly over the anus when legs shut).
     */
    internal fun evaluateInferomedialGlutealCoreSignedDist(ax: Float, y: Float, z: Float): Float {
        val tCore = ((y + 0.96f) / 1.38f).coerceIn(0f, 1f)
        val baseRCore = 0.275f + 0.100f * tCore + 0.045f * tCore * tCore
        val cy = y.coerceIn(-0.90f, 0.42f)

        // Smooth C1 release below the posterior labial commissure (y = -0.38..-0.84, keeping anterior
        // vulva/labia y >= -0.38 strictly 0.00000!) plus posterior gluteal depth release behind z = -0.34.
        val infPerianalTaper = smoothStep(-0.38f, -0.84f, y) * (1f - smoothStep(0.02f, 0.22f, z))
        val postDepthRelease = smoothStep(-0.34f, -0.78f, z) * (1f - smoothStep(-0.32f, 0.14f, y))
        val release = infPerianalTaper + postDepthRelease * (1f - infPerianalTaper)
        val rCore = baseRCore * (1f - release) + 0.068f * release

        val dyCore = y - cy
        val dMidCore = sqrt(ax * ax + dyCore * dyCore) - rCore

        val postUpperFactor = smoothStep(-0.24f, -0.72f, z)
        val yInguinal = 0.38f + 0.56f * (ax - 0.38f).coerceAtLeast(0f)
        val ySacralOrigin = -0.10f + 0.62f * smoothStep(0.14f, 1.32f, ax)
        val yUpperBound = yInguinal * (1f - postUpperFactor) + ySacralOrigin * postUpperFactor
        val dBelowUpper = (yUpperBound - y) * 0.873f

        return smin(dMidCore, dBelowUpper, 0.22f)
    }

    internal fun evaluateInferomedialGlutealCoreProtection(x: Float, y: Float, z: Float): Float {
        if (y > 1.50f) return 1f
        val ax = abs(x)
        if (isRestingHandOrDistalForearm(ax, y, z)) return 1f
        if (y > 0.44f && evaluateArmVsTorsoWeight(x, y, z) > 0.001f) return 1f
        val sCore = evaluateInferomedialGlutealCoreSignedDist(ax, y, z)
        return (1f - smoothStep(0.0f, 0.30f, sCore)).coerceIn(0f, 1f)
    }

    /**
     * v61.0 "Inferomedial gluteal coupling" hip skinning weight.
     *
     * Eliminates the frozen front-facing perianal / inferomedial buttock band (`|x| = 0.08..0.44`,
     * `y = -1.10..-0.54`, `z = -0.50..+0.02`) using a strictly monotonic C1-smooth floor above v60's
     * proven zero-inversion [evaluateGlutealFemoralContinuityHipWeight] (`w60`):
     *  - Rises smoothly from `0.00` at the anal orifice (`sCore = 0`) up to a bounded floor (`<= 0.135`)
     *    that sits strictly below `w60` at the thigh root (`|x| >= 0.42`), then blends into `w60` via
     *    a C1 quadratic soft-maximum — guaranteeing zero lateral hill/valley reversal (`dw/dax >= 0`)
     *    and exact bit-identical `w60` preservation across the anterior groin, lateral hip, and thigh.
     */
    internal fun evaluateInferomedialGlutealHipWeight(x: Float, y: Float, z: Float): Float {
        if (y > 1.48f) return 0f
        val ax = abs(x)
        if (isRestingHandOrDistalForearm(ax, y, z)) return 0f
        if (y > 0.44f && evaluateArmVsTorsoWeight(x, y, z) > 0.001f) return 0f

        val sCore = evaluateInferomedialGlutealCoreSignedDist(ax, y, z)
        if (sCore <= 0f) return 0f

        val w60 = evaluateGlutealFemoralContinuityHipWeight(x, y, z)

        // Monotonic C1 inferomedial/perianal bridge floor (NO lateral cut-down wall -> zero dw/dax < 0!):
        // strictly below anterior vulva (y < -0.40) and posterior to anterior groin crease (z < -0.04).
        val infY = smoothStep(-0.40f, -0.80f, y) * (1f - smoothStep(-1.08f, -1.44f, y))
        val infZ = smoothStep(-0.04f, -0.28f, z) * (1f - smoothStep(-0.68f, -1.04f, z))
        val coreRamp = c1BoundedRamp(sCore / 0.42f, a0 = 0.12f, a1 = 0.24f)
        val wInfFloor = 0.185f * coreRamp * infY * infZ

        // C1-smooth soft maximum between w60 and wInfFloor (strictly == w60 where wInfFloor == 0)
        val w = if (wInfFloor > 1e-5f) {
            val k = 0.055f
            val h = (k - abs(w60 - wInfFloor)).coerceAtLeast(0f) / k
            (max(w60, wInfFloor) + h * h * (0.25f * k) * smoothStep(0f, 0.04f, wInfFloor)).coerceIn(0f, 1f)
        } else {
            w60
        }
        return if (w > 0.001f) w else 0f
    }

    /**
     * v62.0 Anatomically localized pelvic core signed distance for "Pelvic-thigh seam & root continuity":
     *  - Keeps anterior vulva, clitoris, vestibule, labia minora, labia majora crest, and mons pubis
     *    strictly anchored (`sCore <= 0 -> 0.00000` drift).
     *  - Tightens the overly wide v58/v60/v61 medial margin right down to the true anatomical border
     *    of the labia majora -> perineum -> anal orifice (`r = 0.066` at `y = -0.78`), then tapers
     *    below the anus (`y < -0.84`) into a razor-thin midline sagittal septum (`r = 0.030`) so
     *    left/right sides remain strictly tear-free at `x = 0` during asymmetric motion while freeing
     *    the entire sub-anal / inferomedial buttock lobes (`|x| = 0.10..0.34, y = -0.86..-1.16`) to
     *    rotate smoothly into the extended posterior thigh silhouette (eliminating twin blue pincers).
     */
    internal fun evaluatePelvicSeamContinuityCoreSignedDist(ax: Float, y: Float, z: Float): Float {
        val cy = y.coerceIn(-1.24f, 0.42f)
        // Upper labia majora -> mons base width (tightened right along outer labia majora sulcus)
        val tUpper = ((y + 0.36f) / 0.78f).coerceIn(0f, 1f)
        val rUpper = 0.232f + 0.060f * tUpper + 0.050f * tUpper * tUpper
        // Smooth taper below posterior labial commissure down to exact anal orifice radius (0.066)
        val tPerineum = smoothStep(-0.36f, -0.74f, y)
        val rAnusBase = rUpper * (1f - tPerineum) + 0.066f * tPerineum
        // Below anal orifice (y < -0.82): gentle C1 taper into a clean sagittal septum (0.046)
        // over a wide 0.32-unit vertical span so dw/dy stays strictly fold-free in EXTENDED_CLOSED
        val tSubAnal = smoothStep(-0.82f, -1.14f, y)
        val rAntInf = rAnusBase * (1f - tSubAnal) + 0.046f * tSubAnal
        // Deep posterior gluteal release strictly behind the anal orifice (z < -0.42) so anterior vulva & anus stay 100% pinned
        val postDepthRelease = smoothStep(-0.42f, -0.80f, z) * (1f - smoothStep(-0.28f, 0.12f, y))
        val rCore = rAntInf * (1f - postDepthRelease) + min(rAntInf, 0.058f) * postDepthRelease

        val dyCore = y - cy
        val dMidCore = sqrt(ax * ax + dyCore * dyCore) - rCore

        // Oblique inguinal ligament (shifted superiorly/medially along groin crease) -> sacral gluteal origin
        val postUpperFactor = smoothStep(-0.24f, -0.72f, z)
        val yInguinal = 0.40f + 0.58f * (ax - 0.34f).coerceAtLeast(0f)
        val ySacralOrigin = -0.10f + 0.62f * smoothStep(0.14f, 1.32f, ax)
        val yUpperBound = yInguinal * (1f - postUpperFactor) + ySacralOrigin * postUpperFactor
        val dBelowUpper = (yUpperBound - y) * 0.873f

        return smin(dMidCore, dBelowUpper, 0.20f)
    }

    internal fun evaluatePelvicSeamContinuityCoreProtection(x: Float, y: Float, z: Float): Float {
        if (y > 1.50f) return 1f
        val ax = abs(x)
        if (isRestingHandOrDistalForearm(ax, y, z)) return 1f
        if (y > 0.44f && evaluateArmVsTorsoWeight(x, y, z) > 0.001f) return 1f
        val sCore = evaluatePelvicSeamContinuityCoreSignedDist(ax, y, z)
        return (1f - smoothStep(0.0f, 0.26f, sCore)).coerceIn(0f, 1f)
    }

    /**
     * v62.0 Unified "Pelvic-thigh seam & root continuity" hip skinning weight:
     *  - Shifts the medial effective femoral weight gradient superiorly and medially along the true
     *    inguinocrural crease and perianal curve while keeping anterior vulva/labia/clitoris/mons
     *    and anal orifice strictly anchored at 0.0000.
     *  - Uses a single smooth, monotonic 3D SDF bridge + supine mattress pitch profile (ZERO stacked
     *    Z-cliffs!) so `dw/dx`, `dw/dy`, and `dw/dz` stay strictly Jacobian-safe (0 inversions) across
     *    `EXTENDED_LEGS`, `CLOSED_LEGS`, `EXTENDED_CLOSED`, `MAX_ABDUCTION`, and `ASYMMETRIC_ADD_ABD`.
     *  - Strictly restores `w = 1.0000` across the entire lower limb (`y <= -2.28`) for flawless knees, shins, ankles & feet.
     */
    internal fun evaluatePelvicSeamContinuityHipWeight(x: Float, y: Float, z: Float): Float {
        if (y > 1.48f) return 0f
        val ax = abs(x)
        if (isRestingHandOrDistalForearm(ax, y, z)) return 0f
        if (y > 0.44f && evaluateArmVsTorsoWeight(x, y, z) > 0.001f) return 0f

        val sCore = evaluatePelvicSeamContinuityCoreSignedDist(ax, y, z)
        if (sCore <= 0f) return 0f

        // Smooth uniform 3D SDF competition with gentle superior-medial bias (+0.175f) and smooth posterior
        // gluteal-hamstring bridge (NO abrupt Z-cutoff cliff so dz'/dz stays strictly positive everywhere!)
        val baseSdf = 0.5f * (-evaluatePelvisVsUpperLegSdfDiff(ax, y, z)) + 0.175f
        val dInfGluteHamstring = sdCapsule(ax, y, z, 0.36f, -0.84f, -0.66f, 1.08f, -1.28f, -0.16f, 0.56f, 0.50f)
        val dSacralUpper = sdEllipsoid(ax - 0.54f, y - (-0.14f), z - (-0.68f), 0.62f, 0.42f, 0.42f)
        val infBridgeSdf = 0.5f * (dSacralUpper - dInfGluteHamstring) + 0.12f
        val infPostBlend = smoothStep(-0.18f, -0.58f, z) * smoothStep(0.08f, -0.56f, y)
        val sSdf = baseSdf + (infBridgeSdf - baseSdf).coerceAtLeast(0f) * (0.24f * infPostBlend)

        val sCombined = smin(sSdf, sCore, 0.20f)
        val postMattressEase = smoothStep(-0.24f, -0.90f, z) * smoothStep(-0.18f, -1.16f, y)
        val bandWidth = 0.62f + 0.44f * postMattressEase
        var w = if (sCombined > 0f) {
            c1BoundedRamp(sCombined / bandWidth, a0 = 0.14f, a1 = 0.26f)
        } else {
            0f
        }

        // Proven smooth supine mattress pitch limiter on the deep posterior buttock (z < -0.34, y > -1.46)
        val deepBackPitchDamp = smoothStep(-0.34f, -0.84f, z) * smoothStep(-1.46f, -0.68f, y)
        w *= (1f - 0.58f * deepBackPitchDamp)

        // Smooth monotonic perianal/inferomedial bridge floor (replaces v61's narrow patch floor with a
        // wider, cleaner C1 floor right below the posterior commissure and around the lateral anal rim)
        val infY = smoothStep(-0.44f, -0.82f, y) * (1f - smoothStep(-1.12f, -1.48f, y))
        val infZ = smoothStep(-0.04f, -0.32f, z) * (1f - smoothStep(-0.72f, -1.06f, z))
        val coreRamp = c1BoundedRamp(sCore / 0.42f, a0 = 0.12f, a1 = 0.24f)
        val wInfFloor = 0.25f * coreRamp * infY * infZ
        if (wInfFloor > 1e-5f) {
            val k = 0.06f
            val h = (k - abs(w - wInfFloor)).coerceAtLeast(0f) / k
            w = (max(w, wInfFloor) + h * h * (0.25f * k) * smoothStep(0f, 0.04f, wInfFloor)).coerceIn(0f, 1f)
        }

        // Lightweight deep posterior gluteal baseline (strictly gated by sCore > 0) for seamless C1 back cheeks
        val gluteBase = 0.08f * smoothStep(0f, 0.36f, sCore) *
            smoothStep(-0.28f, -0.68f, z) *
            smoothStep(0.08f, -0.46f, y) *
            (1f - smoothStep(-1.02f, -1.34f, y))
        w = w + gluteBase * (1f - w)

        val lowerLimbFull = smoothStep(-1.52f, -2.28f, y)
        w = w + lowerLimbFull * (1f - w)
        return if (w > 0.001f) w.coerceIn(0f, 1f) else 0f
    }

    /**
     * v63.0 Terminated anatomical pelvic core signed distance for "Inferior gluteal & pelvic seam reconciliation":
     *  - Keeps anterior vulva, clitoris, vestibule, labia minora, labia majora crest, mons pubis,
     *    and the anal orifice (`y = -0.78, |x| <= 0.066, z > -0.34`) strictly anchored (`sCore <= 0 -> 0.00000` drift).
     *  - Terminates the rigid core capsule cleanly right at the anal verge (`cy = y.coerceIn(-0.82f, 0.42f)`)
     *    instead of stretching a frozen column down to `y = -1.24`, freeing the entire sub-anal cleft and
     *    inferior gluteal arch (`y < -0.88`) to deform continuously via bilateral left+right soft-tissue blending
     *    so ZERO twin vampire-fang pincers form during hip extension!
     */
    internal fun evaluateInferiorGlutealReconcileCoreSignedDist(ax: Float, y: Float, z: Float): Float {
        val cy = y.coerceIn(-0.82f, 0.42f)
        val tUpper = ((y + 0.36f) / 0.78f).coerceIn(0f, 1f)
        val rUpper = 0.232f + 0.060f * tUpper + 0.050f * tUpper * tUpper
        val tPerineum = smoothStep(-0.36f, -0.74f, y)
        val rCore = rUpper * (1f - tPerineum) + 0.066f * tPerineum

        val dyCore = y - cy
        val dzPost = (-0.34f - z).coerceAtLeast(0f) * smoothStep(-0.32f, -0.76f, y) * 0.55f
        val dMidCore = sqrt(ax * ax + dyCore * dyCore + dzPost * dzPost) - rCore

        val postUpperFactor = smoothStep(-0.24f, -0.72f, z)
        val yInguinal = 0.40f + 0.58f * (ax - 0.34f).coerceAtLeast(0f)
        val ySacralOrigin = -0.10f + 0.62f * smoothStep(0.14f, 1.32f, ax)
        val yUpperBound = yInguinal * (1f - postUpperFactor) + ySacralOrigin * postUpperFactor
        val dBelowUpper = (yUpperBound - y) * 0.873f

        return smin(dMidCore, dBelowUpper, 0.20f)
    }

    internal fun evaluateInferiorGlutealReconcileCoreProtection(x: Float, y: Float, z: Float): Float {
        if (y > 1.50f) return 1f
        val ax = abs(x)
        if (isRestingHandOrDistalForearm(ax, y, z)) return 1f
        if (y > 0.44f && evaluateArmVsTorsoWeight(x, y, z) > 0.001f) return 1f
        val sCore = evaluateInferiorGlutealReconcileCoreSignedDist(ax, y, z)
        return (1f - smoothStep(0.0f, 0.26f, sCore)).coerceIn(0f, 1f)
    }

    /**
     * v63.0 Unified "Inferior gluteal & pelvic seam reconciliation" hip skinning weight:
     *  - Pairs with true bilateral left+right soft-tissue blending near the sagittal midline (`|x| < 0.26`)
     *    so the sub-anal intergluteal arch (`y < -0.88`) carries smooth, continuous femoral ownership across
     *    ALL `|x| >= 0` with zero frozen pincer tips and zero midline tearing even in asymmetric poses.
     *  - Strictly preserves `0.00000` drift on anterior vulva/labia/clitoris/mons/anal verge and `1.0000`
     *    across the entire lower limb (`y <= -2.28`) for flawless knees, shins, ankles & feet.
     */
    internal fun evaluateInferiorGlutealReconcileHipWeight(x: Float, y: Float, z: Float): Float {
        if (y > 1.48f) return 0f
        val ax = abs(x)
        if (isRestingHandOrDistalForearm(ax, y, z)) return 0f
        if (y > 0.44f && evaluateArmVsTorsoWeight(x, y, z) > 0.001f) return 0f

        val sCore = evaluateInferiorGlutealReconcileCoreSignedDist(ax, y, z)
        if (sCore <= 0f) return 0f

        val baseSdf = 0.5f * (-evaluatePelvisVsUpperLegSdfDiff(ax, y, z)) + 0.185f
        val dInfGluteHamstring = sdCapsule(ax, y, z, 0.34f, -0.84f, -0.66f, 1.08f, -1.28f, -0.16f, 0.58f, 0.50f)
        val dSacralUpper = sdEllipsoid(ax - 0.54f, y - (-0.14f), z - (-0.68f), 0.62f, 0.42f, 0.42f)
        val infBridgeSdf = 0.5f * (dSacralUpper - dInfGluteHamstring) + 0.14f
        val infPostBlend = smoothStep(-0.18f, -0.58f, z) * smoothStep(0.08f, -0.56f, y)
        val sSdf = baseSdf + (infBridgeSdf - baseSdf).coerceAtLeast(0f) * (0.26f * infPostBlend)

        val sCombined = smin(sSdf, sCore, 0.20f)
        val postMattressEase = smoothStep(-0.24f, -0.90f, z) * smoothStep(-0.18f, -1.16f, y)
        val bandWidth = 0.60f + 0.44f * postMattressEase
        var w = if (sCombined > 0f) {
            c1BoundedRamp(sCombined / bandWidth, a0 = 0.14f, a1 = 0.26f)
        } else {
            0f
        }

        val deepBackPitchDamp = smoothStep(-0.34f, -0.84f, z) * smoothStep(-1.46f, -0.68f, y)
        w *= (1f - 0.58f * deepBackPitchDamp)

        // Bilateral-safe continuous sub-anal & inferomedial gluteal bridge floor spanning ALL |x| >= 0 below anus
        val infY = smoothStep(-0.44f, -0.84f, y) * (1f - smoothStep(-1.18f, -1.54f, y))
        val infZ = smoothStep(-0.04f, -0.30f, z) * (1f - smoothStep(-0.78f, -1.08f, z))
        val coreRamp = c1BoundedRamp(sCore / 0.36f, a0 = 0.12f, a1 = 0.24f)
        val wInfFloor = 0.30f * coreRamp * infY * infZ
        if (wInfFloor > 1e-5f) {
            val k = 0.06f
            val h = (k - abs(w - wInfFloor)).coerceAtLeast(0f) / k
            w = (max(w, wInfFloor) + h * h * (0.25f * k) * smoothStep(0f, 0.04f, wInfFloor)).coerceIn(0f, 1f)
        }

        val gluteBase = 0.085f * smoothStep(0f, 0.34f, sCore) *
            smoothStep(-0.28f, -0.68f, z) *
            smoothStep(0.08f, -0.46f, y) *
            (1f - smoothStep(-1.06f, -1.38f, y))
        w = w + gluteBase * (1f - w)

        val lowerLimbFull = smoothStep(-1.52f, -2.28f, y)
        w = w + lowerLimbFull * (1f - w)
        return if (w > 0.001f) w.coerceIn(0f, 1f) else 0f
    }

    /**
     * v64.0 Refined smooth anatomical pelvic core signed distance:
     *  - Preserves the exact zero-drift interior (`sCore <= 0`) across anterior vulva, clitoris,
     *    vestibule, labia minora/majora crest, mons pubis, and anal verge (`0.00000` anterior drift).
     *  - Replaces v63's tighter `smin(..., 0.20f)` and sharper perineal taper with a C2 quintic
     *    taper + broader `smin(..., 0.28f)` so the Core Mask isoline rounds smoothly around the
     *    inguinal-perineal corner and sub-anal arch with no bunched gradient or angular V-point.
     */
    internal fun evaluateV64RefinedCoreSignedDist(
        ax: Float,
        y: Float,
        z: Float,
        betaPerinealProportion: Boolean = false
    ): Float {
        val coreBottomY = if (betaPerinealProportion) -0.76f else -0.82f
        val perineumEndY = if (betaPerinealProportion) -0.72f else -0.78f
        val cy = y.coerceIn(coreBottomY, 0.42f)
        val tUpper = ((y + 0.36f) / 0.78f).coerceIn(0f, 1f)
        val rUpper = 0.232f + 0.060f * tUpper + 0.050f * tUpper * tUpper
        val tPerineum = quinticStep(-0.34f, perineumEndY, y)
        val rCore = rUpper * (1f - tPerineum) + 0.064f * tPerineum

        val dyCore = y - cy
        val dzPost = (-0.34f - z).coerceAtLeast(0f) * smoothStep(-0.32f, -0.76f, y) * 0.50f
        val dMidCore = sqrt(ax * ax + dyCore * dyCore + dzPost * dzPost) - rCore

        val postUpperFactor = smoothStep(-0.24f, -0.72f, z)
        val yInguinal = 0.40f + 0.58f * (ax - 0.34f).coerceAtLeast(0f)
        val ySacralOrigin = -0.10f + 0.62f * smoothStep(0.14f, 1.32f, ax)
        val yUpperBound = yInguinal * (1f - postUpperFactor) + ySacralOrigin * postUpperFactor
        val dBelowUpper = (yUpperBound - y) * 0.873f

        return smin(dMidCore, dBelowUpper, 0.28f)
    }

    /**
     * v64.0 Broad C2-quintic pelvic core protection field (`0.0..0.44f` vs v63's `0.0..0.26f`),
     * substantially reducing spatial gradient along the core mask boundary in BOTH diagnostic
     * inspection and actual weight/deformation behavior.
     */
    internal fun evaluateV64RefinedCoreProtection(
        x: Float,
        y: Float,
        z: Float,
        betaPerinealProportion: Boolean = false
    ): Float {
        if (y > 1.50f) return 1f
        val ax = abs(x)
        if (isRestingHandOrDistalForearm(ax, y, z)) return 1f
        if (y > 0.44f && evaluateArmVsTorsoWeight(x, y, z) > 0.001f) return 1f
        val sCore = evaluateV64RefinedCoreSignedDist(ax, y, z, betaPerinealProportion)
        return (1f - quinticStep(0.0f, 0.44f, sCore)).coerceIn(0f, 1f)
    }

    /**
     * v64.0 Refined smooth hip skinning weight built directly on the v63 baseline:
     *  - Broadens the core-boundary weight transition (`smin 0.28f`, `bandWidth 0.70..1.18`,
     *    `coreRamp / 0.46f`) so weight isolines flow smoothly across the groin, upper-inner thigh
     *    root, and inferior gluteal arch without steep shelf gradients.
     *  - Preserves `0.00000` drift on anterior vulva/clitoris/labia/mons/anal verge (`sCore <= 0`)
     *    and `1.0000` across the entire lower limb (`y <= -2.28`).
     */
    internal fun evaluateV64RefinedHipWeight(
        x: Float,
        y: Float,
        z: Float,
        betaPerinealProportion: Boolean = false
    ): Float {
        if (y > 1.48f) return 0f
        val ax = abs(x)
        if (isRestingHandOrDistalForearm(ax, y, z)) return 0f
        if (y > 0.44f && evaluateArmVsTorsoWeight(x, y, z) > 0.001f) return 0f

        val sCore = evaluateV64RefinedCoreSignedDist(ax, y, z, betaPerinealProportion)
        if (sCore <= 0f) return 0f

        val baseSdf = 0.5f * (-evaluatePelvisVsUpperLegSdfDiff(ax, y, z)) + 0.185f
        val dInfGluteHamstring = sdCapsule(ax, y, z, 0.34f, -0.84f, -0.66f, 1.08f, -1.28f, -0.16f, 0.58f, 0.50f)
        val dSacralUpper = sdEllipsoid(ax - 0.54f, y - (-0.14f), z - (-0.68f), 0.62f, 0.42f, 0.42f)
        val infBridgeSdf = 0.5f * (dSacralUpper - dInfGluteHamstring) + 0.14f
        val infPostBlend = smoothStep(-0.18f, -0.58f, z) * smoothStep(0.08f, -0.56f, y)
        val sSdf = baseSdf + (infBridgeSdf - baseSdf).coerceAtLeast(0f) * (0.28f * infPostBlend)

        val sCombined = smin(sSdf, sCore, 0.28f)
        val postMattressEase = smoothStep(-0.24f, -0.90f, z) * smoothStep(-0.18f, -1.16f, y)
        val bandWidth = 0.70f + 0.48f * postMattressEase
        var w = if (sCombined > 0f) {
            c1BoundedRamp(sCombined / bandWidth, a0 = 0.10f, a1 = 0.28f)
        } else {
            0f
        }

        val deepBackPitchDamp = smoothStep(-0.34f, -0.84f, z) * smoothStep(-1.46f, -0.68f, y)
        w *= (1f - 0.56f * deepBackPitchDamp)

        // Broad C2-smooth sub-anal & inferomedial gluteal bridge floor spanning ALL |x| >= 0 below anus
        val infY = smoothStep(-0.42f, -0.84f, y) * (1f - smoothStep(-1.18f, -1.56f, y))
        val infZ = smoothStep(-0.04f, -0.32f, z) * (1f - smoothStep(-0.78f, -1.10f, z))
        val coreRamp = c1BoundedRamp(sCore / 0.46f, a0 = 0.10f, a1 = 0.26f)
        val wInfFloor = 0.30f * coreRamp * infY * infZ
        if (wInfFloor > 1e-5f) {
            val k = 0.08f
            val h = (k - abs(w - wInfFloor)).coerceAtLeast(0f) / k
            w = (max(w, wInfFloor) + h * h * (0.25f * k) * smoothStep(0f, 0.04f, wInfFloor)).coerceIn(0f, 1f)
        }

        val gluteBase = 0.085f * quinticStep(0f, 0.44f, sCore) *
            smoothStep(-0.28f, -0.68f, z) *
            smoothStep(0.08f, -0.46f, y) *
            (1f - smoothStep(-1.06f, -1.38f, y))
        w = w + gluteBase * (1f - w)

        val lowerLimbFull = smoothStep(-1.52f, -2.28f, y)
        w = w + lowerLimbFull * (1f - w)
        return if (w > 0.001f) w.coerceIn(0f, 1f) else 0f
    }

    class LegSkinCache(
        val bodyVertIndices: IntArray,
        val bodyBasePosNorm: FloatArray,
        val bodyWeights: FloatArray,
        val bodySides: FloatArray,
        val bodyKneeShiftWeights: FloatArray,
        val bodyKneeNormalTilt: FloatArray,
        val bodyHipSwingWeights: FloatArray,
        val bodyHipSwingKneeShiftWeights: FloatArray,
        val bodyHipSwingKneeNormalTilt: FloatArray,
        val bodyIkHipW: FloatArray,
        val bodyIkUpperThighHipW: FloatArray,
        val bodyIkFullFrontThighHipW: FloatArray,
        val bodyIkShinW: FloatArray,
        val bodyIkFootW: FloatArray,
        val bodyIkHFem: FloatArray,
        val bodyIkUpperThighHFem: FloatArray,
        val bodyIkFullFrontThighHFem: FloatArray,
        val toesBasePosNorm: FloatArray,
        val toesSides: FloatArray,
        val toeNailStartVert: Int,
        val toeNailsBasePosNorm: FloatArray,
        val toeNailsSides: FloatArray,
        // Compact v51.0 pelvic/upper-thigh transition band triangles & vertex weights for fast
        // area-weighted geometric normal continuity under non-rigid hip-weight shear!
        val fullFrontNormalTris: IntArray = IntArray(0),
        val fullFrontNormalVerts: IntArray = IntArray(0),
        val fullFrontNormalBlendW: FloatArray = FloatArray(0),
        // v53.0 Proximal medial thigh volume zone geometric normal blend weights (strictly unused when strength == 0)
        val proximalMedialNormalBlendW: FloatArray = FloatArray(0),
        // v56.0 Superior medial root normal blend weights (strictly unused when superiorReach == 0 && femoralInfluence == 0)
        val proximalSuperiorNormalBlendW: FloatArray = FloatArray(0),
        // v57.0 Geometry-aware SDF thigh-vs-pelvis ownership hip weights & geometric normal blend weights
        // (strictly unused when betaRealismSdfThighOwnership == false, preserving v56.0 bit-identically)
        val bodyIkSdfThighOwnershipHipW: FloatArray = FloatArray(0),
        val sdfOwnershipNormalBlendW: FloatArray = FloatArray(0),
        // v58.0 Clean signed-distance SDF thigh-pelvis ownership ring + separated rest-space diagnostic caches
        // (strictly unused when betaRealismCleanSdfThighRing == false, preserving v57.0 bit-identically)
        val bodyIkCleanSdfOwnershipHipW: FloatArray = FloatArray(0),
        val bodyRawSdfOwnershipW: FloatArray = FloatArray(0),
        val bodyPelvicCoreProtectionW: FloatArray = FloatArray(0),
        val cleanSdfOwnershipNormalBlendW: FloatArray = FloatArray(0),
        // v60.0 Gluteal-femoral structural continuity rest-space hip weights, depth-aware core mask,
        // gluteal-bridge ownership diagnostic cache, and posterior shear-band normal blend weights
        // (strictly unused when betaRealismGlutealFemoralContinuity == false, preserving v58.0 bit-identically)
        val bodyIkGluteContinuityHipW: FloatArray = FloatArray(0),
        val bodyGluteContinuityCoreProtW: FloatArray = FloatArray(0),
        val bodyGluteBridgeOwnW: FloatArray = FloatArray(0),
        val gluteContinuityNormalBlendW: FloatArray = FloatArray(0),
        // v61.0 Inferomedial gluteal & perianal soft-tissue coupling rest-space caches
        // (strictly unused when betaRealismInferomedialGlutealCoupling == false, preserving v60.0 bit-identically)
        val bodyIkInferomedialGluteHipW: FloatArray = FloatArray(0),
        val bodyInferomedialCoreProtW: FloatArray = FloatArray(0),
        val inferomedialNormalBlendW: FloatArray = FloatArray(0),
        // v62.0 Pelvic-thigh seam & root continuity rest-space caches
        // (strictly unused when betaRealismPelvicSeamContinuity == false, preserving v61.0 bit-identically)
        val bodyIkPelvicSeamContHipW: FloatArray = FloatArray(0),
        val bodyPelvicSeamContCoreProtW: FloatArray = FloatArray(0),
        val pelvicSeamContNormalBlendW: FloatArray = FloatArray(0),
        // v63.0 Inferior gluteal & pelvic seam reconciliation rest-space caches
        // (strictly unused when betaRealismInferiorGlutealReconcile == false, preserving v62.0 bit-identically)
        val bodyIkInfGluteReconcileHipW: FloatArray = FloatArray(0),
        val bodyInfGluteReconcileCoreProtW: FloatArray = FloatArray(0),
        val infGluteReconcileNormalBlendW: FloatArray = FloatArray(0),
        // v64.0 Refined core-mask smoothing, inferior gluteal curvature, and knee extension correction caches
        // (strictly unused when v64 flags are false, preserving v63.0 bit-identically)
        val bodyIkV64RefinedHipW: FloatArray = FloatArray(0),
        val bodyV64RefinedCoreProtW: FloatArray = FloatArray(0),
        val v64RefinedNormalBlendW: FloatArray = FloatArray(0),
        val bodyIkShinWV64: FloatArray = FloatArray(0),
        val bodyIkKneeFrontness: FloatArray = FloatArray(0),
        val kneeNormalTris: IntArray = IntArray(0),
        val kneeNormalVerts: IntArray = IntArray(0),
        val kneeNormalBlendW: FloatArray = FloatArray(0),
        // v65.0 Precomputed inferomedial gluteal volumetric displacement & normal blend caches
        // (strictly unused when betaRealismInferomedialGlutealVolume == false or strength == 0)
        val bodyV65InfGluteVolDx: FloatArray = FloatArray(0),
        val bodyV65InfGluteVolDy: FloatArray = FloatArray(0),
        val bodyV65InfGluteVolDz: FloatArray = FloatArray(0),
        val bodyV65InfGluteVolW: FloatArray = FloatArray(0),
        val v65InfGluteVolNormalBlendW: FloatArray = FloatArray(0),
        // v66.0 Precomputed distributed gluteal volumetric displacement & normal blend caches
        // (strictly unused when betaRealismDistributedGlutealVolume == false, preserving v65 bit-identically)
        val bodyV66DistGluteVolDx: FloatArray = FloatArray(0),
        val bodyV66DistGluteVolDy: FloatArray = FloatArray(0),
        val bodyV66DistGluteVolDz: FloatArray = FloatArray(0),
        val bodyV66DistGluteVolW: FloatArray = FloatArray(0),
        val v66DistGluteVolNormalBlendW: FloatArray = FloatArray(0)
    ) {
        // Reusable zero-allocation scratch buffers for geometric normal accumulation passes
        internal var normalAccNx: FloatArray = FloatArray(0)
        internal var normalAccNy: FloatArray = FloatArray(0)
        internal var normalAccNz: FloatArray = FloatArray(0)

        internal fun ensureNormalAccumulators(vCount: Int) {
            if (normalAccNx.size < vCount) {
                normalAccNx = FloatArray(vCount)
                normalAccNy = FloatArray(vCount)
                normalAccNz = FloatArray(vCount)
            }
        }
    }

    fun buildLegSkinCache(
        bodyMesh: DynamicGlMesh,
        toesMesh: DynamicGlMesh,
        nailsMesh: DynamicGlMesh,
        toeNailStartVert: Int
    ): LegSkinCache {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData

        val idxBuf = IntArray(bodyMesh.vertexCount)
        val weightBuf = FloatArray(bodyMesh.vertexCount)
        val sideBuf = FloatArray(bodyMesh.vertexCount)
        val kneeWeightBuf = FloatArray(bodyMesh.vertexCount)
        val kneeTiltBuf = FloatArray(bodyMesh.vertexCount)
        val hipSwingWeightBuf = FloatArray(bodyMesh.vertexCount)
        val hipSwingKneeWeightBuf = FloatArray(bodyMesh.vertexCount)
        val hipSwingKneeTiltBuf = FloatArray(bodyMesh.vertexCount)
        val ikHipWBuf = FloatArray(bodyMesh.vertexCount)
        val ikUpperThighHipWBuf = FloatArray(bodyMesh.vertexCount)
        val ikFullFrontThighHipWBuf = FloatArray(bodyMesh.vertexCount)
        val ikSdfThighOwnershipHipWBuf = FloatArray(bodyMesh.vertexCount)
        val ikCleanSdfOwnershipHipWBuf = FloatArray(bodyMesh.vertexCount)
        val rawSdfOwnershipWBuf = FloatArray(bodyMesh.vertexCount)
        val pelvicCoreProtectionWBuf = FloatArray(bodyMesh.vertexCount)
        val ikGluteContinuityHipWBuf = FloatArray(bodyMesh.vertexCount)
        val gluteContinuityCoreProtWBuf = FloatArray(bodyMesh.vertexCount)
        val gluteBridgeOwnWBuf = FloatArray(bodyMesh.vertexCount)
        val ikInferomedialGluteHipWBuf = FloatArray(bodyMesh.vertexCount)
        val inferomedialCoreProtWBuf = FloatArray(bodyMesh.vertexCount)
        val ikPelvicSeamContHipWBuf = FloatArray(bodyMesh.vertexCount)
        val pelvicSeamContCoreProtWBuf = FloatArray(bodyMesh.vertexCount)
        val ikInfGluteReconcileHipWBuf = FloatArray(bodyMesh.vertexCount)
        val infGluteReconcileCoreProtWBuf = FloatArray(bodyMesh.vertexCount)
        val ikV64RefinedHipWBuf = FloatArray(bodyMesh.vertexCount)
        val v64RefinedCoreProtWBuf = FloatArray(bodyMesh.vertexCount)
        val v65InfGluteVolDxBuf = FloatArray(bodyMesh.vertexCount)
        val v65InfGluteVolDyBuf = FloatArray(bodyMesh.vertexCount)
        val v65InfGluteVolDzBuf = FloatArray(bodyMesh.vertexCount)
        val v65InfGluteVolWBuf = FloatArray(bodyMesh.vertexCount)
        val v66DistGluteVolDxBuf = FloatArray(bodyMesh.vertexCount)
        val v66DistGluteVolDyBuf = FloatArray(bodyMesh.vertexCount)
        val v66DistGluteVolDzBuf = FloatArray(bodyMesh.vertexCount)
        val v66DistGluteVolWBuf = FloatArray(bodyMesh.vertexCount)
        val v65Tmp4 = FloatArray(4)
        val ikShinWBuf = FloatArray(bodyMesh.vertexCount)
        val ikShinWV64Buf = FloatArray(bodyMesh.vertexCount)
        val ikKneeFrontnessBuf = FloatArray(bodyMesh.vertexCount)
        val ikFootWBuf = FloatArray(bodyMesh.vertexCount)
        val ikHFemBuf = FloatArray(bodyMesh.vertexCount)
        val ikUpperThighHFemBuf = FloatArray(bodyMesh.vertexCount)
        val ikFullFrontThighHFemBuf = FloatArray(bodyMesh.vertexCount)
        var count = 0

        // Femur bone vector in +X half-space (Hip -> Knee) from shared bind joints
        val fdx = KNEE_BIND_AX - HIP_PIVOT_AX
        val fdy = KNEE_BIND_Y - HIP_PIVOT_Y
        val fdz = KNEE_BIND_Z - HIP_PIVOT_Z
        val fLen2 = fdx * fdx + fdy * fdy + fdz * fdz

        // v46.0 Beta anatomical femur bone vector from the true hip-bone socket -> Knee
        val fdxU = KNEE_BIND_AX - HIP_UPPER_PIVOT_AX
        val fdyU = KNEE_BIND_Y - HIP_UPPER_PIVOT_Y
        val fdzU = KNEE_BIND_Z - HIP_UPPER_PIVOT_Z
        val fLenU2 = fdxU * fdxU + fdyU * fdyU + fdzU * fdzU

        // v48.0 Beta anatomical medial acetabulum femur bone vector -> Knee
        val fdxF = KNEE_BIND_AX - HIP_FULL_FRONT_AX
        val fdyF = KNEE_BIND_Y - HIP_FULL_FRONT_Y
        val fdzF = KNEE_BIND_Z - HIP_FULL_FRONT_Z
        val fLenF2 = fdxF * fdxF + fdyF * fdyF + fdzF * fdzF

        // Tibia bone vector in +X half-space (Knee -> Ankle) for 2-bone IK ankle/foot transition
        val tdx = ANKLE_BIND_AX - KNEE_BIND_AX
        val tdy = ANKLE_BIND_Y - KNEE_BIND_Y
        val tdz = ANKLE_BIND_Z - KNEE_BIND_Z
        val tLen2 = tdx * tdx + tdy * tdy + tdz * tdz

        // Hip -> Ankle unit chord separates the entire femur (dot < 0) from the entire tibia (dot > 0)
        // cleanly across both the anterior patella and posterior popliteal knee crease
        val hadx = ANKLE_BIND_AX - HIP_PIVOT_AX
        val hady = ANKLE_BIND_Y - HIP_PIVOT_Y
        val hadz = ANKLE_BIND_Z - HIP_PIVOT_Z
        val haLen = sqrt(hadx * hadx + hady * hady + hadz * hadz).coerceAtLeast(1e-5f)
        val sepDirX = hadx / haLen
        val sepDirY = hady / haLen
        val sepDirZ = hadz / haLen

        // v64.0 Unit anterior patellar bisector at the bind knee: normalize(uFem - uTib) points straight
        // out the front of the kneecap (+Z/-Y/+X), distinguishing anterior patella (frontness -> 1)
        // from posterior popliteal fossa (frontness -> 0) for anti-compression asymmetric knee blending.
        val fLenBind = sqrt(fLen2).coerceAtLeast(1e-5f)
        val tLenBind = sqrt(tLen2).coerceAtLeast(1e-5f)
        val patRawX = fdx / fLenBind - tdx / tLenBind
        val patRawY = fdy / fLenBind - tdy / tLenBind
        val patRawZ = fdz / fLenBind - tdz / tLenBind
        val patLen = sqrt(patRawX * patRawX + patRawY * patRawY + patRawZ * patRawZ).coerceAtLeast(1e-5f)
        val patDirX = patRawX / patLen
        val patDirY = patRawY / patLen
        val patDirZ = patRawZ / patLen

        for (i in 0 until bodyMesh.vertexCount) {
            val base = i * stride
            val x = bData[base]
            val y = bData[base + 1]
            val z = bData[base + 2]
            if (y > 1.42f) continue

            val ax = abs(x)
            // Keep resting forearm, wrist & palm strictly stationary without slicing outer upper-thigh skin!
            if (isRestingHandOrDistalForearm(ax, y, z)) continue
            val inUpperBetaBand = y > 0.44f
            // Strictly exclude arm vertices above y = 0.44f so ArmSkinCache and LegSkinCache stay 100% disjoint
            if (inUpperBetaBand && evaluateArmVsTorsoWeight(x, y, z) > 0.001f) continue

            // 3D anterior pelvic collar guard (v29.0): keeps actual anterior pelvic-collar attachment
            // vertices 100% pinned (zero vulva-patch seam drift or Seam D bridge leakage) and feathers
            // neighboring pelvic-collar vertices gently across the inguinal crease, while freeing
            // forward inner-thigh tissue once clear of the anterior pelvic surface in depth (+Z).
            // Applied identically to both spread (w) and planted-knee (kw) weights so strong inward
            // squeezes never fold the upper inner thigh.
            val ovalR = sqrt((x / PATCH_RX).let { it * it } + ((y - PATCH_CENTER_Y) / PATCH_RY).let { it * it })
            val collarSurfaceZ = 0.56f
            val collarDzNorm = max(0f, z - collarSurfaceZ) / 0.30f
            val collarDist3d = sqrt(ovalR * ovalR + collarDzNorm * collarDzNorm)
            val inLegacyCollar = collarDist3d <= 1.05f

            val hFem = ((ax - HIP_PIVOT_AX) * fdx + (y - HIP_PIVOT_Y) * fdy + (z - HIP_PIVOT_Z) * fdz) / fLen2
            val hFemUpper = ((ax - HIP_UPPER_PIVOT_AX) * fdxU + (y - HIP_UPPER_PIVOT_Y) * fdyU + (z - HIP_UPPER_PIVOT_Z) * fdzU) / fLenU2
            val hFemFull = ((ax - HIP_FULL_FRONT_AX) * fdxF + (y - HIP_FULL_FRONT_Y) * fdyF + (z - HIP_FULL_FRONT_Z) * fdzF) / fLenF2
            val patchGuard = smoothStep(1.05f, 1.68f, collarDist3d)
            val groinYGuard = smoothStep(0.38f, -0.58f, y)
            val femRamp = smoothStep(0.10f, 0.54f, hFem)
            val lowerLimbFull = smoothStep(-1.25f, -1.98f, y)
            val w = if (inLegacyCollar || inUpperBetaBand) 0f else max(femRamp * groinYGuard, lowerLimbFull) * patchGuard

            // v30.0–v34.0 Beta ("Hip-anchored thigh swing" + 2-bone IK): preserves exact 3D pelvic collar
            // guard (collarDist3d <= 1.05 pinned) while smoothly distributing hip-joint skinning from the
            // authored hip pivot along the femur, transitioning cleanly across the knee plane into the shin
            // and across the malleoli into the cushion-grounded foot frame.
            val lateralFemurFactor = smoothStep(0.76f, 1.44f, ax)
            val hipSwingPelvisGuard = smoothStep(0.42f, -0.14f, y)
            val hipSwingFemRamp = smoothStep(-0.04f, 0.34f, hFem)
            val wHipSwingFull = max(hipSwingFemRamp * hipSwingPelvisGuard, lowerLimbFull) * patchGuard
            val wHipSwing = if (inLegacyCollar || inUpperBetaBand) 0f else w + (wHipSwingFull - w) * lateralFemurFactor

            // v34.0 Two-bone IK hip-socket weight: single unified C1-smooth field (zero lateral X-cliff!)
            // that keeps Seam D / pelvic collar (collarDist3d <= 1.05) strictly pinned, accounts for BOTH
            // anterior (+Z) and posterior (-Z below the buttock) clearance from the anterior vulva patch
            // so the back and outside of the upper thigh swing smoothly with the hip (no stationary band
            // below the buttock!), while preserving 0/0 inner-thigh foldover at max squeeze (-0.84/-1.12).
            val postThighDz = max(0f, 0.22f - z) *
                smoothStep(0.68f, 1.15f, ax) *
                smoothStep(-0.56f, -1.08f, y)
            val ikCollarDist = sqrt(collarDist3d * collarDist3d + (postThighDz / 0.42f).let { it * it })
            val collarExcess = (ikCollarDist - 1.05f).coerceAtLeast(0f)
            val zDamp = 1f / (1f + 0.17f * collarDzNorm)
            val ikGuardT = (collarExcess * zDamp / 1.92f).coerceIn(0f, 1f)
            val ikPatchGuard = 0.45f * ikGuardT + 0.55f * (ikGuardT * ikGuardT * (3f - 2f * ikGuardT))
            val ikPelvisYGuard = smoothStep(0.42f, -0.24f, y)
            val ikFemRamp = smoothStep(-0.04f, 0.36f, hFem)
            val wIkHip = if (inLegacyCollar || inUpperBetaBand) 0f else max(ikFemRamp * ikPelvisYGuard, lowerLimbFull) * ikPatchGuard

            // v46.0 internal legacy pivot weight (kept for bit-identical test coverage)
            val yInguinal = 0.44f + 0.64f * smoothStep(0.62f, 1.76f, ax)
            val upperPelvisYGuard = smoothStep(yInguinal + 0.28f, yInguinal - 0.34f, y)
            val upperFemRamp = smoothStep(-0.14f, 0.14f, hFemUpper)
            val upperPostThighDz = max(0f, 0.22f - z) *
                smoothStep(0.84f, 1.48f, ax) *
                smoothStep(-0.62f, -1.24f, y)
            val upperIkCollarDist = sqrt(collarDist3d * collarDist3d + (upperPostThighDz / 0.78f).let { it * it })
            val upperCollarExcess = (upperIkCollarDist - 1.07f).coerceAtLeast(0f)
            val upperGuardT = (upperCollarExcess * zDamp / 1.68f).coerceIn(0f, 1f)
            val upperPatchGuard = 0.45f * upperGuardT + 0.55f * (upperGuardT * upperGuardT * (3f - 2f * upperGuardT))
            val wIkUpperThigh = if (inLegacyCollar) 0f else max(upperFemRamp * upperPelvisYGuard, lowerLimbFull) * upperPatchGuard

            // v48.0 Beta ("Full front-thigh hip mobility"): shared C1 weight across both blossomBodyMesh
            // and the peripheral outer skin skirt of blossomVulvaPatchMesh!
            val wIkFullFrontThigh = evaluateFullFrontThighHipWeight(x, y, z)
            // v57.0 Beta ("SDF thigh-pelvis ownership"): geometry-aware 3D SDF thigh-vs-pelvis ownership
            val wIkSdfThighOwnership = evaluateSdfThighPelvisHipWeight(x, y, z)
            // v58.0 Beta ("Anatomical thigh-pelvis ring"): clean signed-distance SDF ownership + narrow core mask
            val wIkCleanSdfOwnership = evaluateCleanSdfThighPelvisHipWeight(x, y, z)
            // v60.0 Beta ("Gluteal-femoral structural continuity"): continuous posterior gluteal-to-femoral ownership
            val wIkGluteContinuity = evaluateGlutealFemoralContinuityHipWeight(x, y, z)
            // v61.0 Beta ("Inferomedial gluteal coupling"): localized perianal & inferomedial gluteal coupling
            val wIkInferomedialGlute = evaluateInferomedialGlutealHipWeight(x, y, z)
            // v62.0 Beta ("Pelvic-thigh seam & root continuity"): unified superior-medial root & pincer-free inferior continuity
            val wIkPelvicSeamCont = evaluatePelvicSeamContinuityHipWeight(x, y, z)
            // v63.0 Beta ("Inferior gluteal & pelvic seam reconciliation"): terminated sub-anal core + bilateral-safe continuous arch
            val wIkInfGluteReconcile = evaluateInferiorGlutealReconcileHipWeight(x, y, z)
            // v64.0 Beta ("Core mask & gluteal contour refinement"): broad C2 quintic core transition
            val wIkV64Refined = evaluateV64RefinedHipWeight(x, y, z)
            // v65.0 Beta ("Inferomedial gluteal volume refinement"): precomputed localized volumetric field
            evaluateV65InferomedialGlutealVolumeDisplacement(
                x, y, z, bData[base + 3], bData[base + 4], bData[base + 5], false, v65Tmp4
            )
            val v65Dx = v65Tmp4[0]; val v65Dy = v65Tmp4[1]; val v65Dz = v65Tmp4[2]; val wV65InfGluteVol = v65Tmp4[3]
            // v66.0 Beta ("Distributed gluteal volume refinement"): precomputed broad overlapping volumetric field
            evaluateV66DistributedGlutealVolumeDisplacement(
                x, y, z, bData[base + 3], bData[base + 4], bData[base + 5], false, v65Tmp4
            )
            val v66Dx = v65Tmp4[0]; val v66Dy = v65Tmp4[1]; val v66Dz = v65Tmp4[2]; val wV66DistGluteVol = v65Tmp4[3]

            if (w > 0.001f || wHipSwing > 0.001f || wIkHip > 0.001f || wIkUpperThigh > 0.001f ||
                wIkFullFrontThigh > 0.001f || wIkSdfThighOwnership > 0.001f || wIkCleanSdfOwnership > 0.001f ||
                wIkGluteContinuity > 0.001f || wIkInferomedialGlute > 0.001f || wIkPelvicSeamCont > 0.001f ||
                wIkInfGluteReconcile > 0.001f || wIkV64Refined > 0.001f || wV65InfGluteVol > 0.001f ||
                wV66DistGluteVol > 0.001f
            ) {
                // Planted-foot knee/upper-leg shift weight: 0 at pelvis & vulva, rises smoothly to 1.0 at knee,
                // and tapers cleanly back to 0.0 above ankle/foot (y <= -3.86) so feet stay 100% planted!
                val ankleAnchor = smoothStep(-3.86f, -2.56f, y)
                val thighRamp = smoothStep(0.18f, 0.94f, hFem) * groinYGuard * patchGuard
                val kw = if (w > 0.001f) (thighRamp * ankleAnchor).coerceIn(0f, 1f) else 0f
                val tiltDir = (smoothStep(KNEE_BIND_Y - 0.26f, KNEE_BIND_Y + 0.28f, y) * 2f - 1f) * kw

                val femLinear = max(hFem.coerceIn(0f, 1f), smoothStep(-1.80f, -2.50f, y))
                val hipRootEase = smoothStep(0.02f, 0.22f, hFem)
                val kwHipSwingFull = (femLinear * (0.20f + 0.80f * hipRootEase) * hipSwingPelvisGuard * patchGuard * ankleAnchor).coerceIn(0f, 1f)
                val kwHipSwing = if (wHipSwing > 0.001f) {
                    (kw + (kwHipSwingFull - kw) * lateralFemurFactor).coerceIn(0f, 1f)
                } else 0f
                val tiltDirHipSwing = (smoothStep(KNEE_BIND_Y - 0.26f, KNEE_BIND_Y + 0.28f, y) * 2f - 1f) * kwHipSwing

                // v34.0 Two-bone IK knee & foot transition weights centered on shared bind joints:
                // - wIkShin: smooth knee transition centered on authored knee plane
                // - wIkShinV64: v64.0 asymmetric anti-compression knee transition (wide 0.84 anterior patellar
                //   half-span lowers peak dw/ds from 2.08 -> 0.76 so full extension stays strictly positive-Jacobian!)
                // - wIkFoot: smooth malleoli/heel-to-instep transition (captures posterior heel at y=-4.06!)
                val kneePlaneProj = (ax - KNEE_BIND_AX) * sepDirX + (y - KNEE_BIND_Y) * sepDirY + (z - KNEE_BIND_Z) * sepDirZ
                val wIkShin = smoothStep(-0.36f, 0.36f, kneePlaneProj)
                val patProj = (ax - KNEE_BIND_AX) * patDirX + (y - KNEE_BIND_Y) * patDirY + (z - KNEE_BIND_Z) * patDirZ
                val kneeFrontness = smoothStep(-0.18f, 0.24f, patProj)
                val kneeHalfSpan = 0.56f + 0.28f * kneeFrontness
                val tKnee = ((kneePlaneProj + kneeHalfSpan) / (2f * kneeHalfSpan)).coerceIn(0f, 1f)
                val wIkShinV64 = (0.44f * tKnee + 0.56f * (tKnee * tKnee * (3f - 2f * tKnee))).coerceIn(0f, 1f)
                val hTib = ((ax - KNEE_BIND_AX) * tdx + (y - KNEE_BIND_Y) * tdy + (z - KNEE_BIND_Z) * tdz) / tLen2
                val wIkFoot = max(smoothStep(0.87f, 1.02f, hTib), smoothStep(-4.18f, -4.34f, y))

                idxBuf[count] = i
                weightBuf[count] = if (w > 0.001f) w.coerceIn(0f, 1f) else 0f
                sideBuf[count] = if (x >= 0f) 1f else -1f
                kneeWeightBuf[count] = kw
                kneeTiltBuf[count] = tiltDir
                hipSwingWeightBuf[count] = if (wHipSwing > 0.001f) wHipSwing.coerceIn(0f, 1f) else 0f
                hipSwingKneeWeightBuf[count] = kwHipSwing
                hipSwingKneeTiltBuf[count] = tiltDirHipSwing
                ikHipWBuf[count] = if (wIkHip > 0.001f) wIkHip.coerceIn(0f, 1f) else 0f
                ikUpperThighHipWBuf[count] = if (wIkUpperThigh > 0.001f) wIkUpperThigh.coerceIn(0f, 1f) else 0f
                ikFullFrontThighHipWBuf[count] = if (wIkFullFrontThigh > 0.001f) wIkFullFrontThigh.coerceIn(0f, 1f) else 0f
                ikSdfThighOwnershipHipWBuf[count] = if (wIkSdfThighOwnership > 0.001f) wIkSdfThighOwnership.coerceIn(0f, 1f) else 0f
                ikCleanSdfOwnershipHipWBuf[count] = if (wIkCleanSdfOwnership > 0.001f) wIkCleanSdfOwnership.coerceIn(0f, 1f) else 0f
                rawSdfOwnershipWBuf[count] = evaluateRawSdfThighOwnership(x, y, z)
                pelvicCoreProtectionWBuf[count] = evaluateAnatomicalPelvicCoreProtection(x, y, z)
                ikGluteContinuityHipWBuf[count] = if (wIkGluteContinuity > 0.001f) wIkGluteContinuity.coerceIn(0f, 1f) else 0f
                gluteContinuityCoreProtWBuf[count] = evaluateGlutealContinuityCoreProtection(x, y, z)
                gluteBridgeOwnWBuf[count] = evaluateGlutealFemoralBridgeOwnership(x, y, z)
                ikInferomedialGluteHipWBuf[count] = if (wIkInferomedialGlute > 0.001f) wIkInferomedialGlute.coerceIn(0f, 1f) else 0f
                inferomedialCoreProtWBuf[count] = evaluateInferomedialGlutealCoreProtection(x, y, z)
                ikPelvicSeamContHipWBuf[count] = if (wIkPelvicSeamCont > 0.001f) wIkPelvicSeamCont.coerceIn(0f, 1f) else 0f
                pelvicSeamContCoreProtWBuf[count] = evaluatePelvicSeamContinuityCoreProtection(x, y, z)
                ikInfGluteReconcileHipWBuf[count] = if (wIkInfGluteReconcile > 0.001f) wIkInfGluteReconcile.coerceIn(0f, 1f) else 0f
                infGluteReconcileCoreProtWBuf[count] = evaluateInferiorGlutealReconcileCoreProtection(x, y, z)
                ikV64RefinedHipWBuf[count] = if (wIkV64Refined > 0.001f) wIkV64Refined.coerceIn(0f, 1f) else 0f
                v64RefinedCoreProtWBuf[count] = evaluateV64RefinedCoreProtection(x, y, z)
                v65InfGluteVolDxBuf[count] = v65Dx
                v65InfGluteVolDyBuf[count] = v65Dy
                v65InfGluteVolDzBuf[count] = v65Dz
                v65InfGluteVolWBuf[count] = wV65InfGluteVol
                v66DistGluteVolDxBuf[count] = v66Dx
                v66DistGluteVolDyBuf[count] = v66Dy
                v66DistGluteVolDzBuf[count] = v66Dz
                v66DistGluteVolWBuf[count] = wV66DistGluteVol
                ikShinWBuf[count] = wIkShin
                ikShinWV64Buf[count] = wIkShinV64
                ikKneeFrontnessBuf[count] = kneeFrontness
                ikFootWBuf[count] = wIkFoot
                ikHFemBuf[count] = hFem
                ikUpperThighHFemBuf[count] = hFemUpper
                ikFullFrontThighHFemBuf[count] = hFemFull
                count++
            }
        }

        val bodyIndices = idxBuf.copyOf(count)
        val bodyWeights = weightBuf.copyOf(count)
        val bodySides = sideBuf.copyOf(count)
        val bodyKneeWeights = kneeWeightBuf.copyOf(count)
        val bodyKneeTilt = kneeTiltBuf.copyOf(count)
        val bodyHipSwingWeights = hipSwingWeightBuf.copyOf(count)
        val bodyHipSwingKneeWeights = hipSwingKneeWeightBuf.copyOf(count)
        val bodyHipSwingKneeTilt = hipSwingKneeTiltBuf.copyOf(count)
        val bodyIkHipW = ikHipWBuf.copyOf(count)
        val bodyIkUpperThighHipW = ikUpperThighHipWBuf.copyOf(count)
        val bodyIkFullFrontThighHipW = ikFullFrontThighHipWBuf.copyOf(count)
        val bodyIkSdfThighOwnershipHipW = ikSdfThighOwnershipHipWBuf.copyOf(count)
        val bodyIkCleanSdfOwnershipHipW = ikCleanSdfOwnershipHipWBuf.copyOf(count)
        val bodyRawSdfOwnershipW = rawSdfOwnershipWBuf.copyOf(count)
        val bodyPelvicCoreProtectionW = pelvicCoreProtectionWBuf.copyOf(count)
        val bodyIkGluteContinuityHipW = ikGluteContinuityHipWBuf.copyOf(count)
        val bodyGluteContinuityCoreProtW = gluteContinuityCoreProtWBuf.copyOf(count)
        val bodyGluteBridgeOwnW = gluteBridgeOwnWBuf.copyOf(count)
        val bodyIkInferomedialGluteHipW = ikInferomedialGluteHipWBuf.copyOf(count)
        val bodyInferomedialCoreProtW = inferomedialCoreProtWBuf.copyOf(count)
        val bodyIkPelvicSeamContHipW = ikPelvicSeamContHipWBuf.copyOf(count)
        val bodyPelvicSeamContCoreProtW = pelvicSeamContCoreProtWBuf.copyOf(count)
        val bodyIkInfGluteReconcileHipW = ikInfGluteReconcileHipWBuf.copyOf(count)
        val bodyInfGluteReconcileCoreProtW = infGluteReconcileCoreProtWBuf.copyOf(count)
        val bodyIkV64RefinedHipW = ikV64RefinedHipWBuf.copyOf(count)
        val bodyV64RefinedCoreProtW = v64RefinedCoreProtWBuf.copyOf(count)
        val bodyV65InfGluteVolDx = v65InfGluteVolDxBuf.copyOf(count)
        val bodyV65InfGluteVolDy = v65InfGluteVolDyBuf.copyOf(count)
        val bodyV65InfGluteVolDz = v65InfGluteVolDzBuf.copyOf(count)
        val bodyV65InfGluteVolW = v65InfGluteVolWBuf.copyOf(count)
        val bodyV66DistGluteVolDx = v66DistGluteVolDxBuf.copyOf(count)
        val bodyV66DistGluteVolDy = v66DistGluteVolDyBuf.copyOf(count)
        val bodyV66DistGluteVolDz = v66DistGluteVolDzBuf.copyOf(count)
        val bodyV66DistGluteVolW = v66DistGluteVolWBuf.copyOf(count)
        val bodyIkShinW = ikShinWBuf.copyOf(count)
        val bodyIkShinWV64 = ikShinWV64Buf.copyOf(count)
        val bodyIkKneeFrontness = ikKneeFrontnessBuf.copyOf(count)
        val bodyIkFootW = ikFootWBuf.copyOf(count)
        val bodyIkHFem = ikHFemBuf.copyOf(count)
        val bodyIkUpperThighHFem = ikUpperThighHFemBuf.copyOf(count)
        val bodyIkFullFrontThighHFem = ikFullFrontThighHFemBuf.copyOf(count)
        val bodyBase = FloatArray(count * 6)
        for (k in 0 until count) {
            val src = bodyIndices[k] * stride
            val dst = k * 6
            bodyBase[dst] = bData[src]; bodyBase[dst + 1] = bData[src + 1]; bodyBase[dst + 2] = bData[src + 2]
            bodyBase[dst + 3] = bData[src + 3]; bodyBase[dst + 4] = bData[src + 4]; bodyBase[dst + 5] = bData[src + 5]
        }

        val tData = toesMesh.vertexData
        val toesBase = FloatArray(toesMesh.vertexCount * 6)
        val toesSides = FloatArray(toesMesh.vertexCount)
        for (i in 0 until toesMesh.vertexCount) {
            val src = i * stride
            val dst = i * 6
            toesBase[dst] = tData[src]; toesBase[dst + 1] = tData[src + 1]; toesBase[dst + 2] = tData[src + 2]
            toesBase[dst + 3] = tData[src + 3]; toesBase[dst + 4] = tData[src + 4]; toesBase[dst + 5] = tData[src + 5]
            toesSides[i] = if (tData[src] >= 0f) 1f else -1f
        }

        val nData = nailsMesh.vertexData
        val toeNailCount = (nailsMesh.vertexCount - toeNailStartVert).coerceAtLeast(0)
        val toeNailsBase = FloatArray(toeNailCount * 6)
        val toeNailsSides = FloatArray(toeNailCount)
        for (k in 0 until toeNailCount) {
            val src = (toeNailStartVert + k) * stride
            val dst = k * 6
            toeNailsBase[dst] = nData[src]; toeNailsBase[dst + 1] = nData[src + 1]; toeNailsBase[dst + 2] = nData[src + 2]
            toeNailsBase[dst + 3] = nData[src + 3]; toeNailsBase[dst + 4] = nData[src + 4]; toeNailsBase[dst + 5] = nData[src + 5]
            toeNailsSides[k] = if (nData[src] >= 0f) 1f else -1f
        }

        // Precompute compact v51.0–v58.0 pelvic-thigh transition band, proximal/superior medial
        // volume zone, and SDF ownership shear-band triangles for sub-millisecond smooth geometric normals.
        val vCount = bodyMesh.vertexCount
        val vertWFull = FloatArray(vCount)
        val vertWSdf = FloatArray(vCount)
        val vertWCleanSdf = FloatArray(vCount)
        val vertWGluteCont = FloatArray(vCount)
        val vertWInferoGlute = FloatArray(vCount)
        val vertWSeamCont = FloatArray(vCount)
        val vertWInfGluteRec = FloatArray(vCount)
        val vertWV64Ref = FloatArray(vCount)
        val vertWV65Vol = FloatArray(vCount)
        val vertWV66Vol = FloatArray(vCount)
        val vertWShinV64 = FloatArray(vCount)
        val vertMedVolNormW = FloatArray(vCount)
        val vertSupMedNormW = FloatArray(vCount)
        for (k in 0 until count) {
            val v = bodyIndices[k]
            val wFull = bodyIkFullFrontThighHipW[k]
            val wSdf = bodyIkSdfThighOwnershipHipW[k]
            val wCleanSdf = bodyIkCleanSdfOwnershipHipW[k]
            val wGluteCont = bodyIkGluteContinuityHipW[k]
            val wInferoGlute = bodyIkInferomedialGluteHipW[k]
            val wSeamCont = bodyIkPelvicSeamContHipW[k]
            val wInfGluteRec = bodyIkInfGluteReconcileHipW[k]
            val wV64Ref = bodyIkV64RefinedHipW[k]
            vertWFull[v] = wFull
            vertWSdf[v] = wSdf
            vertWCleanSdf[v] = wCleanSdf
            vertWGluteCont[v] = wGluteCont
            vertWInferoGlute[v] = wInferoGlute
            vertWSeamCont[v] = wSeamCont
            vertWInfGluteRec[v] = wInfGluteRec
            vertWV64Ref[v] = wV64Ref
            vertWV65Vol[v] = bodyV65InfGluteVolW[k]
            vertWV66Vol[v] = bodyV66DistGluteVolW[k]
            vertWShinV64[v] = bodyIkShinWV64[k]
            if (wFull > 0.01f) {
                val hF = bodyIkFullFrontThighHFem[k]
                val bOff = k * 6
                val vx = bodyBase[bOff]; val vy = bodyBase[bOff + 1]
                val vAx = abs(vx)
                if (wFull > 0.04f && hF in 0.16f..0.78f && vy in -2.35f..0.38f && vAx in 0.24f..1.52f) {
                    val axialW = smoothStep(0.16f, 0.30f, hF) * (1f - smoothStep(0.56f, 0.78f, hF))
                    val medX = smoothStep(0.24f, 0.46f, vAx) * (1f - smoothStep(1.16f, 1.52f, vAx))
                    val groinW = smoothStep(0.05f, 0.30f, wFull)
                    vertMedVolNormW[v] = (axialW * medX * groinW).coerceIn(0f, 1f)
                }
                if (hF in 0.06f..0.44f && vy in -1.35f..0.48f && vAx in 0.20f..1.25f) {
                    val supAxialW = smoothStep(0.06f, 0.16f, hF) * (1f - smoothStep(0.32f, 0.44f, hF))
                    val supMedX = smoothStep(0.20f, 0.38f, vAx) * (1f - smoothStep(0.95f, 1.25f, vAx))
                    val supGroinW = smoothStep(0.01f, 0.18f, wFull)
                    vertSupMedNormW[v] = (supAxialW * supMedX * supGroinW).coerceIn(0f, 1f)
                }
            }
        }
        val activeNormalVert = BooleanArray(vCount)
        val activeKneeNormalVert = BooleanArray(vCount)
        val triCount = bodyMesh.indexCount / 3
        val idxBufBody = bodyMesh.indexBuffer.duplicate()
        val triSelBuf = IntArray(triCount * 3)
        var triSelLen = 0
        val kneeTriSelBuf = IntArray(triCount * 3)
        var kneeTriSelLen = 0
        idxBufBody.position(0)
        for (t in 0 until triCount) {
            val a = idxBufBody.get().toInt() and 0xFFFF
            val b = idxBufBody.get().toInt() and 0xFFFF
            val c = idxBufBody.get().toInt() and 0xFFFF
            val wa = vertWFull[a]; val wb = vertWFull[b]; val wc = vertWFull[c]
            val minW = min(wa, min(wb, wc))
            val maxW = max(wa, max(wb, wc))
            val inShearBand = maxW > 0.01f && minW < 0.99f
            val sa = vertWSdf[a]; val sb = vertWSdf[b]; val sc = vertWSdf[c]
            val inSdfShearBand = max(sa, max(sb, sc)) > 0.01f && min(sa, min(sb, sc)) < 0.99f
            val ca = vertWCleanSdf[a]; val cb = vertWCleanSdf[b]; val cc = vertWCleanSdf[c]
            val inCleanSdfShearBand = max(ca, max(cb, cc)) > 0.01f && min(ca, min(cb, cc)) < 0.99f
            val ga = vertWGluteCont[a]; val gb = vertWGluteCont[b]; val gc = vertWGluteCont[c]
            val inGluteShearBand = max(ga, max(gb, gc)) > 0.01f && min(ga, min(gb, gc)) < 0.99f
            val ia = vertWInferoGlute[a]; val ib = vertWInferoGlute[b]; val ic = vertWInferoGlute[c]
            val inInferoShearBand = max(ia, max(ib, ic)) > 0.01f && min(ia, min(ib, ic)) < 0.99f
            val va = vertWSeamCont[a]; val vb = vertWSeamCont[b]; val vc = vertWSeamCont[c]
            val inSeamContShearBand = max(va, max(vb, vc)) > 0.01f && min(va, min(vb, vc)) < 0.99f
            val ra = vertWInfGluteRec[a]; val rb = vertWInfGluteRec[b]; val rc = vertWInfGluteRec[c]
            val inInfGluteRecShearBand = max(ra, max(rb, rc)) > 0.01f && min(ra, min(rb, rc)) < 0.99f
            val v64a = vertWV64Ref[a]; val v64b = vertWV64Ref[b]; val v64c = vertWV64Ref[c]
            val inV64RefShearBand = max(v64a, max(v64b, v64c)) > 0.01f && min(v64a, min(v64b, v64c)) < 0.99f
            val inV65VolBand = vertWV65Vol[a] > 0.005f || vertWV65Vol[b] > 0.005f || vertWV65Vol[c] > 0.005f
            val inV66VolBand = vertWV66Vol[a] > 0.002f || vertWV66Vol[b] > 0.002f || vertWV66Vol[c] > 0.002f
            val inMedVolBand = vertMedVolNormW[a] > 0.01f || vertMedVolNormW[b] > 0.01f || vertMedVolNormW[c] > 0.01f ||
                vertSupMedNormW[a] > 0.01f || vertSupMedNormW[b] > 0.01f || vertSupMedNormW[c] > 0.01f
            if (inShearBand || inSdfShearBand || inCleanSdfShearBand || inGluteShearBand || inInferoShearBand || inSeamContShearBand || inInfGluteRecShearBand || inV64RefShearBand || inV65VolBand || inV66VolBand || inMedVolBand) {
                triSelBuf[triSelLen++] = a
                triSelBuf[triSelLen++] = b
                triSelBuf[triSelLen++] = c
                if (wa in 0.01f..0.99f || sa in 0.01f..0.99f || ca in 0.01f..0.99f || ga in 0.01f..0.99f || ia in 0.01f..0.99f || va in 0.01f..0.99f || ra in 0.01f..0.99f || v64a in 0.01f..0.99f || vertWV65Vol[a] > 0.005f || vertWV66Vol[a] > 0.002f || vertMedVolNormW[a] > 0.01f || vertSupMedNormW[a] > 0.01f) activeNormalVert[a] = true
                if (wb in 0.01f..0.99f || sb in 0.01f..0.99f || cb in 0.01f..0.99f || gb in 0.01f..0.99f || ib in 0.01f..0.99f || vb in 0.01f..0.99f || rb in 0.01f..0.99f || v64b in 0.01f..0.99f || vertWV65Vol[b] > 0.005f || vertWV66Vol[b] > 0.002f || vertMedVolNormW[b] > 0.01f || vertSupMedNormW[b] > 0.01f) activeNormalVert[b] = true
                if (wc in 0.01f..0.99f || sc in 0.01f..0.99f || cc in 0.01f..0.99f || gc in 0.01f..0.99f || ic in 0.01f..0.99f || vc in 0.01f..0.99f || rc in 0.01f..0.99f || v64c in 0.01f..0.99f || vertWV65Vol[c] > 0.005f || vertWV66Vol[c] > 0.002f || vertMedVolNormW[c] > 0.01f || vertSupMedNormW[c] > 0.01f) activeNormalVert[c] = true
            }
            val ka = vertWShinV64[a]; val kb = vertWShinV64[b]; val kc = vertWShinV64[c]
            if (max(ka, max(kb, kc)) > 0.01f && min(ka, min(kb, kc)) < 0.99f) {
                kneeTriSelBuf[kneeTriSelLen++] = a
                kneeTriSelBuf[kneeTriSelLen++] = b
                kneeTriSelBuf[kneeTriSelLen++] = c
                if (ka in 0.01f..0.99f) activeKneeNormalVert[a] = true
                if (kb in 0.01f..0.99f) activeKneeNormalVert[b] = true
                if (kc in 0.01f..0.99f) activeKneeNormalVert[c] = true
            }
        }
        idxBufBody.position(0)
        var nVertCount = 0
        var nKneeVertCount = 0
        for (v in 0 until vCount) {
            if (activeNormalVert[v]) nVertCount++
            if (activeKneeNormalVert[v]) nKneeVertCount++
        }
        val fullFrontNormalVerts = IntArray(nVertCount)
        val fullFrontNormalBlendW = FloatArray(nVertCount)
        val proximalMedialNormalBlendW = FloatArray(nVertCount)
        val proximalSuperiorNormalBlendW = FloatArray(nVertCount)
        val sdfOwnershipNormalBlendW = FloatArray(nVertCount)
        val cleanSdfOwnershipNormalBlendW = FloatArray(nVertCount)
        val gluteContinuityNormalBlendW = FloatArray(nVertCount)
        val inferomedialNormalBlendW = FloatArray(nVertCount)
        val pelvicSeamContNormalBlendW = FloatArray(nVertCount)
        val infGluteReconcileNormalBlendW = FloatArray(nVertCount)
        val v64RefinedNormalBlendW = FloatArray(nVertCount)
        val v65InfGluteVolNormalBlendW = FloatArray(nVertCount)
        val v66DistGluteVolNormalBlendW = FloatArray(nVertCount)
        var nvOut = 0
        val kneeNormalVerts = IntArray(nKneeVertCount)
        val kneeNormalBlendW = FloatArray(nKneeVertCount)
        var nkvOut = 0
        for (v in 0 until vCount) {
            if (activeNormalVert[v]) {
                fullFrontNormalVerts[nvOut] = v
                val wf = vertWFull[v]
                val ws = vertWSdf[v]
                val wc = vertWCleanSdf[v]
                val wg = vertWGluteCont[v]
                val wi = vertWInferoGlute[v]
                val wv = vertWSeamCont[v]
                val wr = vertWInfGluteRec[v]
                val w64 = vertWV64Ref[v]
                // Strictly 0 outside 0.01..0.99 so v51.0–v63.0 baselines stay bit-identical
                fullFrontNormalBlendW[nvOut] = if (wf in 0.01f..0.99f) {
                    val s = sin(PI.toFloat() * wf)
                    (s * s).coerceIn(0f, 1f)
                } else 0f
                sdfOwnershipNormalBlendW[nvOut] = if (ws in 0.01f..0.99f) {
                    val s = sin(PI.toFloat() * ws)
                    (s * s).coerceIn(0f, 1f)
                } else 0f
                cleanSdfOwnershipNormalBlendW[nvOut] = if (wc in 0.01f..0.99f) {
                    val s = sin(PI.toFloat() * wc)
                    (s * s).coerceIn(0f, 1f)
                } else 0f
                gluteContinuityNormalBlendW[nvOut] = if (wg in 0.005f..0.99f) {
                    val s = sin(PI.toFloat() * wg)
                    val band = smoothStep(0.005f, 0.14f, wg) * smoothStep(0.99f, 0.84f, wg)
                    max(s * s, 0.92f * band).coerceIn(0f, 1f)
                } else 0f
                inferomedialNormalBlendW[nvOut] = if (wi in 0.005f..0.99f) {
                    val s = sin(PI.toFloat() * wi)
                    val band = smoothStep(0.005f, 0.12f, wi) * smoothStep(0.99f, 0.84f, wi)
                    max(s * s, 0.94f * band).coerceIn(0f, 1f)
                } else 0f
                pelvicSeamContNormalBlendW[nvOut] = if (wv in 0.005f..0.99f) {
                    val s = sin(PI.toFloat() * wv)
                    val band = smoothStep(0.005f, 0.12f, wv) * smoothStep(0.99f, 0.84f, wv)
                    max(s * s, 0.94f * band).coerceIn(0f, 1f)
                } else 0f
                infGluteReconcileNormalBlendW[nvOut] = if (wr in 0.005f..0.99f) {
                    val s = sin(PI.toFloat() * wr)
                    val band = smoothStep(0.005f, 0.12f, wr) * smoothStep(0.99f, 0.84f, wr)
                    max(s * s, 0.94f * band).coerceIn(0f, 1f)
                } else 0f
                v64RefinedNormalBlendW[nvOut] = if (w64 in 0.005f..0.99f) {
                    val s = sin(PI.toFloat() * w64)
                    val band = smoothStep(0.005f, 0.12f, w64) * smoothStep(0.99f, 0.84f, w64)
                    max(s * s, 0.94f * band).coerceIn(0f, 1f)
                } else 0f
                val w65Vol = vertWV65Vol[v]
                v65InfGluteVolNormalBlendW[nvOut] = if (w65Vol > 0.005f) {
                    (smoothStep(0.005f, 0.12f, w65Vol) * 0.94f).coerceIn(0f, 1f)
                } else 0f
                val w66Vol = vertWV66Vol[v]
                v66DistGluteVolNormalBlendW[nvOut] = if (w66Vol > 0.002f) {
                    (quinticStep(0.002f, 0.10f, w66Vol) * 0.96f).coerceIn(0f, 1f)
                } else 0f
                proximalMedialNormalBlendW[nvOut] = vertMedVolNormW[v]
                proximalSuperiorNormalBlendW[nvOut] = vertSupMedNormW[v]
                nvOut++
            }
            if (activeKneeNormalVert[v]) {
                kneeNormalVerts[nkvOut] = v
                val wk = vertWShinV64[v]
                val s = sin(PI.toFloat() * wk)
                val band = smoothStep(0.01f, 0.14f, wk) * smoothStep(0.99f, 0.86f, wk)
                kneeNormalBlendW[nkvOut] = max(s * s, 0.92f * band).coerceIn(0f, 1f)
                nkvOut++
            }
        }

        return LegSkinCache(
            bodyVertIndices = bodyIndices,
            bodyBasePosNorm = bodyBase,
            bodyWeights = bodyWeights,
            bodySides = bodySides,
            bodyKneeShiftWeights = bodyKneeWeights,
            bodyKneeNormalTilt = bodyKneeTilt,
            bodyHipSwingWeights = bodyHipSwingWeights,
            bodyHipSwingKneeShiftWeights = bodyHipSwingKneeWeights,
            bodyHipSwingKneeNormalTilt = bodyHipSwingKneeTilt,
            bodyIkHipW = bodyIkHipW,
            bodyIkUpperThighHipW = bodyIkUpperThighHipW,
            bodyIkFullFrontThighHipW = bodyIkFullFrontThighHipW,
            bodyIkShinW = bodyIkShinW,
            bodyIkFootW = bodyIkFootW,
            bodyIkHFem = bodyIkHFem,
            bodyIkUpperThighHFem = bodyIkUpperThighHFem,
            bodyIkFullFrontThighHFem = bodyIkFullFrontThighHFem,
            toesBasePosNorm = toesBase,
            toesSides = toesSides,
            toeNailStartVert = toeNailStartVert,
            toeNailsBasePosNorm = toeNailsBase,
            toeNailsSides = toeNailsSides,
            fullFrontNormalTris = triSelBuf.copyOf(triSelLen),
            fullFrontNormalVerts = fullFrontNormalVerts,
            fullFrontNormalBlendW = fullFrontNormalBlendW,
            proximalMedialNormalBlendW = proximalMedialNormalBlendW,
            proximalSuperiorNormalBlendW = proximalSuperiorNormalBlendW,
            bodyIkSdfThighOwnershipHipW = bodyIkSdfThighOwnershipHipW,
            sdfOwnershipNormalBlendW = sdfOwnershipNormalBlendW,
            bodyIkCleanSdfOwnershipHipW = bodyIkCleanSdfOwnershipHipW,
            bodyRawSdfOwnershipW = bodyRawSdfOwnershipW,
            bodyPelvicCoreProtectionW = bodyPelvicCoreProtectionW,
            cleanSdfOwnershipNormalBlendW = cleanSdfOwnershipNormalBlendW,
            bodyIkGluteContinuityHipW = bodyIkGluteContinuityHipW,
            bodyGluteContinuityCoreProtW = bodyGluteContinuityCoreProtW,
            bodyGluteBridgeOwnW = bodyGluteBridgeOwnW,
            gluteContinuityNormalBlendW = gluteContinuityNormalBlendW,
            bodyIkInferomedialGluteHipW = bodyIkInferomedialGluteHipW,
            bodyInferomedialCoreProtW = bodyInferomedialCoreProtW,
            inferomedialNormalBlendW = inferomedialNormalBlendW,
            bodyIkPelvicSeamContHipW = bodyIkPelvicSeamContHipW,
            bodyPelvicSeamContCoreProtW = bodyPelvicSeamContCoreProtW,
            pelvicSeamContNormalBlendW = pelvicSeamContNormalBlendW,
            bodyIkInfGluteReconcileHipW = bodyIkInfGluteReconcileHipW,
            bodyInfGluteReconcileCoreProtW = bodyInfGluteReconcileCoreProtW,
            infGluteReconcileNormalBlendW = infGluteReconcileNormalBlendW,
            bodyIkV64RefinedHipW = bodyIkV64RefinedHipW,
            bodyV64RefinedCoreProtW = bodyV64RefinedCoreProtW,
            v64RefinedNormalBlendW = v64RefinedNormalBlendW,
            bodyIkShinWV64 = bodyIkShinWV64,
            bodyIkKneeFrontness = bodyIkKneeFrontness,
            kneeNormalTris = kneeTriSelBuf.copyOf(kneeTriSelLen),
            kneeNormalVerts = kneeNormalVerts,
            kneeNormalBlendW = kneeNormalBlendW,
            bodyV65InfGluteVolDx = bodyV65InfGluteVolDx,
            bodyV65InfGluteVolDy = bodyV65InfGluteVolDy,
            bodyV65InfGluteVolDz = bodyV65InfGluteVolDz,
            bodyV65InfGluteVolW = bodyV65InfGluteVolW,
            v65InfGluteVolNormalBlendW = v65InfGluteVolNormalBlendW,
            bodyV66DistGluteVolDx = bodyV66DistGluteVolDx,
            bodyV66DistGluteVolDy = bodyV66DistGluteVolDy,
            bodyV66DistGluteVolDz = bodyV66DistGluteVolDz,
            bodyV66DistGluteVolW = bodyV66DistGluteVolW,
            v66DistGluteVolNormalBlendW = v66DistGluteVolNormalBlendW
        )
    }

    /**
     * Evaluates the exact world-space position of any leg point after interactive hip-socket abduction.
     */
    fun transformLegPoint(x: Float, y: Float, z: Float, side: Float, spread: Float, weight: Float = 1f): FloatArray {
        val clampedSpread = spread.coerceIn(PEAK_MIN_LEG_SPREAD, 1.0f)
        val angle = side * clampedSpread * MAX_LEG_SPREAD_RAD * weight
        val cosA = cos(angle)
        val sinA = sin(angle)
        val pivotX = side * HIP_PIVOT_AX
        val rx = x - pivotX
        val ry = y - HIP_PIVOT_Y
        val nx = pivotX + rx * cosA - ry * sinA
        val ny = HIP_PIVOT_Y + rx * sinA + ry * cosA
        val kneeDrop = -0.14f * clampedSpread * weight * smoothStep(-0.55f, 1.50f, z)
        return floatArrayOf(nx, ny, z + kneeDrop)
    }

    /**
     * Applies anatomical plantarflexion toe scrunching/curling (`tw < 0`) or subtle upward toe
     * extension (`tw > 0`) in rest-foot space, writing the transformed `(x, y, z, nx, ny, nz)` into
     * `out6`. Shared identically by both toes and toenails across both leg-rig paths so toenails
     * stay flush on curved nailbeds with zero mattress clipping.
     */
    internal fun applyToeScrunchOrWiggle(
        x: Float,
        y: Float,
        z: Float,
        nx: Float,
        ny: Float,
        nz: Float,
        side: Float,
        tw: Float,
        floorZ: Float,
        out6: FloatArray
    ) {
        if (abs(tw) <= 1e-4f) {
            out6[0] = x; out6[1] = y; out6[2] = z
            out6[3] = nx; out6[4] = ny; out6[5] = nz
            return
        }
        val ax = abs(x)
        // Oblique metatarsal MTP hinge line matching BLOSSOM_TOE_SPECS (hallux 1.676 -> pinky 2.114)
        val latFrac = ((ax - 1.676f) / 0.438f).coerceIn(0f, 1f)
        val hingeY = -5.22f + latFrac * 0.21f
        val hingeZ = -1.034f - latFrac * 0.018f
        val toeLen = (0.350f - latFrac * 0.168f).coerceAtLeast(0.16f)
        val distFromMtp = (hingeY - y).coerceAtLeast(0f)
        if (distFromMtp <= 0.0005f) {
            out6[0] = x; out6[1] = y; out6[2] = z
            out6[3] = nx; out6[4] = ny; out6[5] = nz
            return
        }
        val u = (distFromMtp / toeLen).coerceIn(0f, 1.18f)
        val uClamped = u.coerceIn(0f, 1f)
        // Natural toe-by-toe curl cascade: firm hallux, deepest curl on 2nd-4th toes, tight pinky
        val cascade = (0.88f + 0.24f * sin(PI.toFloat() * (latFrac * 0.85f + 0.10f))) *
            (0.95f + 0.05f * cos((ax - 1.78f) * 7.5f))

        if (tw < 0f) {
            // v66.0 Arc-length-preserving 2-segment (MTP + IP) anatomical toe curl:
            //   - Proximal phalanx (u = 0..0.46) lifts subtly into a natural dorsal knuckle arch
            //     while beginning plantarflexion smoothly from the metatarsal socket (zero crease!).
            //   - Distal phalanx (u = 0.46..1.0) curls smoothly downward and tucks under along a
            //     constant-arc-length circular bend (never accordions or squashes toe length!),
            //     with normals rotated by the exact local tangent angle so dorsal skin & toenails
            //     shade naturally.
            val scrunch = (-tw).coerceIn(0f, 1f)
            val curlMag = scrunch * cascade
            val proxFrac = 0.34f
            val uProx = (uClamped / proxFrac).coerceIn(0f, 1f)
            val proxLen = toeLen * proxFrac
            val distLen = (toeLen * (1f - proxFrac)).coerceAtLeast(0.08f)

            // Exact curved centerline displacement from rest (y = hingeY - distFromMtp, z = hingeZ)
            val sProx = min(distFromMtp, proxLen)
            val sDist = (distFromMtp - proxLen).coerceAtLeast(0f)

            // Proximal phalanx (MTP -> PIP): arches smoothly UPWARD to a horizontal tangent at the PIP knuckle
            val knuckLiftMax = curlMag * 0.068f * (0.90f + 0.10f * sin(PI.toFloat() * latFrac))
            val halfPi = PI.toFloat() * 0.5f
            val proxArchZ = knuckLiftMax * sin(halfPi * uProx)
            // Foreshorten proximal Y slightly to preserve proximal arc length as it rises over the arch
            val archSlope = (knuckLiftMax * halfPi / proxLen.coerceAtLeast(0.06f))
            val proxScaleY = 1f / sqrt(1f + 0.5f * archSlope * archSlope)
            val pipY = hingeY - proxLen * proxScaleY
            val pipZ = hingeZ + knuckLiftMax

            val centerY: Float
            val centerZ: Float
            val localAngle: Float
            if (sDist <= 1e-5f) {
                centerY = hingeY - sProx * proxScaleY
                centerZ = hingeZ + proxArchZ
                // Exact tangent angle of rising proximal arch (reaches exact 0.0 at PIP -> C1 continuous!)
                val dzDs = archSlope * cos(halfPi * uProx)
                localAngle = -kotlin.math.atan(dzDs)
            } else {
                // Constant-curvature circular arc beyond PIP joint starting from thetaStart = 0 (C1 continuous!)
                // Exact arc length = sDist; curls smoothly downward and tucks under the arched PIP knuckle.
                val phiIp = curlMag * 2.34f
                val kappa = phiIp / distLen
                val arcAngle = kappa * sDist
                if (abs(kappa) > 1e-4f) {
                    val rArc = 1f / kappa
                    centerY = pipY - rArc * sin(arcAngle)
                    centerZ = pipZ - rArc * (1f - cos(arcAngle))
                } else {
                    centerY = pipY - sDist
                    centerZ = pipZ
                }
                localAngle = arcAngle
            }

            // Re-attach vertex's cross-sectional Z thickness around the curved centerline using exact localAngle
            val dzCross = z - hingeZ
            val cosA = cos(localAngle)
            val sinA = sin(localAngle)
            val rawOutY = centerY - dzCross * sinA
            val rawOutZ = centerZ + dzCross * cosA

            // Subtle, socket-safe medial nestling starting smoothly past the proximal web (zero toe overlap!)
            val bunchX = -side * (ax - 1.82f) * 0.034f * scrunch * smoothStep(0.22f, 0.92f, uClamped)
            val outX = x + bunchX

            // Smooth C∞ exponential mattress cushion so curled toe pads press naturally against the sheet
            val padCushion = 0.024f
            val floorTop = floorZ + padCushion
            val outZ = if (rawOutZ < floorTop) {
                val over = ((rawOutZ - floorTop) / padCushion).coerceAtLeast(-10f)
                floorZ + padCushion * exp(over)
            } else {
                rawOutZ
            }

            // Rotate normal by exact localAngle so dorsal knuckles & toenails reflect lighting accurately
            val outNy = ny * cosA - nz * sinA
            val outNz = ny * sinA + nz * cosA
            val nLen = sqrt(nx * nx + outNy * outNy + outNz * outNz).coerceAtLeast(1e-5f)

            out6[0] = outX; out6[1] = rawOutY; out6[2] = outZ
            out6[3] = nx / nLen; out6[4] = outNy / nLen; out6[5] = outNz / nLen
        } else {
            // Gentle upward toe extension / wiggle (tw > 0) with exact tangent normal rotation
            val ext = tw.coerceIn(0f, 1f)
            val theta = -ext * cascade * 0.24f * smoothStep(0.08f, 0.95f, uClamped)
            val cosT = cos(theta)
            val sinT = sin(theta)
            val dy = y - hingeY
            val dz = z - hingeZ
            val outY = hingeY + dy * cosT - dz * sinT
            val outZ = max(hingeZ + dy * sinT + dz * cosT, floorZ)
            val outNy = ny * cosT - nz * sinT
            val outNz = ny * sinT + nz * cosT
            val nLen = sqrt(nx * nx + outNy * outNy + outNz * outNz).coerceAtLeast(1e-5f)

            out6[0] = x; out6[1] = outY; out6[2] = outZ
            out6[3] = nx / nLen; out6[4] = outNy / nLen; out6[5] = outNz / nLen
        }
    }

    fun applyLegSpread(
        bodyMesh: DynamicGlMesh,
        toesMesh: DynamicGlMesh,
        nailsMesh: DynamicGlMesh,
        cache: LegSkinCache,
        leftLegSpread: Float,
        rightLegSpread: Float,
        includeToesAndNails: Boolean = true,
        commitBody: Boolean = true,
        leftKneeShift: Float = 0f,
        rightKneeShift: Float = 0f,
        leftToeWiggle: Float = 0f,
        rightToeWiggle: Float = 0f,
        useHipAnchoredThighSwing: Boolean = false,
        useUpperThighPivot: Boolean = false,
        useFullFrontThigh: Boolean = false,
        leftLegTremor: Float = 0f,
        rightLegTremor: Float = 0f,
        leftFootPlanted: Boolean = false,
        rightFootPlanted: Boolean = false,
        heelTracker: BlossomLegIkRig.PlantedHeelTracker? = null,
        commitNails: Boolean = true,
        vulvaPatchMesh: DynamicGlMesh? = null,
        vulvaPatchCache: BlossomVulvaPatchCache? = null,
        leftLegExtend: Float = 0f,
        rightLegExtend: Float = 0f,
        deferPatchSeamLock: Boolean = false,
        proximalMedialVolumeStrength: Float = 0f,
        proximalMedialSuperiorReach: Float = 0f,
        proximalMedialFemoralInfluence: Float = 0f,
        useSdfThighOwnership: Boolean = false,
        useCleanSdfThighRing: Boolean = false,
        useGlutealFemoralContinuity: Boolean = false,
        useInferomedialGlutealCoupling: Boolean = false,
        usePelvicSeamContinuity: Boolean = false,
        useInferiorGlutealReconcile: Boolean = false,
        useCoreMaskSmoothAndGluteCurve: Boolean = false,
        useKneeDeformationCorrection: Boolean = false,
        useJointVolumePreservation: Boolean = false,
        inferomedialGlutealVolumeStrength: Float = 0f,
        useDistributedGlutealVolume: Boolean = false,
        diagDeformStage: Int = BlossomLegIkRig.DEFORM_STAGE_FINAL,
        allFoursMode: Boolean = false,
        toesTucked: Boolean = false,
        frogLegs: Float = 0f,
        freePose: FreeLegPose? = null,
        leftLegRaise: Float = 0f,
        rightLegRaise: Float = 0f,
        /** Her pelvis's joint is on ([OnBackTilt.pelvisJoint]): a raised leg is turned up as it draws her ([LegRaiseSkin]). */
        pelvisJoint: Boolean = false,
        /** The body's bind data, where the joint reads her skin resting (with [pelvisJoint]). */
        bodyBind: FloatArray? = null
    ): BlossomLegIkRig.LegShadowContact {
        val frog = if (allFoursMode) 0f else frogLegs.coerceIn(0f, 1f)
        if (allFoursMode || useHipAnchoredThighSwing || useFullFrontThigh || leftLegExtend > 1e-4f || rightLegExtend > 1e-4f || inferomedialGlutealVolumeStrength > 1e-4f || frog > 1e-4f || leftLegRaise > LegRaise.NONE || rightLegRaise > LegRaise.NONE) {
            val pairSol = BlossomLegIkRig.solveLegPairIk(
                leftSpread = leftLegSpread,
                rightSpread = rightLegSpread,
                leftKneeShift = leftKneeShift,
                rightKneeShift = rightKneeShift,
                leftTremor = leftLegTremor,
                rightTremor = rightLegTremor,
                leftFootPlanted = leftFootPlanted,
                rightFootPlanted = rightFootPlanted,
                heelTracker = heelTracker,
                useUpperThighPivot = useUpperThighPivot,
                useFullFrontThigh = useFullFrontThigh,
                leftExtend = leftLegExtend,
                rightExtend = rightLegExtend,
                toesTucked = toesTucked,
                allFoursMode = allFoursMode,
                frog = frog,
                freePose = freePose,
                leftRaise = leftLegRaise,
                rightRaise = rightLegRaise
            )
            // A raised leg is skinned as it lay on the bed, then turned up ([LegRaiseSkin]).
            BlossomLegIkRig.applyTwoBoneIkLegPose(
                bodyMesh = bodyMesh,
                toesMesh = toesMesh,
                nailsMesh = nailsMesh,
                cache = cache,
                pairSol = pairSol.onTheBed(),
                includeToesAndNails = includeToesAndNails,
                commitBody = commitBody,
                leftToeWiggle = leftToeWiggle,
                rightToeWiggle = rightToeWiggle,
                commitNails = commitNails,
                useUpperThighPivot = useUpperThighPivot,
                useFullFrontThigh = useFullFrontThigh,
                vulvaPatchMesh = vulvaPatchMesh,
                vulvaPatchCache = vulvaPatchCache,
                deferPatchSeamLock = deferPatchSeamLock,
                proximalMedialVolumeStrength = proximalMedialVolumeStrength,
                proximalMedialSuperiorReach = proximalMedialSuperiorReach,
                proximalMedialFemoralInfluence = proximalMedialFemoralInfluence,
                useSdfThighOwnership = useSdfThighOwnership,
                useCleanSdfThighRing = useCleanSdfThighRing,
                useGlutealFemoralContinuity = useGlutealFemoralContinuity,
                useInferomedialGlutealCoupling = useInferomedialGlutealCoupling,
                usePelvicSeamContinuity = usePelvicSeamContinuity,
                useInferiorGlutealReconcile = useInferiorGlutealReconcile,
                useCoreMaskSmoothAndGluteCurve = useCoreMaskSmoothAndGluteCurve,
                useKneeDeformationCorrection = useKneeDeformationCorrection,
                useJointVolumePreservation = useJointVolumePreservation,
                inferomedialGlutealVolumeStrength = inferomedialGlutealVolumeStrength,
                useDistributedGlutealVolume = useDistributedGlutealVolume,
                diagDeformStage = diagDeformStage
            )
            if (diagDeformStage != BlossomLegIkRig.DEFORM_STAGE_REST_SDF &&
                (pairSol.left.raise > LegRaise.NONE || pairSol.right.raise > LegRaise.NONE)) {
                LegRaiseSkin.turn(bodyMesh, cache, pairSol, vulvaPatchMesh, vulvaPatchCache,
                    if (includeToesAndNails) toesMesh else null, if (includeToesAndNails) nailsMesh else null, commitNails, pelvisJoint, bodyBind)
                if (commitBody) bodyMesh.commitVertices()
            } else if (vulvaPatchMesh != null && vulvaPatchCache != null) {
                // Lowered: whatever a raise turned of the patch and nothing has posed since goes back where it lay.
                LegRaiseSkin.settlePatch(vulvaPatchMesh, vulvaPatchCache)
            }
            return BlossomLegIkRig.computeLegShadowContact(pairSol, leftLegExtend, rightLegExtend)
        }

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val leftS = leftLegSpread.coerceIn(PEAK_MIN_LEG_SPREAD, 1.0f)
        val rightS = rightLegSpread.coerceIn(PEAK_MIN_LEG_SPREAD, 1.0f)
        val leftKs = leftKneeShift.coerceIn(-1.15f, 1.0f)
        val rightKs = rightKneeShift.coerceIn(-1.15f, 1.0f)
        val hasKneeShift = abs(leftKs) > 1e-4f || abs(rightKs) > 1e-4f
        val leftTw = leftToeWiggle.coerceIn(-1f, 1f)
        val rightTw = rightToeWiggle.coerceIn(-1f, 1f)
        val hasToeWiggle = abs(leftTw) > 1e-4f || abs(rightTw) > 1e-4f

        val bData = bodyMesh.vertexData
        val bIdx = cache.bodyVertIndices
        val bBase = cache.bodyBasePosNorm
        val effectiveUpper = useUpperThighPivot || useFullFrontThigh
        val bWeights = when {
            useFullFrontThigh -> cache.bodyIkFullFrontThighHipW
            useUpperThighPivot -> cache.bodyIkUpperThighHipW
            else -> cache.bodyWeights
        }
        val pivotAx = if (effectiveUpper) HIP_UPPER_PIVOT_AX else HIP_PIVOT_AX
        val pivotY = if (effectiveUpper) HIP_UPPER_PIVOT_Y else HIP_PIVOT_Y
        val angleScale = if (effectiveUpper) BlossomLegIkRig.UPPER_PIVOT_ANGLE_SCALE else 1f
        val bSides = cache.bodySides
        val bKneeW = cache.bodyKneeShiftWeights
        val bKneeTilt = cache.bodyKneeNormalTilt
        for (k in bIdx.indices) {
            val side = bSides[k]
            val spread = if (side < 0f) leftS else rightS
            val w = bWeights[k]
            val src = k * 6
            val x = bBase[src]; val y = bBase[src + 1]; val z = bBase[src + 2]
            val nx = bBase[src + 3]; val ny = bBase[src + 4]; val nz = bBase[src + 5]
            if (w <= 0.0001f && (!hasKneeShift || bKneeW[k] <= 0.0005f)) {
                val dst0 = bIdx[k] * stride
                bData[dst0] = x; bData[dst0 + 1] = y; bData[dst0 + 2] = z
                bData[dst0 + 3] = nx; bData[dst0 + 4] = ny; bData[dst0 + 5] = nz
                continue
            }
            val angle = side * spread * MAX_LEG_SPREAD_RAD * angleScale * w
            val cosA = cos(angle)
            val sinA = sin(angle)
            val pivotX = side * pivotAx

            val rx = x - pivotX
            val ry = y - pivotY
            val kneeDrop = -0.14f * spread * w * smoothStep(-0.55f, 1.50f, z)

            var outX = pivotX + rx * cosA - ry * sinA
            var outY = pivotY + rx * sinA + ry * cosA
            var outZ = z + kneeDrop
            var outNx = nx * cosA - ny * sinA
            var outNy = nx * sinA + ny * cosA
            var outNz = nz

            if (hasKneeShift) {
                val kw = bKneeW[k]
                if (kw > 0.0005f) {
                    val ks = if (side < 0f) leftKs else rightKs
                    if (abs(ks) > 1e-4f) {
                        val lateralAmp = if (ks < 0f) 0.94f else 0.78f
                        var shiftedX = outX + side * ks * lateralAmp * kw
                        // Soft anatomical midline contact barrier so squeezed thighs/knees press snugly together with ZERO interpenetration
                        val signedX = shiftedX * side
                        if (signedX < 0.055f) {
                            val compressed = 0.026f + 0.029f * exp(((signedX - 0.055f) / 0.065f).coerceAtLeast(-12f))
                            shiftedX = side * compressed
                        }
                        outX = shiftedX
                        outZ += -0.095f * ks * kw * smoothStep(0.05f, 1.55f, z)

                        val tiltAngle = side * ks * 0.21f * bKneeTilt[k]
                        if (abs(tiltAngle) > 1e-4f) {
                            val ct = cos(tiltAngle)
                            val st = sin(tiltAngle)
                            val rnx = outNx * ct - outNy * st
                            val rny = outNx * st + outNy * ct
                            outNx = rnx
                            outNy = rny
                        }
                    }
                }
            }

            val dst = bIdx[k] * stride
            bData[dst] = outX
            bData[dst + 1] = outY
            bData[dst + 2] = outZ
            bData[dst + 3] = outNx
            bData[dst + 4] = outNy
            bData[dst + 5] = outNz
        }
        if (commitBody) {
            bodyMesh.commitVertices()
        }

        if (!includeToesAndNails) {
            return BlossomLegIkRig.computeLegShadowContact(
                BlossomLegIkRig.solveLegPairIk(
                    leftSpread = leftLegSpread,
                    rightSpread = rightLegSpread,
                    leftKneeShift = leftKneeShift,
                    rightKneeShift = rightKneeShift,
                    leftTremor = leftLegTremor,
                    rightTremor = rightLegTremor,
                    leftFootPlanted = leftFootPlanted,
                    rightFootPlanted = rightFootPlanted,
                    heelTracker = heelTracker,
                    useUpperThighPivot = useUpperThighPivot,
                    useFullFrontThigh = useFullFrontThigh,
                    leftExtend = leftLegExtend,
                    rightExtend = rightLegExtend
                ),
                leftLegExtend,
                rightLegExtend
            )
        }

        val toeFloorZ = BlossomBodyBuilder.MATTRESS_TOP_Z + 0.014f
        val toeScratch = FloatArray(6)
        val tData = toesMesh.vertexData
        val tBase = cache.toesBasePosNorm
        val tSides = cache.toesSides
        for (i in 0 until toesMesh.vertexCount) {
            val side = tSides[i]
            val spread = if (side < 0f) leftS else rightS
            val angle = side * spread * MAX_LEG_SPREAD_RAD * angleScale
            val cosA = cos(angle)
            val sinA = sin(angle)
            val pivotX = side * pivotAx

            val src = i * 6
            var x = tBase[src]; var y = tBase[src + 1]; var z = tBase[src + 2]
            var nx = tBase[src + 3]; var ny = tBase[src + 4]; var nz = tBase[src + 5]

            if (hasToeWiggle) {
                val tw = if (side < 0f) leftTw else rightTw
                if (abs(tw) > 1e-4f) {
                    applyToeScrunchOrWiggle(x, y, z, nx, ny, nz, side, tw, toeFloorZ, toeScratch)
                    x = toeScratch[0]; y = toeScratch[1]; z = toeScratch[2]
                    nx = toeScratch[3]; ny = toeScratch[4]; nz = toeScratch[5]
                }
            }

            val rx = x - pivotX
            val ry = y - pivotY

            val dst = i * stride
            tData[dst] = pivotX + rx * cosA - ry * sinA
            tData[dst + 1] = pivotY + rx * sinA + ry * cosA
            tData[dst + 2] = z
            tData[dst + 3] = nx * cosA - ny * sinA
            tData[dst + 4] = nx * sinA + ny * cosA
            tData[dst + 5] = nz
        }
        toesMesh.commitVertices()

        val nData = nailsMesh.vertexData
        val nBase = cache.toeNailsBasePosNorm
        val nSides = cache.toeNailsSides
        val nStart = cache.toeNailStartVert
        for (k in nSides.indices) {
            val side = nSides[k]
            val spread = if (side < 0f) leftS else rightS
            val angle = side * spread * MAX_LEG_SPREAD_RAD * angleScale
            val cosA = cos(angle)
            val sinA = sin(angle)
            val pivotX = side * pivotAx

            val src = k * 6
            var x = nBase[src]; var y = nBase[src + 1]; var z = nBase[src + 2]
            var nx = nBase[src + 3]; var ny = nBase[src + 4]; var nz = nBase[src + 5]

            if (hasToeWiggle) {
                val tw = if (side < 0f) leftTw else rightTw
                if (abs(tw) > 1e-4f) {
                    applyToeScrunchOrWiggle(x, y, z, nx, ny, nz, side, tw, toeFloorZ + 0.004f, toeScratch)
                    x = toeScratch[0]; y = toeScratch[1]; z = toeScratch[2]
                    nx = toeScratch[3]; ny = toeScratch[4]; nz = toeScratch[5]
                }
            }

            val rx = x - pivotX
            val ry = y - pivotY

            val dst = (nStart + k) * stride
            nData[dst] = pivotX + rx * cosA - ry * sinA
            nData[dst + 1] = pivotY + rx * sinA + ry * cosA
            nData[dst + 2] = z
            nData[dst + 3] = nx * cosA - ny * sinA
            nData[dst + 4] = nx * sinA + ny * cosA
            nData[dst + 5] = nz
        }
        if (commitNails) {
            nailsMesh.commitVertices()
        }
        return BlossomLegIkRig.computeLegShadowContact(
            BlossomLegIkRig.solveLegPairIk(
                leftSpread = leftLegSpread,
                rightSpread = rightLegSpread,
                leftKneeShift = leftKneeShift,
                rightKneeShift = rightKneeShift,
                leftTremor = leftLegTremor,
                rightTremor = rightLegTremor,
                leftFootPlanted = leftFootPlanted,
                rightFootPlanted = rightFootPlanted,
                heelTracker = heelTracker,
                useUpperThighPivot = useUpperThighPivot,
                useFullFrontThigh = useFullFrontThigh,
                leftExtend = leftLegExtend,
                rightExtend = rightLegExtend
            ),
            leftLegExtend,
            rightLegExtend
        )
    }

    // -------------------------------------------------------------------------
    // SUBTLE ELASTIC GLUTEAL SOFT-TISSUE INTERACTIVITY (COMPOSED WITH LEG SPREAD)
    // -------------------------------------------------------------------------
    class GluteSkinCache(
        val bodyVertIndices: IntArray,
        val bodyRestPosNorm: FloatArray,
        val bodyWeights: FloatArray,
        val bodySides: FloatArray,
        val isInLegCache: BooleanArray
    )

    /**
     * Shared C1-continuous soft-tissue elasticity weight for Blossom's left and right buttocks,
     * covering BOTH the fleshy medial-inferior cheeks directly to the left and right of her anus
     * AND the outer-posterior buttock cheeks, while keeping the anus opening (`|x| < 0.14`),
     * vulva/labia (`y > -0.34`), and resting mattress contact cleanly anchored.
     */
    fun gluteElasticWeight(x: Float, y: Float, z: Float): Float {
        if (y !in -1.36f..-0.34f) return 0f
        val ax = abs(x)
        if (ax !in 0.14f..1.74f) return 0f
        if (y > -0.72f && ax > 1.78f && z < -0.35f) return 0f

        val midlineGuard = smoothStep(0.14f, 0.34f, ax)
        val upperGuard = smoothStep(-0.34f, -0.62f, y)
        val frontGuard = smoothStep(0.28f, -0.06f, z)
        val matZ = mattressSurfaceZ(y)
        val matGuard = smoothStep(matZ + 0.01f, matZ + 0.12f, z)
        val guard = midlineGuard * upperGuard * frontGuard * matGuard
        if (guard <= 0.002f) return 0f

        // Primary lobe: fleshy medial-inferior buttock cheek directly left & right of her anus (-0.86)
        val mx = (ax - 0.68f) / 0.48f
        val my = (y + 0.88f) / 0.44f
        val mz = (z + 0.34f) / 0.48f
        val bellMedial = exp(-(mx * mx + my * my + mz * mz) * 1.10f)

        // Secondary lobe: outer-posterior buttock cheek visible from 3/4 angles
        val ox = (ax - 1.12f) / 0.58f
        val oy = (y + 0.72f) / 0.52f
        val oz = (z + 0.74f) / 0.50f
        val bellOuter = exp(-(ox * ox + oy * oy + oz * oz) * 1.05f)

        val bell = 1f - (1f - bellMedial) * (1f - bellOuter)
        return (bell * guard).coerceIn(0f, 1f)
    }

    fun buildGluteSkinCache(
        bodyMesh: DynamicGlMesh,
        legCache: LegSkinCache
    ): GluteSkinCache {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData
        val legMember = BooleanArray(bodyMesh.vertexCount)
        for (idx in legCache.bodyVertIndices) {
            if (idx in legMember.indices) legMember[idx] = true
        }

        val idxBuf = IntArray(bodyMesh.vertexCount)
        val weightBuf = FloatArray(bodyMesh.vertexCount)
        val sideBuf = FloatArray(bodyMesh.vertexCount)
        val inLegBuf = BooleanArray(bodyMesh.vertexCount)
        var count = 0

        for (i in 0 until bodyMesh.vertexCount) {
            val base = i * stride
            val x = bData[base]
            val y = bData[base + 1]
            val z = bData[base + 2]
            val w = gluteElasticWeight(x, y, z)
            if (w > 0.005f) {
                idxBuf[count] = i
                weightBuf[count] = w
                sideBuf[count] = if (x >= 0f) 1f else -1f
                inLegBuf[count] = legMember[i]
                count++
            }
        }

        val indices = idxBuf.copyOf(count)
        val rest = FloatArray(count * 6)
        for (k in 0 until count) {
            val src = indices[k] * stride
            val dst = k * 6
            rest[dst] = bData[src]; rest[dst + 1] = bData[src + 1]; rest[dst + 2] = bData[src + 2]
            rest[dst + 3] = bData[src + 3]; rest[dst + 4] = bData[src + 4]; rest[dst + 5] = bData[src + 5]
        }

        return GluteSkinCache(
            bodyVertIndices = indices,
            bodyRestPosNorm = rest,
            bodyWeights = weightBuf.copyOf(count),
            bodySides = sideBuf.copyOf(count),
            isInLegCache = inLegBuf.copyOf(count)
        )
    }

    /**
     * Applies very slight, volume-preserving elastic soft-tissue yield to Blossom's left and right buttocks.
     * Must be invoked immediately after [applyLegSpread] so leg-shared vertices compose cleanly.
     */
    fun applyGluteElasticity(
        bodyMesh: DynamicGlMesh,
        cache: GluteSkinCache,
        leftGluteX: Float,
        leftGluteY: Float,
        rightGluteX: Float,
        rightGluteY: Float,
        commitBody: Boolean = true,
        supineContact: Boolean = true
    ) {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData
        val lx = leftGluteX.coerceIn(-1f, 1f)
        val ly = leftGluteY.coerceIn(-1f, 1f)
        val rx = rightGluteX.coerceIn(-1f, 1f)
        val ry = rightGluteY.coerceIn(-1f, 1f)

        val indices = cache.bodyVertIndices
        val rest = cache.bodyRestPosNorm
        val weights = cache.bodyWeights
        val sides = cache.bodySides
        val inLeg = cache.isInLegCache

        for (k in indices.indices) {
            val dst = indices[k] * stride
            val baseX: Float
            val baseY: Float
            val baseZ: Float
            val baseNx: Float
            val baseNy: Float
            val baseNz: Float
            if (inLeg[k]) {
                baseX = bData[dst]; baseY = bData[dst + 1]; baseZ = bData[dst + 2]
                baseNx = bData[dst + 3]; baseNy = bData[dst + 4]; baseNz = bData[dst + 5]
            } else {
                val src = k * 6
                baseX = rest[src]; baseY = rest[src + 1]; baseZ = rest[src + 2]
                baseNx = rest[src + 3]; baseNy = rest[src + 4]; baseNz = rest[src + 5]
            }

            val side = sides[k]
            val gx = if (side < 0f) lx else rx
            val gy = if (side < 0f) ly else ry
            val w = weights[k]

            if (abs(gx) < 1e-4f && abs(gy) < 1e-4f) {
                bData[dst] = baseX; bData[dst + 1] = baseY; bData[dst + 2] = baseZ
                bData[dst + 3] = baseNx; bData[dst + 4] = baseNy; bData[dst + 5] = baseNz
                continue
            }

            // Very slight, realistic soft-tissue displacement + gentle volume-preserving cushion swell
            val dx = gx * 0.068f * w
            val dy = gy * 0.064f * w
            val compressMag = (abs(gx) + abs(gy)).coerceIn(0f, 1.4f)
            val dz = (-0.015f * compressMag + 0.020f * (-gx * side)) * w

            val newY = baseY + dy
            val minZ = if (supineContact) mattressSurfaceZ(newY) + 0.008f else Float.NEGATIVE_INFINITY
            bData[dst] = baseX + dx
            bData[dst + 1] = newY
            bData[dst + 2] = max(baseZ + dz, minZ)

            var nnx = baseNx + gx * 0.08f * w
            var nny = baseNy + gy * 0.08f * w
            var nnz = baseNz
            val nLen = sqrt(nnx * nnx + nny * nny + nnz * nnz).coerceAtLeast(1e-5f)
            nnx /= nLen; nny /= nLen; nnz /= nLen
            bData[dst + 3] = nnx
            bData[dst + 4] = nny
            bData[dst + 5] = nnz
        }
        if (commitBody) {
            bodyMesh.commitVertices()
        }
    }

    // -------------------------------------------------------------------------
    // SDF PRIMITIVES & FAST PRIMITIVE COLLECTIONS
    // -------------------------------------------------------------------------
    private fun smin(a: Float, b: Float, k: Float): Float {
        val h = (k - abs(a - b)).coerceAtLeast(0f) / k
        return min(a, b) - h * h * h * k * (1f / 6f)
    }

    private fun smax(a: Float, b: Float, k: Float): Float = -smin(-a, -b, k)

    private fun sdEllipse2D(px: Float, py: Float, rx: Float, ry: Float): Float {
        val k0x = px / rx
        val k0y = py / ry
        val k0 = sqrt(k0x * k0x + k0y * k0y)
        if (k0 < 1e-6f) return -min(rx, ry)
        val k1x = px / (rx * rx)
        val k1y = py / (ry * ry)
        val k1 = sqrt(k1x * k1x + k1y * k1y)
        return k0 * (k0 - 1f) / k1
    }

    private fun sdEllipsoid(px: Float, py: Float, pz: Float, rx: Float, ry: Float, rz: Float): Float {
        val k0x = px / rx
        val k0y = py / ry
        val k0z = pz / rz
        val k0 = sqrt(k0x * k0x + k0y * k0y + k0z * k0z)
        if (k0 < 1e-6f) return -min(rx, min(ry, rz))
        val k1x = px / (rx * rx)
        val k1y = py / (ry * ry)
        val k1z = pz / (rz * rz)
        val k1 = sqrt(k1x * k1x + k1y * k1y + k1z * k1z)
        return k0 * (k0 - 1f) / k1
    }

    private fun sdCapsule(
        px: Float, py: Float, pz: Float,
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        rA: Float, rB: Float
    ): Float {
        val pax = px - ax; val pay = py - ay; val paz = pz - az
        val bax = bx - ax; val bay = by - ay; val baz = bz - az
        val ba2 = bax * bax + bay * bay + baz * baz
        val h = ((pax * bax + pay * bay + paz * baz) / ba2).coerceIn(0f, 1f)
        val dx = pax - bax * h
        val dy = pay - bay * h
        val dz = paz - baz * h
        val r = rA + (rB - rA) * h
        return sqrt(dx * dx + dy * dy + dz * dz) - r
    }

    private fun sqDist(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float): Float {
        val dx = ax - bx; val dy = ay - by; val dz = az - bz
        return dx * dx + dy * dy + dz * dz
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun quinticStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * t * (t * (t * 6f - 15f) + 10f)
    }

    private fun glutealBridgeDistance(ax: Float, y: Float, z: Float): Float {
        // Retain the medial root and taper the lateral attachment earlier.
        val outer = smoothStep(0.98f, 1.52f, ax)
        return sdCapsule(
            ax, y, z,
            0.96f, -0.52f, -0.46f,
            1.40f - 0.10f * outer, -1.14f + 0.05f * outer, 0.04f + 0.13f * outer,
            0.50f, 0.43f - 0.07f * outer
        )
    }

    // The surface, diagnostic distance and skinning weights must use the same
    // thigh. Spread the posterior volume along the femur and toward the inner
    // thigh so it does not stack on top of the gluteal bridge at the hip.
    private fun thighDistance(ax: Float, y: Float, z: Float): Float {
        val hx = HIP_PIVOT_AX; val hy = HIP_PIVOT_Y; val hz = HIP_PIVOT_Z
        val hFem = (((ax - hx) * FEM_DX + (y - hy) * FEM_DY + (z - hz) * FEM_DZ) / FEM_LEN2).coerceIn(0f, 1f)
        val fpx = ax - (hx + FEM_DX * hFem)
        val fpy = y - (hy + FEM_DY * hFem)
        val fpz = z - (hz + FEM_DZ * hFem)
        val fDist = sqrt(fpx * fpx + fpy * fpy + fpz * fpz)
        val femDrop = smoothStep(0.14f, 1.0f, hFem)
        var rFem = 0.72f - 0.26f * femDrop * femDrop
        val midThighW = smoothBell(hFem, 0.14f, 0.78f, 0.16f)
        val upperThirdBackW = exp(-((hFem - 0.37f) / 0.27f).let { it * it }) *
            smoothStep(0.02f, 0.14f, hFem) * (1f - smoothStep(0.56f, 0.78f, hFem))
        val upperThirdLatW = exp(-((hFem - 0.22f) / 0.19f).let { it * it }) *
            smoothStep(0.02f, 0.12f, hFem) * (1f - smoothStep(0.46f, 0.66f, hFem))
        if (fDist > 1e-4f && (midThighW > 0.001f || upperThirdBackW > 0.001f || upperThirdLatW > 0.001f)) {
            val invFDist = 1f / fDist
            val backDot = ((fpx * FEM_UBACK_X + fpy * FEM_UBACK_Y + fpz * FEM_UBACK_Z) * invFDist).coerceIn(-1f, 1f)
            val latDot = ((fpx * FEM_ULAT_X + fpy * FEM_ULAT_Y + fpz * FEM_ULAT_Z) * invFDist).coerceIn(-1f, 1f)
            val antMask = smoothStep(0.10f, 0.90f, -backDot)
            val backMask = smoothStep(-0.08f, 0.85f, backDot)
            val midHamstringMask = smoothStep(0.12f, 0.90f, backDot)
            val latMask = smoothStep(0.06f, 0.88f, latDot)
            // Preserve the inner contact surface where the thigh and pelvic
            // patch share the load in adduction. Taper only the free surface.
            val free = 1f - smoothStep(1.52f, 0.98f, ax) * smoothStep(0.68f, 0.46f, hFem)
            val contactW = exp(-((hFem - 0.28f) / 0.24f).let { it * it }) *
                smoothStep(0.02f, 0.14f, hFem) * (1f - smoothStep(0.56f, 0.78f, hFem))
            val contact = midHamstringMask * 0.042f * midThighW + backMask * 0.175f * contactW
            val posterior = midHamstringMask * 0.085f * smoothBell(hFem, 0.43f, 0.78f, 0.20f) +
                backMask * 0.065f * upperThirdBackW
            rFem += antMask * 0.036f * midThighW +
                contact + free * (posterior - contact) +
                smoothStep(0.12f, 0.92f, -latDot) * 0.055f * upperThirdBackW * smoothStep(0.46f, 0.62f, hFem) +
                latMask * 0.035f * upperThirdLatW
        }
        return fDist - rFem
    }

    private fun smoothBell(x: Float, start: Float, end: Float, feather: Float): Float {
        return smoothStep(start - feather, start + feather, x) *
            (1f - smoothStep(end - feather, end + feather, x))
    }

    private class FloatArrayList(initialCapacity: Int) {
        var data = FloatArray(initialCapacity)
        var size = 0
        fun add(v: Float) {
            if (size == data.size) data = data.copyOf(data.size * 2)
            data[size++] = v
        }
        fun toTrimmedArray(): FloatArray = data.copyOf(size)
    }

    private class IntArrayList(initialCapacity: Int) {
        var data = IntArray(initialCapacity)
        var size = 0
        fun add4(a: Int, b: Int, c: Int, d: Int) {
            if (size + 4 > data.size) data = data.copyOf(data.size * 2)
            data[size++] = a
            data[size++] = b
            data[size++] = c
            data[size++] = d
        }
    }

    private class ShortArrayList(initialCapacity: Int) {
        var data = ShortArray(initialCapacity)
        var size = 0
        fun add6(a: Int, b: Int, c: Int, d: Int, e: Int, f: Int) {
            if (size + 6 > data.size) data = data.copyOf(data.size * 2)
            data[size++] = a.toShort()
            data[size++] = b.toShort()
            data[size++] = c.toShort()
            data[size++] = d.toShort()
            data[size++] = e.toShort()
            data[size++] = f.toShort()
        }
        fun toTrimmedArray(): ShortArray = data.copyOf(size)
    }
}
// AI Studio sync refresh 2026-12-22
