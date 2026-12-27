package com.example.ui.components

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * A short surface relaxation over the shoulder girdle. Select vertices in the
 * bind pose, then average only triangle neighbors in the current pose. This
 * keeps raised arms from influencing the neck and leaves the stitch fixed.
 */
internal class AstraShoulders(mesh: DynamicGlMesh, bind: FloatArray) {
    private val stride = DynamicGlMesh.FLOATS_PER_VERTEX
    private val offsets: IntArray
    private val weights: FloatArray
    private val neighbors: Array<IntArray>
    private val original: FloatArray
    private val next: FloatArray

    init {
        fun fade(a: Float, b: Float, x: Float): Float {
            val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
        val selected = ArrayList<Int>()
        val strengths = ArrayList<Float>()
        val rings = arrayOfNulls<MutableSet<Int>>(mesh.vertexCount)
        for (v in 0 until mesh.vertexCount) {
            val y = bind[v * 4 + 1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
            if (y <= 3.68f || y >= 5.22f) continue
            val x = abs(bind[v * 4] * BlossomSdfBodyBuilder.PATCH_RX)
            val collar = fade(4.37f, 4.69f, y) * fade(5.22f, 5.02f, y)
            val cap = fade(1.20f, 1.52f, x) * fade(3.68f, 4.35f, y) * fade(1.94f, 1.62f, x)
            val w = max(collar, cap * 0.76f) * fade(-0.45f, 0.35f, bind[v * 4 + 3])
            if (w <= 0.001f) continue
            selected.add(v)
            strengths.add(w)
            rings[v] = linkedSetOf()
        }
        fun index(i: Int) = mesh.intIndexBuffer?.get(i) ?: (mesh.indexBuffer.get(i).toInt() and 65535)
        for (i in 0 until mesh.indexCount step 3) {
            val a = index(i)
            val b = index(i + 1)
            val c = index(i + 2)
            rings[a]?.apply { add(b); add(c) }
            rings[b]?.apply { add(a); add(c) }
            rings[c]?.apply { add(a); add(b) }
        }
        offsets = IntArray(selected.size) { selected[it] * stride }
        weights = strengths.toFloatArray()
        neighbors = Array(selected.size) { rings[selected[it]]!!.map { v -> v * stride }.toIntArray() }
        original = FloatArray(offsets.size * 6)
        next = FloatArray(original.size)
    }

    // Only the committed render buffer receives the softening. Leave the rig's
    // source vertices intact so repeated poses and switching heads cannot drift.
    fun commit(mesh: DynamicGlMesh) {
        val data = mesh.vertexData
        for (i in offsets.indices) data.copyInto(original, i * 6, offsets[i], offsets[i] + 6)
        try {
            repeat(2) {
                for (i in offsets.indices) {
                    val o = offsets[i]
                    val dst = i * 6
                    var x = 0f; var y = 0f; var z = 0f
                    var nx = 0f; var ny = 0f; var nz = 0f
                    for (j in neighbors[i]) {
                        x += data[j] - data[o]
                        y += data[j + 1] - data[o + 1]
                        z += data[j + 2] - data[o + 2]
                        nx += data[j + 3]
                        ny += data[j + 4]
                        nz += data[j + 5]
                    }
                    val n = neighbors[i].size.coerceAtLeast(1)
                    val w = weights[i] * 0.68f
                    nx = data[o + 3] * (1f - w) + nx * (w / n)
                    ny = data[o + 4] * (1f - w) + ny * (w / n)
                    nz = data[o + 5] * (1f - w) + nz * (w / n)
                    val inv = 1f / sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                    nx *= inv; ny *= inv; nz *= inv
                    // Relax along the normal only, preserving the tangential
                    // spacing of the collar, trapezius and deltoid vertices.
                    val lift = ((x * nx + y * ny + z * nz) / n).coerceIn(-0.013f, 0.013f) * w
                    next[dst] = data[o] + nx * lift
                    next[dst + 1] = data[o + 1] + ny * lift
                    next[dst + 2] = data[o + 2] + nz * lift
                    next[dst + 3] = nx
                    next[dst + 4] = ny
                    next[dst + 5] = nz
                }
                for (i in offsets.indices) next.copyInto(data, offsets[i], i * 6, i * 6 + 6)
            }
            mesh.commitVertices()
        } finally {
            for (i in offsets.indices) original.copyInto(data, offsets[i], i * 6, i * 6 + 6)
        }
    }
}
// AI Studio sync refresh 2026-12-22
