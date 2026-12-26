package com.example.ui.components

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Free pose ([FreeLegPose]) lower back: her spine bends between her waist and chest by arch/round, lean and twist, her
 * pelvis below the bend turning as one piece ([pelvis0]), and then her whole body tips about her shoulders ([tip]) by
 * [settle] so a kneeling knee keeps its height (a raised one goes with the pelvis). Each hip's angle inside her body
 * gains the pelvis's [pitch] by its leg's share of the all-fours shape ([FreeLegPose.hipDeg]). Her leg rig works in her
 * unturned frame, where the table is tilted ([clear], [tableZ]); her support arms reach a wrist placed back through
 * the tip ([untip]). Drawn: her chest, head and arms tip only, the rest bends by where it rests, then tips ([draw]);
 * the vertex shader mirrors this. Built only when a slider is off 0 ([of]), so with all three at 0 nothing changes.
 */
internal class FreeBack private constructor(pose: FreeLegPose) {
    /** The sliders after the limits (degrees): together they bend no further than 1.25 of each one's own range. */
    val arch: Float
    val lean: Float
    val twist: Float

    /** The bend's axis (unit) and full angle (radians): arch about x, twist about y (the spine), lean about z. */
    val nx: Float
    val ny: Float
    val nz: Float
    val angle: Float

    /** How far her whole body tips about her shoulders (radians, about x). */
    val settle: Float
    private val cs: Float
    private val ss: Float

    /** How far her pelvis pitches in all (degrees): the turned (0, 1, 0) direction's angle in the y-z plane. */
    val pitch: Float

    // The pelvis below the bend, tipped: pelvis(p) = m * p + t.
    private val m = FloatArray(9)
    private val t = FloatArray(3)

    // The table in her unturned frame: f(p) = tc + ta . p is how far the table is below p along z, as drawn.
    private val ta = FloatArray(3)
    private val tc: Float

    /** What she rests on ([FreeLegPose.ground]); off all fours its plane in her unturned frame is gc + g . p. */
    val ground: Ground = pose.ground
    private val g = FloatArray(3)
    private val gc: Float

    init {
        val legL = pose.legBlend(pose.sliderHipDeg(-1f))
        val legR = pose.legBlend(pose.sliderHipDeg(1f))
        // Limits: twist eases off over a raised leg's side; then all three scale down together past 1.25.
        val tw0 = pose.twistDeg * (1f - 0.6f * (if (pose.twistDeg < 0f) legL else legR))
        val mag = sqrt(sq(pose.archDeg / (if (pose.archDeg < 0f) 30f else 20f)) + sq(pose.leanDeg / 20f) + sq(tw0 / 20f))
        val k = if (mag > 0f) min(1f, 1.25f / mag) else 1f
        arch = pose.archDeg * k
        lean = pose.leanDeg * k
        twist = tw0 * k
        val wx = rad(arch)
        val wy = rad(twist)
        val wz = rad(lean)
        angle = sqrt(wx * wx + wy * wy + wz * wz)
        nx = if (angle > 0f) wx / angle else 1f
        ny = if (angle > 0f) wy / angle else 0f
        nz = if (angle > 0f) wz / angle else 0f

        // The pelvis below the bend (t = 0, rigid): p -> o0 + R(angle) (p - (0, Y0, PZ)).
        val o0 = FloatArray(3)
        spineOrigin(0f, o0)
        val r = FloatArray(9)
        rotationMatrix(angle, r)
        val r0 = floatArrayOf(o0[0] - (r[1] * Y0 + r[2] * PZ), o0[1] - (r[4] * Y0 + r[5] * PZ), o0[2] - (r[7] * Y0 + r[8] * PZ))

        // Settle: the whole body tips about her shoulders so a kneeling knee keeps its height.
        val w0 = 1f - maxOf(legL, legR)
        val hRest = height(H[0], H[1], H[2])
        val kneeRest = FloatArray(2)
        val kneeSideW = floatArrayOf(legL, legR)
        for (j in 0..1) {
            val side = if (j == 0) -1f else 1f
            val kp = kneeAt(pose, side, pose.sliderHipDeg(side))
            kneeRest[j] = maxOf(height(kp.x, kp.y, kp.z), FreeLegPose.KNEE_CLEAR)
        }
        val q = FloatArray(3)
        fun pelvisAt(sa: Float, x: Float, y: Float, z: Float, out: FloatArray) {
            val px = r[0] * x + r[1] * y + r[2] * z + r0[0]
            val py = r[3] * x + r[4] * y + r[5] * z + r0[1]
            val pz = r[6] * x + r[7] * y + r[8] * z + r0[2]
            val c = cos(sa)
            val s = sin(sa)
            val dy = py - SH_Y
            val dz = pz - SH_Z
            out[0] = px
            out[1] = SH_Y + c * dy - s * dz
            out[2] = SH_Z + s * dy + c * dz
        }
        fun pitchAt(sa: Float): Float {
            val c = cos(sa)
            val s = sin(sa)
            val dy = c * r[4] - s * r[7]
            val dz = s * r[4] + c * r[7]
            return deg(atan2(dz, dy))
        }
        fun err(sa: Float): Float {
            var e = 0f
            if (w0 > 0f) {
                pelvisAt(sa, H[0], H[1], H[2], q)
                e += w0 * (height(q[0], q[1], q[2]) - hRest)
            }
            val p = pitchAt(sa)
            for (j in 0..1) {
                val w = kneeSideW[j]
                if (w <= 0f) continue
                val side = if (j == 0) -1f else 1f
                val kp = kneeAt(pose, side, pose.sliderHipDeg(side) + w * p)
                pelvisAt(sa, kp.x, kp.y, kp.z, q)
                e += w * (height(q[0], q[1], q[2]) - kneeRest[j])
            }
            return e
        }
        // The settle is for all fours; off it her whole body does not tip (the ground's height places her instead).
        if (ground.isAllFours) {
            var lo = -SETTLE_MAX
            var hi = SETTLE_MAX
            val loPositive = err(lo) > 0f
            repeat(SETTLE_STEPS) {
                val mid = 0.5f * (lo + hi)
                if ((err(mid) > 0f) == loPositive) lo = mid else hi = mid
            }
            settle = 0.5f * (lo + hi)
        } else settle = 0f
        cs = cos(settle)
        ss = sin(settle)
        pitch = pitchAt(settle)

        // pelvis(p) = tip(R p + r0): m = Rx(settle) R, t = tip(r0).
        for (c in 0..2) {
            m[c] = r[c]
            m[3 + c] = cs * r[3 + c] - ss * r[6 + c]
            m[6 + c] = ss * r[3 + c] + cs * r[6 + c]
        }
        t[0] = r0[0]
        t[1] = SH_Y + cs * (r0[1] - SH_Y) - ss * (r0[2] - SH_Z)
        t[2] = SH_Z + ss * (r0[1] - SH_Y) + cs * (r0[2] - SH_Z)
        // The table (z = Z0 + SLOPE (y - 0.72) as drawn) back in her unturned frame.
        val slope = BlossomBodyBuilder.ALL_FOURS_TABLE_SLOPE
        val cw = BlossomBodyBuilder.ALL_FOURS_TABLE_Z0 - 0.72f * slope
        for (c in 0..2) ta[c] = slope * m[3 + c] - m[6 + c]
        tc = cw + slope * t[1] - t[2]
        // Any ground back in her unturned frame: up turned back (m transposed), and its height through the offset.
        for (c in 0..2) g[c] = m[c] * ground.upX + m[3 + c] * ground.upY + m[6 + c] * ground.upZ
        gc = ground.upX * t[0] + ground.upY * t[1] + ground.upZ * t[2] + ground.height
    }

    /** That hip's angle inside her body (degrees): the slider plus the pelvis's [pitch] by its leg's share. */
    fun innerHipDeg(pose: FreeLegPose, side: Float): Float {
        val slider = pose.sliderHipDeg(side)
        return slider + pitch * pose.legBlend(slider)
    }

    /** The ground's up as her pelvis sees it (her unturned frame), into [out]. */
    fun groundUpInPelvis(out: FloatArray) {
        val l = sqrt(g[0] * g[0] + g[1] * g[1] + g[2] * g[2]).coerceAtLeast(1e-6f)
        out[0] = g[0] / l; out[1] = g[1] / l; out[2] = g[2] / l
    }

    /** Height above the table (the ground), along its up direction, of a point in her unturned frame (ht(pelvis(p))). */
    fun clear(x: Float, y: Float, z: Float): Float =
        if (ground.isAllFours) (tc + ta[0] * x + ta[1] * y + ta[2] * z) * -BlossomBodyBuilder.ALL_FOURS_UP_Z
        else gc + g[0] * x + g[1] * y + g[2] * z

    /** How far the table is below a point in her unturned frame, along z as drawn (the rig's toe measure); off all fours, [clear]. */
    fun below(x: Float, y: Float, z: Float): Float =
        if (ground.isAllFours) tc + ta[0] * x + ta[1] * y + ta[2] * z else clear(x, y, z)

    /** A point of her unturned frame pushed along the ground's up (as it is in that frame) to [need] above it, into [out]. */
    fun lift(x: Float, y: Float, z: Float, need: Float, out: FloatArray) {
        val c = clear(x, y, z)
        val d = if (c < need) need - c else 0f
        out[0] = x + g[0] * d; out[1] = y + g[1] * d; out[2] = z + g[2] * d
    }

    /** The z where the table meets (x, y) in her unturned frame. */
    fun tableZ(x: Float, y: Float): Float = -(tc + ta[0] * x + ta[1] * y) / ta[2]

    /** Her pelvis and legs as drawn: [pelvis0], then [tip]. */
    fun pelvis(x: Float, y: Float, z: Float, out: FloatArray) {
        val px = m[0] * x + m[1] * y + m[2] * z + t[0]
        val py = m[3] * x + m[4] * y + m[5] * z + t[1]
        val pz = m[6] * x + m[7] * y + m[8] * z + t[2]
        out[0] = px; out[1] = py; out[2] = pz
    }

    /** A direction carried with her pelvis ([pelvis] without the offset). */
    fun pelvisDirection(x: Float, y: Float, z: Float, out: FloatArray) {
        val px = m[0] * x + m[1] * y + m[2] * z
        val py = m[3] * x + m[4] * y + m[5] * z
        val pz = m[6] * x + m[7] * y + m[8] * z
        out[0] = px; out[1] = py; out[2] = pz
    }

    /** The whole body's tip about her shoulders. */
    fun tip(x: Float, y: Float, z: Float, out: FloatArray) {
        val dy = y - SH_Y
        val dz = z - SH_Z
        out[0] = x
        out[1] = SH_Y + cs * dy - ss * dz
        out[2] = SH_Z + ss * dy + cs * dz
    }

    /** [tip] undone. */
    fun untip(x: Float, y: Float, z: Float, out: FloatArray) {
        val dy = y - SH_Y
        val dz = z - SH_Z
        out[0] = x
        out[1] = SH_Y + cs * dy + ss * dz
        out[2] = SH_Z - ss * dy + cs * dz
    }

    /** A direction turned back by the tip (Rx(-settle)). */
    fun untipDirection(x: Float, y: Float, z: Float, out: FloatArray) {
        out[0] = x
        out[1] = cs * y + ss * z
        out[2] = -ss * y + cs * z
    }

    /** Her spine bent at a point drawn at (x, y, z), resting at height [by] (not yet tipped). */
    fun bend(x: Float, y: Float, z: Float, by: Float, out: FloatArray) {
        val u = ((min(y, by) - Y0) / LEN).coerceIn(0f, 1f)
        spineOrigin(u, out)
        val ox = out[0]
        val oy = out[1]
        val oz = out[2]
        rotate(x, y - Y0 - u * LEN, z - PZ, angle * phase(u), out)
        out[0] += ox; out[1] += oy; out[2] += oz
    }

    /** [bend]'s normal at a point drawn at (x, y, z) resting at height [by], of the normal (inX, inY, inZ), tipped. */
    fun bendNormal(x: Float, y: Float, z: Float, by: Float, inX: Float, inY: Float, inZ: Float, out: FloatArray) {
        val u = ((min(y, by) - Y0) / LEN).coerceIn(0f, 1f)
        val vx = x
        val vy = y - Y0 - u * LEN
        val vz = z - PZ
        val th = if (u > 0f && u < 1f) -angle * 6f * u * (1f - u) / LEN else 0f
        val ax = th * (ny * vz - nz * vy)
        val ay = th * (nz * vx - nx * vz)
        val az = th * (nx * vy - ny * vx)
        rotate(inX * (1f + ay), inY - inX * ax - inZ * az, inZ * (1f + ay), angle * phase(u), out)
        val ry = out[1]
        val rz = out[2]
        out[1] = cs * ry - ss * rz
        out[2] = ss * ry + cs * rz
        val l = sqrt(out[0] * out[0] + out[1] * out[1] + out[2] * out[2]).coerceAtLeast(1e-12f)
        out[0] /= l; out[1] /= l; out[2] /= l
    }

    /**
     * Where a point of her drawn at (x, y, z) after the free pose's mix ends up, by [mode]: [MODE_BODY] her body or the
     * vulva patch, resting at ([restX], [restY]) (her chest and arms tip only); [MODE_PELVIS] with her pelvis;
     * [MODE_DRAWN] another of her meshes, taking its place along her spine by where it is drawn; [MODE_TIP] her hands
     * and nails, which always tip only (a hand by her side is drawn low but is no part of her back).
     */
    fun draw(x: Float, y: Float, z: Float, mode: Int, restX: Float, restY: Float, out: FloatArray) {
        if (mode == MODE_PELVIS) pelvis(x, y, z, out)
        else if (tipsOnly(y, mode, restX, restY)) tip(x, y, z, out)
        else {
            bend(x, y, z, if (mode == MODE_BODY) restY else y, out)
            tip(out[0], out[1], out[2], out)
        }
    }

    /** [draw]'s normal for the normal (inX, inY, inZ) at that point. */
    fun drawNormal(x: Float, y: Float, z: Float, mode: Int, restX: Float, restY: Float,
                   inX: Float, inY: Float, inZ: Float, out: FloatArray) {
        if (mode == MODE_PELVIS) bendNormal(x, -9f, z, -9f, inX, inY, inZ, out)
        else if (tipsOnly(y, mode, restX, restY)) {
            out[0] = inX
            out[1] = cs * inY - ss * inZ
            out[2] = ss * inY + cs * inZ
            val l = sqrt(out[0] * out[0] + out[1] * out[1] + out[2] * out[2]).coerceAtLeast(1e-12f)
            out[0] /= l; out[1] /= l; out[2] /= l
        } else bendNormal(x, y, z, if (mode == MODE_BODY) restY else y, inX, inY, inZ, out)
    }

    /**
     * Her toenails share the nails mesh with her fingernails, which the shader only tips ([MODE_TIP]): on the uploaded
     * mesh they are placed back through the tip ([untip] of [pelvis]), so drawn they turn with her pelvis.
     */
    fun placeToenails(mesh: DynamicGlMesh, start: Int) {
        val b = mesh.vertexBuffer
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val q = FloatArray(3)
        for (i in start until mesh.vertexCount) {
            val o = i * st
            pelvis(b[o], b[o + 1], b[o + 2], q)
            untip(q[0], q[1], q[2], q)
            b.put(o, q[0]); b.put(o + 1, q[1]); b.put(o + 2, q[2])
            pelvisDirection(b[o + 3], b[o + 4], b[o + 5], q)
            untipDirection(q[0], q[1], q[2], q)
            b.put(o + 3, q[0]); b.put(o + 4, q[1]); b.put(o + 5, q[2])
        }
    }

    private fun tipsOnly(y: Float, mode: Int, restX: Float, restY: Float) =
        mode == MODE_TIP || y > CHEST_Y || (mode == MODE_BODY && PelvisJoint.isArm(restX, restY))

    /** The spine's point at parameter [u] (0 at her waist, 1 at her chest), integrated down from her chest. */
    private fun spineOrigin(u: Float, out: FloatArray) {
        val hf = (1f - u) / 2f
        var c = 0f
        var s = 0f
        for (i in 0 until 6) {
            val a = angle * phase(u + hf * (PelvisJoint.gaussX[i] + 1f))
            c += LEN * hf * PelvisJoint.gaussW[i] * cos(a)
            s += LEN * hf * PelvisJoint.gaussW[i] * sin(a)
        }
        val q = (LEN * (1f - u) - c) * ny
        out[0] = s * nz - q * nx
        out[1] = Y0 + LEN - c - q * ny
        out[2] = PZ - s * nx - q * nz
    }

    /** (x, y, z) turned about the axis by [a] (right-handed), written to [out]. */
    private fun rotate(x: Float, y: Float, z: Float, a: Float, out: FloatArray) {
        val c = cos(a)
        val s = sin(a)
        val d = (nx * x + ny * y + nz * z) * (1f - c)
        out[0] = x * c + (ny * z - nz * y) * s + nx * d
        out[1] = y * c + (nz * x - nx * z) * s + ny * d
        out[2] = z * c + (nx * y - ny * x) * s + nz * d
    }

    private fun rotationMatrix(a: Float, out: FloatArray) {
        val col = FloatArray(3)
        for (c in 0..2) {
            rotate(if (c == 0) 1f else 0f, if (c == 1) 1f else 0f, if (c == 2) 1f else 0f, a, col)
            out[c] = col[0]; out[3 + c] = col[1]; out[6 + c] = col[2]
        }
    }

    companion object {
        /** The bending part of her spine: from rest height [Y0], [LEN] long, about height [PZ]. */
        const val Y0 = 1.08f
        const val LEN = 1.92f
        const val PZ = -0.65f
        /** Drawn above [CHEST_Y] a point tips only; so does her arm, by where it rests ([PelvisJoint.isArm]). */
        const val CHEST_Y = 3.0f
        /** How a mesh takes the back ([draw]); the shader's uBackTip.w. */
        const val MODE_BODY = 1
        const val MODE_PELVIS = 2
        const val MODE_DRAWN = 3
        const val MODE_TIP = 4
        /** The point her whole body tips about: her shoulders. */
        val SH_Y: Float = BlossomArmIkRig.SHOULDER_Y - 0.04f
        val SH_Z: Float = BlossomArmIkRig.SHOULDER_Z + 0.08f
        /** A point of her pelvis that keeps its height when no knee is kneeling. */
        private val H = floatArrayOf(0f, 0.66f, -0.46f)
        const val SETTLE_MAX = 0.6f
        const val SETTLE_STEPS = 26

        /** The back for [pose], or null with all three sliders at 0. */
        fun of(pose: FreeLegPose): FreeBack? =
            if (pose.archDeg == 0f && pose.leanDeg == 0f && pose.twistDeg == 0f) null else FreeBack(pose)

        /** Whether [a] and [b] draw her body exactly alike ([draw] in [MODE_BODY]: her spine's bend and the tip). */
        fun sameBend(a: FreeBack?, b: FreeBack?): Boolean = a === b || (a != null && b != null && a.angle == b.angle &&
            a.nx == b.nx && a.ny == b.ny && a.nz == b.nz && a.cs == b.cs && a.ss == b.ss)

        private fun sq(v: Float) = v * v
        private fun rad(d: Float) = d * (Math.PI.toFloat() / 180f)
        private fun deg(r: Float) = r * (180f / Math.PI.toFloat())
        private fun phase(u: Float) = 1f - u * u * (3f - 2f * u)

        /** Height above the table along its up direction, as drawn. */
        private fun height(x: Float, y: Float, z: Float) =
            (BlossomBodyBuilder.allFoursTableSurfaceZ(y) - z) * -BlossomBodyBuilder.ALL_FOURS_UP_Z

        /** The knee for a hip bend of [deg] on its slider's side, the hip lifted by that bend ([FreeLegPose.hipAt]). */
        private fun kneeAt(pose: FreeLegPose, side: Float, deg: Float): BlossomArmIkRig.Vec3 {
            val restHip = BlossomArmIkRig.Vec3(side * BlossomLegIkRig.HIP_FULL_AX, BlossomLegIkRig.HIP_FULL_Y, BlossomLegIkRig.HIP_FULL_Z)
            return pose.knee(side, pose.hipAt(side, restHip, deg), BlossomLegIkRig.FEMUR_LENGTH_FULL, deg)
        }
    }
}
