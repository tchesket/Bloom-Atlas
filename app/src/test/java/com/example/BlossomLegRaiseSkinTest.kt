package com.example

import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.PelvisJoint
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The skin of a leg raised off the bed as she lies on her back ([VulvaDeformationState.leftLegRaise]). The leg is skinned
 * as it lies, then turned up about its hip by a share of the raise that spreads over her buttock and the back of her
 * thigh, so the skin there is not stretched across a narrow band. Measured against the same pose with the leg down.
 */
class BlossomLegRaiseSkinTest {
    /** Her legs on the bed, as the sliders can have them. */
    private val configs = listOf(
        "bent" to APP_DEFAULTS,
        "straight" to APP_DEFAULTS.copy(leftLegExtend = 1f, rightLegExtend = 1f),
        "apart" to APP_DEFAULTS.copy(leftLegSpread = 0.6f, rightLegSpread = 0.6f),
        "frog" to APP_DEFAULTS.copy(frogLegs = 1f)
    )
    private val raises = listOf(20f, 40f, 60f, 90f)

    /** The most the fold just outside her core at the back may sharpen (RMS, degrees), from 40 degrees of raise up. */
    private val LIP_BEND_MOST = 2.5
    /** Straight legs with her pelvis's joint on: the two squeeze the fold together (agreed with the reviewer). */
    private val LIP_BEND_MOST_STRAIGHT_JOINT = 2.8

    /** A pose measured: her legs as [config], the joint on or off, the left leg (or both, [both]) raised by [raise]. */
    private data class Case(val config: String, val joint: Boolean, val raise: Float, val both: Boolean) {
        val pose get() = "$config ${if (joint) "joint" else "flat"}"
        override fun toString() = "$pose ${if (both) "both legs" else "left leg"} $raise"
    }

    private fun VulvaDeformationState.joint(on: Boolean) = copy(vulvaRealism = vulvaRealism.copy(pelvisJoint = on))

    /** Her body skin as drawn (with her pelvis's joint where it is on, normals too), which of it is her legs', and the patch. */
    private class Shot(scene: VulvaAnatomySceneMesh, joint: Boolean) {
        /** A scene built for [s] alone. */
        constructor(s: VulvaDeformationState, joint: Boolean) : this(VulvaAnatomySceneMesh().also { it.update(s, includeLithotomyBody = true) }, joint)

        val n: Int
        val p: FloatArray
        val nr: FloatArray
        val raw: FloatArray
        val leg: BooleanArray
        val rest: FloatArray
        val tris: IntArray
        val patch: FloatArray
        val patchRest: FloatArray
        val seam: List<IntArray>
        val seamBary: List<FloatArray>
        val toes: FloatArray
        val nails: FloatArray

        init {
            val m = scene.blossomBodyMesh
            val st = DynamicGlMesh.FLOATS_PER_VERTEX
            n = m.vertexCount
            p = FloatArray(3 * n); nr = FloatArray(3 * n); raw = FloatArray(3 * n); rest = FloatArray(3 * n)
            val sup = scene.freeSupport
            for (v in 0 until n) {
                for (k in 0..2) { raw[3 * v + k] = m.vertexBuffer.get(v * st + k); nr[3 * v + k] = m.vertexBuffer.get(v * st + 3 + k) }
                rest[3 * v] = sup.restX(v); rest[3 * v + 1] = sup.restY(v); rest[3 * v + 2] = sup.restZ(v)
                val q = if (joint) PelvisJoint.onBack(raw[3 * v], raw[3 * v + 1], raw[3 * v + 2], rest[3 * v], rest[3 * v + 1], rest[3 * v + 2])
                    else floatArrayOf(raw[3 * v], raw[3 * v + 1], raw[3 * v + 2])
                q.copyInto(p, 3 * v)
                // The joint turns the normal with the point, as the shader does.
                if (joint) {
                    val a = PelvisJoint.angle(rest[3 * v], rest[3 * v + 1], rest[3 * v + 2], raw[3 * v + 1], raw[3 * v + 2])
                    val ny = nr[3 * v + 1]; val nz = nr[3 * v + 2]
                    nr[3 * v + 1] = kotlin.math.cos(a) * ny - kotlin.math.sin(a) * nz
                    nr[3 * v + 2] = kotlin.math.sin(a) * ny + kotlin.math.cos(a) * nz
                }
            }
            leg = BooleanArray(n)
            for (v in scene.blossomLegSkinCache.bodyVertIndices) leg[v] = true
            val ints = m.intIndexBuffer
            tris = IntArray(m.indexCount) { k -> if (m.usesIntIndices) ints!!.get(k) else m.indexBuffer.get(k).toInt() and 0xFFFF }
            val pm = scene.blossomVulvaPatchMesh; val pc = scene.blossomVulvaPatchCache
            patch = FloatArray(3 * pm.vertexCount) { pm.vertexBuffer.get(it / 3 * st + it % 3) }
            patchRest = FloatArray(3 * pc.count) { i -> when (i % 3) { 0 -> pc.baseX[i / 3]; 1 -> pc.baseY[i / 3]; else -> pc.baseZ[i / 3] } }
            seam = (0 until pc.count).filter { pc.hasSeamMatch[it] }.map { intArrayOf(it, pc.seamTriA[it], pc.seamTriB[it], pc.seamTriC[it]) }
            seamBary = (0 until pc.count).filter { pc.hasSeamMatch[it] }.map { floatArrayOf(pc.seamBaryA[it], pc.seamBaryB[it], pc.seamBaryC[it]) }
            toes = FloatArray(6 * scene.blossomToesMesh.vertexCount) { scene.blossomToesMesh.vertexBuffer.get(it / 6 * st + it % 6) }
            nails = FloatArray(6 * scene.blossomNailsMesh.vertexCount) { scene.blossomNailsMesh.vertexBuffer.get(it / 6 * st + it % 6) }
        }

        fun volume(): Double {
            var vol = 0.0
            val oy = BlossomSdfBodyBuilder.PATCH_CENTER_Y.toDouble()
            for (f in 0 until tris.size / 3) {
                val a = 3 * tris[3 * f]; val b = 3 * tris[3 * f + 1]; val c = 3 * tris[3 * f + 2]
                val ax = p[a].toDouble(); val ay = p[a + 1] - oy; val az = p[a + 2].toDouble()
                val bx = p[b].toDouble(); val by = p[b + 1] - oy; val bz = p[b + 2].toDouble()
                val cx = p[c].toDouble(); val cy = p[c + 1] - oy; val cz = p[c + 2].toDouble()
                vol += (ax * (by * cz - bz * cy) - ay * (bx * cz - bz * cx) + az * (bx * cy - by * cx)) / 6.0
            }
            return vol
        }

        fun faceN(f: Int): FloatArray? {
            val a = 3 * tris[3 * f]; val b = 3 * tris[3 * f + 1]; val c = 3 * tris[3 * f + 2]
            val ux = p[b] - p[a]; val uy = p[b + 1] - p[a + 1]; val uz = p[b + 2] - p[a + 2]
            val wx = p[c] - p[a]; val wy = p[c + 1] - p[a + 1]; val wz = p[c + 2] - p[a + 2]
            val x = uy * wz - uz * wy; val y = uz * wx - ux * wz; val z = ux * wy - uy * wx
            val l = sqrt(x * x + y * y + z * z)
            return if (l < 1e-12f) null else floatArrayOf(x / l, y / l, z / l)
        }

        fun dist(u: Int, w: Int) = sqrt((p[3 * u] - p[3 * w]).let { it * it } + (p[3 * u + 1] - p[3 * w + 1]).let { it * it } + (p[3 * u + 2] - p[3 * w + 2]).let { it * it })
    }

    /**
     * What the raise did to the skin: added volume, stretch (99th percentile and worst), sharp edges, flipped faces,
     * lowest point; and how sharply it folds just outside her core at the back ([lipBend], degrees, RMS of the fold
     * added), sharp edges at the back, sharp hills at the front, and faces inside out against the turned skin's own
     * normals (and with the leg down).
     */
    private class Change(
        val volume: Double, val p99: Float, val worst: Float, val sharp: Int, val flips: Int, val flipsDown: Int, val lowest: Float, val lowestDown: Float,
        val lipBend: Double, val backSharp: Int, val frontHills: Int, val turnedFlips: Int, val turnedFlipsDown: Int
    ) {
        override fun toString() = "vol %+.2f p99 %.2f worst %.2f sharp %d (back %d, front hills %d) flips %d/%d turned-flips %d/%d lip %.2f".format(
            volume, p99, worst, sharp, backSharp, frontHills, flips, flipsDown, turnedFlips, turnedFlipsDown, lipBend)
    }

    /** Faces of her legs inside out against the normals of the skin as it is (each point's: its faces', by area). */
    private fun turnedFlips(sh: Shot): Int {
        val acc = FloatArray(3 * sh.n)
        for (f in 0 until sh.tris.size / 3) {
            val a = 3 * sh.tris[3 * f]; val b = 3 * sh.tris[3 * f + 1]; val c = 3 * sh.tris[3 * f + 2]
            val ux = sh.p[b] - sh.p[a]; val uy = sh.p[b + 1] - sh.p[a + 1]; val uz = sh.p[b + 2] - sh.p[a + 2]
            val wx = sh.p[c] - sh.p[a]; val wy = sh.p[c + 1] - sh.p[a + 1]; val wz = sh.p[c + 2] - sh.p[a + 2]
            val nx = uy * wz - uz * wy; val ny = uz * wx - ux * wz; val nz = ux * wy - uy * wx
            for (v in intArrayOf(a, b, c)) { acc[v] += nx; acc[v + 1] += ny; acc[v + 2] += nz }
        }
        var count = 0
        for (f in 0 until sh.tris.size / 3) {
            val vs = IntArray(3) { sh.tris[3 * f + it] }
            if (vs.none { sh.leg[it] }) continue
            val fn = sh.faceN(f) ?: continue
            var d = 0f
            for (v in vs) for (k in 0..2) d += fn[k] * acc[3 * v + k]
            if (d < 0f) count++
        }
        return count
    }

    private fun change(down: Shot, up: Shot): Change {
        val edges = HashMap<Long, IntArray>()
        for (f in 0 until down.tris.size / 3) for (k in 0..2) {
            val u = down.tris[3 * f + k]; val w = down.tris[3 * f + (k + 1) % 3]
            if (!down.leg[u] && !down.leg[w]) continue
            val key = min(u, w).toLong() * 10000000L + max(u, w)
            val cur = edges[key]
            if (cur == null) edges[key] = intArrayOf(f, -1, u, w) else if (cur[1] < 0) cur[1] = f
        }
        fun angle(sh: Shot, e: IntArray): Double? {
            if (e[1] < 0) return null
            val a = sh.faceN(e[0]) ?: return null
            val b = sh.faceN(e[1]) ?: return null
            return Math.toDegrees(acos((a[0] * b[0] + a[1] * b[1] + a[2] * b[2]).coerceIn(-1f, 1f)).toDouble())
        }
        val ratios = ArrayList<Float>()
        var sharp = 0; var backSharp = 0; var frontHills = 0
        var lipSum = 0.0; var lipCount = 0
        for (e in edges.values) {
            val l0 = down.dist(e[2], e[3])
            if (l0 < 1e-4f) continue
            ratios.add(up.dist(e[2], e[3]) / l0)
            val a0 = angle(down, e) ?: continue
            val a1 = angle(up, e) ?: continue
            // Where the edge rests: behind her (below her hips' axis) or in front.
            val mz = 0.5f * (up.rest[3 * e[2] + 2] + up.rest[3 * e[3] + 2])
            val back = mz < -0.2f
            if (a0 <= 100.0 && a1 > 70.0 && a1 - a0 > 30.0) {
                sharp++
                if (back) backSharp++ else if (hill(up, e)) frontHills++
            }
            // Just outside her core, at the back: how much sharper the fold is than with the leg down.
            if (back && listOf(e[2], e[3]).all {
                    val c = BlossomSdfBodyBuilder.evaluateV64RefinedCoreSignedDist(abs(up.rest[3 * it]), up.rest[3 * it + 1], up.rest[3 * it + 2])
                    c > 0f && c <= 0.3f
                }) {
                val added = max(0.0, a1 - a0)
                lipSum += added * added; lipCount++
            }
        }
        ratios.sort()
        fun flips(sh: Shot): Int {
            var count = 0
            for (f in 0 until sh.tris.size / 3) {
                val vs = IntArray(3) { sh.tris[3 * f + it] }
                if (vs.none { sh.leg[it] }) continue
                val fn = sh.faceN(f) ?: continue
                var d = 0f
                for (v in vs) for (k in 0..2) d += fn[k] * sh.nr[3 * v + k]
                if (d < 0f) count++
            }
            return count
        }
        var low0 = Float.MAX_VALUE; var low1 = Float.MAX_VALUE
        for (v in 0 until up.n) if (up.leg[v]) { low0 = min(low0, down.p[3 * v + 2]); low1 = min(low1, up.p[3 * v + 2]) }
        return Change(up.volume() - down.volume(), ratios[(ratios.size * 0.99).toInt()], ratios.last(), sharp, flips(up), flips(down), low1, low0,
            if (lipCount > 0) sqrt(lipSum / lipCount) else 0.0, backSharp, frontHills, turnedFlips(up), turnedFlips(down))
    }

    /** Whether edge [e] (faces e[0], e[1]; ends e[2], e[3]) bulges out (a hill) rather than in (a valley). */
    private fun hill(sh: Shot, e: IntArray): Boolean {
        val n = sh.faceN(e[0]) ?: return false
        val o = (0..2).map { sh.tris[3 * e[1] + it] }.first { it != e[2] && it != e[3] }
        val u = e[2]
        return n[0] * (sh.p[3 * o] - sh.p[3 * u]) + n[1] * (sh.p[3 * o + 1] - sh.p[3 * u + 1]) + n[2] * (sh.p[3 * o + 2] - sh.p[3 * u + 2]) < 0f
    }

    @Suppress("UNCHECKED_CAST")
    private val changes: Map<Case, Change>
        get() = (measured as Map<Case, Change>?) ?: measure().also { measured = it }

    private companion object {
        /** Every pose measured once for all the tests here. */
        var measured: Map<*, *>? = null
    }

    /** Every pose, flat and with her pelvis's joint on, with the left leg raised and with both. */
    private fun measure(): Map<Case, Change> {
        val out = LinkedHashMap<Case, Change>()
        for ((name, s0) in configs) for (joint in listOf(false, true)) {
            val s = s0.joint(joint)
            val down = Shot(s, joint)
            for (both in listOf(false, true)) for (r in raises)
                out[Case(name, joint, r, both)] = change(down, Shot(if (both) s.copy(leftLegRaise = r, rightLegRaise = r) else s.copy(leftLegRaise = r), joint))
        }
        for ((k, c) in out) println("$k: $c")
        return out
    }

    /** How far patch point [j] of the seam lies from the point of her skin it is sewn to. */
    private fun seamGap(sh: Shot, j: Int): Float {
        val (i, a, b, c) = sh.seam[j].let { listOf(it[0], it[1], it[2], it[3]) }
        val w = sh.seamBary[j]
        var d = 0f
        for (k in 0..2) { val t = w[0] * sh.raw[3 * a + k] + w[1] * sh.raw[3 * b + k] + w[2] * sh.raw[3 * c + k] - sh.patch[3 * i + k]; d += t * t }
        return sqrt(d)
    }

    private fun inCore(x: Float, y: Float, z: Float) = BlossomSdfBodyBuilder.evaluateV64RefinedCoreSignedDist(abs(x), y, z) <= 0f

    /** Today's raise (the leg turned as one piece), as measured before this layer: worst-case stretch and sharp edges. */
    private val today = mapOf(
        "bent flat" to Triple(floatArrayOf(2.28f, 3.09f), floatArrayOf(3.83f, 6.16f), intArrayOf(0, 0, 2, 5)),
        "bent joint" to Triple(floatArrayOf(2.46f, 3.37f), floatArrayOf(4.11f, 6.15f), intArrayOf(0, 0, 2, 8)),
        "straight flat" to Triple(floatArrayOf(2.48f, 3.54f), floatArrayOf(6.01f, 9.39f), intArrayOf(0, 1, 2, 3)),
        "straight joint" to Triple(floatArrayOf(2.76f, 3.97f), floatArrayOf(9.48f, 13.15f), intArrayOf(0, 0, 1, 4)),
        "apart flat" to Triple(floatArrayOf(2.20f, 2.99f), floatArrayOf(3.45f, 5.48f), intArrayOf(0, 0, 2, 6)),
        "apart joint" to Triple(floatArrayOf(2.35f, 3.22f), floatArrayOf(3.99f, 5.83f), intArrayOf(0, 0, 1, 7)),
        "frog flat" to Triple(floatArrayOf(2.22f, 3.12f), floatArrayOf(4.64f, 6.54f), intArrayOf(0, 8, 13, 14)),
        "frog joint" to Triple(floatArrayOf(2.33f, 3.27f), floatArrayOf(4.86f, 6.54f), intArrayOf(0, 9, 43, 59))
    )

    /** Below [LegRaise.NONE] the leg lies on the bed: nothing of hers is touched. */
    @Test
    fun aLegDownLeavesEveryPointAsItWas() {
        for ((name, s) in configs) {
            val a = Shot(s, false)
            val b = Shot(s.copy(leftLegRaise = 5e-4f, rightLegRaise = 5e-4f), false)
            for ((what, x, y) in listOf(Triple("skin", a.raw, b.raw), Triple("normals", a.nr, b.nr), Triple("patch", a.patch, b.patch),
                Triple("toes", a.toes, b.toes), Triple("nails", a.nails, b.nails)))
                for (i in x.indices) assertEquals("$name $what $i", x[i], y[i], 0f)
        }
    }

    /**
     * Her protected core and the patch over it do not move, and the patch stays sewn to the skin around it: against the
     * same pose with the leg (or legs) barely raised, which is itself no more than 0.001 from the leg down anywhere on the
     * patch. Patch points over her core sewn to skin outside it move with that skin, and only with it.
     */
    @Test
    fun theProtectedCoreAndPatchSeamStay() {
        val fails = ArrayList<String>()
        for ((name, s0) in configs) for (joint in listOf(false, true)) {
            val s = s0.joint(joint)
            val lying = Shot(s, false)
            for (both in listOf(false, true)) {
                fun raised(r: Float) = if (both) s.copy(leftLegRaise = r, rightLegRaise = r) else s.copy(leftLegRaise = r)
                val label = "$name ${if (joint) "joint" else "flat"} ${if (both) "both legs" else "left leg"}"
                val down = Shot(raised(2e-3f), false)
                // No jump at the very start: with the legs exactly at rest the body is built down its own path.
                var jump = 0f
                for (i in lying.patch.indices) jump = max(jump, abs(lying.patch[i] - down.patch[i]))
                if (jump > 0.001f) fails.add("$label: 0 -> 0.002 degrees moves the patch by $jump")
                for (r in raises) {
                    val up = Shot(raised(r), false)
                    for (v in 0 until up.n) {
                        if (!inCore(up.rest[3 * v], up.rest[3 * v + 1], up.rest[3 * v + 2])) continue
                        for (k in 0..2) if (down.raw[3 * v + k] != up.raw[3 * v + k]) { fails.add("$label $r: core skin $v moved"); break }
                    }
                    val sewnTo = HashMap<Int, Int>()
                    for (j in up.seam.indices) sewnTo[up.seam[j][0]] = j
                    var furthest = 0f
                    for (i in 0 until up.patchRest.size / 3) {
                        if (!inCore(up.patchRest[3 * i], up.patchRest[3 * i + 1], up.patchRest[3 * i + 2])) continue
                        val j = sewnTo[i]
                        if (j == null) {
                            for (k in 0..2) if (down.patch[3 * i + k] != up.patch[3 * i + k]) { fails.add("$label $r: core patch $i (not sewn) moved"); break }
                            continue
                        }
                        // Sewn: it moves as its skin triangle does, to within 0.002.
                        val t = up.seam[j]; val w = up.seamBary[j]
                        var off = 0f; var move = 0f
                        for (k in 0..2) {
                            val skin = w[0] * (up.raw[3 * t[1] + k] - down.raw[3 * t[1] + k]) + w[1] * (up.raw[3 * t[2] + k] - down.raw[3 * t[2] + k]) +
                                w[2] * (up.raw[3 * t[3] + k] - down.raw[3 * t[3] + k])
                            val d = up.patch[3 * i + k] - down.patch[3 * i + k]
                            off += (d - skin) * (d - skin); move += d * d
                        }
                        furthest = max(furthest, sqrt(move))
                        if (sqrt(off) > 0.002f) fails.add("$label $r: core patch $i (sewn) moved %.4f apart from its skin".format(sqrt(off)))
                    }
                    if (r == 90f) println("$label 90: the furthest a sewn patch point over her core moves is %.4f".format(furthest))
                    var worst = 0f
                    for (j in up.seam.indices) worst = max(worst, seamGap(up, j) - seamGap(down, j))
                    if (worst >= 0.002f) fails.add("$label $r: the patch seam opened by $worst")
                }
            }
        }
        assertTrue(fails.take(40).joinToString("\n"), fails.isEmpty())
    }

    /**
     * The app keeps one scene and updates it as the slider moves: raised to 90 degrees in steps and lowered again, the
     * patch stays sewn on at every step, and at 0 every point of the patch and her skin is back exactly where it began.
     */
    @Test
    fun oneSceneRaisedAndLoweredInStepsComesBackExactly() {
        val fails = ArrayList<String>()
        val runs = configs.take(2).flatMap { (name, s0) -> listOf(false, true).flatMap { joint -> listOf(false, true).map { both -> Triple("$name ${if (joint) "joint" else "flat"} ${if (both) "both legs" else "left leg"}", s0.joint(joint), both) } } } +
            Triple("bent flat left leg, Full Front Thigh off", APP_DEFAULTS.copy(betaRealismFullFrontThigh = false), false)
        for ((label, s, both) in runs) {
            fun raised(r: Float) = if (both) s.copy(leftLegRaise = r, rightLegRaise = r) else s.copy(leftLegRaise = r)
            val scene = VulvaAnatomySceneMesh().also { it.update(raised(0f), includeLithotomyBody = true) }
            val start = Shot(scene, false)
            var worst = 0f; var worstAt = 0f
            for (r in (1..10).map { 9f * it } + (9 downTo 0).map { 9f * it }) {
                scene.update(raised(r), includeLithotomyBody = true)
                val sh = Shot(scene, false)
                for (j in sh.seam.indices) { val g = seamGap(sh, j) - seamGap(start, j); if (g > worst) { worst = g; worstAt = r } }
            }
            if (worst >= 0.002f) fails.add("$label: the seam opened by $worst (at $worstAt degrees)")
            val end = Shot(scene, false)
            for ((what, a, b) in listOf(Triple("patch", start.patch, end.patch), Triple("skin", start.raw, end.raw))) {
                var off = 0f; var at = -1
                for (i in a.indices) { val d = abs(a[i] - b[i]); if (d > off) { off = d; at = i / 3 } }
                if (off > 0f) fails.add("$label: back at 0 the $what is off by $off (point $at)")
            }
        }
        assertTrue(fails.joinToString("\n"), fails.isEmpty())
    }

    /**
     * Touching her while a leg is raised rebuilds the patch with no change to her legs: it is turned again and stays
     * sewn on, as in a scene built for that state from the start. With Full Front Thigh on and off.
     */
    @Test
    fun aTouchWhileTheLegIsRaisedKeepsThePatchSewnOn() {
        val fails = ArrayList<String>()
        for (fft in listOf(true, false)) {
            val raised = APP_DEFAULTS.copy(betaRealismFullFrontThigh = fft, leftLegRaise = 90f)
            val touched = raised.copy(leftOuter = raised.leftOuter + 0.3f)
            val scene = VulvaAnatomySceneMesh().also { it.update(raised, includeLithotomyBody = true) }
            scene.update(touched, includeLithotomyBody = true)
            val reused = Shot(scene, false)
            val fresh = Shot(touched, false)
            var worst = 0f; var off = 0f
            for (j in reused.seam.indices) worst = max(worst, seamGap(reused, j) - seamGap(fresh, j))
            for (i in reused.patch.indices) off = max(off, abs(reused.patch[i] - fresh.patch[i]))
            val label = "Full Front Thigh ${if (fft) "on" else "off"}"
            if (worst >= 0.002f) fails.add("$label: the seam opened by $worst against a fresh scene")
            if (off > 0.002f) fails.add("$label: the patch is off by $off against a fresh scene")
        }
        assertTrue(fails.joinToString("\n"), fails.isEmpty())
    }

    /** Turned up, her thigh and buttock keep about their size. */
    @Test
    fun aRaisedLegAddsLittleVolume() {
        val fails = ArrayList<String>()
        for ((key, c) in changes) {
            // Each raised leg keeps within its own limit.
            val one = when (key.raise) { 90f -> if (key.config == "straight") 1.2 else 1.0; 20f -> 0.55; else -> continue }
            val most = if (key.both) 2 * one else one
            if (c.volume > most) fails.add("$key: +%.2f (at most +%.2f)".format(c.volume, most))
        }
        assertTrue(fails.joinToString("\n"), fails.isEmpty())
    }

    /** The skin is stretched less than when the leg turned as one piece: at the 99th percentile and at its worst. */
    @Test
    fun theSkinStretchesLessThanToday() {
        val fails = ArrayList<String>()
        for ((key, c) in changes) {
            val i = when (key.raise) { 60f -> 0; 90f -> 1; else -> continue }
            // With both legs raised, each side against the one leg's.
            val was = today.getValue(key.pose)
            if (c.p99 >= was.first[i]) fails.add("$key: 99th percentile %.2f (today %.2f)".format(c.p99, was.first[i]))
            if (c.worst >= was.second[i]) fails.add("$key: worst %.2f (today %.2f)".format(c.worst, was.second[i]))
        }
        assertTrue(fails.joinToString("\n"), fails.isEmpty())
    }

    /** No more sharp edges than today, no face turned inside out, and nothing pushed below where it lay. */
    @Test
    fun noSharpEdgesFlipsOrSkinBelowTheBed() {
        val fails = ArrayList<String>()
        for ((key, c) in changes) {
            val i = raises.indexOf(key.raise)
            val most = today.getValue(key.pose).third[i] * (if (key.both) 2 else 1)
            if (c.sharp > most) fails.add("$key: ${c.sharp} sharp edges (today $most)")
            if (c.flips > c.flipsDown) fails.add("$key: ${c.flips} faces inside out (${c.flipsDown} with the leg down)")
            if (c.lowest < min(c.lowestDown, BlossomBodyBuilder.MATTRESS_TOP_Z) - 0.005f) fails.add("$key: down to ${c.lowest} (was ${c.lowestDown})")
        }
        assertTrue(fails.joinToString("\n"), fails.isEmpty())
    }

    /**
     * No sharp edge at the back; at the front of her hip a soft valley is natural, a sharp hill is not. No face is inside
     * out against the turned skin's own normals, and the fold just outside her core at the back stays soft.
     */
    @Test
    fun noLipOrHardEdgesAroundHerHip() {
        val fails = ArrayList<String>()
        for ((key, c) in changes) {
            if (c.backSharp > 0) fails.add("$key: ${c.backSharp} sharp edges at the back")
            if (c.frontHills > 0) fails.add("$key: ${c.frontHills} sharp hills at the front")
            if (c.turnedFlips > c.turnedFlipsDown) fails.add("$key: ${c.turnedFlips} faces inside out against the turned skin (${c.turnedFlipsDown} with the leg down)")
            val most = if (key.pose == "straight joint") LIP_BEND_MOST_STRAIGHT_JOINT else LIP_BEND_MOST
            if (key.raise >= 40f && c.lipBend > most) fails.add("$key: fold just outside the core %.2f degrees (at most %.1f)".format(c.lipBend, most))
        }
        assertTrue(fails.joinToString("\n"), fails.isEmpty())
    }

    /** One degree more moves no point much further than a rigid turn would. */
    @Test
    fun oneDegreeStepsMoveTheSkinSmoothly() {
        for ((name, s) in configs.take(2)) {
            val hip = BlossomLegIkRig.legsOf(s).left.hip
            for (r in listOf(0f, 20f, 44f, 70f, 89f)) {
                val a = Shot(s.copy(leftLegRaise = r), false)
                val b = Shot(s.copy(leftLegRaise = r + 1f), false)
                var worst = 0f
                for (v in 0 until a.n) if (a.leg[v]) {
                    var d = 0f; var h = 0f
                    for (k in 0..2) { val t = a.raw[3 * v + k] - b.raw[3 * v + k]; d += t * t }
                    h = (a.raw[3 * v] - hip.x).let { it * it } + (a.raw[3 * v + 1] - hip.y).let { it * it } + (a.raw[3 * v + 2] - hip.z).let { it * it }
                    worst = max(worst, sqrt(d) / sqrt(h).coerceAtLeast(0.3f))
                }
                // A rigid turn moves a point 0.0175 of its distance from the hip per degree.
                assertTrue("$name $r -> ${r + 1}: $worst", worst < 0.03f)
            }
        }
    }
}
