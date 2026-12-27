package com.example.ui.components

import kotlin.math.min
import kotlin.math.pow

/**
 * Damping ratio for the labia/hood spring after a touch is released.
 *
 * Shipped tissue settles with almost no overshoot. With "Follow-through and swelling" the ratio is lower, so soft
 * tissue overshoots its rest pose a little and settles instead of stopping dead.
 * [resistanceNorm] is the elasticity resistance divided by the curve reference; stiffer tissue damps more.
 */
internal fun vulvaTissueReleaseDampingRatio(resistanceNorm: Float, followThrough: Boolean): Float =
    (if (followThrough) 0.50f else 0.76f) + 0.06f * resistanceNorm.coerceIn(0f, VULVA_ELASTIC_MAX_NORM)

/**
 * Lowest value the labia spreads may take while springing back after a release: closed (0) unless "Press together" is
 * on, so a follow-through overshoot never pushes the labia past closed when pressing is off. Null means no floor.
 */
internal fun vulvaReleaseFloor(pressTogether: Boolean): Float? = if (pressTogether) null else 0f

/**
 * One drag step of a spread/hood value with elastic resistance, clamped to [minLimit, maxLimit].
 * [minLimit] is 0 for the shipped vulva; with "Press together" it is [vulvaPressMin], so the labia can be
 * pressed together a little past closed.
 */
internal fun vulvaElasticStep(current: Float, delta: Float, maxLimit: Float, resistance: Float, minLimit: Float = 0f): Float {
    val r = resistance.coerceIn(0f, VULVA_ELASTIC_MAX_RESISTANCE)
    val resist = if (delta > 0f && r > 0.0001f) {
        val normR = (r / VULVA_ELASTIC_CURVE_REF).coerceIn(0f, VULVA_ELASTIC_MAX_NORM)
        val frac = (current / maxLimit.coerceAtLeast(0.05f)).coerceIn(0f, 1f)
        (1f - (0.32f * normR) * frac).coerceAtLeast(0.42f)
    } else {
        1f
    }
    return (current + delta * resist).coerceIn(minLimit, maxLimit)
}

/** How far past closed the labia can be pressed: about a quarter of the spread range, with "Press together" only. */
internal fun vulvaPressMin(maxSpread: Float, pressTogether: Boolean): Float =
    if (pressTogether) -0.25f * maxSpread.coerceAtLeast(0f) else 0f

/** Base reach of the local pull outward (away from the midline), model units; elasticity scales it (see [vulvaPullReach]). */
internal const val VULVA_PULL_OUT_MAX = 0.10f
/** Base reach inward, over the vestibule: the labia barely give that way. */
internal const val VULVA_PULL_IN_MAX = 0.015f
/** Base reach up or down: most of outward, though each labium is attached at both ends. */
internal const val VULVA_PULL_VERT_MAX = 0.041f
/** Tissue travel per unit of sideways finger travel (local vulva frame), before resistance. */
internal const val VULVA_PULL_SIDE_GAIN = 0.8f
/** Tissue travel per unit of up/down finger travel: a little under sideways, so up/down drags stay stiffer. */
internal const val VULVA_PULL_VERT_GAIN = 0.47f

private fun vulvaPullNormR(resistance: Float): Float =
    (resistance.coerceIn(0f, VULVA_ELASTIC_MAX_RESISTANCE) / VULVA_ELASTIC_CURVE_REF).coerceIn(0f, VULVA_ELASTIC_MAX_NORM)

/**
 * How far the local pull can carry the labia at this elasticity [resistance]: (outward, inward, up/down) in model
 * units. Stiffer tissue reaches a little less: 1.15x the base reach with elasticity off, down to about 0.98x at the
 * stiffest setting, so the tissue under the finger always stretches visibly, from wherever it is grabbed.
 * Even at the most, no allowed pull folds the skin over itself.
 */
internal fun vulvaPullReach(resistance: Float): FloatArray {
    val scale = (1.15f - 0.1f * vulvaPullNormR(resistance)).coerceIn(0.95f, 1.15f)
    return floatArrayOf(VULVA_PULL_OUT_MAX * scale, VULVA_PULL_IN_MAX * scale, VULVA_PULL_VERT_MAX * scale)
}

/** Pull for one finger move ([dxNorm], [dyNorm] in the local vulva frame, y down), before resistance. */
internal fun vulvaPullDragDelta(dxNorm: Float, dyNorm: Float, pullScale: Float): FloatArray =
    floatArrayOf(dxNorm * VULVA_PULL_SIDE_GAIN * pullScale, -dyNorm * VULVA_PULL_VERT_GAIN * pullScale)

/**
 * One drag step of a side's local pull (model units). The limit is an ellipse with the [vulvaPullReach] radii, outward
 * being the side's [outwardSign] (-1 left, +1 right). A move away from rest is scaled by (1 - r)^(1 + 0.8 normR), r being
 * how far toward the limit the pull already is, so the tissue stiffens steadily (sooner when the elasticity setting is
 * stiffer, and sooner up and down, where the limit is nearer) and never goes past the limit. Moving back toward rest is
 * not resisted.
 */
internal fun vulvaPullStep(curX: Float, curY: Float, dx: Float, dy: Float, resistance: Float, outwardSign: Float): FloatArray {
    val reach = vulvaPullReach(resistance)
    fun radius(x: Float, y: Float): Float =
        kotlin.math.hypot(x / (if (x * outwardSign >= 0f) reach[0] else reach[1]), y / reach[2])
    val r = radius(curX, curY).coerceAtMost(1f)
    val gain = if (radius(curX + dx, curY + dy) > r) (1f - r).pow(1f + 0.8f * vulvaPullNormR(resistance)) else 1f
    var nx = curX + dx * gain
    var ny = curY + dy * gain
    val nr = radius(nx, ny)
    if (nr > 1f) { nx /= nr; ny /= nr }
    return floatArrayOf(nx, ny)
}

/** Model height on the labia for a touch at local vulva height [normY] (0.08 mons .. 0.92 perineum). */
internal fun vulvaPullAnchorY(normY: Float): Float = (0.03f - (normY - 0.5f) * 1.69f).coerceIn(-0.44f, 0.22f)

/** Beta "Legs move the labia": outer-labia spread one leg puts on its own side when spread fully outward. */
internal const val LEG_LABIA_OPEN = 0.20f

/** Beta "Legs move the labia": outer-labia spread (negative: pressed together) from that leg fully closed. */
internal const val LEG_LABIA_CLOSE = 0.10f

/** Share of the leg's pull that reaches the inner labia, which hang off the outer ones rather than off the thigh. */
internal const val LEG_LABIA_INNER_SHARE = 0.4f

/**
 * Beta "Legs move the labia": how far one side's labia part from that leg's spread alone ([legSpread] -1 closed to
 * 1 fully open; 0 is her resting stance). A light, soft coupling: nothing for small movements, easing in as the thigh
 * nears either end of its travel, the way the groin skin only pulls on the labia once the thigh takes up its slack.
 */
internal fun legLabiaBias(legSpread: Float): Float {
    fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    val open = ease((legSpread - 0.15f) / 0.85f)
    val close = ease((-legSpread - 0.15f) / 0.85f)
    return LEG_LABIA_OPEN * open - LEG_LABIA_CLOSE * close
}

/**
 * A side's spread value with the leg's pull added. The pull is elastic: it fades as the hand-held spread nears its
 * stretch limit [maxSpread] (the tissue is already taut), and it never presses the labia past [floor] (0 unless
 * "Press together" allows more). [share] scales the pull for the inner labia.
 */
internal fun legCoupledSpread(manual: Float, legSpread: Float, maxSpread: Float, floor: Float, share: Float = 1f): Float {
    val bias = legLabiaBias(legSpread) * share
    if (bias == 0f) return manual
    val room = if (bias > 0f) (1f - manual / maxSpread.coerceAtLeast(0.05f)).coerceIn(0f, 1f) else 1f
    return (manual + bias * room).coerceAtLeast(min(manual, floor))
}

/**
 * Beta "Legs move the labia": the [outerL, outerR, innerL, innerR] spread values a frame shows, given the hand-held
 * values and each leg's spread. Off ([on] false) returns the hand-held values unchanged.
 */
internal fun legCoupledLabia(
    outerL: Float, outerR: Float, innerL: Float, innerR: Float,
    legL: Float, legR: Float, on: Boolean, pressTogether: Boolean, maxSpread: Float,
    restClose: Boolean = false
): FloatArray {
    val floor = vulvaPressMin(maxSpread, pressTogether)
    val oL = if (restClose) restClosedSpread(outerL, floor) else outerL
    val oR = if (restClose) restClosedSpread(outerR, floor) else outerR
    val iL = if (restClose) restClosedSpread(innerL, floor) else innerL
    val iR = if (restClose) restClosedSpread(innerR, floor) else innerR
    if (!on) return floatArrayOf(oL, oR, iL, iR)
    return floatArrayOf(
        legCoupledSpread(oL, legL, maxSpread, floor),
        legCoupledSpread(oR, legR, maxSpread, floor),
        legCoupledSpread(iL, legL, maxSpread, floor, LEG_LABIA_INNER_SHARE),
        legCoupledSpread(iR, legR, maxSpread, floor, LEG_LABIA_INNER_SHARE)
    )
}

/** Beta "Closer resting labia": how far past closed the labia sit at rest, outer and inner alike. */
internal const val LABIA_REST_CLOSE = 0.075f

/**
 * Beta "Closer resting labia": the spread a frame shows for a hand-held spread [v]. At rest (0) the labia sit a little
 * closed. The closure eases off as they are spread, so a full spread (1) is unchanged. Pressing ([v] < 0) starts from
 * the closer rest and ends at the same press limit [pressMin] as before.
 */
internal fun restClosedSpread(v: Float, pressMin: Float): Float = when {
    v >= 0f -> v - LABIA_REST_CLOSE * (1f - v).coerceAtLeast(0f)
    pressMin >= 0f -> v - LABIA_REST_CLOSE
    else -> min(v - LABIA_REST_CLOSE * (1f - v / pressMin).coerceIn(0f, 1f), -LABIA_REST_CLOSE)
}
// AI Studio sync refresh 2026-12-22
