package com.example.ui.components

import androidx.compose.ui.geometry.Offset
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

internal enum class TouchTargetZone {
    NONE,
    VULVA,
    LEFT_BREAST,
    RIGHT_BREAST,
    HEAD,
    LEFT_LEG,
    RIGHT_LEG,
    LEFT_GLUTE,
    RIGHT_GLUTE,
    LEFT_HAND,
    RIGHT_HAND
}

internal data class ProjectedVulvaFrame(
    val center: Offset,
    val dirX: Offset,
    val dirY: Offset,
    val exactRx: Float,
    val exactRy: Float,
    val hitRx: Float,
    val hitRy: Float
) {
    /**
     * Maps any normalized screen point into local vulva coordinates `(vulvaNx, vulvaNy)` in `[0..1]`,
     * where `(0.5, 0.5)` is vulva center, `0.14..0.86` spans left-to-right outer labia, and
     * `0.08..0.92` spans mons pubis to perineum—accurate at any zoom, pan, or 3/4 camera angle.
     */
    fun screenToLocalNorm(screenPt: Offset): Offset {
        val relX = screenPt.x - center.x
        val relY = screenPt.y - center.y
        val u = (relX * dirX.x + relY * dirX.y) / exactRx.coerceAtLeast(0.015f)
        val v = (relX * dirY.x + relY * dirY.y) / exactRy.coerceAtLeast(0.020f)
        return Offset(
            x = (0.5f + u * 0.36f).coerceIn(0.04f, 0.96f),
            y = (0.5f + v * 0.42f).coerceIn(0.04f, 0.96f)
        )
    }

    /**
     * Converts a normalized screen drag delta into local vulva-relative drag delta `(dx, dy)`
     * so opening labia or lifting the hood feels consistent across Macro, Exam, 3/4, and Full Body views.
     */
    fun screenDeltaToLocalDelta(rawDx: Float, rawDy: Float): Offset {
        val projX = rawDx * dirX.x + rawDy * dirX.y
        val projY = rawDx * dirY.x + rawDy * dirY.y
        val spanX = (exactRx * 2.0f).coerceAtLeast(0.09f)
        val spanY = (exactRy * 2.0f).coerceAtLeast(0.11f)
        return Offset(
            x = projX / (spanX * 1.45f),
            y = projY / (spanY * 1.45f)
        )
    }
}

internal data class TouchHitResult(
    val zone: TouchTargetZone,
    val vulvaLocalNorm: Offset? = null,
    val vulvaFrame: ProjectedVulvaFrame? = null,
    val isLowerMouthChin: Boolean = false,
    val isLowerLegFoot: Boolean = false,
    val legExtendScreenDir: Offset = Offset(0f, 1f)
)

internal data class ProjectedScreenPoint(
    val x: Float,
    val y: Float,
    val depth: Float
) {
    fun toOffset(): Offset = Offset(x, y)
}

/**
 * Pure-Kotlin unclamped 3D camera projector matching [VulvaGlTextureView.computeMatrices] exactly.
 * Never clamps off-screen points into `0.05..0.95` (preventing ghost hitboxes along screen edges)
 * and runs deterministically in both runtime and local JVM unit tests without `android.opengl.Matrix`.
 */
internal class BlossomCameraProjector(
    cam: VulvaCamera3D,
    aspect: Float
) {
    private val safeAspect = aspect.coerceAtLeast(0.1f)
    private val fov = cam.fovDeg.coerceIn(VulvaGlTextureView.MIN_FOV_DEG, VulvaGlTextureView.MAX_FOV_DEG)
    private val focal = (1.0 / tan(Math.toRadians(fov * 0.5))).toFloat()

    private val eyeX: Float
    private val eyeY: Float
    private val eyeZ: Float

    private val rightX: Float
    private val rightY: Float
    private val rightZ: Float

    private val upX: Float
    private val upY: Float
    private val upZ: Float

    private val fwdX: Float
    private val fwdY: Float
    private val fwdZ: Float

    init {
        val radius = cam.orbitRadius()
        val yawRad = Math.toRadians(cam.yawDeg.toDouble()).toFloat()
        val pitchRad = Math.toRadians(cam.pitchDeg.toDouble()).toFloat()

        eyeX = cam.targetX + radius * cos(pitchRad) * sin(yawRad)
        eyeY = cam.targetY + radius * sin(pitchRad)
        eyeZ = cam.targetZ + radius * cos(pitchRad) * cos(yawRad)

        val fx = cam.targetX - eyeX
        val fy = cam.targetY - eyeY
        val fz = cam.targetZ - eyeZ
        val fLen = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-6f)
        fwdX = fx / fLen
        fwdY = fy / fLen
        fwdZ = fz / fLen

        // right = normalize(fwd x worldUp(0, 1, 0)) = (-fwdZ, 0, fwdX)
        val rx = -fwdZ
        val rz = fwdX
        val rLen = sqrt(rx * rx + rz * rz).coerceAtLeast(1e-6f)
        rightX = rx / rLen
        rightY = 0f
        rightZ = rz / rLen

        // camUp = right x fwd
        upX = rightY * fwdZ - rightZ * fwdY
        upY = rightZ * fwdX - rightX * fwdZ
        upZ = rightX * fwdY - rightY * fwdX
    }

    /**
     * Projects a 3D world point to unclamped normalized screen space `(0..1, 0..1)`.
     * Returns `null` if the point lies behind or on the camera near plane.
     */
    fun projectUnclamped(wx: Float, wy: Float, wz: Float): ProjectedScreenPoint? {
        val dx = wx - eyeX
        val dy = wy - eyeY
        val dz = wz - eyeZ

        val depth = dx * fwdX + dy * fwdY + dz * fwdZ
        if (depth <= 0.12f) return null

        val vx = dx * rightX + dy * rightY + dz * rightZ
        val vy = dx * upX + dy * upY + dz * upZ

        val ndcX = (vx * focal / safeAspect) / depth
        val ndcY = (vy * focal) / depth
        return ProjectedScreenPoint(
            x = (ndcX + 1f) * 0.5f,
            y = (1f - ndcY) * 0.5f,
            depth = depth
        )
    }

    fun projectUnclamped(worldPoint: FloatArray): ProjectedScreenPoint? =
        projectUnclamped(worldPoint[0], worldPoint[1], worldPoint[2])

    fun projectRadiusX(worldRadius: Float, depth: Float): Float =
        (worldRadius * focal) / (2f * depth.coerceAtLeast(0.18f) * safeAspect)

    fun projectRadiusY(worldRadius: Float, depth: Float): Float =
        (worldRadius * focal) / (2f * depth.coerceAtLeast(0.18f))
}

/**
 * Resolves 2D screen touches into snug, 3D-projected anatomical hit zones (Vulva, Breasts, Legs, or NONE).
 * Non-interactive regions (arms, hands, torso, face, exam table, background) cleanly resolve to [TouchTargetZone.NONE].
 */
internal object BlossomTouchHitResolver {

    /**
     * When a touch lands on the butt plug's flared base, the screen-normalized displacement of the base over the
     * plug's full draw-out (for following the finger along its axis); null when it misses.
     */
    fun resolveButtPlugBaseTouch(
        rawScreenNorm: Offset,
        cam: VulvaCamera3D,
        aspect: Float,
        anchor: BlossomButtPlugBuilder.ButtPlugAnchor
    ): Offset? {
        val projector = BlossomCameraProjector(cam, aspect)
        val faceS = BlossomButtPlugBuilder.BASE_FACE_S
        val bx = anchor.cx + anchor.nx * faceS
        val by = anchor.cy + anchor.ny * faceS
        val bz = anchor.cz + anchor.nz * faceS
        val base = projector.projectUnclamped(bx, by, bz) ?: return null
        val rx = projector.projectRadiusX(BlossomButtPlugBuilder.BASE_RADIUS, base.depth)
        val ry = projector.projectRadiusY(BlossomButtPlugBuilder.BASE_RADIUS, base.depth)
        if (!BlossomButtPlugDrag.hitsBase(rawScreenNorm.x, rawScreenNorm.y, base.x, base.y, rx, ry)) return null
        val t = BlossomButtPlugBuilder.WITHDRAW_TRAVEL
        val out = projector.projectUnclamped(bx + anchor.nx * t, by + anchor.ny * t, bz + anchor.nz * t)
            ?: return Offset(0f, 0f)
        return Offset(out.x - base.x, out.y - base.y)
    }

    fun resolveTouchZone(
        rawScreenNorm: Offset,
        cam: VulvaCamera3D,
        aspect: Float,
        deform: VulvaDeformationState,
        showFullBody: Boolean
    ): TouchHitResult {
        val projector = BlossomCameraProjector(cam, aspect)

        // 1. PRIORITY 1 — Snug 3D-Projected Vulva Ellipse (+ modest finger-friendly margin)
        val vulvaFrame = buildProjectedVulvaFrame(projector, deform)
        var vulvaHitCandidate: TouchHitResult? = null
        var vulvaHitDistSq = Float.POSITIVE_INFINITY
        if (vulvaFrame != null &&
            vulvaFrame.center.x in -0.35f..1.35f &&
            vulvaFrame.center.y in -0.35f..1.35f
        ) {
            val relX = rawScreenNorm.x - vulvaFrame.center.x
            val relY = rawScreenNorm.y - vulvaFrame.center.y
            val uHit = (relX * vulvaFrame.dirX.x + relY * vulvaFrame.dirX.y) / vulvaFrame.hitRx
            val vHit = (relX * vulvaFrame.dirY.x + relY * vulvaFrame.dirY.y) / vulvaFrame.hitRy
            vulvaHitDistSq = uHit * uHit + vHit * vHit
            if (vulvaHitDistSq <= 1.0f) {
                vulvaHitCandidate = TouchHitResult(
                    zone = TouchTargetZone.VULVA,
                    vulvaLocalNorm = vulvaFrame.screenToLocalNorm(rawScreenNorm),
                    vulvaFrame = vulvaFrame
                )
            }
        }

        if (!showFullBody) {
            return vulvaHitCandidate ?: TouchHitResult(zone = TouchTargetZone.NONE)
        }

        // Evaluate posed hands early so an actively raised hand resting on the breast, mouth, or outer vulva
        // rim can still be grabbed and dragged back to rest or to another predefined pose without breaking
        // inner-vulva touch priority.
        val leftHandPosed = deform.leftArmPose != BlossomArmPose.REST && deform.leftArmProgress > 0.15f ||
            (deform.leftArmPose == BlossomArmPose.REST && deform.rightArmPose == BlossomArmPose.REST && deform.selfSpreadPose > 0.15f)
        val rightHandPosed = deform.rightArmPose != BlossomArmPose.REST && deform.rightArmProgress > 0.15f ||
            (deform.leftArmPose == BlossomArmPose.REST && deform.rightArmPose == BlossomArmPose.REST && deform.selfSpreadPose > 0.15f)
        val leftHandDist = evaluateHandCapsuleDist(rawScreenNorm, projector, side = -1f, deform = deform)
        val rightHandDist = evaluateHandCapsuleDist(rawScreenNorm, projector, side = +1f, deform = deform)

        // Inner vulva always wins over hands so spreading/touching labia never misfires.
        if (vulvaHitCandidate != null && ((!leftHandPosed && !rightHandPosed) || vulvaHitDistSq <= 0.62f)) {
            return vulvaHitCandidate
        }

        // Actively posed hands take priority over outer vulva margin, breasts, and face so the user
        // can seamlessly grab her posed hand and drag it to a new position or back to rest.
        val posedLeftDist = if (leftHandPosed) leftHandDist else Float.POSITIVE_INFINITY
        val posedRightDist = if (rightHandPosed) rightHandDist else Float.POSITIVE_INFINITY
        if (posedLeftDist <= 1.0f || posedRightDist <= 1.0f) {
            return TouchHitResult(
                zone = if (posedLeftDist <= posedRightDist) TouchTargetZone.LEFT_HAND else TouchTargetZone.RIGHT_HAND
            )
        }

        if (vulvaHitCandidate != null) {
            return vulvaHitCandidate
        }

        // 2. PRIORITY 2 — Snug 3D-Projected Left & Right Breasts (matches raised mound, isolated from upper arms!)
        val sizeNorm = deform.breastSize.coerceIn(0f, 1f)
        val boostFrac = deform.betaBreastSizeBoost.coerceIn(0f, 0.50f)
        val effectiveBoost = if (boostFrac > 0.0001f) {
            val t = ((sizeNorm - 0.08f) / 0.20f).coerceIn(0f, 1f)
            boostFrac * t * t * (3f - 2f * t)
        } else 0f
        val worldBreastR = (0.50f + 0.12f * sizeNorm) * (1f + 0.52f * effectiveBoost)
        val breastZ = BlossomBodyBuilder.mattressSurfaceZ(BlossomUpperBodyBuilder.BREAST_CENTER_Y) +
            1.48f + 0.24f * sizeNorm + 0.46f * effectiveBoost
        val supineShiftX = 0.04f * sizeNorm
        val leftBreastW = floatArrayOf(
            -(BlossomUpperBodyBuilder.BREAST_CENTER_AX + supineShiftX) + deform.leftBreastX * 0.22f,
            BlossomUpperBodyBuilder.BREAST_CENTER_Y + deform.leftBreastY * 0.20f,
            breastZ
        )
        val rightBreastW = floatArrayOf(
            (BlossomUpperBodyBuilder.BREAST_CENTER_AX + supineShiftX) + deform.rightBreastX * 0.22f,
            BlossomUpperBodyBuilder.BREAST_CENTER_Y + deform.rightBreastY * 0.20f,
            breastZ
        )

        val leftBreastDist = evaluateBreastEllipseDist(rawScreenNorm, projector, leftBreastW, worldBreastR)
        val rightBreastDist = evaluateBreastEllipseDist(rawScreenNorm, projector, rightBreastW, worldBreastR)
        if (leftBreastDist <= 1.0f || rightBreastDist <= 1.0f) {
            val zone = if (leftBreastDist <= rightBreastDist) {
                TouchTargetZone.LEFT_BREAST
            } else {
                TouchTargetZone.RIGHT_BREAST
            }
            return TouchHitResult(zone = zone)
        }

        // 3. PRIORITY 3 — Snug 3D-Projected Head & Face Ellipse (allows persistent side-to-side face turning,
        //    plus press-and-hold lower mouth/chin drag to smoothly pull her mouth open or shut!)
        val headDist = evaluateHeadEllipseDist(rawScreenNorm, projector)
        if (headDist <= 1.0f) {
            val isMouthChin = evaluateLowerMouthChinHit(rawScreenNorm, projector, deform)
            return TouchHitResult(zone = TouchTargetZone.HEAD, isLowerMouthChin = isMouthChin)
        }

        // 4. Snug 3D-Projected IK Thigh / Lower-Leg & Foot Capsules
        //    Tracks live spread + leg extension + knee shift; distinguishes upper thigh (spread/adduct)
        //    from lower leg / shin / ankle / foot (manual pull-down to extend or push-up to flex).
        val leftLegHit = evaluateLegCapsuleHit(rawScreenNorm, projector, side = -1f, deform = deform)
        val rightLegHit = evaluateLegCapsuleHit(rawScreenNorm, projector, side = +1f, deform = deform)
        val bestLegDist = minOf(leftLegHit.dist, rightLegHit.dist)

        if (bestLegDist <= 1.0f) {
            val isLeft = leftLegHit.dist <= rightLegHit.dist
            val chosen = if (isLeft) leftLegHit else rightLegHit
            return TouchHitResult(
                zone = if (isLeft) TouchTargetZone.LEFT_LEG else TouchTargetZone.RIGHT_LEG,
                isLowerLegFoot = chosen.isLowerLegFoot,
                legExtendScreenDir = chosen.extendScreenDir
            )
        }

        // 5. Snug 3D-Projected Resting Left & Right Hands (palm + fingers only; upper arms, forearms & mid-wrists remain NONE)
        if (leftHandDist <= 1.0f || rightHandDist <= 1.0f) {
            return TouchHitResult(
                zone = if (leftHandDist <= rightHandDist) TouchTargetZone.LEFT_HAND else TouchTargetZone.RIGHT_HAND
            )
        }

        // 6. Everything else (upper arms, forearms, waist, belly, shoulders, neck, mattress, background) -> NONE!
        return TouchHitResult(zone = TouchTargetZone.NONE)
    }

    /**
     * v65.0 Resolves which predefined single-arm [BlossomArmPose] is closest in 2D projected screen space
     * to the user's current dragged finger position, with gentle hysteresis on [currentPose] so
     * transitions between resting, upper chest, breast, mouth, and vulva spread feel intentional and steady.
     */
    fun resolveNearestArmPoseForScreenTarget(
        screenNorm: Offset,
        cam: VulvaCamera3D,
        aspect: Float,
        side: Float,
        deform: VulvaDeformationState,
        currentPose: BlossomArmPose
    ): BlossomArmPose {
        val projector = BlossomCameraProjector(cam, aspect)
        val candidates = arrayOf(
            BlossomArmPose.REST,
            BlossomArmPose.UPPER_CHEST_REST,
            BlossomArmPose.GRAB_BREAST,
            BlossomArmPose.HAND_OVER_MOUTH,
            BlossomArmPose.SPREAD_LABIA_1H_V
        )
        val effectiveCurrent = if (currentPose == BlossomArmPose.SPREAD_LABIA_2H) {
            BlossomArmPose.SPREAD_LABIA_1H_V
        } else {
            currentPose
        }
        var bestPose = effectiveCurrent
        var bestScore = Float.POSITIVE_INFINITY
        for (pose in candidates) {
            val worldPt = BlossomArmIkRig.resolveArmPoseTargetWorldPoint(side, pose, deform)
            val screenPt = projector.projectUnclamped(worldPt) ?: continue
            val rawDist = hypot(screenNorm.x - screenPt.x, screenNorm.y - screenPt.y)
            val score = if (pose == effectiveCurrent) rawDist * 0.84f else rawDist
            if (score < bestScore) {
                bestScore = score
                bestPose = pose
            }
        }
        return bestPose
    }

    fun buildProjectedVulvaFrame(
        projector: BlossomCameraProjector,
        deform: VulvaDeformationState
    ): ProjectedVulvaFrame? {
        val leftHalfW = 0.44f + deform.leftOuter.coerceIn(0f, 1f) * 0.16f
        val rightHalfW = 0.44f + deform.rightOuter.coerceIn(0f, 1f) * 0.16f
        val centerP = projector.projectUnclamped(0f, 0.04f, 0.12f) ?: return null
        val leftP = projector.projectUnclamped(-leftHalfW, 0.02f, 0.14f) ?: return null
        val rightP = projector.projectUnclamped(rightHalfW, 0.02f, 0.14f) ?: return null
        val topP = projector.projectUnclamped(0f, 0.74f, 0.24f) ?: return null
        val botP = projector.projectUnclamped(0f, -0.68f, 0.04f) ?: return null

        val axX = (rightP.x - leftP.x) * 0.5f
        val axY = (rightP.y - leftP.y) * 0.5f
        val axLen = hypot(axX, axY)
        val dirX = if (axLen > 1e-4f) Offset(axX / axLen, axY / axLen) else Offset(1f, 0f)

        val ayX = (botP.x - topP.x) * 0.5f
        val ayY = (botP.y - topP.y) * 0.5f
        val ayLen = hypot(ayX, ayY)
        val dirY = if (ayLen > 1e-4f) Offset(ayX / ayLen, ayY / ayLen) else Offset(0f, 1f)

        val exactRx = axLen.coerceAtLeast(projector.projectRadiusX(0.42f, centerP.depth))
        val exactRy = ayLen.coerceAtLeast(projector.projectRadiusY(0.68f, centerP.depth))

        // Snug anatomical boundary + small finger-friendly cushion (~14% + 0.020 screen buffer)
        val hitRx = (exactRx * 1.14f + 0.020f).coerceAtLeast(0.036f)
        val hitRy = (exactRy * 1.12f + 0.022f).coerceAtLeast(0.044f)

        return ProjectedVulvaFrame(
            center = centerP.toOffset(),
            dirX = dirX,
            dirY = dirY,
            exactRx = exactRx,
            exactRy = exactRy,
            hitRx = hitRx,
            hitRy = hitRy
        )
    }

    private fun evaluateBreastEllipseDist(
        touch: Offset,
        projector: BlossomCameraProjector,
        worldCenter: FloatArray,
        worldRadius: Float
    ): Float {
        val p = projector.projectUnclamped(worldCenter) ?: return Float.POSITIVE_INFINITY
        if (p.x !in -0.25f..1.25f || p.y !in -0.25f..1.25f) return Float.POSITIVE_INFINITY
        val rx = (projector.projectRadiusX(worldRadius, p.depth) + 0.006f).coerceIn(0.026f, 0.26f)
        val ry = (projector.projectRadiusY(worldRadius, p.depth) + 0.006f).coerceIn(0.026f, 0.26f)
        return hypot((touch.x - p.x) / rx, (touch.y - p.y) / ry)
    }

    private fun evaluateHeadEllipseDist(
        touch: Offset,
        projector: BlossomCameraProjector
    ): Float {
        val faceCenter = floatArrayOf(
            0f,
            BlossomUpperBodyBuilder.HEAD_CENTER_Y - 0.04f,
            BlossomUpperBodyBuilder.HEAD_CENTER_Z + 0.48f
        )
        val p = projector.projectUnclamped(faceCenter) ?: return Float.POSITIVE_INFINITY
        if (p.x !in -0.25f..1.25f || p.y !in -0.25f..1.25f) return Float.POSITIVE_INFINITY
        val rx = (projector.projectRadiusX(0.76f, p.depth) + 0.010f).coerceIn(0.032f, 0.34f)
        val ry = (projector.projectRadiusY(0.94f, p.depth) + 0.010f).coerceIn(0.038f, 0.42f)
        return hypot((touch.x - p.x) / rx, (touch.y - p.y) / ry)
    }

    /**
     * Evaluates whether a touch inside [TouchTargetZone.HEAD] specifically lands over Blossom's
     * posed lower mouth / chin area (`ly ~ -0.44..-0.72` in head-local space), accounting for live
     * head turn, pitch, roll, and current jaw opening.
     */
    internal fun evaluateLowerMouthChinHit(
        touch: Offset,
        projector: BlossomCameraProjector,
        deform: VulvaDeformationState
    ): Boolean {
        val openFrac = deform.mouthOpen.coerceIn(0f, 1f)
        val mouthChinWorld = BlossomUpperBodyBuilder.transformHeadPoint(
            lx = 0f,
            ly = -0.54f - 0.08f * openFrac,
            lz = 0.60f,
            headTurn = deform.headTurn,
            headPitch = deform.headPitch,
            headRollOffset = deform.headRollOffset
        )
        val p = projector.projectUnclamped(mouthChinWorld) ?: return false
        if (p.x !in -0.15f..1.15f || p.y !in -0.15f..1.15f) return false
        val rx = (projector.projectRadiusX(0.32f, p.depth) + 0.018f).coerceIn(0.030f, 0.24f)
        val ry = (projector.projectRadiusY(0.28f + 0.05f * openFrac, p.depth) + 0.018f).coerceIn(0.030f, 0.22f)
        return hypot((touch.x - p.x) / rx, (touch.y - p.y) / ry) <= 1.0f
    }

    private fun evaluateGluteEllipseDist(
        touch: Offset,
        projector: BlossomCameraProjector,
        worldCenter: FloatArray,
        worldRadius: Float = 0.40f
    ): Float {
        val p = projector.projectUnclamped(worldCenter) ?: return Float.POSITIVE_INFINITY
        if (p.x !in -0.15f..1.15f || p.y !in -0.15f..1.15f) return Float.POSITIVE_INFINITY
        val rx = (projector.projectRadiusX(worldRadius, p.depth) + 0.004f).coerceIn(0.024f, 0.22f)
        val ry = (projector.projectRadiusY(worldRadius, p.depth) + 0.004f).coerceIn(0.024f, 0.22f)
        return hypot((touch.x - p.x) / rx, (touch.y - p.y) / ry)
    }

    private data class LegCapsuleHit(
        val dist: Float,
        val isLowerLegFoot: Boolean,
        val extendScreenDir: Offset
    )

    private fun evaluateHandCapsuleDist(
        touch: Offset,
        projector: BlossomCameraProjector,
        side: Float,
        deform: VulvaDeformationState
    ): Float {
        val (palmBase, palmTip) = BlossomArmIkRig.resolvePosedHandSegment(side, deform)
        return evaluateProjectedSegmentDist(
            touch = touch,
            projector = projector,
            worldA = palmBase,
            worldB = palmTip,
            radiusA = 0.28f,
            radiusB = 0.25f
        )
    }

    private fun evaluateLegCapsuleHit(
        touch: Offset,
        projector: BlossomCameraProjector,
        side: Float,
        deform: VulvaDeformationState
    ): LegCapsuleHit {
        val isLeft = side < 0f
        val spread = if (isLeft) deform.leftLegSpread else deform.rightLegSpread
        val extend = (if (isLeft) deform.leftLegExtend else deform.rightLegExtend).coerceIn(0f, 1f)
        val useIk = deform.betaRealismHipThighSwing ||
            deform.betaRealismFullFrontThigh ||
            extend > 1e-4f ||
            kotlin.math.abs(deform.leftKneeShift) > 1e-4f ||
            kotlin.math.abs(deform.rightKneeShift) > 1e-4f

        val thighStart: FloatArray
        val knee: FloatArray
        val ankle: FloatArray
        val toeTip: FloatArray
        val extendScreenDir: Offset

        if (useIk) {
            val pairSol = BlossomLegIkRig.solveLegPairIk(
                leftSpread = deform.leftLegSpread,
                rightSpread = deform.rightLegSpread,
                leftKneeShift = deform.leftKneeShift,
                rightKneeShift = deform.rightKneeShift,
                leftTremor = deform.leftLegTremor,
                rightTremor = deform.rightLegTremor,
                leftFootPlanted = deform.leftFootPlanted,
                rightFootPlanted = deform.rightFootPlanted,
                useUpperThighPivot = deform.betaRealismUpperThighPivot,
                useFullFrontThigh = deform.betaRealismFullFrontThigh,
                leftExtend = deform.leftLegExtend,
                rightExtend = deform.rightLegExtend
            )
            val sol = if (isLeft) pairSol.left else pairSol.right
            // Start upper thigh slightly distal to hip so vulva & iliac basin stay cleanly isolated
            val ts = sol.hip + (sol.knee - sol.hip) * 0.26f
            thighStart = floatArrayOf(ts.x, ts.y, ts.z)
            knee = floatArrayOf(sol.knee.x, sol.knee.y, sol.knee.z)
            ankle = floatArrayOf(sol.ankle.x, sol.ankle.y, sol.ankle.z)
            val toe = sol.poseFoot.origin + sol.poseFoot.axisY * 0.72f
            toeTip = floatArrayOf(toe.x, toe.y, toe.z)

            // Compute camera-projected screen direction of increasing leg extension (pulling foot away/downward)
            val extLo = (extend - 0.14f).coerceIn(0f, 1f)
            val extHi = (extend + 0.14f).coerceIn(0f, 1f).let { if (it <= extLo + 0.04f) (extLo + 0.14f).coerceAtMost(1f) else it }
            val pairLo = BlossomLegIkRig.solveLegPairIk(
                leftSpread = deform.leftLegSpread,
                rightSpread = deform.rightLegSpread,
                leftKneeShift = deform.leftKneeShift,
                rightKneeShift = deform.rightKneeShift,
                useUpperThighPivot = deform.betaRealismUpperThighPivot,
                useFullFrontThigh = deform.betaRealismFullFrontThigh,
                leftExtend = if (isLeft) extLo else deform.leftLegExtend,
                rightExtend = if (isLeft) deform.rightLegExtend else extLo
            )
            val pairHi = BlossomLegIkRig.solveLegPairIk(
                leftSpread = deform.leftLegSpread,
                rightSpread = deform.rightLegSpread,
                leftKneeShift = deform.leftKneeShift,
                rightKneeShift = deform.rightKneeShift,
                useUpperThighPivot = deform.betaRealismUpperThighPivot,
                useFullFrontThigh = deform.betaRealismFullFrontThigh,
                leftExtend = if (isLeft) extHi else deform.leftLegExtend,
                rightExtend = if (isLeft) deform.rightLegExtend else extHi
            )
            val solLo = if (isLeft) pairLo.left else pairLo.right
            val solHi = if (isLeft) pairHi.left else pairHi.right
            val pLo = projector.projectUnclamped(solLo.ankle.x, solLo.ankle.y, solLo.ankle.z)
            val pHi = projector.projectUnclamped(solHi.ankle.x, solHi.ankle.y, solHi.ankle.z)
            extendScreenDir = if (pLo != null && pHi != null) {
                val dx = pHi.x - pLo.x
                val dy = pHi.y - pLo.y
                val len = hypot(dx, dy)
                if (len > 1e-4f) Offset(dx / len, dy / len) else Offset(0f, 1f)
            } else {
                Offset(0f, 1f)
            }
        } else {
            // Legacy transform fallback (preserves exact compatibility for non-IK unit tests)
            thighStart = BlossomSdfBodyBuilder.transformLegPoint(side * 1.32f, -0.48f, 0.44f, side, spread, 0.65f)
            knee = BlossomSdfBodyBuilder.transformLegPoint(
                side * BlossomSdfBodyBuilder.KNEE_BIND_AX,
                BlossomSdfBodyBuilder.KNEE_BIND_Y,
                BlossomSdfBodyBuilder.KNEE_BIND_Z,
                side,
                spread,
                1.0f
            )
            ankle = BlossomSdfBodyBuilder.transformLegPoint(side * 1.74f, -4.60f, -0.96f, side, spread, 1.0f)
            toeTip = BlossomSdfBodyBuilder.transformLegPoint(side * 1.78f, -5.22f, -1.04f, side, spread, 1.0f)
            val pK = projector.projectUnclamped(knee)
            val pA = projector.projectUnclamped(ankle)
            extendScreenDir = if (pK != null && pA != null) {
                val dx = pA.x - pK.x
                val dy = pA.y - pK.y
                val len = hypot(dx, dy)
                if (len > 1e-4f) Offset(dx / len, dy / len) else Offset(0f, 1f)
            } else {
                Offset(0f, 1f)
            }
        }

        // Upper thigh capsule stops slightly proximal to the knee cap so grabbing the shin/calf/ankle/foot
        // cleanly triggers manual leg extension/flexion while grabbing the thigh or knee triggers spread/adduct.
        val upperKnee = floatArrayOf(
            thighStart[0] + (knee[0] - thighStart[0]) * 0.94f,
            thighStart[1] + (knee[1] - thighStart[1]) * 0.94f,
            thighStart[2] + (knee[2] - thighStart[2]) * 0.94f
        )
        val shinStart = floatArrayOf(
            knee[0] + (ankle[0] - knee[0]) * 0.14f,
            knee[1] + (ankle[1] - knee[1]) * 0.14f,
            knee[2] + (ankle[2] - knee[2]) * 0.14f
        )

        val dThigh = evaluateProjectedSegmentDist(
            touch = touch,
            projector = projector,
            worldA = thighStart,
            worldB = upperKnee,
            radiusA = 0.52f,
            radiusB = 0.44f
        )
        val dShin = evaluateProjectedSegmentDist(
            touch = touch,
            projector = projector,
            worldA = shinStart,
            worldB = ankle,
            radiusA = 0.40f,
            radiusB = 0.28f
        )
        val dFoot = evaluateProjectedSegmentDist(
            touch = touch,
            projector = projector,
            worldA = ankle,
            worldB = toeTip,
            radiusA = 0.30f,
            radiusB = 0.26f
        )
        val dLower = minOf(dShin, dFoot)
        return if (dLower <= dThigh) {
            LegCapsuleHit(dist = dLower, isLowerLegFoot = true, extendScreenDir = extendScreenDir)
        } else {
            LegCapsuleHit(dist = dThigh, isLowerLegFoot = false, extendScreenDir = extendScreenDir)
        }
    }

    private fun evaluateProjectedSegmentDist(
        touch: Offset,
        projector: BlossomCameraProjector,
        worldA: FloatArray,
        worldB: FloatArray,
        radiusA: Float,
        radiusB: Float
    ): Float {
        val pA = projector.projectUnclamped(worldA) ?: return Float.POSITIVE_INFINITY
        val pB = projector.projectUnclamped(worldB) ?: return Float.POSITIVE_INFINITY
        if ((pA.x < -0.35f && pB.x < -0.35f) || (pA.x > 1.35f && pB.x > 1.35f) ||
            (pA.y < -0.35f && pB.y < -0.35f) || (pA.y > 1.35f && pB.y > 1.35f)
        ) {
            return Float.POSITIVE_INFINITY
        }

        val abX = pB.x - pA.x
        val abY = pB.y - pA.y
        val abLen2 = abX * abX + abY * abY
        val t = if (abLen2 > 1e-6f) {
            (((touch.x - pA.x) * abX + (touch.y - pA.y) * abY) / abLen2).coerceIn(0f, 1f)
        } else {
            0f
        }
        val cx = pA.x + abX * t
        val cy = pA.y + abY * t
        val depth = pA.depth + (pB.depth - pA.depth) * t
        val rWorld = radiusA + (radiusB - radiusA) * t
        val rx = (projector.projectRadiusX(rWorld, depth) * 1.04f + 0.010f).coerceIn(0.026f, 0.24f)
        val ry = (projector.projectRadiusY(rWorld, depth) * 1.04f + 0.010f).coerceIn(0.026f, 0.24f)
        return hypot((touch.x - cx) / rx, (touch.y - cy) / ry)
    }
}
