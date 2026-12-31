package com.example.ui.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Settings "Natural movement": when one part of her moves, her head, shoulders, resting hands and toes answer a moment
 * later, pass a little and settle. Every answer is a spring pulled back to 0, pushed by how fast the pose changes, so she
 * always ends exactly in the pose she was given. At rest her shoulders and head sway barely ([SWAY_HEAD]).
 *
 * It only adds to those few values: her hips, thighs and everything below her waist but her toes stay as the pose has
 * them, and so do hands that are placed somewhere. Used on the render thread only.
 */
internal class NaturalMotion {
    /** One answer: a damped spring at [speed] rad/s, [damping] below 1 so that it passes 0 once, kept within [limit]. */
    private class Spring(val speed: Float, val damping: Float, val limit: Float) {
        var at = 0f
        var velocity = 0f
        val moving get() = at != 0f || velocity != 0f
        val shown get() = if (at == 0f) 0f else limit * tanh(at / limit)

        /** [push] is how far it is held off 0 while the movement goes on. */
        fun step(push: Float, h: Float) {
            velocity += ((push - at) * speed * speed - 2f * damping * speed * velocity) * h
            at += velocity * h
        }

        fun restIfStill() { if (abs(at) < 2e-4f && abs(velocity) < 3e-3f) stop() }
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
    }

    /** [raw] with her answers added, [dt] seconds after the last. [calm]: nothing new is added, what is under way settles. */
    fun step(raw: VulvaDeformationState, dt: Float, calm: Boolean = false, sway: Boolean = true): VulvaDeformationState {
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
                fingers[i].step(if (free) 0.02f * abs(other) + 0.02f * abs(leg) + 0.03f * abs(dRise) else 0f, h)
                toes[i].step(if (ground) 0f else 0.08f * abs(leg) + 0.015f * abs(otherLeg), h)
            }
        }
        for (s in all) s.restIfStill()
        settling = all.any { it.moving }
        stepSway(t, sway && !calm)
        if (!settling && swayShare == 0f) return raw

        val s = swayShare * SWAY_SHOULDER
        return raw.copy(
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
