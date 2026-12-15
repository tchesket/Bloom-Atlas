package com.example.ui.components

/**
 * Damping ratio for the labia/hood spring after a touch is released.
 *
 * Shipped tissue settles with almost no overshoot. With "Follow-through and swelling" the ratio is lower, so soft
 * tissue overshoots its rest pose a little and settles instead of stopping dead.
 * [resistanceNorm] is the elasticity resistance divided by the curve reference; stiffer tissue damps more.
 */
internal fun vulvaTissueReleaseDampingRatio(resistanceNorm: Float, followThrough: Boolean): Float =
    (if (followThrough) 0.50f else 0.76f) + 0.06f * resistanceNorm.coerceIn(0f, 1.5f)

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
        val normR = (r / VULVA_ELASTIC_CURVE_REF).coerceIn(0f, 1.50f)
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

/** Furthest the experimental local pull moves the labia under the finger, in model units. */
internal const val VULVA_LABIA_PULL_MAX = 0.085f

/**
 * One drag step of a side's local pull (model units). The pull follows the finger, stiffening as it nears
 * [maxLen], which it never exceeds.
 */
internal fun vulvaPullStep(curX: Float, curY: Float, dx: Float, dy: Float, maxLen: Float = VULVA_LABIA_PULL_MAX): FloatArray {
    val cur = kotlin.math.hypot(curX, curY)
    val outward = dx * curX + dy * curY > 0f
    val resist = if (outward) (1f - 0.6f * (cur / maxLen).coerceIn(0f, 1f)) else 1f
    var nx = curX + dx * resist
    var ny = curY + dy * resist
    val len = kotlin.math.hypot(nx, ny)
    if (len > maxLen) { nx *= maxLen / len; ny *= maxLen / len }
    return floatArrayOf(nx, ny)
}

/** Model height on the labia for a touch at local vulva height [normY] (0.08 mons .. 0.92 perineum). */
internal fun vulvaPullAnchorY(normY: Float): Float = (0.03f - (normY - 0.5f) * 1.69f).coerceIn(-0.44f, 0.22f)
