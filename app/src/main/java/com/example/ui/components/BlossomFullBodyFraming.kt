package com.example.ui.components

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Fit Wide View and the two three-quarter presets to the resting pose. Fixed bounds keep
 * the camera still during breathing and gestures. All offsets are in the view plane, so
 * the renderer and touch projection can continue to use exactly the same camera.
 */
internal fun frameBlossomFullBody(
    base: VulvaCamera3D,
    aspect: Float,
    hasSidePanel: Boolean,
    hasBottomOverlay: Boolean,
    /** How far she sits up ([SitUpBend.angle]): her head and arms are framed where the bend draws them. */
    sitUpAngle: Float = 0f,
    /** Her lower back bent on her back: they are framed where that takes them. */
    lying: LyingBend? = null
): VulvaCamera3D {
    val yaw = Math.toRadians(base.yawDeg.toDouble())
    val pitch = Math.toRadians(base.pitchDeg.toDouble())
    val cy = cos(yaw).toFloat()
    val sy = sin(yaw).toFloat()
    val cp = cos(pitch).toFloat()
    val sp = sin(pitch).toFloat()
    val fov = base.fovDeg.coerceIn(VulvaGlTextureView.MIN_FOV_DEG, VulvaGlTextureView.MAX_FOV_DEG)
    val slope = tan(Math.toRadians(fov * 0.5)).toFloat()
    val width = aspect.coerceIn(0.35f, 2.4f)

    // Each edge constrains the camera distance independently. For a point (x, depth)
    // the right constraint is x + depth * right <= distance * right. The extra radius
    // projects the whole landmark sphere onto that plane, including its nearer surface.
    val right = slope * width * (if (hasSidePanel) 0.68f else 0.91f)
    val left = slope * width * 0.91f
    val top = slope * 0.91f
    val bottom = slope * (if (hasBottomOverlay) 0.73f else 0.91f)
    var r = 0f
    var l = 0f
    var t = 0f
    var b = 0f
    val bent = FloatArray(3)
    fun include(x0: Float, y0: Float, z0: Float, radius: Float, head: Boolean = false) {
        bent[0] = x0; bent[1] = y0; bent[2] = z0
        if (head) lying?.neck?.draw(x0, y0, z0, 0f, bent)
        lying?.bend(bent[0], bent[1], bent[2], bent)
        SitUpBend.bend(bent[0], bent[1], bent[2], sitUpAngle, bent)
        val x = bent[0]
        val y = bent[1]
        val z = bent[2]
        val lateral = (x - base.targetX) * cy - (z - base.targetZ) * sy
        val forward = (x - base.targetX) * sy + (z - base.targetZ) * cy
        val height = (y - base.targetY) * cp - forward * sp
        val depth = (y - base.targetY) * sp + forward * cp
        r = max(r, lateral + depth * right + radius * sqrt(1f + right * right))
        l = max(l, -lateral + depth * left + radius * sqrt(1f + left * left))
        t = max(t, height + depth * top + radius * sqrt(1f + top * top))
        b = max(b, -height + depth * bottom + radius * sqrt(1f + bottom * bottom))
    }

    include(0f, 6.52f, -1.00f, 1.03f, head = true) // crown and hair
    for (side in -1..1 step 2) {
        include(side * 1.75f, -5.39f, -1.03f, 0.30f) // toes
        include(side * 2.51f, -0.28f, -0.95f, 0.34f) // hands
        include(side * BlossomArmIkRig.ELBOW_AX, BlossomArmIkRig.ELBOW_Y, BlossomArmIkRig.ELBOW_Z, 0.37f)
        include(
            side * BlossomSdfBodyBuilder.KNEE_BIND_AX, BlossomSdfBodyBuilder.KNEE_BIND_Y,
            BlossomSdfBodyBuilder.KNEE_BIND_Z, 0.52f
        )
    }
    val distance = max((r + l) / (right + left), (t + b) / (top + bottom))
    val dx = (r - l + distance * (left - right)) * 0.5f
    val dy = (t - b + distance * (bottom - top)) * 0.5f
    return base.copy(
        zoom = (CAMERA_BASE_DISTANCE * VulvaGlTextureView.fovDistanceCompensation(fov) / distance).coerceIn(0.10f, 1.95f),
        targetX = base.targetX + dx * cy - dy * sp * sy,
        targetY = base.targetY + dy * cp,
        targetZ = base.targetZ - dx * sy - dy * sp * cy
    )
}
// AI Studio sync refresh 2026-12-22
