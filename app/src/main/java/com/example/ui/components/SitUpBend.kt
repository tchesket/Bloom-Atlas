package com.example.ui.components

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Sitting partly up on her back, like an exam table with its backrest raised.
 *
 * Her body bends along a smooth arc of constant curvature that starts just above the mons ([Y0]) and runs [LENGTH]
 * up her lower belly and lower back. Everything above the arc (her chest, shoulders, head, and the table's head end
 * under them) turns up by the full angle as one rigid piece; everything below it (the vulva, hips and legs) stays
 * where it is. The arc bends about a line across her body at her hip joints' height ([PIVOT_Z]): her belly gets a
 * little shorter and her back a little longer, the way a body bends.
 *
 * The renderer bends only where each vertex is drawn. It still shades her in her unbent frame (lights, masks, contact
 * shadows), so her lighting and every shading mask stay as they were tuned, and the shader works out where the
 * camera is from each vertex's own unbent frame. The arms are the one exception to a plain bend: they turn with her
 * upper body as one piece, so the arm rig writes them pre-bent ([armToRest]), and the bend then puts them where
 * they belong without curling them.
 *
 * The bend maps a point by its height y and depth z alone. With s = y - [Y0], h = z - [PIVOT_Z], the arc's turn
 * at s is φ = angle · min(s, L) / L, and a point moves around the arc's centre of curvature, (y [Y0],
 * z [PIVOT_Z] + L / angle), staying at its depth h off the bend's neutral line.
 */
internal object SitUpBend {
    /** How far she sits up at most: 40°. */
    const val ANGLE = 0.70f
    /** Where the bend starts: above the mons, so the vulva, the canal and her hips never move. */
    const val Y0 = 0.85f
    /** How long the bend is along her body: up her lower belly to her lower ribs. */
    const val LENGTH = 2.40f
    /** The height of the bend's neutral line: her hip joints. */
    const val PIVOT_Z = -0.25f

    /** How far she sits up for this state, in radians: none on all fours. */
    fun angle(s: VulvaDeformationState): Float = if (s.allFoursMode) 0f else ANGLE * s.sitUp.coerceIn(0f, 1f)

    /** How far the bend has turned her body at rest height [y]: none below the arc, all of [angle] above it. */
    fun turnAt(y: Float, angle: Float): Float = angle * ((y - Y0) / LENGTH).coerceIn(0f, 1f)

    private fun sinc(x: Double): Double = if (abs(x) < 1e-4) 1.0 - x * x / 6.0 else sin(x) / x

    /** Where the rest point (x, [y], [z]) is drawn when she sits up by [angle]: written to [out] as x, y, z. */
    fun bend(x: Float, y: Float, z: Float, angle: Float, out: FloatArray) = bendAt(x, y, z, y, angle, out)

    /**
     * [bend] with the point's place along the arc read at height [arcY] instead of its own y: the point is carried with
     * the arc's frame there. A negative [angle] bends the other way (her back arching on all fours, [PelvisJoint]).
     */
    fun bendAt(x: Float, y: Float, z: Float, arcY: Float, angle: Float, out: FloatArray) {
        out[0] = x
        val s = (arcY - Y0).toDouble()
        if (abs(angle) < 1e-6f || s <= 0.0) {
            out[1] = y; out[2] = z
            return
        }
        val th = angle.toDouble()
        val l = LENGTH.toDouble()
        val sa = if (s < l) s else l
        val phi = th * sa / l
        val e = (y - Y0).toDouble() - sa
        val h = (z - PIVOT_Z).toDouble()
        val c = cos(phi)
        val sn = sin(phi)
        // The neutral line runs round a circle: chord sa·sinc φ across, sa·(1 - cos φ)/φ up.
        val half = 0.5 * phi
        out[1] = (Y0 + sa * sinc(phi) - h * sn + e * c).toFloat()
        out[2] = (PIVOT_Z + sa * sin(half) * sinc(half) + h * c + e * sn).toFloat()
    }

    fun bend(x: Float, y: Float, z: Float, angle: Float): FloatArray = FloatArray(3).also { bend(x, y, z, angle, it) }

    /**
     * Where a point carried rigidly with her upper body is drawn: the arc's end-of-bend turn, extended to any point.
     * Above the arc this is [bend] exactly.
     */
    fun upper(x: Float, y: Float, z: Float, angle: Float, out: FloatArray) {
        out[0] = x
        if (abs(angle) < 1e-6f) {
            out[1] = y; out[2] = z
            return
        }
        val th = angle.toDouble()
        val l = LENGTH.toDouble()
        val c = cos(th)
        val sn = sin(th)
        val half = 0.5 * th
        val e = (y - Y0).toDouble() - l
        val h = (z - PIVOT_Z).toDouble()
        out[1] = (Y0 + l * sinc(th) - h * sn + e * c).toFloat()
        out[2] = (PIVOT_Z + l * sin(half) * sinc(half) + h * c + e * sn).toFloat()
    }

    /** The rest point that [bend] draws at (x, [qy], [qz]), written to [out]. For a sit-up (a positive angle) only. */
    fun unbend(x: Float, qy: Float, qz: Float, angle: Float, out: FloatArray) {
        out[0] = x
        if (angle <= 0f || qy <= Y0) {
            out[1] = qy; out[2] = qz
            return
        }
        val th = angle.toDouble()
        val l = LENGTH.toDouble()
        val r = l / th
        // Round the arc's centre of curvature, measured from straight down.
        val dy = (qy - Y0).toDouble()
        val dz = PIVOT_Z + r - qz
        val psi = atan2(dy, dz)
        val rho = sqrt(dy * dy + dz * dz)
        if (psi <= th && rho > 1e-6) {
            out[1] = (Y0 + psi * r).toFloat()
            out[2] = (PIVOT_Z + r - rho).toFloat()
            return
        }
        // Past the arc: undo the end-of-bend turn.
        upperInverse(x, qy, qz, angle, out)
    }

    /**
     * The rest-frame vertex the arm rig writes for a point [px], [py], [pz] (normal [nx], [ny], [nz]) that it posed
     * in her upper body's frame, so the bend draws it carried rigidly with her upper body: written to [out] as
     * position then normal. The normal is turned into the rest frame the shader shades that vertex in.
     */
    fun armToRest(px: Float, py: Float, pz: Float, nx: Float, ny: Float, nz: Float, angle: Float, out: FloatArray) {
        upper(px, py, pz, angle, out)
        unbend(out[0], out[1], out[2], angle, out)
        val turn = (angle - turnAt(out[1], angle)).toDouble()
        val c = cos(turn)
        val sn = sin(turn)
        out[3] = nx
        out[4] = (c * ny - sn * nz).toFloat()
        out[5] = (sn * ny + c * nz).toFloat()
    }

    /**
     * A camera aimed at her on her back, moved with her as she sits up by [angle]: its target bent with her body and
     * its view turned by the bend's turn there, so it sees the same part of her from the same side. A camera on all
     * fours, or one aimed below the bend (at the vulva or the legs), is unchanged.
     */
    fun follow(cam: VulvaCamera3D, angle: Float): VulvaCamera3D {
        if (angle <= 0f || cam.allFours || cam.targetY <= Y0) return cam
        val t = bend(cam.targetX, cam.targetY, cam.targetZ, angle)
        val turn = turnAt(cam.targetY, angle)
        return cam.copy(targetY = t[1], targetZ = t[2], pitchDeg = cam.pitchDeg - Math.toDegrees(turn.toDouble()).toFloat())
    }

    /** The rest point [upper] carries to where the bend draws (x, [qy], [qz]): the inverse of [upper]. */
    fun upperInverse(x: Float, qy: Float, qz: Float, angle: Float, out: FloatArray) {
        out[0] = x
        if (abs(angle) < 1e-6f) {
            out[1] = qy; out[2] = qz
            return
        }
        val th = angle.toDouble()
        val l = LENGTH.toDouble()
        val c = cos(th)
        val sn = sin(th)
        val half = 0.5 * th
        val ey = qy - (Y0 + l * sinc(th))
        val ez = qz - (PIVOT_Z + l * sin(half) * sinc(half))
        out[1] = (Y0 + l + c * ey + sn * ez).toFloat()
        out[2] = (PIVOT_Z - sn * ey + c * ez).toFloat()
    }
}
