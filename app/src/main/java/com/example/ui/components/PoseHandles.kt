package com.example.ui.components

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/** What a dot in Pose mode moves. */
internal enum class PosePart { KNEE, FOOT, HAND, BACK }

/** One dot: [part] on [side] (-1 or +1 along x; 0 for her back). */
internal data class PoseHandle(val part: PosePart, val side: Float)

/**
 * Posing her by dragging ([PoseMode]): where each dot is on her as she is drawn ([point]), which one a finger hits
 * ([hit]), and the joint angles that put a dot under a finger ([drag]). A drag only ever turns the sliders' own
 * settings within their own ranges, and is solved with the rig she is drawn with, so the floor and joint rules hold.
 */
internal object PoseHandles {
    /** Closest (in screen heights) a dot needs to come to the finger. */
    private const val CLOSE = 0.0008f
    private const val ROUNDS = 8
    /** Most a joint turns in one round (degrees). */
    private const val ROUND_MAX = 15f
    /** Steps (degrees) tried to find how a joint moves the dot: larger ones where a floor rule holds it still. */
    private val PROBES = floatArrayOf(1f, 6f, 20f)
    private val WAYS = floatArrayOf(-1f, 1f)
    /** Below this movement (units along her per degree) a joint counts for little: keeps edge-on joints from racing. */
    private const val DAMPING = 0.01f
    /** Dots this close (pixels, as a share of the reach) are told apart by which is nearer the camera. */
    private const val TIE = 0.3f

    /** The dots to show: her knees and feet; with the alpha, off her back, also her hands and lower back. */
    fun available(s: VulvaDeformationState, alpha: Boolean): List<PoseHandle> =
        if (alpha && s.allFoursMode) LEGS + ARMS_AND_BACK else LEGS

    private val LEGS = listOf(PoseHandle(PosePart.KNEE, -1f), PoseHandle(PosePart.KNEE, 1f),
        PoseHandle(PosePart.FOOT, -1f), PoseHandle(PosePart.FOOT, 1f))
    private val ARMS_AND_BACK = listOf(PoseHandle(PosePart.HAND, -1f), PoseHandle(PosePart.HAND, 1f), PoseHandle(PosePart.BACK, 0f))

    /**
     * [s] with a free pose's ground filled in from [known] (the last one measured) while its own is not measured yet
     * ([FreeGroundHeights]): between two drawn frames her ground is where it was.
     */
    fun grounded(s: VulvaDeformationState, known: FreeLegPose?): VulvaDeformationState {
        val p = FreeLegPose.of(s) ?: return s
        if (p.position == FreePosition.ALL_FOURS) return s
        val from = if (isMeasured(p) || known == null || known.position != p.position) p else known
        return s.copy(freeLegPose = s.freeLegPose.copy(groundHeight = from.groundHeight, balance = from.balance))
    }

    /** Whether [p]'s ground has been measured. */
    fun isMeasured(p: FreeLegPose): Boolean = p.position == FreePosition.ALL_FOURS || p.groundHeight < FreeGroundHeights.FAR

    private fun legs(s: VulvaDeformationState): BlossomLegIkRig.LegPairIkSolution = BlossomLegIkRig.solveLegPairIk(
        leftSpread = s.leftLegSpread, rightSpread = s.rightLegSpread,
        leftKneeShift = s.leftKneeShift, rightKneeShift = s.rightKneeShift,
        leftTremor = s.leftLegTremor, rightTremor = s.rightLegTremor,
        leftFootPlanted = s.leftFootPlanted, rightFootPlanted = s.rightFootPlanted,
        useUpperThighPivot = s.betaRealismUpperThighPivot, useFullFrontThigh = s.betaRealismFullFrontThigh,
        leftExtend = s.leftLegExtend, rightExtend = s.rightLegExtend,
        toesTucked = s.toesTucked, allFoursMode = s.allFoursMode,
        frog = if (s.allFoursMode) 0f else s.frogLegs, freePose = FreeLegPose.of(s))

    /** Where [h] is on her as drawn, before the camera's own bends ([BlossomTouchHitResolver.posedProjector]). */
    fun point(h: PoseHandle, s: VulvaDeformationState): FloatArray {
        val free = FreeLegPose.of(s)
        val back = free?.back
        val out = FloatArray(3)
        when (h.part) {
            PosePart.KNEE, PosePart.FOOT -> {
                val pair = legs(s)
                val leg = if (h.side < 0f) pair.left else pair.right
                val p = if (h.part == PosePart.KNEE) leg.knee else leg.poseFoot.origin + leg.poseFoot.axisY * 0.5f
                if (back == null) { out[0] = p.x; out[1] = p.y; out[2] = p.z } else back.pelvis(p.x, p.y, p.z, out)
            }
            PosePart.HAND -> {
                val arm = free?.arm(h.side)
                val a = BlossomArmIkRig.solveAllFoursSupportArm(h.side, supportLevel = s.supportLevel, back = back, free = arm,
                    legs = if (arm != null) legs(s) else null, ground = free?.ground ?: Ground.ALL_FOURS,
                    offAllFours = free != null && free.position != FreePosition.ALL_FOURS)
                val p = a.wrist + a.poseHand.axisY * 0.5f
                if (back == null) { out[0] = p.x; out[1] = p.y; out[2] = p.z } else back.tip(p.x, p.y, p.z, out)
            }
            PosePart.BACK -> {
                val p = FreeBalance.trunkPoint(free ?: FreeLegPose(), back, 0f, BACK_Y, BACK_Z)
                out[0] = p.x; out[1] = p.y; out[2] = p.z
            }
        }
        return out
    }

    /** The small of her back, where she rests: the dot her back is dragged by. */
    private const val BACK_Y = 1.3f
    private const val BACK_Z = -1.35f

    /** Where [h] is on screen, or null behind the camera. */
    fun screen(h: PoseHandle, s: VulvaDeformationState, cam: VulvaCamera3D, aspect: Float): ProjectedScreenPoint? =
        BlossomTouchHitResolver.posedProjector(cam, aspect, s).projectUnclamped(point(h, s))

    /** The dot of [dots] (each with where it is) within [reachPx] of a finger at [x], [y] (pixels); of two there, the nearer to her front. */
    fun hit(dots: List<Pair<PoseHandle, ProjectedScreenPoint>>, x: Float, y: Float, w: Float, hPx: Float, reachPx: Float): PoseHandle? {
        fun far(p: ProjectedScreenPoint) = hypot(p.x * w - x, p.y * hPx - y)
        val near = dots.filter { far(it.second) <= reachPx }
        val best = near.minOfOrNull { far(it.second) } ?: return null
        return near.filter { far(it.second) <= best + TIE * reachPx }.minByOrNull { it.second.depth }?.first
    }

    /** One setting a drag may turn: its range, how readily it is used, and how much of it is a degree. */
    internal class Dial(val min: Float, val max: Float, val weight: Float, val degree: Float,
                       val get: (VulvaDeformationState) -> Float, val set: (VulvaDeformationState, Float) -> VulvaDeformationState)

    private fun free(min: Float, max: Float, weight: Float, get: (FreeLegPose) -> Float, set: (FreeLegPose, Float) -> FreeLegPose) =
        Dial(min, max, weight, 1f, { get(it.freeLegPose) }, { s, v -> s.copy(freeLegPose = set(s.freeLegPose, v)) })

    /** What dragging [h] turns; the first swings the whole limb. */
    internal fun dials(h: PoseHandle, s: VulvaDeformationState): List<Dial> {
        val side = h.side
        if (!s.allFoursMode) {
            // On her back: that position's own leg settings ([OnBackLegs]), a full range about as far as a joint turns.
            val foot = h.part == PosePart.FOOT
            val dials = listOf(
                Dial(OnBackLegs.APART_MIN, OnBackLegs.APART_MAX, if (foot) 0.5f else 1f, 1f / 45f,
                    { if (side < 0f) it.leftLegSpread else it.rightLegSpread },
                    { d, v -> if (side < 0f) d.copy(leftLegSpread = v) else d.copy(rightLegSpread = v) }),
                Dial(0f, 1f, if (foot) 1f else 0.5f, 1f / 60f,
                    { if (side < 0f) it.leftLegExtend else it.rightLegExtend },
                    { d, v ->
                        val legs = OnBackLegs(d.leftLegExtend, d.rightLegExtend, 0f, d.frogLegs).withLeg(side, v)
                        d.copy(leftLegExtend = legs.left, rightLegExtend = legs.right, frogLegs = legs.kneesOut)
                    })
            )
            return if (foot) dials.reversed() else dials
        }
        val pos = s.freeLegPose.position
        fun hip(w: Float) = free(pos.hipMin, pos.hipMax, w, { it.hipOf(side) }, { p, v -> p.withHip(side, v) })
        fun out(w: Float) = free(FreeLegPose.OUTWARD_MIN, FreeLegPose.OUTWARD_MAX, w, { it.outwardOf(side) }, { p, v -> p.withOutward(side, v) })
        fun arm(min: Float, max: Float, w: Float, get: (FreeArm) -> Float, set: (FreeArm, Float) -> FreeArm) =
            free(min, max, w, { get(it.arm(side) ?: FreeArm()) }, { p, v ->
                val a = set(p.arm(side) ?: FreeArm(), v)
                if (side < 0f) p.copy(leftArm = a) else p.copy(rightArm = a)
            })
        return when (h.part) {
            PosePart.KNEE -> listOf(hip(1f), out(1f))
            // Sitting, the floor decides her knee's bend.
            PosePart.FOOT -> if (pos == FreePosition.SITTING) listOf(hip(1f), out(0.5f)) else
                listOf(hip(0.5f), free(0f, FreeLegPose.KNEE_MAX, 1f, { it.kneeOf(side) }, { p, v -> p.withKnee(side, v) }), out(0.5f))
            PosePart.HAND -> listOf(
                arm(FreeArm.RAISE_MIN, FreeArm.RAISE_MAX, 1f, { it.raiseDeg }, { a, v -> a.copy(raiseDeg = v) }),
                arm(0f, FreeArm.OUT_MAX, 1f, { it.outDeg }, { a, v -> a.copy(outDeg = v) }),
                arm(0f, FreeArm.ELBOW_MAX, 0.8f, { it.elbowDeg }, { a, v -> a.copy(elbowDeg = v) }),
                arm(FreeArm.TURN_MIN, FreeArm.TURN_MAX, 0.3f, { it.turnDeg }, { a, v -> a.copy(turnDeg = v) }))
            PosePart.BACK -> listOf(
                free(FreeLegPose.ARCH_MIN, FreeLegPose.ARCH_MAX, 1f, { it.archDeg }, { p, v -> p.copy(archDeg = v) }),
                free(-FreeLegPose.LEAN_MAX, FreeLegPose.LEAN_MAX, 1f, { it.leanDeg }, { p, v -> p.copy(leanDeg = v) }),
                free(-FreeLegPose.TWIST_MAX, FreeLegPose.TWIST_MAX, 0.3f, { it.twistDeg }, { p, v -> p.copy(twistDeg = v) }))
        }
    }

    /**
     * [s0] with [h]'s joints turned so its dot comes to [target] on screen (0..1 each way), or as near as they reach:
     * damped least squares on where the dot is seen, each joint within its slider's range.
     */
    fun solve(h: PoseHandle, dials: List<Dial>, s0: VulvaDeformationState, projector: BlossomCameraProjector, aspect: Float, target: Offset): VulvaDeformationState {
        val n = dials.size
        var now = Seen.of(projector, h, s0) ?: return s0
        fun miss(p: ProjectedScreenPoint) = hypot((target.x - p.x) * aspect, target.y - p.y)
        val jx = FloatArray(n)
        val jy = FloatArray(n)
        val step = FloatArray(n)
        repeat(ROUNDS) {
            val missNow = miss(now.at)
            if (missNow < CLOSE) return now.state
            val ex = (target.x - now.at.x) * aspect
            val ey = target.y - now.at.y
            val damp = DAMPING * projector.projectRadiusY(1f, now.at.depth)
            for (i in 0 until n) slope(dials[i], i, now, projector, h, aspect, ex, ey, damp, jx, jy)
            step(dials, now.state, jx, jy, ex, ey, damp * damp, step)
            // Of the step, as much as brings the dot nearer.
            var share = 1f
            var next: Seen? = null
            while (next == null && share > 0.02f) {
                var t = now.state
                for (i in 0 until n) {
                    val d = dials[i]
                    if (step[i] == 0f) continue
                    val v = d.get(t)
                    val to = (v + share * step[i] * d.degree).coerceIn(d.min, d.max)
                    t = d.set(t, to)
                }
                next = Seen.of(projector, h, t)?.takeIf { miss(it.at) < missNow }
                share *= 0.5f
            }
            now = next ?: return now.state
        }
        return now.state
    }

    /** A pose and where its dot is on screen. */
    private class Seen(val state: VulvaDeformationState, val at: ProjectedScreenPoint) {
        companion object {
            fun of(projector: BlossomCameraProjector, h: PoseHandle, s: VulvaDeformationState): Seen? =
                projector.projectUnclamped(point(h, s))?.let { Seen(s, it) }
        }
    }

    /**
     * How the dot moves on screen a degree of dial [i] ([jx], [jy]). Where a small turn hardly moves it (a straight leg
     * about to bend, a joint held by the floor) larger turns are tried, each way by itself: the way that brings the dot
     * nearer the finger counts.
     */
    private fun slope(d: Dial, i: Int, now: Seen, projector: BlossomCameraProjector, h: PoseHandle, aspect: Float,
                      ex: Float, ey: Float, enough: Float, jx: FloatArray, jy: FloatArray) {
        val v = d.get(now.state)
        jx[i] = 0f; jy[i] = 0f
        var best = 0f
        for (probe in PROBES) {
            for (way in WAYS) {
                val to = (v + way * probe * d.degree).coerceIn(d.min, d.max)
                val turn = (to - v) / d.degree
                if (abs(turn) < 0.5f * probe) continue
                val q = Seen.of(projector, h, d.set(now.state, to)) ?: continue
                val x = (q.at.x - now.at.x) * aspect / turn
                val y = (q.at.y - now.at.y) / turn
                // Toward the finger when turned this way: the more, the better.
                val gain = way * (x * ex + y * ey)
                if (gain > best) { best = gain; jx[i] = x; jy[i] = y }
            }
            if (hypot(jx[i], jy[i]) >= enough) return
        }
    }

    /** The step (degrees) of each dial toward an error ([ex], [ey]); a dial at its range's end that would leave it stays out. */
    private fun step(dials: List<Dial>, s: VulvaDeformationState, jx: FloatArray, jy: FloatArray, ex: Float, ey: Float, damp2: Float, step: FloatArray) {
        val n = dials.size
        val used = BooleanArray(n) { true }
        for (pass in 0..n) {
            var a = damp2; var b = 0f; var c = damp2
            for (i in 0 until n) if (used[i]) {
                val w = dials[i].weight * dials[i].weight
                a += w * jx[i] * jx[i]; b += w * jx[i] * jy[i]; c += w * jy[i] * jy[i]
            }
            val det = (a * c - b * b).coerceAtLeast(1e-20f)
            val ux = (c * ex - b * ey) / det
            val uy = (a * ey - b * ex) / det
            var again = false
            for (i in 0 until n) {
                step[i] = 0f
                if (!used[i]) continue
                val w = dials[i].weight * dials[i].weight
                step[i] = w * (jx[i] * ux + jy[i] * uy)
                val v = dials[i].get(s)
                val edge = 1e-3f * dials[i].degree
                if ((step[i] > 0f && v >= dials[i].max - edge) || (step[i] < 0f && v <= dials[i].min + edge)) {
                    used[i] = false; again = true
                    step[i] = 0f
                }
            }
            if (!again) break
        }
        val most = step.maxOf { abs(it) }
        if (most > ROUND_MAX) for (i in 0 until n) step[i] *= ROUND_MAX / most
    }

    /** The free arm whose hand is nearest where [side]'s hand is planted: taken off the table it starts from there. */
    fun armFromTable(side: Float, s: VulvaDeformationState): FreeArm {
        val h = PoseHandle(PosePart.HAND, side)
        val planted = point(h, s)
        fun off(a: FreeArm): Float {
            val p = point(h, s.copy(freeLegPose = if (side < 0f) s.freeLegPose.copy(leftArm = a) else s.freeLegPose.copy(rightArm = a)))
            val x = p[0] - planted[0]; val y = p[1] - planted[1]; val z = p[2] - planted[2]
            return x * x + y * y + z * z
        }
        var best = FreeArm(90f, 10f, 10f)
        var least = off(best)
        var by = 24f
        while (by > 1f) {
            var better = false
            for (i in 0..2) for (way in WAYS) {
                val d = way * by
                val a = best.copy(raiseDeg = best.raiseDeg + if (i == 0) d else 0f, outDeg = best.outDeg + if (i == 1) d else 0f,
                    elbowDeg = best.elbowDeg + if (i == 2) d else 0f)
                val o = off(a)
                if (o < least) { best = a; least = o; better = true }
            }
            if (!better) by *= 0.5f
        }
        return best
    }

    /** [s] with [from]'s limb copied onto her other side; [s] itself for her back. */
    fun mirrored(from: PoseHandle, s: VulvaDeformationState): VulvaDeformationState {
        val a = from.side
        if (from.part == PosePart.BACK) return s
        if (!s.allFoursMode) {
            val spread = if (a < 0f) s.leftLegSpread else s.rightLegSpread
            val extend = if (a < 0f) s.leftLegExtend else s.rightLegExtend
            return s.copy(leftLegSpread = spread, rightLegSpread = spread, leftLegExtend = extend, rightLegExtend = extend)
        }
        val p = s.freeLegPose
        if (from.part == PosePart.HAND) {
            // The palm turns the other way about on her other hand ([FreePosition.HANG_PALM]); the rest is inward and out.
            val m = p.arm(a)?.let { it.copy(palmDeg = -it.palmDeg) }
            return s.copy(freeLegPose = if (a < 0f) p.copy(rightArm = m) else p.copy(leftArm = m))
        }
        return s.copy(freeLegPose = p.copy(leftHipDeg = p.hipOf(a), rightHipDeg = p.hipOf(a), outwardDeg = p.outwardOf(a), kneeDeg = p.kneeOf(a),
            outwardSplitDeg = 0f, kneeSplitDeg = 0f))
    }

}

/**
 * One dot held by a finger. It keeps the joint angles that bring the dot to the finger ([aim]) and turns her toward them
 * ([approach]) no faster than a limb swings, so a limb that has to come round another way never jumps there. Only its own
 * limb's angles are kept: two dots can be held at once.
 */
internal class PoseGrab(val handle: PoseHandle, start: VulvaDeformationState) {
    private val from: VulvaDeformationState = if (handle.part == PosePart.HAND && start.freeLegPose.arm(handle.side) == null) {
        val a = PoseHandles.armFromTable(handle.side, start)
        val p = start.freeLegPose
        start.copy(freeLegPose = if (handle.side < 0f) p.copy(leftArm = a) else p.copy(rightArm = a))
    } else start
    private val dials = PoseHandles.dials(handle, from)
    private val goal = FloatArray(dials.size) { dials[it].get(from) }
    private val now = goal.copyOf()
    /** Its joints as they were taken hold of. */
    private val held = goal.copyOf()
    private var triedAt: Offset? = null

    private fun with(s: VulvaDeformationState, values: FloatArray): VulvaDeformationState {
        var t = s
        for (i in dials.indices) t = dials[i].set(t, values[i])
        return t
    }

    /** Aims for the finger at [target] on screen (0..1 each way), her other joints as in [live]. */
    fun aim(live: VulvaDeformationState, cam: VulvaCamera3D, aspect: Float, target: Offset) {
        val projector = BlossomTouchHitResolver.posedProjector(cam, aspect, live)
        fun miss(s: VulvaDeformationState): Float = projector.projectUnclamped(PoseHandles.point(handle, s))
            ?.let { hypot((target.x - it.x) * aspect, target.y - it.y) } ?: Float.MAX_VALUE
        var best = PoseHandles.solve(handle, dials, with(live, goal), projector, aspect, target)
        var left = miss(best)
        val tried = triedAt
        if (left > STUCK && (tried == null || hypot((target.x - tried.x) * aspect, target.y - tried.y) > STUCK)) {
            // As near as it comes this way: another way round may reach the finger. The whole limb swung through its
            // range, its other joints as they are or as they were taken hold of, and a spread of poses over all its
            // joints; the nearest few are tried.
            triedAt = target
            val d = dials[0]
            val ways = ArrayList<Pair<Float, VulvaDeformationState>>(2 * STARTS + 2 + SPREAD)
            for (k in 0..STARTS) for (base in listOf(best, with(live, held))) {
                val s = d.set(base, d.min + (d.max - d.min) * k / STARTS)
                ways.add(miss(s) to s)
            }
            for (k in 1..SPREAD) {
                var s = live
                for (i in dials.indices) s = dials[i].set(s, dials[i].min + (dials[i].max - dials[i].min) * spread(k, BASES[i]))
                ways.add(miss(s) to s)
            }
            ways.sortBy { it.first }
            for (k in 0 until TRIES) {
                val s = PoseHandles.solve(handle, dials, ways[k].second, projector, aspect, target)
                val m = miss(s)
                if (m < 0.6f * left && left - m > 0.5f * STUCK) { best = s; left = m }
            }
        }
        for (i in dials.indices) goal[i] = dials[i].get(best)
    }

    /** Whether she is where the finger wants her. */
    val arrived: Boolean get() = goal.contentEquals(now)

    /**
     * [live] with this limb turned toward the finger, no joint by more than [mostDeg] and its dot no farther than a limb
     * swung that much takes it: where the floor carries a leg a long way for a small turn, it goes over in several frames.
     */
    fun approach(live: VulvaDeformationState, mostDeg: Float): VulvaDeformationState {
        val before = now.copyOf()
        val start = PoseHandles.point(handle, with(live, before))
        var share = 1f
        while (true) {
            for (i in dials.indices) {
                val most = mostDeg * dials[i].degree
                now[i] = before[i] + share * (goal[i] - before[i]).coerceIn(-most, most)
                if (abs(goal[i] - now[i]) < 1e-3f * dials[i].degree) now[i] = goal[i]
            }
            val s = with(live, now)
            val p = PoseHandles.point(handle, s)
            val x = p[0] - start[0]; val y = p[1] - start[1]; val z = p[2] - start[2]
            if (share < 0.1f || sqrt(x * x + y * y + z * z) <= LIMB * mostDeg) return s
            share *= 0.5f
        }
    }

    companion object {
        /** A dot left this far (screen heights) from the finger looks for another way there. */
        private const val STUCK = 0.02f
        private const val STARTS = 6
        private const val TRIES = 3
        private const val SPREAD = 16
        private val BASES = intArrayOf(2, 3, 5, 7)

        /** The [k]th of evenly spread numbers in 0..1 (the digits of k in [base], mirrored at the point). */
        private fun spread(k: Int, base: Int): Float {
            var f = 1f; var v = 0f; var n = k
            while (n > 0) { f /= base; v += f * (n % base); n /= base }
            return v
        }

        /** How far the end of a limb goes a degree (units along her). */
        private const val LIMB = 0.16f
        /** How fast a limb swings at most (degrees a second). */
        const val SWING = 420f
    }
}
