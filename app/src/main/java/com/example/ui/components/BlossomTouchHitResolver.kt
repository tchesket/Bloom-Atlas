package com.example.ui.components

import kotlin.math.abs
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
    val legExtendScreenDir: Offset = Offset(0f, 1f),
    /**
     * For a breast: where one unit of its drag offset moves it on screen (x then y offset, each a screen x, y pair),
     * so a drag can be turned into the offset that follows the finger from any camera.
     */
    val breastDragAxes: FloatArray? = null
)

/**
 * Turns a screen drag on a breast into its drag offset (x, y) from the screen directions its offset axes take
 * ([TouchHitResult.breastDragAxes]). The drag is split along those directions at the usual [gain]; an axis seen nearly
 * end-on (it runs into the screen) takes none of it, so a drag the breast cannot follow moves it nowhere instead of
 * sideways. With both axes seen square on this is the plain screen x/y mapping.
 */
internal fun breastDragDelta(axes: FloatArray, rawDx: Float, rawDy: Float, gain: Float): Offset {
    val lx = hypot(axes[0], axes[1])
    val ly = hypot(axes[2], axes[3])
    val longest = maxOf(lx, ly)
    if (longest < 1e-6f) return Offset.Zero
    fun visible(len: Float): Float {
        val t = ((len / longest - 0.15f) / 0.30f).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
    val du = if (lx > 1e-6f) (rawDx * axes[0] + rawDy * axes[1]) / lx * visible(lx) else 0f
    val dv = if (ly > 1e-6f) (rawDx * axes[2] + rawDy * axes[3]) / ly * visible(ly) else 0f
    return Offset(du * gain, dv * gain)
}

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
    aspect: Float,
    private val supportLevel: Float = 0f,
    private val toesTucked: Boolean = false,
    /** How far she sits up on her back ([SitUpBend.angle]): points are bent with her before they are projected. */
    private val sitUpAngle: Float = 0f,
    /** Her lower back bent on her back: points go with her trunk there, those on her face with her neck too. */
    private val lying: LyingBend? = null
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

        val cosPitch = cos(pitchRad)
        val sinPitch = sin(pitchRad)
        val sinYaw = sin(yawRad)
        val cosYaw = cos(yawRad)
        val g = cam.ground
        if (cam.allFours && g != null && !g.isAllFours) {
            // Another ground ([Ground]): as the renderer's camera.
            eyeX = cam.targetX - radius * cosPitch * (sinYaw * g.sideX + cosYaw * g.fwdX) + radius * sinPitch * g.upX
            eyeY = cam.targetY - radius * cosPitch * (sinYaw * g.sideY + cosYaw * g.fwdY) + radius * sinPitch * g.upY
            eyeZ = cam.targetZ - radius * cosPitch * (sinYaw * g.sideZ + cosYaw * g.fwdZ) + radius * sinPitch * g.upZ
            val fx = cam.targetX - eyeX
            val fy = cam.targetY - eyeY
            val fz = cam.targetZ - eyeZ
            val fLen = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-6f)
            fwdX = fx / fLen
            fwdY = fy / fLen
            fwdZ = fz / fLen
            val rx = fwdY * g.upZ - fwdZ * g.upY
            val ry = fwdZ * g.upX - fwdX * g.upZ
            val rz = fwdX * g.upY - fwdY * g.upX
            val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-6f)
            rightX = rx / rLen
            rightY = ry / rLen
            rightZ = rz / rLen
        } else if (cam.allFours) {
            val upWy = BlossomBodyBuilder.ALL_FOURS_UP_Y
            val upWz = BlossomBodyBuilder.ALL_FOURS_UP_Z
            val fwdWy = BlossomBodyBuilder.ALL_FOURS_FWD_Y
            val fwdWz = BlossomBodyBuilder.ALL_FOURS_FWD_Z
            eyeX = cam.targetX - radius * cosPitch * sinYaw
            eyeY = cam.targetY - radius * cosPitch * cosYaw * fwdWy + radius * sinPitch * upWy
            eyeZ = cam.targetZ - radius * cosPitch * cosYaw * fwdWz + radius * sinPitch * upWz

            val fx = cam.targetX - eyeX
            val fy = cam.targetY - eyeY
            val fz = cam.targetZ - eyeZ
            val fLen = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-6f)
            fwdX = fx / fLen
            fwdY = fy / fLen
            fwdZ = fz / fLen

            // right = normalize(fwd x worldUp(0, upWy, upWz))
            val rx = fwdY * upWz - fwdZ * upWy
            val ry = -fwdX * upWz
            val rz = fwdX * upWy
            val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-6f)
            rightX = rx / rLen
            rightY = ry / rLen
            rightZ = rz / rLen
        } else {
            eyeX = cam.targetX + radius * cosPitch * sinYaw
            eyeY = cam.targetY + radius * sinPitch
            eyeZ = cam.targetZ + radius * cosPitch * cosYaw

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
        }

        // camUp = right x fwd
        upX = rightY * fwdZ - rightZ * fwdY
        upY = rightZ * fwdX - rightX * fwdZ
        upZ = rightX * fwdY - rightY * fwdX
    }

    /**
     * Projects a 3D world point to unclamped normalized screen space `(0..1, 0..1)`.
     * Returns `null` if the point lies behind or on the camera near plane.
     */
    /** [headRigid] is 1 for points on her skull or face, which lift with her head as one piece on all fours. */
    private val drawnScratch = FloatArray(3)

    fun projectUnclamped(wx: Float, wy: Float, wz: Float, headRigid: Float = 0f, lying: LyingBend? = this.lying,
                         sitUpAngle: Float = this.sitUpAngle): ProjectedScreenPoint? {
        val support = if (supportLevel != 0f || toesTucked) {
            val p = BlossomArmIkRig.Vec3(wx, wy, wz)
            AllFoursSupport.posed(if (toesTucked) AllFoursSupport.lifted(p) else p, supportLevel, headRigid)
        } else null
        // With her lower back bent on her back the renderer draws her trunk bent with it, and her head with her neck.
        val at = drawnScratch
        at[0] = wx; at[1] = support?.y ?: wy; at[2] = support?.z ?: wz
        if (lying != null) {
            if (headRigid > 0f) lying.neck?.draw(at[0], at[1], at[2], 0f, at)
            lying.bend(at[0], at[1], at[2], at)
        }
        // Sitting up, the renderer draws everything above her hips bent up with her ([SitUpBend]).
        if (sitUpAngle > 0f && support == null) SitUpBend.bend(at[0], at[1], at[2], sitUpAngle, at)
        val dx = at[0] - eyeX
        val dy = at[1] - eyeY
        val dz = at[2] - eyeZ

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

    /** A point of her legs: neither sitting up nor her lower back moves them, however far up over her they are raised. */
    fun projectLeg(x: Float, y: Float, z: Float): ProjectedScreenPoint? = projectUnclamped(x, y, z, lying = null, sitUpAngle = 0f)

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
     * Projects her body as it is drawn. On all fours the shader lifts her pelvis when her toes are tucked and
     * bends her spine and neck with the support level, and the plug, speculum and canal toys go through the same
     * warp as her body, so every touch target is projected through it too.
     */
    internal fun posedProjector(cam: VulvaCamera3D, aspect: Float, deform: VulvaDeformationState) =
        BlossomCameraProjector(cam, aspect, if (deform.allFoursMode) deform.supportLevel else 0f,
            deform.allFoursMode && deform.toesTucked, SitUpBend.angle(deform), LyingBend.of(deform))

    /**
     * When a touch lands on the butt plug's flared base, the screen-normalized displacement of the base over the
     * plug's full draw-out (for following the finger along its axis); null when it misses.
     */
    fun resolveButtPlugBaseTouch(
        rawScreenNorm: Offset,
        cam: VulvaCamera3D,
        aspect: Float,
        anchor: BlossomButtPlugBuilder.ButtPlugAnchor,
        deform: VulvaDeformationState
    ): Offset? {
        val projector = posedProjector(cam, aspect, deform)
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

    /**
     * When the touch lands on the speculum's outer end (by the handle), the screen displacement of that grip over the
     * full insertion travel; null otherwise.
     */
    fun resolveSpeculumGripTouch(
        rawScreenNorm: Offset,
        cam: VulvaCamera3D,
        aspect: Float,
        anchor: BlossomSpeculumBuilder.SpeculumAnchor,
        deform: VulvaDeformationState
    ): Offset? {
        val projector = posedProjector(cam, aspect, deform)
        val grip = projector.projectUnclamped(anchor.gripX, anchor.gripY, anchor.gripZ) ?: return null
        val rx = projector.projectRadiusX(anchor.radius, grip.depth)
        val ry = projector.projectRadiusY(anchor.radius, grip.depth)
        if (!BlossomButtPlugDrag.hitsBase(rawScreenNorm.x, rawScreenNorm.y, grip.x, grip.y, rx, ry)) return null
        val t = BlossomSpeculumBuilder.MAX_IN - BlossomSpeculumBuilder.MIN_IN
        val deep = projector.projectUnclamped(
            anchor.gripX + anchor.axisX * t, anchor.gripY + anchor.axisY * t, anchor.gripZ + anchor.axisZ * t
        ) ?: return Offset(0f, 0f)
        return Offset(deep.x - grip.x, deep.y - grip.y)
    }

    fun resolveTouchZone(
        rawScreenNorm: Offset,
        cam: VulvaCamera3D,
        aspect: Float,
        deform: VulvaDeformationState,
        showFullBody: Boolean
    ): TouchHitResult {
        val projector = posedProjector(cam, aspect, deform)
        val hit = resolveOnHer(rawScreenNorm, projector, deform, showFullBody)
        if (!showFullBody || !LegRaise.any(deform)) return hit
        // A raised leg can be in front of what is found first: then the finger is on the leg.
        val behind = when (hit.zone) {
            TouchTargetZone.VULVA -> projector.projectUnclamped(0f, -0.12f, 0.05f)
            TouchTargetZone.LEFT_BREAST, TouchTargetZone.RIGHT_BREAST -> projector.projectUnclamped(0f, BlossomUpperBodyBuilder.BREAST_CENTER_Y, 0f)
            TouchTargetZone.HEAD -> projector.projectUnclamped(0f, 6.4f, -0.6f)
            TouchTargetZone.LEFT_HAND, TouchTargetZone.RIGHT_HAND ->
                PoseHandles.seen(PoseHandle(PosePart.HAND, if (hit.zone == TouchTargetZone.LEFT_HAND) -1f else 1f), deform, projector)
            else -> null
        } ?: return hit
        val legs = BlossomLegIkRig.legsOf(deform)
        val side = floatArrayOf(-1f, 1f).filter { LegRaise.of(deform, it) > LegRaise.NONE }
            .map { it to evaluateLegCapsuleHit(rawScreenNorm, projector, it, deform, legs) }
            .filter { (_, leg) -> leg.dist <= 1f && leg.depth < behind.depth - IN_FRONT }.minByOrNull { it.second.depth } ?: return hit
        return legTouch(side.second, side.first < 0f, projector, deform, solved = true)
    }

    /** A raised leg this much nearer the camera than something else on her is in front of it. */
    private const val IN_FRONT = 0.3f

    private fun legTouch(leg: LegCapsuleHit, isLeft: Boolean, projector: BlossomCameraProjector, deform: VulvaDeformationState, solved: Boolean) = TouchHitResult(
        zone = if (isLeft) TouchTargetZone.LEFT_LEG else TouchTargetZone.RIGHT_LEG,
        isLowerLegFoot = leg.isLowerLegFoot,
        legExtendScreenDir = if (solved && !deform.allFoursMode) resolveIkLegExtendScreenDir(projector, side = if (isLeft) -1f else +1f, deform = deform)
            else leg.extendScreenDir
    )

    /** What on her a finger is on, in the order her parts take it. */
    private fun resolveOnHer(rawScreenNorm: Offset, projector: BlossomCameraProjector, deform: VulvaDeformationState, showFullBody: Boolean): TouchHitResult {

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
            // In side views both projected axes can become parallel. Bound the
            // hit area so the resulting strip cannot capture distant feet or arms.
            // (The all-fours placement on her back turns the vulva the same way.)
            val withinBounds = !(deform.allFoursMode || OnBackTilt.allFoursPlacement(deform)) ||
                relX*relX + relY*relY <=
                vulvaFrame.hitRx*vulvaFrame.hitRx + vulvaFrame.hitRy*vulvaFrame.hitRy
            if (withinBounds && vulvaHitDistSq <= 1.0f) {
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

        if (deform.allFoursMode && vulvaHitCandidate == null) {
            fun armDistance(side: Float): Float {
                val free = FreeLegPose.of(deform)
                val back = free?.back
                // The same solution her arms are drawn with: planted, or a free pose's free arm.
                val arm = BlossomArmIkRig.solveAllFoursSupportArm(side, supportLevel = deform.supportLevel, back = back,
                    free = free?.arm(side), legs = if (free?.arm(side) != null) BlossomLegIkRig.freePoseLegs(deform) else null,
                    ground = free?.ground ?: Ground.ALL_FOURS, offAllFours = free != null && free.position != FreePosition.ALL_FOURS)
                // A free pose's lower back tips her whole body about her shoulders: her arms are drawn tipped.
                val tipped = FloatArray(3)
                fun drawn(v: BlossomArmIkRig.Vec3): BlossomArmIkRig.Vec3 {
                    if (back == null) return v
                    back.tip(v.x, v.y, v.z, tipped)
                    return BlossomArmIkRig.Vec3(tipped[0], tipped[1], tipped[2])
                }
                fun segment(a0: BlossomArmIkRig.Vec3, b0: BlossomArmIkRig.Vec3, radius: Float): Float {
                    val a = drawn(a0)
                    val b = drawn(b0)
                    return evaluateProjectedSegmentDist(rawScreenNorm, projector, a.x, a.y, a.z, b.x, b.y, b.z, radius, radius)
                }
                return minOf(
                    segment(arm.shoulder, arm.elbow, 0.32f),
                    segment(arm.elbow, arm.wrist, 0.24f),
                    segment(arm.wrist, arm.wrist + arm.poseHand.axisY * 1.1f, 0.25f)
                )
            }
            val left = armDistance(-1f)
            val right = armDistance(1f)
            if (minOf(left, right) <= 1f) {
                return TouchHitResult(if (left <= right) TouchTargetZone.LEFT_HAND else TouchTargetZone.RIGHT_HAND)
            }
        }

        // Evaluate posed hands early so an actively raised hand resting on the breast, mouth, or outer vulva
        // rim can still be grabbed and dragged back to rest or to another predefined pose without breaking
        // inner-vulva touch priority. Disabled in All Fours because hands bear weight on the table.
        val leftHandPosed = !deform.allFoursMode && ((deform.backArm(-1f)?.share ?: 0f) > 0.15f || deform.leftArmPose != BlossomArmPose.REST && deform.leftArmProgress > 0.15f ||
            (deform.leftArmPose == BlossomArmPose.REST && deform.rightArmPose == BlossomArmPose.REST && deform.selfSpreadPose > 0.15f))
        val rightHandPosed = !deform.allFoursMode && ((deform.backArm(1f)?.share ?: 0f) > 0.15f || deform.rightArmPose != BlossomArmPose.REST && deform.rightArmProgress > 0.15f ||
            (deform.leftArmPose == BlossomArmPose.REST && deform.rightArmPose == BlossomArmPose.REST && deform.selfSpreadPose > 0.15f))

        // Inner vulva always wins over hands so spreading/touching labia never misfires.
        // Fast-path skips both arm-IK hand capsule solves when inner vulva wins or neither hand is posed.
        if (vulvaHitCandidate != null && ((!leftHandPosed && !rightHandPosed) || vulvaHitDistSq <= 0.62f)) {
            return vulvaHitCandidate
        }

        // Lazily compute hand capsule distances only when actually needed.
        var leftHandDist = Float.NaN
        var rightHandDist = Float.NaN

        // Actively posed hands take priority over outer vulva margin, breasts, and face so the user
        // can seamlessly grab her posed hand and drag it to a new position or back to rest.
        val posedLeftDist = if (leftHandPosed) {
            leftHandDist = evaluateHandCapsuleDist(rawScreenNorm, projector, side = -1f, deform = deform)
            leftHandDist
        } else {
            Float.POSITIVE_INFINITY
        }
        val posedRightDist = if (rightHandPosed) {
            rightHandDist = evaluateHandCapsuleDist(rawScreenNorm, projector, side = +1f, deform = deform)
            rightHandDist
        } else {
            Float.POSITIVE_INFINITY
        }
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
            1.48f + 0.24f * sizeNorm + 0.46f * effectiveBoost + (if (deform.allFoursMode) 0.12f else 0f)
        val supineShiftX = if (deform.allFoursMode) 0f else 0.04f * sizeNorm
        val leftBreastDist = evaluateBreastEllipseDist(
            touch = rawScreenNorm,
            projector = projector,
            wx = -(BlossomUpperBodyBuilder.BREAST_CENTER_AX + supineShiftX) + deform.leftBreastX * 0.22f,
            wy = BlossomUpperBodyBuilder.BREAST_CENTER_Y + deform.leftBreastY * 0.20f,
            wz = breastZ,
            worldRadius = worldBreastR
        )
        val rightBreastDist = evaluateBreastEllipseDist(
            touch = rawScreenNorm,
            projector = projector,
            wx = (BlossomUpperBodyBuilder.BREAST_CENTER_AX + supineShiftX) + deform.rightBreastX * 0.22f,
            wy = BlossomUpperBodyBuilder.BREAST_CENTER_Y + deform.rightBreastY * 0.20f,
            wz = breastZ,
            worldRadius = worldBreastR
        )
        if (leftBreastDist <= 1.0f || rightBreastDist <= 1.0f) {
            val isLeft = leftBreastDist <= rightBreastDist
            val zone = if (isLeft) TouchTargetZone.LEFT_BREAST else TouchTargetZone.RIGHT_BREAST
            // Where a unit of each drag offset moves this breast on screen (it moves 0.22 across and 0.20 along her body).
            val bx = if (isLeft) -(BlossomUpperBodyBuilder.BREAST_CENTER_AX + supineShiftX) + deform.leftBreastX * 0.22f
                else (BlossomUpperBodyBuilder.BREAST_CENTER_AX + supineShiftX) + deform.rightBreastX * 0.22f
            val by = BlossomUpperBodyBuilder.BREAST_CENTER_Y + (if (isLeft) deform.leftBreastY else deform.rightBreastY) * 0.20f
            val p0 = projector.projectUnclamped(bx, by, breastZ)
            val px = projector.projectUnclamped(bx + 0.22f, by, breastZ)
            val py = projector.projectUnclamped(bx, by + 0.20f, breastZ)
            val axes = if (p0 != null && px != null && py != null) {
                floatArrayOf(px.x - p0.x, px.y - p0.y, py.x - p0.x, py.y - p0.y)
            } else null
            return TouchHitResult(zone = zone, breastDragAxes = axes)
        }

        // 3. PRIORITY 3 — Snug 3D-Projected Head & Face Ellipse (allows persistent side-to-side face turning,
        //    plus press-and-hold lower mouth/chin drag to smoothly pull her mouth open or shut!)
        val headDist = evaluateHeadEllipseDist(rawScreenNorm, projector, deform)
        if (headDist <= 1.0f) {
            val isMouthChin = evaluateLowerMouthChinHit(rawScreenNorm, projector, deform)
            return TouchHitResult(zone = TouchTargetZone.HEAD, isLowerMouthChin = isMouthChin)
        }

        // 4. Snug 3D-Projected IK Thigh / Lower-Leg & Foot Capsules
        //    Tracks live spread + leg extension + knee shift; distinguishes upper thigh (spread/adduct)
        //    from lower leg / shin / ankle / foot (manual pull-down to extend or push-up to flex).
        //    Solve pair IK once for both legs and defer finite-difference extendScreenDir until a leg wins.
        val useLegIk = deform.allFoursMode ||
            deform.betaRealismHipThighSwing ||
            deform.betaRealismFullFrontThigh ||
            deform.leftLegExtend.coerceIn(0f, 1f) > 1e-4f ||
            deform.rightLegExtend.coerceIn(0f, 1f) > 1e-4f ||
            kotlin.math.abs(deform.leftKneeShift) > 1e-4f ||
            kotlin.math.abs(deform.rightKneeShift) > 1e-4f ||
            (!deform.allFoursMode && deform.frogLegs > 1e-4f) || LegRaise.any(deform)
        val sharedPairSol = if (useLegIk) {
            BlossomLegIkRig.solveLegPairIk(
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
                rightExtend = deform.rightLegExtend,
                toesTucked = deform.toesTucked,
                allFoursMode = deform.allFoursMode,
                frog = if (deform.allFoursMode) 0f else deform.frogLegs,
                freePose = FreeLegPose.of(deform),
                leftRaise = LegRaise.of(deform, -1f),
                rightRaise = LegRaise.of(deform, 1f)
            )
        } else null
        val leftLegHit = evaluateLegCapsuleHit(rawScreenNorm, projector, side = -1f, deform = deform, sharedPairSol = sharedPairSol)
        val rightLegHit = evaluateLegCapsuleHit(rawScreenNorm, projector, side = +1f, deform = deform, sharedPairSol = sharedPairSol)
        val bestLegDist = minOf(leftLegHit.dist, rightLegHit.dist)

        if (bestLegDist <= 1.0f) {
            val isLeft = leftLegHit.dist <= rightLegHit.dist
            return legTouch(if (isLeft) leftLegHit else rightLegHit, isLeft, projector, deform, solved = sharedPairSol != null)
        }

        // 5. Snug 3D-Projected Resting Left & Right Hands (disabled in All Fours where hands support body weight)
        if (!deform.allFoursMode) {
            if (leftHandDist.isNaN()) {
                leftHandDist = evaluateHandCapsuleDist(rawScreenNorm, projector, side = -1f, deform = deform)
            }
            if (rightHandDist.isNaN()) {
                rightHandDist = evaluateHandCapsuleDist(rawScreenNorm, projector, side = +1f, deform = deform)
            }
            if (leftHandDist <= 1.0f || rightHandDist <= 1.0f) {
                return TouchHitResult(
                    zone = if (leftHandDist <= rightHandDist) TouchTargetZone.LEFT_HAND else TouchTargetZone.RIGHT_HAND
                )
            }
        }

        // 6. Everything else (upper arms, forearms, waist, belly, shoulders, neck, mattress, background) -> NONE!
        return TouchHitResult(zone = TouchTargetZone.NONE)
    }

    private val ARM_POSE_CANDIDATES = arrayOf(
        BlossomArmPose.REST,
        BlossomArmPose.UPPER_CHEST_REST,
        BlossomArmPose.GRAB_BREAST,
        BlossomArmPose.HAND_OVER_MOUTH,
        BlossomArmPose.SPREAD_LABIA_1H_V
    )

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
        val projector = posedProjector(cam, aspect, deform)
        val effectiveCurrent = if (currentPose == BlossomArmPose.SPREAD_LABIA_2H) {
            BlossomArmPose.SPREAD_LABIA_1H_V
        } else {
            currentPose
        }
        var bestPose = effectiveCurrent
        var bestScore = Float.POSITIVE_INFINITY
        // With a vibrator or dildo in, her hand can be dragged onto it to take hold of it.
        val toyInReach = BlossomCanalToyBuilder.isToy(deform.canalToy) && !deform.showSpeculum &&
            BlossomCanalToyBuilder.publishedHandGrip != null
        val candidates = if (toyInReach) ARM_POSE_CANDIDATES + BlossomArmPose.HOLD_TOY else ARM_POSE_CANDIDATES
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
        fun project(x: Float, y: Float, z: Float) = when {
            deform.allFoursMode -> projector.projectUnclamped(PelvisJoint.allFoursSurface(deform, x, y, z))
            OnBackTilt.active(deform) -> projector.projectUnclamped(OnBackTilt.surface(deform, x, y, z))
            else -> projector.projectUnclamped(x, y, z)
        }
        val centerP = project(0f, 0.04f, 0.12f) ?: return null
        val leftP = project(-leftHalfW, 0.02f, 0.14f) ?: return null
        val rightP = project(rightHalfW, 0.02f, 0.14f) ?: return null
        val topP = project(0f, 0.74f, 0.24f) ?: return null
        val botP = project(0f, -0.68f, 0.04f) ?: return null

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
        wx: Float,
        wy: Float,
        wz: Float,
        worldRadius: Float
    ): Float {
        val p = projector.projectUnclamped(wx, wy, wz) ?: return Float.POSITIVE_INFINITY
        if (p.x !in -0.25f..1.25f || p.y !in -0.25f..1.25f) return Float.POSITIVE_INFINITY
        val rx = (projector.projectRadiusX(worldRadius, p.depth) + 0.006f).coerceIn(0.026f, 0.26f)
        val ry = (projector.projectRadiusY(worldRadius, p.depth) + 0.006f).coerceIn(0.026f, 0.26f)
        return hypot((touch.x - p.x) / rx, (touch.y - p.y) / ry)
    }

    private fun evaluateHeadEllipseDist(
        touch: Offset,
        projector: BlossomCameraProjector,
        deform: VulvaDeformationState
    ): Float {
        val c = floatArrayOf(0f, BlossomUpperBodyBuilder.HEAD_CENTER_Y - 0.04f, BlossomUpperBodyBuilder.HEAD_CENTER_Z + 0.48f)
        // A free pose lying down lets her head down onto the ground ([FreeNeck]).
        FreeLegPose.of(deform)?.neck?.draw(c[0], c[1], c[2], 0f, c)
        val p = projector.projectUnclamped(c[0], c[1], c[2]) ?: return Float.POSITIVE_INFINITY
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
        // A free pose lying down lets her head down onto the ground ([FreeNeck]).
        FreeLegPose.of(deform)?.neck?.draw(mouthChinWorld[0], mouthChinWorld[1], mouthChinWorld[2], 0f, mouthChinWorld)
        val p = projector.projectUnclamped(mouthChinWorld[0], mouthChinWorld[1], mouthChinWorld[2], headRigid = 1f) ?: return false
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
        val extendScreenDir: Offset,
        /** How far from the camera it is there. */
        val depth: Float
    )

    /** How far a finger is from a limb's capsule on screen (1 at its edge), and how far from the camera it is there. */
    private class SegmentHit(val dist: Float, val depth: Float)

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

    private fun resolveIkLegExtendScreenDir(
        projector: BlossomCameraProjector,
        side: Float,
        deform: VulvaDeformationState
    ): Offset {
        val isLeft = side < 0f
        val extend = (if (isLeft) deform.leftLegExtend else deform.rightLegExtend).coerceIn(0f, 1f)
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
            rightExtend = if (isLeft) deform.rightLegExtend else extLo,
            frog = if (deform.allFoursMode) 0f else deform.frogLegs,
            freePose = FreeLegPose.of(deform),
            leftRaise = LegRaise.of(deform, -1f),
            rightRaise = LegRaise.of(deform, 1f)
        )
        val pairHi = BlossomLegIkRig.solveLegPairIk(
            leftSpread = deform.leftLegSpread,
            rightSpread = deform.rightLegSpread,
            leftKneeShift = deform.leftKneeShift,
            rightKneeShift = deform.rightKneeShift,
            useUpperThighPivot = deform.betaRealismUpperThighPivot,
            useFullFrontThigh = deform.betaRealismFullFrontThigh,
            leftExtend = if (isLeft) extHi else deform.leftLegExtend,
            rightExtend = if (isLeft) deform.rightLegExtend else extHi,
            frog = if (deform.allFoursMode) 0f else deform.frogLegs,
            freePose = FreeLegPose.of(deform),
            leftRaise = LegRaise.of(deform, -1f),
            rightRaise = LegRaise.of(deform, 1f)
        )
        val solLo = if (isLeft) pairLo.left else pairLo.right
        val solHi = if (isLeft) pairHi.left else pairHi.right
        val pLo = projector.projectLeg(solLo.ankle.x, solLo.ankle.y, solLo.ankle.z)
        val pHi = projector.projectLeg(solHi.ankle.x, solHi.ankle.y, solHi.ankle.z)
        return if (pLo != null && pHi != null) {
            val dx = pHi.x - pLo.x
            val dy = pHi.y - pLo.y
            val len = hypot(dx, dy)
            if (len > 1e-4f) Offset(dx / len, dy / len) else Offset(0f, 1f)
        } else {
            Offset(0f, 1f)
        }
    }

    private fun evaluateLegCapsuleHit(
        touch: Offset,
        projector: BlossomCameraProjector,
        side: Float,
        deform: VulvaDeformationState,
        sharedPairSol: BlossomLegIkRig.LegPairIkSolution?
    ): LegCapsuleHit {
        val isLeft = side < 0f
        val tsX: Float; val tsY: Float; val tsZ: Float
        val knX: Float; val knY: Float; val knZ: Float
        val anX: Float; val anY: Float; val anZ: Float
        val toX: Float; val toY: Float; val toZ: Float
        val extendScreenDir: Offset

        if (sharedPairSol != null) {
            val sol = if (isLeft) sharedPairSol.left else sharedPairSol.right
            // A free pose's lower back turns her legs with her pelvis ([FreeBack.pelvis]): the capsules as drawn.
            val back = sol.free?.back
            fun drawn(x: Float, y: Float, z: Float): FloatArray =
                FloatArray(3).also { if (back == null) { it[0] = x; it[1] = y; it[2] = z } else back.pelvis(x, y, z, it) }
            // Start upper thigh slightly distal to hip so vulva & iliac basin stay cleanly isolated
            val ts = drawn(sol.hip.x + (sol.knee.x - sol.hip.x) * 0.26f, sol.hip.y + (sol.knee.y - sol.hip.y) * 0.26f,
                sol.hip.z + (sol.knee.z - sol.hip.z) * 0.26f)
            tsX = ts[0]; tsY = ts[1]; tsZ = ts[2]
            val kn = drawn(sol.knee.x, sol.knee.y, sol.knee.z)
            knX = kn[0]; knY = kn[1]; knZ = kn[2]
            val an = drawn(sol.ankle.x, sol.ankle.y, sol.ankle.z)
            anX = an[0]; anY = an[1]; anZ = an[2]
            val reach = if (sol.toesTucked) 1.08f else if (deform.allFoursMode) 1.24f else 0.72f
            val roll = if (sol.toesTucked) 0.38f else 0f
            val to = drawn(sol.poseFoot.origin.x + sol.poseFoot.axisY.x * reach + sol.poseFoot.axisZ.x * roll,
                sol.poseFoot.origin.y + sol.poseFoot.axisY.y * reach + sol.poseFoot.axisZ.y * roll,
                sol.poseFoot.origin.z + sol.poseFoot.axisY.z * reach + sol.poseFoot.axisZ.z * roll)
            toX = to[0]; toY = to[1]; toZ = to[2]
            extendScreenDir = if (deform.allFoursMode) {
                val knee = projector.projectLeg(knX, knY, knZ)
                val ankle = projector.projectLeg(anX, anY, anZ)
                if (knee != null && ankle != null) knee.toOffset() - ankle.toOffset() else Offset.Zero
            } else Offset(0f, 1f)
        } else {
            val spread = if (isLeft) deform.leftLegSpread else deform.rightLegSpread
            // Legacy transform fallback (preserves exact compatibility for non-IK unit tests)
            val thighStart = BlossomSdfBodyBuilder.transformLegPoint(side * 1.32f, -0.48f, 0.44f, side, spread, 0.65f)
            val knee = BlossomSdfBodyBuilder.transformLegPoint(
                side * BlossomSdfBodyBuilder.KNEE_BIND_AX,
                BlossomSdfBodyBuilder.KNEE_BIND_Y,
                BlossomSdfBodyBuilder.KNEE_BIND_Z,
                side,
                spread,
                1.0f
            )
            val ankle = BlossomSdfBodyBuilder.transformLegPoint(side * 1.74f, -4.60f, -0.96f, side, spread, 1.0f)
            val toeTip = BlossomSdfBodyBuilder.transformLegPoint(side * 1.78f, -5.22f, -1.04f, side, spread, 1.0f)
            tsX = thighStart[0]; tsY = thighStart[1]; tsZ = thighStart[2]
            knX = knee[0]; knY = knee[1]; knZ = knee[2]
            anX = ankle[0]; anY = ankle[1]; anZ = ankle[2]
            toX = toeTip[0]; toY = toeTip[1]; toZ = toeTip[2]
            val pK = projector.projectLeg(knX, knY, knZ)
            val pA = projector.projectLeg(anX, anY, anZ)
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
        val ukX = tsX + (knX - tsX) * 0.94f
        val ukY = tsY + (knY - tsY) * 0.94f
        val ukZ = tsZ + (knZ - tsZ) * 0.94f
        val shX = knX + (anX - knX) * 0.14f
        val shY = knY + (anY - knY) * 0.14f
        val shZ = knZ + (anZ - knZ) * 0.14f

        val dThigh = evaluateProjectedSegment(
            touch = touch,
            projector = projector,
            ax = tsX, ay = tsY, az = tsZ,
            bx = ukX, by = ukY, bz = ukZ,
            radiusA = 0.52f,
            radiusB = 0.44f,
            leg = true
        )
        val dShin = evaluateProjectedSegment(
            touch = touch,
            projector = projector,
            ax = shX, ay = shY, az = shZ,
            bx = anX, by = anY, bz = anZ,
            radiusA = 0.40f,
            radiusB = 0.28f,
            leg = true
        )
        val dFoot = evaluateProjectedSegment(
            touch = touch,
            projector = projector,
            ax = anX, ay = anY, az = anZ,
            bx = toX, by = toY, bz = toZ,
            radiusA = 0.30f,
            radiusB = 0.26f,
            leg = true
        )
        val lower = if (dShin.dist <= dFoot.dist) dShin else dFoot
        return if (lower.dist <= dThigh.dist) {
            LegCapsuleHit(dist = lower.dist, isLowerLegFoot = !deform.allFoursMode || dFoot.dist <= dShin.dist, extendScreenDir = extendScreenDir, depth = lower.depth)
        } else {
            LegCapsuleHit(dist = dThigh.dist, isLowerLegFoot = false, extendScreenDir = extendScreenDir, depth = dThigh.depth)
        }
    }

    private fun evaluateProjectedSegmentDist(
        touch: Offset,
        projector: BlossomCameraProjector,
        worldA: FloatArray,
        worldB: FloatArray,
        radiusA: Float,
        radiusB: Float
    ): Float = evaluateProjectedSegmentDist(
        touch = touch,
        projector = projector,
        ax = worldA[0], ay = worldA[1], az = worldA[2],
        bx = worldB[0], by = worldB[1], bz = worldB[2],
        radiusA = radiusA,
        radiusB = radiusB
    )

    private fun evaluateProjectedSegmentDist(
        touch: Offset,
        projector: BlossomCameraProjector,
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        radiusA: Float,
        radiusB: Float
    ): Float = evaluateProjectedSegment(touch, projector, ax, ay, az, bx, by, bz, radiusA, radiusB).dist

    private val MISSED = SegmentHit(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)

    private fun evaluateProjectedSegment(
        touch: Offset,
        projector: BlossomCameraProjector,
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        radiusA: Float,
        radiusB: Float,
        leg: Boolean = false
    ): SegmentHit {
        fun seen(x: Float, y: Float, z: Float) = if (leg) projector.projectLeg(x, y, z) else projector.projectUnclamped(x, y, z)
        val pA = seen(ax, ay, az) ?: return MISSED
        val pB = seen(bx, by, bz) ?: return MISSED
        if ((pA.x < -0.35f && pB.x < -0.35f) || (pA.x > 1.35f && pB.x > 1.35f) ||
            (pA.y < -0.35f && pB.y < -0.35f) || (pA.y > 1.35f && pB.y > 1.35f)
        ) {
            return MISSED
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
        return SegmentHit(hypot((touch.x - cx) / rx, (touch.y - cy) / ry), depth)
    }
}

internal enum class FootDrag { Pending, Spread, Tuck, Release }

// Classify once in pixels so aspect ratio and camera orbit do not invert the gesture.
internal fun resolveFootDrag(delta: Offset, towardKnee: Offset, width: Float, height: Float, slop: Float): FootDrag {
    val axis = Offset(towardKnee.x * width, towardKnee.y * height)
    val length = axis.getDistance()
    if (delta.getDistance() < slop) return FootDrag.Pending
    if (length < slop) return FootDrag.Spread
    val along = (delta.x * axis.x + delta.y * axis.y) / length
    val across = (delta.x * axis.y - delta.y * axis.x) / length
    if (abs(along) < abs(across) * 1.5f) return FootDrag.Spread
    if (abs(along) < maxOf(slop * 2f, minOf(width, height) * 0.055f)) return FootDrag.Pending
    return if (along > 0f) FootDrag.Tuck else FootDrag.Release
}
// AI Studio sync refresh 2026-12-22
