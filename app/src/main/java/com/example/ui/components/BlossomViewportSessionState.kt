package com.example.ui.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.data.ai.BlossomBodyContextSnapshot
import kotlin.math.max

/** Beta panel tab index of the Heads tab (shown in both the compact and the extended panel). */
internal const val BETA_TAB_HEADS = 3
internal const val BETA_TAB_ASTRA = 4

/**
 * Scroll- and navigation-persistent session state for Blossom's 3D viewport (`InteractiveVulva3DCanvas`).
 *
 * **Version 19.0 Significant Pre-Graduation Milestone**:
 * - Hoisted above `AnatomyScreen`'s `LazyColumn` (via `AtlasViewModel`) so scrolling the viewport
 *   out of view and back never resets Blossom's active animations, self-spread pose, tissue/leg/head
 *   positions, camera framing, physiological heart rate, breathing phase, or Beta Lab settings.
 * - Promotes tuned v19.0 defaults across the Vulva, Life, and Life+ Beta Lab tabs while keeping
 *   every option independently toggleable prior to final graduation out of Beta.
 * - Preserves every slider's last value whenever its Beta toggle is turned OFF, restoring that exact
 *   value when toggled back ON.
 */
@Stable
class BlossomViewportSessionState {
    // --- Elastic tissue & positional body pose snapshots (synced to/from Compose Animatables) ---
    var leftOuterSpread: Float = 0f
    var rightOuterSpread: Float = 0f
    var leftInnerOpen: Float = 0f
    var rightInnerOpen: Float = 0f
    var hoodRetraction: Float = 0f
    var leftBreastX: Float = 0f
    var leftBreastY: Float = 0f
    var rightBreastX: Float = 0f
    var rightBreastY: Float = 0f
    var leftLegSpread: Float = 0f
    var rightLegSpread: Float = 0f
    var leftLegExtend: Float = 0f
    var rightLegExtend: Float = 0f
    var frogLegs: Float = 0f
    // On her back, how far she sits partly up (0 flat .. 1 the full 40°): [SitUpBend]
    var sitUp: Float = 0f
    var headTurn: Float = 0f
    var headPitch: Float = 0f
    var manualMouthOpen: Float = 0f
    var leftGluteX: Float = 0f
    var leftGluteY: Float = 0f
    var rightGluteX: Float = 0f
    var rightGluteY: Float = 0f
    var eyeBlink: Float = 0f
    var eyeBlinkR: Float = 0f

    // --- Lifelike & Lifelike+ live micro-behavior snapshots ---
    var eyeGazeX: Float = 0f
    var eyeGazeY: Float = 0f
    var idleHeadTurn: Float = 0f
    var idleHeadPitch: Float = 0f
    var idleHeadRoll: Float = 0f
    var faceWarmth: Float = 0f
    var faceBrow: Float = 0f
    var faceLipSoft: Float = 0f
    var shoulderRelaxL: Float = 0f
    var shoulderRelaxR: Float = 0f
    var anticipationGazeX: Float = 0f
    var anticipationGazeY: Float = 0f
    var swallowPhase: Float = 0f
    var settleHeadTurn: Float = 0f
    var settleHeadPitch: Float = 0f
    var settleHeadRoll: Float = 0f
    var settleShoulderL: Float = 0f
    var settleShoulderR: Float = 0f
    var settleLegL: Float = 0f
    var settleLegR: Float = 0f
    var nostrilBreath: Float = 0f
    var breathLipEase: Float = 0f
    var livingWarmth: Float = 0f

    internal val posturalSettleTriggerState = mutableIntStateOf(0)
    var posturalSettleTrigger: Int by posturalSettleTriggerState

    internal val lastManualHeadDragMsState = mutableLongStateOf(0L)
    var lastManualHeadDragMs: Long by lastManualHeadDragMsState

    // --- Self-spread pose, independent L/R arm movements & breathing cycle continuity ---
    internal val blossomSpreadPoseActiveState = mutableStateOf(false)
    var blossomSpreadPoseActive: Boolean by blossomSpreadPoseActiveState
    var selfSpreadPose: Float = 0f
    internal val leftArmPoseState = mutableStateOf(BlossomArmPose.REST)
    var leftArmPose: BlossomArmPose by leftArmPoseState
    internal val rightArmPoseState = mutableStateOf(BlossomArmPose.REST)
    var rightArmPose: BlossomArmPose by rightArmPoseState
    internal val leftArmActivePoseState = mutableStateOf(BlossomArmPose.REST)
    var leftArmActivePose: BlossomArmPose by leftArmActivePoseState
    internal val rightArmActivePoseState = mutableStateOf(BlossomArmPose.REST)
    var rightArmActivePose: BlossomArmPose by rightArmActivePoseState
    internal val leftArmFromPoseState = mutableStateOf(BlossomArmPose.REST)
    var leftArmFromPose: BlossomArmPose by leftArmFromPoseState
    internal val rightArmFromPoseState = mutableStateOf(BlossomArmPose.REST)
    var rightArmFromPose: BlossomArmPose by rightArmFromPoseState
    var leftArmProgress: Float = 0f
    var rightArmProgress: Float = 0f
    var leftArmTransition: Float = 1f
    var rightArmTransition: Float = 1f
    /** Her arms on her back as posed by dragging ([BackArm]); null: in her ready-made poses. */
    internal val leftBackArmState = mutableStateOf<BackArm?>(null)
    val leftBackArm: BackArm? by leftBackArmState
    internal val rightBackArmState = mutableStateOf<BackArm?>(null)
    val rightBackArm: BackArm? by rightBackArmState
    fun backArm(isLeft: Boolean): BackArm? = if (isLeft) leftBackArm else rightBackArm
    fun setBackArm(isLeft: Boolean, arm: BackArm?) {
        if (isLeft) leftBackArmState.value = arm else rightBackArmState.value = arm
        if (isLeft) eventGestureController.leftDragged = arm != null else eventGestureController.rightDragged = arm != null
    }
    /** Her lower back bent on her back (Alpha Lab "Free movement"); null: straight. */
    internal val lyingBackState = mutableStateOf<LyingBack?>(null)
    var lyingBack: LyingBack? by lyingBackState
    /** Each leg raised off the bed on her back, degrees (Alpha Lab "Free movement", [LegRaise]); 0: on the bed. */
    internal val leftLegRaiseState = mutableStateOf(0f)
    var leftLegRaise: Float by leftLegRaiseState
    internal val rightLegRaiseState = mutableStateOf(0f)
    var rightLegRaise: Float by rightLegRaiseState
    var clitoralRubAngleRad: Float = 0f
    var clitoralRubRadiusScale: Float = 0f
    internal val showMovementsMenuState = mutableStateOf(false)
    var showMovementsMenu: Boolean by showMovementsMenuState
    internal val showItemsMenuState = mutableStateOf(false)
    var showItemsMenu: Boolean by showItemsMenuState
    internal val eyesHeldClosedState = mutableStateOf(false)
    var eyesHeldClosed: Boolean by eyesHeldClosedState
    var toesTucked by mutableStateOf(false)
    var supportLevel by mutableStateOf(0f)
    internal val allFoursModeState = mutableStateOf(false)
    var allFoursMode: Boolean by allFoursModeState
    /** Beta Lab free pose ([FreeLegPose]): her hip, outward and knee angles, used with [VulvaRealism.freePose]. */
    /** Posing her by dragging: whether it is on, and what can be undone. */
    internal val poseMode = PoseMode()
    internal val freeLegPoseState = mutableStateOf(FreeLegPose())
    var freeLegPose: FreeLegPose by freeLegPoseState
    var breathPhase: Float = 0f

    // --- Physiology & heart-rate continuity ---
    internal val touchStimulusState = mutableFloatStateOf(0f)
    var touchStimulus: Float by touchStimulusState

    internal val lastStimulusTouchMsState = mutableLongStateOf(0L)
    var lastStimulusTouchMs: Long by lastStimulusTouchMsState

    internal val heartRateBpmState = mutableFloatStateOf(VulvaGlTextureView.RESTING_HEART_RATE_BPM)
    var heartRateBpm: Float by heartRateBpmState

    internal val heartRateSensitivityState = mutableFloatStateOf(0f)
    var heartRateSensitivity: Float by heartRateSensitivityState

    internal val heartRateDriveState = mutableFloatStateOf(0f)
    var heartRateDrive: Float by heartRateDriveState

    internal val lastHeartStimMsState = mutableLongStateOf(0L)
    var lastHeartStimMs: Long by lastHeartStimMsState

    // --- Peak 136 BPM -> 8s Pre-Event (136->152 BPM) -> 16s Peak -> 125 BPM Cooldown continuity ---
    internal val peakPreEventActiveState = mutableStateOf(false)
    var peakPreEventActive: Boolean by peakPreEventActiveState

    internal val peakPreEventStartMsState = mutableLongStateOf(0L)
    var peakPreEventStartMs: Long by peakPreEventStartMsState

    internal val peakPreEventStartBpmState = mutableFloatStateOf(PEAK_EPISODE_TRIGGER_BPM)
    var peakPreEventStartBpm: Float by peakPreEventStartBpmState

    internal val peakEpisodeActiveState = mutableStateOf(false)
    var peakEpisodeActive: Boolean by peakEpisodeActiveState

    internal val peakEpisodeEndMsState = mutableLongStateOf(0L)
    var peakEpisodeEndMs: Long by peakEpisodeEndMsState

    internal val peakPostCooldownActiveState = mutableStateOf(false)
    var peakPostCooldownActive: Boolean by peakPostCooldownActiveState

    internal val peakRecoveryFastEndMsState = mutableLongStateOf(0L)
    var peakRecoveryFastEndMs: Long by peakRecoveryFastEndMsState

    internal val peakRecoveryHoldUntilMsState = mutableLongStateOf(0L)
    var peakRecoveryHoldUntilMs: Long by peakRecoveryHoldUntilMsState

    internal val peakRefractoryUntilMsState = mutableLongStateOf(0L)
    var peakRefractoryUntilMs: Long by peakRefractoryUntilMsState

    internal val postPeakSighTokenState = mutableIntStateOf(0)
    var postPeakSighToken: Int by postPeakSighTokenState

    internal val postPeakSighCountState = mutableIntStateOf(3)
    var postPeakSighCount: Int by postPeakSighCountState

    // v33.0 -> v47.0 HR-linked physiological vaginal wetness & clitoral engorgement
    internal val arousalWetnessState = mutableFloatStateOf(0f)
    var arousalWetness: Float by arousalWetnessState
    var peakWetnessPreStart: Float = 0f
    var peakWetnessDecayStartMs: Long = 0L
    internal val clitoralEngorgementState = mutableFloatStateOf(0f)
    var clitoralEngorgement: Float by clitoralEngorgementState
    var peakEngorgementPreStart: Float = 0f

    // v33.0 Planted-heel contact state for 2-bone analytical leg IK
    internal val leftFootPlantedState = mutableStateOf(false)
    var leftFootPlanted: Boolean by leftFootPlantedState
    internal val rightFootPlantedState = mutableStateOf(false)
    var rightFootPlanted: Boolean by rightFootPlantedState

    var peakHeadPitch: Float = 0f
    var peakHeadTurn: Float = 0f
    var peakHeadRoll: Float = 0f
    var peakLegShakeL: Float = 0f
    var peakLegShakeR: Float = 0f
    var peakKneeShiftL: Float = 0f
    var peakKneeShiftR: Float = 0f
    var peakToeWiggleL: Float = 0f
    var peakToeWiggleR: Float = 0f
    var peakArmShiftL: Float = 0f
    var peakArmShiftR: Float = 0f
    var peakFingerCurlL: Float = 0f
    var peakFingerCurlR: Float = 0f
    var peakMouthOpen: Float = 0f
    var peakFaceBrow: Float = 0f
    var peakFaceWarmth: Float = 0f
    var peakFaceLipSoft: Float = 0f
    var peakNostrilBreath: Float = 0f
    var peakEyeDroop: Float = 0f
    var peakEyeGazeX: Float = 0f
    var peakEyeGazeY: Float = 0f

    // --- Appearance, lighting & viewport mode ---
    internal val hairStyleIndexState = mutableIntStateOf(2)
    var hairStyleIndex: Int by hairStyleIndexState

    internal val eyeColorIndexState = mutableIntStateOf(0)
    var eyeColorIndex: Int by eyeColorIndexState

    internal val breastSizeState = mutableFloatStateOf(0.50f)
    var breastSize: Float by breastSizeState

    internal val pubicHairAmountState = mutableFloatStateOf(0.45f)
    var pubicHairAmount: Float by pubicHairAmountState

    internal val isOrbitModeState = mutableStateOf(false)
    var isOrbitMode: Boolean by isOrbitModeState

    internal val dramaticSideLightState = mutableStateOf(false)
    var dramaticSideLight: Boolean by dramaticSideLightState

    internal val showExperimentalLegsState = mutableStateOf(true)
    var showExperimentalLegs: Boolean by showExperimentalLegsState

    internal val showButtPlugState = mutableStateOf(false)
    var showButtPlug: Boolean by showButtPlugState

    internal val showSpeculumState = mutableStateOf(false)
    var showSpeculum: Boolean by showSpeculumState

    /** The speculum's built-in light (on by default whenever the speculum is in). */
    internal val speculumLightState = mutableStateOf(true)
    var speculumLight: Boolean by speculumLightState
    /** Item in the canal instead of the speculum: BlossomCanalToyBuilder.NONE, VIBRATOR or TAMPON. */
    internal val canalToyState = mutableStateOf(0)
    var canalToy: Int by canalToyState
    /** The vibrator is vibrating (double-tap it to switch). */
    internal val vibratorOnState = mutableStateOf(false)
    var vibratorOn: Boolean by vibratorOnState

    internal val showBraState = mutableStateOf(false)
    var showBra: Boolean by showBraState

    internal val peakAudioEnabledState = mutableStateOf(true)
    var peakAudioEnabled: Boolean by peakAudioEnabledState

    /** Recorded voice set for Blossom's vocalizations ([BlossomVoiceClipSet] ordinal; 0 = Studio default). */
    internal val voiceClipSetOrdinalState = mutableIntStateOf(BlossomVoiceClipSet.STUDIO.ordinal)
    internal var voiceClipSet: BlossomVoiceClipSet
        get() = BlossomVoiceClipSet.fromOrdinal(voiceClipSetOrdinalState.intValue)
        set(value) {
            voiceClipSetOrdinalState.intValue = value.ordinal
        }

    internal val showAdvancedRenderingState = mutableStateOf(false)
    var showAdvancedRendering: Boolean by showAdvancedRenderingState

    internal val legacyVulvaModeState = mutableStateOf(false)
    var legacyVulvaMode: Boolean by legacyVulvaModeState

    // --- Camera state snapshot (v47.0: defaults to Full Body framing, ordinal 1 = CameraAnglePreset.FULL_LEGS) ---
    internal val activePresetOrdinalState = mutableStateOf<Int?>(1)
    var activePresetOrdinal: Int? by activePresetOrdinalState
    var camYaw: Float = 0f
    var camPitch: Float = 13f
    var camZoom: Float = 0.140f
    var camTargetX: Float = 0f
    var camTargetY: Float = 1.05f
    var camTargetZ: Float = -0.62f
    internal val cameraFovDegState = mutableFloatStateOf(VulvaGlTextureView.DEFAULT_FOV_DEG)
    var cameraFovDeg: Float by cameraFovDegState
    internal val responsiveCameraFramingState = mutableStateOf(true)
    var responsiveCameraFraming: Boolean by responsiveCameraFramingState
    internal val hasManualCameraAdjustmentState = mutableStateOf(false)
    var hasManualCameraAdjustment: Boolean by hasManualCameraAdjustmentState
    internal val showCameraSettingsState = mutableStateOf(false)
    var showCameraSettings: Boolean by showCameraSettingsState

    // --- Effect re-entry guards (prevents scroll-back from re-triggering past Reset / HoldOpen / Settle / Talk actions) ---
    var lastHandledResetTrigger: Int = 0
    var lastObservedHoldOpen: Boolean? = null
    var lastHandledPosturalSettleTrigger: Int = 0
    var lastHandledTalkActionToken: Int = 0

    // --- Floating 3-Tab Beta Lab UI state ---
    internal val showBetaMenuState = mutableStateOf(false)
    var showBetaMenu: Boolean by showBetaMenuState

    internal val betaMenuTabState = mutableIntStateOf(0) // 0 = Vulva, 1 = Life, 2 = Life+, 3 = Heads, 4 = Astra
    var betaMenuTab: Int by betaMenuTabState
    var astra by mutableStateOf(AstraOptions.ALL)

    // --- Tab 0 (Vulva): v33.0 promotes all current toggles ON by default; new independent sliders start at 0% ---
    // Each slider value is preserved when its toggle is turned OFF and restored when turned back ON.
    internal val betaV3OrganicContinuityState = mutableStateOf(true)
    var betaV3OrganicContinuity: Boolean by betaV3OrganicContinuityState
    internal val betaV3ContinuityStrengthState = mutableFloatStateOf(0.50f)
    var betaV3ContinuityStrength: Float by betaV3ContinuityStrengthState

    internal val betaV3SoftPigmentationState = mutableStateOf(true)
    var betaV3SoftPigmentation: Boolean by betaV3SoftPigmentationState
    internal val betaV3PigmentStrengthState = mutableFloatStateOf(0.50f)
    var betaV3PigmentStrength: Float by betaV3PigmentStrengthState

    internal val betaV3AnatomicalAsymmetryState = mutableStateOf(true)
    var betaV3AnatomicalAsymmetry: Boolean by betaV3AnatomicalAsymmetryState
    internal val betaV3AsymmetryStrengthState = mutableFloatStateOf(0.85f)
    var betaV3AsymmetryStrength: Float by betaV3AsymmetryStrengthState

    internal val betaV3RegionalSurfaceDetailState = mutableStateOf(true)
    var betaV3RegionalSurfaceDetail: Boolean by betaV3RegionalSurfaceDetailState
    internal val betaV3SurfaceStrengthState = mutableFloatStateOf(0.36f)
    var betaV3SurfaceStrength: Float by betaV3SurfaceStrengthState

    internal val betaV3LabialVestibuleBlendState = mutableStateOf(true)
    var betaV3LabialVestibuleBlend: Boolean by betaV3LabialVestibuleBlendState
    internal val betaV3LabialBlendStrengthState = mutableFloatStateOf(0.75f)
    var betaV3LabialBlendStrength: Float by betaV3LabialBlendStrengthState

    internal val betaV3IntricateLabiaFoldsState = mutableStateOf(true)
    var betaV3IntricateLabiaFolds: Boolean by betaV3IntricateLabiaFoldsState
    internal val betaV3LabiaFoldsStrengthState = mutableFloatStateOf(0.65f)
    var betaV3LabiaFoldsStrength: Float by betaV3LabiaFoldsStrengthState

    // Beta Option #7 (v22.0->v23.0): Vestibule-Labial Patch Alignment — ON by default (75% strength)
    internal val betaV3MedialRootContinuityState = mutableStateOf(true)
    var betaV3MedialRootContinuity: Boolean by betaV3MedialRootContinuityState
    internal val betaV3MedialRootStrengthState = mutableFloatStateOf(0.75f)
    var betaV3MedialRootStrength: Float by betaV3MedialRootStrengthState

    // Beta Option #8 (v28.0->v33.0): Clitoral Hood–Mons Skin Blend — ON by default (75% strength)
    internal val betaV3HoodMonsBlendState = mutableStateOf(true)
    var betaV3HoodMonsBlend: Boolean by betaV3HoodMonsBlendState
    internal val betaV3HoodMonsStrengthState = mutableFloatStateOf(0.75f)
    var betaV3HoodMonsStrength: Float by betaV3HoodMonsStrengthState

    // Beta Option #9 (v29.0->v33.0): Upper Hood–Mons Color Blend — ON by default (75% strength)
    internal val betaV3HoodMonsUpperBlendState = mutableStateOf(true)
    var betaV3HoodMonsUpperBlend: Boolean by betaV3HoodMonsUpperBlendState

    // Vulva realism switches: one per change (hooded glans, tissue, spread, follow-through, press, pull, smoother inner
    // labia, ruffled edges, opening detail, closed opening, fuller outer labia). The app starts with every one on except the
    // smoother inner labia; All off turns them all off (the shipped vulva).
    internal val vulvaRealismState = mutableStateOf(VulvaRealism.DEFAULT)
    /** Beta Lab "Vulva realism" switches (all off = the shipped vulva). */
    var vulvaRealism: VulvaRealism by vulvaRealismState
    internal val betaV3HoodMonsUpperStrengthState = mutableFloatStateOf(0.75f)
    var betaV3HoodMonsUpperStrength: Float by betaV3HoodMonsUpperStrengthState

    // Independent Vulva Beta Sliders:
    // - Inner tissue sheen defaults ON at 69%
    // - Rounder vaginal opening defaults ON at 53%
    // - Peak wetness intensity defaults ON at 69% (scales automatic soaking/dripping peak wetness)
    internal val betaV3InnerTissueSheenStrengthState = mutableFloatStateOf(0.69f)
    var betaV3InnerTissueSheenStrength: Float by betaV3InnerTissueSheenStrengthState

    internal val betaV3IntroitusRoundnessState = mutableFloatStateOf(0.53f)
    var betaV3IntroitusRoundness: Float by betaV3IntroitusRoundnessState

    internal val betaV3PeakWetnessIntensityState = mutableFloatStateOf(0.69f)
    var betaV3PeakWetnessIntensity: Float by betaV3PeakWetnessIntensityState

    // v74.0->v76.0 Mucosal pinkness Beta control (69% default ON for healthy rosy-pink tone; toggle OFF or 0% preserves baseline bit-identically)
    internal val betaV3MucosalPinknessState = mutableStateOf(true)
    var betaV3MucosalPinkness: Boolean by betaV3MucosalPinknessState
    internal val betaV3MucosalPinknessStrengthState = mutableFloatStateOf(0.69f)
    var betaV3MucosalPinknessStrength: Float by betaV3MucosalPinknessStrengthState

    internal val betaVulvaElasticityEnabledState = mutableStateOf(true)
    var betaVulvaElasticityEnabled: Boolean by betaVulvaElasticityEnabledState
    internal val betaVulvaElasticityState = mutableFloatStateOf(VULVA_ELASTIC_DEFAULT_RESISTANCE)
    var betaVulvaElasticity: Float by betaVulvaElasticityState

    internal val betaBreastSizeBoostEnabledState = mutableStateOf(true)
    var betaBreastSizeBoostEnabled: Boolean by betaBreastSizeBoostEnabledState
    internal val betaBreastSizeBoostState = mutableFloatStateOf(0.50f)
    var betaBreastSizeBoost: Float by betaBreastSizeBoostState

    // --- Tab 1 (Life): all 6 promoted ON by default ---
    internal val betaLifeEyeMicrosaccadesState = mutableStateOf(true)
    var betaLifeEyeMicrosaccades: Boolean by betaLifeEyeMicrosaccadesState

    internal val betaLifeDoubleBlinkingState = mutableStateOf(true)
    var betaLifeDoubleBlinking: Boolean by betaLifeDoubleBlinkingState

    internal val betaLifeHeadRepositioningState = mutableStateOf(true)
    var betaLifeHeadRepositioning: Boolean by betaLifeHeadRepositioningState

    internal val betaLifeDeepBreathsSighsState = mutableStateOf(true)
    var betaLifeDeepBreathsSighs: Boolean by betaLifeDeepBreathsSighsState

    internal val betaLifeShoulderRelaxationState = mutableStateOf(true)
    var betaLifeShoulderRelaxation: Boolean by betaLifeShoulderRelaxationState

    internal val betaLifeFacialExpressionsState = mutableStateOf(true)
    var betaLifeFacialExpressions: Boolean by betaLifeFacialExpressionsState

    // --- Tab 2 (Life+): all realism features promoted ON by default in v33.0; Heart Rate HUD stays OFF ---
    internal val betaLife2EyelidTrackingState = mutableStateOf(true)
    var betaLife2EyelidTracking: Boolean by betaLife2EyelidTrackingState

    internal val betaLife2AsymmetricBlinkingState = mutableStateOf(true)
    var betaLife2AsymmetricBlinking: Boolean by betaLife2AsymmetricBlinkingState

    internal val betaLife2GazeAnticipationState = mutableStateOf(true)
    var betaLife2GazeAnticipation: Boolean by betaLife2GazeAnticipationState

    internal val betaLife2SubtleSwallowingState = mutableStateOf(true)
    var betaLife2SubtleSwallowing: Boolean by betaLife2SubtleSwallowingState

    internal val betaLife2PosturalSettlingState = mutableStateOf(true)
    var betaLife2PosturalSettling: Boolean by betaLife2PosturalSettlingState

    internal val betaLife2BreathFaceCouplingState = mutableStateOf(true)
    var betaLife2BreathFaceCoupling: Boolean by betaLife2BreathFaceCouplingState

    internal val betaLife2LivingWarmthState = mutableStateOf(true)
    var betaLife2LivingWarmth: Boolean by betaLife2LivingWarmthState

    internal val betaLife2ShowHeartRateState = mutableStateOf(false)
    var betaLife2ShowHeartRate: Boolean by betaLife2ShowHeartRateState

    // --- Tab 2 (Life+) v27.0–v36.0 Photorealistic Visual Realism & Articulation toggles (ON by default) ---
    internal val betaRealismLayeredHairState = mutableStateOf(true)
    var betaRealismLayeredHair: Boolean by betaRealismLayeredHairState

    internal val betaRealismEyesAndLashesState = mutableStateOf(true)
    var betaRealismEyesAndLashes: Boolean by betaRealismEyesAndLashesState

    internal val betaRealismContactShadowsState = mutableStateOf(true)
    var betaRealismContactShadows: Boolean by betaRealismContactShadowsState

    internal val betaRealismDynamicCreasesState = mutableStateOf(true)
    var betaRealismDynamicCreases: Boolean by betaRealismDynamicCreasesState
    internal val betaRealismDynamicCreasesStrengthState = mutableFloatStateOf(0.65f)
    var betaRealismDynamicCreasesStrength: Float by betaRealismDynamicCreasesStrengthState

    internal val betaRealismFacialMicroState = mutableStateOf(true)
    var betaRealismFacialMicro: Boolean by betaRealismFacialMicroState

    internal val betaRealismSurfaceMicroState = mutableStateOf(true)
    var betaRealismSurfaceMicro: Boolean by betaRealismSurfaceMicroState

    internal val betaRealismHipThighSwingState = mutableStateOf(true)
    var betaRealismHipThighSwing: Boolean by betaRealismHipThighSwingState

    // v45.0 Legacy internal fallback pivot (superseded by Full front-thigh hip mobility)
    internal val betaRealismUpperThighPivotState = mutableStateOf(false)
    var betaRealismUpperThighPivot: Boolean by betaRealismUpperThighPivotState

    // v53.0 Promoted ON by default (toggleable for A/B comparison)
    internal val betaRealismFullFrontThighState = mutableStateOf(true)
    var betaRealismFullFrontThigh: Boolean by betaRealismFullFrontThighState

    // v53.0–v59.0 Localized proximal medial thigh volume restoration (defaults: 75% volume / 10% superior reach / 20% femoral influence)
    internal val betaRealismProximalMedialThighVolumeState = mutableStateOf(true)
    var betaRealismProximalMedialThighVolume: Boolean by betaRealismProximalMedialThighVolumeState
    internal val betaRealismProximalMedialThighVolumeStrengthState = mutableFloatStateOf(0.75f)
    var betaRealismProximalMedialThighVolumeStrength: Float by betaRealismProximalMedialThighVolumeStrengthState
    internal val betaRealismProximalMedialSuperiorReachState = mutableFloatStateOf(0.10f)
    var betaRealismProximalMedialSuperiorReach: Float by betaRealismProximalMedialSuperiorReachState
    internal val betaRealismProximalMedialFemoralInfluenceState = mutableFloatStateOf(0.20f)
    var betaRealismProximalMedialFemoralInfluence: Float by betaRealismProximalMedialFemoralInfluenceState

    // v57.0 Geometry-aware 3D SDF thigh-vs-pelvis ownership (ON by default; toggleable for bit-identical v56 A/B)
    internal val betaRealismSdfThighOwnershipState = mutableStateOf(true)
    var betaRealismSdfThighOwnership: Boolean by betaRealismSdfThighOwnershipState

    // v58.0 Clean anatomical thigh-pelvis ownership ring (ON by default; toggle OFF for bit-identical v57 A/B)
    internal val betaRealismCleanSdfThighRingState = mutableStateOf(true)
    var betaRealismCleanSdfThighRing: Boolean by betaRealismCleanSdfThighRingState

    // v60.0 Gluteal-femoral structural continuity (ON by default in UI; toggle OFF for bit-identical v58 A/B)
    internal val betaRealismGlutealFemoralContinuityState = mutableStateOf(true)
    var betaRealismGlutealFemoralContinuity: Boolean by betaRealismGlutealFemoralContinuityState

    // v61.0 Inferomedial gluteal & perianal coupling (ON by default in UI; toggle OFF for bit-identical v60 A/B)
    internal val betaRealismInferomedialGlutealCouplingState = mutableStateOf(true)
    var betaRealismInferomedialGlutealCoupling: Boolean by betaRealismInferomedialGlutealCouplingState

    // v62.0 Pelvic-thigh seam continuity, superior-medial contour shift & inferior pincer elimination (ON by default in UI; toggle OFF for bit-identical v61 A/B)
    internal val betaRealismPelvicSeamContinuityState = mutableStateOf(true)
    var betaRealismPelvicSeamContinuity: Boolean by betaRealismPelvicSeamContinuityState

    // v63.0 Inferior gluteal & pelvic seam reconciliation (ON by default in UI; toggle OFF for bit-identical v62 A/B)
    internal val betaRealismInferiorGlutealReconcileState = mutableStateOf(true)
    var betaRealismInferiorGlutealReconcile: Boolean by betaRealismInferiorGlutealReconcileState

    // v64.0 Targeted anatomical, deformation & perineal proportion refinements (ON by default in UI; toggle OFF for bit-identical v63 A/B)
    internal val betaRealismCoreMaskSmoothAndGluteCurveState = mutableStateOf(true)
    var betaRealismCoreMaskSmoothAndGluteCurve: Boolean by betaRealismCoreMaskSmoothAndGluteCurveState

    internal val betaRealismKneeDeformationCorrectionState = mutableStateOf(true)
    var betaRealismKneeDeformationCorrection: Boolean by betaRealismKneeDeformationCorrectionState

    internal val betaRealismJointVolumePreservationState = mutableStateOf(true)
    var betaRealismJointVolumePreservation: Boolean by betaRealismJointVolumePreservationState

    internal val betaRealismPerinealProportionState = mutableStateOf(true)
    var betaRealismPerinealProportion: Boolean by betaRealismPerinealProportionState

    // v65.0 Inferomedial gluteal volume & dynamic soft-tissue continuity refinement (ON by default at 75% in UI; toggle OFF or 0% for bit-identical v64 A/B)
    internal val betaRealismInferomedialGlutealVolumeState = mutableStateOf(true)
    var betaRealismInferomedialGlutealVolume: Boolean by betaRealismInferomedialGlutealVolumeState
    internal val betaRealismInferomedialGlutealVolumeStrengthState = mutableFloatStateOf(0.75f)
    var betaRealismInferomedialGlutealVolumeStrength: Float by betaRealismInferomedialGlutealVolumeStrengthState

    // v66.0 Distributed inferomedial gluteal deformation & extended-leg curvature reconciliation (ON by default in UI; toggle OFF for bit-identical v65 A/B)
    internal val betaRealismDistributedGlutealVolumeState = mutableStateOf(true)
    var betaRealismDistributedGlutealVolume: Boolean by betaRealismDistributedGlutealVolumeState

    // v57.0–v64.0 Diagnostic visualization overlay (OFF by default; 12 surface modes + wireframe + 6 deformation stages)
    internal val betaDiagThighWeightHeatmapState = mutableStateOf(false)
    var betaDiagThighWeightHeatmap: Boolean by betaDiagThighWeightHeatmapState
    internal val betaDiagThighWeightModeState = mutableIntStateOf(0)
    var betaDiagThighWeightMode: Int by betaDiagThighWeightModeState
    internal val betaDiagWireframeState = mutableStateOf(false)
    var betaDiagWireframe: Boolean by betaDiagWireframeState
    internal val betaDiagDeformStageState = mutableIntStateOf(0)
    var betaDiagDeformStage: Int by betaDiagDeformStageState

    // v53.0 Promoted ON by default for automatic 136 BPM hand gestures
    internal val betaEventGesturesEnabledState = mutableStateOf(true)
    var betaEventGesturesEnabled: Boolean by betaEventGesturesEnabledState

    // v50.0 Session-persisted 136 BPM event gesture & Beta Lab Gesture Preview state machine
    val eventGestureController: BlossomEventGestureController = BlossomEventGestureController()
    internal val selectedGesturePreviewRoutineState = mutableStateOf(EventGestureRoutine.COVER_AND_RELEASE)
    var selectedGesturePreviewRoutine: EventGestureRoutine by selectedGesturePreviewRoutineState
    internal val gesturePreviewActiveState = mutableStateOf(false)
    var gesturePreviewActive: Boolean by gesturePreviewActiveState
    internal val gesturePreviewStatusTextState = mutableStateOf("")
    var gesturePreviewStatusText: String by gesturePreviewStatusTextState

    internal val betaRealismRelaxedHandsState = mutableStateOf(true)
    var betaRealismRelaxedHands: Boolean by betaRealismRelaxedHandsState

    internal val betaRealismSoftRestingEyesState = mutableStateOf(true)
    var betaRealismSoftRestingEyes: Boolean by betaRealismSoftRestingEyesState

    // v75.0 Procedural Face & Hair Realism Overhaul — opt-in Beta Lab toggles (OFF by default to preserve pre-redesign Blossom)
    internal val betaV4SculptedHairState = mutableStateOf(false)
    var betaV4SculptedHair: Boolean by betaV4SculptedHairState

    internal val betaV4FacialStructureState = mutableStateOf(false)
    var betaV4FacialStructure: Boolean by betaV4FacialStructureState

    internal val betaV4EyesAndEyelidsState = mutableStateOf(false)
    var betaV4EyesAndEyelids: Boolean by betaV4EyesAndEyelidsState

    internal val betaV4MouthAndJawState = mutableStateOf(false)
    var betaV4MouthAndJaw: Boolean by betaV4MouthAndJawState

    internal val betaV4ProceduralSkinState = mutableStateOf(false)
    var betaV4ProceduralSkin: Boolean by betaV4ProceduralSkinState

    // v76.0–v78.0 Experimental Portrait Head & Bob Hair Redesign — opt-in Beta Lab toggles (OFF by default to preserve pre-redesign Blossom)
    internal val betaV5NaturalHairState = mutableStateOf(false)
    var betaV5NaturalHair: Boolean by betaV5NaturalHairState

    internal val betaV5PortraitFaceState = mutableStateOf(false)
    var betaV5PortraitFace: Boolean by betaV5PortraitFaceState

    // v80.0 Classic Blossom HD Face Polish — preserves exact classic Blossom head size, identity & silhouette
    // while upgrading nose, plush satin lips, HD eyes/eyelids, feathered brows & clean forehead (ON by default)
    internal val betaClassicFacePolishState = mutableStateOf(true)
    var betaClassicFacePolish: Boolean by betaClassicFacePolishState

    // v81.0 Targeted Classic Blossom Facial Realism Refinements (3 independent Beta Lab toggles, ON by default; hair untouched)
    internal val betaV81EyelidAndEyeRealismState = mutableStateOf(true)
    var betaV81EyelidAndEyeRealism: Boolean by betaV81EyelidAndEyeRealismState

    internal val betaV81NoseAndLipMouthState = mutableStateOf(true)
    var betaV81NoseAndLipMouth: Boolean by betaV81NoseAndLipMouthState

    internal val betaV81FacialContourAndSkinState = mutableStateOf(true)
    var betaV81FacialContourAndSkin: Boolean by betaV81FacialContourAndSkinState

    // v82.0 Targeted Adult Facial Refinements (3 independent Beta Lab toggles, ON by default; hair untouched)
    internal val betaV82FacialSculptAndNoseState = mutableStateOf(true)
    var betaV82FacialSculptAndNose: Boolean by betaV82FacialSculptAndNoseState

    internal val betaV82EyelidEyeIntegrationState = mutableStateOf(true)
    var betaV82EyelidEyeIntegration: Boolean by betaV82EyelidEyeIntegrationState

    internal val betaV82OpenMouthAndSkinState = mutableStateOf(true)
    var betaV82OpenMouthAndSkin: Boolean by betaV82OpenMouthAndSkinState

    // v83.0 Major Procedural Anatomical Facial Sculpt Overhaul (ON by default in UI as selectable fallback beneath v84)
    internal val betaV83AnatomicalFaceSculptState = mutableStateOf(true)
    var betaV83AnatomicalFaceSculpt: Boolean by betaV83AnatomicalFaceSculptState

    // v84.0 Unified 3D Craniofacial-Cervical SDF & Feature-Conforming Quad-Loop Topology (ON by default; v83 remains the fallback when toggled OFF)
    internal val betaV84CraniofacialSdfState = mutableStateOf(true)
    var betaV84CraniofacialSdf: Boolean by betaV84CraniofacialSdfState

    // Beta "Heads" picker: Original v84 = the v84 head as of commit 1d9e4d2 (only meaningful while v84 is on)
    internal val betaV84OriginalState = mutableStateOf(false)
    var betaV84Original: Boolean by betaV84OriginalState

    // Beta "Heads" picker: Recoverable pre-refinement Refined v84 baseline snapshot
    internal val betaV84RefinedBaselineState = mutableStateOf(false)
    var betaV84RefinedBaseline: Boolean by betaV84RefinedBaselineState

    // Beta "Heads" picker: MakeHuman head (assets/heads/makehuman), shown on top of the v84 path
    internal val betaMakeHumanHeadState = mutableStateOf(false)
    var betaMakeHumanHead: Boolean by betaMakeHumanHeadState

    /** Head currently selected in the Beta "Heads" picker; LEGACY when no head beta is on. */
    val headVariant: HeadVariant
        get() = headVariantFor(
            betaV84CraniofacialSdf,
            betaV83AnatomicalFaceSculpt,
            betaV84Original,
            betaMakeHumanHead,
            betaV84RefinedBaseline
        )

    fun selectHeadVariant(v: HeadVariant) {
        val f = v.toFlags()
        betaV84CraniofacialSdf = f.v84
        betaV83AnatomicalFaceSculpt = f.v83
        betaV84Original = f.v84Original
        betaMakeHumanHead = f.makeHuman
        betaV84RefinedBaseline = f.v84RefinedBaseline
    }

    /** Effective vulva elastic resistance (0f when toggled OFF while preserving last slider value). */
    val effectiveVulvaElasticity: Float
        get() = if (betaVulvaElasticityEnabled) {
            betaVulvaElasticity.coerceIn(0f, VULVA_ELASTIC_MAX_RESISTANCE)
        } else {
            0f
        }

    /** Effective breast size boost (0f when toggled OFF while preserving last slider value). */
    val effectiveBreastSizeBoost: Float
        get() = if (betaBreastSizeBoostEnabled) {
            betaBreastSizeBoost.coerceIn(0f, 0.50f)
        } else {
            0f
        }

    /** Effective vulvar mucosal pinkness shift (0f when toggled OFF while preserving last slider value). */
    val effectiveMucosalPinkness: Float
        get() = if (betaV3MucosalPinkness) {
            betaV3MucosalPinknessStrength.coerceIn(0f, 1f)
        } else {
            0f
        }

    /**
     * Turns OFF every Beta Lab toggle across all 3 tabs and resets standalone 0–100% sliders
     * (Inner tissue sheen, Rounder vaginal opening, Peak wetness intensity) back to 0%, while
     * preserving toggle-gated strength slider values so re-enabling any toggle restores the user's prior tuning.
     */
    fun disableAllBetaToggles() {
        astra = AstraOptions()
        betaV3OrganicContinuity = false
        betaV3SoftPigmentation = false
        betaV3AnatomicalAsymmetry = false
        betaV3RegionalSurfaceDetail = false
        betaV3LabialVestibuleBlend = false
        betaV3IntricateLabiaFolds = false
        betaV3MedialRootContinuity = false
        betaV3HoodMonsBlend = false
        betaV3HoodMonsUpperBlend = false
        vulvaRealism = VulvaRealism()
        betaV3InnerTissueSheenStrength = 0f
        betaV3IntroitusRoundness = 0f
        betaV3PeakWetnessIntensity = 0f
        betaV3MucosalPinkness = false
        betaVulvaElasticityEnabled = false
        betaBreastSizeBoostEnabled = false
        betaLifeEyeMicrosaccades = false
        betaLifeDoubleBlinking = false
        betaLifeHeadRepositioning = false
        betaLifeDeepBreathsSighs = false
        betaLifeShoulderRelaxation = false
        betaLifeFacialExpressions = false
        betaLife2EyelidTracking = false
        betaLife2AsymmetricBlinking = false
        betaLife2GazeAnticipation = false
        betaLife2SubtleSwallowing = false
        betaLife2PosturalSettling = false
        betaLife2BreathFaceCoupling = false
        betaLife2LivingWarmth = false
        betaLife2ShowHeartRate = false
        betaRealismLayeredHair = false
        betaRealismEyesAndLashes = false
        betaRealismContactShadows = false
        betaRealismDynamicCreases = false
        betaRealismFacialMicro = false
        betaRealismSurfaceMicro = false
        betaRealismHipThighSwing = false
        betaRealismUpperThighPivot = false
        betaRealismFullFrontThigh = false
        betaRealismProximalMedialThighVolume = false
        betaRealismSdfThighOwnership = false
        betaRealismCleanSdfThighRing = false
        betaRealismGlutealFemoralContinuity = false
        betaRealismInferomedialGlutealCoupling = false
        betaRealismPelvicSeamContinuity = false
        betaRealismInferiorGlutealReconcile = false
        betaRealismCoreMaskSmoothAndGluteCurve = false
        betaRealismKneeDeformationCorrection = false
        betaRealismJointVolumePreservation = false
        betaRealismPerinealProportion = false
        betaRealismInferomedialGlutealVolume = false
        betaRealismDistributedGlutealVolume = false
        betaDiagThighWeightHeatmap = false
        betaDiagThighWeightMode = 0
        betaDiagWireframe = false
        betaDiagDeformStage = 0
        betaEventGesturesEnabled = false
        betaRealismRelaxedHands = false
        betaRealismSoftRestingEyes = false
        betaV4SculptedHair = false
        betaV4FacialStructure = false
        betaV4EyesAndEyelids = false
        betaV4MouthAndJaw = false
        betaV4ProceduralSkin = false
        betaV5NaturalHair = false
        betaV5PortraitFace = false
        betaClassicFacePolish = false
        betaV81EyelidAndEyeRealism = false
        betaV81NoseAndLipMouth = false
        betaV81FacialContourAndSkin = false
        betaV82FacialSculptAndNose = false
        betaV82EyelidEyeIntegration = false
        betaV82OpenMouthAndSkin = false
        betaV83AnatomicalFaceSculpt = false
        betaV84CraniofacialSdf = false
        betaV84Original = false
        betaV84RefinedBaseline = false
        betaMakeHumanHead = false
    }

    // --- Live touch telemetry for Talk to Blossom (Alpha) body-state awareness ---
    var lastTouchedRegionLabel: String = "none"
    var lastTouchActionType: String = "none"
    var lastTouchedRegionMs: Long = 0L
    var isTouchOngoing: Boolean = false

    fun recordTouchTelemetry(
        regionLabel: String,
        actionType: String,
        isOngoing: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ) {
        lastTouchedRegionLabel = regionLabel
        lastTouchActionType = actionType
        lastTouchedRegionMs = nowMs
        isTouchOngoing = isOngoing
    }

    fun clearOngoingTouch() {
        isTouchOngoing = false
    }

    /**
     * Captures a point-in-time snapshot of Blossom's live posture, touch recency, and physiology
     * for context-aware conversational replies.
     */
    fun captureBodyContextSnapshot(
        selectedPartName: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ): BlossomBodyContextSnapshot {
        val phase = when {
            peakEpisodeActive -> "peak_climax"
            peakPreEventActive -> "pre_event_buildup"
            peakPostCooldownActive -> "post_peak_recovery"
            else -> "resting"
        }
        val elapsedSec = if (lastTouchedRegionMs > 0L && nowMs >= lastTouchedRegionMs) {
            ((nowMs - lastTouchedRegionMs) / 1000L).toInt()
        } else {
            null
        }
        return BlossomBodyContextSnapshot(
            selfSpreadActive = blossomSpreadPoseActive || selfSpreadPose > 0.45f ||
                (leftArmPose == BlossomArmPose.SPREAD_LABIA_2H && rightArmPose == BlossomArmPose.SPREAD_LABIA_2H) ||
                leftArmPose == BlossomArmPose.SPREAD_LABIA_1H_V ||
                rightArmPose == BlossomArmPose.SPREAD_LABIA_1H_V,
            outerLabiaSpread = max(leftOuterSpread, rightOuterSpread).coerceIn(0f, 1f),
            innerLabiaOpen = max(leftInnerOpen, rightInnerOpen).coerceIn(0f, 1f),
            hoodRetraction = hoodRetraction.coerceIn(0f, 1f),
            leftLegSpread = (leftLegSpread + settleLegL).coerceIn(-1f, 1f),
            rightLegSpread = (rightLegSpread + settleLegR).coerceIn(-1f, 1f),
            headTurn = (headTurn + idleHeadTurn + settleHeadTurn + peakHeadTurn).coerceIn(-1f, 1f),
            headPitch = (headPitch + idleHeadPitch + settleHeadPitch + peakHeadPitch).coerceIn(-1f, 1f),
            eyeGazeX = (eyeGazeX + anticipationGazeX + peakEyeGazeX).coerceIn(-1f, 1f),
            eyeGazeY = (eyeGazeY + anticipationGazeY + peakEyeGazeY).coerceIn(-1f, 1f),
            mouthOpen = max(peakMouthOpen, manualMouthOpen).coerceIn(0f, 1f),
            eyesClosed = eyesHeldClosed || max(eyeBlink, eyeBlinkR) > 0.65f,
            heartRateBpm = heartRateBpm,
            touchStimulus = touchStimulus,
            arousalWetness = arousalWetness,
            peakPhase = phase,
            lastTouchedRegion = lastTouchedRegionLabel,
            lastTouchAction = lastTouchActionType,
            secondsSinceLastTouch = elapsedSec,
            isTouchOngoing = isTouchOngoing,
            selectedPartName = selectedPartName,
            isFullBodyView = showExperimentalLegs,
            camZoom = camZoom,
            leftArmPose = if (leftBackArm != null && !allFoursMode) "posed" else leftArmPose.wireLabel,
            rightArmPose = if (rightBackArm != null && !allFoursMode) "posed" else rightArmPose.wireLabel,
            clitoralEngorgement = clitoralEngorgement,
            leftLegExtended = leftLegExtend > 0.45f,
            rightLegExtended = rightLegExtend > 0.45f,
            allFours = allFoursMode,
            sitUp = if (allFoursMode) 0f else sitUp.coerceIn(0f, 1f),
            frogLegs = if (allFoursMode) 0f else frogLegs.coerceIn(0f, 1f),
            toesTucked = allFoursMode && toesTucked
        )
    }
}
// AI Studio sync refresh 2026-12-22
