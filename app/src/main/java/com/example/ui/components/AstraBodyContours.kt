package com.example.ui.components

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Low relief in the original body coordinates. Cache heights and edge slopes
 * once. Reconstruct the tangent gradient from posed edges so it follows joint
 * rotation, even when the leg is straightened or the forearm twists.
 */
internal class AstraBodyContours(mesh: DynamicGlMesh, bind: FloatArray) {
    private val stride = DynamicGlMesh.FLOATS_PER_VERTEX
    private val offsets: IntArray
    private val heights: FloatArray
    private val starts: IntArray
    private val edges: IntArray
    private val slopes: FloatArray
    private val saved: FloatArray
    private val normals: FloatArray
    private val smoothing: FloatArray

    init {
        val rx = BlossomSdfBodyBuilder.PATCH_RX
        val ry = BlossomSdfBodyBuilder.PATCH_RY
        val h = FloatArray(mesh.vertexCount) { v ->
            val i = v * 4
            relief(abs(bind[i] * rx), bind[i + 1] * ry + BlossomSdfBodyBuilder.PATCH_CENTER_Y, bind[i + 2])
        }
        // Reserve an upper bound for each vertex's triangle neighbors, then
        // discard duplicate edges before evaluating the slopes.
        fun index(i: Int) = mesh.intIndexBuffer?.get(i) ?: (mesh.indexBuffer.get(i).toInt() and 65535)
        val cursor = IntArray(h.size)
        var count = 0
        for (i in 0 until mesh.indexCount) {
            val v = index(i)
            if (abs(h[v]) > 0.00005f) cursor[v] += 2
        }
        offsets = IntArray(cursor.count { it > 0 })
        heights = FloatArray(offsets.size)
        saved = FloatArray(offsets.size * 6)
        normals = FloatArray(offsets.size * 3)
        smoothing = FloatArray(offsets.size)
        starts = IntArray(offsets.size + 1)
        for (v in cursor.indices) {
            val n = cursor[v]
            if (n == 0) {
                cursor[v] = -1
                continue
            }
            offsets[count] = v * stride
            heights[count] = h[v]
            cursor[v] = starts[count]
            starts[count + 1] = starts[count] + n
            count++
        }
        val adjacent = IntArray(starts.last())
        fun edge(v: Int, j: Int) {
            if (cursor[v] < 0) return
            adjacent[cursor[v]++] = j
        }
        for (i in 0 until mesh.indexCount step 3) {
            val a = index(i)
            val b = index(i + 1)
            val c = index(i + 2)
            edge(a, b); edge(a, c)
            edge(b, a); edge(b, c)
            edge(c, a); edge(c, b)
        }
        var end = 0
        for (i in offsets.indices) {
            val from = starts[i]
            val limit = starts[i + 1]
            starts[i] = end
            for (k in from until limit) {
                val j = adjacent[k] * stride
                var duplicate = false
                for (l in starts[i] until end) if (adjacent[l] == j) duplicate = true
                if (!duplicate) adjacent[end++] = j
            }
        }
        starts[offsets.size] = end
        edges = adjacent.copyOf(end)
        slopes = FloatArray(end)
        for (i in offsets.indices) {
            val v = offsets[i] / stride * 4
            val yBind = bind[v + 1] * ry + BlossomSdfBodyBuilder.PATCH_CENTER_Y
            // Feather a sharp change of slope where the distal thigh joins
            // the knee. Use a gentler average on the remaining soft tissue.
            val supra = bell(yBind - BlossomSdfBodyBuilder.KNEE_BIND_Y - 0.56f, 0.14f)
            smoothing[i] = 0.37f * smoothStep(0f, 0.004f, abs(heights[i])) + 0.46f * supra
            var sum = 0f
            for (k in starts[i] until starts[i + 1]) {
                val j = edges[k] / stride * 4
                slopes[k] = h[j / 4] - heights[i]
                val x = (bind[j] - bind[v]) * rx
                val y = (bind[j + 1] - bind[v + 1]) * ry
                val z = bind[j + 2] - bind[v + 2]
                sum += x * x + y * y + z * z
            }
            // Two tangent dimensions, with slight attenuation on uneven rings.
            val scale = 1.65f / sum.coerceAtLeast(0.001f)
            for (k in starts[i] until starts[i + 1]) slopes[k] *= scale
        }
    }

    fun commit(mesh: DynamicGlMesh, shoulders: AstraShoulders?) {
        val d = mesh.vertexData
        // Read all edges before moving any positions. The rig and hit tests
        // continue to use the unmodified source after the buffer upload.
        for (i in offsets.indices) {
            val o = offsets[i]
            d.copyInto(saved, i * 6, o, o + 6)
            var x = 0f
            var y = 0f
            var z = 0f
            var ax = 0f
            var ay = 0f
            var az = 0f
            for (k in starts[i] until starts[i + 1]) {
                val j = edges[k]
                ax += d[j + 3]
                ay += d[j + 4]
                az += d[j + 5]
                x += (d[j] - d[o]) * slopes[k]
                y += (d[j + 1] - d[o + 1]) * slopes[k]
                z += (d[j + 2] - d[o + 2]) * slopes[k]
            }
            val nx = d[o + 3]
            val ny = d[o + 4]
            val nz = d[o + 5]
            val w = smoothing[i] / (starts[i + 1] - starts[i])
            val scale = 1f - smoothing[i] + x * nx + y * ny + z * nz
            x = nx * scale + ax * w - x
            y = ny * scale + ay * w - y
            z = nz * scale + az * w - z
            val inv = 1f / sqrt(x * x + y * y + z * z).coerceAtLeast(1e-5f)
            normals[i * 3] = x * inv
            normals[i * 3 + 1] = y * inv
            normals[i * 3 + 2] = z * inv
        }
        try {
            for (i in offsets.indices) {
                val o = offsets[i]
                for (axis in 0..2) {
                    d[o + axis] += saved[i * 6 + 3 + axis] * heights[i]
                    d[o + 3 + axis] = normals[i * 3 + axis]
                }
            }
            if (shoulders != null) shoulders.commit(mesh) else mesh.commitVertices()
        } finally {
            for (i in offsets.indices) saved.copyInto(d, offsets[i], i * 6, i * 6 + 6)
        }
    }

    private fun smoothStep(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun bell(d: Float, width: Float): Float {
        val t = d / width
        return exp(-t * t)
    }

    private fun relief(x: Float, y: Float, z: Float): Float {
        // Keep a broad untouched band across the entire pelvic region.
        if (y > 1.10f && y < 3.08f && x < 1.20f) {
            val front = smoothStep(0.74f, 1.16f, z - BlossomBodyBuilder.mattressSurfaceZ(y))
            val mask = front * smoothStep(1.10f, 1.46f, y) * smoothStep(3.08f, 2.68f, y) *
                smoothStep(1.20f, 0.88f, x)
            // Ease the parallel rectus channels, round the lower abdomen and
            // lead the obliques diagonally up to the lower ribs.
            val edge = 0.33f + 0.18f * smoothStep(1.30f, 2.94f, y)
            val flank = x - (0.63f + 0.21f * (y - 1.85f))
            return mask * (0.025f * bell(x - edge, 0.17f) * bell(y - 2.14f, 0.85f) +
                0.032f * bell(x, 0.55f) * bell(y - 1.55f, 0.39f) +
                0.016f * bell(flank, 0.28f) - 0.009f * bell(flank - 0.23f, 0.19f) +
                0.013f * bell(x, 0.12f) * bell(y - 2.42f, 0.39f) +
                0.009f * bell(x, 0.14f) * bell(y - 1.59f, 0.23f))
        }
        if (x > 1.35f && y > 0.60f && y < 3.66f) {
            val dy = y - BlossomArmIkRig.ELBOW_Y
            val upper = smoothStep(-0.35f, 0.35f, dy)
            val axis = BlossomArmIkRig.ELBOW_AX - dy * (0.043f + 0.391f * upper)
            val lateral = x - axis
            val front = smoothStep(0.29f, 0.55f, z - BlossomBodyBuilder.mattressSurfaceZ(y))
            val mask = smoothStep(0.60f, 1.02f, y) * smoothStep(3.66f, 3.24f, y) *
                smoothStep(0.56f, 0.39f, abs(lateral))
            // Offset the two forearm muscle groups and taper them into the
            // wrist. Keep the inside elbow hollow broad and shallow.
            return mask * (front * (
                0.026f * bell(lateral - 0.16f - 0.115f * dy, 0.17f) * bell(dy + 0.66f, 0.52f) +
                0.013f * bell(lateral + 0.15f, 0.14f) * bell(dy + 0.39f, 0.30f) -
                0.014f * bell(dy + 0.20f * lateral, 0.135f) * bell(lateral, 0.23f) +
                0.021f * bell(lateral + 0.05f, 0.22f) * bell(dy - 0.86f, 0.49f)) +
                0.013f * bell(lateral - 0.26f, 0.16f) * bell(dy + 0.14f, 0.24f) -
                0.017f * bell(lateral - 0.31f, 0.16f) * bell(dy + 0.54f, 0.26f))
        }
        if (y >= -1.18f || y <= -4.15f || x < 0.82f) return 0f
        val dx = x - BlossomSdfBodyBuilder.KNEE_BIND_AX
        val dy = y - BlossomSdfBodyBuilder.KNEE_BIND_Y
        val dz = z - BlossomSdfBodyBuilder.KNEE_BIND_Z
        val mask = smoothStep(-1.18f, -1.62f, y) * smoothStep(-4.15f, -3.82f, y) *
            smoothStep(0.82f, 1.16f, x)
        // Patellar shield, soft depressions either side of the tendon and a
        // low medial quadriceps belly above the joint.
        val knee = smoothStep(0.04f, 0.34f, dz)
        val width = 0.18f + 0.07f * smoothStep(-0.21f, 0.13f, dy)
        val cap = 0.027f * bell(dx, width) * bell(dy, 0.27f) -
            0.015f * bell(abs(dx) - width, 0.125f) * bell(dy + 0.09f, 0.25f)
        val quad = 0.038f * bell(dx + 0.22f + 0.33f * dy, 0.24f) * bell(dy - 0.60f, 0.40f) +
            0.031f * bell(dx - 0.37f + 0.39f * dy, 0.26f) * bell(dy - 1.05f, 0.54f) -
            0.013f * bell(dx - 0.35f, 0.20f) * bell(dy - 0.31f, 0.24f)
        // Project along and across the sloping tibia in the sagittal plane.
        val along = -0.555f * dy - 0.832f * dz
        val shin = smoothStep(0.08f, 0.36f, -0.832f * dy + 0.555f * dz)
        val ridge = 0.023f * bell(dx + 0.066f * along, 0.13f) * bell(along - 0.92f, 0.87f)
        val calf = 0.022f * bell(dx + 0.44f, 0.20f) * bell(along - 1.13f, 0.51f)
        return mask * (knee * cap + smoothStep(-0.72f, 0.18f, dz) * quad + shin * ridge + calf)
    }
}
// AI Studio sync refresh 2026-12-22
