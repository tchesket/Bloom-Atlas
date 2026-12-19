package com.example.ui.components

import kotlin.math.abs

/**
 * The anterior SDF patch was authored on the reclining abdomen. In All Fours
 * the outlet needs its own local pitch about X in addition to the hip pitch.
 * Compose local -> pelvis -> world once for rigid mounts and their hit targets.
 */
internal class BlossomPelvicFrame(spine: BlossomSpinePose?, val aligned: Boolean) {
    private val baseC = spine?.c ?: 1f
    private val baseS = spine?.s ?: 0f
    private val baseY = spine?.dy ?: 0f
    private val baseZ = spine?.dz ?: 0f
    val c = if (aligned) baseC * COS - baseS * SIN else baseC
    val s = if (aligned) baseS * COS + baseC * SIN else baseS
    val dy = if (aligned) baseY + baseC * SHIFT_Y - baseS * SHIFT_Z else baseY
    val dz = if (aligned) baseZ + baseS * SHIFT_Y + baseC * SHIFT_Z else baseZ

    fun y(y: Float, z: Float) = c * y - s * z + dy
    fun z(y: Float, z: Float) = s * y + c * z + dz

    // Match the renderer's surface field at the outer label and picking stations.
    fun surface(x: Float, y: Float, z: Float): FloatArray {
        val w = if (aligned) weight(x, y, z) else 0f
        val fy = baseC * y - baseS * z + baseY
        val fz = baseS * y + baseC * z + baseZ
        return floatArrayOf(x, fy + w * (y(y, z) - fy), fz + w * (z(y, z) - fz))
    }

    companion object {
        // 15 degrees relative to the Stage 2 pelvis. Move roughly a quarter
        // patch radius caudally, retaining the measured depth of the pelvic floor.
        const val COS = 0.9659258f
        const val SIN = 0.25881904f
        const val SHIFT_Y = -0.26f
        const val SHIFT_Z = -0.035f
        private val independent = BlossomPelvicFrame(null, true)

        fun from(state: VulvaDeformationState): BlossomPelvicFrame? {
            if (!state.allFoursMode) return null
            val spine = BlossomSpinePose.from(state)
            return if (state.astra.pelvicAlignment) spine?.alignedFrame ?: independent else spine?.originalFrame
        }

        private fun ramp(x: Float, start: Float, end: Float): Float {
            val t = ((x - start) / (end - start)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }

        // The central landmarks share one rigid transform. Fade through the
        // lower abdomen and medial thighs, leaving the back and distal limbs fixed.
        fun weight(x: Float, y: Float, z: Float): Float =
            ramp(abs(x), 1.36f, 0.46f) * ramp(y, -2.05f, -0.82f) * ramp(y, 1.85f, 0.45f) *
                ramp(z, -1.32f, -0.50f) * ramp(z, 1.55f, 0.32f)
    }
}
