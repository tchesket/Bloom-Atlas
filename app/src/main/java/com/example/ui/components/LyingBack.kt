package com.example.ui.components

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Her lower back's sliders on her back (degrees), as on [FreeLegPose]: arch (+) or round (-), lean and twist. */
data class LyingBack(val archDeg: Float = 0f, val leanDeg: Float = 0f, val twistDeg: Float = 0f) {
    val straight: Boolean get() = archDeg == 0f && leanDeg == 0f && twistDeg == 0f
}

/**
 * Her lower back bent as she lies on her back (Alpha Lab "Free movement"). Unlike off her back ([FreeBack]), where her
 * pelvis turns under her chest, here her pelvis, legs and all below her waist ([Y0]) stay exactly where they lie: her
 * spine bends over [LEN] up from there about ([nx], [ny], [nz]) and carries her chest, arms and head by -[angle], the
 * same way about as off her back and within the same limits. Her spine rises by [raise] over the bend, so her upper back
 * and shoulders come to lie on the bed and not in it; her [neck] keeps her head on the pillow, except as she curls up.
 *
 * Drawn: her neck, then this ([draw]), then sitting up ([SitUpBend]); the vertex shader mirrors it. Her arms are
 * solved in her chest's frame and go with it ([chest]). The bed's pillow and dents go with her too ([bed]).
 */
internal class LyingBend private constructor(back: LyingBack) {
    val nx: Float
    val ny: Float
    val nz: Float
    val angle: Float
    /** How far her spine rises over the bend. */
    val raise: Float
    val neck: FreeNeck?

    // Her chest above the bend: chest(p) = m * p + t.
    private val m = FloatArray(9)
    private val t = FloatArray(3)

    init {
        // Together they bend no further than 1.25 of each one's own range.
        val mag = sqrt(sq(back.archDeg / (if (back.archDeg < 0f) 30f else 20f)) + sq(back.leanDeg / 20f) + sq(back.twistDeg / 20f))
        val k = if (mag > 0f) min(1f, 1.25f / mag) * RAD else 0f
        val wx = back.archDeg * k; val wy = back.twistDeg * k; val wz = back.leanDeg * k
        angle = sqrt(wx * wx + wy * wy + wz * wz)
        nx = if (angle > 0f) wx / angle else 1f
        ny = if (angle > 0f) wy / angle else 0f
        nz = if (angle > 0f) wz / angle else 0f
        rotation(-angle, m)
        val o = FloatArray(3)
        spine(1f, 0f, o)
        for (r in 0..2) t[r] = o[r] - m[3 * r + 1] * Y1 - m[3 * r + 2] * PZ

        // As far up as leaves the lowest of her upper back and shoulders no deeper in the bed than they may sink.
        val q = FloatArray(3)
        var up = 0f
        for (i in LIES.indices step 4) for (side in SIDES) {
            val y = LIES[i + 1]
            chest(side * LIES[i], y, BlossomBodyBuilder.mattressSurfaceZ(y) + LIES[i + 2], q)
            up = max(up, BlossomBodyBuilder.mattressSurfaceZ(q[1]) - LIES[i + 3] - q[2])
        }
        // Curling up her head stays in line with her back: her neck is as without it.
        val flat = if (back.archDeg < 0f) of(back.copy(archDeg = 0f)) else null
        if (back.archDeg < 0f) {
            neck = flat?.neck
        } else {
            // Up as her chest sees it, and the bed under her head; her neck bends until her head is about as high as it lies.
            val ux = m[3] * BED_UP_Y + m[6] * BED_UP_Z; val uy = m[4] * BED_UP_Y + m[7] * BED_UP_Z; val uz = m[5] * BED_UP_Y + m[8] * BED_UP_Z
            fun under(d: Float) = Ground(ux, uy, uz, BED_UP_Y * t[1] + BED_UP_Z * (t[2] + d) + BED_H)
            // As far forward as her neck goes her head may still be low: then all of her rises.
            up += max(0f, HEAD_LEAST - FreeNeck.highest(under(up)))
            neck = FreeNeck.onBed(under(up), HEAD_LEAST, HEAD_LIES)
        }
        raise = up
        t[2] += up
    }

    private fun rotation(a: Float, r: FloatArray) {
        val c = cos(a); val s = sin(a); val d = 1f - c
        r[0] = c + nx * nx * d; r[1] = nx * ny * d - nz * s; r[2] = nx * nz * d + ny * s
        r[3] = ny * nx * d + nz * s; r[4] = c + ny * ny * d; r[5] = ny * nz * d - nx * s
        r[6] = nz * nx * d - ny * s; r[7] = nz * ny * d + nx * s; r[8] = c + nz * nz * d
    }

    /** Her spine at [u] of the bend, risen by [up] over all of it, into [out]. */
    private fun spine(u: Float, up: Float, out: FloatArray) {
        var c = 0f; var s = 0f
        val h = 0.5f * u
        for (i in PelvisJoint.gaussX.indices) {
            val a = -angle * smooth(h * (PelvisJoint.gaussX[i] + 1f))
            c += LEN * h * PelvisJoint.gaussW[i] * cos(a)
            s += LEN * h * PelvisJoint.gaussW[i] * sin(a)
        }
        val q = ny * (LEN * u - c)
        out[0] = nx * q - nz * s
        out[1] = Y0 + c + ny * q
        out[2] = PZ + nx * s + nz * q + up * smooth(u)
    }

    private fun turn(x: Float, y: Float, z: Float, a: Float, out: FloatArray) {
        val c = cos(a); val s = sin(a)
        val d = (nx * x + ny * y + nz * z) * (1f - c)
        out[0] = x * c + (ny * z - nz * y) * s + nx * d
        out[1] = y * c + (nz * x - nx * z) * s + ny * d
        out[2] = z * c + (nx * y - ny * x) * s + nz * d
    }

    /** Where her skin drawn at (x, y, z), resting at height [by], comes. */
    private fun at(x: Float, y: Float, z: Float, by: Float, out: FloatArray) {
        val u = (min(y, by) - Y0) / LEN
        if (u <= 0f) { out[0] = x; out[1] = y; out[2] = z; return }
        if (u >= 1f) { chest(x, y, z, out); return }
        spine(u, raise, out)
        val ox = out[0]; val oy = out[1]; val oz = out[2]
        turn(x, y - Y0 - u * LEN, z - PZ, -angle * smooth(u), out)
        out[0] += ox; out[1] += oy; out[2] += oz
    }

    /** Where a point in her at (x, y, z) as she lies straight comes. */
    fun bend(x: Float, y: Float, z: Float, out: FloatArray) = at(x, y, z, y, out)

    /** [bend] undone. */
    fun unbend(x: Float, y: Float, z: Float, out: FloatArray) {
        if (y <= Y0) { out[0] = x; out[1] = y; out[2] = z; return }
        // How far along her spine the point is past the slice of her at u: falls as u grows.
        val o = FloatArray(3); val d = FloatArray(3)
        fun past(u: Float): Float {
            spine(u, raise, o)
            turn(0f, 1f, 0f, -angle * smooth(u), d)
            return (x - o[0]) * d[0] + (y - o[1]) * d[1] + (z - o[2]) * d[2]
        }
        var over = past(1f)
        if (over >= 0f) { chestInverse(x, y, z, out); return }
        // False position, the end that stays put counting half as much each time (Illinois): a few steps get there.
        var lo = 0f; var hi = 1f; var under = y - Y0
        var u = 0f; var side = 0
        for (i in 0 until STEPS) {
            u = lo + (hi - lo) * under / (under - over)
            val f = past(u)
            if (abs(f) < NEAR) break
            if (f > 0f) { lo = u; under = f; if (side == 1) over *= 0.5f; side = 1 }
            else { hi = u; over = f; if (side == -1) under *= 0.5f; side = -1 }
        }
        spine(u, raise, o)
        turn(x - o[0], y - o[1], z - o[2], angle * smooth(u), out)
        out[1] += Y0 + u * LEN; out[2] += PZ
    }

    /** A direction [n] of what is drawn, as it was before the slice of her at height [y] turned. */
    fun sliceTurnBack(y: Float, n: FloatArray) = turn(n[0], n[1], n[2], angle * smooth((y - Y0) / LEN), n)

    /** Where a point carried with her chest comes: her arms and hands, wherever they are. */
    fun chest(x: Float, y: Float, z: Float, out: FloatArray) {
        val px = m[0] * x + m[1] * y + m[2] * z + t[0]
        val py = m[3] * x + m[4] * y + m[5] * z + t[1]
        val pz = m[6] * x + m[7] * y + m[8] * z + t[2]
        out[0] = px; out[1] = py; out[2] = pz
    }

    /** [chest] undone. */
    fun chestInverse(x: Float, y: Float, z: Float, out: FloatArray) = chestTurnBack(x - t[0], y - t[1], z - t[2], out)

    /** A direction turned with her chest. */
    fun chestTurn(x: Float, y: Float, z: Float, out: FloatArray) {
        val px = m[0] * x + m[1] * y + m[2] * z
        val py = m[3] * x + m[4] * y + m[5] * z
        val pz = m[6] * x + m[7] * y + m[8] * z
        out[0] = px; out[1] = py; out[2] = pz
    }

    /** [chestTurn] undone. */
    fun chestTurnBack(x: Float, y: Float, z: Float, out: FloatArray) {
        val px = m[0] * x + m[3] * y + m[6] * z
        val py = m[1] * x + m[4] * y + m[7] * z
        val pz = m[2] * x + m[5] * y + m[8] * z
        out[0] = px; out[1] = py; out[2] = pz
    }

    /**
     * What lies on her at (x, y, z) as she lies straight (or, below her waist, on the bed) and goes with it, as her chest
     * sees it once she is bent and sits up by [sitUp]: where it is, into [at], and how it is turned, into [turned] (by rows).
     */
    fun onHer(x: Float, y: Float, z: Float, sitUp: Float, at: FloatArray, turned: FloatArray) {
        at[0] = x; at[1] = y; at[2] = z
        neck?.draw(x, y, z, x, at)
        val slice = -angle * smooth((at[1] - Y0) / LEN)
        bend(at[0], at[1], at[2], at)
        val up = SitUpBend.turnAt(at[1], sitUp) - sitUp
        SitUpBend.bend(at[0], at[1], at[2], sitUp, at)
        SitUpBend.upperInverse(at[0], at[1], at[2], sitUp, at)
        chestInverse(at[0], at[1], at[2], at)
        val d = FloatArray(3); val c = cos(up); val s = sin(up)
        for (i in 0..2) {
            d.fill(0f); d[i] = 1f
            neck?.turned(d[0], d[1], d[2], y, x, d)
            turn(d[0], d[1], d[2], slice, d)
            chestTurnBack(d[0], c * d[1] - s * d[2], s * d[1] + c * d[2], d)
            for (r in 0..2) turned[3 * r + i] = d[r]
        }
    }

    /**
     * What to write for a point of her arm posed at (px, py, pz) in her chest's frame (normal (nx, ny, nz)) so that drawn
     * ([chest], then sitting up by [sitUp]) it is carried whole with her chest: into [out], point then normal.
     */
    fun armToRest(px: Float, py: Float, pz: Float, nx: Float, ny: Float, nz: Float, sitUp: Float, out: FloatArray) {
        val q = FloatArray(3); val n = FloatArray(3)
        chest(px, py, pz, q); chestTurn(nx, ny, nz, n)
        SitUpBend.armToRest(q[0], q[1], q[2], n[0], n[1], n[2], sitUp, out)
        chestInverse(out[0], out[1], out[2], q); chestTurnBack(out[3], out[4], out[5], n)
        q.copyInto(out); n.copyInto(out, 3)
    }

    /** Her toenails share the nails mesh with her fingernails, which go with her chest: on the uploaded mesh they are placed back, to be drawn on her toes. */
    fun placeToenails(mesh: DynamicGlMesh, start: Int) {
        val b = mesh.vertexBuffer; val q = FloatArray(3)
        for (i in start until mesh.vertexCount) {
            val o = i * DynamicGlMesh.FLOATS_PER_VERTEX
            chestInverse(b[o], b[o + 1], b[o + 2], q)
            for (c in 0..2) b.put(o + c, q[c])
            chestTurnBack(b[o + 3], b[o + 4], b[o + 5], q)
            for (c in 0..2) b.put(o + 3 + c, q[c])
        }
    }

    /** A drawn vertex, her neck already bent: which way it goes is its mesh's [mode] and, on her body, where it rests. */
    fun draw(x: Float, y: Float, z: Float, mode: Int, restX: Float, restY: Float, out: FloatArray) = when {
        mode == MODE_CHEST || (mode == MODE_BODY && PelvisJoint.isArm(restX, restY)) -> chest(x, y, z, out)
        mode == MODE_BODY -> at(x, y, z, restY, out)
        else -> at(x, y, z, y, out)
    }

    /** [draw]'s normal at that vertex, of the normal (inX, inY, inZ). */
    fun drawNormal(x: Float, y: Float, z: Float, mode: Int, restX: Float, restY: Float, inX: Float, inY: Float, inZ: Float, out: FloatArray) {
        val u = if (mode == MODE_CHEST || (mode == MODE_BODY && PelvisJoint.isArm(restX, restY))) 1f
            else ((min(y, if (mode == MODE_BODY) restY else y) - Y0) / LEN).coerceIn(0f, 1f)
        if (u <= 0f || u >= 1f) {
            if (u <= 0f) { out[0] = inX; out[1] = inY; out[2] = inZ } else chestTurn(inX, inY, inZ, out)
        } else {
            val a = -angle * smooth(u)
            val slope = 6f * u * (1f - u) / LEN
            val w = -angle * slope
            val vx = x; val vy = y - Y0 - u * LEN; val vz = z - PZ
            // Up as the turned slice sees it: how the rise leans it.
            turn(0f, 0f, raise * slope, -a, out)
            val ax = w * (ny * vz - nz * vy) + out[0]
            val ay = w * (nz * vx - nx * vz) + out[1]
            val az = w * (nx * vy - ny * vx) + out[2]
            turn(inX * (1f + ay), inY - inX * ax - inZ * az, inZ * (1f + ay), a, out)
        }
        val l = sqrt(out[0] * out[0] + out[1] * out[1] + out[2] * out[2]).coerceAtLeast(1e-12f)
        out[0] /= l; out[1] /= l; out[2] /= l
    }

    /**
     * A view of her as she lies straight, [cam], moved with her: aimed where that part of her has gone, from the side of
     * it it looked from. One below the bend (at her pelvis or legs) or on all fours is as it was.
     */
    fun follow(cam: VulvaCamera3D): VulvaCamera3D {
        if (cam.allFours || cam.targetY <= Y0) return cam
        val yaw = cam.yawDeg * RAD; val pitch = cam.pitchDeg * RAD
        // From what it looks at to the eye.
        val v = floatArrayOf(cos(pitch) * sin(yaw), sin(pitch), cos(pitch) * cos(yaw))
        neck?.turned(v[0], v[1], v[2], cam.targetY, cam.targetX, v)
        val t = floatArrayOf(cam.targetX, cam.targetY, cam.targetZ)
        neck?.draw(t[0], t[1], t[2], t[0], t)
        turn(v[0], v[1], v[2], -angle * smooth((t[1] - Y0) / LEN), v)
        bend(t[0], t[1], t[2], t)
        return cam.copy(yawDeg = atan2(v[0], v[2]) / RAD, pitchDeg = asin(v[1].coerceIn(-1f, 1f)) / RAD, targetX = t[0], targetY = t[1], targetZ = t[2])
    }

    /** How far the bed's middle goes at [y], into [out] as x and y: with her spine, and none from [BED_FROM] to its head end. */
    private fun bedMiddle(y: Float, out: FloatArray) {
        at(0f, y, PZ, y, out)
        val end = 1f - smooth(y - BED_FROM)
        out[0] *= end; out[1] = end * (out[1] - y)
    }

    /**
     * Where the bed at (x, y) goes with her, into [out]: its pillow and the dents and shadows under her back along with
     * her spine, the pillow as one piece while there is room for it, and its long edges where they are.
     */
    fun bed(x: Float, y: Float, out: FloatArray) {
        val q = FloatArray(3)
        bedMiddle(y, q)
        out[0] = x + q[0] * bedShare(x, q[0]); out[1] = y + q[1]
    }

    private fun bedShare(x: Float, by: Float) = ((BED_EDGE - abs(x)) / max(1.6f * abs(by), 1f)).coerceIn(0f, 1f)

    /** [bed] undone. */
    fun bedBack(x: Float, y: Float, out: FloatArray) {
        val q = FloatArray(3)
        // The bend only ever shortens her: the bed's middle comes down from further up.
        var lo = y; var hi = y + LEN
        repeat(STEPS) { val mid = 0.5f * (lo + hi); bedMiddle(mid, q); if (mid + q[1] < y) lo = mid else hi = mid }
        val by = 0.5f * (lo + hi)
        bedMiddle(by, q)
        var at = x
        repeat(STEPS) { at = x - q[0] * bedShare(at, q[0]) }
        out[0] = at; out[1] = by
    }

    /** Where on the bed as it lies the shadow of an arm's point at (x, y, z) falls, and how high over it it is, into [out]. */
    fun shadowOnBed(x: Float, y: Float, z: Float, out: FloatArray) {
        val q = FloatArray(3)
        chest(x, y, z, q)
        bedBack(q[0], q[1], out)
        out[2] = q[2] - BlossomBodyBuilder.mattressSurfaceZ(q[1]) + BlossomBodyBuilder.mattressSurfaceZ(out[1])
    }

    companion object {
        /** The bend: from her waist to her chest. Below it nothing moves; her arms join her above it. */
        const val Y0 = 1.08f
        const val LEN = 2.32f
        private const val Y1 = Y0 + LEN
        /** Her spine's depth, which the bend keeps its length. */
        const val PZ = -0.65f
        /** What a mesh is to the vertex shader (uBackTip.w): her body, her other meshes, her arms' own, the bed. */
        const val MODE_BODY = 5
        const val MODE_DRAWN = 6
        const val MODE_CHEST = 7
        const val MODE_BED = 8
        /** The bed goes with her as far out as this, less and less from [BED_FROM] on for the last unit to its head end. */
        private const val BED_EDGE = 2.55f
        private const val BED_FROM = 7.5f
        private const val RAD = (Math.PI / 180.0).toFloat()
        private const val STEPS = 22
        /** Close enough (units along her spine) as a bend is undone. */
        private const val NEAR = 3e-6f
        private val SIDES = floatArrayOf(-1f, 1f)

        /** Points she lies on (x either side, y, how high above the bed as she lies straight, how far each may sink into it). */
        private val LIES = floatArrayOf(0f, 3.5f, 0.01f, 0.10f, 0f, 4.1f, 0.01f, 0.10f, 0f, 4.6f, 0.04f, 0.10f,
            0.8f, 3.5f, 0.02f, 0.10f, 0.8f, 4.1f, 0.01f, 0.10f, 0.8f, 4.5f, 0.03f, 0.10f,
            1.4f, 4.2f, 0.12f, 0.24f, 1.7f, 4.1f, 0.17f, 0.24f)

        /** The bed under her head as a plane, its up and how it lies. */
        private const val HEAD_AT = 6.5f
        private val BED_SLOPE = (BlossomBodyBuilder.mattressSurfaceZ(HEAD_AT + 0.5f) - BlossomBodyBuilder.mattressSurfaceZ(HEAD_AT - 0.5f))
        private val BED_UP_Z = 1f / sqrt(1f + BED_SLOPE * BED_SLOPE)
        private val BED_UP_Y = -BED_SLOPE * BED_UP_Z
        private val BED_H = -(BED_UP_Y * HEAD_AT + BED_UP_Z * BlossomBodyBuilder.mattressSurfaceZ(HEAD_AT))
        /** How high her skull is above it as she lies, and the least it may be. */
        private val HEAD_LIES = FreeNeck.above(Ground(0f, BED_UP_Y, BED_UP_Z, BED_H))
        private val HEAD_LEAST = HEAD_LIES - 0.13f

        @Volatile private var last: Pair<LyingBack, LyingBend>? = null

        /** [back]'s bend, or null while she lies straight. */
        fun of(back: LyingBack?): LyingBend? {
            if (back == null || back.straight) return null
            last?.let { if (it.first == back) return it.second }
            return LyingBend(back).also { last = back to it }
        }

        /** [s]'s, lying on her back. */
        fun of(s: VulvaDeformationState): LyingBend? = if (s.allFoursMode) null else of(s.lyingBack)

        /** How [mesh] of [scene], drawn with [material], goes with her (0: it stays where it is). */
        fun modeOf(scene: VulvaAnatomySceneMesh, mesh: DynamicGlMesh, material: Float): Int = when {
            mesh === scene.blossomBodyMesh -> MODE_BODY
            // Below her waist: her vulva, its canal and what is on or in them.
            mesh === scene.blossomVulvaPatchMesh || mesh === scene.vaginalCanalMesh || mesh === scene.glansMesh ||
                mesh === scene.labiaHoodArchMesh || material == 8f || material in 10f..13f -> 0
            // A hand by her side is drawn low; her toenails, which share the nails mesh, are placed back ([placeToenails]).
            mesh === scene.blossomPalmsMesh || mesh === scene.blossomHandsMesh || material == 4f -> MODE_CHEST
            mesh === scene.examCushionMesh || material == 1f -> MODE_BED
            else -> MODE_DRAWN
        }

        private fun sq(v: Float) = v * v
        private fun smooth(t: Float): Float = if (t <= 0f) 0f else if (t >= 1f) 1f else t * t * (3f - 2f * t)
    }
}
