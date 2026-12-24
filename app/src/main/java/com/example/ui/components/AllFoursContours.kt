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

    /**
     * With [pelvisJoint] her legs are posed in her pelvis's frame ([PelvisJoint]): the knee clamp and the thigh
     * smoothing use the table carried back into that frame; the back keeps the all-fours basis.
     */
    fun smoothUpload(pelvisJoint: Boolean = false) {
        val data = mesh.vertexBuffer
        val c = BlossomBodyBuilder.ALL_FOURS_FWD_Y
        val s = -BlossomBodyBuilder.ALL_FOURS_FWD_Z
        val cj = if (pelvisJoint) PelvisJoint.tableFwdY else c
        val sj = if (pelvisJoint) -PelvisJoint.tableFwdZ else s
        for (v in 0 until mesh.vertexCount) {
            for (j in 0..5) scratch[v * 6 + j] = data[v * stride + j]
        }
        for (v in 0 until mesh.vertexCount) {
            val i = 6 * v
            val ax = abs(scratch[i])
            val d = -c * scratch[i+1] + s * scratch[i+2]
            val h = -s * scratch[i+1] - c * scratch[i+2]
            val dj = -cj * scratch[i+1] + sj * scratch[i+2]
            val hj = -sj * scratch[i+1] - cj * scratch[i+2]
            // Final contour relief can displace a grounded knee past the pad.
            // The arms use their own tilted support plane in torso coordinates.
            if (dj > -0.5f && hj < -3f) {
                if (pelvisJoint) {
                    val p = floatArrayOf(scratch[i+1], scratch[i+2])
                    PelvisJoint.keepAboveTable(p, 0, 1, 0.004f)
                    if (p[0] != scratch[i+1] || p[1] != scratch[i+2]) {
                        data.put(v * stride + 1, p[0]); data.put(v * stride + 2, p[1])
                    }
                } else {
                    val limit = BlossomBodyBuilder.allFoursTableSurfaceZ(scratch[i+1]) - 0.004f
                    if (scratch[i+2] > limit) data.put(v * stride + 2, limit)
                }
            }
            val window = ramp((2.6f - ax) * 2f)
            val back = ramp((h - 0.38f) * 2f) * ramp((d + 3.8f) * 1.5f) * ramp((h + 2.65f) * 2f) * ramp((2.6f - d) * 2f)
            val thigh = ramp((ax - 0.46f) * 4f) * ramp((dj + 1.9f) * 2f) * ramp((hj + 2.65f) * 2f) * ramp((2.6f - dj) * 2f)
            val w = maxOf(back, thigh) * window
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
