package com.example.ui.components

/** Heads selectable from the Beta "Heads" picker. */
enum class HeadVariant(val label: String, val subtitle: String, val available: Boolean) {
    MAKEHUMAN("MakeHuman (new)", "Realistic textured head (static for now)", true),
    V84_REFINED("Refined v84 (current)", "Today's default head", true),
    V84_REFINED_BASELINE("Refined v84 (baseline)", "Pre-refinement v84 snapshot", true),
    V84_ORIGINAL("Original v84", "v84 as it was before the recent face work", true),
    V83("v83", "Anatomical portrait face sculpt", true),
    LEGACY("Legacy", "The head from before v83 (what \"All off\" gives)", true),
}

/** Head-related beta flags a [HeadVariant] maps onto. */
data class HeadFlags(
    val v84: Boolean,
    val v83: Boolean,
    val v84Original: Boolean,
    val makeHuman: Boolean = false,
    val v84RefinedBaseline: Boolean = false
)

/**
 * v84 variants keep v83 on beneath them, exactly as the default session does today (v83 is the fallback
 * when v84 is off), so selecting Refined v84 reproduces the current default bit-for-bit.
 * Variants that aren't available yet behave as Refined v84.
 */
fun HeadVariant.toFlags(): HeadFlags = when {
    !available -> HeadVariant.V84_REFINED.toFlags()
    this == HeadVariant.MAKEHUMAN -> HeadFlags(v84 = true, v83 = true, v84Original = false, makeHuman = true)
    this == HeadVariant.V84_REFINED -> HeadFlags(v84 = true, v83 = true, v84Original = false)
    this == HeadVariant.V84_REFINED_BASELINE -> HeadFlags(v84 = true, v83 = true, v84Original = false, v84RefinedBaseline = true)
    this == HeadVariant.V84_ORIGINAL -> HeadFlags(v84 = true, v83 = true, v84Original = true)
    this == HeadVariant.LEGACY -> HeadFlags(v84 = false, v83 = false, v84Original = false)
    else -> HeadFlags(v84 = false, v83 = true, v84Original = false)
}

/** The variant the given flags represent; [HeadVariant.LEGACY] when no head beta is on. */
fun headVariantFor(
    v84: Boolean,
    v83: Boolean,
    v84Original: Boolean,
    makeHuman: Boolean = false,
    v84RefinedBaseline: Boolean = false
): HeadVariant = when {
    v84 && makeHuman -> HeadVariant.MAKEHUMAN
    v84 && v84Original -> HeadVariant.V84_ORIGINAL
    v84 && v84RefinedBaseline -> HeadVariant.V84_REFINED_BASELINE
    v84 -> HeadVariant.V84_REFINED
    v83 -> HeadVariant.V83
    else -> HeadVariant.LEGACY
}
// AI Studio sync refresh 2026-12-22
