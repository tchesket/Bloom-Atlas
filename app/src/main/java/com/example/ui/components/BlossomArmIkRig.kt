package com.example.ui.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time 60 FPS 2-Bone Analytical Inverse Kinematics (IK) & Articulated Hand/Finger Skinning Rig
 * for Blossom v5.0 ("Ask Blossom to Spread" self-assistance pose).
 *
 * Guarantees:
 *  - Exact bone-length preservation (|E - S| == L1, |W - E| == L2) across the entire 0.0 -> 1.0 arc
 *  - Progressive anatomical forearm pronation twist from elbow to wrist (zero candy-wrapper pinch)
 *  - Disjoint vertex membership from [BlossomSdfBodyBuilder.LegSkinCache] (legs & arms animate independently)
 *  - Multi-joint MCP / PIP / DIP phalanx flexion on all 10 sculpted fingers + 10 locked 3D fingernails
 *  - Strictly right-handed orthonormal joint frames (det = +1) preserving outward CCW winding on both sides
 */
/**
 * Independent expressive arm poses supported on either Left (`side = -1`) or Right (`side = +1`) arm.
 * Can be composed freely across left and right arms (e.g., Left `SPREAD_LABIA_1H_V` + Right `GRAB_BREAST`).
 */
enum class BlossomArmPose(val displayLabel: String, val wireLabel: String) {
    REST("Rest", "resting"),
    SPREAD_LABIA_2H("2-Hand Spread", "two-hand labia spread"),
    SPREAD_LABIA_1H_V("V-Spread", "one-hand V labia spread"),
    GRAB_BREAST("Grab Breast", "holding breast"),
    HAND_OVER_MOUTH("Over Mouth", "hand over mouth"),
    UPPER_CHEST_REST("Upper Chest", "resting on upper chest"),
    RUB_CLITORIS("Clit Rub", "rubbing clitoral hood in circles"),
    HOLD_TOY("Toy", "holding the toy and moving it in and out")
}

internal object BlossomArmIkRig {

    /**
     * Calibrated self-spread targets (originally aligned in v19.0 with 40% vulva elastic resistance;
     * preserved unchanged as live defaults evolved through v38.0).
     */
    const val SELF_SPREAD_OUTER_TARGET = 0.56f
    const val SELF_SPREAD_INNER_TARGET = 0.60f
    const val ONE_HAND_V_HOOD_LIFT_TARGET = 0.34f
    const val BREAST_GRAB_SHIFT_X_MAG = 0.24f
    const val BREAST_GRAB_SHIFT_Y_MAG = 0.16f

    // Shared outer-labial index fingertip pad contact reference constants (y = +0.165 sits on upper-mid outer labium)
    internal const val LABIAL_CONTACT_Y = 0.165f
    internal const val LABIAL_CONTACT_LATERAL_BIAS = 0.014f
    internal const val LABIAL_CONTACT_ALMOND_CURVE = 0.8283435f
    internal const val LABIAL_CONTACT_REST_CREST_X = 0.2073413f

    // Exact rest arm joint anchors matching BlossomSdfBodyBuilder.evaluateBodySdf()
    const val SHOULDER_AX = 1.34f
    const val SHOULDER_Y = 4.40f
    val SHOULDER_Z: Float = BlossomBodyBuilder.mattressSurfaceZ(4.54f) + 0.52f

    const val ELBOW_AX = 2.26f
    const val ELBOW_Y = 2.28f
    val ELBOW_Z: Float = BlossomBodyBuilder.mattressSurfaceZ(2.28f) + 0.36f

    const val WRIST_AX = 2.34f
    const val WRIST_Y = 0.42f
    val WRIST_Z: Float = BlossomBodyBuilder.mattressSurfaceZ(0.42f) + 0.195f

    const val PALM_TIP_AX = 2.41f
    const val PALM_TIP_Y = -0.45f
    val PALM_TIP_Z: Float = BlossomBodyBuilder.mattressSurfaceZ(0.00f) + 0.185f

    val UPPER_ARM_LEN: Float = dist3(
        SHOULDER_AX, SHOULDER_Y, SHOULDER_Z,
        ELBOW_AX, ELBOW_Y, ELBOW_Z
    )
    val FOREARM_LEN: Float = dist3(
        ELBOW_AX, ELBOW_Y, ELBOW_Z,
        WRIST_AX, WRIST_Y, WRIST_Z
    )

    internal data class Vec3(val x: Float, val y: Float, val z: Float) {
        operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
        operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
        operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
        fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z
        fun cross(o: Vec3): Vec3 = Vec3(
            y * o.z - z * o.y,
            z * o.x - x * o.z,
            x * o.y - y * o.x
        )
        fun len(): Float = sqrt(x * x + y * y + z * z)
        fun normalized(): Vec3 {
            val l = len()
            return if (l > 1e-6f) Vec3(x / l, y / l, z / l) else Vec3(0f, 1f, 0f)
        }
    }

    internal data class OrthoFrame(
        val origin: Vec3,
        val axisX: Vec3,
        val axisY: Vec3,
        val axisZ: Vec3
    ) {
        /** Expresses a world point in local frame coordinates. */
        fun worldToLocalPoint(px: Float, py: Float, pz: Float): Vec3 {
            val dx = px - origin.x
            val dy = py - origin.y
            val dz = pz - origin.z
            return Vec3(
                dx * axisX.x + dy * axisX.y + dz * axisX.z,
                dx * axisY.x + dy * axisY.y + dz * axisY.z,
                dx * axisZ.x + dy * axisZ.y + dz * axisZ.z
            )
        }

        /** Maps a local point back to world coordinates. */
        fun localToWorldPoint(lx: Float, ly: Float, lz: Float): Vec3 = Vec3(
            origin.x + axisX.x * lx + axisY.x * ly + axisZ.x * lz,
            origin.y + axisX.y * lx + axisY.y * ly + axisZ.y * lz,
            origin.z + axisX.z * lx + axisY.z * ly + axisZ.z * lz
        )

        /** Expresses a world normal vector in local frame coordinates. */
        fun worldToLocalDir(nx: Float, ny: Float, nz: Float): Vec3 = Vec3(
            nx * axisX.x + ny * axisX.y + nz * axisX.z,
            nx * axisY.x + ny * axisY.y + nz * axisY.z,
            nx * axisZ.x + ny * axisZ.y + nz * axisZ.z
        )

        /** Maps a local direction vector back to world coordinates. */
        fun localToWorldDir(lx: Float, ly: Float, lz: Float): Vec3 = Vec3(
            axisX.x * lx + axisY.x * ly + axisZ.x * lz,
            axisX.y * lx + axisY.y * ly + axisZ.y * lz,
            axisX.z * lx + axisY.z * ly + axisZ.z * lz
        )

        /** Rotates axisX & axisZ around axisY by angleRad (anatomical forearm pronation/supination). */
        fun rotatedAroundY(angleRad: Float): OrthoFrame {
            if (abs(angleRad) < 1e-5f) return this
            val c = cos(angleRad)
            val s = sin(angleRad)
            val rx = axisX * c + axisZ * s
            val rz = axisZ * c - axisX * s
            return OrthoFrame(origin, rx, axisY, rz)
        }
    }

    internal data class ArmPoseContext(
        val liveOuterSpread: Float = 0f,
        val contactTarget: Vec3? = null,
        val leftContactTarget: Vec3? = null,
        val rightContactTarget: Vec3? = null,
        val breastSize: Float = 0.50f,
        val breastBoost: Float = 0f,
        val breastShiftX: Float = 0f,
        val breastShiftY: Float = 0f,
        val headTurn: Float = 0f,
        val headPitch: Float = 0f,
        val headRollOffset: Float = 0f,
        val dualHandOverMouthBlend: Float = 0f,
        val dualUpperChestBlend: Float = 0f,
        val clitoralContactTarget: Vec3? = null,
        val clitoralRubAngleRad: Float = 0f,
        val clitoralRubRadiusScale: Float = 0f,
        val breastAsymmetry: Boolean = false,
        /** Where the hand holds the vibrator or dildo (HOLD_TOY), or null when there is none. */
        val toyGrip: Vec3? = null
    )

    internal data class SideArmIkSolution(
        val side: Float,
        val shoulder: Vec3,
        val elbow: Vec3,
        val wrist: Vec3,
        val restUpper: OrthoFrame,
        val poseUpper: OrthoFrame,
        val restForearm: OrthoFrame,
        val poseForearm: OrthoFrame,
        val restHand: OrthoFrame,
        val poseHand: OrthoFrame,
        val wristTwistRad: Float,
        val fingerCurlWeight: Float,
        val poseProgress: Float,
        val fingerMicroCurl: Float = 0f,
        val isActivePose: Boolean = false,
        val pose: BlossomArmPose = BlossomArmPose.REST,
        val fromPose: BlossomArmPose = BlossomArmPose.REST,
        val poseTransition: Float = 1f,
        val isAllFours: Boolean = false
    ) {
        // The wrist and hand frame are in torso space. Clip against the table
        // in that same space before the renderer applies the support angle.
        fun tableLimitZ(y: Float, padding: Float): Float {
            val n = poseHand.axisZ
            val clearance = (0.125f - padding) * BlossomBodyBuilder.ALL_FOURS_FWD_Y
            return wrist.z + (-clearance - n.y * (y - wrist.y)) / n.z
        }
    }

    internal data class FingerFlexPose(
        val mcpFlexRad: Float,
        val pipFlexRad: Float,
        val dipFlexRad: Float,
        val splayRad: Float,
        val rollRad: Float = 0f
    )

    class ArmSkinCache(
        val bodyVertIndices: IntArray,
        val bodyBasePosNorm: FloatArray,
        val bodySides: FloatArray,
        val wTorso: FloatArray,
        val wUpper: FloatArray,
        val wForearm: FloatArray,
        val wHand: FloatArray,
        val hForearm: FloatArray,
        val wClavicle: FloatArray = FloatArray(bodyVertIndices.size),
        val wAxilla: FloatArray = FloatArray(bodyVertIndices.size),
        val armpit: ArmpitRelax? = null
    ) {
        /** Her upper arms' skin round their bones ([MuscleFirming]). */
        internal val muscles: MuscleFirming.Limb by lazy { MuscleFirming.upperArms(bodyBasePosNorm, bodySides) }

        // Share the solved elbows with the linen contact shadow pass.
        @Volatile var lastLeftElbowPos: Vec3 = Vec3(-ELBOW_AX, ELBOW_Y, ELBOW_Z)
        @Volatile var lastRightElbowPos: Vec3 = Vec3(ELBOW_AX, ELBOW_Y, ELBOW_Z)
        // v64.0 Live solved wrist & palm center coordinates so GPU breathing translates hands rigidly
        // and distributes breathing smoothly along the forearm without torso-wall slicing or x=0 sign flips.
        @Volatile var lastLeftWristPos: Vec3 = Vec3(-WRIST_AX, WRIST_Y, WRIST_Z)
        @Volatile var lastRightWristPos: Vec3 = Vec3(WRIST_AX, WRIST_Y, WRIST_Z)
        // Her wrists as posed, in her upper body's frame ([NaturalMotion.wristAt]).
        @Volatile var posedLeftWrist: Vec3 = lastLeftWristPos
        @Volatile var posedRightWrist: Vec3 = lastRightWristPos
        @Volatile var lastLeftPalmPos: Vec3 = Vec3(-PALM_TIP_AX, (WRIST_Y + PALM_TIP_Y) * 0.5f, PALM_TIP_Z)
        @Volatile var lastRightPalmPos: Vec3 = Vec3(PALM_TIP_AX, (WRIST_Y + PALM_TIP_Y) * 0.5f, PALM_TIP_Z)

        /** A copy of [liveBodyData] with every arm vertex back at its rest position and normal. */
        fun restBodyVertexData(liveBodyData: FloatArray): FloatArray {
            val out = liveBodyData.copyOf()
            val stride = DynamicGlMesh.FLOATS_PER_VERTEX
            for (k in bodyVertIndices.indices) {
                System.arraycopy(bodyBasePosNorm, k * 6, out, bodyVertIndices[k] * stride, 6)
            }
            return out
        }
    }

    /**
     * Precomputes smooth shoulder/elbow/wrist skinning weights over Blossom's unified SDF body mesh.
     * Strictly excludes torso interior, breasts, vulva, buttocks, and ALL leg vertices so [ArmSkinCache]
     * and [BlossomSdfBodyBuilder.LegSkinCache] are 100% disjoint!
     */
    fun buildArmSkinCache(bodyMesh: DynamicGlMesh): ArmSkinCache {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData
        val nVerts = bodyMesh.vertexCount

        val idxBuf = IntArray(nVerts)
        val sideBuf = FloatArray(nVerts)
        val wTorsoBuf = FloatArray(nVerts)
        val wUpperBuf = FloatArray(nVerts)
        val wForearmBuf = FloatArray(nVerts)
        val wHandBuf = FloatArray(nVerts)
        val hForBuf = FloatArray(nVerts)
        val wClavBuf = FloatArray(nVerts)
        val wAxillaBuf = FloatArray(nVerts)
        var count = 0

        val elbowSlope = 0.5f * ((ELBOW_AX - SHOULDER_AX) / (SHOULDER_Y - ELBOW_Y) +
            (WRIST_AX - ELBOW_AX) / (ELBOW_Y - WRIST_Y))
        for (i in 0 until nVerts) {
            val base = i * stride
            val x = bData[base]
            val y = bData[base + 1]
            val z = bData[base + 2]

            val ax = abs(x)
            // Quick bounding box rejection (includes clavicle/trapezius/axilla girdle while staying
            // 100% disjoint from HeadRigCache/HeadNeckHairBetaCache neck vertices & LegSkinCache!)
            if (ax < 0.30f || y < -0.85f || y > 5.04f) continue
            // Guarantee 100% disjoint membership from LegSkinCache via the shared resting-hand corridor
            if (y <= 0.44f && !BlossomSdfBodyBuilder.isRestingHandOrDistalForearm(ax, y, z)) continue
            // Guarantee 100% disjoint membership from HeadRigCache & HeadNeckHairBetaCache neck vertices
            val inNeckExclusion = (ax < 0.64f && y >= 4.64f)

            // Continuous SDF ownership weight (ZERO hard spatial cutoffs -> ZERO arm-to-table skin spikes!)
            // Faded out before the |x| = 0.96 cut, where it was still up to ~0.2 at the shoulder and armpit: the step
            // between a vertex that followed the raised arm and its neighbour that stayed put showed as a sawtooth.
            // Gently taper armEnable on the medial superior trapezius/acromion ridge so it glides smoothly
            // with the clavicle into the deltoid cap without creating a hard weight cliff across the top of the shoulder.
            val superiorTrapFade = 1f - 0.72f * smoothStep(SHOULDER_Y + 0.16f, SHOULDER_Y + 0.50f, y) *
                (1f - smoothStep(SHOULDER_AX - 0.10f, SHOULDER_AX + 0.30f, ax))
            val armEnable = if (ax >= 0.96f) {
                BlossomSdfBodyBuilder.evaluateArmVsTorsoWeight(x, y, z) *
                    smoothStep(0.96f, ARM_WEIGHT_FADE_END_AX, ax) *
                    superiorTrapFade
            } else 0f

            // v67.0 Smooth anatomical clavicle / shoulder-girdle participation weight (sternoclavicular root -> acromion)
            // Strictly excludes neck, breasts (y < 4.18 medially), and posterior mattress-resting back
            val wClav = if (!inNeckExclusion && y in 4.02f..5.04f && ax in 0.30f..1.85f) {
                val matZ = BlossomBodyBuilder.mattressSurfaceZ(y)
                val zAboveMat = smoothStep(matZ + 0.08f, matZ + 0.56f, z)
                val clavY = smoothStep(4.06f, 4.46f, y) * (1f - smoothStep(4.88f, 5.04f, y))
                val clavLat = smoothStep(0.32f, 0.72f, ax) * (1f - smoothStep(1.42f, 1.82f, ax))
                // Keep medial breast upper-slope below y=4.34 clear when ax < 1.05
                val breastClear = smoothStep(4.12f, 4.42f, y) + (1f - smoothStep(4.12f, 4.42f, y)) * smoothStep(0.96f, 1.24f, ax)
                // Taper smoothly inside neck exclusion edge so zero discontinuity near ax = 0.64, y = 4.64
                val neckBorderEase = if (y >= 4.58f) smoothStep(0.64f, 0.86f, ax) else 1f
                (clavY * clavLat * zAboveMat * breastClear.coerceIn(0f, 1f) * neckBorderEase).coerceIn(0f, 1f)
            } else 0f

            // v67.0 Smooth anterior axillary fold / underarm soft-tissue volume-preservation weight
            val wAxilla = if (!inNeckExclusion && y in 3.74f..4.66f && ax in 0.96f..1.66f) {
                val axY = smoothStep(3.76f, 4.10f, y) * (1f - smoothStep(4.36f, 4.64f, y))
                val axLat = smoothStep(0.98f, 1.24f, ax) * (1f - smoothStep(1.42f, 1.66f, ax))
                val axAnt = smoothStep(SHOULDER_Z - 0.24f, SHOULDER_Z + 0.20f, z)
                (axY * axLat * axAnt).coerceIn(0f, 1f)
            } else 0f

            // Relaxed armpit and shoulder-junction skin is rewritten every frame so relaxation never accumulates.
            if (armEnable <= 0.001f && wClav <= 0.004f && wAxilla <= 0.004f &&
                armpitRelaxMask(ax, y, z) <= 0.001f && shoulderFairMask(ax, y, z) <= 0.001f
            ) continue

            // Normalized parameter along forearm (E -> W) for progressive anatomical pronation twist
            val (hFa, _) = closestSegmentParamAndDist(
                ax, y, z,
                ELBOW_AX, ELBOW_Y, ELBOW_Z,
                WRIST_AX, WRIST_Y, WRIST_Z
            )

            // Smooth multi-bone weights along the Shoulder -> Elbow -> Wrist -> Palm chain
            // Follow the bisector of the two shafts across the elbow. Spread
            // rotation over the extensor surface while retaining the inner fold.
            val elbowAxis = y - ELBOW_Y - elbowSlope * (ax - ELBOW_AX)
            val blendSpan = 0.38f + 0.12f * smoothStep(0.18f, -0.24f, z - ELBOW_Z)
            val toForearm = smoothStep(blendSpan, -blendSpan, elbowAxis)
            // Wrist transition centered around WRIST_Y (blended over +-0.28 for silky volume-preserving bend)
            val toHand = smoothStep(WRIST_Y + 0.28f, WRIST_Y - 0.28f, y)

            val rawHand = toHand
            val rawForearm = toForearm * (1f - toHand)
            val rawUpper = 1f - toForearm

            val wT = 1f - armEnable
            val wU = rawUpper * armEnable
            val wF = rawForearm * armEnable
            val wH = rawHand * armEnable
            val sumW = (wT + wU + wF + wH).coerceAtLeast(1e-5f)

            idxBuf[count] = i
            sideBuf[count] = if (x >= 0f) 1f else -1f
            wTorsoBuf[count] = wT / sumW
            wUpperBuf[count] = wU / sumW
            wForearmBuf[count] = wF / sumW
            wHandBuf[count] = wH / sumW
            hForBuf[count] = if (toHand > 0.99f) 1f else hFa
            wClavBuf[count] = wClav
            wAxillaBuf[count] = wAxilla
            count++
        }

        val indices = idxBuf.copyOf(count)
        val basePosNorm = FloatArray(count * 6)
        for (k in 0 until count) {
            val src = indices[k] * stride
            val dst = k * 6
            basePosNorm[dst] = bData[src]
            basePosNorm[dst + 1] = bData[src + 1]
            basePosNorm[dst + 2] = bData[src + 2]
            basePosNorm[dst + 3] = bData[src + 3]
            basePosNorm[dst + 4] = bData[src + 4]
            basePosNorm[dst + 5] = bData[src + 5]
        }

        return ArmSkinCache(
            bodyVertIndices = indices,
            bodyBasePosNorm = basePosNorm,
            bodySides = sideBuf.copyOf(count),
            wTorso = wTorsoBuf.copyOf(count),
            wUpper = wUpperBuf.copyOf(count),
            wForearm = wForearmBuf.copyOf(count),
            wHand = wHandBuf.copyOf(count),
            hForearm = hForBuf.copyOf(count),
            wClavicle = wClavBuf.copyOf(count),
            wAxilla = wAxillaBuf.copyOf(count),
            armpit = buildArmpitRelax(bodyMesh, indices)
        )
    }

    /**
     * The armpit's skin, relaxed after skinning while an arm is raised. Raising the arm forward sweeps its inner
     * surface past the front of the armpit (the pectoral fold, which stays with the chest), and no share of the arm's
     * turn per vertex keeps that from folding the skin through itself there: the change from chest to arm would have
     * to spread over more than the armpit's own width. So the displacement skinning gives each vertex there is
     * smoothed over its neighbours (a few dozen Jacobi steps), which turns the fold into a stretched, rounded hollow.
     *
     * Local vertex numbering: the [relaxCount] relaxed vertices first, then their neighbours (fixed). [mesh] maps a
     * local index to the body mesh's; [rest] holds their rest positions; [nbrStart]/[nbr] and [triStart]/[tri] are
     * each relaxed vertex's neighbours and incident triangles (local indices, mesh winding).
     */
    class ArmpitRelax(
        val relaxCount: Int,
        val mesh: IntArray,
        val rest: FloatArray,
        val mask: FloatArray,
        val fairMask: FloatArray,
        val side: FloatArray,
        val nbrStart: IntArray,
        val nbr: IntArray,
        val triStart: IntArray,
        val tri: IntArray
    ) {
        val d = FloatArray(mesh.size * 3)
        val d2 = FloatArray(mesh.size * 3)
    }

    /** Where (rest coordinates) the armpit's skin is relaxed, 0..1. */
    internal fun armpitRelaxMask(ax: Float, y: Float, z: Float): Float =
        smoothStep(3.38f, 3.72f, y) * (1f - smoothStep(4.24f, 4.46f, y)) *
            smoothStep(0.95f, 1.12f, ax) * (1f - smoothStep(1.44f, 1.62f, ax)) *
            (1f - smoothStep(-0.82f, -0.60f, z)) * smoothStep(-1.66f, -1.44f, z)

    /**
     * Volume-preserving Taubin fairing zone covering the superior acromion/deltoid bridge and proximal
     * upper-arm exit so raised-arm poses never form a top-of-shoulder V-notch or pinched armpit waist.
     */
    internal fun shoulderFairMask(ax: Float, y: Float, z: Float): Float {
        val supBridge = smoothStep(4.06f, 4.38f, y) * (1f - smoothStep(5.12f, 5.32f, y)) *
            smoothStep(1.04f, 1.24f, ax) * (1f - smoothStep(1.72f, 1.96f, ax)) *
            (1f - smoothStep(-0.52f, -0.30f, z)) * smoothStep(-1.68f, -1.42f, z)
        val proxExit = smoothStep(3.36f, 3.72f, y) * (1f - smoothStep(4.42f, 4.72f, y)) *
            smoothStep(1.22f, 1.44f, ax) * (1f - smoothStep(1.70f, 1.94f, ax)) *
            (1f - smoothStep(-0.56f, -0.34f, z)) * smoothStep(-1.72f, -1.48f, z)
        return max(supBridge, proxExit)
    }

    internal fun buildArmpitRelax(bodyMesh: DynamicGlMesh, skinned: IntArray): ArmpitRelax? {
        val nIdx = bodyMesh.indexCount
        if (nIdx < 3) return null
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val v = bodyMesh.vertexData
        fun index(i: Int): Int = if (bodyMesh.usesIntIndices) bodyMesh.intIndexBuffer!!.get(i) else (bodyMesh.indexBuffer.get(i).toInt() and 0xffff)
        val nV = bodyMesh.vertexCount
        val maskOf = FloatArray(nV)
        val fairOf = FloatArray(nV)
        val relaxed = ArrayList<Int>()
        val isSkinned = BooleanArray(nV)
        for (i in skinned) isSkinned[i] = true
        for (i in 0 until nV) {
            // Only skinned vertices: the skinning rewrites them every frame, so the relaxation never accumulates.
            if (!isSkinned[i]) continue
            val ax = abs(v[i * stride]); val vy = v[i * stride + 1]; val vz = v[i * stride + 2]
            val pitM = armpitRelaxMask(ax, vy, vz)
            // Softly continue the anterior axillary crease unfolding up through the deltopectoral groove
            // and across the acromial top so the shoulder rounds into a gentle curve with no top V-notch.
            val supCrease = 0.62f * smoothStep(4.14f, 4.44f, vy) * (1f - smoothStep(5.06f, 5.26f, vy)) *
                smoothStep(1.08f, 1.26f, ax) * (1f - smoothStep(1.58f, 1.82f, ax)) *
                (1f - smoothStep(-0.58f, -0.36f, vz)) * smoothStep(-1.48f, -1.18f, vz)
            // Feather the anterior axillary fold edge smoothly into the upper-lateral chest wall so
            // no sharp pinch forms where the underarm meets the lateral breast contour.
            val antFold = 0.36f * smoothStep(3.46f, 3.74f, vy) * (1f - smoothStep(4.26f, 4.50f, vy)) *
                smoothStep(1.06f, 1.24f, ax) * (1f - smoothStep(1.48f, 1.66f, ax)) *
                smoothStep(-0.92f, -0.72f, vz) * (1f - smoothStep(-0.54f, -0.36f, vz))
            val m = max(pitM, max(supCrease, antFold))
            val fm = shoulderFairMask(ax, vy, vz)
            if (m > 0.001f || fm > 0.001f) { maskOf[i] = m; fairOf[i] = fm; relaxed += i }
        }
        if (relaxed.isEmpty()) return null
        val local = HashMap<Int, Int>()
        val meshList = ArrayList<Int>(relaxed)
        for ((li, mi) in relaxed.withIndex()) local[mi] = li
        val nbrSets = Array(relaxed.size) { LinkedHashSet<Int>() }
        val triLists = Array(relaxed.size) { ArrayList<Int>() }
        fun localOf(mi: Int): Int = local.getOrPut(mi) { meshList += mi; meshList.size - 1 }
        for (t in 0 until nIdx / 3) {
            val a = index(3 * t); val b = index(3 * t + 1); val c = index(3 * t + 2)
            if (maskOf[a] <= 0f && maskOf[b] <= 0f && maskOf[c] <= 0f &&
                fairOf[a] <= 0f && fairOf[b] <= 0f && fairOf[c] <= 0f
            ) continue
            val la = localOf(a); val lb = localOf(b); val lc = localOf(c)
            for ((p, q, r) in listOf(Triple(la, lb, lc), Triple(lb, lc, la), Triple(lc, la, lb))) {
                if (p < relaxed.size) {
                    nbrSets[p].add(q); nbrSets[p].add(r)
                    triLists[p].add(la); triLists[p].add(lb); triLists[p].add(lc)
                }
            }
        }
        val mesh = meshList.toIntArray()
        val rest = FloatArray(mesh.size * 3)
        for (li in mesh.indices) for (k in 0..2) rest[li * 3 + k] = v[mesh[li] * stride + k]
        val nbrStart = IntArray(relaxed.size + 1)
        val triStart = IntArray(relaxed.size + 1)
        for (i in relaxed.indices) {
            nbrStart[i + 1] = nbrStart[i] + nbrSets[i].size
            triStart[i + 1] = triStart[i] + triLists[i].size
        }
        val nbr = IntArray(nbrStart[relaxed.size])
        val tri = IntArray(triStart[relaxed.size])
        for (i in relaxed.indices) {
            var o = nbrStart[i]; for (q in nbrSets[i]) nbr[o++] = q
            o = triStart[i]; for (q in triLists[i]) tri[o++] = q
        }
        return ArmpitRelax(
            relaxCount = relaxed.size,
            mesh = mesh,
            rest = rest,
            mask = FloatArray(relaxed.size) { maskOf[relaxed[it]] },
            fairMask = FloatArray(relaxed.size) { fairOf[relaxed[it]] },
            side = FloatArray(relaxed.size) { if (v[relaxed[it] * stride] >= 0f) 1f else -1f },
            nbrStart = nbrStart, nbr = nbr, triStart = triStart, tri = tri
        )
    }

    /**
     * Relaxes the armpit's skinned displacement on each side by [leftAmount]/[rightAmount] (0 none .. 1 full),
     * applies volume-preserving Taubin fairing across the superior shoulder bridge and proximal upper-arm exit,
     * then gives relaxed vertices area-weighted normals from their smooth surface. Writes into [bData].
     */
    internal fun relaxArmpits(r: ArmpitRelax, bData: FloatArray, leftAmount: Float, rightAmount: Float) {
        if (leftAmount <= 0.001f && rightAmount <= 0.001f) return
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val d = r.d
        val keepRest = ARMPIT_RELAX_KEEP_REST
        for (li in r.mesh.indices) {
            val o = r.mesh[li] * stride
            val d3 = li * 3
            d[d3] = bData[o] - r.rest[d3] * keepRest
            d[d3 + 1] = bData[o + 1] - r.rest[d3 + 1] * keepRest
            d[d3 + 2] = bData[o + 2] - r.rest[d3 + 2] * keepRest
        }
        val n = r.relaxCount
        val nbrStart = r.nbrStart
        val nbr = r.nbr
        val mask = r.mask
        val fairMask = r.fairMask
        val side = r.side
        val rate = ARMPIT_RELAX_RATE
        // Phase 1: Unfold the concave armpit hollow (exact existing armpit relaxation).
        repeat(ARMPIT_RELAX_STEPS) {
            for (i in 0 until n) {
                val amt = if (side[i] < 0f) leftAmount else rightAmount
                if (amt <= 0.001f) continue
                val w = mask[i] * amt * rate
                if (w <= 0f) continue
                var sx = 0f; var sy = 0f; var sz = 0f
                val a = nbrStart[i]; val b = nbrStart[i + 1]
                for (j in a until b) {
                    val q = nbr[j] * 3
                    sx += d[q]; sy += d[q + 1]; sz += d[q + 2]
                }
                val inv = 1f / (b - a).coerceAtLeast(1)
                val i3 = i * 3
                d[i3] += (sx * inv - d[i3]) * w
                d[i3 + 1] += (sy * inv - d[i3 + 1]) * w
                d[i3 + 2] += (sz * inv - d[i3 + 2]) * w
            }
        }
        // Phase 2: Shrink-free Taubin (+lambda / -mu) fairing across the shoulder-to-arm bridge and proximal exit.
        val d2 = r.d2
        if (ARMPIT_RELAX_STEPS > 0) {
            repeat(SHOULDER_FAIR_STEPS) {
                // Forward shrink step (+lambda)
                d.copyInto(d2, 0, 0, r.mesh.size * 3)
                for (i in 0 until n) {
                    val amt = if (side[i] < 0f) leftAmount else rightAmount
                    if (amt <= 0.001f) continue
                    val fm = max(fairMask[i], mask[i] * 0.45f) * amt
                    if (fm <= 0.001f) continue
                    var sx = 0f; var sy = 0f; var sz = 0f
                    val a = nbrStart[i]; val b = nbrStart[i + 1]
                    for (j in a until b) {
                        val q = nbr[j] * 3
                        sx += d2[q]; sy += d2[q + 1]; sz += d2[q + 2]
                    }
                    val inv = 1f / (b - a).coerceAtLeast(1)
                    val i3 = i * 3
                    val w = fm * SHOULDER_FAIR_LAMBDA
                    d[i3] = d2[i3] + (sx * inv - d2[i3]) * w
                    d[i3 + 1] = d2[i3 + 1] + (sy * inv - d2[i3 + 1]) * w
                    d[i3 + 2] = d2[i3 + 2] + (sz * inv - d2[i3 + 2]) * w
                }
                // Reverse inflate step (-mu) to preserve rounded convex deltoid & bicep volume
                d.copyInto(d2, 0, 0, r.mesh.size * 3)
                for (i in 0 until n) {
                    val amt = if (side[i] < 0f) leftAmount else rightAmount
                    if (amt <= 0.001f) continue
                    val fm = max(fairMask[i], mask[i] * 0.45f) * amt
                    if (fm <= 0.001f) continue
                    var sx = 0f; var sy = 0f; var sz = 0f
                    val a = nbrStart[i]; val b = nbrStart[i + 1]
                    for (j in a until b) {
                        val q = nbr[j] * 3
                        sx += d2[q]; sy += d2[q + 1]; sz += d2[q + 2]
                    }
                    val inv = 1f / (b - a).coerceAtLeast(1)
                    val i3 = i * 3
                    val w = fm * SHOULDER_FAIR_MU
                    d[i3] = d2[i3] - (sx * inv - d2[i3]) * w
                    d[i3 + 1] = d2[i3 + 1] - (sy * inv - d2[i3 + 1]) * w
                    d[i3 + 2] = d2[i3 + 2] - (sz * inv - d2[i3 + 2]) * w
                }
            }
        }
        for (i in 0 until n) {
            val amt = if (side[i] < 0f) leftAmount else rightAmount
            if (amt <= 0.001f) continue
            val o = r.mesh[i] * stride
            val i3 = i * 3
            bData[o] = r.rest[i3] * keepRest + d[i3]
            bData[o + 1] = r.rest[i3 + 1] * keepRest + d[i3 + 1]
            bData[o + 2] = r.rest[i3 + 2] * keepRest + d[i3 + 2]
        }
        // Normals from the relaxed surface (area-weighted; the mesh's winding faces out).
        for (i in 0 until n) {
            val amt = if (side[i] < 0f) leftAmount else rightAmount
            val w = (max(mask[i], fairMask[i]) * amt).coerceIn(0f, 1f)
            if (w <= 0f) continue
            var gx = 0f; var gy = 0f; var gz = 0f
            var t = r.triStart[i]
            while (t < r.triStart[i + 1]) {
                val pa = r.mesh[r.tri[t]] * stride; val pb = r.mesh[r.tri[t + 1]] * stride; val pc = r.mesh[r.tri[t + 2]] * stride
                val ux = bData[pb] - bData[pa]; val uy = bData[pb + 1] - bData[pa + 1]; val uz = bData[pb + 2] - bData[pa + 2]
                val vx = bData[pc] - bData[pa]; val vy = bData[pc + 1] - bData[pa + 1]; val vz = bData[pc + 2] - bData[pa + 2]
                gx += uy * vz - uz * vy; gy += uz * vx - ux * vz; gz += ux * vy - uy * vx
                t += 3
            }
            val o = r.mesh[i] * stride
            val nx = bData[o + 3]; val ny = bData[o + 4]; val nz = bData[o + 5]
            val gl = sqrt(gx * gx + gy * gy + gz * gz)
            if (gl < 1e-9f) continue
            val sgn = 1f / gl
            val mx = nx + (gx * sgn - nx) * w; val my = ny + (gy * sgn - ny) * w; val mz = nz + (gz * sgn - nz) * w
            val ml = sqrt(mx * mx + my * my + mz * mz).coerceAtLeast(1e-6f)
            bData[o + 3] = mx / ml; bData[o + 4] = my / ml; bData[o + 5] = mz / ml
        }
    }

    /** How far the upper arm has swung from rest (radians) before the armpit is relaxed, and by when fully. */
    private const val ARMPIT_RELAX_FROM_SWING = 0.30f
    private const val ARMPIT_RELAX_FULL_SWING = 1.10f
    internal var ARMPIT_RELAX_STEPS = 44
    /** 1: smooth the displacement skinning gave (keeps the rest shape's detail); 0: smooth the posed surface itself. */
    internal var ARMPIT_RELAX_KEEP_REST = 0f
    private const val ARMPIT_RELAX_RATE = 0.72f
    private const val SHOULDER_FAIR_STEPS = 18
    private const val SHOULDER_FAIR_LAMBDA = 0.54f
    private const val SHOULDER_FAIR_MU = 0.38f

    /**
     * Solves exact 2-bone analytical IK + natural 3-phase wrist choreography for one arm (`side = -1` left, `+1` right).
     *
     * Phases:
     *  - `0.00 -> 0.36`: Lift wrists softly off the exam mattress and arc cleanly over anterior hips (+Z)
     *  - `0.36 -> 0.64`: Glide wrists inward while pitching and seating each index pad onto the actual deformed
     *                    outer-labial surface BEFORE outward tissue spread starts at `p = 0.66`
     *  - `0.64 -> 1.00`: Track the exact deformed per-side outer-labial contact point smoothly through pull & hold
     */
    fun solveSideArmIk(
        side: Float,
        poseProgress: Float,
        liveOuterSpread: Float,
        armMicroShift: Float = 0f,
        fingerMicroCurl: Float = 0f,
        contactTarget: Vec3? = null
    ): SideArmIkSolution {
        val p = poseProgress.coerceIn(0f, 1f)
        val microArm = armMicroShift.coerceIn(-1f, 1f)
        val microFinger = fingerMicroCurl.coerceIn(0f, 1f)

        val s0 = Vec3(side * SHOULDER_AX, SHOULDER_Y, SHOULDER_Z)
        val e0 = Vec3(side * ELBOW_AX, ELBOW_Y, ELBOW_Z)
        val w0 = Vec3(side * WRIST_AX, WRIST_Y, WRIST_Z)
        val palmTip0 = Vec3(side * PALM_TIP_AX, PALM_TIP_Y, PALM_TIP_Z)

        val restUpper = buildBoneFrame(s0, e0, Vec3(0f, 0f, 1f))
        val restForearm = buildBoneFrame(e0, w0, Vec3(0f, 0f, 1f))
        val restHand = buildBoneFrame(w0, palmTip0, Vec3(0f, 0f, 1f))

        if (p <= 0.0001f && abs(microArm) <= 1e-4f && microFinger <= 1e-4f) {
            return SideArmIkSolution(
                side = side,
                shoulder = s0,
                elbow = e0,
                wrist = w0,
                restUpper = restUpper,
                poseUpper = restUpper,
                restForearm = restForearm,
                poseForearm = restForearm,
                restHand = restHand,
                poseHand = restHand,
                wristTwistRad = 0f,
                fingerCurlWeight = 0f,
                poseProgress = 0f,
                fingerMicroCurl = 0f,
                isActivePose = false
            )
        }

        // Rest-side subtle arm & finger micro-movement (strictly 2-bone length-preserving & above mattress!)
        if (p <= 0.0001f) {
            val shoulder = Vec3(
                s0.x + side * 0.014f * microArm,
                s0.y + 0.032f * abs(microArm),
                s0.z + 0.026f * abs(microArm)
            )
            var wrist = Vec3(
                w0.x - side * (0.075f * max(0f, microArm) - 0.055f * max(0f, -microArm)),
                w0.y + 0.145f * microArm,
                w0.z + 0.058f * abs(microArm) + 0.024f * microFinger
            )
            val maxReach = (UPPER_ARM_LEN + FOREARM_LEN) * 0.992f
            val minReach = abs(UPPER_ARM_LEN - FOREARM_LEN) + 0.32f
            val swVec = wrist - shoulder
            val swDistRaw = swVec.len().coerceAtLeast(1e-5f)
            val swDist = swDistRaw.coerceIn(minReach, maxReach)
            if (abs(swDist - swDistRaw) > 1e-5f) {
                wrist = shoulder + swVec * (swDist / swDistRaw)
            }
            val swDir = (wrist - shoulder) * (1f / swDist)
            val restDir = (w0 - s0).normalized()
            val restElbowOffset = (e0 - s0) - restDir * (e0 - s0).dot(restDir)
            val poleRest = restElbowOffset.normalized()
            var polePerp = poleRest - swDir * poleRest.dot(swDir)
            if (polePerp.len() < 1e-4f) {
                polePerp = Vec3(side * 0.85f, 0f, -0.52f) - swDir * (Vec3(side * 0.85f, 0f, -0.52f).dot(swDir))
            }
            polePerp = polePerp.normalized()
            val a = (UPPER_ARM_LEN * UPPER_ARM_LEN - FOREARM_LEN * FOREARM_LEN + swDist * swDist) / (2f * swDist)
            val h = sqrt((UPPER_ARM_LEN * UPPER_ARM_LEN - a * a).coerceAtLeast(0f))
            val elbow = shoulder + swDir * a + polePerp * h

            val poseUpper = buildBoneFrame(shoulder, elbow, Vec3(0f, 0f, 1f))
            val poseForearm = buildBoneFrame(elbow, wrist, Vec3(0f, 0f, 1f))
            val subtleHandDir = Vec3(
                restHand.axisY.x - side * 0.06f * microArm,
                restHand.axisY.y,
                restHand.axisY.z + 0.05f * abs(microArm) + 0.04f * microFinger
            ).normalized()
            val subtleDorsal = Vec3(
                -side * (0.14f * microArm + 0.08f * microFinger),
                0.04f * microArm,
                1.0f
            ).normalized()
            val poseHand = buildFrameFromYAndZHint(wrist, subtleHandDir, subtleDorsal)
            val wristTwist = (0.16f * microArm + 0.08f * microFinger).coerceIn(-0.35f, 0.35f)
            return SideArmIkSolution(
                side = side,
                shoulder = shoulder,
                elbow = elbow,
                wrist = wrist,
                restUpper = restUpper,
                poseUpper = poseUpper,
                restForearm = restForearm,
                poseForearm = poseForearm,
                restHand = restHand,
                poseHand = poseHand,
                wristTwistRad = wristTwist,
                fingerCurlWeight = 0f,
                poseProgress = 0f,
                fingerMicroCurl = microFinger,
                isActivePose = true
            )
        }

        // 1. Subtle natural scapular protraction + gentle lateral clearance past fuller breasts
        val reachT = smoothStep(0.05f, 0.65f, p)
        val microFade = (1f - p * 0.82f).coerceIn(0.18f, 1f)
        val shoulder = Vec3(
            s0.x + side * (0.078f * reachT + 0.012f * microArm * microFade),
            s0.y - 0.17f * reachT + 0.024f * abs(microArm) * microFade,
            s0.z + 0.24f * reachT + 0.020f * abs(microArm) * microFade
        )

        // 2. Cubic Bezier wrist approach trajectory (finishes cleanly by p = 0.64, before tissue spread starts at 0.66)
        //    Hold anchor b3 and palm orientation preserve the natural 20cb4d768a reference posture, while elevated mid-arc
        //    control points + smooth sine lift keep the hand gracefully above the anterior thigh during approach/release.
        val uArc = smoothStep(0.0f, 0.64f, p)
        val b0 = w0
        val b1 = Vec3(side * 2.58f, 1.32f, 0.92f)
        val b2 = Vec3(side * 1.62f, 1.72f, 1.82f)
        val b3 = Vec3(side * 0.80f, 1.24f, 1.07f)
        val wristArcBase = cubicBezier(b0, b1, b2, b3, uArc)
        val arcSin = sin(uArc * PI.toFloat())
        val thighClearanceLift = 0.36f * arcSin
        val wristArc = Vec3(wristArcBase.x, wristArcBase.y, wristArcBase.z + thighClearanceLift)

        val orientT = smoothStep(0.20f, 0.62f, p)
        // Begin curling ulnar fingers naturally while clearing the anterior thigh ridge, finishing before contact lock
        val fingerCurlWeight = smoothStep(0.18f, 0.58f, p)
        // Smoothly engage surface-contact lock over p = 0.46 -> 0.64 (after clearing the anterior thigh ridge,
        // and reaching full contact BEFORE outward tissue spread begins at p = 0.66)
        val contactW = smoothStep(0.46f, 0.64f, p)

        // Clamp helper strictly enforcing 2-bone reach envelope so UPPER_ARM_LEN & FOREARM_LEN remain exact
        val maxReach = (UPPER_ARM_LEN + FOREARM_LEN) * 0.985f
        val minReach = abs(UPPER_ARM_LEN - FOREARM_LEN) + 0.32f
        fun clampWristReach(candidate: Vec3): Vec3 {
            val v = candidate - shoulder
            val raw = v.len().coerceAtLeast(1e-5f)
            val clamped = raw.coerceIn(minReach, maxReach)
            return if (abs(clamped - raw) > 1e-5f) shoulder + v * (clamped / raw) else candidate
        }

        // Preserve the natural 20cb4d768a ~47 deg medial dorsal cant so palms read softly rounded from the front
        // (never edge-on) and index/middle fingers angle diagonally inward onto the outer labia majora
        val spreadRollT = smoothStep(0.64f, 1.00f, p)
        val dorsalHint = lerpVec(
            Vec3(0f, 0f, 1f),
            Vec3(-side * (0.72f + 0.05f * spreadRollT), 0.18f, 0.67f).normalized(),
            orientT
        ).normalized()

        fun buildCandidateHandFrame(candWrist: Vec3, candLabialTarget: Vec3): OrthoFrame {
            val targetHandY = (candLabialTarget - candWrist).normalized()
            val handY = lerpVec(restHand.axisY, targetHandY, orientT).normalized()
            return buildFrameFromYAndZHint(candWrist, handY, dorsalHint)
        }

        var wrist = clampWristReach(wristArc)
        // Keep the 20cb4d768a natural diagonal hand aim at hold (with smooth mid-arc lift vanishing by p = 0.64)
        var labialTarget = Vec3(side * 0.28f, -0.06f + 0.56f * arcSin, 0.445f + 0.98f * arcSin)
        var poseHand = buildCandidateHandFrame(wrist, labialTarget)

        // 3. Exact per-side outer-labial index-pad contact lock via smallest pure wrist translation:
        //    translating (wrist, labialTarget) rigidly together preserves the natural 20cb4d768a palm orientation
        //    and relaxed forearm-to-palm angle while seating the index pad flush against the deformed outer labium.
        if (contactW > 1e-4f) {
            val resolvedTarget = contactTarget ?: defaultBaselineLabialContactTarget(side, liveOuterSpread)
            val pad0 = evaluateIndexPadContactPoint(side, restHand, poseHand, fingerCurlWeight)
            val desiredPad = pad0 + (resolvedTarget - pad0) * contactW

            for (iter in 0 until 2) {
                val padNow = evaluateIndexPadContactPoint(side, restHand, poseHand, fingerCurlWeight)
                val residual = desiredPad - padNow
                if (residual.len() < 1e-4f) break
                val nextWrist = clampWristReach(wrist + residual)
                val actualShift = nextWrist - wrist
                wrist = nextWrist
                labialTarget = labialTarget + actualShift
                poseHand = buildCandidateHandFrame(wrist, labialTarget)
            }
        }

        val swVec = wrist - shoulder
        val swDist = swVec.len().coerceAtLeast(1e-5f)
        val swDir = swVec * (1f / swDist)

        // 4. Analytical Law-of-Cosines Elbow Position — elbows rest relaxed DOWN toward the exam mattress (-Z)
        val restDir = (w0 - s0).normalized()
        val restElbowOffset = (e0 - s0) - restDir * (e0 - s0).dot(restDir)
        val poleRest = restElbowOffset.normalized()
        // Wider lateral elbow sweep clears full/large breasts cleanly while keeping elbows softly resting toward exam table
        val polePose = Vec3(side * 0.66f, -0.08f, -0.75f).normalized()
        val poleBlend = lerpVec(poleRest, polePose, smoothStep(0.0f, 0.72f, p)).normalized()
        var polePerp = poleBlend - swDir * poleBlend.dot(swDir)
        if (polePerp.len() < 1e-4f) {
            polePerp = Vec3(side * 0.5f, 0f, -0.86f) - swDir * (Vec3(side * 0.5f, 0f, -0.86f).dot(swDir))
        }
        polePerp = polePerp.normalized()

        val a = (UPPER_ARM_LEN * UPPER_ARM_LEN - FOREARM_LEN * FOREARM_LEN + swDist * swDist) / (2f * swDist)
        val h = sqrt((UPPER_ARM_LEN * UPPER_ARM_LEN - a * a).coerceAtLeast(0f))
        val elbow = shoulder + swDir * a + polePerp * h

        // 5. Orthonormal Bone & Hand Frames + Exact Progressive Forearm Pronation Twist
        val poseUpper = buildBoneFrame(shoulder, elbow, Vec3(0f, 0f, 1f))
        val poseForearm = buildBoneFrame(elbow, wrist, Vec3(0f, 0f, 1f))

        // Measure smooth forearm twist angle aligning forearm dorsal normal with hand dorsal normal at the wrist
        val targetZOnForearm = (poseHand.axisZ - poseForearm.axisY * poseHand.axisZ.dot(poseForearm.axisY)).normalized()
        val cosTwist = poseForearm.axisZ.dot(targetZOnForearm).coerceIn(-1f, 1f)
        val sinTwist = (-poseForearm.axisX.dot(targetZOnForearm)).coerceIn(-1f, 1f)
        val wristTwistRad = (atan2(sinTwist, cosTwist)).coerceIn(-1.25f, 1.25f) * smoothStep(0.05f, 0.55f, p)

        return SideArmIkSolution(
            side = side,
            shoulder = shoulder,
            elbow = elbow,
            wrist = wrist,
            restUpper = restUpper,
            poseUpper = poseUpper,
            restForearm = restForearm,
            poseForearm = poseForearm,
            restHand = restHand,
            poseHand = poseHand,
            wristTwistRad = wristTwistRad,
            fingerCurlWeight = fingerCurlWeight,
            poseProgress = p,
            fingerMicroCurl = microFinger * (1f - p * 0.78f).coerceIn(0.15f, 1f),
            isActivePose = true,
            pose = BlossomArmPose.SPREAD_LABIA_2H
        )
    }

    /**
     * Generalized per-side analytical 2-bone arm IK solver supporting [BlossomArmPose.REST],
     * [BlossomArmPose.SPREAD_LABIA_2H], [BlossomArmPose.SPREAD_LABIA_1H_V], [BlossomArmPose.GRAB_BREAST],
     * and [BlossomArmPose.HAND_OVER_MOUTH] independently on Left (`side = -1`) or Right (`side = +1`) arm.
     *
     * Delegates [BlossomArmPose.SPREAD_LABIA_2H] and [BlossomArmPose.REST] directly to [solveSideArmIk]
     * so existing two-hand spread calibration remains bit-identical.
     */
    fun solveSideArmPose(
        side: Float,
        pose: BlossomArmPose,
        poseProgress: Float,
        ctx: ArmPoseContext = ArmPoseContext(),
        armMicroShift: Float = 0f,
        fingerMicroCurl: Float = 0f
    ): SideArmIkSolution {
        val p = poseProgress.coerceIn(0f, 1f)
        if (pose == BlossomArmPose.REST || p <= 0.0001f) {
            return solveSideArmIk(
                side = side,
                poseProgress = 0f,
                liveOuterSpread = ctx.liveOuterSpread,
                armMicroShift = armMicroShift,
                fingerMicroCurl = fingerMicroCurl,
                contactTarget = ctx.contactTarget
            )
        }
        if (pose == BlossomArmPose.SPREAD_LABIA_2H) {
            return solveSideArmIk(
                side = side,
                poseProgress = p,
                liveOuterSpread = ctx.liveOuterSpread,
                armMicroShift = armMicroShift,
                fingerMicroCurl = fingerMicroCurl,
                contactTarget = ctx.contactTarget
            )
        }

        val s0 = Vec3(side * SHOULDER_AX, SHOULDER_Y, SHOULDER_Z)
        val e0 = Vec3(side * ELBOW_AX, ELBOW_Y, ELBOW_Z)
        val w0 = Vec3(side * WRIST_AX, WRIST_Y, WRIST_Z)
        val palmTip0 = Vec3(side * PALM_TIP_AX, PALM_TIP_Y, PALM_TIP_Z)

        val restUpper = buildBoneFrame(s0, e0, Vec3(0f, 0f, 1f))
        val restForearm = buildBoneFrame(e0, w0, Vec3(0f, 0f, 1f))
        val restHand = buildBoneFrame(w0, palmTip0, Vec3(0f, 0f, 1f))

        val microArm = armMicroShift.coerceIn(-1f, 1f)
        val microFinger = fingerMicroCurl.coerceIn(0f, 1f)
        val microFade = (1f - p * 0.82f).coerceIn(0.18f, 1f)
        val maxReach = (UPPER_ARM_LEN + FOREARM_LEN) * 0.985f
        val minReach = abs(UPPER_ARM_LEN - FOREARM_LEN) + 0.30f

        fun clampWristReach(shoulder: Vec3, candidate: Vec3): Vec3 {
            val v = candidate - shoulder
            val raw = v.len().coerceAtLeast(1e-5f)
            val clamped = raw.coerceIn(minReach, maxReach)
            return if (abs(clamped - raw) > 1e-5f) shoulder + v * (clamped / raw) else candidate
        }

        val breastTarget = BlossomUpperBodyBuilder.evaluateBreastDomeTarget(
            side = side,
            breastSize = ctx.breastSize,
            breastBoost = ctx.breastBoost,
            asymmetry = ctx.breastAsymmetry,
            shiftX = ctx.breastShiftX,
            shiftY = ctx.breastShiftY
        )

        val shoulder: Vec3
        var wrist: Vec3
        var handAimTarget: Vec3
        val dorsalHint: Vec3
        val orientT: Float
        val fingerCurlWeight: Float
        var polePose: Vec3
        var checkBreastClearance = false

        when (pose) {
            BlossomArmPose.SPREAD_LABIA_1H_V -> {
                val reachT = smoothStep(0.05f, 0.65f, p)
                val bClear = ctx.breastSize.coerceIn(0f, 1f)
                // v71.0 Breast-size-coupled anterior-lateral shoulder protraction & anterior-lifted elbow pole so
                // the upper arm clears the lateral breast mound & ribcage at ALL breast sizes (0..1) while aligning
                // the forearm cleanly with the downward-aimed V-spread hand (smooth < 45 deg wrist angle!).
                shoulder = Vec3(
                    s0.x + side * ((0.145f + 0.085f * bClear) * reachT + 0.010f * microArm * microFade),
                    s0.y - 0.13f * reachT + 0.020f * abs(microArm) * microFade,
                    s0.z + (0.48f + 0.12f * bClear) * reachT + 0.018f * abs(microArm) * microFade
                )
                val uArc = smoothStep(0.0f, 0.64f, p)
                val arcSin = sin(uArc * PI.toFloat())
                val b0 = w0
                val b1 = Vec3(side * 2.58f, 1.56f, 1.12f)
                val b2 = Vec3(side * 1.44f, 1.98f, 1.78f)
                val b3 = Vec3(side * 0.24f, 1.34f, 1.04f)
                val wristBase = cubicBezier(b0, b1, b2, b3, uArc)
                wrist = clampWristReach(shoulder, Vec3(wristBase.x, wristBase.y, wristBase.z + 0.26f * arcSin))
                orientT = smoothStep(0.16f, 0.62f, p)
                fingerCurlWeight = smoothStep(0.16f, 0.58f, p)
                dorsalHint = lerpVec(
                    Vec3(0f, 0f, 1f),
                    Vec3(-side * 0.08f, 0.28f, 0.95f).normalized(),
                    orientT
                ).normalized()
                // Hand aims smoothly downward (-Y, -Z) along the natural forearm continuation so
                // abducted index & middle form an upside-down V with a continuous, non-kinked wrist.
                handAimTarget = Vec3(0f, 0.14f + 0.42f * arcSin, 0.24f + 0.72f * arcSin)
                // Anterior-lateral elbow pole lifts upper arm cleanly over lateral breast & aligns forearm straight into wrist
                polePose = Vec3(side * 0.50f, 0.12f, 0.85f).normalized()
                checkBreastClearance = true
            }

            BlossomArmPose.RUB_CLITORIS -> {
                val reachT = smoothStep(0.05f, 0.65f, p)
                val bClear = ctx.breastSize.coerceIn(0f, 1f)
                shoulder = Vec3(
                    s0.x + side * ((0.145f + 0.085f * bClear) * reachT + 0.010f * microArm * microFade),
                    s0.y - 0.11f * reachT + 0.020f * abs(microArm) * microFade,
                    s0.z + (0.48f + 0.12f * bClear) * reachT + 0.018f * abs(microArm) * microFade
                )
                val uArc = smoothStep(0.0f, 0.64f, p)
                val arcSin = sin(uArc * PI.toFloat())
                val b0 = w0
                val b1 = Vec3(side * 2.58f, 1.60f, 1.14f)
                val b2 = Vec3(side * 1.44f, 2.04f, 1.80f)
                val b3 = Vec3(side * 0.20f, 1.46f, 1.09f)
                val wristBase = cubicBezier(b0, b1, b2, b3, uArc)
                wrist = clampWristReach(shoulder, Vec3(wristBase.x, wristBase.y, wristBase.z + 0.26f * arcSin))
                orientT = smoothStep(0.16f, 0.62f, p)
                fingerCurlWeight = smoothStep(0.16f, 0.58f, p)
                dorsalHint = lerpVec(
                    Vec3(0f, 0f, 1f),
                    Vec3(-side * 0.06f, 0.26f, 0.96f).normalized(),
                    orientT
                ).normalized()
                handAimTarget = Vec3(0f, 0.26f + 0.42f * arcSin, 0.28f + 0.72f * arcSin)
                polePose = Vec3(side * 0.50f, 0.12f, 0.85f).normalized()
                checkBreastClearance = true
            }

            BlossomArmPose.HOLD_TOY -> {
                // Reaching down beside the hip to the toy's base: she leans in a little, the shoulder dropping and
                // coming forward for the reach.
                val reachT = smoothStep(0.05f, 0.65f, p)
                val grip = ctx.toyGrip ?: Vec3(0f, -0.25f, w0.z + 0.6f)
                shoulder = Vec3(
                    s0.x - side * 0.12f * reachT + side * 0.010f * microArm * microFade,
                    s0.y - 0.32f * reachT + 0.020f * abs(microArm) * microFade,
                    s0.z + 0.56f * reachT + 0.018f * abs(microArm) * microFade
                )
                val uArc = smoothStep(0.0f, 0.64f, p)
                val arcSin = sin(uArc * PI.toFloat())
                val b0 = w0
                val b1 = Vec3(side * 2.2f, 1.0f, w0.z + 0.9f)
                val b2 = Vec3(side * 0.9f, grip.y + 0.9f, grip.z + 0.5f)
                val b3 = Vec3(grip.x + side * TOY_WRIST_SIDE, grip.y + TOY_WRIST_UP, grip.z + 0.04f)
                val wristBase = cubicBezier(b0, b1, b2, b3, uArc)
                wrist = clampWristReach(shoulder, Vec3(wristBase.x, wristBase.y, wristBase.z + 0.20f * arcSin))
                orientT = smoothStep(0.16f, 0.62f, p)
                fingerCurlWeight = smoothStep(0.34f, 0.82f, p)
                // Palm facing in toward the shaft, the back of the hand out and up, fingers pointing toward her feet
                // past the shaft so they can wrap round it.
                dorsalHint = lerpVec(
                    Vec3(0f, 0f, 1f),
                    Vec3(side * 0.78f, 0.05f, 0.62f).normalized(),
                    orientT
                ).normalized()
                handAimTarget = Vec3(grip.x - side * 0.04f, grip.y - 0.70f, grip.z + 0.02f)
                polePose = Vec3(side * 0.62f, 0.10f, 0.78f).normalized()
                checkBreastClearance = true
            }

            BlossomArmPose.GRAB_BREAST -> {
                val reachT = smoothStep(0.05f, 0.72f, p)
                // v67.0 Natural clavicle-coupled shoulder protraction (gentle forward/slightly inward sweep)
                shoulder = Vec3(
                    s0.x + side * (0.042f * reachT + 0.010f * microArm * microFade),
                    s0.y - 0.025f * reachT + 0.018f * abs(microArm) * microFade,
                    s0.z + 0.30f * reachT + 0.018f * abs(microArm) * microFade
                )
                val uArc = smoothStep(0.0f, 0.78f, p)
                val arcSin = sin(uArc * PI.toFloat())
                val clearZ = max(w0.z + 1.24f, breastTarget.apexZ + 0.72f)
                val b0 = w0
                val b1 = Vec3(side * 2.84f, 1.92f, clearZ)
                val b2 = Vec3(side * 2.26f, 3.12f, breastTarget.apexZ + 0.84f)
                val b3 = Vec3(
                    breastTarget.apexX + side * (0.34f * breastTarget.radiusXY + 0.16f),
                    breastTarget.apexY - (0.36f * breastTarget.radiusXY + 0.20f),
                    breastTarget.apexZ + 0.12f
                )
                val wristBase = cubicBezier(b0, b1, b2, b3, uArc)
                wrist = clampWristReach(shoulder, Vec3(wristBase.x, wristBase.y, wristBase.z + 0.28f * arcSin))
                orientT = smoothStep(0.14f, 0.72f, p)
                fingerCurlWeight = smoothStep(0.28f, 0.84f, p)
                dorsalHint = lerpVec(
                    Vec3(0f, 0f, 1f),
                    Vec3(side * 0.30f, -0.18f, 0.94f).normalized(),
                    orientT
                ).normalized()
                handAimTarget = Vec3(
                    breastTarget.apexX - side * 0.20f * breastTarget.radiusXY,
                    breastTarget.apexY + 0.42f * breastTarget.radiusXY,
                    breastTarget.apexZ + 0.05f + 0.30f * arcSin
                )
                // Elbow flares cleanly outward & anteriorly (+Z) so upper arm & forearm never clip torso/ribs!
                polePose = Vec3(side * 0.88f, -0.28f, 0.36f).normalized()
            }

            BlossomArmPose.HAND_OVER_MOUTH -> {
                val (mouthOrigin, mouthFwd, mouthUp) = BlossomUpperBodyBuilder.evaluateMouthFrameWorld(
                    headTurn = ctx.headTurn,
                    headPitch = ctx.headPitch,
                    headRollOffset = ctx.headRollOffset
                )
                val mouthRight = mouthUp.cross(mouthFwd).normalized()
                val dual = ctx.dualHandOverMouthBlend.coerceIn(0f, 1f)
                val dualLayerOffset = if (side < 0f) {
                    mouthRight * (-0.08f * dual) + mouthUp * (-0.04f * dual)
                } else {
                    mouthFwd * (0.34f * dual) + mouthRight * (0.14f * dual) + mouthUp * (0.04f * dual)
                }
                val reachT = smoothStep(0.05f, 0.75f, p)
                // v67.0 Natural shoulder-girdle elevation & gentle anterior protraction while raising hand to mouth
                shoulder = Vec3(
                    s0.x + side * (0.020f * reachT + 0.010f * microArm * microFade),
                    s0.y + 0.072f * reachT + 0.016f * abs(microArm) * microFade,
                    s0.z + 0.25f * reachT + 0.016f * abs(microArm) * microFade
                )
                val uArc = smoothStep(0.0f, 0.82f, p)
                val arcSin = sin(uArc * PI.toFloat())
                val transitZ = max(mouthOrigin.z + 0.72f, breastTarget.apexZ + 0.88f)
                val b0 = w0
                val b1 = Vec3(side * 2.82f, 2.38f, max(w0.z + 1.32f, breastTarget.apexZ + 0.78f))
                val b2Base = Vec3(side * 2.02f, 4.38f, transitZ)
                val b2 = if (side > 0f && dual > 0f) b2Base + mouthFwd * (0.22f * dual) else b2Base
                val b3 = mouthOrigin + mouthFwd * 0.24f - mouthUp * 0.66f + Vec3(side * 0.38f, 0f, 0f) + dualLayerOffset
                val wristBase = cubicBezier(b0, b1, b2, b3, uArc)
                wrist = clampWristReach(shoulder, Vec3(wristBase.x, wristBase.y, wristBase.z + 0.24f * arcSin))
                orientT = smoothStep(0.16f, 0.74f, p)
                fingerCurlWeight = smoothStep(0.24f, 0.84f, p)
                dorsalHint = lerpVec(
                    Vec3(0f, 0f, 1f),
                    (mouthFwd * 0.92f + Vec3(side * 0.24f, -0.16f, 0f)).normalized(),
                    orientT
                ).normalized()
                handAimTarget = mouthOrigin + mouthFwd * (0.14f + 0.26f * arcSin) +
                    mouthUp * 0.20f + Vec3(-side * 0.08f, 0f, 0f) + dualLayerOffset
                polePose = Vec3(side * 0.88f, -0.46f, 0.12f).normalized()
                checkBreastClearance = true
            }

            BlossomArmPose.UPPER_CHEST_REST -> {
                val dual = ctx.dualUpperChestBlend.coerceIn(0f, 1f)
                val reachT = smoothStep(0.05f, 0.74f, p)
                // v67.0 Coherent upper-chest resting shoulder girdle: gentle elevation & inward/anterior protraction
                // so the clavicle, deltoid, upper arm, elbow, and forearm form one natural relaxed arc across the chest!
                shoulder = Vec3(
                    s0.x + side * (-0.018f * reachT + 0.010f * microArm * microFade),
                    s0.y + 0.068f * reachT + 0.016f * abs(microArm) * microFade,
                    s0.z + 0.27f * reachT + 0.016f * abs(microArm) * microFade
                )
                val uArc = smoothStep(0.0f, 0.80f, p)
                val arcSin = sin(uArc * PI.toFloat())
                val chestCenterX = side * (0.14f + 0.42f * dual)
                val chestCenterY = 4.24f
                val chestSurfZ = evaluateUpperChestSurfaceZ(chestCenterX, chestCenterY, breastTarget)
                val clearZ = max(w0.z + 1.18f, max(breastTarget.apexZ + 0.74f, chestSurfZ + 0.68f))
                val b0 = w0
                val b1 = Vec3(side * 2.74f, 2.24f, clearZ)
                val b2 = Vec3(side * 1.98f, 3.88f, max(breastTarget.apexZ + 0.80f, chestSurfZ + 0.72f))
                val b3 = Vec3(
                    side * (0.64f + 0.28f * dual),
                    3.96f,
                    chestSurfZ + 0.16f
                )
                val wristBase = cubicBezier(b0, b1, b2, b3, uArc)
                wrist = clampWristReach(shoulder, Vec3(wristBase.x, wristBase.y, wristBase.z + 0.22f * arcSin))
                orientT = smoothStep(0.14f, 0.74f, p)
                fingerCurlWeight = smoothStep(0.24f, 0.84f, p)
                dorsalHint = lerpVec(
                    Vec3(0f, 0f, 1f),
                    Vec3(side * 0.22f, -0.14f, 0.96f).normalized(),
                    orientT
                ).normalized()
                handAimTarget = Vec3(
                    side * (-0.18f + 0.44f * dual),
                    4.48f,
                    chestSurfZ + 0.10f + 0.26f * arcSin
                )
                // Raised anterior-lateral elbow pole aligns upper arm & forearm cleanly onto upper chest during deep breathing
                polePose = Vec3(side * 0.82f, -0.24f, 0.48f).normalized()
                checkBreastClearance = true
            }

            BlossomArmPose.REST,
            BlossomArmPose.SPREAD_LABIA_2H -> {
                return solveSideArmIk(side, p, ctx.liveOuterSpread, armMicroShift, fingerMicroCurl, ctx.contactTarget)
            }
        }

        fun buildCandidateHandFrame(candWrist: Vec3, candAim: Vec3): OrthoFrame {
            val targetHandY = (candAim - candWrist).normalized()
            val handY = lerpVec(restHand.axisY, targetHandY, orientT).normalized()
            return buildFrameFromYAndZHint(candWrist, handY, dorsalHint)
        }

        var poseHand = buildCandidateHandFrame(wrist, handAimTarget)

        // Pose-specific gentle surface seating (keeps pads right ON target without sinking inside!)
        when (pose) {
            BlossomArmPose.SPREAD_LABIA_1H_V -> {
                val contactW = smoothStep(0.46f, 0.64f, p)
                if (contactW > 1e-4f) {
                    val leftTgt = ctx.leftContactTarget ?: defaultBaselineLabialContactTarget(-1f, ctx.liveOuterSpread)
                    val rightTgt = ctx.rightContactTarget ?: defaultBaselineLabialContactTarget(+1f, ctx.liveOuterSpread)
                    val desiredMid = Vec3(
                        (leftTgt.x + rightTgt.x) * 0.5f,
                        (leftTgt.y + rightTgt.y) * 0.5f + 0.075f,
                        max(leftTgt.z, rightTgt.z) + 0.018f
                    )
                    val curMid0 = evaluateIndexMiddleVMidpoint(side, restHand, poseHand, fingerCurlWeight)
                    val targetMid = curMid0 + (desiredMid - curMid0) * contactW
                    for (iter in 0 until 2) {
                        val curMid = evaluateIndexMiddleVMidpoint(side, restHand, poseHand, fingerCurlWeight)
                        val residual = targetMid - curMid
                        if (residual.len() < 1e-4f) break
                        val nextW = clampWristReach(shoulder, wrist + residual)
                        val shift = nextW - wrist
                        wrist = nextW
                        handAimTarget = handAimTarget + shift
                        poseHand = buildCandidateHandFrame(wrist, handAimTarget)
                    }
                }
            }

            BlossomArmPose.RUB_CLITORIS -> {
                val contactW = smoothStep(0.46f, 0.64f, p)
                if (contactW > 1e-4f) {
                    val rubAmp = ctx.clitoralRubRadiusScale.coerceIn(0f, 1f)
                    val circDx = cos(ctx.clitoralRubAngleRad) * 0.036f * rubAmp
                    val circDy = sin(ctx.clitoralRubAngleRad) * 0.044f * rubAmp
                    val desiredMid = ctx.clitoralContactTarget ?: defaultClitoralRubTarget(circDx, circDy)
                    val curMid0 = evaluateIndexMiddleMidpointForPose(side, restHand, poseHand, BlossomArmPose.RUB_CLITORIS, fingerCurlWeight)
                    val targetMid = curMid0 + (desiredMid - curMid0) * contactW
                    for (iter in 0 until 2) {
                        val curMid = evaluateIndexMiddleMidpointForPose(side, restHand, poseHand, BlossomArmPose.RUB_CLITORIS, fingerCurlWeight)
                        val residual = targetMid - curMid
                        if (residual.len() < 1e-4f) break
                        val nextW = clampWristReach(shoulder, wrist + residual)
                        val shift = nextW - wrist
                        wrist = nextW
                        handAimTarget = handAimTarget + shift
                        poseHand = buildCandidateHandFrame(wrist, handAimTarget)
                    }
                }
            }

            BlossomArmPose.HOLD_TOY -> {
                val grip = ctx.toyGrip
                val contactW = smoothStep(0.50f, 0.82f, p)
                if (grip != null && contactW > 1e-4f) {
                    // The palm against the side of the shaft, the fingers curling round in front of it.
                    val desired = Vec3(grip.x + side * TOY_PALM_SIDE, grip.y + 0.04f, grip.z)
                    fun palmCenter(hand: OrthoFrame): Vec3 = hand.origin + hand.axisY * 0.42f - hand.axisZ * 0.05f
                    val cur0 = palmCenter(poseHand)
                    val target = cur0 + (desired - cur0) * contactW
                    for (iter in 0 until 3) {
                        val residual = target - palmCenter(poseHand)
                        if (residual.len() < 1e-4f) break
                        val nextW = clampWristReach(shoulder, wrist + residual)
                        val shift = nextW - wrist
                        wrist = nextW
                        handAimTarget = handAimTarget + shift
                        poseHand = buildCandidateHandFrame(wrist, handAimTarget)
                    }
                }
            }

            BlossomArmPose.GRAB_BREAST -> {
                val contactW = smoothStep(0.56f, 0.88f, p)
                if (contactW > 1e-4f) {
                    // Seat the palm cup center (between wrist & MCP knuckles) right onto the breast mound
                    // so the palm cups the breast naturally and the curled fingers wrap over the upper slope.
                    val desiredCup = Vec3(
                        breastTarget.apexX + side * 0.10f * breastTarget.radiusXY,
                        breastTarget.apexY - 0.05f * breastTarget.radiusXY,
                        breastTarget.apexZ + 0.068f
                    )
                    fun palmCupCenter(hand: OrthoFrame): Vec3 =
                        hand.origin + hand.axisY * 0.48f - hand.axisZ * 0.055f
                    val curCup0 = palmCupCenter(poseHand)
                    val targetCup = curCup0 + (desiredCup - curCup0) * contactW
                    for (iter in 0 until 2) {
                        val curCup = palmCupCenter(poseHand)
                        val residual = targetCup - curCup
                        if (residual.len() < 1e-4f) break
                        val nextW = clampWristReach(shoulder, wrist + residual)
                        val shift = nextW - wrist
                        wrist = nextW
                        handAimTarget = handAimTarget + shift
                        poseHand = buildCandidateHandFrame(wrist, handAimTarget)
                    }
                    // Ensure palm cup and palmar pads of all 5 fingers stay cleanly anterior to the breast dome
                    var maxDeficit = 0f
                    val cupPt = palmCupCenter(poseHand)
                    val cupSurfZ = BlossomUpperBodyBuilder.evaluateBreastSurfaceZAt(cupPt.x, cupPt.y, breastTarget)
                    maxDeficit = max(maxDeficit, (cupSurfZ + 0.022f) - cupPt.z)
                    for (fi in 0..4) {
                        val pad = evaluateFingerPalmarPadPoint(fi, side, restHand, poseHand, pose, fingerCurlWeight)
                        val surfZ = BlossomUpperBodyBuilder.evaluateBreastSurfaceZAt(pad.x, pad.y, breastTarget)
                        val deficit = (surfZ + 0.016f) - pad.z
                        if (deficit > maxDeficit) maxDeficit = deficit
                    }
                    if (maxDeficit > 0.001f) {
                        val lift = Vec3(0f, 0f, maxDeficit)
                        val nextW = clampWristReach(shoulder, wrist + lift)
                        val shift = nextW - wrist
                        wrist = nextW
                        handAimTarget = handAimTarget + shift
                        poseHand = buildCandidateHandFrame(wrist, handAimTarget)
                    }
                }
            }

            BlossomArmPose.HAND_OVER_MOUTH -> {
                val contactW = smoothStep(0.60f, 0.90f, p)
                if (contactW > 1e-4f) {
                    val (mouthOrigin, mouthFwd, mouthUp) = BlossomUpperBodyBuilder.evaluateMouthFrameWorld(
                        headTurn = ctx.headTurn,
                        headPitch = ctx.headPitch,
                        headRollOffset = ctx.headRollOffset
                    )
                    val mouthRight = mouthUp.cross(mouthFwd).normalized()
                    val dual = ctx.dualHandOverMouthBlend.coerceIn(0f, 1f)
                    val dualLayerOffset = if (side < 0f) {
                        mouthRight * (-0.08f * dual) + mouthUp * (-0.04f * dual)
                    } else {
                        mouthFwd * (0.34f * dual) + mouthRight * (0.14f * dual) + mouthUp * (0.04f * dual)
                    }
                    // Seat the upper palm / base of fingers cleanly in front of Blossom's lips so the
                    // cupped hand covers the mouth naturally and tracks head turn/pitch; when both hands
                    // cover the mouth, layer the right hand cleanly anterior to the left hand.
                    val desiredCover = mouthOrigin + mouthFwd * 0.145f + dualLayerOffset
                    fun mouthCoverCenter(hand: OrthoFrame): Vec3 =
                        hand.origin + hand.axisY * 0.62f - hand.axisZ * 0.055f
                    val curCover0 = mouthCoverCenter(poseHand)
                    val targetCover = curCover0 + (desiredCover - curCover0) * contactW
                    for (iter in 0 until 2) {
                        val curCover = mouthCoverCenter(poseHand)
                        val residual = targetCover - curCover
                        if (residual.len() < 1e-4f) break
                        val nextW = clampWristReach(shoulder, wrist + residual)
                        val shift = nextW - wrist
                        wrist = nextW
                        handAimTarget = handAimTarget + shift
                        poseHand = buildCandidateHandFrame(wrist, handAimTarget)
                    }
                }
            }

            BlossomArmPose.UPPER_CHEST_REST -> {
                val contactW = smoothStep(0.56f, 0.88f, p)
                if (contactW > 1e-4f) {
                    val dual = ctx.dualUpperChestBlend.coerceIn(0f, 1f)
                    val targetX = side * (0.14f + 0.42f * dual)
                    val targetY = 4.24f
                    val surfZ = evaluateUpperChestSurfaceZ(targetX, targetY, breastTarget)
                    val desiredRest = Vec3(targetX, targetY, surfZ + 0.045f)
                    fun chestPalmCenter(hand: OrthoFrame): Vec3 =
                        hand.origin + hand.axisY * 0.50f - hand.axisZ * 0.055f
                    val cur0 = chestPalmCenter(poseHand)
                    val tgt = cur0 + (desiredRest - cur0) * contactW
                    for (iter in 0 until 2) {
                        val cur = chestPalmCenter(poseHand)
                        val residual = tgt - cur
                        if (residual.len() < 1e-4f) break
                        val nextW = clampWristReach(shoulder, wrist + residual)
                        val shift = nextW - wrist
                        wrist = nextW
                        handAimTarget = handAimTarget + shift
                        poseHand = buildCandidateHandFrame(wrist, handAimTarget)
                    }
                    // Ensure palm and all 5 finger pads rest cleanly on or just above upper chest / breast slope
                    var maxDeficit = 0f
                    val palmPt = chestPalmCenter(poseHand)
                    val palmSurfZ = evaluateUpperChestSurfaceZ(palmPt.x, palmPt.y, breastTarget)
                    maxDeficit = max(maxDeficit, (palmSurfZ + 0.022f) - palmPt.z)
                    for (fi in 0..4) {
                        val pad = evaluateFingerPalmarPadPoint(fi, side, restHand, poseHand, pose, fingerCurlWeight)
                        val padSurfZ = evaluateUpperChestSurfaceZ(pad.x, pad.y, breastTarget)
                        val deficit = (padSurfZ + 0.018f) - pad.z
                        if (deficit > maxDeficit) maxDeficit = deficit
                    }
                    if (maxDeficit > 0.001f) {
                        val lift = Vec3(0f, 0f, maxDeficit)
                        val nextW = clampWristReach(shoulder, wrist + lift)
                        val shift = nextW - wrist
                        wrist = nextW
                        handAimTarget = handAimTarget + shift
                        poseHand = buildCandidateHandFrame(wrist, handAimTarget)
                    }
                }
            }

            BlossomArmPose.REST,
            BlossomArmPose.SPREAD_LABIA_2H -> Unit
        }

        // Solve exact 2-bone IK elbow with live torso / ribcage / breast SDF clearance enforcement!
        val restDir = (w0 - s0).normalized()
        val restElbowOffset = (e0 - s0) - restDir * (e0 - s0).dot(restDir)
        val poleRest = restElbowOffset.normalized()
        var poleBlend = lerpVec(poleRest, polePose, smoothStep(0.0f, 0.72f, p)).normalized()

        fun solveElbowFor(currWrist: Vec3, currPole: Vec3): Vec3 {
            val swVec = currWrist - shoulder
            val swDist = swVec.len().coerceAtLeast(1e-5f)
            val swDir = swVec * (1f / swDist)
            var polePerp = currPole - swDir * currPole.dot(swDir)
            if (polePerp.len() < 1e-4f) {
                val fb = Vec3(side * 0.85f, -0.25f, 0.45f)
                polePerp = fb - swDir * fb.dot(swDir)
            }
            polePerp = polePerp.normalized()
            val a = (UPPER_ARM_LEN * UPPER_ARM_LEN - FOREARM_LEN * FOREARM_LEN + swDist * swDist) / (2f * swDist)
            val h = sqrt((UPPER_ARM_LEN * UPPER_ARM_LEN - a * a).coerceAtLeast(0f))
            return shoulder + swDir * a + polePerp * h
        }

        var elbow = solveElbowFor(wrist, poleBlend)

        // Iterative live SDF clearance pass: pushes elbow/forearm outward (+side X, +Z) whenever any
        // upper-arm or forearm station approaches the torso, flank, ribcage, or breast dome!
        val isOneHandV = pose == BlossomArmPose.SPREAD_LABIA_1H_V || pose == BlossomArmPose.RUB_CLITORIS ||
            pose == BlossomArmPose.HOLD_TOY
        val oneHandVActive = if (isOneHandV) smoothStep(0.28f, 0.58f, p) else 0f
        val torsoClearanceRadius = 0.22f + 0.055f * oneHandVActive
        val breastClearanceMargin = 0.19f + 0.055f * oneHandVActive
        val clearIters = if (isOneHandV && oneHandVActive > 0.05f) 4 else 3
        for (iter in 0 until clearIters) {
            var worstPen = 0f
            var worstPushX = side
            var worstPushZ = 0.6f
            var wristLiftNeeded = 0f

            // Probe upper arm (starting from t=0.28 for active V-spread so proximal humerus clears lateral breast!)
            // and forearm (t = 0.05..0.82)
            val segPairs = arrayOf(
                Pair(shoulder, elbow),
                Pair(elbow, wrist)
            )
            for (segIdx in segPairs.indices) {
                val (aPt, bPt) = segPairs[segIdx]
                val tStart = if (segIdx == 0) (0.55f - 0.27f * oneHandVActive) else 0.05f
                val tEnd = if (segIdx == 0) 1.00f else 0.82f
                val steps = if (isOneHandV && oneHandVActive > 0.05f && segIdx == 0) 7 else 5
                for (k in 0..steps) {
                    val t = tStart + (tEnd - tStart) * (k.toFloat() / steps)
                    val pt = aPt + (bPt - aPt) * t
                    // Only enforce torso clearance above the pelvis where torso SDF is active
                    if (pt.y > 0.55f && pt.y < 5.10f) {
                        // Torso-only SDF check (excluding the rest arm volume itself):
                        val torsoSdf = evaluateTorsoOnlySdfApprox(pt.x, pt.y, pt.z)
                        val pen = torsoClearanceRadius - torsoSdf
                        if (pen > worstPen) {
                            worstPen = pen
                            worstPushX = side * (0.65f - 0.17f * oneHandVActive)
                            worstPushZ = 0.76f + 0.12f * oneHandVActive
                        }
                    }
                    if (checkBreastClearance && (!isOneHandV || oneHandVActive > 0.05f) &&
                        pt.y in 2.30f..4.65f && pt.x * side > -0.15f && pt.x * side < 2.05f
                    ) {
                        val bSurfZ = BlossomUpperBodyBuilder.evaluateBreastSurfaceZAt(pt.x, pt.y, breastTarget)
                        val pen = (bSurfZ + breastClearanceMargin) - pt.z
                        if (pen > worstPen) {
                            worstPen = pen
                            worstPushX = side * (if (isOneHandV) 0.45f else 0.35f)
                            worstPushZ = if (isOneHandV) 0.89f else 0.94f
                            if (!isOneHandV && segIdx == 1 && t > 0.50f) {
                                wristLiftNeeded = max(wristLiftNeeded, pen * 0.55f)
                            }
                        }
                    }
                }
            }

            if (worstPen <= 0.002f) break
            val pushScaleX = if (isOneHandV) 1.55f else 2.15f
            val pushScaleZ = if (isOneHandV) 2.25f else 2.10f
            poleBlend = (poleBlend + Vec3(worstPushX * worstPen * pushScaleX, -0.04f * worstPen, worstPushZ * worstPen * pushScaleZ)).normalized()
            if (wristLiftNeeded > 0.002f) {
                val nextW = clampWristReach(shoulder, wrist + Vec3(0f, 0f, wristLiftNeeded))
                val shift = nextW - wrist
                wrist = nextW
                handAimTarget = handAimTarget + shift
                poseHand = buildCandidateHandFrame(wrist, handAimTarget)
            }
            elbow = solveElbowFor(wrist, poleBlend)
        }

        val poseUpper = buildBoneFrame(shoulder, elbow, Vec3(0f, 0f, 1f))
        val poseForearm = buildBoneFrame(elbow, wrist, Vec3(0f, 0f, 1f))
        val targetZOnForearm = (poseHand.axisZ - poseForearm.axisY * poseHand.axisZ.dot(poseForearm.axisY)).normalized()
        val cosTwist = poseForearm.axisZ.dot(targetZOnForearm).coerceIn(-1f, 1f)
        val sinTwist = (-poseForearm.axisX.dot(targetZOnForearm)).coerceIn(-1f, 1f)
        val wristTwistRad = (atan2(sinTwist, cosTwist)).coerceIn(-1.25f, 1.25f) * smoothStep(0.05f, 0.55f, p)

        return SideArmIkSolution(
            side = side,
            shoulder = shoulder,
            elbow = elbow,
            wrist = wrist,
            restUpper = restUpper,
            poseUpper = poseUpper,
            restForearm = restForearm,
            poseForearm = poseForearm,
            restHand = restHand,
            poseHand = poseHand,
            wristTwistRad = wristTwistRad,
            fingerCurlWeight = fingerCurlWeight,
            poseProgress = p,
            fingerMicroCurl = microFinger * (1f - p * 0.78f).coerceIn(0.15f, 1f),
            isActivePose = true,
            pose = pose
        )
    }

    private fun ss(v: Float): Float {
        val t = v.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun mul(m: FloatArray, v: Vec3) =
        Vec3(m[0] * v.x + m[1] * v.y + m[2] * v.z, m[3] * v.x + m[4] * v.y + m[5] * v.z, m[6] * v.x + m[7] * v.y + m[8] * v.z)

    /** The upper arm of a free arm: its bone's direction [u] from the [shoulder] to the elbow [el], the ways a bent elbow turns the forearm ([fwd], [inn]) and the ground's [down]. */
    private class FreeUpperArm(val shoulder: Vec3, val u: Vec3, val fwd: Vec3, val inn: Vec3, val el: Vec3, val down: Vec3,
                               /** How far it is let down to the side onto the bed: 0 held up, 1 lying. */
                               val letDown: Float)

    private fun freeUpperArm(side: Float, free: FreeArm, restShoulder: Vec3, back: FreeBack?, ground: Ground, offAllFours: Boolean, bed: BackBed?): FreeUpperArm {
        val k = (PI / 180.0).toFloat()
        val raise = free.raiseDeg
        val f = raise * k
        val o = max(free.outDeg, 17f * (1f - ss((raise - 35f) / 30f))) * k
        var u = Vec3(side * sin(o), -cos(o) * cos(f), cos(o) * sin(f))
        var fwd = Vec3(0f, sin(f), cos(f))
        var inn = Vec3(-side * cos(o), -sin(o) * cos(f), sin(o) * sin(f))
        val a = ss(raise / 90f) * cos(o)
        val up = ss((max(raise * cos(o), 0f) - 90f) / 80f) + 0.6f * ss((free.outDeg - 60f) / 60f)
        val shoulder = restShoulder + Vec3(side * (0.06f * a - 0.12f * up), -0.04f * a + 0.18f * up, 0.08f * a)
        // The ground's down in her unturned frame.
        val tableUp = if (ground.isAllFours) Vec3(0f, BlossomBodyBuilder.ALL_FOURS_UP_Y, BlossomBodyBuilder.ALL_FOURS_UP_Z)
            else Vec3(ground.upX, ground.upY, ground.upZ)
        val q3 = FloatArray(3)
        val down = if (back == null) tableUp * -1f else {
            back.untipDirection(-tableUp.x, -tableUp.y, -tableUp.z, q3); Vec3(q3[0], q3[1], q3[2])
        }
        // The upper arm turned onto u2, its forward and inward with it.
        fun swingTo(u2: Vec3) {
            val axis = u.cross(u2)
            val sn = axis.len()
            if (sn > 1e-6f) {
                val ax = axis * (1f / sn)
                val cn = u.dot(u2).coerceIn(-1f, 1f)
                fun turn(v: Vec3) = v * cn + ax.cross(v) * sn + ax * (ax.dot(v) * (1f - cn))
                fwd = turn(fwd); inn = turn(inn)
            }
            u = u2
        }
        var letDown = 0f
        if (bed != null) {
            // 0. On her back an arm out to the side and not held up sinks onto the bed ([BackBed.SAG]), her elbow on it.
            // With her lower back bent her sides may be turned up from the bed: it sinks as much further.
            letDown = ss((free.outDeg - 40f) / 40f) * (1f - ss(raise / 25f))
            val sag = (bed.sag(shoulder) + max(0f, u.x * bed.up.x + u.y * bed.up.y)) * letDown
            if (sag > 0f) swingTo((u - bed.up * sag).normalized())
            val over = bed.way(u, side)
            bed.lowest(-u.dot(bed.up)) { c ->
                bed.clear(shoulder + (over * sqrt(1f - c * c) - bed.up * c) * UPPER_ARM_LEN) >= BackBed.ELBOW
            }?.let { c -> swingTo(over * sqrt(1f - c * c) - bed.up * c) }
        } else if (offAllFours) {
            // 0. Off all fours the upper arm reaches down no further than keeps the elbow 0.40 above the ground (on her
            // side the lower arm would otherwise pass under her); its forward and inward turn with it.
            val shDrawn = if (back == null) shoulder else { back.tip(shoulder.x, shoulder.y, shoulder.z, q3); Vec3(q3[0], q3[1], q3[2]) }
            val c0 = ((ground.clear(shDrawn.x, shDrawn.y, shDrawn.z) - 0.40f) / UPPER_ARM_LEN).coerceIn(-1f, 1f)
            val ud = u.dot(down)
            if (ud > c0) {
                var flat = u - down * ud
                if (flat.len() < 1e-4f) flat = fwd - down * fwd.dot(down)
                swingTo(flat.normalized() * sqrt(1f - c0 * c0) + down * c0)
            }
        }
        val el = shoulder + u * UPPER_ARM_LEN
        return FreeUpperArm(shoulder, u, fwd, inn, el, down, letDown)
    }

    /**
     * [free] with its elbow bent and its forearm turned so the wrist points to [wrist] from where its elbow is, within
     * their ranges. [wrist] as solved: in her unturned frame, on her back ([bed]) in her upper body's.
     */
    private fun aimedForearm(side: Float, free: FreeArm, wrist: Vec3, back: FreeBack?, ground: Ground, offAllFours: Boolean, bed: BackBed?): FreeArm {
        val a = freeUpperArm(side, free, Vec3(side * SHOULDER_AX, SHOULDER_Y, SHOULDER_Z), back, ground, offAllFours, bed)
        val d = (wrist - a.el).normalized()
        val deg = (180.0 / PI).toFloat()
        return free.copy(elbowDeg = (acos(a.u.dot(d).coerceIn(-1f, 1f)) * deg).coerceIn(0f, FreeArm.elbowMax(bed != null)),
            turnDeg = (atan2(d.dot(a.inn), d.dot(a.fwd)) * deg).coerceIn(FreeArm.TURN_MIN, FreeArm.turnMax(bed != null)))
    }

    /** [side]'s free arm [free] in [s] with its forearm aimed at [wrist] ([aimedForearm]). */
    internal fun aimForearm(side: Float, free: FreeArm, wrist: Vec3, s: VulvaDeformationState): FreeArm {
        if (!s.allFoursMode) return aimedForearm(side, free, wrist, null, Ground.ALL_FOURS, false, BackBed(SitUpBend.angle(s), LyingBend.of(s)))
        val pose = FreeLegPose.of(s)
        return aimedForearm(side, free, wrist, pose?.back, pose?.ground ?: Ground.ALL_FOURS, pose != null && pose.position != FreePosition.ALL_FOURS, null)
    }

    /** The free arm nearest a solved one: the angles its bones are at, within their ranges. */
    internal fun freeArmLike(sol: SideArmIkSolution, sitUpAngle: Float, lying: LyingBend? = null): FreeArm {
        val deg = (180.0 / PI).toFloat()
        val u = (sol.elbow - sol.shoulder).normalized()
        val raised = FreeArm((atan2(u.z, -u.y) * deg).coerceIn(FreeArm.RAISE_MIN, FreeArm.RAISE_MAX),
            (asin((u.x * sol.side).coerceIn(-1f, 1f)) * deg).coerceIn(0f, FreeArm.OUT_MAX), 0f)
        return aimedForearm(sol.side, raised, sol.wrist, null, Ground.ALL_FOURS, false, BackBed(sitUpAngle, lying))
    }

    /** [free]'s hand turned about its forearm to face as near the way [like]'s does as it turns. */
    internal fun withPalmLike(free: FreeArm, like: SideArmIkSolution, legs: BlossomLegIkRig.LegPairIkSolution?, sitUpAngle: Float, lying: LyingBend? = null): FreeArm {
        val a = solveBackArm(like.side, free.copy(palmDeg = 0f), legs, sitUpAngle, lying)
        val y = a.poseForearm.axisY
        val from = a.poseHand.axisZ; val to = like.poseHand.axisZ
        val palm = atan2(y.dot(from.cross(to)), from.dot(to) - y.dot(from) * y.dot(to)) * (180.0 / PI).toFloat()
        return free.copy(palmDeg = palm.coerceIn(FreeArm.PALM_MIN, FreeArm.PALM_MAX))
    }

    /**
     * A free pose's free arm ([FreeArm]): the upper arm raised and turned out from her side, the shoulder rising a
     * little as it goes overhead or out, the forearm bent at the elbow and turned about the upper arm, stopping where it
     * would meet her body or thighs ([legs]: the leg rig's solved hips and knees) and lifted off the table; the hand
     * turned by the palm angle. The frames take no roll of their own (the forearm and hand follow the upper arm's skin
     * rotation, then swing onto the forearm), so the elbow does not wring. In her unturned frame: with her lower back
     * on ([back]) the table is tilted, and the arm is drawn tipped. On her back ([bed]) it rests on the bed instead.
     */
    private fun solveFreeArm(side: Float, free: FreeArm, restShoulder: Vec3, restUpper: OrthoFrame, restForearm: OrthoFrame,
                             restHand: OrthoFrame, back: FreeBack?, legs: BlossomLegIkRig.LegPairIkSolution?,
                             ground: Ground = back?.ground ?: Ground.ALL_FOURS, offAllFours: Boolean = false, bed: BackBed? = null): SideArmIkSolution {
        val k = (PI / 180.0).toFloat()
        val e = free.elbowDeg * k
        val upperArm = freeUpperArm(side, free, restShoulder, back, ground, offAllFours, bed)
        val shoulder = upperArm.shoulder; val u = upperArm.u; val fwd = upperArm.fwd; val inn = upperArm.inn
        val el = upperArm.el; val down = upperArm.down
        val q3 = FloatArray(3)
        fun dir(t: Float) = u * cos(e) + (fwd * cos(t) + inn * sin(t)) * sin(e)
        val reach = FOREARM_LEN + 1.5f

        // 1. The forearm turns inward no further than her skin: clear of her torso and of each thigh.
        val turn = free.turnDeg * k
        var t = turn
        if (free.turnDeg > 0f && free.elbowDeg > 0f) {
            fun clear(tt: Float): Boolean {
                val d = dir(tt)
                for (j in 1..8) {
                    val q = el + d * (reach * j / 8f)
                    val w = bed?.drawn(q) ?: q
                    if (bed != null) { if (!bed.clearOfHer(q)) return false }
                    else if (evaluateTorsoOnlySdfApprox(q.x, q.y, q.z) < 0.42f) return false
                    if (legs != null) for (leg in listOf(legs.left, legs.right)) {
                        val ab = leg.knee - leg.hip
                        val s = ((w - leg.hip).dot(ab) / ab.dot(ab).coerceAtLeast(1e-6f)).coerceIn(0f, 1f)
                        val dist = (w - (leg.hip + ab * s)).len() - (0.95f + (0.62f - 0.95f) * s)
                        if (dist < 0.25f) return false
                    }
                }
                return true
            }
            var lastClear = 0f
            var blocked = Float.NaN
            for (j in 1..16) {
                val tj = turn * j / 16f
                if (!clear(tj)) { blocked = tj; break }
                lastClear = tj
            }
            if (!blocked.isNaN()) {
                var lo = lastClear
                var hi = blocked
                repeat(8) {
                    val mid = 0.5f * (lo + hi)
                    if (clear(mid)) lo = mid else hi = mid
                }
                t = lo
            }
        }
        val p = fwd * cos(t) + inn * sin(t)
        var d = dir(t)

        // 2. Lifted off the table (the ground): the forearm and hand reach down no further than keeps them 0.24 above it
        // (0.30 off all fours). On her back they lie on the bed.
        if (bed != null) {
            fun laid(c: Float): Vec3 {
                val ex = (-d.dot(bed.up) - c) / (1f - c).coerceAtLeast(1e-3f)
                val over = bed.along(d) + bed.out(side) * (1.2f * ex)
                val l = over.len()
                return (if (l < 1e-4f) bed.out(side).normalized() else over * (1f / l)) * sqrt(1f - c * c) - bed.up * c
            }
            // Straight and let down to the side, the forearm lies down past the elbow too.
            d = bed.laidDown(d.normalized(), el, upperArm.letDown * (1f - ss(free.elbowDeg / 25f)))
            bed.lowest(-d.normalized().dot(bed.up)) { c -> bed.rests(el, laid(c), reach) }?.let { c -> d = laid(c) }
        } else {
        val elDrawn = if (back == null) el else { back.tip(el.x, el.y, el.z, q3); Vec3(q3[0], q3[1], q3[2]) }
        val h = if (ground.isAllFours) (BlossomBodyBuilder.allFoursTableSurfaceZ(elDrawn.y) - elDrawn.z) * -BlossomBodyBuilder.ALL_FOURS_UP_Z
            else ground.clear(elDrawn.x, elDrawn.y, elDrawn.z)
        val c = ((h - (if (offAllFours) 0.30f else 0.24f)) / reach).coerceIn(-1f, 1f)
        val dd = d.dot(down)
        if (dd > c) {
            val ex = (dd - c) / (1f - c).coerceAtLeast(1e-3f)
            // Not normalized: on her side this is near nothing (its direction would be noise); on all fours its length is 1.
            val o2 = Vec3(side, 0f, 0f) - down * (side * down.x)
            d = ((d - down * dd) + o2 * (1.2f * ex)).normalized() * sqrt(1f - c * c) + down * c
        }
        }
        d = d.normalized()
        val wrist = el + d * FOREARM_LEN

        // 3. Frames with no roll of their own: the forearm and hand take the upper arm's skin rotation, then swing.
        val poseUpper = buildBoneFrame(shoulder, el, p)
        val tmp = SideArmIkSolution(
            side = side, shoulder = shoulder, elbow = el, wrist = wrist,
            restUpper = restUpper, poseUpper = poseUpper, restForearm = restForearm,
            poseForearm = buildBoneFrame(el, wrist, p), restHand = restHand, poseHand = restHand,
            wristTwistRad = 0f, fingerCurlWeight = 0f, poseProgress = 1f
        )
        val fr = armSkinFrames(tmp)
        val ue = FloatArray(9)
        rollThen(fr.ux, fr.uy, fr.uz, fr.rho, fr.sw, ue)
        val fy = mul(ue, restForearm.axisY)
        val bn = FloatArray(9)
        swingMatrix(fy.x, fy.y, fy.z, d.x, d.y, d.z, bn)
        fun turned(v: Vec3) = mul(bn, mul(ue, v))
        val poseForearm = OrthoFrame(el, turned(restForearm.axisX), turned(restForearm.axisY), turned(restForearm.axisZ))
        val palm = free.palmDeg * k
        val ax = poseForearm.axisY
        fun palmTurn(v: Vec3): Vec3 {
            val cp = cos(palm); val sp = sin(palm)
            return v * cp + ax.cross(v) * sp + ax * (ax.dot(v) * (1f - cp))
        }
        var poseHand = OrthoFrame(wrist, palmTurn(turned(restHand.axisX)), palmTurn(turned(restHand.axisY)), palmTurn(turned(restHand.axisZ)))
        // The hand is not quite in line with the forearm: on the bed the wrist gives until it lies flat.
        if (bed != null) {
            val hy = poseHand.axisY
            val over = bed.way(hy, side)
            bed.lowest(-hy.dot(bed.up)) { c -> bed.handRests(wrist, over * sqrt(1f - c * c) - bed.up * c) }?.let { c ->
                val flat = over * sqrt(1f - c * c) - bed.up * c
                swingMatrix(hy.x, hy.y, hy.z, flat.x, flat.y, flat.z, bn)
                poseHand = OrthoFrame(wrist, mul(bn, poseHand.axisX), mul(bn, hy), mul(bn, poseHand.axisZ))
            }
        }
        return SideArmIkSolution(
            side = side, shoulder = shoulder, elbow = el, wrist = wrist,
            restUpper = restUpper, poseUpper = poseUpper, restForearm = restForearm, poseForearm = poseForearm,
            restHand = restHand, poseHand = poseHand,
            wristTwistRad = palm, fingerCurlWeight = 0f, poseProgress = 1f, isActivePose = true, isAllFours = false
        )
    }

    /**
     * Her arm on her back posed by its angles ([BackArm]) like a free pose's free arm, resting on the bed and on her, in
     * her upper body's frame ([SitUpBend], and her lower back bent by [lying]). [legs] as her legs lie.
     */
    internal fun solveBackArm(side: Float, free: FreeArm, legs: BlossomLegIkRig.LegPairIkSolution?, sitUpAngle: Float = 0f, lying: LyingBend? = null): SideArmIkSolution {
        val s0 = Vec3(side * SHOULDER_AX, SHOULDER_Y, SHOULDER_Z)
        val e0 = Vec3(side * ELBOW_AX, ELBOW_Y, ELBOW_Z)
        val w0 = Vec3(side * WRIST_AX, WRIST_Y, WRIST_Z)
        val z = Vec3(0f, 0f, 1f)
        return solveFreeArm(side, free, s0, buildBoneFrame(s0, e0, z), buildBoneFrame(e0, w0, z),
            buildBoneFrame(w0, Vec3(side * PALM_TIP_AX, PALM_TIP_Y, PALM_TIP_Z), z), null, legs, bed = BackBed(sitUpAngle, lying))
    }

    /**
     * [named], her ready-made arm pose, given over to her dragged arm ([BackArm]) by its share: between the two her arm
     * is turned joint by joint, so it goes over the bed and around her like any dragged arm, and near [named] it
     * becomes it. Both in her upper body's frame.
     */
    internal fun withBackArm(named: SideArmIkSolution, dragged: BackArm?, legs: BlossomLegIkRig.LegPairIkSolution?, sitUpAngle: Float,
                             lying: LyingBend? = null): SideArmIkSolution {
        if (dragged == null || dragged.share <= 0f) return named
        fun posed(a: FreeArm) = solveBackArm(named.side, a, legs, sitUpAngle, lying).copy(fingerMicroCurl = named.fingerMicroCurl)
        if (dragged.share >= 1f) return posed(dragged.arm)
        val like = dragged.near ?: withPalmLike(freeArmLike(named, sitUpAngle, lying), named, legs, sitUpAngle, lying)
        val far = smoothStep(0f, 1f, dragged.share)
        fun between(a: Float, b: Float) = a + (b - a) * far
        val to = posed(FreeArm(between(like.raiseDeg, dragged.arm.raiseDeg), between(like.outDeg, dragged.arm.outDeg),
            between(like.elbowDeg, dragged.arm.elbowDeg), between(like.turnDeg, dragged.arm.turnDeg), between(like.palmDeg, dragged.arm.palmDeg)))
        val w = smoothStep(0f, NEAR_READY_MADE, dragged.share)
        val shoulder = lerpVec(named.shoulder, to.shoulder, w)
        // Each bone's frame turned the short way over.
        val upper = turnedOver(named.poseUpper, to.poseUpper, w, shoulder)
        val elbow = shoulder + upper.axisY * UPPER_ARM_LEN
        val forearm = turnedOver(named.poseForearm, to.poseForearm, w, elbow)
        val wrist = elbow + forearm.axisY * FOREARM_LEN
        val hand = turnedOver(named.poseHand, to.poseHand, w, wrist + (named.poseHand.origin - named.wrist) * (1f - w))
        return SideArmIkSolution(
            side = named.side, shoulder = shoulder, elbow = elbow, wrist = wrist,
            restUpper = named.restUpper, poseUpper = upper, restForearm = named.restForearm, poseForearm = forearm,
            restHand = named.restHand, poseHand = hand,
            wristTwistRad = named.wristTwistRad + (to.wristTwistRad - named.wristTwistRad) * w,
            fingerCurlWeight = named.fingerCurlWeight * (1f - w), poseProgress = 1f, fingerMicroCurl = named.fingerMicroCurl, isActivePose = true,
            pose = BlossomArmPose.REST, fromPose = named.pose, poseTransition = dragged.share
        )
    }

    /**
     * [sol] with its hand turned at the wrist to hang back by [trail] ([NaturalMotion]), on her back: no further down than
     * to the bed, and less the nearer the hand is to her body. In her upper body's frame.
     */
    internal fun withHandTrail(sol: SideArmIkSolution, trail: HandTrail?, sitUpAngle: Float, lying: LyingBend? = null): SideArmIkSolution {
        if (trail == null || sol.isAllFours) return sol
        val along = sol.poseHand.axisY
        val bed = BackBed(sitUpAngle, lying)
        val tip = sol.wrist + along * BackBed.HAND_LEN
        val near = ((bed.offTrunk(tip) - 0.25f) / 0.35f).coerceIn(0f, 1f)
        var t = Vec3(trail.x, trail.y, trail.z) * near
        t = t - along * t.dot(along)
        // Resting on the bed it still trails along it.
        val room = ((bed.clear(tip) - BackBed.HAND) / BackBed.HAND_LEN).coerceAtLeast(0f)
        val down = -t.dot(bed.up)
        if (down > room) t = t + bed.up * (down - room)
        if (t.len() < 1e-5f) return sol
        // And as much of it as keeps the whole hand no lower than on the bed, or than it was.
        fun turned(share: Float) = swingFrame(sol.poseHand, along, along + t * share, sol.poseHand.origin)
        fun low(f: OrthoFrame) = (1..3).minOf { bed.clear(sol.wrist + f.axisY * (BackBed.HAND_LEN * it / 3f)) }
        val least = min(low(sol.poseHand), BackBed.HAND) - 1e-3f
        var hand = turned(1f)
        if (low(hand) < least) {
            var ok = 0f; var over = 1f
            repeat(8) { val mid = 0.5f * (ok + over); if (low(turned(mid)) >= least) ok = mid else over = mid }
            hand = turned(ok)
        }
        return sol.copy(poseHand = hand)
    }

    /** The share of a dragged arm ([BackArm]) below which it becomes her ready-made one, near it by then. */
    private const val NEAR_READY_MADE = 0.35f

    /** [a] turned [w] of the way to [b] about one axis, at [origin]. */
    private fun turnedOver(a: OrthoFrame, b: OrthoFrame, w: Float, origin: Vec3): OrthoFrame {
        // The rotation taking a's axes to b's: its axis and angle.
        val m = floatArrayOf(
            b.axisX.x * a.axisX.x + b.axisY.x * a.axisY.x + b.axisZ.x * a.axisZ.x, b.axisX.x * a.axisX.y + b.axisY.x * a.axisY.y + b.axisZ.x * a.axisZ.y, b.axisX.x * a.axisX.z + b.axisY.x * a.axisY.z + b.axisZ.x * a.axisZ.z,
            b.axisX.y * a.axisX.x + b.axisY.y * a.axisY.x + b.axisZ.y * a.axisZ.x, b.axisX.y * a.axisX.y + b.axisY.y * a.axisY.y + b.axisZ.y * a.axisZ.y, b.axisX.y * a.axisX.z + b.axisY.y * a.axisY.z + b.axisZ.y * a.axisZ.z,
            b.axisX.z * a.axisX.x + b.axisY.z * a.axisY.x + b.axisZ.z * a.axisZ.x, b.axisX.z * a.axisX.y + b.axisY.z * a.axisY.y + b.axisZ.z * a.axisZ.y, b.axisX.z * a.axisX.z + b.axisY.z * a.axisY.z + b.axisZ.z * a.axisZ.z)
        val v = Vec3(m[7] - m[5], m[2] - m[6], m[3] - m[1])
        val two = v.len()
        val angle = atan2(two, m[0] + m[4] + m[8] - 1f)
        if (angle < 1e-5f) return OrthoFrame(origin, b.axisX, b.axisY, b.axisZ)
        // Turned right round (its two halves are as short): about the axis square to both bones' mean.
        val axis = if (two > 1e-4f) v * (1f / two) else a.axisZ
        val c = cos(angle * w); val sn = sin(angle * w)
        fun turn(p: Vec3) = p * c + axis.cross(p) * sn + axis * (axis.dot(p) * (1f - c))
        return OrthoFrame(origin, turn(a.axisX), turn(a.axisY), turn(a.axisZ))
    }

    /** [side]'s arm on her back as she is drawn, in her upper body's frame: her ready-made pose, sat up, and what a drag has made of it. */
    internal fun liveBackArm(side: Float, s: VulvaDeformationState): SideArmIkSolution {
        val dragged = s.backArm(side)
        val angle = SitUpBend.angle(s)
        val lying = LyingBend.of(s)
        val legs = if (dragged != null) BlossomLegIkRig.legsOf(s) else null
        if (dragged != null && dragged.share >= 1f) return solveBackArm(side, dragged.arm, legs, angle, lying)
        return withBackArm(retargetForSitUp(resolveNamedArmIkSolution(side, s), angle, lying), dragged, legs, angle, lying)
    }

    /**
     * Weight-bearing All-Fours support arm IK solver: plants Blossom's palms flat on the sloped
     * All-Fours exam table directly beneath her shoulders with fingers pointing forward toward her
     * head, thumbs facing medially inward, and soft anatomical elbow flexion pointing backward
     * toward her hips. Preserves exact `UPPER_ARM_LEN` and `FOREARM_LEN`.
     */
    internal fun solveAllFoursSupportArm(
        side: Float,
        armMicroShift: Float = 0f,
        fingerMicroCurl: Float = 0f,
        supportLevel: Float = 0f,
        back: FreeBack? = null,
        free: FreeArm? = null,
        legs: BlossomLegIkRig.LegPairIkSolution? = null,
        ground: Ground = Ground.ALL_FOURS,
        /** A free pose off all fours ([FreePosition]): its arm rules (the elbow kept off the ground, the hand 0.30). */
        offAllFours: Boolean = false
    ): SideArmIkSolution {
        val s0 = Vec3(side * SHOULDER_AX, SHOULDER_Y, SHOULDER_Z)
        val e0 = Vec3(side * ELBOW_AX, ELBOW_Y, ELBOW_Z)
        val w0 = Vec3(side * WRIST_AX, WRIST_Y, WRIST_Z)
        val palmTip0 = Vec3(side * PALM_TIP_AX, PALM_TIP_Y, PALM_TIP_Z)

        val restUpper = buildBoneFrame(s0, e0, Vec3(0f, 0f, 1f))
        val restForearm = buildBoneFrame(e0, w0, Vec3(0f, 0f, 1f))
        val restHand = buildBoneFrame(w0, palmTip0, Vec3(0f, 0f, 1f))
        // A free pose's free arm: posed by its own angles instead of planted on the table.
        if (free != null) return solveFreeArm(side, free, s0, restUpper, restForearm, restHand, back, legs, ground, offAllFours)

        val microArm = armMicroShift.coerceIn(-1f, 1f)
        val microFinger = fingerMicroCurl.coerceIn(0f, 1f)
        val shoulder = Vec3(
            s0.x + side * 0.06f,
            s0.y - 0.04f + microArm * 0.012f,
            s0.z + 0.08f
        )

        val maxReach = (UPPER_ARM_LEN + FOREARM_LEN) * 0.985f
        val minReach = abs(UPPER_ARM_LEN - FOREARM_LEN) + 0.30f
        val low = (-supportLevel).coerceIn(0f, 1f)
        val wristY = 4.52f + microArm * 0.015f + 0.58f * supportLevel.coerceIn(0f, 1f) + 1.74f * low
        val wristTarget = AllFoursSupport.local(Vec3(
            side * 1.46f,
            wristY,
            BlossomBodyBuilder.allFoursTableSurfaceZ(wristY) - 0.125f
        ), supportLevel)
        // A free pose's lower back tips her whole body about her shoulders ([FreeBack.tip]): the wrist is reached
        // back through the tip, so drawn it lands where it was.
        val rawWrist = if (back == null) wristTarget else FloatArray(3).let {
            back.untip(wristTarget.x, wristTarget.y, wristTarget.z, it); Vec3(it[0], it[1], it[2])
        }
        val swRaw = rawWrist - shoulder
        val swRawLen = swRaw.len().coerceAtLeast(1e-5f)
        val swClamped = swRawLen.coerceIn(minReach, maxReach)
        val wrist = if (abs(swClamped - swRawLen) > 1e-5f) {
            shoulder + swRaw * (swClamped / swRawLen)
        } else {
            rawWrist
        }

        // Elbows bend backward toward hips & slightly outward, staying well clear of ribcage/breasts
        val swVec = wrist - shoulder
        val swDist = swVec.len().coerceAtLeast(1e-5f)
        val swDir = swVec * (1f / swDist)
        val polePose = Vec3(side * (0.26f - 0.228f * low), -0.94f, -0.18f).normalized()
        var polePerp = polePose - swDir * polePose.dot(swDir)
        if (polePerp.len() < 1e-4f) {
            val fb = Vec3(side * 0.45f, -0.88f, 0f)
            polePerp = fb - swDir * fb.dot(swDir)
        }
        polePerp = polePerp.normalized()
        val a = (UPPER_ARM_LEN * UPPER_ARM_LEN - FOREARM_LEN * FOREARM_LEN + swDist * swDist) / (2f * swDist)
        val h = sqrt((UPPER_ARM_LEN * UPPER_ARM_LEN - a * a).coerceAtLeast(0f))
        val elbow = shoulder + swDir * a + polePerp * h

        val fwdHint = Vec3(0f, BlossomBodyBuilder.ALL_FOURS_FWD_Y, BlossomBodyBuilder.ALL_FOURS_FWD_Z)
        val upHint = Vec3(0f, BlossomBodyBuilder.ALL_FOURS_UP_Y, BlossomBodyBuilder.ALL_FOURS_UP_Z)
        val poseUpper = buildBoneFrame(shoulder, elbow, fwdHint)
        val poseForearm = buildBoneFrame(elbow, wrist, fwdHint)
        val handFwd = Vec3(
            side * 0.10f,
            BlossomBodyBuilder.ALL_FOURS_FWD_Y,
            BlossomBodyBuilder.ALL_FOURS_FWD_Z
        ).normalized()
        fun untipped(v: Vec3): Vec3 = if (back == null) v else FloatArray(3).let {
            back.untipDirection(v.x, v.y, v.z, it); Vec3(it[0], it[1], it[2])
        }
        val poseHand = buildFrameFromYAndZHint(wrist, untipped(AllFoursSupport.localDirection(handFwd, supportLevel)),
            untipped(AllFoursSupport.localDirection(upHint, supportLevel)))

        val targetZOnForearm = (poseHand.axisZ - poseForearm.axisY * poseHand.axisZ.dot(poseForearm.axisY)).normalized()
        val cosTwist = poseForearm.axisZ.dot(targetZOnForearm).coerceIn(-1f, 1f)
        val sinTwist = (-poseForearm.axisX.dot(targetZOnForearm)).coerceIn(-1f, 1f)
        val wristTwistRad = atan2(sinTwist, cosTwist).coerceIn(-1.25f, 1.25f)

        return SideArmIkSolution(
            side = side,
            shoulder = shoulder,
            elbow = elbow,
            wrist = wrist,
            restUpper = restUpper,
            poseUpper = poseUpper,
            restForearm = restForearm,
            poseForearm = poseForearm,
            restHand = restHand,
            poseHand = poseHand,
            wristTwistRad = wristTwistRad,
            fingerCurlWeight = 0f,
            poseProgress = 1f,
            fingerMicroCurl = microFinger * 0.20f,
            isActivePose = true,
            pose = BlossomArmPose.REST,
            isAllFours = true
        )
    }

    /**
     * v73.0 Direct pose-to-pose analytical 2-bone arm IK transition solver.
     *
     * Smoothly glides an arm directly from [fromPose] to [toPose] along an anterior & slightly lateral
     * body-clearing arc (avoiding the return-to-REST detour) while enforcing exact `UPPER_ARM_LEN` /
     * `FOREARM_LEN` lengths, live torso/breast SDF clearance, graceful wrist flexion, and smooth finger
     * posture morphing.
     */
    internal fun solveBlendedSideArmTransition(
        side: Float,
        fromPose: BlossomArmPose,
        toPose: BlossomArmPose,
        transition: Float,
        ctx: ArmPoseContext = ArmPoseContext(),
        armMicroShift: Float = 0f,
        fingerMicroCurl: Float = 0f
    ): SideArmIkSolution {
        val rawT = transition.coerceIn(0f, 1f)
        if (fromPose == BlossomArmPose.REST || fromPose == toPose || rawT >= 0.9999f) {
            return solveSideArmPose(side, toPose, 1f, ctx, armMicroShift, fingerMicroCurl)
        }
        if (rawT <= 0.0001f) {
            return solveSideArmPose(side, fromPose, 1f, ctx, armMicroShift, fingerMicroCurl)
        }

        val solA = solveSideArmPose(side, fromPose, 1f, ctx, armMicroShift, fingerMicroCurl)
        val solB = solveSideArmPose(side, toPose, 1f, ctx, armMicroShift, fingerMicroCurl)
        val u = smoothStep(0f, 1f, rawT)
        val arcSin = sin(u * PI.toFloat()).coerceIn(0f, 1f)

        val maxReach = (UPPER_ARM_LEN + FOREARM_LEN) * 0.985f
        val minReach = abs(UPPER_ARM_LEN - FOREARM_LEN) + 0.30f
        fun clampWristReach(sh: Vec3, candidate: Vec3): Vec3 {
            val v = candidate - sh
            val raw = v.len().coerceAtLeast(1e-5f)
            val clamped = raw.coerceIn(minReach, maxReach)
            return if (abs(clamped - raw) > 1e-5f) sh + v * (clamped / raw) else candidate
        }

        val breastTarget = BlossomUpperBodyBuilder.evaluateBreastDomeTarget(
            side = side,
            breastSize = ctx.breastSize,
            breastBoost = ctx.breastBoost,
            asymmetry = ctx.breastAsymmetry,
            shiftX = ctx.breastShiftX,
            shiftY = ctx.breastShiftY
        )

        val shoulder = lerpVec(solA.shoulder, solB.shoulder, u)
        val wristDist = (solB.wrist - solA.wrist).len()
        // Between the two labia-spread holds the hand only re-grips across the vulva: a low skim, not a body-clearing arc
        val spreadRegrip = (fromPose == BlossomArmPose.SPREAD_LABIA_1H_V || fromPose == BlossomArmPose.SPREAD_LABIA_2H) &&
            (toPose == BlossomArmPose.SPREAD_LABIA_1H_V || toPose == BlossomArmPose.SPREAD_LABIA_2H)
        val liftZ = if (spreadRegrip) {
            (0.05f + wristDist * 0.10f).coerceIn(0.05f, 0.12f) * arcSin
        } else {
            (0.26f + wristDist * 0.14f).coerceIn(0.26f, 0.56f) * arcSin
        }
        val latX = side * (if (spreadRegrip) 0.02f else (0.10f + wristDist * 0.045f).coerceIn(0.10f, 0.24f)) * arcSin
        var wrist = clampWristReach(shoulder, lerpVec(solA.wrist, solB.wrist, u) + Vec3(latX, 0f, liftZ))

        // Blend hand orientation smoothly without axis cancellation
        val rawHandY = lerpVec(solA.poseHand.axisY, solB.poseHand.axisY, u)
        var handAxisY = if (rawHandY.len() > 0.18f) {
            rawHandY.normalized()
        } else {
            (rawHandY + Vec3(side * 0.35f, 0.45f, 0.82f) * arcSin).normalized()
        }
        val rawHandZ = lerpVec(solA.poseHand.axisZ, solB.poseHand.axisZ, u) + Vec3(0f, 0f, 0.20f * arcSin)
        val handAxisZHint = if (rawHandZ.len() > 0.12f) rawHandZ.normalized() else Vec3(0f, 0f, 1f)
        var poseHand = buildFrameFromYAndZHint(wrist, handAxisY, handAxisZHint)

        // Ensure wrist & palm center glide cleanly above the breast dome & torso envelope mid-transit
        if (arcSin > 0.04f) {
            var zLiftNeeded = 0f
            val probes = arrayOf(
                wrist,
                poseHand.origin + poseHand.axisY * 0.42f - poseHand.axisZ * 0.04f,
                poseHand.origin + poseHand.axisY * 0.78f - poseHand.axisZ * 0.04f
            )
            for (pt in probes) {
                if (pt.y in 1.95f..4.75f && abs(pt.x) < 1.85f) {
                    val bZ = BlossomUpperBodyBuilder.evaluateBreastSurfaceZAt(pt.x, pt.y, breastTarget)
                    val margin = 0.08f + 0.09f * arcSin
                    val deficit = (bZ + margin) - pt.z
                    if (deficit > zLiftNeeded) zLiftNeeded = deficit
                }
                if (pt.y in 0.65f..5.05f) {
                    val tSdf = evaluateTorsoOnlySdfApprox(pt.x, pt.y, pt.z)
                    val deficit = (0.14f * arcSin) - tSdf
                    if (deficit > zLiftNeeded) zLiftNeeded = deficit
                }
            }
            if (zLiftNeeded > 0.002f) {
                wrist = clampWristReach(shoulder, wrist + Vec3(0f, 0f, zLiftNeeded))
                poseHand = buildFrameFromYAndZHint(wrist, handAxisY, handAxisZHint)
            }
        }

        // Extract blended elbow pole direction from solA and solB
        fun extractPole(sol: SideArmIkSolution): Vec3 {
            val swDir = (sol.wrist - sol.shoulder).normalized()
            val rel = sol.elbow - sol.shoulder
            val perp = rel - swDir * rel.dot(swDir)
            return if (perp.len() > 1e-4f) perp.normalized() else Vec3(side * 0.80f, -0.15f, -0.55f).normalized()
        }
        val poleA = extractPole(solA)
        val poleB = extractPole(solB)
        var poleBlend = (lerpVec(poleA, poleB, u) + Vec3(side * 0.24f * arcSin, -0.05f * arcSin, 0.20f * arcSin)).normalized()

        fun solveElbowFor(currWrist: Vec3, currPole: Vec3): Vec3 {
            val swVec = currWrist - shoulder
            val swDist = swVec.len().coerceAtLeast(1e-5f)
            val swDir = swVec * (1f / swDist)
            var polePerp = currPole - swDir * currPole.dot(swDir)
            if (polePerp.len() < 1e-4f) {
                val fb = Vec3(side * 0.85f, -0.25f, 0.45f)
                polePerp = fb - swDir * fb.dot(swDir)
            }
            polePerp = polePerp.normalized()
            val a = (UPPER_ARM_LEN * UPPER_ARM_LEN - FOREARM_LEN * FOREARM_LEN + swDist * swDist) / (2f * swDist)
            val h = sqrt((UPPER_ARM_LEN * UPPER_ARM_LEN - a * a).coerceAtLeast(0f))
            return shoulder + swDir * a + polePerp * h
        }

        var elbow = solveElbowFor(wrist, poleBlend)

        // Live torso & breast clearance pass along upper arm and forearm throughout the arc
        for (iter in 0 until 3) {
            var worstPen = 0f
            var worstPushX = side * 0.55f
            var worstPushZ = 0.84f
            var wristLiftNeeded = 0f
            val segPairs = arrayOf(Pair(shoulder, elbow), Pair(elbow, wrist))
            for (segIdx in segPairs.indices) {
                val (aPt, bPt) = segPairs[segIdx]
                val tStart = if (segIdx == 0) 0.48f else 0.05f
                val tEnd = if (segIdx == 0) 1.00f else 0.85f
                for (k in 0..5) {
                    val t = tStart + (tEnd - tStart) * (k / 5f)
                    val pt = aPt + (bPt - aPt) * t
                    if (pt.y > 0.55f && pt.y < 5.10f) {
                        val pen = 0.22f - evaluateTorsoOnlySdfApprox(pt.x, pt.y, pt.z)
                        if (pen > worstPen) {
                            worstPen = pen
                            worstPushX = side * 0.60f
                            worstPushZ = 0.80f
                        }
                    }
                    if (pt.y in 2.25f..4.65f && pt.x * side > -0.15f && pt.x * side < 2.05f) {
                        val bSurfZ = BlossomUpperBodyBuilder.evaluateBreastSurfaceZAt(pt.x, pt.y, breastTarget)
                        val pen = (bSurfZ + 0.19f) - pt.z
                        if (pen > worstPen) {
                            worstPen = pen
                            worstPushX = side * 0.38f
                            worstPushZ = 0.92f
                            if (segIdx == 1 && t > 0.50f) {
                                wristLiftNeeded = max(wristLiftNeeded, pen * 0.55f)
                            }
                        }
                    }
                }
            }
            if (worstPen <= 0.002f) break
            poleBlend = (poleBlend + Vec3(worstPushX * worstPen * 1.95f, -0.04f * worstPen, worstPushZ * worstPen * 2.15f)).normalized()
            if (wristLiftNeeded > 0.002f) {
                wrist = clampWristReach(shoulder, wrist + Vec3(0f, 0f, wristLiftNeeded))
                poseHand = buildFrameFromYAndZHint(wrist, handAxisY, handAxisZHint)
            }
            elbow = solveElbowFor(wrist, poleBlend)
        }

        val poseUpper = buildBoneFrame(shoulder, elbow, Vec3(0f, 0f, 1f))
        val poseForearm = buildBoneFrame(elbow, wrist, Vec3(0f, 0f, 1f))

        // Keep wrist flexion gracefully bounded (< 44 deg) during mid-air transition arc
        val wristDot = poseForearm.axisY.dot(poseHand.axisY).coerceIn(-1f, 1f)
        val maxCos = cos(42f * PI.toFloat() / 180f)
        if (wristDot < maxCos && arcSin > 0.02f) {
            val blendToForearm = (((maxCos - wristDot) / (1f - wristDot + 1e-4f)).coerceIn(0f, 0.75f)) * arcSin
            handAxisY = lerpVec(handAxisY, poseForearm.axisY, blendToForearm).normalized()
            poseHand = buildFrameFromYAndZHint(wrist, handAxisY, handAxisZHint)
        }

        val targetZOnForearm = (poseHand.axisZ - poseForearm.axisY * poseHand.axisZ.dot(poseForearm.axisY)).normalized()
        val cosTwist = poseForearm.axisZ.dot(targetZOnForearm).coerceIn(-1f, 1f)
        val sinTwist = (-poseForearm.axisX.dot(targetZOnForearm)).coerceIn(-1f, 1f)
        val wristTwistRad = atan2(sinTwist, cosTwist).coerceIn(-1.25f, 1.25f)

        val blendedCurl = (solA.fingerCurlWeight + (solB.fingerCurlWeight - solA.fingerCurlWeight) * u) *
            (1f - 0.22f * arcSin)

        return SideArmIkSolution(
            side = side,
            shoulder = shoulder,
            elbow = elbow,
            wrist = wrist,
            restUpper = solB.restUpper,
            poseUpper = poseUpper,
            restForearm = solB.restForearm,
            poseForearm = poseForearm,
            restHand = solB.restHand,
            poseHand = poseHand,
            wristTwistRad = wristTwistRad,
            fingerCurlWeight = blendedCurl,
            poseProgress = 1f,
            fingerMicroCurl = solA.fingerMicroCurl + (solB.fingerMicroCurl - solA.fingerMicroCurl) * u,
            isActivePose = true,
            pose = toPose,
            fromPose = fromPose,
            poseTransition = rawT
        )
    }

    /**
     * Smooth analytical signed distance to Blossom's torso/ribcage/waist/pelvis envelope (strictly
     * excluding the resting arm capsules so posed arms moving past the rest-arm corridor are only
     * repelled by the real torso/ribcage wall). Positive outside, negative inside torso.
     */
    internal fun evaluateTorsoOnlySdfApprox(px: Float, py: Float, pz: Float): Float {
        val matZ = BlossomBodyBuilder.mattressSurfaceZ(py)
        val centerZ = matZ + 0.42f + 0.08f * smoothStep(1.4f, 4.2f, py)
        // Anatomical torso half-width: narrow waist (~1.06 at y=2.55), fuller hips (~1.52 at y=0.9), ribcage (~1.24 at y=3.7)
        val hipW = 1.52f * exp(-((py - 0.85f) / 1.15f).let { it * it })
        val ribW = 1.24f * smoothStep(2.2f, 3.6f, py)
        val waistBase = 1.06f
        val halfX = max(waistBase, max(hipW, ribW)).coerceIn(1.04f, 1.55f)
        val halfZ = (0.58f + 0.14f * smoothStep(2.2f, 3.9f, py)).coerceIn(0.55f, 0.76f)
        val nx = abs(px) / halfX
        val nz = (pz - centerZ) / halfZ
        val r = sqrt(nx * nx + nz * nz)
        return (r - 1f) * min(halfX, halfZ)
    }

    private fun defaultClitoralRubTarget(circDx: Float, circDy: Float): Vec3 =
        Vec3(circDx, 0.278f + circDy, 0.125f)

    private fun evaluateIndexMiddleVMidpoint(
        side: Float,
        restHand: OrthoFrame,
        poseHand: OrthoFrame,
        fingerCurlWeight: Float
    ): Vec3 = evaluateIndexMiddleMidpointForPose(side, restHand, poseHand, BlossomArmPose.SPREAD_LABIA_1H_V, fingerCurlWeight)

    private fun evaluateIndexMiddleMidpointForPose(
        side: Float,
        restHand: OrthoFrame,
        poseHand: OrthoFrame,
        pose: BlossomArmPose,
        fingerCurlWeight: Float
    ): Vec3 {
        val idxPad = evaluateFingerPalmarPadPoint(1, side, restHand, poseHand, pose, fingerCurlWeight)
        val midPad = evaluateFingerPalmarPadPoint(2, side, restHand, poseHand, pose, fingerCurlWeight)
        return (idxPad + midPad) * 0.5f
    }

    private fun evaluateFingerPalmarPadPoint(
        fingerIndex: Int,
        side: Float,
        restHand: OrthoFrame,
        poseHand: OrthoFrame,
        pose: BlossomArmPose,
        fingerCurlWeight: Float
    ): Vec3 {
        val spec = BlossomUpperBodyBuilder.BLOSSOM_FINGER_SPECS[fingerIndex]
        val flex = fingerFlexForPose(pose, fingerIndex, fingerCurlWeight, microCurl = 0f, relaxedHands = false)
        val spine = BlossomUpperBodyBuilder.evaluateArticulatedFingerSpine(spec, side, 0.88f, flex)
        val radScale = BlossomUpperBodyBuilder.fingerRadiusProfile(0.88f, isThumb = spec.isThumb).first
        val rD = spec.rZ * radScale
        val rx = spine.cx - spine.dorsX * rD
        val ry = spine.cy - spine.dorsY * rD
        val rz = spine.cz - spine.dorsZ * rD
        val localPt = restHand.worldToLocalPoint(rx, ry, rz)
        return poseHand.localToWorldPoint(localPt.x, localPt.y, localPt.z)
    }

    /**
     * Evaluates the exact smooth lowest-Z palmar surface contact point across the distal index fingertip
     * pad & hemispherical dome (`r = 11..17`), matching [BlossomUpperBodyBuilder.updateArticulatedHandsInternal]
     * cross-section geometry with a C-infinity softmin blend so ring transitions are completely snap-free.
     */
    private fun evaluateIndexPadContactPoint(
        side: Float,
        restHand: OrthoFrame,
        poseHand: OrthoFrame,
        fingerCurlWeight: Float
    ): Vec3 {
        val spec = BlossomUpperBodyBuilder.BLOSSOM_FINGER_SPECS[1]
        val flex = fingerFlexForIndex(1, fingerCurlWeight, microCurl = 0f, relaxedHands = false)
        val rows = BlossomUpperBodyBuilder.FINGER_ROWS
        // The distal end of the finger: from eleven twelfths of the way along its shaft (row 11 of 18 originally).
        val firstRow = kotlin.math.round((rows - 6) * 11f / 12f).toInt()
        val count = rows - firstRow
        val ptsX = FloatArray(count)
        val ptsY = FloatArray(count)
        val ptsZ = FloatArray(count)
        var minZ = Float.POSITIVE_INFINITY

        for (i in 0 until count) {
            val r = firstRow + i
            val s = BlossomUpperBodyBuilder.fingerRowParameterS(r, rows, isThumb = false)
            val spine = BlossomUpperBodyBuilder.evaluateArticulatedFingerSpine(spec, side, s, flex)
            val radScale = BlossomUpperBodyBuilder.fingerRadiusProfile(s, isThumb = false).first
            val padPlump = 0.89f + 0.16f * smoothStep(0.70f, 0.94f, s)

            val cLocal = restHand.worldToLocalPoint(spine.cx, spine.cy, spine.cz)
            val cW = poseHand.localToWorldPoint(cLocal.x, cLocal.y, cLocal.z)
            val latLocal = restHand.worldToLocalDir(spine.latX, spine.latY, spine.latZ)
            val latW = poseHand.localToWorldDir(latLocal.x, latLocal.y, latLocal.z)
            val dorsLocal = restHand.worldToLocalDir(spine.dorsX, spine.dorsY, spine.dorsZ)
            val dorsW = poseHand.localToWorldDir(dorsLocal.x, dorsLocal.y, dorsLocal.z)

            val a = spec.rLat * radScale
            val b = spec.rZ * radScale * padPlump
            val alpha = -(a * latW.z)
            val beta = -(b * dorsW.z)
            val mag = sqrt(alpha * alpha + beta * beta).coerceAtLeast(1e-6f)
            val cosPhi = alpha / mag
            val sinPhi = (beta / mag).coerceAtMost(0f)

            val px = cW.x + latW.x * (a * cosPhi) + dorsW.x * (b * sinPhi)
            val py = cW.y + latW.y * (a * cosPhi) + dorsW.y * (b * sinPhi)
            val pz = cW.z + latW.z * (a * cosPhi) + dorsW.z * (b * sinPhi)
            ptsX[i] = px
            ptsY[i] = py
            ptsZ[i] = pz
            if (pz < minZ) minZ = pz
        }

        // Sharp C-infinity softmin (tau = 0.003f) picks the true lowest-Z pad surface without discrete ring switching
        var sumW = 0f
        var accX = 0f
        var accY = 0f
        var accZ = 0f
        for (i in 0 until count) {
            val w = exp(-(ptsZ[i] - minZ) / 0.003f)
            sumW += w
            accX += ptsX[i] * w
            accY += ptsY[i] * w
            accZ += ptsZ[i] * w
        }
        val invW = 1f / sumW.coerceAtLeast(1e-6f)
        return Vec3(accX * invW, accY * invW, accZ * invW)
    }

    /**
     * Fallback baseline outer-labial contact target when [solveSideArmIk] is called standalone
     * without a live [VulvaDeformationState] surface sample.
     */
    private fun defaultBaselineLabialContactTarget(side: Float, liveOuterSpread: Float): Vec3 {
        val outer = liveOuterSpread.coerceIn(0f, 1f)
        val spread = outer * 0.22f + outer * 0.048f
        val crestX = side * (LABIAL_CONTACT_REST_CREST_X + spread * LABIAL_CONTACT_ALMOND_CURVE)
        val contactX = crestX + side * LABIAL_CONTACT_LATERAL_BIAS
        val contactZ = 0.159f + 0.015f * outer
        return Vec3(contactX, LABIAL_CONTACT_Y, contactZ)
    }

    /**
     * Returns realistic hinged phalanx angles per digit (`0 = Opposable Thumb .. 4 = Pinky`):
     *  - Thumb: naturally abducted AWAY from index (`splayRad = -0.14f`) with gentle anatomical opposition roll
     *    so it forms a clean open thumb-index V-web and rests softly atop the upper groin/thigh!
     *  - Index & Middle: gentle anatomical 3-phalanx spreading arch onto the outer labia majora
     *  - Ring & Pinky: crisp ~158-165 deg 3-bone knuckle tuck snugly into palm (NEVER >180 deg backwards J-hook!)
     *  - Optional `microCurl` (`0f..1f`) adds delicate organic finger curling/gripping flexion across all 5 digits.
     */
    fun fingerFlexForIndex(
        fingerIndex: Int,
        curlWeight: Float,
        microCurl: Float = 0f,
        relaxedHands: Boolean = false
    ): FingerFlexPose {
        val w = curlWeight.coerceIn(0f, 1f)
        val m = microCurl.coerceIn(0f, 1f)
        return when (fingerIndex) {
            0 -> FingerFlexPose(
                mcpFlexRad = 0.12f * w + 0.16f * m,
                pipFlexRad = 0.18f * w + 0.22f * m,
                dipFlexRad = 0f,
                splayRad = -0.14f * w - 0.05f * m,
                rollRad = 0.46f + 0.16f * w + 0.08f * m
            )
            1 -> FingerFlexPose(
                mcpFlexRad = 0.08f * w + 0.24f * m,
                pipFlexRad = 0.18f * w + 0.34f * m,
                dipFlexRad = 0.10f * w + 0.16f * m,
                splayRad = 0.01f * w + 0.03f * m
            )
            2 -> FingerFlexPose(
                mcpFlexRad = 0.06f * w + 0.30f * m,
                pipFlexRad = 0.16f * w + 0.40f * m,
                dipFlexRad = 0.10f * w + 0.20f * m,
                splayRad = -0.02f * w
            )
            3 -> if (relaxedHands) {
                // v36.0 Relaxed held-hand cascade: gentle ~84 deg bend distributed across MCP/PIP/DIP
                // (replaces tight ~165 deg hook) with positive clearance from middle and pinky
                FingerFlexPose(
                    mcpFlexRad = (0.48f * w + 0.28f * m).coerceAtMost(0.95f),
                    pipFlexRad = (0.64f * w + 0.36f * m).coerceAtMost(1.10f),
                    dipFlexRad = (0.34f * w + 0.20f * m).coerceAtMost(0.55f),
                    splayRad = -0.035f * w - 0.02f * m
                )
            } else {
                FingerFlexPose(
                    mcpFlexRad = (1.18f * w + 0.34f * m).coerceAtMost(1.30f),
                    pipFlexRad = (1.35f * w + 0.44f * m).coerceAtMost(1.45f),
                    dipFlexRad = (0.36f * w + 0.22f * m).coerceAtMost(0.45f),
                    splayRad = -0.05f * w - 0.02f * m
                )
            }
            else -> if (relaxedHands) {
                // v36.0 Relaxed held-hand cascade: slightly softer progressive ~108 deg curl on pinky
                // with gentle ulnar splay preserving clear gap from ring finger even with idle paused
                FingerFlexPose(
                    mcpFlexRad = (0.62f * w + 0.32f * m).coerceAtMost(1.08f),
                    pipFlexRad = (0.82f * w + 0.40f * m).coerceAtMost(1.24f),
                    dipFlexRad = (0.44f * w + 0.24f * m).coerceAtMost(0.64f),
                    splayRad = -0.095f * w - 0.03f * m
                )
            } else {
                FingerFlexPose(
                    mcpFlexRad = (1.24f * w + 0.38f * m).coerceAtMost(1.34f),
                    pipFlexRad = (1.38f * w + 0.46f * m).coerceAtMost(1.48f),
                    dipFlexRad = (0.38f * w + 0.24f * m).coerceAtMost(0.46f),
                    splayRad = -0.07f * w - 0.03f * m
                )
            }
        }
    }

    /**
     * Pose-aware finger flexion profile supporting [BlossomArmPose.SPREAD_LABIA_2H],
     * [BlossomArmPose.SPREAD_LABIA_1H_V] (index & middle abducted in an upside-down V),
     * [BlossomArmPose.GRAB_BREAST] (soft anatomical cupping dome), and
     * [BlossomArmPose.HAND_OVER_MOUTH] (gently closed cupped hand).
     */
    fun fingerFlexForPose(
        pose: BlossomArmPose,
        fingerIndex: Int,
        curlWeight: Float,
        microCurl: Float = 0f,
        relaxedHands: Boolean = false
    ): FingerFlexPose {
        val w = curlWeight.coerceIn(0f, 1f)
        val m = microCurl.coerceIn(0f, 1f)
        return when (pose) {
            BlossomArmPose.REST -> fingerFlexForIndex(fingerIndex, w, m, relaxedHands)
            BlossomArmPose.SPREAD_LABIA_2H -> fingerFlexForIndex(fingerIndex, w, m, relaxedHands)

            BlossomArmPose.SPREAD_LABIA_1H_V -> when (fingerIndex) {
                0 -> FingerFlexPose(
                    mcpFlexRad = 0.18f * w + 0.14f * m,
                    pipFlexRad = 0.24f * w + 0.18f * m,
                    dipFlexRad = 0f,
                    splayRad = -0.32f * w - 0.04f * m,
                    rollRad = 0.54f + 0.16f * w
                )
                1 -> FingerFlexPose(
                    mcpFlexRad = 0.10f * w + 0.14f * m,
                    pipFlexRad = 0.16f * w + 0.18f * m,
                    dipFlexRad = 0.08f * w + 0.10f * m,
                    splayRad = -0.36f * w
                )
                2 -> FingerFlexPose(
                    mcpFlexRad = 0.08f * w + 0.14f * m,
                    pipFlexRad = 0.14f * w + 0.18f * m,
                    dipFlexRad = 0.08f * w + 0.10f * m,
                    splayRad = +0.36f * w
                )
                3 -> FingerFlexPose(
                    mcpFlexRad = (0.86f * w + 0.24f * m).coerceAtMost(1.22f),
                    pipFlexRad = (1.04f * w + 0.28f * m).coerceAtMost(1.36f),
                    dipFlexRad = (0.44f * w + 0.16f * m).coerceAtMost(0.56f),
                    splayRad = +0.10f * w
                )
                else -> FingerFlexPose(
                    mcpFlexRad = (0.96f * w + 0.26f * m).coerceAtMost(1.28f),
                    pipFlexRad = (1.12f * w + 0.30f * m).coerceAtMost(1.42f),
                    dipFlexRad = (0.48f * w + 0.18f * m).coerceAtMost(0.60f),
                    splayRad = +0.14f * w
                )
            }

            BlossomArmPose.HOLD_TOY -> when (fingerIndex) {
                // A firm grip round the shaft: the fingers curl round it, the thumb wraps across from the other side.
                0 -> FingerFlexPose(
                    mcpFlexRad = 0.42f * w + 0.10f * m,
                    pipFlexRad = 0.62f * w + 0.12f * m,
                    dipFlexRad = 0f,
                    splayRad = -0.18f * w,
                    rollRad = 0.62f * w
                )
                1 -> FingerFlexPose(
                    mcpFlexRad = 0.86f * w + 0.10f * m,
                    pipFlexRad = 1.02f * w + 0.12f * m,
                    dipFlexRad = 0.52f * w + 0.08f * m,
                    splayRad = -0.04f * w
                )
                2 -> FingerFlexPose(
                    mcpFlexRad = 0.92f * w + 0.10f * m,
                    pipFlexRad = 1.08f * w + 0.12f * m,
                    dipFlexRad = 0.56f * w + 0.08f * m,
                    splayRad = 0f
                )
                3 -> FingerFlexPose(
                    mcpFlexRad = 0.98f * w + 0.10f * m,
                    pipFlexRad = 1.14f * w + 0.12f * m,
                    dipFlexRad = 0.58f * w + 0.08f * m,
                    splayRad = +0.04f * w
                )
                else -> FingerFlexPose(
                    mcpFlexRad = 1.04f * w + 0.10f * m,
                    pipFlexRad = 1.18f * w + 0.12f * m,
                    dipFlexRad = 0.60f * w + 0.08f * m,
                    splayRad = +0.08f * w
                )
            }

            BlossomArmPose.RUB_CLITORIS -> when (fingerIndex) {
                // Softly aligned index & middle fingers resting together on the clitoral hood/glans
                0 -> FingerFlexPose(
                    mcpFlexRad = 0.20f * w + 0.12f * m,
                    pipFlexRad = 0.26f * w + 0.16f * m,
                    dipFlexRad = 0f,
                    splayRad = -0.30f * w - 0.04f * m,
                    rollRad = 0.56f + 0.14f * w
                )
                1 -> FingerFlexPose(
                    mcpFlexRad = 0.12f * w + 0.10f * m,
                    pipFlexRad = 0.22f * w + 0.14f * m,
                    dipFlexRad = 0.12f * w + 0.08f * m,
                    splayRad = +0.02f * w
                )
                2 -> FingerFlexPose(
                    mcpFlexRad = 0.14f * w + 0.10f * m,
                    pipFlexRad = 0.24f * w + 0.14f * m,
                    dipFlexRad = 0.14f * w + 0.08f * m,
                    splayRad = -0.02f * w
                )
                3 -> FingerFlexPose(
                    mcpFlexRad = (0.88f * w + 0.22f * m).coerceAtMost(1.24f),
                    pipFlexRad = (1.06f * w + 0.26f * m).coerceAtMost(1.38f),
                    dipFlexRad = (0.46f * w + 0.16f * m).coerceAtMost(0.58f),
                    splayRad = +0.10f * w
                )
                else -> FingerFlexPose(
                    mcpFlexRad = (0.98f * w + 0.24f * m).coerceAtMost(1.30f),
                    pipFlexRad = (1.14f * w + 0.28f * m).coerceAtMost(1.44f),
                    dipFlexRad = (0.50f * w + 0.18f * m).coerceAtMost(0.62f),
                    splayRad = +0.14f * w
                )
            }

            BlossomArmPose.GRAB_BREAST -> when (fingerIndex) {
                0 -> FingerFlexPose(
                    mcpFlexRad = 0.22f * w + 0.12f * m,
                    pipFlexRad = 0.30f * w + 0.14f * m,
                    dipFlexRad = 0f,
                    splayRad = -0.26f * w,
                    rollRad = 0.68f + 0.10f * w
                )
                1 -> FingerFlexPose(
                    mcpFlexRad = 0.26f * w + 0.14f * m,
                    pipFlexRad = 0.38f * w + 0.18f * m,
                    dipFlexRad = 0.22f * w + 0.10f * m,
                    splayRad = -0.09f * w
                )
                2 -> FingerFlexPose(
                    mcpFlexRad = 0.28f * w + 0.14f * m,
                    pipFlexRad = 0.40f * w + 0.18f * m,
                    dipFlexRad = 0.24f * w + 0.10f * m,
                    splayRad = 0.00f
                )
                3 -> FingerFlexPose(
                    mcpFlexRad = 0.32f * w + 0.14f * m,
                    pipFlexRad = 0.44f * w + 0.18f * m,
                    dipFlexRad = 0.26f * w + 0.10f * m,
                    splayRad = +0.07f * w
                )
                else -> FingerFlexPose(
                    mcpFlexRad = 0.36f * w + 0.14f * m,
                    pipFlexRad = 0.48f * w + 0.18f * m,
                    dipFlexRad = 0.28f * w + 0.10f * m,
                    splayRad = +0.13f * w
                )
            }

            BlossomArmPose.HAND_OVER_MOUTH -> when (fingerIndex) {
                0 -> FingerFlexPose(
                    mcpFlexRad = 0.24f * w + 0.10f * m,
                    pipFlexRad = 0.26f * w + 0.10f * m,
                    dipFlexRad = 0f,
                    splayRad = -0.18f * w,
                    rollRad = 0.56f + 0.08f * w
                )
                1 -> FingerFlexPose(
                    mcpFlexRad = 0.18f * w + 0.10f * m,
                    pipFlexRad = 0.24f * w + 0.12f * m,
                    dipFlexRad = 0.14f * w + 0.08f * m,
                    splayRad = +0.02f * w
                )
                2 -> FingerFlexPose(
                    mcpFlexRad = 0.20f * w + 0.10f * m,
                    pipFlexRad = 0.26f * w + 0.12f * m,
                    dipFlexRad = 0.16f * w + 0.08f * m,
                    splayRad = 0.00f
                )
                3 -> FingerFlexPose(
                    mcpFlexRad = 0.22f * w + 0.10f * m,
                    pipFlexRad = 0.28f * w + 0.12f * m,
                    dipFlexRad = 0.18f * w + 0.08f * m,
                    splayRad = -0.02f * w
                )
                else -> FingerFlexPose(
                    mcpFlexRad = 0.26f * w + 0.10f * m,
                    pipFlexRad = 0.32f * w + 0.12f * m,
                    dipFlexRad = 0.20f * w + 0.08f * m,
                    splayRad = -0.04f * w
                )
            }

            BlossomArmPose.UPPER_CHEST_REST -> when (fingerIndex) {
                0 -> FingerFlexPose(
                    mcpFlexRad = 0.14f * w + 0.06f * m,
                    pipFlexRad = 0.16f * w + 0.06f * m,
                    dipFlexRad = 0f,
                    splayRad = -0.22f * w,
                    rollRad = 0.48f + 0.06f * w
                )
                1 -> FingerFlexPose(
                    mcpFlexRad = 0.14f * w + 0.06f * m,
                    pipFlexRad = 0.18f * w + 0.08f * m,
                    dipFlexRad = 0.10f * w + 0.05f * m,
                    splayRad = +0.03f * w
                )
                2 -> FingerFlexPose(
                    mcpFlexRad = 0.16f * w + 0.06f * m,
                    pipFlexRad = 0.20f * w + 0.08f * m,
                    dipFlexRad = 0.12f * w + 0.05f * m,
                    splayRad = 0.00f
                )
                3 -> FingerFlexPose(
                    mcpFlexRad = 0.19f * w + 0.06f * m,
                    pipFlexRad = 0.24f * w + 0.08f * m,
                    dipFlexRad = 0.14f * w + 0.05f * m,
                    splayRad = -0.02f * w
                )
                else -> FingerFlexPose(
                    mcpFlexRad = 0.22f * w + 0.06f * m,
                    pipFlexRad = 0.28f * w + 0.08f * m,
                    dipFlexRad = 0.16f * w + 0.05f * m,
                    splayRad = -0.05f * w
                )
            }
        }
    }

    /**
     * Finds the anterior body/breast surface Z at `(x, y)` on Blossom's upper chest so
     * [BlossomArmPose.UPPER_CHEST_REST] settles flush against the sternum/clavicle contour without clipping.
     */
    private fun evaluateUpperChestSurfaceZ(
        x: Float,
        y: Float,
        breastTarget: BlossomUpperBodyBuilder.BreastDomeSurfaceTarget
    ): Float {
        // Bisect anterior torso SDF in z in [0.10, 1.55] (torso is negative inside, positive outside)
        var lo = 0.10f
        var hi = 1.55f
        for (i in 0 until 8) {
            val mid = (lo + hi) * 0.5f
            val d = BlossomSdfBodyBuilder.evaluateBodySdf(x, y, mid)
            if (d <= 0f) lo = mid else hi = mid
        }
        val breastZ = BlossomUpperBodyBuilder.evaluateBreastSurfaceZAt(x, y, breastTarget)
        return max(lo, breastZ)
    }

    /**
     * Returns the anatomical forearm-to-palm flexion/deviation angle in degrees (`0 deg` = straight alignment).
     */
    internal fun forearmToPalmAngleDeg(sol: SideArmIkSolution): Float {
        val d = sol.poseForearm.axisY.dot(sol.poseHand.axisY).coerceIn(-1f, 1f)
        return acos(d) * (180f / PI.toFloat())
    }

    /**
     * Resolves per-finger flexion while preserving the relaxed curl on ring (`3`) and little (`4`)
     * fingers and applying ONLY the minimal local anatomical flexion/tuck needed where those outer
     * digits would otherwise intersect the anterior thigh during lower-body spread poses.
     */
    internal fun resolveLocalFingerFlexWithThighClearance(
        specIdx: Int,
        side: Float,
        sol: SideArmIkSolution,
        relaxedHands: Boolean
    ): FingerFlexPose {
        if (sol.isAllFours) {
            val m = sol.fingerMicroCurl.coerceIn(0f, 1f)
            return when (specIdx) {
                0 -> FingerFlexPose(
                    mcpFlexRad = 0.03f + 0.02f * m,
                    pipFlexRad = 0.04f + 0.02f * m,
                    dipFlexRad = 0f,
                    splayRad = -0.18f,
                    rollRad = 0.16f
                )
                1 -> FingerFlexPose(
                    mcpFlexRad = -0.02f,
                    pipFlexRad = 0.04f + 0.03f * m,
                    dipFlexRad = 0.03f + 0.02f * m,
                    splayRad = -0.07f
                )
                2 -> FingerFlexPose(
                    mcpFlexRad = -0.02f,
                    pipFlexRad = 0.04f + 0.03f * m,
                    dipFlexRad = 0.03f + 0.02f * m,
                    splayRad = 0.00f
                )
                3 -> FingerFlexPose(
                    mcpFlexRad = -0.02f,
                    pipFlexRad = 0.05f + 0.03f * m,
                    dipFlexRad = 0.03f + 0.02f * m,
                    splayRad = +0.06f
                )
                else -> FingerFlexPose(
                    mcpFlexRad = -0.01f,
                    pipFlexRad = 0.06f + 0.03f * m,
                    dipFlexRad = 0.04f + 0.02f * m,
                    splayRad = +0.12f
                )
            }
        }
        val baseFlex = if (sol.fromPose != BlossomArmPose.REST &&
            sol.fromPose != sol.pose &&
            sol.poseTransition < 0.999f
        ) {
            val u = smoothStep(0f, 1f, sol.poseTransition.coerceIn(0f, 1f))
            val fA = fingerFlexForPose(sol.fromPose, specIdx, sol.fingerCurlWeight, sol.fingerMicroCurl, relaxedHands)
            val fB = fingerFlexForPose(sol.pose, specIdx, sol.fingerCurlWeight, sol.fingerMicroCurl, relaxedHands)
            FingerFlexPose(
                mcpFlexRad = fA.mcpFlexRad + (fB.mcpFlexRad - fA.mcpFlexRad) * u,
                pipFlexRad = fA.pipFlexRad + (fB.pipFlexRad - fA.pipFlexRad) * u,
                dipFlexRad = fA.dipFlexRad + (fB.dipFlexRad - fA.dipFlexRad) * u,
                splayRad = fA.splayRad + (fB.splayRad - fA.splayRad) * u,
                rollRad = fA.rollRad + (fB.rollRad - fA.rollRad) * u
            )
        } else {
            fingerFlexForPose(sol.pose, specIdx, sol.fingerCurlWeight, sol.fingerMicroCurl, relaxedHands)
        }
        val needsThighClearance = sol.pose == BlossomArmPose.SPREAD_LABIA_2H ||
            sol.pose == BlossomArmPose.SPREAD_LABIA_1H_V ||
            sol.pose == BlossomArmPose.RUB_CLITORIS ||
            sol.pose == BlossomArmPose.HOLD_TOY ||
            (sol.poseTransition < 0.999f &&
                (sol.fromPose == BlossomArmPose.SPREAD_LABIA_2H ||
                    sol.fromPose == BlossomArmPose.SPREAD_LABIA_1H_V ||
                    sol.fromPose == BlossomArmPose.RUB_CLITORIS))
        if (!sol.isActivePose || !needsThighClearance || specIdx < 3 || sol.poseProgress < 0.14f) {
            return baseFlex
        }
        val spec = BlossomUpperBodyBuilder.BLOSSOM_FINGER_SPECS[specIdx]
        val clearanceTarget = 0.014f

        fun minFingerSdfForFlex(candFlex: FingerFlexPose): Float {
            // Probe middle-to-tip envelope rings (s = 0.48..0.99) including palmar & ulnar surface offsets
            val stations = floatArrayOf(0.48f, 0.62f, 0.75f, 0.86f, 0.94f, 0.99f)
            var minSdf = Float.POSITIVE_INFINITY
            for (s in stations) {
                val (radScale, _) = BlossomUpperBodyBuilder.fingerRadiusProfile(s, isThumb = false)
                val spine = BlossomUpperBodyBuilder.evaluateArticulatedFingerSpine(spec, side, s, candFlex)
                val rL = spec.rLat * radScale
                val rD = spec.rZ * radScale
                // Check center, palmar surface (-dors), ulnar side (+lat), and dorsal surface (+dors)
                for (k in 0 until 4) {
                    val rx: Float
                    val ry: Float
                    val rz: Float
                    when (k) {
                        0 -> { rx = spine.cx - spine.dorsX * rD; ry = spine.cy - spine.dorsY * rD; rz = spine.cz - spine.dorsZ * rD }
                        1 -> { rx = spine.cx + spine.latX * rL; ry = spine.cy + spine.latY * rL; rz = spine.cz + spine.latZ * rL }
                        2 -> { rx = spine.cx - spine.latX * rL; ry = spine.cy - spine.latY * rL; rz = spine.cz - spine.latZ * rL }
                        else -> { rx = spine.cx + spine.dorsX * rD; ry = spine.cy + spine.dorsY * rD; rz = spine.cz + spine.dorsZ * rD }
                    }
                    val localPt = sol.restHand.worldToLocalPoint(rx, ry, rz)
                    val wPt = sol.poseHand.localToWorldPoint(localPt.x, localPt.y, localPt.z)
                    val sdf = BlossomSdfBodyBuilder.evaluateBodySdf(wPt.x, wPt.y, wPt.z)
                    if (sdf < minSdf) minSdf = sdf
                }
            }
            return minSdf
        }

        // Fast path: untouched relaxed curl whenever the finger already clears the thigh cleanly
        if (minFingerSdfForFlex(baseFlex) >= clearanceTarget) {
            return baseFlex
        }

        // Minimal local anatomical flexion + gentle radial tuck (keeping ring/little distinct & never >165 deg hook)
        val maxMcp = if (specIdx == 3) 1.32f else 1.36f
        val maxPip = if (specIdx == 3) 1.46f else 1.50f
        val maxDip = if (specIdx == 3) 0.56f else 0.64f
        val radialTuck = if (specIdx == 3) -0.045f else -0.020f
        fun flexAt(t: Float): FingerFlexPose = FingerFlexPose(
            mcpFlexRad = (baseFlex.mcpFlexRad + (maxMcp - baseFlex.mcpFlexRad).coerceAtLeast(0f) * t),
            pipFlexRad = (baseFlex.pipFlexRad + (maxPip - baseFlex.pipFlexRad).coerceAtLeast(0f) * t),
            dipFlexRad = (baseFlex.dipFlexRad + (maxDip - baseFlex.dipFlexRad).coerceAtLeast(0f) * t),
            splayRad = baseFlex.splayRad + radialTuck * t,
            rollRad = baseFlex.rollRad
        )

        if (minFingerSdfForFlex(flexAt(1f)) < clearanceTarget) {
            return flexAt(1f)
        }
        var lo = 0f
        var hi = 1f
        for (iter in 0 until 7) {
            val mid = (lo + hi) * 0.5f
            if (minFingerSdfForFlex(flexAt(mid)) >= clearanceTarget) {
                hi = mid
            } else {
                lo = mid
            }
        }
        return flexAt(hi)
    }

    /**
     * Applies 60 FPS smooth 2-bone IK + progressive forearm pronation skinning to Blossom's arms,
     * forearms, wrists, and sculpted high-res palms, then updates all 10 articulated fingers and
     * 10 tracking 3D fingernails in [handsMesh] and [nailsMesh].
     *
     * Legacy symmetric 2-hand spread overload (preserved for backward compatibility).
     */
    fun applyArmAndHandPose(
        bodyMesh: DynamicGlMesh,
        palmsMesh: DynamicGlMesh,
        handsMesh: DynamicGlMesh,
        nailsMesh: DynamicGlMesh,
        cache: ArmSkinCache,
        poseProgress: Float,
        leftOuterSpread: Float,
        rightOuterSpread: Float,
        leftArmMicroShift: Float = 0f,
        rightArmMicroShift: Float = 0f,
        leftFingerMicroCurl: Float = 0f,
        rightFingerMicroCurl: Float = 0f,
        relaxedHands: Boolean = false,
        commitBody: Boolean = true,
        commitNails: Boolean = true,
        leftContactTarget: Vec3? = null,
        rightContactTarget: Vec3? = null,
        useJointVolumePreservation: Boolean = false,
        astraHands: Boolean = false,
        supportLevel: Float = 0f,
        allFoursMode: Boolean = false,
        sitUpAngle: Float = 0f,
        freePose: FreeLegPose? = null,
        freeLegs: BlossomLegIkRig.LegPairIkSolution? = null,
        leftBackArm: BackArm? = null,
        rightBackArm: BackArm? = null,
        lying: LyingBend? = null,
        leftHandTrail: HandTrail? = null,
        rightHandTrail: HandTrail? = null,
        firmMuscles: Boolean = false
    ) {
        val leftSol = if (allFoursMode) {
            solveAllFoursSupportArm(-1f, leftArmMicroShift, leftFingerMicroCurl, supportLevel, freePose?.back, freePose?.leftArm, freeLegs,
                freePose?.ground ?: Ground.ALL_FOURS, freePose != null && freePose.position != FreePosition.ALL_FOURS)
        } else {
            solveSideArmIk(-1f, poseProgress, leftOuterSpread, leftArmMicroShift, leftFingerMicroCurl, leftContactTarget)
        }
        val rightSol = if (allFoursMode) {
            solveAllFoursSupportArm(+1f, rightArmMicroShift, rightFingerMicroCurl, supportLevel, freePose?.back, freePose?.rightArm, freeLegs,
                freePose?.ground ?: Ground.ALL_FOURS, freePose != null && freePose.position != FreePosition.ALL_FOURS)
        } else {
            solveSideArmIk(+1f, poseProgress, rightOuterSpread, rightArmMicroShift, rightFingerMicroCurl, rightContactTarget)
        }
        val sitUp = if (allFoursMode) 0f else sitUpAngle
        applySolvedArmAndHandPose(
            bodyMesh = bodyMesh,
            palmsMesh = palmsMesh,
            handsMesh = handsMesh,
            nailsMesh = nailsMesh,
            cache = cache,
            leftSol = withHandTrail(withBackArm(retargetForSitUp(leftSol, sitUp, lying), leftBackArm, freeLegs, sitUp, lying), leftHandTrail, sitUp, lying),
            rightSol = withHandTrail(withBackArm(retargetForSitUp(rightSol, sitUp, lying), rightBackArm, freeLegs, sitUp, lying), rightHandTrail, sitUp, lying),
            relaxedHands = relaxedHands,
            astraHands = astraHands,
            commitBody = commitBody,
            commitNails = commitNails,
            useJointVolumePreservation = useJointVolumePreservation,
            sitUpAngle = sitUp,
            lying = lying,
            firmMuscles = firmMuscles,
            leftCarries = allFoursMode && carriesHer(freePose, freePose?.leftArm),
            rightCarries = allFoursMode && carriesHer(freePose, freePose?.rightArm)
        )
    }

    /**
     * Applies independent Left and Right arm poses (composable across `REST`, `SPREAD_LABIA_2H`,
     * `SPREAD_LABIA_1H_V`, `GRAB_BREAST`, and `HAND_OVER_MOUTH`).
     */
    fun applyIndependentArmAndHandPose(
        bodyMesh: DynamicGlMesh,
        palmsMesh: DynamicGlMesh,
        handsMesh: DynamicGlMesh,
        nailsMesh: DynamicGlMesh,
        cache: ArmSkinCache,
        leftPose: BlossomArmPose,
        leftProgress: Float,
        rightPose: BlossomArmPose,
        rightProgress: Float,
        leftCtx: ArmPoseContext,
        rightCtx: ArmPoseContext,
        leftArmMicroShift: Float = 0f,
        rightArmMicroShift: Float = 0f,
        leftFingerMicroCurl: Float = 0f,
        rightFingerMicroCurl: Float = 0f,
        relaxedHands: Boolean = false,
        commitBody: Boolean = true,
        commitNails: Boolean = true,
        useJointVolumePreservation: Boolean = false,
        leftFromPose: BlossomArmPose = BlossomArmPose.REST,
        leftTransition: Float = 1f,
        rightFromPose: BlossomArmPose = BlossomArmPose.REST,
        rightTransition: Float = 1f,
        astraHands: Boolean = false,
        supportLevel: Float = 0f,
        allFoursMode: Boolean = false,
        sitUpAngle: Float = 0f,
        freePose: FreeLegPose? = null,
        freeLegs: BlossomLegIkRig.LegPairIkSolution? = null,
        leftBackArm: BackArm? = null,
        rightBackArm: BackArm? = null,
        lying: LyingBend? = null,
        leftHandTrail: HandTrail? = null,
        rightHandTrail: HandTrail? = null,
        firmMuscles: Boolean = false
    ) {
        if (allFoursMode) {
            val ground = freePose?.ground ?: Ground.ALL_FOURS
            val off = freePose != null && freePose.position != FreePosition.ALL_FOURS
            val leftSol = solveAllFoursSupportArm(-1f, leftArmMicroShift, leftFingerMicroCurl, supportLevel, freePose?.back, freePose?.leftArm, freeLegs, ground, off)
            val rightSol = solveAllFoursSupportArm(+1f, rightArmMicroShift, rightFingerMicroCurl, supportLevel, freePose?.back, freePose?.rightArm, freeLegs, ground, off)
            applySolvedArmAndHandPose(
                bodyMesh = bodyMesh,
                palmsMesh = palmsMesh,
                handsMesh = handsMesh,
                nailsMesh = nailsMesh,
                cache = cache,
                leftSol = leftSol,
                rightSol = rightSol,
                relaxedHands = relaxedHands,
                astraHands = astraHands,
                commitBody = commitBody,
                commitNails = commitNails,
                useJointVolumePreservation = useJointVolumePreservation,
                firmMuscles = firmMuscles,
                leftCarries = carriesHer(freePose, freePose?.leftArm),
                rightCarries = carriesHer(freePose, freePose?.rightArm)
            )
            return
        }
        val dualMouthBlend = if (leftPose == BlossomArmPose.HAND_OVER_MOUTH && rightPose == BlossomArmPose.HAND_OVER_MOUTH) {
            val lEff = if (leftFromPose != BlossomArmPose.REST && leftFromPose != leftPose) leftTransition else leftProgress
            val rEff = if (rightFromPose != BlossomArmPose.REST && rightFromPose != rightPose) rightTransition else rightProgress
            smoothStep(0.15f, 0.50f, min(lEff, rEff))
        } else {
            0f
        }
        val dualChestBlend = if (leftPose == BlossomArmPose.UPPER_CHEST_REST && rightPose == BlossomArmPose.UPPER_CHEST_REST) {
            val lEff = if (leftFromPose != BlossomArmPose.REST && leftFromPose != leftPose) leftTransition else leftProgress
            val rEff = if (rightFromPose != BlossomArmPose.REST && rightFromPose != rightPose) rightTransition else rightProgress
            smoothStep(0.15f, 0.50f, min(lEff, rEff))
        } else {
            0f
        }
        val effLeftCtx = if (dualMouthBlend > 0f || dualChestBlend > 0f) {
            leftCtx.copy(dualHandOverMouthBlend = dualMouthBlend, dualUpperChestBlend = dualChestBlend)
        } else {
            leftCtx
        }
        val effRightCtx = if (dualMouthBlend > 0f || dualChestBlend > 0f) {
            rightCtx.copy(dualHandOverMouthBlend = dualMouthBlend, dualUpperChestBlend = dualChestBlend)
        } else {
            rightCtx
        }
        val leftSol = if (leftFromPose != BlossomArmPose.REST && leftFromPose != leftPose && leftTransition < 0.999f) {
            solveBlendedSideArmTransition(-1f, leftFromPose, leftPose, leftTransition, effLeftCtx, leftArmMicroShift, leftFingerMicroCurl)
        } else {
            solveSideArmPose(-1f, leftPose, leftProgress, effLeftCtx, leftArmMicroShift, leftFingerMicroCurl)
        }
        val rightSol = if (rightFromPose != BlossomArmPose.REST && rightFromPose != rightPose && rightTransition < 0.999f) {
            solveBlendedSideArmTransition(+1f, rightFromPose, rightPose, rightTransition, effRightCtx, rightArmMicroShift, rightFingerMicroCurl)
        } else {
            solveSideArmPose(+1f, rightPose, rightProgress, effRightCtx, rightArmMicroShift, rightFingerMicroCurl)
        }
        applySolvedArmAndHandPose(
            bodyMesh = bodyMesh,
            palmsMesh = palmsMesh,
            handsMesh = handsMesh,
            nailsMesh = nailsMesh,
            cache = cache,
            leftSol = withHandTrail(withBackArm(retargetForSitUp(leftSol, sitUpAngle, lying), leftBackArm, freeLegs, sitUpAngle, lying), leftHandTrail, sitUpAngle, lying),
            rightSol = withHandTrail(withBackArm(retargetForSitUp(rightSol, sitUpAngle, lying), rightBackArm, freeLegs, sitUpAngle, lying), rightHandTrail, sitUpAngle, lying),
            relaxedHands = relaxedHands,
            astraHands = astraHands,
            commitBody = commitBody,
            commitNails = commitNails,
            useJointVolumePreservation = useJointVolumePreservation,
            sitUpAngle = sitUpAngle,
            lying = lying,
            firmMuscles = firmMuscles
        )
    }

    /** On all fours, whether a hand is on the table: not one posed as [free], nor in any other position. */
    private fun carriesHer(pose: FreeLegPose?, free: FreeArm?) = free == null && (pose == null || pose.position == FreePosition.ALL_FOURS)

    /**
     * Sitting up ([SitUpBend]): poses one arm in her upper body's frame, which the bend turns up rigidly. The shoulder
     * goes up with her upper body. The hand stays where it was posed, carried by the bend at its knuckles: a hand on
     * her chest or face turns up with her, one at her vulva or resting on the table stays put. The elbow bends to
     * join them, so the arm keeps straight bones instead of curling round her belly with the bend. The same with her
     * lower back bent by [lying]: a hand on her face goes with her neck too, and the elbow stays out of the bed.
     */
    internal fun retargetForSitUp(sol: SideArmIkSolution, angle: Float, lying: LyingBend? = null): SideArmIkSolution {
        if ((angle <= 0f && lying == null) || sol.isAllFours) return sol
        val knuckles = sol.poseHand.localToWorldPoint(0f, SIT_UP_HAND_ANCHOR, 0f)
        val q = FloatArray(3)
        val m = if (lying == null) null else FloatArray(9)
        if (lying != null) lying.onHer(knuckles.x, knuckles.y, knuckles.z, angle, q, m!!) else {
            SitUpBend.bend(knuckles.x, knuckles.y, knuckles.z, angle, q)
            SitUpBend.upperInverse(q[0], q[1], q[2], angle, q)
        }
        val anchor = Vec3(q[0], q[1], q[2])
        // The hand's turn in the upper body's frame: back by however much less the bend turned it than her chest.
        val turn = SitUpBend.turnAt(knuckles.y, angle) - angle
        val c = cos(turn)
        val sn = sin(turn)
        fun turned(v: Vec3) = if (m != null) mul(m, v) else Vec3(v.x, c * v.y - sn * v.z, sn * v.y + c * v.z)
        fun carried(p: Vec3) = anchor + turned(p - knuckles)

        val shoulder = sol.shoulder
        val upperLen = (sol.elbow - shoulder).len()
        val foreLen = (sol.wrist - sol.elbow).len()
        var wrist = carried(sol.wrist)
        var handOrigin = carried(sol.poseHand.origin)
        val reach = wrist - shoulder
        val reachLen = reach.len().coerceAtLeast(1e-5f)
        val maxReach = (upperLen + foreLen) * 0.999f
        var clamped = reachLen.coerceIn(abs(upperLen - foreLen) + 0.05f, maxReach)
        if (abs(clamped - reachLen) > 1e-6f) {
            // Out of reach as her shoulder rises: a hand below the bend (on the table, or at her vulva) slides toward
            // her head where it is drawn, keeping its height, so a resting hand stays on the table; otherwise (or if
            // sliding cannot bring it in) it is drawn straight in toward the shoulder.
            val slid = if (reachLen > maxReach && knuckles.y <= SitUpBend.Y0) slideIntoReach(wrist, shoulder, maxReach, angle, lying) else null
            val moved = slid ?: (shoulder + reach * (clamped / reachLen))
            handOrigin = handOrigin + (moved - wrist)
            wrist = moved
            clamped = (wrist - shoulder).len().coerceAtLeast(1e-5f)
        }
        val dir = (wrist - shoulder) * (1f / clamped)
        // The elbow keeps pointing the way it did, square to the new line from the shoulder to the wrist.
        val oldDir = (sol.wrist - shoulder).normalized()
        val oldOffset = (sol.elbow - shoulder) - oldDir * (sol.elbow - shoulder).dot(oldDir)
        var pole = oldOffset - dir * oldOffset.dot(dir)
        if (pole.len() < 1e-4f) {
            val fallback = Vec3(sol.side * 0.85f, 0f, -0.52f)
            pole = fallback - dir * fallback.dot(dir)
        }
        pole = pole.normalized()
        val a = (upperLen * upperLen - foreLen * foreLen + clamped * clamped) / (2f * clamped)
        val h = sqrt((upperLen * upperLen - a * a).coerceAtLeast(0f))
        if (lying != null) {
            val bed = BackBed(angle, lying)
            pole = offTheBed(shoulder + dir * a, dir, pole, h, bed, min(BackBed.ELBOW, sol.elbow.z - BlossomBodyBuilder.mattressSurfaceZ(sol.elbow.y)))
            pole = offHer(shoulder + dir * a, dir, pole, h, bed, wrist, sol)
        }
        val elbow = shoulder + dir * a + pole * h

        val ph = sol.poseHand
        return sol.copy(
            elbow = elbow,
            wrist = wrist,
            poseUpper = swingFrame(sol.poseUpper, sol.elbow - shoulder, elbow - shoulder, shoulder),
            poseForearm = swingFrame(sol.poseForearm, sol.wrist - sol.elbow, wrist - elbow, elbow),
            poseHand = OrthoFrame(handOrigin, turned(ph.axisX), turned(ph.axisY), turned(ph.axisZ)),
            isActivePose = true
        )
    }

    /**
     * The way [pole] an elbow points off the line [dir] from her shoulder to her wrist, [h] from [at] on it, turned round
     * that line no further than brings the elbow [high] above the [bed], or as near as it comes.
     */
    private fun offTheBed(at: Vec3, dir: Vec3, pole: Vec3, h: Float, bed: BackBed, high: Float): Vec3 {
        if (h < 1e-3f) return pole
        val across = dir.cross(pole)
        var out = pole
        // The bed is as good as flat: a second round takes care of its slope.
        repeat(2) {
            val need = high - bed.clear(at + out * h)
            if (need <= 0f) return out
            val p = pole.dot(bed.up); val q = across.dot(bed.up)
            val r = sqrt(p * p + q * q)
            if (r < 1e-4f) return out
            val best = atan2(q, p)
            val t = ((out.dot(bed.up) + need / h) / r).coerceIn(-1f, 1f)
            val to = if (best >= 0f) best - acos(t) else best + acos(t)
            out = pole * cos(to) + across * sin(to)
        }
        return out
    }

    /** [pole] turned up from the [bed] until her forearm to [wrist] is no deeper in her trunk than [lay], her arm as she lay straight, or as near as it comes. */
    private fun offHer(at: Vec3, dir: Vec3, pole: Vec3, h: Float, bed: BackBed, wrist: Vec3, lay: SideArmIkSolution): Vec3 {
        val across = dir.cross(pole)
        val top = atan2(across.dot(bed.up), pole.dot(bed.up))
        if (h < 1e-3f || abs(top) < 1e-3f) return pole
        val flat = BackBed(0f)
        val may = FloatArray(FOREARM_POINTS) { min(flat.offTrunk(lay.elbow + (lay.wrist - lay.elbow) * ((it + 1f) / FOREARM_POINTS)), OFF_HER) - 0.02f }
        fun turned(t: Float) = pole * cos(t) + across * sin(t)
        fun ok(t: Float): Boolean {
            val el = at + turned(t) * h
            return may.indices.all { bed.offTrunk(el + (wrist - el) * ((it + 1f) / FOREARM_POINTS)) >= may[it] }
        }
        if (ok(0f)) return pole
        var lo = 0f
        for (i in 1..FOREARM_POINTS) {
            var hi = top * i / FOREARM_POINTS
            if (ok(hi)) {
                repeat(8) { val mid = 0.5f * (lo + hi); if (ok(mid)) hi = mid else lo = mid }
                return turned(hi)
            }
            lo = hi
        }
        return turned(top)
    }

    /** The points along a forearm looked at, and how far off her trunk is far enough. */
    private const val FOREARM_POINTS = 8
    private const val OFF_HER = 0.15f

    /**
     * Where a wrist the sit-up has carried out of reach slides to, in her upper body's frame: along the drawn world's
     * y (toward her head), at its drawn height, until it is [reach] from the shoulder; null when no slide can do it.
     * The upper body's frame is drawn rigidly turned ([SitUpBend.upper]), so distances are the same in both frames.
     */
    private fun slideIntoReach(wrist: Vec3, shoulder: Vec3, reach: Float, angle: Float, lying: LyingBend?): Vec3? {
        val bed = BackBed(angle, lying)
        val w = bed.drawn(wrist)
        val d = w - bed.drawn(shoulder)
        val disc = d.y * d.y - (d.dot(d) - reach * reach)
        if (disc < 0f) return null
        val t = -d.y - sqrt(disc)
        if (t < 0f) return null
        val q = FloatArray(3)
        SitUpBend.upperInverse(w.x, w.y + t, w.z, angle, q)
        lying?.chestInverse(q[0], q[1], q[2], q)
        return Vec3(q[0], q[1], q[2])
    }

    /** How far along the hand from the wrist its knuckles are: where the sit-up carries the hand from. */
    internal val SIT_UP_HAND_ANCHOR: Float = dist3(WRIST_AX, WRIST_Y, WRIST_Z, PALM_TIP_AX, PALM_TIP_Y, PALM_TIP_Z)

    /** [frame] swung by the least turn that takes direction [from] onto [to], with its origin at [origin]. */
    private fun swingFrame(frame: OrthoFrame, from: Vec3, to: Vec3, origin: Vec3): OrthoFrame {
        val a = from.normalized()
        val b = to.normalized()
        val axis = a.cross(b)
        val sn = axis.len()
        val c = a.dot(b).coerceIn(-1f, 1f)
        if (sn < 1e-6f) return frame.copy(origin = origin)
        val k = axis * (1f / sn)
        fun rot(v: Vec3): Vec3 = v * c + k.cross(v) * sn + k * (k.dot(v) * (1f - c))
        return OrthoFrame(origin, rot(frame.axisX), rot(frame.axisY), rot(frame.axisZ))
    }

    /** A point the arm rig posed in her upper body's frame, in the rest frame the renderer bends ([SitUpBend], and [lying] as her trunk bends there). */
    internal fun sitUpRest(p: Vec3, angle: Float, lying: LyingBend? = null): Vec3 {
        if (angle <= 0f && lying == null) return p
        val d = BackBed(angle, lying).drawn(p)
        val q = FloatArray(3)
        SitUpBend.unbend(d.x, d.y, d.z, angle, q)
        lying?.unbend(q[0], q[1], q[2], q)
        return Vec3(q[0], q[1], q[2])
    }

    /** A point of her arm posed in her upper body's frame as its mesh is written: the renderer carries it with her chest ([LyingBend.chest]), then sits her up. */
    private fun written(p: Vec3, angle: Float, lying: LyingBend?): Vec3 {
        if (lying == null || angle <= 0f) return if (lying == null) sitUpRest(p, angle) else p
        val q = FloatArray(6)
        lying.armToRest(p.x, p.y, p.z, 0f, 0f, 1f, angle, q)
        return Vec3(q[0], q[1], q[2])
    }

    /** [written] with its normal. */
    private fun armToRest(px: Float, py: Float, pz: Float, nx: Float, ny: Float, nz: Float, angle: Float, lying: LyingBend?, out: FloatArray) =
        if (lying == null) SitUpBend.armToRest(px, py, pz, nx, ny, nz, angle, out) else lying.armToRest(px, py, pz, nx, ny, nz, angle, out)

    /** Rewrites a hand mesh's vertices (its first [count]), posed in her upper body's frame, into the rest frame the renderer bends. */
    private fun sitUpRestMesh(mesh: DynamicGlMesh, angle: Float, lying: LyingBend?, tmp: FloatArray, count: Int = mesh.vertexCount) {
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        for (v in 0 until count) {
            val o = v * stride
            armToRest(data[o], data[o + 1], data[o + 2], data[o + 3], data[o + 4], data[o + 5], angle, lying, tmp)
            for (i in 0 until 6) data[o + i] = tmp[i]
        }
    }

    private fun applySolvedArmAndHandPose(
        bodyMesh: DynamicGlMesh,
        palmsMesh: DynamicGlMesh,
        handsMesh: DynamicGlMesh,
        nailsMesh: DynamicGlMesh,
        cache: ArmSkinCache,
        leftSol: SideArmIkSolution,
        rightSol: SideArmIkSolution,
        relaxedHands: Boolean,
        commitBody: Boolean,
        commitNails: Boolean,
        useJointVolumePreservation: Boolean = false,
        astraHands: Boolean = false,
        sitUpAngle: Float = 0f,
        lying: LyingBend? = null,
        firmMuscles: Boolean = false,
        leftCarries: Boolean = false,
        rightCarries: Boolean = false
    ) {

        cache.lastLeftElbowPos = written(leftSol.elbow, sitUpAngle, lying)
        cache.lastRightElbowPos = written(rightSol.elbow, sitUpAngle, lying)
        cache.posedLeftWrist = leftSol.wrist
        cache.posedRightWrist = rightSol.wrist
        cache.lastLeftWristPos = written(leftSol.wrist, sitUpAngle, lying)
        cache.lastRightWristPos = written(rightSol.wrist, sitUpAngle, lying)
        cache.lastLeftPalmPos = written(leftSol.poseHand.localToWorldPoint(0f, 0.34f, 0f), sitUpAngle, lying)
        cache.lastRightPalmPos = written(rightSol.poseHand.localToWorldPoint(0f, 0.34f, 0f), sitUpAngle, lying)

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bData = bodyMesh.vertexData
        val bIdx = cache.bodyVertIndices
        val bBase = cache.bodyBasePosNorm
        val bSides = cache.bodySides
        val wT = cache.wTorso
        val wU = cache.wUpper
        val wF = cache.wForearm
        val wH = cache.wHand
        val hFor = cache.hForearm

        // Precompute constant per-side delta-rotation basis columns once outside the vertex loop
        // The upper arm's skin turns with its own frames (see [ArmSkinFrames]), not the IK bone frame's.
        val lSkin = if (leftSol.isActivePose) armSkinFrames(leftSol) else null
        val rSkin = if (rightSol.isActivePose) armSkinFrames(rightSol) else null
        val rot9 = FloatArray(9)
        val lFor0 = if (leftSol.isActivePose) rotWorldAxis(leftSol.restForearm, leftSol.poseForearm, 1f, 0f, 0f) else Vec3(1f, 0f, 0f)
        val lFor1 = if (leftSol.isActivePose) rotWorldAxis(leftSol.restForearm, leftSol.poseForearm, 0f, 1f, 0f) else Vec3(0f, 1f, 0f)
        val lHd0 = if (leftSol.isActivePose) rotWorldAxis(leftSol.restHand, leftSol.poseHand, 1f, 0f, 0f) else Vec3(1f, 0f, 0f)
        val lHd1 = if (leftSol.isActivePose) rotWorldAxis(leftSol.restHand, leftSol.poseHand, 0f, 1f, 0f) else Vec3(0f, 1f, 0f)
        val rFor0 = if (rightSol.isActivePose) rotWorldAxis(rightSol.restForearm, rightSol.poseForearm, 1f, 0f, 0f) else Vec3(1f, 0f, 0f)
        val rFor1 = if (rightSol.isActivePose) rotWorldAxis(rightSol.restForearm, rightSol.poseForearm, 0f, 1f, 0f) else Vec3(0f, 1f, 0f)
        val rHd0 = if (rightSol.isActivePose) rotWorldAxis(rightSol.restHand, rightSol.poseHand, 1f, 0f, 0f) else Vec3(1f, 0f, 0f)
        val rHd1 = if (rightSol.isActivePose) rotWorldAxis(rightSol.restHand, rightSol.poseHand, 0f, 1f, 0f) else Vec3(0f, 1f, 0f)
        // v64.0 Precomputed elbow-flexion & shoulder-abduction volume-preservation scalars per side
        val lElbowFlex = if (useJointVolumePreservation && leftSol.isActivePose) {
            val restDot = leftSol.restUpper.axisY.dot(leftSol.restForearm.axisY).coerceIn(-1f, 1f)
            val poseDot = leftSol.poseUpper.axisY.dot(leftSol.poseForearm.axisY).coerceIn(-1f, 1f)
            (acos(poseDot) - acos(restDot)).coerceIn(0f, 2.2f)
        } else 0f
        val rElbowFlex = if (useJointVolumePreservation && rightSol.isActivePose) {
            val restDot = rightSol.restUpper.axisY.dot(rightSol.restForearm.axisY).coerceIn(-1f, 1f)
            val poseDot = rightSol.poseUpper.axisY.dot(rightSol.poseForearm.axisY).coerceIn(-1f, 1f)
            (acos(poseDot) - acos(restDot)).coerceIn(0f, 2.2f)
        } else 0f
        val lShoulderDelta = if (useJointVolumePreservation && leftSol.isActivePose) {
            acos(leftSol.restUpper.axisY.dot(leftSol.poseUpper.axisY).coerceIn(-1f, 1f)).coerceIn(0f, 1.8f)
        } else 0f
        val rShoulderDelta = if (useJointVolumePreservation && rightSol.isActivePose) {
            acos(rightSol.restUpper.axisY.dot(rightSol.poseUpper.axisY).coerceIn(-1f, 1f)).coerceIn(0f, 1.8f)
        } else 0f

        // v67.0 Precomputed clavicle/shoulder-girdle protraction, elevation & axillary fold coupling per side
        val wClavArr = cache.wClavicle
        val wAxArr = cache.wAxilla
        val hasClavWeights = wClavArr.size == bIdx.size && wAxArr.size == bIdx.size
        val lShDx = if (leftSol.isActivePose) leftSol.shoulder.x - leftSol.restUpper.origin.x else 0f
        val lShDy = if (leftSol.isActivePose) leftSol.shoulder.y - leftSol.restUpper.origin.y else 0f
        val lShDz = if (leftSol.isActivePose) leftSol.shoulder.z - leftSol.restUpper.origin.z else 0f
        val rShDx = if (rightSol.isActivePose) rightSol.shoulder.x - rightSol.restUpper.origin.x else 0f
        val rShDy = if (rightSol.isActivePose) rightSol.shoulder.y - rightSol.restUpper.origin.y else 0f
        val rShDz = if (rightSol.isActivePose) rightSol.shoulder.z - rightSol.restUpper.origin.z else 0f
        val lArmRaise = if (leftSol.isActivePose) {
            ((leftSol.poseUpper.axisY.z - leftSol.restUpper.axisY.z).coerceAtLeast(0f) * 0.72f +
                (leftSol.poseUpper.axisY.y - leftSol.restUpper.axisY.y).coerceAtLeast(0f) * 0.55f).coerceIn(0f, 1f)
        } else 0f
        val rArmRaise = if (rightSol.isActivePose) {
            ((rightSol.poseUpper.axisY.z - rightSol.restUpper.axisY.z).coerceAtLeast(0f) * 0.72f +
                (rightSol.poseUpper.axisY.y - rightSol.restUpper.axisY.y).coerceAtLeast(0f) * 0.55f).coerceIn(0f, 1f)
        } else 0f
        val tmp6 = FloatArray(6)
        // How far the IK forearm frame is rolled about its own length from a pure bend off the upper arm's skin frame:
        // none of it at the elbow (a hinge), all of it by the wrist, the way pronation is.
        val lElbowTwist = lSkin?.tau ?: 0f
        val rElbowTwist = rSkin?.tau ?: 0f
        val lFirm = if (firmMuscles && lSkin != null) MuscleFirming.arm(leftSol, lSkin, leftCarries) else null
        val rFirm = if (firmMuscles && rSkin != null) MuscleFirming.arm(rightSol, rSkin, rightCarries) else null

        for (k in bIdx.indices) {
            val isLeft = bSides[k] < 0f
            val sol = if (isLeft) leftSol else rightSol
            val src = k * 6
            var px = bBase[src]; var py = bBase[src + 1]; var pz = bBase[src + 2]
            var nx = bBase[src + 3]; var ny = bBase[src + 4]; var nz = bBase[src + 5]
            (if (isLeft) lFirm else rFirm)?.let { firm ->
                System.arraycopy(bBase, src, tmp6, 0, 6)
                firm.apply(cache.muscles, k, MuscleFirming.index(bSides[k]), tmp6)
                px = tmp6[0]; py = tmp6[1]; pz = tmp6[2]
                nx = tmp6[3]; ny = tmp6[4]; nz = tmp6[5]
            }

            if (!sol.isActivePose) {
                val dst = bIdx[k] * stride
                bData[dst] = px; bData[dst + 1] = py; bData[dst + 2] = pz
                bData[dst + 3] = nx; bData[dst + 4] = ny; bData[dst + 5] = nz
                continue
            }

            val wt = wT[k]
            val wu = wU[k]
            val wf = wF[k]
            val wh = wH[k]

            // v67.0 Clavicle & shoulder-girdle displacement on torso/acromial root vertices:
            // Pivots smoothly from the sternoclavicular joint (ax ~ 0.30) toward the live shoulder joint
            // so the collarbone, upper trapezius & upper-chest pectoral transition move WITH the arm!
            var torsoPx = px; var torsoPy = py; var torsoPz = pz
            var torsoNx = nx; var torsoNy = ny; var torsoNz = nz
            if (hasClavWeights && wt > 0.0001f) {
                val wc = wClavArr[k]
                if (wc > 0.001f) {
                    val ax = abs(px)
                    val lever = smoothStep(0.30f, 1.32f, ax)
                    val shDx = if (isLeft) lShDx else rShDx
                    val shDy = if (isLeft) lShDy else rShDy
                    val shDz = if (isLeft) lShDz else rShDz
                    val armRaise = if (isLeft) lArmRaise else rArmRaise
                    val cw = wc * lever
                    val clavLiftY = shDy * 0.44f + 0.020f * armRaise
                    val clavProtZ = shDz * 0.34f + 0.014f * armRaise
                    val clavSlideX = shDx * 0.38f
                    torsoPx += clavSlideX * cw
                    torsoPy += clavLiftY * cw
                    torsoPz += clavProtZ * cw
                    // Subtle matching normal tilt along the elevating clavicle ridge
                    torsoNy += (-clavProtZ * 0.28f) * cw
                    torsoNz += (clavLiftY * 0.24f) * cw
                }
            }

            val armPx: Float
            val armPy: Float
            val armPz: Float
            val armNx: Float
            val armNy: Float
            val armNz: Float
            var upperOnly = false

            if (wt >= 0.9999f) {
                armPx = torsoPx; armPy = torsoPy; armPz = torsoPz
                armNx = torsoNx; armNy = torsoNy; armNz = torsoNz
            } else if (wf > 0.0001f && wh > 0.0001f) {
                // Volume-preserving orthonormal wrist joint blend around w0 -> wrist (ZERO wrist pinch or kink!)
                val angleRad = sol.wristTwistRad * hFor[k] + (if (isLeft) lElbowTwist else rElbowTwist) * elbowTwistShare(hFor[k])
                val f0x: Float; val f0y: Float; val f0z: Float
                val f1x: Float; val f1y: Float; val f1z: Float
                if (abs(angleRad) < 1e-5f) {
                    val f0 = if (isLeft) lFor0 else rFor0
                    val f1 = if (isLeft) lFor1 else rFor1
                    f0x = f0.x; f0y = f0.y; f0z = f0.z
                    f1x = f1.x; f1y = f1.y; f1z = f1.z
                } else {
                    val rf = sol.restForearm
                    val pf = sol.poseForearm
                    val c = cos(angleRad); val s = sin(angleRad)
                    val txX = pf.axisX.x * c + pf.axisZ.x * s
                    val txY = pf.axisX.y * c + pf.axisZ.y * s
                    val txZ = pf.axisX.z * c + pf.axisZ.z * s
                    val tzX = pf.axisZ.x * c - pf.axisX.x * s
                    val tzY = pf.axisZ.y * c - pf.axisX.y * s
                    val tzZ = pf.axisZ.z * c - pf.axisX.z * s
                    f0x = txX * rf.axisX.x + pf.axisY.x * rf.axisY.x + tzX * rf.axisZ.x
                    f0y = txY * rf.axisX.x + pf.axisY.y * rf.axisY.x + tzY * rf.axisZ.x
                    f0z = txZ * rf.axisX.x + pf.axisY.z * rf.axisY.x + tzZ * rf.axisZ.x
                    f1x = txX * rf.axisX.y + pf.axisY.x * rf.axisY.y + tzX * rf.axisZ.y
                    f1y = txY * rf.axisX.y + pf.axisY.y * rf.axisY.y + tzY * rf.axisZ.y
                    f1z = txZ * rf.axisX.y + pf.axisY.z * rf.axisY.y + tzZ * rf.axisZ.y
                }
                val hd0 = if (isLeft) lHd0 else rHd0
                val hd1 = if (isLeft) lHd1 else rHd1
                val tBlend = wh / (wf + wh)
                applyBlendedJointTransformPrecomputed(
                    px, py, pz, nx, ny, nz,
                    sol.restHand.origin.x, sol.restHand.origin.y, sol.restHand.origin.z,
                    sol.wrist.x, sol.wrist.y, sol.wrist.z,
                    f0x, f0y, f0z, hd0.x, hd0.y, hd0.z,
                    f1x, f1y, f1z, hd1.x, hd1.y, hd1.z,
                    tBlend, tmp6
                )
                armPx = tmp6[0]; armPy = tmp6[1]; armPz = tmp6[2]
                armNx = tmp6[3]; armNy = tmp6[4]; armNz = tmp6[5]
            } else if (wu > 0.0001f && wf > 0.0001f) {
                // Volume-preserving orthonormal elbow joint blend around e0 -> elbow (ZERO elbow collapse!)
                // The elbow is a hinge: the band takes none of the forearm frame's roll; the forearm gives it back.
                val angleRad = sol.wristTwistRad * hFor[k] + (if (isLeft) lElbowTwist else rElbowTwist) * elbowTwistShare(hFor[k])
                val f0x: Float; val f0y: Float; val f0z: Float
                val f1x: Float; val f1y: Float; val f1z: Float
                if (abs(angleRad) < 1e-5f) {
                    val f0 = if (isLeft) lFor0 else rFor0
                    val f1 = if (isLeft) lFor1 else rFor1
                    f0x = f0.x; f0y = f0.y; f0z = f0.z
                    f1x = f1.x; f1y = f1.y; f1z = f1.z
                } else {
                    val rf = sol.restForearm
                    val pf = sol.poseForearm
                    val c = cos(angleRad); val s = sin(angleRad)
                    val txX = pf.axisX.x * c + pf.axisZ.x * s
                    val txY = pf.axisX.y * c + pf.axisZ.y * s
                    val txZ = pf.axisX.z * c + pf.axisZ.z * s
                    val tzX = pf.axisZ.x * c - pf.axisX.x * s
                    val tzY = pf.axisZ.y * c - pf.axisX.y * s
                    val tzZ = pf.axisZ.z * c - pf.axisX.z * s
                    f0x = txX * rf.axisX.x + pf.axisY.x * rf.axisY.x + tzX * rf.axisZ.x
                    f0y = txY * rf.axisX.x + pf.axisY.y * rf.axisY.x + tzY * rf.axisZ.x
                    f0z = txZ * rf.axisX.x + pf.axisY.z * rf.axisY.x + tzZ * rf.axisZ.x
                    f1x = txX * rf.axisX.y + pf.axisY.x * rf.axisY.y + tzX * rf.axisZ.y
                    f1y = txY * rf.axisX.y + pf.axisY.y * rf.axisY.y + tzY * rf.axisZ.y
                    f1z = txZ * rf.axisX.y + pf.axisY.z * rf.axisY.y + tzZ * rf.axisZ.y
                }
                upperSkinRotation((if (isLeft) lSkin else rSkin)!!, sol, px, py, pz, rot9)
                val tBlend = wf / (wu + wf)
                // The elbow bends far (up to ~130°, a hand over the mouth): turn through it at an even rate. Averaging
                // the two frames' axes crowded the turn into the middle of the band, folding the inner crease's skin
                // over itself.
                applySlerpJointTransform(
                    px, py, pz, nx, ny, nz,
                    sol.restForearm.origin.x, sol.restForearm.origin.y, sol.restForearm.origin.z,
                    sol.elbow.x, sol.elbow.y, sol.elbow.z,
                    rot9[0], rot9[3], rot9[6], rot9[1], rot9[4], rot9[7],
                    f0x, f0y, f0z, f1x, f1y, f1z,
                    tBlend, tmp6
                )
                armPx = tmp6[0]; armPy = tmp6[1]; armPz = tmp6[2]
                armNx = tmp6[3]; armNy = tmp6[4]; armNz = tmp6[5]
            } else if (wh >= wf && wh >= wu) {
                transformPointAndNormalBetweenFrames(sol.restHand, sol.poseHand, px, py, pz, nx, ny, nz, tmp6)
                armPx = tmp6[0]; armPy = tmp6[1]; armPz = tmp6[2]
                armNx = tmp6[3]; armNy = tmp6[4]; armNz = tmp6[5]
            } else if (wf >= wu) {
                val rf = sol.restForearm
                val pf = sol.poseForearm
                val angleRad = sol.wristTwistRad * hFor[k] + (if (isLeft) lElbowTwist else rElbowTwist) * elbowTwistShare(hFor[k])
                val txX: Float; val txY: Float; val txZ: Float
                val tzX: Float; val tzY: Float; val tzZ: Float
                if (abs(angleRad) < 1e-5f) {
                    txX = pf.axisX.x; txY = pf.axisX.y; txZ = pf.axisX.z
                    tzX = pf.axisZ.x; tzY = pf.axisZ.y; tzZ = pf.axisZ.z
                } else {
                    val c = cos(angleRad); val s = sin(angleRad)
                    txX = pf.axisX.x * c + pf.axisZ.x * s
                    txY = pf.axisX.y * c + pf.axisZ.y * s
                    txZ = pf.axisX.z * c + pf.axisZ.z * s
                    tzX = pf.axisZ.x * c - pf.axisX.x * s
                    tzY = pf.axisZ.y * c - pf.axisX.y * s
                    tzZ = pf.axisZ.z * c - pf.axisX.z * s
                }
                val dx = px - rf.origin.x
                val dy = py - rf.origin.y
                val dz = pz - rf.origin.z
                val lpx = dx * rf.axisX.x + dy * rf.axisX.y + dz * rf.axisX.z
                val lpy = dx * rf.axisY.x + dy * rf.axisY.y + dz * rf.axisY.z
                val lpz = dx * rf.axisZ.x + dy * rf.axisZ.y + dz * rf.axisZ.z
                armPx = pf.origin.x + txX * lpx + pf.axisY.x * lpy + tzX * lpz
                armPy = pf.origin.y + txY * lpx + pf.axisY.y * lpy + tzY * lpz
                armPz = pf.origin.z + txZ * lpx + pf.axisY.z * lpy + tzZ * lpz

                val lnx = nx * rf.axisX.x + ny * rf.axisX.y + nz * rf.axisX.z
                val lny = nx * rf.axisY.x + ny * rf.axisY.y + nz * rf.axisY.z
                val lnz = nx * rf.axisZ.x + ny * rf.axisZ.y + nz * rf.axisZ.z
                armNx = txX * lnx + pf.axisY.x * lny + tzX * lnz
                armNy = txY * lnx + pf.axisY.y * lny + tzY * lnz
                armNz = txZ * lnx + pf.axisY.z * lny + tzZ * lnz
            } else {
                upperOnly = true
                upperSkinRotation((if (isLeft) lSkin else rSkin)!!, sol, px, py, pz, rot9)
                val ro = sol.restUpper.origin
                val po = sol.poseUpper.origin
                val dx = px - ro.x; val dy = py - ro.y; val dz = pz - ro.z
                armPx = po.x + rot9[0] * dx + rot9[1] * dy + rot9[2] * dz
                armPy = po.y + rot9[3] * dx + rot9[4] * dy + rot9[5] * dz
                armPz = po.z + rot9[6] * dx + rot9[7] * dy + rot9[8] * dz
                armNx = rot9[0] * nx + rot9[1] * ny + rot9[2] * nz
                armNy = rot9[3] * nx + rot9[4] * ny + rot9[5] * nz
                armNz = rot9[6] * nx + rot9[7] * ny + rot9[8] * nz
            }

            val wArm = 1f - wt
            val armRaiseHere = if (isLeft) lArmRaise else rArmRaise
            // Superior deltoid / acromion crown glide: as the arm raises forward/upward, the top of the
            // deltoid slides smoothly over the humeral head instead of rotating 90° backward/downward into a V-notch.
            val supCapSlide = if (upperOnly && armRaiseHere > 0.001f && py > SHOULDER_Y - 0.16f) {
                val supY = smoothStep(SHOULDER_Y - 0.16f, SHOULDER_Y + 0.32f, py)
                val supLat = 1f - smoothStep(SHOULDER_AX + 0.24f, SHOULDER_AX + 0.62f, abs(px))
                0.70f * supY * supLat * armRaiseHere
            } else 0f
            var outPx: Float; var outPy: Float; var outPz: Float
            val outNx: Float; val outNy: Float; val outNz: Float
            if (upperOnly && (wt > 0.0001f || supCapSlide > 0.001f)) {
                // Shoulder and armpit skin between the torso and the upper arm: turned part of the way about the
                // shoulder (with superior deltoid cap rotation softened so the crown stays rounded over the humeral head).
                val ro = sol.restUpper.origin
                val po = sol.poseUpper.origin
                val wRot = wArm * (1f - supCapSlide)
                applySlerpJointTransform(
                    px, py, pz, nx, ny, nz,
                    ro.x, ro.y, ro.z,
                    ro.x + (po.x - ro.x) * wArm, ro.y + (po.y - ro.y) * wArm, ro.z + (po.z - ro.z) * wArm,
                    1f, 0f, 0f, 0f, 1f, 0f,
                    rot9[0], rot9[3], rot9[6], rot9[1], rot9[4], rot9[7],
                    wRot, tmp6
                )
                // The torso's own movement (the clavicle girdle) on its share.
                outPx = tmp6[0] + (torsoPx - px) * wt
                outPy = tmp6[1] + (torsoPy - py) * wt
                outPz = tmp6[2] + (torsoPz - pz) * wt
                outNx = tmp6[3] + (torsoNx - nx) * wt
                outNy = tmp6[4] + (torsoNy - ny) * wt
                outNz = tmp6[5] + (torsoNz - nz) * wt
            } else if (wt > 0.0001f) {
                outPx = torsoPx * wt + armPx * wArm
                outPy = torsoPy * wt + armPy * wArm
                outPz = torsoPz * wt + armPz * wArm
                outNx = torsoNx * wt + armNx * wArm
                outNy = torsoNy * wt + armNy * wArm
                outNz = torsoNz * wt + armNz * wArm
            } else {
                outPx = armPx; outPy = armPy; outPz = armPz
                outNx = armNx; outNy = armNy; outNz = armNz
            }

            // v67.0 Anterior axillary fold (underarm) soft-tissue cushion during forward/across-chest arm poses
            if (hasClavWeights) {
                val wa = wAxArr[k]
                val armRaise = if (isLeft) lArmRaise else rArmRaise
                if (wa > 0.002f && armRaise > 0.02f) {
                    val axLift = 0.044f * armRaise * wa
                    outPz += axLift
                    outPy += 0.022f * armRaise * wa
                }
            }

            if (useJointVolumePreservation) {
                // v64.0 Localized elbow & shoulder joint volume preservation strictly inside joint blend bands
                val elbowFlex = if (isLeft) lElbowFlex else rElbowFlex
                val elbowBand = 4f * wu * wf
                if (elbowFlex > 0.04f && elbowBand > 0.01f) {
                    val rx = outPx - sol.elbow.x
                    val ry = outPy - sol.elbow.y
                    val rz = outPz - sol.elbow.z
                    val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-4f)
                    val swell = 0.024f * (elbowFlex / 1.8f).coerceIn(0f, 1f) * elbowBand
                    outPx += (rx / rLen) * swell
                    outPy += (ry / rLen) * swell
                    outPz += (rz / rLen) * swell
                }
                val shDelta = if (isLeft) lShoulderDelta else rShoulderDelta
                val shBand = 4f * wt * wu
                if (shDelta > 0.04f && shBand > 0.01f) {
                    val rx = outPx - sol.shoulder.x
                    val ry = outPy - sol.shoulder.y
                    val rz = outPz - sol.shoulder.z
                    val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-4f)
                    val swell = 0.028f * (shDelta / 1.4f).coerceIn(0f, 1f) * shBand
                    outPx += (rx / rLen) * swell
                    outPy += (ry / rLen) * swell
                    outPz += (rz / rLen) * swell
                }
            }

            val invNLen = 1f / sqrt(outNx * outNx + outNy * outNy + outNz * outNz).coerceAtLeast(1e-5f)
            val dst = bIdx[k] * stride
            if (sol.isAllFours) outPz = min(outPz, sol.tableLimitZ(outPy, 0.018f))
            bData[dst] = outPx; bData[dst + 1] = outPy; bData[dst + 2] = outPz
            bData[dst + 3] = outNx * invNLen; bData[dst + 4] = outNy * invNLen; bData[dst + 5] = outNz * invNLen
        }
        cache.armpit?.let { pit ->
            fun swingOf(sol: SideArmIkSolution): Float = if (!sol.isActivePose) 0f else
                smoothStep(ARMPIT_RELAX_FROM_SWING, ARMPIT_RELAX_FULL_SWING, acos(sol.restUpper.axisY.dot(sol.poseUpper.axisY).coerceIn(-1f, 1f)))
            relaxArmpits(pit, bData, swingOf(leftSol), swingOf(rightSol))
        }
        val sitUpTmp = FloatArray(6)
        if (sitUpAngle > 0f) {
            // Sitting up: the arm was posed in her upper body's frame; write it where the renderer's bend will carry
            // it rigidly with her chest (the torso's own share stays in the rest frame the bend acts on).
            for (k in bIdx.indices) {
                val wArm = 1f - wT[k]
                if (wArm <= 1e-4f) continue
                val o = bIdx[k] * stride
                armToRest(bData[o], bData[o + 1], bData[o + 2], bData[o + 3], bData[o + 4], bData[o + 5], sitUpAngle, lying, sitUpTmp)
                for (i in 0 until 3) bData[o + i] += (sitUpTmp[i] - bData[o + i]) * wArm
                val nx = bData[o + 3] + (sitUpTmp[3] - bData[o + 3]) * wArm
                val ny = bData[o + 4] + (sitUpTmp[4] - bData[o + 4]) * wArm
                val nz = bData[o + 5] + (sitUpTmp[5] - bData[o + 5]) * wArm
                val inv = 1f / sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                bData[o + 3] = nx * inv; bData[o + 4] = ny * inv; bData[o + 5] = nz * inv
            }
        }
        if (commitBody) {
            bodyMesh.commitVertices()
        }

        // Update sculpted high-res parametric palms, all 10 multi-joint articulated fingers & 10 matching glossy 3D fingernails
        BlossomUpperBodyBuilder.updateArticulatedPalmsMesh(
            palmsMesh = palmsMesh,
            leftSol = leftSol,
            rightSol = rightSol,
            relaxedHands = relaxedHands,
            astraHands = astraHands
        )
        BlossomUpperBodyBuilder.updateArticulatedHandsAndFingernails(
            handsMesh = handsMesh,
            nailsMesh = nailsMesh,
            leftSol = leftSol,
            rightSol = rightSol,
            relaxedHands = relaxedHands,
            astraHands = astraHands,
            commitNails = commitNails
        )
        if (sitUpAngle > 0f) {
            sitUpRestMesh(palmsMesh, sitUpAngle, lying, sitUpTmp)
            palmsMesh.commitVertices()
            sitUpRestMesh(handsMesh, sitUpAngle, lying, sitUpTmp)
            handsMesh.commitVertices()
            // Her toenails share the mesh and belong to her feet: they stay.
            sitUpRestMesh(nailsMesh, sitUpAngle, lying, sitUpTmp, BlossomUpperBodyBuilder.FINGERNAIL_VERTS)
            if (commitNails) nailsMesh.commitVertices()
        }
    }

    /**
     * Evaluates the world-space fingertip pad position of any finger (`0 = Thumb .. 4 = Pinky`)
     * for unit verification and anatomical contact checks.
     */
    fun computeFingertipWorldPosition(
        side: Float,
        fingerIndex: Int,
        poseProgress: Float,
        liveOuterSpread: Float,
        relaxedHands: Boolean = false,
        contactTarget: Vec3? = null
    ): Vec3 {
        val sol = solveSideArmIk(side, poseProgress, liveOuterSpread, contactTarget = contactTarget)
        val spec = BlossomUpperBodyBuilder.BLOSSOM_FINGER_SPECS[fingerIndex]
        val flex = resolveLocalFingerFlexWithThighClearance(fingerIndex, side, sol, relaxedHands)
        val spine = BlossomUpperBodyBuilder.evaluateArticulatedFingerSpine(spec, side, 0.92f, flex)
        val localPt = sol.restHand.worldToLocalPoint(spine.cx, spine.cy, spine.cz)
        return sol.poseHand.localToWorldPoint(localPt.x, localPt.y, localPt.z)
    }

    internal fun buildBoneFrame(start: Vec3, end: Vec3, zHint: Vec3): OrthoFrame {
        val axisY = (end - start).normalized()
        return buildFrameFromYAndZHint(start, axisY, zHint)
    }

    private fun buildFrameFromYAndZHint(origin: Vec3, axisY: Vec3, zHint: Vec3): OrthoFrame {
        var zProj = zHint - axisY * zHint.dot(axisY)
        if (zProj.len() < 1e-4f) {
            val fallback = if (abs(axisY.z) < 0.9f) Vec3(0f, 0f, 1f) else Vec3(1f, 0f, 0f)
            zProj = fallback - axisY * fallback.dot(axisY)
        }
        val axisZ = zProj.normalized()
        val axisX = axisY.cross(axisZ).normalized()
        return OrthoFrame(origin, axisX, axisY, axisZ)
    }

    /**
     * Maps a world basis direction `(vx, vy, vz)` through `rest -> pose` once per bone pair so hot
     * per-vertex joint-blend loops avoid recomputing constant delta-rotation columns.
     */
    internal fun rotWorldAxis(rest: OrthoFrame, pose: OrthoFrame, vx: Float, vy: Float, vz: Float): Vec3 {
        val l = rest.worldToLocalDir(vx, vy, vz)
        return pose.localToWorldDir(l.x, l.y, l.z)
    }

    /**
     * Zero-allocation scalar equivalent of `pose.localToWorldPoint(rest.worldToLocalPoint(p))` and
     * `pose.localToWorldDir(rest.worldToLocalDir(n))`, writing `[px, py, pz, nx, ny, nz]` into [out6]
     * with bit-for-bit identical floating-point evaluation order.
     */
    internal fun transformPointAndNormalBetweenFrames(
        rest: OrthoFrame,
        pose: OrthoFrame,
        px: Float, py: Float, pz: Float,
        nx: Float, ny: Float, nz: Float,
        out6: FloatArray
    ) {
        val dx = px - rest.origin.x
        val dy = py - rest.origin.y
        val dz = pz - rest.origin.z
        val lpx = dx * rest.axisX.x + dy * rest.axisX.y + dz * rest.axisX.z
        val lpy = dx * rest.axisY.x + dy * rest.axisY.y + dz * rest.axisY.z
        val lpz = dx * rest.axisZ.x + dy * rest.axisZ.y + dz * rest.axisZ.z
        out6[0] = pose.origin.x + pose.axisX.x * lpx + pose.axisY.x * lpy + pose.axisZ.x * lpz
        out6[1] = pose.origin.y + pose.axisX.y * lpx + pose.axisY.y * lpy + pose.axisZ.y * lpz
        out6[2] = pose.origin.z + pose.axisX.z * lpx + pose.axisY.z * lpy + pose.axisZ.z * lpz

        val lnx = nx * rest.axisX.x + ny * rest.axisX.y + nz * rest.axisX.z
        val lny = nx * rest.axisY.x + ny * rest.axisY.y + nz * rest.axisY.z
        val lnz = nx * rest.axisZ.x + ny * rest.axisZ.y + nz * rest.axisZ.z
        out6[3] = pose.axisX.x * lnx + pose.axisY.x * lny + pose.axisZ.x * lnz
        out6[4] = pose.axisX.y * lnx + pose.axisY.y * lny + pose.axisZ.y * lnz
        out6[5] = pose.axisX.z * lnx + pose.axisY.z * lny + pose.axisZ.z * lnz
    }

    /**
     * A joint blend turning at an even rate: the rotation [t] of the way from A (columns a0, a1, a0 x a1: where the
     * unit x and y go) to B (b0, b1), as an axis-angle slerp, applied to the rest point and normal about the rest pivot
     * and carried to the posed pivot. Writes (x, y, z, nx, ny, nz) into [out6].
     */
    internal fun applySlerpJointTransform(
        px: Float, py: Float, pz: Float,
        nx: Float, ny: Float, nz: Float,
        restPivotX: Float, restPivotY: Float, restPivotZ: Float,
        posePivotX: Float, posePivotY: Float, posePivotZ: Float,
        a0x: Float, a0y: Float, a0z: Float, a1x: Float, a1y: Float, a1z: Float,
        b0x: Float, b0y: Float, b0z: Float, b1x: Float, b1y: Float, b1z: Float,
        t: Float,
        out6: FloatArray
    ) {
        // A and B as matrices (columns c0, c1, c2).
        val a2x = a0y * a1z - a0z * a1y; val a2y = a0z * a1x - a0x * a1z; val a2z = a0x * a1y - a0y * a1x
        val b2x = b0y * b1z - b0z * b1y; val b2y = b0z * b1x - b0x * b1z; val b2z = b0x * b1y - b0y * b1x
        // Q = B * A^T, the turn from A to B.
        val q00 = b0x * a0x + b1x * a1x + b2x * a2x; val q01 = b0x * a0y + b1x * a1y + b2x * a2y; val q02 = b0x * a0z + b1x * a1z + b2x * a2z
        val q10 = b0y * a0x + b1y * a1x + b2y * a2x; val q11 = b0y * a0y + b1y * a1y + b2y * a2y; val q12 = b0y * a0z + b1y * a1z + b2y * a2z
        val q20 = b0z * a0x + b1z * a1x + b2z * a2x; val q21 = b0z * a0y + b1z * a1y + b2z * a2y; val q22 = b0z * a0z + b1z * a1z + b2z * a2z
        val cosT = ((q00 + q11 + q22 - 1f) * 0.5f).coerceIn(-1f, 1f)
        val theta = acos(cosT)
        var kx = q21 - q12; var ky = q02 - q20; var kz = q10 - q01
        val kl = sqrt(kx * kx + ky * ky + kz * kz)
        val tc = t.coerceIn(0f, 1f)
        // The partial turn R(t) applied after A: M = R(t) * A.
        val m00: Float; val m01: Float; val m02: Float
        val m10: Float; val m11: Float; val m12: Float
        val m20: Float; val m21: Float; val m22: Float
        if (kl < 1e-6f || theta < 1e-5f) {
            // No turn to speak of (or a half turn, which this joint never makes): fall back to A or B.
            val useB = tc >= 0.5f && theta >= 1e-5f
            m00 = if (useB) b0x else a0x; m10 = if (useB) b0y else a0y; m20 = if (useB) b0z else a0z
            m01 = if (useB) b1x else a1x; m11 = if (useB) b1y else a1y; m21 = if (useB) b1z else a1z
            m02 = if (useB) b2x else a2x; m12 = if (useB) b2y else a2y; m22 = if (useB) b2z else a2z
        } else {
            kx /= kl; ky /= kl; kz /= kl
            val ang = theta * tc
            val c = cos(ang); val sn = sin(ang); val v = 1f - c
            val r00 = c + kx * kx * v; val r01 = kx * ky * v - kz * sn; val r02 = kx * kz * v + ky * sn
            val r10 = ky * kx * v + kz * sn; val r11 = c + ky * ky * v; val r12 = ky * kz * v - kx * sn
            val r20 = kz * kx * v - ky * sn; val r21 = kz * ky * v + kx * sn; val r22 = c + kz * kz * v
            m00 = r00 * a0x + r01 * a0y + r02 * a0z; m10 = r10 * a0x + r11 * a0y + r12 * a0z; m20 = r20 * a0x + r21 * a0y + r22 * a0z
            m01 = r00 * a1x + r01 * a1y + r02 * a1z; m11 = r10 * a1x + r11 * a1y + r12 * a1z; m21 = r20 * a1x + r21 * a1y + r22 * a1z
            m02 = r00 * a2x + r01 * a2y + r02 * a2z; m12 = r10 * a2x + r11 * a2y + r12 * a2z; m22 = r20 * a2x + r21 * a2y + r22 * a2z
        }
        val dx = px - restPivotX; val dy = py - restPivotY; val dz = pz - restPivotZ
        out6[0] = posePivotX + m00 * dx + m01 * dy + m02 * dz
        out6[1] = posePivotY + m10 * dx + m11 * dy + m12 * dz
        out6[2] = posePivotZ + m20 * dx + m21 * dy + m22 * dz
        out6[3] = m00 * nx + m01 * ny + m02 * nz
        out6[4] = m10 * nx + m11 * ny + m12 * nz
        out6[5] = m20 * nx + m21 * ny + m22 * nz
    }

    /**
     * How much of the forearm frame's roll at the elbow ([elbowTwistAngle]) is taken back out at [hFor] along the
     * forearm (0 elbow .. 1 wrist): all of it through the elbow's blend band (whose forearm edge lies near 0.25), given
     * back along the forearm the way pronation is, none left at the wrist. One function for every branch, so the
     * band, the forearm and the wrist blend meet without a step.
     */
    internal fun elbowTwistShare(hFor: Float): Float = 1f - smoothStep(0.22f, 0.92f, hFor)

    /**
     * The skinning rotations of one arm's upper arm and elbow. The IK's bone frames take their roll from a world-up
     * hint, which spins as a bone passes upright (a hand over her mouth raises the upper arm almost straight up: ~100°
     * of roll the skin then had to wring out through the elbow, tearing its inner crease). The skin uses these instead:
     *  - [sw]: the swing taking the rest upper arm onto the posed one, with no roll of its own (row-major 3x3);
     *  - [rho]: a roll about the posed upper arm ([ux], [uy], [uz]) turning the elbow's rest hinge onto its posed hinge
     *    (the humerus turning so the inner crease faces into the bend), brought in as the elbow bends from ~50° to
     *    ~90° (a nearly straight elbow's hinge is barely defined), and given to the upper arm gradually down its length;
     *  - [tau]: the IK forearm frame's roll about the forearm from a pure bend off the upper arm's frame at the elbow,
     *    as an angle that, added to the forearm's twist, undoes that much of it.
     */
    internal class ArmSkinFrames(
        val sw: FloatArray,
        val ux: Float, val uy: Float, val uz: Float,
        val rho: Float,
        val tau: Float,
        val upperLen: Float
    )

    internal fun armSkinFrames(sol: SideArmIkSolution): ArmSkinFrames {
        val rU = sol.restUpper.axisY
        val pU = sol.poseUpper.axisY
        val rF = sol.restForearm.axisY
        val pF = sol.poseForearm.axisY
        val sw = FloatArray(9)
        swingMatrix(rU.x, rU.y, rU.z, pU.x, pU.y, pU.z, sw)
        // Hinges: the elbow's bending axis at rest and posed.
        var rhx = rU.y * rF.z - rU.z * rF.y; var rhy = rU.z * rF.x - rU.x * rF.z; var rhz = rU.x * rF.y - rU.y * rF.x
        var phx = pU.y * pF.z - pU.z * pF.y; var phy = pU.z * pF.x - pU.x * pF.z; var phz = pU.x * pF.y - pU.y * pF.x
        val rhl = sqrt(rhx * rhx + rhy * rhy + rhz * rhz)
        val phl = sqrt(phx * phx + phy * phy + phz * phz)
        val bend = acos((pU.x * pF.x + pU.y * pF.y + pU.z * pF.z).coerceIn(-1f, 1f))
        var rho = 0f
        if (rhl > 1e-4f && phl > 1e-4f) {
            rhx /= rhl; rhy /= rhl; rhz /= rhl
            phx /= phl; phy /= phl; phz /= phl
            // The rest hinge as the swing carries it, and the roll about the posed upper arm onto the posed hinge.
            val shx = sw[0] * rhx + sw[1] * rhy + sw[2] * rhz
            val shy = sw[3] * rhx + sw[4] * rhy + sw[5] * rhz
            val shz = sw[6] * rhx + sw[7] * rhy + sw[8] * rhz
            val cx = shy * phz - shz * phy; val cy = shz * phx - shx * phz; val cz = shx * phy - shy * phx
            val rollH = atan2(pU.x * cx + pU.y * cy + pU.z * cz, shx * phx + shy * phy + shz * phz)
            rho = rollH * smoothStep(HINGE_ROLL_FROM_BEND, HINGE_ROLL_FULL_BEND, bend)
        }
        // The upper arm's skin rotation at the elbow, the forearm's pure bend off it, and the IK forearm's roll from that.
        val ue = FloatArray(9)
        rollThen(pU.x, pU.y, pU.z, rho, sw, ue)
        val ftx = ue[0] * rF.x + ue[1] * rF.y + ue[2] * rF.z
        val fty = ue[3] * rF.x + ue[4] * rF.y + ue[5] * rF.z
        val ftz = ue[6] * rF.x + ue[7] * rF.y + ue[8] * rF.z
        val bnd = FloatArray(9)
        swingMatrix(ftx, fty, ftz, pF.x, pF.y, pF.z, bnd)
        val rx = sol.restForearm.axisX
        val x0 = ue[0] * rx.x + ue[1] * rx.y + ue[2] * rx.z
        val x1 = ue[3] * rx.x + ue[4] * rx.y + ue[5] * rx.z
        val x2 = ue[6] * rx.x + ue[7] * rx.y + ue[8] * rx.z
        val xbx = bnd[0] * x0 + bnd[1] * x1 + bnd[2] * x2
        val xby = bnd[3] * x0 + bnd[4] * x1 + bnd[5] * x2
        val xbz = bnd[6] * x0 + bnd[7] * x1 + bnd[8] * x2
        val pf = sol.poseForearm
        val tau = atan2(xbx * pf.axisZ.x + xby * pf.axisZ.y + xbz * pf.axisZ.z, xbx * pf.axisX.x + xby * pf.axisX.y + xbz * pf.axisX.z)
        val ro = sol.restUpper.origin
        val re = sol.restForearm.origin
        val upperLen = sqrt((re.x - ro.x) * (re.x - ro.x) + (re.y - ro.y) * (re.y - ro.y) + (re.z - ro.z) * (re.z - ro.z)).coerceAtLeast(1e-3f)
        return ArmSkinFrames(sw, pU.x, pU.y, pU.z, rho, tau, upperLen)
    }

    /** The forearm frame's roll from a pure bend at the elbow (see [ArmSkinFrames.tau]). */
    internal fun elbowTwistAngle(sol: SideArmIkSolution): Float = armSkinFrames(sol).tau

    /** Share of [ArmSkinFrames.rho] the upper arm's skin takes at [u] along it (0 shoulder .. 1 elbow). */
    internal fun upperRollShare(u: Float): Float = smoothStep(0.24f, 0.80f, u)

    /** The upper arm skin's rotation (row-major, into [out9]) for the rest point ([px], [py], [pz]). */
    internal fun upperSkinRotation(f: ArmSkinFrames, sol: SideArmIkSolution, px: Float, py: Float, pz: Float, out9: FloatArray) {
        val ro = sol.restUpper.origin
        val ra = sol.restUpper.axisY
        val u = (((px - ro.x) * ra.x + (py - ro.y) * ra.y + (pz - ro.z) * ra.z) / f.upperLen).coerceIn(0f, 1f)
        rollThen(f.ux, f.uy, f.uz, f.rho * upperRollShare(u), f.sw, out9)
    }

    /** Row-major rotation turning unit (ax, ay, az) onto unit (bx, by, bz) the short way (identity if they agree). */
    internal fun swingMatrix(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, out9: FloatArray) {
        var kx = ay * bz - az * by; var ky = az * bx - ax * bz; var kz = ax * by - ay * bx
        val sn = sqrt(kx * kx + ky * ky + kz * kz)
        val c = (ax * bx + ay * by + az * bz).coerceIn(-1f, 1f)
        if (sn < 1e-6f) {
            out9[0] = 1f; out9[1] = 0f; out9[2] = 0f; out9[3] = 0f; out9[4] = 1f; out9[5] = 0f; out9[6] = 0f; out9[7] = 0f; out9[8] = 1f
            return
        }
        kx /= sn; ky /= sn; kz /= sn
        axisAngleMatrix(kx, ky, kz, c, sn, out9)
    }

    /** Row-major rotation by [angle] about unit (kx, ky, kz), applied after [m] (out = R * m). [out9] may not be [m]. */
    internal fun rollThen(kx: Float, ky: Float, kz: Float, angle: Float, m: FloatArray, out9: FloatArray) {
        if (abs(angle) < 1e-6f) {
            m.copyInto(out9)
            return
        }
        val r0 = out9
        val c = cos(angle); val sn = sin(angle)
        val v = 1f - c
        val a00 = c + kx * kx * v; val a01 = kx * ky * v - kz * sn; val a02 = kx * kz * v + ky * sn
        val a10 = ky * kx * v + kz * sn; val a11 = c + ky * ky * v; val a12 = ky * kz * v - kx * sn
        val a20 = kz * kx * v - ky * sn; val a21 = kz * ky * v + kx * sn; val a22 = c + kz * kz * v
        for (j in 0..2) {
            val m0 = m[j]; val m1 = m[3 + j]; val m2 = m[6 + j]
            r0[j] = a00 * m0 + a01 * m1 + a02 * m2
            r0[3 + j] = a10 * m0 + a11 * m1 + a12 * m2
            r0[6 + j] = a20 * m0 + a21 * m1 + a22 * m2
        }
    }

    private fun axisAngleMatrix(kx: Float, ky: Float, kz: Float, c: Float, sn: Float, out9: FloatArray) {
        val v = 1f - c
        out9[0] = c + kx * kx * v; out9[1] = kx * ky * v - kz * sn; out9[2] = kx * kz * v + ky * sn
        out9[3] = ky * kx * v + kz * sn; out9[4] = c + ky * ky * v; out9[5] = ky * kz * v - kx * sn
        out9[6] = kz * kx * v - ky * sn; out9[7] = kz * ky * v + kx * sn; out9[8] = c + kz * kz * v
    }

    /** |x| by which the arm's ownership of the body skin reaches its full SDF weight (from none at the 0.96 cut). */
    private const val ARM_WEIGHT_FADE_END_AX = 1.10f

    /** Elbow bends (radians) between which the upper arm's skin turns to face its inner crease into the bend. */
    private const val HINGE_ROLL_FROM_BEND = 0.87f
    private const val HINGE_ROLL_FULL_BEND = 1.57f

    /**
     * Zero-allocation scalar equivalent of [applyBlendedJointTransform] using precomputed
     * delta-rotation basis columns (`a0/b0` for +X, `a1/b1` for +Y). Preserves exact FP op order.
     */
    internal fun applyBlendedJointTransformPrecomputed(
        px: Float, py: Float, pz: Float,
        nx: Float, ny: Float, nz: Float,
        restPivotX: Float, restPivotY: Float, restPivotZ: Float,
        posePivotX: Float, posePivotY: Float, posePivotZ: Float,
        a0x: Float, a0y: Float, a0z: Float,
        b0x: Float, b0y: Float, b0z: Float,
        a1x: Float, a1y: Float, a1z: Float,
        b1x: Float, b1y: Float, b1z: Float,
        t: Float,
        out6: FloatArray
    ) {
        var axx = a0x + (b0x - a0x) * t
        var axy = a0y + (b0y - a0y) * t
        var axz = a0z + (b0z - a0z) * t
        val axLen = sqrt(axx * axx + axy * axy + axz * axz)
        if (axLen > 1e-6f) {
            val invAx = 1f / axLen
            axx *= invAx; axy *= invAx; axz *= invAx
        } else {
            axx = 0f; axy = 1f; axz = 0f
        }

        val ayRawX = a1x + (b1x - a1x) * t
        val ayRawY = a1y + (b1y - a1y) * t
        val ayRawZ = a1z + (b1z - a1z) * t
        val dot = ayRawX * axx + ayRawY * axy + ayRawZ * axz
        var ayx = ayRawX - axx * dot
        var ayy = ayRawY - axy * dot
        var ayz = ayRawZ - axz * dot
        val ayLen = sqrt(ayx * ayx + ayy * ayy + ayz * ayz)
        if (ayLen > 1e-6f) {
            val invAy = 1f / ayLen
            ayx *= invAy; ayy *= invAy; ayz *= invAy
        } else {
            ayx = 0f; ayy = 1f; ayz = 0f
        }

        var azx = axy * ayz - axz * ayy
        var azy = axz * ayx - axx * ayz
        var azz = axx * ayy - axy * ayx
        val azLen = sqrt(azx * azx + azy * azy + azz * azz)
        if (azLen > 1e-6f) {
            val invAz = 1f / azLen
            azx *= invAz; azy *= invAz; azz *= invAz
        } else {
            azx = 0f; azy = 1f; azz = 0f
        }

        val rx = px - restPivotX
        val ry = py - restPivotY
        val rz = pz - restPivotZ
        out6[0] = posePivotX + axx * rx + ayx * ry + azx * rz
        out6[1] = posePivotY + axy * rx + ayy * ry + azy * rz
        out6[2] = posePivotZ + axz * rx + ayz * ry + azz * rz
        out6[3] = axx * nx + ayx * ny + azx * nz
        out6[4] = axy * nx + ayy * ny + azy * nz
        out6[5] = axz * nx + ayz * ny + azz * nz
    }

    /**
     * Applies a strictly volume-preserving orthonormal rotation blend between two adjacent bones
     * meeting at `restPivot -> posePivot`. Eliminates classic LBS joint pinch & candy-wrapper collapse!
     */
    internal fun applyBlendedJointTransform(
        px: Float, py: Float, pz: Float,
        nx: Float, ny: Float, nz: Float,
        restPivot: Vec3,
        posePivot: Vec3,
        restA: OrthoFrame,
        poseA: OrthoFrame,
        restB: OrthoFrame,
        poseB: OrthoFrame,
        t: Float
    ): Pair<Vec3, Vec3> {
        val a0 = rotWorldAxis(restA, poseA, 1f, 0f, 0f)
        val b0 = rotWorldAxis(restB, poseB, 1f, 0f, 0f)
        val a1 = rotWorldAxis(restA, poseA, 0f, 1f, 0f)
        val b1 = rotWorldAxis(restB, poseB, 0f, 1f, 0f)
        val out = FloatArray(6)
        applyBlendedJointTransformPrecomputed(
            px, py, pz, nx, ny, nz,
            restPivot.x, restPivot.y, restPivot.z,
            posePivot.x, posePivot.y, posePivot.z,
            a0.x, a0.y, a0.z, b0.x, b0.y, b0.z,
            a1.x, a1.y, a1.z, b1.x, b1.y, b1.z,
            t, out
        )
        return Pair(Vec3(out[0], out[1], out[2]), Vec3(out[3], out[4], out[5]))
    }

    private fun cubicBezier(p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3, t: Float): Vec3 {
        val u = 1f - t
        val b0 = u * u * u
        val b1 = 3f * u * u * t
        val b2 = 3f * u * t * t
        val b3 = t * t * t
        return Vec3(
            p0.x * b0 + p1.x * b1 + p2.x * b2 + p3.x * b3,
            p0.y * b0 + p1.y * b1 + p2.y * b2 + p3.y * b3,
            p0.z * b0 + p1.z * b1 + p2.z * b2 + p3.z * b3
        )
    }

    private fun lerpVec(a: Vec3, b: Vec3, t: Float): Vec3 = Vec3(
        a.x + (b.x - a.x) * t,
        a.y + (b.y - a.y) * t,
        a.z + (b.z - a.z) * t
    )

    private fun closestSegmentParamAndDist(
        px: Float, py: Float, pz: Float,
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float
    ): Pair<Float, Float> {
        val bax = bx - ax; val bay = by - ay; val baz = bz - az
        val ba2 = (bax * bax + bay * bay + baz * baz).coerceAtLeast(1e-6f)
        val h = (((px - ax) * bax + (py - ay) * bay + (pz - az) * baz) / ba2).coerceIn(0f, 1f)
        val dx = px - (ax + bax * h)
        val dy = py - (ay + bay * h)
        val dz = pz - (az + baz * h)
        return Pair(h, sqrt(dx * dx + dy * dy + dz * dz))
    }

    private fun dist3(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float): Float {
        val dx = ax - bx; val dy = ay - by; val dz = az - bz
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * v64.0–v65.0 Resolves the live world-space center of Blossom's left (`side < 0`) or right (`side > 0`)
     * palm/hand for direct hand touch & drag interaction.
     */
    internal fun resolvePosedHandWorldPoint(
        side: Float,
        deform: VulvaDeformationState
    ): FloatArray {
        val sol = resolveLiveSideArmIkSolution(side, deform)
        val palmCenter = liveRest(sol.poseHand.origin + sol.poseHand.axisY * 0.48f, side, deform)
        return floatArrayOf(palmCenter.x, palmCenter.y, palmCenter.z)
    }

    /**
     * v65.0 Resolves the live world-space `(palmBase, fingerTip)` segment for Blossom's left (`side < 0`)
     * or right (`side > 0`) hand, accounting for independent arm poses as well as legacy `selfSpreadPose`.
     */
    internal fun resolvePosedHandSegment(
        side: Float,
        deform: VulvaDeformationState
    ): Pair<FloatArray, FloatArray> {
        val sol = resolveLiveSideArmIkSolution(side, deform)
        val palmBase = liveRest(sol.poseHand.origin + sol.poseHand.axisY * 0.08f, side, deform)
        val palmTip = liveRest(sol.poseHand.origin + sol.poseHand.axisY * 0.90f, side, deform)
        return Pair(
            floatArrayOf(palmBase.x, palmBase.y, palmBase.z),
            floatArrayOf(palmTip.x, palmTip.y, palmTip.z)
        )
    }

    /**
     * v65.0 Resolves the world-space palm center target of any predefined [BlossomArmPose] for
     * left (`side < 0`) or right (`side > 0`), used to smoothly snap manual hand drags into Blossom's
     * predefined anatomical arm positions.
     */
    internal fun resolveArmPoseTargetWorldPoint(
        side: Float,
        targetPose: BlossomArmPose,
        deform: VulvaDeformationState
    ): FloatArray {
        val s = if (side < 0f) -1f else 1f
        val ctx = buildArmPoseContext(s, deform)
        val sol = when (targetPose) {
            BlossomArmPose.REST -> solveSideArmIk(s, 0f, ctx.liveOuterSpread)
            BlossomArmPose.SPREAD_LABIA_2H -> solveSideArmIk(s, 1f, ctx.liveOuterSpread)
            else -> solveSideArmPose(s, targetPose, 1f, ctx)
        }
        val palmCenter = sol.poseHand.origin + sol.poseHand.axisY * 0.48f
        return floatArrayOf(palmCenter.x, palmCenter.y, palmCenter.z)
    }

    /** A point of a live arm solution before the renderer's bend: a dragged arm is solved in her upper body's frame. */
    private fun liveRest(p: Vec3, side: Float, deform: VulvaDeformationState): Vec3 =
        if (solvedAsDrawn(side, deform)) sitUpRest(p, SitUpBend.angle(deform), LyingBend.of(deform)) else p

    /** Whether [side]'s arm is taken as drawn, in her upper body's frame: dragged, or with her lower back bent; else as it lies flat. */
    private fun solvedAsDrawn(side: Float, deform: VulvaDeformationState) = deform.backArm(side) != null || LyingBend.of(deform) != null

    private fun resolveLiveSideArmIkSolution(side: Float, deform: VulvaDeformationState): SideArmIkSolution =
        if (solvedAsDrawn(side, deform)) liveBackArm(side, deform) else resolveNamedArmIkSolution(side, deform)

    /** Her ready-made arm pose as it is now, lying flat. */
    private fun resolveNamedArmIkSolution(
        side: Float,
        deform: VulvaDeformationState
    ): SideArmIkSolution {
        val s = if (side < 0f) -1f else 1f
        val useIndependent = deform.leftArmPose != BlossomArmPose.REST ||
            deform.rightArmPose != BlossomArmPose.REST ||
            deform.leftArmProgress > 0.0001f ||
            deform.rightArmProgress > 0.0001f
        val ctx = buildArmPoseContext(s, deform)
        if (!useIndependent) {
            return solveSideArmIk(s, deform.selfSpreadPose.coerceIn(0f, 1f), ctx.liveOuterSpread)
        }
        val pose = if (s < 0f) deform.leftArmPose else deform.rightArmPose
        val progress = (if (s < 0f) deform.leftArmProgress else deform.rightArmProgress).coerceIn(0f, 1f)
        val fromPose = if (s < 0f) deform.leftArmFromPose else deform.rightArmFromPose
        val transition = (if (s < 0f) deform.leftArmTransition else deform.rightArmTransition).coerceIn(0f, 1f)
        return when {
            fromPose != BlossomArmPose.REST && fromPose != pose && transition < 0.999f ->
                solveBlendedSideArmTransition(s, fromPose, pose, transition, ctx)
            pose == BlossomArmPose.REST || pose == BlossomArmPose.SPREAD_LABIA_2H ->
                solveSideArmIk(s, progress, ctx.liveOuterSpread)
            else ->
                solveSideArmPose(s, pose, progress, ctx)
        }
    }

    private fun buildArmPoseContext(
        s: Float,
        deform: VulvaDeformationState
    ): ArmPoseContext = ArmPoseContext(
        liveOuterSpread = if (s < 0f) deform.leftOuter else deform.rightOuter,
        breastSize = deform.breastSize,
        breastBoost = deform.betaBreastSizeBoost,
        breastAsymmetry = deform.astra.asymmetry,
        breastShiftX = if (s < 0f) deform.leftBreastX else deform.rightBreastX,
        breastShiftY = if (s < 0f) deform.leftBreastY else deform.rightBreastY,
        headTurn = deform.headTurn,
        headPitch = deform.headPitch,
        headRollOffset = deform.headRollOffset,
        clitoralRubAngleRad = deform.clitoralRubAngleRad,
        clitoralRubRadiusScale = deform.clitoralRubRadiusScale,
        toyGrip = if (BlossomCanalToyBuilder.isToy(deform.canalToy) && !deform.showSpeculum) {
            BlossomCanalToyBuilder.publishedHandGrip?.let { Vec3(it[0], it[1], it[2]) }
        } else null
    )

    /** HOLD_TOY: the wrist out to the side of and above the grip, and the palm's offset beside the shaft. */
    private const val TOY_WRIST_SIDE = 0.20f
    private const val TOY_WRIST_UP = 0.44f
    private const val TOY_PALM_SIDE = 0.15f
}
// AI Studio sync refresh 2026-12-22
