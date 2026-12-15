package com.example.ui.components

/**
 * Damping ratio for the labia/hood spring after a touch is released.
 *
 * Shipped tissue settles with almost no overshoot. The experimental vulva uses a lower ratio, so soft
 * tissue overshoots its rest pose a little and settles (follow-through) instead of stopping dead.
 * [resistanceNorm] is the elasticity resistance divided by the curve reference; stiffer tissue damps more.
 */
internal fun vulvaTissueReleaseDampingRatio(resistanceNorm: Float, experimental: Boolean): Float =
    (if (experimental) 0.50f else 0.76f) + 0.06f * resistanceNorm.coerceIn(0f, 1.5f)
