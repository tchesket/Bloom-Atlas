package com.example.ui.components

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The skin of a leg raised off the bed ([LegRaise]). The leg is skinned as it lies on the bed (every correction as it
 * is with the leg down), then this turns the result up about the hip by the raise times a share of it per point:
 *
 *  - the knee, shin and foot, and the thigh beyond its middle, go all the way;
 *  - at the front the share is about what it always was ([BlossomSdfBodyBuilder.evaluateV64RefinedHipWeight]);
 *  - at the back it spreads from the top of her buttock to the middle of her thigh, so the turn is shared out over
 *    the whole buttock instead of a narrow band below it, and fades gently toward her midline (the cleft stays);
 *  - her protected core ([BlossomSdfBodyBuilder.evaluateV64RefinedCoreSignedDist] <= 0) does not move.
 *
 * Which skin is the back is read from where it lies round the thigh as posed on the bed (frog legs turn the inside of
 * the thigh up), so it follows the pose. Skin turned only part of the way at the back is pulled toward the straight
 * line between where it lay and where it would be turned all the way, so it does not sweep out on the wide arc the
 * hip keeps it on; less so far past 90 degrees, where that line passes close to the hip. Where the share changes, the
 * normals are taken from the turned skin. With no leg raised nothing here runs, and every point stays as it was.
 */
internal object LegRaiseSkin {
    /** Along the thigh at rest (0 at the hip, 1 at the knee): where the back starts to turn, and where it turns fully. */
    internal var BACK_FROM = -0.05f
    internal var BACK_TO = 0.60f
    /** How far round to the back of the thigh a point lies (-1..1, from its axis) to count as back, from none to fully. */
    internal var BACK_FACING_NONE = -0.60f
    internal var BACK_FACING_FULL = 0.70f
    /** The same for how strongly it is pulled onto the straight line: from none to fully, more gradually round the thigh. */
    internal var PULL_FACING_NONE = -0.30f
    internal var PULL_FACING_FULL = 0.90f
    /** Across her (|x|): the back turns none at her midline, fully from here out. */
    internal var MIDLINE_NONE = 0f
    internal var MIDLINE_FULL = 1.3f
    /** Past the protected core: the back turns none at its edge, fully this far out. */
    internal var CORE_FADE = 0.60f
    /** How strongly part-turned back skin is pulled onto the straight line (up to [PULL_HOLD_TO] degrees). */
    internal var PULL = 1f
    internal var PULL_HOLD_TO = 90f
    internal var PULL_GONE_AT = 170f
    /** Experimental: lay part-turned back skin onto her hip as posed ([LegRaiseHip]). */
    internal var HIP_SHAPE = false

    /**
     * What of each point's share depends only on where it rests: the front's share, the back's, and whether it goes
     * all the way (the lower leg). Also which of the body's triangles may change shape.
     */
    private class Rest(
        val key: List<Any>,
        val front: FloatArray,
        val back: FloatArray,
        val whole: BooleanArray,
        val bandTris: IntArray,
        val bandVerts: IntArray
    )

    private var bodyRest: Pair<BlossomSdfBodyBuilder.LegSkinCache, Rest>? = null
    private var patchRest: Pair<BlossomSdfBodyBuilder.BlossomVulvaPatchCache, Rest>? = null
    private var trisOf: Pair<DynamicGlMesh, IntArray>? = null

    /** Drops what was worked out so far (after the settings above change). */
    internal fun forget() { bodyRest = null; patchRest = null }

    private fun smooth(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun settings(): List<Float> = listOf(BACK_FROM, BACK_TO, MIDLINE_NONE, MIDLINE_FULL, CORE_FADE)

    /**
     * For a point resting at ([x], [y], [z]): the front's share (out[0]) and the back's (out[1]); [hip] and [knee] are
     * its leg's at rest. False in her protected core, which does not move.
     */
    internal fun restShares(x: Float, y: Float, z: Float, hip: BlossomArmIkRig.Vec3, knee: BlossomArmIkRig.Vec3, out: FloatArray): Boolean {
        out[0] = 0f; out[1] = 0f
        val ax = abs(x)
        val core = BlossomSdfBodyBuilder.evaluateV64RefinedCoreSignedDist(ax, y, z)
        if (core <= 0f) return false
        out[0] = BlossomSdfBodyBuilder.evaluateV64RefinedHipWeight(x, y, z)
        // Mirrored onto her right: along the leg from the hip to the knee.
        val hx = abs(hip.x); val kx = abs(knee.x)
        val dx = kx - hx; val dy = knee.y - hip.y; val dz = knee.z - hip.z
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        val t = ((ax - hx) * dx + (y - hip.y) * dy + (z - hip.z) * dz) / (len * len)
        out[1] = smooth(BACK_FROM, BACK_TO, t) * smooth(MIDLINE_NONE, MIDLINE_FULL, ax) * smooth(0f, CORE_FADE, core)
        return true
    }

    /** How far round to the back (toward the bed, -1..1) of [leg]'s posed thigh the point ([x], [y], [z]) lies. */
    private fun facing(x: Float, y: Float, z: Float, leg: BlossomLegIkRig.SideLegIkSolution): Float {
        val h = leg.hip; val k = leg.knee
        var ux = k.x - h.x; var uy = k.y - h.y; var uz = k.z - h.z
        val ul = sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(1e-5f)
        ux /= ul; uy /= ul; uz /= ul
        // Straight down off the thigh, square to its length.
        var px = uz * ux; var py = uz * uy; var pz = -1f + uz * uz
        val pl = sqrt(px * px + py * py + pz * pz).coerceAtLeast(1e-5f)
        px /= pl; py /= pl; pz /= pl
        val along = (x - h.x) * ux + (y - h.y) * uy + (z - h.z) * uz
        var rx = x - (h.x + ux * along); var ry = y - (h.y + uy * along); var rz = z - (h.z + uz * along)
        val rl = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-4f)
        rx /= rl; ry /= rl; rz /= rl
        return rx * px + ry * py + rz * pz
    }

    private fun legOf(legs: BlossomLegIkRig.LegPairIkSolution, side: Float) = if (side < 0f) legs.left else legs.right

    /** [legs]' rest hips and knees: what the rest shares were worked out for. */
    private fun restKey(legs: BlossomLegIkRig.LegPairIkSolution): List<Any> =
        listOf(legs.left.restFemur.origin, legs.left.restShin.origin, legs.right.restFemur.origin, legs.right.restShin.origin, settings())

    private fun bodyRestFor(cache: BlossomSdfBodyBuilder.LegSkinCache, legs: BlossomLegIkRig.LegPairIkSolution, body: DynamicGlMesh): Rest {
        val key = restKey(legs)
        bodyRest?.let { (c, r) -> if (c === cache && r.key == key) return r }
        val n = cache.bodyVertIndices.size
        val front = FloatArray(n); val back = FloatArray(n); val whole = BooleanArray(n)
        val out = FloatArray(2)
        val base = cache.bodyBasePosNorm
        val inBand = BooleanArray(body.vertexCount)
        for (k in 0 until n) {
            if ((cache.bodyIkShinW.getOrNull(k) ?: 0f) > 0f || (cache.bodyIkFootW.getOrNull(k) ?: 0f) > 0f) {
                whole[k] = true
                continue
            }
            val leg = legOf(legs, cache.bodySides[k])
            if (!restShares(base[6 * k], base[6 * k + 1], base[6 * k + 2], leg.restFemur.origin, leg.restShin.origin, out)) continue
            front[k] = out[0]; back[k] = out[1]
            if (maxOf(out[0], out[1]) > 0f && minOf(out[0], out[1]) < 1f) inBand[cache.bodyVertIndices[k]] = true
        }
        val idx = triangles(body)
        val tris = ArrayList<Int>()
        for (f in 0 until idx.size / 3) if (inBand[idx[3 * f]] || inBand[idx[3 * f + 1]] || inBand[idx[3 * f + 2]]) tris.add(f)
        val r = Rest(key, front, back, whole, IntArray(tris.size) { tris[it] }, (0 until body.vertexCount).filter { inBand[it] }.toIntArray())
        bodyRest = cache to r
        return r
    }

    private fun patchRestFor(cache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache, legs: BlossomLegIkRig.LegPairIkSolution): Rest {
        val key = restKey(legs)
        patchRest?.let { (c, r) -> if (c === cache && r.key == key) return r }
        val front = FloatArray(cache.count); val back = FloatArray(cache.count)
        val out = FloatArray(2)
        for (i in 0 until cache.count) {
            val leg = legOf(legs, cache.baseX[i])
            if (!restShares(cache.baseX[i], cache.baseY[i], cache.baseZ[i], leg.restFemur.origin, leg.restShin.origin, out)) continue
            front[i] = out[0]; back[i] = out[1]
        }
        val r = Rest(key, front, back, BooleanArray(cache.count), IntArray(0), IntArray(0))
        patchRest = cache to r
        return r
    }

    private var jointRestOf: Pair<FloatArray, FloatArray>? = null

    /** Where each leg-skin vertex rests as her pelvis's joint reads it, by vertex (6 floats, as the leg skin's own). */
    private fun jointRest(cache: BlossomSdfBodyBuilder.LegSkinCache, bind: FloatArray): FloatArray {
        jointRestOf?.let { (b, r) -> if (b === bind && r.size == 6 * cache.bodyVertIndices.size) return r }
        val r = FloatArray(6 * cache.bodyVertIndices.size)
        for (k in cache.bodyVertIndices.indices) {
            val v = cache.bodyVertIndices[k]
            r[6 * k] = bind[4 * v] * BlossomSdfBodyBuilder.PATCH_RX
            r[6 * k + 1] = bind[4 * v + 1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
            r[6 * k + 2] = bind[4 * v + 2]
        }
        jointRestOf = bind to r
        return r
    }

    private fun triangles(m: DynamicGlMesh): IntArray {
        trisOf?.let { (mesh, t) -> if (mesh === m && t.size == m.indexCount) return t }
        val ints = m.intIndexBuffer
        val t = IntArray(m.indexCount) { k -> if (m.usesIntIndices) ints!!.get(k) else m.indexBuffer.get(k).toInt() and 0xFFFF }
        trisOf = m to t
        return t
    }

    /** How strongly part-turned back skin is pulled onto the straight line at [deg] of raise. */
    private fun pullAt(deg: Float): Float = PULL * (1f - smooth(PULL_HOLD_TO, PULL_GONE_AT, deg))

    /**
     * Turns point and normal at [o] in [d] (stride [DynamicGlMesh.FLOATS_PER_VERTEX]) up about [hip] by [deg] times
     * [w], pulled by [pull] toward the straight line to its fully turned place.
     */
    private fun turnPoint(d: FloatArray, o: Int, hip: BlossomArmIkRig.Vec3, deg: Float, w: Float, pull: Float) {
        val y = d[o + 1] - hip.y; val z = d[o + 2] - hip.z
        val a = deg * w * (Math.PI.toFloat() / 180f)
        val c = cos(a); val s = sin(a)
        var ny = hip.y + y * c + z * s
        var nz = hip.z + z * c - y * s
        if (pull > 0f && w < 1f) {
            val full = deg * (Math.PI.toFloat() / 180f)
            val fc = cos(full); val fs = sin(full)
            val ly = hip.y + y + w * (y * fc + z * fs - y)
            val lz = hip.z + z + w * (z * fc - y * fs - z)
            ny += pull * (ly - ny); nz += pull * (lz - nz)
        }
        d[o + 1] = ny; d[o + 2] = nz
        val qy = d[o + 4]; val qz = d[o + 5]
        d[o + 4] = qy * c + qz * s
        d[o + 5] = qz * c - qy * s
    }

    /**
     * With her pelvis's joint on, it draws skin turned ([PelvisJoint.onBack]) by as much as the skin is drawn clear of
     * the bed. Skin the raise lifts would be turned more than as it lay, and more than the skin beside it: it keeps the
     * turn it had lying down ([a0]), and is written where the joint draws it so (point and normal at [o] in [d]; it
     * rests at [r] in [rest]).
     */
    private fun keepJointTurn(d: FloatArray, o: Int, rest: FloatArray, r: Int, a0: Float) {
        val c = cos(a0); val s = sin(a0)
        val dy = d[o + 1] - PelvisJoint.PIVOT_Y; val dz = d[o + 2] - PelvisJoint.PIVOT_Z
        val q = floatArrayOf(d[o], PelvisJoint.PIVOT_Y + c * dy - s * dz, PelvisJoint.PIVOT_Z + s * dy + c * dz)
        PelvisJoint.offBack(q, d[o + 1], d[o + 2], rest[r], rest[r + 1], rest[r + 2])
        d[o + 1] = q[1]; d[o + 2] = q[2]
        // Both turns are about her side-to-side axis: the normal keeps the turn it had, less the one drawn now.
        val t = PelvisJoint.angle(rest[r], rest[r + 1], rest[r + 2], q[1], q[2]) - a0
        val tc = cos(t); val ts = sin(t)
        val ny = d[o + 4]; val nz = d[o + 5]
        d[o + 4] = ny * tc + nz * ts
        d[o + 5] = nz * tc - ny * ts
    }

    /** The share and pull of a point at [o] in [d], posed on the bed, with rest shares [front] and [back] of [leg]. */
    private fun shareOf(d: FloatArray, o: Int, front: Float, back: Float, leg: BlossomLegIkRig.SideLegIkSolution, out: FloatArray) {
        val f = facing(d[o], d[o + 1], d[o + 2], leg)
        out[0] = (front + (back - front) * smooth(BACK_FACING_NONE, BACK_FACING_FULL, f)).coerceIn(0f, 1f)
        out[1] = smooth(PULL_FACING_NONE, PULL_FACING_FULL, f)
    }

    /**
     * Turns her raised legs' skin ([legs], as raised: its [BlossomLegIkRig.SideLegIkSolution.raise] per side), skinned as
     * they lay on the bed, up about their hips; the patch over her groin with it, and her toes and toenails.
     */
    fun turn(
        body: DynamicGlMesh, cache: BlossomSdfBodyBuilder.LegSkinCache, legs: BlossomLegIkRig.LegPairIkSolution,
        patch: DynamicGlMesh?, patchCache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache?,
        toes: DynamicGlMesh?, nails: DynamicGlMesh?, commitNails: Boolean, pelvisJoint: Boolean = false, bodyBind: FloatArray? = null
    ) {
        if (legs.left.raise <= LegRaise.NONE && legs.right.raise <= LegRaise.NONE) return
        val rest = bodyRestFor(cache, legs, body)
        // The joint reads the body where it rests in its bind data (4 floats a vertex, scaled into the patch's frame).
        val bind = if (pelvisJoint && bodyBind != null) jointRest(cache, bodyBind) else null
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val d = body.vertexData
        val n = cache.bodyVertIndices.size
        val shares = FloatArray(n)
        val pulls = FloatArray(n)
        val moved = BooleanArray(n)
        val a0 = if (bind != null) FloatArray(n) else null
        val out = FloatArray(2)
        // 1. Turned up by each point's share, flat (her pelvis's joint comes last).
        for (k in 0 until n) {
            val sol = legOf(legs, cache.bodySides[k])
            if (sol.raise <= LegRaise.NONE) continue
            val o = cache.bodyVertIndices[k] * st
            if (rest.whole[k]) shares[k] = 1f
            else {
                if (rest.front[k] <= 0f && rest.back[k] <= 0f) continue
                shareOf(d, o, rest.front[k], rest.back[k], sol.lying ?: sol, out)
                shares[k] = out[0]; pulls[k] = out[1]
                if (out[0] <= 0f) continue
            }
            if (a0 != null && PelvisJoint.reach(bind!![6 * k], bind[6 * k + 1], bind[6 * k + 2]) > 0f)
                a0[k] = PelvisJoint.angle(bind[6 * k], bind[6 * k + 1], bind[6 * k + 2], d[o + 1], d[o + 2])
            turnPoint(d, o, sol.hip, sol.raise, shares[k], pulls[k] * pullAt(sol.raise))
            moved[k] = true
        }
        // 2. Skin turned only part of the way, at the back, laid onto her hip as posed ([LegRaiseHip]).
        val laid = FloatArray(n)
        if (HIP_SHAPE) {
            val base = cache.bodyBasePosNorm
            val g = FloatArray(3)
            for (k in 0 until n) {
                if (!moved[k] || shares[k] >= 1f) continue
                val sol = legOf(legs, cache.bodySides[k])
                val core = BlossomSdfBodyBuilder.evaluateV64RefinedCoreSignedDist(abs(base[6 * k]), base[6 * k + 1], base[6 * k + 2])
                val w = LegRaiseHip.strength(sol.raise) * pulls[k] * smooth(LegRaiseHip.CORE_KEEP, 2f * LegRaiseHip.CORE_KEEP, core)
                if (w <= 0f) continue
                if (LegRaiseHip.lay(d, cache.bodyVertIndices[k] * st, legs, w, g) > 0f) laid[k] = w * LegRaiseHip.AMOUNT
            }
        }
        bandNormals(body, rest, shares, cache, legs)
        if (HIP_SHAPE) {
            val g = FloatArray(3)
            for (k in 0 until n) if (laid[k] > 0f) LegRaiseHip.layNormal(d, cache.bodyVertIndices[k] * st, legs, laid[k], g)
        }
        // 3. Her pelvis's joint: lifted skin keeps the turn it had lying down.
        if (a0 != null) for (k in 0 until n) if (moved[k] && a0[k] != 0f) keepJointTurn(d, cache.bodyVertIndices[k] * st, bind!!, 6 * k, a0[k])
        if (patch != null && patchCache != null) turnPatch(patch, patchCache, legs, commit = true, pelvisJoint = pelvisJoint)
        if (toes != null) {
            for (i in 0 until toes.vertexCount) {
                val sol = legOf(legs, cache.toesSides[i])
                if (sol.raise > LegRaise.NONE) turnPoint(toes.vertexData, i * st, sol.hip, sol.raise, 1f, 0f)
            }
            toes.commitVertices()
        }
        if (nails != null) {
            for (k in cache.toeNailsSides.indices) {
                val sol = legOf(legs, cache.toeNailsSides[k])
                if (sol.raise > LegRaise.NONE) turnPoint(nails.vertexData, (cache.toeNailStartVert + k) * st, sol.hip, sol.raise, 1f, 0f)
            }
            if (commitNails) nails.commitVertices()
        }
    }

    /** The patch over her groin, turned as the skin under it ([turn]). */
    fun turnPatch(
        patch: DynamicGlMesh, cache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache, legs: BlossomLegIkRig.LegPairIkSolution, commit: Boolean,
        pelvisJoint: Boolean = false
    ) {
        if (legs.left.raise <= LegRaise.NONE && legs.right.raise <= LegRaise.NONE) return
        val rest = patchRestFor(cache, legs)
        // The joint reads the patch where the leg rig's rest snapshot of it lies.
        val bind = if (pelvisJoint && cache.hasPosedRestSnapshot) cache.posedRestPosNorm else null
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val out = FloatArray(2)
        var moved = false
        for (i in 0 until minOf(cache.count, patch.vertexCount)) {
            val sol = legOf(legs, cache.baseX[i])
            if (sol.raise <= LegRaise.NONE || (rest.front[i] <= 0f && rest.back[i] <= 0f)) continue
            shareOf(patch.vertexData, i * st, rest.front[i], rest.back[i], sol.lying ?: sol, out)
            if (out[0] <= 0f) continue
            val a0 = if (bind != null && PelvisJoint.reach(bind[6 * i], bind[6 * i + 1], bind[6 * i + 2]) > 0f)
                PelvisJoint.angle(bind[6 * i], bind[6 * i + 1], bind[6 * i + 2], patch.vertexData[i * st + 1], patch.vertexData[i * st + 2]) else 0f
            turnPoint(patch.vertexData, i * st, sol.hip, sol.raise, out[0], out[1] * pullAt(sol.raise))
            if (a0 != 0f) keepJointTurn(patch.vertexData, i * st, bind!!, 6 * i, a0)
            moved = true
        }
        if (moved && commit) patch.commitVertices()
    }

    /** Where the share changes the skin's shape, its normals come from the turned skin, blended in toward the band's middle. */
    private fun bandNormals(body: DynamicGlMesh, rest: Rest, shares: FloatArray, cache: BlossomSdfBodyBuilder.LegSkinCache, legs: BlossomLegIkRig.LegPairIkSolution) {
        if (rest.bandVerts.isEmpty()) return
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val d = body.vertexData
        val idx = triangles(body)
        val acc = FloatArray(3 * body.vertexCount)
        for (f in rest.bandTris) {
            val a = idx[3 * f] * st; val b = idx[3 * f + 1] * st; val c = idx[3 * f + 2] * st
            val ux = d[b] - d[a]; val uy = d[b + 1] - d[a + 1]; val uz = d[b + 2] - d[a + 2]
            val wx = d[c] - d[a]; val wy = d[c + 1] - d[a + 1]; val wz = d[c + 2] - d[a + 2]
            val nx = uy * wz - uz * wy; val ny = uz * wx - ux * wz; val nz = ux * wy - uy * wx
            for (v in intArrayOf(idx[3 * f], idx[3 * f + 1], idx[3 * f + 2])) {
                acc[3 * v] += nx; acc[3 * v + 1] += ny; acc[3 * v + 2] += nz
            }
        }
        val kOf = HashMap<Int, Int>(cache.bodyVertIndices.size * 2)
        for (k in cache.bodyVertIndices.indices) kOf[cache.bodyVertIndices[k]] = k
        for (v in rest.bandVerts) {
            val k = kOf[v] ?: continue
            if (legOf(legs, cache.bodySides[k]).raise <= LegRaise.NONE) continue
            val w = shares[k]
            val g = (6f * w * (1f - w)).coerceIn(0f, 1f)
            if (g <= 0f) continue
            var gx = acc[3 * v]; var gy = acc[3 * v + 1]; var gz = acc[3 * v + 2]
            val gl = sqrt(gx * gx + gy * gy + gz * gz)
            if (gl < 1e-12f) continue
            gx /= gl; gy /= gl; gz /= gl
            val o = v * st
            // Wound either way, the face normals are taken on the side the skin's own normal faces.
            if (gx * d[o + 3] + gy * d[o + 4] + gz * d[o + 5] < 0f) { gx = -gx; gy = -gy; gz = -gz }
            var nx = d[o + 3] + g * (gx - d[o + 3]); var ny = d[o + 4] + g * (gy - d[o + 4]); var nz = d[o + 5] + g * (gz - d[o + 5])
            val nl = sqrt(nx * nx + ny * ny + nz * nz)
            if (nl < 1e-12f) continue
            nx /= nl; ny /= nl; nz /= nl
            d[o + 3] = nx; d[o + 4] = ny; d[o + 5] = nz
        }
    }
}
