package com.example.ui.components

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * High-resolution procedural 3D anatomical mesh generator featuring:
 *  1. Default Mode: organically contoured curved pelvic vignette (zero square borders)
 *  2. Beta Legs Mode: unified continuous lithotomy-posture 3D body sculpt (lower belly,
 *     sweeping inner/upper thighs, rounded buttocks, perineal body, and radially folded anus)
 *  3. Recessed Concave Vestibule: eliminates outward glossy bulging; frames a delicate
 *     urethral meatus papilla, vertical-oval vaginal orifice with hymenal rugae, frenulum
 *     ridges, and smooth posterior fourchette
 *  4. Single Continuous Labia Minora + Clitoral Hood Arch Manifold: merges left labium minus,
 *     continuous gothic-arch clitoral prepuce hood, and right labium minus into one unbroken
 *     living fold anchored flush to the exact underlying body surface height (zero floating
 *     hood gap, zero top seams, zero bottom poke-through slivers)
 *  5. Smooth Analytic-Normal Clitoral Glans: snugly tucked inside the continuous hood arch
 *     with its glistening pearl tip visibly peeking at rest and fully revealed as the arch
 *     gently rolls back on upward drag.
 *
 * Vertex layout (10 floats = 40 bytes):
 *   0..2 : position (x, y, z)
 *   3..5 : smooth 3D surface normal (nx, ny, nz)
 *   6    : mucosa factor (0 = cutaneous skin, 1 = moist inner mucosa)
 *   7    : wetness / gloss factor (0 = satin skin, 1 = glistening mucosa/glans)
 *   8    : ambient occlusion factor (0 = deep recessed cavity, 1 = exposed)
 *   9    : natural pigment & crease factor (0 = base skin, >0 = deeper natural rim pigment)
 */
data class VulvaDeformationState(
    val leftOuter: Float = 0f,
    val rightOuter: Float = 0f,
    val leftInner: Float = 0f,
    val rightInner: Float = 0f,
    val hoodRetract: Float = 0f,
    val leftBreastX: Float = 0f,
    val leftBreastY: Float = 0f,
    val rightBreastX: Float = 0f,
    val rightBreastY: Float = 0f,
    val breastSize: Float = 0.50f,
    val leftLegSpread: Float = 0f,
    val rightLegSpread: Float = 0f,
    val selfSpreadPose: Float = 0f,
    val headTurn: Float = 0f,
    val headPitch: Float = 0f,
    val eyeBlink: Float = 0f,
    val leftGluteX: Float = 0f,
    val leftGluteY: Float = 0f,
    val rightGluteX: Float = 0f,
    val rightGluteY: Float = 0f,
    /**
     * When true, reverts all Beta v1 anatomical & visual refinements (perineum, buttocks,
     * vulva seam A–F, inner labia tone/sheen, raphe, neck seam, and strand-detail hair)
     * back to the original pre-Beta v1 look.
     */
    val legacyVulvaMode: Boolean = false,
    val betaShortPerineum: Boolean = !legacyVulvaMode,
    val betaSoftButtockTable: Boolean = !legacyVulvaMode,
    val betaSmoothVulvaSeam: Boolean = !legacyVulvaMode,
    val betaBlendVulvaSeamColor: Boolean = !legacyVulvaMode,
    val betaSoftLabiaInteriorEdge: Boolean = !legacyVulvaMode,
    val betaSmoothBodyHoleCutoff: Boolean = !legacyVulvaMode,
    val betaSoftArchEdge: Boolean = !legacyVulvaMode,
    val betaWarmTransitionZone: Boolean = !legacyVulvaMode,
    val betaRefineInnerLabia: Boolean = !legacyVulvaMode,
    val betaPerinealRaphe: Boolean = !legacyVulvaMode,
    val betaSmoothNeckSeam: Boolean = !legacyVulvaMode,
    val betaSoftHair: Boolean = !legacyVulvaMode,
    /**
     * Vulva Beta v2 refinements — now baked into the live baseline (default ON whenever
     * legacyVulvaMode is false, with optimal 30% vestibular concavity). Explicit false flags
     * remain supported for historical Version 13.0 regression tests.
     */
    val betaV2SeamOnlyPolyOffset: Boolean = !legacyVulvaMode,
    val betaV2NonInvertingLabiaFold: Boolean = !legacyVulvaMode,
    val betaV2AlignedSulcus: Boolean = !legacyVulvaMode,
    val betaV2NaturalPelvicFinish: Boolean = !legacyVulvaMode,
    val betaV2BalancedUpperVulvaDepth: Boolean = !legacyVulvaMode,
    val betaV2BalancedUpperVulvaDepthWithCrest: Boolean = !legacyVulvaMode,
    val betaV2AdjustableVestibularConcavity: Boolean = !legacyVulvaMode,
    val betaV2VestibularConcavity: Float = 0.30f,
    /**
     * Vulva Beta v3 anatomical realism pass (6 independent toggles + adjustable strength,
     * all OFF by default so the baked Beta v2 baseline stays bit-for-bit identical) plus
     * proportional Breast Size Boost slider (0%..+50% above most petite).
     */
    val betaV3OrganicContinuity: Boolean = false,
    val betaV3ContinuityStrength: Float = 0.50f,
    val betaV3SoftPigmentation: Boolean = false,
    val betaV3PigmentStrength: Float = 0.50f,
    val betaV3AnatomicalAsymmetry: Boolean = false,
    val betaV3AsymmetryStrength: Float = 0.50f,
    val betaV3RegionalSurfaceDetail: Boolean = false,
    val betaV3SurfaceStrength: Float = 0.50f,
    val betaV3LabialVestibuleBlend: Boolean = false,
    val betaV3LabialBlendStrength: Float = 0.70f,
    val betaV3IntricateLabiaFolds: Boolean = false,
    val betaV3LabiaFoldsStrength: Float = 0.70f,
    /**
     * Vulva Beta v3 Option 7 (Medial Labial Root Color Continuity): strictly localized material
     * continuity at the labia minora–vestibule root (u -> 0) to eliminate the pale cutaneous bleed
     * band without altering geometry, normals, lighting, or free-edge pigmentation. OFF by default.
     */
    val betaV3MedialRootContinuity: Boolean = false,
    val betaV3MedialRootStrength: Float = 0.75f,
    val betaBreastSizeBoost: Float = 0f,
    /**
     * Lifelike Beta (Tab 2 & Tab 3) micro-behavior parameters (all 0f / false by default in
     * VulvaDeformationState so baseline head/body geometry & shading stay bit-identical).
     */
    val eyeGazeX: Float = 0f,
    val eyeGazeY: Float = 0f,
    val headRollOffset: Float = 0f,
    val hairSwayX: Float = 0f,
    val hairSwayY: Float = 0f,
    val faceWarmth: Float = 0f,
    val faceBrow: Float = 0f,
    val faceLipSoft: Float = 0f,
    val betaLifeDeepBreathsSighs: Boolean = false,
    val shoulderRelaxL: Float = 0f,
    val shoulderRelaxR: Float = 0f,
    // Tab 3 (Lifelike+) live parameters (strictly 0f when disabled)
    val eyeBlinkRightOffset: Float = 0f,
    val eyelidGazeTrack: Float = 0f,
    val swallowPhase: Float = 0f,
    val nostrilBreath: Float = 0f,
    val livingWarmth: Float = 0f,
    // Peak exertion & expressive micro-kinematics (all strictly 0f at rest for bit-identical baseline)
    val leftKneeShift: Float = 0f,
    val rightKneeShift: Float = 0f,
    val leftToeWiggle: Float = 0f,
    val rightToeWiggle: Float = 0f,
    val leftArmShift: Float = 0f,
    val rightArmShift: Float = 0f,
    val leftFingerCurl: Float = 0f,
    val rightFingerCurl: Float = 0f,
    val mouthOpen: Float = 0f,
    /**
     * Vulva Beta v3 Option 8 (v28.0 Clitoral Hood–Mons Skin Blend): smoothly harmonizes the dorsal
     * and outer clitoral hood coloration & pigmentation into the natural surrounding mons pubis skin
     * while preserving the delicate glistening inner preputial edge and clitoral glans. OFF by default.
     */
    val betaV3HoodMonsBlend: Boolean = false,
    val betaV3HoodMonsStrength: Float = 0.75f,
    /**
     * Vulva Beta v3 Option 9 (v29.0 Upper Hood–Mons Color Blend): softly blends the triangular
     * rose-brown upper hood & anterior commissure patch (center + shoulders) immediately above the
     * clitoral glans and below the pubic hair into adjacent mons skin, tracking hoodRetract while
     * explicitly excluding the glans, inner preputial rim, and vestibular floor, and preserving
     * micro-relief, fold shadow AO, and wetness. OFF by default.
     */
    val betaV3HoodMonsUpperBlend: Boolean = false,
    val betaV3HoodMonsUpperStrength: Float = 0.75f,
    /** Beta Lab "Vulva realism" switches. All off = the shipped vulva, bit for bit. */
    val vulvaRealism: VulvaRealism = VulvaRealism(),
    /**
     * Experimental vulva: local pull of each side's labia under the finger, in model units (x outward is negative
     * on the left, y up), centred on the model height where the finger first touched. Ignored unless Pull under the finger is on.
     */
    val leftPullX: Float = 0f,
    val leftPullY: Float = 0f,
    val leftPullAnchorY: Float = 0f,
    val rightPullX: Float = 0f,
    val rightPullY: Float = 0f,
    val rightPullAnchorY: Float = 0f,
    // A second finger on the same side: its own pull, grabbed at its own height (the two stretch the labium at once)
    val leftPull2X: Float = 0f,
    val leftPull2Y: Float = 0f,
    val leftPull2AnchorY: Float = 0f,
    val rightPull2X: Float = 0f,
    val rightPull2Y: Float = 0f,
    val rightPull2AnchorY: Float = 0f,
    // v27.0–v30.0 Photorealistic Visual Realism Beta toggles (all default false so baseline stays bit-identical)
    val betaRealismLayeredHair: Boolean = false,
    val betaRealismEyesAndLashes: Boolean = false,
    val betaRealismContactShadows: Boolean = false,
    val betaRealismDynamicCreases: Boolean = false,
    // v53.0 Adjustable intensity for Dynamic creases & landmarks (0..1; 0.55f conservative default softens inguinal creases)
    val betaRealismDynamicCreasesStrength: Float = 0.55f,
    val betaRealismFacialMicro: Boolean = false,
    val betaRealismSurfaceMicro: Boolean = false,
    val betaRealismHipThighSwing: Boolean = false,
    // v33.0–v35.0 Independent Vulva Beta sliders (0..1; sheen/roundness 0f default here so baseline tests stay bit-identical)
    val betaV3InnerTissueSheenStrength: Float = 0f,
    val betaV3IntroitusRoundness: Float = 0f,
    // v35.0 Peak wetness intensity multiplier (0..1; scales automatic peak viscous clear-coat & subtle vestibule trickle)
    val betaV3PeakWetnessIntensity: Float = 1.0f,
    // v74.0 Mucosal pinkness refinement (0..1; 0f default preserves baseline bit-identically)
    val betaV3MucosalPinkness: Float = 0f,
    // v75.0 Procedural Face & Hair Realism Overhaul (5 independent toggles; default false for baseline test bit-identity, ON in UI session)
    val betaV4SculptedHair: Boolean = false,
    val betaV4FacialStructure: Boolean = false,
    val betaV4EyesAndEyelids: Boolean = false,
    val betaV4MouthAndJaw: Boolean = false,
    val betaV4ProceduralSkin: Boolean = false,
    // v76.0 Natural Layered Wavy Bob & Refined Portrait Face / Oval Mouth (default false for baseline bit-identity, ON in UI session)
    val betaV5NaturalHair: Boolean = false,
    val betaV5PortraitFace: Boolean = false,
    // v80.0 Classic Blossom HD Face Polish (default false for baseline test bit-identity, ON in UI session)
    val betaClassicFacePolish: Boolean = false,
    // v81.0 Independent Classic Blossom Facial Realism Upgrades (hair 100% untouched; default false for baseline test bit-identity, ON in UI session)
    val betaV81EyelidAndEyeRealism: Boolean = false,
    val betaV81NoseAndLipMouth: Boolean = false,
    val betaV81FacialContourAndSkin: Boolean = false,
    // v82.0 Targeted Adult Facial Refinements (hair 100% untouched; default false for baseline test bit-identity, ON in UI session)
    val betaV82FacialSculptAndNose: Boolean = false,
    val betaV82EyelidEyeIntegration: Boolean = false,
    val betaV82OpenMouthAndSkin: Boolean = false,
    // v83.0 Major Procedural Anatomical Facial Sculpt Overhaul (hair 100% untouched; default false for baseline test bit-identity, ON in UI session)
    val betaV83AnatomicalFaceSculpt: Boolean = false,
    // v84.0 Milestone 1: Unified 3D Craniofacial-Cervical SDF & Feature-Conforming Quad-Loop Topology (hair untouched; OFF = v83 fallback)
    val betaV84CraniofacialSdf: Boolean = false,
    /** Beta Heads picker: build the v84 head as it was at commit 1d9e4d2. */
    val betaV84Original: Boolean = false,
    /** Beta Heads picker: recoverable pre-refinement Refined v84 baseline snapshot. */
    val betaV84RefinedBaseline: Boolean = false,
    val betaMakeHumanHead: Boolean = false,
    // v33.0 Dynamic physiological arousal wetness (0..1; ramps in pre-event, peaks at 1.0, decays over ~30s)
    val arousalWetness: Float = 0f,
    // v33.0 2-bone leg IK tremor & planted-heel contact signals (0f / false at rest)
    val leftLegTremor: Float = 0f,
    val rightLegTremor: Float = 0f,
    val leftFootPlanted: Boolean = false,
    val rightFootPlanted: Boolean = false,
    // v36.0 Beta toggles (default false in base state for regression-test isolation; ON by default in UI session)
    val betaRealismRelaxedHands: Boolean = false,
    val betaRealismSoftRestingEyes: Boolean = false,
    // v45.0 Beta toggle (OFF by default in both base state & UI session so existing behavior stays bit-identical)
    val betaRealismUpperThighPivot: Boolean = false,
    // v47.0 Separate opt-in Beta toggle (default false in base state for test isolation; ON by default in UI session v53.0)
    val betaRealismFullFrontThigh: Boolean = false,
    // v53.0–v56.0 Localized proximal medial thigh volume restoration (v55.0 baseline preserved at 0.55f / 0.0f / 0.0f)
    val betaRealismProximalMedialThighVolume: Boolean = false,
    val betaRealismProximalMedialThighVolumeStrength: Float = 0.55f,
    val betaRealismProximalMedialSuperiorReach: Float = 0.0f,
    val betaRealismProximalMedialFemoralInfluence: Float = 0.0f,
    // v57.0 Geometry-aware SDF thigh-vs-pelvis ownership (default false in base state for test isolation; ON in UI session)
    val betaRealismSdfThighOwnership: Boolean = false,
    // v58.0 Clean signed-distance anatomical thigh-pelvis ownership ring (default false in base state for test isolation; ON in UI session)
    val betaRealismCleanSdfThighRing: Boolean = false,
    // v60.0 Gluteal-femoral structural continuity (default false in base state for bit-identical v58 preservation; ON in UI session)
    val betaRealismGlutealFemoralContinuity: Boolean = false,
    // v61.0 Inferomedial gluteal & perianal soft-tissue coupling (default false in base state for bit-identical v60 preservation; ON in UI session)
    val betaRealismInferomedialGlutealCoupling: Boolean = false,
    // v62.0 Structural pelvic-thigh seam continuity, superior-medial contour shift & inferior pincer elimination (default false in base state for bit-identical v61 preservation; ON in UI session)
    val betaRealismPelvicSeamContinuity: Boolean = false,
    // v63.0 Inferior gluteal & pelvic seam reconciliation: rest-SDF cleft & bridge refill, bilateral sub-anal ownership, overlap clearance & Seam D underside discard (default false in base state for bit-identical v62 preservation; ON in UI session)
    val betaRealismInferiorGlutealReconcile: Boolean = false,
    // v64.0 Smooth C2 core mask boundary & inferior gluteal curvature refinement (default false for bit-identical v63 preservation; ON in UI session)
    val betaRealismCoreMaskSmoothAndGluteCurve: Boolean = false,
    // v64.0 Knee extension anti-compression weighting, patellar glide & knee geometric normals (default false for bit-identical v63 preservation; ON in UI session)
    val betaRealismKneeDeformationCorrection: Boolean = false,
    // v64.0 Localized pose-dependent joint volume preservation across hip, knee, shoulder & elbow (default false for bit-identical v63 preservation; ON in UI session)
    val betaRealismJointVolumePreservation: Boolean = false,
    // v64.0 Modest anterior anal landmark adjustment refining fourchette-to-anus spacing (default false for bit-identical v63 preservation; ON in UI session)
    val betaRealismPerinealProportion: Boolean = false,
    // v65.0 Inferomedial gluteal volume & dynamic soft-tissue continuity refinement (default false for bit-identical v64 preservation; ON in UI session at 75%)
    val betaRealismInferomedialGlutealVolume: Boolean = false,
    val betaRealismInferomedialGlutealVolumeStrength: Float = 0.75f,
    // v66.0 Distributed inferomedial gluteal deformation & extended-leg curvature reconciliation (default false for bit-identical v65 preservation; ON in UI session)
    val betaRealismDistributedGlutealVolume: Boolean = false,
    // v57.0–v64.0 Optional diagnostic overlay (12 modes: 0=EffectiveW, 1=RawSDF, 2=CoreMask, 3=Displacement,
    // 4=MeshParts, 5=EdgeStrain, 6=TriValidity, 7=GluteOwn, 8=Boundary, 9=AreaStrain, 10=NormalDev, 11=Joints;
    // plus wireframe & 6-stage isolation; zero cost when OFF)
    val betaDiagThighWeightHeatmap: Boolean = false,
    val betaDiagThighWeightMode: Int = 0,
    val betaDiagWireframe: Boolean = false,
    val betaDiagDeformStage: Int = 0,
    // v47.0 HR-linked clitoral engorgement fraction (0..0.60; sentinel -1f preserves legacy 0.27*arousalWetness fallback)
    val clitoralEngorgement: Float = -1f,
    // v47.0 Independent Left/Right arm poses (composable; default REST defers to legacy selfSpreadPose)
    val leftArmPose: BlossomArmPose = BlossomArmPose.REST,
    val leftArmProgress: Float = 0f,
    val rightArmPose: BlossomArmPose = BlossomArmPose.REST,
    val rightArmProgress: Float = 0f,
    // v73.0 Direct arm pose-to-pose transition channels (default REST / 1f preserves bit-identical legacy rest-to-pose behavior)
    val leftArmFromPose: BlossomArmPose = BlossomArmPose.REST,
    val leftArmTransition: Float = 1f,
    val rightArmFromPose: BlossomArmPose = BlossomArmPose.REST,
    val rightArmTransition: Float = 1f,
    // On her back, an arm posed by dragging ([BackArm]) in place of its ready-made pose (null: the ready-made pose)
    val leftBackArm: BackArm? = null,
    val rightBackArm: BackArm? = null,
    /** Her lower back bent on her back (Alpha Lab "Free movement", [LyingBend]); null: straight. */
    val lyingBack: LyingBack? = null,
    // v50.0 Independent leg extension along the exam mattress (0 = resting bent, 1 = extended with ~14 deg residual bend)
    val leftLegExtend: Float = 0f,
    val rightLegExtend: Float = 0f,
    // Frog-leg exam legs on her back (0 = off, 1 = heels drawn up together near the midline, knees fallen open)
    val frogLegs: Float = 0f,
    // On her back, each leg raised off the bed about its hip, in degrees (Alpha Lab "Free movement", [LegRaise])
    val leftLegRaise: Float = 0f,
    val rightLegRaise: Float = 0f,
    // Beta Lab free pose ([FreeLegPose]): her legs by joint angles, used only on all fours with the pelvis joint and the
    // free pose switch on ([FreeLegPose.of]).
    val freeLegPose: FreeLegPose = FreeLegPose(),
    // On her back, how far she sits partly up (0 flat, 1 the full 40°), like an exam table's raised backrest:
    // [SitUpBend]. Ignored on all fours.
    val sitUp: Float = 0f,
    // 3D butt plug accessory toggle (default false so baseline scene & tests stay bit-identical)
    val showButtPlug: Boolean = false,
    // How far the plug is drawn out (0 = seated at the neck, 1 = widest bulb in the ring); press-and-hold drag
    val buttPlugWithdraw: Float = 0f,
    // Clear speculum accessory (default false so baseline scene & tests stay bit-identical)
    val showSpeculum: Boolean = false,
    // How far it is in: 0 = tips just past the opening, 1 = tips at the vault (the blades part over the last stretch)
    val speculumInsert: Float = 0f,
    // Its built-in light, shining down the canal
    val speculumLight: Boolean = true,
    // Item in the canal instead of the speculum: BlossomCanalToyBuilder.NONE, VIBRATOR or TAMPON (default none)
    val canalToy: Int = 0,
    // How far it is in: 0 = tip just past the opening, 1 = fully in
    val canalToyInsert: Float = 0f,
    // Changes every frame while the vibrator vibrates (shakes it); 0 when still
    val canalToyBuzz: Float = 0f,
    // Blood the tampon has picked up (0 clean .. 1 soaked), a little more each time it is pulled out
    val canalToyStain: Float = 0f,
    // How wet the item is from her (0 dry .. 1 coated), and the length of it that has been inside her (its deepest
    // tip depth past the opening); the penis's throb as it comes (0..1)
    val canalToyWet: Float = 0f,
    val canalToyWetReach: Float = 0f,
    val canalToyThrob: Float = 0f,
    // "Urinate" action: how hard the stream runs (0 none .. 1 full), its animation clock (s), and the puddle (0..1)
    val urineFlow: Float = 0f,
    val urinePhase: Float = 0f,
    val urinePuddle: Float = 0f,
    // "Creampie" action: how much semen has come out (0..1), how far its run has crept down the perineum (0..1),
    // a gush swelling the pool at the opening (0..1), and its clock (s)
    val creampieAmount: Float = 0f,
    val creampieFront: Float = 0f,
    val creampiePulse: Float = 0f,
    val creampiePhase: Float = 0f,
    /** Seconds since the penis started to come (its spurts and the drop at its tip), or -1 when it is not. */
    val penisSpurtT: Float = -1f,
    // Fitted 3D bra toggle (default false so baseline scene & tests stay bit-identical)
    val showBra: Boolean = false,
    // Gentle small-circle self-touch kinematics for BlossomArmPose.RUB_CLITORIS
    val clitoralRubAngleRad: Float = 0f,
    val clitoralRubRadiusScale: Float = 0f,
    val astra: AstraOptions = AstraOptions(),
    /** Examination position: false = On Back (supine lithotomy default), true = All Fours (hands & knees). */
    val toesTucked: Boolean = false,
    val supportLevel: Float = 0f,
    val allFoursMode: Boolean = false
)

data class AstraOptions(
    val hands: Boolean = false,
    val feet: Boolean = false,
    val asymmetry: Boolean = false,
    val face: Boolean = false,
    val softShoulders: Boolean = false,
    val chestBlend: Boolean = false,
    val bodyRealism: Boolean = false,
    val unloadAllFours: Boolean = false
) {
    val activeCount: Int get() = (if (hands) 1 else 0) + (if (feet) 1 else 0) +
        (if (asymmetry) 1 else 0) + (if (face) 1 else 0) +
        (if (softShoulders) 1 else 0) + (if (chestBlend) 1 else 0) + (if (bodyRealism) 1 else 0) +
        (if (unloadAllFours) 1 else 0)

    companion object {
        /** Every Astra switch on: what the app starts with (All off turns them off). */
        val ALL = AstraOptions(
            hands = true, feet = true, asymmetry = true, face = true,
            softShoulders = true, chestBlend = true, bodyRealism = true, unloadAllFours = true
        )
    }
}

class DynamicGlMesh(
    val vertexCount: Int,
    val indexCount: Int
) {
    val usesIntIndices: Boolean = vertexCount > 65535
    /** Optional static texture coordinates, 2 floats per vertex (only the MakeHuman head and lashes have them). */
    var uvData: FloatArray? = null
    val vertexData: FloatArray = FloatArray(vertexCount * FLOATS_PER_VERTEX)
    val vertexBuffer: FloatBuffer = ByteBuffer.allocateDirect(vertexData.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
    val indexBuffer: ShortBuffer = ByteBuffer.allocateDirect(if (usesIntIndices) 0 else indexCount * 2)
        .order(ByteOrder.nativeOrder())
        .asShortBuffer()
    val intIndexBuffer: IntBuffer? = if (usesIntIndices) {
        ByteBuffer.allocateDirect(indexCount * 4)
            .order(ByteOrder.nativeOrder())
            .asIntBuffer()
    } else {
        null
    }

    // Version counters for GPU VBO/IBO dirty uploads + world-space AABB for exact conservative frustum culling
    @Volatile
    var vertexVersion: Int = 1
        private set

    @Volatile
    var indexVersion: Int = 1
        private set

    var minX: Float = -10f
        private set
    var maxX: Float = 10f
        private set
    var minY: Float = -10f
        private set
    var maxY: Float = 10f
        private set
    var minZ: Float = -10f
        private set
    var maxZ: Float = 10f
        private set

    fun commitVertices() {
        var loX = Float.POSITIVE_INFINITY
        var hiX = Float.NEGATIVE_INFINITY
        var loY = Float.POSITIVE_INFINITY
        var hiY = Float.NEGATIVE_INFINITY
        var loZ = Float.POSITIVE_INFINITY
        var hiZ = Float.NEGATIVE_INFINITY
        val data = vertexData
        var i = 0
        val limit = vertexCount * FLOATS_PER_VERTEX
        while (i < limit) {
            val x = data[i]
            val y = data[i + 1]
            val z = data[i + 2]
            if (x < loX) loX = x
            if (x > hiX) hiX = x
            if (y < loY) loY = y
            if (y > hiY) hiY = y
            if (z < loZ) loZ = z
            if (z > hiZ) hiZ = z
            i += FLOATS_PER_VERTEX
        }
        if (loX <= hiX) {
            minX = loX; maxX = hiX
            minY = loY; maxY = hiY
            minZ = loZ; maxZ = hiZ
        }
        vertexBuffer.position(0)
        vertexBuffer.put(data)
        vertexBuffer.position(0)
        vertexVersion++
    }

    fun commitVerticesSparse(dirtyVertices: IntArray, dirtyCount: Int) {
        if (dirtyCount <= 0) return
        var loX = Float.POSITIVE_INFINITY
        var hiX = Float.NEGATIVE_INFINITY
        var loY = Float.POSITIVE_INFINITY
        var hiY = Float.NEGATIVE_INFINITY
        var loZ = Float.POSITIVE_INFINITY
        var hiZ = Float.NEGATIVE_INFINITY
        val data = vertexData
        var i = 0
        val limit = vertexCount * FLOATS_PER_VERTEX
        while (i < limit) {
            val x = data[i]
            val y = data[i + 1]
            val z = data[i + 2]
            if (x < loX) loX = x
            if (x > hiX) hiX = x
            if (y < loY) loY = y
            if (y > hiY) hiY = y
            if (z < loZ) loZ = z
            if (z > hiZ) hiZ = z
            i += FLOATS_PER_VERTEX
        }
        if (loX <= hiX) {
            minX = loX; maxX = hiX
            minY = loY; maxY = hiY
            minZ = loZ; maxZ = hiZ
        }
        for (k in 0 until dirtyCount) {
            val base = dirtyVertices[k] * FLOATS_PER_VERTEX
            vertexBuffer.position(base)
            vertexBuffer.put(data, base, FLOATS_PER_VERTEX)
        }
        vertexBuffer.position(0)
        vertexVersion++
    }

    fun setIndices(indices: ShortArray) {
        indexBuffer.position(0)
        indexBuffer.put(indices)
        indexBuffer.position(0)
        indexVersion++
    }

    fun setIntIndices(indices: IntArray) {
        val ib = requireNotNull(intIndexBuffer) { "DynamicGlMesh($vertexCount) does not use 32-bit int indices" }
        ib.position(0)
        ib.put(indices)
        ib.position(0)
        indexVersion++
    }

    companion object {
        const val FLOATS_PER_VERTEX = 10
        const val STRIDE_BYTES = FLOATS_PER_VERTEX * 4
    }
}

internal class VulvaSurfaceSample(
    var dz: Float = 0f,
    var mucosa: Float = 0f,
    var wetness: Float = 0f,
    var ao: Float = 1f,
    var pigment: Float = 0f
)

class VulvaAnatomySceneMesh(
    initialState: VulvaDeformationState = VulvaDeformationState(),
    includeLithotomyBody: Boolean = true
) {
    // 1A. Default Mode: Ultra-High-Resolution Organically Contoured Curved Pelvic Vignette (center-clustered ~0.5mm!)
    private val pelvisCols = 116
    private val pelvisRows = 132
    val pelvisMesh = DynamicGlMesh(pelvisCols * pelvisRows, (pelvisCols - 1) * (pelvisRows - 1) * 6)

    // 1B. Beta Mode: Blossom's Full Head-to-Toe Unified SDF Body + Toes + Sculpted Palms + Fingers + 20 Nails + Live Breasts + Head/Eyes/Hair + Ultra-HD Vulva Patch
    val blossomBodyMesh: DynamicGlMesh
    // Unposed bind-pose Seam D pelvic opening coordinates per vertex of blossomBodyMesh:
    // vec4(bindX / PATCH_RX, (bindY - PATCH_CENTER_Y) / PATCH_RY, bindZ, bindNz).
    // Decoupled from leg/arm/head/glute posing so inward-squeezed thighs NEVER trigger Seam D discard.
    internal val blossomBodyBindHoleData: FloatArray
    val blossomBodyBindHoleBuffer: FloatBuffer
    var blossomBodyBindHoleVersion: Int = 1
        private set
    // The vulva patch's rest position per vertex, in the body's bind encoding with w = -3 marking the patch:
    // vec4(x / PATCH_RX, (y - PATCH_CENTER_Y) / PATCH_RY, z, -3), from the leg rig's rest snapshot of the patch. Her leg
    // rig moves the patch (with the full-front thigh, the app's default), so the pelvis joint ([PelvisJoint]) reads the
    // patch's share of its turn on her back, and of its trunk blend on all fours, where it rests, as it does the body's,
    // and the seam between them stays closed. Empty until the leg rig has that snapshot.
    internal var blossomVulvaPatchBindData: FloatArray = FloatArray(0)
        private set
    var blossomVulvaPatchBindBuffer: FloatBuffer? = null
        private set
    var blossomVulvaPatchBindVersion: Int = 0
        private set
    val blossomToesMesh: DynamicGlMesh
    val blossomPalmsMesh: DynamicGlMesh
    val blossomHandsMesh: DynamicGlMesh
    val blossomNailsMesh: DynamicGlMesh
    internal val blossomLegSkinCache: BlossomSdfBodyBuilder.LegSkinCache
    internal val blossomGluteSkinCache: BlossomSdfBodyBuilder.GluteSkinCache
    internal val blossomPelvisBetaCache: BlossomSdfBodyBuilder.PelvisBetaCache
    internal val blossomArmSkinCache: BlossomArmIkRig.ArmSkinCache
    internal var blossomHeadRigCache: BlossomUpperBodyBuilder.HeadRigCache
    internal var blossomHeadNeckHairBetaCache: BlossomUpperBodyBuilder.HeadNeckHairBetaCache
    private var lastAppliedLeftLegSpread = Float.NaN
    private var lastAppliedRightLegSpread = Float.NaN
    private var lastAppliedLeftKneeShift = Float.NaN
    private var lastAppliedRightKneeShift = Float.NaN
    private var lastAppliedLeftToeWiggle = Float.NaN
    private var lastAppliedRightToeWiggle = Float.NaN
    private var lastAppliedBetaRealismHipThighSwing: Boolean? = null
    private var lastAppliedBetaRealismUpperThighPivot: Boolean? = null
    private var lastAppliedBetaRealismFullFrontThigh: Boolean? = null
    private var lastAppliedBetaRealismProximalMedialThighVolume: Boolean? = null
    private var lastAppliedBetaRealismProximalMedialThighVolumeStrength = Float.NaN
    private var lastAppliedBetaRealismProximalMedialSuperiorReach = Float.NaN
    private var lastAppliedBetaRealismProximalMedialFemoralInfluence = Float.NaN
    private var lastAppliedBetaRealismSdfThighOwnership: Boolean? = null
    private var lastAppliedBetaRealismCleanSdfThighRing: Boolean? = null
    private var lastAppliedBetaRealismGlutealFemoralContinuity: Boolean? = null
    private var lastAppliedBetaRealismInferomedialGlutealCoupling: Boolean? = null
    private var lastAppliedBetaRealismPelvicSeamContinuity: Boolean? = null
    private var lastAppliedBetaRealismInferiorGlutealReconcile: Boolean? = null
    private var lastAppliedBetaRealismCoreMaskSmoothAndGluteCurve: Boolean? = null
    private var lastAppliedBetaRealismKneeDeformationCorrection: Boolean? = null
    private var lastAppliedBetaRealismJointVolumePreservation: Boolean? = null
    private var lastAppliedBetaRealismInferomedialGlutealVolume: Boolean? = null
    private var lastAppliedBetaRealismInferomedialGlutealVolumeStrength = Float.NaN
    private var lastAppliedBetaRealismDistributedGlutealVolume: Boolean? = null
    private var lastAppliedArmJointVolumePreservation: Boolean? = null
    private val mattressContact: BlossomMattressContact
    private var lastToesTucked = false
    private var lastSupportLevel = 0f
    private var lastAppliedAllFoursMode: Boolean = false
    private var lastAppliedDiagWeightHeatmap: Boolean = false
    private var lastAppliedDiagWeightMode: Int = -1
    private var lastAppliedDiagDeformStage: Int = 0
    private var savedBodyDiagPigment: FloatArray? = null
    private var savedPatchDiagPigment: FloatArray? = null
    private var savedOtherDiagPigments: java.util.IdentityHashMap<DynamicGlMesh, FloatArray>? = null
    private var lastAppliedPatchFullFrontThigh: Boolean = false
    private var lastAppliedLeftLegTremor = Float.NaN
    private var lastAppliedRightLegTremor = Float.NaN
    private var lastAppliedLeftFootPlanted: Boolean? = null
    private var lastAppliedRightFootPlanted: Boolean? = null
    private var lastAppliedLeftLegExtend = Float.NaN
    private var lastAppliedRightLegExtend = Float.NaN
    private var lastAppliedFrogLegs = Float.NaN
    private var lastAppliedLeftLegRaise = Float.NaN
    private var lastAppliedRightLegRaise = Float.NaN
    private var lastAppliedFreePose: FreeLegPose? = null
    private var lastAppliedArmFreePose: FreeLegPose? = null
    private var lastAppliedLeftBackArm: BackArm? = null
    private var lastAppliedRightBackArm: BackArm? = null
    private var lastAppliedBackArmThighs: List<BlossomArmIkRig.Vec3>? = null
    /** The all-fours table as built, and the ground it was last laid on ([placeTable]). */
    private var allFoursCushionRest: FloatArray? = null
    private var lastTableGround: Ground = Ground.ALL_FOURS
    private val TABLE_BELOW_GROUND = 0.006f
    private val GROUND_PASSES = 5
    /** The most rolls of a lying or sitting pose, and the cosine of a turn too small to pose her again for (.5 degrees). */
    private val ROLLS = 4
    private val STILL = 0.99996f

    /**
     * Lays the all-fours table on [g]: turned from the table's own frame onto the ground's and moved so the point of
     * the plane under her pelvis stays under it; back as built on all fours.
     */
    private fun placeTable(mesh: DynamicGlMesh, g: Ground) {
        val rest = allFoursCushionRest ?: mesh.vertexData.copyOf().also { allFoursCushionRest = it }
        val d = mesh.vertexData
        rest.copyInto(d)
        if (!g.isAllFours) {
            val r = FloatArray(9)
            g.turnFromAllFours(r)
            val a = Ground.ALL_FOURS
            val ca = a.clear(0f, 0.5f, 0f)
            // Just below the ground: what carries her touches the ground itself ([FreeSupport]).
            val cg = g.clear(0f, 0.5f, 0f) + TABLE_BELOW_GROUND
            val ax = -a.upX * ca; val ay = 0.5f - a.upY * ca; val az = -a.upZ * ca
            val gx = -g.upX * cg; val gy = 0.5f - g.upY * cg; val gz = -g.upZ * cg
            val st = DynamicGlMesh.FLOATS_PER_VERTEX
            for (i in 0 until mesh.vertexCount) {
                val o = i * st
                val px = rest[o] - ax; val py = rest[o + 1] - ay; val pz = rest[o + 2] - az
                d[o] = r[0] * px + r[1] * py + r[2] * pz + gx
                d[o + 1] = r[3] * px + r[4] * py + r[5] * pz + gy
                d[o + 2] = r[6] * px + r[7] * py + r[8] * pz + gz
                val nx = rest[o + 3]; val ny = rest[o + 4]; val nz = rest[o + 5]
                d[o + 3] = r[0] * nx + r[1] * ny + r[2] * nz
                d[o + 4] = r[3] * nx + r[4] * ny + r[5] * nz
                d[o + 5] = r[6] * nx + r[7] * ny + r[8] * nz
            }
        }
        mesh.commitVertices()
    }
    internal val blossomLegHeelTracker = BlossomLegIkRig.PlantedHeelTracker()
    @Volatile
    internal var legShadowContact: BlossomLegIkRig.LegShadowContact = BlossomLegIkRig.defaultRestLegShadowContact()
    private var lastAppliedLeftGluteX = Float.NaN
    private var lastAppliedLeftGluteY = Float.NaN
    private var lastAppliedRightGluteX = Float.NaN
    private var lastAppliedRightGluteY = Float.NaN
    private var lastAppliedSelfSpreadPose = Float.NaN
    private var lastAppliedLeftArmPose: BlossomArmPose? = null
    private var lastAppliedLeftArmProgress = Float.NaN
    private var lastAppliedLeftArmFromPose: BlossomArmPose? = null
    private var lastAppliedLeftArmTransition = Float.NaN
    private var lastAppliedRightArmPose: BlossomArmPose? = null
    private var lastAppliedRightArmProgress = Float.NaN
    private var lastAppliedRightArmFromPose: BlossomArmPose? = null
    private var lastAppliedRightArmTransition = Float.NaN
    private var lastAppliedArmLeftOuter = Float.NaN
    private var lastAppliedArmRightOuter = Float.NaN
    private var lastAppliedLeftArmShift = Float.NaN
    private var lastAppliedRightArmShift = Float.NaN
    private var lastAppliedLeftFingerCurl = Float.NaN
    private var lastAppliedRightFingerCurl = Float.NaN
    private var lastAppliedArmBreastSize = Float.NaN
    private var lastAppliedArmBreastBoost = Float.NaN
    private var lastAppliedArmLeftBreastX = Float.NaN
    private var lastAppliedArmLeftBreastY = Float.NaN
    private var lastAppliedArmRightBreastX = Float.NaN
    private var lastAppliedArmRightBreastY = Float.NaN
    private var lastAppliedArmHeadTurn = Float.NaN
    private var lastAppliedArmHeadPitch = Float.NaN
    private var lastAppliedArmSitUpAngle = 0f
    private var lastAppliedArmLying: LyingBend? = null
    private var lastAppliedArmHeadRoll = Float.NaN
    private var lastAppliedClitoralRubAngleRad = Float.NaN
    private var lastAppliedClitoralRubRadiusScale = Float.NaN
    private var lastAppliedHeadTurn = Float.NaN
    private var lastAppliedHeadPitch = Float.NaN
    private var lastAppliedEyeBlink = Float.NaN
    private var lastAppliedEyeBlinkRightOffset = Float.NaN
    private var lastAppliedEyelidGazeTrack = Float.NaN
    private var lastAppliedEyeGazeX = Float.NaN
    private var lastAppliedEyeGazeY = Float.NaN
    private var lastAppliedHeadRollOffset = Float.NaN
    private var lastAppliedHairSwayX = Float.NaN
    private var lastAppliedHairSwayY = Float.NaN
    private var lastAppliedFaceWarmth = Float.NaN
    private var lastAppliedFaceBrow = Float.NaN
    private var lastAppliedFaceLipSoft = Float.NaN
    private var lastAppliedSwallowPhase = Float.NaN
    private var lastAppliedNostrilBreath = Float.NaN
    private var lastAppliedMouthOpen = Float.NaN
    private var lastAppliedBreastLeftX = Float.NaN
    private var lastAppliedBreastLeftY = Float.NaN
    private var lastAppliedBreastRightX = Float.NaN
    private var lastAppliedBreastRightY = Float.NaN
    private var lastAppliedBreastSize = Float.NaN
    private var lastAppliedBreastSizeBoost = Float.NaN
    // The breasts' armpit tail, carried with the skin under it while an arm is raised (see [followBreastTailToArms]).
    private var breastTail: BreastTailFollow? = null
    private var breastTailDirty = true
    private var lastVulvaLeftOuter = Float.NaN
    private var lastVulvaRightOuter = Float.NaN
    private var lastVulvaLeftInner = Float.NaN
    private var lastVulvaRightInner = Float.NaN
    private var lastVulvaHoodRetract = Float.NaN
    private var lastVulvaGluteLX = Float.NaN
    private var lastVulvaGluteLY = Float.NaN
    private var lastVulvaGluteRX = Float.NaN
    private var lastVulvaGluteRY = Float.NaN
    private var lastVulvaLithotomy: Boolean? = null
    private var lastVulvaShortPerineum = false
    private var lastVulvaPerinealProportion = false
    private var lastVulvaSmoothSeam = false
    private var lastVulvaBlendSeamColor = false
    private var lastVulvaSoftInterior = false
    private var lastVulvaSoftArchEdge = false
    private var lastVulvaRaphe = false
    private var lastVulvaBetaV2SeamOnlyPolyOffset = false
    private var lastVulvaBetaV2NonInvertingLabiaFold = false
    private var lastVulvaBetaV2AlignedSulcus = false
    private var lastVulvaBetaV2BalancedUpperVulvaDepth = false
    private var lastVulvaBetaV2BalancedUpperVulvaDepthWithCrest = false
    private var lastVulvaBetaV2AdjustableVestibularConcavity = false
    private var lastVulvaBetaV2VestibularConcavity = Float.NaN
    private var lastVulvaBetaV3OrganicContinuity = false
    private var lastVulvaBetaV3ContinuityStrength = Float.NaN
    private var lastVulvaBetaV3AnatomicalAsymmetry = false
    private var lastVulvaBetaV3AsymmetryStrength = Float.NaN
    private var lastVulvaBetaV3RegionalSurfaceDetail = false
    private var lastVulvaBetaV3SurfaceStrength = Float.NaN
    private var lastVulvaBetaV3LabialVestibuleBlend = false
    private var lastVulvaBetaV3LabialBlendStrength = Float.NaN
    private var lastVulvaBetaV3IntricateLabiaFolds = false
    private var lastVulvaBetaV3LabiaFoldsStrength = Float.NaN
    private var lastVulvaBetaV3MedialRootContinuity = false
    private var lastVulvaBetaV3MedialRootStrength = Float.NaN
    private var lastVulvaBetaV3HoodMonsBlend = false
    private var lastVulvaBetaV3HoodMonsStrength = Float.NaN
    private var lastVulvaBetaV3HoodMonsUpperBlend = false
    private var lastVulvaBetaV3HoodMonsUpperStrength = Float.NaN
    private var lastVulvaRealism = VulvaRealism()
    private val lastLabiaPull = FloatArray(12)
    private var lastVulvaBetaV3IntroitusRoundness = Float.NaN
    private var lastVulvaSelfSpreadPose = Float.NaN
    private var lastVulvaRubW = 0f
    private var lastVulvaRubAngle = 0f
    private var lastVulvaRubScale = 0f

    /** True when the rub dent moved or its contact weight changed since the last vulva rebuild. */
    private fun rubContactChanged(s: VulvaDeformationState): Boolean {
        val w = clitoralRubContactWeight(s)
        if (w <= 1e-5f) return lastVulvaRubW > 1e-5f
        return w != lastVulvaRubW || s.clitoralRubAngleRad != lastVulvaRubAngle || s.clitoralRubRadiusScale != lastVulvaRubScale
    }
    private var lastBetaShortPerineum = false
    private var lastBetaSoftButtockTable = false
    private var lastBetaSmoothVulvaSeam = false
    private var lastBetaBlendVulvaSeamColor = false
    private var lastBetaInferiorGlutealReconcile = false
    private var lastBetaPerinealProportion = false
    private var lastBetaSmoothNeckSeam = false
    private var lastBetaSoftHair = false
    private var lastBetaV4SculptedHair = false
    private var lastBetaV4FacialStructure = false
    private var lastBetaV4EyesAndEyelids = false
    private var lastBetaV4MouthAndJaw = false
    private var lastBetaV5NaturalHair = false
    private var lastBetaV5PortraitFace = false
    private var lastBetaClassicFacePolish = false
    private var lastBetaV81EyelidAndEyeRealism = false
    private var lastBetaV81NoseAndLipMouth = false
    private var lastBetaV81FacialContourAndSkin = false
    private var lastBetaV82FacialSculptAndNose = false
    private var lastBetaV82EyelidEyeIntegration = false
    private var lastBetaV82OpenMouthAndSkin = false
    private var lastBetaV83AnatomicalFaceSculpt = false
    private var lastBetaV84CraniofacialSdf = false
    internal var v84BodyNeckStitchCache: BlossomCraniofacialV84Builder.BodyNeckStitchCache? = null
        private set
    internal var mhHeadResult: BlossomCraniofacialV84Builder.HeadV84Result? = null
        private set
    private var mhHeadRestVertexData: FloatArray? = null
    private var mhLashesMesh: DynamicGlMesh? = null
    private var mhPlacement: MakeHumanPlacement? = null
    private var mhHairMesh: DynamicGlMesh? = null
    private var mhHairWispsMesh: DynamicGlMesh? = null
    private var mhLashesRestVertexData: FloatArray? = null
    private val mhEmptyMesh = DynamicGlMesh(0, 0)
    private var lastUsedMakeHuman = false
    private var v84HeadResult: BlossomCraniofacialV84Builder.HeadV84Result? = null
    private var v84HeadRestVertexData: FloatArray? = null
    // Recoverable pre-refinement Refined v84 baseline caches
    private var lastBetaV84RefinedBaseline = false
    private var lastAstraFace = false
    private var lastAstraHands = false
    private var lastAstraAsymmetry = false
    private var lastChestBlend = false
    private var lastBodyRealism = false
    private val supportContours by lazy { AllFoursContours(blossomBodyMesh) }
    private var freePoseButtocksBuilt: FreePoseButtocks? = null
    /** Built from the rest array; built again when that array is rewritten ([syncBodyBindHoleFromMesh]). */
    internal val freePoseButtocks: FreePoseButtocks
        get() = freePoseButtocksBuilt ?: FreePoseButtocks(blossomBodyMesh, blossomBodyBindHoleData).also { freePoseButtocksBuilt = it }
    private val contours by lazy { AstraBodyContours(blossomBodyMesh, blossomBodyBindHoleData) }
    private var lastSoftShoulders = false
    private val shoulders by lazy { AstraShoulders(blossomBodyMesh, blossomBodyBindHoleData) }
    private var footContours: AstraFootContours? = null
    private var v84BaseHeadResult: BlossomCraniofacialV84Builder.HeadV84Result? = null
    private var v84BaseHeadRestVertexData: FloatArray? = null
    private var v84BaseEyelidWaterlineMesh: DynamicGlMesh? = null
    private var v84BaseMouthInteriorResult: BlossomFaceHairV4Builder.MouthInteriorBuildResult? = null
    private var v84BaseHairMesh: DynamicGlMesh? = null
    private var v84BaseHairWispsMesh: DynamicGlMesh? = null
    // Beta Heads picker "Original v84" (builders as at commit 1d9e4d2), cached separately so switching is instant
    private var lastBetaV84Original = false
    private var v84OrigBodyNeckStitchCache: BlossomCraniofacialV84OriginalBuilder.BodyNeckStitchCache? = null
    private var v84OrigHeadResult: BlossomCraniofacialV84Builder.HeadV84Result? = null
    private var v84OrigHeadRestVertexData: FloatArray? = null
    private var v84OrigEyelidWaterlineMesh: DynamicGlMesh? = null
    private var v84OrigMouthInteriorResult: BlossomFaceHairV4Builder.MouthInteriorBuildResult? = null
    private var v84OrigHairMesh: DynamicGlMesh? = null
    private var v84OrigHairWispsMesh: DynamicGlMesh? = null
    private var lastGlansArousalSwell = Float.NaN
    private var lastGlansEngorgement = Float.NaN
    // Engorgement the labia/hood arch was last built with (experimental vulva swells the arch with arousal).
    private var lastArchEngorgement = Float.NaN
    private var lastAppliedBetaRealismRelaxedHands: Boolean? = null
    private var lastAppliedBetaRealismSoftRestingEyes: Boolean? = null
    private val blossomBreastsCache: BlossomUpperBodyBuilder.BlossomBreastsCache
    val blossomBreastsMesh = DynamicGlMesh(
        BlossomUpperBodyBuilder.BREAST_COLS * BlossomUpperBodyBuilder.BREAST_ROWS * 2,
        (BlossomUpperBodyBuilder.BREAST_COLS - 1) * (BlossomUpperBodyBuilder.BREAST_ROWS - 1) * 6 * 2
    )
    var blossomHeadMesh: DynamicGlMesh
        private set
    val blossomEyesMesh: DynamicGlMesh
    private var _baselineHairMesh: DynamicGlMesh? = null
    private var _baselineHairWispsMesh: DynamicGlMesh? = null
    private fun baselineHairMesh(): DynamicGlMesh =
        _baselineHairMesh ?: BlossomUpperBodyBuilder.buildBlossomHairMesh().also { _baselineHairMesh = it }
    private fun baselineHairWispsMesh(): DynamicGlMesh =
        _baselineHairWispsMesh ?: BlossomUpperBodyBuilder.buildBlossomHairWispsMesh().also { _baselineHairWispsMesh = it }
    private var v4HairMesh: DynamicGlMesh? = null
    private var v4HairWispsMesh: DynamicGlMesh? = null
    private var v5HairMesh: DynamicGlMesh? = null
    private var v5HairWispsMesh: DynamicGlMesh? = null
    private var v83HairMesh: DynamicGlMesh? = null
    private var v83HairMeshSoftFlag: Boolean = false
    private var v83HairWispsMesh: DynamicGlMesh? = null
    private var v84HairMesh: DynamicGlMesh? = null
    private var v84HairWispsMesh: DynamicGlMesh? = null
    var blossomHairMesh: DynamicGlMesh
        private set
    var blossomHairWispsMesh: DynamicGlMesh
        private set
    var blossomEyelashesMesh: DynamicGlMesh
        private set
    private val defaultEyelashesMesh: DynamicGlMesh
    private var _v4EyelidRimsMesh: DynamicGlMesh? = null
    private fun v4EyelidRimsMesh(): DynamicGlMesh =
        _v4EyelidRimsMesh ?: BlossomFaceHairV4Builder.buildBlossomEyelidRimsMesh().also { _v4EyelidRimsMesh = it }
    private var v5EyelidRimsMesh: DynamicGlMesh? = null
    private var v81EyelidRimsMesh: DynamicGlMesh? = null
    private var v82EyelidRimsMesh: DynamicGlMesh? = null
    private var v83EyelidRimsMesh: DynamicGlMesh? = null
    private var v84EyelidWaterlineMesh: DynamicGlMesh? = null
    var blossomEyelidRimsMesh: DynamicGlMesh
        private set
    private var _v4MouthInteriorResult: BlossomFaceHairV4Builder.MouthInteriorBuildResult? = null
    private fun v4MouthInteriorResult(): BlossomFaceHairV4Builder.MouthInteriorBuildResult =
        _v4MouthInteriorResult ?: BlossomFaceHairV4Builder.buildBlossomMouthInteriorMesh().also { _v4MouthInteriorResult = it }
    private var v5MouthInteriorResult: BlossomFaceHairV4Builder.MouthInteriorBuildResult? = null
    private var v81MouthInteriorResult: BlossomFaceHairV4Builder.MouthInteriorBuildResult? = null
    private var v82MouthInteriorResult: BlossomFaceHairV4Builder.MouthInteriorBuildResult? = null
    private var v83MouthInteriorResult: BlossomFaceHairV4Builder.MouthInteriorBuildResult? = null
    private var v84MouthInteriorResult: BlossomFaceHairV4Builder.MouthInteriorBuildResult? = null
    var blossomMouthInteriorMesh: DynamicGlMesh
        private set
    private var blossomMouthInteriorJawWeights: FloatArray
    private val blossomAnteriorLut: BlossomSdfBodyBuilder.AnteriorSurfaceLut
    private var syncedAnteriorLut: BlossomSdfBodyBuilder.AnteriorSurfaceLut? = null
    private var syncedLutShortPerineum = false
    private var syncedLutSoftButtock = false
    private var syncedLutInfGluteReconcile = false
    private var syncedLutPerinealProportion = false
    private val baselineVulvaPatchCache: BlossomSdfBodyBuilder.BlossomVulvaPatchCache
    internal val blossomVulvaPatchCache = BlossomSdfBodyBuilder.BlossomVulvaPatchCache(
        BlossomSdfBodyBuilder.VULVA_PATCH_COLS,
        BlossomSdfBodyBuilder.VULVA_PATCH_ROWS
    )
    val blossomVulvaPatchMesh = DynamicGlMesh(
        BlossomSdfBodyBuilder.VULVA_PATCH_COLS * BlossomSdfBodyBuilder.VULVA_PATCH_ROWS,
        (BlossomSdfBodyBuilder.VULVA_PATCH_COLS - 1) * (BlossomSdfBodyBuilder.VULVA_PATCH_ROWS - 1) * 6
    )
    // Vulva Beta v2 Toggle 1: strictly disjoint static index partitions of blossomVulvaPatchMesh
    // separating interior triangles (max edgeR < 0.88, drawn with polygon offset OFF) from the
    // outer seam ring (max edgeR >= 0.88, drawn with Seam A polygon offset ON).
    val vulvaPatchInteriorIndexBuffer: ShortBuffer
    val vulvaPatchSeamIndexBuffer: ShortBuffer
    val vulvaPatchInteriorIndexCount: Int
    val vulvaPatchSeamIndexCount: Int
    val examCushionMesh: DynamicGlMesh
    private var allFoursExamCushionMesh: DynamicGlMesh? = null

    // 2. High-Resolution Pearl 3D Clitoral Glans (exact analytic outward normals — zero apex singularity)
    private val glansCols = 36
    private val glansRows = 30
    private val glansCosPhi = FloatArray(glansCols) { c ->
        cos((c.toFloat() / (glansCols - 1)) * (2f * PI.toFloat()))
    }
    private val glansSinPhi = FloatArray(glansCols) { c ->
        sin((c.toFloat() / (glansCols - 1)) * (2f * PI.toFloat()))
    }
    val glansMesh = DynamicGlMesh(glansCols * glansRows, (glansCols - 1) * (glansRows - 1) * 6)

    /** Beta "Vaginal canal": the tube behind the opening, drawn only while the switch is on. */
    val vaginalCanalMesh = DynamicGlMesh(CANAL_COLS * CANAL_ROWS, (CANAL_COLS - 1) * (CANAL_ROWS - 1) * 6)

    /**
     * Where the vestibule surface is cut away for the canal: (half-width, half-height, centre x, depth below which
     * to cut), around y = [CANAL_OPENING_Y]. Half-width 0 means no cut.
     */
    val vaginalCanalCut = FloatArray(4)
    var vaginalCanalVisible = false
        private set

    // 3. ULTRA-HIGH-RES CONTINUOUS LABIA MINORA + CLITORAL HOOD ARCH MANIFOLD (48x216 = 10,368 vertices!)
    //    labiaHoodArchCcwIndexBuffer supplies true outward CCW triangle winding (used in Beta v1 mode)
    //    so gl_FrontFacing == true across the entire arch; labiaHoodArchMesh.indexBuffer preserves legacy CW winding.
    internal val archCols = 48
    internal val archRows = 216
    private val archTotalIndices = (archCols - 1) * (archRows - 1) * 6
    val labiaHoodArchMesh = DynamicGlMesh(archCols * archRows, archTotalIndices)
    private val labiaHoodArchCcwIndices: ShortArray = buildGridIndices(archCols, archRows, flipWinding = true)
    val labiaHoodArchCcwIndexBuffer: ShortBuffer = ByteBuffer
        .allocateDirect(archTotalIndices * 2)
        .order(ByteOrder.nativeOrder())
        .asShortBuffer()
    // Exact Pass-1 (opaque core) and Pass-2 (feathered ~20% outer skirt) triangle subsets of the CCW arch
    // mesh so Pass 2 skips ~75% of triangles whose fragments would all be discarded (100% bit-identical output).
    private val labiaHoodArchCoreIndices = ShortArray(archTotalIndices)
    private val labiaHoodArchSkirtIndices = ShortArray(archTotalIndices)
    val labiaHoodArchCoreIndexBuffer: ShortBuffer = ByteBuffer
        .allocateDirect(archTotalIndices * 2)
        .order(ByteOrder.nativeOrder())
        .asShortBuffer()
    val labiaHoodArchSkirtIndexBuffer: ShortBuffer = ByteBuffer
        .allocateDirect(archTotalIndices * 2)
        .order(ByteOrder.nativeOrder())
        .asShortBuffer()
    var labiaHoodArchCoreIndexCount: Int = archTotalIndices
        private set
    var labiaHoodArchSkirtIndexCount: Int = 0
        private set
    var labiaHoodArchSplitVersion: Int = 1
        private set
    internal val labiaHoodArchAlphaData = FloatArray(archCols * archRows) { 1f }
    val labiaHoodArchAlphaBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(archCols * archRows * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
    var labiaHoodArchAlphaVersion: Int = 1
        private set

    // Reusable per-worker scratch storage (zero allocations per interactive drag frame + cache-line
    // padded to prevent cross-core L1 false sharing during parallel vulva patch/arch updates).
    private class WorkerScratch {
        @Suppress("unused") private val padBefore = LongArray(16)
        val detailSample = VulvaSurfaceSample()
        val detailWork = VulvaDetailWork()
        val pullScratch = FloatArray(32)
        val lutMatScratch = FloatArray(32)
        var alphaChanged = false
        @Suppress("unused") private val padAfter = LongArray(16)
    }
    private val workerCount = BlossomParallelWorkers.parallelism
    private val workerScratches = Array(workerCount) { WorkerScratch() }
    private val scratchDetailSample = workerScratches[0].detailSample
    private val detailFrameParams = VulvaDetailFrameParams()
    private val detailWork = workerScratches[0].detailWork
    private var lastDetailParamsState: VulvaDeformationState? = null
    private val archCx = FloatArray(archRows)
    private val archCy = FloatArray(archRows)
    private val archOx = FloatArray(archRows)
    private val archOy = FloatArray(archRows)
    private val archTheta = FloatArray(archRows)
    private val archFwd = FloatArray(archRows)
    private val archBwd = FloatArray(archRows)
    private val archSmoothTmp = FloatArray(archRows)
    private val archGroundZ = FloatArray(archCols * archRows)
    private val archHeightFracL = FloatArray(archCols)
    private val archHeightFracR = FloatArray(archCols)
    private val archHeightFracExpL = FloatArray(archCols)
    private val archHeightFracExpR = FloatArray(archCols)
    private val archHeightFracFleshyL = FloatArray(archCols)
    private val archHeightFracFleshyR = FloatArray(archCols)
    private val archHeightFracSmoothFleshyL = FloatArray(archCols)
    private val archHeightFracSmoothFleshyR = FloatArray(archCols)
    private var lastArchHeightFracAsymS = Float.NaN
    private var archIndicesInitialized = false
    private var activePatchEvalState = VulvaDeformationState()
    private val pullSourceScratch = workerScratches[0].pullScratch
    private val reusablePatchEvaluator = object : BlossomSdfBodyBuilder.IndexedVulvaDetailEvaluator {
        override fun evaluate(x: Float, y: Float): VulvaSurfaceSample =
            evaluateVulvaDetailDirect(x, y, activePatchEvalState, detailFrameParams, scratchDetailSample, true, detailWork, pullSourceScratch)

        override fun evaluateForWorker(workerIndex: Int, x: Float, y: Float): VulvaSurfaceSample {
            val ws = workerScratches[workerIndex.coerceIn(0, workerCount - 1)]
            return evaluateVulvaDetailDirect(
                x, y, activePatchEvalState, detailFrameParams,
                ws.detailSample, true, ws.detailWork, ws.pullScratch
            )
        }
    }
    private val archU = FloatArray(archCols) { c -> c.toFloat() / (archCols - 1) }
    private val archInnerFaceMask = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        1f - smoothStep(0.24f, 0.50f, u)
    }
    private val archOuterMucosaFalloff = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        1f - smoothStep(0.34f, 0.74f, u)
    }
    private val archHoodOuterU = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        smoothStep(0.20f, 0.58f, u)
    }
    private val archFreeEdgeRimL = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        exp(-((u - 0.37f) / 0.15f).let { it * it })
    }
    private val archFreeEdgeRimR = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        exp(-((u - 0.35f) / 0.15f).let { it * it })
    }
    private val archDorsalRidgeExp = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        exp(-((u - 0.52f) / 0.20f).let { it * it })
    }
    private val archRollFold1Exp = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        exp(-((u - 0.52f) / 0.10f).let { it * it })
    }
    private val archRollFold2Exp = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        exp(-((u - 0.72f) / 0.095f).let { it * it })
    }
    private val archSCurveL = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        if (u <= 0.37f) sin((u / 0.37f) * (PI.toFloat() * 0.5f)) else 0f
    }
    private val archSCurveR = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        if (u <= 0.35f) sin((u / 0.35f) * (PI.toFloat() * 0.5f)) else 0f
    }
    private val archEaseL = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        if (u > 0.37f) { val t = (u - 0.37f) / (1f - 0.37f); t * t * (3f - 2f * t) } else 0f
    }
    private val archEaseR = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        if (u > 0.35f) { val t = (u - 0.35f) / (1f - 0.35f); t * t * (3f - 2f * t) } else 0f
    }
    private val archShoulderSinL = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        if (u > 0.37f) { val t = (u - 0.37f) / (1f - 0.37f); sin(t * PI.toFloat()) * (1f - t) } else 0f
    }
    private val archShoulderSinR = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        if (u > 0.35f) { val t = (u - 0.35f) / (1f - 0.35f); sin(t * PI.toFloat()) * (1f - t) } else 0f
    }
    private val archInnerTangleU = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        if (u > 0.14f && u < 0.64f) smoothStep(0.14f, 0.26f, u) * (1f - smoothStep(0.36f, 0.64f, u)) else 0f
    }
    private val archBaseInnerTuck = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        -0.014f * (1f - smoothStep(0.0f, 0.16f, u))
    }
    private val archMedInnerTuck = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        -0.0038f * (1f - smoothStep(0.0f, 0.065f, u))
    }
    private val archOuterTuck = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        -0.0034f * smoothStep(0.91f, 1.0f, u)
    }
    private val archHoodDorsalU = FloatArray(archCols) { c ->
        smoothStep(0.11f, 0.34f, c.toFloat() / (archCols - 1))
    }
    private val archHoodUpperU = FloatArray(archCols) { c ->
        smoothStep(0.16f, 0.36f, c.toFloat() / (archCols - 1))
    }
    private val archRootShadowInnerU = FloatArray(archCols) { c ->
        (1f - smoothStep(0.0f, 0.22f, c.toFloat() / (archCols - 1))) * 0.26f
    }
    private val archRootShadowOuterU = FloatArray(archCols) { c ->
        smoothStep(0.62f, 0.84f, c.toFloat() / (archCols - 1)) * 0.06f
    }
    private val archSoftEdgeUAlpha = FloatArray(archCols) { c ->
        1f - smoothStep(SEAM_E_ARCH_ALPHA_U_START, SEAM_E_ARCH_ALPHA_U_END, c.toFloat() / (archCols - 1))
    }
    private val archInnerRootAlphaU = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        if (u < 0.115f) 1f - smoothStep(0.0f, 0.115f, u) else 0f
    }
    private val archAlignedRootU_L = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        if (u < 0.37f) 1f - smoothStep(0.0f, 0.37f * 0.72f, u) else 0f
    }
    private val archAlignedRootU_R = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        if (u < 0.35f) 1f - smoothStep(0.0f, 0.35f * 0.72f, u) else 0f
    }
    private val archSkirtNormalBlendU = FloatArray(archCols) { c ->
        smoothStep(0.68f, 0.90f, c.toFloat() / (archCols - 1))
    }
    private val archInnerRootNormalBlendU = FloatArray(archCols) { c ->
        1f - smoothStep(0.0f, 0.18f, c.toFloat() / (archCols - 1))
    }
    private val archHoodDorsalDomeL = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        if (u > 0.37f) Math.pow(cos(((u - 0.37f) / (1f - 0.37f)) * (PI.toFloat() * 0.5f)).coerceAtLeast(0f).toDouble(), 1.85).toFloat() else 0f
    }
    private val archHoodDorsalDomeR = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        if (u > 0.35f) Math.pow(cos(((u - 0.35f) / (1f - 0.35f)) * (PI.toFloat() * 0.5f)).coerceAtLeast(0f).toDouble(), 1.85).toFloat() else 0f
    }
    private val archCrestCushionL = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        exp(-((u - 0.37f) / 0.12f).let { it * it })
    }
    private val archCrestCushionR = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        exp(-((u - 0.35f) / 0.12f).let { it * it })
    }
    private val archRimBeadWideL = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        exp(-((u - 0.37f) / 0.075f).let { it * it })
    }
    private val archRimBeadWideR = FloatArray(archCols) { c ->
        val u = c.toFloat() / (archCols - 1)
        exp(-((u - 0.35f) / 0.075f).let { it * it })
    }
    private val archCosFoldU = FloatArray(archCols) { c -> cos((c.toFloat() / (archCols - 1)) * 5.2f) }
    private val archSinFoldU = FloatArray(archCols) { c -> sin((c.toFloat() / (archCols - 1)) * 5.2f) }
    private val archCosRippleU = FloatArray(archCols) { c -> cos((c.toFloat() / (archCols - 1)) * 4.6f) }
    private val archSinRippleU = FloatArray(archCols) { c -> sin((c.toFloat() / (archCols - 1)) * 4.6f) }

    private class VulvaDetailFrameParams {
        var avgOuter = 0f
        var avgInner = 0f
        var cavityOpen = 0f
        /** How far the vaginal opening itself parts: [cavityOpen], or a small share of it with "Closed vaginal opening". */
        var introGape = 0f
        /** The opening is a potential space: at rest its sides meet in a slit, parting only as it gapes. */
        var slitOpening = false
        /** How far the slit has parted into a hole, 0 shut .. 1 the full gaping opening. */
        var holeOpen = 1f
        /** Smallest opening radii that hold the speculum's blades (0 without it). */
        var specRx = 0f
        var specRy = 0f
        var leftSpread = 0f
        var rightSpread = 0f
        var contBase = 0f
        var asymBase = 0f
        var surfBase = 0f
        var foldBase = 0f
        var medRootBase = 0f
        var hoodMonsBase = 0f
        var hoodMonsUpperBase = 0f
        var indentW = 0f
        var rubW = 0f
        var rubX = 0f
        var rubY = 0f
        var rubTx = 0f
        var rubTy = 1f
        var rubDragX = 0f
        var rubDragY = 0f
        // Experimental local labia pulls, up to three a side applied in turn: an item's parting at the opening, then
        // each finger's pull at its own height. Entries are (x, y, anchor y); [pullLN]/[pullRN] count them.
        var pullActive = false
        val pullL = FloatArray(9)
        var pullLN = 0
        val pullR = FloatArray(9)
        var pullRN = 0
        var leftPadX = 0f
        var rightPadX = 0f
        var concavityActive = false
        var concavityC = 1f
        var concavityReduce = 0f
        var concavityDepthScale = 1f
        var useUpperFloorTaper = false
        var baseIntroRx = 0.024f
        var baseIntroRy = 0.118f
        var introGeoR = 0.055f
        var introRoundBase = 0f
        var apexY = 0.292f
        var invYSpan = 1f
        var alignedArchMaxAbsX = 0.38f
        var spreadExpand = 0f
        var upperYHighLo = 0.47f
        var upperYHighHi = 0.63f
        var invYTriSpan = 1f
    }

    private class VulvaDetailWork {
        var rubTrueX = 0f
        var rubTrueY = 0f
        var almondCurve = 0f
        var cleftSpan = 0f
        var v3PatchMask = 0f
        var contS = 0f
        var asymS = 0f
        var surfS = 0f
        var foldS = 0f
        var medRootS = 0f
        var hoodMonsS = 0f
        var hoodMonsUpperS = 0f
        var leftCrestX = 0f
        var rightCrestX = 0f
        var leftGroinX = 0f
        var rightGroinX = 0f
        var groinWeight = 0f
        var leftGroinDip = 0f
        var rightGroinDip = 0f
        var vestCenter = 0f
        var vestHalfW = 0.044f
        var vestLeftEdge = -0.044f
        var vestRightEdge = 0.044f
        var vestEllipse = 0f
        var insideVestibule = 0f
        var fullnessCurve = 0f
        var lDist2 = 0f
        var rDist2 = 0f
        var fingerPadIndentMask = 0f
        var sulcusLeftCenter = 0f
        var sulcusRightCenter = 0f
        var sulcusSigma = 0.028f
        var sulcusAoGain = 0.21f
        var sulcusL = 0f
        var sulcusR = 0f
        var uR2 = 0f
        var uSlitR2 = 0f
        var iR2 = 0f
        /** [iR2] measured against the parted hole rather than the whole opening (the same unless [VulvaDetailFrameParams.slitOpening]). */
        var iHoleR2 = 0f
        var anusShiftY = 0f
        var rapheSpan = 0f
        var anusMucosaHint = 0f
        var anusCenterAo = 0f
        var anusWetnessHint = 0f
        var anusPigmentCore = 0f
        var introRx = 0f
        var introRy = 0f
    }

    val coreMeshes: List<DynamicGlMesh> = listOf(
        pelvisMesh,
        glansMesh,
        labiaHoodArchMesh
    )

    var blossomSkinMeshes: List<DynamicGlMesh>
        private set
    val blossomEyeMeshes: List<DynamicGlMesh>
    var blossomEyelidRimMeshes: List<DynamicGlMesh>
        private set
    var blossomMouthInteriorMeshes: List<DynamicGlMesh>
        private set
    var blossomEyelashMeshes: List<DynamicGlMesh>
        private set
    var blossomHairMeshes: List<DynamicGlMesh>
        private set
    var blossomHairWispMeshes: List<DynamicGlMesh>
        private set
    val blossomNailMeshes: List<DynamicGlMesh>
    var blossomDrapeMeshes: List<DynamicGlMesh>
        private set
    var blossomButtPlugMesh: DynamicGlMesh? = null
        private set
    var blossomButtPlugMeshes: List<DynamicGlMesh> = emptyList()
        private set
    private var lastAppliedButtPlugShow = false
    private var lastVulvaButtPlugShow = false
    private var lastVulvaButtPlugWithdraw = 0f
    var blossomSpeculumMesh: DynamicGlMesh? = null
        private set
    /** The clear speculum, drawn blended after the opaque scene (legs view only, like the canal). */
    var blossomSpeculumMeshes: List<DynamicGlMesh> = emptyList()
        private set
    /** The speculum's light for the skin pass: position (xyz), beam axis (xyz), intensity (0 = off or hidden). */
    val speculumLight = FloatArray(7)
    private var speculumFrame: BlossomSpeculumBuilder.SpeculumFrame? = null
    private val specSection = FloatArray(5)
    private val canalWallPoint = FloatArray(3)
    private val canalMouth = FloatArray(CANAL_SEGMENTS * 7)
    private val canalMouthN = FloatArray(CANAL_SEGMENTS * 3)
    private var lastVulvaSpeculumShow = false
    private var lastVulvaSpeculumInsert = 0f
    /** The vibrator or tampon in the canal (opaque, legs view only), its mesh per kind, and what it was built at. */
    var blossomCanalToyMeshes: List<DynamicGlMesh> = emptyList()
        private set
    private val canalToyMeshByKind = arrayOfNulls<DynamicGlMesh>(BlossomCanalToyBuilder.PENIS + 1)
    private val canalToyWall = FloatArray(2)
    private var lastVulvaCanalToy = 0
    private var lastVulvaFreePose: FreeLegPose? = null
    private var lastVulvaCanalToyInsert = 0f
    private var lastCanalToyBuzz = 0f
    private var lastCanalToyStain = 0f
    private var lastCanalToyWet = 0f
    private var lastCanalToyWetReach = 0f
    private var lastCanalToyThrob = 0f
    /** The "Urinate" stream and puddle (blended, legs view only), and what they were last built at. */
    var blossomUrineMeshes: List<DynamicGlMesh> = emptyList()
        private set
    private var urineMesh: DynamicGlMesh? = null
    private var lastUrineFlow = 0f
    private var lastUrinePhase = 0f
    private var lastUrinePuddle = 0f
    private var urinePuddleY = Float.NaN
    private var urineAllFours = false
    /** The on-back beta the puddle was placed under ([OnBackTilt.mode]). */
    private var urineTilt = 0

    /**
     * The "Creampie" meshes (blended, legs view only): the film on the skin, then the flight off it (the spurts, and
     * the drip on all fours); and what they were last built at.
     */
    var blossomCreampieMeshes: List<DynamicGlMesh> = emptyList()
        private set
    private var creampieMesh: DynamicGlMesh? = null
    private var creampieFlightMesh: DynamicGlMesh? = null
    /** The film (pool, run and streams), built in rest shape: on all fours the renderer turns it with the skin. */
    val creampieFilmMesh: DynamicGlMesh? get() = creampieMesh
    private var creampieAllFours = false
    private var creampieFilmPhase = Float.NaN
    private var creampieDripStart = Float.NaN
    private val canalMouthRest = FloatArray(3)
    private var lastCreampie = FloatArray(6)
    var blossomBraMesh: DynamicGlMesh? = null
        private set
    var blossomBraMeshes: List<DynamicGlMesh> = emptyList()
        private set
    private var lastAppliedBraShow = false
    private var lastAppliedBraSelfSpread = Float.NaN

    init {
        pelvisMesh.setIndices(buildGridIndices(pelvisCols, pelvisRows))
        val patchIndices = buildGridIndices(
            BlossomSdfBodyBuilder.VULVA_PATCH_COLS,
            BlossomSdfBodyBuilder.VULVA_PATCH_ROWS
        )
        blossomVulvaPatchMesh.setIndices(patchIndices)
        blossomBreastsMesh.setIndices(BlossomUpperBodyBuilder.buildBreastsIndices())
        glansMesh.setIndices(buildGridIndices(glansCols, glansRows))
        labiaHoodArchMesh.setIndices(buildGridIndices(archCols, archRows))
        labiaHoodArchCcwIndexBuffer.position(0)
        labiaHoodArchCcwIndexBuffer.put(labiaHoodArchCcwIndices)
        labiaHoodArchCcwIndexBuffer.position(0)

        // Build Blossom's full head-to-toe unified watertight SDF body, limbs, sculpted palms, fingers, 20 nails, breasts, head, eyes, hair & exam cushion ONCE
        // Run independent non-body builders concurrently to overlap startup latency!
        val startWithDefaultV84 = initialState.betaV84CraniofacialSdf &&
            !initialState.betaV5PortraitFace &&
            !initialState.betaV84Original &&
            !initialState.betaV84RefinedBaseline &&
            !initialState.betaMakeHumanHead &&
            !initialState.betaV4SculptedHair &&
            !initialState.betaV5NaturalHair &&
            !initialState.betaV4EyesAndEyelids &&
            !initialState.betaV4MouthAndJaw

        val lutPatchFuture = BlossomParallelWorkers.submit {
            val anteriorLut = BlossomSdfBodyBuilder.buildAnteriorSurfaceLut()
            val patchCache = BlossomSdfBodyBuilder.buildVulvaPatchCache()
            Pair(anteriorLut, patchCache)
        }
        val limbMiscFuture = BlossomParallelWorkers.submit {
            val toes = BlossomSdfBodyBuilder.buildBlossomToesMesh()
            val palms = BlossomUpperBodyBuilder.buildBlossomPalmsMesh()
            val hands = BlossomUpperBodyBuilder.buildBlossomHandsMesh()
            val nailsPair = BlossomUpperBodyBuilder.buildBlossomNailsMesh()
            val breastsCache = BlossomUpperBodyBuilder.buildBreastsCache()
            val cushion = BlossomBodyBuilder.buildExamCushionMesh(
                buildIndices = ::buildGridIndices,
                computeNormals = ::computeGridNormals
            )
            arrayOf(toes, palms, hands, nailsPair, breastsCache, cushion)
        }
        val v84AncillaryFuture = if (startWithDefaultV84) {
            BlossomParallelWorkers.submit {
                val eyes = BlossomUpperBodyBuilder.buildBlossomEyesMesh(
                    betaV4EyesAndEyelids = false,
                    betaV5PortraitFace = false,
                    betaV84CraniofacialSdf = true,
                    convergenceRad = BlossomCraniofacialV84Builder.REFINED_EYE_CONVERGENCE_RAD
                )
                val hairCap = BlossomCraniofacialV84HairBuilder.buildV84ReferenceHairCapMesh(refinedBaseline = false)
                val hairLocks = BlossomCraniofacialV84HairBuilder.buildV84ReferenceHairLocksMesh(refinedBaseline = false)
                val waterline = BlossomCraniofacialV84FeaturesBuilder.buildV84EyelidWaterlineMesh(refinedBaseline = false)
                val mouth = BlossomCraniofacialV84FeaturesBuilder.buildV84MouthInteriorMesh(refinedBaseline = false)
                arrayOf(eyes, hairCap, hairLocks, waterline, mouth)
            }
        } else null
        val classicHeadFuture = if (!startWithDefaultV84) {
            BlossomParallelWorkers.submit {
                val head = BlossomUpperBodyBuilder.buildBlossomHeadMesh(
                    buildIndices = ::buildGridIndices,
                    computeNormals = ::computeGridNormals
                )
                val eyes = BlossomUpperBodyBuilder.buildBlossomEyesMesh()
                val hair = BlossomUpperBodyBuilder.buildBlossomHairMesh()
                val hairWisps = BlossomUpperBodyBuilder.buildBlossomHairWispsMesh()
                val lashes = BlossomUpperBodyBuilder.buildBlossomEyelashesMesh(head)
                val rims = BlossomFaceHairV4Builder.buildBlossomEyelidRimsMesh()
                val mouth = BlossomFaceHairV4Builder.buildBlossomMouthInteriorMesh()
                arrayOf(head, eyes, hair, hairWisps, lashes, rims, mouth)
            }
        } else null

        // Run body SDF on the calling thread so BlossomParallelWorkers.parallelFor utilizes all CPU cores!
        blossomBodyMesh = BlossomSdfBodyBuilder.buildUnifiedBodyMesh()

        val limbMisc = limbMiscFuture.get()
        blossomToesMesh = limbMisc[0] as DynamicGlMesh
        blossomPalmsMesh = limbMisc[1] as DynamicGlMesh
        blossomHandsMesh = limbMisc[2] as DynamicGlMesh
        @Suppress("UNCHECKED_CAST")
        val nailsPair = limbMisc[3] as Pair<DynamicGlMesh, Int>
        val (nailsMesh, toeNailStartVert) = nailsPair
        blossomNailsMesh = nailsMesh
        blossomBreastsCache = limbMisc[4] as BlossomUpperBodyBuilder.BlossomBreastsCache
        examCushionMesh = limbMisc[5] as DynamicGlMesh

        // All body-mesh cache builders use thread-safe indexBuffer.duplicate() reads -> run concurrently!
        val legGluteFuture = BlossomParallelWorkers.submit {
            val leg = BlossomSdfBodyBuilder.buildLegSkinCache(
                bodyMesh = blossomBodyMesh,
                toesMesh = blossomToesMesh,
                nailsMesh = blossomNailsMesh,
                toeNailStartVert = toeNailStartVert
            )
            val glute = BlossomSdfBodyBuilder.buildGluteSkinCache(
                bodyMesh = blossomBodyMesh,
                legCache = leg
            )
            Pair(leg, glute)
        }
        val pelvisArmStitchFuture = BlossomParallelWorkers.submit {
            val pelvis = BlossomSdfBodyBuilder.buildPelvisBetaCache(blossomBodyMesh)
            val arm = BlossomArmIkRig.buildArmSkinCache(blossomBodyMesh)
            val stitch = if (startWithDefaultV84) {
                BlossomCraniofacialV84Builder.buildBodyNeckStitchCache(blossomBodyMesh, blossomBodyMesh.vertexData)
            } else null
            Triple(pelvis, arm, stitch)
        }

        val (lutBuilt, patchBuilt) = lutPatchFuture.get()
        blossomAnteriorLut = lutBuilt
        baselineVulvaPatchCache = patchBuilt

        val seamTargetFuture = BlossomParallelWorkers.submit {
            BlossomSdfBodyBuilder.populateVulvaPatchSeamTargets(blossomBodyMesh, baselineVulvaPatchCache)
        }

        val patchEdgeR = baselineVulvaPatchCache.edgeR
        val interiorTemp = ShortArray(patchIndices.size)
        val seamTemp = ShortArray(patchIndices.size)
        var interiorCount = 0
        var seamCount = 0
        var pt = 0
        while (pt < patchIndices.size) {
            val i0 = patchIndices[pt]
            val i1 = patchIndices[pt + 1]
            val i2 = patchIndices[pt + 2]
            val maxEdgeR = max(
                patchEdgeR[i0.toInt() and 0xFFFF],
                max(patchEdgeR[i1.toInt() and 0xFFFF], patchEdgeR[i2.toInt() and 0xFFFF])
            )
            if (maxEdgeR < VULVA_PATCH_SEAM_OFFSET_EDGE_R) {
                interiorTemp[interiorCount++] = i0
                interiorTemp[interiorCount++] = i1
                interiorTemp[interiorCount++] = i2
            } else {
                seamTemp[seamCount++] = i0
                seamTemp[seamCount++] = i1
                seamTemp[seamCount++] = i2
            }
            pt += 3
        }
        vulvaPatchInteriorIndexCount = interiorCount
        vulvaPatchSeamIndexCount = seamCount
        vulvaPatchInteriorIndexBuffer = ByteBuffer
            .allocateDirect(max(1, interiorCount) * 2)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
            .apply {
                put(interiorTemp, 0, interiorCount)
                position(0)
            }
        vulvaPatchSeamIndexBuffer = ByteBuffer
            .allocateDirect(max(1, seamCount) * 2)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
            .apply {
                put(seamTemp, 0, seamCount)
                position(0)
            }

        blossomBodyBindHoleData = FloatArray(blossomBodyMesh.vertexCount * 4)
        blossomBodyBindHoleBuffer = ByteBuffer
            .allocateDirect(blossomBodyBindHoleData.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        syncBodyBindHoleFromMesh(onlyAnteriorPelvisCollar = false)

        val (legBuilt, gluteBuilt) = legGluteFuture.get()
        blossomLegSkinCache = legBuilt
        blossomGluteSkinCache = gluteBuilt
        val (pelvisBuilt, armBuilt, stitchBuilt) = pelvisArmStitchFuture.get()
        blossomPelvisBetaCache = pelvisBuilt
        blossomArmSkinCache = armBuilt
        mattressContact = BlossomMattressContact(blossomBodyMesh)
        seamTargetFuture.get()
        blossomVulvaPatchCache.copyFrom(baselineVulvaPatchCache)
        syncVulvaPatchBind()

        if (startWithDefaultV84) {
            val stitchCache = stitchBuilt!!
            v84BodyNeckStitchCache = stitchCache
            // Run v84 head SDF projection on the calling thread so parallelFor uses all CPU cores!
            val builtV84 = BlossomCraniofacialV84Builder.buildV84HeadMesh(stitchCache, refinedBaseline = false)
            v84HeadResult = builtV84
            v84HeadRestVertexData = builtV84.mesh.vertexData.copyOf()
            if (initialState.astra.face) {
                BlossomUpperBodyBuilder.applyAstraFace(builtV84.mesh)
            }
            BlossomCraniofacialV84Builder.applyBodyNeckStitch(
                bodyMesh = blossomBodyMesh,
                cache = stitchCache,
                enabled = true
            )
            syncNeckBindCoordinates(stitchCache)

            val v84Anc = v84AncillaryFuture!!.get()
            blossomHeadMesh = builtV84.mesh
            blossomEyesMesh = v84Anc[0] as DynamicGlMesh
            val builtHairCap = v84Anc[1] as DynamicGlMesh
            val builtHairLocks = v84Anc[2] as DynamicGlMesh
            val builtWaterline = v84Anc[3] as DynamicGlMesh
            val builtMouth = v84Anc[4] as BlossomFaceHairV4Builder.MouthInteriorBuildResult
            v84HairMesh = builtHairCap
            v84HairWispsMesh = builtHairLocks
            blossomHairMesh = builtHairCap
            blossomHairWispsMesh = builtHairLocks
            v84EyelidWaterlineMesh = builtWaterline
            blossomEyelidRimsMesh = builtWaterline
            v84MouthInteriorResult = builtMouth
            blossomMouthInteriorMesh = builtMouth.mesh
            blossomMouthInteriorJawWeights = builtMouth.jawWeights

            val v84Lashes = BlossomUpperBodyBuilder.buildBlossomEyelashesMesh(
                headMesh = blossomHeadMesh,
                betaV4EyesAndEyelids = false,
                betaV5PortraitFace = false,
                betaV82EyelidEyeIntegration = initialState.betaV82EyelidEyeIntegration,
                betaV83AnatomicalFaceSculpt = true,
                betaV84CraniofacialSdf = true,
                v84Original = false,
                v84RefinedBaseline = false
            )
            blossomEyelashesMesh = v84Lashes
            defaultEyelashesMesh = v84Lashes

            val (headRig, headNeckBeta) = BlossomParallelWorkers.runPair(
                taskA = {
                    BlossomUpperBodyBuilder.buildHeadRigCache(
                        bodyMesh = blossomBodyMesh,
                        headMesh = blossomHeadMesh,
                        eyesMesh = blossomEyesMesh,
                        hairMesh = blossomHairMesh,
                        hairWispsMesh = blossomHairWispsMesh,
                        eyelashesMesh = blossomEyelashesMesh,
                        betaV4EyesAndEyelids = false,
                        betaV4MouthAndJaw = false,
                        betaV5PortraitFace = false,
                        betaV81EyelidAndEyeRealism = initialState.betaV81EyelidAndEyeRealism,
                        betaV81NoseAndLipMouth = initialState.betaV81NoseAndLipMouth,
                        betaV82EyelidEyeIntegration = initialState.betaV82EyelidEyeIntegration,
                        betaV82OpenMouthAndSkin = initialState.betaV82OpenMouthAndSkin,
                        betaV83AnatomicalFaceSculpt = initialState.betaV83AnatomicalFaceSculpt,
                        betaV84CraniofacialSdf = true,
                        v84Original = false,
                        v84RefinedBaseline = false,
                        v84HeadCervicalWeights = builtV84.cervicalRotWeights,
                        v84OralSleeveDepth = builtV84.oralSleeveDepth,
                        v84OralUpperSign = builtV84.oralUpperSign,
                        v84VertexTags = builtV84.vertexTags,
                        eyelidRimsMesh = blossomEyelidRimsMesh,
                        mouthInteriorMesh = blossomMouthInteriorMesh,
                        mouthInteriorJawWeights = blossomMouthInteriorJawWeights
                    )
                },
                taskB = {
                    BlossomUpperBodyBuilder.buildHeadNeckHairBetaCache(
                        bodyMesh = blossomBodyMesh,
                        headMesh = blossomHeadMesh,
                        hairMesh = blossomHairMesh
                    )
                }
            )
            blossomHeadRigCache = headRig
            blossomHeadNeckHairBetaCache = headNeckBeta

            lastBetaV4SculptedHair = initialState.betaV4SculptedHair
            lastBetaV4FacialStructure = initialState.betaV4FacialStructure
            lastBetaV4EyesAndEyelids = initialState.betaV4EyesAndEyelids
            lastBetaV4MouthAndJaw = initialState.betaV4MouthAndJaw
            lastBetaV5NaturalHair = initialState.betaV5NaturalHair
            lastBetaV5PortraitFace = initialState.betaV5PortraitFace
            lastBetaClassicFacePolish = initialState.betaClassicFacePolish
            lastBetaV81EyelidAndEyeRealism = initialState.betaV81EyelidAndEyeRealism
            lastBetaV81NoseAndLipMouth = initialState.betaV81NoseAndLipMouth
            lastBetaV81FacialContourAndSkin = initialState.betaV81FacialContourAndSkin
            lastBetaV82FacialSculptAndNose = initialState.betaV82FacialSculptAndNose
            lastBetaV82EyelidEyeIntegration = initialState.betaV82EyelidEyeIntegration
            lastBetaV82OpenMouthAndSkin = initialState.betaV82OpenMouthAndSkin
            lastBetaV83AnatomicalFaceSculpt = initialState.betaV83AnatomicalFaceSculpt
            lastBetaV84CraniofacialSdf = true
            lastBetaV84Original = false
            lastBetaV84RefinedBaseline = false
            lastAstraFace = initialState.astra.face
            lastUsedMakeHuman = false
            lastBetaSmoothNeckSeam = initialState.betaSmoothNeckSeam
            lastBetaSoftHair = initialState.betaSoftHair
        } else {
            val classicHead = classicHeadFuture!!.get()
            blossomHeadMesh = classicHead[0] as DynamicGlMesh
            blossomEyesMesh = classicHead[1] as DynamicGlMesh
            val baseHair = classicHead[2] as DynamicGlMesh
            val baseHairWisps = classicHead[3] as DynamicGlMesh
            _baselineHairMesh = baseHair
            _baselineHairWispsMesh = baseHairWisps
            blossomHairMesh = baseHair
            blossomHairWispsMesh = baseHairWisps
            blossomEyelashesMesh = classicHead[4] as DynamicGlMesh
            defaultEyelashesMesh = blossomEyelashesMesh
            val rimsMesh = classicHead[5] as DynamicGlMesh
            _v4EyelidRimsMesh = rimsMesh
            blossomEyelidRimsMesh = rimsMesh
            val mouthRes = classicHead[6] as BlossomFaceHairV4Builder.MouthInteriorBuildResult
            _v4MouthInteriorResult = mouthRes
            blossomMouthInteriorMesh = mouthRes.mesh
            blossomMouthInteriorJawWeights = mouthRes.jawWeights

            val (headRig, headNeckBeta) = BlossomParallelWorkers.runPair(
                taskA = {
                    BlossomUpperBodyBuilder.buildHeadRigCache(
                        bodyMesh = blossomBodyMesh,
                        headMesh = blossomHeadMesh,
                        eyesMesh = blossomEyesMesh,
                        hairMesh = blossomHairMesh,
                        hairWispsMesh = blossomHairWispsMesh,
                        eyelashesMesh = blossomEyelashesMesh
                    )
                },
                taskB = {
                    BlossomUpperBodyBuilder.buildHeadNeckHairBetaCache(
                        bodyMesh = blossomBodyMesh,
                        headMesh = blossomHeadMesh,
                        hairMesh = baseHair
                    )
                }
            )
            blossomHeadRigCache = headRig
            blossomHeadNeckHairBetaCache = headNeckBeta
        }

        // v64.0 Front-to-back opaque draw order maximizes GPU Early-Z rejection in vulva close-up
        // (eliminating shaded overdraw of occluded body pixels behind vulva patch, breasts & limbs)
        // while keeping labiaHoodArchMesh last so its Pass 2 alpha-blended skirt composites over skin.
        vaginalCanalMesh.setIndices(buildGridIndices(CANAL_COLS, CANAL_ROWS))
        blossomSkinMeshes = skinMeshList()
        blossomEyeMeshes = listOf(blossomEyesMesh)
        blossomEyelidRimMeshes = listOf(blossomEyelidRimsMesh)
        blossomMouthInteriorMeshes = listOf(blossomMouthInteriorMesh)
        blossomEyelashMeshes = listOf(blossomEyelashesMesh)
        blossomHairMeshes = listOf(blossomHairMesh)
        blossomHairWispMeshes = listOf(blossomHairWispsMesh)
        blossomNailMeshes = listOf(blossomNailsMesh)
        blossomDrapeMeshes = listOf(examCushionMesh)

        // Initialize directly into requested startup state (avoiding a redundant default build before frame 1)
        update(initialState, includeLithotomyBody = includeLithotomyBody)
    }

    // The full bind buffer is captured before cutting the neck. Refresh only
    // the changed vertices when the cut is applied or reversed, never in a pose.
    private fun syncNeckBindCoordinates(cache: BlossomCraniofacialV84Builder.BodyNeckStitchCache) {
        val vertices = blossomBodyMesh.vertexData
        for (v in cache.modifiedBodyVertIndices) {
            val src = v * DynamicGlMesh.FLOATS_PER_VERTEX
            val dst = v * 4
            blossomBodyBindHoleData[dst] = vertices[src] / BlossomSdfBodyBuilder.PATCH_RX
            blossomBodyBindHoleData[dst + 1] = (vertices[src + 1] - BlossomSdfBodyBuilder.PATCH_CENTER_Y) /
                BlossomSdfBodyBuilder.PATCH_RY
            blossomBodyBindHoleData[dst + 2] = vertices[src + 2]
            blossomBodyBindHoleData[dst + 3] = vertices[src + 5]
            for (j in dst until dst + 4) blossomBodyBindHoleBuffer.put(j, blossomBodyBindHoleData[j])
        }
        blossomBodyBindHoleVersion++
    }

    private fun syncBodyBindHoleFromMesh(onlyAnteriorPelvisCollar: Boolean) {
        // The buttocks pass reads this array once (its masks, the hole edge, the 12/12 fold): rebuilt on next use.
        freePoseButtocksBuilt = null
        buttockFoldShapeKey = null
        val bData = blossomBodyMesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val invRx = 1f / BlossomSdfBodyBuilder.PATCH_RX
        val invRy = 1f / BlossomSdfBodyBuilder.PATCH_RY
        val centerY = BlossomSdfBodyBuilder.PATCH_CENTER_Y

        if (!onlyAnteriorPelvisCollar) {
            for (v in 0 until blossomBodyMesh.vertexCount) {
                val src = v * stride
                val dst = v * 4
                blossomBodyBindHoleData[dst] = bData[src] * invRx
                blossomBodyBindHoleData[dst + 1] = (bData[src + 1] - centerY) * invRy
                blossomBodyBindHoleData[dst + 2] = bData[src + 2]
                blossomBodyBindHoleData[dst + 3] = bData[src + 5]
            }
        } else {
            val indices = blossomPelvisBetaCache.bodyVertIndices
            val isAnt = blossomPelvisBetaCache.isAnteriorCollar
            for (k in indices.indices) {
                if (!isAnt[k]) continue
                val v = indices[k]
                val src = v * stride
                val dst = v * 4
                blossomBodyBindHoleData[dst] = bData[src] * invRx
                blossomBodyBindHoleData[dst + 1] = (bData[src + 1] - centerY) * invRy
                blossomBodyBindHoleData[dst + 2] = bData[src + 2]
                blossomBodyBindHoleData[dst + 3] = bData[src + 5]
            }
        }
        blossomBodyBindHoleBuffer.position(0)
        blossomBodyBindHoleBuffer.put(blossomBodyBindHoleData)
        blossomBodyBindHoleBuffer.position(0)
        blossomBodyBindHoleVersion++
    }

    /** What carries her in a free pose's position, as drawn ([FreeSupport]). */
    private val freeSupportLazy = lazy {
        FreeSupport(blossomBodyMesh, blossomBodyBindHoleData, blossomLegSkinCache, blossomToesMesh,
            listOf(blossomHandsMesh, blossomPalmsMesh, blossomNailsMesh))
    }
    internal val freeSupport by freeSupportLazy

    /** Her raised legs, kept out of what bends her chest over them. */
    private val raisedLegs by lazy { RaisedLegs(blossomBodyMesh, blossomBodyBindHoleData, blossomLegSkinCache, blossomToesMesh, blossomNailsMesh) }
    private var lastBentOver: Any? = null

    fun update(requested: VulvaDeformationState, includeLithotomyBody: Boolean = false) {
        if (includeLithotomyBody) keepButtockFold(requested)
        updateOnce(requested, includeLithotomyBody)
        if (!includeLithotomyBody) return
        // A rest-array rewrite during that update (the first build, a seam setting) drops the kept buttock fold: keep it
        // again and pose once more, so this update already looks as every later one will.
        if (keepButtockFold(requested)) updateOnce(requested, includeLithotomyBody)
        // A free pose off all fours ([FreePosition]): its ground is brought to the lowest skin of what carries her and
        // she is posed again against it (the other limbs' ground rules see it). A pose not yet measured starts with
        // its ground far below, where no rule acts on what carries her, so the ground only ever comes up to her: most
        // poses take one more pass; a foot turning as the ground comes up (kneeling, her back rounded) takes up to five.
        fun groundPasses() {
            repeat(GROUND_PASSES) {
                val free = FreeLegPose.of(requested) ?: return
                if (free.position == FreePosition.ALL_FOURS) return
                val lowest = freeSupport.lowest(free)
                if (FreeSupport.settled(lowest)) return
                FreeGroundHeights.put(free, free.ground.height - lowest)
                updateOnce(requested, includeLithotomyBody)
            }
        }
        groundPasses()
        // Lying, once she rests on her position's own ground: rolled until she balances ([FreeRoll]),
        // her arms hanging for it, then brought down to the rolled ground and posed against it. What the old ground
        // pressed on is free of the new one, so she may roll on from there: again, until she lies still.
        val asked = FreeLegPose.of(requested) ?: return
        if (!asked.position.rolled || FreeGroundHeights.hasRoll(asked)) return
        var up = BlossomArmIkRig.Vec3(asked.position.upX, asked.position.upY, asked.position.upZ).normalized()
        for (roll in 0 until ROLLS) {
            val free = FreeLegPose.of(requested) ?: return
            val legs = FreeBalance.legs(free, BlossomLegIkRig.freePoseLegs(requested))
            val next = FreeRoll.roll(freeSupport.drawnSkin(free), FreeRoll.extras(free), FreeBalance.centreOfMass(free, legs), up)
            if (roll > 0 && next.dot(up) >= STILL) return
            up = next
            FreeGroundHeights.putRoll(free, up.x, up.y, up.z)
            groundPasses()
        }
    }

    /** What her uploaded buttock shape depends on besides the pose: [FreePoseButtocks.fold12] is kept per this. */
    private var buttockFoldShapeKey: Any? = null
    private var capturingButtockFold = false

    /**
     * Below a hip bend of 20 the buttocks' fold softening ([FreePoseButtocks]) uses offsets found once at 12/12: the
     * first time it is needed, and again whenever her body's shape changes, she is posed there once first.
     */
    /** Keeps the buttock fold from 12/12 when a hip is under 20 and none is kept for this shape; true if it did. */
    private fun keepButtockFold(state: VulvaDeformationState): Boolean {
        val free = FreeLegPose.of(state) ?: return false
        if (minOf(free.hipDeg(-1f), free.hipDeg(1f)) >= 20f) return false
        val key = listOf(state.leftGluteX, state.leftGluteY, state.rightGluteX, state.rightGluteY, state.astra.bodyRealism,
            state.astra.softShoulders, state.astra.asymmetry, state.betaRealismHipThighSwing, state.betaRealismUpperThighPivot,
            state.betaRealismFullFrontThigh, state.betaRealismGlutealFemoralContinuity, state.betaRealismInferomedialGlutealCoupling,
            state.betaRealismDistributedGlutealVolume, state.betaRealismCoreMaskSmoothAndGluteCurve)
        if (freePoseButtocks.fold12 != null && key == buttockFoldShapeKey) return false
        // The intent lives here, not on the pass: a rest-array rewrite during this update replaces the pass.
        capturingButtockFold = true
        try {
            updateOnce(state.copy(freeLegPose = FreeLegPose(12f, 12f, 5f, 3f)), true)
        } finally {
            capturingButtockFold = false
        }
        buttockFoldShapeKey = key
        return true
    }

    private fun updateOnce(requested: VulvaDeformationState, includeLithotomyBody: Boolean) {
        val state = requested
        // (The constructor's first update runs before this field is set.)
        @Suppress("SENSELESS_COMPARISON", "UNNECESSARY_SAFE_CALL")
        val support: Lazy<FreeSupport>? = freeSupportLazy
        if (support != null && support.isInitialized()) support.value.startPosing()
        if (state.showSpeculum && speculumFrame != null) {
            speculumLight[6] = if (state.speculumLight) BlossomSpeculumBuilder.LIGHT_INTENSITY else 0f
        }
        if (includeLithotomyBody) {
            val initialBodyVersion = blossomBodyMesh.vertexVersion
            val initialToesVersion = blossomToesMesh.vertexVersion
            val betaChanged = state.betaShortPerineum != lastBetaShortPerineum ||
                state.betaSoftButtockTable != lastBetaSoftButtockTable ||
                state.betaSmoothVulvaSeam != lastBetaSmoothVulvaSeam ||
                state.betaBlendVulvaSeamColor != lastBetaBlendVulvaSeamColor ||
                state.betaRealismInferiorGlutealReconcile != lastBetaInferiorGlutealReconcile ||
                state.betaRealismPerinealProportion != lastBetaPerinealProportion
            if (betaChanged) {
                BlossomSdfBodyBuilder.applyPelvisBetaRefinements(
                    bodyMesh = blossomBodyMesh,
                    pelvisCache = blossomPelvisBetaCache,
                    legCache = blossomLegSkinCache,
                    gluteCache = blossomGluteSkinCache,
                    patchCache = blossomVulvaPatchCache,
                    baselinePatchCache = baselineVulvaPatchCache,
                    betaShortPerineum = state.betaShortPerineum,
                    betaSoftButtockTable = state.betaSoftButtockTable,
                    betaSmoothVulvaSeam = state.betaSmoothVulvaSeam,
                    betaBlendVulvaSeamColor = state.betaBlendVulvaSeamColor,
                    betaInferiorGlutealReconcile = state.betaRealismInferiorGlutealReconcile,
                    betaPerinealProportion = state.betaRealismPerinealProportion
                )
                lastBetaShortPerineum = state.betaShortPerineum
                lastBetaSoftButtockTable = state.betaSoftButtockTable
                lastBetaSmoothVulvaSeam = state.betaSmoothVulvaSeam
                lastBetaBlendVulvaSeamColor = state.betaBlendVulvaSeamColor
                lastBetaInferiorGlutealReconcile = state.betaRealismInferiorGlutealReconcile
                lastBetaPerinealProportion = state.betaRealismPerinealProportion
                // Sync bind-pose Seam D coordinates strictly for the unposed anterior pelvic rim
                // (never touches moving leg/arm/head vertices; runs before applyLegSpread re-poses legs)
                syncBodyBindHoleFromMesh(onlyAnteriorPelvisCollar = true)
                // Force leg+glute re-composition if legs or glutes are currently posed
                lastAppliedLeftGluteX = Float.NaN
            }
            // The swap overwrites the soles. Lift the foot shaping off first; it goes back on the new rest shape below.
            if (footContours != null && mattressContact.willChange(state, betaChanged)) {
                footContours?.restore(blossomLegSkinCache)
                footContours = null
            }
            val contactChanged = mattressContact.update(
                state, betaChanged, blossomBodyMesh, blossomPelvisBetaCache,
                blossomLegSkinCache, blossomGluteSkinCache, blossomArmSkinCache
            )

            val useMakeHuman = state.betaV84CraniofacialSdf && !state.betaV5PortraitFace && !state.betaV84Original &&
                state.betaMakeHumanHead && MakeHumanHeadAssets.available()
            val useV84RefinedBaseline = state.betaV84CraniofacialSdf && !state.betaV5PortraitFace && !state.betaV84Original &&
                !useMakeHuman && state.betaV84RefinedBaseline
            val lastUsedV84RefinedBaseline = lastBetaV84CraniofacialSdf && !lastBetaV5PortraitFace && !lastBetaV84Original &&
                !lastUsedMakeHuman && lastBetaV84RefinedBaseline
            val astraFace = state.astra.face && state.betaV84CraniofacialSdf && !state.betaV5PortraitFace &&
                !state.betaV84Original && !useMakeHuman && !useV84RefinedBaseline
            val v4HeadMeshChanged = astraFace != lastAstraFace ||
                state.betaV4FacialStructure != lastBetaV4FacialStructure ||
                state.betaV4EyesAndEyelids != lastBetaV4EyesAndEyelids ||
                state.betaV4MouthAndJaw != lastBetaV4MouthAndJaw ||
                state.betaV5PortraitFace != lastBetaV5PortraitFace ||
                state.betaClassicFacePolish != lastBetaClassicFacePolish ||
                state.betaV81EyelidAndEyeRealism != lastBetaV81EyelidAndEyeRealism ||
                state.betaV81NoseAndLipMouth != lastBetaV81NoseAndLipMouth ||
                state.betaV81FacialContourAndSkin != lastBetaV81FacialContourAndSkin ||
                state.betaV82FacialSculptAndNose != lastBetaV82FacialSculptAndNose ||
                state.betaV82EyelidEyeIntegration != lastBetaV82EyelidEyeIntegration ||
                state.betaV82OpenMouthAndSkin != lastBetaV82OpenMouthAndSkin ||
                state.betaV83AnatomicalFaceSculpt != lastBetaV83AnatomicalFaceSculpt ||
                state.betaV84CraniofacialSdf != lastBetaV84CraniofacialSdf ||
                (state.betaV84CraniofacialSdf && state.betaV84Original != lastBetaV84Original) ||
                useV84RefinedBaseline != lastUsedV84RefinedBaseline ||
                useMakeHuman != lastUsedMakeHuman
            val useV84Head = state.betaV84CraniofacialSdf && !state.betaV5PortraitFace
            val lastUsedV84Head = lastBetaV84CraniofacialSdf && !lastBetaV5PortraitFace
            val useV84Original = useV84Head && state.betaV84Original
            val lastUsedV84Original = lastUsedV84Head && lastBetaV84Original
            val useV84Hair = useV84Head && !state.betaV4SculptedHair && !state.betaV5NaturalHair
            val lastUsedV84Hair = lastUsedV84Head && !lastBetaV4SculptedHair && !lastBetaV5NaturalHair
            val useV83HairFraming = state.betaV83AnatomicalFaceSculpt && !useV84Head
            val lastUsedV83HairFraming = lastBetaV83AnatomicalFaceSculpt && !lastUsedV84Head
            val v4HairChanged = state.betaV4SculptedHair != lastBetaV4SculptedHair ||
                state.betaV5NaturalHair != lastBetaV5NaturalHair ||
                useV84Hair != lastUsedV84Hair ||
                (useV84Hair && useV84Original != lastUsedV84Original) ||
                (useV84Hair && useV84RefinedBaseline != lastUsedV84RefinedBaseline) ||
                (useV84Hair && useMakeHuman != lastUsedMakeHuman) ||
                useV83HairFraming != lastUsedV83HairFraming ||
                (useV83HairFraming && !state.betaV4SculptedHair && !state.betaV5NaturalHair && state.betaSoftHair != lastBetaSoftHair)
            if (v4HeadMeshChanged || v4HairChanged) {
                // CRITICAL: Always restore EVERY currently active mesh (neck, head, eyes, hair, wisps,
                // lashes, eyelid rims, mouth interior) to exact unposed bind-pose BEFORE rebuilding or
                // swapping any subset of meshes. Otherwise buildHeadRigCache snapshots already-turned/pitched
                // vertices as the new rest pose and double-rotates hair/head through each other!
                val lastHadEyelidRims = (lastBetaV4EyesAndEyelids || lastBetaV5PortraitFace ||
                    lastBetaV81EyelidAndEyeRealism || lastBetaV82EyelidEyeIntegration ||
                    lastBetaV83AnatomicalFaceSculpt || lastBetaV84CraniofacialSdf) && !lastUsedMakeHuman
                val lastHadMouthInterior = (lastBetaV4MouthAndJaw || lastBetaV5PortraitFace ||
                    lastBetaV81NoseAndLipMouth || lastBetaV82OpenMouthAndSkin ||
                    lastBetaV83AnatomicalFaceSculpt || lastBetaV84CraniofacialSdf) && !lastUsedMakeHuman
                BlossomUpperBodyBuilder.applyHeadTurn(
                    bodyMesh = blossomBodyMesh,
                    headMesh = blossomHeadMesh,
                    eyesMesh = blossomEyesMesh,
                    hairMesh = blossomHairMesh,
                    cache = blossomHeadRigCache,
                    headTurn = 0f,
                    headPitch = 0f,
                    eyeBlink = 0f,
                    eyeGazeX = 0f,
                    eyeGazeY = 0f,
                    headRollOffset = 0f,
                    faceWarmth = 0f,
                    faceBrow = 0f,
                    faceLipSoft = 0f,
                    eyeBlinkRightOffset = 0f,
                    eyelidGazeTrack = 0f,
                    swallowPhase = 0f,
                    nostrilBreath = 0f,
                    mouthOpen = 0f,
                    hairWispsMesh = blossomHairWispsMesh,
                    eyelashesMesh = blossomEyelashesMesh,
                    eyelidRimsMesh = if (lastHadEyelidRims) blossomEyelidRimsMesh else null,
                    mouthInteriorMesh = if (lastHadMouthInterior) blossomMouthInteriorMesh else null,
                    softRestingEyes = false,
                    commitBody = true
                )
                // Restore un-modified neck vertices before rebuilding HeadNeckHairBetaCache if neck seam beta or v84 stitch was active
                if (v4HeadMeshChanged && lastBetaSmoothNeckSeam && !lastUsedV84Head) {
                    val stride = DynamicGlMesh.FLOATS_PER_VERTEX
                    val bData = blossomBodyMesh.vertexData
                    val srcNeck = blossomHeadNeckHairBetaCache.baseNeckBodyData
                    for (k in blossomHeadNeckHairBetaCache.neckBodyIndices.indices) {
                        System.arraycopy(srcNeck, k * stride, bData, blossomHeadNeckHairBetaCache.neckBodyIndices[k] * stride, stride)
                    }
                    blossomBodyMesh.commitVertices()
                }
                if (v4HeadMeshChanged && lastUsedV84Head && (!useV84Head || useV84Original != lastUsedV84Original)) {
                    if (lastUsedV84Original) {
                        v84OrigBodyNeckStitchCache?.let { stitchCache ->
                            BlossomCraniofacialV84OriginalBuilder.applyBodyNeckStitch(
                                bodyMesh = blossomBodyMesh,
                                cache = stitchCache,
                                enabled = false
                            )
                        }
                    } else {
                        v84BodyNeckStitchCache?.let { stitchCache ->
                            BlossomCraniofacialV84Builder.applyBodyNeckStitch(
                                bodyMesh = blossomBodyMesh,
                                cache = stitchCache,
                                enabled = false
                            )
                            syncNeckBindCoordinates(stitchCache)
                        }
                    }
                }
                if (v4HeadMeshChanged) {
                    val rebuiltHead = if (useV84Original) {
                        if (v84OrigBodyNeckStitchCache == null) {
                            v84OrigBodyNeckStitchCache = BlossomCraniofacialV84OriginalBuilder.buildBodyNeckStitchCache(
                                blossomBodyMesh, blossomArmSkinCache.restBodyVertexData(blossomBodyMesh.vertexData)
                            )
                        }
                        if (v84OrigHeadResult == null) {
                            val o = BlossomCraniofacialV84OriginalBuilder.buildV84HeadMesh(v84OrigBodyNeckStitchCache)
                            v84OrigHeadResult = BlossomCraniofacialV84Builder.HeadV84Result(
                                mesh = o.mesh, headNeckVertCount = o.headNeckVertCount, headNeckTriCount = o.headNeckTriCount,
                                vertexTags = o.vertexTags, cervicalRotWeights = o.cervicalRotWeights,
                                neckStitchIndices = o.neckStitchIndices, eyeMarginLeftIndices = o.eyeMarginLeftIndices,
                                eyeMarginRightIndices = o.eyeMarginRightIndices, lipFissureIndices = o.lipFissureIndices,
                                oralCavityIndices = o.oralCavityIndices, oralSleeveDepth = o.oralSleeveDepth, oralUpperSign = o.oralUpperSign
                            )
                            v84OrigHeadRestVertexData = o.mesh.vertexData.copyOf()
                        } else {
                            val cachedMesh = v84OrigHeadResult!!.mesh
                            System.arraycopy(v84OrigHeadRestVertexData!!, 0, cachedMesh.vertexData, 0, cachedMesh.vertexData.size)
                            cachedMesh.commitVertices()
                        }
                        BlossomCraniofacialV84OriginalBuilder.applyBodyNeckStitch(
                            bodyMesh = blossomBodyMesh,
                            cache = v84OrigBodyNeckStitchCache!!,
                            enabled = true
                        )
                        v84OrigHeadResult!!.mesh
                    } else if (useV84Head) {
                        if (v84BodyNeckStitchCache == null) {
                            v84BodyNeckStitchCache = BlossomCraniofacialV84Builder.buildBodyNeckStitchCache(
                                blossomBodyMesh, blossomArmSkinCache.restBodyVertexData(blossomBodyMesh.vertexData)
                            )
                        }
                        val shown = if (useMakeHuman) {
                            if (mhHeadResult == null) {
                                val meta = MakeHumanHeadAssets.meta()!!
                                val (eyeL, eyeR) = eyeSphereCentres(BlossomUpperBodyBuilder.buildBlossomEyesMesh(betaV84CraniofacialSdf = true))
                                val placement = placeMakeHuman(meta, eyeL, eyeR)
                                mhPlacement = placement
                                val built = buildMakeHumanHead(MakeHumanHeadAssets.head()!!, placement, v84BodyNeckStitchCache!!)
                                mhHeadResult = built
                                mhHeadRestVertexData = built.mesh.vertexData.copyOf()
                                val lashes = buildMakeHumanLashes(MakeHumanHeadAssets.lashes()!!, placement)
                                mhLashesMesh = lashes
                                mhLashesRestVertexData = lashes.vertexData.copyOf()
                            } else {
                                val cachedMesh = mhHeadResult!!.mesh
                                System.arraycopy(mhHeadRestVertexData!!, 0, cachedMesh.vertexData, 0, cachedMesh.vertexData.size)
                                cachedMesh.commitVertices()
                                val lashes = mhLashesMesh!!
                                System.arraycopy(mhLashesRestVertexData!!, 0, lashes.vertexData, 0, lashes.vertexData.size)
                                lashes.commitVertices()
                            }
                            mhHeadResult!!.mesh
                        } else if (useV84RefinedBaseline) {
                            if (v84BaseHeadResult == null) {
                                val built = BlossomCraniofacialV84Builder.buildV84HeadMesh(v84BodyNeckStitchCache, refinedBaseline = true)
                                v84BaseHeadResult = built
                                v84BaseHeadRestVertexData = built.mesh.vertexData.copyOf()
                            } else {
                                val cachedMesh = v84BaseHeadResult!!.mesh
                                System.arraycopy(v84BaseHeadRestVertexData!!, 0, cachedMesh.vertexData, 0, cachedMesh.vertexData.size)
                                cachedMesh.commitVertices()
                            }
                            v84BaseHeadResult!!.mesh
                        } else {
                            if (v84HeadResult == null) {
                                val built = BlossomCraniofacialV84Builder.buildV84HeadMesh(v84BodyNeckStitchCache, refinedBaseline = false)
                                v84HeadResult = built
                                v84HeadRestVertexData = built.mesh.vertexData.copyOf()
                            } else {
                                val cachedMesh = v84HeadResult!!.mesh
                                System.arraycopy(v84HeadRestVertexData!!, 0, cachedMesh.vertexData, 0, cachedMesh.vertexData.size)
                                cachedMesh.commitVertices()
                            }
                            // Always work from the untouched cache so switches cannot accumulate offsets.
                            if (astraFace) BlossomUpperBodyBuilder.applyAstraFace(v84HeadResult!!.mesh)
                            v84HeadResult!!.mesh
                        }
                        BlossomCraniofacialV84Builder.applyBodyNeckStitch(
                            bodyMesh = blossomBodyMesh,
                            cache = v84BodyNeckStitchCache!!,
                            enabled = true
                        )
                        syncNeckBindCoordinates(v84BodyNeckStitchCache!!)
                        shown
                    } else {
                        BlossomUpperBodyBuilder.buildBlossomHeadMesh(
                            buildIndices = ::buildGridIndices,
                            computeNormals = ::computeGridNormals,
                            betaV4FacialStructure = state.betaV4FacialStructure,
                            betaV4EyesAndEyelids = state.betaV4EyesAndEyelids,
                            betaV4MouthAndJaw = state.betaV4MouthAndJaw,
                            betaV5PortraitFace = state.betaV5PortraitFace,
                            betaClassicFacePolish = state.betaClassicFacePolish,
                            betaV81EyelidAndEyeRealism = state.betaV81EyelidAndEyeRealism,
                            betaV81NoseAndLipMouth = state.betaV81NoseAndLipMouth,
                            betaV81FacialContourAndSkin = state.betaV81FacialContourAndSkin,
                            betaV82FacialSculptAndNose = state.betaV82FacialSculptAndNose,
                            betaV82EyelidEyeIntegration = state.betaV82EyelidEyeIntegration,
                            betaV83AnatomicalFaceSculpt = state.betaV83AnatomicalFaceSculpt
                        )
                    }
                    if (rebuiltHead !== blossomHeadMesh && rebuiltHead.vertexCount == blossomHeadMesh.vertexCount && !useV84Head && !lastUsedV84Head) {
                        System.arraycopy(rebuiltHead.vertexData, 0, blossomHeadMesh.vertexData, 0, blossomHeadMesh.vertexData.size)
                        blossomHeadMesh.commitVertices()
                    } else if (rebuiltHead !== blossomHeadMesh) {
                        blossomHeadMesh = rebuiltHead
                        blossomSkinMeshes = skinMeshList()
                    }

                    val rebuiltEyes = BlossomUpperBodyBuilder.buildBlossomEyesMesh(
                        betaV4EyesAndEyelids = state.betaV4EyesAndEyelids,
                        betaV5PortraitFace = state.betaV5PortraitFace,
                        betaV84CraniofacialSdf = useV84Head,
                        convergenceRad = if (useV84Head && !useV84Original && !useMakeHuman) BlossomCraniofacialV84Builder.REFINED_EYE_CONVERGENCE_RAD else 0f
                    )
                    System.arraycopy(rebuiltEyes.vertexData, 0, blossomEyesMesh.vertexData, 0, blossomEyesMesh.vertexData.size)
                    blossomEyesMesh.commitVertices()
                    if (useMakeHuman) scaleEyesToSockets(blossomEyesMesh, mhPlacement!!)

                    if (useMakeHuman) {
                        blossomEyelashesMesh = mhLashesMesh!!
                    } else {
                        blossomEyelashesMesh = defaultEyelashesMesh
                        val rebuiltLashes = BlossomUpperBodyBuilder.buildBlossomEyelashesMesh(
                            headMesh = blossomHeadMesh,
                            betaV4EyesAndEyelids = state.betaV4EyesAndEyelids,
                            betaV5PortraitFace = state.betaV5PortraitFace,
                            betaV82EyelidEyeIntegration = state.betaV82EyelidEyeIntegration,
                            betaV83AnatomicalFaceSculpt = state.betaV83AnatomicalFaceSculpt || useV84Head,
                            betaV84CraniofacialSdf = useV84Head,
                            v84Original = useV84Original,
                            v84RefinedBaseline = useV84RefinedBaseline
                        )
                        System.arraycopy(rebuiltLashes.vertexData, 0, blossomEyelashesMesh.vertexData, 0, blossomEyelashesMesh.vertexData.size)
                        blossomEyelashesMesh.commitVertices()
                    }
                    blossomEyelashMeshes = listOf(blossomEyelashesMesh)

                    if (state.betaV5PortraitFace) {
                        if (v5EyelidRimsMesh == null) {
                            v5EyelidRimsMesh = BlossomFaceHairV5Builder.buildV5EyelidRimsMesh()
                        }
                        if (v5MouthInteriorResult == null) {
                            v5MouthInteriorResult = BlossomFaceHairV5Builder.buildV5MouthInteriorMesh()
                        }
                        blossomEyelidRimsMesh = v5EyelidRimsMesh!!
                        blossomMouthInteriorMesh = v5MouthInteriorResult!!.mesh
                        blossomMouthInteriorJawWeights = v5MouthInteriorResult!!.jawWeights
                    } else {
                        if (useV84Original && !state.betaV4EyesAndEyelids) {
                            if (v84OrigEyelidWaterlineMesh == null) {
                                v84OrigEyelidWaterlineMesh = BlossomCraniofacialV84OriginalFeaturesBuilder.buildV84EyelidWaterlineMesh()
                            }
                            blossomEyelidRimsMesh = v84OrigEyelidWaterlineMesh!!
                        } else if (useV84Head && useV84RefinedBaseline && !state.betaV4EyesAndEyelids) {
                            if (v84BaseEyelidWaterlineMesh == null) {
                                v84BaseEyelidWaterlineMesh = BlossomCraniofacialV84FeaturesBuilder.buildV84EyelidWaterlineMesh(refinedBaseline = true)
                            }
                            blossomEyelidRimsMesh = v84BaseEyelidWaterlineMesh!!
                        } else if (useV84Head && !state.betaV4EyesAndEyelids) {
                            if (v84EyelidWaterlineMesh == null) {
                                v84EyelidWaterlineMesh = BlossomCraniofacialV84FeaturesBuilder.buildV84EyelidWaterlineMesh(refinedBaseline = false)
                            }
                            blossomEyelidRimsMesh = v84EyelidWaterlineMesh!!
                        } else if (state.betaV83AnatomicalFaceSculpt && !state.betaV4EyesAndEyelids) {
                            if (v83EyelidRimsMesh == null) {
                                v83EyelidRimsMesh = BlossomFaceHairV4Builder.buildBlossomEyelidRimsMesh(
                                    eyeCenterZ = BlossomFaceHairV4Builder.CLASSIC_EYE_CENTER_Z,
                                    eyeRadius = BlossomFaceHairV4Builder.CLASSIC_EYE_RADIUS,
                                    v81RefinedWrap = true,
                                    v82Seamless = true,
                                    v83Anatomical = true
                                )
                            }
                            blossomEyelidRimsMesh = v83EyelidRimsMesh!!
                        } else if (state.betaV82EyelidEyeIntegration && !state.betaV4EyesAndEyelids) {
                            if (v82EyelidRimsMesh == null) {
                                v82EyelidRimsMesh = BlossomFaceHairV4Builder.buildBlossomEyelidRimsMesh(
                                    eyeCenterZ = BlossomFaceHairV4Builder.CLASSIC_EYE_CENTER_Z,
                                    eyeRadius = BlossomFaceHairV4Builder.CLASSIC_EYE_RADIUS,
                                    v81RefinedWrap = true,
                                    v82Seamless = true
                                )
                            }
                            blossomEyelidRimsMesh = v82EyelidRimsMesh!!
                        } else if (state.betaV81EyelidAndEyeRealism && !state.betaV4EyesAndEyelids) {
                            if (v81EyelidRimsMesh == null) {
                                v81EyelidRimsMesh = BlossomFaceHairV4Builder.buildBlossomEyelidRimsMesh(
                                    eyeCenterZ = BlossomFaceHairV4Builder.CLASSIC_EYE_CENTER_Z,
                                    eyeRadius = BlossomFaceHairV4Builder.CLASSIC_EYE_RADIUS,
                                    v81RefinedWrap = true
                                )
                            }
                            blossomEyelidRimsMesh = v81EyelidRimsMesh!!
                        } else {
                            blossomEyelidRimsMesh = v4EyelidRimsMesh()
                        }
                        if (useV84Original && !state.betaV4MouthAndJaw) {
                            if (v84OrigMouthInteriorResult == null) {
                                v84OrigMouthInteriorResult = BlossomCraniofacialV84OriginalFeaturesBuilder.buildV84MouthInteriorMesh()
                            }
                            blossomMouthInteriorMesh = v84OrigMouthInteriorResult!!.mesh
                            blossomMouthInteriorJawWeights = v84OrigMouthInteriorResult!!.jawWeights
                        } else if (useV84Head && useV84RefinedBaseline && !state.betaV4MouthAndJaw) {
                            if (v84BaseMouthInteriorResult == null) {
                                v84BaseMouthInteriorResult = BlossomCraniofacialV84FeaturesBuilder.buildV84MouthInteriorMesh(refinedBaseline = true)
                            }
                            blossomMouthInteriorMesh = v84BaseMouthInteriorResult!!.mesh
                            blossomMouthInteriorJawWeights = v84BaseMouthInteriorResult!!.jawWeights
                        } else if (useV84Head && !state.betaV4MouthAndJaw) {
                            if (v84MouthInteriorResult == null) {
                                v84MouthInteriorResult = BlossomCraniofacialV84FeaturesBuilder.buildV84MouthInteriorMesh(refinedBaseline = false)
                            }
                            blossomMouthInteriorMesh = v84MouthInteriorResult!!.mesh
                            blossomMouthInteriorJawWeights = v84MouthInteriorResult!!.jawWeights
                        } else if (state.betaV83AnatomicalFaceSculpt) {
                            if (v83MouthInteriorResult == null) {
                                v83MouthInteriorResult = BlossomFaceHairV4Builder.buildBlossomMouthInteriorMesh(
                                    classicPlacement = true,
                                    v82IntegratedMouth = true,
                                    v83AlignedMouth = true
                                )
                            }
                            blossomMouthInteriorMesh = v83MouthInteriorResult!!.mesh
                            blossomMouthInteriorJawWeights = v83MouthInteriorResult!!.jawWeights
                        } else if (state.betaV82OpenMouthAndSkin) {
                            if (v82MouthInteriorResult == null) {
                                v82MouthInteriorResult = BlossomFaceHairV4Builder.buildBlossomMouthInteriorMesh(
                                    classicPlacement = true,
                                    v82IntegratedMouth = true
                                )
                            }
                            blossomMouthInteriorMesh = v82MouthInteriorResult!!.mesh
                            blossomMouthInteriorJawWeights = v82MouthInteriorResult!!.jawWeights
                        } else if (state.betaV81NoseAndLipMouth) {
                            if (v81MouthInteriorResult == null) {
                                v81MouthInteriorResult = BlossomFaceHairV4Builder.buildBlossomMouthInteriorMesh(
                                    classicPlacement = true
                                )
                            }
                            blossomMouthInteriorMesh = v81MouthInteriorResult!!.mesh
                            blossomMouthInteriorJawWeights = v81MouthInteriorResult!!.jawWeights
                        } else {
                            val v4Mouth = v4MouthInteriorResult()
                            blossomMouthInteriorMesh = v4Mouth.mesh
                            blossomMouthInteriorJawWeights = v4Mouth.jawWeights
                        }
                    }
                    if (useMakeHuman) {
                        // Static MakeHuman head: it has its own closed mouth and lids, so no rims or mouth interior.
                        blossomEyelidRimsMesh = mhEmptyMesh
                        blossomMouthInteriorMesh = mhEmptyMesh
                        blossomMouthInteriorJawWeights = FloatArray(0)
                    }
                    blossomEyelidRimMeshes = listOf(blossomEyelidRimsMesh)
                    blossomMouthInteriorMeshes = listOf(blossomMouthInteriorMesh)
                }
                if (v4HairChanged) {
                    if (state.betaV5NaturalHair) {
                        if (v5HairMesh == null) {
                            v5HairMesh = BlossomFaceHairV5Builder.buildV5NaturalHairCapMesh()
                        }
                        if (v5HairWispsMesh == null) {
                            v5HairWispsMesh = BlossomFaceHairV5Builder.buildV5NaturalHairLocksMesh()
                        }
                        blossomHairMesh = v5HairMesh!!
                        blossomHairWispsMesh = v5HairWispsMesh!!
                    } else if (state.betaV4SculptedHair) {
                        if (v4HairMesh == null) {
                            v4HairMesh = BlossomFaceHairV4Builder.buildV4SculptedHairCapMesh()
                        }
                        if (v4HairWispsMesh == null) {
                            v4HairWispsMesh = BlossomFaceHairV4Builder.buildV4SculptedHairClumpsMesh()
                        }
                        blossomHairMesh = v4HairMesh!!
                        blossomHairWispsMesh = v4HairWispsMesh!!
                    } else if (useV84Hair && useV84Original) {
                        if (v84OrigHairMesh == null) {
                            v84OrigHairMesh = BlossomCraniofacialV84OriginalHairBuilder.buildV84ReferenceHairCapMesh()
                        }
                        if (v84OrigHairWispsMesh == null) {
                            v84OrigHairWispsMesh = BlossomCraniofacialV84OriginalHairBuilder.buildV84ReferenceHairLocksMesh()
                        }
                        blossomHairMesh = v84OrigHairMesh!!
                        blossomHairWispsMesh = v84OrigHairWispsMesh!!
                    } else if (useV84Hair && useMakeHuman) {
                        if (mhHairMesh == null) {
                            if (v84HairMesh == null) {
                                v84HairMesh = BlossomCraniofacialV84HairBuilder.buildV84ReferenceHairCapMesh()
                            }
                            if (v84HeadResult == null) {
                                val built = BlossomCraniofacialV84Builder.buildV84HeadMesh(v84BodyNeckStitchCache)
                                v84HeadResult = built
                                v84HeadRestVertexData = built.mesh.vertexData.copyOf()
                            }
                            val rest = mhHeadRestVertexData!!
                            val stride = DynamicGlMesh.FLOATS_PER_VERTEX
                            val n = rest.size / stride
                            val pos = FloatArray(n * 3) { rest[(it / 3) * stride + it % 3] }
                            val nrm = FloatArray(n * 3) { rest[(it / 3) * stride + 3 + it % 3] }
                            val eyeMidY = 0.5f * (mhPlacement!!.worldEyeL[1] + mhPlacement!!.worldEyeR[1])
                            mhHairMesh = fitHairToHead(v84HairMesh!!, v84HeadRestVertexData!!, pos, nrm, eyeMidY)
                            // MakeHuman keeps the long layered cut (the Refined head now wears a jaw-length bob)
                            mhHairWispsMesh = fitHairToHead(
                                BlossomCraniofacialV84HairBuilder.buildV84ReferenceHairLocksMesh(bob = false),
                                v84HeadRestVertexData!!, pos, nrm, eyeMidY
                            )
                        }
                        blossomHairMesh = mhHairMesh!!
                        blossomHairWispsMesh = mhHairWispsMesh!!
                    } else if (useV84Hair && useV84RefinedBaseline) {
                        if (v84BaseHairMesh == null) {
                            v84BaseHairMesh = BlossomCraniofacialV84HairBuilder.buildV84ReferenceHairCapMesh(refinedBaseline = true)
                        }
                        if (v84BaseHairWispsMesh == null) {
                            v84BaseHairWispsMesh = BlossomCraniofacialV84HairBuilder.buildV84ReferenceHairLocksMesh(refinedBaseline = true)
                        }
                        blossomHairMesh = v84BaseHairMesh!!
                        blossomHairWispsMesh = v84BaseHairWispsMesh!!
                    } else if (useV84Hair) {
                        if (v84HairMesh == null) {
                            v84HairMesh = BlossomCraniofacialV84HairBuilder.buildV84ReferenceHairCapMesh(refinedBaseline = false)
                        }
                        if (v84HairWispsMesh == null) {
                            v84HairWispsMesh = BlossomCraniofacialV84HairBuilder.buildV84ReferenceHairLocksMesh(refinedBaseline = false)
                        }
                        blossomHairMesh = v84HairMesh!!
                        blossomHairWispsMesh = v84HairWispsMesh!!
                    } else if (useV83HairFraming) {
                        if (v83HairMesh == null || v83HairMeshSoftFlag != state.betaSoftHair) {
                            v83HairMesh = BlossomUpperBodyBuilder.buildBlossomHairMesh(
                                betaSoftHair = state.betaSoftHair,
                                v83CleanFraming = true
                            )
                            v83HairMeshSoftFlag = state.betaSoftHair
                        }
                        if (v83HairWispsMesh == null) {
                            v83HairWispsMesh = BlossomUpperBodyBuilder.buildBlossomHairWispsMesh(
                                v83CleanFraming = true
                            )
                        }
                        blossomHairMesh = v83HairMesh!!
                        blossomHairWispsMesh = v83HairWispsMesh!!
                    } else {
                        blossomHairMesh = baselineHairMesh()
                        blossomHairWispsMesh = baselineHairWispsMesh()
                    }
                    blossomHairMeshes = listOf(blossomHairMesh)
                    blossomHairWispMeshes = listOf(blossomHairWispsMesh)
                }

                val nextHasEyelidRims = (state.betaV4EyesAndEyelids || state.betaV5PortraitFace ||
                    state.betaV81EyelidAndEyeRealism || state.betaV82EyelidEyeIntegration ||
                    state.betaV83AnatomicalFaceSculpt || useV84Head) && !useMakeHuman
                val nextHasMouthInterior = (state.betaV4MouthAndJaw || state.betaV5PortraitFace ||
                    state.betaV81NoseAndLipMouth || state.betaV82OpenMouthAndSkin ||
                    state.betaV83AnatomicalFaceSculpt || useV84Head) && !useMakeHuman
                val activeV84Result = when {
                    useV84Original -> v84OrigHeadResult
                    useMakeHuman -> mhHeadResult
                    useV84RefinedBaseline -> v84BaseHeadResult
                    else -> v84HeadResult
                }
                blossomHeadRigCache = BlossomUpperBodyBuilder.buildHeadRigCache(
                    bodyMesh = blossomBodyMesh,
                    headMesh = blossomHeadMesh,
                    eyesMesh = blossomEyesMesh,
                    hairMesh = blossomHairMesh,
                    hairWispsMesh = blossomHairWispsMesh,
                    eyelashesMesh = blossomEyelashesMesh,
                    betaV4EyesAndEyelids = state.betaV4EyesAndEyelids,
                    betaV4MouthAndJaw = state.betaV4MouthAndJaw,
                    betaV5PortraitFace = state.betaV5PortraitFace,
                    betaV81EyelidAndEyeRealism = state.betaV81EyelidAndEyeRealism,
                    betaV81NoseAndLipMouth = state.betaV81NoseAndLipMouth,
                    betaV82EyelidEyeIntegration = state.betaV82EyelidEyeIntegration,
                    betaV82OpenMouthAndSkin = state.betaV82OpenMouthAndSkin,
                    betaV83AnatomicalFaceSculpt = state.betaV83AnatomicalFaceSculpt,
                    betaV84CraniofacialSdf = useV84Head,
                    v84Original = useV84Original,
                    v84RefinedBaseline = useV84RefinedBaseline,
                    v84HeadCervicalWeights = if (useV84Head) activeV84Result!!.cervicalRotWeights else FloatArray(0),
                    v84OralSleeveDepth = if (useV84Head) activeV84Result!!.oralSleeveDepth else FloatArray(0),
                    v84OralUpperSign = if (useV84Head) activeV84Result!!.oralUpperSign else FloatArray(0),
                    v84VertexTags = if (useV84Head) activeV84Result!!.vertexTags else IntArray(0),
                    eyelidRimsMesh = if (nextHasEyelidRims) blossomEyelidRimsMesh else null,
                    mouthInteriorMesh = if (nextHasMouthInterior) blossomMouthInteriorMesh else null,
                    mouthInteriorJawWeights = blossomMouthInteriorJawWeights
                )
                if (v4HeadMeshChanged) {
                    val savedBaseHair = blossomHeadNeckHairBetaCache.baseHairVertexData
                    val savedBetaHair = blossomHeadNeckHairBetaCache.betaHairVertexData
                    val betaHairSrc = if (!state.betaV4SculptedHair && !state.betaV5NaturalHair && !useV84Hair && !useV83HairFraming) {
                        baselineHairMesh()
                    } else {
                        blossomHairMesh
                    }
                    blossomHeadNeckHairBetaCache = BlossomUpperBodyBuilder.buildHeadNeckHairBetaCache(
                        bodyMesh = blossomBodyMesh,
                        headMesh = blossomHeadMesh,
                        hairMesh = betaHairSrc
                    ).also {
                        if (savedBaseHair.size == it.baseHairVertexData.size) {
                            System.arraycopy(savedBaseHair, 0, it.baseHairVertexData, 0, savedBaseHair.size)
                            it.betaHairVertexData = savedBetaHair
                        }
                    }
                    if (state.betaSmoothNeckSeam && !useV84Head) {
                        BlossomUpperBodyBuilder.applyNeckSeamBeta(
                            bodyMesh = blossomBodyMesh,
                            headMesh = blossomHeadMesh,
                            headRigCache = blossomHeadRigCache,
                            betaCache = blossomHeadNeckHairBetaCache,
                            enabled = true,
                            betaV83AnatomicalFaceSculpt = state.betaV83AnatomicalFaceSculpt,
                            betaV84CraniofacialSdf = false
                        )
                    }
                    lastBetaSmoothNeckSeam = state.betaSmoothNeckSeam
                }
                if (v4HairChanged && !state.betaV4SculptedHair && !state.betaV5NaturalHair && !useV84Hair) {
                    if (!useV83HairFraming) {
                        val baseHair = baselineHairMesh()
                        if (blossomHeadNeckHairBetaCache.baseHairVertexData.size != baseHair.vertexData.size) {
                            blossomHeadNeckHairBetaCache = BlossomUpperBodyBuilder.buildHeadNeckHairBetaCache(
                                bodyMesh = blossomBodyMesh,
                                headMesh = blossomHeadMesh,
                                hairMesh = baseHair
                            )
                        }
                        BlossomUpperBodyBuilder.applyHairBeta(
                            hairMesh = baseHair,
                            headRigCache = blossomHeadRigCache,
                            betaCache = blossomHeadNeckHairBetaCache,
                            enabled = state.betaSoftHair
                        )
                    }
                    lastBetaSoftHair = state.betaSoftHair
                }
                lastBetaV4SculptedHair = state.betaV4SculptedHair
                lastBetaV4FacialStructure = state.betaV4FacialStructure
                lastBetaV4EyesAndEyelids = state.betaV4EyesAndEyelids
                lastBetaV4MouthAndJaw = state.betaV4MouthAndJaw
                lastBetaV5NaturalHair = state.betaV5NaturalHair
                lastBetaV5PortraitFace = state.betaV5PortraitFace
                lastBetaClassicFacePolish = state.betaClassicFacePolish
                lastBetaV81EyelidAndEyeRealism = state.betaV81EyelidAndEyeRealism
                lastBetaV81NoseAndLipMouth = state.betaV81NoseAndLipMouth
                lastBetaV81FacialContourAndSkin = state.betaV81FacialContourAndSkin
                lastBetaV82FacialSculptAndNose = state.betaV82FacialSculptAndNose
                lastBetaV82EyelidEyeIntegration = state.betaV82EyelidEyeIntegration
                lastBetaV82OpenMouthAndSkin = state.betaV82OpenMouthAndSkin
                lastBetaV83AnatomicalFaceSculpt = state.betaV83AnatomicalFaceSculpt
                lastBetaV84CraniofacialSdf = state.betaV84CraniofacialSdf
                lastBetaV84Original = state.betaV84Original
                lastBetaV84RefinedBaseline = state.betaV84RefinedBaseline
                lastAstraFace = astraFace
                lastUsedMakeHuman = useMakeHuman
                lastAppliedHeadTurn = Float.NaN
            }

            if (state.betaSmoothNeckSeam != lastBetaSmoothNeckSeam) {
                BlossomUpperBodyBuilder.applyNeckSeamBeta(
                    bodyMesh = blossomBodyMesh,
                    headMesh = blossomHeadMesh,
                    headRigCache = blossomHeadRigCache,
                    betaCache = blossomHeadNeckHairBetaCache,
                    enabled = state.betaSmoothNeckSeam,
                    betaV83AnatomicalFaceSculpt = state.betaV83AnatomicalFaceSculpt,
                    betaV84CraniofacialSdf = state.betaV84CraniofacialSdf && !state.betaV5PortraitFace
                )
                lastBetaSmoothNeckSeam = state.betaSmoothNeckSeam
                lastAppliedHeadTurn = Float.NaN
            }
            if (state.betaSoftHair != lastBetaSoftHair) {
                if (!state.betaV4SculptedHair && !state.betaV5NaturalHair && !useV84Hair && !useV83HairFraming) {
                    val baseHair = baselineHairMesh()
                    if (blossomHeadNeckHairBetaCache.baseHairVertexData.size != baseHair.vertexData.size) {
                        blossomHeadNeckHairBetaCache = BlossomUpperBodyBuilder.buildHeadNeckHairBetaCache(
                            bodyMesh = blossomBodyMesh,
                            headMesh = blossomHeadMesh,
                            hairMesh = baseHair
                        )
                    }
                    BlossomUpperBodyBuilder.applyHairBeta(
                        hairMesh = baseHair,
                        headRigCache = blossomHeadRigCache,
                        betaCache = blossomHeadNeckHairBetaCache,
                        enabled = state.betaSoftHair
                    )
                    lastAppliedHeadTurn = Float.NaN
                }
                lastBetaSoftHair = state.betaSoftHair
            }

            val vulvaNeedsUpdate = betaChanged ||
                lastVulvaLithotomy != true ||
                state.allFoursMode != lastAppliedAllFoursMode ||
                state.leftOuter != lastVulvaLeftOuter ||
                state.rightOuter != lastVulvaRightOuter ||
                state.leftInner != lastVulvaLeftInner ||
                state.rightInner != lastVulvaRightInner ||
                state.hoodRetract != lastVulvaHoodRetract ||
                state.leftGluteX != lastVulvaGluteLX ||
                state.leftGluteY != lastVulvaGluteLY ||
                state.rightGluteX != lastVulvaGluteRX ||
                state.rightGluteY != lastVulvaGluteRY ||
                state.betaShortPerineum != lastVulvaShortPerineum ||
                state.betaRealismPerinealProportion != lastVulvaPerinealProportion ||
                state.betaSmoothVulvaSeam != lastVulvaSmoothSeam ||
                state.betaBlendVulvaSeamColor != lastVulvaBlendSeamColor ||
                state.betaSoftLabiaInteriorEdge != lastVulvaSoftInterior ||
                state.betaSoftArchEdge != lastVulvaSoftArchEdge ||
                state.betaPerinealRaphe != lastVulvaRaphe ||
                state.betaV2SeamOnlyPolyOffset != lastVulvaBetaV2SeamOnlyPolyOffset ||
                state.betaV2NonInvertingLabiaFold != lastVulvaBetaV2NonInvertingLabiaFold ||
                state.betaV2AlignedSulcus != lastVulvaBetaV2AlignedSulcus ||
                state.betaV2BalancedUpperVulvaDepth != lastVulvaBetaV2BalancedUpperVulvaDepth ||
                state.betaV2BalancedUpperVulvaDepthWithCrest != lastVulvaBetaV2BalancedUpperVulvaDepthWithCrest ||
                state.betaV2AdjustableVestibularConcavity != lastVulvaBetaV2AdjustableVestibularConcavity ||
                (state.betaV2AdjustableVestibularConcavity &&
                    state.betaV2VestibularConcavity != lastVulvaBetaV2VestibularConcavity) ||
                state.betaV3OrganicContinuity != lastVulvaBetaV3OrganicContinuity ||
                (state.betaV3OrganicContinuity &&
                    state.betaV3ContinuityStrength != lastVulvaBetaV3ContinuityStrength) ||
                state.betaV3AnatomicalAsymmetry != lastVulvaBetaV3AnatomicalAsymmetry ||
                (state.betaV3AnatomicalAsymmetry &&
                    state.betaV3AsymmetryStrength != lastVulvaBetaV3AsymmetryStrength) ||
                state.betaV3RegionalSurfaceDetail != lastVulvaBetaV3RegionalSurfaceDetail ||
                (state.betaV3RegionalSurfaceDetail &&
                    state.betaV3SurfaceStrength != lastVulvaBetaV3SurfaceStrength) ||
                state.betaV3LabialVestibuleBlend != lastVulvaBetaV3LabialVestibuleBlend ||
                (state.betaV3LabialVestibuleBlend &&
                    state.betaV3LabialBlendStrength != lastVulvaBetaV3LabialBlendStrength) ||
                state.betaV3IntricateLabiaFolds != lastVulvaBetaV3IntricateLabiaFolds ||
                (state.betaV3IntricateLabiaFolds &&
                    state.betaV3LabiaFoldsStrength != lastVulvaBetaV3LabiaFoldsStrength) ||
                state.betaV3MedialRootContinuity != lastVulvaBetaV3MedialRootContinuity ||
                (state.betaV3MedialRootContinuity &&
                    state.betaV3MedialRootStrength != lastVulvaBetaV3MedialRootStrength) ||
                state.betaV3HoodMonsBlend != lastVulvaBetaV3HoodMonsBlend ||
                (state.betaV3HoodMonsBlend &&
                    state.betaV3HoodMonsStrength != lastVulvaBetaV3HoodMonsStrength) ||
                state.betaV3HoodMonsUpperBlend != lastVulvaBetaV3HoodMonsUpperBlend ||
                (state.betaV3HoodMonsUpperBlend &&
                    state.betaV3HoodMonsUpperStrength != lastVulvaBetaV3HoodMonsUpperStrength) ||
                state.vulvaRealism != lastVulvaRealism ||
                labiaPullChanged(state) ||
                state.betaV3IntroitusRoundness != lastVulvaBetaV3IntroitusRoundness ||
                state.showButtPlug != lastVulvaButtPlugShow ||
                (state.showButtPlug && state.buttPlugWithdraw != lastVulvaButtPlugWithdraw) ||
                state.showSpeculum != lastVulvaSpeculumShow ||
                (state.showSpeculum && state.speculumInsert != lastVulvaSpeculumInsert) ||
                state.canalToy != lastVulvaCanalToy ||
                (state.canalToy != 0 && state.canalToyInsert != lastVulvaCanalToyInsert) ||
                // The canal's frame follows a free pose's blend, which its lower back changes too.
                FreeLegPose.of(state)?.withoutArms != lastVulvaFreePose ||
                rubContactChanged(state) ||
                (effectiveTwoHandSpreadProgress(state) != lastVulvaSelfSpreadPose &&
                    (effectiveTwoHandSpreadProgress(state) > SELF_SPREAD_INDENT_POSE_START - 0.01f ||
                        lastVulvaSelfSpreadPose > SELF_SPREAD_INDENT_POSE_START - 0.01f))
            val effectiveEngorgement = resolveClitoralEngorgement(state)
            if (!vulvaNeedsUpdate && state.canalToy != 0 &&
                (state.canalToyBuzz != lastCanalToyBuzz || state.canalToyStain != lastCanalToyStain ||
                    state.canalToyWet != lastCanalToyWet || state.canalToyWetReach != lastCanalToyWetReach ||
                    state.canalToyThrob != lastCanalToyThrob)
            ) {
                // Vibrating, the tampon's stain growing, getting wetter or throbbing: only the item changes.
                updateCanalToy(state)
            }
            if (state.urineFlow != lastUrineFlow || state.urinePhase != lastUrinePhase || state.urinePuddle != lastUrinePuddle ||
                (blossomUrineMeshes.isNotEmpty() &&
                    (state.allFoursMode != urineAllFours || OnBackTilt.mode(state) != urineTilt))
            ) {
                updateUrine(state)
            }
            if (creampieNeedsUpdate(state, vulvaNeedsUpdate)) {
                updateCreampie(state, vulvaNeedsUpdate)
            }
            if (vulvaNeedsUpdate) {
                val deferPatchCommit = state.betaRealismFullFrontThigh ||
                    (state.betaRealismProximalMedialThighVolume && (
                        state.betaRealismProximalMedialThighVolumeStrength > 1e-4f ||
                            state.betaRealismProximalMedialSuperiorReach > 1e-4f ||
                            state.betaRealismProximalMedialFemoralInfluence > 1e-4f
                        ))
                updateBlossomVulvaPatch(state, commitPatch = !deferPatchCommit)
                updateVaginalCanal(state)
                updateSpeculum(state)
                updateCanalToy(state)
                updateClitoralGlans(state, includeLithotomy = true)
                updateContinuousLabiaHoodArch(state, includeLithotomy = true)
                markVulvaClean(state, includeLithotomy = true)
                lastGlansArousalSwell = state.arousalWetness
                lastGlansEngorgement = effectiveEngorgement
                lastArchEngorgement = effectiveEngorgement
            } else if (state.arousalWetness != lastGlansArousalSwell || effectiveEngorgement != lastGlansEngorgement) {
                // Lightweight glans-only update for smooth HR-linked & 50% peak clitoral engorgement
                updateClitoralGlans(state, includeLithotomy = true)
                if ((state.vulvaRealism.followThrough || state.vulvaRealism.hoodedClitoris) &&
                    !(abs(effectiveEngorgement - lastArchEngorgement) <= 0.01f)
                ) {
                    // Throttled: rebuild the swelling labia/hood only on a visible engorgement step.
                    updateContinuousLabiaHoodArch(state, includeLithotomy = true)
                    lastArchEngorgement = effectiveEngorgement
                }
                lastGlansArousalSwell = state.arousalWetness
                lastGlansEngorgement = effectiveEngorgement
            }

            val allFoursChanged = state.allFoursMode != lastAppliedAllFoursMode
            if (allFoursChanged) {
                blossomDrapeMeshes = if (state.allFoursMode) {
                    val afMesh = allFoursExamCushionMesh ?: BlossomBodyBuilder.buildAllFoursExamCushionMesh(
                        buildIndices = ::buildGridIndices,
                        computeNormals = ::computeGridNormals
                    ).also { allFoursExamCushionMesh = it }
                    listOf(afMesh)
                } else {
                    listOf(examCushionMesh)
                }
            }
            // A free pose's ground ([Ground]): the table lies on it (moved rigidly from the all-fours table's frame).
            if (state.allFoursMode) {
                val tableGround = FreeLegPose.of(state)?.ground ?: Ground.ALL_FOURS
                if (tableGround != lastTableGround) {
                    allFoursExamCushionMesh?.let { placeTable(it, tableGround) }
                    lastTableGround = tableGround
                }
            }
            val asymmetryChanged = state.astra.asymmetry != lastAstraAsymmetry
            val breastStructureChanged = asymmetryChanged ||
                allFoursChanged ||
                state.astra.chestBlend != lastChestBlend ||
                state.breastSize != lastAppliedBreastSize ||
                state.betaBreastSizeBoost != lastAppliedBreastSizeBoost
            val breastsChanged = breastStructureChanged ||
                (state.astra.chestBlend && state.selfSpreadPose != lastAppliedSelfSpreadPose) ||
                state.leftBreastX != lastAppliedBreastLeftX ||
                state.leftBreastY != lastAppliedBreastLeftY ||
                state.rightBreastX != lastAppliedBreastRightX ||
                state.rightBreastY != lastAppliedBreastRightY
            if (breastsChanged) {
                updateBlossomBreasts(state, structureChanged = breastStructureChanged)
                lastAstraAsymmetry = state.astra.asymmetry
                lastChestBlend = state.astra.chestBlend
                lastAppliedBreastLeftX = state.leftBreastX
                lastAppliedBreastLeftY = state.leftBreastY
                lastAppliedBreastRightX = state.rightBreastX
                lastAppliedBreastRightY = state.rightBreastY
                lastAppliedBreastSize = state.breastSize
                lastAppliedBreastSizeBoost = state.betaBreastSizeBoost
            }
            val legsSpreadChanged = state.leftLegSpread != lastAppliedLeftLegSpread ||
                state.rightLegSpread != lastAppliedRightLegSpread
            val kneeShiftChanged = state.leftKneeShift != lastAppliedLeftKneeShift ||
                state.rightKneeShift != lastAppliedRightKneeShift
            val feetChanged = state.astra.feet != (footContours != null)
            if (feetChanged) {
                if (state.astra.feet) {
                    footContours = AstraFootContours(blossomLegSkinCache, blossomBodyMesh)
                } else {
                    footContours?.restore(blossomLegSkinCache)
                    footContours = null
                }
            }
            val toesChanged = feetChanged || state.leftToeWiggle != lastAppliedLeftToeWiggle ||
                state.rightToeWiggle != lastAppliedRightToeWiggle
            val hipThighSwingChanged = state.betaRealismHipThighSwing != lastAppliedBetaRealismHipThighSwing
            val upperThighPivotChanged = state.betaRealismUpperThighPivot != lastAppliedBetaRealismUpperThighPivot
            val fullFrontThighChanged = state.betaRealismFullFrontThigh != lastAppliedBetaRealismFullFrontThigh
            // The kneeling skin warp already rolls the inner thigh toward the
            // pelvis. Applying the full supine correction as well pinches it.
            val proximalScale = if (state.allFoursMode) 0.25f else 1f
            val effProxMedVolStrength = if (state.betaRealismProximalMedialThighVolume) {
                state.betaRealismProximalMedialThighVolumeStrength.coerceIn(0f, 1f) * proximalScale
            } else {
                0f
            }
            val effProxMedSupReach = if (state.betaRealismProximalMedialThighVolume) {
                state.betaRealismProximalMedialSuperiorReach.coerceIn(0f, 1f) * proximalScale
            } else {
                0f
            }
            val effProxMedFemInf = if (state.betaRealismProximalMedialThighVolume) {
                state.betaRealismProximalMedialFemoralInfluence.coerceIn(0f, 1f) * proximalScale
            } else {
                0f
            }
            val proxMedVolChanged = state.betaRealismProximalMedialThighVolume != lastAppliedBetaRealismProximalMedialThighVolume ||
                (state.betaRealismProximalMedialThighVolume && (
                    state.betaRealismProximalMedialThighVolumeStrength != lastAppliedBetaRealismProximalMedialThighVolumeStrength ||
                        state.betaRealismProximalMedialSuperiorReach != lastAppliedBetaRealismProximalMedialSuperiorReach ||
                        state.betaRealismProximalMedialFemoralInfluence != lastAppliedBetaRealismProximalMedialFemoralInfluence
                    ))
            val sdfThighOwnershipChanged = state.betaRealismSdfThighOwnership != lastAppliedBetaRealismSdfThighOwnership
            val cleanSdfThighRingChanged = state.betaRealismCleanSdfThighRing != lastAppliedBetaRealismCleanSdfThighRing
            val gluteContinuityChanged = state.betaRealismGlutealFemoralContinuity != lastAppliedBetaRealismGlutealFemoralContinuity
            val inferoGluteChanged = state.betaRealismInferomedialGlutealCoupling != lastAppliedBetaRealismInferomedialGlutealCoupling
            val pelvicSeamContChanged = state.betaRealismPelvicSeamContinuity != lastAppliedBetaRealismPelvicSeamContinuity
            val infGluteReconcileChanged = state.betaRealismInferiorGlutealReconcile != lastAppliedBetaRealismInferiorGlutealReconcile
            val coreMaskSmoothChanged = state.betaRealismCoreMaskSmoothAndGluteCurve != lastAppliedBetaRealismCoreMaskSmoothAndGluteCurve
            val kneeDeformChanged = state.betaRealismKneeDeformationCorrection != lastAppliedBetaRealismKneeDeformationCorrection
            val jointVolPresChanged = state.betaRealismJointVolumePreservation != lastAppliedBetaRealismJointVolumePreservation
            // The v65/v66 refill assumes a mattress floor. Keep it on the loaded shape only.
            val effInfGluteVolStrength = if (!mattressContact.unloaded && state.betaRealismInferomedialGlutealVolume) {
                state.betaRealismInferomedialGlutealVolumeStrength.coerceIn(0f, 1f)
            } else {
                0f
            }
            val infGluteVolChanged = state.betaRealismInferomedialGlutealVolume != lastAppliedBetaRealismInferomedialGlutealVolume ||
                (state.betaRealismInferomedialGlutealVolume &&
                    state.betaRealismInferomedialGlutealVolumeStrength != lastAppliedBetaRealismInferomedialGlutealVolumeStrength)
            val distGluteVolChanged = state.betaRealismDistributedGlutealVolume != lastAppliedBetaRealismDistributedGlutealVolume
            val effDiagDeformStage = if (state.betaDiagThighWeightHeatmap) {
                state.betaDiagDeformStage.coerceIn(0, BlossomLegIkRig.DEFORM_STAGE_CONSTRAINTS)
            } else {
                BlossomLegIkRig.DEFORM_STAGE_FINAL
            }
            val diagDeformStageChanged = effDiagDeformStage != lastAppliedDiagDeformStage
            val tremorChanged = state.leftLegTremor != lastAppliedLeftLegTremor ||
                state.rightLegTremor != lastAppliedRightLegTremor
            val footPlantedChanged = state.leftFootPlanted != lastAppliedLeftFootPlanted ||
                state.rightFootPlanted != lastAppliedRightFootPlanted
            val legExtendChanged = state.leftLegExtend != lastAppliedLeftLegExtend ||
                state.rightLegExtend != lastAppliedRightLegExtend ||
                state.frogLegs != lastAppliedFrogLegs ||
                LegRaise.of(state, -1f) != lastAppliedLeftLegRaise || LegRaise.of(state, 1f) != lastAppliedRightLegRaise ||
                FreeLegPose.of(state)?.withoutArms != lastAppliedFreePose
            val legsChanged = state.toesTucked != lastToesTucked || contactChanged || allFoursChanged || legsSpreadChanged || kneeShiftChanged || toesChanged ||
                hipThighSwingChanged || upperThighPivotChanged || fullFrontThighChanged ||
                proxMedVolChanged || sdfThighOwnershipChanged || cleanSdfThighRingChanged ||
                gluteContinuityChanged || inferoGluteChanged || pelvicSeamContChanged || infGluteReconcileChanged ||
                coreMaskSmoothChanged || kneeDeformChanged || jointVolPresChanged || infGluteVolChanged || distGluteVolChanged ||
                diagDeformStageChanged || tremorChanged || footPlantedChanged || legExtendChanged
            val glutesChanged = state.leftGluteX != lastAppliedLeftGluteX ||
                state.leftGluteY != lastAppliedLeftGluteY ||
                state.rightGluteX != lastAppliedRightGluteX ||
                state.rightGluteY != lastAppliedRightGluteY
            var bodyMeshDirty = false
            var nailsMeshDirty = false

            if (legsChanged || glutesChanged) {
                val legsAtExactRest = !state.allFoursMode &&
                    abs(state.leftLegSpread) < 1e-4f &&
                    abs(state.rightLegSpread) < 1e-4f &&
                    abs(state.leftKneeShift) < 1e-4f &&
                    abs(state.rightKneeShift) < 1e-4f &&
                    abs(state.leftLegTremor) < 1e-4f &&
                    abs(state.rightLegTremor) < 1e-4f &&
                    abs(state.leftLegExtend) < 1e-4f &&
                    abs(state.rightLegExtend) < 1e-4f &&
                    abs(state.frogLegs) < 1e-4f &&
                    !LegRaise.any(state) &&
                    !state.leftFootPlanted &&
                    !state.rightFootPlanted
                if (hipThighSwingChanged || legsAtExactRest) {
                    blossomLegHeelTracker.reset()
                }
                if (lastAppliedDiagDeformStage == BlossomLegIkRig.DEFORM_STAGE_SKELETAL_RAW &&
                    effDiagDeformStage != BlossomLegIkRig.DEFORM_STAGE_SKELETAL_RAW
                ) {
                    BlossomLegIkRig.restoreVulvaPatchFromRestSnapshot(
                        vulvaPatchMesh = blossomVulvaPatchMesh,
                        cache = blossomVulvaPatchCache
                    )
                }
                legShadowContact = BlossomSdfBodyBuilder.applyLegSpread(
                    bodyMesh = blossomBodyMesh,
                    toesMesh = blossomToesMesh,
                    nailsMesh = blossomNailsMesh,
                    cache = blossomLegSkinCache,
                    leftLegSpread = state.leftLegSpread,
                    rightLegSpread = state.rightLegSpread,
                    // v33.0: Always sync toes & toenails whenever ANY leg/knee/IK/tremor/plant/extend input changes
                    includeToesAndNails = legsChanged,
                    commitBody = false,
                    leftKneeShift = state.leftKneeShift,
                    rightKneeShift = state.rightKneeShift,
                    leftToeWiggle = state.leftToeWiggle,
                    rightToeWiggle = state.rightToeWiggle,
                    useHipAnchoredThighSwing = state.betaRealismHipThighSwing,
                    useUpperThighPivot = state.betaRealismUpperThighPivot,
                    useFullFrontThigh = state.betaRealismFullFrontThigh,
                    leftLegTremor = state.leftLegTremor,
                    rightLegTremor = state.rightLegTremor,
                    leftFootPlanted = state.leftFootPlanted,
                    rightFootPlanted = state.rightFootPlanted,
                    heelTracker = blossomLegHeelTracker,
                    commitNails = false,
                    vulvaPatchMesh = blossomVulvaPatchMesh,
                    vulvaPatchCache = blossomVulvaPatchCache,
                    leftLegExtend = state.leftLegExtend,
                    rightLegExtend = state.rightLegExtend,
                    deferPatchSeamLock = true,
                    proximalMedialVolumeStrength = effProxMedVolStrength,
                    proximalMedialSuperiorReach = effProxMedSupReach,
                    proximalMedialFemoralInfluence = effProxMedFemInf,
                    useSdfThighOwnership = state.betaRealismSdfThighOwnership,
                    useCleanSdfThighRing = state.betaRealismCleanSdfThighRing,
                    useGlutealFemoralContinuity = state.betaRealismGlutealFemoralContinuity,
                    useInferomedialGlutealCoupling = state.betaRealismInferomedialGlutealCoupling,
                    usePelvicSeamContinuity = state.betaRealismPelvicSeamContinuity,
                    useInferiorGlutealReconcile = state.betaRealismInferiorGlutealReconcile,
                    useCoreMaskSmoothAndGluteCurve = state.betaRealismCoreMaskSmoothAndGluteCurve,
                    useKneeDeformationCorrection = state.betaRealismKneeDeformationCorrection,
                    useJointVolumePreservation = state.betaRealismJointVolumePreservation,
                    inferomedialGlutealVolumeStrength = effInfGluteVolStrength,
                    useDistributedGlutealVolume = state.betaRealismDistributedGlutealVolume,
                    diagDeformStage = effDiagDeformStage,
                    toesTucked = state.toesTucked,
                    allFoursMode = state.allFoursMode,
                    frogLegs = state.frogLegs,
                    freePose = FreeLegPose.of(state),
                    leftLegRaise = LegRaise.of(state, -1f),
                    rightLegRaise = LegRaise.of(state, 1f),
                    pelvisJoint = OnBackTilt.pelvisJoint(state),
                    bodyBind = blossomBodyBindHoleData
                )
                val anyProxMedActive = effProxMedVolStrength > 1e-4f || effProxMedSupReach > 1e-4f || effProxMedFemInf > 1e-4f
                val patchDriven = state.betaRealismFullFrontThigh || anyProxMedActive || effInfGluteVolStrength > 1e-4f
                if (!patchDriven && lastAppliedPatchFullFrontThigh) {
                    BlossomLegIkRig.restoreVulvaPatchFromRestSnapshot(
                        vulvaPatchMesh = blossomVulvaPatchMesh,
                        cache = blossomVulvaPatchCache
                    )
                }
                lastAppliedPatchFullFrontThigh = patchDriven
                bodyMeshDirty = true
                if (legsChanged) {
                    nailsMeshDirty = true
                }
                val glutesNowZero = abs(state.leftGluteX) < 1e-4f && abs(state.leftGluteY) < 1e-4f &&
                    abs(state.rightGluteX) < 1e-4f && abs(state.rightGluteY) < 1e-4f
                val glutesWereZero = !lastAppliedLeftGluteX.isNaN() &&
                    abs(lastAppliedLeftGluteX) < 1e-4f && abs(lastAppliedLeftGluteY) < 1e-4f &&
                    abs(lastAppliedRightGluteX) < 1e-4f && abs(lastAppliedRightGluteY) < 1e-4f
                if (effDiagDeformStage == BlossomLegIkRig.DEFORM_STAGE_FINAL && !(glutesNowZero && glutesWereZero)) {
                    BlossomSdfBodyBuilder.applyGluteElasticity(
                        bodyMesh = blossomBodyMesh,
                        cache = blossomGluteSkinCache,
                        leftGluteX = state.leftGluteX,
                        leftGluteY = state.leftGluteY,
                        rightGluteX = state.rightGluteX,
                        rightGluteY = state.rightGluteY,
                        commitBody = false,
                        supineContact = !mattressContact.unloaded
                    )
                }
                // v51.0–v65.0 Geometric normal continuity across the deformed pelvic-thigh, gluteal-femoral & knee bands
                if (effDiagDeformStage == BlossomLegIkRig.DEFORM_STAGE_FINAL &&
                    (((state.betaRealismFullFrontThigh || state.betaRealismKneeDeformationCorrection) && (!legsAtExactRest || !glutesNowZero)) ||
                        anyProxMedActive || effInfGluteVolStrength > 1e-4f)
                ) {
                    val poseMag = max(
                        max(abs(state.leftLegSpread), abs(state.rightLegSpread)),
                        max(
                            max(abs(state.leftKneeShift), abs(state.rightKneeShift)),
                            max(
                                max(max(abs(state.leftLegExtend), abs(state.rightLegExtend)), max(LegRaise.of(state, -1f), LegRaise.of(state, 1f)) / 60f),
                                max(max(abs(state.leftGluteX), abs(state.leftGluteY)), max(abs(state.rightGluteX), abs(state.rightGluteY)))
                            )
                        )
                    )
                    val normalStrength = if (state.allFoursMode) {
                        1f
                    } else if ((state.betaRealismFullFrontThigh || state.betaRealismKneeDeformationCorrection) && (!legsAtExactRest || !glutesNowZero)) {
                        (poseMag / 0.25f).coerceIn(0f, 1f)
                    } else 0f
                    BlossomLegIkRig.applyPelvicThighGeometricNormals(
                        bodyMesh = blossomBodyMesh,
                        cache = blossomLegSkinCache,
                        poseStrength = normalStrength,
                        proximalMedialVolumeStrength = effProxMedVolStrength,
                        proximalMedialSuperiorReach = effProxMedSupReach,
                        proximalMedialFemoralInfluence = effProxMedFemInf,
                        useSdfThighOwnership = state.betaRealismFullFrontThigh && state.betaRealismSdfThighOwnership,
                        useCleanSdfThighRing = state.betaRealismFullFrontThigh && state.betaRealismCleanSdfThighRing,
                        useGlutealFemoralContinuity = state.betaRealismFullFrontThigh && state.betaRealismGlutealFemoralContinuity,
                        useInferomedialGlutealCoupling = state.betaRealismFullFrontThigh && state.betaRealismInferomedialGlutealCoupling,
                        usePelvicSeamContinuity = state.betaRealismFullFrontThigh && state.betaRealismPelvicSeamContinuity,
                        useInferiorGlutealReconcile = state.betaRealismFullFrontThigh && state.betaRealismInferiorGlutealReconcile,
                        useCoreMaskSmoothAndGluteCurve = state.betaRealismFullFrontThigh && state.betaRealismCoreMaskSmoothAndGluteCurve,
                        useKneeDeformationCorrection = state.betaRealismKneeDeformationCorrection,
                        inferomedialGlutealVolumeStrength = effInfGluteVolStrength,
                        useDistributedGlutealVolume = state.betaRealismDistributedGlutealVolume
                    )
                }
                if (state.allFoursMode && effDiagDeformStage == BlossomLegIkRig.DEFORM_STAGE_FINAL) {
                    smoothAllFoursFoldNormals()
                }
                // v51.0–v66.0 Authoritative post-body barycentric Seam D reconstruction (skipped in intermediate stage isolation)
                if (state.betaRealismFullFrontThigh || anyProxMedActive || effInfGluteVolStrength > 1e-4f) {
                    if (effDiagDeformStage == BlossomLegIkRig.DEFORM_STAGE_FINAL) {
                        BlossomLegIkRig.reconstructVulvaPatchSeamFromDeformedBody(
                            bodyMesh = blossomBodyMesh,
                            vulvaPatchMesh = blossomVulvaPatchMesh,
                            cache = blossomVulvaPatchCache,
                            seamSmoothActive = state.betaSmoothVulvaSeam,
                            commitPatch = true,
                            useInferomedialGlutealCoupling = state.betaRealismFullFrontThigh && state.betaRealismInferomedialGlutealCoupling,
                            usePelvicSeamContinuity = state.betaRealismFullFrontThigh && state.betaRealismPelvicSeamContinuity,
                            useInferiorGlutealReconcile = state.betaRealismFullFrontThigh && state.betaRealismInferiorGlutealReconcile,
                            useCoreMaskSmoothAndGluteCurve = state.betaRealismFullFrontThigh && state.betaRealismCoreMaskSmoothAndGluteCurve,
                            inferomedialGlutealVolumeStrength = effInfGluteVolStrength,
                            useDistributedGlutealVolume = state.betaRealismDistributedGlutealVolume
                        )
                    } else {
                        blossomVulvaPatchMesh.commitVertices()
                    }
                }
                lastAppliedLeftLegSpread = state.leftLegSpread
                lastAppliedRightLegSpread = state.rightLegSpread
                lastAppliedLeftKneeShift = state.leftKneeShift
                lastAppliedRightKneeShift = state.rightKneeShift
                lastAppliedLeftToeWiggle = state.leftToeWiggle
                lastAppliedRightToeWiggle = state.rightToeWiggle
                lastAppliedBetaRealismHipThighSwing = state.betaRealismHipThighSwing
                lastAppliedBetaRealismUpperThighPivot = state.betaRealismUpperThighPivot
                lastAppliedBetaRealismFullFrontThigh = state.betaRealismFullFrontThigh
                lastAppliedBetaRealismProximalMedialThighVolume = state.betaRealismProximalMedialThighVolume
                lastAppliedBetaRealismProximalMedialThighVolumeStrength = state.betaRealismProximalMedialThighVolumeStrength
                lastAppliedBetaRealismProximalMedialSuperiorReach = state.betaRealismProximalMedialSuperiorReach
                lastAppliedBetaRealismProximalMedialFemoralInfluence = state.betaRealismProximalMedialFemoralInfluence
                lastAppliedBetaRealismSdfThighOwnership = state.betaRealismSdfThighOwnership
                lastAppliedBetaRealismCleanSdfThighRing = state.betaRealismCleanSdfThighRing
                lastAppliedBetaRealismGlutealFemoralContinuity = state.betaRealismGlutealFemoralContinuity
                lastAppliedBetaRealismInferomedialGlutealCoupling = state.betaRealismInferomedialGlutealCoupling
                lastAppliedBetaRealismPelvicSeamContinuity = state.betaRealismPelvicSeamContinuity
                lastAppliedBetaRealismInferiorGlutealReconcile = state.betaRealismInferiorGlutealReconcile
                lastAppliedBetaRealismCoreMaskSmoothAndGluteCurve = state.betaRealismCoreMaskSmoothAndGluteCurve
                lastAppliedBetaRealismKneeDeformationCorrection = state.betaRealismKneeDeformationCorrection
                lastAppliedBetaRealismJointVolumePreservation = state.betaRealismJointVolumePreservation
                lastAppliedBetaRealismInferomedialGlutealVolume = state.betaRealismInferomedialGlutealVolume
                lastAppliedBetaRealismInferomedialGlutealVolumeStrength = state.betaRealismInferomedialGlutealVolumeStrength
                lastAppliedBetaRealismDistributedGlutealVolume = state.betaRealismDistributedGlutealVolume
                lastAppliedDiagDeformStage = effDiagDeformStage
                lastAppliedLeftLegTremor = state.leftLegTremor
                lastAppliedRightLegTremor = state.rightLegTremor
                lastAppliedLeftFootPlanted = state.leftFootPlanted
                lastAppliedRightFootPlanted = state.rightFootPlanted
                lastAppliedLeftLegExtend = state.leftLegExtend
                lastAppliedRightLegExtend = state.rightLegExtend
                lastAppliedFrogLegs = state.frogLegs
                lastAppliedLeftLegRaise = LegRaise.of(state, -1f)
                lastAppliedRightLegRaise = LegRaise.of(state, 1f)
                lastAppliedFreePose = FreeLegPose.of(state)?.withoutArms
                lastAppliedLeftGluteX = state.leftGluteX
                lastAppliedLeftGluteY = state.leftGluteY
                lastAppliedRightGluteX = state.rightGluteX
                lastAppliedRightGluteY = state.rightGluteY
            } else if (vulvaNeedsUpdate && (state.betaRealismFullFrontThigh || effProxMedVolStrength > 1e-4f || effProxMedSupReach > 1e-4f || effProxMedFemInf > 1e-4f || effInfGluteVolStrength > 1e-4f)) {
                // Re-apply outer-skirt thigh deformation + authoritative barycentric Seam D lock
                // onto the freshly rebuilt vulva patch so touching the labia/hood while legs/glutes are posed
                // never breaks Seam D continuity.
                if (state.betaRealismFullFrontThigh || effInfGluteVolStrength > 1e-4f) {
                    val pairSol = BlossomLegIkRig.solveLegPairIk(
                        leftSpread = state.leftLegSpread,
                        rightSpread = state.rightLegSpread,
                        leftKneeShift = state.leftKneeShift,
                        rightKneeShift = state.rightKneeShift,
                        leftTremor = state.leftLegTremor,
                        rightTremor = state.rightLegTremor,
                        leftFootPlanted = state.leftFootPlanted,
                        rightFootPlanted = state.rightFootPlanted,
                        heelTracker = blossomLegHeelTracker,
                        useUpperThighPivot = state.betaRealismUpperThighPivot,
                        useFullFrontThigh = state.betaRealismFullFrontThigh,
                        leftExtend = state.leftLegExtend,
                        rightExtend = state.rightLegExtend,
                        toesTucked = state.toesTucked,
                        allFoursMode = state.allFoursMode,
                        frog = state.frogLegs,
                        freePose = FreeLegPose.of(state),
                        leftRaise = LegRaise.of(state, -1f),
                        rightRaise = LegRaise.of(state, 1f)
                    )
                    // A raised leg's patch skin is posed as it lay on the bed, then turned up ([LegRaiseSkin]).
                    BlossomLegIkRig.applyFullFrontThighToVulvaPatch(
                        vulvaPatchMesh = blossomVulvaPatchMesh,
                        cache = blossomVulvaPatchCache,
                        pairSol = pairSol.onTheBed(),
                        commitPatch = false,
                        proximalMedialVolumeStrength = effProxMedVolStrength,
                        proximalMedialSuperiorReach = effProxMedSupReach,
                        proximalMedialFemoralInfluence = effProxMedFemInf,
                        useSdfThighOwnership = state.betaRealismSdfThighOwnership,
                        useCleanSdfThighRing = state.betaRealismCleanSdfThighRing,
                        useGlutealFemoralContinuity = state.betaRealismGlutealFemoralContinuity,
                        useInferomedialGlutealCoupling = state.betaRealismInferomedialGlutealCoupling,
                        usePelvicSeamContinuity = state.betaRealismPelvicSeamContinuity,
                        useInferiorGlutealReconcile = state.betaRealismInferiorGlutealReconcile,
                        useCoreMaskSmoothAndGluteCurve = state.betaRealismCoreMaskSmoothAndGluteCurve,
                        useJointVolumePreservation = state.betaRealismJointVolumePreservation,
                        inferomedialGlutealVolumeStrength = effInfGluteVolStrength,
                        useDistributedGlutealVolume = state.betaRealismDistributedGlutealVolume,
                        diagDeformStage = effDiagDeformStage
                    )
                    if (effDiagDeformStage != BlossomLegIkRig.DEFORM_STAGE_REST_SDF) {
                        LegRaiseSkin.turnPatch(blossomVulvaPatchMesh, blossomVulvaPatchCache, blossomLegSkinCache, pairSol, commit = false,
                            pelvisJoint = OnBackTilt.pelvisJoint(state))
                    }
                    legShadowContact = BlossomLegIkRig.computeLegShadowContact(pairSol, state.leftLegExtend, state.rightLegExtend)
                }
                if (effDiagDeformStage == BlossomLegIkRig.DEFORM_STAGE_FINAL) {
                    BlossomLegIkRig.reconstructVulvaPatchSeamFromDeformedBody(
                        bodyMesh = blossomBodyMesh,
                        vulvaPatchMesh = blossomVulvaPatchMesh,
                        cache = blossomVulvaPatchCache,
                        seamSmoothActive = state.betaSmoothVulvaSeam,
                        commitPatch = true,
                        useInferomedialGlutealCoupling = state.betaRealismFullFrontThigh && state.betaRealismInferomedialGlutealCoupling,
                        usePelvicSeamContinuity = state.betaRealismFullFrontThigh && state.betaRealismPelvicSeamContinuity,
                        useInferiorGlutealReconcile = state.betaRealismFullFrontThigh && state.betaRealismInferiorGlutealReconcile,
                        useCoreMaskSmoothAndGluteCurve = state.betaRealismFullFrontThigh && state.betaRealismCoreMaskSmoothAndGluteCurve,
                        inferomedialGlutealVolumeStrength = effInfGluteVolStrength,
                        useDistributedGlutealVolume = state.betaRealismDistributedGlutealVolume
                    )
                } else {
                    blossomVulvaPatchMesh.commitVertices()
                }
                lastAppliedPatchFullFrontThigh = true
            }
            val leftTransitionActive = state.leftArmFromPose != BlossomArmPose.REST &&
                state.leftArmFromPose != state.leftArmPose &&
                state.leftArmTransition < 0.999f
            val rightTransitionActive = state.rightArmFromPose != BlossomArmPose.REST &&
                state.rightArmFromPose != state.rightArmPose &&
                state.rightArmTransition < 0.999f
            val useIndependentArms = state.leftArmPose != BlossomArmPose.REST ||
                state.rightArmPose != BlossomArmPose.REST ||
                state.leftArmProgress > 0.0001f ||
                state.rightArmProgress > 0.0001f ||
                leftTransitionActive ||
                rightTransitionActive
            val anyLabiaArmActive = state.selfSpreadPose > 0.001f ||
                (state.leftArmProgress > 0.001f &&
                    (state.leftArmPose == BlossomArmPose.SPREAD_LABIA_2H || state.leftArmPose == BlossomArmPose.SPREAD_LABIA_1H_V)) ||
                (state.rightArmProgress > 0.001f &&
                    (state.rightArmPose == BlossomArmPose.SPREAD_LABIA_2H || state.rightArmPose == BlossomArmPose.SPREAD_LABIA_1H_V)) ||
                (leftTransitionActive &&
                    (state.leftArmFromPose == BlossomArmPose.SPREAD_LABIA_2H || state.leftArmFromPose == BlossomArmPose.SPREAD_LABIA_1H_V)) ||
                (rightTransitionActive &&
                    (state.rightArmFromPose == BlossomArmPose.SPREAD_LABIA_2H || state.rightArmFromPose == BlossomArmPose.SPREAD_LABIA_1H_V))
            val anyBreastArmActive =
                (state.leftArmProgress > 0.001f && (state.leftArmPose == BlossomArmPose.GRAB_BREAST || state.leftArmPose == BlossomArmPose.UPPER_CHEST_REST)) ||
                (state.rightArmProgress > 0.001f && (state.rightArmPose == BlossomArmPose.GRAB_BREAST || state.rightArmPose == BlossomArmPose.UPPER_CHEST_REST)) ||
                (leftTransitionActive && (state.leftArmFromPose == BlossomArmPose.GRAB_BREAST || state.leftArmFromPose == BlossomArmPose.UPPER_CHEST_REST)) ||
                (rightTransitionActive && (state.rightArmFromPose == BlossomArmPose.GRAB_BREAST || state.rightArmFromPose == BlossomArmPose.UPPER_CHEST_REST))
            val anyMouthArmActive =
                (state.leftArmProgress > 0.001f && state.leftArmPose == BlossomArmPose.HAND_OVER_MOUTH) ||
                (state.rightArmProgress > 0.001f && state.rightArmPose == BlossomArmPose.HAND_OVER_MOUTH) ||
                (leftTransitionActive && state.leftArmFromPose == BlossomArmPose.HAND_OVER_MOUTH) ||
                (rightTransitionActive && state.rightArmFromPose == BlossomArmPose.HAND_OVER_MOUTH)
            val anyToyArmActive =
                (state.leftArmProgress > 0.001f && state.leftArmPose == BlossomArmPose.HOLD_TOY) ||
                (state.rightArmProgress > 0.001f && state.rightArmPose == BlossomArmPose.HOLD_TOY) ||
                (leftTransitionActive && state.leftArmFromPose == BlossomArmPose.HOLD_TOY) ||
                (rightTransitionActive && state.rightArmFromPose == BlossomArmPose.HOLD_TOY)
            val anyClitoralRubActive =
                (state.leftArmProgress > 0.001f && state.leftArmPose == BlossomArmPose.RUB_CLITORIS) ||
                (state.rightArmProgress > 0.001f && state.rightArmPose == BlossomArmPose.RUB_CLITORIS) ||
                (leftTransitionActive && state.leftArmFromPose == BlossomArmPose.RUB_CLITORIS) ||
                (rightTransitionActive && state.rightArmFromPose == BlossomArmPose.RUB_CLITORIS)
            // Sitting up ([SitUpBend]): the arms are posed in her upper body's frame and written pre-bent.
            val armSitUpAngle = if (includeLithotomyBody) SitUpBend.angle(state) else 0f
            // A free pose: its lower back tips her whole body (her support wrists are reached back through the tip), its
            // free arms stop at her body and legs: her arms follow its arms, legs and back.
            val armFreePose = if (state.allFoursMode) FreeLegPose.of(state) else null
            // An arm dragged on her back rests on her legs too.
            val leftBackArm = state.backArm(-1f)
            val rightBackArm = state.backArm(1f)
            val backArmLegs = if (leftBackArm != null || rightBackArm != null) BlossomLegIkRig.legsOf(state) else null
            val backArmThighs = backArmLegs?.let { listOf(it.left.hip, it.left.knee, it.right.hip, it.right.knee) }
            // Her lower back bent: her arms follow it ([LyingBend]).
            val armLying = if (includeLithotomyBody) LyingBend.of(state) else null
            val armPoseNeedsUpdate = leftBackArm != lastAppliedLeftBackArm || rightBackArm != lastAppliedRightBackArm || backArmThighs != lastAppliedBackArmThighs ||
                state.supportLevel != lastSupportLevel || contactChanged || allFoursChanged || state.astra.hands != lastAstraHands || asymmetryChanged ||
                armFreePose != lastAppliedArmFreePose ||
                armSitUpAngle != lastAppliedArmSitUpAngle || armLying != lastAppliedArmLying ||
                state.selfSpreadPose != lastAppliedSelfSpreadPose ||
                state.leftArmPose != lastAppliedLeftArmPose ||
                state.leftArmProgress != lastAppliedLeftArmProgress ||
                state.leftArmFromPose != lastAppliedLeftArmFromPose ||
                state.leftArmTransition != lastAppliedLeftArmTransition ||
                state.rightArmPose != lastAppliedRightArmPose ||
                state.rightArmProgress != lastAppliedRightArmProgress ||
                state.rightArmFromPose != lastAppliedRightArmFromPose ||
                state.rightArmTransition != lastAppliedRightArmTransition ||
                state.leftArmShift != lastAppliedLeftArmShift ||
                state.rightArmShift != lastAppliedRightArmShift ||
                state.leftFingerCurl != lastAppliedLeftFingerCurl ||
                state.rightFingerCurl != lastAppliedRightFingerCurl ||
                state.betaRealismRelaxedHands != lastAppliedBetaRealismRelaxedHands ||
                state.betaRealismJointVolumePreservation != lastAppliedArmJointVolumePreservation ||
                (anyLabiaArmActive &&
                    (vulvaNeedsUpdate ||
                        state.leftOuter != lastAppliedArmLeftOuter ||
                        state.rightOuter != lastAppliedArmRightOuter)) ||
                // Holding the toy: the hand follows it in and out.
                (anyToyArmActive && vulvaNeedsUpdate) ||
                (anyClitoralRubActive &&
                    (vulvaNeedsUpdate ||
                        state.clitoralRubAngleRad != lastAppliedClitoralRubAngleRad ||
                        state.clitoralRubRadiusScale != lastAppliedClitoralRubRadiusScale)) ||
                (anyBreastArmActive &&
                    (state.breastSize != lastAppliedArmBreastSize ||
                        state.betaBreastSizeBoost != lastAppliedArmBreastBoost ||
                        state.leftBreastX != lastAppliedArmLeftBreastX ||
                        state.leftBreastY != lastAppliedArmLeftBreastY ||
                        state.rightBreastX != lastAppliedArmRightBreastX ||
                        state.rightBreastY != lastAppliedArmRightBreastY)) ||
                (anyMouthArmActive &&
                    (state.headTurn != lastAppliedArmHeadTurn ||
                        state.headPitch != lastAppliedArmHeadPitch ||
                        state.headRollOffset != lastAppliedArmHeadRoll))
            if (armPoseNeedsUpdate) {
                val leftContact = if (anyLabiaArmActive) {
                    toPose(computeOuterLabiaContactTarget(-1f, state, includeLithotomy = true), state)
                } else null
                val rightContact = if (anyLabiaArmActive) {
                    toPose(computeOuterLabiaContactTarget(+1f, state, includeLithotomy = true), state)
                } else null
                val clitoralContact = if (anyClitoralRubActive) {
                    toPose(computeClitoralRubTarget(state, includeLithotomy = true), state)
                } else null
                val toyGrip = speculumFrame?.let { f ->
                    val g = FloatArray(3)
                    if (!state.showSpeculum && BlossomCanalToyBuilder.handGrip(state.canalToy, f, state.canalToyInsert, g)) {
                        BlossomArmIkRig.Vec3(g[0], g[1], g[2])
                    } else null
                }
                if (!useIndependentArms) {
                    BlossomArmIkRig.applyArmAndHandPose(
                        bodyMesh = blossomBodyMesh,
                        palmsMesh = blossomPalmsMesh,
                        handsMesh = blossomHandsMesh,
                        nailsMesh = blossomNailsMesh,
                        cache = blossomArmSkinCache,
                        poseProgress = state.selfSpreadPose,
                        leftOuterSpread = state.leftOuter,
                        rightOuterSpread = state.rightOuter,
                        leftArmMicroShift = state.leftArmShift,
                        rightArmMicroShift = state.rightArmShift,
                        leftFingerMicroCurl = state.leftFingerCurl,
                        rightFingerMicroCurl = state.rightFingerCurl,
                        astraHands = state.astra.hands,
                        relaxedHands = state.betaRealismRelaxedHands,
                        commitBody = false,
                        commitNails = false,
                        leftContactTarget = leftContact,
                        rightContactTarget = rightContact,
                        useJointVolumePreservation = state.betaRealismJointVolumePreservation,
                        supportLevel = state.supportLevel,
                        allFoursMode = state.allFoursMode,
                        sitUpAngle = armSitUpAngle,
                        freePose = armFreePose,
                        freeLegs = armFreePose?.let { BlossomLegIkRig.freePoseLegs(state) } ?: backArmLegs,
                        leftBackArm = leftBackArm,
                        rightBackArm = rightBackArm,
                        lying = armLying
                    )
                } else {
                    val leftCtx = BlossomArmIkRig.ArmPoseContext(
                        liveOuterSpread = state.leftOuter,
                        contactTarget = leftContact,
                        leftContactTarget = leftContact,
                        rightContactTarget = rightContact,
                        breastSize = state.breastSize,
                        breastBoost = state.betaBreastSizeBoost,
                        breastAsymmetry = state.astra.asymmetry,
                        breastShiftX = state.leftBreastX,
                        breastShiftY = state.leftBreastY,
                        headTurn = state.headTurn,
                        headPitch = state.headPitch,
                        headRollOffset = state.headRollOffset,
                        clitoralContactTarget = clitoralContact,
                        clitoralRubAngleRad = state.clitoralRubAngleRad,
                        clitoralRubRadiusScale = state.clitoralRubRadiusScale,
                        toyGrip = toyGrip
                    )
                    val rightCtx = BlossomArmIkRig.ArmPoseContext(
                        liveOuterSpread = state.rightOuter,
                        contactTarget = rightContact,
                        leftContactTarget = leftContact,
                        rightContactTarget = rightContact,
                        breastSize = state.breastSize,
                        breastBoost = state.betaBreastSizeBoost,
                        breastAsymmetry = state.astra.asymmetry,
                        breastShiftX = state.rightBreastX,
                        breastShiftY = state.rightBreastY,
                        headTurn = state.headTurn,
                        headPitch = state.headPitch,
                        headRollOffset = state.headRollOffset,
                        clitoralContactTarget = clitoralContact,
                        clitoralRubAngleRad = state.clitoralRubAngleRad,
                        clitoralRubRadiusScale = state.clitoralRubRadiusScale,
                        toyGrip = toyGrip
                    )
                    BlossomArmIkRig.applyIndependentArmAndHandPose(
                        bodyMesh = blossomBodyMesh,
                        palmsMesh = blossomPalmsMesh,
                        handsMesh = blossomHandsMesh,
                        nailsMesh = blossomNailsMesh,
                        cache = blossomArmSkinCache,
                        leftPose = state.leftArmPose,
                        leftProgress = state.leftArmProgress,
                        rightPose = state.rightArmPose,
                        rightProgress = state.rightArmProgress,
                        leftCtx = leftCtx,
                        rightCtx = rightCtx,
                        leftArmMicroShift = state.leftArmShift,
                        rightArmMicroShift = state.rightArmShift,
                        leftFingerMicroCurl = state.leftFingerCurl,
                        rightFingerMicroCurl = state.rightFingerCurl,
                        astraHands = state.astra.hands,
                        relaxedHands = state.betaRealismRelaxedHands,
                        commitBody = false,
                        commitNails = false,
                        useJointVolumePreservation = state.betaRealismJointVolumePreservation,
                        leftFromPose = state.leftArmFromPose,
                        leftTransition = state.leftArmTransition,
                        rightFromPose = state.rightArmFromPose,
                        rightTransition = state.rightArmTransition,
                        supportLevel = state.supportLevel,
                        allFoursMode = state.allFoursMode,
                        sitUpAngle = armSitUpAngle,
                        freePose = armFreePose,
                        freeLegs = armFreePose?.let { BlossomLegIkRig.freePoseLegs(state) } ?: backArmLegs,
                        leftBackArm = leftBackArm,
                        rightBackArm = rightBackArm,
                        lying = armLying
                    )
                }
                bodyMeshDirty = true
                nailsMeshDirty = true
                lastAppliedArmSitUpAngle = armSitUpAngle
                lastAppliedArmLying = armLying
                lastAppliedArmFreePose = armFreePose
                lastAppliedLeftBackArm = leftBackArm
                lastAppliedRightBackArm = rightBackArm
                lastAppliedBackArmThighs = backArmThighs
                lastAppliedSelfSpreadPose = state.selfSpreadPose
                lastAppliedLeftArmPose = state.leftArmPose
                lastAppliedLeftArmProgress = state.leftArmProgress
                lastAppliedLeftArmFromPose = state.leftArmFromPose
                lastAppliedLeftArmTransition = state.leftArmTransition
                lastAppliedRightArmPose = state.rightArmPose
                lastAppliedRightArmProgress = state.rightArmProgress
                lastAppliedRightArmFromPose = state.rightArmFromPose
                lastAppliedRightArmTransition = state.rightArmTransition
                lastAppliedArmLeftOuter = state.leftOuter
                lastAppliedArmRightOuter = state.rightOuter
                lastAppliedLeftArmShift = state.leftArmShift
                lastAppliedRightArmShift = state.rightArmShift
                lastAppliedLeftFingerCurl = state.leftFingerCurl
                lastAppliedRightFingerCurl = state.rightFingerCurl
                lastAstraHands = state.astra.hands
                lastAppliedBetaRealismRelaxedHands = state.betaRealismRelaxedHands
                lastAppliedArmJointVolumePreservation = state.betaRealismJointVolumePreservation
                lastAppliedArmBreastSize = state.breastSize
                lastAppliedArmBreastBoost = state.betaBreastSizeBoost
                lastAppliedArmLeftBreastX = state.leftBreastX
                lastAppliedArmLeftBreastY = state.leftBreastY
                lastAppliedArmRightBreastX = state.rightBreastX
                lastAppliedArmRightBreastY = state.rightBreastY
                lastAppliedArmHeadTurn = state.headTurn
                lastAppliedArmHeadPitch = state.headPitch
                lastAppliedArmHeadRoll = state.headRollOffset
                lastAppliedClitoralRubAngleRad = state.clitoralRubAngleRad
                lastAppliedClitoralRubRadiusScale = state.clitoralRubRadiusScale
            }
            if (armPoseNeedsUpdate || breastTailDirty) followBreastTailToArms()
            if (state.headTurn != lastAppliedHeadTurn ||
                state.headPitch != lastAppliedHeadPitch ||
                state.eyeBlink != lastAppliedEyeBlink ||
                state.eyeBlinkRightOffset != lastAppliedEyeBlinkRightOffset ||
                state.eyelidGazeTrack != lastAppliedEyelidGazeTrack ||
                state.eyeGazeX != lastAppliedEyeGazeX ||
                state.eyeGazeY != lastAppliedEyeGazeY ||
                state.headRollOffset != lastAppliedHeadRollOffset ||
                state.hairSwayX != lastAppliedHairSwayX ||
                state.hairSwayY != lastAppliedHairSwayY ||
                state.faceWarmth != lastAppliedFaceWarmth ||
                state.faceBrow != lastAppliedFaceBrow ||
                state.faceLipSoft != lastAppliedFaceLipSoft ||
                state.swallowPhase != lastAppliedSwallowPhase ||
                state.nostrilBreath != lastAppliedNostrilBreath ||
                state.mouthOpen != lastAppliedMouthOpen ||
                state.betaRealismSoftRestingEyes != lastAppliedBetaRealismSoftRestingEyes
            ) {
                BlossomUpperBodyBuilder.applyHeadTurn(
                    bodyMesh = blossomBodyMesh,
                    headMesh = blossomHeadMesh,
                    eyesMesh = blossomEyesMesh,
                    hairMesh = blossomHairMesh,
                    cache = blossomHeadRigCache,
                    headTurn = state.headTurn,
                    headPitch = state.headPitch,
                    eyeBlink = if (lastUsedMakeHuman) 0f else state.eyeBlink,
                    eyeGazeX = state.eyeGazeX,
                    eyeGazeY = state.eyeGazeY,
                    headRollOffset = state.headRollOffset,
                    faceWarmth = if (lastUsedMakeHuman) 0f else state.faceWarmth,
                    faceBrow = if (lastUsedMakeHuman) 0f else state.faceBrow,
                    faceLipSoft = if (lastUsedMakeHuman) 0f else state.faceLipSoft,
                    eyeBlinkRightOffset = if (lastUsedMakeHuman) 0f else state.eyeBlinkRightOffset,
                    eyelidGazeTrack = if (lastUsedMakeHuman) 0f else state.eyelidGazeTrack,
                    swallowPhase = if (lastUsedMakeHuman) 0f else state.swallowPhase,
                    nostrilBreath = if (lastUsedMakeHuman) 0f else state.nostrilBreath,
                    mouthOpen = if (lastUsedMakeHuman) 0f else state.mouthOpen,
                    hairWispsMesh = blossomHairWispsMesh,
                    eyelashesMesh = blossomEyelashesMesh,
                    eyelidRimsMesh = if (lastUsedMakeHuman) null else if (state.betaV4EyesAndEyelids || state.betaV5PortraitFace || state.betaV81EyelidAndEyeRealism || state.betaV82EyelidEyeIntegration || state.betaV83AnatomicalFaceSculpt || state.betaV84CraniofacialSdf) blossomEyelidRimsMesh else null,
                    mouthInteriorMesh = if (lastUsedMakeHuman) null else if (state.betaV4MouthAndJaw || state.betaV5PortraitFace || state.betaV81NoseAndLipMouth || state.betaV82OpenMouthAndSkin || state.betaV83AnatomicalFaceSculpt || state.betaV84CraniofacialSdf) blossomMouthInteriorMesh else null,
                    softRestingEyes = state.betaRealismSoftRestingEyes && !lastUsedMakeHuman,
                    commitBody = false,
                    hairSwayX = state.hairSwayX,
                    hairSwayY = state.hairSwayY
                )
                if (blossomHeadRigCache.lastCallModifiedBody) {
                    bodyMeshDirty = true
                }
                lastAppliedHeadTurn = state.headTurn
                lastAppliedHeadPitch = state.headPitch
                lastAppliedEyeBlink = state.eyeBlink
                lastAppliedEyeBlinkRightOffset = state.eyeBlinkRightOffset
                lastAppliedEyelidGazeTrack = state.eyelidGazeTrack
                lastAppliedEyeGazeX = state.eyeGazeX
                lastAppliedEyeGazeY = state.eyeGazeY
                lastAppliedHeadRollOffset = state.headRollOffset
                lastAppliedHairSwayX = state.hairSwayX
                lastAppliedHairSwayY = state.hairSwayY
                lastAppliedFaceWarmth = state.faceWarmth
                lastAppliedFaceBrow = state.faceBrow
                lastAppliedFaceLipSoft = state.faceLipSoft
                lastAppliedSwallowPhase = state.swallowPhase
                lastAppliedNostrilBreath = state.nostrilBreath
                lastAppliedMouthOpen = state.mouthOpen
                lastAppliedBetaRealismSoftRestingEyes = state.betaRealismSoftRestingEyes
            }

            // Coalesced single GPU-buffer sync per update() across legs, glutes, arms, and neck
            // v57.0–v64.0 Optional 12-mode diagnostic visualization pigment encoding (strictly zero-op when OFF)
            val diagHeatmapActive = state.betaDiagThighWeightHeatmap
            val diagMode = state.betaDiagThighWeightMode.coerceIn(0, BlossomLegIkRig.DIAG_MODE_LANDMARKS_JOINTS)
            val diagPoseSensitive = (diagMode == BlossomLegIkRig.DIAG_MODE_DISPLACEMENT) ||
                (diagMode == BlossomLegIkRig.DIAG_MODE_EDGE_STRAIN) ||
                (diagMode == BlossomLegIkRig.DIAG_MODE_TRI_VALIDITY) ||
                (diagMode == BlossomLegIkRig.DIAG_MODE_AREA_STRAIN) ||
                (diagMode == BlossomLegIkRig.DIAG_MODE_NORMAL_DEVIATION) ||
                (diagMode == BlossomLegIkRig.DIAG_MODE_LANDMARKS_JOINTS) ||
                (diagMode == BlossomLegIkRig.DIAG_MODE_EFFECTIVE_W && effProxMedFemInf > 1e-4f)
            val diagHeatmapNeedsSync = diagHeatmapActive != lastAppliedDiagWeightHeatmap ||
                (diagHeatmapActive && (
                    diagMode != lastAppliedDiagWeightMode ||
                        coreMaskSmoothChanged ||
                        kneeDeformChanged ||
                        jointVolPresChanged ||
                        infGluteVolChanged ||
                        distGluteVolChanged ||
                        infGluteReconcileChanged ||
                        pelvicSeamContChanged ||
                        inferoGluteChanged ||
                        gluteContinuityChanged ||
                        cleanSdfThighRingChanged ||
                        sdfThighOwnershipChanged ||
                        fullFrontThighChanged ||
                        upperThighPivotChanged ||
                        proxMedVolChanged ||
                        diagDeformStageChanged ||
                        vulvaNeedsUpdate ||
                        betaChanged ||
                        (diagPoseSensitive && (legsChanged || glutesChanged))
                    ))
            if (diagHeatmapNeedsSync) {
                val stride = DynamicGlMesh.FLOATS_PER_VERTEX
                fun restoreOtherDiagMeshes() {
                    savedOtherDiagPigments?.forEach { (m, saved) ->
                        val d = m.vertexData
                        val n = min(saved.size, m.vertexCount)
                        for (i in 0 until n) d[i * stride + 9] = saved[i]
                        m.commitVertices()
                    }
                    savedOtherDiagPigments = null
                }
                if (diagHeatmapActive) {
                    val bData = blossomBodyMesh.vertexData
                    val bCount = blossomBodyMesh.vertexCount
                    if (savedBodyDiagPigment == null || savedBodyDiagPigment!!.size != bCount || betaChanged) {
                        val saved = FloatArray(bCount)
                        for (i in 0 until bCount) saved[i] = bData[i * stride + 9]
                        savedBodyDiagPigment = saved
                    }
                    val pData = blossomVulvaPatchMesh.vertexData
                    val pCount = blossomVulvaPatchMesh.vertexCount
                    if (savedPatchDiagPigment == null || savedPatchDiagPigment!!.size != pCount || vulvaNeedsUpdate) {
                        val savedP = FloatArray(pCount)
                        for (i in 0 until pCount) savedP[i] = pData[i * stride + 9]
                        savedPatchDiagPigment = savedP
                    }
                    val diagPairSol = if (
                        (diagMode == BlossomLegIkRig.DIAG_MODE_EFFECTIVE_W && effProxMedFemInf > 1e-4f) ||
                        diagMode == BlossomLegIkRig.DIAG_MODE_LANDMARKS_JOINTS
                    ) {
                        BlossomLegIkRig.solveLegPairIk(
                            leftSpread = state.leftLegSpread,
                            rightSpread = state.rightLegSpread,
                            leftKneeShift = state.leftKneeShift,
                            rightKneeShift = state.rightKneeShift,
                            leftTremor = state.leftLegTremor,
                            rightTremor = state.rightLegTremor,
                            leftFootPlanted = state.leftFootPlanted,
                            rightFootPlanted = state.rightFootPlanted,
                            heelTracker = blossomLegHeelTracker,
                            useUpperThighPivot = state.betaRealismUpperThighPivot,
                            useFullFrontThigh = state.betaRealismFullFrontThigh,
                            leftExtend = state.leftLegExtend,
                            rightExtend = state.rightLegExtend,
                            toesTucked = state.toesTucked,
                            allFoursMode = state.allFoursMode,
                            frog = state.frogLegs,
                            freePose = FreeLegPose.of(state),
                            leftRaise = LegRaise.of(state, -1f),
                            rightRaise = LegRaise.of(state, 1f)
                        )
                    } else {
                        null
                    }
                    BlossomLegIkRig.writeDiagnosticOverlayPigments(
                        bodyMesh = blossomBodyMesh,
                        legCache = blossomLegSkinCache,
                        vulvaPatchMesh = blossomVulvaPatchMesh,
                        patchCache = blossomVulvaPatchCache,
                        diagMode = diagMode,
                        useFullFrontThigh = state.betaRealismFullFrontThigh,
                        useUpperThighPivot = state.betaRealismUpperThighPivot,
                        useSdfThighOwnership = state.betaRealismSdfThighOwnership,
                        useCleanSdfThighRing = state.betaRealismCleanSdfThighRing,
                        proximalMedialFemoralInfluence = effProxMedFemInf,
                        pairSol = diagPairSol,
                        useGlutealFemoralContinuity = state.betaRealismGlutealFemoralContinuity,
                        useInferomedialGlutealCoupling = state.betaRealismInferomedialGlutealCoupling,
                        usePelvicSeamContinuity = state.betaRealismPelvicSeamContinuity,
                        useInferiorGlutealReconcile = state.betaRealismInferiorGlutealReconcile,
                        useCoreMaskSmoothAndGluteCurve = state.betaRealismCoreMaskSmoothAndGluteCurve,
                        betaShortPerineum = state.betaShortPerineum,
                        betaPerinealProportion = state.betaRealismPerinealProportion
                    )
                    // Mesh Parts mode (4): assign distinct categorical IDs across ALL rendered skin/mucosa meshes
                    if (diagMode == BlossomLegIkRig.DIAG_MODE_MESH_PARTS) {
                        val partMeshes: List<Pair<DynamicGlMesh, Float>> = listOf(
                            labiaHoodArchMesh to 0.56f,
                            glansMesh to 0.98f,
                            blossomToesMesh to 0.28f,
                            blossomBreastsMesh to 0.42f,
                            blossomHandsMesh to 0.72f,
                            blossomPalmsMesh to 0.72f,
                            blossomHeadMesh to 0.34f
                        )
                        val map = savedOtherDiagPigments ?: java.util.IdentityHashMap<DynamicGlMesh, FloatArray>().also {
                            savedOtherDiagPigments = it
                        }
                        for ((m, partId) in partMeshes) {
                            val d = m.vertexData
                            val n = m.vertexCount
                            val prev = map[m]
                            if (prev == null || prev.size != n || (vulvaNeedsUpdate && (m === labiaHoodArchMesh || m === glansMesh))) {
                                val snap = FloatArray(n)
                                for (i in 0 until n) snap[i] = d[i * stride + 9]
                                map[m] = snap
                            }
                            for (i in 0 until n) d[i * stride + 9] = partId
                            m.commitVertices()
                        }
                    } else if (savedOtherDiagPigments != null) {
                        restoreOtherDiagMeshes()
                    }
                    bodyMeshDirty = true
                } else {
                    savedBodyDiagPigment?.let { saved ->
                        val bData = blossomBodyMesh.vertexData
                        val n = min(saved.size, blossomBodyMesh.vertexCount)
                        for (i in 0 until n) bData[i * stride + 9] = saved[i]
                        bodyMeshDirty = true
                    }
                    savedPatchDiagPigment?.let { saved ->
                        val pData = blossomVulvaPatchMesh.vertexData
                        val n = min(saved.size, blossomVulvaPatchMesh.vertexCount)
                        for (i in 0 until n) pData[i * stride + 9] = saved[i]
                        blossomVulvaPatchMesh.commitVertices()
                    }
                    restoreOtherDiagMeshes()
                    savedBodyDiagPigment = null
                    savedPatchDiagPigment = null
                }
                lastAppliedDiagWeightHeatmap = diagHeatmapActive
                lastAppliedDiagWeightMode = if (diagHeatmapActive) diagMode else -1
            }
            // What a raised leg is kept out of changed: her meshes are uploaded again as they are and it is kept out anew.
            val bentOver = LegRaise.bentOver(state)
            if (bentOver != lastBentOver) {
                lastBentOver = bentOver
                bodyMeshDirty = true
                nailsMeshDirty = true
                if (initialToesVersion == blossomToesMesh.vertexVersion) blossomToesMesh.commitVertices()
            }
            if (bentOver != null && initialToesVersion != blossomToesMesh.vertexVersion) raisedLegs.keepToes(state)
            // A head swap can also commit the torso directly when restoring the seam.
            if (bodyMeshDirty || state.astra.softShoulders != lastSoftShoulders ||
                state.astra.bodyRealism != lastBodyRealism ||
                ((state.astra.softShoulders || state.astra.bodyRealism) && initialBodyVersion != blossomBodyMesh.vertexVersion)
            ) {
                val shoulderPass = if (state.astra.softShoulders) shoulders else null
                when {
                    state.astra.bodyRealism -> contours.commit(blossomBodyMesh, shoulderPass)
                    shoulderPass != null -> shoulderPass.commit(blossomBodyMesh)
                    else -> blossomBodyMesh.commitVertices()
                }
                if (state.allFoursMode) supportContours.smoothUpload(FreeLegPose.of(state)?.back, FreeLegPose.of(state), blossomBodyBindHoleData)
                // Free pose: round her buttocks out at low hip bends, after the contour pass ([FreePoseButtocks]).
                FreeLegPose.of(state)?.let { val pass = freePoseButtocks; pass.captureFold = capturingButtockFold; pass.apply(it) }
                // Off all fours: nothing of her drawn through the ground ([FreeSupport.keepAbove]).
                FreeLegPose.of(state)?.let { freeSupport.keepAbove(it) }
                if (bentOver != null) raisedLegs.keepBody(state)
                lastBodyRealism = state.astra.bodyRealism
                lastSoftShoulders = state.astra.softShoulders
            }
            if (nailsMeshDirty) {
                blossomNailsMesh.commitVertices()
                if (FreeLegPose.of(state) != null) freeSupport.recommitted(blossomNailsMesh)
                // A free pose's lower back: her toenails turn with her pelvis though the nails mesh only tips.
                FreeLegPose.of(state)?.back?.placeToenails(blossomNailsMesh, blossomLegSkinCache.toeNailStartVert)
                if (bentOver != null) raisedLegs.keepToenails(state)
                // Her lower back bent on her back: her fingernails go with her chest, her toenails stay on her toes.
                LyingBend.of(state)?.placeToenails(blossomNailsMesh, blossomLegSkinCache.toeNailStartVert)
                // Off all fours nothing of her through the ground, the nails now committed too ([FreeSupport.keepAbove]).
                FreeLegPose.of(state)?.let { freeSupport.keepAbove(it) }
            }
            val buttPlugNeedsUpdate = state.showButtPlug &&
                (state.showButtPlug != lastAppliedButtPlugShow || bodyMeshDirty || vulvaNeedsUpdate || glutesChanged)
            if (buttPlugNeedsUpdate) {
                val plugMesh = blossomButtPlugMesh ?: BlossomButtPlugBuilder.createEmptyButtPlugMesh().also {
                    blossomButtPlugMesh = it
                }
                val plugAnchor = computeButtPlugAnchor(state, includeLithotomy = true)
                BlossomButtPlugBuilder.updateButtPlugMesh(plugMesh = plugMesh, anchor = plugAnchor)
                BlossomButtPlugBuilder.publishedAnchor = plugAnchor
            }
            if (state.showButtPlug != lastAppliedButtPlugShow) {
                blossomButtPlugMeshes = if (state.showButtPlug) {
                    listOfNotNull(blossomButtPlugMesh)
                } else {
                    BlossomButtPlugBuilder.publishedAnchor = null
                    emptyList()
                }
                lastAppliedButtPlugShow = state.showButtPlug
            }
            val braNeedsUpdate = state.showBra && (
                state.showBra != lastAppliedBraShow ||
                    breastsChanged ||
                    state.selfSpreadPose != lastAppliedBraSelfSpread ||
                    blossomBraMesh == null
                )
            if (braNeedsUpdate) {
                val braMesh = blossomBraMesh ?: BlossomBraBuilder.createEmptyBraMesh().also {
                    blossomBraMesh = it
                }
                BlossomBraBuilder.updateBraMesh(
                    braMesh = braMesh,
                    breastsMesh = blossomBreastsMesh
                )
                lastAppliedBraSelfSpread = state.selfSpreadPose
            }
            if (state.showBra != lastAppliedBraShow || (state.showBra && blossomBraMeshes.isEmpty())) {
                blossomBraMeshes = if (state.showBra) {
                    listOfNotNull(blossomBraMesh)
                } else {
                    emptyList()
                }
                lastAppliedBraShow = state.showBra
            }
            lastToesTucked = state.toesTucked
            lastSupportLevel = state.supportLevel
            lastAppliedAllFoursMode = state.allFoursMode
        } else {
            if (blossomBraMeshes.isNotEmpty()) {
                blossomBraMeshes = emptyList()
            }
            lastAppliedBraShow = false
            val pelvisVulvaNeedsUpdate = lastVulvaLithotomy != false ||
                state.leftOuter != lastVulvaLeftOuter ||
                state.rightOuter != lastVulvaRightOuter ||
                state.leftInner != lastVulvaLeftInner ||
                state.rightInner != lastVulvaRightInner ||
                state.hoodRetract != lastVulvaHoodRetract ||
                state.betaShortPerineum != lastVulvaShortPerineum ||
                state.betaRealismPerinealProportion != lastVulvaPerinealProportion ||
                state.betaSoftLabiaInteriorEdge != lastVulvaSoftInterior ||
                state.betaSoftArchEdge != lastVulvaSoftArchEdge ||
                state.betaPerinealRaphe != lastVulvaRaphe ||
                state.betaV2SeamOnlyPolyOffset != lastVulvaBetaV2SeamOnlyPolyOffset ||
                state.betaV2NonInvertingLabiaFold != lastVulvaBetaV2NonInvertingLabiaFold ||
                state.betaV2AlignedSulcus != lastVulvaBetaV2AlignedSulcus ||
                state.betaV2BalancedUpperVulvaDepth != lastVulvaBetaV2BalancedUpperVulvaDepth ||
                state.betaV2BalancedUpperVulvaDepthWithCrest != lastVulvaBetaV2BalancedUpperVulvaDepthWithCrest ||
                state.betaV2AdjustableVestibularConcavity != lastVulvaBetaV2AdjustableVestibularConcavity ||
                (state.betaV2AdjustableVestibularConcavity &&
                    state.betaV2VestibularConcavity != lastVulvaBetaV2VestibularConcavity) ||
                state.betaV3OrganicContinuity != lastVulvaBetaV3OrganicContinuity ||
                (state.betaV3OrganicContinuity &&
                    state.betaV3ContinuityStrength != lastVulvaBetaV3ContinuityStrength) ||
                state.betaV3AnatomicalAsymmetry != lastVulvaBetaV3AnatomicalAsymmetry ||
                (state.betaV3AnatomicalAsymmetry &&
                    state.betaV3AsymmetryStrength != lastVulvaBetaV3AsymmetryStrength) ||
                state.betaV3RegionalSurfaceDetail != lastVulvaBetaV3RegionalSurfaceDetail ||
                (state.betaV3RegionalSurfaceDetail &&
                    state.betaV3SurfaceStrength != lastVulvaBetaV3SurfaceStrength) ||
                state.betaV3LabialVestibuleBlend != lastVulvaBetaV3LabialVestibuleBlend ||
                (state.betaV3LabialVestibuleBlend &&
                    state.betaV3LabialBlendStrength != lastVulvaBetaV3LabialBlendStrength) ||
                state.betaV3IntricateLabiaFolds != lastVulvaBetaV3IntricateLabiaFolds ||
                (state.betaV3IntricateLabiaFolds &&
                    state.betaV3LabiaFoldsStrength != lastVulvaBetaV3LabiaFoldsStrength) ||
                state.betaV3MedialRootContinuity != lastVulvaBetaV3MedialRootContinuity ||
                (state.betaV3MedialRootContinuity &&
                    state.betaV3MedialRootStrength != lastVulvaBetaV3MedialRootStrength) ||
                state.betaV3HoodMonsBlend != lastVulvaBetaV3HoodMonsBlend ||
                (state.betaV3HoodMonsBlend &&
                    state.betaV3HoodMonsStrength != lastVulvaBetaV3HoodMonsStrength) ||
                state.betaV3HoodMonsUpperBlend != lastVulvaBetaV3HoodMonsUpperBlend ||
                (state.betaV3HoodMonsUpperBlend &&
                    state.betaV3HoodMonsUpperStrength != lastVulvaBetaV3HoodMonsUpperStrength) ||
                state.vulvaRealism != lastVulvaRealism ||
                labiaPullChanged(state) ||
                state.betaV3IntroitusRoundness != lastVulvaBetaV3IntroitusRoundness ||
                state.showButtPlug != lastVulvaButtPlugShow ||
                (state.showButtPlug && state.buttPlugWithdraw != lastVulvaButtPlugWithdraw)
            val effectiveEngorgement = resolveClitoralEngorgement(state)
            if (pelvisVulvaNeedsUpdate) {
                updateContouredPelvis(state)
                updateClitoralGlans(state, includeLithotomy = false)
                updateContinuousLabiaHoodArch(state, includeLithotomy = false)
                markVulvaClean(state, includeLithotomy = false)
                lastGlansArousalSwell = state.arousalWetness
                lastGlansEngorgement = effectiveEngorgement
                lastArchEngorgement = effectiveEngorgement
            } else if (state.arousalWetness != lastGlansArousalSwell || effectiveEngorgement != lastGlansEngorgement) {
                updateClitoralGlans(state, includeLithotomy = false)
                if ((state.vulvaRealism.followThrough || state.vulvaRealism.hoodedClitoris) &&
                    !(abs(effectiveEngorgement - lastArchEngorgement) <= 0.01f)
                ) {
                    // Throttled: rebuild the swelling labia/hood only on a visible engorgement step.
                    updateContinuousLabiaHoodArch(state, includeLithotomy = false)
                    lastArchEngorgement = effectiveEngorgement
                }
                lastGlansArousalSwell = state.arousalWetness
                lastGlansEngorgement = effectiveEngorgement
            }
            if (state.showButtPlug && (state.showButtPlug != lastAppliedButtPlugShow || pelvisVulvaNeedsUpdate)) {
                val plugMesh = blossomButtPlugMesh ?: BlossomButtPlugBuilder.createEmptyButtPlugMesh().also {
                    blossomButtPlugMesh = it
                }
                val plugAnchor = computeButtPlugAnchor(state, includeLithotomy = false)
                BlossomButtPlugBuilder.updateButtPlugMesh(plugMesh = plugMesh, anchor = plugAnchor)
                BlossomButtPlugBuilder.publishedAnchor = plugAnchor
            }
            if (state.showButtPlug != lastAppliedButtPlugShow) {
                blossomButtPlugMeshes = if (state.showButtPlug) {
                    listOfNotNull(blossomButtPlugMesh)
                } else {
                    BlossomButtPlugBuilder.publishedAnchor = null
                    emptyList()
                }
                lastAppliedButtPlugShow = state.showButtPlug
            }
        }
    }

    private fun effectiveTwoHandSpreadProgress(state: VulvaDeformationState): Float {
        val leftTwoHand = if (state.leftArmPose == BlossomArmPose.SPREAD_LABIA_2H) state.leftArmProgress else 0f
        val rightTwoHand = if (state.rightArmPose == BlossomArmPose.SPREAD_LABIA_2H) state.rightArmProgress else 0f
        return max(state.selfSpreadPose, max(leftTwoHand, rightTwoHand))
    }

    private fun resolveClitoralEngorgement(state: VulvaDeformationState): Float =
        if (state.clitoralEngorgement >= 0f) {
            state.clitoralEngorgement.coerceIn(0f, 0.75f)
        } else {
            0.27f * state.arousalWetness.coerceIn(0f, 1f)
        }

    private fun markVulvaClean(state: VulvaDeformationState, includeLithotomy: Boolean) {
        lastVulvaLithotomy = includeLithotomy
        lastVulvaLeftOuter = state.leftOuter
        lastVulvaRightOuter = state.rightOuter
        lastVulvaLeftInner = state.leftInner
        lastVulvaRightInner = state.rightInner
        lastVulvaHoodRetract = state.hoodRetract
        lastVulvaGluteLX = state.leftGluteX
        lastVulvaGluteLY = state.leftGluteY
        lastVulvaGluteRX = state.rightGluteX
        lastVulvaGluteRY = state.rightGluteY
        lastVulvaShortPerineum = state.betaShortPerineum
        lastVulvaPerinealProportion = state.betaRealismPerinealProportion
        lastVulvaSmoothSeam = state.betaSmoothVulvaSeam
        lastVulvaBlendSeamColor = state.betaBlendVulvaSeamColor
        lastVulvaSoftInterior = state.betaSoftLabiaInteriorEdge
        lastVulvaSoftArchEdge = state.betaSoftArchEdge
        lastVulvaRaphe = state.betaPerinealRaphe
        lastVulvaBetaV2SeamOnlyPolyOffset = state.betaV2SeamOnlyPolyOffset
        lastVulvaBetaV2NonInvertingLabiaFold = state.betaV2NonInvertingLabiaFold
        lastVulvaBetaV2AlignedSulcus = state.betaV2AlignedSulcus
        lastVulvaBetaV2BalancedUpperVulvaDepth = state.betaV2BalancedUpperVulvaDepth
        lastVulvaBetaV2BalancedUpperVulvaDepthWithCrest = state.betaV2BalancedUpperVulvaDepthWithCrest
        lastVulvaBetaV2AdjustableVestibularConcavity = state.betaV2AdjustableVestibularConcavity
        lastVulvaBetaV2VestibularConcavity = state.betaV2VestibularConcavity
        lastVulvaBetaV3OrganicContinuity = state.betaV3OrganicContinuity
        lastVulvaBetaV3ContinuityStrength = state.betaV3ContinuityStrength
        lastVulvaBetaV3AnatomicalAsymmetry = state.betaV3AnatomicalAsymmetry
        lastVulvaBetaV3AsymmetryStrength = state.betaV3AsymmetryStrength
        lastVulvaBetaV3RegionalSurfaceDetail = state.betaV3RegionalSurfaceDetail
        lastVulvaBetaV3SurfaceStrength = state.betaV3SurfaceStrength
        lastVulvaBetaV3LabialVestibuleBlend = state.betaV3LabialVestibuleBlend
        lastVulvaBetaV3LabialBlendStrength = state.betaV3LabialBlendStrength
        lastVulvaBetaV3IntricateLabiaFolds = state.betaV3IntricateLabiaFolds
        lastVulvaBetaV3LabiaFoldsStrength = state.betaV3LabiaFoldsStrength
        lastVulvaBetaV3MedialRootContinuity = state.betaV3MedialRootContinuity
        lastVulvaBetaV3MedialRootStrength = state.betaV3MedialRootStrength
        lastVulvaBetaV3HoodMonsBlend = state.betaV3HoodMonsBlend
        lastVulvaBetaV3HoodMonsStrength = state.betaV3HoodMonsStrength
        lastVulvaBetaV3HoodMonsUpperBlend = state.betaV3HoodMonsUpperBlend
        lastVulvaBetaV3HoodMonsUpperStrength = state.betaV3HoodMonsUpperStrength
        lastVulvaRealism = state.vulvaRealism
        lastLabiaPull[0] = state.leftPullX; lastLabiaPull[1] = state.leftPullY; lastLabiaPull[2] = state.leftPullAnchorY
        lastLabiaPull[3] = state.rightPullX; lastLabiaPull[4] = state.rightPullY; lastLabiaPull[5] = state.rightPullAnchorY
        lastLabiaPull[6] = state.leftPull2X; lastLabiaPull[7] = state.leftPull2Y; lastLabiaPull[8] = state.leftPull2AnchorY
        lastLabiaPull[9] = state.rightPull2X; lastLabiaPull[10] = state.rightPull2Y; lastLabiaPull[11] = state.rightPull2AnchorY
        lastVulvaBetaV3IntroitusRoundness = state.betaV3IntroitusRoundness
        lastVulvaButtPlugShow = state.showButtPlug
        lastVulvaButtPlugWithdraw = state.buttPlugWithdraw
        lastVulvaSpeculumShow = state.showSpeculum
        lastVulvaSpeculumInsert = state.speculumInsert
        lastVulvaCanalToy = state.canalToy
        lastVulvaFreePose = FreeLegPose.of(state)?.withoutArms
        lastVulvaCanalToyInsert = state.canalToyInsert
        lastVulvaSelfSpreadPose = effectiveTwoHandSpreadProgress(state)
        val rubW = clitoralRubContactWeight(state)
        lastVulvaRubW = rubW
        lastVulvaRubAngle = if (rubW > 1e-5f) state.clitoralRubAngleRad else 0f
        lastVulvaRubScale = if (rubW > 1e-5f) state.clitoralRubRadiusScale else 0f
    }

    private fun updateBlossomBreasts(s: VulvaDeformationState, structureChanged: Boolean = true) {
        val updatedMask = BlossomUpperBodyBuilder.updateBlossomBreastsMesh(
            mesh = blossomBreastsMesh,
            cache = blossomBreastsCache,
            state = s,
            computeNormals = ::computeGridNormals
        )
        val existing = breastTail
        if (!structureChanged && existing != null) {
            if (updatedMask == 0) return
            // Pure breast drag: reuse the static rest body-vertex bindings and refresh ONLY the sides
            // actually rewritten by updateBlossomBreastsMesh so the untouched side's already-followed
            // tail coordinates are never copied back into base (preventing per-frame runaway growth!).
            val stride = DynamicGlMesh.FLOATS_PER_VERTEX
            val b = blossomBreastsMesh.vertexData
            val base = existing.base
            val baseNorm = existing.baseNorm
            val breastIdx = existing.breast
            val leftVerts = blossomBreastsCache.left.count
            for (j in breastIdx.indices) {
                val vi = breastIdx[j]
                val sideBit = if (vi < leftVerts) 1 else 2
                if ((updatedMask and sideBit) == 0) continue
                val o = vi * stride
                val j3 = j * 3
                base[j3] = b[o]
                base[j3 + 1] = b[o + 1]
                base[j3 + 2] = b[o + 2]
                baseNorm[j3] = b[o + 3]
                baseNorm[j3 + 1] = b[o + 4]
                baseNorm[j3 + 2] = b[o + 5]
            }
            existing.applied = false
        } else {
            breastTail = null
        }
        breastTailDirty = true
    }

    /**
     * The breasts' outer tail reaches up into the front of the armpit, over the body's own skin there. Raising an arm
     * moves that skin (it partly follows the arm) but not the breasts, so the tail was left standing out of the armpit
     * or slicing through the moved chest wall in jagged patches. Each tail/upper-lateral breast vertex takes a smooth
     * 4-nearest inverse-distance-weighted displacement from the skinned body vertices near it at rest, and the flat
     * zero-dome outer skirt tucks slightly inward along its rest normal when the chest wall moves so it stays cleanly
     * flush behind the body surface.
     */
    internal class BreastTailFollow(
        val breast: IntArray,
        val base: FloatArray,
        val baseNorm: FloatArray,
        val skirtTuck: FloatArray,
        val bodyIdx4: IntArray,
        val bodyW4: FloatArray,
        val bodyRest4: FloatArray,
        val weight: FloatArray
    ) {
        var applied = false
    }

    private fun buildBreastTailFollow(): BreastTailFollow? {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val b = blossomBreastsMesh.vertexData
        val cache = blossomArmSkinCache
        val rest = cache.bodyBasePosNorm
        // Side-split Y-bucketed primitive index over skinned upper-chest/clavicle/armpit candidates:
        // guarantees mathematically identical 4-NN results to brute-force scan with ~20x fewer distance checks.
        val yMin = 3.10f
        val yMax = 4.80f
        val numBuckets = 32
        val bucketH = (yMax - yMin) / numBuckets
        val invBucketH = 1f / bucketH
        val totalBuckets = numBuckets * 2 // [0..31] = left (x < 0), [32..63] = right (x >= 0)
        val counts = IntArray(totalBuckets)
        var totalCand = 0
        for (k in cache.bodyVertIndices.indices) {
            val rx = rest[k * 6]
            val ry = rest[k * 6 + 1]
            if (abs(rx) in 0.40f..1.72f && ry in yMin..yMax) {
                val yb = ((ry - yMin) * invBucketH).toInt().coerceIn(0, numBuckets - 1)
                val sb = if (rx >= 0f) numBuckets + yb else yb
                counts[sb]++
                totalCand++
            }
        }
        if (totalCand == 0) return null
        val offsets = IntArray(totalBuckets + 1)
        for (sb in 0 until totalBuckets) offsets[sb + 1] = offsets[sb] + counts[sb]
        val cursor = offsets.copyOf(totalBuckets)
        val candK = IntArray(totalCand)
        val candX = FloatArray(totalCand)
        val candY = FloatArray(totalCand)
        val candZ = FloatArray(totalCand)
        for (k in cache.bodyVertIndices.indices) {
            val r6 = k * 6
            val rx = rest[r6]
            val ry = rest[r6 + 1]
            if (abs(rx) in 0.40f..1.72f && ry in yMin..yMax) {
                val yb = ((ry - yMin) * invBucketH).toInt().coerceIn(0, numBuckets - 1)
                val sb = if (rx >= 0f) numBuckets + yb else yb
                val dst = cursor[sb]++
                candK[dst] = k
                candX[dst] = rx
                candY[dst] = ry
                candZ[dst] = rest[r6 + 2]
            }
        }

        val leftVerts = blossomBreastsCache.left.count
        val leftEdgeR = blossomBreastsCache.left.edgeR
        val rightEdgeR = blossomBreastsCache.right.edgeR
        val maxVerts = blossomBreastsMesh.vertexCount
        val bi = IntArray(maxVerts)
        val bw = FloatArray(maxVerts)
        val bTuck = FloatArray(maxVerts)
        val bIdx4 = IntArray(maxVerts * 4)
        val bW4 = FloatArray(maxVerts * 4)
        val bRest4 = FloatArray(maxVerts * 12)
        var outCount = 0
        val topK = IntArray(4)
        val topD = FloatArray(4)
        val tmpW = FloatArray(4)

        fun scanBucket(sb: Int, x: Float, y: Float, z: Float) {
            val start = offsets[sb]
            val end = offsets[sb + 1]
            var idx = start
            while (idx < end) {
                val dx = candX[idx] - x
                val dy = candY[idx] - y
                val dz = candZ[idx] - z
                val dd = dx * dx + dy * dy + dz * dz
                if (dd < topD[3]) {
                    var pos = 3
                    while (pos > 0 && dd < topD[pos - 1]) {
                        topD[pos] = topD[pos - 1]; topK[pos] = topK[pos - 1]
                        pos--
                    }
                    topD[pos] = dd; topK[pos] = candK[idx]
                }
                idx++
            }
        }

        for (i in 0 until maxVerts) {
            val o = i * stride
            val x = b[o]; val y = b[o + 1]; val z = b[o + 2]
            val ax = abs(x)
            val latRegion = smoothStep(0.76f, 1.02f, ax) * smoothStep(3.22f, 3.58f, y)
            val supRegion = smoothStep(0.46f, 0.78f, ax) * smoothStep(4.02f, 4.30f, y)
            val region = max(latRegion, supRegion)
            if (region <= 0.001f) continue
            topK[0] = -1; topK[1] = -1; topK[2] = -1; topK[3] = -1
            topD[0] = Float.MAX_VALUE; topD[1] = Float.MAX_VALUE; topD[2] = Float.MAX_VALUE; topD[3] = Float.MAX_VALUE

            val sideOff = if (x >= 0f) numBuckets else 0
            val b0 = ((y - yMin) * invBucketH).toInt().coerceIn(0, numBuckets - 1)
            scanBucket(sideOff + b0, x, y, z)
            var r = 1
            while (b0 - r >= 0 || b0 + r < numBuckets) {
                if (topK[3] >= 0) {
                    val minDy = (r - 1) * bucketH
                    if (minDy * minDy >= topD[3]) break
                }
                if (b0 - r >= 0) scanBucket(sideOff + b0 - r, x, y, z)
                if (b0 + r < numBuckets) scanBucket(sideOff + b0 + r, x, y, z)
                r++
            }
            if (topK[0] < 0) continue
            val w = region * (1f - smoothStep(0.14f, 0.30f, sqrt(topD[0])))
            if (w <= 0.001f) continue
            var wSum = 0f
            for (m in 0..3) {
                if (topK[m] >= 0) {
                    val wi = 1f / (topD[m] + 0.0016f)
                    tmpW[m] = wi
                    wSum += wi
                } else {
                    topK[m] = topK[0]
                    tmpW[m] = 0f
                }
            }
            val invWSum = 1f / wSum.coerceAtLeast(1e-6f)
            val edgeR = if (i < leftVerts) leftEdgeR[i] else rightEdgeR[i - leftVerts]
            val j = outCount++
            bi[j] = i
            bw[j] = w
            bTuck[j] = smoothStep(0.60f, 0.86f, edgeR)
            val j4 = j * 4
            val j12 = j * 12
            for (m in 0..3) {
                val km = topK[m]
                bIdx4[j4 + m] = cache.bodyVertIndices[km]
                bW4[j4 + m] = tmpW[m] * invWSum
                val km6 = km * 6
                val r3 = j12 + m * 3
                bRest4[r3] = rest[km6]
                bRest4[r3 + 1] = rest[km6 + 1]
                bRest4[r3 + 2] = rest[km6 + 2]
            }
        }
        if (outCount == 0) return null
        val base = FloatArray(outCount * 3)
        val baseNorm = FloatArray(outCount * 3)
        for (j in 0 until outCount) {
            val o = bi[j] * stride
            val j3 = j * 3
            base[j3] = b[o]
            base[j3 + 1] = b[o + 1]
            base[j3 + 2] = b[o + 2]
            baseNorm[j3] = b[o + 3]
            baseNorm[j3 + 1] = b[o + 4]
            baseNorm[j3 + 2] = b[o + 5]
        }
        return BreastTailFollow(
            breast = bi.copyOf(outCount),
            base = base,
            baseNorm = baseNorm,
            skirtTuck = bTuck.copyOf(outCount),
            bodyIdx4 = bIdx4.copyOf(outCount * 4),
            bodyW4 = bW4.copyOf(outCount * 4),
            bodyRest4 = bRest4.copyOf(outCount * 12),
            weight = bw.copyOf(outCount)
        )
    }

    private fun followBreastTailToArms() {
        breastTailDirty = false
        val tail = breastTail ?: buildBreastTailFollow()?.also { breastTail = it } ?: return
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val b = blossomBreastsMesh.vertexData
        val body = blossomBodyMesh.vertexData
        var moved = false
        for (j in tail.breast.indices) {
            val o = tail.breast[j] * stride
            val w = tail.weight[j]
            val j4 = j * 4
            val j12 = j * 12
            var dx = 0f; var dy = 0f; var dz = 0f
            for (m in 0..3) {
                val q = tail.bodyIdx4[j4 + m] * stride
                val wm = tail.bodyW4[j4 + m]
                val r = j12 + m * 3
                dx += (body[q] - tail.bodyRest4[r]) * wm
                dy += (body[q + 1] - tail.bodyRest4[r + 1]) * wm
                dz += (body[q + 2] - tail.bodyRest4[r + 2]) * wm
            }
            dx *= w; dy *= w; dz *= w
            val dispLen = sqrt(dx * dx + dy * dy + dz * dz)
            if (dispLen > 1e-6f) moved = true
            val tuck = tail.skirtTuck[j]
            if (tuck > 0.001f && dispLen > 0.001f) {
                val inset = -0.034f * tuck * smoothStep(0.002f, 0.032f, dispLen)
                dx += tail.baseNorm[j * 3] * inset
                dy += tail.baseNorm[j * 3 + 1] * inset
                dz += tail.baseNorm[j * 3 + 2] * inset
            }
            b[o] = tail.base[j * 3] + dx
            b[o + 1] = tail.base[j * 3 + 1] + dy
            b[o + 2] = tail.base[j * 3 + 2] + dz
        }
        if (moved || tail.applied) blossomBreastsMesh.commitVertices()
        tail.applied = moved
    }

    // -------------------------------------------------------------------------
    // SHARED EXACT CENTRAL BODY SURFACE HEIGHT (FLUSH ROOT ANCHORING!)
    // -------------------------------------------------------------------------
    private fun resolveAnteriorLut(s: VulvaDeformationState): BlossomSdfBodyBuilder.AnteriorSurfaceLut {
        if ((!s.betaV3MedialRootContinuity || (!s.betaShortPerineum && !s.betaSoftButtockTable)) &&
            !s.betaRealismInferiorGlutealReconcile &&
            !s.betaRealismPerinealProportion
        ) {
            return blossomAnteriorLut
        }
        val cached = syncedAnteriorLut
        if (cached != null &&
            syncedLutShortPerineum == s.betaShortPerineum &&
            syncedLutSoftButtock == s.betaSoftButtockTable &&
            syncedLutInfGluteReconcile == s.betaRealismInferiorGlutealReconcile &&
            syncedLutPerinealProportion == s.betaRealismPerinealProportion
        ) {
            return cached
        }
        val rebuilt = BlossomSdfBodyBuilder.buildAnteriorSurfaceLut(
            betaShortPerineum = s.betaShortPerineum,
            betaSoftButtockTable = s.betaSoftButtockTable,
            betaInferiorGlutealReconcile = s.betaRealismInferiorGlutealReconcile,
            betaPerinealProportion = s.betaRealismPerinealProportion
        )
        syncedAnteriorLut = rebuilt
        syncedLutShortPerineum = s.betaShortPerineum
        syncedLutSoftButtock = s.betaSoftButtockTable
        syncedLutInfGluteReconcile = s.betaRealismInferiorGlutealReconcile
        syncedLutPerinealProportion = s.betaRealismPerinealProportion
        return rebuilt
    }

    private fun evaluateCentralBaseCurveZ(
        x: Float,
        y: Float,
        includeLithotomy: Boolean,
        lut: BlossomSdfBodyBuilder.AnteriorSurfaceLut = blossomAnteriorLut
    ): Float {
        return if (includeLithotomy) {
            lut.sampleZ(x, y)
        } else {
            0.09f - 0.28f * x * x - 0.22f * max(0f, -y - 0.54f).let { it * it } -
                0.12f * max(0f, y - 0.72f).let { it * it }
        }
    }

    private fun sampleBodySurfaceZ(x: Float, y: Float, s: VulvaDeformationState, includeLithotomy: Boolean): Float {
        val baseZ = evaluateCentralBaseCurveZ(x, y, includeLithotomy, resolveAnteriorLut(s))
        val detail = evaluateVulvaDetail(x, y, s, scratchDetailSample)
        return baseZ + detail.dz
    }

    internal fun sampleBodySurfaceZForTest(x: Float, y: Float, s: VulvaDeformationState, includeLithotomy: Boolean = true): Float {
        return sampleBodySurfaceZ(x, y, s, includeLithotomy)
    }

    /**
     * Evaluates the exact deformed outer-labial index-pad contact X coordinate on [side] (`-1f` left, `+1f` right)
     * at [BlossomArmIkRig.LABIAL_CONTACT_Y], accounting for live outer/inner spread and v3 anatomical asymmetry.
     */
    internal fun computeOuterLabiaContactX(side: Float, s: VulvaDeformationState): Float {
        val outer = if (side < 0f) s.leftOuter else s.rightOuter
        val inner = if (side < 0f) s.leftInner else s.rightInner
        val spread = outer * 0.22f + inner * 0.048f
        val approxX = side * (CONTACT_REST_CREST_X + spread * CONTACT_ALMOND_CURVE)
        val v3OvalX = approxX / BlossomSdfBodyBuilder.PATCH_RX
        val v3OvalY = (BlossomArmIkRig.LABIAL_CONTACT_Y - BlossomSdfBodyBuilder.PATCH_CENTER_Y) / BlossomSdfBodyBuilder.PATCH_RY
        val v3OvalR = sqrt(v3OvalX * v3OvalX + v3OvalY * v3OvalY)
        val v3PatchMask = 1f - smoothStep(0.72f, 0.89f, v3OvalR)
        val asymS = if (s.betaV3AnatomicalAsymmetry) s.betaV3AsymmetryStrength.coerceIn(0f, 1f) * 3.0f * v3PatchMask else 0f
        val crestAsym = if (asymS > 1e-5f) {
            if (side < 0f) {
                asymS * (0.011f * CONTACT_ALMOND_CURVE + 0.006f * CONTACT_LEFT_SIN * CONTACT_CLEFT_SPAN)
            } else {
                asymS * (-0.008f * CONTACT_ALMOND_CURVE + 0.005f * CONTACT_RIGHT_SIN * CONTACT_CLEFT_SPAN)
            }
        } else 0f
        val crestX = side * (CONTACT_REST_CREST_X + spread * CONTACT_ALMOND_CURVE + crestAsym)
        return crestX + side * BlossomArmIkRig.LABIAL_CONTACT_LATERAL_BIAS
    }

    /**
     * Evaluates the exact 3D outer-labial contact target point for Blossom's index fingertip pad on [side]
     * against the live deformed vulva surface (including subtle fingertip indentation when active).
     */
    internal fun computeOuterLabiaContactTarget(
        side: Float,
        s: VulvaDeformationState,
        includeLithotomy: Boolean = true
    ): BlossomArmIkRig.Vec3 {
        val cx = computeOuterLabiaContactX(side, s)
        val cy = BlossomArmIkRig.LABIAL_CONTACT_Y
        val cz = sampleBodySurfaceZ(cx, cy, s, includeLithotomy)
        return BlossomArmIkRig.Vec3(cx, cy, cz)
    }

    /**
     * Evaluates the live 3D clitoral hood / dorsal glans contact point for Blossom's index & middle
     * fingertip pads during [BlossomArmPose.RUB_CLITORIS] circular self-touch.
     */
    internal fun computeClitoralRubTarget(
        s: VulvaDeformationState,
        includeLithotomy: Boolean = true
    ): BlossomArmIkRig.Vec3 {
        val rubAmp = s.clitoralRubRadiusScale.coerceIn(0f, 1f)
        val circDx = kotlin.math.cos(s.clitoralRubAngleRad) * 0.036f * rubAmp
        val circDy = kotlin.math.sin(s.clitoralRubAngleRad) * 0.044f * rubAmp
        val ry = 0.278f + circDy
        val surfZ = sampleBodySurfaceZ(circDx, ry, s, includeLithotomy)
        val glansApexZ = if (glansMesh.vertexCount > 0) glansMesh.vertexData[2] else surfZ
        val glansMix = exp(-((circDx / 0.045f).let { it * it } + ((ry - 0.258f) / 0.055f).let { it * it }))
        val contactZ = max(surfZ, glansApexZ) + RUB_CONTACT_LIFT + 0.003f * glansMix
        return BlossomArmIkRig.Vec3(circDx, ry, contactZ)
    }

    /** Computes exact 3D position and outward anal canal axis for Blossom's butt plug. */
    internal fun computeButtPlugAnchor(
        s: VulvaDeformationState,
        includeLithotomy: Boolean = true
    ): BlossomButtPlugBuilder.ButtPlugAnchor {
        val anusShiftY = (if (s.betaShortPerineum) 0.078f else 0f) +
            (if (s.betaRealismPerinealProportion) BlossomSdfBodyBuilder.V64_PERINEAL_EXTRA_SHIFT_Y else 0f)
        val anusY = -0.86f + anusShiftY
        val lut = resolveAnteriorLut(s)
        val baseZ = evaluateCentralBaseCurveZ(0f, anusY, includeLithotomy, lut)
        val dy = 0.045f
        val zUp = evaluateCentralBaseCurveZ(0f, anusY + dy, includeLithotomy, lut)
        val zDn = evaluateCentralBaseCurveZ(0f, anusY - dy, includeLithotomy, lut)
        val dzDy = (zUp - zDn) / (2f * dy)
        var ny = -dzDy
        var nz = 1f
        val len = sqrt(ny * ny + nz * nz).coerceAtLeast(1e-5f)
        ny /= len
        nz /= len
        val gluteShiftY = (s.leftGluteY + s.rightGluteY) * 0.06f
        // The posterior mount follows the surface tangent, then withdraws rigidly.
        var seatY = anusY + gluteShiftY
        var seatZ = baseZ + 0.012f
        if (includeLithotomy && (s.allFoursMode || OnBackTilt.active(s))) {
            val free = FreeLegPose.of(s)
            val pose: (Float, Float) -> FloatArray = if (free != null) {
                { y, z -> PelvisJoint.freePose(0f, y, z, 0f, y, z, free.blend) }
            } else if (s.allFoursMode && s.vulvaRealism.pelvisJoint) {
                { y, z -> PelvisJoint.allFoursTrunk(0f, y, z, 0f, y, z) }
            } else if (s.allFoursMode) {
                { y, z -> AllFoursPelvis.surface(0f, y, z) }
            } else {
                { y, z -> OnBackTilt.surface(s, 0f, y, z) }
            }
            val seat = pose(seatY, seatZ)
            val up = pose(seatY + dy, zUp)
            val down = pose(seatY - dy, zDn)
            seatY = seat[1]
            seatZ = seat[2]
            val ty = up[1] - down[1]
            val tz = up[2] - down[2]
            val length = sqrt(ty*ty + tz*tz).coerceAtLeast(1e-5f)
            ny = -tz / length
            nz = ty / length
        }
        val pull = s.buttPlugWithdraw.coerceIn(0f, 1f) * BlossomButtPlugBuilder.WITHDRAW_TRAVEL
        return BlossomButtPlugBuilder.ButtPlugAnchor(
            cx = 0f,
            cy = seatY + ny * pull,
            cz = seatZ + nz * pull,
            nx = 0f,
            ny = ny,
            nz = nz
        )
    }

    internal fun evaluateVulvaDetailForTest(x: Float, y: Float, s: VulvaDeformationState): FloatArray {
        val sample = evaluateVulvaDetail(x, y, s, VulvaSurfaceSample())
        return floatArrayOf(sample.dz, sample.mucosa, sample.wetness, sample.ao, sample.pigment)
    }

    /** The skin position the experimental local pull shows at (x, y). */
    internal fun labiaPullSourceForTest(x: Float, y: Float, s: VulvaDeformationState): FloatArray {
        val out = FloatArray(2)
        labiaPullSource(x, y, syncDetailFrameParams(s), out)
        return out
    }

    /** Where the experimental local pull carries the skin at (x0, y0). */
    internal fun labiaPullForwardForTest(x0: Float, y0: Float, s: VulvaDeformationState): FloatArray {
        val out = FloatArray(2)
        labiaPullForward(x0, y0, syncDetailFrameParams(s), out)
        return out
    }

    internal fun getVulvaPatchEdgeRForTest(): FloatArray = baselineVulvaPatchCache.edgeR.copyOf()

    // -------------------------------------------------------------------------
    // SHARED ANATOMICAL VULVA CORE (TEARDROP OUTER LABIA, CONCAVE VESTIBULE, ANUS)
    // Modularized into compact JIT-friendly helpers with hoisted per-frame params.
    // -------------------------------------------------------------------------
    private fun syncDetailFrameParams(s: VulvaDeformationState): VulvaDetailFrameParams {
        val p = detailFrameParams
        if (lastDetailParamsState === s) return p
        lastDetailParamsState = s
        val avgOuter = (s.leftOuter + s.rightOuter) * 0.5f
        val avgInner = (s.leftInner + s.rightInner) * 0.5f
        p.avgOuter = avgOuter
        p.avgInner = avgInner
        p.cavityOpen = (avgInner * 0.72f + avgOuter * 0.28f).coerceIn(0f, 1f)
        // Closed vaginal opening: the vagina is a potential space, so spreading the labia exposes the vestibule but the
        // opening stays a closed slit, widening only a little.
        p.introGape = if (s.vulvaRealism.closedOpening) p.cavityOpen * CLOSED_OPENING_GAPE else p.cavityOpen
        p.slitOpening = s.vulvaRealism.closedOpening || s.vulvaRealism.vaginalCanal
        p.holeOpen = if (p.slitOpening) smoothStep(0f, SLIT_FULL_GAPE, p.introGape) else 1f
        if (s.showSpeculum) {
            // The speculum stretches the opening around its blades: wide enough for their width, tall enough for
            // their parting where they pass through it.
            val sec = specSection
            BlossomSpeculumBuilder.sectionAt(s.speculumInsert, 0f, sec)
            p.specRx = (sec[0] + BlossomSpeculumBuilder.EDGE_CLEAR) * 1.15f / CANAL_CUT_R
            p.specRy = (max(sec[1], -sec[3]) + BlossomSpeculumBuilder.WALL_CLEAR) * 1.05f / CANAL_CUT_R
            p.holeOpen = 1f
        } else if (s.canalToy != BlossomCanalToyBuilder.NONE &&
            BlossomCanalToyBuilder.openingRadius(s.canalToy, s.canalToyInsert) > 0f
        ) {
            // A vibrator or tampon through the opening holds it round, just wider than itself.
            val r = BlossomCanalToyBuilder.openingRadius(s.canalToy, s.canalToyInsert) * 1.12f / CANAL_CUT_R
            p.specRx = r
            p.specRy = r
            p.holeOpen = 1f
        } else {
            p.specRx = 0f
            p.specRy = 0f
        }
        p.leftSpread = s.leftOuter * 0.22f + s.leftInner * 0.048f
        p.rightSpread = s.rightOuter * 0.22f + s.rightInner * 0.048f
        if (s.vulvaRealism.pressTogether) {
            // Experimental press: pressed (negative) spread pushes the outer labia's crests together harder,
            // so they meet over the vestibule instead of barely moving.
            if (p.leftSpread < 0f) p.leftSpread *= VULVA_PRESS_CREST_GAIN
            if (p.rightSpread < 0f) p.rightSpread *= VULVA_PRESS_CREST_GAIN
        }
        p.contBase = if (s.betaV3OrganicContinuity) s.betaV3ContinuityStrength.coerceIn(0f, 1f) * 3.0f else 0f
        p.asymBase = if (s.betaV3AnatomicalAsymmetry) s.betaV3AsymmetryStrength.coerceIn(0f, 1f) * 3.0f else 0f
        p.surfBase = if (s.betaV3RegionalSurfaceDetail) s.betaV3SurfaceStrength.coerceIn(0f, 1f) * 3.0f else 0f
        p.foldBase = if (s.betaV3IntricateLabiaFolds) s.betaV3LabiaFoldsStrength.coerceIn(0f, 1f) else 0f
        p.medRootBase = if (s.betaV3MedialRootContinuity) s.betaV3MedialRootStrength.coerceIn(0f, 1f) else 0f
        p.hoodMonsBase = if (s.betaV3HoodMonsBlend) s.betaV3HoodMonsStrength.coerceIn(0f, 1f) else 0f
        p.hoodMonsUpperBase = if (s.betaV3HoodMonsUpperBlend) s.betaV3HoodMonsUpperStrength.coerceIn(0f, 1f) else 0f

        val effIndent = effectiveTwoHandSpreadProgress(s)
        if (effIndent > SELF_SPREAD_INDENT_POSE_START) {
            val iw = smoothStep(SELF_SPREAD_INDENT_POSE_START, SELF_SPREAD_INDENT_POSE_FULL, effIndent)
            p.indentW = iw
            if (iw > 1e-5f) {
                p.leftPadX = computeOuterLabiaContactX(-1f, s)
                p.rightPadX = computeOuterLabiaContactX(+1f, s)
            }
        } else {
            p.indentW = 0f
        }
        p.rubW = clitoralRubContactWeight(s)
        if (p.rubW > 1e-5f) {
            val ca = kotlin.math.cos(s.clitoralRubAngleRad)
            val sa = kotlin.math.sin(s.clitoralRubAngleRad)
            val amp = s.clitoralRubRadiusScale.coerceIn(0f, 1f)
            p.rubX = ca * 0.036f * amp
            p.rubY = 0.278f + sa * 0.044f * amp
            val tx = -sa * 0.036f
            val ty = ca * 0.044f
            val tl = sqrt(tx * tx + ty * ty).coerceAtLeast(1e-6f)
            p.rubTx = tx / tl
            p.rubTy = ty / tl
            p.rubDragX = p.rubX * RUB_DRAG_GAIN
            p.rubDragY = (p.rubY - 0.278f) * RUB_DRAG_GAIN
        }
        p.pullLN = 0
        p.pullRN = 0
        val partBase = when {
            s.showSpeculum -> SPECULUM_PART
            // The vibrator and dildo, about as wide as the speculum's blades, part them a little less.
            BlossomCanalToyBuilder.isToy(s.canalToy) && p.specRx > 0f -> SPECULUM_PART * 0.85f
            else -> 0f
        }
        if (partBase > 0f) {
            // The blades hold the labia apart where they pass: a local parting around the opening, on top of whatever
            // the hands are doing. The spread itself (and so its elastic limits) is left alone; parted labia need less.
            // It stays at the opening whatever the fingers do, so the labia can be held open there and stretched
            // higher up (to reach the clitoris) at once.
            val inner = ((s.leftInner + s.rightInner) * 0.5f).coerceIn(0f, 1f)
            val part = partBase * (1f - smoothStep(0f, SPECULUM_PART_SPREAD, inner))
            if (part > 0f) {
                p.pullLN = addPull(p.pullL, p.pullLN, -part, 0f, SPECULUM_PART_ANCHOR_Y)
                p.pullRN = addPull(p.pullR, p.pullRN, part, 0f, SPECULUM_PART_ANCHOR_Y)
            }
        }
        if (s.vulvaRealism.pullUnderFinger) {
            p.pullLN = addPull(p.pullL, p.pullLN, s.leftPullX, s.leftPullY, s.leftPullAnchorY)
            p.pullLN = addPull(p.pullL, p.pullLN, s.leftPull2X, s.leftPull2Y, s.leftPull2AnchorY)
            p.pullRN = addPull(p.pullR, p.pullRN, s.rightPullX, s.rightPullY, s.rightPullAnchorY)
            p.pullRN = addPull(p.pullR, p.pullRN, s.rightPull2X, s.rightPull2Y, s.rightPull2AnchorY)
        }
        p.pullActive = p.pullLN > 0 || p.pullRN > 0
        val cVal = if (s.betaV2AdjustableVestibularConcavity) s.betaV2VestibularConcavity.coerceIn(0f, 1f) else 1f
        p.concavityC = cVal
        p.concavityReduce = 1f - cVal
        p.concavityActive = s.betaV2AdjustableVestibularConcavity && p.concavityReduce > 1e-6f
        p.concavityDepthScale = 0.22f + 0.78f * cVal
        p.useUpperFloorTaper = s.betaV2BalancedUpperVulvaDepth || s.betaV2BalancedUpperVulvaDepthWithCrest
        // Closed vaginal opening: the opening is a little larger overall (its shut slit a little longer).
        val introSize = if (s.vulvaRealism.closedOpening) CLOSED_OPENING_SIZE else 1f
        p.baseIntroRx = (0.024f + p.introGape * 0.068f) * introSize
        p.baseIntroRy = (0.118f + p.introGape * 0.056f) * introSize
        p.introGeoR = sqrt(p.baseIntroRx * p.baseIntroRy) * 1.03f
        p.introRoundBase = s.betaV3IntroitusRoundness.coerceIn(0f, 1f)
        p.apexY = hoodApexYFor(s)
        p.invYSpan = 1f / (p.apexY - (-0.448f))
        val maxBaseHalfW = 0.072f + s.hoodRetract * 0.016f + p.asymBase * 0.0048f + p.foldBase * 0.0133f
        val maxSideSpread = max(s.leftInner * 0.145f + s.leftOuter * 0.058f, s.rightInner * 0.145f + s.rightOuter * 0.058f)
        p.alignedArchMaxAbsX = min(0.38f, maxBaseHalfW + maxSideSpread + 0.050f)
        p.spreadExpand = avgOuter.coerceIn(0f, 1f) * 0.045f
        p.upperYHighLo = 0.47f + s.hoodRetract * 0.04f
        p.upperYHighHi = 0.63f + s.hoodRetract * 0.04f
        p.invYTriSpan = 1f / (0.24f + s.hoodRetract * 0.03f)
        return p
    }

    private fun evaluateVulvaDetail(
        xIn: Float,
        yIn: Float,
        s: VulvaDeformationState,
        out: VulvaSurfaceSample = scratchDetailSample,
        computeMaterial: Boolean = true
    ): VulvaSurfaceSample {
        val p = syncDetailFrameParams(s)
        return evaluateVulvaDetailDirect(xIn, yIn, s, p, out, computeMaterial)
    }

    private fun evaluateVulvaDetailDirect(
        xIn: Float,
        yIn: Float,
        s: VulvaDeformationState,
        p: VulvaDetailFrameParams,
        out: VulvaSurfaceSample = scratchDetailSample,
        computeMaterial: Boolean = true,
        work: VulvaDetailWork = detailWork,
        pullScratch: FloatArray = pullSourceScratch
    ): VulvaSurfaceSample {
        val w = work
        // Round 5: while rubbing, the hood and the tops of the labia travel with the fingers — the surface here shows
        // the rest skin from where it was dragged from (the pad dent itself stays at the true position)
        w.rubTrueX = xIn
        w.rubTrueY = yIn
        val dragG = if (p.rubW > 1e-5f) rubDragWeight(xIn, yIn, p) else 0f
        var x = xIn - p.rubDragX * dragG
        var y = yIn - p.rubDragY * dragG
        if (p.pullActive) {
            // Experimental local pull: show the skin from where the finger dragged it from.
            labiaPullSource(xIn, yIn, p, pullScratch)
            x += pullScratch[0] - xIn
            y += pullScratch[1] - yIn
        }

        val tArch = ((y + 0.54f) * (1f / 1.06f)).coerceIn(0f, 1f)
        val almondCurve = fastAlmondCurve(tArch)
        val cleftSpan = smoothBell(y, -0.52f, 0.46f, 0.14f)

        val v3OvalX = x * INV_PATCH_RX
        val v3OvalY = (y - BlossomSdfBodyBuilder.PATCH_CENTER_Y) * INV_PATCH_RY
        val v3OvalR2 = v3OvalX * v3OvalX + v3OvalY * v3OvalY
        val v3PatchMask = when {
            v3OvalR2 <= 0.5184f -> 1f
            v3OvalR2 >= 0.7921f -> 0f
            else -> 1f - smoothStep(0.72f, 0.89f, sqrt(v3OvalR2))
        }
        val contS = p.contBase * v3PatchMask
        val asymS = p.asymBase * v3PatchMask
        val surfS = p.surfBase * v3PatchMask
        val foldS = p.foldBase * v3PatchMask

        w.almondCurve = almondCurve
        w.cleftSpan = cleftSpan
        w.v3PatchMask = v3PatchMask
        w.contS = contS
        w.asymS = asymS
        w.surfS = surfS
        w.foldS = foldS
        w.medRootS = p.medRootBase * v3PatchMask
        w.hoodMonsS = p.hoodMonsBase * v3PatchMask
        w.hoodMonsUpperS = p.hoodMonsUpperBase * v3PatchMask

        val restCrestX = 0.098f + 0.132f * almondCurve
        val leftCrestAsym = if (asymS > 1e-5f) asymS * (0.011f * almondCurve + 0.006f * fastSin(y * 3.8f + 0.55f) * cleftSpan) else 0f
        val rightCrestAsym = if (asymS > 1e-5f) asymS * (-0.008f * almondCurve + 0.005f * fastSin(y * 4.3f - 1.15f) * cleftSpan) else 0f
        w.leftCrestX = -(restCrestX + p.leftSpread * almondCurve + leftCrestAsym)
        w.rightCrestX = restCrestX + p.rightSpread * almondCurve + rightCrestAsym

        val groinT = ((y + 0.66f) / 1.54f).coerceIn(0f, 1f)
        val groinBaseX = 0.34f + 0.22f * groinT * groinT + 0.04f * groinT
        val groinAsymL = if (asymS > 1e-5f) asymS * (0.012f * fastSin(y * 3.1f + 0.7f) + 0.007f) * cleftSpan else 0f
        val groinAsymR = if (asymS > 1e-5f) asymS * (0.011f * fastCos(y * 3.5f - 0.9f) - 0.005f) * cleftSpan else 0f
        w.leftGroinX = -(groinBaseX + p.leftSpread * 0.22f * cleftSpan + groinAsymL)
        w.rightGroinX = groinBaseX + p.rightSpread * 0.22f * cleftSpan + groinAsymR

        val borderWaveMask = if (foldS > 1e-5f) smoothBell(y, -0.44f, 0.32f, 0.12f) * foldS else 0f
        val leftBorderWave: Float
        val rightBorderWave: Float
        if (borderWaveMask > 1e-5f) {
            val wWarpL = 0.75f * fastSin(y * 9.5f + 0.6f)
            leftBorderWave = (0.0135f * fastSin(y * 16.4f + 0.85f + wWarpL) +
                0.0085f * fastCos(y * 31.2f - 1.40f - wWarpL * 0.6f) +
                0.0046f * fastSin(y * 54.0f + 2.15f)) * borderWaveMask
            val wWarpR = 0.72f * fastCos(y * 10.3f - 1.1f)
            rightBorderWave = (0.0125f * fastSin(y * 18.1f + 2.55f + wWarpR) +
                0.0090f * fastCos(y * 34.5f + 0.75f - wWarpR * 0.7f) +
                0.0048f * fastSin(y * 58.5f - 1.35f)) * borderWaveMask
        } else {
            leftBorderWave = 0f
            rightBorderWave = 0f
        }
        val vestLeftEdge = -(0.044f + s.leftInner * 0.155f + s.leftOuter * 0.058f + leftBorderWave).coerceAtLeast(0.028f)
        val vestRightEdge = (0.044f + s.rightInner * 0.155f + s.rightOuter * 0.058f + rightBorderWave).coerceAtLeast(0.028f)
        val vestCenter = (vestLeftEdge + vestRightEdge) * 0.5f
        val vestHalfW = ((vestRightEdge - vestLeftEdge) * 0.5f).coerceAtLeast(0.038f)
        val smoothV = s.vulvaRealism.smoothInnerLabia
        val organicVest = s.vulvaRealism.organicVestibule
        // Experimental: each vestibule wall wanders in and out along its length (its own phase per side) instead
        // of running as one machined straight channel.
        val wallHalfW = if (smoothV || organicVest) {
            var wScale = 1f
            if (smoothV) {
                val side = if (x < vestCenter) 0f else 2.1f
                wScale += EXP_VEST_WALL_WANDER * (fastSin(y * 12.7f + 0.4f + side) + 0.55f * fastSin(y * 27.9f + 1.9f - side * 1.3f))
            }
            if (organicVest) {
                val sidePhase = if (x < vestCenter) 0.55f else 2.85f
                val navTaper = -0.08f * smoothStep(0.02f, 0.28f, y) + 0.06f * smoothBell(y, -0.32f, -0.08f, 0.10f)
                val orgWander = 0.055f * (fastSin(y * 11.4f + sidePhase) + 0.48f * fastCos(y * 23.8f - sidePhase * 1.2f)) * (if (smoothV) 0.5f else 1f)
                wScale += navTaper + orgWander
            }
            vestHalfW * wScale.coerceAtLeast(0.70f)
        } else vestHalfW
        val normVestX = (x - vestCenter) / wallHalfW
        val normVestY = (y - (-0.04f)) / 0.41f
        val vestEllipse = normVestX * normVestX + normVestY * normVestY
        w.vestLeftEdge = vestLeftEdge
        w.vestRightEdge = vestRightEdge
        w.vestCenter = vestCenter
        w.vestHalfW = vestHalfW
        w.vestEllipse = vestEllipse
        // Experimental: the wall falls over a wider band, so the inner labia slope down into the vestibule.
        w.insideVestibule = if (smoothV) {
            (1f - smoothStep(EXP_VEST_WALL_START, EXP_VEST_WALL_END, vestEllipse)).coerceIn(0f, 1f)
        } else (1f - smoothStep(0.38f, 1.06f, vestEllipse)).coerceIn(0f, 1f)

        var dz = evalMajoraAndGroinDz(x, y, s, p, w)
        dz += evalVestibuleAndIntroitusDz(x, y, s, p, w)
        dz += if (y < -0.08f) {
            evalPerineumAndAnusDz(x, y, s, w)
        } else {
            w.anusShiftY = 0f
            w.rapheSpan = 0f
            w.anusMucosaHint = 0f
            w.anusCenterAo = 0f
            w.anusWetnessHint = 0f
            w.anusPigmentCore = 0f
            0f
        }
        dz += 0.0038f * fastSin(y * 5.8f + x * 2.4f) + 0.0020f * fastCos(x * 9.0f - y * 4.2f)
        out.dz = dz
        if (computeMaterial) {
            evalVulvaMaterial(x, y, s, p, w, out)
        }
        return out
    }

    private fun evalMajoraAndGroinDz(
        x: Float,
        y: Float,
        s: VulvaDeformationState,
        p: VulvaDetailFrameParams,
        w: VulvaDetailWork
    ): Float {
        val contS = w.contS
        val asymS = w.asymS
        val surfS = w.surfS
        val almondCurve = w.almondCurve
        val insideVestibule = w.insideVestibule

        var dz = 0f
        val monsDx = x / 0.42f
        val monsDy = (y - 0.56f) / 0.25f
        val monsR2 = monsDx * monsDx + monsDy * monsDy
        if (monsR2 < 16f) dz += 0.048f * fastExpNeg(monsR2)

        val groinWeight = smoothBell(y, -0.60f, 0.62f, 0.22f)
        val groinSigma = 0.075f + contS * 0.018f
        val invGroinSigma = 1f / groinSigma
        val lGroinD = (x - w.leftGroinX) * invGroinSigma
        val rGroinD = (x - w.rightGroinX) * invGroinSigma
        val leftGroinDip = fastExpNeg(lGroinD * lGroinD)
        val rightGroinDip = fastExpNeg(rGroinD * rGroinD)
        w.groinWeight = groinWeight
        w.leftGroinDip = leftGroinDip
        w.rightGroinDip = rightGroinDip
        val groinDepth = (0.032f - contS * 0.005f).coerceAtLeast(0.012f)
        dz -= (leftGroinDip + rightGroinDip) * groinDepth * groinWeight

        val fullnessCurve = (0.24f + 0.78f * almondCurve) * smoothBell(y, -0.54f, 0.52f, 0.14f)
        w.fullnessCurve = fullnessCurve
        val fullnessL: Float
        val fullnessR: Float
        if (asymS > 1e-5f) {
            val asymBlendW = (0.32f * asymS).coerceAtMost(0.95f)
            val yL = y - 0.028f * asymS
            val tL = ((yL - (-0.54f)) / 1.06f).coerceIn(0f, 1f)
            fullnessL = fullnessCurve * (1f - asymBlendW) +
                (0.24f + 0.78f * fastSin(tL * PI.toFloat()).coerceIn(0f, 1f)) * smoothBell(yL, -0.54f, 0.52f, 0.14f) * asymBlendW
            val yR = y + 0.022f * asymS
            val tR = ((yR - (-0.54f)) / 1.06f).coerceIn(0f, 1f)
            fullnessR = fullnessCurve * (1f - asymBlendW) +
                (0.24f + 0.78f * fastSin(tR * PI.toFloat()).coerceIn(0f, 1f)) * smoothBell(yR, -0.54f, 0.52f, 0.14f) * asymBlendW
        } else {
            fullnessL = fullnessCurve
            fullnessR = fullnessCurve
        }

        val baseW = 0.100f + 0.044f * almondCurve + contS * 0.014f
        val leftWidth = baseW + s.leftOuter * 0.022f + asymS * 0.009f
        val rightWidth = (baseW + s.rightOuter * 0.022f - asymS * 0.006f).coerceAtLeast(0.068f)
        val lDist = abs((x - w.leftCrestX) * (1f / leftWidth))
        val rDist = abs((x - w.rightCrestX) * (1f / rightWidth))
        val lDist2 = lDist * lDist
        val rDist2 = rDist * rDist
        w.lDist2 = lDist2
        w.rDist2 = rDist2

        val softVestBridge = if (s.vulvaRealism.organicVestibule) {
            (1f - quinticStep(0.14f, 1.65f, w.vestEllipse)).coerceIn(0f, 1f)
        } else if (contS > 1e-5f) {
            val wideVest = (1f - smoothStep(0.22f, 1.38f, w.vestEllipse)).coerceIn(0f, 1f)
            val bridgeMix = (contS * 0.34f).coerceIn(0f, 0.92f)
            insideVestibule * (1f - bridgeMix) + wideVest * bridgeMix
        } else insideVestibule
        val vestibuleSuppress = 1f - softVestBridge * (0.88f - (contS * 0.08f).coerceAtMost(0.24f))

        // Experimental: pulled outer labia bunch and roll outward instead of flattening, and the widening
        // vestibule no longer eats their crest (only their medial slope).
        val spreadV = s.vulvaRealism.spreadKeepsAnatomy
        val pressV = s.vulvaRealism.pressTogether
        val suppressL = if (spreadV) max(vestibuleSuppress, 1f - smoothStep(0f, 1.4f, lDist)) else vestibuleSuppress
        val suppressR = if (spreadV) max(vestibuleSuppress, 1f - smoothStep(0f, 1.4f, rDist)) else vestibuleSuppress
        // Pulled outer labia keep their volume (spread keeps anatomy); pressed ones (negative spread) bulge as they
        // squeeze together (press together).
        val keepL = 1f + (if (spreadV) 0.55f * s.leftOuter.coerceAtLeast(0f) else 0f) +
            (if (pressV) 1.30f * (-s.leftOuter).coerceAtLeast(0f) else 0f)
        val keepR = 1f + (if (spreadV) 0.55f * s.rightOuter.coerceAtLeast(0f) else 0f) +
            (if (pressV) 1.30f * (-s.rightOuter).coerceAtLeast(0f) else 0f)
        // Experimental (fuller outer labia): a plumper cushion whose top stays full toward the cleft and then rolls down
        // into the groove beside the inner labia, with faint broken creases across it instead of ripple bands.
        val fullerV = s.vulvaRealism.fullerOuterLabia
        val fleshy = s.vulvaRealism.fleshyLabialContours
        // Experimental (tissue texture): the skin texture is drawn per pixel; the mesh ripples read as stripes here.
        val rippleV = !s.vulvaRealism.tissueTexture
        // Puffy outer labia (on her back): taller, flat-topped pillows with a clear fold beside the thigh, keeping more
        // of their volume toward the two commissures. On all fours the pose already sets the lips flush with the
        // cheeks, and a fold there reads as a raised rim, so they keep their earlier shape.
        val puffyV = !s.allFoursMode
        val fullerEnds = 1f + FULLER_END_FULLNESS * (1f - almondCurve)
        if (fullnessL > 1e-6f && lDist < 4.3f) {
            if (fullerV) {
                val profileL = if (puffyV) puffyCushionProfile(lDist, medial = x > w.leftCrestX) * FULLER_OUTER_HEIGHT * fullerEnds
                    else fullerCushionProfile(lDist, medial = x > w.leftCrestX, fleshy = fleshy) * FULLER_OUTER_HEIGHT_ALL_FOURS
                dz += profileL * (0.108f - s.leftOuter * 0.012f) * keepL * (1f + asymS * 0.068f) * fullnessL * suppressL
            } else {
                val lProfD = if (fleshy && x > w.leftCrestX) lDist * 0.90f else lDist
                dz += fastCushionProfile(lProfD) * (0.108f - s.leftOuter * 0.012f) * keepL * (1f + asymS * 0.068f) * fullnessL * suppressL
            }
            if (rippleV && lDist2 < 11f) {
                val dxL = x - w.leftCrestX
                val asymPhaseL = asymS * 1.15f
                dz += if (fullerV) {
                    outerLabiaCreases(dxL, y, 0.8f + asymPhaseL) * fastExpNeg(lDist2 * 1.45f) * fullnessL * (1f - s.leftOuter * 0.52f)
                } else {
                    (0.0048f * fastSin(dxL * 62f + y * 5.4f + asymPhaseL) +
                        0.0022f * fastCos(dxL * 112f - y * 8.2f - asymPhaseL * 0.7f)) *
                        fastExpNeg(lDist2 * 1.45f) * fullnessL * (1f - s.leftOuter * 0.52f)
                }
            }
        }
        if (fullnessR > 1e-6f && rDist < 4.3f) {
            if (fullerV) {
                val profileR = if (puffyV) puffyCushionProfile(rDist, medial = x < w.rightCrestX) * FULLER_OUTER_HEIGHT * fullerEnds
                    else fullerCushionProfile(rDist, medial = x < w.rightCrestX, fleshy = fleshy) * FULLER_OUTER_HEIGHT_ALL_FOURS
                dz += profileR * (0.108f - s.rightOuter * 0.012f) * keepR * (1f - asymS * 0.052f).coerceAtLeast(0.76f) * fullnessR * suppressR
            } else {
                val rProfD = if (fleshy && x < w.rightCrestX) rDist * 0.90f else rDist
                dz += fastCushionProfile(rProfD) * (0.108f - s.rightOuter * 0.012f) * keepR * (1f - asymS * 0.052f).coerceAtLeast(0.76f) * fullnessR * suppressR
            }
            if (rippleV && rDist2 < 11f) {
                val dxR = x - w.rightCrestX
                val asymPhaseR = asymS * 2.42f
                dz += if (fullerV) {
                    outerLabiaCreases(-dxR, y, 3.7f + asymPhaseR) * fastExpNeg(rDist2 * 1.45f) * fullnessR * (1f - s.rightOuter * 0.52f)
                } else {
                    (0.0048f * fastSin(dxR * 62f - y * 5.4f + asymPhaseR) +
                        0.0022f * fastCos(dxR * 112f + y * 8.2f + asymPhaseR * 0.6f)) *
                        fastExpNeg(rDist2 * 1.45f) * fullnessR * (1f - s.rightOuter * 0.52f)
                }
            }
        }

        val commVestSuppress = 1f - softVestBridge * (0.75f - (contS * 0.12f).coerceAtMost(0.36f))
        val antDx = x / (0.16f + contS * 0.055f)
        val antDy = (y - (0.46f + contS * 0.014f)) / (0.12f + contS * 0.055f)
        val antR2 = antDx * antDx + antDy * antDy
        if (antR2 < 16f) dz += (0.022f + (if (fleshy) 0.0055f else 0f) + contS * 0.009f) * fastExpNeg(antR2) * commVestSuppress
        val postDx = x / (0.14f + contS * 0.045f)
        val postDy = (y + (0.50f + contS * 0.010f)) / (0.09f + contS * 0.040f)
        val postR2 = postDx * postDx + postDy * postDy
        if (postR2 < 16f) dz += (0.018f + (if (fleshy) 0.0045f else 0f) + contS * 0.007f) * fastExpNeg(postR2) * commVestSuppress

        if (surfS > 1e-5f) {
            var reg = 0f
            if (fullnessL > 1e-6f && lDist2 < 13f) {
                val dxL = x - w.leftCrestX
                reg += (0.0042f * fastSin(y * 14.5f + dxL * 28f + 0.6f) + 0.0026f * fastCos(y * 27.0f - dxL * 44f)) *
                    fastExpNeg(lDist2 * 1.20f) * fullnessL * (1f - s.leftOuter * 0.45f)
            }
            if (fullnessR > 1e-6f && rDist2 < 13f) {
                val dxR = x - w.rightCrestX
                reg += (0.0042f * fastSin(y * 15.8f - dxR * 26f + 2.1f) + 0.0026f * fastCos(y * 29.0f + dxR * 42f)) *
                    fastExpNeg(rDist2 * 1.20f) * fullnessR * (1f - s.rightOuter * 0.45f)
            }
            val mrDx = x / 0.28f
            val mrDy = (y - 0.44f) / 0.16f
            val mrR2 = mrDx * mrDx + mrDy * mrDy
            if (mrR2 < 16f) reg += 0.0065f * fastExpNeg(mrR2) * (1f - insideVestibule * 0.85f)
            dz += reg * surfS
        }

        if (p.indentW > 1e-5f) {
            val idy = (y - BlossomArmIkRig.LABIAL_CONTACT_Y) / SELF_SPREAD_INDENT_SIGMA_Y
            val idy2 = idy * idy
            if (idy2 < 12f) {
                val ldx = (x - p.leftPadX) / SELF_SPREAD_INDENT_SIGMA_X
                val rdx = (x - p.rightPadX) / SELF_SPREAD_INDENT_SIGMA_X
                val mask = (fastExpNeg(ldx * ldx + idy2) + fastExpNeg(rdx * rdx + idy2)) *
                    p.indentW * (1f - insideVestibule * 0.95f) * w.v3PatchMask
                w.fingerPadIndentMask = mask
                dz -= SELF_SPREAD_INDENT_DEPTH * mask
            } else {
                w.fingerPadIndentMask = 0f
            }
        } else {
            w.fingerPadIndentMask = 0f
        }
        if (p.rubW > 1e-5f) {
            val rd = rubContactDz(w.rubTrueX, w.rubTrueY, p) * w.v3PatchMask
            if (rd != 0f) {
                dz += rd
                if (rd < 0f) w.fingerPadIndentMask = max(w.fingerPadIndentMask, -rd / RUB_PRESS_DEPTH)
            }
        }
        return dz
    }

    /**
     * Contact weight of the RUB_CLITORIS fingertip pads on the hood: follows the same seating window the arm IK
     * uses (contact from 46% to 64% of the reach) and the live circle amplitude, which winds down on release.
     */
    private fun clitoralRubContactWeight(s: VulvaDeformationState): Float {
        fun sideReach(pose: BlossomArmPose, from: BlossomArmPose, progress: Float, transition: Float): Float =
            if (pose != BlossomArmPose.RUB_CLITORIS) 0f
            else if (from != BlossomArmPose.REST && from != pose) transition else progress
        val reach = max(
            sideReach(s.leftArmPose, s.leftArmFromPose, s.leftArmProgress, s.leftArmTransition),
            sideReach(s.rightArmPose, s.rightArmFromPose, s.rightArmProgress, s.rightArmTransition)
        )
        if (reach <= 0.46f) return 0f
        return smoothStep(0.46f, 0.64f, reach) * smoothStep(0f, 0.35f, s.clitoralRubRadiusScale)
    }

    /**
     * Skin displacement under the two rubbing fingertip pads (index and middle, side by side across the hood):
     * a soft dent under each pad, and the skin pushed ahead of the stroke bunching into a low ridge.
     */
    /** How much of the fingers' offset the skin at (x, y) follows: most on the hood, a little at the labia tops. */
    private fun labiaPullChanged(s: VulvaDeformationState): Boolean =
        s.leftPullX != lastLabiaPull[0] || s.leftPullY != lastLabiaPull[1] || s.leftPullAnchorY != lastLabiaPull[2] ||
            s.rightPullX != lastLabiaPull[3] || s.rightPullY != lastLabiaPull[4] || s.rightPullAnchorY != lastLabiaPull[5] ||
            s.leftPull2X != lastLabiaPull[6] || s.leftPull2Y != lastLabiaPull[7] || s.leftPull2AnchorY != lastLabiaPull[8] ||
            s.rightPull2X != lastLabiaPull[9] || s.rightPull2Y != lastLabiaPull[10] || s.rightPull2AnchorY != lastLabiaPull[11]

    /**
     * Experimental local pull: how much of a side's pull the skin at (x, y) follows. Strongest along the labium at
     * the finger's height, fading along its length, and zero at the attached top (clitoris) and bottom (fourchette),
     * at the midline of the vestibule floor and out on the thigh.
     */
    /**
     * The skin the experimental local pull carries to (x, y): solves source = (x, y) - pull * weight(source) for the
     * weight by bisection along the pull. (Using the weight at (x, y) itself instead stops being an inverse once the
     * pull is stronger than the weight's slope allows, about 0.03, and smears the vestibule.)
     */
    private fun labiaPullSource(x: Float, y: Float, p: VulvaDetailFrameParams, out: FloatArray) {
        out[0] = x; out[1] = y
        val left = x < 0f
        val pulls = if (left) p.pullL else p.pullR
        val n = if (left) p.pullLN else p.pullRN
        // The pulls are applied in turn, so their inverses are undone in the reverse order.
        for (k in n - 1 downTo 0) labiaPullSourceOne(out[0], out[1], pulls[3 * k], pulls[3 * k + 1], pulls[3 * k + 2], out)
    }

    /** One pull's inverse (see [labiaPullSource]); [x] keeps its side. */
    private fun labiaPullSourceOne(x: Float, y: Float, px: Float, py: Float, anchor: Float, out: FloatArray) {
        out[0] = x; out[1] = y
        if (px == 0f && py == 0f) return
        // Skin moves at most |pull| from where it starts, so points further than that outside the weight's support stay.
        if (abs(x) > LABIA_PULL_OUTER_X + abs(px) || y > LABIA_PULL_TOP_Y + abs(py) || y < LABIA_PULL_BOTTOM_Y - abs(py)) return
        var lo = 0f
        var hi = 1f
        repeat(LABIA_PULL_SOLVE_STEPS) {
            val mid = (lo + hi) * 0.5f
            val sx = x - px * mid
            // Each side's pull only carries that side's skin: a source across the midline gets no weight.
            val g = if (sx * x > 0f) labiaPullWeightAt(sx, y - py * mid, anchor) else 0f
            if (mid < g) lo = mid else hi = mid
        }
        val g = (lo + hi) * 0.5f
        out[0] = x - px * g
        out[1] = y - py * g
    }

    /** Where the local pulls carry the skin at ([x0], [y0]): each of that side's pulls in turn. */
    private fun labiaPullForward(x0: Float, y0: Float, p: VulvaDetailFrameParams, out: FloatArray) {
        var x = x0
        var y = y0
        val left = x0 < 0f
        val pulls = if (left) p.pullL else p.pullR
        val n = if (left) p.pullLN else p.pullRN
        for (k in 0 until n) {
            val g = if (x * x0 > 0f) labiaPullWeightAt(x, y, pulls[3 * k + 2]) else 0f
            x += pulls[3 * k] * g
            y += pulls[3 * k + 1] * g
        }
        out[0] = x; out[1] = y
    }

    /** Appends a pull (x, y, anchor) to a side's list unless it is nil; returns the new count. */
    private fun addPull(list: FloatArray, n: Int, px: Float, py: Float, anchor: Float): Int {
        if (abs(px) + abs(py) <= 1e-6f || n >= 3) return n
        list[3 * n] = px; list[3 * n + 1] = py; list[3 * n + 2] = anchor
        return n + 1
    }

    private fun labiaPullWeightAt(x: Float, y: Float, anchor: Float): Float {
        val ax = abs(x)
        if (ax > LABIA_PULL_OUTER_X || y > LABIA_PULL_TOP_Y || y < LABIA_PULL_BOTTOM_Y) return 0f
        val t = (y - anchor) / LABIA_PULL_SIGMA_Y
        val along = fastExpNeg(t * t)
        val attached = smoothStep(LABIA_PULL_TOP_Y, LABIA_PULL_TOP_Y - 0.12f, y) * smoothStep(LABIA_PULL_BOTTOM_Y, LABIA_PULL_BOTTOM_Y + 0.12f, y)
        // A long fade toward the thigh, so a strong outward pull stretches the outer labia rather than folding them.
        val lateral = smoothStep(0f, 0.045f, ax) * smoothStep(LABIA_PULL_OUTER_X, LABIA_PULL_OUTER_X - 0.28f, ax)
        return along * attached * lateral
    }

    private fun rubDragWeight(x: Float, y: Float, p: VulvaDetailFrameParams): Float {
        val gx = x / RUB_DRAG_SIGMA_X
        val gy = (y - RUB_DRAG_CENTRE_Y) / RUB_DRAG_SIGMA_Y
        val e = gx * gx + gy * gy
        return if (e > 12f) 0f else p.rubW * fastExpNeg(e)
    }

    private fun rubContactDz(x: Float, y: Float, p: VulvaDetailFrameParams): Float {
        val dy = y - p.rubY
        if (dy * dy > 0.0144f) return 0f
        val dx = x - p.rubX
        if (abs(dx) > 0.16f) return 0f
        val sy = dy / RUB_PRESS_SIGMA_Y
        val l = (dx - RUB_PAD_HALF_SPAN_X) / RUB_PRESS_SIGMA_X
        val r = (dx + RUB_PAD_HALF_SPAN_X) / RUB_PRESS_SIGMA_X
        val press = fastExpNeg(l * l + sy * sy) + fastExpNeg(r * r + sy * sy)
        val ax = dx - p.rubTx * RUB_BUNCH_LEAD
        val ay = dy - p.rubTy * RUB_BUNCH_LEAD
        // The ridge runs across the stroke: narrow along the motion, as wide as both pads across it.
        val along = (ax * p.rubTx + ay * p.rubTy) / RUB_BUNCH_SIGMA_ALONG
        val across = (-ax * p.rubTy + ay * p.rubTx) / RUB_BUNCH_SIGMA_ACROSS
        val bunch = fastExpNeg(along * along + across * across) * (1f - press.coerceAtMost(1f))
        return p.rubW * (RUB_BUNCH_HEIGHT * bunch - RUB_PRESS_DEPTH * press)
    }

    private fun evalVestibuleAndIntroitusDz(
        x: Float,
        y: Float,
        s: VulvaDeformationState,
        p: VulvaDetailFrameParams,
        w: VulvaDetailWork
    ): Float {
        val cavityOpen = p.cavityOpen
        val introGape = p.introGape
        val vestEllipse = w.vestEllipse
        val insideVestibule = w.insideVestibule
        val vestCenter = w.vestCenter
        val vestHalfW = w.vestHalfW
        val contS = w.contS
        val surfS = w.surfS
        val foldS = w.foldS

        val organicVest = s.vulvaRealism.organicVestibule
        val concaveBowl = if (organicVest) {
            val t = (vestEllipse * (1f / 1.28f)).coerceIn(0f, 1f)
            val u = 1f - t
            u * u * (1f + 0.45f * t)
        } else 1f - vestEllipse.coerceIn(0f, 1f)
        // Shallower vestibule: the basin's floor sits higher and its sides slope up over a wider band, instead of a
        // deep trench walled in by a steep step under each inner labium.
        val shallow = s.vulvaRealism.shallowVestibule
        val wallMask = if (shallow) {
            val wallT = if (organicVest) smoothStep(SHALLOW_WALL_START_ORGANIC, SHALLOW_WALL_END_ORGANIC, vestEllipse)
            else smoothStep(SHALLOW_WALL_START, SHALLOW_WALL_END, vestEllipse)
            (1f - wallT).coerceIn(0f, 1f)
        } else insideVestibule
        val shallowMul = if (shallow) SHALLOW_DEPTH else 1f
        val baseCleftRecess = ((0.098f + 0.032f * cavityOpen) * wallMask + 0.032f * concaveBowl) * shallowMul
        val basinRecess: Float
        val softVestContour: Float
        if (p.concavityActive) {
            val reduce = p.concavityReduce
            val softVestWall = (1f - smoothStep(0.16f, 1.36f, vestEllipse)).coerceIn(0f, 1f)
            val rimWall = if (shallow) wallMask else insideVestibule * (1f - 0.68f * reduce) + softVestWall * (0.68f * reduce)
            basinRecess = ((0.098f + 0.032f * cavityOpen) * rimWall + 0.032f * concaveBowl * p.concavityC) * p.concavityDepthScale * shallowMul
            softVestContour = if (insideVestibule > 1e-6f) {
                if (organicVest) {
                    val puDx = (x - vestCenter * 0.35f) / 0.078f
                    val puDy = (y - 0.052f) / 0.095f
                    val lpD = (abs(x - vestCenter) - vestHalfW * 0.56f) / (vestHalfW * 0.36f).coerceAtLeast(0.025f)
                    val lpWave = 0.5f + 0.5f * fastSin(y * 16.5f + 1.8f + (x - vestCenter) * 14f)
                    (0.0042f * fastExpNeg(puDx * puDx + puDy * puDy) +
                        0.0010f * lpWave * fastExpNeg(lpD * lpD) * smoothBell(y, -0.34f, 0.22f, 0.09f)) * reduce * insideVestibule
                } else {
                    val puDx = (x - vestCenter * 0.35f) / 0.062f
                    val puDy = (y - 0.04f) / 0.135f
                    val lpD = (abs(x - vestCenter) - vestHalfW * 0.56f) / (vestHalfW * 0.36f).coerceAtLeast(0.025f)
                    (0.010f * fastExpNeg(puDx * puDx + puDy * puDy) +
                        0.007f * fastExpNeg(lpD * lpD) * smoothBell(y, -0.34f, 0.22f, 0.09f)) * reduce * insideVestibule
                }
            } else 0f
        } else {
            basinRecess = baseCleftRecess
            softVestContour = 0f
        }
        val upperTaperMul = if (p.useUpperFloorTaper) 1f - 0.56f * smoothStep(0.08f, 0.34f, y) else 1f
        val cleftRecess = basinRecess * upperTaperMul
        val savedBasinDepthForIntroitus = ((baseCleftRecess * upperTaperMul) - cleftRecess).coerceAtLeast(0f)
        var dz = -cleftRecess
        if (shallow) {
            // Ease the edge where the floor meets the inner labia's slope, so it rounds over instead of breaking into a
            // bright ridge running down each side.
            val edgeR = if (organicVest) SHALLOW_EDGE_R_ORGANIC else SHALLOW_EDGE_R
            val edgeW = if (organicVest) SHALLOW_EDGE_W_ORGANIC else SHALLOW_EDGE_W
            val easeAmp = if (organicVest) SHALLOW_EDGE_EASE_ORGANIC else SHALLOW_EDGE_EASE
            val eD = (sqrt(vestEllipse) - edgeR) * (1f / edgeW)
            if (eD * eD < 16f) dz -= easeAmp * fastExpNeg(eD * eD) * smoothBell(y, -0.42f, 0.22f, 0.10f)
        }

        val sulcusLeftCenter: Float
        val sulcusRightCenter: Float
        val sulcusSigma: Float
        val sulcusDepthGain: Float
        if (s.betaV2AlignedSulcus) {
            val vestYScale = 0.30f + 0.70f * w.almondCurve
            sulcusLeftCenter = (w.vestLeftEdge * vestYScale) * 0.36f + w.leftCrestX * 0.64f
            sulcusRightCenter = (w.vestRightEdge * vestYScale) * 0.36f + w.rightCrestX * 0.64f
            sulcusSigma = 0.042f + contS * 0.013f
            sulcusDepthGain = 0.017f * (1f - (contS * 0.24f).coerceAtMost(0.75f))
            w.sulcusAoGain = 0.14f * (1f - (contS * 0.18f).coerceAtMost(0.65f))
        } else {
            sulcusLeftCenter = w.vestLeftEdge - 0.034f
            sulcusRightCenter = w.vestRightEdge + 0.034f
            sulcusSigma = 0.028f + contS * 0.010f
            sulcusDepthGain = 0.024f * (1f - (contS * 0.22f).coerceAtMost(0.72f))
            w.sulcusAoGain = 0.21f * (1f - (contS * 0.16f).coerceAtMost(0.62f))
        }
        // Experimental: the groove between inner and outer labia deepens as they are spread, so the inner labia
        // stay a distinct fold instead of merging into one pink slope.
        val spreadAnatomy = s.vulvaRealism.spreadKeepsAnatomy
        val sulcusOpen = if (spreadAnatomy) (s.leftOuter + s.rightOuter + s.leftInner + s.rightInner) * 0.25f else 0f
        val sulcusDepth = if (spreadAnatomy) sulcusDepthGain * (1f + 1.6f * sulcusOpen) else sulcusDepthGain
        if (spreadAnatomy) w.sulcusAoGain *= 1f + 0.8f * sulcusOpen
        w.sulcusLeftCenter = sulcusLeftCenter
        w.sulcusRightCenter = sulcusRightCenter
        w.sulcusSigma = sulcusSigma
        if (w.cleftSpan > 1e-6f) {
            val sulcusEndTaper = if (contS > 1e-5f) {
                val midTaper = 0.42f + 0.58f * smoothBell(y, -0.38f, 0.30f, 0.14f)
                1f - (contS * 0.34f).coerceAtMost(0.95f) * (1f - midTaper)
            } else 1f
            val invS = 1f / sulcusSigma
            val ld = (x - sulcusLeftCenter) * invS
            val rd = (x - sulcusRightCenter) * invS
            val sl = fastExpNeg(ld * ld) * w.cleftSpan * sulcusEndTaper
            val sr = fastExpNeg(rd * rd) * w.cleftSpan * sulcusEndTaper
            w.sulcusL = sl
            w.sulcusR = sr
            dz -= (sl + sr) * sulcusDepth
        } else {
            w.sulcusL = 0f
            w.sulcusR = 0f
        }

        if (insideVestibule > 1e-6f) {
            val frenSpan = smoothBell(y, 0.10f, 0.23f, 0.04f)
            if (frenSpan > 1e-6f) {
                val frenXTarget = 0.014f + (0.24f - y).coerceAtLeast(0f) * 0.34f
                val frenAsymX = if (w.asymS > 1e-5f) (if (x < 0f) 0.0025f else -0.0020f) * w.asymS else 0f
                val fd = (abs(x) - (frenXTarget + frenAsymX)) / 0.014f
                dz += fastExpNeg(fd * fd) * frenSpan * insideVestibule * (0.017f + surfS * 0.0035f)
            }
            if (s.vulvaRealism.openingDetail) {
                // Experimental: the fossa navicularis, a shallow hollow just below the opening, closed off below by
                // the soft transverse fold of the fourchette.
                val fossaDx = x / 0.050f
                val fossaDy = (y - FOSSA_Y) / 0.026f
                dz -= FOSSA_DEPTH * fastExpNeg(fossaDx * fossaDx + fossaDy * fossaDy) * insideVestibule
                val fourDx = x / 0.060f
                val fourDy = (y - FOURCHETTE_Y) / 0.020f
                dz += 0.006f * fastExpNeg(fourDx * fourDx + fourDy * fourDy) * insideVestibule
            } else {
                val fossaDx = x / 0.065f
                val fossaDy = (y - (-0.40f)) / 0.044f
                dz -= 0.015f * fastExpNeg(fossaDx * fossaDx + fossaDy * fossaDy) * insideVestibule
            }
        }

        val uDx = (x - vestCenter * 0.35f) / 0.026f
        val uDy = (y - 0.055f) / 0.030f
        val uR2 = uDx * uDx + uDy * uDy
        w.uR2 = uR2
        w.uSlitR2 = uR2
        if (insideVestibule > 1e-6f && uR2 < 10f) {
            if (s.vulvaRealism.lifelikeTissue) {
                // Experimental: a small papilla with a vertical slit-like meatus instead of a round pit.
                dz += 0.014f * fastExpNeg(uR2 * 1.8f) * insideVestibule
                val sR2 = uDx * uDx * 7.0f + uDy * uDy * 0.55f
                w.uSlitR2 = sR2
                if (sR2 < 1.0f) dz -= 0.020f * fastExpNeg(sR2 * 9.0f) * insideVestibule
            } else {
                dz += 0.018f * fastExpNeg(uR2 * 1.6f) * insideVestibule
                if (uR2 < 1.0f) dz -= 0.030f * fastExpNeg(uR2 * 16.0f) * insideVestibule
            }
        }

        val roundS = if (p.introRoundBase > 1e-5f) p.introRoundBase * (1f - smoothStep(0.14f, 0.22f, y)) else 0f
        val introRx: Float
        val introRy: Float
        if (roundS > 1e-5f) {
            val geoR = p.introGeoR
            val targetRx = min(geoR, (vestHalfW * 0.78f).coerceAtLeast(p.baseIntroRx))
            val targetRy = max(targetRx * 1.05f, min(p.baseIntroRy, max(geoR * 1.06f, 0.062f)))
            introRx = max(p.baseIntroRx + (targetRx - p.baseIntroRx) * roundS, p.specRx)
            introRy = max(p.baseIntroRy + (targetRy - p.baseIntroRy) * roundS, p.specRy)
        } else {
            introRx = max(p.baseIntroRx, p.specRx)
            introRy = max(p.baseIntroRy, p.specRy)
        }
        val iDx = (x - vestCenter * 0.45f) / introRx
        val iDy = (y - (-0.21f)) / introRy
        val iR2 = iDx * iDx + iDy * iDy
        w.iR2 = iR2
        // Closed or canal: the well, its folds, its shadow and the canal's cut follow the hole, which is a thin slit
        // at rest (the sides meeting) and opens out to the whole opening only as it gapes.
        // Fully parted, the hole is the whole opening, exactly as without the slit.
        val slit = p.slitOpening && p.holeOpen < 1f
        val holeOpen = p.holeOpen
        val holeRx = if (slit) introRx * (SLIT_REST_WIDTH + (1f - SLIT_REST_WIDTH) * holeOpen) else introRx
        val holeRy = if (slit) introRy * (SLIT_REST_LENGTH + (1f - SLIT_REST_LENGTH) * holeOpen) else introRy
        w.introRx = holeRx
        w.introRy = holeRy
        val hDx = if (slit) (x - vestCenter * 0.45f) / holeRx else iDx
        val hDy = if (slit) (y - (-0.21f)) / holeRy else iDy
        val iHoleR2 = if (slit) hDx * hDx + hDy * hDy else iR2
        w.iHoleR2 = iHoleR2
        var introEnvelope = 0f
        if (iR2 < 16f || iHoleR2 < 16f) {
            val iAngle = fastAtan2(iDy, iDx)
            // Experimental: the opening's outline follows the same uneven tags as its rim, not an even star.
            val coronaWave = if (s.vulvaRealism.openingDetail) {
                1f - 0.10f * (introitusTags(iAngle) - 0.30f)
            } else 1f + 0.12f * fastSin(iAngle * 5f + 0.5f) + 0.06f * fastCos(iAngle * 9f - 0.4f)
            introEnvelope = fastExpNeg((iHoleR2 / (coronaWave * coronaWave)) * 1.75f)
            val wellDepth = (0.135f + 0.24f * introGape) + savedBasinDepthForIntroitus
            // Shut, the slit is only a shallow crease, nearly flush with the floor; it sinks as it parts.
            dz -= (if (slit) SLIT_REST_DEPTH + (wellDepth - SLIT_REST_DEPTH) * holeOpen else wellDepth) * introEnvelope
            if (insideVestibule > 1e-6f) {
                val iR = sqrt(iR2)
                val tissueV = s.vulvaRealism.lifelikeTissue
                val detailV = s.vulvaRealism.openingDetail
                // Lifelike tissue: a fuller, softer rim. Opening detail: that rim (hymenal remnant) broken into uneven
                // tags (carunculae) of different sizes at irregular places, and not quite the same distance out.
                val rimR = if (detailV) 1.04f + 0.06f * fastSin(iAngle * 2f + 0.9f) + 0.035f * fastSin(iAngle * 5f - 1.7f) else 1.04f
                val cRimD = (iR - rimR) * (1f / (if (tissueV || detailV) 0.16f else 0.19f))
                if (cRimD * cRimD < 16f) {
                    val rimRelief = if (detailV) {
                        0.020f + INTRO_TAG_HEIGHT * (introitusTags(iAngle) - 0.30f)
                    } else (if (tissueV) 0.025f else 0.018f) + 0.010f * fastSin(iAngle * 6f + 0.3f)
                    dz += fastExpNeg(cRimD * cRimD) * rimRelief * insideVestibule * (if (detailV) 0.55f + 0.45f * introGape else 0.40f + 0.60f * introGape) *
                        (if (slit) 0.35f + 0.65f * holeOpen else 1f)
                }
            }
            if (iHoleR2 < 0.88f) {
                // Experimental: soft transverse folds (rugae) just inside, wavy and uneven, instead of straight stripes.
                val inner = if (s.vulvaRealism.openingDetail) {
                    0.007f * fastSin(hDy * 7.5f + 1.2f * fastSin(hDx * 3.1f + hDy * 1.7f) + 0.4f * fastSin(hDy * 17f))
                } else 0.008f * fastSin(y * 62f + x * 12f)
                dz += inner * (1f - iHoleR2) * (0.35f + 0.65f * introGape)
            }
        }

        var vestExtra = softVestContour
        if (vestEllipse < 4.5f && (surfS > 1e-5f || foldS > 1e-5f)) {
            val sqrtVE = sqrt(vestEllipse)
            if (surfS > 1e-5f) {
                val hD = (sqrtVE - 0.78f) / 0.20f
                val hartsRing = fastExpNeg(hD * hD) * smoothBell(y, -0.40f, 0.18f, 0.10f) * (if (organicVest) {
                    0.0019f * (0.45f + 0.55f * fastSin(y * 19.3f + x * 24f + 0.8f))
                } else 0.0045f)
                val micro = if (insideVestibule > 1e-6f) {
                    (0.0022f * fastSin(y * 38f + x * 18f) + 0.0014f * fastCos(x * 46f - y * 24f)) *
                        insideVestibule * (1f - introEnvelope) * (0.45f + 0.55f * cavityOpen)
                } else 0f
                vestExtra += (hartsRing + micro) * surfS
            }
            if (foldS > 1e-5f) {
                val rD = (sqrtVE - 0.86f) / 0.24f
                val rimBand = fastExpNeg(rD * rD) * smoothBell(y, -0.42f, 0.28f, 0.10f) * (1f - introEnvelope)
                if (rimBand > 1e-6f) {
                    val asymX = x * 1.13f + (if (x < 0f) 0.45f else -0.62f)
                    vestExtra += (0.0052f * fastSin(y * 34f + asymX * 26f + 1.1f * fastSin(y * 13f)) +
                        0.0031f * fastCos(y * 61f - asymX * 38f + 0.7f)) * rimBand * foldS
                }
            }
        }
        if (organicVest && insideVestibule > 1e-6f) {
            vestExtra += 0.0016f * (fastSin(y * 17.5f + x * 28f + 0.9f) * 0.6f + fastCos(y * 31f - x * 39f + 2.1f) * 0.4f) *
                insideVestibule * smoothStep(0.65f, 1.5f, w.uR2)
        }
        dz += vestExtra * (1f - introEnvelope)
        if (s.vulvaRealism.ruffledEdges && y > FRENULUM_END_Y - 0.03f && y < FRENULUM_START_Y + 0.03f) dz += frenulumFoldsDz(x, y)
        return dz
    }

    /** Experimental: uneven tags around the vaginal opening, 0..1 by angle (radians from fastAtan2). */
    private fun introitusTags(angle: Float): Float {
        var t = 0f
        for (k in INTRO_TAG_ANGLE.indices) {
            var d = angle - INTRO_TAG_ANGLE[k]
            if (d > PI_F) d -= TWO_PI_F else if (d < -PI_F) d += TWO_PI_F
            val q = d / INTRO_TAG_WIDTH[k]
            t += INTRO_TAG_SIZE[k] * fastExpNeg(q * q)
        }
        return t
    }

    /**
     * Experimental: the frenula, one small fold on each side running from the underside of the glans down and out into
     * the upper inner labium, where each inner labium branches (over the clitoris it becomes the hood, under it these).
     */
    private fun frenulumFoldsDz(x: Float, y: Float): Float {
        val ax = abs(x)
        val dx = FRENULUM_END_X - FRENULUM_START_X
        val dy = FRENULUM_END_Y - FRENULUM_START_Y
        val len2 = dx * dx + dy * dy
        val t = (((ax - FRENULUM_START_X) * dx + (y - FRENULUM_START_Y) * dy) / len2).coerceIn(0f, 1f)
        val ex = ax - (FRENULUM_START_X + dx * t)
        val ey = y - (FRENULUM_START_Y + dy * t)
        val d2 = (ex * ex + ey * ey) * (1f / (FRENULUM_WIDTH * FRENULUM_WIDTH))
        if (d2 >= 9f) return 0f
        // Fullest a little above the middle, tapering into the glans and into the labium; the two sides differ.
        val along = fastSin(PI.toFloat() * t).coerceAtLeast(0f).let { it * (0.75f + 0.25f * (1f - t)) }
        val side = if (x < 0f) 1.0f else 0.86f
        return RUFFLE_GAIN * FRENULUM_HEIGHT * side * along * fastExpNeg(d2)
    }

    /**
     * Experimental (fuller outer labia): cross-section of an outer labium, 1 at its crest, by distance in widths. The
     * lateral side keeps the shipped cushion; the medial side stays full longer and then rolls down into the groove.
     */
    /**
     * Puffy outer labia: a flat-topped pillow. The top stays full toward the cleft, then rolls down into the slit;
     * on the thigh's side it falls more steeply into the fold beside the thigh instead of trailing off across the groin.
     * [d] is the distance from the crest in units of the labium's width.
     */
    private fun fullerCushionProfile(d: Float, medial: Boolean, fleshy: Boolean = false): Float =
        if (medial) {
            if (fleshy) 0.55f * fastExpNeg(d * d * d) + 0.45f * fastCushionProfile(d) else fastExpNeg(d * d * d)
        } else fastCushionProfile(d)

    private fun puffyCushionProfile(d: Float, medial: Boolean): Float {
        val t = d * (if (medial) PUFFY_INV_MEDIAL_WIDTH else PUFFY_INV_LATERAL_WIDTH)
        if (t <= 0f) return 1f
        if (t >= CUSHION_LUT_MAX_D) return 0f
        val lut = if (medial) PUFFY_MEDIAL_LUT else PUFFY_LATERAL_LUT
        val f = t * CUSHION_LUT_SCALE
        val idx = f.toInt()
        val a = lut[idx]
        return a + (lut[idx + 1] - a) * (f - idx)
    }

    /**
     * Experimental (fuller outer labia): faint skin creases running across the labium, in broken patches rather than
     * even bands. [dx] is the distance from the crest toward the thigh's side of the left labium (mirrored on the right).
     */
    private fun outerLabiaCreases(dx: Float, y: Float, phase: Float): Float =
        FULLER_CREASE_DEPTH * fastSin(y * 96f + dx * 14f + phase) *
            (0.55f + 0.45f * fastSin(y * 17f - dx * 9f + phase * 2.3f)) *
            (0.75f + 0.25f * fastSin(y * 41f + dx * 23f - phase))

    private fun evalPerineumAndAnusDz(
        x: Float,
        y: Float,
        s: VulvaDeformationState,
        w: VulvaDetailWork
    ): Float {
        // Fast exact path for upper perineum band [-0.44, -0.08) without butt plug:
        // anusShiftY == 0, rapheGrooveSpan == 0, rapheGate == 0, and aDy >= 5.25 (aR2 >= 27.5 >= 16).
        if (!s.showButtPlug && y >= -0.44f) {
            w.anusShiftY = 0f
            w.rapheSpan = 0f
            w.anusMucosaHint = 0f
            w.anusCenterAo = 0f
            w.anusWetnessHint = 0f
            w.anusPigmentCore = 0f
            val pDx = x * 5.0f
            val pDy = (y + 0.64f) * (1f / 0.15f)
            return 0.022f * fastExpNeg(pDx * pDx + pDy * pDy)
        }
        val anusShiftY = (if (s.betaShortPerineum) 0.078f * smoothStep(-0.51f, -0.60f, y) else 0f) +
            (if (s.betaRealismPerinealProportion) BlossomSdfBodyBuilder.V64_PERINEAL_EXTRA_SHIFT_Y * smoothStep(-0.48f, -0.56f, y) else 0f)
        w.anusShiftY = anusShiftY
        val pDx = x * 5.0f
        val pDy = (y - (-0.64f + anusShiftY * 0.5f)) / (0.15f - anusShiftY * 0.28f).coerceAtLeast(0.085f)
        var dz = 0.022f * fastExpNeg(pDx * pDx + pDy * pDy)

        val rapheGrooveSpan = smoothBell(y, -0.78f + anusShiftY, -0.50f, 0.06f)
        val rapheGroove = if (rapheGrooveSpan > 1e-6f) {
            val rx = x / 0.024f
            0.009f * fastExpNeg(rx * rx) * rapheGrooveSpan
        } else 0f
        val rapheGate = if (s.betaPerinealRaphe) smoothStep(-0.51f, -0.56f, y) else 0f
        val rapheSpan = if (rapheGate > 0.001f) smoothBell(y, -0.77f + anusShiftY, -0.525f, 0.042f) * rapheGate else 0f
        w.rapheSpan = rapheSpan
        if (rapheSpan > 0.001f) {
            val r2 = (x / 0.015f).let { it * it }
            val f2 = ((abs(x) - 0.024f) / 0.012f).let { it * it }
            val ridge = 0.0076f * fastExpNeg(r2) * rapheSpan
            val flank = 0.0021f * fastExpNeg(f2) * rapheSpan
            dz += (rapheGroove * rapheGate) + ridge - flank - rapheGroove
        } else {
            dz -= rapheGroove
        }

        val aCenterY = -0.86f + anusShiftY
        if (s.showButtPlug) {
            // Radially stretched anal orifice around the inserted butt plug neck + raised taut sphincter cuff;
            // drawing the plug out dilates the whole ring outward by the extra bulb radius now passing through it,
            // measured along the tilted perineal skin (y projects foreshortened), so the ring hugs the round bulb
            // instead of growing up the perineal slope
            val plugPull = s.buttPlugWithdraw.coerceIn(0f, 1f)
            val ringExtra = BlossomButtPlugBuilder.radiusAtSphincter(plugPull) - BlossomButtPlugBuilder.radiusAtSphincter(0f)
            val ringStretch = BlossomButtPlugDrag.stretchFraction(plugPull)
            val skinDy = (y - aCenterY) * ANUS_SKIN_Y_FORESHORTEN_INV
            val skinD = sqrt(x * x + skinDy * skinDy)
            val ringShrink = if (ringExtra < 1e-6f) 1f else if (skinD > 1e-6f) (skinD - ringExtra).coerceAtLeast(0f) / skinD else 0f
            val aDx = x * ringShrink / 0.118f
            val aDy = (y - aCenterY) * ringShrink / 0.130f
            val aR2 = aDx * aDx + aDy * aDy
            if (aR2 < 16f) {
                val aR = sqrt(aR2)
                val aAngle = fastAtan2(aDy, aDx)
                val cos11 = fastCos(aAngle * 11f + 0.4f)
                val radialFoldMask = fastExpNeg(((aR - 0.98f) / 0.52f).let { it * it }) * smoothStep(0.50f, 0.78f, aR)
                val radialFolds = (0.0045f * cos11 + 0.0028f * fastSin(aAngle * 7f - 0.8f)) * radialFoldMask *
                    (1f - 0.8f * ringStretch)
                val sphincterCuff = (0.030f + 0.012f * plugPull) * fastExpNeg(((aR - 0.80f) / 0.25f).let { it * it })
                val spreadCushion = 0.010f * fastExpNeg(((aR - 1.15f) / 0.62f).let { it * it })
                dz += sphincterCuff + spreadCushion + radialFolds - 0.145f * fastExpNeg(aR * aR * 3.15f)
                val cuffMask = fastExpNeg(((aR - 0.72f) / 0.30f).let { it * it })
                w.anusMucosaHint = (fastExpNeg(aR2 * 2.4f) * 0.44f + cuffMask * 0.34f).coerceIn(0f, 0.72f)
                w.anusCenterAo = (fastExpNeg(aR2 * 3.6f) * 0.76f + (0.5f - 0.5f * cos11) * radialFoldMask * 0.14f).coerceIn(0f, 0.88f)
                w.anusWetnessHint = (fastExpNeg(aR2 * 2.8f) * 0.28f + cuffMask * 0.32f).coerceIn(0f, 0.65f)
                w.anusPigmentCore = fastExpNeg(aR2 * 0.95f) * 0.54f
            } else {
                w.anusMucosaHint = 0f
                w.anusCenterAo = 0f
                w.anusWetnessHint = 0f
                w.anusPigmentCore = 0f
            }
        } else if (s.vulvaRealism.analDetail) {
            dz += analDetailDz(x, y - aCenterY, w)
        } else {
            val aDx = x / 0.068f
            val aDy = (y - aCenterY) / 0.080f
            val aR2 = aDx * aDx + aDy * aDy
            if (aR2 < 16f) {
                val aR = sqrt(aR2)
                val aAngle = fastAtan2(aDy, aDx)
                val cos11 = fastCos(aAngle * 11f + 0.4f)
                val radialFoldMask = fastExpNeg(((aR - 0.58f) / 0.48f).let { it * it }) * smoothStep(0.10f, 0.42f, aR)
                val radialFolds = (0.012f * cos11 + 0.007f * fastSin(aAngle * 7f - 0.8f)) * radialFoldMask
                val perianalRim = 0.014f * fastExpNeg(((aR - 0.72f) / 0.36f).let { it * it })
                dz += perianalRim + radialFolds - 0.086f * fastExpNeg(aR2 * 3.8f)
                w.anusMucosaHint = fastExpNeg(aR2 * 3.2f) * 0.24f
                w.anusCenterAo = fastExpNeg(aR2 * 4.4f) * 0.66f + (0.5f - 0.5f * cos11) * radialFoldMask * 0.20f
                w.anusWetnessHint = fastExpNeg(aR2 * 4.0f) * 0.10f
                w.anusPigmentCore = fastExpNeg(aR2 * 1.15f) * 0.62f
            } else {
                w.anusMucosaHint = 0f
                w.anusCenterAo = 0f
                w.anusWetnessHint = 0f
                w.anusPigmentCore = 0f
            }
        }
        return dz
    }

    /**
     * Experimental (anus detail): the resting anus as soft gathered cushions around a closed funnel with a short
     * front-to-back slit, and a pigment ring that fades out unevenly. Replaces the shipped 11-lobed star and round
     * central bowl. The radial creases are too fine for the patch mesh (about 4 rows per anus radius here), so the
     * shader draws them per pixel from [analCreaseGlsl]. [dy] is measured from the anus centre.
     */
    private fun analDetailDz(x: Float, dy: Float, w: VulvaDetailWork): Float {
        val aDx = x * (1f / 0.072f)
        val aDy = dy * (1f / 0.084f)
        val aR2 = aDx * aDx + aDy * aDy
        if (aR2 >= 16f) {
            w.anusMucosaHint = 0f
            w.anusCenterAo = 0f
            w.anusWetnessHint = 0f
            w.anusPigmentCore = 0f
            return 0f
        }
        val aR = sqrt(aR2)
        val aAngle = fastAtan2(aDy, aDx)
        // Soft cushions gathered between the creases, a narrow closed funnel and a short front-to-back slit.
        val cushion = 0.0095f * fastExpNeg(((aR - 0.46f) / 0.34f).let { it * it })
        // A deeper centre inside a shallow dish, so the anus sits in its own small hollow.
        val funnel = 0.044f * fastExpNeg(aR2 * 5.0f) + 0.014f * fastExpNeg(aR2 * 16f) + 0.007f * fastExpNeg(aR2 * 1.6f)
        val sx = aDx * (1f / 0.10f)
        val sy = aDy * (1f / 0.34f)
        val slit = 0.008f * fastExpNeg(sx * sx + sy * sy)
        val ringWobble = 0.86f + 0.14f * fastSin(aAngle * 3f + 0.9f) * fastCos(aAngle * 2f - 0.4f)
        w.anusMucosaHint = fastExpNeg(aR2 * 7.5f) * 0.30f
        w.anusCenterAo = fastExpNeg(aR2 * 4.5f) * 0.80f + fastExpNeg(aR2 * 16f) * 0.10f
        w.anusWetnessHint = fastExpNeg(aR2 * 6.0f) * 0.04f
        w.anusPigmentCore = fastExpNeg(aR2 * 1.05f / (ringWobble * ringWobble)) * 0.62f
        return cushion - funnel - slit
    }

    private fun evalAlignedVestibuleMask(
        x: Float,
        y: Float,
        s: VulvaDeformationState,
        p: VulvaDetailFrameParams,
        baseMask: Float,
        medRootS: Float
    ): Float {
        val yNorm = ((y - (-0.448f)) * p.invYSpan).coerceIn(0f, 1f)
        val cosArc = (2f * yNorm - 1f).coerceIn(-1f, 1f)
        val absS = fastAcos(cosArc) * INV_PI_F
        val sinArc = sqrt((1f - cosArc * cosArc).coerceAtLeast(0f))
        val isLeftSide = x < 0f
        val innerOpenSide = if (isLeftSide) s.leftInner else s.rightInner
        val outerOpenSide = if (isLeftSide) s.leftOuter else s.rightOuter
        val hoodMaskA = fastExpNeg((absS / 0.17f).let { it * it })
        val sideSpreadMaskA = smoothStep(0.08f, 0.36f, absS) * smoothStep(1.0f, 0.70f, absS)
        val archWidthAsym = if (p.asymBase > 1e-5f) {
            p.asymBase * (if (isLeftSide) 0.0048f else -0.0036f) * smoothStep(0.10f, 0.42f, absS) * smoothStep(1.0f, 0.72f, absS)
        } else 0f
        val organicMeander = if (p.foldBase > 1e-5f && absS > 0.02f) {
            val mPhase = if (isLeftSide) 0.75f else 2.95f
            val mMask = smoothStep(0.12f, 0.34f, absS) * smoothStep(0.96f, 0.68f, absS)
            (0.0085f * fastSin(absS * 12.8f + mPhase) + 0.0048f * fastCos(absS * 23.4f - mPhase * 1.2f)) * mMask * p.foldBase
        } else 0f
        val baseHalfW = (0.036f + 0.036f * sinArc + hoodMaskA * s.hoodRetract * 0.016f + archWidthAsym + organicMeander).coerceAtLeast(0.022f)
        val archCenterAbsX = sinArc * (baseHalfW + (innerOpenSide * 0.145f + outerOpenSide * 0.058f) * sideSpreadMaskA) +
            (1f - sinArc) * 0.006f * smoothStep(0.75f, 1.0f, absS)
        val yAlignGate = smoothStep(-0.463f, -0.393f, y) * (1f - smoothStep(0.205f, 0.285f, y))
        val labiaAlignMask = (1f - smoothStep(archCenterAbsX + 0.004f, archCenterAbsX + 0.044f, abs(x))) * yAlignGate
        val alignedTarget = max(baseMask, labiaAlignMask)
        return (baseMask + (alignedTarget - baseMask) * medRootS).coerceIn(0f, 1f)
    }

    private fun evalVulvaMaterial(
        x: Float,
        y: Float,
        s: VulvaDeformationState,
        p: VulvaDetailFrameParams,
        w: VulvaDetailWork,
        out: VulvaSurfaceSample
    ) {
        val softEdge = s.betaSoftLabiaInteriorEdge
        val vestibuleColorMask = if (softEdge) {
            (1f - smoothStep(SEAM_C_VEST_ELLIPSE_START, SEAM_C_VEST_ELLIPSE_END, w.vestEllipse)).coerceIn(0f, 1f)
        } else {
            w.insideVestibule
        }
        val ax = abs(x)
        val effVestMask = if (w.medRootS > 1e-5f && vestibuleColorMask < 1f && y > -0.463f && y < 0.285f && ax < p.alignedArchMaxAbsX) {
            evalAlignedVestibuleMask(x, y, s, p, vestibuleColorMask, w.medRootS)
        } else {
            vestibuleColorMask
        }
        val warmInnerLabiaMajora = if (softEdge) {
            val warmY = smoothStep(SEAM_C_WARM_MAJORA_Y_OUTER_LO, -0.36f, y) *
                (1f - smoothStep(0.30f, SEAM_C_WARM_MAJORA_Y_OUTER_HI, y))
            smoothStep(SEAM_C_WARM_MAJORA_OUTER_X, 0.08f, ax) * warmY
        } else {
            smoothStep(0.38f, 0.08f, ax) * smoothBell(y, -0.52f, 0.46f, 0.16f)
        }
        var mucosa = (effVestMask * 1.05f + warmInnerLabiaMajora * 0.16f + w.anusMucosaHint).coerceIn(0f, 1f)
        val uWet = if (effVestMask > 1e-6f && w.uR2 < 9f) fastExpNeg(w.uR2 * 1.8f) * 0.28f * effVestMask else 0f
        val iWet = if (w.iR2 < 15.2f) fastExpNeg(w.iR2 * 1.05f) * 0.34f else 0f
        val wetness0 = (effVestMask * (0.34f + 0.28f * p.cavityOpen) + uWet + iWet + w.anusWetnessHint).coerceIn(0f, 0.86f)
        // Experimental: pinker mucosa around the opening deepening toward the labia, and moisture pooling at the
        // opening and in the hollow just below it.
        val detailV = s.vulvaRealism.openingDetail
        val introNear = if (detailV && w.iR2 < 12f) fastExpNeg(w.iR2 * 0.45f) * effVestMask else 0f
        if (introNear > 0f) mucosa = (mucosa + 0.12f * introNear).coerceIn(0f, 1f)
        val wetness = if (detailV) {
            val pool = if (w.iR2 < 14f) fastExpNeg((w.iR2 - 0.8f).coerceAtLeast(0f) * 0.6f) * (if (y < -0.21f) 1f else 0.6f) else 0f
            val fy = (y - FOSSA_Y) / 0.04f
            (wetness0 + 0.16f * pool * effVestMask + 0.10f * fastExpNeg(x * x * 400f + fy * fy) * effVestMask).coerceIn(0f, 0.90f)
        } else wetness0

        val closedCleftDarkening = (1f - p.cavityOpen * 0.72f) * effVestMask * 0.42f
        // Experimental: the opening's darkness stays inside the opening (lit rim) and the meatus shadow is a slit.
        // A shut slit casts only a thin crease of shadow, not a dark pit.
        val introAo = (if (s.vulvaRealism.lifelikeTissue) {
            if (w.iHoleR2 < 6f) fastExpNeg(w.iHoleR2 * 2.6f) * 0.92f else 0f
        } else if (w.iHoleR2 < 10.4f) fastExpNeg(w.iHoleR2 * 1.55f) * 0.84f else 0f) *
            (if (p.slitOpening && p.holeOpen < 1f) 0.55f + 0.45f * p.holeOpen else 1f) *
            // With the canal modelled, its own depth supplies the darkness; the opening needs only half the painted shadow.
            (if (s.vulvaRealism.vaginalCanal) 0.5f else 1f)
        val urethralAo = if (s.vulvaRealism.lifelikeTissue) {
            if (effVestMask > 1e-6f && w.uSlitR2 < 3f) fastExpNeg(w.uSlitR2 * 5.0f) * 0.50f * effVestMask else 0f
        } else if (effVestMask > 1e-6f && w.uR2 < 1.35f) fastExpNeg(w.uR2 * 12.0f) * 0.44f * effVestMask else 0f
        val groinColorWeight = if (softEdge) {
            smoothStep(SEAM_C_GROIN_Y_OUTER_LO, -0.38f, y) * (1f - smoothStep(0.40f, SEAM_C_GROIN_Y_OUTER_HI, y))
        } else {
            w.groinWeight
        }
        val leftGroinColorDip = if (groinColorWeight > 1e-6f) {
            if (softEdge && x < w.leftGroinX) {
                val d = (x - w.leftGroinX) / SEAM_C_GROIN_COLOR_OUTER_SIGMA
                fastExpNeg(d * d)
            } else w.leftGroinDip
        } else 0f
        val rightGroinColorDip = if (groinColorWeight > 1e-6f) {
            if (softEdge && x > w.rightGroinX) {
                val d = (x - w.rightGroinX) / SEAM_C_GROIN_COLOR_OUTER_SIGMA
                fastExpNeg(d * d)
            } else w.rightGroinDip
        } else 0f
        val groinAo = (leftGroinColorDip + rightGroinColorDip) * 0.17f * groinColorWeight

        val sulcusAo = if (softEdge) {
            val cleftColorSpan = smoothStep(SEAM_C_SULCUS_Y_OUTER_LO, -0.38f, y) *
                (1f - smoothStep(0.32f, SEAM_C_SULCUS_Y_OUTER_HI, y))
            if (cleftColorSpan > 1e-6f) {
                val sLS = if (x < w.sulcusLeftCenter) max(SEAM_C_SULCUS_COLOR_OUTER_SIGMA, w.sulcusSigma) else w.sulcusSigma
                val sRS = if (x > w.sulcusRightCenter) max(SEAM_C_SULCUS_COLOR_OUTER_SIGMA, w.sulcusSigma) else w.sulcusSigma
                val ld = (x - w.sulcusLeftCenter) / sLS
                val rd = (x - w.sulcusRightCenter) / sRS
                (fastExpNeg(ld * ld) + fastExpNeg(rd * rd)) * cleftColorSpan * w.sulcusAoGain
            } else 0f
        } else {
            (w.sulcusL + w.sulcusR) * w.sulcusAoGain
        }
        val rapheFlankAo = if (w.rapheSpan > 0.001f) {
            val d = (ax - 0.024f) / 0.013f
            0.036f * fastExpNeg(d * d) * w.rapheSpan
        } else 0f
        val ao = (1f - closedCleftDarkening - introAo - urethralAo - w.anusCenterAo - groinAo - sulcusAo - rapheFlankAo - w.fingerPadIndentMask * 0.065f)
            .coerceIn(0.08f, 1f)

        val pigmentFullnessCurve = if (softEdge) {
            val wideBell = smoothStep(SEAM_C_FULLNESS_Y_OUTER_LO, -0.40f, y) *
                (1f - smoothStep(0.38f, SEAM_C_FULLNESS_Y_OUTER_HI, y))
            (0.24f + 0.78f * w.almondCurve) * wideBell
        } else {
            w.fullnessCurve
        }
        var majoraPig = 0f
        var medialMargin = 0f
        if (pigmentFullnessCurve > 1e-6f) {
            if (softEdge) {
                val lExp = if (x < w.leftCrestX) SEAM_C_MAJORA_PIG_OUTER_EXP else 0.72f
                val rExp = if (x > w.rightCrestX) SEAM_C_MAJORA_PIG_OUTER_EXP else 0.72f
                majoraPig = (fastExpNeg(w.lDist2 * lExp) + fastExpNeg(w.rDist2 * rExp)) * pigmentFullnessCurve * (1f - effVestMask * 0.65f)
                val mLC = w.leftCrestX * 0.62f
                val mRC = w.rightCrestX * 0.62f
                val ld = (x - mLC) / (if (x < mLC) SEAM_C_MEDIAL_MARGIN_OUTER_SIGMA else 0.10f)
                val rd = (x - mRC) / (if (x > mRC) SEAM_C_MEDIAL_MARGIN_OUTER_SIGMA else 0.10f)
                medialMargin = (fastExpNeg(ld * ld) + fastExpNeg(rd * rd)) * pigmentFullnessCurve
            } else {
                majoraPig = (fastExpNeg(w.lDist2 * 0.72f) + fastExpNeg(w.rDist2 * 0.72f)) * w.fullnessCurve * (1f - max(w.insideVestibule, effVestMask) * 0.65f)
                val ld = (x - w.leftCrestX * 0.62f) / 0.10f
                val rd = (x - w.rightCrestX * 0.62f) / 0.10f
                medialMargin = (fastExpNeg(ld * ld) + fastExpNeg(rd * rd)) * w.fullnessCurve
            }
        }
        val perianalPigment = if (y < -0.08f) {
            val poDx = x / 0.14f
            val poDy = (y + 0.84f - w.anusShiftY) / 0.18f
            w.anusPigmentCore + fastExpNeg(poDx * poDx + poDy * poDy) * 0.20f
        } else 0f
        val raphePigment = if (w.rapheSpan > 0.001f) {
            val rx = x / 0.0185f
            0.130f * fastExpNeg(rx * rx) * w.rapheSpan
        } else 0f
        val fullerPig = s.vulvaRealism.fullerOuterLabia
        var pigment = (majoraPig * (if (fullerPig) 0.30f else 0.22f) + medialMargin * (if (fullerPig) 0.38f else 0.28f) +
            (leftGroinColorDip + rightGroinColorDip) * 0.09f * groinColorWeight +
            perianalPigment + raphePigment).coerceIn(0f, 1f)

        if (w.hoodMonsS > 1e-5f && y > 0.16f && y < 0.62f) {
            val hoodApron = smoothStep(0.16f, 0.28f, y) * (1f - smoothStep(0.46f, 0.62f, y)) *
                (1f - smoothStep(0.085f, 0.185f, ax)) * (1f - smoothStep(0.32f, 0.72f, mucosa))
            pigment *= (1f - hoodApron * w.hoodMonsS * 0.78f)
        }
        if (w.hoodMonsUpperS > 1e-5f && y > p.apexY - 0.020f && y < p.upperYHighHi) {
            val upperYLow = smoothStep(p.apexY - 0.020f, p.apexY + 0.055f, y)
            val upperYHigh = 1f - smoothStep(p.upperYHighLo, p.upperYHighHi, y)
            val yTriNorm = ((y - p.apexY) * p.invYTriSpan).coerceIn(0f, 1f)
            val halfWInner = 0.115f + p.spreadExpand - 0.035f * yTriNorm
            val halfWOuter = 0.215f + p.spreadExpand - 0.050f * yTriNorm
            val upperHoodMask = (upperYLow * upperYHigh * (1f - smoothStep(halfWInner, halfWOuter, ax))).coerceIn(0f, 1f)
            if (upperHoodMask > 1e-5f) {
                val blendW = upperHoodMask * w.hoodMonsUpperS
                mucosa *= (1f - blendW * 0.90f)
                pigment *= (1f - blendW * 0.86f)
            }
        }
        out.mucosa = mucosa
        out.wetness = wetness
        out.ao = ao
        out.pigment = pigment
    }

    // -------------------------------------------------------------------------
    // 1A. DEFAULT MODE: ULTRA-HIGH-RES ORGANICALLY CONTOURED PELVIC VIGNETTE
    // -------------------------------------------------------------------------
    private fun updateContouredPelvis(s: VulvaDeformationState) {
        val data = pelvisMesh.vertexData

        for (r in 0 until pelvisRows) {
            val vRaw = (r.toFloat() / (pelvisRows - 1)) * 2f - 1f
            val v = 0.60f * vRaw + 0.40f * vRaw * vRaw * vRaw
            for (c in 0 until pelvisCols) {
                val uRaw = (c.toFloat() / (pelvisCols - 1)) * 2f - 1f
                // High vertex density clustered across the vulvar lips & vestibule (~0.5mm resolution!)
                val u = 0.46f * uRaw + 0.54f * uRaw * uRaw * uRaw

                val ex = u * sqrt((1f - 0.5f * v * v).coerceAtLeast(0.0001f))
                val ey = v * sqrt((1f - 0.5f * u * u).coerceAtLeast(0.0001f))
                val edgeR = sqrt(ex * ex + ey * ey).coerceIn(0f, 1f)

                val x = ex * 0.96f
                val y = ey * 1.14f

                val baseCurve = evaluateCentralBaseCurveZ(x, y, includeLithotomy = false)
                val cleftShiftY = (if (s.betaShortPerineum) 0.078f else 0f) +
                    (if (s.betaRealismPerinealProportion) BlossomSdfBodyBuilder.V64_PERINEAL_EXTRA_SHIFT_Y else 0f)
                val innerThighLift = smoothStep(0.42f, 0.82f, abs(x)) * 0.15f * smoothBell(y, -0.68f, 0.70f, 0.34f)
                val buttockHint = 0.095f * exp(-(((abs(x) - 0.34f) / 0.28f).let { it * it } + ((y + 0.94f) / 0.26f).let { it * it }))
                val glutealCleft = 0.105f * exp(-((x / 0.075f).let { it * it })) * smoothStep(-0.82f + cleftShiftY, -1.10f + cleftShiftY, y)
                val rimRoll = -0.32f * edgeR * edgeR * edgeR * edgeR

                val detail = evaluateVulvaDetail(x, y, s)
                val z = baseCurve + innerThighLift + buttockHint - glutealCleft + rimRoll + detail.dz

                // Gentle gradual vignette falloff without a dark halo ring or hard rim
                val rimShadow = 1f - 0.28f * smoothStep(0.80f, 1.0f, edgeR)
                val cleftShadow = 1f - 0.34f * exp(-((x / 0.085f).let { it * it })) * smoothStep(-0.82f + cleftShiftY, -1.08f + cleftShiftY, y)
                val finalAo = (detail.ao * rimShadow * cleftShadow).coerceIn(0.06f, 1f)

                val idx = (r * pelvisCols + c) * DynamicGlMesh.FLOATS_PER_VERTEX
                data[idx] = x
                data[idx + 1] = y
                data[idx + 2] = z
                data[idx + 6] = detail.mucosa
                data[idx + 7] = detail.wetness
                data[idx + 8] = finalAo
                data[idx + 9] = detail.pigment
            }
        }

        computeGridNormals(data, pelvisCols, pelvisRows, flipNormals = false)
        pelvisMesh.commitVertices()
    }

    // -------------------------------------------------------------------------
    // 1B. BETA MODE: ULTRA-HD FLUSH-PROJECTED ANTERIOR VULVA PATCH ON UNIFIED SDF BODY
    // -------------------------------------------------------------------------
    private fun updateBlossomVulvaPatch(s: VulvaDeformationState, commitPatch: Boolean = true) {
        syncDetailFrameParams(s)
        activePatchEvalState = s
        BlossomSdfBodyBuilder.updateBlossomVulvaPatch(
            mesh = blossomVulvaPatchMesh,
            cache = blossomVulvaPatchCache,
            detailEvaluator = reusablePatchEvaluator,
            computeNormals = ::computeGridNormals,
            leftGluteX = s.leftGluteX,
            leftGluteY = s.leftGluteY,
            rightGluteX = s.rightGluteX,
            rightGluteY = s.rightGluteY,
            betaShortPerineum = s.betaShortPerineum,
            betaSmoothVulvaSeam = s.betaSmoothVulvaSeam,
            betaBlendVulvaSeamColor = s.betaBlendVulvaSeamColor,
            betaPerinealProportion = s.betaRealismPerinealProportion,
            commitPatch = commitPatch
        )
        syncVulvaPatchBind()
    }

    /** Refreshes [blossomVulvaPatchBindData] from the leg rig's rest snapshot of the patch when it has changed. */
    private fun syncVulvaPatchBind() {
        val cache = blossomVulvaPatchCache
        val n = blossomVulvaPatchMesh.vertexCount
        val snap = cache.posedRestPosNorm
        if (!cache.hasPosedRestSnapshot || snap.size < n * 6) {
            if (blossomVulvaPatchBindBuffer != null) {
                blossomVulvaPatchBindBuffer = null
                blossomVulvaPatchBindVersion++
            }
            return
        }
        if (blossomVulvaPatchBindData.size != n * 4) blossomVulvaPatchBindData = FloatArray(n * 4)
        val d = blossomVulvaPatchBindData
        var changed = blossomVulvaPatchBindBuffer == null
        for (i in 0 until n) {
            val bx = snap[i * 6] / BlossomSdfBodyBuilder.PATCH_RX
            val by = (snap[i * 6 + 1] - BlossomSdfBodyBuilder.PATCH_CENTER_Y) / BlossomSdfBodyBuilder.PATCH_RY
            val bz = snap[i * 6 + 2]
            val o = i * 4
            if (d[o] != bx || d[o + 1] != by || d[o + 2] != bz || d[o + 3] != -3f) {
                d[o] = bx; d[o + 1] = by; d[o + 2] = bz; d[o + 3] = -3f
                changed = true
            }
        }
        if (!changed) return
        val buf = blossomVulvaPatchBindBuffer ?: ByteBuffer.allocateDirect(n * 16).order(ByteOrder.nativeOrder())
            .asFloatBuffer().also { blossomVulvaPatchBindBuffer = it }
        buf.position(0)
        buf.put(d)
        buf.position(0)
        blossomVulvaPatchBindVersion++
    }

    // -------------------------------------------------------------------------
    // BETA: VAGINAL CANAL
    // -------------------------------------------------------------------------
    private fun skinMeshList(): List<DynamicGlMesh> = listOfNotNull(
        glansMesh, blossomVulvaPatchMesh, if (vaginalCanalVisible) vaginalCanalMesh else null,
        blossomBreastsMesh, blossomPalmsMesh,
        blossomHandsMesh, blossomToesMesh, blossomHeadMesh, blossomBodyMesh, labiaHoodArchMesh
    )

    /** Builds the clear speculum in the canal's frame (set by [updateVaginalCanal]) and publishes its grip and light. */
    private fun updateSpeculum(s: VulvaDeformationState) {
        val frame = speculumFrame
        if (!s.showSpeculum || frame == null) {
            if (blossomSpeculumMeshes.isNotEmpty()) blossomSpeculumMeshes = emptyList()
            BlossomSpeculumBuilder.publishedAnchor = null
            speculumLight.fill(0f)
            return
        }
        val mesh = blossomSpeculumMesh ?: BlossomSpeculumBuilder.createEmptySpeculumMesh().also { blossomSpeculumMesh = it }
        BlossomSpeculumBuilder.updateSpeculumMesh(mesh, frame, s.speculumInsert)
        BlossomSpeculumBuilder.writeLight(frame, s.speculumInsert, s.speculumLight, speculumLight)
        // A free pose's lower back: the shader turns the speculum with her pelvis ([FreeBack.pelvis]); so does its light.
        FreeLegPose.of(s)?.back?.let { b ->
            val q = FloatArray(3)
            b.pelvis(speculumLight[0], speculumLight[1], speculumLight[2], q)
            speculumLight[0] = q[0]; speculumLight[1] = q[1]; speculumLight[2] = q[2]
            b.pelvisDirection(speculumLight[3], speculumLight[4], speculumLight[5], q)
            speculumLight[3] = q[0]; speculumLight[4] = q[1]; speculumLight[5] = q[2]
        }
        BlossomSpeculumBuilder.publishedAnchor = BlossomSpeculumBuilder.anchorFor(frame, s.speculumInsert)
        if (blossomSpeculumMeshes.isEmpty()) blossomSpeculumMeshes = listOf(mesh)
    }

    /**
     * The canal wall around the speculum at angle [th], from its section [sec] (half-width and the front and back
     * walls, clearance included) and the side walls' reach at mid-height in [out]`[2]`: writes (x, v) into [out].
     * Quarter by quarter: the right side wall, the front wall over the upper blade, the left side wall, the back
     * wall under the lower blade.
     */
    private fun speculumWallPoint(th: Float, sec: FloatArray, out: FloatArray) {
        val xE = sec[0]
        val xLat = out[2]
        val vMid = (sec[2] + sec[4]) * 0.5f
        val halfGap = (sec[2] - sec[4]) * 0.5f
        val q = th * (4f / PI.toFloat())
        val halfPi = 0.5f * PI.toFloat()
        // The side walls sag in only between the blades, never across the band of the blades' own edges.
        val s0 = max(0f, (halfGap - BlossomSpeculumBuilder.WALL_CLEAR - BlossomSpeculumBuilder.BLADE_THICK - 0.004f) / halfGap)
        when {
            q < 1f || q >= 7f -> {
                val ang = (if (q >= 7f) q - 8f else q) * halfPi
                val sn = sin(ang)
                out[0] = xE + (xLat - xE) * sideSag(sn, s0)
                out[1] = vMid + halfGap * sn
            }
            q < 3f -> {
                val x = xE * cos((q - 1f) * halfPi)
                out[0] = x
                out[1] = sec[2] + (sec[1] - sec[2]) * (1f - (x / xE) * (x / xE))
            }
            q < 5f -> {
                val ang = (q - 4f) * halfPi
                val sn = sin(ang)
                out[0] = -(xE + (xLat - xE) * sideSag(sn, s0))
                out[1] = vMid - halfGap * sn
            }
            else -> {
                val x = -xE * cos((q - 5f) * halfPi)
                out[0] = x
                out[1] = sec[4] + (sec[3] - sec[4]) * (1f - (x / xE) * (x / xE))
            }
        }
    }

    /** How far a side wall sags in at [sn] (sine of its angle round from mid-height): fully at mid-height, none past [s0]. */
    private fun sideSag(sn: Float, s0: Float): Float = if (s0 > 1e-3f) 1f - smoothStep(0f, s0, abs(sn)) else 0f

    /**
     * Builds the "Urinate" stream from the urethral opening, and the puddle on the mattress (on the table, on all
     * fours), or clears them. On all fours the opening is where the renderer's pelvis turn puts it
     * ([AllFoursPelvis.surface]) and the stream falls toward the table, so the mesh is built in that posed space.
     */
    private fun updateUrine(s: VulvaDeformationState) {
        lastUrineFlow = s.urineFlow
        lastUrinePhase = s.urinePhase
        lastUrinePuddle = s.urinePuddle
        if (s.urineFlow <= 0f && s.urinePuddle <= 0f) {
            if (blossomUrineMeshes.isNotEmpty()) blossomUrineMeshes = emptyList()
            urinePuddleY = Float.NaN
            return
        }
        val mesh = urineMesh ?: BlossomUrineBuilder.createEmptyMesh().also { urineMesh = it }
        val allFours = s.allFoursMode
        val ground = FluidGround.forState(s, allFours)
        val zRest = sampleBodySurfaceZ(0f, URETHRA_Y, s, true) + 0.004f
        // The stream keeps its way out (toward her feet, a little up); with an on-back beta on (the exam angle or the
        // all-fours placement) it starts from the opening where that has taken it.
        val tilt = OnBackTilt.mode(s)
        val o = toPose(0f, URETHRA_Y, zRest, s)
        if (urinePuddleY.isNaN() || allFours != urineAllFours || tilt != urineTilt) {
            // A new puddle: where the steady stream lands; it stays there until it has soaked away (or she moves).
            val land = FloatArray(2)
            BlossomUrineBuilder.landing(o[1], o[2], BlossomUrineBuilder.STEADY_FLOW, ground, land)
            urinePuddleY = land[1]
            urineAllFours = allFours
            urineTilt = tilt
        }
        BlossomUrineBuilder.updateMesh(mesh, o[0], o[1], o[2], s.urineFlow, s.urinePhase, s.urinePuddle, urinePuddleY, ground)
        if (blossomUrineMeshes.isEmpty()) blossomUrineMeshes = listOf(mesh)
    }

    /**
     * Whether the "Creampie" meshes need rebuilding: when what has come out or how far it has run changes, a gush
     * swells, the sheen clock has moved on a little (every frame while it drips off her, so a falling drop moves
     * smoothly), the pose changes, or the skin under it has moved.
     */
    private fun creampieNeedsUpdate(s: VulvaDeformationState, skinMoved: Boolean): Boolean {
        val l = lastCreampie
        val spurting = s.penisSpurtT >= 0f && s.canalToy == BlossomCanalToyBuilder.PENIS
        if (s.creampieAmount <= 0f && !spurting) return blossomCreampieMeshes.isNotEmpty()
        val tick = if (creampieDripping(s)) 0.012f else 0.05f
        return skinMoved || blossomCreampieMeshes.isEmpty() || s.allFoursMode != creampieAllFours ||
            abs(s.creampieAmount - l[0]) > 0.002f || abs(s.creampieFront - l[1]) > 0.002f ||
            abs(s.creampiePulse - l[2]) > 0.004f || abs(s.creampiePhase - l[3]) > tick ||
            (spurting && (s.penisSpurtT != l[4] || s.canalToyInsert != l[5])) || (!spurting && l[4] >= 0f)
    }

    /** Whether the run has reached where her skin turns under on all fours, so it drips off her to the table. */
    private fun creampieDripping(s: VulvaDeformationState): Boolean =
        s.allFoursMode && s.creampieAmount > 0.002f && s.creampieFront >= BlossomCreampieBuilder.DRIP_FRONT

    /**
     * A finger target on the rest-shape skin where that skin is on her back: moved with the vulva when an on-back beta
     * is on (the exam angle or the all-fours placement). (On all fours her hands hold her up, so they do not reach
     * these.)
     */
    private fun toPose(t: BlossomArmIkRig.Vec3, s: VulvaDeformationState): BlossomArmIkRig.Vec3 {
        if (!OnBackTilt.active(s)) return t
        val p = OnBackTilt.surface(s, t.x, t.y, t.z)
        return BlossomArmIkRig.Vec3(p[0], p[1], p[2])
    }

    /**
     * A rest-shape point where it is in the pose: turned with the pelvis on all fours ([AllFoursPelvis.surface]), or
     * moved with the vulva on her back when an on-back beta is on ([OnBackTilt.surface]).
     */
    private fun toPose(x: Float, y: Float, z: Float, s: VulvaDeformationState): FloatArray = when {
        s.allFoursMode -> PelvisJoint.allFoursSurface(s, x, y, z)
        else -> OnBackTilt.surface(s, x, y, z)
    }

    /**
     * Builds the "Creampie" pool at the opening and the run down from it on the live skin (down the perineum on her
     * back, down the vestibule over the clitoris on all fours), the spurts, and on all fours the drip off her onto
     * the table; or clears them.
     */
    private fun updateCreampie(s: VulvaDeformationState, skinMoved: Boolean) {
        val l = lastCreampie
        val allFours = s.allFoursMode
        // The film only changes with what is on her, the sheen and the skin under it; while a drop falls the
        // flight is rebuilt every frame and the film keeps its slower pace.
        val filmStale = skinMoved || blossomCreampieMeshes.isEmpty() || allFours != creampieAllFours ||
            abs(s.creampieAmount - l[0]) > 0.002f || abs(s.creampieFront - l[1]) > 0.002f ||
            abs(s.creampiePulse - l[2]) > 0.004f || abs(s.creampiePhase - creampieFilmPhase) > 0.05f
        l[0] = s.creampieAmount; l[1] = s.creampieFront; l[2] = s.creampiePulse; l[3] = s.creampiePhase
        creampieAllFours = allFours
        val spurt = penisSpurt(s)
        l[4] = if (spurt != null) s.penisSpurtT else -1f
        l[5] = s.canalToyInsert
        if (s.creampieAmount <= 0f && spurt == null) {
            if (blossomCreampieMeshes.isNotEmpty()) blossomCreampieMeshes = emptyList()
            creampieDripStart = Float.NaN
            creampieFilmPhase = Float.NaN
            return
        }
        val film = creampieMesh ?: BlossomCreampieBuilder.createEmptyMesh().also { creampieMesh = it }
        val flight = creampieFlightMesh ?: BlossomCreampieBuilder.createFlightMesh().also { creampieFlightMesh = it }
        val surfaceZ: (Float, Float) -> Float = { x, y -> sampleBodySurfaceZ(x, y, s, true) }
        if (filmStale || creampieFilmPhase.isNaN()) {
            BlossomCreampieBuilder.updateMesh(film, s.creampieAmount, s.creampieFront, s.creampiePulse, s.creampiePhase, allFours, surfaceZ)
            creampieFilmPhase = s.creampiePhase
        }
        // Dripping off her once the run has reached where the skin turns under, timed from when it got there.
        val dripping = creampieDripping(s)
        if (!dripping) {
            creampieDripStart = Float.NaN
        } else if (creampieDripStart.isNaN() || s.creampiePhase < creampieDripStart) {
            creampieDripStart = s.creampiePhase
        }
        val drip = if (dripping) {
            val a = BlossomCreampieBuilder.dripAnchorRest(s.creampieAmount, s.creampieFront, true, surfaceZ)
            val p = PelvisJoint.allFoursSurface(s, a[0], a[1], a[2])
            BlossomCreampieBuilder.Drip(p[0], p[1], p[2], s.creampieAmount, s.creampiePulse, s.creampiePhase - creampieDripStart)
        } else {
            null
        }
        val poolY = if (allFours) BlossomCreampieBuilder.POOL_Y_ALL_FOURS else BlossomCreampieBuilder.POOL_Y
        val rest = toPose(0f, poolY, surfaceZ(0f, poolY) + 0.003f, s)
        BlossomCreampieBuilder.updateFlight(flight, spurt, drip, FluidGround.forState(s, allFours), rest)
        if (blossomCreampieMeshes.size != 2) blossomCreampieMeshes = listOf(film, flight)
    }

    /**
     * The penis coming, for the creampie mesh: its tip and the way it points from the canal's frame, and where a
     * rope from a tip out in front of her lands (the opening); null when no penis is coming.
     */
    private fun penisSpurt(s: VulvaDeformationState): BlossomCreampieBuilder.Spurt? {
        val frame = speculumFrame ?: return null
        if (s.penisSpurtT < 0f || s.canalToy != BlossomCanalToyBuilder.PENIS || s.showSpeculum) return null
        val tip = BlossomCanalToyBuilder.tipDepth(BlossomCanalToyBuilder.PENIS, s.canalToyInsert)
        // It lands just past the opening on its low side, on the skin. On all fours the frame is already in the
        // pose, so the landing is taken from the opening's rest place and turned into the pose with the skin.
        val allFours = s.allFoursMode
        val restFrame = !allFours && !OnBackTilt.active(s)
        val landX = if (restFrame) frame.cx else canalMouthRest[0]
        val landY = when {
            allFours -> canalMouthRest[1] + 0.012f
            restFrame -> frame.cy - 0.012f
            else -> canalMouthRest[1] - 0.012f
        }
        val land = toPose(landX, landY, sampleBodySurfaceZ(landX, landY, s, true) + 0.003f, s)
        return BlossomCreampieBuilder.Spurt(
            tipX = frame.cx, tipY = frame.cy + frame.dy * tip, tipZ = frame.cz + frame.dz * tip,
            dirX = 0f, dirY = frame.dy, dirZ = frame.dz,
            landX = land[0], landY = land[1], landZ = land[2],
            inside = tip > 0.004f, t = s.penisSpurtT,
            spurtTimes = BlossomCanalToyBuilder.THROB_TIMES, spurtSizes = BlossomCanalToyBuilder.SPURT_SHARES
        )
    }

    /** Builds the vibrator or tampon in the canal's frame (set by [updateVaginalCanal]) and publishes its grip. */
    private fun updateCanalToy(s: VulvaDeformationState) {
        val frame = speculumFrame
        val kind = if (s.showSpeculum) BlossomCanalToyBuilder.NONE else s.canalToy
        lastCanalToyBuzz = s.canalToyBuzz
        lastCanalToyStain = s.canalToyStain
        lastCanalToyWet = s.canalToyWet
        lastCanalToyWetReach = s.canalToyWetReach
        lastCanalToyThrob = s.canalToyThrob
        if (kind == BlossomCanalToyBuilder.NONE || frame == null) {
            if (blossomCanalToyMeshes.isNotEmpty()) blossomCanalToyMeshes = emptyList()
            BlossomCanalToyBuilder.publishedAnchor = null
            BlossomCanalToyBuilder.publishedHandGrip = null
            return
        }
        val grip = FloatArray(3)
        BlossomCanalToyBuilder.publishedHandGrip =
            if (BlossomCanalToyBuilder.handGrip(kind, frame, s.canalToyInsert, grip)) grip else null
        val mesh = canalToyMeshByKind[kind] ?: BlossomCanalToyBuilder.createEmptyMesh(kind).also { canalToyMeshByKind[kind] = it }
        BlossomCanalToyBuilder.updateMesh(
            mesh, kind, frame, s.canalToyInsert, s.canalToyBuzz, s.canalToyStain, s.canalToyWet, s.canalToyWetReach, s.canalToyThrob
        )
        BlossomCanalToyBuilder.publishedAnchor = BlossomCanalToyBuilder.anchorFor(kind, frame, s.canalToyInsert, mesh)
        if (blossomCanalToyMeshes.singleOrNull() !== mesh) blossomCanalToyMeshes = listOf(mesh)
    }

    /**
     * Beta "Vaginal canal": a tube from just inside the opening back into the body, about 7 cm long and climbing
     * into the pelvis as it runs back, ending in the vault around the cervix. Its mouth is sampled from the vestibule surface
     * along the opening's own outline, and the renderer cuts the vestibule away inside that outline, so surface and
     * canal meet without a seam. At rest it is a collapsed slit, front and back walls almost touching; it opens as
     * the opening gapes. Transverse folds (rugae) line the walls and flatten as it opens.
     */
    private fun updateVaginalCanal(s: VulvaDeformationState) {
        // The speculum needs the canal to sit in, so it shows the canal even with the switch off.
        val spec = s.showSpeculum
        val toy = if (spec) BlossomCanalToyBuilder.NONE else s.canalToy
        val on = s.vulvaRealism.vaginalCanal || spec || toy != BlossomCanalToyBuilder.NONE
        // Aroused and stretched round a vibrator or dildo, the canal lengthens (tents) so it can take more of it.
        // A penis pushed on past the cervix tents the vault further still, so the canal always runs on past its tip.
        val canalLen = when {
            toy == BlossomCanalToyBuilder.PENIS ->
                max(CANAL_LENGTH_TOY, BlossomCanalToyBuilder.tipDepth(toy, s.canalToyInsert) + CANAL_PAST_PENIS)
            BlossomCanalToyBuilder.isToy(toy) -> CANAL_LENGTH_TOY
            else -> CANAL_LENGTH
        }
        if (on != vaginalCanalVisible) {
            vaginalCanalVisible = on
            blossomSkinMeshes = skinMeshList()
        }
        if (!on) {
            vaginalCanalCut.fill(0f)
            speculumFrame = null
            return
        }
        val p = syncDetailFrameParams(s)
        val w = detailWork
        evaluateVulvaDetail(0f, CANAL_OPENING_Y, s, scratchDetailSample, false)
        val cx = w.vestCenter * 0.45f
        val cy = CANAL_OPENING_Y
        evaluateVulvaDetail(cx, cy, s, scratchDetailSample, false)
        val ex = w.introRx * CANAL_CUT_R
        val ey = w.introRy * CANAL_CUT_R
        val data = vaginalCanalMesh.vertexData
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val seg = CANAL_SEGMENTS
        val dTheta = 2f * PI.toFloat() / seg

        // The mouth: the entry ring on the vestibule surface at the cut, and a wider flare ring tucked under the
        // uncut surface, both a hair behind it.
        var zSum = 0f
        var zMax = -1e9f
        for (row in 0..1) {
            val rf = if (row == 0) 1.30f else 1f
            for (c in 0 until seg) {
                val th = c * dTheta
                val x = cx + ex * rf * cos(th)
                val y = cy + ey * rf * sin(th)
                val z = sampleBodySurfaceZ(x, y, s, true) - CANAL_SURFACE_GAP
                val i = (row * CANAL_COLS + c) * st
                data[i] = x; data[i + 1] = y; data[i + 2] = z
                data[i + 6] = scratchDetailSample.mucosa
                data[i + 7] = scratchDetailSample.wetness.coerceIn(0.5f, 1f)
                data[i + 8] = scratchDetailSample.ao.coerceIn(0.2f, 1f)
                data[i + 9] = scratchDetailSample.pigment
                if (row == 1) {
                    // The vestibule's own normal here, so the mouth shades on from the cut surface without a step.
                    val h = 0.004f
                    val zx = (sampleBodySurfaceZ(x + h, y, s, true) - sampleBodySurfaceZ(x - h, y, s, true)) / (2f * h)
                    val zy = (sampleBodySurfaceZ(x, y + h, s, true) - sampleBodySurfaceZ(x, y - h, s, true)) / (2f * h)
                    val nInv = 1f / sqrt(zx * zx + zy * zy + 1f)
                    canalMouthN[c * 3] = -zx * nInv
                    canalMouthN[c * 3 + 1] = -zy * nInv
                    canalMouthN[c * 3 + 2] = nInv
                    val m = c * 7
                    canalMouth[m] = x; canalMouth[m + 1] = y; canalMouth[m + 2] = z
                    canalMouth[m + 3] = data[i + 7]; canalMouth[m + 4] = data[i + 8]; canalMouth[m + 5] = data[i + 9]
                    canalMouth[m + 6] = data[i + 6]
                    zSum += z
                    if (z > zMax) zMax = z
                }
            }
        }
        val z0 = zSum / seg

        // The shader rotates the canal rigidly. Build its axis in local space
        // so the posed axis matches the table and the CPU attachment frame.
        // The all-fours placement on her back mounts it exactly as on all fours.
        val placed = s.allFoursMode || OnBackTilt.allFoursPlacement(s)
        val inv = 1f / sqrt(1f + CANAL_UP_TILT * CANAL_UP_TILT)
        val dy = if (placed) AllFoursPelvis.axisY else CANAL_UP_TILT * inv
        val dz = if (placed) AllFoursPelvis.axisZ else -inv
        val e2y = -dz
        val e2z = dy
        val open = p.introGape
        val deepX = 0.050f + 0.10f * open
        val deepY = 0.011f + 0.060f * open
        val aoDeep = 0.42f
        canalMouthRest[0] = cx; canalMouthRest[1] = cy; canalMouthRest[2] = z0
        val freeCanal = FreeLegPose.of(s)
        speculumFrame = if (spec || toy != BlossomCanalToyBuilder.NONE) {
            if (freeCanal != null) {
                // Free pose: the canal's mouth and axis mixed, as the shader mixes the canal, between its mount turned
                // rigidly with her pelvis by the joint's whole angle ([PelvisJoint.turnY]) and its all-fours one
                // ([PelvisJoint.freePose]).
                val u = freeCanal.blend
                val my = AllFoursPelvis.mountY(cy, z0); val mz = AllFoursPelvis.mountZ(cy, z0)
                val oy = PelvisJoint.turnY(cy, z0); val oz = PelvisJoint.turnZ(cy, z0)
                val ty = PelvisJoint.turnDirY(dy, dz); val tz = PelvisJoint.turnDirZ(dy, dz)
                var ay = ty + u * (BlossomBodyBuilder.ALL_FOURS_FWD_Y - ty)
                var az = tz + u * (BlossomBodyBuilder.ALL_FOURS_FWD_Z - tz)
                val al = sqrt(ay * ay + az * az).coerceAtLeast(1e-5f)
                ay /= al; az /= al
                BlossomSpeculumBuilder.SpeculumFrame(cx, oy + u * (my - oy), oz + u * (mz - oz), ay, az,
                    flip = !spec && u >= 0.5f)
            } else if (placed && s.allFoursMode) {
                BlossomSpeculumBuilder.SpeculumFrame(
                    cx, AllFoursPelvis.mountY(cy, z0), AllFoursPelvis.mountZ(cy, z0),
                    BlossomBodyBuilder.ALL_FOURS_FWD_Y, BlossomBodyBuilder.ALL_FOURS_FWD_Z,
                    flip = !spec
                )
            } else if (placed) {
                // On her back (the all-fours placement) the canal is mounted as on all fours, then tips back down with
                // her pelvis by the arch she has on all fours ([AllFoursPelvis.archOutY]). The table is behind her, so
                // an item's underside already hangs toward it: no half turn.
                val my = AllFoursPelvis.mountY(cy, z0)
                val mz = AllFoursPelvis.mountZ(cy, z0)
                BlossomSpeculumBuilder.SpeculumFrame(
                    cx, AllFoursPelvis.archOutY(my, mz), AllFoursPelvis.archOutZ(my, mz),
                    AllFoursPelvis.archOutDirY(BlossomBodyBuilder.ALL_FOURS_FWD_Y, BlossomBodyBuilder.ALL_FOURS_FWD_Z),
                    AllFoursPelvis.archOutDirZ(BlossomBodyBuilder.ALL_FOURS_FWD_Y, BlossomBodyBuilder.ALL_FOURS_FWD_Z),
                    flip = false
                )
            } else if (OnBackTilt.pelvisJoint(s)) {
                // With the pelvis joint the canal stays built along its rest axis and the shader turns it rigidly
                // with her pelvis ([PelvisJoint]); whatever sits in it follows the turned mouth and axis.
                BlossomSpeculumBuilder.SpeculumFrame(
                    cx, PelvisJoint.turnY(cy, z0), PelvisJoint.turnZ(cy, z0),
                    PelvisJoint.turnDirY(dy, dz), PelvisJoint.turnDirZ(dy, dz)
                )
            } else if (OnBackTilt.examAngle(s)) {
                // The canal mesh stays built along its rest axis and the shader turns it rigidly with the vulva
                // ([OnBackTilt]); whatever sits in it follows the turned mouth and axis.
                BlossomSpeculumBuilder.SpeculumFrame(
                    cx, OnBackTilt.turnY(cy, z0), OnBackTilt.turnZ(cy, z0),
                    OnBackTilt.turnDirY(dy, dz), OnBackTilt.turnDirZ(dy, dz)
                )
            } else {
                BlossomSpeculumBuilder.SpeculumFrame(cx, cy, z0, dy, dz)
            }
        } else {
            null
        }
        val insert = s.speculumInsert
        val sec = specSection
        val wall = canalWallPoint
        var lastHalfW = 0f
        var lastTop = 0f
        var lastBot = 0f
        for (j in 1..CANAL_TUBE_RINGS) {
            val sp = j.toFloat() / CANAL_TUBE_RINGS
            val row = 1 + j
            val along = canalLen * sp
            val ay = cy + dy * along
            val az = z0 + dz * along
            val taper = smoothStep(0f, 0.35f, sp)
            val wx = (ex + (deepX - ex) * taper) * (1f + 0.25f * smoothStep(0.5f, 1f, sp))
            val wy = (ey + (deepY - ey) * taper) * (1f + 0.35f * smoothStep(0.55f, 1f, sp))
            val follow = 1f - smoothStep(0f, 0.18f, sp)
            // Speculum: along the blades the wall is held off them, the front and back walls on the blades and the
            // side walls sagging in between them as they part; just past the tips it eases back to its own shape.
            val hold = if (spec) BlossomSpeculumBuilder.wallHold(insert, along) else 0f
            // A vibrator or tampon holds the wall round at its own radius, fading past its ends.
            val tHold = if (toy != BlossomCanalToyBuilder.NONE) {
                BlossomCanalToyBuilder.wallAt(toy, s.canalToyInsert, along, canalToyWall)
                canalToyWall[1]
            } else {
                0f
            }
            val tR = canalToyWall[0]
            if (hold > 0f) {
                BlossomSpeculumBuilder.sectionAt(insert, along, sec)
                val halfGap = (sec[2] - sec[4]) * 0.5f + BlossomSpeculumBuilder.WALL_CLEAR
                val sagIn = min(
                    0.35f * sec[0],
                    0.45f * max(0f, halfGap - (BlossomSpeculumBuilder.BLADE_GAP + BlossomSpeculumBuilder.BLADE_THICK +
                        BlossomSpeculumBuilder.WALL_CLEAR))
                )
                sec[0] += BlossomSpeculumBuilder.EDGE_CLEAR
                sec[1] += BlossomSpeculumBuilder.WALL_CLEAR
                sec[2] += BlossomSpeculumBuilder.WALL_CLEAR
                sec[3] -= BlossomSpeculumBuilder.WALL_CLEAR
                sec[4] -= BlossomSpeculumBuilder.WALL_CLEAR
                wall[2] = sec[0] + 0.008f - sagIn
            }
            var halfH = wy + ((if (hold > 0f) (sec[1] - sec[3]) * 0.5f else wy) - wy) * hold
            if (tHold > 0f) halfH += (tR - halfH) * tHold
            // The ridges stay up under the speculum (stretching flattens them only a little) and stand out more.
            val rugaEnv = smoothStep(0.02f, 0.10f, sp) * (1f - smoothStep(0.80f, 1f, sp)) * (1f - 0.55f * open * (1f - hold))
            val rugaDepth = 0.0038f * max(max(min(1f, wy / 0.012f), hold), tHold) * (1f + 0.45f * hold)
            val aoHere = 1f - smoothStep(0f, 1f, sp)
            val gAlong = (along - GSPOT_ALONG) / GSPOT_LEN
            val gL = fastExpNeg(gAlong * gAlong)
            // Pressed flat where the speculum's upper blade lies on it (no fuller than before there).
            val gBulge = GSPOT_BULGE * (1f - 0.81f * hold) * (1f - 0.81f * tHold) * smoothStep(0.012f, 0.04f, halfH)
            for (c in 0 until seg) {
                val th = c * dTheta
                val ct = cos(th)
                val stt = sin(th)
                // Uneven transverse folds: wavy, breaking up around the wall, strongest on the front and back walls.
                var ruga = fastSin(sp * 94.25f + 1.5f * fastSin(th * 2f + sp * 9f + 0.7f) + 0.7f * fastSin(th * 5f - sp * 4f)) *
                    (0.35f + 0.65f * abs(stt)) * (0.55f + 0.45f * fastSin(th * 3f + sp * 23f + 2.1f)) * rugaEnv
                // G-spot: a fuller, more deeply ridged patch on the front wall a few centimetres in, its ridges
                // crowded with fine corrugations where the wall is free.
                val gW = gL * (1f - smoothStep(0.25f, 0.6f, abs(th - 0.5f * PI.toFloat())))
                ruga *= 1f + 0.8f * gW
                ruga += gW * (1f - hold) * 0.9f * rugaEnv * fastSin(sp * 260f + 2f * fastSin(th * 7f + sp * 31f))
                var nx = ct / wx
                var ny = stt / wy
                var nInv = 1f / sqrt(nx * nx + ny * ny).coerceAtLeast(1e-6f)
                nx *= nInv; ny *= nInv
                var bx = wx * ct
                var by = wy * stt
                if (hold > 0f) {
                    speculumWallPoint(th, sec, wall)
                    bx += (wall[0] - bx) * hold
                    by += (wall[1] - by) * hold
                    // Ridges pressed on the blades flatten a little; the free side walls keep them.
                    ruga *= 1f - 0.25f * hold * smoothStep(0.6f, 0.8f, abs(stt))
                    val rx = wall[0]
                    val ry = wall[1] - (sec[2] + sec[4]) * 0.5f
                    val rInv = 1f / sqrt(rx * rx + ry * ry).coerceAtLeast(1e-6f)
                    nx += (rx * rInv - nx) * hold
                    ny += (ry * rInv - ny) * hold
                    nInv = 1f / sqrt(nx * nx + ny * ny).coerceAtLeast(1e-6f)
                    nx *= nInv; ny *= nInv
                }
                if (tHold > 0f) {
                    // Stretched smooth round the item: the folds mostly flatten.
                    bx += (tR * ct - bx) * tHold
                    by += (tR * stt - by) * tHold
                    ruga *= 1f - 0.6f * tHold
                    nx += (ct - nx) * tHold
                    ny += (stt - ny) * tHold
                    nInv = 1f / sqrt(nx * nx + ny * ny).coerceAtLeast(1e-6f)
                    nx *= nInv; ny *= nInv
                }
                val off = rugaDepth * ruga + gBulge * gW
                val lx = bx - nx * off
                val ly = by - ny * off
                var x = cx + lx
                var y = ay + e2y * ly
                var z = az + e2z * ly
                val m = c * 7
                if (follow > 0f) {
                    x += (canalMouth[m] - x) * follow
                    y += (canalMouth[m + 1] + dy * along - y) * follow
                    z += (canalMouth[m + 2] + dz * along - z) * follow
                    if (hold > 0f) {
                        // Easing into the mouth must not pull the wall in over the blades.
                        val sx = wall[0] * hold
                        val sy = wall[1] * hold
                        if (abs(sx) > abs(x - cx) && sx * (x - cx) >= 0f) x = cx + sx
                        val fy = (y - ay) * e2y + (z - az) * e2z
                        if ((stt > 0f && sy > fy) || (stt < 0f && sy < fy)) {
                            y += e2y * (sy - fy)
                            z += e2z * (sy - fy)
                        }
                    }
                    if (tHold > 0f) {
                        // Nor in over the vibrator or tampon.
                        val fx = x - cx
                        val fy = (y - ay) * e2y + (z - az) * e2z
                        val fr = sqrt(fx * fx + fy * fy)
                        val minR = tR * tHold
                        if (fr < minR && fr > 1e-6f) {
                            val k = minR / fr
                            x = cx + fx * k
                            y += e2y * fy * (k - 1f)
                            z += e2z * fy * (k - 1f)
                        }
                    }
                }
                if (j == CANAL_TUBE_RINGS) {
                    lastHalfW = max(lastHalfW, abs(lx))
                    lastTop = max(lastTop, ly)
                    lastBot = min(lastBot, ly)
                }
                val i = (row * CANAL_COLS + c) * st
                data[i] = x; data[i + 1] = y; data[i + 2] = z
                // Mucosa all the way in, unpigmented: pink-red walls darkening only with depth.
                data[i + 6] = canalMouth[m + 6] + (1f - canalMouth[m + 6]) * taper
                data[i + 7] = canalMouth[m + 3] + (0.9f - canalMouth[m + 3]) * taper - 0.30f * gW
                data[i + 8] = aoDeep + (canalMouth[m + 4] - aoDeep) * aoHere
                data[i + 9] = canalMouth[m + 5] * (1f - taper) + CANAL_PIGMENT * taper + 0.16f * gW
            }
        }

        // The vault: the end of the tube closes in a dome around the cervix, a rounded knob reaching back toward
        // the opening with a small dimple (the os) at its centre.
        val endY = cy + dy * canalLen
        val endZ = z0 + dz * canalLen
        val lastTube = 1 + CANAL_TUBE_RINGS
        if (spec) {
            // Held open by the speculum: the vault spreads to the blades' reach, and the cervix sits in it at its
            // real size, a smooth rounded knob about 2.5 cm across with the os at its centre.
            // The fornices round out past the blades' edges around the cervix.
            val vHalfW = max(deepX * 1.25f, lastHalfW * 1.35f)
            val vHalfH = max(deepY * 1.35f, (lastTop - lastBot) * 0.5f)
            val vOff = (lastTop + lastBot) * 0.5f
            val rc = min(CERVIX_RADIUS, 0.75f * min(vHalfW, vHalfH))
            val ks = rc / CERVIX_RADIUS
            for (k in 1..CANAL_VAULT_RINGS) {
                val u = k.toFloat() / CANAL_VAULT_RINGS
                val rx: Float
                val ry: Float
                val h: Float
                var ao = aoDeep
                when {
                    u <= 0.4f -> {
                        val w = smoothStep(0f, 1f, u / 0.4f)
                        rx = vHalfW + (rc * 1.2f - vHalfW) * w
                        ry = vHalfH + (rc * 1.2f - vHalfH) * w
                        h = 0.06f * ks * sin(u / 0.4f * 0.5f * PI.toFloat())
                    }
                    u <= 0.6f -> {
                        val w = smoothStep(0f, 1f, (u - 0.4f) / 0.2f)
                        rx = rc * (1.2f - 0.2f * w)
                        ry = rx
                        h = (0.06f - 0.09f * w) * ks
                        ao = aoDeep + 0.10f * w
                    }
                    else -> {
                        val w = (u - 0.6f) / 0.4f
                        rx = rc * sqrt(max(0f, 1f - w * w)) * (1f - 0.15f * w)
                        ry = rx
                        h = (-0.03f - 0.012f * (1f - (1f - w) * (1f - w)) + 0.014f * smoothStep(0.8f, 1f, w)) * ks
                        ao = aoDeep + 0.16f - 0.22f * smoothStep(0.82f, 1f, w)
                    }
                }
                val row = lastTube + k
                for (c in 0 until seg) {
                    val th = c * dTheta
                    val ly = vOff + ry * sin(th)
                    val i = (row * CANAL_COLS + c) * st
                    data[i] = cx + rx * cos(th)
                    data[i + 1] = endY + dy * h + e2y * ly
                    data[i + 2] = endZ + dz * h + e2z * ly
                    data[i + 6] = 1f
                    data[i + 7] = 0.92f
                    data[i + 8] = ao
                    data[i + 9] = CANAL_PIGMENT * (if (u > 0.5f) 0.6f else 1f)
                }
            }
        } else {
            val wx1 = deepX * 1.25f
            val wy1 = deepY * 1.35f
            val capY = max(wy1, 0.55f * wx1)
            for (k in 1..CANAL_VAULT_RINGS) {
                val u = k.toFloat() / CANAL_VAULT_RINGS
                val row = lastTube + k
                val f = 1f - u
                val wyc = wy1 + (capY - wy1) * smoothStep(0f, 0.25f, u)
                val h = 0.05f * (1f - f * f) - 0.065f * smoothStep(0.30f, 0.70f, u) + 0.008f * smoothStep(0.88f, 1f, u)
                for (c in 0 until seg) {
                    val th = c * dTheta
                    val ly = wyc * f * sin(th)
                    val i = (row * CANAL_COLS + c) * st
                    data[i] = cx + wx1 * f * cos(th)
                    data[i + 1] = endY + dy * h + e2y * ly
                    data[i + 2] = endZ + dz * h + e2z * ly
                    data[i + 6] = 1f
                    data[i + 7] = 0.9f
                    data[i + 8] = aoDeep + 0.10f * smoothStep(0.35f, 0.8f, u)
                    data[i + 9] = CANAL_PIGMENT
                }
            }
        }
        computeCanalNormals(data)
        for (row in 0 until 2 + CANAL_TUBE_RINGS) {
            val sp = (row - 1).coerceAtLeast(0).toFloat() / CANAL_TUBE_RINGS
            val follow = 1f - smoothStep(0f, 0.2f, sp)
            if (follow <= 0f) break
            for (c in 0..seg) {
                val i = (row * CANAL_COLS + c) * st
                val n = (c % seg) * 3
                val nx = data[i + 3] + (canalMouthN[n] - data[i + 3]) * follow
                val ny = data[i + 4] + (canalMouthN[n + 1] - data[i + 4]) * follow
                val nz = data[i + 5] + (canalMouthN[n + 2] - data[i + 5]) * follow
                val nInv = 1f / sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f)
                data[i + 3] = nx * nInv; data[i + 4] = ny * nInv; data[i + 5] = nz * nInv
            }
        }
        vaginalCanalMesh.commitVertices()
        vaginalCanalCut[0] = ex
        vaginalCanalCut[1] = ey
        vaginalCanalCut[2] = cx
        vaginalCanalCut[3] = zMax + CANAL_SURFACE_GAP + 0.004f
    }

    /** Grid normals for the canal (wrapping around the ring), then the seam column copied from the first. */
    private fun computeCanalNormals(data: FloatArray) {
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val seg = CANAL_SEGMENTS
        for (r in 0 until CANAL_ROWS) {
            val rd = max(r - 1, 0)
            val ru = min(r + 1, CANAL_ROWS - 1)
            for (c in 0 until seg) {
                val iL = (r * CANAL_COLS + (c + seg - 1) % seg) * st
                val iR = (r * CANAL_COLS + (c + 1) % seg) * st
                val iD = (rd * CANAL_COLS + c) * st
                val iU = (ru * CANAL_COLS + c) * st
                val ux = data[iR] - data[iL]
                val uy = data[iR + 1] - data[iL + 1]
                val uz = data[iR + 2] - data[iL + 2]
                val vx = data[iU] - data[iD]
                val vy = data[iU + 1] - data[iD + 1]
                val vz = data[iU + 2] - data[iD + 2]
                var nx = uy * vz - uz * vy
                var ny = uz * vx - ux * vz
                var nz = ux * vy - uy * vx
                val len = sqrt(nx * nx + ny * ny + nz * nz)
                val i = (r * CANAL_COLS + c) * st
                if (len > 1e-10f) {
                    nx /= len; ny /= len; nz /= len
                } else {
                    val prev = (rd * CANAL_COLS + c) * st
                    nx = data[prev + 3]; ny = data[prev + 4]; nz = data[prev + 5]
                }
                data[i + 3] = nx; data[i + 4] = ny; data[i + 5] = nz
            }
            System.arraycopy(data, r * CANAL_COLS * st, data, (r * CANAL_COLS + seg) * st, st)
        }
    }

    // -------------------------------------------------------------------------
    // 2. SNUGLY TUCKED PEARL 3D CLITORAL GLANS (EXACT ANALYTIC NORMALS)
    // -------------------------------------------------------------------------
    // Experimental vulva: a smaller glans set deeper, so the hood can come down over its upper part and only
    // the tip shows at rest; retraction lifts the hood and the glans swells forward a little.
    private fun glansCenterYFor(s: VulvaDeformationState) = if (s.vulvaRealism.hoodedClitoris) 0.265f else 0.254f
    private fun glansSinkFor(s: VulvaDeformationState) = if (s.vulvaRealism.hoodedClitoris) 0.018f - 0.007f * s.hoodRetract else 0.008f
    private fun glansRxFor(s: VulvaDeformationState) =
        if (s.vulvaRealism.hoodedClitoris) 0.0312f + s.hoodRetract * 0.006f else 0.034f + s.hoodRetract * 0.004f
    private fun glansRyFor(s: VulvaDeformationState) =
        if (s.vulvaRealism.hoodedClitoris) 0.0348f + s.hoodRetract * 0.0084f else 0.045f + s.hoodRetract * 0.005f
    private fun glansRzFor(s: VulvaDeformationState) = if (s.vulvaRealism.hoodedClitoris) 0.036f + s.hoodRetract * 0.0048f else 0.042f
    /** Extra inward (downward) reach of the hood's free edge at the apex, fading as the hood retracts. */
    private fun hoodDropFor(s: VulvaDeformationState) = if (s.vulvaRealism.hoodedClitoris) 0.020f * (1f - s.hoodRetract) else 0f

    private fun updateClitoralGlans(s: VulvaDeformationState, includeLithotomy: Boolean) {
        val data = glansMesh.vertexData
        val centerY = glansCenterYFor(s)
        // Anchored directly onto the exact recessed upper vestibule floor so there is ZERO gap!
        val floorZ = sampleBodySurfaceZ(0f, centerY, s, includeLithotomy)
        val baseZ = floorZ - glansSinkFor(s)
        // v38.0 -> v48.0 HR-linked clitoral glans engorgement: scales smoothly with live HR
        // (0% at 66 BPM -> 27% at 136 BPM -> 50% peak during main event); sentinel -1f preserves legacy 27% fallback.
        val engorgement = resolveClitoralEngorgement(s)
        val glansSwell = (engorgement / 0.27f).coerceIn(0f, 1f)
        val swellScale = 1f + engorgement
        val rx = glansRxFor(s) * swellScale
        val ry = glansRyFor(s) * swellScale
        val rz = glansRzFor(s) * swellScale

        val hoodArchRimY = if (s.vulvaRealism.hoodedClitoris) {
            0.292f + s.hoodRetract * 0.088f - 0.020f - hoodDropFor(s) // the hood's free edge
        } else 0.268f + s.hoodRetract * 0.095f
        // The floor sample above already carries the rub dent at the glans centre; the pads press the rest in.
        val rubP = syncDetailFrameParams(s)
        val rubCentre = if (rubP.rubW > 1e-5f) rubContactDz(0f, centerY, rubP) else 0f
        val naturalHood = s.vulvaRealism.naturalHood
        val seamTrans = s.vulvaRealism.seamlessTransitions
        val hoodShadowStrength = (if (naturalHood) 0.80f else if (s.vulvaRealism.hoodedClitoris) 0.70f else 0.58f) * (1f - s.hoodRetract * 0.82f)
        // Experimental (natural hood): a satin, deeper-rose glans instead of a glassy pearl.
        val glansWetness = (if (naturalHood) 0.50f + 0.14f * glansSwell else 0.94f + 0.06f * glansSwell).coerceIn(0f, 1f)
        val glansPigment = (if (naturalHood) 0.24f + 0.08f * glansSwell else 0.12f + 0.08f * glansSwell).coerceIn(0f, 1f)

        for (r in 0 until glansRows) {
            val v = r.toFloat() / (glansRows - 1)
            val theta = v * (PI.toFloat() * 0.60f)
            val sinT = sin(theta)
            val cosT = cos(theta)
            val coronaRim = 1f + 0.042f * exp(-((v - 0.72f) / 0.15f).let { it * it })
            val z = baseZ + rz * cosT
            val nzBase = cosT / rz
            val basalAo = if (seamTrans && v > 0.68f) 1f - 0.22f * smoothStep(0.68f, 0.98f, v) else 1f
            val rowWetness = if (seamTrans && v > 0.70f) (glansWetness - 0.10f * smoothStep(0.70f, 1.0f, v)).coerceIn(0.20f, 1f) else glansWetness

            for (c in 0 until glansCols) {
                val cosP = glansCosPhi[c]
                val sinP = glansSinPhi[c]

                val taper = 1f - 0.14f * max(0f, -sinP) * sinT
                val x = rx * sinT * cosP * taper * coronaRim
                val y = centerY + ry * sinT * sinP * coronaRim

                // Exact smooth analytic outward ellipsoid normal (N = (0, 0, +1) at apex — zero center dot!)
                var nx = (sinT * cosP) / rx
                var ny = (sinT * sinP) / ry
                var nz = nzBase
                val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f)
                nx /= nLen
                ny /= nLen
                nz /= nLen

                // Soft shadow cast by the tight continuous hood arch above (lifts cleanly as arch rolls back!)
                val underHood = smoothStep(hoodArchRimY - 0.024f, hoodArchRimY + 0.028f, y)
                val ao = ((1f - underHood * hoodShadowStrength) * basalAo).coerceIn(0.32f, 1f)

                val idx = (r * glansCols + c) * DynamicGlMesh.FLOATS_PER_VERTEX
                data[idx] = x
                data[idx + 1] = y
                data[idx + 2] = if (rubP.rubW > 1e-5f) z + rubContactDz(x, y, rubP) - rubCentre else z
                data[idx + 3] = nx
                data[idx + 4] = ny
                data[idx + 5] = nz
                data[idx + 6] = 1.0f // pure glistening mucosa
                data[idx + 7] = rowWetness // lustrous pearl highlight
                data[idx + 8] = ao
                data[idx + 9] = glansPigment
            }
        }

        glansMesh.commitVertices()
    }

    // -------------------------------------------------------------------------
    // 3. SINGLE CONTINUOUS LABIA MINORA + CLITORAL HOOD ARCH MANIFOLD
    //    s = -1.0 (left posterior fourchette) -> 0.0 (clitoral hood gothic arch)
    //    -> +1.0 (right posterior fourchette), anchored 100% flush to body Z!
    // -------------------------------------------------------------------------
    /**
     * Experimental vulva: replaces the pointed top of the arch with a rounded cowl. Each side's rows within
     * [HOOD_ROUND_S] of the apex follow a quarter ellipse that meets the original curve at the join row, blended
     * so the tangent there is the original one. The pointed apex fanned its cross-sections into a thin spike.
     */
    private fun roundHoodApex(cx: FloatArray, cy: FloatArray, apexY: Float) {
        val mid = (archRows - 1) / 2f
        val joinOff = (HOOD_ROUND_S * mid).toInt()
        for (side in intArrayOf(-1, 1)) {
            val rJoin = (mid + side * joinOff).roundToInt().coerceIn(0, archRows - 1)
            val joinS = abs(rJoin - mid) / mid
            val a = abs(cx[rJoin])
            val b = apexY - cy[rJoin]
            var r = rJoin - side
            while (if (side < 0) r <= mid else r >= mid) {
                val absS = abs(r - mid) / mid
                val t = (absS / joinS).coerceIn(0f, 1f)
                val alpha = t * (PI.toFloat() * 0.5f)
                val w = 1f - smoothStep(0.55f, 1.0f, t)
                val rx = side * a * sin(alpha)
                val ry = apexY - b * (1f - cos(alpha))
                cx[r] = cx[r] + (rx - cx[r]) * w
                cy[r] = cy[r] + (ry - cy[r]) * w
                r -= side
            }
        }
    }

    /** Symmetric C2 cowl rounding across the hood apex with anchored Laplacian smoothing across the midline. */
    private fun roundHoodApexSmooth(cx: FloatArray, cy: FloatArray, apexY: Float) {
        val mid = (archRows - 1) * 0.5f
        val midLo = (archRows - 1) / 2
        val midHi = archRows / 2
        val jOff = (HOOD_SMOOTH_JOIN_S * mid).toInt()
        val rJoinL = (midLo - jOff).coerceAtLeast(1)
        val rJoinR = (midHi + jOff).coerceAtMost(archRows - 2)
        for (side in intArrayOf(-1, 1)) {
            val rJoin = if (side < 0) rJoinL else rJoinR
            val rStart = if (side < 0) midLo else midHi
            val joinS = abs(rJoin - mid) / mid
            val a = abs(cx[rJoin])
            val b = apexY - cy[rJoin]
            var r = rJoin - side
            while (if (side < 0) r <= rStart else r >= rStart) {
                val absS = abs(r - mid) / mid
                val t = (absS / joinS).coerceIn(0f, 1f)
                val alpha = t * (PI.toFloat() * 0.5f)
                val w = 1f - quinticStep(0.32f, 1.0f, t)
                val rx = side * a * sin(alpha)
                val ry = apexY - b * (1f - cos(alpha))
                cx[r] = cx[r] + (rx - cx[r]) * w
                cy[r] = cy[r] + (ry - cy[r]) * w
                r -= side
            }
        }
        val lo = (rJoinL - 6).coerceAtLeast(1)
        val hi = (rJoinR + 6).coerceAtMost(archRows - 2)
        val tmpX = archSmoothTmp
        val tmpY = archFwd
        repeat(4) {
            for (r in lo..hi) {
                tmpX[r] = 0.25f * cx[r - 1] + 0.50f * cx[r] + 0.25f * cx[r + 1]
                tmpY[r] = 0.25f * cy[r - 1] + 0.50f * cy[r] + 0.25f * cy[r + 1]
            }
            for (r in lo..hi) {
                val absS = abs(r - mid) / mid
                val smoothW = 1f - smoothStep(HOOD_SMOOTH_JOIN_S * 0.85f, HOOD_SMOOTH_JOIN_S + 0.05f, absS)
                cx[r] = cx[r] + (tmpX[r] - cx[r]) * smoothW
                val cySmoothed = cy[r] + (tmpY[r] - cy[r]) * smoothW
                val apexPin = exp(-(absS / 0.025f).let { it * it }) * 0.35f
                cy[r] = cySmoothed + (apexY - cySmoothed) * apexPin
            }
        }
    }

    private fun buildArchCenterlineAndNormals(s: VulvaDeformationState, asymS: Float, foldS: Float) {
        val cx = archCx
        val cy = archCy
        val ox = archOx
        val oy = archOy
        val apexY = hoodApexYFor(s)
        val bottomY = -0.448f
        val ySpan = apexY - bottomY

        for (r in 0 until archRows) {
            val arcS = (r.toFloat() / (archRows - 1)) * 2f - 1f
            val absS = abs(arcS)
            val signS = if (arcS < 0f) -1f else 1f
            val isLeftCenter = arcS < 0f
            val innerOpenSide = if (isLeftCenter) s.leftInner else s.rightInner
            val outerOpenSide = if (isLeftCenter) s.leftOuter else s.rightOuter

            val hoodMask = exp(-(arcS / 0.17f).let { it * it })
            val cosArc = cos(absS * PI.toFloat())
            cy[r] = bottomY + ((cosArc + 1f) * 0.5f) * ySpan

            val sinArc = sin(absS * PI.toFloat()).coerceAtLeast(0f)
            val sideSpreadMask = smoothStep(0.08f, 0.36f, absS) * smoothStep(1.0f, 0.70f, absS)
            val archWidthAsym = if (asymS > 1e-5f) {
                asymS * (if (isLeftCenter) 0.0048f else -0.0036f) * smoothStep(0.10f, 0.42f, absS) * smoothStep(1.0f, 0.72f, absS)
            } else 0f
            val organicMeander = if (foldS > 1e-5f && absS > 0.02f) {
                val mPhase = if (isLeftCenter) 0.75f else 2.95f
                val mMask = smoothStep(0.12f, 0.34f, absS) * smoothStep(0.96f, 0.68f, absS)
                (0.0085f * sin(absS * 12.8f + mPhase) + 0.0048f * cos(absS * 23.4f - mPhase * 1.2f)) * mMask * foldS
            } else 0f
            val hoodWiden = if (s.vulvaRealism.hoodedClitoris) 0.022f * exp(-(arcS / 0.22f).let { it * it }) else 0f
            val baseHalfWidth = (0.036f + 0.036f * sinArc + hoodMask * s.hoodRetract * 0.016f + archWidthAsym + organicMeander + hoodWiden)
                .coerceAtLeast(0.022f)
            val dynamicSpread = (innerOpenSide * 0.145f + outerOpenSide * 0.058f) * sideSpreadMask
            cx[r] = signS * (sinArc * (baseHalfWidth + dynamicSpread) + (1f - sinArc) * 0.006f * smoothStep(0.75f, 1.0f, absS))
        }
        if (s.vulvaRealism.smoothClitoralHood) {
            roundHoodApexSmooth(cx, cy, apexY)
        } else if (s.vulvaRealism.hoodedClitoris) {
            roundHoodApex(cx, cy, apexY)
        }

        for (r in 0 until archRows) {
            val rPrev = max(0, r - 1)
            val rNext = min(archRows - 1, r + 1)
            var tx = cx[rNext] - cx[rPrev]
            var ty = cy[rNext] - cy[rPrev]
            val tLen = sqrt(tx * tx + ty * ty).coerceAtLeast(1e-5f)
            tx /= tLen
            ty /= tLen
            ox[r] = -ty
            oy[r] = tx
        }

        if (s.betaV2NonInvertingLabiaFold) {
            val theta = archTheta
            val mid = archRows / 2
            theta[mid] = atan2(oy[mid], ox[mid])
            val twoPi = (2.0 * PI).toFloat()
            val piF = PI.toFloat()
            for (r in mid + 1 until archRows) {
                var a = atan2(oy[r], ox[r])
                while (a - theta[r - 1] > piF) a -= twoPi
                while (a - theta[r - 1] < -piF) a += twoPi
                theta[r] = a
            }
            for (r in mid - 1 downTo 0) {
                var a = atan2(oy[r], ox[r])
                while (a - theta[r + 1] > piF) a -= twoPi
                while (a - theta[r + 1] < -piF) a += twoPi
                theta[r] = a
            }
            val fwd = archFwd
            val bwd = archBwd
            fwd[0] = theta[0]
            for (r in 1 until archRows) fwd[r] = min(fwd[r - 1], theta[r])
            bwd[archRows - 1] = theta[archRows - 1]
            for (r in archRows - 2 downTo 0) bwd[r] = max(bwd[r + 1], theta[r])
            for (r in 0 until archRows) theta[r] = (fwd[r] + bwd[r]) * 0.5f
            val smoothTmp = archSmoothTmp
            repeat(2) {
                smoothTmp[0] = theta[0]
                smoothTmp[archRows - 1] = theta[archRows - 1]
                for (r in 1 until archRows - 1) {
                    smoothTmp[r] = 0.25f * theta[r - 1] + 0.50f * theta[r] + 0.25f * theta[r + 1]
                }
                smoothTmp.copyInto(theta)
            }
            if (s.vulvaRealism.smoothClitoralHood) {
                val midF = (archRows - 1) * 0.5f
                repeat(4) {
                    smoothTmp[0] = theta[0]
                    smoothTmp[archRows - 1] = theta[archRows - 1]
                    for (r in 1 until archRows - 1) {
                        smoothTmp[r] = 0.25f * theta[r - 1] + 0.50f * theta[r] + 0.25f * theta[r + 1]
                    }
                    for (r in 1 until archRows - 1) {
                        val absS = abs(r - midF) / midF
                        if (absS < 0.32f) {
                            val w = 1f - smoothStep(0.22f, 0.32f, absS)
                            theta[r] = theta[r] + (smoothTmp[r] - theta[r]) * w
                        }
                    }
                }
            }
            for (r in 0 until archRows) {
                ox[r] = cos(theta[r])
                oy[r] = sin(theta[r])
            }
        }
    }

    private fun updateContinuousLabiaHoodArch(s: VulvaDeformationState, includeLithotomy: Boolean) {
        syncDetailFrameParams(s)
        val data = labiaHoodArchMesh.vertexData
        val cx = archCx
        val cy = archCy
        val ox = archOx
        val oy = archOy
        val apexY = hoodApexYFor(s)

        val contS = if (s.betaV3OrganicContinuity) s.betaV3ContinuityStrength.coerceIn(0f, 1f) * 3.0f else 0f
        val asymS = if (s.betaV3AnatomicalAsymmetry) s.betaV3AsymmetryStrength.coerceIn(0f, 1f) * 3.0f else 0f
        val surfS = if (s.betaV3RegionalSurfaceDetail) s.betaV3SurfaceStrength.coerceIn(0f, 1f) * 3.0f else 0f
        val blendS = if (s.betaV3LabialVestibuleBlend) s.betaV3LabialBlendStrength.coerceIn(0f, 1f) else 0f
        val foldS = if (s.betaV3IntricateLabiaFolds) s.betaV3LabiaFoldsStrength.coerceIn(0f, 1f) else 0f
        val medRootS = if (s.betaV3MedialRootContinuity) s.betaV3MedialRootStrength.coerceIn(0f, 1f) else 0f
        val hoodMonsS = if (s.betaV3HoodMonsBlend) s.betaV3HoodMonsStrength.coerceIn(0f, 1f) else 0f
        val hoodMonsUpperS = if (s.betaV3HoodMonsUpperBlend) s.betaV3HoodMonsUpperStrength.coerceIn(0f, 1f) else 0f

        buildArchCenterlineAndNormals(s, asymS, foldS)

        val realism = s.vulvaRealism
        val hoodV = realism.hoodedClitoris
        val tissueV = realism.lifelikeTissue
        val spreadV = realism.spreadKeepsAnatomy
        val smoothV = realism.smoothInnerLabia
        val ruffleV = realism.ruffledEdges
        val smoothHood = realism.smoothClitoralHood
        val fleshy = realism.fleshyLabialContours
        val seamTrans = realism.seamlessTransitions
        // Follow-through and swelling: aroused labia fill with blood, thicken and darken a little.
        val labiaSwell = if (realism.followThrough) (resolveClitoralEngorgement(s) / 0.5f).coerceIn(0f, 1f) else 0f
        val glansCenterY = glansCenterYFor(s)
        val glansBaseZ = if (s.betaV2NonInvertingLabiaFold || hoodV) sampleBodySurfaceZ(0f, glansCenterY, s, includeLithotomy) - glansSinkFor(s) else 0f
        // Experimental: clear the swollen glans too, so it never pokes through the hood at peak arousal.
        val glansSwellScale = if (hoodV) 1f + resolveClitoralEngorgement(s) else 1f
        val glansRx = glansRxFor(s) * glansSwellScale
        val glansRy = glansRyFor(s) * glansSwellScale
        val glansRz = glansRzFor(s) * glansSwellScale
        val hoodDrop = hoodDropFor(s)
        val activeLut = resolveAnteriorLut(s)

        if (lastArchHeightFracAsymS != asymS) {
            val leftThickPow = (0.74 - asymS * 0.04).coerceAtLeast(0.56)
            val rightThickPow = (0.83 + asymS * 0.04).coerceAtMost(1.02)
            val leftFleshyPow = (0.82 - asymS * 0.025).coerceAtLeast(0.72)
            val rightFleshyPow = (0.88 + asymS * 0.025).coerceAtMost(0.96)
            for (c in 0 until archCols) {
                val u = archU[c]
                archHeightFracL[c] = if (u <= 0.37f) {
                    Math.pow(archSCurveL[c].coerceAtLeast(0f).toDouble(), leftThickPow).toFloat()
                } else {
                    Math.pow(cos(((u - 0.37f) / (1f - 0.37f)) * (PI.toFloat() * 0.5f)).coerceAtLeast(0f).toDouble(), 2.65).toFloat()
                }
                archHeightFracR[c] = if (u <= 0.35f) {
                    Math.pow(archSCurveR[c].coerceAtLeast(0f).toDouble(), rightThickPow).toFloat()
                } else {
                    Math.pow(cos(((u - 0.35f) / (1f - 0.35f)) * (PI.toFloat() * 0.5f)).coerceAtLeast(0f).toDouble(), 2.65).toFloat()
                }
                // Experimental: both inner faces follow the plain S-curve (exponent 1) instead of shooting up from the
                // root; the left's 0.74 exponent made its inner face a sheer wall.
                archHeightFracExpL[c] = if (u <= 0.37f) archSCurveL[c].coerceAtLeast(0f) else archHeightFracL[c]
                archHeightFracExpR[c] = if (u <= 0.35f) archSCurveR[c].coerceAtLeast(0f) else archHeightFracR[c]
                archHeightFracFleshyL[c] = if (u <= 0.37f) {
                    Math.pow(archSCurveL[c].coerceAtLeast(0f).toDouble(), leftFleshyPow).toFloat()
                } else {
                    Math.pow(cos(((u - 0.37f) / (1f - 0.37f)) * (PI.toFloat() * 0.5f)).coerceAtLeast(0f).toDouble(), 1.78).toFloat()
                }
                archHeightFracFleshyR[c] = if (u <= 0.35f) {
                    Math.pow(archSCurveR[c].coerceAtLeast(0f).toDouble(), rightFleshyPow).toFloat()
                } else {
                    Math.pow(cos(((u - 0.35f) / (1f - 0.35f)) * (PI.toFloat() * 0.5f)).coerceAtLeast(0f).toDouble(), 1.78).toFloat()
                }
                archHeightFracSmoothFleshyL[c] = if (u <= 0.37f) archSCurveL[c].coerceAtLeast(0f) else archHeightFracFleshyL[c]
                archHeightFracSmoothFleshyR[c] = if (u <= 0.35f) archSCurveR[c].coerceAtLeast(0f) else archHeightFracFleshyR[c]
            }
            lastArchHeightFracAsymS = asymS
        }

        val heightArrL = when {
            smoothV && fleshy -> archHeightFracSmoothFleshyL
            smoothV -> archHeightFracExpL
            fleshy -> archHeightFracFleshyL
            else -> archHeightFracL
        }
        val heightArrR = when {
            smoothV && fleshy -> archHeightFracSmoothFleshyR
            smoothV -> archHeightFracExpR
            fleshy -> archHeightFracFleshyR
            else -> archHeightFracR
        }

        val rootShadowEase = max(blendS, medRootS * 0.88f)
        val hasSoftArchEdge = s.betaSoftArchEdge
        val nonInv = s.betaV2NonInvertingLabiaFold
        val hoodCrestBoost = if (s.betaV2BalancedUpperVulvaDepthWithCrest) 0.014f else 0f
        val detailParams = detailFrameParams
        val seamBStart2 = BlossomSdfBodyBuilder.SEAM_B_MAT_FEATHER_START * BlossomSdfBodyBuilder.SEAM_B_MAT_FEATHER_START
        for (k in 0 until workerCount) workerScratches[k].alphaChanged = false

        BlossomParallelWorkers.parallelFor(archRows, minChunk = 24) { workerIdx, startRow, endRow ->
            val ws = workerScratches[workerIdx.coerceIn(0, workerCount - 1)]
            val localDetailSample = ws.detailSample
            val localDetailWork = ws.detailWork
            val localPullScratch = ws.pullScratch
            val lutMatScratch = ws.lutMatScratch
            var localAlphaChanged = false
            for (r in startRow until endRow) {
            val arcS = (r.toFloat() / (archRows - 1)) * 2f - 1f
            val absS = abs(arcS)
            val isLeft = arcS < 0f
            val sideMix = if (smoothHood) smoothStep(-0.18f, 0.18f, arcS) else if (isLeft) 0f else 1f
            val blendMid = smoothHood && sideMix > 0f && sideMix < 1f
            val innerOpen = if (isLeft) s.leftInner else s.rightInner
            val outerOpen = if (isLeft) s.leftOuter else s.rightOuter

            val hoodMask = exp(-(arcS / 0.175f).let { it * it })
            val labiaMask = 1f - hoodMask
            val hoodToneMask = if (seamTrans) exp(-(arcS / 0.24f).let { it * it }) else hoodMask
            val fourchetteEnd = if (isLeft) (0.52f - asymS * 0.045f).coerceAtLeast(0.36f) else (0.59f + asymS * 0.040f).coerceAtMost(0.76f)
            val fourchetteTaper = smoothStep(1.0f, fourchetteEnd, absS)
            val labiaMidArch = sin(absS * PI.toFloat()).coerceIn(0f, 1f) * fourchetteTaper
            val lobePeakS = if (isLeft) (0.34f - asymS * 0.035f).coerceAtLeast(0.22f) else (0.40f + asymS * 0.035f).coerceAtMost(0.54f)
            val upperLobeFullness = 0.78f + (0.33f + (if (isLeft) 0.045f else -0.035f) * asymS).coerceIn(0.16f, 0.54f) *
                exp(-((absS - lobePeakS) / 0.22f).let { it * it })

            val wrinkleTension = (1f - innerOpen * 0.40f).coerceIn(0.42f, 1f)
            val asymPhase = if (isLeft) 0.62f else 2.84f
            val sideHeightL = when {
                smoothV -> (1.0f + asymS * 0.03f).coerceAtMost(1.15f)
                fleshy -> (1.040f + asymS * 0.055f).coerceAtMost(1.24f)
                else -> (1.055f + asymS * 0.075f).coerceAtMost(1.32f)
            }
            val sideHeightR = when {
                smoothV -> (1.0f - asymS * 0.03f).coerceAtLeast(0.85f)
                fleshy -> (0.975f - asymS * 0.042f).coerceAtLeast(0.84f)
                else -> (0.945f - asymS * 0.065f).coerceAtLeast(0.70f)
            }
            val sideHeightAsym = if (blendMid) sideHeightL + (sideHeightR - sideHeightL) * sideMix else if (isLeft) sideHeightL else sideHeightR

            val phaseWarp = 0.55f * sin(absS * 7.3f + asymPhase * 0.8f)
            val extraScallop = if (foldS > 1e-5f) {
                val fPhase = if (isLeft) 1.15f else 3.72f
                (0.0115f * sin(absS * 19.3f + fPhase + 0.7f * cos(absS * 8.1f)) +
                    0.0072f * cos(absS * 34.8f - fPhase * 1.3f) +
                    0.0044f * sin(absS * 57.5f + fPhase * 0.9f)) * labiaMidArch * labiaMask * foldS
            } else 0f
            val labiaLobes = (0.019f * sin(absS * 11.3f + asymPhase + phaseWarp) +
                0.012f * cos(absS * 21.7f - asymPhase * 1.18f - phaseWarp * 0.7f) +
                0.0068f * sin(absS * 37.4f + asymPhase * 1.52f + phaseWarp * 1.1f) * wrinkleTension +
                0.0032f * cos(absS * 61.9f - asymPhase * 0.85f) * wrinkleTension) * labiaMidArch * labiaMask + extraScallop

            val hoodCrestHeight = (0.042f + hoodCrestBoost + 0.009f * s.hoodRetract) * hoodMask
            val labiaCrestHeightBase0 = (0.055f + 0.020f * innerOpen) * (0.28f + 0.72f * labiaMidArch) * upperLobeFullness * sideHeightAsym +
                labiaLobes * (0.72f + surfS * 0.14f)
            // Experimental: spread inner labia are pulled taut and stand up as a distinct fold.
            val labiaCrestHeightBase = labiaCrestHeightBase0 * (if (spreadV) 1f + 0.60f * innerOpen else 1f) * (1f + 0.22f * labiaSwell)
            val labiaCrestFloor = if (asymS > 1e-5f || surfS > 1e-5f || foldS > 1e-5f) 0.016f * (0.28f + 0.72f * labiaMidArch) else Float.NEGATIVE_INFINITY
            val totalHeight = (hoodCrestHeight + max(labiaCrestHeightBase, labiaCrestFloor) * labiaMask * fourchetteTaper).coerceAtLeast(0.001f)

            val crestOutwardShift = (0.026f + innerOpen * 0.058f + outerOpen * 0.024f) * labiaMidArch * labiaMask -
                (0.024f - s.hoodRetract * 0.036f) * hoodMask
            val crestWaveGain = (1f + asymS * (if (isLeft) 0.18f else -0.10f)).coerceIn(0.62f, 1.60f) * (1f + foldS * 0.58f)
            val crestWave = (0.0125f * sin(absS * 17.6f + asymPhase + phaseWarp * 1.15f) +
                0.0068f * cos(absS * 33.4f - asymPhase * 1.1f) +
                0.0030f * sin(absS * 58.7f + asymPhase * 1.65f)) * labiaMidArch * labiaMask * wrinkleTension * crestWaveGain

            val foldShift = 1.45f * sin(absS * 9.4f + asymPhase) + 0.65f * cos(absS * 16.2f - asymPhase)
            // Experimental (natural hood): a broad rounded dome over the glans instead of a narrow ridge that tents it.
            val hoodRidgeW = if (realism.naturalHood) 0.17f else 0.085f
            val hoodRidgeGain = if (realism.naturalHood) 0.8f else 1f
            val hoodDorsalArcGain = if (hoodMask > 1e-5f) (0.0085f + surfS * 0.0022f) * hoodRidgeGain * exp(-((arcS / hoodRidgeW).let { it * it })) * hoodMask else 0f
            val rimOrgL = 0.86f + 0.14f * sin(absS * 14.2f + 0.62f)
            val rimOrgR = 0.86f + 0.14f * sin(absS * 14.2f + 2.84f)
            val rimOrganicMod = if (blendMid) rimOrgL + (rimOrgR - rimOrgL) * sideMix else if (isLeft) rimOrgL else rimOrgR
            val crestU = if (smoothHood) 0.37f - 0.02f * sideMix else if (isLeft) 0.37f else 0.35f
            val hoodRollRow = if (smoothHood) {
                (if (realism.naturalHood) 0.0095f else 0.0055f) * hoodMask * (1f - 0.6f * s.hoodRetract)
            } else if (realism.naturalHood) {
                0.0090f * hoodMask * (1f - 0.6f * s.hoodRetract)
            } else 0f
            // Experimental free-edge detail: an uneven, ruffled edge (one slow lobe plus faster ripples, each side
            // with its own phases), fine wrinkles running from the edge toward the base, a slightly rolled rim and a
            // faint crease on the outer face.
            val edgeDetailScale = if (ruffleV) RUFFLE_GAIN * labiaMidArch * labiaMask else 0f
            val edgePhase = if (isLeft) 0.7f else 3.9f
            val ruffleRow = if (edgeDetailScale > 1e-5f) {
                val rWarp = 0.9f * sin(absS * 6.1f + edgePhase)
                (EXP_EDGE_LOBE * sin(absS * 13.0f + (if (isLeft) 5.14f else 2.0f)) +
                    0.0032f * sin(absS * 41.0f + edgePhase + rWarp) +
                    0.0021f * sin(absS * 73.0f - edgePhase * 1.3f + rWarp * 0.6f) +
                    EXP_EDGE_CRINKLE * sin(absS * 118.0f + edgePhase * 2.2f)) * edgeDetailScale
            } else 0f
            val wrinklePhase = absS * 97.0f + edgePhase * 1.4f
            val outerCreaseRow = if (edgeDetailScale > 1e-5f) 0.0015f * (0.55f + 0.45f * sin(absS * 23.0f + edgePhase)) * edgeDetailScale else 0f
            val shoulderBase = if (smoothHood) 0.0122f - 0.0020f * sideMix else if (isLeft) 0.0122f else 0.0102f
            val fleshyShoulderScale = if (fleshy) 1.42f * (1f + 0.22f * innerOpen.coerceAtLeast(0f)) else 1f
            val rolledShoulderGain = shoulderBase * labiaMask * labiaMidArch * fleshyShoulderScale

            val medialBorderWave = if (foldS > 1e-5f) {
                val bPhase = if (isLeft) 0.92f else 3.38f
                val bWarp = 0.65f * sin(absS * 8.4f + bPhase)
                (0.0105f * sin(absS * 15.6f + bPhase + bWarp) +
                    0.0062f * cos(absS * 29.8f - bPhase * 1.15f) +
                    0.0032f * sin(absS * 51.2f + bPhase * 0.7f)) * labiaMidArch * labiaMask * foldS
            } else 0f
            val innerInsetWidth0 = (0.024f * labiaMidArch * labiaMask + 0.020f * hoodMask + medialBorderWave)
                .coerceAtLeast(0.010f * labiaMidArch * labiaMask + 0.018f * hoodMask)
            val fleshyMedialExtra = if (fleshy) 0.008f * labiaMidArch * labiaMask * (1f + 0.25f * innerOpen.coerceAtLeast(0f)) else 0f
            // Experimental: the inner face roots a little nearer its crest, out of the vestibule's steepest dip.
            val innerInsetWidth = (if (smoothV) innerInsetWidth0 * (1f + EXP_INNER_FACE_ROOT_WIDEN * labiaMask) else innerInsetWidth0) +
                fleshyMedialExtra + (if (hoodV) hoodDrop * hoodMask else 0f)
            val rawCrestPos = crestOutwardShift + crestWave
            val effectiveCrestPos0 = if (nonInv) max(rawCrestPos, -innerInsetWidth * 0.52f) else rawCrestPos
            // Experimental: the crest wave may not tuck the crest back toward the root (that stood the face up as a
            // wall); it still bows outward freely.
            val effectiveCrestPos = if (smoothV) max(effectiveCrestPos0, crestOutwardShift) else effectiveCrestPos0
            val wingTaper = if (fleshy) 0.48f + 0.52f * fourchetteTaper else 0.35f + 0.65f * fourchetteTaper
            val wingWidthExtra = if (fleshy) 0.012f * (0.4f + 0.6f * labiaMidArch) else 0f
            val baseOuterSkirtWidth = ((0.072f + 0.038f * labiaMidArch + wingWidthExtra) * wingTaper) * labiaMask +
                (0.132f - s.hoodRetract * 0.025f) * hoodMask
            val outerSkirtWidth = if (nonInv) {
                val dynamicCrestShift = (innerOpen * 0.058f + outerOpen * 0.024f) * labiaMidArch * labiaMask
                val nonFoldFloor = effectiveCrestPos + 1.145f * rolledShoulderGain + 0.026f * labiaMidArch * labiaMask + 0.004f * hoodMask + 0.002f
                max(baseOuterSkirtWidth + dynamicCrestShift, nonFoldFloor)
            } else baseOuterSkirtWidth
            val oxAbs = abs(ox[r])
            val maxNegLatX = if (nonInv && oxAbs > 1e-4f) (abs(cx[r]) * 0.82f) / oxAbs else Float.POSITIVE_INFINITY

            val heightFracArr = if (isLeft) heightArrL else heightArrR
            val sCurveArr = if (isLeft) archSCurveL else archSCurveR
            val easeArr = if (isLeft) archEaseL else archEaseR
            val shoulderArr = if (isLeft) archShoulderSinL else archShoulderSinR
            val rimArr = if (isLeft) archFreeEdgeRimL else archFreeEdgeRimR
            val seamStart = ((0.42f - 0.14f * hoodMask) - contS * 0.075f).coerceAtLeast(0.14f)
            val seamEnd = if (seamTrans && hasSoftArchEdge) {
                min(SEAM_E_ARCH_COLOR_BLEND_END, SEAM_E_ARCH_ALPHA_U_START)
            } else if (hasSoftArchEdge) SEAM_E_ARCH_COLOR_BLEND_END else 0.84f
            val tipBlend = 1f - fourchetteTaper
            val tipBlendScaled = if (hasSoftArchEdge) tipBlend else tipBlend * 0.90f
            val rawTipSink = -0.012f * tipBlend
            val tipSink = if (s.betaV2SeamOnlyPolyOffset) rawTipSink * smoothStep(0.32f, 0.0f, fourchetteTaper) else rawTipSink
            val tipGate = 1f - smoothStep(0.25f, 0.78f, fourchetteTaper)
            val rowBaseIdx = r * archCols
            val rowCx = cx[r]; val rowCy = cy[r]; val rowOx = ox[r]; val rowOy = oy[r]
            val tPhase = if (isLeft) 0.48f else 2.71f
            val tSin14 = 1.45f * sin(absS * 14.2f + tPhase)
            val tLobuleS = sin(absS * 24.5f + tPhase * 1.6f)
            val tLobuleWarp = 0.8f * sin(absS * 19f)
            val foldRowBase = absS * 44.5f + foldShift + asymPhase
            val rippleRowBase = absS * 83.0f - foldShift * 0.7f + asymPhase * 0.7f
            val rowLabiaScale = labiaMidArch * labiaMask * wrinkleTension
            val hoodRollGain = s.hoodRetract * hoodMask
            val invCrestU = 1f / crestU
            val alignedRootArr = if (isLeft) archAlignedRootU_L else archAlignedRootU_R
            val rowInnerTangleScale = if (foldS > 1e-5f) labiaMidArch * labiaMask * foldS else 0f
            val rowInnerBaseEnd = crestU * (0.68f + 0.30f * blendS)
            val rowInnerBaseScale = labiaMask * (0.94f * blendS)
            val rowAlignedRootScale = labiaMask * (0.92f * medRootS)
            val rowHoodDorsalScale = if (hoodMonsS > 1e-5f && hoodToneMask > 1e-5f) hoodToneMask * hoodMonsS else 0f
            val rowHoodUpperScale = if (hoodMonsUpperS > 1e-5f && hoodToneMask > 1e-5f) hoodToneMask * hoodMonsUpperS else 0f
            val rowRootShadowInnerMul = 1f - 0.86f * rootShadowEase * labiaMask
            val rowInnerRootAlphaScale = blendS * labiaMask
            val sinFoldRow = sin(foldRowBase)
            val cosFoldRow = cos(foldRowBase)
            val cosRippleRow = cos(rippleRowBase)
            val sinRippleRow = sin(rippleRowBase)
            val hasMedRoot = medRootS > 1e-5f
            val invMedRoot = 1f - medRootS
            val hasBlendS = blendS > 1e-5f
            val seamlessRoots = s.vulvaRealism.seamlessInnerLabia
            val hoodClears = (nonInv || hoodV || smoothHood) && hoodMask > 0.02f
            // Experimental: the hood drapes over a wider footprint with real thickness instead of a skin-thin film.
            val clearReach = if (hoodV) 1.30f else 1.14f
            val glansInvRx = if (hoodClears) 1f / (glansRx * clearReach) else 0f
            val glansInvRy = if (hoodClears) 1f / (glansRy * clearReach) else 0f
            val glansHoodSmooth = if (hoodClears) smoothStep(0.02f, 0.14f, hoodMask) else 0f

            for (c in 0 until archCols) {
                val u = archU[c]
                val heightFrac = if (blendMid) heightArrL[c] + (heightArrR[c] - heightArrL[c]) * sideMix else heightFracArr[c]
                val lateralOffset = if (blendMid) {
                    val latL = if (u <= 0.37f) {
                        (-innerInsetWidth) * (1f - u * (1f / 0.37f)) + effectiveCrestPos * archSCurveL[c]
                    } else {
                        val easeL = archEaseL[c]
                        effectiveCrestPos * (1f - easeL) + outerSkirtWidth * easeL + rolledShoulderGain * archShoulderSinL[c]
                    }
                    val latR = if (u <= 0.35f) {
                        (-innerInsetWidth) * (1f - u * (1f / 0.35f)) + effectiveCrestPos * archSCurveR[c]
                    } else {
                        val easeR = archEaseR[c]
                        effectiveCrestPos * (1f - easeR) + outerSkirtWidth * easeR + rolledShoulderGain * archShoulderSinR[c]
                    }
                    latL + (latR - latL) * sideMix
                } else if (u <= crestU) {
                    (-innerInsetWidth) * (1f - u * invCrestU) + effectiveCrestPos * sCurveArr[c]
                } else {
                    val ease = easeArr[c]
                    effectiveCrestPos * (1f - ease) + outerSkirtWidth * ease + rolledShoulderGain * shoulderArr[c]
                }

                // Exact trig addition identities: sin(A + B) and cos(A - B) using static u-column LUTs
                val radialFoldWave = sinFoldRow * archCosFoldU[c] + cosFoldRow * archSinFoldU[c]
                val fineRippleWave = cosRippleRow * archCosRippleU[c] + sinRippleRow * archSinRippleU[c]
                val labiaFold = (0.0052f * radialFoldWave + 0.0026f * fineRippleWave) * heightFrac * rowLabiaScale

                val innerTangleMask = if (rowInnerTangleScale > 1e-5f) archInnerTangleU[c] * rowInnerTangleScale else 0f
                var innerTangleWave = 0f
                val innerTangleZ = if (innerTangleMask > 1e-5f) {
                    val uWarp = u * 15.5f + tSin14
                    val sWarp = absS * 38.0f + 1.85f * fastCos(u * 12.8f - tPhase * 0.9f)
                    val ridge1 = fastSin(sWarp + uWarp * 1.15f + tPhase)
                    val ridge2 = fastCos(absS * 66.0f - u * 23.5f + 1.1f * fastSin(sWarp * 0.45f) - tPhase * 1.25f)
                    val lobule = tLobuleS * fastCos(u * 14.2f + tLobuleWarp)
                    val ridged = (1f - abs(ridge1)) * 0.55f + ridge2 * 0.30f + lobule * 0.35f - 0.12f
                    innerTangleWave = ridged
                    (0.0082f * (ridged + 0.56f).coerceAtLeast(0f) + 0.0030f * abs(ridge2)) * innerTangleMask * (0.28f + 0.72f * heightFrac)
                } else 0f

                val hoodRelief = if (hoodMask > 1e-5f) {
                    hoodDorsalArcGain * archDorsalRidgeExp[c] +
                        hoodRollGain * (0.0105f * archRollFold1Exp[c] + 0.0058f * archRollFold2Exp[c])
                } else 0f

                val lateralOffsetX = if (nonInv && lateralOffset < 0f && maxNegLatX.isFinite()) {
                    if (maxNegLatX > 1e-6f) (maxNegLatX * lateralOffset) / (maxNegLatX - lateralOffset) else 0f
                } else lateralOffset
                val px0 = rowCx + rowOx * lateralOffsetX
                val py0 = rowCy + rowOy * lateralOffset
                // Experimental local pull: the inner labia travel with the skin under the finger (same falloff as the
                // patch, so the ground sampled under the moved vertex is the skin that moved with it).
                var px = px0
                var py = py0
                if (detailParams.pullActive) {
                    labiaPullForward(px0, py0, detailParams, localPullScratch)
                    px = localPullScratch[0]
                    py = localPullScratch[1]
                }

                val seamBlend = smoothStep(seamStart, seamEnd, u)
                val innerBaseBlend = if (hasBlendS && u < crestU) {
                    (1f - smoothStep(0.0f, rowInnerBaseEnd, u)) * rowInnerBaseScale
                } else 0f
                val alignedRootVal = if (hasMedRoot) {
                    if (blendMid) archAlignedRootU_L[c] + (archAlignedRootU_R[c] - archAlignedRootU_L[c]) * sideMix else alignedRootArr[c]
                } else 0f
                val alignedRootBlend = alignedRootVal * rowAlignedRootScale
                val seamlessInnerMatBlend = if (seamTrans && u < 0.24f) (1f - smoothStep(0f, 0.24f, u)) * labiaMask else 0f
                val bodyLerp = max(max(seamBlend, tipBlendScaled), max(max(innerBaseBlend, alignedRootBlend), seamlessInnerMatBlend)).coerceIn(0f, 1f)
                val needGroundMat = bodyLerp > 1e-5f

                val groundMat = evaluateVulvaDetailDirect(
                    px, py, s, detailParams, localDetailSample,
                    computeMaterial = needGroundMat, work = localDetailWork, pullScratch = localPullScratch
                )
                val needLutMat = needGroundMat && hasSoftArchEdge && includeLithotomy
                val baseCurveZ = if (includeLithotomy) {
                    activeLut.sampleZAndMat(px, py, needLutMat, lutMatScratch)
                } else {
                    0.09f - 0.28f * px * px - 0.22f * max(0f, -py - 0.54f).let { it * it } -
                        0.12f * max(0f, py - 0.72f).let { it * it }
                }
                val groundZ = baseCurveZ + groundMat.dz
                archGroundZ[rowBaseIdx + c] = groundZ

                val innerTuck = if (hasMedRoot) {
                    archBaseInnerTuck[c] * invMedRoot + archMedInnerTuck[c] * medRootS
                } else archBaseInnerTuck[c]
                // Experimental: fill the hood's inner slope into a convex cowl whose free edge rolls over the glans,
                // instead of a ridge with a dark pit between it and the glans.
                val heightFracH = if (smoothHood) {
                    var h = heightFrac
                    if (hoodMask > 1e-4f) {
                        val uNorm = (u * invCrestU).coerceIn(0f, 1f)
                        if (uNorm < 1f) {
                            val cowlWeight = hoodMask * hoodMask * (1f - 0.68f * s.hoodRetract)
                            val cowlTarget = 0.84f * smoothStep(0f, 0.50f, uNorm)
                            val cowlMax = smoothMax(h, cowlTarget, 0.14f)
                            h += (cowlMax - h) * cowlWeight
                        }
                        if (u > crestU) {
                            val dome = if (blendMid) {
                                archHoodDorsalDomeL[c] + (archHoodDorsalDomeR[c] - archHoodDorsalDomeL[c]) * sideMix
                            } else if (isLeft) archHoodDorsalDomeL[c] else archHoodDorsalDomeR[c]
                            h += (dome - h) * (hoodMask * 0.65f * smoothStep(crestU, crestU + 0.12f, u))
                        }
                    }
                    h
                } else {
                    val hoodFill = if (hoodV && u < crestU && hoodMask > 0.05f) {
                        hoodMask * hoodMask * (1f - 0.7f * s.hoodRetract) * smoothStep(0f, 0.35f, u * invCrestU)
                    } else 0f
                    if (hoodFill > 0f) heightFrac + (max(heightFrac, 0.85f) - heightFrac) * hoodFill else heightFrac
                }
                val edgeDetailZ = if (edgeDetailScale > 1e-5f) {
                    val hf2 = heightFrac * heightFrac
                    val beadWeight = if (fleshy) {
                        if (blendMid) archRimBeadWideL[c] + (archRimBeadWideR[c] - archRimBeadWideL[c]) * sideMix
                        else if (isLeft) archRimBeadWideL[c] else archRimBeadWideR[c]
                    } else {
                        val rimD = (u - crestU) * (1f / 0.045f)
                        fastExpNeg(rimD * rimD)
                    }
                    val creaseD = (u - crestU - 0.22f) * (1f / 0.035f)
                    ruffleRow * hf2 +
                        0.0011f * edgeDetailScale * fastSin(wrinklePhase + u * 9.0f) * hf2 +
                        EXP_RIM_BEAD * edgeDetailScale * beadWeight -
                        outerCreaseRow * fastExpNeg(creaseD * creaseD)
                } else 0f
                val fleshyCushionZ = if (fleshy && labiaMask > 1e-4f) {
                    val crestC = if (blendMid) {
                        archCrestCushionL[c] + (archCrestCushionR[c] - archCrestCushionL[c]) * sideMix
                    } else if (isLeft) archCrestCushionL[c] else archCrestCushionR[c]
                    0.0042f * crestC * labiaMask * (0.38f + 0.62f * labiaMidArch) * (1f + 0.15f * labiaSwell)
                } else 0f
                // Experimental (natural hood): the hood's free edge is a rounded roll of skin with thickness, not a blade.
                val hoodRollZ = if (hoodRollRow > 1e-5f) {
                    val rd = (u - crestU) * (1f / (if (smoothHood) 0.115f else 0.085f))
                    hoodRollRow * fastExpNeg(rd * rd)
                } else 0f
                val hoodLipCurlZ = if (smoothHood && u < 0.08f && hoodMask > 1e-4f) {
                    -0.0038f * (1f - smoothStep(0f, 0.08f, u)) * hoodMask * (1f - 0.7f * s.hoodRetract)
                } else 0f
                var pz = groundZ + totalHeight * heightFracH + labiaFold + innerTangleZ + hoodRelief + innerTuck + archOuterTuck[c] + tipSink + edgeDetailZ + fleshyCushionZ + hoodRollZ + hoodLipCurlZ
                val rootSpan = if (fleshy) SEAMLESS_ROOT_U_FLESHY else SEAMLESS_ROOT_U
                if (seamlessRoots && u < rootSpan && labiaMask > 1e-5f) {
                    // Seamless inner labia: the inner face leaves the vestibule floor tangentially, a hair above it, instead
                    // of diving under the floor and rising steeply out of it as a see-through film.
                    val rawE = smoothStep(0f, rootSpan, u)
                    val e = if (fleshy) Math.pow(rawE.toDouble(), 0.78).toFloat() else rawE
                    val rootLift = if (seamTrans) 0.0008f + 0.0017f * smoothStep(0f, 0.08f, u) else SEAMLESS_ROOT_LIFT
                    val filleted = groundZ + rootLift + (pz - groundZ - rootLift) * e
                    pz += (filleted - pz) * labiaMask
                }

                if (glansHoodSmooth > 0f) {
                    val gU = px * glansInvRx
                    val gV = (py - glansCenterY) * glansInvRy
                    val gR2 = gU * gU + gV * gV
                    if (gR2 < 1.0f) {
                        if (smoothHood) {
                            val dome = (sqrt((1f - gR2).coerceAtLeast(0f) + 0.04f) - 0.2f) * 1.2198f
                            val edgeSoft = 1f - smoothStep(0.55f, 1.0f, gR2)
                            val clearanceZ = glansBaseZ + (if (hoodV) glansRz * clearReach else glansRz) * dome +
                                (if (hoodV) 0.009f else 0.0035f)
                            val lifted = smoothMax(pz, clearanceZ, 0.014f)
                            pz += (lifted - pz) * edgeSoft * glansHoodSmooth
                        } else {
                            val clearanceZ = glansBaseZ + (if (hoodV) glansRz * clearReach else glansRz) * sqrt((1f - gR2).coerceAtLeast(0f)) +
                                (if (hoodV) 0.009f else 0.0035f)
                            if (pz < clearanceZ) {
                                pz += (clearanceZ - pz) * (1f - smoothStep(0.78f, 1.0f, gR2)) * glansHoodSmooth
                            }
                        }
                    }
                }

                val innerFaceMask = archInnerFaceMask[c]
                val hoodOuterSkin = hoodToneMask * archHoodOuterU[c]
                val hoodDorsalSkinW = if (rowHoodDorsalScale > 1e-5f) {
                    (archHoodDorsalU[c] * rowHoodDorsalScale).coerceIn(0f, 1f)
                } else 0f
                val hoodUpperDorsalW = if (rowHoodUpperScale > 1e-5f) {
                    (smoothStep(apexY - 0.030f, apexY + 0.045f, py) * archHoodUpperU[c] * rowHoodUpperScale).coerceIn(0f, 1f)
                } else 0f
                val combinedHoodColorW = max(hoodDorsalSkinW, hoodUpperDorsalW)

                val archMucosa = ((0.90f * innerFaceMask + 0.40f * (1f - innerFaceMask) * archOuterMucosaFalloff[c]) *
                    (1f - hoodOuterSkin * 0.96f) * (1f - combinedHoodColorW * 0.90f)).coerceIn(0f, 1f)
                val tangleWetDelta = if (innerTangleMask > 1e-5f) (-innerTangleWave * 0.22f + 0.08f) * innerTangleMask else 0f
                val archWetness0 = (((0.64f * innerFaceMask + 0.20f * heightFrac) * (1f - hoodOuterSkin * 0.92f) *
                    (1f - hoodDorsalSkinW * 0.86f) + 0.055f) + tangleWetDelta).coerceIn(0.055f, 0.88f)
                // Experimental: moisture lives on the inner faces; the outer faces are drier, satin rather than glassy.
                val archWetness = if (tissueV) (archWetness0 * (0.42f + 0.58f * innerFaceMask)).coerceIn(0.04f, 0.88f) else archWetness0

                val foldCrevice = (0.5f - 0.5f * radialFoldWave) * heightFrac * labiaMask * wrinkleTension
                val freeEdgeRim = if (blendMid) archFreeEdgeRimL[c] + (archFreeEdgeRimR[c] - archFreeEdgeRimL[c]) * sideMix else rimArr[c]
                val tanglePigDelta = if (innerTangleMask > 1e-5f) {
                    (0.09f * innerTangleWave + 0.06f * fastSin(absS * 21.0f + u * 9.5f + asymPhase)) * innerTangleMask
                } else 0f
                val rawArchPigment = (0.12f + 0.44f * freeEdgeRim * rimOrganicMod * labiaMask +
                    0.16f * freeEdgeRim * hoodMask + foldCrevice * 0.12f + tanglePigDelta).coerceIn(0f, 1f)
                val archPigment0 = (rawArchPigment * (1f - combinedHoodColorW * 0.88f)).coerceIn(0f, 1f)
                // Experimental: a darker, pigmented free edge fading to a lighter, pinker base.
                // Follow-through and swelling: the labia darken a little as they swell.
                val archPigment = if (tissueV || labiaSwell > 0f) {
                    val edgeTone = if (tissueV) 0.32f * freeEdgeRim * rimOrganicMod - 0.10f * (1f - heightFrac) * innerFaceMask else 0f
                    (archPigment0 + (edgeTone + 0.10f * labiaSwell) * labiaMask).coerceIn(0f, 1f)
                } else archPigment0

                val rootShadow = archRootShadowInnerU[c] * rowRootShadowInnerMul + archRootShadowOuterU[c] * labiaMask
                val tangleAoDrop = if (innerTangleMask > 1e-5f) ((-innerTangleWave).coerceAtLeast(0f) * 0.14f) * innerTangleMask else 0f
                val baseArchAo = (0.95f - rootShadow - foldCrevice * 0.11f - tangleAoDrop + 0.06f * heightFrac).coerceIn(0.46f, 1f)
                val archAo = (baseArchAo + (0.98f - baseArchAo) * hoodDorsalSkinW * 0.42f).coerceIn(0.46f, 1f)

                val archAlpha = if (hasSoftArchEdge) {
                    val uAlpha = archSoftEdgeUAlpha[c]
                    val legacyRootAlpha = if (hasBlendS) 1f - archInnerRootAlphaU[c] * rowInnerRootAlphaScale else 1f
                    // Lying on the floor, the root can fade out completely without showing the floor through a raised film.
                    val innerRootAlpha = if (seamlessRoots) {
                        val rootAlphaEnd = if (seamTrans) SEAMLESS_ROOT_ALPHA_U_SEAMLESS else SEAMLESS_ROOT_ALPHA_U
                        legacyRootAlpha + (smoothStep(0f, rootAlphaEnd, u) - legacyRootAlpha) * labiaMask
                    } else legacyRootAlpha
                    val tipElevAlpha = if (tipGate > 1e-5f) {
                        1f - tipGate * (1f - smoothStep(SEAM_E_ARCH_TIP_ELEV_START, SEAM_E_ARCH_TIP_ELEV_END, pz - groundZ))
                    } else 1f
                    val hoodEdgeFeather = if (smoothHood) 1f - (1f - smoothStep(0f, 0.032f, u)) * hoodMask else 1f
                    (uAlpha * innerRootAlpha * tipElevAlpha * hoodEdgeFeather).coerceIn(0f, 1f)
                } else 1f

                val alphaIdx = rowBaseIdx + c
                if (labiaHoodArchAlphaData[alphaIdx] != archAlpha) {
                    labiaHoodArchAlphaData[alphaIdx] = archAlpha
                    localAlphaChanged = true
                }
                val idx = alphaIdx * DynamicGlMesh.FLOATS_PER_VERTEX
                if (detailParams.rubW > 1e-5f) {
                    // the hood arch's rolled edge travels with the hood skin under the fingers (Round 5)
                    val g = rubDragWeight(px, py, detailParams)
                    val qx = px + detailParams.rubDragX * g
                    val qy = py + detailParams.rubDragY * g
                    data[idx] = qx
                    data[idx + 1] = qy
                    data[idx + 2] = pz + rubContactDz(qx, qy, detailParams)
                } else {
                    data[idx] = px
                    data[idx + 1] = py
                    data[idx + 2] = pz
                }
                if (needGroundMat) {
                    val targetMucosa: Float
                    val targetWetness: Float
                    val targetAo: Float
                    val targetPigment: Float
                    if (needLutMat) {
                        val exM = px * INV_PATCH_RX
                        val eyM = (py - BlossomSdfBodyBuilder.PATCH_CENTER_Y) * INV_PATCH_RY
                        val patchMatMask = if (exM * exM + eyM * eyM <= seamBStart2) {
                            1f
                        } else {
                            BlossomSdfBodyBuilder.evaluateVulvaPatchMatMask(px, py, s.betaShortPerineum, s.betaBlendVulvaSeamColor, s.betaRealismPerinealProportion)
                        }
                        val patchBaseAo = lutMatScratch[0]
                        val patchBasePigment = lutMatScratch[1]
                        targetMucosa = (groundMat.mucosa * patchMatMask).coerceIn(0f, 1f)
                        targetWetness = (BlossomSdfBodyBuilder.BODY_BASE_WETNESS + groundMat.wetness * patchMatMask).coerceIn(0f, 1f)
                        targetAo = (patchBaseAo * (1f - (1f - groundMat.ao) * patchMatMask)).coerceIn(0.06f, 1f)
                        targetPigment = (patchBasePigment + groundMat.pigment * patchMatMask).coerceIn(0f, 1f)
                    } else {
                        targetMucosa = groundMat.mucosa; targetWetness = groundMat.wetness
                        targetAo = groundMat.ao; targetPigment = groundMat.pigment
                    }
                    val invLerp = 1f - bodyLerp
                    data[idx + 6] = archMucosa * invLerp + targetMucosa * bodyLerp
                    data[idx + 7] = archWetness * invLerp + targetWetness * bodyLerp
                    data[idx + 8] = archAo * invLerp + targetAo * bodyLerp
                    data[idx + 9] = archPigment * invLerp + targetPigment * bodyLerp
                } else {
                    data[idx + 6] = archMucosa
                    data[idx + 7] = archWetness
                    data[idx + 8] = archAo
                    data[idx + 9] = archPigment
                }
            }
            }
            if (localAlphaChanged) ws.alphaChanged = true
        }
        var archAlphaChanged = !archIndicesInitialized
        for (k in 0 until workerCount) {
            if (workerScratches[k].alphaChanged) {
                archAlphaChanged = true
                break
            }
        }

        computeGridNormals(data, archCols, archRows, flipNormals = true)
        matchArchSkirtNormals(data, s, includeLithotomy)
        rebuildArchCoreAndSkirtIndices(archAlphaChanged)
    }

    // All fours: the fold under each buttock (where it rolls onto the table on her back) is squeezed between the cheek
    // and the back of the thigh, and its posed surface kinks there: a line across the tops of both cheeks, and a lump
    // at the top of the cleft. Its normals are smoothed over three rings of neighbours, so the light turns across it;
    // the shape itself is unchanged. The band is found once in the bind frame and stays on the skin.
    private val FOLD_BAND_SMOOTH_PASSES = 3
    private var foldBandVerts: IntArray? = null
    private var foldBandWeights = FloatArray(0)
    private var foldBandNbrStart = IntArray(0)
    private var foldBandNbrs = IntArray(0)
    private var foldBandScratch = FloatArray(0)

    private fun buildFoldBand() {
        val mesh = blossomBodyMesh
        val bind = blossomBodyBindHoleData
        val n = mesh.vertexCount
        val weight = FloatArray(n)
        for (v in 0 until n) {
            val bz = bind[v * 4 + 2]
            if (bz <= -1.85f) continue
            weight[v] = foldBandWeight(bind[v * 4] * 0.64f, bind[v * 4 + 1] * 1.02f - 0.06f, bz)
        }
        val inBand = (0 until n).filter { weight[it] > 0.01f }.toIntArray()
        val slot = IntArray(n) { -1 }
        inBand.forEachIndexed { k, v -> slot[v] = k }
        val nbrSets = Array(inBand.size) { LinkedHashSet<Int>(8) }
        val ints = mesh.intIndexBuffer
        fun index(i: Int): Int = if (mesh.usesIntIndices) ints!!.get(i) else mesh.indexBuffer.get(i).toInt() and 0xFFFF
        var t = 0
        while (t + 2 < mesh.indexCount) {
            val a = index(t); val b = index(t + 1); val c = index(t + 2)
            t += 3
            for ((p, q, r) in arrayOf(Triple(a, b, c), Triple(b, c, a), Triple(c, a, b))) {
                val k = slot[p]
                if (k >= 0) { nbrSets[k].add(q); nbrSets[k].add(r) }
            }
        }
        val start = IntArray(inBand.size + 1)
        for (k in inBand.indices) start[k + 1] = start[k] + nbrSets[k].size
        val nbrs = IntArray(start[inBand.size])
        for (k in inBand.indices) nbrSets[k].forEachIndexed { j, u -> nbrs[start[k] + j] = u }
        foldBandWeights = FloatArray(inBand.size) { weight[inBand[it]] }
        foldBandNbrStart = start
        foldBandNbrs = nbrs
        foldBandScratch = FloatArray(inBand.size * 3)
        foldBandVerts = inBand
    }

    private fun smoothAllFoursFoldNormals() {
        val verts = foldBandVerts ?: run { buildFoldBand(); foldBandVerts!! }
        if (verts.isEmpty()) return
        val d = blossomBodyMesh.vertexData
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val out = foldBandScratch
        repeat(FOLD_BAND_SMOOTH_PASSES) {
            for (k in verts.indices) {
                val o = verts[k] * st
                var sx = d[o + 3]; var sy = d[o + 4]; var sz = d[o + 5]
                for (j in foldBandNbrStart[k] until foldBandNbrStart[k + 1]) {
                    val q = foldBandNbrs[j] * st
                    sx += d[q + 3]; sy += d[q + 4]; sz += d[q + 5]
                }
                val sl = sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-6f)
                val w = foldBandWeights[k] * 0.85f
                val mx = d[o + 3] + (sx / sl - d[o + 3]) * w
                val my = d[o + 4] + (sy / sl - d[o + 4]) * w
                val mz = d[o + 5] + (sz / sl - d[o + 5]) * w
                val ml = sqrt(mx * mx + my * my + mz * mz).coerceAtLeast(1e-6f)
                out[k * 3] = mx / ml; out[k * 3 + 1] = my / ml; out[k * 3 + 2] = mz / ml
            }
            for (k in verts.indices) {
                val o = verts[k] * st
                d[o + 3] = out[k * 3]; d[o + 4] = out[k * 3 + 1]; d[o + 5] = out[k * 3 + 2]
            }
        }
    }

    private fun matchArchSkirtNormals(data: FloatArray, s: VulvaDeformationState, includeLithotomy: Boolean) {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val eps = 0.012f
        val seamTrans = s.vulvaRealism.seamlessTransitions
        for (r in 0 until archRows) {
            val arcS = (r.toFloat() / (archRows - 1)) * 2f - 1f
            val absS = abs(arcS)
            val tipNormalBlend = if (seamTrans) smoothStep(0.74f, 0.96f, absS) else smoothStep(0.84f, 1.0f, absS)
            val labiaMask = if (seamTrans) 1f - fastExpNeg((absS / 0.175f).let { it * it }) else 0f
            val r0 = max(0, r - 1)
            val r1 = min(archRows - 1, r + 1)
            val r0Off = r0 * archCols
            val rOff = r * archCols
            val r1Off = r1 * archCols
            for (c in 0 until archCols) {
                val rootNormalBlend = if (seamTrans) archInnerRootNormalBlendU[c] * labiaMask else 0f
                val normalBlend = max(max(archSkirtNormalBlendU[c], tipNormalBlend), rootNormalBlend)
                if (normalBlend > 0.001f) {
                    val idx = (rOff + c) * stride
                    val c0 = max(0, c - 1)
                    val c1 = min(archCols - 1, c + 1)
                    val iR0 = (r0Off + c) * stride
                    val iR1 = (r1Off + c) * stride
                    val iC0 = (rOff + c0) * stride
                    val iC1 = (rOff + c1) * stride
                    val dxR = data[iR1] - data[iR0]
                    val dyR = data[iR1 + 1] - data[iR0 + 1]
                    val dzR = archGroundZ[r1Off + c] - archGroundZ[r0Off + c]
                    val dxC = data[iC1] - data[iC0]
                    val dyC = data[iC1 + 1] - data[iC0 + 1]
                    val dzC = archGroundZ[rOff + c1] - archGroundZ[rOff + c0]

                    var gx = dyC * dzR - dzC * dyR
                    var gy = dzC * dxR - dxC * dzR
                    var gz = dxC * dyR - dyC * dxR
                    if (gz < 0f) { gx = -gx; gy = -gy; gz = -gz }
                    if (gz > 1e-7f) {
                        val invGLen = 1f / sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(1e-6f)
                        gx *= invGLen; gy *= invGLen; gz *= invGLen
                    } else {
                        val px = data[idx]; val py = data[idx + 1]
                        val dzDx = (sampleBodySurfaceZ(px + eps, py, s, includeLithotomy) -
                            sampleBodySurfaceZ(px - eps, py, s, includeLithotomy)) / (2f * eps)
                        val dzDy = (sampleBodySurfaceZ(px, py + eps, s, includeLithotomy) -
                            sampleBodySurfaceZ(px, py - eps, s, includeLithotomy)) / (2f * eps)
                        gx = -dzDx; gy = -dzDy; gz = 1f
                        val invGLen = 1f / sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(1e-6f)
                        gx *= invGLen; gy *= invGLen; gz *= invGLen
                    }

                    val invB = 1f - normalBlend
                    val mx = data[idx + 3] * invB + gx * normalBlend
                    val my = data[idx + 4] * invB + gy * normalBlend
                    val mz = data[idx + 5] * invB + gz * normalBlend
                    val mLen = sqrt(mx * mx + my * my + mz * mz)
                    if (mLen > 1e-5f) {
                        val invMLen = 1f / mLen
                        data[idx + 3] = mx * invMLen; data[idx + 4] = my * invMLen; data[idx + 5] = mz * invMLen
                    } else {
                        data[idx + 3] = gx; data[idx + 4] = gy; data[idx + 5] = gz
                    }
                }
            }
        }
    }

    private fun rebuildArchCoreAndSkirtIndices(alphaChanged: Boolean) {
        labiaHoodArchMesh.commitVertices()
        if (!alphaChanged) return
        archIndicesInitialized = true
        labiaHoodArchAlphaBuffer.position(0)
        labiaHoodArchAlphaBuffer.put(labiaHoodArchAlphaData)
        labiaHoodArchAlphaBuffer.position(0)
        labiaHoodArchAlphaVersion++

        var coreCount = 0
        var skirtCount = 0
        val ccw = labiaHoodArchCcwIndices
        val alphas = labiaHoodArchAlphaData
        var t = 0
        while (t < archTotalIndices) {
            val i0 = ccw[t]; val i1 = ccw[t + 1]; val i2 = ccw[t + 2]
            val a0 = alphas[i0.toInt() and 0xFFFF]
            val a1 = alphas[i1.toInt() and 0xFFFF]
            val a2 = alphas[i2.toInt() and 0xFFFF]
            if (a0 >= 0.995f || a1 >= 0.995f || a2 >= 0.995f) {
                labiaHoodArchCoreIndices[coreCount++] = i0
                labiaHoodArchCoreIndices[coreCount++] = i1
                labiaHoodArchCoreIndices[coreCount++] = i2
            }
            if ((a0 < 0.995f || a1 < 0.995f || a2 < 0.995f) &&
                (a0 >= 0.004f || a1 >= 0.004f || a2 >= 0.004f)
            ) {
                labiaHoodArchSkirtIndices[skirtCount++] = i0
                labiaHoodArchSkirtIndices[skirtCount++] = i1
                labiaHoodArchSkirtIndices[skirtCount++] = i2
            }
            t += 3
        }
        labiaHoodArchCoreIndexCount = coreCount
        labiaHoodArchSkirtIndexCount = skirtCount
        labiaHoodArchCoreIndexBuffer.position(0)
        labiaHoodArchCoreIndexBuffer.put(labiaHoodArchCoreIndices, 0, coreCount)
        labiaHoodArchCoreIndexBuffer.position(0)
        labiaHoodArchSkirtIndexBuffer.position(0)
        labiaHoodArchSkirtIndexBuffer.put(labiaHoodArchSkirtIndices, 0, skirtCount)
        labiaHoodArchSkirtIndexBuffer.position(0)
        labiaHoodArchSplitVersion++
    }

    // -------------------------------------------------------------------------
    // GEOMETRY MATH HELPERS
    // -------------------------------------------------------------------------
    private fun computeGridNormals(
        data: FloatArray,
        cols: Int,
        rows: Int,
        flipNormals: Boolean,
        wrapU: Boolean = false
    ) {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val sign = if (flipNormals) -1f else 1f
        val rowStride = cols * stride
        val lastCol = cols - 1

        if (rows >= 32 && cols * rows >= 2048) {
            BlossomParallelWorkers.parallelFor(rows, minChunk = 16) { _, startR, endR ->
                for (r in startR until endR) {
                    val rOff = r * rowStride
                    val rPrevOff = (if (r > 0) r - 1 else 0) * rowStride
                    val rNextOff = (if (r < rows - 1) r + 1 else rows - 1) * rowStride
                    for (c in 0 until cols) {
                        val cOff = c * stride
                        val cPrevOff = (if (c > 0) c - 1 else if (wrapU) cols - 2 else 0) * stride
                        val cNextOff = (if (c < lastCol) c + 1 else if (wrapU) 1 else lastCol) * stride

                        val iL = rOff + cPrevOff
                        val iR = rOff + cNextOff
                        val iD = rPrevOff + cOff
                        val iU = rNextOff + cOff

                        val tx = data[iR] - data[iL]
                        val ty = data[iR + 1] - data[iL + 1]
                        val tz = data[iR + 2] - data[iL + 2]

                        val bx = data[iU] - data[iD]
                        val by = data[iU + 1] - data[iD + 1]
                        val bz = data[iU + 2] - data[iD + 2]

                        var nx = (ty * bz - tz * by) * sign
                        var ny = (tz * bx - tx * bz) * sign
                        var nz = (tx * by - ty * bx) * sign

                        val len = sqrt(nx * nx + ny * ny + nz * nz)
                        if (len > 1e-5f) {
                            val invLen = 1f / len
                            nx *= invLen
                            ny *= invLen
                            nz *= invLen
                        } else {
                            nx = 0f
                            ny = 0f
                            nz = 1f
                        }

                        val idx = rOff + cOff
                        data[idx + 3] = nx
                        data[idx + 4] = ny
                        data[idx + 5] = nz
                    }
                }
            }
            return
        }

        for (r in 0 until rows) {
            val rOff = r * rowStride
            val rPrevOff = (if (r > 0) r - 1 else 0) * rowStride
            val rNextOff = (if (r < rows - 1) r + 1 else rows - 1) * rowStride
            for (c in 0 until cols) {
                val cOff = c * stride
                val cPrevOff = (if (c > 0) c - 1 else if (wrapU) cols - 2 else 0) * stride
                val cNextOff = (if (c < lastCol) c + 1 else if (wrapU) 1 else lastCol) * stride

                val iL = rOff + cPrevOff
                val iR = rOff + cNextOff
                val iD = rPrevOff + cOff
                val iU = rNextOff + cOff

                val tx = data[iR] - data[iL]
                val ty = data[iR + 1] - data[iL + 1]
                val tz = data[iR + 2] - data[iL + 2]

                val bx = data[iU] - data[iD]
                val by = data[iU + 1] - data[iD + 1]
                val bz = data[iU + 2] - data[iD + 2]

                var nx = (ty * bz - tz * by) * sign
                var ny = (tz * bx - tx * bz) * sign
                var nz = (tx * by - ty * bx) * sign

                val len = sqrt(nx * nx + ny * ny + nz * nz)
                if (len > 1e-5f) {
                    val invLen = 1f / len
                    nx *= invLen
                    ny *= invLen
                    nz *= invLen
                } else {
                    nx = 0f
                    ny = 0f
                    nz = 1f
                }

                val idx = rOff + cOff
                data[idx + 3] = nx
                data[idx + 4] = ny
                data[idx + 5] = nz
            }
        }
    }

    private fun buildGridIndices(cols: Int, rows: Int, flipWinding: Boolean = false): ShortArray {
        val out = ShortArray((cols - 1) * (rows - 1) * 6)
        var k = 0
        for (r in 0 until rows - 1) {
            for (c in 0 until cols - 1) {
                val i0 = (r * cols + c).toShort()
                val i1 = (r * cols + c + 1).toShort()
                val i2 = ((r + 1) * cols + c).toShort()
                val i3 = ((r + 1) * cols + c + 1).toShort()
                if (flipWinding) {
                    out[k++] = i0
                    out[k++] = i2
                    out[k++] = i1
                    out[k++] = i1
                    out[k++] = i2
                    out[k++] = i3
                } else {
                    out[k++] = i0
                    out[k++] = i1
                    out[k++] = i2
                    out[k++] = i1
                    out[k++] = i3
                    out[k++] = i2
                }
            }
        }
        return out
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun quinticStep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 == edge0) return if (x >= edge0) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * t * (t * (t * 6f - 15f) + 10f)
    }

    private fun smoothMax(a: Float, b: Float, k: Float): Float {
        if (k <= 0f) return if (a > b) a else b
        val diff = if (a > b) a - b else b - a
        val h = ((k - diff) / k).coerceAtLeast(0f)
        return (if (a > b) a else b) + h * h * k * 0.25f
    }

    private fun smoothBell(x: Float, start: Float, end: Float, feather: Float): Float {
        return smoothStep(start - feather, start + feather, x) *
            (1f - smoothStep(end - feather, end + feather, x))
    }

    companion object {
        /** Experimental hood: arc-length fraction (each side of the apex) rounded into a cowl. */
        private const val HOOD_ROUND_S = 0.16f
        /** Smooth clitoral hood: wider C2-rounded shoulder span around the hood apex. */
        private const val HOOD_SMOOTH_JOIN_S = 0.20f
        /** Experimental press: how much harder pressed spread moves the outer labia's crests toward the midline. */
        private const val VULVA_PRESS_CREST_GAIN = 2.4f
        /** Experimental change in how far in the inner labia root (negative = nearer the crest). */
        private const val EXP_INNER_FACE_ROOT_WIDEN = -0.60f
        private const val EXP_VEST_WALL_WANDER = 0.10f
        private const val EXP_EDGE_LOBE = 0.0045f
        private const val PI_F = PI.toFloat()
        private const val TWO_PI_F = (2.0 * PI).toFloat()
        private val INTRO_TAG_ANGLE = floatArrayOf(-2.75f, -2.05f, -1.35f, -0.55f, 0.35f, 1.15f, 1.75f, 2.55f)
        private val INTRO_TAG_SIZE = floatArrayOf(0.85f, 0.55f, 1.0f, 0.45f, 0.75f, 0.35f, 0.9f, 0.6f)
        private val INTRO_TAG_WIDTH = floatArrayOf(0.26f, 0.17f, 0.30f, 0.15f, 0.22f, 0.18f, 0.24f, 0.16f)
        private const val INTRO_TAG_HEIGHT = 0.020f
        private const val FOSSA_Y = -0.385f
        private const val FOSSA_DEPTH = 0.022f
        private const val FOURCHETTE_Y = -0.445f
        private const val LABIA_PULL_SOLVE_STEPS = 12
        /** Share of the spread that reaches the vaginal opening with "Closed vaginal opening" on. */
        private const val CLOSED_OPENING_GAPE = 0.20f
        /** Scale of the opening's outline with "Closed vaginal opening" on. */
        private const val CLOSED_OPENING_SIZE = 1.12f
        /** Shallower vestibule: share of the basin's depth kept, and where its sloping sides start and end (vestibule ellipse). */
        private const val SHALLOW_DEPTH = 0.62f
        private const val SHALLOW_WALL_START = 0.05f
        private const val SHALLOW_WALL_START_ORGANIC = 0.04f
        private const val SHALLOW_WALL_END = 1.50f
        private const val SHALLOW_WALL_END_ORGANIC = 1.65f
        /** Shallower vestibule: the soft trough that rounds over the floor's edge (depth, ring radius and width, ellipse units). */
        private const val SHALLOW_EDGE_EASE = 0.006f
        private const val SHALLOW_EDGE_EASE_ORGANIC = 0.0055f
        private const val SHALLOW_EDGE_R = 1.14f
        private const val SHALLOW_EDGE_R_ORGANIC = 1.19f
        private const val SHALLOW_EDGE_W = 0.17f
        private const val SHALLOW_EDGE_W_ORGANIC = 0.20f
        /** Seamless inner labia: share of the arch (from its inner root) over which the face eases off the floor, where it
         *  is fully faded in, and its lift above the floor there. */
        private const val SEAMLESS_ROOT_U = 0.16f
        private const val SEAMLESS_ROOT_U_FLESHY = 0.115f
        private const val SEAMLESS_ROOT_ALPHA_U = 0.05f
        private const val SEAMLESS_ROOT_ALPHA_U_SEAMLESS = 0.10f
        private const val SEAMLESS_ROOT_LIFT = 0.0025f
        /** Gape at which the slit has fully parted into the open hole. */
        private const val SLIT_FULL_GAPE = 0.30f
        /** The shut slit's half-width and half-length as shares of the opening's. */
        private const val SLIT_REST_WIDTH = 0.28f
        private const val SLIT_REST_LENGTH = 0.80f
        /** Depth of the shut slit's crease below the vestibule floor (about a millimetre). */
        private const val SLIT_REST_DEPTH = 0.010f

        /** How far the blades push each side's labia out (about 8 mm), the inner spread that already clears them, and
         *  the height the parting centres on (just above the opening). */
        private const val SPECULUM_PART = 0.07f
        private const val SPECULUM_PART_SPREAD = 0.6f
        private const val SPECULUM_PART_ANCHOR_Y = -0.17f
        /** G-spot: depth along the front wall, its spread along and around the wall, and how far it bulges in. */
        private const val GSPOT_ALONG = 0.33f
        private const val GSPOT_LEN = 0.07f
        private const val GSPOT_BULGE = 0.016f
        /** Cervix radius as it shows through the speculum (about 1.2 cm). */
        private const val CERVIX_RADIUS = 0.11f
        /** Vaginal canal: the opening's centre height, ring segments, and rows (flare, entry, canal, vault). */
        internal const val CANAL_OPENING_Y = -0.21f
        /** Height of the urethral opening on the vestibule. */
        internal const val URETHRA_Y = 0.055f
        internal const val CANAL_SEGMENTS = 40
        internal const val CANAL_COLS = CANAL_SEGMENTS + 1
        internal const val CANAL_TUBE_RINGS = 60
        private const val CANAL_VAULT_RINGS = 12
        internal const val CANAL_ROWS = 2 + CANAL_TUBE_RINGS + CANAL_VAULT_RINGS
        /** The cut, in units of the opening's own radii (its outer rim sits near 1). */
        internal const val CANAL_CUT_R = 0.72f
        /** How far the canal sits behind the cut surface, so the cut edge never shows a gap. */
        internal const val CANAL_SURFACE_GAP = 0.008f
        /** Canal length (about 7 cm) and how steeply it climbs into the pelvis as it runs back (about 8 degrees, kept shallow so the vulva keeps its look). */
        internal const val CANAL_LENGTH = 0.62f
        /** Its length while a vibrator or dildo is in (about 8.8 cm): tented, as when aroused. */
        internal const val CANAL_LENGTH_TOY = 0.80f
        /** How far the tented vault runs on past a penis pushed against the cervix (units). */
        internal const val CANAL_PAST_PENIS = 0.035f
        internal const val CANAL_UP_TILT = 0.14f
        private const val CANAL_PIGMENT = 0.08f
        private const val FRENULUM_START_X = 0.008f
        private const val FRENULUM_START_Y = 0.235f
        private const val FRENULUM_END_X = 0.055f
        private const val FRENULUM_END_Y = 0.125f
        private const val FRENULUM_WIDTH = 0.012f
        private const val FRENULUM_HEIGHT = 0.0115f
        /** Fuller outer labia: cushion height over the shipped one, and the depth of the skin creases across it. */
        /** Puffy outer labia: taller (1.75, was 1.22), flat-topped, with a clear fold beside the thigh, fuller toward both ends. */
        private const val FULLER_OUTER_HEIGHT = 1.75f
        private const val FULLER_OUTER_HEIGHT_ALL_FOURS = 1.22f
        private const val FULLER_END_FULLNESS = 0.25f
        private const val PUFFY_INV_MEDIAL_WIDTH = 1f / 1.0f
        private const val PUFFY_MEDIAL_POWER = 3.2
        private const val PUFFY_INV_LATERAL_WIDTH = 1f / 0.85f
        private const val PUFFY_LATERAL_POWER = 2.6
        private const val FULLER_CREASE_DEPTH = 0.0009f
        /** Strength of the ruffled edges and frenulum folds (1.3: a third stronger than first shipped). */
        private const val RUFFLE_GAIN = 1.3f
        private const val EXP_EDGE_CRINKLE = 0.0024f
        private const val EXP_RIM_BEAD = 0.0025f
        private const val EXP_VEST_WALL_START = 0.05f
        private const val EXP_VEST_WALL_END = 1.65f
        /** Experimental local pull falloff: along the labium, and where the skin stays attached. */
        private const val LABIA_PULL_SIGMA_Y = 0.17f
        private const val LABIA_PULL_TOP_Y = 0.30f
        private const val LABIA_PULL_BOTTOM_Y = -0.52f
        private const val LABIA_PULL_OUTER_X = 0.46f
        private const val INV_PATCH_RX = 1f / BlossomSdfBodyBuilder.PATCH_RX
        private const val INV_PATCH_RY = 1f / BlossomSdfBodyBuilder.PATCH_RY
        // High-precision 512-step LUTs replacing ~86,000 Math.pow() calls per labia-spread frame (max error < 3e-6)
        private const val LUT_STEPS = 512
        private const val CUSHION_LUT_MAX_D = 4.3f
        private const val CUSHION_LUT_SCALE = LUT_STEPS / CUSHION_LUT_MAX_D
        private val ALMOND_CURVE_LUT = FloatArray(LUT_STEPS + 1) { i ->
            val t = i.toFloat() / LUT_STEPS
            if (t <= 0f || t >= 1f) 0f else {
                val sVal = sin(t * PI.toFloat())
                val skewed = sin(Math.pow(t.toDouble(), 0.85).toFloat() * PI.toFloat())
                (0.45f * sVal + 0.55f * skewed).coerceIn(0f, 1f)
            }
        }
        private val PUFFY_MEDIAL_LUT = FloatArray(LUT_STEPS + 1) { i ->
            exp(-Math.pow((i.toDouble() / LUT_STEPS) * CUSHION_LUT_MAX_D, PUFFY_MEDIAL_POWER)).toFloat()
        }
        private val PUFFY_LATERAL_LUT = FloatArray(LUT_STEPS + 1) { i ->
            exp(-Math.pow((i.toDouble() / LUT_STEPS) * CUSHION_LUT_MAX_D, PUFFY_LATERAL_POWER)).toFloat()
        }
        private val CUSHION_PROFILE_LUT = FloatArray(LUT_STEPS + 1) { i ->
            val d = (i.toDouble() / LUT_STEPS) * CUSHION_LUT_MAX_D
            exp(-Math.pow(d, 1.92)).toFloat()
        }

        private fun fastAlmondCurve(tArch: Float): Float {
            if (tArch <= 0f || tArch >= 1f) return 0f
            val f = tArch * LUT_STEPS
            val idx = f.toInt()
            val frac = f - idx
            val a = ALMOND_CURVE_LUT[idx]
            return a + (ALMOND_CURVE_LUT[idx + 1] - a) * frac
        }

        private fun fastCushionProfile(d: Float): Float {
            if (d <= 0f) return 1f
            if (d >= CUSHION_LUT_MAX_D) return 0f
            val f = d * CUSHION_LUT_SCALE
            val idx = f.toInt()
            val frac = f - idx
            val a = CUSHION_PROFILE_LUT[idx]
            return a + (CUSHION_PROFILE_LUT[idx + 1] - a) * frac
        }

        // L1-resident high-precision exp(-u) and sin/cos LUTs (max error < 3e-5 for exp, < 1.2e-6 for sin/cos)
        private const val EXP_NEG_LUT_SIZE = 1024
        private const val EXP_NEG_MAX = 16f
        private const val EXP_NEG_SCALE = EXP_NEG_LUT_SIZE / EXP_NEG_MAX
        private val EXP_NEG_LUT = FloatArray(EXP_NEG_LUT_SIZE + 1) { i ->
            exp(-(i * (EXP_NEG_MAX.toDouble() / EXP_NEG_LUT_SIZE))).toFloat()
        }

        private const val TRIG_LUT_SIZE = 2048
        private const val TRIG_LUT_MASK = TRIG_LUT_SIZE - 1
        private const val RAD_TO_TRIG_IDX = (TRIG_LUT_SIZE / (2.0 * PI)).toFloat()
        private const val HALF_PI_F = (PI * 0.5).toFloat()
        private const val INV_PI_F = (1.0 / PI).toFloat()
        private val SIN_LUT = FloatArray(TRIG_LUT_SIZE + 1) { i ->
            sin(i * (2.0 * PI / TRIG_LUT_SIZE)).toFloat()
        }

        private fun fastExpNeg(u: Float): Float {
            if (u <= 0f) return 1f
            if (u >= EXP_NEG_MAX) return 0f
            val f = u * EXP_NEG_SCALE
            val idx = f.toInt()
            val frac = f - idx
            val a = EXP_NEG_LUT[idx]
            return a + (EXP_NEG_LUT[idx + 1] - a) * frac
        }

        private fun fastSin(rad: Float): Float {
            val scaled = rad * RAD_TO_TRIG_IDX
            var i = scaled.toInt()
            var frac = scaled - i
            if (frac < 0f) {
                i -= 1
                frac += 1f
            }
            val idx = i and TRIG_LUT_MASK
            val a = SIN_LUT[idx]
            return a + (SIN_LUT[idx + 1] - a) * frac
        }

        private fun fastCos(rad: Float): Float = fastSin(rad + HALF_PI_F)

        // Abramowitz & Stegun 4.4.45 polynomial (max error < 6.7e-5 rad on [-1, 1])
        private fun fastAcos(x: Float): Float {
            val neg = x < 0f
            val ax = abs(x).coerceAtMost(1f)
            var ret = -0.0187293f
            ret = ret * ax + 0.0742610f
            ret = ret * ax - 0.2121144f
            ret = ret * ax + 1.5707288f
            ret *= sqrt(1f - ax)
            return if (neg) PI.toFloat() - ret else ret
        }

        // Minimax 4-quadrant atan2 approximation (max error < 3e-5 rad)
        private fun fastAtan2(y: Float, x: Float): Float {
            val ax = abs(x)
            val ay = abs(y)
            val mx = max(ax, ay)
            if (mx < 1e-12f) return 0f
            val z = min(ax, ay) / mx
            val z2 = z * z
            var r = 0.0208351f
            r = r * z2 - 0.0851330f
            r = r * z2 + 0.1801410f
            r = r * z2 - 0.3302995f
            r = r * z2 + 0.9998660f
            r *= z
            if (ay > ax) r = HALF_PI_F - r
            if (x < 0f) r = PI.toFloat() - r
            return if (y < 0f) -r else r
        }

        // Seam C (betaSoftLabiaInteriorEdge) constants: ~2x wider outer-edge falloff around labia interior
        internal const val SEAM_C_VEST_ELLIPSE_START = 0.38f
        internal const val SEAM_C_VEST_ELLIPSE_END = 1.74f
        internal const val SEAM_C_WARM_MAJORA_OUTER_X = 0.64f
        internal const val SEAM_C_WARM_MAJORA_Y_OUTER_LO = -0.96f
        internal const val SEAM_C_WARM_MAJORA_Y_OUTER_HI = 0.90f
        internal const val SEAM_C_MAJORA_PIG_OUTER_EXP = 0.18f
        internal const val SEAM_C_MEDIAL_MARGIN_OUTER_SIGMA = 0.20f
        internal const val SEAM_C_FULLNESS_Y_OUTER_LO = -0.96f
        internal const val SEAM_C_FULLNESS_Y_OUTER_HI = 0.94f
        internal const val SEAM_C_GROIN_COLOR_OUTER_SIGMA = 0.150f
        internal const val SEAM_C_GROIN_Y_OUTER_LO = -1.26f
        internal const val SEAM_C_GROIN_Y_OUTER_HI = 1.28f
        internal const val SEAM_C_SULCUS_COLOR_OUTER_SIGMA = 0.056f
        internal const val SEAM_C_SULCUS_Y_OUTER_LO = -0.94f
        internal const val SEAM_C_SULCUS_Y_OUTER_HI = 0.88f

        // Seam E (betaSoftArchEdge) constants: fade labiaHoodArchMesh outer ~20% skirt alpha to 0 + match patch color
        internal const val SEAM_E_ARCH_ALPHA_U_START = 0.71f
        internal const val SEAM_E_ARCH_ALPHA_U_END = 0.91f
        internal const val SEAM_E_ARCH_COLOR_BLEND_END = 0.80f
        internal const val SEAM_E_ARCH_TIP_ELEV_START = 0.0010f
        internal const val SEAM_E_ARCH_TIP_ELEV_END = 0.0060f

        // Vulva Beta v2 Toggle 1: partition vulva patch triangles at edgeR = 0.88 (leaves 0.05 guard band
        // inside Seam D's ovalR = 0.93 cutoff and stays well outside labiaHoodArchMesh/glansMesh <= 0.72).
        internal const val VULVA_PATCH_SEAM_OFFSET_EDGE_R = 0.88f

        // Self-spread index fingertip pad contact & subtle localized indentation constants (exact at y = LABIAL_CONTACT_Y)
        internal const val SELF_SPREAD_INDENT_POSE_START = 0.58f
        internal const val SELF_SPREAD_INDENT_POSE_FULL = 0.72f
        internal const val SELF_SPREAD_INDENT_DEPTH = 0.0085f
        internal const val SELF_SPREAD_INDENT_SIGMA_X = 0.044f
        internal const val SELF_SPREAD_INDENT_SIGMA_Y = 0.052f

        // RUB_CLITORIS fingertip pad contact: two pads side by side across the hood, pressing in, with the skin
        // pushed ahead of the stroke bunching into a low ridge.
        /** 1/|nz| of the perineal skin at the anus (anchor normal ≈ (0, -0.75, 0.66)): a skin distance along y projects to 0.66 of it. */
        internal const val ANUS_SKIN_Y_FORESHORTEN_INV = 1.5f
        internal const val RUB_PAD_HALF_SPAN_X = 0.026f
        internal const val RUB_PRESS_DEPTH = 0.0080f
        internal const val RUB_PRESS_SIGMA_X = 0.020f
        internal const val RUB_PRESS_SIGMA_Y = 0.024f
        internal const val RUB_BUNCH_HEIGHT = 0.0040f
        internal const val RUB_BUNCH_LEAD = 0.046f
        internal const val RUB_BUNCH_SIGMA_ALONG = 0.014f
        internal const val RUB_BUNCH_SIGMA_ACROSS = 0.048f
        /** Fraction of the fingers' circling offset the hood skin follows (it is held by the pads, tethered at its root). */
        internal const val RUB_DRAG_GAIN = 0.85f
        internal const val RUB_DRAG_CENTRE_Y = 0.280f
        internal const val RUB_DRAG_SIGMA_X = 0.100f
        internal const val RUB_DRAG_SIGMA_Y = 0.112f
        /** Pad midpoint height above the pressed skin: the pads rest in their dents instead of hovering. */
        internal const val RUB_CONTACT_LIFT = 0.0012f
        private val CONTACT_ALMOND_CURVE: Float = run {
            val tArch = ((BlossomArmIkRig.LABIAL_CONTACT_Y - (-0.54f)) / 1.06f).coerceIn(0f, 1f)
            val sVal = sin(tArch * PI.toFloat())
            val skewed = sin(Math.pow(tArch.toDouble(), 0.85).toFloat() * PI.toFloat())
            (0.45f * sVal + 0.55f * skewed).coerceIn(0f, 1f)
        }
        private val CONTACT_REST_CREST_X: Float = 0.098f + 0.132f * CONTACT_ALMOND_CURVE
        private val CONTACT_CLEFT_SPAN: Float = run {
            val y = BlossomArmIkRig.LABIAL_CONTACT_Y
            val t0 = ((y - (-0.52f - 0.14f)) / (0.28f)).coerceIn(0f, 1f)
            val s0 = t0 * t0 * (3f - 2f * t0)
            val t1 = ((y - (0.46f - 0.14f)) / (0.28f)).coerceIn(0f, 1f)
            val s1 = t1 * t1 * (3f - 2f * t1)
            s0 * (1f - s1)
        }
        private val CONTACT_LEFT_SIN: Float = sin(BlossomArmIkRig.LABIAL_CONTACT_Y * 3.8f + 0.55f)
        private val CONTACT_RIGHT_SIN: Float = sin(BlossomArmIkRig.LABIAL_CONTACT_Y * 4.3f - 1.15f)

        /**
         * How much of the squeezed fold band at the tops of the buttocks on all fours a body vertex at bind position
         * (x, y, z) is: the dorsal skin where each buttock rolls onto the table on her back, off the cleft's groove.
         */
        internal fun foldBandWeight(x: Float, y: Float, z: Float): Float {
            fun ss(e0: Float, e1: Float, v: Float): Float {
                val t = ((v - e0) / (e1 - e0)).coerceIn(0f, 1f)
                return t * t * (3f - 2f * t)
            }
            val ax = abs(x)
            return ss(-1.38f, -1.22f, y) * (1f - ss(-0.94f, -0.80f, y)) *
                (1f - ss(-0.55f, -0.38f, z)) * ss(0.07f, 0.16f, ax) * (1f - ss(1.20f, 1.42f, ax))
        }

        fun computeLandmark3D(partId: String, s: VulvaDeformationState): FloatArray {
            val point = when (partId) {
                "ext_mons" -> floatArrayOf(0f, 0.72f, 0.28f)
                "ext_hood" -> floatArrayOf(0f, 0.34f + s.hoodRetract * 0.08f, 0.17f)
                "ext_glans" -> floatArrayOf(0f, 0.254f, 0.11f)
                "ext_labia_majora" -> floatArrayOf(-(0.21f + s.leftOuter * 0.20f), 0.02f, 0.22f)
                "ext_labia_minora" -> floatArrayOf(0.08f + s.rightInner * 0.17f + s.rightOuter * 0.05f, -0.05f, 0.13f)
                "ext_urethra" -> floatArrayOf(0f, 0.055f, -0.04f)
                "ext_introitus" -> floatArrayOf(0f, -0.21f, -0.10f)
                "ext_perineum" -> floatArrayOf(0f, -0.64f, 0.04f)
                else -> floatArrayOf(0f, 0f, 0.12f)
            }
            return when {
                s.allFoursMode -> PelvisJoint.allFoursSurface(s, point[0], point[1], point[2])
                else -> OnBackTilt.surface(s, point[0], point[1], point[2])
            }
        }
    }
}

/** Clitoral hood apex y position shared between mesh geometry and shader blending. */
internal fun hoodApexYFor(s: VulvaDeformationState): Float =
    if (s.vulvaRealism.hoodedClitoris) 0.300f + s.hoodRetract * 0.045f
    else 0.292f + s.hoodRetract * 0.088f

/** Experimental (anus detail): the anus centre's y, as the perineum heightfield places it for [s]. */
internal fun anusCenterYFor(s: VulvaDeformationState): Float =
    -0.86f + (if (s.betaShortPerineum) 0.078f else 0f) +
        (if (s.betaRealismPerinealProportion) BlossomSdfBodyBuilder.V64_PERINEAL_EXTRA_SHIFT_Y else 0f)

// Experimental (anus detail): irregular radial creases, drawn per pixel by the shader. Angle (rad, 0 = her left,
// counter-clockwise), relative depth, half-width (radians at one anus radius) and length (anus radii): no two alike,
// so the ring never reads as an even star.
internal val ANAL_FOLD_ANGLE = floatArrayOf(0.18f, 0.83f, 1.42f, 2.02f, 2.71f, 3.33f, 3.98f, 4.66f, 5.21f, 5.83f)
internal val ANAL_FOLD_DEPTH = floatArrayOf(1.00f, 0.62f, 0.88f, 0.50f, 0.95f, 0.78f, 0.58f, 1.00f, 0.45f, 0.82f)
internal val ANAL_FOLD_WIDTH = floatArrayOf(0.17f, 0.12f, 0.19f, 0.11f, 0.18f, 0.14f, 0.12f, 0.18f, 0.10f, 0.15f)
internal val ANAL_FOLD_LENGTH = floatArrayOf(1.15f, 0.80f, 1.30f, 0.70f, 1.05f, 1.25f, 0.85f, 1.20f, 0.75f, 0.95f)

/**
 * GLSL statements adding every anal crease at anus-space point `aq` (radius `aR`, angle `aA`) into `h`, with
 * scratch floats `d` and `t` declared by the caller. Unrolled because GLSL ES 1.00 has no constant arrays.
 */
internal fun analCreaseGlsl(): String = ANAL_FOLD_ANGLE.indices.joinToString("\n") { k ->
    "                            d = aA - ${ANAL_FOLD_ANGLE[k]}; d -= 6.2831853 * floor((d + 3.1415927) / 6.2831853); " +
        "t = d * max(aR, 0.12) / (${ANAL_FOLD_WIDTH[k]} * (0.55 + 0.65 * aR)); " +
        "h += ${ANAL_FOLD_DEPTH[k]} * (1.0 - smoothstep(${0.40f * ANAL_FOLD_LENGTH[k]}, ${ANAL_FOLD_LENGTH[k]}, aR)) * exp(-t * t);"
}
// AI Studio sync refresh 2026-12-22
// AI Studio sync refresh 2 2026-12-22
