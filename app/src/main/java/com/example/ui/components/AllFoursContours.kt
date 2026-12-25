package com.example.ui.components

import kotlin.math.abs
import kotlin.math.sqrt

/** Final, non-accumulating relaxation of the uploaded skin. Keep the rig and patch seam intact. */
internal class AllFoursContours(private val mesh: DynamicGlMesh) {
    private val stride = DynamicGlMesh.FLOATS_PER_VERTEX
    private val starts = IntArray(mesh.vertexCount + 1)
    private val neighbors = IntArray(mesh.indexCount)
    private val scratch = FloatArray(mesh.vertexCount * 6)

    init {
        // One outgoing edge per face at each vertex of the oriented body surface.
        fun index(i: Int) = mesh.intIndexBuffer?.get(i) ?: (mesh.indexBuffer[i].toInt() and 65535)
        for (i in neighbors.indices) starts[index(i) + 1]++
        for (i in 1..mesh.vertexCount) starts[i] += starts[i - 1]
        val cursor = starts.copyOf()
        for (i in neighbors.indices) neighbors[cursor[index(i)]++] = index(if (i % 3 == 2) i - 2 else i + 1)
    }

    private fun ramp(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Per vertex: -1 or 1 for the side of the arm it rests in ([PelvisJoint.isArm]), 0 for the rest of her. */
    private var armSide: ByteArray? = null

    /**
     * [back]: a free pose's lower back, which tilts the table in her unturned frame ([FreeBack.tableZ]). [free] and
     * [bind] (her body's bind data): the skin of a free arm ([FreeLegPose.leftArm], [FreeLegPose.rightArm]) is left as
     * the arm rig posed it; arms on the table are smoothed as before.
     */
    fun smoothUpload(back: FreeBack? = null, free: FreeLegPose? = null, bind: FloatArray? = null) {
        val data = mesh.vertexBuffer
        // The table's frame (along it toward her head, and up from it); off all fours the pose's own ground.
        val ground = free?.ground ?: Ground.ALL_FOURS
        val af = ground.isAllFours
        val c = BlossomBodyBuilder.ALL_FOURS_FWD_Y
        val s = -BlossomBodyBuilder.ALL_FOURS_FWD_Z
        val hOffset = Ground.ALL_FOURS.height
        val lifted = FloatArray(3)
        val skipLeft = free?.leftArm != null && bind != null
        val skipRight = free?.rightArm != null && bind != null
        val sides = if (skipLeft || skipRight) armSide ?: ByteArray(mesh.vertexCount) { v ->
            val x = bind!![4 * v] * BlossomSdfBodyBuilder.PATCH_RX
            val y = bind[4 * v + 1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
            if (PelvisJoint.isArm(x, y)) (if (x < 0f) -1 else 1).toByte() else 0
        }.also { armSide = it } else null
        for (v in 0 until mesh.vertexCount) {
            for (j in 0..5) scratch[v * 6 + j] = data[v * stride + j]
        }
        for (v in 0 until mesh.vertexCount) {
            if (sides != null) {
                val a = sides[v].toInt()
                if ((a < 0 && skipLeft) || (a > 0 && skipRight)) continue
            }
            val i = 6 * v
            val ax = abs(scratch[i])
            // d and h place the skin in her body (the regions smoothed below): they stay in the all-fours table's
            // frame whatever she rests on.
            val d = -c * scratch[i+1] + s * scratch[i+2]
            val h = -s * scratch[i+1] - c * scratch[i+2]
            // Final contour relief can displace a grounded knee past the pad.
            // The arms use their own tilted support plane in torso coordinates.
            if (af) {
                if (d > -0.5f && h < -3f) {
                    val limit = (back?.tableZ(scratch[i], scratch[i+1]) ?: BlossomBodyBuilder.allFoursTableSurfaceZ(scratch[i+1])) - 0.004f
                    if (scratch[i+2] > limit) data.put(v * stride + 2, limit)
                }
            } else if (d > -0.5f) {
                // Off all fours: her lower body's skin within the same 0.61 of the pose's ground, pushed along its up.
                val clear = back?.clear(scratch[i], scratch[i+1], scratch[i+2]) ?: ground.clear(scratch[i], scratch[i+1], scratch[i+2])
                if (clear < hOffset - 3f) {
                    // Kept at the ground, not above it ([BlossomLegIkRig.liftOffGround]).
                    if (back != null) back.lift(scratch[i], scratch[i+1], scratch[i+2], 0f, lifted)
                    else ground.lift(scratch[i], scratch[i+1], scratch[i+2], 0f, lifted)
                    data.put(v * stride, lifted[0]); data.put(v * stride + 1, lifted[1]); data.put(v * stride + 2, lifted[2])
                }
            }
            val back = ramp((h - 0.38f) * 2f) * ramp((d + 3.8f) * 1.5f)
            val thigh = ramp((ax - 0.46f) * 4f) * ramp((d + 1.9f) * 2f)
            val w = maxOf(back, thigh) * ramp((2.6f - ax) * 2f) *
                ramp((h + 2.65f) * 2f) * ramp((2.6f - d) * 2f)
            val count = starts[v+1] - starts[v]
            if (w == 0f || count < 3) continue
            var nx = 0f
            var ny = 0f
            var nz = 0f
            var dx = 0f
            var dy = 0f
            var dz = 0f
            for (k in starts[v] until starts[v+1]) {
                val j = neighbors[k] * 6
                dx += scratch[j] - scratch[i]
                dy += scratch[j+1] - scratch[i+1]
                dz += scratch[j+2] - scratch[i+2]
                nx += scratch[j+3]
                ny += scratch[j+4]
                nz += scratch[j+5]
            }
            // Move along the local normal only, avoiding drift across uneven triangles.
            val n2 = nx*nx + ny*ny + nz*nz
            if (n2 < 1e-6f) continue
            val shift = 0.66f * w * (dx*nx + dy*ny + dz*nz) / (count * n2)
            val o = v * stride
            data.put(o, scratch[i] + nx*shift)
            data.put(o+1, scratch[i+1] + ny*shift)
            data.put(o+2, scratch[i+2] + nz*shift)
            val length = sqrt(n2)
            val agreement = (nx*scratch[i+3] + ny*scratch[i+4] + nz*scratch[i+5]) / length
            val blend = w * (0.55f + 0.45f * ramp((0.96f - agreement) * 5f))
            nx = nx * blend / length + scratch[i+3] * (1f - blend)
            ny = ny * blend / length + scratch[i+4] * (1f - blend)
            nz = nz * blend / length + scratch[i+5] * (1f - blend)
            val inv = 1f / sqrt(nx*nx + ny*ny + nz*nz).coerceAtLeast(1e-6f)
            data.put(o+3, nx*inv)
            data.put(o+4, ny*inv)
            data.put(o+5, nz*inv)
        }
    }
}
// AI Studio sync refresh 2026-12-22
// AI Studio sync refresh 2 2026-12-22
