package com.example.ui.components

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The skin of a leg raised off the bed ([LegRaise]). The leg is skinned as it lies on the bed (every correction as it
 * is with the leg down), then this turns the result up about the hip by the raise times each point's share of it,
 * solved once over her skin as it rests ([LegRaiseShare]): 0 in her protected core and off that leg, 1 on its shin,
 * foot and outer thigh, and as smooth as it can be in between, so the turn starts gently at the edge of her core.
 *
 * Skin turned only part of the way at the back is pulled part of the way toward the straight line between where it lay
 * and where it would be turned all the way, so it does not sweep out on the wide arc the hip keeps it on; less so far
 * past 90 degrees, where that line passes close to the hip. The patch over her groin reads the same share as the skin
 * beside it. Where the share changes, the normals are taken from the turned skin. With her pelvis's joint on, the leg
 * is turned up from where the joint draws it. With no leg raised nothing here runs, and every point stays as it was.
 */
internal object LegRaiseSkin {
    /** How strongly part-turned skin at the back is pulled onto the straight line (up to [PULL_HOLD_TO] degrees). */
    internal var PULL = 0.6f
    /** How far round the thigh toward the bed ([LegRaiseShare.face]) skin is pulled not at all, and fully. */
    internal var PULL_FACE_NONE = -0.1f
    internal var PULL_FACE_FULL = 0.5f
    internal var PULL_HOLD_TO = 90f
    /** Below this a solved share is none. */
    internal var SHARE_NONE = 1e-3f
    internal var PULL_GONE_AT = 170f

    /** By leg-skin point: its share and its pull; and which of the body's triangles change shape. */
    private class Rest(val key: List<Any>, val share: FloatArray, val pull: FloatArray, val bandTris: IntArray, val bandVerts: IntArray)

    /** By patch point: its share and its pull. */
    private class PatchRest(val key: List<Any>, val share: FloatArray, val pull: FloatArray)

    private var bodyRest: Pair<BlossomSdfBodyBuilder.LegSkinCache, Rest>? = null
    private var patchRest: Pair<BlossomSdfBodyBuilder.BlossomVulvaPatchCache, PatchRest>? = null
    private var trisOf: Pair<DynamicGlMesh, IntArray>? = null

    /** Drops what was worked out so far (after the settings change). */
    internal fun forget() { bodyRest = null; patchRest = null }

    private fun smooth(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun legOf(legs: BlossomLegIkRig.LegPairIkSolution, side: Float) = if (side < 0f) legs.left else legs.right

    /** [legs]' rest hips and knees and the settings: what the shares were solved for. */
    private fun restKey(legs: BlossomLegIkRig.LegPairIkSolution): List<Any> =
        listOf(legs.left.restFemur.origin, legs.left.restShin.origin, legs.right.restFemur.origin, legs.right.restShin.origin,
            LegRaiseShare.settings(), PULL_FACE_NONE, PULL_FACE_FULL)

    /** Where each of the body's points rests: from its bind data ([bind], 4 floats a point) or, without it, as it is now. */
    private fun restPoints(body: DynamicGlMesh, bind: FloatArray?): FloatArray {
        val n = body.vertexCount
        if (bind == null || bind.size < 4 * n) return FloatArray(3 * n) { body.vertexData[it / 3 * DynamicGlMesh.FLOATS_PER_VERTEX + it % 3] }
        return FloatArray(3 * n) { i ->
            val v = i / 3
            when (i % 3) {
                0 -> bind[4 * v] * BlossomSdfBodyBuilder.PATCH_RX
                1 -> bind[4 * v + 1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
                else -> bind[4 * v + 2]
            }
        }
    }

    private fun pullFor(x: Float, y: Float, z: Float, leg: BlossomLegIkRig.SideLegIkSolution): Float =
        PULL * smooth(PULL_FACE_NONE, PULL_FACE_FULL, LegRaiseShare.face(x, y, z, leg.restFemur.origin, leg.restShin.origin))

    private fun bodyRestFor(cache: BlossomSdfBodyBuilder.LegSkinCache, legs: BlossomLegIkRig.LegPairIkSolution, body: DynamicGlMesh, bind: FloatArray?): Rest {
        val key = restKey(legs) + listOf<Any>(bind?.let { System.identityHashCode(it) } ?: 0)
        bodyRest?.let { (c, r) -> if (c === cache && r.key == key) return r }
        val restP = restPoints(body, bind)
        val idx = triangles(body)
        // A share too small to see is none: the skin at the edge of her core, and the patch sewn to it, stay exactly.
        val share = LegRaiseShare.solve(idx, restP, body.vertexCount, cache, legs).also { w ->
            for (k in w.indices) w[k] = if (w[k] >= 1f) 1f else ((w[k] - SHARE_NONE) / (1f - SHARE_NONE)).coerceAtLeast(0f)
        }
        val n = cache.bodyVertIndices.size
        val pull = FloatArray(n)
        val inBand = BooleanArray(body.vertexCount)
        for (k in 0 until n) {
            val v = cache.bodyVertIndices[k]
            pull[k] = pullFor(restP[3 * v], restP[3 * v + 1], restP[3 * v + 2], legOf(legs, cache.bodySides[k]))
            if (share[k] > 0f && share[k] < 1f) inBand[v] = true
        }
        val tris = ArrayList<Int>()
        for (f in 0 until idx.size / 3) if (inBand[idx[3 * f]] || inBand[idx[3 * f + 1]] || inBand[idx[3 * f + 2]]) tris.add(f)
        val r = Rest(key, share, pull, IntArray(tris.size) { tris[it] }, (0 until body.vertexCount).filter { inBand[it] }.toIntArray())
        bodyRest = cache to r
        // The patch reads the shares anew.
        patchRest = null
        patchPoints = restP
        return r
    }

    /** The body's rest points the shares were last solved on (for the patch to read them). */
    private var patchPoints: FloatArray? = null

    /** How far the last turn moved each of the body's points, and by how many degrees it turned each. */
    private var lastMoved: Pair<DynamicGlMesh, FloatArray>? = null
    private var lastTurned: FloatArray? = null

    /**
     * Each patch point reads the share of the leg-skin point resting nearest it on the same side (the patch lies over that
     * skin, and a different share would open the seam between them).
     */
    private fun patchRestFor(cache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache, skin: BlossomSdfBodyBuilder.LegSkinCache, legs: BlossomLegIkRig.LegPairIkSolution): PatchRest? {
        val body = bodyRest?.takeIf { it.first === skin }?.second ?: return null
        val restP = patchPoints ?: return null
        val key = body.key
        patchRest?.let { (c, r) -> if (c === cache && r.key == key) return r }
        // The leg skin in cells of 0.1, to find the nearest point quickly.
        val cell = 0.1f
        val grid = HashMap<Long, MutableList<Int>>()
        fun cellKey(x: Float, y: Float, z: Float): Long =
            (((x / cell).toInt() + 4096).toLong() shl 26) or (((y / cell).toInt() + 4096).toLong() shl 13) or ((z / cell).toInt() + 4096).toLong()
        for (k in skin.bodyVertIndices.indices) {
            val v = skin.bodyVertIndices[k]
            grid.getOrPut(cellKey(restP[3 * v], restP[3 * v + 1], restP[3 * v + 2])) { ArrayList() }.add(k)
        }
        // The share of each of the body's points (none off her legs).
        val byPoint = FloatArray(restP.size / 3)
        val sideOf = FloatArray(restP.size / 3)
        for (k in skin.bodyVertIndices.indices) { byPoint[skin.bodyVertIndices[k]] = body.share[k]; sideOf[skin.bodyVertIndices[k]] = skin.bodySides[k] }
        // A point's share of this side's leg: none if it is on the other side.
        fun of(v: Int, x: Float) = if ((sideOf[v] < 0f) == (x < 0f)) byPoint[v] else 0f
        val share = FloatArray(cache.count); val pull = FloatArray(cache.count)
        for (i in 0 until cache.count) {
            val x = cache.baseX[i]; val y = cache.baseY[i]; val z = cache.baseZ[i]
            if (BlossomSdfBodyBuilder.evaluateV64RefinedCoreSignedDist(kotlin.math.abs(x), y, z) <= 0f) continue
            pull[i] = pullFor(x, y, z, legOf(legs, x))
            // Sewn to a triangle of her skin: that triangle's share, as the skin there turns.
            if (cache.hasSeamMatch[i]) {
                share[i] = cache.seamBaryA[i] * of(cache.seamTriA[i], x) + cache.seamBaryB[i] * of(cache.seamTriB[i], x) +
                    cache.seamBaryC[i] * of(cache.seamTriC[i], x)
                continue
            }
            var best = -1; var bestD = Float.MAX_VALUE
            val cx = (x / cell).toInt(); val cy = (y / cell).toInt(); val cz = (z / cell).toInt()
            for (dx in -6..6) for (dy in -6..6) for (dz in -6..6) {
                val list = grid[((cx + dx + 4096).toLong() shl 26) or ((cy + dy + 4096).toLong() shl 13) or (cz + dz + 4096).toLong()] ?: continue
                for (k in list) {
                    if ((skin.bodySides[k] < 0f) != (x < 0f)) continue
                    val v = skin.bodyVertIndices[k]
                    val ddx = restP[3 * v] - x; val ddy = restP[3 * v + 1] - y; val ddz = restP[3 * v + 2] - z
                    val dd = ddx * ddx + ddy * ddy + ddz * ddz
                    if (dd < bestD) { bestD = dd; best = k }
                }
            }
            if (best >= 0) share[i] = body.share[best]
        }
        val r = PatchRest(key, share, pull)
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

    /** How strongly part-turned back skin is pulled onto the straight line at [deg] of raise, as a share of its pull. */
    private fun pullAt(deg: Float): Float = 1f - smooth(PULL_HOLD_TO, PULL_GONE_AT, deg)

    /**
     * Turns point and normal at [o] in [d] (stride [DynamicGlMesh.FLOATS_PER_VERTEX]) up about [hip] by [deg] times
     * [w], pulled by [pull] toward the straight line to its fully turned place.
     */
    private fun turnPoint(d: FloatArray, o: Int, hip: BlossomArmIkRig.Vec3, deg: Float, w: Float, pull: Float, rest: FloatArray? = null, r: Int = 0) {
        // With her pelvis's joint on, what it turns is drawn turned ([PelvisJoint.onBack]), and how far it turns skin
        // depends on how high the skin is drawn. The leg is turned up from where the joint draws it as it lay, and the
        // skin is then written where the joint draws it there: what the raise lifts off the bed is not turned again.
        // It is turned as if the table were not there (the joint's hold at the table top cannot be undone); drawn, the
        // table holds it again. Otherwise skin the table holds would move at the smallest raise.
        val joint = rest != null && PelvisJoint.reach(rest[r], rest[r + 1], rest[r + 2]) > 0f
        val y0 = d[o + 1]; val z0 = d[o + 2]
        val a0 = if (joint) PelvisJoint.angle(rest!![r], rest[r + 1], rest[r + 2], y0, z0) else 0f
        if (joint) PelvisJoint.onBack(d[o], y0, z0, rest!![r], rest[r + 1], rest[r + 2], table = false).let { d[o + 1] = it[1]; d[o + 2] = it[2] }
        val dy0 = d[o + 1]; val dz0 = d[o + 2]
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
        var turn = a
        if (joint) {
            // Looked for from where it lay, moved by as much as the raise moved it where the joint draws it.
            val c0 = cos(a0); val s0 = sin(a0)
            val my = ny - dy0; val mz = nz - dz0
            val q = floatArrayOf(d[o], ny, nz)
            PelvisJoint.offBack(q, y0 + c0 * my + s0 * mz, z0 - s0 * my + c0 * mz, rest!![r], rest[r + 1], rest[r + 2])
            ny = q[1]; nz = q[2]
            // Both turns are about her side-to-side axis: the normal turns by the raise and the joint as it lay, less
            // the joint where it is now drawn.
            turn = a - a0 + PelvisJoint.angle(rest[r], rest[r + 1], rest[r + 2], ny, nz)
        }
        d[o + 1] = ny; d[o + 2] = nz
        val tc = cos(turn); val ts = sin(turn)
        val qy = d[o + 4]; val qz = d[o + 5]
        d[o + 4] = qy * tc + qz * ts
        d[o + 5] = qz * tc - qy * ts
    }

    /**
     * Turns her raised legs' skin ([legs], as raised: its [BlossomLegIkRig.SideLegIkSolution.raise] per side), skinned as
     * they lay on the bed, up about their hips; the patch over her groin with it, and her toes and toenails. [bodyBind]:
     * the body's bind data, where her skin rests.
     */
    fun turn(
        body: DynamicGlMesh, cache: BlossomSdfBodyBuilder.LegSkinCache, legs: BlossomLegIkRig.LegPairIkSolution,
        patch: DynamicGlMesh?, patchCache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache?,
        toes: DynamicGlMesh?, nails: DynamicGlMesh?, commitNails: Boolean, pelvisJoint: Boolean = false, bodyBind: FloatArray? = null
    ) {
        if (legs.left.raise <= LegRaise.NONE && legs.right.raise <= LegRaise.NONE) return
        val rest = bodyRestFor(cache, legs, body, bodyBind)
        // The joint reads the body where it rests in its bind data (4 floats a vertex, scaled into the patch's frame).
        val bind = if (pelvisJoint && bodyBind != null) jointRest(cache, bodyBind) else null
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val d = body.vertexData
        // How far each of the body's points is moved and turned (for the patch sewn to them to follow exactly).
        val moved = FloatArray(3 * body.vertexCount)
        val turned = FloatArray(body.vertexCount)
        for (k in cache.bodyVertIndices.indices) {
            val sol = legOf(legs, cache.bodySides[k])
            if (sol.raise <= LegRaise.NONE || rest.share[k] <= 0f) continue
            val v = cache.bodyVertIndices[k]
            val o = v * st
            val x0 = d[o]; val y0 = d[o + 1]; val z0 = d[o + 2]
            turnPoint(d, o, sol.hip, sol.raise, rest.share[k], rest.pull[k] * pullAt(sol.raise), bind, 6 * k)
            moved[3 * v] = d[o] - x0; moved[3 * v + 1] = d[o + 1] - y0; moved[3 * v + 2] = d[o + 2] - z0
            turned[v] = sol.raise * rest.share[k]
        }
        lastMoved = body to moved
        lastTurned = turned
        bandNormals(body, rest, rest.share, cache, legs, bind)
        if (patch != null && patchCache != null) turnPatch(patch, patchCache, cache, legs, commit = true, pelvisJoint = pelvisJoint)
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

    /**
     * Puts back where it lay whatever of the patch a raise turned and nothing has posed since ([BlossomSdfBodyBuilder.
     * BlossomVulvaPatchCache.raiseTurned]: a pose of the whole patch clears it), so no point is ever turned twice.
     */
    fun settlePatch(patch: DynamicGlMesh, cache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache) {
        if (!cache.raiseTurned || !cache.hasPosedRestSnapshot) return
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val pd = patch.vertexData
        val snap = cache.posedRestPosNorm
        for (i in 0 until minOf(cache.count, patch.vertexCount)) for (k in 0..5) pd[i * st + k] = snap[6 * i + k]
        cache.raiseTurned = false
    }

    /** The patch over her groin ([cache]), turned as the leg skin ([skin]) beside it ([turn]). */
    fun turnPatch(
        patch: DynamicGlMesh, cache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache, skin: BlossomSdfBodyBuilder.LegSkinCache,
        legs: BlossomLegIkRig.LegPairIkSolution, commit: Boolean, pelvisJoint: Boolean = false
    ) {
        settlePatch(patch, cache)
        if (legs.left.raise <= LegRaise.NONE && legs.right.raise <= LegRaise.NONE) return
        val rest = patchRestFor(cache, skin, legs) ?: return
        // The joint reads the patch where the leg rig's rest snapshot of it lies.
        val bind = if (pelvisJoint && cache.hasPosedRestSnapshot) cache.posedRestPosNorm else null
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val skinMoved = lastMoved?.second
        val skinTurned = lastTurned
        val pd = patch.vertexData
        var moved = false
        for (i in 0 until minOf(cache.count, patch.vertexCount)) {
            val sol = legOf(legs, cache.baseX[i])
            val sewn = cache.hasSeamMatch[i] && skinMoved != null && skinTurned != null
            // Sewn points follow their skin, whichever leg turned it and even over her core; the rest by share.
            if (!sewn && (sol.raise <= LegRaise.NONE || rest.share[i] <= 0f)) continue
            val o = i * st
            if (sewn) {
                // Sewn to a triangle of her skin: moved as that triangle's points were, and its normal turned as they were.
                val ta = cache.seamTriA[i]; val tb = cache.seamTriB[i]; val tc = cache.seamTriC[i]
                val a = 3 * ta; val b = 3 * tb; val c = 3 * tc
                val wa = cache.seamBaryA[i]; val wb = cache.seamBaryB[i]; val wc = cache.seamBaryC[i]
                if (skinMoved!![a] == 0f && skinMoved[a + 1] == 0f && skinMoved[a + 2] == 0f && skinMoved[b] == 0f && skinMoved[b + 1] == 0f &&
                    skinMoved[b + 2] == 0f && skinMoved[c] == 0f && skinMoved[c + 1] == 0f && skinMoved[c + 2] == 0f) continue
                val joint = bind != null && PelvisJoint.reach(bind[6 * i], bind[6 * i + 1], bind[6 * i + 2]) > 0f
                val a0 = if (joint) PelvisJoint.angle(bind!![6 * i], bind[6 * i + 1], bind[6 * i + 2], pd[o + 1], pd[o + 2]) else 0f
                for (k in 0..2) pd[o + k] += wa * skinMoved[a + k] + wb * skinMoved[b + k] + wc * skinMoved[c + k]
                var t = (wa * skinTurned!![ta] + wb * skinTurned[tb] + wc * skinTurned[tc]) * (Math.PI.toFloat() / 180f)
                // With her pelvis's joint on, as her skin's normals ([turnPoint]).
                if (joint) t += PelvisJoint.angle(bind!![6 * i], bind[6 * i + 1], bind[6 * i + 2], pd[o + 1], pd[o + 2]) - a0
                val ct = cos(t); val sn = sin(t)
                val ny = pd[o + 4]; val nz = pd[o + 5]
                pd[o + 4] = ny * ct + nz * sn; pd[o + 5] = nz * ct - ny * sn
            } else {
                turnPoint(pd, o, sol.hip, sol.raise, rest.share[i], rest.pull[i] * pullAt(sol.raise), bind, 6 * i)
            }
            moved = true
        }
        if (moved) cache.raiseTurned = true
        if (moved && commit) patch.commitVertices()
    }

    /**
     * Where the share changes the skin's shape, its normals come from the turned skin, blended in toward the band's middle.
     * With her pelvis's joint on ([bind]: where it reads the skin resting) they are taken where the joint draws the skin,
     * and written as the joint will turn them.
     */
    private fun bandNormals(
        body: DynamicGlMesh, rest: Rest, shares: FloatArray, cache: BlossomSdfBodyBuilder.LegSkinCache, legs: BlossomLegIkRig.LegPairIkSolution,
        bind: FloatArray? = null
    ) {
        if (rest.bandVerts.isEmpty()) return
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val d = body.vertexData
        val idx = triangles(body)
        val kOf = HashMap<Int, Int>(cache.bodyVertIndices.size * 2)
        for (k in cache.bodyVertIndices.indices) kOf[cache.bodyVertIndices[k]] = k
        // Where each point of the band's triangles is drawn, and by how much the joint turns it there.
        val drawn = HashMap<Int, FloatArray>()
        fun at(v: Int): FloatArray = drawn.getOrPut(v) {
            val o = v * st
            val k = kOf[v]
            if (bind == null || k == null || PelvisJoint.reach(bind[6 * k], bind[6 * k + 1], bind[6 * k + 2]) <= 0f) floatArrayOf(d[o], d[o + 1], d[o + 2], 0f)
            else {
                val p = PelvisJoint.onBack(d[o], d[o + 1], d[o + 2], bind[6 * k], bind[6 * k + 1], bind[6 * k + 2])
                floatArrayOf(p[0], p[1], p[2], PelvisJoint.angle(bind[6 * k], bind[6 * k + 1], bind[6 * k + 2], d[o + 1], d[o + 2]))
            }
        }
        val acc = HashMap<Int, FloatArray>()
        for (f in rest.bandTris) {
            val a = at(idx[3 * f]); val b = at(idx[3 * f + 1]); val c = at(idx[3 * f + 2])
            val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
            val wx = c[0] - a[0]; val wy = c[1] - a[1]; val wz = c[2] - a[2]
            val nx = uy * wz - uz * wy; val ny = uz * wx - ux * wz; val nz = ux * wy - uy * wx
            for (v in intArrayOf(idx[3 * f], idx[3 * f + 1], idx[3 * f + 2])) {
                val g = acc.getOrPut(v) { FloatArray(3) }
                g[0] += nx; g[1] += ny; g[2] += nz
            }
        }
        for (v in rest.bandVerts) {
            val k = kOf[v] ?: continue
            if (legOf(legs, cache.bodySides[k]).raise <= LegRaise.NONE) continue
            val w = shares[k]
            val g = (6f * w * (1f - w)).coerceIn(0f, 1f)
            if (g <= 0f) continue
            val sum = acc[v] ?: continue
            var gx = sum[0]; var gy = sum[1]; var gz = sum[2]
            val gl = sqrt(gx * gx + gy * gy + gz * gz)
            if (gl < 1e-12f) continue
            gx /= gl; gy /= gl; gz /= gl
            val o = v * st
            // The skin's own normal as drawn (the joint turns it by a about her side-to-side axis).
            val a = at(v)[3]
            val ca = cos(a); val sa = sin(a)
            val ox = d[o + 3]; val oy = ca * d[o + 4] - sa * d[o + 5]; val oz = sa * d[o + 4] + ca * d[o + 5]
            // Wound either way, the face normals are taken on the side the skin's own normal faces.
            if (gx * ox + gy * oy + gz * oz < 0f) { gx = -gx; gy = -gy; gz = -gz }
            var nx = ox + g * (gx - ox); var ny = oy + g * (gy - oy); var nz = oz + g * (gz - oz)
            val nl = sqrt(nx * nx + ny * ny + nz * nz)
            if (nl < 1e-12f) continue
            nx /= nl; ny /= nl; nz /= nl
            // Written back as the joint will turn it.
            d[o + 3] = nx; d[o + 4] = ca * ny + sa * nz; d[o + 5] = -sa * ny + ca * nz
        }
    }
}
