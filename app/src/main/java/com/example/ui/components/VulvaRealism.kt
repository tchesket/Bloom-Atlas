package com.example.ui.components

/**
 * Beta Lab "Vulva realism" switches. Each one turns on a single change to the vulva, so the changes can be tried and
 * kept one at a time. All off (the data-class default) is the shipped vulva, bit for bit; the app starts on [DEFAULT].
 */
data class VulvaRealism(
    /** Smaller, rounder glans set deeper, with the hood coming down over it as a rounded cowl that stays bunched above it. */
    val hoodedClitoris: Boolean = false,
    /** Pigmented inner-labia edges, satin outer faces, a small urethral papilla with a slit, a fuller rim at the opening. */
    val lifelikeTissue: Boolean = false,
    /** Spread outer labia bunch instead of flattening; inner labia stand up as a fold with a deeper groove beside them. */
    val spreadKeepsAnatomy: Boolean = false,
    /** Tissue springs back with a little overshoot when let go, and the labia swell with arousal. */
    val followThrough: Boolean = false,
    /** The labia can be pushed together a little past closed. */
    val pressTogether: Boolean = false,
    /** The tissue under the finger follows it in any direction. */
    val pullUnderFinger: Boolean = false,
    /** Inner labia rise from the vestibule as slopes, without the cliff along the left one. */
    val smoothInnerLabia: Boolean = false,
    /** Ruffled, uneven inner-labia edges and small folds running from under the clitoris. */
    val ruffledEdges: Boolean = false,
    /** Uneven tissue tags around the vaginal opening, soft folds just inside, a hollow above the fourchette. */
    val openingDetail: Boolean = false,
    /** Spreading parts the labia but the vaginal opening stays a closed slit: it is a potential space, not a hole. */
    val closedOpening: Boolean = false,
    /** Plumper, rounder outer labia rolling into the groove beside the inner labia, darker skin, no ripple bands. */
    val fullerOuterLabia: Boolean = false,
    /** Spreading the legs wide parts the labia a little; closing the legs presses them together a little. */
    val legsMoveLabia: Boolean = false,
    /** A broader, rounder hood with a rolled free edge, and a less glassy, slightly darker glans in deeper shadow. */
    val naturalHood: Boolean = false,
    /**
     * Textured, satin tissue: fine grain, soft folds, scattered glints and colour mottling on the vestibule and inner
     * labia; pores and fine crinkle instead of horizontal bands on the outer labia and mons.
     */
    val tissueTexture: Boolean = false,
    /** Uneven radial folds and a puckered centre at the anus, with a gradual pigment ring instead of a regular star. */
    val analDetail: Boolean = false,
    /** At rest the labia sit a little closer together; a full spread still opens them as far as before. */
    val closerRest: Boolean = false,
    /**
     * Beta: the vaginal canal behind the opening, a tube with folded walls ending at the cervix, so a gaping opening
     * shows the canal instead of a dark hole. At rest the opening is a shut slit, showing the canal only as it parts.
     */
    val vaginalCanal: Boolean = false,
    /** A shallower vestibule whose sides slope gently up to the inner labia, instead of a deep, steep-walled trench. */
    val shallowVestibule: Boolean = false,
    /** The inner labia rise smoothly out of the vestibule floor, without a see-through band or seam line at their base. */
    val seamlessInnerLabia: Boolean = false,
    /**
     * A detailed vestibule floor in place of the even creases: branching mucosal folds fanning out from the opening,
     * small papillae near its rim, folds round the urethra, gland openings, fine capillaries and uneven sheen.
     */
    val vestibuleDetail: Boolean = false,
    /** Smooth symmetric clitoral hood cowl without midline step discontinuity, shelf creases, or glans-drape kinks. */
    val smoothClitoralHood: Boolean = false,
    /** Fleshy, rounded inner-labia cross-sections, fuller wings, and softer outer-labia medial roll. */
    val fleshyLabialContours: Boolean = false,
    /** Organic, non-uniform vestibule contour free of longitudinal ridges and parallel rails while preserving concavity. */
    val organicVestibule: Boolean = false,
    /** Seamless normal, material, and alpha transitions across medial labial roots, outer skirt, hood-mons, and glans base. */
    val seamlessTransitions: Boolean = false,
    /** Natural domain-warped curved pubic hair strands without grid repetition or angular sine-wave kinks. */
    val naturalPubicHair: Boolean = false,
    /** Refined pelvic shading and bounded specular highlights preserving skin microtexture and pigmentation. */
    val refinedVulvaShading: Boolean = false,
    /**
     * Beta: on her back, the vulva and the vaginal canal sit as on an exam table: the vulva faces down toward her feet
     * at about 40° and sits lower, close above the anus, and the canal runs up toward her lower back. See [OnBackTilt].
     */
    val onBackExamAngle: Boolean = false,
    /**
     * Beta: on her back, the vulva, perineum and vaginal canal sit where the all-fours pose puts them ([AllFoursPelvis],
     * legs open): the vulva faces down toward her feet, just above the anus, and the canal runs toward her head and a
     * little toward the table. Wins over [onBackExamAngle]. See [OnBackTilt.allFoursPlacement].
     */
    val onBackAllFoursPlacement: Boolean = false,
    /**
     * Beta (pelvis joint, in progress): one pelvis for every pose. On her back her pelvis (the vulva, perineum, anus,
     * cleft and canal) turns as one piece toward her feet, and each point's share of the turn is read from where it
     * lies at rest (its bind position), so a leg pose never drags skin into or out of it. On all fours her pelvis and
     * legs stay exactly as the approved all-fours shape and only her trunk changes: blended toward her spine bent along
     * its length ([PelvisJoint.allFoursTrunk]). Wins over [onBackExamAngle] and [onBackAllFoursPlacement]. See
     * [PelvisJoint].
     */
    val pelvisJoint: Boolean = false,
    /**
     * Not a Beta Lab switch: on while the leg sliders on all fours pose her ([LegControls]; needs [pelvisJoint], on all fours): her legs posed by joint angles
     * ([VulvaDeformationState.freeLegPose]) instead of the position's name, her body one blend between the pelvis joint
     * on her back and her trunk on all fours. See [FreeLegPose].
     */
    val freePose: Boolean = false,
) {
    /** How many switches are on ([freePose] is a pose, set from the Movements menu, not a switch). */
    val enabledCount: Int
        get() = listOf(
            hoodedClitoris, lifelikeTissue, spreadKeepsAnatomy, followThrough, pressTogether,
            pullUnderFinger, smoothInnerLabia, ruffledEdges, openingDetail, closedOpening, fullerOuterLabia,
            legsMoveLabia, naturalHood, tissueTexture, analDetail, closerRest, vaginalCanal, shallowVestibule,
            seamlessInnerLabia, vestibuleDetail, smoothClitoralHood, fleshyLabialContours, organicVestibule,
            seamlessTransitions, naturalPubicHair, refinedVulvaShading, onBackExamAngle, onBackAllFoursPlacement,
            pelvisJoint
        ).count { it }

    companion object {
        /** Every switch on, except the free pose ([freePose]), which changes her pose rather than her look. */
        val ALL = VulvaRealism(
            hoodedClitoris = true, lifelikeTissue = true, spreadKeepsAnatomy = true, followThrough = true,
            pressTogether = true, pullUnderFinger = true, smoothInnerLabia = true, ruffledEdges = true,
            openingDetail = true, closedOpening = true, fullerOuterLabia = true,
            legsMoveLabia = true, naturalHood = true, tissueTexture = true, analDetail = true, closerRest = true,
            vaginalCanal = true, shallowVestibule = true, seamlessInnerLabia = true, vestibuleDetail = true,
            smoothClitoralHood = true, fleshyLabialContours = true, organicVestibule = true,
            seamlessTransitions = true, naturalPubicHair = true, refinedVulvaShading = true, onBackExamAngle = true,
            onBackAllFoursPlacement = true, pelvisJoint = true
        )

        /**
         * What the app starts with: every switch on except the smoother inner labia, the organic vestibule contour and
         * the two on-back placements (the exam angle and the all-fours placement), which the pelvis joint replaces
         * (the free pose is off too).
         */
        val DEFAULT = ALL.copy(
            smoothInnerLabia = false, organicVestibule = false, onBackExamAngle = false, onBackAllFoursPlacement = false
        )
    }
}
// AI Studio sync refresh 2026-12-22
