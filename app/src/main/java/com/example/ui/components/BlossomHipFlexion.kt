package com.example.ui.components

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pose-space gluteal correction. Sample the muscle bellies in bind space so
 * their footprints follow the same vertices through spread and hip rotation.
 * The live bone axes drive the deformation before the Stage 2 spine transform.
 */
internal class BlossomHipFlexion(mesh: DynamicGlMesh, bind: FloatArray) {
    private val stride = DynamicGlMesh.FLOATS_PER_VERTEX
    private val share = FloatArray(mesh.vertexCount)
    private val vertices: IntArray
    private val triangles: IntArray
    private val saved: FloatArray
    private val normals = FloatArray(mesh.vertexCount * 3)
    private val offsets: FloatArray
    private val shape: FloatArray

    init {
        val ids = IntArray(mesh.vertexCount)
        var count = 0
        for (v in ids.indices) {
            val x = abs(bind[v * 4] * BlossomSdfBodyBuilder.PATCH_RX)
            val y = bind[v * 4 + 1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
            val z = bind[v * 4 + 2]
            // Stay behind the pelvic opening and away from resting arms. Reach
            // farther down the lateral hamstrings than at the medial fold.
            val lower = -1.33f - 0.52f * smooth(0.42f, 1.15f, x)
            val back = smooth(-0.38f, -0.90f, z)
            val thigh = smooth(0.48f, 0.84f, x) * smooth(-0.70f, -1.22f, y)
            val mask = smooth(lower, lower + 0.54f, y) * smooth(1.00f, 0.25f, y) *
                smooth(1.82f, 1.39f, x) * (back + (1f - back) * thigh * smooth(0.26f, -0.28f, z))
            if (mask <= 0.0001f || BlossomSdfBodyBuilder.isRestingHandOrDistalForearm(x, y, z)) continue
            share[v] = mask
            ids[count++] = v
        }
        vertices = ids.copyOf(count)
        saved = FloatArray(count * 6)
        offsets = FloatArray(count * 3)
        shape = FloatArray(count * 4)
        for (k in vertices.indices) {
            val i = vertices[k] * 4
            val x = bind[i] * BlossomSdfBodyBuilder.PATCH_RX
            val y = bind[i + 1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
            val ax = abs(x)
            val lateral = smooth(0.32f, 1.34f, ax)
            val center = 0.78f + 0.14f * smooth(-0.25f, -1.20f, y)
            val bell = dome((ax - center) / 0.97f, (y + 0.42f + 0.12f * lateral) / 1.20f)
            val bridge = dome((ax - 0.94f) / 0.83f, (y + 0.90f + 0.33f * lateral) / 0.91f)
            // Broad sacral relief keeps the center from forming the highest
            // point of a single continuous shelf across both hips.
            val relief = dome(x / 0.50f, (y + 0.22f) / 0.96f)
            shape[k * 4] = x
            shape[k * 4 + 1] = bell
            shape[k * 4 + 2] = bridge
            shape[k * 4 + 3] = relief
        }
        // Only revisit triangles touching the corrective, including its boundary.
        fun index(i: Int) = mesh.intIndexBuffer?.get(i) ?: (mesh.indexBuffer.get(i).toInt() and 65535)
        val tri = IntArray(mesh.indexCount)
        var n = 0
        for (i in tri.indices step 3) {
            val a = index(i)
            val b = index(i + 1)
            val c = index(i + 2)
            if (share[a] + share[b] + share[c] == 0f) continue
            tri[n++] = a
            tri[n++] = b
            tri[n++] = c
        }
        triangles = tri.copyOf(n)
    }

    // Fade out the table-limited v65/v66 offsets only within this corrective.
    fun recliningShare(vertex: Int) = 1f - share[vertex]

    fun pose(pair: BlossomLegIkRig.LegPairIkSolution) {
        fun flex(leg: BlossomLegIkRig.SideLegIkSolution): Float {
            val axis = leg.poseFemur.axisY
            val rest = leg.restFemur.axisY
            return smooth(0f, 0.78f, axis.z * -rest.y + axis.y * rest.z)
        }
        val left = flex(pair.left)
        val right = flex(pair.right)
        for (k in vertices.indices) {
            val x = shape[k * 4]
            val side = if (x < 0f) -1f else 1f
            val leg = if (x < 0f) pair.left else pair.right
            val bend = if (x < 0f) left else right
            val spread = (side * leg.poseFemur.axisY.x).coerceIn(-0.20f, 0.30f)
            val bell = shape[k * 4 + 1] * (1f - 0.48f * spread)
            val bridge = shape[k * 4 + 2] * bend
            val relief = shape[k * 4 + 3]
            val w = share[vertices[k]]
            // Flexion elongates the gluteal mass into the thigh. Abduction
            // carries the lower portion outward and reduces central projection.
            offsets[k * 3] = w * side * smooth(0f, 0.68f, abs(x)) *
                (0.028f * bell + spread * 0.16f * bridge)
            offsets[k * 3 + 1] = -w * ((0.068f + 0.068f * bend) * bell + 0.088f * bridge)
            offsets[k * 3 + 2] = w * (0.085f * relief - 0.164f * bell - 0.048f * bridge)
        }
    }

    fun apply(mesh: DynamicGlMesh) {
        val d = mesh.vertexData
        for (k in vertices.indices) {
            val v = vertices[k]
            val p = v * stride
            d.copyInto(saved, k * 6, p, p + 6)
            for (j in 0..2) {
                d[p + j] += offsets[k * 3 + j]
                normals[v * 3 + j] = 0f
            }
        }
        for (i in triangles.indices step 3) {
            val a = triangles[i] * stride
            val b = triangles[i + 1] * stride
            val c = triangles[i + 2] * stride
            val ux = d[b] - d[a]
            val uy = d[b + 1] - d[a + 1]
            val uz = d[b + 2] - d[a + 2]
            val vx = d[c] - d[a]
            val vy = d[c + 1] - d[a + 1]
            val vz = d[c + 2] - d[a + 2]
            for (j in i..i + 2) {
                val n = triangles[j] * 3
                normals[n] += uy * vz - uz * vy
                normals[n + 1] += uz * vx - ux * vz
                normals[n + 2] += ux * vy - uy * vx
            }
        }
        for (v in vertices) {
            val n = v * 3
            val p = v * stride + 3
            val len = length(normals, n)
            if (len < 1e-7f) continue
            val w = smooth(0f, 0.7f, share[v])
            for (j in 0..2) d[p + j] += w * (normals[n + j] / len - d[p + j])
            val scale = 1f / length(d, p).coerceAtLeast(1e-6f)
            for (j in 0..2) d[p + j] *= scale
        }
    }

    fun restore(mesh: DynamicGlMesh) {
        for (k in vertices.indices) saved.copyInto(mesh.vertexData, vertices[k] * stride, k * 6, k * 6 + 6)
    }

    private fun length(d: FloatArray, i: Int) =
        sqrt(d[i] * d[i] + d[i + 1] * d[i + 1] + d[i + 2] * d[i + 2])

    private fun smooth(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun dome(x: Float, y: Float): Float {
        val t = (1f - x * x - y * y).coerceAtLeast(0f)
        return t * t
    }
}
