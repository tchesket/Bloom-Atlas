package com.example.ui.components

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Beta Lab free pose ([FreeLegPose]): rounds her buttocks out at low hip bends. Her body was modelled lying down, so
 * without the all-fours shape mixed in her buttocks flatten into her thighs. On the uploaded body skin (after the
 * contour pass, before the shader's mix), each side's buttock moves toward her back (-z) by
 *   0.20 * (1 - [FreeLegPose.legBlend] of that side's hip) * R(|x|, 0.15, 0.6) * (1 - R(|x|, 1.05, 1.6))
 *        * R(-nz, 0, 0.6) * R(y, -1.05, -0.2) * (1 - R(y, 0.1, 1.3))
 * read where the skin rests (x, y and normal z; R is smoothstep). It is zero near the midline, so the sides can differ
 * without a step, and zero at 82 degrees. Body only, never the vulva patch. Normals take the change in the surface's
 * own normal there, so there is no edge where the rounding starts.
 */
internal class FreePoseButtocks(private val mesh: DynamicGlMesh, bindHole: FloatArray) {
    private val stride = DynamicGlMesh.FLOATS_PER_VERTEX
    /** Vertices that move, their static weight and side. */
    private val moved: IntArray
    private val weight: FloatArray
    private val side: FloatArray
    /** Vertices whose normals change (the moved ones and their neighbours), and the faces around each. */
    private val shaded: IntArray
    private val faceStart: IntArray
    private val faceList: IntArray
    private val triangles: IntArray
    private val gOld: FloatArray

    private fun ramp(v: Float, a: Float, b: Float): Float {
        val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    init {
        val n = mesh.vertexCount
        val w = FloatArray(n)
        val ids = ArrayList<Int>()
        for (i in 0 until n) {
            val x = bindHole[4*i] * BlossomSdfBodyBuilder.PATCH_RX
            val y = bindHole[4*i+1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
            val nz = bindHole[4*i+3]
            val ax = abs(x)
            val v = ramp(ax, 0.15f, 0.6f) * (1f - ramp(ax, 1.05f, 1.6f)) * ramp(-nz, 0f, 0.6f) *
                ramp(y, -1.05f, -0.2f) * (1f - ramp(y, 0.1f, 1.3f))
            if (v > 0f) { w[i] = v; ids.add(i) }
        }
        moved = ids.toIntArray()
        weight = FloatArray(moved.size) { w[moved[it]] }
        side = FloatArray(moved.size) { if (bindHole[4*moved[it]] < 0f) -1f else 1f }
        // Faces touching a moved vertex; their vertices are the ones whose normals change.
        fun index(k: Int) = mesh.intIndexBuffer?.get(k) ?: (mesh.indexBuffer[k].toInt() and 65535)
        val tris = ArrayList<Int>()
        val touched = BooleanArray(n)
        var k = 0
        while (k + 2 < mesh.indexCount) {
            val a = index(k); val b = index(k + 1); val c = index(k + 2)
            if (w[a] > 0f || w[b] > 0f || w[c] > 0f) {
                tris.add(a); tris.add(b); tris.add(c)
                touched[a] = true; touched[b] = true; touched[c] = true
            }
            k += 3
        }
        triangles = tris.toIntArray()
        val sh = ArrayList<Int>()
        val slot = IntArray(n) { -1 }
        for (i in 0 until n) if (touched[i]) { slot[i] = sh.size; sh.add(i) }
        shaded = sh.toIntArray()
        // Faces of the touched set around each shaded vertex (only those faces move or border the move).
        val counts = IntArray(shaded.size + 1)
        for (t in triangles.indices) counts[slot[triangles[t]] + 1]++
        for (s in 1..shaded.size) counts[s] += counts[s - 1]
        faceStart = counts.copyOf()
        val cursor = counts.copyOf()
        faceList = IntArray(triangles.size)
        for (t in triangles.indices) faceList[cursor[slot[triangles[t]]]++] = t / 3
        gOld = FloatArray(shaded.size * 3)
    }

    /** Area-weighted normal of the faces around shaded vertex [s], from the uploaded positions. */
    private fun faceNormal(s: Int, out: FloatArray, o: Int) {
        val data = mesh.vertexBuffer
        var nx = 0f; var ny = 0f; var nz = 0f
        for (f in faceStart[s] until faceStart[s + 1]) {
            val t = faceList[f] * 3
            val a = triangles[t] * stride; val b = triangles[t + 1] * stride; val c = triangles[t + 2] * stride
            val ux = data[b] - data[a]; val uy = data[b+1] - data[a+1]; val uz = data[b+2] - data[a+2]
            val vx = data[c] - data[a]; val vy = data[c+1] - data[a+1]; val vz = data[c+2] - data[a+2]
            nx += uy*vz - uz*vy; ny += uz*vx - ux*vz; nz += ux*vy - uy*vx
        }
        val l = sqrt(nx*nx + ny*ny + nz*nz).coerceAtLeast(1e-12f)
        out[o] = nx / l; out[o+1] = ny / l; out[o+2] = nz / l
    }

    /** Rounds the buttocks of the uploaded body skin for [pose]; run once per upload, after the contour pass. */
    fun apply(pose: FreeLegPose) {
        val left = 0.20f * (1f - pose.legBlend(pose.hipDeg(-1f)))
        val right = 0.20f * (1f - pose.legBlend(pose.hipDeg(1f)))
        if (left <= 0f && right <= 0f) return
        val data = mesh.vertexBuffer
        for (s in shaded.indices) faceNormal(s, gOld, 3 * s)
        for (j in moved.indices) {
            val d = weight[j] * (if (side[j] < 0f) left else right)
            val o = moved[j] * stride + 2
            data.put(o, data[o] - d)
        }
        val g = FloatArray(3)
        for (s in shaded.indices) {
            faceNormal(s, g, 0)
            val o = shaded[s] * stride + 3
            var nx = data[o]; var ny = data[o+1]; var nz = data[o+2]
            // Keep the skin's own shading; add only how much the surface's normal turned.
            val sign = if (gOld[3*s]*nx + gOld[3*s+1]*ny + gOld[3*s+2]*nz < 0f) -1f else 1f
            nx += sign * (g[0] - gOld[3*s]); ny += sign * (g[1] - gOld[3*s+1]); nz += sign * (g[2] - gOld[3*s+2])
            val l = sqrt(nx*nx + ny*ny + nz*nz).coerceAtLeast(1e-6f)
            data.put(o, nx / l); data.put(o+1, ny / l); data.put(o+2, nz / l)
        }
    }
}
