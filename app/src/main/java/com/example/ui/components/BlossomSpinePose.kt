package com.example.ui.components

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Sagittal articulation about the line joining the two femoral heads. Both hips
 * stay on that line, so the existing IK solutions still reach their supports.
 * The ribs stay fixed to the shoulder girdle. Positive pitch turns the caudal
 * end away from the table (+Z points towards the table in All Fours).
 */
internal class BlossomSpinePose(private val hipY: Float, private val hipZ: Float) {
    val c = cos(PITCH)
    val s = sin(PITCH)
    val dy = hipY - c * hipY + s * hipZ
    val dz = hipZ - s * hipY - c * hipZ

    val alignedFrame = BlossomPelvicFrame(this, true)
    val originalFrame = BlossomPelvicFrame(this, false)

    fun y(y: Float, z: Float) = c * y - s * z + dy
    fun z(y: Float, z: Float) = s * y + c * z + dz

    // Cubic Hermite displacement of the lumbar centerline. Match both the
    // position and tangent of the pelvic frame and the stationary thorax.
    private val rootY = y(SACRUM, SPINE_Z) - SACRUM
    private val rootZ = z(SACRUM, SPINE_Z) - SPINE_Z

    internal fun writeFrame(out: FloatArray, i: Int, station: Float, weight: Float) {
        if (weight <= 0f || station >= RIBS) {
            out[i] = 1f
            out[i + 1] = 0f
            out[i + 2] = 0f
            out[i + 3] = 0f
            return
        }
        if (station <= SACRUM) {
            val a = cos(PITCH * weight)
            val b = sin(PITCH * weight)
            out[i] = a
            out[i + 1] = b
            out[i + 2] = hipY - a * hipY + b * hipZ
            out[i + 3] = hipZ - b * hipY - a * hipZ
            return
        }
        val span = RIBS - SACRUM
        val t = (station - SACRUM) / span
        val u = 1f - t
        val h = u * u * (1f + 2f * t)
        val m = span * t * u * u
        val dh = -6f * t * u / span
        val dm = u * (1f - 3f * t)
        val angle = atan2(dh * rootZ + dm * s, 1f + dh * rootY + dm * (c - 1f))
        // Rotate each cross-section with its tangent, retaining abdominal depth.
        val a = cos(angle)
        val b = sin(angle)
        out[i] = 1f + weight * (a - 1f)
        out[i + 1] = weight * b
        out[i + 2] = weight * (rootY * h + (c - 1f) * m + (1f - a) * station + b * SPINE_Z)
        out[i + 3] = weight * (rootZ * h + s * m - b * station + (1f - a) * SPINE_Z)
    }

    /** Per-vertex (cos, sin, translation Y, translation Z) for the final skinning pass. */
    fun bodyFrames(scene: VulvaAnatomySceneMesh): FloatArray {
        val bind = scene.blossomBodyBindHoleData
        val legs = scene.blossomLegSkinCache
        val arms = scene.blossomArmSkinCache
        val frames = FloatArray(bind.size)
        // Temporarily store the fraction already owned by a limb in the first slot.
        for (k in legs.bodyVertIndices.indices) {
            frames[legs.bodyVertIndices[k] * 4] = legs.activeFemurWeights[k]
        }
        for (k in arms.bodyVertIndices.indices) {
            frames[arms.bodyVertIndices[k] * 4] = 1f - arms.wTorso[k]
        }
        for (i in bind.indices step 4) {
            val y = bind[i + 1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
            val x = abs(bind[i] * BlossomSdfBodyBuilder.PATCH_RX)
            val z = bind[i + 2]
            // The anterior attachment rim belongs to the rigid pelvis even when
            // an experimental thigh weight overlaps it. Fade into the hip blend.
            val r2 = bind[i] * bind[i] + bind[i + 1] * bind[i + 1]
            val rim = (1f - smooth(1.12f, 1.85f, r2)) * smooth(-0.88f, -0.52f, z)
            val trunk = smooth(-2.18f, -1.22f, y) * (1f - smooth(1.62f, 1.94f, x))
            val weight = trunk * (1f - frames[i].coerceIn(0f, 1f) * (1f - rim))
            writeFrame(frames, i, y, weight)
        }
        return frames
    }

    companion object {
        private const val PITCH = 0.31415927f // 18 degrees
        private const val SACRUM = 1.04f
        private const val RIBS = 3.20f
        private const val SPINE_Z = -0.60f
        private val full = BlossomSpinePose(BlossomLegIkRig.HIP_FULL_Y, BlossomLegIkRig.HIP_FULL_Z)
        private val upper = BlossomSpinePose(BlossomLegIkRig.HIP_UPPER_Y, BlossomLegIkRig.HIP_UPPER_Z)
        private val classic = BlossomSpinePose(BlossomLegIkRig.HIP_Y, BlossomLegIkRig.HIP_Z)

        fun from(state: VulvaDeformationState): BlossomSpinePose? = when {
            !state.allFoursMode || !state.astra.articulateSpine -> null
            state.betaRealismFullFrontThigh -> full
            state.betaRealismUpperThighPivot -> upper
            else -> classic
        }

        private fun smooth(a: Float, b: Float, x: Float): Float {
            val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
    }
}
