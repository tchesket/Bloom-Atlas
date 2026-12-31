package com.example.ui.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/** How far a hand hangs back from where its wrist is going ([NaturalMotion]), in radians along each axis of her upper body. */
data class HandTrail(val x: Float, val y: Float, val z: Float)

/**
 * Settings "Natural movement": when one part of her moves, her head, shoulders, resting hands and toes answer a moment
 * later, pass a little and settle. Every answer is a spring pulled back to 0, pushed by how fast the pose changes, so she
 * always ends exactly in the pose she was given. At rest her shoulders and head sway barely ([SWAY_HEAD]).
 *
 * Her arms have weight ([Arm]): moved, the elbow trails the shoulder and the hand its wrist; let go mid swing an arm
 * drifts on a little and comes back; under a finger it is exactly where it is put. All of it goes through the solver that
 * keeps her arms off the ground and her body.
 *
 * It only changes those few values: her hips, thighs and everything below her waist but her toes stay as the pose has
 * them, and so do hands that are placed somewhere. Used on the render thread only.
 */
internal class NaturalMotion {
    /** One answer: a damped spring at [speed] rad/s, [damping] below 1 so that it passes 0 once, kept within [limit]. */
    private class Spring(val speed: Float, val damping: Float, val limit: Float, val still: Float = 2e-4f) {
        var at = 0f
        var velocity = 0f
        val moving get() = at != 0f || velocity != 0f
        val shown get() = if (at == 0f) 0f else limit * tanh(at / limit)

        /** [push] is how far it is held off 0 while the movement goes on. */
        fun step(push: Float, h: Float) {
            velocity += ((push - at) * speed * speed - 2f * damping * speed * velocity) * h
            at += velocity * h
        }

        fun restIfStill() { if (abs(at) < still && abs(velocity) < 15f * still) stop() }
        fun stop() { at = 0f; velocity = 0f }
    }

    private val turn = Spring(9f, 0.5f, 0.10f)
    private val pitch = Spring(9f, 0.5f, 0.10f)
    private val roll = Spring(8f, 0.55f, 0.04f)
    private val shoulders = arrayOf(Spring(8f, 0.6f, 0.45f), Spring(8f, 0.6f, 0.45f))
    private val hands = arrayOf(Spring(7f, 0.55f, 0.18f), Spring(7f, 0.55f, 0.18f))
    private val fingers = arrayOf(Spring(10f, 0.7f, 0.15f), Spring(10f, 0.7f, 0.15f))
    private val toes = arrayOf(Spring(11f, 0.6f, 0.30f), Spring(11f, 0.6f, 0.30f))
    private val all = listOf(turn, pitch, roll) + shoulders + hands + fingers + toes

    /** One arm: its joint angles' weight, its hand's trail and its way into a ready-made pose. */
    private class Arm(val side: Float) {
        // Raised, out, elbow, turn, palm (degrees): the further from her shoulder, the later.
        val angles = arrayOf(Spring(9f, 0.5f, 8f, 0.01f), Spring(9f, 0.5f, 8f, 0.01f), Spring(8f, 0.5f, 14f, 0.01f), Spring(8f, 0.5f, 10f, 0.01f), Spring(8f, 0.5f, 10f, 0.01f))
        private val lateBy = floatArrayOf(0.025f, 0.03f, 0.06f, 0.045f, 0.05f)
        private val speeds = FloatArray(5)
        private var before: FreeArm? = null
        private var wasHeld = false
        private var free = 1f

        val trail = arrayOf(Spring(12f, 0.5f, 0.22f), Spring(12f, 0.5f, 0.22f), Spring(12f, 0.5f, 0.22f))
        private var wrist: BlossomArmIkRig.Vec3? = null
        private val wristSpeed = FloatArray(3)
        private var lastDt = 0f

        private var posed: BlossomArmPose? = null
        private var progress = 0f
        private var starting = 0f
        val moving get() = posed != null && arriving || angles.any { it.moving } || trail.any { it.moving }
        private var arriving = false

        fun reset() {
            before = null; wasHeld = false; free = 1f; speeds.fill(0f)
            wrist = null; wristSpeed.fill(0f); lastDt = 0f
            posed = null; progress = 0f; starting = 0f; arriving = false
            for (s in angles) s.stop()
            for (s in trail) s.stop()
        }

        fun wristAt(p: BlossomArmIkRig.Vec3) {
            val from = wrist
            if (from != null && lastDt > 0f) {
                val v = (p - from) * (1f / lastDt)
                wristSpeed[0] = v.x; wristSpeed[1] = v.y; wristSpeed[2] = v.z
            }
            wrist = p
        }

        /** [arm] with its weight, [t] seconds on; [held]: it is under a finger. */
        fun weighed(arm: FreeArm?, held: Boolean, listen: Boolean, t: Float, steps: Int): FreeArm? {
            val from = before
            before = arm
            if (arm == null || from == null) {
                for (s in angles) s.stop()
                speeds.fill(0f); wasHeld = held; free = 1f
                return arm
            }
            val letGo = wasHeld && !held
            wasHeld = held
            if (letGo) free = 0f else free = (free + t / LET_GO).coerceAtMost(1f)
            val h = t / steps
            for (i in angles.indices) {
                val rate = if (listen) ((arm.angle(i) - from.angle(i)) / t).coerceIn(-MAX_TURN, MAX_TURN) else 0f
                val s = angles[i]
                if (letGo && listen) s.velocity += CARRY * speeds[i]
                speeds[i] += (rate - speeds[i]) * (1f - exp(-t / 0.06f))
                val push = if (held) 0f else -lateBy[i] * free * rate
                repeat(steps) { s.step(push, h) }
                s.restIfStill()
            }
            if (angles.none { it.moving }) return arm
            return FreeArm(arm.raiseDeg + angles[0].shown, arm.outDeg + angles[1].shown, arm.elbowDeg + angles[2].shown,
                arm.turnDeg + angles[3].shown, arm.palmDeg + angles[4].shown)
        }

        /** Her hand's trail; [travels]: her arm is on its way somewhere or posed by its angles, not lying there. */
        fun trailed(travels: Boolean, listen: Boolean, t: Float, steps: Int): HandTrail? {
            val h = t / steps
            for (i in 0..2) {
                val push = if (travels && listen) -0.035f * wristSpeed[i].coerceIn(-MAX_WRIST, MAX_WRIST) else 0f
                repeat(steps) { trail[i].step(push, h) }
                trail[i].restIfStill()
            }
            wristSpeed.fill(0f)
            lastDt = t
            return if (trail.none { it.moving }) null else HandTrail(trail[0].shown, trail[1].shown, trail[2].shown)
        }

        /** Whether her arm is between two of her resting, chest and mouth poses. */
        fun travels(d: VulvaDeformationState) = posed != null && progress > 0.001f && progress < 0.999f ||
            (if (side < 0f) d.leftArmTransition else d.rightArmTransition) < 0.999f

        /** Whether her arm is in, or on its way in or out of, any pose but those: it is left exactly as it is. */
        fun keepsItsOwnWay(d: VulvaDeformationState): Boolean {
            val left = side < 0f
            val pose = if (left) d.leftArmPose else d.rightArmPose
            // Where it came from counts until it is there.
            val over = if (left) d.leftArmTransition else d.rightArmTransition
            val from = if (over >= 0.999f) pose else if (left) d.leftArmFromPose else d.rightArmFromPose
            return d.selfSpreadPose > 0f || !(pose == BlossomArmPose.REST || pose in TIMED) || !(from == BlossomArmPose.REST || from in TIMED)
        }

        /**
         * [d] with this arm a moment behind on its way to her chest or mouth and back, so that her shoulder and head start
         * first. Any other pose keeps its own timing.
         */
        fun timed(d: VulvaDeformationState, t: Float): VulvaDeformationState {
            val left = side < 0f
            val pose = if (left) d.leftArmPose else d.rightArmPose
            val p = if (left) d.leftArmProgress else d.rightArmProgress
            val from = if (left) d.leftArmFromPose else d.rightArmFromPose
            val over = if (left) d.leftArmTransition else d.rightArmTransition
            val known = posed
            arriving = false
            if (keepsItsOwnWay(d)) { posed = null; return d }
            if (pose == BlossomArmPose.REST) { if (known == null) return d }
            else if (from != BlossomArmPose.REST && from != pose && over < 0.999f) { posed = null; return d }
            else if (known != pose) { posed = pose; progress = if (p < 0.2f) 0f else p; starting = progress }
            val target = if (pose == BlossomArmPose.REST) 0f else p
            // Twice over, so that it sets off gently too.
            val k = 1f - exp(-t / 0.05f)
            starting += (target - starting) * k
            progress += (starting - progress) * k
            if (abs(target - progress) < 0.0015f && abs(target - starting) < 0.0015f) {
                progress = target; starting = target
                if (pose == BlossomArmPose.REST) posed = null
                return d
            }
            arriving = true
            return if (left) d.copy(leftArmPose = posed!!, leftArmProgress = progress) else d.copy(rightArmPose = posed!!, rightArmProgress = progress)
        }

        private fun FreeArm.angle(i: Int) = when (i) { 0 -> raiseDeg; 1 -> outDeg; 2 -> elbowDeg; 3 -> turnDeg; else -> palmDeg }

        private companion object {
            val TIMED = setOf(BlossomArmPose.UPPER_CHEST_REST, BlossomArmPose.HAND_OVER_MOUTH)
            /** The part of its speed an arm keeps when it is let go. */
            const val CARRY = 0.4f
            /** Seconds after which an arm let go is moved like any other. */
            const val LET_GO = 0.25f
            const val MAX_TURN = 900f
            const val MAX_WRIST = 25f
        }
    }

    private val arms = arrayOf(Arm(-1f), Arm(1f))
    private var last: VulvaDeformationState? = null
    private var swayShare = 0f
    private var swayTime = 0f
    private var headSwayAge = 0f
    private val headSway = FloatArray(3)

    /** Whether an answer is still under way, so that frames must keep coming. */
    var settling = false
        private set

    fun reset() {
        last = null; settling = false
        swayShare = 0f; swayTime = 0f; headSwayAge = 0f; headSway.fill(0f)
        for (s in all) s.stop()
        for (a in arms) a.reset()
    }

    /** Where [side]'s wrist was drawn after the last [step], in her upper body's frame. */
    fun wristAt(side: Float, p: BlossomArmIkRig.Vec3) = arms[if (side < 0f) 0 else 1].wristAt(p)

    /**
     * [raw] with her answers added, [dt] seconds after the last. [calm]: nothing new is added, what is under way settles.
     * [leftHeld], [rightHeld]: that arm is under a finger.
     */
    fun step(raw: VulvaDeformationState, dt: Float, calm: Boolean = false, sway: Boolean = true,
             leftHeld: Boolean = false, rightHeld: Boolean = false): VulvaDeformationState {
        val before = last
        if (before == null || before.allFoursMode != raw.allFoursMode || before.freeLegPose.position != raw.freeLegPose.position) {
            // Put into another position at once: not a movement.
            reset()
            last = raw
            return raw
        }
        last = raw
        val t = dt.coerceIn(0.001f, 0.1f)
        val listen = !calm
        fun rate(d: Float) = if (listen) (d / t).coerceIn(-MAX_RATE, MAX_RATE) else 0f

        val dTurn = rate(raw.headTurn - before.headTurn)
        val dPitch = rate(raw.headPitch - before.headPitch)
        val dArmL = rate(armChange(-1f, before, raw))
        val dArmR = rate(armChange(1f, before, raw))
        val dLegL = rate(legAt(-1f, raw) - legAt(-1f, before))
        val dLegR = rate(legAt(1f, raw) - legAt(1f, before))
        val dRise = rate(riseOf(raw) - riseOf(before))
        val dLean = rate(leanOf(raw) - leanOf(before))
        // The value of each answer while the movement goes on: how many seconds it trails (or leads) that movement.
        val pTurn = -0.055f * dTurn + 0.012f * (dArmR - dArmL)
        val pPitch = -0.055f * dPitch - 0.045f * dRise + 0.008f * (abs(dArmL) + abs(dArmR)) - 0.008f * (dLegL + dLegR)
        val pRoll = 0.008f * dTurn - 0.02f * dLean + 0.005f * (dArmL - dArmR) + 0.004f * (dLegL - dLegR)
        val ground = raw.allFoursMode
        val steps = ceil(t / MAX_STEP).toInt().coerceAtLeast(1)
        val h = t / steps
        for (n in 0 until steps) {
            turn.step(pTurn, h); pitch.step(pPitch, h); roll.step(pRoll, h)
            for (i in 0..1) {
                val side = if (i == 0) -1f else 1f
                val own = if (i == 0) dArmL else dArmR
                val other = if (i == 0) dArmR else dArmL
                val leg = if (i == 0) dLegL else dLegR
                val otherLeg = if (i == 0) dLegR else dLegL
                // Below 0 lifts a shoulder: the arm that rises takes it along, the other gives way.
                shoulders[i].step(-0.09f * own + 0.03f * other + 0.05f * dRise + side * 0.035f * dTurn + side * 0.03f * dLean, h)
                val free = !ground && handRests(side, raw)
                hands[i].step(if (free) 0.03f * other + 0.02f * leg - 0.04f * dRise else 0f, h)
                val travels = raw.backArm(side) != null || (arms[i].travels(raw) && !arms[i].keepsItsOwnWay(raw))
                fingers[i].step(if (travels) 0.03f * abs(own) else if (free) 0.02f * abs(other) + 0.02f * abs(leg) + 0.03f * abs(dRise) else 0f, h)
                toes[i].step(if (ground) 0f else 0.08f * abs(leg) + 0.015f * abs(otherLeg), h)
            }
        }
        for (s in all) s.restIfStill()
        val limbs = withArms(raw, t, steps, listen, leftHeld, rightHeld)
        settling = all.any { it.moving } || arms.any { it.moving }
        stepSway(t, sway && !calm)
        if (swayShare == 0f && all.none { it.moving }) return limbs

        val s = swayShare * SWAY_SHOULDER
        return limbs.copy(
            headTurn = added(raw.headTurn, turn.shown + headSway[0], -1f, 1f),
            headPitch = added(raw.headPitch, pitch.shown + headSway[1], -1f, 1f),
            headRollOffset = added(raw.headRollOffset, roll.shown + headSway[2], -0.12f, 0.12f),
            shoulderRelaxL = added(raw.shoulderRelaxL, shoulders[0].shown + s * wave(5.3f, 0f), -0.25f, 1f),
            shoulderRelaxR = added(raw.shoulderRelaxR, shoulders[1].shown + s * wave(6.1f, 1.9f), -0.25f, 1f),
            leftArmShift = added(raw.leftArmShift, hands[0].shown, -1f, 1f),
            rightArmShift = added(raw.rightArmShift, hands[1].shown, -1f, 1f),
            leftFingerCurl = added(raw.leftFingerCurl, fingers[0].shown, 0f, 1f),
            rightFingerCurl = added(raw.rightFingerCurl, fingers[1].shown, 0f, 1f),
            leftToeWiggle = added(raw.leftToeWiggle, toes[0].shown, 0f, 1f),
            rightToeWiggle = added(raw.rightToeWiggle, toes[1].shown, 0f, 1f),
        )
    }

    /** [raw] with her arms' weight and timing. */
    private fun withArms(raw: VulvaDeformationState, t: Float, steps: Int, listen: Boolean, leftHeld: Boolean, rightHeld: Boolean): VulvaDeformationState {
        val ground = raw.allFoursMode
        var d = raw
        for (arm in arms) {
            val left = arm.side < 0f
            d = arm.timed(d, t)
            val dragged = raw.backArm(arm.side)
            val given = if (ground) (if (left) raw.freeLegPose.leftArm else raw.freeLegPose.rightArm) else dragged?.arm
            val shown = arm.weighed(given, if (left) leftHeld else rightHeld, listen, t, steps)
            if (shown !== given) {
                if (!ground) d = d.withBackArm(arm.side, dragged!!.copy(arm = shown!!))
                else d = if (left) d.copy(leftArmSwung = shown) else d.copy(rightArmSwung = shown)
            }
            val ownWay = arm.keepsItsOwnWay(raw)
            var trail = arm.trailed(!ground && !ownWay && (dragged != null || arm.travels(raw)), listen, t, steps)
            // Going over from its dragged pose to any other: gone by the time it is there.
            if (ownWay && trail != null) trail = if (dragged == null) null else HandTrail(trail.x * dragged.share, trail.y * dragged.share, trail.z * dragged.share)
            if (trail != null) d = if (left) d.copy(leftHandTrail = trail) else d.copy(rightHandTrail = trail)
        }
        return d
    }

    /** Her sway, in and out over [SWAY_FADE]; her head's changes only [HEAD_SWAY_EVERY], since each rebuilds her head. */
    private fun stepSway(t: Float, on: Boolean) {
        swayShare = (swayShare + (if (on) t else -t) / SWAY_FADE).coerceIn(0f, 1f)
        if (swayShare == 0f) { headSway.fill(0f); headSwayAge = 0f; return }
        swayTime += t
        headSwayAge += t
        if (headSwayAge < HEAD_SWAY_EVERY) return
        headSwayAge = 0f
        val a = swayShare * SWAY_HEAD
        headSway[0] = a * wave(9.7f, 0.6f)
        headSway[1] = a * wave(6.7f, 2.4f)
        headSway[2] = 0.35f * a * wave(12.1f, 4f)
    }

    /** A slow wave between -1 and 1 that does not visibly repeat. */
    private fun wave(period: Float, phase: Float): Float {
        val w = 2f * PI.toFloat() * swayTime / period
        return 0.65f * sin(w + phase) + 0.35f * sin(w * 0.618f + 2f * phase)
    }

    companion object {
        private const val MAX_RATE = 8f
        private const val MAX_STEP = 1f / 240f
        private const val SWAY_FADE = 1.5f
        private const val SWAY_HEAD = 0.014f
        private const val SWAY_SHOULDER = 0.12f
        const val HEAD_SWAY_EVERY = 0.05f

        /** [value] with [more], within [low] to [high] unless the pose itself was already past them. */
        private fun added(value: Float, more: Float, low: Float, high: Float): Float =
            if (more == 0f) value else (value + more).coerceIn(minOf(low, value), maxOf(high, value))

        /** Whether [side]'s hand only lies there: not placed on her or on anything, nor dragged somewhere. */
        private fun handRests(side: Float, d: VulvaDeformationState): Boolean = d.selfSpreadPose == 0f &&
            (if (side < 0f) d.leftArmPose else d.rightArmPose) == BlossomArmPose.REST && d.backArm(side) == null

        private fun FreeArm.reach() = raiseDeg / 90f + 0.5f * outDeg / 90f + 0.4f * elbowDeg / 150f

        /** How far [side]'s arm moved from [a] to [b], about 1 from her side to her chest. An arm just taken up did not move. */
        private fun armChange(side: Float, a: VulvaDeformationState, b: VulvaDeformationState): Float {
            val left = side < 0f
            val placed = if (left) b.leftArmProgress - a.leftArmProgress else b.rightArmProgress - a.rightArmProgress
            val moved = if (left) b.leftArmTransition - a.leftArmTransition else b.rightArmTransition - a.rightArmTransition
            val from = a.backArm(side); val to = b.backArm(side)
            val dragged = if (from != null && to != null) to.share * to.arm.reach() - from.share * from.arm.reach() else 0f
            val fromFree = if (left) a.freeLegPose.leftArm else a.freeLegPose.rightArm
            val toFree = if (left) b.freeLegPose.leftArm else b.freeLegPose.rightArm
            val free = if (a.allFoursMode && fromFree != null && toFree != null) toFree.reach() - fromFree.reach() else 0f
            return placed + 0.7f * moved.coerceAtLeast(0f) + dragged + free
        }

        private fun legAt(side: Float, d: VulvaDeformationState): Float {
            val left = side < 0f
            val free = if (d.allFoursMode) ((if (left) d.freeLegPose.leftHipDeg else d.freeLegPose.rightHipDeg) + d.freeLegPose.kneeDeg) / 120f else 0f
            return (if (left) d.leftLegSpread else d.rightLegSpread) + 0.6f * (if (left) d.leftLegExtend else d.rightLegExtend) + 0.5f * d.frogLegs + free
        }

        /** How far her upper body is up. */
        private fun riseOf(d: VulvaDeformationState): Float =
            d.sitUp + (if (d.allFoursMode) d.freeLegPose.archDeg else d.lyingBack?.archDeg ?: 0f) / 60f

        private fun leanOf(d: VulvaDeformationState): Float =
            (if (d.allFoursMode) d.freeLegPose.leanDeg + d.freeLegPose.twistDeg else d.lyingBack?.let { it.leanDeg + it.twistDeg } ?: 0f) / 45f
    }
}
