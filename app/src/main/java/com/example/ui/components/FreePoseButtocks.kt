package com.example.ui.components

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Beta Lab free pose ([FreeLegPose]): shapes her buttocks at low hip bends. Her body was modelled lying down, so
 * without the all-fours shape mixed in her buttocks flatten into her thighs. On the uploaded body skin (after the
 * contour pass, before the shader's mix and [FreeSupport.keepAbove]); every weight is read where the skin rests (x, y,
 * z and normal z; R is smoothstep). Per side H = 1 - [FreeLegPose.legBlend] of that side's hip, Ha the two sides'
 * average, Hs = Ha + (H - Ha) R(|x|, 0, 0.8) (so the middle stays joined at mixed hips), and W = R(y, -0.7, 0.3):
 * 0 along the crack, 1 above it.
 *
 * 1. Each side's buttock moves toward her back (-z) by
 *      0.20 * H * R(|x|, 0.15, 0.6) * (1 - R(|x|, 1.05, 1.6)) * R(-nz, 0, 0.6) * R(y, -1.05, -0.2) * (1 - R(y, 0.1, 1.3)),
 *    and the middle above the crack with it (0.20 * Hs * W * (1 - R(|x|, 0.15, 0.6)) with the same y and nz terms), so
 *    no valley is left between the cheeks above the crack.
 * 2. The cheeks close toward each other and round out: a closing share cl (smoothed; off the patch, which ends at
 *    z -0.49, and below rest y 0.8), each cheek pushed back by up to 0.24 around its own middle (the whole width
 *    together above the crack), and x scaled by 1 - cl. Lying on her back (her ground's up toward her front) only half
 *    of the closing and none of the rounding.
 * 3. Below a hip bend of 20, the fold under each buttock is softened along the skin's normal (120 rounds of moving
 *    toward the neighbours' average, then held to shallow cuts inward and smoothed), so the thigh's turn back does not
 *    leave the lower cheek facing down next to skin facing straight back. Run once at 12/12 ([fold12]) and kept.
 * 4. With the hips bent (1 - Ha), a short groove carries the crack a few centimetres above the anus, narrowing upward
 *    and fading out slowly so its end does not crease the skin.
 *
 * Steps 1-3 are zero at hip bends of 82 and more; there only the groove acts. Body only, never the vulva patch, the
 * anus or the patch seam. Normals take the change in the surface's own normal, so there is no edge where the shaping
 * starts.
 */
internal class FreePoseButtocks(private val mesh: DynamicGlMesh, bindHole: FloatArray) {
    private val stride = DynamicGlMesh.FLOATS_PER_VERTEX
    private val n = mesh.vertexCount
    private val restAx = FloatArray(n)
    private val restY = FloatArray(n)
    private val restSide = FloatArray(n)

    /** Step 1: vertices that move back, their static weight. */
    private val moved: IntArray
    private val weight: FloatArray
    /** Step 1, the middle above the crack (rest |x| under .6): lifted with the cheeks, by the hips' joined share. */
    private val movedMid: IntArray
    private val weightMid: FloatArray

    /** The patch's hole edge on her body (its seam), and each vertex's closing share before the pose (smoothed). */
    internal val holeEdge: IntArray
    internal val closingShare: FloatArray
    /** Step 4: the groove above the anus, its vertices and static depth (times the hips' average bend share, 1 - Ha). */
    private val groove: IntArray
    private val grooveW: FloatArray

    /** Step 2: vertices the cheeks' closing or rounding can reach, their static closing share and rounding normal weight. */
    private val cheek: IntArray
    private val clStatic: FloatArray
    private val roundNz: FloatArray

    /** Step 3: the fold under each buttock, its static weight, and its vertices' neighbours and faces. */
    private val fold: IntArray
    private val foldStatic: FloatArray
    private val foldNbStart: IntArray
    private val foldNb: IntArray
    private val foldFcStart: IntArray
    private val foldFc: IntArray
    private val foldSlot: IntArray

    /** Vertices whose normals change (everything that can move, and its neighbours), and the faces around each. */
    private val shaded: IntArray
    private val faceStart: IntArray
    private val faceList: IntArray
    private val triangles: IntArray
    private val gOld: FloatArray
    private val reach: IntArray
    /** Everything the pass reads: [reach] and the fold's neighbours. */
    private val readSet: IntArray

    private fun ramp(v: Float, a: Float, b: Float): Float {
        val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    init {
        fun index(k: Int) = mesh.intIndexBuffer?.get(k) ?: (mesh.indexBuffer[k].toInt() and 65535)
        // The closing share sh: from where the skin rests, kept off the patch's hole edge, then averaged over the skin
        // (30 rounds, one ring) so it has no step across the cleft wall.
        val rx = FloatArray(n); val ry = FloatArray(n); val rz = FloatArray(n); val rnz = FloatArray(n)
        for (i in 0 until n) {
            rx[i] = bindHole[4*i] * BlossomSdfBodyBuilder.PATCH_RX
            ry[i] = bindHole[4*i+1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
            rz[i] = bindHole[4*i+2]; rnz[i] = bindHole[4*i+3]
        }
        val ring = Array(n) { LinkedHashSet<Int>() }
        val edgeUse = HashMap<Long, Int>()
        run {
            var k = 0
            while (k + 2 < mesh.indexCount) {
                val t = intArrayOf(index(k), index(k + 1), index(k + 2))
                for (e in 0..2) {
                    val u = t[e]; val v = t[(e + 1) % 3]
                    ring[u].add(v); ring[v].add(u)
                    val key = minOf(u, v).toLong() * 10000000L + maxOf(u, v)
                    edgeUse[key] = (edgeUse[key] ?: 0) + 1
                }
                k += 3
            }
        }
        val hole = HashSet<Int>()
        for ((key, c) in edgeUse) if (c == 1) for (v in intArrayOf((key / 10000000L).toInt(), (key % 10000000L).toInt()))
            if (ry[v] > -1.8f && ry[v] < 0.9f && abs(rx[v]) < 0.8f) hole.add(v)
        holeEdge = hole.toIntArray()
        val dist = FloatArray(n) { i ->
            var best = Float.MAX_VALUE
            for (h in holeEdge) { val dx = rx[i]-rx[h]; val dy = ry[i]-ry[h]; val dz = rz[i]-rz[h]; best = minOf(best, dx*dx + dy*dy + dz*dz) }
            sqrt(best)
        }
        fun pinned(i: Int) = dist[i] <= 0.05f || rz[i] >= -0.2f || ry[i] < -2.2f || ry[i] > 1.8f || abs(rx[i]) >= 1.6f
        var sh = FloatArray(n) { i ->
            if (rz[i] >= -0.2f) 0f else (1f - ramp(abs(rx[i]), 0.45f, 1.3f)) * ramp(ry[i], -1.6f, -0.6f) * (1f - ramp(ry[i], 0f, 0.8f)) *
                ramp(-rz[i], 0.45f, 1.1f) * ramp(-rnz[i], -0.6f, 0f) * ramp(dist[i], 0.05f, 0.25f)
        }
        val ringStart = IntArray(n + 1)
        for (i in 0 until n) ringStart[i + 1] = ringStart[i] + ring[i].size
        val ringList = IntArray(ringStart[n])
        for (i in 0 until n) { var o = ringStart[i]; for (v in ring[i]) ringList[o++] = v }
        repeat(30) {
            val next = FloatArray(n)
            for (i in 0 until n) {
                val c = ringStart[i + 1] - ringStart[i]
                var a = 0f
                for (q in ringStart[i] until ringStart[i + 1]) a += sh[ringList[q]]
                next[i] = if (pinned(i)) 0f else if (c > 0) 0.5f * (sh[i] + a / c) else sh[i]
            }
            sh = next
        }
        closingShare = sh
        // The groove above the anus when her hips bend (step 4): a static weight, zero on the patch's hole edge.
        val gIds = ArrayList<Int>(); val gW = ArrayList<Float>()
        for (i in 0 until n) {
            if (rz[i] >= -0.6f) continue
            val ax = abs(rx[i])
            // Narrows upward (half-width .55 at rest y -.55, .30 from y .2) and fades out slowly (a cubic tail to y .2),
            // so its end bends the skin a little over many rows instead of creasing it in one.
            val half = 0.55f - 0.25f * ((ry[i] + 0.55f) / 0.75f).coerceIn(0f, 1f)
            val e = maxOf(0f, 1f - (ax / half) * (ax / half))
            val f = ((0.2f - ry[i]) / 0.75f).coerceIn(0f, 1f)
            val g = 0.28f * e * e * ramp(ry[i], -0.8f, -0.3f) * (f * f * f) *
                ramp(-rnz[i], 0f, 0.5f) * ramp(dist[i], 0.05f, 0.25f)
            if (g > 0f) { gIds.add(i); gW.add(g) }
        }
        groove = gIds.toIntArray()
        grooveW = FloatArray(gW.size) { gW[it] }
        val w = FloatArray(n)
        val cl = FloatArray(n)
        val rn = FloatArray(n)
        val wf = FloatArray(n)
        val ids = ArrayList<Int>()
        val midIds = ArrayList<Int>(); val midW = ArrayList<Float>()
        val cheekIds = ArrayList<Int>()
        val foldIds = ArrayList<Int>()
        val any = BooleanArray(n)
        for (i in 0 until n) {
            val x = bindHole[4*i] * BlossomSdfBodyBuilder.PATCH_RX
            val y = bindHole[4*i+1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
            val z = bindHole[4*i+2]
            val nz = bindHole[4*i+3]
            val ax = abs(x)
            restAx[i] = ax; restY[i] = y; restSide[i] = if (x < 0f) -1f else 1f
            val v = ramp(ax, 0.15f, 0.6f) * (1f - ramp(ax, 1.05f, 1.6f)) * ramp(-nz, 0f, 0.6f) *
                ramp(y, -1.05f, -0.2f) * (1f - ramp(y, 0.1f, 1.3f))
            if (v > 0f) { w[i] = v; ids.add(i); any[i] = true }
            // Above the crack the middle is lifted with the cheeks (step 1, added): no valley between them.
            val vm = (1f - ramp(ax, 0.15f, 0.6f)) * ramp(-nz, 0f, 0.6f) * ramp(y, -1.05f, -0.2f) * (1f - ramp(y, 0.1f, 1.3f)) *
                ramp(y, -0.7f, 0.3f)
            if (vm > 0f) { midIds.add(i); midW.add(vm); any[i] = true }
            cl[i] = sh[i]
            rn[i] = ramp(-nz, 0f, 0.5f)
            // Rounding reaches |v| < 1 (y -1.35 to 1.4) on skin facing back; closing moves x where cl > 0.
            if (cl[i] > 0f || (rn[i] > 0f && y > -1.35f && y < 1.4f && ax < 3.8f)) { cheekIds.add(i); any[i] = true }
            wf[i] = ramp(y, -2.4f, -1.8f) * (1f - ramp(y, -1.0f, -0.6f)) * ramp(ax, 0.30f, 0.75f) * ramp(-nz, -0.35f, 0.05f)
            if (wf[i] > 0f) { foldIds.add(i); any[i] = true }
        }
        for (i in groove) any[i] = true
        moved = ids.toIntArray()
        weight = FloatArray(moved.size) { w[moved[it]] }
        movedMid = midIds.toIntArray()
        weightMid = FloatArray(midW.size) { midW[it] }
        cheek = cheekIds.toIntArray()
        clStatic = FloatArray(cheek.size) { cl[cheek[it]] }
        roundNz = FloatArray(cheek.size) { rn[cheek[it]] }
        fold = foldIds.toIntArray()
        foldStatic = FloatArray(fold.size) { wf[fold[it]] }
        reach = (0 until n).filter { any[it] }.toIntArray()

        // Faces touching anything that can move; their vertices are the ones whose normals change.
        val tris = ArrayList<Int>()
        val touched = BooleanArray(n)
        var k = 0
        while (k + 2 < mesh.indexCount) {
            val a = index(k); val b = index(k + 1); val c = index(k + 2)
            if (any[a] || any[b] || any[c]) {
                tris.add(a); tris.add(b); tris.add(c)
                touched[a] = true; touched[b] = true; touched[c] = true
            }
            k += 3
        }
        triangles = tris.toIntArray()
        val shadedIds = ArrayList<Int>()
        val slot = IntArray(n) { -1 }
        for (i in 0 until n) if (touched[i]) { slot[i] = shadedIds.size; shadedIds.add(i) }
        shaded = shadedIds.toIntArray()
        val counts = IntArray(shaded.size + 1)
        for (t in triangles.indices) counts[slot[triangles[t]] + 1]++
        for (s in 1..shaded.size) counts[s] += counts[s - 1]
        faceStart = counts.copyOf()
        val cursor = counts.copyOf()
        faceList = IntArray(triangles.size)
        for (t in triangles.indices) faceList[cursor[slot[triangles[t]]]++] = t / 3
        gOld = FloatArray(shaded.size * 3)

        // The fold's vertices: their neighbours (one ring) and faces, for the softening rounds.
        foldSlot = IntArray(n) { -1 }
        for (j in fold.indices) foldSlot[fold[j]] = j
        val nbs = Array(fold.size) { LinkedHashSet<Int>() }
        val fcs = Array(fold.size) { ArrayList<Int>() }
        for (f in 0 until triangles.size / 3) {
            val a = triangles[3*f]; val b = triangles[3*f+1]; val c = triangles[3*f+2]
            for ((u, o1, o2) in listOf(Triple(a, b, c), Triple(b, c, a), Triple(c, a, b))) {
                val j = foldSlot[u]
                if (j < 0) continue
                nbs[j].add(o1); nbs[j].add(o2); fcs[j].add(f)
            }
        }
        foldNbStart = IntArray(fold.size + 1)
        for (j in fold.indices) foldNbStart[j + 1] = foldNbStart[j] + nbs[j].size
        foldNb = IntArray(foldNbStart[fold.size])
        for (j in fold.indices) { var o = foldNbStart[j]; for (v in nbs[j]) foldNb[o++] = v }
        foldFcStart = IntArray(fold.size + 1)
        for (j in fold.indices) foldFcStart[j + 1] = foldFcStart[j] + fcs[j].size
        foldFc = IntArray(foldFcStart[fold.size])
        for (j in fold.indices) { var o = foldFcStart[j]; for (f in fcs[j]) foldFc[o++] = f }
        val read = any.copyOf()
        for (v in foldNb) read[v] = true
        readSet = (0 until n).filter { read[it] }.toIntArray()
    }

    /** Area-weighted normal of the faces around shaded vertex [s], from the uploaded positions. */
    private fun faceNormal(s: Int, out: FloatArray, o: Int) {
        val data = mesh.vertexBuffer
        var nx = 0f; var ny = 0f; var nz = 0f
        for (f in faceStart[s] until faceStart[s + 1]) {
            val t = faceList[f] * 3
            val a = triangles[t] * stride; val b = triangles[t + 1] * stride; val c = triangles[t + 2] * stride
            val ux = data[b] - data[a]; val uy = data[b+1] - data[a+1]; val uz = data[b+2] - data[a+2]
            val vx = data[c] - data[a]; val vy = data[c+1] - data[a+1]; val vz = data[c+2] - data[a+2]
            nx += uy*vz - uz*vy; ny += uz*vx - ux*vz; nz += ux*vy - uy*vx
        }
        val l = sqrt(nx*nx + ny*ny + nz*nz).coerceAtLeast(1e-12f)
        out[o] = nx / l; out[o+1] = ny / l; out[o+2] = nz / l
    }

    /** Area-weighted normal at fold vertex [j] from positions [p], turned to agree with [ref] (3 floats at [r]). */
    private fun foldNormal(j: Int, p: FloatArray, out: FloatArray, o: Int, ref: FloatArray, r: Int) {
        var nx = 0f; var ny = 0f; var nz = 0f
        for (q in foldFcStart[j] until foldFcStart[j + 1]) {
            val t = foldFc[q] * 3
            val a = 3 * triangles[t]; val b = 3 * triangles[t + 1]; val c = 3 * triangles[t + 2]
            val ux = p[b] - p[a]; val uy = p[b+1] - p[a+1]; val uz = p[b+2] - p[a+2]
            val vx = p[c] - p[a]; val vy = p[c+1] - p[a+1]; val vz = p[c+2] - p[a+2]
            nx += uy*vz - uz*vy; ny += uz*vx - ux*vz; nz += ux*vy - uy*vx
        }
        var l = sqrt(nx*nx + ny*ny + nz*nz).coerceAtLeast(1e-12f)
        if (nx * ref[r] + ny * ref[r+1] + nz * ref[r+2] < 0f) l = -l
        out[o] = nx / l; out[o+1] = ny / l; out[o+2] = nz / l
    }

    /** Shapes the buttocks of the uploaded body skin for [pose]; run once per upload, after the contour pass. */
    fun apply(pose: FreeLegPose) {
        val hipL = pose.hipDeg(-1f); val hipR = pose.hipDeg(1f)
        val hL = 1f - pose.legBlend(hipL); val hR = 1f - pose.legBlend(hipR)
        val ha = 0.5f * (hL + hR)
        val bent = 1f - ha
        if (hL <= 0f && hR <= 0f && (bent <= 0f || !closeAndSoften)) return
        val data = mesh.vertexBuffer
        for (s in shaded.indices) faceNormal(s, gOld, 3 * s)
        val p = FloatArray(3 * n)
        for (i in readSet) { val o = i * stride; p[3*i] = data[o]; p[3*i+1] = data[o+1]; p[3*i+2] = data[o+2] }

        // 1. Back by 0.20.
        for (j in moved.indices) {
            val i = moved[j]
            p[3*i+2] -= 0.20f * weight[j] * (if (restSide[i] < 0f) hL else hR)
        }
        // Each side's share, joined toward the middle so the two sides meet at mixed hips.
        fun hs(i: Int): Float { val h = if (restSide[i] < 0f) hL else hR; return ha + (h - ha) * ramp(restAx[i], 0f, 0.8f) }
        if (closeAndSoften) for (j in movedMid.indices) { val i = movedMid[j]; p[3*i+2] -= 0.20f * hs(i) * weightMid[j] }
        if (closeAndSoften) {
            val o = 1f - ramp(pose.outwardDeg, 10f, 35f)
            val up = FloatArray(3)
            val back = pose.back
            if (back != null) back.groundUpInPelvis(up) else { val g = pose.ground; up[0] = g.upX; up[1] = g.upY; up[2] = g.upZ }
            val u = 1f - ramp(up[2], 0.2f, 0.7f)
            // 2. Close and round each cheek.
            val cl = FloatArray(cheek.size)
            for (j in cheek.indices) {
                val i = cheek[j]
                val h = if (restSide[i] < 0f) hL else hR
                cl[j] = (0.50f + 0.50f * u) * clStatic[j] * h * o
                val ax = restAx[i]; val y = restY[i]
                val xm = ax * (1f - 0.6f * cl[j])
                val t = (xm - 0.80f) / (if (xm < 0.80f) 0.78f else 0.70f)
                val v = (y + 0.10f) / (if (y > -0.10f) 1.5f else 1.25f)
                if (abs(v) < 1f) {
                    val across = if (abs(t) < 1f) (1f - t * t).pow(1.5f) else 0f
                    // Toward the middle, above the crack (W = 1 from rest y .4), the whole width rounds together.
                    val share = if (xm < 0.80f) { val wTop = ramp(y, -0.7f, 0.3f); (1f - wTop) * across * h + wTop * hs(i) } else across * h
                    if (share > 0f) p[3*i+2] -= 0.24f * share * (1f - v * v).pow(1.5f) * roundNz[j] * u
                }
            }
            // 3. Soften the fold, below a hip bend of 20.
            val lL = ((20f - hipL) / 8f).coerceIn(0f, 1f)
            val lR = ((20f - hipR) / 8f).coerceIn(0f, 1f)
            if (lL > 0f || lR > 0f) {
                val s12 = fold12
                if (captureFold || foldLive || s12 == null) {
                    // The 120 rounds, live: at 12/12 (L = 1) this is what is kept for every other pose.
                    val sNow = softenFold(p, lL, lR, data)
                    if (captureFold) fold12 = sNow
                } else {
                    // Kept from 12/12: along the surface's normal now, by each side's share.
                    val ref = FloatArray(3 * fold.size)
                    for (j in fold.indices) { val oo = fold[j] * stride + 3; ref[3*j] = data[oo]; ref[3*j+1] = data[oo+1]; ref[3*j+2] = data[oo+2] }
                    val nn = FloatArray(3 * fold.size)
                    for (j in fold.indices) foldNormal(j, p, nn, 3 * j, ref, 3 * j)
                    for (j in fold.indices) {
                        val i = fold[j]
                        val d = s12[j] * (if (restSide[i] < 0f) lL else lR)
                        p[3*i] += d * nn[3*j]; p[3*i+1] += d * nn[3*j+1]; p[3*i+2] += d * nn[3*j+2]
                    }
                }
            }
            // 4. Bent hips: the crack carries on above the anus as an open groove (both sides' average, so the middle
            // stays joined), in every pose.
            if (bent > 0f) for (j in groove.indices) { val i = groove[j]; p[3*i+2] += grooveW[j] * bent }
            // 2b. Bring the cheeks together.
            for (j in cheek.indices) { val i = cheek[j]; p[3*i] *= 1f - cl[j] }
        }
        for (i in reach) { val o = i * stride; data.put(o, p[3*i]); data.put(o+1, p[3*i+1]); data.put(o+2, p[3*i+2]) }

        val g = FloatArray(3)
        for (s in shaded.indices) {
            faceNormal(s, g, 0)
            val o = shaded[s] * stride + 3
            var nx = data[o]; var ny = data[o+1]; var nz = data[o+2]
            // Keep the skin's own shading; add only how much the surface's normal turned.
            val sign = if (gOld[3*s]*nx + gOld[3*s+1]*ny + gOld[3*s+2]*nz < 0f) -1f else 1f
            nx += sign * (g[0] - gOld[3*s]); ny += sign * (g[1] - gOld[3*s+1]); nz += sign * (g[2] - gOld[3*s+2])
            val l = sqrt(nx*nx + ny*ny + nz*nz).coerceAtLeast(1e-6f)
            data.put(o, nx / l); data.put(o+1, ny / l); data.put(o+2, nz / l)
        }
    }

    /**
     * Step 3 on positions [p]: 120 rounds of moving each fold vertex along its normal toward its neighbours' average,
     * the result held to shallow cuts inward (c tanh(s / c)), weighted, smoothed 12 times and laid along the normal it
     * had before the rounds. [lL], [lR]: each side's share, from its hip bend.
     */
    private fun softenFold(p: FloatArray, lL: Float, lR: Float, data: java.nio.FloatBuffer): FloatArray {
        val m = fold.size
        val wf = FloatArray(m) { foldStatic[it] * (if (restSide[fold[it]] < 0f) lL else lR) }
        val ref = FloatArray(3 * m)
        for (j in 0 until m) { val o = fold[j] * stride + 3; ref[3*j] = data[o]; ref[3*j+1] = data[o+1]; ref[3*j+2] = data[o+2] }
        val n0 = FloatArray(3 * m)
        val p0 = FloatArray(3 * m)
        for (j in 0 until m) {
            foldNormal(j, p, n0, 3 * j, ref, 3 * j)
            val i = fold[j]; p0[3*j] = p[3*i]; p0[3*j+1] = p[3*i+1]; p0[3*j+2] = p[3*i+2]
        }
        val nrm = FloatArray(3 * m)
        val step = FloatArray(m)
        val gain = FloatArray(m) { ramp(wf[it], 0f, 0.3f) }
        repeat(120) {
            for (j in 0 until m) {
                if (gain[j] <= 0f) { step[j] = 0f; continue }
                foldNormal(j, p, nrm, 3 * j, n0, 3 * j)
                val i = fold[j]
                var ax = 0f; var ay = 0f; var az = 0f
                val c = foldNbStart[j + 1] - foldNbStart[j]
                for (q in foldNbStart[j] until foldNbStart[j + 1]) { val v = foldNb[q]; ax += p[3*v]; ay += p[3*v+1]; az += p[3*v+2] }
                ax = ax / c - p[3*i]; ay = ay / c - p[3*i+1]; az = az / c - p[3*i+2]
                step[j] = 0.5f * (ax * nrm[3*j] + ay * nrm[3*j+1] + az * nrm[3*j+2]) * gain[j]
            }
            for (j in 0 until m) {
                if (step[j] == 0f) continue
                val i = fold[j]
                p[3*i] += step[j] * nrm[3*j]; p[3*i+1] += step[j] * nrm[3*j+1]; p[3*i+2] += step[j] * nrm[3*j+2]
            }
        }
        val s = FloatArray(m)
        for (j in 0 until m) {
            val i = fold[j]
            var d = (p[3*i] - p0[3*j]) * n0[3*j] + (p[3*i+1] - p0[3*j+1]) * n0[3*j+1] + (p[3*i+2] - p0[3*j+2]) * n0[3*j+2]
            if (d < 0f) { val c = 0.05f + 0.10f * ramp(restAx[i], 0.85f, 1.25f); d = c * tanh(d / c) }
            s[j] = d * wf[j]
        }
        val next = FloatArray(m)
        repeat(12) {
            for (j in 0 until m) {
                if (wf[j] <= 0f) { next[j] = s[j]; continue }
                var a = 0f
                val c = foldNbStart[j + 1] - foldNbStart[j]
                for (q in foldNbStart[j] until foldNbStart[j + 1]) { val k = foldSlot[foldNb[q]]; if (k >= 0) a += s[k] }
                next[j] = 0.5f * (s[j] + a / c)
            }
            next.copyInto(s)
        }
        for (j in 0 until m) {
            val i = fold[j]
            p[3*i] = p0[3*j] + s[j] * n0[3*j]; p[3*i+1] = p0[3*j+1] + s[j] * n0[3*j+1]; p[3*i+2] = p0[3*j+2] + s[j] * n0[3*j+2]
        }
        return s
    }

    /**
     * Step 3's offsets along the normal, as the 120 rounds gave them at 12/12 (outward 5, both shares 1), per fold
     * vertex; null until the builder has posed her there once ([captureFold]). Other poses add them by each side's share.
     */
    internal var fold12: FloatArray? = null
    /** Set by the builder while it poses her at 12/12 to keep [fold12]. */
    internal var captureFold = false

    companion object {
        /** Steps 2 and 3 (5.6's closing, rounding and fold softening); off only to measure the shape before them. */
        @Volatile internal var closeAndSoften = true
        /** Step 3 run live every time instead of from [fold12]; only to compare the two. */
        @Volatile internal var foldLive = false
    }
}
