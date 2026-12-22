package com.example.ui.components

import com.example.ui.components.BlossomCraniofacialV84Builder.smoothStep
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Extra sampling at the end of the bridge, the alar folds and the nostril rims only.
 * Constructed once with the neutral head. Existing vertex IDs (eyes, mouth and neck)
 * stay fixed and the extra points travel with the same rigid part of the head.
 */
internal object BlossomNasalSurface {
    private const val STRIDE = DynamicGlMesh.FLOATS_PER_VERTEX

    // Broad phase in the neutral world frame. The precise limits below are head local.
    private val frontZ = BlossomUpperBodyBuilder.V84_HEAD_CENTER_Z + 0.66f * BlossomUpperBodyBuilder.V84_HEAD_SCALE

    class Patch(val triangles: ShortArray, val parents: List<Pair<Int, Int>>)

    fun refine(base: ShortArray, x: FloatArray, y: FloatArray, z: FloatArray): Patch {
        val parents = ArrayList<Pair<Int, Int>>()
        val level = IntArray(x.size)
        for (i in x.indices) {
            if (abs(x[i]) > 0.20f || z[i] < frontZ) continue
            val p = BlossomUpperBodyBuilder.v84HeadWorldToLocal(x[i], y[i], z[i])
            if (p[1] in -0.303f..-0.123f && p[2] > 0.70f) {
                // Only the tight curvature inside the alar rims needs a second pass, and the walls of the
                // nostril openings a third, so their rims stay smooth when seen edge-on.
                level[i] = when {
                    aperture(abs(p[0]), p[1], p[2]) < 1.8f -> 3
                    abs(p[0]) < 0.105f && p[1] in -0.290f..-0.205f -> 2
                    else -> 1
                }
            }
        }
        // A sample inserted on an edge is refined as far as the coarser of its two ends.
        val insertedLevel = ArrayList<Int>()
        fun levelOf(i: Int) = if (i < level.size) level[i] else insertedLevel[i - level.size]
        var triangles = base
        repeat(3) { pass ->
            // An edge gets one shared midpoint on both of its incident triangles.
            // Along the perimeter a triangle with just two selected corners splits in two.
            val mids = HashMap<Long, Int>()
            fun selected(i: Int) = levelOf(i) > pass
            fun mid(a: Int, b: Int): Int {
                val key = (min(a, b).toLong() shl 32) or max(a, b).toLong()
                return mids.getOrPut(key) {
                    parents.add(a to b)
                    insertedLevel.add(min(levelOf(a), levelOf(b)))
                    x.size + parents.lastIndex
                }
            }
            var extra = 0
            for (i in triangles.indices step 3) {
                val a = triangles[i].toInt() and 65535
                val b = triangles[i + 1].toInt() and 65535
                val c = triangles[i + 2].toInt() and 65535
                if (selected(a) && selected(b)) extra++
                if (selected(b) && selected(c)) extra++
                if (selected(c) && selected(a)) extra++
            }
            val result = ShortArray(triangles.size + extra * 3)
            var cursor = 0
            fun emit(a: Int, b: Int, c: Int) {
                result[cursor++] = a.toShort()
                result[cursor++] = b.toShort()
                result[cursor++] = c.toShort()
            }
            fun bisect(a: Int, b: Int, c: Int) {
                val m = mid(a, b)
                emit(a, m, c)
                emit(m, b, c)
            }
            for (i in triangles.indices step 3) {
                val a = triangles[i].toInt() and 65535
                val b = triangles[i + 1].toInt() and 65535
                val c = triangles[i + 2].toInt() and 65535
                val sa = selected(a)
                val sb = selected(b)
                val sc = selected(c)
                when {
                    sa && sb && sc -> {
                        val ab = mid(a, b)
                        val bc = mid(b, c)
                        val ca = mid(c, a)
                        emit(a, ab, ca)
                        emit(ab, b, bc)
                        emit(ca, bc, c)
                        emit(ab, bc, ca)
                    }
                    sa && sb -> bisect(a, b, c)
                    sb && sc -> bisect(b, c, a)
                    sc && sa -> bisect(c, a, b)
                    else -> emit(a, b, c)
                }
            }
            triangles = result
        }
        return Patch(triangles, parents)
    }

    private fun sq(x: Float) = x * x

    /**
     * Distance across her nostril opening in head-local units, 1 at the rim: a teardrop on the sloping underside of the
     * nose, blunt at the alar base and narrowing toward the tip, about 9.5 mm long and 5 to 6.5 mm wide. Its long axis
     * runs from the tip back and out at 40 degrees to the midline. VulvaGlRenderer shades the same shape.
     */
    fun aperture(ax: Float, y: Float, z: Float): Float {
        val dx = ax - 0.047f
        val along = 0.48f * (y + 0.256f) + 0.877f * (z - 0.852f)
        val u = (0.643f * dx - 0.766f * along) / 0.038f
        val v = (0.766f * dx + 0.643f * along) / (0.020f * (1f + 0.3f * u.coerceIn(-1f, 1f)))
        return sqrt(u * u + v * v)
    }

    fun sculpt(patch: Patch, data: FloatArray, baseCount: Int, weights: FloatArray) {
        // Project the inserted edge samples back onto the smooth undetailed surface.
        for ((i, edge) in patch.parents.withIndex()) {
            val a = edge.first * STRIDE
            val b = edge.second * STRIDE
            val dst = (baseCount + i) * STRIDE
            for (j in 0 until STRIDE) data[dst + j] = (data[a + j] + data[b + j]) * 0.5f
            val d = BlossomCraniofacialV84Builder.evalUnifiedWorldSdf(data[dst], data[dst + 1], data[dst + 2])
            for (j in 0..2) data[dst + j] -= d * data[dst + 3 + j]
        }
        val count = baseCount + patch.parents.size
        for (i in 0 until count) {
            val k = i * STRIDE
            if (abs(data[k]) > 0.20f || data[k + 2] < frontZ) continue
            val p = BlossomUpperBodyBuilder.v84HeadWorldToLocal(data[k], data[k + 1], data[k + 2])
            val x = abs(p[0])
            val y = p[1]
            val z = p[2]
            val blend = (1f - smoothStep(0.124f, 0.156f, x)) * smoothStep(-0.304f, -0.282f, y) *
                (1f - smoothStep(-0.164f, -0.123f, y)) * smoothStep(0.71f, 0.76f, z)
            if (blend == 0f) continue
            weights[i] = blend
            // An opening, not a dimple: inside a defined rim the floor drops about 3 mm along the normal of the
            // sloping underside, so the alar rim and the central column stay proud. The inset is normal to the
            // aperture's plane, so the nostril shading in VulvaGlRenderer still finds the same teardrop.
            val radius = aperture(x, y, z)
            val floor = 1f - smoothStep(0.50f, 1.0f, radius)
            val roll = exp(-sq((radius - 1.10f) / 0.20f))
            val inset = blend * (0.022f * floor - 0.0015f * roll)
            // Ease the break above the lobule and define the return into the cheek.
            val bridge = exp(-sq(x / 0.061f) - sq((y + 0.153f) / 0.032f))
            val tip = exp(-sq(x / 0.056f) - sq((y + 0.194f) / 0.026f))
            val wing = exp(-sq((x - 0.086f) / 0.027f) - sq((y + 0.225f) / 0.033f))
            val crease = exp(-sq((x - 0.119f) / 0.018f) - sq((y + 0.234f) / 0.041f))
            val notch = exp(-sq(x / 0.015f) - sq((y + 0.212f) / 0.023f))
            val relief = 0.0040f * bridge - 0.0065f * tip + 0.0019f * notch + 0.005f * wing - 0.003f * crease
            val column = exp(-sq(x / 0.028f) - sq((y + 0.255f) / 0.035f))
            val w = BlossomUpperBodyBuilder.v84HeadLocalToWorld(
                p[0], y + 0.877f * inset - blend * 0.0065f * column, z - 0.48f * inset + blend * relief
            )
            data[k] = w[0]
            data[k + 1] = w[1]
            data[k + 2] = w[2]
            // Ease the old recessed supratip shadow together with the change in slope.
            val slope = exp(-sq(x / 0.078f) - sq((y + 0.172f) / 0.044f))
            data[k + 8] += (1f - data[k + 8]) * slope * 0.90f * blend
            data[k + 8] *= 1f - 0.53f * floor * blend
        }
    }
}
// AI Studio sync refresh 2026-12-22
