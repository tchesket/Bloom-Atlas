package com.example.ui.components

import com.example.ui.components.BlossomArmIkRig.Vec3
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Anterior pelvic tilt for the All Fours pose, shared by the vertex shader,
 * the leg IK, mounts and hit targets.
 *
 * The body is modelled supine, so in All Fours the hip sockets sit too low
 * for the femurs to reach the table vertically. Instead of warping the
 * buttocks and thighs into place, the lumbopelvic unit is rotated rigidly
 * about L5/S1: the pelvis, vulva, buttocks and legs keep their modelled shape,
 * and the bend is spread over the lumbar band only. The legs are solved in the
 * arched frame and carried back into pelvis space, so the shader puts the
 * knees back on the table.
 *
 * All angles turn counter-clockwise in table (forward, height) coordinates.
 * A negative angle raises the rear.
 */
internal object AllFoursPelvis {
    /** Pelvic tilt in radians. The rear rises; the vulva and anus turn to face the viewer behind her. */
    const val TILT = 0.35f
    /** L5/S1 in table coordinates (forward, height). Also the spine pivot of [AllFoursSupport]. */
    const val PIVOT_F = 1.645f
    const val PIVOT_H = 0.428f
    /** The lumbar band, in bind height for the body and in table forward for the other meshes. */
    const val BAND_START = 1.3f
    const val BAND_END = 2.9f

    private const val C = BlossomBodyBuilder.ALL_FOURS_FWD_Y
    private const val S = -BlossomBodyBuilder.ALL_FOURS_FWD_Z
    private val ct = cos(TILT)
    private val st = sin(TILT)

    // Bind-space direction of the table forward axis, tilted with the pelvis. The canal is built along it.
    val axisY = C*ct - S*st
    val axisZ = -S*ct - C*st

    /** Rotates (y, z) by [angle] about the pivot. Angles turn counter-clockwise in table coordinates. */
    fun turn(y: Float, z: Float, angle: Float): FloatArray {
        val df = C*y - S*z - PIVOT_F
        val dh = -S*y - C*z - PIVOT_H
        val c = cos(angle)
        val s = sin(angle)
        val f = PIVOT_F + c*df - s*dh
        val h = PIVOT_H + s*df + c*dh
        return floatArrayOf(C*f - S*h, -S*f - C*h)
    }

    /** The tilted pelvis, applied to a point of the lower body. */
    fun arch(p: Vec3): Vec3 {
        val r = turn(p.y, p.z, -TILT)
        return Vec3(p.x, r[0], r[1])
    }

    /** Inverse of [arch]: from the table frame back into pelvis space. */
    fun local(p: Vec3): Vec3 {
        val r = turn(p.y, p.z, TILT)
        return Vec3(p.x, r[0], r[1])
    }

    fun archDirection(v: Vec3): Vec3 = arch(v + pivot()) - pivot()
    fun localDirection(v: Vec3): Vec3 = local(v + pivot()) - pivot()

    private fun pivot() = Vec3(0f, C*PIVOT_F - S*PIVOT_H, -S*PIVOT_F - C*PIVOT_H)

    /**
     * Keeps a leg point in pelvis space at least [margin] above the table, measured
     * where the shader puts it. Writes the clamped (y, z) into [out] at [offset].
     */
    fun clampToTable(y: Float, z: Float, margin: Float, out: FloatArray, offset: Int) {
        val q = turn(y, z, -TILT)
        val limit = BlossomBodyBuilder.allFoursTableSurfaceZ(q[0]) - margin
        if (q[1] <= limit) {
            out[offset] = y
            out[offset + 1] = z
            return
        }
        val back = turn(q[0], limit, TILT)
        out[offset] = back[0]
        out[offset + 1] = back[1]
    }

    fun mountY(y: Float, z: Float) = turn(y, z, -TILT)[0]
    fun mountZ(y: Float, z: Float) = turn(y, z, -TILT)[1]

    /** A point on the pelvis or vulva, as the shader draws it. */
    fun surface(x: Float, y: Float, z: Float): FloatArray {
        val r = turn(y, z, -TILT)
        return floatArrayOf(x, r[0], r[1])
    }

    private fun smooth(t: Float): Float {
        val k = t.coerceIn(0f, 1f)
        return k*k*(3f - 2f*k)
    }

    /**
     * How much of the upper body a body vertex belongs to, from its bind
     * coordinates: 0 on the pelvis and legs, 1 on the chest, head and arms.
     * The arms rest at her sides in bind space, beside the hips, and are
     * told apart from the thighs by their distance from the midline.
     * Mirrors the shader.
     */
    fun upperWeight(xBind: Float, yBind: Float): Float {
        val band = smooth((yBind - BAND_START)/(BAND_END - BAND_START))
        return maxOf(band, armWeight(xBind, yBind))
    }

    fun armWeight(xBind: Float, yBind: Float): Float {
        val edge = if (yBind < 1f) 2.10f - 0.30f*yBind else maxOf(1.30f, 1.80f - 0.25f*(yBind - 1f))
        return smooth((abs(xBind) - edge + 0.04f)/0.08f)
    }

    /**
     * The shader's body transform for one vertex, without the head bend and
     * the tucked-toe lift: the arch on the lower body and the spine
     * support on the upper body, blended through the lumbar band.
     */
    fun bodyPoint(p: Vec3, xBind: Float, yBind: Float, level: Float): Vec3 {
        val u = upperWeight(xBind, yBind)
        val r = turn(p.y, p.z, -TILT*(1f - u) + AllFoursSupport.spine(level)*u)
        return Vec3(p.x, r[0], r[1])
    }
}
