package com.example.ui.components

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/** What a dot in Pose mode moves. */
internal enum class PosePart { KNEE, FOOT, HAND, ELBOW, BACK }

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

    /**
     * The dots to show: her knees and feet; on her back also her hands and elbows; with the alpha, her lower back, and off
     * her back her hands and the elbow of each arm she does not lean on.
     */
    fun available(s: VulvaDeformationState, alpha: Boolean): List<PoseHandle> = when {
        !s.allFoursMode -> if (alpha) LEGS + HANDS + ELBOWS + BACK else LEGS + HANDS + ELBOWS
        alpha -> LEGS + HANDS + ELBOWS.filter { FreeLegPose.of(s)?.arm(it.side) != null } + BACK
        else -> LEGS
    }

    private val LEGS = listOf(PoseHandle(PosePart.KNEE, -1f), PoseHandle(PosePart.KNEE, 1f),
        PoseHandle(PosePart.FOOT, -1f), PoseHandle(PosePart.FOOT, 1f))
    private val HANDS = listOf(PoseHandle(PosePart.HAND, -1f), PoseHandle(PosePart.HAND, 1f))
    private val ELBOWS = listOf(PoseHandle(PosePart.ELBOW, -1f), PoseHandle(PosePart.ELBOW, 1f))
    private val BACK = PoseHandle(PosePart.BACK, 0f)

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

    /** Where [h] is on her as drawn, before the camera's own bends ([BlossomTouchHitResolver.posedProjector]). */
    fun point(h: PoseHandle, s: VulvaDeformationState): FloatArray {
        val free = FreeLegPose.of(s)
        val back = free?.back
        val out = FloatArray(3)
        when (h.part) {
            PosePart.KNEE, PosePart.FOOT -> {
                val pair = BlossomLegIkRig.legsOf(s)
                val leg = if (h.side < 0f) pair.left else pair.right
                val p = if (h.part == PosePart.KNEE) leg.knee else leg.poseFoot.origin + leg.poseFoot.axisY * 0.5f
                if (back == null) { out[0] = p.x; out[1] = p.y; out[2] = p.z } else back.pelvis(p.x, p.y, p.z, out)
            }
            PosePart.HAND, PosePart.ELBOW -> {
                val a = arm(h.side, s)
                val p = if (h.part == PosePart.ELBOW) a.elbow else a.wrist + a.poseHand.axisY * 0.5f
                if (!s.allFoursMode) BlossomArmIkRig.sitUpRest(p, SitUpBend.angle(s), LyingBend.of(s)).let { out[0] = it.x; out[1] = it.y; out[2] = it.z }
                else if (back == null) { out[0] = p.x; out[1] = p.y; out[2] = p.z } else back.tip(p.x, p.y, p.z, out)
            }
            PosePart.BACK -> if (!s.allFoursMode) { out[1] = FRONT_Y; out[2] = FRONT_Z } else {
                val p = FreeBalance.trunkPoint(free ?: FreeLegPose(), back, 0f, BACK_Y, BACK_Z)
                out[0] = p.x; out[1] = p.y; out[2] = p.z
            }
        }
        return out
    }

    /** [side]'s arm in [s] as solved: in her unturned frame, on her back in her upper body's. */
    private fun arm(side: Float, s: VulvaDeformationState): BlossomArmIkRig.SideArmIkSolution {
        if (!s.allFoursMode) return BlossomArmIkRig.liveBackArm(side, s)
        val free = FreeLegPose.of(s)
        val arm = free?.arm(side)
        return BlossomArmIkRig.solveAllFoursSupportArm(side, supportLevel = s.supportLevel, back = free?.back, free = arm,
            legs = if (arm != null) BlossomLegIkRig.legsOf(s) else null, ground = free?.ground ?: Ground.ALL_FOURS,
            offAllFours = free != null && free.position != FreePosition.ALL_FOURS)
    }

    /** The small of her back, where she rests: the dot her back is dragged by. */
    private const val BACK_Y = 1.3f
    private const val BACK_Z = -1.35f
    /** On her back that is under her: the dot is at the top of her breastbone there, which her lower back carries. */
    private const val FRONT_Y = 4.8f
    private const val FRONT_Z = -0.82f

    /** Where [h] is on screen, or null behind the camera. */
    fun screen(h: PoseHandle, s: VulvaDeformationState, cam: VulvaCamera3D, aspect: Float): ProjectedScreenPoint? =
        seen(h, s, BlossomTouchHitResolver.posedProjector(cam, aspect, s))

    /** Where [h] is on screen in [s] through [projector], which bends points as she was: her back's own dot goes with her bend in [s]. */
    fun seen(h: PoseHandle, s: VulvaDeformationState, projector: BlossomCameraProjector): ProjectedScreenPoint? {
        val p = point(h, s)
        return when {
            s.allFoursMode -> projector.projectUnclamped(p)
            h.part == PosePart.BACK -> projector.projectUnclamped(p[0], p[1], p[2], lying = LyingBend.of(s))
            h.part == PosePart.KNEE || h.part == PosePart.FOOT -> projector.projectLeg(p[0], p[1], p[2])
            else -> projector.projectUnclamped(p)
        }
    }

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

    /** [side]'s arm in [s] as a drag may turn it: a free pose's free arm, or on her back a dragged one. */
    fun freeArm(side: Float, s: VulvaDeformationState): FreeArm? =
        if (s.allFoursMode) s.freeLegPose.arm(side) else (if (side < 0f) s.leftBackArm else s.rightBackArm)?.arm

    /** [s] with [side]'s arm at [a]; on her back as much of it taken over as before. */
    fun withFreeArm(side: Float, s: VulvaDeformationState, a: FreeArm): VulvaDeformationState = when {
        s.allFoursMode -> s.copy(freeLegPose = if (side < 0f) s.freeLegPose.copy(leftArm = a) else s.freeLegPose.copy(rightArm = a))
        else -> s.withBackArm(side, (if (side < 0f) s.leftBackArm else s.rightBackArm)?.copy(arm = a) ?: BackArm(a))
    }

    /**
     * What dragging [h] turns; the first swings the whole limb. Her elbow's keep her hand where it is in [s], as far as it
     * reaches. With the [alpha] a leg on her back comes up off the bed too ([LegRaise]).
     */
    internal fun dials(h: PoseHandle, s: VulvaDeformationState, alpha: Boolean = false): List<Dial> {
        val side = h.side
        if (h.part == PosePart.HAND || h.part == PosePart.ELBOW) {
            fun arm(min: Float, max: Float, w: Float, get: (FreeArm) -> Float, set: (FreeArm, Float) -> FreeArm, then: (FreeArm, VulvaDeformationState) -> FreeArm = { a, _ -> a }) =
                Dial(min, max, w, 1f, { get(freeArm(side, it) ?: FreeArm()) },
                    { d, v -> withFreeArm(side, d, then(set(freeArm(side, d) ?: FreeArm(), v), d)) })
            if (h.part == PosePart.ELBOW) {
                val wrist = arm(side, s).wrist
                val aim = { a: FreeArm, d: VulvaDeformationState -> BlossomArmIkRig.aimForearm(side, a, wrist, d) }
                return listOf(arm(FreeArm.RAISE_MIN, FreeArm.RAISE_MAX, 1f, { it.raiseDeg }, { a, v -> a.copy(raiseDeg = v) }, aim),
                    arm(0f, FreeArm.OUT_MAX, 1f, { it.outDeg }, { a, v -> a.copy(outDeg = v) }, aim))
            }
            return listOf(
                arm(FreeArm.RAISE_MIN, FreeArm.RAISE_MAX, 1f, { it.raiseDeg }, { a, v -> a.copy(raiseDeg = v) }),
                arm(0f, FreeArm.OUT_MAX, 1f, { it.outDeg }, { a, v -> a.copy(outDeg = v) }),
                arm(0f, FreeArm.elbowMax(!s.allFoursMode), 0.8f, { it.elbowDeg }, { a, v -> a.copy(elbowDeg = v) }),
                arm(FreeArm.TURN_MIN, FreeArm.turnMax(!s.allFoursMode), 0.3f, { it.turnDeg }, { a, v -> a.copy(turnDeg = v) }))
        }
        if (h.part == PosePart.BACK && !s.allFoursMode) {
            fun back(min: Float, max: Float, w: Float, get: (LyingBack) -> Float, set: (LyingBack, Float) -> LyingBack) =
                Dial(min, max, w, 1f, { get(it.lyingBack ?: LyingBack()) }, { d, v -> d.copy(lyingBack = set(d.lyingBack ?: LyingBack(), v).takeUnless { it.straight }) })
            return listOf(back(FreeLegPose.ARCH_MIN, FreeLegPose.ARCH_MAX, 1f, { it.archDeg }, { b, v -> b.copy(archDeg = v) }),
                back(-FreeLegPose.LEAN_MAX, FreeLegPose.LEAN_MAX, 1f, { it.leanDeg }, { b, v -> b.copy(leanDeg = v) }),
                back(-FreeLegPose.TWIST_MAX, FreeLegPose.TWIST_MAX, 0.3f, { it.twistDeg }, { b, v -> b.copy(twistDeg = v) }))
        }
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
            val along = if (foot) dials.reversed() else dials
            if (!alpha) return along
            return listOf(Dial(0f, LegRaise.MAX, 1f, 1f, { if (side < 0f) it.leftLegRaise else it.rightLegRaise },
                { d, v -> if (side < 0f) d.copy(leftLegRaise = v) else d.copy(rightLegRaise = v) })) + along
        }
        val pos = s.freeLegPose.position
        fun hip(w: Float) = free(pos.hipMin, pos.hipMax, w, { it.hipOf(side) }, { p, v -> p.withHip(side, v) })
        fun out(w: Float) = free(FreeLegPose.OUTWARD_MIN, FreeLegPose.OUTWARD_MAX, w, { it.outwardOf(side) }, { p, v -> p.withOutward(side, v) })
        return when (h.part) {
            PosePart.KNEE -> listOf(hip(1f), out(1f))
            // Sitting, the floor decides her knee's bend.
            PosePart.FOOT -> if (pos == FreePosition.SITTING) listOf(hip(1f), out(0.5f)) else
                listOf(hip(0.5f), free(0f, FreeLegPose.KNEE_MAX, 1f, { it.kneeOf(side) }, { p, v -> p.withKnee(side, v) }), out(0.5f))
            else -> listOf(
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
                seen(h, s, projector)?.let { Seen(s, it) }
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

    /** [side]'s free arm in [s] with its forearm turned only as far as her body, the floor or the bed let it. */
    fun armAsStopped(side: Float, s: VulvaDeformationState): FreeArm {
        val a = freeArm(side, s)!!
        val all = if (s.allFoursMode) s else s.withBackArm(side, BackArm(a))
        return BlossomArmIkRig.aimForearm(side, a, arm(side, all).wrist, s)
    }

    /**
     * [side]'s dragged arm in [s] as it goes back to her ready-made pose. Her body may have stopped her forearm short of
     * its angles: it sets out from how it really lies, or it would spring round her once clear.
     */
    fun lettingGo(side: Float, s: VulvaDeformationState): BackArm? {
        val held = s.backArm(side) ?: return null
        if (held.share < 1f) return held
        val lies = BackArm(armAsStopped(side, s))
        // Laid on the bed it can be turned further than its angles go: then they stay.
        val off = arm(side, s.withBackArm(side, lies)).wrist - arm(side, s).wrist
        return if (off.len() < 0.1f) lies else BackArm(held.arm)
    }

    /** The free arm nearest [side]'s arm as she is drawn on her back: a drag takes over from a ready-made pose there. */
    fun armAsDrawn(side: Float, s: VulvaDeformationState): FreeArm {
        val angle = SitUpBend.angle(s)
        val lying = LyingBend.of(s)
        val drawn = BlossomArmIkRig.liveBackArm(side, s)
        val legs = BlossomLegIkRig.legsOf(s)
        val hand = drawn.wrist + drawn.poseHand.axisY * 0.5f
        fun off(a: FreeArm): Float {
            val b = BlossomArmIkRig.solveBackArm(side, a, legs, angle, lying)
            val h = b.wrist + b.poseHand.axisY * 0.5f - hand
            val e = b.elbow - drawn.elbow
            return h.dot(h) + ELBOW_COUNTS * e.dot(e)
        }
        var best = BlossomArmIkRig.freeArmLike(drawn, angle, lying)
        var least = off(best)
        var by = 16f
        while (by > 0.5f) {
            var better = false
            for (i in 0..3) for (way in WAYS) {
                val d = way * by
                val a = best.copy(raiseDeg = (best.raiseDeg + if (i == 0) d else 0f).coerceIn(FreeArm.RAISE_MIN, FreeArm.RAISE_MAX),
                    outDeg = (best.outDeg + if (i == 1) d else 0f).coerceIn(0f, FreeArm.OUT_MAX),
                    elbowDeg = (best.elbowDeg + if (i == 2) d else 0f).coerceIn(0f, FreeArm.ELBOW_LIMIT),
                    turnDeg = (best.turnDeg + if (i == 3) d else 0f).coerceIn(FreeArm.TURN_MIN, FreeArm.TURN_LIMIT))
                val o = off(a)
                if (o < least) { best = a; least = o; better = true }
            }
            if (!better) by *= 0.5f
        }
        return BlossomArmIkRig.withPalmLike(best, drawn, legs, angle, lying)
    }

    /** How much of her elbow's place counts beside her hand's. */
    private const val ELBOW_COUNTS = 0.25f

    /** [s] with [from]'s limb copied onto her other side; [s] itself for her back. */
    fun mirrored(from: PoseHandle, s: VulvaDeformationState): VulvaDeformationState {
        val a = from.side
        if (from.part == PosePart.BACK) return s
        if (from.part == PosePart.HAND || from.part == PosePart.ELBOW) {
            // The palm turns the other way about on her other hand ([FreePosition.HANG_PALM]); the rest is inward and out.
            val m = freeArm(a, s)?.let { it.copy(palmDeg = -it.palmDeg) }
            return when {
                !s.allFoursMode -> s.withBackArm(-a, m?.let { BackArm(it) })
                a < 0f -> s.copy(freeLegPose = s.freeLegPose.copy(rightArm = m))
                else -> s.copy(freeLegPose = s.freeLegPose.copy(leftArm = m))
            }
        }
        if (!s.allFoursMode) {
            val spread = if (a < 0f) s.leftLegSpread else s.rightLegSpread
            val extend = if (a < 0f) s.leftLegExtend else s.rightLegExtend
            val raise = if (a < 0f) s.leftLegRaise else s.rightLegRaise
            return s.copy(leftLegSpread = spread, rightLegSpread = spread, leftLegExtend = extend, rightLegExtend = extend, leftLegRaise = raise, rightLegRaise = raise)
        }
        val p = s.freeLegPose
        return s.copy(freeLegPose = p.copy(leftHipDeg = p.hipOf(a), rightHipDeg = p.hipOf(a), outwardDeg = p.outwardOf(a), kneeDeg = p.kneeOf(a),
            outwardSplitDeg = 0f, kneeSplitDeg = 0f))
    }

}

/**
 * One dot held by a finger. It keeps the joint angles that bring the dot to the finger ([aim]) and turns her toward them
 * ([approach]) no faster than a limb swings, so a limb that has to come round another way never jumps there. Only its own
 * limb's angles are kept: two dots can be held at once. With the [alpha] a leg on her back may leave the bed.
 */
internal class PoseGrab(val handle: PoseHandle, start: VulvaDeformationState, alpha: Boolean = false) {
    private val asHeld = start
    private val isArm = handle.part == PosePart.HAND || handle.part == PosePart.ELBOW
    private val onBack = isArm && !start.allFoursMode
    /** On her back, how much of her arm has been taken over from its ready-made pose ([BackArm.share]). */
    private var share = if (onBack) start.backArm(handle.side)?.share ?: 0f else 1f
    /** Her arm all taken over, from where it is. */
    private val from: VulvaDeformationState = when {
        !isArm -> start
        onBack -> start.withBackArm(handle.side, start.backArm(handle.side)?.copy(share = 1f) ?: PoseHandles.armAsDrawn(handle.side, start).let { BackArm(it, near = it) })
        PoseHandles.freeArm(handle.side, start) == null -> PoseHandles.withFreeArm(handle.side, start, PoseHandles.armFromTable(handle.side, start))
        else -> start
    }
    private val dials = PoseHandles.dials(handle, from, alpha)
    private val goal = FloatArray(dials.size) { dials[it].get(from) }
    private val now = goal.copyOf()
    /** Its joints as they were taken hold of. */
    private val held = goal.copyOf()
    private var triedAt: Offset? = null

    /** A leg that lay on her bed as it was taken hold of: what moves it along the bed. */
    private val along = if (alpha && !start.allFoursMode && (handle.part == PosePart.KNEE || handle.part == PosePart.FOOT) &&
        LegRaise.of(start, handle.side) <= LegRaise.NONE) PoseHandles.dials(handle, start) else null
    private var alongTriedAt: Offset? = null

    /** Aiming her elbow, the forearm turns to keep her hand's place: how it is turned now, no faster than the rest. */
    private var forearm: FreeArm? = if (handle.part == PosePart.ELBOW) PoseHandles.freeArm(handle.side, from) else null

    private fun with(s: VulvaDeformationState, values: FloatArray): VulvaDeformationState {
        var t = if (onBack) s.withBackArm(handle.side, from.backArm(handle.side)) else s
        for (i in dials.indices) t = dials[i].set(t, values[i])
        return t
    }

    /** [s] with her forearm turned from [was] (as it was drawn: her body may have stopped it) no more than [most] degrees. */
    private fun forearmHeld(s: VulvaDeformationState, was: FreeArm, most: Float): VulvaDeformationState {
        val a = PoseHandles.freeArm(handle.side, s)!!
        return PoseHandles.withFreeArm(handle.side, s, a.copy(elbowDeg = was.elbowDeg + (a.elbowDeg - was.elbowDeg).coerceIn(-most, most),
            turnDeg = was.turnDeg + (a.turnDeg - was.turnDeg).coerceIn(-most, most)))
    }

    /** Where its dot is as the drag starts: on her back where the arm taken over puts it, so that alone moves nothing. */
    fun dot(cam: VulvaCamera3D, aspect: Float): Offset? = PoseHandles.screen(handle, if (onBack) from else asHeld, cam, aspect)?.let { Offset(it.x, it.y) }

    /** Aims for the finger at [target] on screen (0..1 each way), her other joints as in [live]. */
    fun aim(live: VulvaDeformationState, cam: VulvaCamera3D, aspect: Float, target: Offset) {
        val projector = BlossomTouchHitResolver.posedProjector(cam, aspect, live)
        fun miss(s: VulvaDeformationState): Float = PoseHandles.seen(handle, s, projector)
            ?.let { hypot((target.x - it.x) * aspect, target.y - it.y) } ?: Float.MAX_VALUE
        fun moved(from: Offset?) = from == null || hypot((target.x - from.x) * aspect, target.y - from.y) > STUCK

        /** The pose nearest the finger that [dials] reach from [near], or from [asHeld]. [round]: looked for another way round too. */
        fun nearest(dials: List<PoseHandles.Dial>, near: VulvaDeformationState, asHeld: VulvaDeformationState, round: () -> Boolean): VulvaDeformationState {
            var best = PoseHandles.solve(handle, dials, near, projector, aspect, target)
            var left = miss(best)
            if (left > STUCK && round()) {
                // As near as it comes this way: another way round may reach the finger. The whole limb swung through its
                // range, its other joints as they are or as they were taken hold of, and a spread of poses over all its
                // joints; the nearest few are tried.
                val d = dials[0]
                val ways = ArrayList<Pair<Float, VulvaDeformationState>>(2 * STARTS + 2 + SPREAD)
                for (k in 0..STARTS) for (base in listOf(best, asHeld)) {
                    val s = d.set(base, d.min + (d.max - d.min) * k / STARTS)
                    ways.add(miss(s) to s)
                }
                for (k in 1..SPREAD) {
                    var s = near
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
            return best
        }
        // A leg that lay on her bed only leaves it for a finger it cannot follow along it.
        var best: VulvaDeformationState? = along?.let { bed ->
            fun down(s: VulvaDeformationState) = dials[0].set(s, 0f)
            nearest(bed, down(with(live, goal)), down(with(live, held))) { moved(alongTriedAt).also { if (it) alongTriedAt = target } }.takeIf { miss(it) < ON_BED }
        }
        if (best == null) best = nearest(dials, with(live, goal), with(live, held)) { moved(triedAt).also { if (it) triedAt = target } }
        for (i in dials.indices) goal[i] = dials[i].get(best)
    }

    /** Whether she is where the finger wants her. */
    val arrived: Boolean get() = goal.contentEquals(now) && share == 1f && !trailing
    /** Whether her forearm is still turning to where her hand goes. */
    private var trailing = false
    private var forearmLast: FreeArm? = null

    /**
     * [live] with this limb turned toward the finger, no joint by more than [mostDeg] and its dot no farther than a limb
     * swung that much takes it: where the floor carries a leg a long way for a small turn, it goes over in several frames.
     */
    fun approach(live: VulvaDeformationState, mostDeg: Float): VulvaDeformationState {
        val before = now.copyOf()
        val was = forearm
        val taken = share
        // While her arm is being taken over it only starts to move: the two poses stay near each other.
        val swing = if (onBack) mostDeg * (taken + mostDeg / TAKE_OVER).coerceAtMost(1f) else mostDeg
        fun posed(part: Float): VulvaDeformationState {
            var s = with(live, now)
            if (was != null) s = forearmHeld(s, was, part * swing * FOREARM)
            return if (onBack) s.withBackArm(handle.side, s.backArm(handle.side)!!.copy(share = share)) else s
        }
        // Aiming her elbow, her hand is held to the same.
        val ends = if (handle.part == PosePart.ELBOW) listOf(handle, PoseHandle(PosePart.HAND, handle.side)) else listOf(handle)
        val start = posed(0f).let { s -> ends.map { PoseHandles.point(it, s) } }
        var part = 1f
        while (true) {
            for (i in dials.indices) {
                val most = swing * dials[i].degree
                now[i] = before[i] + part * (goal[i] - before[i]).coerceIn(-most, most)
                if (abs(goal[i] - now[i]) < 1e-3f * dials[i].degree) now[i] = goal[i]
            }
            if (onBack) share = (taken + part * mostDeg / TAKE_OVER).coerceAtMost(1f)
            val s = posed(part)
            val moved = ends.indices.maxOf { k ->
                val p = PoseHandles.point(ends[k], s)
                val x = p[0] - start[k][0]; val y = p[1] - start[k][1]; val z = p[2] - start[k][2]
                sqrt(x * x + y * y + z * z)
            }
            if (part < 0.1f || moved <= LIMB * mostDeg) {
                if (was != null) {
                    val a = PoseHandles.freeArm(handle.side, s)!!
                    forearm = PoseHandles.armAsStopped(handle.side, s)
                    trailing = forearmLast.let { it == null || abs(a.elbowDeg - it.elbowDeg) > 0.01f || abs(a.turnDeg - it.turnDeg) > 0.01f }
                    forearmLast = a
                }
                return s
            }
            part *= 0.5f
        }
    }

    companion object {
        /** Her arm is taken over from its ready-made pose in the time a limb swings this far (degrees): a fifth of a second. */
        private const val TAKE_OVER = 84f
        /** How much faster than a limb swings her forearm may turn as her elbow is aimed. */
        private const val FOREARM = 1.5f
        /** A dot left this far (screen heights) from the finger looks for another way there. */
        private const val STUCK = 0.02f
        /** A leg on her bed that comes this near the finger stays on it. */
        private const val ON_BED = 0.01f
        private const val STARTS = 6
        private const val TRIES = 5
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
