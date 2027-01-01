package com.example.ui.components

import com.example.ui.components.BlossomArmIkRig.OrthoFrame
import com.example.ui.components.BlossomArmIkRig.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Version 33.0 Length-Preserving Two-Bone Analytical Leg IK Rig + Planted Heel Contact +
 * Opposite-Leg Soft-Tissue Contact Solver for Blossom.
 *
 * Lives behind the existing **"Hip-anchored thigh swing"** (`betaRealismHipThighSwing`) toggle so
 * the user and tests can A/B compare the legacy planar-shear leg skinning (OFF) against full
 * articulated 2-bone IK (ON) at 60 FPS with bit-identical reversion when OFF.
 *
 * Key guarantees:
 *  1. **Exact bone-length preservation**: Both femur (`|K - H| == FEMUR_LENGTH`) and shin
 *     (`|A - K| == SHIN_LENGTH`) maintain their authored SDF lengths within floating-point precision
 *     across every spread, knee-shift, asymmetric surge, and tremor pose.
 *  2. **Stable bend plane**: Uses the authored upward (`+Z`) rest knee bend plane as the pole
 *     reference so the knee arcs coherently and can never flip at maximum adduction.
 *  3. **True planted-heel contact**: Captures each heel's current cushion-space position on entry to
 *     a planted pulse (`plantedFeet = true`) and anchors it there while the knee arcs and the foot
 *     pivots naturally; on whole-leg sweeps, allows deliberate cushion-plane heel travel and carries
 *     that position smoothly into the next plant without snapping.
 *  4. **Opposite-leg contact & soft-tissue compression**: Evaluates 5 tapered inner-thigh/knee
 *     contact proxies between the posed left and right femurs (not an invisible `x = 0` wall),
 *     slowing inward travel smoothly as surfaces meet, allowing localized soft-tissue yield at the
 *     contact patch, letting asymmetric leading legs approach trailing legs organically, and feeding
 *     tremor through the contact constraints without dragging planted heels.
 */
internal object BlossomLegIkRig {

    // Shared authored rest joint coordinates from BlossomSdfBodyBuilder (evaluated in +X half-space;
    // v34.0 proportions: femur:shin = 1.10, L1 = 3.4322, L2 = 3.1202, fixed total length & bend plane)
    const val HIP_AX = BlossomSdfBodyBuilder.HIP_PIVOT_AX     // 1.12f
    const val HIP_Y = BlossomSdfBodyBuilder.HIP_PIVOT_Y       // 0.26f
    const val HIP_Z = BlossomSdfBodyBuilder.HIP_PIVOT_Z       // -0.22f

    // v46.0 internal legacy pivot
    const val HIP_UPPER_AX = BlossomSdfBodyBuilder.HIP_UPPER_PIVOT_AX // 1.12f
    const val HIP_UPPER_Y = BlossomSdfBodyBuilder.HIP_UPPER_PIVOT_Y   // 0.80f
    const val HIP_UPPER_Z = BlossomSdfBodyBuilder.HIP_UPPER_PIVOT_Z   // -0.20f

    // v48.0 Beta ("Full front-thigh hip mobility"): anatomical medial acetabulum hip-socket pivot
    const val HIP_FULL_AX = BlossomSdfBodyBuilder.HIP_FULL_FRONT_AX   // 0.94f
    const val HIP_FULL_Y = BlossomSdfBodyBuilder.HIP_FULL_FRONT_Y     // 0.72f
    const val HIP_FULL_Z = BlossomSdfBodyBuilder.HIP_FULL_FRONT_Z     // -0.20f

    const val KNEE_AX = BlossomSdfBodyBuilder.KNEE_BIND_AX    // 1.88425f
    const val KNEE_Y = BlossomSdfBodyBuilder.KNEE_BIND_Y      // -2.51391f
    const val KNEE_Z = BlossomSdfBodyBuilder.KNEE_BIND_Z      // 1.65127f

    const val ANKLE_AX = BlossomSdfBodyBuilder.ANKLE_BIND_AX  // 1.68f
    const val ANKLE_Y = BlossomSdfBodyBuilder.ANKLE_BIND_Y    // -4.24f
    const val ANKLE_Z = BlossomSdfBodyBuilder.ANKLE_BIND_Z    // -0.94f

    const val HEEL_AX = BlossomSdfBodyBuilder.HEEL_BIND_AX    // 1.68f
    const val HEEL_Y = BlossomSdfBodyBuilder.HEEL_BIND_Y      // -4.06f
    const val HEEL_Z = BlossomBodyBuilder.MATTRESS_TOP_Z      // -1.14f

    // Exact authored bone lengths
    val FEMUR_LENGTH: Float = sqrt(
        (KNEE_AX - HIP_AX).let { it * it } +
            (KNEE_Y - HIP_Y).let { it * it } +
            (KNEE_Z - HIP_Z).let { it * it }
    )

    val FEMUR_LENGTH_UPPER: Float = sqrt(
        (KNEE_AX - HIP_UPPER_AX).let { it * it } +
            (KNEE_Y - HIP_UPPER_Y).let { it * it } +
            (KNEE_Z - HIP_UPPER_Z).let { it * it }
    )

    val FEMUR_LENGTH_FULL: Float = sqrt(
        (KNEE_AX - HIP_FULL_AX).let { it * it } +
            (KNEE_Y - HIP_FULL_Y).let { it * it } +
            (KNEE_Z - HIP_FULL_Z).let { it * it }
    )

    internal val UPPER_PIVOT_ANGLE_SCALE: Float = FEMUR_LENGTH / FEMUR_LENGTH_UPPER
    internal val FULL_PIVOT_ANGLE_SCALE: Float = FEMUR_LENGTH / FEMUR_LENGTH_FULL

    val SHIN_LENGTH: Float = sqrt(
        (ANKLE_AX - KNEE_AX).let { it * it } +
            (ANKLE_Y - KNEE_Y).let { it * it } +
            (ANKLE_Z - KNEE_Z).let { it * it }
    )

    // 5 tapered inner-thigh & medial-knee contact proxy stations along femur u in [0..1]
    // Radii match BlossomSdfBodyBuilder's SDF femur profile (slightly softened by ~0.94x for snug
    // medial adipose yield before hard bone-to-bone resistance).
    internal val CONTACT_STATION_U = floatArrayOf(0.28f, 0.44f, 0.60f, 0.78f, 0.96f)
    internal val CONTACT_STATION_U_UPPER = floatArrayOf(0.39f, 0.52f, 0.66f, 0.81f, 0.96f)
    internal val CONTACT_STATION_U_FULL_FRONT = floatArrayOf(0.38f, 0.51f, 0.65f, 0.80f, 0.96f)
    internal val CONTACT_STATION_RADIUS = floatArrayOf(0.72f, 0.68f, 0.63f, 0.56f, 0.50f)
    internal val CONTACT_STATION_RADIUS_FULL_FRONT = floatArrayOf(0.60f, 0.57f, 0.53f, 0.49f, 0.46f)
    private const val MAX_SOFT_COMPRESS_PER_LEG = 0.120f
    private const val MAX_SOFT_COMPRESS_FULL_FRONT = 0.132f
    private const val APPROACH_SLOW_MARGIN = 0.16f

    internal const val ALL_FOURS_MIN_LEG_SPREAD = -0.38f
    internal const val ALL_FOURS_MAX_LEG_SPREAD = 0.55f

    /*
     * Frog-leg exam legs (`frog` 0..1, on her back): the heels draw up close together near the midline with the soles
     * turned to face each other, the feet resting on their outer edges, and the knees fall open toward the table, the
     * thighs turning outward in the hips as the knees bend out to the sides.
     */
    /** Ankle centre in frog legs: this far from the midline, this far down the table. */
    internal const val FROG_ANKLE_X = 0.40f
    internal const val FROG_ANKLE_Y = -3.05f
    /** The ankle rises this much as the foot rolls onto its outer edge, so that edge rests on the cushion. */
    internal const val FROG_ANKLE_LIFT = 0.21f
    /** Where the knee falls toward in frog legs (the solver keeps the bone lengths). */
    internal const val FROG_KNEE_X = 3.45f
    internal const val FROG_KNEE_Y = -1.75f
    internal const val FROG_KNEE_Z = 0.20f
    /** How far the knee's bend plane may tip toward the table in frog legs (cos of ~77 degrees from upright). */
    private const val FROG_MIN_UP_COMP = 0.22f
    /** How far each foot rolls onto its outer edge, soles turned toward each other (~66 degrees). */
    private const val FROG_FOOT_ROLL = 1.15f
    /** Share of the turn that puts the femur's hinge axis into the frog knee's bend plane (see solveTwoBoneSide). */
    internal const val FROG_FEMUR_ROLL_SHARE = 0.6f

    internal data class SideLegIkSolution(
        val side: Float,
        val hip: Vec3,
        val knee: Vec3,
        val ankle: Vec3,
        val heelContact: Vec3,
        val restFemur: OrthoFrame,
        val poseFemur: OrthoFrame,
        val restShin: OrthoFrame,
        val poseShin: OrthoFrame,
        val restFoot: OrthoFrame,
        val poseFoot: OrthoFrame,
        val femurLength: Float,
        val shinLength: Float,
        val isRestPose: Boolean,
        val contactCompress: FloatArray,
        val contactDirToOther: Vec3,
        val isAllFours: Boolean = false,
        val toesTucked: Boolean = false,
        /** Share of the thigh's all-fours depth shift ([recenterThigh]): 1, or a free pose's [FreeLegPose.lift] for this side. */
        val recenter: Float = 1f,
        /** In a free pose: the hip and knee bends used (degrees) and how far the foot turned down from relaxed. */
        val freeAngles: FloatArray? = null,
        /** The free pose this leg was solved for (its lower back tilts the table in her unturned frame, [FreeBack]). */
        val free: FreeLegPose? = null,
        /** On her back, how far the leg is raised off the bed ([LegRaise]), degrees. */
        val raise: Float = 0f,
        /** A raised leg as it lay on the bed before it was turned up ([raise]); its skin is posed from this ([LegRaiseSkin]). */
        val lying: SideLegIkSolution? = null
    )

    internal data class LegPairIkSolution(
        val left: SideLegIkSolution,
        val right: SideLegIkSolution,
        val minSurfaceSeparation: Float,
        val maxContactCompression: Float,
        val isAllFours: Boolean = false
    ) {
        /** Both legs as they lay on the bed before either was raised ([LegRaise]). */
        fun onTheBed(): LegPairIkSolution =
            if (left.lying == null && right.lying == null) this else copy(left = left.lying ?: left, right = right.lying ?: right)
    }

    /**
     * Solved cushion-space contact shadow descriptors for both feet/heels and lower legs/calves,
     * driven directly by [LegPairIkSolution] rather than spread heuristics or static rest bakes.
     */
    data class LegShadowContact(
        val leftHeelX: Float,
        val leftHeelY: Float,
        val leftHeelClearance: Float,
        val leftCalfDirX: Float,
        val rightHeelX: Float,
        val rightHeelY: Float,
        val rightHeelClearance: Float,
        val rightCalfDirX: Float,
        val leftCalfX: Float,
        val leftCalfY: Float,
        val leftCalfClearance: Float,
        val leftCalfDirY: Float,
        val rightCalfX: Float,
        val rightCalfY: Float,
        val rightCalfClearance: Float,
        val rightCalfDirY: Float
    )

    fun defaultRestLegShadowContact(): LegShadowContact {
        val restPair = solveLegPairIk(
            leftSpread = 0f,
            rightSpread = 0f,
            leftKneeShift = 0f,
            rightKneeShift = 0f
        )
        return computeLegShadowContact(restPair, leftExtend = 0f, rightExtend = 0f)
    }

    /**
     * A free pose off all fours: (x, y, z) of her unturned frame pushed along its ground's up to [need] above it (the
     * general form of the all-fours "z no further than the table" clamps), through her lower back if it is bent.
     */
    internal fun liftOffGround(free: FreeLegPose, x: Float, y: Float, z: Float, need: Float): FloatArray {
        val out = FloatArray(3)
        val back = free.back
        // Off all fours what carries her touches the ground ([FreeSupport]): skin is kept at it, not above it as on
        // the table (the table there lies just below the ground instead), so [need] does not apply.
        if (back != null) back.lift(x, y, z, 0f, out) else free.ground.lift(x, y, z, 0f, out)
        return out
    }

    internal fun computeLegShadowContact(
        pairSol: LegPairIkSolution,
        leftExtend: Float = 0f,
        rightExtend: Float = 0f
    ): LegShadowContact {
        if (pairSol.isAllFours) {
            fun allFoursSideContact(sol: SideLegIkSolution): FloatArray {
                // Anchor primary contact shadow at knee pad, and elongated contact shadow along shin/instep. A free
                // pose's lower back turns her legs with her pelvis: the shadows follow the knee and shin as drawn.
                val back = sol.free?.back
                // Off all fours (another ground) the shadows, laid on the table, are off.
                if (sol.free != null && !sol.free.ground.isAllFours) return floatArrayOf(sol.knee.x, sol.knee.y, 9f, 0f, sol.ankle.x, sol.ankle.y, 9f, 1f)
                val knee = if (back == null) sol.knee else FloatArray(3).let { back.pelvis(sol.knee.x, sol.knee.y, sol.knee.z, it); Vec3(it[0], it[1], it[2]) }
                val ankle = if (back == null) sol.ankle else FloatArray(3).let { back.pelvis(sol.ankle.x, sol.ankle.y, sol.ankle.z, it); Vec3(it[0], it[1], it[2]) }
                val kx = knee.x
                val ky = knee.y
                val kneeTableZ = BlossomBodyBuilder.allFoursTableSurfaceZ(ky)
                val kneeClearance = max(0f, (kneeTableZ - (knee.z + 0.36f)) * 0.972f)

                if (sol.toesTucked) {
                    val toe = sol.ankle + sol.poseFoot.axisY * 1.12f + sol.poseFoot.axisZ * 0.33f
                    return floatArrayOf(kx, ky, kneeClearance, sol.poseFoot.axisZ.x, toe.x, toe.y, 0f, sol.poseFoot.axisZ.y)
                }
                val cx = knee.x * 0.42f + ankle.x * 0.58f
                val cy = knee.y * 0.42f + ankle.y * 0.58f
                val cz = knee.z * 0.42f + ankle.z * 0.58f
                val shinTableZ = BlossomBodyBuilder.allFoursTableSurfaceZ(cy)
                val shinClearance = max(0f, (shinTableZ - (cz + 0.28f)) * 0.972f)
                val dx = ankle.x - knee.x
                val dy = ankle.y - knee.y
                val dLen = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-4f)
                return floatArrayOf(kx, ky, kneeClearance, dx / dLen, cx, cy, shinClearance, dy / dLen)
            }
            val l = allFoursSideContact(pairSol.left)
            val r = allFoursSideContact(pairSol.right)
            return LegShadowContact(
                leftHeelX = l[0], leftHeelY = l[1], leftHeelClearance = l[2], leftCalfDirX = l[3],
                rightHeelX = r[0], rightHeelY = r[1], rightHeelClearance = r[2], rightCalfDirX = r[3],
                leftCalfX = l[4], leftCalfY = l[5], leftCalfClearance = l[6], leftCalfDirY = l[7],
                rightCalfX = r[4], rightCalfY = r[5], rightCalfClearance = r[6], rightCalfDirY = r[7]
            )
        }
        fun sideContact(sol: SideLegIkSolution, extRaw: Float): FloatArray {
            val ext = extRaw.coerceIn(0f, 1f)
            // When bent (ext=0), foot sole rests flat so shadow centers slightly forward of heel;
            // when extended (ext=1), toes lift gently and shadow focuses cleanly beneath the grounded heel.
            val soleShift = 0.30f * (1f - ext)
            val hx = sol.heelContact.x + sol.poseFoot.axisY.x * soleShift
            val hy = sol.heelContact.y + sol.poseFoot.axisY.y * soleShift
            val heelMatZ = BlossomBodyBuilder.mattressSurfaceZ(hy)
            val heelClearance = max(0f, sol.heelContact.z - heelMatZ)

            // Lower-leg / calf shadow anchored at lower-mid shin, oriented along exact 2D knee->ankle axis
            val cx = sol.knee.x * 0.42f + sol.ankle.x * 0.58f
            val cy = sol.knee.y * 0.42f + sol.ankle.y * 0.58f
            val cz = sol.knee.z * 0.42f + sol.ankle.z * 0.58f
            val calfMatZ = BlossomBodyBuilder.mattressSurfaceZ(cy)
            // Calf soft-tissue radius ~0.34; clearance approaches ~0.18 when extended flat and ~0.95 when bent high
            val calfClearance = max(0f, (cz - 0.34f) - calfMatZ)
            val dx = sol.ankle.x - sol.knee.x
            val dy = sol.ankle.y - sol.knee.y
            val dLen = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-4f)
            return floatArrayOf(hx, hy, heelClearance, dx / dLen, cx, cy, calfClearance, dy / dLen)
        }
        val l = sideContact(pairSol.left, leftExtend)
        val r = sideContact(pairSol.right, rightExtend)
        return LegShadowContact(
            leftHeelX = l[0], leftHeelY = l[1], leftHeelClearance = l[2], leftCalfDirX = l[3],
            rightHeelX = r[0], rightHeelY = r[1], rightHeelClearance = r[2], rightCalfDirX = r[3],
            leftCalfX = l[4], leftCalfY = l[5], leftCalfClearance = l[6], leftCalfDirY = l[7],
            rightCalfX = r[4], rightCalfY = r[5], rightCalfClearance = r[6], rightCalfDirY = r[7]
        )
    }

    /**
     * Exact 1:1 CPU mirror of `VulvaGlRenderer`'s solved-joint foot + lower-leg drape contact shadow
     * evaluator, enabling unit tests to assert zero stale rest shadows, planted stability, and height fade.
     */
    fun evaluateSolvedDrapeShadowAt(
        x: Float,
        y: Float,
        contact: LegShadowContact
    ): Float {
        fun evalSide(
            hx: Float, hy: Float, hClear: Float,
            cx: Float, cy: Float, cClear: Float,
            dirX: Float, dirY: Float
        ): Float {
            val hAtt = exp(-max(0f, hClear) * 2.2f)
            val hSpread = 1f + max(0f, hClear) * 0.55f
            val rxH = (x - hx) / (0.46f * hSpread)
            val ryH = (y - hy) / (0.64f * hSpread)
            val shHeel = exp(-(rxH * rxH + ryH * ryH)) * 0.46f * hAtt

            val cAtt = exp(-max(0f, cClear) * 1.45f)
            val cSpread = 1f + max(0f, cClear) * 0.42f
            val relX = x - cx
            val relY = y - cy
            val along = (relX * dirX + relY * dirY) / (1.08f * cSpread)
            val across = (-relX * dirY + relY * dirX) / (0.46f * cSpread)
            val shCalf = exp(-(along * along + across * across)) * 0.34f * cAtt
            return max(shHeel, shCalf)
        }
        val shL = evalSide(
            contact.leftHeelX, contact.leftHeelY, contact.leftHeelClearance,
            contact.leftCalfX, contact.leftCalfY, contact.leftCalfClearance,
            contact.leftCalfDirX, contact.leftCalfDirY
        )
        val shR = evalSide(
            contact.rightHeelX, contact.rightHeelY, contact.rightHeelClearance,
            contact.rightCalfX, contact.rightCalfY, contact.rightCalfClearance,
            contact.rightCalfDirX, contact.rightCalfDirY
        )
        return max(shL, shR).coerceIn(0f, 0.54f)
    }

    /**
     * Stateful per-scene heel contact tracker that captures exact cushion-space heel coordinates
     * on entry to a planted pulse (`planted == true`) and smoothly decays any transition offset
     * when exiting back into a whole-leg sweep (`planted == false`) so there is never a snap.
     */
    class PlantedHeelTracker {
        var initialized: Boolean = false
        var leftWasPlanted: Boolean = false
        var rightWasPlanted: Boolean = false
        var leftAnchorX: Float = -ANKLE_AX
        var leftAnchorY: Float = ANKLE_Y
        var rightAnchorX: Float = ANKLE_AX
        var rightAnchorY: Float = ANKLE_Y
        var lastLeftAnkleX: Float = -ANKLE_AX
        var lastLeftAnkleY: Float = ANKLE_Y
        var lastRightAnkleX: Float = ANKLE_AX
        var lastRightAnkleY: Float = ANKLE_Y
        var leftExitOffsetX: Float = 0f
        var leftExitOffsetY: Float = 0f
        var rightExitOffsetX: Float = 0f
        var rightExitOffsetY: Float = 0f

        fun reset() {
            initialized = false
            leftWasPlanted = false
            rightWasPlanted = false
            leftAnchorX = -ANKLE_AX
            leftAnchorY = ANKLE_Y
            rightAnchorX = ANKLE_AX
            rightAnchorY = ANKLE_Y
            lastLeftAnkleX = -ANKLE_AX
            lastLeftAnkleY = ANKLE_Y
            lastRightAnkleX = ANKLE_AX
            lastRightAnkleY = ANKLE_Y
            leftExitOffsetX = 0f
            leftExitOffsetY = 0f
            rightExitOffsetX = 0f
            rightExitOffsetY = 0f
        }
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        if (abs(edge1 - edge0) < 1e-6f) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun clampReachAnkle(
        hip: Vec3,
        rawAnkle: Vec3,
        femurLen: Float = FEMUR_LENGTH,
        extend: Float = 0f
    ): Vec3 {
        val ext = extend.coerceIn(0f, 1f)
        val dx = rawAnkle.x - hip.x
        val dy = rawAnkle.y - hip.y
        val dz = rawAnkle.z - hip.z
        val dist = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
        val minReach = abs(SHIN_LENGTH - femurLen) + 0.35f
        val maxReach = (femurLen + SHIN_LENGTH) * (0.965f + 0.029f * ext)
        if (dist in minReach..maxReach) return rawAnkle
        val clampedDist = dist.coerceIn(minReach, maxReach)
        val scale = clampedDist / dist
        return Vec3(hip.x + dx * scale, hip.y + dy * scale, rawAnkle.z)
    }

    /**
     * Computes the deliberate whole-leg sweep ankle position on the cushion plane strictly from
     * `spread` and `extend` (never from `kneeShift` or `tremor`).
     *
     * Outward spreads (`spread > 0`) travel smoothly into the wide stance; inward sweeps (`spread < 0`)
     * draw the heel moderately closer on the cushion (~0.56x hip rotation) so the bent knee arcs
     * markedly farther inward than the heel instead of leg and foot sliding sideways as a rigid board.
     * When `extend` increases (`0..1`), the heel glides smoothly away from the pelvis along the current
     * spread ray on the mattress while retaining a gentle natural residual knee bend (~12–14 deg).
     */
    internal fun computeSweepAnkleTarget(
        side: Float,
        spread: Float,
        useUpperThighPivot: Boolean = false,
        useFullFrontThigh: Boolean = false,
        extend: Float = 0f,
        frog: Float = 0f
    ): Vec3 {
        val f = smoothStep(0f, 1f, frog)
        if (f > 1e-5f) {
            // Frog legs: the heels come up together; spreading the legs moves the feet a little apart.
            val base = computeSweepAnkleTarget(side, spread, useUpperThighPivot, useFullFrontThigh, extend, 0f)
            val frogX = side * (FROG_ANKLE_X + 0.30f * max(0f, spread))
            val frogY = FROG_ANKLE_Y + 0.25f * max(0f, spread)
            val target = Vec3(
                base.x + (frogX - base.x) * f,
                base.y + (frogY - base.y) * f,
                base.z + (ANKLE_Z + FROG_ANKLE_LIFT - base.z) * f
            )
            val hip = when {
                useFullFrontThigh -> Vec3(side * HIP_FULL_AX, HIP_FULL_Y, HIP_FULL_Z)
                useUpperThighPivot -> Vec3(side * HIP_UPPER_AX, HIP_UPPER_Y, HIP_UPPER_Z)
                else -> Vec3(side * HIP_AX, HIP_Y, HIP_Z)
            }
            val femurLen = when {
                useFullFrontThigh -> FEMUR_LENGTH_FULL
                useUpperThighPivot -> FEMUR_LENGTH_UPPER
                else -> FEMUR_LENGTH
            }
            return clampReachAnkle(hip, target, femurLen, extend)
        }
        val clampedSpread = spread.coerceIn(BlossomSdfBodyBuilder.PEAK_MIN_LEG_SPREAD, 1.0f)
        val ext = extend.coerceIn(0f, 1f)
        if (abs(clampedSpread) < 1e-5f && ext < 1e-5f) {
            return Vec3(side * ANKLE_AX, ANKLE_Y, ANKLE_Z)
        }
        val heelFactor = if (clampedSpread < 0f) 0.56f else 0.92f
        val angleScale = when {
            useFullFrontThigh -> FULL_PIVOT_ANGLE_SCALE
            useUpperThighPivot -> UPPER_PIVOT_ANGLE_SCALE
            else -> 1f
        }
        val angle = side * clampedSpread * BlossomSdfBodyBuilder.MAX_LEG_SPREAD_RAD * heelFactor * angleScale
        val cosA = cos(angle)
        val sinA = sin(angle)
        val hipAx = when {
            useFullFrontThigh -> HIP_FULL_AX
            useUpperThighPivot -> HIP_UPPER_AX
            else -> HIP_AX
        }
        val hipY = when {
            useFullFrontThigh -> HIP_FULL_Y
            useUpperThighPivot -> HIP_UPPER_Y
            else -> HIP_Y
        }
        val hipZ = when {
            useFullFrontThigh -> HIP_FULL_Z
            useUpperThighPivot -> HIP_UPPER_Z
            else -> HIP_Z
        }
        val femurLen = when {
            useFullFrontThigh -> FEMUR_LENGTH_FULL
            useUpperThighPivot -> FEMUR_LENGTH_UPPER
            else -> FEMUR_LENGTH
        }
        val hipX = side * hipAx
        val rx = side * ANKLE_AX - hipX
        val ry = ANKLE_Y - hipY
        var ax = hipX + rx * cosA - ry * sinA
        var ay = hipY + rx * sinA + ry * cosA
        var az = ANKLE_Z

        if (ext > 1e-5f) {
            val extS = smoothStep(0f, 1f, ext)
            val dx0 = ax - hipX
            val dy0 = ay - hipY
            val rBent = sqrt(dx0 * dx0 + dy0 * dy0).coerceAtLeast(1e-4f)
            val ux = dx0 / rBent
            val uy = dy0 / rBent
            // Slightly raise ankle Z by 0.06 as the foot dorsiflexes onto the back of the heel so
            // the heel bottom rests flush on MATTRESS_TOP_Z without penetrating the drape.
            az = ANKLE_Z + 0.06f * extS
            val dz = az - hipZ
            // 0.9925 * (L1 + L2) produces ~14 deg natural residual knee bend (zero hyperextension!)
            val targetReach3D = (femurLen + SHIN_LENGTH) * 0.9925f
            val rExt = sqrt(max(0.25f, targetReach3D * targetReach3D - dz * dz))
            val rNow = rBent + (rExt - rBent) * extS
            ax = hipX + ux * rNow
            ay = hipY + uy * rNow
        }

        // Never allow opposing ankles/feet to cross through each other on the cushion
        val minMedialAnkle = 0.42f + 0.08f * ext
        if (ax * side < minMedialAnkle) {
            ax = side * minMedialAnkle
        }
        return clampReachAnkle(Vec3(hipX, hipY, hipZ), Vec3(ax, ay, az), femurLen, ext)
    }

    private fun resolveAnkleWithPlantTracker(
        side: Float,
        spread: Float,
        planted: Boolean,
        tracker: PlantedHeelTracker?,
        useUpperThighPivot: Boolean = false,
        useFullFrontThigh: Boolean = false,
        extend: Float = 0f,
        frog: Float = 0f
    ): Vec3 {
        val ext = extend.coerceIn(0f, 1f)
        val hip = when {
            useFullFrontThigh -> Vec3(side * HIP_FULL_AX, HIP_FULL_Y, HIP_FULL_Z)
            useUpperThighPivot -> Vec3(side * HIP_UPPER_AX, HIP_UPPER_Y, HIP_UPPER_Z)
            else -> Vec3(side * HIP_AX, HIP_Y, HIP_Z)
        }
        val femurLen = when {
            useFullFrontThigh -> FEMUR_LENGTH_FULL
            useUpperThighPivot -> FEMUR_LENGTH_UPPER
            else -> FEMUR_LENGTH
        }
        val rawSweep = computeSweepAnkleTarget(side, spread, useUpperThighPivot, useFullFrontThigh, ext, frog)
        if (tracker == null) return rawSweep

        val isLeft = side < 0f
        if (!tracker.initialized) {
            tracker.lastLeftAnkleX = computeSweepAnkleTarget(-1f, spread, useUpperThighPivot, useFullFrontThigh).x
            tracker.lastLeftAnkleY = computeSweepAnkleTarget(-1f, spread, useUpperThighPivot, useFullFrontThigh).y
            tracker.lastRightAnkleX = computeSweepAnkleTarget(+1f, spread, useUpperThighPivot, useFullFrontThigh).x
            tracker.lastRightAnkleY = computeSweepAnkleTarget(+1f, spread, useUpperThighPivot, useFullFrontThigh).y
        }

        val wasPlanted = if (isLeft) tracker.leftWasPlanted else tracker.rightWasPlanted
        val resolved: Vec3
        if (planted) {
            if (!wasPlanted) {
                // Entry to planted pulse: capture current cushion-space ankle/heel position with zero snap!
                val capX = if (isLeft) tracker.lastLeftAnkleX else tracker.lastRightAnkleX
                val capY = if (isLeft) tracker.lastLeftAnkleY else tracker.lastRightAnkleY
                if (isLeft) {
                    tracker.leftAnchorX = capX
                    tracker.leftAnchorY = capY
                    tracker.leftExitOffsetX = 0f
                    tracker.leftExitOffsetY = 0f
                } else {
                    tracker.rightAnchorX = capX
                    tracker.rightAnchorY = capY
                    tracker.rightExitOffsetX = 0f
                    tracker.rightExitOffsetY = 0f
                }
            }
            val ax = if (isLeft) tracker.leftAnchorX else tracker.rightAnchorX
            val ay = if (isLeft) tracker.leftAnchorY else tracker.rightAnchorY
            resolved = clampReachAnkle(hip, Vec3(ax, ay, rawSweep.z), femurLen, ext)
        } else {
            if (wasPlanted) {
                // Exiting planted pulse into sweep: record delta offset and decay smoothly to zero (zero snap!)
                val prevX = if (isLeft) tracker.leftAnchorX else tracker.rightAnchorX
                val prevY = if (isLeft) tracker.leftAnchorY else tracker.rightAnchorY
                if (isLeft) {
                    tracker.leftExitOffsetX = prevX - rawSweep.x
                    tracker.leftExitOffsetY = prevY - rawSweep.y
                } else {
                    tracker.rightExitOffsetX = prevX - rawSweep.x
                    tracker.rightExitOffsetY = prevY - rawSweep.y
                }
            } else {
                // Smoothly decay any residual post-plant offset as the leg sweeps onward
                if (isLeft) {
                    tracker.leftExitOffsetX *= 0.80f
                    tracker.leftExitOffsetY *= 0.80f
                    if (abs(tracker.leftExitOffsetX) < 1e-4f) tracker.leftExitOffsetX = 0f
                    if (abs(tracker.leftExitOffsetY) < 1e-4f) tracker.leftExitOffsetY = 0f
                } else {
                    tracker.rightExitOffsetX *= 0.80f
                    tracker.rightExitOffsetY *= 0.80f
                    if (abs(tracker.rightExitOffsetX) < 1e-4f) tracker.rightExitOffsetX = 0f
                    if (abs(tracker.rightExitOffsetY) < 1e-4f) tracker.rightExitOffsetY = 0f
                }
            }
            val offX = if (isLeft) tracker.leftExitOffsetX else tracker.rightExitOffsetX
            val offY = if (isLeft) tracker.leftExitOffsetY else tracker.rightExitOffsetY
            resolved = clampReachAnkle(hip, Vec3(rawSweep.x + offX, rawSweep.y + offY, rawSweep.z), femurLen, ext)
        }

        if (isLeft) {
            tracker.leftWasPlanted = planted
            tracker.lastLeftAnkleX = resolved.x
            tracker.lastLeftAnkleY = resolved.y
        } else {
            tracker.rightWasPlanted = planted
            tracker.lastRightAnkleX = resolved.x
            tracker.lastRightAnkleY = resolved.y
        }
        return resolved
    }

    /**
     * Builds a consistent right-handed bone frame whose `axisY` aligns with `boneDir` and whose
     * `axisZ` lies in the knee bend plane (`bendUpHint`), guaranteeing zero axial twist discontinuity
     * between thigh and shin at the knee joint.
     */
    private fun buildBoneFrame(origin: Vec3, boneDir: Vec3, bendUpHint: Vec3): OrthoFrame {
        val ay = boneDir.normalized()
        var az = bendUpHint - ay * bendUpHint.dot(ay)
        if (az.len() < 1e-5f) {
            val fallback = Vec3(0f, 0f, 1f)
            az = (fallback - ay * fallback.dot(ay)).normalized()
        } else {
            az = az.normalized()
        }
        val ax = ay.cross(az).normalized()
        az = ax.cross(ay).normalized()
        return OrthoFrame(origin, ax, ay, az)
    }

    /**
     * Exact Rodrigues shortest-arc parallel transport of an orthonormal bone frame `rest` so its
     * bone axis (`rest.y`) aligns with `newDirRaw` with strictly zero artificial axial twist or
     * projection counter-roll around the hip socket.
     */
    private fun parallelTransportFrame(origin: Vec3, rest: OrthoFrame, newDirRaw: Vec3): OrthoFrame {
        val a = rest.axisY
        val b = newDirRaw.normalized()
        val dot = a.dot(b).coerceIn(-1f, 1f)
        if (dot > 0.99999f) return OrthoFrame(origin, rest.axisX, rest.axisY, rest.axisZ)
        val axisRaw = a.cross(b)
        val sinT = axisRaw.len()
        if (sinT < 1e-5f) return OrthoFrame(origin, rest.axisX, b, rest.axisZ)
        val k = axisRaw * (1f / sinT)
        val cosT = dot
        fun rot(v: Vec3): Vec3 {
            val kv = k.dot(v)
            val kxv = k.cross(v)
            return v * cosT + kxv * sinT + k * (kv * (1f - cosT))
        }
        val nx = rot(rest.axisX).normalized()
        val ny = b
        val nz = nx.cross(ny).normalized()
        val nxOrtho = ny.cross(nz).normalized()
        return OrthoFrame(origin, nxOrtho, ny, nz)
    }

    /**
     * Builds a cushion-grounded foot frame anchored at `ankle`, keeping the sole flat on the exam
     * mattress (`axisZ = (0, 0, 1)`) while yaw-pivoting naturally around the heel as the knee and
     * shin swing inward or outward.
     */
    private fun buildFootFrame(
        side: Float,
        hip: Vec3,
        ankle: Vec3,
        isRest: Boolean,
        extend: Float = 0f,
        frog: Float = 0f
    ): OrthoFrame {
        val ext = extend.coerceIn(0f, 1f)
        if (frog > 1e-4f && !isRest) {
            // Frog legs: the foot keeps pointing down the table and rolls onto its outer edge, sole turned inward.
            val flat = buildFootFrame(side, hip, ankle, isRest = false, extend = ext, frog = 0f)
            val restDir = Vec3(side * 0.14f, -0.99f, 0f).normalized()
            val ay = (flat.axisY * (1f - frog) + restDir * frog).normalized()
            val up0 = flat.axisZ
            val ax0 = ay.cross(up0).normalized()
            val lateral = ax0 * -side
            val roll = FROG_FOOT_ROLL * frog
            val tilted = up0 * cos(roll) + lateral * sin(roll)
            val az = (tilted - ay * tilted.dot(ay)).normalized()
            return OrthoFrame(ankle, ay.cross(az).normalized(), ay, az)
        }
        // Rest foot longitudinal heading in XY from ankle toward forefoot (~slightly outward-angled)
        val restDirX = side * 0.14f
        val restDirY = -0.99f
        val restYaw = atan2(restDirX, restDirY)
        val restAnkle = Vec3(side * ANKLE_AX, ANKLE_Y, ANKLE_Z)
        val yaw = if ((isRest || (ankle - restAnkle).len() < 1e-5f) && ext < 1e-4f) {
            restYaw
        } else {
            // Drive foot yaw strictly from hip-to-ankle abduction so planted feet (fixed ankle)
            // stay 100% locked on the cushion (heel + toes) during knee pulses/tremor, while
            // whole-leg sweeps smoothly turn the foot with the abducting leg.
            val haYaw = atan2(ankle.x - hip.x, ankle.y - hip.y)
            val restHaYaw = atan2(restAnkle.x - hip.x, restAnkle.y - hip.y)
            var deltaYaw = haYaw - restHaYaw
            while (deltaYaw > Math.PI) deltaYaw -= (2.0 * Math.PI).toFloat()
            while (deltaYaw < -Math.PI) deltaYaw += (2.0 * Math.PI).toFloat()
            // Subtle natural outward relaxation yaw (+0.09 rad) when the leg extends flat on the mattress
            restYaw + (deltaYaw * 0.82f).coerceIn(-0.55f, 0.55f) - side * (0.09f * smoothStep(0f, 1f, ext))
        }
        val ayFlat = Vec3(sin(yaw), cos(yaw), 0f).normalized()
        val azFlat = Vec3(0f, 0f, 1f)
        if (ext < 1e-4f) {
            val ax = ayFlat.cross(azFlat).normalized()
            return OrthoFrame(ankle, ax, ayFlat, azFlat)
        }
        // As the leg straightens, dorsiflex the foot naturally upward (~38 deg) so the heel rests
        // comfortably on the mattress and the ankle holds a relaxed supine angle (~118 deg) without kinking.
        val tiltRad = smoothStep(0f, 1f, ext) * 0.66f
        val cT = cos(tiltRad)
        val sT = sin(tiltRad)
        val ay = (ayFlat * cT + azFlat * sT).normalized()
        val az = (azFlat * cT - ayFlat * sT).normalized()
        val ax = ay.cross(az).normalized()
        return OrthoFrame(ankle, ax, ay, az)
    }

    private fun computeDesiredKneeTarget(
        side: Float,
        spread: Float,
        kneeShift: Float,
        tremor: Float,
        useUpperThighPivot: Boolean = false,
        useFullFrontThigh: Boolean = false,
        frog: Float = 0f
    ): Vec3 {
        val f = smoothStep(0f, 1f, frog)
        if (f > 1e-5f) {
            // Frog legs: the knee falls out toward the table; a squeeze or tremor still brings it up and in.
            val base = computeDesiredKneeTarget(side, spread, kneeShift, tremor, useUpperThighPivot, useFullFrontThigh, 0f)
            val ks = kneeShift.coerceIn(-1.15f, 1.0f)
            val tr = tremor.coerceIn(-0.45f, 0.45f)
            val fx = side * (FROG_KNEE_X + 0.35f * spread + 0.9f * ks + 0.19f * tr)
            val fz = FROG_KNEE_Z - 0.10f * spread - 0.55f * min(0f, ks)
            return Vec3(base.x + (fx - base.x) * f, base.y + (FROG_KNEE_Y - base.y) * f, base.z + (fz - base.z) * f)
        }
        val clampedSpread = spread.coerceIn(BlossomSdfBodyBuilder.PEAK_MIN_LEG_SPREAD, 1.0f)
        val clampedKs = kneeShift.coerceIn(-1.15f, 1.0f)
        val clampedTremor = tremor.coerceIn(-0.45f, 0.45f)

        val angleScale = when {
            useFullFrontThigh -> FULL_PIVOT_ANGLE_SCALE
            useUpperThighPivot -> UPPER_PIVOT_ANGLE_SCALE
            else -> 1f
        }
        val angle = side * clampedSpread * BlossomSdfBodyBuilder.MAX_LEG_SPREAD_RAD * angleScale
        val cosA = cos(angle)
        val sinA = sin(angle)
        val hipAx = when {
            useFullFrontThigh -> HIP_FULL_AX
            useUpperThighPivot -> HIP_UPPER_AX
            else -> HIP_AX
        }
        val hipY = when {
            useFullFrontThigh -> HIP_FULL_Y
            useUpperThighPivot -> HIP_UPPER_Y
            else -> HIP_Y
        }
        val hipX = side * hipAx
        val rx = side * KNEE_AX - hipX
        val ry = KNEE_Y - hipY
        var kx = hipX + rx * cosA - ry * sinA
        val ky = hipY + rx * sinA + ry * cosA
        val kz = KNEE_Z - 0.14f * clampedSpread

        val lateralAmp = if (clampedKs < 0f) 0.94f else 0.78f
        kx += side * clampedKs * lateralAmp
        // Feed tremor through the knee target (never ankle!) so held squeezes tremble under contact
        kx += side * clampedTremor * 0.19f
        val kzFinal = kz - 0.095f * clampedKs
        return Vec3(kx, ky, kzFinal)
    }

    /**
     * Exact analytical 2-bone IK solve for one leg given fixed hip `H`, grounded ankle `A`,
     * and desired knee target `kneeTarget`. Guarantees `|K - H| == femurLen` and
     * `|A - K| == SHIN_LENGTH` with a strictly upward (`+Z`) bend plane that cannot flip.
     */
    private fun solveTwoBoneSide(
        side: Float,
        ankle: Vec3,
        kneeTarget: Vec3,
        isRestPose: Boolean,
        contactCompress: FloatArray = FloatArray(CONTACT_STATION_U.size),
        contactDirToOther: Vec3 = Vec3(-side, 0f, 0f),
        useUpperThighPivot: Boolean = false,
        useFullFrontThigh: Boolean = false,
        extend: Float = 0f,
        frog: Float = 0f
    ): SideLegIkSolution {
        val ext = extend.coerceIn(0f, 1f)
        val f = smoothStep(0f, 1f, frog)
        val hip = when {
            useFullFrontThigh -> Vec3(side * HIP_FULL_AX, HIP_FULL_Y, HIP_FULL_Z)
            useUpperThighPivot -> Vec3(side * HIP_UPPER_AX, HIP_UPPER_Y, HIP_UPPER_Z)
            else -> Vec3(side * HIP_AX, HIP_Y, HIP_Z)
        }
        val femurLen = when {
            useFullFrontThigh -> FEMUR_LENGTH_FULL
            useUpperThighPivot -> FEMUR_LENGTH_UPPER
            else -> FEMUR_LENGTH
        }
        val restKnee = Vec3(side * KNEE_AX, KNEE_Y, KNEE_Z)
        val restAnkle = Vec3(side * ANKLE_AX, ANKLE_Y, ANKLE_Z)

        val restBendPlane = computeBendPlaneUp(hip, restKnee, restAnkle)
        val restFemur = buildBoneFrame(hip, restKnee - hip, restBendPlane)
        val restShin = buildBoneFrame(restKnee, restAnkle - restKnee, restBendPlane)
        val restFoot = buildFootFrame(side, hip, restAnkle, isRest = true)

        if (isRestPose) {
            return SideLegIkSolution(
                side = side,
                hip = hip,
                knee = restKnee,
                ankle = restAnkle,
                heelContact = Vec3(side * HEEL_AX, HEEL_Y, HEEL_Z),
                restFemur = restFemur,
                poseFemur = restFemur,
                restShin = restShin,
                poseShin = restShin,
                restFoot = restFoot,
                poseFoot = restFoot,
                femurLength = femurLen,
                shinLength = SHIN_LENGTH,
                isRestPose = true,
                contactCompress = contactCompress,
                contactDirToOther = contactDirToOther
            )
        }

        val ha = ankle - hip
        val dRaw = ha.len().coerceAtLeast(1e-5f)
        val minD = abs(SHIN_LENGTH - femurLen) + 0.14f
        val maxD = (femurLen + SHIN_LENGTH) * (0.985f + 0.009f * ext)
        val d = dRaw.coerceIn(minD, maxD)
        val uHa = ha * (1f / dRaw)
        val safeAnkle = if (abs(d - dRaw) > 1e-5f) hip + uHa * d else ankle

        val l1 = femurLen
        val l2 = SHIN_LENGTH
        val alongDist = ((l1 * l1 + d * d - l2 * l2) / (2f * d)).coerceIn(-l1 * 0.995f, l1 * 0.995f)
        val perpHeight = sqrt(max(0f, l1 * l1 - alongDist * alongDist))

        // Project desired knee offset perpendicular to chord H->A
        val desRel = kneeTarget - hip
        var pole = desRel - uHa * desRel.dot(uHa)
        // Blend a tiny upward stability anchor and strictly bound lateral roll so the knee NEVER flips!
        val upWorld = Vec3(0f, 0f, 1f)
        val upPerp = (upWorld - uHa * upWorld.dot(uHa)).normalized()
        if (pole.len() < 1e-4f) {
            pole = upPerp
        } else {
            // As the leg extends flat, keep the residual ~14 deg knee bend pointing cleanly upward (+Z)
            val upStabilize = 0.03f + 0.55f * smoothStep(0.15f, 0.95f, ext)
            pole = (pole.normalized() + upPerp * upStabilize).normalized()
            val upComp = pole.dot(upPerp)
            // Limit knee bend plane tilt to <= 62 degrees from vertical sagittal plane (cos(62°) ≈ 0.47);
            // frog legs let the knees fall much further open
            val minUpComp = (0.47f + 0.42f * smoothStep(0.20f, 0.95f, ext)) * (1f - f) + FROG_MIN_UP_COMP * f
            if (upComp < minUpComp) {
                val latPart = (pole - upPerp * upComp).normalized()
                val latWeight = sqrt(max(0f, 1f - minUpComp * minUpComp))
                pole = (upPerp * minUpComp + latPart * latWeight).normalized()
            }
        }

        val posedKnee = hip + uHa * alongDist + pole * perpHeight
        val poseBendPlane = computeBendPlaneUp(hip, posedKnee, safeAnkle)
        // Exact minimal-twist shortest-arc parallel transport for the femur ball-and-socket hip swing
        // (zero projection counter-roll on the anterior thigh & zero corkscrew twist at the groin),
        // and smooth knee-plane blended parallel transport for the tibia hinge!
        val femurTransported = parallelTransportFrame(hip, restFemur, posedKnee - hip)
        // Frog legs: the thigh also turns outward on its own axis, so the knee's hinge moves toward the bend plane the
        // knee has fallen into (the knee bends, it does not fold sideways). Only part of the turn: the skin behind the
        // hip turns with the thigh, and the whole turn drags it inward against the buttock into a sharp crease.
        val poseFemur = if (f > 1e-4f) rollFrameToward(femurTransported, poseBendPlane, f * FROG_FEMUR_ROLL_SHARE) else femurTransported
        val shinTransported = parallelTransportFrame(posedKnee, restShin, safeAnkle - posedKnee)
        val shinPlaneShare = 0.45f + 0.55f * f
        val shinUpHint = (shinTransported.axisZ * (1f - shinPlaneShare) + poseBendPlane * shinPlaneShare).normalized()
        val poseShin = buildBoneFrame(posedKnee, safeAnkle - posedKnee, shinUpHint)
        val footUnmoved = (safeAnkle - restAnkle).len() < 1e-5f && ext < 1e-4f
        val poseFoot = if (footUnmoved) restFoot else buildFootFrame(side, hip, safeAnkle, isRest = false, extend = ext, frog = f)

        // Heel contact tracks the exact solved foot frame mapped from rest heel contact point
        val heelLocal = restFoot.worldToLocalPoint(side * HEEL_AX, HEEL_Y, HEEL_Z)
        val heelPosed = poseFoot.localToWorldPoint(heelLocal.x, heelLocal.y, heelLocal.z)

        return SideLegIkSolution(
            side = side,
            hip = hip,
            knee = posedKnee,
            ankle = safeAnkle,
            heelContact = Vec3(heelPosed.x, heelPosed.y, max(HEEL_Z, heelPosed.z)),
            restFemur = restFemur,
            poseFemur = poseFemur,
            restShin = restShin,
            poseShin = poseShin,
            restFoot = restFoot,
            poseFoot = poseFoot,
            femurLength = (posedKnee - hip).len(),
            shinLength = (safeAnkle - posedKnee).len(),
            isRestPose = false,
            contactCompress = contactCompress,
            contactDirToOther = contactDirToOther
        )
    }

    /**
     * A free pose's relaxed foot for one leg posed at [hip], [knee], [ankle] (her unturned frame): its toe direction
     * (y) and the axis it turns about with (z), as the free-pose leg solve carries them on the shin. Turned by p toward
     * the sole: y(p) = y cos p - z sin p, z(p) = z cos p + y sin p ([FreeBalance] reads the same frames).
     */
    internal fun freeFootBasis(side: Float, useUpperThighPivot: Boolean, useFullFrontThigh: Boolean,
                               hip: Vec3, knee: Vec3, ankle: Vec3): Array<Vec3> {
        val restHip = when {
            useFullFrontThigh -> Vec3(side * HIP_FULL_AX, HIP_FULL_Y, HIP_FULL_Z)
            useUpperThighPivot -> Vec3(side * HIP_UPPER_AX, HIP_UPPER_Y, HIP_UPPER_Z)
            else -> Vec3(side * HIP_AX, HIP_Y, HIP_Z)
        }
        val restKnee = Vec3(side * KNEE_AX, KNEE_Y, KNEE_Z)
        val restAnkle = Vec3(side * ANKLE_AX, ANKLE_Y, ANKLE_Z)
        val restBendPlane = computeBendPlaneUp(restHip, restKnee, restAnkle)
        val restShin = buildBoneFrame(restKnee, restAnkle - restKnee, restBendPlane)
        val restFoot = buildFootFrame(side, restHip, restAnkle, isRest = true)
        val poseBendPlane = computeBendPlaneUp(hip, knee, ankle)
        val shinTransported = parallelTransportFrame(knee, restShin, ankle - knee)
        val shinUpHint = (shinTransported.axisZ * 0.55f + poseBendPlane * 0.45f).normalized()
        val poseShin = buildBoneFrame(knee, ankle - knee, shinUpHint)
        val y0 = BlossomArmIkRig.rotWorldAxis(restShin, poseShin, restFoot.axisY.x, restFoot.axisY.y, restFoot.axisY.z)
        val z0 = BlossomArmIkRig.rotWorldAxis(restShin, poseShin, restFoot.axisZ.x, restFoot.axisZ.y, restFoot.axisZ.z)
        return arrayOf(y0, z0)
    }

    private fun computeBendPlaneUp(hip: Vec3, knee: Vec3, ankle: Vec3): Vec3 {
        val ha = (ankle - hip).normalized()
        val hk = knee - hip
        val perp = hk - ha * hk.dot(ha)
        return if (perp.len() > 1e-4f) perp.normalized() else Vec3(0f, 0f, 1f)
    }

    /**
     * Turns [frame] about its bone axis by [share] of the angle that brings its `axisZ` into the plane of the bone and
     * [planeUp] (a bend-plane direction).
     */
    private fun rollFrameToward(frame: OrthoFrame, planeUp: Vec3, share: Float): OrthoFrame {
        val axis = frame.axisY
        val want = planeUp - axis * planeUp.dot(axis)
        if (want.len() < 1e-5f) return frame
        val w = want.normalized()
        val have = frame.axisZ
        val ang = atan2(have.cross(w).dot(axis), have.dot(w).coerceIn(-1f, 1f)) * share
        val c = cos(ang)
        val s = sin(ang)
        val nz = (have * c + axis.cross(have) * s).normalized()
        return OrthoFrame(frame.origin, axis.cross(nz).normalized(), axis, nz)
    }

    /**
     * Analytical 2-bone kneeling solver for the All-Fours examination position.
     * Places knees, shins, and plantar-flexed insteps flush along [BlossomBodyBuilder.allFoursTableSurfaceZ]
     * while preserving exact [FEMUR_LENGTH] / [FEMUR_LENGTH_FULL] and [SHIN_LENGTH] bone lengths and
     * supporting realistic kneeling leg-spread adjustments (`leftSpread`, `rightSpread`).
     */
    private fun solveAllFoursLegSide(
        side: Float,
        rawSpread: Float,
        kneeShift: Float,
        tremor: Float,
        useUpperThighPivot: Boolean,
        useFullFrontThigh: Boolean,
        toesTucked: Boolean,
        free: FreeLegPose? = null
    ): SideLegIkSolution {
        val restHip = when {
            useFullFrontThigh -> Vec3(side * HIP_FULL_AX, HIP_FULL_Y, HIP_FULL_Z)
            useUpperThighPivot -> Vec3(side * HIP_UPPER_AX, HIP_UPPER_Y, HIP_UPPER_Z)
            else -> Vec3(side * HIP_AX, HIP_Y, HIP_Z)
        }
        val femurLen = when {
            useFullFrontThigh -> FEMUR_LENGTH_FULL
            useUpperThighPivot -> FEMUR_LENGTH_UPPER
            else -> FEMUR_LENGTH
        }
        val restKnee = Vec3(side * KNEE_AX, KNEE_Y, KNEE_Z)
        val restAnkle = Vec3(side * ANKLE_AX, ANKLE_Y, ANKLE_Z)
        val restBendPlane = computeBendPlaneUp(restHip, restKnee, restAnkle)
        val restFemur = buildBoneFrame(restHip, restKnee - restHip, restBendPlane)
        val restShin = buildBoneFrame(restKnee, restAnkle - restKnee, restBendPlane)
        val restFoot = buildFootFrame(side, restHip, restAnkle, isRest = true)

        val hip: Vec3
        val posedKnee: Vec3
        val posedAnkle: Vec3
        var freeHip = 0f
        var freeKnee = 0f
        if (free != null) {
            // Free pose: the hip lifts with the pelvis (from the sliders), the knee and ankle follow the hip, outward
            // and knee angles. The hip bends no further than keeps the knee clear of the table, then the knee bends as
            // much more as keeps the ankle clear.
            hip = free.hip(side, restHip)
            // With her lower back bent the table is tilted in her unturned frame ([FreeBack.clear]); off all fours she
            // rests on the pose's own ground ([Ground]).
            val back = free.back
            val ground = free.ground
            fun clear(p: Vec3) = back?.clear(p.x, p.y, p.z)
                ?: if (ground.isAllFours) ((BlossomBodyBuilder.allFoursTableSurfaceZ(p.y) - p.z) * -BlossomBodyBuilder.ALL_FOURS_UP_Z)
                else ground.clear(p.x, p.y, p.z)
            val hipSlider = free.hipDeg(side)
            freeHip = hipSlider
            // The knee and ankle rules keep the limbs that do not carry her above the ground ([FreePosition.support]):
            // kneeling her knees, shins and feet rest on it. (The foot's turn below stays: it lays a foot along the shin,
            // as a kneeling foot rests.) Sitting the hip and knee are solved together instead (below).
            // Kneeling and standing her balance decides ([FreeBalance]): a leg that carries her uses none of the rules
            // (its knee and foot come from the balance); one that does not keeps all three.
            val support = free.position.support
            val carrying = free.carries(side)
            val kneeRule = if (free.position.balanced) !carrying
                else support != FreePosition.Support.KNEES_SHINS_FEET && support != FreePosition.Support.SEAT_AND_THIGHS
            // Sitting none of the rules acts; on her back with her feet down the knee is solved instead (below).
            val feetDown = free.feetOnGround
            val ankleRule = if (free.position.balanced) !carrying
                else support != FreePosition.Support.KNEES_SHINS_FEET && support != FreePosition.Support.SEAT_AND_THIGHS && !feetDown
            // Lying on her side the ground is what her lower leg would turn out into: it turns only as far as keeps the
            // knee and ankle clear, and its hip and knee stay as bent as they are set.
            var out = free.outwardOf(side)
            if (free.position == FreePosition.ON_SIDE && side < 0f) {
                fun low(o: Float): Boolean {
                    val k = free.knee(side, hip, femurLen, hipSlider, o)
                    return clear(k) < FreeLegPose.KNEE_CLEAR || clear(free.ankle(side, k, SHIN_LENGTH, hipSlider, free.kneeOf(side))) < FreeLegPose.ANKLE_CLEAR
                }
                if (low(out)) {
                    var lo = FreeLegPose.SIDE_IN_MAX
                    repeat(28) { val mid = 0.5f * (lo + out); if (low(mid)) out = mid else lo = mid }
                    out = lo
                }
            }
            if (kneeRule && clear(free.knee(side, hip, femurLen, hipSlider, out)) < FreeLegPose.KNEE_CLEAR) {
                var lo = 0f
                var hi = hipSlider
                repeat(28) {
                    val mid = 0.5f * (lo + hi)
                    if (clear(free.knee(side, hip, femurLen, mid, out)) >= FreeLegPose.KNEE_CLEAR) lo = mid else hi = mid
                }
                freeHip = lo
            }
            val seated = free.position == FreePosition.SITTING
            if (seated) {
                // Sitting: the hip bends as much more as keeps the knee and, with the leg straight, the ankle off the floor.
                fun low(h: Float): Boolean {
                    val k = free.knee(side, hip, femurLen, h)
                    return clear(k) < FreeLegPose.KNEE_CLEAR ||
                        clear(free.ankle(side, k, SHIN_LENGTH, h, 0f)) < FreeLegPose.SITTING_ANKLE
                }
                if (low(freeHip)) {
                    var lo = freeHip
                    var hi = freeHip + 60f
                    repeat(28) { val mid = 0.5f * (lo + hi); if (low(mid)) lo = mid else hi = mid }
                    freeHip = hi
                }
            }
            posedKnee = free.knee(side, hip, femurLen, freeHip, out)
            freeKnee = if (carrying) free.posedKneeDeg(side) else free.kneeOf(side)
            if (seated) {
                // Then the knee bends until the foot rests on the floor.
                fun ankleClear(k: Float) = clear(free.ankle(side, posedKnee, SHIN_LENGTH, freeHip, k))
                var lo = 0f
                var hi = 0f
                while (hi < FreeLegPose.KNEE_LIMIT && ankleClear(hi) > FreeLegPose.SITTING_ANKLE) { lo = hi; hi += 5f }
                if (hi > lo) repeat(24) {
                    val mid = 0.5f * (lo + hi)
                    if (ankleClear(mid) > FreeLegPose.SITTING_ANKLE) lo = mid else hi = mid
                }
                freeKnee = hi
            }
            if (feetDown) {
                // On her back, feet down: the knee bent so the ankle joint is FEET_DOWN_ANKLE above the ground. Above a hip
                // bend of FEET_DOWN_HIP the knee stays at its solution there (the foot then lifts off).
                val atHip = min(freeHip, FreeLegPose.FEET_DOWN_HIP)
                val kneeAt = if (atHip < freeHip) free.knee(side, free.hipAt(side, restHip, atHip), femurLen, atHip) else posedKnee
                fun ankleClear(k: Float) = clear(free.ankle(side, kneeAt, SHIN_LENGTH, atHip, k))
                // The first bend, from a straight knee, that brings the ankle down to it (further on the ankle passes
                // under the ground and, past it, comes back up).
                freeKnee = if (ankleClear(0f) <= FreeLegPose.FEET_DOWN_ANKLE) 0f else {
                    var lo = 0f
                    var hi = Float.NaN
                    var k = 0f
                    while (k < FreeLegPose.KNEE_LIMIT) {
                        val next = min(k + 5f, FreeLegPose.KNEE_LIMIT)
                        if (ankleClear(next) <= FreeLegPose.FEET_DOWN_ANKLE) { lo = k; hi = next; break }
                        k = next
                    }
                    if (hi.isNaN()) FreeLegPose.KNEE_LIMIT else {
                        repeat(24) {
                            val mid = 0.5f * (lo + hi)
                            if (ankleClear(mid) > FreeLegPose.FEET_DOWN_ANKLE) lo = mid else hi = mid
                        }
                        0.5f * (lo + hi)
                    }
                }
            }
            if (ankleRule && clear(free.ankle(side, posedKnee, SHIN_LENGTH, freeHip, freeKnee)) < FreeLegPose.ANKLE_CLEAR) {
                var lo = free.kneeOf(side)
                var hi = FreeLegPose.KNEE_LIMIT
                if (clear(free.ankle(side, posedKnee, SHIN_LENGTH, freeHip, hi)) < FreeLegPose.ANKLE_CLEAR) {
                    freeKnee = hi
                } else {
                    repeat(28) {
                        val mid = 0.5f * (lo + hi)
                        if (clear(free.ankle(side, posedKnee, SHIN_LENGTH, freeHip, mid)) >= FreeLegPose.ANKLE_CLEAR) hi = mid else lo = mid
                    }
                    freeKnee = hi
                }
            }
            posedAnkle = free.ankle(side, posedKnee, SHIN_LENGTH, freeHip, freeKnee)
        } else {
            val spread = rawSpread.coerceIn(ALL_FOURS_MIN_LEG_SPREAD, ALL_FOURS_MAX_LEG_SPREAD)
            val ks = kneeShift.coerceIn(-1.0f, 1.0f) * 0.25f
            val tr = tremor.coerceIn(-0.45f, 0.45f) * 0.45f

            val m = BlossomBodyBuilder.ALL_FOURS_TABLE_SLOPE
            val kneePadZ = 0.36f / (-BlossomBodyBuilder.ALL_FOURS_UP_Z) // ~0.370f along Z
            val anklePadZ = (if (toesTucked) 1.12f else 0.25f) / (-BlossomBodyBuilder.ALL_FOURS_UP_Z)

            // Solve exact knee point on the All-Fours table plane: |K - H| == femurLen
            // A wider base puts the thighs on an outward slope. Keep the narrow end
            // of the control and solve both bone chains against the table as before.
            // Scale travel about neutral, preserving the input range and all saved presets.
            // Narrow the neutral stance without moving either end of the control.
            // A wider neutral splays the thighs, so the rear outline keeps widening
            // below the buttocks.
            val travel = if (toesTucked) 1.50f else 1.20f
            val q = spread / (if (spread < 0f) ALL_FOURS_MIN_LEG_SPREAD else ALL_FOURS_MAX_LEG_SPREAD)
            val supportedWidth = 1.56f + travel * spread * (1.14f - 0.84f * spread) - 0.18f * (1f - q*q)
            val kneeAx = (supportedWidth + ks * 0.45f + tr * 0.22f).coerceIn(if (toesTucked) 0.65f else 0.74f, if (toesTucked) 2.27f else 2.13f)
            val kneeX = side * kneeAx
            // In the kneeling pose the hip rotates up with the pelvis. Place the
            // knee below the thigh and solve the hip height at fixed femur length.
            val up = Vec3(0f, BlossomBodyBuilder.ALL_FOURS_UP_Y, BlossomBodyBuilder.ALL_FOURS_UP_Z)
            val qa = 1f + m*m
            val kneeZAtOrigin = BlossomBodyBuilder.allFoursTableSurfaceZ(0f) - kneePadZ
            // Depth along the table is independent of the knee spread.
            val kneeDepth = 0.68f
            val kneeY = -kneeDepth * BlossomBodyBuilder.ALL_FOURS_FWD_Y - kneeZAtOrigin * m / qa
            val kneeZ = BlossomBodyBuilder.allFoursTableSurfaceZ(kneeY) - kneePadZ
            posedKnee = Vec3(kneeX, kneeY, kneeZ)
            val offset = restHip - posedKnee
            val height = offset.dot(up)
            val rise = sqrt((femurLen*femurLen - offset.dot(offset) + height*height).coerceAtLeast(0f))
            hip = restHip + up * (rise - height)

            // Solve exact ankle point behind the knee on the All-Fours table plane: |A - K| == SHIN_LENGTH
            val ankleAx = (1.02f + spread * (if (toesTucked) 0.82f else 0.576f) + ks * 0.22f).coerceIn(0.58f, 1.62f)
            val ankleX = side * ankleAx
            val dxK = ankleX - posedKnee.x
            val zAnkleAtKneeY = BlossomBodyBuilder.allFoursTableSurfaceZ(posedKnee.y) - anklePadZ
            val dzK0 = zAnkleAtKneeY - posedKnee.z
            val qbA = 2f * m * dzK0
            val qcA = dxK * dxK + dzK0 * dzK0 - SHIN_LENGTH * SHIN_LENGTH
            val discA = (qbA * qbA - 4f * qa * qcA).coerceAtLeast(0f)
            val tAnkle = (-qbA - sqrt(discA)) / (2f * qa)
            val ankleY = posedKnee.y + tAnkle
            val ankleZ = BlossomBodyBuilder.allFoursTableSurfaceZ(ankleY) - anklePadZ
            val rawAnkle = Vec3(ankleX, ankleY, ankleZ)
            posedAnkle = posedKnee + (rawAnkle - posedKnee).normalized() * SHIN_LENGTH
        }

        val poseFemur = parallelTransportFrame(hip, restFemur, posedKnee - hip)
        val poseBendPlane = computeBendPlaneUp(hip, posedKnee, posedAnkle)
        val shinTransported = parallelTransportFrame(posedKnee, restShin, posedAnkle - posedKnee)
        val shinUpHint = (shinTransported.axisZ * 0.55f + poseBendPlane * 0.45f).normalized()
        val poseShin = buildBoneFrame(posedKnee, posedAnkle - posedKnee, shinUpHint)

        // Plantar-flexed foot frame: toes point backward along the table (-ALL_FOURS_FWD) following shin yaw,
        // dorsum/instep faces the table (-ALL_FOURS_UP), and sole faces upward toward ceiling/camera.
        val shinDir = (posedAnkle - posedKnee).normalized()
        val tableUp = Vec3(0f, BlossomBodyBuilder.ALL_FOURS_UP_Y, BlossomBodyBuilder.ALL_FOURS_UP_Z)
        val tableDown = Vec3(0f, -BlossomBodyBuilder.ALL_FOURS_UP_Y, -BlossomBodyBuilder.ALL_FOURS_UP_Z)
        val footY = (shinDir + tableUp * 0.10f).normalized()
        // A free pose ignores "toes tucked".
        val tucked = toesTucked && free == null
        var freeFoot = 0f
        val poseFoot = if (free != null) {
            // Free pose: the relaxed foot carried by the shin, turned down (toward the sole) only as far as its toes
            // need to clear the table, at most to 6 degrees past the shin's line.
            val y0 = BlossomArmIkRig.rotWorldAxis(restShin, poseShin, restFoot.axisY.x, restFoot.axisY.y, restFoot.axisY.z)
            val z0 = BlossomArmIkRig.rotWorldAxis(restShin, poseShin, restFoot.axisZ.x, restFoot.axisZ.y, restFoot.axisZ.z)
            fun freeFootY(p: Float) = y0 * cos(p) - z0 * sin(p)
            fun freeFootZ(p: Float) = z0 * cos(p) + y0 * sin(p)
            fun toeClear(p: Float): Float {
                val toe = posedAnkle + freeFootY(p) * 1.55f + freeFootZ(p) * 0.05f
                return free.back?.below(toe.x, toe.y, toe.z)
                    ?: if (free.ground.isAllFours) (BlossomBodyBuilder.allFoursTableSurfaceZ(toe.y) - toe.z)
                    else free.ground.clear(toe.x, toe.y, toe.z)
            }
            val pMax = acos(y0.normalized().dot(shinDir).coerceIn(-1f, 1f)) + 6f * (PI.toFloat() / 180f)
            var p = 0f
            val balanced = if (free.carries(side)) free.balance?.foot(side) else null
            val rd = PI.toFloat() / 180f
            if (balanced != null && !balanced.isNaN()) {
                // A carrying leg's foot: as its balance lays it (sole flat standing, top of the foot down kneeling).
                p = balanced * rd
            } else if (free.feetOnGround) {
                // On her back, feet down: the sole flat on the ground (as standing), easing back to relaxed as the foot
                // lifts off it above FEET_DOWN_HIP.
                val g = FloatArray(3)
                val back = free.back
                if (back != null) back.groundUpInPelvis(g) else { g[0] = free.ground.upX; g[1] = free.ground.upY; g[2] = free.ground.upZ }
                val upV = Vec3(g[0], g[1], g[2])
                val flat = atan2(y0.dot(upV), z0.dot(upV)).coerceIn(FreeBalance.FOOT_MIN * rd, FreeBalance.FOOT_MAX * rd)
                val c = back?.clear(posedAnkle.x, posedAnkle.y, posedAnkle.z) ?: free.ground.clear(posedAnkle.x, posedAnkle.y, posedAnkle.z)
                val t = ((c - FreeLegPose.FEET_DOWN_ANKLE) / 0.4f).coerceIn(0f, 1f)
                p = flat * (1f - t * t * (3f - 2f * t))
            } else if (free.position == FreePosition.SITTING) {
                // Sitting: the foot relaxed with the leg straight out, its sole flat on the floor once the knee is up.
                val g = FloatArray(3)
                val back = free.back
                if (back != null) back.groundUpInPelvis(g) else { g[0] = free.ground.upX; g[1] = free.ground.upY; g[2] = free.ground.upZ }
                val upV = Vec3(g[0], g[1], g[2])
                val flat = atan2(y0.dot(upV), z0.dot(upV)).coerceIn(FreeBalance.FOOT_MIN * rd, FreeBalance.FOOT_MAX * rd)
                val t = ((freeHip - FreePosition.SITTING.hipMin) / FreeLegPose.SITTING_SOLE_FLAT).coerceIn(0f, 1f)
                p = flat * (t * t * (3f - 2f * t))
            } else if (toeClear(0f) < FreeLegPose.TOE_CLEAR) {
                if (toeClear(pMax) < FreeLegPose.TOE_CLEAR) {
                    p = pMax
                } else {
                    var lo = 0f
                    var hi = pMax
                    repeat(28) {
                        val mid = 0.5f * (lo + hi)
                        if (toeClear(mid) >= FreeLegPose.TOE_CLEAR) hi = mid else lo = mid
                    }
                    p = hi
                }
            }
            freeFoot = p * (180f / PI.toFloat())
            buildBoneFrame(posedAnkle, freeFootY(p), freeFootZ(p))
        } else if (tucked) {
            // Metatarsals point down, the dorsum faces the knee.
            buildBoneFrame(posedAnkle, tableDown, shinDir * -1f)
        } else buildBoneFrame(posedAnkle, footY, tableDown)

        return SideLegIkSolution(
            side = side,
            hip = hip,
            knee = posedKnee,
            ankle = posedAnkle,
            heelContact = posedKnee,
            restFemur = restFemur,
            poseFemur = poseFemur,
            restShin = restShin,
            poseShin = poseShin,
            restFoot = restFoot,
            poseFoot = poseFoot,
            femurLength = (posedKnee - hip).len(),
            shinLength = (posedAnkle - posedKnee).len(),
            isRestPose = false,
            contactCompress = FloatArray(CONTACT_STATION_U.size),
            contactDirToOther = Vec3(-side, 0f, 0f),
            isAllFours = true,
            toesTucked = tucked,
            recenter = free?.lift(side) ?: 1f,
            freeAngles = if (free != null) floatArrayOf(freeHip, freeKnee, freeFoot) else null,
            free = free
        )
    }

    /**
     * Solves BOTH legs simultaneously using exact 2-bone analytical IK, grounded cushion-space
     * heel anchors, and opposite-leg tapered contact proxies with localized soft-tissue yield.
     */
    /** A free pose's legs as the leg rig solves them for [s] (its free arms stop at her thighs). */
    internal fun freePoseLegs(s: VulvaDeformationState): LegPairIkSolution = solveLegPairIk(
        leftSpread = s.leftLegSpread, rightSpread = s.rightLegSpread,
        leftKneeShift = s.leftKneeShift, rightKneeShift = s.rightKneeShift,
        leftTremor = s.leftLegTremor, rightTremor = s.rightLegTremor,
        useUpperThighPivot = s.betaRealismUpperThighPivot, useFullFrontThigh = s.betaRealismFullFrontThigh,
        allFoursMode = s.allFoursMode, toesTucked = s.toesTucked, freePose = FreeLegPose.of(s)
    )

    /** Her legs as they are in [s], whatever position she is in. */
    internal fun legsOf(s: VulvaDeformationState): LegPairIkSolution = solveLegPairIk(
        leftSpread = s.leftLegSpread, rightSpread = s.rightLegSpread,
        leftKneeShift = s.leftKneeShift, rightKneeShift = s.rightKneeShift,
        leftTremor = s.leftLegTremor, rightTremor = s.rightLegTremor,
        leftFootPlanted = s.leftFootPlanted, rightFootPlanted = s.rightFootPlanted,
        useUpperThighPivot = s.betaRealismUpperThighPivot, useFullFrontThigh = s.betaRealismFullFrontThigh,
        leftExtend = s.leftLegExtend, rightExtend = s.rightLegExtend,
        toesTucked = s.toesTucked, allFoursMode = s.allFoursMode,
        frog = if (s.allFoursMode) 0f else s.frogLegs, freePose = FreeLegPose.of(s),
        leftRaise = LegRaise.of(s, -1f), rightRaise = LegRaise.of(s, 1f))

    /** [sol] turned up off the bed about its hip by [deg] ([LegRaise]), all of it alike. */
    private fun raised(sol: SideLegIkSolution, deg: Float): SideLegIkSolution {
        if (deg <= LegRaise.NONE) return sol
        val a = deg * (PI.toFloat() / 180f)
        val c = cos(a)
        val s = sin(a)
        fun way(v: Vec3) = Vec3(v.x, v.y * c + v.z * s, v.z * c - v.y * s)
        fun at(p: Vec3) = sol.hip + way(p - sol.hip)
        fun frame(f: OrthoFrame) = OrthoFrame(at(f.origin), way(f.axisX), way(f.axisY), way(f.axisZ))
        return sol.copy(knee = at(sol.knee), ankle = at(sol.ankle), heelContact = at(sol.heelContact),
            poseFemur = frame(sol.poseFemur), poseShin = frame(sol.poseShin), poseFoot = frame(sol.poseFoot),
            isRestPose = false, raise = deg, lying = sol)
    }

    fun solveLegPairIk(
        leftSpread: Float,
        rightSpread: Float,
        leftKneeShift: Float,
        rightKneeShift: Float,
        leftTremor: Float = 0f,
        rightTremor: Float = 0f,
        leftFootPlanted: Boolean = false,
        rightFootPlanted: Boolean = false,
        heelTracker: PlantedHeelTracker? = null,
        useUpperThighPivot: Boolean = false,
        useFullFrontThigh: Boolean = false,
        leftExtend: Float = 0f,
        rightExtend: Float = 0f,
        allFoursMode: Boolean = false,
        toesTucked: Boolean = false,
        frog: Float = 0f,
        freePose: FreeLegPose? = null,
        leftRaise: Float = 0f,
        rightRaise: Float = 0f
    ): LegPairIkSolution {
        if (allFoursMode) {
            // The short legacy supine pivot reaches the table only at neutral.
            // Use the upper pivot for kneeling when the full thigh is disabled.
            val effectiveUpper = !useFullFrontThigh
            val stationU = when {
                useFullFrontThigh -> CONTACT_STATION_U_FULL_FRONT
                effectiveUpper -> CONTACT_STATION_U_UPPER
                else -> CONTACT_STATION_U
            }
            val stationR = if (useFullFrontThigh) CONTACT_STATION_RADIUS_FULL_FRONT else CONTACT_STATION_RADIUS
            // A free pose ([FreeLegPose]) runs this path with both spreads 0 and its own hip, knee and ankle.
            val lSpread = if (freePose != null) 0f else leftSpread
            val rSpread = if (freePose != null) 0f else rightSpread
            val lSol = solveAllFoursLegSide(-1f, lSpread, leftKneeShift, leftTremor, effectiveUpper, useFullFrontThigh, toesTucked, freePose)
            val rSol = solveAllFoursLegSide(+1f, rSpread, rightKneeShift, rightTremor, effectiveUpper, useFullFrontThigh, toesTucked, freePose)
            val minSep = measureMinSurfaceSeparation(lSol, rSol, stationU, stationR)
            return LegPairIkSolution(lSol, rSol, minSep, 0f, isAllFours = true)
        }
        val leftExt = leftExtend.coerceIn(0f, 1f)
        val rightExt = rightExtend.coerceIn(0f, 1f)
        val effectiveUpper = useUpperThighPivot && !useFullFrontThigh
        val stationU = when {
            useFullFrontThigh -> CONTACT_STATION_U_FULL_FRONT
            effectiveUpper -> CONTACT_STATION_U_UPPER
            else -> CONTACT_STATION_U
        }
        val stationR = if (useFullFrontThigh) CONTACT_STATION_RADIUS_FULL_FRONT else CONTACT_STATION_RADIUS
        val maxSoftCompress = if (useFullFrontThigh) MAX_SOFT_COMPRESS_FULL_FRONT else MAX_SOFT_COMPRESS_PER_LEG
        val frogAmt = frog.coerceIn(0f, 1f)
        val leftAnkle = resolveAnkleWithPlantTracker(-1f, leftSpread, leftFootPlanted, heelTracker, effectiveUpper, useFullFrontThigh, leftExt, frogAmt)
        val rightAnkle = resolveAnkleWithPlantTracker(+1f, rightSpread, rightFootPlanted, heelTracker, effectiveUpper, useFullFrontThigh, rightExt, frogAmt)
        if (heelTracker != null) heelTracker.initialized = true

        val leftIsRest = abs(leftSpread) < 1e-4f && abs(leftKneeShift) < 1e-4f && abs(leftTremor) < 1e-4f &&
            leftExt < 1e-4f &&
            abs(leftAnkle.x + ANKLE_AX) < 1e-4f && abs(leftAnkle.y - ANKLE_Y) < 1e-4f
        val rightIsRest = abs(rightSpread) < 1e-4f && abs(rightKneeShift) < 1e-4f && abs(rightTremor) < 1e-4f &&
            rightExt < 1e-4f &&
            abs(rightAnkle.x - ANKLE_AX) < 1e-4f && abs(rightAnkle.y - ANKLE_Y) < 1e-4f

        if (leftIsRest && rightIsRest) {
            val lSol = raised(solveTwoBoneSide(-1f, leftAnkle, Vec3(-KNEE_AX, KNEE_Y, KNEE_Z), isRestPose = true, useUpperThighPivot = effectiveUpper, useFullFrontThigh = useFullFrontThigh, extend = 0f), leftRaise)
            val rSol = raised(solveTwoBoneSide(+1f, rightAnkle, Vec3(KNEE_AX, KNEE_Y, KNEE_Z), isRestPose = true, useUpperThighPivot = effectiveUpper, useFullFrontThigh = useFullFrontThigh, extend = 0f), rightRaise)
            val minSep = measureMinSurfaceSeparation(lSol, rSol, stationU, stationR)
            return LegPairIkSolution(lSol, rSol, minSep, 0f)
        }

        // Attenuate knee-shift pulses gently as a leg straightens so extended legs stay naturally straight
        val effLeftKs = leftKneeShift * (1f - 0.72f * smoothStep(0.10f, 0.75f, leftExt))
        val effRightKs = rightKneeShift * (1f - 0.72f * smoothStep(0.10f, 0.75f, rightExt))
        var leftTarget = computeDesiredKneeTarget(-1f, leftSpread, effLeftKs, leftTremor, effectiveUpper, useFullFrontThigh, frogAmt)
        var rightTarget = computeDesiredKneeTarget(+1f, rightSpread, effRightKs, rightTremor, effectiveUpper, useFullFrontThigh, frogAmt)

        // Last-resort midline safeguard: prevents a single hyper-adducted leg from crossing way past
        // the opposite hip when the other leg is wide open, without flattening at x = 0!
        if (leftTarget.x > 0.16f) leftTarget = Vec3(0.16f, leftTarget.y, leftTarget.z)
        if (rightTarget.x < -0.16f) rightTarget = Vec3(-0.16f, rightTarget.y, rightTarget.z)

        // Weight how much each leg yields when two opposing thighs collide (asymmetric leading leg
        // carries proportionally more of the collision stop while the stationary/trailing leg stays calmer)
        val leftInwardEffort = (max(0f, -leftSpread) * 0.55f + max(0f, -effLeftKs) * 0.85f + 0.25f)
        val rightInwardEffort = (max(0f, -rightSpread) * 0.55f + max(0f, -effRightKs) * 0.85f + 0.25f)
        val effortSum = (leftInwardEffort + rightInwardEffort).coerceAtLeast(0.01f)
        val leftPushShare = (leftInwardEffort / effortSum).coerceIn(0.28f, 0.72f)
        val rightPushShare = 1f - leftPushShare

        val keepSideRest = effectiveUpper || useFullFrontThigh
        var lSol = solveTwoBoneSide(-1f, leftAnkle, leftTarget, isRestPose = keepSideRest && leftIsRest, useUpperThighPivot = effectiveUpper, useFullFrontThigh = useFullFrontThigh, extend = leftExt, frog = frogAmt)
        var rSol = solveTwoBoneSide(+1f, rightAnkle, rightTarget, isRestPose = keepSideRest && rightIsRest, useUpperThighPivot = effectiveUpper, useFullFrontThigh = useFullFrontThigh, extend = rightExt, frog = frogAmt)

        // Two lightweight relaxation passes against the actual opposing posed femur proxies
        repeat(2) {
            var worstWeightedPush = 0f
            var pushDirX = 1f
            var pushDirY = 0f
            var pushDirZ = 0f

            for (s in stationU.indices) {
                val u = stationU[s]
                val rSum = stationR[s] * 2f
                val pL = lSol.hip + (lSol.knee - lSol.hip) * u
                val pR = rSol.hip + (rSol.knee - rSol.hip) * u
                val diff = pR - pL
                val dist = diff.len().coerceAtLeast(1e-5f)
                val clearance = dist - rSum

                // Smooth deceleration in the approach band + soft-tissue budget before hard resistance
                if (clearance < APPROACH_SLOW_MARGIN) {
                    val rawPen = (rSum - dist).coerceAtLeast(0f)
                    val approachSlow = if (clearance > 0f) {
                        val t = 1f - clearance / APPROACH_SLOW_MARGIN
                        0.028f * t * t
                    } else {
                        0.028f
                    }
                    // Allow up to maxSoftCompress per side of soft-tissue yield;
                    // resist all deeper bone interpenetration!
                    val allowedSoftTotal = (2f * maxSoftCompress) * tanh(rawPen / 0.28f)
                    val rigidNeed = max(0f, rawPen - allowedSoftTotal) + approachSlow
                    // Scale station push to knee lever arm (`1 / max(u, 0.45)`) capped conservatively
                    val kneeEquivPush = rigidNeed / max(u, 0.48f)
                    if (kneeEquivPush > worstWeightedPush) {
                        worstWeightedPush = kneeEquivPush
                        val invD = 1f / dist
                        // Ensure push direction points cleanly from Left toward Right even on deep overlap
                        if (diff.x > 0.02f) {
                            pushDirX = diff.x * invD
                            pushDirY = diff.y * invD
                            pushDirZ = diff.z * invD
                        } else {
                            pushDirX = 1f; pushDirY = 0f; pushDirZ = 0f
                        }
                    }
                }
            }

            if (worstWeightedPush > 1e-4f) {
                val step = worstWeightedPush * 0.92f
                val pushVec = Vec3(pushDirX * step, pushDirY * step * 0.35f, pushDirZ * step * 0.25f)
                leftTarget = leftTarget - pushVec * leftPushShare
                rightTarget = rightTarget + pushVec * rightPushShare
                lSol = solveTwoBoneSide(-1f, leftAnkle, leftTarget, isRestPose = false, useUpperThighPivot = effectiveUpper, useFullFrontThigh = useFullFrontThigh, extend = leftExt, frog = frogAmt)
                rSol = solveTwoBoneSide(+1f, rightAnkle, rightTarget, isRestPose = false, useUpperThighPivot = effectiveUpper, useFullFrontThigh = useFullFrontThigh, extend = rightExt, frog = frogAmt)
            }
        }

        // Up off the bed as they lie: as far to the side as before, so the thighs come no nearer to each other.
        lSol = raised(lSol, leftRaise)
        rSol = raised(rSol, rightRaise)

        // Compute final per-station soft-tissue compression depths & minimum surface separation
        val leftComp = FloatArray(stationU.size)
        val rightComp = FloatArray(stationU.size)
        var minSep = Float.POSITIVE_INFINITY
        var maxComp = 0f
        var avgDirX = 0f; var avgDirY = 0f; var avgDirZ = 0f; var dirWeightSum = 0f

        for (s in stationU.indices) {
            val u = stationU[s]
            val rSum = stationR[s] * 2f
            val pL = lSol.hip + (lSol.knee - lSol.hip) * u
            val pR = rSol.hip + (rSol.knee - rSol.hip) * u
            val diff = pR - pL
            val dist = diff.len().coerceAtLeast(1e-5f)
            val sep = dist - rSum
            if (sep < minSep) minSep = sep

            if (sep < 0.04f) {
                val overlap = (0.04f - sep).coerceAtLeast(0f)
                val compPerLeg = (maxSoftCompress * tanh(overlap / 0.16f)).coerceIn(0f, maxSoftCompress)
                leftComp[s] = compPerLeg
                rightComp[s] = compPerLeg
                if (compPerLeg > maxComp) maxComp = compPerLeg
                val w = compPerLeg + 0.01f
                if (diff.x > 0.02f) {
                    avgDirX += (diff.x / dist) * w
                    avgDirY += (diff.y / dist) * w
                    avgDirZ += (diff.z / dist) * w
                } else {
                    avgDirX += w
                }
                dirWeightSum += w
            }
        }

        val dirLToR = if (dirWeightSum > 1e-5f) {
            Vec3(avgDirX / dirWeightSum, avgDirY / dirWeightSum, avgDirZ / dirWeightSum).normalized()
        } else {
            Vec3(1f, 0f, 0f)
        }
        val finalL = lSol.copy(contactCompress = leftComp, contactDirToOther = dirLToR)
        val finalR = rSol.copy(contactCompress = rightComp, contactDirToOther = dirLToR * -1f)

        // Effective post-compression minimum surface separation (clamped >= 0 once soft tissue yields cleanly)
        val effectiveMinSep = minSep + 2f * maxComp
        return LegPairIkSolution(
            left = finalL,
            right = finalR,
            minSurfaceSeparation = effectiveMinSep,
            maxContactCompression = maxComp
        )
    }

    private fun measureMinSurfaceSeparation(
        lSol: SideLegIkSolution,
        rSol: SideLegIkSolution,
        stationU: FloatArray = CONTACT_STATION_U,
        stationR: FloatArray = CONTACT_STATION_RADIUS
    ): Float {
        var minSep = Float.POSITIVE_INFINITY
        for (s in stationU.indices) {
            val u = stationU[s]
            val rSum = stationR[s] * 2f
            val pL = lSol.hip + (lSol.knee - lSol.hip) * u
            val pR = rSol.hip + (rSol.knee - rSol.hip) * u
            val sep = (pR - pL).len() - rSum
            if (sep < minSep) minSep = sep
        }
        return minSep
    }

    private fun sampleStationCompression(
        comp: FloatArray,
        u: Float,
        stationU: FloatArray = CONTACT_STATION_U
    ): Float {
        if (u < 0.16f || u > 1.12f) return 0f
        var acc = 0f
        var wSum = 0f
        for (s in stationU.indices) {
            val d = (u - stationU[s]) / 0.17f
            val w = exp(-d * d)
            acc += comp[s] * w
            wSum += w
        }
        return if (wSum > 1e-4f) acc / wSum else 0f
    }

    /**
     * Applies the solved length-preserving 2-bone IK leg pose (femur + shin + cushion-grounded foot
     * + localized inner-thigh soft-tissue compression) to Blossom's unified body mesh, toes mesh,
     * and toenails mesh.
     */
    // Deformation stage isolation flags (v51.0): all enabled by default in production;
    // unit tests may pass a subset mask to isolate individual deformation stages.
    internal const val STAGE_CONTACT = 1
    internal const val STAGE_MIDLINE = 2
    internal const val STAGE_ENVELOPE = 4
    internal const val STAGE_MATTRESS = 8
    internal const val STAGE_GEOM_NORMALS = 16
    internal const val STAGE_ALL = STAGE_CONTACT or STAGE_MIDLINE or STAGE_ENVELOPE or STAGE_MATTRESS or STAGE_GEOM_NORMALS

    // v58.0–v64.0 Diagnostic visualization modes for thigh-pelvis, gluteal-femoral & joint inspection
    const val DIAG_MODE_EFFECTIVE_W = 0
    const val DIAG_MODE_RAW_SDF = 1
    const val DIAG_MODE_PELVIC_CORE_MASK = 2
    const val DIAG_MODE_DISPLACEMENT = 3
    const val DIAG_MODE_MESH_PARTS = 4
    const val DIAG_MODE_EDGE_STRAIN = 5
    const val DIAG_MODE_TRI_VALIDITY = 6
    const val DIAG_MODE_GLUTE_OWNERSHIP = 7
    const val DIAG_MODE_BOUNDARY_EDGES = 8
    const val DIAG_MODE_AREA_STRAIN = 9
    const val DIAG_MODE_NORMAL_DEVIATION = 10
    const val DIAG_MODE_LANDMARKS_JOINTS = 11

    // v60.0 Deformation stage isolation selector (active only when diagnostic overlay is enabled)
    const val DEFORM_STAGE_FINAL = 0
    const val DEFORM_STAGE_REST_SDF = 1
    const val DEFORM_STAGE_SKELETAL_RAW = 2
    const val DEFORM_STAGE_CORE_PROTECTED = 3
    const val DEFORM_STAGE_POSE_CORRECTED = 4
    const val DEFORM_STAGE_CONSTRAINTS = 5

    // Lazy diagnostic-only mesh topology & full-pelvis field cache (zero allocation when diagnostics are OFF)
    private class DiagMeshTopologyCache(
        val bodyVertCount: Int,
        val bodyEdgeA: IntArray,
        val bodyEdgeB: IntArray,
        val bodyEdgeRestLen: FloatArray,
        val bodyBoundaryVert: BooleanArray,
        val bodyTriRestArea: FloatArray,
        val bodyFullRawSdf: FloatArray,
        val bodyFullCoreV58: FloatArray,
        val bodyFullCoreV60: FloatArray,
        val bodyFullCoreV61: FloatArray,
        val bodyFullCoreV62: FloatArray,
        val bodyFullCoreV63: FloatArray,
        val bodyFullCoreV64: FloatArray,
        val bodyFullGluteBridge: FloatArray,
        val patchVertCount: Int,
        val patchEdgeA: IntArray,
        val patchEdgeB: IntArray,
        val patchEdgeRestLen: FloatArray,
        val patchBoundaryVert: BooleanArray,
        val patchTriRestArea: FloatArray
    )

    private val diagTopologyCacheMap = java.util.WeakHashMap<BlossomSdfBodyBuilder.LegSkinCache, DiagMeshTopologyCache>()

    internal fun invalidateDiagTopologyCache(legCache: BlossomSdfBodyBuilder.LegSkinCache) {
        diagTopologyCacheMap.remove(legCache)
    }

    internal fun buildWireframeAndBoundaryLineIndices(mesh: DynamicGlMesh): Pair<ShortArray, ShortArray> {
        val idx = mesh.indexBuffer
        val triCount = mesh.indexCount / 3
        val edgeCounts = HashMap<Long, Int>(triCount * 3)
        fun addEdge(aRaw: Int, bRaw: Int) {
            val a = min(aRaw, bRaw)
            val b = max(aRaw, bRaw)
            if (a == b) return
            val key = (a.toLong() shl 32) or (b.toLong() and 0xFFFFFFFFL)
            edgeCounts[key] = (edgeCounts[key] ?: 0) + 1
        }
        for (t in 0 until triCount) {
            val i0 = idx.get(t * 3).toInt() and 0xFFFF
            val i1 = idx.get(t * 3 + 1).toInt() and 0xFFFF
            val i2 = idx.get(t * 3 + 2).toInt() and 0xFFFF
            addEdge(i0, i1)
            addEdge(i1, i2)
            addEdge(i2, i0)
        }
        val wire = ShortArray(edgeCounts.size * 2)
        var boundaryEdgeCount = 0
        for (c in edgeCounts.values) {
            if (c == 1) boundaryEdgeCount++
        }
        val boundary = ShortArray(boundaryEdgeCount * 2)
        var wi = 0
        var bi = 0
        for ((key, count) in edgeCounts) {
            val a = (key ushr 32).toInt().toShort()
            val b = (key and 0xFFFFFFFFL).toInt().toShort()
            wire[wi++] = a
            wire[wi++] = b
            if (count == 1) {
                boundary[bi++] = a
                boundary[bi++] = b
            }
        }
        return wire to boundary
    }

    private fun getOrBuildDiagTopologyCache(
        bodyMesh: DynamicGlMesh,
        legCache: BlossomSdfBodyBuilder.LegSkinCache,
        vulvaPatchMesh: DynamicGlMesh,
        patchCache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache
    ): DiagMeshTopologyCache {
        val existing = diagTopologyCacheMap[legCache]
        if (existing != null && existing.bodyVertCount == bodyMesh.vertexCount && existing.patchVertCount == vulvaPatchMesh.vertexCount) {
            return existing
        }
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bCount = bodyMesh.vertexCount
        val bData = bodyMesh.vertexData
        val bRestX = FloatArray(bCount) { bData[it * stride] }
        val bRestY = FloatArray(bCount) { bData[it * stride + 1] }
        val bRestZ = FloatArray(bCount) { bData[it * stride + 2] }
        val bIdx = legCache.bodyVertIndices
        val bBase = legCache.bodyBasePosNorm
        for (k in bIdx.indices) {
            val v = bIdx[k]
            bRestX[v] = bBase[k * 6]
            bRestY[v] = bBase[k * 6 + 1]
            bRestZ[v] = bBase[k * 6 + 2]
        }

        val fullRaw = FloatArray(bCount)
        val fullCore58 = FloatArray(bCount) { 1f }
        val fullCore60 = FloatArray(bCount) { 1f }
        val fullCore61 = FloatArray(bCount) { 1f }
        val fullCore62 = FloatArray(bCount) { 1f }
        val fullCore63 = FloatArray(bCount) { 1f }
        val fullCore64 = FloatArray(bCount) { 1f }
        val fullBridge = FloatArray(bCount)
        for (v in 0 until bCount) {
            val x = bRestX[v]; val y = bRestY[v]; val z = bRestZ[v]
            if (y <= 1.56f) {
                fullRaw[v] = BlossomSdfBodyBuilder.evaluateRawSdfThighOwnership(x, y, z)
                fullCore58[v] = BlossomSdfBodyBuilder.evaluateAnatomicalPelvicCoreProtection(x, y, z)
                fullCore60[v] = BlossomSdfBodyBuilder.evaluateGlutealContinuityCoreProtection(x, y, z)
                fullCore61[v] = BlossomSdfBodyBuilder.evaluateInferomedialGlutealCoreProtection(x, y, z)
                fullCore62[v] = BlossomSdfBodyBuilder.evaluatePelvicSeamContinuityCoreProtection(x, y, z)
                fullCore63[v] = BlossomSdfBodyBuilder.evaluateInferiorGlutealReconcileCoreProtection(x, y, z)
                fullCore64[v] = BlossomSdfBodyBuilder.evaluateV64RefinedCoreProtection(x, y, z)
                fullBridge[v] = BlossomSdfBodyBuilder.evaluateGlutealFemoralBridgeOwnership(x, y, z)
            }
        }
        if (legCache.bodyV64RefinedCoreProtW.size == bIdx.size) {
            for (k in bIdx.indices) fullCore64[bIdx[k]] = legCache.bodyV64RefinedCoreProtW[k]
        }

        fun extractEdges(mesh: DynamicGlMesh, restX: FloatArray, restY: FloatArray, restZ: FloatArray): Triple<IntArray, IntArray, Pair<FloatArray, BooleanArray>> {
            val idx = mesh.indexBuffer
            val triCount = mesh.indexCount / 3
            val edgeCounts = HashMap<Long, Int>(triCount * 3)
            fun add(aRaw: Int, bRaw: Int) {
                val a = min(aRaw, bRaw)
                val b = max(aRaw, bRaw)
                if (a == b) return
                val key = (a.toLong() shl 32) or (b.toLong() and 0xFFFFFFFFL)
                edgeCounts[key] = (edgeCounts[key] ?: 0) + 1
            }
            for (t in 0 until triCount) {
                val i0 = idx.get(t * 3).toInt() and 0xFFFF
                val i1 = idx.get(t * 3 + 1).toInt() and 0xFFFF
                val i2 = idx.get(t * 3 + 2).toInt() and 0xFFFF
                add(i0, i1); add(i1, i2); add(i2, i0)
            }
            val nEdges = edgeCounts.size
            val ea = IntArray(nEdges)
            val eb = IntArray(nEdges)
            val elen = FloatArray(nEdges)
            val bVert = BooleanArray(mesh.vertexCount)
            var ei = 0
            for ((key, cnt) in edgeCounts) {
                val a = (key ushr 32).toInt()
                val b = (key and 0xFFFFFFFFL).toInt()
                ea[ei] = a; eb[ei] = b
                val dx = restX[b] - restX[a]
                val dy = restY[b] - restY[a]
                val dz = restZ[b] - restZ[a]
                elen[ei] = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
                if (cnt == 1) {
                    if (a < bVert.size) bVert[a] = true
                    if (b < bVert.size) bVert[b] = true
                }
                ei++
            }
            return Triple(ea, eb, elen to bVert)
        }

        fun extractTriRestAreas(mesh: DynamicGlMesh, restX: FloatArray, restY: FloatArray, restZ: FloatArray): FloatArray {
            val idx = mesh.indexBuffer
            val triCount = mesh.indexCount / 3
            val areas = FloatArray(triCount)
            for (t in 0 until triCount) {
                val a = idx.get(t * 3).toInt() and 0xFFFF
                val b = idx.get(t * 3 + 1).toInt() and 0xFFFF
                val c = idx.get(t * 3 + 2).toInt() and 0xFFFF
                val e1x = restX[b] - restX[a]; val e1y = restY[b] - restY[a]; val e1z = restZ[b] - restZ[a]
                val e2x = restX[c] - restX[a]; val e2y = restY[c] - restY[a]; val e2z = restZ[c] - restZ[a]
                val cx = e1y * e2z - e1z * e2y; val cy = e1z * e2x - e1x * e2z; val cz = e1x * e2y - e1y * e2x
                areas[t] = (0.5f * sqrt(cx * cx + cy * cy + cz * cz)).coerceAtLeast(1e-7f)
            }
            return areas
        }

        val (bEa, bEb, bLenBound) = extractEdges(bodyMesh, bRestX, bRestY, bRestZ)
        val bTriArea = extractTriRestAreas(bodyMesh, bRestX, bRestY, bRestZ)

        val pCount = vulvaPatchMesh.vertexCount
        val pData = vulvaPatchMesh.vertexData
        val snap = patchCache.posedRestPosNorm
        val hasSnap = patchCache.hasPosedRestSnapshot && snap.size >= pCount * 6
        val pRestX = FloatArray(pCount) { if (hasSnap) snap[it * 6] else pData[it * stride] }
        val pRestY = FloatArray(pCount) { if (hasSnap) snap[it * 6 + 1] else pData[it * stride + 1] }
        val pRestZ = FloatArray(pCount) { if (hasSnap) snap[it * 6 + 2] else pData[it * stride + 2] }
        val (pEa, pEb, pLenBound) = extractEdges(vulvaPatchMesh, pRestX, pRestY, pRestZ)
        val pTriArea = extractTriRestAreas(vulvaPatchMesh, pRestX, pRestY, pRestZ)

        val built = DiagMeshTopologyCache(
            bodyVertCount = bCount,
            bodyEdgeA = bEa,
            bodyEdgeB = bEb,
            bodyEdgeRestLen = bLenBound.first,
            bodyBoundaryVert = bLenBound.second,
            bodyTriRestArea = bTriArea,
            bodyFullRawSdf = fullRaw,
            bodyFullCoreV58 = fullCore58,
            bodyFullCoreV60 = fullCore60,
            bodyFullCoreV61 = fullCore61,
            bodyFullCoreV62 = fullCore62,
            bodyFullCoreV63 = fullCore63,
            bodyFullCoreV64 = fullCore64,
            bodyFullGluteBridge = fullBridge,
            patchVertCount = pCount,
            patchEdgeA = pEa,
            patchEdgeB = pEb,
            patchEdgeRestLen = pLenBound.first,
            patchBoundaryVert = pLenBound.second,
            patchTriRestArea = pTriArea
        )
        diagTopologyCacheMap[legCache] = built
        return built
    }

    /**
     * v53.0–v56.0 Precomputed per-side orthonormal femur context for localized proximal medial thigh
     * volume restoration, superior root reach (with flexion/adduction coupling and femur-aligned
     * rotation), and proximal femoral skinning influence.
     * Shared identically by both `blossomBodyMesh` and `blossomVulvaPatchMesh`.
     */
    internal class ProximalMedialSideContext(
        val hipX: Float,
        val hipY: Float,
        val hipZ: Float,
        val posedHip: Vec3,
        val restAxisX: Float,
        val restAxisY: Float,
        val restAxisZ: Float,
        val restMedX: Float,
        val restMedY: Float,
        val restMedZ: Float,
        val poseAxisX: Float,
        val poseAxisY: Float,
        val poseAxisZ: Float,
        val poseMedX: Float,
        val poseMedY: Float,
        val poseMedZ: Float,
        val adductCurve: Float,
        val abductCurve: Float,
        val flexCoupling: Float,
        val flexExcursion: Float,
        val hipExtension: Float
    )

    internal fun buildProximalMedialSideContext(sol: SideLegIkSolution): ProximalMedialSideContext {
        val side = sol.side
        val hip = sol.restFemur.origin
        val restKnee = Vec3(side * KNEE_AX, KNEE_Y, KNEE_Z)
        val restAxis = (restKnee - hip).normalized()
        val rawMed = Vec3(-side, 0f, 0f)
        val restMed = (rawMed - restAxis * rawMed.dot(restAxis)).normalized()
        val upWorld = Vec3(0f, 0f, 1f)
        val restAnt = (upWorld - restAxis * upWorld.dot(restAxis)).normalized()

        val adductCurve: Float
        val abductCurve: Float
        val flexCoupling: Float
        val flexExcursion: Float
        val hipExtension: Float
        val poseAxis: Vec3
        val poseMed: Vec3
        if (sol.isRestPose) {
            adductCurve = 0f
            abductCurve = 0f
            flexCoupling = 0f
            flexExcursion = 0f
            hipExtension = 0f
            poseAxis = restAxis
            poseMed = restMed
        } else {
            poseAxis = (sol.knee - sol.hip).normalized()
            val dAxis = poseAxis - restAxis
            val medDot = dAxis.dot(restMed)
            val femurAdduct = medDot.coerceAtLeast(0f)
            val adductNorm = (femurAdduct / 0.34f).coerceIn(0f, 1.05f)
            adductCurve = adductNorm * smoothStep(0f, 0.18f, adductNorm)
            val femurAbduct = (-medDot).coerceAtLeast(0f)
            val abductNorm = (femurAbduct / 0.34f).coerceIn(0f, 1.05f)
            abductCurve = abductNorm * smoothStep(0f, 0.18f, abductNorm)
            val femurFlex = dAxis.dot(restAnt)
            flexCoupling = smoothStep(0.008f, 0.10f, femurFlex)
            flexExcursion = smoothStep(0.03f, 0.28f, femurFlex.coerceAtLeast(0f)) * (0.35f + 0.65f * adductCurve)
            hipExtension = smoothStep(-0.12f, -0.42f, femurFlex)
            val medLocal = sol.restFemur.worldToLocalDir(restMed.x, restMed.y, restMed.z)
            poseMed = sol.poseFemur.localToWorldDir(medLocal.x, medLocal.y, medLocal.z).normalized()
        }
        return ProximalMedialSideContext(
            hipX = hip.x, hipY = hip.y, hipZ = hip.z, posedHip = sol.hip,
            restAxisX = restAxis.x, restAxisY = restAxis.y, restAxisZ = restAxis.z,
            restMedX = restMed.x, restMedY = restMed.y, restMedZ = restMed.z,
            poseAxisX = poseAxis.x, poseAxisY = poseAxis.y, poseAxisZ = poseAxis.z,
            poseMedX = poseMed.x, poseMedY = poseMed.y, poseMedZ = poseMed.z,
            adductCurve = adductCurve,
            abductCurve = abductCurve,
            flexCoupling = flexCoupling,
            flexExcursion = flexExcursion,
            hipExtension = hipExtension
        )
    }

    /**
     * v56.0 Independent parameter #3 ("Proximal femoral influence"): smoothly reduces excessive
     * pelvic pinning `(1 - wHip)` strictly on the uppermost medial thigh root (`hFem ~ 0.08..0.68`)
     * outside the protected vulva/labia/mons/perineum/anus core (`baseWHip == 0` stays strictly `0`),
     * lateral hip, distal thigh, and compressed posterior underside.
     *
     * At `femoralInfluence == 0f`, returns `baseWHip` bit-identically (exact v55.0 baseline).
     */
    internal fun evaluateEffectiveProximalHipWeight(
        x: Float,
        y: Float,
        z: Float,
        baseWHip: Float,
        hFem: Float,
        ctx: ProximalMedialSideContext,
        femoralInfluence: Float,
        sdfOwnershipBoost: Float = 0f
    ): Float {
        if (femoralInfluence <= 1e-4f || baseWHip <= 0.02f || baseWHip >= 0.999f) return baseWHip
        if (hFem < 0.06f || hFem > 0.72f || y > 0.46f || y < -1.75f) return baseWHip
        val ax = abs(x)
        if (ax <= 0.20f) return baseWHip
        val dx = x - ctx.hipX; val dy = y - ctx.hipY; val dz = z - ctx.hipZ
        val along = dx * ctx.restAxisX + dy * ctx.restAxisY + dz * ctx.restAxisZ
        val rx = dx - ctx.restAxisX * along
        val ry = dy - ctx.restAxisY * along
        val rz = dz - ctx.restAxisZ * along
        val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-4f)
        val medDot = ((rx / rLen) * ctx.restMedX + (ry / rLen) * ctx.restMedY + (rz / rLen) * ctx.restMedZ).coerceIn(-1f, 1f)
        if (medDot <= -0.20f) return baseWHip

        val angularMask = smoothStep(-0.20f, 0.56f, medDot)
        val axialMask = smoothStep(0.06f, 0.22f, hFem) * (1f - smoothStep(0.46f, 0.70f, hFem))
        val medClear = smoothStep(0.24f, 0.64f, ax)
        val aboveMat = smoothStep(-0.18f, 0.24f, z)
        val inguinalY = smoothStep(0.46f, 0.06f, y)
        val wRamp = smoothStep(0.05f, 0.48f, baseWHip)
        // Respect v51.0's inferior-posterior lateralSpan widening (belowLabia & z < 0.52) so deep
        // adduction (-0.88/-1.00) never steepens the posterior crease gradient, while giving the
        // anterior-medial superior thigh root full femoral follow-through.
        val belowLabia = smoothStep(-0.36f, -0.74f, y)
        val postFoldGuard = 1f - 0.88f * belowLabia * smoothStep(0.52f, 0.04f, z)
        val localMask = angularMask * axialMask * medClear * aboveMat * inguinalY * wRamp * postFoldGuard
        if (localMask <= 1e-5f) return baseWHip

        val sdfDamp = if (sdfOwnershipBoost > 1e-4f) {
            (1f - 2.60f * sdfOwnershipBoost).coerceIn(0f, 1f)
        } else {
            1f
        }
        val deltaW = (1f - baseWHip) * (0.36f * femoralInfluence) * localMask * sdfDamp
        return (baseWHip + deltaW).coerceIn(baseWHip, 1f)
    }

    /**
     * Evaluates the localized proximal medial thigh rest-space volumetric expansion and common
     * anatomical mask for a vertex `(x, y, z)` on side `sol.side`.
     *
     * Displaces primarily along the femur-perpendicular radial vector `uR` (blended slightly toward
     * `restMed`) so the upper adductor contour inflates perpendicular to the thigh surface without
     * tangential vertex bunching or triangle inversion. Strictly 0.0 on the vulva/mons/perineum/anus,
     * lateral hip/outer thigh, mid-distal thigh/knee, and mattress floor.
     *
     * When `superiorReach == 0f`, matches v55.0 bit-identically. Raising `superiorReach` (`0..1`)
     * extends the axial envelope and mask relief smoothly upward into the superior medial thigh root
     * (`hFem ~ 0.08..0.36`) without enlarging the mid-thigh (`hFem >= 0.40`).
     *
     * Writes `(dxRest, dyRest, dzRest, commonMask)` into `out4`.
     */
    private fun evaluateProximalMedialRestDelta(
        x: Float,
        y: Float,
        z: Float,
        wHip: Float,
        hFem: Float,
        ctx: ProximalMedialSideContext,
        strength: Float,
        superiorReach: Float,
        out4: FloatArray,
        sdfOwnershipBoost: Float = 0f
    ): Boolean {
        val minHFem = 0.12f - 0.06f * superiorReach
        val maxY = 0.35f + 0.10f * superiorReach
        if (strength <= 1e-4f || wHip <= 0.01f || hFem < minHFem || hFem > 0.78f || y > maxY || y < -2.35f) {
            out4[0] = 0f; out4[1] = 0f; out4[2] = 0f; out4[3] = 0f
            return false
        }
        val dx = x - ctx.hipX; val dy = y - ctx.hipY; val dz = z - ctx.hipZ
        val along = dx * ctx.restAxisX + dy * ctx.restAxisY + dz * ctx.restAxisZ
        val rx = dx - ctx.restAxisX * along
        val ry = dy - ctx.restAxisY * along
        val rz = dz - ctx.restAxisZ * along
        val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-4f)
        val uRx = rx / rLen; val uRy = ry / rLen; val uRz = rz / rLen
        val medDot = (uRx * ctx.restMedX + uRy * ctx.restMedY + uRz * ctx.restMedZ).coerceIn(-1f, 1f)
        if (medDot <= -0.12f) {
            out4[0] = 0f; out4[1] = 0f; out4[2] = 0f; out4[3] = 0f
            return false
        }
        // Keep superior-reach mask relief full on the visible anterior-medial thigh root while
        // easing smoothly on the compressed inferior-posterior underside during deep adduction.
        val supEff = computeEffectiveSuperiorReach(y, z, superiorReach)
        val angularMask = smoothStep(-0.12f, 0.72f, medDot)
        val groinLow = 0.05f - 0.015f * supEff
        val groinHigh = 0.56f - 0.22f * supEff
        val groinMask = smoothStep(groinLow, groinHigh, wHip)
        val medClearHigh = 0.54f - 0.08f * supEff
        val medClear = smoothStep(0.18f, medClearHigh, abs(x))
        val aboveMat = smoothStep(-0.32f, 0.08f, z)
        val commonMask = angularMask * groinMask * medClear * aboveMat
        if (commonMask <= 1e-5f) {
            out4[0] = 0f; out4[1] = 0f; out4[2] = 0f; out4[3] = 0f
            return false
        }
        val restStart0 = 0.18f - 0.10f * supEff
        val restStart1 = 0.38f - 0.14f * supEff
        val axialRest = smoothStep(restStart0, restStart1, hFem) * (1f - smoothStep(0.54f, 0.76f, hFem))
        val extRestEase = if (ctx.hipExtension > 1e-4f) {
            val zTop = if (sdfOwnershipBoost > 1e-4f) 0.56f else 0.36f
            1f - 0.78f * ctx.hipExtension * smoothStep(-0.24f, -0.74f, y) * smoothStep(zTop, -0.14f, z)
        } else {
            1f
        }
        val sdfRestHandover = if (sdfOwnershipBoost > 1e-4f) {
            val poseDrive = max(ctx.adductCurve, ctx.hipExtension)
            (1f - sdfOwnershipBoost * (0.65f * poseDrive + 0.45f * superiorReach * poseDrive)).coerceIn(0.25f, 1f)
        } else {
            1f
        }
        val restAmp = 0.088f * strength * axialRest * commonMask * extRestEase * sdfRestHandover
        val radW = 0.75f + 0.06f * supEff
        val medW = 1f - radW
        var dirX = uRx * radW + ctx.restMedX * medW
        var dirY = uRy * radW + ctx.restMedY * medW
        var dirZ = uRz * radW + ctx.restMedZ * medW
        val dLen = sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ).coerceAtLeast(1e-5f)
        dirX /= dLen; dirY /= dLen; dirZ /= dLen
        out4[0] = dirX * restAmp
        out4[1] = dirY * restAmp
        out4[2] = dirZ * restAmp
        out4[3] = commonMask
        return true
    }

    private fun computeEffectiveSuperiorReach(restY: Float, restZ: Float, superiorReach: Float): Float {
        if (superiorReach <= 1e-4f) return 0f
        val postSupEase = 1f - smoothStep(-0.36f, -0.74f, restY) * smoothStep(0.32f, -0.04f, restZ)
        return superiorReach * postSupEase
    }

    /**
     * Component 2 (v53.0–v56.0): Pose-dependent adduction + combined hip flexion volume-preserving
     * radial expansion recovering proximal medial cross-sectional radius lost to `(1 - wHipEff)` lag.
     * Expands perpendicular to the posed femur axis so the thigh surface inflates smoothly with
     * zero tangential folding or triangle inversion. Strictly 0.0 in rest and abduction.
     * At `superiorReach == 0f` and `wHipEff == wHip`, matches v55.0 bit-identically.
     */
    private fun applyProximalMedialPoseDelta(
        restY: Float,
        restZ: Float,
        baseWHip: Float,
        wHipEff: Float,
        hFem: Float,
        proxCommonMask: Float,
        ctx: ProximalMedialSideContext,
        strength: Float,
        superiorReach: Float,
        inOut6: FloatArray
    ) {
        if (proxCommonMask <= 1e-5f || strength <= 1e-4f) return
        val supEff = computeEffectiveSuperiorReach(restY, restZ, superiorReach)
        val supBand = if (supEff > 1e-4f) {
            supEff * smoothStep(0.06f, 0.18f, hFem) * (1f - smoothStep(0.32f, 0.46f, hFem))
        } else {
            0f
        }
        val motionDrive = if (supBand > 1e-5f) {
            ctx.adductCurve * (1f + 0.24f * supBand + 0.20f * supBand * ctx.flexCoupling) +
                0.18f * supBand * ctx.flexExcursion
        } else {
            ctx.adductCurve
        }
        if (motionDrive <= 1e-4f) return
        val poseStart0 = 0.14f - 0.08f * supEff
        val poseStart1 = 0.34f - 0.14f * supEff
        val axialPose = smoothStep(poseStart0, poseStart1, hFem) * (1f - smoothStep(0.48f, 0.70f, hFem))
        val lagW = 1f - 0.82f * smoothStep(0.38f, 0.98f, wHipEff)
        // Smooth kinematic handover & high-adduction stack cap: strictly 1.0 when superiorReach == 0
        // and femoralInfluence == 0 (preserving v55.0 bit-identically), while preventing 3-way slider
        // stacking at 100/100/100 from over-pushing the medial root past the stationary groin crease.
        val extraW = (wHipEff - baseWHip).coerceAtLeast(0f)
        val extDamp = if (ctx.hipExtension > 1e-4f) {
            ctx.hipExtension * smoothStep(-0.42f, -0.82f, restY) * smoothStep(0.28f, -0.16f, restZ)
        } else {
            0f
        }
        val combinedDamp = if (extraW > 1e-5f || supEff > 1e-4f || extDamp > 1e-4f) {
            val supStack = supEff * strength * smoothStep(0.45f, 1.0f, ctx.adductCurve)
            (1f - 1.45f * extraW - 0.36f * supStack - 0.85f * extDamp).coerceIn(0.15f, 1f)
        } else {
            1f
        }
        val poseAmp = 0.105f * strength * motionDrive * lagW * combinedDamp * axialPose * proxCommonMask
        if (poseAmp <= 1e-5f) return
        val dx = inOut6[0] - ctx.posedHip.x
        val dy = inOut6[1] - ctx.posedHip.y
        val dz = inOut6[2] - ctx.posedHip.z
        val along = dx * ctx.poseAxisX + dy * ctx.poseAxisY + dz * ctx.poseAxisZ
        val rx = dx - ctx.poseAxisX * along
        val ry = dy - ctx.poseAxisY * along
        val rz = dz - ctx.poseAxisZ * along
        val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-4f)
        val poseRadW = 0.68f + 0.14f * supEff
        val poseMedW = 1f - poseRadW
        var dirX = (rx / rLen) * poseRadW + ctx.poseMedX * poseMedW
        var dirY = (ry / rLen) * poseRadW + ctx.poseMedY * poseMedW
        var dirZ = max((rz / rLen) * poseRadW + ctx.poseMedZ * poseMedW, -0.05f)
        val dLen = sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ).coerceAtLeast(1e-5f)
        dirX /= dLen; dirY /= dLen; dirZ /= dLen
        inOut6[0] += dirX * poseAmp
        inOut6[1] += dirY * poseAmp
        inOut6[2] += dirZ * poseAmp
    }

    /**
     * v60.0 Gluteal-femoral structural continuity soft-tissue coupling delta (runs strictly when
     * `useGlutealFemoralContinuity == true`, BEFORE midline/mattress guards):
     *  1. **Adduction gluteal-cleft closure**: When the thighs close (`adductCurve > 0`, whether knees
     *     are bent or extended), draws the posterior-inferior gluteal cheeks smoothly medially toward
     *     the sagittal midline so the buttocks close naturally over the anus (cushioned by `STAGE_MIDLINE`
     *     so cheeks meet softly without ever crossing or disturbing the anterior vulva/perineum/anal verge).
     *  2. **Hip-extension gluteal-to-hamstring contour bridge**: When the legs extend (`hipExtension > 0`),
     *     softly bridges the inferior gluteal shelf into the straightened posterior femur/hamstring so
     *     no stationary twin lobes hang out or crease near the posterior midline.
     */
    private fun applyGlutealFemoralContinuityPoseDelta(
        restX: Float,
        restY: Float,
        restZ: Float,
        wHipEff: Float,
        side: Float,
        ctx: ProximalMedialSideContext,
        inOut6: FloatArray
    ) {
        if (wHipEff <= 0.0005f || restZ > -0.14f || restY > 0.10f || restY < -1.76f) return
        val ax = abs(restX)
        if (ax < 0.07f || ax > 1.72f) return
        // Strictly zero on the anterior vulva, labia, perineum, and anal verge (sCore <= 0 -> 0.00000 drift!)
        val sCore = BlossomSdfBodyBuilder.evaluateGlutealContinuityCoreSignedDist(ax, restY, restZ)
        if (sCore <= 0f) return

        // Smooth C1 gate on wHipEff + single wide ramp in sCore (width = 0.64)
        // mathematically guaranteeing dx'/dx > 0.48 and zero triangle inversions across all 8 poses!
        val wGate = smoothStep(0.0f, 0.035f, wHipEff)
        val postZ = smoothStep(-0.18f, -0.58f, restZ)
        if (wGate <= 1e-4f || postZ <= 1e-4f) return
        val medialRamp = smoothStep(0f, 0.72f, sCore) * (1f - smoothStep(1.08f, 1.78f, ax))
        val baseMask = wGate * postZ * medialRamp
        if (baseMask <= 1e-4f) return

        // 1. Adduction gluteal-cleft convergence: closes left & right buttocks naturally over the
        //    anus when thighs close (works cleanly in both bent-leg and extended-leg closed poses!).
        //    Attenuates smoothly where rigid femur adduction (wHipEff) is already strong so
        //    EXTENDED_CLOSED never double-compresses the sub-anal thigh root.
        val adductDrive = ctx.adductCurve.coerceIn(0f, 1.05f)
        if (adductDrive > 1e-4f) {
            val yGlute = smoothStep(0.08f, -0.44f, restY) * (1f - smoothStep(-1.04f, -1.56f, restY))
            val nonRigidShare = 1f - 0.55f * smoothStep(0.10f, 0.42f, wHipEff)
            val closeMask = baseMask * yGlute * nonRigidShare
            if (closeMask > 1e-4f) {
                val convergeAmt = 0.325f * adductDrive * closeMask
                inOut6[0] -= side * convergeAmt
                // Subtle volume-preserving posterior contour rounding as cheeks press softly together
                inOut6[2] -= 0.015f * adductDrive * closeMask * smoothStep(-0.96f, -0.56f, restZ)
            }
        }

        // 2. Hip-extension gluteal-to-hamstring streamlining: settles the rounded flexed-lithotomy
        //    inferior gluteal overhang smoothly down (-Z, strictly above the mattress plane) into the
        //    flattened extended posterior thigh contour and softens the medial-inferior W-notch,
        //    without pushing -Y against the shortening posterior hamstring (strictly dy'/dy > 0!).
        val extDrive = ctx.hipExtension.coerceIn(0f, 1f)
        if (extDrive > 1e-4f) {
            val yShelf = smoothStep(-0.12f, -0.58f, restY) * (1f - smoothStep(-1.18f, -1.68f, restY))
            val extMask = baseMask * yShelf
            if (extMask > 1e-4f) {
                val curAboveMattress = smoothStep(-0.96f, -0.48f, inOut6[2])
                inOut6[2] -= 0.135f * extDrive * extMask * curAboveMattress
                // Soften the medial-inferior W-notch behind the midline when legs straighten
                // (attenuated during full adduction so EXTENDED_CLOSED doesn't double-compress X)
                val extMedialScale = 1f - 0.90f * smoothStep(0.20f, 0.85f, adductDrive)
                inOut6[0] -= side * 0.065f * extDrive * extMedialScale * extMask * (1f - smoothStep(0.65f, 1.32f, ax))
            }
        }
    }

    /**
     * v61.0 Localized inferomedial gluteal & perianal soft-tissue pose coupling (runs strictly when
     * `useInferomedialGlutealCoupling == true`, BEFORE midline/mattress guards, identically on BOTH
     * `blossomBodyMesh` and `blossomVulvaPatchMesh`):
     *  - **Adduction (legs shutting together)**: Uses a bounded-slope C1 contraction in `sCore`
     *    (`dx'/dx >= 0.42 > 0` everywhere -> zero triangle inversion!) to draw perianal skin and the
     *    inferomedial buttock cheeks smoothly together over the midline, paired with volume-preserving
     *    anterior-medial cheek mounding (`+Z`) so the buttocks close naturally over the recessed anus.
     *  - **Abduction (legs spreading)**: Draws the front-facing inferomedial buttock and perianal skin
     *    smoothly outward with the abducting femur so no stationary hanging lobe remains.
     *  - **Extension (legs straightening)**: Settles the inferior gluteal fold smoothly into the
     *    proximal hamstring/adductor contour above the exam mattress.
     */
    private fun applyInferomedialGlutealPoseDelta(
        restX: Float,
        restY: Float,
        restZ: Float,
        wHipEff: Float,
        side: Float,
        ctx: ProximalMedialSideContext,
        inOut6: FloatArray
    ) {
        if (wHipEff <= 0.0005f || restZ > 0.04f || restY > 0.10f || restY < -1.78f) return
        val ax = abs(restX)
        if (ax < 0.065f || ax > 1.72f) return
        // Strictly zero on anterior vulva/labia/vestibule/mons (y >= -0.38) and anal orifice (ax <= 0.068)
        val sCore = BlossomSdfBodyBuilder.evaluateInferomedialGlutealCoreSignedDist(ax, restY, restZ)
        if (sCore <= 0f) return

        val wGate = smoothStep(0.0f, 0.035f, wHipEff)
        val belowVulvaZ = smoothStep(-0.40f, -0.80f, restY) * smoothStep(0.02f, -0.36f, restZ)
        val deepPostZ = smoothStep(-0.18f, -0.58f, restZ) * smoothStep(0.08f, -0.44f, restY)
        // Smooth C1 union of front-facing inferomedial zone & deep posterior gluteal zone (NO ax wall!)
        val zoneZ = belowVulvaZ + deepPostZ * (1f - belowVulvaZ)
        val latFade = 1f - smoothStep(1.06f, 1.76f, ax)
        if (wGate <= 1e-4f || zoneZ <= 1e-4f || latFade <= 1e-4f) return

        val adductDrive = ctx.adductCurve.coerceIn(0f, 1.05f)
        val abductDrive = ctx.abductCurve.coerceIn(0f, 1.05f)
        val extDrive = ctx.hipExtension.coerceIn(0f, 1f)
        val medialRamp = smoothStep(0f, 0.68f, sCore) * latFade

        // 1. Adduction: draw perianal skin & inferomedial buttock cheeks together over the anus
        //    with strictly bounded C1 slope (dx'/dx >= 0.45 everywhere!) aligned to non-rigid (1 - wHipEff) share.
        if (adductDrive > 1e-4f) {
            val yGluteClose = smoothStep(0.04f, -0.46f, restY) * (1f - smoothStep(-1.06f, -1.56f, restY))
            val closeBase = wGate * zoneZ * yGluteClose * medialRamp
            if (closeBase > 1e-4f) {
                val nonRigidShare = 1f - 0.68f * smoothStep(0.10f, 0.42f, wHipEff)
                val extGuard = 1f - 0.28f * extDrive * smoothStep(0.18f, 0.85f, adductDrive) * smoothStep(0.12f, 0.34f, wHipEff)
                val convergeAmt = 0.295f * adductDrive * closeBase * nonRigidShare * extGuard
                inOut6[0] -= side * convergeAmt
                // Subtle deep posterior contour rounding
                inOut6[2] -= 0.014f * adductDrive * closeBase * smoothStep(-0.96f, -0.56f, restZ) * smoothStep(-0.34f, -0.62f, restZ)
            }
            // Gentle volume-preserving anterior-medial cheek press (+Z) over the recessed anus
            // (smoothly attenuated under full leg extension so anterior thigh crease never shears)
            val cheekPressMask = smoothStep(0.04f, 0.36f, sCore) * (1f - smoothStep(0.28f, 0.60f, ax)) *
                smoothStep(-0.48f, -0.82f, restY) * (1f - smoothStep(-1.04f, -1.38f, restY)) *
                smoothStep(-0.78f, -0.30f, restZ) * smoothStep(-0.14f, -0.36f, restZ)
            if (cheekPressMask > 1e-4f) {
                inOut6[2] += 0.024f * adductDrive * (1f - 0.55f * extDrive) * wGate * cheekPressMask
            }
        }

        // 2. Abduction: front-facing inferomedial buttock & perianal skin follow abducting femur laterally
        if (abductDrive > 1e-4f) {
            val yAbduct = smoothStep(-0.40f, -0.78f, restY) * (1f - smoothStep(-1.12f, -1.58f, restY))
            val abductMask = wGate * zoneZ * yAbduct * smoothStep(0f, 0.54f, sCore) * (1f - smoothStep(0.58f, 1.18f, ax))
            if (abductMask > 1e-4f) {
                val nonRigidAbduct = 1f - 0.62f * smoothStep(0.12f, 0.48f, wHipEff)
                inOut6[0] += side * (0.24f * abductDrive * abductMask * nonRigidAbduct)
                val curAboveMat = smoothStep(-0.96f, -0.48f, inOut6[2])
                inOut6[2] -= 0.042f * abductDrive * abductMask * nonRigidAbduct * curAboveMat
            }
        }

        // 3. Hip extension: streamline inferior gluteal overhang smoothly into proximal posterior thigh
        //    strictly above the mattress plane without overtaking upper vertices (+Y).
        if (extDrive > 1e-4f) {
            val yShelf = smoothStep(-0.14f, -0.60f, restY) * (1f - smoothStep(-1.18f, -1.68f, restY))
            val extMask = wGate * zoneZ * yShelf * medialRamp
            if (extMask > 1e-4f) {
                val curAboveMat = smoothStep(-0.96f, -0.48f, inOut6[2])
                inOut6[2] -= 0.130f * extDrive * extMask * curAboveMat
                val extMedialScale = (1f - 0.90f * smoothStep(0.20f, 0.85f, adductDrive)) *
                    (1f - 0.90f * smoothStep(0.15f, 0.65f, abductDrive))
                if (extMedialScale > 1e-4f) {
                    inOut6[0] -= side * 0.058f * extDrive * extMedialScale * extMask * (1f - smoothStep(0.65f, 1.32f, ax))
                }
            }
        }
    }

    /**
     * v62.0 Clean soft-tissue pose coupling for "Pelvic-thigh seam & root continuity" (runs identically
     * on BOTH `blossomBodyMesh` and `blossomVulvaPatchMesh` BEFORE midline/mattress constraints):
     *  - **Extension**: Removes v60/v61's inward `-X` extension pinch (which sharpened sub-anal buttock
     *    lobes into twin pincers in Stage 3) and applies only smooth `-Z` streamlining strictly above the
     *    mattress, letting the unified v62 femoral ownership field carry the inferomedial buttocks cleanly
     *    back and up into the extended posterior thigh silhouette.
     *  - **Adduction**: Smooth bounded convergence over the recessed anus, properly scaled down where v62
     *    already carries real femoral ownership (`wHipEff`) so vertices never over-compress or cross midline.
     *  - **Abduction**: Smooth lateral follow-through for low-weight perianal border tissue.
     */
    private fun applyPelvicSeamContinuityPoseDelta(
        restX: Float,
        restY: Float,
        restZ: Float,
        wHipEff: Float,
        side: Float,
        ctx: ProximalMedialSideContext,
        inOut6: FloatArray
    ) {
        if (wHipEff <= 0.0005f || restZ > 0.04f || restY > 0.10f || restY < -1.78f) return
        val ax = abs(restX)
        if (ax < 0.032f || ax > 1.72f) return
        val sCore = BlossomSdfBodyBuilder.evaluatePelvicSeamContinuityCoreSignedDist(ax, restY, restZ)
        if (sCore <= 0f) return

        val wGate = smoothStep(0.0f, 0.035f, wHipEff)
        val belowVulvaZ = smoothStep(-0.40f, -0.80f, restY) * smoothStep(0.02f, -0.36f, restZ)
        val deepPostZ = smoothStep(-0.18f, -0.58f, restZ) * smoothStep(0.08f, -0.44f, restY)
        val zoneZ = belowVulvaZ + deepPostZ * (1f - belowVulvaZ)
        val latFade = 1f - smoothStep(1.06f, 1.76f, ax)
        if (wGate <= 1e-4f || zoneZ <= 1e-4f || latFade <= 1e-4f) return

        val adductDrive = ctx.adductCurve.coerceIn(0f, 1.05f)
        val abductDrive = ctx.abductCurve.coerceIn(0f, 1.05f)
        val extDrive = ctx.hipExtension.coerceIn(0f, 1f)
        val medialRamp = smoothStep(0f, 0.62f, sCore) * latFade

        // 1. Adduction: smooth gluteal convergence scaled strictly to the low-w non-rigid share
        if (adductDrive > 1e-4f) {
            val yGluteClose = smoothStep(0.04f, -0.46f, restY) * (1f - smoothStep(-1.06f, -1.56f, restY))
            val closeBase = wGate * zoneZ * yGluteClose * medialRamp
            if (closeBase > 1e-4f) {
                val nonRigidShare = 1f - 0.80f * smoothStep(0.08f, 0.38f, wHipEff)
                val extGuard = 1f - 0.65f * extDrive * smoothStep(0.15f, 0.85f, adductDrive)
                val convergeAmt = 0.220f * adductDrive * closeBase * nonRigidShare * extGuard
                inOut6[0] -= side * convergeAmt
                inOut6[2] -= 0.010f * adductDrive * closeBase * nonRigidShare * smoothStep(-0.96f, -0.56f, restZ) * smoothStep(-0.34f, -0.62f, restZ)
            }
            val cheekPressMask = smoothStep(0.04f, 0.34f, sCore) * (1f - smoothStep(0.28f, 0.58f, ax)) *
                smoothStep(-0.48f, -0.82f, restY) * (1f - smoothStep(-1.04f, -1.36f, restY)) *
                smoothStep(-0.78f, -0.30f, restZ) * smoothStep(-0.14f, -0.36f, restZ)
            if (cheekPressMask > 1e-4f) {
                inOut6[2] += 0.018f * adductDrive * (1f - 0.75f * extDrive) * wGate * cheekPressMask
            }
        }

        // 2. Abduction: smooth lateral follow-through for low-weight perianal/gluteal border
        if (abductDrive > 1e-4f) {
            val yAbduct = smoothStep(-0.40f, -0.78f, restY) * (1f - smoothStep(-1.12f, -1.58f, restY))
            val abductMask = wGate * zoneZ * yAbduct * smoothStep(0f, 0.50f, sCore) * (1f - smoothStep(0.58f, 1.18f, ax))
            if (abductMask > 1e-4f) {
                val nonRigidAbduct = 1f - 0.62f * smoothStep(0.12f, 0.48f, wHipEff)
                inOut6[0] += side * (0.200f * abductDrive * abductMask * nonRigidAbduct)
                val curAboveMat = smoothStep(-0.96f, -0.48f, inOut6[2])
                inOut6[2] -= 0.036f * abductDrive * abductMask * nonRigidAbduct * curAboveMat
            }
        }

        // 3. Hip extension: C1 posterior (-Z) & gentle superior (+Y) gluteal-fold streamlining above mattress
        //    (ZERO inward -X pincer pinch!), lifting hanging sub-anal buttock lobes smoothly into the extended thigh arch.
        if (extDrive > 1e-4f) {
            val yShelf = smoothStep(-0.14f, -0.60f, restY) * (1f - smoothStep(-1.18f, -1.68f, restY))
            val extMask = wGate * zoneZ * yShelf * medialRamp
            if (extMask > 1e-4f) {
                val curAboveMat = smoothStep(-0.96f, -0.48f, inOut6[2])
                val nonRigidExt = 1f - 0.68f * smoothStep(0.18f, 0.56f, wHipEff)
                val extAdductEase = 1f - 0.25f * smoothStep(0.25f, 0.95f, adductDrive)
                inOut6[2] -= 0.115f * extDrive * extAdductEase * extMask * nonRigidExt * curAboveMat
                // Smooth C1 gluteal-fold lift on the sub-anal inferomedial overhang (y = -0.72..-1.48)
                val infFoldY = smoothStep(-0.72f, -1.06f, restY) * (1f - smoothStep(-1.18f, -1.48f, restY))
                val infFoldX = smoothStep(0.005f, 0.22f, sCore) * (1f - smoothStep(0.42f, 0.88f, ax))
                val infFoldZ = smoothStep(-0.16f, -0.46f, restZ) * (1f - smoothStep(-0.78f, -1.04f, restZ))
                val foldAdductEase = 1f - 0.55f * smoothStep(0.20f, 0.90f, adductDrive)
                val foldLiftMask = wGate * infFoldY * infFoldX * infFoldZ * nonRigidExt * foldAdductEase
                if (foldLiftMask > 1e-4f) {
                    inOut6[1] += 0.095f * extDrive * foldLiftMask
                }
            }
        }
    }

    /**
     * v63.0 Inferior gluteal & pelvic seam reconciliation pose coupling (applied identically
     * on BOTH `blossomBodyMesh` and `blossomVulvaPatchMesh` BEFORE midline/mattress constraints):
     *  - **Extension**: Eliminates v62's localized `+Y` `foldLift` at `x = 0.20..0.32` (which carved
     *    twin downward-projecting pincers bordering the intergluteal cleft) and applies only smooth,
     *    broad `-Z` streamlining strictly above the exam mattress so the sub-anal buttock arch glides
     *    continuously into the extended posterior thighs.
     *  - **Adduction & Abduction**: Smooth medial/lateral soft-tissue follow-through tapered cleanly
     *    to `0.0` at `|x| = 0` so bilateral midline blending stays C1-continuous with zero cusp or foldover.
     */
    private fun applyInferiorGlutealReconcilePoseDelta(
        restX: Float,
        restY: Float,
        restZ: Float,
        wHipEff: Float,
        side: Float,
        ctx: ProximalMedialSideContext,
        inOut6: FloatArray
    ) {
        if (wHipEff <= 0.0005f || restZ > 0.04f || restY > 0.10f || restY < -1.78f) return
        val ax = abs(restX)
        if (ax > 1.72f) return
        val sCore = BlossomSdfBodyBuilder.evaluateInferiorGlutealReconcileCoreSignedDist(ax, restY, restZ)
        if (sCore <= 0f) return

        val wGate = smoothStep(0.0f, 0.035f, wHipEff)
        val belowVulvaZ = smoothStep(-0.40f, -0.80f, restY) * smoothStep(0.02f, -0.36f, restZ)
        val deepPostZ = smoothStep(-0.18f, -0.58f, restZ) * smoothStep(0.08f, -0.44f, restY)
        val zoneZ = belowVulvaZ + deepPostZ * (1f - belowVulvaZ)
        val latFade = 1f - smoothStep(1.06f, 1.76f, ax)
        if (wGate <= 1e-4f || zoneZ <= 1e-4f || latFade <= 1e-4f) return

        val adductDrive = ctx.adductCurve.coerceIn(0f, 1.05f)
        val abductDrive = ctx.abductCurve.coerceIn(0f, 1.05f)
        val extDrive = ctx.hipExtension.coerceIn(0f, 1f)
        val medialRamp = smoothStep(0f, 0.62f, sCore) * latFade

        // 1. Adduction: smooth gluteal convergence tapered to 0 at ax = 0 (bilateral midline safe)
        if (adductDrive > 1e-4f) {
            val yGluteClose = smoothStep(0.04f, -0.46f, restY) * (1f - smoothStep(-1.06f, -1.56f, restY))
            val closeBase = wGate * zoneZ * yGluteClose * medialRamp
            if (closeBase > 1e-4f) {
                val nonRigidShare = 1f - 0.80f * smoothStep(0.08f, 0.38f, wHipEff)
                val extGuard = 1f - 0.65f * extDrive * smoothStep(0.15f, 0.85f, adductDrive)
                val latMidlineTaper = smoothStep(0.02f, 0.24f, ax)
                val convergeAmt = 0.205f * adductDrive * closeBase * nonRigidShare * extGuard * latMidlineTaper
                inOut6[0] -= side * convergeAmt
                inOut6[2] -= 0.008f * adductDrive * closeBase * nonRigidShare * smoothStep(-0.96f, -0.56f, restZ) * smoothStep(-0.34f, -0.62f, restZ)
            }
            val cheekPressMask = smoothStep(0.04f, 0.34f, sCore) * (1f - smoothStep(0.28f, 0.58f, ax)) *
                smoothStep(-0.48f, -0.82f, restY) * (1f - smoothStep(-1.04f, -1.36f, restY)) *
                smoothStep(-0.78f, -0.30f, restZ) * smoothStep(-0.14f, -0.36f, restZ)
            if (cheekPressMask > 1e-4f) {
                inOut6[2] += 0.014f * adductDrive * (1f - 0.75f * extDrive) * wGate * cheekPressMask
            }
        }

        // 2. Abduction: smooth lateral follow-through tapered to 0 at ax = 0 (no midline tearing)
        if (abductDrive > 1e-4f) {
            val yAbduct = smoothStep(-0.40f, -0.78f, restY) * (1f - smoothStep(-1.12f, -1.58f, restY))
            val abductMask = wGate * zoneZ * yAbduct * smoothStep(0f, 0.50f, sCore) * (1f - smoothStep(0.58f, 1.18f, ax))
            if (abductMask > 1e-4f) {
                val nonRigidAbduct = 1f - 0.64f * smoothStep(0.12f, 0.48f, wHipEff)
                val latMidlineTaper = smoothStep(0.02f, 0.22f, ax)
                inOut6[0] += side * (0.180f * abductDrive * abductMask * nonRigidAbduct * latMidlineTaper)
                val curAboveMat = smoothStep(-0.96f, -0.48f, inOut6[2])
                inOut6[2] -= 0.030f * abductDrive * abductMask * nonRigidAbduct * curAboveMat
            }
        }

        // 3. Hip extension: broad, smooth C1 posterior (-Z) streamlining strictly above mattress (ZERO localized +Y foldLift!)
        if (extDrive > 1e-4f) {
            val yShelf = smoothStep(-0.14f, -0.60f, restY) * (1f - smoothStep(-1.18f, -1.68f, restY))
            val extMask = wGate * zoneZ * yShelf * medialRamp
            if (extMask > 1e-4f) {
                val curAboveMat = smoothStep(-0.96f, -0.48f, inOut6[2])
                val nonRigidExt = 1f - 0.68f * smoothStep(0.18f, 0.56f, wHipEff)
                val extAdductEase = 1f - 0.25f * smoothStep(0.25f, 0.95f, adductDrive)
                inOut6[2] -= 0.095f * extDrive * extAdductEase * extMask * nonRigidExt * curAboveMat
            }
        }
    }

    /** v64.0 Refined core-boundary & inferior gluteal curvature pose coupling (built directly on v63). */
    private fun applyV64InferiorGlutealCurvaturePoseDelta(
        restX: Float, restY: Float, restZ: Float, wHipEff: Float, side: Float,
        ctx: ProximalMedialSideContext, inOut6: FloatArray
    ) {
        if (wHipEff <= 0.0005f || restZ > 0.04f || restY > 0.10f || restY < -1.78f) return
        val ax = abs(restX)
        if (ax > 1.72f) return
        val sCore = BlossomSdfBodyBuilder.evaluateV64RefinedCoreSignedDist(ax, restY, restZ)
        if (sCore <= 0f) return

        val wGate = smoothStep(0.0f, 0.040f, wHipEff)
        val belowVulvaZ = smoothStep(-0.40f, -0.80f, restY) * smoothStep(0.02f, -0.36f, restZ)
        val deepPostZ = smoothStep(-0.18f, -0.58f, restZ) * smoothStep(0.08f, -0.44f, restY)
        val zoneZ = belowVulvaZ + deepPostZ * (1f - belowVulvaZ)
        val latFade = 1f - smoothStep(1.06f, 1.76f, ax)
        if (wGate <= 1e-4f || zoneZ <= 1e-4f || latFade <= 1e-4f) return

        val adductDrive = ctx.adductCurve.coerceIn(0f, 1.05f)
        val abductDrive = ctx.abductCurve.coerceIn(0f, 1.05f)
        val extDrive = ctx.hipExtension.coerceIn(0f, 1f)
        val medialRamp = smoothStep(0f, 0.72f, sCore) * latFade

        if (adductDrive > 1e-4f) {
            val yGluteClose = smoothStep(0.04f, -0.46f, restY) * (1f - smoothStep(-1.06f, -1.56f, restY))
            val closeBase = wGate * zoneZ * yGluteClose * medialRamp
            if (closeBase > 1e-4f) {
                val nonRigidShare = 1f - 0.80f * smoothStep(0.08f, 0.38f, wHipEff)
                val extGuard = 1f - 0.65f * extDrive * smoothStep(0.15f, 0.85f, adductDrive)
                val latMidlineTaper = smoothStep(0.02f, 0.24f, ax)
                inOut6[0] -= side * (0.205f * adductDrive * closeBase * nonRigidShare * extGuard * latMidlineTaper)
                inOut6[2] -= 0.008f * adductDrive * closeBase * nonRigidShare * smoothStep(-0.96f, -0.56f, restZ) * smoothStep(-0.34f, -0.62f, restZ)
            }
            val cheekPressMask = smoothStep(0.04f, 0.36f, sCore) * (1f - smoothStep(0.28f, 0.58f, ax)) *
                smoothStep(-0.48f, -0.82f, restY) * (1f - smoothStep(-1.04f, -1.36f, restY)) *
                smoothStep(-0.78f, -0.30f, restZ) * smoothStep(-0.14f, -0.36f, restZ)
            if (cheekPressMask > 1e-4f) {
                inOut6[2] += 0.014f * adductDrive * (1f - 0.75f * extDrive) * wGate * cheekPressMask
            }
        }
        if (abductDrive > 1e-4f) {
            val yAbduct = smoothStep(-0.40f, -0.78f, restY) * (1f - smoothStep(-1.12f, -1.58f, restY))
            val abductMask = wGate * zoneZ * yAbduct * smoothStep(0f, 0.54f, sCore) * (1f - smoothStep(0.58f, 1.18f, ax))
            if (abductMask > 1e-4f) {
                val nonRigidAbduct = 1f - 0.64f * smoothStep(0.12f, 0.48f, wHipEff)
                inOut6[0] += side * (0.180f * abductDrive * abductMask * nonRigidAbduct * smoothStep(0.02f, 0.22f, ax))
                inOut6[2] -= 0.030f * abductDrive * abductMask * nonRigidAbduct * smoothStep(-0.96f, -0.48f, inOut6[2])
            }
        }
        if (extDrive > 1e-4f) {
            val yShelf = smoothStep(-0.14f, -0.60f, restY) * (1f - smoothStep(-1.18f, -1.68f, restY))
            val extMask = wGate * zoneZ * yShelf * medialRamp
            if (extMask > 1e-4f) {
                val curAboveMat = smoothStep(-0.96f, -0.48f, inOut6[2])
                val nonRigidExt = 1f - 0.68f * smoothStep(0.18f, 0.56f, wHipEff)
                val extAdductEase = 1f - 0.25f * smoothStep(0.25f, 0.95f, adductDrive)
                inOut6[2] -= 0.095f * extDrive * extAdductEase * extMask * nonRigidExt * curAboveMat
            }
            // Conservative, smooth arch-rounding curve across the inferior gluteal -> medial thigh bridge
            val archMask = wGate * smoothStep(0.02f, 0.34f, sCore) *
                smoothStep(0.08f, 0.36f, ax) * (1f - smoothStep(0.54f, 0.98f, ax)) *
                smoothStep(-0.68f, -0.96f, restY) * (1f - smoothStep(-1.16f, -1.52f, restY)) *
                smoothStep(-0.16f, -0.44f, restZ) * (1f - smoothStep(-0.78f, -1.06f, restZ)) *
                (1f - 0.55f * smoothStep(0.25f, 0.90f, adductDrive))
            if (archMask > 1e-4f) {
                inOut6[1] -= 0.032f * extDrive * archMask
                inOut6[2] -= 0.018f * extDrive * archMask * smoothStep(-0.98f, -0.52f, inOut6[2])
            }
        }
    }

    /** v64.0 Lightweight localized hip volume preservation strictly in the joint band (0 at rest & core). */
    private fun applyV64HipVolumePreservation(
        wHipEff: Float, restY: Float, restZ: Float, ctx: ProximalMedialSideContext, inOut6: FloatArray
    ) {
        if (wHipEff <= 0.02f || wHipEff >= 0.98f) return
        val jointBand = 4f * wHipEff * (1f - wHipEff)
        val ext = ctx.hipExtension.coerceIn(0f, 1f)
        val flex = ctx.flexExcursion.coerceIn(0f, 1f)
        if (ext <= 1e-4f && flex <= 1e-4f) return
        val antZone = smoothStep(-0.35f, 0.28f, restZ) * smoothStep(-1.15f, -0.35f, restY) * (1f - smoothStep(0.20f, 0.72f, restY))
        val amp = (0.024f * ext + 0.018f * flex) * jointBand * antZone
        if (amp > 1e-5f) {
            inOut6[0] += inOut6[3] * amp; inOut6[1] += inOut6[4] * amp; inOut6[2] += inOut6[5] * amp
        }
    }

    /** v64.0/v65.0 Sculpted patellar glide & localized knee volume preservation driven by live knee straightening delta. */
    private fun applyV64KneeCorrectionAndVolume(
        wShin: Float, kneeFrontness: Float, sol: SideLegIkSolution,
        kneeExtDelta: Float, includeVolumePreservation: Boolean, inOut6: FloatArray
    ) {
        if (wShin <= 0.005f || wShin >= 0.995f || abs(kneeExtDelta) <= 1e-4f) return
        val jointBand = 4f * wShin * (1f - wShin)
        var px = sol.poseFemur.axisZ.x + sol.poseShin.axisZ.x
        var py = sol.poseFemur.axisZ.y + sol.poseShin.axisZ.y
        var pz = sol.poseFemur.axisZ.z + sol.poseShin.axisZ.z
        val pLen = sqrt(px * px + py * py + pz * pz).coerceAtLeast(1e-5f)
        px /= pLen; py /= pLen; pz /= pLen

        val extPos = kneeExtDelta.coerceAtLeast(0f)
        if (extPos > 1e-4f) {
            // v67.0 Sleek shield-facet patellar contour during leg extension (keeps anterior apex sculpted while
            // maintaining anterior anti-compression expansion across straightening kneecap edges)
            val patellaProfile = kneeFrontness * (1f - 0.30f * kneeFrontness)
            val antDomeLift = 0.017f * extPos * jointBand * patellaProfile
            val postBackSupport = if (includeVolumePreservation) 0.016f * extPos * jointBand * (1f - kneeFrontness) else 0f
            val netP = antDomeLift - postBackSupport
            inOut6[0] += px * netP; inOut6[1] += py * netP; inOut6[2] += pz * netP
            if (includeVolumePreservation) {
                val rx = inOut6[0] - sol.knee.x; val ry = inOut6[1] - sol.knee.y; val rz = inOut6[2] - sol.knee.z
                val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-4f)
                val radComp = 0.011f * extPos * jointBand * (1f - 0.50f * kneeFrontness)
                inOut6[0] += (rx / rLen) * radComp; inOut6[1] += (ry / rLen) * radComp; inOut6[2] += (rz / rLen) * radComp
            }
        } else if (includeVolumePreservation) {
            val lift = 0.012f * (-kneeExtDelta).coerceAtLeast(0f) * jointBand * kneeFrontness * (1f - 0.30f * kneeFrontness)
            inOut6[0] += px * lift; inOut6[1] += py * lift; inOut6[2] += pz * lift
        }
    }

    /**
     * v65.0 Dynamic hip-coupled soft-tissue continuity for the expanded inferomedial gluteal volume
     * (strictly zero at rest and zero when `volStrength <= 0`).
     *  - Adduction: draws bilateral inferomedial cheeks smoothly together toward the sagittal cleft
     *    with gentle volume-preserving anterior cushion (safe midline clearance, zero self-intersection).
     *  - Abduction: smoothly stretches & flattens medial cheek fullness laterally with the abducted thigh.
     *  - Extension: elongates lower-inner buttock mass smoothly into the proximal posterior thigh.
     */
    private fun applyV65InferomedialGlutealVolumePoseDelta(
        restX: Float,
        restY: Float,
        restZ: Float,
        v65VolW: Float,
        wHipEff: Float,
        side: Float,
        volStrength: Float,
        ctx: ProximalMedialSideContext,
        inOut6: FloatArray
    ) {
        if (volStrength <= 1e-4f || v65VolW <= 1e-4f) return
        val adductDrive = ctx.adductCurve.coerceIn(0f, 1.05f)
        val abductDrive = ctx.abductCurve.coerceIn(0f, 1.05f)
        val extDrive = ctx.hipExtension.coerceIn(0f, 1f)
        if (adductDrive <= 1e-4f && abductDrive <= 1e-4f && extDrive <= 1e-4f) return

        val ax = abs(restX)
        val nonRigidShare = 1f - 0.72f * smoothStep(0.18f, 0.72f, wHipEff)
        val baseW = v65VolW * volStrength

        if (adductDrive > 1e-4f) {
            val cleftWallMask = baseW * smoothStep(0.06f, 0.24f, ax) * (1f - smoothStep(0.68f, 1.18f, ax))
            val extEase = 1f - 0.50f * extDrive * smoothStep(0.15f, 0.85f, adductDrive)
            val medClose = 0.145f * adductDrive * cleftWallMask * nonRigidShare * extEase
            val curSignedX = inOut6[0] * side
            val minCloseX = max(0.026f, ax * 0.36f)
            val clampedMedClose = if (curSignedX > minCloseX) {
                min(medClose, (curSignedX - minCloseX).coerceAtLeast(0f))
            } else 0f
            inOut6[0] -= side * clampedMedClose

            // Volume-preserving anterior cheek-cushion compression as bilateral cheeks press together
            val cushionMask = baseW * (1f - smoothStep(0.54f, 1.04f, ax)) *
                smoothStep(-0.78f, -0.24f, restZ) * (1f - 0.62f * extDrive)
            inOut6[2] += 0.078f * adductDrive * cushionMask
        }

        if (abductDrive > 1e-4f) {
            val abMask = baseW * smoothStep(0.06f, 0.24f, ax) * (1f - smoothStep(0.76f, 1.24f, ax))
            inOut6[0] += side * (0.088f * abductDrive * abMask * nonRigidShare)
            inOut6[2] -= 0.032f * abductDrive * abMask * smoothStep(-0.92f, -0.42f, inOut6[2])
        }

        if (extDrive > 1e-4f) {
            val extMask = baseW * smoothStep(-0.56f, -0.94f, restY)
            inOut6[1] -= 0.058f * extDrive * extMask * nonRigidShare
            inOut6[2] -= 0.044f * extDrive * extMask * nonRigidShare * smoothStep(-0.94f, -0.44f, inOut6[2])
        }
    }

    /**
     * v66.0 Distributed dynamic hip-coupled soft-tissue continuity & extended-leg silhouette
     * integration (strictly zero at rest and zero when `volStrength <= 0`, preserving v64/v65
     * baselines bit-identically).
     *  - **Extension**: Integrates the lower-inner buttock dome continuously into the extended
     *    proximal posterior/medial thighs along an oblique anatomical arch (no horizontal cutoff,
     *    no suspended central structure) and opens/rounds the sub-anal notch below the anus so
     *    the intergluteal cleft never forms a narrow parallel-sided slot.
     *  - **Adduction**: Broad distributed cheek convergence respecting the curved sub-anal arch
     *    (zero vertical clamp rail or self-intersection, especially when extended + adducted).
     *  - **Abduction**: Broad smooth lateral stretch following the abducted femur across the dome.
     */
    private fun applyV66DistributedGlutealPoseDelta(
        restX: Float,
        restY: Float,
        restZ: Float,
        v66VolW: Float,
        wHipEff: Float,
        side: Float,
        volStrength: Float,
        ctx: ProximalMedialSideContext,
        inOut6: FloatArray
    ) {
        if (volStrength <= 1e-4f) return
        val adductDrive = ctx.adductCurve.coerceIn(0f, 1.05f)
        val abductDrive = ctx.abductCurve.coerceIn(0f, 1.05f)
        val extDrive = ctx.hipExtension.coerceIn(0f, 1f)
        if (adductDrive <= 1e-4f && abductDrive <= 1e-4f && extDrive <= 1e-4f) return

        val ax = abs(restX)
        val sCore = BlossomSdfBodyBuilder.evaluateV64RefinedCoreSignedDist(ax, restY, restZ)
        if (sCore <= 0f) return
        val coreFree = smoothStep(0.0f, 0.44f, sCore)
        val nonRigidShare = 1f - 0.78f * smoothStep(0.14f, 0.72f, wHipEff)
        val baseW = v66VolW * volStrength

        if (adductDrive > 1e-4f) {
            // v71.0 Closed-leg gluteal cheek smoosh: allow bilateral inner cheeks (including the perianal
            // walls on the orange vulva patch, strictly below anterior vulva y < -0.40) to converge smoothly
            // toward the centerline and plump slightly forward so both cheeks press gently together and
            // naturally partially obscure the anus when legs are closed — eased safely during extension!
            val perianalCheekMask = volStrength * (1f - 0.96f * extDrive) *
                smoothStep(0.0f, 0.22f, sCore) *
                smoothStep(-0.38f, -0.60f, restY) * (1f - smoothStep(-1.18f, -1.56f, restY)) *
                smoothStep(0.06f, 0.22f, ax) * (1f - smoothStep(0.76f, 1.38f, ax)) *
                smoothStep(0.18f, -0.14f, restZ)
            val smooshW = max(baseW, 0.85f * perianalCheekMask)
            if (smooshW > 1e-4f) {
                val subAnalDrop = (-0.74f - restY).coerceAtLeast(0f)
                val subAnalArchEase = 1f - 0.92f * extDrive * smoothStep(0.0f, 0.54f, subAnalDrop)
                val cleftWallMask = smooshW * smoothStep(0.065f, 0.24f, ax) * (1f - smoothStep(0.88f, 1.54f, ax))
                val extEase = (1f - 0.98f * extDrive * smoothStep(0.08f, 0.74f, adductDrive)) * subAnalArchEase
                val medClose = 0.158f * adductDrive * cleftWallMask * nonRigidShare * extEase
                val curSignedX = inOut6[0] * side
                val minCloseX = max(
                    0.011f + 0.095f * extDrive * smoothStep(0.0f, 0.54f, subAnalDrop),
                    ax * (0.24f + 0.48f * extDrive)
                )
                val clampedMedClose = if (curSignedX > minCloseX) {
                    min(medClose, (curSignedX - minCloseX).coerceAtLeast(0f))
                } else 0f
                inOut6[0] -= side * clampedMedClose

                // Volume-preserving anterior cheek cushion when cheeks smoosh together (eased cleanly on extension)
                val cushionMask = smooshW * (1f - smoothStep(0.76f, 1.46f, ax)) *
                    smoothStep(-0.92f, -0.18f, restZ) * (1f - 1.00f * extDrive)
                inOut6[2] += 0.072f * adductDrive * cushionMask
            }
        }

        if (abductDrive > 1e-4f && baseW > 1e-4f) {
            val abMask = baseW * smoothStep(0.08f, 0.30f, ax) * (1f - smoothStep(0.94f, 1.60f, ax))
            inOut6[0] += side * (0.080f * abductDrive * abMask * nonRigidShare)
            val matZ = BlossomBodyBuilder.mattressSurfaceZ(inOut6[1])
            inOut6[2] -= 0.026f * abductDrive * abMask * smoothStep(matZ + 0.04f, matZ + 0.34f, inOut6[2])
        }

        if (extDrive > 1e-4f && restY in -2.02f..-0.38f && restZ < 0.14f && ax < 1.76f) {
            // 1. Broad, smooth oblique arch-tapered posterior-inferior streamlining: cleanly merges lower-inner
            //    buttock mass into the extended proximal posterior/medial thighs with 0 self-inversions and reduced strain!
            val obliqueInfY = -0.95f - 0.56f * smoothStep(0.10f, 1.28f, ax)
            val yArchBand = smoothStep(-0.42f, -0.86f, restY) *
                (1f - smoothStep(obliqueInfY - 0.15f, obliqueInfY - 0.68f, restY))
            val matZ = BlossomBodyBuilder.mattressSurfaceZ(inOut6[1])
            val zAboveMat = smoothStep(matZ + 0.04f, matZ + 0.38f, inOut6[2])
            val zPostBand = smoothStep(0.11f, -0.30f, restZ)
            val latDome = 1f - smoothStep(1.02f, 1.72f, ax)
            val streamMask = volStrength * coreFree * yArchBand * zPostBand * latDome * nonRigidShare
            if (streamMask > 1e-4f) {
                val postDrop = (0.096f + 0.020f * adductDrive) * extDrive * streamMask * zAboveMat
                val infElong = (0.060f + 0.010f * adductDrive) * extDrive * streamMask * smoothStep(-0.58f, -1.06f, restY)
                inOut6[2] -= postDrop
                inOut6[1] -= infElong
            }

            // 2. Broad curved sub-anal arch opening: softens the sub-anal notch smoothly into the extended
            //    inner-thigh cheek wrap without steep Seam D edge gradients (yields cleanly under closed thighs).
            val notchMask = volStrength * coreFree *
                smoothStep(-0.74f, -1.10f, restY) * (1f - smoothStep(-1.18f, -1.62f, restY)) *
                smoothStep(0.03f, 0.24f, ax) * (1f - smoothStep(0.46f, 0.98f, ax)) *
                smoothStep(0.05f, -0.31f, restZ) * nonRigidShare
            if (notchMask > 1e-4f) {
                val archOpenX = 0.056f * extDrive * notchMask * (1f - 0.80f * adductDrive)
                inOut6[0] += side * archOpenX
            }
        }
    }

    /** v64.0 Area-weighted geometric normal recomputation across the knee transition band. */
    fun applyKneeGeometricNormals(
        bodyMesh: DynamicGlMesh, cache: BlossomSdfBodyBuilder.LegSkinCache, kneePoseStrength: Float
    ) {
        val tris = cache.kneeNormalTris
        val verts = cache.kneeNormalVerts
        val blendW = cache.kneeNormalBlendW
        val strength = kneePoseStrength.coerceIn(0f, 1f)
        if (tris.isEmpty() || verts.isEmpty() || strength <= 1e-4f) return
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData
        val vCount = bodyMesh.vertexCount
        cache.ensureNormalAccumulators(vCount)
        val accNx = cache.normalAccNx; val accNy = cache.normalAccNy; val accNz = cache.normalAccNz
        var ti = 0
        while (ti + 2 < tris.size) {
            val a = tris[ti]; val b = tris[ti + 1]; val c = tris[ti + 2]; ti += 3
            val ao = a * stride; val bo = b * stride; val co = c * stride
            val e1x = bData[bo] - bData[ao]; val e1y = bData[bo + 1] - bData[ao + 1]; val e1z = bData[bo + 2] - bData[ao + 2]
            val e2x = bData[co] - bData[ao]; val e2y = bData[co + 1] - bData[ao + 1]; val e2z = bData[co + 2] - bData[ao + 2]
            val fnx = e1y * e2z - e1z * e2y; val fny = e1z * e2x - e1x * e2z; val fnz = e1x * e2y - e1y * e2x
            accNx[a] += fnx; accNy[a] += fny; accNz[a] += fnz
            accNx[b] += fnx; accNy[b] += fny; accNz[b] += fnz
            accNx[c] += fnx; accNy[c] += fny; accNz[c] += fnz
        }
        for (k in verts.indices) {
            val w = (blendW[k] * strength).coerceIn(0f, 1f)
            if (w <= 1e-5f) continue
            val v = verts[k]
            val gx = accNx[v]; val gy = accNy[v]; val gz = accNz[v]
            val gLen = sqrt(gx * gx + gy * gy + gz * gz)
            if (gLen <= 1e-6f) continue
            val invGLen = 1f / gLen
            val gnx = gx * invGLen; val gny = gy * invGLen; val gnz = gz * invGLen
            val o = v * stride
            val onx = bData[o + 3]; val ony = bData[o + 4]; val onz = bData[o + 5]
            if (onx * gnx + ony * gny + onz * gnz < -0.25f) continue
            val invW = 1f - w
            val mx = onx * invW + gnx * w; val my = ony * invW + gny * w; val mz = onz * invW + gnz * w
            val invMLen = 1f / sqrt(mx * mx + my * my + mz * mz).coerceAtLeast(1e-5f)
            bData[o + 3] = mx * invMLen; bData[o + 4] = my * invMLen; bData[o + 5] = mz * invMLen
        }
        // Zero only touched accumulator entries so the reusable buffers stay clean without full-array clears
        for (i in tris.indices) {
            val v = tris[i]
            accNx[v] = 0f; accNy[v] = 0f; accNz[v] = 0f
        }
    }

    // At zero weight the pelvis stays in place. Translate the pivot by
    // the same weight as its rotation on both sides of the patch boundary.
    private fun blendHip(
        sol: SideLegIkSolution, x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float,
        id0: Vec3, id1: Vec3, fem0: Vec3, fem1: Vec3, weight: Float, out: FloatArray
    ) {
        val rest = sol.restFemur.origin
        BlossomArmIkRig.applyBlendedJointTransformPrecomputed(
            x, y, z, nx, ny, nz, rest.x, rest.y, rest.z,
            rest.x + weight * (sol.hip.x - rest.x),
            rest.y + weight * (sol.hip.y - rest.y),
            rest.z + weight * (sol.hip.z - rest.z),
            id0.x, id0.y, id0.z, fem0.x, fem0.y, fem0.z,
            id1.x, id1.y, id1.z, fem1.x, fem1.y, fem1.z,
            weight, out
        )
    }

    // The body and the overlapping patch must receive the same depth shift.
    // Otherwise their edges part in grazing views as the knees come together.
    private fun recenterThigh(sol: SideLegIkSolution, wShin: Float, point: FloatArray) {
        val c = BlossomBodyBuilder.ALL_FOURS_FWD_Y
        val s = -BlossomBodyBuilder.ALL_FOURS_FWD_Z
        val height = -s*point[1] - c*point[2]
        val t = 1f + height / 1.33f
        if (abs(t) < 1f) {
            val depth = -c*point[1] + s*point[2]
            val stance = abs(sol.knee.x) - 1.56f
            val amount = (0.26f + 0.04f*stance) * (1f - wShin) * sol.recenter
            val u = ((depth + 0.55f) / 1.95f).coerceIn(0f, 1f)
            val falloff = 0.69f - 0.18f*stance
            val scale = 1f - falloff*u*u*(3f - 2f*u)
            val arch = 1f - t*t
            val shift = amount*arch*arch*scale
            point[1] -= c*shift
            point[2] += s*shift

            // Inverse transpose of the depth shift in the table basis.
            val dDepth = -amount*arch*arch*falloff*6f*u*(1f-u)/1.95f
            val dHeight = -4f*amount*arch*t*scale/1.33f
            val nd = (-c*point[4] + s*point[5])/(1f + dDepth)
            val nh = -s*point[4] - c*point[5] - dHeight*nd
            point[4] = -c*nd - s*nh
            point[5] = s*nd - c*nh
        }
    }

    /**
     * Shared v51.0 full-front-thigh post-rotation modifier pipeline applied identically to both
     * `blossomBodyMesh` and `blossomVulvaPatchMesh` vertices (contact compression, midline adipose
     * cushion, anterior vulva-core envelope guard, and mattress floor clamp) to guarantee strict
     * body-vs-patch deformation parity.
     */
    private fun applyFullFrontThighModifiers(
        restZ: Float,
        wHip: Float,
        hFem: Float,
        sol: SideLegIkSolution,
        hasContactCompress: Boolean,
        stationU: FloatArray,
        useFullFrontThigh: Boolean,
        stageMask: Int,
        inOut6: FloatArray,
        useGlutealFemoralContinuity: Boolean = false,
        midlineWallScale: Float = 1f,
        oppLegMidlineProximity: Float = 1f
    ) {
        var outPx = inOut6[0]
        var outPy = inOut6[1]
        var outPz = inOut6[2]
        var outNx = inOut6[3]
        var outNy = inOut6[4]
        var outNz = inOut6[5]

        if ((stageMask and STAGE_CONTACT) != 0 && hasContactCompress && hFem in 0.16f..1.12f) {
            val baseComp = sampleStationCompression(sol.contactCompress, hFem, stationU)
            if (baseComp > 0.001f) {
                val uClamped = hFem.coerceIn(0f, 1f)
                val femurPtX = sol.hip.x + (sol.knee.x - sol.hip.x) * uClamped
                val femurPtY = sol.hip.y + (sol.knee.y - sol.hip.y) * uClamped
                val femurPtZ = sol.hip.z + (sol.knee.z - sol.hip.z) * uClamped
                val rvx = outPx - femurPtX
                val rvy = outPy - femurPtY
                val rvz = outPz - femurPtZ
                val radialLen = sqrt(rvx * rvx + rvy * rvy + rvz * rvz).coerceAtLeast(1e-4f)
                val dirOther = sol.contactDirToOther
                val facingDot = ((rvx * dirOther.x + rvy * dirOther.y + rvz * dirOther.z) / radialLen).coerceIn(-1f, 1f)
                val facingMask = smoothStep(0.05f, 0.95f, facingDot) * wHip
                if (facingMask > 0.002f) {
                    val squash = baseComp * facingMask
                    val antSwell = squash * 0.24f * (rvz / radialLen)
                    outPx -= dirOther.x * squash
                    outPy -= dirOther.y * squash
                    outPz = outPz - dirOther.z * squash + antSwell
                    val normTilt = 0.28f * facingMask * (baseComp / MAX_SOFT_COMPRESS_PER_LEG)
                    outNx += dirOther.x * normTilt
                    outNy += dirOther.y * normTilt
                }
            }
        }

        if (useFullFrontThigh && wHip > 0.01f) {
            val side = sol.side
            if ((stageMask and STAGE_MIDLINE) != 0 && midlineWallScale > 1e-4f) {
                // v71.0 Eliminate the "invisible glass wall" on a single closed thigh when the opposite leg
                // is open, AND allow bilateral gluteal cheeks to kiss softly near x = 0 instead of flattening
                // at x = ±0.095!
                val isAnteriorGroin = outPy > -0.58f && outPz > -0.22f
                val isPosteriorGluteCleft = useGlutealFemoralContinuity && outPz < -0.14f && outPy in -1.38f..-0.38f
                val wallW = (if (useGlutealFemoralContinuity && outPz < -0.15f) {
                    smoothStep(0.03f, 0.24f, wHip)
                } else {
                    smoothStep(0.08f, 0.35f, wHip)
                }) * midlineWallScale
                val signedOutX = outPx * side
                if (wallW > 0.001f) {
                    if (isPosteriorGluteCleft) {
                        // Tight non-crossing kiss cushion for bilateral buttock cheeks (no flat vertical wall!)
                        val gluteThresh = 0.032f
                        if (signedOutX < gluteThresh) {
                            val compressedX = 0.016f + 0.016f * exp(((signedOutX - gluteThresh) / 0.022f).coerceAtLeast(-10f))
                            val blendedX = signedOutX + (compressedX - signedOutX) * wallW
                            outPx = side * blendedX
                        }
                    } else if (isAnteriorGroin) {
                        // Preserve anterior vulva / groin protection when an upper thigh closes beside labia
                        if (signedOutX < 0.090f) {
                            val compressedX = 0.018f + 0.072f * exp(((signedOutX - 0.090f) / 0.082f).coerceAtLeast(-10f))
                            val blendedX = signedOutX + (compressedX - signedOutX) * wallW
                            val pressIn = (signedOutX - blendedX).coerceAtMost(0f)
                            outPx = side * blendedX
                            outPz += (-pressIn) * 0.16f * smoothStep(-0.10f, 0.65f, outPz)
                            val wallTilt = ((-pressIn) / 0.14f).coerceIn(0f, 0.22f)
                            outNx -= side * wallTilt
                        }
                    } else {
                        // Free inner thigh: ONLY press at the centerline when the opposite leg is actually near
                        // the midline / contacting! When the opposite leg is open, keep the inner thigh fully round!
                        val bilatFactor = if (hasContactCompress) 1f else oppLegMidlineProximity.coerceIn(0f, 1f)
                        if (bilatFactor > 0.01f) {
                            val contactThresh = 0.068f
                            if (signedOutX < contactThresh) {
                                val compressedX = 0.016f + 0.052f * exp(((signedOutX - contactThresh) / 0.054f).coerceAtLeast(-10f))
                                val blendedX = signedOutX + (compressedX - signedOutX) * (wallW * bilatFactor)
                                val pressIn = (signedOutX - blendedX).coerceAtMost(0f)
                                outPx = side * blendedX
                                outPz += (-pressIn) * 0.14f * smoothStep(-0.10f, 0.65f, outPz)
                                val wallTilt = ((-pressIn) / 0.16f).coerceIn(0f, 0.14f)
                                outNx -= side * wallTilt
                            }
                        } else if (signedOutX < -0.045f) {
                            // Extreme single-leg safety guard well past centerline (never flattens normal closed thigh!)
                            val compressedX = -0.095f + 0.050f * exp(((signedOutX + 0.045f) / 0.055f).coerceAtLeast(-10f))
                            val blendedX = signedOutX + (compressedX - signedOutX) * wallW
                            outPx = side * blendedX
                        }
                    }
                }
            }
            if ((stageMask and STAGE_ENVELOPE) != 0 &&
                wHip > 0.40f && outPz > 0.10f && outNz > -0.10f && outPy > -0.60f && outPy < 0.78f && abs(outPx) < 0.48f
            ) {
                val ovalCore = sqrt(
                    (outPx / 0.45f).let { it * it } +
                        ((outPy - 0.04f) / 0.64f).let { it * it }
                )
                if (ovalCore < 1.02f) {
                    val antMask = smoothStep(0.10f, 0.28f, outPz) * smoothStep(-0.10f, 0.20f, outNz) * smoothStep(0.40f, 0.75f, wHip)
                    val envMask = smoothStep(1.02f, 0.72f, ovalCore) * smoothStep(-0.60f, -0.34f, outPy) * antMask
                    val patchFloorZ = 0.45f + 0.14f * smoothStep(-0.25f, 0.45f, outPy)
                    if (outPz < patchFloorZ) {
                        outPz += (patchFloorZ - outPz) * envMask
                    }
                }
            }
        }

        if ((stageMask and STAGE_MATTRESS) != 0 && !sol.isAllFours && outPy < -0.50f) {
            val rawFloorZ = BlossomBodyBuilder.mattressSurfaceZ(outPy) + 0.005f
            val thighFloorZ = if (useFullFrontThigh && restZ < rawFloorZ) {
                restZ + (rawFloorZ - restZ) * smoothStep(0.20f, 0.70f, wHip)
            } else {
                rawFloorZ
            }
            if (useGlutealFemoralContinuity) {
                // C1-smooth exponential mattress cushion (no sharp hard-clamp crease when posterior glutes
                // glide down onto the exam table during hip extension)
                val cushionBand = 0.085f
                val cushionTop = thighFloorZ + cushionBand
                if (outPz < cushionTop) {
                    val over = ((outPz - cushionTop) / cushionBand).coerceAtLeast(-10f)
                    outPz = thighFloorZ + cushionBand * exp(over)
                }
            } else if (outPz < thighFloorZ) {
                outPz = thighFloorZ
            }
        }

        inOut6[0] = outPx; inOut6[1] = outPy; inOut6[2] = outPz
        inOut6[3] = outNx; inOut6[4] = outNy; inOut6[5] = outNz
    }

    /**
     * v63.0 Shared single-side hip-blend + inferomedial pose-delta evaluator used inside the bilateral
     * midline blending zone (`|restX| < 0.26`) on BOTH `blossomBodyMesh` and `blossomVulvaPatchMesh`
     * so left/right hip influences cross `x = 0` with C1 continuity and zero left-right seam or tear.
     */
    private fun effectiveDistributedRestVolStrength(
        infGluteVolStr: Float,
        useDistributedGlutealVolume: Boolean,
        proxCtx: ProximalMedialSideContext?
    ): Float {
        if (!useDistributedGlutealVolume || infGluteVolStr <= 1e-4f || proxCtx == null) return infGluteVolStr
        if (proxCtx.hipExtension <= 1e-4f) return infGluteVolStr
        val adductBoost = 0.82f + 0.18f * smoothStep(0.04f, 0.50f, proxCtx.adductCurve)
        return infGluteVolStr * (1f - 0.26f * proxCtx.hipExtension * adductBoost)
    }

    private fun evaluateInfGluteBilateralSide(
        restX: Float,
        restY: Float,
        restZ: Float,
        nx: Float,
        ny: Float,
        nz: Float,
        wHip: Float,
        wHipLegacy: Float,
        hFem: Float,
        sol: SideLegIkSolution,
        id0: Vec3,
        id1: Vec3,
        fem0: Vec3,
        fem1: Vec3,
        proxCtx: ProximalMedialSideContext?,
        proxFemInf: Float,
        needGluteContPose: Boolean,
        out6: FloatArray,
        useV64CoreSmoothAndGluteCurve: Boolean = false,
        v65Dx: Float = 0f,
        v65Dy: Float = 0f,
        v65Dz: Float = 0f,
        v65VolW: Float = 0f,
        infGluteVolStr: Float = 0f,
        useDistributedGlutealVolume: Boolean = false
    ) {
        val restVolStr = effectiveDistributedRestVolStrength(infGluteVolStr, useDistributedGlutealVolume, proxCtx)
        val x0 = restX + v65Dx * restVolStr
        val y0 = restY + v65Dy * restVolStr
        val z0 = restZ + v65Dz * restVolStr
        if (sol.isRestPose) {
            out6[0] = x0; out6[1] = y0; out6[2] = z0
            out6[3] = nx; out6[4] = ny; out6[5] = nz
            return
        }
        val sdfBoost = (wHip - wHipLegacy).coerceAtLeast(0f)
        val wHipEff = if (proxCtx != null && proxFemInf > 1e-4f) {
            evaluateEffectiveProximalHipWeight(restX, restY, restZ, wHip, hFem, proxCtx, proxFemInf, sdfBoost)
        } else {
            wHip
        }
        if (wHipEff >= 0.999f) {
            BlossomArmIkRig.transformPointAndNormalBetweenFrames(sol.restFemur, sol.poseFemur, x0, y0, z0, nx, ny, nz, out6)
        } else {
            blendHip(sol, x0, y0, z0, nx, ny, nz, id0, id1, fem0, fem1, wHipEff, out6)
        }
        if (needGluteContPose && proxCtx != null) {
            if (useV64CoreSmoothAndGluteCurve) {
                applyV64InferiorGlutealCurvaturePoseDelta(restX, restY, restZ, wHipEff, sol.side, proxCtx, out6)
            } else {
                applyInferiorGlutealReconcilePoseDelta(restX, restY, restZ, wHipEff, sol.side, proxCtx, out6)
            }
        }
        if (infGluteVolStr > 1e-4f && proxCtx != null) {
            if (useDistributedGlutealVolume) {
                applyV66DistributedGlutealPoseDelta(restX, restY, restZ, v65VolW, wHipEff, sol.side, infGluteVolStr, proxCtx, out6)
            } else if (v65VolW > 1e-4f) {
                applyV65InferomedialGlutealVolumePoseDelta(restX, restY, restZ, v65VolW, wHipEff, sol.side, infGluteVolStr, proxCtx, out6)
            }
        }
    }

    fun applyTwoBoneIkLegPose(
        bodyMesh: DynamicGlMesh,
        toesMesh: DynamicGlMesh,
        nailsMesh: DynamicGlMesh,
        cache: BlossomSdfBodyBuilder.LegSkinCache,
        pairSol: LegPairIkSolution,
        includeToesAndNails: Boolean,
        commitBody: Boolean,
        leftToeWiggle: Float,
        rightToeWiggle: Float,
        commitNails: Boolean = true,
        useUpperThighPivot: Boolean = false,
        useFullFrontThigh: Boolean = false,
        vulvaPatchMesh: DynamicGlMesh? = null,
        vulvaPatchCache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache? = null,
        stageMask: Int = STAGE_ALL,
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
        diagDeformStage: Int = DEFORM_STAGE_FINAL
    ) {
        val effectiveUpper = useUpperThighPivot && !useFullFrontThigh
        val effectiveV64CoreGlute = useFullFrontThigh && useCoreMaskSmoothAndGluteCurve && cache.bodyIkV64RefinedHipW.isNotEmpty()
        val effectiveInfGluteReconcile = useFullFrontThigh && !effectiveV64CoreGlute && useInferiorGlutealReconcile && cache.bodyIkInfGluteReconcileHipW.isNotEmpty()
        val effectiveBilateralGlute = effectiveV64CoreGlute || effectiveInfGluteReconcile
        val effectiveSeamCont = useFullFrontThigh && !effectiveBilateralGlute && usePelvicSeamContinuity && cache.bodyIkPelvicSeamContHipW.isNotEmpty()
        val effectiveInferoGlute = useFullFrontThigh && !effectiveBilateralGlute && !effectiveSeamCont && useInferomedialGlutealCoupling && cache.bodyIkInferomedialGluteHipW.isNotEmpty()
        val effectiveGluteCont = useFullFrontThigh && !effectiveBilateralGlute && !effectiveSeamCont && !effectiveInferoGlute && useGlutealFemoralContinuity && cache.bodyIkGluteContinuityHipW.isNotEmpty()
        val effectiveCleanSdf = useFullFrontThigh && !effectiveBilateralGlute && !effectiveSeamCont && !effectiveInferoGlute && !effectiveGluteCont && useCleanSdfThighRing && cache.bodyIkCleanSdfOwnershipHipW.isNotEmpty()
        val effectiveSdfOwnership = useFullFrontThigh && !effectiveBilateralGlute && !effectiveSeamCont && !effectiveInferoGlute && !effectiveGluteCont && !effectiveCleanSdf && useSdfThighOwnership && cache.bodyIkSdfThighOwnershipHipW.isNotEmpty()
        val anySdfOwnership = effectiveBilateralGlute || effectiveSeamCont || effectiveInferoGlute || effectiveGluteCont || effectiveCleanSdf || effectiveSdfOwnership
        val effectiveKneeCorrection = useKneeDeformationCorrection && cache.bodyIkShinWV64.isNotEmpty()

        // v60.0 Deformation Stage Isolation (active strictly when user picks a non-Final diagnostic stage)
        val stageAllowPoseCorr = (diagDeformStage == DEFORM_STAGE_FINAL) || (diagDeformStage >= DEFORM_STAGE_POSE_CORRECTED)
        val effectiveStageMask = when (diagDeformStage) {
            DEFORM_STAGE_REST_SDF, DEFORM_STAGE_SKELETAL_RAW, DEFORM_STAGE_CORE_PROTECTED, DEFORM_STAGE_POSE_CORRECTED -> 0
            DEFORM_STAGE_CONSTRAINTS -> stageMask and STAGE_GEOM_NORMALS.inv()
            else -> stageMask
        }
        val proxMedStr = if (stageAllowPoseCorr) proximalMedialVolumeStrength.coerceIn(0f, 1f) else 0f
        val proxSupReach = if (stageAllowPoseCorr) proximalMedialSuperiorReach.coerceIn(0f, 1f) else 0f
        val proxFemInf = if (stageAllowPoseCorr) proximalMedialFemoralInfluence.coerceIn(0f, 1f) else 0f
        val effectiveDistGluteVol = useDistributedGlutealVolume && cache.bodyV66DistGluteVolW.isNotEmpty()
        val infGluteVolStr = if (stageAllowPoseCorr && (if (effectiveDistGluteVol) cache.bodyV66DistGluteVolW.isNotEmpty() else cache.bodyV65InfGluteVolW.isNotEmpty())) {
            inferomedialGlutealVolumeStrength.coerceIn(0f, 1f)
        } else 0f
        val hasInfGluteVol = infGluteVolStr > 1e-4f
        val hasProxMedVol = proxMedStr > 1e-4f
        val hasProxMedAny = hasProxMedVol || proxSupReach > 1e-4f || proxFemInf > 1e-4f
        val restFollowFrac = proxSupReach * 0.72f
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData
        val bIdx = cache.bodyVertIndices
        val bBase = cache.bodyBasePosNorm
        val bSides = cache.bodySides
        val bHipW = when {
            diagDeformStage == DEFORM_STAGE_SKELETAL_RAW && cache.bodyRawSdfOwnershipW.isNotEmpty() -> cache.bodyRawSdfOwnershipW
            effectiveV64CoreGlute -> cache.bodyIkV64RefinedHipW
            effectiveInfGluteReconcile -> cache.bodyIkInfGluteReconcileHipW
            effectiveSeamCont -> cache.bodyIkPelvicSeamContHipW
            effectiveInferoGlute -> cache.bodyIkInferomedialGluteHipW
            effectiveGluteCont -> cache.bodyIkGluteContinuityHipW
            effectiveCleanSdf -> cache.bodyIkCleanSdfOwnershipHipW
            effectiveSdfOwnership -> cache.bodyIkSdfThighOwnershipHipW
            useFullFrontThigh -> cache.bodyIkFullFrontThighHipW
            effectiveUpper -> cache.bodyIkUpperThighHipW
            else -> cache.bodyIkHipW
        }
        val bShinW = if (effectiveKneeCorrection) cache.bodyIkShinWV64 else cache.bodyIkShinW
        val bKneeFront = cache.bodyIkKneeFrontness
        val bFootW = cache.bodyIkFootW
        val bHFem = when {
            useFullFrontThigh -> cache.bodyIkFullFrontThighHFem
            effectiveUpper -> cache.bodyIkUpperThighHFem
            else -> cache.bodyIkHFem
        }
        val stationU = when {
            useFullFrontThigh -> CONTACT_STATION_U_FULL_FRONT
            effectiveUpper -> CONTACT_STATION_U_UPPER
            else -> CONTACT_STATION_U
        }

        // Stage 1 (Rest SDF): restore exact undeformed bind-pose geometry on body, patch, toes, and nails
        if (diagDeformStage == DEFORM_STAGE_REST_SDF) {
            for (k in bIdx.indices) {
                val src = k * 6
                val dst = bIdx[k] * stride
                bData[dst] = bBase[src]; bData[dst + 1] = bBase[src + 1]; bData[dst + 2] = bBase[src + 2]
                bData[dst + 3] = bBase[src + 3]; bData[dst + 4] = bBase[src + 4]; bData[dst + 5] = bBase[src + 5]
            }
            if (commitBody) bodyMesh.commitVertices()
            if (vulvaPatchMesh != null && vulvaPatchCache != null && vulvaPatchCache.hasPosedRestSnapshot) {
                restoreVulvaPatchFromRestSnapshot(vulvaPatchMesh, vulvaPatchCache)
            }
            if (includeToesAndNails) {
                val tData = toesMesh.vertexData
                val tBase = cache.toesBasePosNorm
                for (i in 0 until toesMesh.vertexCount) {
                    val src = i * 6; val dst = i * stride
                    tData[dst] = tBase[src]; tData[dst + 1] = tBase[src + 1]; tData[dst + 2] = tBase[src + 2]
                    tData[dst + 3] = tBase[src + 3]; tData[dst + 4] = tBase[src + 4]; tData[dst + 5] = tBase[src + 5]
                }
                toesMesh.commitVertices()
                val nData = nailsMesh.vertexData
                val nBase = cache.toeNailsBasePosNorm
                val nStart = cache.toeNailStartVert
                for (k in cache.toeNailsSides.indices) {
                    val src = k * 6; val dst = (nStart + k) * stride
                    nData[dst] = nBase[src]; nData[dst + 1] = nBase[src + 1]; nData[dst + 2] = nBase[src + 2]
                    nData[dst + 3] = nBase[src + 3]; nData[dst + 4] = nBase[src + 4]; nData[dst + 5] = nBase[src + 5]
                }
                if (commitNails) nailsMesh.commitVertices()
            }
            return
        }

        val lSol = pairSol.left
        val rSol = pairSol.right
        val footFloorZ = BlossomBodyBuilder.MATTRESS_TOP_Z + 0.012f

        // Precompute constant bone-pair delta-rotation columns once per side outside the ~10k-vertex loop
        val lIdFem0 = if (!lSol.isRestPose) BlossomArmIkRig.rotWorldAxis(lSol.restFemur, lSol.restFemur, 1f, 0f, 0f) else Vec3(1f, 0f, 0f)
        val lIdFem1 = if (!lSol.isRestPose) BlossomArmIkRig.rotWorldAxis(lSol.restFemur, lSol.restFemur, 0f, 1f, 0f) else Vec3(0f, 1f, 0f)
        val lFem0 = if (!lSol.isRestPose) BlossomArmIkRig.rotWorldAxis(lSol.restFemur, lSol.poseFemur, 1f, 0f, 0f) else Vec3(1f, 0f, 0f)
        val lFem1 = if (!lSol.isRestPose) BlossomArmIkRig.rotWorldAxis(lSol.restFemur, lSol.poseFemur, 0f, 1f, 0f) else Vec3(0f, 1f, 0f)
        val lShn0 = if (!lSol.isRestPose) BlossomArmIkRig.rotWorldAxis(lSol.restShin, lSol.poseShin, 1f, 0f, 0f) else Vec3(1f, 0f, 0f)
        val lShn1 = if (!lSol.isRestPose) BlossomArmIkRig.rotWorldAxis(lSol.restShin, lSol.poseShin, 0f, 1f, 0f) else Vec3(0f, 1f, 0f)
        val lFt0 = if (!lSol.isRestPose) BlossomArmIkRig.rotWorldAxis(lSol.restFoot, lSol.poseFoot, 1f, 0f, 0f) else Vec3(1f, 0f, 0f)
        val lFt1 = if (!lSol.isRestPose) BlossomArmIkRig.rotWorldAxis(lSol.restFoot, lSol.poseFoot, 0f, 1f, 0f) else Vec3(0f, 1f, 0f)

        val rIdFem0 = if (!rSol.isRestPose) BlossomArmIkRig.rotWorldAxis(rSol.restFemur, rSol.restFemur, 1f, 0f, 0f) else Vec3(1f, 0f, 0f)
        val rIdFem1 = if (!rSol.isRestPose) BlossomArmIkRig.rotWorldAxis(rSol.restFemur, rSol.restFemur, 0f, 1f, 0f) else Vec3(0f, 1f, 0f)
        val rFem0 = if (!rSol.isRestPose) BlossomArmIkRig.rotWorldAxis(rSol.restFemur, rSol.poseFemur, 1f, 0f, 0f) else Vec3(1f, 0f, 0f)
        val rFem1 = if (!rSol.isRestPose) BlossomArmIkRig.rotWorldAxis(rSol.restFemur, rSol.poseFemur, 0f, 1f, 0f) else Vec3(0f, 1f, 0f)
        val rShn0 = if (!rSol.isRestPose) BlossomArmIkRig.rotWorldAxis(rSol.restShin, rSol.poseShin, 1f, 0f, 0f) else Vec3(1f, 0f, 0f)
        val rShn1 = if (!rSol.isRestPose) BlossomArmIkRig.rotWorldAxis(rSol.restShin, rSol.poseShin, 0f, 1f, 0f) else Vec3(0f, 1f, 0f)
        val rFt0 = if (!rSol.isRestPose) BlossomArmIkRig.rotWorldAxis(rSol.restFoot, rSol.poseFoot, 1f, 0f, 0f) else Vec3(1f, 0f, 0f)
        val rFt1 = if (!rSol.isRestPose) BlossomArmIkRig.rotWorldAxis(rSol.restFoot, rSol.poseFoot, 0f, 1f, 0f) else Vec3(0f, 1f, 0f)

        val lAnkle = FreeAnkle.of(lSol)
        val rAnkle = FreeAnkle.of(rSol)

        val hasContactCompress = pairSol.maxContactCompression > 0.001f
        val needGluteContPose = (effectiveGluteCont || effectiveInferoGlute || effectiveSeamCont || effectiveBilateralGlute) && stageAllowPoseCorr && (!lSol.isRestPose || !rSol.isRestPose)
        val needHipVolPres = useJointVolumePreservation && stageAllowPoseCorr && (!lSol.isRestPose || !rSol.isRestPose)
        val lProxCtx = if (hasProxMedAny || needGluteContPose || needHipVolPres || (hasInfGluteVol && !lSol.isRestPose)) buildProximalMedialSideContext(lSol) else null
        val rProxCtx = if (hasProxMedAny || needGluteContPose || needHipVolPres || (hasInfGluteVol && !rSol.isRestPose)) buildProximalMedialSideContext(rSol) else null
        val bothRestPose = lSol.isRestPose && rSol.isRestPose
        val bV65Dx = if (effectiveDistGluteVol) cache.bodyV66DistGluteVolDx else cache.bodyV65InfGluteVolDx
        val bV65Dy = if (effectiveDistGluteVol) cache.bodyV66DistGluteVolDy else cache.bodyV65InfGluteVolDy
        val bV65Dz = if (effectiveDistGluteVol) cache.bodyV66DistGluteVolDz else cache.bodyV65InfGluteVolDz
        val bV65W = if (effectiveDistGluteVol) cache.bodyV66DistGluteVolW else cache.bodyV65InfGluteVolW

        val lKneeExtDelta = if (!lSol.isRestPose && (effectiveKneeCorrection || useJointVolumePreservation)) {
            val restDot = lSol.restFemur.axisY.dot(lSol.restShin.axisY)
            val poseDot = lSol.poseFemur.axisY.dot(lSol.poseShin.axisY)
            ((poseDot - restDot) / (1f - restDot).coerceAtLeast(0.15f)).coerceIn(-0.6f, 1.0f)
        } else 0f
        val rKneeExtDelta = if (!rSol.isRestPose && (effectiveKneeCorrection || useJointVolumePreservation)) {
            val restDot = rSol.restFemur.axisY.dot(rSol.restShin.axisY)
            val poseDot = rSol.poseFemur.axisY.dot(rSol.poseShin.axisY)
            ((poseDot - restDot) / (1f - restDot).coerceAtLeast(0.15f)).coerceIn(-0.6f, 1.0f)
        } else 0f

        // Every vertex is posed on its own (each writes only its own place), so the loop is shared out over the cores.
        BlossomParallelWorkers.parallelFor(bIdx.size, minChunk = 512) { _, start, end ->
            val tmp6 = FloatArray(6)
            val tmpLeft6 = FloatArray(6)
            val tmpRight6 = FloatArray(6)
            val tmpProx4 = FloatArray(4)
            for (k in start until end) {
                val isLeft = bSides[k] < 0f
                val sol = if (isLeft) lSol else rSol
                val src = k * 6
                val restX = bBase[src]; val restY = bBase[src + 1]; val restZ = bBase[src + 2]
                val nx = bBase[src + 3]; val ny = bBase[src + 4]; val nz = bBase[src + 5]
                val dst = bIdx[k] * stride

                val wHip = bHipW[k]
                val wShin = bShinW[k]
                val wFoot = bFootW[k]
                val v65W = if (hasInfGluteVol) bV65W[k] else 0f
                val useBilateralMidline = effectiveBilateralGlute && abs(restX) < 0.26f && wShin <= 0.001f && wFoot <= 0.001f

                if ((if (useBilateralMidline) (bothRestPose && !hasProxMedVol && v65W <= 1e-4f) else (sol.isRestPose && !hasProxMedVol && v65W <= 1e-4f)) ||
                    (wHip <= 0.0001f && wShin <= 0.0001f && wFoot <= 0.0001f && v65W <= 1e-4f)
                ) {
                    bData[dst] = restX; bData[dst + 1] = restY; bData[dst + 2] = restZ
                    bData[dst + 3] = nx; bData[dst + 4] = ny; bData[dst + 5] = nz
                    continue
                }

                val wHipLegacy = if (anySdfOwnership) cache.bodyIkFullFrontThighHipW[k] else wHip
                val hFem = bHFem[k]
                val v65Dx = if (v65W > 1e-4f) bV65Dx[k] else 0f
                val v65Dy = if (v65W > 1e-4f) bV65Dy[k] else 0f
                val v65Dz = if (v65W > 1e-4f) bV65Dz[k] else 0f

                if (useBilateralMidline) {
                    evaluateInfGluteBilateralSide(
                        restX, restY, restZ, nx, ny, nz, wHip, wHipLegacy, hFem,
                        lSol, lIdFem0, lIdFem1, lFem0, lFem1, lProxCtx, proxFemInf, needGluteContPose, tmpLeft6,
                        useV64CoreSmoothAndGluteCurve = effectiveV64CoreGlute,
                        v65Dx = v65Dx, v65Dy = v65Dy, v65Dz = v65Dz, v65VolW = v65W, infGluteVolStr = infGluteVolStr,
                        useDistributedGlutealVolume = effectiveDistGluteVol
                    )
                    evaluateInfGluteBilateralSide(
                        restX, restY, restZ, nx, ny, nz, wHip, wHipLegacy, hFem,
                        rSol, rIdFem0, rIdFem1, rFem0, rFem1, rProxCtx, proxFemInf, needGluteContPose, tmpRight6,
                        useV64CoreSmoothAndGluteCurve = effectiveV64CoreGlute,
                        v65Dx = v65Dx, v65Dy = v65Dy, v65Dz = v65Dz, v65VolW = v65W, infGluteVolStr = infGluteVolStr,
                        useDistributedGlutealVolume = effectiveDistGluteVol
                    )
                    val sideBlend = smoothStep(-0.26f, 0.26f, restX)
                    val invSide = 1f - sideBlend
                    tmp6[0] = tmpLeft6[0] * invSide + tmpRight6[0] * sideBlend
                    tmp6[1] = tmpLeft6[1] * invSide + tmpRight6[1] * sideBlend
                    tmp6[2] = tmpLeft6[2] * invSide + tmpRight6[2] * sideBlend
                    tmp6[3] = tmpLeft6[3] * invSide + tmpRight6[3] * sideBlend
                    tmp6[4] = tmpLeft6[4] * invSide + tmpRight6[4] * sideBlend
                    tmp6[5] = tmpLeft6[5] * invSide + tmpRight6[5] * sideBlend

                    val oppProx = if (isLeft) {
                        smoothStep(1.62f, 1.18f, abs(rSol.knee.x))
                    } else {
                        smoothStep(1.62f, 1.18f, abs(lSol.knee.x))
                    }
                    applyFullFrontThighModifiers(
                        restZ = restZ, wHip = wHip, hFem = hFem, sol = sol,
                        hasContactCompress = hasContactCompress, stationU = stationU,
                        useFullFrontThigh = useFullFrontThigh, stageMask = effectiveStageMask,
                        inOut6 = tmp6, useGlutealFemoralContinuity = true,
                        midlineWallScale = smoothStep(0.06f, 0.24f, abs(restX)),
                        oppLegMidlineProximity = oppProx
                    )
                    val nLenB = sqrt(tmp6[3] * tmp6[3] + tmp6[4] * tmp6[4] + tmp6[5] * tmp6[5]).coerceAtLeast(1e-5f)
                    bData[dst] = tmp6[0]; bData[dst + 1] = tmp6[1]; bData[dst + 2] = tmp6[2]
                    bData[dst + 3] = tmp6[3] / nLenB; bData[dst + 4] = tmp6[4] / nLenB; bData[dst + 5] = tmp6[5] / nLenB
                    continue
                }

                val sdfBoost = (wHip - wHipLegacy).coerceAtLeast(0f)
                val proxCtx = if (isLeft) lProxCtx else rProxCtx
                val wHipEff = if (proxCtx != null && proxFemInf > 1e-4f && wFoot < 0.05f && !sol.isRestPose) {
                    evaluateEffectiveProximalHipWeight(restX, restY, restZ, wHip, hFem, proxCtx, proxFemInf, sdfBoost)
                } else {
                    wHip
                }

                val restVolStr = effectiveDistributedRestVolStrength(infGluteVolStr, effectiveDistGluteVol, proxCtx)
                var x = restX + v65Dx * restVolStr
                var y = restY + v65Dy * restVolStr
                var z = restZ + v65Dz * restVolStr
                var proxCommonMask = 0f
                var postRestDx = 0f; var postRestDy = 0f; var postRestDz = 0f
                val sideProxMedStr = if ((effectiveGluteCont || effectiveInferoGlute || effectiveSeamCont || effectiveBilateralGlute) && proxCtx != null && proxCtx.hipExtension > 1e-4f && proxCtx.adductCurve > 0.35f) {
                    proxMedStr * (1f - 0.65f * proxCtx.hipExtension * smoothStep(0.35f, 0.95f, proxCtx.adductCurve))
                } else {
                    proxMedStr
                }
                if (proxCtx != null && sideProxMedStr > 1e-4f && wFoot < 0.05f &&
                    evaluateProximalMedialRestDelta(restX, restY, restZ, wHipLegacy, hFem, proxCtx, sideProxMedStr, proxSupReach, tmpProx4, sdfBoost)
                ) {
                    val localFollowFrac = if (restFollowFrac > 1e-4f && !sol.isRestPose) {
                        0.65f * computeEffectiveSuperiorReach(restY, restZ, proxSupReach) * (1f - smoothStep(0.26f, 0.40f, hFem))
                    } else {
                        0f
                    }
                    if (localFollowFrac > 1e-4f) {
                        val preFrac = 1f - localFollowFrac
                        x += tmpProx4[0] * preFrac
                        y += tmpProx4[1] * preFrac
                        z += tmpProx4[2] * preFrac
                        postRestDx = tmpProx4[0] * localFollowFrac
                        postRestDy = tmpProx4[1] * localFollowFrac
                        postRestDz = tmpProx4[2] * localFollowFrac
                    } else {
                        x += tmpProx4[0]
                        y += tmpProx4[1]
                        z += tmpProx4[2]
                    }
                    proxCommonMask = tmpProx4[3]
                }

                var outPx: Float
                var outPy: Float
                var outPz: Float
                var outNx: Float
                var outNy: Float
                var outNz: Float

                if (sol.isRestPose) {
                    outPx = x; outPy = y; outPz = z
                    outNx = nx; outNy = ny; outNz = nz
                } else if (wShin >= 0.999f && (if (isLeft) lAnkle else rAnkle)?.turn(x, y, z, nx, ny, nz, tmp6) == true) {
                    // A free pose's ankle, heel and foot: turned on the shin, then carried by it.
                    BlossomArmIkRig.transformPointAndNormalBetweenFrames(sol.restShin, sol.poseShin, tmp6[0], tmp6[1], tmp6[2], tmp6[3], tmp6[4], tmp6[5], tmp6)
                    outPx = tmp6[0]; outPy = tmp6[1]; outPz = tmp6[2]
                    outNx = tmp6[3]; outNy = tmp6[4]; outNz = tmp6[5]
                } else if (wFoot >= 0.999f) {
                    // Pure foot/heel region: rigid cushion-grounded foot transform
                    BlossomArmIkRig.transformPointAndNormalBetweenFrames(sol.restFoot, sol.poseFoot, x, y, z, nx, ny, nz, tmp6)
                    if (sol.toesTucked) tuckForefoot(sol.poseFoot, tmp6)
                    outPx = tmp6[0]; outPy = tmp6[1]; outPz = tmp6[2]
                    outNx = tmp6[3]; outNy = tmp6[4]; outNz = tmp6[5]
                } else if (wShin <= 0.001f && wFoot <= 0.001f) {
                    // Pelvis -> Hip -> Femur region (preserves 3D pelvic collar & Seam D at wHip == 0!):
                    // Use spherical volume-preserving joint rotation around the authored hip pivot so
                    // the inner-thigh / groin transition never collapses or folds under deep adduction.
                    if (wHipEff >= 0.999f) {
                        BlossomArmIkRig.transformPointAndNormalBetweenFrames(sol.restFemur, sol.poseFemur, x, y, z, nx, ny, nz, tmp6)
                        outPx = tmp6[0]; outPy = tmp6[1]; outPz = tmp6[2]
                        outNx = tmp6[3]; outNy = tmp6[4]; outNz = tmp6[5]
                    } else {
                        val id0 = if (isLeft) lIdFem0 else rIdFem0
                        val id1 = if (isLeft) lIdFem1 else rIdFem1
                        val fem0 = if (isLeft) lFem0 else rFem0
                        val fem1 = if (isLeft) lFem1 else rFem1
                        blendHip(sol, x, y, z, nx, ny, nz, id0, id1, fem0, fem1, wHipEff, tmp6)
                        outPx = tmp6[0]; outPy = tmp6[1]; outPz = tmp6[2]
                        outNx = tmp6[3]; outNy = tmp6[4]; outNz = tmp6[5]
                    }
                } else if (wFoot <= 0.001f) {
                    // Knee transition & shin region: volume-preserving joint blend around knee pivot!
                    if (wShin >= 0.999f) {
                        BlossomArmIkRig.transformPointAndNormalBetweenFrames(sol.restShin, sol.poseShin, x, y, z, nx, ny, nz, tmp6)
                    } else {
                        val fem0 = if (isLeft) lFem0 else rFem0
                        val fem1 = if (isLeft) lFem1 else rFem1
                        val shn0 = if (isLeft) lShn0 else rShn0
                        val shn1 = if (isLeft) lShn1 else rShn1
                        BlossomArmIkRig.applyBlendedJointTransformPrecomputed(
                            x, y, z, nx, ny, nz,
                            sol.restShin.origin.x, sol.restShin.origin.y, sol.restShin.origin.z,
                            sol.knee.x, sol.knee.y, sol.knee.z,
                            fem0.x, fem0.y, fem0.z, shn0.x, shn0.y, shn0.z,
                            fem1.x, fem1.y, fem1.z, shn1.x, shn1.y, shn1.z,
                            wShin, tmp6
                        )
                    }
                    if (wHipEff >= 0.999f) {
                        outPx = tmp6[0]; outPy = tmp6[1]; outPz = tmp6[2]
                        outNx = tmp6[3]; outNy = tmp6[4]; outNz = tmp6[5]
                    } else {
                        outPx = x + (tmp6[0] - x) * wHipEff
                        outPy = y + (tmp6[1] - y) * wHipEff
                        outPz = z + (tmp6[2] - z) * wHipEff
                        outNx = nx + (tmp6[3] - nx) * wHipEff
                        outNy = ny + (tmp6[4] - ny) * wHipEff
                        outNz = nz + (tmp6[5] - nz) * wHipEff
                    }
                } else {
                    // Ankle transition region: volume-preserving blend between shin & grounded foot around ankle!
                    val shn0 = if (isLeft) lShn0 else rShn0
                    val shn1 = if (isLeft) lShn1 else rShn1
                    val ft0 = if (isLeft) lFt0 else rFt0
                    val ft1 = if (isLeft) lFt1 else rFt1
                    BlossomArmIkRig.applyBlendedJointTransformPrecomputed(
                        x, y, z, nx, ny, nz,
                        sol.restFoot.origin.x, sol.restFoot.origin.y, sol.restFoot.origin.z,
                        sol.ankle.x, sol.ankle.y, sol.ankle.z,
                        shn0.x, shn0.y, shn0.z, ft0.x, ft0.y, ft0.z,
                        shn1.x, shn1.y, shn1.z, ft1.x, ft1.y, ft1.z,
                        wFoot, tmp6
                    )
                    outPx = tmp6[0]; outPy = tmp6[1]; outPz = tmp6[2]
                    outNx = tmp6[3]; outNy = tmp6[4]; outNz = tmp6[5]
                }

                // Rotate superior-reach portion of Component 1 rigidly with posed femur frame so corrective
                // volume tracks femur orientation even where base pelvic weighting (1 - wHip) is high.
                if (postRestDx != 0f || postRestDy != 0f || postRestDz != 0f) {
                    val localD = sol.restFemur.worldToLocalDir(postRestDx, postRestDy, postRestDz)
                    val posedD = sol.poseFemur.localToWorldDir(localD.x, localD.y, localD.z)
                    outPx += posedD.x
                    outPy += posedD.y
                    outPz += posedD.z
                }

                // Component 2 (v53.0–v56.0): Pose-dependent adduction + flexion volume-preserving radial
                // expansion recovering medial cross-sectional radius lost to (1 - wHipEff) lag.
                // Runs BEFORE collision/midline/envelope/mattress guards so zero interpenetration occurs.
                if (proxCtx != null && proxCommonMask > 1e-5f && (proxCtx.adductCurve > 1e-4f || (proxSupReach > 1e-4f && proxCtx.flexExcursion > 1e-4f))) {
                    tmp6[0] = outPx; tmp6[1] = outPy; tmp6[2] = outPz
                    applyProximalMedialPoseDelta(restY, restZ, wHipLegacy, wHipEff, hFem, proxCommonMask, proxCtx, sideProxMedStr, proxSupReach, tmp6)
                    outPx = tmp6[0]; outPy = tmp6[1]; outPz = tmp6[2]
                }

                // v60.0–v64.0 Gluteal-femoral, inferomedial, pelvic-seam, inferior-gluteal & v64 curvature pose coupling
                if (needGluteContPose && proxCtx != null && wFoot < 0.05f && !sol.isRestPose) {
                    tmp6[0] = outPx; tmp6[1] = outPy; tmp6[2] = outPz
                    when {
                        effectiveV64CoreGlute -> applyV64InferiorGlutealCurvaturePoseDelta(restX, restY, restZ, wHipEff, sol.side, proxCtx, tmp6)
                        effectiveInfGluteReconcile -> applyInferiorGlutealReconcilePoseDelta(restX, restY, restZ, wHipEff, sol.side, proxCtx, tmp6)
                        effectiveSeamCont -> applyPelvicSeamContinuityPoseDelta(restX, restY, restZ, wHipEff, sol.side, proxCtx, tmp6)
                        effectiveInferoGlute -> applyInferomedialGlutealPoseDelta(restX, restY, restZ, wHipEff, sol.side, proxCtx, tmp6)
                        else -> applyGlutealFemoralContinuityPoseDelta(restX, restY, restZ, wHipEff, sol.side, proxCtx, tmp6)
                    }
                    outPx = tmp6[0]; outPy = tmp6[1]; outPz = tmp6[2]
                }

                // v65.0/v66.0 Dynamic hip-coupled inferomedial/distributed gluteal volumetric soft-tissue continuity
                if (hasInfGluteVol && proxCtx != null && wFoot < 0.05f && !sol.isRestPose) {
                    if (effectiveDistGluteVol) {
                        tmp6[0] = outPx; tmp6[1] = outPy; tmp6[2] = outPz
                        applyV66DistributedGlutealPoseDelta(restX, restY, restZ, v65W, wHipEff, sol.side, infGluteVolStr, proxCtx, tmp6)
                        outPx = tmp6[0]; outPy = tmp6[1]; outPz = tmp6[2]
                    } else if (v65W > 1e-4f) {
                        tmp6[0] = outPx; tmp6[1] = outPy; tmp6[2] = outPz
                        applyV65InferomedialGlutealVolumePoseDelta(restX, restY, restZ, v65W, wHipEff, sol.side, infGluteVolStr, proxCtx, tmp6)
                        outPx = tmp6[0]; outPy = tmp6[1]; outPz = tmp6[2]
                    }
                }

                // v64.0 Localized hip & knee joint volume preservation + patellar glide (strictly zero at rest)
                if (stageAllowPoseCorr && !sol.isRestPose && wFoot < 0.05f) {
                    if (needHipVolPres && proxCtx != null && wShin <= 0.005f && wHipEff in 0.02f..0.98f) {
                        tmp6[0] = outPx; tmp6[1] = outPy; tmp6[2] = outPz
                        tmp6[3] = outNx; tmp6[4] = outNy; tmp6[5] = outNz
                        applyV64HipVolumePreservation(wHipEff, restY, restZ, proxCtx, tmp6)
                        outPx = tmp6[0]; outPy = tmp6[1]; outPz = tmp6[2]
                    }
                    if ((effectiveKneeCorrection || useJointVolumePreservation) && wShin in 0.005f..0.995f) {
                        val sideKneeDelta = if (isLeft) lKneeExtDelta else rKneeExtDelta
                        if (abs(sideKneeDelta) > 1e-4f) {
                            val kf = if (bKneeFront.isNotEmpty()) bKneeFront[k] else 0.5f
                            tmp6[0] = outPx; tmp6[1] = outPy; tmp6[2] = outPz
                            applyV64KneeCorrectionAndVolume(wShin, kf, sol, sideKneeDelta, useJointVolumePreservation, tmp6)
                            outPx = tmp6[0]; outPy = tmp6[1]; outPz = tmp6[2]
                        }
                    }
                }

                // Shared post-rotation modifiers (contact compression, midline cushion, anterior envelope, mattress clamp)
                if (wFoot < 0.05f && (!sol.isRestPose || proxCommonMask > 1e-5f || v65W > 1e-4f)) {
                    tmp6[0] = outPx; tmp6[1] = outPy; tmp6[2] = outPz
                    tmp6[3] = outNx; tmp6[4] = outNy; tmp6[5] = outNz
                    val oppProx = if (isLeft) {
                        smoothStep(1.62f, 1.18f, abs(rSol.knee.x))
                    } else {
                        smoothStep(1.62f, 1.18f, abs(lSol.knee.x))
                    }
                    applyFullFrontThighModifiers(
                        restZ = restZ, wHip = wHipEff, hFem = hFem, sol = sol,
                        hasContactCompress = hasContactCompress, stationU = stationU,
                        useFullFrontThigh = useFullFrontThigh, stageMask = effectiveStageMask, inOut6 = tmp6,
                        useGlutealFemoralContinuity = effectiveGluteCont || effectiveInferoGlute || effectiveSeamCont || effectiveBilateralGlute || hasInfGluteVol,
                        midlineWallScale = if (effectiveBilateralGlute || hasInfGluteVol) smoothStep(0.06f, 0.24f, abs(restX)) else 1f,
                        oppLegMidlineProximity = oppProx
                    )
                    outPx = tmp6[0]; outPy = tmp6[1]; outPz = tmp6[2]
                    outNx = tmp6[3]; outNy = tmp6[4]; outNz = tmp6[5]
                }

                if (sol.isAllFours && wShin < 1f && wFoot == 0f) {
                    tmp6[1] = outPy; tmp6[2] = outPz
                    tmp6[4] = outNy; tmp6[5] = outNz
                    recenterThigh(sol, wShin, tmp6)
                    outPy = tmp6[1]; outPz = tmp6[2]
                    outNy = tmp6[4]; outNz = tmp6[5]
                }

                var finalZ = outPz
                if (sol.isAllFours) {
                    if ((effectiveStageMask and STAGE_MATTRESS) != 0 && (wShin > 0.04f || wFoot > 0.04f || hFem > 0.76f)) {
                        val freeGround = sol.free?.ground
                        if (freeGround != null && !freeGround.isAllFours) {
                            // Off all fours: pushed along the ground's up ([liftOffGround]).
                            val q = liftOffGround(sol.free, outPx, outPy, finalZ, 0.006f)
                            outPx = q[0]; outPy = q[1]; finalZ = q[2]
                        } else {
                            val tableLimitZ = (sol.free?.back?.tableZ(outPx, outPy) ?: BlossomBodyBuilder.allFoursTableSurfaceZ(outPy)) - 0.006f
                            if (finalZ > tableLimitZ) {
                                finalZ = tableLimitZ
                            }
                        }
                    }
                } else if ((effectiveStageMask and STAGE_MATTRESS) != 0 && y < -3.40f && finalZ < footFloorZ) {
                    finalZ = footFloorZ
                }

                val nLen = sqrt(outNx * outNx + outNy * outNy + outNz * outNz).coerceAtLeast(1e-5f)
                bData[dst] = outPx; bData[dst + 1] = outPy; bData[dst + 2] = finalZ
                bData[dst + 3] = outNx / nLen; bData[dst + 4] = outNy / nLen; bData[dst + 5] = outNz / nLen
            }
        }

        if (!deferPatchSeamLock && (effectiveStageMask and STAGE_GEOM_NORMALS) != 0 &&
            ((useFullFrontThigh && (!lSol.isRestPose || !rSol.isRestPose)) || hasProxMedVol || hasInfGluteVol || (effectiveKneeCorrection && (!lSol.isRestPose || !rSol.isRestPose)))
        ) {
            applyPelvicThighGeometricNormals(
                bodyMesh = bodyMesh, cache = cache,
                poseStrength = if (!lSol.isRestPose || !rSol.isRestPose) 1f else 0f,
                proximalMedialVolumeStrength = proxMedStr, proximalMedialSuperiorReach = proxSupReach,
                proximalMedialFemoralInfluence = proxFemInf, useSdfThighOwnership = effectiveSdfOwnership,
                useCleanSdfThighRing = effectiveCleanSdf, useGlutealFemoralContinuity = effectiveGluteCont,
                useInferomedialGlutealCoupling = effectiveInferoGlute, usePelvicSeamContinuity = effectiveSeamCont,
                useInferiorGlutealReconcile = effectiveInfGluteReconcile,
                useCoreMaskSmoothAndGluteCurve = effectiveV64CoreGlute,
                useKneeDeformationCorrection = effectiveKneeCorrection,
                inferomedialGlutealVolumeStrength = infGluteVolStr,
                useDistributedGlutealVolume = effectiveDistGluteVol
            )
        }
        if (commitBody) bodyMesh.commitVertices()

        if ((useFullFrontThigh || hasInfGluteVol) && vulvaPatchMesh != null && vulvaPatchCache != null && vulvaPatchCache.hasPosedRestSnapshot) {
            applyFullFrontThighToVulvaPatch(
                vulvaPatchMesh = vulvaPatchMesh, cache = vulvaPatchCache, pairSol = pairSol,
                stageMask = effectiveStageMask,
                commitPatch = deferPatchSeamLock.not() && (bodyMesh.vertexCount <= 0 || diagDeformStage != DEFORM_STAGE_FINAL),
                proximalMedialVolumeStrength = proxMedStr, proximalMedialSuperiorReach = proxSupReach,
                proximalMedialFemoralInfluence = proxFemInf, useSdfThighOwnership = effectiveSdfOwnership,
                useCleanSdfThighRing = effectiveCleanSdf, useGlutealFemoralContinuity = effectiveGluteCont,
                useInferomedialGlutealCoupling = effectiveInferoGlute, usePelvicSeamContinuity = effectiveSeamCont,
                useInferiorGlutealReconcile = effectiveInfGluteReconcile,
                useCoreMaskSmoothAndGluteCurve = effectiveV64CoreGlute,
                useJointVolumePreservation = useJointVolumePreservation,
                inferomedialGlutealVolumeStrength = infGluteVolStr,
                useDistributedGlutealVolume = effectiveDistGluteVol,
                diagDeformStage = diagDeformStage
            )
            if (!deferPatchSeamLock && diagDeformStage == DEFORM_STAGE_FINAL) {
                reconstructVulvaPatchSeamFromDeformedBody(
                    bodyMesh = bodyMesh, vulvaPatchMesh = vulvaPatchMesh, cache = vulvaPatchCache,
                    seamSmoothActive = true, commitPatch = true,
                    useInferomedialGlutealCoupling = effectiveInferoGlute,
                    usePelvicSeamContinuity = effectiveSeamCont,
                    useInferiorGlutealReconcile = effectiveInfGluteReconcile,
                    useCoreMaskSmoothAndGluteCurve = effectiveV64CoreGlute,
                    inferomedialGlutealVolumeStrength = infGluteVolStr,
                    useDistributedGlutealVolume = effectiveDistGluteVol
                )
            }
        }

        if (!includeToesAndNails) return

        val leftTw = leftToeWiggle.coerceIn(-1f, 1f)
        val rightTw = rightToeWiggle.coerceIn(-1f, 1f)
        val hasToeWiggle = abs(leftTw) > 1e-4f || abs(rightTw) > 1e-4f
        val toeFloorZ = BlossomBodyBuilder.MATTRESS_TOP_Z + 0.014f

        val tmp6 = FloatArray(6)
        // Drive toes from the EXACT SAME solved foot frame, with anatomical toe scrunch/curl layered cleanly!
        val tData = toesMesh.vertexData
        val tBase = cache.toesBasePosNorm
        val tSides = cache.toesSides
        for (i in 0 until toesMesh.vertexCount) {
            val side = tSides[i]
            val sol = if (side < 0f) lSol else rSol
            val src = i * 6
            var x = tBase[src]; var y = tBase[src + 1]; var z = tBase[src + 2]
            var nx = tBase[src + 3]; var ny = tBase[src + 4]; var nz = tBase[src + 5]

            if (hasToeWiggle) {
                val tw = if (side < 0f) leftTw else rightTw
                if (abs(tw) > 1e-4f) {
                    BlossomSdfBodyBuilder.applyToeScrunchOrWiggle(
                        x, y, z, nx, ny, nz, side, tw, toeFloorZ, tmp6
                    )
                    x = tmp6[0]; y = tmp6[1]; z = tmp6[2]
                    nx = tmp6[3]; ny = tmp6[4]; nz = tmp6[5]
                }
            }

            val dst = i * stride
            if (sol.isRestPose || sol.poseFoot === sol.restFoot) {
                tData[dst] = x; tData[dst + 1] = y; tData[dst + 2] = z
                tData[dst + 3] = nx; tData[dst + 4] = ny; tData[dst + 5] = nz
            } else {
                BlossomArmIkRig.transformPointAndNormalBetweenFrames(sol.restFoot, sol.poseFoot, x, y, z, nx, ny, nz, tmp6)
                if (sol.toesTucked) tuckForefoot(sol.poseFoot, tmp6)
                val wnx = tmp6[3]; val wny = tmp6[4]; val wnz = tmp6[5]
                val nLen = sqrt(wnx * wnx + wny * wny + wnz * wnz).coerceAtLeast(1e-5f)
                val tg = sol.free?.ground
                if (tg != null && !tg.isAllFours) {
                    val q = liftOffGround(sol.free, tmp6[0], tmp6[1], tmp6[2], 0.008f)
                    tmp6[0] = q[0]; tmp6[1] = q[1]; tmp6[2] = q[2]
                }
                tData[dst] = tmp6[0]
                tData[dst + 1] = tmp6[1]
                tData[dst + 2] = if (tg != null && !tg.isAllFours) tmp6[2] else if (sol.isAllFours) {
                    min(tmp6[2], (sol.free?.back?.tableZ(tmp6[0], tmp6[1]) ?: BlossomBodyBuilder.allFoursTableSurfaceZ(tmp6[1])) - 0.008f)
                } else {
                    max(tmp6[2], toeFloorZ)
                }
                tData[dst + 3] = wnx / nLen
                tData[dst + 4] = wny / nLen
                tData[dst + 5] = wnz / nLen
            }
        }
        toesMesh.commitVertices()

        // Drive toenails from the EXACT SAME solved foot frame & toe scrunch transform!
        val nData = nailsMesh.vertexData
        val nBase = cache.toeNailsBasePosNorm
        val nSides = cache.toeNailsSides
        val nStart = cache.toeNailStartVert
        for (k in nSides.indices) {
            val side = nSides[k]
            val sol = if (side < 0f) lSol else rSol
            val src = k * 6
            var x = nBase[src]; var y = nBase[src + 1]; var z = nBase[src + 2]
            var nx = nBase[src + 3]; var ny = nBase[src + 4]; var nz = nBase[src + 5]

            if (hasToeWiggle) {
                val tw = if (side < 0f) leftTw else rightTw
                if (abs(tw) > 1e-4f) {
                    BlossomSdfBodyBuilder.applyToeScrunchOrWiggle(
                        x, y, z, nx, ny, nz, side, tw, toeFloorZ + 0.004f, tmp6
                    )
                    x = tmp6[0]; y = tmp6[1]; z = tmp6[2]
                    nx = tmp6[3]; ny = tmp6[4]; nz = tmp6[5]
                }
            }

            val dst = (nStart + k) * stride
            if (sol.isRestPose || sol.poseFoot === sol.restFoot) {
                nData[dst] = x; nData[dst + 1] = y; nData[dst + 2] = z
                nData[dst + 3] = nx; nData[dst + 4] = ny; nData[dst + 5] = nz
            } else {
                BlossomArmIkRig.transformPointAndNormalBetweenFrames(sol.restFoot, sol.poseFoot, x, y, z, nx, ny, nz, tmp6)
                if (sol.toesTucked) tuckForefoot(sol.poseFoot, tmp6)
                val wnx = tmp6[3]; val wny = tmp6[4]; val wnz = tmp6[5]
                val nLen = sqrt(wnx * wnx + wny * wny + wnz * wnz).coerceAtLeast(1e-5f)
                val ng = sol.free?.ground
                if (ng != null && !ng.isAllFours) {
                    val q = liftOffGround(sol.free, tmp6[0], tmp6[1], tmp6[2], 0.005f)
                    tmp6[0] = q[0]; tmp6[1] = q[1]; tmp6[2] = q[2]
                }
                nData[dst] = tmp6[0]
                nData[dst + 1] = tmp6[1]
                nData[dst + 2] = if (ng != null && !ng.isAllFours) tmp6[2] else if (sol.isAllFours) {
                    min(tmp6[2], (sol.free?.back?.tableZ(tmp6[0], tmp6[1]) ?: BlossomBodyBuilder.allFoursTableSurfaceZ(tmp6[1])) - 0.005f)
                } else {
                    max(tmp6[2], toeFloorZ + 0.004f)
                }
                nData[dst + 3] = wnx / nLen
                nData[dst + 4] = wny / nLen
                nData[dst + 5] = wnz / nLen
            }
        }
        if (commitNails) {
            nailsMesh.commitVertices()
        }
    }

    /**
     * Restores `blossomVulvaPatchMesh` vertex positions & normals bit-identically from the cached
     * rest-pelvis snapshot when `betaRealismFullFrontThigh` is toggled OFF.
     */
    fun restoreVulvaPatchFromRestSnapshot(
        vulvaPatchMesh: DynamicGlMesh,
        cache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache
    ) {
        if (!cache.hasPosedRestSnapshot) return
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val pData = vulvaPatchMesh.vertexData
        val snap = cache.posedRestPosNorm
        for (i in 0 until cache.count) {
            val src = i * 6
            val dst = i * stride
            pData[dst] = snap[src]
            pData[dst + 1] = snap[src + 1]
            pData[dst + 2] = snap[src + 2]
            pData[dst + 3] = snap[src + 3]
            pData[dst + 4] = snap[src + 4]
            pData[dst + 5] = snap[src + 5]
        }
        cache.raiseTurned = false
        vulvaPatchMesh.commitVertices()
    }

    /**
     * v58.0–v60.0 Populates real diagnostic scalar visualization values into `aMat.w` (pigment slot)
     * across `bodyMesh` and `vulvaPatchMesh` (and optional component meshes in Mesh Parts mode).
     * Zero CPU/memory overhead when diagnostics are OFF; topology caches are built lazily on first use.
     */
    internal fun writeDiagnosticOverlayPigments(
        bodyMesh: DynamicGlMesh,
        legCache: BlossomSdfBodyBuilder.LegSkinCache,
        vulvaPatchMesh: DynamicGlMesh,
        patchCache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache,
        diagMode: Int,
        useFullFrontThigh: Boolean,
        useUpperThighPivot: Boolean,
        useSdfThighOwnership: Boolean,
        useCleanSdfThighRing: Boolean,
        proximalMedialFemoralInfluence: Float,
        pairSol: LegPairIkSolution?,
        useGlutealFemoralContinuity: Boolean = false,
        useInferomedialGlutealCoupling: Boolean = false,
        usePelvicSeamContinuity: Boolean = false,
        useInferiorGlutealReconcile: Boolean = false,
        useCoreMaskSmoothAndGluteCurve: Boolean = false,
        betaShortPerineum: Boolean = false,
        betaPerinealProportion: Boolean = false
    ) {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData
        val bCount = bodyMesh.vertexCount
        val pData = vulvaPatchMesh.vertexData
        val pCount = vulvaPatchMesh.vertexCount

        val bIdx = legCache.bodyVertIndices
        val bBase = legCache.bodyBasePosNorm
        val bSides = legCache.bodySides
        val bFootW = legCache.bodyIkFootW
        val effectiveV64CoreGlute = useFullFrontThigh && useCoreMaskSmoothAndGluteCurve && legCache.bodyIkV64RefinedHipW.isNotEmpty()
        val effectiveInfGluteReconcile = useFullFrontThigh && !effectiveV64CoreGlute && useInferiorGlutealReconcile && legCache.bodyIkInfGluteReconcileHipW.isNotEmpty()
        val effectiveBilateralGlute = effectiveV64CoreGlute || effectiveInfGluteReconcile
        val effectiveSeamCont = useFullFrontThigh && !effectiveBilateralGlute && usePelvicSeamContinuity && legCache.bodyIkPelvicSeamContHipW.isNotEmpty()
        val effectiveInferoGlute = useFullFrontThigh && !effectiveBilateralGlute && !effectiveSeamCont && useInferomedialGlutealCoupling && legCache.bodyIkInferomedialGluteHipW.isNotEmpty()
        val effectiveGluteCont = useFullFrontThigh && !effectiveBilateralGlute && !effectiveSeamCont && !effectiveInferoGlute && useGlutealFemoralContinuity && legCache.bodyIkGluteContinuityHipW.isNotEmpty()
        val effectiveCleanSdf = useFullFrontThigh && !effectiveBilateralGlute && !effectiveSeamCont && !effectiveInferoGlute && !effectiveGluteCont && useCleanSdfThighRing && legCache.bodyIkCleanSdfOwnershipHipW.isNotEmpty()
        val effectiveSdf = useFullFrontThigh && !effectiveBilateralGlute && !effectiveSeamCont && !effectiveInferoGlute && !effectiveGluteCont && !effectiveCleanSdf && useSdfThighOwnership && legCache.bodyIkSdfThighOwnershipHipW.isNotEmpty()
        val anySdf = effectiveBilateralGlute || effectiveSeamCont || effectiveInferoGlute || effectiveGluteCont || effectiveCleanSdf || effectiveSdf
        val proxFemInf = proximalMedialFemoralInfluence.coerceIn(0f, 1f)
        val needLiveProxFem = diagMode == DIAG_MODE_EFFECTIVE_W && proxFemInf > 1e-4f && pairSol != null &&
            (!pairSol.left.isRestPose || !pairSol.right.isRestPose)
        val lProxCtx = if (needLiveProxFem) buildProximalMedialSideContext(pairSol!!.left) else null
        val rProxCtx = if (needLiveProxFem) buildProximalMedialSideContext(pairSol!!.right) else null

        val topo = getOrBuildDiagTopologyCache(bodyMesh, legCache, vulvaPatchMesh, patchCache)

        when (diagMode) {
            DIAG_MODE_RAW_SDF -> {
                // Full pelvic coverage (zero legCache straddle artifacts!)
                val fullRaw = topo.bodyFullRawSdf
                for (i in 0 until bCount) bData[i * stride + 9] = fullRaw[i].coerceIn(0f, 1f)
                val rawP = patchCache.rawSdfOwnershipW
                if (patchCache.hasOwnershipCache && rawP.size >= pCount) {
                    for (i in 0 until pCount) pData[i * stride + 9] = rawP[i].coerceIn(0f, 1f)
                } else {
                    for (i in 0 until pCount) pData[i * stride + 9] = 0f
                }
            }
            DIAG_MODE_PELVIC_CORE_MASK -> {
                // Full pelvic coverage (eliminates false rainbow slivers where non-legCache vertices defaulted to 1.0!)
                val fullCore = when {
                    effectiveV64CoreGlute -> topo.bodyFullCoreV64
                    effectiveInfGluteReconcile -> topo.bodyFullCoreV63
                    effectiveSeamCont -> topo.bodyFullCoreV62
                    effectiveInferoGlute -> topo.bodyFullCoreV61
                    effectiveGluteCont -> topo.bodyFullCoreV60
                    else -> topo.bodyFullCoreV58
                }
                for (i in 0 until bCount) bData[i * stride + 9] = fullCore[i].coerceIn(0f, 1f)
                val coreP = when {
                    effectiveV64CoreGlute -> patchCache.v64RefinedCoreProtW
                    effectiveInfGluteReconcile -> patchCache.infGluteReconcileCoreProtW
                    effectiveSeamCont -> patchCache.pelvicSeamContCoreProtW
                    effectiveInferoGlute -> patchCache.inferomedialCoreProtW
                    effectiveGluteCont -> patchCache.gluteContinuityCoreProtW
                    else -> patchCache.pelvicCoreProtectionW
                }
                if (patchCache.hasOwnershipCache && coreP.size >= pCount) {
                    for (i in 0 until pCount) pData[i * stride + 9] = coreP[i].coerceIn(0f, 1f)
                } else {
                    for (i in 0 until pCount) pData[i * stride + 9] = 1f
                }
            }
            DIAG_MODE_DISPLACEMENT -> {
                for (i in 0 until bCount) bData[i * stride + 9] = 0f
                val invScale = 1f / 0.85f
                for (k in bIdx.indices) {
                    val dst = bIdx[k] * stride
                    val src = k * 6
                    val dx = bData[dst] - bBase[src]
                    val dy = bData[dst + 1] - bBase[src + 1]
                    val dz = bData[dst + 2] - bBase[src + 2]
                    val disp = sqrt(dx * dx + dy * dy + dz * dz) * invScale
                    bData[dst + 9] = disp.coerceIn(0f, 1f)
                }
                val snap = patchCache.posedRestPosNorm
                val hasSnap = patchCache.hasPosedRestSnapshot && snap.size >= pCount * 6
                for (i in 0 until pCount) {
                    val dst = i * stride
                    if (hasSnap) {
                        val dx = pData[dst] - snap[i * 6]
                        val dy = pData[dst + 1] - snap[i * 6 + 1]
                        val dz = pData[dst + 2] - snap[i * 6 + 2]
                        pData[dst + 9] = (sqrt(dx * dx + dy * dy + dz * dz) * invScale).coerceIn(0f, 1f)
                    } else {
                        pData[dst + 9] = 0f
                    }
                }
            }
            DIAG_MODE_MESH_PARTS -> {
                // Categorical mesh-component IDs (body = 0.08 cool steel-blue, vulvaPatch = 0.88 vibrant coral-orange)
                for (i in 0 until bCount) bData[i * stride + 9] = 0.08f
                for (i in 0 until pCount) pData[i * stride + 9] = 0.88f
            }
            DIAG_MODE_EDGE_STRAIN -> {
                // Real deformed-vs-rest edge stretch ratio: 0.5 = 1.0x (green), <0.5 compression (cyan/blue), >0.5 stretch (yellow/red)
                fun writeEdgeStrain(meshData: FloatArray, vCount: Int, ea: IntArray, eb: IntArray, restLen: FloatArray) {
                    val sumRatio = FloatArray(vCount)
                    val deg = IntArray(vCount)
                    for (e in ea.indices) {
                        val a = ea[e]; val b = eb[e]
                        val ao = a * stride; val bo = b * stride
                        val dx = meshData[bo] - meshData[ao]
                        val dy = meshData[bo + 1] - meshData[ao + 1]
                        val dz = meshData[bo + 2] - meshData[ao + 2]
                        val ratio = sqrt(dx * dx + dy * dy + dz * dz) / restLen[e]
                        sumRatio[a] += ratio; deg[a]++
                        sumRatio[b] += ratio; deg[b]++
                    }
                    for (v in 0 until vCount) {
                        val meanRatio = if (deg[v] > 0) sumRatio[v] / deg[v] else 1f
                        // Map 0.60 -> 0.0 (blue), 1.00 -> 0.5 (green), 1.40 -> 1.0 (red)
                        meshData[v * stride + 9] = (0.5f + (meanRatio - 1f) * 1.25f).coerceIn(0f, 1f)
                    }
                }
                writeEdgeStrain(bData, bCount, topo.bodyEdgeA, topo.bodyEdgeB, topo.bodyEdgeRestLen)
                writeEdgeStrain(pData, pCount, topo.patchEdgeA, topo.patchEdgeB, topo.patchEdgeRestLen)
            }
            DIAG_MODE_TRI_VALIDITY -> {
                // Real triangle validity audit: 0.06 = valid (dark navy), 0.62 = high aspect/fold warn (yellow), 1.0 = inverted/degenerate (red)
                fun writeTriValidity(mesh: DynamicGlMesh) {
                    val vCount = mesh.vertexCount
                    val mData = mesh.vertexData
                    val idx = mesh.indexBuffer
                    val triCount = mesh.indexCount / 3
                    val worst = FloatArray(vCount) { 0.06f }
                    for (t in 0 until triCount) {
                        val a = idx.get(t * 3).toInt() and 0xFFFF
                        val b = idx.get(t * 3 + 1).toInt() and 0xFFFF
                        val c = idx.get(t * 3 + 2).toInt() and 0xFFFF
                        val ao = a * stride; val bo = b * stride; val co = c * stride
                        val e1x = mData[bo] - mData[ao]; val e1y = mData[bo + 1] - mData[ao + 1]; val e1z = mData[bo + 2] - mData[ao + 2]
                        val e2x = mData[co] - mData[ao]; val e2y = mData[co + 1] - mData[ao + 1]; val e2z = mData[co + 2] - mData[ao + 2]
                        val e3x = mData[co] - mData[bo]; val e3y = mData[co + 1] - mData[bo + 1]; val e3z = mData[co + 2] - mData[bo + 2]
                        val cx = e1y * e2z - e1z * e2y
                        val cy = e1z * e2x - e1x * e2z
                        val cz = e1x * e2y - e1y * e2x
                        val area2 = sqrt(cx * cx + cy * cy + cz * cz)
                        val severity: Float
                        if (area2 < 1e-6f) {
                            severity = 1.0f
                        } else {
                            val fnx = cx / area2; val fny = cy / area2; val fnz = cz / area2
                            val anx = mData[ao + 3] + mData[bo + 3] + mData[co + 3]
                            val any = mData[ao + 4] + mData[bo + 4] + mData[co + 4]
                            val anz = mData[ao + 5] + mData[bo + 5] + mData[co + 5]
                            val anLen = sqrt(anx * anx + any * any + anz * anz).coerceAtLeast(1e-5f)
                            val align = (fnx * anx + fny * any + fnz * anz) / anLen
                            val l1 = sqrt(e1x * e1x + e1y * e1y + e1z * e1z)
                            val l2 = sqrt(e2x * e2x + e2y * e2y + e2z * e2z)
                            val l3 = sqrt(e3x * e3x + e3y * e3y + e3z * e3z)
                            val maxL = max(l1, max(l2, l3))
                            val aspect = maxL * (l1 + l2 + l3) / (3.4641f * area2)
                            severity = when {
                                align < -0.05f -> 1.0f
                                align < 0.25f || aspect > 6.5f -> 0.62f
                                aspect > 3.8f -> 0.34f
                                else -> 0.06f
                            }
                        }
                        if (severity > worst[a]) worst[a] = severity
                        if (severity > worst[b]) worst[b] = severity
                        if (severity > worst[c]) worst[c] = severity
                    }
                    for (v in 0 until vCount) mData[v * stride + 9] = worst[v]
                }
                writeTriValidity(bodyMesh)
                writeTriValidity(vulvaPatchMesh)
            }
            DIAG_MODE_GLUTE_OWNERSHIP -> {
                // Posterior gluteal-to-femoral continuum ownership (0 = sacral/pelvic, 0.5 = gluteal bridge, 1 = posterior femur)
                val fullBridge = topo.bodyFullGluteBridge
                for (i in 0 until bCount) bData[i * stride + 9] = fullBridge[i].coerceIn(0f, 1f)
                val bridgeP = patchCache.gluteBridgeOwnW
                if (patchCache.hasOwnershipCache && bridgeP.size >= pCount) {
                    for (i in 0 until pCount) pData[i * stride + 9] = bridgeP[i].coerceIn(0f, 1f)
                } else {
                    for (i in 0 until pCount) pData[i * stride + 9] = 0f
                }
            }
            DIAG_MODE_BOUNDARY_EDGES -> {
                // Real open mesh boundaries (edges belonging to only 1 triangle) highlighted bright red/white
                val bBound = topo.bodyBoundaryVert
                for (i in 0 until bCount) bData[i * stride + 9] = if (bBound[i]) 1.0f else 0.08f
                val pBound = topo.patchBoundaryVert
                for (i in 0 until pCount) pData[i * stride + 9] = if (pBound[i]) 1.0f else 0.22f
            }
            DIAG_MODE_AREA_STRAIN -> {
                // v64.0 Deformed-vs-rest triangle area ratio: 0.5 = 1.0x (green), <0.5 compression (blue), >0.5 stretch (red)
                fun writeAreaStrain(mesh: DynamicGlMesh, restAreas: FloatArray) {
                    val vCount = mesh.vertexCount
                    val mData = mesh.vertexData
                    val idx = mesh.indexBuffer
                    val triCount = min(mesh.indexCount / 3, restAreas.size)
                    val sumRatio = FloatArray(vCount)
                    val deg = IntArray(vCount)
                    for (t in 0 until triCount) {
                        val a = idx.get(t * 3).toInt() and 0xFFFF
                        val b = idx.get(t * 3 + 1).toInt() and 0xFFFF
                        val c = idx.get(t * 3 + 2).toInt() and 0xFFFF
                        val ao = a * stride; val bo = b * stride; val co = c * stride
                        val e1x = mData[bo] - mData[ao]; val e1y = mData[bo + 1] - mData[ao + 1]; val e1z = mData[bo + 2] - mData[ao + 2]
                        val e2x = mData[co] - mData[ao]; val e2y = mData[co + 1] - mData[ao + 1]; val e2z = mData[co + 2] - mData[ao + 2]
                        val cx = e1y * e2z - e1z * e2y; val cy = e1z * e2x - e1x * e2z; val cz = e1x * e2y - e1y * e2x
                        val defArea = 0.5f * sqrt(cx * cx + cy * cy + cz * cz)
                        val ratio = (defArea / restAreas[t]).coerceIn(0.2f, 2.2f)
                        sumRatio[a] += ratio; deg[a]++
                        sumRatio[b] += ratio; deg[b]++
                        sumRatio[c] += ratio; deg[c]++
                    }
                    for (v in 0 until vCount) {
                        val meanRatio = if (deg[v] > 0) sumRatio[v] / deg[v] else 1f
                        mData[v * stride + 9] = (0.5f + (meanRatio - 1f) * 1.25f).coerceIn(0f, 1f)
                    }
                }
                writeAreaStrain(bodyMesh, topo.bodyTriRestArea)
                writeAreaStrain(vulvaPatchMesh, topo.patchTriRestArea)
            }
            DIAG_MODE_NORMAL_DEVIATION -> {
                // v64.0 Angle deviation between stored shading normal and deformed geometric face normal (0 deg = blue, 45+ deg = red)
                fun writeNormalDeviation(mesh: DynamicGlMesh) {
                    val vCount = mesh.vertexCount
                    val mData = mesh.vertexData
                    val idx = mesh.indexBuffer
                    val triCount = mesh.indexCount / 3
                    val accNx = FloatArray(vCount)
                    val accNy = FloatArray(vCount)
                    val accNz = FloatArray(vCount)
                    for (t in 0 until triCount) {
                        val a = idx.get(t * 3).toInt() and 0xFFFF
                        val b = idx.get(t * 3 + 1).toInt() and 0xFFFF
                        val c = idx.get(t * 3 + 2).toInt() and 0xFFFF
                        val ao = a * stride; val bo = b * stride; val co = c * stride
                        val e1x = mData[bo] - mData[ao]; val e1y = mData[bo + 1] - mData[ao + 1]; val e1z = mData[bo + 2] - mData[ao + 2]
                        val e2x = mData[co] - mData[ao]; val e2y = mData[co + 1] - mData[ao + 1]; val e2z = mData[co + 2] - mData[ao + 2]
                        val fnx = e1y * e2z - e1z * e2y; val fny = e1z * e2x - e1x * e2z; val fnz = e1x * e2y - e1y * e2x
                        accNx[a] += fnx; accNy[a] += fny; accNz[a] += fnz
                        accNx[b] += fnx; accNy[b] += fny; accNz[b] += fnz
                        accNx[c] += fnx; accNy[c] += fny; accNz[c] += fnz
                    }
                    val invMaxRad = 1f / (45f * (kotlin.math.PI.toFloat() / 180f))
                    for (v in 0 until vCount) {
                        val gx = accNx[v]; val gy = accNy[v]; val gz = accNz[v]
                        val gLen = sqrt(gx * gx + gy * gy + gz * gz)
                        if (gLen <= 1e-6f) {
                            mData[v * stride + 9] = 0f
                            continue
                        }
                        val o = v * stride
                        val snx = mData[o + 3]; val sny = mData[o + 4]; val snz = mData[o + 5]
                        val sLen = sqrt(snx * snx + sny * sny + snz * snz).coerceAtLeast(1e-5f)
                        val dot = ((gx * snx + gy * sny + gz * snz) / (gLen * sLen)).coerceIn(-1f, 1f)
                        val ang = kotlin.math.acos(dot.toDouble()).toFloat()
                        mData[o + 9] = (ang * invMaxRad).coerceIn(0f, 1f)
                    }
                }
                writeNormalDeviation(bodyMesh)
                writeNormalDeviation(vulvaPatchMesh)
            }
            DIAG_MODE_LANDMARKS_JOINTS -> {
                // v64.0 Joint pivots (hip/knee/ankle bands in bright red) & pelvic landmarks (clitoris/introitus/fourchette/anus in gold)
                val lHip = pairSol?.left?.hip ?: Vec3(-HIP_FULL_AX, HIP_FULL_Y, HIP_FULL_Z)
                val rHip = pairSol?.right?.hip ?: Vec3(HIP_FULL_AX, HIP_FULL_Y, HIP_FULL_Z)
                val lKnee = pairSol?.left?.knee ?: Vec3(-KNEE_AX, KNEE_Y, KNEE_Z)
                val rKnee = pairSol?.right?.knee ?: Vec3(KNEE_AX, KNEE_Y, KNEE_Z)
                val lAnkle = pairSol?.left?.ankle ?: Vec3(-ANKLE_AX, ANKLE_Y, ANKLE_Z)
                val rAnkle = pairSol?.right?.ankle ?: Vec3(ANKLE_AX, ANKLE_Y, ANKLE_Z)
                val lFemAx = pairSol?.left?.poseFemur?.axisY ?: (lKnee - lHip).normalized()
                val rFemAx = pairSol?.right?.poseFemur?.axisY ?: (rKnee - rHip).normalized()
                val lShnAx = pairSol?.left?.poseShin?.axisY ?: (lAnkle - lKnee).normalized()
                val rShnAx = pairSol?.right?.poseShin?.axisY ?: (rAnkle - rKnee).normalized()
                val lKneeBi = (lFemAx + lShnAx).normalized()
                val rKneeBi = (rFemAx + rShnAx).normalized()
                val anusY = (if (betaShortPerineum) -0.782f else -0.86f) +
                    (if (betaPerinealProportion) BlossomSdfBodyBuilder.V64_PERINEAL_EXTRA_SHIFT_Y else 0f)

                fun evalJointRing(px: Float, py: Float, pz: Float, j: Vec3, ax: Vec3, maxRad: Float, halfBand: Float): Float {
                    val dx = px - j.x; val dy = py - j.y; val dz = pz - j.z
                    val d2 = dx * dx + dy * dy + dz * dz
                    if (d2 > maxRad * maxRad) return 0f
                    val axial = abs(dx * ax.x + dy * ax.y + dz * ax.z)
                    val ring = 1f - smoothStep(halfBand * 0.45f, halfBand, axial)
                    val radFade = 1f - smoothStep(maxRad * 0.72f, maxRad, sqrt(d2))
                    return ring * radFade
                }

                fun evalLandmark(px: Float, py: Float, pz: Float): Float {
                    var best = 0.06f
                    val jScore = max(
                        max(
                            evalJointRing(px, py, pz, lHip, lFemAx, 0.88f, 0.075f),
                            evalJointRing(px, py, pz, rHip, rFemAx, 0.88f, 0.075f)
                        ),
                        max(
                            max(
                                evalJointRing(px, py, pz, lKnee, lKneeBi, 0.68f, 0.065f),
                                evalJointRing(px, py, pz, rKnee, rKneeBi, 0.68f, 0.065f)
                            ),
                            max(
                                evalJointRing(px, py, pz, lAnkle, lShnAx, 0.46f, 0.055f),
                                evalJointRing(px, py, pz, rAnkle, rShnAx, 0.46f, 0.055f)
                            )
                        )
                    )
                    if (jScore > 0.01f) best = max(best, 0.06f + 0.92f * jScore)

                    if (pz > -0.80f && abs(px) < 0.35f) {
                        val dClit = sqrt(px * px + (py - 0.30f) * (py - 0.30f))
                        val dIntro = sqrt(px * px + (py + 0.25f) * (py + 0.25f))
                        val dFourch = sqrt(px * px + (py + 0.448f) * (py + 0.448f))
                        val dAnus = sqrt(px * px + (py - anusY) * (py - anusY))
                        val mClit = if (pz > -0.15f) 1f - smoothStep(0.03f, 0.09f, dClit) else 0f
                        val mIntro = if (pz > -0.25f) 1f - smoothStep(0.04f, 0.11f, dIntro) else 0f
                        val mFourch = if (pz > -0.35f) 1f - smoothStep(0.025f, 0.075f, dFourch) else 0f
                        val mAnus = 1f - smoothStep(0.035f, 0.095f, dAnus)
                        val lm = max(max(mClit, mIntro), max(mFourch, mAnus))
                        if (lm > 0.01f) best = max(best, 0.06f + 0.72f * lm)
                    }
                    return best.coerceIn(0f, 1f)
                }

                for (i in 0 until bCount) {
                    val o = i * stride
                    bData[o + 9] = evalLandmark(bData[o], bData[o + 1], bData[o + 2])
                }
                for (i in 0 until pCount) {
                    val o = i * stride
                    pData[o + 9] = evalLandmark(pData[o], pData[o + 1], pData[o + 2])
                }
            }
            else -> {
                // DIAG_MODE_EFFECTIVE_W (0): actual live effective hip weight (including proxFemInf when active)
                for (i in 0 until bCount) bData[i * stride + 9] = 0f
                val activeHipW = when {
                    effectiveV64CoreGlute -> legCache.bodyIkV64RefinedHipW
                    effectiveInfGluteReconcile -> legCache.bodyIkInfGluteReconcileHipW
                    effectiveSeamCont -> legCache.bodyIkPelvicSeamContHipW
                    effectiveInferoGlute -> legCache.bodyIkInferomedialGluteHipW
                    effectiveGluteCont -> legCache.bodyIkGluteContinuityHipW
                    effectiveCleanSdf -> legCache.bodyIkCleanSdfOwnershipHipW
                    effectiveSdf -> legCache.bodyIkSdfThighOwnershipHipW
                    useFullFrontThigh -> legCache.bodyIkFullFrontThighHipW
                    useUpperThighPivot -> legCache.bodyIkUpperThighHipW
                    else -> legCache.bodyIkHipW
                }
                val bHFem = when {
                    useFullFrontThigh -> legCache.bodyIkFullFrontThighHFem
                    useUpperThighPivot -> legCache.bodyIkUpperThighHFem
                    else -> legCache.bodyIkHFem
                }
                for (k in bIdx.indices) {
                    val baseW = activeHipW[k]
                    val wEff = if (needLiveProxFem && bFootW[k] < 0.05f) {
                        val isLeft = bSides[k] < 0f
                        val sol = if (isLeft) pairSol!!.left else pairSol!!.right
                        val ctx = if (isLeft) lProxCtx else rProxCtx
                        if (ctx != null && !sol.isRestPose) {
                            val src = k * 6
                            val wLeg = if (anySdf) legCache.bodyIkFullFrontThighHipW[k] else baseW
                            val sdfBoost = (baseW - wLeg).coerceAtLeast(0f)
                            evaluateEffectiveProximalHipWeight(
                                bBase[src], bBase[src + 1], bBase[src + 2],
                                baseW, bHFem[k], ctx, proxFemInf, sdfBoost
                            )
                        } else {
                            baseW
                        }
                    } else {
                        baseW
                    }
                    bData[bIdx[k] * stride + 9] = wEff.coerceIn(0f, 1f)
                }

                val snap = patchCache.posedRestPosNorm
                val hasSnap = patchCache.hasPosedRestSnapshot && snap.size >= pCount * 6
                val fdxF = KNEE_AX - HIP_FULL_AX
                val fdyF = KNEE_Y - HIP_FULL_Y
                val fdzF = KNEE_Z - HIP_FULL_Z
                val fLenF2 = fdxF * fdxF + fdyF * fdyF + fdzF * fdzF
                for (i in 0 until pCount) {
                    val rx = if (hasSnap) snap[i * 6] else pData[i * stride]
                    val ry = if (hasSnap) snap[i * 6 + 1] else pData[i * stride + 1]
                    val rz = if (hasSnap) snap[i * 6 + 2] else pData[i * stride + 2]
                    val wLeg = if (patchCache.hasOwnershipCache) patchCache.fullFrontThighHipW[i] else 0f
                    val baseW = when {
                        effectiveV64CoreGlute -> if (patchCache.hasOwnershipCache) patchCache.v64RefinedHipW[i] else 0f
                        effectiveInfGluteReconcile -> if (patchCache.hasOwnershipCache) patchCache.infGluteReconcileHipW[i] else 0f
                        effectiveSeamCont -> if (patchCache.hasOwnershipCache) patchCache.pelvicSeamContHipW[i] else 0f
                        effectiveInferoGlute -> if (patchCache.hasOwnershipCache) patchCache.inferomedialGluteHipW[i] else 0f
                        effectiveGluteCont -> if (patchCache.hasOwnershipCache) patchCache.gluteContinuityHipW[i] else 0f
                        effectiveCleanSdf -> if (patchCache.hasOwnershipCache) patchCache.cleanSdfOwnershipHipW[i] else 0f
                        effectiveSdf -> if (patchCache.hasOwnershipCache) patchCache.sdfThighOwnershipHipW[i] else 0f
                        useFullFrontThigh -> wLeg
                        else -> 0f
                    }
                    val wEff = if (needLiveProxFem && baseW > 0.0001f) {
                        val isLeft = rx < 0f
                        val sol = if (isLeft) pairSol!!.left else pairSol!!.right
                        val ctx = if (isLeft) lProxCtx else rProxCtx
                        if (ctx != null && !sol.isRestPose) {
                            val hFem = ((abs(rx) - HIP_FULL_AX) * fdxF + (ry - HIP_FULL_Y) * fdyF + (rz - HIP_FULL_Z) * fdzF) / fLenF2
                            val sdfBoost = (baseW - wLeg).coerceAtLeast(0f)
                            evaluateEffectiveProximalHipWeight(rx, ry, rz, baseW, hFem, ctx, proxFemInf, sdfBoost)
                        } else {
                            baseW
                        }
                    } else {
                        baseW
                    }
                    pData[i * stride + 9] = wEff.coerceIn(0f, 1f)
                }
            }
        }
        vulvaPatchMesh.commitVertices()
    }

    /**
     * Applies the exact same v48.0 full-front-thigh femur transform as `blossomBodyMesh` strictly
     * to the peripheral outer skin skirt of `blossomVulvaPatchMesh` (`evaluateFullFrontThighHipWeight > 0`,
     * strictly outside the labia majora, clitoral hood/glans, vestibule, mons, perineum, and anus).
     */
    fun applyFullFrontThighToVulvaPatch(
        vulvaPatchMesh: DynamicGlMesh,
        cache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache,
        pairSol: LegPairIkSolution,
        stageMask: Int = STAGE_ALL,
        commitPatch: Boolean = true,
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
        useJointVolumePreservation: Boolean = false,
        inferomedialGlutealVolumeStrength: Float = 0f,
        useDistributedGlutealVolume: Boolean = false,
        diagDeformStage: Int = DEFORM_STAGE_FINAL
    ) {
        if (!cache.hasPosedRestSnapshot) return
        if (diagDeformStage == DEFORM_STAGE_REST_SDF) {
            restoreVulvaPatchFromRestSnapshot(vulvaPatchMesh, cache)
            return
        }
        val stageAllowPoseCorr = (diagDeformStage == DEFORM_STAGE_FINAL) || (diagDeformStage >= DEFORM_STAGE_POSE_CORRECTED)
        val effectiveStageMask = when (diagDeformStage) {
            DEFORM_STAGE_SKELETAL_RAW, DEFORM_STAGE_CORE_PROTECTED, DEFORM_STAGE_POSE_CORRECTED -> 0
            DEFORM_STAGE_CONSTRAINTS -> stageMask and STAGE_GEOM_NORMALS.inv()
            else -> stageMask
        }
        val proxMedStr = if (stageAllowPoseCorr) proximalMedialVolumeStrength.coerceIn(0f, 1f) else 0f
        val proxSupReach = if (stageAllowPoseCorr) proximalMedialSuperiorReach.coerceIn(0f, 1f) else 0f
        val proxFemInf = if (stageAllowPoseCorr) proximalMedialFemoralInfluence.coerceIn(0f, 1f) else 0f
        val infGluteVolStr = if (stageAllowPoseCorr && cache.hasOwnershipCache) {
            inferomedialGlutealVolumeStrength.coerceIn(0f, 1f)
        } else 0f
        val hasInfGluteVol = infGluteVolStr > 1e-4f
        val hasProxMedVol = proxMedStr > 1e-4f
        val hasProxMedAny = hasProxMedVol || proxSupReach > 1e-4f || proxFemInf > 1e-4f
        val restFollowFrac = proxSupReach * 0.72f
        val lSol = pairSol.left
        val rSol = pairSol.right
        if (lSol.isRestPose && rSol.isRestPose && !hasProxMedVol && !hasInfGluteVol) {
            restoreVulvaPatchFromRestSnapshot(vulvaPatchMesh, cache)
            return
        }

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val pData = vulvaPatchMesh.vertexData
        val snap = cache.posedRestPosNorm
        val lIdFem0 = if (!lSol.isRestPose) BlossomArmIkRig.rotWorldAxis(lSol.restFemur, lSol.restFemur, 1f, 0f, 0f) else Vec3(1f, 0f, 0f)
        val lIdFem1 = if (!lSol.isRestPose) BlossomArmIkRig.rotWorldAxis(lSol.restFemur, lSol.restFemur, 0f, 1f, 0f) else Vec3(0f, 1f, 0f)
        val lFem0 = if (!lSol.isRestPose) BlossomArmIkRig.rotWorldAxis(lSol.restFemur, lSol.poseFemur, 1f, 0f, 0f) else Vec3(1f, 0f, 0f)
        val lFem1 = if (!lSol.isRestPose) BlossomArmIkRig.rotWorldAxis(lSol.restFemur, lSol.poseFemur, 0f, 1f, 0f) else Vec3(0f, 1f, 0f)
        val rIdFem0 = if (!rSol.isRestPose) BlossomArmIkRig.rotWorldAxis(rSol.restFemur, rSol.restFemur, 1f, 0f, 0f) else Vec3(1f, 0f, 0f)
        val rIdFem1 = if (!rSol.isRestPose) BlossomArmIkRig.rotWorldAxis(rSol.restFemur, rSol.restFemur, 0f, 1f, 0f) else Vec3(0f, 1f, 0f)
        val rFem0 = if (!rSol.isRestPose) BlossomArmIkRig.rotWorldAxis(rSol.restFemur, rSol.poseFemur, 1f, 0f, 0f) else Vec3(1f, 0f, 0f)
        val rFem1 = if (!rSol.isRestPose) BlossomArmIkRig.rotWorldAxis(rSol.restFemur, rSol.poseFemur, 0f, 1f, 0f) else Vec3(0f, 1f, 0f)

        val fdxF = KNEE_AX - HIP_FULL_AX
        val fdyF = KNEE_Y - HIP_FULL_Y
        val fdzF = KNEE_Z - HIP_FULL_Z
        val fLenF2 = fdxF * fdxF + fdyF * fdyF + fdzF * fdzF
        val hasContactCompress = pairSol.maxContactCompression > 0.001f
        val effectiveBilateralGlute = useCoreMaskSmoothAndGluteCurve || useInferiorGlutealReconcile
        val needGluteContPose = (useGlutealFemoralContinuity || useInferomedialGlutealCoupling || usePelvicSeamContinuity || effectiveBilateralGlute) && stageAllowPoseCorr && (!lSol.isRestPose || !rSol.isRestPose)
        val needHipVolPres = useJointVolumePreservation && stageAllowPoseCorr && (!lSol.isRestPose || !rSol.isRestPose)
        val lProxCtx = if (hasProxMedAny || needGluteContPose || needHipVolPres || (hasInfGluteVol && !lSol.isRestPose)) buildProximalMedialSideContext(lSol) else null
        val rProxCtx = if (hasProxMedAny || needGluteContPose || needHipVolPres || (hasInfGluteVol && !rSol.isRestPose)) buildProximalMedialSideContext(rSol) else null
        val bothRestPose = lSol.isRestPose && rSol.isRestPose
        val pV65Dx = if (useDistributedGlutealVolume) cache.v66DistGluteVolDx else cache.v65InfGluteVolDx
        val pV65Dy = if (useDistributedGlutealVolume) cache.v66DistGluteVolDy else cache.v65InfGluteVolDy
        val pV65Dz = if (useDistributedGlutealVolume) cache.v66DistGluteVolDz else cache.v65InfGluteVolDz
        val pV65W = if (useDistributedGlutealVolume) cache.v66DistGluteVolW else cache.v65InfGluteVolW

        // When leaving DEFORM_STAGE_SKELETAL_RAW (which touches non-active core vertices), run one full
        // sweep so interior vertices outside activeHipVertIndices cleanly reset to rest snap.
        // Likewise after a raised leg turned points outside it ([LegRaiseSkin.turnPatch]).
        val useFullSweep = diagDeformStage == DEFORM_STAGE_SKELETAL_RAW || diagDeformStage != DEFORM_STAGE_FINAL || cache.raiseTurned
        val activeVerts = if (!useFullSweep && cache.hasOwnershipCache && cache.activeHipVertIndices.isNotEmpty()) {
            cache.activeHipVertIndices
        } else {
            null
        }
        val loopCount = activeVerts?.size ?: cache.count
        BlossomParallelWorkers.parallelFor(loopCount, minChunk = 512) { _, startIter, endIter ->
            val tmp6 = FloatArray(6)
            val tmpLeft6 = FloatArray(6)
            val tmpRight6 = FloatArray(6)
            val tmpProx4 = FloatArray(4)
            for (iter in startIter until endIter) {
                val i = activeVerts?.get(iter) ?: iter
                val src = i * 6
                val restX = snap[src]; val restY = snap[src + 1]; val restZ = snap[src + 2]
                val nx = snap[src + 3]; val ny = snap[src + 4]; val nz = snap[src + 5]
                val dst = i * stride

                val isLeft = restX < 0f
                val sol = if (isLeft) lSol else rSol
                val v65W = if (hasInfGluteVol) pV65W[i] else 0f
                val useBilateralMidline = effectiveBilateralGlute && abs(restX) < 0.26f
                if (if (useBilateralMidline) (bothRestPose && !hasProxMedVol && v65W <= 1e-4f) else (sol.isRestPose && !hasProxMedVol && v65W <= 1e-4f)) {
                    pData[dst] = restX; pData[dst + 1] = restY; pData[dst + 2] = restZ
                    pData[dst + 3] = nx; pData[dst + 4] = ny; pData[dst + 5] = nz
                    continue
                }

                val wHipLegacy = if (cache.hasOwnershipCache) {
                    cache.fullFrontThighHipW[i]
                } else {
                    BlossomSdfBodyBuilder.evaluateFullFrontThighHipWeight(restX, restY, restZ)
                }
                val wHip = when {
                    diagDeformStage == DEFORM_STAGE_SKELETAL_RAW -> if (cache.hasOwnershipCache) {
                        cache.rawSdfOwnershipW[i]
                    } else {
                        BlossomSdfBodyBuilder.evaluateRawSdfThighOwnership(restX, restY, restZ)
                    }
                    useCoreMaskSmoothAndGluteCurve -> if (cache.hasOwnershipCache) {
                        cache.v64RefinedHipW[i]
                    } else {
                        BlossomSdfBodyBuilder.evaluateV64RefinedHipWeight(restX, restY, restZ)
                    }
                    useInferiorGlutealReconcile -> if (cache.hasOwnershipCache) {
                        cache.infGluteReconcileHipW[i]
                    } else {
                        BlossomSdfBodyBuilder.evaluateInferiorGlutealReconcileHipWeight(restX, restY, restZ)
                    }
                    usePelvicSeamContinuity -> if (cache.hasOwnershipCache) {
                        cache.pelvicSeamContHipW[i]
                    } else {
                        BlossomSdfBodyBuilder.evaluatePelvicSeamContinuityHipWeight(restX, restY, restZ)
                    }
                    useInferomedialGlutealCoupling -> if (cache.hasOwnershipCache) {
                        cache.inferomedialGluteHipW[i]
                    } else {
                        BlossomSdfBodyBuilder.evaluateInferomedialGlutealHipWeight(restX, restY, restZ)
                    }
                    useGlutealFemoralContinuity -> if (cache.hasOwnershipCache) {
                        cache.gluteContinuityHipW[i]
                    } else {
                        BlossomSdfBodyBuilder.evaluateGlutealFemoralContinuityHipWeight(restX, restY, restZ)
                    }
                    useCleanSdfThighRing -> if (cache.hasOwnershipCache) {
                        cache.cleanSdfOwnershipHipW[i]
                    } else {
                        BlossomSdfBodyBuilder.evaluateCleanSdfThighPelvisHipWeight(restX, restY, restZ)
                    }
                    useSdfThighOwnership -> if (cache.hasOwnershipCache) {
                        cache.sdfThighOwnershipHipW[i]
                    } else {
                        BlossomSdfBodyBuilder.evaluateSdfThighPelvisHipWeight(restX, restY, restZ)
                    }
                    else -> wHipLegacy
                }
                if (wHip <= 0.0001f && v65W <= 1e-4f) {
                    pData[dst] = restX; pData[dst + 1] = restY; pData[dst + 2] = restZ
                    pData[dst + 3] = nx; pData[dst + 4] = ny; pData[dst + 5] = nz
                    continue
                }

                val ax = abs(restX)
                val hFem = ((ax - HIP_FULL_AX) * fdxF + (restY - HIP_FULL_Y) * fdyF + (restZ - HIP_FULL_Z) * fdzF) / fLenF2
                val v65Dx = if (v65W > 1e-4f) pV65Dx[i] else 0f
                val v65Dy = if (v65W > 1e-4f) pV65Dy[i] else 0f
                val v65Dz = if (v65W > 1e-4f) pV65Dz[i] else 0f

                if (useBilateralMidline) {
                    evaluateInfGluteBilateralSide(
                        restX, restY, restZ, nx, ny, nz, wHip, wHipLegacy, hFem,
                        lSol, lIdFem0, lIdFem1, lFem0, lFem1, lProxCtx, proxFemInf, needGluteContPose, tmpLeft6,
                        useV64CoreSmoothAndGluteCurve = useCoreMaskSmoothAndGluteCurve,
                        v65Dx = v65Dx, v65Dy = v65Dy, v65Dz = v65Dz, v65VolW = v65W, infGluteVolStr = infGluteVolStr,
                        useDistributedGlutealVolume = useDistributedGlutealVolume
                    )
                    evaluateInfGluteBilateralSide(
                        restX, restY, restZ, nx, ny, nz, wHip, wHipLegacy, hFem,
                        rSol, rIdFem0, rIdFem1, rFem0, rFem1, rProxCtx, proxFemInf, needGluteContPose, tmpRight6,
                        useV64CoreSmoothAndGluteCurve = useCoreMaskSmoothAndGluteCurve,
                        v65Dx = v65Dx, v65Dy = v65Dy, v65Dz = v65Dz, v65VolW = v65W, infGluteVolStr = infGluteVolStr,
                        useDistributedGlutealVolume = useDistributedGlutealVolume
                    )
                    val sideBlend = smoothStep(-0.26f, 0.26f, restX)
                    val invSide = 1f - sideBlend
                    tmp6[0] = tmpLeft6[0] * invSide + tmpRight6[0] * sideBlend
                    tmp6[1] = tmpLeft6[1] * invSide + tmpRight6[1] * sideBlend
                    tmp6[2] = tmpLeft6[2] * invSide + tmpRight6[2] * sideBlend
                    tmp6[3] = tmpLeft6[3] * invSide + tmpRight6[3] * sideBlend
                    tmp6[4] = tmpLeft6[4] * invSide + tmpRight6[4] * sideBlend
                    tmp6[5] = tmpLeft6[5] * invSide + tmpRight6[5] * sideBlend

                    val oppProx = if (isLeft) {
                        smoothStep(1.62f, 1.18f, abs(rSol.knee.x))
                    } else {
                        smoothStep(1.62f, 1.18f, abs(lSol.knee.x))
                    }
                    applyFullFrontThighModifiers(
                        restZ = restZ,
                        wHip = wHip,
                        hFem = hFem,
                        sol = sol,
                        hasContactCompress = hasContactCompress,
                        stationU = CONTACT_STATION_U_FULL_FRONT,
                        useFullFrontThigh = true,
                        stageMask = effectiveStageMask,
                        inOut6 = tmp6,
                        useGlutealFemoralContinuity = true,
                        midlineWallScale = smoothStep(0.06f, 0.24f, ax),
                        oppLegMidlineProximity = oppProx
                    )
                    val nLenB = sqrt(tmp6[3] * tmp6[3] + tmp6[4] * tmp6[4] + tmp6[5] * tmp6[5]).coerceAtLeast(1e-5f)
                    pData[dst] = tmp6[0]
                    pData[dst + 1] = tmp6[1]
                    pData[dst + 2] = tmp6[2]
                    pData[dst + 3] = tmp6[3] / nLenB
                    pData[dst + 4] = tmp6[4] / nLenB
                    pData[dst + 5] = tmp6[5] / nLenB
                    continue
                }

                val proxCtx = if (isLeft) lProxCtx else rProxCtx
                val sdfBoost = (wHip - wHipLegacy).coerceAtLeast(0f)
                val wHipEff = if (proxCtx != null && proxFemInf > 1e-4f && !sol.isRestPose) {
                    evaluateEffectiveProximalHipWeight(restX, restY, restZ, wHip, hFem, proxCtx, proxFemInf, sdfBoost)
                } else {
                    wHip
                }

                val restVolStr = effectiveDistributedRestVolStrength(infGluteVolStr, useDistributedGlutealVolume, proxCtx)
                var x = restX + v65Dx * restVolStr
                var y = restY + v65Dy * restVolStr
                var z = restZ + v65Dz * restVolStr
                var proxCommonMask = 0f
                var postRestDx = 0f; var postRestDy = 0f; var postRestDz = 0f
                val sideProxMedStr = if ((useGlutealFemoralContinuity || useInferomedialGlutealCoupling || usePelvicSeamContinuity || effectiveBilateralGlute) && proxCtx != null && proxCtx.hipExtension > 1e-4f && proxCtx.adductCurve > 0.35f) {
                    proxMedStr * (1f - 0.65f * proxCtx.hipExtension * smoothStep(0.35f, 0.95f, proxCtx.adductCurve))
                } else {
                    proxMedStr
                }
                if (proxCtx != null && sideProxMedStr > 1e-4f &&
                    evaluateProximalMedialRestDelta(restX, restY, restZ, wHipLegacy, hFem, proxCtx, sideProxMedStr, proxSupReach, tmpProx4, sdfBoost)
                ) {
                    val localFollowFrac = if (restFollowFrac > 1e-4f && !sol.isRestPose) {
                        0.65f * computeEffectiveSuperiorReach(restY, restZ, proxSupReach) * (1f - smoothStep(0.26f, 0.40f, hFem))
                    } else {
                        0f
                    }
                    if (localFollowFrac > 1e-4f) {
                        val preFrac = 1f - localFollowFrac
                        x += tmpProx4[0] * preFrac
                        y += tmpProx4[1] * preFrac
                        z += tmpProx4[2] * preFrac
                        postRestDx = tmpProx4[0] * localFollowFrac
                        postRestDy = tmpProx4[1] * localFollowFrac
                        postRestDz = tmpProx4[2] * localFollowFrac
                    } else {
                        x += tmpProx4[0]
                        y += tmpProx4[1]
                        z += tmpProx4[2]
                    }
                    proxCommonMask = tmpProx4[3]
                }

                if (sol.isRestPose) {
                    tmp6[0] = x; tmp6[1] = y; tmp6[2] = z
                    tmp6[3] = nx; tmp6[4] = ny; tmp6[5] = nz
                } else if (wHipEff >= 0.999f) {
                    BlossomArmIkRig.transformPointAndNormalBetweenFrames(sol.restFemur, sol.poseFemur, x, y, z, nx, ny, nz, tmp6)
                } else {
                    val id0 = if (isLeft) lIdFem0 else rIdFem0
                    val id1 = if (isLeft) lIdFem1 else rIdFem1
                    val fem0 = if (isLeft) lFem0 else rFem0
                    val fem1 = if (isLeft) lFem1 else rFem1
                    blendHip(sol, x, y, z, nx, ny, nz, id0, id1, fem0, fem1, wHipEff, tmp6)
                }

                if (postRestDx != 0f || postRestDy != 0f || postRestDz != 0f) {
                    val localD = sol.restFemur.worldToLocalDir(postRestDx, postRestDy, postRestDz)
                    val posedD = sol.poseFemur.localToWorldDir(localD.x, localD.y, localD.z)
                    tmp6[0] += posedD.x
                    tmp6[1] += posedD.y
                    tmp6[2] += posedD.z
                }

                if (proxCtx != null && proxCommonMask > 1e-5f && (proxCtx.adductCurve > 1e-4f || (proxSupReach > 1e-4f && proxCtx.flexExcursion > 1e-4f))) {
                    applyProximalMedialPoseDelta(restY, restZ, wHipLegacy, wHipEff, hFem, proxCommonMask, proxCtx, sideProxMedStr, proxSupReach, tmp6)
                }

                if (needGluteContPose && proxCtx != null && !sol.isRestPose) {
                    when {
                        useCoreMaskSmoothAndGluteCurve -> applyV64InferiorGlutealCurvaturePoseDelta(restX, restY, restZ, wHipEff, sol.side, proxCtx, tmp6)
                        useInferiorGlutealReconcile -> applyInferiorGlutealReconcilePoseDelta(restX, restY, restZ, wHipEff, sol.side, proxCtx, tmp6)
                        usePelvicSeamContinuity -> applyPelvicSeamContinuityPoseDelta(restX, restY, restZ, wHipEff, sol.side, proxCtx, tmp6)
                        useInferomedialGlutealCoupling -> applyInferomedialGlutealPoseDelta(restX, restY, restZ, wHipEff, sol.side, proxCtx, tmp6)
                        else -> applyGlutealFemoralContinuityPoseDelta(restX, restY, restZ, wHipEff, sol.side, proxCtx, tmp6)
                    }
                }

                if (hasInfGluteVol && proxCtx != null && !sol.isRestPose) {
                    if (useDistributedGlutealVolume) {
                        applyV66DistributedGlutealPoseDelta(restX, restY, restZ, v65W, wHipEff, sol.side, infGluteVolStr, proxCtx, tmp6)
                    } else if (v65W > 1e-4f) {
                        applyV65InferomedialGlutealVolumePoseDelta(restX, restY, restZ, v65W, wHipEff, sol.side, infGluteVolStr, proxCtx, tmp6)
                    }
                }

                if (needHipVolPres && proxCtx != null && !sol.isRestPose && wHipEff in 0.02f..0.98f) {
                    applyV64HipVolumePreservation(wHipEff, restY, restZ, proxCtx, tmp6)
                }

                if (!sol.isRestPose || proxCommonMask > 1e-5f || v65W > 1e-4f) {
                    val oppProx = if (isLeft) {
                        smoothStep(1.62f, 1.18f, abs(rSol.knee.x))
                    } else {
                        smoothStep(1.62f, 1.18f, abs(lSol.knee.x))
                    }
                    applyFullFrontThighModifiers(
                        restZ = restZ,
                        wHip = wHipEff,
                        hFem = hFem,
                        sol = sol,
                        hasContactCompress = hasContactCompress,
                        stationU = CONTACT_STATION_U_FULL_FRONT,
                        useFullFrontThigh = true,
                        stageMask = effectiveStageMask,
                        inOut6 = tmp6,
                        useGlutealFemoralContinuity = useGlutealFemoralContinuity || useInferomedialGlutealCoupling || usePelvicSeamContinuity || effectiveBilateralGlute || hasInfGluteVol,
                        midlineWallScale = if (effectiveBilateralGlute || hasInfGluteVol) smoothStep(0.06f, 0.24f, ax) else 1f,
                        oppLegMidlineProximity = oppProx
                    )
                }

                if (sol.isAllFours) recenterThigh(sol, 0f, tmp6)
                val nLen = sqrt(tmp6[3] * tmp6[3] + tmp6[4] * tmp6[4] + tmp6[5] * tmp6[5]).coerceAtLeast(1e-5f)
                pData[dst] = tmp6[0]
                pData[dst + 1] = tmp6[1]
                pData[dst + 2] = tmp6[2]
                pData[dst + 3] = tmp6[3] / nLen
                pData[dst + 4] = tmp6[4] / nLen
                pData[dst + 5] = tmp6[5] / nLen
            }
        }
        // Every point was just posed afresh.
        if (activeVerts == null) cache.raiseTurned = false
        if (commitPatch) {
            vulvaPatchMesh.commitVertices()
        }
    }

    /**
     * v61.0–v63.0 Localized area-weighted geometric normal continuity pass on the active deforming
     * perianal & inferomedial gluteal vertices of [vulvaPatchMesh], preserving 100% of stationary
     * anterior vulva/labia/clitoris/anal-opening normals (`w == 0`) and keeping the outer Seam D rim
     * (`edgeR >= 0.96`) locked to the body mesh normals.
     */
    private fun applyVulvaPatchInferomedialGeometricNormals(
        vulvaPatchMesh: DynamicGlMesh,
        cache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache,
        usePelvicSeamContinuity: Boolean = false,
        useInferiorGlutealReconcile: Boolean = false,
        useCoreMaskSmoothAndGluteCurve: Boolean = false,
        inferomedialGlutealVolumeStrength: Float = 0f,
        useDistributedGlutealVolume: Boolean = false
    ) {
        val useV66VolNormals = useDistributedGlutealVolume && inferomedialGlutealVolumeStrength > 1e-4f && cache.v66DistGluteVolNormalTris.isNotEmpty()
        val useV65VolNormals = !useV66VolNormals && inferomedialGlutealVolumeStrength > 1e-4f && cache.v65InfGluteVolNormalTris.isNotEmpty()
        val nTris = when {
            useV66VolNormals -> cache.v66DistGluteVolNormalTris
            useV65VolNormals -> cache.v65InfGluteVolNormalTris
            useCoreMaskSmoothAndGluteCurve && cache.v64RefinedNormalTris.isNotEmpty() -> cache.v64RefinedNormalTris
            useInferiorGlutealReconcile -> cache.infGluteReconcileNormalTris
            usePelvicSeamContinuity -> cache.pelvicSeamNormalTris
            else -> cache.inferomedialNormalTris
        }
        val nVerts = when {
            useV66VolNormals -> cache.v66DistGluteVolNormalVerts
            useV65VolNormals -> cache.v65InfGluteVolNormalVerts
            useCoreMaskSmoothAndGluteCurve && cache.v64RefinedNormalVerts.isNotEmpty() -> cache.v64RefinedNormalVerts
            useInferiorGlutealReconcile -> cache.infGluteReconcileNormalVerts
            usePelvicSeamContinuity -> cache.pelvicSeamNormalVerts
            else -> cache.inferomedialNormalVerts
        }
        val nBlend = when {
            useV66VolNormals -> cache.v66DistGluteVolNormalBlendW
            useV65VolNormals -> cache.v65InfGluteVolNormalBlendW
            useCoreMaskSmoothAndGluteCurve && cache.v64RefinedNormalBlendW.isNotEmpty() -> cache.v64RefinedNormalBlendW
            useInferiorGlutealReconcile -> cache.infGluteReconcileNormalBlendW
            usePelvicSeamContinuity -> cache.pelvicSeamNormalBlendW
            else -> cache.inferomedialNormalBlendW
        }
        if (nTris.isEmpty() || nVerts.isEmpty()) return

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val pData = vulvaPatchMesh.vertexData
        val accNx = cache.normalAccNx
        val accNy = cache.normalAccNy
        val accNz = cache.normalAccNz

        for (k in nVerts.indices) {
            val v = nVerts[k]
            accNx[v] = 0f
            accNy[v] = 0f
            accNz[v] = 0f
        }

        var ti = 0
        while (ti + 2 < nTris.size) {
            val a = nTris[ti]
            val b = nTris[ti + 1]
            val c = nTris[ti + 2]
            ti += 3

            val ao = a * stride
            val bo = b * stride
            val co = c * stride
            val e1x = pData[bo] - pData[ao]
            val e1y = pData[bo + 1] - pData[ao + 1]
            val e1z = pData[bo + 2] - pData[ao + 2]
            val e2x = pData[co] - pData[ao]
            val e2y = pData[co + 1] - pData[ao + 1]
            val e2z = pData[co + 2] - pData[ao + 2]

            val fnx = e1y * e2z - e1z * e2y
            val fny = e1z * e2x - e1x * e2z
            val fnz = e1x * e2y - e1y * e2x

            accNx[a] += fnx; accNy[a] += fny; accNz[a] += fnz
            accNx[b] += fnx; accNy[b] += fny; accNz[b] += fnz
            accNx[c] += fnx; accNy[c] += fny; accNz[c] += fnz
        }

        for (k in nVerts.indices) {
            val blend = nBlend[k]
            if (blend <= 1e-5f) continue
            val i = nVerts[k]
            val gx = accNx[i]; val gy = accNy[i]; val gz = accNz[i]
            val gLen = sqrt(gx * gx + gy * gy + gz * gz)
            if (gLen <= 1e-6f) continue
            val gnx = gx / gLen; val gny = gy / gLen; val gnz = gz / gLen

            val o = i * stride
            val onx = pData[o + 3]; val ony = pData[o + 4]; val onz = pData[o + 5]
            if (onx * gnx + ony * gny + onz * gnz < -0.25f) continue

            val mx = onx * (1f - blend) + gnx * blend
            val my = ony * (1f - blend) + gny * blend
            val mz = onz * (1f - blend) + gnz * blend
            val mLen = sqrt(mx * mx + my * my + mz * mz).coerceAtLeast(1e-5f)
            pData[o + 3] = mx / mLen
            pData[o + 4] = my / mLen
            pData[o + 5] = mz / mLen
        }
    }

    /**
     * v51.0–v61.0 Geometric normal continuity pass for the pelvic-thigh transition band and
     * proximal/superior medial thigh & gluteal-femoral volume zones: computes area-weighted geometric
     * vertex normals across precomputed triangles of [bodyMesh] and blends them smoothly into bone-rotated vertex normals.
     */
    fun applyPelvicThighGeometricNormals(
        bodyMesh: DynamicGlMesh,
        cache: BlossomSdfBodyBuilder.LegSkinCache,
        poseStrength: Float,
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
        inferomedialGlutealVolumeStrength: Float = 0f,
        useDistributedGlutealVolume: Boolean = false
    ) {
        if (useKneeDeformationCorrection && poseStrength > 1e-4f) {
            applyKneeGeometricNormals(bodyMesh, cache, poseStrength)
        }
        val tris = cache.fullFrontNormalTris
        val verts = cache.fullFrontNormalVerts
        val blendW = when {
            useCoreMaskSmoothAndGluteCurve && cache.v64RefinedNormalBlendW.isNotEmpty() -> cache.v64RefinedNormalBlendW
            useInferiorGlutealReconcile && cache.infGluteReconcileNormalBlendW.isNotEmpty() -> cache.infGluteReconcileNormalBlendW
            usePelvicSeamContinuity && cache.pelvicSeamContNormalBlendW.isNotEmpty() -> cache.pelvicSeamContNormalBlendW
            useInferomedialGlutealCoupling && cache.inferomedialNormalBlendW.isNotEmpty() -> cache.inferomedialNormalBlendW
            useGlutealFemoralContinuity && cache.gluteContinuityNormalBlendW.isNotEmpty() -> cache.gluteContinuityNormalBlendW
            useCleanSdfThighRing && cache.cleanSdfOwnershipNormalBlendW.isNotEmpty() -> cache.cleanSdfOwnershipNormalBlendW
            useSdfThighOwnership && cache.sdfOwnershipNormalBlendW.isNotEmpty() -> cache.sdfOwnershipNormalBlendW
            else -> cache.fullFrontNormalBlendW
        }
        val medBlendW = cache.proximalMedialNormalBlendW
        val supBlendW = cache.proximalSuperiorNormalBlendW
        val v65VolBlendW = if (useDistributedGlutealVolume && cache.v66DistGluteVolNormalBlendW.isNotEmpty()) {
            cache.v66DistGluteVolNormalBlendW
        } else {
            cache.v65InfGluteVolNormalBlendW
        }
        val v65VolStr = inferomedialGlutealVolumeStrength.coerceIn(0f, 1f)
        val proxStr = proximalMedialVolumeStrength.coerceIn(0f, 1f)
        val supActivity = max(
            if (proxStr > 1e-4f) proximalMedialSuperiorReach.coerceIn(0f, 1f) * proxStr else 0f,
            if (poseStrength > 1e-4f) proximalMedialFemoralInfluence.coerceIn(0f, 1f) * poseStrength else 0f
        )
        if (tris.isEmpty() || verts.isEmpty() || (poseStrength <= 1e-4f && proxStr <= 1e-4f && supActivity <= 1e-4f && v65VolStr <= 1e-4f)) return

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData
        val vCount = bodyMesh.vertexCount
        cache.ensureNormalAccumulators(vCount)
        val accNx = cache.normalAccNx
        val accNy = cache.normalAccNy
        val accNz = cache.normalAccNz

        var ti = 0
        while (ti + 2 < tris.size) {
            val a = tris[ti]
            val b = tris[ti + 1]
            val c = tris[ti + 2]
            ti += 3

            val ao = a * stride
            val bo = b * stride
            val co = c * stride
            val e1x = bData[bo] - bData[ao]
            val e1y = bData[bo + 1] - bData[ao + 1]
            val e1z = bData[bo + 2] - bData[ao + 2]
            val e2x = bData[co] - bData[ao]
            val e2y = bData[co + 1] - bData[ao + 1]
            val e2z = bData[co + 2] - bData[ao + 2]

            // Unnormalized cross product = 2 * triangle area * unit face normal (exact area weighting!)
            val fnx = e1y * e2z - e1z * e2y
            val fny = e1z * e2x - e1x * e2z
            val fnz = e1x * e2y - e1y * e2x

            accNx[a] += fnx; accNy[a] += fny; accNz[a] += fnz
            accNx[b] += fnx; accNy[b] += fny; accNz[b] += fnz
            accNx[c] += fnx; accNy[c] += fny; accNz[c] += fnz
        }

        val strength = poseStrength.coerceIn(0f, 1f)
        val v65NormGain = if (useDistributedGlutealVolume) {
            smoothStep(0f, 0.22f, v65VolStr)
        } else {
            smoothStep(0f, 0.35f, v65VolStr)
        }
        for (k in verts.indices) {
            val wPose = blendW[k] * strength
            val wMed = if (medBlendW.isNotEmpty() && proxStr > 1e-4f) {
                medBlendW[k] * (proxStr * 0.90f).coerceIn(0f, 1f)
            } else 0f
            val wSup = if (supBlendW.isNotEmpty() && supActivity > 1e-4f) {
                supBlendW[k] * (supActivity * 0.88f).coerceIn(0f, 1f)
            } else 0f
            val wV65 = if (v65VolBlendW.isNotEmpty() && v65NormGain > 1e-4f) {
                v65VolBlendW[k] * v65NormGain
            } else 0f
            val w = max(max(wPose, wMed), max(wSup, wV65)).coerceIn(0f, 1f)
            if (w <= 1e-5f) continue

            val v = verts[k]
            val gx = accNx[v]; val gy = accNy[v]; val gz = accNz[v]
            val gLen = sqrt(gx * gx + gy * gy + gz * gz)
            if (gLen <= 1e-6f) continue
            val invGLen = 1f / gLen
            val gnx = gx * invGLen; val gny = gy * invGLen; val gnz = gz * invGLen

            val o = v * stride
            val onx = bData[o + 3]; val ony = bData[o + 4]; val onz = bData[o + 5]
            // Guard against opposite winding (only blend if hemisphere-aligned)
            if (onx * gnx + ony * gny + onz * gnz < -0.25f) continue

            val invW = 1f - w
            val mx = onx * invW + gnx * w
            val my = ony * invW + gny * w
            val mz = onz * invW + gnz * w
            val invMLen = 1f / sqrt(mx * mx + my * my + mz * mz).coerceAtLeast(1e-5f)
            bData[o + 3] = mx * invMLen
            bData[o + 4] = my * invMLen
            bData[o + 5] = mz * invMLen
        }
        for (i in tris.indices) {
            val v = tris[i]
            accNx[v] = 0f; accNy[v] = 0f; accNz[v] = 0f
        }
    }

    /**
     * v51.0 Authoritative post-body barycentric Seam D reconstruction pass:
     * Runs AFTER ALL body deformation passes (leg IK + glute elasticity + geometric normals).
     * Reconstructs exact deformed Seam D target positions & normals on [vulvaPatchMesh] directly
     * from the live deformed triangles of [bodyMesh] using persistent `(seamTriA/B/C, seamBaryA/B/C)`
     * attachments, blending smoothly across the outer skirt `[0.80..0.96]` to `1.0` on the outer rim
     * `[0.96..1.00]` while preserving 100% of the protected central anatomical interior (`edgeR < 0.80`).
     */
    fun reconstructVulvaPatchSeamFromDeformedBody(
        bodyMesh: DynamicGlMesh,
        vulvaPatchMesh: DynamicGlMesh,
        cache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache,
        seamSmoothActive: Boolean,
        commitPatch: Boolean = true,
        useInferomedialGlutealCoupling: Boolean = false,
        usePelvicSeamContinuity: Boolean = false,
        useInferiorGlutealReconcile: Boolean = false,
        useCoreMaskSmoothAndGluteCurve: Boolean = false,
        inferomedialGlutealVolumeStrength: Float = 0f,
        useDistributedGlutealVolume: Boolean = false
    ) {
        if (!cache.hasPosedRestSnapshot) return
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData
        val pData = vulvaPatchMesh.vertexData
        val snap = cache.posedRestPosNorm

        val edgeRs = cache.edgeR
        val hasMatch = cache.hasSeamMatch
        val triAs = cache.seamTriA
        val triBs = cache.seamTriB
        val triCs = cache.seamTriC
        val baryAs = cache.seamBaryA
        val baryBs = cache.seamBaryB
        val baryCs = cache.seamBaryC
        val restBodyX = cache.seamMeshX
        val restBodyY = cache.seamMeshY
        val restBodyZ = cache.seamMeshZ
        val startR = BlossomSdfBodyBuilder.SEAM_A_MESH_POS_BLEND_START
        val endR = BlossomSdfBodyBuilder.SEAM_A_MESH_POS_BLEND_END
        val cols = cache.cols
        val rows = cache.rows
        val effectiveBilateralReconcile = useCoreMaskSmoothAndGluteCurve || useInferiorGlutealReconcile
        val strictSeamLock = usePelvicSeamContinuity || effectiveBilateralReconcile

        val baseX = cache.baseX
        val baseY = cache.baseY
        BlossomParallelWorkers.parallelFor(cache.count, minChunk = 1024) { _, startI, endI ->
            for (i in startI until endI) {
                val er = edgeRs[i]
                if (!hasMatch[i]) continue
                val isGridPerimeter = if (strictSeamLock) {
                    val r = i / cols
                    val c = i - r * cols
                    r == 0 || r == rows - 1 || c == 0 || c == cols - 1
                } else {
                    false
                }
                if (!isGridPerimeter && er < startR) continue

                var lockW = if (isGridPerimeter || er >= endR) {
                    1f
                } else {
                    val t = ((er - startR) / (endR - startR)).coerceIn(0f, 1f)
                    t * t * t * (t * (t * 6f - 15f) + 10f)
                }
                if (lockW <= 1e-5f) continue

                if (strictSeamLock) {
                    if (!isGridPerimeter && er < 0.945f) {
                        val rAx = abs(baseX[i])
                        val rBy = baseY[i]
                        val coreHalfW = when {
                            rBy >= 0.42f -> 0.365f
                            rBy >= -0.36f -> 0.255f
                            rBy >= -0.84f -> {
                                val tPer = smoothStep(-0.36f, -0.74f, rBy)
                                0.255f * (1f - tPer) + 0.066f * tPer
                            }
                            else -> 0f
                        }
                        if (coreHalfW > 0f && rAx < coreHalfW + 0.05f) {
                            val latFree = smoothStep(coreHalfW, coreHalfW + 0.05f, rAx)
                            val exteriorOverride = smoothStep(0.895f, 0.945f, er)
                            val effMask = latFree + exteriorOverride * (1f - latFree)
                            lockW *= effMask
                            if (lockW <= 1e-5f && !(effectiveBilateralReconcile && seamSmoothActive && er < 0.992f)) continue
                        }
                    }
                } else {
                    val rAx = abs(baseX[i])
                    val rBy = baseY[i]
                    val coreHalfW = if (useInferomedialGlutealCoupling) {
                        when {
                            rBy >= 0.42f -> 0.465f
                            rBy >= -0.40f -> 0.345f
                            rBy >= -0.88f -> {
                                val tPer = smoothStep(-0.40f, -0.74f, rBy)
                                0.345f * (1f - tPer) + 0.065f * tPer
                            }
                            else -> 0f
                        }
                    } else {
                        when {
                            rBy >= 0.42f -> 0.465f
                            rBy >= -0.40f -> 0.345f
                            rBy >= -0.88f -> 0.205f
                            else -> 0f
                        }
                    }
                    if (coreHalfW > 0f && rAx < coreHalfW + 0.06f) {
                        val latFree = smoothStep(coreHalfW, coreHalfW + 0.06f, rAx)
                        lockW *= latFree
                        if (lockW <= 1e-5f) continue
                    }
                }

                val ao = triAs[i] * stride
                val bo = triBs[i] * stride
                val co = triCs[i] * stride
                val w0 = baryAs[i]
                val w1 = baryBs[i]
                val w2 = baryCs[i]

                val bx = w0 * bData[ao] + w1 * bData[bo] + w2 * bData[co]
                val by = w0 * bData[ao + 1] + w1 * bData[bo + 1] + w2 * bData[co + 1]
                val bz = w0 * bData[ao + 2] + w1 * bData[bo + 2] + w2 * bData[co + 2]

                var bnx = w0 * bData[ao + 3] + w1 * bData[bo + 3] + w2 * bData[co + 3]
                var bny = w0 * bData[ao + 4] + w1 * bData[bo + 4] + w2 * bData[co + 4]
                var bnz = w0 * bData[ao + 5] + w1 * bData[bo + 5] + w2 * bData[co + 5]
                val bnLen = sqrt(bnx * bnx + bny * bny + bnz * bnz).coerceAtLeast(1e-5f)
                bnx /= bnLen; bny /= bnLen; bnz /= bnLen

                val dst = i * stride
                var outX: Float
                var outY: Float
                var outZ: Float
                if (lockW > 1e-5f) {
                    val targetX: Float
                    val targetY: Float
                    val targetZ: Float
                    if (seamSmoothActive) {
                        targetX = bx
                        targetY = by
                        targetZ = bz
                    } else {
                        val src = i * 6
                        targetX = snap[src] + (bx - restBodyX[i])
                        targetY = snap[src + 1] + (by - restBodyY[i])
                        targetZ = snap[src + 2] + (bz - restBodyZ[i])
                    }
                    outX = pData[dst] * (1f - lockW) + targetX * lockW
                    outY = pData[dst + 1] * (1f - lockW) + targetY * lockW
                    outZ = pData[dst + 2] * (1f - lockW) + targetZ * lockW
                } else {
                    outX = pData[dst]
                    outY = pData[dst + 1]
                    outZ = pData[dst + 2]
                }

                if (effectiveBilateralReconcile && !isGridPerimeter && er < 0.992f && seamSmoothActive) {
                    val clearEnv = smoothStep(0.80f, 0.88f, er) * (1f - smoothStep(0.955f, 0.992f, er))
                    if (clearEnv > 1e-4f) {
                        val minClear = 0.0022f * clearEnv
                        val signedClear = (outX - bx) * bnx + (outY - by) * bny + (outZ - bz) * bnz
                        if (signedClear < minClear) {
                            val lift = minClear - signedClear
                            outX += bnx * lift
                            outY += bny * lift
                            outZ += bnz * lift
                        }
                    }
                }

                pData[dst] = outX
                pData[dst + 1] = outY
                pData[dst + 2] = outZ

                if (lockW > 1e-5f) {
                    val mx = pData[dst + 3] * (1f - lockW) + bnx * lockW
                    val my = pData[dst + 4] * (1f - lockW) + bny * lockW
                    val mz = pData[dst + 5] * (1f - lockW) + bnz * lockW
                    val mLen = sqrt(mx * mx + my * my + mz * mz).coerceAtLeast(1e-5f)
                    pData[dst + 3] = mx / mLen
                    pData[dst + 4] = my / mLen
                    pData[dst + 5] = mz / mLen
                }
            }
        }

        if ((effectiveBilateralReconcile || usePelvicSeamContinuity || useInferomedialGlutealCoupling || inferomedialGlutealVolumeStrength > 1e-4f) && cache.hasOwnershipCache) {
            applyVulvaPatchInferomedialGeometricNormals(
                vulvaPatchMesh = vulvaPatchMesh,
                cache = cache,
                usePelvicSeamContinuity = usePelvicSeamContinuity,
                useInferiorGlutealReconcile = useInferiorGlutealReconcile,
                useCoreMaskSmoothAndGluteCurve = useCoreMaskSmoothAndGluteCurve,
                inferomedialGlutealVolumeStrength = inferomedialGlutealVolumeStrength,
                useDistributedGlutealVolume = useDistributedGlutealVolume
            )
        }

        if (commitPatch) {
            vulvaPatchMesh.commitVertices()
        }
    }

    /**
     * Pure arbitration output governing how 136 BPM peak leg choreography interacts with
     * independently extended legs. Extended legs never lock into bent-knee planted-heel mode
     * and receive softened adduction/knee-shift targets so user leg extension and peak pulses
     * transition smoothly without fighting.
     */
    data class PeakLegArbitration(
        val allowPlantedLeft: Boolean,
        val allowPlantedRight: Boolean,
        val leftSpreadScale: Float,
        val rightSpreadScale: Float,
        val leftKneeShiftScale: Float,
        val rightKneeShiftScale: Float
    )

    fun resolvePeakLegArbitration(
        leftExtend: Float,
        rightExtend: Float,
        requestedPlantedLeft: Boolean,
        requestedPlantedRight: Boolean
    ): PeakLegArbitration {
        val lExt = leftExtend.coerceIn(0f, 1f)
        val rExt = rightExtend.coerceIn(0f, 1f)
        val lBlend = smoothStep(0.15f, 0.72f, lExt)
        val rBlend = smoothStep(0.15f, 0.72f, rExt)
        return PeakLegArbitration(
            allowPlantedLeft = requestedPlantedLeft && lExt < 0.22f,
            allowPlantedRight = requestedPlantedRight && rExt < 0.22f,
            leftSpreadScale = 1f - 0.45f * lBlend,
            rightSpreadScale = 1f - 0.45f * rBlend,
            leftKneeShiftScale = 1f - 0.82f * lBlend,
            rightKneeShiftScale = 1f - 0.82f * rBlend
        )
    }
    /**
     * A free pose's ankle: the foot turns on the shin about the ankle's side-to-side axis, and the skin above it follows
     * by a share that grows evenly along the shin (over a longer stretch in front than at the heel, which turns as one
     * piece with the sole). The skin above the joint turns about a point part of the way up the shin toward it, so the
     * shin stays straight. A foot pointed and a foot flexed each have their own stretch; relaxed, both leave the skin
     * as it is.
     */
    private class FreeAnkle(private val joint: Vec3, private val shin: Vec3, private val front: Vec3, private val axis: Vec3, private val angle: Float) {
        // Distances along the shin from the joint (+ toward the sole): where the turn starts and is whole, at the back
        // of the ankle and in front.
        private val pointed = angle < 0f
        private val backFrom = if (pointed) -0.80f else -0.50f
        private val backTo = if (pointed) -0.25f else -0.05f
        private val frontFrom = if (pointed) -0.90f else -0.80f
        private val frontTo = if (pointed) 0.10f else 0.32f
        private val pivotShare = if (pointed) 0.75f else 0.50f

        /** The rest point and normal turned by their share into [out6] (still at rest on the shin); false: not turned. */
        fun turn(px: Float, py: Float, pz: Float, nx: Float, ny: Float, nz: Float, out6: FloatArray): Boolean {
            val vx = px - joint.x; val vy = py - joint.y; val vz = pz - joint.z
            val along = vx * shin.x + vy * shin.y + vz * shin.z
            if (along <= min(backFrom, frontFrom)) return false
            val m = smoothStep(-0.25f, 0.25f, vx * front.x + vy * front.y + vz * front.z)
            val from = backFrom + (frontFrom - backFrom) * m
            val to = backTo + (frontTo - backTo) * m
            val w = smoothStep(from, to, along)
            if (w <= 0f) return false
            val up = pivotShare * min(along, 0f)
            val cx = shin.x * up; val cy = shin.y * up; val cz = shin.z * up
            val c = cos(angle * w); val s = sin(angle * w)
            rotate(vx - cx, vy - cy, vz - cz, c, s, out6, 0)
            out6[0] += joint.x + cx; out6[1] += joint.y + cy; out6[2] += joint.z + cz
            rotate(nx, ny, nz, c, s, out6, 3)
            return true
        }

        private fun rotate(x: Float, y: Float, z: Float, c: Float, s: Float, out: FloatArray, at: Int) {
            val d = (x * axis.x + y * axis.y + z * axis.z) * (1f - c)
            out[at] = x * c + (axis.y * z - axis.z * y) * s + axis.x * d
            out[at + 1] = y * c + (axis.z * x - axis.x * z) * s + axis.y * d
            out[at + 2] = z * c + (axis.x * y - axis.y * x) * s + axis.z * d
        }

        companion object {
            fun of(sol: SideLegIkSolution): FreeAnkle? {
                if (sol.free == null || sol.isRestPose) return null
                val shin = sol.restShin.axisY
                val toe = sol.restFoot.axisY
                val axis = sol.restFoot.axisX
                // The posed foot's toe direction seen from the shin at rest.
                val turned = BlossomArmIkRig.rotWorldAxis(sol.poseShin, sol.restShin, sol.poseFoot.axisY.x, sol.poseFoot.axisY.y, sol.poseFoot.axisY.z)
                val angle = atan2(toe.cross(turned).dot(axis), toe.dot(turned))
                return FreeAnkle(sol.restFoot.origin, shin, (toe - shin * toe.dot(shin)).normalized(), axis, angle)
            }
        }
    }

    // Sweep skin, toes and nails around the same ball of the foot. The arc
    // ends tangent to the cushion so distal pads lie flat without shearing.
    private fun tuckForefoot(frame: OrthoFrame, v: FloatArray) {
        val y = frame.axisY
        val z = frame.axisZ
        val dx = v[0] - frame.origin.x
        val dy = v[1] - frame.origin.y
        val dz = v[2] - frame.origin.z
        val along = dx*y.x + dy*y.y + dz*y.z - 0.77f
        if (along <= 0f) return
        val depth = dx*z.x + dy*z.y + dz*z.z
        val radius = 0.205f
        val angle = min(along / radius, 1.5707963f)
        val c = cos(angle)
        val s = sin(angle)
        val u = (radius - depth)*s - along
        val w = (radius - depth)*(1f - c) + (along - radius*angle)
        v[0] += u*y.x + w*z.x
        v[1] += u*y.y + w*z.y
        v[2] += u*y.z + w*z.z
        val ny = v[3]*y.x + v[4]*y.y + v[5]*y.z
        val nz = v[3]*z.x + v[4]*z.y + v[5]*z.z
        val tangent = if (c > 0f) ny * radius / (radius - depth).coerceAtLeast(0.05f) else ny
        val a = tangent*c - nz*s - ny
        val b = tangent*s + nz*c - nz
        v[3] += a*y.x + b*z.x
        v[4] += a*y.y + b*z.y
        v[5] += a*y.z + b*z.z
    }

}
// AI Studio sync refresh 2026-12-22
// AI Studio sync refresh 2 2026-12-22
