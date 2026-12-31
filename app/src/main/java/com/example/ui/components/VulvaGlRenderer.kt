package com.example.ui.components

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.Matrix
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.view.TextureView
import android.view.View
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import java.util.IdentityHashMap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class VulvaCamera3D(
    val yawDeg: Float = 0f,
    val pitchDeg: Float = 5f,
    val zoom: Float = 1.0f,
    val targetY: Float = 0.02f,
    val targetZ: Float = 0.08f,
    val targetX: Float = 0f,
    val fovDeg: Float = VulvaGlTextureView.DEFAULT_FOV_DEG,
    val allFours: Boolean = false,
    /** On all fours, what she rests on ([Ground]): the camera's up and forward follow it (null: the exam table). */
    val ground: Ground? = null
)

internal fun VulvaCamera3D.orbitRadius(): Float =
    (CAMERA_BASE_DISTANCE / zoom.coerceIn(0.10f, 1.95f)) * VulvaGlTextureView.fovDistanceCompensation(fovDeg)

internal const val CAMERA_BASE_DISTANCE = 2.82f

data class VulvaTouchGlow(
    val normX: Float = 0.5f,
    val normY: Float = 0.5f,
    val intensity: Float = 0f,
    val color: Color = Color(0xFFFFD1DC)
)

data class BlossomHairStyle(
    val name: String,
    val baseColor: Color,
    val highlightColor: Color,
    val sheenColor: Color
)

val BlossomHairStyles = listOf(
    BlossomHairStyle(
        name = "Jet Black",
        baseColor = Color(0xFF161314),
        highlightColor = Color(0xFF2D2527),
        sheenColor = Color(0xFFAAB0C2)
    ),
    BlossomHairStyle(
        name = "Dark Espresso",
        baseColor = Color(0xFF231814),
        highlightColor = Color(0xFF452E22),
        sheenColor = Color(0xFFC2A492)
    ),
    BlossomHairStyle(
        name = "Chestnut Brown",
        baseColor = Color(0xFF3E2417),
        highlightColor = Color(0xFF7A4B2E),
        sheenColor = Color(0xFFDFB898)
    ),
    BlossomHairStyle(
        name = "Warm Auburn",
        baseColor = Color(0xFF5A2516),
        highlightColor = Color(0xFFA24A28),
        sheenColor = Color(0xFFF0BE96)
    ),
    BlossomHairStyle(
        name = "Honey Blonde",
        baseColor = Color(0xFF8B6739),
        highlightColor = Color(0xFFD5AE6E),
        sheenColor = Color(0xFFFFECC8)
    ),
    BlossomHairStyle(
        name = "Platinum Blonde",
        baseColor = Color(0xFFB4A38B),
        highlightColor = Color(0xFFE7DBC6),
        sheenColor = Color(0xFFFFFAF0)
    )
)

data class BlossomEyeColor(
    val name: String,
    val irisBase: Color,
    val irisInner: Color,
    val limbalRing: Color
)

val BlossomEyeColors = listOf(
    BlossomEyeColor(
        name = "Ocean Blue",
        irisBase = Color(0xFF2D6FA3),
        irisInner = Color(0xFF7FA39E),
        limbalRing = Color(0xFF0A1B30)
    ),
    BlossomEyeColor(
        name = "Emerald Green",
        irisBase = Color(0xFF2B7A50),
        irisInner = Color(0xFFB89640),
        limbalRing = Color(0xFF0C2618)
    ),
    BlossomEyeColor(
        name = "Warm Hazel",
        irisBase = Color(0xFF6B7034),
        irisInner = Color(0xFFC48638),
        limbalRing = Color(0xFF222110)
    ),
    BlossomEyeColor(
        name = "Honey Amber",
        irisBase = Color(0xFFB47428),
        irisInner = Color(0xFFE4AC4C),
        limbalRing = Color(0xFF331D0A)
    ),
    BlossomEyeColor(
        name = "Chestnut Brown",
        irisBase = Color(0xFF7A4422),
        irisInner = Color(0xFFB8743E),
        limbalRing = Color(0xFF261208)
    ),
    BlossomEyeColor(
        name = "Soft Violet-Gray",
        irisBase = Color(0xFF646C92),
        irisInner = Color(0xFFA8AEC4),
        limbalRing = Color(0xFF1C2034)
    )
)

/** Beta Heads picker: value of the shader's uHeadOriginal uniform (1 = shade the head as Original v84). */
internal fun headOriginalUniform(deform: VulvaDeformationState, legsMode: Boolean): Float =
    // Only while the v84 head is actually shown: portrait face / v83 / non-legs scenes fall back exactly as Refined
    if (legsMode && deform.betaV84Original && deform.betaV84CraniofacialSdf && !deform.betaV5PortraitFace) 1.0f else 0.0f

/**
 * TextureView-backed OpenGL ES 2.0 renderer using EGL14.
 * Features multi-octave procedural dermal pore & labial crease normal mapping,
 * dual-scatter skin Subsurface Scattering (SSS), micro-specular oil breakup,
 * wet dual-lobe mucosal BRDF, and studio gynecological exam lighting.
 */

class VulvaGlTextureView(
    context: Context,
    private val onGlError: () -> Unit
) : TextureView(context), TextureView.SurfaceTextureListener {

    @Volatile
    var deformationState: VulvaDeformationState = VulvaDeformationState()

    @Volatile
    var cameraState: VulvaCamera3D = VulvaCamera3D()

    @Volatile
    var toneStyle: VulvaToneStyle = VulvaToneStyles[1]

    @Volatile
    var hairStyle: BlossomHairStyle = BlossomHairStyles[2]

    @Volatile
    var eyeColor: BlossomEyeColor = BlossomEyeColors[0]

    @Volatile
    var pubicHairAmount: Float = 0.45f

    @Volatile
    var touchGlow: VulvaTouchGlow = VulvaTouchGlow()

    @Volatile
    var dramaticSideLight: Boolean = false

    @Volatile
    var showExperimentalLegs: Boolean = true

    @Volatile
    var touchStimulus: Float = 0f

    @Volatile
    var heartRateBpm: Float = RESTING_HEART_RATE_BPM

    @Volatile
    var peakBreathActive: Boolean = false

    /** Settings "Natural movement" ([NaturalMotion]); while [naturalMovementCalm] it adds nothing new. */
    @Volatile
    var naturalMovement: Boolean = false

    @Volatile
    var naturalMovementCalm: Boolean = false

    /** Settings "Muscles that firm" ([MuscleFirming]). */
    @Volatile
    var firmMuscles: Boolean = false

    /** Whether her left or right arm is under a finger. */
    @Volatile
    var leftArmHeld: Boolean = false

    @Volatile
    var rightArmHeld: Boolean = false

    @Volatile
    var postPeakSighToken: Int = 0

    @Volatile
    var postPeakSighCount: Int = 2

    @Volatile
    private var lastAppliedDeformation: VulvaDeformationState? = null

    @Volatile
    private var lastAppliedLegsMode: Boolean? = null

    @Volatile
    private var lastDrawnCameraState: VulvaCamera3D? = null

    private class GlMeshVbo(
        val vboId: Int,
        val iboId: Int,
        var uploadedVertexVersion: Int = -1,
        var uploadedIndexVersion: Int = -1,
        var wireframeIboId: Int = 0,
        var wireframeIndexCount: Int = 0,
        var boundaryIboId: Int = 0,
        var boundaryIndexCount: Int = 0,
        var diagLineIndexVersion: Int = -1
    )

    private class ShaderProgramHandles(val programId: Int) {
        val uNoiseTexLoc = GLES20.glGetUniformLocation(programId, "uNoiseTex")
        val uHeadTexLoc = GLES20.glGetUniformLocation(programId, "uHeadTex")
        val uTexModeLoc = GLES20.glGetUniformLocation(programId, "uTexMode")
        val uTexSkinMeanLoc = GLES20.glGetUniformLocation(programId, "uTexSkinMean")
        val uMvpLoc = GLES20.glGetUniformLocation(programId, "uMvp")
        val uModelLoc = GLES20.glGetUniformLocation(programId, "uModel")
        val uCamPosLoc = GLES20.glGetUniformLocation(programId, "uCamPos")
        val uPixelSlopeLoc = GLES20.glGetUniformLocation(programId, "uPixelSlope")
        val uLeftElbowPosLoc = GLES20.glGetUniformLocation(programId, "uLeftElbowPos")
        val uRightElbowPosLoc = GLES20.glGetUniformLocation(programId, "uRightElbowPos")
        val uSkinBaseLoc = GLES20.glGetUniformLocation(programId, "uSkinBase")
        val uSkinShadowLoc = GLES20.glGetUniformLocation(programId, "uSkinShadow")
        val uMucosaBaseLoc = GLES20.glGetUniformLocation(programId, "uMucosaBase")
        val uMucosaDeepLoc = GLES20.glGetUniformLocation(programId, "uMucosaDeep")
        val uTouchPosLoc = GLES20.glGetUniformLocation(programId, "uTouchPos")
        val uTouchColorLoc = GLES20.glGetUniformLocation(programId, "uTouchColor")
        val uTouchIntensityLoc = GLES20.glGetUniformLocation(programId, "uTouchIntensity")
        val uStretchLoc = GLES20.glGetUniformLocation(programId, "uStretch")
        val uLightModeLoc = GLES20.glGetUniformLocation(programId, "uLightMode")
        val uAllFoursModeLoc = GLES20.glGetUniformLocation(programId, "uAllFoursMode")
        val uGroundTurnLoc = GLES20.glGetUniformLocation(programId, "uGroundTurn")
        val uDrapeAlphaLoc = GLES20.glGetUniformLocation(programId, "uDrapeAlpha")
        val uSupportLoc = GLES20.glGetUniformLocation(programId, "uSupport")
        val uAfWarpLoc = GLES20.glGetUniformLocation(programId, "uAfWarp")
        val uOnBackTiltLoc = GLES20.glGetUniformLocation(programId, "uOnBackTilt")
        val uJointLoc = GLES20.glGetUniformLocation(programId, "uJoint")
        val uAfTrunkLoc = GLES20.glGetUniformLocation(programId, "uAfTrunk")
        val uFreePoseLoc = GLES20.glGetUniformLocation(programId, "uFreePose")
        val uBackAxisLoc = GLES20.glGetUniformLocation(programId, "uBackAxis")
        val uBackTipLoc = GLES20.glGetUniformLocation(programId, "uBackTip")
        val uNeckLoc = GLES20.glGetUniformLocation(programId, "uNeck")
        val uOnBackTiltALoc = GLES20.glGetUniformLocation(programId, "uOnBackTiltA")
        val uOnBackTiltBLoc = GLES20.glGetUniformLocation(programId, "uOnBackTiltB")
        val uAfLegsLoc = GLES20.glGetUniformLocation(programId, "uAfLegs")
        val uAfTurnLightLoc = GLES20.glGetUniformLocation(programId, "uAfTurnLight")
        val uAfBackLoc = GLES20.glGetUniformLocation(programId, "uAfBack")
        val uSitUpLoc = GLES20.glGetUniformLocation(programId, "uSitUp")
        val uMaterialTypeLoc = GLES20.glGetUniformLocation(programId, "uMaterialType")
        val uHairBaseLoc = GLES20.glGetUniformLocation(programId, "uHairBase")
        val uHairHighlightLoc = GLES20.glGetUniformLocation(programId, "uHairHighlight")
        val uHairSheenLoc = GLES20.glGetUniformLocation(programId, "uHairSheen")
        val uEyeBaseLoc = GLES20.glGetUniformLocation(programId, "uEyeBase")
        val uEyeInnerLoc = GLES20.glGetUniformLocation(programId, "uEyeInner")
        val uEyeLimbalLoc = GLES20.glGetUniformLocation(programId, "uEyeLimbal")
        val uPubicHairLoc = GLES20.glGetUniformLocation(programId, "uPubicHair")
        val uAllowPubicHairLoc = GLES20.glGetUniformLocation(programId, "uAllowPubicHair")
        val uBreathChestLoc = GLES20.glGetUniformLocation(programId, "uBreathChest")
        val uBreathAbdomenLoc = GLES20.glGetUniformLocation(programId, "uBreathAbdomen")
        val uAllowBreathingLoc = GLES20.glGetUniformLocation(programId, "uAllowBreathing")
        val uHandBreathWeightLoc = GLES20.glGetUniformLocation(programId, "uHandBreathWeight")
        val uHandBreathOffsetLLoc = GLES20.glGetUniformLocation(programId, "uHandBreathOffsetL")
        val uHandBreathOffsetRLoc = GLES20.glGetUniformLocation(programId, "uHandBreathOffsetR")
        val uLeftWristPosLoc = GLES20.glGetUniformLocation(programId, "uLeftWristPos")
        val uRightWristPosLoc = GLES20.glGetUniformLocation(programId, "uRightWristPos")
        val uBodyRealismLoc = GLES20.glGetUniformLocation(programId, "uBodyRealism")
        val uSoftShouldersLoc = GLES20.glGetUniformLocation(programId, "uSoftShoulders")
        val uBetaSmoothNeckSeamLoc = GLES20.glGetUniformLocation(programId, "uBetaSmoothNeckSeam")
        val uBetaSoftHairLoc = GLES20.glGetUniformLocation(programId, "uBetaSoftHair")
        val uBetaSmoothBodyHoleLoc = GLES20.glGetUniformLocation(programId, "uBetaSmoothBodyHole")
        val uSmoothBodyHoleOvalRLoc = GLES20.glGetUniformLocation(programId, "uSmoothBodyHoleOvalR")
        val uInferiorGlutealReconcileLoc = GLES20.glGetUniformLocation(programId, "uInferiorGlutealReconcile")
        val uArchAlphaPassLoc = GLES20.glGetUniformLocation(programId, "uArchAlphaPass")
        val uBetaWarmTransitionZoneLoc = GLES20.glGetUniformLocation(programId, "uBetaWarmTransitionZone")
        val uBetaRefineInnerLabiaLoc = GLES20.glGetUniformLocation(programId, "uBetaRefineInnerLabia")
        val uBetaV2NaturalPelvicFinishLoc = GLES20.glGetUniformLocation(programId, "uBetaV2NaturalPelvicFinish")
        val uShoulderRelaxLLoc = GLES20.glGetUniformLocation(programId, "uShoulderRelaxL")
        val uShoulderRelaxRLoc = GLES20.glGetUniformLocation(programId, "uShoulderRelaxR")
        val uBetaLifeWarmthLoc = GLES20.glGetUniformLocation(programId, "uBetaLifeWarmth")
        val uBetaV3SoftPigmentationLoc = GLES20.glGetUniformLocation(programId, "uBetaV3SoftPigmentation")
        val uBetaV3RegionalMaterialLoc = GLES20.glGetUniformLocation(programId, "uBetaV3RegionalMaterial")
        val uBetaV3LabialVestibuleBlendLoc = GLES20.glGetUniformLocation(programId, "uBetaV3LabialVestibuleBlend")
        val uBetaV3IntricateLabiaFoldsLoc = GLES20.glGetUniformLocation(programId, "uBetaV3IntricateLabiaFolds")
        val uBetaV3MedialRootContinuityLoc = GLES20.glGetUniformLocation(programId, "uBetaV3MedialRootContinuity")
        val uIsLabiaArchMeshLoc = GLES20.glGetUniformLocation(programId, "uIsLabiaArchMesh")
        val uBetaRealismFlags1Loc = GLES20.glGetUniformLocation(programId, "uBetaRealismFlags1")
        val uBetaRealismFlags2Loc = GLES20.glGetUniformLocation(programId, "uBetaRealismFlags2")
        val uBetaRealismPoseLoc = GLES20.glGetUniformLocation(programId, "uBetaRealismPose")
        val uBetaRealismFlags3Loc = GLES20.glGetUniformLocation(programId, "uBetaRealismFlags3")
        val uInvHeadMatrixLoc = GLES20.glGetUniformLocation(programId, "uInvHeadMatrix")
        val uIsGlansMeshLoc = GLES20.glGetUniformLocation(programId, "uIsGlansMesh")
        val uBetaV3SheenWetnessLoc = GLES20.glGetUniformLocation(programId, "uBetaV3SheenWetness")
        val uBetaV3MucosalPinknessLoc = GLES20.glGetUniformLocation(programId, "uBetaV3MucosalPinkness")
        val uBetaV4FaceHairLoc = GLES20.glGetUniformLocation(programId, "uBetaV4FaceHair")
        val uBetaV5FlagsLoc = GLES20.glGetUniformLocation(programId, "uBetaV5Flags")
        val uBetaClassicFacePolishLoc = GLES20.glGetUniformLocation(programId, "uBetaClassicFacePolish")
        val uBetaV81FlagsLoc = GLES20.glGetUniformLocation(programId, "uBetaV81Flags")
        val uHeadOriginalLoc = GLES20.glGetUniformLocation(programId, "uHeadOriginal")
        val uVulvaExperimentalLoc = GLES20.glGetUniformLocation(programId, "uVulvaExperimental")
        val uVulvaRealism2Loc = GLES20.glGetUniformLocation(programId, "uVulvaRealism2")
        val uVestDetailLoc = GLES20.glGetUniformLocation(programId, "uVestDetail")
        val uVulvaRefineLoc = GLES20.glGetUniformLocation(programId, "uVulvaRefine")
        val uHoodApexYLoc = GLES20.glGetUniformLocation(programId, "uHoodApexY")
        val uVaginalCanalLoc = GLES20.glGetUniformLocation(programId, "uVaginalCanal")
        val uSpecLightLoc = GLES20.glGetUniformLocation(programId, "uSpecLight")
        val uSpecLightDirLoc = GLES20.glGetUniformLocation(programId, "uSpecLightDir")
        val uRefinedHeadLoc = GLES20.glGetUniformLocation(programId, "uRefinedHead")
        val uPortraitDetailLoc = GLES20.glGetUniformLocation(programId, "uPortraitDetail")
        val uNoseLiftLoc = GLES20.glGetUniformLocation(programId, "uNoseLift")
        val uHeadrestCompressionLoc = GLES20.glGetUniformLocation(programId, "uHeadrestCompression")
        val uBetaV82FlagsLoc = GLES20.glGetUniformLocation(programId, "uBetaV82Flags")
        val uMeshSurfaceFlagsLoc = GLES20.glGetUniformLocation(programId, "uMeshSurfaceFlags")
        val uLeftHeelShadowLoc = GLES20.glGetUniformLocation(programId, "uLeftHeelShadow")
        val uRightHeelShadowLoc = GLES20.glGetUniformLocation(programId, "uRightHeelShadow")
        val uLeftCalfShadowLoc = GLES20.glGetUniformLocation(programId, "uLeftCalfShadow")
        val uRightCalfShadowLoc = GLES20.glGetUniformLocation(programId, "uRightCalfShadow")
        val uDiagWeightHeatmapLoc = GLES20.glGetUniformLocation(programId, "uDiagWeightHeatmap")
        val uFaceExprLoc = GLES20.glGetUniformLocation(programId, "uFaceExpr")
        var frameStamp: Long = -1L
    }

    private class RenderSession(
        val generation: Int,
        val surface: SurfaceTexture,
        val thread: HandlerThread,
        val handler: Handler
    ) {
        var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        var programId: Int = 0
        var cutoutHandles: ShaderProgramHandles? = null
        var opaqueSkinHandles: ShaderProgramHandles? = null
        var opaqueNonSkinHandles: ShaderProgramHandles? = null
        var noiseTexId: Int = 0
        var ownedSceneMesh: VulvaAnatomySceneMesh? = null
        var glReleased: Boolean = false
        @Volatile
        var teardownPosted: Boolean = false
        var surfaceToRelease: SurfaceTexture? = null
        val renderScheduled = java.util.concurrent.atomic.AtomicBoolean(false)
        val pendingRenderRequested = java.util.concurrent.atomic.AtomicBoolean(false)
        var breathTickerScheduled: Boolean = false
        val meshVbos: IdentityHashMap<DynamicGlMesh, GlMeshVbo> = IdentityHashMap()
        var archAlphaVboId: Int = 0
        var archAlphaVersion: Int = -1
        var archCcwIboId: Int = 0
        var archCoreIboId: Int = 0
        var archSkirtIboId: Int = 0
        var archSplitVersion: Int = -1
        var vulvaPatchInteriorIboId: Int = 0
        var vulvaPatchSeamIboId: Int = 0
        var bodyBindHoleVboId: Int = 0
        var bodyBindHoleVersion: Int = -1
        var vulvaPatchBindVboId: Int = 0
        var vulvaPatchBindVersion: Int = -1
        val staticAttributeVbos: IdentityHashMap<DynamicGlMesh, Int> = IdentityHashMap()
        var makeHumanSkinTexId: Int = 0
        var makeHumanLashTexId: Int = 0
        var makeHumanTexFailed: Boolean = false
        var drawRunnable: Runnable? = null
    }

    private val sessionLock = Any()
    private var activeSession: RenderSession? = null

    private val aPosLoc = ATTR_POS
    private val aNormalLoc = ATTR_NORMAL
    private val aMatLoc = ATTR_MAT
    private val aArchAlphaLoc = ATTR_ARCH_ALPHA
    private val aBodyBindHoleLoc = ATTR_BODY_BIND_HOLE
    private val aUvLoc = ATTR_UV
    private var frameCounter = 0L
    private var lastFrameDurationMs = 0L

    private var surfaceWidth = 1
    private var surfaceHeight = 1
    @Volatile
    private var isGlReady = false

    @Volatile
    private var isHostVisible = true

    @Volatile
    private var isHostPaused = false

    @Volatile
    private var renderGeneration = 0

    @Volatile
    var breathPhase: Float = 0f
    var arousalTricklePhase: Float = 0f
    private var smoothedStimulus = 0f
    private var lastBreathTimeNs = 0L
    // Her answers to a movement (GL thread only)
    private val naturalMotion = NaturalMotion()
    private var naturalMotionLastNs = 0L
    // Subtle secondary hair motion spring driven by head rotation velocity & tilt gravity (GL thread only)
    private var hairSpringLastNs = 0L
    private var hairSpringInit = false
    private var hairPrevHeadTurn = 0f
    private var hairPrevHeadPitch = 0f
    private var hairPrevHeadRoll = 0f
    private var hairSwayPosX = 0f
    private var hairSwayPosY = 0f
    private var hairSwayVelX = 0f
    private var hairSwayVelY = 0f
    private var lastAppliedEffectiveDeformation: VulvaDeformationState? = null
    // Reusable per-frame output buffers to avoid heap allocations on the GL render thread
    private val camPosOut = FloatArray(3)
    private val breathDispOut = FloatArray(2)
    private val handOffLOut = FloatArray(3)
    private val handOffROut = FloatArray(3)
    private val meshSurfFlagsOut = FloatArray(4)
    private var cachedInvHeadTurn = Float.NaN
    private var cachedInvHeadPitch = Float.NaN
    private var cachedInvHeadRoll = Float.NaN
    private var cachedInvHeadV84 = false
    private var cachedMhSkinMeanMeta: Any? = null
    private val cachedMhSkinMeanSrgb = FloatArray(3)
    private val breathRng = kotlin.random.Random(System.nanoTime())
    private var lastDeepBreathEnabled = false
    private var breathCycleFreqMul = 1.0f
    private var breathCycleDepthMul = 1.0f
    private var breathCycleIsSigh = false
    private var cyclesUntilNextSigh = 2
    private var lastPeakBreathActive = false
    private var peakCycleFreqHz = 0.78f
    private var peakCycleDepthMul = 1.48f
    private var lastHandledPostPeakSighToken = 0
    private var pendingPostPeakSighs = 0
    private var totalPostPeakSighs = 3
    private var inPostPeakSigh = false

    private val breathTicker = Runnable {
        val session = synchronized(sessionLock) {
            val s = activeSession
            if (s != null && !s.teardownPosted && !s.glReleased) s else null
        } ?: return@Runnable
        session.breathTickerScheduled = false
        if (isGlReady && isHostVisible && !isHostPaused && showExperimentalLegs) {
            drawFrameInternal(session)
        }
    }

    private var sceneMesh: VulvaAnatomySceneMesh? = null

    private val modelMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val invHeadMatrix = FloatArray(16)
    private val supportUniform = FloatArray(3)
    private val groundTurnUniform = FloatArray(9)
    private val groundTurnScratch = FloatArray(9)
    /** Her elbows and wrists (left, right each) as written, and where the bed is shaded for them ([LyingBend.shadowOnBed]). */
    private val drawnArms = FloatArray(12)
    private val lyingArms = FloatArray(12)
    private val armShadowScratch = FloatArray(3)
    private val identityMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }

    init {
        isOpaque = true
        surfaceTextureListener = this
    }

    private fun currentActiveSession(): RenderSession? = synchronized(sessionLock) {
        val s = activeSession
        if (s != null && !s.teardownPosted && !s.glReleased) s else null
    }

    fun requestFrame() {
        val session = currentActiveSession() ?: return
        if (isHostPaused || !isHostVisible) return
        session.pendingRenderRequested.set(true)
        if (session.renderScheduled.compareAndSet(false, true)) {
            val runnable = session.drawRunnable ?: Runnable {
                if (session.generation != renderGeneration || session.teardownPosted) {
                    session.pendingRenderRequested.set(false)
                    session.renderScheduled.set(false)
                    return@Runnable
                }
                session.pendingRenderRequested.set(false)
                if (session.breathTickerScheduled) {
                    session.handler.removeCallbacks(breathTicker)
                    session.breathTickerScheduled = false
                }
                drawFrameInternal(session)
                session.renderScheduled.set(false)
                // Guarantee the latest UI state (e.g. final reopened eyeBlink == 0f frame in Face view
                // where breathTicker is inactive) can NEVER be dropped by a coalesced redraw race.
                val stateChangedDuringDraw = session.pendingRenderRequested.get() ||
                    deformationState != lastAppliedDeformation ||
                    showExperimentalLegs != lastAppliedLegsMode ||
                    cameraState != lastDrawnCameraState
                if (stateChangedDuringDraw && isGlReady && isHostVisible && !isHostPaused &&
                    session.generation == renderGeneration && !session.teardownPosted
                ) {
                    requestFrame()
                }
            }.also { session.drawRunnable = it }
            session.handler.post(runnable)
        }
    }

    fun setRenderingPaused(paused: Boolean) {
        if (isHostPaused == paused) return
        isHostPaused = paused
        val session = currentActiveSession() ?: return
        if (paused) {
            session.handler.removeCallbacks(breathTicker)
            session.breathTickerScheduled = false
        } else if (isGlReady && isHostVisible) {
            lastBreathTimeNs = System.nanoTime()
            requestFrame()
        }
    }

    fun shutdown() {
        requestSessionTeardown(surfaceToRelease = null)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateHostVisibility(visibility == View.VISIBLE && this.visibility == View.VISIBLE)
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateHostVisibility(windowVisibility == View.VISIBLE && this.visibility == View.VISIBLE && visibility == View.VISIBLE)
    }

    override fun onDetachedFromWindow() {
        updateHostVisibility(false)
        requestSessionTeardown(surfaceToRelease = null)
        super.onDetachedFromWindow()
    }

    private fun updateHostVisibility(visible: Boolean) {
        if (isHostVisible == visible) return
        isHostVisible = visible
        val session = currentActiveSession() ?: return
        if (!visible) {
            session.handler.removeCallbacks(breathTicker)
            session.breathTickerScheduled = false
        } else if (isGlReady && !isHostPaused) {
            lastBreathTimeNs = System.nanoTime()
            requestFrame()
        }
    }

    private var lastBackbufferDownscaled = false
    @Volatile
    private var isSoftwareRenderer = false
    @Volatile
    private var lastViewWidth = 1
    @Volatile
    private var lastViewHeight = 1

    private fun applyOptimalBackbufferSize(surface: SurfaceTexture, viewWidth: Int, viewHeight: Int) {
        val safeW = viewWidth.coerceAtLeast(1)
        val safeH = viewHeight.coerceAtLeast(1)
        lastViewWidth = safeW
        lastViewHeight = safeH
        val totalPixels = safeW.toLong() * safeH.toLong()
        val pixelBudget = if (isSoftwareRenderer) SOFTWARE_RENDER_BUFFER_PIXELS else MAX_RENDER_BUFFER_PIXELS
        val renderW: Int
        val renderH: Int
        val downscale = totalPixels > pixelBudget
        if (downscale) {
            val scale = sqrt(pixelBudget.toDouble() / totalPixels.toDouble())
            renderW = ((safeW * scale).roundToInt() and 1.inv()).coerceAtLeast(2)
            renderH = ((safeH * scale).roundToInt() and 1.inv()).coerceAtLeast(2)
        } else {
            renderW = safeW
            renderH = safeH
        }
        if (downscale || lastBackbufferDownscaled) {
            try {
                surface.setDefaultBufferSize(renderW, renderH)
            } catch (_: Throwable) {
                // Fallback to native view dimensions if SurfaceTexture rejects resize
            }
            lastBackbufferDownscaled = downscale
        }
        surfaceWidth = renderW
        surfaceHeight = renderH
    }

    private fun displayRefreshPeriodMs(): Long {
        val hz = try {
            display?.refreshRate ?: 60f
        } catch (_: Throwable) {
            60f
        }.let { if (it.isFinite() && it >= 30f) it.coerceIn(60f, 120f) else 60f }
        return (1000f / hz).roundToLong().coerceIn(8L, 16L)
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        applyOptimalBackbufferSize(surface, width, height)
        isHostVisible = windowVisibility == View.VISIBLE && visibility == View.VISIBLE
        startRenderThread(surface)
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        applyOptimalBackbufferSize(surface, width, height)
        val session = currentActiveSession() ?: return
        session.handler.post {
            if (isGlReady && session.generation == renderGeneration && !session.teardownPosted) {
                GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
                drawFrameInternal(session)
            }
        }
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        // Keep SurfaceTexture alive until the GL thread finishes any in-flight frame and calls
        // eglDestroySurface(), preventing Surface queueBuffer(-19 / ENODEV) & EGL_BAD_SURFACE!
        val deferReleaseToGlThread = requestSessionTeardown(surfaceToRelease = surface)
        return !deferReleaseToGlThread
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    private fun startRenderThread(surface: SurfaceTexture) {
        requestSessionTeardown(surfaceToRelease = null)
        // v64.0 Use default priority so big.LITTLE schedulers don't throttle GL pan/zoom onto E-cores
        val thread = HandlerThread("VulvaGlRenderThread", Process.THREAD_PRIORITY_DEFAULT)
        thread.start()
        val handler = Handler(thread.looper)
        val session = synchronized(sessionLock) {
            val generation = ++renderGeneration
            RenderSession(generation, surface, thread, handler).also {
                activeSession = it
            }
        }
        handler.post {
            if (session.generation != renderGeneration || session.teardownPosted) return@post
            val ok = initEglAndShaders(session)
            if (!ok || session.generation != renderGeneration || session.teardownPosted) {
                if (!ok && session.generation == renderGeneration && !session.teardownPosted) {
                    post { onGlError() }
                }
                return@post
            }
            // One-vsync yield after the first clear buffer swap so HWUI finishes initial frame composition
            // before procedural SDF anatomy meshes are generated directly in the active UI configuration.
            handler.postDelayed({
                if (session.generation != renderGeneration || session.teardownPosted ||
                    session.eglSurface == EGL14.EGL_NO_SURFACE
                ) return@postDelayed
                val initDeform = deformationState
                val initLegsMode = showExperimentalLegs
                val acquired = checkoutOrBuildSceneMesh(initDeform, initLegsMode)
                session.ownedSceneMesh = acquired
                sceneMesh = acquired
                lastAppliedEffectiveDeformation = initDeform
                lastAppliedDeformation = initDeform
                lastAppliedLegsMode = initLegsMode
                lastBreathTimeNs = System.nanoTime()
                isGlReady = true
                if (isHostVisible && !isHostPaused && session.generation == renderGeneration && !session.teardownPosted) {
                    drawFrameInternal(session)
                }
            }, 16L)
        }
    }

    /**
     * Initiates safe asynchronous EGL teardown for the current session.
     * Returns true if [surfaceToRelease] ownership was handed to the GL thread (caller must return
     * `false` from `onSurfaceTextureDestroyed` so Android does not destroy the surface prematurely).
     */
    private fun requestSessionTeardown(surfaceToRelease: SurfaceTexture?): Boolean {
        val sessionToTearDown: RenderSession?
        val shouldPostTeardown: Boolean
        val deferredRelease: Boolean

        synchronized(sessionLock) {
            val s = activeSession
            if (s == null || s.glReleased) {
                if (s != null && s.glReleased) activeSession = null
                return false
            }
            if (surfaceToRelease != null && s.surface === surfaceToRelease) {
                s.surfaceToRelease = surfaceToRelease
                deferredRelease = true
            } else {
                deferredRelease = false
            }
            renderGeneration++
            isGlReady = false
            if (!s.teardownPosted) {
                s.teardownPosted = true
                sessionToTearDown = s
                shouldPostTeardown = true
            } else {
                sessionToTearDown = null
                shouldPostTeardown = false
            }
        }

        if (shouldPostTeardown && sessionToTearDown != null) {
            val handler = sessionToTearDown.handler
            handler.removeCallbacksAndMessages(null)
            handler.post {
                sessionToTearDown.breathTickerScheduled = false
                sessionToTearDown.renderScheduled.set(false)
                sessionToTearDown.pendingRenderRequested.set(false)
                releaseGlInternal(sessionToTearDown)
                val toRelease = synchronized(sessionLock) {
                    sessionToTearDown.glReleased = true
                    val surf = sessionToTearDown.surfaceToRelease
                    sessionToTearDown.surfaceToRelease = null
                    if (activeSession === sessionToTearDown) {
                        activeSession = null
                    }
                    surf
                }
                if (toRelease != null) {
                    try {
                        toRelease.release()
                    } catch (_: Throwable) {
                        // Surface already released
                    }
                }
                sessionToTearDown.thread.quitSafely()
            }
        }
        return deferredRelease
    }

    private fun initEglAndShaders(session: RenderSession): Boolean {
        if (session.generation != renderGeneration || session.teardownPosted) return false
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) return false
        session.eglDisplay = display

        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return false

        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        // Prefer 24-bit depth buffer (256x finer depth precision than 16-bit) so thin anatomical
        // shells such as closed eyelids over the eyeball never Z-fight at full-body camera distances;
        // gracefully fall back to 16-bit depth if an EGL driver only exposes 16-bit configs.
        val depthCandidates = intArrayOf(24, 16)
        var chosenConfig: EGLConfig? = null
        for (depthBits in depthCandidates) {
            val configAttribs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_DEPTH_SIZE, depthBits,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_NONE
            )
            numConfigs[0] = 0
            configs[0] = null
            if (EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0) &&
                numConfigs[0] > 0 && configs[0] != null
            ) {
                chosenConfig = configs[0]
                break
            }
        }
        val config = chosenConfig ?: return false

        val contextAttribs = intArrayOf(
            EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
            EGL14.EGL_NONE
        )
        val context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
        if (context == EGL14.EGL_NO_CONTEXT) return false
        session.eglContext = context

        val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
        val eglSurf = EGL14.eglCreateWindowSurface(display, config, session.surface, surfaceAttribs, 0)
        if (eglSurf == EGL14.EGL_NO_SURFACE) return false
        session.eglSurface = eglSurf

        if (!EGL14.eglMakeCurrent(display, eglSurf, eglSurf, context)) return false

        val glRenderer = GLES20.glGetString(GLES20.GL_RENDERER).orEmpty()
        isSoftwareRenderer = glRenderer.contains("SwiftShader", ignoreCase = true) ||
            glRenderer.contains("Android Emulator", ignoreCase = true) ||
            glRenderer.contains("llvmpipe", ignoreCase = true) ||
            glRenderer.contains("softpipe", ignoreCase = true)
        if (isSoftwareRenderer) {
            applyOptimalBackbufferSize(session.surface, lastViewWidth, lastViewHeight)
        }

        // Immediately clear and swap one dark-backdrop frame so SurfaceTexture / SurfaceSyncGroup
        // receives a ready buffer right away before shader compilation and SDF mesh generation.
        if (session.generation != renderGeneration || session.teardownPosted) return false
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
        GLES20.glClearColor(0.11f, 0.085f, 0.085f, 1.0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glFinish()
        if (!EGL14.eglSwapBuffers(display, eglSurf)) return false

        // Upload deterministic 256x256 2-channel 3D value-noise LUT onto GL_TEXTURE1 once per GL context.
        // Replaces 8-hash ALU vnoise3() (~95 ops) with 1 hardware-bilinear texture tap (~6 ops).
        val noiseTexIds = IntArray(1)
        GLES20.glGenTextures(1, noiseTexIds, 0)
        session.noiseTexId = noiseTexIds[0]
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, session.noiseTexId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
        val noiseBuf = java.nio.ByteBuffer.allocateDirect(noiseTexBytes.size).apply {
            put(noiseTexBytes)
            position(0)
        }
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D,
            0,
            GLES20.GL_RGBA,
            256,
            256,
            0,
            GLES20.GL_RGBA,
            GLES20.GL_UNSIGNED_BYTE,
            noiseBuf
        )
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)

        fun initProgramHandles(prog: Int): ShaderProgramHandles {
            val h = ShaderProgramHandles(prog)
            if (h.uNoiseTexLoc >= 0) {
                GLES20.glUseProgram(prog)
                GLES20.glUniform1i(h.uNoiseTexLoc, 1)
            }
            return h
        }

        val cutoutProg = compileProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        if (cutoutProg == 0) return false
        session.programId = cutoutProg
        session.cutoutHandles = initProgramHandles(cutoutProg)

        // Specialized discard-free programs enable hardware Early-Z/LRZ & slash GPU register pressure
        // on opaque skin meshes and all non-skin meshes (especially the full-screen cushion drape).
        val opaqueSkinProg = compileProgram(VERTEX_SHADER, FRAGMENT_SHADER_OPAQUE_SKIN)
        if (opaqueSkinProg != 0) {
            session.opaqueSkinHandles = initProgramHandles(opaqueSkinProg)
        }
        val opaqueNonSkinProg = compileProgram(VERTEX_SHADER, FRAGMENT_SHADER_OPAQUE_NON_SKIN)
        if (opaqueNonSkinProg != 0) {
            session.opaqueNonSkinHandles = initProgramHandles(opaqueNonSkinProg)
        }

        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
        return true
    }

    private fun drawFrameInternal(session: RenderSession) {
        if (session.generation != renderGeneration || session.teardownPosted ||
            !isGlReady || !isHostVisible || isHostPaused ||
            session.eglDisplay == EGL14.EGL_NO_DISPLAY || session.eglSurface == EGL14.EGL_NO_SURFACE
        ) return

        val frameStartNs = System.nanoTime()
        val mesh = sceneMesh ?: return
        val rawDeform = deformationState
        val legsMode = showExperimentalLegs
        var hairSpringSettling = false
        val natural = naturalMovement && legsMode
        val movedDeform = if (natural) {
            val dt = (frameStartNs - naturalMotionLastNs) * 1e-9f
            naturalMotionLastNs = frameStartNs
            naturalMotion.step(rawDeform, dt, calm = naturalMovementCalm, leftHeld = leftArmHeld, rightHeld = rightArmHeld)
        } else {
            naturalMotion.reset()
            rawDeform
        }
        val effectiveDeform = if (legsMode) {
            val hTurn = movedDeform.headTurn
            val hPitch = movedDeform.headPitch
            val hRoll = movedDeform.headRollOffset
            if (!hairSpringInit) {
                hairSpringInit = true
                hairSpringLastNs = frameStartNs
                hairPrevHeadTurn = hTurn
                hairPrevHeadPitch = hPitch
                hairPrevHeadRoll = hRoll
                hairSwayPosX = 0f; hairSwayPosY = 0f
                hairSwayVelX = 0f; hairSwayVelY = 0f
            } else {
                val dt = ((frameStartNs - hairSpringLastNs) * 1e-9f).coerceIn(0.001f, 0.045f)
                hairSpringLastNs = frameStartNs
                val dTurn = (hTurn - hairPrevHeadTurn) + (hRoll - hairPrevHeadRoll) * 1.45f
                val dPitch = hPitch - hairPrevHeadPitch
                hairPrevHeadTurn = hTurn
                hairPrevHeadPitch = hPitch
                hairPrevHeadRoll = hRoll

                // Subtle trailing inertia impulse when the head moves + gentle gravity drape bias when held turned/tilted
                hairSwayVelX = (hairSwayVelX - dTurn * 1.55f).coerceIn(-2.2f, 2.2f)
                hairSwayVelY = (hairSwayVelY + dPitch * 1.25f).coerceIn(-1.8f, 1.8f)

                val targetX = (-hTurn * 0.085f - hRoll * 0.36f).coerceIn(-0.16f, 0.16f)
                val targetY = (-hPitch * 0.075f).coerceIn(-0.12f, 0.12f)
                val stiffness = 26f
                val damping = 6.4f
                val accX = (targetX - hairSwayPosX) * stiffness - hairSwayVelX * damping
                val accY = (targetY - hairSwayPosY) * stiffness - hairSwayVelY * damping
                hairSwayVelX += accX * dt
                hairSwayVelY += accY * dt
                hairSwayPosX = (hairSwayPosX + hairSwayVelX * dt).coerceIn(-0.34f, 0.34f)
                hairSwayPosY = (hairSwayPosY + hairSwayVelY * dt).coerceIn(-0.28f, 0.28f)

                val errX = abs(hairSwayPosX - targetX)
                val errY = abs(hairSwayPosY - targetY)
                if (errX < 0.0008f && errY < 0.0008f && abs(hairSwayVelX) < 0.0025f && abs(hairSwayVelY) < 0.0025f) {
                    hairSwayPosX = if (abs(targetX) < 1e-4f) 0f else targetX
                    hairSwayPosY = if (abs(targetY) < 1e-4f) 0f else targetY
                    hairSwayVelX = 0f
                    hairSwayVelY = 0f
                } else {
                    hairSpringSettling = true
                }
            }
            val finalSwayX = (rawDeform.hairSwayX + hairSwayPosX).coerceIn(-0.40f, 0.40f)
            val finalSwayY = (rawDeform.hairSwayY + hairSwayPosY).coerceIn(-0.40f, 0.40f)
            if (abs(finalSwayX - rawDeform.hairSwayX) > 1e-4f || abs(finalSwayY - rawDeform.hairSwayY) > 1e-4f) {
                movedDeform.copy(hairSwayX = finalSwayX, hairSwayY = finalSwayY)
            } else {
                movedDeform
            }
        } else {
            rawDeform
        }
        val currentDeform = if (firmMuscles && legsMode) effectiveDeform.copy(firmMuscles = true) else effectiveDeform
        if (currentDeform != lastAppliedEffectiveDeformation || rawDeform != lastAppliedDeformation || legsMode != lastAppliedLegsMode) {
            mesh.update(currentDeform, includeLithotomyBody = legsMode)
            lastAppliedEffectiveDeformation = currentDeform
            lastAppliedDeformation = rawDeform
            lastAppliedLegsMode = legsMode
        }
        if (natural) {
            naturalMotion.wristAt(-1f, mesh.blossomArmSkinCache.posedLeftWrist)
            naturalMotion.wristAt(1f, mesh.blossomArmSkinCache.posedRightWrist)
        }

        val tone = toneStyle
        val cam = cameraState
        lastDrawnCameraState = cam
        val glow = touchGlow

        // Deep warm clinical-studio dark backdrop so sculpted 3D skin & thighs pop with rich rim lighting
        GLES20.glClearColor(0.11f, 0.085f, 0.085f, 1.0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val aspect = surfaceWidth.toFloat() / surfaceHeight.toFloat().coerceAtLeast(1f)
        computeMatricesInto(cam, aspect, modelMatrix, viewMatrix, projMatrix, vpMatrix, mvpMatrix, camPosOut)

        val cutoutHandles = session.cutoutHandles ?: return
        val opaqueSkinHandles = session.opaqueSkinHandles ?: cutoutHandles
        val opaqueNonSkinHandles = session.opaqueNonSkinHandles ?: cutoutHandles
        val currentFrameStamp = ++frameCounter

        // Precompute per-frame scalar/vector uniform values once, then upload lazily to each shader program used this frame.
        val pixelSlopeVal = 2f / (projMatrix[5] * surfaceHeight)
        val hair = hairStyle
        val eye = eyeColor
        val pubicHairClamped = pubicHairAmount.coerceIn(0f, 1f)
        val touchWorldX = (glow.normX - 0.5f) * 1.60f
        val touchWorldY = (0.5f - glow.normY) * 1.90f
        val avgStretch = ((currentDeform.leftOuter + currentDeform.rightOuter +
            currentDeform.leftInner + currentDeform.rightInner) * 0.25f).coerceIn(0f, 1f)
        val specLightArr = mesh.speculumLight
        val specLightOn = legsMode && mesh.blossomSpeculumMeshes.isNotEmpty()
        val lightModeVal = if (dramaticSideLight) 1.0f else 0.0f
        val bodyRealismVal = if (legsMode && currentDeform.astra.bodyRealism) 1f else 0f
        val softShouldersVal = if (legsMode && currentDeform.astra.softShoulders) 1f else 0f
        val smoothNeckSeamVal = if (currentDeform.betaSmoothNeckSeam) 1.0f else 0.0f
        val betaSoftHairVal = if (currentDeform.betaSoftHair) 1.0f else 0.0f
        val useV63OrV64Seam = currentDeform.betaRealismInferiorGlutealReconcile ||
            currentDeform.betaRealismCoreMaskSmoothAndGluteCurve
        val smoothBodyHoleOvalRVal = if (useV63OrV64Seam) 0.962f else SEAM_D_HOLE_OVAL_R
        val inferiorGlutealReconcileVal = if (useV63OrV64Seam) 1.0f else 0.0f

        // Advance natural periodic chest & abdominal breathing phase (true physiological speed regardless of idle frame pacing)
        val nowNs = System.nanoTime()
        val dtSec = if (lastBreathTimeNs > 0L) {
            ((nowNs - lastBreathTimeNs) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.22f)
        } else {
            0f
        }
        lastBreathTimeNs = nowNs
        val targetStim = touchStimulus.coerceIn(0f, 1f)
        val stimRate = if (targetStim > smoothedStimulus) 3.2f else 0.55f
        smoothedStimulus = (smoothedStimulus + (targetStim - smoothedStimulus) * (dtSec * stimRate).coerceIn(0f, 1f))
            .coerceIn(0f, 1f)
        val liveBpm = heartRateBpm.coerceIn(RESTING_HEART_RATE_BPM, PEAK_MAX_HEART_RATE_BPM)
        val liveHrNorm = heartRateExertionNorm(liveBpm)
        val deepBreathsEnabled = legsMode && currentDeform.betaLifeDeepBreathsSighs
        if (deepBreathsEnabled != lastDeepBreathEnabled) {
            lastDeepBreathEnabled = deepBreathsEnabled
            if (deepBreathsEnabled) {
                breathCycleFreqMul = 0.92f + breathRng.nextFloat() * 0.16f
                breathCycleDepthMul = 0.94f + breathRng.nextFloat() * 0.18f
                breathCycleIsSigh = false
                cyclesUntilNextSigh = 1 + breathRng.nextInt(2)
            } else {
                breathCycleFreqMul = 1.0f
                breathCycleDepthMul = 1.0f
                breathCycleIsSigh = false
                cyclesUntilNextSigh = 2
            }
        }
        val activeBreathFreq = breathFrequencyHzForHeartRate(liveBpm, smoothedStimulus)
        val peakActiveNow = legsMode && peakBreathActive
        if (peakActiveNow != lastPeakBreathActive) {
            lastPeakBreathActive = peakActiveNow
            if (peakActiveNow) {
                pendingPostPeakSighs = 0
                inPostPeakSigh = false
                breathCycleIsSigh = false
                peakCycleFreqHz = 0.72f + breathRng.nextFloat() * 0.44f
                peakCycleDepthMul = 1.42f + breathRng.nextFloat() * 0.62f
            }
        }
        val sighTokenNow = postPeakSighToken
        if (sighTokenNow != lastHandledPostPeakSighToken) {
            lastHandledPostPeakSighToken = sighTokenNow
            if (legsMode && !peakActiveNow) {
                val count = postPeakSighCount.coerceIn(3, 4)
                totalPostPeakSighs = count
                pendingPostPeakSighs = count
                inPostPeakSigh = true
                breathPhase = 0f
                breathCycleIsSigh = true
                breathCycleFreqMul = 0.44f + breathRng.nextFloat() * 0.08f
                breathCycleDepthMul = 2.26f + breathRng.nextFloat() * 0.14f
            }
        }
        if (legsMode) {
            when {
                peakActiveNow -> {
                    val nextPhase = breathPhase + dtSec * peakCycleFreqHz
                    if (nextPhase >= 1.0f) {
                        breathPhase = nextPhase % 1.0f
                        peakCycleFreqHz = 0.62f + breathRng.nextFloat() * 0.56f
                        peakCycleDepthMul = 1.38f + breathRng.nextFloat() * 0.68f
                    } else {
                        breathPhase = nextPhase
                    }
                }
                inPostPeakSigh -> {
                    val sighFreqHz = (0.152f * (0.89f + 0.24f * (breathCycleFreqMul - 0.44f) / 0.08f)).coerceIn(0.135f, 0.175f)
                    val nextPhase = breathPhase + dtSec * sighFreqHz
                    if (nextPhase >= 1.0f) {
                        breathPhase = nextPhase % 1.0f
                        pendingPostPeakSighs--
                        if (pendingPostPeakSighs > 0) {
                            val progress = ((totalPostPeakSighs - pendingPostPeakSighs).toFloat() /
                                (totalPostPeakSighs.coerceAtLeast(1)).toFloat()).coerceIn(0f, 1f)
                            breathCycleIsSigh = true
                            breathCycleFreqMul = 0.44f + breathRng.nextFloat() * 0.08f
                            breathCycleDepthMul = (2.28f - 0.40f * progress) + breathRng.nextFloat() * 0.12f
                        } else {
                            inPostPeakSigh = false
                            breathCycleIsSigh = false
                            breathCycleFreqMul = 0.92f + breathRng.nextFloat() * 0.16f
                            breathCycleDepthMul = 0.94f + breathRng.nextFloat() * 0.18f
                            cyclesUntilNextSigh = 3 + breathRng.nextInt(4)
                        }
                    } else {
                        breathPhase = nextPhase
                    }
                }
                !deepBreathsEnabled -> {
                    breathPhase = (breathPhase + dtSec * activeBreathFreq) % 1.0f
                }
                else -> {
                    val effCycleFreqMul = 1.0f + (breathCycleFreqMul - 1.0f) * (1.0f - 0.65f * liveHrNorm)
                    val nextPhase = breathPhase + dtSec * activeBreathFreq * effCycleFreqMul
                    if (nextPhase >= 1.0f) {
                        breathPhase = nextPhase % 1.0f
                        cyclesUntilNextSigh--
                        if (cyclesUntilNextSigh <= 0 && liveHrNorm < 0.55f) {
                            breathCycleIsSigh = true
                            breathCycleFreqMul = 0.64f + breathRng.nextFloat() * 0.12f
                            breathCycleDepthMul = 1.56f + breathRng.nextFloat() * 0.34f
                            cyclesUntilNextSigh = 4 + breathRng.nextInt(5)
                        } else {
                            breathCycleIsSigh = false
                            breathCycleFreqMul = 0.89f + breathRng.nextFloat() * 0.22f
                            breathCycleDepthMul = 0.86f + breathRng.nextFloat() * 0.28f
                            if (cyclesUntilNextSigh <= 0) cyclesUntilNextSigh = 3 + breathRng.nextInt(3)
                        }
                    } else {
                        breathPhase = nextPhase
                    }
                }
            }
        }
        when {
            !legsMode -> {
                breathDispOut[0] = 0f
                breathDispOut[1] = 0f
            }
            peakActiveNow -> evaluateHeartRateBreathingDisplacementInto(
                phaseCycles = breathPhase,
                bpm = liveBpm,
                stimulus = 1f,
                isSighCycle = false,
                depthMultiplier = peakCycleDepthMul,
                peakMode = true,
                outDisp = breathDispOut
            )
            inPostPeakSigh -> evaluateHeartRateBreathingDisplacementInto(
                phaseCycles = breathPhase,
                bpm = liveBpm,
                stimulus = smoothedStimulus,
                isSighCycle = true,
                depthMultiplier = breathCycleDepthMul,
                forcePowerfulSigh = true,
                outDisp = breathDispOut
            )
            !deepBreathsEnabled -> evaluateHeartRateBreathingDisplacementInto(
                phaseCycles = breathPhase,
                bpm = liveBpm,
                stimulus = smoothedStimulus,
                isSighCycle = false,
                depthMultiplier = 1f,
                outDisp = breathDispOut
            )
            else -> evaluateHeartRateBreathingDisplacementInto(
                phaseCycles = breathPhase,
                bpm = liveBpm,
                stimulus = smoothedStimulus,
                isSighCycle = breathCycleIsSigh && liveHrNorm < 0.55f,
                depthMultiplier = breathCycleDepthMul,
                outDisp = breathDispOut
            )
        }
        val handBreathL = if (currentDeform.allFoursMode) 0f else evaluateHandBreathWeight(
            legsMode,
            currentDeform.leftArmPose,
            currentDeform.leftArmProgress,
            currentDeform.leftArmFromPose,
            currentDeform.leftArmTransition,
            currentDeform.backArm(-1f)?.share ?: 0f
        )
        val handBreathR = if (currentDeform.allFoursMode) 0f else evaluateHandBreathWeight(
            legsMode,
            currentDeform.rightArmPose,
            currentDeform.rightArmProgress,
            currentDeform.rightArmFromPose,
            currentDeform.rightArmTransition,
            currentDeform.backArm(1f)?.share ?: 0f
        )
        val armCache = mesh.blossomArmSkinCache
        val leftElbow = armCache.lastLeftElbowPos
        val rightElbow = armCache.lastRightElbowPos
        val leftWrist = armCache.lastLeftWristPos
        val rightWrist = armCache.lastRightWristPos
        // Her lower back bent on her back ([LyingBend]).
        val lyingBend = if (legsMode) LyingBend.of(currentDeform) else null
        if (lyingBend != null) {
            for ((i, p) in arrayOf(leftElbow, rightElbow, leftWrist, rightWrist).withIndex()) {
                drawnArms[3 * i] = p.x; drawnArms[3 * i + 1] = p.y; drawnArms[3 * i + 2] = p.z
                lyingBend.shadowOnBed(p.x, p.y, p.z, armShadowScratch)
                armShadowScratch.copyInto(lyingArms, 3 * i)
            }
        }
        val leftPalm = armCache.lastLeftPalmPos
        val rightPalm = armCache.lastRightPalmPos
        evaluateRigidHandBreathingOffsetInto(
            leftPalm.x, leftPalm.y, leftPalm.z, breathDispOut[0], breathDispOut[1], handBreathL, handOffLOut
        )
        evaluateRigidHandBreathingOffsetInto(
            rightPalm.x, rightPalm.y, rightPalm.z, breathDispOut[0], breathDispOut[1], handBreathR, handOffROut
        )
        val useV84InvPivot = legsMode && !currentDeform.betaV5PortraitFace && currentDeform.betaV84CraniofacialSdf
        if (cachedInvHeadTurn != currentDeform.headTurn ||
            cachedInvHeadPitch != currentDeform.headPitch ||
            cachedInvHeadRoll != currentDeform.headRollOffset ||
            cachedInvHeadV84 != useV84InvPivot
        ) {
            BlossomUpperBodyBuilder.computeInverseHeadMatrix(
                headTurn = currentDeform.headTurn,
                headPitch = currentDeform.headPitch,
                headRollOffset = currentDeform.headRollOffset,
                outMat4 = invHeadMatrix,
                useV84Pivot = useV84InvPivot
            )
            cachedInvHeadTurn = currentDeform.headTurn
            cachedInvHeadPitch = currentDeform.headPitch
            cachedInvHeadRoll = currentDeform.headRollOffset
            cachedInvHeadV84 = useV84InvPivot
        }
        val peakWetIntensity = currentDeform.betaV3PeakWetnessIntensity.coerceIn(0f, 1f)
        val effectiveArousalWet = (currentDeform.arousalWetness.coerceIn(0f, 1f) * peakWetIntensity).coerceIn(0f, 1f)
        if (effectiveArousalWet > 0.008f) {
            arousalTricklePhase = (arousalTricklePhase + dtSec * (0.70f + 0.30f * effectiveArousalWet)) % 1000.0f
        } else {
            arousalTricklePhase = 0f
        }
        val refinedHeadBool = legsMode && currentDeform.betaV84CraniofacialSdf && !currentDeform.betaV5PortraitFace &&
            !currentDeform.betaV84Original && mesh.blossomHeadMesh.uvData == null
        val headrestCompressionVal = if (refinedHeadBool && !currentDeform.betaV5NaturalHair && !currentDeform.betaV4SculptedHair) {
            BlossomBodyBuilder.headrestCompression(currentDeform.headPitch)
        } else 0f
        val vr = currentDeform.vulvaRealism
        val anusCenterYVal = anusCenterYFor(currentDeform)
        val hoodApexYVal = hoodApexYFor(currentDeform)
        val headOriginalVal = headOriginalUniform(currentDeform, legsMode)
        val allowV81 = legsMode && !currentDeform.betaV5PortraitFace
        val legSh = mesh.legShadowContact
        val drapeAlphaVal = if (legsMode) {
            computeDrapeOpacity(camPosOut[0], camPosOut[1], camPosOut[2], currentDeform.allFoursMode,
                if (legsMode) FreeLegPose.of(currentDeform)?.ground else null)
        } else 1.0f

        fun uploadFrameUniforms(h: ShaderProgramHandles) {
            if (h.uMvpLoc >= 0) GLES20.glUniformMatrix4fv(h.uMvpLoc, 1, false, mvpMatrix, 0)
            if (h.uModelLoc >= 0) GLES20.glUniformMatrix4fv(h.uModelLoc, 1, false, modelMatrix, 0)
            if (h.uCamPosLoc >= 0) GLES20.glUniform3f(h.uCamPosLoc, camPosOut[0], camPosOut[1], camPosOut[2])
            if (h.uPixelSlopeLoc >= 0) GLES20.glUniform1f(h.uPixelSlopeLoc, pixelSlopeVal)
            if (h.uSkinBaseLoc >= 0) GLES20.glUniform3f(h.uSkinBaseLoc, tone.skinMid.red, tone.skinMid.green, tone.skinMid.blue)
            if (h.uSkinShadowLoc >= 0) GLES20.glUniform3f(h.uSkinShadowLoc, tone.skinShadow.red, tone.skinShadow.green, tone.skinShadow.blue)
            if (h.uMucosaBaseLoc >= 0) GLES20.glUniform3f(h.uMucosaBaseLoc, tone.mucosaMid.red, tone.mucosaMid.green, tone.mucosaMid.blue)
            if (h.uMucosaDeepLoc >= 0) GLES20.glUniform3f(h.uMucosaDeepLoc, tone.vestibuleDeep.red, tone.vestibuleDeep.green, tone.vestibuleDeep.blue)
            if (h.uHairBaseLoc >= 0) GLES20.glUniform3f(h.uHairBaseLoc, hair.baseColor.red, hair.baseColor.green, hair.baseColor.blue)
            if (h.uHairHighlightLoc >= 0) GLES20.glUniform3f(h.uHairHighlightLoc, hair.highlightColor.red, hair.highlightColor.green, hair.highlightColor.blue)
            if (h.uHairSheenLoc >= 0) GLES20.glUniform3f(h.uHairSheenLoc, hair.sheenColor.red, hair.sheenColor.green, hair.sheenColor.blue)
            if (h.uEyeBaseLoc >= 0) GLES20.glUniform3f(h.uEyeBaseLoc, eye.irisBase.red, eye.irisBase.green, eye.irisBase.blue)
            if (h.uEyeInnerLoc >= 0) GLES20.glUniform3f(h.uEyeInnerLoc, eye.irisInner.red, eye.irisInner.green, eye.irisInner.blue)
            if (h.uEyeLimbalLoc >= 0) GLES20.glUniform3f(h.uEyeLimbalLoc, eye.limbalRing.red, eye.limbalRing.green, eye.limbalRing.blue)
            if (h.uPubicHairLoc >= 0) GLES20.glUniform1f(h.uPubicHairLoc, pubicHairClamped)
            if (h.uTouchPosLoc >= 0) GLES20.glUniform2f(h.uTouchPosLoc, touchWorldX, touchWorldY)
            if (h.uTouchColorLoc >= 0) GLES20.glUniform3f(h.uTouchColorLoc, glow.color.red, glow.color.green, glow.color.blue)
            if (h.uTouchIntensityLoc >= 0) GLES20.glUniform1f(h.uTouchIntensityLoc, glow.intensity)
            if (h.uStretchLoc >= 0) GLES20.glUniform1f(h.uStretchLoc, avgStretch)
            if (h.uSpecLightLoc >= 0) {
                GLES20.glUniform4f(h.uSpecLightLoc, specLightArr[0], specLightArr[1], specLightArr[2], if (specLightOn) specLightArr[6] else 0f)
                if (h.uSpecLightDirLoc >= 0) GLES20.glUniform3f(h.uSpecLightDirLoc, specLightArr[3], specLightArr[4], specLightArr[5])
            }
            if (h.uLightModeLoc >= 0) GLES20.glUniform1f(h.uLightModeLoc, lightModeVal)
            val support = if (legsMode && currentDeform.allFoursMode) currentDeform.supportLevel else 0f
            supportUniform[0] = AllFoursSupport.spine(support)
            supportUniform[1] = AllFoursSupport.neck(support)
            supportUniform[2] = if (legsMode && currentDeform.allFoursMode && currentDeform.toesTucked) AllFoursSupport.TUCK_LIFT else 0f
            GLES20.glUniform4f(h.uSupportLoc, supportUniform[0], supportUniform[1], supportUniform[2], 0f)
            // The same spreads the leg rig used for this frame's mesh. On her back with the all-fours placement the
            // pelvis warp runs with her legs open ([OnBackTilt.surface]), and the lights turn with it.
            val afPlacedOnBack = legsMode && OnBackTilt.allFoursPlacement(currentDeform)
            // Beta Lab free pose ([FreeLegPose]): her body one blend between the joint on her back and her trunk on all
            // fours, by its share (-1: off).
            val freePose = if (legsMode) FreeLegPose.of(currentDeform) else null
            if (h.uFreePoseLoc >= 0) GLES20.glUniform1f(h.uFreePoseLoc, freePose?.blend ?: -1f)
            // Its lower back ([FreeBack]): the bend's axis and angle (0: straight). The tip and each mesh's mode are
            // set per mesh (uBackTip).
            // On her back, that position's own ([LyingBend]).
            val back = freePose?.back
            if (h.uBackAxisLoc >= 0) {
                if (lyingBend != null) GLES20.glUniform4f(h.uBackAxisLoc, lyingBend.nx, lyingBend.ny, lyingBend.nz, lyingBend.angle)
                else if (back != null) GLES20.glUniform4f(h.uBackAxisLoc, back.nx, back.ny, back.nz, back.angle)
                else GLES20.glUniform4f(h.uBackAxisLoc, 1f, 0f, 0f, 0f)
            }
            if (h.uAfLegsLoc >= 0) {
                if (afPlacedOnBack || freePose != null) GLES20.glUniform2f(h.uAfLegsLoc, 0f, 0f)
                else GLES20.glUniform2f(h.uAfLegsLoc, currentDeform.leftLegSpread, currentDeform.rightLegSpread)
            }
            if (h.uAfTurnLightLoc >= 0) GLES20.glUniform1f(h.uAfTurnLightLoc, if (afPlacedOnBack) 1f else 0f)
            // The pelvis joint on all fours: the approved pelvis and legs, her trunk bent along its length.
            if (h.uAfTrunkLoc >= 0) GLES20.glUniform1f(h.uAfTrunkLoc,
                if (legsMode && currentDeform.allFoursMode && currentDeform.vulvaRealism.pelvisJoint) 1f else 0f)
            // On all fours she arches her back and tips her pelvis up; lying on her back she does not, so the
            // all-fours pelvis tips back down by that arch about her hips ([AllFoursPelvis.archOutY]).
            if (h.uAfBackLoc >= 0) GLES20.glUniform4f(h.uAfBackLoc, if (afPlacedOnBack) AllFoursPelvis.ARCH_OUT else 0f,
                AllFoursPelvis.ARCH_PIVOT_Y, AllFoursPelvis.ARCH_PIVOT_Z, 0f)
            // Sitting partly up on her back ([SitUpBend]): the shaders bend where she is drawn.
            if (h.uSitUpLoc >= 0) GLES20.glUniform4f(h.uSitUpLoc, if (legsMode) SitUpBend.angle(currentDeform) else 0f,
                SitUpBend.Y0, SitUpBend.LENGTH, SitUpBend.PIVOT_Z)
            if (h.uAllFoursModeLoc >= 0) GLES20.glUniform1f(h.uAllFoursModeLoc, if (legsMode && currentDeform.allFoursMode) 1.0f else 0.0f)
            if (h.uGroundTurnLoc >= 0) {
                // The all-fours lights are fixed to the table: a free pose's ground turns them with it (identity on all fours).
                val ground = if (legsMode) FreeLegPose.of(currentDeform)?.ground else null
                if (ground == null || ground.isAllFours) {
                    groundTurnUniform.fill(0f); groundTurnUniform[0] = 1f; groundTurnUniform[4] = 1f; groundTurnUniform[8] = 1f
                } else {
                    ground.turnFromAllFours(groundTurnScratch)
                    for (row in 0..2) for (col in 0..2) groundTurnUniform[col * 3 + row] = groundTurnScratch[row * 3 + col]
                }
                GLES20.glUniformMatrix3fv(h.uGroundTurnLoc, 1, false, groundTurnUniform, 0)
            }
            if (h.uDrapeAlphaLoc >= 0) GLES20.glUniform1f(h.uDrapeAlphaLoc, drapeAlphaVal)

            if (h.uBodyRealismLoc >= 0) GLES20.glUniform1f(h.uBodyRealismLoc, bodyRealismVal)
            if (h.uSoftShouldersLoc >= 0) GLES20.glUniform1f(h.uSoftShouldersLoc, softShouldersVal)
            if (h.uBetaSmoothNeckSeamLoc >= 0) GLES20.glUniform1f(h.uBetaSmoothNeckSeamLoc, smoothNeckSeamVal)
            if (h.uBetaSoftHairLoc >= 0) GLES20.glUniform1f(h.uBetaSoftHairLoc, betaSoftHairVal)
            if (h.uSmoothBodyHoleOvalRLoc >= 0) GLES20.glUniform1f(h.uSmoothBodyHoleOvalRLoc, smoothBodyHoleOvalRVal)
            if (h.uInferiorGlutealReconcileLoc >= 0) GLES20.glUniform1f(h.uInferiorGlutealReconcileLoc, inferiorGlutealReconcileVal)
            if (h.uBreathChestLoc >= 0) GLES20.glUniform1f(h.uBreathChestLoc, breathDispOut[0])
            if (h.uBreathAbdomenLoc >= 0) GLES20.glUniform1f(h.uBreathAbdomenLoc, breathDispOut[1])
            if (h.uHandBreathWeightLoc >= 0) GLES20.glUniform2f(h.uHandBreathWeightLoc, handBreathL, handBreathR)
            if (h.uLeftElbowPosLoc >= 0) GLES20.glUniform3f(h.uLeftElbowPosLoc, leftElbow.x, leftElbow.y, leftElbow.z)
            if (h.uRightElbowPosLoc >= 0) GLES20.glUniform3f(h.uRightElbowPosLoc, rightElbow.x, rightElbow.y, rightElbow.z)
            if (h.uHandBreathOffsetLLoc >= 0) GLES20.glUniform3f(h.uHandBreathOffsetLLoc, handOffLOut[0], handOffLOut[1], handOffLOut[2])
            if (h.uHandBreathOffsetRLoc >= 0) GLES20.glUniform3f(h.uHandBreathOffsetRLoc, handOffROut[0], handOffROut[1], handOffROut[2])
            if (h.uLeftWristPosLoc >= 0) GLES20.glUniform3f(h.uLeftWristPosLoc, leftWrist.x, leftWrist.y, leftWrist.z)
            if (h.uRightWristPosLoc >= 0) GLES20.glUniform3f(h.uRightWristPosLoc, rightWrist.x, rightWrist.y, rightWrist.z)
            if (h.uShoulderRelaxLLoc >= 0) GLES20.glUniform1f(h.uShoulderRelaxLLoc, if (legsMode) currentDeform.shoulderRelaxL else 0f)
            if (h.uShoulderRelaxRLoc >= 0) GLES20.glUniform1f(h.uShoulderRelaxRLoc, if (legsMode) currentDeform.shoulderRelaxR else 0f)
            if (h.uBetaLifeWarmthLoc >= 0) GLES20.glUniform1f(h.uBetaLifeWarmthLoc, if (legsMode) currentDeform.livingWarmth.coerceIn(0f, 1f) else 0f)
            if (h.uBetaV3SoftPigmentationLoc >= 0) {
                GLES20.glUniform1f(h.uBetaV3SoftPigmentationLoc, if (currentDeform.betaV3SoftPigmentation) currentDeform.betaV3PigmentStrength.coerceIn(0f, 1f) * 3.0f else 0f)
            }
            if (h.uBetaV3RegionalMaterialLoc >= 0) {
                GLES20.glUniform1f(h.uBetaV3RegionalMaterialLoc, if (currentDeform.betaV3RegionalSurfaceDetail) currentDeform.betaV3SurfaceStrength.coerceIn(0f, 1f) * 3.0f else 0f)
            }
            if (h.uBetaV3LabialVestibuleBlendLoc >= 0) {
                GLES20.glUniform1f(h.uBetaV3LabialVestibuleBlendLoc, if (currentDeform.betaV3LabialVestibuleBlend) currentDeform.betaV3LabialBlendStrength.coerceIn(0f, 1f) else 0f)
            }
            if (h.uBetaV3IntricateLabiaFoldsLoc >= 0) {
                GLES20.glUniform1f(h.uBetaV3IntricateLabiaFoldsLoc, if (currentDeform.betaV3IntricateLabiaFolds) currentDeform.betaV3LabiaFoldsStrength.coerceIn(0f, 1f) else 0f)
            }
            if (h.uBetaV3MedialRootContinuityLoc >= 0) {
                GLES20.glUniform1f(h.uBetaV3MedialRootContinuityLoc, if (currentDeform.betaV3MedialRootContinuity) currentDeform.betaV3MedialRootStrength.coerceIn(0f, 1f) else 0f)
            }
            if (h.uBetaRealismFlags1Loc >= 0) {
                GLES20.glUniform4f(
                    h.uBetaRealismFlags1Loc,
                    if (legsMode && currentDeform.betaRealismLayeredHair) 1.0f else 0.0f,
                    if (currentDeform.betaV3HoodMonsUpperBlend) currentDeform.betaV3HoodMonsUpperStrength.coerceIn(0f, 1f) else 0.0f,
                    if (legsMode && currentDeform.betaRealismEyesAndLashes) 1.0f else 0.0f,
                    if (legsMode && currentDeform.betaRealismContactShadows) 1.0f else 0.0f
                )
            }
            if (h.uBetaRealismFlags2Loc >= 0) {
                GLES20.glUniform4f(
                    h.uBetaRealismFlags2Loc,
                    if (legsMode && currentDeform.betaRealismDynamicCreases) currentDeform.betaRealismDynamicCreasesStrength.coerceIn(0f, 1f) else 0.0f,
                    currentDeform.headTurn.coerceIn(-1f, 1f),
                    currentDeform.leftLegSpread.coerceIn(-1.2f, 1.2f),
                    currentDeform.rightLegSpread.coerceIn(-1.2f, 1.2f)
                )
            }
            if (h.uBetaRealismPoseLoc >= 0) {
                GLES20.glUniform4f(
                    h.uBetaRealismPoseLoc,
                    currentDeform.selfSpreadPose.coerceIn(0f, 1f),
                    currentDeform.leftKneeShift.coerceIn(-1.5f, 1.5f),
                    currentDeform.rightKneeShift.coerceIn(-1.5f, 1.5f),
                    currentDeform.eyeBlink.coerceIn(0f, 1f)
                )
            }
            if (h.uBetaRealismFlags3Loc >= 0) {
                GLES20.glUniform4f(
                    h.uBetaRealismFlags3Loc,
                    if (currentDeform.betaV3HoodMonsBlend) currentDeform.betaV3HoodMonsStrength.coerceIn(0f, 1f) else 0.0f,
                    if (legsMode && currentDeform.betaRealismFacialMicro) 1.0f else 0.0f,
                    currentDeform.hoodRetract.coerceIn(0f, 1f),
                    if (legsMode && currentDeform.betaRealismSurfaceMicro) 1.0f else 0.0f
                )
            }
            if (h.uBetaV3SheenWetnessLoc >= 0) {
                GLES20.glUniform4f(
                    h.uBetaV3SheenWetnessLoc,
                    currentDeform.betaV3InnerTissueSheenStrength.coerceIn(0f, 1f),
                    effectiveArousalWet,
                    arousalTricklePhase,
                    peakWetIntensity
                )
            }
            if (h.uBetaV3MucosalPinknessLoc >= 0) {
                GLES20.glUniform1f(h.uBetaV3MucosalPinknessLoc, currentDeform.betaV3MucosalPinkness.coerceIn(0f, 1f))
            }
            if (h.uBetaV4FaceHairLoc >= 0) {
                GLES20.glUniform4f(
                    h.uBetaV4FaceHairLoc,
                    if (legsMode && currentDeform.betaV4SculptedHair) 1.0f else 0.0f,
                    if (legsMode && currentDeform.betaV4FacialStructure) 1.0f else 0.0f,
                    if (legsMode && currentDeform.betaV4EyesAndEyelids) 1.0f else 0.0f,
                    if (legsMode && currentDeform.betaV4ProceduralSkin) 1.0f else 0.0f
                )
            }
            if (h.uBetaV5FlagsLoc >= 0) {
                GLES20.glUniform4f(
                    h.uBetaV5FlagsLoc,
                    if (legsMode && currentDeform.betaV5NaturalHair) 1.0f else 0.0f,
                    if (legsMode && currentDeform.betaV5PortraitFace) 1.0f else 0.0f,
                    if (useV84InvPivot) BlossomUpperBodyBuilder.V84_HEAD_CENTER_Z else BlossomUpperBodyBuilder.HEAD_CENTER_Z,
                    currentDeform.mouthOpen.coerceIn(0f, 1f)
                )
            }
            if (h.uFaceExprLoc >= 0) {
                GLES20.glUniform4f(
                    h.uFaceExprLoc,
                    if (legsMode) currentDeform.faceBrow.coerceIn(-1f, 1f) else 0f,
                    if (legsMode) currentDeform.faceWarmth.coerceIn(0f, 1f) else 0f,
                    if (legsMode) currentDeform.faceLipSoft.coerceIn(0f, 1f) else 0f,
                    if (legsMode) currentDeform.nostrilBreath.coerceIn(0f, 1f) else 0f
                )
            }
            if (h.uBetaClassicFacePolishLoc >= 0) {
                GLES20.glUniform1f(h.uBetaClassicFacePolishLoc, if (legsMode && currentDeform.betaClassicFacePolish && !currentDeform.betaV5PortraitFace) 1.0f else 0.0f)
            }
            if (h.uRefinedHeadLoc >= 0) GLES20.glUniform1f(h.uRefinedHeadLoc, if (refinedHeadBool) 1f else 0f)
            if (h.uPortraitDetailLoc >= 0) GLES20.glUniform1f(h.uPortraitDetailLoc, if (refinedHeadBool && !currentDeform.betaV84RefinedBaseline) 1f else 0f)
            if (h.uNoseLiftLoc >= 0) GLES20.glUniform2f(
                h.uNoseLiftLoc,
                if (currentDeform.astra.face && refinedHeadBool && !currentDeform.betaV84RefinedBaseline) BlossomUpperBodyBuilder.NOSE_LIFT else 0f,
                BlossomUpperBodyBuilder.V84_HEAD_CENTER_Z
            )
            if (h.uHeadrestCompressionLoc >= 0) GLES20.glUniform1f(h.uHeadrestCompressionLoc, headrestCompressionVal)
            if (h.uVulvaExperimentalLoc >= 0) GLES20.glUniform1f(h.uVulvaExperimentalLoc, if (vr.lifelikeTissue) 1.0f else 0.0f)
            if (h.uVulvaRealism2Loc >= 0) {
                GLES20.glUniform4f(
                    h.uVulvaRealism2Loc,
                    if (vr.analDetail && !currentDeform.showButtPlug) 1f else 0f,
                    anusCenterYVal,
                    if (vr.tissueTexture) 1f else 0f,
                    if (vr.naturalHood) 1f else 0f
                )
            }
            if (h.uVestDetailLoc >= 0) GLES20.glUniform1f(h.uVestDetailLoc, if (vr.vestibuleDetail) 1f else 0f)
            if (h.uOnBackTiltALoc >= 0) {
                GLES20.glUniform4f(h.uOnBackTiltALoc, OnBackTilt.X_FULL, OnBackTilt.X_NONE, OnBackTilt.R_FULL, OnBackTilt.R_NONE)
            }
            if (h.uOnBackTiltBLoc >= 0) {
                GLES20.glUniform4f(h.uOnBackTiltBLoc, OnBackTilt.FRONT_FULL, OnBackTilt.FRONT_NONE, OnBackTilt.Z_NONE, OnBackTilt.Z_FULL)
            }
            if (h.uVulvaRefineLoc >= 0) {
                GLES20.glUniform4f(
                    h.uVulvaRefineLoc,
                    if (vr.seamlessTransitions) 1f else 0f,
                    if (vr.naturalPubicHair) 1f else 0f,
                    if (vr.refinedVulvaShading) 1f else 0f,
                    if (vr.organicVestibule) 1f else 0f
                )
            }
            if (h.uHoodApexYLoc >= 0) GLES20.glUniform1f(h.uHoodApexYLoc, hoodApexYVal)
            if (h.uHeadOriginalLoc >= 0) GLES20.glUniform1f(h.uHeadOriginalLoc, headOriginalVal)
            if (h.uBetaV81FlagsLoc >= 0) {
                GLES20.glUniform4f(
                    h.uBetaV81FlagsLoc,
                    if (allowV81 && currentDeform.betaV81EyelidAndEyeRealism) 1.0f else 0.0f,
                    if (allowV81 && currentDeform.betaV81NoseAndLipMouth) 1.0f else 0.0f,
                    if (allowV81 && currentDeform.betaV81FacialContourAndSkin) 1.0f else 0.0f,
                    if (allowV81 && currentDeform.betaV84CraniofacialSdf) 1.0f else 0.0f
                )
            }
            if (h.uBetaV82FlagsLoc >= 0) {
                GLES20.glUniform4f(
                    h.uBetaV82FlagsLoc,
                    if (allowV81 && currentDeform.betaV82FacialSculptAndNose) 1.0f else 0.0f,
                    if (allowV81 && currentDeform.betaV82EyelidEyeIntegration) 1.0f else 0.0f,
                    if (allowV81 && currentDeform.betaV82OpenMouthAndSkin) 1.0f else 0.0f,
                    if (allowV81 && (currentDeform.betaV83AnatomicalFaceSculpt || currentDeform.betaV84CraniofacialSdf)) 1.0f else 0.0f
                )
            }
            if (h.uMeshSurfaceFlagsLoc >= 0) GLES20.glUniform4f(h.uMeshSurfaceFlagsLoc, 0.0f, 0.0f, 0.0f, 0.0f)
            if (h.uLeftHeelShadowLoc >= 0) GLES20.glUniform4f(h.uLeftHeelShadowLoc, legSh.leftHeelX, legSh.leftHeelY, legSh.leftHeelClearance, legSh.leftCalfDirX)
            if (h.uRightHeelShadowLoc >= 0) GLES20.glUniform4f(h.uRightHeelShadowLoc, legSh.rightHeelX, legSh.rightHeelY, legSh.rightHeelClearance, legSh.rightCalfDirX)
            if (h.uLeftCalfShadowLoc >= 0) GLES20.glUniform4f(h.uLeftCalfShadowLoc, legSh.leftCalfX, legSh.leftCalfY, legSh.leftCalfClearance, legSh.leftCalfDirY)
            if (h.uRightCalfShadowLoc >= 0) GLES20.glUniform4f(h.uRightCalfShadowLoc, legSh.rightCalfX, legSh.rightCalfY, legSh.rightCalfClearance, legSh.rightCalfDirY)
            if (h.uDiagWeightHeatmapLoc >= 0) GLES20.glUniform1f(h.uDiagWeightHeatmapLoc, 0.0f)
        }

        GLES20.glEnableVertexAttribArray(aPosLoc)
        GLES20.glEnableVertexAttribArray(aNormalLoc)
        GLES20.glEnableVertexAttribArray(aMatLoc)

        fun isAabbVisible(
            minX: Float, maxX: Float,
            minY: Float, maxY: Float,
            minZ: Float, maxZ: Float,
            margin: Float
        ): Boolean {
            val x0 = minX - margin; val x1 = maxX + margin
            val y0 = minY - margin; val y1 = maxY + margin
            val z0 = minZ - margin; val z1 = maxZ + margin
            val m = mvpMatrix
            var outLeft = true
            var outRight = true
            var outBottom = true
            var outTop = true
            var outNear = true
            var outFar = true
            for (c in 0 until 8) {
                val px = if ((c and 1) == 0) x0 else x1
                val py = if ((c and 2) == 0) y0 else y1
                val pz = if ((c and 4) == 0) z0 else z1
                val cx = m[0] * px + m[4] * py + m[8] * pz + m[12]
                val cy = m[1] * px + m[5] * py + m[9] * pz + m[13]
                val cz = m[2] * px + m[6] * py + m[10] * pz + m[14]
                val cw = m[3] * px + m[7] * py + m[11] * pz + m[15]
                if (cw <= 0f) return true
                if (cx >= -cw) outLeft = false
                if (cx <= cw) outRight = false
                if (cy >= -cw) outBottom = false
                if (cy <= cw) outTop = false
                if (cz >= -cw) outNear = false
                if (cz <= cw) outFar = false
            }
            return !(outLeft || outRight || outBottom || outTop || outNear || outFar)
        }

        fun ensureMeshBuffers(glMesh: DynamicGlMesh): GlMeshVbo {
            var entry = session.meshVbos[glMesh]
            if (entry == null) {
                val ids = IntArray(2)
                GLES20.glGenBuffers(2, ids, 0)
                entry = GlMeshVbo(vboId = ids[0], iboId = ids[1])
                session.meshVbos[glMesh] = entry
            }
            if (entry.uploadedVertexVersion != glMesh.vertexVersion) {
                val vb = glMesh.vertexBuffer
                vb.position(0)
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, entry.vboId)
                if (entry.uploadedVertexVersion < 0) {
                    GLES20.glBufferData(
                        GLES20.GL_ARRAY_BUFFER,
                        glMesh.vertexData.size * 4,
                        vb,
                        GLES20.GL_DYNAMIC_DRAW
                    )
                } else {
                    GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, glMesh.vertexData.size * 4, vb)
                }
                entry.uploadedVertexVersion = glMesh.vertexVersion
            }
            if (entry.uploadedIndexVersion != glMesh.indexVersion) {
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, entry.iboId)
                if (glMesh.usesIntIndices) {
                    val ib = glMesh.intIndexBuffer!!
                    ib.position(0)
                    GLES20.glBufferData(
                        GLES20.GL_ELEMENT_ARRAY_BUFFER,
                        glMesh.indexCount * 4,
                        ib,
                        GLES20.GL_STATIC_DRAW
                    )
                } else {
                    val ib = glMesh.indexBuffer
                    ib.position(0)
                    GLES20.glBufferData(
                        GLES20.GL_ELEMENT_ARRAY_BUFFER,
                        glMesh.indexCount * 2,
                        ib,
                        GLES20.GL_STATIC_DRAW
                    )
                }
                entry.uploadedIndexVersion = glMesh.indexVersion
            }
            return entry
        }

        fun ensureArchExtraBuffers() {
            if (session.archCcwIboId == 0) {
                val ids = IntArray(4)
                GLES20.glGenBuffers(4, ids, 0)
                session.archAlphaVboId = ids[0]
                session.archCcwIboId = ids[1]
                session.archCoreIboId = ids[2]
                session.archSkirtIboId = ids[3]

                val ccwBuf = mesh.labiaHoodArchCcwIndexBuffer
                ccwBuf.position(0)
                val maxArchIdxBytes = mesh.labiaHoodArchMesh.indexCount * 2
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, session.archCcwIboId)
                GLES20.glBufferData(
                    GLES20.GL_ELEMENT_ARRAY_BUFFER,
                    maxArchIdxBytes,
                    ccwBuf,
                    GLES20.GL_STATIC_DRAW
                )
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, session.archCoreIboId)
                GLES20.glBufferData(
                    GLES20.GL_ELEMENT_ARRAY_BUFFER,
                    maxArchIdxBytes,
                    null,
                    GLES20.GL_DYNAMIC_DRAW
                )
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, session.archSkirtIboId)
                GLES20.glBufferData(
                    GLES20.GL_ELEMENT_ARRAY_BUFFER,
                    maxArchIdxBytes,
                    null,
                    GLES20.GL_DYNAMIC_DRAW
                )
            }
            if (session.archAlphaVersion != mesh.labiaHoodArchAlphaVersion) {
                val alphaBuf = mesh.labiaHoodArchAlphaBuffer
                alphaBuf.position(0)
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, session.archAlphaVboId)
                val alphaBytes = mesh.labiaHoodArchMesh.vertexCount * 4
                if (session.archAlphaVersion < 0) {
                    GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, alphaBytes, alphaBuf, GLES20.GL_DYNAMIC_DRAW)
                } else {
                    GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, alphaBytes, alphaBuf)
                }
                session.archAlphaVersion = mesh.labiaHoodArchAlphaVersion
            }
            if (session.archSplitVersion != mesh.labiaHoodArchSplitVersion) {
                if (mesh.labiaHoodArchCoreIndexCount > 0) {
                    val coreBuf = mesh.labiaHoodArchCoreIndexBuffer
                    coreBuf.position(0)
                    GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, session.archCoreIboId)
                    GLES20.glBufferSubData(
                        GLES20.GL_ELEMENT_ARRAY_BUFFER,
                        0,
                        mesh.labiaHoodArchCoreIndexCount * 2,
                        coreBuf
                    )
                }
                if (mesh.labiaHoodArchSkirtIndexCount > 0) {
                    val skirtBuf = mesh.labiaHoodArchSkirtIndexBuffer
                    skirtBuf.position(0)
                    GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, session.archSkirtIboId)
                    GLES20.glBufferSubData(
                        GLES20.GL_ELEMENT_ARRAY_BUFFER,
                        0,
                        mesh.labiaHoodArchSkirtIndexCount * 2,
                        skirtBuf
                    )
                }
                session.archSplitVersion = mesh.labiaHoodArchSplitVersion
            }
        }

        fun ensureVulvaPatchSplitBuffers() {
            if (session.vulvaPatchInteriorIboId == 0) {
                val ids = IntArray(2)
                GLES20.glGenBuffers(2, ids, 0)
                session.vulvaPatchInteriorIboId = ids[0]
                session.vulvaPatchSeamIboId = ids[1]

                if (mesh.vulvaPatchInteriorIndexCount > 0) {
                    val intBuf = mesh.vulvaPatchInteriorIndexBuffer
                    intBuf.position(0)
                    GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, session.vulvaPatchInteriorIboId)
                    GLES20.glBufferData(
                        GLES20.GL_ELEMENT_ARRAY_BUFFER,
                        mesh.vulvaPatchInteriorIndexCount * 2,
                        intBuf,
                        GLES20.GL_STATIC_DRAW
                    )
                }
                if (mesh.vulvaPatchSeamIndexCount > 0) {
                    val seamBuf = mesh.vulvaPatchSeamIndexBuffer
                    seamBuf.position(0)
                    GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, session.vulvaPatchSeamIboId)
                    GLES20.glBufferData(
                        GLES20.GL_ELEMENT_ARRAY_BUFFER,
                        mesh.vulvaPatchSeamIndexCount * 2,
                        seamBuf,
                        GLES20.GL_STATIC_DRAW
                    )
                }
            }
        }

        fun ensureBodyBindHoleBuffer() {
            if (session.bodyBindHoleVboId == 0) {
                val ids = IntArray(1)
                GLES20.glGenBuffers(1, ids, 0)
                session.bodyBindHoleVboId = ids[0]
            }
            if (session.bodyBindHoleVersion != mesh.blossomBodyBindHoleVersion) {
                val buf = mesh.blossomBodyBindHoleBuffer
                buf.position(0)
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, session.bodyBindHoleVboId)
                val bytes = mesh.blossomBodyBindHoleData.size * 4
                if (session.bodyBindHoleVersion < 0) {
                    GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, bytes, buf, GLES20.GL_STATIC_DRAW)
                } else {
                    GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, bytes, buf)
                }
                session.bodyBindHoleVersion = mesh.blossomBodyBindHoleVersion
            }
        }

        // The vulva patch's rest position (VulvaAnatomySceneMesh.blossomVulvaPatchBindBuffer), re-uploaded whenever
        // the leg rig's rest snapshot of the patch changes.
        fun ensureVulvaPatchBindBuffer(buf: java.nio.FloatBuffer) {
            if (session.vulvaPatchBindVboId == 0) {
                val ids = IntArray(1)
                GLES20.glGenBuffers(1, ids, 0)
                session.vulvaPatchBindVboId = ids[0]
            }
            if (session.vulvaPatchBindVersion != mesh.blossomVulvaPatchBindVersion) {
                buf.position(0)
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, session.vulvaPatchBindVboId)
                GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, buf.capacity() * 4, buf, GLES20.GL_STATIC_DRAW)
                session.vulvaPatchBindVersion = mesh.blossomVulvaPatchBindVersion
            }
        }

        // One immutable secondary stream per mesh. Textured variants use UVs.
        // The procedural head uses its rest coordinates and cervical weights.
        fun ensureStaticAttributes(glMesh: DynamicGlMesh, uv: FloatArray? = null): Int {
            session.staticAttributeVbos[glMesh]?.let { return it }
            val ids = IntArray(1)
            GLES20.glGenBuffers(1, ids, 0)
            val count = uv?.size ?: (glMesh.vertexCount * 4)
            val fb = java.nio.ByteBuffer.allocateDirect(count * 4).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer()
            if (uv != null) {
                fb.put(uv)
            } else {
                val rig = mesh.blossomHeadRigCache
                for (i in 0 until glMesh.vertexCount) {
                    fb.put(rig.headRestPosNorm, i * 6, 3)
                    // Body normals have w in [-1,1]. Reserve [2,3] for head vertices.
                    fb.put(2f + rig.headCervicalRotWeights[i])
                }
            }
            fb.position(0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[0])
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, count * 4, fb, GLES20.GL_STATIC_DRAW)
            session.staticAttributeVbos[glMesh] = ids[0]
            return ids[0]
        }

        /** Loads one MakeHuman texture (mipmapped, clamped) on this GL thread; 0 if it cannot be read. */
        fun loadMakeHumanTexture(name: String): Int {
            val open = MakeHumanHeadAssets.opener ?: return 0
            val bitmap = try {
                open(name).use { android.graphics.BitmapFactory.decodeStream(it) }
            } catch (e: Exception) {
                null
            } ?: return 0
            val ids = IntArray(1)
            GLES20.glGenTextures(1, ids, 0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
            android.opengl.GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
            bitmap.recycle()
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            return ids[0]
        }

        // Per-frame GL program & uniform/attrib shadow state across the ~15 draw calls/frame
        var activeHandles: ShaderProgramHandles? = null
        var lastMaterialType = Float.NaN
        var lastAllowPubic = -1
        var lastAllowBreath = Float.NaN
        var lastAfWarp = -1
        var lastOnBackTilt = -1
        var lastJoint = -1
        var lastBackMode = -1
        var lastNeckMode = -1
        var lastUseSmoothHole = -1
        var lastUseNaturalPelvic = -1
        var lastDiagUniform = Float.NaN
        var lastInvHeadIsHead = -1
        var lastSupportMesh = -1
        var lastIsGlans = -1
        var lastCanalCut = -1
        var lastSurf0 = Float.NaN
        var lastSurf1 = Float.NaN
        var lastSurf2 = Float.NaN
        var lastSurf3 = Float.NaN
        var lastIsArch = -1
        var lastUseArchWarmFix = -1
        var lastUseInnerLabiaRefine = -1
        var archAlphaAttribState = -1 // -1=unknown, 0=disabled+default(1f), 1=enabled
        var bodyBindAttribState = -1  // -1=unknown, 0=disabled+default, 1=enabled
        var uvAttribState = -1        // -1=unknown, 0=disabled+default(0,0), 1=enabled
        var lastTexMode = Float.NaN
        var lastArchAlphaPass = Float.NaN

        fun useProgramHandles(target: ShaderProgramHandles): ShaderProgramHandles {
            if (activeHandles === target) return target
            GLES20.glUseProgram(target.programId)
            activeHandles = target
            if (target.frameStamp != currentFrameStamp) {
                uploadFrameUniforms(target)
                target.frameStamp = currentFrameStamp
            }
            // Uniform state is per-program in OpenGL ES 2.0, so reset per-draw uniform shadows on program switch.
            lastMaterialType = Float.NaN
            lastAllowPubic = -1
            lastAllowBreath = Float.NaN
            lastAfWarp = -1
            lastOnBackTilt = -1
            lastJoint = -1
            lastBackMode = -1
            lastNeckMode = -1
            lastUseSmoothHole = -1
            lastUseNaturalPelvic = -1
            lastDiagUniform = Float.NaN
            lastInvHeadIsHead = -1
            lastSupportMesh = -1
            lastIsGlans = -1
            lastCanalCut = -1
            lastSurf0 = Float.NaN
            lastSurf1 = Float.NaN
            lastSurf2 = Float.NaN
            lastSurf3 = Float.NaN
            lastIsArch = -1
            lastUseArchWarmFix = -1
            lastUseInnerLabiaRefine = -1
            lastTexMode = Float.NaN
            lastArchAlphaPass = Float.NaN
            return target
        }

        fun setArchAlphaPass(h: ShaderProgramHandles, v: Float) {
            if (h.uArchAlphaPassLoc >= 0 && lastArchAlphaPass != v) {
                GLES20.glUniform1f(h.uArchAlphaPassLoc, v)
                lastArchAlphaPass = v
            }
        }

        /** Binds the MakeHuman UVs and texture for [glMesh]; returns the shader texture mode (0 when off). */
        fun bindMakeHumanTexture(h: ShaderProgramHandles, glMesh: DynamicGlMesh): Float {
            val uv = glMesh.uvData
            var mode = if (uv == null) 0f else makeHumanTexMode(
                isHeadMesh = glMesh === mesh.blossomHeadMesh,
                isLashMesh = glMesh === mesh.blossomEyelashesMesh,
                deform = currentDeform,
                legsMode = legsMode
            )
            if (mode > 0.5f && !session.makeHumanTexFailed) {
                if (session.makeHumanSkinTexId == 0) session.makeHumanSkinTexId = loadMakeHumanTexture("skin.jpg")
                if (session.makeHumanLashTexId == 0) session.makeHumanLashTexId = loadMakeHumanTexture("lash_alpha.png")
                if (session.makeHumanSkinTexId == 0 || session.makeHumanLashTexId == 0) session.makeHumanTexFailed = true
            }
            if (session.makeHumanTexFailed) mode = 0f
            if (mode > 0.5f && uv != null) {
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ensureStaticAttributes(glMesh, uv))
                if (uvAttribState != 1) {
                    GLES20.glEnableVertexAttribArray(aUvLoc)
                    uvAttribState = 1
                }
                GLES20.glVertexAttribPointer(aUvLoc, 2, GLES20.GL_FLOAT, false, 8, 0)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, if (mode < 1.5f) session.makeHumanSkinTexId else session.makeHumanLashTexId)
                if (h.uHeadTexLoc >= 0) GLES20.glUniform1i(h.uHeadTexLoc, 0)
                MakeHumanHeadAssets.meta()?.let { m ->
                    if (cachedMhSkinMeanMeta !== m) {
                        val g = 1.0 / 2.2
                        cachedMhSkinMeanSrgb[0] = Math.pow(m.skinMeanRgb[0].toDouble(), g).toFloat()
                        cachedMhSkinMeanSrgb[1] = Math.pow(m.skinMeanRgb[1].toDouble(), g).toFloat()
                        cachedMhSkinMeanSrgb[2] = Math.pow(m.skinMeanRgb[2].toDouble(), g).toFloat()
                        cachedMhSkinMeanMeta = m
                    }
                    if (h.uTexSkinMeanLoc >= 0) {
                        GLES20.glUniform3f(
                            h.uTexSkinMeanLoc,
                            cachedMhSkinMeanSrgb[0],
                            cachedMhSkinMeanSrgb[1],
                            cachedMhSkinMeanSrgb[2]
                        )
                    }
                }
            } else if (uvAttribState != 0) {
                GLES20.glDisableVertexAttribArray(aUvLoc)
                GLES20.glVertexAttrib2f(aUvLoc, 0f, 0f)
                uvAttribState = 0
            }
            if (h.uTexModeLoc >= 0 && lastTexMode != mode) {
                GLES20.glUniform1f(h.uTexModeLoc, mode)
                lastTexMode = mode
            }
            return mode
        }

        val diagModeNow = currentDeform.betaDiagThighWeightMode.coerceIn(0, BlossomLegIkRig.DIAG_MODE_LANDMARKS_JOINTS)
        val isMeshPartsDiag = diagModeNow == BlossomLegIkRig.DIAG_MODE_MESH_PARTS
        val isNoContourDiag = isMeshPartsDiag ||
            diagModeNow == BlossomLegIkRig.DIAG_MODE_EDGE_STRAIN ||
            diagModeNow == BlossomLegIkRig.DIAG_MODE_TRI_VALIDITY ||
            diagModeNow == BlossomLegIkRig.DIAG_MODE_BOUNDARY_EDGES ||
            diagModeNow == BlossomLegIkRig.DIAG_MODE_AREA_STRAIN ||
            diagModeNow == BlossomLegIkRig.DIAG_MODE_NORMAL_DEVIATION ||
            diagModeNow == BlossomLegIkRig.DIAG_MODE_LANDMARKS_JOINTS
        val useV84RefHair = currentDeform.betaV84CraniofacialSdf && !currentDeform.betaV5PortraitFace &&
            !currentDeform.betaV4SculptedHair && !currentDeform.betaV5NaturalHair
        // The Beta Lab on-back exam angle ([OnBackTilt]): on her back, with her body shown.
        val onBackTiltOn = legsMode && OnBackTilt.examAngle(currentDeform)
        // The Beta Lab all-fours placement on her back: the all-fours pelvis warp on the vulva, perineum and canal.
        val afOnBack = legsMode && OnBackTilt.allFoursPlacement(currentDeform)
        // The Beta Lab pelvis joint on her back ([PelvisJoint]): her pelvis turns as one piece toward her feet.
        val jointOn = legsMode && OnBackTilt.pelvisJoint(currentDeform)
        // Sitting up, whatever reaches above her hips is drawn bent up with her, off its unposed bounds.
        val sitUpOn = legsMode && SitUpBend.angle(currentDeform) > 0f
        // A free pose's lower back ([FreeBack]) bends and tips her: every mesh of hers, off its unposed bounds.
        val drawnPose = if (legsMode) FreeLegPose.of(currentDeform) else null
        val freeBack = drawnPose?.back
        // Lying down, its neck ([FreeNeck]) lets her head down onto the ground; on her back it keeps it on the pillow.
        val freeNeck = drawnPose?.neck ?: lyingBend?.neck

        fun drawMeshList(meshes: List<DynamicGlMesh>, materialType: Float) {
            for (i in meshes.indices) {
                val glMesh = meshes[i]
                if (glMesh.indexCount == 0) continue
                val afWarp = when {
                    afOnBack -> when {
                        glMesh === mesh.vaginalCanalMesh -> 2
                        glMesh === mesh.blossomBodyMesh || glMesh === mesh.blossomVulvaPatchMesh ||
                            glMesh === mesh.glansMesh || glMesh === mesh.labiaHoodArchMesh ||
                            glMesh === mesh.creampieFilmMesh -> 1
                        else -> 0
                    }
                    !legsMode || !currentDeform.allFoursMode -> 0
                    glMesh === mesh.vaginalCanalMesh -> 2
                    glMesh === mesh.blossomBodyMesh || glMesh === mesh.blossomVulvaPatchMesh ||
                        glMesh === mesh.glansMesh || glMesh === mesh.labiaHoodArchMesh ||
                        glMesh === mesh.creampieFilmMesh -> 1
                    currentDeform.supportLevel != 0f && (glMesh === mesh.blossomPalmsMesh ||
                        glMesh === mesh.blossomHandsMesh || materialType == 4f) -> 4
                    materialType != 1f && (currentDeform.supportLevel != 0f || currentDeform.toesTucked) -> 3
                    else -> 0
                }
                // On her back with the exam angle on, the vulva, perineum and canal turn toward her feet.
                val onBackTilt = when {
                    !onBackTiltOn -> 0
                    glMesh === mesh.vaginalCanalMesh -> 2
                    glMesh === mesh.blossomBodyMesh || glMesh === mesh.blossomVulvaPatchMesh ||
                        glMesh === mesh.glansMesh || glMesh === mesh.labiaHoodArchMesh ||
                        glMesh === mesh.creampieFilmMesh -> 1
                    else -> 0
                }
                // With the pelvis joint on, her pelvis turns as one piece; the canal turns rigidly with it.
                // A free pose blends from the joint's turn too ([PelvisJoint.freePose]): the same meshes take it.
                val joint = when {
                    !jointOn && drawnPose == null -> 0
                    glMesh === mesh.vaginalCanalMesh -> 2
                    glMesh === mesh.blossomBodyMesh || glMesh === mesh.blossomVulvaPatchMesh ||
                        glMesh === mesh.glansMesh || glMesh === mesh.labiaHoodArchMesh ||
                        glMesh === mesh.creampieFilmMesh -> 1
                    else -> 0
                }
                // A free pose's lower back: 1 her body and the vulva patch (by where they rest), 2 the canal and what
                // sits in it (with her pelvis), 3 her other meshes (by where they are drawn), 4 her hands and nails (tip
                // only), 0 fluids, drape, table.
                val backMode = when {
                    lyingBend != null -> LyingBend.modeOf(mesh, glMesh, materialType)
                    freeBack == null -> 0
                    glMesh === mesh.blossomBodyMesh || glMesh === mesh.blossomVulvaPatchMesh -> 1
                    glMesh === mesh.vaginalCanalMesh || materialType == 8f || materialType == 10f || materialType == 11f -> 2
                    // Her hands and nails always tip only (a hand by her side is drawn low); her toenails, which share
                    // the nails mesh, are placed back through the tip on the CPU ([FreeBack.placeToenails]).
                    glMesh === mesh.blossomPalmsMesh || glMesh === mesh.blossomHandsMesh || materialType == 4f -> 4
                    materialType == 1f || materialType == 12f -> 0
                    materialType == 13f -> if (glMesh === mesh.creampieFilmMesh) 3 else 0
                    glMesh === mesh.examCushionMesh -> 0
                    else -> 3
                }
                // Its neck: 1 her body (not past her shoulders), 2 her head, face and hair; not her hands or what is no
                // part of her.
                val neckMode = when {
                    freeNeck == null -> 0
                    glMesh === mesh.blossomBodyMesh -> 1
                    glMesh === mesh.blossomPalmsMesh || glMesh === mesh.blossomHandsMesh || materialType == 4f -> 0
                    glMesh === mesh.blossomVulvaPatchMesh || glMesh === mesh.vaginalCanalMesh || glMesh === mesh.examCushionMesh -> 0
                    materialType == 1f || materialType == 8f || materialType in 10f..13f -> 0
                    else -> 2
                }
                // A deformed mesh can extend beyond its unposed bounding box.
                if (afWarp == 0 && onBackTilt == 0 && joint == 0 && backMode == 0 && neckMode == 0 && !(sitUpOn && glMesh.maxY > SitUpBend.Y0) &&
                    !isAabbVisible(glMesh.minX, glMesh.maxX, glMesh.minY, glMesh.maxY, glMesh.minZ, glMesh.maxZ, margin = 0.28f)
                ) {
                    continue
                }

                val useSmoothBodyHole = legsMode && materialType < 0.5f &&
                    currentDeform.betaSmoothBodyHoleCutoff && glMesh === mesh.blossomBodyMesh
                val canalCutInt = when {
                    !mesh.vaginalCanalVisible -> 0
                    glMesh === mesh.blossomVulvaPatchMesh -> 1
                    glMesh === mesh.vaginalCanalMesh -> 2
                    else -> 0
                }
                val isArchMesh = materialType < 0.5f && glMesh === mesh.labiaHoodArchMesh
                val useArchSoftEdge = isArchMesh && currentDeform.betaSoftArchEdge

                // Route opaque meshes to discard-free programs so hardware Early-Z / LRZ skips occluded fragments.
                val needsCutout = when {
                    materialType > 4.5f && materialType < 6.5f -> true
                    materialType < 0.5f -> useSmoothBodyHole || canalCutInt == 1 || useArchSoftEdge
                    else -> false
                }
                val h = useProgramHandles(
                    when {
                        needsCutout -> cutoutHandles
                        materialType < 0.5f -> opaqueSkinHandles
                        else -> opaqueNonSkinHandles
                    }
                )

                if (h.uAfWarpLoc >= 0 && lastAfWarp != afWarp) {
                    GLES20.glUniform4f(h.uAfWarpLoc, AllFoursPelvis.PITCH, AllFoursPelvis.REACH,
                        AllFoursPelvis.LIFT, afWarp.toFloat())
                    lastAfWarp = afWarp
                }
                if (h.uOnBackTiltLoc >= 0 && lastOnBackTilt != onBackTilt) {
                    GLES20.glUniform4f(h.uOnBackTiltLoc, OnBackTilt.ANGLE, OnBackTilt.HINGE_Y, OnBackTilt.HINGE_Z,
                        onBackTilt.toFloat())
                    lastOnBackTilt = onBackTilt
                }
                if (h.uBackTipLoc >= 0 && lastBackMode != backMode) {
                    GLES20.glUniform4f(h.uBackTipLoc, lyingBend?.raise ?: freeBack?.settle ?: 0f, FreeBack.SH_Y, FreeBack.SH_Z, backMode.toFloat())
                    // Her arms' shadows on the bed fall where her arms come.
                    if (lyingBend != null) {
                        val arms = if (backMode == LyingBend.MODE_BED) lyingArms else drawnArms
                        if (h.uLeftElbowPosLoc >= 0) GLES20.glUniform3f(h.uLeftElbowPosLoc, arms[0], arms[1], arms[2])
                        if (h.uRightElbowPosLoc >= 0) GLES20.glUniform3f(h.uRightElbowPosLoc, arms[3], arms[4], arms[5])
                        if (h.uLeftWristPosLoc >= 0) GLES20.glUniform3f(h.uLeftWristPosLoc, arms[6], arms[7], arms[8])
                        if (h.uRightWristPosLoc >= 0) GLES20.glUniform3f(h.uRightWristPosLoc, arms[9], arms[10], arms[11])
                    }
                    lastBackMode = backMode
                }
                if (h.uNeckLoc >= 0 && lastNeckMode != neckMode) {
                    GLES20.glUniform4f(h.uNeckLoc, freeNeck?.nx ?: 1f, freeNeck?.nz ?: 0f, freeNeck?.angle ?: 0f, neckMode.toFloat())
                    lastNeckMode = neckMode
                }
                if (h.uJointLoc >= 0 && lastJoint != joint) {
                    GLES20.glUniform4f(h.uJointLoc, PelvisJoint.ANGLE, PelvisJoint.PIVOT_Y, PelvisJoint.PIVOT_Z,
                        joint.toFloat())
                    lastJoint = joint
                }
                if (h.uMaterialTypeLoc >= 0 && lastMaterialType != materialType) {
                    GLES20.glUniform1f(h.uMaterialTypeLoc, materialType)
                    lastMaterialType = materialType
                }

                val allowPubic = (materialType < 0.5f) &&
                    (glMesh === mesh.blossomBodyMesh || glMesh === mesh.blossomVulvaPatchMesh || glMesh === mesh.pelvisMesh)
                val allowPubicInt = if (allowPubic) 1 else 0
                if (h.uAllowPubicHairLoc >= 0 && lastAllowPubic != allowPubicInt) {
                    GLES20.glUniform1f(h.uAllowPubicHairLoc, if (allowPubic) 1.0f else 0.0f)
                    lastAllowPubic = allowPubicInt
                }
                val isHandBreathMesh = legsMode && (
                    (materialType < 0.5f && (glMesh === mesh.blossomPalmsMesh || glMesh === mesh.blossomHandsMesh)) ||
                        (materialType > 3.5f && materialType < 4.5f && glMesh === mesh.blossomNailsMesh)
                    )
                val allowBreathMode = when {
                    legsMode && materialType < 0.5f && glMesh === mesh.blossomBodyMesh -> 1.25f
                    legsMode && materialType < 0.5f && glMesh === mesh.blossomBreastsMesh -> 1.0f
                    legsMode && materialType > 8.5f && glMesh === mesh.blossomBraMesh -> 1.0f
                    isHandBreathMesh && (handBreathL > 0.0001f || handBreathR > 0.0001f) -> 2.0f
                    else -> 0.0f
                }
                if (h.uAllowBreathingLoc >= 0 && lastAllowBreath != allowBreathMode) {
                    GLES20.glUniform1f(h.uAllowBreathingLoc, allowBreathMode)
                    lastAllowBreath = allowBreathMode
                }
                val useSmoothHoleInt = if (useSmoothBodyHole) 1 else 0
                if (h.uBetaSmoothBodyHoleLoc >= 0 && lastUseSmoothHole != useSmoothHoleInt) {
                    GLES20.glUniform1f(h.uBetaSmoothBodyHoleLoc, if (useSmoothBodyHole) 1.0f else 0.0f)
                    lastUseSmoothHole = useSmoothHoleInt
                }
                val useNaturalPelvicFinish = currentDeform.betaV2NaturalPelvicFinish && materialType < 0.5f &&
                    (glMesh === mesh.blossomBodyMesh ||
                        glMesh === mesh.blossomVulvaPatchMesh ||
                        glMesh === mesh.vaginalCanalMesh ||
                        glMesh === mesh.pelvisMesh ||
                        glMesh === mesh.labiaHoodArchMesh ||
                        glMesh === mesh.glansMesh)
                val useNatPelvicInt = if (useNaturalPelvicFinish) 1 else 0
                if (h.uBetaV2NaturalPelvicFinishLoc >= 0 && lastUseNaturalPelvic != useNatPelvicInt) {
                    GLES20.glUniform1f(h.uBetaV2NaturalPelvicFinishLoc, if (useNaturalPelvicFinish) 1.0f else 0.0f)
                    lastUseNaturalPelvic = useNatPelvicInt
                }
                val useDiagHeatmapMesh = legsMode &&
                    materialType < 0.5f &&
                    currentDeform.betaDiagThighWeightHeatmap &&
                    (isMeshPartsDiag || glMesh === mesh.blossomBodyMesh || glMesh === mesh.blossomVulvaPatchMesh)
                val diagUniformVal = when {
                    !useDiagHeatmapMesh -> 0.0f
                    isMeshPartsDiag -> 2.4f
                    isNoContourDiag -> 2.0f
                    else -> 1.0f
                }
                if (h.uDiagWeightHeatmapLoc >= 0 && lastDiagUniform != diagUniformVal) {
                    GLES20.glUniform1f(h.uDiagWeightHeatmapLoc, diagUniformVal)
                    lastDiagUniform = diagUniformVal
                }

                val vboEntry = ensureMeshBuffers(glMesh)
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboEntry.vboId)
                GLES20.glVertexAttribPointer(aPosLoc, 3, GLES20.GL_FLOAT, false, DynamicGlMesh.STRIDE_BYTES, 0)
                GLES20.glVertexAttribPointer(aNormalLoc, 3, GLES20.GL_FLOAT, false, DynamicGlMesh.STRIDE_BYTES, 12)
                GLES20.glVertexAttribPointer(aMatLoc, 4, GLES20.GL_FLOAT, false, DynamicGlMesh.STRIDE_BYTES, 24)

                val isHeadAnchoredMesh = legsMode && (
                    glMesh === mesh.blossomHeadMesh ||
                        glMesh === mesh.blossomHairMesh ||
                        glMesh === mesh.blossomHairWispsMesh ||
                        glMesh === mesh.blossomEyesMesh ||
                        glMesh === mesh.blossomEyelashesMesh ||
                        glMesh === mesh.blossomEyelidRimsMesh ||
                        glMesh === mesh.blossomMouthInteriorMesh
                    )
                val invHeadInt = if (isHeadAnchoredMesh) 1 else 0
                if (h.uInvHeadMatrixLoc >= 0 && lastInvHeadIsHead != invHeadInt) {
                    GLES20.glUniformMatrix4fv(
                        h.uInvHeadMatrixLoc,
                        1,
                        false,
                        if (isHeadAnchoredMesh) invHeadMatrix else identityMatrix,
                        0
                    )
                    lastInvHeadIsHead = invHeadInt
                }
                val supportMesh = when {
                    !isHeadAnchoredMesh -> 0
                    glMesh === mesh.blossomHeadMesh -> 2
                    else -> 1
                }
                if (h.uSupportLoc >= 0 && lastSupportMesh != supportMesh) {
                    GLES20.glUniform4f(h.uSupportLoc, supportUniform[0], supportUniform[1], supportUniform[2], supportMesh.toFloat())
                    lastSupportMesh = supportMesh
                }
                if (h.uVaginalCanalLoc >= 0 && (canalCutInt != 0 || lastCanalCut != 0)) {
                    val cut = mesh.vaginalCanalCut
                    when (canalCutInt) {
                        1 -> GLES20.glUniform4f(h.uVaginalCanalLoc, cut[0], cut[1], cut[2], cut[3])
                        2 -> GLES20.glUniform4f(h.uVaginalCanalLoc, -1f, 0f, 0f, cut[3])
                        else -> GLES20.glUniform4f(h.uVaginalCanalLoc, 0f, 0f, 0f, 0f)
                    }
                    lastCanalCut = canalCutInt
                }
                val isGlansInt = if (glMesh === mesh.glansMesh) 1 else 0
                if (h.uIsGlansMeshLoc >= 0 && lastIsGlans != isGlansInt) {
                    GLES20.glUniform1f(h.uIsGlansMeshLoc, if (isGlansInt == 1) 1.0f else 0.0f)
                    lastIsGlans = isGlansInt
                }
                if (h.uMeshSurfaceFlagsLoc >= 0) {
                    resolveMeshSurfaceFlagsInto(
                        isSkinPass = materialType < 0.5f,
                        isHeadMesh = legsMode && glMesh === mesh.blossomHeadMesh && glMesh.uvData == null,
                        isEyelidRimMesh = legsMode && glMesh === mesh.blossomEyelidRimsMesh,
                        isBodyMesh = legsMode && glMesh === mesh.blossomBodyMesh,
                        isBreastsMesh = legsMode && glMesh === mesh.blossomBreastsMesh,
                        isPelvicVulvaMesh = (glMesh === mesh.blossomBodyMesh ||
                            glMesh === mesh.blossomVulvaPatchMesh ||
                            glMesh === mesh.vaginalCanalMesh ||
                            glMesh === mesh.pelvisMesh ||
                            glMesh === mesh.labiaHoodArchMesh ||
                            glMesh === mesh.glansMesh),
                        out = meshSurfFlagsOut
                    )
                    if (lastSurf0 != meshSurfFlagsOut[0] || lastSurf1 != meshSurfFlagsOut[1] ||
                        lastSurf2 != meshSurfFlagsOut[2] || lastSurf3 != meshSurfFlagsOut[3]
                    ) {
                        GLES20.glUniform4f(
                            h.uMeshSurfaceFlagsLoc,
                            meshSurfFlagsOut[0],
                            meshSurfFlagsOut[1],
                            meshSurfFlagsOut[2],
                            meshSurfFlagsOut[3]
                        )
                        lastSurf0 = meshSurfFlagsOut[0]
                        lastSurf1 = meshSurfFlagsOut[1]
                        lastSurf2 = meshSurfFlagsOut[2]
                        lastSurf3 = meshSurfFlagsOut[3]
                    }
                }

                val isArchInt = if (isArchMesh) 1 else 0
                if (h.uIsLabiaArchMeshLoc >= 0 && lastIsArch != isArchInt) {
                    GLES20.glUniform1f(h.uIsLabiaArchMeshLoc, if (isArchMesh) 1.0f else 0.0f)
                    lastIsArch = isArchInt
                }
                val useArchWarmFix = isArchMesh && currentDeform.betaWarmTransitionZone
                val useArchWarmInt = if (useArchWarmFix) 1 else 0
                if (h.uBetaWarmTransitionZoneLoc >= 0 && lastUseArchWarmFix != useArchWarmInt) {
                    GLES20.glUniform1f(h.uBetaWarmTransitionZoneLoc, if (useArchWarmFix) 1.0f else 0.0f)
                    lastUseArchWarmFix = useArchWarmInt
                }

                val useInnerLabiaRefine = isArchMesh && currentDeform.betaRefineInnerLabia
                val useInnerLabiaInt = if (useInnerLabiaRefine) 1 else 0
                if (h.uBetaRefineInnerLabiaLoc >= 0 && lastUseInnerLabiaRefine != useInnerLabiaInt) {
                    GLES20.glUniform1f(h.uBetaRefineInnerLabiaLoc, if (useInnerLabiaRefine) 1.0f else 0.0f)
                    lastUseInnerLabiaRefine = useInnerLabiaInt
                }

                if (isArchMesh && (useArchWarmFix || useArchSoftEdge)) {
                    ensureArchExtraBuffers()
                }
                if (useArchSoftEdge) {
                    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, session.archAlphaVboId)
                    if (archAlphaAttribState != 1) {
                        GLES20.glEnableVertexAttribArray(aArchAlphaLoc)
                        archAlphaAttribState = 1
                    }
                    GLES20.glVertexAttribPointer(aArchAlphaLoc, 1, GLES20.GL_FLOAT, false, 4, 0)
                } else if (archAlphaAttribState != 0) {
                    GLES20.glDisableVertexAttribArray(aArchAlphaLoc)
                    GLES20.glVertexAttrib1f(aArchAlphaLoc, 1.0f)
                    archAlphaAttribState = 0
                }
                val useBodyBindCoords = legsMode && glMesh === mesh.blossomBodyMesh
                val useNeckBind = legsMode && glMesh === mesh.blossomHeadMesh &&
                    currentDeform.betaV84CraniofacialSdf && !currentDeform.betaV5PortraitFace &&
                    !currentDeform.betaV84Original && !currentDeform.betaV84RefinedBaseline &&
                    glMesh.uvData == null && mesh.blossomHeadRigCache.headCervicalRotWeights.size == glMesh.vertexCount
                val patchBind = if (legsMode && glMesh === mesh.blossomVulvaPatchMesh) mesh.blossomVulvaPatchBindBuffer else null
                if (patchBind != null) {
                    // The vulva patch reads where it rests (w = -3 marks it), so the pelvis joint turns it, on her
                    // back and on all fours, as the body beside it turns; its shading reads the default as before.
                    ensureVulvaPatchBindBuffer(patchBind)
                    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, session.vulvaPatchBindVboId)
                    if (bodyBindAttribState != 1) {
                        GLES20.glEnableVertexAttribArray(aBodyBindHoleLoc)
                        bodyBindAttribState = 1
                    }
                    GLES20.glVertexAttribPointer(aBodyBindHoleLoc, 4, GLES20.GL_FLOAT, false, 16, 0)
                } else if (useSmoothBodyHole || useBodyBindCoords || useNeckBind) {
                    val bindId = if (useNeckBind) ensureStaticAttributes(glMesh) else {
                        ensureBodyBindHoleBuffer()
                        session.bodyBindHoleVboId
                    }
                    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, bindId)
                    if (bodyBindAttribState != 1) {
                        GLES20.glEnableVertexAttribArray(aBodyBindHoleLoc)
                        bodyBindAttribState = 1
                    }
                    GLES20.glVertexAttribPointer(aBodyBindHoleLoc, 4, GLES20.GL_FLOAT, false, 16, 0)
                } else if (bodyBindAttribState != 0) {
                    GLES20.glDisableVertexAttribArray(aBodyBindHoleLoc)
                    GLES20.glVertexAttrib4f(aBodyBindHoleLoc, 2.0f, 2.0f, -2.0f, 0.0f)
                    bodyBindAttribState = 0
                }
                if (h.uTexModeLoc >= 0) bindMakeHumanTexture(h, glMesh)

                val useSeamAPolyOffset = legsMode && currentDeform.betaSmoothVulvaSeam &&
                    glMesh === mesh.blossomVulvaPatchMesh
                val useSeamOnlyPolyOffset = useSeamAPolyOffset && currentDeform.betaV2SeamOnlyPolyOffset
                if (useSeamOnlyPolyOffset) {
                    ensureVulvaPatchSplitBuffers()
                    setArchAlphaPass(h, 0.0f)
                    if (mesh.vulvaPatchInteriorIndexCount > 0) {
                        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, session.vulvaPatchInteriorIboId)
                        GLES20.glDrawElements(GLES20.GL_TRIANGLES, mesh.vulvaPatchInteriorIndexCount, GLES20.GL_UNSIGNED_SHORT, 0)
                    }
                    if (mesh.vulvaPatchSeamIndexCount > 0) {
                        GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
                        GLES20.glPolygonOffset(SEAM_A_PATCH_POLY_OFFSET_FACTOR, SEAM_A_PATCH_POLY_OFFSET_UNITS)
                        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, session.vulvaPatchSeamIboId)
                        GLES20.glDrawElements(GLES20.GL_TRIANGLES, mesh.vulvaPatchSeamIndexCount, GLES20.GL_UNSIGNED_SHORT, 0)
                        GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
                    }
                } else {
                    if (useSeamAPolyOffset) {
                        GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
                        GLES20.glPolygonOffset(SEAM_A_PATCH_POLY_OFFSET_FACTOR, SEAM_A_PATCH_POLY_OFFSET_UNITS)
                    }
                    val useV4HairTwoPass = legsMode && materialType > 4.5f && materialType < 5.5f &&
                        (currentDeform.betaV4SculptedHair || currentDeform.betaV5NaturalHair || useV84RefHair)
                    val idxType = if (glMesh.usesIntIndices) GLES20.GL_UNSIGNED_INT else GLES20.GL_UNSIGNED_SHORT
                    if (useArchSoftEdge) {
                        setArchAlphaPass(h, 1.0f)
                        if (useArchWarmFix) {
                            if (mesh.labiaHoodArchCoreIndexCount > 0) {
                                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, session.archCoreIboId)
                                GLES20.glDrawElements(GLES20.GL_TRIANGLES, mesh.labiaHoodArchCoreIndexCount, GLES20.GL_UNSIGNED_SHORT, 0)
                            }
                        } else {
                            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, vboEntry.iboId)
                            GLES20.glDrawElements(GLES20.GL_TRIANGLES, glMesh.indexCount, idxType, 0)
                        }

                        setArchAlphaPass(h, 2.0f)
                        GLES20.glEnable(GLES20.GL_BLEND)
                        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                        GLES20.glDepthMask(false)
                        if (useArchWarmFix) {
                            if (mesh.labiaHoodArchSkirtIndexCount > 0) {
                                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, session.archSkirtIboId)
                                GLES20.glDrawElements(GLES20.GL_TRIANGLES, mesh.labiaHoodArchSkirtIndexCount, GLES20.GL_UNSIGNED_SHORT, 0)
                            }
                        } else {
                            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, vboEntry.iboId)
                            GLES20.glDrawElements(GLES20.GL_TRIANGLES, glMesh.indexCount, idxType, 0)
                        }
                        GLES20.glDepthMask(true)
                        GLES20.glDisable(GLES20.GL_BLEND)
                        setArchAlphaPass(h, 0.0f)
                    } else if (useV4HairTwoPass) {
                        GLES20.glDisable(GLES20.GL_BLEND)
                        GLES20.glDepthMask(true)
                        setArchAlphaPass(h, 1.0f)
                        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, vboEntry.iboId)
                        GLES20.glDrawElements(GLES20.GL_TRIANGLES, glMesh.indexCount, idxType, 0)

                        GLES20.glEnable(GLES20.GL_BLEND)
                        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                        GLES20.glDepthMask(false)
                        setArchAlphaPass(h, 2.0f)
                        GLES20.glDrawElements(GLES20.GL_TRIANGLES, glMesh.indexCount, idxType, 0)

                        GLES20.glDepthMask(true)
                        GLES20.glDisable(GLES20.GL_BLEND)
                        setArchAlphaPass(h, 0.0f)
                    } else {
                        setArchAlphaPass(h, 0.0f)
                        val iboId = if (useArchWarmFix) session.archCcwIboId else vboEntry.iboId
                        val drawIdxType = if (useArchWarmFix) GLES20.GL_UNSIGNED_SHORT else idxType
                        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, iboId)
                        GLES20.glDrawElements(GLES20.GL_TRIANGLES, glMesh.indexCount, drawIdxType, 0)
                    }
                    if (useSeamAPolyOffset) {
                        GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
                    }
                }

                // v60.0 Lazy diagnostic GL_LINES overlay (actual wireframe edges & open 1-triangle boundary edges)
                val wantWireOverlay = legsMode && materialType < 0.5f && currentDeform.betaDiagThighWeightHeatmap &&
                    currentDeform.betaDiagWireframe &&
                    (glMesh === mesh.blossomBodyMesh || glMesh === mesh.blossomVulvaPatchMesh || glMesh === mesh.labiaHoodArchMesh)
                val wantBoundaryOverlay = legsMode && materialType < 0.5f && currentDeform.betaDiagThighWeightHeatmap &&
                    diagModeNow == BlossomLegIkRig.DIAG_MODE_BOUNDARY_EDGES &&
                    (glMesh === mesh.blossomBodyMesh || glMesh === mesh.blossomVulvaPatchMesh)
                if ((wantWireOverlay || wantBoundaryOverlay) && h.uDiagWeightHeatmapLoc >= 0) {
                    if (vboEntry.diagLineIndexVersion != glMesh.indexVersion) {
                        val (wireIdx, boundIdx) = BlossomLegIkRig.buildWireframeAndBoundaryLineIndices(glMesh)
                        if (vboEntry.wireframeIboId == 0) {
                            val ids = IntArray(2)
                            GLES20.glGenBuffers(2, ids, 0)
                            vboEntry.wireframeIboId = ids[0]
                            vboEntry.boundaryIboId = ids[1]
                        }
                        vboEntry.wireframeIndexCount = wireIdx.size
                        if (wireIdx.isNotEmpty()) {
                            val wb = java.nio.ByteBuffer.allocateDirect(wireIdx.size * 2).order(java.nio.ByteOrder.nativeOrder()).asShortBuffer()
                            wb.put(wireIdx); wb.position(0)
                            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, vboEntry.wireframeIboId)
                            GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, wireIdx.size * 2, wb, GLES20.GL_STATIC_DRAW)
                        }
                        vboEntry.boundaryIndexCount = boundIdx.size
                        if (boundIdx.isNotEmpty()) {
                            val bb = java.nio.ByteBuffer.allocateDirect(boundIdx.size * 2).order(java.nio.ByteOrder.nativeOrder()).asShortBuffer()
                            bb.put(boundIdx); bb.position(0)
                            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, vboEntry.boundaryIboId)
                            GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, boundIdx.size * 2, bb, GLES20.GL_STATIC_DRAW)
                        }
                        vboEntry.diagLineIndexVersion = glMesh.indexVersion
                    }
                    setArchAlphaPass(h, 0.0f)
                    GLES20.glDepthFunc(GLES20.GL_LEQUAL)
                    if (wantWireOverlay && vboEntry.wireframeIndexCount > 0) {
                        GLES20.glUniform1f(h.uDiagWeightHeatmapLoc, 3.0f)
                        lastDiagUniform = 3.0f
                        GLES20.glLineWidth(1.5f)
                        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, vboEntry.wireframeIboId)
                        GLES20.glDrawElements(GLES20.GL_LINES, vboEntry.wireframeIndexCount, GLES20.GL_UNSIGNED_SHORT, 0)
                    }
                    if (wantBoundaryOverlay && vboEntry.boundaryIndexCount > 0) {
                        GLES20.glUniform1f(h.uDiagWeightHeatmapLoc, 4.0f)
                        lastDiagUniform = 4.0f
                        GLES20.glLineWidth(3.5f)
                        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, vboEntry.boundaryIboId)
                        GLES20.glDrawElements(GLES20.GL_LINES, vboEntry.boundaryIndexCount, GLES20.GL_UNSIGNED_SHORT, 0)
                    }
                    GLES20.glDepthFunc(GLES20.GL_LESS)
                    GLES20.glLineWidth(1.0f)
                }
            }
        }

        if (legsMode) {
            // v64.0 Front-to-back opaque ordering: render opaque body/skin/nails/eyes/hair BEFORE
            // background cushion drape so hardware Early-Z skips occluded mattress fragments!
            drawMeshList(mesh.blossomSkinMeshes, materialType = 0.0f)
            if (mesh.blossomButtPlugMeshes.isNotEmpty()) {
                GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
                GLES20.glPolygonOffset(-1.5f, -1.5f)
                drawMeshList(mesh.blossomButtPlugMeshes, materialType = 8.0f)
                GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
            }
            if (mesh.blossomBraMeshes.isNotEmpty()) {
                GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
                GLES20.glPolygonOffset(-1.0f, -1.0f)
                drawMeshList(mesh.blossomBraMeshes, materialType = 9.0f)
                GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
            }
            if ((currentDeform.betaV4MouthAndJaw || currentDeform.betaV5PortraitFace || currentDeform.betaV81NoseAndLipMouth || currentDeform.betaV82OpenMouthAndSkin || currentDeform.betaV83AnatomicalFaceSculpt || currentDeform.betaV84CraniofacialSdf) && currentDeform.mouthOpen > 0.01f) {
                // Pass H (v75.0 / v76.0 / v81.0 / v82.0 / v83.0 / v84.0): 3D recessed oral vault, sculpted upper & lower teeth/gumlines, and moist 3D tongue
                drawMeshList(mesh.blossomMouthInteriorMeshes, materialType = 7.0f)
            }
            // Vibrator or tampon in the canal (opaque, like the canal itself)
            if (mesh.blossomCanalToyMeshes.isNotEmpty()) {
                drawMeshList(mesh.blossomCanalToyMeshes, materialType = 11.0f)
            }
            // Pull 3D keratin nail plates cleanly forward in 16-bit depth buffer to prevent any finger-skin Z-fighting
            GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
            GLES20.glPolygonOffset(-2.0f, -2.0f)
            drawMeshList(mesh.blossomNailMeshes, materialType = 4.0f)
            GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
            // Eyeballs are drawn after the head/eyelid skin pass. Use GL_LESS so any quantized
            // depth tie resolves in favor of the already-drawn eyelid, and apply a gentle positive
            // depth bias while blinking/closing so eyeballs never poke through closed eyelids at
            // distant full-body camera views even on 16-bit depth fallback GPUs.
            val eyeBlinkBiasActive = maxOf(
                currentDeform.eyeBlink.coerceIn(0f, 1f),
                (currentDeform.eyeBlink + currentDeform.eyeBlinkRightOffset).coerceIn(0f, 1f)
            ) > 0.04f
            GLES20.glDepthFunc(GLES20.GL_LESS)
            if (eyeBlinkBiasActive) {
                GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
                GLES20.glPolygonOffset(1.0f, 1.5f)
            }
            drawMeshList(mesh.blossomEyeMeshes, materialType = 2.0f)
            if (eyeBlinkBiasActive) {
                GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
            }
            GLES20.glDepthFunc(GLES20.GL_LEQUAL)
            if (currentDeform.betaV4EyesAndEyelids || currentDeform.betaV5PortraitFace || currentDeform.betaV81EyelidAndEyeRealism || currentDeform.betaV82EyelidEyeIntegration || currentDeform.betaV83AnatomicalFaceSculpt || currentDeform.betaV84CraniofacialSdf) {
                // Smooth parametric 3D upper & lower eyelid rim collars with flush waterline & inner caruncle
                drawMeshList(mesh.blossomEyelidRimMeshes, materialType = 0.0f)
            }
            drawMeshList(mesh.blossomHairMeshes, materialType = 3.0f)
            if (drapeAlphaVal >= 0.995f) {
                drawMeshList(mesh.blossomDrapeMeshes, materialType = 1.0f)
            }
            if (currentDeform.betaRealismEyesAndLashes || currentDeform.betaV4EyesAndEyelids || currentDeform.betaV5PortraitFace || currentDeform.betaV81EyelidAndEyeRealism || currentDeform.betaV82EyelidEyeIntegration || currentDeform.betaV83AnatomicalFaceSculpt || currentDeform.betaV84CraniofacialSdf) {
                // Pass G: Alpha-feathered 3D upper & lower eyelash fans (depth-tested, no depth write)
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                GLES20.glDepthMask(false)
                drawMeshList(mesh.blossomEyelashMeshes, materialType = 6.0f)
                GLES20.glDepthMask(true)
                GLES20.glDisable(GLES20.GL_BLEND)
            }
            val useV84RefHairDraw = currentDeform.betaV84CraniofacialSdf && !currentDeform.betaV5PortraitFace &&
                !currentDeform.betaV4SculptedHair && !currentDeform.betaV5NaturalHair
            if (currentDeform.betaV5NaturalHair || currentDeform.betaV4SculptedHair || useV84RefHairDraw) {
                // Pass F (v75.0 / v76.0 / v84.0): 2-pass AAA depth-writing continuous layered hair locks + soft feathered wispy ends
                drawMeshList(mesh.blossomHairWispMeshes, materialType = 5.0f)
            } else if (currentDeform.betaRealismLayeredHair) {
                // Pass F: Legacy alpha-feathered layered hair wisps, baby hairs & backlit flyaways
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                GLES20.glDepthMask(false)
                drawMeshList(mesh.blossomHairWispMeshes, materialType = 5.0f)
                GLES20.glDepthMask(true)
                GLES20.glDisable(GLES20.GL_BLEND)
            }
            if (mesh.blossomSpeculumMeshes.isNotEmpty()) {
                // Clear speculum: blended over everything opaque, depth-tested but not depth-writing.
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                GLES20.glDepthMask(false)
                drawMeshList(mesh.blossomSpeculumMeshes, materialType = 10.0f)
                GLES20.glDepthMask(true)
                GLES20.glDisable(GLES20.GL_BLEND)
            }
            if (mesh.blossomUrineMeshes.isNotEmpty()) {
                // "Urinate": the stream and puddle, clear liquid blended over the scene.
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                GLES20.glDepthMask(false)
                drawMeshList(mesh.blossomUrineMeshes, materialType = 12.0f)
                GLES20.glDepthMask(true)
                GLES20.glDisable(GLES20.GL_BLEND)
            }
            if (mesh.blossomCreampieMeshes.isNotEmpty()) {
                // "Creampie": semen pooled at the opening and running down from it (and dripping off her on all
                // fours), thick translucent liquid.
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                GLES20.glDepthMask(false)
                drawMeshList(mesh.blossomCreampieMeshes, materialType = 13.0f)
                GLES20.glDepthMask(true)
                GLES20.glDisable(GLES20.GL_BLEND)
            }
            if (drapeAlphaVal < 0.995f) {
                // Looking up from beneath the exam table: draw the sheet nearly transparent
                // over the scene without writing depth so Blossom stays clearly visible through it.
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                GLES20.glDepthMask(false)
                drawMeshList(mesh.blossomDrapeMeshes, materialType = 1.0f)
                GLES20.glDepthMask(true)
                GLES20.glDisable(GLES20.GL_BLEND)
            }
        } else {
            drawMeshList(mesh.coreMeshes, materialType = 0.0f)
            if (mesh.blossomButtPlugMeshes.isNotEmpty()) {
                GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
                GLES20.glPolygonOffset(-1.5f, -1.5f)
                drawMeshList(mesh.blossomButtPlugMeshes, materialType = 8.0f)
                GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
            }
        }

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        GLES20.glDisableVertexAttribArray(aPosLoc)
        GLES20.glDisableVertexAttribArray(aNormalLoc)
        GLES20.glDisableVertexAttribArray(aMatLoc)
        if (aArchAlphaLoc >= 0) {
            GLES20.glDisableVertexAttribArray(aArchAlphaLoc)
        }
        if (aBodyBindHoleLoc >= 0) {
            GLES20.glDisableVertexAttribArray(aBodyBindHoleLoc)
        }

        if (session.generation != renderGeneration || session.teardownPosted || !isGlReady) return
        // Drain GPU rasterization before eglSwapBuffers on software/slow GPUs so HWUI fenceWait
        // never times out, while letting fast hardware GPUs stay pipelined at 60–120 FPS.
        if (isSoftwareRenderer || lastFrameDurationMs > 38L) {
            GLES20.glFinish()
        }
        val swapped = EGL14.eglSwapBuffers(session.eglDisplay, session.eglSurface)
        if (!swapped) {
            val eglErr = EGL14.eglGetError()
            if (eglErr == EGL14.EGL_BAD_SURFACE || eglErr == EGL14.EGL_CONTEXT_LOST) {
                isGlReady = false
            }
            return
        }

        val frameMs = ((System.nanoTime() - frameStartNs) / 1_000_000L).coerceAtLeast(0L)
        lastFrameDurationMs = frameMs

        // Schedule smooth display-refresh-paced ticks on fast hardware GPUs while gracefully backing
        // off on slower/software GPUs so HWUI compositor fences never starve or time out.
        val answering = hairSpringSettling || naturalMotion.settling
        val headRegionVisible = (answering || natural) && legsMode &&
            isAabbVisible(-1.25f, 1.25f, 4.95f, 7.20f, -0.75f, 1.35f, margin = 0.20f)
        val breathingRegionVisible = legsMode && isAabbVisible(-1.50f, 1.50f, 1.08f, 4.86f, -0.50f, 1.25f, margin = 0.10f)
        if ((breathingRegionVisible || headRegionVisible || naturalMotion.settling) && isGlReady && isHostVisible && !isHostPaused &&
            session.generation == renderGeneration && !session.teardownPosted && !session.breathTickerScheduled
        ) {
            val targetPeriodMs = displayRefreshPeriodMs()
            val nextDelayMs = when {
                // Only her slow sway to show: no more frames than it changes in.
                !breathingRegionVisible && !answering -> max((NaturalMotion.HEAD_SWAY_EVERY * 1000f).toLong(), frameMs * 2L)
                frameMs <= targetPeriodMs -> (targetPeriodMs - frameMs).coerceAtLeast(1L)
                frameMs <= 36L -> 4L
                headRegionVisible && answering -> frameMs.coerceIn(24L, 120L)
                else -> (frameMs * 2L).coerceIn(66L, 350L)
            }
            session.breathTickerScheduled = true
            session.handler.postDelayed(breathTicker, nextDelayMs)
        }
    }

    private fun releaseGlInternal(session: RenderSession) {
        if (session.generation == renderGeneration) {
            isGlReady = false
        }
        if (session.eglDisplay != EGL14.EGL_NO_DISPLAY && session.eglContext != EGL14.EGL_NO_CONTEXT) {
            if (session.meshVbos.isNotEmpty()) {
                val ids = IntArray(session.meshVbos.size * 4)
                var k = 0
                session.meshVbos.values.forEach { entry ->
                    ids[k++] = entry.vboId
                    ids[k++] = entry.iboId
                    if (entry.wireframeIboId != 0) ids[k++] = entry.wireframeIboId
                    if (entry.boundaryIboId != 0) ids[k++] = entry.boundaryIboId
                }
                GLES20.glDeleteBuffers(k, ids, 0)
                session.meshVbos.clear()
            }
            if (session.archCcwIboId != 0) {
                val extras = intArrayOf(
                    session.archAlphaVboId,
                    session.archCcwIboId,
                    session.archCoreIboId,
                    session.archSkirtIboId
                )
                GLES20.glDeleteBuffers(extras.size, extras, 0)
                session.archAlphaVboId = 0
                session.archCcwIboId = 0
                session.archCoreIboId = 0
                session.archSkirtIboId = 0
            }
            if (session.vulvaPatchInteriorIboId != 0) {
                val patchSplitIds = intArrayOf(
                    session.vulvaPatchInteriorIboId,
                    session.vulvaPatchSeamIboId
                )
                GLES20.glDeleteBuffers(patchSplitIds.size, patchSplitIds, 0)
                session.vulvaPatchInteriorIboId = 0
                session.vulvaPatchSeamIboId = 0
            }
            if (session.bodyBindHoleVboId != 0) {
                val bindHoleIds = intArrayOf(session.bodyBindHoleVboId)
                GLES20.glDeleteBuffers(1, bindHoleIds, 0)
                session.bodyBindHoleVboId = 0
                session.bodyBindHoleVersion = -1
            }
            if (session.vulvaPatchBindVboId != 0) {
                GLES20.glDeleteBuffers(1, intArrayOf(session.vulvaPatchBindVboId), 0)
                session.vulvaPatchBindVboId = 0
                session.vulvaPatchBindVersion = -1
            }
            if (session.staticAttributeVbos.isNotEmpty()) {
                val uvIds = session.staticAttributeVbos.values.toIntArray()
                GLES20.glDeleteBuffers(uvIds.size, uvIds, 0)
                session.staticAttributeVbos.clear()
            }
            val texIds = intArrayOf(
                session.makeHumanSkinTexId,
                session.makeHumanLashTexId,
                session.noiseTexId
            ).filter { it != 0 }.toIntArray()
            if (texIds.isNotEmpty()) GLES20.glDeleteTextures(texIds.size, texIds, 0)
            session.makeHumanSkinTexId = 0
            session.makeHumanLashTexId = 0
            session.noiseTexId = 0
            session.opaqueSkinHandles?.let { h ->
                if (h.programId != 0 && h.programId != session.programId) GLES20.glDeleteProgram(h.programId)
            }
            session.opaqueNonSkinHandles?.let { h ->
                if (h.programId != 0 && h.programId != session.programId) GLES20.glDeleteProgram(h.programId)
            }
            session.opaqueSkinHandles = null
            session.opaqueNonSkinHandles = null
            session.cutoutHandles = null
            if (session.programId != 0) {
                GLES20.glDeleteProgram(session.programId)
                session.programId = 0
            }
            EGL14.eglMakeCurrent(
                session.eglDisplay,
                EGL14.EGL_NO_SURFACE,
                EGL14.EGL_NO_SURFACE,
                EGL14.EGL_NO_CONTEXT
            )
            if (session.eglSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(session.eglDisplay, session.eglSurface)
                session.eglSurface = EGL14.EGL_NO_SURFACE
            }
            if (session.eglContext != EGL14.EGL_NO_CONTEXT) {
                EGL14.eglDestroyContext(session.eglDisplay, session.eglContext)
                session.eglContext = EGL14.EGL_NO_CONTEXT
            }
            EGL14.eglTerminate(session.eglDisplay)
            session.eglDisplay = EGL14.EGL_NO_DISPLAY
        } else {
            session.meshVbos.clear()
            session.programId = 0
            session.cutoutHandles = null
            session.opaqueSkinHandles = null
            session.opaqueNonSkinHandles = null
            session.noiseTexId = 0
        }
        session.ownedSceneMesh?.let { owned ->
            releaseSceneMeshToCache(owned)
            if (sceneMesh === owned) sceneMesh = null
            session.ownedSceneMesh = null
        }
    }

    private fun compileProgram(vsSrc: String, fsSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsSrc)
        if (vs == 0) return 0
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsSrc)
        if (fs == 0) {
            GLES20.glDeleteShader(vs)
            return 0
        }
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glBindAttribLocation(program, ATTR_POS, "aPos")
        GLES20.glBindAttribLocation(program, ATTR_NORMAL, "aNormal")
        GLES20.glBindAttribLocation(program, ATTR_MAT, "aMat")
        GLES20.glBindAttribLocation(program, ATTR_ARCH_ALPHA, "aArchAlpha")
        GLES20.glBindAttribLocation(program, ATTR_BODY_BIND_HOLE, "aBodyBindHole")
        GLES20.glBindAttribLocation(program, ATTR_UV, "aUv")
        GLES20.glLinkProgram(program)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        if (linkStatus[0] == 0) {
            GLES20.glDeleteProgram(program)
            return 0
        }
        return program
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    companion object {
        private const val ATTR_POS = 0
        private const val ATTR_NORMAL = 1
        private const val ATTR_MAT = 2
        private const val ATTR_ARCH_ALPHA = 3
        private const val ATTR_BODY_BIND_HOLE = 4
        private const val ATTR_UV = 5

        // Thread-safe retained procedural mesh cache across TextureView surface recreations
        // (tab switches, orientation changes, and foldable display transitions).
        private val sceneMeshCacheLock = Object()
        private var cachedSceneMesh: VulvaAnatomySceneMesh? = null
        private var cachedSceneMeshLegsMode: Boolean = true
        private var cachedSceneMeshInUse: Boolean = false

        private fun checkoutOrBuildSceneMesh(
            initialState: VulvaDeformationState,
            includeLithotomyBody: Boolean
        ): VulvaAnatomySceneMesh {
            var reused: VulvaAnatomySceneMesh? = null
            synchronized(sceneMeshCacheLock) {
                if (cachedSceneMesh != null && cachedSceneMeshLegsMode == includeLithotomyBody && cachedSceneMeshInUse) {
                    try {
                        sceneMeshCacheLock.wait(80L)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                    }
                }
                if (cachedSceneMesh != null && cachedSceneMeshLegsMode == includeLithotomyBody && !cachedSceneMeshInUse) {
                    cachedSceneMeshInUse = true
                    reused = cachedSceneMesh
                }
            }
            if (reused != null) {
                reused!!.update(initialState, includeLithotomyBody = includeLithotomyBody)
                return reused!!
            }
            val built = VulvaAnatomySceneMesh(
                initialState = initialState,
                includeLithotomyBody = includeLithotomyBody
            )
            synchronized(sceneMeshCacheLock) {
                if (!cachedSceneMeshInUse) {
                    cachedSceneMesh = built
                    cachedSceneMeshLegsMode = includeLithotomyBody
                    cachedSceneMeshInUse = true
                }
            }
            return built
        }

        private fun releaseSceneMeshToCache(mesh: VulvaAnatomySceneMesh) {
            synchronized(sceneMeshCacheLock) {
                if (cachedSceneMesh === mesh) {
                    cachedSceneMeshInUse = false
                    sceneMeshCacheLock.notifyAll()
                }
            }
        }

        /**
         * Deterministic 256x256 2-channel RGBA lookup table for IQ's 1-tap hardware-bilinear 3D value noise.
         * R stores lattice value at (x, y); G stores lattice value at ((x + 37) & 255, (y + 17) & 255),
         * allowing exact trilinear 3D value noise from a single texture2D() fetch + 1 mix().
         */
        private val noiseTexBytes: ByteArray by lazy {
            val size = 256
            val grid = IntArray(size * size)
            for (y in 0 until size) {
                for (x in 0 until size) {
                    var h = (x * 374761393) xor (y * 668265263) xor 0x5bf03635
                    h = (h xor (h ushr 13)) * 1274126177
                    h = h xor (h ushr 16)
                    grid[y * size + x] = h and 0xFF
                }
            }
            val rgba = ByteArray(size * size * 4)
            for (y in 0 until size) {
                val gy = (y + 17) and 255
                for (x in 0 until size) {
                    val gx = (x + 37) and 255
                    val dst = (y * size + x) * 4
                    rgba[dst] = grid[y * size + x].toByte()
                    rgba[dst + 1] = grid[gy * size + gx].toByte()
                    rgba[dst + 2] = 0
                    rgba[dst + 3] = (-1).toByte()
                }
            }
            rgba
        }

        /**
         * Cap TextureView GL backbuffer pixel count (~1162x1162 on a passport foldable, native 1.0x on 1080p)
         * so ultra-high-DPI / QHD displays maintain 60+ FPS with crisp hardware-filtered upscaling.
         */
        internal const val MAX_RENDER_BUFFER_PIXELS = 1_350_000L
        /** Lighter backbuffer cap for software/emulated GPUs (SwiftShader/llvmpipe) to keep frame times well under fence timeouts. */
        internal const val SOFTWARE_RENDER_BUFFER_PIXELS = 320_000L
        internal const val SEAM_A_PATCH_POLY_OFFSET_FACTOR = -0.75f
        internal const val SEAM_A_PATCH_POLY_OFFSET_UNITS = -1.0f
        internal const val SEAM_D_HOLE_OVAL_R = 0.93f

        /**
         * Pre-fix Seam D predicate mirror (evaluated on posed aPos/vRestPos and posed normalZ).
         * Kept solely for isolated regression tests proving posed thigh cutouts before the fix.
         */
        internal fun evaluateLegacyPosedSeamDDiscard(
            posedX: Float,
            posedY: Float,
            posedZ: Float,
            normalZ: Float,
            betaSmoothBodyHoleCutoff: Boolean,
            holeOvalRThreshold: Float = SEAM_D_HOLE_OVAL_R
        ): Boolean {
            if (!betaSmoothBodyHoleCutoff) return false
            val ox = posedX / BlossomSdfBodyBuilder.PATCH_RX
            val oy = (posedY - BlossomSdfBodyBuilder.PATCH_CENTER_Y) / BlossomSdfBodyBuilder.PATCH_RY
            val rawR = kotlin.math.sqrt(ox * ox + oy * oy)
            val effEy = if (oy < 0f) {
                val ry = BlossomSdfBodyBuilder.inferiorPatchRyAt(kotlin.math.abs(ox), rawR)
                oy * (BlossomSdfBodyBuilder.PATCH_RY / ry)
            } else {
                oy
            }
            val holeOvalR = kotlin.math.sqrt(ox * ox + effEy * effEy)
            return posedZ > -0.92f && normalZ > 0.04f && holeOvalR < holeOvalRThreshold
        }

        /**
         * Exact CPU mirror of the fixed Seam D fragment discard predicate in FRAGMENT_SHADER_PART_2,
         * evaluated strictly from unposed bind-pose pelvic coordinates (aBodyBindHole / vBodyBindHole).
         */
        internal fun evaluateBindPoseSeamDDiscard(
            bindOvalX: Float,
            bindOvalY: Float,
            bindZ: Float,
            bindNz: Float,
            betaSmoothBodyHoleCutoff: Boolean,
            holeOvalRThreshold: Float = SEAM_D_HOLE_OVAL_R
        ): Boolean {
            if (!betaSmoothBodyHoleCutoff) return false
            val rawR = kotlin.math.sqrt(bindOvalX * bindOvalX + bindOvalY * bindOvalY)
            val effEy = if (bindOvalY < 0f) {
                val ry = BlossomSdfBodyBuilder.inferiorPatchRyAt(kotlin.math.abs(bindOvalX), rawR)
                bindOvalY * (BlossomSdfBodyBuilder.PATCH_RY / ry)
            } else {
                bindOvalY
            }
            val holeOvalR = kotlin.math.sqrt(bindOvalX * bindOvalX + effEy * effEy)
            return bindZ > -0.92f && bindNz > 0.04f && holeOvalR < holeOvalRThreshold
        }

        const val DEFAULT_FOV_DEG = 40f
        const val MIN_FOV_DEG = 22f
        const val MAX_FOV_DEG = 68f

        /**
         * Distance compensation factor that maintains constant projected framing size
         * at the look-at target plane while changing camera perspective (FOV).
         * Returns exactly 1.0f at [DEFAULT_FOV_DEG] (40 deg).
         */
        fun fovDistanceCompensation(fovDeg: Float): Float {
            val clamped = fovDeg.coerceIn(MIN_FOV_DEG, MAX_FOV_DEG)
            val baseTan = tan(Math.toRadians(DEFAULT_FOV_DEG * 0.5))
            val curTan = tan(Math.toRadians(clamped * 0.5))
            return (baseTan / curTan).toFloat()
        }

        /**
         * Computes exam-sheet opacity (`0.06f..1.0f`) from camera height relative to the active
         * exam table surface. Returns `1.0f` when viewing from above the table and fades smoothly
         * to `0.06f` (almost completely transparent) when looking upward from beneath the sheet.
         */
        internal fun computeDrapeOpacity(
            camX: Float,
            camY: Float,
            camZ: Float,
            allFoursMode: Boolean,
            ground: Ground? = null
        ): Float {
            val heightAboveTable = if (allFoursMode && ground != null && !ground.isAllFours) {
                ground.clear(camX, camY, camZ)
            } else if (allFoursMode) {
                val tableZ = BlossomBodyBuilder.allFoursTableSurfaceZ(camY)
                (tableZ - camZ) * (-BlossomBodyBuilder.ALL_FOURS_UP_Z)
            } else {
                val tableZ = BlossomBodyBuilder.mattressSurfaceZ(camY.coerceIn(-7.65f, 8.55f))
                camZ - tableZ
            }
            val t = ((heightAboveTable + 0.30f) / 0.42f).coerceIn(0f, 1f)
            val smooth = t * t * (3f - 2f * t)
            return 0.06f + 0.94f * smooth
        }

        /**
         * Explicit per-mesh anatomical surface identification flags (`uMeshSurfaceFlags`):
         * - `x` (headSurface): head skin & eyelid rims (eligible for facial skin velvet/pores/lash-rim)
         * - `y` (torsoChestSurface): torso & breasts (eligible for chest flush, areola, clavicle sheen, neck blend)
         * - `z` (pelvicVulvaSurface): pelvic/vulva meshes (eligible for pelvic skin, mucosa pinkness, wetness)
         * - `w` (headLandmarks): strictly `blossomHeadMesh` (per-pixel lips, eyebrows, nostrils, freckles, hairline)
         *
         * Hands (`blossomHandsMesh`), palms (`blossomPalmsMesh`), and toes (`blossomToesMesh`) strictly
         * receive `(0, 0, 0, 0)` so moving hands in front of the face, chest, or pelvis can NEVER
         * receive facial lips/nostrils/brows, chest pigmentation, or pelvic shading artifacts.
         */
        internal fun resolveMeshSurfaceFlagsInto(
            isSkinPass: Boolean,
            isHeadMesh: Boolean,
            isEyelidRimMesh: Boolean,
            isBodyMesh: Boolean,
            isBreastsMesh: Boolean,
            isPelvicVulvaMesh: Boolean,
            out: FloatArray
        ) {
            if (!isSkinPass) {
                out[0] = 0f; out[1] = 0f; out[2] = 0f; out[3] = 0f
                return
            }
            out[0] = if (isHeadMesh || isEyelidRimMesh) 1f else 0f
            out[1] = if (isBodyMesh || isBreastsMesh) 1f else 0f
            out[2] = if (isPelvicVulvaMesh) 1f else 0f
            out[3] = if (isHeadMesh) 1f else 0f
        }

        internal fun resolveMeshSurfaceFlags(
            isSkinPass: Boolean,
            isHeadMesh: Boolean,
            isEyelidRimMesh: Boolean,
            isBodyMesh: Boolean,
            isBreastsMesh: Boolean,
            isPelvicVulvaMesh: Boolean
        ): FloatArray {
            val out = FloatArray(4)
            resolveMeshSurfaceFlagsInto(
                isSkinPass, isHeadMesh, isEyelidRimMesh, isBodyMesh, isBreastsMesh, isPelvicVulvaMesh, out
            )
            return out
        }

        /**
         * Scales the perspective near plane proportionally to camera orbit radius so distant
         * full-body views preserve tight depth-buffer resolution (preventing closed eyelids from
         * Z-fighting with the eyeball behind them) while macro close-ups retain zNear = 0.18f.
         * Screen-space (x, y) projection is mathematically invariant to zNear.
         */
        internal fun computeNearPlaneForRadius(radius: Float): Float =
            (radius * 0.08f).coerceIn(0.18f, 2.5f)

        fun computeMatricesInto(
            cam: VulvaCamera3D,
            aspect: Float,
            model: FloatArray,
            view: FloatArray,
            proj: FloatArray,
            vp: FloatArray,
            mvp: FloatArray,
            outCamPos: FloatArray
        ) {
            Matrix.setIdentityM(model, 0)
            val clampedFov = cam.fovDeg.coerceIn(MIN_FOV_DEG, MAX_FOV_DEG)
            // Expanded zoom range (0.10 = Blossom 1:1 Head-to-Toe Full Body + Exam Table, 1.95 = Macro Close-Up)
            // Compensated by tan(40°/2) / tan(fov/2) so framing stays locked as FOV adjusts perspective!
            val radius = cam.orbitRadius()
            val yawRad = Math.toRadians(cam.yawDeg.toDouble()).toFloat()
            val pitchRad = Math.toRadians(cam.pitchDeg.toDouble()).toFloat()

            val cosPitch = cos(pitchRad)
            val sinPitch = sin(pitchRad)
            val sinYaw = sin(yawRad)
            val cosYaw = cos(yawRad)
            val eyeX: Float
            val eyeY: Float
            val eyeZ: Float
            val g = cam.ground
            if (cam.allFours && g != null && !g.isAllFours) {
                // Another ground: its side, forward and up take the table's (1, 0, 0), forward and up.
                eyeX = cam.targetX - radius * cosPitch * (sinYaw * g.sideX + cosYaw * g.fwdX) + radius * sinPitch * g.upX
                eyeY = cam.targetY - radius * cosPitch * (sinYaw * g.sideY + cosYaw * g.fwdY) + radius * sinPitch * g.upY
                eyeZ = cam.targetZ - radius * cosPitch * (sinYaw * g.sideZ + cosYaw * g.fwdZ) + radius * sinPitch * g.upZ
                Matrix.setLookAtM(view, 0, eyeX, eyeY, eyeZ, cam.targetX, cam.targetY, cam.targetZ, g.upX, g.upY, g.upZ)
            } else if (cam.allFours) {
                val upY = BlossomBodyBuilder.ALL_FOURS_UP_Y
                val upZ = BlossomBodyBuilder.ALL_FOURS_UP_Z
                val fwdY = BlossomBodyBuilder.ALL_FOURS_FWD_Y
                val fwdZ = BlossomBodyBuilder.ALL_FOURS_FWD_Z
                eyeX = cam.targetX - radius * cosPitch * sinYaw
                eyeY = cam.targetY - radius * cosPitch * cosYaw * fwdY + radius * sinPitch * upY
                eyeZ = cam.targetZ - radius * cosPitch * cosYaw * fwdZ + radius * sinPitch * upZ
                Matrix.setLookAtM(view, 0, eyeX, eyeY, eyeZ, cam.targetX, cam.targetY, cam.targetZ, 0f, upY, upZ)
            } else {
                eyeX = cam.targetX + radius * cosPitch * sinYaw
                eyeY = cam.targetY + radius * sinPitch
                eyeZ = cam.targetZ + radius * cosPitch * cosYaw
                Matrix.setLookAtM(view, 0, eyeX, eyeY, eyeZ, cam.targetX, cam.targetY, cam.targetZ, 0f, 1f, 0f)
            }
            // Extended far plane (115f) guarantees zero clipping even at telephoto 22° full-body distance compensation.
            // Distance-scaled near plane keeps 24-bit and 16-bit depth precision crisp at full-body range.
            val zNear = computeNearPlaneForRadius(radius)
            Matrix.perspectiveM(proj, 0, clampedFov, aspect, zNear, 115f)
            Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
            // model is identity, so mvp == vp (avoids a full 4x4 matrix multiply every frame)
            System.arraycopy(vp, 0, mvp, 0, 16)
            outCamPos[0] = eyeX
            outCamPos[1] = eyeY
            outCamPos[2] = eyeZ
        }

        fun computeMatrices(
            cam: VulvaCamera3D,
            aspect: Float,
            model: FloatArray,
            view: FloatArray,
            proj: FloatArray,
            vp: FloatArray,
            mvp: FloatArray
        ): FloatArray {
            val out = FloatArray(3)
            computeMatricesInto(cam, aspect, model, view, proj, vp, mvp, out)
            return out
        }

        fun projectPointToNormalizedScreen(
            worldPoint: FloatArray,
            cam: VulvaCamera3D,
            aspect: Float
        ): Offset {
            val model = FloatArray(16)
            val view = FloatArray(16)
            val proj = FloatArray(16)
            val vp = FloatArray(16)
            val mvp = FloatArray(16)
            computeMatrices(cam, aspect, model, view, proj, vp, mvp)

            val input = floatArrayOf(worldPoint[0], worldPoint[1], worldPoint[2], 1f)
            val clip = FloatArray(4)
            Matrix.multiplyMV(clip, 0, mvp, 0, input, 0)
            val w = clip[3].coerceAtLeast(0.0001f)
            val ndcX = clip[0] / w
            val ndcY = clip[1] / w
            return Offset(
                x = ((ndcX + 1f) * 0.5f).coerceIn(0.05f, 0.95f),
                y = ((1f - ndcY) * 0.5f).coerceIn(0.05f, 0.95f)
            )
        }

        /**
         * Natural respiratory frequency: calm ~14.1 breaths/min at rest (0.235 Hz),
         * gently quickening up to ~20.7 breaths/min (0.345 Hz) during tactile engagement.
         */
        internal fun breathFrequencyHz(stimulus: Float): Float {
            val s = stimulus.coerceIn(0f, 1f)
            return 0.235f + 0.110f * s
        }

        /**
         * Asymmetric physiological respiratory waveform in [0..1]:
         * smooth inhale (0.00..0.40), relaxed slower exhale (0.40..0.84), brief calm resting pause (0.84..1.00).
         */
        internal fun evaluateBreathWave(cycle01: Float): Float {
            val t = ((cycle01 % 1f) + 1f) % 1f
            return when {
                t < 0.40f -> {
                    val u = t / 0.40f
                    (0.5f - 0.5f * cos(u * Math.PI.toFloat())).coerceIn(0f, 1f)
                }
                t < 0.84f -> {
                    val u = (t - 0.40f) / 0.44f
                    (0.5f + 0.5f * cos(u * Math.PI.toFloat())).coerceIn(0f, 1f)
                }
                else -> 0f
            }
        }

        /**
         * Computes subtle synchronized (chestRise, abdomenRise) world-space respiratory lift.
         * Abdominal/diaphragmatic swell gently leads thoracic ribcage expansion in cohesive lockstep.
         */
        internal fun evaluateBreathingDisplacement(phaseCycles: Float, stimulus: Float): Pair<Float, Float> {
            val s = stimulus.coerceIn(0f, 1f)
            val depthScale = 1.0f + 0.24f * s
            val abdomenWave = evaluateBreathWave(phaseCycles)
            val chestWave = evaluateBreathWave(phaseCycles - 0.04f)
            // Gently noticeable calm supine ribcage & diaphragmatic expansion in lockstep
            val chestRise = chestWave * 0.072f * depthScale
            val abdomenRise = abdomenWave * 0.096f * depthScale
            return Pair(chestRise, abdomenRise)
        }

        /**
         * Lifelike Beta irregular deep-breath / sigh waveform in [0..1].
         * Normal cycles use the exact physiological curve; sigh cycles take a fuller, slightly
         * longer inhale (0.00..0.44), hold a delicate beat at the crest (0.44..0.50), and release
         * in a slow, eased exhale (0.50..0.93) before a soft resting pause.
         */
        internal fun evaluateSighBreathWave(cycle01: Float, isSighCycle: Boolean): Float {
            if (!isSighCycle) return evaluateBreathWave(cycle01)
            val t = ((cycle01 % 1f) + 1f) % 1f
            return when {
                t < 0.44f -> {
                    val u = t / 0.44f
                    (0.5f - 0.5f * cos(u * Math.PI.toFloat())).coerceIn(0f, 1f)
                }
                t < 0.50f -> {
                    val u = (t - 0.44f) / 0.06f
                    (1f - 0.035f * u * u).coerceIn(0f, 1f)
                }
                t < 0.93f -> {
                    val u = (t - 0.50f) / 0.43f
                    val ease = (0.5f + 0.5f * cos(u * Math.PI.toFloat())).coerceIn(0f, 1f)
                    (0.965f * ease * (0.76f + 0.24f * ease)).coerceIn(0f, 1f)
                }
                else -> 0f
            }
        }

        internal fun evaluateBreathingDisplacementWithSigh(
            phaseCycles: Float,
            stimulus: Float,
            isSighCycle: Boolean,
            depthMultiplier: Float
        ): Pair<Float, Float> {
            val s = stimulus.coerceIn(0f, 1f)
            val depthScale = (1.0f + 0.24f * s) * depthMultiplier.coerceIn(0.75f, 2.45f)
            val abdomenWave = evaluateSighBreathWave(phaseCycles, isSighCycle)
            val chestLag = if (isSighCycle) 0.028f else 0.04f
            val chestWave = evaluateSighBreathWave(phaseCycles - chestLag, isSighCycle)
            // During a deep sigh, the upper ribcage participates a touch more visibly relative to calm rest
            val chestBoost = if (isSighCycle) 1.12f else 1.0f
            val chestRise = chestWave * 0.072f * depthScale * chestBoost
            val abdomenRise = abdomenWave * 0.096f * depthScale
            return Pair(chestRise, abdomenRise)
        }

        const val RESTING_HEART_RATE_BPM = 66f
        const val MAX_HEART_RATE_BPM = 142f
        const val PEAK_MAX_HEART_RATE_BPM = 152f

        /**
         * Version 19.0 sympathetic cardiac ramp divisor: slows Blossom's heart-rate rise by 3×
         * so arousal/cardiac elevation builds gradually and organically over sustained contact.
         */
        internal const val HEART_RATE_RISE_RATE_DIVISOR = 3.0f

        internal fun heartRateExertionNorm(bpm: Float): Float =
            ((bpm - RESTING_HEART_RATE_BPM) / (MAX_HEART_RATE_BPM - RESTING_HEART_RATE_BPM)).coerceIn(0f, 1f)

        /**
         * Physiological heart-rate dynamics: rises smoothly (at the v19.0 3× slower build rate)
         * toward a sensitivity-weighted ceiling during active touch/manipulation (highest for
         * clitoral glans/hood, moderate for inner labia and breasts, gentle for outer regions)
         * and recovers exponentially back to `recoveryFloorBpm` (resting 66 BPM by default, or
         * 125 BPM during post-peak cooldown) after a brief sympathetic inertia beat once stimulation stops.
         */
        internal fun stepHeartRateBpm(
            currentBpm: Float,
            dtSec: Float,
            targetSensitivityGain: Float,
            activeDrive: Float,
            secondsSinceLastStim: Float,
            recoveryRateMultiplier: Float = 1f,
            forceRecovery: Boolean = false,
            recoveryFloorBpm: Float = RESTING_HEART_RATE_BPM,
            maxBpm: Float = MAX_HEART_RATE_BPM
        ): Float {
            val safeMax = kotlin.math.max(maxBpm, MAX_HEART_RATE_BPM)
            val dt = dtSec.coerceIn(0f, 0.25f)
            if (dt <= 0f) return currentBpm.coerceIn(RESTING_HEART_RATE_BPM, safeMax)
            val sens = targetSensitivityGain.coerceIn(0f, 1f)
            val drive = activeDrive.coerceIn(0f, 1f)
            if (!forceRecovery && drive > 0.01f && sens > 0.01f) {
                val ceilingBpm = RESTING_HEART_RATE_BPM +
                    (MAX_HEART_RATE_BPM - RESTING_HEART_RATE_BPM) * (0.18f + 0.82f * sens)
                if (currentBpm < ceilingBpm) {
                    val riseRate = ((0.055f + 0.215f * sens) * (0.35f + 0.65f * drive)) / HEART_RATE_RISE_RATE_DIVISOR
                    val next = currentBpm + (ceilingBpm - currentBpm) * (1f - kotlin.math.exp(-dt * riseRate))
                    return next.coerceIn(RESTING_HEART_RATE_BPM, safeMax)
                }
                // Gentle settle if currently above this lower-sensitivity zone's ceiling
                val driftRate = 0.025f
                return (currentBpm + (ceilingBpm - currentBpm) * (1f - kotlin.math.exp(-dt * driftRate)))
                    .coerceIn(RESTING_HEART_RATE_BPM, safeMax)
            }
            // Brief ~1.2s sympathetic inertia after touch stops, then smooth parasympathetic recovery
            // (post-peak cooldown passes recoveryRateMultiplier = 2.0f, forceRecovery = true, recoveryFloorBpm = 125f)
            val floorBpm = recoveryFloorBpm.coerceIn(RESTING_HEART_RATE_BPM, safeMax)
            if (currentBpm <= floorBpm) return currentBpm.coerceIn(RESTING_HEART_RATE_BPM, safeMax)
            val recoveryRamp = if (forceRecovery) 1f else ((secondsSinceLastStim - 1.1f) / 1.4f).coerceIn(0.10f, 1f)
            val tauSec = 17.0f / recoveryRateMultiplier.coerceAtLeast(0.1f)
            val decayAlpha = 1f - kotlin.math.exp(-dt * recoveryRamp / tauSec)
            val next = currentBpm + (RESTING_HEART_RATE_BPM - currentBpm) * decayAlpha
            return if (next - floorBpm < 0.05f) floorBpm else next
        }

        /**
         * Cardio-respiratory frequency coupling:
         *  - Calm rest (66 BPM): 0.235 Hz (~14.1 breaths/min, matches rest baseline)
         *  - Moderate exertion (~104 BPM): ~0.358 Hz (~21.5 breaths/min)
         *  - Peak exertion (142 BPM): ~0.520 Hz (~31.2 breaths/min, unmistakably rapid breathing)
         */
        internal fun breathFrequencyHzForHeartRate(bpm: Float, stimulus: Float = 0f): Float {
            val hrNorm = heartRateExertionNorm(bpm)
            val s = stimulus.coerceIn(0f, 1f)
            val restFreq = breathFrequencyHz(s)
            val hrFreq = 0.235f + 0.285f * hrNorm * (0.72f + 0.28f * hrNorm)
            return kotlin.math.max(restFreq, hrFreq)
        }

        /**
         * Exertion-modulated respiratory waveform: at calm rest (hrNorm == 0) reproduces
         * evaluateBreathWave bit-identically; as heart rate climbs, the resting pause shortens
         * smoothly and inhale/exhale deepen into continuous heavy breathing.
         */
        internal fun evaluateExertionBreathWave(cycle01: Float, hrNorm: Float): Float {
            val h = hrNorm.coerceIn(0f, 1f)
            if (h <= 1e-4f) return evaluateBreathWave(cycle01)
            val t = ((cycle01 % 1f) + 1f) % 1f
            val inhaleEnd = 0.40f + 0.05f * h
            val exhaleEnd = 0.84f + 0.11f * h
            return when {
                t < inhaleEnd -> {
                    val u = t / inhaleEnd
                    (0.5f - 0.5f * cos(u * Math.PI.toFloat())).coerceIn(0f, 1f)
                }
                t < exhaleEnd -> {
                    val u = (t - inhaleEnd) / (exhaleEnd - inhaleEnd)
                    (0.5f + 0.5f * cos(u * Math.PI.toFloat())).coerceIn(0f, 1f)
                }
                else -> 0f
            }
        }

        /**
         * Zero-allocation variant of [evaluateHeartRateBreathingDisplacement] writing
         * `[chestRise, abdomenRise]` into [outDisp] for the 60 FPS GL render loop.
         */
        internal fun evaluateHeartRateBreathingDisplacementInto(
            phaseCycles: Float,
            bpm: Float,
            stimulus: Float = 0f,
            isSighCycle: Boolean = false,
            depthMultiplier: Float = 1f,
            peakMode: Boolean = false,
            forcePowerfulSigh: Boolean = false,
            outDisp: FloatArray
        ) {
            val hrNorm = heartRateExertionNorm(bpm)
            if (hrNorm <= 1e-4f && !peakMode && !forcePowerfulSigh) {
                val s = stimulus.coerceIn(0f, 1f)
                if (!isSighCycle && kotlin.math.abs(depthMultiplier - 1f) <= 1e-4f) {
                    val depthScale = 1.0f + 0.24f * s
                    val abdomenWave = evaluateBreathWave(phaseCycles)
                    val chestWave = evaluateBreathWave(phaseCycles - 0.04f)
                    outDisp[0] = chestWave * 0.072f * depthScale
                    outDisp[1] = abdomenWave * 0.096f * depthScale
                } else {
                    val depthScale = (1.0f + 0.24f * s) * depthMultiplier.coerceIn(0.75f, 2.45f)
                    val abdomenWave = evaluateSighBreathWave(phaseCycles, isSighCycle)
                    val chestLag = if (isSighCycle) 0.028f else 0.04f
                    val chestWave = evaluateSighBreathWave(phaseCycles - chestLag, isSighCycle)
                    val chestBoost = if (isSighCycle) 1.12f else 1.0f
                    outDisp[0] = chestWave * 0.072f * depthScale * chestBoost
                    outDisp[1] = abdomenWave * 0.096f * depthScale
                }
                return
            }
            val s = stimulus.coerceIn(0f, 1f)
            val baseMul = depthMultiplier.coerceIn(0.75f, 2.45f)
            val effCycleMul = if (peakMode || forcePowerfulSigh) {
                baseMul
            } else {
                1f + (baseMul - 1f) * (1f - 0.65f * hrNorm)
            }
            val exertionDepth = when {
                forcePowerfulSigh -> (1.0f + 0.18f * hrNorm) * effCycleMul
                peakMode -> (1.0f + 0.72f * kotlin.math.max(hrNorm, 0.90f)) * effCycleMul
                else -> kotlin.math.max(1.0f + 0.24f * s, 1.0f + 0.78f * hrNorm) * effCycleMul
            }
            val useSighWave = isSighCycle || forcePowerfulSigh
            val abdomenWave = if (useSighWave) {
                evaluateSighBreathWave(phaseCycles, true)
            } else {
                evaluateExertionBreathWave(phaseCycles, if (peakMode) 1f else hrNorm)
            }
            val chestLag = (if (useSighWave) 0.028f else 0.04f) * (1f - 0.55f * (if (peakMode) 1f else hrNorm))
            val chestWave = if (useSighWave) {
                evaluateSighBreathWave(phaseCycles - chestLag, true)
            } else {
                evaluateExertionBreathWave(phaseCycles - chestLag, if (peakMode) 1f else hrNorm)
            }
            // High heart rate recruits stronger upper-thoracic (chest) breathing effort
            val chestBoost = when {
                forcePowerfulSigh -> 1.28f
                peakMode -> 1.32f
                else -> (if (isSighCycle) 1.12f else 1.0f) * (1.0f + 0.28f * hrNorm)
            }
            val maxChest = when {
                peakMode -> 0.242f
                forcePowerfulSigh -> 0.220f
                else -> 0.195f
            }
            val maxAbdomen = when {
                peakMode -> 0.262f
                forcePowerfulSigh -> 0.240f
                else -> 0.215f
            }
            outDisp[0] = (chestWave * 0.072f * exertionDepth * chestBoost).coerceAtMost(maxChest)
            outDisp[1] = (abdomenWave * 0.096f * exertionDepth).coerceAtMost(maxAbdomen)
        }

        /**
         * Heart-rate-coupled chest & abdominal respiratory displacement:
         * scales tidal depth and thoracic accessory effort smoothly with heart rate while keeping
         * peak ribcage lift anatomically bounded.
         */
        internal fun evaluateHeartRateBreathingDisplacement(
            phaseCycles: Float,
            bpm: Float,
            stimulus: Float = 0f,
            isSighCycle: Boolean = false,
            depthMultiplier: Float = 1f,
            peakMode: Boolean = false,
            forcePowerfulSigh: Boolean = false
        ): Pair<Float, Float> {
            val out = FloatArray(2)
            evaluateHeartRateBreathingDisplacementInto(
                phaseCycles, bpm, stimulus, isSighCycle, depthMultiplier, peakMode, forcePowerfulSigh, out
            )
            return Pair(out[0], out[1])
        }

        /**
         * Exact CPU mirror of the VERTEX_SHADER respiratory displacement used by unit tests
         * to verify thoracic ribcage expansion and zero differential breast Z-stretching.
         */
        internal fun evaluateVertexBreathingOffset(
            x: Float,
            y: Float,
            z: Float,
            nx: Float,
            ny: Float,
            nz: Float,
            breathChest: Float,
            breathAbdomen: Float
        ): FloatArray {
            fun glSmoothStep(e0: Float, e1: Float, v: Float): Float {
                val t = ((v - e0) / (e1 - e0)).coerceIn(0f, 1f)
                return t * t * (3f - 2f * t)
            }
            val nLen = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            val nrmZ = nz / nLen
            val ax = kotlin.math.abs(x)
            val sgnX = when {
                x > 0f -> 1f
                x < 0f -> -1f
                else -> 0f
            }
            val zAboveMat = z - BlossomBodyBuilder.mattressSurfaceZ(y)

            val abdLatMask = 1f - glSmoothStep(0.96f, 1.48f, ax)
            val abdFrontMask = glSmoothStep(-0.10f, 0.34f, nrmZ) * glSmoothStep(0.68f, 1.18f, zAboveMat)
            val abdMask = abdLatMask * abdFrontMask
            val abdEnv = glSmoothStep(0.86f, 1.58f, y) * (1f - glSmoothStep(2.42f, 3.02f, y))

            val chestLatMask = 1f - glSmoothStep(1.26f, 1.52f, ax)
            val chestDepthMask = glSmoothStep(0.18f, 0.96f, zAboveMat)
            val chestMask = chestLatMask * chestDepthMask
            val chestEnv = glSmoothStep(2.15f, 3.05f, y) * (1f - glSmoothStep(4.32f, 4.92f, y))
            val ribLatMask = glSmoothStep(0.22f, 0.98f, ax) * (1f - glSmoothStep(1.30f, 1.52f, ax)) *
                glSmoothStep(0.20f, 0.72f, zAboveMat)

            val liftZ = breathAbdomen * abdEnv * abdMask + breathChest * chestEnv * chestMask
            val liftY = breathChest * chestEnv * chestMask * 0.24f - breathAbdomen * abdEnv * abdMask * 0.08f
            val latRib = (breathChest * chestEnv * ribLatMask * 0.36f +
                breathAbdomen * abdEnv * abdMask * glSmoothStep(0.14f, 0.78f, ax) * 0.18f) * sgnX
            return floatArrayOf(latRib, liftY, liftZ)
        }

        /**
         * Per-side hand breathing coupling weight (0..1) so palms, fingers, and nails ride in 1:1
         * lockstep with the ribcage, breasts, and wrist/palm core in `blossomBodyMesh` whenever
         * Blossom's hands rest on her breasts (`GRAB_BREAST`) or transit across her chest
         * (`HAND_OVER_MOUTH`, where `chestEnv` naturally drops to 0 once at the mouth).
         */
        internal fun evaluateHandBreathWeight(
            legsMode: Boolean,
            pose: BlossomArmPose,
            progress: Float,
            fromPose: BlossomArmPose = BlossomArmPose.REST,
            transition: Float = 1f,
            /** How much of the arm is posed by dragging ([BackArm]): that arm breathes wherever it lies on her. */
            dragged: Float = 0f
        ): Float {
            if (!legsMode) return 0f
            val named = namedHandBreathWeight(pose, progress, fromPose, transition)
            return named + (1f - named) * dragged.coerceIn(0f, 1f)
        }

        private fun namedHandBreathWeight(pose: BlossomArmPose, progress: Float, fromPose: BlossomArmPose, transition: Float): Float {
            fun isUpperBodyPose(p: BlossomArmPose): Boolean =
                p == BlossomArmPose.GRAB_BREAST ||
                    p == BlossomArmPose.HAND_OVER_MOUTH ||
                    p == BlossomArmPose.UPPER_CHEST_REST
            if (fromPose != BlossomArmPose.REST && fromPose != pose && transition < 0.999f) {
                val wA = if (isUpperBodyPose(fromPose)) 1f else 0f
                val wB = if (isUpperBodyPose(pose)) 1f else 0f
                val u = transition.coerceIn(0f, 1f)
                val su = u * u * (3f - 2f * u)
                return wA + (wB - wA) * su
            }
            if (!isUpperBodyPose(pose)) return 0f
            val t = ((progress - 0.05f) / 0.20f).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }

        /**
         * Exact CPU mirror of the VERTEX_SHADER `uAllowBreathing == 2.0` hand/palm/nail breathing
         * displacement (matches `blossomBodyMesh` / `blossomBreastsMesh` with `abdNrmMask = 1.0`
         * so palmar and dorsal vertices move rigidly together without flattening the palm).
         */
        internal fun evaluateHandVertexBreathingOffset(
            x: Float,
            y: Float,
            z: Float,
            breathChest: Float,
            breathAbdomen: Float,
            handBreathL: Float,
            handBreathR: Float
        ): FloatArray {
            if (handBreathL <= 1e-4f && handBreathR <= 1e-4f) return floatArrayOf(0f, 0f, 0f)
            fun glSmoothStep(e0: Float, e1: Float, v: Float): Float {
                val t = ((v - e0) / (e1 - e0)).coerceIn(0f, 1f)
                return t * t * (3f - 2f * t)
            }
            val sideMix = glSmoothStep(-0.08f, 0.08f, x)
            val breathScale = handBreathL + (handBreathR - handBreathL) * sideMix
            if (breathScale <= 1e-4f) return floatArrayOf(0f, 0f, 0f)

            val ax = kotlin.math.abs(x)
            val sgnX = when {
                x > 0f -> 1f
                x < 0f -> -1f
                else -> 0f
            }
            val zAboveMat = z - BlossomBodyBuilder.mattressSurfaceZ(y)

            val abdLatMask = 1f - glSmoothStep(0.96f, 1.48f, ax)
            val abdFrontMask = glSmoothStep(0.68f, 1.18f, zAboveMat)
            val abdMask = abdLatMask * abdFrontMask
            val abdEnv = glSmoothStep(0.86f, 1.58f, y) * (1f - glSmoothStep(2.42f, 3.02f, y))

            val chestLatMask = 1f - glSmoothStep(1.26f, 1.52f, ax)
            val chestDepthMask = glSmoothStep(0.18f, 0.96f, zAboveMat)
            val chestMask = chestLatMask * chestDepthMask
            val chestEnv = glSmoothStep(2.15f, 3.05f, y) * (1f - glSmoothStep(4.32f, 4.92f, y))
            val ribLatMask = glSmoothStep(0.22f, 0.98f, ax) * (1f - glSmoothStep(1.30f, 1.52f, ax)) *
                glSmoothStep(0.20f, 0.72f, zAboveMat)

            val liftZ = (breathAbdomen * abdEnv * abdMask + breathChest * chestEnv * chestMask) * breathScale
            val liftY = (breathChest * chestEnv * chestMask * 0.24f - breathAbdomen * abdEnv * abdMask * 0.08f) * breathScale
            val latRib = (breathChest * chestEnv * ribLatMask * 0.36f +
                breathAbdomen * abdEnv * abdMask * glSmoothStep(0.14f, 0.78f, ax) * 0.18f) * sgnX * breathScale
            return floatArrayOf(latRib, liftY, liftZ)
        }

        /**
         * v64.0 Rigid per-hand breathing translation evaluated once at the live solved palm center
         * (`leftSol.poseHand` / `rightSol.poseHand`). Eliminates `x = 0` sign flips, palm flattening,
         * and `chestLatMask` stepping when hands/arms cross the chest or neck during deep breathing.
         */
        internal fun evaluateRigidHandBreathingOffsetInto(
            palmX: Float,
            palmY: Float,
            palmZ: Float,
            breathChest: Float,
            breathAbdomen: Float,
            handBreathWeight: Float,
            out: FloatArray
        ) {
            if (handBreathWeight <= 1e-4f ||
                (kotlin.math.abs(breathChest) <= 1e-5f && kotlin.math.abs(breathAbdomen) <= 1e-5f)
            ) {
                out[0] = 0f; out[1] = 0f; out[2] = 0f
                return
            }
            fun glSmoothStep(e0: Float, e1: Float, v: Float): Float {
                val t = ((v - e0) / (e1 - e0)).coerceIn(0f, 1f)
                return t * t * (3f - 2f * t)
            }
            val ax = kotlin.math.abs(palmX)
            val sgnX = when {
                palmX > 0f -> 1f
                palmX < 0f -> -1f
                else -> 0f
            }
            val zAboveMat = palmZ - BlossomBodyBuilder.mattressSurfaceZ(palmY)

            val abdLatMask = 1f - glSmoothStep(0.96f, 1.48f, ax)
            val abdFrontMask = glSmoothStep(0.68f, 1.18f, zAboveMat)
            val abdMask = abdLatMask * abdFrontMask
            val abdEnv = glSmoothStep(0.86f, 1.58f, palmY) * (1f - glSmoothStep(2.42f, 3.02f, palmY))

            val chestLatMask = 1f - glSmoothStep(1.26f, 1.52f, ax)
            val chestDepthMask = glSmoothStep(0.18f, 0.96f, zAboveMat)
            val chestMask = chestLatMask * chestDepthMask
            val chestEnv = glSmoothStep(2.15f, 3.05f, palmY) * (1f - glSmoothStep(4.32f, 4.92f, palmY))
            val ribLatMask = glSmoothStep(0.22f, 0.98f, ax) * (1f - glSmoothStep(1.30f, 1.52f, ax)) *
                glSmoothStep(0.20f, 0.72f, zAboveMat)

            val liftZ = (breathAbdomen * abdEnv * abdMask + breathChest * chestEnv * chestMask) * handBreathWeight
            val liftY = (breathChest * chestEnv * chestMask * 0.24f - breathAbdomen * abdEnv * abdMask * 0.08f) * handBreathWeight
            val latRib = (breathChest * chestEnv * ribLatMask * 0.36f +
                breathAbdomen * abdEnv * abdMask * glSmoothStep(0.14f, 0.78f, ax) * 0.18f) * sgnX * handBreathWeight
            out[0] = latRib
            out[1] = liftY
            out[2] = liftZ
        }

        internal fun evaluateRigidHandBreathingOffset(
            palmX: Float,
            palmY: Float,
            palmZ: Float,
            breathChest: Float,
            breathAbdomen: Float,
            handBreathWeight: Float
        ): FloatArray {
            val out = FloatArray(3)
            evaluateRigidHandBreathingOffsetInto(
                palmX, palmY, palmZ, breathChest, breathAbdomen, handBreathWeight, out
            )
            return out
        }

        /**
         * v64.0 Exact CPU mirror of VERTEX_SHADER `uAllowBreathing == 1.25` (`blossomBodyMesh`):
         * evaluates thoracic/abdominal breathing & shoulder relaxation strictly in unposed bind-pose
         * coordinates (`bindX, bindY, bindZ, bindNz`) so raised arms NEVER get sliced by the chest wall
         * mask, and smoothly distributes `handOffL`/`handOffR` from elbow (`bindY = 2.28`) to wrist (`bindY = 0.42`).
         */
        internal fun evaluateBodyVertexBreathingOffset(
            bindX: Float,
            bindY: Float,
            bindZ: Float,
            bindNz: Float,
            breathChest: Float,
            breathAbdomen: Float,
            handOffL: FloatArray,
            handOffR: FloatArray,
            shoulderRelaxL: Float = 0f,
            shoulderRelaxR: Float = 0f
        ): FloatArray {
            fun glSmoothStep(e0: Float, e1: Float, v: Float): Float {
                val t = ((v - e0) / (e1 - e0)).coerceIn(0f, 1f)
                return t * t * (3f - 2f * t)
            }
            val ax = kotlin.math.abs(bindX)
            val sgnX = when {
                bindX > 0f -> 1f
                bindX < 0f -> -1f
                else -> 0f
            }
            val zAboveMat = bindZ - BlossomBodyBuilder.mattressSurfaceZ(bindY)

            val abdLatMask = 1f - glSmoothStep(0.96f, 1.48f, ax)
            val abdFrontMask = glSmoothStep(-0.10f, 0.34f, bindNz) * glSmoothStep(0.68f, 1.18f, zAboveMat)
            val abdMask = abdLatMask * abdFrontMask
            val abdEnv = glSmoothStep(0.86f, 1.58f, bindY) * (1f - glSmoothStep(2.42f, 3.02f, bindY))

            val chestLatMask = 1f - glSmoothStep(1.26f, 1.52f, ax)
            val chestDepthMask = glSmoothStep(0.18f, 0.96f, zAboveMat)
            val chestMask = chestLatMask * chestDepthMask
            val chestEnv = glSmoothStep(2.15f, 3.05f, bindY) * (1f - glSmoothStep(4.32f, 4.92f, bindY))
            val ribLatMask = glSmoothStep(0.22f, 0.98f, ax) * (1f - glSmoothStep(1.30f, 1.52f, ax)) *
                glSmoothStep(0.20f, 0.72f, zAboveMat)

            // v67.0 Smooth upper-chest -> clavicle & anterior-shoulder thoracic breathing propagation
            val clavBreathEnv = glSmoothStep(4.06f, 4.66f, bindY) * (1f - glSmoothStep(4.92f, 5.26f, bindY)) *
                glSmoothStep(0.18f, 0.88f, zAboveMat) * (1f - glSmoothStep(1.36f, 1.88f, ax))

            var dx = (breathChest * chestEnv * ribLatMask * 0.36f +
                breathChest * clavBreathEnv * 0.08f * glSmoothStep(0.24f, 1.10f, ax) +
                breathAbdomen * abdEnv * abdMask * glSmoothStep(0.14f, 0.78f, ax) * 0.18f) * sgnX
            var dy = breathChest * (chestEnv * chestMask * 0.24f + clavBreathEnv * 0.14f) -
                breathAbdomen * abdEnv * abdMask * 0.08f
            var dz = breathAbdomen * abdEnv * abdMask + breathChest * (chestEnv * chestMask + clavBreathEnv * 0.36f)

            // v67.0 Coherent full-arm breathing follow strictly confined to the resting arm corridor
            // (exact 0.0 on all leg/foot vertices; exact 1.0 at resting wrist; smoothly flows through
            // elbow ~0.52 and upper arm to 0.0 at posterior shoulder so raised chest-resting arms
            // breathe as one connected shoulder-upperarm-elbow-forearm-hand unit!)
            val forearmYMask = glSmoothStep(-0.56f, -0.34f, bindY) * (1f - glSmoothStep(4.56f, 5.04f, bindY))
            val forearmLatT = glSmoothStep(0.42f, 1.45f, bindY)
            val forearmLatThresh = 1.90f + (1.46f - 1.90f) * forearmLatT
            val forearmLatMask = glSmoothStep(forearmLatThresh, forearmLatThresh + 0.14f, ax)
            val forearmZLow = 1f - glSmoothStep(-0.74f, -0.58f, bindZ)
            val forearmZT = glSmoothStep(0.38f, 0.92f, bindY)
            val forearmZMask = forearmZLow + (1f - forearmZLow) * forearmZT
            val wristToElbow = 1f - glSmoothStep(0.42f, 2.28f, bindY)
            val shGroundMix = glSmoothStep(2.85f, 4.10f, bindY)
            val shGroundZ = 1f + (glSmoothStep(0.04f, 0.46f, zAboveMat) - 1f) * shGroundMix
            val elbowToShoulder = (1f - glSmoothStep(2.28f, 4.48f, bindY)) * shGroundZ
            val forearmFollow = forearmYMask * forearmLatMask * forearmZMask * (0.48f * wristToElbow + 0.52f * elbowToShoulder)
            if (forearmFollow > 1e-5f) {
                val hOff = if (bindX < 0f) handOffL else handOffR
                dx += hOff[0] * forearmFollow
                dy += hOff[1] * forearmFollow
                dz += hOff[2] * forearmFollow
            }

            if (kotlin.math.abs(shoulderRelaxL) > 1e-4f || kotlin.math.abs(shoulderRelaxR) > 1e-4f) {
                val shOff = evaluateVertexShoulderRelaxOffset(bindX, bindY, bindZ, shoulderRelaxL, shoulderRelaxR)
                dx += shOff[0]; dy += shOff[1]; dz += shOff[2]
            }
            return floatArrayOf(dx, dy, dz)
        }

        /**
         * Exact CPU mirror of the VERTEX_SHADER Lifelike Beta subtle shoulder relaxation offset.
         * Strictly localized to the trapezius ridge (y > 4.56, ax > 0.62) and deltoid/upper-arm
         * shoulder cap (ax > 1.40, y in 3.45..5.18) so breasts, neck, head, forearms & vulva are
         * 100% untouched (0.0f displacement).
         */
        internal fun evaluateVertexShoulderRelaxOffset(
            x: Float,
            y: Float,
            z: Float,
            shoulderRelaxL: Float,
            shoulderRelaxR: Float
        ): FloatArray {
            if (kotlin.math.abs(shoulderRelaxL) <= 1e-4f && kotlin.math.abs(shoulderRelaxR) <= 1e-4f) {
                return floatArrayOf(0f, 0f, 0f)
            }
            fun glSmoothStep(e0: Float, e1: Float, v: Float): Float {
                val t = ((v - e0) / (e1 - e0)).coerceIn(0f, 1f)
                return t * t * (3f - 2f * t)
            }
            val ax = kotlin.math.abs(x)
            val sgnX = when {
                x > 0f -> 1f
                x < 0f -> -1f
                else -> 0f
            }
            val zAboveMat = z - BlossomBodyBuilder.mattressSurfaceZ(y)
            val trapMask = glSmoothStep(0.62f, 1.08f, ax) * (1f - glSmoothStep(1.86f, 2.30f, ax)) *
                glSmoothStep(4.56f, 4.82f, y) * (1f - glSmoothStep(4.98f, 5.22f, y))
            val deltoidMask = glSmoothStep(1.40f, 1.66f, ax) * (1f - glSmoothStep(2.16f, 2.52f, ax)) *
                glSmoothStep(3.45f, 4.08f, y) * (1f - glSmoothStep(4.86f, 5.18f, y))
            val zMask = glSmoothStep(0.14f, 0.56f, zAboveMat)
            val shMask = (trapMask * 0.76f + deltoidMask).coerceIn(0f, 1f) * zMask
            val sideRelax = if (x < 0f) shoulderRelaxL else shoulderRelaxR
            val dx = sideRelax * 0.014f * shMask * sgnX
            val dy = -sideRelax * 0.068f * shMask
            val dz = -sideRelax * 0.036f * shMask
            return floatArrayOf(dx, dy, dz)
        }

        /**
         * Exact CPU mirror of the FRAGMENT_SHADER Tab 3 Lifelike+ subtle capillary warmth mask
         * (localized strictly to cheek apples, ears/temples, and upper chest/décolletage — 0.0 on
         * legs, forearms, abdomen, and pelvic/vulvar tissue).
         */
        internal fun evaluateLivingWarmthMask(
            x: Float,
            y: Float,
            nz: Float,
            mucosa: Float = 0f,
            dryPigmentMask: Float = 0f
        ): Float {
            fun glSmoothStep(e0: Float, e1: Float, v: Float): Float {
                val t = ((v - e0) / (e1 - e0)).coerceIn(0f, 1f)
                return t * t * (3f - 2f * t)
            }
            val ax = kotlin.math.abs(x)
            val isHead = glSmoothStep(5.40f, 5.62f, y)
            val cheekDx = (ax - 0.30f) / 0.16f
            val cheekDy = (y - 6.32f) / 0.17f
            val cheekFlush = isHead * kotlin.math.exp(-(cheekDx * cheekDx + cheekDy * cheekDy)) *
                glSmoothStep(0.10f, 0.55f, nz)
            val earDy = (y - 6.34f) / 0.22f
            val earFlush = isHead * glSmoothStep(0.44f, 0.62f, ax) * kotlin.math.exp(-(earDy * earDy)) * 0.45f
            val chestFlush = glSmoothStep(3.45f, 4.15f, y) * (1f - glSmoothStep(4.78f, 5.25f, y)) *
                (1f - glSmoothStep(0.75f, 1.38f, ax)) * glSmoothStep(0.15f, 0.65f, nz) *
                (1f - dryPigmentMask * 0.75f) * 0.62f
            return ((cheekFlush + earFlush + chestFlush) * (1f - mucosa.coerceIn(0f, 1f))).coerceIn(0f, 1f)
        }

        internal const val VERTEX_SHADER = """
            attribute vec3 aPos;
            attribute vec3 aNormal;
            attribute vec4 aMat;
            attribute float aArchAlpha;
            attribute vec4 aBodyBindHole;
            attribute vec2 aUv;

            uniform mat4 uMvp;
            uniform float uMaterialType;
            uniform float uHeadrestCompression;
            uniform mat4 uModel;
            uniform mat4 uInvHeadMatrix;
            uniform vec2 uNoseLift;          // lift, head centre z
            uniform float uBreathChest;
            uniform float uBreathAbdomen;
            uniform float uAllowBreathing;
            uniform vec2 uHandBreathWeight;
            uniform vec3 uHandBreathOffsetL;
            uniform vec3 uHandBreathOffsetR;
            uniform vec3 uLeftWristPos;
            uniform vec3 uRightWristPos;
            uniform float uShoulderRelaxL;
            uniform vec4 uAfWarp;
            // On-back exam angle (OnBackTilt): angle, hinge y, hinge z, mode (1 skin, 2 rigid canal);
            // x full/none, r full/none; front full/none, z none/full.
            uniform vec4 uOnBackTilt;
            uniform vec4 uOnBackTiltA;
            uniform vec4 uOnBackTiltB;
            uniform vec4 uSupport; // spine, neck, tuck lift, head-anchored mesh
            uniform vec2 uAfLegs; // left (x < 0) and right leg spread
            // 1 on her back with the all-fours placement (OnBackTilt.allFoursPlacement): the lights turn with the
            // pelvis warp (vTiltA), so the turned vulva keeps the light it was shaded for.
            uniform float uAfTurnLight;
            // On her back with the all-fours placement: x the arch taken out (rad), yz the hip pivot it turns about.
            uniform vec4 uAfBack;
            // Beta Lab pelvis joint on her back (PelvisJoint): angle, pivot y, pivot z, mode (1 skin, 2 rigid canal).
            uniform vec4 uJoint;
            // Beta Lab pelvis joint on all fours: 1 blends her trunk toward her spine bent along its length.
            uniform float uAfTrunk;
            uniform float uFreePose;
            uniform vec4 uBackAxis;
            uniform vec4 uBackTip;
            // Beta Lab free pose neck (FreeNeck): the bend's axis (x, z) and angle, mode (1 her body, 2 her head).
            uniform vec4 uNeck;
            // Sitting partly up on her back (SitUpBend): angle, start of the bend (y), its length, its neutral line (z).
            uniform vec4 uSitUp;
            uniform float uShoulderRelaxR;

            varying vec3 vWorldPos;
            varying vec3 vRestPos;
            varying vec3 vNormal;
            varying vec4 vMat;
            varying float vArchAlpha;
            varying vec4 vBodyBindHole;
            varying vec2 vUv;
            // The normal before the all-fours warp, in the frame of vRestPos.
            varying vec3 vRestNormal;
            // The angle the on-back exam turn, or the all-fours placement on her back, gave this vertex (0 where neither acts).
            varying float vTiltA;

            // Sitting partly up (SitUpBend.bend): above uSitUp.y her body bends up along an arc of length uSitUp.z
            // about a line at height uSitUp.w, by uSitUp.x in all; past the arc it turns as one piece. Only where she
            // is drawn bends: she is shaded in her unbent frame.
            vec3 sitUpBend(vec3 p) {
                float s = p.y - uSitUp.y;
                if (uSitUp.x <= 0.0 || s <= 0.0) return p;
                float sa = min(s, uSitUp.z);
                float phi = uSitUp.x * sa / uSitUp.z;
                float e = s - sa;
                float h = p.z - uSitUp.w;
                float c = cos(phi);
                float sn = sin(phi);
                float hf = 0.5 * phi;
                // The neutral line runs round a circle: sa sinc(phi) across, sa (1 - cos phi) / phi up.
                float sincPhi = phi > 1e-4 ? sn / phi : 1.0;
                float sincHf = hf > 1e-4 ? sin(hf) / hf : 1.0;
                return vec3(p.x, uSitUp.y + sa * sincPhi - h * sn + e * c, uSitUp.w + sa * sin(hf) * sincHf + h * c + e * sn);
            }

            float mattressZ(float y) {
                if (y <= 0.72) return -1.14;
                float yRec = y - 0.72;
                if (y <= 3.00) {
                    return -1.14 - 0.16 * yRec - 0.014 * yRec * yRec;
                }
                float dy = y - 3.00;
                return -1.577574 - 0.06 * dy - 0.390095 * (1.0 - exp(-0.42 * dy));
            }

            // Smooth window and its derivative. Both meshes evaluate it at the
            // same posed point in pelvis space, independent of bind weights.
            vec2 pelvicRamp(float x, float a, float b) {
                float t = clamp((x-a)/(b-a), 0.0, 1.0);
                return vec2(t*t*(3.0-2.0*t), 6.0*t*(1.0-t)/(b-a));
            }

            // A scalar and its XYZ gradient. Propagate each change into the
            // next contour so the normals follow both width and depth changes.
            vec4 afWindow(vec4 v, float a, float b) {
                vec2 w = pelvicRamp(v.x, a, b);
                return vec4(w.x, w.y * v.yzw);
            }
            vec4 afBell(vec4 v, float center, float radius) {
                float t = (v.x - center) / radius;
                float w = exp(-t*t);
                return vec4(w, (-2.0*t*w/radius)*v.yzw);
            }
            vec4 afProduct(vec4 a, vec4 b) {
                return vec4(a.x*b.x, a.x*b.yzw + b.x*a.yzw);
            }
            vec4 afProduct(vec4 a, vec4 b, vec4 c, vec4 d) {
                return afProduct(afProduct(a,b), afProduct(c,d));
            }

            // Smoothed positive part k²/(k+width) and its spatial gradient.
            vec4 afExcess(vec4 d, float start, float width) {
                float k = max(0.0, d.x - start);
                float j = k / (k + width);
                return vec4(k*j, j*(2.0-j)*d.yzw);
            }

            vec4 afValue(float v) {
                return vec4(v, 0.0, 0.0, 0.0);
            }
            vec4 afBand(vec4 v, float a, float b, float c, float d) {
                return afProduct(afWindow(v,a,b), afWindow(v,c,d));
            }

            // On her back, turns the vulva, perineum and canal toward her feet about the
            // hinge in front of the vulva (OnBackTilt mirrors this on the CPU). The skin
            // turns by the angle times a weight that is 1 over the vulva and the vaginal
            // opening and falls off toward the thighs, the mons, the buttocks and the table;
            // the canal turns rigidly by the whole angle.
            void tiltOnBack(inout vec3 p, inout vec3 n) {
                float th = uOnBackTilt.x;
                vec2 hinge = uOnBackTilt.yz;
                if (uOnBackTilt.w > 1.5) {
                    float c = cos(th), s = sin(th);
                    vec2 d = p.yz - hinge;
                    p.yz = hinge + vec2(c*d.x - s*d.y, s*d.x + c*d.y);
                    n.yz = vec2(c*n.y - s*n.z, s*n.y + c*n.z);
                    vTiltA = th;
                    return;
                }
                vec4 X = vec4(abs(p.x), sign(p.x), 0.0, 0.0);
                vec4 Z = vec4(p.z, 0.0, 0.0, 1.0);
                vec4 dy = vec4(p.y - hinge.x, 0.0, 1.0, 0.0);
                vec4 dz = vec4(p.z - hinge.y, 0.0, 0.0, 1.0);
                float r = max(length(vec2(dy.x, dz.x)), 1e-5);
                vec4 R = vec4(r, (dy.x*dy.yzw + dz.x*dz.yzw)/r);
                vec4 one = afValue(1.0);
                vec4 w = afProduct(one - afWindow(X, uOnBackTiltA.x, uOnBackTiltA.y),
                                   one - afWindow(dy, uOnBackTiltB.x, uOnBackTiltB.y),
                                   one - afWindow(R, uOnBackTiltA.z, uOnBackTiltA.w),
                                   afWindow(Z, uOnBackTiltB.z, uOnBackTiltB.w));
                if (w.x <= 0.0) return;
                vec4 a = th * w;
                vTiltA = a.x;
                float c = cos(a.x), s = sin(a.x);
                vec4 C = vec4(c, -s*a.yzw);
                vec4 S = vec4(s, c*a.yzw);
                vec4 py = afValue(hinge.x) + afProduct(C, dy) - afProduct(S, dz);
                vec4 pz = afValue(hinge.y) + afProduct(S, dy) + afProduct(C, dz);
                vec3 gx = vec3(1.0, py.y, pz.y);
                vec3 gy = vec3(0.0, py.z, pz.z);
                vec3 gz = vec3(0.0, py.w, pz.w);
                p = vec3(p.x, py.x, pz.x);
                n = normalize(n.x*cross(gy,gz) + n.y*cross(gz,gx) + n.z*cross(gx,gy));
            }

            // The Beta Lab pelvis joint on her back (PelvisJoint mirrors this on the CPU): her pelvis turns as one piece
            // toward her feet about the joint's pivot. Each point turns by the angle times its share, read from where
            // it lies at rest: her body's bind position, so posing her legs moves no skin into or out of her pelvis.
            // Her leg rig moves the vulva patch too (with the full-front thigh), so the patch reads its own rest
            // position the same way (w = -3 marks it), and the seam between them stays closed; the arch and glans
            // are not posed and use their own position. The share is 1 over her pelvis and
            // fades out before her hips' outer side, up her lower belly and back, down her upper thighs and onto the
            // table; the table's share is read in four steps along the arc each point travels from where it is drawn,
            // so skin turning down toward the table slows before it overtakes the skin below. Nothing ends below the
            // table top. The normal
            // takes the turn's exact Jacobian. The canal turns rigidly by the whole angle.
            // The pelvis joint's turn ([PelvisJoint.onBack]); a free pose has no mattress ([PelvisJoint.turned]).
            void turnJoint(inout vec3 p, inout vec3 n, bool mattress) {
                float th = uJoint.x;
                vec2 pivot = uJoint.yz;
                if (uJoint.w > 1.5) {
                    float c = cos(th), s = sin(th);
                    vec2 d = p.yz - pivot;
                    p.yz = pivot + vec2(c*d.x - s*d.y, s*d.x + c*d.y);
                    n.yz = vec2(c*n.y - s*n.z, s*n.y + c*n.z);
                    vTiltA = th;
                    return;
                }
                vec3 sp = p;
                if (aBodyBindHole.z > -1.85 && aBodyBindHole.w < 1.5)
                    sp = vec3(aBodyBindHole.x * 0.64, aBodyBindHole.y * 1.02 - 0.06, aBodyBindHole.z);
                vec4 X = vec4(abs(sp.x), sign(sp.x), 0.0, 0.0);
                vec4 Y = vec4(sp.y, 0.0, 1.0, 0.0);
                vec4 Z = vec4(sp.z, 0.0, 0.0, 1.0);
                vec4 one = afValue(1.0);
                // The front of her thighs stays out of the turn, handed over up the inner thigh wall.
                vec4 side = afProduct(one - afWindow(X, 0.50, 1.10),
                                      one - afProduct(afProduct(afWindow(X, 0.35, 0.65), afWindow(Z, -0.1, 0.9)),
                                                      one - afWindow(Y, 0.6, 1.6)));
                vec4 reach = afProduct(afProduct(side, one - afWindow(Y, 0.35, 1.85)), afWindow(Y, -1.9, -1.0));
                if (!mattress) {
                    // A free pose's own fade (PelvisJoint.reach, free): the inner thigh wall hands over wider and
                    // further forward, the turn reaches further down her thighs and out to her sides, and its table
                    // share is spread out across her cheeks, read in 16 steps.
                    vec4 freeSide = afProduct(one - afWindow(X, 0.50, 1.40),
                                              one - afProduct(afProduct(afWindow(X, 0.35, 0.95), afWindow(Z, 0.10, 1.20)),
                                                              one - afWindow(Y, 0.6, 1.6)));
                    reach = afProduct(afProduct(freeSide, one - afWindow(Y, 0.35, 1.85)), afWindow(Y, -2.4, -1.0));
                }
                if (reach.x <= 0.0) return;
                // The table's share is read along the arc from where the point is drawn.
                vec4 ry = vec4(p.y - pivot.x, 0.0, 1.0, 0.0);
                vec4 rz = vec4(p.z - pivot.y, 0.0, 0.0, 1.0);
                vec4 a = afValue(0.0);
                if (mattress) {
                    for (int k = 0; k < 4; k++) {
                        vec4 sa = vec4(sin(a.x), cos(a.x)*a.yzw);
                        vec4 ca = vec4(cos(a.x), -sin(a.x)*a.yzw);
                        vec4 zk = afValue(pivot.y) + afProduct(sa, ry) + afProduct(ca, rz);
                        a += (0.25*th) * afProduct(reach, afWindow(zk, -1.20, -0.70));
                    }
                } else {
                    for (int k = 0; k < 16; k++) {
                        vec4 sa = vec4(sin(a.x), cos(a.x)*a.yzw);
                        vec4 ca = vec4(cos(a.x), -sin(a.x)*a.yzw);
                        vec4 zk = afValue(pivot.y) + afProduct(sa, ry) + afProduct(ca, rz);
                        a += (0.0625*th) * afProduct(reach, afWindow(zk, -1.60, -0.40));
                    }
                }
                if (a.x <= 0.0) return;
                vTiltA = a.x;
                float floorZ = min(p.z, -1.14);
                bool onTable = p.z >= -1.14;
                float c = cos(a.x), s = sin(a.x);
                vec4 C = vec4(c, -s*a.yzw);
                vec4 S = vec4(s, c*a.yzw);
                vec4 dy = vec4(p.y - pivot.x, 0.0, 1.0, 0.0);
                vec4 dz = vec4(p.z - pivot.y, 0.0, 0.0, 1.0);
                vec4 py = afValue(pivot.x) + afProduct(C, dy) - afProduct(S, dz);
                vec4 pz = afValue(pivot.y) + afProduct(S, dy) + afProduct(C, dz);
                // Lying on the table, nothing turns down through its top.
                if (mattress && pz.x < floorZ) pz = onTable ? afValue(-1.14) : vec4(floorZ, 0.0, 0.0, 1.0);
                // A free pose's lights stay with the ground: the rig turns by the skin's own local turn (as trunkBlend's
                // tilt), the whole angle over her pelvis, so where the turn fades the lights follow the bent skin.
                if (!mattress) vTiltA = atan(pz.z - py.w, py.z + pz.w);
                vec3 gx = vec3(1.0, py.y, pz.y);
                vec3 gy = vec3(0.0, py.z, pz.z);
                vec3 gz = vec3(0.0, py.w, pz.w);
                p = vec3(p.x, py.x, pz.x);
                n = normalize(n.x*cross(gy,gz) + n.y*cross(gz,gx) + n.z*cross(gx,gy));
            }

            void turnPelvisJoint(inout vec3 p, inout vec3 n) {
                turnJoint(p, n, true);
            }

            // alignPelvis's Jacobian columns, and its normal before its shading touches, for placePelvisOnBack.
            vec3 afJx;
            vec3 afJy;
            vec3 afJz;
            vec3 afNRaw;

            void alignPelvis(inout vec3 p, inout vec3 n) {
                // Mode 2 is the rigid canal. The skin and patch share mode 1,
                // including at duplicated seam vertices with different normals.
                const float C = 0.9723873;
                const float S = 0.23337296;
                afJx = vec3(1.0, 0.0, 0.0);
                afJy = vec3(0.0, 1.0, 0.0);
                afJz = vec3(0.0, 0.0, 1.0);
                afNRaw = n;
                if (uAfWarp.w > 1.5) {
                    float c = cos(uAfWarp.x), s = sin(uAfWarp.x);
                    mat2 turn = mat2(c, s, -s, c);
                    p.yz = turn * p.yz + mat2(-C,S,-S,-C) * uAfWarp.yz;
                    n.yz = turn * n.yz;
                    if (uAfTurnLight > 0.5) vTiltA = uAfWarp.x;
                    return;
                }
                vec2 q = p.yz;
                float r = length(q);
                if (r >= 4.1 || abs(p.x) >= 2.7) return;
                vec3 restN = n;
                float restY = p.y;

                // AllFoursPelvis.surface with derivatives for the normal transform.
                vec4 X = vec4(abs(p.x), sign(p.x), 0.0, 0.0);
                vec4 depth = vec4(dot(vec2(-C,S),q), 0.0,-C,S);
                vec4 height = vec4(dot(vec2(-S,-C),q), 0.0,-S,-C);
                vec4 radius = vec4(r, 0.0, q/max(r,0.00001));
                vec4 edge = afProduct(afWindow(X,2.7,2.28), afWindow(radius,4.1,3.04));

                // Factor the central pitch into shears so the dorsal surface
                // can release the vertical component independently.
                vec4 influence = sin(uAfWarp.x)*afWindow(X,1.92,0.22);
                vec4 shear = influence/(1.0+cos(uAfWarp.x));
                vec4 ventralD = afProduct(afWindow(height,0.05,-0.38), afWindow(depth,0.10,-0.85));
                vec4 frontThighD = afProduct(afProduct(afWindow(X,0.18,0.80), afWindow(height,0.10,-0.40)), afWindow(depth,0.68,-0.25));
                vec4 releaseD = afProduct(afValue(1.0)-ventralD, afValue(1.0)-frontThighD);
                vec4 D = depth - afProduct(afProduct(shear, height, afBand(height,-1.90,-0.32,2.5,1.45),
                    afBand(depth,-2.9,-1.0,3.3,2.08)), releaseD);
                vec4 bend = afProduct(D, afBand(D,-0.45,0.04,3.1,0.36));
                vec4 spine = afProduct(afWindow(height,0.29,1.12), afWindow(D,0.70,-0.42));
                vec4 H = height + afProduct(influence, bend, afBand(height,-1.65,-0.28,2.1,0.46),
                    afValue(1.0)-spine);
                H += uAfWarp.z*afProduct(afBand(H,-1.7,-0.47,1.86,0.32),
                    afWindow(X,1.77,0.23), afWindow(D,-0.85,0.0), afWindow(D,2.0,0.5));
                vec4 ventralR = afProduct(afWindow(H,0.15,-0.32), afWindow(D,0.05,-0.85));
                vec4 frontThighR = afProduct(afProduct(afWindow(X,0.18,0.80), afWindow(H,0.10,-0.40)), afWindow(D,0.68,-0.25));
                vec4 releaseR = afProduct(afValue(1.0)-ventralR, afValue(1.0)-frontThighR);
                D -= afProduct(afProduct(shear, H-afValue(uAfWarp.z), afBand(H,-1.94,-0.53,2.5,1.45),
                    afBand(D,-2.7,-1.4,3.15,1.91)), releaseR);

                // Spread the upper transition vertically before compressing depth.
                vec4 sweep = afProduct(afWindow(D,0.10,1.17), afWindow(D,1.70,1.04),
                    afValue(1.0), afWindow(X,1.45,0.60));
                vec4 settle = afProduct(afWindow(X,1.27,0.45),afWindow(D,-0.36,0.24));
                H += afProduct(0.342*sweep - 0.085*settle,afBand(H,0.49,0.78,1.70,0.96));

                // The two meshes share a single arc through the join. Its
                // weight uses the original lateral coordinate on both sides.
                vec4 pitched = D;
                const float profileReach = 1.17;
                vec4 advance = afValue(profileReach) - 0.535*afExcess(D,0.04,0.05) - 0.292*afExcess(D,0.32,0.098);
                vec4 dh = H-afValue(0.45);
                vec4 arc = afValue(1.315) - 0.797*D - 0.125*afProduct(dh,dh);
                vec4 medial = afProduct(afBand(X,0.08,0.49,1.23,0.70), afWindow(H,-0.80,-0.12),
                    afWindow(H,1.51,0.83), afWindow(D,-0.76,0.03));
                vec4 leg = afProduct(afValue(0.18)+0.13*afWindow(H,0.49,-0.58), afWindow(X,0.27,1.17));
                vec4 frontThighAdv = afProduct(afProduct(afWindow(X,0.15,0.72), afWindow(H,0.15,-0.35)), afWindow(D,0.86,-0.25));
                D += afProduct(afProduct(advance+afProduct(medial,arc-advance)-leg, afWindow(X,2.26,0.42),
                    afBand(D,-1.55,-0.05,2.7,1.98), afBand(H,2.15,0.84,-1.75,-0.10)), afValue(1.0)-frontThighAdv);

                // The inward roll depends on the advanced depth, matching AllFoursPelvis.
                vec4 roll = afProduct(afValue(0.17)+0.55*afWindow(H,0.98,0.02), afExcess(X,0.04,0.055),
                    afWindow(X,1.89,0.77), afBand(H,-2.16,-0.63,1.85,0.68));
                vec4 U = X - afProduct(roll, afBand(D,1.885,0.905,-0.7,0.60));

                H += 0.22*afProduct(afWindow(U,0.13,0.84), afBell(H,1.13,0.87),
                    afBell(U,0.72,1.07), afWindow(D,-1.3,0.44));
                H += 0.22*afProduct(afProduct(afWindow(U,0.85,0.05),afWindow(H,0.5,1.1)), afBell(D,0.86,0.76));
                D += 0.287*afProduct(afWindow(U,0.23,1.01), afProduct(afBell(H,0.58,1.14),afWindow(H,2.02,1.05)),
                    afBell(U,1.09,0.99), afWindow(D,-1.0,1.18));
                D -= 0.214*afProduct(afBell(H,-0.86,0.96), afBand(H,-2.21,-1.12,0.45,-0.61),
                    afWindow(D,0.14,1.52), afWindow(U,2.4,1.61));
                D -= 0.66*afProduct(afExcess(D,1.245,0.09), afWindow(U,1.75,0.73),
                    afWindow(H,-2.14,-0.96), afWindow(H,0.58,-0.68));

                vec4 offset = D - afValue(0.235);
                vec4 crown = afValue(1.27) + 0.19*afWindow(U,0.01,0.74) - 0.16*afProduct(offset,offset) - 0.62*afExcess(D,0.615,0.40);
                H += 0.15*afProduct(crown-H,afWindow(H,0.60,1.32),
                    afWindow(U,1.52,0.79),afBand(D,-0.86,0.28,1.77,1.32));

                vec4 midline = afProduct(afBell(U,0.0,0.21),afWindow(D,0.04,1.16),
                    afWindow(H,0.58,1.32),afValue(1.0));
                D -= 0.14*midline;
                H -= 0.085*midline;

                // Match the shared patch/body profile and differentiate its falloff.
                vec4 hd = H - afValue(0.50);
                vec4 xd = afExcess(U,0.0,0.065) - afValue(0.76);
                vec4 grooveH = afBell(U,0.0,0.21);
                vec4 sectionDepth = afWindow(X,0.256,0.69);
                vec4 turnDepth = afProduct(afWindow(H,0.76,1.22),afWindow(X,0.70,0.34));
                vec4 restDepth = afValue(0.16) + afProduct(afValue(1.14) - 0.58*hd,sectionDepth) + 0.39*turnDepth;
                vec4 profile = 0.145*(pitched-restDepth) + afValue(1.492) - 0.122*afProduct(hd,hd) - 0.58*afProduct(xd,xd)
                    - 0.95*afExcess(H,1.07,0.16)
                    - 0.17*afProduct(grooveH,afWindow(H,0.64,1.29));
                vec4 blend = afValue(1.0) - afProduct(afWindow(U,0.42,0.12),afWindow(H,1.1,0.60));
                vec4 bridge = afProduct(blend,afWindow(0.7*U+0.3*X,1.3,0.80),afBand(H,-0.98,0.36,1.48,1.10),afWindow(D,0.48,0.96));
                D += 0.90*afProduct(bridge,profile-D);

                // Same longitudinal and transverse curves as AllFoursPelvis.
                vec4 lumbar = afWindow(D,-3.86,-0.40);
                vec4 back = afValue(0.84) + 0.46*lumbar -
                    afProduct(afValue(0.27)-0.12*lumbar,afProduct(U,U)) -
                    0.032*afProduct(afBell(U,0.0,0.22),afBand(D,-3.1,-2.5,-1.15,-1.6));
                H += 0.62*afProduct(back-H,afWindow(H,0.06,0.65),
                    afWindow(U,1.54,0.94),afBand(D,-4.10,-3.04,-0.16,-1.06));
                H -= 0.12*afProduct(afProduct(afBell(D,-1.95,0.75),afWindow(H,0.30,0.80)),afWindow(U,1.60,1.10));
                H -= 0.30*afProduct(afBell(D,-2.3,1.8),afWindow(H,-0.6,0.3),afWindow(U,1.8,1.2),afWindow(D,0.05,-1.05));
                vec4 contact = 0.043*afProduct(afWindow(U,0.0,0.11),afWindow(U,0.53,0.15),
                    afBell(H,-1.31,0.56),afWindow(D,-0.52,0.12));
                vec4 root = afBand(U,0.082,0.247,0.68,0.29);
                H -= 0.18*afProduct(root,afWindow(H,-1.14,-0.41),afWindow(H,0.38,-0.045),afBand(D,-0.55,0.46,1.63,1.22));
                vec4 trim = afProduct(afWindow(D,-0.94,0.86),afWindow(H,-2.04,-1.02));
                vec4 waist = afProduct(afWindow(D,-1.76,-0.36),afWindow(H,-2.55,-0.32));
                vec4 inner = 0.14*afProduct(afBell(H,-1.42,0.47),afWindow(U,1.0,0.70));
                U = X + afProduct(edge,U+contact-X-0.17*afProduct(waist,afWindow(U,0.47,1.81)) -
                    0.08*afProduct(afProduct(afBand(D,-3.4,-2.2,-0.35,-1.45),afWindow(U,0.25,1.35)),afWindow(H,-0.90,-0.40)));
                // The tangent guide follows the original section. Moving the
                // crest forward must not fade the guide across the mesh join.
                float profileD = mix(depth.x, D.x, edge.x);
                D -= afProduct(trim,afValue(profileReach-uAfWarp.y)+0.14*afWindow(H,0.77,1.67)) +
                    afProduct(inner,afWindow(D,0.52,1.18));
                D = depth + afProduct(edge,D-depth);
                H = height + afProduct(edge,H-height);

                // The inner thigh doubles back in depth at full closure.
                // Fit one arc across that bend, releasing toward the knee
                // and as the original leg moves away from the center.
                vec4 medialFit = afProduct(afBand(H,-2.83,-1.78,0.01,-0.33),afWindow(X,0.77,0.46),
                    afBand(U,0.03,0.122,0.56,0.25),afBand(D,-0.16,0.40,1.24,1.0));
                vec4 t = D - afValue(0.54);
                vec4 arcX = afValue(0.171) - 0.049*afWindow(H,-0.75,-0.22) + 0.047*afExcess(-H,0.94,0.43) +
                    0.16*afProduct(t,t) + 0.40*afExcess(D,0.84,0.22);
                // Closed legs hold the inner thighs to the arc. As the legs open, the
                // walls in front of the vulva are only pushed apart, so the groin opens
                // instead of closing into a narrow channel; behind the vulva the arc holds.
                float legOpen = smoothstep(-0.38, -0.10, p.x < 0.0 ? uAfLegs.x : uAfLegs.y);
                vec4 gap = arcX - U;
                float gapR = sqrt(gap.x*gap.x + 0.0009);
                vec4 keep = afValue(1.0) - legOpen*(afValue(1.0)-afWindow(D,0.55,0.85));
                U += 0.96*afProduct(medialFit,afProduct(keep,gap) +
                    0.5*afProduct(afValue(1.0)-keep,gap + vec4(gapR, gap.yzw*(gap.x/gapR))));
                // Fill the medial face of each outer lip so it reads as a round
                // pillow from behind. Zero on the midline, so the canal mount stays.
                vec4 outerLips = afProduct(afBand(U,0.02,0.10,0.25,0.12),afBand(H,-0.26,-0.06,0.55,0.05),
                    afWindow(D,0.78,0.96),afValue(1.0));
                D += 0.05*outerLips;
                vec4 lateral = p.x == 0.0 ? vec4(0.0,1.0,0.0,0.0) : sign(p.x)*U;

                mat2 restore = mat2(-C, S, -S, -C);
                p = vec3(lateral.x, restore * vec2(D.x,H.x));
                vec3 dx = vec3(lateral.y, restore * vec2(D.y, H.y));
                vec3 dy = vec3(lateral.z, restore * vec2(D.z, H.z));
                vec3 dz = vec3(lateral.w, restore * vec2(D.w, H.w));
                n = normalize(n.x*cross(dy,dz) + n.y*cross(dz,dx) + n.z*cross(dx,dy));
                afJx = dx;
                afJy = dy;
                afJz = dz;
                afNRaw = n;
                // On her back the lights turn with the tissue: by the warp's local turn in the y-z plane (the
                // rotation part of its Jacobian), so the rest of her body, where the warp is still, keeps its light.
                if (uAfTurnLight > 0.5) vTiltA = atan(dy.z - dz.y, dy.y + dz.z);

                // Blend across the change in tessellation with one continuous
                // tangent field, turning the normal up as the surface rounds
                // over the crest. Keep the underside and inward faces intact.
                if (U.x < 1.52 && profileD > 0.48) {
                    float top = smoothstep(0.46,1.34,H.x);
                    float side = smoothstep(0.012,0.19,U.x);
                    // Above the mount, continue the tangent across the centerline.
                    float center = mix(smoothstep(0.0,0.07,U.x),1.0,smoothstep(0.55,0.92,H.x));
                    float fade = center * (1.0-smoothstep(0.71,1.45,U.x));
                    float weight = fade * smoothstep(-1.46,-0.08,H.x) * smoothstep(0.56,1.21,profileD);
                    // Let the outer lips keep their own shading.
                    weight *= 1.0 - 0.85*smoothstep(0.03,0.09,U.x)*(1.0-smoothstep(0.20,0.30,U.x))*
                        smoothstep(-0.30,-0.08,H.x)*(1.0-smoothstep(0.50,0.66,H.x));
                    vec2 section = vec2(max(0.05,profileD-0.64),max(0.0,H.x-0.35));
                    vec2 arcNormal = normalize(section*section);
                    vec2 normal = mix(vec2(1.0,0.36*(H.x-0.32)),arcNormal,top);
                    float slope = (U.x-0.89)*side*mix(1.10,0.88,top);
                    float groove = U.x / 0.16;
                    slope -= top*2.2*groove*exp(-groove*groove);
                    vec3 guide = normalize(vec3(sign(p.x)*slope, restore*normal));
                    n = normalize(mix(n,guide,mix(0.9,1.0,bridge.x)*weight*smoothstep(-0.38,0.12,dot(n,guide))));
                }
                // Puffy outer lips, by shading only: the pose keeps them flush with the cheeks
                // (a raised rim would read as a gap), so give the posed normal each lip's own
                // rest-pose sideways tilt. That follows the lip's outline, crest to fold, and
                // leaves the slit alone. The fold's thigh side keeps only a little of its tilt,
                // so the fold reads as a soft shadow rather than a drawn crease.
                float lipShade = smoothstep(0.15,0.21,X.x)*(1.0-smoothstep(0.30,0.46,X.x))*
                    smoothstep(-0.58,-0.46,restY)*(1.0-smoothstep(0.32,0.44,restY))*smoothstep(0.25,0.55,restN.z);
                n = normalize(n + vec3(lipShade*max(restN.x,-0.35), 0.0, 0.0));
            }

            // On her back with the all-fours placement (Beta Lab): her pelvis is the all-fours one, the same
            // vulva, perineum, anus and cleft with the inner thighs and cheeks around them, and the rest of her
            // body lies as it does without the switch. Of alignPelvis's move a rest point keeps the share
            // afOnBackKeep gives it: 1 over the pelvis, none past her hips' outer side and arms, up her lower
            // belly and back, down her thighs or on the table (AllFoursPelvis.onBackKeep mirrors it). The normal
            // follows the blended Jacobian, plus the warp's own shading touches by the same share.
            vec4 afOnBackKeep(vec3 p) {
                vec4 X = vec4(abs(p.x), sign(p.x), 0.0, 0.0);
                vec4 Y = vec4(p.y, 0.0, 1.0, 0.0);
                vec4 Z = vec4(p.z, 0.0, 0.0, 1.0);
                vec4 one = afValue(1.0);
                return afProduct(one - afWindow(X, 0.50, 1.10), one - afWindow(Y, 0.55, 1.15),
                    afWindow(Y, -2.3, -1.6), afWindow(Z, -1.20, -0.70));
            }
            void placePelvisOnBack(inout vec3 p, inout vec3 n) {
                vec4 w = afOnBackKeep(p);
                if (w.x <= 0.0) return;
                vec3 p0 = p;
                vec3 n0 = n;
                alignPelvis(p, n);
                // Take the all-fours arch out: lying on her back her pelvis tips back down about her hips.
                mat2 back = mat2(cos(uAfBack.x), -sin(uAfBack.x), sin(uAfBack.x), cos(uAfBack.x));
                p.yz = uAfBack.yz + back*(p.yz - uAfBack.yz);
                n.yz = back*n.yz;
                vec3 nr = vec3(afNRaw.x, back*afNRaw.yz);
                vec3 d = p - p0;
                vec3 cx = vec3(1.0, 0.0, 0.0) + w.x*(vec3(afJx.x, back*afJx.yz) - vec3(1.0, 0.0, 0.0)) + d*w.y;
                vec3 cy = vec3(0.0, 1.0, 0.0) + w.x*(vec3(afJy.x, back*afJy.yz) - vec3(0.0, 1.0, 0.0)) + d*w.z;
                vec3 cz = vec3(0.0, 0.0, 1.0) + w.x*(vec3(afJz.x, back*afJz.yz) - vec3(0.0, 0.0, 1.0)) + d*w.w;
                p = p0 + w.x*d;
                vec3 nb = normalize(n0.x*cross(cy,cz) + n0.y*cross(cz,cx) + n0.z*cross(cx,cy));
                n = normalize(nb + w.x*(n - nr));
                vTiltA = atan(cy.z - cz.y, cy.y + cz.z);
            }

            // One Gauss-Legendre step of the spine's integral (PelvisJoint.spine): from t up to her chest.
            void trunkStep(float x, float wgt, float t, float hf, inout vec2 c) {
                float u = t + hf * (x + 1.0);
                float r = -0.5235988 * (u * u * (3.0 - 2.0 * u) - 1.0);
                c -= 1.92 * hf * wgt * vec2(cos(r), sin(r));
            }

            // Beta Lab pelvis joint on all fours (PelvisJoint.allFoursTrunk mirrors this): her pelvis and legs stay
            // exactly as the approved all-fours shape (alignPelvis); her trunk is blended toward her spine bent along
            // its length (30 degrees from her chest to her waist, the spine keeping its length); her chest, arms and
            // head stay where they are. The blend is read from where a point rests (her body's bind position, or the
            // vulva patch's rest position, w = -3), so the patch and the body beside it blend alike. The normal takes
            // the blend's exact Jacobian; the approved shading touches stay where the approved shape does.
            void trunkBlend(inout vec3 p, inout vec3 n) {
                if (p.y > 3.0) return;
                vec3 b = (aBodyBindHole.z > -1.85 && aBodyBindHole.w < 1.5)
                    ? vec3(aBodyBindHole.x * 0.64, aBodyBindHole.y * 1.02 - 0.06, aBodyBindHole.z) : p;
                // Her arm (PelvisJoint.isArm, by where it rests) stays where it is, as her chest does.
                if (b.y > -0.6 && abs(b.x) + 0.26 * b.y > 2.10) return;
                vec3 p0 = p;
                vec3 n0 = n;
                alignPelvis(p, n);
                vec2 g = pelvicRamp(b.z, -0.7, 0.7);
                vec2 s1 = pelvicRamp(b.y, -0.29, 2.72);
                vec2 s2 = pelvicRamp(b.y, 0.05, 2.73);
                float w = (1.0 - g.x) * s1.x + g.x * s2.x;
                if (w <= 0.0) return;
                float wy = (1.0 - g.x) * s1.y + g.x * s2.y;
                float wz = g.y * (s2.x - s1.x);
                float tt = (min(p0.y, b.y) - 1.08) / 1.92;
                float t = clamp(tt, 0.0, 1.0);
                float e = p0.y - 1.08 - t * 1.92;
                float h = p0.z + 0.25;
                float hf = 0.5 * (1.0 - t);
                vec2 c = vec2(3.0, -0.25);
                trunkStep(-0.9324695, 0.1713245, t, hf, c);
                trunkStep(-0.6612094, 0.3607616, t, hf, c);
                trunkStep(-0.2386192, 0.4679139, t, hf, c);
                trunkStep(0.2386192, 0.4679139, t, hf, c);
                trunkStep(0.6612094, 0.3607616, t, hf, c);
                trunkStep(0.9324695, 0.1713245, t, hf, c);
                float r = -0.5235988 * (t * t * (3.0 - 2.0 * t) - 1.0);
                float cr = cos(r), sr = sin(r);
                vec3 a = vec3(p0.x, c.x + cr * e - sr * h, c.y + sr * e + cr * h);
                // The bent spine's Jacobian, the point and its rest position moving together.
                vec3 ax = vec3(1.0, 0.0, 0.0);
                vec3 ay = vec3(0.0, cr, sr);
                vec3 az = vec3(0.0, -sr, cr);
                if (tt > 0.0 && tt < 1.0) {
                    float dr = -0.5235988 * 6.0 * t * (1.0 - t) / 1.92;
                    ay += dr * vec3(0.0, -sr * e - cr * h, cr * e - sr * h);
                }
                vec3 d = a - p;
                vec3 jx = (1.0 - w) * afJx + w * ax;
                vec3 jy = (1.0 - w) * afJy + w * ay + d * wy;
                vec3 jz = (1.0 - w) * afJz + w * az + d * wz;
                vec3 nb = normalize(n0.x * cross(jy, jz) + n0.y * cross(jz, jx) + n0.z * cross(jx, jy));
                n = normalize(nb + (1.0 - w) * (n - afNRaw));
                p += w * d;
            }

            // Beta Lab free pose neck (FreeNeck mirrors this): lying down, her head turns about the base of her neck
            // (y 5.0, z -0.99) toward the ground, the turn growing up her neck (drawn y 4.65 to 5.5) and, on her
            // body's skin, ending at her shoulders (rest x 0.55 to 0.85).
            void freeNeck(inout vec3 p, inout vec3 n) {
                float t = clamp((p.y - 4.65) / 0.85, 0.0, 1.0);
                float a = uNeck.z;
                if (uNeck.w < 1.5) a *= 1.0 - smoothstep(0.55, 0.85, abs(aBodyBindHole.x * 0.64));
                vec3 k = vec3(uNeck.x, 0.0, uNeck.y);
                vec3 v = p - vec3(0.0, 5.0, -0.99);
                vec3 u = a * (6.0 * t * (1.0 - t) / 0.85) * cross(k, v);
                n.y -= dot(u, n) / (1.0 + u.y);
                a *= t * t * (3.0 - 2.0 * t);
                float c = cos(a), s = sin(a);
                p = vec3(0.0, 5.0, -0.99) + v * c + cross(k, v) * s + k * dot(k, v) * (1.0 - c);
                n = normalize(n * c + cross(k, n) * s + k * dot(k, n) * (1.0 - c));
            }

            // Beta Lab free pose lower back (FreeBack mirrors this): her spine bends from her waist (rest y 1.08) to her
            // chest (3.0) about uBackAxis.xyz by uBackAxis.w in all, the bend fading toward her chest, her pelvis below
            // it turning as one piece; then her whole body tips about her shoulders by uBackTip.x. uBackTip.w: 1 her
            // body or the vulva patch (by where it rests; her chest and arms, by where they rest, tip only), 2 her pelvis
            // (the canal and what sits in it), 3 her other meshes (by where they are drawn), 4 her hands and nails (always
            // tip only).
            float backPhase(float u) { return 1.0 - u * u * (3.0 - 2.0 * u); }
            vec3 backRot(vec3 v, float a) {
                vec3 k = uBackAxis.xyz;
                float c = cos(a);
                return v * c + cross(k, v) * sin(a) + k * dot(k, v) * (1.0 - c);
            }
            void backStep(float x, float wgt, float u, float hf, inout vec2 cs) {
                float a = uBackAxis.w * backPhase(u + hf * (x + 1.0));
                cs += 1.92 * hf * wgt * vec2(cos(a), sin(a));
            }
            void freeBack(inout vec3 p, inout vec3 n) {
                float by = p.y;
                bool tipOnly = false;
                if (uBackTip.w < 1.5) {
                    float rx = aBodyBindHole.x * 0.64;
                    by = aBodyBindHole.y * 1.02 - 0.06;
                    tipOnly = p.y > 3.0 || (by > -0.6 && abs(rx) + 0.26 * by > 2.10);
                } else if (uBackTip.w < 2.5) {
                    by = -9.0;
                } else if (uBackTip.w < 3.5) {
                    tipOnly = p.y > 3.0;
                } else {
                    tipOnly = true;
                }
                if (!tipOnly) {
                    float u = clamp((min(p.y, by) - 1.08) / 1.92, 0.0, 1.0);
                    float hf = 0.5 * (1.0 - u);
                    vec2 cs = vec2(0.0);
                    backStep(-0.9324695, 0.1713245, u, hf, cs);
                    backStep(-0.6612094, 0.3607616, u, hf, cs);
                    backStep(-0.2386192, 0.4679139, u, hf, cs);
                    backStep(0.2386192, 0.4679139, u, hf, cs);
                    backStep(0.6612094, 0.3607616, u, hf, cs);
                    backStep(0.9324695, 0.1713245, u, hf, cs);
                    vec3 k = uBackAxis.xyz;
                    float q = (1.92 * (1.0 - u) - cs.x) * k.y;
                    vec3 o = vec3(cs.y * k.z - q * k.x, 3.0 - cs.x - q * k.y, -0.65 - cs.y * k.x - q * k.z);
                    vec3 v = vec3(p.x, p.y - 1.08 - u * 1.92, p.z + 0.65);
                    float ar = uBackAxis.w * backPhase(u);
                    float th = (u > 0.0 && u < 1.0) ? -uBackAxis.w * 6.0 * u * (1.0 - u) / 1.92 : 0.0;
                    vec3 a = th * cross(k, v);
                    n = vec3(n.x * (1.0 + a.y), n.y - n.x * a.x - n.z * a.z, n.z * (1.0 + a.y));
                    p = o + backRot(v, ar);
                    n = backRot(n, ar);
                }
                float c = cos(uBackTip.x), s = sin(uBackTip.x);
                vec2 d = p.yz - uBackTip.yz;
                p.yz = uBackTip.yz + vec2(c * d.x - s * d.y, s * d.x + c * d.y);
                n = normalize(vec3(n.x, c * n.y - s * n.z, s * n.y + c * n.z));
            }

            // Beta Lab free movement on her back (LyingBend mirrors this): her pelvis and legs stay and her spine bends
            // up from her waist (y 1.08) over 2.32 about uBackAxis.xyz by -uBackAxis.w, rising by uBackTip.x over the
            // bend; above it her chest goes as one piece. uBackTip.w: 5 her body (by where it rests, her arms with her
            // chest), 6 her other meshes (by where they are drawn), 7 her hands and nails (with her chest), 8 the bed.
            float lyingGrow(float u) { return u * u * (3.0 - 2.0 * u); }
            void lyingStep(float x, float wgt, float hf, inout vec2 cs) {
                float a = -uBackAxis.w * lyingGrow(hf * (x + 1.0));
                cs += 2.32 * hf * wgt * vec2(cos(a), sin(a));
            }
            vec3 lyingSpine(float u) {
                float hf = 0.5 * u;
                vec2 cs = vec2(0.0);
                lyingStep(-0.9324695, 0.1713245, hf, cs);
                lyingStep(-0.6612094, 0.3607616, hf, cs);
                lyingStep(-0.2386192, 0.4679139, hf, cs);
                lyingStep(0.2386192, 0.4679139, hf, cs);
                lyingStep(0.6612094, 0.3607616, hf, cs);
                lyingStep(0.9324695, 0.1713245, hf, cs);
                vec3 k = uBackAxis.xyz;
                float q = (2.32 * u - cs.x) * k.y;
                return vec3(q * k.x - cs.y * k.z, 1.08 + cs.x + q * k.y, -0.65 + cs.y * k.x + q * k.z + uBackTip.x * lyingGrow(u));
            }
            void lyingBack(inout vec3 p, inout vec3 n) {
                float by = p.y;
                bool chest = uBackTip.w > 6.5;
                if (uBackTip.w < 5.5) {
                    float rx = aBodyBindHole.x * 0.64, ry = aBodyBindHole.y * 1.02 - 0.06;
                    by = min(by, ry);
                    chest = ry > -0.6 && abs(rx) + 0.26 * ry > 2.10;
                }
                float u = chest ? 1.0 : clamp((by - 1.08) / 2.32, 0.0, 1.0);
                if (u <= 0.0) return;
                vec3 v = vec3(p.x, p.y - 1.08 - u * 2.32, p.z + 0.65);
                float ar = -uBackAxis.w * lyingGrow(u);
                p = lyingSpine(u) + backRot(v, ar);
                float slope = 6.0 * u * (1.0 - u) / 2.32;
                vec3 a = -uBackAxis.w * slope * cross(uBackAxis.xyz, v) + backRot(vec3(0.0, 0.0, uBackTip.x * slope), -ar);
                n = normalize(backRot(vec3(n.x * (1.0 + a.y), n.y - n.x * a.x - n.z * a.z, n.z * (1.0 + a.y)), ar));
            }
            // The bed under her: its pillow and dents go with her spine, its edges and head end stay (LyingBend.bed).
            vec3 lyingBed(vec3 p) {
                float u = clamp((p.y - 1.08) / 2.32, 0.0, 1.0);
                if (u <= 0.0) return p;
                vec3 c = lyingSpine(u) + backRot(vec3(0.0, p.y - 1.08 - u * 2.32, 0.0), -uBackAxis.w * lyingGrow(u));
                float end = 1.0 - smoothstep(7.5, 8.5, p.y);
                c.x *= end;
                p.x += c.x * clamp((2.55 - abs(p.x)) / max(1.6 * abs(c.x), 1.0), 0.0, 1.0);
                p.y += end * (c.y - p.y);
                return p;
            }

            // Angle varies along the table. Apply the inverse transpose of the
            // bend Jacobian to normals so the blend regions shade continuously.
            // rigid lifts part of the ramp as one piece: 1 on her skull and face.
            void supportBend(inout vec2 p, inout vec2 n, vec2 pivot, float angle, float t, float width, float rigid) {
                t = clamp(t, 0.0, 1.0);
                float a = angle*mix(t*t*(3.0-2.0*t), 1.0, rigid);
                float slope = angle*(1.0-rigid)*6.0*t*(1.0-t)/width;
                vec2 v = p - pivot;
                mat2 r = mat2(cos(a),sin(a),-sin(a),cos(a));
                n.x = (n.x - slope*v.x*n.y) / max(0.1, 1.0 - slope*v.y);
                p = pivot + r*v;
                n = r*n;
            }

            void main() {
                vec3 pos = aPos;
                // The headrest previously hid the rear hair behind the linen.
                // aMat.xy contains lift and pressure falloff on the cushion only.
                if (uMaterialType == 1.0) {
                    pos.z -= min(aMat.x, aMat.y * uHeadrestCompression);
                }
                vec3 nrm = normalize(aNormal);

                if (uAllowBreathing > 0.5) {
                    if (uAllowBreathing > 1.5) {
                        // Mode 2.0 (v64.0): rigid per-hand breathing translation selected by nearest solved wrist
                        // so hands crossing x=0 or chest edges NEVER warp, flatten, or split from the wrist!
                        float dL = length(aPos - uLeftWristPos);
                        float dR = length(aPos - uRightWristPos);
                        pos += (dL <= dR) ? uHandBreathOffsetL : uHandBreathOffsetR;
                    } else {
                        // Mode 1.25 (v64.0): blossomBodyMesh evaluates torso breathing & shoulder relaxation strictly
                        // in unposed bind-pose coordinates so raised arms crossing the chest/neck NEVER suffer step
                        // discontinuities from chestLatMask or x=0 sign flips, while forearms smoothly follow their wrist.
                        // Mode 1.0: blossomBreastsMesh evaluates thoracic breathing in posed aPos (unchanged).
                        bool useBindRef = (uAllowBreathing > 1.1);
                        vec3 refPos = useBindRef
                            ? vec3(aBodyBindHole.x * 0.64, aBodyBindHole.y * 1.02 - 0.06, aBodyBindHole.z)
                            : aPos;
                        float refNz = useBindRef ? aBodyBindHole.w : nrm.z;
                        float ax = abs(refPos.x);
                        float zAboveMat = refPos.z - mattressZ(refPos.y);

                        // 1. Soft diaphragmatic abdominal rise (y ~ 0.9..3.0, handing off cleanly to ribcage below breasts)
                        float abdLatMask = 1.0 - smoothstep(0.96, 1.48, ax);
                        float abdFrontMask = smoothstep(-0.10, 0.34, refNz) * smoothstep(0.68, 1.18, zAboveMat);
                        float abdMask = abdLatMask * abdFrontMask;
                        float abdEnv = smoothstep(0.86, 1.58, refPos.y) * (1.0 - smoothstep(2.42, 3.02, refPos.y));

                        // 2. True thoracic ribcage expansion (y ~ 2.2..4.9) + v67.0 clavicle & anterior-shoulder breath coupling
                        float chestLatMask = 1.0 - smoothstep(1.26, 1.52, ax);
                        float chestDepthMask = smoothstep(0.18, 0.96, zAboveMat);
                        float chestMask = chestLatMask * chestDepthMask;
                        float chestEnv = smoothstep(2.15, 3.05, refPos.y) * (1.0 - smoothstep(4.32, 4.92, refPos.y));
                        float ribLatMask = smoothstep(0.22, 0.98, ax) * (1.0 - smoothstep(1.30, 1.52, ax)) *
                                           smoothstep(0.20, 0.72, zAboveMat);
                        float clavBreathEnv = smoothstep(4.06, 4.66, refPos.y) * (1.0 - smoothstep(4.92, 5.26, refPos.y)) *
                                              smoothstep(0.18, 0.88, zAboveMat) * (1.0 - smoothstep(1.36, 1.88, ax));

                        float liftZ = uBreathAbdomen * abdEnv * abdMask + uBreathChest * (chestEnv * chestMask + clavBreathEnv * 0.36);
                        float liftY = uBreathChest * (chestEnv * chestMask * 0.24 + clavBreathEnv * 0.14) - uBreathAbdomen * abdEnv * abdMask * 0.08;
                        float latRib = (uBreathChest * chestEnv * ribLatMask * 0.36 +
                                        uBreathChest * clavBreathEnv * 0.08 * smoothstep(0.24, 1.10, ax) +
                                        uBreathAbdomen * abdEnv * abdMask * smoothstep(0.14, 0.78, ax) * 0.18) * sign(refPos.x);

                        pos += vec3(latRib, liftY, liftZ);

                        // v67.0 Coherent full-arm breathing follow strictly confined to the resting arm corridor
                        // (exact 0.0 on all leg/foot vertices; exact 1.0 at resting wrist; smoothly flows through
                        // elbow ~0.52 and upper arm to 0.0 at posterior shoulder for connected deep-breathing motion!)
                        if (useBindRef) {
                            float forearmYMask = smoothstep(-0.56, -0.34, refPos.y) * (1.0 - smoothstep(4.56, 5.04, refPos.y));
                            float forearmLatThresh = mix(1.90, 1.46, smoothstep(0.42, 1.45, refPos.y));
                            float forearmLatMask = smoothstep(forearmLatThresh, forearmLatThresh + 0.14, ax);
                            float forearmZMask = mix(1.0 - smoothstep(-0.74, -0.58, refPos.z), 1.0, smoothstep(0.38, 0.92, refPos.y));
                            float wristToElbow = 1.0 - smoothstep(0.42, 2.28, refPos.y);
                            float shGroundZ = mix(1.0, smoothstep(0.04, 0.46, zAboveMat), smoothstep(2.85, 4.10, refPos.y));
                            float elbowToShoulder = (1.0 - smoothstep(2.28, 4.48, refPos.y)) * shGroundZ;
                            float forearmFollow = forearmYMask * forearmLatMask * forearmZMask * (0.48 * wristToElbow + 0.52 * elbowToShoulder);
                            if (forearmFollow > 0.0001) {
                                vec3 sideHandOff = (refPos.x < 0.0) ? uHandBreathOffsetL : uHandBreathOffsetR;
                                pos += sideHandOff * forearmFollow;
                            }
                        }

                        // Subtle matching normal breath on abdomen & ribcage without warping breast specular shape
                        nrm = normalize(nrm + vec3(
                            latRib * 0.48,
                            uBreathAbdomen * abdEnv * abdMask * 0.58 - uBreathChest * chestEnv * chestMask * 0.24,
                            0.0
                        ));

                        // Lifelike Beta: Subtle asymmetric shoulder / trapezius / deltoid relaxation (0.0 when disabled)
                        if (abs(uShoulderRelaxL) > 0.0001 || abs(uShoulderRelaxR) > 0.0001) {
                            float trapMask = smoothstep(0.62, 1.08, ax) * (1.0 - smoothstep(1.86, 2.30, ax)) *
                                             smoothstep(4.56, 4.82, refPos.y) * (1.0 - smoothstep(4.98, 5.22, refPos.y));
                            float deltoidMask = smoothstep(1.40, 1.66, ax) * (1.0 - smoothstep(2.16, 2.52, ax)) *
                                                smoothstep(3.45, 4.08, refPos.y) * (1.0 - smoothstep(4.86, 5.18, refPos.y));
                            float shZMask = smoothstep(0.14, 0.56, zAboveMat);
                            float shMask = clamp(trapMask * 0.76 + deltoidMask, 0.0, 1.0) * shZMask;
                            float sideRelax = (refPos.x < 0.0) ? uShoulderRelaxL : uShoulderRelaxR;
                            pos += vec3(
                                sideRelax * 0.014 * shMask * sign(refPos.x),
                                -sideRelax * 0.068 * shMask,
                                -sideRelax * 0.036 * shMask
                            );
                        }
                    }
                }

                vRestNormal = nrm;
                vTiltA = 0.0;
                if (uAfWarp.w > 0.5 && uAfWarp.w < 2.5) {
                    // uAfTurnLight is on only for the all-fours placement on her back: her skin takes the
                    // pelvis alone; the canal keeps its rigid mount.
                    if (uFreePose >= 0.0) {
                        // Beta Lab free pose (PelvisJoint.freePose mirrors this): one blend for the whole body, by
                        // uFreePose, between her pelvis turned as the joint turns it on her back, without the
                        // mattress, and her trunk on all fours, each from the point as drawn (nothing turned twice);
                        // the normals and the shading tilt blend the same way. The canal mixes its mount turned
                        // rigidly with her pelvis with its all-fours one.
                        vec3 pb = pos;
                        vec3 nb = nrm;
                        // Not below her knees (rest y -2.9 to -2.2): the mix picks skin by where it is drawn, so a
                        // bent knee would hand it her shins and feet.
                        float freeRestY = (aBodyBindHole.z > -1.85 && aBodyBindHole.w < 1.5) ? aBodyBindHole.y * 1.02 - 0.06 : pb.y;
                        float freeW = uFreePose * smoothstep(-2.9, -2.2, freeRestY);
                        if (uAfWarp.w < 1.5) trunkBlend(pos, nrm);
                        else alignPelvis(pos, nrm);
                        float freeTilt = vTiltA;
                        vTiltA = 0.0;
                        // At the whole blend the turned end has no weight (nor where her knees fade the blend out): left
                        // out, she is exactly the all-fours shape.
                        if (uJoint.w > 0.5 && uFreePose < 1.0 && freeW < 1.0) turnJoint(pb, nb, false);
                        pos = mix(pb, pos, freeW);
                        nrm = normalize(mix(nb, nrm, freeW));
                        vTiltA = mix(vTiltA, freeTilt, freeW);
                    }
                    else if (uAfTurnLight > 0.5 && uAfWarp.w < 1.5) placePelvisOnBack(pos, nrm);
                    else if (uAfTrunk > 0.5 && uAfWarp.w < 1.5) trunkBlend(pos, nrm);
                    else {
                        alignPelvis(pos, nrm);
                        if (uAfTurnLight > 0.5) {
                            // The canal on her back tips back down with the pelvis around it.
                            mat2 back = mat2(cos(uAfBack.x), -sin(uAfBack.x), sin(uAfBack.x), cos(uAfBack.x));
                            pos.yz = uAfBack.yz + back*(pos.yz - uAfBack.yz);
                            nrm.yz = back*nrm.yz;
                            vTiltA -= uAfBack.x;
                        }
                    }
                }
                if (uOnBackTilt.w > 0.5) tiltOnBack(pos, nrm);
                if (uJoint.w > 0.5 && uFreePose < 0.0) turnPelvisJoint(pos, nrm);
                if (uNeck.w > 0.5) freeNeck(pos, nrm);
                if (uBackTip.w > 4.5) {
                    // The bed is only drawn with her: it is shaded where it lies.
                    if (uBackTip.w < 7.5) lyingBack(pos, nrm);
                } else if (uBackTip.w > 0.5) freeBack(pos, nrm);
                if (uAfWarp.w > 0.5 && (uSupport.x != 0.0 || uSupport.z != 0.0)) {
                    mat2 basis = mat2(0.9723873,-0.23337296,-0.23337296,-0.9723873);
                    vec2 p = basis*pos.yz;
                    vec2 n = basis*nrm.yz;
                    float f = p.x;
                    if (uSupport.z > 0.0) {
                        vec4 lift = uSupport.z * afProduct(
                            afBand(vec4(f,1.0,0.0,0.0),-3.1,-2.0,2.65,0.75),
                            afWindow(vec4(p.y,0.0,1.0,0.0),-2.95,-0.85));
                        p.y += lift.x;
                        n.y /= 1.0 + lift.z;
                        n.x -= lift.y*n.y;
                    }
                    if (uAfWarp.w < 3.5 && (uAfWarp.w > 2.5 || abs(pos.x) < 1.08) && p.y > -2.0) {
                        // Hair, eyes and the mouth interior turn with the skull (w 1). The v84 head
                        // carries the rig's cervical weight (attribute w - 2), which is 0 at the neck
                        // seam like the body; other heads (w 2) ramp up the neck from their rest height.
                        float rigid = 0.0;
                        if (uSupport.w > 0.5) rigid = aBodyBindHole.w > 1.5 ? clamp(aBodyBindHole.w - 2.0, 0.0, 1.0)
                            : uSupport.w > 1.5 ? smoothstep(5.27, 5.72, (uInvHeadMatrix * vec4(aPos, 1.0)).y) : 1.0;
                        supportBend(p,n,vec2(5.3,-0.12),uSupport.y,(f-4.85)/0.9,0.9,rigid);
                    }
                    supportBend(p,n,vec2(1.5,0.2),uSupport.x,(f-0.65)/2.0,2.0,0.0);
                    pos.yz = basis*p;
                    nrm = normalize(vec3(nrm.x, basis*n));
                }
                vec4 worldPos = uModel * vec4(pos, 1.0);
                vWorldPos = worldPos.xyz;
                vRestPos = (uModel * (uInvHeadMatrix * vec4(aPos, 1.0))).xyz;
                if (uNoseLift.x > 0.0 && vRestPos.y > 5.85 && vRestPos.y < 6.40) {
                    // Undo BlossomUpperBodyBuilder.faceProportionShift so the nostril shading stays on the nostrils.
                    vec3 q = vRestPos - vec3(0.0, 6.39, uNoseLift.y);
                    float qy = (q.y * 0.99595 + q.z * 0.08988) / 1.254;
                    float qz = (q.z * 0.99595 - q.y * 0.08988) / 1.254;
                    float side = uNoseLift.x * (1.0 - smoothstep(0.12, 0.27, abs(q.x) / 1.254)) * smoothstep(0.60, 0.76, qz);
                    float y0 = qy;
                    for (int i = 0; i < 4; i++) y0 = qy - side * (1.0 - smoothstep(-0.225, -0.02, y0)) * smoothstep(-0.350, -0.262, y0);
                    vRestPos.y -= (qy - y0) * 1.254;
                    // The same bell narrowed her nose by 13%.
                    vRestPos.x /= 1.0 - 0.13 * (qy - y0) / uNoseLift.x;
                }
                vNormal = nrm;
                vMat = aMat;
                vArchAlpha = aArchAlpha;
                vBodyBindHole = aBodyBindHole;
                // The vulva patch's rest position (w = -3) is for the pelvis joint only; its shading reads the default.
                if (aBodyBindHole.w < -1.5) vBodyBindHole = vec4(2.0, 2.0, -2.0, 0.0);
                // The inverse rigid transform is exact for the skull but not the
                // twisting neck. Sample that column in the same space as the torso.
                if (aBodyBindHole.w > 1.5) {
                    float cervical = clamp(3.0 - aBodyBindHole.w, 0.0, 1.0);
                    if (cervical > 0.0001) vRestPos = aBodyBindHole.xyz;
                    vBodyBindHole = vec4(2.0, 2.0, -2.0, cervical);
                }
                vUv = aUv;
                if (uBackTip.w > 7.5) pos = lyingBed(pos);
                gl_Position = uMvp * vec4(sitUpBend(pos), 1.0);
            }
        """

        /**
         * Photorealistic Skin, Wet Mucosa & Draped Clinical Linen Shader:
         *  - True RGB-Wavelength Pre-Integrated Subsurface Scattering (independent R/G/B
         *    dermal diffusion profiles + thin-tissue forward/back translucency)
         *  - Colored hemoglobin ambient crevice bounce (softens skin-to-lip transitions)
         *  - 4-frequency 3D object-space procedural dermal pores & stretch-responsive creases
         *  - Dual-lobe wet mucosal specular BRDF for glistening vestibule & clitoral glans
         *  - Dedicated matte charcoal-plum woven clinical linen pass for Blossom's exam cushion
         */
        internal val FRAGMENT_SHADER: String by lazy {
            buildString(
                FRAGMENT_SHADER_PART_1A.length +
                    FRAGMENT_SHADER_PART_1A2.length +
                    FRAGMENT_SHADER_PART_1B.length +
                    FRAGMENT_SHADER_PART_2.length +
                    FRAGMENT_SHADER_PART_3A.length +
                    FRAGMENT_SHADER_PART_3A_EYES.length +
                    FRAGMENT_SHADER_PART_3B.length +
                    FRAGMENT_SHADER_PART_3C.length +
                    FRAGMENT_SHADER_PART_3D.length
            ) {
                append(FRAGMENT_SHADER_PART_1A)
                append(FRAGMENT_SHADER_PART_1A2)
                append(FRAGMENT_SHADER_PART_1B)
                append(FRAGMENT_SHADER_PART_2)
                append(FRAGMENT_SHADER_PART_3A)
                append(FRAGMENT_SHADER_PART_3A_EYES)
                append(FRAGMENT_SHADER_PART_3B)
                append(FRAGMENT_SHADER_PART_3C)
                append(FRAGMENT_SHADER_PART_3D)
            }
        }

        internal val FRAGMENT_SHADER_OPAQUE_SKIN: String by lazy {
            "#define SHADER_OPAQUE_SKIN\n#define SHADER_NO_DISCARD\n$FRAGMENT_SHADER"
        }

        internal val FRAGMENT_SHADER_OPAQUE_NON_SKIN: String by lazy {
            "#define SHADER_OPAQUE_NON_SKIN\n#define SHADER_NO_DISCARD\n$FRAGMENT_SHADER"
        }

        private const val FRAGMENT_SHADER_PART_1A = """
            precision highp float;

            varying vec3 vWorldPos;
            varying vec3 vRestPos;
            varying vec3 vNormal;
            varying vec4 vMat;
            varying float vArchAlpha;
            varying vec4 vBodyBindHole;
            varying vec2 vUv;
            // The normal before the all-fours warp, in the frame of vRestPos.
            varying vec3 vRestNormal;
            // The angle the on-back exam turn gave this vertex (0 where it does not act).
            varying float vTiltA;
            uniform sampler2D uHeadTex;
            uniform sampler2D uNoiseTex;
            uniform float uTexMode;
            uniform vec3 uTexSkinMean;

            uniform vec3 uCamPos;
            // Sitting partly up on her back (the vertex shader's sitUpBend): angle, start, length, neutral line.
            uniform vec4 uSitUp;
            uniform float uPixelSlope;
            uniform vec3 uLeftWristPos, uRightWristPos;
            uniform vec3 uLeftElbowPos, uRightElbowPos;
            uniform vec3 uSkinBase;
            uniform vec3 uSkinShadow;
            uniform vec3 uMucosaBase;
            uniform vec3 uMucosaDeep;
            uniform vec2 uTouchPos;
            uniform vec3 uTouchColor;
            uniform float uTouchIntensity;
            uniform float uStretch;
            uniform float uLightMode;
            uniform float uAllFoursMode;
            uniform mat3 uGroundTurn;
            uniform float uDrapeAlpha;
            uniform float uMaterialType;
            uniform vec3 uHairBase;
            uniform vec3 uHairHighlight;
            uniform vec3 uHairSheen;
            uniform vec3 uEyeBase;
            uniform vec3 uEyeInner;
            uniform vec3 uEyeLimbal;
            uniform float uPubicHair;
            uniform float uAllowPubicHair;
            uniform float uBodyRealism;
            uniform float uSoftShoulders;
            uniform float uBetaSmoothNeckSeam;
            uniform float uBetaSoftHair;
            uniform float uBetaSmoothBodyHole;
            uniform float uSmoothBodyHoleOvalR;
            uniform float uInferiorGlutealReconcile;
            uniform float uArchAlphaPass;
            uniform float uBetaWarmTransitionZone;
            uniform float uBetaRefineInnerLabia;
            uniform float uBetaV2NaturalPelvicFinish;
            uniform float uBetaLifeWarmth;
            uniform float uBetaV3SoftPigmentation;
            uniform float uBetaV3RegionalMaterial;
            uniform float uBetaV3LabialVestibuleBlend;
            uniform float uBetaV3IntricateLabiaFolds;
            uniform float uBetaV3MedialRootContinuity;
            uniform float uIsLabiaArchMesh;
            uniform float uIsGlansMesh;
            uniform vec4 uBetaRealismFlags1; // x=layeredHair, y=hoodMonsUpperBlend, z=eyesAndLashes, w=contactShadows
            uniform vec4 uBetaRealismFlags2; // x=dynamicCreases, y=headTurn, z=leftLegSpread, w=rightLegSpread
            uniform vec4 uBetaRealismPose;   // x=selfSpreadPose, y=leftKneeShift, z=rightKneeShift, w=eyeBlink
            uniform vec4 uBetaRealismFlags3; // x=hoodMonsBlend, y=facialMicro, z=hoodRetract, w=surfaceMicro
            uniform vec4 uBetaV3SheenWetness; // x=innerTissueSheen (0..1), y=effectiveArousalWet (0..1), z=tricklePhaseSec, w=peakWetIntensity (0..1)
            uniform float uBetaV3MucosalPinkness; // v74.0 vulvar mucosal soft rosy-pink refinement (0=exact baseline, 1=max healthy rosy pink)
            uniform vec4 uBetaV4FaceHair;     // v75.0 x=sculptedHair, y=facialStructure, z=eyesAndEyelids, w=proceduralSkin
            uniform vec4 uBetaV5Flags;        // v76.0 x=naturalLayeredBobHair, y=portraitFaceAndOvalMouth
            uniform float uBetaClassicFacePolish; // v80.0 Classic Blossom HD face polish (1=ON, 0=OFF)
            uniform float uRefinedHead;
            uniform float uPortraitDetail;
            uniform float uVulvaExperimental; // Beta Lab "Lifelike tissue" (0 = shipped look)
            uniform vec4 uVulvaRealism2; // x anus detail, y anus centre y, z texture, w hood
            uniform float uVestDetail; // Beta Lab "Vestibule detail"
            uniform vec4 uVulvaRefine; // x seamless, y naturalPubicHair, z refinedShading, w organicVestibule
            uniform float uHoodApexY; // Shared hood apex Y from geometry builder
            uniform vec4 uVaginalCanal;
            uniform vec4 uSpecLight;
            uniform vec3 uSpecLightDir;
            uniform float uHeadOriginal;      // Beta Heads picker: 1 = Original v84 (shading as of 1d9e4d2)
            uniform vec4 uBetaV81Flags;       // v81.0 x=eyelidAndEyeRealism, y=noseAndLipMouth, z=facialContourAndSkin
            uniform vec4 uBetaV82Flags;       // v82.0 x=facialSculptAndNose, y=eyelidEyeIntegration, z=openMouthAndSkin
            uniform vec4 uMeshSurfaceFlags;   // v81.0 anatomical surface isolation: x=head/eyelid, y=torso/breast, z=pelvic/vulva, w=headLandmarks
            uniform vec4 uLeftHeelShadow;     // x=heelX, y=heelY, z=heelClearance, w=calfDirX
            uniform vec4 uRightHeelShadow;    // x=heelX, y=heelY, z=heelClearance, w=calfDirX
            uniform vec4 uLeftCalfShadow;     // x=calfX, y=calfY, z=calfClearance, w=calfDirY
            uniform vec4 uRightCalfShadow;    // x=calfX, y=calfY, z=calfClearance, w=calfDirY
            uniform float uDiagWeightHeatmap; // v57.0 optional diagnostic hip-weight heatmap (0=OFF, 1=ON)
            uniform vec4 uFaceExpr;           // x=faceBrow (-1..1), y=faceWarmth (0..1), z=faceLipSoft (0..1), w=nostrilBreath (0..1)

            float sq(float x) {
                return x * x;
            }

            float mattressZFrag(float y) {
                if (y <= 0.72) return -1.14;
                float yRec = y - 0.72;
                if (y <= 3.00) return -1.14 - 0.16 * yRec - 0.014 * yRec * yRec;
                float zAt3 = -1.14 - 0.16 * 2.28 - 0.014 * 2.28 * 2.28;
                float dy = y - 3.00;
                return zAt3 - 0.06 * dy - 0.39009524 * (1.0 - exp(-0.42 * dy));
            }

            // A raised segment casts a broader, fainter shadow than one on the linen.
            float armShadow(vec2 p, vec3 a, vec3 b, float ra, float rb) {
                vec2 axis = b.xy - a.xy;
                float t = clamp(dot(p - a.xy, axis) / max(dot(axis, axis), 0.0001), 0.0, 1.0);
                vec3 c = mix(a, b, t);
                float radius = mix(ra, rb, t);
                float gap = max(0.0, c.z - radius - mattressZFrag(c.y));
                vec2 delta = (p - c.xy) / (radius + 0.13 + 0.42 * gap);
                return 0.48 * exp(-dot(delta, delta) - 3.8 * gap);
            }

            float hash31(vec3 p) {
                p = fract(p * vec3(0.1031, 0.11369, 0.13787));
                p += dot(p, p.yzx + 19.19);
                return fract((p.x + p.y) * p.z);
            }

            float vnoise3(vec3 p) {
                vec3 i = floor(p);
                vec3 f = fract(p);
                f = f * f * (3.0 - 2.0 * f);
                vec2 uv = (i.xy + vec2(37.0, 17.0) * i.z) + f.xy;
                vec2 rg = texture2D(uNoiseTex, (uv + 0.5) * 0.00390625).rg;
                return mix(rg.x, rg.y, f.z);
            }

            #ifndef SHADER_OPAQUE_NON_SKIN
            // Body micro-grain: two octaves of value noise on rotated, offset lattices. On the plain lattice the sides
            // of the hips lie along its planes and the grain showed there as rows of dots.
            float bodyGrain(vec3 p) {
                vec3 a = mat3(0.80, 0.36, -0.48, -0.60, 0.48, -0.64, 0.0, 0.80, 0.60) * p * 165.0;
                vec3 b = mat3(0.36, -0.80, 0.48, 0.48, 0.60, 0.64, -0.80, 0.0, 0.60) * p * 310.0;
                return vnoise3(a + vec3(3.1, 7.7, 1.3)) * 0.55 + vnoise3(b + vec3(5.9, 2.2, 8.4)) * 0.45;
            }

            // Navel relief, outward height in body bind coordinates (1 unit is about 11 cm), q from its centre: a tall
            // opening under a hooding upper fold, a softer lower rim, a small knot low in the cavity (shifted by d, so
            // it moves against the rim as the view turns) and a few soft creases round it.
            float navelH(vec2 q, vec2 d) {
                vec2 o = q / vec2(0.034, 0.054);
                float ang = atan(o.y, o.x + 1e-4);
                float r = length(o) / (1.0 + 0.10 * sin(2.0 * ang + 0.5) + 0.06 * sin(3.0 * ang + 1.9));
                float e = r * r;
                float up = smoothstep(-0.3, 0.7, o.y);
                float h = -0.020 * smoothstep(mix(1.7, 1.15, up), mix(0.15, 0.7, up), e);
                h += 0.0070 * up * exp(-sq((e - 1.0) / 0.4));
                vec2 k = (q + d) / vec2(0.013, 0.011) + vec2(0.0, 0.9);
                h += 0.006 * exp(-dot(k, k)) * smoothstep(1.0, 0.4, e);
                h -= 0.0014 * pow(abs(sin(ang * 3.0 + 0.7 + 0.5 * sin(ang * 2.0))), 6.0) * exp(-sq((r - 1.45) / 0.35));
                return h;
            }

            // Beta Lab "Vestibule detail": the vestibule floor's own relief, in rest coordinates (1 unit is about 11 cm).
            // x: height; y: redness (capillaries, flushed patches); z: pallor (papilla tops, stretched ridges);
            // w: shade in the gland openings. [full] false returns the height alone, for the slope samples.
            vec4 vestDetail(vec3 p, float stretch, bool full) {
                vec3 w = vec3(vnoise3(p * 24.0 + vec3(1.7, 4.2, 0.3)), vnoise3(p * 24.0 + vec3(8.3, 0.9, 5.1)), 0.0) - 0.5;
                vec3 q = p + w * 0.024;
                // Folds fan out from the opening's rim (1 on the rim), branching and wandering; a finer, less ordered
                // net runs across them. Directions come from the unit vector, so there is no seam round the circle.
                vec2 vestScale = mix(vec2(0.050, 0.128), vec2(0.062, 0.124), step(0.5, uVulvaRefine.w));
                vec2 dn = (q.xy - vec2(0.0, -0.21)) / vestScale;
                float rr = max(length(dn), 1e-3);
                vec2 u = dn / rr;
                float n1 = vnoise3(vec3(u * 3.4, rr * 2.3) + vec3(2.1, 7.3, 0.6));
                float n2 = vnoise3(vec3(u * 7.9, rr * 4.6) + vec3(5.5, 1.2, 3.9));
                float fBase = pow(1.0 - abs(2.0 * n1 - 1.0), 2.2) * 1.1 + pow(1.0 - abs(2.0 * n2 - 1.0), 3.0) * 0.6;
                float fSoft = pow(1.0 - abs(2.0 * n1 - 1.0), 2.0) * 0.90 + pow(1.0 - abs(2.0 * n2 - 1.0), 2.6) * 0.45;
                float f = mix(fBase, fSoft, step(0.5, uVulvaRefine.w));
                f *= smoothstep(0.85, 1.25, rr) * (0.55 + 0.45 * vnoise3(q * 9.0 + vec3(0.4, 6.6, 2.2)));
                float net = 1.0 - abs(2.0 * vnoise3(q * vec3(58.0, 44.0, 58.0) + vec3(3.3, 0.2, 7.1)) - 1.0);
                net = net * net * net * 0.30;
                // Small folds round the urethral opening, crowding in on it.
                vec2 du = (q.xy - vec2(0.0, 0.055)) / vec2(0.030, 0.036);
                float ru = max(length(du), 1e-3);
                float uf = pow(1.0 - abs(2.0 * vnoise3(vec3(du / ru * 2.6, ru * 1.8) + vec3(9.1, 2.8, 4.4)) - 1.0), 3.0) *
                    smoothstep(0.45, 0.9, ru) * (1.0 - smoothstep(1.6, 2.6, ru)) * 0.65;
                // Papillae: small domes, crowded in a band just outside the rim, sparse elsewhere, each its own size.
                vec2 g = q.xy * 118.0;
                vec2 cell = floor(g);
                float hc = hash31(vec3(cell, 4.7));
                vec2 cc = cell + 0.5 + (vec2(hash31(vec3(cell, 1.3)), hash31(vec3(cell, 9.2))) - 0.5) * 0.25;
                float dens = (0.015 + 0.42 * exp(-(rr - 1.35) * (rr - 1.35) * 6.0) * (0.5 + 0.5 * step(dn.y, 0.4))) *
                    smoothstep(0.30, 0.70, vnoise3(q * 21.0 + vec3(4.1, 0.6, 8.8)));
                float pr = 0.22 + 0.16 * hash31(vec3(cell, 6.1));
                float pd = length(g - cc) / pr;
                float pap = step(1.0 - dens, hc) * max(0.0, 1.0 - pd * pd);
                pap = pap * pap * (0.35 + 0.45 * fract(hc * 13.7)) * smoothstep(1.0, 1.15, rr);
                // Gland openings: the greater vestibular glands' ducts low beside the opening, Skene's beside the urethra.
                vec2 bx = vec2(abs(q.x), q.y);
                float gl = exp(-dot(bx - vec2(0.050, -0.300), bx - vec2(0.050, -0.300)) * 32000.0) +
                    0.8 * exp(-dot(bx - vec2(0.015, 0.038), bx - vec2(0.015, 0.038)) * 80000.0);
                float h = (f * (1.0 - 0.45 * stretch) + net + uf) * 0.8 + pap - 0.9 * gl;
                if (!full) return vec4(h, 0.0, 0.0, 0.0);
                float cap = pow(1.0 - abs(2.0 * vnoise3(q * 52.0 + vec3(6.2, 3.1, 0.8)) - 1.0), 14.0) +
                    0.6 * pow(1.0 - abs(2.0 * vnoise3(q * vec3(95.0, 70.0, 95.0) + vec3(1.4, 8.8, 2.6)) - 1.0), 18.0);
                float flush = smoothstep(0.35, 0.85, vnoise3(q * 13.0 + vec3(7.7, 2.4, 1.9)));
                return vec4(h, cap * 0.55 + flush * 0.30 + uf * 0.25 + (1.0 - min(f, 1.0)) * 0.10, pap * 0.8 + f * (0.30 + 0.35 * stretch) + net * 0.6, gl);
            }

            // Procedural multi-scale skin, velvety mucosal & fine labial crease micro-heightfield in true 3D object space.
            // v64.0: Hoisted low-frequency crease warps (w15, w28) + clean mucosa branch skip 14-22 vnoise3 calls/pixel!
            float skinDetailHeightFast(vec3 p, float mucosa, float pigment, float stretch, float w15, float w28) {
                float creaseWave = sin(p.y * 58.0 + w15 + p.x * 22.0);
                float fineLabialStriae = sin(p.y * 132.0 + w28 - abs(p.x) * 46.0);
                float detailBox = mix(
                    step(abs(p.x), 0.9) * step(abs(p.y), 1.3),
                    (1.0 - smoothstep(0.68, 1.08, abs(p.x))) * (1.0 - smoothstep(0.96, 1.36, abs(p.y))),
                    step(0.5, max(uVulvaRefine.x, uVulvaRefine.z))
                );
                float creaseRidges = ((0.5 + 0.5 * creaseWave) * 0.72 + (0.5 + 0.5 * fineLabialStriae) * 0.28) *
                                     (0.24 + 0.76 * pigment) * (1.0 - stretch * 0.38) *
                                     (1.0 - uVulvaRealism2.z * 0.9 * detailBox);
                if (mucosa < 0.01) {
                    float pores = vnoise3(p * 84.0) * 0.42 + vnoise3(p * 178.0) * 0.30;
                    float fineWeave = vnoise3(p * vec3(215.0, 160.0, 215.0)) * 0.14 + vnoise3(p * 330.0) * 0.14;
                    float langerA = 0.5 + 0.5 * sin((p.x * 138.0 + p.y * 86.0) + w28 * 0.85);
                    float langerB = 0.5 + 0.5 * sin((p.x * 116.0 - p.y * 102.0) + w15 * 0.65);
                    float langerGrain = (langerA * 0.55 + langerB * 0.45) * 0.12;
                    return pores + fineWeave + langerGrain + creaseRidges * 0.42;
                }
                if (mucosa > 0.99) {
                    float mucosaRipple = vnoise3(p * 38.0) * 0.30 + vnoise3(p * 96.0) * 0.14;
                    return mucosaRipple + creaseRidges * 0.26;
                }
                float pores = vnoise3(p * 84.0) * 0.42 + vnoise3(p * 178.0) * 0.30;
                float fineWeave = vnoise3(p * vec3(215.0, 160.0, 215.0)) * 0.14 + vnoise3(p * 330.0) * 0.14;
                float langerA = 0.5 + 0.5 * sin((p.x * 138.0 + p.y * 86.0) + w28 * 0.85);
                float langerB = 0.5 + 0.5 * sin((p.x * 116.0 - p.y * 102.0) + w15 * 0.65);
                float langerGrain = (langerA * 0.55 + langerB * 0.45) * 0.12;
                float mucosaRipple = vnoise3(p * 38.0) * 0.30 + vnoise3(p * 96.0) * 0.14;
                return mix(pores + fineWeave + langerGrain + creaseRidges * 0.42, mucosaRipple + creaseRidges * 0.26, mucosa);
            }

            // Beta v3 Option 6: multi-scale domain-warped tangled folds & delicate plicae for inner labia minora.
            // v64.0: Low-frequency warp1 (freq 11.5) is hoisted once per fragment across all 4 finite-difference taps.
            float labiaTangleHeightWarped(vec3 p, vec3 warp1) {
                vec3 asymP = vec3(p.x * 1.14 + 0.37, p.y * 1.06 - 0.19, p.z * 1.10);
                vec3 q = asymP + warp1 * 0.135;
                float ridgeA = 1.0 - abs(sin(q.y * 30.0 + q.x * 42.0 + warp1.z * 3.8));
                float ridgeB = 1.0 - abs(sin(q.y * 23.0 - q.x * 52.0 + warp1.x * 4.4 + 1.25));
                vec3 q2 = q * 1.95 + warp1 * 0.28;
                float plicae = 0.5 + 0.5 * sin(q2.y * 34.0 + q2.x * 26.0 + vnoise3(q2 * 14.0) * 4.2);
                float lobules = vnoise3(q * 36.0 + vec3(2.1, -1.4, 0.8));
                float microCrepe = vnoise3(q * 74.0 + vec3(-1.3, 3.2, -0.9));
                float primary = pow(clamp(ridgeA * 0.54 + ridgeB * 0.46, 0.0, 1.0), 1.35);
                return primary * 0.54 + plicae * 0.24 + lobules * 0.14 + microCrepe * 0.08;
            }
            #endif

            // Where the camera is as seen from point p's unbent frame. Sitting up, the vertex shader bends where she
            // is drawn (sitUpBend) while she is shaded unbent, so the view turns back by the bend's turn there: her
            // view vector and her distance from the camera stay true.
            vec3 sitUpEye(vec3 p) {
                float s = p.y - uSitUp.y;
                if (uSitUp.x <= 0.0 || s <= 0.0) return uCamPos;
                float sa = min(s, uSitUp.z);
                float phi = uSitUp.x * sa / uSitUp.z;
                float e = s - sa;
                float h = p.z - uSitUp.w;
                float c = cos(phi);
                float sn = sin(phi);
                float hf = 0.5 * phi;
                float sincPhi = phi > 1e-4 ? sn / phi : 1.0;
                float sincHf = hf > 1e-4 ? sin(hf) / hf : 1.0;
                vec3 q = vec3(p.x, uSitUp.y + sa * sincPhi - h * sn + e * c, uSitUp.w + sa * sin(hf) * sincHf + h * c + e * sn);
                vec3 d = uCamPos - q;
                return p + vec3(d.x, c * d.y + sn * d.z, -sn * d.y + c * d.z);
            }

            void main() {
                vec3 N = normalize(vNormal);
                if (!gl_FrontFacing) {
                    N = -N;
                }
                vec3 sitEye = sitUpEye(vWorldPos);
                vec3 V = normalize(sitEye - vWorldPos);

                // Shared Studio 3-Point Lighting Rig (pre-normalized unit vectors save 4 inversqrt/fragment)
                // On all fours the rig is fixed to the table; a free pose's ground turns it (uGroundTurn, identity on all fours).
                vec3 LkeyExam = (uAllFoursMode > 0.5) ? uGroundTurn * vec3(0.259161, -0.777482, 0.573356) : vec3(-0.339983, 0.539973, 0.769962);
                vec3 LkeySide = (uAllFoursMode > 0.5) ? uGroundTurn * vec3(0.758098, -0.458860, -0.463847) : vec3(-0.761639, 0.340733, 0.551186);
                vec3 Lkey = normalize(mix(LkeyExam, LkeySide, uLightMode));
                vec3 Lfill = (uAllFoursMode > 0.5) ? uGroundTurn * vec3(-0.319801, -0.299814, -0.899441) : vec3(0.626167, -0.222188, 0.747360);
                vec3 Lrim = (uAllFoursMode > 0.5) ? uGroundTurn * vec3(-0.350823, 0.621458, -0.701646) : vec3(0.428571, 0.285714, -0.857143);
                // The on-back exam angle (or the all-fours placement on her back) turns the vulva and canal toward her
                // feet. The rig turns with them by the same angle, so they keep the light they were shaded for;
                // otherwise the lower lips face away from the key and its red terminator band lies across them as dark
                // purple patches.
                if (abs(vTiltA) > 0.0001) {
                    mat2 tiltR = mat2(cos(vTiltA), sin(vTiltA), -sin(vTiltA), cos(vTiltA));
                    Lkey.yz = tiltR * Lkey.yz;
                    Lfill.yz = tiltR * Lfill.yz;
                    Lrim.yz = tiltR * Lrim.yz;
                }

                #ifndef SHADER_OPAQUE_SKIN
                        if (uMaterialType > 10.5 && uMaterialType < 11.5) {
                    // Vibrator, dildo, penis or tampon. vMat: x round, y along (0 tip), z the tampon's blood or, on the
                    // others, her wetness (0..1); w zone: 0 silicone, 1 trim, 2 cotton, 3 string, 4 the dildo's glans,
                    // 5 its scrotum; the penis 6 shaft skin, 7 glans, 8 scrotum, 9 the inner skin behind the glans.
                    vec3 Nt = dot(N, V) < 0.0 ? -N : N;
                    vec3 albT2 = vec3(0.0);
                    float zt = vMat.w;
                    float wetT = (zt > 1.5 && zt < 3.5) ? 0.0 : clamp(vMat.z, 0.0, 1.0);
                    float angT = vMat.x * 6.2832;
                    vec3 rqT = vec3(cos(angT), sin(angT), vMat.y * 6.25);
                    if (zt > 5.5) {
                        // A real, circumcised penis in fair (Caucasian) skin: a light, pinkish-beige shaft, a little deeper
                        // toward the root, rosier underneath, with fine pores and mottling and blue veins showing through; a
                        // pink-rose glans, deeper at the rim; the pinker inner skin between it and the scar; a pinkish-tan,
                        // wrinkled scrotum.
                        float sP = vMat.y * 1.25;
                        float motP = vnoise3(rqT * 2.4 + zt) * 0.6 + vnoise3(rqT * 8.0 + 3.1) * 0.4;
                        float poreP = vnoise3(rqT * 55.0 + 7.7);
                        vec3 albP = mix(vec3(0.98, 0.71, 0.58), vec3(0.92, 0.62, 0.50), smoothstep(0.35, 1.15, sP));
                        albP = mix(albP, albP * vec3(1.02, 0.88, 0.88), smoothstep(0.2, -0.9, sin(angT)) * 0.55);
                        float vP = 0.0;
                        for (int k = 0; k < 3; k++) {
                            float pathP = k == 0 ? 1.5708 + 0.20 * sin(sP * 3.7) : (k == 1 ? 0.30 + 0.22 * sin(sP * 4.3 + 0.5) : 2.80 + 0.24 * sin(sP * 3.9 + 1.7));
                            float dP = abs(mod(angT - pathP + 3.1416, 6.2832) - 3.1416);
                            vP = max(vP, exp(-dP * dP / 0.012) * smoothstep(0.32, 0.42, sP) * (1.0 - smoothstep(1.06, 1.17, sP)));
                        }
                        albP = mix(albP, albP * vec3(0.74, 0.80, 1.08), vP * 0.55);
                        if (zt > 8.5) {
                            albP = vec3(0.96, 0.62, 0.56);
                        } else if (zt > 7.5) {
                            float wrP = vnoise3(vec3(vMat.x * 46.0, vMat.y * 14.0, 5.1)) * 0.65 + vnoise3(vec3(vMat.x * 110.0, vMat.y * 30.0, 2.7)) * 0.35;
                            albP = vec3(0.88, 0.60, 0.49) * (0.80 + 0.28 * wrP);
                            albP *= 1.0 - 0.35 * smoothstep(0.80, 0.92, vnoise3(vec3(vMat.x * 70.0, vMat.y * 9.0, 4.4)));
                            // Sparse little hairs: each from its follicle, short, fine and a little curved, lying mostly
                            // downward, some straying; fading out where they would be finer than a pixel.
                            float psP = uPixelSlope / max(gl_FragCoord.w, 0.0001);
                            float fadeH = 1.0 - smoothstep(0.0016, 0.0042, psP);
                            if (fadeH > 0.01) {
                                vec2 gH = vec2(vMat.x * 64.0, vMat.y * 21.0);
                                vec2 cH = floor(gH);
                                float hairH = 0.0;
                                float rootH = 0.0;
                                for (int k = 0; k < 9; k++) {
                                    vec2 cc = cH + vec2(mod(float(k), 3.0) - 1.0, floor(float(k) / 3.0) - 1.0);
                                    vec3 hc = vec3(mod(cc.x, 64.0), cc.y, 41.0);
                                    float h0 = hash31(hc);
                                    if (h0 > 0.58) continue;
                                    vec2 p0 = cc + vec2(hash31(hc + vec3(3.1, 0.0, 0.0)), hash31(hc + vec3(0.0, 5.7, 0.0)));
                                    float aH = -1.5708 + (hash31(hc + vec3(0.0, 0.0, 7.3)) - 0.5) * 2.4;
                                    vec2 dH = vec2(cos(aH), sin(aH));
                                    float lenH = 0.9 + 0.9 * hash31(hc + vec3(2.2, 4.4, 0.0));
                                    vec2 rel = gH - p0;
                                    float tH = clamp(dot(rel, dH) / lenH, 0.0, 1.0);
                                    // Curling a little to one side along its length.
                                    vec2 nH = vec2(-dH.y, dH.x);
                                    float bend = (hash31(hc + vec3(9.0, 1.0, 2.0)) - 0.5) * 0.7 * tH * tH * lenH;
                                    vec2 off = rel - dH * (tH * lenH) - nH * bend;
                                    float wH = 0.055 * (1.0 - 0.6 * tH);
                                    hairH = max(hairH, (1.0 - smoothstep(wH * 0.4, wH, length(off))) * (0.65 + 0.35 * h0 / 0.58));
                                    rootH = max(rootH, 1.0 - smoothstep(0.05, 0.11, length(gH - p0)));
                                }
                                albP = mix(albP, albP * 0.82, rootH * 0.5 * fadeH);
                                albP = mix(albP, vec3(0.22, 0.15, 0.11), hairH * 0.85 * fadeH);
                            }
                        } else if (zt > 6.5) {
                            albP = mix(vec3(0.90, 0.52, 0.53), vec3(0.78, 0.40, 0.44), smoothstep(0.12, 0.20, vMat.y));
                        }
                        albP *= (0.92 + 0.14 * motP) * (0.97 + 0.05 * poreP);
                        // Hair at the root, over the last few centimetres and the base.
                        float hairP = 0.0;
                        vec3 wP = vec3(0.46, 0.22, 0.13);
                        vec3 difP = clamp((vec3(dot(Nt, Lkey)) + wP) / (1.0 + wP), 0.0, 1.0) * 0.80 +
                                    clamp((vec3(dot(Nt, Lfill)) + wP) / (1.0 + wP), 0.0, 1.0) * 0.28 + 0.15;
                        float glP = (zt > 6.5 && zt < 7.5) ? 1.0 : (zt > 8.5 ? 0.5 : 0.0);
                        float rimP = 1.0 - clamp(dot(Nt, V), 0.0, 1.0);
                        float spP = pow(max(dot(Nt, normalize(Lkey + V)), 0.0), mix(22.0, 70.0, glP)) * mix(0.13, 0.36, glP) * (1.0 - hairP) +
                                    pow(rimP, 4.0) * 0.06;
                        // Light glowing through the skin on the shadowed side, as through hers.
                        vec3 sssP = albP * vec3(0.22, 0.07, 0.04) * (1.0 - max(dot(Nt, Lkey), 0.0));
                        albT2 = albP * difP + sssP + vec3(spP) + vec3(0.12, 0.04, 0.03) * rimP * rimP;
                    }
                    bool glossT = zt < 1.5 || zt > 3.5;
                    vec3 albT = zt > 4.5 ? vec3(0.50, 0.15, 0.35) : zt > 3.5 ? vec3(0.70, 0.27, 0.52) :
                        (zt < 0.5 ? vec3(0.55, 0.17, 0.38) : (zt < 1.5 ? vec3(0.80, 0.78, 0.84) : vec3(0.92, 0.91, 0.88)));
                    if (zt > 4.5) {
                        // Scrotum: fine wrinkles running round it, a little darker in their folds.
                        float wr = vnoise3(vec3(vMat.x * 46.0, vMat.y * 14.0, 5.1)) * 0.65 + vnoise3(vec3(vMat.x * 110.0, vMat.y * 30.0, 2.7)) * 0.35;
                        albT *= 0.86 + 0.22 * wr;
                    }
                    if (!glossT) {
                        // Cotton: fine fibre streaks and soft blotches; the string a little greyer.
                        float fib = vnoise3(vec3(vMat.x * 60.0, vMat.y * 220.0, zt)) * 0.6 + vnoise3(vec3(vMat.x * 150.0, vMat.y * 30.0, 1.7)) * 0.4;
                        albT *= (zt > 2.5 ? 0.90 : 0.95) + 0.08 * fib;
                        if (zt < 2.5) {
                            // Blood soaked in from the tip back, a ragged edge with a paler fringe.
                            float cov = clamp(vMat.z, 0.0, 1.0) * 0.9;
                            float edgeN = vMat.y + 0.18 * (vnoise3(vec3(vMat.x * 9.0, vMat.y * 7.0, 3.3)) - 0.5);
                            float soak = (1.0 - smoothstep(cov - 0.06, cov + 0.04, edgeN)) * smoothstep(0.0, 0.05, vMat.z);
                            float fringe = (1.0 - smoothstep(cov, cov + 0.12, edgeN)) * smoothstep(0.0, 0.05, vMat.z) * (1.0 - soak);
                            albT = mix(albT, albT * vec3(1.0, 0.78, 0.78), fringe * 0.7);
                            albT = mix(albT, mix(vec3(0.38, 0.03, 0.05), vec3(0.60, 0.09, 0.09), fib), soak * 0.92);
                        }
                    }
                    float difT = max(dot(Nt, Lkey), 0.0) * 0.78 + max(dot(Nt, Lfill), 0.0) * 0.30 + 0.24;
                    float specT = glossT
                        ? pow(max(dot(Nt, normalize(Lkey + V)), 0.0), zt > 0.5 && zt < 1.5 ? 90.0 : 46.0) * (zt > 0.5 && zt < 1.5 ? 0.55 : 0.30) +
                          pow(1.0 - clamp(dot(Nt, V), 0.0, 1.0), 4.0) * 0.12
                        : pow(1.0 - clamp(dot(Nt, V), 0.0, 1.0), 3.0) * 0.10;
                    vec3 colT = zt > 5.5 ? albT2 : albT * difT + vec3(specT);
                    if (wetT > 0.01) {
                        // Her wetness on it: a clear, slightly cloudy, slippery coat, patchy while it is first gathering and
                        // whole when soaked, with thicker streaks and strands drawn along it and sharp wet highlights.
                        float patchW = vnoise3(rqT * 3.0 + 9.1) * 0.6 + vnoise3(rqT * 9.0 + 2.3) * 0.4;
                        float coverW = wetT * smoothstep(0.0, 0.35, patchW + wetT - 0.55);
                        float streakW = smoothstep(0.62, 0.86, vnoise3(vec3(rqT.xy * 11.0, vMat.y * 3.5))) * coverW;
                        vec3 Hw = normalize(Lkey + V);
                        float specW = pow(max(dot(Nt, Hw), 0.0), 180.0) * 1.5 + pow(max(dot(Nt, normalize(Lfill + V)), 0.0), 90.0) * 0.40 +
                                      pow(1.0 - clamp(dot(Nt, V), 0.0, 1.0), 3.0) * 0.16;
                        colT = mix(colT, colT * 0.90 + vec3(0.06, 0.06, 0.055), coverW * 0.55);
                        colT += vec3(0.10, 0.10, 0.095) * streakW;
                        colT += vec3(specW) * (coverW * (0.7 + 0.6 * streakW));
                    }
                    gl_FragColor = vec4(pow(clamp((colT / (colT + vec3(0.72))) * 1.30, 0.0, 1.0), vec3(1.01)), 1.0);
                    return;
                }

        """

        private const val FRAGMENT_SHADER_PART_1A2 = """
                // -----------------------------------------------------------------
                // PASS K: CLEAR POLYCARBONATE SPECULUM (+ LED LIGHT MODULE)
                // -----------------------------------------------------------------
                if (uMaterialType > 12.5) {
                    // Semen: thick, pearly, faintly grey-yellow white; milkier where it lies thick (vMat.z), thin and
                    // clear at its edges, with sharp wet highlights and a soft glow where light passes through it.
                    vec3 Nc = dot(N, V) < 0.0 ? -N : N;
                    float ndvC = clamp(dot(Nc, V), 0.0, 1.0);
                    float thickC = clamp(vMat.z, 0.0, 1.0);
                    float specC = pow(max(dot(Nc, normalize(Lkey + V)), 0.0), 150.0) * 1.6 +
                                  pow(max(dot(Nc, normalize(Lfill + V)), 0.0), 70.0) * 0.45 +
                                  pow(max(dot(Nc, normalize(Lkey + V)), 0.0), 18.0) * 0.10;
                    float mottle = vnoise3(vRestPos * 140.0);
                    vec3 baseC = mix(vec3(0.80, 0.80, 0.76), vec3(0.93, 0.92, 0.87), thickC) * (0.94 + 0.10 * mottle);
                    float wrapC = clamp((dot(Nc, Lkey) + 0.45) / 1.45, 0.0, 1.0);
                    vec3 colC = baseC * (0.42 + 0.58 * wrapC) + vec3(1.0, 0.97, 0.93) * 0.10 * thickC * (1.0 - wrapC) + vec3(specC);
                    float alphaC = clamp(0.20 + 0.60 * thickC * thickC + 0.24 * pow(1.0 - ndvC, 3.0) + specC * 0.55, 0.0, 0.9) *
                        smoothstep(0.0, 0.12, thickC + 0.04);
                    gl_FragColor = vec4(pow(clamp((colC / (colC + vec3(0.72))) * 1.30, 0.0, 1.0), vec3(1.01)), alphaC);
                    return;
                }
                if (uMaterialType > 11.5) {
                    // Urine: pale yellow clear liquid, glinting; the stream (w 0) fuller, the puddle (w 1) a thin film.
                    vec3 Nu = dot(N, V) < 0.0 ? -N : N;
                    float ndvU = clamp(dot(Nu, V), 0.0, 1.0);
                    float fresU = 0.04 + 0.96 * pow(1.0 - ndvU, 5.0);
                    float specU = pow(max(dot(Nu, normalize(Lkey + V)), 0.0), 120.0) * 1.3 +
                                  pow(max(dot(Nu, normalize(Lfill + V)), 0.0), 60.0) * 0.35;
                    float puddleU = step(0.5, vMat.w);
                    // Well hydrated: barely tinted pale straw, mostly clear, its edges and glints doing the work.
                    vec3 colU = vec3(0.97, 0.94, 0.74) * (0.66 + 0.40 * max(dot(Nu, Lkey), 0.0)) + vec3(specU);
                    float alphaU = clamp(mix(0.22 + 0.46 * fresU, 0.20 * (1.0 - smoothstep(0.75, 1.0, vMat.y)), puddleU) + specU * 0.6, 0.0, 0.85);
                    gl_FragColor = vec4(pow(clamp((colU / (colU + vec3(0.72))) * 1.30, 0.0, 1.0), vec3(1.01)), alphaU);
                    return;
                }
                if (uMaterialType > 9.5) {
                    vec3 Ns = dot(N, V) < 0.0 ? -N : N;
                    float ndv = clamp(dot(Ns, V), 0.0, 1.0);
                    float fres = 0.04 + 0.96 * pow(1.0 - ndv, 5.0);
                    float edgeS = pow(1.0 - ndv, 2.2);
                    float specS = pow(max(dot(Ns, normalize(Lkey + V)), 0.0), 180.0) * 1.4 +
                                  pow(max(dot(Ns, normalize(Lfill + V)), 0.0), 90.0) * 0.35;
                    float lightOn = clamp(uSpecLight.w, 0.0, 1.0);
                    vec3 colS = vec3(0.80, 0.88, 0.95) * (0.45 + 0.55 * edgeS) + vec3(1.0) * specS;
                    // Clear plastic: faint face-on, only a little milkier edge-on, so stacked blade walls stay see-through.
                    float alphaS = clamp(0.015 + 0.20 * fres + 0.08 * edgeS + specS * 0.6, 0.0, 0.55);
                    if (vMat.w > 10.5) {
                        // LED module: grey housing, glowing warm white when on
                        colS = mix(vec3(0.42, 0.45, 0.50) * (0.5 + 0.5 * edgeS) + vec3(specS), vec3(1.25, 1.22, 1.12), lightOn);
                        alphaS = mix(0.80, 1.0, lightOn);
                    } else {
                        // Light piped through the clear plastic: edges glow, brightest near the module
                        float pipe = lightOn * (1.0 - 0.6 * clamp(vMat.y, 0.0, 1.0));
                        colS += vec3(0.92, 0.96, 1.0) * pipe * (0.06 + 0.40 * edgeS);
                        alphaS = clamp(alphaS + pipe * 0.05 * edgeS, 0.0, 0.60);
                    }
                    vec3 mappedS = pow(clamp((colS / (colS + vec3(0.72))) * 1.30, 0.0, 1.0), vec3(1.01));
                    gl_FragColor = vec4(mappedS, alphaS);
                    return;
                }

                // -----------------------------------------------------------------
                // PASS J: FITTED 3D LINGERIE BRA (ROSE-BURGUNDY SATIN & LACE TRIM)
                // -----------------------------------------------------------------
                if (uMaterialType > 8.5) {
                    float bU = clamp(vMat.x, 0.0, 1.0);
                    float bV = clamp(vMat.y, 0.0, 1.0);
                    float bAo = clamp(vMat.z, 0.45, 1.0);
                    float bPart = vMat.w; // 0=cup, 1=center gore + bow, 2=band/wings, 3=straps

                    // Fine woven microfiber twill micro-grain
                    float weaveA = sin(bU * 185.0 + bV * 140.0) * 0.5 + 0.5;
                    float weaveB = sin(bU * 140.0 - bV * 195.0) * 0.5 + 0.5;
                    float twill = (weaveA * 0.55 + weaveB * 0.45 - 0.5) * 0.045;

                    // Rich dusty-wine / deep rose-burgundy lingerie satin palette
                    vec3 satinDeep = vec3(0.32, 0.085, 0.135);
                    vec3 satinMid = vec3(0.46, 0.135, 0.205);
                    vec3 satinGlow = vec3(0.66, 0.26, 0.34);
                    vec3 braAlbedo = mix(satinDeep, satinMid, 0.55 + 0.30 * bV) + vec3(twill);
                    float sheenGain = 0.40;
                    float specExp = 34.0;
                    vec3 Nbra = N;

                    vec3 tanBra = normalize(cross(N, abs(N.y) < 0.90 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0)));
                    vec3 bitanBra = normalize(cross(N, tanBra));

                    if (bPart < 0.5) {
                        // Molded cup: subtle underwire piping along bV < 0.085 + scalloped floral lace neckline at bV > 0.84
                        float underPiping = 1.0 - smoothstep(0.03, 0.095, bV);
                        braAlbedo = mix(braAlbedo, satinDeep * 0.78, underPiping * 0.52);

                        // Delicate curved dart seam through lower cup for authentic tailored tailoring
                        float seamDist = abs(bU - 0.46);
                        float seamLine = (1.0 - smoothstep(0.008, 0.022, seamDist)) * (1.0 - smoothstep(0.42, 0.64, bV));
                        braAlbedo *= (1.0 - seamLine * 0.14);

                        float laceBand = smoothstep(0.82, 0.87, bV);
                        if (laceBand > 0.001) {
                            float scallop = 0.5 + 0.5 * sin(bU * 56.54867); // 9 scallops per cup neckline
                            float laceMesh = (sin(bU * 150.0) * sin(bV * 130.0)) * 0.5 + 0.5;
                            float floral = smoothstep(0.32, 0.82, scallop * 0.65 + laceMesh * 0.35);
                            vec3 laceCol = mix(satinDeep * 0.72, satinGlow * 0.92, floral);
                            braAlbedo = mix(braAlbedo, laceCol, laceBand * 0.78);
                            sheenGain = mix(sheenGain, 0.22, laceBand);
                            specExp = mix(specExp, 20.0, laceBand);
                            Nbra = normalize(N + tanBra * ((floral - 0.5) * 0.16 * laceBand));
                        }
                    } else if (bPart < 1.5) {
                        // Center gore & subtle satin bow highlight at top-center
                        float bowDist = length(vec2((bU - 0.5) / 0.24, (bV - 0.78) / 0.18));
                        float bowMask = 1.0 - smoothstep(0.45, 1.0, bowDist);
                        braAlbedo = mix(satinDeep * 0.90, satinGlow * 0.96, bowMask * 0.62);
                        sheenGain = mix(0.36, 0.62, bowMask);
                        specExp = mix(30.0, 52.0, bowMask);
                    } else if (bPart < 2.5) {
                        // Underbust elastic band & wings: fine horizontal micro-ribbed elastic + picot edge trim
                        float rib = sin(bV * 44.0) * 0.5 + 0.5;
                        float edgeTrim = (1.0 - smoothstep(0.02, 0.12, bV)) + smoothstep(0.88, 0.98, bV);
                        braAlbedo = mix(satinDeep * 0.92, satinMid * 0.94, 0.45 + 0.25 * rib);
                        braAlbedo = mix(braAlbedo, satinDeep * 0.74, clamp(edgeTrim, 0.0, 1.0) * 0.38);
                        sheenGain = 0.26;
                        specExp = 24.0;
                        Nbra = normalize(N + bitanBra * ((rib - 0.5) * 0.10));
                    } else {
                        // Shoulder straps: smooth ribbed satin-elastic + warm brushed-gold ring at front join
                        float edgeRail = smoothstep(0.72, 0.96, abs(bU * 2.0 - 1.0));
                        braAlbedo = mix(satinMid * 0.92, satinDeep * 0.76, edgeRail * 0.45);
                        sheenGain = 0.34;
                        specExp = 32.0;
                        // Subtle brushed rose-gold hardware ring right above cup attachment (bV ~ 0.055)
                        float ringBand = 1.0 - smoothstep(0.010, 0.026, abs(bV - 0.055));
                        float ringCut = 1.0 - smoothstep(0.20, 0.38, abs(bU - 0.5));
                        float ringMask = ringBand * (1.0 - ringCut * 0.55);
                        if (ringMask > 0.01) {
                            vec3 roseGold = vec3(0.86, 0.68, 0.54);
                            braAlbedo = mix(braAlbedo, roseGold, ringMask * 0.92);
                            sheenGain = mix(sheenGain, 0.95, ringMask);
                            specExp = mix(specExp, 96.0, ringMask);
                        }
                    }

                    float dKeyB = clamp((dot(Nbra, Lkey) + 0.28) / 1.28, 0.0, 1.0);
                    float dFillB = clamp((dot(Nbra, Lfill) + 0.30) / 1.30, 0.0, 1.0);
                    float dRimB = clamp((dot(Nbra, Lrim) + 0.20) / 1.20, 0.0, 1.0);
                    vec3 HkeyB = normalize(Lkey + V);
                    vec3 HfillB = normalize(Lfill + V);
                    float satSpec = pow(max(dot(Nbra, HkeyB), 0.0), specExp) * sheenGain +
                                    pow(max(dot(Nbra, HfillB), 0.0), specExp * 0.7) * (sheenGain * 0.35);
                    float velvetGrazing = pow(clamp(1.0 - max(dot(Nbra, V), 0.0), 0.0, 1.0), 2.3) * 0.26;

                    vec3 braLit = braAlbedo * (0.28 + dKeyB * 0.68 + dFillB * 0.26 + dRimB * 0.10) * bAo +
                                  mix(satinGlow, vec3(0.98, 0.86, 0.88), 0.38) * (satSpec + velvetGrazing) * bAo;
                    vec3 braMapped = pow(clamp((braLit / (braLit + vec3(0.76))) * 1.26, 0.0, 1.0), vec3(1.01));
                    gl_FragColor = vec4(braMapped, 1.0);
                    return;
                }

                // -----------------------------------------------------------------
                // PASS I: 3D CONTOURED BUTT PLUG (SILICONE & FACETED CRYSTAL GEM)
                // -----------------------------------------------------------------
                if (uMaterialType > 7.5) {
                    float cU = vMat.x;
                    float cV = clamp(vMat.y, 0.0, 1.0);
                    float cAo = clamp(vMat.z, 0.45, 1.0);
                    float cZone = vMat.w; // 4=satin plum-onyx silicone body, 5=faceted crystal gem base

                    vec3 weaveAxis = normalize(cross(N, abs(N.y) < 0.92 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0)));
                    vec3 plugAlbedo;
                    float sheenGain;
                    float specExp;
                    vec3 Nplug = N;
                    if (cZone > 4.5) {
                        // Faceted ruby-rose crystal gemstone base with prismatic facet sparkle
                        float facetWave = abs(sin(cU * 37.69911));
                        float facetFlash = pow(facetWave, 3.0) * (1.0 - smoothstep(0.92, 1.0, cV));
                        plugAlbedo = mix(vec3(0.46, 0.05, 0.14), vec3(0.96, 0.42, 0.58), facetFlash * 0.72 + 0.18 * (1.0 - cV));
                        sheenGain = 0.92;
                        specExp = 112.0;
                        Nplug = normalize(N + weaveAxis * ((facetWave - 0.5) * 0.22));
                    } else {
                        // Smooth body-safe deep plum-onyx satin silicone with lubricated neck sheen
                        float lubeZone = 1.0 - smoothstep(0.28, 0.72, cV);
                        plugAlbedo = mix(vec3(0.085, 0.042, 0.068), vec3(0.145, 0.072, 0.112), cV * 0.75);
                        sheenGain = mix(0.42, 0.72, lubeZone);
                        specExp = mix(46.0, 88.0, lubeZone);
                    }

                    float dKeyP = clamp((dot(Nplug, Lkey) + 0.24) / 1.24, 0.0, 1.0);
                    float dFillP = clamp((dot(Nplug, Lfill) + 0.26) / 1.26, 0.0, 1.0);
                    vec3 HkeyP = normalize(Lkey + V);
                    float satSpec = pow(max(dot(Nplug, HkeyP), 0.0), specExp) * sheenGain;
                    float rimSpec = pow(clamp(1.0 - max(dot(Nplug, V), 0.0), 0.0, 1.0), 2.5) * 0.22;

                    vec3 plugLit = plugAlbedo * (0.28 + dKeyP * 0.68 + dFillP * 0.24) * cAo +
                                   mix(plugAlbedo * 1.45, vec3(0.96, 0.80, 0.86), 0.45) * (satSpec + rimSpec) * cAo;
                    vec3 plugMapped = pow(clamp((plugLit / (plugLit + vec3(0.74))) * 1.28, 0.0, 1.0), vec3(1.01));
                    gl_FragColor = vec4(plugMapped, 1.0);
                    return;
                }

                // -----------------------------------------------------------------
                // PASS H (v75.0): 3D INTERNAL MOUTH — DARK ORAL VAULT, SCULPTED
                //                 UPPER/LOWER TEETH & GUMLINES, AND MOIST 3D TONGUE
                // -----------------------------------------------------------------
                if (uMaterialType > 6.5) {
                    float mU = clamp(vMat.x, 0.0, 1.0);
                    float mV = clamp(vMat.y, 0.0, 1.0);
                    float mAo = clamp(vMat.z, 0.08, 1.0);
                    float mPart = vMat.w; // 0=oral vault, 1=teeth & gums, 2=moist tongue

                    vec3 HkeyM = normalize(Lkey + V);
                    vec3 HfillM = normalize(Lfill + V);
                    float dKeyM = clamp((dot(N, Lkey) + 0.28) / 1.28, 0.0, 1.0);
                    float dFillM = clamp((dot(N, Lfill) + 0.28) / 1.28, 0.0, 1.0);

                    if (mPart < 0.5) {
                        // Deep recessed warm dark burgundy oral vault (v83 eliminates harsh #000000 pitch-black cutout!)
                        float v83V = uBetaV82Flags.w;
                        vec3 vaultCol = mix(vec3(0.145, 0.036, 0.044) * mix(0.60, 1.08, mAo), vec3(0.20, 0.056, 0.064), v83V);
                        float vaultWet = pow(max(dot(N, HkeyM), 0.0), 42.0) * 0.045 * mAo;
                        float vaultAoLit = mix(mAo, mix(0.52, 0.94, mAo), v83V);
                        vec3 vaultLit = vaultCol * (0.34 + dKeyM * 0.52 + dFillM * 0.16) * vaultAoLit + vec3(0.95, 0.85, 0.85) * vaultWet;
                        vec3 vaultMap = pow(clamp((vaultLit / (vaultLit + vec3(0.76))) * 1.32, 0.0, 1.0), vec3(1.01));
                        gl_FragColor = vec4(vaultMap, 1.0);
                        return;
                    } else if (mPart < 1.5) {
                        // Sculpted upper & lower dental arches (mU = 0 gumline -> 1 incisal edge, mV = interdental groove)
                        float v82M = max(uBetaV82Flags.z, uBetaV82Flags.w);
                        float v83D = uBetaV82Flags.w;
                        float toothMask = smoothstep(0.18, 0.34, mU);
                        float gumEdgeCrease = exp(-sq((mU - 0.26) / 0.055)) * 0.22;
                        float enamelGrain = vnoise3(vRestPos * vec3(185.0, 62.0, 120.0));
                        vec3 gumColor = vec3(0.76, 0.35, 0.39) * mix(0.88, 1.06, enamelGrain);
                        vec3 enamelNeck = mix(mix(vec3(0.92, 0.87, 0.79), vec3(0.88, 0.84, 0.79), v82M), vec3(0.91, 0.88, 0.835), v83D);
                        vec3 enamelBody = mix(mix(vec3(0.96, 0.93, 0.875), vec3(0.92, 0.89, 0.85), v82M), vec3(0.95, 0.925, 0.89), v83D);
                        vec3 enamelTip = mix(mix(vec3(0.90, 0.90, 0.885), vec3(0.89, 0.88, 0.86), v82M), vec3(0.92, 0.91, 0.895), v83D); // subtle translucent incisal edge
                        vec3 toothCol = mix(enamelNeck, enamelBody, smoothstep(0.24, 0.62, mU));
                        toothCol = mix(toothCol, enamelTip, smoothstep(0.78, 1.0, mU) * 0.45);
                        // Interdental vertical separation shadows + v82/v83 soft upper-lip overhang shadow near gum root
                        // v83 keeps interdental shading subtle (0.82) so teeth read porcelain-smooth & feminine rather than dark-ribbed!
                        float interdentalAo = mix(1.0, mix(0.56, mix(0.62, 0.82, v83D), v82M), mV * toothMask);
                        float lipOverhangShade = mix(1.0, mix(mix(0.74, 0.84, v83D), 1.0, smoothstep(0.0, mix(0.52, 0.42, v83D), mU)), v82M);
                        vec3 dentalAlbedo = mix(gumColor, toothCol, toothMask) * (1.0 - gumEdgeCrease) * interdentalAo * lipOverhangShade;
                        float wetSpec1 = pow(max(dot(N, HkeyM), 0.0), mix(64.0, 156.0, toothMask)) * mix(0.22, mix(0.52, 0.44, v82M), toothMask);
                        float wetSpec2 = pow(max(dot(N, HfillM), 0.0), 72.0) * 0.14;
                        vec3 dentalLit = dentalAlbedo * (0.28 + dKeyM * 0.72 + dFillM * 0.22) * mAo +
                                         vec3(1.0, 0.98, 0.96) * (wetSpec1 + wetSpec2) * mAo;
                        vec3 dentalMap = pow(clamp((dentalLit / (dentalLit + vec3(0.74))) * 1.30, 0.0, 1.0), vec3(1.01));
                        gl_FragColor = vec4(dentalMap, 1.0);
                        return;
                    } else {
                        // Sculpted moist 3D convex pink tongue with delicate lingual papillae grain & warm wet sheen
                        float v82M = max(uBetaV82Flags.z, uBetaV82Flags.w);
                        float v83T = uBetaV82Flags.w;
                        float pap = vnoise3(vRestPos * 145.0) * 0.62 + vnoise3(vRestPos * 260.0) * 0.38;
                        float sulcusCenter = 1.0 - smoothstep(0.0, 0.22, abs(mU - 0.5) * 2.0);
                        vec3 tDark = mix(mix(vec3(0.74, 0.31, 0.36), vec3(0.79, 0.41, 0.45), v82M), vec3(0.74, 0.34, 0.38), v83T);
                        vec3 tLight = mix(mix(vec3(0.84, 0.44, 0.47), vec3(0.88, 0.52, 0.54), v82M), vec3(0.84, 0.46, 0.49), v83T);
                        vec3 tongueCol = mix(tDark, tLight, smoothstep(0.18, 0.84, mV) * mix(0.42, 0.54, v82M));
                        tongueCol *= mix(0.90, 1.08, pap) * (1.0 - sulcusCenter * mix(0.18, 0.15, v82M));
                        float tSpec1 = pow(max(dot(N, HkeyM), 0.0), mix(86.0, 74.0, v82M)) * mix(0.36, 0.26, v82M);
                        float tSpec2 = pow(max(dot(N, HfillM), 0.0), 42.0) * 0.11;
                        float tFres = pow(clamp(1.0 - max(dot(N, V), 0.0), 0.0, 1.0), 3.4) * 0.12;
                        vec3 tongueLit = tongueCol * (0.28 + dKeyM * 0.74 + dFillM * 0.26) * mAo +
                                         vec3(0.92, 0.44, 0.47) * mix(0.14, mix(0.18, 0.13, v83T), v82M) * mAo +
                                         vec3(1.0, 0.94, 0.93) * (tSpec1 + tSpec2 + tFres) * mAo;
                        vec3 tongueMap = pow(clamp((tongueLit / (tongueLit + vec3(0.76))) * 1.32, 0.0, 1.0), vec3(1.01));
                        gl_FragColor = vec4(tongueMap, 1.0);
                        return;
                    }
                }

                #ifndef SHADER_NO_DISCARD
                // -----------------------------------------------------------------
                // PASS G (v73.0): COHERENT ZERO-FRAGMENT 3D UPPER & LOWER EYELASHES
                //                 Strictly monotonic root-to-tip fibers (zero detached specks!)
                // -----------------------------------------------------------------
                if (uMaterialType > 5.5) {
                    float lashT = clamp(vMat.x, 0.0, 1.0); // 0=lid root -> 1=tapered lash tip
                    float lashU = clamp(vMat.y, 0.0, 1.0); // 0=inner canthus -> 1=outer canthus
                    float lashAo = clamp(vMat.z, 0.55, 1.0);
                    float isUpper = vMat.w;

                    // Purely lashU-based coherent strand profile (NO lashT oscillation -> zero detached tip fragments!)
                    float v83Lash = uBetaV82Flags.w;
                    float lashRefine = max(max(max(uBetaV5Flags.y, uBetaClassicFacePolish), uBetaV81Flags.x), max(uBetaV82Flags.y, v83Lash));
                    float v82Lash = max(uBetaV82Flags.y, v83Lash);
                    float gentleCurveU = lashU + (lashU - 0.5) * lashT * mix(mix(0.032, 0.046, v82Lash), 0.064, v83Lash);
                    float freqPrimary = mix(
                        mix(mix(34.0, 29.0, isUpper), mix(mix(40.0, 36.0, isUpper), mix(46.0, 44.0, isUpper), v82Lash), lashRefine),
                        mix(46.0, 50.0, isUpper),
                        v83Lash
                    );
                    float freqCluster = mix(mix(17.0, mix(14.5, 19.5, v82Lash), isUpper), mix(19.0, 21.0, isUpper), v83Lash);
                    float freqFine = mix(mix(62.0, mix(54.0, 74.0, v82Lash), isUpper), mix(84.0, 92.0, isUpper), v83Lash);
                    float clGroup = 0.5 + 0.5 * sin(gentleCurveU * freqCluster * 6.2831853 + 0.7);
                    float clMain = 0.5 + 0.5 * sin(gentleCurveU * freqPrimary * 6.2831853 + clGroup * mix(1.15, 0.85, v82Lash));
                    float clSub = 0.5 + 0.5 * cos(gentleCurveU * freqFine * 6.2831853 - clGroup * 0.85);
                    float hairStrength = clMain * mix(0.54, 0.46, v82Lash) + clGroup * mix(0.28, 0.22, v82Lash) + clSub * mix(0.18, 0.32, v82Lash);
                    float hairReach = mix(mix(0.48, 0.88, hairStrength), mix(0.58, 0.99, hairStrength), isUpper);
                    float taperStart = mix(
                        mix(mix(0.24, 0.14, isUpper), mix(0.26, mix(0.12, 0.18, v82Lash), isUpper), lashRefine),
                        mix(0.24, 0.16, isUpper),
                        v83Lash
                    );
                    float taperWidth = mix(taperStart, mix(0.84, mix(0.76, mix(0.82, 0.80, v83Lash), v82Lash), isUpper), pow(max(lashT, 0.0001), mix(0.95, mix(1.18, 1.08, v83Lash), isUpper)));
                    float strandMask = smoothstep(taperWidth - 0.13, taperWidth + 0.13, hairStrength) *
                                       (1.0 - smoothstep(hairReach - 0.26, hairReach, lashT));

                    if (uBetaV81Flags.w > 0.5 && uHeadOriginal < 0.5) {
                        // v85 natural lashes: irregular spacing, per-strand length & curl, longer toward the outer corner
                        float lashDens85 = mix(26.0, mix(64.0, 43.0, uPortraitDetail), isUpper);
                        float strand85 = 0.0;
                        for (int k = 0; k < 3; k++) {
                            float fk = float(k);
                            // spacing warped so strands bunch and part irregularly; each strand gets its own curl and length
                            float coord85 = (lashU + 0.010 * sin(lashU * 41.0 + fk * 2.3)) * lashDens85 + fk * 0.33 + (lashU - 0.3) * lashT * lashT * mix(1.2, 3.4, isUpper);
                            // Fan out from small groups with slightly different spacing on each lid.
                            coord85 += uPortraitDetail * (0.27 * sign(vRestPos.x) - 0.32 * lashT * sin(lashU * 68.0));
                            float cell85 = floor(coord85);
                            float hA85 = hash31(vec3(cell85, fk * 7.0 + 1.0, isUpper));
                            float hB85 = hash31(vec3(cell85 * 1.37, fk + 4.0, isUpper + 2.0));
                            float hC85 = hash31(vec3(cell85 * 0.73, fk + 9.0, isUpper + 5.0));
                            float dx85 = abs(fract(coord85) - 0.5 - (hA85 - 0.5) * 0.55 - (hC85 - 0.5) * 0.62 * lashT * lashT);
                            float w85 = mix(0.46 - mix(0.215, 0.15, isUpper) * uPortraitDetail, 0.13, lashT) * mix(0.72, 1.18, hB85);
                            float len85 = min(mix(0.46 - 0.16 * uPortraitDetail, 1.0, hB85) + 0.12 * step(0.86, hC85), 1.0) * mix(0.70, 1.0, smoothstep(0.12, 0.85, lashU)) * (1.0 - 0.08 * fk);
                            float s85 = (1.0 - smoothstep(w85 * 0.55, w85, dx85)) * (1.0 - smoothstep(len85 - 0.18, len85, lashT)) * step(0.10, hA85 + 0.12 * (1.0 - fk));
                            strand85 = max(strand85, s85 * (1.0 - 0.12 * fk));
                        }
                        strandMask = strand85 * mix(0.42, 1.0, isUpper);
                    }

                    // Crisp dark lash-line root bed anchoring seamlessly onto eyelid margin
                    float rootBand = (1.0 - smoothstep(0.0, mix(0.16, mix(0.32, mix(0.34, mix(0.28, 0.30, v83Lash), v82Lash), lashRefine), isUpper), lashT)) *
                                     mix(mix(0.10, 0.14, v82Lash), mix(0.88, mix(0.92, 0.90, v83Lash), lashRefine), isUpper);
                    float endFade = smoothstep(0.0, mix(0.20, 0.11, isUpper), lashU) * (1.0 - smoothstep(mix(0.80, 0.93, isUpper), 1.0, lashU));
                    float densityGain = mix(mix(0.13, mix(0.24, mix(0.28, 0.26, v83Lash), v82Lash), lashRefine), mix(0.92, mix(0.96, 0.94, v83Lash), lashRefine), isUpper);
                    float lashAlpha = clamp(max(strandMask * mix(0.72, 1.0, isUpper), rootBand) * endFade * densityGain, 0.0, mix(0.96, 0.94, v83Lash));
                    if (uTexMode > 1.5) {
                        // MakeHuman lash cards: texture alpha as soft (blended) coverage. A hard alpha test would
                        // discard every strand once mipmapping averages the thin strands down at viewing distance.
                        lashAlpha = min(texture2D(uHeadTex, vUv).a * 2.4, 0.94);
                    }
                    if (uRefinedHead > 0.5) {
                        // Thin the dark tips while keeping the roots attached to the lid.
                        lashAlpha *= 1.0 - isUpper * mix(0.26 + 0.61 * smoothstep(0.14, 0.94, lashT),
                                                        0.40 * smoothstep(0.35, 1.0, lashT), uPortraitDetail);
                    }
                    if (uPortraitDetail > 0.5) {
                        // Preserve a fine lower lash line and taper the upper lashes near the tear duct.
                        float lower = strandMask * endFade * (0.47 - 0.34 * lashT) * smoothstep(0.16, 0.46, lashU);
                        lashAlpha = mix(lower, lashAlpha * (0.54 + 0.55 * smoothstep(0.07, 0.64, lashU)), isUpper);
                    }
                    if (lashAlpha < 0.026) {
                        discard;
                    }

                    // Rich deep espresso-chestnut lashes matching reference portrait (lush & feathery, never harsh black spikes)
                    vec3 lashBaseLegacy = mix(uHairBase * mix(0.46, 0.14, isUpper), vec3(0.026, 0.018, 0.016), mix(0.38, 0.78, isUpper));
                    vec3 lashBaseV83 = mix(uHairBase * mix(0.48, 0.18, isUpper), vec3(0.042, 0.028, 0.022), mix(0.40, 0.72, isUpper));
                    vec3 lashBase = mix(lashBaseLegacy, lashBaseV83, v83Lash);
                    vec3 lashTipLegacy = mix(uHairBase * mix(0.58, 0.30, isUpper), vec3(0.072, 0.050, 0.042), 0.52);
                    vec3 lashTipV83 = mix(uHairBase * mix(0.58, 0.32, isUpper), vec3(0.082, 0.056, 0.044), 0.50);
                    vec3 lashTip = mix(lashTipLegacy, lashTipV83, v83Lash);
                    vec3 lashAlbedo = mix(lashBase, lashTip, lashT * 0.62);
                    lashAlbedo = mix(lashAlbedo, uHairBase, uRefinedHead * 0.34);
                    float dKeyL = clamp((dot(N, Lkey) + 0.35) / 1.35, 0.0, 1.0);
                    vec3 HkeyL = normalize(Lkey + V);
                    float lashSpec = pow(max(dot(N, HkeyL), 0.0), 68.0) * 0.15 * (0.4 + 0.6 * lashT) * isUpper;
                    vec3 lashLit = lashAlbedo * (0.34 + dKeyL * 0.66) * lashAo +
                                   mix(uHairSheen, vec3(0.95, 0.90, 0.86), 0.45) * lashSpec;
                    vec3 lashMapped = lashLit / (lashLit + vec3(0.72));
                    lashMapped = pow(clamp(lashMapped * 1.24, 0.0, 1.0), vec3(1.01));
                    gl_FragColor = vec4(lashMapped, lashAlpha);
                    return;
                }

                // -----------------------------------------------------------------
                // PASS F (v74.0 / v75.0): VOLUMETRIC LAYERED HAIR CLUMPS & FLYAWAYS
                //                         2-Pass Depth-Writing Core + Feathered Tapered Tips
                // -----------------------------------------------------------------
                if (uMaterialType > 4.5) {
                    float tLen = clamp(vMat.x, 0.0, 1.0);   // 0=root -> 1=tip
                    float uCross = clamp(vMat.y, 0.0, 1.0); // 0..1 across lock width
                    float wispAo = clamp(vMat.z, 0.32, 1.0);
                    float isVolLock = step(0.99, vMat.w);   // 1.0 = dense sculpted lock card, 0.0 = airy flyaway wisp
                    float seed = fract(vMat.w);
                    float uCentered = abs(uCross - 0.5) * 2.0;

                    if (uBetaV5Flags.x > 0.5 || (uBetaV81Flags.w > 0.5 && uBetaV4FaceHair.x < 0.5)) {
                        // v78.0 / v84.0 Ultra-Fine Silky Chestnut-Walnut Bob & Choppy Feathered Bangs:
                        // High-frequency silky strands, clean 2-pass depth-sorted locks (ZERO stair-step alpha
                        // bleed!), organic feathered tips, warm medium-chestnut tone, and soft studio crown sheen.
                        float isV84HairF = uBetaV81Flags.w * (1.0 - uBetaV5Flags.x);
                        float warp5 = (vnoise3(vec3(uCross * 3.0 + seed * 11.3, tLen * 1.8, seed * 7.1)) - 0.5) * mix(0.06, 0.08, isV84HairF);
                        float uFib5 = uCross + warp5;
                        float subClump5 = vnoise3(vec3(uFib5 * 10.5 + seed * 17.1, tLen * 1.2 + seed * 5.3, seed * 13.7));
                        float strandM5 = vnoise3(vec3(uFib5 * mix(46.0, 34.0, isV84HairF * (1.0 - uHeadOriginal)) + seed * 29.4, tLen * 2.2 - seed * 3.7, seed * 19.3));
                        float strandF5 = vnoise3(vec3(uFib5 * mix(108.0, 78.0, isV84HairF * (1.0 - uHeadOriginal)) - seed * 13.9, tLen * 3.2 + seed * 8.1, seed * 23.1));
                        float fineSilk5 = strandM5 * 0.56 + strandF5 * 0.44;
                        float strandComp5 = mix(subClump5 * mix(0.22, 0.34, isV84HairF) + fineSilk5 * mix(0.78, 0.66, isV84HairF), subClump5 * 0.22 + fineSilk5 * 0.78, uHeadOriginal);
                        // v84: near the crown roots, where every layer's locks cross at different angles, calm the strand
                        // texture and highlight so the crossing roots read as one continuous crown instead of a seam/fin
                        float rootCalm5 = mix(1.0, mix(0.40, 1.0, smoothstep(0.02, 0.26, tLen)), isV84HairF);
                        fineSilk5 = mix(0.5, fineSilk5, mix(rootCalm5, 1.0, uHeadOriginal));
                        // v84: mid-scale strand clumps with soft shadowed valleys between them (reads as real lock depth)
                        float clumpV84 = vnoise3(vec3(uFib5 * 18.0 + seed * 5.3, tLen * 0.9 + seed * 2.1, seed * 3.7));
                        float clumpValley5 = mix(1.0, mix(mix(0.96, 0.70, smoothstep(0.0, 0.28, tLen)), 1.06, smoothstep(0.22, 0.66, clumpV84)), isV84HairF);
                        // Refined bob: sleek hair — calmer lock-to-lock and strand contrast, shallower clump valleys
                        float sleek5 = isV84HairF * (1.0 - uHeadOriginal);
                        clumpValley5 = mix(clumpValley5, 0.92 + 0.08 * clumpValley5, sleek5);
                        float bangF5 = step(1.99, vMat.w) * sleek5; // fringe locks carry 2 + seed
                        // Round 5 (owner: rectangular patches / card boundaries): on the Refined bob, lock-to-lock variation
                        // comes from a field in space that runs continuously across neighbouring cards (long along the fall),
                        // not from each card's own seed, so no card lights up or darkens as a block with a hard edge
                        float seedC5 = mix(seed, vnoise3(vRestPos * vec3(9.0, 2.2, 9.0)), sleek5);
                        wispAo = mix(wispAo, 0.86 + (wispAo - 0.86) * 0.45, sleek5);

                        // Cohesive dense salon-cut body with delicate soft feathered wispy tips
                        float tipReach5 = mix(mix(mix(0.84, 0.70, isV84HairF), 0.998,
                            mix(subClump5 * 0.28 + strandM5 * 0.44 + strandF5 * 0.28, clumpV84 * 0.52 + strandM5 * 0.30 + strandF5 * 0.18, isV84HairF)), mix(mix(0.84, 0.82, isV84HairF), 0.996, subClump5 * 0.28 + strandM5 * 0.44 + strandF5 * 0.28), uHeadOriginal);
                        // Refined bob: ends reach close to the cut line, softly uneven rather than needle points
                        // each lock's end splits into a few soft-pointed pieces of their own length; the fringe's are
                        // narrower and longer-pointed so its brow-line ends read wispy, not cut
                        float pcs5 = uFib5 * mix(2.4, 3.0, bangF5) + seed * 7.3 + 0.35 * sin(uFib5 * 7.0 + seed * 5.0);
                        // Interpolating a constant can shift it by a few ulps across a triangle.
                        // Stabilize the seed before hashing to avoid speckle along the cut edge.
                        float tipSeed = mix(seed, floor(seed * 256.0 + 0.5) / 256.0, uPortraitDetail * sleek5);
                        float pH5 = fract(sin(floor(pcs5) * 78.233 + tipSeed * 41.7) * 43758.5453);
                        float pV5 = abs(fract(pcs5) - 0.5) * 2.0;
                        tipReach5 = mix(tipReach5, mix(mix(0.968, 0.915, bangF5), 1.0, pH5) - mix(0.022, 0.060, bangF5) * pow(pV5, 1.5) + (strandF5 - 0.5) * mix(0.010, 0.022, bangF5), sleek5);
                        float tipTaper5 = mix(1.0 - smoothstep(tipReach5 - mix(0.15, mix(0.20, mix(0.10, 0.05, bangF5), sleek5), isV84HairF), tipReach5, tLen), 1.0 - smoothstep(tipReach5 - mix(0.15, 0.16, isV84HairF), tipReach5, tLen), uHeadOriginal);
                        float rootEase5 = mix(smoothstep(0.0, mix(mix(0.045, 0.012, isVolLock), mix(0.12, 0.07, isVolLock), isV84HairF), tLen), smoothstep(0.0, mix(0.045, 0.012, isVolLock), tLen), uHeadOriginal);
                        // Round 5: lock starts fade in over a longer stretch (fringe keeps its crisp root), so roots that lie
                        // over other hair don't show as a hard line
                        rootEase5 = mix(rootEase5, smoothstep(0.0, mix(0.065, 0.018, bangF5), tLen), sleek5);
                        float edgeFade5 = 1.0 - smoothstep(mix(0.46, mix(0.72, 0.72, isV84HairF), isVolLock), 0.99, uCentered);
                        float tipThresh5 = mix(mix(0.14, 0.04, isVolLock), mix(0.56, mix(0.40, 0.42, isV84HairF), isVolLock), smoothstep(0.62, 0.98, tLen));
                        tipThresh5 *= 1.0 - 0.45 * sleek5 * (1.0 - bangF5);
                        float strandMask5 = smoothstep(tipThresh5 - 0.14, tipThresh5 + 0.14, strandComp5);
                        float coreSolid5 = mix(0.32, 0.92, isVolLock) * (1.0 - smoothstep(0.76, 0.96, tLen)) * (1.0 - smoothstep(0.58, 0.92, uCentered));
                        coreSolid5 = mix(coreSolid5, mix(0.32, 0.92, isVolLock) * (1.0 - smoothstep(mix(0.93, 0.84, bangF5), mix(1.0, 0.96, bangF5), tLen)) * (1.0 - smoothstep(0.70, 0.96, uCentered)), sleek5);
                        // Split the fringe into fine translucent strands before its tips.
                        if (uRefinedHead > 0.5 && bangF5 > 0.5) {
                            float fringe = smoothstep(0.66 + 0.10 * uPortraitDetail, 0.98, tLen);
                            tipTaper5 *= 1.0 - 0.67 * fringe;
                            strandMask5 *= mix(1.0, smoothstep(0.21, 0.73, fineSilk5), fringe);
                            coreSolid5 *= 1.0 - fringe;
                            if (uPortraitDetail > 0.5) {
                                // Vary reach across each lock so the fringe parts in threads.
                                float layer = smoothstep(0.58, 0.86, tLen);
                                float thread = 0.46 * strandM5 + 0.26 * subClump5 + 0.28 * fineSilk5;
                                float reach = 0.898 + thread * 0.136 - 0.034 * uCentered;
                                strandMask5 = mix(strandMask5, smoothstep(0.27, 0.75, thread), layer);
                                tipTaper5 = mix(tipTaper5, 1.0 - smoothstep(reach - 0.17, reach, tLen), layer);
                            }
                        }
                        if (uPortraitDetail > 0.5 && sleek5 > 0.5) {
                            // Feather the sides of the locks as well as the ends. Retain solid inner coverage.
                            float edge = smoothstep(0.38, 0.98, uCentered);
                            float split = mix(edge, 1.0, smoothstep(0.82, 1.0, tLen));
                            edgeFade5 *= 1.0 - split * (0.95 - 0.90 * smoothstep(0.21, 0.79, fineSilk5));
                            // Each strand starts at its own height, so a lock's root never ends in a straight edge.
                            float rootStart = 0.17 * (0.60 * strandF5 + 0.40 * strandM5) * (1.0 - 0.45 * bangF5);
                            rootEase5 *= smoothstep(rootStart, rootStart + 0.085, tLen + 0.02 * (1.0 - uCentered));
                        }
                        // Only the whorl's short locks end this high: let them thin out strand by strand.
                        float whorlEnd = uPortraitDetail * sleek5 * (1.0 - bangF5) * smoothstep(7.02, 7.14, vRestPos.y) * smoothstep(0.22, 0.60, tLen);
                        float whorlReach = 0.45 + 0.50 * strandF5;
                        rootEase5 *= mix(1.0, 1.0 - smoothstep(whorlReach - 0.12, whorlReach + 0.12, tLen), whorlEnd);
                        float wispAlpha5 = clamp(edgeFade5 * rootEase5 * tipTaper5 * max(strandMask5, coreSolid5) * mix(0.84, 0.99, isVolLock), 0.0, 0.99);

                        // Keep the nape dense under the side layers and the front edges translucent.
                        float inner5 = 1.0 - smoothstep(-0.42, 0.28, vRestPos.z - uBetaV5Flags.z);
                        float solidCoverage = mix(0.48, 0.84 + 0.07 * strandM5 + 0.03 * bangF5 - 0.30 * inner5,
                                                  uPortraitDetail * sleek5);
                        if (uArchAlphaPass > 0.5 && uArchAlphaPass < 1.5) {
                            if (wispAlpha5 < solidCoverage) {
                                discard;
                            }
                        } else if (uArchAlphaPass > 1.5) {
                            if (wispAlpha5 >= solidCoverage || wispAlpha5 < 0.022) {
                                discard;
                            }
                        } else if (wispAlpha5 < 0.022) {
                            discard;
                        }

                        // Coherent crown apex-to-tip tangent flow for smooth horizontal studio crown halo
                        float crownFlow5 = smoothstep(6.48, 6.96, vRestPos.y);
                        vec3 partOut5 = normalize(vec3(vRestPos.x - 0.018, -0.34, vRestPos.z - 0.02) + vec3(0.001));
                        // Refined bob: strands leave the whorl along the scalp, so the highlight direction never flips.
                        partOut5 = normalize(mix(partOut5, vec3(vRestPos.x - 0.008, -0.03, vRestPos.z - uBetaV5Flags.z + 0.163), uPortraitDetail * sleek5));
                        vec3 baseFlow5 = normalize(mix(vec3(0.0, -1.0, 0.0), partOut5, crownFlow5 * 0.84));
                        vec3 flowRef5 = abs(dot(N, baseFlow5)) < 0.94 ? baseFlow5 : vec3(1.0, 0.0, 0.0);
                        vec3 Tw5 = normalize(flowRef5 - N * dot(flowRef5, N));
                        vec3 Bw5 = normalize(cross(N, Tw5));
                        // bob: strand direction drifts lock to lock and clump to clump (breaks the uniform helmet sheen)
                        Tw5 = normalize(Tw5 + Bw5 * ((seedC5 - 0.5) * 0.26 + (clumpV84 - 0.5) * 0.22) * sleek5 * smoothstep(0.18, 0.45, tLen));
                        Bw5 = normalize(cross(N, Tw5));
                        float groove5 = (subClump5 - 0.5) * 0.06 + (strandM5 - 0.5) * 0.09 + (strandF5 - 0.5) * 0.06;
                        vec3 Nw5 = normalize(N + Bw5 * groove5);

                        float jit5 = (fineSilk5 - 0.5) * 0.09 + (seedC5 - 0.5) * 0.04 + (clumpV84 - 0.5) * 0.10 * sleek5;
                        vec3 T1w5 = normalize(Tw5 + Nw5 * (-0.075 + jit5));
                        vec3 T2w5 = normalize(Tw5 + Nw5 * (0.135 + (subClump5 - 0.5) * 0.05));
                        vec3 Hkey5 = normalize(Lkey + V);
                        vec3 Hfill5 = normalize(Lfill + V);
                        float sinTH1_5 = sqrt(max(1.0 - sq(dot(T1w5, Hkey5)), 0.0001));
                        float sinTH2_5 = sqrt(max(1.0 - sq(dot(T2w5, Hkey5)), 0.0001));
                        float sinTH2f_5 = sqrt(max(1.0 - sq(dot(T2w5, Hfill5)), 0.0001));

                        // Rich deep silky medium-chestnut walnut (natural soft warm reference brunette in v84, restrained shimmer)
                        float lockVar5 = mix(0.88 + seed * 0.16, 0.95 + seedC5 * 0.05, sleek5);
                        float mel5 = clamp(subClump5 * 0.24 + fineSilk5 * 0.58 + seedC5 * 0.18, 0.0, 1.0);
                        mel5 = mix(mel5, 0.52 + (mel5 - 0.5) * 0.50, sleek5);
                        vec3 rootDeep5 = uHairBase * mix(vec3(0.54, 0.50, 0.47), vec3(0.52, 0.52, 0.50), isV84HairF);
                        vec3 midChestnut5 = uHairBase * mix(vec3(0.86, 0.80, 0.75), vec3(0.80, 0.82, 0.80), isV84HairF) * lockVar5;
                        vec3 softSun5 = mix(uHairBase * mix(0.96, 0.90, isV84HairF), uHairHighlight * mix(0.82, 0.84, isV84HairF), 0.40);
                        vec3 alb5 = mix(rootDeep5, midChestnut5, smoothstep(0.08, 0.56, mel5));
                        alb5 = mix(alb5, softSun5, smoothstep(0.48, 0.92, mel5) * (0.28 + 0.24 * tLen));
                        float rootGrad5 = mix(mix(0.68, mix(0.86, 0.74, uHeadOriginal), isV84HairF), 1.04, smoothstep(0.0, 0.36, tLen));
                        alb5 *= mix(vec3(1.0), mix(vec3(0.97, 0.975, 0.985), vec3(1.03, 1.01, 0.985), seedC5), sleek5 * smoothstep(0.12, 0.40, tLen));
                        alb5 = mix(alb5, alb5 * vec3(1.10, 1.06, 1.00), isV84HairF * (1.0 - uHeadOriginal) * smoothstep(0.55, 1.0, tLen) * 0.6);

                        float edgeAo5 = mix(1.0, mix(0.86, 0.94, sleek5), smoothstep(0.52, 0.96, uCentered));
                        float fibAo5 = mix(clamp(wispAo * edgeAo5 * mix(0.84, 1.05, fineSilk5) * clumpValley5, 0.30, 1.0), clamp(wispAo * edgeAo5 * mix(0.84, 1.05, fineSilk5), 0.36, 1.0), uHeadOriginal);

                        float dKey5 = clamp((dot(Nw5, Lkey) + 0.34) / 1.34, 0.0, 1.0);
                        float dFill5 = clamp((dot(Nw5, Lfill) + 0.34) / 1.34, 0.0, 1.0);
                        float keyVis5 = smoothstep(-0.24, 0.34, dot(Nw5, Lkey));
                        float specR5 = mix(pow(sinTH1_5, mix(58.0, 84.0, isV84HairF)) *
                            mix(0.09 + 0.16 * smoothstep(0.28, 0.86, fineSilk5), 0.12 + 0.30 * smoothstep(0.24, 0.84, fineSilk5), isV84HairF) * keyVis5 *
                            mix(1.0, mix(smoothstep(0.18, 0.62, clumpV84), 0.80 + 0.20 * clumpV84, sleek5), isV84HairF) * mix(1.0, 0.45 + 0.55 * rootCalm5, isV84HairF), pow(sinTH1_5, 58.0) * (0.09 + 0.16 * smoothstep(0.28, 0.86, fineSilk5)) * keyVis5, uHeadOriginal);
                        float specTRT5 = mix((pow(sinTH2_5, mix(16.0, 11.0, isV84HairF)) * mix(0.20, 0.24, isV84HairF) * keyVis5 + pow(sinTH2f_5, 16.0) * 0.10) * (0.68 + 0.32 * fineSilk5), (pow(sinTH2_5, 16.0) * 0.20 * keyVis5 + pow(sinTH2f_5, 16.0) * 0.10) * (0.68 + 0.32 * fineSilk5), uHeadOriginal);
                        // Crossing roots do not catch the crown highlight as separate bright slabs.
                        float rootSheen = mix(1.0, mix(0.22, 1.0, smoothstep(0.08, 0.36, tLen)) * (1.0 - 0.6 * whorlEnd), uPortraitDetail * sleek5);
                        specR5 *= rootSheen;
                        specTRT5 *= rootSheen;
                        float transTip5 = isV84HairF * smoothstep(0.45, 1.0, tLen) * pow(clamp(1.0 - max(dot(Nw5, V), 0.0), 0.0, 1.0), 1.6) *
                            clamp(dot(-V, Lkey) * 0.5 + 0.5, 0.0, 1.0) * 0.20;
                        float halo5 = pow(clamp(1.0 - max(dot(Nw5, V), 0.0), 0.0, 1.0), 2.5) *
                                      (0.10 + 0.13 * clamp(dot(Nw5, Lrim) * 0.5 + 0.5, 0.22, 1.0));

                        vec3 lit5 = alb5 * rootGrad5 * (0.24 + dKey5 * 0.76 + dFill5 * 0.26) * fibAo5 +
                                    mix(uHairHighlight, uHairSheen, 0.44) * specR5 * fibAo5 +
                                    mix(uHairHighlight, uHairHighlight * alb5 * 2.2, isV84HairF * 0.5 * (1.0 - uHeadOriginal)) * specTRT5 * 0.92 * fibAo5 +
                                    alb5 * vec3(1.20, 0.95, 0.70) * transTip5 * (1.0 - uHeadOriginal) +
                                    mix(uHairHighlight, uHairSheen, 0.34) * halo5 * (0.45 + 0.55 * (1.0 - isVolLock));
                        if (uRefinedHead > 0.5) {
                            // Keep the chosen hair colour, with warm highlights following the curved locks.
                            lit5 += uHairHighlight * (0.38 * specTRT5 + 0.24 * specR5) * fibAo5;
                            lit5 *= 1.0 + 0.34 * (fineSilk5 - 0.5) + 0.20 * (clumpV84 - 0.5);
                            lit5 *= 1.0 + uPortraitDetail * (0.51 * (seedC5 - 0.5) - 0.06 * (fineSilk5 - 0.5) +
                                0.19 * (clumpV84 - 0.5) - 0.06 * bangF5 +
                                0.32 * (subClump5 - 0.5) * rootCalm5 + 0.085 * smoothstep(0.45, 0.90, tLen));
                        }
                        lit5 *= 1.0 - 0.46 * uPortraitDetail * sleek5 * inner5 * smoothstep(0.35, 0.84, tLen);
                        lit5 *= 1.0 - 0.20 * whorlEnd;
                        // Pigment is warm: without this the lit mid-tones of the lighter shades drift to olive.
                        lit5 *= mix(vec3(1.0), mix(vec3(1.05, 0.985, 0.94), vec3(1.19, 0.945, 0.96), smoothstep(0.27, 0.40, uHairBase.g)), uPortraitDetail * sleek5);
                        vec3 map5 = lit5 / (lit5 + vec3(0.72));
                        map5 = pow(clamp(map5 * 1.24, 0.0, 1.0), vec3(1.01));
                        float outAlpha5 = (uArchAlphaPass > 0.5 && uArchAlphaPass < 1.5) ? 1.0 : wispAlpha5;
                        gl_FragColor = vec4(map5, outAlpha5);
                        return;
                    }

                    if (uBetaV4FaceHair.x > 0.5) {
                        // v75.0 Sculpted Volumetric 3D Hair Clumps: coherent directional fibers along clump spline,
                        // crisp 3D depth separation between overlapping layers, and razor-fine staggered wispy tips!
                        float waveGentle = sin(tLen * 6.5 + seed * 12.0) * 0.025;
                        float uFib = uCross + waveGentle;
                        float subClump = 0.5 + 0.5 * sin(uFib * (3.2 + seed * 1.8) * 6.2831853 + seed * 9.3);
                        float strand1 = 0.5 + 0.5 * sin(uFib * (11.0 + seed * 4.5) * 6.2831853 + tLen * 1.2 + seed * 7.1);
                        float strand2 = 0.5 + 0.5 * cos(uFib * (24.0 + seed * 8.0) * 6.2831853 - tLen * 1.4 + seed * 4.7);
                        float strand3 = 0.5 + 0.5 * sin(uFib * (46.0 + seed * 12.0) * 6.2831853 + tLen * 1.8 - seed * 2.9);
                        float fineSilk = strand1 * 0.44 + strand2 * 0.34 + strand3 * 0.22;
                        float strandComposite = subClump * 0.34 + fineSilk * 0.66;

                        // Tapered needle-point wispy tips per individual fiber strand (eliminates blunt flat cutoffs!)
                        float tipReach = mix(0.62, 0.995, subClump * 0.42 + strand1 * 0.36 + strand2 * 0.22);
                        float tipTaper = 1.0 - smoothstep(tipReach - 0.26, tipReach, tLen);
                        float rootEase = smoothstep(0.0, mix(0.075, 0.028, isVolLock), tLen);
                        // Soft feathered lateral edges on D-section clump skirt
                        float edgeWidthFade = 1.0 - smoothstep(mix(0.38, 0.64, isVolLock), 0.985, uCentered);
                        float tipThreshold = mix(mix(0.16, 0.06, isVolLock), mix(0.72, 0.58, isVolLock), smoothstep(0.36, 0.96, tLen));
                        float strandMaskV4 = smoothstep(tipThreshold - 0.14, tipThreshold + 0.14, strandComposite);
                        float coreSolid = mix(0.24, 0.78, isVolLock) * (1.0 - smoothstep(0.56, 0.92, tLen)) * (1.0 - smoothstep(0.44, 0.86, uCentered));
                        float wispAlpha = clamp(edgeWidthFade * rootEase * tipTaper * max(strandMaskV4, coreSolid) * mix(0.78, 0.98, isVolLock), 0.0, 0.98);

                        // 2-Pass AAA Hair Card depth separation: Pass 1 opaque core writes Z, Pass 2 blends soft feathered tips
                        if (uArchAlphaPass > 0.5 && uArchAlphaPass < 1.5) {
                            if (wispAlpha < 0.56) {
                                discard;
                            }
                        } else if (uArchAlphaPass > 1.5) {
                            if (wispAlpha >= 0.56 || wispAlpha < 0.024) {
                                discard;
                            }
                        } else if (wispAlpha < 0.024) {
                            discard;
                        }

                        // Coherent radial part-to-tip tangent for lustrous curved Marschner highlights
                        float crownFlowW = smoothstep(6.50, 6.96, vRestPos.y);
                        vec3 partOutW = normalize(vec3(vRestPos.x - 0.135, -0.36, vRestPos.z - 0.05) + vec3(0.001));
                        vec3 baseFlowW = normalize(mix(vec3(0.0, -1.0, 0.0), partOutW, crownFlowW * 0.82));
                        vec3 flowRefW = abs(dot(N, baseFlowW)) < 0.94 ? baseFlowW : vec3(1.0, 0.0, 0.0);
                        vec3 Twisp = normalize(flowRefW - N * dot(flowRefW, N));
                        vec3 Bwisp = normalize(cross(N, Twisp));
                        // Sculpted cylindrical micro-grooves across clump width so each hair lock catches 3D form light
                        float grooveSlope = (subClump - 0.5) * 0.22 + (strand1 - 0.5) * 0.18 + (strand2 - 0.5) * 0.10;
                        vec3 Nw = normalize(N + Bwisp * grooveSlope);

                        float strandJitter = (fineSilk - 0.5) * 0.11 + (seed - 0.5) * 0.05;
                        vec3 T1w = normalize(Twisp + Nw * (-0.092 + strandJitter));
                        vec3 T2w = normalize(Twisp + Nw * (0.148 + (subClump - 0.5) * 0.08));
                        vec3 HkeyW = normalize(Lkey + V);
                        vec3 HfillW = normalize(Lfill + V);
                        float sinTH1w = sqrt(max(1.0 - sq(dot(T1w, HkeyW)), 0.0001));
                        float sinTH2w = sqrt(max(1.0 - sq(dot(T2w, HkeyW)), 0.0001));
                        float sinTH2f = sqrt(max(1.0 - sq(dot(T2w, HfillW)), 0.0001));

                        // Rich natural lock-to-lock tonal depth (deep shadowed under-layers -> lustrous mid-shaft -> sun-kissed tips)
                        float clumpHueTone = 0.84 + seed * 0.30;
                        float melaninDepth = clamp(subClump * 0.40 + fineSilk * 0.42 + seed * 0.18, 0.0, 1.0);
                        vec3 deepLow = uHairBase * 0.38;
                        vec3 warmHigh = mix(uHairHighlight, uHairSheen, 0.26);
                        vec3 wispAlbedo = mix(deepLow, uHairBase * clumpHueTone, smoothstep(0.08, 0.50, melaninDepth));
                        wispAlbedo = mix(wispAlbedo, warmHigh, smoothstep(0.46, 0.90, melaninDepth) * (0.50 + 0.38 * tLen));
                        float rootShadowW = mix(0.58, 1.10, smoothstep(0.0, 0.40, tLen));

                        // Deeper edge-valley ambient occlusion along clump borders so layered locks never merge into flat sheets!
                        float edgeValleyAo = mix(1.0, 0.72, smoothstep(0.45, 0.96, uCentered));
                        float fiberAo = clamp(wispAo * edgeValleyAo * mix(0.56, 1.08, subClump * 0.64 + fineSilk * 0.36), 0.24, 1.0);

                        float dKeyW = clamp((dot(Nw, Lkey) + 0.28) / 1.28, 0.0, 1.0);
                        float dFillW = clamp((dot(Nw, Lfill) + 0.28) / 1.28, 0.0, 1.0);
                        float keyVisW = smoothstep(-0.20, 0.34, dot(Nw, Lkey));
                        float specRw = pow(sinTH1w, 84.0) * (0.14 + 0.30 * smoothstep(0.22, 0.86, fineSilk)) * keyVisW;
                        float specTRTw = (pow(sinTH2w, 22.0) * 0.20 * keyVisW + pow(sinTH2f, 20.0) * 0.10) * (0.50 + 0.50 * subClump);
                        float haloRim = pow(clamp(1.0 - max(dot(Nw, V), 0.0), 0.0, 1.0), 2.5) *
                                        (0.15 + 0.17 * clamp(dot(Nw, Lrim) * 0.5 + 0.5, 0.18, 1.0));

                        vec3 wispLit = wispAlbedo * rootShadowW * (0.19 + dKeyW * 0.80 + dFillW * 0.23) * fiberAo +
                                       mix(uHairHighlight, uHairSheen, 0.60) * specRw * fiberAo +
                                       uHairHighlight * specTRTw * 1.22 * fiberAo +
                                       mix(uHairHighlight, uHairSheen, 0.44) * haloRim * (0.52 + 0.48 * (1.0 - isVolLock));
                        vec3 wispMapped = wispLit / (wispLit + vec3(0.72));
                        wispMapped = pow(clamp(wispMapped * 1.24, 0.0, 1.0), vec3(1.01));
                        float outAlphaW = (uArchAlphaPass > 0.5 && uArchAlphaPass < 1.5) ? 1.0 : wispAlpha;
                        gl_FragColor = vec4(wispMapped, outAlphaW);
                        return;
                    }

                    // Legacy Pass F (preserved when betaV4SculptedHair == false)
                    float v83SoftBangs = uBetaV82Flags.w;
                    float waveDampW = mix(1.0, 0.55, v83SoftBangs);
                    float waveCoarse = (vnoise3(vRestPos * vec3(9.5, 5.2, 9.5) + vec3(seed * 13.7, -seed * 4.1, 0.0)) - 0.5) * 0.16 * waveDampW;
                    float waveFine = (vnoise3(vRestPos * vec3(22.0, 11.5, 22.0) + vec3(-seed * 7.3, seed * 8.9, 0.0)) - 0.5) * 0.09 * waveDampW;
                    float uWarp = uCross + waveCoarse + waveFine;
                    float bundleF = 0.5 + 0.5 * sin(uWarp * (3.6 + seed * 2.8) * 6.2831853 + tLen * 1.9 + seed * 11.0);
                    float strandA = 0.5 + 0.5 * sin(uWarp * (9.5 + seed * 5.6) * 6.2831853 + tLen * 3.2 + seed * 7.3);
                    float strandB = 0.5 + 0.5 * cos(uWarp * (21.0 + seed * 9.5) * 6.2831853 - tLen * 2.6 + seed * 5.1);
                    float strandC = 0.5 + 0.5 * sin(uWarp * (40.0 + seed * 14.0) * 6.2831853 + tLen * 4.0 - seed * 3.7);
                    float fineFiber = strandA * 0.44 + strandB * 0.34 + strandC * 0.22;
                    float strandPattern = mix(bundleF * 0.30 + fineFiber * 0.70, bundleF * 0.16 + fineFiber * 0.84, v83SoftBangs);

                    float tipReach = mix(mix(0.56, 0.64, v83SoftBangs), 0.99, bundleF * 0.44 + strandA * 0.34 + strandB * 0.22);
                    float widthFade = 1.0 - smoothstep(mix(0.30, 0.54, isVolLock), 0.97, uCentered);
                    float rootFade = smoothstep(0.0, mix(0.11, 0.045, isVolLock), tLen);
                    float tipFade = 1.0 - smoothstep(tipReach - mix(0.27, 0.36, v83SoftBangs), tipReach, tLen);
                    float splitTipThresh = mix(mix(0.20, 0.10, isVolLock), mix(mix(0.68, 0.58, v83SoftBangs), mix(0.54, 0.46, v83SoftBangs), isVolLock), smoothstep(0.32, 0.96, tLen));
                    float strandSoft = mix(0.15, 0.23, v83SoftBangs);
                    float strandMask = smoothstep(splitTipThresh - strandSoft, splitTipThresh + strandSoft, strandPattern);
                    float coreFill = mix(mix(0.22, 0.32, v83SoftBangs), mix(0.60, 0.72, v83SoftBangs), isVolLock) * (1.0 - smoothstep(0.48, 0.92, tLen));
                    float maxAlpha = mix(0.72, 0.96, isVolLock);
                    float wispAlpha = clamp(widthFade * rootFade * tipFade * max(strandMask, coreFill) * maxAlpha, 0.0, 0.96);
                    if (wispAlpha < 0.022) {
                        discard;
                    }

                    float crownFlowW = smoothstep(6.56, 6.94, vRestPos.y);
                    vec3 partOutW = normalize(vec3(vRestPos.x - 0.145, -0.34, vRestPos.z - 0.04) + vec3(0.001));
                    vec3 baseFlowW = normalize(mix(vec3(0.0, -1.0, 0.0), partOutW, crownFlowW * 0.78));
                    vec3 flowRefW = abs(dot(N, baseFlowW)) < 0.94 ? baseFlowW : vec3(1.0, 0.0, 0.0);
                    vec3 Twisp = normalize(flowRefW - N * dot(flowRefW, N));
                    vec3 Bwisp = normalize(cross(N, Twisp));
                    float grooveScaleW = mix(1.0, 0.52, v83SoftBangs);
                    vec3 Nw = normalize(N + Bwisp * ((bundleF - 0.5) * 0.16 + (strandA - 0.5) * 0.20 + (strandB - 0.5) * 0.12 + (strandC - 0.5) * 0.07) * grooveScaleW);

                    float strandJitter = (fineFiber - 0.5) * 0.12 + (seed - 0.5) * 0.055;
                    vec3 T1w = normalize(Twisp + Nw * (-0.095 + strandJitter));
                    vec3 T2w = normalize(Twisp + Nw * (0.145 + (bundleF - 0.5) * 0.09));
                    vec3 HkeyW = normalize(Lkey + V);
                    vec3 HfillW = normalize(Lfill + V);
                    float sinTH1w = sqrt(max(1.0 - sq(dot(T1w, HkeyW)), 0.0001));
                    float sinTH2w = sqrt(max(1.0 - sq(dot(T2w, HkeyW)), 0.0001));
                    float sinTH2f = sqrt(max(1.0 - sq(dot(T2w, HfillW)), 0.0001));

                    float cardTone = 0.86 + seed * 0.28;
                    float melaninVar = clamp(bundleF * 0.38 + fineFiber * 0.44 + seed * 0.18, 0.0, 1.0);
                    vec3 deepLow = uHairBase * mix(0.42, 0.62, v83SoftBangs);
                    vec3 warmHigh = mix(uHairHighlight, uHairSheen, 0.24);
                    vec3 wispAlbedo = mix(deepLow, uHairBase * cardTone, smoothstep(0.08, 0.52, melaninVar));
                    wispAlbedo = mix(wispAlbedo, warmHigh, smoothstep(0.46, 0.90, melaninVar) * (0.52 + 0.34 * tLen));
                    float rootShadowW = mix(0.62, 1.09, smoothstep(0.0, 0.44, tLen));

                    float dKeyW = clamp((dot(Nw, Lkey) + 0.30) / 1.30, 0.0, 1.0);
                    float dFillW = clamp((dot(Nw, Lfill) + 0.30) / 1.30, 0.0, 1.0);
                    float keyVisW = smoothstep(-0.22, 0.34, dot(Nw, Lkey));
                    float specRw = pow(sinTH1w, 76.0) * (0.13 + 0.28 * smoothstep(0.20, 0.86, fineFiber)) * keyVisW;
                    float specTRTw = (pow(sinTH2w, 20.0) * 0.18 * keyVisW + pow(sinTH2f, 18.0) * 0.09) * (0.52 + 0.48 * bundleF);
                    float haloRim = pow(clamp(1.0 - max(dot(Nw, V), 0.0), 0.0, 1.0), 2.5) *
                                    (0.14 + 0.16 * clamp(dot(Nw, Lrim) * 0.5 + 0.5, 0.18, 1.0));
                    float fiberAo = clamp(wispAo * mix(mix(0.58, 0.80, v83SoftBangs), mix(1.09, 1.06, v83SoftBangs), bundleF * 0.66 + fineFiber * 0.34), 0.28, 1.0);

                    vec3 wispLit = wispAlbedo * rootShadowW * (0.20 + dKeyW * 0.78 + dFillW * 0.24) * fiberAo +
                                   mix(uHairHighlight, uHairSheen, 0.56) * specRw * fiberAo +
                                   uHairHighlight * specTRTw * 1.18 * fiberAo +
                                   mix(uHairHighlight, uHairSheen, 0.42) * haloRim * (0.54 + 0.46 * (1.0 - isVolLock));
                    vec3 wispMapped = wispLit / (wispLit + vec3(0.72));
                    wispMapped = pow(clamp(wispMapped * 1.24, 0.0, 1.0), vec3(1.01));
                    gl_FragColor = vec4(wispMapped, wispAlpha);
                    return;
                }
                #endif

        """

        private const val FRAGMENT_SHADER_PART_1B = """
                // PASS E (v71.0): NATURAL WARM TRANSLUCENT KERATIN 3D FINGERNAILS & TOENAILS
                if (uMaterialType > 3.5) {
                    float nailV = clamp(vMat.x, 0.0, 1.0); // 0=cuticle -> 1=free tip
                    float nailU = clamp(vMat.y, 0.0, 1.0); // 0=left fold -> 1=right fold
                    float nailAo = clamp(vMat.z, 0.70, 1.0);
                    float isToe = vMat.w;

                    float uMid = abs(nailU - 0.5) * 2.0;
                    // Luminous warm rosy-pink translucent keratin over living capillary nailbed
                    vec3 warmPinkTint = vec3(0.99, 0.57, 0.53);
                    vec3 nailBed = mix(uSkinBase * vec3(1.08, 0.80, 0.75), warmPinkTint, 0.36 - 0.12 * isToe);
                    // Subtle warm capillary blush deeper under center nailbed & delicate proximal cuticle seam
                    float bedCenterBlush = (1.0 - smoothstep(0.18, 0.86, uMid)) * smoothstep(0.18, 0.46, nailV) * (1.0 - smoothstep(0.68, 0.86, nailV));
                    nailBed = mix(nailBed, nailBed * vec3(1.04, 0.90, 0.90), bedCenterBlush * 0.24);
                    // Clearer delicate warm peach-ivory lunula half-moon near cuticle & crisp sheer ivory free edge
                    float lunulaCurve = 0.23 * (1.0 - 0.72 * uMid * uMid) * (1.0 - 0.34 * isToe);
                    float lunulaMask = (1.0 - smoothstep(lunulaCurve - 0.045, lunulaCurve + 0.045, nailV)) * smoothstep(0.01, 0.075, nailV);
                    float tipCurve = 0.87 - 0.055 * uMid * uMid + 0.03 * isToe;
                    float freeEdge = smoothstep(tipCurve - 0.042, tipCurve + 0.052, nailV);
                    float onychodermalBand = exp(-sq((nailV - (tipCurve - 0.045)) / 0.036)) * (1.0 - 0.35 * isToe);
                    vec3 warmIvory = vec3(1.00, 0.93, 0.87);

                    vec3 nailAlbedo = mix(nailBed, mix(nailBed, warmIvory, 0.16), lunulaMask);
                    nailAlbedo = mix(nailAlbedo, nailBed * vec3(0.95, 0.84, 0.83), onychodermalBand * 0.28);
                    nailAlbedo = mix(nailAlbedo, warmIvory, freeEdge * mix(0.30, 0.26, isToe));
                    // Delicate warm proximal cuticle fold & lateral nail-wall crevice shadow
                    float cuticleCrease = (1.0 - smoothstep(0.0, 0.095, nailV)) * 0.13;
                    float lateralFold = smoothstep(0.74, 1.0, uMid) * 0.17;
                    nailAlbedo *= (1.0 - cuticleCrease - lateralFold);

                    // Fine longitudinal keratin micro-ridges with gentle normal shimmer
                    float nailMicroRidge = sin(nailU * 96.0 + vnoise3(vRestPos * 95.0) * 2.0) * 0.5 + 0.5;
                    float ridgeSlope = cos(nailU * 96.0 + vnoise3(vRestPos * 95.0) * 2.0);
                    vec3 nailSideAxis = normalize(cross(N, abs(N.y) < 0.92 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0)));
                    vec3 Nnail = normalize(N + nailSideAxis * (ridgeSlope * 0.005 * (0.45 + 0.55 * uBetaRealismFlags3.w)));
                    if (uBetaRealismFlags3.w > 0.5) {
                        nailAlbedo = mix(nailAlbedo, mix(nailBed, warmIvory, 0.30), lunulaMask * 0.15);
                        nailAlbedo *= mix(0.991, 1.009, nailMicroRidge);
                    }

                    // Living RGB subsurface-scattered nailbed lighting matching Pass A finger/toe skin warmth
                    float nDotKey = dot(Nnail, Lkey);
                    float nDotFill = dot(Nnail, Lfill);
                    vec3 sssNailKey = vec3(0.62, 0.32, 0.16);
                    vec3 sssNailFill = vec3(0.46, 0.24, 0.13);
                    vec3 diffKeyNail = pow(max(clamp((vec3(nDotKey) + sssNailKey) / (vec3(1.0) + sssNailKey), 0.0, 1.0), vec3(0.0001)), vec3(0.90, 1.04, 1.18));
                    vec3 diffFillNail = pow(max(clamp((vec3(nDotFill) + sssNailFill) / (vec3(1.0) + sssNailFill), 0.0, 1.0), vec3(0.0001)), vec3(0.94, 1.04, 1.16));
                    vec3 nailColorAo = pow(vec3(nailAo), vec3(0.76, 1.00, 1.18));
                    vec3 nailSssGlow = mix(uSkinBase * vec3(1.06, 0.56, 0.48), vec3(0.94, 0.42, 0.36), 0.45);
                    float nailTerminator = exp(-abs(nDotKey - 0.02) * 3.4) * 0.26;

                    vec3 HkeyN = normalize(Lkey + V);
                    vec3 HfillN = normalize(Lfill + V);
                    // Crisp natural polished keratin clearcoat: tight studio catchlight + soft curved crown sheen
                    float specTight = pow(max(dot(Nnail, HkeyN), 0.0), mix(132.0, 176.0, uBetaRealismFlags3.w)) *
                                      (0.30 + uBetaRealismFlags3.w * (0.18 + 0.05 * nailMicroRidge));
                    float specBroad = pow(max(dot(Nnail, HkeyN), 0.0), 34.0) * 0.08 +
                                      pow(max(dot(Nnail, HfillN), 0.0), 56.0) * (0.10 + uBetaRealismFlags3.w * 0.06);
                    float nailFresnel = pow(clamp(1.0 - max(dot(Nnail, V), 0.0), 0.0, 1.0), 3.8) * (0.055 + uBetaRealismFlags3.w * 0.04);

                    vec3 nailLit = nailAlbedo * (0.28 + 0.06 * (Nnail.y * 0.5 + 0.5)) * nailColorAo +
                                   nailAlbedo * (diffKeyNail * 0.80 * vec3(1.03, 0.96, 0.92) + diffFillNail * 0.24 * vec3(0.98, 0.93, 0.90)) * (vec3(0.32) + 0.68 * nailColorAo) +
                                   nailSssGlow * nailTerminator * nailColorAo +
                                   vec3(1.0, 0.95, 0.92) * (specTight + specBroad + nailFresnel);
                    vec3 nailMapped = nailLit / (nailLit + vec3(0.76));
                    nailMapped = pow(clamp(nailMapped * 1.32, 0.0, 1.0), vec3(1.01));
                    float nailLuma = dot(nailMapped, vec3(0.299, 0.587, 0.114));
                    nailMapped = clamp(mix(vec3(nailLuma), nailMapped, 1.06), 0.0, 1.0);
                    gl_FragColor = vec4(nailMapped, 1.0);
                    return;
                }
                // PASS D: CUSTOMIZABLE SILKY LAYERED BOB HAIR (ANISOTROPIC SILK)
                if (uMaterialType > 2.5) {
                    float strandFlow = vMat.x;
                    float strandRib = vMat.y;
                    float hairAo = clamp(vMat.z, 0.35, 1.0);
                    float lockBias = vMat.w;

                    if (uBetaV5Flags.x > 0.5 || (uBetaV81Flags.w > 0.5 && uBetaV4FaceHair.x < 0.5)) {
                        float isV84HairC = uBetaV81Flags.w * (1.0 - uBetaV5Flags.x);
                        vec3 hp5 = vRestPos;
                        float uRad5 = strandRib + (vnoise3(vec3(strandRib * 12.0, strandFlow * 2.5, 1.7)) - 0.5) * 0.02;
                        float strandC5 = vnoise3(vec3(uRad5 * mix(52.0, 40.0, isV84HairC * (1.0 - uHeadOriginal)), strandFlow * 3.0, 2.3)) * 0.55 +
                                         vnoise3(vec3(uRad5 * mix(114.0, 86.0, isV84HairC * (1.0 - uHeadOriginal)), strandFlow * 4.5, 5.1)) * 0.45;
                        float poleFadeC5 = mix(1.0, smoothstep(0.03, 0.22, strandFlow), isV84HairC);
                        strandC5 = mix(0.5, strandC5, mix(poleFadeC5, 1.0, uHeadOriginal));
                        float clumpC84 = mix(0.5, vnoise3(vec3(uRad5 * 20.0, strandFlow * 1.1, 3.9)), poleFadeC5);
                        float clumpValleyC5 = mix(1.0, mix(0.76, 1.05, smoothstep(0.22, 0.66, clumpC84)), isV84HairC);
                        float crownFlowC5 = smoothstep(6.48, 6.96, hp5.y);
                        vec3 partOutC5 = normalize(vec3(hp5.x - 0.018, -0.34, hp5.z - 0.02) + vec3(0.001));
                        partOutC5 = normalize(mix(partOutC5, vec3(hp5.x - 0.008, -0.03, hp5.z - uBetaV5Flags.z + 0.163), uPortraitDetail));
                        vec3 baseFlowC5 = normalize(mix(vec3(0.0, -1.0, 0.0), partOutC5, crownFlowC5 * 0.84));
                        vec3 flowRefC5 = abs(dot(N, baseFlowC5)) < 0.94 ? baseFlowC5 : vec3(1.0, 0.0, 0.0);
                        vec3 Tc5 = normalize(flowRefC5 - N * dot(flowRefC5, N));
                        vec3 Bc5 = normalize(cross(N, Tc5));
                        vec3 Nc5 = normalize(N + Bc5 * ((strandC5 - 0.5) * 0.11));

                        vec3 albC5 = mix(uHairBase * mix(vec3(0.58, 0.54, 0.50), vec3(0.54, 0.54, 0.52), isV84HairC), uHairBase * mix(vec3(0.86, 0.80, 0.75), vec3(0.80, 0.82, 0.80), isV84HairC), smoothstep(0.10, 0.58, strandC5));
                        albC5 = mix(albC5, mix(uHairBase * mix(0.96, 0.90, isV84HairC), uHairHighlight * mix(0.82, 0.84, isV84HairC), 0.40), smoothstep(0.48, 0.92, strandC5) * 0.30);
                        float capAo5 = mix(clamp(hairAo * mix(0.86, 1.04, strandC5) * clumpValleyC5, 0.46, 1.0), clamp(hairAo * mix(0.86, 1.04, strandC5), 0.52, 1.0), uHeadOriginal);

                        vec3 Tk1c5 = normalize(Tc5 + Nc5 * (-0.075 + (strandC5 - 0.5) * 0.06));
                        vec3 Tk2c5 = normalize(Tc5 + Nc5 * 0.135);
                        vec3 HkeyC5 = normalize(Lkey + V);
                        vec3 HfillC5 = normalize(Lfill + V);
                        float sinTH1c5 = sqrt(max(1.0 - sq(dot(Tk1c5, HkeyC5)), 0.0001));
                        float sinTH2c5 = sqrt(max(1.0 - sq(dot(Tk2c5, HkeyC5)), 0.0001));
                        float sinTH2fc5 = sqrt(max(1.0 - sq(dot(Tk2c5, HfillC5)), 0.0001));
                        float dKeyC5 = clamp((dot(Nc5, Lkey) + 0.34) / 1.34, 0.0, 1.0);
                        float dFillC5 = clamp((dot(Nc5, Lfill) + 0.34) / 1.34, 0.0, 1.0);
                        float keyVisC5 = smoothstep(-0.24, 0.34, dot(Nc5, Lkey));
                        float specRc5 = mix(pow(sinTH1c5, mix(58.0, 84.0, isV84HairC)) *
                            mix(0.08 + 0.14 * strandC5, 0.11 + 0.28 * strandC5, isV84HairC) * keyVisC5 *
                            mix(1.0, smoothstep(0.18, 0.62, clumpC84), isV84HairC), pow(sinTH1c5, 58.0) * (0.08 + 0.14 * strandC5) * keyVisC5, uHeadOriginal);
                        float specTRTc5 = mix((pow(sinTH2c5, mix(16.0, 11.0, isV84HairC)) * mix(0.18, 0.22, isV84HairC) * keyVisC5 + pow(sinTH2fc5, 16.0) * 0.09), (pow(sinTH2c5, 16.0) * 0.18 * keyVisC5 + pow(sinTH2fc5, 16.0) * 0.09), uHeadOriginal);

                        vec3 capLit5 = albC5 * (0.24 + dKeyC5 * 0.76 + dFillC5 * 0.24) * capAo5 +
                                       mix(uHairHighlight, uHairSheen, 0.44) * specRc5 * capAo5 +
                                       uHairHighlight * specTRTc5 * 0.88 * capAo5;
                        capLit5 *= mix(vec3(1.0), mix(vec3(1.05, 0.985, 0.94), vec3(1.19, 0.945, 0.96), smoothstep(0.27, 0.40, uHairBase.g)), uPortraitDetail);
                        vec3 capMap5 = capLit5 / (capLit5 + vec3(0.72));
                        capMap5 = pow(clamp(capMap5 * 1.24, 0.0, 1.0), vec3(1.01));
                        gl_FragColor = vec4(capMap5, 1.0);
                        return;
                    }

                    if (uBetaV4FaceHair.x > 0.5) {
                        // v75.0 Coherent Radial Part-to-Tip Hair Cap: ZERO isotropic crown mottling/blotches!
                        // strandRib carries smooth radial part-angle u01 (0..1) radiating away from the side part.
                        vec3 hp = vRestPos;
                        float radialAngle = strandRib * 6.2831853;
                        float gentleFlowWave = sin(strandFlow * 7.5 + radialAngle * 3.0) * 0.04;
                        float uRad = strandRib + gentleFlowWave;
                        float clumpWave = 0.5 + 0.5 * sin(uRad * 26.0 * 6.2831853 + strandFlow * 1.6);
                        float fineWave1 = 0.5 + 0.5 * sin(uRad * 78.0 * 6.2831853 - strandFlow * 2.2);
                        float fineWave2 = 0.5 + 0.5 * cos(uRad * 148.0 * 6.2831853 + strandFlow * 2.8);
                        float fineSilkCap = fineWave1 * 0.58 + fineWave2 * 0.42;

                        // Coherent curved part-to-tip tangent & cross-strand normal ripples
                        float crownFlowV4 = smoothstep(6.48, 6.96, hp.y);
                        vec3 partOutV4 = normalize(vec3(hp.x - 0.135, -0.34, hp.z - 0.05) + vec3(0.001));
                        vec3 baseFlowV4 = normalize(mix(vec3(0.0, -1.0, 0.0), partOutV4, crownFlowV4 * 0.84));
                        vec3 flowRefV4 = abs(dot(N, baseFlowV4)) < 0.94 ? baseFlowV4 : vec3(1.0, 0.0, 0.0);
                        vec3 Tv4 = normalize(flowRefV4 - N * dot(flowRefV4, N));
                        vec3 Bv4 = normalize(cross(N, Tv4));
                        vec3 Ncap = normalize(N + Bv4 * ((clumpWave - 0.5) * 0.18 + (fineWave1 - 0.5) * 0.14 + (fineWave2 - 0.5) * 0.07));

                        // Clean subtle side-part scalp line on upper crown (smooth & organic, zero mottled blotches)
                        float partCurveX = 0.135 + (hp.y - 6.86) * 0.065;
                        float partDist = abs(hp.x - partCurveX);
                        float partZone = smoothstep(6.72, 6.95, hp.y) * smoothstep(-0.24, 0.22, hp.z) *
                                         smoothstep(0.28, 0.80, N.y + N.z * 0.50);
                        float partSliver = exp(-sq(partDist / 0.015)) * partZone;
                        float partRootShade = exp(-sq((partDist - 0.032) / 0.036)) * partZone;

                        float strandRichV4 = clamp(clumpWave * 0.36 + fineSilkCap * 0.46 + lockBias * 0.30, 0.0, 1.0);
                        vec3 capAlbedo = mix(uHairBase * 0.48, uHairBase, smoothstep(0.10, 0.52, strandRichV4));
                        capAlbedo = mix(capAlbedo, mix(uHairHighlight, uHairSheen, 0.22), smoothstep(0.48, 0.90, strandRichV4) * 0.46);
                        capAlbedo = mix(capAlbedo, uSkinBase * vec3(0.88, 0.80, 0.76), partSliver * 0.44);
                        float rootDarkV4 = mix(0.66, 1.07, smoothstep(0.0, 0.40, strandFlow));
                        float capAo = clamp(hairAo * mix(0.72, 1.06, clumpWave * 0.62 + fineSilkCap * 0.38) * (1.0 - partRootShade * 0.30), 0.26, 1.0);

                        vec3 Tk1v4 = normalize(Tv4 + Ncap * (-0.092 + (fineSilkCap - 0.5) * 0.10));
                        vec3 Tk2v4 = normalize(Tv4 + Ncap * (0.142 + (clumpWave - 0.5) * 0.08));
                        vec3 HkeyV4 = normalize(Lkey + V);
                        vec3 HfillV4 = normalize(Lfill + V);
                        float sinTH1v4 = sqrt(max(1.0 - sq(dot(Tk1v4, HkeyV4)), 0.0001));
                        float sinTH2v4 = sqrt(max(1.0 - sq(dot(Tk2v4, HkeyV4)), 0.0001));
                        float sinTH2fv4 = sqrt(max(1.0 - sq(dot(Tk2v4, HfillV4)), 0.0001));
                        float dKeyV4 = clamp((dot(Ncap, Lkey) + 0.28) / 1.28, 0.0, 1.0);
                        float dFillV4 = clamp((dot(Ncap, Lfill) + 0.28) / 1.28, 0.0, 1.0);
                        float keyVisV4 = smoothstep(-0.20, 0.34, dot(Ncap, Lkey));

                        float specRv4 = pow(sinTH1v4, 80.0) * (0.12 + 0.24 * fineSilkCap) * keyVisV4 * (1.0 - partSliver * 0.85);
                        float specTRTv4 = (pow(sinTH2v4, 22.0) * 0.17 * keyVisV4 + pow(sinTH2fv4, 20.0) * 0.08) * (0.56 + 0.44 * clumpWave) * (1.0 - partSliver * 0.70);
                        float rimV4 = pow(clamp(1.0 - max(dot(Ncap, V), 0.0), 0.0, 1.0), 2.70) * 0.13 * clamp(dot(Ncap, Lrim) * 0.5 + 0.5, 0.18, 1.0);

                        vec3 capLit = capAlbedo * rootDarkV4 * (0.20 + dKeyV4 * 0.78 + dFillV4 * 0.23) * capAo +
                                      mix(uHairHighlight, uHairSheen, 0.58) * specRv4 * capAo +
                                      uHairHighlight * specTRTv4 * 1.18 * capAo +
                                      mix(uHairHighlight, uHairSheen, 0.42) * rimV4 * (0.48 + 0.52 * capAo);
                        vec3 capMap = capLit / (capLit + vec3(0.72));
                        capMap = pow(clamp(capMap * 1.24, 0.0, 1.0), vec3(1.01));
                        gl_FragColor = vec4(capMap, 1.0);
                        return;
                    }

                    if (uBetaSoftHair > 0.5) {
                        // Beta 6: Exact baseline hair silhouette + fine strand-direction normal detail,
                        // subtle strand-to-strand highlight/color variation & silky broken-up dual sheen
                        vec3 hp = vRestPos;
                        float hEps = 0.0042;
                        vec3 strandFreq1 = vec3(124.0, 22.0, 124.0);
                        vec3 strandFreq2 = vec3(235.0, 42.0, 235.0);
                        float sC = vnoise3(hp * strandFreq1) * 0.62 + vnoise3(hp * strandFreq2) * 0.38;
                        float sX = vnoise3((hp + vec3(hEps, 0.0, 0.0)) * strandFreq1) * 0.62 +
                                   vnoise3((hp + vec3(hEps, 0.0, 0.0)) * strandFreq2) * 0.38;
                        float sY = vnoise3((hp + vec3(0.0, hEps, 0.0)) * strandFreq1) * 0.62 +
                                   vnoise3((hp + vec3(0.0, hEps, 0.0)) * strandFreq2) * 0.38;
                        float sZ = vnoise3((hp + vec3(0.0, 0.0, hEps)) * strandFreq1) * 0.62 +
                                   vnoise3((hp + vec3(0.0, 0.0, hEps)) * strandFreq2) * 0.38;
                        // v80.0 Classic Polish: seam-free radial crown strand coordinates eliminate mottled top-of-head spots!
                        float crownPatchW = smoothstep(6.48, 6.84, hp.y) * smoothstep(0.16, 0.66, N.y) * uBetaClassicFacePolish;
                        vec2 crownRel = vec2(hp.x - 0.145, hp.z - (uBetaV5Flags.z + 0.02));
                        float crownRad = length(crownRel);
                        vec2 crownDir = crownRel / max(crownRad, 0.045);
                        vec3 sRawGrad = vec3(sC - sX, sC - sY, sC - sZ);
                        vec3 sTanGrad = sRawGrad - N * dot(sRawGrad, N);
                        vec3 Nhair = normalize(N + sTanGrad * mix(0.58, 0.24, crownPatchW));

                        float lockToneVar = vnoise3(hp * vec3(38.0, 8.5, 38.0));
                        if (crownPatchW > 0.01) {
                            float sRad = vnoise3(vec3(crownDir.x * 56.0, crownRad * 6.0 + hp.y * 5.0, crownDir.y * 56.0)) * 0.60 +
                                         vnoise3(vec3(crownDir.x * 114.0, crownRad * 10.0 + hp.y * 8.5, crownDir.y * 114.0)) * 0.40;
                            float lockRad = vnoise3(vec3(crownDir.x * 15.0, crownRad * 2.8 + hp.y * 2.4, crownDir.y * 15.0));
                            sC = mix(sC, sRad, crownPatchW);
                            lockToneVar = mix(lockToneVar, lockRad, crownPatchW);
                        }
                        float fineStrandTone = sC;
                        float lowlightMask = smoothstep(0.56, 0.22, lockToneVar * 0.58 + fineStrandTone * 0.42);
                        float highlightMask = smoothstep(0.52, 0.88, lockToneVar * 0.45 + fineStrandTone * 0.55);
                        float silkyBandB = 0.5 + 0.5 * sin(strandFlow * 18.0 + fineStrandTone * 5.2 + lockToneVar * 2.8);
                        float tipSoft = smoothstep(0.74, 1.0, strandFlow);

                        vec3 hairAlbedo = mix(uHairBase, uHairHighlight, clamp(strandRib * 0.22 + fineStrandTone * 0.44 + lockBias * 0.48, 0.0, 1.0));
                        hairAlbedo = mix(hairAlbedo, uHairBase * 0.76, lowlightMask * 0.34);
                        hairAlbedo = mix(hairAlbedo, mix(uHairHighlight, uHairSheen, 0.22), highlightMask * 0.28);
                        hairAlbedo *= mix(0.83, 1.07, smoothstep(0.0, 0.34, strandFlow) * (0.76 + 0.24 * silkyBandB));
                        hairAlbedo = mix(hairAlbedo, hairAlbedo * 1.04, tipSoft * 0.35);

                        // v74.0 Curved crown-part-to-tip flow tangent for natural anisotropic ribbon sheen
                        float crownFlowH = smoothstep(6.58, 6.94, hp.y);
                        vec3 partOutH = normalize(vec3(hp.x - 0.145, -0.34, hp.z - 0.04) + vec3(0.001));
                        vec3 baseFlowH = normalize(mix(vec3(0.0, -1.0, 0.0), partOutH, crownFlowH * 0.78));
                        vec3 flowRef = abs(dot(Nhair, baseFlowH)) < 0.94 ? baseFlowH : vec3(1.0, 0.0, 0.0);
                        vec3 Tstrand = normalize(flowRef - Nhair * dot(flowRef, Nhair));
                        float dKeyH = clamp((dot(Nhair, Lkey) + 0.28) / 1.28, 0.0, 1.0);
                        float dFillH = clamp((dot(Nhair, Lfill) + 0.30) / 1.30, 0.0, 1.0);
                        vec3 HkeyH = normalize(Lkey + V);
                        vec3 HfillH = normalize(Lfill + V);

                        vec3 Nsheen1 = normalize(Nhair + Tstrand * (-0.08 + (fineStrandTone - 0.5) * 0.10));
                        vec3 Nsheen2 = normalize(Nhair + Tstrand * (0.11 + (lockToneVar - 0.5) * 0.08));
                        float strandBreakup = 0.52 + 0.48 * smoothstep(0.24, 0.84, fineStrandTone);
                        float primarySheen = pow(max(dot(Nsheen1, HkeyH), 0.0), 54.0) * (0.12 + 0.16 * strandBreakup) * (1.0 - tipSoft * 0.24);
                        float secondarySheen = (pow(max(dot(Nsheen2, HkeyH), 0.0), 20.0) * 0.09 +
                                                pow(max(dot(Nsheen2, HfillH), 0.0), 20.0) * 0.06) * (0.72 + 0.28 * lockToneVar);
                        float rimSheen = pow(clamp(1.0 - max(dot(Nhair, V), 0.0), 0.0, 1.0), 3.0) * 0.10 * clamp(dot(Nhair, Lrim) * 0.5 + 0.5, 0.2, 1.0);
                        float strandAo = clamp(hairAo * mix(0.84, 1.07, fineStrandTone), 0.30, 1.0);

                        vec3 hairLit = hairAlbedo * (0.26 + dKeyH * 0.72 + dFillH * 0.25) * strandAo +
                                       mix(uHairHighlight, uHairSheen, 0.55) * primarySheen * strandAo +
                                       uHairHighlight * secondarySheen * 1.05 * strandAo +
                                       mix(uHairHighlight, uHairSheen, 0.45) * 0.45 * rimSheen * strandAo;
                        if (uBetaRealismFlags1.x > 0.5) {
                            // v74.0 Volumetric Layered Hair: Natural Scalp Part Line, Deeper Macro Lock Clump Valleys,
                            // Anti-Repetitive 3-Scale Melanin Depth & Curved-Tangent Luminous Kajiya-Kay Silk Sheen
                            float macroClump = vnoise3(hp * vec3(24.0, 5.6, 24.0) + vec3(lockToneVar * 1.8, 0.0, 0.0));
                            float ultraFineStrand = vnoise3(hp * vec3(295.0, 48.0, 295.0));
                            if (crownPatchW > 0.01) {
                                float macroRad = vnoise3(vec3(crownDir.x * 10.5, crownRad * 2.2 + hp.y * 2.0, crownDir.y * 10.5) + vec3(lockToneVar * 1.2, 0.0, 0.0));
                                float ultraRad = vnoise3(vec3(crownDir.x * 145.0, crownRad * 13.0 + hp.y * 11.0, crownDir.y * 145.0));
                                macroClump = mix(macroClump, macroRad, crownPatchW);
                                ultraFineStrand = mix(ultraFineStrand, ultraRad, crownPatchW);
                            }
                            float clumpGroove = smoothstep(0.16, 0.80, macroClump);
                            float deepClumpAo = mix(mix(0.58, 0.78, uBetaV82Flags.w), 1.08, clumpGroove) * mix(0.84, 1.06, ultraFineStrand);

                            // Natural right-of-center scalp part line on the upper crown (subtle warm scalp peek + dark root crease)
                            float partCurveX = 0.145 + (hp.y - 6.85) * 0.08 + (macroClump - 0.5) * 0.024;
                            float partDist = abs(hp.x - partCurveX);
                            float partZone = smoothstep(6.72, 6.94, hp.y) * smoothstep(-0.22, 0.18, hp.z) *
                                             smoothstep(0.25, 0.78, N.y + N.z * 0.55);
                            float partSliver = exp(-sq(partDist / 0.018)) * partZone;
                            float partRootShadow = exp(-sq((partDist - 0.036) / 0.034)) * partZone;

                            // Rich natural strand-by-strand melanin color depth (deep lowlights + luminous warm highlights)
                            float strandRich = clamp(macroClump * 0.36 + fineStrandTone * 0.38 + ultraFineStrand * 0.26, 0.0, 1.0);
                            vec3 v28Albedo = mix(uHairBase * mix(0.46, 0.64, uBetaV82Flags.w), hairAlbedo, smoothstep(0.12, 0.56, strandRich));
                            v28Albedo = mix(v28Albedo, mix(uHairHighlight, uHairSheen, 0.22) * 1.10, smoothstep(0.50, 0.90, strandRich) * 0.48);
                            v28Albedo = mix(v28Albedo, uSkinBase * vec3(0.90, 0.82, 0.78), partSliver * 0.54);
                            float rootToTip = mix(0.68, 1.09, smoothstep(0.0, 0.44, strandFlow));
                            float v28Ao = clamp(strandAo * deepClumpAo * (1.0 - partRootShadow * 0.34), 0.22, 1.0);

                            // Luminous Silky Kajiya-Kay Anisotropic Specular: glossy brushed-silk crown ribbon!
                            float fiberShift = (fineStrandTone - 0.5) * 0.12 + (ultraFineStrand - 0.5) * 0.08;
                            vec3 Tk1 = normalize(Tstrand + Nhair * (-0.095 + fiberShift));
                            vec3 Tk2 = normalize(Tstrand + Nhair * (0.135 + (macroClump - 0.5) * 0.09));
                            float sinTH1 = sqrt(max(1.0 - sq(dot(Tk1, HkeyH)), 0.0001));
                            float sinTH2k = sqrt(max(1.0 - sq(dot(Tk2, HkeyH)), 0.0001));
                            float sinTH2f = sqrt(max(1.0 - sq(dot(Tk2, HfillH)), 0.0001));
                            float keyVisH = smoothstep(-0.22, 0.34, dot(Nhair, Lkey));
                            float specR = pow(sinTH1, 74.0) * (0.13 + 0.27 * smoothstep(0.20, 0.86, ultraFineStrand * 0.55 + fineStrandTone * 0.45)) * keyVisH * (1.0 - partSliver * 0.85);
                            float specTRT = (pow(sinTH2k, 20.0) * 0.18 * keyVisH + pow(sinTH2f, 18.0) * 0.09) * (0.54 + 0.46 * clumpGroove) * (1.0 - partSliver * 0.70);
                            float backHaloH = pow(clamp(1.0 - max(dot(Nhair, V), 0.0), 0.0, 1.0), 2.60) *
                                              (0.12 + 0.14 * clamp(dot(Nhair, Lrim) * 0.5 + 0.5, 0.15, 1.0));

                            hairLit = v28Albedo * rootToTip * (0.20 + dKeyH * 0.78 + dFillH * 0.24) * v28Ao +
                                      mix(uHairHighlight, uHairSheen, 0.54) * specR * v28Ao +
                                      uHairHighlight * specTRT * 1.18 * v28Ao +
                                      mix(uHairHighlight, uHairSheen, 0.42) * backHaloH * (0.45 + 0.55 * v28Ao);
                        }
                        vec3 hairMapped = hairLit / (hairLit + vec3(0.72));
                        hairMapped = pow(clamp(hairMapped * 1.24, 0.0, 1.0), vec3(1.01));
                        gl_FragColor = vec4(hairMapped, 1.0);
                        return;
                    }

                    // v74.0 Upgraded default opaque hair path: curved crown-part-to-tip Kajiya-Kay dual-lobe strand shading
                    vec3 hpDef = vRestPos;
                    float fineStrands = vnoise3(hpDef * vec3(72.0, 18.0, 72.0)) * 0.54 +
                                        vnoise3(hpDef * vec3(165.0, 34.0, 165.0)) * 0.46;
                    float macroDef = vnoise3(hpDef * vec3(24.0, 6.2, 24.0));
                    if (uBetaClassicFacePolish > 0.5) {
                        float crownDefW = smoothstep(6.48, 6.84, hpDef.y) * smoothstep(0.16, 0.66, N.y);
                        if (crownDefW > 0.01) {
                            vec2 cRelD = vec2(hpDef.x - 0.145, hpDef.z - (uBetaV5Flags.z + 0.02));
                            float cRadD = length(cRelD);
                            vec2 cDirD = cRelD / max(cRadD, 0.045);
                            fineStrands = mix(fineStrands, vnoise3(vec3(cDirD.x * 64.0, cRadD * 6.5 + hpDef.y * 5.0, cDirD.y * 64.0)), crownDefW);
                            macroDef = mix(macroDef, vnoise3(vec3(cDirD.x * 11.0, cRadD * 2.4 + hpDef.y * 2.0, cDirD.y * 11.0)), crownDefW);
                        }
                    }
                    float silkyBand = 0.5 + 0.5 * sin(strandFlow * 17.0 + fineStrands * 4.8);
                    vec3 hairAlbedo = mix(uHairBase * 0.58, uHairBase, smoothstep(0.12, 0.54, macroDef * 0.46 + fineStrands * 0.54));
                    hairAlbedo = mix(hairAlbedo, uHairHighlight, clamp(strandRib * 0.24 + fineStrands * 0.44 + lockBias * 0.42, 0.0, 1.0) * 0.74);
                    // Darker root warmth & lustrous sun-kissed mid-shaft depth
                    hairAlbedo *= mix(0.76, 1.08, smoothstep(0.0, 0.38, strandFlow) * (0.78 + 0.22 * silkyBand));

                    float crownFlowD = smoothstep(6.58, 6.94, hpDef.y);
                    vec3 partOutD = normalize(vec3(hpDef.x - 0.145, -0.34, hpDef.z - 0.04) + vec3(0.001));
                    vec3 baseFlowD = normalize(mix(vec3(0.0, -1.0, 0.0), partOutD, crownFlowD * 0.78));
                    vec3 flowRefDef = abs(dot(N, baseFlowD)) < 0.94 ? baseFlowD : vec3(1.0, 0.0, 0.0);
                    vec3 Tdef = normalize(flowRefDef - N * dot(flowRefDef, N));
                    vec3 Tk1d = normalize(Tdef + N * (-0.10 + (fineStrands - 0.5) * 0.12));
                    vec3 Tk2d = normalize(Tdef + N * (0.14 + (macroDef - 0.5) * 0.08));
                    float dKeyH = clamp((dot(N, Lkey) + 0.28) / 1.28, 0.0, 1.0);
                    float dFillH = clamp((dot(N, Lfill) + 0.30) / 1.30, 0.0, 1.0);
                    vec3 HkeyH = normalize(Lkey + V);
                    vec3 HfillH = normalize(Lfill + V);
                    float sinTH1d = sqrt(max(1.0 - sq(dot(Tk1d, HkeyH)), 0.0001));
                    float sinTH2d = sqrt(max(1.0 - sq(dot(Tk2d, HkeyH)), 0.0001));
                    float sinTH2fd = sqrt(max(1.0 - sq(dot(Tk2d, HfillH)), 0.0001));
                    float keyVisD = smoothstep(-0.20, 0.36, dot(N, Lkey));
                    float defClumpAo = clamp(hairAo * mix(mix(0.68, 0.82, uBetaV82Flags.w), 1.08, macroDef * 0.64 + fineStrands * 0.36), 0.26, 1.0);

                    float primarySheen = pow(sinTH1d, 82.0) * (0.10 + 0.18 * fineStrands) * keyVisD;
                    float secondarySheen = (pow(sinTH2d, 22.0) * 0.12 * keyVisD + pow(sinTH2fd, 20.0) * 0.07) * (0.58 + 0.42 * macroDef);
                    float rimSheen = pow(clamp(1.0 - max(dot(N, V), 0.0), 0.0, 1.0), 2.80) * 0.11 * clamp(dot(N, Lrim) * 0.5 + 0.5, 0.2, 1.0);

                    vec3 hairLit = hairAlbedo * (0.24 + dKeyH * 0.74 + dFillH * 0.25) * defClumpAo +
                                   mix(uHairHighlight, uHairSheen, 0.50) * primarySheen * defClumpAo +
                                   uHairHighlight * secondarySheen * 1.08 * defClumpAo +
                                   mix(uHairHighlight, uHairSheen, 0.40) * 0.48 * rimSheen * defClumpAo;
                    vec3 hairMapped = hairLit / (hairLit + vec3(0.72));
                    hairMapped = pow(clamp(hairMapped * 1.24, 0.0, 1.0), vec3(1.01));
                    gl_FragColor = vec4(hairMapped, 1.0);
                    return;
                }

                // PASS C (v74.0): CRYSTAL-CLEAR LIFELIKE EYES (ZERO CLOUDY/BLUISH HAZE)
                //                 Clean Warm Soft-White Sclera, True-Color Iris Stroma,
                //                 Velvet-Black Pupil, Crisp Catchlights & Wet Tear Meniscus
                if (uMaterialType > 1.5) {
                    float rawIrisR = vMat.x;
                    float rawAngle = vMat.y * 6.2831853;
                    float lidAo = clamp(vMat.z, 0.56, 1.0);

                    // Corneal refraction depth parallax: shifts iris plane subtly inward behind the curved crystal-clear cornea
                    vec2 irisDiskPos = vec2(cos(rawAngle), sin(rawAngle)) * rawIrisR;
                    float insideCornea = 1.0 - smoothstep(0.32, 0.42, rawIrisR);
                    vec3 tangentView = V - N * dot(V, N);
                    vec2 refractShift = -tangentView.xy * (0.034 * insideCornea * smoothstep(0.08, 0.36, 1.0 - rawIrisR));
                    vec2 refractedPos = irisDiskPos + refractShift;
                    // Leave a narrow rim of sclera visible as the iris approaches the lower lid.
                    float irisR = length(refractedPos) * (1.0 + 0.066 * uPortraitDetail);
                    float irisAngle = atan(refractedPos.y, refractedPos.x);

                    // Clean warm off-white sclera with natural subtle orbital curvature & soft vascular warmth
                    float eyeV83 = uBetaV82Flags.w;
                    float eyeV84 = uBetaV81Flags.w;
                    float eyeV81Or82 = max(uBetaV81Flags.x, max(uBetaV82Flags.y, eyeV83));
                    float eyeV82 = max(uBetaV82Flags.y, eyeV83);
                    float cornerWarm = smoothstep(0.42, 0.88, rawIrisR);
                    vec3 scleraBaseTint = mix(mix(vec3(0.985, 0.968, 0.948), mix(vec3(0.955, 0.935, 0.916), mix(vec3(0.958, 0.942, 0.928), mix(vec3(0.968, 0.955, 0.942), vec3(0.942, 0.922, 0.902), eyeV84), eyeV83), eyeV82), eyeV81Or82), mix(vec3(0.985, 0.968, 0.948), mix(vec3(0.955, 0.935, 0.916), mix(vec3(0.958, 0.942, 0.928), vec3(0.968, 0.955, 0.942), eyeV83), eyeV82), eyeV81Or82), uHeadOriginal);
                    vec3 scleraCol = mix(scleraBaseTint, vec3(0.86, 0.72, 0.69), cornerWarm * mix(0.44, mix(0.48, 0.34, eyeV83), eyeV81Or82));
                    float medialSideBase = smoothstep(0.06, 0.46, -sign(vRestPos.x) * cos(rawAngle));
                    float caruncleBase = smoothstep(0.52, 0.86, rawIrisR) * medialSideBase;
                    scleraCol = mix(scleraCol, vec3(0.87, 0.58, 0.55), caruncleBase * 0.50);

                    // Crisp dimensional true-color iris stroma: unmistakable color read at both close-up & full-body distance
                    float nIris = vnoise3(vRestPos * 96.0);
                    float nIrisFine = vnoise3(vRestPos * 168.0 + vec3(1.7, -2.3, 0.9));
                    float fiberA = 0.5 + 0.5 * sin(irisAngle * 30.0 + nIris * 5.0);
                    float fiberB = 0.5 + 0.5 * cos(irisAngle * 58.0 - irisR * 22.0 + nIrisFine * 3.2);
                    float radialFurrow = 0.5 + 0.5 * sin(irisAngle * 16.0 + nIris * 3.4);
                    vec3 deepIris = mix(uEyeBase * 0.52, uEyeLimbal, mix(0.38, mix(0.48, mix(0.54, 0.44, eyeV83), eyeV82), eyeV81Or82));
                    vec3 brightIris = min(uEyeBase * mix(1.32, mix(1.10, mix(1.05, mix(1.26, 1.06, eyeV84), eyeV83), eyeV82), eyeV81Or82), vec3(0.96));
                    float irisGrad = smoothstep(0.140, 0.335, irisR);
                    vec3 irisCol = mix(uEyeBase, deepIris, irisGrad * mix(0.56, mix(0.68, mix(0.72, 0.58, eyeV83), eyeV82), eyeV81Or82));
                    irisCol = mix(irisCol, brightIris, (fiberA * 0.36 + fiberB * 0.22) * mix(1.0, mix(0.82, mix(0.76, mix(0.94, 0.72, eyeV84), eyeV83), eyeV82), eyeV81Or82));

                    // Delicate wavy collarette stroma ring & radial iris crypt shadows
                    float collaretteR = 0.222 + 0.013 * sin(irisAngle * 11.0 + 1.1) + 0.007 * cos(irisAngle * 19.0);
                    float collaretteRing = exp(-sq((irisR - collaretteR) / 0.018));
                    float cryptVal = smoothstep(0.18, 0.82, radialFurrow * 0.62 + fiberA * 0.38);
                    vec3 collaretteTint = mix(brightIris, uEyeInner, 0.48);
                    irisCol = mix(irisCol * mix(0.80, 1.16, cryptVal), collaretteTint, collaretteRing * mix(0.44, 0.30, eyeV84));
                    irisCol = mix(irisCol, uEyeInner, (1.0 - smoothstep(0.128, 0.236, irisR)) * mix(0.56, 0.38, eyeV84));

                    // v75.0 / v76.0 / v80.0 / v81.0 / v82.0 / v83.0 / v84.0 Natural Photographic High-Definition Iris Calibration:
                    // v83 preserves luminous sapphire-blue; v84 calibrates a softer, cool blue-gray portrait iris matching reference!
                    float v45Eye = max(max(max(uBetaV4FaceHair.z, uBetaV5Flags.y), uBetaClassicFacePolish), eyeV81Or82);
                    float crispEye = max(max(uBetaV5Flags.y, uBetaClassicFacePolish), eyeV81Or82);
                    if (v45Eye > 0.5) {
                        float irisLuma = dot(irisCol, vec3(0.299, 0.587, 0.114));
                        float eyeSatKeep = mix(mix(0.70, 0.92, crispEye), mix(0.68, mix(0.62, mix(0.86, 0.48, eyeV84), eyeV83), eyeV82), eyeV81Or82);
                        irisCol = mix(vec3(irisLuma), irisCol, eyeSatKeep);
                        if (eyeV84 > 0.5) {
                            irisCol = mix(irisCol, vec3(irisLuma) * vec3(0.92, 0.97, 1.07), 0.22);
                        }
                        // High-definition 3rd-harmonic micro-stroma fibers & organic radial crypt depth
                        float fiberC = 0.5 + 0.5 * sin(irisAngle * 94.0 + irisR * 34.0 + nIrisFine * 4.5);
                        float deepCrypt = smoothstep(0.14, 0.86, radialFurrow * 0.48 + fiberB * 0.34 + fiberC * 0.18);
                        irisCol *= mix(mix(0.76, mix(0.68, mix(0.78, 0.82, eyeV84), eyeV83), eyeV81Or82), mix(1.20, mix(1.16, mix(1.13, mix(1.22, 1.12, eyeV84), eyeV83), eyeV82), eyeV81Or82), deepCrypt);
                        irisCol = mix(irisCol, brightIris, fiberC * mix(0.14, mix(0.08, mix(0.15, 0.08, eyeV84), eyeV83), eyeV81Or82) * max(uBetaClassicFacePolish, eyeV81Or82) * (1.0 - smoothstep(0.26, 0.35, irisR)));
                        vec3 warmCollarette = mix(uEyeInner, vec3(0.66, 0.53, 0.34), mix(mix(0.34, 0.40, crispEye), mix(0.48, mix(0.30, 0.22, eyeV84), eyeV83), eyeV81Or82));
                        irisCol = mix(irisCol, warmCollarette, collaretteRing * mix(mix(0.36, 0.44, crispEye), mix(0.48, mix(0.36, 0.24, eyeV84), eyeV83), eyeV81Or82));
                        if (eyeV81Or82 > 0.5) {
                            // Subtle natural radial color depth (cooler slate-navy periphery + gentle warm hazel-gold inner halo)
                            float innerHalo = exp(-sq((irisR - 0.172) / 0.032)) * (0.62 + 0.38 * nIris);
                            irisCol = mix(irisCol, vec3(0.46, 0.41, 0.31), innerHalo * mix(0.24, mix(0.28, mix(0.18, 0.14, eyeV84), eyeV83), eyeV82));
                            float outerDepth = smoothstep(0.240, 0.356, irisR);
                            irisCol *= mix(1.0, mix(0.78, mix(0.72, mix(0.84, 0.80, eyeV84), eyeV83), eyeV82), outerDepth);
                        }
                    }

                    // Crisp dark organic limbal ring framing the outer iris border
                    float limbalRad = mix(mix(mix(0.354, 0.362, max(uBetaClassicFacePolish, eyeV81Or82)), mix(0.370, 0.350, eyeV84), eyeV83), 0.376, uBetaV5Flags.y);
                    float limbalRing = exp(-sq((irisR - limbalRad) / mix(0.024, mix(0.028, mix(0.031, 0.025, eyeV83), eyeV82), eyeV81Or82)));
                    irisCol = mix(irisCol, uEyeLimbal, limbalRing * mix(0.86, mix(0.95, 0.88, eyeV83), v45Eye));

                    float inIris = 1.0 - smoothstep(mix(mix(mix(0.344, 0.352, max(uBetaClassicFacePolish, eyeV81Or82)), mix(0.360, 0.340, eyeV84), eyeV83), 0.366, uBetaV5Flags.y), mix(mix(mix(0.372, 0.380, max(uBetaClassicFacePolish, eyeV81Or82)), mix(0.386, 0.366, eyeV84), eyeV83), 0.394, uBetaV5Flags.y), irisR);
                    float inPupil = mix(1.0 - smoothstep(mix(0.118, 0.098, eyeV84), mix(0.142, 0.120, eyeV84), irisR), 1.0 - smoothstep(0.118, 0.142, irisR), uHeadOriginal);
                    // Crisp dark pupil border for unmistakable clarity at medium & far distance
                    float pupilEdgeShade = mix(exp(-sq((irisR - mix(0.144, 0.122, eyeV84)) / 0.016)) * mix(0.26, 0.34, max(uBetaClassicFacePolish, eyeV81Or82)), exp(-sq((irisR - 0.144) / 0.016)) * mix(0.26, 0.34, max(uBetaClassicFacePolish, eyeV81Or82)), uHeadOriginal);
                    if (uRefinedHead > 0.5) {
                        // A relaxed pupil under side light contracts slightly under the exam lamp.
                        float pupilRadius = mix(0.149, 0.169, uLightMode) - 0.020 * uPortraitDetail;
                        inPupil = 1.0 - smoothstep(pupilRadius - 0.012, pupilRadius + 0.012, irisR);
                        pupilEdgeShade = 0.28 * exp(-sq((irisR - pupilRadius - 0.016) / 0.024));
                    }
                    irisCol *= (1.0 - pupilEdgeShade);

                    // Realistic curved upper-eyelid cast shadow (balanced awake portrait overhang in v83/v84!)
                    float upperLidBand = mix(smoothstep(mix(mix(mix(0.50, 0.44, crispEye), 0.38, eyeV82), mix(0.44, 0.30, eyeV84), eyeV83), mix(0.88, 0.78, eyeV84), vMat.w), smoothstep(mix(mix(mix(0.50, 0.44, crispEye), 0.38, eyeV82), mix(0.44, 0.42, eyeV84), eyeV83), 0.88, vMat.w), uHeadOriginal);
                    float upperLidShadow = mix(mix(1.0, mix(mix(0.62, 0.54, crispEye), mix(0.48, mix(0.42, mix(0.56, 0.40, eyeV84), eyeV83), eyeV82), eyeV81Or82), upperLidBand), mix(1.0, mix(mix(0.62, 0.54, crispEye), mix(0.48, mix(0.42, mix(0.56, 0.52, eyeV84), eyeV83), eyeV82), eyeV81Or82), upperLidBand), uHeadOriginal);
                    // Gentle lower-lid rim AO + subtle scleral corner curvature shading
                    float lowerLidRimAo = 1.0 - smoothstep(0.76, 0.96, 1.0 - vMat.w) * mix(0.15, mix(0.24, 0.14, eyeV83), eyeV81Or82);
                    float scleraCornerAo = mix(1.0 - smoothstep(0.46, 0.90, rawIrisR) * (1.0 - inIris) * mix(0.24, mix(0.34, mix(0.22, 0.36, eyeV84), eyeV83), eyeV81Or82), 1.0 - smoothstep(0.46, 0.90, rawIrisR) * (1.0 - inIris) * mix(0.24, mix(0.34, 0.22, eyeV83), eyeV81Or82), uHeadOriginal);
                    if (rawIrisR > 0.54 && inIris < 0.999) {
                        float capillaryHint = smoothstep(0.54, 0.88, rawIrisR) * (1.0 - inIris) *
                            smoothstep(0.58, 0.86, vnoise3(vRestPos * 52.0 + vec3(2.1, -1.3, 0.7)));
                        scleraCol = mix(scleraCol, vec3(0.88, 0.68, 0.65), capillaryHint * mix(0.18, mix(0.24, 0.14, eyeV83), v45Eye));
                    }

                    // Color-faithful corneal refraction caustic crescent (soft blue-gray clarity in v84)
                    vec2 irisDir = vec2(cos(irisAngle), sin(irisAngle));
                    vec2 invLightXY = normalize(-Lkey.xy + vec2(0.0001));
                    float oppCrescent = smoothstep(-0.12, 0.86, dot(irisDir, invLightXY));
                    float midStroma = smoothstep(0.142, 0.202, irisR) * (1.0 - smoothstep(0.295, 0.362, irisR));
                    float causticBoost = inIris * (1.0 - inPupil) * oppCrescent * midStroma * (0.48 + 0.28 * fiberA) * (1.0 - upperLidBand * 0.34) * mix(1.0, mix(0.68, mix(0.62, mix(0.86, 0.42, eyeV84), eyeV83), eyeV82), eyeV81Or82);

                    // v85 portrait eye: muted blue-grey iris with darker outer stroma, softer off-white sclera,
                    // and a crisp contact shadow cast by the upper lid + lash line (removes the "sticker in a cutout" look)
                    float lidContact85 = 1.0;
                    float meniscus85 = 0.0;
                    float lidShade = 1.0;
                    float wetEdge = 0.0;
                    float tearDuct = 0.0;
                    float waterline = 0.0;
                    if (eyeV84 > 0.5 && uHeadOriginal < 0.5) {
                        float irisLuma85 = dot(irisCol, vec3(0.299, 0.587, 0.114));
                        irisCol = mix(vec3(irisLuma85) * vec3(0.93, 0.98, 1.04), irisCol, mix(0.66, 0.82, uRefinedHead));
                        irisCol *= mix(1.04, 0.80, smoothstep(0.24, 0.35, irisR));
                        scleraCol *= vec3(0.94, 0.925, 0.915);
                        if (uRefinedHead > 0.5) {
                            // Keep the iris shaded under the lid and let light gather in the lower stroma.
                            irisCol *= 0.78 + 0.21 * smoothstep(0.02, 0.25, -refractedPos.y) * midStroma;
                        }
                        float lnx85 = rawIrisR * cos(rawAngle);
                        float lny85 = rawIrisR * sin(rawAngle);
                        // The iris rotates inward for convergence. Use the globe centre for the lid shadow.
                        float orbitalX = sign(vRestPos.x) * lnx85;
                        if (uPortraitDetail > 0.5) {
                            orbitalX = (abs(vRestPos.x) / 1.254 - 0.252) / 0.138;
                        }
                        float uN85 = clamp(orbitalX * (0.138 / 0.128) / 0.94, -1.0, 1.0);
                        float tap85 = pow(max(1.0 - uN85 * uN85, 0.0), mix(0.72, 0.78, step(0.0, uN85)));
                        float upLidLny85 = (0.0420 + 0.0085 * uN85 + (0.0440 + 0.0030 * uN85) * tap85 - ${BlossomCraniofacialV84Builder.UPPER_LID_HOOD} * pow(1.0 - uN85 * uN85, 3.0) - 0.048) / 0.138;
                        float lowerTap85 = uRefinedHead > 0.5 ? pow(max(1.0 - uN85 * uN85, 0.0), mix(0.80, 0.84, step(0.0, uN85))) : tap85;
                        float loLidLny85 = (0.0420 + 0.0085 * uN85 - (0.0370 - 0.0040 * uN85) * lowerTap85 - 0.048) / 0.138;
                        // Follow the upper lid down to the lower margin during a blink.
                        upLidLny85 = mix(upLidLny85, loLidLny85, uPortraitDetail * uBetaRealismPose.w);
                        // visible lid edges sit inside the cut curves by the rolled lid thickness (measured: -0.065 / +0.037)
                        float belowUp85 = max(upLidLny85 - 0.065 - lny85, 0.0);
                        float aboveLo85 = max(lny85 - loLidLny85 - 0.037, 0.0);
                        lidContact85 = (1.0 - 0.56 * exp(-belowUp85 / 0.055) - 0.22 * exp(-belowUp85 / 0.22)) *
                                       (1.0 - 0.34 * exp(-aboveLo85 / 0.050)) *
                                       (1.0 - 0.20 * smoothstep(0.55, 0.92, abs(uN85)));
                        // the globe turns away toward both canthi: whites a touch brighter beside the iris, darker at the corners
                        scleraCol *= mix(1.03, 0.86, smoothstep(0.30, 0.92, abs(uN85)));
                        if (uRefinedHead > 0.5) {
                            // Warm reflected light at the canthi, with a soft shadow under both lids.
                            float corner = smoothstep(0.42, 0.92, abs(uN85));
                            scleraCol *= mix(vec3(0.88, 0.84, 0.81), vec3(0.87, 0.72, 0.66), max(corner, cornerWarm));
                            lidContact85 *= 1.0 - 0.23 * exp(-aboveLo85 / 0.105);
                            irisCol *= 1.0 - 0.45 * exp(-belowUp85 / 0.16);
                        }
                        if (uPortraitDetail > 0.5) {
                            // An overhanging upper lid casts a penumbra across both sclera and iris.
                            lidShade = smoothstep(0.0, 0.24, belowUp85);
                            tearDuct = smoothstep(0.47, 0.86, -uN85);
                            // Reflected lower lid is warm along its length. Only a thin, broken
                            // line catches the key light, fading out towards the corners.
                            wetEdge = exp(-sq((aboveLo85 - 0.026) / 0.009)) * (1.0 - smoothstep(0.43, 0.91, abs(uN85))) *
                                smoothstep(0.26, 0.80, nIrisFine) * (1.0 - uBetaRealismPose.w);
                            waterline = (1.0 - smoothstep(0.0, 0.060, aboveLo85)) * (1.0 - smoothstep(0.55, 0.95, abs(uN85)));
                            float corner = smoothstep(0.54, 0.98, abs(uN85));
                            lidContact85 = (0.27 + 0.73 * lidShade) * (1.0 - 0.36 * corner - 0.26 * waterline);
                            scleraCol *= mix(vec3(0.98, 0.98, 1.0), vec3(0.95, 0.77, 0.73), corner);
                            // Use the existing iris samples to vary the collar, keeping the iris
                            // colour setting visible in both the bright and shaded halves.
                            float collar = smoothstep(0.12, 0.21, irisR) * (1.0 - smoothstep(0.21, 0.29, irisR));
                            irisCol = mix(irisCol, uEyeInner, 0.30 * collar * nIrisFine);
                            // A soft limbus, uneven radial fibres and a warmer ring near the pupil.
                            inIris = 1.0 - smoothstep(0.324, 0.385, irisR + (nIrisFine - 0.5) * 0.021);
                            irisCol = mix(irisCol, uEyeInner * 0.62, 0.27 * (1.0 - smoothstep(0.14, 0.28, irisR)));
                            irisCol *= (0.88 + 0.23 * nIrisFine) * (0.91 + 0.14 * fiberB);
                        }
                        // wet tear meniscus riding on the visible lower-lid margin
                        meniscus85 = exp(-sq((aboveLo85 - 0.010) / 0.013)) * (1.0 - smoothstep(0.62, 0.95, abs(uN85)));
                    }
                    vec3 eyeAlbedo = mix(scleraCol, irisCol, inIris);
                    eyeAlbedo = mix(eyeAlbedo, vec3(0.006, 0.006, 0.008), inPupil);

                    float dKeyE = clamp((dot(N, Lkey) + 0.34) / 1.34, 0.0, 1.0);
                    float dFillE = clamp((dot(N, Lfill) + 0.30) / 1.30, 0.0, 1.0);
                    float irisGlow = inIris * (1.0 - inPupil) * smoothstep(0.18, 0.88, 1.0 - vMat.w) * mix(0.34, mix(0.17, mix(0.14, mix(0.24, 0.11, eyeV84), eyeV83), eyeV82), eyeV81Or82);

                    vec3 HkeyE = normalize(Lkey + V);
                    vec3 HfillE = normalize(Lfill + V);
                    // Crystal-clear optically curved corneal dome: crisp natural corneal reflections, ZERO milky washout!
                    float corneaZone = 1.0 - smoothstep(0.30, 0.42, rawIrisR);
                    vec3 corneaOffset = vec3(cos(rawAngle), sin(rawAngle), 0.18) * (rawIrisR * 0.23 * corneaZone);
                    vec3 Ncornea = normalize(N + corneaOffset);
                    float corneaGlint1 = pow(max(dot(Ncornea, HkeyE), 0.0), mix(380.0, 440.0, eyeV81Or82)) * mix(2.15, 2.35, eyeV81Or82) * (1.0 - upperLidBand * 0.24);
                    float corneaGlint2 = pow(max(dot(Ncornea, HfillE), 0.0), 240.0) * mix(0.56, 0.48, eyeV81Or82);
                    vec3 HrimE = normalize(normalize(vec3(0.42, 0.40, 0.80)) + V);
                    float extraCatchlight = pow(max(dot(Ncornea, HrimE), 0.0), 340.0) * mix(0.58, 0.46, eyeV81Or82) * corneaZone * (1.0 - upperLidBand * 0.32);

                    // v75.0 / v76.0 / v80.0 / v81.0 / v82.0 Studio Softbox Window Corneal Reflection + subtle upper-lash reflection bars
                    float windowReflection = 0.0;
                    if (v45Eye > 0.5) {
                        vec3 Rcornea = reflect(-V, Ncornea);
                        // Primary upper-left studio window softbox mapped in reflection vector space
                        vec2 winUV = (Rcornea.xy - vec2(-0.24, mix(0.26, 0.16, uRefinedHead))) / vec2(0.17, 0.13);
                        float winBox = (1.0 - smoothstep(0.72, 1.04, abs(winUV.x))) *
                                       (1.0 - smoothstep(0.72, 1.04, abs(winUV.y))) *
                                       smoothstep(0.35, 0.72, Rcornea.z);
                        // Delicate upper-eyelash reflection silhouettes crossing the upper edge of the window catchlight
                        float lashRefBars = 1.0 - smoothstep(0.10, 0.72, winUV.y) *
                                            smoothstep(0.52, 0.84, 0.5 + 0.5 * sin(winUV.x * 19.0 + winUV.y * 4.5)) * 0.55;
                        // Secondary warm fill reflection dot on opposite lower-right corneal arc
                        vec2 fillUV = (Rcornea.xy - vec2(0.28, -0.14)) / vec2(0.08, 0.06);
                        if (uRefinedHead > 0.5) {
                            // A small diffused reflection follows the cornea without covering the pupil.
                            winBox = 2.15 * exp(-4.9 * dot(winUV, winUV)) * smoothstep(0.35, 0.72, Rcornea.z);
                            fillUV *= 1.15;
                        }
                        float fillBox = (1.0 - smoothstep(0.60, 1.0, length(fillUV))) * smoothstep(0.35, 0.72, Rcornea.z);
                        // Subtle broad wet corneal environment dome sheen (zero cloudiness over dark pupil)
                        float wetDomeEnv = pow(clamp(1.0 - max(dot(Ncornea, V), 0.0), 0.0, 1.0), 3.6) *
                                           smoothstep(0.05, 0.55, Rcornea.y) * mix(0.14, 0.16, eyeV81Or82) * (1.0 - inPupil * 0.72);
                        windowReflection = (winBox * lashRefBars * mix(1.18, 1.24, eyeV81Or82) + fillBox * 0.42 + wetDomeEnv) *
                                           corneaZone * (1.0 - upperLidBand * 0.55);
                    }

                    // Ultra-subtle warm-neutral grazing moisture rim only (zero blue fog, suppressed over dark pupil!)
                    float cleanGrazingRim = pow(clamp(1.0 - max(dot(Ncornea, V), 0.0), 0.0, 1.0), 5.5) * 0.038 *
                                            (1.0 - inPupil * 0.94) * (1.0 - upperLidBand * 0.55);

                    // Clean glistening wet tear-line meniscus along the lower eyelid margin
                    float meniscusBand = exp(-sq(((1.0 - vMat.w) - 0.70) / 0.040));
                    float wetTearLine = meniscusBand * (
                        0.46 * pow(max(dot(N, HkeyE), 0.0), 96.0) +
                        0.18 * pow(max(dot(N, HfillE), 0.0), 64.0)
                    );

                    float eyeOccBase = lidAo * upperLidShadow * lowerLidRimAo * scleraCornerAo;
                    float eyeOcc = mix(eyeOccBase * lidContact85, eyeOccBase, uHeadOriginal);
                    // Refined head: lift the stacked lid occlusion on the sclera so the whites read clean, not grey,
                    // but keep the crisp lid contact shadow on top of the lift
                    eyeOcc = mix(eyeOcc, pow(eyeOccBase, 0.62) * lidContact85, eyeV84 * (1.0 - uHeadOriginal) * (1.0 - inIris));
                    wetTearLine = mix(wetTearLine, meniscus85 * (0.10 + 0.42 * pow(max(dot(N, HkeyE), 0.0), 32.0) + 0.16 * pow(max(dot(N, HfillE), 0.0), 24.0)),
                                      eyeV84 * (1.0 - uHeadOriginal));
                    vec3 causticTint = mix(brightIris * mix(1.34, mix(1.08, 1.24, crispEye), v45Eye), uEyeInner * 1.18, 0.34) * causticBoost;
                    vec3 cleanWarmAmbient = vec3(0.36, 0.345, 0.33) * (1.0 - inPupil * 0.94);
                    vec3 globe = eyeAlbedo * (cleanWarmAmbient + vec3(dKeyE * 0.68 + dFillE * 0.22 + irisGlow)) * eyeOcc;
                    vec3 eyeLit = globe +
                                  causticTint * (0.50 + 0.50 * eyeOcc) +
                                  vec3(1.0, 0.985, 0.965) * cleanGrazingRim +
                                  vec3(1.0, 0.995, 0.99) * (corneaGlint1 + corneaGlint2 + extraCatchlight + windowReflection + wetTearLine * mix(1.0, 0.52, uRefinedHead));
                    if (uRefinedHead > 0.5) {
                        // Soft reflected light from the lids keeps the corners from going black.
                        eyeLit += vec3(0.115, 0.060, 0.045) * cornerWarm * (1.0 - eyeOcc);
                    }
                    if (uPortraitDetail > 0.5) {
                        // Shape the reflected light panel in corneal space. The top lid occludes its upper edge.
                        vec3 reflected = reflect(-V, Ncornea);
                        vec2 panel = (reflected.xy - vec2(-0.21 - 0.09 * uLightMode, 0.12)) / vec2(0.094, 0.078);
                        float window = (1.0 - smoothstep(0.53, 1.20, length(panel))) * smoothstep(0.35, 0.76, reflected.z);
                        float sky = exp(-sq((reflected.y - 0.08) / 0.25)) * corneaZone;
                        float visibility = smoothstep(0.0, 0.47, lidShade);
                        float strip = (1.0 - smoothstep(0.54, 1.00, length(panel * vec2(1.6, 1.0) - vec2(2.6, 0.25)))) *
                                      smoothstep(0.35, 0.76, reflected.z);
                        float glint = (window * 1.10 + strip * 0.22 + 0.30 * corneaGlint1 + 0.28 * extraCatchlight +
                                       0.17 * corneaGlint2 + 0.28 * windowReflection) * visibility;
                        vec3 wet = vec3(0.97, 0.985, 1.0) * (glint + 0.052 * sky + 0.68 * wetTearLine + 0.15 * wetEdge);
                        globe += causticTint * (0.26 + 0.44 * eyeOcc) + vec3(0.067, 0.031, 0.024) * cornerWarm;
                        // Blend into the lacrimal tissue and the moist line of the lower eyelid.
                        vec3 lidBounce = mix(uSkinShadow, uMucosaDeep, 0.47) * (0.38 + 0.17 * dKeyE);
                        eyeLit = mix(globe, lidBounce, max(tearDuct, 0.46 * waterline)) + wet;
                    }
                    vec3 eyeMapped = eyeLit / (eyeLit + vec3(0.68));
                    eyeMapped = pow(clamp(eyeMapped * 1.24, 0.0, 1.0), vec3(1.01));
                    gl_FragColor = vec4(eyeMapped, 1.0);
                    return;
                }

                // PASS B: SUBTLE DARK DRAPED CLINICAL EXAM CUSHION (MATTE LINEN)
                if (uMaterialType > 0.5) {
                    float clothAo = clamp(vMat.z, 0.14, 1.0);
                    float foldShade = clamp(vMat.w, 0.0, 1.0);
                    float weaveX = 0.5 + 0.5 * sin(vWorldPos.x * 155.0 + vWorldPos.z * 40.0);
                    float weaveY = 0.5 + 0.5 * sin(vWorldPos.y * 155.0 + vWorldPos.z * 40.0);
                    float weave = mix(0.92, 1.08, weaveX * 0.5 + weaveY * 0.5);
                    // Fade the weave before its threads become a moving grid in wide views.
                    float clothPixel = uPixelSlope / max(gl_FragCoord.w * abs(dot(N, V)), 0.0001);
                    weave = mix(weave, 1.0, uPortraitDetail * smoothstep(0.006, 0.018, clothPixel));
                    float linenMottle = vnoise3(vWorldPos * 9.5);

                    vec3 drapeBase = vec3(0.155, 0.132, 0.148) * weave * mix(0.90, 1.12, linenMottle * 0.65 + foldShade * 0.35);
                    float topMask = (uAllFoursMode > 0.5) ? smoothstep(-0.20, -0.62, N.z) : smoothstep(0.20, 0.62, N.z);
                    if (topMask > 0.001) {
                        float cx = vWorldPos.x;
                        float cy = vWorldPos.y;
                        float acx = abs(cx);

                        // v50.0 Solved-joint foot/heel & lower-leg/calf contact shadows (always track live leg IK, zero stale rest patch)
                        float lHClear = max(uLeftHeelShadow.z, 0.0);
                        float lHSpread = 1.0 + lHClear * 0.55;
                        float shHeelL = exp(-sq((cx - uLeftHeelShadow.x) / (0.46 * lHSpread)) - sq((cy - uLeftHeelShadow.y) / (0.64 * lHSpread))) * 0.46 * exp(-lHClear * 2.2);
                        float rHClear = max(uRightHeelShadow.z, 0.0);
                        float rHSpread = 1.0 + rHClear * 0.55;
                        float shHeelR = exp(-sq((cx - uRightHeelShadow.x) / (0.46 * rHSpread)) - sq((cy - uRightHeelShadow.y) / (0.64 * rHSpread))) * 0.46 * exp(-rHClear * 2.2);

                        float lCClear = max(uLeftCalfShadow.z, 0.0);
                        float lCSpread = 1.0 + lCClear * 0.42;
                        vec2 lRel = vec2(cx - uLeftCalfShadow.x, cy - uLeftCalfShadow.y);
                        vec2 lDir = vec2(uLeftHeelShadow.w, uLeftCalfShadow.w);
                        float lAlong = dot(lRel, lDir) / (1.08 * lCSpread);
                        float lAcross = (-lRel.x * lDir.y + lRel.y * lDir.x) / (0.46 * lCSpread);
                        float shCalfL = exp(-(lAlong * lAlong + lAcross * lAcross)) * 0.34 * exp(-lCClear * 1.45);

                        float rCClear = max(uRightCalfShadow.z, 0.0);
                        float rCSpread = 1.0 + rCClear * 0.42;
                        vec2 rRel = vec2(cx - uRightCalfShadow.x, cy - uRightCalfShadow.y);
                        vec2 rDir = vec2(uRightHeelShadow.w, uRightCalfShadow.w);
                        float rAlong = dot(rRel, rDir) / (1.08 * rCSpread);
                        float rAcross = (-rRel.x * rDir.y + rRel.y * rDir.x) / (0.46 * rCSpread);
                        float shCalfR = exp(-(rAlong * rAlong + rAcross * rAcross)) * 0.34 * exp(-rCClear * 1.45);

                        float solvedLegContact = clamp(max(max(shHeelL, shHeelR), max(shCalfL, shCalfR)), 0.0, 0.54);

                        if (uAllFoursMode > 0.5) {
                            // All-Fours table contact shadows: live knees & shins (in solvedLegContact) + planted palms
                            float shPalmL = exp(-sq((cx - uLeftWristPos.x) / 0.44) - sq((cy - (uLeftWristPos.y + 0.34)) / 0.58)) * 0.42;
                            float shPalmR = exp(-sq((cx - uRightWristPos.x) / 0.44) - sq((cy - (uRightWristPos.y + 0.34)) / 0.58)) * 0.42;
                            float totalContact = clamp(max(solvedLegContact, max(shPalmL, shPalmR)), 0.0, 0.54) * topMask;
                            clothAo = clamp(clothAo * (1.0 - totalContact), 0.12, 1.0);
                        } else if (uBetaRealismFlags1.w > 0.5) {
                            // v27.0 + v50.0 Soft Contact Shadows & Cushion Weight Grounding:
                            float spreadPose = uBetaRealismPose.x;

                            float shHead = (cy > 2.1 && acx < 4.5) ? exp(-sq(cx / 0.88) - sq((cy - 6.38) / 0.84)) * 0.44 : 0.0;
                            float shHair = (cy > 2.2 && cy < 9.1 && acx < 3.5) ? exp(-sq((acx - 0.72) / 0.55) - sq((cy - 5.62) / 0.68)) * 0.26 : 0.0;
                            float shBack = (cy > -4.4 && acx < 6.4) ? exp(-sq(cx / 1.28) - sq((cy - 3.35) / 1.55)) * 0.38 : 0.0;
                            float shGlute = (cy > -5.1 && cy < 4.2 && acx < 5.0) ? exp(-sq((acx - 0.52) / 0.88) - sq((cy + 0.48) / 0.92)) * 0.46 : 0.0;
                            float shArms = 0.0;
                            if (uPortraitDetail > 0.5) {
                                vec2 p = vWorldPos.xy;
                                float shoulderZ = mattressZFrag(4.54) + 0.52;
                                float upper = max(armShadow(p, vec3(-1.34, 4.40, shoulderZ), uLeftElbowPos, 0.36, 0.30),
                                                  armShadow(p, vec3( 1.34, 4.40, shoulderZ), uRightElbowPos, 0.36, 0.30));
                                float lower = max(armShadow(p, uLeftElbowPos, uLeftWristPos, 0.30, 0.18),
                                                  armShadow(p, uRightElbowPos, uRightWristPos, 0.30, 0.18));
                                shArms = max(upper, lower);
                            } else {
                                float armGround = 1.0 - spreadPose * 0.86;
                                shArms = exp(-sq((acx - 1.92) / 0.48) - sq((cy - 1.75) / 1.38)) * 0.30 * armGround;
                            }
                            float totalContact = clamp(max(max(shHead, shHair), max(max(shBack, shGlute), max(shArms, solvedLegContact))), 0.0, 0.54) * topMask;
                            clothAo = clamp(clothAo * (1.0 - totalContact), 0.10, 1.0);

                            // Subtle radial tension micro-creases around gluteal & shoulder weight wells
                            float wellDist = min(length(vec2((acx - 0.62) * 0.9, (cy + 0.50) * 0.85)),
                                                 length(vec2((acx - 0.75) * 0.85, (cy - 3.95) * 0.75)));
                            float tensionEnv = smoothstep(1.95, 0.65, wellDist) * smoothstep(0.28, 0.72, wellDist) * topMask;
                            if (tensionEnv > 0.0001) {
                                float tensionRipple = sin(wellDist * 18.0 + linenMottle * 2.6) * 0.036 * tensionEnv;
                                drapeBase *= (1.0 + tensionRipple);
                            }
                        } else {
                            // Even with extra realism contact shadows OFF, feet & calves still cast dynamic shadows from solved joints
                            clothAo = clamp(clothAo * (1.0 - solvedLegContact * topMask), 0.14, 1.0);
                        }
                    }
                    vec3 tableKeyDir = (uAllFoursMode > 0.5) ? Lfill : Lkey;
                    vec3 tableFillDir = (uAllFoursMode > 0.5) ? Lrim : Lfill;
                    float dKey = clamp((dot(N, tableKeyDir) + 0.18) / 1.18, 0.0, 1.0);
                    float dFill = clamp((dot(N, tableFillDir) + 0.22) / 1.22, 0.0, 1.0);
                    // Soft matte fabric grazing sheen (micro-fiber velvet scatter, zero glossy specular)
                    float clothSheen = pow(clamp(1.0 - max(dot(N, V), 0.0), 0.0, 1.0), 2.8) * 0.11;

                    vec3 drapeLit = drapeBase * (0.24 + dKey * 0.66 + dFill * 0.18) * clothAo +
                                    vec3(0.24, 0.20, 0.23) * clothSheen * clothAo;
                    vec3 drapeMapped = drapeLit / (drapeLit + vec3(0.74));
                    drapeMapped = pow(clamp(drapeMapped * 1.28, 0.0, 1.0), vec3(1.02));
                    float drapeAlpha = uDrapeAlpha;
                    if (drapeAlpha < 0.995) {
                        // Single-layer fade from beneath so the closed slab does not double-blend
                        drapeAlpha *= smoothstep(-0.08, 0.12, dot(normalize(vNormal), V));
                    }
                    gl_FragColor = vec4(drapeMapped, drapeAlpha);
                    return;
                }
                #endif
        """

        private val FRAGMENT_SHADER_PART_2 = """

                #ifndef SHADER_OPAQUE_NON_SKIN
                // -----------------------------------------------------------------
                // PASS A: LIVING SKIN & MUCOSA WITH RGB SUBSURFACE SCATTERING (SSS)
                // -----------------------------------------------------------------
                // Standard Beta v1 Seam D: clip anterior body mesh hole along a smooth per-fragment ovalR curve
                // instead of coarse Marching Cubes voxel stair-steps (disabled in Legacy Vulva mode).
                // Evaluated strictly in unposed bind-pose anterior pelvic coordinates (vBodyBindHole) so
                // posed limbs (e.g., strongly squeezed inner thighs passing in front of the pelvis) stay 100% opaque.
                #ifndef SHADER_NO_DISCARD
                if (uBetaSmoothBodyHole > 0.5 &&
                    vBodyBindHole.z > -0.92 &&
                    vBodyBindHole.w > -0.35 &&
                    abs(vBodyBindHole.x) < uSmoothBodyHoleOvalR &&
                    abs(vBodyBindHole.y) < uSmoothBodyHoleOvalR) {
                    float rawHoleR = length(vBodyBindHole.xy);
                    float effHoleEy = vBodyBindHole.y;
                    if (effHoleEy < 0.0) {
                        float holeLat = smoothstep(0.06, 0.62, abs(vBodyBindHole.x));
                        float holeRimRy = mix(0.908, 1.02, holeLat);
                        float holeOuterFade = smoothstep(0.62, 0.96, rawHoleR);
                        float holeRy = mix(1.02, holeRimRy, holeOuterFade);
                        effHoleEy = effHoleEy * (1.02 / holeRy);
                    }
                    float holeOvalR = length(vec2(vBodyBindHole.x, effHoleEy));
                    // v64.0 Seal posterior coccyx/lower-back Seam D hole: keep minHoleZ = -0.65 so only
                    // anterior/inferior sub-anal overhang covered by blossomVulvaPatchMesh is discarded,
                    // never posterior coccyx vertices at z <= -0.69 behind the patch!
                    float minHoleNz = (uInferiorGlutealReconcile > 0.5 && vBodyBindHole.y < -0.50) ? -0.35 : 0.04;
                    float minHoleZ = (uInferiorGlutealReconcile > 0.5 && vBodyBindHole.y < -0.50) ? -0.65 : -0.92;
                    if (vBodyBindHole.z > minHoleZ && vBodyBindHole.w > minHoleNz && holeOvalR < uSmoothBodyHoleOvalR) {
                        discard;
                    }
                }
                if (uVaginalCanal.x > 0.0) {
                    vec2 cq = (vRestPos.xy - vec2(uVaginalCanal.z, -0.21)) / uVaginalCanal.xy;
                    if (dot(cq, cq) < 1.0 && vRestPos.z < uVaginalCanal.w) discard;
                }
                #endif
                if (uDiagWeightHeatmap > 2.5) {
                    vec3 lineCol = (uDiagWeightHeatmap > 3.5) ? vec3(1.0, 0.14, 0.88) : vec3(0.92, 0.97, 1.0);
                    gl_FragColor = vec4(lineCol, 1.0);
                    return;
                }
                float mucosa = clamp(vMat.x, 0.0, 1.0);
                float wetness = clamp(vMat.y, 0.0, 1.0);
                float ao = clamp(vMat.z, 0.06, 1.0);
                float pigment = clamp(vMat.w, 0.0, 1.0);

                // Standard Beta v1 Seam E: two-pass alpha split for labiaHoodArchMesh outer ~20% skirt
                // (Pass 1 = opaque core writing depth; Pass 2 = depth-tested alpha-blended feathered perimeter).
                float archAlpha = clamp(vArchAlpha, 0.0, 1.0);
                #ifndef SHADER_NO_DISCARD
                if (uArchAlphaPass > 0.5 && uArchAlphaPass < 1.5 && archAlpha < 0.995) {
                    discard;
                }
                if (uArchAlphaPass > 1.5 && (archAlpha >= 0.995 || archAlpha < 0.004)) {
                    discard;
                }
                #endif

                // v29.0: Reconstruct unposed bind-pose body coordinates upfront so pelvic shading masks AND
                // thigh/knee landmarks evaluate in bind-pose space (preventing forward squeezed thighs from
                // picking up pelvic shading boundaries or hipCreaseZone cutouts!).
                bool isBodyMeshBind = (vBodyBindHole.z > -1.85);
                vec3 bindPos = isBodyMeshBind
                    ? vec3(vBodyBindHole.x * 0.64, vBodyBindHole.y * 1.02 - 0.06, vBodyBindHole.z)
                    : vRestPos;
                vec3 pelvicCoord = isBodyMeshBind ? bindPos : vRestPos;
                // Keep pelvic skin off the mons and off the lower back/outer buttocks (bind z < -0.95).
                float pelvicBindZGuard = isBodyMeshBind
                    ? (1.0 - smoothstep(0.42, 0.68, bindPos.z)) * smoothstep(-0.95, -0.55, bindPos.z)
                    : 1.0;

                float pelvicSkinZone = smoothstep(-1.32, -0.92, pelvicCoord.y) *
                                       (1.0 - smoothstep(0.92, 1.32, pelvicCoord.y)) *
                                       (1.0 - smoothstep(0.68, 1.08, abs(pelvicCoord.x))) *
                                       pelvicBindZGuard * (1.0 - mucosa) * uMeshSurfaceFlags.z;
                if (uAllFoursMode > 0.5) {
                    // On all fours the leg rig carries the skin round the vulva far from its bind pose, so the body
                    // (bind frame) and the vulva patch (rest frame) disagree about this zone where they meet: its
                    // tone and follicles stopped dead at the patch's edge, a lighter rectangle round the vulva and
                    // anus. Fade it out inside the patch's edge instead (the patch's rim lies at 0.88..1.0 of its
                    // ellipse here), and keep it off the body round it, so both sides meet at none.
                    vec2 patchE = isBodyMeshBind ? vBodyBindHole.xy : vec2(vRestPos.x / 0.64, (vRestPos.y + 0.06) / 1.02);
                    pelvicSkinZone *= 1.0 - smoothstep(0.62, 0.86, length(patchE));
                }

                // The stitch has weight one on both sides. The rig tapers it
                // to zero on the rigid jaw, so facial paint keeps its own coordinates.
                float cervicalSkin = uMeshSurfaceFlags.w * max(vBodyBindHole.w, 0.0);
                // The vulva's own skin (the patch round it) shades as the body's skin does outside the pelvic zone,
                // so it does not stand out lighter and pinker where it meets the body (its mucosa never does).
                float bodySurface = (1.0 - uMeshSurfaceFlags.x) *
                    max(max(uMeshSurfaceFlags.y, 1.0 - uMeshSurfaceFlags.z),
                        isBodyMeshBind ? 0.0 : uMeshSurfaceFlags.z * (1.0 - uIsGlansMesh));
                float bodySkin = uPortraitDetail * (bodySurface + cervicalSkin) *
                    (1.0 - pelvicSkinZone) * (1.0 - smoothstep(0.01, 0.10, mucosa));
                vec3 skinPos = mix(vRestPos, bindPos, bodySkin);
                float nMacro = vnoise3(skinPos * 3.8);
                float nMid = vnoise3(skinPos * 14.5);
                float nHemo = vnoise3(skinPos * 7.8 + vec3(4.3, -2.7, 1.9));
                float nMelanin = vnoise3(skinPos * 23.0 + vec3(-3.1, 5.4, 2.2));

                // Filter the high-frequency height field by projected size. At a
                // distance only its mean contributes to AO and roughness. Skip all
                // four finite-difference samples when the pores are subpixel.
                float pixelSpan = uPixelSlope / max(gl_FragCoord.w * max(0.35, abs(dot(N, V))), 0.0001);
                // Filter pigment before it aliases at full-figure distance. Keep
                // the broader blood-flow variations so the skin still has depth.
                float farSkin = bodySkin * smoothstep(0.012, 0.036, pixelSpan);
                nMelanin = mix(nMelanin, 0.5, 0.82 * farSkin);
                nMid = mix(nMid, 0.5, 0.38 * farSkin);
                float resolved = 1.0 - bodySkin * smoothstep(0.0025, 0.009, pixelSpan);
                float eps = 0.0034;
                float hC = 0.61 + 0.16 * pigment;
                vec3 rawGrad = vec3(0.0);
                if (resolved > 0.0) {
                    float w15 = vnoise3(skinPos * 15.0) * 4.2;
                    float w28 = vnoise3(skinPos * 28.0) * 3.4;
                    float center = skinDetailHeightFast(skinPos, mucosa, pigment, uStretch, w15, w28);
                    float hX = skinDetailHeightFast(skinPos + vec3(eps, 0.0, 0.0), mucosa, pigment, uStretch, w15, w28);
                    float hY = skinDetailHeightFast(skinPos + vec3(0.0, eps, 0.0), mucosa, pigment, uStretch, w15, w28);
                    float hZ = skinDetailHeightFast(skinPos + vec3(0.0, 0.0, eps), mucosa, pigment, uStretch, w15, w28);
                    rawGrad = (vec3(center) - vec3(hX, hY, hZ)) * resolved;
                    hC = mix(hC, center, resolved);
                }
                // Beta Lab "Tissue texture": follicles, pores and fine crinkle on the outer labia, mons and groin skin,
                // in place of the horizontal crease bands masked off above.
                float folH = 0.0;
                float folStub = 0.0;
                if (uVulvaRealism2.z > 0.5 && resolved > 0.0 && pelvicSkinZone > 0.01) {
                    float t0 = 0.0, tx = 0.0, ty = 0.0;
                    for (int sp = 0; sp < 3; sp++) {
                        vec3 q = skinPos + (sp == 1 ? vec3(0.0025, 0.0, 0.0) : (sp == 2 ? vec3(0.0, 0.0025, 0.0) : vec3(0.0)));
                        float crk = 1.0 - abs(2.0 * vnoise3(q * vec3(92.0, 58.0, 92.0) + vec3(7.1, 0.0, 3.3)) - 1.0);
                        float t = crk * crk * 0.40 + vnoise3(q * 260.0) * 0.18;
                        if (sp == 0) t0 = t; else if (sp == 1) tx = t; else ty = t;
                    }
                    // Rougher in some places than others, and not the same on both sides.
                    float tVar = 0.5 + vnoise3(skinPos * vec3(5.0, 3.6, 5.0) + vec3(8.3, 2.6, 4.1));
                    // Follicles: separate raised papules on a jittered grid, each its own size, some with a shaved hair.
                    // Laid on the plane the skin faces (front or side) on a tilted grid, so they never run in rows
                    // or smear into dashes down the sides of the hips. The plane is chosen in the rest pose, where
                    // skinPos lives: on all fours the posed vulva faces backwards, and the follicles vanished.
                    vec3 folG = vec3(0.0);
                    vec2 pw = clamp((abs(normalize(vRestNormal).zx) - 0.3) * 2.5, 0.0, 1.0);
                    pw /= max(1.0, pw.x + pw.y);
                    for (int pl = 0; pl < 2; pl++) {
                        float wpl = pl == 0 ? pw.x : pw.y;
                        vec2 fp = (pl == 0 ? skinPos.xy : skinPos.zy) * 66.0;
                        fp = vec2(0.88 * fp.x + 0.47 * fp.y, 0.88 * fp.y - 0.47 * fp.x);
                        vec2 fb = floor(fp - 0.5);
                        for (int k = 0; k < 4; k++) {
                            vec2 c = fb + vec2(mod(float(k), 2.0), floor(float(k) * 0.5));
                            float h1 = hash31(vec3(c, 7.3 + float(pl)));
                            float h2 = hash31(vec3(c, 19.1));
                            float h3 = hash31(vec3(c, 31.7));
                            vec2 d = fp - c - 0.5 - (vec2(h3, fract(h3 * 7.13 + h1)) - 0.5) * 0.7;
                            float r2 = 0.10 + 0.07 * h1;
                            float u = dot(d, d) / r2;
                            if (u < 1.0 && wpl > 0.01) {
                                float a = (1.0 - u) * (0.45 + 0.55 * h2) * wpl;
                                folH += a * (1.0 - u);
                                d = vec2(0.88 * d.x - 0.47 * d.y, 0.47 * d.x + 0.88 * d.y) * (4.0 * a / r2);
                                folG -= pl == 0 ? vec3(d, 0.0) : vec3(0.0, d.y, d.x);
                                folStub = max(folStub, step(0.86, h2) * (1.0 - smoothstep(0.03, 0.16, u)) * wpl);
                            }
                        }
                    }
                    rawGrad += vec3(t0 - tx, t0 - ty, 0.0) * (pelvicSkinZone * resolved * 1.45 * tVar);
                    rawGrad -= folG * (0.15 * pelvicSkinZone * resolved * (0.35 + 0.65 * tVar));
                    hC = mix(hC, hC * (0.91 + 0.16 * t0), pelvicSkinZone * resolved);
                }
                // Shaved underarms: the hair-bearing vault, laid out in rest space so it rides with the skin as the arm
                // lifts. Fine creases run front to back across it; up close the shaved follicles show as dark points.
                float axillaHair = 0.0;
                float axDots = 0.0;
                if (vRestPos.y > 3.45 && vRestPos.y < 4.40 && mucosa < 0.99) {
                    float axA = abs(vRestPos.x);
                    axillaHair = smoothstep(3.54, 3.76, vRestPos.y) * (1.0 - smoothstep(4.08, 4.30, vRestPos.y)) *
                        smoothstep(0.98, 1.10, axA) * (1.0 - smoothstep(1.40, 1.56, axA)) *
                        smoothstep(-1.60, -1.40, vRestPos.z) * (1.0 - smoothstep(-0.80, -0.56, vRestPos.z)) * (1.0 - mucosa);
                    axillaHair = clamp(axillaHair * (0.72 + 0.62 * vnoise3(vRestPos * vec3(6.0, 4.0, 6.0) + vec3(3.7, 1.1, 8.2))), 0.0, 1.0);
                    if (axillaHair > 0.01 && resolved > 0.0) {
                        float cr[4];
                        for (int sp = 0; sp < 4; sp++) {
                            vec3 q = skinPos + (sp == 1 ? vec3(0.003, 0.0, 0.0) : (sp == 2 ? vec3(0.0, 0.003, 0.0) : (sp == 3 ? vec3(0.0, 0.0, 0.003) : vec3(0.0))));
                            float r = 1.0 - abs(2.0 * vnoise3(q * vec3(70.0, 110.0, 28.0) + vec3(2.3, 0.0, 5.1)) - 1.0);
                            cr[sp] = r * r * 0.22;
                        }
                        rawGrad += vec3(cr[0] - cr[1], cr[0] - cr[2], cr[0] - cr[3]) * (axillaHair * resolved);
                    }
                    if (axillaHair > 0.01 && pixelSpan < 0.0036) {
                        // Jittered points in 3D: wherever the surface cuts one, a follicle, each its own size.
                        vec3 fp = skinPos * 105.0;
                        vec3 fb = floor(fp - 0.5);
                        for (int k = 0; k < 8; k++) {
                            vec3 c = fb + vec3(mod(float(k), 2.0), mod(floor(float(k) * 0.5), 2.0), floor(float(k) * 0.25));
                            float h1 = hash31(c + vec3(1.7, 0.0, 0.0));
                            vec3 d = fp - c - 0.5 - (vec3(h1, hash31(c + vec3(0.0, 9.3, 0.0)), hash31(c + vec3(0.0, 0.0, 23.1))) - 0.5) * 0.8;
                            float r2 = 0.026 + 0.022 * h1;
                            axDots = max(axDots, (1.0 - smoothstep(r2 * 0.35, r2, dot(d, d))) * (0.55 + 0.45 * fract(h1 * 13.7)));
                        }
                        axDots *= axillaHair * (1.0 - smoothstep(0.0020, 0.0036, pixelSpan));
                    }
                }
                // Beta Lab "Tissue texture": papillary grain and soft, irregular folds on the vestibule and inner
                // labia, so the mucosa reads as living tissue rather than a smooth, glassy shell.
                float mucoGrain = 0.5;
                float mucoWet = 0.5;
                float mucoTex = uVulvaRealism2.z * mucosa * (1.0 - uIsGlansMesh) * uMeshSurfaceFlags.z *
                    (1.0 - smoothstep(1.2, 2.0, vRestPos.y));
                if (mucoTex > 0.01) {
                    vec3 warp = vec3(vnoise3(skinPos * 21.0), vnoise3(skinPos * 21.0 + vec3(5.2, 1.3, 0.0)), 0.0) * 0.03;
                    float m0 = 0.0, mx = 0.0, my = 0.0;
                    for (int sp = 0; sp < 3; sp++) {
                        vec3 q = skinPos + (sp == 1 ? vec3(0.0018, 0.0, 0.0) : (sp == 2 ? vec3(0.0, 0.0018, 0.0) : vec3(0.0)));
                        float fold = 1.0 - abs(2.0 * vnoise3((q + warp) * vec3(70.0, 46.0, 70.0)) - 1.0);
                        float gran = vnoise3(q * 240.0) * 0.6 + vnoise3(q * 410.0 + vec3(2.3, 0.7, 1.1)) * 0.4;
                        float m = fold * fold * 0.55 + gran * 0.45;
                        if (sp == 0) m0 = m; else if (sp == 1) mx = m; else my = m;
                    }
                    float gStr = 0.55 + 0.9 * vnoise3(skinPos * 8.5 + vec3(3.1, 7.7, 1.4));
                    float mucoGain = mix(9.0, 6.8, step(0.5, uVulvaRefine.z));
                    rawGrad += vec3(m0 - mx, m0 - my, 0.0) * (mucoTex * mucoGain * gStr);
                    mucoGrain = m0;
                    mucoWet = vnoise3(skinPos * vec3(15.0, 10.0, 15.0) + vec3(9.3, 2.2, 5.0));
                }
                // Beta Lab "Tissue texture": fine, uneven creases across the inner tissue, faint at rest and clearer as the
                // labia are spread: wavy, broken and irregularly spaced, never even stripes across the skin.
                float stretchLine = 0.0;
                float stretchW = uVulvaRealism2.z * (1.0 - uVestDetail) * (0.55 + 0.45 * smoothstep(0.05, 0.60, uStretch)) * uMeshSurfaceFlags.z *
                    (1.0 - uIsGlansMesh) * smoothstep(0.30, 0.80, mucosa) * (1.0 - smoothstep(0.30, 0.42, abs(skinPos.x))) *
                    smoothstep(-0.62, -0.50, skinPos.y) * (1.0 - smoothstep(0.22, 0.34, skinPos.y)) *
                    (0.4 + 0.6 * smoothstep(0.03, 0.15, abs(skinPos.x)));
                if (stretchW > 0.01) {
                    // About 3 mm apart and under a millimetre wide, bent and broken by a slow warp so each crease
                    // wanders, forks and fades on its own.
                    vec3 sWarp = vec3(0.0, (vnoise3(skinPos * vec3(9.0, 5.0, 9.0) + vec3(2.7, 8.1, 0.4)) - 0.5) * 0.05, 0.0);
                    float s0 = 0.0, sx = 0.0, sy = 0.0;
                    for (int sp = 0; sp < 3; sp++) {
                        vec3 q = skinPos + sWarp + (sp == 1 ? vec3(0.002, 0.0, 0.0) : (sp == 2 ? vec3(0.0, 0.002, 0.0) : vec3(0.0)));
                        float r = 1.0 - abs(2.0 * vnoise3(q * vec3(6.5, 34.0, 6.5) + vec3(1.9, 0.0, 6.1)) - 1.0);
                        float dash = smoothstep(0.28, 0.56, vnoise3(q * vec3(9.0, 15.0, 9.0) + vec3(4.4, 1.0, 2.0))) *
                            smoothstep(0.12, 0.48, vnoise3(q * vec3(4.0, 7.0, 4.0) + vec3(0.7, 3.3, 9.1)));
                        float v = pow(r, 5.0) * dash;
                        if (sp == 0) s0 = v; else if (sp == 1) sx = v; else sy = v;
                    }
                    rawGrad += vec3(s0 - sx, s0 - sy, 0.0) * (stretchW * 26.0);
                    stretchLine = s0 * stretchW;
                }
                // Beta Lab "Vestibule detail" (vestDetail above); mucus pools in the grooves, so they shine more.
                float vestX0 = mix(0.11, mix(0.12, 0.24, uStretch), step(0.5, uVulvaRefine.w));
                float vestX1 = mix(0.21, mix(0.22, 0.36, uStretch), step(0.5, uVulvaRefine.w));
                float vestArchDamp = mix(1.0, 1.0 - smoothstep(0.15, 0.55, pigment), uIsLabiaArchMesh * step(0.5, uVulvaRefine.w));
                float vestW = uVestDetail * uMeshSurfaceFlags.z * (1.0 - uIsGlansMesh) * smoothstep(0.30, 0.80, mucosa) *
                    (1.0 - smoothstep(vestX0, vestX1, abs(skinPos.x))) * smoothstep(-0.47, -0.37, skinPos.y) *
                    (1.0 - smoothstep(0.15, 0.25, skinPos.y)) * vestArchDamp;
                vec4 vestTone = vec4(0.0);
                if (vestW > 0.01) {
                    vestTone = vestDetail(skinPos, uStretch, true);
                    float vhx = vestDetail(skinPos + vec3(0.0015, 0.0, 0.0), uStretch, false).x;
                    float vhy = vestDetail(skinPos + vec3(0.0, 0.0015, 0.0), uStretch, false).x;
                    float vestNormGain = mix(21.0, 14.5, step(0.5, uVulvaRefine.w));
                    rawGrad += vec3(vestTone.x - vhx, vestTone.x - vhy, 0.0) * (vestW * vestNormGain);
                    wetness = clamp(wetness + vestW * 0.22 * (0.45 - vestTone.x), 0.0, 1.0);
                }
                // Beta Lab "Tissue texture": gentle broad undulation, so wide stretches of skin and mucosa do not shade
                // as one even sheet with a single smooth highlight.
                float undW = uVulvaRealism2.z * uMeshSurfaceFlags.z * (1.0 - uIsGlansMesh) * max(mucoTex, pelvicSkinZone) * resolved;
                if (undW > 0.01) {
                    vec3 uf = vec3(11.0, 7.0, 11.0);
                    vec3 uo = vec3(3.3, 1.7, 8.2);
                    float u0 = vnoise3(skinPos * uf + uo);
                    float ux = vnoise3((skinPos + vec3(0.006, 0.0, 0.0)) * uf + uo);
                    float uy = vnoise3((skinPos + vec3(0.0, 0.006, 0.0)) * uf + uo);
                    rawGrad += vec3(u0 - ux, u0 - uy, 0.0) * (undW * mix(1.2, 6.0, mucosa));
                }
                float microFade = 1.0 - bodySkin * smoothstep(0.007, 0.018, pixelSpan);
                float nMicro = (microFade > 0.0001) ? mix(0.5, vnoise3(skinPos * 62.0), microFade) : 0.5;

                // Finer, velvety portrait skin micro-normal on face & chest (strictly isolated by anatomical mesh identity!)
                float allowHeadOrNeck = max(uMeshSurfaceFlags.x, uMeshSurfaceFlags.y);
                float isHeadRegion = smoothstep(5.40, 5.62, vRestPos.y) * uMeshSurfaceFlags.x;
                // Round 5 (refined v84): the flat 5.40-5.62 band cut across the underside of this head's chin, so the face
                // shading ended in a line along the jaw; fade instead from just below the jaw line (head-local submental
                // curve) down the neck to the stitch, so chin and jaw underside are all face and the change is spread
                if (uBetaV81Flags.w > 0.5 && uHeadOriginal < 0.5) {
                    float hxJ = clamp(abs(vRestPos.x) / (1.254 * 0.44), 0.0, 1.0);
                    float jawW = 6.39 + 1.254 * (-0.722 + 0.29 * hxJ * hxJ);
                    isHeadRegion = smoothstep(5.29, jawW - 0.02, vRestPos.y) * uMeshSurfaceFlags.x;
                }
                // Keep the shading transition fixed to the stitched material
                // coordinates when the lower neck moves with the torso.
                float neckY = skinPos.y;
                float submentalDown = (1.0 - smoothstep(5.66, 5.92, neckY)) * smoothstep(0.06, -0.44, N.y) * allowHeadOrNeck;
                float faceVelvet = mix(
                    smoothstep(5.25, 5.85, neckY),
                    smoothstep(4.55, 5.92, neckY) * (1.0 - submentalDown * 0.85),
                    uBetaSmoothNeckSeam
                ) * allowHeadOrNeck;
                float neckSkinBlend = mix(
                    isHeadRegion,
                    smoothstep(4.48, 5.92, neckY) * (1.0 - submentalDown * (1.0 - uBetaV82Flags.w)) * allowHeadOrNeck,
                    uBetaSmoothNeckSeam
                );
                float submentalFeatherZone = uBetaSmoothNeckSeam * (1.0 - uBetaV82Flags.w) * submentalDown *
                    smoothstep(4.78, 5.38, vRestPos.y) * (1.0 - smoothstep(5.80, 5.92, vRestPos.y)) *
                    (1.0 - smoothstep(0.42, 0.74, abs(vRestPos.x)));
                float isChestRegion = smoothstep(2.65, 3.10, vRestPos.y) * (1.0 - isHeadRegion) * uMeshSurfaceFlags.y;
                float dryPigmentMask = smoothstep(0.14, 0.48, pigment) * (1.0 - smoothstep(0.036, 0.052, wetness)) * isChestRegion;
                float nippleTipMask = smoothstep(0.58, 0.88, pigment) * (1.0 - smoothstep(0.036, 0.052, wetness)) * isChestRegion;
                float bumpGain = (mix(0.142, 0.052, mucosa) + pigment * 0.044 + pelvicSkinZone * 0.042) * (1.0 - faceVelvet * 0.36);
                vec3 tanGrad = rawGrad - N * dot(rawGrad, N);
                vec3 microGrad = tanGrad * (bumpGain / eps * 0.0058);
                float camDist = length(sitEye - vWorldPos);
                // v71.0 Fine portrait dermal pore & cheek micro-grain relief in close-up facial views
                // (prevents CGI-smooth forehead/cheeks while keeping pores super delicate & natural!)
                if (isHeadRegion > 0.01 && mucosa < 0.22 && camDist < 5.0) {
                    float closeFadeF = (1.0 - smoothstep(3.2, 5.0, camDist)) * isHeadRegion * (1.0 - smoothstep(0.06, 0.22, mucosa));
                    float fEps = 0.0019;
                    vec3 fP = vRestPos;
                    float fTzone = exp(-sq(abs(fP.x) / 0.26) - sq((fP.y - 6.32) / 0.28)) + 0.55;
                    float fC = vnoise3(fP * 225.0) * 0.54 + vnoise3(fP * 375.0) * 0.46;
                    float fX = vnoise3((fP + vec3(fEps, 0.0, 0.0)) * 225.0) * 0.54 + vnoise3((fP + vec3(fEps, 0.0, 0.0)) * 375.0) * 0.46;
                    float fY = vnoise3((fP + vec3(0.0, fEps, 0.0)) * 225.0) * 0.54 + vnoise3((fP + vec3(0.0, fEps, 0.0)) * 375.0) * 0.46;
                    float fZ = vnoise3((fP + vec3(0.0, 0.0, fEps)) * 225.0) * 0.54 + vnoise3((fP + vec3(0.0, 0.0, fEps)) * 375.0) * 0.46;
                    vec3 fRaw = vec3(fC - fX, fC - fY, fC - fZ);
                    vec3 fTan = fRaw - N * dot(fRaw, N);
                    microGrad += fTan * (0.145 * fTzone * closeFadeF);
                }
                // v71.0 Close-up dermal micro-pore & fine skin-grain cross-hatch relief across body, hands & feet.
                // On all fours her back and buttocks face the usual rear views from further away than that, and read as
                // airbrushed: keep their grain out to there (the pixel-footprint fade in resolved still stops aliasing).
                float grainFar = (uAllFoursMode > 0.5 && isBodyMeshBind) ? smoothstep(-0.30, -0.70, bindPos.z) : 0.0;
                float grainEnd = mix(5.4, 8.4, grainFar);
                if (isHeadRegion < 0.99 && mucosa < 0.16 && pelvicSkinZone < 0.85 && camDist < grainEnd && resolved > 0.0) {
                    float closeFadeB = resolved * (1.0 - smoothstep(mix(3.6, 5.8, grainFar), grainEnd, camDist)) * (1.0 - isHeadRegion) * (1.0 - smoothstep(0.04, 0.16, mucosa));
                    float bEps = 0.0024;
                    vec3 bP = isBodyMeshBind ? bindPos : vRestPos;
                    float bC = bodyGrain(bP);
                    float bX = bodyGrain(bP + vec3(bEps, 0.0, 0.0));
                    float bY = bodyGrain(bP + vec3(0.0, bEps, 0.0));
                    float bZ = bodyGrain(bP + vec3(0.0, 0.0, bEps));
                    vec3 bRaw = vec3(bC - bX, bC - bY, bC - bZ);
                    vec3 bTan = bRaw - N * dot(bRaw, N);
                    microGrad += bTan * (0.165 * closeFadeB);
                }
                // Multi-scale areolar crepe, radial micro-folds, Montgomery tubercles & nipple papilla micro-normal relief
                float areolaBaseTubercle = 0.0;
                float areolaCrepeRelief = 0.5;
                if (dryPigmentMask > 0.01 && camDist < 7.6) {
                    float closeFadeA = 1.0 - smoothstep(5.2, 7.6, camDist);
                    float macroFadeA = 1.0 - smoothstep(2.8, 4.8, camDist);
                    float aEps = 0.0021;
                    vec3 aP = vRestPos;
                    float areolaRingW = dryPigmentMask * (1.0 - nippleTipMask * 0.85) * smoothstep(0.14, 0.52, dryPigmentMask);
                    float aCrepeC = vnoise3(aP * 118.0) * 0.44 + vnoise3(aP * 235.0 + vec3(1.9, -1.3, 0.7)) * 0.34 +
                        vnoise3(aP * 365.0 + vec3(-0.8, 2.4, -1.5)) * (0.22 * macroFadeA);
                    float aTub1C = smoothstep(0.62, 0.87, vnoise3(aP * 54.0 + vec3(1.1, -0.6, 1.8)));
                    float aTub2C = smoothstep(0.66, 0.89, vnoise3(aP * 88.0 + vec3(-2.3, 1.4, -0.9)));
                    float aTubC = clamp(aTub1C * 0.72 + aTub2C * 0.44, 0.0, 1.0) * areolaRingW;
                    float aNipC = (vnoise3(aP * 175.0 + vec3(2.7, -1.1, 0.5)) * 0.55 +
                        vnoise3(aP * 295.0 + vec3(-1.4, 2.1, 1.3)) * 0.45) * nippleTipMask;
                    float aC = aCrepeC * 0.58 + aTubC * 0.42 + aNipC * 0.32;

                    vec3 aPx = aP + vec3(aEps, 0.0, 0.0);
                    float aX = (vnoise3(aPx * 118.0) * 0.44 + vnoise3(aPx * 235.0 + vec3(1.9, -1.3, 0.7)) * 0.34 +
                        vnoise3(aPx * 365.0 + vec3(-0.8, 2.4, -1.5)) * (0.22 * macroFadeA)) * 0.58 +
                        clamp(smoothstep(0.62, 0.87, vnoise3(aPx * 54.0 + vec3(1.1, -0.6, 1.8))) * 0.72 +
                              smoothstep(0.66, 0.89, vnoise3(aPx * 88.0 + vec3(-2.3, 1.4, -0.9))) * 0.44, 0.0, 1.0) * areolaRingW * 0.42 +
                        (vnoise3(aPx * 175.0 + vec3(2.7, -1.1, 0.5)) * 0.55 +
                         vnoise3(aPx * 295.0 + vec3(-1.4, 2.1, 1.3)) * 0.45) * nippleTipMask * 0.32;

                    vec3 aPy = aP + vec3(0.0, aEps, 0.0);
                    float aY = (vnoise3(aPy * 118.0) * 0.44 + vnoise3(aPy * 235.0 + vec3(1.9, -1.3, 0.7)) * 0.34 +
                        vnoise3(aPy * 365.0 + vec3(-0.8, 2.4, -1.5)) * (0.22 * macroFadeA)) * 0.58 +
                        clamp(smoothstep(0.62, 0.87, vnoise3(aPy * 54.0 + vec3(1.1, -0.6, 1.8))) * 0.72 +
                              smoothstep(0.66, 0.89, vnoise3(aPy * 88.0 + vec3(-2.3, 1.4, -0.9))) * 0.44, 0.0, 1.0) * areolaRingW * 0.42 +
                        (vnoise3(aPy * 175.0 + vec3(2.7, -1.1, 0.5)) * 0.55 +
                         vnoise3(aPy * 295.0 + vec3(-1.4, 2.1, 1.3)) * 0.45) * nippleTipMask * 0.32;

                    vec3 aPz = aP + vec3(0.0, 0.0, aEps);
                    float aZ = (vnoise3(aPz * 118.0) * 0.44 + vnoise3(aPz * 235.0 + vec3(1.9, -1.3, 0.7)) * 0.34 +
                        vnoise3(aPz * 365.0 + vec3(-0.8, 2.4, -1.5)) * (0.22 * macroFadeA)) * 0.58 +
                        clamp(smoothstep(0.62, 0.87, vnoise3(aPz * 54.0 + vec3(1.1, -0.6, 1.8))) * 0.72 +
                              smoothstep(0.66, 0.89, vnoise3(aPz * 88.0 + vec3(-2.3, 1.4, -0.9))) * 0.44, 0.0, 1.0) * areolaRingW * 0.42 +
                        (vnoise3(aPz * 175.0 + vec3(2.7, -1.1, 0.5)) * 0.55 +
                         vnoise3(aPz * 295.0 + vec3(-1.4, 2.1, 1.3)) * 0.45) * nippleTipMask * 0.32;

                    vec3 aRaw = vec3(aC - aX, aC - aY, aC - aZ);
                    vec3 aTan = aRaw - N * dot(aRaw, N);
                    microGrad += aTan * (dryPigmentMask * (0.44 + nippleTipMask * 0.24) * closeFadeA);
                    areolaBaseTubercle = aTubC;
                    areolaCrepeRelief = clamp(aCrepeC, 0.0, 1.0);
                }
                // Fine dermal skin-line & pore micro-normal relief across majora, mons & perineum in close-up views
                if (pelvicSkinZone > 0.01 && camDist < 4.6) {
                    float closeFadeP = 1.0 - smoothstep(3.4, 4.6, camDist);
                    float dEps = 0.0026;
                    vec3 pA = vRestPos;
                    float pWarp = vnoise3(pA * 34.0) * 4.5;
                    float dC = vnoise3(pA * 142.0) * 0.52 + vnoise3(pA * vec3(105.0, 215.0, 140.0)) * 0.30 +
                               (0.5 + 0.5 * sin(pA.x * 165.0 + pWarp + pA.y * 52.0)) * 0.18;
                    vec3 pAx = pA + vec3(dEps, 0.0, 0.0);
                    float dX = vnoise3(pAx * 142.0) * 0.52 + vnoise3(pAx * vec3(105.0, 215.0, 140.0)) * 0.30 +
                               (0.5 + 0.5 * sin(pAx.x * 165.0 + pWarp + pAx.y * 52.0)) * 0.18;
                    vec3 pAy = pA + vec3(0.0, dEps, 0.0);
                    float dY = vnoise3(pAy * 142.0) * 0.52 + vnoise3(pAy * vec3(105.0, 215.0, 140.0)) * 0.30 +
                               (0.5 + 0.5 * sin(pAy.x * 165.0 + pWarp + pAy.y * 52.0)) * 0.18;
                    vec3 pAz = pA + vec3(0.0, 0.0, dEps);
                    float dZ = vnoise3(pAz * 142.0) * 0.52 + vnoise3(pAz * vec3(105.0, 215.0, 140.0)) * 0.30 +
                               (0.5 + 0.5 * sin(pAz.x * 165.0 + pWarp + pAz.y * 52.0)) * 0.18;
                    vec3 dRaw = vec3(dC - dX, dC - dY, dC - dZ);
                    vec3 dTan = dRaw - N * dot(dRaw, N);
                    microGrad += dTan * (pelvicSkinZone * 0.24 * closeFadeP);
                }
                // Beta v3 Toggle 4 (Regional Curvature & Material Differentiation):
                // Differentiate micro-normal grain by anatomical zone (fine Langer's lines on outer majora/mons,
                // silky-smooth attenuation on mucosal vestibule & clitoral glans — strictly pelvic-scoped!).
                float pelvicRegionMask = smoothstep(-1.22, -0.84, pelvicCoord.y) *
                                         (1.0 - smoothstep(0.84, 1.22, pelvicCoord.y)) *
                                         (1.0 - smoothstep(0.66, 1.02, abs(pelvicCoord.x))) *
                                         pelvicBindZGuard * uMeshSurfaceFlags.z;
                float v3MatStr = uBetaV3RegionalMaterial * pelvicRegionMask;
                float v3ZoneOuter = pelvicRegionMask * (1.0 - smoothstep(0.04, 0.24, mucosa));
                float v3ZoneTrans = pelvicRegionMask * smoothstep(0.04, 0.26, mucosa) * (1.0 - smoothstep(0.42, 0.72, mucosa));
                float v3ZoneMucosa = pelvicRegionMask * smoothstep(0.45, 0.85, mucosa) * (1.0 - smoothstep(0.86, 0.94, wetness));
                float v3ZoneGlans = pelvicRegionMask * smoothstep(0.86, 0.94, wetness) * smoothstep(0.85, 0.98, mucosa);
                if (v3MatStr > 0.001) {
                    // Damp coarse pore normal bump on smooth non-keratinized mucosa & pearl glans (safely floored at 3x!)
                    float v3PoreDamp = clamp(1.0 - (v3ZoneMucosa * 0.42 + v3ZoneGlans * 0.56) * min(uBetaV3RegionalMaterial, 1.65), 0.12, 1.0);
                    microGrad *= v3PoreDamp;
                    // Add delicate diagonal Langer's tension lines on dry outer cutaneous pelvic skin in close-ups
                    if (v3ZoneOuter > 0.01 && camDist < 4.8) {
                        float closeL = 1.0 - smoothstep(3.4, 4.8, camDist);
                        float sideSign = (vRestPos.x >= 0.0) ? 1.0 : -1.0;
                        float lPhase = (vRestPos.x * 118.0 + sideSign * vRestPos.y * 54.0) + vnoise3(vRestPos * 18.0) * 3.2;
                        float lLine = sin(lPhase) * 0.5 + sin(lPhase * 1.92 + 1.1) * 0.25;
                        vec3 lDir = normalize(vec3(1.0, sideSign * 0.45, 0.0));
                        vec3 lTan = lDir - N * dot(lDir, N);
                        microGrad += lTan * (lLine * 0.026 * v3ZoneOuter * uBetaV3RegionalMaterial * closeL);
                    }
                }
                // Beta v3 Option 6 (Intricate Labial Folds & Wavy Organic Border):
                // Sculpt rich, asymmetric tangled folds & delicate plicae across the inner labia minora,
                // plus soft organic border relief along the wavy labial-vestibular transition.
                float v3FoldStr = uBetaV3IntricateLabiaFolds * pelvicRegionMask;
                float innerLabiaFoldsMask = uIsLabiaArchMesh * smoothstep(0.14, 0.52, mucosa) * smoothstep(0.08, 0.52, archAlpha);
                float tangleHeightC = 0.5;
                float tangleActive = 0.0;
                if (v3FoldStr > 0.001) {
                    float mucEdgeBand = 4.0 * mucosa * (1.0 - mucosa);
                    float borderReliefMask = (1.0 - uIsLabiaArchMesh) * mucEdgeBand * smoothstep(0.16, 0.62, mucosa) * 0.42;
                    tangleActive = clamp(innerLabiaFoldsMask + borderReliefMask, 0.0, 1.0) * v3FoldStr;
                    if (tangleActive > 0.004) {
                        float fEps = 0.0032;
                        vec3 asymC = vec3(vRestPos.x * 1.14 + 0.37, vRestPos.y * 1.06 - 0.19, vRestPos.z * 1.10);
                        vec3 warp1C = vec3(
                            vnoise3(asymC * 11.5 + vec3(1.3, -2.1, 0.7)) - 0.5,
                            vnoise3(asymC * 11.5 + vec3(-2.7, 1.9, -1.1)) - 0.5,
                            vnoise3(asymC * 11.5 + vec3(0.6, 2.4, 2.8)) - 0.5
                        );
                        tangleHeightC = labiaTangleHeightWarped(vRestPos, warp1C);
                        float fX = labiaTangleHeightWarped(vRestPos + vec3(fEps, 0.0, 0.0), warp1C);
                        float fY = labiaTangleHeightWarped(vRestPos + vec3(0.0, fEps, 0.0), warp1C);
                        float fZ = labiaTangleHeightWarped(vRestPos + vec3(0.0, 0.0, fEps), warp1C);
                        vec3 fRaw = vec3(tangleHeightC - fX, tangleHeightC - fY, tangleHeightC - fZ);
                        vec3 fTan = fRaw - N * dot(fRaw, N);
                        microGrad += fTan * (tangleActive * (0.29 / fEps * 0.0052));
                        // Organic moisture variation across inner labial folds: dewy pooling in crevices, satin on raised ridges
                        float wetPocket = vnoise3(vRestPos * vec3(13.0, 17.0, 13.0) + vec3(2.4, -1.7, 0.6));
                        float creasePool = clamp(1.0 - tangleHeightC * 1.45, -0.35, 0.65);
                        float wetDelta = (creasePool * 0.34 + (wetPocket - 0.46) * 0.42) * innerLabiaFoldsMask * v3FoldStr;
                        wetness = clamp(wetness + wetDelta, 0.02, 0.98);
                    }
                }
                float bodyRealismMask = (1.0 - mucosa) * (1.0 - pelvicRegionMask * 0.92);

                // v73.0 / v75.0 Youthful Fine Facial Pore, Multi-Scale Dermal Grain & Sculpted Lip Micro-Detail
                float facialLipCreaseAo = 1.0;
                float v4SkinPoreMod = 0.5;
                if (isHeadRegion > 0.5) {
                    float hdSkinDetail = max(max(max(uBetaV4FaceHair.w, uBetaClassicFacePolish), uBetaV81Flags.z), max(uBetaV82Flags.z, uBetaV82Flags.w));
                    if (mucosa < 0.12 && camDist < mix(3.8, 5.4, hdSkinDetail)) {
                        // Multi-scale procedural dermal pores (strongest on nose wings/bridge & inner cheeks, fine on forehead/chin)
                        float closeFacePore = (1.0 - smoothstep(mix(2.4, 3.6, hdSkinDetail), mix(3.8, 5.4, hdSkinDetail), camDist)) *
                                              (1.0 - smoothstep(0.18, 0.42, pigment));
                        float fpEps = 0.0018;
                        vec3 fpP = vRestPos * 195.0;
                        float fpC = vnoise3(fpP) * 0.58 + vnoise3(fpP * 1.85 + vec3(2.3, -1.5, 0.7)) * 0.42;
                        float fpX = vnoise3(fpP + vec3(fpEps * 195.0, 0.0, 0.0)) * 0.58 + vnoise3((fpP + vec3(fpEps * 195.0, 0.0, 0.0)) * 1.85 + vec3(2.3, -1.5, 0.7)) * 0.42;
                        float fpY = vnoise3(fpP + vec3(0.0, fpEps * 195.0, 0.0)) * 0.58 + vnoise3((fpP + vec3(0.0, fpEps * 195.0, 0.0)) * 1.85 + vec3(2.3, -1.5, 0.7)) * 0.42;
                        vec3 fpRaw = vec3(fpC - fpX, fpC - fpY, 0.0);
                        vec3 fpTan = fpRaw - N * dot(fpRaw, N);
                        float noseCheekZone;
                        float noseWingPoreZone;
                        // Refined head: pores sit on the alae, nose and medial cheeks, are finer on the forehead and chin,
                        // and fade out on the thin eyelid skin
                        if (uBetaV81Flags.w > 0.5 && uHeadOriginal < 0.5) {
                            float qHx = abs(vRestPos.x) / 1.254;
                            float qHy = ((vRestPos.y - 6.39) * 0.99595 + (vRestPos.z - uBetaV5Flags.z) * 0.08988) / 1.254;
                            noseWingPoreZone = exp(-sq(qHx / 0.13) - sq((qHy + 0.180) / 0.085));
                            // Carry the fine tip texture up the bridge with the existing pore samples.
                            float bridgePores = exp(-sq(qHx / 0.080) - sq((qHy + 0.062) / 0.120));
                            noseWingPoreZone = max(noseWingPoreZone, bridgePores * uRefinedHead);
                            closeFacePore *= 1.0 + 0.52 * bridgePores * uRefinedHead;
                            if (uPortraitDetail > 0.5) {
                                // Use the same two-scale relief across the nose, cheeks and chin.
                                // Vary the strength with the surface, without stamping pigment onto pores.
                                float lower = smoothstep(-0.78, -0.61, qHy) * (1.0 - smoothstep(-0.25, -0.045, qHy)) *
                                    smoothstep(0.04, 0.52, vRestPos.z - uBetaV5Flags.z);
                                closeFacePore *= 1.0 + lower * 0.64 + noseWingPoreZone * 0.18;
                            }
                            noseCheekZone = exp(-sq((qHx - 0.150) / 0.20) - sq((qHy + 0.150) / 0.13));
                            closeFacePore *= (1.0 - 0.75 * exp(-sq((qHx - 0.250) / 0.10) - sq((qHy - 0.050) / 0.065))) *
                                             (1.0 - 0.25 * smoothstep(0.20, 0.30, qHy)) * (1.0 + 0.35 * noseWingPoreZone);
                        } else {
                            noseCheekZone = exp(-sq(abs(vRestPos.x) / 0.40) - sq((vRestPos.y - 6.18) / 0.24));
                            noseWingPoreZone = exp(-sq(abs(vRestPos.x) / 0.18) - sq((vRestPos.y - 6.13) / 0.14));
                        }
                        float v4PoreGain = mix(1.0, (1.85 + 0.55 * noseWingPoreZone) * mix(1.0, 1.22, max(uBetaV81Flags.z, max(uBetaV82Flags.z, uBetaV82Flags.w))), hdSkinDetail);
                        microGrad += fpTan * (closeFacePore * (0.048 + 0.036 * noseCheekZone) * v4PoreGain);
                        v4SkinPoreMod = fpC;
                    }
                    if (mucosa > 0.08) {
                        float lipM = smoothstep(0.12, 0.40, mucosa) * (1.0 - smoothstep(6.02, 6.14, vRestPos.y));
                        if (lipM > 0.001) {
                            float closeLip = 1.0 - smoothstep(2.2, 4.8, camDist);
                            float lipDetailW = mix(0.80, 1.15, max(max(max(uBetaRealismFlags3.y, hdSkinDetail), uBetaV81Flags.y), max(uBetaV82Flags.z, uBetaV82Flags.w)));
                            vec3 lP = vRestPos * vec3(178.0, 36.0, 120.0);
                            // Let the surface relief bend with the lip instead of etching parallel lines.
                            lP.y *= 1.0 + 0.78 * uPortraitDetail;
                            lP.x += uPortraitDetail * ((nMid - 0.5) * 1.5 + (nMicro - 0.5) * 0.37);
                            float lC = vnoise3(lP) * 0.54 + vnoise3(lP * 2.35 + vec3(3.1, -1.7, 0.8)) * 0.46;
                            float refLip85 = uBetaV81Flags.w * (1.0 - uHeadOriginal);
                            if (closeLip > 0.001) {
                                float lEps = 0.0018;
                                vec3 lPx = lP + vec3(lEps * 178.0, 0.0, 0.0);
                                float lX = vnoise3(lPx) * 0.54 + vnoise3(lPx * 2.35 + vec3(3.1, -1.7, 0.8)) * 0.46;
                                vec3 lipDir = vec3(1.0, 0.0, 0.0) - N * N.x;
                                // Refined head: crisper vertical lip lines (they break up the sheen below, so the lip reads as tissue)
                                microGrad += lipDir * ((lC - lX) * 0.135 * lipM * closeLip * lipDetailW) * (1.0 + (0.8 - 0.54 * uPortraitDetail) * refLip85);
                            }
                            facialLipCreaseAo = 1.0 - (1.0 - lC) * 0.13 * lipM * lipDetailW;
                            // Hydrated natural satin moisture sheen across center lower-lip pillow & Cupid's bow ridge
                            float lowerLipPillow = smoothstep(5.70, 5.81, vRestPos.y) * (1.0 - smoothstep(5.84, 5.88, vRestPos.y)) *
                                                   (1.0 - smoothstep(0.06, 0.20, abs(vRestPos.x))) * smoothstep(0.24, 0.72, N.z);
                            float upperBowRidge = smoothstep(5.86, 5.90, vRestPos.y) * (1.0 - smoothstep(5.94, 6.00, vRestPos.y)) *
                                                  (1.0 - smoothstep(0.05, 0.15, abs(vRestPos.x))) * smoothstep(0.26, 0.72, N.z);
                            float lipWetScale = 1.0 - max(max(uBetaClassicFacePolish, uBetaV81Flags.y), max(uBetaV82Flags.z, uBetaV82Flags.w)) * 0.74;
                            wetness = clamp(wetness + lipM * (0.13 + lowerLipPillow * 0.30 + upperBowRidge * 0.16) * lipDetailW * lipWetScale, 0.02, 0.92);
                            // Refined head: soft satin sheen on the lower-lip centre and a little on the upper lip (they were matte)
                            float refLowerPillow = smoothstep(5.712, 5.735, vRestPos.y) * (1.0 - smoothstep(5.758, 5.776, vRestPos.y)) *
                                                   (1.0 - smoothstep(0.03, 0.13, abs(vRestPos.x))) * smoothstep(0.30, 0.80, N.z);
                            wetness = clamp(wetness + refLip85 * lipM * (0.035 + 0.11 * refLowerPillow) * (0.75 + 0.5 * lC), 0.02, 0.92);
                        }
                    }
                }

                // v28.0 Bright Idea C (Areola Montgomery Tubercles & Radial Crinkle Micro-Relief)
                float areolaTubercleHighlight = areolaBaseTubercle * 0.72;
                if (uBetaRealismFlags3.w > 0.5 && dryPigmentMask > 0.04) {
                    vec3 aP2 = vRestPos;
                    float aEps2 = 0.0019;
                    float ringOnly = dryPigmentMask * (1.0 - nippleTipMask * 0.78);
                    float tubC = smoothstep(0.63, 0.86, vnoise3(aP2 * 56.0 + vec3(1.3, -0.7, 2.1)));
                    float tubX = smoothstep(0.63, 0.86, vnoise3((aP2 + vec3(aEps2, 0.0, 0.0)) * 56.0 + vec3(1.3, -0.7, 2.1)));
                    float tubY = smoothstep(0.63, 0.86, vnoise3((aP2 + vec3(0.0, aEps2, 0.0)) * 56.0 + vec3(1.3, -0.7, 2.1)));
                    float tubZ = smoothstep(0.63, 0.86, vnoise3((aP2 + vec3(0.0, 0.0, aEps2)) * 56.0 + vec3(1.3, -0.7, 2.1)));
                    vec3 tubRaw = vec3(tubC - tubX, tubC - tubY, tubC - tubZ);
                    vec3 tubTan = tubRaw - N * dot(tubRaw, N);
                    microGrad += tubTan * (ringOnly * 0.54 + nippleTipMask * 0.28);
                    areolaTubercleHighlight = clamp(max(areolaTubercleHighlight, tubC * ringOnly), 0.0, 1.0);
                    wetness = clamp(wetness + nippleTipMask * 0.075 + ringOnly * 0.025 + areolaTubercleHighlight * 0.018, 0.02, 0.92);
                }

                // v27.0–v53.0 Feature 5: Dynamic Skin Creasing & Anatomical Landmarks (adjustable intensity, vertex-locked to moving legs!)
                float dynamicLandmarkAo = 1.0;
                float collarCrest = 0.0;
                float dynCreaseStr = clamp(uBetaRealismFlags2.x, 0.0, 1.0);
                if (dynCreaseStr > 0.005 && bodyRealismMask > 0.02) {
                    float axL = abs(skinPos.x);
                    float yL = skinPos.y;
                    float hTurn = uBetaRealismFlags2.y;

                    // 1) Contralateral Sternocleidomastoid (SCM) neck tendon tension driven by live headTurn
                    float neckZone = smoothstep(4.62, 4.92, yL) * (1.0 - smoothstep(5.68, 5.95, yL)) *
                                     (1.0 - smoothstep(0.36, 0.60, axL)) * smoothstep(0.08, 0.55, N.z);
                    if (neckZone > 0.01) {
                        float tNeck = clamp((yL - 4.74) / 1.02, 0.0, 1.0);
                        float scmCenterX = 0.055 + 0.24 * tNeck;
                        float sideSignN = (vRestPos.x >= 0.0) ? 1.0 : -1.0;
                        // Turning head right (+hTurn) tenses left SCM (-sideSignN); resting pose keeps delicate baseline relief
                        float scmTension = clamp(0.28 + max(0.0, -sideSignN * hTurn) * 0.95, 0.15, 1.25);
                        float dScm = (axL - scmCenterX) / 0.068;
                        // Ease the resting ridge but retain tension during a head turn.
                        float scmRidge = exp(-dScm * dScm) * neckZone * scmTension *
                            (1.0 - uSoftShoulders * (0.55 - 0.28 * abs(hTurn)));
                        float scmSlope = (-2.0 * dScm) * scmRidge * sideSignN;
                        vec3 scmDir = normalize(vec3(1.0, -0.24 * sideSignN, 0.0));
                        microGrad += (scmDir - N * dot(scmDir, N)) * (scmSlope * 0.075 * dynCreaseStr);
                        // Delicate suprasternal hollow right between both clavicular heads
                        float notchHollow = exp(-sq(axL / 0.12) - sq((yL - 4.72) / 0.14)) * neckZone;
                        dynamicLandmarkAo *= (1.0 - notchHollow * 0.14 * dynCreaseStr);
                    }

                    // 2) Clavicle hollow & subtle collar highlight contour
                    float clavBand = smoothstep(4.36, 4.58, yL) * (1.0 - smoothstep(4.86, 5.08, yL)) *
                                     smoothstep(0.10, 0.26, axL) * (1.0 - smoothstep(1.18, 1.52, axL)) *
                                     smoothstep(0.15, 0.65, N.z);
                    if (clavBand > 0.01) {
                        // Follow collarboneDistance in the body builder. The normal tilts
                        // up on the superior slope and down on the lower slope of the bone.
                        float collarY = 4.755 - 0.092 * smoothstep(0.17, 0.83, axL) + 0.062 * smoothstep(0.81, 1.24, axL);
                        float clavLineY = mix(4.68 + 0.11 * smoothstep(0.15, 1.25, axL), collarY, bodySkin);
                        float dClav = (yL - clavLineY) / mix(0.085, 0.095, bodySkin);
                        float collarDetail = dynCreaseStr * (1.0 - 0.46 * uSoftShoulders);
                        float ridge = exp(-dClav * dClav) * clavBand * collarDetail;
                        float hollow = exp(-sq((yL - (clavLineY + 0.09)) / 0.08)) * clavBand;
                        microGrad.y += dClav * ridge * mix(-0.065, 0.18, bodySkin);
                        dynamicLandmarkAo *= 1.0 - hollow * (0.10 + 0.07 * bodySkin) * collarDetail;
                        collarCrest = ridge * bodySkin;
                    }

                    // 3) Soft abdominal linea alba & lower costal rib-arch contour
                    float abZone = smoothstep(0.95, 1.45, yL) * (1.0 - smoothstep(3.05, 3.50, yL)) *
                                   (1.0 - smoothstep(0.75, 1.15, axL)) * smoothstep(0.25, 0.72, N.z);
                    if (abZone > 0.01) {
                        float lineaAlba = exp(-sq(axL / 0.075)) * smoothstep(1.15, 1.65, yL) * (1.0 - smoothstep(2.65, 3.15, yL));
                        dynamicLandmarkAo *= (1.0 - lineaAlba * 0.065 * dynCreaseStr);
                    }

                    // 4) v28.0–v53.0 Vertex-locked inguinal / hip-flexion compression crease & patella contour!
                    // Evaluated strictly in unposed bind-pose coordinates (bindPos from aBodyBindHole) on blossomBodyMesh
                    // so thigh/hip creases & kneecap contours move 100% locked to her skin during leg spreads & HR slams!
                    if (isBodyMeshBind) {
                        float bAx = abs(bindPos.x);
                        float bY = bindPos.y;
                        float sideLegSpread = (bindPos.x < 0.0) ? uBetaRealismFlags2.z : uBetaRealismFlags2.w;
                        float sideKneeShift = (bindPos.x < 0.0) ? uBetaRealismPose.y : uBetaRealismPose.z;

                        float hipCreaseZone = smoothstep(-1.05, -0.68, bY) * (1.0 - smoothstep(0.22, 0.62, bY)) *
                                              smoothstep(0.56, 0.80, bAx) * (1.0 - smoothstep(1.24, 1.54, bAx)) *
                                              smoothstep(0.10, 0.55, N.z) * (1.0 - pelvicRegionMask * 0.85);
                        if (hipCreaseZone > 0.01) {
                            float squeezeW = clamp(0.40 + max(0.0, -sideLegSpread) * 0.72 + max(0.0, -sideKneeShift) * 0.34 - max(0.0, sideLegSpread) * 0.16, 0.18, 1.28);
                            float creaseY = -0.62 + (bAx - 0.62) * 1.12;
                            float dCrease = (bY - creaseY) / 0.098;
                            float cVal = exp(-dCrease * dCrease) * hipCreaseZone * squeezeW * dynCreaseStr;
                            microGrad += vec3(0.0, dCrease * cVal * 0.056, 0.0);
                            dynamicLandmarkAo *= (1.0 - cVal * 0.115);
                        }

                        // 5) Vertex-locked anatomical kneecap (patella) contour centered at shared v34.0 bind knee
                        if (N.z > 0.18 && bindPos.z > ${BlossomSdfBodyBuilder.KNEE_BIND_Z - 0.62f} && abs(bY - (${BlossomSdfBodyBuilder.KNEE_BIND_Y})) < 1.2) {
                            float kneeDist = length(vec2((bAx - ${BlossomSdfBodyBuilder.KNEE_BIND_AX}) / 0.26, (bY - (${BlossomSdfBodyBuilder.KNEE_BIND_Y})) / 0.26));
                            float patellaRing = exp(-sq((kneeDist - 0.86) / 0.30)) *
                                                smoothstep(${BlossomSdfBodyBuilder.KNEE_BIND_Z - 0.62f}, ${BlossomSdfBodyBuilder.KNEE_BIND_Z - 0.20f}, bindPos.z) * smoothstep(0.18, 0.62, N.z);
                            dynamicLandmarkAo *= (1.0 - patellaRing * 0.085 * dynCreaseStr);
                        }

                        // 5B) v71.0 Vertex-locked dorsal foot extensor tendons & ankle malleoli relief
                        float footDorsZone = (1.0 - smoothstep(-4.85, -4.40, bY)) * smoothstep(0.22, 0.72, N.z) *
                                             smoothstep(0.62, 0.95, bAx) * (1.0 - smoothstep(1.85, 2.25, bAx));
                        if (footDorsZone > 0.01) {
                            float footAxRel = (bAx - 1.38) / 0.36;
                            float extTendon = cos(footAxRel * 11.5) * exp(-sq(footAxRel * 0.82)) * footDorsZone *
                                              smoothstep(-5.82, -5.28, bY) * (1.0 - smoothstep(-4.68, -4.42, bY));
                            vec3 footSide = vec3((bindPos.x >= 0.0 ? 1.0 : -1.0), 0.0, 0.0);
                            microGrad += (footSide - N * dot(footSide, N)) * (extTendon * 0.042 * dynCreaseStr);
                            float ankleCrease = exp(-sq((bY + 4.62) / 0.068)) * footDorsZone;
                            dynamicLandmarkAo *= (1.0 - ankleCrease * 0.095 * dynCreaseStr);
                        }

                        // 5C) Sole, heel, ankle and knee definition (mostly seen on all fours, where the soles face back and
                        // the knees take her weight). Bind frame: the sole faces -z and the toes point to -y. Shading only,
                        // because the bind directions are not the posed ones once the leg is turned.
                        float soleZone = smoothstep(-0.97, -1.05, bindPos.z) * (1.0 - smoothstep(-3.84, -3.66, bY)) *
                                         smoothstep(1.40, 1.50, bAx) * (1.0 - smoothstep(2.14, 2.26, bAx));
                        if (soleZone > 0.01) {
                            // Where the toes bend off the ball of the foot: deep with the toes tucked under on all fours.
                            float tucked = uAllFoursMode > 0.5 ? 1.0 : 0.40;
                            float mtpD = bY - (-5.245 + 0.474 * (bAx - 1.70));
                            float mtp = exp(-sq(mtpD / (mtpD < 0.0 ? 0.050 : 0.026)));
                            // The ball's padded edge toward the arch, the raised inner arch (it takes no weight) and the
                            // front of the heel pad.
                            float ballEdge = exp(-sq((bY - (-4.93 + 0.40 * (bAx - 1.70))) / 0.05));
                            float arch = exp(-sq((bAx - 1.58) / 0.11) - sq((bY + 4.62) / 0.30));
                            float heelEdge = exp(-sq((bY + 4.31) / 0.05)) * (1.0 - smoothstep(0.16, 0.26, abs(bAx - 1.68)));
                            dynamicLandmarkAo *= 1.0 - soleZone * dynCreaseStr *
                                (mtp * 0.60 * tucked + ballEdge * 0.10 + arch * 0.24 + heelEdge * 0.08);
                        }
                        // The two dimples low on her back over the pelvis, either side of the top of the cleft (they face the
                        // table on her back and show on all fours).
                        float venus = exp(-sq((bAx - 0.38) / 0.095) - sq((bY + 0.12) / 0.115)) * smoothstep(-0.95, -1.08, bindPos.z);
                        dynamicLandmarkAo *= 1.0 - venus * 0.18 * dynCreaseStr;
                        // Hollows each side of the Achilles tendon, between it and the ankle bones, just above the heel.
                        vec3 achA = vec3(1.735, -3.667, -0.367);
                        vec3 achAB = vec3(1.68, -4.10, -0.96) - achA;
                        vec3 achP = vec3(bAx, bY, bindPos.z);
                        float achT = clamp(dot(achP - achA, achAB) / dot(achAB, achAB), 0.0, 1.0);
                        vec3 achC = achA + achAB * achT;
                        float achYZ = length(achP.yz - achC.yz);
                        if (achYZ < 0.22 && achT > 0.45) {
                            float achHollow = exp(-sq((abs(bAx - achC.x) - 0.135) / 0.045)) * (1.0 - smoothstep(0.10, 0.22, achYZ)) *
                                              smoothstep(0.50, 0.68, achT) * (1.0 - smoothstep(0.90, 1.0, achT));
                            dynamicLandmarkAo *= 1.0 - achHollow * 0.28 * dynCreaseStr;
                        }
                        // A soft groove at the knee's joint line on its inner and outer sides, below the thigh bone's end.
                        vec3 kRel = achP - vec3(${BlossomSdfBodyBuilder.KNEE_BIND_AX}, ${BlossomSdfBodyBuilder.KNEE_BIND_Y}, ${BlossomSdfBodyBuilder.KNEE_BIND_Z});
                        float kLen = length(kRel);
                        if (kLen < 0.55) {
                            float kAlong = dot(kRel, vec3(-0.0656, -0.5532, -0.8305)) - 0.07;
                            float jointLine = exp(-sq(kAlong / 0.06)) * smoothstep(0.10, 0.20, abs(kRel.x)) * (1.0 - smoothstep(0.42, 0.55, kLen));
                            dynamicLandmarkAo *= 1.0 - jointLine * 0.16 * dynCreaseStr;
                        }
                    }

                    // 7) All fours: the soft fold where each buttock meets the back of her thigh. The hips are flexed,
                    // so the skin there is carried far from its bind pose (and stretched near the vulva): the fold is
                    // drawn on the posed surface instead. It stays with the pelvis, runs from beside the labia out and
                    // up across the back of each thigh, and fades before her side.
                    if (uAllFoursMode > 0.5 && vWorldPos.y < -0.80 && N.y < -0.30) {
                        float fAx = abs(vWorldPos.x);
                        // Deepest beside the vulva, shallower out toward her side, where the flexed hip stretches it flat.
                        float fW = smoothstep(0.24, 0.36, fAx) * (1.0 - smoothstep(1.00, 1.32, fAx)) * smoothstep(-0.30, -0.70, N.y) *
                                   mix(1.0, 0.40, smoothstep(0.45, 1.15, fAx));
                        if (fW > 0.01) {
                            float fD = vWorldPos.z - (0.0747 - 0.0912 * fAx - 0.2446 * fAx * fAx);
                            // Narrow on the buttock's side, softer where the thigh comes out of the fold.
                            float fS = fD < 0.0 ? 0.045 : 0.11;
                            float fold = exp(-sq(fD / fS)) * fW;
                            vec3 fDir = normalize(vec3(sign(vWorldPos.x) * (0.0912 + 0.4892 * fAx), 0.0, 1.0));
                            // Both sides tip into the fold: the buttock's lower edge turns under, the thigh rises out of it.
                            microGrad += (fDir - N * dot(fDir, N)) * (-fD / fS * fold * 0.18 * dynCreaseStr);
                            dynamicLandmarkAo *= 1.0 - fold * 0.32 * dynCreaseStr;
                        }
                    }

                    // 6) Keep the elbow fold attached to the posed arm.
                    if (N.z > 0.10) {
                        vec2 elbow = mix(vec2(abs(vWorldPos.x) - 1.98, vWorldPos.y - 2.38),
                            vec2(axL - 2.26, yL - 2.28 + 0.12 * (axL - 2.26)), bodySkin);
                        if (abs(elbow.y) < 0.60 && abs(elbow.x) < 2.2) {
                            float elbowCrease = exp(-sq(elbow.x / 0.28) - sq(elbow.y / 0.075)) *
                                                smoothstep(0.10, 0.60, N.z) * (1.0 - uBetaRealismPose.x * 0.65);
                            dynamicLandmarkAo *= (1.0 - elbowCrease * 0.09 * dynCreaseStr);
                        }
                    }
                }

                // Beta Lab "Anus detail": uneven radial creases drawn per pixel (the patch mesh is far too coarse here).
                float anusShade = 0.0;
                // The center is authored on the patch (or the legacy pelvis).
                // World XY also selects an unrelated surface after the hip turns.
                if (uVulvaRealism2.x > 0.5 && uAllowPubicHair > 0.5 && !isBodyMeshBind) {
                    vec2 a0 = vec2(vRestPos.x / 0.072, (vRestPos.y - uVulvaRealism2.y) / 0.084);
                    if (dot(a0, a0) < 2.56) {
                        float h0 = 0.0, hx = 0.0, hy = 0.0;
                        for (int sp = 0; sp < 3; sp++) {
                            vec2 aq = a0 + (sp == 1 ? vec2(0.02, 0.0) : (sp == 2 ? vec2(0.0, 0.02) : vec2(0.0)));
                            float aR = length(aq);
                            float aA = atan(aq.y, aq.x);
                            float h = 0.0, d, t;
${analCreaseGlsl()}
                            h *= smoothstep(0.04, 0.20, aR);
                            if (sp == 0) h0 = h; else if (sp == 1) hx = h; else hy = h;
                        }
                        // Creases are valleys: the surface drops by h * depth, so its slope points into them.
                        vec3 creaseGrad = vec3((hx - h0) / (0.02 * 0.072), (hy - h0) / (0.02 * 0.084), 0.0) * 0.013;
                        microGrad += (creaseGrad - N * dot(creaseGrad, N)) * 0.80;
                        anusShade = clamp(h0 * 1.1, 0.0, 1.0) * (1.0 - smoothstep(0.9, 1.5, length(a0)));
                    }
                }

                N = normalize(N + microGrad);

                // Subtle cavity micro-occlusion inside pores & delicate labial folds (softer on facial skin)
                float microAo = mix(mix(0.895, 0.958, faceVelvet), 1.032, hC) * (1.0 - 0.22 * anusShade);

                // Harmonized organic skin & mucosa albedo — keeps body, areolae, face, outer labia & inner lips living & cohesive
                vec3 skinMottle = mix(uSkinBase * 0.94, uSkinBase * 1.05, nMacro * 0.60 + nMid * 0.40);
                // Delicate living capillary & melanin micro-variation (slightly enriched vascular warmth across pelvic skin)
                float chromoStrength = (1.0 - faceVelvet * 0.45) * (1.0 - mucosa);
                vec3 hemoShift = mix(vec3(0.986, 1.004, 1.007), vec3(1.030, 0.978, 0.976), nHemo);
                float melaninShift = mix(0.974, 1.024, nMelanin);
                skinMottle *= mix(vec3(1.0), hemoShift * melaninShift, chromoStrength * (0.82 + pelvicSkinZone * 0.28));
                vec3 warmBlush = mix(skinMottle, skinMottle * vec3(1.05, 0.94, 0.92), 0.25 + nMid * 0.25 + pelvicSkinZone * 0.08 * nHemo);
                // Broad, low-contrast circulation and tan variation share the
                // skin's movement. Joint warmth comes from the baked landmarks.
                float sunExposure = smoothstep(3.70, 4.72, skinPos.y) * smoothstep(0.26, 1.06, abs(skinPos.x));
                float jointWarmth = smoothstep(0.004, 0.075, pigment) * (1.0 - smoothstep(0.10, 0.18, pigment));
                // Share the portrait's warm/cool response at lower contrast.
                // Broad variation dominates; fine melanin stays near the skin tone.
                float collarWarmth = smoothstep(3.68, 4.86, skinPos.y);
                float circulation = (nHemo - 0.5) * 0.085 + (nMid - 0.5) * 0.032;
                warmBlush *= 1.0 + bodySkin * (
                    vec3(0.028, -0.018, -0.026) * (0.32 + 0.54 * collarWarmth) +
                    vec3(0.32, -0.56, -0.62) * circulation +
                    vec3(0.012, -0.021, -0.032) * (0.42 * sunExposure + jointWarmth) +
                    (nMacro - 0.5) * 0.023 + (nMelanin - 0.5) * 0.014);
                // Limit the new response to torso/chest surfaces outside the pelvis.
                // Use original body coordinates even on the far side of a turned arm.
                float restY = uMeshSurfaceFlags.z > 0.5 ? vBodyBindHole.y * 1.02 - 0.06 : vRestPos.y;
                float contourSkin = uBodyRealism * uMeshSurfaceFlags.y *
                    smoothstep(1.16, 1.64, abs(restY)) * (1.0 - smoothstep(4.76, 5.18, restY)) *
                    (1.0 - smoothstep(0.01, 0.10, mucosa));
                // Reuse filtered noise. Preserve broad color variation as pores fade out.
                float perfusion = 0.58 * (nMacro - 0.5) + 0.42 * (nHemo - 0.5);
                warmBlush *= 1.0 + contourSkin * (vec3(0.055, -0.034, -0.050) * perfusion +
                    vec3(0.020, -0.014, -0.022) * jointWarmth + (nMid - 0.5) * 0.016);
                // Seam F (betaWarmTransitionZone): labiaHoodArchMesh now uses outward CCW winding (gl_FrontFacing = true),
                // plus a gentle warm-hue safeguard on its low-mucosa outer skin skirt so it converges
                // cleanly into surrounding skin without lilac shift while keeping labia interior colors untouched.
                float refineLabiaAlpha = mix(1.0, smoothstep(0.02, 0.82, archAlpha), step(0.5, uVulvaRefine.x) * uIsLabiaArchMesh);
                float labiaInnerMask = uBetaRefineInnerLabia * smoothstep(0.06, 0.32, mucosa) * refineLabiaAlpha;
                float archWarmLower = mix(0.18, 0.10, uBetaRefineInnerLabia);
                float archWarmUpper = mix(0.48, 0.28, uBetaRefineInnerLabia);
                float archWarmMask = uBetaWarmTransitionZone * (1.0 - smoothstep(archWarmLower, archWarmUpper, mucosa));
                float ringSoftAo = mix(ao, mix(ao, 1.0, 0.28), archWarmMask);

                // Beta v3 Toggle 2 (Soft Spatially Varying Pigmentation, scaled 3x: 0..3.0):
                // Organic low-frequency domain warp of mucocutaneous & pigment transition zones plus subtle
                // vascular/melanin gradients strictly inside the pelvic region (0.0 when OFF -> bit-identical).
                float v3PigStr = uBetaV3SoftPigmentation * pelvicRegionMask;
                float pigmentColor = pigment;
                float mucosaColor = mucosa;
                float v3OrgWarp = 0.0;
                if (v3PigStr > 0.001) {
                    v3OrgWarp = (vnoise3(vRestPos * 5.8 + vec3(1.7, -2.3, 0.9)) - 0.5) * 0.62 + (nHemo - 0.5) * 0.38;
                    float v3OrgFine = vnoise3(vRestPos * 16.5 + vec3(-2.4, 3.1, 1.5)) - 0.5;
                    float mucBand = 4.0 * mucosa * (1.0 - mucosa);
                    mucosaColor = clamp(mucosa + v3OrgWarp * 0.26 * mucBand * v3PigStr, 0.0, 1.0);
                    float pigMod = clamp(1.0 + (v3OrgWarp * 0.44 + v3OrgFine * 0.22) * v3PigStr, 0.15, 2.25);
                    pigmentColor = clamp(pigment * pigMod, 0.0, 1.0);
                }
                // Beta v3 Option 6: wavy, irregular, asymmetric labial-vestibular color boundary modulation
                if (v3FoldStr > 0.001) {
                    float mucBandF = 4.0 * mucosaColor * (1.0 - mucosaColor);
                    float borderMeander =
                        (vnoise3(vec3(vRestPos.x * 9.5 + 0.72, vRestPos.y * 12.8 - 0.35, vRestPos.z * 9.0)) - 0.5) * 0.65 +
                        (vnoise3(vec3(vRestPos.x * 24.0 - 1.4, vRestPos.y * 29.0 + 0.9, vRestPos.z * 21.0)) - 0.5) * 0.35;
                    mucosaColor = clamp(mucosaColor + borderMeander * 0.54 * mucBandF * v3FoldStr, 0.0, 1.0);
                    pigmentColor = clamp(pigmentColor + borderMeander * 0.22 * innerLabiaFoldsMask * v3FoldStr, 0.0, 1.0);
                }

                // Skin-harmonized pigmentation across body and pelvic skin
                vec3 defaultPigmentTarget = mix(uSkinShadow * 0.93, uMucosaBase * 0.90, 0.44);
                vec3 warmRingPigmentTarget = mix(uSkinBase * vec3(0.96, 0.87, 0.80), uSkinShadow * vec3(1.03, 0.95, 0.88), 0.55);
                vec3 pigmentTarget = mix(defaultPigmentTarget, warmRingPigmentTarget, archWarmMask);
                float pigmentWeight = mix(0.38 + pelvicSkinZone * 0.14, 0.30, archWarmMask) * (1.0 - neckSkinBlend * 0.65);
                vec3 pigmentedSkin = mix(warmBlush, pigmentTarget, pigmentColor * pigmentWeight);
                // Detailed natural areola & nipple pigmentation: feathered stippled border, mottled melanin/vascularity,
                // basal sulcus deepening, subtle Montgomery tubercle crown lift, and textured nipple crown
                if (dryPigmentMask > 0.001) {
                    float edgeBand = 4.0 * dryPigmentMask * (1.0 - dryPigmentMask);
                    float borderNoise = (vnoise3(vRestPos * 38.0 + vec3(0.6, -1.2, 1.4)) - 0.5) * 0.60 +
                        (vnoise3(vRestPos * 96.0 + vec3(-1.8, 0.9, 0.5)) - 0.5) * 0.40;
                    float featheredAreolaMask = clamp(dryPigmentMask + borderNoise * 0.28 * edgeBand, 0.0, 1.0);
                    float nippleBaseRing = 4.0 * nippleTipMask * (1.0 - nippleTipMask);

                    vec3 warmRoseDeep = mix(uMucosaBase * 0.68, uMucosaDeep * 1.15, 0.35);
                    vec3 areolaBaseTone = mix(uSkinShadow * vec3(0.74, 0.58, 0.54), warmRoseDeep, 0.42);
                    float fineAreolaMottle = vnoise3(vRestPos * 64.0 + vec3(2.1, -0.8, 1.5));
                    vec3 areolaMottle = mix(areolaBaseTone * 0.89, areolaBaseTone * 1.09,
                        nMid * 0.38 + nMelanin * 0.34 + fineAreolaMottle * 0.28);
                    // Subtle warm deepening in fine crepe valleys & peri-nipple basal ring
                    areolaMottle *= mix(0.93, 1.04, areolaCrepeRelief);
                    areolaMottle = mix(areolaMottle, areolaMottle * vec3(0.88, 0.81, 0.80), nippleBaseRing * 0.42);
                    // Delicate lighter warm sheen on raised Montgomery tubercle crowns
                    areolaMottle = mix(areolaMottle, mix(areolaMottle * 1.11, uSkinBase * 0.95, 0.26), areolaBaseTubercle * 0.36);

                    vec3 nippleDeepTone = areolaBaseTone * vec3(0.82, 0.74, 0.75) * mix(0.92, 1.07, fineAreolaMottle);
                    vec3 areolaFinalTone = mix(areolaMottle, nippleDeepTone, nippleTipMask * 0.68);
                    pigmentedSkin = mix(pigmentedSkin, areolaFinalTone, featheredAreolaMask * 0.82);
                }

                // Soft velvety vascular harmonization between surrounding skin and labial / facial lip mucosa
                vec3 harmonizedMucosa = mix(uSkinBase * vec3(1.03, 0.88, 0.88), uMucosaBase, 0.64);
                vec3 baseMucosaTone = harmonizedMucosa;
                if (isHeadRegion > 0.001) {
                    // v73.0 Natural sculpted rose-peach feminine lips (crisp vermilion warmth + deeper inner fissure & oral depth!)
                    vec3 facialLipOuter = mix(uSkinBase * vec3(1.04, 0.73, 0.74), uMucosaBase * vec3(1.09, 0.78, 0.81), 0.74);
                    vec3 facialLipInner = mix(uMucosaBase * vec3(0.90, 0.57, 0.62), uMucosaDeep * vec3(1.08, 0.74, 0.78), 0.48);
                    float lipInnerDepth = smoothstep(0.32, 0.78, mucosa) * (1.0 - smoothstep(0.08, 0.22, abs(vRestPos.x)));
                    vec3 facialLipTone = mix(facialLipOuter, facialLipInner, lipInnerDepth * 0.60);
                    // Subtle warm pearl-ivory hint on upper dental arch inside opened mouth (disabled when 3D teeth/mouth interior active)
                    if (uMeshSurfaceFlags.w > 0.5 && vRestPos.y > 5.83 && vRestPos.y < 5.90) {
                        float openDentalGlimpse = isHeadRegion * uMeshSurfaceFlags.w * (1.0 - max(max(uBetaV81Flags.y, uBetaV5Flags.y), max(uBetaV82Flags.z, uBetaV82Flags.w))) *
                            smoothstep(5.835, 5.855, vRestPos.y) * (1.0 - smoothstep(5.870, 5.892, vRestPos.y)) *
                            (1.0 - smoothstep(0.055, 0.135, abs(vRestPos.x))) *
                            smoothstep(0.55, 0.22, mucosa) * smoothstep(0.20, 0.46, ao) * smoothstep(0.70, 0.34, ao);
                        facialLipTone = mix(facialLipTone, vec3(0.92, 0.89, 0.84), openDentalGlimpse * 0.42);
                    }
                    baseMucosaTone = mix(harmonizedMucosa, facialLipTone, isHeadRegion);
                }
                float mucosaVarLo = mix(0.93, 0.97, labiaInnerMask);
                float mucosaVarHi = mix(1.07, 1.03, labiaInnerMask);
                vec3 mucosaVar = mix(baseMucosaTone * mucosaVarLo, baseMucosaTone * mucosaVarHi, nMid * 0.45 + nHemo * 0.35 + 0.15);
                if (mucoTex > 0.01) {
                    float mot = vnoise3(skinPos * vec3(34.0, 22.0, 34.0) + vec3(1.7, 8.2, 0.4));
                    float speck = vnoise3(skinPos * 120.0 + vec3(5.5, 2.1, 8.8));
                    vec3 mott = mix(vec3(1.07, 1.04, 1.04), vec3(0.93, 0.84, 0.88), mot) * (0.95 + 0.10 * mucoGrain) * (0.97 + 0.06 * speck);
                    mucosaVar *= mix(vec3(1.0), mott, mucoTex);
                }
                vec3 mucosaRich = mix(mucosaVar, uMucosaDeep, (1.0 - ringSoftAo) * (0.50 - 0.18 * isHeadRegion - 0.28 * isChestRegion) * (1.0 - archWarmMask * 0.65));
                // Natural darker pigmentation concentrated subtly along the labia minora free edge (strictly pelvic region)
                float isPelvicMucosa = (1.0 - smoothstep(1.2, 2.0, vRestPos.y)) * uMeshSurfaceFlags.z;
                vec3 defaultRimTarget = mix(uMucosaDeep * 0.86, uSkinShadow * 0.82, 0.48);
                vec3 warmRimTarget = mix(uSkinBase * vec3(0.98, 0.80, 0.74), uSkinShadow * vec3(1.05, 0.82, 0.75), 0.45);
                vec3 rimTarget = mix(defaultRimTarget, warmRimTarget, archWarmMask);
                vec3 mucosaRimmed = mix(mucosaRich, rimTarget, pigmentColor * 0.34 * isPelvicMucosa * (1.0 - archWarmMask * 0.35));
                vec3 warmTransitionMucosa = mix(warmBlush * vec3(1.02, 0.87, 0.79), uSkinShadow * vec3(1.06, 0.86, 0.77), 0.35);
                mucosaRimmed = mix(mucosaRimmed, warmTransitionMucosa, archWarmMask * 0.55);
                // Keep facial skin (low mucosa) 100% matched to neck/chest brightness and neutral hue!
                float faceLipActive = smoothstep(0.06, 0.22, mucosa);
                vec3 faceHarmonizedSkin = mix(pigmentedSkin, warmBlush * vec3(1.01, 1.01, 1.00), neckSkinBlend * (1.0 - faceLipActive) * 0.45);
                // Beta 5: gently warm-feather the downward-facing submental band under the chin into upper-neck tone (zero change on face y >= 5.92)
                faceHarmonizedSkin = mix(faceHarmonizedSkin, faceHarmonizedSkin * vec3(0.955, 0.918, 0.902), submentalFeatherZone * (1.0 - faceLipActive) * 0.48);
                vec3 albedo = mix(faceHarmonizedSkin, mucosaRimmed, mucosaColor);
                if (uTexMode > 0.5 && uTexMode < 1.5) {
                    // MakeHuman head: texture as relative detail over the procedural skin, faded out at the neck join.
                    vec3 texRel = texture2D(uHeadTex, vUv).rgb / max(uTexSkinMean, vec3(0.02));
                    albedo *= mix(vec3(1.0), texRel, smoothstep(5.29, 5.47, vRestPos.y));
                }
                // Beta v3 Option 5 (Smooth Labial-Vestibule Base Color Blend):
                // Attenuate labia-arch-only darkening/browning strictly where the medial base meets the vestibule,
                // and harmonize both sides of the junction into the exact same warm mucosal rose tone.
                float v3BlendStr = uBetaV3LabialVestibuleBlend * pelvicRegionMask;
                float v3MedRootStr = uBetaV3MedialRootContinuity * pelvicRegionMask;
                float vestBaseMask = uIsLabiaArchMesh *
                    smoothstep(0.42, 0.88, mucosaColor) *
                    (1.0 - smoothstep(0.16, 0.52, pigmentColor));
                // Beta v3 Option 7 (v22.0): when the underlying patch is labia-aligned, ensure the medial
                // junction on labiaHoodArchMesh sheds arch-only darkening cleanly (even when Option 5 is OFF)
                // AND taper seamFShadeFade smoothly on the low-mucosa outer cutaneous skirt so it merges into
                // blossomVulvaPatchMesh with zero outer brightness step!
                float seamFOuterSkirtFade = mix(1.0, smoothstep(0.12, 0.34, mucosaColor), v3MedRootStr);
                // Beta v3 Option 8 (v28.0 Clitoral Hood–Mons Skin Blend): suppress arch-only darkening on the
                // dorsal & outer clitoral hood and blend its pigmentation seamlessly into natural mons pubis skin!
                float hoodMonsStr = uBetaRealismFlags3.x * pelvicRegionMask;
                float hoodMonsZone = 0.0;
                if (hoodMonsStr > 0.001) {
                    float hoodYBand = smoothstep(0.13, 0.26, vRestPos.y) * (1.0 - smoothstep(0.46, 0.62, vRestPos.y));
                    float hoodXBand = 1.0 - smoothstep(0.075, 0.185, abs(vRestPos.x));
                    // Strictly preserve glistening inner preputial edge & clitoral glans (high mucosaColor)
                    float hoodDorsalGuard = 1.0 - smoothstep(0.38, 0.78, mucosaColor);
                    hoodMonsZone = hoodYBand * hoodXBand * hoodDorsalGuard;
                }
                float hoodMonsW = hoodMonsZone * hoodMonsStr;
                // Beta v3 Option 9 (v29.0 Upper Hood–Mons Color Blend):
                // Smoothly harmonizes the triangular rose-brown patch immediately above the exposed glans
                // and below the pubic hairline (center + both lateral shoulders) toward adjacent mons skin.
                // Anchored to hood retraction (uBetaRealismFlags3.z); strictly excludes glansMesh, inner
                // preputial rim, and lower vestibular floor while preserving micro-relief, AO & wetness.
                float hoodMonsUpperStr = uBetaRealismFlags1.y * pelvicRegionMask;
                float hoodMonsUpperW = 0.0;
                if (hoodMonsUpperStr > 0.001 && uIsGlansMesh < 0.5) {
                    float hApexY = mix(0.292 + uBetaRealismFlags3.z * 0.088, uHoodApexY, step(0.5, uVulvaRefine.x));
                    float upperYBand = smoothstep(hApexY - 0.022, hApexY + 0.048, vRestPos.y) *
                                       (1.0 - smoothstep(hApexY + 0.215, hApexY + 0.355, vRestPos.y));
                    float upperApexT = clamp((vRestPos.y - hApexY) / 0.24, 0.0, 1.0);
                    float upperHalfW = mix(0.115, 0.165, upperApexT);
                    float upperXBand = 1.0 - smoothstep(upperHalfW * 0.54, upperHalfW * 1.18, abs(vRestPos.x));
                    float patchRimGuard = 1.0 - smoothstep(0.76, 0.92, wetness);
                    float archRimGuard = smoothstep(hApexY - 0.006, hApexY + 0.052, vRestPos.y) * (1.0 - smoothstep(0.62, 0.88, wetness));
                    float archInnerRimGuard = (uIsLabiaArchMesh > 0.5)
                        ? mix(patchRimGuard, archRimGuard, mix(1.0, smoothstep(0.05, 0.85, archAlpha), step(0.5, uVulvaRefine.x)))
                        : patchRimGuard;
                    hoodMonsUpperW = upperYBand * upperXBand * archInnerRimGuard * hoodMonsUpperStr;
                }
                float hoodAnyW = clamp(max(hoodMonsW, hoodMonsUpperW), 0.0, 1.0);
        """

        private const val FRAGMENT_SHADER_PART_3A = """

                // Seam F (uBetaWarmTransitionZone): deepen the newly front-lit labiaHoodArchMesh by ~1 warm skin-tone
                // shade (proportional across light and dark skin tones), fading cleanly to 0 along the outer Seam E skirt.
                float refineArchAlphaFade = mix(1.0, smoothstep(0.02, 0.82, archAlpha), step(0.5, uVulvaRefine.x) * uIsLabiaArchMesh);
                float seamFShadeFade = smoothstep(0.0, 0.55, archAlpha) * smoothstep(0.06, 0.28, mucosaColor + pigmentColor * 0.65);
                seamFShadeFade *= seamFOuterSkirtFade * refineArchAlphaFade;
                seamFShadeFade *= (1.0 - vestBaseMask * max(v3BlendStr, v3MedRootStr) * 0.94);
                seamFShadeFade *= (1.0 - hoodAnyW * 0.95);
                vec3 seamFShadeTarget = mix(albedo * vec3(0.84, 0.77, 0.72), uSkinShadow * vec3(0.96, 0.90, 0.86), 0.24 * (1.0 - mucosaColor));
                albedo = mix(albedo, seamFShadeTarget, uBetaWarmTransitionZone * seamFShadeFade);
                // 3G (uBetaRefineInnerLabia): very faint natural warm rose-brown tissue tint on inner labia,
                // strongest along the rolled free edges (high pigment) and fading smoothly to 0 before the outer skirt.
                float innerLabiaFade = smoothstep(0.05, 0.42, mucosaColor);
                float freeEdgeWeight = smoothstep(0.14, 0.56, pigmentColor) * smoothstep(0.06, 0.34, mucosaColor);
                float roseBrownStrength = uBetaRefineInnerLabia * clamp(innerLabiaFade * 0.11 + freeEdgeWeight * 0.19, 0.0, 0.28);
                roseBrownStrength *= refineArchAlphaFade;
                roseBrownStrength *= (1.0 - vestBaseMask * max(v3BlendStr, v3MedRootStr) * 0.92);
                roseBrownStrength *= (1.0 - hoodAnyW * 0.95);
                vec3 warmRoseBrown = mix(uSkinShadow * vec3(0.84, 0.64, 0.56), uMucosaDeep * vec3(0.96, 0.78, 0.70), 0.38);
                albedo = mix(albedo, warmRoseBrown, roseBrownStrength);
                float junctionHarmonyStr = max(v3BlendStr, v3MedRootStr * 0.88);
                if (junctionHarmonyStr > 0.001) {
                    vec3 vestibuleHarmonyTone = mix(mucosaVar, uMucosaDeep, (1.0 - clamp(ao, 0.48, 1.0)) * 0.26);
                    albedo = mix(albedo, vestibuleHarmonyTone, vestBaseMask * junctionHarmonyStr * 0.84);
                    // Gently harmonize the outer vestibule floor margin on the patch side so both sides meet seamlessly
                    float vestOuterRim = (1.0 - uIsLabiaArchMesh) *
                        smoothstep(0.38, 0.88, mucosaColor) *
                        (1.0 - smoothstep(0.84, 0.97, wetness)) *
                        smoothstep(0.24, 0.68, ao);
                    albedo = mix(albedo, vestibuleHarmonyTone, vestOuterRim * junctionHarmonyStr * 0.34);
                }
                if (v3PigStr > 0.001) {
                    // Organic subcutaneous vascular transition & gentle non-uniform melanin tone modulation (safely clamped at 3x)
                    float mucBand = 4.0 * mucosaColor * (1.0 - mucosaColor);
                    vec3 vascularDrift = mix(albedo * vec3(1.03, 0.95, 0.94), mix(uSkinShadow, uMucosaBase, 0.45), 0.24);
                    albedo = mix(albedo, vascularDrift, clamp(mucBand * v3PigStr * (0.20 + 0.18 * nHemo), 0.0, 0.82));
                    vec3 melaninDrift = mix(albedo * vec3(0.955, 0.935, 0.925), albedo * vec3(1.035, 1.015, 1.005), clamp(0.5 + v3OrgWarp * 1.15, 0.0, 1.0));
                    albedo = mix(albedo, melaninDrift, clamp(v3PigStr * (0.30 + 0.20 * pigmentColor), 0.0, 0.85));
                }
                // Beta Lab "Tissue texture": uneven colour: darker and lighter blotches on the outer labia and mons, redder
                // and paler patches on the mucosa, and paler, stretched tissue along the tension lines when spread.
                if (uVulvaRealism2.z > 0.5 && uMeshSurfaceFlags.z > 0.5) {
                    float blot = vnoise3(skinPos * vec3(6.5, 4.5, 6.5) + vec3(2.9, 6.1, 0.3));
                    float fleck = vnoise3(skinPos * 55.0 + vec3(1.3, 4.2, 7.7));
                    albedo *= mix(vec3(1.0), mix(vec3(1.05, 1.04, 1.03), vec3(0.91, 0.87, 0.86), blot) * (0.96 + 0.08 * fleck), pelvicSkinZone * 0.9);
                    albedo *= mix(vec3(1.0), mix(vec3(1.05, 1.02, 1.03), vec3(0.94, 0.86, 0.89), blot), mucoTex);
                    albedo = mix(albedo, albedo * vec3(1.10, 1.05, 1.06), clamp(stretchW * 0.12, 0.0, 1.0));
                    albedo = mix(albedo, albedo * vec3(0.62, 0.47, 0.55), clamp(stretchLine * 1.5, 0.0, 1.0));
                }
                if (vestW > 0.01) {
                    albedo *= mix(vec3(1.0), vec3(0.84, 0.62, 0.70), clamp(vestTone.y * vestW, 0.0, 1.0));
                    albedo = mix(albedo, albedo * vec3(1.12, 1.07, 1.08), clamp(vestTone.z * vestW, 0.0, 1.0));
                    albedo *= 1.0 - 0.6 * clamp(vestTone.w * vestW, 0.0, 1.0);
                }
                if (axillaHair > 0.01) {
                    // A shaved underarm: a slightly deeper tone and the grey-blue cast of the hair stubs under the
                    // skin, which is all the follicles amount to at a distance.
                    albedo *= mix(vec3(1.0), vec3(0.91, 0.88, 0.89), axillaHair * 0.8);
                    albedo = mix(albedo, albedo * vec3(0.80, 0.85, 0.95), axillaHair * 0.30);
                    albedo = mix(albedo, vec3(0.16, 0.15, 0.17) + albedo * 0.30, axDots);
                }
                if (uVulvaRealism2.z > 0.5 && uMeshSurfaceFlags.z > 0.5) {
                    // Paler follicle tops, shaved stubble in some, and a few short fine hairs on the outer labia and perineum.
                    float hz = pelvicSkinZone * (1.0 - smoothstep(0.36, 0.56, abs(vRestPos.x))) *
                        smoothstep(-1.15, -0.95, vRestPos.y) * (1.0 - smoothstep(0.55, 0.85, vRestPos.y));
                    // The pubic hair slider: bare follicles at 0, stubble and short fine hairs at the default, and more,
                    // longer, darker hairs above it.
                    float hairS = clamp(uPubicHair, 0.0, 1.0);
                    float hGrow = smoothstep(0.02, 0.45, hairS);
                    float hBush = clamp((hairS - 0.45) / 0.55, 0.0, 1.0);
                    albedo *= 1.0 + 0.10 * min(folH, 1.0) * pelvicSkinZone;
                    albedo = mix(albedo, albedo * vec3(0.55, 0.50, 0.47), folStub * hz * 0.45 * hGrow);
                    if (hz * hGrow > 0.02 && pixelSpan < 0.006) {
                        float hw = max(0.009, pixelSpan * 12.0);
                        float hm = 0.0;
                        if (uVulvaRefine.y > 0.5) {
                            mat2 Rh = mat2(0.848, 0.530, -0.530, 0.848);
                            vec2 hWarp = vec2(vnoise3(vec3(vRestPos.xy * 9.5, 4.2)) - 0.5, vnoise3(vec3(vRestPos.xy * 9.5, 8.7)) - 0.5) * 0.32;
                            vec2 hp = Rh * (vRestPos.xy * 16.5) + hWarp;
                            vec2 hb = floor(hp);
                            float xBias = clamp(vRestPos.x / 0.12, -1.0, 1.0);
                            for (int k = 0; k < 9; k++) {
                                vec2 c = hb + vec2(mod(float(k), 3.0), floor(float(k) / 3.0)) - 1.0;
                                float r1 = hash31(vec3(c, 3.1));
                                float r2 = hash31(vec3(c, 5.7));
                                float r3 = hash31(vec3(c, 8.9));
                                if (r3 < 0.5 + 0.35 * hBush) {
                                    float ang = -1.5708 + (r1 - 0.5) * 1.9 - xBias * 0.25;
                                    vec2 dir = Rh * vec2(cos(ang), sin(ang));
                                    vec2 nrm = vec2(-dir.y, dir.x);
                                    vec2 ctr = c + 0.5 + (vec2(r1, r2) - 0.5) * 0.72;
                                    vec2 d = hp - ctr;
                                    if (dot(d, d) > 1.25) continue;
                                    float len = min((0.28 + 0.42 * r2) * (0.58 + 0.42 * hGrow + 0.30 * hBush), 0.78);
                                    float kap = (r3 - 0.35) * 2.1;
                                    float d2 = dot(d, d);
                                    float uArc = dot(d, dir);
                                    float vArc = dot(d, nrm);
                                    float detA = max(1.0 + kap * kap * d2 - 2.0 * kap * vArc, 1e-4);
                                    float arcD = (2.0 * vArc - kap * d2) / (1.0 + sqrt(detA));
                                    if (abs(arcD) < hw * 1.15) {
                                        float cyA = 1.0 - kap * vArc;
                                        float cxA = kap * uArc;
                                        float sArc = (abs(kap) > 0.05) ? atan(cxA, (abs(cyA) + abs(cxA) < 1e-4) ? 1e-4 : cyA) / kap : uArc;
                                        float sNorm = sArc / len;
                                        if (sNorm >= 0.0 && sNorm <= 1.0) {
                                            float endFade = smoothstep(0.0, 0.16, sNorm) * (1.0 - smoothstep(0.55, 1.0, sNorm));
                                            float wArc = hw * mix(0.95, 0.42, sNorm);
                                            hm = max(hm, (1.0 - smoothstep(wArc * 0.35, wArc, abs(arcD))) * endFade);
                                        }
                                    }
                                }
                            }
                        } else {
                            vec2 hp = vRestPos.xy * 17.0;
                            vec2 hb = floor(hp);
                            for (int k = 0; k < 9; k++) {
                                vec2 c = hb + vec2(mod(float(k), 3.0), floor(float(k) / 3.0)) - 1.0;
                                float r1 = hash31(vec3(c, 3.1));
                                float r2 = hash31(vec3(c, 5.7));
                                float r3 = hash31(vec3(c, 8.9));
                                if (r3 < 0.5 + 0.35 * hBush) {
                                    float ang = -1.5708 + (r1 - 0.5) * 1.9 - sign(vRestPos.x) * 0.25;
                                    vec2 dir = vec2(cos(ang), sin(ang));
                                    vec2 d = hp - c - vec2(r1, r2);
                                    float len = min((0.3 + 0.5 * r2) * (0.6 + 0.4 * hGrow + 0.35 * hBush), 0.98);
                                    float t = clamp(dot(d, dir), 0.0, len);
                                    vec2 off = d - dir * t - vec2(-dir.y, dir.x) * (r3 - 0.25) * 1.4 * t * t;
                                    hm = max(hm, (1.0 - smoothstep(hw * 0.5, hw, length(off))) * (1.0 - 0.6 * t / len));
                                }
                            }
                        }
                        albedo = mix(albedo, albedo * vec3(0.30, 0.25, 0.22), hm * hz * clamp(0.016 / hw, 0.3, 0.85) * min(hGrow * (1.0 + 0.25 * hBush), 1.0));
                    }
                }
                // Apply Option #8 (dorsal hood) & Option #9 (upper hood–mons patch + shoulders) harmonization into surrounding mons pubis skin
                float hoodMonsMix = max(
                    clamp(hoodMonsW * (0.78 + 0.16 * uIsLabiaArchMesh), 0.0, 0.94),
                    clamp(hoodMonsUpperW * 0.92, 0.0, 0.92)
                );
                if (hoodMonsMix > 0.001) {
                    vec3 monsSkinTarget = mix(warmBlush, warmBlush * vec3(1.01, 0.985, 0.975), 0.25 + nMid * 0.20);
                    albedo = mix(albedo, monsSkinTarget, hoodMonsMix);
                }
                // Beta v3 Option 6: variegated light/rosy pigmentation & delicate tonal mottling across tangled inner labial folds
                if (v3FoldStr > 0.001 && innerLabiaFoldsMask > 0.005) {
                    float pigPatch = vnoise3(vRestPos * vec3(16.0, 21.0, 14.0) + vec3(-1.9, 2.6, 1.1));
                    float ridgeLight = smoothstep(0.46, 0.84, tangleHeightC);
                    float creaseRosy = 1.0 - smoothstep(0.18, 0.56, tangleHeightC);
                    vec3 lightTranslucentPink = mix(albedo * vec3(1.07, 0.99, 0.99), mix(uSkinBase, uMucosaBase, 0.56) * vec3(1.06, 0.95, 0.96), 0.34);
                    vec3 rosyCreaseTone = mix(albedo * vec3(0.96, 0.85, 0.86), uMucosaDeep * vec3(1.08, 0.94, 0.94), 0.28);
                    vec3 dappledPigTone = mix(albedo * vec3(0.93, 0.87, 0.85), albedo * vec3(1.05, 0.97, 0.96), pigPatch);
                    float fWeight = innerLabiaFoldsMask * v3FoldStr;
                    albedo = mix(albedo, lightTranslucentPink, ridgeLight * fWeight * 0.42);
                    albedo = mix(albedo, rosyCreaseTone, creaseRosy * fWeight * 0.38);
                    albedo = mix(albedo, dappledPigTone, fWeight * 0.36);
                }

                // v74.0 / v75.0 Beta Lab Vulva Control — Mucosal pinkness (0.0 = exact baseline; shifts dark maroon/reddish-brown
                // cast on labia minora, vestibule, inner introitus rim, inner mucosal folds & subtle inner hood mucosa
                // toward an unmistakable, healthy natural rosy pink while keeping outer labia majora, mons, thighs & face untouched!)
                float pelvicPinkFactor = 0.0;
                if (uBetaV3MucosalPinkness > 0.001 && pelvicRegionMask > 0.01 && isPelvicMucosa > 0.01) {
                    float mucosalPinkZone = smoothstep(0.14, 0.68, mucosaColor) * (1.0 - hoodAnyW * 0.86);
                    float innerHoodSubtle = (1.0 - smoothstep(0.12, 0.28, abs(vRestPos.y - 0.34))) *
                                            (1.0 - smoothstep(0.055, 0.135, abs(vRestPos.x))) *
                                            smoothstep(0.22, 0.58, mucosaColor) * (1.0 - hoodAnyW * 0.90) * 0.40;
                    float pinkRegionW = clamp(max(mucosalPinkZone, innerHoodSubtle), 0.0, 1.0) * pelvicRegionMask * isPelvicMucosa;
                    if (pinkRegionW > 0.001) {
                        pelvicPinkFactor = clamp(pinkRegionW * uBetaV3MucosalPinkness, 0.0, 1.0);
                        float creviceEase = mix(0.48, 1.0, smoothstep(0.08, 0.56, ao));
                        float organicMottle = clamp(0.88 + (nMid - 0.5) * 0.18 + (nHemo - 0.5) * 0.12, 0.74, 1.12);
                        vec3 rosyLightTarget = mix(
                            uSkinBase * vec3(1.06, 0.78, 0.82),
                            vec3(0.96, 0.63, 0.69),
                            0.66
                        );
                        vec3 rosyCreviceTarget = mix(
                            uMucosaDeep * vec3(1.30, 1.22, 1.32),
                            rosyLightTarget * 0.74,
                            0.56
                        );
                        vec3 rosyTarget = mix(rosyCreviceTarget, rosyLightTarget, creviceEase) * organicMottle;
                        float pinkMix = clamp(pelvicPinkFactor * mix(0.68, 0.90, smoothstep(0.30, 0.82, mucosaColor)), 0.0, 0.90);
                        albedo = mix(albedo, rosyTarget, pinkMix);
                    }
                }

                // Tab 3 Lifelike+: Subtle living capillary warmth on cheeks, ears & upper chest (0.0 when OFF -> bit-identical)
                if (uBetaLifeWarmth > 0.001) {
                    float axW = abs(vRestPos.x);
                    float cheekFlush = isHeadRegion *
                        exp(-sq((axW - 0.30) / 0.16) - sq((vRestPos.y - 6.32) / 0.17)) *
                        smoothstep(0.10, 0.55, N.z);
                    float earFlush = isHeadRegion *
                        smoothstep(0.44, 0.62, axW) * exp(-sq((vRestPos.y - 6.34) / 0.22)) * 0.45;
                    float chestFlush = smoothstep(3.45, 4.15, vRestPos.y) * (1.0 - smoothstep(4.78, 5.25, vRestPos.y)) *
                        (1.0 - smoothstep(0.75, 1.38, axW)) * smoothstep(0.15, 0.65, N.z) *
                        (1.0 - dryPigmentMask * 0.75) * 0.62 * uMeshSurfaceFlags.y;
                    float warmthMask = clamp((cheekFlush + earFlush + chestFlush) * (1.0 - mucosa), 0.0, 1.0);
                    float flushMix = clamp(warmthMask * uBetaLifeWarmth * 0.38, 0.0, 0.24);
                    vec3 capillaryTone = albedo * vec3(1.045, 0.915, 0.905);
                    albedo = mix(albedo, capillaryTone, flushMix);
                }

                // v74.0 / v75.0 / v76.0 / v81.0 / v82.0 Soft Natural Hairline Shadow & Living 3-Zone Face Color (strictly head mesh only!)
                float v82LowerLipAoLift = 0.0;
                float nostrilDepth = 0.0;
                float lowerFaceSkin = 0.0;
                float portraitSkin = 0.0;
                float hairOcclusion = 0.0;
                float lipMoistR5 = 0.0; // Round 5 (Refined): where the lips carry a natural wet sheen
                if (isHeadRegion > 0.01 && uMeshSurfaceFlags.w > 0.5) {
                    float v45HairActive = max(uBetaV4FaceHair.x, uBetaV5Flags.x);
                    float cleanForehead = max(max(max(v45HairActive, uBetaClassicFacePolish), uBetaV81Flags.z), max(max(uBetaV82Flags.x, uBetaV82Flags.z), uBetaV82Flags.w));
                    float v84Shade = uBetaV81Flags.w;
                    float axH = mix(abs(vRestPos.x), abs(vRestPos.x) / 1.10, v84Shade);
                    float yH = mix(vRestPos.y, 6.42 + (vRestPos.y - 6.39) / 1.10, v84Shade);
                    float hairlineArchY = 6.78;
                    float hairlineShadow = 0.0;
                    if (yH > 6.10 && N.z > -0.08 && mucosa < 0.99) {
                        float wispDapple = (vnoise3(vRestPos * vec3(24.0, 9.0, 18.0)) - 0.5) * mix(0.092, 0.028, cleanForehead);
                        float fineBreakup = (vnoise3(vRestPos * vec3(68.0, 24.0, 48.0)) - 0.5) * mix(0.042, 0.014, cleanForehead);
                        hairlineArchY = 6.78 - axH * axH * 0.44 - smoothstep(-0.28, 0.32, -vRestPos.x) * 0.062 + wispDapple + fineBreakup;
                        hairlineShadow = smoothstep(hairlineArchY - 0.18, hairlineArchY + 0.06, yH) *
                                         smoothstep(-0.08, 0.55, N.z) * (1.0 - mucosa);
                    }
                    float templeShadow = smoothstep(0.40, 0.61, axH) *
                                         smoothstep(5.96, 6.46, yH) * (1.0 - smoothstep(6.82, 7.12, yH)) *
                                         smoothstep(-0.10, 0.52, N.z) * 0.78;
                    float hairOccGain = mix(0.18, 0.24, max(uBetaRealismFlags1.x, v45HairActive));
                    float hairOcc = clamp(max(hairlineShadow, templeShadow), 0.0, 1.0) * hairOccGain;
                    albedo *= mix(vec3(1.0), vec3(0.78, 0.69, 0.66), hairOcc);

                    // Legacy painted forehead baby-hair stripes: DISABLED when V4/V5 hair OR Classic HD face polish is ON!
                    if (cleanForehead < 0.5) {
                        float babyBandForehead = smoothstep(hairlineArchY - 0.13, hairlineArchY + 0.015, yH) *
                                                 (1.0 - smoothstep(hairlineArchY + 0.05, hairlineArchY + 0.18, yH));
                        float babyBandTemple = smoothstep(0.41, 0.54, axH) * (1.0 - smoothstep(0.60, 0.69, axH)) *
                                               smoothstep(6.22, 6.48, yH) * (1.0 - smoothstep(6.78, 6.94, yH)) * 0.82;
                        float babyZone = clamp(max(babyBandForehead, babyBandTemple), 0.0, 1.0) * smoothstep(0.05, 0.55, N.z) * (1.0 - mucosa);
                        if (babyZone > 0.01) {
                            float sweepCoord = vRestPos.x * 165.0 + vRestPos.y * 58.0 * sign(vRestPos.x - 0.14) + vnoise3(vRestPos * 42.0) * 4.5;
                            float babyFiber = smoothstep(0.45, 0.86, 0.5 + 0.5 * sin(sweepCoord * 6.2831853 * 0.22));
                            float babyVar = smoothstep(0.26, 0.80, vnoise3(vRestPos * vec3(52.0, 18.0, 42.0)));
                            float babyMask = babyZone * babyFiber * (0.44 + 0.56 * babyVar) * 0.42;
                            vec3 babyHairCol = mix(uHairBase * 0.90, uSkinShadow * 0.60, 0.26);
                            albedo = mix(albedo, babyHairCol, babyMask);
                        }
                    }

                    // Living 3-zone portrait skin coloration + delicate youthful under-eye, pore-tone & balanced blush variation
                    float v82SkinFlag = max(uBetaV82Flags.z, uBetaV82Flags.w);
                    float skinPolishFlag = max(max(max(max(uBetaV4FaceHair.w, uBetaV5Flags.y), uBetaClassicFacePolish), uBetaV81Flags.z), v82SkinFlag);
                    float zoneGain = mix(1.0, mix(1.26, mix(1.34, 1.24, v82SkinFlag), max(uBetaV81Flags.z, v82SkinFlag)), skinPolishFlag);
                    if (N.z > 0.14 && mucosa < 0.999) {
                        float oneMinusMuc = 1.0 - mucosa;
                        float cheekRosyBase = exp(-sq((axH - 0.33) / mix(0.18, 0.21, v82SkinFlag)) - sq((yH - 6.22) / mix(0.15, 0.165, v82SkinFlag))) *
                                              smoothstep(0.14, 0.66, N.z) * oneMinusMuc;
                        float noseTipRosy = (N.z > 0.42)
                            ? exp(-sq(axH / 0.105) - sq((yH - 6.12) / 0.115)) * smoothstep(0.42, 0.88, N.z) * oneMinusMuc
                            : 0.0;
                        float underEyeDelicate = (N.z > 0.24)
                            ? exp(-sq((axH - 0.255) / 0.105) - sq((yH - 6.32) / 0.042)) * smoothstep(0.24, 0.76, N.z) * oneMinusMuc
                            : 0.0;
                        float foreheadGold = smoothstep(6.58, 6.86, yH) * (1.0 - smoothstep(0.32, 0.64, axH)) *
                                             smoothstep(0.28, 0.78, N.z) * oneMinusMuc * (1.0 - hairlineShadow);
                        vec3 rosyTint = mix(vec3(1.048, 0.934, 0.928), vec3(1.044, 0.946, 0.936), v82SkinFlag);
                        albedo = mix(albedo, albedo * rosyTint, clamp((cheekRosyBase * mix(0.16, 0.14, v82SkinFlag) + noseTipRosy * 0.10) * zoneGain, 0.0, 0.34));
                        albedo = mix(albedo, albedo * vec3(0.978, 0.962, 0.982), underEyeDelicate * 0.10 * zoneGain);
                        albedo = mix(albedo, albedo * vec3(1.016, 1.004, 0.976), foreheadGold * 0.10 * zoneGain);
                    }
                    if (yH < 5.96 && axH > 0.18 && mucosa < 0.999) {
                        float jawCoolTone = (1.0 - smoothstep(5.64, 5.96, yH)) * smoothstep(0.18, 0.52, axH) * (1.0 - mucosa);
                        albedo = mix(albedo, albedo * vec3(0.986, 0.996, 1.008), jawCoolTone * 0.07 * zoneGain);
                    }
                    if (skinPolishFlag > 0.5 && mucosa < 0.12) {
                        // Subtle living dermal melanin & micro-capillary color grain so close-up facial skin never looks waxy/airbrushed
                        float poreTintScale = mix(0.034, mix(0.046, 0.040, v82SkinFlag), max(uBetaV81Flags.z, v82SkinFlag));
                        float melTintScale = mix(0.032, mix(0.042, 0.036, v82SkinFlag), max(uBetaV81Flags.z, v82SkinFlag));
                        poreTintScale *= mix(1.0, 1.45, uRefinedHead);
                        float poreTintVar = (v4SkinPoreMod - 0.5) * poreTintScale + (nMelanin - 0.5) * melTintScale;
                        albedo *= vec3(1.0 + poreTintVar * 0.78, 1.0 + poreTintVar * 0.96, 1.0 + poreTintVar * 1.14);
                        if ((uBetaV81Flags.z > 0.5 || v82SkinFlag > 0.5) && N.z > 0.08) {
                            // Whisper-soft subtle sub-malar hollow & orbital depth shading to accentuate facial bone structure naturally
                            float oneMinusMucP = 1.0 - mucosa;
                            float subMalarShade = exp(-sq((axH - 0.38) / 0.14) - sq((yH - 6.03) / 0.13)) *
                                                  smoothstep(0.08, 0.56, N.z) * oneMinusMucP;
                            float malarHighlight = (N.z > 0.28)
                                ? exp(-sq((axH - 0.34) / 0.14) - sq((yH - 6.26) / 0.11)) * smoothstep(0.28, 0.76, N.z) * oneMinusMucP
                                : 0.0;
                            float noseBridgeGlow = (v82SkinFlag > 0.5 && N.z > 0.52)
                                ? v82SkinFlag * exp(-sq(axH / mix(0.055, mix(0.036, 0.034, uBetaV81Flags.w), uBetaV82Flags.w)) - sq((yH - 6.18) / 0.145)) *
                                  smoothstep(0.52, 0.90, N.z) * oneMinusMucP
                                : 0.0;
                            float noseTipGlow = (uBetaV81Flags.w > 0.5 && uPortraitDetail < 0.999 && N.z > 0.58)
                                ? uBetaV81Flags.w * (1.0 - uPortraitDetail) * exp(-sq(axH / 0.036) - sq((yH - 6.135) / 0.036)) *
                                  smoothstep(0.58, 0.92, N.z) * oneMinusMucP
                                : 0.0;
                            float noseSideContour = (uBetaV82Flags.w > 0.5 && N.z > 0.26)
                                ? uBetaV82Flags.w * mix(1.0, 1.18, uBetaV81Flags.w) * exp(-sq((axH - mix(0.056, 0.054, uBetaV81Flags.w)) / 0.023) - sq((yH - 6.18) / 0.125)) *
                                  smoothstep(0.26, 0.82, N.z) * oneMinusMucP
                                : 0.0;
                            albedo *= (1.0 - subMalarShade * mix(0.055, mix(0.044, 0.032, uBetaV82Flags.w), v82SkinFlag) - noseSideContour * mix(0.034, 0.040, uBetaV81Flags.w) + malarHighlight * 0.034 + noseBridgeGlow * mix(0.024, mix(0.034, 0.044, uBetaV81Flags.w), uBetaV82Flags.w) + noseTipGlow * 0.034);
                        }
                    }
                    // v78.0 Per-Pixel Photorealistic Portrait Details (Exact head-local coordinates from vRestPos!):
                    // Eliminates vertex-grid aliasing dots on eyebrows AND blurry smudged lip borders!
                    if (uBetaV5Flags.y > 0.5) {
                        float hdy = vRestPos.y - 6.42;
                        float hdz = vRestPos.z - uBetaV5Flags.z;
                        float hlx = vRestPos.x / 1.14;
                        float hly = (hdy * 0.9959527 + hdz * 0.0898785) / 1.14;
                        float hlz = (-hdy * 0.0898785 + hdz * 0.9959527) / 1.14;
                        float axL = abs(hlx);
                        float antMaskL = smoothstep(0.24, 0.52, hlz);

                        // 1. Razor-clean Per-Pixel Dusty-Rose Cupid's-Bow Lips + Crisp Lip-Parting Line
                        float mouthOpen5 = uBetaV5Flags.w;
                        if (hly > -0.52 && hly < -0.28 && axL < 0.24 && antMaskL > 0.02) {
                            float lipU5 = clamp(axL / 0.190, 0.0, 1.35);
                            float lipPartY5 = -0.392 + 0.0110 * lipU5 * lipU5;
                            float cupid5 = 0.0115 * exp(-sq((axL - 0.044) / 0.032)) - 0.0075 * exp(-sq(axL / 0.024));
                            float archSpan5 = pow(max(1.0 - lipU5 * lipU5, 0.0), 0.70);
                            float uTop5 = lipPartY5 + (0.0485 + cupid5) * (0.24 + 0.76 * archSpan5);
                            float lBot5 = lipPartY5 - 0.0685 * (0.22 + 0.78 * pow(max(1.0 - lipU5 * lipU5, 0.0), 0.64));
                            float spanEdge5 = 1.0 - smoothstep(0.86, 1.01, lipU5);
                            float uLipPix = smoothstep(lipPartY5 - 0.004, lipPartY5 + 0.004, hly) *
                                            (1.0 - smoothstep(uTop5 - 0.006, uTop5 + 0.006, hly)) * spanEdge5;
                            float lLipPix = smoothstep(lipPartY5 + 0.004, lipPartY5 - 0.004, hly) *
                                            (1.0 - smoothstep(lBot5 + 0.007, lBot5 - 0.007, hly)) * spanEdge5;
                            float lipPixMask = clamp(max(uLipPix, lLipPix), 0.0, 1.0) * antMaskL * (1.0 - mouthOpen5 * 0.65);

                            // Natural soft matte-satin dusty-rose pigment with subtle fine vertical lip micro-creases
                            float lipMicro = vnoise3(vec3(hlx * 135.0, hly * 32.0, hlz * 28.0));
                            float upperShade = mix(1.0, 0.91, uLipPix);
                            vec3 dustyRose = mix(albedo * vec3(1.02, 0.74, 0.74), vec3(0.64, 0.34, 0.36), 0.46) *
                                             upperShade * mix(0.95, 1.05, lipMicro);
                            albedo = mix(albedo, dustyRose, lipPixMask * 0.78);

                            // Crisp delicate lip-parting shadow line & subtle mouth-corner dimples
                            float partLine5 = exp(-sq((hly - lipPartY5) / 0.0048)) * (1.0 - smoothstep(0.84, 1.00, lipU5)) *
                                              antMaskL * (1.0 - mouthOpen5 * 0.85);
                            float cornerSh5 = exp(-sq((axL - 0.188) / 0.018) - sq((hly - (lipPartY5 + 0.002)) / 0.014)) *
                                              antMaskL * (1.0 - mouthOpen5 * 0.5);
                            albedo *= (1.0 - partLine5 * 0.42 - cornerSh5 * 0.22);
                        }

                        // 2. Per-Pixel Silky Feathered Chestnut Eyebrows (ZERO vertex-grid notches/dots!)
                        if (hly > 0.10 && hly < 0.24 && axL > 0.07 && axL < 0.44 && antMaskL > 0.02) {
                            float bArchY5 = 0.140 + 0.041 * exp(-sq((axL - 0.278) / 0.112)) -
                                            0.011 * smoothstep(0.165, 0.088, axL) -
                                            0.030 * smoothstep(0.295, 0.415, axL);
                            float bThick5 = 0.0205 * (1.0 - 0.56 * smoothstep(0.265, 0.405, axL)) *
                                            (0.76 + 0.24 * smoothstep(0.088, 0.145, axL));
                            float bVert5 = exp(-sq((hly - bArchY5) / max(bThick5, 0.006)));
                            float bHoriz5 = smoothstep(0.086, 0.132, axL) * (1.0 - smoothstep(0.355, 0.418, axL));
                            float bMask5 = clamp(bVert5 * bHoriz5 * antMaskL, 0.0, 1.0);
                            if (bMask5 > 0.005) {
                                float archSlope5 = mix(0.38, 1.35, smoothstep(0.09, 0.39, axL));
                                vec3 bCoord5 = vec3(axL * 105.0 - hly * (62.0 * archSlope5), hly * 195.0 + axL * 34.0, hlz * 28.0);
                                float bh1 = vnoise3(bCoord5);
                                float bh2 = vnoise3(bCoord5 * vec3(2.2, 1.9, 1.5) + vec3(2.7, -1.9, 1.3));
                                float bHairs5 = clamp(bh1 * 0.58 + bh2 * 0.42, 0.0, 1.0);
                                float medFeather5 = 0.48 + 0.52 * smoothstep(0.090, 0.168, axL);
                                vec3 bCol5 = mix(uHairBase * vec3(0.64, 0.60, 0.56), vec3(0.18, 0.12, 0.09), 0.32);
                                vec3 bUnder5 = mix(albedo * 0.84, bCol5, 0.62);
                                vec3 bTop5 = bCol5 * mix(0.78, 1.14, bHairs5);
                                albedo = mix(albedo, bUnder5, bMask5 * 0.66 * medFeather5);
                                albedo = mix(albedo, bTop5, bMask5 * mix(0.38, 0.84, smoothstep(0.22, 0.74, bHairs5)) * medFeather5);
                            }
                        }

                        // 3. Crisp Soft Nostril Shading & Delicate Upper-Lid Crease Warmth
                        if (hly > -0.27 && hly < -0.18 && axL < 0.14 && antMaskL > 0.02) {
                            float nosDark5 = exp(-sq((axL - 0.050) / 0.018) - sq((hly + 0.228) / 0.012)) * antMaskL;
                            albedo *= (1.0 - nosDark5 * 0.44);
                        }
                    } else if (uBetaClassicFacePolish > 0.5 || uBetaV81Flags.y > 0.5 || uBetaV82Flags.x > 0.5 || uBetaV82Flags.y > 0.5 || uBetaV82Flags.z > 0.5 || uBetaV82Flags.w > 0.5) {
                        // v80.0 / v81.0 / v82.0 / v83.0 Classic Blossom HD Per-Pixel Lips (orthognathic Steiner profile & cosine-oval jaw-tracked in v83!),
                        // Silky Feathered Eyebrows & Oblique Teardrop Nostrils/Alar Wings
                        float v83Face = uBetaV82Flags.w;
                        float v84Face = uBetaV81Flags.w;
                        float hCyC = mix(6.42, 6.39, v84Face);
                        float hScaleC = mix(1.14, 1.254, v84Face);
                        float hdyC = vRestPos.y - hCyC;
                        float hdzC = vRestPos.z - uBetaV5Flags.z;
                        float hlxC = vRestPos.x / hScaleC;
                        float hlyC = (hdyC * 0.9959527 + hdzC * 0.0898785) / hScaleC;
                        float hlzC = (-hdyC * 0.0898785 + hdzC * 0.9959527) / hScaleC;
                        float surfaceZ = hlzC;
                        // v85: map back into the sculpt space (mirrors lowerFaceForwardShift / orbitRecessShift); not for the original v84 head
                        hlzC += v84Face * (1.0 - uHeadOriginal) * (0.024 * (0.40 + 0.60 * mix(smoothstep(0.010, 0.150, abs(hlxC)), 1.0, smoothstep(0.10, 0.22, hlyC))) * smoothstep(-0.34, -0.14, hlyC) * (1.0 - smoothstep(0.24, 0.38, hlyC)) * smoothstep(0.15, 0.40, hlzC) -
                                           0.050 * (1.0 - smoothstep(-0.26, -0.02, hlyC)) * smoothstep(0.00, 0.45, hlzC));
                        // v86: undo the reference-head shape field around the mouth (lips sit ~1.5-2.5 mm further forward)
                        hlzC -= v84Face * (1.0 - uHeadOriginal) * (0.0150 + 0.0095 * smoothstep(0.0, 0.17, abs(hlxC))) * exp(-sq((hlyC + 0.405) / 0.055)) * smoothstep(0.30, 0.50, hlzC);
                        float axC = abs(hlxC);
                        float antMaskC = smoothstep(0.24, 0.54, hlzC);
                        float v82MouthOn = max(uBetaV82Flags.z, v83Face);
                        float v81Or82Mouth = max(uBetaV81Flags.y, v82MouthOn);

                        if (uRefinedHead > 0.5) {
                            // Diffuse shadow cast by the bob along the temples and beneath the bangs.
                            float sides = smoothstep(0.30, 0.56, axC) * smoothstep(-0.62, -0.15, hlyC);
                            float fringe = smoothstep(0.105, 0.305, hlyC) * smoothstep(0.26, 0.57, hlzC);
                            float shade = max(sides, fringe) * smoothstep(-0.32, 0.23, hlzC);
                            albedo *= 1.0 - mix(vec3(0.33, 0.43, 0.47), vec3(0.25, 0.305, 0.325), uPortraitDetail) * shade;
                            if (uPortraitDetail > 0.5) {
                                // Keep the break-up attached to the head. Use broad colour variation
                                // under the fine grain, fading through the ears and into the neck.
                                portraitSkin = smoothstep(-0.80, -0.60, hlyC) * smoothstep(-0.15, 0.37, surfaceZ) *
                                    (1.0 - smoothstep(0.035, 0.21, mucosa));
                                hairOcclusion = shade * portraitSkin;
                                float warmth = (nHemo - 0.5) * 0.12 + (nMid - 0.5) * 0.05;
                                albedo *= 1.0 + portraitSkin * (vec3(0.036, -0.027, -0.036) +
                                    vec3(0.32, -0.56, -0.62) * warmth + (nMacro - 0.5) * 0.046);
                            }
                        }

                        if (uPortraitDetail > 0.5 && hlyC < -0.10) {
                            // Retain the irregular fine grain in the diffuse colour even away from the key light.
                            // A separate, softer colour variation keeps the jaw from reading as a single flat tone.
                            lowerFaceSkin = smoothstep(-0.78, -0.61, hlyC) * (1.0 - smoothstep(-0.34, -0.10, hlyC)) *
                                smoothstep(0.04, 0.42, surfaceZ) * (1.0 - smoothstep(0.04, 0.19, mucosa));
                            float detail = 1.0 - smoothstep(3.6, 6.2, camDist);
                            float fine = (v4SkinPoreMod - 0.5) * 0.155 + (hC - 0.60) * 0.068;
                            vec3 warmth = vec3(0.022, -0.034, -0.046) + vec3(0.018, -0.048, -0.046) * (nMid - 0.5);
                            albedo *= 1.0 + lowerFaceSkin * (warmth + (nMelanin - 0.5) * 0.037 +
                                (nMicro - 0.5) * 0.034 + fine * detail);
                        }

                        // Refined head only: living skin colour instead of one flat beige — rosy cheek apples swept up toward
                        // the temples, warmer nose tip and alae, soft warm-taupe upper lids, pink inner canthi, and a slightly
                        // deeper, warmer tone at the face's edges and under the cheekbones.
                        if (v84Face > 0.5 && uHeadOriginal < 0.5 && hlyC > -0.62 && hlyC < 0.24 && antMaskC > 0.02) {
                            float bU = (axC - 0.270) * 0.940 + (hlyC + 0.130) * 0.342;
                            float bV = -(axC - 0.270) * 0.342 + (hlyC + 0.130) * 0.940;
                            float blushR = exp(-sq(bU / (0.124 + 0.020 * uPortraitDetail)) - sq(bV / (0.080 + 0.022 * uPortraitDetail))) * antMaskC;
                            float noseWarmR = exp(-sq(axC / 0.072) - sq((hlyC + 0.195) / 0.058)) * antMaskC;
                            float lidTaupeR = (hlzC > 0.46)
                                ? exp(-sq((axC - 0.262) / 0.088) - sq((hlyC - 0.098) / 0.030)) * smoothstep(0.46, 0.58, hlzC)
                                : 0.0;
                            float canthusR = (hlzC > 0.44)
                                ? exp(-sq((axC - 0.138) / 0.020) - sq((hlyC - 0.040) / 0.020)) * smoothstep(0.44, 0.56, hlzC)
                                : 0.0;
                            float edgeR = smoothstep(0.30, 0.47, axC) * (1.0 - smoothstep(0.10, 0.22, hlyC));
                            float hollowR = exp(-sq((axC - 0.340) / 0.070) - sq((hlyC + 0.265) / 0.060));
                            // Soft orbital shadow follows the lower lid and fades over the cheek.
                            float orbitU = (axC - 0.252) / 0.121;
                            float orbitY = 0.008 * orbitU + 0.032 * orbitU * orbitU;
                            float underEyeR = exp(-sq(orbitU * 0.91) - sq((hlyC - orbitY + 0.019) / 0.036)) * antMaskC;
                            float socketR = exp(-sq((axC - 0.250) / 0.137) - sq((hlyC - 0.071) / 0.104)) * antMaskC;
                            albedo = mix(albedo, albedo * mix(vec3(1.085, 0.835, 0.865), vec3(1.060, 0.840, 0.920), uPortraitDetail), blushR * (0.54 + 0.14 * uFaceExpr.y));
                            albedo = mix(albedo, albedo * vec3(1.045, 0.885, 0.880), noseWarmR * (0.48 - 0.26 * uPortraitDetail + 0.08 * uFaceExpr.y));
                            albedo = mix(albedo, albedo * vec3(0.930, 0.860, 0.850), lidTaupeR * 0.40);
                            albedo = mix(albedo, albedo * vec3(1.000, 0.820, 0.830), canthusR * 0.45);
                            albedo = mix(albedo, albedo * vec3(0.960, 0.905, 0.880), clamp(edgeR * 0.32 + hollowR * 0.10, 0.0, 0.5));
                            albedo *= 1.0 - underEyeR * vec3(0.033, 0.058, 0.052) - socketR * vec3(0.078, 0.125, 0.14);
                            // Blend bridge shading into the inner sockets and the rounded tip.
                            float dorsum = smoothstep(-0.20, 0.04, hlyC);
                            float sideWall = mix(0.078, 0.050, dorsum);
                            float bridge = exp(-sq((axC - sideWall) / 0.033) - sq((hlyC + 0.080) / 0.136)) * antMaskC;
                            float ridge = exp(-sq(axC / 0.033) - sq((hlyC + 0.072) / 0.120)) * antMaskC;
                            float grain = (v4SkinPoreMod - 0.5) * (1.0 - smoothstep(2.8, 5.2, camDist));
                            albedo *= 1.0 + ridge * 0.043 + (ridge + bridge) * grain * 0.105;
                            float tip = (uPortraitDetail < 0.999)
                                ? exp(-sq(axC / 0.040) - sq((hlyC + 0.193) / 0.027)) * antMaskC
                                : 0.0;
                            albedo *= 1.0 - bridge * vec3(0.108, 0.152, 0.167) * (1.0 - 0.52 * uPortraitDetail) + tip * vec3(0.17, 0.14, 0.12) * (1.0 - uPortraitDetail);
                            if (uPortraitDetail > 0.5) {
                                // Continuous skin colour across the dorsum. Let the light define the tip.
                                float pyramid = exp(-sq(axC / 0.154) - sq((hlyC + 0.120) / 0.164)) * antMaskC;
                                float tone = (nMelanin - 0.5) * 0.06 + (nMicro - 0.5) * 0.075;
                                albedo *= 1.0 + pyramid * (vec3(0.016, -0.010, -0.008) + 0.150 * grain + tone);
                                albedo *= 1.0 + blushR * vec3(0.026, -0.046, -0.024) -
                                    socketR * vec3(0.040, 0.066, 0.076) - underEyeR * vec3(0.018, 0.030, 0.028);
                            }
                        }

                        // 1. Plush Natural Satin Dusty-Rose Cupid's-Bow Lips — retains 100% pigmentation & bright outer lower-lip volume when mouth opens!
                        float mouthOpenC = uBetaV5Flags.w;
                        float lipMinYC = mix(mix(-0.66, -0.74, v82MouthOn), -0.80, v84Face);
                        if (hlyC > lipMinYC && hlyC < mix(-0.30, -0.26, v84Face) && axC < mix(0.24, 0.28, v84Face) && antMaskC > 0.02) {
                            float lipHalfWC = mix(mix(mix(mix(0.178, 0.168, max(uBetaV82Flags.x, uBetaV82Flags.z)), 0.158, v83Face), 0.178, v84Face), mix(mix(mix(0.178, 0.168, max(uBetaV82Flags.x, uBetaV82Flags.z)), 0.158, v83Face), 0.150, v84Face), uHeadOriginal);
                            float lipUC = clamp(axC / lipHalfWC, 0.0, 1.35);
                            // Match BlossomCraniofacialV84Builder.lipPartYAt on the Refined head.
                            float cornerRise = mix(mix(0.0140, 0.0115, v83Face), mix(0.0135, ${BlossomCraniofacialV84Builder.LIP_CORNER_RISE}, uRefinedHead), v84Face);
                            float lipPartYC = mix(mix(-0.440, -0.414, v83Face), -0.415, v84Face) + cornerRise * lipUC * lipUC +
                                uFaceExpr.y * 0.013 * smoothstep(0.32, 0.96, lipUC);
                            float cupidC = mix(0.0088, mix(0.0114, 0.0130, v84Face), v83Face) * exp(-sq((axC - mix(0.043, mix(0.037, 0.035, v84Face), v83Face)) / mix(0.028, 0.022, v83Face))) -
                                           mix(0.0068, mix(0.0088, 0.0102, v84Face), v83Face) * exp(-sq(axC / mix(0.027, 0.020, v83Face)));
                            // Refined head: a gentler cupid's bow (low rounded peaks, shallow dip) instead of a drawn-on "M"
                            cupidC = mix(cupidC, 0.0088 * exp(-sq((axC - 0.040) / 0.032)) - 0.0062 * exp(-sq(axC / 0.028)), v84Face * (1.0 - uHeadOriginal));
                            float archSpanC = pow(max(1.0 - lipUC * lipUC, 0.0), mix(0.68, 0.78, v84Face));
                            float lowerSpanC = pow(max(1.0 - lipUC * lipUC, 0.0), mix(0.62, 0.74, v84Face));
                            float ovalC = mix(pow(max(cos(clamp(axC / mix(0.162, mix(0.156, 0.180, v84Face), v83Face), 0.0, 1.0) * 1.5707963), 0.0), mix(1.45, mix(1.05, 1.06, v84Face), v83Face)), pow(max(cos(clamp(axC / mix(0.162, mix(0.156, 0.152, v84Face), v83Face), 0.0, 1.0) * 1.5707963), 0.0), mix(1.45, mix(1.05, 1.06, v84Face), v83Face)), uHeadOriginal);
                            float openShiftU = mix(
                                uBetaV81Flags.y * mouthOpenC * 0.020 * (0.18 + 0.82 * archSpanC),
                                mouthOpenC * mix(0.024, mix(0.022, 0.027, v84Face), v83Face) * (0.12 + 0.88 * ovalC),
                                v82MouthOn
                            );
                            float openShiftL = mix(
                                uBetaV81Flags.y * mouthOpenC * 0.092 * (0.12 + 0.88 * lowerSpanC),
                                mouthOpenC * mix(0.092, mix(0.118, 0.114, v84Face), v83Face) * (0.08 + 0.92 * ovalC),
                                v82MouthOn
                            );
                            float openAmt83 = v83Face * smoothstep(0.04, 0.20, mouthOpenC);
                            float uInnerC = lipPartYC + openShiftU;
                            float lInnerC = lipPartYC - openShiftL - uFaceExpr.z * 0.005 * lowerSpanC;
                            float uTopC = mix(uInnerC + (mix(0.046, mix(0.048, 0.056, v84Face), v83Face) + cupidC) * (mix(0.22, mix(0.24, 0.18, v84Face), v83Face) + mix(0.78, mix(0.76, 0.82, v84Face), v83Face) * archSpanC), uInnerC + (mix(0.046, mix(0.048, 0.040, v84Face), v83Face) + cupidC) * (mix(0.22, mix(0.24, 0.18, v84Face), v83Face) + mix(0.78, mix(0.76, 0.82, v84Face), v83Face) * archSpanC), uHeadOriginal);
                            float lBotC = mix(lInnerC - mix(mix(0.062, 0.066, uBetaV82Flags.z), mix(0.058, 0.074, v84Face), v83Face) * (mix(0.20, mix(0.22, 0.16, v84Face), v83Face) + mix(0.80, mix(0.78, 0.84, v84Face), v83Face) * lowerSpanC), lInnerC - mix(mix(0.062, 0.066, uBetaV82Flags.z), mix(0.058, 0.049, v84Face), v83Face) * (mix(0.20, mix(0.22, 0.16, v84Face), v83Face) + mix(0.80, mix(0.78, 0.84, v84Face), v83Face) * lowerSpanC), uHeadOriginal);
                            // Refined head: lips fade into the corners over a longer span instead of stopping
                            float refinedLipC = v84Face * (1.0 - uHeadOriginal);
                            float spanEdgeC = 1.0 - smoothstep(mix(mix(0.86, 0.82, v84Face), 0.70, refinedLipC) - 0.06 * uPortraitDetail, mix(1.01, 1.05, refinedLipC) - 0.09 * uPortraitDetail, lipUC);
                            // Feather the upper pigment boundary around the existing bow, retaining the lip volume.
                            float upperFeatherC = mix(0.0065, 0.0090, refinedLipC) +
                                uPortraitDetail * (0.003 + 0.003 * smoothstep(0.18, 0.80, lipUC));
                            float uLipPixC = smoothstep(uInnerC - 0.0045 - 0.008 * openAmt83, uInnerC + 0.0045, hlyC) *
                                             (1.0 - smoothstep(uTopC - upperFeatherC, uTopC + upperFeatherC, hlyC)) * spanEdgeC;
                            float lLipPixC = smoothstep(lInnerC + 0.0055 + 0.016 * openAmt83, lInnerC - 0.0045, hlyC) *
                                             (1.0 - smoothstep(lBotC + 0.0075 + 0.0015 * refinedLipC, lBotC - 0.0075 - 0.0015 * refinedLipC, hlyC)) * spanEdgeC;
                            float lipOpenKeepC = mix(1.0 - mouthOpenC * 0.12, 1.0, v81Or82Mouth);
                            // Seamless overlap between moist inner lip roll and dark burgundy oral sleeve
                            // Compensate for natural mouth-corner facial curvature (+0.68*axC^2) in v84 so upper & lower
                            // lip vermilion stays continuous and unbroken from corner to corner across full mouthOpen!
                            float curvedLipZ84 = hlzC + 0.68 * axC * axC;
                            float lipFrontGuard = mix(
                                mix(1.0, smoothstep(0.56, 0.63, hlzC), openAmt83),
                                mix(1.0, smoothstep(mix(0.60, 0.57, uHeadOriginal), mix(0.68, 0.65, uHeadOriginal), curvedLipZ84) * (1.0 - smoothstep(0.46, 0.70, mucosa)), openAmt83),
                                v84Face
                            );
                            float lipPixMaskC = clamp(max(uLipPixC, lLipPixC), 0.0, 1.0) * antMaskC * lipOpenKeepC * lipFrontGuard;

                            // The lower corners stretch beyond the analytic oval when speaking.
                            // Follow the mesh's vermilion weight there, stopping at the recessed sleeve.
                            if (uPortraitDetail > 0.5 && mouthOpenC > 0.04) {
                                float lipRoll = smoothstep(0.055, 0.26, mucosa) * (1.0 - smoothstep(0.28, 0.48, mucosa));
                                lipPixMaskC = max(lipPixMaskC, 0.89 * lipRoll * antMaskC * openAmt83);
                            }

                            // Lift lower-lip vertex AO in v82/v83/v84 when open so outer lower lip NEVER turns muddy brown!
                            if (v82MouthOn > 0.5 && mouthOpenC > 0.04) {
                                v82LowerLipAoLift = clamp(lLipPixC * lipFrontGuard * smoothstep(0.04, 0.25, mouthOpenC) * smoothstep(0.52, 0.61, hlzC), 0.0, 1.0);
                            }

                            float lipMicroC = vnoise3(vec3(hlxC * 138.0, hlyC * (32.0 + 40.0 * uPortraitDetail), hlzC * 28.0));
                            float upperShadeC = mix(1.0, 0.915, uLipPixC);
                            // Richer inner-vermilion warmth near the parted lip edge when mouth opens
                            float innerLipRimC = v81Or82Mouth * mouthOpenC * lipFrontGuard * (
                                exp(-sq((hlyC - (uInnerC + 0.008)) / 0.012)) * uLipPixC +
                                exp(-sq((hlyC - (lInnerC - 0.006)) / 0.014)) * lLipPixC
                            );
                            vec3 lipBaseRoseC = mix(mix(vec3(0.65, 0.35, 0.37), vec3(0.69, 0.38, 0.40), v82MouthOn), mix(vec3(0.67, 0.36, 0.38), mix(vec3(0.64, 0.315, 0.325), vec3(0.73, 0.43, 0.42), uHeadOriginal), v84Face), v83Face);
                            vec3 dustyRoseC = mix(albedo * vec3(1.03, 0.76, 0.76), lipBaseRoseC, mix(0.45, mix(0.58, mix(0.70, 0.54, uHeadOriginal), v84Face), v83Face) + innerLipRimC * 0.16) *
                                              upperShadeC * mix(0.95, 1.05, lipMicroC);
                            // Smooth wet rose-to-burgundy darkening along the inner turning roll of open lips
                            float innerLipRollDark = mix(openAmt83 * lLipPixC * (1.0 - smoothstep(mix(0.57, 0.62, v84Face), mix(0.64, 0.70, v84Face), mix(hlzC, curvedLipZ84, v84Face))), openAmt83 * lLipPixC * (1.0 - smoothstep(mix(0.57, 0.59, v84Face), mix(0.64, 0.67, v84Face), mix(hlzC, curvedLipZ84, v84Face))), uHeadOriginal);
                            dustyRoseC = mix(dustyRoseC, vec3(0.28, 0.095, 0.108), innerLipRollDark * 0.78);
                            if (refinedLipC > 0.5) {
                                // Refined head: lips with depth instead of one flat colour — a touch more rose, deeper at the
                                // vermilion border and the parting, a fuller pale centre on the lower lip, fine vertical lip lines
                                float lipBorderC = exp(-sq((hlyC - uTopC) / 0.0070)) * uLipPixC + exp(-sq((hlyC - lBotC) / 0.0110)) * lLipPixC;
                                float lipPartDeepC = exp(-sq((hlyC - lipPartYC) / 0.0110)) * (1.0 - mouthOpenC);
                                float lowerFullC = exp(-sq((hlyC - (lInnerC - 0.032)) / 0.016)) * lLipPixC * (1.0 - smoothstep(0.05, 0.62, lipUC));
                                float upperFullC = exp(-sq((hlyC - (uInnerC + 0.020)) / 0.012)) * uLipPixC * (1.0 - smoothstep(0.10, 0.55, lipUC));
                                // Radial folds turn with the lip roll. Keep the wet band broken into short glints.
                                float foldX = hlxC + uPortraitDetail * (hlxC * (hlyC - mix(lInnerC, uInnerC, uLipPixC)) * 1.5 +
                                    (lipMicroC - 0.5) * 0.0035 + (nMicro - 0.5) * 0.0016);
                                float lipLinesC = vnoise3(vec3(foldX * 460.0, hlyC * (16.0 + 64.0 * uPortraitDetail), 3.7));
                                dustyRoseC *= vec3(1.055, 0.976, 0.985);
                                // Round 5 (owner: lipstick look): only a faint deepening at the border, not a drawn liner
                                dustyRoseC *= 1.0 - 0.05 * lipBorderC - (0.12 + 0.13 * uPortraitDetail) * lipPartDeepC;
                                dustyRoseC *= 1.0 + 0.11 * lowerFullC + 0.06 * upperFullC;
                                // Round 4: lip lines vary in strength along the lip instead of one even comb
                                dustyRoseC *= 1.0 + (lipLinesC - 0.5) * (0.035 + 0.045 * vnoise3(vec3(hlxC * 38.0, hlyC * 26.0, 1.9)));
                                // Round 5 (owner: lips one even colour): the upper lip a shade deeper and cooler than the lower,
                                // a redder wet band along the parting, a broad soft pigment drift, and colour that thins
                                // toward the corners so they melt into the skin instead of ending in a pink point
                                float upperOnlyC = uLipPixC * (1.0 - lLipPixC);
                                dustyRoseC *= mix(vec3(1.0), vec3(0.965, 0.945, 0.958), upperOnlyC);
                                dustyRoseC *= mix(vec3(1.0), vec3(1.0, 0.935, 0.950), lipPartDeepC);
                                dustyRoseC *= 1.0 + 0.05 * exp(-sq((hlyC - (lInnerC - 0.030)) / 0.020)) * lLipPixC * (1.0 - smoothstep(0.20, 0.80, lipUC));
                                float lipMottleC = vnoise3(vec3(hlxC * 21.0, hlyC * 29.0, 5.3));
                                dustyRoseC *= vec3(1.0 + (lipMottleC - 0.5) * 0.06, 1.0 + (lipMottleC - 0.5) * 0.075, 1.0 + (lipMottleC - 0.5) * 0.065);
                                dustyRoseC = mix(dustyRoseC, albedo * vec3(0.975, 0.875, 0.870), smoothstep(0.52, 0.97, lipUC) * 0.50);
                                // Round 5 (owner: lips look lipstick-coated): unmade-up lips — fine vertical lines a step finer than
                                // the Round 4 comb, ~18% less saturated and a touch rosier rather than coral, still pink
                                float lipFineC = vnoise3(vec3(foldX * 920.0, hlyC * (22.0 + 143.0 * uPortraitDetail), 7.1));
                                dustyRoseC *= 1.0 + (lipFineC - 0.5) * (0.045 + 0.045 * uPortraitDetail);
                                float lipLumC = dot(dustyRoseC, vec3(0.299, 0.587, 0.114));
                                dustyRoseC = mix(vec3(lipLumC), dustyRoseC, 0.82) * vec3(1.000, 0.985, 1.005);
                                // moisture sits on the fullest part of the lower lip, the upper-lip tubercle and just inside the
                                // parting, broken up by the lip lines and patchy — never one even gloss over the whole lip
                                float moistLowerC = exp(-sq((hlyC - (lInnerC - 0.024)) / 0.013) - sq(axC / 0.070)) * lLipPixC;
                                float moistUpperC = exp(-sq((hlyC - (uInnerC + 0.012)) / 0.008) - sq(axC / 0.035)) * uLipPixC;
                                float moistPartC = exp(-sq((hlyC - lipPartYC) / 0.0090)) * (1.0 - smoothstep(0.30, 0.75, lipUC));
                                float moistBreakC = smoothstep(0.25, 0.75, lipLinesC) * (0.45 + 0.55 * smoothstep(0.30, 0.70, vnoise3(vec3(hlxC * 60.0, hlyC * 48.0, 2.3))));
                                lipMoistR5 = clamp(moistLowerC + 0.70 * moistUpperC + 0.45 * moistPartC, 0.0, 1.0) * moistBreakC * lipPixMaskC;
                            }
                            albedo = mix(albedo, dustyRoseC, lipPixMaskC * mix(mix(0.78, 0.85, v81Or82Mouth), mix(0.88, mix(0.90, 0.82, uHeadOriginal), v84Face), v83Face));
                            // v85: pale vermilion-border roll just above the upper lip line (reference cupid's bow definition)
                            albedo *= 1.0 + refinedLipC * mix(0.038, 0.014, uPortraitDetail) * exp(-sq((hlyC - (uTopC + 0.0075)) / 0.0042)) * spanEdgeC * antMaskC * (1.0 - mouthOpenC * 0.5);
                            // Round 4 (Refined): a faint pale rim under the lower vermilion border defines the lower lip edge
                            albedo *= 1.0 + refinedLipC * 0.032 * exp(-sq((hlyC - (lBotC - 0.0085)) / 0.0055)) * spanEdgeC * antMaskC;

                            if (uPortraitDetail > 0.5) {
                                // A soft pigment transition follows the two moving borders independently.
                                float edge = max(hlyC - uTopC, lBotC - hlyC);
                                float roll = (1.0 - smoothstep(-0.006, 0.017, edge)) * spanEdgeC * antMaskC * lipFrontGuard;
                                float tint = roll * (1.0 - 0.7 * lipPixMaskC);
                                albedo *= 1.0 - vec3(0.033, 0.116, 0.105) * tint;
                                albedo *= 1.0 + vec3(0.085, -0.075, -0.052) * lipPixMaskC;
                                float underLip = exp(-sq((hlyC - lBotC + 0.015) / 0.022) - sq(axC / 0.112));
                                float cupid = exp(-sq((hlyC - uTopC - 0.006) / 0.011) - sq(axC / 0.072));
                                albedo *= 1.0 + (0.062 * cupid - vec3(0.085, 0.124, 0.124) * underLip) * antMaskC;
                            }

                            // Deepen recessed oral cavity: v84 uses true 3D mucosal sleeve depth + vertex mucosa (zero rectangular cutout!),
                            // while v81/v82/v83 preserve their exact legacy cavityGapC mask.
                            if (v84Face > 0.5 && mouthOpenC > 0.03) {
                                float v84SleeveDeep = mix(smoothstep(0.69, 0.55, curvedLipZ84) * smoothstep(0.32, 0.64, mucosa) * smoothstep(0.03, 0.18, mouthOpenC), smoothstep(0.66, 0.52, curvedLipZ84) * smoothstep(0.32, 0.64, mucosa) * smoothstep(0.03, 0.18, mouthOpenC), uHeadOriginal);
                                vec3 v84OralShade = mix(mix(vec3(0.32, 0.105, 0.120), vec3(0.14, 0.038, 0.048), smoothstep(0.67, 0.47, curvedLipZ84)), mix(vec3(0.32, 0.105, 0.120), vec3(0.14, 0.038, 0.048), smoothstep(0.64, 0.44, curvedLipZ84)), uHeadOriginal);
                                albedo = mix(albedo, v84OralShade, v84SleeveDeep * 0.94);
                            } else if (v81Or82Mouth > 0.5 && mouthOpenC > 0.04) {
                                float cavityDepthGuard = mix(1.0, 1.0 - smoothstep(mix(0.55, 0.59, v83Face), mix(0.62, 0.66, v83Face), hlzC), v82MouthOn);
                                float cavityGapC = smoothstep(lInnerC + mix(-0.003, -0.036, v83Face), lInnerC + mix(0.008, -0.010, v83Face), hlyC) *
                                                   (1.0 - smoothstep(uInnerC - mix(0.008, 0.004, v82MouthOn), uInnerC + mix(0.003, 0.016, v83Face), hlyC)) *
                                                   (1.0 - smoothstep(mix(0.80, 0.86, v83Face), mix(0.98, 1.01, v83Face), lipUC)) * smoothstep(0.04, 0.22, mouthOpenC) * cavityDepthGuard;
                                vec3 cavityShadeC = mix(vec3(0.11, 0.032, 0.038), vec3(0.16, 0.044, 0.052), v83Face);
                                albedo = mix(albedo, cavityShadeC, cavityGapC * mix(0.88, 0.96, v83Face));
                            }

                            // Soft natural lip-parting crease & delicate mouth-corner shadow
                            // Round 5 (Refined, owner: hard corners): the parting line thins out before the corner and the
                            // corner shadow is a broader, fainter blur instead of a dark point that runs on past the lips
                            float partLineC = exp(-sq((hlyC - lipPartYC) / 0.0046)) *
                                              (1.0 - smoothstep(mix(0.82, 0.58, refinedLipC), mix(0.99, 0.94, refinedLipC), lipUC)) *
                                              antMaskC * (1.0 - mouthOpenC * 0.85);
                            float cornerShC = exp(-sq((axC - (lipHalfWC - 0.003)) / mix(0.017, 0.026, refinedLipC)) - sq((hlyC - (lipPartYC + 0.002)) / mix(0.014, 0.020, refinedLipC))) *
                                              antMaskC * (1.0 - mouthOpenC * mix(0.45, 0.72, v83Face)) * mix(1.0, 0.70, refinedLipC);
                            if (uPortraitDetail > 0.5) {
                                // Let the mesh carry the dimple. Fade contact into the cheek before the
                                // resting curve extends past the opening, with a slightly different falloff per side.
                                float corner = smoothstep(0.62, 0.98 - 0.022 * (hlxC / lipHalfWC), lipUC);
                                float dy = hlyC - lipPartYC;
                                float contact = exp(-sq(dy / (0.012 + 0.005 * corner))) *
                                    (1.0 - corner) * antMaskC * (1.0 - openAmt83);
                                // Soften the bright lower rim where the two lips touch. Release the
                                // contact shadow as the lips separate so it never draws across an open mouth.
                                float tuck = corner * (1.0 - smoothstep(-0.006, 0.004, dy)) * smoothstep(0.06, 0.27, mucosa);
                                contact += 0.74 * tuck * exp(-sq(dy / 0.014)) * antMaskC * (1.0 - openAmt83);
                                float innerRoll = smoothstep(0.24, 0.36, mucosa) * (1.0 - smoothstep(0.38, 0.61, mucosa));
                                albedo *= 1.0 - vec3(0.16, 0.22, 0.21) * contact
                                    - vec3(0.26, 0.40, 0.36) * innerRoll * antMaskC;
                                cornerShC *= 0.55;
                            }
                            albedo *= (1.0 - partLineC * mix(0.38, mix(0.36, 0.28, v84Face), v83Face) - cornerShC * mix(0.16, 0.12, v83Face));
                        }

        """
        private const val FRAGMENT_SHADER_PART_3A_EYES = """
                        // 2. Per-Pixel Silky Feathered Chestnut Eyebrows aligned with Blossom's Brow Arch (graceful feminine arch in v84!)
                        float v82BrowOn = max(uBetaV82Flags.y, v83Face);
                        if ((uBetaClassicFacePolish > 0.5 || v82BrowOn > 0.5) && hlyC > 0.08 && hlyC < 0.33 && axC < 0.50 && antMaskC > 0.02) {
                          float browInnerC = exp(-sq((axC - 0.165) / 0.085));
                          float browShiftYC = uFaceExpr.x * (0.018 + 0.010 * browInnerC);
                          if (uFaceExpr.x < -0.02 && axC < 0.115 && hlyC > 0.11 && hlyC < 0.22) {
                              // Soft glabella vertical tension shadow when brows knit/furrow (strictly 0 at rest)
                              float furrowAmt = clamp(-uFaceExpr.x, 0.0, 1.0);
                              float furrowCrease = (exp(-sq((axC - 0.036) / 0.016)) + 0.55 * exp(-sq(axC / 0.022))) *
                                  exp(-sq((hlyC - 0.155) / 0.036)) * antMaskC;
                              albedo *= 1.0 - vec3(0.10, 0.14, 0.15) * furrowAmt * furrowCrease;
                          }
                          if (axC > 0.060) {
                          if (v84Face > 0.5 && uHeadOriginal < 0.5) {
                            // Refined head: an arched, tapered brow drawn as hair strokes — a feathery head that rises to a peak
                            // above the outer iris (~2/3 along), then a fine tail; crisper lower edge, softer upper edge.
                            float riseB = smoothstep(0.120, 0.325, axC);
                            float fallB = smoothstep(0.275, 0.464, axC);
                            float ycB = 0.157 + 0.016 * riseB - 0.024 * fallB + 0.002 * sin(hlxC * 15.0) + browShiftYC;
                            float thB = mix(mix(0.017, 0.013, smoothstep(0.13, 0.335, axC)), 0.0045, smoothstep(0.335, 0.472, axC));
                            ycB += uPortraitDetail * (0.012 * riseB - 0.006 - 0.006 * fallB);
                            thB += uPortraitDetail * (0.0016 - 0.001 * fallB);
                            // A soft arch, and a tail that ends short of the hairline.
                            ycB += uPortraitDetail * (0.007 * exp(-sq((axC - 0.315) / 0.070)) - 0.020 * smoothstep(0.350, 0.450, axC) +
                                0.007 * (1.0 - smoothstep(0.100, 0.220, axC)));
                            float dyB = hlyC - ycB;
                            float tB = dyB / (thB * mix(0.92, 1.14, step(0.0, dyB)));
                            float vB = exp(-tB * tB * (0.55 + 0.45 * tB * tB));
                            float hB = smoothstep(0.090, 0.130, axC) * (1.0 - smoothstep(0.450 - 0.050 * uPortraitDetail, 0.478 - 0.030 * uPortraitDetail, axC));
                            float mB = clamp(vB * hB * antMaskC, 0.0, 1.0);
                            if (mB > 0.003) {
                                // three fixed hair directions (head: upward, body: up-outward, tail: outward-down), blended by position
                                float wHeadB = 1.0 - smoothstep(0.12, 0.20, axC);
                                float wTailB = smoothstep(0.32, 0.42, axC);
                                float wBodyB = max(1.0 - wHeadB - wTailB, 0.0);
                                vec2 pB = vec2(axC, hlyC - browShiftYC);
                                // Fan individual hairs across the arch, with different spacing on each side.
                                if (uPortraitDetail > 0.5) {
                                    pB.y -= 0.31 * (ycB - browShiftYC - 0.15) + 0.002 * sin(74.0 * axC + 0.32 * sign(hlxC));
                                    pB.x += dyB * (5.0 * dyB - 0.16) + 0.005 * sign(hlxC);
                                }
                                float sH = 0.0;
                                if (wHeadB > 0.001) {
                                    float aH = dot(pB, vec2(-0.949, 0.316)); float lH = dot(pB, vec2(0.316, 0.949));
                                    sH = max(vnoise3(vec3(aH * 520.0, lH * 30.0, 1.7)), vnoise3(vec3(aH * 760.0 + 3.1, lH * 42.0, 5.3)) * 0.92);
                                }
                                float aM = dot(pB, vec2(-0.407, 0.914)); float lM = dot(pB, vec2(0.914, 0.407));
                                float sM = max(vnoise3(vec3(aM * 520.0, lM * 30.0, 2.9)), vnoise3(vec3((aM + uPortraitDetail * 0.32 * lM) * 760.0 + 1.3, lM * 42.0 + uPortraitDetail * (aM * 13.0), 7.1)) * 0.92);
                                float sT = 0.0;
                                if (wTailB > 0.001) {
                                    float aT = dot(pB, vec2(0.149, 0.989)); float lT = dot(pB, vec2(0.989, -0.149));
                                    sT = max(vnoise3(vec3(aT * 520.0, lT * 30.0, 4.3)), vnoise3(vec3(aT * 760.0 - 2.2, lT * 42.0, 9.7)) * 0.92);
                                }
                                float hairsB = smoothstep(0.38, 0.72, sH * wHeadB + sM * wBodyB + sT * wTailB);
                                float denseB = mix(0.33 + 0.15 * uPortraitDetail, 0.90, smoothstep(0.10, 0.19, axC));
                                vec3 bColR = mix(uHairBase * vec3(0.64, 0.60, 0.56), vec3(0.17, 0.11, 0.08), 0.50);
                                albedo = mix(albedo, mix(albedo * 0.88, bColR, 0.66 + 0.17 * uPortraitDetail), mB * (0.86 + 0.07 * uPortraitDetail) * denseB);
                                albedo = mix(albedo, bColR * mix(0.82, 1.06, sM), mB * hairsB * (0.66 - 0.13 * uPortraitDetail) * denseB);
                            }
                          } else {
                            float bArchLegacy = mix(0.156, 0.152, uBetaV82Flags.y) + mix(0.032, 0.036, uBetaV82Flags.y) * exp(-sq((axC - 0.320) / 0.106)) -
                                                mix(0.044, 0.040, uBetaV82Flags.y) * smoothstep(0.338, 0.478, axC);
                            float bArchV83 = mix(mix(0.158, 0.180, v84Face) + mix(0.030, 0.022, v84Face) * exp(-sq((axC - mix(0.305, 0.300, v84Face)) / mix(0.108, 0.140, v84Face))) - mix(0.034, 0.036, v84Face) * smoothstep(mix(0.335, 0.338, v84Face), mix(0.468, 0.456, v84Face), axC), mix(0.158, 0.168, v84Face) + mix(0.030, 0.036, v84Face) * exp(-sq((axC - mix(0.305, 0.308, v84Face)) / mix(0.108, 0.098, v84Face))) - mix(0.034, 0.036, v84Face) * smoothstep(mix(0.335, 0.338, v84Face), mix(0.468, 0.456, v84Face), axC), uHeadOriginal);
                            float bArchYC = mix(bArchLegacy, bArchV83, v83Face) + browShiftYC;
                            float bThickC = mix(mix(0.0185, 0.0205, v82BrowOn), mix(0.0148, mix(0.0250, 0.0156, uHeadOriginal), v84Face), v83Face) *
                                            (1.0 - mix(0.54, 0.58, v83Face) * smoothstep(mix(0.285, 0.295, v83Face), mix(0.468, 0.458, v83Face), axC)) *
                                            (mix(0.76, 0.78, v83Face) + mix(0.24, 0.22, v83Face) * smoothstep(mix(0.090, 0.076, v83Face), mix(0.150, 0.132, v83Face), axC));
                            float bTC = sq((hlyC - bArchYC) / max(bThickC, 0.0052));
                            float bVertC = mix(exp(-bTC * mix(1.0, 0.45 + 0.55 * bTC, v84Face)), exp(-sq((hlyC - bArchYC) / max(bThickC, 0.0052))), uHeadOriginal);
                            float bHorizC = smoothstep(mix(0.092, mix(0.076, 0.088, v84Face), v83Face), mix(0.144, mix(0.122, 0.134, v84Face), v83Face), axC) *
                                            (1.0 - smoothstep(mix(0.405, mix(0.402, 0.392, v84Face), v83Face), mix(0.476, mix(0.470, 0.456, v84Face), v83Face), axC));
                            float bMaskC = clamp(bVertC * bHorizC * antMaskC, 0.0, 1.0);
                            if (bMaskC > 0.005) {
                                float archSlopeC = mix(0.36, 1.42, smoothstep(0.10, 0.44, axC));
                                vec3 bCoordC = vec3(axC * mix(108.0, 124.0, v83Face) - (hlyC - browShiftYC) * (64.0 * archSlopeC), (hlyC - browShiftYC) * mix(195.0, 215.0, v83Face) + axC * 34.0, hlzC * 28.0);
                                float bh1C = vnoise3(bCoordC);
                                float bh2C = vnoise3(bCoordC * vec3(2.2, 1.9, 1.5) + vec3(2.7, -1.9, 1.3));
                                float bHairsC = clamp(bh1C * 0.58 + bh2C * 0.42, 0.0, 1.0);
                                float medFeatherC = 0.50 + 0.50 * smoothstep(mix(0.090, 0.086, v83Face), mix(0.168, 0.148, v83Face), axC);
                                vec3 bColC = mix(mix(uHairBase * vec3(0.64, 0.60, 0.56), vec3(0.18, 0.12, 0.09), mix(0.32, mix(0.36, 0.46, v84Face), v83Face)), mix(uHairBase * vec3(0.64, 0.60, 0.56), vec3(0.18, 0.12, 0.09), mix(0.32, 0.36, v83Face)), uHeadOriginal);
                                vec3 bUnderC = mix(mix(albedo * 0.86, bColC, mix(mix(0.60, 0.66, v82BrowOn), mix(0.70, 0.80, v84Face), v83Face)), mix(albedo * 0.86, bColC, mix(mix(0.60, 0.66, v82BrowOn), 0.70, v83Face)), uHeadOriginal);
                                vec3 bTopC = bColC * mix(0.76, 1.12, bHairsC);
                                albedo = mix(albedo, bUnderC, bMaskC * mix(mix(0.64, 0.70, v82BrowOn), 0.72, v83Face) * medFeatherC);
                                albedo = mix(albedo, bTopC, bMaskC * mix(0.40, mix(0.86, 0.88, v83Face), smoothstep(0.20, 0.72, bHairsC)) * medFeatherC);
                            }
                          }
                          }
                        }

                        // 2b. Delicate Per-Pixel Supratarsal Upper Eyelid Crease & Soft Lash-Line Framing (v84 synced; v83 preserved!)
                        if (v84Face > 0.5 && hlyC > mix(-0.035, 0.055, uHeadOriginal) && hlyC < 0.185 && axC > 0.10 && axC < 0.40 && hlzC > 0.44) {
                            float eyeUC84 = (axC - 0.252) / 0.128;
                            float uNorm84 = clamp(eyeUC84 / 0.94, -1.0, 1.0);
                            float taper84 = pow(max(1.0 - uNorm84 * uNorm84, 0.0), mix(0.72, 0.78, step(0.0, uNorm84)));
                            float uLidY84 = mix(0.0420 + 0.0085 * uNorm84 + (0.0440 + 0.0030 * uNorm84) * taper84 - ${BlossomCraniofacialV84Builder.UPPER_LID_HOOD} * pow(1.0 - uNorm84 * uNorm84, 3.0), 0.0420 + 0.0085 * uNorm84 + (0.0495 + 0.0035 * uNorm84) * taper84, uHeadOriginal);
                            float creaseY84 = uLidY84 + 0.0225;
                            float creaseMask84 = exp(-sq((hlyC - creaseY84) / 0.0074)) *
                                                 (1.0 - smoothstep(0.76, 0.96, abs(uNorm84))) *
                                                 smoothstep(0.46, 0.60, hlzC);
                            // The closed lid has its own modelled fold: fade the painted open-eye crease.
                            creaseMask84 *= 1.0 - 0.90 * uPortraitDetail * uBetaRealismPose.w;
                            float lashFrame84 = exp(-sq((hlyC - (uLidY84 + mix(0.0042, 0.0035, uHeadOriginal))) / mix(0.0062, 0.0046, uHeadOriginal))) *
                                                (1.0 - smoothstep(0.78, 0.95, abs(uNorm84))) *
                                                smoothstep(0.50, 0.62, hlzC);
                            float lidFold84 = (1.0 - 0.8 * uPortraitDetail * uBetaRealismPose.w) * smoothstep(uLidY84 + 0.004, uLidY84 + 0.020, hlyC) * (1.0 - smoothstep(creaseY84 - 0.002, creaseY84 + 0.010, hlyC)) *
                                              (1.0 - smoothstep(0.70, 0.96, abs(uNorm84))) * smoothstep(0.48, 0.60, hlzC);
                            float lowerTaper84 = pow(max(1.0 - uNorm84 * uNorm84, 0.0), mix(0.80, 0.84, step(0.0, uNorm84)));
                            float lowerLash84 = exp(-sq((hlyC - (0.0420 + 0.0085 * uNorm84 - (0.0370 - 0.0040 * uNorm84) * lowerTaper84 - 0.0040)) / 0.0065)) *
                                                (1.0 - smoothstep(0.62, 0.92, abs(uNorm84))) * smoothstep(0.50, 0.62, hlzC);
                            albedo = mix(albedo, albedo * vec3(0.90, 0.84, 0.83), lidFold84 * 0.34 * (1.0 - uHeadOriginal));
                            albedo = mix(albedo, albedo * mix(vec3(0.74, 0.64, 0.62), vec3(0.80, 0.73, 0.71), uHeadOriginal), creaseMask84 * mix(0.55, 0.46, uHeadOriginal));
                            albedo = mix(albedo, albedo * mix(vec3(0.22, 0.17, 0.16), vec3(0.48, 0.42, 0.42), uHeadOriginal), lashFrame84 * mix(0.65, 0.36, uHeadOriginal));
                            albedo = mix(albedo, albedo * vec3(0.56, 0.41, 0.40), lowerLash84 * 0.42 * (1.0 - uHeadOriginal));
                            if (uRefinedHead > 0.5) {
                                // A fine crease below the waterline ends short of both corners.
                                float lowerY = 0.042 + 0.0085 * uNorm84 - (0.037 - 0.004 * uNorm84) * lowerTaper84;
                                float fold = exp(-sq((hlyC - lowerY + 0.012) / 0.006)) * (1.0 - smoothstep(0.60, 0.98, abs(uNorm84)));
                                albedo *= 1.0 - fold * vec3(0.046, 0.072, 0.065);
                                if (uPortraitDetail > 0.5) {
                                    float lidY = mix(uLidY84, lowerY, uBetaRealismPose.w);
                                    float margin = 1.0 - smoothstep(0.79, 1.0, abs(uNorm84));
                                    float lashRoot = exp(-sq((hlyC - lidY) / 0.007)) * margin;
                                    float lidRoll = exp(-sq((hlyC - lowerY + 0.013) / 0.008)) * margin;
                                    float pouch = exp(-sq((hlyC - lowerY + 0.024) / 0.012)) * margin *
                                                  smoothstep(-0.035, -0.019, hlyC);
                                    albedo *= 1.0 - vec3(0.068, 0.103, 0.092) * pouch;
                                    albedo *= 1.0 - vec3(0.38, 0.47, 0.51) * lashRoot - creaseMask84 * 0.12 +
                                        0.097 * lidRoll - vec3(0.25, 0.32, 0.31) * lowerLash84;
                                }
                            }
                        } else if (v83Face > 0.5 && hlyC > 0.055 && hlyC < 0.165 && axC > 0.12 && axC < 0.39 && hlzC > 0.44) {
                            float eyeUC83 = clamp((axC - 0.256) / 0.126, -1.0, 1.0);
                            float span83 = pow(max(1.0 - eyeUC83 * eyeUC83, 0.0), 0.72);
                            float uLidY83 = 0.036 + 0.0075 * eyeUC83 + (0.0575 + 0.0060 * eyeUC83) * span83;
                            float creaseY83 = uLidY83 + 0.0285;
                            float creaseMask83 = exp(-sq((hlyC - creaseY83) / 0.0078)) *
                                                 (1.0 - smoothstep(0.76, 0.96, abs(eyeUC83))) *
                                                 smoothstep(0.46, 0.60, hlzC);
                            albedo = mix(albedo, albedo * vec3(0.84, 0.78, 0.76), creaseMask83 * 0.40);
                        }

                        // 3. Soft Natural Per-Pixel Oblique Teardrop Nostril Depth & Alar-Wing Crease Shading (strictly anterior nose base!)
                        float v82NoseOn = max(uBetaV82Flags.x, v83Face);
                        if (hlyC > -0.36 && hlyC < -0.15 && axC < 0.16 && antMaskC > 0.02) {
                            if (uPortraitDetail > 0.5) {
                                // The teardrop opening of BlossomNasalSurface.aperture: a defined edge at the rim,
                                // with the skin just inside it lit and the vestibule darker further in.
                                float dx = axC - 0.047;
                                float along = 0.48 * (hlyC + 0.256) + 0.877 * (surfaceZ - 0.852);
                                float nu = (0.643 * dx - 0.766 * along) / 0.038;
                                float nv = (0.766 * dx + 0.643 * along) / (0.020 * (1.0 + 0.3 * clamp(nu, -1.0, 1.0)));
                                float r = length(vec2(nu, nv));
                                nostrilDepth = (1.0 - smoothstep(0.84, 0.97, r)) * mix(0.74, 1.0, 1.0 - smoothstep(0.35, 0.85, r)) *
                                    smoothstep(0.75, 0.80, surfaceZ);
                                float rim = exp(-sq((r - 1.04) / 0.10));
                                float foldX = axC - 0.115 + 0.014 * sq((hlyC + 0.225) / 0.039);
                                float fold = exp(-sq(foldX / 0.012) - sq((hlyC + 0.226) / 0.042));
                                float base = exp(-sq((axC - 0.062) / 0.067) - sq((hlyC + 0.273) / 0.024));
                                float column = exp(-sq(axC / 0.020) - sq((hlyC + 0.263) / 0.032));
                                float philtrum = exp(-sq(axC / 0.017) - sq((hlyC + 0.319) / 0.033));
                                albedo *= 1.0 + antMaskC * (rim * 0.024 + column * 0.048 - 0.065 * philtrum -
                                    vec3(0.09, 0.13, 0.15) * fold - vec3(0.20, 0.285, 0.30) * base);
                            } else if (v83Face > 0.5) {
                                // Refined head (profile pass): nostrils and alar wings sit wider (BlossomCraniofacialV84Builder.ALA_X)
                                float refinedNose = v84Face * (1.0 - uHeadOriginal);
                                float ndx = axC - mix(0.035, 0.036, v84Face) - 0.006 * refinedNose;
                                float ndy = hlyC + mix(0.222, 0.224, v84Face);
                                float nRotU = ndx * 0.883 - ndy * 0.469;
                                float nRotV = ndx * 0.469 + ndy * 0.883;
                                float nosDark83 = exp(-sq(nRotU / mix(0.0145, 0.0128, v84Face)) - sq(nRotV / mix(0.0090, 0.0080, v84Face))) * antMaskC;
                                // Refined head: oval nostril openings under the tip, between columella and alar wing, outer end
                                // tilted up ~20 deg; a defined edge with a soft rim rather than a blurred dot
                                float rnDx = axC - 0.041; // Round 5: follows the narrower alar base (ALA_X 0.073)
                                // The inner edge turns down into the columella, the outer edge into the wing.
                                float rnDy = hlyC + 0.246 + 0.006 * sq(rnDx / 0.030);
                                float rnD = length(vec2((0.978 * rnDx + 0.208 * rnDy) / 0.0290, (-0.208 * rnDx + 0.978 * rnDy) / 0.0100));
                                nosDark83 = mix(nosDark83, ((1.0 - smoothstep(0.30, 1.0, rnD)) * 0.85 + exp(-rnD * rnD) * 0.15) * antMaskC, refinedNose);
                                // Round 4: a faint lighter alar rim framing each opening (articulates the nostril edge)
                                float wingFold = exp(-sq((axC - 0.090 + 0.008 * sq((hlyC + 0.222) / 0.035)) / 0.009) - sq((hlyC + 0.222) / 0.035));
                                albedo *= 1.0 - refinedNose * wingFold * antMaskC * 0.12;
                                albedo *= 1.0 + 0.045 * refinedNose * exp(-sq((rnD - 1.18) / 0.16)) * antMaskC;
                                // Round 5: on the refined head the build-time occlusion already darkens the real crease, so the
                                // painted shade is halved (doubled up, it read as a smudge beside each wing) and follows the
                                // narrower alae
                                float alarShade83 = exp(-sq((axC - 0.088 - 0.002 * refinedNose) / mix(0.013, 0.0115, v84Face)) - sq((hlyC + mix(0.208, 0.210, v84Face)) / mix(0.022, 0.022, v84Face))) * antMaskC * mix(0.12, 0.11, v84Face) * (1.0 - 0.5 * refinedNose);
                                // Subtle curved underside shadow beneath the petite nose tip & delicate philtrum dimple in v84
                                float tipUnder84 = v84Face * exp(-sq(axC / 0.048) - sq((hlyC + 0.236) / 0.012)) * antMaskC * 0.055;
                                float philtrum84 = v84Face * exp(-sq(axC / 0.016) - sq((hlyC + 0.312) / 0.040)) * antMaskC * 0.034;
                                albedo *= (1.0 - nosDark83 * mix(mix(0.34, 0.28, v84Face), 0.67, refinedNose) - alarShade83 - tipUnder84 - philtrum84);
                            } else {
                                float nosX = mix(0.050, 0.046, v82NoseOn);
                                float nosY = mix(0.264, 0.260, v82NoseOn);
                                float nosRx = mix(mix(0.017, 0.019, uBetaV81Flags.y), 0.0175, v82NoseOn);
                                float nosRy = mix(mix(0.012, 0.013, uBetaV81Flags.y), 0.0115, v82NoseOn);
                                float nosDarkC = exp(-sq((axC - nosX) / nosRx) - sq((hlyC + nosY) / nosRy)) * antMaskC;
                                float alarShadeC = max(uBetaV81Flags.y, v82NoseOn) * exp(-sq((axC - mix(0.114, 0.108, v82NoseOn)) / 0.014) - sq((hlyC + 0.236) / 0.028)) * antMaskC * mix(0.14, 0.16, v82NoseOn);
                                albedo *= (1.0 - nosDarkC * mix(mix(0.40, 0.50, uBetaV81Flags.y), 0.46, v82NoseOn) - alarShadeC);
                            }
                        }
                    }
                }

        """

        private const val FRAGMENT_SHADER_PART_3B = """
                // v74.0 / v76.0 / v80.0 / v81.0 / v82.0 / v83.0 / v84.0 Refined Head-Locked Natural Freckles & Living Cheek/Lip Warmth (strictly head mesh!)
                if ((uBetaRealismFlags3.y > 0.5 || uBetaV5Flags.y > 0.5 || uBetaClassicFacePolish > 0.5 || uBetaV81Flags.z > 0.5 || uBetaV82Flags.z > 0.5 || uBetaV82Flags.w > 0.5) && isHeadRegion > 0.5 && uMeshSurfaceFlags.w > 0.5) {
                    float v83Freckle = uBetaV82Flags.w;
                    float v84Freckle = uBetaV81Flags.w;
                    float axF = mix(abs(vRestPos.x), abs(vRestPos.x) / 1.10, v84Freckle);
                    float yF = mix(vRestPos.y, 6.42 + (vRestPos.y - 6.39) / 1.10, v84Freckle);
                    if (N.z > 0.22 && mucosa < 0.999 && yF > 5.75 && yF < 6.70 && axF < 0.78) {
                        float freckleCluster = smoothstep(0.24, 0.76, vnoise3(vRestPos * 20.0 + vec3(0.7, -1.2, 1.5)));
                        float freckleZone = (exp(-sq(axF / 0.30) - sq((yF - 6.22) / 0.135)) +
                                             exp(-sq((axF - 0.25) / 0.145) - sq((yF - 6.24) / 0.115)) * 0.74) *
                                            smoothstep(0.22, 0.68, N.z) * (1.0 - mucosa) * (0.55 + 0.45 * freckleCluster);
                        float fDot1 = smoothstep(mix(0.74, mix(0.79, mix(0.73, 0.77, uHeadOriginal), v84Freckle), v83Freckle), mix(0.88, 0.91, v83Freckle), vnoise3(vRestPos * mix(88.0, mix(165.0, 112.0, v84Freckle * (1.0 - uHeadOriginal)), v83Freckle) + vec3(2.3, -1.7, 0.9)));
                        float fDot2 = smoothstep(mix(0.77, mix(0.81, mix(0.76, 0.79, uHeadOriginal), v84Freckle), v83Freckle), mix(0.90, 0.93, v83Freckle), vnoise3(vRestPos * mix(138.0, mix(245.0, 176.0, v84Freckle * (1.0 - uHeadOriginal)), v83Freckle) + vec3(-4.1, 3.2, -1.4)));
                        float freckleMask = clamp((fDot1 * 0.74 + fDot2 * 0.56) * freckleZone, 0.0, 1.0);
                        vec3 freckleColor = mix(mix(uSkinShadow * vec3(0.78, 0.60, 0.48), vec3(0.46, 0.28, 0.19), mix(0.32, 0.62, v84Freckle)), mix(uSkinShadow * vec3(0.78, 0.60, 0.48), vec3(0.46, 0.28, 0.19), 0.32), uHeadOriginal);
                        float freckleOpacity = mix(mix(mix(0.20, 0.24, max(max(max(uBetaV5Flags.y, uBetaClassicFacePolish), uBetaV81Flags.z), uBetaV82Flags.z)), mix(0.15, 0.34, v84Freckle), v83Freckle), mix(mix(0.20, 0.24, max(max(max(uBetaV5Flags.y, uBetaClassicFacePolish), uBetaV81Flags.z), uBetaV82Flags.z)), mix(0.15, 0.20, v84Freckle), v83Freckle), uHeadOriginal);
                        albedo = mix(albedo, freckleColor, freckleMask * freckleOpacity * mix(1.0, 0.57 - 0.11 * uPortraitDetail, uRefinedHead));
                    }

                    // Soft balanced rose-peach warmth on cheek apples & nose bridge (smoothed evenly in v82/v83/v84)
                    if (N.z > 0.18 && mucosa < 0.999) {
                        float v82Blush = max(uBetaV82Flags.z, uBetaV82Flags.w);
                        float cheekBloom = exp(-sq((axF - 0.305) / mix(0.155, 0.185, v82Blush)) - sq((yF - 6.25) / mix(0.140, 0.155, v82Blush))) *
                                           smoothstep(0.18, 0.68, N.z) * (1.0 - mucosa);
                        float noseBridgeWarm = (N.z > 0.45)
                            ? exp(-sq(axF / 0.088) - sq((yF - 6.20) / 0.100)) * smoothstep(0.45, 0.88, N.z) * (1.0 - mucosa)
                            : 0.0;
                        albedo = mix(albedo, albedo * mix(vec3(1.050, 0.922, 0.922), vec3(1.044, 0.942, 0.936), v82Blush), (cheekBloom * mix(0.22, mix(0.17, 0.19, v84Freckle), v82Blush) + noseBridgeWarm * 0.07));
                    }
                    // Refined head: localized natural pigment (cool thin under-eye skin, faint perioral shadow,
                    // slightly warmer nose tip/alae, paler forehead) plus a very low-frequency tone mottle
                    if (v84Freckle > 0.5 && uHeadOriginal < 0.5 && N.z > 0.10 && mucosa < 0.999) {
                        float pHx = abs(vRestPos.x) / 1.254;
                        float pHy = ((vRestPos.y - 6.39) * 0.99595 + (vRestPos.z - uBetaV5Flags.z) * 0.08988) / 1.254;
                        float pSkin = (1.0 - mucosa) * smoothstep(0.10, 0.50, N.z);
                        float underEye = exp(-sq((pHx - 0.245) / 0.075) - sq((pHy + 0.020) / 0.026)) * pSkin;
                        float upperLid = exp(-sq((pHx - 0.250) / 0.085) - sq((pHy - 0.105) / 0.022)) * pSkin;
                        float perioral = exp(-sq((pHx - 0.195) / 0.040) - sq((pHy + 0.418) / 0.040)) * pSkin;
                        float noseTipWarm = exp(-sq(pHx / 0.085) - sq((pHy + 0.225) / 0.045)) * pSkin;
                        float foreheadPale = smoothstep(0.20, 0.30, pHy) * (1.0 - smoothstep(0.45, 0.56, pHy)) * (1.0 - smoothstep(0.18, 0.34, pHx)) * pSkin;
                        float pMottle = vnoise3(vRestPos * 6.5 + vec3(1.7, -0.4, 2.9)) * 0.6 + vnoise3(vRestPos * 14.0 + vec3(-2.2, 0.9, 0.3)) * 0.4;
                        albedo *= vec3(1.0) - vec3(0.072, 0.084, 0.052) * underEye - vec3(0.042, 0.058, 0.048) * upperLid - vec3(0.050, 0.058, 0.066) * perioral;
                        albedo *= vec3(1.0) + vec3(0.016, -0.022, -0.020) * noseTipWarm + vec3(0.018, 0.016, 0.006) * foreheadPale;
                        albedo *= vec3(1.0) + (pMottle - 0.5) * vec3(0.070, 0.056, 0.044) * pSkin;
                    }
                    if (uBetaV5Flags.y < 0.5 && uBetaClassicFacePolish < 0.5 && uBetaV81Flags.y < 0.5 && uBetaV82Flags.z < 0.5 && uBetaV82Flags.w < 0.5 && mucosa > 0.08 && yF < 6.04) {
                        float lipCenter = smoothstep(0.18, 0.60, mucosa) * (1.0 - smoothstep(0.08, 0.20, axF));
                        albedo = mix(albedo, albedo * vec3(1.074, 0.866, 0.886), lipCenter * 0.32);
                    }
                }

                // v28.0 Bright Idea C (Areola & Subtle Dermal Micro-Detail): Montgomery tubercle highlight + whisper sub-dermal vascularity
                if (uBetaRealismFlags3.w > 0.5 && bodyRealismMask > 0.02) {
                    if (areolaTubercleHighlight > 0.01) {
                        albedo = mix(albedo, mix(albedo * 1.10, uSkinBase * 0.96, 0.30), areolaTubercleHighlight * 0.34);
                    }
                    // Whisper-soft sub-dermal cool-teal vein hints along thin skin (temples, upper chest, inner forearms & ankles)
                    float axV = abs(vRestPos.x);
                    float yV = vRestPos.y;
                    float templeVein = (isHeadRegion > 0.5 && uMeshSurfaceFlags.w > 0.5 && axV > 0.38)
                        ? isHeadRegion * uMeshSurfaceFlags.w * smoothstep(0.38, 0.52, axV) * exp(-sq((yV - 6.46) / 0.14))
                        : 0.0;
                    float chestVein = smoothstep(3.40, 4.15, yV) * (1.0 - smoothstep(4.65, 5.00, yV)) *
                                      smoothstep(0.35, 0.85, axV) * (1.0 - smoothstep(1.35, 1.75, axV)) * (1.0 - dryPigmentMask) * uMeshSurfaceFlags.y;
                    float armVein = smoothstep(0.45, 2.25, yV) * smoothstep(1.55, 2.15, axV) * uMeshSurfaceFlags.y;
                    float veinRegion = clamp((templeVein * 0.75 + chestVein * 0.65 + armVein * 0.70) * bodyRealismMask, 0.0, 1.0);
                    if (veinRegion > 0.02) {
                        float vWave = abs(vnoise3(vRestPos * vec3(18.0, 8.5, 18.0) + vec3(nMacro * 1.4)) - 0.5);
                        float veinLine = (1.0 - smoothstep(0.015, 0.068, vWave)) * veinRegion;
                        vec3 subDermalCool = mix(albedo, albedo * vec3(0.88, 0.96, 1.02), 0.55);
                        albedo = mix(albedo, subDermalCool, veinLine * 0.24);
                    }
                }

                // v73.0 / v76.0 / v80.0 Vertex-Pigment Eyebrows (V4/Baseline) & Eyelid Rim Tightline
                float browMaskFace = isHeadRegion * uMeshSurfaceFlags.w * smoothstep(0.14, 0.46, pigment) * (1.0 - smoothstep(0.08, 0.18, mucosa)) * (1.0 - max(uBetaV5Flags.y, uBetaClassicFacePolish));
                float lashMaskFace = isHeadRegion * smoothstep(0.62, 0.88, pigment) * (1.0 - smoothstep(0.12, 0.26, mucosa));
                if (browMaskFace > 0.001 || lashMaskFace > 0.001) {
                    float axB = abs(vRestPos.x);
                    if (browMaskFace > 0.001) {
                        // Legacy V4/V3 arch-flowing hair-stroke eyebrows
                        float archSlope = mix(0.34, 1.75, smoothstep(0.10, 0.40, axB));
                        float gentleWarp = (vnoise3(vRestPos * vec3(28.0, 28.0, 20.0)) - 0.5) * 1.4;
                        float browFlowCoord = axB * 198.0 - vRestPos.y * (112.0 * archSlope) + gentleWarp;
                        float strokeMain = 0.5 + 0.5 * sin(browFlowCoord * 6.2831853 * 0.22);
                        float strokeSub = 0.5 + 0.5 * cos(browFlowCoord * 6.2831853 * 0.43 + 1.1);
                        float browStrands = clamp(strokeMain * 0.64 + strokeSub * 0.36, 0.0, 1.0);
                        float medialFeather = mix(0.66, 1.0, smoothstep(0.095, 0.175, axB));
                        vec3 browUnderShadow = mix(albedo * 0.84, uHairBase * 0.72, 0.52);
                        vec3 browHairTone = mix(uHairBase * 0.74, uSkinShadow * 0.32, 0.22) * mix(0.78, 1.12, browStrands);
                        float browCoreDensity = smoothstep(0.20, 0.82, browMaskFace);
                        albedo = mix(albedo, browUnderShadow, browMaskFace * 0.52 * medialFeather);
                        albedo = mix(albedo, browHairTone, browMaskFace * mix(0.36, 0.84, smoothstep(0.22, 0.78, browStrands)) * (0.65 + 0.35 * browCoreDensity) * medialFeather);
                    }
                    vec3 lashTone = mix(uHairBase * 0.22, vec3(0.028, 0.020, 0.022), 0.72);
                    albedo = mix(albedo, lashTone, lashMaskFace * 0.92);
                }

                // Pubic hair slider (0 shaven, 0.45 natural, 1 full): curly strands in three layers over a soft undercoat
                // that stands for the hairs too fine or too deep to draw. They grow down and in toward the cleft, each
                // layer sits a little off the skin and shifts with the view, and the edge thins out into single hairs.
                float ax = abs(vRestPos.x);
                float hairCoverage = 0.0;
                float hairAmt = clamp(uPubicHair, 0.0, 1.0);
                if (uAllowPubicHair > 0.5 && hairAmt > 0.015) {
                    float hairGrow = clamp(hairAmt / 0.45, 0.0, 1.0);
                    float hairBush = clamp((hairAmt - 0.45) / 0.55, 0.0, 1.0);

                    // Strictly isolate pubic hair to pelvic skin meshes & pelvic surface Z (ZERO bleeding onto posed hands/fingers!)
                    float pelvicZBand = smoothstep(-0.18, 0.04, vRestPos.z) * (1.0 - smoothstep(0.42, 0.54, vRestPos.z));
                    // A hand or forearm laid over the mons is body mesh too: keep the hair to skin that is at the pelvis
                    // unposed, not wherever the arm has been moved to.
                    float pelvicBindOnly = isBodyMeshBind ? 1.0 - smoothstep(1.2, 1.5, abs(bindPos.x)) : 1.0;
                    float anteriorMask = uAllowPubicHair * pelvicZBand * pelvicBindOnly * (1.0 - smoothstep(0.54 + 0.16 * hairBush, 0.86 + 0.18 * hairBush, ax));
                    float edgeNoise = (nMid - 0.5) * (0.14 + 0.06 * hairBush) + (nMicro - 0.5) * 0.045;

                    // Softly arched upper mons border + organic V-tapered lower contour flowing smoothly onto upper labia majora
                    float monsTopArch = (0.84 + 0.22 * hairBush) - ax * ax * (0.58 - 0.16 * hairBush) + edgeNoise;
                    float monsTopFade = 1.0 - smoothstep(monsTopArch - 0.22, monsTopArch + 0.07 + 0.06 * hairBush, vRestPos.y);

                    // Curved lower density taper: gently clears the central anterior cleft while tapering organically down the outer labia majora
                    float cleftArchY = (0.42 - 0.10 * hairBush) - smoothstep(0.08, 0.32, ax) * (0.36 + 0.24 * hairBush) + edgeNoise * 0.55;
                    float lowerTaperFade = smoothstep(cleftArchY - 0.16, cleftArchY + 0.22, vRestPos.y);
                    float verticalDensity = smoothstep(0.02 - 0.34 * hairBush, 0.64 - 0.10 * hairBush, vRestPos.y + edgeNoise * 0.45);

                    // Organic tapered width narrowing naturally from the mons triangle down along the outer crowns of the labia majora
                    float yWidthT = smoothstep(-0.12 - 0.24 * hairBush, 0.72, vRestPos.y);
                    float widthLimit = (0.28 + 0.11 * hairBush) + (0.24 + 0.13 * hairBush) * yWidthT + edgeNoise * 0.55;
                    float sideTaperFade = 1.0 - smoothstep(widthLimit * (0.40 - 0.08 * hairBush), widthLimit, ax);

                    // Keep inner cleft & mucosal vestibule naturally hair-free with a soft feathered margin
                    float cleftInnerClear = smoothstep(0.14 - 0.03 * hairBush, 0.26 - 0.04 * hairBush, ax + smoothstep(0.38, 0.62, vRestPos.y) * 0.26);
                    float upperLabiaTaper = monsTopFade * lowerTaperFade * sideTaperFade * cleftInnerClear *
                                            mix(0.32, 1.0, verticalDensity) * (1.0 - mucosa) * anteriorMask;
                    float totalHairMask = clamp(upperLabiaTaper * (0.88 + 0.26 * hairBush), 0.0, 1.0) * smoothstep(0.015, 0.14, hairAmt);

                    if (totalHairMask > 0.002) {
                        vec3 Ng = normalize(vNormal) * (gl_FrontFacing ? 1.0 : -1.0);
                        vec2 par = (V.xy - Ng.xy * dot(V, Ng)) / max(dot(V, Ng), 0.3);
                        vec2 flowP = normalize(vec2(-clamp(vRestPos.x * 1.7, -0.95, 0.95), -1.0 + 0.4 * smoothstep(0.5, 0.95, vRestPos.y)));
                        vec3 hairDark = mix(uHairBase * 0.62, vec3(0.045, 0.033, 0.027), 0.35);
                        float keep = clamp(totalHairMask * 1.6, 0.0, 1.0) * (0.36 + 0.40 * hairGrow + 0.24 * hairBush);
                        float strandRes = 1.0 - smoothstep(0.0035, 0.009, pixelSpan);
                        // Undercoat: darker and denser in the middle, clumped, with fine streaks along the growth
                        // that fade out before they would alias. It takes over the strands' share as they fade with distance.
                        float under = smoothstep(0.05, 0.85, totalHairMask) * (0.06 + 0.16 * hairGrow + 0.32 * hairBush) * hairGrow;
                        under *= 0.72 + 0.56 * vnoise3(vRestPos * 23.0 + vec3(5.1, 1.7, 3.9));
                        under += (1.0 - strandRes) * keep * 0.14;
                        float fineRes = 1.0 - smoothstep(0.0012, 0.004, pixelSpan);
                        if (fineRes > 0.0) {
                            vec2 sq = vRestPos.xy + par * 0.006;
                            float streak = vnoise3(vec3(dot(sq, flowP) * 55.0, dot(sq, vec2(-flowP.y, flowP.x)) * 420.0, vRestPos.z * 30.0));
                            under *= mix(1.0, 0.8 + 0.4 * streak, fineRes);
                        }
                        under = clamp(under, 0.0, 0.92);
                        albedo = mix(albedo, mix(albedo * 0.62, hairDark * 1.15, 0.65), under);
                        float strandCov = 0.0;
                        if (strandRes > 0.0) {
                            vec3 topT = vec3(0.0);
                            float topOff = 0.0;
                            float topCov = 0.0;
                            for (int lyr = 0; lyr < 3; lyr++) {
                                float lf = float(lyr);
                                float lc = 0.0, lo = 0.0, lsh = 1.0;
                                vec2 ld = vec2(0.0);
                                mat2 R;
                                if (uVulvaRefine.y > 0.5) {
                                    float cs = (lyr == 0) ? 0.029 : ((lyr == 1) ? 0.037 : 0.049);
                                    float ca = 0.28 + 1.0472 * lf;
                                    R = mat2(cos(ca), sin(ca), -sin(ca), cos(ca));
                                    vec2 warpUv = vec2(
                                        vnoise3(vec3(vRestPos.xy * 11.0, 2.3 + lf * 3.1)) - 0.5,
                                        vnoise3(vec3(vRestPos.xy * 11.0, 6.7 + lf * 3.1)) - 0.5
                                    ) * (0.011 * (0.4 + 0.6 * hairBush));
                                    vec2 p = (R * (vRestPos.xy + warpUv + par * ((0.004 + 0.014 * lf) * (0.3 + 0.7 * hairBush) * hairGrow))) / cs;
                                    vec2 pb = floor(p);
                                    float pc = pixelSpan / cs;
                                    float clump = mix(0.76, 1.24,
                                        0.62 * vnoise3(vec3(vRestPos.xy * 16.0, 1.9)) +
                                        0.38 * vnoise3(vec3(vRestPos.xy * 34.0, 5.4)));
                                    float clumpKeep = clamp(keep * clump, 0.0, 1.0);
                                    for (int k = 0; k < 9; k++) {
                                        vec2 c = pb + vec2(mod(float(k), 3.0), floor(float(k) / 3.0)) - 1.0;
                                        float h1 = hash31(vec3(c, 11.3 + lf * 7.0));
                                        float h2 = hash31(vec3(c, 23.9 + lf * 7.0));
                                        float h3 = hash31(vec3(c, 41.7 + lf * 7.0));
                                        float h4 = fract(h1 * 31.7 + h3 * 17.3);
                                        if (h4 >= clumpKeep + 0.1) continue;
                                        vec2 ctr = c + 0.5 + (vec2(h1, h2) - 0.5) * 0.78;
                                        vec2 d = p - ctr;
                                        float d2 = dot(d, d);
                                        if (d2 > 0.92) continue;
                                        vec2 wp = ctr * cs * R;
                                        float fx = -0.95 * (wp.x * 1.7 * inversesqrt(1.0 + wp.x * wp.x * 2.89));
                                        vec2 f = normalize(vec2(fx, -1.0 + 0.4 * smoothstep(0.5, 0.95, wp.y)));
                                        float ang = (h3 - 0.5) * 0.95 + (h1 - 0.5) * 0.35;
                                        vec2 dir = R * vec2(f.x * cos(ang) - f.y * sin(ang), f.x * sin(ang) + f.y * cos(ang));
                                        vec2 nrm = vec2(-dir.y, dir.x);
                                        float hl = min((0.36 + 0.24 * h2) * (0.58 + 0.42 * hairGrow + 0.28 * hairBush), 0.56);
                                        float kap = ((h2 - 0.5) * 3.2 + (h1 - 0.5) * 1.4) * (0.55 + 0.45 * hairBush);
                                        float uArc = dot(d, dir);
                                        float vArc = dot(d, nrm);
                                        float detA = max(1.0 + kap * kap * d2 - 2.0 * kap * vArc, 1e-4);
                                        float arcD = (2.0 * vArc - kap * d2) / (1.0 + sqrt(detA));
                                        if (abs(arcD) < max(0.0020 / cs, pc) + 0.06) {
                                            float cyA = 1.0 - kap * vArc;
                                            float cxA = kap * uArc;
                                            float sArc = (abs(kap) > 0.05) ? atan(cxA, (abs(cyA) + abs(cxA) < 1e-4) ? 1e-4 : cyA) / kap : uArc;
                                            if (abs(sArc) < hl) {
                                                float uNorm = sArc / hl;
                                                float waveAmp = 0.045 * h4 * (0.5 + 0.5 * cos(clamp(uNorm, -1.0, 1.0) * 1.5708));
                                                float om = 2.6 + 1.4 * h1;
                                                float ph = h3 * 6.2832 + sArc * om;
                                                float dn = arcD - waveAmp * sin(ph);
                                                float wc = (0.00145 / cs) * (0.85 + 0.30 * h3) * mix(1.12, 0.48, smoothstep(-0.35, 1.0, uNorm));
                                                float rw = max(wc, pc);
                                                float endFade = smoothstep(-1.0, -0.72, uNorm) * (1.0 - smoothstep(0.54, 1.0, uNorm));
                                                float cov = clamp((rw * 0.5 - abs(dn)) / pc + 0.5, 0.0, 1.0) * (wc / rw) *
                                                    endFade * smoothstep(h4, h4 + 0.1, clumpKeep);
                                                if (cov > lc) {
                                                    lc = cov;
                                                    lo = clamp(dn / (rw * 0.5), -1.0, 1.0);
                                                    vec2 rawLocT = vec2(cyA, cxA) + vec2(0.0, waveAmp * om * cos(ph));
                                                    vec2 locT = rawLocT * inversesqrt(max(dot(rawLocT, rawLocT), 1e-6));
                                                    ld = dir * locT.x + nrm * locT.y;
                                                    lsh = (0.56 + 0.22 * lf) * (0.72 + 0.68 * h2 * h2) * mix(0.92, 1.08, smoothstep(-0.3, 1.0, uNorm));
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    float cs = 0.028 + 0.009 * lf;
                                    float ca = 0.3 + 0.62 * lf;
                                    R = mat2(cos(ca), sin(ca), -sin(ca), cos(ca));
                                    vec2 p = (R * (vRestPos.xy + par * ((0.004 + 0.014 * lf) * (0.3 + 0.7 * hairBush) * hairGrow))) / cs;
                                    vec2 pb = floor(p);
                                    float wc = 0.0017 / cs;
                                    float pc = pixelSpan / cs;
                                    float rw = max(wc, pc);
                                    for (int k = 0; k < 9; k++) {
                                        vec2 c = pb + vec2(mod(float(k), 3.0), floor(float(k) / 3.0)) - 1.0;
                                        float h1 = hash31(vec3(c, 11.3 + lf * 7.0));
                                        float h2 = hash31(vec3(c, 23.9 + lf * 7.0));
                                        float h3 = hash31(vec3(c, 41.7 + lf * 7.0));
                                        float h4 = fract(h1 * 31.7 + h3 * 17.3);
                                        vec2 ctr = c + 0.5 + (vec2(h1, h2) - 0.5) * 0.5;
                                        vec2 wp = ctr * cs * R;
                                        vec2 f = normalize(vec2(-clamp(wp.x * 1.7, -0.95, 0.95), -1.0 + 0.4 * smoothstep(0.5, 0.95, wp.y)));
                                        float ang = (h3 - 0.5) * 1.1 + (h1 - 0.5) * 0.4;
                                        vec2 dir = R * vec2(f.x * cos(ang) - f.y * sin(ang), f.x * sin(ang) + f.y * cos(ang));
                                        vec2 d = p - ctr;
                                        float t = dot(d, dir);
                                        float hl = min((0.42 + 0.30 * h2) * (0.58 + 0.42 * hairGrow + 0.30 * hairBush), 0.74);
                                        if (abs(t) < hl && h4 < keep + 0.1) {
                                            // Wiry, uneven curls: a main wave with a smaller one riding on it, some hairs
                                            // nearly straight and bent, others in tight kinks.
                                            float amp = (0.03 + 0.22 * h2 * h2) * (0.6 + 0.5 * hairBush);
                                            float om = 3.2 + 3.4 * h1;
                                            float ph = h3 * 6.2832 + om * t;
                                            float a2 = amp * (0.15 + 0.45 * h4);
                                            float ph2 = 2.3 * ph + h4 * 6.2832;
                                            float bend = (h1 - 0.5) * 1.1;
                                            float sl = amp * om * cos(ph) + a2 * 2.3 * om * cos(ph2) + 2.0 * bend * t;
                                            float dn = (dot(d, vec2(-dir.y, dir.x)) - amp * sin(ph) - a2 * sin(ph2) - bend * t * t) * inversesqrt(1.0 + sl * sl);
                                            float cov = clamp((rw * 0.5 - abs(dn)) / pc + 0.5, 0.0, 1.0) * (wc / rw) *
                                                (1.0 - smoothstep(hl * 0.6, hl, abs(t))) * smoothstep(h4, h4 + 0.1, keep);
                                            if (cov > lc) {
                                                lc = cov;
                                                lo = clamp(dn / (rw * 0.5), -1.0, 1.0);
                                                ld = dir;
                                                lsh = (0.55 + 0.22 * lf) * (0.70 + 0.75 * h2 * h2);
                                            }
                                        }
                                    }
                                }
                                lc *= strandRes;
                                albedo = mix(albedo, hairDark * lsh, lc);
                                strandCov = 1.0 - (1.0 - strandCov) * (1.0 - lc);
                                if (lc > 0.05) {
                                    topCov = lc;
                                    topOff = lo;
                                    topT = vec3(ld * R, 0.0);
                                }
                            }
                            if (topCov > 0.0) {
                                // Round strands: the normal turns across each one, with a thin highlight along it.
                                vec3 T = normalize(topT - Ng * dot(topT, Ng));
                                N = normalize(N + cross(Ng, T) * (topOff * 0.7 * topCov));
                                float tH = dot(T, normalize(Lkey + V));
                                float hairLitScale = mix(0.50, 0.22 * max(dot(Ng, Lkey), 0.18), step(0.5, uVulvaRefine.y));
                                albedo += uHairHighlight * (hairLitScale * topCov * (1.0 - topOff * topOff) * pow(max(1.0 - tH * tH, 0.0), 16.0));
                            }
                        }
                        hairCoverage = 1.0 - (1.0 - under) * (1.0 - strandCov);
                    }
                }

                // Navel: the opening, its hood and creases as relief on the soft dimple of the mesh, shaded deeper under
                // the hood, with the lower rim catching a little light. Strictly guarded to the anterior abdomen so it
                // never projects onto the lower back.
                if (isBodyMeshBind && bindPos.z > -0.55) {
                    vec2 nq = bindPos.xy - vec2(0.0, 2.05);
                    if (dot(nq, nq) < 0.025) {
                        vec3 Nn = normalize(vNormal);
                        float navelFront = smoothstep(0.15, 0.50, Nn.z);
                        if (navelFront > 0.001) {
                            vec2 nd = (V.xy - Nn.xy * dot(V, Nn)) / max(dot(V, Nn), 0.3) * 0.012;
                            float h0 = navelH(nq, nd);
                            vec2 ng = vec2(navelH(nq + vec2(0.0012, 0.0), nd) - h0, navelH(nq + vec2(0.0, 0.0012), nd) - h0) / 0.0012;
                            float nFade = (1.0 - smoothstep(0.12, 0.158, length(nq))) * navelFront;
                            N = normalize(N - vec3(ng, 0.0) * (0.9 * nFade));
                            vec2 no = nq / vec2(0.034, 0.054);
                            float ne = dot(no, no);
                            float cav = smoothstep(1.3, 0.3, ne) * (0.30 + 0.55 * smoothstep(-0.6, 0.8, no.y));
                            albedo *= mix(vec3(1.0), vec3(0.62, 0.50, 0.48), cav * nFade);
                            albedo *= 1.0 + 0.06 * exp(-sq((ne - 1.15) / 0.3)) * smoothstep(0.2, -0.6, no.y) * navelFront;
                        }
                    }
                }

                float NdotL1 = dot(N, Lkey);
                float NdotL2 = dot(N, Lfill);

                // SPATIAL HIP, INGUINAL & GLUTEAL JOINT SSS UNIFICATION ZONE:
                // Softens dermal wrap scattering & terminator bounce across abdomen, pelvis, buttocks & upper thighs!
                float hipJointX = smoothstep(0.28, 0.56, ax) * (1.0 - smoothstep(1.38, 1.92, ax));
                float hipJointY = smoothstep(-1.42, -0.92, vRestPos.y) * (1.0 - smoothstep(0.72, 1.24, vRestPos.y));
                float jointSss = hipJointX * hipJointY * (1.0 - mucosa);

                // TRUE RGB-WAVELENGTH PRE-INTEGRATED SUBSURFACE SCATTERING (SSS):
                // Red (~650nm) wraps deepest through hemoglobin dermis; Green medium; Blue tightest!
                // v83 Portrait Calibration: neutralizes reddish-brown SSS terminator band along the chin & jawline underside!
                float headV83Mask = isHeadRegion * uBetaV82Flags.w * (1.0 - mucosa);
                float submentalJawClean = smoothstep(5.22, 5.52, neckY) *
                                          (1.0 - smoothstep(5.86, 6.12, vRestPos.y)) *
                                          smoothstep(0.22, -0.42, N.y) *
                                          (1.0 - mucosa) * allowHeadOrNeck * uBetaV82Flags.w;
                vec3 sssWrapKey = mix(vec3(0.64, 0.30, 0.14), vec3(0.86, 0.46, 0.22), mucosa) +
                                  vec3(0.24, 0.14, 0.08) * jointSss;
                vec3 sssWrapFill = mix(vec3(0.46, 0.24, 0.12), vec3(0.66, 0.36, 0.18), mucosa) +
                                   vec3(0.18, 0.10, 0.06) * jointSss;
                // Round 5 (refined v84): the neck and upper shoulders take the face's wrap, so the skin under the jaw is
                // one material; the body's red-shifted wrap (plus the joint boost at the neck-shoulder junction) turned
                // the terminator beside the neck into a red-purple patch under the side light
                float neckSkinR5 = smoothstep(4.45, 4.95, neckY) * (1.0 - mucosa) * max(uMeshSurfaceFlags.x, uMeshSurfaceFlags.y) *
                    uBetaV81Flags.w * (1.0 - uHeadOriginal);
                // Keep a warm diffuse tail on limbs without a saturated red band in side light.
                sssWrapKey = mix(sssWrapKey, vec3(0.56, 0.39, 0.28), bodySkin * 0.78);
                sssWrapFill = mix(sssWrapFill, vec3(0.44, 0.34, 0.26), bodySkin * 0.70);
                sssWrapKey = mix(sssWrapKey, vec3(0.54, 0.42, 0.32), max(headV83Mask, neckSkinR5) * 0.78);
                sssWrapKey = mix(sssWrapKey, vec3(0.58, 0.50, 0.43), submentalJawClean * 0.90);
                sssWrapFill = mix(sssWrapFill, vec3(0.44, 0.36, 0.29), max(headV83Mask, neckSkinR5) * 0.72);
                sssWrapFill = mix(sssWrapFill, vec3(0.48, 0.42, 0.37), submentalJawClean * 0.88);
                // Hair does not take the skin's red glow at the terminator.
                sssWrapKey *= 1.0 - 0.8 * hairCoverage;
                sssWrapFill *= 1.0 - 0.8 * hairCoverage;
                vec3 diffKeyRGB = clamp((vec3(NdotL1) + sssWrapKey) / (vec3(1.0) + sssWrapKey), 0.0, 1.0);
                // Refined face: the wrapped key fades out on a soft tail instead of a hard cut-off. With the cut-off,
                // red outlasted blue past the terminator and then stopped dead, so a small strongly curved form turned
                // away from a raking light (the far alar wing) showed a fill-only grey-blue spot inside a red ring
                float softTailW = max(headV83Mask * uBetaV81Flags.w * (1.0 - uHeadOriginal), neckSkinR5);
                if (softTailW > 0.001) {
                    vec3 xk = (vec3(NdotL1) + sssWrapKey) / (vec3(1.0) + sssWrapKey);
                    vec3 softK = min(0.12 * log(vec3(1.0) + exp(xk / 0.12)), vec3(1.0));
                    // (Round 5: and over the neck, matching the face's wrap there)
                    diffKeyRGB = mix(diffKeyRGB, softK, softTailW);
                }
                if (uVulvaRefine.z > 0.5 && pelvicRegionMask > 0.001) {
                    vec3 xkp = (vec3(NdotL1) + sssWrapKey) / (vec3(1.0) + sssWrapKey);
                    vec3 softKP = min(0.10 * log(vec3(1.0) + exp(clamp(xkp / 0.10, -24.0, 24.0))), vec3(1.0));
                    diffKeyRGB = mix(diffKeyRGB, softKP, pelvicRegionMask * (0.45 + 0.45 * mucosa));
                }
                vec3 diffFillRGB = clamp((vec3(NdotL2) + sssWrapFill) / (vec3(1.0) + sssWrapFill), 0.0, 1.0);
                vec3 keyPowExp = mix(vec3(0.90, 1.05, 1.22), vec3(0.96, 1.00, 1.04), max(headV83Mask * 0.75, submentalJawClean * 0.92));
                vec3 fillPowExp = mix(vec3(0.94, 1.04, 1.16), vec3(0.97, 1.00, 1.03), max(headV83Mask * 0.72, submentalJawClean * 0.90));
                diffKeyRGB = pow(max(diffKeyRGB, vec3(0.0001)), keyPowExp);
                diffFillRGB = pow(max(diffFillRGB, vec3(0.0001)), fillPowExp);

                // Subcutaneous dermis hemoglobin glow across shadow terminators, hip joints & thin labial edges
                vec3 sssShallow = mix(uSkinBase * vec3(1.08, 0.62, 0.50), vec3(0.90, 0.40, 0.28), 0.50);
                vec3 sssDeep = mix(vec3(0.86, 0.18, 0.20), vec3(0.96, 0.48, 0.56), pelvicPinkFactor * 0.86);
                vec3 sssTint = mix(sssShallow, sssDeep, 0.36 + 0.54 * mucosa);
                float termBase = exp(-abs(NdotL1 - 0.02) * 3.6) * (0.28 + 0.34 * mucosa + 0.14 * jointSss) *
                                 (1.0 - 0.52 * headV83Mask - 0.42 * submentalJawClean) * (1.0 - hairCoverage);
                float termSmooth = exp(-sq((NdotL1 - 0.04) / 0.42)) * (0.24 + 0.26 * mucosa + 0.14 * jointSss) *
                                   (1.0 - hairCoverage);
                float terminator = mix(termBase, termSmooth, step(0.5, uVulvaRefine.z) * pelvicRegionMask);

                // Thin-tissue forward/back translucency (illuminates thin labia minora & hood margins!)
                // Vulva Beta v2 Toggle 4: strictly pelvic-scoped satin-velvet finish (bind-pose depth-guarded so squeezed thighs stay clean!)
                float pelvicFinishMask = uBetaV2NaturalPelvicFinish *
                    smoothstep(-1.18, -0.82, pelvicCoord.y) *
                    (1.0 - smoothstep(0.82, 1.18, pelvicCoord.y)) *
                    (1.0 - smoothstep(0.62, 0.96, abs(pelvicCoord.x))) *
                    pelvicBindZGuard;
                float nonArchPelvicMucosa = pelvicFinishMask * mucosa * (1.0 - labiaInnerMask);
                float pelvicCutaneousFinish = pelvicFinishMask * (1.0 - mucosa);

                vec3 Hback = normalize(-Lkey + N * 0.48);
                float refThin = 0.0;
                if (isHeadRegion > 0.5 && uBetaV81Flags.w > 0.5 && uHeadOriginal < 0.5) {
                    float tHx = abs(vRestPos.x) / 1.254;
                    float tHy = ((vRestPos.y - 6.39) * 0.99595 + (vRestPos.z - uBetaV5Flags.z) * 0.08988) / 1.254;
                    float tHz = ((vRestPos.z - uBetaV5Flags.z) * 0.99595 - (vRestPos.y - 6.39) * 0.08988) / 1.254;
                    float earThin = (tHx > 0.575)
                        ? smoothstep(0.575, 0.625, tHx) * exp(-sq((tHy + 0.035) / 0.17) - sq((tHz + 0.085) / 0.16))
                        : 0.0;
                    float alaThin = (tHz > 0.66)
                        ? exp(-sq((tHx - 0.085) / 0.040) - sq((tHy + 0.235) / 0.030)) * smoothstep(0.66, 0.76, tHz)
                        : 0.0;
                    refThin = clamp(earThin + alaThin * 0.6, 0.0, 1.0) * (1.0 - mucosa * 0.5);
                }
                float viewRim = clamp(1.0 - max(dot(N, V), 0.0), 0.0, 1.0);
                float thinTransmit = pow(clamp(dot(V, Hback), 0.0, 1.0), 2.8) * (0.10 + 0.36 * mucosa + 0.05 * jointSss + 0.30 * refThin);
                float grazingPow = pow(viewRim, 2.3);
                float grazingTrans = grazingPow * ((0.14 + 0.34 * mucosa + 0.08 * jointSss) *
                    (1.0 - pelvicFinishMask * 0.28) + 0.10 * refThin);

                // Dual-lobe matte-velvet specular BRDF with gentle regional roughness variation (ZERO oily gloss or sparkle!)
                vec3 H1 = normalize(Lkey + V);
                vec3 H2 = normalize(Lfill + V);
                float NdotH1 = max(dot(N, H1), 0.0);
                float NdotH2 = max(dot(N, H2), 0.0);

                // v67.0 Physically grounded regional skin roughness & sheen zones (reduces synthetic uniformity):
                // - Shoulders/clavicles & cheekbones/nose bridge catch subtle satin luminance
                // - Knees & elbows are slightly drier/higher-roughness matte with soft micro-grain
                // - Hands/dorsum carry finer dry-satin micro texture
                // - Inner thighs/torso/glutes carry velvety low-sheen variation
                float shoulderClavZone = smoothstep(4.22, 4.66, skinPos.y) * (1.0 - smoothstep(4.86, 5.20, skinPos.y)) *
                    smoothstep(0.18, 0.72, N.z) * uMeshSurfaceFlags.y;
                float faceTZone = isHeadRegion * smoothstep(0.45, 0.88, N.z) * (1.0 - smoothstep(0.24, 0.56, ax));
                float cheekBoneZone = isHeadRegion * smoothstep(0.30, 0.82, N.z) *
                    smoothstep(0.18, 0.42, ax) * (1.0 - smoothstep(0.52, 0.72, ax));
                // Refined head: sebum follows the real T-zone (forehead centre, nose, chin) and the zygoma tops,
                // with soft patchiness; lateral and lower cheeks stay matte
                float refSkinL = isHeadRegion * uMeshSurfaceFlags.w * uBetaV81Flags.w * (1.0 - uHeadOriginal);
                if (refSkinL > 0.5) {
                    if (N.z <= 0.25) {
                        faceTZone = 0.0;
                        cheekBoneZone = 0.0;
                    } else {
                        float rHx = abs(vRestPos.x) / 1.254;
                        float rHy = ((vRestPos.y - 6.39) * 0.99595 + (vRestPos.z - uBetaV5Flags.z) * 0.08988) / 1.254;
                        float rFront = smoothstep(0.25, 0.75, N.z);
                        float rForehead = (rHy > 0.17 && rHy < 0.54)
                            ? exp(-sq(rHx / 0.22)) * smoothstep(0.17, 0.25, rHy) * (1.0 - smoothstep(0.42, 0.54, rHy))
                            : 0.0;
                        // Round 5: falls off quickly below the nose base, so the skin above the upper lip stays matte
                        // (owner: too shiny there) while the tip keeps its sheen
                        float rNose = exp(-sq(rHx / 0.075) - sq((rHy + 0.085) / mix(0.170, 0.095, smoothstep(0.20, 0.27, -rHy))));
                        float rChin = exp(-sq(rHx / 0.11) - sq((rHy + 0.565) / 0.055));
                        float rOil = mix(0.78, 1.12, vnoise3(vRestPos * 9.0 + vec3(0.6, 2.1, -1.3)));
                        faceTZone = clamp((rForehead * 0.85 + rNose * (1.0 - 0.42 * uPortraitDetail) + rChin * mix(0.80, 0.042, uPortraitDetail)) * rFront * rOil, 0.0, 1.0);
                        cheekBoneZone = (N.z > 0.30)
                            ? exp(-sq((rHx - 0.355) / 0.085) - sq((rHy + 0.060) / 0.060)) * smoothstep(0.30, 0.80, N.z) * 0.85
                            : 0.0;
                    }
                }
                float limbX = abs(skinPos.x);
        """

        private const val FRAGMENT_SHADER_PART_3C = """
                float jointDryZone = 0.0;
                float handDorsumZone = 0.0;
                if (skinPos.y < 2.70 && mucosa < 0.999) {
                    if (skinPos.y < -2.02 && skinPos.y > -3.28) {
                        jointDryZone = smoothstep(-3.28, -2.86, skinPos.y) * (1.0 - smoothstep(-2.46, -2.02, skinPos.y)) *
                            smoothstep(0.85, 1.25, limbX) * (1.0 - smoothstep(1.92, 2.28, limbX)) * (1.0 - mucosa);
                    } else if (skinPos.y > 1.92 && limbX > 1.88) {
                        jointDryZone = smoothstep(1.92, 2.18, skinPos.y) * (1.0 - smoothstep(2.42, 2.68, skinPos.y)) *
                            smoothstep(1.88, 2.18, limbX) * (1.0 - mucosa);
                    }
                    if (limbX > 2.00 && skinPos.y > -0.85 && skinPos.y < 0.88) {
                        handDorsumZone = smoothstep(2.00, 2.28, limbX) * (1.0 - smoothstep(0.45, 0.88, skinPos.y)) *
                            smoothstep(-0.85, -0.45, skinPos.y) * (1.0 - mucosa);
                    }
                }
                float limbZone = clamp(smoothstep(1.35, 1.95, limbX) + (1.0 - smoothstep(-1.65, -0.35, skinPos.y)), 0.0, 1.0) *
                    (1.0 - jointDryZone * 0.70);
                float naturalSheen = clamp(shoulderClavZone * 0.78 + faceTZone * 0.54 + cheekBoneZone * 0.40 +
                    limbZone * 0.46 + handDorsumZone * 0.28, 0.0, 1.0) * (1.0 - mucosa);

                float hairSpecDamp = 1.0 - hairCoverage * 0.65;
                float jointSpecSoften = (1.0 - jointSss * 0.22) * (1.0 - jointDryZone * 0.20);
                // Natural matte-velvet finish on face, outer pelvic skin (majora/mons/perineum), and dry pigmented areolae
                float faceMatteBlend = mix(
                    smoothstep(5.45, 5.95, vRestPos.y),
                    smoothstep(4.62, 5.95, neckY) * (1.0 - submentalDown * 0.65),
                    uBetaSmoothNeckSeam
                ) * allowHeadOrNeck;
                // v72.0 / v75.0 / v81.0 / v82.0 Regional facial roughness & living satin highlight differentiation:
                // Subtle satin sheen on nose bridge/tip, cheekbones & brow ridge vs velvety matte lower cheeks/jaw/forehead (eliminates waxy look!)
                float faceSatinZone = clamp(faceTZone * 1.05 + cheekBoneZone * 0.82, 0.0, 1.0);
                float regionalFaceRoughFlag = max(max(uBetaV4FaceHair.w, uBetaV81Flags.z), max(uBetaV82Flags.z, uBetaV82Flags.w));
                float faceMatteDamp = mix(
                    1.0 - faceMatteBlend * (0.24 - faceTZone * 0.14 - cheekBoneZone * 0.08) * (1.0 - mucosa * 0.85),
                    1.0 - faceMatteBlend * (mix(0.42, 0.50, uBetaV82Flags.w) - faceSatinZone * mix(0.36, 0.32, uBetaV82Flags.w)) * (1.0 - mucosa * 0.90),
                    regionalFaceRoughFlag
                );
                float pelvicMatteDamp = 1.0 - pelvicSkinZone * 0.42;
                float areolaMatteDamp = 1.0 - dryPigmentMask * (0.56 - nippleTipMask * 0.14 - areolaTubercleHighlight * 0.10);
                float oilBreakupBase = hairSpecDamp * jointSpecSoften * faceMatteDamp * pelvicMatteDamp * areolaMatteDamp;
                // v71.0 / v75.0 / v81.0 / v82.0 / v83.0 Pore-coupled micro-roughness specular breakup on dry skin (photorealistic micro-glints, zero waxy sheen)
                float poreSpecMod = clamp(hC * 0.52 + nMicro * 0.32 + nMelanin * 0.16, 0.0, 1.0);
                float faceSpecFlag = max(max(max(uBetaV4FaceHair.w, uBetaClassicFacePolish), uBetaV81Flags.z), max(uBetaV82Flags.z, uBetaV82Flags.w));
                float facePoreSpecMod = mix(poreSpecMod, clamp(v4SkinPoreMod * 0.62 + poreSpecMod * 0.38, 0.0, 1.0), isHeadRegion * faceSpecFlag);
                float oilBreakup = mix(0.68, 1.30, facePoreSpecMod) * oilBreakupBase;
                float labiaOilBreakup = mix(oilBreakup, 0.92 * oilBreakupBase, 0.65 * labiaInnerMask);
                float v4FaceRoughShift = isHeadRegion * faceSpecFlag * (1.0 - mucosa) * (faceSatinZone * 5.2 - (1.0 - faceSatinZone) * mix(3.0, 4.8, max(uBetaV81Flags.z, max(uBetaV82Flags.z, uBetaV82Flags.w))));
                float microRough = mix(-5.2, 5.4, nMid * 0.42 + nMicro * 0.34 + hC * 0.24) - 4.0 * jointDryZone + 2.4 * handDorsumZone + v4FaceRoughShift;
                // Beta v3 Toggle 4 (Regional Material Differentiation, scaled 3x: 0..3.0): separate dry matte-satin outer skin,
                // pliable transitional sulcus/hood satin, hydrated inner mucosa, and luminous pearl glans!
                float v3MatBounded = min(uBetaV3RegionalMaterial, 3.0);
                float v3OuterMatte = clamp(1.0 - v3ZoneOuter * v3MatBounded * 0.24, 0.24, 1.0);
                float v3TransSatin = 1.0 + v3ZoneTrans * v3MatBounded * 0.14;
                float v3HydrationVar = mix(0.86, 1.18, nMid * 0.55 + nHemo * 0.45);
                float v3MucosaSheen = 1.0 + v3ZoneMucosa * v3MatBounded * (0.28 * v3HydrationVar);
                float v3GlansPearl = 1.0 + v3ZoneGlans * v3MatBounded * 0.24;
                // v33.0–v36.0 Dynamic physiological arousal wetness (ramps dramatically in 8s pre-event, holds max
                // in 16s peak, decays back to baseline over ~30s, scaled by Beta Lab "Peak wetness intensity" slider).
                // v36.0 (~3x stronger soaking/dripping wet): deep optical darkening of fluid-saturated mucosa,
                // multi-scale glossy clear-coat glaze (broad slick coat + viscous mid-gloss + razor-sharp liquid
                // glints + bright grazing Fresnel), lush posterior-fourchette pooling meniscus, glistening wet
                // runoff onto the upper perineum, and 4 staggered slow gravity-driven viscous lubricant trails
                // trickling down from the introitus and inner vestibule without cartoonish clipping or dry-skin spill.
                float arousalWet = clamp(uBetaV3SheenWetness.y, 0.0, 1.0);
                float arousalTrickleTime = uBetaV3SheenWetness.z;
                float arousalWetW = 0.0;
                float viscousClearCoat = 0.0;
                float viscousFresnel = 0.0;
                float viscousPoolW = 0.0;
                float trickleBeadGlint = 0.0;
                if (arousalWet > 0.001) {
                    float wetSide = mix(sign(vRestPos.x), clamp(vRestPos.x / 0.028, -1.0, 1.0), step(0.5, max(uVulvaRefine.x, uVulvaRefine.z)));
                    float archWetFacing = mix(
                        1.0,
                        smoothstep(-0.44, 0.28, -wetSide * N.x + N.z * 0.56) * smoothstep(0.10, 0.52, archAlpha),
                        uIsLabiaArchMesh
                    );
"""
        // Split from PART_3B (v117; named 3D when merged with Astra's own 3C) so the late fragment pipeline has room; concatenated verbatim.
        private const val FRAGMENT_SHADER_PART_3D = """                    // Wet midline runoff strip extending naturally from the posterior fourchette onto the upper perineum
                    float perineumRunoffMask = (1.0 - uIsLabiaArchMesh) * (1.0 - uIsGlansMesh) *
                        pelvicRegionMask * pelvicBindZGuard * (1.0 - hoodAnyW) *
                        (1.0 - smoothstep(0.055, 0.125, abs(vRestPos.x))) *
                        smoothstep(-0.72, -0.56, vRestPos.y) *
                        (1.0 - smoothstep(-0.40, -0.26, vRestPos.y)) *
                        smoothstep(0.22, 0.62, arousalWet);
                    float arousalMucosaMask = clamp(
                        pelvicRegionMask * pelvicBindZGuard *
                            smoothstep(0.10, 0.48, mucosa) * archWetFacing * (1.0 - hoodAnyW * 0.86) +
                            perineumRunoffMask * 0.84,
                        0.0, 1.0
                    );
                    float introWetFocus = exp(-(sq(vRestPos.x / 0.21) + sq((vRestPos.y + 0.22) / 0.30)));
                    float lowerVestPool = (1.0 - uIsLabiaArchMesh) * (1.0 - uIsGlansMesh) *
                        exp(-(sq(vRestPos.x / 0.16) + sq((vRestPos.y + 0.36) / 0.22)));
                    float glansWetBoost = uIsGlansMesh * 0.35;
                    arousalWetW = clamp(
                        arousalWet * arousalMucosaMask * (0.76 + 0.32 * introWetFocus + 0.28 * lowerVestPool + glansWetBoost),
                        0.0, 1.0
                    );
                    viscousPoolW = clamp(
                        arousalWet * arousalMucosaMask * (0.58 * introWetFocus + 0.92 * lowerVestPool + 0.55 * perineumRunoffMask),
                        0.0, 1.0
                    );
                    wetness = clamp(wetness + arousalWetW * (0.78 - 0.16 * wetness), 0.0, 0.995);
                    // Physically grounded rich optical darkening & lush crimson saturation of soaking fluid-coated mucosa
                    albedo *= mix(vec3(1.0), vec3(0.73, 0.57, 0.61), arousalWetW * 0.92);

                    // Cohesive viscous liquid-film thickness micro-meniscus & glistening flow ripples
                    vec3 pFilm = vRestPos * vec3(19.0, 13.5, 19.0) + vec3(0.0, arousalTrickleTime * 0.11, 0.0);
                    float fDx = vnoise3(pFilm + vec3(0.32, 0.0, 0.0)) - vnoise3(pFilm - vec3(0.32, 0.0, 0.0));
                    float fDy = vnoise3(pFilm + vec3(0.0, 0.32, 0.0)) - vnoise3(pFilm - vec3(0.0, 0.32, 0.0));
                    vec3 filmGrad = vec3(fDx, fDy, 0.0) * (0.24 + 0.16 * lowerVestPool) * arousalWetW;
                    // Glossy fluid meniscus lip pooling at the lower introitus rim & posterior fourchette
                    vec3 poolRimSlope = vec3(-vRestPos.x * 1.35, -(vRestPos.y + 0.36) * 1.10, 0.0) *
                        viscousPoolW * 0.22;

                    // 4 staggered gravity-driven cohesive viscous lubricant streams & teardrops creeping down from
                    // the introitus and medial vestibular walls across the posterior fourchette onto the upper perineum.
                    // All cycle frequencies (0.12, 0.095, 0.08, 0.15 Hz) divide the 1000.0s wrap evenly!
                    vec3 trickleNormalShift = vec3(0.0);
                    float trickleWakeBoost = 0.0;
                    float trickleBeadMask = 0.0;
                    if (arousalWet > 0.14 && uIsLabiaArchMesh < 0.5 && uIsGlansMesh < 0.5) {
                        float trickleZone = pelvicRegionMask * pelvicBindZGuard *
                            clamp(smoothstep(0.24, 0.60, mucosa) + perineumRunoffMask * 0.95, 0.0, 1.0) *
                            (1.0 - hoodAnyW) *
                            (1.0 - smoothstep(0.095, 0.140, abs(vRestPos.x))) *
                            smoothstep(-0.70, -0.60, vRestPos.y) *
                            (1.0 - smoothstep(-0.15, -0.09, vRestPos.y));
                        float trickleEnv = smoothstep(0.14, 0.52, arousalWet) * trickleZone;
                        if (trickleEnv > 0.002) {
                            // Stream 1: primary right-of-midline full soaking drip (introitus -> upper perineum, 0.12 Hz)
                            float u1 = fract(arousalTrickleTime * 0.12);
                            float life1 = smoothstep(0.0, 0.11, u1) * (1.0 - smoothstep(0.84, 0.99, u1));
                            float headY1 = mix(-0.185, -0.645, smoothstep(0.0, 0.90, u1));
                            float pathX1 = 0.016 + 0.011 * sin(vRestPos.y * 17.5 + 0.65);
                            float dx1 = vRestPos.x - pathX1;
                            float dy1 = vRestPos.y - headY1;
                            float bead1 = exp(-(sq(dx1 / 0.019) + sq(dy1 / 0.030))) * life1;
                            float wakeLen1 = smoothstep(headY1 - 0.006, headY1 + 0.022, vRestPos.y) *
                                (1.0 - smoothstep(-0.205, -0.170, vRestPos.y)) *
                                exp(-max(vRestPos.y - headY1, 0.0) * 3.4);
                            float wake1 = exp(-sq(dx1 / 0.012)) * wakeLen1 * life1;

                            // Stream 2: left-of-midline full soaking drip (introitus -> upper perineum, 0.095 Hz)
                            float u2 = fract(arousalTrickleTime * 0.095 + 0.43);
                            float life2 = smoothstep(0.0, 0.12, u2) * (1.0 - smoothstep(0.83, 0.99, u2));
                            float headY2 = mix(-0.200, -0.655, smoothstep(0.0, 0.90, u2));
                            float pathX2 = -0.019 + 0.010 * sin(vRestPos.y * 19.0 - 1.15);
                            float dx2 = vRestPos.x - pathX2;
                            float dy2 = vRestPos.y - headY2;
                            float bead2 = exp(-(sq(dx2 / 0.018) + sq(dy2 / 0.029))) * life2 * 0.95;
                            float wakeLen2 = smoothstep(headY2 - 0.006, headY2 + 0.020, vRestPos.y) *
                                (1.0 - smoothstep(-0.220, -0.185, vRestPos.y)) *
                                exp(-max(vRestPos.y - headY2, 0.0) * 3.6);
                            float wake2 = exp(-sq(dx2 / 0.0115)) * wakeLen2 * life2 * 0.92;

                            // Stream 3: delicate right inner-wall rivulet feeding the fourchette pool (0.08 Hz)
                            float u3 = fract(arousalTrickleTime * 0.08 + 0.21);
                            float life3 = smoothstep(0.0, 0.14, u3) * (1.0 - smoothstep(0.82, 0.99, u3));
                            float headY3 = mix(-0.145, -0.515, smoothstep(0.0, 0.89, u3));
                            float pathX3 = mix(0.052, 0.020, smoothstep(-0.145, -0.50, vRestPos.y)) +
                                0.007 * sin(vRestPos.y * 23.0 + 1.8);
                            float dx3 = vRestPos.x - pathX3;
                            float dy3 = vRestPos.y - headY3;
                            float bead3 = exp(-(sq(dx3 / 0.014) + sq(dy3 / 0.023))) * life3 * 0.82;
                            float wakeLen3 = smoothstep(headY3 - 0.005, headY3 + 0.018, vRestPos.y) *
                                (1.0 - smoothstep(-0.165, -0.130, vRestPos.y)) *
                                exp(-max(vRestPos.y - headY3, 0.0) * 4.4);
                            float wake3 = exp(-sq(dx3 / 0.0095)) * wakeLen3 * life3 * 0.78;

                            // Stream 4: brisk central midline drip emerging at high wetness (0.15 Hz)
                            float u4 = fract(arousalTrickleTime * 0.15 + 0.69);
                            float life4 = smoothstep(0.0, 0.12, u4) * (1.0 - smoothstep(0.82, 0.99, u4)) *
                                smoothstep(0.38, 0.78, arousalWet);
                            float headY4 = mix(-0.220, -0.665, smoothstep(0.0, 0.91, u4));
                            float pathX4 = -0.004 + 0.009 * sin(vRestPos.y * 20.5 + 2.4);
                            float dx4 = vRestPos.x - pathX4;
                            float dy4 = vRestPos.y - headY4;
                            float bead4 = exp(-(sq(dx4 / 0.017) + sq(dy4 / 0.028))) * life4 * 0.92;
                            float wakeLen4 = smoothstep(headY4 - 0.006, headY4 + 0.020, vRestPos.y) *
                                (1.0 - smoothstep(-0.240, -0.205, vRestPos.y)) *
                                exp(-max(vRestPos.y - headY4, 0.0) * 3.8);
                            float wake4 = exp(-sq(dx4 / 0.011)) * wakeLen4 * life4 * 0.88;

                            trickleBeadMask = clamp((bead1 + bead2 + bead3 + bead4) * trickleEnv, 0.0, 1.0);
                            trickleWakeBoost = clamp((wake1 + wake2 + wake3 + wake4) * trickleEnv, 0.0, 1.0);
                            // Cohesive curved teardrop lens & rivulet cylinder normal curvature
                            vec2 dome1 = vec2(dx1 / 0.019, dy1 / 0.030) * bead1 + vec2(dx1 / 0.012, 0.0) * wake1 * 0.55;
                            vec2 dome2 = vec2(dx2 / 0.018, dy2 / 0.029) * bead2 + vec2(dx2 / 0.0115, 0.0) * wake2 * 0.55;
                            vec2 dome3 = vec2(dx3 / 0.014, dy3 / 0.023) * bead3 + vec2(dx3 / 0.0095, 0.0) * wake3 * 0.50;
                            vec2 dome4 = vec2(dx4 / 0.017, dy4 / 0.028) * bead4 + vec2(dx4 / 0.011, 0.0) * wake4 * 0.55;
                            trickleNormalShift = vec3((dome1 + dome2 + dome3 + dome4) * (0.48 * trickleEnv), 0.0);
                            // Optical wet darkening along cohesive lubricant beads & glistening trail wakes
                            albedo *= mix(vec3(1.0), vec3(0.80, 0.69, 0.72), clamp(trickleBeadMask * 0.84 + trickleWakeBoost * 0.52, 0.0, 1.0));
                        }
                    }

                    vec3 Nwet = normalize(N + filmGrad + poolRimSlope + trickleNormalShift);
                    float NwetDotH1 = max(dot(Nwet, H1), 0.0001);
                    float NwetDotH2 = max(dot(Nwet, H2), 0.0001);
                    float NwetRim = clamp(1.0 - max(dot(Nwet, V), 0.0), 0.0, 1.0);

                    // Multi-scale ~3x soaking viscous clear-coat dielectric reflection:
                    // broad wet liquid glaze + lush mid-gloss + razor-sharp mirror wet glints
                    float coatGlaze = pow(NwetDotH1, 20.0) * 0.68 + pow(NwetDotH2, 16.0) * 0.34;
                    float coatBody = pow(NwetDotH1, 76.0) * 1.15 + pow(NwetDotH2, 54.0) * 0.48;
                    float coatSharp = pow(NwetDotH1, 235.0) * 2.55 + pow(NwetDotH2, 170.0) * 0.88;
                    float coatMod = mix(0.80, 1.28, clamp(tangleHeightC * 0.55 + ringSoftAo * 0.45, 0.0, 1.0));
                    float rawCoat = (coatGlaze + coatBody + coatSharp) * arousalWetW * (1.08 + 0.56 * viscousPoolW) * coatMod;
                    // Smooth photographic highlight shoulder: unmistakably soaking wet without flat plastic clipping
                    viscousClearCoat = rawCoat / (1.0 + rawCoat * 0.34);

                    // Luminous colorless dielectric grazing liquid-film Fresnel (distinctive glass-like soaking edge)
                    float rawWetFresnel = pow(max(NwetRim, 0.0001), 2.15) * arousalWetW * (0.64 + 0.34 * viscousPoolW) *
                        coatMod * (0.45 + 0.55 * max(NdotL1, 0.0));
                    viscousFresnel = rawWetFresnel / (1.0 + rawWetFresnel * 0.38);

                    // Crisp cohesive teardrop bead highlight + lush glistening lubricant rivulet wake
                    if (trickleBeadMask > 0.001 || trickleWakeBoost > 0.001) {
                        float rawBead = (pow(NwetDotH1, 240.0) * 2.80 + pow(NwetDotH2, 155.0) * 0.92 +
                                         pow(NwetDotH1, 48.0) * 0.65) * trickleBeadMask +
                            (pow(NwetDotH1, 86.0) * 1.15 + pow(NwetDotH2, 56.0) * 0.42 +
                             pow(NwetDotH1, 24.0) * 0.36) * trickleWakeBoost +
                            pow(max(NwetRim, 0.0001), 2.0) * (trickleBeadMask * 0.48 + trickleWakeBoost * 0.24);
                        trickleBeadGlint = rawBead / (1.0 + rawBead * 0.30);
                    }
                }

                // v33.0 Independent Vulva Beta Slider ("Inner tissue sheen", 0..1, 0.0 == bit-identical):
                // Strictly localized to vestibule mucosa (blossomVulvaPatchMesh) and inward-facing surfaces
                // of labiaHoodArchMesh with soft falloff to dry outer skin. Explicitly excludes glansMesh,
                // outer labia majora, mons pubis, and hood-mons color blend (hoodAnyW).
                float innerSheenStr = clamp(uBetaV3SheenWetness.x, 0.0, 1.0);
                float innerSheenW = 0.0;
                if (innerSheenStr > 0.001 && uIsGlansMesh < 0.5) {
                    float vestSheenMask = (1.0 - uIsLabiaArchMesh) * pelvicRegionMask * pelvicBindZGuard *
                        smoothstep(0.28, 0.72, mucosa) * (1.0 - hoodAnyW);
                    float medSide = mix(sign(vRestPos.x), clamp(vRestPos.x / 0.028, -1.0, 1.0), step(0.5, max(uVulvaRefine.x, uVulvaRefine.z)));
                    float archMedialFacing = smoothstep(-0.28, 0.42, -medSide * N.x + N.z * 0.42);
                    float archInnerSheenMask = uIsLabiaArchMesh * pelvicRegionMask *
                        smoothstep(0.24, 0.68, mucosa) * archMedialFacing * smoothstep(0.18, 0.65, archAlpha) *
                        (1.0 - hoodAnyW);
                    float innerTissueSheenMask = clamp(vestSheenMask + archInnerSheenMask, 0.0, 1.0);
                    innerSheenW = innerSheenStr * innerTissueSheenMask;
                }
                float sheenFoldMod = mix(0.68, 1.22, clamp(tangleHeightC * 0.58 + ringSoftAo * 0.42, 0.0, 1.0));

                float refineSpec = step(0.5, uVulvaRefine.z);
                float broadExp = max(8.0, mix(18.0, 29.0, clamp(wetness + naturalSheen * 0.22, 0.0, 1.0)) +
                    microRough * (1.0 - mucosa) + 22.0 * labiaInnerMask - 3.0 * pelvicCutaneousFinish -
                    3.6 * v3ZoneOuter * v3MatBounded + 5.5 * v3ZoneTrans * v3MatBounded -
                    innerSheenW * (12.0 * labiaInnerMask + 4.0 * (1.0 - labiaInnerMask)) -
                    arousalWetW * 5.0 -
                    refineSpec * 10.0 * labiaInnerMask * pelvicRegionMask);
                float pelvicBroadTrim = (1.0 - pelvicCutaneousFinish * 0.28) * (1.0 - nonArchPelvicMucosa * 0.26) * (1.0 - pelvicFinishMask * labiaInnerMask * 0.12);
                float sheenBroadLift = 1.0 + innerSheenW * (0.95 * labiaInnerMask + 0.72 * (1.0 - labiaInnerMask)) * sheenFoldMod +
                    arousalWetW * 0.54 * sheenFoldMod;
                float broadAmp = mix(0.070, 0.148, wetness) * (0.88 + 0.24 * naturalSheen) * (1.0 - 0.56 * labiaInnerMask) * pelvicBroadTrim * v3OuterMatte * v3TransSatin * sheenBroadLift;
                // A diffuse satin highlight on the collar and limbs, drier at the joints.
                // Break up the continuous highlight across the torso and arms.
                // A narrow crest stays satin, while broad planes and joints stay dry.
                float dryRoughness = 0.42 + 0.20 * jointDryZone - 0.08 * shoulderClavZone -
                    0.11 * collarCrest + 0.055 * limbZone + 0.065 * collarWarmth +
                    (nMid - 0.5) * 0.16 + (nMacro - 0.5) * 0.24;
                broadAmp *= 1.0 - bodySkin * dryRoughness;
                broadExp *= 1.0 - bodySkin * (0.10 + 0.22 * dryRoughness);
                broadAmp *= 1.0 + contourSkin * (0.28 * perfusion - 0.12 * jointWarmth);
                broadExp *= 1.0 + contourSkin * (0.18 * (nMid - 0.5) - 0.09);
                float broadSpec = pow(NdotH1, broadExp) * broadAmp * labiaOilBreakup;
                // Secondary tight crisp highlight strictly reserved for naturally moist inner mucosa & clitoral glans
                float moistMask = smoothstep(0.075, 0.18, wetness);
                float wetSharpSpec = 0.0;
                if (moistMask > 0.0001) {
                    float wetKeyExp = max(42.0, mix(78.0, 162.0, wetness) + 86.0 * labiaInnerMask + 32.0 * nonArchPelvicMucosa +
                        22.0 * v3ZoneMucosa * v3MatBounded + 32.0 * v3ZoneGlans * v3MatBounded -
                        innerSheenW * (96.0 * labiaInnerMask + 64.0 * (1.0 - labiaInnerMask)) -
                        arousalWetW * 24.0 -
                        refineSpec * 52.0 * labiaInnerMask * pelvicRegionMask);
                    wetKeyExp = mix(wetKeyExp, mix(min(wetKeyExp, 128.0), wetKeyExp, arousalWetW), refineSpec * uIsGlansMesh);
                    float wetFillExp = max(36.0, 92.0 + 74.0 * labiaInnerMask + 24.0 * nonArchPelvicMucosa -
                        innerSheenW * (76.0 * labiaInnerMask + 42.0 * (1.0 - labiaInnerMask)) -
                        arousalWetW * 18.0 -
                        refineSpec * 40.0 * labiaInnerMask * pelvicRegionMask);
                    float sheenWetGainLift = 1.0 + innerSheenW * (1.55 * labiaInnerMask + 1.18 * (1.0 - labiaInnerMask)) * sheenFoldMod +
                        arousalWetW * (0.92 + 0.48 * labiaInnerMask) * sheenFoldMod;
                    float wetSpecGain = (1.0 - 0.56 * labiaInnerMask) * (1.0 - nonArchPelvicMucosa * 0.34) * (1.0 - pelvicFinishMask * labiaInnerMask * 0.12) *
                        clamp(1.0 - v3ZoneTrans * v3MatBounded * 0.24, 0.25, 1.0) * v3MucosaSheen * v3GlansPearl * sheenWetGainLift;
                    float lipSatinDamp = 1.0 - isHeadRegion * max(max(max(uBetaV5Flags.y, uBetaClassicFacePolish), uBetaV81Flags.y), max(uBetaV82Flags.z, uBetaV82Flags.w)) * smoothstep(0.08, 0.45, mucosa) * mix(0.56, 0.72, uBetaV82Flags.w);
                    wetSharpSpec = (pow(NdotH1, wetKeyExp) * wetness * 0.54 +
                                    pow(NdotH2, wetFillExp) * wetness * 0.15) * wetSpecGain * moistMask * faceMatteDamp * areolaMatteDamp * lipSatinDamp;
                }
                // Soft highlight shoulder when sheen or arousal wetness is active so folds & color never wash into a white sheet
                float activeMoistBoost = clamp(innerSheenW + arousalWetW, 0.0, 1.0);
                if (activeMoistBoost > 0.001) {
                    float compressedWet = wetSharpSpec / (1.0 + wetSharpSpec * 0.46);
                    wetSharpSpec = mix(wetSharpSpec, compressedWet, activeMoistBoost);
                    float compressedBroad = broadSpec / (1.0 + broadSpec * 0.55);
                    broadSpec = mix(broadSpec, compressedBroad, activeMoistBoost);
                }
                if (refineSpec > 0.5 && pelvicRegionMask > 0.001 && activeMoistBoost < 0.999) {
                    float restShoulderW = pelvicRegionMask * (1.0 - activeMoistBoost);
                    wetSharpSpec = mix(wetSharpSpec, wetSharpSpec / (1.0 + wetSharpSpec * 0.65), restShoulderW);
                    broadSpec = mix(broadSpec, broadSpec / (1.0 + broadSpec * 0.45), restShoulderW);
                }
                // Beta Lab "Tissue texture": satin rather than glassy inner tissue; the glans keeps its wet glint.
                if (uVulvaRealism2.z > 0.5) {
                    float satin = mucosa * (1.0 - uIsGlansMesh);
                    // Gloss varies over broad patches, so highlights break up instead of lying evenly over whole surfaces.
                    float glossNoise = vnoise3(skinPos * vec3(6.5, 4.2, 6.5) + vec3(2.7, 8.1, 0.6));
                    float glossVar = mix(0.35 + 0.95 * glossNoise, 0.55 + 0.62 * glossNoise, refineSpec);
                    float grainMul = mix(0.40 + 1.1 * smoothstep(0.30, 0.75, mucoGrain), 0.52 + 0.72 * smoothstep(0.30, 0.75, mucoGrain), refineSpec);
                    float wetMul = mix(0.40 + 1.2 * smoothstep(0.25, 0.80, mucoWet), 0.56 + 0.68 * smoothstep(0.25, 0.80, mucoWet), refineSpec);
                    wetSharpSpec *= (1.0 - 0.62 * satin) * mix(1.0, grainMul, mucoTex) *
                        mix(1.0, wetMul, mucoTex) * mix(1.0, glossVar, satin);
                    broadSpec *= (1.0 - 0.28 * satin) * mix(1.0, 0.55 + 0.6 * glossVar, max(satin, pelvicSkinZone * 0.6));
                }

                // Soft studio rim light + subtle matte-velvet peach-fuzz Fresnel wrap across dry skin silhouettes
                float fresnel = pow(viewRim, 3.4);
                float rimLight = fresnel * (0.26 + 0.24 * mucosa) * (0.45 + 0.55 * max(dot(N, Lrim), 0.0)) *
                    (1.0 - pelvicFinishMask * 0.42) *
                    (1.0 - refineSpec * 0.25 * uIsLabiaArchMesh * mucosa * pelvicRegionMask);
                float velvetWrap = pow(viewRim, 2.25) * (1.0 - mucosa) * (1.0 - hairCoverage * 0.80) *
                    (0.056 + 0.022 * isHeadRegion + 0.014 * shoulderClavZone + 0.018 * v3ZoneOuter * v3MatBounded);
                // Delicate grazing liquid-film reflection strictly on moist inner mucosa when sheen/arousal wetness active
                float moistGrazingSheen = (innerSheenW > 0.0001 || arousalWetW > 0.0001)
                    ? pow(viewRim, 2.9) * (innerSheenW * 0.085 + arousalWetW * 0.11) * sheenFoldMod * (0.45 + 0.55 * max(NdotL1, 0.0))
                    : 0.0;

                // Colored Hemoglobin AO Bounce: prevents crevices from looking muddy gray & softens hip/lip/body contrast
                float featheredAo = mix(ringSoftAo, min(ringSoftAo, 0.87), submentalFeatherZone * 0.42);
                featheredAo = mix(featheredAo, max(featheredAo, 0.88), v82LowerLipAoLift);
                featheredAo = mix(featheredAo, min(featheredAo, 0.93), labiaInnerMask * 0.45);
                if (v3BlendStr > 0.001) {
                    // Ease medial junction AO shadow so the labial base melts organically into the vestibule
                    featheredAo = mix(featheredAo, max(featheredAo, 0.72), vestBaseMask * v3BlendStr * 0.65);
                }
                float tangleCreaseAo = (tangleActive > 0.004)
                    ? mix(1.0 - 0.26 * tangleActive, 1.04, clamp(tangleHeightC * 1.15, 0.0, 1.0))
                    : 1.0;
                // v27.0 Feature 4: Soft posterior skin contact occlusion where Blossom's body meets the exam cushion
                float skinContactAo = 1.0;
                if (uBetaRealismFlags1.w > 0.5 && uAllFoursMode < 0.5) {
                    float matClearance = vWorldPos.z - mattressZFrag(vWorldPos.y);
                    float nearMattress = (1.0 - smoothstep(0.02, 0.28, matClearance)) * smoothstep(0.38, -0.35, N.z);
                    skinContactAo = 1.0 - nearMattress * 0.34 * (1.0 - mucosa);
                }
                // v67.0 Soft warm anatomical crevice & near-contact occlusion (inherits hemoglobin coloredAo bounce):
                // grounds intergluteal cleft, gluteal-thigh fold, underarm axilla, clavicular/jugular hollow,
                // inframammary crease, and closely approaching inner thighs without muddy gray shadows.
                float anatomicalContactAo = 1.0;
                if (mucosa < 0.999 && vRestPos.y > -2.60 && vRestPos.y < 5.14) {
                    float creviceSum = 0.0;
                    if (vRestPos.y < -0.42) {
                        // Stops where the cheeks meet and stays narrow: it ran on up her lower back as a deep line.
                        float gluteCleftAo = smoothstep(-1.62, -1.08, vRestPos.y) * (1.0 - smoothstep(-0.90, -0.70, vRestPos.y)) *
                            (1.0 - smoothstep(0.06, 0.34, ax)) * smoothstep(0.18, -0.24, vRestPos.z) *
                            smoothstep(0.28, -0.28, sign(vRestPos.x) * N.x) * (1.0 - mucosa);
                        float gluteThighFoldAo = smoothstep(-1.72, -1.32, vRestPos.y) * (1.0 - smoothstep(-1.02, -0.68, vRestPos.y)) *
                            smoothstep(0.22, 0.58, ax) * (1.0 - smoothstep(1.12, 1.48, ax)) *
                            smoothstep(0.10, -0.34, vRestPos.z) * smoothstep(0.20, -0.45, N.y) * (1.0 - mucosa);
                        float innerThighNearAo = smoothstep(-2.60, -1.60, vRestPos.y) * (1.0 - smoothstep(-0.76, -0.42, vRestPos.y)) *
                            smoothstep(0.34, 0.68, ax) * (1.0 - smoothstep(0.06, 0.44, abs(vWorldPos.x))) *
                            smoothstep(-0.14, -0.62, sign(vRestPos.x) * N.x) * (1.0 - mucosa);
                        creviceSum = gluteCleftAo * 0.16 + gluteThighFoldAo * 0.14 + innerThighNearAo * 0.18;
                    } else if (vRestPos.y > 2.60) {
                        float axillaCreaseAo = smoothstep(3.68, 4.06, vRestPos.y) * (1.0 - smoothstep(4.36, 4.66, vRestPos.y)) *
                            smoothstep(1.06, 1.32, ax) * (1.0 - smoothstep(1.52, 1.82, ax)) *
                            smoothstep(0.18, -0.52, N.y) * (1.0 - mucosa);
                        float jugularHollowAo = smoothstep(4.70, 4.86, vRestPos.y) * (1.0 - smoothstep(4.96, 5.14, vRestPos.y)) *
                            (1.0 - smoothstep(0.10, 0.34, ax)) * smoothstep(0.20, 0.72, N.z) * (1.0 - mucosa);
                        float infraMammaryAo = smoothstep(2.60, 2.88, vRestPos.y) * (1.0 - smoothstep(3.04, 3.28, vRestPos.y)) *
                            smoothstep(0.22, 0.48, ax) * (1.0 - smoothstep(1.08, 1.38, ax)) *
                            smoothstep(-0.10, -0.62, N.y) * (1.0 - mucosa);
                        creviceSum = axillaCreaseAo * 0.075 + jugularHollowAo * 0.10 + infraMammaryAo * 0.14;
                    }
                    anatomicalContactAo = 1.0 - clamp(creviceSum, 0.0, 0.32);
                }
                // The SDF already supplies the shape. Ease stacked contact shadows
                // in the throat hollow and under the jaw without brightening the face.
                float throat = bodySkin * smoothstep(4.68, 5.20, neckY) *
                    (1.0 - smoothstep(0.26, 0.58, abs(skinPos.x)));
                float fullAo = clamp(featheredAo * microAo * tangleCreaseAo * dynamicLandmarkAo * skinContactAo * anatomicalContactAo * facialLipCreaseAo, 0.06, 1.0);
                fullAo += throat * max(0.82 - fullAo, 0.0) * 0.48;
                vec3 aoExponents = mix(vec3(0.76, 1.00, 1.18), vec3(0.68, 0.90, 1.06), jointSss * 0.65);
                aoExponents = mix(aoExponents, vec3(0.68, 0.96, 1.22), archWarmMask * 0.60);
                aoExponents = mix(aoExponents, vec3(0.80, 0.90, 0.96), pelvicPinkFactor * 0.78);
                aoExponents = mix(aoExponents, vec3(0.92, 0.98, 1.03), max(headV83Mask * 0.72, submentalJawClean * 0.92));
                vec3 coloredAo = pow(vec3(fullAo), aoExponents);

                // v72.0 / v83.0 Dimensional 3D portrait illumination (neutral studio bounce under chin/jaw eliminates dark brown chin ring!)
                // Preserve the turn under the lip and chin while retaining bounce on the neck.
                submentalJawClean *= 1.0 - 0.40 * lowerFaceSkin;
                float headFillLift = neckSkinBlend * (1.0 - browMaskFace * 0.7 - lashMaskFace * 0.85) * 0.024;
                // v84 adult portrait: slightly lower flat ambient on the head so bone structure reads through key/fill form shading
                // The separate rolled eyelid strip has its own lash-root weight in the pigment channel.
                if (uPortraitDetail > 0.5 && isHeadRegion > 0.5 && uMeshSurfaceFlags.w < 0.5) {
                    float rimY = ((vRestPos.y - 6.39) * 0.99595 + (vRestPos.z - uBetaV5Flags.z) * 0.08988) / 1.254;
                    float tightline = max(smoothstep(0.014, 0.22, pigment), smoothstep(0.042, 0.062, rimY));
                    float lowerRim = (1.0 - tightline) * smoothstep(0.03, 0.17, wetness);
                    albedo = mix(albedo, uSkinShadow * vec3(0.98, 0.80, 0.79), 0.46 * lowerRim);
                    albedo *= 1.0 - vec3(0.76, 0.82, 0.83) * tightline;
                }
                float v84HeadSkin = isHeadRegion * uMeshSurfaceFlags.w * uBetaV81Flags.w;
                vec3 ambient = mix(albedo * (0.19 - 0.035 * v84HeadSkin + headFillLift + 0.055 * submentalJawClean + 0.08 * (N.y * 0.5 + 0.5)), albedo * (0.19 + headFillLift + 0.055 * submentalJawClean + 0.08 * (N.y * 0.5 + 0.5)), uHeadOriginal);
                vec3 keyColor = vec3(1.04, 0.96, 0.91);
                vec3 fillColor = vec3(0.96, 0.93, 0.92);
                float faceSssTrim = 1.0 - neckSkinBlend * (1.0 - mucosa) * 0.14;
                vec3 specColor = mix(
                    vec3(1.0, 0.96, 0.94),
                    mix(albedo * 1.35 + vec3(0.18, 0.13, 0.12), vec3(1.0, 0.91, 0.87), 0.52),
                    max(0.42 * labiaInnerMask, 0.32 * innerSheenW)
                );
                // Neutral high-IOR dielectric fluid clear-coat reflection color (un-tinted glossy liquid surface)
                vec3 fluidCoatColor = vec3(1.0, 0.985, 0.975);

                // Refined head facial skin (not lips): matte down the broad skin highlight (owner: too shiny / waxy)
                // Recover the turning of the cheek in side light. The warm diffuse tail
                // remains in shadow while the harder key reflection falls away under hair.
                if (uPortraitDetail > 0.5 && portraitSkin > 0.0) {
                    float plane = smoothstep(-0.32, 0.93, NdotL1);
                    diffKeyRGB *= 1.0 + portraitSkin * mix(vec3(-0.23, -0.29, -0.30), vec3(0.10, 0.08, 0.08), plane);
                    diffFillRGB *= 1.0 - portraitSkin * (0.08 + 0.23 * uLightMode);
                }
                // Roll the key over the body and let the opposite contour fall
                // into fill. Retain the existing palette and light directions.
                // Slightly stronger modelling at wide angles without sharpening pores.
                float bodyPlane = smoothstep(-0.34, 0.94, NdotL1);
                float formContrast = mix(0.95, 1.16, smoothstep(0.005, 0.018, pixelSpan));
                float shadedBody = bodySkin * formContrast;
                // Warm the terminator and retain cool fill on the shadow side.
                diffKeyRGB *= 1.0 + contourSkin * (bodyPlane - 0.48) * vec3(0.09, 0.15, 0.18);
                diffFillRGB *= 1.0 + contourSkin * vec3(-0.055, -0.045, -0.018);
                diffKeyRGB *= 1.0 + shadedBody * mix(vec3(-0.19, -0.23, -0.24), vec3(0.09, 0.075, 0.075), bodyPlane);
                diffFillRGB *= 1.0 - shadedBody * (0.065 + 0.16 * uLightMode);
                rimLight *= 1.0 - bodySkin * (0.28 + 0.35 * (1.0 - skinContactAo));
                // Soft skylight reflected from the top of the clavicle.
                diffKeyRGB *= 1.0 + 0.135 * collarCrest * smoothstep(-0.05, 0.75, NdotL1);
                float skinSpec = (1.0 - lowerFaceSkin * 0.77) * (1.0 - 0.73 * hairOcclusion);
                float refinedFaceMatte = v84HeadSkin * (1.0 - uHeadOriginal) * (1.0 - smoothstep(0.08, 0.30, mucosa));
                vec3 lit = ambient * coloredAo +
                           albedo * (diffKeyRGB * (0.78 + neckSkinBlend * 0.05) * keyColor + diffFillRGB * (0.22 + neckSkinBlend * 0.03) * fillColor + vec3(0.105, 0.100, 0.096) * submentalJawClean) * (vec3(0.26) + 0.74 * coloredAo) +
                           sssTint * (terminator * 0.36 * faceSssTrim + grazingTrans * 0.19 + thinTransmit * (0.22 + 0.20 * uLightMode)) * coloredAo +
                           specColor * skinSpec * (broadSpec * (1.0 - 0.45 * refinedFaceMatte) + wetSharpSpec + moistGrazingSheen) * (0.30 + 0.70 * fullAo) +
                           fluidCoatColor * (viscousClearCoat + viscousFresnel + trickleBeadGlint) * (0.36 + 0.64 * fullAo) +
                           mix(uSkinBase, vec3(1.0, 0.96, 0.93), 0.28) * velvetWrap * (0.45 + 0.55 * fullAo) +
                           mix(uSkinBase, sssTint, 0.46) * rimLight;
                // v84 living facial sebum sheen: broad soft dielectric lobe everywhere on facial skin + tighter
                // T-zone / cheekbone / lip highlights (matches the soft photographic gloss of the portrait reference)
                if (v84HeadSkin > 0.01 && uHeadOriginal < 0.5) {
                    // Refined: a little less base sheen on the cheeks, a little more on the T-zone and zygoma tops
                    float sheenZone = clamp(0.30 + faceSatinZone * 0.90, 0.0, 1.0) * (1.0 - hairCoverage);
                    float lipGloss = smoothstep(0.08, 0.30, mucosa) * (1.0 - smoothstep(0.55, 0.80, mucosa));
                    // Separate the softer skin highlight from the tighter glints on the lips.
                    float faceBroad = pow(NdotH1, 22.0) * 0.035 * sheenZone * (1.0 - lipGloss);
                    float lipRefinedR5 = uBetaV81Flags.w * (1.0 - uHeadOriginal);
                    float faceTight = pow(NdotH1, 96.0) * (0.078 * faceSatinZone * (1.0 - lipGloss) + mix(0.090, 0.030, lipRefinedR5) * lipGloss);
                    // Round 5 (Refined): small, localized wet glints instead of an even cosmetic gloss
                    if (lipMoistR5 > 0.0001) {
                        faceTight += pow(NdotH1, 140.0) * 0.34 * lipMoistR5 * lipRefinedR5;
                    }
                    if (uPortraitDetail > 0.5) {
                        // Regional roughness follows the existing grain, independent of pigment.
                        float oil = (0.55 + 1.1 * facePoreSpecMod) * (0.87 + 0.26 * nMid);
                        faceTight *= 1.0 - 0.80 * hairOcclusion;
                        if (faceTZone > 0.0001) {
                            faceTight += pow(NdotH1, 43.0) * 0.19 * faceTZone * oil * (1.0 - hairOcclusion);
                        }
                        if (cheekBoneZone > 0.0001 && portraitSkin > 0.0001) {
                            faceBroad += pow(NdotH1, 12.0) * cheekBoneZone * 0.068 * portraitSkin;
                        }
                        faceBroad *= 1.7 * oil * skinSpec;
                        if (lipMoistR5 > 0.0001) {
                            faceTight += pow(NdotH1, 54.0) * 0.18 * lipMoistR5;
                        }
                        // The rim shades the recessed floor, even under the frontal exam light.
                        if (nostrilDepth > 0.0001) {
                            lit *= 1.0 - vec3(0.68, 0.80, 0.82) * nostrilDepth;
                            faceTight *= 1.0 - nostrilDepth;
                            faceBroad *= 1.0 - nostrilDepth;
                        }
                    }
                    float faceFillSheen = pow(NdotH2, 30.0) * 0.005 * sheenZone;
                    lit += vec3(1.0, 0.97, 0.95) * (faceBroad + faceTight + faceFillSheen) * (0.35 + 0.65 * fullAo) * v84HeadSkin;
                }

                // Soft warm subsurface glow right under active fingertip touch
                if (uTouchIntensity > 0.005) {
                    float dTouch = length(vWorldPos.xy - uTouchPos);
                    float glowMask = exp(-dTouch * dTouch * 14.0) * uTouchIntensity;
                    lit += uTouchColor * glowMask * 0.28;
                }

                if (uVaginalCanal.x < 0.0) {
                    // Beta canal: light reaches the walls less the deeper they lie, and what returns is rose-red, not orange.
                    float cd = clamp((uVaginalCanal.w - vRestPos.z) / 0.45, 0.0, 1.0);
                    lit *= mix(vec3(1.0), mix(vec3(0.98, 0.92, 1.03), vec3(0.40, 0.24, 0.30), smoothstep(0.04, 0.9, cd)), smoothstep(0.0, 0.04, cd));
                }
                if (uSpecLight.w > 0.0) {
                    // Speculum light: a cool-white beam down the canal, lighting the walls and cervix past the shadow
                    vec3 toL = uSpecLight.xyz - vWorldPos;
                    float dL = length(toL);
                    toL /= max(dL, 1e-4);
                    float beam = smoothstep(0.55, 0.92, dot(-toL, uSpecLightDir));
                    float wrapL = max(dot(N, toL), 0.0) * 0.8 + 0.2;
                    lit += albedo * vec3(1.0, 0.97, 0.93) * beam * wrapL * uSpecLight.w * 1.5 / (1.0 + dL * dL * 6.0);
                }
                // Balanced photographic filmic tone mapping with gentle warm highlight saturation preservation
                vec3 mapped = lit / (lit + vec3(0.76));
                mapped = pow(clamp(mapped * 1.32, 0.0, 1.0), vec3(1.01));
                float mappedLuma = dot(mapped, vec3(0.299, 0.587, 0.114));
                mapped = clamp(mix(vec3(mappedLuma), mapped, 1.03), 0.0, 1.0);

                if (uDiagWeightHeatmap > 0.5 && (vMat.x < 0.85 || uDiagWeightHeatmap > 2.2)) {
                    float hw = clamp(vMat.w, 0.0, 1.0);
                    vec3 c0 = vec3(0.08, 0.16, 0.48);
                    vec3 c1 = vec3(0.06, 0.62, 0.78);
                    vec3 c2 = vec3(0.16, 0.78, 0.32);
                    vec3 c3 = vec3(0.94, 0.82, 0.14);
                    vec3 c4 = vec3(0.92, 0.20, 0.16);
                    vec3 hCol = (hw < 0.25) ? mix(c0, c1, hw * 4.0)
                        : (hw < 0.50) ? mix(c1, c2, (hw - 0.25) * 4.0)
                        : (hw < 0.75) ? mix(c2, c3, (hw - 0.50) * 4.0)
                        : mix(c3, c4, (hw - 0.75) * 4.0);
                    float shade = 0.36 + 0.64 * max(NdotL1, 0.0);
                    if (uDiagWeightHeatmap < 1.5) {
                        float iso = min(min(abs(hw - 0.25), abs(hw - 0.50)), abs(hw - 0.75));
                        float isoLine = 1.0 - smoothstep(0.008, 0.018, iso);
                        mapped = mix(hCol * shade, vec3(1.0), isoLine * 0.78);
                    } else {
                        mapped = hCol * shade;
                    }
                }

                float outAlpha = (uArchAlphaPass > 1.5) ? archAlpha : 1.0;
                gl_FragColor = vec4(mapped, outAlpha);
                #else
                gl_FragColor = vec4(0.0);
                #endif
            }
        """
    }
}
// AI Studio sync refresh 2026-12-22
