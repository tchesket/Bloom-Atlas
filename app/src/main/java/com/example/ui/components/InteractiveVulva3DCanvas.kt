package com.example.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.ai.BlossomActionType
import com.example.data.ai.BlossomEmotion
import com.example.data.ai.BlossomTalkUiState
import com.example.data.ai.OpenAiKeyStatus
import com.example.data.model.AnatomyPart
import com.example.data.model.SensitivityTier
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Vulva soft-tissue elasticity Beta slider helpers (Version 21.0):
 *  - `0f` = OFF / exact pre-elastic baseline
 *  - `0.69f` = default and maximum (+69% elastic resistance -> 0.31 max spread)
 */
internal const val VULVA_ELASTIC_DEFAULT_RESISTANCE = 0.69f
internal const val VULVA_ELASTIC_MAX_RESISTANCE = 0.69f
internal const val VULVA_ELASTIC_CURVE_REF = 0.40f
/** The highest resistance over [VULVA_ELASTIC_CURVE_REF]: where the elastic curves stop growing stiffer. */
internal const val VULVA_ELASTIC_MAX_NORM = VULVA_ELASTIC_MAX_RESISTANCE / VULVA_ELASTIC_CURVE_REF

/**
 * Peak physiological sequence timings (v23.0):
 *  - Trigger at 136 BPM -> 8-second pre-event (autonomous 136->152 BPM climb, continuous ramping
 *    vibration, green slowly pulsating HR HUD, desynchronized higher-frequency restless leg &
 *    planted-foot knee movement trending from closer together -> wide stance at t = 8s, plus subtle
 *    building toe/finger/arm tension)
 *  - Followed by 16-second dramatic peak episode (tight thigh-squeeze slam -> smooth part open to
 *    default 0f -> 40%-slower legs mixing planted-foot knee shifting with whole-leg sweeps & shakes,
 *    60%-slower dramatic head arcs, 4s eyelid closure -> rapid irregular blinking, mouth opening
 *    right at start with organic breath modulation, subtle toe wiggling + finger curling + arm
 *    shifting, and high-intensity high-frequency irregular pulsing vibration)
 *  - Followed by post-peak recovery sighs and fast HR cooldown stopping cleanly at 125 BPM.
 */
internal const val PEAK_EPISODE_TRIGGER_BPM = 136f
internal const val PEAK_PRE_EVENT_DURATION_MS = 8_000L
internal const val PEAK_PRE_EVENT_TARGET_BPM = 152f
internal const val PEAK_EPISODE_DURATION_MS = 16_000L
internal const val PEAK_EYELID_CLOSE_DURATION_MS = 4_000L
internal const val PEAK_LEG_SLAM_SHUT_TARGET = -0.84f
internal const val PEAK_KNEE_SLAM_SQUEEZE = -1.12f
internal const val PEAK_LEG_PART_OPEN_DURATION_MS = 1_250
internal const val PEAK_LEG_FINAL_EASE_MS = 2_400L
internal const val PEAK_PRE_EVENT_WIDE_STANCE = 0.94f
internal const val PEAK_RECOVERY_FLOOR_BPM = 125f
internal const val PEAK_FAST_RECOVERY_DURATION_MS = 6_000L
internal const val PEAK_POST_125_HOLD_DURATION_MS = 15_000L
internal const val PEAK_WETNESS_RETURN_DURATION_MS = 30_000L
internal const val HR_WETNESS_AT_136_NORM = 0.37f / 0.40f
internal const val CLITORAL_ENGORGEMENT_AT_136 = 0.27f
internal const val CLITORAL_ENGORGEMENT_PEAK_MAX = 0.50f

/**
 * Resolves side-arm pose transitions cleanly:
 * - Setting both arms to spread labia automatically upgrades to the regular 2-handed
 *   "Ask Blossom to Spread" pose rather than two simultaneous upside-down-V poses.
 * - Changing one arm out of 2-handed spread cleanly transitions the other arm to 1-hand V-spread
 *   so independent side controls remain intuitive, while toggling 2-hand spread OFF drops both.
 */
internal fun resolveSideArmPoseTransition(
    currentLeft: BlossomArmPose,
    currentRight: BlossomArmPose,
    currentTwoHandActive: Boolean,
    isLeft: Boolean,
    targetPose: BlossomArmPose
): Triple<BlossomArmPose, BlossomArmPose, Boolean> {
    if (targetPose == BlossomArmPose.SPREAD_LABIA_2H) {
        return Triple(BlossomArmPose.SPREAD_LABIA_2H, BlossomArmPose.SPREAD_LABIA_2H, true)
    }
    val wasTwoHand = currentTwoHandActive ||
        currentLeft == BlossomArmPose.SPREAD_LABIA_2H ||
        currentRight == BlossomArmPose.SPREAD_LABIA_2H
    if (targetPose == BlossomArmPose.SPREAD_LABIA_1H_V) {
        val otherSpreading = if (isLeft) {
            currentRight == BlossomArmPose.SPREAD_LABIA_1H_V ||
                currentRight == BlossomArmPose.SPREAD_LABIA_2H ||
                wasTwoHand
        } else {
            currentLeft == BlossomArmPose.SPREAD_LABIA_1H_V ||
                currentLeft == BlossomArmPose.SPREAD_LABIA_2H ||
                wasTwoHand
        }
        if (otherSpreading) {
            return Triple(BlossomArmPose.SPREAD_LABIA_2H, BlossomArmPose.SPREAD_LABIA_2H, true)
        }
    }
    if (wasTwoHand) {
        return if (isLeft) {
            val nextRight = if (currentRight == BlossomArmPose.SPREAD_LABIA_2H) {
                BlossomArmPose.SPREAD_LABIA_1H_V
            } else {
                currentRight
            }
            Triple(targetPose, nextRight, false)
        } else {
            val nextLeft = if (currentLeft == BlossomArmPose.SPREAD_LABIA_2H) {
                BlossomArmPose.SPREAD_LABIA_1H_V
            } else {
                currentLeft
            }
            Triple(nextLeft, targetPose, false)
        }
    }
    return if (isLeft) {
        Triple(targetPose, currentRight, false)
    } else {
        Triple(currentLeft, targetPose, false)
    }
}

/** Autonomous heart rate ramp during the 8-second pre-event delay (136 -> 152 BPM regardless of touch). */
internal fun computePreEventHeartRateBpm(startBpm: Float, elapsedMs: Long): Float {
    val start = startBpm.coerceIn(PEAK_EPISODE_TRIGGER_BPM, PEAK_PRE_EVENT_TARGET_BPM)
    val u = (elapsedMs.toFloat() / PEAK_PRE_EVENT_DURATION_MS.toFloat()).coerceIn(0f, 1f)
    return (start + (PEAK_PRE_EVENT_TARGET_BPM - start) * u)
        .coerceIn(PEAK_EPISODE_TRIGGER_BPM, PEAK_PRE_EVENT_TARGET_BPM)
}

/**
 * Normalized `[0..1]` heart-rate arousal curve between resting (66 BPM -> 0) and event trigger (136 BPM -> 1).
 * Monotonically smooth so vaginal wetness and clitoral engorgement build naturally as heart rate climbs.
 */
internal fun computeHeartRateArousalFraction(heartRateBpm: Float): Float {
    val span = (PEAK_EPISODE_TRIGGER_BPM - VulvaGlTextureView.RESTING_HEART_RATE_BPM).coerceAtLeast(1f)
    val hrT = ((heartRateBpm - VulvaGlTextureView.RESTING_HEART_RATE_BPM) / span).coerceIn(0f, 1f)
    return (hrT * (0.80f + 0.20f * hrT)).coerceIn(0f, 1f)
}

/**
 * Evaluates Blossom's dynamic physiological vaginal wetness in `[0..1]` (scaled by `betaV3PeakWetnessIntensity`,
 * default 0.40f):
 *  - Outside/before the 136 BPM event: linked smoothly to live `heartRateBpm`, climbing from 0.0 at 66 BPM
 *    up to `0.37 / 0.40 = 0.925` at 136 BPM (reaching the previous 37% max right at 136 BPM).
 *  - During the 8s pre-event (136 -> 152 BPM): surges smoothly to `1.0` (40% effective wetness).
 *  - During the 16s main event (152 BPM): remains pinned at maximum (`1.0` = 40% effective wetness).
 *  - After the main event ends: gradually merges back down onto the live heart-rate floor over ~30 seconds.
 */
internal fun computeArousalWetness(
    preEventActive: Boolean,
    preEventElapsedMs: Long,
    preStartWetness: Float,
    peakEpisodeActive: Boolean,
    decayElapsedMs: Long,
    hasActiveDecay: Boolean,
    heartRateBpm: Float = VulvaGlTextureView.RESTING_HEART_RATE_BPM
): Float {
    val hrFloor = (HR_WETNESS_AT_136_NORM * computeHeartRateArousalFraction(heartRateBpm)).coerceIn(0f, 1f)
    return when {
        peakEpisodeActive -> 1f
        preEventActive -> {
            val start = max(preStartWetness.coerceIn(0f, 1f), hrFloor)
            val u = (preEventElapsedMs.toFloat() / PEAK_PRE_EVENT_DURATION_MS.toFloat()).coerceIn(0f, 1f)
            // v36.0 Dramatic concave surge during the 8s pre-event so soaking/dripping wetness builds rapidly
            val inv = 1f - u
            val dramaticRamp = (1f - inv * inv * (0.35f + 0.65f * inv)).coerceIn(0f, 1f)
            (start + (1f - start) * dramaticRamp).coerceIn(0f, 1f)
        }
        hasActiveDecay -> {
            val u = (decayElapsedMs.toFloat() / PEAK_WETNESS_RETURN_DURATION_MS.toFloat()).coerceIn(0f, 1f)
            // Smooth ease-out physiological return back onto the live HR floor over ~30s
            val remain = 1f - u
            val smooth = (remain * remain * (3f - 2f * remain)).coerceIn(0f, 1f)
            (hrFloor + (1f - hrFloor) * smooth).coerceIn(0f, 1f)
        }
        else -> hrFloor
    }
}

/**
 * Evaluates Blossom's HR-linked clitoral glans engorgement fraction (`0.00` = rest, `0.27` = +27% at 136 BPM,
 * `0.60` = +60% peak during the 152 BPM main event).
 */
internal fun computeClitoralEngorgement(
    preEventActive: Boolean,
    preEventElapsedMs: Long,
    preStartEngorgement: Float,
    peakEpisodeActive: Boolean,
    decayElapsedMs: Long,
    hasActiveDecay: Boolean,
    heartRateBpm: Float = VulvaGlTextureView.RESTING_HEART_RATE_BPM
): Float {
    val hrFloor = (CLITORAL_ENGORGEMENT_AT_136 * computeHeartRateArousalFraction(heartRateBpm))
        .coerceIn(0f, CLITORAL_ENGORGEMENT_AT_136)
    return when {
        peakEpisodeActive -> CLITORAL_ENGORGEMENT_PEAK_MAX
        preEventActive -> {
            val start = max(preStartEngorgement.coerceIn(0f, CLITORAL_ENGORGEMENT_PEAK_MAX), hrFloor)
            val u = (preEventElapsedMs.toFloat() / PEAK_PRE_EVENT_DURATION_MS.toFloat()).coerceIn(0f, 1f)
            val inv = 1f - u
            val dramaticRamp = (1f - inv * inv * (0.35f + 0.65f * inv)).coerceIn(0f, 1f)
            (start + (CLITORAL_ENGORGEMENT_PEAK_MAX - start) * dramaticRamp)
                .coerceIn(0f, CLITORAL_ENGORGEMENT_PEAK_MAX)
        }
        hasActiveDecay -> {
            val u = (decayElapsedMs.toFloat() / PEAK_WETNESS_RETURN_DURATION_MS.toFloat()).coerceIn(0f, 1f)
            val remain = 1f - u
            val smooth = (remain * remain * (3f - 2f * remain)).coerceIn(0f, 1f)
            (hrFloor + (CLITORAL_ENGORGEMENT_PEAK_MAX - hrFloor) * smooth)
                .coerceIn(0f, CLITORAL_ENGORGEMENT_PEAK_MAX)
        }
        else -> hrFloor
    }
}

/**
 * Evaluates Blossom's left & right toe scrunch/wiggle targets (`-1..+1`, negative = plantarflexion
 * toe curl/scrunch) across the 8-second pre-event (`u in 0..1`).
 * Early pre-event shows subtle restless fidgeting; the final ~3.6 seconds right before the main
 * event curl both feet progressively into a tight, slightly asymmetric toe scrunch.
 */
internal fun computePreEventToeScrunchTargets(uRaw: Float): Pair<Float, Float> {
    val u = uRaw.coerceIn(0f, 1f)
    val tau = (2.0 * Math.PI).toFloat()
    val buildEnv = smoothStepPose(0.08f, 0.72f, u)
    // Early gentle restless toe fidgeting that yields to deep scrunch right before climax
    val fidgetL = (sin(tau * 5.2f * u + 0.5f) * 0.22f + sin(tau * 9.4f * u) * 0.08f) * buildEnv
    val fidgetR = (sin(tau * 6.4f * u + 2.1f) * 0.22f + sin(tau * 10.8f * u + 1.1f) * 0.08f) * buildEnv
    // Deep pre-climax toe scrunch curling tightly in over the last ~3.6s (L slightly leads R)
    val scrunchEnvL = smoothStepPose(0.54f, 0.90f, u)
    val scrunchEnvR = smoothStepPose(0.58f, 0.94f, u)
    val tremorL = sin(tau * 11.5f * u + 0.3f) * 0.06f * scrunchEnvL
    val tremorR = sin(tau * 12.8f * u + 1.9f) * 0.06f * scrunchEnvR
    val targetL = (fidgetL * (1f - scrunchEnvL * 0.85f) - 0.93f * scrunchEnvL + tremorL).coerceIn(-1f, 0.45f)
    val targetR = (fidgetR * (1f - scrunchEnvR * 0.85f) - 0.91f * scrunchEnvR + tremorR).coerceIn(-1f, 0.45f)
    return Pair(targetL, targetR)
}

internal data class PeakToeScrunchEvent(
    val delayBeforeMs: Long,
    val curlInMs: Int,
    val holdMs: Long,
    val releaseMs: Int,
    val scrunchAmp: Float, // negative in [-1.0..-0.68] for deep plantarflexion toe scrunch
    val releaseTarget: Float, // relaxed/slightly-curled release in [-0.22..+0.08]
    val rightLagMs: Long
)

/**
 * Generates an eye-closure-inspired cadence of sustained & spaced toe scrunches across the 16s
 * main event, driven by an independent RNG so timing is organic and NOT locked to `eyeBlink`:
 *  - Initial sustained deep toe scrunch (~2.6–4.1s hold) seamlessly continuing the late pre-event curl
 *  - Followed by spaced 600–1600ms long scrunches and occasional 320–580ms tense curls
 */
internal fun buildPeakToeScrunchEvents(
    rng: kotlin.random.Random,
    totalDurationMs: Long
): List<PeakToeScrunchEvent> {
    if (totalDurationMs <= 900L) return emptyList()
    val events = mutableListOf<PeakToeScrunchEvent>()
    var cursorMs = 0L

    // Initial sustained deep scrunch (mirrors the sustained eye closure feel without syncing to it)
    val initialHoldMs = (2_650L + rng.nextInt(1_450)).coerceAtMost((totalDurationMs - 900L).coerceAtLeast(800L))
    val initialReleaseMs = 300 + rng.nextInt(140)
    events.add(
        PeakToeScrunchEvent(
            delayBeforeMs = 0L,
            curlInMs = 180 + rng.nextInt(90),
            holdMs = initialHoldMs,
            releaseMs = initialReleaseMs,
            scrunchAmp = -(0.93f + rng.nextFloat() * 0.07f),
            releaseTarget = -0.14f + rng.nextFloat() * 0.20f,
            rightLagMs = (55 + rng.nextInt(125)).toLong()
        )
    )
    cursorMs += 240L + initialHoldMs + initialReleaseMs

    var longScrunchCount = 0
    while (cursorMs < totalDurationMs - 1_150L) {
        val waitMs = (760 + rng.nextInt(980)).toLong()
        val isLongScrunch = longScrunchCount < 2 || (longScrunchCount < 3 && rng.nextFloat() < 0.55f)
        val holdMs = if (isLongScrunch) {
            longScrunchCount++
            (650 + rng.nextInt(920)).toLong() // 650..1570ms sustained curl
        } else {
            (320 + rng.nextInt(280)).toLong() // 320..600ms tense curl
        }
        val curlInMs = 200 + rng.nextInt(140)
        val releaseMs = 260 + rng.nextInt(180)
        val projectedEnd = cursorMs + waitMs + curlInMs + holdMs + releaseMs
        if (projectedEnd > totalDurationMs - 320L) break
        events.add(
            PeakToeScrunchEvent(
                delayBeforeMs = waitMs,
                curlInMs = curlInMs,
                holdMs = holdMs,
                releaseMs = releaseMs,
                scrunchAmp = if (isLongScrunch) {
                    -(0.84f + rng.nextFloat() * 0.16f)
                } else {
                    -(0.68f + rng.nextFloat() * 0.22f)
                },
                releaseTarget = -0.16f + rng.nextFloat() * 0.22f,
                rightLagMs = (65 + rng.nextInt(150)).toLong()
            )
        )
        cursorMs = projectedEnd
    }
    return events
}

/**
 * Evaluates desynchronized, higher-frequency restless pre-event leg spread targets
 * `(leftLegSpread, rightLegSpread)` across `u in 0..1` (0..8s).
 *
 * Unlike a uniform mirror-locked sway, left and right legs move at irrational frequency ratios and
 * offset phases with layered higher-frequency restless quivers/hitches growing in amplitude over
 * time, while following a clear macro trend from closer together (drawing tighter than manual
 * `-0.30f` even from `+1.0f`) progressively outward into a wide stance (`+0.94f, +0.94f`) at `u = 1`.
 */
internal fun computePreEventLegTargets(
    startLeft: Float,
    startRight: Float,
    uRaw: Float,
    dirSign: Float = 1f
): Pair<Float, Float> {
    val u = uRaw.coerceIn(0f, 1f)
    val tau = (2.0 * Math.PI).toFloat()

    // Macro stance trend: draw legs closer together early (~ -0.46f) then gradually open wider
    // across u = 0.20..0.84 before opening cleanly into wide stance (+0.94f) at u = 1.0
    val drawCloser = smoothStepPose(0.00f, 0.22f, u)
    val openTrend = smoothStepPose(0.24f, 0.86f, u)
    val macroBase = (-0.46f) + (0.48f - (-0.46f)) * openTrend

    // Growing restlessness envelope (tapers cleanly to 0 into the final wide stance)
    val wideBlend = smoothStepPose(0.82f, 1.00f, u)
    val restlessEnv = (0.20f + 0.80f * smoothStepPose(0.06f, 0.78f, u)) * (1f - wideBlend)

    // Left leg: independent slow shift + mid restless wave + high-frequency irregular quiver (~1.4-2.5 Hz)
    val lSlow = sin(tau * (1.85f * u + 0.35f * u * u) + 0.35f) * 0.24f
    val lMid = sin(tau * (4.70f * u) + 1.10f) * 0.14f
    val lHigh = (sin(tau * (11.8f * u) + 0.65f) * 0.085f +
        sin(tau * (19.3f * u) + 2.15f) * 0.055f) * (0.65f + 0.35f * sin(tau * 2.9f * u))
    val offsetL = (lSlow + lMid + lHigh) * restlessEnv * dirSign

    // Right leg: irrational frequency ratios & phase offsets so L and R are genuinely desynchronized
    val rSlow = sin(tau * (2.53f * u + 0.42f * u * u) + 2.15f) * 0.25f
    val rMid = sin(tau * (6.15f * u) + 3.40f) * 0.14f
    val rHigh = (sin(tau * (14.6f * u) + 2.75f) * 0.085f +
        sin(tau * (23.7f * u) + 0.90f) * 0.055f) * (0.65f + 0.35f * sin(tau * 3.6f * u + 1.4f))
    val offsetR = (rSlow + rMid + rHigh) * restlessEnv * (-dirSign)

    val rawL = (macroBase + offsetL).coerceIn(BlossomSdfBodyBuilder.PEAK_MIN_LEG_SPREAD, 1f)
    val rawR = (macroBase + offsetR).coerceIn(BlossomSdfBodyBuilder.PEAK_MIN_LEG_SPREAD, 1f)

    // Seamless blend in from starting leg placement over the first ~14% (~1.1s)
    val blendIn = smoothStepPose(0f, 0.14f, u) * (0.35f + 0.65f * drawCloser)
    val easedL = startLeft + (rawL - startLeft) * blendIn
    val easedR = startRight + (rawR - startRight) * blendIn

    val finalL = (easedL + (PEAK_PRE_EVENT_WIDE_STANCE - easedL) * wideBlend)
        .coerceIn(BlossomSdfBodyBuilder.PEAK_MIN_LEG_SPREAD, 1f)
    val finalR = (easedR + (PEAK_PRE_EVENT_WIDE_STANCE - easedR) * wideBlend)
        .coerceIn(BlossomSdfBodyBuilder.PEAK_MIN_LEG_SPREAD, 1f)
    return Pair(finalL, finalR)
}

/**
 * Evaluates independent planted-foot knee/upper-leg shift targets `(leftKneeShift, rightKneeShift)`
 * across `u in 0..1` during the 8-second pre-event: knees fidget and press subtly inward early,
 * weave independently with higher-frequency restless micro-shifts, and taper cleanly back to `0f`
 * right at `u = 1.0` so the wide stance precedes the thigh-squeeze slam cleanly.
 */
internal fun computePreEventKneeShiftTargets(
    uRaw: Float,
    dirSign: Float = 1f
): Pair<Float, Float> {
    val u = uRaw.coerceIn(0f, 1f)
    val tau = (2.0 * Math.PI).toFloat()
    val envIn = smoothStepPose(0.03f, 0.18f, u)
    val envOut = 1f - smoothStepPose(0.82f, 1.00f, u)
    val env = envIn * envOut
    val earlyPress = -0.34f * (1f - smoothStepPose(0.18f, 0.62f, u))

    val kL = earlyPress + dirSign * (
        sin(tau * (2.95f * u) + 0.55f) * 0.34f +
            sin(tau * (9.40f * u) + 1.80f) * 0.16f +
            sin(tau * (16.7f * u) + 0.40f) * 0.08f
        )
    val kR = earlyPress - dirSign * (
        sin(tau * (3.73f * u) + 2.40f) * 0.34f +
            sin(tau * (11.3f * u) + 0.70f) * 0.16f +
            sin(tau * (20.1f * u) + 2.90f) * 0.08f
        )
    return Pair(
        (kL * env).coerceIn(-0.92f, 0.85f),
        (kR * env).coerceIn(-0.92f, 0.85f)
    )
}

/**
 * Choreography specification for a single post-squeeze leg pulse during the 16-second peak event.
 * Keeps left and right excursions unequal, mixes smaller partial reopenings with 1–2 strong later
 * surges, and staggers when one knee begins its reopening or inward return relative to the other.
 */
internal data class PeakLegPulseSpec(
    val isStrongSurge: Boolean,
    val isSmallReopening: Boolean,
    val plantedFeet: Boolean,
    val openSpreadL: Float,
    val openSpreadR: Float,
    val openKneeL: Float,
    val openKneeR: Float,
    val openDurL: Int,
    val openDurR: Int,
    val openLagLMs: Long,
    val openLagRMs: Long,
    val closeSpreadL: Float,
    val closeSpreadR: Float,
    val closeKneeL: Float,
    val closeKneeR: Float,
    val closeDurL: Int,
    val closeDurR: Int,
    val closeLagLMs: Long,
    val closeLagRMs: Long,
    val clinchHoldMs: Long
)

/**
 * Generates the post-squeeze leg pulse sequence for the 16-second peak episode.
 *
 * Preserves the dramatic first thigh-squeeze slam and its timing against the head tilt, then varies
 * the subsequent pulses so they avoid uniform equal-distance back-and-forth symmetry:
 *  - Includes smaller partial reopenings alongside wider asymmetric swings.
 *  - Staggers lead/lag knee starts (`~160..390ms`) so one knee occasionally begins its return later.
 *  - Intersperses two strong later surges (Pulses 3 & 5) instead of a predictable linear fade.
 */
internal fun buildLaterPeakLegPulses(rng: kotlin.random.Random): List<PeakLegPulseSpec> {
    fun randRange(minVal: Float, maxVal: Float): Float = minVal + rng.nextFloat() * (maxVal - minVal)
    fun assignAsym(leadLeft: Boolean, leadVal: Float, trailVal: Float): Pair<Float, Float> =
        if (leadLeft) Pair(leadVal, trailVal) else Pair(trailVal, leadVal)

    val pulses = ArrayList<PeakLegPulseSpec>(6)
    var leadLeft = rng.nextBoolean()

    // Pulse 1 (immediately after first squeeze): smaller partial reopening (feet lightly planted),
    // uneven L/R opening distance, and a noticeable delayed return on one knee
    run {
        val plantedFootL = randRange(-0.22f, 0.08f)
        val plantedFootR = randRange(-0.22f, 0.08f)
        val (oKL, oKR) = assignAsym(leadLeft, randRange(0.02f, 0.22f), randRange(-0.34f, -0.10f))
        val (cKL, cKR) = assignAsym(!leadLeft, randRange(-0.84f, -0.66f), randRange(-0.62f, -0.44f))
        val openLag = (150 + rng.nextInt(130)).toLong()
        val closeLag = (220 + rng.nextInt(150)).toLong()
        pulses += PeakLegPulseSpec(
            isStrongSurge = false,
            isSmallReopening = true,
            plantedFeet = true,
            openSpreadL = plantedFootL,
            openSpreadR = plantedFootR,
            openKneeL = oKL,
            openKneeR = oKR,
            openDurL = 680 + rng.nextInt(220),
            openDurR = 720 + rng.nextInt(240),
            openLagLMs = if (leadLeft) 0L else openLag,
            openLagRMs = if (leadLeft) openLag else 0L,
            closeSpreadL = plantedFootL,
            closeSpreadR = plantedFootR,
            closeKneeL = cKL,
            closeKneeR = cKR,
            closeDurL = 560 + rng.nextInt(200),
            closeDurR = 600 + rng.nextInt(220),
            closeLagLMs = if (leadLeft) closeLag else 0L,
            closeLagRMs = if (leadLeft) 0L else closeLag,
            clinchHoldMs = (80 + rng.nextInt(70)).toLong()
        )
    }

    // Pulse 2: asymmetric whole-leg + knee reopening (one leg swings noticeably wider than the other)
    // followed by a staggered inward return
    leadLeft = !leadLeft
    run {
        val (oSL, oSR) = assignAsym(leadLeft, randRange(0.36f, 0.62f), randRange(-0.08f, 0.18f))
        val (oKL, oKR) = assignAsym(leadLeft, randRange(0.28f, 0.56f), randRange(-0.20f, 0.14f))
        val (cSL, cSR) = assignAsym(leadLeft, randRange(-0.46f, -0.26f), randRange(-0.28f, -0.10f))
        val (cKL, cKR) = assignAsym(leadLeft, randRange(-0.78f, -0.58f), randRange(-0.56f, -0.36f))
        val openLag = (120 + rng.nextInt(140)).toLong()
        val closeLag = (210 + rng.nextInt(165)).toLong()
        pulses += PeakLegPulseSpec(
            isStrongSurge = false,
            isSmallReopening = false,
            plantedFeet = false,
            openSpreadL = oSL,
            openSpreadR = oSR,
            openKneeL = oKL,
            openKneeR = oKR,
            openDurL = 760 + rng.nextInt(260),
            openDurR = 780 + rng.nextInt(260),
            openLagLMs = if (leadLeft) 0L else openLag,
            openLagRMs = if (leadLeft) openLag else 0L,
            closeSpreadL = cSL,
            closeSpreadR = cSR,
            closeKneeL = cKL,
            closeKneeR = cKR,
            closeDurL = 620 + rng.nextInt(220),
            closeDurR = 650 + rng.nextInt(220),
            closeLagLMs = if (leadLeft) closeLag else 0L,
            closeLagRMs = if (leadLeft) 0L else closeLag,
            clinchHoldMs = (95 + rng.nextInt(80)).toLong()
        )
    }

    // Pulse 3 — STRONG LATER SURGE #1: asymmetric opening into a deep, emphatic thigh/knee squeeze
    leadLeft = !leadLeft
    run {
        val (oSL, oSR) = assignAsym(leadLeft, randRange(0.42f, 0.70f), randRange(0.14f, 0.36f))
        val (oKL, oKR) = assignAsym(leadLeft, randRange(0.36f, 0.64f), randRange(0.06f, 0.30f))
        val (cSL, cSR) = assignAsym(leadLeft, randRange(-0.78f, -0.62f), randRange(-0.70f, -0.54f))
        val (cKL, cKR) = assignAsym(leadLeft, randRange(-1.08f, -0.94f), randRange(-1.02f, -0.88f))
        val openLag = (170 + rng.nextInt(150)).toLong()
        val closeLag = (120 + rng.nextInt(110)).toLong()
        pulses += PeakLegPulseSpec(
            isStrongSurge = true,
            isSmallReopening = false,
            plantedFeet = false,
            openSpreadL = oSL,
            openSpreadR = oSR,
            openKneeL = oKL,
            openKneeR = oKR,
            openDurL = 740 + rng.nextInt(240),
            openDurR = 760 + rng.nextInt(240),
            openLagLMs = if (leadLeft) 0L else openLag,
            openLagRMs = if (leadLeft) openLag else 0L,
            closeSpreadL = cSL,
            closeSpreadR = cSR,
            closeKneeL = cKL,
            closeKneeR = cKR,
            closeDurL = 520 + rng.nextInt(180),
            closeDurR = 540 + rng.nextInt(180),
            closeLagLMs = if (leadLeft) 0L else closeLag,
            closeLagRMs = if (leadLeft) closeLag else 0L,
            clinchHoldMs = (175 + rng.nextInt(85)).toLong()
        )
    }

    // Pulse 4: restrained planted-foot knee pulse with a clearly smaller partial reopening and
    // pronounced lag on the trailing knee's return
    run {
        val plantedFootL = randRange(-0.18f, 0.16f)
        val plantedFootR = randRange(-0.18f, 0.16f)
        val (oKL, oKR) = assignAsym(!leadLeft, randRange(-0.04f, 0.18f), randRange(-0.38f, -0.14f))
        val (cKL, cKR) = assignAsym(leadLeft, randRange(-0.76f, -0.58f), randRange(-0.56f, -0.38f))
        val openLag = (190 + rng.nextInt(160)).toLong()
        val closeLag = (240 + rng.nextInt(155)).toLong()
        pulses += PeakLegPulseSpec(
            isStrongSurge = false,
            isSmallReopening = true,
            plantedFeet = true,
            openSpreadL = plantedFootL,
            openSpreadR = plantedFootR,
            openKneeL = oKL,
            openKneeR = oKR,
            openDurL = 620 + rng.nextInt(200),
            openDurR = 660 + rng.nextInt(220),
            openLagLMs = if (!leadLeft) 0L else openLag,
            openLagRMs = if (!leadLeft) openLag else 0L,
            closeSpreadL = plantedFootL,
            closeSpreadR = plantedFootR,
            closeKneeL = cKL,
            closeKneeR = cKR,
            closeDurL = 580 + rng.nextInt(200),
            closeDurR = 620 + rng.nextInt(220),
            closeLagLMs = if (leadLeft) closeLag else 0L,
            closeLagRMs = if (leadLeft) 0L else closeLag,
            clinchHoldMs = (85 + rng.nextInt(75)).toLong()
        )
    }

    // Pulse 5 — STRONG LATER SURGE #2: prevents a predictable linear fade with a second unmistakable
    // deep late squeeze and staggered release
    leadLeft = !leadLeft
    run {
        val (oSL, oSR) = assignAsym(leadLeft, randRange(0.32f, 0.56f), randRange(0.04f, 0.24f))
        val (oKL, oKR) = assignAsym(leadLeft, randRange(0.28f, 0.54f), randRange(-0.06f, 0.20f))
        val (cSL, cSR) = assignAsym(leadLeft, randRange(-0.72f, -0.52f), randRange(-0.60f, -0.42f))
        val (cKL, cKR) = assignAsym(leadLeft, randRange(-1.04f, -0.88f), randRange(-0.92f, -0.76f))
        val openLag = (180 + rng.nextInt(150)).toLong()
        val closeLag = (150 + rng.nextInt(140)).toLong()
        pulses += PeakLegPulseSpec(
            isStrongSurge = true,
            isSmallReopening = false,
            plantedFeet = false,
            openSpreadL = oSL,
            openSpreadR = oSR,
            openKneeL = oKL,
            openKneeR = oKR,
            openDurL = 780 + rng.nextInt(240),
            openDurR = 800 + rng.nextInt(240),
            openLagLMs = if (leadLeft) 0L else openLag,
            openLagRMs = if (leadLeft) openLag else 0L,
            closeSpreadL = cSL,
            closeSpreadR = cSR,
            closeKneeL = cKL,
            closeKneeR = cKR,
            closeDurL = 560 + rng.nextInt(200),
            closeDurR = 590 + rng.nextInt(200),
            closeLagLMs = if (leadLeft) 0L else closeLag,
            closeLagRMs = if (leadLeft) closeLag else 0L,
            clinchHoldMs = (155 + rng.nextInt(80)).toLong()
        )
    }

    // Pulse 6: softer small partial reopening & gentle staggered tuck leading naturally into the final settle
    leadLeft = !leadLeft
    run {
        val plantedFootL = randRange(-0.14f, 0.14f)
        val plantedFootR = randRange(-0.14f, 0.14f)
        val (oKL, oKR) = assignAsym(leadLeft, randRange(-0.06f, 0.16f), randRange(-0.28f, -0.08f))
        val (cKL, cKR) = assignAsym(!leadLeft, randRange(-0.54f, -0.36f), randRange(-0.36f, -0.20f))
        val openLag = (170 + rng.nextInt(140)).toLong()
        val closeLag = (220 + rng.nextInt(150)).toLong()
        pulses += PeakLegPulseSpec(
            isStrongSurge = false,
            isSmallReopening = true,
            plantedFeet = true,
            openSpreadL = plantedFootL,
            openSpreadR = plantedFootR,
            openKneeL = oKL,
            openKneeR = oKR,
            openDurL = 680 + rng.nextInt(200),
            openDurR = 720 + rng.nextInt(200),
            openLagLMs = if (leadLeft) 0L else openLag,
            openLagRMs = if (leadLeft) openLag else 0L,
            closeSpreadL = plantedFootL,
            closeSpreadR = plantedFootR,
            closeKneeL = cKL,
            closeKneeR = cKR,
            closeDurL = 640 + rng.nextInt(200),
            closeDurR = 680 + rng.nextInt(200),
            closeLagLMs = if (leadLeft) closeLag else 0L,
            closeLagRMs = if (leadLeft) 0L else closeLag,
            clinchHoldMs = 70L
        )
    }

    return pulses
}

internal fun vulvaElasticPullScale(resistance: Float): Float {
    val r = resistance.coerceIn(0f, VULVA_ELASTIC_MAX_RESISTANCE)
    return 1f - r * 0.85f
}

internal fun vulvaElasticMaxSpread(resistance: Float): Float {
    val r = resistance.coerceIn(0f, VULVA_ELASTIC_MAX_RESISTANCE)
    return 1f - r
}

internal fun vulvaElasticHoodMax(resistance: Float): Float {
    val r = resistance.coerceIn(0f, VULVA_ELASTIC_MAX_RESISTANCE)
    return 1f - r * 0.70f
}

internal fun vulvaElasticSpringStiffness(resistance: Float): Float {
    val r = resistance.coerceIn(0f, VULVA_ELASTIC_MAX_RESISTANCE)
    return Spring.StiffnessLow * (1f + r * 1.25f)
}


internal data class PeakVibrationChunk(
    val timings: LongArray,
    val amplitudes: IntArray,
    val totalMs: Long
)

/**
 * Generates an irregular chunk of deeper, heavier climax vibration pulses (~1/3 the original
 * fast-pulse cadence, ~3x pulse period, pushed to peak motor amplitude 248..255 so hardware
 * vibration actuators reach full mechanical spin-up on every beat).
 */
internal fun buildPeakVibrationChunk(
    rng: kotlin.random.Random,
    remainingMs: Long
): PeakVibrationChunk {
    val pulseCount = 3 + rng.nextInt(3) // 3..5 pulses per chunk (~0.7–1.2s)
    val timingsList = ArrayList<Long>(pulseCount * 2)
    val ampsList = ArrayList<Int>(pulseCount * 2)
    var chunkMs = 0L
    for (p in 0 until pulseCount) {
        val onMs = (84 + rng.nextInt(76)).toLong() // 84..159ms (~3x longer than 26..53ms)
        val pauseRoll = rng.nextFloat()
        val offMs = when {
            pauseRoll < 0.22f -> (44 + rng.nextInt(40)).toLong()   // 44..83ms
            pauseRoll < 0.38f -> (170 + rng.nextInt(95)).toLong()  // 170..264ms
            else -> (68 + rng.nextInt(76)).toLong()                // 68..143ms
        }
        if (chunkMs + onMs > remainingMs) break
        val amp = 248 + rng.nextInt(8) // 248..255 hardware maximum amplitude
        timingsList.add(onMs)
        ampsList.add(amp)
        chunkMs += onMs
        if (chunkMs + offMs <= remainingMs) {
            timingsList.add(offMs)
            ampsList.add(0)
            chunkMs += offMs
        }
    }
    return PeakVibrationChunk(
        timings = timingsList.toLongArray(),
        amplitudes = ampsList.toIntArray(),
        totalMs = chunkMs
    )
}

private enum class CameraAnglePreset(
    val label: String,
    val yawDeg: Float,
    val pitchDeg: Float,
    val zoom: Float
) {
    EXAM_FRONT("Exam View", 0f, 5f, 1.02f),
    FULL_LEGS("Wide View", 0f, 6f, 0.72f),
    UPPER_BODY("Chest & Face", 0f, 8f, 0.34f),
    FACE_CLOSE("Face", 0f, 4f, 0.72f),
    CLOSE_UP("Macro", 0f, 3f, 1.56f),
    LEFT_34("3/4 Left", -30f, 10f, 0.92f),
    RIGHT_34("3/4 Right", 30f, 10f, 0.92f),
    LOW_ANGLE("Low Angle", 0f, -24f, 1.02f);

    fun resolveCamera(
        blossomBodyEnabled: Boolean,
        allFours: Boolean = false,
        examAngle: Boolean = false,
        allFoursPlacement: Boolean = false,
        sitUpAngle: Float = 0f,
        pelvisJoint: Boolean = false,
        freeBlend: Float = -1f,
        freePose: FreeLegPose? = null,
        lying: LyingBend? = null
    ): VulvaCamera3D {
        if (!blossomBodyEnabled) {
            return VulvaCamera3D(yawDeg = yawDeg, pitchDeg = pitchDeg, zoom = zoom)
        }
        if (pelvisJoint && !allFours && (this == EXAM_FRONT || this == CLOSE_UP || this == LOW_ANGLE)) {
            // The pelvis joint turns her pelvis toward her feet ([PelvisJoint]): look at the vulva from her feet along
            // that turn, aimed where it has gone. Low Angle drops a little less, onto the anus.
            val base = resolveCamera(blossomBodyEnabled = true)
            val t = PelvisJoint.onBack(base.targetX, base.targetY, base.targetZ)
            val drop = if (this == LOW_ANGLE) 30f else PelvisJoint.ANGLE * (180f / PI.toFloat())
            return base.copy(pitchDeg = base.pitchDeg - drop, targetY = t[1], targetZ = t[2])
        }
        if (allFoursPlacement && !allFours && (this == EXAM_FRONT || this == CLOSE_UP || this == LOW_ANGLE)) {
            // The all-fours placement on her back ([OnBackTilt.allFoursPlacement]) faces the vulva toward her feet,
            // turned by the all-fours pitch: look at it from her feet along that turn, aimed where it has gone. Low
            // Angle drops less, so it still looks up her body.
            val base = resolveCamera(blossomBodyEnabled = true)
            val t = AllFoursPelvis.surface(base.targetX, base.targetY, base.targetZ)
            val drop = if (this == LOW_ANGLE) PLACEMENT_LOW_ANGLE_DROP_DEG else AllFoursPelvis.PITCH * (180f / PI.toFloat())
            return base.copy(pitchDeg = base.pitchDeg - drop, targetY = t[1], targetZ = t[2])
        }
        if (examAngle && !allFours && (this == EXAM_FRONT || this == CLOSE_UP || this == LOW_ANGLE)) {
            // The on-back exam angle turns the vulva toward her feet ([OnBackTilt]): look at it from her feet, as on
            // an exam table, aimed where the turn has taken it. Low Angle drops a little less, onto the anus.
            val base = resolveCamera(blossomBodyEnabled = true, allFours = false, examAngle = false)
            val t = OnBackTilt.surface(base.targetX, base.targetY, base.targetZ)
            val drop = if (this == LOW_ANGLE) 30f else OnBackTilt.ANGLE * (180f / PI.toFloat())
            return base.copy(pitchDeg = base.pitchDeg - drop, targetY = t[1], targetZ = t[2])
        }
        if (allFours) {
            // The vulva on all fours, where the all-fours pelvis mounts it; with the pelvis joint, moved as much as the
            // joint's trunk blend moves the skin there ([PelvisJoint.allFoursTrunk]).
            val vy = AllFoursPelvis.mountY(-0.12f, 0.05f)
            val vz = AllFoursPelvis.mountZ(-0.12f, 0.05f)
            val shift = if (!pelvisJoint) floatArrayOf(0f, 0f, 0f) else {
                // In a free pose, moved as much as the free pose's blend moves the skin there ([PelvisJoint.freePose]).
                val t = if (freeBlend >= 0f) PelvisJoint.freePose(0f, -0.12f, 0.05f, 0f, -0.12f, 0.05f, freeBlend)
                else PelvisJoint.allFoursTrunk(0f, -0.12f, 0.05f, 0f, -0.12f, 0.05f)
                // Its lower back turns and tips her pelvis ([FreeBack.pelvis]).
                if (freeBlend >= 0f) freePose?.back?.pelvis(t[0], t[1], t[2], t)
                val o = AllFoursPelvis.surface(0f, -0.12f, 0.05f)
                floatArrayOf(t[0] - o[0], t[1] - o[1], t[2] - o[2])
            }
            return when (this) {
                EXAM_FRONT -> VulvaCamera3D(yawDeg = 0f, pitchDeg = -3f, zoom = 0.88f, targetX = shift[0], targetY = vy + shift[1], targetZ = vz + shift[2], allFours = true)
                FULL_LEGS -> VulvaCamera3D(yawDeg = -34f, pitchDeg = 12f, zoom = 0.165f, targetY = 1.95f, targetZ = 0.85f, allFours = true)
                UPPER_BODY -> VulvaCamera3D(yawDeg = -88f, pitchDeg = 6f, zoom = 0.185f, targetY = 2.20f, targetZ = 0.90f, allFours = true)
                FACE_CLOSE -> VulvaCamera3D(yawDeg = 166f, pitchDeg = -4f, zoom = 0.72f, targetY = 6.35f, targetZ = -0.60f, allFours = true)
                CLOSE_UP -> VulvaCamera3D(yawDeg = 0f, pitchDeg = -3f, zoom = 1.48f, targetX = shift[0], targetY = vy + shift[1], targetZ = vz + shift[2], allFours = true)
                LEFT_34 -> VulvaCamera3D(yawDeg = -46f, pitchDeg = 8f, zoom = 0.18f, targetY = 1.40f, targetZ = 0.60f, allFours = true)
                RIGHT_34 -> VulvaCamera3D(yawDeg = 46f, pitchDeg = 8f, zoom = 0.18f, targetY = 1.40f, targetZ = 0.60f, allFours = true)
                LOW_ANGLE -> VulvaCamera3D(yawDeg = 0f, pitchDeg = -36f, zoom = 0.62f, targetY = -0.08f, targetZ = 0.20f, allFours = true)
            }
        }
        // Sitting up ([SitUpBend]) or with her lower back bent ([LyingBend]), the views of her upper body move with her;
        // those of her vulva and legs stay.
        val view = when (this) {
            EXAM_FRONT -> VulvaCamera3D(yawDeg = 0f, pitchDeg = 5f, zoom = 1.02f, targetY = 0.02f, targetZ = 0.08f)
            FULL_LEGS -> VulvaCamera3D(yawDeg = 0f, pitchDeg = 13f, zoom = 0.140f, targetY = 1.05f, targetZ = -0.62f)
            UPPER_BODY -> VulvaCamera3D(yawDeg = 0f, pitchDeg = 6f, zoom = 0.37f, targetY = 4.54f, targetZ = -0.82f)
            FACE_CLOSE -> VulvaCamera3D(yawDeg = 0f, pitchDeg = 4f, zoom = 0.80f, targetY = 6.40f, targetZ = -0.82f)
            CLOSE_UP -> VulvaCamera3D(yawDeg = 0f, pitchDeg = 3f, zoom = 1.56f, targetY = 0.04f, targetZ = 0.08f)
            LEFT_34 -> VulvaCamera3D(yawDeg = -46f, pitchDeg = 17f, zoom = 0.160f, targetY = 1.05f, targetZ = -0.62f)
            RIGHT_34 -> VulvaCamera3D(yawDeg = 46f, pitchDeg = 17f, zoom = 0.160f, targetY = 1.05f, targetZ = -0.62f)
            LOW_ANGLE -> VulvaCamera3D(yawDeg = 0f, pitchDeg = -28f, zoom = 0.32f, targetY = -0.24f, targetZ = 0.04f)
        }
        return SitUpBend.follow(lying?.follow(view) ?: view, sitUpAngle)
    }

    private companion object {
        /** How much further Low Angle looks up from her feet with the all-fours placement on her back. */
        const val PLACEMENT_LOW_ANGLE_DROP_DEG = 34f
    }
}

/**
 * Computes responsive camera framing adjustments accounting for viewport aspect ratio,
 * orientation (portrait vs landscape), foldable/expanded screen width, and active UI overlays
 * (right-aligned floating panels or bottom talk input overlay) without altering FOV.
 */
internal fun computeResponsiveCameraFraming(
    base: VulvaCamera3D,
    aspect: Float,
    viewportWidthDp: Float,
    hasFloatingPanelOpen: Boolean,
    hasBottomOverlay: Boolean = false,
    isFullBody: Boolean = true
): VulvaCamera3D {
    val safeAspect = aspect.coerceIn(0.45f, 2.40f)
    // Narrow cover/split screens pull back horizontally; wide landscape/foldable screens pull back vertically
    val aspectZoomScale = when {
        safeAspect < 0.82f -> (safeAspect / 0.86f).coerceIn(0.76f, 1.0f)
        safeAspect > 1.05f -> (1.0f / sqrt(safeAspect / 0.98f)).coerceIn(0.78f, 1.0f)
        else -> 1.0f
    }
    val foldableComfortScale = if (viewportWidthDp >= 600f) 0.94f else 1.0f
    val minZoom = if (isFullBody) 0.10f else 0.42f
    val adjustedZoom = (base.zoom * aspectZoomScale * foldableComfortScale).coerceIn(minZoom, 1.95f)

    // Subtle pan shift so right-aligned floating panels or bottom talk overlay don't occlude Blossom
    val panelXSign = if (base.allFours && cos(Math.toRadians(base.yawDeg.toDouble())) >= 0.0) -1f else 1f
    val panelTargetXShift = if (hasFloatingPanelOpen && viewportWidthDp < 720f) {
        (0.115f / adjustedZoom.coerceIn(0.18f, 1.60f)).coerceIn(0.06f, 0.46f) * panelXSign
    } else {
        0f
    }
    val bottomTargetYShift = if (hasBottomOverlay && !base.allFours) {
        -(0.085f / adjustedZoom.coerceIn(0.22f, 1.60f)).coerceIn(0.04f, 0.36f)
    } else {
        0f
    }

    return base.copy(
        zoom = adjustedZoom,
        targetX = (base.targetX + panelTargetXShift).coerceIn(-2.4f, 2.4f),
        targetY = (base.targetY + bottomTargetYShift).coerceIn(-3.2f, 8.2f)
    )
}

/**
 * Computes a responsive 3D viewport height that scales with the container's aspect ratio so
 * passport-shaped foldables, landscape windows, and standard phones all fit the full 3D viewport
 * together with the first two rows of options underneath without clipping.
 */
internal fun computeResponsiveViewportHeight(
    availableWidth: Dp,
    availableHeight: Dp
): Dp {
    val contentWidth = (availableWidth - 32.dp).coerceAtLeast(220.dp)
    val portraitDefaultHeight = contentWidth / 0.86f
    // Reserve room for top padding + Row 1 (Camera/Actions/Items/Light) +
    // Row 2 (Full Body/Chest & Face/Face/Macro/3-4 Left) + inter-row gaps + bottom margin.
    val reservedForTwoOptionRows = 146.dp
    val maxFittingHeight = (availableHeight - reservedForTwoOptionRows).coerceAtLeast(240.dp)
    return minOf(portraitDefaultHeight, maxFittingHeight)
}

internal fun cameraFovPerspectiveLabel(fovDeg: Float): String = when {
    fovDeg < 30f -> "Telephoto"
    fovDeg < 37f -> "Portrait"
    fovDeg <= 46f -> "Natural"
    fovDeg <= 58f -> "Wide"
    else -> "Ultra-Wide"
}

internal const val MOUTH_HOLD_ACTIVATION_MS = 280L

internal data class PeakBlinkEvent(
    val delayBeforeMs: Long,
    val isLongBlink: Boolean,
    val closeMs: Int,
    val holdMs: Long,
    val openMs: Int,
    val amp: Float
)

/**
 * Generates the post-hold eyelid blink schedule for the remaining duration of the 16-second peak
 * episode after the initial 4-second sustained eye closure ([PEAK_EYELID_CLOSE_DURATION_MS]).
 *
 * Compared to the earlier rapid flutter-burst cadence (~15–20+ blinks over 12s), this cuts blink
 * frequency by ~60% (roughly 5–7 calm, unhurried blinks over ~11.6s, eliminating rapid double/triple
 * flutter spam) and mixes in 2–3 expressive "long blinks" where Blossom closes her eyes for
 * 500–1500 ms before reopening.
 */
internal fun buildPostHoldPeakBlinkEvents(
    rng: kotlin.random.Random,
    remainingMs: Long
): List<PeakBlinkEvent> {
    if (remainingMs < 500L) return emptyList()
    val events = ArrayList<PeakBlinkEvent>(8)
    val desiredLongBlinks = 2 + rng.nextInt(2) // 2 or 3 long blinks across the ~12s window
    // Choose well-spaced slots (0-based) for long blinks so they never clump back-to-back
    val longSlots = when (desiredLongBlinks) {
        2 -> if (rng.nextBoolean()) setOf(1, 4) else setOf(2, 4)
        else -> setOf(1, 3, 5)
    }

    var elapsed = 0L
    var idx = 0
    while (elapsed < remainingMs - 450L && idx < 8) {
        val delayBefore = if (idx == 0) {
            (620 + rng.nextInt(460)).toLong() // 620..1079ms open eyes right after 4s shut period
        } else {
            (920 + rng.nextInt(760)).toLong() // 920..1679ms calm inter-blink pause (~60% fewer blinks)
        }
        val isLong = idx in longSlots
        val closeMs = if (isLong) 78 + rng.nextInt(28) else 56 + rng.nextInt(24)
        val rawHoldMs = if (isLong) {
            (500 + rng.nextInt(1001)).toLong() // 500..1500ms inclusive long blink
        } else {
            (24 + rng.nextInt(34)).toLong()
        }
        val openMs = if (isLong) 175 + rng.nextInt(80) else 115 + rng.nextInt(48)

        val budgetAfterDelay = remainingMs - (elapsed + delayBefore)
        if (budgetAfterDelay < closeMs + openMs + 60L) break

        val holdMs = if (isLong) {
            val maxHold = budgetAfterDelay - closeMs - openMs
            if (maxHold < 500L) {
                // Too little time left for a true 500..1500ms long blink -> emit a clean short blink instead
                (24 + rng.nextInt(30)).toLong().coerceAtMost(maxHold.coerceAtLeast(20L))
            } else {
                rawHoldMs.coerceAtMost(maxHold)
            }
        } else {
            rawHoldMs.coerceAtMost((budgetAfterDelay - closeMs - openMs).coerceAtLeast(18L))
        }
        val actualIsLong = holdMs in 500L..1500L
        events.add(
            PeakBlinkEvent(
                delayBeforeMs = delayBefore,
                isLongBlink = actualIsLong,
                closeMs = closeMs,
                holdMs = holdMs,
                openMs = openMs,
                amp = if (actualIsLong) 1f else (0.94f + rng.nextFloat() * 0.06f)
            )
        )
        elapsed += delayBefore + closeMs + holdMs + openMs
        idx++
    }
    return events
}

private data class Pointer3DTrack(
    var lastPos: Offset,
    val startPos: Offset,
    val startNorm: Offset,
    val zone: TouchTargetZone = TouchTargetZone.NONE,
    val vulvaFrame: ProjectedVulvaFrame? = null,
    val isLowerMouthChin: Boolean = false,
    val isLowerLegFoot: Boolean = false,
    var footDrag: FootDrag = FootDrag.Pending,
    var armDragging: Boolean = false,
    val legExtendScreenDir: Offset = Offset(0f, 1f),
    /** Where a unit of the touched breast's drag offset moves it on screen ([TouchHitResult.breastDragAxes]). */
    val breastDragAxes: FloatArray? = null,
    var lastSnappedArmPose: BlossomArmPose? = null,
    var headModeLocked: Boolean = false,
    var mouthHoldActive: Boolean = false,
    var mouthHoldJob: Job? = null,
    /** Screen travel of the butt plug base over its full draw-out when this touch landed on the base, else null. */
    val plugTravel: Offset? = null,
    var plugHoldActive: Boolean = false,
    var plugHoldJob: Job? = null,
    /** Screen travel of the speculum's grip over its full insertion when this touch landed on it, else null. */
    val specTravel: Offset? = null,
    var specHoldActive: Boolean = false,
    var specHoldJob: Job? = null,
    /** When the finger went down (a short, still press on the vibrator is a tap). */
    val downMs: Long = System.currentTimeMillis(),
    /** The labia pull this finger holds: side 0 left, 1 right, and which of that side's two pulls; -1 for none yet. */
    var pullSide: Int = -1,
    var pullSlot: Int = -1
)

/** Tampon: well in past this insertion, pulled out below this one; each such pull-out adds this much blood. */
private const val TAMPON_WELL_IN = 0.35f
private const val TAMPON_PULLED_OUT = 0.05f
private const val TAMPON_STAIN_PER_PULL = 0.22f

/** Her stroke with the vibrator or dildo: insertion it swings about and how far, and its pace (strokes a second). */
private const val TOY_STROKE_MID = 0.74f
private const val TOY_STROKE_AMP = 0.26f
private const val TOY_STROKE_HZ_START = 0.55f
private const val TOY_STROKE_HZ_END = 1.25f
private const val TOY_STROKE_RAMP_SEC = 25f

/** Moans: a touch counts as sensitive from this stimulus level; she must have been touched so within this long, with
 *  her heart rate at least this. */
private const val TOUCH_MOAN_SENSITIVE_LEVEL = 0.40f
private const val TOUCH_MOAN_HOLD_MS = 1600L
private const val TOUCH_MOAN_MIN_BPM = 100f

/** Her mouth with a moan: how far it opens (least, and more with a stronger moan), and how early it starts. */
private const val MOAN_MOUTH_MIN = 0.16f
private const val MOAN_MOUTH_RANGE = 0.30f
private const val MOAN_MOUTH_LEAD_MS = 60L

/** The other hand while one works a toy: how long between changes, and how long a rub or a hold lasts. */
private const val OTHER_HAND_WAIT_MIN_MS = 5000L
private const val OTHER_HAND_WAIT_JITTER_MS = 7000L
private const val OTHER_HAND_HOLD_MIN_MS = 6000L
private const val OTHER_HAND_HOLD_JITTER_MS = 9000L

/** Watching herself: head pitch and gaze at the most, how long between looks, and how long she looks. */
private const val WATCH_HEAD_PITCH = 0.85f
private const val WATCH_GAZE_DOWN = 0.55f
private const val WATCH_WAIT_MIN_MS = 3000L
private const val WATCH_WAIT_JITTER_MS = 7000L
private const val WATCH_HOLD_MIN_MS = 1800L
private const val WATCH_HOLD_JITTER_MS = 4200L

/** "Urinate": how long a full puddle takes to form, and how long it takes to soak away. */
private const val URINE_PUDDLE_FILL_SEC = 6.5f
private const val URINE_SOAK_SEC = 30f
/** "Creampie": how long wiping it away takes. */
private const val CREAMPIE_WIPE_SEC = 1.2f
/** The penis: how long after coming before he can again, and how far drawn back before it seeps out of her. */
private const val PENIS_REFRACTORY_MS = 6000L
/** How often the phone's hum is renewed while he is worked (ms), and how long each slice of it lasts (ms). */
private const val PENIS_BUZZ_EVERY_MS = 100L
private const val PENIS_BUZZ_SLICE_MS = 130L
/** After he comes the pulses play out undisturbed by the hum (ms). */
private const val PENIS_COME_HAPTIC_QUIET_MS = 1700L
/** How long a spurt takes across the gap from a tip out in front of her (s), and how long the spurts and the drop
 * at his tip are shown after he starts to come (s). */
private const val PENIS_SPURT_FLIGHT_SEC = 0.10f
private const val PENIS_SPURT_SHOW_SEC = 20f
/** How long a moan asked for by a cervix push is left to play before her usual sounds pick up again (ms). */
private const val CERVIX_MOAN_HOLD_MS = 2200L

@Composable
fun InteractiveVulva3DCanvas(
    parts: List<AnatomyPart>,
    selectedPartId: String,
    showLabels: Boolean,
    hapticsEnabled: Boolean,
    holdOpen: Boolean,
    resetTrigger: Int,
    toneIndex: Int,
    onSelectPart: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSelectTone: (Int) -> Unit = {},
    maxViewportHeight: Dp = Dp.Unspecified,
    showExtraBetaOptions: Boolean = false,
    showAdvancedRenderingOptions: Boolean = false,
    sessionState: BlossomViewportSessionState = remember { BlossomViewportSessionState() },
    freeMovementAlpha: Boolean = false,
    poseByDragging: Boolean = true,
    talkAlphaEnabled: Boolean = false,
    talkVoiceEnabled: Boolean = true,
    talkLlmProvider: com.example.data.ai.BlossomLlmProvider = com.example.data.ai.BlossomLlmProvider.OPENAI,
    openAiKeyStatus: OpenAiKeyStatus = OpenAiKeyStatus.SAVED,
    talkState: BlossomTalkUiState = BlossomTalkUiState(),
    onSendTalkMessage: (String) -> Unit = {},
    onRetryTalkMessage: () -> Unit = {},
    onDismissTalkBubble: () -> Unit = {},
    onToggleTalkVoice: () -> Unit = {},
    onSetTalkListening: (Boolean, String) -> Unit = { _, _ -> },
    onSetTalkSpeaking: (Boolean) -> Unit = {},
    onShowTalkNotice: (String) -> Unit = {}
) {
    val isPreviewOrTest = LocalInspectionMode.current ||
        Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
    var glUnavailable by remember { mutableStateOf(false) }

    if (isPreviewOrTest || glUnavailable) {
        InteractiveVulvaCanvas(
            parts = parts,
            selectedPartId = selectedPartId,
            showLabels = showLabels,
            hapticsEnabled = hapticsEnabled,
            holdOpen = holdOpen,
            resetTrigger = resetTrigger,
            toneIndex = toneIndex,
            onSelectPart = onSelectPart,
            modifier = modifier
        )
        return
    }

    val context = LocalContext.current
    val composeHaptic = LocalHapticFeedback.current
    val hapticsEngine = remember(context) { AnatomyHapticsEngine(context) }
    val peakAudioEngine = remember(context) { BlossomPeakAudioEngine(context) }
    val coroutineScope = rememberCoroutineScope()

    val tone = VulvaToneStyles[toneIndex.coerceIn(0, VulvaToneStyles.lastIndex)]
    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface

    // 5 live elastic pelvic channels + 4 breast mobility + 2 interactive leg-spread channels
    // All Animatables restore their exact values from sessionState on scroll re-entry (v19.0)
    val leftOuterSpread = remember(sessionState) { Animatable(sessionState.leftOuterSpread) }
    val rightOuterSpread = remember(sessionState) { Animatable(sessionState.rightOuterSpread) }
    val leftInnerOpen = remember(sessionState) { Animatable(sessionState.leftInnerOpen) }
    val rightInnerOpen = remember(sessionState) { Animatable(sessionState.rightInnerOpen) }
    val hoodRetraction = remember(sessionState) { Animatable(sessionState.hoodRetraction) }
    // Experimental vulva: local pull of each side's labia under the finger (model units) and where it was grabbed.
    val leftPullX = remember(sessionState) { Animatable(0f) }
    val leftPullY = remember(sessionState) { Animatable(0f) }
    val rightPullX = remember(sessionState) { Animatable(0f) }
    val rightPullY = remember(sessionState) { Animatable(0f) }
    val leftPullAnchor = remember(sessionState) { Animatable(0f) }
    val rightPullAnchor = remember(sessionState) { Animatable(0f) }
    // A second finger on the same side holds its own pull, so a labium can be stretched in two places at once.
    val leftPull2X = remember(sessionState) { Animatable(0f) }
    val leftPull2Y = remember(sessionState) { Animatable(0f) }
    val rightPull2X = remember(sessionState) { Animatable(0f) }
    val rightPull2Y = remember(sessionState) { Animatable(0f) }
    val leftPull2Anchor = remember(sessionState) { Animatable(0f) }
    val rightPull2Anchor = remember(sessionState) { Animatable(0f) }
    // The four pulls by index (side * 2 + slot: left first, then right).
    val labiaPullXs = remember(sessionState) { arrayOf(leftPullX, leftPull2X, rightPullX, rightPull2X) }
    val labiaPullYs = remember(sessionState) { arrayOf(leftPullY, leftPull2Y, rightPullY, rightPull2Y) }
    val labiaPullAnchors = remember(sessionState) { arrayOf(leftPullAnchor, leftPull2Anchor, rightPullAnchor, rightPull2Anchor) }
    val leftBreastX = remember(sessionState) { Animatable(sessionState.leftBreastX) }
    val leftBreastY = remember(sessionState) { Animatable(sessionState.leftBreastY) }
    val rightBreastX = remember(sessionState) { Animatable(sessionState.rightBreastX) }
    val rightBreastY = remember(sessionState) { Animatable(sessionState.rightBreastY) }
    // Persistent leg-spread, leg-extension & head-turn/nod channels (stay in place until moved again or explicitly reset)
    val leftLegSpread = remember(sessionState) { Animatable(sessionState.leftLegSpread) }
    val rightLegSpread = remember(sessionState) { Animatable(sessionState.rightLegSpread) }
    val leftLegExtend = remember(sessionState) { Animatable(sessionState.leftLegExtend) }
    val rightLegExtend = remember(sessionState) { Animatable(sessionState.rightLegExtend) }
    // Frog-leg exam legs on her back (0 off .. 1 heels together, knees fallen open)
    val frogLegs = remember(sessionState) { Animatable(sessionState.frogLegs) }
    // Sitting partly up on her back (0 flat .. 1 the full 40°, like an exam table's raised backrest): [SitUpBend]
    val sitUp = remember(sessionState) { Animatable(sessionState.sitUp) }
    val headTurn = remember(sessionState) { Animatable(sessionState.headTurn) }
    val headPitch = remember(sessionState) { Animatable(sessionState.headPitch) }
    val manualMouthOpen = remember(sessionState) { Animatable(sessionState.manualMouthOpen) }
    // Butt plug draw-out (0 seated .. 1 bulb in the ring): press-and-hold the base, then drag along its axis
    val buttPlugWithdraw = remember(sessionState) { Animatable(0f) }
    var buttPlugHeld by remember(sessionState) { mutableStateOf(false) }
    // Speculum insertion (0 = tips just past the opening, 1 = at the vault); it stays where it is let go.
    val speculumInsert = remember(sessionState) { Animatable(0f) }
    val canalToyInsert = remember(sessionState) { Animatable(0f) }
    val canalToyBuzz = remember(sessionState) { mutableFloatStateOf(0f) }
    val canalToyStain = remember(sessionState) { mutableFloatStateOf(0f) }
    // Her wetness on the item (0..1) and how much of it has been inside her; the penis's throb as it comes.
    val canalToyWet = remember(sessionState) { mutableFloatStateOf(0f) }
    val canalToyWetReach = remember(sessionState) { mutableFloatStateOf(0f) }
    val canalToyThrob = remember(sessionState) { mutableFloatStateOf(0f) }
    val urineFlow = remember(sessionState) { mutableFloatStateOf(0f) }
    val urinePhase = remember(sessionState) { mutableFloatStateOf(0f) }
    val urinePuddle = remember(sessionState) { mutableFloatStateOf(0f) }
    var urinating by remember(sessionState) { mutableStateOf(false) }
    val creampieAmount = remember(sessionState) { mutableFloatStateOf(0f) }
    val creampieFront = remember(sessionState) { mutableFloatStateOf(0f) }
    val creampiePulse = remember(sessionState) { mutableFloatStateOf(0f) }
    val creampiePhase = remember(sessionState) { mutableFloatStateOf(0f) }
    // Seconds since the penis started to come (its spurts, the drop at its tip), -1 when it is not; and where the
    // semen is (in her, on her).
    val penisSpurtT = remember(sessionState) { mutableFloatStateOf(-1f) }
    val creampieFlow = remember(sessionState) { CreampieFlow() }
    var creampieActive by remember(sessionState) { mutableStateOf(false) }
    // How many loads she has had (up to five stack), for the action's label.
    var creampieLoadCount by remember(sessionState) { mutableIntStateOf(0) }
    // What drives her involuntary leg movements (how much she is being penetrated, 0..1) and a cervix push to kick
    // a twitch (strength, 0 when none waits); a moan asked for by a cervix push while she is otherwise quiet.
    val legDrive = remember(sessionState) { FloatArray(2) }
    var cervixMoanTick by remember(sessionState) { mutableIntStateOf(0) }
    var cervixMoanStrength by remember(sessionState) { mutableFloatStateOf(0f) }
    var toyMoanActive by remember(sessionState) { mutableStateOf(false) }
    var toyMoanIntensity by remember(sessionState) { mutableFloatStateOf(0f) }
    val toyTapClock = remember { LongArray(1) }
    val penisTaps = remember { PenisTapTrigger() }
    var penisTapComeRequests by remember { mutableIntStateOf(0) }
    // Moans: when she was last touched somewhere sensitive (wall clock) and how strongly (decaying); whether a moan
    // may come now (heart rate up and that touch recent) and how intense; her mouth opening with a moan; and how far
    // she has looked down to watch herself.
    val sensitiveTouchMs = remember { LongArray(1) }
    val sensitiveLevel = remember { FloatArray(1) }
    var touchMoanArmed by remember(sessionState) { mutableStateOf(false) }
    var touchMoanIntensity by remember(sessionState) { mutableFloatStateOf(0f) }
    val moanMouth = remember(sessionState) { mutableFloatStateOf(0f) }
    val watchDown = remember(sessionState) { mutableFloatStateOf(0f) }
    var plugMoanActive by remember(sessionState) { mutableStateOf(false) }
    var plugMoanIntensity by remember(sessionState) { mutableFloatStateOf(0f) }
    // Subtle elastic buttock soft-tissue channels + natural interval eyelid blink
    val leftGluteX = remember(sessionState) { Animatable(sessionState.leftGluteX) }
    val leftGluteY = remember(sessionState) { Animatable(sessionState.leftGluteY) }
    val rightGluteX = remember(sessionState) { Animatable(sessionState.rightGluteX) }
    val rightGluteY = remember(sessionState) { Animatable(sessionState.rightGluteY) }
    val initialRestoredBlink = remember(sessionState) {
        BlossomBlinkController.resolveRestoredBlinkValues(
            eyesHeldClosed = sessionState.eyesHeldClosed,
            peakEpisodeActive = sessionState.peakEpisodeActive,
            savedBlinkL = sessionState.eyeBlink,
            savedBlinkR = sessionState.eyeBlinkR
        )
    }
    val eyeBlink = remember(sessionState) { Animatable(initialRestoredBlink.first) }
    val eyeBlinkR = remember(sessionState) { Animatable(initialRestoredBlink.second) }
    // Lifelike Beta (Tab 2) live micro-behavior channels
    val eyeGazeX = remember(sessionState) { Animatable(sessionState.eyeGazeX) }
    val eyeGazeY = remember(sessionState) { Animatable(sessionState.eyeGazeY) }
    val idleHeadTurn = remember(sessionState) { Animatable(sessionState.idleHeadTurn) }
    val idleHeadPitch = remember(sessionState) { Animatable(sessionState.idleHeadPitch) }
    val idleHeadRoll = remember(sessionState) { Animatable(sessionState.idleHeadRoll) }
    val faceWarmth = remember(sessionState) { Animatable(sessionState.faceWarmth) }
    val faceBrow = remember(sessionState) { Animatable(sessionState.faceBrow) }
    val faceLipSoft = remember(sessionState) { Animatable(sessionState.faceLipSoft) }
    val shoulderRelaxL = remember(sessionState) { Animatable(sessionState.shoulderRelaxL) }
    val shoulderRelaxR = remember(sessionState) { Animatable(sessionState.shoulderRelaxR) }
    // Lifelike+ Beta (Tab 3) live micro-behavior channels (all strictly 0f when their respective toggles are OFF)
    val anticipationGazeX = remember(sessionState) { Animatable(sessionState.anticipationGazeX) }
    val anticipationGazeY = remember(sessionState) { Animatable(sessionState.anticipationGazeY) }
    val swallowPhase = remember(sessionState) { Animatable(sessionState.swallowPhase) }
    val settleHeadTurn = remember(sessionState) { Animatable(sessionState.settleHeadTurn) }
    val settleHeadPitch = remember(sessionState) { Animatable(sessionState.settleHeadPitch) }
    val settleHeadRoll = remember(sessionState) { Animatable(sessionState.settleHeadRoll) }
    val settleShoulderL = remember(sessionState) { Animatable(sessionState.settleShoulderL) }
    val settleShoulderR = remember(sessionState) { Animatable(sessionState.settleShoulderR) }
    val settleLegL = remember(sessionState) { Animatable(sessionState.settleLegL) }
    val settleLegR = remember(sessionState) { Animatable(sessionState.settleLegR) }
    val nostrilBreath = remember(sessionState) { Animatable(sessionState.nostrilBreath) }
    val breathLipEase = remember(sessionState) { Animatable(sessionState.breathLipEase) }
    val livingWarmth = remember(sessionState) { Animatable(sessionState.livingWarmth) }
    var posturalSettleTrigger by sessionState.posturalSettleTriggerState
    var lastManualHeadDragMs by sessionState.lastManualHeadDragMsState
    // Unified touch-engagement stimulus & realistic cardio-respiratory heart rate (66..142 BPM, 3× slower rise in v19.0)
    var touchStimulus by sessionState.touchStimulusState
    var lastStimulusTouchMs by sessionState.lastStimulusTouchMsState
    var heartRateBpm by sessionState.heartRateBpmState
    var heartRateSensitivity by sessionState.heartRateSensitivityState
    var heartRateDrive by sessionState.heartRateDriveState
    var lastHeartStimMs by sessionState.lastHeartStimMsState
    val heartPulseScale = remember { Animatable(1f) }
    val heartPillPulseScale = remember { Animatable(1f) }
    // Peak 136 BPM -> 7s Pre-Event -> 12s Peak -> 125 BPM Cooldown channels (persisted across scroll)
    var peakPreEventActive by sessionState.peakPreEventActiveState
    var peakPreEventStartMs by sessionState.peakPreEventStartMsState
    var peakPreEventStartBpm by sessionState.peakPreEventStartBpmState
    var peakEpisodeActive by sessionState.peakEpisodeActiveState
    var peakEpisodeEndMs by sessionState.peakEpisodeEndMsState
    var peakPostCooldownActive by sessionState.peakPostCooldownActiveState
    var peakRecoveryFastEndMs by sessionState.peakRecoveryFastEndMsState
    var peakRecoveryHoldUntilMs by sessionState.peakRecoveryHoldUntilMsState
    var peakRefractoryUntilMs by sessionState.peakRefractoryUntilMsState
    var postPeakSighToken by sessionState.postPeakSighTokenState
    var postPeakSighCount by sessionState.postPeakSighCountState
    var over100AudioArmed by remember(sessionState) { mutableStateOf(false) }
    var arousalWetness by sessionState.arousalWetnessState
    var clitoralEngorgement by sessionState.clitoralEngorgementState
    var sessionLeftFootPlanted by sessionState.leftFootPlantedState
    var sessionRightFootPlanted by sessionState.rightFootPlantedState
    val peakHeadPitch = remember(sessionState) { Animatable(sessionState.peakHeadPitch) }
    val peakHeadTurn = remember(sessionState) { Animatable(sessionState.peakHeadTurn) }
    val peakHeadRoll = remember(sessionState) { Animatable(sessionState.peakHeadRoll) }
    val peakLegShakeL = remember(sessionState) { Animatable(sessionState.peakLegShakeL) }
    val peakLegShakeR = remember(sessionState) { Animatable(sessionState.peakLegShakeR) }
    val peakKneeShiftL = remember(sessionState) { Animatable(sessionState.peakKneeShiftL) }
    val peakKneeShiftR = remember(sessionState) { Animatable(sessionState.peakKneeShiftR) }
    val peakToeWiggleL = remember(sessionState) { Animatable(sessionState.peakToeWiggleL) }
    val peakToeWiggleR = remember(sessionState) { Animatable(sessionState.peakToeWiggleR) }
    val peakArmShiftL = remember(sessionState) { Animatable(sessionState.peakArmShiftL) }
    val peakArmShiftR = remember(sessionState) { Animatable(sessionState.peakArmShiftR) }
    val peakFingerCurlL = remember(sessionState) { Animatable(sessionState.peakFingerCurlL) }
    val peakFingerCurlR = remember(sessionState) { Animatable(sessionState.peakFingerCurlR) }
    val peakMouthOpen = remember(sessionState) { Animatable(sessionState.peakMouthOpen) }
    // Very subtle occasional idle limb micro-movements (zero during active poses, peak episodes, or touch)
    val idleArmShiftL = remember(sessionState) { Animatable(0f) }
    val idleArmShiftR = remember(sessionState) { Animatable(0f) }
    val idleFingerCurlL = remember(sessionState) { Animatable(0f) }
    val idleFingerCurlR = remember(sessionState) { Animatable(0f) }
    val idleLegSpreadL = remember(sessionState) { Animatable(0f) }
    val idleLegSpreadR = remember(sessionState) { Animatable(0f) }
    val idleKneeShiftL = remember(sessionState) { Animatable(0f) }
    val idleKneeShiftR = remember(sessionState) { Animatable(0f) }
    val idleToeWiggleL = remember(sessionState) { Animatable(0f) }
    val idleToeWiggleR = remember(sessionState) { Animatable(0f) }
    // Animated self-spread hand/arm IK pose & independent L/R arm poses (v47.0)
    var blossomSpreadPoseActive by sessionState.blossomSpreadPoseActiveState
    val selfSpreadPose = remember(sessionState) { Animatable(sessionState.selfSpreadPose) }
    var leftArmPose by sessionState.leftArmPoseState
    var rightArmPose by sessionState.rightArmPoseState
    var leftArmActivePose by sessionState.leftArmActivePoseState
    var rightArmActivePose by sessionState.rightArmActivePoseState
    var leftArmFromPose by sessionState.leftArmFromPoseState
    var rightArmFromPose by sessionState.rightArmFromPoseState
    val leftArmProgress = remember(sessionState) { Animatable(sessionState.leftArmProgress) }
    val rightArmProgress = remember(sessionState) { Animatable(sessionState.rightArmProgress) }
    val leftArmTransition = remember(sessionState) { Animatable(sessionState.leftArmTransition) }
    val rightArmTransition = remember(sessionState) { Animatable(sessionState.rightArmTransition) }
    // Her arms on her back as posed by dragging ([BackArm]), and their way back to her ready-made poses.
    val leftBackArm by sessionState.leftBackArmState
    val rightBackArm by sessionState.rightBackArmState
    val backArmReleases = remember(sessionState) { arrayOfNulls<Job>(2) }
    // Her lower back on its way straight again ([LyingBack]).
    val lyingBackRelease = remember(sessionState) { arrayOfNulls<Job>(1) }
    // Her raised legs on their way down onto the bed ([LegRaise]).
    val legRaiseRelease = remember(sessionState) { arrayOfNulls<Job>(1) }
    val clitoralRubAngleState = remember(sessionState) { mutableFloatStateOf(sessionState.clitoralRubAngleRad) }
    val clitoralRubRadiusScaleState = remember(sessionState) { mutableFloatStateOf(sessionState.clitoralRubRadiusScale) }
    var showMovementsMenu by sessionState.showMovementsMenuState
    var eyesHeldClosed by sessionState.eyesHeldClosedState
    var allFoursMode by sessionState.allFoursModeState
    var freeLegPose by sessionState.freeLegPoseState

    // Live Blossom appearance customization: Hair color (default Chestnut Brown), Eye color (default Ocean Blue), Breast size (default Medium), Pubic hair (default Natural 0.45)
    var hairStyleIndex by sessionState.hairStyleIndexState
    var eyeColorIndex by sessionState.eyeColorIndexState
    var breastSize by sessionState.breastSizeState
    var pubicHairAmount by sessionState.pubicHairAmountState
    val hairStyle = BlossomHairStyles[hairStyleIndex.coerceIn(0, BlossomHairStyles.lastIndex)]
    val eyeColor = BlossomEyeColors[eyeColorIndex.coerceIn(0, BlossomEyeColors.lastIndex)]

    // Smooth 3D camera orbit, zoom, target framing, lighting & Blossom full-body state (persisted across scroll disposal)
    var isOrbitMode by sessionState.isOrbitModeState
    var dramaticSideLight by sessionState.dramaticSideLightState
    var showExperimentalLegs by sessionState.showExperimentalLegsState
    val clitoralRubActive = showExperimentalLegs &&
        (leftArmPose == BlossomArmPose.RUB_CLITORIS || rightArmPose == BlossomArmPose.RUB_CLITORIS)
    var showButtPlug by sessionState.showButtPlugState
    var showSpeculum by sessionState.showSpeculumState
    var speculumLightOn by sessionState.speculumLightState
    var canalToy by sessionState.canalToyState
    var vibratorOn by sessionState.vibratorOnState
    var showItemsMenu by sessionState.showItemsMenuState
    // Items menu tab: 0 toys and medical items, 1 clothing
    var itemsTab by remember { mutableStateOf(0) }
    var showBra by sessionState.showBraState
    var peakAudioEnabled by sessionState.peakAudioEnabledState
    var voiceClipSetOrdinal by sessionState.voiceClipSetOrdinalState
    val voiceClipSet = BlossomVoiceClipSet.fromOrdinal(voiceClipSetOrdinal)
    // Buried compatibility toggle: restores exact pre-Beta v1 vulva, seam, neck, and hair appearance
    var showAdvancedRendering by sessionState.showAdvancedRenderingState
    var legacyVulvaMode by sessionState.legacyVulvaModeState
    // Floating always-on-top 3-Tab Beta Lab overlay (v38.0 defaults; gated behind Settings -> Extra Beta Options except Heart Rate HUD):
    //  Tab 0 (Vulva): all anatomical realism toggles ON + sheen 30%, introitus roundness 53%, peak wetness 37%, elasticity 57%, breast boost 45%
    //  Tab 1 (Life):  all 6 lifelike behaviors ON by default
    //  Tab 2 (Life+): all lifelike+ & visual realism toggles ON by default; Heart Rate HUD remains OFF by default
    var showBetaMenu by sessionState.showBetaMenuState
    var betaMenuTab by sessionState.betaMenuTabState
    var betaV3OrganicContinuity by sessionState.betaV3OrganicContinuityState
    var betaV3ContinuityStrength by sessionState.betaV3ContinuityStrengthState
    var betaV3SoftPigmentation by sessionState.betaV3SoftPigmentationState
    var betaV3PigmentStrength by sessionState.betaV3PigmentStrengthState
    var betaV3AnatomicalAsymmetry by sessionState.betaV3AnatomicalAsymmetryState
    var betaV3AsymmetryStrength by sessionState.betaV3AsymmetryStrengthState
    var betaV3RegionalSurfaceDetail by sessionState.betaV3RegionalSurfaceDetailState
    var betaV3SurfaceStrength by sessionState.betaV3SurfaceStrengthState
    var betaV3LabialVestibuleBlend by sessionState.betaV3LabialVestibuleBlendState
    var betaV3LabialBlendStrength by sessionState.betaV3LabialBlendStrengthState
    var betaV3IntricateLabiaFolds by sessionState.betaV3IntricateLabiaFoldsState
    var betaV3LabiaFoldsStrength by sessionState.betaV3LabiaFoldsStrengthState
    var betaV3MedialRootContinuity by sessionState.betaV3MedialRootContinuityState
    var betaV3MedialRootStrength by sessionState.betaV3MedialRootStrengthState
    var betaV3HoodMonsBlend by sessionState.betaV3HoodMonsBlendState
    var betaV3HoodMonsStrength by sessionState.betaV3HoodMonsStrengthState
    var betaV3HoodMonsUpperBlend by sessionState.betaV3HoodMonsUpperBlendState
    var betaV3HoodMonsUpperStrength by sessionState.betaV3HoodMonsUpperStrengthState
    var vulvaRealism by sessionState.vulvaRealismState
    var betaV3InnerTissueSheenStrength by sessionState.betaV3InnerTissueSheenStrengthState
    var betaV3IntroitusRoundness by sessionState.betaV3IntroitusRoundnessState
    var betaV3PeakWetnessIntensity by sessionState.betaV3PeakWetnessIntensityState
    var betaV3MucosalPinkness by sessionState.betaV3MucosalPinknessState
    var betaV3MucosalPinknessStrength by sessionState.betaV3MucosalPinknessStrengthState
    var betaVulvaElasticityEnabled by sessionState.betaVulvaElasticityEnabledState
    var betaVulvaElasticity by sessionState.betaVulvaElasticityState
    var betaBreastSizeBoostEnabled by sessionState.betaBreastSizeBoostEnabledState
    var betaBreastSizeBoost by sessionState.betaBreastSizeBoostState
    // Lifelike Beta (Tab 2) toggles (promoted ON by default)
    var betaLifeEyeMicrosaccades by sessionState.betaLifeEyeMicrosaccadesState
    var betaLifeDoubleBlinking by sessionState.betaLifeDoubleBlinkingState
    var betaLifeHeadRepositioning by sessionState.betaLifeHeadRepositioningState
    var betaLifeDeepBreathsSighs by sessionState.betaLifeDeepBreathsSighsState
    var betaLifeShoulderRelaxation by sessionState.betaLifeShoulderRelaxationState
    var betaLifeFacialExpressions by sessionState.betaLifeFacialExpressionsState
    // Lifelike+ Beta (Tab 3) next-gen realism toggles (all 7 ON by default; Heart Rate HUD OFF by default)
    var betaLife2EyelidTracking by sessionState.betaLife2EyelidTrackingState
    var betaLife2AsymmetricBlinking by sessionState.betaLife2AsymmetricBlinkingState
    var betaLife2GazeAnticipation by sessionState.betaLife2GazeAnticipationState
    var betaLife2SubtleSwallowing by sessionState.betaLife2SubtleSwallowingState
    var betaLife2PosturalSettling by sessionState.betaLife2PosturalSettlingState
    var betaLife2BreathFaceCoupling by sessionState.betaLife2BreathFaceCouplingState
    var betaLife2LivingWarmth by sessionState.betaLife2LivingWarmthState
    var betaLife2ShowHeartRate by sessionState.betaLife2ShowHeartRateState
    // v27.0–v38.0 Photorealistic Visual Realism & Articulation Beta toggles (Life+ tab, gated behind Extra Beta Options)
    var betaRealismLayeredHair by sessionState.betaRealismLayeredHairState
    var betaRealismEyesAndLashes by sessionState.betaRealismEyesAndLashesState
    var betaRealismContactShadows by sessionState.betaRealismContactShadowsState
    var betaRealismDynamicCreases by sessionState.betaRealismDynamicCreasesState
    var betaRealismDynamicCreasesStrength by sessionState.betaRealismDynamicCreasesStrengthState
    var betaRealismFacialMicro by sessionState.betaRealismFacialMicroState
    var betaRealismSurfaceMicro by sessionState.betaRealismSurfaceMicroState
    var betaRealismHipThighSwing by sessionState.betaRealismHipThighSwingState
    var betaRealismUpperThighPivot by sessionState.betaRealismUpperThighPivotState
    var betaRealismFullFrontThigh by sessionState.betaRealismFullFrontThighState
    var betaRealismProximalMedialThighVolume by sessionState.betaRealismProximalMedialThighVolumeState
    var betaRealismProximalMedialThighVolumeStrength by sessionState.betaRealismProximalMedialThighVolumeStrengthState
    var betaRealismProximalMedialSuperiorReach by sessionState.betaRealismProximalMedialSuperiorReachState
    var betaRealismProximalMedialFemoralInfluence by sessionState.betaRealismProximalMedialFemoralInfluenceState
    var betaRealismSdfThighOwnership by sessionState.betaRealismSdfThighOwnershipState
    var betaRealismCleanSdfThighRing by sessionState.betaRealismCleanSdfThighRingState
    var betaRealismGlutealFemoralContinuity by sessionState.betaRealismGlutealFemoralContinuityState
    var betaRealismInferomedialGlutealCoupling by sessionState.betaRealismInferomedialGlutealCouplingState
    var betaRealismPelvicSeamContinuity by sessionState.betaRealismPelvicSeamContinuityState
    var betaRealismInferiorGlutealReconcile by sessionState.betaRealismInferiorGlutealReconcileState
    var betaRealismCoreMaskSmoothAndGluteCurve by sessionState.betaRealismCoreMaskSmoothAndGluteCurveState
    var betaRealismKneeDeformationCorrection by sessionState.betaRealismKneeDeformationCorrectionState
    var betaRealismJointVolumePreservation by sessionState.betaRealismJointVolumePreservationState
    var betaRealismPerinealProportion by sessionState.betaRealismPerinealProportionState
    var betaRealismInferomedialGlutealVolume by sessionState.betaRealismInferomedialGlutealVolumeState
    var betaRealismInferomedialGlutealVolumeStrength by sessionState.betaRealismInferomedialGlutealVolumeStrengthState
    var betaRealismDistributedGlutealVolume by sessionState.betaRealismDistributedGlutealVolumeState
    var betaDiagThighWeightHeatmap by sessionState.betaDiagThighWeightHeatmapState
    var betaDiagThighWeightMode by sessionState.betaDiagThighWeightModeState
    var betaDiagWireframe by sessionState.betaDiagWireframeState
    var betaDiagDeformStage by sessionState.betaDiagDeformStageState
    var betaEventGesturesEnabled by sessionState.betaEventGesturesEnabledState
    var selectedGesturePreviewRoutine by sessionState.selectedGesturePreviewRoutineState
    var gesturePreviewActive by sessionState.gesturePreviewActiveState
    var gesturePreviewStatusText by sessionState.gesturePreviewStatusTextState
    var betaRealismRelaxedHands by sessionState.betaRealismRelaxedHandsState
    var betaRealismSoftRestingEyes by sessionState.betaRealismSoftRestingEyesState
    var betaV4SculptedHair by sessionState.betaV4SculptedHairState
    var betaV4FacialStructure by sessionState.betaV4FacialStructureState
    var betaV4EyesAndEyelids by sessionState.betaV4EyesAndEyelidsState
    var betaV4MouthAndJaw by sessionState.betaV4MouthAndJawState
    var betaV4ProceduralSkin by sessionState.betaV4ProceduralSkinState
    var betaV5NaturalHair by sessionState.betaV5NaturalHairState
    var betaV5PortraitFace by sessionState.betaV5PortraitFaceState
    var betaClassicFacePolish by sessionState.betaClassicFacePolishState
    var betaV81EyelidAndEyeRealism by sessionState.betaV81EyelidAndEyeRealismState
    var betaV81NoseAndLipMouth by sessionState.betaV81NoseAndLipMouthState
    var betaV81FacialContourAndSkin by sessionState.betaV81FacialContourAndSkinState
    var betaV82FacialSculptAndNose by sessionState.betaV82FacialSculptAndNoseState
    var betaV82EyelidEyeIntegration by sessionState.betaV82EyelidEyeIntegrationState
    var betaV82OpenMouthAndSkin by sessionState.betaV82OpenMouthAndSkinState
    var betaV83AnatomicalFaceSculpt by sessionState.betaV83AnatomicalFaceSculptState
    var betaV84CraniofacialSdf by sessionState.betaV84CraniofacialSdfState
    var betaV84Original by sessionState.betaV84OriginalState
    var betaV84RefinedBaseline by sessionState.betaV84RefinedBaselineState
    var betaMakeHumanHead by sessionState.betaMakeHumanHeadState

    var activePresetOrdinal by sessionState.activePresetOrdinalState
    val activePreset: CameraAnglePreset? = activePresetOrdinal?.let { CameraAnglePreset.entries.getOrNull(it) }
    var cameraFovDeg by sessionState.cameraFovDegState
    var responsiveCameraFraming by sessionState.responsiveCameraFramingState
    var hasManualCameraAdjustment by sessionState.hasManualCameraAdjustmentState
    var showCameraSettings by sessionState.showCameraSettingsState
    var viewportAspect by remember { mutableFloatStateOf(0.86f) }
    var viewportWidthDp by remember { mutableFloatStateOf(380f) }

    val camYaw = remember(sessionState) { Animatable(sessionState.camYaw) }
    val camPitch = remember(sessionState) { Animatable(sessionState.camPitch) }
    val camZoom = remember(sessionState) { Animatable(sessionState.camZoom) }
    val camTargetX = remember(sessionState) { Animatable(sessionState.camTargetX) }
    val camTargetY = remember(sessionState) { Animatable(sessionState.camTargetY) }
    val camTargetZ = remember(sessionState) { Animatable(sessionState.camTargetZ) }
    val camFovDeg = remember(sessionState) { Animatable(sessionState.cameraFovDeg) }
    // The camera's up (C3): a free pose's ground's, eased when her position changes ([easedCameraGround]).
    val camUpX = remember(sessionState) { Animatable(Ground.ALL_FOURS.upX) }
    val camUpY = remember(sessionState) { Animatable(Ground.ALL_FOURS.upY) }
    val camUpZ = remember(sessionState) { Animatable(Ground.ALL_FOURS.upZ) }

    fun persistAnimatablesToSession() {
        sessionState.leftOuterSpread = leftOuterSpread.value
        sessionState.rightOuterSpread = rightOuterSpread.value
        sessionState.leftInnerOpen = leftInnerOpen.value
        sessionState.rightInnerOpen = rightInnerOpen.value
        sessionState.hoodRetraction = hoodRetraction.value
        sessionState.leftBreastX = leftBreastX.value
        sessionState.leftBreastY = leftBreastY.value
        sessionState.rightBreastX = rightBreastX.value
        sessionState.rightBreastY = rightBreastY.value
        sessionState.leftLegSpread = leftLegSpread.value
        sessionState.rightLegSpread = rightLegSpread.value
        sessionState.leftLegExtend = leftLegExtend.value
        sessionState.rightLegExtend = rightLegExtend.value
        sessionState.frogLegs = frogLegs.value
        sessionState.sitUp = sitUp.value
        sessionState.headTurn = headTurn.value
        sessionState.headPitch = headPitch.value
        sessionState.manualMouthOpen = manualMouthOpen.value
        sessionState.leftGluteX = leftGluteX.value
        sessionState.leftGluteY = leftGluteY.value
        sessionState.rightGluteX = rightGluteX.value
        sessionState.rightGluteY = rightGluteY.value
        val (persistedBlinkL, persistedBlinkR) = BlossomBlinkController.resolvePersistedBlinkValues(
            eyesHeldClosed = sessionState.eyesHeldClosed,
            peakEpisodeActive = sessionState.peakEpisodeActive,
            currentBlinkL = eyeBlink.value,
            currentBlinkR = eyeBlinkR.value
        )
        sessionState.eyeBlink = persistedBlinkL
        sessionState.eyeBlinkR = persistedBlinkR
        sessionState.eyeGazeX = eyeGazeX.value
        sessionState.eyeGazeY = eyeGazeY.value
        sessionState.idleHeadTurn = idleHeadTurn.value
        sessionState.idleHeadPitch = idleHeadPitch.value
        sessionState.idleHeadRoll = idleHeadRoll.value
        sessionState.faceWarmth = faceWarmth.value
        sessionState.faceBrow = faceBrow.value
        sessionState.faceLipSoft = faceLipSoft.value
        sessionState.shoulderRelaxL = shoulderRelaxL.value
        sessionState.shoulderRelaxR = shoulderRelaxR.value
        sessionState.anticipationGazeX = anticipationGazeX.value
        sessionState.anticipationGazeY = anticipationGazeY.value
        sessionState.swallowPhase = swallowPhase.value
        sessionState.settleHeadTurn = settleHeadTurn.value
        sessionState.settleHeadPitch = settleHeadPitch.value
        sessionState.settleHeadRoll = settleHeadRoll.value
        sessionState.settleShoulderL = settleShoulderL.value
        sessionState.settleShoulderR = settleShoulderR.value
        sessionState.settleLegL = settleLegL.value
        sessionState.settleLegR = settleLegR.value
        sessionState.nostrilBreath = nostrilBreath.value
        sessionState.breathLipEase = breathLipEase.value
        sessionState.livingWarmth = livingWarmth.value
        sessionState.peakHeadPitch = peakHeadPitch.value
        sessionState.peakHeadTurn = peakHeadTurn.value
        sessionState.peakHeadRoll = peakHeadRoll.value
        sessionState.peakLegShakeL = peakLegShakeL.value
        sessionState.peakLegShakeR = peakLegShakeR.value
        sessionState.peakKneeShiftL = peakKneeShiftL.value
        sessionState.peakKneeShiftR = peakKneeShiftR.value
        sessionState.peakToeWiggleL = peakToeWiggleL.value
        sessionState.peakToeWiggleR = peakToeWiggleR.value
        sessionState.peakArmShiftL = peakArmShiftL.value
        sessionState.peakArmShiftR = peakArmShiftR.value
        sessionState.peakFingerCurlL = peakFingerCurlL.value
        sessionState.peakFingerCurlR = peakFingerCurlR.value
        sessionState.peakMouthOpen = peakMouthOpen.value
        sessionState.selfSpreadPose = selfSpreadPose.value
        sessionState.leftArmProgress = leftArmProgress.value
        sessionState.rightArmProgress = rightArmProgress.value
        sessionState.leftArmTransition = leftArmTransition.value
        sessionState.rightArmTransition = rightArmTransition.value
        sessionState.clitoralRubAngleRad = clitoralRubAngleState.floatValue
        sessionState.clitoralRubRadiusScale = clitoralRubRadiusScaleState.floatValue
        sessionState.camYaw = camYaw.value
        sessionState.camPitch = camPitch.value
        sessionState.camZoom = camZoom.value
        sessionState.camTargetX = camTargetX.value
        sessionState.camTargetY = camTargetY.value
        sessionState.camTargetZ = camTargetZ.value
        sessionState.cameraFovDeg = camFovDeg.value
    }

    DisposableEffect(sessionState) {
        onDispose {
            hapticsEngine.cancel()
            peakAudioEngine.release()
            persistAnimatablesToSession()
        }
    }

    val canvasLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(canvasLifecycleOwner, peakAudioEngine) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                peakAudioEngine.stop()
            }
        }
        canvasLifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            canvasLifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Live 3D skin sensory glow under fingertip (state holders passed into BlossomGlViewportSync
    // so fingertip glow updates never recompose the outer 5,000-line canvas tree)
    val touchGlowXState = remember { mutableFloatStateOf(0.5f) }
    val touchGlowYState = remember { mutableFloatStateOf(0.5f) }
    val touchGlowColorState = remember { mutableStateOf(Color(0xFFFFD1DC)) }
    var touchGlowX by touchGlowXState
    var touchGlowY by touchGlowYState
    var touchGlowColor by touchGlowColorState
    val touchGlowIntensity = remember { Animatable(0f) }

    val viewportAnimatables = remember(sessionState) {
        BlossomViewportAnimatables(
            leftOuterSpread = leftOuterSpread,
            rightOuterSpread = rightOuterSpread,
            leftInnerOpen = leftInnerOpen,
            rightInnerOpen = rightInnerOpen,
            hoodRetraction = hoodRetraction,
            leftPullX = leftPullX,
            leftPullY = leftPullY,
            rightPullX = rightPullX,
            rightPullY = rightPullY,
            leftPullAnchor = leftPullAnchor,
            rightPullAnchor = rightPullAnchor,
            leftPull2X = leftPull2X,
            leftPull2Y = leftPull2Y,
            rightPull2X = rightPull2X,
            rightPull2Y = rightPull2Y,
            leftPull2Anchor = leftPull2Anchor,
            rightPull2Anchor = rightPull2Anchor,
            leftBreastX = leftBreastX,
            leftBreastY = leftBreastY,
            rightBreastX = rightBreastX,
            rightBreastY = rightBreastY,
            leftLegSpread = leftLegSpread,
            rightLegSpread = rightLegSpread,
            leftLegExtend = leftLegExtend,
            rightLegExtend = rightLegExtend,
            frogLegs = frogLegs,
            sitUp = sitUp,
            headTurn = headTurn,
            headPitch = headPitch,
            manualMouthOpen = manualMouthOpen,
            buttPlugWithdraw = buttPlugWithdraw,
            speculumInsert = speculumInsert,
            canalToyInsert = canalToyInsert,
            canalToyBuzz = canalToyBuzz,
            canalToyStain = canalToyStain,
            canalToyWet = canalToyWet,
            canalToyWetReach = canalToyWetReach,
            canalToyThrob = canalToyThrob,
            urineFlow = urineFlow,
            urinePhase = urinePhase,
            urinePuddle = urinePuddle,
            creampieAmount = creampieAmount,
            creampieFront = creampieFront,
            creampiePulse = creampiePulse,
            creampiePhase = creampiePhase,
            penisSpurtT = penisSpurtT,
            moanMouth = moanMouth,
            watchDown = watchDown,
            leftGluteX = leftGluteX,
            leftGluteY = leftGluteY,
            rightGluteX = rightGluteX,
            rightGluteY = rightGluteY,
            eyeBlink = eyeBlink,
            eyeBlinkR = eyeBlinkR,
            eyeGazeX = eyeGazeX,
            eyeGazeY = eyeGazeY,
            idleHeadTurn = idleHeadTurn,
            idleHeadPitch = idleHeadPitch,
            idleHeadRoll = idleHeadRoll,
            faceWarmth = faceWarmth,
            faceBrow = faceBrow,
            faceLipSoft = faceLipSoft,
            shoulderRelaxL = shoulderRelaxL,
            shoulderRelaxR = shoulderRelaxR,
            anticipationGazeX = anticipationGazeX,
            anticipationGazeY = anticipationGazeY,
            swallowPhase = swallowPhase,
            settleHeadTurn = settleHeadTurn,
            settleHeadPitch = settleHeadPitch,
            settleHeadRoll = settleHeadRoll,
            settleShoulderL = settleShoulderL,
            settleShoulderR = settleShoulderR,
            settleLegL = settleLegL,
            settleLegR = settleLegR,
            nostrilBreath = nostrilBreath,
            breathLipEase = breathLipEase,
            livingWarmth = livingWarmth,
            peakHeadPitch = peakHeadPitch,
            peakHeadTurn = peakHeadTurn,
            peakHeadRoll = peakHeadRoll,
            peakLegShakeL = peakLegShakeL,
            peakLegShakeR = peakLegShakeR,
            peakKneeShiftL = peakKneeShiftL,
            peakKneeShiftR = peakKneeShiftR,
            peakToeWiggleL = peakToeWiggleL,
            peakToeWiggleR = peakToeWiggleR,
            peakArmShiftL = peakArmShiftL,
            peakArmShiftR = peakArmShiftR,
            peakFingerCurlL = peakFingerCurlL,
            peakFingerCurlR = peakFingerCurlR,
            peakMouthOpen = peakMouthOpen,
            idleArmShiftL = idleArmShiftL,
            idleArmShiftR = idleArmShiftR,
            idleFingerCurlL = idleFingerCurlL,
            idleFingerCurlR = idleFingerCurlR,
            idleLegSpreadL = idleLegSpreadL,
            idleLegSpreadR = idleLegSpreadR,
            idleKneeShiftL = idleKneeShiftL,
            idleKneeShiftR = idleKneeShiftR,
            idleToeWiggleL = idleToeWiggleL,
            idleToeWiggleR = idleToeWiggleR,
            selfSpreadPose = selfSpreadPose,
            leftArmProgress = leftArmProgress,
            rightArmProgress = rightArmProgress,
            leftArmTransition = leftArmTransition,
            rightArmTransition = rightArmTransition,
            clitoralRubAngleState = clitoralRubAngleState,
            clitoralRubRadiusScaleState = clitoralRubRadiusScaleState,
            camYaw = camYaw,
            camPitch = camPitch,
            camZoom = camZoom,
            camTargetX = camTargetX,
            camTargetY = camTargetY,
            camTargetZ = camTargetZ,
            camFovDeg = camFovDeg,
            camUpX = camUpX,
            camUpY = camUpY,
            camUpZ = camUpZ,
            touchGlowXState = touchGlowXState,
            touchGlowYState = touchGlowYState,
            touchGlowColorState = touchGlowColorState,
            touchGlowIntensity = touchGlowIntensity
        )
    }

    val activeVulvaElasticity = sessionState.effectiveVulvaElasticity
    val activeBreastSizeBoost = sessionState.effectiveBreastSizeBoost

    var activePointerCount by remember { mutableStateOf(0) }
    val latestHoldOpen by rememberUpdatedState(holdOpen)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val latestParts by rememberUpdatedState(parts)
    val latestOnSelectPart by rememberUpdatedState(onSelectPart)
    val latestOrbitMode by rememberUpdatedState(isOrbitMode)
    val latestShowFullBody by rememberUpdatedState(showExperimentalLegs)
    val latestBlossomSpreadPoseActive by rememberUpdatedState(blossomSpreadPoseActive)
    val latestLeftArmPose by rememberUpdatedState(leftArmPose)
    val latestRightArmPose by rememberUpdatedState(rightArmPose)
    val latestEyesHeldClosed by rememberUpdatedState(eyesHeldClosed)
    val latestAllFoursMode by rememberUpdatedState(allFoursMode)
    // A free pose's ground ([Ground]): the camera's up eases to it ([easedCameraGround]); panning on all fours runs
    // along it.
    val freeGroundTarget = if (allFoursMode && vulvaRealism.pelvisJoint && vulvaRealism.freePose) freeLegPose.ground else null
    val latestFreeGroundTarget by rememberUpdatedState(freeGroundTarget)
    LaunchedEffect(freeGroundTarget?.upX, freeGroundTarget?.upY, freeGroundTarget?.upZ) {
        val t = freeGroundTarget ?: Ground.ALL_FOURS
        launch { camUpX.animateTo(t.upX, tween(CAMERA_UP_EASE_MS)) }
        launch { camUpY.animateTo(t.upY, tween(CAMERA_UP_EASE_MS)) }
        launch { camUpZ.animateTo(t.upZ, tween(CAMERA_UP_EASE_MS)) }
    }
    fun latestFreeGround(): Ground? = easedCameraGround(latestFreeGroundTarget, camUpX.value, camUpY.value, camUpZ.value)
    // Note: touchStimulus & heartRateBpm are intentionally read directly from sessionState inside
    // coroutines/callbacks and scoped HUD composables so 20 Hz physiological ticks never recompose the root canvas.
    val latestBetaLifeDoubleBlinking by rememberUpdatedState(betaLifeDoubleBlinking)
    val latestBetaLife2AsymmetricBlinking by rememberUpdatedState(betaLife2AsymmetricBlinking)
    val latestBetaLife2GazeAnticipation by rememberUpdatedState(betaLife2GazeAnticipation)
    val latestBetaLife2PosturalSettling by rememberUpdatedState(betaLife2PosturalSettling)
    val latestBetaVulvaElasticity by rememberUpdatedState(activeVulvaElasticity)
    val latestVulvaRealism by rememberUpdatedState(vulvaRealism)
    val latestBetaBreastSizeBoost by rememberUpdatedState(activeBreastSizeBoost)
    val latestPeakPreEventActive by rememberUpdatedState(peakPreEventActive)
    val latestPeakEpisodeActive by rememberUpdatedState(peakEpisodeActive)
    val latestPeakAudioEnabled by rememberUpdatedState(peakAudioEnabled)

    fun applyAutoArmCommands(output: EventGestureArmOutput) {
        if (!output.hasCommands) return
        if (allFoursMode) {
            blossomSpreadPoseActive = false
            leftArmPose = BlossomArmPose.REST
            rightArmPose = BlossomArmPose.REST
            return
        }
        output.leftCommand?.let { cmd ->
            if (blossomSpreadPoseActive && cmd != BlossomArmPose.SPREAD_LABIA_2H) {
                blossomSpreadPoseActive = false
            }
            leftArmPose = cmd
        }
        output.rightCommand?.let { cmd ->
            if (blossomSpreadPoseActive && cmd != BlossomArmPose.SPREAD_LABIA_2H) {
                blossomSpreadPoseActive = false
            }
            rightArmPose = cmd
        }
    }

    // Her as Pose mode sees her: what her limbs are placed by.
    fun poseState(): VulvaDeformationState {
        val adjusted = allFoursMode && vulvaRealism.pelvisJoint && vulvaRealism.freePose
        return VulvaDeformationState(
            leftLegSpread = if (adjusted) 0f else leftLegSpread.value,
            rightLegSpread = if (adjusted) 0f else rightLegSpread.value,
            leftKneeShift = min(peakKneeShiftL.value, squeezedKneeShift(leftLegSpread.value)),
            rightKneeShift = min(peakKneeShiftR.value, squeezedKneeShift(rightLegSpread.value)),
            leftLegExtend = leftLegExtend.value,
            rightLegExtend = rightLegExtend.value,
            frogLegs = if (allFoursMode) 0f else frogLegs.value,
            freeLegPose = freeLegPose,
            sitUp = if (allFoursMode) 0f else sitUp.value,
            vulvaRealism = vulvaRealism,
            leftFootPlanted = sessionState.leftFootPlanted,
            rightFootPlanted = sessionState.rightFootPlanted,
            betaRealismHipThighSwing = sessionState.betaRealismHipThighSwing,
            betaRealismUpperThighPivot = sessionState.betaRealismUpperThighPivot,
            betaRealismFullFrontThigh = sessionState.betaRealismFullFrontThigh,
            // What her hands on her back are placed by.
            leftOuter = leftOuterSpread.value,
            rightOuter = rightOuterSpread.value,
            leftBreastX = leftBreastX.value,
            leftBreastY = leftBreastY.value,
            rightBreastX = rightBreastX.value,
            rightBreastY = rightBreastY.value,
            breastSize = breastSize,
            betaBreastSizeBoost = latestBetaBreastSizeBoost,
            selfSpreadPose = selfSpreadPose.value,
            leftArmPose = if (leftArmProgress.value > 0.0001f) leftArmActivePose else BlossomArmPose.REST,
            leftArmProgress = leftArmProgress.value,
            rightArmPose = if (rightArmProgress.value > 0.0001f) rightArmActivePose else BlossomArmPose.REST,
            rightArmProgress = rightArmProgress.value,
            leftArmFromPose = leftArmFromPose,
            leftArmTransition = leftArmTransition.value,
            rightArmFromPose = rightArmFromPose,
            rightArmTransition = rightArmTransition.value,
            leftBackArm = leftBackArm,
            rightBackArm = rightBackArm,
            lyingBack = if (allFoursMode) null else sessionState.lyingBack,
            leftLegRaise = if (allFoursMode) 0f else sessionState.leftLegRaise,
            rightLegRaise = if (allFoursMode) 0f else sessionState.rightLegRaise,
            headTurn = (headTurn.value + idleHeadTurn.value + settleHeadTurn.value + peakHeadTurn.value).coerceIn(-1f, 1f),
            headPitch = (headPitch.value + idleHeadPitch.value + settleHeadPitch.value + peakHeadPitch.value).coerceIn(-1f, 1f),
            toesTucked = allFoursMode && sessionState.toesTucked && !adjusted,
            supportLevel = if (allFoursMode) sessionState.supportLevel else 0f,
            allFoursMode = allFoursMode
        )
    }

    fun clearBackArm(isLeft: Boolean) {
        backArmReleases[if (isLeft) 0 else 1]?.cancel()
        sessionState.setBackArm(isLeft, null)
    }

    // A dragged arm goes back to her ready-made pose.
    fun releaseBackArm(isLeft: Boolean) {
        val arm = PoseHandles.lettingGo(if (isLeft) -1f else 1f, poseState()) ?: return clearBackArm(isLeft)
        val i = if (isLeft) 0 else 1
        backArmReleases[i]?.cancel()
        backArmReleases[i] = coroutineScope.launch {
            Animatable(arm.share).animateTo(0f, tween(700, easing = FastOutSlowInEasing)) { sessionState.setBackArm(isLeft, arm.copy(share = value)) }
            sessionState.setBackArm(isLeft, null)
        }
    }

    fun releaseBackArms() {
        releaseBackArm(true)
        releaseBackArm(false)
    }

    // At once, where her arms are not seen lying on her back.
    fun clearBackArms() {
        clearBackArm(true)
        clearBackArm(false)
    }

    // Her lower back bent as she lies on it (Alpha Lab "Free movement"), under the same rules as her legs.
    fun bendLyingBack(to: LyingBack?) {
        if (allFoursMode || peakPreEventActive || peakEpisodeActive) return
        lyingBackRelease[0]?.cancel()
        sessionState.lyingBack = to?.takeUnless { it.straight }
    }

    fun clearLyingBack() {
        lyingBackRelease[0]?.cancel()
        sessionState.lyingBack = null
    }

    // Straight again in a swing.
    fun straightenLyingBack() {
        val from = sessionState.lyingBack ?: return
        lyingBackRelease[0]?.cancel()
        lyingBackRelease[0] = coroutineScope.launch {
            Animatable(1f).animateTo(0f, tween(700, easing = FastOutSlowInEasing)) {
                sessionState.lyingBack = LyingBack(from.archDeg * value, from.leanDeg * value, from.twistDeg * value)
            }
            sessionState.lyingBack = null
        }
    }
    // One left half way (the view closed on it) goes on.
    DisposableEffect(sessionState) { onDispose { if (lyingBackRelease[0]?.isActive == true) sessionState.lyingBack = null } }

    // Her legs raised off the bed on her back (Alpha Lab "Free movement", [LegRaise]), under the same rules as her lower
    // back.
    fun raiseLegs(left: Float, right: Float) {
        if (allFoursMode || peakPreEventActive || peakEpisodeActive) return
        legRaiseRelease[0]?.cancel()
        sessionState.leftLegRaise = left.coerceIn(0f, LegRaise.MAX)
        sessionState.rightLegRaise = right.coerceIn(0f, LegRaise.MAX)
    }

    fun clearLegRaises() {
        legRaiseRelease[0]?.cancel()
        sessionState.leftLegRaise = 0f
        sessionState.rightLegRaise = 0f
    }

    // Down onto the bed in a swing, both legs alike.
    fun lowerLegs(millis: Int = 700) {
        val fromLeft = sessionState.leftLegRaise
        val fromRight = sessionState.rightLegRaise
        if (fromLeft <= 0f && fromRight <= 0f) return
        legRaiseRelease[0]?.cancel()
        legRaiseRelease[0] = coroutineScope.launch {
            Animatable(1f).animateTo(0f, tween(millis, easing = FastOutSlowInEasing)) {
                sessionState.leftLegRaise = fromLeft * value
                sessionState.rightLegRaise = fromRight * value
            }
            sessionState.leftLegRaise = 0f
            sessionState.rightLegRaise = 0f
        }
    }
    // One left half way (the view closed on it) goes on.
    DisposableEffect(sessionState) {
        onDispose {
            if (legRaiseRelease[0]?.isActive == true) {
                sessionState.leftLegRaise = 0f
                sessionState.rightLegRaise = 0f
            }
        }
    }

    // Experimental: her buttocks lag behind her legs as they move, then settle ([LegJiggle]).
    LaunchedEffect(sessionState) {
        val settle = spring<Float>(dampingRatio = 0.58f, stiffness = Spring.StiffnessMedium)
        val kick = FloatArray(4)
        var was: LegJiggle.Legs? = null
        androidx.compose.runtime.snapshotFlow {
            val raised = !allFoursMode
            LegJiggle.Legs(
                if (raised) sessionState.leftLegRaise else 0f, if (raised) sessionState.rightLegRaise else 0f,
                leftLegExtend.value, rightLegExtend.value, frogLegs.value, leftLegSpread.value, rightLegSpread.value
            )
        }.collect { now ->
            val prev = was
            was = now
            if (prev == null || allFoursMode) return@collect
            LegJiggle.kick(prev, now, kick)
            for ((glute, k) in listOf(leftGluteX to kick[0], leftGluteY to kick[1], rightGluteX to kick[2], rightGluteY to kick[3])) {
                if (k == 0f) continue
                launch {
                    glute.snapTo((glute.value + k).coerceIn(-LegJiggle.MAX, LegJiggle.MAX))
                    glute.animateTo(0f, settle)
                }
            }
        }
    }

    // A ready-made pose takes over from a dragged arm, whoever asks for it.
    LaunchedEffect(leftArmPose) { if (leftArmPose != BlossomArmPose.REST) releaseBackArm(true) }
    LaunchedEffect(rightArmPose) { if (rightArmPose != BlossomArmPose.REST) releaseBackArm(false) }
    // One left half way (the view closed on it) goes back too.
    LaunchedEffect(sessionState) { for (left in listOf(true, false)) if ((sessionState.backArm(left)?.share ?: 1f) < 1f) releaseBackArm(left) }

    fun setTwoHandSpreadActive(active: Boolean) {
        if (allFoursMode && active) return
        sessionState.eventGestureController.onUserBothArmsCommand()
        if (active) {
            blossomSpreadPoseActive = true
            leftArmPose = BlossomArmPose.SPREAD_LABIA_2H
            rightArmPose = BlossomArmPose.SPREAD_LABIA_2H
        } else {
            blossomSpreadPoseActive = false
            if (leftArmPose == BlossomArmPose.SPREAD_LABIA_2H) leftArmPose = BlossomArmPose.REST
            if (rightArmPose == BlossomArmPose.SPREAD_LABIA_2H) rightArmPose = BlossomArmPose.REST
        }
    }

    // [dragged]: her arm is posed by dragging instead, and stays so.
    fun setSideArmPose(isLeft: Boolean, targetPose: BlossomArmPose, dragged: Boolean = false) {
        if (allFoursMode && targetPose != BlossomArmPose.REST) return
        if (!dragged) releaseBackArm(isLeft)
        sessionState.eventGestureController.onUserArmCommand(isLeft)
        val (nextLeft, nextRight, nextTwoHand) = resolveSideArmPoseTransition(
            currentLeft = leftArmPose,
            currentRight = rightArmPose,
            currentTwoHandActive = blossomSpreadPoseActive,
            isLeft = isLeft,
            targetPose = targetPose
        )
        if (nextTwoHand) {
            sessionState.eventGestureController.onUserBothArmsCommand()
        }
        blossomSpreadPoseActive = nextTwoHand
        leftArmPose = nextLeft
        rightArmPose = nextRight
    }

    // Her arm on her back taken over from where it is, to be posed by its own angles (the alpha's sliders).
    fun freeBackArm(isLeft: Boolean) {
        if (allFoursMode || peakPreEventActive || peakEpisodeActive) return
        val held = sessionState.backArm(isLeft)
        if (held?.share == 1f) return
        val arm = held ?: PoseHandles.armAsDrawn(if (isLeft) -1f else 1f, poseState()).let { BackArm(it, share = 0f, near = it) }
        val i = if (isLeft) 0 else 1
        backArmReleases[i]?.cancel()
        sessionState.eventGestureController.onUserArmCommand(isLeft)
        backArmReleases[i] = coroutineScope.launch {
            Animatable(arm.share).animateTo(1f, tween(250)) {
                sessionState.setBackArm(isLeft, (sessionState.backArm(isLeft) ?: arm).copy(share = value))
            }
            // Under it her ready-made one lies at rest.
            if ((if (isLeft) leftArmPose else rightArmPose) != BlossomArmPose.REST) setSideArmPose(isLeft, BlossomArmPose.REST, dragged = true)
        }
    }

    fun setClitoralRubActive(active: Boolean) {
        if (allFoursMode && active) return
        if (active) {
            val useLeft = leftArmPose == BlossomArmPose.RUB_CLITORIS ||
                (rightArmPose != BlossomArmPose.REST && !blossomSpreadPoseActive && leftArmPose == BlossomArmPose.REST)
            if (blossomSpreadPoseActive) {
                setTwoHandSpreadActive(false)
            }
            setSideArmPose(isLeft = useLeft, targetPose = BlossomArmPose.RUB_CLITORIS)
        } else {
            if (leftArmPose == BlossomArmPose.RUB_CLITORIS) {
                sessionState.eventGestureController.onUserArmCommand(true)
                leftArmPose = BlossomArmPose.REST
            }
            if (rightArmPose == BlossomArmPose.RUB_CLITORIS) {
                sessionState.eventGestureController.onUserArmCommand(false)
                rightArmPose = BlossomArmPose.REST
            }
        }
    }

    fun setLegExtension(leftTarget: Float? = null, rightTarget: Float? = null) {
        if (allFoursMode) return
        val extSpec = tween<Float>(durationMillis = 950, easing = FastOutSlowInEasing)
        // Straightening a leg, or bending both back to rest, leaves frog legs
        if ((leftTarget ?: 0f) > 0.25f || (rightTarget ?: 0f) > 0.25f || (leftTarget != null && rightTarget != null)) {
            if (frogLegs.targetValue > 0f) coroutineScope.launch { frogLegs.animateTo(0f, tween(1100, easing = FastOutSlowInEasing)) }
        }
        leftTarget?.let { target ->
            val clamped = target.coerceIn(0f, 1f)
            if (clamped > 0.25f) {
                sessionLeftFootPlanted = false
                coroutineScope.launch { peakKneeShiftL.animateTo(0f, tween(340, easing = FastOutSlowInEasing)) }
            }
            coroutineScope.launch { leftLegExtend.animateTo(clamped, extSpec) }
        }
        rightTarget?.let { target ->
            val clamped = target.coerceIn(0f, 1f)
            if (clamped > 0.25f) {
                sessionRightFootPlanted = false
                coroutineScope.launch { peakKneeShiftR.animateTo(0f, tween(340, easing = FastOutSlowInEasing)) }
            }
            coroutineScope.launch { rightLegExtend.animateTo(clamped, extSpec) }
        }
    }

    // The leg sliders on her back ([OnBackLegs]): the same settings as dragging a leg, under the same rules.
    fun setOnBackLegs(next: OnBackLegs) {
        if (allFoursMode || peakPreEventActive || peakEpisodeActive) return
        if (next.left > 0.25f || next.kneesOut > 0f) sessionLeftFootPlanted = false
        if (next.right > 0.25f || next.kneesOut > 0f) sessionRightFootPlanted = false
        coroutineScope.launch {
            if (next.left != leftLegExtend.value) leftLegExtend.snapTo(next.left)
            if (next.right != rightLegExtend.value) rightLegExtend.snapTo(next.right)
            if (next.kneesOut != frogLegs.value) frogLegs.snapTo(next.kneesOut)
            if (next.left > 0.25f && peakKneeShiftL.value != 0f) peakKneeShiftL.snapTo(0f)
            if (next.right > 0.25f && peakKneeShiftR.value != 0f) peakKneeShiftR.snapTo(0f)
        }
    }

    // Both legs moved apart together; a leg slider leaves two legs dragged to different places as they are.
    fun setOnBackApart(apart: Float) {
        if (allFoursMode || peakPreEventActive || peakEpisodeActive) return
        coroutineScope.launch {
            leftLegSpread.snapTo(apart)
            rightLegSpread.snapTo(apart)
        }
    }

    // The all-fours sliders: her legs by joint angles ([FreeLegPose]) from the first touch, until Reset.
    fun poseLegs(next: FreeLegPose) {
        if (peakPreEventActive || peakEpisodeActive) return
        vulvaRealism = LegControls.adjusting(vulvaRealism)
        freeLegPose = next
    }

    fun stopAdjustingLegs() {
        if (vulvaRealism.freePose) vulvaRealism = vulvaRealism.copy(freePose = false)
        freeLegPose = FreeLegPose()
    }

    // Posing her by dragging ([PoseMode], Settings > Pose by dragging): what its dots and gestures see of her, and her
    // settings as it answers them. A peak keeps her to itself.
    val poseMode = sessionState.poseMode
    val poseDensity = LocalDensity.current
    fun poseView(width: Float, height: Float): PoseView {
        return PoseView(
            state = poseState(),
            cam = VulvaCamera3D(
                yawDeg = camYaw.value, pitchDeg = camPitch.value, zoom = camZoom.value,
                targetY = camTargetY.value, targetZ = camTargetZ.value, targetX = camTargetX.value,
                fovDeg = camFovDeg.value, allFours = allFoursMode, ground = latestFreeGround()
            ),
            width = width, height = height,
            reachPx = with(poseDensity) { 28.dp.toPx() }, slopPx = with(poseDensity) { 6.dp.toPx() },
            alpha = freeMovementAlpha
        )
    }

    // One arm on her back as Pose mode has it: dragged ([arm]), back in the ready-made [pose] it was in, or left alone.
    fun applyArm(isLeft: Boolean, arm: BackArm?, pose: BlossomArmPose?) {
        val named = if (isLeft) leftArmPose else rightArmPose
        when {
            arm == null -> if (pose != null) { if (pose == named) releaseBackArm(isLeft) else setSideArmPose(isLeft, pose) }
            arm != sessionState.backArm(isLeft) -> {
                backArmReleases[if (isLeft) 0 else 1]?.cancel()
                sessionState.eventGestureController.onUserArmCommand(isLeft)
                sessionState.setBackArm(isLeft, arm)
                // Under a dragged arm her ready-made one lies at rest.
                if (arm.share == 1f && named != BlossomArmPose.REST) setSideArmPose(isLeft, BlossomArmPose.REST, dragged = true)
            }
        }
    }

    fun applyPose(p: PoseSettings) {
        if (peakPreEventActive || peakEpisodeActive) return
        if (allFoursMode && p.adjusted) {
            poseLegs(p.free)
            return
        }
        if (allFoursMode) stopAdjustingLegs() else {
            setOnBackLegs(OnBackLegs(p.leftStraight, p.rightStraight, 0f, p.kneesOut))
            applyArm(true, p.leftArm, p.leftPose)
            applyArm(false, p.rightArm, p.rightPose)
            bendLyingBack(p.lyingBack)
            raiseLegs(p.leftRaise, p.rightRaise)
        }
        coroutineScope.launch {
            if (p.leftApart != leftLegSpread.value || leftLegSpread.isRunning) leftLegSpread.snapTo(p.leftApart)
            if (p.rightApart != rightLegSpread.value || rightLegSpread.isRunning) rightLegSpread.snapTo(p.rightApart)
        }
    }
    val latestPoseView by rememberUpdatedState<(Float, Float) -> PoseView> { w, h -> poseView(w, h) }
    // In Pose mode a drag beside the dots turns the view, whatever the orbit button says.
    val latestPosing by rememberUpdatedState(poseByDragging && showExperimentalLegs && poseMode.on)
    val latestPosable by rememberUpdatedState(!peakPreEventActive && !peakEpisodeActive)
    LaunchedEffect(poseByDragging) { if (!poseByDragging) poseMode.on = false }

    // With the free movement alpha off, only her legs stay adjusted.
    LaunchedEffect(freeMovementAlpha) {
        if (!freeMovementAlpha) {
            val legs = LegControls.legsOnly(freeLegPose)
            if (legs == FreeLegPose()) stopAdjustingLegs() else freeLegPose = legs
            straightenLyingBack()
            lowerLegs()
        }
    }

    // Frog-leg exam legs: the legs bend back to rest as the heels draw up together and the knees fall open.
    fun setFrogLegs(on: Boolean) {
        if (allFoursMode) return
        val frogSpec = tween<Float>(durationMillis = 1400, easing = FastOutSlowInEasing)
        if (on) {
            sessionLeftFootPlanted = false
            sessionRightFootPlanted = false
            coroutineScope.launch { leftLegExtend.animateTo(0f, frogSpec) }
            coroutineScope.launch { rightLegExtend.animateTo(0f, frogSpec) }
            coroutineScope.launch { frogLegs.animateTo(1f, frogSpec) }
            lowerLegs(1400)
        } else {
            coroutineScope.launch { frogLegs.animateTo(0f, frogSpec) }
        }
    }

    // Sitting partly up on her back, like an exam table's backrest rising under her ([SitUpBend]).
    fun setSitUp(on: Boolean) {
        if (allFoursMode) return
        coroutineScope.launch { sitUp.animateTo(if (on) 1f else 0f, tween(1600, easing = FastOutSlowInEasing)) }
    }

    fun registerPhysiologicalStimulus(level: Float, isDragMotion: Boolean = false) {
        val clamped = level.coerceIn(0f, 1f)
        val nowMs = System.currentTimeMillis()
        lastStimulusTouchMs = nowMs
        if (clamped >= TOUCH_MOAN_SENSITIVE_LEVEL) {
            sensitiveTouchMs[0] = nowMs
            sensitiveLevel[0] = max(sensitiveLevel[0], clamped)
        }
        touchStimulus = max(touchStimulus, clamped)
        // During the 7s autonomous pre-event, 12s peak episode, or post-peak drop down to 125 BPM,
        // let the physiological sequence control heart rate cleanly without stray touch jumps
        if (peakPreEventActive || peakEpisodeActive || peakPostCooldownActive) return
        lastHeartStimMs = nowMs
        // Weight sensitivity smoothly upward toward the most sensitive active contact zone
        heartRateSensitivity = max(heartRateSensitivity * 0.86f, clamped)
        heartRateDrive = max(heartRateDrive, if (isDragMotion) 1.0f else 0.58f)
        if (!isDragMotion) {
            // Subtle immediate autonomic pulse bump on tap/contact, scaled 3× slower for v19.0
            val tapCeiling = VulvaGlTextureView.RESTING_HEART_RATE_BPM +
                (VulvaGlTextureView.MAX_HEART_RATE_BPM - VulvaGlTextureView.RESTING_HEART_RATE_BPM) * (0.18f + 0.82f * clamped)
            val tapBump = (0.6f + 2.4f * clamped) / VulvaGlTextureView.HEART_RATE_RISE_RATE_DIVISOR
            if (heartRateBpm < tapCeiling) {
                heartRateBpm = (heartRateBpm + tapBump).coerceAtMost(tapCeiling)
            }
        }
    }

    // Press together off (its switch or All off): no pressed spread, and a springy release stops at closed.
    LaunchedEffect(vulvaRealism.pressTogether) {
        val floor = vulvaReleaseFloor(vulvaRealism.pressTogether)
        for (spreadValue in listOf(leftOuterSpread, rightOuterSpread, leftInnerOpen, rightInnerOpen)) {
            if (floor != null && spreadValue.value < floor) spreadValue.snapTo(floor)
            spreadValue.updateBounds(lowerBound = floor)
        }
    }
    // Pull under the finger off: the pulled tissue returns to rest.
    LaunchedEffect(vulvaRealism.pullUnderFinger) {
        if (!vulvaRealism.pullUnderFinger) {
            for (pull in labiaPullXs + labiaPullYs) if (pull.value != 0f) pull.snapTo(0f)
        }
    }

    /** Beta Lab "Vulva realism": applies a change to the switches. */
    fun setVulvaRealism(next: VulvaRealism) {
        vulvaRealism = next
        if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
    }

    fun springBackTissue(resetLegs: Boolean = false) {
        val elasticRes = latestBetaVulvaElasticity.coerceIn(0f, VULVA_ELASTIC_MAX_RESISTANCE)
        val activeMaxSpread = vulvaElasticMaxSpread(elasticRes)
        val tissueSpring = spring<Float>(
            dampingRatio = vulvaTissueReleaseDampingRatio(elasticRes / VULVA_ELASTIC_CURVE_REF, latestVulvaRealism.followThrough),
            stiffness = vulvaElasticSpringStiffness(elasticRes)
        )
        val breastSpring = spring<Float>(
            dampingRatio = 0.50f,
            stiffness = Spring.StiffnessMediumLow
        )
        val gluteSpring = spring<Float>(
            dampingRatio = 0.58f,
            stiffness = Spring.StiffnessMedium
        )
        // While Blossom holds a 2-hand or 1-hand V-spread pose, releasing manual touches returns labia/hood
        // to her held pose; while cupping a breast, keep that breast softly cupped.
        val anyLabiaSpreadHeld = !resetLegs && (
            latestBlossomSpreadPoseActive ||
                latestLeftArmPose == BlossomArmPose.SPREAD_LABIA_1H_V ||
                latestRightArmPose == BlossomArmPose.SPREAD_LABIA_1H_V
            )
        val anyOneHandVHeld = !resetLegs && (
            latestLeftArmPose == BlossomArmPose.SPREAD_LABIA_1H_V ||
                latestRightArmPose == BlossomArmPose.SPREAD_LABIA_1H_V
            )
        val anyRubClitorisHeld = !resetLegs && (
            latestLeftArmPose == BlossomArmPose.RUB_CLITORIS ||
                latestRightArmPose == BlossomArmPose.RUB_CLITORIS
            )
        val outerRestTarget = if (anyLabiaSpreadHeld) {
            min(BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET, activeMaxSpread)
        } else {
            0f
        }
        val innerRestTarget = if (anyLabiaSpreadHeld) {
            min(BlossomArmIkRig.SELF_SPREAD_INNER_TARGET, activeMaxSpread)
        } else {
            0f
        }
        val hoodRestTarget = when {
            anyOneHandVHeld -> BlossomArmIkRig.ONE_HAND_V_HOOD_LIFT_TARGET
            anyRubClitorisHeld -> 0.05f
            else -> 0f
        }
        val leftBreastHeld = !resetLegs && latestLeftArmPose == BlossomArmPose.GRAB_BREAST
        val rightBreastHeld = !resetLegs && latestRightArmPose == BlossomArmPose.GRAB_BREAST
        coroutineScope.launch { leftOuterSpread.animateTo(outerRestTarget, tissueSpring) }
        coroutineScope.launch { rightOuterSpread.animateTo(outerRestTarget, tissueSpring) }
        coroutineScope.launch { leftInnerOpen.animateTo(innerRestTarget, tissueSpring) }
        coroutineScope.launch { rightInnerOpen.animateTo(innerRestTarget, tissueSpring) }
        coroutineScope.launch { hoodRetraction.animateTo(hoodRestTarget, tissueSpring) }
        for (pull in labiaPullXs + labiaPullYs) coroutineScope.launch { pull.animateTo(0f, tissueSpring) }
        coroutineScope.launch {
            leftBreastX.animateTo(if (leftBreastHeld) +BlossomArmIkRig.BREAST_GRAB_SHIFT_X_MAG else 0f, breastSpring)
        }
        coroutineScope.launch {
            leftBreastY.animateTo(if (leftBreastHeld) +BlossomArmIkRig.BREAST_GRAB_SHIFT_Y_MAG else 0f, breastSpring)
        }
        coroutineScope.launch {
            rightBreastX.animateTo(if (rightBreastHeld) -BlossomArmIkRig.BREAST_GRAB_SHIFT_X_MAG else 0f, breastSpring)
        }
        coroutineScope.launch {
            rightBreastY.animateTo(if (rightBreastHeld) +BlossomArmIkRig.BREAST_GRAB_SHIFT_Y_MAG else 0f, breastSpring)
        }
        coroutineScope.launch { leftGluteX.animateTo(0f, gluteSpring) }
        coroutineScope.launch { leftGluteY.animateTo(0f, gluteSpring) }
        coroutineScope.launch { rightGluteX.animateTo(0f, gluteSpring) }
        coroutineScope.launch { rightGluteY.animateTo(0f, gluteSpring) }
        // Only reset legs & head pose when explicitly requested (e.g., Reset button) — they are positional, not elastic
        if (resetLegs) {
            stopAdjustingLegs()
            sessionState.toesTucked = allFoursMode
            sessionState.supportLevel = 0f
            clitoralRubRadiusScaleState.floatValue = 0f
            val positionalSpring = spring<Float>(
                dampingRatio = 0.78f,
                stiffness = Spring.StiffnessVeryLow
            )
            coroutineScope.launch { leftLegSpread.animateTo(0f, positionalSpring) }
            coroutineScope.launch { rightLegSpread.animateTo(0f, positionalSpring) }
            coroutineScope.launch { leftLegExtend.animateTo(0f, positionalSpring) }
            coroutineScope.launch { rightLegExtend.animateTo(0f, positionalSpring) }
            coroutineScope.launch { frogLegs.animateTo(0f, positionalSpring) }
            coroutineScope.launch { sitUp.animateTo(0f, positionalSpring) }
            coroutineScope.launch { headTurn.animateTo(0f, positionalSpring) }
            coroutineScope.launch { headPitch.animateTo(0f, positionalSpring) }
            coroutineScope.launch { manualMouthOpen.animateTo(0f, positionalSpring) }
            coroutineScope.launch { idleHeadTurn.animateTo(0f, positionalSpring) }
            coroutineScope.launch { idleHeadPitch.animateTo(0f, positionalSpring) }
            coroutineScope.launch { idleHeadRoll.animateTo(0f, positionalSpring) }
            coroutineScope.launch { settleHeadTurn.animateTo(0f, positionalSpring) }
            coroutineScope.launch { settleHeadPitch.animateTo(0f, positionalSpring) }
            coroutineScope.launch { settleHeadRoll.animateTo(0f, positionalSpring) }
            coroutineScope.launch { settleLegL.animateTo(0f, positionalSpring) }
            coroutineScope.launch { settleLegR.animateTo(0f, positionalSpring) }
            peakPreEventActive = false
            peakEpisodeActive = false
            peakPostCooldownActive = false
            over100AudioArmed = false
            peakRecoveryFastEndMs = 0L
            peakRecoveryHoldUntilMs = 0L
            applyAutoArmCommands(sessionState.eventGestureController.onEventEndedOrCancelled())
            applyAutoArmCommands(sessionState.eventGestureController.stopPreview())
            gesturePreviewActive = false
            gesturePreviewStatusText = ""
            hapticsEngine.cancel()
            coroutineScope.launch { peakHeadPitch.animateTo(0f, positionalSpring) }
            coroutineScope.launch { peakHeadTurn.animateTo(0f, positionalSpring) }
            coroutineScope.launch { peakHeadRoll.animateTo(0f, positionalSpring) }
            coroutineScope.launch { peakLegShakeL.animateTo(0f, positionalSpring) }
            coroutineScope.launch { peakLegShakeR.animateTo(0f, positionalSpring) }
            coroutineScope.launch { peakKneeShiftL.animateTo(0f, positionalSpring) }
            coroutineScope.launch { peakKneeShiftR.animateTo(0f, positionalSpring) }
            coroutineScope.launch { peakToeWiggleL.animateTo(0f, positionalSpring) }
            coroutineScope.launch { peakToeWiggleR.animateTo(0f, positionalSpring) }
            coroutineScope.launch { peakArmShiftL.animateTo(0f, positionalSpring) }
            coroutineScope.launch { peakArmShiftR.animateTo(0f, positionalSpring) }
            coroutineScope.launch { peakFingerCurlL.animateTo(0f, positionalSpring) }
            coroutineScope.launch { peakFingerCurlR.animateTo(0f, positionalSpring) }
            coroutineScope.launch { peakMouthOpen.animateTo(0f, positionalSpring) }
        }
    }

    fun resolveFramedPresetCamera(
        preset: CameraAnglePreset,
        legsEnabled: Boolean = showExperimentalLegs,
        allFours: Boolean = allFoursMode
    ): VulvaCamera3D {
        // Where she will be once a sit-up under way has finished, so the camera moves with her.
        val sitUpAngle = if (legsEnabled && !allFours) SitUpBend.ANGLE * sitUp.targetValue.coerceIn(0f, 1f) else 0f
        // On its way straight again her back is looked at as if it were.
        val lying = if (legsEnabled && !allFours && lyingBackRelease[0]?.isActive != true) LyingBend.of(sessionState.lyingBack) else null
        val base = preset.resolveCamera(
            legsEnabled, allFours = allFours && legsEnabled, examAngle = vulvaRealism.onBackExamAngle,
            allFoursPlacement = vulvaRealism.onBackAllFoursPlacement, sitUpAngle = sitUpAngle,
            pelvisJoint = vulvaRealism.pelvisJoint,
            freeBlend = if (vulvaRealism.pelvisJoint && vulvaRealism.freePose) freeLegPose.blend else -1f,
            freePose = if (vulvaRealism.pelvisJoint && vulvaRealism.freePose) freeLegPose else null,
            lying = lying
        ).copy(fovDeg = cameraFovDeg)
        if (!responsiveCameraFraming) return base
        val panelOpen = showBetaMenu || showMovementsMenu || showItemsMenu || showCameraSettings
        return if (legsEnabled && !allFours && (preset == CameraAnglePreset.FULL_LEGS ||
                preset == CameraAnglePreset.LEFT_34 || preset == CameraAnglePreset.RIGHT_34)) {
            frameBlossomFullBody(base, viewportAspect, panelOpen && viewportWidthDp < 720f, talkAlphaEnabled, sitUpAngle, lying)
        } else {
            computeResponsiveCameraFraming(
                base = base,
                aspect = viewportAspect,
                viewportWidthDp = viewportWidthDp,
                hasFloatingPanelOpen = panelOpen,
                hasBottomOverlay = talkAlphaEnabled,
                isFullBody = legsEnabled
            )
        }
    }

    fun animateCameraTo(target: VulvaCamera3D) {
        val camSpring = spring<Float>(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow)
        coroutineScope.launch {
            var delta = (target.yawDeg - camYaw.value) % 360f
            if (delta > 180f) delta -= 360f
            if (delta < -180f) delta += 360f
            camYaw.snapTo(target.yawDeg - delta)
            camYaw.animateTo(target.yawDeg, camSpring)
        }
        coroutineScope.launch { camPitch.animateTo(target.pitchDeg, camSpring) }
        coroutineScope.launch { camZoom.animateTo(target.zoom, camSpring) }
        coroutineScope.launch { camTargetX.animateTo(target.targetX, camSpring) }
        coroutineScope.launch { camTargetY.animateTo(target.targetY, camSpring) }
        coroutineScope.launch { camTargetZ.animateTo(target.targetZ, camSpring) }
    }

    fun snapCameraTo(target: VulvaCamera3D) {
        coroutineScope.launch {
            camYaw.snapTo(target.yawDeg)
            camPitch.snapTo(target.pitchDeg)
            camZoom.snapTo(target.zoom)
            camTargetX.snapTo(target.targetX)
            camTargetY.snapTo(target.targetY)
            camTargetZ.snapTo(target.targetZ)
        }
    }

    fun animateToPreset(
        preset: CameraAnglePreset,
        legsEnabled: Boolean = showExperimentalLegs,
        allFours: Boolean = allFoursMode
    ) {
        hasManualCameraAdjustment = false
        activePresetOrdinal = preset.ordinal
        animateCameraTo(resolveFramedPresetCamera(preset, legsEnabled, allFours))
    }

    fun setAllFoursPosition(enabled: Boolean) {
        if (allFoursMode == enabled) return
        if (enabled) {
            if (!showExperimentalLegs) showExperimentalLegs = true
            sessionState.eventGestureController.onEventEndedOrCancelled()
            sessionState.eventGestureController.stopPreview()
            gesturePreviewActive = false
            gesturePreviewStatusText = ""
            blossomSpreadPoseActive = false
            leftArmPose = BlossomArmPose.REST
            rightArmPose = BlossomArmPose.REST
            leftArmActivePose = BlossomArmPose.REST
            rightArmActivePose = BlossomArmPose.REST
            leftArmFromPose = BlossomArmPose.REST
            rightArmFromPose = BlossomArmPose.REST
            clearBackArms()
            clearLyingBack()
            clearLegRaises()
            clitoralRubRadiusScaleState.floatValue = 0f
            sessionLeftFootPlanted = false
            sessionRightFootPlanted = false
            val clampedL = leftLegSpread.value.coerceIn(
                BlossomLegIkRig.ALL_FOURS_MIN_LEG_SPREAD,
                BlossomLegIkRig.ALL_FOURS_MAX_LEG_SPREAD
            )
            val clampedR = rightLegSpread.value.coerceIn(
                BlossomLegIkRig.ALL_FOURS_MIN_LEG_SPREAD,
                BlossomLegIkRig.ALL_FOURS_MAX_LEG_SPREAD
            )
            coroutineScope.launch {
                selfSpreadPose.snapTo(0f)
                leftArmProgress.snapTo(0f)
                rightArmProgress.snapTo(0f)
                leftArmTransition.snapTo(1f)
                rightArmTransition.snapTo(1f)
                leftLegExtend.snapTo(0f)
                rightLegExtend.snapTo(0f)
                frogLegs.snapTo(0f)
                sitUp.snapTo(0f)
                leftLegSpread.snapTo(clampedL)
                rightLegSpread.snapTo(clampedR)
            }
            sessionState.toesTucked = true
            sessionState.supportLevel = 0f
            allFoursMode = true
            hasManualCameraAdjustment = false
            activePresetOrdinal = CameraAnglePreset.EXAM_FRONT.ordinal
            snapCameraTo(resolveFramedPresetCamera(CameraAnglePreset.EXAM_FRONT, legsEnabled = true, allFours = true))
        } else {
            allFoursMode = false
            hasManualCameraAdjustment = false
            val targetPreset = activePreset ?: CameraAnglePreset.EXAM_FRONT
            activePresetOrdinal = targetPreset.ordinal
            snapCameraTo(resolveFramedPresetCamera(targetPreset, legsEnabled = showExperimentalLegs, allFours = false))
        }
    }

    // On Back or All Fours from the menu: out of one of the alpha's positions first, whose ground is not this one's.
    fun choosePosition(allFours: Boolean) {
        val leavingAlphaPosition = allFoursMode && freeLegPose.position != FreePosition.ALL_FOURS
        if (freeLegPose.position != FreePosition.ALL_FOURS) stopAdjustingLegs()
        if (allFours && leavingAlphaPosition) animateToPreset(CameraAnglePreset.EXAM_FRONT)
        setAllFoursPosition(allFours)
    }

    // One of the alpha's positions ([LegControls.ALPHA_POSITIONS]): posed on the all-fours path, on its own ground.
    fun chooseAlphaPosition(position: FreePosition) {
        vulvaRealism = LegControls.adjusting(vulvaRealism)
        freeLegPose = position.start()
        sessionState.supportLevel = 0f
        if (allFoursMode) animateToPreset(CameraAnglePreset.EXAM_FRONT) else setAllFoursPosition(true)
    }

    // The sliders' Reset: back to how the position she is in starts.
    fun resetLegs() {
        val legSpring = spring<Float>(dampingRatio = 0.80f, stiffness = Spring.StiffnessLow)
        coroutineScope.launch { leftLegSpread.animateTo(0f, legSpring) }
        coroutineScope.launch { rightLegSpread.animateTo(0f, legSpring) }
        when {
            !allFoursMode -> {
                setLegExtension(leftTarget = 0f, rightTarget = 0f)
                straightenLyingBack()
                lowerLegs()
                // The alpha's sliders pose her arms too.
                if (freeMovementAlpha) releaseBackArms()
            }
            freeLegPose.position != FreePosition.ALL_FOURS -> freeLegPose = freeLegPose.position.start()
            else -> stopAdjustingLegs()
        }
    }

    fun resetCamera() {
        val defaultFov = VulvaGlTextureView.DEFAULT_FOV_DEG
        cameraFovDeg = defaultFov
        hasManualCameraAdjustment = false
        val camSpring = spring<Float>(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow)
        coroutineScope.launch { camFovDeg.animateTo(defaultFov, camSpring) }
        val defaultPreset = if (showExperimentalLegs && !allFoursMode) CameraAnglePreset.FULL_LEGS else CameraAnglePreset.EXAM_FRONT
        animateToPreset(defaultPreset, legsEnabled = showExperimentalLegs, allFours = allFoursMode)
    }

    // Automatic responsive camera framing for viewport size, orientation, foldables & UI overlays.
    // Strictly skips whenever the user has made an intentional manual camera adjustment!
    LaunchedEffect(
        responsiveCameraFraming,
        cameraFovDeg,
        activePresetOrdinal,
        hasManualCameraAdjustment,
        showExperimentalLegs,
        allFoursMode,
        vulvaRealism.onBackExamAngle,
        vulvaRealism.onBackAllFoursPlacement,
        vulvaRealism.pelvisJoint,
        sitUp.targetValue,
        viewportAspect,
        viewportWidthDp,
        showBetaMenu,
        showMovementsMenu,
        showItemsMenu,
        showCameraSettings,
        talkAlphaEnabled
    ) {
        if (!responsiveCameraFraming || hasManualCameraAdjustment) return@LaunchedEffect
        val preset = activePreset ?: return@LaunchedEffect
        animateCameraTo(resolveFramedPresetCamera(preset, showExperimentalLegs, allFoursMode))
    }

    LaunchedEffect(blossomSpreadPoseActive) {
        if (blossomSpreadPoseActive && selfSpreadPose.value < 0.999f) {
            val startPose = selfSpreadPose.value
            val remaining = (1f - startPose).coerceIn(0.05f, 1f)
            val durationMs = (2500f * remaining).roundToInt().coerceAtLeast(280)
            val startSpreadT = smoothStepPose(0.66f, 1.00f, startPose)
            val activeMaxSpread = vulvaElasticMaxSpread(latestBetaVulvaElasticity)
            val selfOuterCap = min(BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET, activeMaxSpread)
            val selfInnerCap = min(BlossomArmIkRig.SELF_SPREAD_INNER_TARGET, activeMaxSpread)
            val startLO = leftOuterSpread.value
            val startRO = rightOuterSpread.value
            val startLI = leftInnerOpen.value
            val startRI = rightInnerOpen.value
            val targetLO = max(startLO.coerceAtMost(activeMaxSpread), selfOuterCap)
            val targetRO = max(startRO.coerceAtMost(activeMaxSpread), selfOuterCap)
            val targetLI = max(startLI.coerceAtMost(activeMaxSpread), selfInnerCap)
            val targetRI = max(startRI.coerceAtMost(activeMaxSpread), selfInnerCap)

            selfSpreadPose.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
            ) {
                val spreadT = smoothStepPose(0.66f, 1.00f, value)
                if (spreadT > 0.0001f && activePointerCount == 0) {
                    val spreadFrac = if (startSpreadT >= 0.999f) {
                        1f
                    } else {
                        ((spreadT - startSpreadT) / (1f - startSpreadT)).coerceIn(0f, 1f)
                    }
                    val lo = startLO + (targetLO - startLO) * spreadFrac
                    val ro = startRO + (targetRO - startRO) * spreadFrac
                    val li = startLI + (targetLI - startLI) * spreadFrac
                    val ri = startRI + (targetRI - startRI) * spreadFrac
                    coroutineScope.launch {
                        leftOuterSpread.snapTo(lo)
                        rightOuterSpread.snapTo(ro)
                        leftInnerOpen.snapTo(li)
                        rightInnerOpen.snapTo(ri)
                    }
                }
            }
        } else if (!blossomSpreadPoseActive && selfSpreadPose.value > 0.001f) {
            val remaining = selfSpreadPose.value.coerceIn(0.05f, 1f)
            val durationMs = (2215f * remaining).roundToInt().coerceAtLeast(280)
            val startLO = leftOuterSpread.value
            val startRO = rightOuterSpread.value
            val startLI = leftInnerOpen.value
            val startRI = rightInnerOpen.value
            val startSpreadT = smoothStepPose(0.66f, 1.00f, selfSpreadPose.value)

            selfSpreadPose.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
            ) {
                val oneHandStillSpreading = latestLeftArmPose == BlossomArmPose.SPREAD_LABIA_1H_V ||
                    latestRightArmPose == BlossomArmPose.SPREAD_LABIA_1H_V
                if (!latestHoldOpen && !oneHandStillSpreading && activePointerCount == 0 && startSpreadT > 0.001f) {
                    val closeFrac = (smoothStepPose(0.66f, 1.00f, value) / startSpreadT).coerceIn(0f, 1f)
                    coroutineScope.launch {
                        leftOuterSpread.snapTo(startLO * closeFrac)
                        rightOuterSpread.snapTo(startRO * closeFrac)
                        leftInnerOpen.snapTo(startLI * closeFrac)
                        rightInnerOpen.snapTo(startRI * closeFrac)
                    }
                }
            }
            if (latestBetaLife2PosturalSettling) posturalSettleTrigger++
        }
    }

    // Independent Left Arm Pose Choreography (V-Spread, Grab Breast, Upper Chest, Hand Over Mouth, Rest)
    // v73.0: Switching directly between two active poses glides smoothly along a body-clearing arc instead of returning to REST first.
    LaunchedEffect(leftArmPose) {
        // 2-hand spread is a real per-side hold, so 1H V <-> 2H re-grips directly instead of dropping to REST first
        val target = leftArmPose
        val prevPose = if (leftArmFromPose != BlossomArmPose.REST && leftArmTransition.value < 0.45f) {
            leftArmFromPose
        } else {
            leftArmActivePose
        }
        val canDirectTransition = prevPose != BlossomArmPose.REST &&
            target != BlossomArmPose.REST &&
            prevPose != target &&
            leftArmProgress.value > 0.35f

        if (canDirectTransition) {
            val durTransition = if (prevPose == BlossomArmPose.SPREAD_LABIA_1H_V ||
                target == BlossomArmPose.SPREAD_LABIA_1H_V ||
                prevPose == BlossomArmPose.RUB_CLITORIS ||
                target == BlossomArmPose.RUB_CLITORIS
            ) {
                1120
            } else {
                860
            }
            val activeMaxSpread = vulvaElasticMaxSpread(latestBetaVulvaElasticity)
            val targetOuter = min(BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET, activeMaxSpread)
            val targetInner = min(BlossomArmIkRig.SELF_SPREAD_INNER_TARGET, activeMaxSpread)
            val startLO = leftOuterSpread.value
            val startRO = rightOuterSpread.value
            val startLI = leftInnerOpen.value
            val startRI = rightInnerOpen.value
            val startHood = hoodRetraction.value
            val startBX = leftBreastX.value
            val startBY = leftBreastY.value

            leftArmFromPose = prevPose
            leftArmActivePose = target
            leftArmProgress.snapTo(1f)
            leftArmTransition.snapTo(0f)

            leftArmTransition.animateTo(1f, tween(durTransition, easing = FastOutSlowInEasing)) {
                if (activePointerCount == 0) {
                    val releaseKeep = 1f - smoothStepPose(0.0f, 0.42f, value)
                    val engageFrac = smoothStepPose(0.58f, 1.0f, value)
                    if (value <= 0.46f) {
                        if (prevPose == BlossomArmPose.SPREAD_LABIA_1H_V &&
                            !latestHoldOpen &&
                            !latestBlossomSpreadPoseActive &&
                            latestRightArmPose != BlossomArmPose.SPREAD_LABIA_1H_V
                        ) {
                            coroutineScope.launch {
                                leftOuterSpread.snapTo(startLO * releaseKeep)
                                rightOuterSpread.snapTo(startRO * releaseKeep)
                                leftInnerOpen.snapTo(startLI * releaseKeep)
                                rightInnerOpen.snapTo(startRI * releaseKeep)
                                hoodRetraction.snapTo(startHood * releaseKeep)
                            }
                        } else if (prevPose == BlossomArmPose.GRAB_BREAST) {
                            coroutineScope.launch {
                                leftBreastX.snapTo(startBX * releaseKeep)
                                leftBreastY.snapTo(startBY * releaseKeep)
                            }
                        }
                    }
                    if (engageFrac > 0.0001f) {
                        when (target) {
                            BlossomArmPose.SPREAD_LABIA_1H_V -> {
                                val keepsSpread = prevPose == BlossomArmPose.SPREAD_LABIA_1H_V ||
                                    prevPose == BlossomArmPose.SPREAD_LABIA_2H
                                val baseLO = if (keepsSpread) startLO else 0f
                                val baseRO = if (keepsSpread) startRO else 0f
                                val baseLI = if (keepsSpread) startLI else 0f
                                val baseRI = if (keepsSpread) startRI else 0f
                                val baseHood = if (keepsSpread) startHood else 0f
                                val lo = baseLO + (max(baseLO.coerceAtMost(activeMaxSpread), targetOuter) - baseLO) * engageFrac
                                val ro = baseRO + (max(baseRO.coerceAtMost(activeMaxSpread), targetOuter) - baseRO) * engageFrac
                                val li = baseLI + (max(baseLI.coerceAtMost(activeMaxSpread), targetInner) - baseLI) * engageFrac
                                val ri = baseRI + (max(baseRI.coerceAtMost(activeMaxSpread), targetInner) - baseRI) * engageFrac
                                val hood = baseHood + (max(baseHood, BlossomArmIkRig.ONE_HAND_V_HOOD_LIFT_TARGET) - baseHood) * engageFrac
                                coroutineScope.launch {
                                    leftOuterSpread.snapTo(lo)
                                    rightOuterSpread.snapTo(ro)
                                    leftInnerOpen.snapTo(li)
                                    rightInnerOpen.snapTo(ri)
                                    hoodRetraction.snapTo(hood)
                                }
                            }
                            BlossomArmPose.GRAB_BREAST -> {
                                val bx = +BlossomArmIkRig.BREAST_GRAB_SHIFT_X_MAG * engageFrac
                                val by = +BlossomArmIkRig.BREAST_GRAB_SHIFT_Y_MAG * engageFrac
                                coroutineScope.launch {
                                    leftBreastX.snapTo(bx)
                                    leftBreastY.snapTo(by)
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }
            leftArmFromPose = BlossomArmPose.REST
            if (prevPose == BlossomArmPose.GRAB_BREAST && target != BlossomArmPose.GRAB_BREAST) {
                launch { leftBreastX.animateTo(0f, tween(200, easing = FastOutSlowInEasing)) }
                launch { leftBreastY.animateTo(0f, tween(200, easing = FastOutSlowInEasing)) }
            }
            if ((prevPose == BlossomArmPose.SPREAD_LABIA_1H_V || prevPose == BlossomArmPose.RUB_CLITORIS) &&
                !latestHoldOpen &&
                latestRightArmPose != BlossomArmPose.SPREAD_LABIA_1H_V &&
                target != BlossomArmPose.SPREAD_LABIA_1H_V &&
                target != BlossomArmPose.RUB_CLITORIS
            ) {
                launch { hoodRetraction.animateTo(0f, tween(220, easing = FastOutSlowInEasing)) }
            }
            return@LaunchedEffect
        }

        leftArmFromPose = BlossomArmPose.REST
        leftArmTransition.snapTo(1f)
        if (leftArmActivePose != target && leftArmProgress.value > 0.001f) {
            val prevLowerPose = leftArmActivePose
            val startP = leftArmProgress.value
            // Leaving the 2-hand spread keeps step with selfSpreadPose closing the labia (2215 ms full)
            val durDown = if (prevLowerPose == BlossomArmPose.SPREAD_LABIA_2H) {
                (2215f * startP).roundToInt().coerceIn(280, 2300)
            } else {
                (1150f * startP).roundToInt().coerceIn(220, 1250)
            }
            val startLO = leftOuterSpread.value
            val startRO = rightOuterSpread.value
            val startLI = leftInnerOpen.value
            val startRI = rightInnerOpen.value
            val startHood = hoodRetraction.value
            val startBX = leftBreastX.value
            val startBY = leftBreastY.value
            val startT = smoothStepPose(0.60f, 1.00f, startP)
            leftArmProgress.animateTo(0f, tween(durDown, easing = FastOutSlowInEasing)) {
                if (activePointerCount == 0 && startT > 0.001f) {
                    val f = (smoothStepPose(0.60f, 1.00f, value) / startT).coerceIn(0f, 1f)
                    if (prevLowerPose == BlossomArmPose.SPREAD_LABIA_1H_V &&
                        !latestHoldOpen &&
                        !latestBlossomSpreadPoseActive &&
                        latestRightArmPose != BlossomArmPose.SPREAD_LABIA_1H_V
                    ) {
                        coroutineScope.launch {
                            leftOuterSpread.snapTo(startLO * f)
                            rightOuterSpread.snapTo(startRO * f)
                            leftInnerOpen.snapTo(startLI * f)
                            rightInnerOpen.snapTo(startRI * f)
                            hoodRetraction.snapTo(startHood * f)
                        }
                    } else if (prevLowerPose == BlossomArmPose.GRAB_BREAST) {
                        coroutineScope.launch {
                            leftBreastX.snapTo(startBX * f)
                            leftBreastY.snapTo(startBY * f)
                        }
                    }
                }
            }
            if (prevLowerPose == BlossomArmPose.GRAB_BREAST && target != BlossomArmPose.GRAB_BREAST) {
                launch { leftBreastX.animateTo(0f, tween(220, easing = FastOutSlowInEasing)) }
                launch { leftBreastY.animateTo(0f, tween(220, easing = FastOutSlowInEasing)) }
            }
            if ((prevLowerPose == BlossomArmPose.SPREAD_LABIA_1H_V || prevLowerPose == BlossomArmPose.RUB_CLITORIS) &&
                !latestHoldOpen &&
                latestRightArmPose != BlossomArmPose.SPREAD_LABIA_1H_V &&
                target != BlossomArmPose.SPREAD_LABIA_1H_V &&
                target != BlossomArmPose.RUB_CLITORIS
            ) {
                launch { hoodRetraction.animateTo(0f, tween(240, easing = FastOutSlowInEasing)) }
            }
        }
        leftArmActivePose = target
        if (target != BlossomArmPose.REST && leftArmProgress.value < 0.999f) {
            val startP = leftArmProgress.value
            val remaining = (1f - startP).coerceIn(0.05f, 1f)
            val baseMs = when (target) {
                // Matches selfSpreadPose (2500 ms) so the hands reach and spread in step with the labia
                BlossomArmPose.SPREAD_LABIA_2H -> 2500f
                BlossomArmPose.SPREAD_LABIA_1H_V,
                BlossomArmPose.RUB_CLITORIS -> 1750f
                BlossomArmPose.GRAB_BREAST -> 1320f
                BlossomArmPose.HAND_OVER_MOUTH -> 1380f
                BlossomArmPose.UPPER_CHEST_REST -> 1320f
                else -> 1200f
            }
            val durUp = (baseMs * remaining).roundToInt().coerceAtLeast(240)
            val activeMaxSpread = vulvaElasticMaxSpread(latestBetaVulvaElasticity)
            val targetOuter = min(BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET, activeMaxSpread)
            val targetInner = min(BlossomArmIkRig.SELF_SPREAD_INNER_TARGET, activeMaxSpread)
            val startLO = leftOuterSpread.value
            val startRO = rightOuterSpread.value
            val startLI = leftInnerOpen.value
            val startRI = rightInnerOpen.value
            val startHood = hoodRetraction.value
            val startBX = leftBreastX.value
            val startBY = leftBreastY.value
            val startT = smoothStepPose(0.62f, 1.00f, startP)
            leftArmProgress.animateTo(1f, tween(durUp, easing = FastOutSlowInEasing)) {
                val t = smoothStepPose(0.62f, 1.00f, value)
                if (t > 0.0001f && activePointerCount == 0) {
                    val frac = if (startT >= 0.999f) 1f else ((t - startT) / (1f - startT)).coerceIn(0f, 1f)
                    when (target) {
                        BlossomArmPose.SPREAD_LABIA_1H_V -> {
                            val lo = startLO + (max(startLO.coerceAtMost(activeMaxSpread), targetOuter) - startLO) * frac
                            val ro = startRO + (max(startRO.coerceAtMost(activeMaxSpread), targetOuter) - startRO) * frac
                            val li = startLI + (max(startLI.coerceAtMost(activeMaxSpread), targetInner) - startLI) * frac
                            val ri = startRI + (max(startRI.coerceAtMost(activeMaxSpread), targetInner) - startRI) * frac
                            val hood = startHood + (max(startHood, BlossomArmIkRig.ONE_HAND_V_HOOD_LIFT_TARGET) - startHood) * frac
                            coroutineScope.launch {
                                leftOuterSpread.snapTo(lo)
                                rightOuterSpread.snapTo(ro)
                                leftInnerOpen.snapTo(li)
                                rightInnerOpen.snapTo(ri)
                                hoodRetraction.snapTo(hood)
                            }
                        }
                        BlossomArmPose.GRAB_BREAST -> {
                            val bx = startBX + (+BlossomArmIkRig.BREAST_GRAB_SHIFT_X_MAG - startBX) * frac
                            val by = startBY + (+BlossomArmIkRig.BREAST_GRAB_SHIFT_Y_MAG - startBY) * frac
                            coroutineScope.launch {
                                leftBreastX.snapTo(bx)
                                leftBreastY.snapTo(by)
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    // Independent Right Arm Pose Choreography (V-Spread, Grab Breast, Upper Chest, Hand Over Mouth, Rest)
    // v73.0: Switching directly between two active poses glides smoothly along a body-clearing arc instead of returning to REST first.
    LaunchedEffect(rightArmPose) {
        // 2-hand spread is a real per-side hold, so 1H V <-> 2H re-grips directly instead of dropping to REST first
        val target = rightArmPose
        val prevPose = if (rightArmFromPose != BlossomArmPose.REST && rightArmTransition.value < 0.45f) {
            rightArmFromPose
        } else {
            rightArmActivePose
        }
        val canDirectTransition = prevPose != BlossomArmPose.REST &&
            target != BlossomArmPose.REST &&
            prevPose != target &&
            rightArmProgress.value > 0.35f

        if (canDirectTransition) {
            val durTransition = if (prevPose == BlossomArmPose.SPREAD_LABIA_1H_V ||
                target == BlossomArmPose.SPREAD_LABIA_1H_V ||
                prevPose == BlossomArmPose.RUB_CLITORIS ||
                target == BlossomArmPose.RUB_CLITORIS
            ) {
                1120
            } else {
                860
            }
            val activeMaxSpread = vulvaElasticMaxSpread(latestBetaVulvaElasticity)
            val targetOuter = min(BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET, activeMaxSpread)
            val targetInner = min(BlossomArmIkRig.SELF_SPREAD_INNER_TARGET, activeMaxSpread)
            val startLO = leftOuterSpread.value
            val startRO = rightOuterSpread.value
            val startLI = leftInnerOpen.value
            val startRI = rightInnerOpen.value
            val startHood = hoodRetraction.value
            val startBX = rightBreastX.value
            val startBY = rightBreastY.value

            rightArmFromPose = prevPose
            rightArmActivePose = target
            rightArmProgress.snapTo(1f)
            rightArmTransition.snapTo(0f)

            rightArmTransition.animateTo(1f, tween(durTransition, easing = FastOutSlowInEasing)) {
                if (activePointerCount == 0) {
                    val releaseKeep = 1f - smoothStepPose(0.0f, 0.42f, value)
                    val engageFrac = smoothStepPose(0.58f, 1.0f, value)
                    if (value <= 0.46f) {
                        if (prevPose == BlossomArmPose.SPREAD_LABIA_1H_V &&
                            !latestHoldOpen &&
                            !latestBlossomSpreadPoseActive &&
                            latestLeftArmPose != BlossomArmPose.SPREAD_LABIA_1H_V
                        ) {
                            coroutineScope.launch {
                                leftOuterSpread.snapTo(startLO * releaseKeep)
                                rightOuterSpread.snapTo(startRO * releaseKeep)
                                leftInnerOpen.snapTo(startLI * releaseKeep)
                                rightInnerOpen.snapTo(startRI * releaseKeep)
                                hoodRetraction.snapTo(startHood * releaseKeep)
                            }
                        } else if (prevPose == BlossomArmPose.GRAB_BREAST) {
                            coroutineScope.launch {
                                rightBreastX.snapTo(startBX * releaseKeep)
                                rightBreastY.snapTo(startBY * releaseKeep)
                            }
                        }
                    }
                    if (engageFrac > 0.0001f) {
                        when (target) {
                            BlossomArmPose.SPREAD_LABIA_1H_V -> {
                                val keepsSpread = prevPose == BlossomArmPose.SPREAD_LABIA_1H_V ||
                                    prevPose == BlossomArmPose.SPREAD_LABIA_2H
                                val baseLO = if (keepsSpread) startLO else 0f
                                val baseRO = if (keepsSpread) startRO else 0f
                                val baseLI = if (keepsSpread) startLI else 0f
                                val baseRI = if (keepsSpread) startRI else 0f
                                val baseHood = if (keepsSpread) startHood else 0f
                                val lo = baseLO + (max(baseLO.coerceAtMost(activeMaxSpread), targetOuter) - baseLO) * engageFrac
                                val ro = baseRO + (max(baseRO.coerceAtMost(activeMaxSpread), targetOuter) - baseRO) * engageFrac
                                val li = baseLI + (max(baseLI.coerceAtMost(activeMaxSpread), targetInner) - baseLI) * engageFrac
                                val ri = baseRI + (max(baseRI.coerceAtMost(activeMaxSpread), targetInner) - baseRI) * engageFrac
                                val hood = baseHood + (max(baseHood, BlossomArmIkRig.ONE_HAND_V_HOOD_LIFT_TARGET) - baseHood) * engageFrac
                                coroutineScope.launch {
                                    leftOuterSpread.snapTo(lo)
                                    rightOuterSpread.snapTo(ro)
                                    leftInnerOpen.snapTo(li)
                                    rightInnerOpen.snapTo(ri)
                                    hoodRetraction.snapTo(hood)
                                }
                            }
                            BlossomArmPose.GRAB_BREAST -> {
                                val bx = -BlossomArmIkRig.BREAST_GRAB_SHIFT_X_MAG * engageFrac
                                val by = +BlossomArmIkRig.BREAST_GRAB_SHIFT_Y_MAG * engageFrac
                                coroutineScope.launch {
                                    rightBreastX.snapTo(bx)
                                    rightBreastY.snapTo(by)
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }
            rightArmFromPose = BlossomArmPose.REST
            if (prevPose == BlossomArmPose.GRAB_BREAST && target != BlossomArmPose.GRAB_BREAST) {
                launch { rightBreastX.animateTo(0f, tween(200, easing = FastOutSlowInEasing)) }
                launch { rightBreastY.animateTo(0f, tween(200, easing = FastOutSlowInEasing)) }
            }
            if ((prevPose == BlossomArmPose.SPREAD_LABIA_1H_V || prevPose == BlossomArmPose.RUB_CLITORIS) &&
                !latestHoldOpen &&
                latestLeftArmPose != BlossomArmPose.SPREAD_LABIA_1H_V &&
                target != BlossomArmPose.SPREAD_LABIA_1H_V &&
                target != BlossomArmPose.RUB_CLITORIS
            ) {
                launch { hoodRetraction.animateTo(0f, tween(220, easing = FastOutSlowInEasing)) }
            }
            return@LaunchedEffect
        }

        rightArmFromPose = BlossomArmPose.REST
        rightArmTransition.snapTo(1f)
        if (rightArmActivePose != target && rightArmProgress.value > 0.001f) {
            val prevLowerPose = rightArmActivePose
            val startP = rightArmProgress.value
            // Leaving the 2-hand spread keeps step with selfSpreadPose closing the labia (2215 ms full)
            val durDown = if (prevLowerPose == BlossomArmPose.SPREAD_LABIA_2H) {
                (2215f * startP).roundToInt().coerceIn(280, 2300)
            } else {
                (1150f * startP).roundToInt().coerceIn(220, 1250)
            }
            val startLO = leftOuterSpread.value
            val startRO = rightOuterSpread.value
            val startLI = leftInnerOpen.value
            val startRI = rightInnerOpen.value
            val startHood = hoodRetraction.value
            val startBX = rightBreastX.value
            val startBY = rightBreastY.value
            val startT = smoothStepPose(0.60f, 1.00f, startP)
            rightArmProgress.animateTo(0f, tween(durDown, easing = FastOutSlowInEasing)) {
                if (activePointerCount == 0 && startT > 0.001f) {
                    val f = (smoothStepPose(0.60f, 1.00f, value) / startT).coerceIn(0f, 1f)
                    if (prevLowerPose == BlossomArmPose.SPREAD_LABIA_1H_V &&
                        !latestHoldOpen &&
                        !latestBlossomSpreadPoseActive &&
                        latestLeftArmPose != BlossomArmPose.SPREAD_LABIA_1H_V
                    ) {
                        coroutineScope.launch {
                            leftOuterSpread.snapTo(startLO * f)
                            rightOuterSpread.snapTo(startRO * f)
                            leftInnerOpen.snapTo(startLI * f)
                            rightInnerOpen.snapTo(startRI * f)
                            hoodRetraction.snapTo(startHood * f)
                        }
                    } else if (prevLowerPose == BlossomArmPose.GRAB_BREAST) {
                        coroutineScope.launch {
                            rightBreastX.snapTo(startBX * f)
                            rightBreastY.snapTo(startBY * f)
                        }
                    }
                }
            }
            if (prevLowerPose == BlossomArmPose.GRAB_BREAST && target != BlossomArmPose.GRAB_BREAST) {
                launch { rightBreastX.animateTo(0f, tween(220, easing = FastOutSlowInEasing)) }
                launch { rightBreastY.animateTo(0f, tween(220, easing = FastOutSlowInEasing)) }
            }
            if ((prevLowerPose == BlossomArmPose.SPREAD_LABIA_1H_V || prevLowerPose == BlossomArmPose.RUB_CLITORIS) &&
                !latestHoldOpen &&
                latestLeftArmPose != BlossomArmPose.SPREAD_LABIA_1H_V &&
                target != BlossomArmPose.SPREAD_LABIA_1H_V &&
                target != BlossomArmPose.RUB_CLITORIS
            ) {
                launch { hoodRetraction.animateTo(0f, tween(240, easing = FastOutSlowInEasing)) }
            }
        }
        rightArmActivePose = target
        if (target != BlossomArmPose.REST && rightArmProgress.value < 0.999f) {
            val startP = rightArmProgress.value
            val remaining = (1f - startP).coerceIn(0.05f, 1f)
            val baseMs = when (target) {
                // Matches selfSpreadPose (2500 ms) so the hands reach and spread in step with the labia
                BlossomArmPose.SPREAD_LABIA_2H -> 2500f
                BlossomArmPose.SPREAD_LABIA_1H_V,
                BlossomArmPose.RUB_CLITORIS -> 1750f
                BlossomArmPose.GRAB_BREAST -> 1320f
                BlossomArmPose.HAND_OVER_MOUTH -> 1380f
                BlossomArmPose.UPPER_CHEST_REST -> 1320f
                else -> 1200f
            }
            val durUp = (baseMs * remaining).roundToInt().coerceAtLeast(240)
            val activeMaxSpread = vulvaElasticMaxSpread(latestBetaVulvaElasticity)
            val targetOuter = min(BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET, activeMaxSpread)
            val targetInner = min(BlossomArmIkRig.SELF_SPREAD_INNER_TARGET, activeMaxSpread)
            val startLO = leftOuterSpread.value
            val startRO = rightOuterSpread.value
            val startLI = leftInnerOpen.value
            val startRI = rightInnerOpen.value
            val startHood = hoodRetraction.value
            val startBX = rightBreastX.value
            val startBY = rightBreastY.value
            val startT = smoothStepPose(0.62f, 1.00f, startP)
            rightArmProgress.animateTo(1f, tween(durUp, easing = FastOutSlowInEasing)) {
                val t = smoothStepPose(0.62f, 1.00f, value)
                if (t > 0.0001f && activePointerCount == 0) {
                    val frac = if (startT >= 0.999f) 1f else ((t - startT) / (1f - startT)).coerceIn(0f, 1f)
                    when (target) {
                        BlossomArmPose.SPREAD_LABIA_1H_V -> {
                            val lo = startLO + (max(startLO.coerceAtMost(activeMaxSpread), targetOuter) - startLO) * frac
                            val ro = startRO + (max(startRO.coerceAtMost(activeMaxSpread), targetOuter) - startRO) * frac
                            val li = startLI + (max(startLI.coerceAtMost(activeMaxSpread), targetInner) - startLI) * frac
                            val ri = startRI + (max(startRI.coerceAtMost(activeMaxSpread), targetInner) - startRI) * frac
                            val hood = startHood + (max(startHood, BlossomArmIkRig.ONE_HAND_V_HOOD_LIFT_TARGET) - startHood) * frac
                            coroutineScope.launch {
                                leftOuterSpread.snapTo(lo)
                                rightOuterSpread.snapTo(ro)
                                leftInnerOpen.snapTo(li)
                                rightInnerOpen.snapTo(ri)
                                hoodRetraction.snapTo(hood)
                            }
                        }
                        BlossomArmPose.GRAB_BREAST -> {
                            val bx = startBX + (-BlossomArmIkRig.BREAST_GRAB_SHIFT_X_MAG - startBX) * frac
                            val by = startBY + (+BlossomArmIkRig.BREAST_GRAB_SHIFT_Y_MAG - startBY) * frac
                            coroutineScope.launch {
                                rightBreastX.snapTo(bx)
                                rightBreastY.snapTo(by)
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    // Butt plug hold-and-drag: while a finger holds the base, the stretch and motion of the plug drive heart-rate
    // stimulus and moans; let go and the ring draws it back in (BlossomButtPlugDrag.settle), moans easing as it seats.
    LaunchedEffect(showSpeculum) {
        // Each time it is added it starts barely in, tips just past the opening.
        if (!showSpeculum) {
            speculumInsert.snapTo(0f)
            return@LaunchedEffect
        }
        // While it is moved: a mild stimulus (a third of the plug's), and no moans. A quick push, the blades
        // starting to open or the tips reaching the cervix make her catch her breath and wince.
        val flinch = BlossomSpeculumFlinch()
        var lastNs = System.nanoTime()
        var lastIns = speculumInsert.value
        var speed = 0f
        var lastStimMs = 0L
        while (true) {
            delay(16L)
            val nowNs = System.nanoTime()
            val dtSec = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            lastNs = nowNs
            val ins = speculumInsert.value
            speed += ((ins - lastIns) / dtSec - speed) * min(1f, dtSec * 10f)
            lastIns = ins
            val nowMs = System.currentTimeMillis()
            if (abs(speed) > 0.02f && nowMs - lastStimMs >= 42L) {
                lastStimMs = nowMs
                registerPhysiologicalStimulus(
                    BlossomSpeculumBuilder.stimulusLevel(ins, speed),
                    isDragMotion = abs(speed) > 0.05f
                )
            }
            val strength = flinch.step(ins, dtSec, nowMs) ?: continue
            if (latestPeakEpisodeActive || latestPeakPreEventActive) continue
            // A sharp breath in through parted lips, then lips pressed together, and slowly let go.
            if (manualMouthOpen.value < 0.05f) {
                launch {
                    peakMouthOpen.animateTo(0.20f + 0.14f * strength, tween(110, easing = FastOutSlowInEasing))
                    delay(150L)
                    peakMouthOpen.animateTo(0.01f, tween(200, easing = FastOutSlowInEasing))
                    delay((420 + 320 * strength).toLong())
                    peakMouthOpen.animateTo(0.10f, tween(480, easing = FastOutSlowInEasing))
                    peakMouthOpen.animateTo(0f, tween(620, easing = FastOutSlowInEasing))
                }
            }
            // Brows drawn down and together, and a small jerk of the head.
            launch {
                val browBefore = faceBrow.value
                faceBrow.animateTo(-0.65f * strength, tween(120, easing = FastOutSlowInEasing))
                delay((520 + 300 * strength).toLong())
                faceBrow.animateTo(browBefore, tween(900, easing = FastOutSlowInEasing))
            }
            launch {
                peakHeadPitch.animateTo(-0.10f * strength, tween(140, easing = FastOutSlowInEasing))
                peakHeadPitch.animateTo(0f, tween(900, easing = FastOutSlowInEasing))
            }
        }
    }
    // Vibrator, dildo or tampon: each starts barely in; only the vibrator can vibrate. A fresh tampon is clean, and
    // picks up a little blood each time it is pulled back out after being well in.
    LaunchedEffect(canalToy) {
        // The penis starts out hovering in front of her, a little gap between its tip and her opening.
        canalToyInsert.snapTo(BlossomCanalToyBuilder.startInsert(canalToy))
        canalToyStain.floatValue = 0f
        // A fresh item is dry. Whatever a penis left in her goes on seeping out after it is taken away.
        canalToyWet.floatValue = 0f
        canalToyWetReach.floatValue = 0f
        canalToyThrob.floatValue = 0f
        penisSpurtT.floatValue = -1f
        if (canalToy != BlossomCanalToyBuilder.VIBRATOR && vibratorOn) vibratorOn = false
        if (canalToy != BlossomCanalToyBuilder.TAMPON) return@LaunchedEffect
        var wasIn = false
        while (true) {
            delay(50L)
            val ins = canalToyInsert.value
            if (ins > TAMPON_WELL_IN) wasIn = true
            if (wasIn && ins < TAMPON_PULLED_OUT) {
                wasIn = false
                canalToyStain.floatValue = min(1f, canalToyStain.floatValue + TAMPON_STAIN_PER_PULL)
            }
        }
    }
    // The vibrator stirs her like the butt plug does: moving it, or letting it vibrate (which counts as steady
    // motion even when it is held still), drives heart-rate stimulus and moans. It shakes on screen and the phone
    // buzzes lightly while it runs. The tampon has no effect on her.
    LaunchedEffect(canalToy, vibratorOn) {
        val vib = canalToy == BlossomCanalToyBuilder.VIBRATOR && vibratorOn
        if (!vib) canalToyBuzz.floatValue = 0f
        if (!BlossomCanalToyBuilder.isToy(canalToy)) {
            toyMoanActive = false
            toyMoanIntensity = 0f
            return@LaunchedEffect
        }
        var lastNs = System.nanoTime()
        var lastIns = canalToyInsert.value
        var speed = 0f
        var lastStimMs = 0L
        var lastBuzzMs = 0L
        var phase = 0f
        var wet = canalToyWet.floatValue
        var reach = canalToyWetReach.floatValue
        val arousal = PenisArousal()
        val cervixPress = PenisCervixPress()
        val pulseRng = kotlin.random.Random(System.nanoTime())
        var throbStartNs = 0L
        var spurtsDone = 0
        var refractoryUntilMs = 0L
        var hapticQuietUntilMs = 0L
        var tapComesSeen = penisTapComeRequests
        try {
        while (true) {
            delay(16L)
            val nowNs = System.nanoTime()
            val dtSec = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            lastNs = nowNs
            val ins = canalToyInsert.value
            speed += ((ins - lastIns) / dtSec - speed) * min(1f, dtSec * 10f)
            // Her wetness gathers on whatever has been inside her, a little more with every stroke in and out.
            val inside = BlossomCanalToyBuilder.isInside(canalToy, ins)
            if (inside) wet = BlossomCanalToyBuilder.wetAfter(wet, ins - lastIns)
            reach = max(reach, BlossomCanalToyBuilder.tipDepth(canalToy, ins))
            if (abs(wet - canalToyWet.floatValue) > 0.004f) canalToyWet.floatValue = wet
            if (abs(reach - canalToyWetReach.floatValue) > 0.004f) canalToyWetReach.floatValue = reach
            lastIns = ins
            val nowMs = System.currentTimeMillis()
            val pen = BlossomCanalToyBuilder.penetration(canalToy, ins)
            legDrive[0] = (0.65f * pen + 0.35f * (if (inside) min(1f, abs(speed) * 0.8f) else 0f)).coerceIn(0f, 1f)
            if (canalToy == BlossomCanalToyBuilder.PENIS) {
                // Thrusting brings him closer (the phone hums, faint at first and strong just before he comes, and
                // goes quiet within a moment of him stopping); enough quick, deep thrusts and he comes, at the next
                // push in, up to five times. He throbs as he does and the phone gives two or three hard pulses.
                val mayCome = nowMs >= refractoryUntilMs && creampieFlow.loads < BlossomCreampieBuilder.MAX_LOADS
                val tapCome = penisTapComeRequests != tapComesSeen
                tapComesSeen = penisTapComeRequests
                if (tapCome && mayCome) arousal.forceCome()
                if (arousal.step(ins, speed, dtSec, nowMs, mayCome) || (tapCome && mayCome)) {
                    refractoryUntilMs = nowMs + PENIS_REFRACTORY_MS
                    throbStartNs = nowNs
                    spurtsDone = 0
                    creampieFlow.beginLoad()
                    creampieLoadCount = creampieFlow.loads
                    creampieActive = true
                    if (latestHapticsEnabled) {
                        if (pulseRng.nextBoolean()) {
                            hapticsEngine.playIrregularPeakWaveform(PenisArousal.COME_PULSE_TIMINGS_3, PenisArousal.COME_PULSE_AMPS_3)
                        } else {
                            hapticsEngine.playIrregularPeakWaveform(PenisArousal.COME_PULSE_TIMINGS_2, PenisArousal.COME_PULSE_AMPS_2)
                        }
                    }
                    hapticQuietUntilMs = nowMs + PENIS_COME_HAPTIC_QUIET_MS
                }
                val tThrob = if (throbStartNs != 0L) (nowNs - throbStartNs) / 1_000_000_000f else 99f
                val throb = BlossomCanalToyBuilder.penisThrobAt(tThrob)
                if (abs(throb - canalToyThrob.floatValue) > 0.003f || (throb < 0.003f && canalToyThrob.floatValue != 0f)) {
                    canalToyThrob.floatValue = if (throb < 0.003f) 0f else throb
                }
                // Each throb is a spurt: into her while the tip is in her, else across the gap onto her opening
                // (it lands a moment after it leaves the tip).
                val times = BlossomCanalToyBuilder.THROB_TIMES
                while (throbStartNs != 0L && spurtsDone < times.size &&
                    tThrob >= times[spurtsDone] + (if (inside) 0f else PENIS_SPURT_FLIGHT_SEC)
                ) {
                    creampieFlow.deposit(BlossomCanalToyBuilder.SPURT_SHARES[spurtsDone], intoHer = inside)
                    spurtsDone++
                }
                val spurtT = if (tThrob < PENIS_SPURT_SHOW_SEC) tThrob else -1f
                if (spurtT != penisSpurtT.floatValue) penisSpurtT.floatValue = spurtT
                if (latestHapticsEnabled && nowMs >= hapticQuietUntilMs && nowMs - lastBuzzMs >= PENIS_BUZZ_EVERY_MS) {
                    val buzz = arousal.buzz
                    if (buzz > 0.02f) {
                        lastBuzzMs = nowMs
                        hapticsEngine.playContinuousIntensity(buzz, PENIS_BUZZ_SLICE_MS)
                    }
                }
                // Pushed on against her cervix: a moan, a catch in her face, and her legs jerk.
                val press = cervixPress.step(ins, dtSec, nowMs)
                if (press != null) {
                    registerPhysiologicalStimulus(min(1f, 0.75f + 0.25f * press), isDragMotion = true)
                    legDrive[1] = max(legDrive[1], press)
                    if (!latestPeakEpisodeActive && !latestPeakPreEventActive) {
                        if (peakAudioEngine.currentMode == BlossomPeakAudioEngine.AudioMode.PLUG_MOAN) {
                            peakAudioEngine.requestMoan(0.55f + 0.45f * press)
                        } else {
                            cervixMoanStrength = 0.55f + 0.45f * press
                            cervixMoanTick++
                        }
                        launch {
                            val browBefore = faceBrow.value
                            faceBrow.animateTo(-0.35f * press, tween(140, easing = FastOutSlowInEasing))
                            delay(520L)
                            faceBrow.animateTo(browBefore, tween(800, easing = FastOutSlowInEasing))
                        }
                        launch {
                            peakHeadPitch.animateTo(-0.07f * press, tween(160, easing = FastOutSlowInEasing))
                            peakHeadPitch.animateTo(0f, tween(900, easing = FastOutSlowInEasing))
                        }
                    }
                }
            }
            if (vib) {
                phase = (phase + 1.37f) % 997f
                canalToyBuzz.floatValue = phase + 0.5f
                if (latestHapticsEnabled && nowMs - lastBuzzMs >= 220L) {
                    lastBuzzMs = nowMs
                    hapticsEngine.playContinuousIntensity(0.16f, 240L)
                }
            }
            if (inside && (vib || abs(speed) > 0.02f) && nowMs - lastStimMs >= 42L) {
                lastStimMs = nowMs
                registerPhysiologicalStimulus(
                    BlossomCanalToyBuilder.stimulusLevel(canalToy, ins, speed, vib),
                    isDragMotion = vib || abs(speed) > 0.05f
                )
            }
            val insIn = if (inside) ins.coerceIn(0f, 1f) else 0f
            toyMoanIntensity = (0.75f * insIn + 0.25f * (if (vib) 1f else min(1f, abs(speed) * 0.6f))).coerceIn(0f, 1f)
            toyMoanActive = inside && if (toyMoanActive) {
                (vib && insIn > 0.15f) || abs(speed) > 0.10f
            } else {
                (vib && insIn > 0.30f) || abs(speed) > 0.25f
            }
        }
        } finally {
            legDrive[0] = 0f
            penisSpurtT.floatValue = -1f
        }
    }
    LaunchedEffect(showButtPlug, buttPlugHeld) {
        if (!showButtPlug) {
            buttPlugWithdraw.snapTo(0f)
            plugMoanActive = false
            plugMoanIntensity = 0f
            return@LaunchedEffect
        }
        var lastNs = System.nanoTime()
        var lastW = buttPlugWithdraw.value
        var lastStimPushMs = 0L
        var speedSmoothed = 0f
        while (true) {
            delay(16L)
            val nowNs = System.nanoTime()
            val dtSec = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            lastNs = nowNs
            if (!buttPlugHeld && buttPlugWithdraw.value > 0f) {
                buttPlugWithdraw.snapTo(BlossomButtPlugDrag.settle(buttPlugWithdraw.value, dtSec))
            }
            val w = buttPlugWithdraw.value
            speedSmoothed += ((w - lastW) / dtSec - speedSmoothed) * min(1f, dtSec * 10f)
            lastW = w
            if (buttPlugHeld) {
                val nowMs = System.currentTimeMillis()
                if (nowMs - lastStimPushMs >= 42L) {
                    lastStimPushMs = nowMs
                    registerPhysiologicalStimulus(
                        BlossomButtPlugDrag.stimulusLevel(w, speedSmoothed),
                        isDragMotion = abs(speedSmoothed) > 0.05f
                    )
                }
            }
            plugMoanIntensity = (0.75f * BlossomButtPlugDrag.stretchFraction(w) + 0.25f * min(1f, abs(speedSmoothed) * 0.6f))
                .coerceIn(0f, 1f)
            // Hysteresis: once moaning, keep going while held or until the plug has nearly seated again
            plugMoanActive = if (plugMoanActive) {
                buttPlugHeld || w > 0.04f
            } else {
                buttPlugHeld && (w > 0.10f || abs(speedSmoothed) > 0.25f)
            }
            if (!buttPlugHeld && w <= 0f) {
                plugMoanActive = false
                plugMoanIntensity = 0f
                break
            }
        }
    }

    // "Urinate" (Actions menu): the stream starts, runs steadily for a few seconds, tapers off in a few spurts and stops;
    // the puddle it leaves soaks into the sheet over about half a minute.
    LaunchedEffect(urinating) {
        if (!urinating) return@LaunchedEffect
        val startNs = System.nanoTime()
        var lastNs = startNs
        try {
            while (true) {
                delay(16L)
                val nowNs = System.nanoTime()
                val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNs = nowNs
                val t = (nowNs - startNs) / 1_000_000_000f
                if (t >= BlossomUrineBuilder.DURATION_SEC) break
                val f = BlossomUrineBuilder.flowAt(t)
                urineFlow.floatValue = f
                urinePhase.floatValue = urinePhase.floatValue + dt
                urinePuddle.floatValue = min(1f, urinePuddle.floatValue + f * dt / URINE_PUDDLE_FILL_SEC)
            }
        } finally {
            urineFlow.floatValue = 0f
            urinating = false
        }
        coroutineScope.launch {
            while (urinePuddle.floatValue > 0f && urineFlow.floatValue <= 0f) {
                delay(50L)
                urinePuddle.floatValue = max(0f, urinePuddle.floatValue - 0.05f / URINE_SOAK_SEC)
            }
        }
    }

    // "Creampie" (Actions menu): semen seeps from the opening in a handful of gushes, each smaller than the last, pools
    // at the fourchette and creeps down over the perineum toward the cleft. It stays until the action is tapped again,
    // when it is wiped away over a second or so.
    LaunchedEffect(creampieActive) {
        if (!creampieActive) {
            while (creampieAmount.floatValue > 0f) {
                delay(16L)
                creampieAmount.floatValue = max(0f, creampieAmount.floatValue - 0.016f / CREAMPIE_WIPE_SEC)
                creampiePulse.floatValue = 0f
            }
            creampieFront.floatValue = 0f
            creampieFlow.clear()
            creampieLoadCount = 0
            return@LaunchedEffect
        }
        // The action alone leaves one load in her to seep out; a penis brings its own (see the toy loop).
        if (creampieFlow.loads == 0) {
            creampieFlow.beginLoad()
            creampieFlow.deposit(1f, intoHer = true)
            creampieLoadCount = creampieFlow.loads
        }
        // How fast whatever is in her is moving (a penis thrusting pumps some out round it).
        var lastNs = System.nanoTime()
        var lastIns = canalToyInsert.value
        var speed = 0f
        while (true) {
            delay(16L)
            val nowNs = System.nanoTime()
            val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            lastNs = nowNs
            val toy = if (showSpeculum) BlossomCanalToyBuilder.NONE else canalToy
            val ins = canalToyInsert.value
            speed += ((ins - lastIns) / dt - speed) * min(1f, dt * 10f)
            lastIns = ins
            creampieFlow.step(dt, BlossomCanalToyBuilder.penetration(toy, ins), speed)
            val amount = max(creampieAmount.floatValue, creampieFlow.out)
            val pulse = creampieFlow.pulse
            val front = BlossomCreampieBuilder.advanceFront(
                creampieFront.floatValue, amount, pulse, dt, allFours = latestAllFoursMode && latestShowFullBody
            )
            if (abs(amount - creampieAmount.floatValue) > 1e-4f) creampieAmount.floatValue = amount
            if (abs(pulse - creampiePulse.floatValue) > 1e-3f) creampiePulse.floatValue = pulse
            if (front != creampieFront.floatValue) creampieFront.floatValue = front
            creampiePhase.floatValue = creampiePhase.floatValue + dt
        }
    }

    // Small involuntary leg movements while something is in her, more and bigger the more she is penetrated, and a
    // jerk when a penis is pushed against her cervix. The climax drives her legs itself, so they are left to it then.
    LaunchedEffect(canalToy, showExperimentalLegs) {
        if (!showExperimentalLegs || !BlossomCanalToyBuilder.isToy(canalToy)) return@LaunchedEffect
        val legs = BlossomInvoluntaryLegs(System.nanoTime())
        var lastNs = System.nanoTime()
        var mine = false
        try {
            while (true) {
                delay(16L)
                val nowNs = System.nanoTime()
                val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNs = nowNs
                val kick = legDrive[1]
                legDrive[1] = 0f
                val off = legs.step(dt, legDrive[0], kick)
                if (latestPeakEpisodeActive || latestPeakPreEventActive) {
                    mine = false
                    continue
                }
                if (!mine && (abs(off[0]) < 1e-4f && abs(off[1]) < 1e-4f)) continue
                mine = true
                peakLegShakeL.snapTo(off[0])
                peakLegShakeR.snapTo(-off[1])
            }
        } finally {
            if (mine && !latestPeakEpisodeActive && !latestPeakPreEventActive) {
                coroutineScope.launch { peakLegShakeL.animateTo(0f, tween(300)) }
                coroutineScope.launch { peakLegShakeR.animateTo(0f, tween(300)) }
            }
        }
    }

    // Holding the vibrator or dildo (HOLD_TOY, by dragging her hand onto it): once her hand has hold of it she works it
    // in and out, slowly at first and quickening; the toy loop turns that motion into stimulus and moans like the plug's.
    // Taking the toy away makes her let go.
    // Which hand holds the toy (-1 left, +1 right, 0 neither): the stroke and the other hand's play key on this, so a
    // change to the other hand does not restart the stroke.
    val toyHandSide = when {
        rightArmPose == BlossomArmPose.HOLD_TOY -> 1
        leftArmPose == BlossomArmPose.HOLD_TOY -> -1
        else -> 0
    }
    LaunchedEffect(toyHandSide, canalToy) {
        val left = toyHandSide < 0
        val right = toyHandSide > 0
        if (!left && !right) return@LaunchedEffect
        if (!BlossomCanalToyBuilder.isToy(canalToy)) {
            if (left) setSideArmPose(isLeft = true, targetPose = BlossomArmPose.REST)
            if (right) setSideArmPose(isLeft = false, targetPose = BlossomArmPose.REST)
            return@LaunchedEffect
        }
        val progress = if (left) leftArmProgress else rightArmProgress
        while (progress.value < 0.97f) delay(16L)
        val start = canalToyInsert.value
        var phase = 0f
        var t = 0f
        var lastNs = System.nanoTime()
        while (true) {
            delay(16L)
            val nowNs = System.nanoTime()
            val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            lastNs = nowNs
            t += dt
            val hz = TOY_STROKE_HZ_START + (TOY_STROKE_HZ_END - TOY_STROKE_HZ_START) * min(1f, t / TOY_STROKE_RAMP_SEC)
            phase += 2f * PI.toFloat() * hz * dt
            val stroke = TOY_STROKE_MID + TOY_STROKE_AMP * sin(phase)
            // Eases from wherever the toy was into the stroke over the first second.
            val e = min(1f, t / 0.9f)
            val ease = e * e * (3f - 2f * e)
            canalToyInsert.snapTo((start + (stroke - start) * ease).coerceIn(0f, 1f))
        }
    }

    // While one hand works the toy, the other now and then rubs her clitoris or holds a breast for a while, then
    // rests. A hand you have moved yourself is left alone; while she climaxes nothing changes.
    LaunchedEffect(toyHandSide, canalToy) {
        if (toyHandSide == 0 || !BlossomCanalToyBuilder.isToy(canalToy)) return@LaunchedEffect
        val otherLeft = toyHandSide > 0
        val rng = kotlin.random.Random(System.nanoTime())
        var mine: BlossomArmPose? = null
        try {
            while (true) {
                delay(OTHER_HAND_WAIT_MIN_MS + rng.nextLong(OTHER_HAND_WAIT_JITTER_MS))
                if (peakPreEventActive || peakEpisodeActive) continue
                val current = if (otherLeft) leftArmPose else rightArmPose
                if ((current != BlossomArmPose.REST && current != mine) || sessionState.backArm(otherLeft) != null) continue
                val roll = rng.nextFloat()
                val next = when {
                    current != BlossomArmPose.REST -> BlossomArmPose.REST
                    roll < 0.50f -> BlossomArmPose.RUB_CLITORIS
                    roll < 0.82f -> BlossomArmPose.GRAB_BREAST
                    else -> BlossomArmPose.REST
                }
                if (next != current) {
                    setSideArmPose(isLeft = otherLeft, targetPose = next)
                    mine = next
                }
                if (next != BlossomArmPose.REST) delay(OTHER_HAND_HOLD_MIN_MS + rng.nextLong(OTHER_HAND_HOLD_JITTER_MS))
            }
        } finally {
            // Letting go of the toy: a hand that was busy because of it comes back to rest.
            val current = if (otherLeft) leftArmPose else rightArmPose
            if (mine != null && mine != BlossomArmPose.REST && current == mine) {
                setSideArmPose(isLeft = otherLeft, targetPose = BlossomArmPose.REST)
            }
        }
    }

    // While she plays with a toy or rubs herself she now and then tips her head down and looks to watch, then back.
    val selfPlaying = showExperimentalLegs && (
        leftArmPose == BlossomArmPose.HOLD_TOY || rightArmPose == BlossomArmPose.HOLD_TOY ||
            leftArmPose == BlossomArmPose.RUB_CLITORIS || rightArmPose == BlossomArmPose.RUB_CLITORIS
        )
    LaunchedEffect(selfPlaying) {
        suspend fun easeWatch(to: Float, ms: Long) {
            val from = watchDown.floatValue
            val steps = (ms / 16L).coerceAtLeast(1L)
            for (i in 1..steps) {
                val q = i.toFloat() / steps
                watchDown.floatValue = from + (to - from) * (q * q * (3f - 2f * q))
                delay(16L)
            }
        }
        if (!selfPlaying) {
            if (watchDown.floatValue > 0f) easeWatch(0f, 700L)
            return@LaunchedEffect
        }
        val rng = kotlin.random.Random(System.nanoTime() xor 0x5EED_7A7CL)
        try {
            while (true) {
                delay(WATCH_WAIT_MIN_MS + rng.nextLong(WATCH_WAIT_JITTER_MS))
                if (peakEpisodeActive) continue
                easeWatch(0.75f + 0.25f * rng.nextFloat(), 650L + rng.nextLong(450L))
                delay(WATCH_HOLD_MIN_MS + rng.nextLong(WATCH_HOLD_JITTER_MS))
                easeWatch(0f, 850L + rng.nextLong(400L))
            }
        } finally {
            watchDown.floatValue = 0f
        }
    }

    // Gentle small-circle clitoral hood self-touch & physiological heart-rate driver for RUB_CLITORIS.
    // Seats index+middle fingertip pads on the clitoral hood (pressing the skin in), circles slowly at first and
    // quickens over BlossomClitoralRubTempo.RAMP_SEC with a matching stimulus build, keeps rubbing through the 136->152 BPM pre-event sequence,
    // and smoothly winds down when HR hits 152 BPM (Phase 1 -> Phase 2) or when pose returns to REST.
    LaunchedEffect(showExperimentalLegs, leftArmPose, rightArmPose) {
        val leftRub = leftArmPose == BlossomArmPose.RUB_CLITORIS
        val rightRub = rightArmPose == BlossomArmPose.RUB_CLITORIS
        val anyRubActive = showExperimentalLegs && (leftRub || rightRub)
        val twoPi = 2f * PI.toFloat()
        if (!anyRubActive) {
            var lastNs = System.nanoTime()
            while (clitoralRubRadiusScaleState.floatValue > 0.001f) {
                delay(16L)
                val nowNs = System.nanoTime()
                val dtSec = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                lastNs = nowNs
                clitoralRubRadiusScaleState.floatValue =
                    (clitoralRubRadiusScaleState.floatValue - dtSec * 3.8f).coerceAtLeast(0f)
                clitoralRubAngleState.floatValue =
                    (clitoralRubAngleState.floatValue + dtSec * 3.0f * clitoralRubRadiusScaleState.floatValue) % twoPi
            }
            clitoralRubRadiusScaleState.floatValue = 0f
            return@LaunchedEffect
        }

        var lastNs = System.nanoTime()
        var lastStimPushMs = 0L
        // Seconds of continuous finger contact: the rhythm starts slow and quickens with it.
        var rubContactSec = 0f
        while (true) {
            delay(16L)
            val nowNs = System.nanoTime()
            val dtSec = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
            lastNs = nowNs

            val leftEngage = if (leftRub) {
                if (leftArmFromPose != BlossomArmPose.REST) leftArmTransition.value else leftArmProgress.value
            } else {
                0f
            }
            val rightEngage = if (rightRub) {
                if (rightArmFromPose != BlossomArmPose.REST) rightArmTransition.value else rightArmProgress.value
            } else {
                0f
            }
            val engage = max(leftEngage, rightEngage).coerceIn(0f, 1f)
            val targetRadiusScale = smoothStepPose(0.68f, 0.94f, engage)
            val curScale = clitoralRubRadiusScaleState.floatValue
            val nextScale = if (curScale < targetRadiusScale) {
                (curScale + dtSec * 2.8f).coerceAtMost(targetRadiusScale)
            } else {
                (curScale - dtSec * 3.6f).coerceAtLeast(targetRadiusScale)
            }
            clitoralRubRadiusScaleState.floatValue = nextScale

            if (nextScale > 0.02f) {
                val ang = clitoralRubAngleState.floatValue
                if (engage >= 0.72f) rubContactSec += dtSec
                val omega = BlossomClitoralRubTempo.angularSpeed(rubContactSec, ang) * (0.45f + 0.55f * nextScale)
                val nextAng = (ang + omega * dtSec) % twoPi
                clitoralRubAngleState.floatValue = nextAng

                val anyManualTissueTouch = !latestOrbitMode && !latestPosing && activePointerCount > 0
                val otherHoldingHood = latestHoldOpen ||
                    latestLeftArmPose == BlossomArmPose.SPREAD_LABIA_1H_V ||
                    latestRightArmPose == BlossomArmPose.SPREAD_LABIA_1H_V
                if (!anyManualTissueTouch && !otherHoldingHood && engage >= 0.72f) {
                    val subtleHood = (0.035f + 0.055f * ((sin(nextAng) + 1f) * 0.5f)) * nextScale
                    coroutineScope.launch { hoodRetraction.snapTo(subtleHood) }
                }

                if (engage >= 0.72f) {
                    val nowMs = System.currentTimeMillis()
                    if (nowMs - lastStimPushMs >= 42L) {
                        lastStimPushMs = nowMs
                        registerPhysiologicalStimulus(BlossomClitoralRubTempo.stimulusLevel(rubContactSec), isDragMotion = true)
                    }
                }
            }
        }
    }

    // Persistent Close/Open Eyes controller (keeps eyes closed until explicitly opened or reset;
    // recovers ANY partial or full closure > 0.001f when released so lids can never stick closed)
    LaunchedEffect(showExperimentalLegs, eyesHeldClosed, peakEpisodeActive) {
        if (!showExperimentalLegs || peakEpisodeActive) return@LaunchedEffect
        val spec = tween<Float>(durationMillis = 260, easing = FastOutSlowInEasing)
        if (eyesHeldClosed) {
            kotlinx.coroutines.coroutineScope {
                launch { eyeBlink.animateTo(BlossomBlinkController.HOLD_CLOSED_TARGET, spec) }
                launch { eyeBlinkR.animateTo(BlossomBlinkController.HOLD_CLOSED_TARGET, spec) }
            }
        } else if (BlossomBlinkController.needsReopenRecovery(
                eyesHeldClosed = false,
                peakEpisodeActive = false,
                currentBlinkL = eyeBlink.value,
                currentBlinkR = eyeBlinkR.value
            )
        ) {
            kotlinx.coroutines.coroutineScope {
                launch { eyeBlink.animateTo(0f, spec) }
                launch { eyeBlinkR.animateTo(0f, spec) }
            }
        }
    }

    LaunchedEffect(resetTrigger) {
        if (resetTrigger > sessionState.lastHandledResetTrigger) {
            sessionState.lastHandledResetTrigger = resetTrigger
            sessionState.eventGestureController.onEventEndedOrCancelled()
            sessionState.eventGestureController.stopPreview()
            gesturePreviewActive = false
            gesturePreviewStatusText = ""
            blossomSpreadPoseActive = false
            leftArmPose = BlossomArmPose.REST
            rightArmPose = BlossomArmPose.REST
            releaseBackArms()
            straightenLyingBack()
            lowerLegs()
            eyesHeldClosed = false
            springBackTissue(resetLegs = true)
            animateToPreset(
                if (showExperimentalLegs) CameraAnglePreset.FULL_LEGS else CameraAnglePreset.EXAM_FRONT,
                legsEnabled = showExperimentalLegs
            )
        }
    }
    LaunchedEffect(holdOpen) {
        val prevHoldOpen = sessionState.lastObservedHoldOpen
        sessionState.lastObservedHoldOpen = holdOpen
        if (prevHoldOpen == true && !holdOpen && activePointerCount == 0) {
            springBackTissue(resetLegs = false)
        }
    }

    // Smoothly integrate physiological heart rate and drive the 3-phase 136 BPM peak sequence:
    //   Phase 1 (8s pre-event): triggered at 136 BPM -> autonomous HR climb 136 -> 152 BPM + steady vaginal wetness ramp 0 -> 1
    //   Phase 2 (16s peak):     sustained at 152 BPM + maximum wetness (1.0) with dramatic choreography & heavy pulses
    //   Phase 3 (cooldown):     3-4 deep slow heavy recovery sighs + 2x HR recovery to 125 BPM + ~30s wetness return to baseline
    LaunchedEffect(showExperimentalLegs) {
        if (!showExperimentalLegs) {
            touchStimulus = 0f
            heartRateBpm = VulvaGlTextureView.RESTING_HEART_RATE_BPM
            heartRateSensitivity = 0f
            heartRateDrive = 0f
            peakPreEventActive = false
            peakEpisodeActive = false
            peakPostCooldownActive = false
            over100AudioArmed = false
            peakRecoveryFastEndMs = 0L
            peakRecoveryHoldUntilMs = 0L
            arousalWetness = 0f
            clitoralEngorgement = 0f
            sessionState.peakWetnessPreStart = 0f
            sessionState.peakEngorgementPreStart = 0f
            sessionState.peakWetnessDecayStartMs = 0L
            sessionLeftFootPlanted = false
            sessionRightFootPlanted = false
            applyAutoArmCommands(sessionState.eventGestureController.onEventEndedOrCancelled())
            applyAutoArmCommands(sessionState.eventGestureController.stopPreview())
            gesturePreviewActive = false
            gesturePreviewStatusText = ""
            hapticsEngine.cancel()
            return@LaunchedEffect
        }
        val peakRng = kotlin.random.Random(System.currentTimeMillis() xor 0x3D9E51A7L)
        var lastTickMs = System.currentTimeMillis()
        while (true) {
            delay(65L)
            val nowMs = System.currentTimeMillis()
            val dtSec = ((nowMs - lastTickMs) / 1000f).coerceIn(0.01f, 0.25f)
            lastTickMs = nowMs

            val currentStim = touchStimulus
            if (currentStim > 0.001f) {
                val idleMs = nowMs - lastStimulusTouchMs
                if (idleMs > 950L) {
                    touchStimulus = (currentStim - 0.019f).coerceAtLeast(0f)
                }
            }

            // Phase 1 Trigger: enter 8-second pre-event delay immediately upon hitting 136 BPM
            if (!peakPreEventActive && !peakEpisodeActive && !peakPostCooldownActive &&
                heartRateBpm >= PEAK_EPISODE_TRIGGER_BPM && nowMs >= peakRefractoryUntilMs
            ) {
                peakPreEventActive = true
                peakPreEventStartMs = nowMs
                peakPreEventStartBpm = heartRateBpm.coerceIn(PEAK_EPISODE_TRIGGER_BPM, PEAK_PRE_EVENT_TARGET_BPM)
                peakRecoveryHoldUntilMs = 0L
                sessionState.peakWetnessPreStart = arousalWetness.coerceIn(0f, 1f)
                sessionState.peakEngorgementPreStart = clitoralEngorgement.coerceIn(0f, CLITORAL_ENGORGEMENT_PEAK_MAX)
                sessionState.peakWetnessDecayStartMs = 0L
                val startOut = sessionState.eventGestureController.onEventStarted(
                    leftCurrentPose = latestLeftArmPose,
                    rightCurrentPose = latestRightArmPose,
                    twoHandSpreadActive = latestBlossomSpreadPoseActive,
                    enabled = sessionState.betaEventGesturesEnabled,
                    rng = peakRng
                )
                applyAutoArmCommands(startOut)
                gesturePreviewActive = false
                gesturePreviewStatusText = ""
            }

            // Phase 1 -> Phase 2 Transition: after 8s pre-event, start the 16-second peak event at 152 BPM
            if (peakPreEventActive && nowMs - peakPreEventStartMs >= PEAK_PRE_EVENT_DURATION_MS) {
                peakPreEventActive = false
                peakEpisodeActive = true
                peakEpisodeEndMs = nowMs + PEAK_EPISODE_DURATION_MS
                heartRateBpm = PEAK_PRE_EVENT_TARGET_BPM
                arousalWetness = 1f
                clitoralEngorgement = CLITORAL_ENGORGEMENT_PEAK_MAX
                // Stop clitoral self-rubbing and return arm/hand to resting position once HR reaches 152 BPM
                if (leftArmPose == BlossomArmPose.RUB_CLITORIS) leftArmPose = BlossomArmPose.REST
                if (rightArmPose == BlossomArmPose.RUB_CLITORIS) rightArmPose = BlossomArmPose.REST
            }

            // Phase 2 -> Phase 3 Transition: end 16-second peak event -> 3–4 deep slow heavy recovery sighs
            // while HR drops, plus ~30-second gradual vaginal wetness & engorgement return onto live HR curve
            if (peakEpisodeActive && nowMs >= peakEpisodeEndMs) {
                peakEpisodeActive = false
                peakPostCooldownActive = true
                postPeakSighCount = 3 + peakRng.nextInt(2)
                postPeakSighToken++
                sessionState.peakWetnessDecayStartMs = nowMs
                peakRecoveryFastEndMs = nowMs + PEAK_FAST_RECOVERY_DURATION_MS
                peakRefractoryUntilMs = nowMs + 4_000L
                heartRateDrive = 0f
                heartRateSensitivity = 0f
                lastHeartStimMs = nowMs - 3_000L
            }

            // Update continuous HR-linked vaginal wetness & clitoral engorgement across rest, climb, pre-event, peak & decay
            val decayStartMs = sessionState.peakWetnessDecayStartMs
            val preElapsedMs = (nowMs - peakPreEventStartMs).coerceAtLeast(0L)
            val decayElapsedMs = if (decayStartMs > 0L) (nowMs - decayStartMs).coerceAtLeast(0L) else 0L
            val nextWetness = computeArousalWetness(
                preEventActive = peakPreEventActive,
                preEventElapsedMs = preElapsedMs,
                preStartWetness = sessionState.peakWetnessPreStart,
                peakEpisodeActive = peakEpisodeActive,
                decayElapsedMs = decayElapsedMs,
                hasActiveDecay = decayStartMs > 0L,
                heartRateBpm = heartRateBpm
            )
            val nextEngorgement = computeClitoralEngorgement(
                preEventActive = peakPreEventActive,
                preEventElapsedMs = preElapsedMs,
                preStartEngorgement = sessionState.peakEngorgementPreStart,
                peakEpisodeActive = peakEpisodeActive,
                decayElapsedMs = decayElapsedMs,
                hasActiveDecay = decayStartMs > 0L,
                heartRateBpm = heartRateBpm
            )
            arousalWetness = nextWetness
            clitoralEngorgement = nextEngorgement
            if (!peakPreEventActive && !peakEpisodeActive && decayStartMs > 0L &&
                nowMs - decayStartMs >= PEAK_WETNESS_RETURN_DURATION_MS
            ) {
                sessionState.peakWetnessDecayStartMs = 0L
            }

            val secsSinceHeartStim = ((nowMs - lastHeartStimMs).coerceAtLeast(0L)) / 1000f
            if (secsSinceHeartStim > 0.28f && heartRateDrive > 0f) {
                heartRateDrive = (heartRateDrive - dtSec * 2.2f).coerceAtLeast(0f)
            }
            if (secsSinceHeartStim > 1.2f && heartRateSensitivity > 0f) {
                heartRateSensitivity = (heartRateSensitivity - dtSec * 0.18f).coerceAtLeast(0f)
            }

            heartRateBpm = when {
                peakPreEventActive -> {
                    // Autonomous steady climb from 136 -> 152 BPM across the 8-second pre-event, regardless of touch
                    computePreEventHeartRateBpm(peakPreEventStartBpm, nowMs - peakPreEventStartMs)
                }
                peakEpisodeActive -> {
                    // Sustained at peak 152 BPM throughout the 16-second main event
                    PEAK_PRE_EVENT_TARGET_BPM
                }
                peakPostCooldownActive -> {
                    val cooledBpm = VulvaGlTextureView.stepHeartRateBpm(
                        currentBpm = heartRateBpm,
                        dtSec = dtSec,
                        targetSensitivityGain = 0f,
                        activeDrive = 0f,
                        secondsSinceLastStim = 5.0f,
                        recoveryRateMultiplier = 2.0f,
                        forceRecovery = true,
                        recoveryFloorBpm = PEAK_RECOVERY_FLOOR_BPM,
                        maxBpm = VulvaGlTextureView.PEAK_MAX_HEART_RATE_BPM
                    )
                    if (cooledBpm <= PEAK_RECOVERY_FLOOR_BPM + 0.05f || nowMs >= peakRecoveryFastEndMs) {
                        peakPostCooldownActive = false
                        peakRecoveryFastEndMs = 0L
                        peakRecoveryHoldUntilMs = nowMs + PEAK_POST_125_HOLD_DURATION_MS
                        peakRefractoryUntilMs = nowMs + 900L
                        lastHeartStimMs = nowMs
                        max(cooledBpm, PEAK_RECOVERY_FLOOR_BPM)
                    } else {
                        cooledBpm
                    }
                }
                else -> {
                    val holdFloor = if (nowMs < peakRecoveryHoldUntilMs) {
                        PEAK_RECOVERY_FLOOR_BPM
                    } else {
                        VulvaGlTextureView.RESTING_HEART_RATE_BPM
                    }
                    VulvaGlTextureView.stepHeartRateBpm(
                        currentBpm = heartRateBpm,
                        dtSec = dtSec,
                        targetSensitivityGain = heartRateSensitivity,
                        activeDrive = heartRateDrive,
                        secondsSinceLastStim = secsSinceHeartStim,
                        recoveryRateMultiplier = 1.0f,
                        forceRecovery = false,
                        recoveryFloorBpm = holdFloor,
                        maxBpm = VulvaGlTextureView.MAX_HEART_RATE_BPM
                    )
                }
            }

            // Arousal > 100 BPM vocal trigger ("mmm" hums + heavy breathing, paused during cooldown unless re-stimulated)
            val activeBuildupOver100 = !peakPreEventActive &&
                !peakEpisodeActive &&
                !peakPostCooldownActive &&
                heartRateBpm >= 100f &&
                (nowMs >= peakRecoveryHoldUntilMs || (nowMs >= peakRefractoryUntilMs && heartRateDrive > 0.08f))
            if (activeBuildupOver100 && !over100AudioArmed) {
                over100AudioArmed = true
            } else if (peakPreEventActive || peakEpisodeActive || peakPostCooldownActive || heartRateBpm < 95f) {
                over100AudioArmed = false
            }

            // Optional 136 BPM Event Gestures + isolated Beta Lab Gesture Preview orchestration
            val gestureCtrl = sessionState.eventGestureController
            when {
                peakPreEventActive -> {
                    val out = gestureCtrl.evaluateTick(
                        phase = EventGesturePhase.PRE_EVENT,
                        phaseElapsedMs = (nowMs - peakPreEventStartMs).coerceAtLeast(0L)
                    )
                    applyAutoArmCommands(out)
                }
                peakEpisodeActive -> {
                    val peakElapsedMs = (PEAK_EPISODE_DURATION_MS - (peakEpisodeEndMs - nowMs)).coerceAtLeast(0L)
                    val out = gestureCtrl.evaluateTick(
                        phase = EventGesturePhase.PEAK,
                        phaseElapsedMs = peakElapsedMs
                    )
                    applyAutoArmCommands(out)
                }
                peakPostCooldownActive -> {
                    val recElapsedMs = if (sessionState.peakWetnessDecayStartMs > 0L) {
                        (nowMs - sessionState.peakWetnessDecayStartMs).coerceAtLeast(0L)
                    } else {
                        0L
                    }
                    val out = gestureCtrl.evaluateTick(
                        phase = EventGesturePhase.RECOVERY,
                        phaseElapsedMs = recElapsedMs
                    )
                    applyAutoArmCommands(out)
                }
                gestureCtrl.isEventActive -> {
                    applyAutoArmCommands(gestureCtrl.onEventEndedOrCancelled())
                }
                gestureCtrl.isPreviewActive -> {
                    // Isolated preview timeline: touches ONLY auto-controlled hand gesture, never HR or physiology
                    applyAutoArmCommands(gestureCtrl.tickPreview(nowMs))
                    gesturePreviewActive = gestureCtrl.isPreviewActive
                    gesturePreviewStatusText = gestureCtrl.previewStatusLabel(nowMs)
                }
                gesturePreviewActive -> {
                    gesturePreviewActive = false
                    gesturePreviewStatusText = ""
                }
            }
        }
    }

    // Phase 3 Post-Climax Heavy Recovery Sigh Choreography (v33.0):
    // Synchronizes 3–4 slow, deep, heavy shoulder rises/exhale drops and soft parted-lip exhales
    // with the renderer's deep chest/abdomen recovery sighs while Blossom's heart rate drops.
    LaunchedEffect(showExperimentalLegs, postPeakSighToken) {
        if (!showExperimentalLegs || postPeakSighToken <= 0) return@LaunchedEffect
        val sighCount = postPeakSighCount.coerceIn(3, 4)
        for (idx in 0 until sighCount) {
            if (latestPeakEpisodeActive || latestPeakPreEventActive) break
            val progress = idx.toFloat() / sighCount.toFloat()
            val inhaleMs = (2450 + idx * 140)
            val crestHoldMs = 360L
            val exhaleMs = (2750 + idx * 180)
            val restPauseMs = 460L
            val liftTarget = -(0.22f - 0.04f * progress) // gentle upward shoulder heave on deep inhale
            val dropTarget = (0.72f - 0.14f * progress)  // heavy relaxed shoulder melt on slow exhale
            val mouthPartTarget = (0.34f - 0.06f * progress).coerceAtLeast(0.14f)

            val jInL = launch { shoulderRelaxL.animateTo(liftTarget, tween(inhaleMs, easing = FastOutSlowInEasing)) }
            val jInR = launch { shoulderRelaxR.animateTo(liftTarget * 0.94f, tween(inhaleMs + 60, easing = FastOutSlowInEasing)) }
            val jInM = launch {
                if (!latestPeakEpisodeActive && manualMouthOpen.value < 0.05f) {
                    peakMouthOpen.animateTo(mouthPartTarget * 0.65f, tween(inhaleMs, easing = FastOutSlowInEasing))
                }
            }
            jInL.join(); jInR.join(); jInM.join()
            if (latestPeakEpisodeActive || latestPeakPreEventActive) break
            delay(crestHoldMs)

            val jExL = launch { shoulderRelaxL.animateTo(dropTarget, tween(exhaleMs, easing = FastOutSlowInEasing)) }
            val jExR = launch { shoulderRelaxR.animateTo(dropTarget * 0.96f, tween(exhaleMs + 80, easing = FastOutSlowInEasing)) }
            val jExM = launch {
                if (!latestPeakEpisodeActive && manualMouthOpen.value < 0.05f) {
                    if (latestPeakAudioEnabled && !latestPeakPreEventActive) {
                        peakAudioEngine.playSingleSigh(
                            enabled = true,
                            sighIndex = idx,
                            seed = System.nanoTime() xor idx.toLong()
                        )
                    }
                    peakMouthOpen.animateTo(mouthPartTarget, tween((exhaleMs * 0.45f).toInt(), easing = FastOutSlowInEasing))
                    peakMouthOpen.animateTo(0f, tween((exhaleMs * 0.55f).toInt(), easing = FastOutSlowInEasing))
                }
            }
            jExL.join(); jExR.join(); jExM.join()
            if (latestPeakEpisodeActive || latestPeakPreEventActive) break
            delay(restPauseMs)
        }
        if (!latestPeakEpisodeActive && !latestPeakPreEventActive) {
            val settleSpec = tween<Float>(durationMillis = 1200, easing = FastOutSlowInEasing)
            launch { shoulderRelaxL.animateTo(0f, settleSpec) }
            launch { shoulderRelaxR.animateTo(0f, settleSpec) }
            if (manualMouthOpen.value < 0.05f) {
                launch { peakMouthOpen.animateTo(0f, settleSpec) }
            }
        }
    }

    // Female Vocal Audio Controller (synthesized real-time glottal + formant vocals & climax exclamations):
    //  - HR > 100 BPM: soft "mmm" hums
    //  - 136 -> 152 BPM (Phase 1 pre-event): higher-pitched buildup moans (+ rare HR-scaled word)
    //  - 152 BPM leg-slam & climax (Phase 2): immediate pleasurable screams/moans + occasional random HR-scaled words
    // Moans come only while her heart rate is up and someone (you or she) is touching her somewhere sensitive, and
    // then only now and then (see playPlugMoans), not with every movement.
    LaunchedEffect(showExperimentalLegs) {
        if (!showExperimentalLegs) {
            touchMoanArmed = false
            return@LaunchedEffect
        }
        while (true) {
            delay(150L)
            val now = System.currentTimeMillis()
            val hr = sessionState.heartRateBpm
            val armed = now - sensitiveTouchMs[0] < TOUCH_MOAN_HOLD_MS && hr >= TOUCH_MOAN_MIN_BPM &&
                !peakPreEventActive && !peakEpisodeActive
            if (armed != touchMoanArmed) touchMoanArmed = armed
            touchMoanIntensity = (0.55f * sensitiveLevel[0] +
                0.45f * ((hr - TOUCH_MOAN_MIN_BPM) / (PEAK_EPISODE_TRIGGER_BPM - TOUCH_MOAN_MIN_BPM))).coerceIn(0f, 1f)
            sensitiveLevel[0] *= 0.94f
        }
    }
    // Her mouth opens with each moan, in time with the sound: a little ahead of it, swelling through it, closing
    // softly after. (The climax has its own mouth choreography.)
    LaunchedEffect(showExperimentalLegs) {
        if (!showExperimentalLegs) {
            moanMouth.floatValue = 0f
            return@LaunchedEffect
        }
        var lastNs = System.nanoTime()
        while (true) {
            delay(24L)
            val nowNs = System.nanoTime()
            val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            lastNs = nowNs
            val now = System.currentTimeMillis()
            val start = peakAudioEngine.moanStartMs
            val end = peakAudioEngine.moanEndMs
            val speaking = !peakEpisodeActive && now >= start - MOAN_MOUTH_LEAD_MS && now <= end
            val target = if (speaking) {
                val q = ((now - start).toFloat() / max(1L, end - start).toFloat()).coerceIn(0f, 1f)
                (MOAN_MOUTH_MIN + MOAN_MOUTH_RANGE * peakAudioEngine.moanStrength) * (0.72f + 0.28f * sin(q * PI.toFloat()))
            } else {
                0f
            }
            val cur = moanMouth.floatValue
            val next = cur + (target - cur) * min(1f, dt * (if (target > cur) 16f else 5f))
            moanMouth.floatValue = if (!speaking && next < 0.003f) 0f else next
        }
    }
    val anyMoanActive = touchMoanArmed
    val latestPlugMoanActive by rememberUpdatedState(anyMoanActive)
    val latestPlugMoanIntensity by rememberUpdatedState(touchMoanIntensity)
    LaunchedEffect(showExperimentalLegs, peakAudioEnabled, voiceClipSet, over100AudioArmed, peakPreEventActive, peakEpisodeActive, anyMoanActive, cervixMoanTick) {
        peakAudioEngine.voiceClipSet = voiceClipSet
        if (!showExperimentalLegs || !peakAudioEnabled) {
            peakAudioEngine.stop()
            return@LaunchedEffect
        }
        // A push against her cervix while she is otherwise quiet (or only humming): one moan, then on as before.
        if (cervixMoanTick > 0 && cervixMoanStrength > 0f && !peakEpisodeActive && !peakPreEventActive && !anyMoanActive) {
            peakAudioEngine.playSingleMoan(true, cervixMoanStrength, System.nanoTime())
            cervixMoanStrength = 0f
            delay(CERVIX_MOAN_HOLD_MS)
        }
        when {
            peakEpisodeActive -> {
                val startMs = System.currentTimeMillis()
                val endMs = peakEpisodeEndMs.coerceAtLeast(startMs + 1_000L)
                peakAudioEngine.playPeakClimax(
                    enabled = true,
                    startMs = startMs,
                    endMs = endMs,
                    getHeartRateBpm = { sessionState.heartRateBpm },
                    isStillPeak = { latestShowFullBody && latestPeakEpisodeActive && latestPeakAudioEnabled }
                )
            }
            peakPreEventActive -> {
                val startMs = peakPreEventStartMs.takeIf { it > 0L } ?: System.currentTimeMillis()
                peakAudioEngine.playPreEventMoans(
                    enabled = true,
                    startMs = startMs,
                    durationMs = PEAK_PRE_EVENT_DURATION_MS,
                    getHeartRateBpm = { sessionState.heartRateBpm },
                    isStillPreEvent = { latestShowFullBody && latestPeakPreEventActive && latestPeakAudioEnabled }
                )
            }
            anyMoanActive -> {
                peakAudioEngine.playPlugMoans(
                    enabled = true,
                    getIntensity = { latestPlugMoanIntensity },
                    shouldKeepPlaying = {
                        latestShowFullBody &&
                            latestPeakAudioEnabled &&
                            latestPlugMoanActive &&
                            !latestPeakPreEventActive &&
                            !latestPeakEpisodeActive
                    }
                )
            }
            over100AudioArmed -> {
                peakAudioEngine.playArousedHumsOver100(
                    enabled = true,
                    getHeartRateBpm = { sessionState.heartRateBpm },
                    shouldKeepPlaying = {
                        latestShowFullBody &&
                            latestPeakAudioEnabled &&
                            !latestPeakPreEventActive &&
                            !latestPeakEpisodeActive &&
                            sessionState.heartRateBpm >= 95f
                    }
                )
            }
            else -> {
                if (peakAudioEngine.currentMode != BlossomPeakAudioEngine.AudioMode.POST_SIGH) {
                    peakAudioEngine.stop()
                }
            }
        }
    }

    // Phase 1 — 8-Second Pre-Event Choreography (136 -> 152 BPM):
    //  - Continuous phone vibration ramping smoothly from low intensity to full high intensity
    //  - Desynchronized, higher-frequency restless leg & planted-foot knee movement tending from
    //    closer together -> wider stance at t = 8s, plus subtle building toe/finger/arm tension
    LaunchedEffect(showExperimentalLegs, peakPreEventActive) {
        if (!showExperimentalLegs || !peakPreEventActive) {
            if (!latestPeakEpisodeActive) {
                hapticsEngine.cancel()
                val relaxSpec = tween<Float>(durationMillis = 480, easing = FastOutSlowInEasing)
                coroutineScope.launch { peakKneeShiftL.animateTo(0f, relaxSpec) }
                coroutineScope.launch { peakKneeShiftR.animateTo(0f, relaxSpec) }
                coroutineScope.launch { peakToeWiggleL.animateTo(0f, relaxSpec) }
                coroutineScope.launch { peakToeWiggleR.animateTo(0f, relaxSpec) }
                coroutineScope.launch { peakArmShiftL.animateTo(0f, relaxSpec) }
                coroutineScope.launch { peakArmShiftR.animateTo(0f, relaxSpec) }
                coroutineScope.launch { peakFingerCurlL.animateTo(0f, relaxSpec) }
                coroutineScope.launch { peakFingerCurlR.animateTo(0f, relaxSpec) }
            }
            return@LaunchedEffect
        }
        val startMs = peakPreEventStartMs.takeIf { it > 0L } ?: System.currentTimeMillis()
        val endMs = startMs + PEAK_PRE_EVENT_DURATION_MS
        val preRng = kotlin.random.Random(startMs xor 0x2F4A6C8EL)
        val startL = leftLegSpread.value
        val startR = rightLegSpread.value
        val dirSign = when {
            startL - startR > 0.15f -> 1f
            startR - startL > 0.15f -> -1f
            else -> if (preRng.nextBoolean()) 1f else -1f
        }

        // Clear any leftover micro leg-settle offsets cleanly
        launch { settleLegL.animateTo(0f, tween(180)) }
        launch { settleLegR.animateTo(0f, tween(180)) }
        launch { peakLegShakeL.animateTo(0f, tween(180)) }
        launch { peakLegShakeR.animateTo(0f, tween(180)) }

        // Continuous vibration smoothly ramping from low -> high intensity across the 8 seconds
        val vibrationJob = launch {
            try {
                while (System.currentTimeMillis() < endMs) {
                    val now = System.currentTimeMillis()
                    val remaining = (endMs - now).coerceAtLeast(0L)
                    if (remaining <= 20L) break
                    val progress = ((now - startMs).toFloat() / PEAK_PRE_EVENT_DURATION_MS.toFloat()).coerceIn(0f, 1f)
                    if (latestHapticsEnabled) {
                        val sliceMs = min(240L, remaining + 60L).coerceAtLeast(70L)
                        hapticsEngine.playContinuousIntensity(progress, durationMs = sliceMs)
                    } else {
                        hapticsEngine.cancel()
                    }
                    delay(min(155L, remaining))
                }
            } finally {
                if (!latestPeakEpisodeActive) {
                    hapticsEngine.cancel()
                }
            }
        }

        // Desynchronized restless legs + planted-foot knee fidgets + building subtle toe/finger/arm tension
        val swayJob = launch {
            val tau = (2.0 * Math.PI).toFloat()
            while (true) {
                val now = System.currentTimeMillis()
                val u = ((now - startMs).toFloat() / PEAK_PRE_EVENT_DURATION_MS.toFloat()).coerceIn(0f, 1f)
                val (targetL, targetR) = computePreEventLegTargets(startL, startR, u, dirSign)
                val (kneeL, kneeR) = computePreEventKneeShiftTargets(u, dirSign)
                leftLegSpread.snapTo(targetL)
                rightLegSpread.snapTo(targetR)
                peakKneeShiftL.snapTo(kneeL)
                peakKneeShiftR.snapTo(kneeR)

                // Building toe scrunching right before the main event, plus finger curling and arm tension
                val buildEnv = smoothStepPose(0.10f, 0.88f, u)
                val (preToeL, preToeR) = computePreEventToeScrunchTargets(u)
                peakToeWiggleL.snapTo(preToeL)
                peakToeWiggleR.snapTo(preToeR)
                peakFingerCurlL.snapTo(((0.22f + 0.20f * sin(tau * 2.3f * u + 0.4f)) * buildEnv).coerceIn(0f, 0.55f))
                peakFingerCurlR.snapTo(((0.22f + 0.20f * sin(tau * 2.9f * u + 2.1f)) * buildEnv).coerceIn(0f, 0.55f))
                peakArmShiftL.snapTo((sin(tau * 1.45f * u + 0.2f) * 0.26f) * buildEnv)
                peakArmShiftR.snapTo((sin(tau * 1.88f * u + 2.3f) * 0.26f) * buildEnv)

                if (now >= endMs) break
                delay(16L)
            }
        }

        vibrationJob.join()
        swayJob.join()
    }

    // Phase 2 — 16-Second Dramatic Peak Event Choreography (starts right after 8s pre-event at 152 BPM):
    //  - Vibration: switches from continuous to high-intensity, high-frequency, slightly irregular pulsing
    //  - Legs (40% slower = 1.67x durations): slam thighs tightly squeezed together (-0.84f spread +
    //    -1.12f knee squeeze) -> part open slowly to default (0f) over ~1.25s -> mix planted-foot
    //    knee/upper-leg shifting (feet stay planted while knees shift) with independent whole-leg
    //    sweeps and irregular shaking for the remainder of the 16s
    //  - Head (60% slower = 2.5x durations): deep downward dip, then slow dramatic lean-back with
    //    large irregular side-to-side swings & rolls throughout the 16s
    //  - Eyelids: close tightly for 4 full seconds, then open back up into dramatic irregular blinking
    //  - Mouth: opens smoothly right at start of the 16s with organic breath-gasp modulation
    //  - Extremities: subtle independent toe wiggling, finger curling, and gentle arm shifting
    var wasPeakEpisodeActive by remember(sessionState) { mutableStateOf(sessionState.peakEpisodeActive) }
    LaunchedEffect(showExperimentalLegs, peakEpisodeActive) {
        if (!showExperimentalLegs) {
            hapticsEngine.cancel()
            peakHeadPitch.snapTo(0f)
            peakHeadTurn.snapTo(0f)
            peakHeadRoll.snapTo(0f)
            peakLegShakeL.snapTo(0f)
            peakLegShakeR.snapTo(0f)
            peakKneeShiftL.snapTo(0f)
            peakKneeShiftR.snapTo(0f)
            peakToeWiggleL.snapTo(0f)
            peakToeWiggleR.snapTo(0f)
            peakArmShiftL.snapTo(0f)
            peakArmShiftR.snapTo(0f)
            peakFingerCurlL.snapTo(0f)
            peakFingerCurlR.snapTo(0f)
            peakMouthOpen.snapTo(0f)
            wasPeakEpisodeActive = false
            return@LaunchedEffect
        }
        if (!peakEpisodeActive) {
            if (!latestPeakPreEventActive) {
                hapticsEngine.cancel()
            }
            val headReturnSpec = tween<Float>(durationMillis = 1250, easing = FastOutSlowInEasing)
            val shakeStopSpec = tween<Float>(durationMillis = 560, easing = FastOutSlowInEasing)
            val mouthCloseSpec = tween<Float>(durationMillis = 780, easing = FastOutSlowInEasing)
            val extremRelaxSpec = tween<Float>(durationMillis = 980, easing = FastOutSlowInEasing)
            coroutineScope.launch { peakHeadPitch.animateTo(0f, headReturnSpec) }
            coroutineScope.launch { peakHeadTurn.animateTo(0f, headReturnSpec) }
            coroutineScope.launch { peakHeadRoll.animateTo(0f, headReturnSpec) }
            coroutineScope.launch { peakLegShakeL.animateTo(0f, shakeStopSpec) }
            coroutineScope.launch { peakLegShakeR.animateTo(0f, shakeStopSpec) }
            coroutineScope.launch { peakMouthOpen.animateTo(0f, mouthCloseSpec) }
            if (!latestPeakPreEventActive) {
                coroutineScope.launch { peakKneeShiftL.animateTo(0f, extremRelaxSpec) }
                coroutineScope.launch { peakKneeShiftR.animateTo(0f, extremRelaxSpec) }
                coroutineScope.launch { peakToeWiggleL.animateTo(0f, extremRelaxSpec) }
                coroutineScope.launch { peakToeWiggleR.animateTo(0f, extremRelaxSpec) }
                coroutineScope.launch { peakArmShiftL.animateTo(0f, extremRelaxSpec) }
                coroutineScope.launch { peakArmShiftR.animateTo(0f, extremRelaxSpec) }
                coroutineScope.launch { peakFingerCurlL.animateTo(0f, extremRelaxSpec) }
                coroutineScope.launch { peakFingerCurlR.animateTo(0f, extremRelaxSpec) }
            }
            if (wasPeakEpisodeActive) {
                wasPeakEpisodeActive = false
                sessionLeftFootPlanted = false
                sessionRightFootPlanted = false
                // Ensure eyelids open cleanly and legs relax smoothly back toward comfortable default stance
                val eyeOpenSpec = tween<Float>(durationMillis = 280, easing = FastOutSlowInEasing)
                val legRelaxSpec = tween<Float>(durationMillis = 1950, easing = FastOutSlowInEasing)
                if (!latestEyesHeldClosed) {
                    coroutineScope.launch { eyeBlink.animateTo(0f, eyeOpenSpec) }
                    coroutineScope.launch { eyeBlinkR.animateTo(0f, eyeOpenSpec) }
                }
                coroutineScope.launch { leftLegSpread.animateTo(0f, legRelaxSpec) }
                coroutineScope.launch { rightLegSpread.animateTo(0f, legRelaxSpec) }
            }
            return@LaunchedEffect
        }

        wasPeakEpisodeActive = true
        val startMs = System.currentTimeMillis()
        val endMs = peakEpisodeEndMs.coerceAtLeast(startMs + 1_000L)
        val headRng = kotlin.random.Random(startMs xor 0x41B2C3D4L)
        val legLRng = kotlin.random.Random(startMs xor 0x19F8E7D6L)
        val legRRng = kotlin.random.Random(startMs xor 0x72A4B6C8L)
        val legDriftLRng = kotlin.random.Random(startMs xor 0x3A17F429L)
        val legDriftRRng = kotlin.random.Random(startMs xor 0x6E82C51BL)
        val blinkRng = kotlin.random.Random(startMs xor 0x55C3E1A9L)
        val vibRng = kotlin.random.Random(startMs xor 0x8D3F1E27L)
        val mouthRng = kotlin.random.Random(startMs xor 0x29A7C4F1L)
        val extremLRng = kotlin.random.Random(startMs xor 0x61C2E3F4L)
        val extremRRng = kotlin.random.Random(startMs xor 0x94D5A6B7L)

        // 0. Heavy, lower-frequency (~1/3 cadence), max-amplitude irregular pulsing phone vibration for the full 16s
        val pulseVibrationJob = launch {
            try {
                while (System.currentTimeMillis() < endMs) {
                    val remaining = (endMs - System.currentTimeMillis()).coerceAtLeast(0L)
                    if (remaining <= 85L) break
                    if (!latestHapticsEnabled) {
                        hapticsEngine.cancel()
                        delay(min(100L, remaining))
                        continue
                    }
                    val chunk = buildPeakVibrationChunk(vibRng, remaining)
                    if (chunk.timings.isEmpty()) break
                    hapticsEngine.playIrregularPeakWaveform(
                        timings = chunk.timings,
                        amplitudes = chunk.amplitudes
                    )
                    delay((chunk.totalMs - 10L).coerceAtLeast(40L))
                }
            } finally {
                hapticsEngine.cancel()
            }
        }

        // 1. Legs (40% slower = 1.67x durations):
        //    Preserve first thigh-squeeze slam + clinch hold against the head tilt, then run varied
        //    asymmetric later pulses (smaller partial reopenings, staggered delayed knee returns,
        //    1-2 strong later surges) and ease the final movement smoothly into resting pose (0f).
        val legsJob = launch {
            // Beat 0 — First Squeeze (arbitrated cleanly when one or both legs are extended)
            val slamDurL = 290
            val slamDurR = 320
            val arb0 = BlossomLegIkRig.resolvePeakLegArbitration(
                leftExtend = leftLegExtend.value,
                rightExtend = rightLegExtend.value,
                requestedPlantedLeft = false,
                requestedPlantedRight = false
            )
            val jCloseL = launch { leftLegSpread.animateTo(PEAK_LEG_SLAM_SHUT_TARGET * arb0.leftSpreadScale, tween(slamDurL, easing = FastOutSlowInEasing)) }
            val jCloseR = launch { rightLegSpread.animateTo(PEAK_LEG_SLAM_SHUT_TARGET * arb0.rightSpreadScale, tween(slamDurR, easing = FastOutSlowInEasing)) }
            val jSqueezeL = launch { peakKneeShiftL.animateTo(PEAK_KNEE_SLAM_SQUEEZE * arb0.leftKneeShiftScale, tween(slamDurL + 25, easing = FastOutSlowInEasing)) }
            val jSqueezeR = launch { peakKneeShiftR.animateTo(PEAK_KNEE_SLAM_SQUEEZE * arb0.rightKneeShiftScale, tween(slamDurR + 25, easing = FastOutSlowInEasing)) }
            val jClearL = launch { settleLegL.animateTo(0f, tween(140)) }
            val jClearR = launch { settleLegR.animateTo(0f, tween(140)) }
            jCloseL.join(); jCloseR.join(); jSqueezeL.join(); jSqueezeR.join(); jClearL.join(); jClearR.join()

            // Brief tense thigh-clinch hold (~260ms) before the later pulses begin
            delay(260L)

            var leftFootPlanted = false
            var rightFootPlanted = false
            sessionLeftFootPlanted = false
            sessionRightFootPlanted = false
            var legSettlingToRest = false

            val laterPulses = buildLaterPeakLegPulses(legDriftLRng)

            // Varied later pulses + smooth final ease into resting pose
            val pulseSequenceJob = launch {
                for (pulse in laterPulses) {
                    val remainingBeforeOpen = endMs - System.currentTimeMillis()
                    if (remainingBeforeOpen <= PEAK_LEG_FINAL_EASE_MS) break

                    val arbOpen = BlossomLegIkRig.resolvePeakLegArbitration(
                        leftExtend = leftLegExtend.value,
                        rightExtend = rightLegExtend.value,
                        requestedPlantedLeft = pulse.plantedFeet,
                        requestedPlantedRight = pulse.plantedFeet
                    )
                    leftFootPlanted = arbOpen.allowPlantedLeft
                    rightFootPlanted = arbOpen.allowPlantedRight
                    sessionLeftFootPlanted = arbOpen.allowPlantedLeft
                    sessionRightFootPlanted = arbOpen.allowPlantedRight

                    // Reopening phase (mix of smaller partial reopenings and asymmetric wider releases)
                    val jOpenL = launch {
                        if (pulse.openLagLMs > 0L) delay(pulse.openLagLMs)
                        val durL = min(pulse.openDurL.toLong(), (endMs - System.currentTimeMillis()).coerceAtLeast(180L)).toInt()
                        val jSL = launch { leftLegSpread.animateTo(pulse.openSpreadL * arbOpen.leftSpreadScale, tween(durL, easing = FastOutSlowInEasing)) }
                        val jKL = launch { peakKneeShiftL.animateTo(pulse.openKneeL * arbOpen.leftKneeShiftScale, tween(durL + 45, easing = FastOutSlowInEasing)) }
                        jSL.join(); jKL.join()
                    }
                    val jOpenR = launch {
                        if (pulse.openLagRMs > 0L) delay(pulse.openLagRMs)
                        val durR = min(pulse.openDurR.toLong(), (endMs - System.currentTimeMillis()).coerceAtLeast(180L)).toInt()
                        val jSR = launch { rightLegSpread.animateTo(pulse.openSpreadR * arbOpen.rightSpreadScale, tween(durR, easing = FastOutSlowInEasing)) }
                        val jKR = launch { peakKneeShiftR.animateTo(pulse.openKneeR * arbOpen.rightKneeShiftScale, tween(durR + 45, easing = FastOutSlowInEasing)) }
                        jSR.join(); jKR.join()
                    }
                    jOpenL.join(); jOpenR.join()

                    val remainingBeforeClose = endMs - System.currentTimeMillis()
                    if (remainingBeforeClose <= PEAK_LEG_FINAL_EASE_MS) break

                    val arbClose = BlossomLegIkRig.resolvePeakLegArbitration(
                        leftExtend = leftLegExtend.value,
                        rightExtend = rightLegExtend.value,
                        requestedPlantedLeft = pulse.plantedFeet,
                        requestedPlantedRight = pulse.plantedFeet
                    )
                    leftFootPlanted = arbClose.allowPlantedLeft
                    rightFootPlanted = arbClose.allowPlantedRight
                    sessionLeftFootPlanted = arbClose.allowPlantedLeft
                    sessionRightFootPlanted = arbClose.allowPlantedRight

                    // Return / squeeze phase (with one knee occasionally lingering before beginning its return)
                    val jRetL = launch {
                        if (pulse.closeLagLMs > 0L) delay(pulse.closeLagLMs)
                        val durL = min(pulse.closeDurL.toLong(), (endMs - System.currentTimeMillis()).coerceAtLeast(180L)).toInt()
                        val jSL = launch { leftLegSpread.animateTo(pulse.closeSpreadL * arbClose.leftSpreadScale, tween(durL, easing = FastOutSlowInEasing)) }
                        val jKL = launch { peakKneeShiftL.animateTo(pulse.closeKneeL * arbClose.leftKneeShiftScale, tween(durL + 35, easing = FastOutSlowInEasing)) }
                        jSL.join(); jKL.join()
                    }
                    val jRetR = launch {
                        if (pulse.closeLagRMs > 0L) delay(pulse.closeLagRMs)
                        val durR = min(pulse.closeDurR.toLong(), (endMs - System.currentTimeMillis()).coerceAtLeast(180L)).toInt()
                        val jSR = launch { rightLegSpread.animateTo(pulse.closeSpreadR * arbClose.rightSpreadScale, tween(durR, easing = FastOutSlowInEasing)) }
                        val jKR = launch { peakKneeShiftR.animateTo(pulse.closeKneeR * arbClose.rightKneeShiftScale, tween(durR + 35, easing = FastOutSlowInEasing)) }
                        jSR.join(); jKR.join()
                    }
                    jRetL.join(); jRetR.join()

                    val remainingHold = (endMs - System.currentTimeMillis() - PEAK_LEG_FINAL_EASE_MS).coerceAtLeast(0L)
                    if (pulse.clinchHoldMs > 0L && remainingHold > 30L) {
                        delay(min(pulse.clinchHoldMs, remainingHold))
                    }
                }

                // Final movement: smoothly ease both legs & knees directly into the resting pose (0f)
                // with a gentle trailing-knee stagger so the 16s peak finishes cleanly at rest
                legSettlingToRest = true
                leftFootPlanted = false
                rightFootPlanted = false
                sessionLeftFootPlanted = false
                sessionRightFootPlanted = false
                val trailRight = legDriftRRng.nextBoolean()
                val trailLagMs = (140 + legDriftRRng.nextInt(110)).toLong()
                val remainingEase = (endMs - System.currentTimeMillis()).coerceIn(900L, PEAK_LEG_FINAL_EASE_MS)
                val leadDur = remainingEase.toInt()
                val trailDur = (remainingEase - trailLagMs).coerceAtLeast(650L).toInt()
                val jEaseL = launch {
                    if (!trailRight) delay(trailLagMs)
                    val d = if (trailRight) leadDur else trailDur
                    val jS = launch { leftLegSpread.animateTo(0f, tween(d, easing = FastOutSlowInEasing)) }
                    val jK = launch { peakKneeShiftL.animateTo(0f, tween(d, easing = FastOutSlowInEasing)) }
                    jS.join(); jK.join()
                }
                val jEaseR = launch {
                    if (trailRight) delay(trailLagMs)
                    val d = if (trailRight) trailDur else leadDur
                    val jS = launch { rightLegSpread.animateTo(0f, tween(d, easing = FastOutSlowInEasing)) }
                    val jK = launch { peakKneeShiftR.animateTo(0f, tween(d, easing = FastOutSlowInEasing)) }
                    jS.join(); jK.join()
                }
                jEaseL.join(); jEaseR.join()
            }

            // Independent leg tremor/shakes (40% slower: 75..205ms; attenuated while feet planted & faded out during final settle)
            val leftShakeJob = launch {
                while (System.currentTimeMillis() < endMs && !legSettlingToRest) {
                    val plantedScale = if (leftFootPlanted) 0.14f else 1.0f
                    val burstDir = if (legLRng.nextFloat() < 0.56f) 1f else -1f
                    val burstAmp = burstDir * (0.090f + legLRng.nextFloat() * 0.155f) * plantedScale
                    val upDur = 76 + legLRng.nextInt(120)
                    val downDur = 86 + legLRng.nextInt(135)
                    peakLegShakeL.animateTo(burstAmp, tween(upDur, easing = FastOutSlowInEasing))
                    if (legSettlingToRest) break
                    val rebound = -burstDir * (0.042f + legLRng.nextFloat() * 0.105f) * plantedScale
                    peakLegShakeL.animateTo(rebound, tween(downDur, easing = FastOutSlowInEasing))
                    if (legLRng.nextFloat() < 0.26f && !legSettlingToRest) {
                        delay((58 + legLRng.nextInt(140)).toLong())
                    }
                }
                peakLegShakeL.animateTo(0f, tween(580, easing = FastOutSlowInEasing))
            }
            val rightShakeJob = launch {
                delay((54 + legRRng.nextInt(108)).toLong())
                while (System.currentTimeMillis() < endMs && !legSettlingToRest) {
                    val plantedScale = if (rightFootPlanted) 0.14f else 1.0f
                    val burstDir = if (legRRng.nextFloat() < 0.56f) 1f else -1f
                    val burstAmp = burstDir * (0.090f + legRRng.nextFloat() * 0.155f) * plantedScale
                    val upDur = 74 + legRRng.nextInt(124)
                    val downDur = 84 + legRRng.nextInt(140)
                    peakLegShakeR.animateTo(burstAmp, tween(upDur, easing = FastOutSlowInEasing))
                    if (legSettlingToRest) break
                    val rebound = -burstDir * (0.042f + legRRng.nextFloat() * 0.105f) * plantedScale
                    peakLegShakeR.animateTo(rebound, tween(downDur, easing = FastOutSlowInEasing))
                    if (legRRng.nextFloat() < 0.26f && !legSettlingToRest) {
                        delay((54 + legRRng.nextInt(148)).toLong())
                    }
                }
                peakLegShakeR.animateTo(0f, tween(580, easing = FastOutSlowInEasing))
            }
            pulseSequenceJob.join()
            leftShakeJob.join()
            rightShakeJob.join()
        }

        // 2. Head (60% slower = 2.5x durations): deep downward dip, then slow dramatic lean-back with
        //    large organic pitch heaves, wide irregular side-to-side head turns, and pronounced rolls
        val headPitchJob = launch {
            launch { headPitch.animateTo(0f, tween(360, easing = FastOutSlowInEasing)) }
            launch { idleHeadPitch.animateTo(0f, tween(360, easing = FastOutSlowInEasing)) }
            // Dip head down (+1.0f) as thighs squeeze shut (2.5x slower than 210ms)
            peakHeadPitch.animateTo(1.0f, tween(520, easing = FastOutSlowInEasing))
            delay(950L)
            if (System.currentTimeMillis() < endMs) {
                // Throw head deeply back (-1.0f) in 920ms, then execute slow, expressive pitch arcs
                peakHeadPitch.animateTo(-1.0f, tween(920, easing = FastOutSlowInEasing))
                while (System.currentTimeMillis() < endMs) {
                    val heaveTarget = if (headRng.nextFloat() < 0.34f) {
                        -(0.42f + headRng.nextFloat() * 0.26f)
                    } else {
                        -(0.82f + headRng.nextFloat() * 0.18f)
                    }
                    peakHeadPitch.animateTo(heaveTarget, tween(440 + headRng.nextInt(580), easing = FastOutSlowInEasing))
                    if (headRng.nextFloat() < 0.28f && System.currentTimeMillis() < endMs) {
                        delay((105 + headRng.nextInt(235)).toLong())
                    }
                }
            }
        }
        val headSideJob = launch {
            var sideSign = if (headRng.nextBoolean()) 1f else -1f
            while (System.currentTimeMillis() < endMs) {
                sideSign = if (headRng.nextFloat() < 0.74f) -sideSign else sideSign
                val turnTarget = sideSign * (0.28f + headRng.nextFloat() * 0.44f)
                val rollTarget = -sideSign * (0.070f + headRng.nextFloat() * 0.100f)
                val moveDur = 280 + headRng.nextInt(380) // 60% slower (2.5x of 110..265ms)
                val jT = launch { peakHeadTurn.animateTo(turnTarget, tween(moveDur, easing = FastOutSlowInEasing)) }
                val jR = launch { peakHeadRoll.animateTo(rollTarget, tween(moveDur + 45, easing = FastOutSlowInEasing)) }
                jT.join(); jR.join()
                if (headRng.nextFloat() < 0.32f && System.currentTimeMillis() < endMs) {
                    val jitterTurn = turnTarget * (0.58f + headRng.nextFloat() * 0.26f)
                    peakHeadTurn.animateTo(jitterTurn, tween(195 + headRng.nextInt(135), easing = FastOutSlowInEasing))
                }
                delay((75 + headRng.nextInt(185)).toLong())
            }
        }

        // 3. Eyelids: close tightly for 4 full seconds at start, then open back up into dramatic
        //    rapid irregular peak blinking & flutter bursts for the remaining ~12 seconds
        val peakBlinkJob = launch {
            suspend fun runPeakBlink(amp: Float, closeMs: Int, holdMs: Long, openMs: Int) {
                val asym = latestBetaLife2AsymmetricBlinking
                val leadLeft = blinkRng.nextFloat() < 0.54f
                val staggerMs = (8 + blinkRng.nextInt(12)).toLong()
                BlossomBlinkController.runStructuredSingleBlink(
                    amp = amp,
                    closeMs = closeMs,
                    holdMs = holdMs,
                    openMs = openMs,
                    asymmetric = asym,
                    leadLeft = leadLeft,
                    staggerMs = staggerMs,
                    closeJitterMs = 0,
                    openJitterMs = 0,
                    trailAmp = amp,
                    isHoldOrPeakActive = { latestEyesHeldClosed || latestPeakEpisodeActive },
                    animateLeft = { target, dur -> eyeBlink.animateTo(target, tween(dur, easing = FastOutSlowInEasing)) },
                    animateRight = { target, dur -> eyeBlinkR.animateTo(target, tween(dur, easing = FastOutSlowInEasing)) },
                    snapLeft = { target -> eyeBlink.snapTo(target) },
                    snapRight = { target -> eyeBlinkR.snapTo(target) }
                )
            }

            // Sustained 4-second full eyelid closure right at start of the 16s peak event
            val closeL = launch { eyeBlink.animateTo(1f, tween(115, easing = FastOutSlowInEasing)) }
            val closeR = launch { eyeBlinkR.animateTo(1f, tween(122, easing = FastOutSlowInEasing)) }
            closeL.join(); closeR.join()
            val fourSecHold = PEAK_EYELID_CLOSE_DURATION_MS.coerceAtMost((endMs - System.currentTimeMillis()).coerceAtLeast(250L))
            delay(fourSecHold)
            val openL = launch { eyeBlink.animateTo(0f, tween(230, easing = FastOutSlowInEasing)) }
            val openR = launch { eyeBlinkR.animateTo(0f, tween(245, easing = FastOutSlowInEasing)) }
            openL.join(); openR.join()

            val postHoldRemainingMs = (endMs - System.currentTimeMillis()).coerceAtLeast(0L)
            val postHoldEvents = buildPostHoldPeakBlinkEvents(blinkRng, postHoldRemainingMs)
            for (blinkEv in postHoldEvents) {
                val now = System.currentTimeMillis()
                if (now >= endMs) break
                val waitMs = blinkEv.delayBeforeMs.coerceAtMost((endMs - now).coerceAtLeast(0L))
                if (waitMs > 0L) delay(waitMs)
                val nowAfterWait = System.currentTimeMillis()
                if (nowAfterWait >= endMs) break
                val clampedHoldMs = blinkEv.holdMs.coerceAtMost((endMs - nowAfterWait - blinkEv.closeMs).coerceAtLeast(18L))
                runPeakBlink(
                    amp = blinkEv.amp,
                    closeMs = blinkEv.closeMs,
                    holdMs = clampedHoldMs,
                    openMs = blinkEv.openMs
                )
            }
        }

        // 4. Mouth: gasps open at the leg-slam, then keeps moving (gasps that fall back, panting, lips
        //    pressing together between waves, slow breaths out) and fades toward closed; never held wide.
        val mouthJob = launch {
            val keys = buildPeakMouthKeys(mouthRng, (endMs - System.currentTimeMillis()).coerceAtLeast(0L))
            for (key in keys) {
                if (System.currentTimeMillis() >= endMs) break
                peakMouthOpen.animateTo(key.open, tween(key.moveMs, easing = FastOutSlowInEasing))
                val holdMs = key.holdMs.toLong().coerceAtMost((endMs - System.currentTimeMillis()).coerceAtLeast(0L))
                if (holdMs > 0L) delay(holdMs)
            }
        }

        // 5. Extremities: eye-closure-cadence toe scrunching/curling (independent timing, NOT locked to eyeBlink),
        //    subtle finger curling, and gentle arm shifting
        val extremitiesJob = launch {
            val toeScrunchJob = launch {
                val toeRng = kotlin.random.Random(startMs xor 0x3D71A9E5L)
                val scrunchEvents = buildPeakToeScrunchEvents(
                    rng = toeRng,
                    totalDurationMs = (endMs - System.currentTimeMillis()).coerceAtLeast(1_000L)
                )
                for (ev in scrunchEvents) {
                    val now = System.currentTimeMillis()
                    if (now >= endMs) break
                    val waitMs = ev.delayBeforeMs.coerceAtMost((endMs - now).coerceAtLeast(0L))
                    if (waitMs > 0L) delay(waitMs)
                    val afterWait = System.currentTimeMillis()
                    if (afterWait >= endMs) break
                    val leadLeft = toeRng.nextFloat() < 0.54f
                    val ampR = (ev.scrunchAmp + (toeRng.nextFloat() - 0.5f) * 0.08f).coerceIn(-1f, -0.62f)
                    val holdClamped = ev.holdMs.coerceAtMost((endMs - afterWait - ev.curlInMs).coerceAtLeast(120L))
                    val jL = launch {
                        if (!leadLeft) delay(ev.rightLagMs)
                        peakToeWiggleL.animateTo(ev.scrunchAmp, tween(ev.curlInMs, easing = FastOutSlowInEasing))
                        delay(holdClamped)
                        if (System.currentTimeMillis() < endMs) {
                            peakToeWiggleL.animateTo(ev.releaseTarget, tween(ev.releaseMs, easing = FastOutSlowInEasing))
                        }
                    }
                    val jR = launch {
                        if (leadLeft) delay(ev.rightLagMs)
                        peakToeWiggleR.animateTo(ampR, tween(ev.curlInMs + 25, easing = FastOutSlowInEasing))
                        delay(holdClamped)
                        if (System.currentTimeMillis() < endMs) {
                            peakToeWiggleR.animateTo(ev.releaseTarget, tween(ev.releaseMs + 30, easing = FastOutSlowInEasing))
                        }
                    }
                    jL.join(); jR.join()
                }
                val settleDur = (endMs - System.currentTimeMillis()).coerceIn(320L, 850L).toInt()
                val jEndL = launch { peakToeWiggleL.animateTo(0f, tween(settleDur, easing = FastOutSlowInEasing)) }
                val jEndR = launch { peakToeWiggleR.animateTo(0f, tween(settleDur + 60, easing = FastOutSlowInEasing)) }
                jEndL.join(); jEndR.join()
            }
            val fingersLJob = launch {
                while (System.currentTimeMillis() < endMs) {
                    val target = 0.18f + extremLRng.nextFloat() * 0.66f // subtle curl/grip 0.18..0.84
                    peakFingerCurlL.animateTo(target, tween(460 + extremLRng.nextInt(520), easing = FastOutSlowInEasing))
                    if (extremLRng.nextFloat() < 0.35f && System.currentTimeMillis() < endMs) {
                        delay((150 + extremLRng.nextInt(240)).toLong())
                    }
                }
            }
            val fingersRJob = launch {
                delay((175 + extremRRng.nextInt(220)).toLong())
                while (System.currentTimeMillis() < endMs) {
                    val target = 0.18f + extremRRng.nextFloat() * 0.66f
                    peakFingerCurlR.animateTo(target, tween(450 + extremRRng.nextInt(540), easing = FastOutSlowInEasing))
                    if (extremRRng.nextFloat() < 0.35f && System.currentTimeMillis() < endMs) {
                        delay((140 + extremRRng.nextInt(250)).toLong())
                    }
                }
            }
            val armsLJob = launch {
                while (System.currentTimeMillis() < endMs) {
                    val target = -0.52f + extremLRng.nextFloat() * 1.14f // subtle arm shift -0.52..+0.62
                    peakArmShiftL.animateTo(target, tween(760 + extremLRng.nextInt(720), easing = FastOutSlowInEasing))
                    if (extremLRng.nextFloat() < 0.40f && System.currentTimeMillis() < endMs) {
                        delay((210 + extremLRng.nextInt(320)).toLong())
                    }
                }
            }
            val armsRJob = launch {
                delay((260 + extremRRng.nextInt(320)).toLong())
                while (System.currentTimeMillis() < endMs) {
                    val target = -0.52f + extremRRng.nextFloat() * 1.14f
                    peakArmShiftR.animateTo(target, tween(740 + extremRRng.nextInt(750), easing = FastOutSlowInEasing))
                    if (extremRRng.nextFloat() < 0.40f && System.currentTimeMillis() < endMs) {
                        delay((200 + extremRRng.nextInt(330)).toLong())
                    }
                }
            }
            toeScrunchJob.join()
            fingersLJob.join(); fingersRJob.join()
            armsLJob.join(); armsRJob.join()
        }

        pulseVibrationJob.join()
        legsJob.join()
        headPitchJob.join()
        headSideJob.join()
        peakBlinkJob.join()
        mouthJob.join()
        extremitiesJob.join()
    }

    // Beat-synchronized pulse for the optional top-left Heart Rate HUD badge, switching to a slow,
    // glowing green pulsation across the entire pill during the 7-second pre-event delay
    LaunchedEffect(showExperimentalLegs, betaLife2ShowHeartRate, peakPreEventActive) {
        if (!showExperimentalLegs || !betaLife2ShowHeartRate) {
            heartPulseScale.snapTo(1f)
            heartPillPulseScale.snapTo(1f)
            return@LaunchedEffect
        }
        if (peakPreEventActive) {
            while (true) {
                val upPill = launch { heartPillPulseScale.animateTo(1.13f, tween(680, easing = FastOutSlowInEasing)) }
                val upHeart = launch { heartPulseScale.animateTo(1.24f, tween(680, easing = FastOutSlowInEasing)) }
                upPill.join(); upHeart.join()
                val downPill = launch { heartPillPulseScale.animateTo(0.98f, tween(680, easing = FastOutSlowInEasing)) }
                val downHeart = launch { heartPulseScale.animateTo(0.96f, tween(680, easing = FastOutSlowInEasing)) }
                downPill.join(); downHeart.join()
            }
        }
        heartPillPulseScale.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
        while (true) {
            val bpm = sessionState.heartRateBpm.coerceIn(
                VulvaGlTextureView.RESTING_HEART_RATE_BPM,
                VulvaGlTextureView.PEAK_MAX_HEART_RATE_BPM
            )
            val beatPeriodMs = (60_000f / bpm).roundToInt().coerceIn(360, 1050)
            val hrNorm = VulvaGlTextureView.heartRateExertionNorm(bpm)
            val systoleScale = 1.12f + 0.09f * hrNorm
            val systoleMs = (beatPeriodMs * 0.18f).roundToInt().coerceIn(70, 160)
            val diastoleMs = (beatPeriodMs * 0.28f).roundToInt().coerceIn(105, 240)
            heartPulseScale.animateTo(systoleScale, tween(systoleMs, easing = FastOutSlowInEasing))
            heartPulseScale.animateTo(1.0f, tween(diastoleMs, easing = FastOutSlowInEasing))
            val pauseMs = (beatPeriodMs - systoleMs - diastoleMs).coerceAtLeast(80).toLong()
            delay(pauseMs)
        }
    }

    // Natural involuntary blinking: calm randomized intervals at rest (~3.4–6.2s), smoothly becoming
    // more frequent during breast/vulva touch (~1.8–3.2s) and especially clitoral engagement (~1.1–2.1s).
    // Supports Tab 2 "Occasional double blinking" and Tab 3 "Asymmetric blinking" (16–38ms L/R micro-offset).
    LaunchedEffect(showExperimentalLegs, peakEpisodeActive, eyesHeldClosed) {
        if (!showExperimentalLegs) {
            eyeBlink.snapTo(0f)
            eyeBlinkR.snapTo(0f)
            return@LaunchedEffect
        }
        // Pause involuntary blinking while the 16-second peak eye choreography OR user-held closed eyes are active
        if (peakEpisodeActive || eyesHeldClosed) {
            return@LaunchedEffect
        }
        // Immediately recover any residual partial/closed lid state before entering the idle wait loop
        if (BlossomBlinkController.needsReopenRecovery(
                eyesHeldClosed = false,
                peakEpisodeActive = false,
                currentBlinkL = eyeBlink.value,
                currentBlinkR = eyeBlinkR.value
            )
        ) {
            val recoverSpec = tween<Float>(durationMillis = 180, easing = FastOutSlowInEasing)
            kotlinx.coroutines.coroutineScope {
                launch { eyeBlink.animateTo(0f, recoverSpec) }
                launch { eyeBlinkR.animateTo(0f, recoverSpec) }
            }
        }
        val rng = kotlin.random.Random(System.currentTimeMillis())

        suspend fun runSingleBlink(
            amp: Float,
            closeMs: Int,
            holdMs: Long,
            openMs: Int,
            asymmetric: Boolean
        ) {
            val leadLeft = rng.nextFloat() < 0.54f
            // v21.0: 50% tighter L/R asymmetric stagger (8–19ms instead of 16–38ms)
            val staggerMs = (8 + rng.nextInt(12)).toLong()
            val closeJitter = (rng.nextInt(11) - 5)
            val openJitter = (rng.nextInt(13) - 6)
            val trailAmp = (amp * (0.95f + rng.nextFloat() * 0.05f)).coerceIn(0f, 1f)
            BlossomBlinkController.runStructuredSingleBlink(
                amp = amp,
                closeMs = closeMs,
                holdMs = holdMs,
                openMs = openMs,
                asymmetric = asymmetric,
                leadLeft = leadLeft,
                staggerMs = staggerMs,
                closeJitterMs = closeJitter,
                openJitterMs = openJitter,
                trailAmp = trailAmp,
                isHoldOrPeakActive = { latestEyesHeldClosed || latestPeakEpisodeActive },
                animateLeft = { target, dur -> eyeBlink.animateTo(target, tween(durationMillis = dur, easing = FastOutSlowInEasing)) },
                animateRight = { target, dur -> eyeBlinkR.animateTo(target, tween(durationMillis = dur, easing = FastOutSlowInEasing)) },
                snapLeft = { target -> eyeBlink.snapTo(target) },
                snapRight = { target -> eyeBlinkR.snapTo(target) }
            )
        }

        delay(1600L)
        while (true) {
            // Yield cleanly to the dedicated 10-second peak blink choreography or user-held closed eyes
            if (latestPeakEpisodeActive || latestEyesHeldClosed) {
                delay(120L)
                continue
            }
            // Skip animating 60 FPS eyelid blinks when zoomed tightly onto the pelvis (face at y ~ 6.35 is off-screen)
            val faceCouldBeVisible = camZoom.value <= 0.62f || camTargetY.value >= 2.2f
            if (faceCouldBeVisible) {
                val stimAtBlink = sessionState.touchStimulus.coerceIn(0f, 1f)
                val enhancedDoubleBlink = latestBetaLifeDoubleBlinking
                val asymBlink = latestBetaLife2AsymmetricBlinking
                if (!enhancedDoubleBlink) {
                    val closeMs = (75 + (stimAtBlink * 18f)).roundToInt()
                    val holdMs = (28 + (stimAtBlink * 16f)).roundToInt().toLong()
                    val openMs = (135 + (stimAtBlink * 22f)).roundToInt()
                    runSingleBlink(1f, closeMs, holdMs, openMs, asymBlink)

                    val doubleBlinkProb = 0.16f + 0.16f * stimAtBlink
                    if (rng.nextFloat() < doubleBlinkProb) {
                        delay(145L)
                        runSingleBlink(1f, 70, 22L, 130, asymBlink)
                    }
                } else {
                    val isSoftHalfFlutter = rng.nextFloat() < 0.18f
                    if (isSoftHalfFlutter) {
                        val amp = 0.44f + rng.nextFloat() * 0.20f
                        runSingleBlink(
                            amp = amp,
                            closeMs = 95 + rng.nextInt(40),
                            holdMs = 24L + rng.nextInt(26),
                            openMs = 155 + rng.nextInt(55),
                            asymmetric = asymBlink
                        )
                    } else {
                        val closeMs = (68 + rng.nextInt(30) + (stimAtBlink * 16f)).roundToInt()
                        val holdMs = (22 + rng.nextInt(32) + (stimAtBlink * 14f)).roundToInt().toLong()
                        val openMs = (124 + rng.nextInt(52) + (stimAtBlink * 20f)).roundToInt()
                        runSingleBlink(1f, closeMs, holdMs, openMs, asymBlink)

                        val doubleBlinkProb = 0.44f + 0.16f * stimAtBlink
                        if (rng.nextFloat() < doubleBlinkProb) {
                            val gapMs = 95L + rng.nextInt(130)
                            delay(gapMs)
                            val secondAmp = 0.86f + rng.nextFloat() * 0.14f
                            runSingleBlink(
                                amp = secondAmp,
                                closeMs = 64 + rng.nextInt(22),
                                holdMs = 18L + rng.nextInt(22),
                                openMs = 120 + rng.nextInt(45),
                                asymmetric = asymBlink
                            )
                        }
                    }
                }
            } else if (eyeBlink.value > 0.001f || eyeBlinkR.value > 0.001f) {
                eyeBlink.snapTo(0f)
                eyeBlinkR.snapTo(0f)
            }

            // Slice wait into 120ms steps so newly starting breast/vulva/clitoris touches shorten the wait immediately
            val jitter = rng.nextFloat()
            val cadenceSpread = if (latestBetaLifeDoubleBlinking) 0.72f + rng.nextFloat() * 0.50f else 1.0f
            var elapsedWaitMs = 0L
            while (true) {
                if (latestPeakEpisodeActive) break
                val range = computeBlinkIntervalRangeMs(sessionState.touchStimulus)
                val baseWaitMs = range.first + ((range.last - range.first) * jitter).toLong()
                val targetWaitMs = (baseWaitMs * cadenceSpread).toLong().coerceAtLeast(850L)
                if (elapsedWaitMs >= targetWaitMs) break
                delay(120L)
                elapsedWaitMs += 120L
            }
        }
    }

    // Lifelike Beta 1: Subtle irregular eye microsaccades + occasional soft gaze shifts
    LaunchedEffect(showExperimentalLegs, betaLifeEyeMicrosaccades) {
        if (!showExperimentalLegs || !betaLifeEyeMicrosaccades) {
            if (!showExperimentalLegs) {
                eyeGazeX.snapTo(0f)
                eyeGazeY.snapTo(0f)
            } else {
                coroutineScope.launch { eyeGazeX.animateTo(0f, tween(260, easing = FastOutSlowInEasing)) }
                coroutineScope.launch { eyeGazeY.animateTo(0f, tween(260, easing = FastOutSlowInEasing)) }
            }
            return@LaunchedEffect
        }
        val rng = kotlin.random.Random(System.currentTimeMillis() xor 0x1A2B3C4DL)
        var anchorX = 0f
        var anchorY = 0f
        delay(450L)
        while (true) {
            val faceCouldBeVisible = camZoom.value <= 0.62f || camTargetY.value >= 2.2f
            if (!faceCouldBeVisible) {
                if (abs(eyeGazeX.value) > 0.001f || abs(eyeGazeY.value) > 0.001f) {
                    eyeGazeX.snapTo(0f)
                    eyeGazeY.snapTo(0f)
                }
                delay(360L)
                continue
            }
            val roll = rng.nextFloat()
            val targetX: Float
            val targetY: Float
            val durMs: Int
            val holdMs: Long
            if (roll < 0.66f) {
                // Fine physiological microsaccade dart around current fixation anchor
                targetX = (anchorX + (rng.nextFloat() * 2f - 1f) * 0.24f).coerceIn(-0.78f, 0.78f)
                targetY = (anchorY + (rng.nextFloat() * 2f - 1f) * 0.18f).coerceIn(-0.56f, 0.56f)
                durMs = 55 + rng.nextInt(55)
                holdMs = (380 + rng.nextInt(1280)).toLong()
            } else if (roll < 0.86f) {
                // Gentle unhurried gaze drift toward a new natural fixation point
                anchorX = (rng.nextFloat() * 2f - 1f) * 0.64f
                anchorY = (rng.nextFloat() * 2f - 1f) * 0.44f
                targetX = anchorX
                targetY = anchorY
                durMs = 135 + rng.nextInt(145)
                holdMs = (1150 + rng.nextInt(2400)).toLong()
            } else {
                // Soft return toward calm central eye contact
                anchorX = (rng.nextFloat() * 2f - 1f) * 0.10f
                anchorY = (rng.nextFloat() * 2f - 1f) * 0.08f
                targetX = anchorX
                targetY = anchorY
                durMs = 150 + rng.nextInt(130)
                holdMs = (1300 + rng.nextInt(2600)).toLong()
            }
            val spec = tween<Float>(durationMillis = durMs, easing = FastOutSlowInEasing)
            val jobX = launch { eyeGazeX.animateTo(targetX, spec) }
            val jobY = launch { eyeGazeY.animateTo(targetY, spec) }
            jobX.join()
            jobY.join()
            delay(holdMs)
        }
    }

    // Lifelike Beta 3: Gentle, irregular head repositioning on the pillow (additive to manual drags)
    LaunchedEffect(showExperimentalLegs, betaLifeHeadRepositioning) {
        if (!showExperimentalLegs || !betaLifeHeadRepositioning) {
            if (!showExperimentalLegs) {
                idleHeadTurn.snapTo(0f)
                idleHeadPitch.snapTo(0f)
                idleHeadRoll.snapTo(0f)
            } else {
                val resetSpec = tween<Float>(850, easing = FastOutSlowInEasing)
                coroutineScope.launch { idleHeadTurn.animateTo(0f, resetSpec) }
                coroutineScope.launch { idleHeadPitch.animateTo(0f, resetSpec) }
                coroutineScope.launch { idleHeadRoll.animateTo(0f, resetSpec) }
            }
            return@LaunchedEffect
        }
        val rng = kotlin.random.Random(System.currentTimeMillis() xor 0x5E6F7A8BL)
        delay(950L)
        while (true) {
            val faceCouldBeVisible = camZoom.value <= 0.62f || camTargetY.value >= 2.2f
            val recentlyDragged = (System.currentTimeMillis() - lastManualHeadDragMs) < 4200L
            if (!faceCouldBeVisible || recentlyDragged || latestPeakEpisodeActive) {
                delay(350L)
                continue
            }
            val settleBack = rng.nextFloat() < 0.30f
            val nextTurn = if (settleBack) {
                (rng.nextFloat() * 2f - 1f) * 0.04f
            } else {
                (rng.nextFloat() * 2f - 1f) * 0.22f
            }
            val nextPitch = if (settleBack) {
                rng.nextFloat() * 0.03f
            } else {
                rng.nextFloat() * 0.14f
            }
            val nextRoll = if (settleBack) {
                (rng.nextFloat() * 2f - 1f) * 0.08f
            } else {
                (rng.nextFloat() * 2f - 1f) * 0.42f
            }
            val durMs = 1650 + rng.nextInt(1550)
            // Tab 3 Lifelike+ Gaze Anticipation: eyes saccade toward the new fixation angle ~180–280ms
            // before the head glides to follow, then gently counter-rotate (VOR) as the head arrives.
            val useGazeLead = latestBetaLife2GazeAnticipation
            if (useGazeLead) {
                val deltaTurn = nextTurn - idleHeadTurn.value
                val deltaPitch = nextPitch - idleHeadPitch.value
                val leadX = (deltaTurn * 2.15f).coerceIn(-0.56f, 0.56f)
                val leadY = (-deltaPitch * 1.90f).coerceIn(-0.34f, 0.34f)
                if (abs(leadX) > 0.05f || abs(leadY) > 0.04f) {
                    val saccDur = 95 + rng.nextInt(50)
                    val jLx = launch { anticipationGazeX.animateTo(leadX, tween(saccDur, easing = FastOutSlowInEasing)) }
                    val jLy = launch { anticipationGazeY.animateTo(leadY, tween(saccDur, easing = FastOutSlowInEasing)) }
                    jLx.join()
                    jLy.join()
                    delay((175 + rng.nextInt(115)).toLong())
                }
            }
            val spec = tween<Float>(durationMillis = durMs, easing = FastOutSlowInEasing)
            val jt = launch { idleHeadTurn.animateTo(nextTurn, spec) }
            val jp = launch { idleHeadPitch.animateTo(nextPitch, spec) }
            val jr = launch { idleHeadRoll.animateTo(nextRoll, spec) }
            val jVorX = if (useGazeLead) {
                launch {
                    delay((durMs * 0.12f).roundToInt().toLong())
                    anticipationGazeX.animateTo(0f, tween((durMs * 0.72f).roundToInt().coerceAtLeast(320), easing = FastOutSlowInEasing))
                }
            } else null
            val jVorY = if (useGazeLead) {
                launch {
                    delay((durMs * 0.12f).roundToInt().toLong())
                    anticipationGazeY.animateTo(0f, tween((durMs * 0.72f).roundToInt().coerceAtLeast(320), easing = FastOutSlowInEasing))
                }
            } else null
            jt.join()
            jp.join()
            jr.join()
            jVorX?.join()
            jVorY?.join()

            val restMs = (3800 + rng.nextInt(6800)).toLong()
            delay(restMs)
        }
    }

    // Ensure Gaze Anticipation resets cleanly to 0f immediately when toggled OFF
    LaunchedEffect(showExperimentalLegs, betaLife2GazeAnticipation) {
        if (!showExperimentalLegs || !betaLife2GazeAnticipation) {
            if (!showExperimentalLegs) {
                anticipationGazeX.snapTo(0f)
                anticipationGazeY.snapTo(0f)
            } else {
                coroutineScope.launch { anticipationGazeX.animateTo(0f, tween(240, easing = FastOutSlowInEasing)) }
                coroutineScope.launch { anticipationGazeY.animateTo(0f, tween(240, easing = FastOutSlowInEasing)) }
            }
        }
    }

    // Tab 3 Lifelike+: Subtle occasional swallowing (delicate anterior throat & submental ease every ~14–28s)
    LaunchedEffect(showExperimentalLegs, betaLife2SubtleSwallowing) {
        if (!showExperimentalLegs || !betaLife2SubtleSwallowing) {
            swallowPhase.snapTo(0f)
            return@LaunchedEffect
        }
        val rng = kotlin.random.Random(System.currentTimeMillis() xor 0x2B4C6D8EL)
        // Initial brief beat so user can observe a calm swallow soon after enabling, then irregular natural spacing
        delay((2200 + rng.nextInt(2000)).toLong())
        while (true) {
            val neckCouldBeVisible = camZoom.value <= 0.72f || camTargetY.value >= 2.0f
            if (neckCouldBeVisible) {
                val durMs = 1100 + rng.nextInt(280)
                swallowPhase.snapTo(0.001f)
                swallowPhase.animateTo(1f, tween(durationMillis = durMs, easing = FastOutSlowInEasing))
                swallowPhase.snapTo(0f)
            }
            delay((13500 + rng.nextInt(14500)).toLong())
        }
    }

    // Tab 3 Lifelike+: Postural settling (small, coordinated cushion, shoulder & head micro-settle after larger movements)
    LaunchedEffect(showExperimentalLegs, betaLife2PosturalSettling) {
        if (!showExperimentalLegs || !betaLife2PosturalSettling) {
            if (!showExperimentalLegs) {
                settleHeadTurn.snapTo(0f)
                settleHeadPitch.snapTo(0f)
                settleHeadRoll.snapTo(0f)
                settleShoulderL.snapTo(0f)
                settleShoulderR.snapTo(0f)
                settleLegL.snapTo(0f)
                settleLegR.snapTo(0f)
            } else {
                val rSpec = tween<Float>(620, easing = FastOutSlowInEasing)
                coroutineScope.launch { settleHeadTurn.animateTo(0f, rSpec) }
                coroutineScope.launch { settleHeadPitch.animateTo(0f, rSpec) }
                coroutineScope.launch { settleHeadRoll.animateTo(0f, rSpec) }
                coroutineScope.launch { settleShoulderL.animateTo(0f, rSpec) }
                coroutineScope.launch { settleShoulderR.animateTo(0f, rSpec) }
                coroutineScope.launch { settleLegL.animateTo(0f, rSpec) }
                coroutineScope.launch { settleLegR.animateTo(0f, rSpec) }
            }
        }
    }
    LaunchedEffect(showExperimentalLegs, betaLife2PosturalSettling, posturalSettleTrigger) {
        if (!showExperimentalLegs || !betaLife2PosturalSettling || posturalSettleTrigger <= sessionState.lastHandledPosturalSettleTrigger) {
            return@LaunchedEffect
        }
        sessionState.lastHandledPosturalSettleTrigger = posturalSettleTrigger
        val rng = kotlin.random.Random(System.currentTimeMillis() xor posturalSettleTrigger.toLong())
        delay((340 + rng.nextInt(320)).toLong())
        if (activePointerCount > 0) return@LaunchedEffect

        val durMs = 950 + rng.nextInt(650)
        val settleSpec = tween<Float>(durationMillis = durMs, easing = FastOutSlowInEasing)
        val targetShL = 0.12f + rng.nextFloat() * 0.14f
        val targetShR = 0.10f + rng.nextFloat() * 0.14f
        val targetHT = (rng.nextFloat() * 2f - 1f) * 0.036f
        val targetHP = rng.nextFloat() * 0.028f
        val targetHR = (rng.nextFloat() * 2f - 1f) * 0.028f
        val targetLegL = if (leftLegSpread.value > 0.08f) (rng.nextFloat() * 2f - 1f) * 0.022f else 0f
        val targetLegR = if (rightLegSpread.value > 0.08f) (rng.nextFloat() * 2f - 1f) * 0.022f else 0f

        val j1 = launch { settleShoulderL.animateTo(targetShL, settleSpec) }
        val j2 = launch {
            delay((70 + rng.nextInt(140)).toLong())
            settleShoulderR.animateTo(targetShR, settleSpec)
        }
        val j3 = launch { settleHeadTurn.animateTo(targetHT, settleSpec) }
        val j4 = launch { settleHeadPitch.animateTo(targetHP, settleSpec) }
        val j5 = launch { settleHeadRoll.animateTo(targetHR, settleSpec) }
        val j6 = launch { settleLegL.animateTo(targetLegL, settleSpec) }
        val j7 = launch { settleLegR.animateTo(targetLegR, settleSpec) }
        j1.join(); j2.join(); j3.join(); j4.join(); j5.join(); j6.join(); j7.join()

        delay((900 + rng.nextInt(900)).toLong())
        if (activePointerCount > 0) return@LaunchedEffect
        val easeSpec = tween<Float>(durationMillis = 1400 + rng.nextInt(700), easing = FastOutSlowInEasing)
        launch { settleShoulderL.animateTo(0f, easeSpec) }
        launch { settleShoulderR.animateTo(0f, easeSpec) }
        launch { settleHeadTurn.animateTo(targetHT * 0.35f, easeSpec) }
        launch { settleHeadPitch.animateTo(0f, easeSpec) }
        launch { settleHeadRoll.animateTo(targetHR * 0.30f, easeSpec) }
        launch { settleLegL.animateTo(targetLegL * 0.45f, easeSpec) }
        launch { settleLegR.animateTo(targetLegR * 0.45f, easeSpec) }
    }

    // Tab 3 Lifelike+: Breath-linked nostril & lip softness (whisper-soft alar flare & relaxed exhale lip ease)
    LaunchedEffect(showExperimentalLegs, betaLife2BreathFaceCoupling) {
        if (!showExperimentalLegs || !betaLife2BreathFaceCoupling) {
            if (!showExperimentalLegs) {
                nostrilBreath.snapTo(0f)
                breathLipEase.snapTo(0f)
            } else {
                val rSpec = tween<Float>(450, easing = FastOutSlowInEasing)
                coroutineScope.launch { nostrilBreath.animateTo(0f, rSpec) }
                coroutineScope.launch { breathLipEase.animateTo(0f, rSpec) }
            }
            return@LaunchedEffect
        }
        val rng = kotlin.random.Random(System.currentTimeMillis() xor 0x6A4F2C19L)
        while (true) {
            val faceCouldBeVisible = camZoom.value <= 0.62f || camTargetY.value >= 2.2f
            if (!faceCouldBeVisible) {
                delay(420L)
                continue
            }
            val stim = max(
                sessionState.touchStimulus.coerceIn(0f, 1f),
                VulvaGlTextureView.heartRateExertionNorm(sessionState.heartRateBpm)
            )
            val deepBeat = rng.nextFloat() < (0.24f + stim * 0.18f)
            val inhaleMs = ((if (deepBeat) 1950 else 1480) + rng.nextInt(380) - (stim * 620f).roundToInt()).coerceAtLeast(620)
            val exhaleMs = ((if (deepBeat) 2450 else 1920) + rng.nextInt(460) - (stim * 740f).roundToInt()).coerceAtLeast(720)
            val peakNostril = ((if (deepBeat) 0.84f else 0.48f) + stim * 0.34f + rng.nextFloat() * 0.12f).coerceIn(0.32f, 1.0f)
            val peakLip = ((if (deepBeat) 0.24f else 0.11f) + stim * 0.26f).coerceIn(0f, 0.52f)

            val jInN = launch { nostrilBreath.animateTo(peakNostril, tween(inhaleMs, easing = FastOutSlowInEasing)) }
            val jInL = launch { breathLipEase.animateTo(peakLip * 0.35f, tween(inhaleMs, easing = FastOutSlowInEasing)) }
            jInN.join(); jInL.join()

            val jExN = launch { nostrilBreath.animateTo(0.06f, tween(exhaleMs, easing = FastOutSlowInEasing)) }
            val jExL = launch {
                breathLipEase.animateTo(peakLip, tween((exhaleMs * 0.42f).roundToInt(), easing = FastOutSlowInEasing))
                breathLipEase.animateTo(0f, tween((exhaleMs * 0.58f).roundToInt(), easing = FastOutSlowInEasing))
            }
            jExN.join(); jExL.join()
            delay(((280 + rng.nextInt(420)) * (1f - 0.65f * stim)).roundToInt().coerceAtLeast(80).toLong())
        }
    }

    // Tab 3 Lifelike+: Subtle capillary warmth across cheeks, ears & upper chest (calm organic ebb + heart-rate response)
    LaunchedEffect(showExperimentalLegs, betaLife2LivingWarmth) {
        if (!showExperimentalLegs || !betaLife2LivingWarmth) {
            if (!showExperimentalLegs) {
                livingWarmth.snapTo(0f)
            } else {
                livingWarmth.animateTo(0f, tween(550, easing = FastOutSlowInEasing))
            }
            return@LaunchedEffect
        }
        val rng = kotlin.random.Random(System.currentTimeMillis() xor 0x4D2A8F1EL)
        while (true) {
            val stim = max(
                sessionState.touchStimulus.coerceIn(0f, 1f),
                VulvaGlTextureView.heartRateExertionNorm(sessionState.heartRateBpm)
            )
            val targetWarmth = (0.24f + rng.nextFloat() * 0.14f + stim * 0.56f).coerceIn(0.20f, 0.96f)
            val durMs = if (stim > 0.2f) 1100 + rng.nextInt(500) else 2400 + rng.nextInt(1800)
            livingWarmth.animateTo(targetWarmth, tween(durMs, easing = FastOutSlowInEasing))
            delay((600 + rng.nextInt(900)).toLong())
        }
    }

    // Lifelike Beta 5: Subtle, irregular asymmetric shoulder relaxation / release
    LaunchedEffect(showExperimentalLegs, betaLifeShoulderRelaxation) {
        if (!showExperimentalLegs || !betaLifeShoulderRelaxation) {
            if (!showExperimentalLegs) {
                shoulderRelaxL.snapTo(0f)
                shoulderRelaxR.snapTo(0f)
            } else {
                val resetSpec = tween<Float>(750, easing = FastOutSlowInEasing)
                coroutineScope.launch { shoulderRelaxL.animateTo(0f, resetSpec) }
                coroutineScope.launch { shoulderRelaxR.animateTo(0f, resetSpec) }
            }
            return@LaunchedEffect
        }
        val rng = kotlin.random.Random(System.currentTimeMillis() xor 0x3C4D5E6FL)
        delay(800L)
        while (true) {
            val shouldersCouldBeVisible = camZoom.value <= 0.72f || camTargetY.value >= 1.6f
            if (!shouldersCouldBeVisible) {
                delay(420L)
                continue
            }
            // Occasional subtle pre-release breath lift before letting the shoulders melt downward
            if (rng.nextFloat() < 0.38f) {
                val liftL = -(0.06f + rng.nextFloat() * 0.12f)
                val liftR = -(0.06f + rng.nextFloat() * 0.12f)
                val liftDur = 750 + rng.nextInt(550)
                val jl = launch { shoulderRelaxL.animateTo(liftL, tween(liftDur, easing = FastOutSlowInEasing)) }
                val jr = launch { shoulderRelaxR.animateTo(liftR, tween(liftDur + rng.nextInt(180), easing = FastOutSlowInEasing)) }
                jl.join()
                jr.join()
                delay((180 + rng.nextInt(260)).toLong())
            }
            // Irregular asymmetric downward drop & cushion settle
            val baseDrop = 0.42f + rng.nextFloat() * 0.48f
            val targetL = (baseDrop + (rng.nextFloat() * 2f - 1f) * 0.14f).coerceIn(0.24f, 0.96f)
            val targetR = (baseDrop + (rng.nextFloat() * 2f - 1f) * 0.14f).coerceIn(0.24f, 0.96f)
            val dropDur = 1350 + rng.nextInt(1150)
            val staggerMs = (90 + rng.nextInt(240)).toLong()
            val leftFirst = rng.nextBoolean()
            val jA = launch {
                if (!leftFirst) delay(staggerMs)
                shoulderRelaxL.animateTo(targetL, tween(dropDur, easing = FastOutSlowInEasing))
            }
            val jB = launch {
                if (leftFirst) delay(staggerMs)
                shoulderRelaxR.animateTo(targetR, tween(dropDur + rng.nextInt(220), easing = FastOutSlowInEasing))
            }
            jA.join()
            jB.join()
            delay((2200 + rng.nextInt(4200)).toLong())

            // Gently drift back toward a varied calm baseline tension (not rigidly 0)
            val settleBase = 0.04f + rng.nextFloat() * 0.24f
            val settleDur = 1600 + rng.nextInt(1300)
            val jS1 = launch { shoulderRelaxL.animateTo((settleBase + rng.nextFloat() * 0.08f).coerceAtMost(0.34f), tween(settleDur, easing = FastOutSlowInEasing)) }
            val jS2 = launch { shoulderRelaxR.animateTo((settleBase + rng.nextFloat() * 0.08f).coerceAtMost(0.34f), tween(settleDur + rng.nextInt(240), easing = FastOutSlowInEasing)) }
            jS1.join()
            jS2.join()
            delay((2600 + rng.nextInt(5400)).toLong())
        }
    }

    // Subtle occasional idle hand, arm & finger micro-movements while resting
    LaunchedEffect(showExperimentalLegs) {
        if (!showExperimentalLegs) {
            idleArmShiftL.snapTo(0f); idleArmShiftR.snapTo(0f)
            idleFingerCurlL.snapTo(0f); idleFingerCurlR.snapTo(0f)
            return@LaunchedEffect
        }
        val restCurlL = 0.22f
        val restCurlR = 0.25f
        if (leftArmPose == BlossomArmPose.REST && rightArmPose == BlossomArmPose.REST && !blossomSpreadPoseActive) {
            idleFingerCurlL.snapTo(restCurlL)
            idleFingerCurlR.snapTo(restCurlR)
        }
        val rng = kotlin.random.Random(System.currentTimeMillis() xor 0x51C3A92BL)
        delay((3500 + rng.nextInt(3000)).toLong())
        while (true) {
            val busy = activePointerCount > 0 || peakEpisodeActive || peakPreEventActive ||
                blossomSpreadPoseActive || leftArmPose != BlossomArmPose.REST || rightArmPose != BlossomArmPose.REST
            if (busy) {
                val poseActive = blossomSpreadPoseActive ||
                    leftArmPose != BlossomArmPose.REST || rightArmPose != BlossomArmPose.REST
                val targetCurlL = if (poseActive) 0f else restCurlL
                val targetCurlR = if (poseActive) 0f else restCurlR
                if (abs(idleArmShiftL.value) > 1e-3f || abs(idleArmShiftR.value) > 1e-3f ||
                    abs(idleFingerCurlL.value - targetCurlL) > 1e-3f || abs(idleFingerCurlR.value - targetCurlR) > 1e-3f
                ) {
                    val easeOut = tween<Float>(550, easing = FastOutSlowInEasing)
                    val j1 = launch { idleArmShiftL.animateTo(0f, easeOut) }
                    val j2 = launch { idleArmShiftR.animateTo(0f, easeOut) }
                    val j3 = launch { idleFingerCurlL.animateTo(targetCurlL, easeOut) }
                    val j4 = launch { idleFingerCurlR.animateTo(targetCurlR, easeOut) }
                    j1.join(); j2.join(); j3.join(); j4.join()
                }
                delay(700L)
                continue
            }
            val handsCouldBeVisible = camZoom.value <= 0.80f || camTargetY.value in -1.8f..3.6f
            if (!handsCouldBeVisible) {
                delay(650L)
                continue
            }
            val kind = rng.nextFloat()
            val pickLeft = rng.nextBoolean()
            val moveDur = 1750 + rng.nextInt(1250)
            val relaxDur = 2050 + rng.nextInt(1250)
            if (kind < 0.52f) {
                // Delicate slow finger curl/uncurl around soft anatomical rest posture
                val curlDelta = (if (rng.nextFloat() < 0.7f) 1f else -0.55f) * (0.055f + rng.nextFloat() * 0.095f)
                val echoOther = rng.nextFloat() < 0.35f
                val jA = launch {
                    if (pickLeft) idleFingerCurlL.animateTo((restCurlL + curlDelta).coerceIn(0.06f, 0.45f), tween(moveDur, easing = FastOutSlowInEasing))
                    else idleFingerCurlR.animateTo((restCurlR + curlDelta).coerceIn(0.06f, 0.45f), tween(moveDur, easing = FastOutSlowInEasing))
                }
                val jB = if (echoOther) launch {
                    delay((260 + rng.nextInt(420)).toLong())
                    val otherDelta = curlDelta * (0.45f + rng.nextFloat() * 0.35f)
                    if (pickLeft) idleFingerCurlR.animateTo((restCurlR + otherDelta).coerceIn(0.06f, 0.45f), tween(moveDur + 260, easing = FastOutSlowInEasing))
                    else idleFingerCurlL.animateTo((restCurlL + otherDelta).coerceIn(0.06f, 0.45f), tween(moveDur + 260, easing = FastOutSlowInEasing))
                } else null
                jA.join(); jB?.join()
                delay((650 + rng.nextInt(1050)).toLong())
                val jR1 = launch { idleFingerCurlL.animateTo(restCurlL, tween(relaxDur, easing = FastOutSlowInEasing)) }
                val jR2 = launch { idleFingerCurlR.animateTo(restCurlR, tween(relaxDur + 180, easing = FastOutSlowInEasing)) }
                jR1.join(); jR2.join()
            } else if (kind < 0.82f) {
                // Whisper-subtle forearm/hand cushion settle paired with soft finger relax
                val armShift = (if (rng.nextBoolean()) 1f else -1f) * (0.035f + rng.nextFloat() * 0.050f)
                val curlAmp = 0.04f + rng.nextFloat() * 0.065f
                val j1 = launch {
                    if (pickLeft) idleArmShiftL.animateTo(armShift, tween(moveDur, easing = FastOutSlowInEasing))
                    else idleArmShiftR.animateTo(armShift, tween(moveDur, easing = FastOutSlowInEasing))
                }
                val j2 = launch {
                    if (pickLeft) idleFingerCurlL.animateTo((restCurlL + curlAmp).coerceAtMost(0.45f), tween(moveDur + 180, easing = FastOutSlowInEasing))
                    else idleFingerCurlR.animateTo((restCurlR + curlAmp).coerceAtMost(0.45f), tween(moveDur + 180, easing = FastOutSlowInEasing))
                }
                j1.join(); j2.join()
                delay((950 + rng.nextInt(1400)).toLong())
                val jR1 = launch { idleArmShiftL.animateTo(0f, tween(relaxDur, easing = FastOutSlowInEasing)) }
                val jR2 = launch { idleArmShiftR.animateTo(0f, tween(relaxDur, easing = FastOutSlowInEasing)) }
                val jR3 = launch { idleFingerCurlL.animateTo(restCurlL, tween(relaxDur + 140, easing = FastOutSlowInEasing)) }
                val jR4 = launch { idleFingerCurlR.animateTo(restCurlR, tween(relaxDur + 140, easing = FastOutSlowInEasing)) }
                jR1.join(); jR2.join(); jR3.join(); jR4.join()
            } else {
                // Gentle staggered asymmetric two-hand settle
                val shiftL = (rng.nextFloat() * 2f - 1f) * 0.055f
                val shiftR = (rng.nextFloat() * 2f - 1f) * 0.055f
                val curlL = (restCurlL + 0.035f + rng.nextFloat() * 0.065f).coerceAtMost(0.45f)
                val curlR = (restCurlR + 0.035f + rng.nextFloat() * 0.065f).coerceAtMost(0.45f)
                val j1 = launch { idleArmShiftL.animateTo(shiftL, tween(moveDur, easing = FastOutSlowInEasing)) }
                val j2 = launch { idleFingerCurlL.animateTo(curlL, tween(moveDur + 160, easing = FastOutSlowInEasing)) }
                val j3 = launch {
                    delay((300 + rng.nextInt(380)).toLong())
                    idleArmShiftR.animateTo(shiftR, tween(moveDur + 200, easing = FastOutSlowInEasing))
                }
                val j4 = launch {
                    delay((300 + rng.nextInt(380)).toLong())
                    idleFingerCurlR.animateTo(curlR, tween(moveDur + 260, easing = FastOutSlowInEasing))
                }
                j1.join(); j2.join(); j3.join(); j4.join()
                delay((1000 + rng.nextInt(1500)).toLong())
                val jR1 = launch { idleArmShiftL.animateTo(0f, tween(relaxDur, easing = FastOutSlowInEasing)) }
                val jR2 = launch { idleArmShiftR.animateTo(0f, tween(relaxDur + 180, easing = FastOutSlowInEasing)) }
                val jR3 = launch { idleFingerCurlL.animateTo(restCurlL, tween(relaxDur, easing = FastOutSlowInEasing)) }
                val jR4 = launch { idleFingerCurlR.animateTo(restCurlR, tween(relaxDur + 180, easing = FastOutSlowInEasing)) }
                jR1.join(); jR2.join(); jR3.join(); jR4.join()
            }
            delay((6500 + rng.nextInt(8000)).toLong())
        }
    }

    // Subtle occasional idle leg, knee & toe micro-movements while resting
    LaunchedEffect(showExperimentalLegs) {
        if (!showExperimentalLegs) {
            idleLegSpreadL.snapTo(0f); idleLegSpreadR.snapTo(0f)
            idleKneeShiftL.snapTo(0f); idleKneeShiftR.snapTo(0f)
            idleToeWiggleL.snapTo(0f); idleToeWiggleR.snapTo(0f)
            return@LaunchedEffect
        }
        val rng = kotlin.random.Random(System.currentTimeMillis() xor 0x2B9E47D1L)
        delay((5500 + rng.nextInt(4000)).toLong())
        while (true) {
            val busy = activePointerCount > 0 || peakEpisodeActive || peakPreEventActive
            if (busy) {
                if (abs(idleLegSpreadL.value) > 1e-3f || abs(idleLegSpreadR.value) > 1e-3f ||
                    abs(idleKneeShiftL.value) > 1e-3f || abs(idleKneeShiftR.value) > 1e-3f ||
                    abs(idleToeWiggleL.value) > 1e-3f || abs(idleToeWiggleR.value) > 1e-3f
                ) {
                    val easeOut = tween<Float>(600, easing = FastOutSlowInEasing)
                    val j1 = launch { idleLegSpreadL.animateTo(0f, easeOut) }
                    val j2 = launch { idleLegSpreadR.animateTo(0f, easeOut) }
                    val j3 = launch { idleKneeShiftL.animateTo(0f, easeOut) }
                    val j4 = launch { idleKneeShiftR.animateTo(0f, easeOut) }
                    val j5 = launch { idleToeWiggleL.animateTo(0f, easeOut) }
                    val j6 = launch { idleToeWiggleR.animateTo(0f, easeOut) }
                    j1.join(); j2.join(); j3.join(); j4.join(); j5.join(); j6.join()
                }
                delay(700L)
                continue
            }
            val legsCouldBeVisible = camZoom.value <= 0.80f || camTargetY.value <= 1.8f
            if (!legsCouldBeVisible) {
                delay(650L)
                continue
            }
            val kind = rng.nextFloat()
            val pickLeft = rng.nextBoolean()
            val moveDur = 2000 + rng.nextInt(1400)
            val relaxDur = 2200 + rng.nextInt(1400)
            if (kind < 0.48f) {
                // Very subtle single-leg relaxation drift (small leg spread + gentle knee sway)
                val dir = if (rng.nextBoolean()) 1f else -1f
                val legShift = dir * (0.018f + rng.nextFloat() * 0.024f)
                val kneeShift = dir * (0.022f + rng.nextFloat() * 0.028f)
                val j1 = launch {
                    if (pickLeft) idleLegSpreadL.animateTo(legShift, tween(moveDur, easing = FastOutSlowInEasing))
                    else idleLegSpreadR.animateTo(legShift, tween(moveDur, easing = FastOutSlowInEasing))
                }
                val j2 = launch {
                    if (pickLeft) idleKneeShiftL.animateTo(kneeShift, tween(moveDur + 180, easing = FastOutSlowInEasing))
                    else idleKneeShiftR.animateTo(kneeShift, tween(moveDur + 180, easing = FastOutSlowInEasing))
                }
                j1.join(); j2.join()
                delay((1200 + rng.nextInt(1800)).toLong())
                val jR1 = launch { idleLegSpreadL.animateTo(0f, tween(relaxDur, easing = FastOutSlowInEasing)) }
                val jR2 = launch { idleLegSpreadR.animateTo(0f, tween(relaxDur, easing = FastOutSlowInEasing)) }
                val jR3 = launch { idleKneeShiftL.animateTo(0f, tween(relaxDur + 150, easing = FastOutSlowInEasing)) }
                val jR4 = launch { idleKneeShiftR.animateTo(0f, tween(relaxDur + 150, easing = FastOutSlowInEasing)) }
                jR1.join(); jR2.join(); jR3.join(); jR4.join()
            } else if (kind < 0.82f) {
                // Gentle occasional toe flex/relax
                val toeAmp = 0.06f + rng.nextFloat() * 0.09f
                val toeDur = 1450 + rng.nextInt(900)
                val j1 = launch {
                    if (pickLeft) idleToeWiggleL.animateTo(toeAmp, tween(toeDur, easing = FastOutSlowInEasing))
                    else idleToeWiggleR.animateTo(toeAmp, tween(toeDur, easing = FastOutSlowInEasing))
                }
                val j2 = if (rng.nextFloat() < 0.35f) launch {
                    delay((240 + rng.nextInt(380)).toLong())
                    val otherToe = toeAmp * (0.45f + rng.nextFloat() * 0.40f)
                    if (pickLeft) idleToeWiggleR.animateTo(otherToe, tween(toeDur + 220, easing = FastOutSlowInEasing))
                    else idleToeWiggleL.animateTo(otherToe, tween(toeDur + 220, easing = FastOutSlowInEasing))
                } else null
                j1.join(); j2?.join()
                delay((450 + rng.nextInt(700)).toLong())
                val jR1 = launch { idleToeWiggleL.animateTo(0f, tween(toeDur + 350, easing = FastOutSlowInEasing)) }
                val jR2 = launch { idleToeWiggleR.animateTo(0f, tween(toeDur + 450, easing = FastOutSlowInEasing)) }
                jR1.join(); jR2.join()
            } else {
                // Soft paired knee settle + subtle opposite toe relaxation
                val kneeShift = (if (rng.nextBoolean()) 1f else -1f) * (0.020f + rng.nextFloat() * 0.025f)
                val toeAmp = 0.055f + rng.nextFloat() * 0.075f
                val j1 = launch {
                    if (pickLeft) idleKneeShiftL.animateTo(kneeShift, tween(moveDur, easing = FastOutSlowInEasing))
                    else idleKneeShiftR.animateTo(kneeShift, tween(moveDur, easing = FastOutSlowInEasing))
                }
                val j2 = launch {
                    delay((260 + rng.nextInt(420)).toLong())
                    if (pickLeft) idleToeWiggleR.animateTo(toeAmp, tween(1600 + rng.nextInt(700), easing = FastOutSlowInEasing))
                    else idleToeWiggleL.animateTo(toeAmp, tween(1600 + rng.nextInt(700), easing = FastOutSlowInEasing))
                }
                j1.join(); j2.join()
                delay((950 + rng.nextInt(1350)).toLong())
                val jR1 = launch { idleKneeShiftL.animateTo(0f, tween(relaxDur, easing = FastOutSlowInEasing)) }
                val jR2 = launch { idleKneeShiftR.animateTo(0f, tween(relaxDur, easing = FastOutSlowInEasing)) }
                val jR3 = launch { idleToeWiggleL.animateTo(0f, tween(1800, easing = FastOutSlowInEasing)) }
                val jR4 = launch { idleToeWiggleR.animateTo(0f, tween(1800, easing = FastOutSlowInEasing)) }
                jR1.join(); jR2.join(); jR3.join(); jR4.join()
            }
            delay((8500 + rng.nextInt(9000)).toLong())
        }
    }

    // Lifelike Beta 6: Subtle, irregular serene facial expression micro-shifts
    LaunchedEffect(showExperimentalLegs, betaLifeFacialExpressions) {
        if (!showExperimentalLegs || !betaLifeFacialExpressions) {
            if (!showExperimentalLegs) {
                faceWarmth.snapTo(0f)
                faceBrow.snapTo(0f)
                faceLipSoft.snapTo(0f)
            } else {
                val resetSpec = tween<Float>(680, easing = FastOutSlowInEasing)
                coroutineScope.launch { faceWarmth.animateTo(0f, resetSpec) }
                coroutineScope.launch { faceBrow.animateTo(0f, resetSpec) }
                coroutineScope.launch { faceLipSoft.animateTo(0f, resetSpec) }
            }
            return@LaunchedEffect
        }
        val rng = kotlin.random.Random(System.currentTimeMillis() xor 0x7A8B9C0DL)
        delay(650L)
        while (true) {
            val faceCouldBeVisible = camZoom.value <= 0.62f || camTargetY.value >= 2.2f
            if (!faceCouldBeVisible) {
                delay(420L)
                continue
            }
            val stim = sessionState.touchStimulus.coerceIn(0f, 1f)
            val mood = rng.nextFloat()
            val tWarmth: Float
            val tBrow: Float
            val tLip: Float
            when {
                mood < 0.34f -> {
                    // Quiet, soft micro-smile warmth
                    tWarmth = (0.34f + rng.nextFloat() * 0.38f + stim * 0.14f).coerceIn(0f, 0.90f)
                    tBrow = (rng.nextFloat() * 0.22f - 0.04f).coerceIn(-0.25f, 0.30f)
                    tLip = (0.08f + rng.nextFloat() * 0.24f).coerceIn(0f, 0.55f)
                }
                mood < 0.58f -> {
                    // Gentle, soft brow curiosity / quiet attentiveness
                    tWarmth = (0.08f + rng.nextFloat() * 0.22f).coerceIn(0f, 0.45f)
                    tBrow = (0.28f + rng.nextFloat() * 0.38f).coerceIn(0f, 0.72f)
                    tLip = (0.04f + rng.nextFloat() * 0.16f).coerceIn(0f, 0.35f)
                }
                mood < 0.80f -> {
                    // Deep calm relaxed exhale ease
                    tWarmth = (0.14f + rng.nextFloat() * 0.24f).coerceIn(0f, 0.50f)
                    tBrow = (-0.22f + rng.nextFloat() * 0.26f).coerceIn(-0.30f, 0.12f)
                    tLip = (0.32f + rng.nextFloat() * 0.42f + stim * 0.16f).coerceIn(0f, 0.88f)
                }
                else -> {
                    // Quiet near-neutral serene rest
                    tWarmth = rng.nextFloat() * 0.12f
                    tBrow = (rng.nextFloat() * 2f - 1f) * 0.08f
                    tLip = rng.nextFloat() * 0.10f
                }
            }
            val durMs = 1150 + rng.nextInt(1350)
            val jW = launch { faceWarmth.animateTo(tWarmth, tween(durMs, easing = FastOutSlowInEasing)) }
            val jB = launch { faceBrow.animateTo(tBrow, tween(durMs + rng.nextInt(260), easing = FastOutSlowInEasing)) }
            val jL = launch { faceLipSoft.animateTo(tLip, tween(durMs + rng.nextInt(220), easing = FastOutSlowInEasing)) }
            jW.join()
            jB.join()
            jL.join()

            delay((2800 + rng.nextInt(5200)).toLong())
        }
    }

    // Talk to Blossom (Alpha): execute embodied 3D actions & emotion palette on Blossom's live rig
    LaunchedEffect(talkAlphaEnabled, talkState.actionBatch?.token) {
        if (!talkAlphaEnabled) return@LaunchedEffect
        val batch = talkState.actionBatch ?: return@LaunchedEffect
        if (batch.token <= sessionState.lastHandledTalkActionToken) return@LaunchedEffect
        sessionState.lastHandledTalkActionToken = batch.token

        // Map conversational emotion onto Blossom's natural facial warmth, brow, and lip channels
        launch {
            val (tWarmth, tBrow, tLip, tLiving) = when (batch.emotion) {
                BlossomEmotion.WARM -> listOf(0.42f, 0.14f, 0.28f, -1f)
                BlossomEmotion.FLUSHED -> listOf(0.78f, 0.24f, 0.46f, 0.56f)
                BlossomEmotion.PLAYFUL -> listOf(0.56f, 0.34f, 0.42f, -1f)
                BlossomEmotion.SHY -> listOf(0.62f, 0.28f, 0.32f, -1f)
                BlossomEmotion.FOCUSED -> listOf(0.22f, 0.18f, 0.16f, -1f)
                BlossomEmotion.RELAXED -> listOf(0.30f, 0.08f, 0.36f, -1f)
                BlossomEmotion.INTENSE -> listOf(0.90f, 0.48f, 0.62f, 0.78f)
            }
            val exprSpec = tween<Float>(durationMillis = 520, easing = FastOutSlowInEasing)
            launch { faceWarmth.animateTo(tWarmth, exprSpec) }
            launch { faceBrow.animateTo(tBrow, exprSpec) }
            launch { faceLipSoft.animateTo(tLip, exprSpec) }
            if (tLiving >= 0f && livingWarmth.value < tLiving) {
                launch { livingWarmth.animateTo(tLiving, tween(700, easing = FastOutSlowInEasing)) }
            }
        }

        val smoothSpring = spring<Float>(dampingRatio = 0.82f, stiffness = Spring.StiffnessLow)
        batch.actions.forEach { cmd ->
            val amp = cmd.intensity.coerceIn(0.25f, 1.0f)
            when (cmd.type) {
                BlossomActionType.SPREAD_LABIA -> {
                    setTwoHandSpreadActive(true)
                }
                BlossomActionType.SPREAD_LABIA_LEFT -> {
                    setSideArmPose(isLeft = true, BlossomArmPose.SPREAD_LABIA_1H_V)
                }
                BlossomActionType.SPREAD_LABIA_RIGHT -> {
                    setSideArmPose(isLeft = false, BlossomArmPose.SPREAD_LABIA_1H_V)
                }
                BlossomActionType.GRAB_LEFT_BREAST -> {
                    setSideArmPose(isLeft = true, BlossomArmPose.GRAB_BREAST)
                }
                BlossomActionType.GRAB_RIGHT_BREAST -> {
                    setSideArmPose(isLeft = false, BlossomArmPose.GRAB_BREAST)
                }
                BlossomActionType.HAND_OVER_MOUTH_LEFT -> {
                    setSideArmPose(isLeft = true, BlossomArmPose.HAND_OVER_MOUTH)
                }
                BlossomActionType.HAND_OVER_MOUTH_RIGHT -> {
                    setSideArmPose(isLeft = false, BlossomArmPose.HAND_OVER_MOUTH)
                }
                BlossomActionType.REST_LEFT_HAND_CHEST -> {
                    setSideArmPose(isLeft = true, BlossomArmPose.UPPER_CHEST_REST)
                }
                BlossomActionType.REST_RIGHT_HAND_CHEST -> {
                    setSideArmPose(isLeft = false, BlossomArmPose.UPPER_CHEST_REST)
                }
                BlossomActionType.RELEASE_LEFT_ARM -> {
                    setSideArmPose(isLeft = true, BlossomArmPose.REST)
                }
                BlossomActionType.RELEASE_RIGHT_ARM -> {
                    setSideArmPose(isLeft = false, BlossomArmPose.REST)
                }
                BlossomActionType.RELAX_HANDS -> {
                    setTwoHandSpreadActive(false)
                    releaseBackArms()
                    leftArmPose = BlossomArmPose.REST
                    rightArmPose = BlossomArmPose.REST
                }
                BlossomActionType.SHAKE_HEAD_NO -> {
                    lastManualHeadDragMs = System.currentTimeMillis()
                    launch {
                        val swing = (0.44f * amp).coerceIn(0.20f, 0.56f)
                        headTurn.animateTo(-swing, tween(190, easing = FastOutSlowInEasing))
                        headTurn.animateTo(swing, tween(230, easing = FastOutSlowInEasing))
                        headTurn.animateTo(-swing * 0.72f, tween(210, easing = FastOutSlowInEasing))
                        headTurn.animateTo(swing * 0.42f, tween(190, easing = FastOutSlowInEasing))
                        headTurn.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
                    }
                }
                BlossomActionType.NOD_HEAD_YES -> {
                    lastManualHeadDragMs = System.currentTimeMillis()
                    launch {
                        val dip = (0.32f * amp).coerceIn(0.16f, 0.44f)
                        headPitch.animateTo(dip, tween(190, easing = FastOutSlowInEasing))
                        headPitch.animateTo(-dip * 0.28f, tween(210, easing = FastOutSlowInEasing))
                        headPitch.animateTo(dip * 0.80f, tween(200, easing = FastOutSlowInEasing))
                        headPitch.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
                    }
                }
                BlossomActionType.TURN_HEAD_LEFT -> {
                    lastManualHeadDragMs = System.currentTimeMillis()
                    launch { headTurn.animateTo((-0.62f * amp).coerceIn(-0.90f, -0.18f), smoothSpring) }
                }
                BlossomActionType.TURN_HEAD_RIGHT -> {
                    lastManualHeadDragMs = System.currentTimeMillis()
                    launch { headTurn.animateTo((0.62f * amp).coerceIn(0.18f, 0.90f), smoothSpring) }
                }
                BlossomActionType.CENTER_HEAD -> {
                    lastManualHeadDragMs = System.currentTimeMillis()
                    launch { headTurn.animateTo(0f, smoothSpring) }
                    launch { headPitch.animateTo(0f, smoothSpring) }
                }
                BlossomActionType.TILT_HEAD_UP -> {
                    lastManualHeadDragMs = System.currentTimeMillis()
                    launch { headPitch.animateTo((-0.52f * amp).coerceIn(-0.82f, -0.16f), smoothSpring) }
                }
                BlossomActionType.TILT_HEAD_DOWN -> {
                    lastManualHeadDragMs = System.currentTimeMillis()
                    launch { headPitch.animateTo((0.52f * amp).coerceIn(0.16f, 0.82f), smoothSpring) }
                }
                BlossomActionType.OPEN_MOUTH -> {
                    val targetOpen = (0.36f + 0.56f * amp).coerceIn(0.32f, 0.96f)
                    launch { manualMouthOpen.animateTo(targetOpen, tween(340, easing = FastOutSlowInEasing)) }
                }
                BlossomActionType.CLOSE_MOUTH -> {
                    launch { manualMouthOpen.animateTo(0f, tween(300, easing = FastOutSlowInEasing)) }
                }
                BlossomActionType.SPREAD_LEGS -> {
                    val targetSpread = (0.46f + 0.42f * amp).coerceIn(0.35f, 0.92f)
                    launch { leftLegSpread.animateTo(targetSpread, smoothSpring) }
                    launch { rightLegSpread.animateTo(targetSpread, smoothSpring) }
                }
                BlossomActionType.CLOSE_LEGS -> {
                    val targetClose = (-0.48f - 0.36f * amp).coerceIn(-0.84f, -0.35f)
                    launch { leftLegSpread.animateTo(targetClose, smoothSpring) }
                    launch { rightLegSpread.animateTo(targetClose, smoothSpring) }
                }
                BlossomActionType.RELAX_LEGS -> {
                    launch { leftLegSpread.animateTo(0f, smoothSpring) }
                    launch { rightLegSpread.animateTo(0f, smoothSpring) }
                    setLegExtension(leftTarget = 0f, rightTarget = 0f)
                }
                BlossomActionType.EXTEND_LEFT_LEG -> {
                    setLegExtension(leftTarget = 1f)
                }
                BlossomActionType.EXTEND_RIGHT_LEG -> {
                    setLegExtension(rightTarget = 1f)
                }
                BlossomActionType.EXTEND_BOTH_LEGS -> {
                    setLegExtension(leftTarget = 1f, rightTarget = 1f)
                }
                BlossomActionType.BEND_LEFT_LEG -> {
                    setLegExtension(leftTarget = 0f)
                }
                BlossomActionType.BEND_RIGHT_LEG -> {
                    setLegExtension(rightTarget = 0f)
                }
                BlossomActionType.BEND_BOTH_LEGS -> {
                    setLegExtension(leftTarget = 0f, rightTarget = 0f)
                }
                BlossomActionType.CLOSE_EYES -> {
                    eyesHeldClosed = true
                }
                BlossomActionType.OPEN_EYES -> {
                    eyesHeldClosed = false
                }
                BlossomActionType.LOOK_AT_CAMERA -> {
                    launch { eyeGazeX.animateTo(0f, tween(260, easing = FastOutSlowInEasing)) }
                    launch { eyeGazeY.animateTo(0f, tween(260, easing = FastOutSlowInEasing)) }
                    launch { anticipationGazeX.animateTo(0f, tween(260, easing = FastOutSlowInEasing)) }
                    launch { anticipationGazeY.animateTo(0f, tween(260, easing = FastOutSlowInEasing)) }
                }
                BlossomActionType.LOOK_DOWN -> {
                    launch { eyeGazeY.animateTo((0.58f * amp).coerceIn(0.25f, 0.72f), tween(300, easing = FastOutSlowInEasing)) }
                    launch {
                        val nextPitch = (headPitch.value + 0.18f * amp).coerceIn(-0.80f, 0.72f)
                        headPitch.animateTo(nextPitch, smoothSpring)
                    }
                }
                BlossomActionType.DEEP_SIGH -> {
                    postPeakSighCount = 1
                    postPeakSighToken++
                }
                BlossomActionType.RESET_POSE -> {
                    setTwoHandSpreadActive(false)
                    releaseBackArms()
                    straightenLyingBack()
                    lowerLegs()
                    leftArmPose = BlossomArmPose.REST
                    rightArmPose = BlossomArmPose.REST
                    eyesHeldClosed = false
                    lastManualHeadDragMs = System.currentTimeMillis()
                    launch { headTurn.animateTo(0f, smoothSpring) }
                    launch { headPitch.animateTo(0f, smoothSpring) }
                    launch { manualMouthOpen.animateTo(0f, tween(320, easing = FastOutSlowInEasing)) }
                    launch { leftLegSpread.animateTo(0f, smoothSpring) }
                    launch { rightLegSpread.animateTo(0f, smoothSpring) }
                    setLegExtension(leftTarget = 0f, rightTarget = 0f)
                    launch { eyeGazeX.animateTo(0f, tween(280, easing = FastOutSlowInEasing)) }
                    launch { eyeGazeY.animateTo(0f, tween(280, easing = FastOutSlowInEasing)) }
                }
            }
        }
    }

    // Talk to Blossom (Alpha): subtle, natural lip cadence while spoken TTS reply plays
    LaunchedEffect(talkAlphaEnabled, talkState.isSpeaking) {
        if (!talkAlphaEnabled || !talkState.isSpeaking) return@LaunchedEffect
        var droveMouth = false
        try {
            var step = 0
            while (true) {
                val targetLip = if (step % 2 == 0) 0.56f else 0.20f
                val durMs = if (step % 2 == 0) 135 else 115
                val lipJob = launch { breathLipEase.animateTo(targetLip, tween(durMs, easing = FastOutSlowInEasing)) }
                if (!peakEpisodeActive && !peakPreEventActive && (droveMouth || manualMouthOpen.value < 0.22f)) {
                    droveMouth = true
                    val targetMouth = if (step % 2 == 0) (0.14f + (step % 3) * 0.03f) else 0.04f
                    launch { manualMouthOpen.animateTo(targetMouth, tween(durMs, easing = FastOutSlowInEasing)) }
                }
                lipJob.join()
                step++
            }
        } finally {
            coroutineScope.launch {
                breathLipEase.animateTo(0f, tween(180, easing = FastOutSlowInEasing))
                if (droveMouth && manualMouthOpen.value < 0.26f) {
                    manualMouthOpen.animateTo(0f, tween(180, easing = FastOutSlowInEasing))
                }
            }
        }
    }

    fun trigger3DSensory(
        part: AnatomyPart,
        nx: Float,
        ny: Float,
        isDrag: Boolean,
        isOngoing: Boolean = false
    ) {
        latestOnSelectPart(part.id)
        sessionState.recordTouchTelemetry(
            regionLabel = part.name,
            actionType = if (isDrag) "gentle glide and stretch" else "tap",
            isOngoing = isOngoing
        )
        touchGlowX = nx
        touchGlowY = ny
        touchGlowColor = when (part.sensitivityTier) {
            SensitivityTier.ULTRA -> Color(0xFFFFA8C2)
            SensitivityTier.HIGH -> Color(0xFFFFC7BC)
            SensitivityTier.MODERATE -> Color(0xFFFFE5CC)
        }
        coroutineScope.launch {
            touchGlowIntensity.snapTo(if (part.sensitivityTier == SensitivityTier.ULTRA) 1.0f else 0.72f)
            delay(90L)
            touchGlowIntensity.animateTo(0f, spring(dampingRatio = 1f, stiffness = Spring.StiffnessLow))
        }
        if (latestHapticsEnabled) {
            if (isDrag) {
                hapticsEngine.triggerDragPulse(part.sensitivityTier)
            } else {
                hapticsEngine.triggerTap(part.sensitivityTier)
                if (part.sensitivityTier == SensitivityTier.ULTRA) {
                    composeHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                } else {
                    composeHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
        }
    }

    // Capture the beta controls separately so Surface and BoxWithConstraints stay
    // below the DEX invoke-range limit of 255 argument words.
    val betaControls: @Composable BoxScope.() -> Unit = {
        // Always-on-top Floating Hamburger Beta Menu (Vulva + Life + Life+)
        val activeVulvaBetaCount =
            (if (betaV3OrganicContinuity) 1 else 0) +
            (if (betaV3SoftPigmentation) 1 else 0) +
            (if (betaV3AnatomicalAsymmetry) 1 else 0) +
            (if (betaV3RegionalSurfaceDetail) 1 else 0) +
            (if (betaV3LabialVestibuleBlend) 1 else 0) +
            (if (betaV3IntricateLabiaFolds) 1 else 0) +
            (if (betaV3MedialRootContinuity) 1 else 0) +
            (if (betaV3HoodMonsBlend) 1 else 0) +
            (if (betaV3HoodMonsUpperBlend) 1 else 0) +
            vulvaRealism.enabledCount +
            (if (betaV3InnerTissueSheenStrength > 0.005f) 1 else 0) +
            (if (betaV3IntroitusRoundness > 0.005f) 1 else 0) +
            (if (betaV3PeakWetnessIntensity > 0.005f) 1 else 0) +
            (if (betaV3MucosalPinkness && betaV3MucosalPinknessStrength > 0.005f) 1 else 0) +
            (if (betaVulvaElasticityEnabled && betaVulvaElasticity > 0.005f) 1 else 0) +
            (if (betaBreastSizeBoostEnabled && betaBreastSizeBoost > 0.005f) 1 else 0)
        val activeLifelikeBetaCount =
            (if (betaLifeEyeMicrosaccades) 1 else 0) +
            (if (betaLifeDoubleBlinking) 1 else 0) +
            (if (betaLifeHeadRepositioning) 1 else 0) +
            (if (betaLifeDeepBreathsSighs) 1 else 0) +
            (if (betaLifeShoulderRelaxation) 1 else 0) +
            (if (betaLifeFacialExpressions) 1 else 0)
        val activeVisualRealismCount =
            (if (betaRealismLayeredHair) 1 else 0) +
            (if (betaRealismEyesAndLashes) 1 else 0) +
            (if (betaRealismContactShadows) 1 else 0) +
            (if (betaRealismDynamicCreases) 1 else 0) +
            (if (betaRealismFacialMicro) 1 else 0) +
            (if (betaRealismSurfaceMicro) 1 else 0) +
            (if (betaRealismHipThighSwing) 1 else 0) +
            (if (betaRealismFullFrontThigh) 1 else 0) +
            (if (betaRealismProximalMedialThighVolume) 1 else 0) +
            (if (betaRealismSdfThighOwnership) 1 else 0) +
            (if (betaRealismCleanSdfThighRing) 1 else 0) +
            (if (betaRealismGlutealFemoralContinuity) 1 else 0) +
            (if (betaRealismInferomedialGlutealCoupling) 1 else 0) +
            (if (betaRealismPelvicSeamContinuity) 1 else 0) +
            (if (betaRealismInferiorGlutealReconcile) 1 else 0) +
            (if (betaRealismCoreMaskSmoothAndGluteCurve) 1 else 0) +
            (if (betaRealismKneeDeformationCorrection) 1 else 0) +
            (if (betaRealismJointVolumePreservation) 1 else 0) +
            (if (betaRealismPerinealProportion) 1 else 0) +
            (if (betaRealismInferomedialGlutealVolume) 1 else 0) +
            (if (betaRealismDistributedGlutealVolume) 1 else 0) +
            (if (betaEventGesturesEnabled) 1 else 0) +
            (if (betaRealismRelaxedHands) 1 else 0) +
            (if (betaRealismSoftRestingEyes) 1 else 0) +
            (if (betaV4SculptedHair) 1 else 0) +
            (if (betaV4FacialStructure) 1 else 0) +
            (if (betaV4EyesAndEyelids) 1 else 0) +
            (if (betaV4MouthAndJaw) 1 else 0) +
            (if (betaV4ProceduralSkin) 1 else 0) +
            (if (betaV5NaturalHair) 1 else 0) +
            (if (betaV5PortraitFace) 1 else 0) +
            (if (betaClassicFacePolish) 1 else 0) +
            (if (betaV81EyelidAndEyeRealism) 1 else 0) +
            (if (betaV81NoseAndLipMouth) 1 else 0) +
            (if (betaV81FacialContourAndSkin) 1 else 0) +
            (if (betaV82FacialSculptAndNose) 1 else 0) +
            (if (betaV82EyelidEyeIntegration) 1 else 0) +
            (if (betaV82OpenMouthAndSkin) 1 else 0) +
            (if (betaV83AnatomicalFaceSculpt) 1 else 0) +
            (if (betaV84CraniofacialSdf) 1 else 0)
        val activeLifelike2BetaCount =
            (if (betaLife2EyelidTracking) 1 else 0) +
            (if (betaLife2AsymmetricBlinking) 1 else 0) +
            (if (betaLife2GazeAnticipation) 1 else 0) +
            (if (betaLife2SubtleSwallowing) 1 else 0) +
            (if (betaLife2PosturalSettling) 1 else 0) +
            (if (betaLife2BreathFaceCoupling) 1 else 0) +
            (if (betaLife2LivingWarmth) 1 else 0) +
            (if (betaLife2ShowHeartRate) 1 else 0) +
            activeVisualRealismCount
        // The vulva realism switches stay in the Beta Lab with Extra Beta Options off, so they count either way.
        val displayedVulvaBetaCount = if (showExtraBetaOptions) activeVulvaBetaCount else vulvaRealism.enabledCount
        val displayedLifelikeBetaCount = if (showExtraBetaOptions) activeLifelikeBetaCount else 0
        val displayedLifelike2BetaCount = if (showExtraBetaOptions) {
            activeLifelike2BetaCount
        } else {
            if (betaLife2ShowHeartRate) 1 else 0
        }
        val totalActiveBetaCount = if (showExtraBetaOptions) {
            displayedVulvaBetaCount + displayedLifelikeBetaCount +
                displayedLifelike2BetaCount + sessionState.astra.activeCount
        } else {
            (if (betaLife2ShowHeartRate) 1 else 0) + vulvaRealism.enabledCount
        }

        // Floating Hamburger Button anchored top-right over the 3D viewport (48dp touch target)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .size(48.dp)
                .clip(CircleShape)
                .background(Color(0xFF1D1416).copy(alpha = if (showBetaMenu) 0.92f else 0.78f))
                .border(
                    width = 1.dp,
                    color = if (totalActiveBetaCount > 0) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                    } else {
                        Color.White.copy(alpha = 0.22f)
                    },
                    shape = CircleShape
                )
                .clickable {
                    val nextOpen = !showBetaMenu
                    showBetaMenu = nextOpen
                    if (nextOpen) {
                        showMovementsMenu = false
                        showItemsMenu = false
                        showCameraSettings = false
                    }
                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                }
                .testTag("beta_hamburger_button")
                .semantics {
                    contentDescription = if (showBetaMenu) {
                        "Close Beta menu overlay"
                    } else if (totalActiveBetaCount > 0) {
                        "Open Beta menu overlay, $totalActiveBetaCount beta features active"
                    } else {
                        "Open Beta menu overlay"
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (showBetaMenu) Icons.Filled.Close else Icons.Filled.Menu,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
            if (totalActiveBetaCount > 0 && !showBetaMenu) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 5.dp, end = 5.dp)
                        .size(19.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = totalActiveBetaCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }

        // Translucent Compact Floating 3-Tab Beta Panel (v19.0: 60% height, ~30% narrower, higher translucency)
        androidx.compose.animation.AnimatedVisibility(
            visible = showBetaMenu,
            enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.95f),
            exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.96f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 58.dp, end = 8.dp, start = 12.dp, bottom = 8.dp)
        ) {
            val panelScroll = androidx.compose.runtime.key(betaMenuTab) { rememberScrollState() }
            // Lock vertical scroll & fling strictly inside the Beta Lab panel so hitting top or
            // bottom stops cleanly and never scrolls the parent AnatomyScreen LazyColumn.
            val betaPanelScrollBlocker = remember {
                object : NestedScrollConnection {
                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource
                    ): Offset = available

                    override suspend fun onPostFling(
                        consumed: Velocity,
                        available: Velocity
                    ): Velocity = available
                }
            }
            val headerScrollAbsorber = rememberScrollableState { 0f }
            Surface(
                modifier = Modifier
                    .widthIn(max = 222.dp)
                    .heightIn(max = 200.dp)
                    .nestedScroll(betaPanelScrollBlocker)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("beta_floating_panel"),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                border = androidx.compose.foundation.BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                ),
                shadowElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 4.dp)
                ) {
                    // Non-scrolling header + 3-tab strip (absorbs vertical drags so parent page stays still)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .scrollable(
                                state = headerScrollAbsorber,
                                orientation = Orientation.Vertical
                            )
                    ) {
                        // Compact header + quick Reset All (turns toggles OFF while preserving last slider values)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Beta Lab",
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp, lineHeight = 14.sp),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (showExtraBetaOptions && totalActiveBetaCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            sessionState.disableAllBetaToggles()
                                            applyAutoArmCommands(sessionState.eventGestureController.onToggleDisabled())
                                            if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                        }
                                        .testTag("beta_reset_all_button")
                                        .semantics {
                                            contentDescription = "Turn off all active beta toggles"
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.80f))
                                            .padding(horizontal = 7.dp, vertical = 3.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "All off",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }

                        // Tab selector: all experimental tabs live behind Settings -> Show Extra Beta Options
                        if (showExtraBetaOptions) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                BetaMenuTabPill(
                                    label = if (displayedVulvaBetaCount > 0) "Vulva $displayedVulvaBetaCount" else "Vulva",
                                    selected = betaMenuTab == 0,
                                    tag = "beta_tab_vulva",
                                    onClick = { betaMenuTab = 0 },
                                    modifier = Modifier.weight(1f)
                                )
                                BetaMenuTabPill(
                                    label = if (displayedLifelikeBetaCount > 0) "Life $displayedLifelikeBetaCount" else "Life",
                                    selected = betaMenuTab == 1,
                                    tag = "beta_tab_lifelike",
                                    onClick = { betaMenuTab = 1 },
                                    modifier = Modifier.weight(1f)
                                )
                                BetaMenuTabPill(
                                    label = if (displayedLifelike2BetaCount > 0) "Life+ $displayedLifelike2BetaCount" else "Life+",
                                    selected = betaMenuTab == 2,
                                    tag = "beta_tab_lifelike_plus",
                                    onClick = { betaMenuTab = 2 },
                                    modifier = Modifier.weight(1f)
                                )
                                BetaMenuTabPill(
                                    label = "Heads",
                                    selected = betaMenuTab == BETA_TAB_HEADS,
                                    tag = "beta_tab_heads",
                                    onClick = { betaMenuTab = BETA_TAB_HEADS },
                                    modifier = Modifier.weight(1f)
                                )
                                BetaMenuTabPill(
                                    label = "Astra",
                                    selected = betaMenuTab == BETA_TAB_ASTRA,
                                    tag = "beta_tab_astra",
                                    onClick = { betaMenuTab = BETA_TAB_ASTRA },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(panelScroll)
                    ) {
                        if (!showExtraBetaOptions) {
                            VulvaBetaToggleRow(
                                title = stringResource(R.string.beta_lab_show_hr_title),
                                subtitle = stringResource(R.string.beta_lab_show_hr_subtitle),
                                checked = betaLife2ShowHeartRate,
                                tag = "toggle_beta_life2_show_heart_rate",
                                compact = true,
                                onToggle = {
                                    betaLife2ShowHeartRate = !betaLife2ShowHeartRate
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            // The vulva realism switches (on-back exam angle and unified placement among them) and the
                            // head picker are always here; the older experiments stay behind Settings -> Extra Beta Options.
                            VulvaRealismSection(realism = vulvaRealism, onChange = { setVulvaRealism(it) })
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            Text(
                                text = "Heads",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            HeadVariantPicker(
                                selected = headVariantFor(
                                    betaV84CraniofacialSdf,
                                    betaV83AnatomicalFaceSculpt,
                                    betaV84Original,
                                    betaMakeHumanHead,
                                    betaV84RefinedBaseline
                                ),
                                onSelect = { v ->
                                    sessionState.selectHeadVariant(v)
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                },
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            Text(
                                text = stringResource(R.string.beta_lab_extra_options_hint),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                    .testTag("beta_extra_options_hint")
                            )
                        } else if (betaMenuTab == BETA_TAB_ASTRA) {
                            AstraBetaPanel(sessionState.astra) {
                                sessionState.astra = it
                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                            }
                        } else if (betaMenuTab == BETA_TAB_HEADS) {
                            HeadVariantPicker(
                                selected = headVariantFor(
                                    betaV84CraniofacialSdf,
                                    betaV83AnatomicalFaceSculpt,
                                    betaV84Original,
                                    betaMakeHumanHead,
                                    betaV84RefinedBaseline
                                ),
                                onSelect = { v ->
                                    sessionState.selectHeadVariant(v)
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                },
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        } else if (betaMenuTab == 0) {
                            VulvaRealismSection(realism = vulvaRealism, onChange = { setVulvaRealism(it) })
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            Text(
                                text = "v38.0 tuned defaults (toggles preserve last slider value)",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            VulvaBetaToggleRow(
                                title = "1. Organic tissue continuity",
                                subtitle = "Softens labial cushion slopes, commissure bridges & sulcus transitions",
                                checked = betaV3OrganicContinuity,
                                tag = "toggle_beta_v3_organic_continuity",
                                compact = true,
                                onToggle = {
                                    betaV3OrganicContinuity = !betaV3OrganicContinuity
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            AnimatedVisibility(visible = betaV3OrganicContinuity) {
                                BetaStrengthSliderRow(
                                    label = "Continuity strength (3×)",
                                    value = betaV3ContinuityStrength,
                                    tag = "slider_beta_v3_continuity_strength",
                                    onValueChange = { betaV3ContinuityStrength = it }
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "2. Soft spatial pigmentation",
                                subtitle = "Organically varies mucocutaneous edges & subtle vascular/melanin tones",
                                checked = betaV3SoftPigmentation,
                                tag = "toggle_beta_v3_soft_pigmentation",
                                compact = true,
                                onToggle = {
                                    betaV3SoftPigmentation = !betaV3SoftPigmentation
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            AnimatedVisibility(visible = betaV3SoftPigmentation) {
                                BetaStrengthSliderRow(
                                    label = "Pigmentation blend (3×)",
                                    value = betaV3PigmentStrength,
                                    tag = "slider_beta_v3_pigment_strength",
                                    onValueChange = { betaV3PigmentStrength = it }
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "3. Subtle anatomical asymmetry",
                                subtitle = "Natural bilateral fullness, lobe contour & fold variation",
                                checked = betaV3AnatomicalAsymmetry,
                                tag = "toggle_beta_v3_anatomical_asymmetry",
                                compact = true,
                                onToggle = {
                                    betaV3AnatomicalAsymmetry = !betaV3AnatomicalAsymmetry
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            AnimatedVisibility(visible = betaV3AnatomicalAsymmetry) {
                                BetaStrengthSliderRow(
                                    label = "Asymmetry strength (3×)",
                                    value = betaV3AsymmetryStrength,
                                    tag = "slider_beta_v3_asymmetry_strength",
                                    onValueChange = { betaV3AsymmetryStrength = it }
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "4. Regional curvature & material",
                                subtitle = "Differentiates outer skin grain, transitional satin, moist mucosa & glans",
                                checked = betaV3RegionalSurfaceDetail,
                                tag = "toggle_beta_v3_regional_surface",
                                compact = true,
                                onToggle = {
                                    betaV3RegionalSurfaceDetail = !betaV3RegionalSurfaceDetail
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            AnimatedVisibility(visible = betaV3RegionalSurfaceDetail) {
                                BetaStrengthSliderRow(
                                    label = "Surface detail (3×)",
                                    value = betaV3SurfaceStrength,
                                    tag = "slider_beta_v3_surface_strength",
                                    onValueChange = { betaV3SurfaceStrength = it }
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "5. Labial-vestibule color blend",
                                subtitle = "Smoothly melts the inner labial base into the vulvar vestibule color & tone",
                                checked = betaV3LabialVestibuleBlend,
                                tag = "toggle_beta_v3_labial_vestibule_blend",
                                compact = true,
                                onToggle = {
                                    betaV3LabialVestibuleBlend = !betaV3LabialVestibuleBlend
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            AnimatedVisibility(visible = betaV3LabialVestibuleBlend) {
                                BetaStrengthSliderRow(
                                    label = "Base blend strength",
                                    value = betaV3LabialBlendStrength,
                                    tag = "slider_beta_v3_labial_blend_strength",
                                    onValueChange = { betaV3LabialBlendStrength = it }
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "6. Intricate labial folds & border",
                                subtitle = "Wavy asymmetric border with tangled inner folds, varied wetness & rosy tint",
                                checked = betaV3IntricateLabiaFolds,
                                tag = "toggle_beta_v3_intricate_labia_folds",
                                compact = true,
                                onToggle = {
                                    betaV3IntricateLabiaFolds = !betaV3IntricateLabiaFolds
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            AnimatedVisibility(visible = betaV3IntricateLabiaFolds) {
                                BetaStrengthSliderRow(
                                    label = "Folds & border strength",
                                    value = betaV3LabiaFoldsStrength,
                                    tag = "slider_beta_v3_labia_folds_strength",
                                    onValueChange = { betaV3LabiaFoldsStrength = it }
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "7. Vestibule-labial patch alignment",
                                subtitle = "Aligns underlying mucosal patch to inner labia to remove pale skin bands",
                                checked = betaV3MedialRootContinuity,
                                tag = "toggle_beta_v3_medial_root_continuity",
                                compact = true,
                                onToggle = {
                                    betaV3MedialRootContinuity = !betaV3MedialRootContinuity
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            AnimatedVisibility(visible = betaV3MedialRootContinuity) {
                                BetaStrengthSliderRow(
                                    label = "Patch alignment strength",
                                    value = betaV3MedialRootStrength,
                                    tag = "slider_beta_v3_medial_root_strength",
                                    onValueChange = { betaV3MedialRootStrength = it }
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Vulva elastic resistance",
                                subtitle = "Firms labial pull resistance & lowers max spread up to 69%",
                                checked = betaVulvaElasticityEnabled,
                                tag = "toggle_beta_vulva_elasticity",
                                compact = true,
                                onToggle = {
                                    betaVulvaElasticityEnabled = !betaVulvaElasticityEnabled
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            AnimatedVisibility(visible = betaVulvaElasticityEnabled) {
                                val elasticPct = (betaVulvaElasticity.coerceIn(0f, VULVA_ELASTIC_MAX_RESISTANCE) * 100f).roundToInt()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 8.dp, end = 8.dp, bottom = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(0.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Resistance (max 60%)",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "+$elasticPct%",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Slider(
                                        value = betaVulvaElasticity.coerceIn(0f, VULVA_ELASTIC_MAX_RESISTANCE),
                                        onValueChange = { betaVulvaElasticity = it },
                                        valueRange = 0f..VULVA_ELASTIC_MAX_RESISTANCE,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("slider_beta_vulva_elasticity")
                                            .semantics {
                                                contentDescription = "Vulva elastic resistance, $elasticPct percent"
                                            }
                                    )
                                }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Breast size boost",
                                subtitle = "Boosts breast size up to +50% except the most petite setting",
                                checked = betaBreastSizeBoostEnabled,
                                tag = "toggle_beta_breast_size_boost",
                                compact = true,
                                onToggle = {
                                    betaBreastSizeBoostEnabled = !betaBreastSizeBoostEnabled
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            AnimatedVisibility(visible = betaBreastSizeBoostEnabled) {
                                val boostPct = (betaBreastSizeBoost.coerceIn(0f, 0.50f) * 100f).roundToInt()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 8.dp, end = 8.dp, bottom = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(0.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Boost amount (max 50%)",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "+$boostPct%",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Slider(
                                        value = betaBreastSizeBoost.coerceIn(0f, 0.50f),
                                        onValueChange = { betaBreastSizeBoost = it },
                                        valueRange = 0f..0.50f,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("slider_beta_breast_size_boost")
                                            .semantics {
                                                contentDescription = "Breast size boost, $boostPct percent"
                                            }
                                    )
                                }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            Text(
                                text = "v28.0 Vulva Beta",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            VulvaBetaToggleRow(
                                title = "8. Hood–mons skin blend",
                                subtitle = "Softly harmonizes dorsal clitoral hood pigmentation into surrounding mons pubis skin",
                                checked = betaV3HoodMonsBlend,
                                tag = "toggle_beta_v3_hood_mons_blend",
                                compact = true,
                                onToggle = {
                                    betaV3HoodMonsBlend = !betaV3HoodMonsBlend
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            AnimatedVisibility(visible = betaV3HoodMonsBlend) {
                                BetaStrengthSliderRow(
                                    label = "Hood–mons blend strength",
                                    value = betaV3HoodMonsStrength,
                                    tag = "slider_beta_v3_hood_mons_strength",
                                    onValueChange = { betaV3HoodMonsStrength = it }
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "9. Upper hood–mons color blend",
                                subtitle = "Blends the triangular upper hood patch & shoulders into adjacent mons skin while preserving the glans",
                                checked = betaV3HoodMonsUpperBlend,
                                tag = "toggle_beta_v3_hood_mons_upper_blend",
                                compact = true,
                                onToggle = {
                                    betaV3HoodMonsUpperBlend = !betaV3HoodMonsUpperBlend
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            AnimatedVisibility(visible = betaV3HoodMonsUpperBlend) {
                                BetaStrengthSliderRow(
                                    label = "Upper hood–mons blend strength",
                                    value = betaV3HoodMonsUpperStrength,
                                    tag = "slider_beta_v3_hood_mons_upper_strength",
                                    onValueChange = { betaV3HoodMonsUpperStrength = it }
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            Text(
                                text = "v35.0 Vulva Surface, Contour & Wetness",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            BetaStrengthSliderRow(
                                label = "Inner tissue sheen",
                                value = betaV3InnerTissueSheenStrength,
                                tag = "slider_beta_v3_inner_tissue_sheen",
                                onValueChange = { betaV3InnerTissueSheenStrength = it }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            BetaStrengthSliderRow(
                                label = "Rounder vaginal opening",
                                value = betaV3IntroitusRoundness,
                                tag = "slider_beta_v3_introitus_roundness",
                                onValueChange = { betaV3IntroitusRoundness = it }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            BetaStrengthSliderRow(
                                label = "Peak wetness intensity",
                                value = betaV3PeakWetnessIntensity,
                                tag = "slider_beta_v3_peak_wetness_intensity",
                                onValueChange = { betaV3PeakWetnessIntensity = it }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Mucosal pinkness",
                                subtitle = "Shifts inner labia & vestibule slightly away from dark reddish-brown toward soft rosy pink while keeping outer skin natural",
                                checked = betaV3MucosalPinkness,
                                tag = "toggle_beta_v3_mucosal_pinkness",
                                compact = true,
                                onToggle = {
                                    betaV3MucosalPinkness = !betaV3MucosalPinkness
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            AnimatedVisibility(visible = betaV3MucosalPinkness) {
                                BetaStrengthSliderRow(
                                    label = "Mucosal pinkness strength",
                                    value = betaV3MucosalPinknessStrength,
                                    tag = "slider_beta_v3_mucosal_pinkness",
                                    onValueChange = { betaV3MucosalPinknessStrength = it }
                                )
                            }
                        } else if (betaMenuTab == 1) {
                            Text(
                                text = "Subtle, irregular micro-behaviors (ON by default)",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            VulvaBetaToggleRow(
                                title = "Eye microsaccades",
                                subtitle = "Tiny irregular eye movements and occasional soft gaze shifts",
                                checked = betaLifeEyeMicrosaccades,
                                tag = "toggle_beta_life_eye_microsaccades",
                                compact = true,
                                onToggle = {
                                    betaLifeEyeMicrosaccades = !betaLifeEyeMicrosaccades
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Occasional double blinking",
                                subtitle = "Irregular blink rhythm with asymmetric double-blinks and soft flutters",
                                checked = betaLifeDoubleBlinking,
                                tag = "toggle_beta_life_double_blinking",
                                compact = true,
                                onToggle = {
                                    betaLifeDoubleBlinking = !betaLifeDoubleBlinking
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Gentle head repositioning",
                                subtitle = "Infrequent, unhurried pillow head shifts and subtle tilt",
                                checked = betaLifeHeadRepositioning,
                                tag = "toggle_beta_life_head_repositioning",
                                compact = true,
                                onToggle = {
                                    betaLifeHeadRepositioning = !betaLifeHeadRepositioning
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Deeper breaths & sighs",
                                subtitle = "Irregular breath variation with occasional slower deep inhales and sighs",
                                checked = betaLifeDeepBreathsSighs,
                                tag = "toggle_beta_life_deep_breaths_sighs",
                                compact = true,
                                onToggle = {
                                    betaLifeDeepBreathsSighs = !betaLifeDeepBreathsSighs
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Subtle shoulder relaxation",
                                subtitle = "Occasional gentle, slightly asymmetric shoulder drop and softening",
                                checked = betaLifeShoulderRelaxation,
                                tag = "toggle_beta_life_shoulder_relaxation",
                                compact = true,
                                onToggle = {
                                    betaLifeShoulderRelaxation = !betaLifeShoulderRelaxation
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Subtle facial expressions",
                                subtitle = "Quiet micro-smile warmth, gentle brow softening, and relaxed lip ease",
                                checked = betaLifeFacialExpressions,
                                tag = "toggle_beta_life_facial_expressions",
                                compact = true,
                                onToggle = {
                                    betaLifeFacialExpressions = !betaLifeFacialExpressions
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                        } else {
                            Text(
                                text = "Next-gen realism (all ON by default except Heart Rate HUD & Upper-thigh hip pivot)",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            VulvaBetaToggleRow(
                                title = "Eyelid tracking",
                                subtitle = "Subtle upper eyelid follow accompanying vertical gaze shifts",
                                checked = betaLife2EyelidTracking,
                                tag = "toggle_beta_life2_eyelid_tracking",
                                compact = true,
                                onToggle = {
                                    betaLife2EyelidTracking = !betaLife2EyelidTracking
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Asymmetric blinking",
                                subtitle = "Slight natural timing difference (8–19ms) between left and right eyelids",
                                checked = betaLife2AsymmetricBlinking,
                                tag = "toggle_beta_life2_asymmetric_blinking",
                                compact = true,
                                onToggle = {
                                    betaLife2AsymmetricBlinking = !betaLife2AsymmetricBlinking
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Gaze anticipation",
                                subtitle = "Eyes glance toward a new fixation point shortly before the head follows",
                                checked = betaLife2GazeAnticipation,
                                tag = "toggle_beta_life2_gaze_anticipation",
                                compact = true,
                                onToggle = {
                                    betaLife2GazeAnticipation = !betaLife2GazeAnticipation
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Subtle swallowing",
                                subtitle = "Occasional gentle throat and submental jaw swallow wave",
                                checked = betaLife2SubtleSwallowing,
                                tag = "toggle_beta_life2_subtle_swallowing",
                                compact = true,
                                onToggle = {
                                    betaLife2SubtleSwallowing = !betaLife2SubtleSwallowing
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Postural settling",
                                subtitle = "Small, coordinated cushion, shoulder & head ease after larger movements",
                                checked = betaLife2PosturalSettling,
                                tag = "toggle_beta_life2_postural_settling",
                                compact = true,
                                onToggle = {
                                    betaLife2PosturalSettling = !betaLife2PosturalSettling
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Breath-linked face softness",
                                subtitle = "Whisper-soft nostril flare and relaxed lip ease synced to breathing",
                                checked = betaLife2BreathFaceCoupling,
                                tag = "toggle_beta_life2_breath_face_coupling",
                                compact = true,
                                onToggle = {
                                    betaLife2BreathFaceCoupling = !betaLife2BreathFaceCoupling
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Subtle capillary warmth",
                                subtitle = "Natural living rosy warmth across cheeks & upper chest responding gently to touch",
                                checked = betaLife2LivingWarmth,
                                tag = "toggle_beta_life2_living_warmth",
                                compact = true,
                                onToggle = {
                                    betaLife2LivingWarmth = !betaLife2LivingWarmth
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            Text(
                                text = "Visual realism (v27–v30 Beta)",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            VulvaBetaToggleRow(
                                title = "Layered hair & Kajiya-Kay",
                                subtitle = "62 head-locked multi-tier locks, natural scalp part, soft sheen & flyaways",
                                checked = betaRealismLayeredHair,
                                tag = "toggle_beta_realism_layered_hair",
                                compact = true,
                                onToggle = {
                                    betaRealismLayeredHair = !betaRealismLayeredHair
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "3D lashes & iris depth",
                                subtitle = "Curved blink-synced 3D eyelashes, wet tear-line meniscus & refracted iris glow",
                                checked = betaRealismEyesAndLashes,
                                tag = "toggle_beta_realism_eyes_lashes",
                                compact = true,
                                onToggle = {
                                    betaRealismEyesAndLashes = !betaRealismEyesAndLashes
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Cushion contact shadows",
                                subtitle = "Pose-aware soft grounding shadows & linen tension ripples under weight",
                                checked = betaRealismContactShadows,
                                tag = "toggle_beta_realism_contact_shadows",
                                compact = true,
                                onToggle = {
                                    betaRealismContactShadows = !betaRealismContactShadows
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Dynamic creases & landmarks",
                                subtitle = "Leg-locked hip creases & kneecaps, turn-linked neck tendons & clavicles",
                                checked = betaRealismDynamicCreases,
                                tag = "toggle_beta_realism_dynamic_creases",
                                compact = true,
                                onToggle = {
                                    betaRealismDynamicCreases = !betaRealismDynamicCreases
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            AnimatedVisibility(visible = betaRealismDynamicCreases) {
                                BetaStrengthSliderRow(
                                    label = "Crease intensity",
                                    value = betaRealismDynamicCreasesStrength,
                                    tag = "slider_beta_realism_dynamic_creases_strength",
                                    onValueChange = { betaRealismDynamicCreasesStrength = it }
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Lip, brow & freckle detail",
                                subtitle = "Head-locked subtle organic lip texture, soft feathered brows & delicate freckles",
                                checked = betaRealismFacialMicro,
                                tag = "toggle_beta_realism_facial_micro",
                                compact = true,
                                onToggle = {
                                    betaRealismFacialMicro = !betaRealismFacialMicro
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Areola, nail & dermal detail",
                                subtitle = "Subtle areolar relief, whisper-soft sub-dermal veins & ribbed lunula nails",
                                checked = betaRealismSurfaceMicro,
                                tag = "toggle_beta_realism_surface_micro",
                                compact = true,
                                onToggle = {
                                    betaRealismSurfaceMicro = !betaRealismSurfaceMicro
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Hip-anchored thigh swing",
                                subtitle = "Length-preserving 2-bone leg IK with planted heels, opposite-thigh soft-tissue contact & synced toes",
                                checked = betaRealismHipThighSwing,
                                tag = "toggle_beta_realism_hip_thigh_swing",
                                compact = true,
                                onToggle = {
                                    betaRealismHipThighSwing = !betaRealismHipThighSwing
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Full front-thigh hip mobility",
                                subtitle = "Moves the full upper & inner thigh from the hip while keeping the vulva & perineum anchored",
                                checked = betaRealismFullFrontThigh,
                                tag = "toggle_beta_realism_full_front_thigh",
                                compact = true,
                                onToggle = {
                                    betaRealismFullFrontThigh = !betaRealismFullFrontThigh
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Proximal medial thigh volume",
                                subtitle = "Restores localized upper-inner adductor fullness & smooths the adduction contour",
                                checked = betaRealismProximalMedialThighVolume,
                                tag = "toggle_beta_realism_proximal_medial_thigh_volume",
                                compact = true,
                                onToggle = {
                                    betaRealismProximalMedialThighVolume = !betaRealismProximalMedialThighVolume
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            AnimatedVisibility(visible = betaRealismProximalMedialThighVolume) {
                                Column {
                                    BetaStrengthSliderRow(
                                        label = "Volume strength",
                                        value = betaRealismProximalMedialThighVolumeStrength,
                                        tag = "slider_beta_realism_proximal_medial_thigh_volume_strength",
                                        onValueChange = { betaRealismProximalMedialThighVolumeStrength = it }
                                    )
                                    BetaStrengthSliderRow(
                                        label = "Superior correction reach",
                                        value = betaRealismProximalMedialSuperiorReach,
                                        tag = "slider_beta_realism_proximal_medial_superior_reach",
                                        onValueChange = { betaRealismProximalMedialSuperiorReach = it }
                                    )
                                    BetaStrengthSliderRow(
                                        label = "Proximal femoral influence",
                                        value = betaRealismProximalMedialFemoralInfluence,
                                        tag = "slider_beta_realism_proximal_medial_femoral_influence",
                                        onValueChange = { betaRealismProximalMedialFemoralInfluence = it }
                                    )
                                }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "SDF thigh-pelvis ownership",
                                subtitle = "Uses 3D SDF thigh-vs-pelvis geometry so upper-inner thigh roots follow the femur naturally without pinching",
                                checked = betaRealismSdfThighOwnership,
                                tag = "toggle_beta_realism_sdf_thigh_ownership_full",
                                compact = true,
                                onToggle = {
                                    betaRealismSdfThighOwnership = !betaRealismSdfThighOwnership
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Anatomical thigh-pelvis ring",
                                subtitle = "Smooth continuous 3D SDF ring around the upper thigh root with stationary pelvic core (off = v57)",
                                checked = betaRealismCleanSdfThighRing,
                                tag = "toggle_beta_realism_clean_sdf_thigh_ring_full",
                                compact = true,
                                onToggle = {
                                    betaRealismCleanSdfThighRing = !betaRealismCleanSdfThighRing
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Gluteal-femoral structural continuity",
                                subtitle = "Couples posterior buttocks continuously into upper thighs during extension & closes cheeks over anus when legs close (off = v58)",
                                checked = betaRealismGlutealFemoralContinuity,
                                tag = "toggle_beta_realism_gluteal_femoral_continuity_full",
                                compact = true,
                                onToggle = {
                                    betaRealismGlutealFemoralContinuity = !betaRealismGlutealFemoralContinuity
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Inferomedial gluteal coupling",
                                subtitle = "Couples perianal & lower-inner buttock skin smoothly with thigh flexion, extension, abduction & adduction while anchoring vulva and anus (off = v60)",
                                checked = betaRealismInferomedialGlutealCoupling,
                                tag = "toggle_beta_realism_inferomedial_gluteal_coupling_full",
                                compact = true,
                                onToggle = {
                                    betaRealismInferomedialGlutealCoupling = !betaRealismInferomedialGlutealCoupling
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Pelvic-thigh seam & root continuity",
                                subtitle = "Unconditionally locks outer patch seam, shifts medial thigh-root contour superiorly & eliminates inferior gluteal pincers (off = v61)",
                                checked = betaRealismPelvicSeamContinuity,
                                tag = "toggle_beta_realism_pelvic_seam_continuity_full",
                                compact = true,
                                onToggle = {
                                    betaRealismPelvicSeamContinuity = !betaRealismPelvicSeamContinuity
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Inferior gluteal & pelvic seam reconciliation",
                                subtitle = "Fills inferomedial buttock-to-thigh transition, smooths sub-anal cleft & reconciles bilateral ownership and patch overlap (off = v62)",
                                checked = betaRealismInferiorGlutealReconcile,
                                tag = "toggle_beta_realism_inferior_gluteal_reconcile_full",
                                compact = true,
                                onToggle = {
                                    betaRealismInferiorGlutealReconcile = !betaRealismInferiorGlutealReconcile
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Core mask smoothing & gluteal curve",
                                subtitle = "C2-smoothed pelvic core mask boundary & refined lower inner buttock-to-thigh curvature (off = v63)",
                                checked = betaRealismCoreMaskSmoothAndGluteCurve,
                                tag = "toggle_beta_realism_core_mask_smooth_glute_curve_full",
                                compact = true,
                                onToggle = {
                                    betaRealismCoreMaskSmoothAndGluteCurve = !betaRealismCoreMaskSmoothAndGluteCurve
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Knee extension deformation repair",
                                subtitle = "Smooth anti-compression knee transition, patellar glide & extended knee normal continuity",
                                checked = betaRealismKneeDeformationCorrection,
                                tag = "toggle_beta_realism_knee_deformation_correction_full",
                                compact = true,
                                onToggle = {
                                    betaRealismKneeDeformationCorrection = !betaRealismKneeDeformationCorrection
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Joint volume preservation",
                                subtitle = "Localized pose-driven anti-collapse support across hip, knee, shoulder & elbow joints",
                                checked = betaRealismJointVolumePreservation,
                                tag = "toggle_beta_realism_joint_volume_preservation_full",
                                compact = true,
                                onToggle = {
                                    betaRealismJointVolumePreservation = !betaRealismJointVolumePreservation
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Perineal proportion refinement",
                                subtitle = "Modestly shifts anal landmark anteriorly for more natural introitus-to-anus spacing",
                                checked = betaRealismPerinealProportion,
                                tag = "toggle_beta_realism_perineal_proportion_full",
                                compact = true,
                                onToggle = {
                                    betaRealismPerinealProportion = !betaRealismPerinealProportion
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Inferomedial gluteal volume refinement",
                                subtitle = "Restores natural lower-inner buttock projection, cleft walls & dynamic leg-closure continuity (off/0% = v64)",
                                checked = betaRealismInferomedialGlutealVolume,
                                tag = "toggle_beta_realism_inferomedial_gluteal_volume_full",
                                compact = true,
                                onToggle = {
                                    betaRealismInferomedialGlutealVolume = !betaRealismInferomedialGlutealVolume
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            AnimatedVisibility(visible = betaRealismInferomedialGlutealVolume) {
                                Column {
                                    BetaStrengthSliderRow(
                                        label = "Volume refinement intensity",
                                        value = betaRealismInferomedialGlutealVolumeStrength,
                                        tag = "slider_beta_realism_inferomedial_gluteal_volume_strength_full",
                                        onValueChange = { betaRealismInferomedialGlutealVolumeStrength = it }
                                    )
                                    VulvaBetaToggleRow(
                                        title = "Distributed gluteal volume refinement",
                                        subtitle = "Replaces localized ridge with broad curved C2 cheek-to-thigh volume & extended-leg contour (off = v65)",
                                        checked = betaRealismDistributedGlutealVolume,
                                        tag = "toggle_beta_realism_distributed_gluteal_volume_full",
                                        compact = true,
                                        onToggle = {
                                            betaRealismDistributedGlutealVolume = !betaRealismDistributedGlutealVolume
                                            if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                        }
                                    )
                                }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Mesh & skinning diagnostics",
                                subtitle = "12-mode surface overlay, wireframe, open boundaries & 6-stage deformation isolation",
                                checked = betaDiagThighWeightHeatmap,
                                tag = "toggle_beta_diag_thigh_weight_heatmap_full",
                                compact = true,
                                onToggle = {
                                    betaDiagThighWeightHeatmap = !betaDiagThighWeightHeatmap
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            AnimatedVisibility(visible = betaDiagThighWeightHeatmap) {
                                BetaDiagHeatmapModeSelector(
                                    selectedMode = betaDiagThighWeightMode,
                                    wireframeEnabled = betaDiagWireframe,
                                    selectedStage = betaDiagDeformStage,
                                    tagPrefix = "diag_mode_full",
                                    onSelect = { mode ->
                                        betaDiagThighWeightMode = mode
                                        if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                    },
                                    onToggleWireframe = {
                                        betaDiagWireframe = !betaDiagWireframe
                                        if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                    },
                                    onSelectStage = { stage ->
                                        betaDiagDeformStage = stage
                                        if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                    }
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Relaxed held hands",
                                subtitle = "Gentler cascade curl on free fingers and softer palm knuckle outline during spread hold",
                                checked = betaRealismRelaxedHands,
                                tag = "toggle_beta_realism_relaxed_hands",
                                compact = true,
                                onToggle = {
                                    betaRealismRelaxedHands = !betaRealismRelaxedHands
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Soft resting eyelids",
                                subtitle = "Subtle extra neutral upper-lid overlap over the iris with locked upper eyelashes",
                                checked = betaRealismSoftRestingEyes,
                                tag = "toggle_beta_realism_soft_resting_eyes",
                                compact = true,
                                onToggle = {
                                    betaRealismSoftRestingEyes = !betaRealismSoftRestingEyes
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            Text(
                                text = "Classic Blossom HD Face Polish (v80)",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            VulvaBetaToggleRow(
                                title = "Classic Blossom HD face polish",
                                subtitle = "Preserves Blossom's original head & look with softer nose, plush lips, HD eyes, silky brows & clean forehead",
                                checked = betaClassicFacePolish,
                                tag = "toggle_beta_classic_face_polish",
                                compact = true,
                                onToggle = {
                                    betaClassicFacePolish = !betaClassicFacePolish
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            Text(
                                text = "Facial Realism Refinements (v81)",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            VulvaBetaToggleRow(
                                title = "Anatomical eyelids & natural eyes",
                                subtitle = "Smooth globe-hugging eyelids, natural iris depth, crisp corneal reflections & soft sclera shading",
                                checked = betaV81EyelidAndEyeRealism,
                                tag = "toggle_beta_v81_eyelid_eye",
                                compact = true,
                                onToggle = {
                                    betaV81EyelidAndEyeRealism = !betaV81EyelidAndEyeRealism
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Refined nose, lips & open mouth",
                                subtitle = "Softer nose tip & nostrils, full pigmented open-mouth lips, and anchored 3D teeth, gums & tongue",
                                checked = betaV81NoseAndLipMouth,
                                tag = "toggle_beta_v81_nose_lip_mouth",
                                compact = true,
                                onToggle = {
                                    betaV81NoseAndLipMouth = !betaV81NoseAndLipMouth
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Facial structure, jaw-neck & skin detail",
                                subtitle = "Subtle cheekbone & orbital contours, cleaner side-profile jaw-neck line & fine natural skin texture",
                                checked = betaV81FacialContourAndSkin,
                                tag = "toggle_beta_v81_facial_contour_skin",
                                compact = true,
                                onToggle = {
                                    betaV81FacialContourAndSkin = !betaV81FacialContourAndSkin
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            Text(
                                text = "Adult Facial Realism Polish (v82)",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            VulvaBetaToggleRow(
                                title = "Refined face contour, jawline & nose",
                                subtitle = "Heart-oval cheek & jaw profile, clean neck transition, smooth nasal bridge, rounded tip & sculpted nostrils",
                                checked = betaV82FacialSculptAndNose,
                                tag = "toggle_beta_v82_facial_sculpt_nose",
                                compact = true,
                                onToggle = {
                                    betaV82FacialSculptAndNose = !betaV82FacialSculptAndNose
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Seamless eyelids, brows & natural eyes",
                                subtitle = "Flush eyelid seams with subtle inner corners, finer arched lashes, fuller brows & natural sapphire iris depth",
                                checked = betaV82EyelidEyeIntegration,
                                tag = "toggle_beta_v82_eyelid_eye_integration",
                                compact = true,
                                onToggle = {
                                    betaV82EyelidEyeIntegration = !betaV82EyelidEyeIntegration
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Natural open mouth, teeth & skin realism",
                                subtitle = "Connected lower lip & chin during speech, seated upper teeth & moist pink tongue, plus balanced skin tone",
                                checked = betaV82OpenMouthAndSkin,
                                tag = "toggle_beta_v82_open_mouth_skin",
                                compact = true,
                                onToggle = {
                                    betaV82OpenMouthAndSkin = !betaV82OpenMouthAndSkin
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            Text(
                                text = "Portrait Face & Layered Bob (v76 Beta)",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            VulvaBetaToggleRow(
                                title = "Natural layered bob & fringe",
                                subtitle = "Continuous wavy layered bob with airy wispy bangs (off = previous v4 hair)",
                                checked = betaV5NaturalHair,
                                tag = "toggle_beta_v5_natural_hair",
                                compact = true,
                                onToggle = {
                                    betaV5NaturalHair = !betaV5NaturalHair
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Refined portrait face & oval mouth",
                                subtitle = "Heart-oval profile, smooth eyelids, feathered brows & natural oval mouth (off = previous v4 face)",
                                checked = betaV5PortraitFace,
                                tag = "toggle_beta_v5_portrait_face",
                                compact = true,
                                onToggle = {
                                    betaV5PortraitFace = !betaV5PortraitFace
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            Text(
                                text = "Face & Hair Overhaul (v75 Beta)",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            VulvaBetaToggleRow(
                                title = "Sculpted volumetric hair",
                                subtitle = "3D curved layered clumps with root lift, clean hairline, coherent flow & soft feathered ends",
                                checked = betaV4SculptedHair,
                                tag = "toggle_beta_v4_sculpted_hair",
                                compact = true,
                                onToggle = {
                                    betaV4SculptedHair = !betaV4SculptedHair
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Refined facial structure & nose",
                                subtitle = "Softer rounder nasal tip & wings, smoother cheek transition, gentler philtrum & jawline",
                                checked = betaV4FacialStructure,
                                tag = "toggle_beta_v4_facial_structure",
                                compact = true,
                                onToggle = {
                                    betaV4FacialStructure = !betaV4FacialStructure
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Refined eyes & eyelids",
                                subtitle = "3D eyelid rims, seated eyeballs, anchored lashes, natural iris & softbox reflections",
                                checked = betaV4EyesAndEyelids,
                                tag = "toggle_beta_v4_eyes_eyelids",
                                compact = true,
                                onToggle = {
                                    betaV4EyesAndEyelids = !betaV4EyesAndEyelids
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "3D mouth, teeth & jaw",
                                subtitle = "Sculpted 3D lips, recessed teeth & moist tongue interior with hinged jaw opening",
                                checked = betaV4MouthAndJaw,
                                tag = "toggle_beta_v4_mouth_jaw",
                                compact = true,
                                onToggle = {
                                    betaV4MouthAndJaw = !betaV4MouthAndJaw
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Procedural skin pores & roughness",
                                subtitle = "Multi-scale facial pores, subtle lip creases & regional satin vs velvety-matte skin",
                                checked = betaV4ProceduralSkin,
                                tag = "toggle_beta_v4_procedural_skin",
                                compact = true,
                                onToggle = {
                                    betaV4ProceduralSkin = !betaV4ProceduralSkin
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Show heart rate (BPM)",
                                subtitle = "Displays Blossom's live stimulation-linked heart rate in the top-left corner",
                                checked = betaLife2ShowHeartRate,
                                tag = "toggle_beta_life2_show_heart_rate",
                                compact = true,
                                onToggle = {
                                    betaLife2ShowHeartRate = !betaLife2ShowHeartRate
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            VulvaBetaToggleRow(
                                title = "Event gestures",
                                subtitle = "Optional automatic hand gestures during the 136 BPM sequence (respects your posed arms)",
                                checked = betaEventGesturesEnabled,
                                tag = "toggle_beta_event_gestures",
                                compact = true,
                                onToggle = {
                                    val next = !betaEventGesturesEnabled
                                    betaEventGesturesEnabled = next
                                    if (!next) {
                                        applyAutoArmCommands(sessionState.eventGestureController.onToggleDisabled())
                                    }
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )
                            BetaLabGesturePreviewSection(
                                selectedRoutine = selectedGesturePreviewRoutine,
                                isPreviewActive = gesturePreviewActive,
                                canReplay = sessionState.eventGestureController.lastPreviewSpec?.routine == selectedGesturePreviewRoutine,
                                statusText = gesturePreviewStatusText,
                                isRealEventActive = peakPreEventActive || peakEpisodeActive || peakPostCooldownActive,
                                onSelectRoutine = { routine ->
                                    selectedGesturePreviewRoutine = routine
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                },
                                onPreview = {
                                    val nowMs = System.currentTimeMillis()
                                    val out = sessionState.eventGestureController.startPreview(
                                        routine = selectedGesturePreviewRoutine,
                                        leftCurrentPose = leftArmPose,
                                        rightCurrentPose = rightArmPose,
                                        twoHandSpreadActive = blossomSpreadPoseActive,
                                        nowMs = nowMs
                                    )
                                    applyAutoArmCommands(out)
                                    gesturePreviewActive = sessionState.eventGestureController.isPreviewActive
                                    gesturePreviewStatusText = sessionState.eventGestureController.previewStatusLabel(nowMs)
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                },
                                onReplay = {
                                    val nowMs = System.currentTimeMillis()
                                    val out = sessionState.eventGestureController.replayPreview(
                                        fallbackRoutine = selectedGesturePreviewRoutine,
                                        leftCurrentPose = leftArmPose,
                                        rightCurrentPose = rightArmPose,
                                        twoHandSpreadActive = blossomSpreadPoseActive,
                                        nowMs = nowMs
                                    )
                                    applyAutoArmCommands(out)
                                    gesturePreviewActive = sessionState.eventGestureController.isPreviewActive
                                    gesturePreviewStatusText = sessionState.eventGestureController.previewStatusLabel(nowMs)
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                },
                                onStop = {
                                    applyAutoArmCommands(sessionState.eventGestureController.stopPreview())
                                    gesturePreviewActive = false
                                    gesturePreviewStatusText = ""
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val viewportSizeModifier = if (maxViewportHeight != Dp.Unspecified) {
            Modifier
                .fillMaxWidth()
                .height(maxViewportHeight)
        } else {
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.86f)
        }
        Surface(
            modifier = viewportSizeModifier
                .testTag("interactive_vulva_3d_canvas"),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF1C1616),
            tonalElevation = 2.dp,
            shadowElevation = 3.dp
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
            ) {
                val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val aspect = widthPx / heightPx
                val currentWidthDp = maxWidth.value
                SideEffect {
                    if (abs(viewportAspect - aspect) > 0.008f) viewportAspect = aspect
                    if (abs(viewportWidthDp - currentWidthDp) > 1.5f) viewportWidthDp = currentWidthDp
                }

                BlossomGlViewportSync(
                    sessionState = sessionState,
                    animatables = viewportAnimatables,
                    tone = tone,
                    hairStyle = hairStyle,
                    eyeColor = eyeColor,
                    hapticsEngine = hapticsEngine,
                    persistAnimatablesToSession = ::persistAnimatablesToSession,
                    onGlError = { glUnavailable = true },
                    modifier = Modifier.fillMaxSize()
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics {
                            contentDescription = if (latestPosing) {
                                "Pose mode. Drag a dot to move her. Drag anywhere else to turn the view, pinch to zoom. The Movements menu has the same controls as sliders."
                            } else if (isOrbitMode) {
                                "3D gynecological vulva simulator in Orbit mode. Drag to rotate in 3D or pinch to zoom out to full legs or close-up."
                            } else {
                                "3D gynecological vulva simulator in Touch Tissue mode. Spread outer and inner labia with one or two fingers, lift the clitoral hood upward, or glide across to explore sensitivity."
                            }
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val tracks = mutableMapOf<PointerId, Pointer3DTrack>()
                                val pressed = ArrayList<androidx.compose.ui.input.pointer.PointerInputChange>(4)
                                val removedIds = ArrayList<PointerId>(4)
                                var lastHitPartId: String? = null
                                var lastDragFeedbackMs = 0L
                                var lastPinchDist = -1f
                                var lastPinchMidX = -1f
                                var lastPinchMidY = -1f
                                var touchedElasticZone = false
                                var touchedSettleableZone = false

                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        pressed.clear()
                                        val changes = event.changes
                                        for (ci in changes.indices) {
                                            val ch = changes[ci]
                                            if (ch.pressed) pressed.add(ch)
                                        }
                                        activePointerCount = pressed.size

                                        if (tracks.isNotEmpty()) {
                                            removedIds.clear()
                                            for (tid in tracks.keys) {
                                                var stillActive = false
                                                for (pi in pressed.indices) {
                                                    if (pressed[pi].id == tid) {
                                                        stillActive = true
                                                        break
                                                    }
                                                }
                                                if (!stillActive) removedIds.add(tid)
                                            }
                                            for (ri in removedIds.indices) {
                                                tracks.remove(removedIds[ri])?.let { gone ->
                                                    gone.mouthHoldJob?.cancel()
                                                    gone.plugHoldJob?.cancel()
                                                    gone.specHoldJob?.cancel()
                                                    // Double-tap the vibrator's end to switch its vibration on or off.
                                                    if (gone.specTravel != null && !gone.specHoldActive &&
                                                        canalToy == BlossomCanalToyBuilder.VIBRATOR && !showSpeculum &&
                                                        System.currentTimeMillis() - gone.downMs < BlossomButtPlugDrag.HOLD_ACTIVATION_MS &&
                                                        hypot(gone.lastPos.x - gone.startPos.x, gone.lastPos.y - gone.startPos.y) < 14.dp.toPx()
                                                    ) {
                                                        val tapMs = System.currentTimeMillis()
                                                        if (tapMs - toyTapClock[0] < 400L) {
                                                            toyTapClock[0] = 0L
                                                            vibratorOn = !vibratorOn
                                                            if (latestHapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.HIGH)
                                                        } else {
                                                            toyTapClock[0] = tapMs
                                                        }
                                                    }
                                                    // Ten quick taps on the penis and he comes, even out of her.
                                                    if (gone.specTravel != null && !gone.specHoldActive &&
                                                        canalToy == BlossomCanalToyBuilder.PENIS && !showSpeculum &&
                                                        System.currentTimeMillis() - gone.downMs < BlossomButtPlugDrag.HOLD_ACTIVATION_MS &&
                                                        hypot(gone.lastPos.x - gone.startPos.x, gone.lastPos.y - gone.startPos.y) < 14.dp.toPx()
                                                    ) {
                                                        if (penisTaps.onTap(System.currentTimeMillis())) penisTapComeRequests++
                                                        if (latestHapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.HIGH)
                                                    }
                                                    if (gone.plugHoldActive) {
                                                        buttPlugHeld = tracks.values.any { it.plugHoldActive }
                                                    }
                                                    // One finger lifted while another stays down: only its pull springs back.
                                                    if (gone.pullSlot >= 0 && tracks.values.none { it.pullSide == gone.pullSide && it.pullSlot == gone.pullSlot }) {
                                                        val k = gone.pullSide * 2 + gone.pullSlot
                                                        val back = spring<Float>(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow)
                                                        coroutineScope.launch { labiaPullXs[k].animateTo(0f, back) }
                                                        coroutineScope.launch { labiaPullYs[k].animateTo(0f, back) }
                                                    }
                                                }
                                            }
                                        }

                                        if (pressed.isEmpty()) {
                                            sessionState.clearOngoingTouch()
                                            poseMode.release()
                                            lastPinchDist = -1f
                                            lastPinchMidX = -1f
                                            lastPinchMidY = -1f
                                            if (!latestOrbitMode && !latestHoldOpen && touchedElasticZone) {
                                                springBackTissue(resetLegs = false)
                                            }
                                            if (!latestOrbitMode && touchedSettleableZone && latestBetaLife2PosturalSettling) {
                                                posturalSettleTrigger++
                                            }
                                            break
                                        }

                                    if (latestPosing && latestPosable && poseMode.touch(
                                            pressed.map { PoseFinger(it.id.value, it.position.x, it.position.y) }, latestPoseView(w, h)
                                        )
                                    ) {
                                        // Her limbs follow frame by frame ([PoseModeOverlay]).
                                        pressed.forEach { it.consume() }
                                    } else if (latestOrbitMode || latestPosing) {
                                        activePresetOrdinal = null
                                        hasManualCameraAdjustment = true
                                        val minZoom = if (latestShowFullBody) 0.10f else 0.42f
                                        val minPitch = if (latestShowFullBody) -80f else -60f
                                        val maxPitch = if (latestShowFullBody) 80f else 60f
                                        if (pressed.size >= 2) {
                                            pressed.forEach { it.consume() }
                                            val p0 = pressed[0].position
                                            val p1 = pressed[1].position
                                            val dist = hypot(p0.x - p1.x, p0.y - p1.y)
                                            val midX = (p0.x + p1.x) * 0.5f
                                            val midY = (p0.y + p1.y) * 0.5f
                                            if (lastPinchDist > 1f) {
                                                val scaleRatio = dist / lastPinchDist
                                                val nextZoom = (camZoom.value * scaleRatio).coerceIn(minZoom, 1.90f)
                                                coroutineScope.launch { camZoom.snapTo(nextZoom) }
                                            }
                                            if (lastPinchMidX >= 0f && lastPinchMidY >= 0f) {
                                                val panDx = (midX - lastPinchMidX) / w
                                                val panDy = (midY - lastPinchMidY) / h
                                                val panSpanY = (2.1f / camZoom.value.coerceIn(0.10f, 1.50f)).coerceIn(0.8f, 11.0f)
                                                val panSpanX = (panSpanY * (w / h)).coerceIn(0.6f, 6.5f)
                                                if (latestShowFullBody && latestAllFoursMode) {
                                                    val yawRad = Math.toRadians(camYaw.value.toDouble())
                                                    val cosY = cos(yawRad).toFloat()
                                                    val sinY = sin(yawRad).toFloat()
                                                    // Pan horizontally along camera right and vertically along ALL_FOURS_UP (a free
                                                    // pose's ground: along its side, forward and up).
                                                    val pg = latestFreeGround()?.takeIf { !it.isAllFours }
                                                    val rightX = if (pg != null) -cosY * pg.sideX - sinY * pg.fwdX else -cosY
                                                    val rightY = if (pg != null) -cosY * pg.sideY - sinY * pg.fwdY else -sinY * BlossomBodyBuilder.ALL_FOURS_FWD_Y
                                                    val rightZ = if (pg != null) -cosY * pg.sideZ - sinY * pg.fwdZ else -sinY * BlossomBodyBuilder.ALL_FOURS_FWD_Z
                                                    val upPanX = pg?.upX ?: 0f
                                                    val upPanY = pg?.upY ?: BlossomBodyBuilder.ALL_FOURS_UP_Y
                                                    val upPanZ = pg?.upZ ?: BlossomBodyBuilder.ALL_FOURS_UP_Z
                                                    val nextTargetX = (camTargetX.value - panDx * panSpanX * rightX + panDy * panSpanY * upPanX).coerceIn(-2.4f, 2.4f)
                                                    val nextTargetY = (camTargetY.value - panDx * panSpanX * rightY + panDy * panSpanY * upPanY).coerceIn(-3.2f, 8.2f)
                                                    val nextTargetZ = (camTargetZ.value - panDx * panSpanX * rightZ + panDy * panSpanY * upPanZ).coerceIn(-2.0f, 3.0f)
                                                    coroutineScope.launch {
                                                        camTargetX.snapTo(nextTargetX)
                                                        camTargetY.snapTo(nextTargetY)
                                                        camTargetZ.snapTo(nextTargetZ)
                                                    }
                                                } else if (latestShowFullBody) {
                                                    val cosY = cos(Math.toRadians(camYaw.value.toDouble())).toFloat()
                                                    val nextTargetX = (camTargetX.value - panDx * panSpanX * cosY).coerceIn(-2.4f, 2.4f)
                                                    val nextTargetY = (camTargetY.value + panDy * panSpanY).coerceIn(-3.2f, 8.2f)
                                                    val nextTargetZ = BlossomBodyBuilder.mattressSurfaceZ(nextTargetY) + 0.92f
                                                    coroutineScope.launch {
                                                        camTargetX.snapTo(nextTargetX)
                                                        camTargetY.snapTo(nextTargetY)
                                                        camTargetZ.snapTo(nextTargetZ.coerceIn(-1.45f, 0.14f))
                                                    }
                                                } else {
                                                    val cosY = cos(Math.toRadians(camYaw.value.toDouble())).toFloat()
                                                    val nextTargetX = (camTargetX.value - panDx * panSpanX * cosY).coerceIn(-1.2f, 1.2f)
                                                    val nextTargetY = (camTargetY.value + panDy * panSpanY * 0.6f).coerceIn(-1.2f, 1.2f)
                                                    coroutineScope.launch {
                                                        camTargetX.snapTo(nextTargetX)
                                                        camTargetY.snapTo(nextTargetY)
                                                    }
                                                }
                                            }
                                            lastPinchDist = dist
                                            lastPinchMidX = midX
                                            lastPinchMidY = midY
                                        } else {
                                            lastPinchDist = -1f
                                            lastPinchMidX = -1f
                                            lastPinchMidY = -1f
                                            val ch = pressed[0]
                                            ch.consume()
                                            val prev = tracks[ch.id]
                                            if (prev == null) {
                                                tracks[ch.id] = Pointer3DTrack(
                                                    lastPos = ch.position,
                                                    startPos = ch.position,
                                                    startNorm = Offset(ch.position.x / w, ch.position.y / h)
                                                )
                                            } else {
                                                val dx = (ch.position.x - prev.lastPos.x) / w
                                                val dy = (ch.position.y - prev.lastPos.y) / h
                                                prev.lastPos = ch.position
                                                val nextYaw = camYaw.value - dx * 130f
                                                val nextPitch = (camPitch.value + dy * 100f).coerceIn(minPitch, maxPitch)
                                                coroutineScope.launch {
                                                    camYaw.snapTo(nextYaw)
                                                    camPitch.snapTo(nextPitch)
                                                }
                                            }
                                        }
                                    } else {
                                        var dLeftOuter = 0f
                                        var dRightOuter = 0f
                                        var dLeftInner = 0f
                                        var dRightInner = 0f
                                        var dHood = 0f
                                        // Pull deltas for the four pulls ((side * 2 + slot) * 2 + x/y) and where each was grabbed.
                                        val dPull = FloatArray(8)
                                        val pullAnchorNormY = FloatArray(4) { -1f }
                                        var dLeftBreastX = 0f
                                        var dLeftBreastY = 0f
                                        var dRightBreastX = 0f
                                        var dRightBreastY = 0f
                                        var dLeftLeg = 0f
                                        var dRightLeg = 0f
                                        var dLeftLegExtend = 0f
                                        var dRightLegExtend = 0f
                                        var dHeadTurn = 0f
                                        var dHeadPitch = 0f
                                        var dManualMouth = 0f
                                        var dPlugFollow = 0f
                                        var dSpecInsert = 0f
                                        var dLeftGluteX = 0f
                                        var dLeftGluteY = 0f
                                        var dRightGluteX = 0f
                                        var dRightGluteY = 0f

                                        val holdSlopPx = 14.dp.toPx()
                                        val handDragSlopPx = 20.dp.toPx()
                                        val zoomScale = camZoom.value.coerceIn(0.10f, 1.90f)
                                        val aspectLive = w / h
                                        var cachedLiveCam: VulvaCamera3D? = null
                                        fun getLiveCam(): VulvaCamera3D {
                                            cachedLiveCam?.let { return it }
                                            return VulvaCamera3D(
                                                yawDeg = camYaw.value,
                                                pitchDeg = camPitch.value,
                                                zoom = camZoom.value,
                                                targetY = camTargetY.value,
                                                targetZ = camTargetZ.value,
                                                targetX = camTargetX.value,
                                                fovDeg = camFovDeg.value,
                                                allFours = latestAllFoursMode && latestShowFullBody,
                                                ground = latestFreeGround()
                                            ).also { cachedLiveCam = it }
                                        }
                                        var cachedLiveDeform: VulvaDeformationState? = null
                                        fun getLiveDeform(): VulvaDeformationState {
                                            cachedLiveDeform?.let { return it }
                                            val legLabia = legCoupledLabia(
                                                leftOuterSpread.value, rightOuterSpread.value, leftInnerOpen.value, rightInnerOpen.value,
                                                leftLegSpread.value, rightLegSpread.value, latestVulvaRealism.legsMoveLabia,
                                                latestVulvaRealism.pressTogether, vulvaElasticMaxSpread(latestBetaVulvaElasticity),
                                                latestVulvaRealism.closerRest
                                            )
                                            return VulvaDeformationState(
                                                leftOuter = legLabia[0],
                                                rightOuter = legLabia[1],
                                                leftInner = legLabia[2],
                                                rightInner = legLabia[3],
                                                hoodRetract = hoodRetraction.value,
                                                leftPullX = leftPullX.value,
                                                leftPullY = leftPullY.value,
                                                leftPullAnchorY = leftPullAnchor.value,
                                                rightPullX = rightPullX.value,
                                                rightPullY = rightPullY.value,
                                                rightPullAnchorY = rightPullAnchor.value,
                                                leftPull2X = leftPull2X.value,
                                                leftPull2Y = leftPull2Y.value,
                                                leftPull2AnchorY = leftPull2Anchor.value,
                                                rightPull2X = rightPull2X.value,
                                                rightPull2Y = rightPull2Y.value,
                                                rightPull2AnchorY = rightPull2Anchor.value,
                                                leftBreastX = leftBreastX.value,
                                                leftBreastY = leftBreastY.value,
                                                rightBreastX = rightBreastX.value,
                                                rightBreastY = rightBreastY.value,
                                                breastSize = breastSize,
                                                betaBreastSizeBoost = latestBetaBreastSizeBoost,
                                                leftLegSpread = if (latestAllFoursMode && latestVulvaRealism.pelvisJoint && latestVulvaRealism.freePose) 0f else leftLegSpread.value,
                                                rightLegSpread = if (latestAllFoursMode && latestVulvaRealism.pelvisJoint && latestVulvaRealism.freePose) 0f else rightLegSpread.value,
                                                leftKneeShift = peakKneeShiftL.value,
                                                rightKneeShift = peakKneeShiftR.value,
                                                leftLegExtend = leftLegExtend.value,
                                                rightLegExtend = rightLegExtend.value,
                                                frogLegs = if (latestAllFoursMode) 0f else frogLegs.value,
                                                freeLegPose = sessionState.freeLegPose,
                                                sitUp = if (latestAllFoursMode) 0f else sitUp.value,
                                                vulvaRealism = latestVulvaRealism,
                                                leftFootPlanted = sessionState.leftFootPlanted,
                                                rightFootPlanted = sessionState.rightFootPlanted,
                                                betaRealismHipThighSwing = sessionState.betaRealismHipThighSwing,
                                                betaRealismUpperThighPivot = sessionState.betaRealismUpperThighPivot,
                                                betaRealismFullFrontThigh = sessionState.betaRealismFullFrontThigh,
                                                selfSpreadPose = selfSpreadPose.value,
                                                leftArmPose = if (leftArmProgress.value > 0.0001f) sessionState.leftArmActivePose else BlossomArmPose.REST,
                                                leftArmProgress = leftArmProgress.value,
                                                rightArmPose = if (rightArmProgress.value > 0.0001f) sessionState.rightArmActivePose else BlossomArmPose.REST,
                                                rightArmProgress = rightArmProgress.value,
                                                leftArmFromPose = sessionState.leftArmFromPose,
                                                leftArmTransition = leftArmTransition.value,
                                                rightArmFromPose = sessionState.rightArmFromPose,
                                                rightArmTransition = rightArmTransition.value,
                                                leftBackArm = sessionState.leftBackArm,
                                                rightBackArm = sessionState.rightBackArm,
                                                lyingBack = if (latestAllFoursMode) null else sessionState.lyingBack,
                                                leftLegRaise = if (latestAllFoursMode) 0f else sessionState.leftLegRaise,
                                                rightLegRaise = if (latestAllFoursMode) 0f else sessionState.rightLegRaise,
                                                clitoralRubAngleRad = clitoralRubAngleState.floatValue,
                                                clitoralRubRadiusScale = clitoralRubRadiusScaleState.floatValue,
                                                headTurn = (headTurn.value + idleHeadTurn.value + settleHeadTurn.value + peakHeadTurn.value).coerceIn(-1f, 1f),
                                                headPitch = (headPitch.value + idleHeadPitch.value + settleHeadPitch.value + peakHeadPitch.value +
                                                    WATCH_HEAD_PITCH * watchDown.floatValue).coerceIn(-1f, 1f),
                                                headRollOffset = idleHeadRoll.value + settleHeadRoll.value + peakHeadRoll.value,
                                                mouthOpen = max(max(peakMouthOpen.value, manualMouthOpen.value), moanMouth.floatValue).coerceIn(0f, 1f),
                                                eyeBlink = eyeBlink.value,
                                                leftGluteX = leftGluteX.value,
                                                leftGluteY = leftGluteY.value,
                                                rightGluteX = rightGluteX.value,
                                                rightGluteY = rightGluteY.value,
                                                showButtPlug = showButtPlug,
                                                buttPlugWithdraw = if (showButtPlug) buttPlugWithdraw.value else 0f,
                                                showSpeculum = showSpeculum,
                                                speculumInsert = if (showSpeculum) speculumInsert.value else 0f,
                                                speculumLight = speculumLightOn,
                                                canalToy = if (showSpeculum) BlossomCanalToyBuilder.NONE else canalToy,
                                                canalToyInsert = canalToyInsert.value,
                                                canalToyBuzz = canalToyBuzz.floatValue,
                                                canalToyStain = canalToyStain.floatValue,
                                                canalToyWet = canalToyWet.floatValue,
                                                canalToyWetReach = canalToyWetReach.floatValue,
                                                canalToyThrob = canalToyThrob.floatValue,
                                                urineFlow = urineFlow.floatValue,
                                                urinePhase = urinePhase.floatValue,
                                                urinePuddle = urinePuddle.floatValue,
                                                creampieAmount = creampieAmount.floatValue,
                                                creampieFront = creampieFront.floatValue,
                                                creampiePulse = creampiePulse.floatValue,
                                                creampiePhase = creampiePhase.floatValue,
                                                penisSpurtT = penisSpurtT.floatValue,
                                                showBra = showBra,
                                                toesTucked = latestAllFoursMode && sessionState.toesTucked &&
                                                    !(latestVulvaRealism.pelvisJoint && latestVulvaRealism.freePose),
                                                supportLevel = if (latestAllFoursMode) sessionState.supportLevel else 0f,
                                                allFoursMode = latestAllFoursMode && latestShowFullBody
                                            ).also { cachedLiveDeform = it }
                                        }

                                        for (pi in pressed.indices) {
                                            val change = pressed[pi]
                                            change.consume()
                                            val pos = change.position
                                            val rawNx = (pos.x / w).coerceIn(0f, 1f)
                                            val rawNy = (pos.y / h).coerceIn(0f, 1f)
                                            val rawScreen = Offset(rawNx, rawNy)
                                            val existing = tracks[change.id]

                                            if (existing == null) {
                                                val liveCam = getLiveCam()
                                                val liveDeform = getLiveDeform()
                                                val hitResult = BlossomTouchHitResolver.resolveTouchZone(
                                                    rawScreenNorm = rawScreen,
                                                    cam = liveCam,
                                                    aspect = aspectLive,
                                                    deform = liveDeform,
                                                    showFullBody = latestShowFullBody
                                                )
                                                val plugTravel = if (showButtPlug) {
                                                    BlossomButtPlugBuilder.publishedAnchor?.let { anchor ->
                                                        BlossomTouchHitResolver.resolveButtPlugBaseTouch(rawScreen, liveCam, aspectLive, anchor, liveDeform)
                                                    }
                                                } else {
                                                    null
                                                }
                                                val specTravel = if ((showSpeculum || canalToy != BlossomCanalToyBuilder.NONE) &&
                                                    plugTravel == null && latestShowFullBody
                                                ) {
                                                    // The speculum's handle end, or the vibrator's end or the tampon's string
                                                    (if (showSpeculum) BlossomSpeculumBuilder.publishedAnchor else BlossomCanalToyBuilder.publishedAnchor)?.let { anchor ->
                                                        BlossomTouchHitResolver.resolveSpeculumGripTouch(rawScreen, liveCam, aspectLive, anchor, liveDeform)
                                                    }
                                                } else {
                                                    null
                                                }
                                                val zone = if (plugTravel != null || specTravel != null) TouchTargetZone.NONE else hitResult.zone
                                                val startLocal = hitResult.vulvaLocalNorm ?: rawScreen
                                                val track = Pointer3DTrack(
                                                    lastPos = pos,
                                                    startPos = pos,
                                                    startNorm = startLocal,
                                                    zone = zone,
                                                    vulvaFrame = hitResult.vulvaFrame,
                                                    isLowerMouthChin = hitResult.isLowerMouthChin,
                                                    isLowerLegFoot = hitResult.isLowerLegFoot,
                                                    legExtendScreenDir = hitResult.legExtendScreenDir,
                                                    breastDragAxes = hitResult.breastDragAxes,
                                                    lastSnappedArmPose = when (zone) {
                                                        TouchTargetZone.LEFT_HAND -> sessionState.leftArmPose
                                                        TouchTargetZone.RIGHT_HAND -> sessionState.rightArmPose
                                                        else -> null
                                                    },
                                                    headModeLocked = !hitResult.isLowerMouthChin,
                                                    plugTravel = plugTravel,
                                                    specTravel = specTravel
                                                )
                                                if (specTravel != null) {
                                                    // Press-and-hold on the speculum's outer end, then drag along the canal to slide it in or out
                                                    track.specHoldJob = coroutineScope.launch {
                                                        delay(BlossomButtPlugDrag.HOLD_ACTIVATION_MS)
                                                        track.specHoldActive = true
                                                        sessionState.recordTouchTelemetry(
                                                            regionLabel = "speculum",
                                                            actionType = "hold",
                                                            isOngoing = true
                                                        )
                                                        if (latestHapticsEnabled) {
                                                            hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                                        }
                                                    }
                                                }
                                                if (plugTravel != null) {
                                                    // Press-and-hold on the plug base, like the mouth: then drag along its axis
                                                    track.plugHoldJob = coroutineScope.launch {
                                                        delay(BlossomButtPlugDrag.HOLD_ACTIVATION_MS)
                                                        track.plugHoldActive = true
                                                        buttPlugHeld = true
                                                        sessionState.recordTouchTelemetry(
                                                            regionLabel = "butt plug",
                                                            actionType = "hold",
                                                            isOngoing = true
                                                        )
                                                        if (latestHapticsEnabled) {
                                                            hapticsEngine.triggerTap(SensitivityTier.HIGH)
                                                        }
                                                    }
                                                }
                                                if (zone == TouchTargetZone.HEAD && hitResult.isLowerMouthChin) {
                                                    track.mouthHoldJob = coroutineScope.launch {
                                                        delay(MOUTH_HOLD_ACTIVATION_MS)
                                                        if (!track.headModeLocked) {
                                                            track.mouthHoldActive = true
                                                            if (latestHapticsEnabled) {
                                                                hapticsEngine.triggerTap(SensitivityTier.HIGH)
                                                            }
                                                        }
                                                    }
                                                }
                                                tracks[change.id] = track

                                                if (zone == TouchTargetZone.VULVA ||
                                                    zone == TouchTargetZone.LEFT_BREAST ||
                                                    zone == TouchTargetZone.RIGHT_BREAST
                                                ) {
                                                    touchedElasticZone = true
                                                    touchedSettleableZone = true
                                                }
                                                if (zone == TouchTargetZone.LEFT_LEG ||
                                                    zone == TouchTargetZone.RIGHT_LEG ||
                                                    zone == TouchTargetZone.LEFT_HAND ||
                                                    zone == TouchTargetZone.RIGHT_HAND ||
                                                    zone == TouchTargetZone.HEAD
                                                ) {
                                                    touchedSettleableZone = true
                                                }

                                                when (zone) {
                                                    TouchTargetZone.NONE,
                                                    TouchTargetZone.LEFT_GLUTE,
                                                    TouchTargetZone.RIGHT_GLUTE -> {
                                                        // Cleanly ignore touches on upper arms, forearms, torso, buttocks, or background
                                                    }
                                                    TouchTargetZone.LEFT_BREAST,
                                                    TouchTargetZone.RIGHT_BREAST -> {
                                                        sessionState.recordTouchTelemetry(
                                                            regionLabel = if (zone == TouchTargetZone.LEFT_BREAST) "left breast" else "right breast",
                                                            actionType = "tap",
                                                            isOngoing = true
                                                        )
                                                        registerPhysiologicalStimulus(0.54f, isDragMotion = false)
                                                        if (latestHapticsEnabled) {
                                                            hapticsEngine.triggerTap(SensitivityTier.HIGH)
                                                        }
                                                    }
                                                    TouchTargetZone.LEFT_LEG,
                                                    TouchTargetZone.RIGHT_LEG,
                                                    TouchTargetZone.LEFT_HAND,
                                                    TouchTargetZone.RIGHT_HAND,
                                                    TouchTargetZone.HEAD -> {
                                                        sessionState.recordTouchTelemetry(
                                                            regionLabel = when (zone) {
                                                                TouchTargetZone.LEFT_LEG -> if (hitResult.isLowerLegFoot) "left lower leg and foot" else "left thigh and leg"
                                                                TouchTargetZone.RIGHT_LEG -> if (hitResult.isLowerLegFoot) "right lower leg and foot" else "right thigh and leg"
                                                                TouchTargetZone.LEFT_HAND -> "left hand"
                                                                TouchTargetZone.RIGHT_HAND -> "right hand"
                                                                else -> if (hitResult.isLowerMouthChin) "lips and chin" else "face and head"
                                                            },
                                                            actionType = "tap",
                                                            isOngoing = true
                                                        )
                                                        registerPhysiologicalStimulus(
                                                            if (zone == TouchTargetZone.LEFT_HAND || zone == TouchTargetZone.RIGHT_HAND) 0.14f else 0.18f,
                                                            isDragMotion = false
                                                        )
                                                        if (latestHapticsEnabled) {
                                                            hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                                        }
                                                    }
                                                    TouchTargetZone.VULVA -> {
                                                        val hit = hitTest3DVulva(
                                                            nx = startLocal.x,
                                                            ny = startLocal.y,
                                                            deform = liveDeform,
                                                            parts = latestParts
                                                        )
                                                        val vulvaSens = when {
                                                            hit?.id == "ext_glans" -> 1.00f
                                                            hit?.id == "ext_hood" || hit?.sensitivityTier == SensitivityTier.ULTRA -> 0.86f
                                                            hit?.sensitivityTier == SensitivityTier.HIGH -> 0.68f
                                                            else -> 0.44f
                                                        }
                                                        registerPhysiologicalStimulus(vulvaSens, isDragMotion = false)
                                                        if (hit != null) {
                                                            lastHitPartId = hit.id
                                                            trigger3DSensory(hit, startLocal.x, startLocal.y, isDrag = false, isOngoing = true)
                                                        }
                                                    }
                                                }
                                            } else {
                                                val rawDx = (pos.x - existing.lastPos.x) / w
                                                val rawDy = (pos.y - existing.lastPos.y) / h
                                                existing.lastPos = pos

                                                val footGesture = latestAllFoursMode && existing.isLowerLegFoot
                                                if (footGesture && existing.footDrag == FootDrag.Pending) {
                                                    existing.footDrag = resolveFootDrag(pos - existing.startPos,
                                                        existing.legExtendScreenDir, w, h, handDragSlopPx)
                                                    when (existing.footDrag) {
                                                        FootDrag.Tuck -> sessionState.toesTucked = true
                                                        FootDrag.Release -> sessionState.toesTucked = false
                                                        else -> Unit
                                                    }
                                                }

                                                when (existing.zone) {
                                                    TouchTargetZone.NONE -> {
                                                        // Ignored non-interactive touch (zero tissue stretch, zero haptics) unless it holds the plug
                                                        val travel = existing.plugTravel
                                                        if (travel != null) {
                                                            if (existing.plugHoldActive) {
                                                                dPlugFollow += BlossomButtPlugDrag.dragToWithdrawDelta(rawDx, rawDy, travel.x, travel.y)
                                                                val nowMs = System.currentTimeMillis()
                                                                if (hypot(rawDx, rawDy) > 0.004f && nowMs - lastDragFeedbackMs >= 120L) {
                                                                    lastDragFeedbackMs = nowMs
                                                                    if (latestHapticsEnabled) {
                                                                        hapticsEngine.triggerDragPulse(SensitivityTier.HIGH)
                                                                    }
                                                                }
                                                            } else if (hypot(pos.x - existing.startPos.x, pos.y - existing.startPos.y) > holdSlopPx) {
                                                                existing.plugHoldJob?.cancel()
                                                            }
                                                        }
                                                        val specTravel = existing.specTravel
                                                        if (specTravel != null) {
                                                            if (existing.specHoldActive) {
                                                                dSpecInsert += BlossomSpeculumBuilder.dragToInsertDelta(rawDx, rawDy, specTravel.x, specTravel.y)
                                                            } else if (hypot(pos.x - existing.startPos.x, pos.y - existing.startPos.y) > holdSlopPx) {
                                                                existing.specHoldJob?.cancel()
                                                            }
                                                        }
                                                    }
                                                    TouchTargetZone.LEFT_BREAST -> {
                                                        val breastGain = (1.65f / zoomScale.coerceAtLeast(0.22f)).coerceIn(2.6f, 7.5f)
                                                        val axes = existing.breastDragAxes
                                                        if (latestAllFoursMode && axes != null) {
                                                            // On all fours her chest is turned away from the screen's axes: split the drag along
                                                            // where the breast's offsets move it on screen, so it follows the finger and a drag it
                                                            // cannot follow (toward the table, seen from the side) no longer slides it sideways.
                                                            val d = breastDragDelta(axes, rawDx, rawDy, breastGain)
                                                            dLeftBreastX += d.x
                                                            dLeftBreastY += d.y
                                                        } else {
                                                            val viewXSign = if (latestAllFoursMode && cos(Math.toRadians(camYaw.value.toDouble())) >= 0.0) -1f else 1f
                                                            dLeftBreastX += rawDx * viewXSign * breastGain
                                                            dLeftBreastY += -rawDy * breastGain
                                                        }
                                                        if (hypot(rawDx, rawDy) > 0.002f) {
                                                            registerPhysiologicalStimulus(0.58f, isDragMotion = true)
                                                        }
                                                        val nowMs = System.currentTimeMillis()
                                                        if (hypot(rawDx, rawDy) > 0.005f && nowMs - lastDragFeedbackMs >= 110L) {
                                                            lastDragFeedbackMs = nowMs
                                                            if (latestHapticsEnabled) {
                                                                hapticsEngine.triggerDragPulse(SensitivityTier.MODERATE)
                                                            }
                                                        }
                                                    }
                                                    TouchTargetZone.RIGHT_BREAST -> {
                                                        val breastGain = (1.65f / zoomScale.coerceAtLeast(0.22f)).coerceIn(2.6f, 7.5f)
                                                        val axes = existing.breastDragAxes
                                                        if (latestAllFoursMode && axes != null) {
                                                            // On all fours her chest is turned away from the screen's axes: split the drag along
                                                            // where the breast's offsets move it on screen, so it follows the finger and a drag it
                                                            // cannot follow (toward the table, seen from the side) no longer slides it sideways.
                                                            val d = breastDragDelta(axes, rawDx, rawDy, breastGain)
                                                            dRightBreastX += d.x
                                                            dRightBreastY += d.y
                                                        } else {
                                                            val viewXSign = if (latestAllFoursMode && cos(Math.toRadians(camYaw.value.toDouble())) >= 0.0) -1f else 1f
                                                            dRightBreastX += rawDx * viewXSign * breastGain
                                                            dRightBreastY += -rawDy * breastGain
                                                        }
                                                        if (hypot(rawDx, rawDy) > 0.002f) {
                                                            registerPhysiologicalStimulus(0.58f, isDragMotion = true)
                                                        }
                                                        val nowMs = System.currentTimeMillis()
                                                        if (hypot(rawDx, rawDy) > 0.005f && nowMs - lastDragFeedbackMs >= 110L) {
                                                            lastDragFeedbackMs = nowMs
                                                            if (latestHapticsEnabled) {
                                                                hapticsEngine.triggerDragPulse(SensitivityTier.MODERATE)
                                                            }
                                                        }
                                                    }
                                                    TouchTargetZone.LEFT_LEG -> {
                                                        val legGain = (1.55f / zoomScale.coerceAtLeast(0.16f)).coerceIn(2.4f, 8.0f)
                                                        if (latestAllFoursMode) {
                                                            val lateral = !footGesture || existing.footDrag == FootDrag.Spread
                                                            val afSign = if (!lateral) 0f else if (cos(Math.toRadians(camYaw.value.toDouble())) >= 0.0) -1f else 1f
                                                            dLeftLeg += (-rawDx * afSign) * (legGain * 0.85f)
                                                        } else if (existing.isLowerLegFoot) {
                                                            val dir = existing.legExtendScreenDir
                                                            val projExt = rawDx * dir.x + rawDy * dir.y
                                                            val extGain = (1.85f / zoomScale.coerceAtLeast(0.14f)).coerceIn(2.6f, 6.2f)
                                                            dLeftLegExtend += projExt * extGain
                                                            val perpX = rawDx - projExt * dir.x
                                                            if (abs(perpX) > abs(projExt) * 0.45f) {
                                                                dLeftLeg += (-perpX) * (legGain * 0.40f)
                                                            }
                                                        } else {
                                                            dLeftLeg += (-rawDx) * legGain
                                                        }
                                                        val dragMag = hypot(rawDx, rawDy)
                                                        if (dragMag > 0.003f) {
                                                            registerPhysiologicalStimulus(0.20f, isDragMotion = true)
                                                        }
                                                        val nowMs = System.currentTimeMillis()
                                                        if (dragMag > 0.005f && nowMs - lastDragFeedbackMs >= 120L) {
                                                            lastDragFeedbackMs = nowMs
                                                            if (latestHapticsEnabled) {
                                                                hapticsEngine.triggerDragPulse(SensitivityTier.MODERATE)
                                                            }
                                                        }
                                                    }
                                                    TouchTargetZone.RIGHT_LEG -> {
                                                        val legGain = (1.55f / zoomScale.coerceAtLeast(0.16f)).coerceIn(2.4f, 8.0f)
                                                        if (latestAllFoursMode) {
                                                            val lateral = !footGesture || existing.footDrag == FootDrag.Spread
                                                            val afSign = if (!lateral) 0f else if (cos(Math.toRadians(camYaw.value.toDouble())) >= 0.0) -1f else 1f
                                                            dRightLeg += (rawDx * afSign) * (legGain * 0.85f)
                                                        } else if (existing.isLowerLegFoot) {
                                                            val dir = existing.legExtendScreenDir
                                                            val projExt = rawDx * dir.x + rawDy * dir.y
                                                            val extGain = (1.85f / zoomScale.coerceAtLeast(0.14f)).coerceIn(2.6f, 6.2f)
                                                            dRightLegExtend += projExt * extGain
                                                            val perpX = rawDx - projExt * dir.x
                                                            if (abs(perpX) > abs(projExt) * 0.45f) {
                                                                dRightLeg += perpX * (legGain * 0.40f)
                                                            }
                                                        } else {
                                                            dRightLeg += rawDx * legGain
                                                        }
                                                        val dragMag = hypot(rawDx, rawDy)
                                                        if (dragMag > 0.003f) {
                                                            registerPhysiologicalStimulus(0.20f, isDragMotion = true)
                                                        }
                                                        val nowMs = System.currentTimeMillis()
                                                        if (dragMag > 0.005f && nowMs - lastDragFeedbackMs >= 120L) {
                                                            lastDragFeedbackMs = nowMs
                                                            if (latestHapticsEnabled) {
                                                                hapticsEngine.triggerDragPulse(SensitivityTier.MODERATE)
                                                            }
                                                        }
                                                    }
                                                    TouchTargetZone.LEFT_HAND,
                                                    TouchTargetZone.RIGHT_HAND -> {
                                                        if (latestAllFoursMode) {
                                                            if (existing.armDragging || abs(pos.y - existing.startPos.y) >= handDragSlopPx) {
                                                                existing.armDragging = true
                                                                sessionState.supportLevel = (sessionState.supportLevel - rawDy * 4f).coerceIn(-1f, 1f)
                                                            }
                                                        } else if (sessionState.backArm(existing.zone == TouchTargetZone.LEFT_HAND) != null) {
                                                            // A dragged arm ([BackArm]) stays where it was put: Pose mode moves it, Rest takes it back.
                                                        } else if (!latestPeakPreEventActive && !latestPeakEpisodeActive) {
                                                            val movedPx = hypot(pos.x - existing.startPos.x, pos.y - existing.startPos.y)
                                                            if (movedPx >= handDragSlopPx) {
                                                                val isLeftHand = existing.zone == TouchTargetZone.LEFT_HAND
                                                                val currentSidePose = if (isLeftHand) sessionState.leftArmPose else sessionState.rightArmPose
                                                                val targetPose = BlossomTouchHitResolver.resolveNearestArmPoseForScreenTarget(
                                                                    screenNorm = rawScreen,
                                                                    cam = getLiveCam(),
                                                                    aspect = aspectLive,
                                                                    side = if (isLeftHand) -1f else +1f,
                                                                    deform = getLiveDeform(),
                                                                    currentPose = currentSidePose
                                                                )
                                                                val effectiveCurrent = if (currentSidePose == BlossomArmPose.SPREAD_LABIA_2H) {
                                                                    BlossomArmPose.SPREAD_LABIA_1H_V
                                                                } else {
                                                                    currentSidePose
                                                                }
                                                                if (targetPose != existing.lastSnappedArmPose && targetPose != effectiveCurrent) {
                                                                    existing.lastSnappedArmPose = targetPose
                                                                    setSideArmPose(isLeft = isLeftHand, targetPose = targetPose)
                                                                    sessionState.recordTouchTelemetry(
                                                                        regionLabel = if (isLeftHand) "left hand" else "right hand",
                                                                        actionType = "drag_pose_${targetPose.wireLabel}",
                                                                        isOngoing = true
                                                                    )
                                                                    if (latestHapticsEnabled) {
                                                                        hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                    TouchTargetZone.LEFT_GLUTE,
                                                    TouchTargetZone.RIGHT_GLUTE -> {
                                                        // Buttock touch dragging removed: glutes deform continuously with legs
                                                    }
                                                    TouchTargetZone.HEAD -> {
                                                        if (existing.mouthHoldActive) {
                                                            // Press-and-hold on lower mouth/chin active: drag down to open (0->1), up to close (1->0)
                                                            val mouthGain = (3.4f / zoomScale.coerceAtLeast(0.35f)).coerceIn(3.6f, 8.5f)
                                                            dManualMouth += rawDy * mouthGain
                                                            val nowMs = System.currentTimeMillis()
                                                            if (abs(rawDy) > 0.005f && nowMs - lastDragFeedbackMs >= 120L) {
                                                                lastDragFeedbackMs = nowMs
                                                                if (latestHapticsEnabled) {
                                                                    hapticsEngine.triggerDragPulse(SensitivityTier.MODERATE)
                                                                }
                                                            }
                                                        } else {
                                                            // If touching lower mouth/chin and finger moves before hold threshold,
                                                            // immediately cancel hold and fall through to normal head turn/pitch drag.
                                                            if (existing.isLowerMouthChin && !existing.headModeLocked) {
                                                                val movedPx = hypot(pos.x - existing.startPos.x, pos.y - existing.startPos.y)
                                                                if (movedPx > holdSlopPx) {
                                                                    existing.mouthHoldJob?.cancel()
                                                                    existing.headModeLocked = true
                                                                }
                                                            }
                                                            if (existing.headModeLocked) {
                                                                val headGain = (1.95f / zoomScale.coerceAtLeast(0.24f)).coerceIn(2.6f, 7.2f)
                                                                val headPitchGain = (1.65f / zoomScale.coerceAtLeast(0.24f)).coerceIn(2.2f, 6.2f)
                                                                val headXSign = if (latestAllFoursMode && cos(Math.toRadians(camYaw.value.toDouble())) >= 0.0) -1f else 1f
                                                                dHeadTurn += rawDx * headXSign * headGain
                                                                dHeadPitch += rawDy * headPitchGain
                                                                val nowMs = System.currentTimeMillis()
                                                                if (hypot(rawDx, rawDy) > 0.005f && nowMs - lastDragFeedbackMs >= 120L) {
                                                                    lastDragFeedbackMs = nowMs
                                                                    if (latestHapticsEnabled) {
                                                                        hapticsEngine.triggerDragPulse(SensitivityTier.MODERATE)
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                    TouchTargetZone.VULVA -> {
                                                        val vFrame = existing.vulvaFrame
                                                        val localDelta = vFrame?.screenDeltaToLocalDelta(rawDx, rawDy)
                                                            ?: Offset(rawDx / zoomScale, rawDy / zoomScale)
                                                        val dxNorm = localDelta.x
                                                        val dyNorm = localDelta.y
                                                        val curLocal = vFrame?.screenToLocalNorm(rawScreen) ?: existing.startNorm

                                                        val elasticRes = latestBetaVulvaElasticity.coerceIn(0f, VULVA_ELASTIC_MAX_RESISTANCE)
                                                        val pullScale = vulvaElasticPullScale(elasticRes)
                                                        val hoodPullScale = 1f - elasticRes * 0.65f
                                                        val inHoodZone = existing.startNorm.x in 0.28f..0.72f &&
                                                            existing.startNorm.y in 0.14f..0.46f
                                                        if (inHoodZone && abs(dyNorm) > abs(dxNorm) * 0.55f) {
                                                            dHood += (-dyNorm) * 4.5f * hoodPullScale
                                                        }

                                                        val inLabiaSpan = existing.startNorm.y in 0.18f..0.88f
                                                        if (inLabiaSpan) {
                                                            if (latestVulvaRealism.pullUnderFinger) {
                                                                // Pull under the finger: the tissue under the finger follows it in any direction, less
                                                                // up and down than sideways (model units; the frame maps screen motion onto the vulva's axes).
                                                                // Each finger holds its own pull: a second finger on the same side takes the
                                                                // side's second pull, so the labium stretches in both places at once.
                                                                val d = vulvaPullDragDelta(dxNorm, dyNorm, pullScale)
                                                                if (existing.pullSlot < 0) {
                                                                    val side = if (existing.startNorm.x < 0.50f) 0 else 1
                                                                    val firstTaken = tracks.values.any { it !== existing && it.pullSide == side && it.pullSlot == 0 }
                                                                    existing.pullSide = side
                                                                    existing.pullSlot = if (firstTaken) 1 else 0
                                                                }
                                                                val k = existing.pullSide * 2 + existing.pullSlot
                                                                dPull[2 * k] += d[0]
                                                                dPull[2 * k + 1] += d[1]
                                                                pullAnchorNormY[k] = existing.startNorm.y
                                                            }
                                                            if (existing.startNorm.x < 0.50f) {
                                                                val pull = -dxNorm
                                                                val nearInner = existing.startNorm.x in 0.36f..0.50f
                                                                dLeftOuter += pull * (if (nearInner) 2.2f else 3.9f) * pullScale
                                                                dLeftInner += pull * (if (nearInner) 4.5f else 3.0f) * pullScale
                                                            } else {
                                                                val pull = dxNorm
                                                                val nearInner = existing.startNorm.x in 0.50f..0.64f
                                                                dRightOuter += pull * (if (nearInner) 2.2f else 3.9f) * pullScale
                                                                dRightInner += pull * (if (nearInner) 4.5f else 3.0f) * pullScale
                                                            }
                                                        }

                                                        val nowMs = System.currentTimeMillis()
                                                        if (hypot(dxNorm, dyNorm) > 0.003f) {
                                                            val dragHit = hitTest3DVulva(
                                                                nx = curLocal.x,
                                                                ny = curLocal.y,
                                                                deform = getLiveDeform(),
                                                                parts = latestParts
                                                            )
                                                            val dragSens = when {
                                                                dragHit?.id == "ext_glans" -> 1.00f
                                                                inHoodZone || dragHit?.id == "ext_hood" || dragHit?.sensitivityTier == SensitivityTier.ULTRA -> 0.88f
                                                                dragHit?.sensitivityTier == SensitivityTier.HIGH -> 0.70f
                                                                else -> 0.46f
                                                            }
                                                            registerPhysiologicalStimulus(dragSens, isDragMotion = true)
                                                            if (hypot(dxNorm, dyNorm) > 0.004f && nowMs - lastDragFeedbackMs >= 85L &&
                                                                dragHit != null && (dragHit.id != lastHitPartId || nowMs - lastDragFeedbackMs >= 135L)
                                                            ) {
                                                                lastHitPartId = dragHit.id
                                                                lastDragFeedbackMs = nowMs
                                                                trigger3DSensory(dragHit, curLocal.x, curLocal.y, isDrag = true, isOngoing = true)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (dLeftOuter != 0f || dRightOuter != 0f || dLeftInner != 0f || dRightInner != 0f || dHood != 0f) {
                                            val elasticRes = latestBetaVulvaElasticity.coerceIn(0f, VULVA_ELASTIC_MAX_RESISTANCE)
                                            val maxSpread = vulvaElasticMaxSpread(elasticRes)
                                            val maxHood = vulvaElasticHoodMax(elasticRes)
                                            // Press together: the labia can be pressed together a little past closed.
                                            val pressMin = vulvaPressMin(maxSpread, latestVulvaRealism.pressTogether)
                                            val nextLO = vulvaElasticStep(leftOuterSpread.value, dLeftOuter, maxSpread, elasticRes, pressMin)
                                            val nextRO = vulvaElasticStep(rightOuterSpread.value, dRightOuter, maxSpread, elasticRes, pressMin)
                                            val minLI = if (nextLO > 0.16f) (nextLO - 0.16f) * 0.72f else pressMin
                                            val minRI = if (nextRO > 0.16f) (nextRO - 0.16f) * 0.72f else pressMin
                                            val nextLI = vulvaElasticStep(leftInnerOpen.value, dLeftInner, maxSpread, elasticRes, pressMin)
                                                .coerceAtLeast(minLI)
                                            val nextRI = vulvaElasticStep(rightInnerOpen.value, dRightInner, maxSpread, elasticRes, pressMin)
                                                .coerceAtLeast(minRI)
                                            val nextH = vulvaElasticStep(hoodRetraction.value, dHood, maxHood, elasticRes)

                                            coroutineScope.launch {
                                                leftOuterSpread.snapTo(nextLO)
                                                rightOuterSpread.snapTo(nextRO)
                                                leftInnerOpen.snapTo(nextLI)
                                                rightInnerOpen.snapTo(nextRI)
                                                hoodRetraction.snapTo(nextH)
                                            }
                                        }

                                        // The pull resists like tissue: it follows the Elasticity setting, and the left side's outward is -x.
                                        val pullRes = latestBetaVulvaElasticity.coerceIn(0f, VULVA_ELASTIC_MAX_RESISTANCE)
                                        for (k in 0 until 4) {
                                            val dpx = dPull[2 * k]
                                            val dpy = dPull[2 * k + 1]
                                            if (dpx == 0f && dpy == 0f) continue
                                            val px = labiaPullXs[k]
                                            val py = labiaPullYs[k]
                                            val next = vulvaPullStep(px.value, py.value, dpx, dpy, pullRes, if (k < 2) -1f else 1f)
                                            // A fresh grab (pull back near zero) anchors at the finger; an ongoing pull keeps its anchor.
                                            val fresh = hypot(px.value, py.value) < 0.004f
                                            val anchorY = vulvaPullAnchorY(pullAnchorNormY[k])
                                            coroutineScope.launch {
                                                if (fresh) labiaPullAnchors[k].snapTo(anchorY)
                                                px.snapTo(next[0])
                                                py.snapTo(next[1])
                                            }
                                        }

                                        if (dLeftBreastX != 0f || dLeftBreastY != 0f || dRightBreastX != 0f || dRightBreastY != 0f) {
                                            val nextLBX = (leftBreastX.value + dLeftBreastX).coerceIn(-1f, 1f)
                                            val nextLBY = (leftBreastY.value + dLeftBreastY).coerceIn(-1f, 1f)
                                            val nextRBX = (rightBreastX.value + dRightBreastX).coerceIn(-1f, 1f)
                                            val nextRBY = (rightBreastY.value + dRightBreastY).coerceIn(-1f, 1f)
                                            coroutineScope.launch {
                                                leftBreastX.snapTo(nextLBX)
                                                leftBreastY.snapTo(nextLBY)
                                                rightBreastX.snapTo(nextRBX)
                                                rightBreastY.snapTo(nextRBY)
                                            }
                                        }

                                        if (latestAllFoursMode && latestVulvaRealism.pelvisJoint && latestVulvaRealism.freePose && (dLeftLeg != 0f || dRightLeg != 0f)) {
                                            // Her legs follow the sliders: dragging a knee turns both outward or in.
                                            if (!latestPeakPreEventActive && !latestPeakEpisodeActive) {
                                                sessionState.freeLegPose = LegControls.dragged(sessionState.freeLegPose, dLeftLeg + dRightLeg)
                                            }
                                        } else if ((dLeftLeg != 0f || dRightLeg != 0f) && !latestPeakPreEventActive && !latestPeakEpisodeActive) {
                                            val minLeg = if (latestAllFoursMode) BlossomLegIkRig.ALL_FOURS_MIN_LEG_SPREAD else BlossomSdfBodyBuilder.MANUAL_MIN_LEG_SPREAD
                                            val maxLeg = if (latestAllFoursMode) BlossomLegIkRig.ALL_FOURS_MAX_LEG_SPREAD else 1f
                                            val nextLL = (leftLegSpread.value + dLeftLeg).coerceIn(minLeg, maxLeg)
                                            val nextRL = (rightLegSpread.value + dRightLeg).coerceIn(minLeg, maxLeg)
                                            coroutineScope.launch {
                                                leftLegSpread.snapTo(nextLL)
                                                rightLegSpread.snapTo(nextRL)
                                            }
                                        }

                                        if (!latestAllFoursMode && (dLeftLegExtend != 0f || dRightLegExtend != 0f) && !latestPeakPreEventActive && !latestPeakEpisodeActive) {
                                            val nextLE = (leftLegExtend.value + dLeftLegExtend).coerceIn(0f, 1f)
                                            val nextRE = (rightLegExtend.value + dRightLegExtend).coerceIn(0f, 1f)
                                            if (dLeftLegExtend != 0f && nextLE > 0.25f) {
                                                sessionLeftFootPlanted = false
                                            }
                                            if (dRightLegExtend != 0f && nextRE > 0.25f) {
                                                sessionRightFootPlanted = false
                                            }
                                            coroutineScope.launch {
                                                if (dLeftLegExtend != 0f) {
                                                    leftLegExtend.snapTo(nextLE)
                                                    if (nextLE > 0.25f && peakKneeShiftL.value != 0f) {
                                                        peakKneeShiftL.snapTo(0f)
                                                    }
                                                }
                                                if (dRightLegExtend != 0f) {
                                                    rightLegExtend.snapTo(nextRE)
                                                    if (nextRE > 0.25f && peakKneeShiftR.value != 0f) {
                                                        peakKneeShiftR.snapTo(0f)
                                                    }
                                                }
                                            }
                                        }

                                        if (dLeftGluteX != 0f || dLeftGluteY != 0f || dRightGluteX != 0f || dRightGluteY != 0f) {
                                            val nextLGX = (leftGluteX.value + dLeftGluteX).coerceIn(-1f, 1f)
                                            val nextLGY = (leftGluteY.value + dLeftGluteY).coerceIn(-1f, 1f)
                                            val nextRGX = (rightGluteX.value + dRightGluteX).coerceIn(-1f, 1f)
                                            val nextRGY = (rightGluteY.value + dRightGluteY).coerceIn(-1f, 1f)
                                            coroutineScope.launch {
                                                leftGluteX.snapTo(nextLGX)
                                                leftGluteY.snapTo(nextLGY)
                                                rightGluteX.snapTo(nextRGX)
                                                rightGluteY.snapTo(nextRGY)
                                            }
                                        }

                                        if (dHeadTurn != 0f || dHeadPitch != 0f) {
                                            lastManualHeadDragMs = System.currentTimeMillis()
                                            val nextHead = (headTurn.value + dHeadTurn).coerceIn(-1f, 1f)
                                            val nextPitch = (headPitch.value + dHeadPitch).coerceIn(-0.42f, 1f)
                                            coroutineScope.launch {
                                                headTurn.snapTo(nextHead)
                                                headPitch.snapTo(nextPitch)
                                            }
                                        }

                                        if (dManualMouth != 0f) {
                                            val nextManualMouth = (manualMouthOpen.value + dManualMouth).coerceIn(0f, 1f)
                                            coroutineScope.launch {
                                                manualMouthOpen.snapTo(nextManualMouth)
                                            }
                                        }
                                        if (dPlugFollow != 0f) {
                                            val nextWithdraw = BlossomButtPlugDrag.applyDrag(buttPlugWithdraw.value, dPlugFollow)
                                            coroutineScope.launch {
                                                buttPlugWithdraw.snapTo(nextWithdraw)
                                            }
                                        }
                                        if (dSpecInsert != 0f) {
                                            if (showSpeculum) {
                                                val nextInsert = BlossomSpeculumBuilder.applyDrag(speculumInsert.value, dSpecInsert)
                                                coroutineScope.launch {
                                                    speculumInsert.snapTo(nextInsert)
                                                }
                                            } else if (canalToy != BlossomCanalToyBuilder.NONE) {
                                                val nextInsert = BlossomCanalToyBuilder.applyDrag(canalToy, canalToyInsert.value, dSpecInsert)
                                                coroutineScope.launch {
                                                    canalToyInsert.snapTo(nextInsert)
                                                }
                                            }
                                        }
                                    }
                                }
                                } finally {
                                    sessionState.clearOngoingTouch()
                                    poseMode.release()
                                }
                            }
                        }
                )

                // Optional 3D-Projected Anatomical Labels (hidden unless Labels toggle is ON;
                // scoped to read only the 5 camera + 5 vulva spread Animatables)
                if (showLabels) {
                    Blossom3DLabelsOverlay(
                        parts = parts,
                        selectedPartId = selectedPartId,
                        animatables = viewportAnimatables,
                        aspect = aspect,
                        widthPx = widthPx,
                        heightPx = heightPx,
                        primaryColor = primaryColor,
                        surfaceColor = surfaceColor,
                        tone = tone,
                        allFours = allFoursMode && showExperimentalLegs,
                        vulvaRealism = vulvaRealism,
                        freeGround = freeGroundTarget,
                        onPinClick = { part, normX, normY ->
                            trigger3DSensory(part, normX, normY, isDrag = false)
                        }
                    )
                }

                // Pose mode: the dots on her, its button and its bar (Settings > Pose by dragging)
                if (poseByDragging && showExperimentalLegs) {
                    PoseModeOverlay(
                        mode = poseMode,
                        place = (if (allFoursMode) freeLegPose.position else null) to freeMovementAlpha,
                        view = { w, h -> poseView(w, h) },
                        onApply = { applyPose(it) },
                        onReset = {
                            resetLegs()
                            releaseBackArms()
                        },
                        onTap = { if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE) },
                        // Raised with the orbit button above the Talk input pill.
                        bottomInset = if (talkAlphaEnabled) 84.dp else 8.dp,
                        enabled = !peakPreEventActive && !peakEpisodeActive
                    )
                }

                // Optional Live Heart Rate (BPM) HUD Pill anchored top-left over the 3D viewport
                // Isolated into its own composable + draw-phase graphicsLayer scaling so 20 Hz BPM ticks
                // and 60 FPS heartbeat pulses never recompose the 3D viewport host.
                androidx.compose.animation.AnimatedVisibility(
                    visible = showExperimentalLegs && betaLife2ShowHeartRate,
                    enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.92f),
                    exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.94f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    BlossomHeartRateHudColumn(
                        sessionState = sessionState,
                        heartPulseScale = heartPulseScale,
                        heartPillPulseScale = heartPillPulseScale,
                        peakPreEventActive = peakPreEventActive,
                        peakEpisodeActive = peakEpisodeActive,
                        onTriggerPeak = {
                            if (latestHapticsEnabled) {
                                composeHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            peakPreEventActive = false
                            peakEpisodeActive = false
                            peakPostCooldownActive = false
                            peakRecoveryFastEndMs = 0L
                            peakRecoveryHoldUntilMs = 0L
                            peakRefractoryUntilMs = 0L
                            sessionState.peakWetnessDecayStartMs = 0L
                            sessionLeftFootPlanted = false
                            sessionRightFootPlanted = false
                            applyAutoArmCommands(sessionState.eventGestureController.onEventEndedOrCancelled())
                            applyAutoArmCommands(sessionState.eventGestureController.stopPreview())
                            gesturePreviewActive = false
                            gesturePreviewStatusText = ""
                            heartRateBpm = PEAK_EPISODE_TRIGGER_BPM
                        }
                    )
                }

                betaControls()

                // Floating Items menu: the butt plug, and the things that go in the canal (one of them at a time)
                androidx.compose.animation.AnimatedVisibility(
                    visible = showItemsMenu,
                    enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.95f),
                    exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.96f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 58.dp, end = 8.dp, start = 12.dp, bottom = 8.dp)
                ) {
                    fun tap() {
                        if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                    }
                    Surface(
                        modifier = Modifier
                            .widthIn(max = 248.dp)
                            .heightIn(max = 320.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            )
                            .testTag("items_floating_panel"),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF221318).copy(alpha = 0.84f),
                        border = androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        ),
                        shadowElevation = 6.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Items",
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.5.sp, lineHeight = 14.sp),
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFFFEDF1)
                                    )
                                    for ((tabIdx, tabLabel) in listOf("Toys", "Clothing").withIndex()) {
                                        Box(
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    itemsTab = tabIdx
                                                    tap()
                                                }
                                                .testTag("items_tab_${tabLabel.lowercase()}")
                                                .semantics { contentDescription = "$tabLabel items" },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(
                                                        if (itemsTab == tabIdx) MaterialTheme.colorScheme.primaryContainer
                                                        else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                                                    )
                                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = tabLabel,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (itemsTab == tabIdx) MaterialTheme.colorScheme.onPrimaryContainer
                                                        else MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { showItemsMenu = false }
                                        .testTag("items_close_button")
                                        .semantics { contentDescription = "Close Items menu" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = null,
                                        tint = Color(0xFFFFDCE3),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            if (itemsTab == 0) {
                                VulvaBetaToggleRow(
                                    "Butt plug", "Press and hold its base, then drag to draw it out",
                                    showButtPlug, "toggle_blossom_butt_plug", compact = true
                                ) {
                                    showButtPlug = !showButtPlug
                                    tap()
                                }
                                VulvaBetaToggleRow(
                                    "Speculum", "Clear, with a light. Press and hold its handle end, then drag to slide it in",
                                    showSpeculum, "toggle_blossom_speculum", compact = true
                                ) {
                                    showSpeculum = !showSpeculum
                                    if (showSpeculum) {
                                        showExperimentalLegs = true
                                        canalToy = BlossomCanalToyBuilder.NONE
                                    }
                                    tap()
                                }
                                if (showSpeculum) {
                                    VulvaBetaToggleRow(
                                        "Speculum light", "Shines down the canal",
                                        speculumLightOn, "toggle_blossom_speculum_light", compact = true
                                    ) {
                                        speculumLightOn = !speculumLightOn
                                        tap()
                                    }
                                }
                                VulvaBetaToggleRow(
                                    "Vibrator", "Press and hold its end, then drag to slide it in. Double-tap it to start or stop it",
                                    canalToy == BlossomCanalToyBuilder.VIBRATOR, "toggle_blossom_vibrator", compact = true
                                ) {
                                    if (canalToy == BlossomCanalToyBuilder.VIBRATOR) {
                                        canalToy = BlossomCanalToyBuilder.NONE
                                    } else {
                                        canalToy = BlossomCanalToyBuilder.VIBRATOR
                                        showSpeculum = false
                                        showExperimentalLegs = true
                                    }
                                    tap()
                                }
                                if (canalToy == BlossomCanalToyBuilder.VIBRATOR) {
                                    VulvaBetaToggleRow(
                                        "Vibrating", "Or double-tap the vibrator",
                                        vibratorOn, "toggle_blossom_vibration", compact = true
                                    ) {
                                        vibratorOn = !vibratorOn
                                        tap()
                                    }
                                }
                                VulvaBetaToggleRow(
                                    "Dildo", "Purple, shaped like a penis. Press and hold its base, then drag to slide it in",
                                    canalToy == BlossomCanalToyBuilder.DILDO, "toggle_blossom_dildo", compact = true
                                ) {
                                    if (canalToy == BlossomCanalToyBuilder.DILDO) {
                                        canalToy = BlossomCanalToyBuilder.NONE
                                    } else {
                                        canalToy = BlossomCanalToyBuilder.DILDO
                                        showSpeculum = false
                                        showExperimentalLegs = true
                                    }
                                    tap()
                                }
                                VulvaBetaToggleRow(
                                    "Penis", "Lifelike. It hovers just in front of her: press and hold its base, then drag to slide it in (push on to reach her cervix). Thrust quickly and the phone hums stronger as he gets close; he comes when you push in (up to five times)",
                                    canalToy == BlossomCanalToyBuilder.PENIS, "toggle_blossom_penis", compact = true
                                ) {
                                    if (canalToy == BlossomCanalToyBuilder.PENIS) {
                                        canalToy = BlossomCanalToyBuilder.NONE
                                    } else {
                                        canalToy = BlossomCanalToyBuilder.PENIS
                                        showSpeculum = false
                                        showExperimentalLegs = true
                                    }
                                    tap()
                                }
                                VulvaBetaToggleRow(
                                    "Tampon", "Press and hold its string, then drag to slide it in or out",
                                    canalToy == BlossomCanalToyBuilder.TAMPON, "toggle_blossom_tampon", compact = true
                                ) {
                                    if (canalToy == BlossomCanalToyBuilder.TAMPON) {
                                        canalToy = BlossomCanalToyBuilder.NONE
                                    } else {
                                        canalToy = BlossomCanalToyBuilder.TAMPON
                                        showSpeculum = false
                                        showExperimentalLegs = true
                                    }
                                    tap()
                                }
                            } else {
                                VulvaBetaToggleRow(
                                    "Bra", "Puts a fitted bra on Blossom, or takes it off",
                                    showBra, "toggle_blossom_bra", compact = true
                                ) {
                                    showBra = !showBra
                                    tap()
                                }
                            }
                        }
                    }
                }

                // Floating Movements Sub-Menu Overlay (v47.0: independent Left & Right arm poses + eyes + quick poses)
                androidx.compose.animation.AnimatedVisibility(
                    visible = showMovementsMenu && showExperimentalLegs,
                    enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.95f),
                    exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.96f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 58.dp, end = 8.dp, start = 12.dp, bottom = 8.dp)
                ) {
                    val moveScroll = rememberScrollState()
                    val moveScrollBlocker = remember {
                        object : NestedScrollConnection {
                            override fun onPostScroll(
                                consumed: Offset,
                                available: Offset,
                                source: NestedScrollSource
                            ): Offset = available

                            override suspend fun onPostFling(
                                consumed: Velocity,
                                available: Velocity
                            ): Velocity = available
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .widthIn(max = 248.dp)
                            .heightIn(max = 264.dp)
                            .nestedScroll(moveScrollBlocker)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            )
                            .testTag("movements_floating_panel"),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF221318).copy(alpha = 0.84f),
                        border = androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        ),
                        shadowElevation = 6.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Actions",
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.5.sp, lineHeight = 14.sp),
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFFFEDF1)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                if (allFoursMode) {
                                                    resetLegs()
                                                } else {
                                                    setTwoHandSpreadActive(false)
                                                    releaseBackArms()
                                                    straightenLyingBack()
                                                    lowerLegs()
                                                    leftArmPose = BlossomArmPose.REST
                                                    rightArmPose = BlossomArmPose.REST
                                                    setLegExtension(leftTarget = 0f, rightTarget = 0f)
                                                }
                                                eyesHeldClosed = false
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            }
                                            .testTag("movements_relax_all")
                                            .semantics {
                                                contentDescription = if (allFoursMode) {
                                                    "Center knees and open eyes"
                                                } else {
                                                    "Relax all arm movements, bend legs to rest, and open eyes"
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f))
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "Relax All",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .clickable { showMovementsMenu = false }
                                            .testTag("movements_close_button")
                                            .semantics { contentDescription = "Close Actions menu" },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = null,
                                            tint = Color(0xFFFFDCE3),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(moveScroll)
                                    .padding(top = 6.dp, bottom = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // Her legs follow the all-fours sliders; the alpha position she is in, if any.
                                val legsAdjusted = allFoursMode && vulvaRealism.pelvisJoint && vulvaRealism.freePose
                                val alphaPosition = freeLegPose.position.takeIf { legsAdjusted && it != FreePosition.ALL_FOURS }
                                Text(
                                    text = "Position",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFE7BDC6)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    MovementChoicePill(
                                        label = "On Back",
                                        selected = !allFoursMode,
                                        tag = "movements_position_on_back",
                                        onClick = {
                                            choosePosition(allFours = false)
                                            if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    MovementChoicePill(
                                        label = "All Fours",
                                        selected = allFoursMode && alphaPosition == null,
                                        tag = "movements_position_all_fours",
                                        onClick = {
                                            choosePosition(allFours = true)
                                            if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                if (freeMovementAlpha) {
                                    AlphaPositionPicker(
                                        selected = alphaPosition,
                                        onSelect = {
                                            chooseAlphaPosition(it)
                                            if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                        }
                                    )
                                }
                                LegControlsPanel(
                                    allFoursMode = allFoursMode,
                                    alpha = freeMovementAlpha,
                                    pose = if (legsAdjusted) freeLegPose else LegControls.start(leftLegSpread.targetValue, rightLegSpread.targetValue),
                                    onBackLegs = {
                                        OnBackLegs(
                                            leftLegExtend.value, rightLegExtend.value,
                                            0.5f * (leftLegSpread.value + rightLegSpread.value), frogLegs.value
                                        )
                                    },
                                    onPose = { poseLegs(it) },
                                    onOnBackLegs = {
                                        if (it.apart != 0.5f * (leftLegSpread.value + rightLegSpread.value)) setOnBackApart(it.apart)
                                        else setOnBackLegs(it)
                                    },
                                    onReset = {
                                        resetLegs()
                                        if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                    },
                                    onBackBody = object : BackAndArmsControls {
                                        override var back: LyingBack
                                            get() = sessionState.lyingBack ?: LyingBack()
                                            set(to) = bendLyingBack(to)
                                        override fun arm(side: Float) = sessionState.backArm(side < 0f)?.arm
                                        override fun setArm(side: Float, to: FreeArm) {
                                            val held = sessionState.backArm(side < 0f) ?: return
                                            if (held.share == 1f) applyArm(side < 0f, held.copy(arm = to), null) else if (!peakPreEventActive && !peakEpisodeActive) {
                                                sessionState.setBackArm(side < 0f, held.copy(arm = to))
                                                freeBackArm(side < 0f)
                                            }
                                        }
                                        override fun resting(side: Float) = !blossomSpreadPoseActive && sessionState.backArm(side < 0f) == null &&
                                            (if (side < 0f) leftArmPose else rightArmPose) == BlossomArmPose.REST
                                        override fun free(side: Float) = freeBackArm(side < 0f)
                                        override fun rest(side: Float) = setSideArmPose(side < 0f, BlossomArmPose.REST)
                                        override fun raise(side: Float) = if (side < 0f) sessionState.leftLegRaise else sessionState.rightLegRaise
                                        override fun setRaise(side: Float, to: Float) =
                                            if (side < 0f) raiseLegs(to, sessionState.rightLegRaise) else raiseLegs(sessionState.leftLegRaise, to)
                                    }
                                )

                                Text(
                                    text = "Quick Poses",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFE7BDC6)
                                )
                                if (allFoursMode) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        MovementChoicePill(
                                            label = if (eyesHeldClosed) "Eyes: Closed" else "Eyes: Open",
                                            selected = eyesHeldClosed,
                                            tag = "movements_toggle_eyes",
                                            onClick = {
                                                eyesHeldClosed = !eyesHeldClosed
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        MovementChoicePill(
                                            label = if (urinating) "Urinating" else "Urinate",
                                            selected = urinating,
                                            tag = "movements_urinate",
                                            onClick = {
                                                urinating = !urinating
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        MovementChoicePill(
                                            label = when {
                                                !creampieActive -> "Creampie"
                                                creampieLoadCount > 1 -> "Creampie (x$creampieLoadCount)"
                                                else -> "Creampie (On)"
                                            },
                                            selected = creampieActive,
                                            tag = "movements_creampie",
                                            onClick = {
                                                creampieActive = !creampieActive
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.weight(1f))
                                    }

                                    if (alphaPosition == null) {
                                        Text(
                                            text = "Kneeling Stance",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFFE7BDC6)
                                        )
                                        MovementChoicePill(
                                            label = "Extended arms",
                                            selected = sessionState.supportLevel == 1f,
                                            tag = "movements_extended_arms",
                                            onClick = { sessionState.supportLevel = if (sessionState.supportLevel == 1f) 0f else 1f },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        MovementChoicePill(
                                            label = "Rest on forearms",
                                            selected = sessionState.supportLevel == -1f,
                                            tag = "movements_forearms",
                                            onClick = { sessionState.supportLevel = if (sessionState.supportLevel == -1f) 0f else -1f },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        MovementChoicePill(
                                            label = "Tuck toes",
                                            selected = sessionState.toesTucked && !legsAdjusted,
                                            tag = "movements_tuck_toes",
                                            onClick = {
                                                // Her feet follow the leg sliders while those are in use.
                                                sessionState.toesTucked = legsAdjusted || !sessionState.toesTucked
                                                stopAdjustingLegs()
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        val kneesNarrow = !legsAdjusted && leftLegSpread.targetValue < -0.18f && rightLegSpread.targetValue < -0.18f
                                        val kneesWide = !legsAdjusted && leftLegSpread.targetValue > 0.25f && rightLegSpread.targetValue > 0.25f
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            MovementChoicePill(
                                                label = "Narrow Knees",
                                                selected = kneesNarrow,
                                                tag = "movements_knees_narrow",
                                                onClick = {
                                                    val target = if (kneesNarrow) 0f else BlossomLegIkRig.ALL_FOURS_MIN_LEG_SPREAD
                                                    stopAdjustingLegs()
                                                    val stanceSpec = tween<Float>(durationMillis = 520, easing = FastOutSlowInEasing)
                                                    coroutineScope.launch { leftLegSpread.animateTo(target, stanceSpec) }
                                                    coroutineScope.launch { rightLegSpread.animateTo(target, stanceSpec) }
                                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                                },
                                                modifier = Modifier.weight(1f)
                                            )
                                            MovementChoicePill(
                                                label = "Wide Knees",
                                                selected = kneesWide,
                                                tag = "movements_knees_wide",
                                                onClick = {
                                                    val target = if (kneesWide) 0f else BlossomLegIkRig.ALL_FOURS_MAX_LEG_SPREAD
                                                    stopAdjustingLegs()
                                                    val stanceSpec = tween<Float>(durationMillis = 520, easing = FastOutSlowInEasing)
                                                    coroutineScope.launch { leftLegSpread.animateTo(target, stanceSpec) }
                                                    coroutineScope.launch { rightLegSpread.animateTo(target, stanceSpec) }
                                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                                },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        Text(
                                            text = "Drag either arm up or down to change height. Release to hold. Drag knees sideways to adjust stance. Drag either foot toward the knees to tuck both feet or away to release.",
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp, lineHeight = 12.sp),
                                            color = Color(0xFFE7BDC6).copy(alpha = 0.82f),
                                            modifier = Modifier.padding(top = 2.dp)
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        MovementChoicePill(
                                            label = "2-Hand Spread",
                                            selected = blossomSpreadPoseActive,
                                            tag = "movements_two_hand_spread",
                                            onClick = {
                                                setTwoHandSpreadActive(!blossomSpreadPoseActive)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        MovementChoicePill(
                                            label = if (eyesHeldClosed) "Eyes: Closed" else "Eyes: Open",
                                            selected = eyesHeldClosed,
                                            tag = "movements_toggle_eyes",
                                            onClick = {
                                                eyesHeldClosed = !eyesHeldClosed
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        MovementChoicePill(
                                            label = if (clitoralRubActive) "Clitoral Rub (On)" else "Clitoral Rub",
                                            selected = clitoralRubActive,
                                            tag = "movements_clitoral_rub",
                                            onClick = {
                                                setClitoralRubActive(!clitoralRubActive)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        MovementChoicePill(
                                            label = if (urinating) "Urinating" else "Urinate",
                                            selected = urinating,
                                            tag = "movements_urinate",
                                            onClick = {
                                                urinating = !urinating
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        // Tapping it again wipes it away.
                                        MovementChoicePill(
                                            label = when {
                                                !creampieActive -> "Creampie"
                                                creampieLoadCount > 1 -> "Creampie (x$creampieLoadCount)"
                                                else -> "Creampie (On)"
                                            },
                                            selected = creampieActive,
                                            tag = "movements_creampie",
                                            onClick = {
                                                creampieActive = !creampieActive
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.weight(1f))
                                    }

                                    Text(
                                        text = "Left Arm",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFE7BDC6)
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        MovementChoicePill(
                                            label = "Rest",
                                            selected = !blossomSpreadPoseActive && leftArmPose == BlossomArmPose.REST && leftBackArm == null,
                                            tag = "movements_left_rest",
                                            onClick = {
                                                setSideArmPose(isLeft = true, BlossomArmPose.REST)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        MovementChoicePill(
                                            label = "V-Spread",
                                            selected = leftArmPose == BlossomArmPose.SPREAD_LABIA_1H_V ||
                                                leftArmPose == BlossomArmPose.SPREAD_LABIA_2H,
                                            tag = "movements_left_v_spread",
                                            onClick = {
                                                val next = if (leftArmPose == BlossomArmPose.SPREAD_LABIA_1H_V ||
                                                    leftArmPose == BlossomArmPose.SPREAD_LABIA_2H
                                                ) {
                                                    BlossomArmPose.REST
                                                } else {
                                                    BlossomArmPose.SPREAD_LABIA_1H_V
                                                }
                                                setSideArmPose(isLeft = true, next)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        MovementChoicePill(
                                            label = "Grab Breast",
                                            selected = leftArmPose == BlossomArmPose.GRAB_BREAST,
                                            tag = "movements_left_grab_breast",
                                            onClick = {
                                                val next = if (leftArmPose == BlossomArmPose.GRAB_BREAST) {
                                                    BlossomArmPose.REST
                                                } else {
                                                    BlossomArmPose.GRAB_BREAST
                                                }
                                                setSideArmPose(isLeft = true, next)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        MovementChoicePill(
                                            label = "Over Mouth",
                                            selected = leftArmPose == BlossomArmPose.HAND_OVER_MOUTH,
                                            tag = "movements_left_hand_over_mouth",
                                            onClick = {
                                                val next = if (leftArmPose == BlossomArmPose.HAND_OVER_MOUTH) {
                                                    BlossomArmPose.REST
                                                } else {
                                                    BlossomArmPose.HAND_OVER_MOUTH
                                                }
                                                setSideArmPose(isLeft = true, next)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        MovementChoicePill(
                                            label = "Upper Chest",
                                            selected = leftArmPose == BlossomArmPose.UPPER_CHEST_REST,
                                            tag = "movements_left_upper_chest",
                                            onClick = {
                                                val next = if (leftArmPose == BlossomArmPose.UPPER_CHEST_REST) {
                                                    BlossomArmPose.REST
                                                } else {
                                                    BlossomArmPose.UPPER_CHEST_REST
                                                }
                                                setSideArmPose(isLeft = true, next)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        MovementChoicePill(
                                            label = "Clit Rub",
                                            selected = leftArmPose == BlossomArmPose.RUB_CLITORIS,
                                            tag = "movements_left_clit_rub",
                                            onClick = {
                                                val next = if (leftArmPose == BlossomArmPose.RUB_CLITORIS) {
                                                    BlossomArmPose.REST
                                                } else {
                                                    BlossomArmPose.RUB_CLITORIS
                                                }
                                                setSideArmPose(isLeft = true, next)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    Text(
                                        text = "Right Arm",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFE7BDC6)
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        MovementChoicePill(
                                            label = "Rest",
                                            selected = !blossomSpreadPoseActive && rightArmPose == BlossomArmPose.REST && rightBackArm == null,
                                            tag = "movements_right_rest",
                                            onClick = {
                                                setSideArmPose(isLeft = false, BlossomArmPose.REST)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        MovementChoicePill(
                                            label = "V-Spread",
                                            selected = rightArmPose == BlossomArmPose.SPREAD_LABIA_1H_V ||
                                                rightArmPose == BlossomArmPose.SPREAD_LABIA_2H,
                                            tag = "movements_right_v_spread",
                                            onClick = {
                                                val next = if (rightArmPose == BlossomArmPose.SPREAD_LABIA_1H_V ||
                                                    rightArmPose == BlossomArmPose.SPREAD_LABIA_2H
                                                ) {
                                                    BlossomArmPose.REST
                                                } else {
                                                    BlossomArmPose.SPREAD_LABIA_1H_V
                                                }
                                                setSideArmPose(isLeft = false, next)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        MovementChoicePill(
                                            label = "Grab Breast",
                                            selected = rightArmPose == BlossomArmPose.GRAB_BREAST,
                                            tag = "movements_right_grab_breast",
                                            onClick = {
                                                val next = if (rightArmPose == BlossomArmPose.GRAB_BREAST) {
                                                    BlossomArmPose.REST
                                                } else {
                                                    BlossomArmPose.GRAB_BREAST
                                                }
                                                setSideArmPose(isLeft = false, next)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        MovementChoicePill(
                                            label = "Over Mouth",
                                            selected = rightArmPose == BlossomArmPose.HAND_OVER_MOUTH,
                                            tag = "movements_right_hand_over_mouth",
                                            onClick = {
                                                val next = if (rightArmPose == BlossomArmPose.HAND_OVER_MOUTH) {
                                                    BlossomArmPose.REST
                                                } else {
                                                    BlossomArmPose.HAND_OVER_MOUTH
                                                }
                                                setSideArmPose(isLeft = false, next)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        MovementChoicePill(
                                            label = "Upper Chest",
                                            selected = rightArmPose == BlossomArmPose.UPPER_CHEST_REST,
                                            tag = "movements_right_upper_chest",
                                            onClick = {
                                                val next = if (rightArmPose == BlossomArmPose.UPPER_CHEST_REST) {
                                                    BlossomArmPose.REST
                                                } else {
                                                    BlossomArmPose.UPPER_CHEST_REST
                                                }
                                                setSideArmPose(isLeft = false, next)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        MovementChoicePill(
                                            label = "Clit Rub",
                                            selected = rightArmPose == BlossomArmPose.RUB_CLITORIS,
                                            tag = "movements_right_clit_rub",
                                            onClick = {
                                                val next = if (rightArmPose == BlossomArmPose.RUB_CLITORIS) {
                                                    BlossomArmPose.REST
                                                } else {
                                                    BlossomArmPose.RUB_CLITORIS
                                                }
                                                setSideArmPose(isLeft = false, next)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    val leftLegIsExtended = leftLegExtend.targetValue > 0.5f
                                    val rightLegIsExtended = rightLegExtend.targetValue > 0.5f
                                    val frogLegsOn = frogLegs.targetValue > 0.5f
                                    val sitUpOn = sitUp.targetValue > 0.5f
                                    Text(
                                        text = "Legs",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFE7BDC6)
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        MovementChoicePill(
                                            label = if (leftLegIsExtended) "Bend Left" else "Extend Left",
                                            selected = leftLegIsExtended,
                                            tag = "movements_extend_left_leg",
                                            onClick = {
                                                setLegExtension(leftTarget = if (leftLegIsExtended) 0f else 1f)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        MovementChoicePill(
                                            label = if (rightLegIsExtended) "Bend Right" else "Extend Right",
                                            selected = rightLegIsExtended,
                                            tag = "movements_extend_right_leg",
                                            onClick = {
                                                setLegExtension(rightTarget = if (rightLegIsExtended) 0f else 1f)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        MovementChoicePill(
                                            label = "Extend Both",
                                            selected = leftLegIsExtended && rightLegIsExtended,
                                            tag = "movements_extend_both_legs",
                                            onClick = {
                                                setLegExtension(leftTarget = 1f, rightTarget = 1f)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        MovementChoicePill(
                                            label = "Bend Legs",
                                            selected = !leftLegIsExtended && !rightLegIsExtended && !frogLegsOn,
                                            tag = "movements_bend_both_legs",
                                            onClick = {
                                                setLegExtension(leftTarget = 0f, rightTarget = 0f)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        MovementChoicePill(
                                            label = "Frog Legs",
                                            selected = frogLegsOn,
                                            tag = "movements_frog_legs",
                                            onClick = {
                                                setFrogLegs(!frogLegsOn)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        MovementChoicePill(
                                            label = if (sitUpOn) "Lie Back" else "Sit Up",
                                            selected = sitUpOn,
                                            tag = "movements_sit_up",
                                            onClick = {
                                                setSitUp(!sitUpOn)
                                                if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Standalone Translucent Floating Camera Settings Panel (accessible independently of Orbit 3D)
                androidx.compose.animation.AnimatedVisibility(
                    visible = showCameraSettings,
                    enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.95f),
                    exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.96f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 58.dp, end = 8.dp, start = 12.dp, bottom = 8.dp)
                ) {
                    val camScroll = rememberScrollState()
                    val camPanelScrollBlocker = remember {
                        object : NestedScrollConnection {
                            override fun onPostScroll(
                                consumed: Offset,
                                available: Offset,
                                source: NestedScrollSource
                            ): Offset = available

                            override suspend fun onPostFling(
                                consumed: Velocity,
                                available: Velocity
                            ): Velocity = available
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .widthIn(max = 248.dp)
                            .heightIn(max = 265.dp)
                            .nestedScroll(camPanelScrollBlocker)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            )
                            .testTag("camera_settings_panel"),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
                        border = androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.58f)
                        ),
                        shadowElevation = 4.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .verticalScroll(camScroll),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PhotoCamera,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Camera & Viewport",
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.5.sp, lineHeight = 14.sp),
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { showCameraSettings = false }
                                        .testTag("close_camera_settings_button")
                                        .semantics { contentDescription = "Close camera settings" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Field of View",
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.5.sp),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${cameraFovDeg.roundToInt()}° · ${cameraFovPerspectiveLabel(cameraFovDeg)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "Distance-compensated framing keeps subject scale steady",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = cameraFovDeg,
                                onValueChange = { nextFov ->
                                    val clamped = nextFov.coerceIn(
                                        VulvaGlTextureView.MIN_FOV_DEG,
                                        VulvaGlTextureView.MAX_FOV_DEG
                                    )
                                    cameraFovDeg = clamped
                                    coroutineScope.launch { camFovDeg.snapTo(clamped) }
                                },
                                valueRange = VulvaGlTextureView.MIN_FOV_DEG..VulvaGlTextureView.MAX_FOV_DEG,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(28.dp)
                                    .testTag("slider_camera_fov")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val fovPresets = listOf(28f to "28° Portrait", 40f to "40° Natural", 55f to "55° Wide")
                                fovPresets.forEach { (presetFov, presetLabel) ->
                                    val selected = abs(cameraFovDeg - presetFov) < 1.5f
                                    MovementChoicePill(
                                        label = presetLabel,
                                        selected = selected,
                                        tag = "camera_fov_preset_${presetFov.roundToInt()}",
                                        onClick = {
                                            cameraFovDeg = presetFov
                                            coroutineScope.launch {
                                                camFovDeg.animateTo(
                                                    presetFov,
                                                    spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)
                                                )
                                            }
                                            if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        responsiveCameraFraming = !responsiveCameraFraming
                                        if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                    }
                                    .padding(vertical = 2.dp)
                                    .testTag("toggle_responsive_camera_framing"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = "Responsive framing",
                                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.5.sp),
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (hasManualCameraAdjustment) {
                                            "Paused while manual orbit/pan is active"
                                        } else {
                                            "Adapts to orientation, foldables & UI overlays"
                                        },
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = responsiveCameraFraming,
                                    onCheckedChange = { enabled ->
                                        responsiveCameraFraming = enabled
                                        if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                    },
                                    modifier = Modifier.scale(0.76f)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.90f))
                                    .clickable {
                                        resetCamera()
                                        if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("button_reset_camera")
                                    .semantics { contentDescription = "Reset camera position, zoom, and field of view" },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.RestartAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Reset Camera",
                                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                // Orbit 3D toggle: icon-only button in the viewport's bottom-right corner
                // (raised above the Talk input pill when Talk is on)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 8.dp, bottom = if (talkAlphaEnabled) 84.dp else 8.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (isOrbitMode) {
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.92f)
                            } else {
                                Color(0xFF1D1416).copy(alpha = 0.78f)
                            }
                        )
                        .border(width = 1.dp, color = Color.White.copy(alpha = 0.22f), shape = CircleShape)
                        .toggleable(value = isOrbitMode, role = Role.Switch) { on ->
                            isOrbitMode = on
                            if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                        }
                        .testTag("toggle_3d_orbit_mode")
                        .semantics {
                            contentDescription = "Orbit 3D camera: drag to rotate the view instead of touching tissue"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.ViewInAr,
                        contentDescription = null,
                        tint = if (isOrbitMode) MaterialTheme.colorScheme.onSecondary else Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Opt-in Alpha overlay: minimal floating speech bubble + compact input pill
                if (talkAlphaEnabled) {
                    BlossomTalkOverlayHost(
                        sessionState = sessionState,
                        talkState = talkState,
                        voiceEnabled = talkVoiceEnabled,
                        onSendMessage = onSendTalkMessage,
                        onRetry = onRetryTalkMessage,
                        onDismissBubble = onDismissTalkBubble,
                        onToggleVoice = onToggleTalkVoice,
                        onListeningChanged = onSetTalkListening,
                        onSpeakingChanged = onSetTalkSpeaking,
                        onShowNotice = onShowTalkNotice,
                        talkLlmProvider = talkLlmProvider,
                        openAiKeyStatus = openAiKeyStatus,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Row 1: 3D Motion, Pose & Studio Controls (separate from Camera Views)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("controls_action_row")
        ) {
            item {
                val cameraCustomized = abs(cameraFovDeg - VulvaGlTextureView.DEFAULT_FOV_DEG) > 0.5f ||
                    hasManualCameraAdjustment
                FilterChip(
                    selected = showCameraSettings || cameraCustomized,
                    onClick = {
                        val nextOpen = !showCameraSettings
                        showCameraSettings = nextOpen
                        if (nextOpen) {
                            showBetaMenu = false
                            showMovementsMenu = false
                            showItemsMenu = false
                        }
                        if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                    },
                    modifier = Modifier.testTag("toggle_camera_settings_menu"),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.PhotoCamera,
                            contentDescription = "Open camera field of view, responsive framing, and reset controls",
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = if (abs(cameraFovDeg - VulvaGlTextureView.DEFAULT_FOV_DEG) > 0.5f) {
                                "Camera (${cameraFovDeg.roundToInt()}°)"
                            } else {
                                "Camera"
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }

            if (showExperimentalLegs) {
                item {
                    val activeMoves =
                        (if (allFoursMode) 1 else 0) +
                            (if (!allFoursMode && (leftArmPose != BlossomArmPose.REST || leftBackArm != null) && !blossomSpreadPoseActive) 1 else 0) +
                            (if (!allFoursMode && (rightArmPose != BlossomArmPose.REST || rightBackArm != null) && !blossomSpreadPoseActive) 1 else 0) +
                            (if (!allFoursMode && leftLegExtend.targetValue > 0.5f) 1 else 0) +
                            (if (!allFoursMode && rightLegExtend.targetValue > 0.5f) 1 else 0) +
                            (if (eyesHeldClosed) 1 else 0)
                    FilterChip(
                        selected = showMovementsMenu || activeMoves > 0,
                        onClick = {
                            val nextOpen = !showMovementsMenu
                            showMovementsMenu = nextOpen
                            if (nextOpen) {
                                showBetaMenu = false
                                showCameraSettings = false
                                showItemsMenu = false
                            }
                            if (hapticsEnabled) {
                                hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                            }
                        },
                        modifier = Modifier.testTag("toggle_movements_menu"),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.AccessibilityNew,
                                contentDescription = "Open Blossom arm and pose Actions menu",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = if (activeMoves > 0) "Actions ($activeMoves)" else "Actions",
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }

            item {
                val itemsActive = (if (showButtPlug) 1 else 0) + (if (showSpeculum) 1 else 0) +
                    (if (canalToy != BlossomCanalToyBuilder.NONE) 1 else 0)
                FilterChip(
                    selected = showItemsMenu || itemsActive > 0,
                    onClick = {
                        val nextOpen = !showItemsMenu
                        showItemsMenu = nextOpen
                        if (nextOpen) {
                            showBetaMenu = false
                            showCameraSettings = false
                            showMovementsMenu = false
                        }
                        if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                    },
                    modifier = Modifier.testTag("toggle_items_menu"),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "Open the Items menu: butt plug, speculum, vibrator, dildo and tampon, and clothing",
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = if (itemsActive > 0) "Items ($itemsActive)" else "Items",
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }

            item {
                FilterChip(
                    selected = dramaticSideLight,
                    onClick = { dramaticSideLight = !dramaticSideLight },
                    modifier = Modifier.testTag("toggle_3d_side_light"),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.WbSunny,
                            contentDescription = "Switch studio lighting angle",
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(if (dramaticSideLight) "Side Light" else "Exam Light") }
                )
            }

            item {
                FilterChip(
                    selected = showExperimentalLegs,
                    onClick = {
                        val nextLegs = !showExperimentalLegs
                        showExperimentalLegs = nextLegs
                        if (nextLegs) {
                            animateToPreset(CameraAnglePreset.FULL_LEGS, legsEnabled = true, allFours = allFoursMode)
                        } else {
                            allFoursMode = false
                            setTwoHandSpreadActive(false)
                            leftArmPose = BlossomArmPose.REST
                            rightArmPose = BlossomArmPose.REST
                            leftArmFromPose = BlossomArmPose.REST
                            rightArmFromPose = BlossomArmPose.REST
                            clearBackArms()
                            clearLyingBack()
                            clearLegRaises()
                            showMovementsMenu = false
                            eyesHeldClosed = false
                            over100AudioArmed = false
                            peakAudioEngine.stop()
                            clitoralRubRadiusScaleState.floatValue = 0f
                            coroutineScope.launch {
                                selfSpreadPose.snapTo(0f)
                                leftArmProgress.snapTo(0f)
                                rightArmProgress.snapTo(0f)
                                leftArmTransition.snapTo(1f)
                                rightArmTransition.snapTo(1f)
                            }
                            animateToPreset(CameraAnglePreset.EXAM_FRONT, legsEnabled = false, allFours = false)
                        }
                    },
                    modifier = Modifier.testTag("toggle_3d_experimental_legs"),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Science,
                            contentDescription = "Toggle Blossom's full reclining lower body and draped exam cushion",
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(if (showExperimentalLegs) "Full Body: On" else "Full Body: Off") }
                )
            }
        }

        // Row 2: Dedicated Camera View Presets Row
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("camera_views_row")
        ) {
            val visiblePresets = if (showExperimentalLegs) {
                CameraAnglePreset.entries
            } else {
                CameraAnglePreset.entries.filter { it != CameraAnglePreset.UPPER_BODY && it != CameraAnglePreset.FACE_CLOSE }
            }
            items(visiblePresets) { preset ->
                val selected = activePreset == preset
                val chipLabel = when {
                    preset == CameraAnglePreset.FULL_LEGS && showExperimentalLegs -> "Full Body"
                    preset == CameraAnglePreset.UPPER_BODY && showExperimentalLegs && allFoursMode -> "Side View"
                    else -> preset.label
                }
                FilterChip(
                    selected = selected,
                    onClick = { animateToPreset(preset) },
                    modifier = Modifier.testTag("camera_preset_${preset.name.lowercase()}"),
                    label = { Text(chipLabel) }
                )
            }
        }

        // Single-line compact Eye / Hair / Skin color selectors (swatch strip stays hidden until tapped)
        var expandedColorPicker by remember { mutableStateOf<String?>(null) }
        val activeColorPicker = if (!showExperimentalLegs && expandedColorPicker != "skin") {
            null
        } else {
            expandedColorPicker
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("blossom_color_pickers_row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showExperimentalLegs) {
                BlossomCompactColorButton(
                    label = "Eye",
                    selectedColorName = eyeColor.name,
                    isExpanded = activeColorPicker == "eye",
                    testTag = "blossom_eye_color_picker_toggle",
                    onClick = {
                        expandedColorPicker = if (expandedColorPicker == "eye") null else "eye"
                        if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(eyeColor.limbalRing)
                            .border(
                                width = if (activeColorPicker == "eye") 2.dp else 1.dp,
                                color = if (activeColorPicker == "eye") {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(19.dp)
                                .clip(CircleShape)
                                .background(eyeColor.irisBase),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(eyeColor.irisInner),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF0A0A0D))
                                )
                            }
                        }
                    }
                }

                BlossomCompactColorButton(
                    label = "Hair",
                    selectedColorName = hairStyle.name,
                    isExpanded = activeColorPicker == "hair",
                    testTag = "blossom_hair_color_picker_toggle",
                    onClick = {
                        expandedColorPicker = if (expandedColorPicker == "hair") null else "hair"
                        if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(hairStyle.baseColor)
                            .border(
                                width = if (activeColorPicker == "hair") 2.dp else 1.dp,
                                color = if (activeColorPicker == "hair") {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(hairStyle.highlightColor)
                        )
                    }
                }
            }

            BlossomCompactColorButton(
                label = "Skin",
                selectedColorName = tone.name,
                isExpanded = activeColorPicker == "skin",
                testTag = "blossom_skin_color_picker_toggle",
                onClick = {
                    expandedColorPicker = if (expandedColorPicker == "skin") null else "skin"
                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                },
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(tone.skinMid)
                        .border(
                            width = if (activeColorPicker == "skin") 2.dp else 1.dp,
                            color = if (activeColorPicker == "skin") {
                                MaterialTheme.colorScheme.primary
                            } else {
                                tone.creaseShadow.copy(alpha = 0.45f)
                            },
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(tone.mucosaMid)
                    )
                }
            }
        }

        AnimatedVisibility(visible = activeColorPicker != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("blossom_color_picker_tray"),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = when (activeColorPicker) {
                                "eye" -> "Eye color · ${eyeColor.name}"
                                "hair" -> "Hair color · ${hairStyle.name}"
                                else -> "Skin color · ${tone.name}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(
                            onClick = { expandedColorPicker = null },
                            modifier = Modifier.testTag("blossom_color_picker_close")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close color selector",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    when (activeColorPicker) {
                        "eye" -> LazyRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            itemsIndexed(BlossomEyeColors) { index, style ->
                                val selected = index == eyeColorIndex
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .testTag("blossom_eye_swatch_$index")
                                        .semantics {
                                            contentDescription = "Select ${style.name} eye color"
                                        }
                                        .clickable {
                                            eyeColorIndex = index
                                            if (hapticsEnabled) {
                                                hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(style.limbalRing)
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(style.irisBase),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(12.dp)
                                                    .clip(CircleShape)
                                                    .background(style.irisInner),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0xFF0A0A0D))
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        "hair" -> LazyRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            itemsIndexed(BlossomHairStyles) { index, style ->
                                val selected = index == hairStyleIndex
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .testTag("blossom_hair_swatch_$index")
                                        .semantics {
                                            contentDescription = "Select ${style.name} hair color"
                                        }
                                        .clickable {
                                            hairStyleIndex = index
                                            if (hapticsEnabled) {
                                                hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(style.baseColor)
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(style.highlightColor)
                                        )
                                    }
                                }
                            }
                        }

                        "skin" -> LazyRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            itemsIndexed(VulvaToneStyles) { index, style ->
                                val selected = index == toneIndex
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .testTag("vulva_tone_swatch_$index")
                                        .semantics {
                                            contentDescription = "Select ${style.name} skin tone"
                                        }
                                        .clickable {
                                            onSelectTone(index)
                                            if (hapticsEnabled) {
                                                hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(style.skinMid)
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) MaterialTheme.colorScheme.primary else style.creaseShadow.copy(alpha = 0.45f),
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(style.mucosaMid)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showExperimentalLegs) {
            // Live Breast Size Slider (Petite -> Medium -> Full)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val sizeLabel = when {
                    breastSize < 0.30f -> "Petite"
                    breastSize > 0.72f -> "Full"
                    else -> "Medium"
                }
                Text(
                    text = "Breast size · $sizeLabel",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = breastSize,
                    onValueChange = { breastSize = it },
                    valueRange = 0f..1f,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("blossom_breast_size_slider")
                        .semantics {
                            contentDescription = "Adjust breast size, currently $sizeLabel"
                        }
                )
            }
        }

        // Live Pubic Hair Slider (Shaven -> Trimmed -> Natural [default] -> Full -> Very Bushy)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val hairDensityLabel = when {
                pubicHairAmount < 0.06f -> "Shaven"
                pubicHairAmount < 0.28f -> "Trimmed"
                pubicHairAmount < 0.62f -> "Natural"
                pubicHairAmount < 0.84f -> "Full"
                else -> "Very Bushy"
            }
            Text(
                text = "Pubic hair · $hairDensityLabel",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = pubicHairAmount,
                onValueChange = { pubicHairAmount = it },
                valueRange = 0f..1f,
                modifier = Modifier
                    .weight(1f)
                    .testTag("blossom_pubic_hair_slider")
                    .semantics {
                        contentDescription = "Adjust pubic hair amount, currently $hairDensityLabel"
                    }
            )
        }

        // Gated behind Settings -> Show Advanced Rendering Options
        if (showAdvancedRenderingOptions) {
            HorizontalDivider(
                modifier = Modifier.padding(top = 2.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showAdvancedRendering = !showAdvancedRendering }
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                        .testTag("advanced_rendering_toggle")
                        .semantics {
                            contentDescription = if (showAdvancedRendering) {
                                "Collapse advanced rendering options"
                            } else {
                                "Expand advanced rendering options"
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (legacyVulvaMode) "Advanced rendering · Legacy active" else "Advanced rendering",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = if (showAdvancedRendering) Icons.Filled.KeyboardArrowUp else Icons.Filled.ArrowDropDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                AnimatedVisibility(visible = showAdvancedRendering) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable {
                                    legacyVulvaMode = !legacyVulvaMode
                                    if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                .testTag("toggle_legacy_vulva")
                                .semantics {
                                    contentDescription = "Legacy vulva, ${if (legacyVulvaMode) "enabled" else "disabled"}. Use the original pre-Beta v1 appearance."
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Legacy vulva",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Use original pre-Beta v1 vulva, seam, neck, and hair appearance",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = legacyVulvaMode,
                                onCheckedChange = null
                            )
                        }
                    }
                }
            }
        }

        // Bottom row: voice toggle and voice actress credit / clip set selector
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("accessory_toggles_row")
        ) {
            item {
                FilterChip(
                    selected = peakAudioEnabled,
                    onClick = {
                        val nextAudio = !peakAudioEnabled
                        peakAudioEnabled = nextAudio
                        if (!nextAudio) {
                            peakAudioEngine.stop()
                        }
                        if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                    },
                    modifier = Modifier.testTag("toggle_blossom_peak_audio"),
                    leadingIcon = {
                        Icon(
                            imageVector = if (peakAudioEnabled) {
                                Icons.AutoMirrored.Filled.VolumeUp
                            } else {
                                Icons.AutoMirrored.Filled.VolumeOff
                            },
                            contentDescription = if (peakAudioEnabled) {
                                "Mute climax vocal audio"
                            } else {
                                "Unmute climax vocal audio"
                            },
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = if (peakAudioEnabled) "Voice: On" else "Voice: Muted",
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }

            item {
                // Recorded voice set: Studio (default, credited voice actress) -> Alt (CC0) -> Mix -> Studio.
                FilterChip(
                    selected = voiceClipSet != BlossomVoiceClipSet.STUDIO,
                    onClick = {
                        voiceClipSetOrdinal = voiceClipSet.next().ordinal
                        if (hapticsEnabled) hapticsEngine.triggerTap(SensitivityTier.MODERATE)
                    },
                    enabled = peakAudioEnabled,
                    modifier = Modifier.testTag("toggle_blossom_voice_set"),
                    label = {
                        Text(
                            text = voiceClipSet.label,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }
    }
}

@Composable
private fun BlossomCompactColorButton(
    label: String,
    selectedColorName: String,
    isExpanded: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    swatchContent: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (isExpanded) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.50f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (isExpanded) 1.5.dp else 1.dp,
            color = if (isExpanded) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            }
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
            .semantics {
                contentDescription = "$label color: $selectedColorName. Tap to ${if (isExpanded) "hide" else "choose"} $label colors"
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isExpanded) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isExpanded) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.size(6.dp))
            swatchContent()
        }
    }
}

@Composable
private fun AstraBetaPanel(options: AstraOptions, update: (AstraOptions) -> Unit) {
    VulvaBetaToggleRow(
        "All Fours · release mattress pressure", "Restore back and hip volume off the mattress",
        options.unloadAllFours, "beta_astra_unload_all_fours", compact = true
    ) { update(options.copy(unloadAllFours = !options.unloadAllFours)) }
    VulvaBetaToggleRow(
        "Hands", "Blend the finger bases and thumb into the palm",
        options.hands, "beta_astra_hands", compact = true
    ) { update(options.copy(hands = !options.hands)) }
    VulvaBetaToggleRow(
        "Feet", "Blend the toe joints into the ball of the foot",
        options.feet, "beta_astra_feet", compact = true
    ) { update(options.copy(feet = !options.feet)) }
    VulvaBetaToggleRow(
        "Body realism", "Refine abdominal and limb contours, joint definition and skin shading",
        options.bodyRealism, "beta_astra_body", compact = true
    ) { update(options.copy(bodyRealism = !options.bodyRealism)) }
    VulvaBetaToggleRow(
        "Softer neck and shoulders", "Ease muscle definition while keeping the collarbones visible",
        options.softShoulders, "beta_astra_shoulders", compact = true
    ) { update(options.copy(softShoulders = !options.softShoulders)) }
    VulvaBetaToggleRow(
        "Chest blend", "Smooth the transition from the breasts to the chest and underarms",
        options.chestBlend, "beta_astra_chest_blend", compact = true
    ) { update(options.copy(chestBlend = !options.chestBlend)) }
    VulvaBetaToggleRow(
        "Breast asymmetry", "Slight differences in fullness, height and areola shape",
        options.asymmetry, "beta_astra_asymmetry", compact = true
    ) { update(options.copy(asymmetry = !options.asymmetry)) }
    VulvaBetaToggleRow(
        "Softer face", "Gently lift the cheeks and soften the jaw on the Refined head",
        options.face, "beta_astra_face", compact = true
    ) { update(options.copy(face = !options.face)) }
}

@Composable
private fun BetaMenuTabPill(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.90f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.50f)
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .testTag(tag)
            .semantics {
                contentDescription = "$label tab${if (selected) ", selected" else ""}"
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MovementChoicePill(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                } else {
                    Color(0xFF3A2229).copy(alpha = 0.72f)
                }
            )
            .border(
                width = 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                } else {
                    Color.White.copy(alpha = 0.14f)
                },
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag(tag)
            .semantics {
                contentDescription = "$label movement${if (selected) ", active" else ""}"
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, lineHeight = 12.sp),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                Color(0xFFF6DDE3)
            },
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BetaLabGesturePreviewSection(
    selectedRoutine: EventGestureRoutine,
    isPreviewActive: Boolean,
    canReplay: Boolean,
    statusText: String,
    isRealEventActive: Boolean,
    onSelectRoutine: (EventGestureRoutine) -> Unit,
    onPreview: () -> Unit,
    onReplay: () -> Unit,
    onStop: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = "Gesture Preview",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "Preview event hand routines without changing heart rate",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MovementChoicePill(
                    label = EventGestureRoutine.COVER_AND_RELEASE.displayLabel,
                    selected = selectedRoutine == EventGestureRoutine.COVER_AND_RELEASE,
                    tag = "beta_preview_routine_cover_release",
                    onClick = { onSelectRoutine(EventGestureRoutine.COVER_AND_RELEASE) },
                    modifier = Modifier.weight(1f)
                )
                MovementChoicePill(
                    label = EventGestureRoutine.COVER_AND_SETTLE.displayLabel,
                    selected = selectedRoutine == EventGestureRoutine.COVER_AND_SETTLE,
                    tag = "beta_preview_routine_cover_settle",
                    onClick = { onSelectRoutine(EventGestureRoutine.COVER_AND_SETTLE) },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MovementChoicePill(
                    label = EventGestureRoutine.QUIET.displayLabel,
                    selected = selectedRoutine == EventGestureRoutine.QUIET,
                    tag = "beta_preview_routine_quiet",
                    onClick = { onSelectRoutine(EventGestureRoutine.QUIET) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MovementChoicePill(
                label = "Preview",
                selected = isPreviewActive,
                tag = "beta_preview_start_button",
                onClick = { if (!isRealEventActive) onPreview() },
                modifier = Modifier.weight(1f)
            )
            MovementChoicePill(
                label = "Replay",
                selected = false,
                tag = "beta_preview_replay_button",
                onClick = { if (!isRealEventActive && canReplay) onReplay() else if (!isRealEventActive) onPreview() },
                modifier = Modifier.weight(1f)
            )
            MovementChoicePill(
                label = "Stop",
                selected = false,
                tag = "beta_preview_stop_button",
                onClick = onStop,
                modifier = Modifier.weight(1f)
            )
        }
        if (statusText.isNotBlank()) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("beta_preview_status_text")
            )
        } else if (isRealEventActive) {
            Text(
                text = "136 BPM sequence active",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** One row of the Beta Lab "Vulva realism" section. */
private class VulvaRealismRow(
    val title: String,
    val subtitle: String,
    val tag: String,
    val checked: Boolean,
    val with: (Boolean) -> VulvaRealism
)

/** Beta Lab "Vulva realism": one switch per change, so each can be tried and kept on its own. Starts on [VulvaRealism.DEFAULT]. */
@Composable
private fun VulvaRealismSection(
    realism: VulvaRealism,
    onChange: (VulvaRealism) -> Unit
) {
    Text(
        text = "Vulva realism",
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
    )
    val rows = listOf(
        VulvaRealismRow(
            "Hooded clitoris", "Smaller, rounder glans set deeper; the hood comes down over it and stays bunched above it when pulled back",
            "toggle_vr_hooded_clitoris", realism.hoodedClitoris
        ) { realism.copy(hoodedClitoris = it) },
        VulvaRealismRow(
            "Lifelike tissue", "Darker inner-labia edges, satin outer skin, a small urethral opening with a slit, a fuller rim at the vaginal opening",
            "toggle_vr_lifelike_tissue", realism.lifelikeTissue
        ) { realism.copy(lifelikeTissue = it) },
        VulvaRealismRow(
            "Spread keeps anatomy", "Spread outer labia bunch instead of flattening; inner labia stand up with a deeper groove beside them",
            "toggle_vr_spread_anatomy", realism.spreadKeepsAnatomy
        ) { realism.copy(spreadKeepsAnatomy = it) },
        VulvaRealismRow(
            "Follow-through and swelling", "Tissue springs back with a little overshoot, and the labia swell and darken with arousal",
            "toggle_vr_follow_through", realism.followThrough
        ) { realism.copy(followThrough = it) },
        VulvaRealismRow(
            "Press together", "Drag the labia inward to press them together a little past closed",
            "toggle_vr_press_together", realism.pressTogether
        ) { realism.copy(pressTogether = it) },
        VulvaRealismRow(
            "Pull under the finger", "The tissue under your finger follows it in any direction, resisting more up and down than sideways",
            "toggle_vr_pull_under_finger", realism.pullUnderFinger
        ) { realism.copy(pullUnderFinger = it) },
        VulvaRealismRow(
            "Smoother inner labia", "Inner labia rise from the vestibule as slopes, without the cliff along the left one",
            "toggle_vr_smooth_inner_labia", realism.smoothInnerLabia
        ) { realism.copy(smoothInnerLabia = it) },
        VulvaRealismRow(
            "Ruffled edges and frenulum folds", "Uneven, crinkled inner-labia edges and small folds running from under the clitoris",
            "toggle_vr_ruffled_edges", realism.ruffledEdges
        ) { realism.copy(ruffledEdges = it) },
        VulvaRealismRow(
            "Vaginal opening detail", "Uneven tissue tags around the opening, soft folds just inside, a hollow above the fourchette",
            "toggle_vr_opening_detail", realism.openingDetail
        ) { realism.copy(openingDetail = it) },
        VulvaRealismRow(
            "Closed vaginal opening", "Spreading parts the labia but the opening stays closed: a potential space, not a hole",
            "toggle_vr_closed_opening", realism.closedOpening
        ) { realism.copy(closedOpening = it) },
        VulvaRealismRow(
            "Fuller outer labia", "Plumper, rounder outer labia that roll down into the groove beside the inner labia, with darker skin and no ripple bands",
            "toggle_vr_fuller_outer_labia", realism.fullerOuterLabia
        ) { realism.copy(fullerOuterLabia = it) },
        VulvaRealismRow(
            "Legs move the labia", "Spreading her legs wide parts the labia a little; closing them presses the labia together a little",
            "toggle_vr_legs_move_labia", realism.legsMoveLabia
        ) { realism.copy(legsMoveLabia = it) },
        VulvaRealismRow(
            "Natural clitoral hood", "A broader, rounder hood with a rolled edge, and a less glassy glans in its shadow",
            "toggle_vr_natural_hood", realism.naturalHood
        ) { realism.copy(naturalHood = it) },
        VulvaRealismRow(
            "Tissue texture", "Fine grain, soft folds and uneven colour on the vestibule and inner labia; pores instead of lines on the outer labia",
            "toggle_vr_tissue_texture", realism.tissueTexture
        ) { realism.copy(tissueTexture = it) },
        VulvaRealismRow(
            "Anus detail", "Uneven radial folds and a puckered centre with a gradual darker ring, instead of an even star",
            "toggle_vr_anal_detail", realism.analDetail
        ) { realism.copy(analDetail = it) },
        VulvaRealismRow(
            "Closer resting labia", "At rest the labia sit a little closer together; a full spread still opens them as wide",
            "toggle_vr_closer_rest", realism.closerRest
        ) { realism.copy(closerRest = it) },
        VulvaRealismRow(
            "Shallower vestibule", "A shallower vestibule whose sides slope gently up to the inner labia, instead of a deep, steep-walled trench",
            "toggle_vr_shallow_vestibule", realism.shallowVestibule
        ) { realism.copy(shallowVestibule = it) },
        VulvaRealismRow(
            "Seamless inner labia", "The inner labia rise smoothly out of the vestibule floor, without a see-through band or seam line at their base",
            "toggle_vr_seamless_inner_labia", realism.seamlessInnerLabia
        ) { realism.copy(seamlessInnerLabia = it) },
        VulvaRealismRow(
            "Vestibule detail", "Branching folds fanning out from the opening, small papillae near its rim, folds round the " +
                "urethra, gland openings, fine capillaries and uneven sheen, in place of the even creases across the vestibule",
            "toggle_vr_vestibule_detail", realism.vestibuleDetail
        ) { realism.copy(vestibuleDetail = it) },
        VulvaRealismRow(
            "Vaginal canal", "Models the canal behind the opening, with folded walls and the cervix at its end. " +
                "At rest the opening is a shut slit; the canal shows only as far as it gapes, so best seen with \"Closed vaginal opening\" off",
            "toggle_vr_vaginal_canal", realism.vaginalCanal
        ) { realism.copy(vaginalCanal = it) },
        VulvaRealismRow(
            "Smooth clitoral hood", "Smooths the hood cowl across the midline and softens its rolled rim and glans drape",
            "toggle_vr_smooth_clitoral_hood", realism.smoothClitoralHood
        ) { realism.copy(smoothClitoralHood = it) },
        VulvaRealismRow(
            "Fleshy labial contours", "Gives the inner labia fuller rounded thickness toward the edges and wings, and softens the outer-labia medial roll",
            "toggle_vr_fleshy_labial_contours", realism.fleshyLabialContours
        ) { realism.copy(fleshyLabialContours = it) },
        VulvaRealismRow(
            "Organic vestibule contour", "Replaces uniform vestibule contours and longitudinal ridges with softer, asymmetric anatomical relief",
            "toggle_vr_organic_vestibule", realism.organicVestibule
        ) { realism.copy(organicVestibule = it) },
        VulvaRealismRow(
            "Seamless anatomical transitions", "Matches normals, skin tones, and feathered edges smoothly across labial roots, hood wings, and glans base",
            "toggle_vr_seamless_transitions", realism.seamlessTransitions
        ) { realism.copy(seamlessTransitions = it) },
        VulvaRealismRow(
            "Natural pubic hair", "Draws smoothly curved, unevenly clumped pubic strands without grid repetition or angular kinks",
            "toggle_vr_natural_pubic_hair", realism.naturalPubicHair
        ) { realism.copy(naturalPubicHair = it) },
        VulvaRealismRow(
            "Refined vulva shading", "Softens harsh specular glints and shadow transitions while keeping skin microtexture and pigmentation",
            "toggle_vr_refined_vulva_shading", realism.refinedVulvaShading
        ) { realism.copy(refinedVulvaShading = it) },
        VulvaRealismRow(
            "On-back exam angle", "On her back, the vulva faces down toward her feet and sits lower, just above the anus, " +
                "and the vaginal canal runs up toward her lower back, as on an exam table",
            "toggle_vr_onback_exam_angle", realism.onBackExamAngle
        ) { realism.copy(onBackExamAngle = it) },
        VulvaRealismRow(
            "All-fours pelvis on back", "On her back, her pelvis is the all-fours one (vulva, perineum, anus, cleft and " +
                "canal), tipped back down by the arch she has on all fours; the rest of her body stays as it lies. " +
                "Overrides the exam angle",
            "toggle_vr_onback_all_fours_placement", realism.onBackAllFoursPlacement
        ) { realism.copy(onBackAllFoursPlacement = it) },
        VulvaRealismRow(
            "Pelvis joint (in progress)", "One pelvis for every pose. On her back, her pelvis turns as one piece " +
                "toward her feet, and posing her legs no longer drags skin into or out of it. On all fours her pelvis " +
                "and legs stay as they are and only her trunk changes: her spine bends along its length. Work in " +
                "progress; overrides the two switches above",
            "toggle_vr_pelvis_joint", realism.pelvisJoint
        ) { realism.copy(pelvisJoint = it) }
    )
    rows.forEachIndexed { i, row ->
        if (i > 0) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
            )
        }
        VulvaBetaToggleRow(
            title = row.title,
            subtitle = row.subtitle,
            checked = row.checked,
            tag = row.tag,
            compact = true,
            onToggle = { onChange(row.with(!row.checked)) }
        )
    }
}

@Composable
private fun VulvaBetaToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    compact: Boolean = false,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 48.dp else 56.dp)
            .clickable(onClick = onToggle)
            .padding(horizontal = if (compact) 8.dp else 14.dp, vertical = if (compact) 3.dp else 8.dp)
            .testTag(tag)
            .semantics {
                contentDescription = "$title, ${if (checked) "enabled" else "disabled"}. $subtitle"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = if (compact) {
                    MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.5.sp)
                } else {
                    MaterialTheme.typography.bodyMedium
                },
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = if (compact) {
                    MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp)
                } else {
                    MaterialTheme.typography.bodySmall
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            modifier = if (compact) Modifier.scale(0.76f) else Modifier
        )
    }
}

@Composable
private fun BetaStrengthSliderRow(
    label: String,
    value: Float,
    tag: String,
    onValueChange: (Float) -> Unit
) {
    val pct = (value.coerceIn(0f, 1f) * 100f).roundToInt()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "$pct%",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onValueChange,
            valueRange = 0f..1f,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(tag)
                .semantics {
                    contentDescription = "$label, $pct percent"
                }
        )
    }
}

@Composable
private fun BetaDiagHeatmapModeSelector(
    selectedMode: Int,
    wireframeEnabled: Boolean,
    selectedStage: Int,
    tagPrefix: String,
    onSelect: (Int) -> Unit,
    onToggleWireframe: () -> Unit,
    onSelectStage: (Int) -> Unit
) {
    val modeOptions = listOf(
        BlossomLegIkRig.DIAG_MODE_EFFECTIVE_W to "Effective W",
        BlossomLegIkRig.DIAG_MODE_RAW_SDF to "Raw SDF",
        BlossomLegIkRig.DIAG_MODE_PELVIC_CORE_MASK to "Core Mask",
        BlossomLegIkRig.DIAG_MODE_DISPLACEMENT to "Displace",
        BlossomLegIkRig.DIAG_MODE_MESH_PARTS to "Mesh Parts",
        BlossomLegIkRig.DIAG_MODE_EDGE_STRAIN to "Edge Strain",
        BlossomLegIkRig.DIAG_MODE_TRI_VALIDITY to "Tri Valid",
        BlossomLegIkRig.DIAG_MODE_GLUTE_OWNERSHIP to "Glute Own",
        BlossomLegIkRig.DIAG_MODE_BOUNDARY_EDGES to "Boundary",
        BlossomLegIkRig.DIAG_MODE_AREA_STRAIN to "Area Str",
        BlossomLegIkRig.DIAG_MODE_NORMAL_DEVIATION to "Norm Dev",
        BlossomLegIkRig.DIAG_MODE_LANDMARKS_JOINTS to "Joints"
    )
    val stageOptions = listOf(
        BlossomLegIkRig.DEFORM_STAGE_FINAL to "Final",
        BlossomLegIkRig.DEFORM_STAGE_REST_SDF to "Rest SDF",
        BlossomLegIkRig.DEFORM_STAGE_SKELETAL_RAW to "Skeletal",
        BlossomLegIkRig.DEFORM_STAGE_CORE_PROTECTED to "+Core",
        BlossomLegIkRig.DEFORM_STAGE_POSE_CORRECTED to "+Pose",
        BlossomLegIkRig.DEFORM_STAGE_CONSTRAINTS to "+Constr"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        modeOptions.chunked(3).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                rowItems.forEach { (modeId, label) ->
                    val isSelected = selectedMode == modeId
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.90f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                }
                            )
                            .border(
                                width = 1.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.90f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                },
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { onSelect(modeId) }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("${tagPrefix}_$modeId")
                            .semantics {
                                contentDescription = "Diagnostic mode $label${if (isSelected) ", selected" else ""}"
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 8.sp,
                                lineHeight = 10.sp
                            ),
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1
                        )
                    }
                }
            }
        }
        // Wireframe overlay toggle
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (wireframeEnabled) {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.90f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.40f)
                    }
                )
                .border(
                    width = 1.dp,
                    color = if (wireframeEnabled) {
                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.90f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    },
                    shape = RoundedCornerShape(8.dp)
                )
                .clickable { onToggleWireframe() }
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("${tagPrefix}_wireframe")
                .semantics {
                    contentDescription = "Wireframe overlay${if (wireframeEnabled) ", enabled" else ", disabled"}"
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (wireframeEnabled) "Wireframe Edges: ON" else "Wireframe Edges: OFF",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
                fontWeight = if (wireframeEnabled) FontWeight.Bold else FontWeight.Medium,
                color = if (wireframeEnabled) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )
        }
        // Deformation pipeline stage isolation selector
        Text(
            text = "Deformation Stage Isolation",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
            modifier = Modifier.padding(top = 2.dp, start = 2.dp)
        )
        stageOptions.chunked(3).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                rowItems.forEach { (stageId, label) ->
                    val isSelected = selectedStage == stageId
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isSelected) {
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.40f)
                                }
                            )
                            .border(
                                width = 1.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.90f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                },
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { onSelectStage(stageId) }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("${tagPrefix}_stage_$stageId")
                            .semantics {
                                contentDescription = "Deformation stage $label${if (isSelected) ", selected" else ""}"
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp),
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

private fun hitTest3DVulva(
    nx: Float,
    ny: Float,
    deform: VulvaDeformationState,
    parts: List<AnatomyPart>
): AnatomyPart? {
    fun byId(id: String): AnatomyPart? = parts.firstOrNull { it.id == id }

    val vestibuleExposure = ((deform.leftInner + deform.rightInner) * 0.5f).coerceIn(0f, 1f)
    val cleftLeftEdge = 0.50f - (0.015f + deform.leftInner * 0.125f + deform.leftOuter * 0.035f)
    val cleftRightEdge = 0.50f + (0.015f + deform.rightInner * 0.125f + deform.rightOuter * 0.035f)
    val innerLeftOuterEdge = cleftLeftEdge - 0.068f
    val innerRightOuterEdge = cleftRightEdge + 0.068f

    return when {
        ny < 0.19f -> byId("ext_mons")
        ny > 0.80f -> byId("ext_perineum")
        abs(nx - 0.50f) < 0.095f && ny in 0.22f..0.40f -> {
            val hoodLowerEdgeY = 0.345f - deform.hoodRetract * 0.065f
            if (ny >= hoodLowerEdgeY) {
                byId("ext_glans")
            } else {
                byId("ext_hood")
            }
        }
        nx in cleftLeftEdge..cleftRightEdge && ny in 0.39f..0.77f -> {
            if (vestibuleExposure >= 0.16f) {
                if (ny < 0.56f) byId("ext_urethra") else byId("ext_introitus")
            } else {
                byId("ext_labia_minora")
            }
        }
        (nx in innerLeftOuterEdge..cleftLeftEdge || nx in cleftRightEdge..innerRightOuterEdge) &&
            ny in 0.30f..0.76f -> byId("ext_labia_minora")
        else -> byId("ext_labia_majora")
    }
}

private fun smoothStepPose(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Computes randomized blink wait range (min..max ms) from touch engagement stimulus [0..1]:
 *  - Rest (0.0): calm ~3.4–6.2s
 *  - Breasts / Vulva (~0.55–0.65): subtly more frequent ~1.8–3.2s
 *  - Clitoris / Clitoral Hood (1.0): noticeably more frequent ~1.1–2.1s
 */
internal fun computeBlinkIntervalRangeMs(stimulus: Float): LongRange {
    val s = stimulus.coerceIn(0f, 1f)
    val minMs = (3400f - 2300f * s).roundToInt().toLong()
    val maxMs = (6200f - 4100f * s).roundToInt().toLong()
    return minMs..maxMs
}

/** How far a knee shifts with her legs squeezed together past [spread] -0.25. */
private fun squeezedKneeShift(spread: Float): Float =
    if (spread < -0.25f) ((spread + 0.25f) / (BlossomSdfBodyBuilder.MANUAL_MIN_LEG_SPREAD + 0.25f)).coerceIn(0f, 1f) * -1.08f else 0f

/**
 * Stable bundle of all high-frequency Compose [Animatable] and touch-glow state handles used
 * by [BlossomGlViewportSync] and [Blossom3DLabelsOverlay]. Isolating `.value` reads inside those
 * focused child composables prevents 60 FPS idle/peak animations from recomposing the outer
 * controls, Beta Lab drawer, and preset bar.
 */
@Stable
private class BlossomViewportAnimatables(
    val leftOuterSpread: Animatable<Float, AnimationVector1D>,
    val rightOuterSpread: Animatable<Float, AnimationVector1D>,
    val leftInnerOpen: Animatable<Float, AnimationVector1D>,
    val rightInnerOpen: Animatable<Float, AnimationVector1D>,
    val hoodRetraction: Animatable<Float, AnimationVector1D>,
    val leftPullX: Animatable<Float, AnimationVector1D>,
    val leftPullY: Animatable<Float, AnimationVector1D>,
    val rightPullX: Animatable<Float, AnimationVector1D>,
    val rightPullY: Animatable<Float, AnimationVector1D>,
    val leftPullAnchor: Animatable<Float, AnimationVector1D>,
    val rightPullAnchor: Animatable<Float, AnimationVector1D>,
    val leftPull2X: Animatable<Float, AnimationVector1D>,
    val leftPull2Y: Animatable<Float, AnimationVector1D>,
    val rightPull2X: Animatable<Float, AnimationVector1D>,
    val rightPull2Y: Animatable<Float, AnimationVector1D>,
    val leftPull2Anchor: Animatable<Float, AnimationVector1D>,
    val rightPull2Anchor: Animatable<Float, AnimationVector1D>,
    val leftBreastX: Animatable<Float, AnimationVector1D>,
    val leftBreastY: Animatable<Float, AnimationVector1D>,
    val rightBreastX: Animatable<Float, AnimationVector1D>,
    val rightBreastY: Animatable<Float, AnimationVector1D>,
    val leftLegSpread: Animatable<Float, AnimationVector1D>,
    val rightLegSpread: Animatable<Float, AnimationVector1D>,
    val leftLegExtend: Animatable<Float, AnimationVector1D>,
    val rightLegExtend: Animatable<Float, AnimationVector1D>,
    val frogLegs: Animatable<Float, AnimationVector1D>,
    val sitUp: Animatable<Float, AnimationVector1D>,
    val headTurn: Animatable<Float, AnimationVector1D>,
    val headPitch: Animatable<Float, AnimationVector1D>,
    val manualMouthOpen: Animatable<Float, AnimationVector1D>,
    val buttPlugWithdraw: Animatable<Float, AnimationVector1D>,
    val speculumInsert: Animatable<Float, AnimationVector1D>,
    val canalToyInsert: Animatable<Float, AnimationVector1D>,
    val canalToyBuzz: androidx.compose.runtime.MutableFloatState,
    val canalToyStain: androidx.compose.runtime.MutableFloatState,
    val canalToyWet: androidx.compose.runtime.MutableFloatState,
    val canalToyWetReach: androidx.compose.runtime.MutableFloatState,
    val canalToyThrob: androidx.compose.runtime.MutableFloatState,
    val urineFlow: androidx.compose.runtime.MutableFloatState,
    val urinePhase: androidx.compose.runtime.MutableFloatState,
    val urinePuddle: androidx.compose.runtime.MutableFloatState,
    val creampieAmount: androidx.compose.runtime.MutableFloatState,
    val creampieFront: androidx.compose.runtime.MutableFloatState,
    val creampiePulse: androidx.compose.runtime.MutableFloatState,
    val creampiePhase: androidx.compose.runtime.MutableFloatState,
    val penisSpurtT: androidx.compose.runtime.MutableFloatState,
    val moanMouth: androidx.compose.runtime.MutableFloatState,
    val watchDown: androidx.compose.runtime.MutableFloatState,
    val leftGluteX: Animatable<Float, AnimationVector1D>,
    val leftGluteY: Animatable<Float, AnimationVector1D>,
    val rightGluteX: Animatable<Float, AnimationVector1D>,
    val rightGluteY: Animatable<Float, AnimationVector1D>,
    val eyeBlink: Animatable<Float, AnimationVector1D>,
    val eyeBlinkR: Animatable<Float, AnimationVector1D>,
    val eyeGazeX: Animatable<Float, AnimationVector1D>,
    val eyeGazeY: Animatable<Float, AnimationVector1D>,
    val idleHeadTurn: Animatable<Float, AnimationVector1D>,
    val idleHeadPitch: Animatable<Float, AnimationVector1D>,
    val idleHeadRoll: Animatable<Float, AnimationVector1D>,
    val faceWarmth: Animatable<Float, AnimationVector1D>,
    val faceBrow: Animatable<Float, AnimationVector1D>,
    val faceLipSoft: Animatable<Float, AnimationVector1D>,
    val shoulderRelaxL: Animatable<Float, AnimationVector1D>,
    val shoulderRelaxR: Animatable<Float, AnimationVector1D>,
    val anticipationGazeX: Animatable<Float, AnimationVector1D>,
    val anticipationGazeY: Animatable<Float, AnimationVector1D>,
    val swallowPhase: Animatable<Float, AnimationVector1D>,
    val settleHeadTurn: Animatable<Float, AnimationVector1D>,
    val settleHeadPitch: Animatable<Float, AnimationVector1D>,
    val settleHeadRoll: Animatable<Float, AnimationVector1D>,
    val settleShoulderL: Animatable<Float, AnimationVector1D>,
    val settleShoulderR: Animatable<Float, AnimationVector1D>,
    val settleLegL: Animatable<Float, AnimationVector1D>,
    val settleLegR: Animatable<Float, AnimationVector1D>,
    val nostrilBreath: Animatable<Float, AnimationVector1D>,
    val breathLipEase: Animatable<Float, AnimationVector1D>,
    val livingWarmth: Animatable<Float, AnimationVector1D>,
    val peakHeadPitch: Animatable<Float, AnimationVector1D>,
    val peakHeadTurn: Animatable<Float, AnimationVector1D>,
    val peakHeadRoll: Animatable<Float, AnimationVector1D>,
    val peakLegShakeL: Animatable<Float, AnimationVector1D>,
    val peakLegShakeR: Animatable<Float, AnimationVector1D>,
    val peakKneeShiftL: Animatable<Float, AnimationVector1D>,
    val peakKneeShiftR: Animatable<Float, AnimationVector1D>,
    val peakToeWiggleL: Animatable<Float, AnimationVector1D>,
    val peakToeWiggleR: Animatable<Float, AnimationVector1D>,
    val peakArmShiftL: Animatable<Float, AnimationVector1D>,
    val peakArmShiftR: Animatable<Float, AnimationVector1D>,
    val peakFingerCurlL: Animatable<Float, AnimationVector1D>,
    val peakFingerCurlR: Animatable<Float, AnimationVector1D>,
    val peakMouthOpen: Animatable<Float, AnimationVector1D>,
    val idleArmShiftL: Animatable<Float, AnimationVector1D>,
    val idleArmShiftR: Animatable<Float, AnimationVector1D>,
    val idleFingerCurlL: Animatable<Float, AnimationVector1D>,
    val idleFingerCurlR: Animatable<Float, AnimationVector1D>,
    val idleLegSpreadL: Animatable<Float, AnimationVector1D>,
    val idleLegSpreadR: Animatable<Float, AnimationVector1D>,
    val idleKneeShiftL: Animatable<Float, AnimationVector1D>,
    val idleKneeShiftR: Animatable<Float, AnimationVector1D>,
    val idleToeWiggleL: Animatable<Float, AnimationVector1D>,
    val idleToeWiggleR: Animatable<Float, AnimationVector1D>,
    val selfSpreadPose: Animatable<Float, AnimationVector1D>,
    val leftArmProgress: Animatable<Float, AnimationVector1D>,
    val rightArmProgress: Animatable<Float, AnimationVector1D>,
    val leftArmTransition: Animatable<Float, AnimationVector1D>,
    val rightArmTransition: Animatable<Float, AnimationVector1D>,
    val clitoralRubAngleState: MutableFloatState,
    val clitoralRubRadiusScaleState: MutableFloatState,
    val camYaw: Animatable<Float, AnimationVector1D>,
    val camPitch: Animatable<Float, AnimationVector1D>,
    val camZoom: Animatable<Float, AnimationVector1D>,
    val camTargetX: Animatable<Float, AnimationVector1D>,
    val camTargetY: Animatable<Float, AnimationVector1D>,
    val camTargetZ: Animatable<Float, AnimationVector1D>,
    val camFovDeg: Animatable<Float, AnimationVector1D>,
    val camUpX: Animatable<Float, AnimationVector1D>,
    val camUpY: Animatable<Float, AnimationVector1D>,
    val camUpZ: Animatable<Float, AnimationVector1D>,
    val touchGlowXState: MutableFloatState,
    val touchGlowYState: MutableFloatState,
    val touchGlowColorState: MutableState<Color>,
    val touchGlowIntensity: Animatable<Float, AnimationVector1D>
)

/**
 * Isolated Compose scope that subscribes to all per-frame animation channels and pushes
 * the resulting [VulvaDeformationState], [VulvaCamera3D], and [VulvaTouchGlow] into the
 * OpenGL ES [VulvaGlTextureView].
 */
@Composable
private fun BlossomGlViewportSync(
    sessionState: BlossomViewportSessionState,
    animatables: BlossomViewportAnimatables,
    tone: VulvaToneStyle,
    hairStyle: BlossomHairStyle,
    eyeColor: BlossomEyeColor,
    hapticsEngine: AnatomyHapticsEngine,
    persistAnimatablesToSession: () -> Unit,
    onGlError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val peakPreEventActive = sessionState.peakPreEventActive
    val peakEpisodeActive = sessionState.peakEpisodeActive
    val betaRealismHipThighSwing = sessionState.betaRealismHipThighSwing

    val activeLegMinSpread = if (
        peakPreEventActive || peakEpisodeActive ||
        animatables.leftLegSpread.value < BlossomSdfBodyBuilder.MANUAL_MIN_LEG_SPREAD ||
        animatables.rightLegSpread.value < BlossomSdfBodyBuilder.MANUAL_MIN_LEG_SPREAD
    ) {
        BlossomSdfBodyBuilder.PEAK_MIN_LEG_SPREAD
    } else {
        BlossomSdfBodyBuilder.MANUAL_MIN_LEG_SPREAD
    }
    val activeAllFours = sessionState.allFoursMode && sessionState.showExperimentalLegs
    // Beta Lab free pose: on all fours with the pelvis joint, her legs by joint angles, both spreads 0.
    val freePoseActive = activeAllFours && sessionState.vulvaRealism.pelvisJoint && sessionState.vulvaRealism.freePose
    val effectiveLegMin = if (activeAllFours) BlossomLegIkRig.ALL_FOURS_MIN_LEG_SPREAD else activeLegMinSpread
    val effectiveLegMax = if (activeAllFours) BlossomLegIkRig.ALL_FOURS_MAX_LEG_SPREAD else 1f
    // When 2-bone IK leg rig is active, route tremor separately into knee target BEFORE contact constraints
    // so held squeezes tremble cleanly without pulling planted heels sideways; preserve exact legacy sum when OFF.
    val effectiveLeftLegSpread = if (betaRealismHipThighSwing) {
        (animatables.leftLegSpread.value + animatables.settleLegL.value + animatables.idleLegSpreadL.value)
            .coerceIn(effectiveLegMin, effectiveLegMax)
    } else {
        (animatables.leftLegSpread.value + animatables.settleLegL.value + animatables.peakLegShakeL.value + animatables.idleLegSpreadL.value)
            .coerceIn(effectiveLegMin, effectiveLegMax)
    }
    val effectiveRightLegSpread = if (betaRealismHipThighSwing) {
        (animatables.rightLegSpread.value + animatables.settleLegR.value + animatables.idleLegSpreadR.value)
            .coerceIn(effectiveLegMin, effectiveLegMax)
    } else {
        (animatables.rightLegSpread.value + animatables.settleLegR.value + animatables.peakLegShakeR.value + animatables.idleLegSpreadR.value)
            .coerceIn(effectiveLegMin, effectiveLegMax)
    }

    // Beta "Legs move the labia" and "Closer resting labia": the spread each side of the labia shows.
    val legLabia = legCoupledLabia(
        animatables.leftOuterSpread.value, animatables.rightOuterSpread.value,
        animatables.leftInnerOpen.value, animatables.rightInnerOpen.value,
        effectiveLeftLegSpread, effectiveRightLegSpread, sessionState.vulvaRealism.legsMoveLabia,
        sessionState.vulvaRealism.pressTogether, vulvaElasticMaxSpread(sessionState.effectiveVulvaElasticity),
        sessionState.vulvaRealism.closerRest
    )
    val currentDeform = VulvaDeformationState(
        leftOuter = legLabia[0],
        rightOuter = legLabia[1],
        leftInner = legLabia[2],
        rightInner = legLabia[3],
        hoodRetract = animatables.hoodRetraction.value,
        leftPullX = animatables.leftPullX.value,
        leftPullY = animatables.leftPullY.value,
        leftPullAnchorY = animatables.leftPullAnchor.value,
        rightPullX = animatables.rightPullX.value,
        rightPullY = animatables.rightPullY.value,
        rightPullAnchorY = animatables.rightPullAnchor.value,
        leftPull2X = animatables.leftPull2X.value,
        leftPull2Y = animatables.leftPull2Y.value,
        leftPull2AnchorY = animatables.leftPull2Anchor.value,
        rightPull2X = animatables.rightPull2X.value,
        rightPull2Y = animatables.rightPull2Y.value,
        rightPull2AnchorY = animatables.rightPull2Anchor.value,
        leftBreastX = animatables.leftBreastX.value,
        leftBreastY = animatables.leftBreastY.value,
        rightBreastX = animatables.rightBreastX.value,
        rightBreastY = animatables.rightBreastY.value,
        breastSize = sessionState.breastSize,
        leftLegSpread = if (freePoseActive) 0f else effectiveLeftLegSpread,
        rightLegSpread = if (freePoseActive) 0f else effectiveRightLegSpread,
        selfSpreadPose = animatables.selfSpreadPose.value,
        headTurn = (
            animatables.headTurn.value + animatables.idleHeadTurn.value +
                animatables.settleHeadTurn.value + animatables.peakHeadTurn.value
            ).coerceIn(-1f, 1f),
        headPitch = (
            animatables.headPitch.value + animatables.idleHeadPitch.value +
                animatables.settleHeadPitch.value + animatables.peakHeadPitch.value +
                WATCH_HEAD_PITCH * animatables.watchDown.floatValue
            ).coerceIn(-1f, 1f),
        eyeBlink = animatables.eyeBlink.value,
        leftGluteX = animatables.leftGluteX.value,
        leftGluteY = animatables.leftGluteY.value,
        rightGluteX = animatables.rightGluteX.value,
        rightGluteY = animatables.rightGluteY.value,
        legacyVulvaMode = sessionState.legacyVulvaMode,
        betaV3OrganicContinuity = sessionState.betaV3OrganicContinuity,
        betaV3ContinuityStrength = sessionState.betaV3ContinuityStrength,
        betaV3SoftPigmentation = sessionState.betaV3SoftPigmentation,
        betaV3PigmentStrength = sessionState.betaV3PigmentStrength,
        betaV3AnatomicalAsymmetry = sessionState.betaV3AnatomicalAsymmetry,
        betaV3AsymmetryStrength = sessionState.betaV3AsymmetryStrength,
        betaV3RegionalSurfaceDetail = sessionState.betaV3RegionalSurfaceDetail,
        betaV3SurfaceStrength = sessionState.betaV3SurfaceStrength,
        betaV3LabialVestibuleBlend = sessionState.betaV3LabialVestibuleBlend,
        betaV3LabialBlendStrength = sessionState.betaV3LabialBlendStrength,
        betaV3IntricateLabiaFolds = sessionState.betaV3IntricateLabiaFolds,
        betaV3LabiaFoldsStrength = sessionState.betaV3LabiaFoldsStrength,
        betaV3MedialRootContinuity = sessionState.betaV3MedialRootContinuity,
        betaV3MedialRootStrength = sessionState.betaV3MedialRootStrength,
        betaV3HoodMonsBlend = sessionState.betaV3HoodMonsBlend,
        betaV3HoodMonsStrength = sessionState.betaV3HoodMonsStrength,
        betaV3HoodMonsUpperBlend = sessionState.betaV3HoodMonsUpperBlend,
        betaV3HoodMonsUpperStrength = sessionState.betaV3HoodMonsUpperStrength,
        vulvaRealism = sessionState.vulvaRealism,
        betaBreastSizeBoost = sessionState.effectiveBreastSizeBoost,
        eyeGazeX = (animatables.eyeGazeX.value + animatables.anticipationGazeX.value).coerceIn(-1f, 1f),
        eyeGazeY = (animatables.eyeGazeY.value + animatables.anticipationGazeY.value -
            WATCH_GAZE_DOWN * animatables.watchDown.floatValue).coerceIn(-1f, 1f),
        headRollOffset = animatables.idleHeadRoll.value + animatables.settleHeadRoll.value + animatables.peakHeadRoll.value,
        faceWarmth = animatables.faceWarmth.value,
        faceBrow = animatables.faceBrow.value,
        faceLipSoft = (animatables.faceLipSoft.value + animatables.breathLipEase.value).coerceIn(0f, 1f),
        betaLifeDeepBreathsSighs = sessionState.betaLifeDeepBreathsSighs,
        shoulderRelaxL = (animatables.shoulderRelaxL.value + animatables.settleShoulderL.value).coerceIn(-0.25f, 1.0f),
        shoulderRelaxR = (animatables.shoulderRelaxR.value + animatables.settleShoulderR.value).coerceIn(-0.25f, 1.0f),
        eyeBlinkRightOffset = if (sessionState.betaLife2AsymmetricBlinking) {
            animatables.eyeBlinkR.value - animatables.eyeBlink.value
        } else {
            0f
        },
        eyelidGazeTrack = if (sessionState.betaLife2EyelidTracking) 1f else 0f,
        swallowPhase = animatables.swallowPhase.value,
        nostrilBreath = animatables.nostrilBreath.value,
        livingWarmth = animatables.livingWarmth.value,
        leftKneeShift = (
            min(
                animatables.peakKneeShiftL.value,
                squeezedKneeShift(effectiveLeftLegSpread)
            ) + animatables.idleKneeShiftL.value
            ).coerceIn(-1.15f, 0.35f),
        rightKneeShift = (
            min(
                animatables.peakKneeShiftR.value,
                squeezedKneeShift(effectiveRightLegSpread)
            ) + animatables.idleKneeShiftR.value
            ).coerceIn(-1.15f, 0.35f),
        leftToeWiggle = (animatables.peakToeWiggleL.value + animatables.idleToeWiggleL.value).coerceIn(0f, 1f),
        rightToeWiggle = (animatables.peakToeWiggleR.value + animatables.idleToeWiggleR.value).coerceIn(0f, 1f),
        leftArmShift = (animatables.peakArmShiftL.value + animatables.idleArmShiftL.value).coerceIn(-1f, 1f),
        rightArmShift = (animatables.peakArmShiftR.value + animatables.idleArmShiftR.value).coerceIn(-1f, 1f),
        leftFingerCurl = (animatables.peakFingerCurlL.value + animatables.idleFingerCurlL.value).coerceIn(0f, 1f),
        rightFingerCurl = (animatables.peakFingerCurlR.value + animatables.idleFingerCurlR.value).coerceIn(0f, 1f),
        mouthOpen = max(max(animatables.peakMouthOpen.value, animatables.manualMouthOpen.value), animatables.moanMouth.floatValue).coerceIn(0f, 1f),
        betaRealismLayeredHair = sessionState.betaRealismLayeredHair,
        betaRealismEyesAndLashes = sessionState.betaRealismEyesAndLashes,
        betaRealismContactShadows = sessionState.betaRealismContactShadows,
        betaRealismDynamicCreases = sessionState.betaRealismDynamicCreases,
        betaRealismDynamicCreasesStrength = sessionState.betaRealismDynamicCreasesStrength,
        betaRealismFacialMicro = sessionState.betaRealismFacialMicro,
        betaRealismSurfaceMicro = sessionState.betaRealismSurfaceMicro,
        betaRealismHipThighSwing = betaRealismHipThighSwing,
        betaRealismUpperThighPivot = sessionState.betaRealismUpperThighPivot,
        betaRealismFullFrontThigh = sessionState.betaRealismFullFrontThigh,
        betaRealismProximalMedialThighVolume = sessionState.betaRealismProximalMedialThighVolume,
        betaRealismProximalMedialThighVolumeStrength = sessionState.betaRealismProximalMedialThighVolumeStrength,
        betaRealismProximalMedialSuperiorReach = sessionState.betaRealismProximalMedialSuperiorReach,
        betaRealismProximalMedialFemoralInfluence = sessionState.betaRealismProximalMedialFemoralInfluence,
        betaRealismSdfThighOwnership = sessionState.betaRealismSdfThighOwnership,
        betaRealismCleanSdfThighRing = sessionState.betaRealismCleanSdfThighRing,
        betaRealismGlutealFemoralContinuity = sessionState.betaRealismGlutealFemoralContinuity,
        betaRealismInferomedialGlutealCoupling = sessionState.betaRealismInferomedialGlutealCoupling,
        betaRealismPelvicSeamContinuity = sessionState.betaRealismPelvicSeamContinuity,
        betaRealismInferiorGlutealReconcile = sessionState.betaRealismInferiorGlutealReconcile,
        betaRealismCoreMaskSmoothAndGluteCurve = sessionState.betaRealismCoreMaskSmoothAndGluteCurve,
        betaRealismKneeDeformationCorrection = sessionState.betaRealismKneeDeformationCorrection,
        betaRealismJointVolumePreservation = sessionState.betaRealismJointVolumePreservation,
        betaRealismPerinealProportion = sessionState.betaRealismPerinealProportion,
        betaRealismInferomedialGlutealVolume = sessionState.betaRealismInferomedialGlutealVolume,
        betaRealismInferomedialGlutealVolumeStrength = sessionState.betaRealismInferomedialGlutealVolumeStrength,
        betaRealismDistributedGlutealVolume = sessionState.betaRealismDistributedGlutealVolume,
        betaDiagThighWeightHeatmap = sessionState.betaDiagThighWeightHeatmap,
        betaDiagThighWeightMode = sessionState.betaDiagThighWeightMode,
        betaDiagWireframe = sessionState.betaDiagWireframe,
        betaDiagDeformStage = sessionState.betaDiagDeformStage,
        betaV3InnerTissueSheenStrength = sessionState.betaV3InnerTissueSheenStrength,
        betaV3IntroitusRoundness = sessionState.betaV3IntroitusRoundness,
        betaV3PeakWetnessIntensity = sessionState.betaV3PeakWetnessIntensity,
        betaV3MucosalPinkness = sessionState.effectiveMucosalPinkness,
        astra = sessionState.astra,
        betaRealismRelaxedHands = sessionState.betaRealismRelaxedHands,
        betaRealismSoftRestingEyes = sessionState.betaRealismSoftRestingEyes,
        betaV4SculptedHair = sessionState.betaV4SculptedHair,
        betaV4FacialStructure = sessionState.betaV4FacialStructure,
        betaV4EyesAndEyelids = sessionState.betaV4EyesAndEyelids,
        betaV4MouthAndJaw = sessionState.betaV4MouthAndJaw,
        betaV4ProceduralSkin = sessionState.betaV4ProceduralSkin,
        betaV5NaturalHair = sessionState.betaV5NaturalHair,
        betaV5PortraitFace = sessionState.betaV5PortraitFace,
        betaClassicFacePolish = sessionState.betaClassicFacePolish,
        betaV81EyelidAndEyeRealism = sessionState.betaV81EyelidAndEyeRealism,
        betaV81NoseAndLipMouth = sessionState.betaV81NoseAndLipMouth,
        betaV81FacialContourAndSkin = sessionState.betaV81FacialContourAndSkin,
        betaV82FacialSculptAndNose = sessionState.betaV82FacialSculptAndNose,
        betaV82EyelidEyeIntegration = sessionState.betaV82EyelidEyeIntegration,
        betaV82OpenMouthAndSkin = sessionState.betaV82OpenMouthAndSkin,
        betaV83AnatomicalFaceSculpt = sessionState.betaV83AnatomicalFaceSculpt,
        betaV84CraniofacialSdf = sessionState.betaV84CraniofacialSdf,
        betaV84Original = sessionState.betaV84Original,
        betaV84RefinedBaseline = sessionState.betaV84RefinedBaseline,
        betaMakeHumanHead = sessionState.betaMakeHumanHead,
        arousalWetness = sessionState.arousalWetness,
        clitoralEngorgement = sessionState.clitoralEngorgement,
        leftArmPose = if (animatables.leftArmProgress.value > 0.0001f) sessionState.leftArmActivePose else BlossomArmPose.REST,
        leftArmProgress = animatables.leftArmProgress.value,
        rightArmPose = if (animatables.rightArmProgress.value > 0.0001f) sessionState.rightArmActivePose else BlossomArmPose.REST,
        rightArmProgress = animatables.rightArmProgress.value,
        leftArmFromPose = sessionState.leftArmFromPose,
        leftArmTransition = animatables.leftArmTransition.value,
        rightArmFromPose = sessionState.rightArmFromPose,
        rightArmTransition = animatables.rightArmTransition.value,
        leftBackArm = sessionState.leftBackArm,
        rightBackArm = sessionState.rightBackArm,
        lyingBack = if (activeAllFours) null else sessionState.lyingBack,
        leftLegRaise = if (activeAllFours) 0f else sessionState.leftLegRaise,
        rightLegRaise = if (activeAllFours) 0f else sessionState.rightLegRaise,
        clitoralRubAngleRad = animatables.clitoralRubAngleState.floatValue,
        clitoralRubRadiusScale = animatables.clitoralRubRadiusScaleState.floatValue,
        leftLegTremor = if (betaRealismHipThighSwing) animatables.peakLegShakeL.value else 0f,
        rightLegTremor = if (betaRealismHipThighSwing) animatables.peakLegShakeR.value else 0f,
        leftFootPlanted = sessionState.leftFootPlanted,
        rightFootPlanted = sessionState.rightFootPlanted,
        leftLegExtend = animatables.leftLegExtend.value,
        rightLegExtend = animatables.rightLegExtend.value,
        frogLegs = if (activeAllFours) 0f else animatables.frogLegs.value,
        freeLegPose = sessionState.freeLegPose,
        sitUp = if (activeAllFours) 0f else animatables.sitUp.value,
        showButtPlug = sessionState.showButtPlug,
        buttPlugWithdraw = if (sessionState.showButtPlug) animatables.buttPlugWithdraw.value else 0f,
        showSpeculum = sessionState.showSpeculum,
        speculumInsert = if (sessionState.showSpeculum) animatables.speculumInsert.value else 0f,
        speculumLight = sessionState.speculumLight,
        canalToy = if (sessionState.showSpeculum) BlossomCanalToyBuilder.NONE else sessionState.canalToy,
        canalToyInsert = animatables.canalToyInsert.value,
        canalToyBuzz = animatables.canalToyBuzz.floatValue,
        canalToyStain = animatables.canalToyStain.floatValue,
        canalToyWet = animatables.canalToyWet.floatValue,
        canalToyWetReach = animatables.canalToyWetReach.floatValue,
        canalToyThrob = animatables.canalToyThrob.floatValue,
        urineFlow = animatables.urineFlow.floatValue,
        urinePhase = animatables.urinePhase.floatValue,
        urinePuddle = animatables.urinePuddle.floatValue,
        creampieAmount = animatables.creampieAmount.floatValue,
        creampieFront = animatables.creampieFront.floatValue,
        creampiePulse = animatables.creampiePulse.floatValue,
        creampiePhase = animatables.creampiePhase.floatValue,
        penisSpurtT = animatables.penisSpurtT.floatValue,
        showBra = sessionState.showBra,
        toesTucked = activeAllFours && sessionState.toesTucked && !freePoseActive,
        supportLevel = if (activeAllFours) sessionState.supportLevel else 0f,
        allFoursMode = activeAllFours
    )
    val currentCam = VulvaCamera3D(
        yawDeg = animatables.camYaw.value,
        pitchDeg = animatables.camPitch.value,
        zoom = animatables.camZoom.value,
        targetY = animatables.camTargetY.value,
        targetZ = animatables.camTargetZ.value,
        targetX = animatables.camTargetX.value,
        fovDeg = animatables.camFovDeg.value,
        allFours = activeAllFours,
        // A free pose's ground ([Ground]): the camera's up and forward follow it, eased ([easedCameraGround]).
        ground = easedCameraGround(if (freePoseActive) sessionState.freeLegPose.ground else null,
            animatables.camUpX.value, animatables.camUpY.value, animatables.camUpZ.value)
    )
    val currentGlow = VulvaTouchGlow(
        normX = animatables.touchGlowXState.floatValue,
        normY = animatables.touchGlowYState.floatValue,
        intensity = animatables.touchGlowIntensity.value,
        color = animatables.touchGlowColorState.value
    )

    SideEffect { persistAnimatablesToSession() }

    val lifecycleOwner = LocalLifecycleOwner.current
    var glViewRef by remember { mutableStateOf<VulvaGlTextureView?>(null) }

    DisposableEffect(lifecycleOwner, glViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    hapticsEngine.cancel()
                    glViewRef?.setRenderingPaused(true)
                }
                Lifecycle.Event.ON_RESUME -> glViewRef?.setRenderingPaused(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val pubicHairAmount = sessionState.pubicHairAmount
    val dramaticSideLight = sessionState.dramaticSideLight
    val showExperimentalLegs = sessionState.showExperimentalLegs
    val touchStimulus = sessionState.touchStimulus
    val heartRateBpm = sessionState.heartRateBpm
    val postPeakSighToken = sessionState.postPeakSighToken
    val postPeakSighCount = sessionState.postPeakSighCount

    AndroidView(
        factory = { ctx ->
            VulvaGlTextureView(
                context = ctx,
                onGlError = onGlError
            ).apply {
                breathPhase = sessionState.breathPhase
            }.also { glViewRef = it }
        },
        update = { glView ->
            glViewRef = glView
            glView.deformationState = currentDeform
            glView.cameraState = currentCam
            glView.toneStyle = tone
            glView.hairStyle = hairStyle
            glView.eyeColor = eyeColor
            glView.pubicHairAmount = pubicHairAmount
            glView.touchGlow = currentGlow
            glView.dramaticSideLight = dramaticSideLight
            glView.showExperimentalLegs = showExperimentalLegs
            glView.touchStimulus = touchStimulus
            glView.heartRateBpm = heartRateBpm
            glView.peakBreathActive = peakEpisodeActive
            glView.postPeakSighToken = postPeakSighToken
            glView.postPeakSighCount = postPeakSighCount
            glView.requestFrame()
        },
        onRelease = { glView ->
            sessionState.breathPhase = glView.breathPhase
            if (glViewRef === glView) glViewRef = null
            glView.shutdown()
        },
        modifier = modifier
    )
}

/**
 * Isolated 3D-projected anatomical label pins. Subscribes only to the 5 vulva spread channels
 * and 5 camera channels used by [VulvaAnatomySceneMesh.computeLandmark3D] and projection.
 */
@Composable
private fun Blossom3DLabelsOverlay(
    parts: List<AnatomyPart>,
    selectedPartId: String?,
    animatables: BlossomViewportAnimatables,
    aspect: Float,
    widthPx: Float,
    heightPx: Float,
    primaryColor: Color,
    surfaceColor: Color,
    tone: VulvaToneStyle,
    allFours: Boolean = false,
    vulvaRealism: VulvaRealism = VulvaRealism.DEFAULT,
    /** A free pose's ground ([Ground]), or null: the pins' camera follows it as the view's does. */
    freeGround: Ground? = null,
    onPinClick: (AnatomyPart, Float, Float) -> Unit
) {
    // The pins sit where the vulva is drawn: moved and turned with it on all fours (and by the leg spread there),
    // and by the on-back exam angle or all-fours placement from the Beta Lab.
    val labelDeform = VulvaDeformationState(
        leftOuter = animatables.leftOuterSpread.value,
        rightOuter = animatables.rightOuterSpread.value,
        leftInner = animatables.leftInnerOpen.value,
        rightInner = animatables.rightInnerOpen.value,
        hoodRetract = animatables.hoodRetraction.value,
        allFoursMode = allFours,
        leftLegSpread = animatables.leftLegSpread.value,
        rightLegSpread = animatables.rightLegSpread.value,
        vulvaRealism = vulvaRealism
    )
    val labelCam = VulvaCamera3D(
        yawDeg = animatables.camYaw.value,
        pitchDeg = animatables.camPitch.value,
        zoom = animatables.camZoom.value,
        targetY = animatables.camTargetY.value,
        targetZ = animatables.camTargetZ.value,
        targetX = animatables.camTargetX.value,
        fovDeg = animatables.camFovDeg.value,
        allFours = allFours,
        ground = easedCameraGround(freeGround, animatables.camUpX.value, animatables.camUpY.value, animatables.camUpZ.value)
    )
    val vestibuleExposure = ((labelDeform.leftInner + labelDeform.rightInner) * 0.5f).coerceIn(0f, 1f)
    // Compute the camera MVP matrix ONCE per frame into reusable scratch buffers instead of
    // recomputing view/proj/MVP and allocating 7 FloatArrays per label pin.
    val projScratch = remember {
        object {
            val model = FloatArray(16)
            val view = FloatArray(16)
            val proj = FloatArray(16)
            val vp = FloatArray(16)
            val mvp = FloatArray(16)
            val camPos = FloatArray(3)
            val input = FloatArray(4)
            val clip = FloatArray(4)
        }
    }
    VulvaGlTextureView.computeMatricesInto(
        labelCam,
        aspect,
        projScratch.model,
        projScratch.view,
        projScratch.proj,
        projScratch.vp,
        projScratch.mvp,
        projScratch.camPos
    )

    parts.forEach { part ->
        val worldPt = VulvaAnatomySceneMesh.computeLandmark3D(part.id, labelDeform)
        projScratch.input[0] = worldPt[0]
        projScratch.input[1] = worldPt[1]
        projScratch.input[2] = worldPt[2]
        projScratch.input[3] = 1f
        android.opengl.Matrix.multiplyMV(projScratch.clip, 0, projScratch.mvp, 0, projScratch.input, 0)
        val clipW = projScratch.clip[3].coerceAtLeast(0.0001f)
        val screenNormX = (((projScratch.clip[0] / clipW) + 1f) * 0.5f).coerceIn(0.05f, 0.95f)
        val screenNormY = (((1f - (projScratch.clip[1] / clipW)) * 0.5f)).coerceIn(0.05f, 0.95f)
        val isSelected = part.id == selectedPartId
        val visibilityAlpha = when (part.id) {
            "ext_glans" -> (0.84f + labelDeform.hoodRetract * 0.16f).coerceIn(0.84f, 1f)
            "ext_urethra", "ext_introitus" -> ((vestibuleExposure - 0.12f) / 0.35f).coerceIn(if (isSelected) 0.92f else 0.25f, 1f)
            else -> 1f
        }

        val xPx = (screenNormX * widthPx).roundToInt()
        val yPx = (screenNormY * heightPx).roundToInt()

        Box(
            modifier = Modifier
                .offset { IntOffset(xPx - 24.dp.roundToPx(), yPx - 24.dp.roundToPx()) }
                .size(48.dp)
                .clip(CircleShape)
                .testTag("vulva_3d_pin_${part.id}")
                .semantics {
                    contentDescription = "Inspect ${part.name}, marker ${part.number}"
                }
                .clickable {
                    onPinClick(part, screenNormX, screenNormY)
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(if (isSelected) 28.dp else 22.dp)
                    .clip(CircleShape)
                    .background(
                        (if (isSelected) primaryColor else surfaceColor).copy(alpha = 0.92f * visibilityAlpha)
                    )
                    .border(
                        width = if (isSelected) 2.dp else 1.2.dp,
                        color = (if (isSelected) Color.White else tone.creaseShadow).copy(alpha = visibilityAlpha),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = part.number.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = (if (isSelected) Color.White else tone.creaseShadow).copy(alpha = visibilityAlpha)
                )
            }
        }

        if (isSelected) {
            val labelOffsetY = if (screenNormY > 0.78f) -44.dp else 26.dp
            val clampedX = screenNormX.coerceIn(0.24f, 0.76f)
            Surface(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (clampedX * widthPx).roundToInt() - 74.dp.roundToPx(),
                            yPx + labelOffsetY.roundToPx()
                        )
                    }
                    .size(width = 148.dp, height = 28.dp),
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF341816).copy(alpha = 0.90f),
                shadowElevation = 4.dp
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    Text(
                        text = part.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Isolated Heart Rate HUD Pill & Trigger 136 button.
 * Subscribes only to rounded integer BPM (derivedStateOf) and applies heartbeat scaling in the
 * draw/graphicsLayer phase so 20 Hz BPM ticks & 60 FPS heartbeat pulses never recompose the 3D viewport.
 */
@Composable
private fun BlossomHeartRateHudColumn(
    sessionState: BlossomViewportSessionState,
    heartPulseScale: Animatable<Float, AnimationVector1D>,
    heartPillPulseScale: Animatable<Float, AnimationVector1D>,
    peakPreEventActive: Boolean,
    peakEpisodeActive: Boolean,
    onTriggerPeak: () -> Unit
) {
    val bpmInt by remember(sessionState) {
        derivedStateOf { sessionState.heartRateBpm.roundToInt() }
    }
    val hrNorm = VulvaGlTextureView.heartRateExertionNorm(bpmInt.toFloat())
    val preGreenPulseFrac = if (peakPreEventActive) {
        ((heartPillPulseScale.value - 0.98f) / 0.15f).coerceIn(0f, 1f)
    } else {
        0f
    }
    val heartTint = if (peakPreEventActive) {
        Color(
            red = 0.20f + 0.14f * preGreenPulseFrac,
            green = 0.88f + 0.12f * preGreenPulseFrac,
            blue = 0.48f + 0.16f * preGreenPulseFrac,
            alpha = 1.0f
        )
    } else {
        Color(
            red = 1.0f,
            green = (0.48f - 0.18f * hrNorm).coerceIn(0.24f, 0.55f),
            blue = (0.56f - 0.24f * hrNorm).coerceIn(0.26f, 0.60f),
            alpha = 1.0f
        )
    }
    val pillBackground = if (peakPreEventActive) {
        Color(0xFF0E2B1C).copy(alpha = 0.84f + 0.10f * preGreenPulseFrac)
    } else {
        Color(0xFF1D1416).copy(alpha = 0.80f)
    }
    val pillBorderColor = if (peakPreEventActive) {
        heartTint.copy(alpha = 0.55f + 0.42f * preGreenPulseFrac)
    } else {
        heartTint.copy(alpha = 0.32f + 0.38f * hrNorm)
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Surface(
            modifier = Modifier
                .graphicsLayer {
                    val s = heartPillPulseScale.value
                    scaleX = s
                    scaleY = s
                }
                .testTag("heart_rate_hud_pill")
                .semantics {
                    contentDescription = "Heart rate $bpmInt beats per minute"
                },
            shape = RoundedCornerShape(20.dp),
            color = pillBackground,
            border = androidx.compose.foundation.BorderStroke(
                width = if (peakPreEventActive) 1.5.dp else 1.dp,
                color = pillBorderColor
            ),
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = heartTint,
                    modifier = Modifier
                        .size(15.dp)
                        .graphicsLayer {
                            val s = heartPulseScale.value
                            scaleX = s
                            scaleY = s
                        }
                )
                Text(
                    text = "$bpmInt",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (peakPreEventActive) Color(0xFFE6FFF1) else Color.White
                )
                Text(
                    text = "BPM",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (peakPreEventActive) Color(0xFF8CFFB8) else Color.White.copy(alpha = 0.72f)
                )
            }
        }

        val sequenceRunning = peakPreEventActive || peakEpisodeActive
        Surface(
            onClick = onTriggerPeak,
            modifier = Modifier
                .testTag("trigger_peak_hr_button")
                .semantics {
                    contentDescription = "Set heart rate to 136 BPM to test peak sequence"
                },
            shape = RoundedCornerShape(16.dp),
            color = if (sequenceRunning) {
                Color(0xFF103322).copy(alpha = 0.84f)
            } else {
                Color(0xFF26181C).copy(alpha = 0.82f)
            },
            border = androidx.compose.foundation.BorderStroke(
                width = 1.dp,
                color = if (sequenceRunning) {
                    Color(0xFF56F09B).copy(alpha = 0.62f)
                } else {
                    Color(0xFFFFB74D).copy(alpha = 0.52f)
                }
            ),
            shadowElevation = 3.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = null,
                    tint = if (sequenceRunning) Color(0xFF69F0AE) else Color(0xFFFFCA68),
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (sequenceRunning) "Restart 136" else "Trigger 136",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (sequenceRunning) Color(0xFFD9FFE8) else Color(0xFFFFE6B8)
                )
            }
        }
    }
}

/**
 * Isolated host for [BlossomTalkOverlay] so reading live physiological state
 * (`heartRateBpm`, `arousalWetness`) stays strictly scoped to the Talk overlay.
 */
@Composable
private fun BlossomTalkOverlayHost(
    sessionState: BlossomViewportSessionState,
    talkState: BlossomTalkUiState,
    voiceEnabled: Boolean,
    onSendMessage: (String) -> Unit,
    onRetry: () -> Unit,
    onDismissBubble: () -> Unit,
    onToggleVoice: () -> Unit,
    onListeningChanged: (Boolean, String) -> Unit,
    onSpeakingChanged: (Boolean) -> Unit,
    onShowNotice: (String) -> Unit,
    talkLlmProvider: com.example.data.ai.BlossomLlmProvider,
    openAiKeyStatus: OpenAiKeyStatus,
    modifier: Modifier = Modifier
) {
    BlossomTalkOverlay(
        talkState = talkState,
        voiceEnabled = voiceEnabled,
        heartRateBpm = sessionState.heartRateBpm,
        arousalWetness = sessionState.arousalWetness,
        onSendMessage = onSendMessage,
        onRetry = onRetry,
        onDismissBubble = onDismissBubble,
        onToggleVoice = onToggleVoice,
        onListeningChanged = onListeningChanged,
        onSpeakingChanged = onSpeakingChanged,
        onShowNotice = onShowNotice,
        talkLlmProvider = talkLlmProvider,
        openAiKeyStatus = openAiKeyStatus,
        modifier = modifier
    )
}

// AI Studio sync refresh 2026-12-22

/** How long the camera's up takes to follow a change of her position's ground (C3). */
private const val CAMERA_UP_EASE_MS = 700

/**
 * The camera's ground (C3): [target] (a free pose's ground, or null for the all-fours table) once the camera's up
 * ([x], [y], [z]) has eased to it, else a ground with that up on its way there. Settled on the table it is exactly
 * [target], so the camera is as before.
 */
internal fun easedCameraGround(target: Ground?, x: Float, y: Float, z: Float): Ground? {
    val t = target ?: Ground.ALL_FOURS
    if (x == t.upX && y == t.upY && z == t.upZ) return target
    return Ground(x, y, z, t.height)
}
