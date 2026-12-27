package com.example.ui.components

import kotlin.math.sqrt

/**
 * What a free pose ([FreeLegPose]) rests on: a plane, as the way up from it ([upX], [upY], [upZ], unit) and its
 * [height] term, so that [clear] is how far a point is above it along up. Her head's way along it is [fwdX]..
 * (her +y flattened onto the plane; near upright, where +y is up itself, her front +z, so standing the frame neither
 * vanishes nor turns round as she tips past upright) and [sideX].. = up x forward completes the frame. On all fours this is the exam
 * table ([ALL_FOURS]); while it is, every user keeps its old table code ([isAllFours]), so nothing changes.
 */
class Ground(upX: Float, upY: Float, upZ: Float, val height: Float) {
    val upX: Float
    val upY: Float
    val upZ: Float
    val fwdX: Float
    val fwdY: Float
    val fwdZ: Float
    val sideX: Float
    val sideY: Float
    val sideZ: Float

    init {
        val l = sqrt(upX * upX + upY * upY + upZ * upZ).coerceAtLeast(1e-6f)
        this.upX = upX / l; this.upY = upY / l; this.upZ = upZ / l
        val t = ((this.upY - FRONT_FROM) / (FRONT_BY - FRONT_FROM)).coerceIn(0f, 1f)
        val front = t * t * (3f - 2f * t)
        val along = (1f - front) * this.upY + front * this.upZ
        var fx = -this.upX * along
        var fy = 1f - front - this.upY * along
        var fz = front - this.upZ * along
        val fl = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-6f)
        fx /= fl; fy /= fl; fz /= fl
        fwdX = fx; fwdY = fy; fwdZ = fz
        sideX = this.upY * fz - this.upZ * fy
        sideY = this.upZ * fx - this.upX * fz
        sideZ = this.upX * fy - this.upY * fx
    }

    /** How far (x, y, z) is above the plane, along up (negative once through it). */
    fun clear(x: Float, y: Float, z: Float): Float = upX * x + upY * y + upZ * z + height

    /** (x, y, z) pushed along up until it is at least [need] above the plane, into [out]. */
    fun lift(x: Float, y: Float, z: Float, need: Float, out: FloatArray) {
        val c = clear(x, y, z)
        val d = if (c < need) need - c else 0f
        out[0] = x + upX * d; out[1] = y + upY * d; out[2] = z + upZ * d
    }

    /** This same plane at another height. */
    fun atHeight(h: Float) = Ground(upX, upY, upZ, h)

    /** The exam table on all fours: the old table constants stay in use while this is the ground. */
    val isAllFours: Boolean get() = this == ALL_FOURS

    /**
     * The rotation (row-major 3x3, into [out9]) that turns the all-fours table's frame (side, forward, up) onto this
     * ground's: lights fixed to the table turn with it. The identity on all fours.
     */
    fun turnFromAllFours(out9: FloatArray) {
        if (isAllFours) {
            for (i in 0..8) out9[i] = if (i % 4 == 0) 1f else 0f
            return
        }
        val a = ALL_FOURS
        // R = side a.side^T + fwd a.fwd^T + up a.up^T.
        fun row(r: Int, s: Float, f: Float, u: Float) {
            out9[3 * r] = s * a.sideX + f * a.fwdX + u * a.upX
            out9[3 * r + 1] = s * a.sideY + f * a.fwdY + u * a.upY
            out9[3 * r + 2] = s * a.sideZ + f * a.fwdZ + u * a.upZ
        }
        row(0, sideX, fwdX, upX)
        row(1, sideY, fwdY, upY)
        row(2, sideZ, fwdZ, upZ)
    }

    override fun equals(other: Any?): Boolean = other is Ground && upX.compareTo(other.upX) == 0 &&
        upY.compareTo(other.upY) == 0 && upZ.compareTo(other.upZ) == 0 && height.compareTo(other.height) == 0

    override fun hashCode(): Int = ((upX.hashCode() * 31 + upY.hashCode()) * 31 + upZ.hashCode()) * 31 + height.hashCode()

    override fun toString(): String = "Ground(up=($upX, $upY, $upZ), height=$height)"

    companion object {
        /** Up's y from which forward turns from her +y to her front, and by which it has. */
        private const val FRONT_FROM = 0.55f
        private const val FRONT_BY = 0.80f

        /** All fours: the exam table, z = 3.54 - 0.24 (y - 0.72), up (0, -0.233, -0.972). */
        val ALL_FOURS = Ground(0f, -0.23337296f, -0.9723873f, 3.6103f)
    }
}
