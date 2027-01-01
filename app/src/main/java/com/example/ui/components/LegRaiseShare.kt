package com.example.ui.components

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * How much of a raised leg's turn each point of her skin takes ([LegRaiseSkin]), solved once for her body as it rests:
 * the smoothest share over her skin (biharmonic, with a little tension) that is 0 in her protected core and everywhere
 * off that leg, and 1 on its shin and foot and on the thigh past [T_FRONT] (in front) to [T_BACK] (behind) of the way
 * from the hip to the knee. Its value and its slope are both 0 at the edge of her core, so the turn starts there
 * gently instead of climbing a wall of skin beside it.
 *
 * Solved on her body's skin with duplicate points welded: (L M^-1 L + [TENSION] L) w = 0 on the free points, L the
 * cotangent Laplacian and M one third of the area of the triangles round each point, by conjugate gradient with a
 * diagonal preconditioner.
 */
internal object LegRaiseShare {
    /** A little tension, which lowers the stretch. */
    internal var TENSION = 4f
    /**
     * Along the thigh at rest (0 at the hip, 1 at the knee): past this it turns fully, in front and behind. The band's
     * front end sets most of the volume the raise adds; further down the thigh, the skin there trails a rigid turn more.
     */
    internal var T_FRONT = 0.60f
    internal var T_BACK = 0.70f
    /** How far round the thigh toward the bed ([face]) counts as in front, and as behind. */
    internal var FACE_FRONT = -0.6f
    internal var FACE_BACK = 0.6f
    internal var MAX_STEPS = 6000
    internal var TOLERANCE = 1e-7

    fun settings(): List<Float> = listOf(TENSION, T_FRONT, T_BACK, FACE_FRONT, FACE_BACK)

    private fun smooth(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * How far round its thigh, toward the bed, a point resting at ([x], [y], [z]) lies: the downward part of the unit
     * way from the rest femur ([hip] to [knee]) to the point. Also how far along the thigh it is, into [along].
     */
    fun face(x: Float, y: Float, z: Float, hip: BlossomArmIkRig.Vec3, knee: BlossomArmIkRig.Vec3, along: FloatArray? = null): Float {
        val ax = abs(x); val hx = abs(hip.x); val kx = abs(knee.x)
        val dx = kx - hx; val dy = knee.y - hip.y; val dz = knee.z - hip.z
        val l2 = dx * dx + dy * dy + dz * dz
        val t = ((ax - hx) * dx + (y - hip.y) * dy + (z - hip.z) * dz) / l2
        along?.set(0, t)
        val rx = ax - (hx + dx * t); val ry = y - (hip.y + dy * t); val rz = z - (hip.z + dz * t)
        val rl = sqrt(rx * rx + ry * ry + rz * rz)
        return if (rl < 1e-5f) 0f else -rz / rl
    }

    /** Where along the thigh past which a point [face] round it turns fully. */
    fun fullFrom(face: Float): Float = T_FRONT + (T_BACK - T_FRONT) * smooth(FACE_FRONT, FACE_BACK, face)

    /**
     * The share of each of her legs' skin points ([cache], by its index), solved on her body's skin: triangles [tris]
     * over [n] points resting at [rest] (3 floats a point), her rest legs from [legs].
     */
    fun solve(tris: IntArray, rest: FloatArray, n: Int, cache: BlossomSdfBodyBuilder.LegSkinCache, legs: BlossomLegIkRig.LegPairIkSolution): FloatArray {
        // 1. Weld points that rest at the same place.
        val wid = IntArray(n)
        val index = HashMap<Long, Int>(n * 2)
        var nw = 0
        for (v in 0 until n) {
            val qx = (rest[3 * v] * 1e4f).roundToLong() + (1L shl 20)
            val qy = (rest[3 * v + 1] * 1e4f).roundToLong() + (1L shl 20)
            val qz = (rest[3 * v + 2] * 1e4f).roundToLong() + (1L shl 20)
            val key = (qx shl 42) or (qy shl 21) or qz
            wid[v] = index.getOrPut(key) { nw++ }
        }
        val pos = FloatArray(3 * nw)
        for (v in n - 1 downTo 0) for (k in 0..2) pos[3 * wid[v] + k] = rest[3 * v + k]

        // 2. Cotangent weights by edge and the area round each point.
        val weight = HashMap<Long, Double>(tris.size * 2)
        val mass = DoubleArray(nw)
        for (f in 0 until tris.size / 3) {
            val a = wid[tris[3 * f]]; val b = wid[tris[3 * f + 1]]; val c = wid[tris[3 * f + 2]]
            if (a == b || b == c || a == c) continue
            val corners = intArrayOf(a, b, c)
            var area = 0.0
            for (i in 0..2) {
                val p = corners[i]; val q = corners[(i + 1) % 3]; val r = corners[(i + 2) % 3]
                val ux = (pos[3 * q] - pos[3 * p]).toDouble(); val uy = (pos[3 * q + 1] - pos[3 * p + 1]).toDouble(); val uz = (pos[3 * q + 2] - pos[3 * p + 2]).toDouble()
                val wx = (pos[3 * r] - pos[3 * p]).toDouble(); val wy = (pos[3 * r + 1] - pos[3 * p + 1]).toDouble(); val wz = (pos[3 * r + 2] - pos[3 * p + 2]).toDouble()
                val cx = uy * wz - uz * wy; val cy = uz * wx - ux * wz; val cz = ux * wy - uy * wx
                val cross = sqrt(cx * cx + cy * cy + cz * cz)
                if (i == 0) area = 0.5 * cross
                if (cross < 1e-12) continue
                val cot = ((ux * wx + uy * wy + uz * wz) / cross).coerceIn(-50.0, 50.0)
                val key = min(q, r).toLong() * nw + max(q, r)
                weight[key] = (weight[key] ?: 0.0) + 0.5 * cot
            }
            for (p in corners) mass[p] += area / 3.0
        }
        for (i in 0 until nw) if (mass[i] < 1e-12) mass[i] = 1e-12

        // 3. As rows: neighbours, their weights, and each point's own sum.
        val degree = IntArray(nw + 1)
        for (key in weight.keys) { degree[(key / nw).toInt()]++; degree[(key % nw).toInt()]++ }
        val start = IntArray(nw + 1)
        for (i in 0 until nw) start[i + 1] = start[i] + degree[i]
        val fill = start.copyOf()
        val col = IntArray(start[nw]); val w = DoubleArray(start[nw]); val diag = DoubleArray(nw)
        for ((key, value) in weight) {
            val i = (key / nw).toInt(); val j = (key % nw).toInt()
            col[fill[i]] = j; w[fill[i]++] = value
            col[fill[j]] = i; w[fill[j]++] = value
            diag[i] += value; diag[j] += value
        }

        // Which leg each welded point belongs to, and whether it is shin or foot.
        val legOf = FloatArray(nw)
        val lower = BooleanArray(nw)
        for (k in cache.bodyVertIndices.indices) {
            val p = wid[cache.bodyVertIndices[k]]
            if (legOf[p] == 0f) legOf[p] = if (cache.bodySides[k] < 0f) -1f else 1f
            if ((cache.bodyIkShinW.getOrNull(k) ?: 0f) > 0f || (cache.bodyIkFootW.getOrNull(k) ?: 0f) > 0f) lower[p] = true
        }

        val shareOf = FloatArray(nw)
        val along = FloatArray(1)
        for (side in floatArrayOf(-1f, 1f)) {
            val leg = if (side < 0f) legs.left else legs.right
            val hip = leg.restFemur.origin; val knee = leg.restShin.origin
            // 4. Fixed at 0, fixed at 1, or free.
            val fixed = BooleanArray(nw)
            val value = DoubleArray(nw)
            val free = ArrayList<Int>()
            for (p in 0 until nw) {
                if (legOf[p] != side) { fixed[p] = true; continue }
                val x = pos[3 * p]; val y = pos[3 * p + 1]; val z = pos[3 * p + 2]
                if (BlossomSdfBodyBuilder.evaluateV64RefinedCoreSignedDist(abs(x), y, z) <= 0f) { fixed[p] = true; continue }
                val f = face(x, y, z, hip, knee, along)
                if (lower[p] || along[0] > fullFrom(f)) { fixed[p] = true; value[p] = 1.0; continue }
                free.add(p)
            }
            if (free.isEmpty()) { for (p in 0 until nw) if (legOf[p] == side) shareOf[p] = value[p].toFloat(); continue }
            // 5. The free points and two rings round them: all the operator reaches.
            val ring = IntArray(nw) { -1 }
            for (p in free) ring[p] = 0
            for (r in 1..2) for (p in 0 until nw) if (ring[p] == r - 1) for (e in start[p] until start[p + 1]) if (ring[col[e]] < 0) ring[col[e]] = r
            val near = (0 until nw).filter { ring[it] in 0..1 }.toIntArray()
            val freeIdx = free.toIntArray()

            val x = DoubleArray(nw); val kx = DoubleArray(nw); val z = DoubleArray(nw)
            // A applied to [x] on the free points: K M^-1 K x + TENSION K x.
            fun apply(out: DoubleArray) {
                for (p in near) {
                    var s = diag[p] * x[p]
                    for (e in start[p] until start[p + 1]) s -= w[e] * x[col[e]]
                    kx[p] = s
                    z[p] = s / mass[p]
                }
                for ((i, p) in freeIdx.withIndex()) {
                    var s = diag[p] * z[p]
                    for (e in start[p] until start[p + 1]) s -= w[e] * z[col[e]]
                    out[i] = s + TENSION * kx[p]
                }
            }
            // 6. The fixed points' pull on the free ones.
            for (p in 0 until nw) if (ring[p] >= 0 && fixed[p]) x[p] = value[p]
            val m = freeIdx.size
            val b = DoubleArray(m)
            apply(b)
            for (i in 0 until m) b[i] = -b[i]
            for (p in 0 until nw) if (ring[p] >= 0 && fixed[p]) x[p] = 0.0
            // Diagonal of A, for the preconditioner.
            val pre = DoubleArray(m)
            for ((i, p) in freeIdx.withIndex()) {
                var s = diag[p] * diag[p] / mass[p] + TENSION * diag[p]
                for (e in start[p] until start[p + 1]) s += w[e] * w[e] / mass[col[e]]
                pre[i] = if (s > 1e-30) 1.0 / s else 1.0
            }
            // 7. Conjugate gradient from zero.
            val u = DoubleArray(m); val r = b.copyOf(); val zr = DoubleArray(m); val d = DoubleArray(m); val ad = DoubleArray(m)
            for (i in 0 until m) { zr[i] = pre[i] * r[i]; d[i] = zr[i] }
            var rz = 0.0; for (i in 0 until m) rz += r[i] * zr[i]
            var bb = 0.0; for (i in 0 until m) bb += b[i] * b[i]
            val goal = TOLERANCE * TOLERANCE * max(bb, 1e-30)
            for (step in 0 until MAX_STEPS) {
                for ((i, p) in freeIdx.withIndex()) x[p] = d[i]
                apply(ad)
                var dad = 0.0; for (i in 0 until m) dad += d[i] * ad[i]
                if (abs(dad) < 1e-300) break
                val alpha = rz / dad
                var rr = 0.0
                for (i in 0 until m) { u[i] += alpha * d[i]; r[i] -= alpha * ad[i]; rr += r[i] * r[i] }
                if (rr < goal) break
                var rzNew = 0.0
                for (i in 0 until m) { zr[i] = pre[i] * r[i]; rzNew += r[i] * zr[i] }
                val beta = rzNew / rz
                rz = rzNew
                for (i in 0 until m) d[i] = zr[i] + beta * d[i]
            }
            for (p in 0 until nw) if (legOf[p] == side) shareOf[p] = value[p].toFloat()
            for ((i, p) in freeIdx.withIndex()) shareOf[p] = u[i].toFloat().coerceIn(0f, 1f)
        }
        // 8. Back to every point, duplicates alike.
        return FloatArray(cache.bodyVertIndices.size) { k -> shareOf[wid[cache.bodyVertIndices[k]]] }
    }
}
