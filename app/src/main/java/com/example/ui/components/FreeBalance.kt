package com.example.ui.components

import com.example.ui.components.BlossomArmIkRig.Vec3
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Where a free pose's ground is when her balance places it (kneeling and standing, [FreePosition.balanced]): solved on
 * her skeleton alone, before any mesh. From up (0, 1, 0), 30 rounds of:
 *  1. her legs, back and arms posed (the arms always hanging, [HANGING], so moving one never tips her), and her centre
 *     of mass ([centreOfMass]) as drawn;
 *  2. each leg's share of carrying her, w = 1 - smoothstep((h - hLow - 0.1) / 0.4), h the height along up of its knee
 *     joint (kneeling) or ankle joint (standing) and hLow the lower of the two;
 *  3. each leg's rest point, kneeling knee + 0.25 (ankle - knee), standing ankle + 0.5 footY; their mean by w, the base;
 *  4. up = the base toward the centre of mass;
 *  5. kneeling only, both knees (from 100, kept 0..150): d the mean by w of (ankle - knee) . up, the knee bent less by
 *     0.8 degrees((d + 0.10) / shin length);
 *  6. for each leg with w >= 0.5, its foot turned by p (+ toward the sole) so its sole lies flat (standing,
 *     p += atan2(footY . up, footZ . up)) or the top of the foot lies down and 8 degrees more (kneeling,
 *     p += atan2(-footY . up, -footZ . up) - 8), kept within -70..+69.
 * A leg with w under 0.5 keeps the leg rig's knee, ankle and toe rules ([BlossomLegIkRig]); carrying legs use none.
 * The ground's height then comes from the lowest skin of the carrying legs ([FreeSupport.lowest]).
 */
object FreeBalance {
    /** The solved ground's up (as drawn), the knee (NaN: the slider) and each foot's turn (degrees), each leg's share. */
    class Solution(
        val upX: Float, val upY: Float, val upZ: Float,
        val kneeDeg: Float,
        val footL: Float, val footR: Float,
        val shareL: Float, val shareR: Float,
    ) {
        fun foot(side: Float) = if (side < 0f) footL else footR
        fun share(side: Float) = if (side < 0f) shareL else shareR

        override fun equals(other: Any?): Boolean = other is Solution && upX.compareTo(other.upX) == 0 &&
            upY.compareTo(other.upY) == 0 && upZ.compareTo(other.upZ) == 0 && kneeDeg.compareTo(other.kneeDeg) == 0 &&
            footL.compareTo(other.footL) == 0 && footR.compareTo(other.footR) == 0 &&
            shareL.compareTo(other.shareL) == 0 && shareR.compareTo(other.shareR) == 0

        override fun hashCode(): Int {
            var h = (upX.hashCode() * 31 + upY.hashCode()) * 31 + upZ.hashCode()
            h = (h * 31 + kneeDeg.hashCode()) * 31 + footL.hashCode()
            return ((h * 31 + footR.hashCode()) * 31 + shareL.hashCode()) * 31 + shareR.hashCode()
        }

        override fun toString() = "Balance(up=($upX, $upY, $upZ), knee=$kneeDeg, foot=$footL/$footR, share=$shareL/$shareR)"
    }

    /** The arms used to choose the ground: hanging by her sides. */
    val HANGING = FreeArm(0f, 20f, 10f, 0f)

    const val ROUNDS = 30
    const val KNEE_START = 100f
    const val FOOT_MIN = -70f
    const val FOOT_MAX = 69f

    /** Weights of her centre of mass (5.6's): head, the trunk's three parts, and per leg and per arm. */
    private val TRUNK = arrayOf(floatArrayOf(6.7f, 0f, 6.55f, -0.75f), floatArrayOf(16f, 0f, 3.88f, -1.02f),
        floatArrayOf(14.7f, 0f, 2.28f, -0.75f), floatArrayOf(12.5f, 0f, 0.06f, -0.30f))
    private const val THIGH = 14.8f
    private const val SHIN = 4.8f
    private const val FOOT = 1.3f
    private const val UPPER_ARM = 2.55f
    private const val FOREARM = 1.4f
    private const val HAND = 0.6f

    /** One leg as drawn: hip, knee, ankle, and its foot's toe direction (y) and turn axis (z). */
    internal class Leg(val hip: Vec3, val knee: Vec3, val ankle: Vec3, val footY: Vec3, val footZ: Vec3)

    private fun smooth(v: Float): Float { val t = v.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
    private fun rad(d: Float) = d * (PI.toFloat() / 180f)
    private fun deg(r: Float) = r * (180f / PI.toFloat())

    /** [pose]'s legs as drawn with knees [kneeDeg] (NaN: each its own) and feet turned by [footDeg] (degrees, per side -1, +1). */
    internal fun legs(pose: FreeLegPose, kneeDeg: Float, footDeg: (Float) -> Float, fullFront: Boolean = false): Array<Leg> {
        // As the leg rig on all fours (where a free pose always is): the upper thigh pivot unless the full front thigh.
        val upperPivot = !fullFront
        val back = FreeBack.of(pose)
        val q = FloatArray(3)
        fun drawn(v: Vec3): Vec3 { if (back == null) return v; back.draw(v.x, v.y, v.z, FreeBack.MODE_PELVIS, 0f, 0f, q); return Vec3(q[0], q[1], q[2]) }
        fun drawnDir(at: Vec3, d: Vec3): Vec3 = (drawn(at + d) - drawn(at)).normalized()
        return Array(2) { i ->
            val side = if (i == 0) -1f else 1f
            val restHip = when {
                fullFront -> Vec3(side * BlossomLegIkRig.HIP_FULL_AX, BlossomLegIkRig.HIP_FULL_Y, BlossomLegIkRig.HIP_FULL_Z)
                upperPivot -> Vec3(side * BlossomLegIkRig.HIP_UPPER_AX, BlossomLegIkRig.HIP_UPPER_Y, BlossomLegIkRig.HIP_UPPER_Z)
                else -> Vec3(side * BlossomLegIkRig.HIP_AX, BlossomLegIkRig.HIP_Y, BlossomLegIkRig.HIP_Z)
            }
            val femur = when {
                fullFront -> BlossomLegIkRig.FEMUR_LENGTH_FULL
                upperPivot -> BlossomLegIkRig.FEMUR_LENGTH_UPPER
                else -> BlossomLegIkRig.FEMUR_LENGTH
            }
            val hipDeg = pose.hipDeg(side)
            val hip = pose.hip(side, restHip)
            val knee = pose.knee(side, hip, femur, hipDeg)
            val ankle = pose.ankle(side, knee, BlossomLegIkRig.SHIN_LENGTH, hipDeg, if (kneeDeg.isNaN()) pose.kneeOf(side) else kneeDeg)
            val basis = BlossomLegIkRig.freeFootBasis(side, upperPivot, fullFront, hip, knee, ankle)
            val p = rad(footDeg(side))
            val fy = basis[0] * cos(p) - basis[1] * sin(p)
            val fz = basis[1] * cos(p) + basis[0] * sin(p)
            Leg(drawn(hip), drawn(knee), drawn(ankle), drawnDir(ankle, fy), drawnDir(ankle, fz))
        }
    }

    /** The legs as the leg rig posed them ([solution]), as drawn for [pose]. */
    internal fun legs(pose: FreeLegPose, solution: BlossomLegIkRig.LegPairIkSolution): Array<Leg> {
        val back = FreeBack.of(pose)
        val q = FloatArray(3)
        fun drawn(v: Vec3): Vec3 { if (back == null) return v; back.draw(v.x, v.y, v.z, FreeBack.MODE_PELVIS, 0f, 0f, q); return Vec3(q[0], q[1], q[2]) }
        return arrayOf(solution.left, solution.right).map { l ->
            val a = drawn(l.ankle)
            Leg(drawn(l.hip), drawn(l.knee), a, (drawn(l.ankle + l.poseFoot.axisY) - a).normalized(), (drawn(l.ankle + l.poseFoot.axisZ) - a).normalized())
        }.toTypedArray()
    }

    /** One hanging arm ([HANGING]) as drawn: shoulder, elbow, wrist and the forearm's direction. */
    private fun arm(side: Float, back: FreeBack?): Array<Vec3> {
        val a = HANGING
        val f = rad(a.raiseDeg); val e = rad(a.elbowDeg)
        val o = rad(max(a.outDeg, 17f * (1f - smooth((a.raiseDeg - 35f) / 30f))))
        val u = Vec3(side * sin(o), -cos(o) * cos(f), cos(o) * sin(f))
        val fwd = Vec3(0f, sin(f), cos(f))
        val shoulder = Vec3(side * BlossomArmIkRig.SHOULDER_AX, BlossomArmIkRig.SHOULDER_Y, BlossomArmIkRig.SHOULDER_Z)
        val elbow = shoulder + u * BlossomArmIkRig.UPPER_ARM_LEN
        val d = (u * cos(e) + fwd * sin(e)).normalized()
        val wrist = elbow + d * BlossomArmIkRig.FOREARM_LEN
        if (back == null) return arrayOf(shoulder, elbow, wrist, d)
        val q = FloatArray(3)
        fun tip(v: Vec3): Vec3 { back.tip(v.x, v.y, v.z, q); return Vec3(q[0], q[1], q[2]) }
        val s = tip(shoulder); val el = tip(elbow); val w = tip(wrist)
        return arrayOf(s, el, w, (w - el).normalized())
    }

    /** A point of her trunk resting at ([x], [y], [z]) as drawn: through the free pose's mix and her back. */
    internal fun trunkPoint(pose: FreeLegPose, back: FreeBack?, x: Float, y: Float, z: Float): Vec3 {
        val p = PelvisJoint.freePose(x, y, z, x, y, z, pose.blend)
        if (back == null) return Vec3(p[0], p[1], p[2])
        val q = FloatArray(3)
        back.draw(p[0], p[1], p[2], FreeBack.MODE_BODY, x, y, q)
        return Vec3(q[0], q[1], q[2])
    }

    /** Her centre of mass as drawn, her arms hanging ([HANGING]), with these [legs]. */
    internal fun centreOfMass(pose: FreeLegPose, legs: Array<Leg>): Vec3 {
        val back = FreeBack.of(pose)
        var sx = 0f; var sy = 0f; var sz = 0f; var m = 0f
        fun add(w: Float, p: Vec3) { sx += w * p.x; sy += w * p.y; sz += w * p.z; m += w }
        for (t in TRUNK) add(t[0], trunkPoint(pose, back, t[1], t[2], t[3]))
        for (leg in legs) {
            add(THIGH, leg.hip + (leg.knee - leg.hip) * 0.36f)
            add(SHIN, leg.knee + (leg.ankle - leg.knee) * 0.44f)
            add(FOOT, leg.ankle + leg.footY * 0.5f)
        }
        for (side in floatArrayOf(-1f, 1f)) {
            val a = arm(side, back)
            add(UPPER_ARM, a[0] + (a[1] - a[0]) * 0.575f)
            add(FOREARM, a[1] + (a[2] - a[1]) * 0.456f)
            add(HAND, a[2] + a[3] * 0.6f)
        }
        return Vec3(sx / m, sy / m, sz / m)
    }

    /** The balance for [pose] if its position is placed by it ([FreePosition.balanced]), else null. */
    internal fun solve(pose: FreeLegPose, fullFront: Boolean = false): Solution? {
        val position = pose.position
        if (!position.balanced) return null
        val kneeling = position.support == FreePosition.Support.KNEES_SHINS_FEET
        var up = Vec3(0f, 1f, 0f)
        var knee = if (kneeling) KNEE_START else Float.NaN
        val foot = floatArrayOf(0f, 0f)
        val w = floatArrayOf(1f, 1f)
        repeat(ROUNDS) {
            val legs = legs(pose, knee, { side -> foot[if (side < 0f) 0 else 1] }, fullFront)
            val com = centreOfMass(pose, legs)
            val h = FloatArray(2) { (if (kneeling) legs[it].knee else legs[it].ankle).dot(up) }
            val hLow = minOf(h[0], h[1])
            var bx = 0f; var by = 0f; var bz = 0f; var ws = 0f
            for (i in 0..1) {
                w[i] = 1f - smooth((h[i] - hLow - 0.1f) / 0.4f)
                val l = legs[i]
                val rest = if (kneeling) l.knee + (l.ankle - l.knee) * 0.25f else l.ankle + l.footY * 0.5f
                bx += w[i] * rest.x; by += w[i] * rest.y; bz += w[i] * rest.z; ws += w[i]
            }
            up = (com - Vec3(bx / ws, by / ws, bz / ws)).normalized()
            if (kneeling) {
                var d = 0f
                for (i in 0..1) d += w[i] * (legs[i].ankle - legs[i].knee).dot(up)
                d /= ws
                knee = (knee - 0.8f * deg((d + 0.10f) / BlossomLegIkRig.SHIN_LENGTH)).coerceIn(0f, FreeLegPose.KNEE_LIMIT)
            }
            for (i in 0..1) {
                if (w[i] < 0.5f) continue
                val a = legs[i].footY.dot(up); val b = legs[i].footZ.dot(up)
                var p = foot[i] + if (kneeling) deg(atan2(-a, -b)) - 8f else deg(atan2(a, b))
                while (p > 180f) p -= 360f
                while (p < -180f) p += 360f
                foot[i] = p.coerceIn(FOOT_MIN, FOOT_MAX)
            }
        }
        return Solution(up.x, up.y, up.z, knee,
            if (w[0] >= 0.5f) foot[0] else Float.NaN, if (w[1] >= 0.5f) foot[1] else Float.NaN, w[0], w[1])
    }

    /** Length helper for callers outside the rig's Vec3. */
    fun len(x: Float, y: Float, z: Float) = sqrt(x * x + y * y + z * z)
}
