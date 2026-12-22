package com.example.ui.components

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Both leg solvers start from these same packed rest positions and normals.
 * Save only the forefoot and toes so a toggle can restore them even mid-pose.
 */
internal class AstraFootContours(cache: BlossomSdfBodyBuilder.LegSkinCache, mesh: DynamicGlMesh) {
    private val toes = cache.toesBasePosNorm.copyOf()
    private val offsets = cache.bodyVertIndices.indices.filter { cache.bodyBasePosNorm[it * 6 + 1] < -4.74f }
    private val original = FloatArray(offsets.size * 6)

    init {
        val body = cache.bodyBasePosNorm
        offsets.forEachIndexed { j, vertex ->
            val i = vertex * 6
            body.copyInto(original, j * 6, i, i + 6)

            // Lower the dorsal overhang along the oblique line of the metatarsal
            // heads. Leave the sole at its contact height and retain the arch.
            val lateral = ((abs(body[i]) - 1.69f) / 0.42f).coerceIn(0f, 1f)
            val t = ((-body[i + 1] - 4.94f + 0.20f * lateral) / 0.41f).coerceIn(0f, 1f)
            val dorsal = (body[i + 2] + 1.08f).coerceAtLeast(0f)
            if (t > 0f && dorsal > 0f) {
                val scale = 1f - 0.36f * t * t * (3f - 2f * t)
                body[i + 2] -= dorsal * (1f - scale)
                val slope = dorsal * 0.36f * 6f * t * (1f - t) / 0.41f
                val dx = if (lateral > 0f && lateral < 1f) {
                    (if (body[i] < 0f) -1f else 1f) * 0.20f / 0.42f
                } else 0f
                val nz = body[i + 5] / scale
                setNormal(body, i, body[i + 3] + nz * slope * dx, body[i + 4] - nz * slope, nz)
            }
            body[i + 1] += 0.036f * t * t
            levelBall(body, i)
            tuckForefootEdges(body, i)
            blendForefoot(body, i, t)
        }
        smoothForefoot(cache, mesh)
        for (vertex in offsets) sinkIntoToes(body, vertex * 6)

        val data = cache.toesBasePosNorm
        val specs = BlossomSdfBodyBuilder.BLOSSOM_TOE_SPECS
        val cols = BlossomSdfBodyBuilder.TOE_COLS
        val rows = BlossomSdfBodyBuilder.TOE_ROWS
        for (digit in 0 until 2 * specs.size) {
            val index = digit % specs.size
            val spec = specs[index]
            for (r in 0 until rows) {
                val s = BlossomSdfBodyBuilder.toeRowParameterS(r, rows, spec, index == 0)
                if (s >= 0.64f) break
                // Carry each knuckle into the ball, then blend back to the
                // existing toe before the nail bed. Keep web valleys distinct.
                val t = ((0.64f - s) / 0.38f).coerceIn(0f, 1f)
                val root = t * t * (3f - 2f * t)
                // Close the open first rings inside the foot. The outer two toes' used to show at the foot's edges.
                val edgeToe = index == 0 || index == 4
                val narrow = (if (edgeToe) 0.62f else 0.42f) *
                    (1f - ease(s / (if (index == 4) 0.40f else if (index == 0) 0.30f else 0.27f)))
                val first = (digit * rows + r) * cols * 6
                val middle = 0.5f * (data[first] + data[first + (cols - 1) / 2 * 6])
                val height = 0.5f * (data[first + 2] + data[first + (cols - 1) / 2 * 6 + 2])
                for (c in 0 until cols) {
                    val i = ((digit * rows + r) * cols + c) * 6
                    val nx = data[i + 3]
                    val nz = data[i + 5]
                    val top = nz.coerceAtLeast(0f)
                    val rise = (if (index == 0) 0.023f else 0.027f) * root * (s * 5f).coerceAtMost(1f)
                    data[i] += nx * 0.007f * root + (middle - data[i]) * narrow
                    if (edgeToe) data[i + 2] += (height - data[i + 2]) * narrow
                    data[i + 2] += rise * (0.24f + 0.76f * top)
                    blendForefoot(data, i, root)
                }
            }
        }
    }

    /**
     * Bring the front of the ball down to the level of the toes' undersides. Off the table (on all fours) the sole
     * regains its full depth and the toes do not, which left them in a step below the ball.
     */
    private fun levelBall(body: FloatArray, i: Int) {
        val lateral = ((abs(body[i]) - 1.676f) / 0.438f).coerceIn(0f, 1f)
        val depth = -1.088f - body[i + 2]
        if (depth <= 0f) return
        val t = ease((-body[i + 1] - 4.88f + 0.17f * lateral) / 0.32f)
        val keep = 1f - 0.92f * t
        val slope = depth * 0.92f * 6f * t.coerceIn(0f, 1f) * (1f - t) / 0.32f
        body[i + 2] = -1.088f - depth * keep
        setNormal(body, i, body[i + 3], body[i + 4] - slope * abs(body[i + 5]), body[i + 5])
    }

    /**
     * Narrow the forefoot to the sides of the big and little toes, and draw its outer front back so the
     * two outer toes show more than their nails.
     */
    private fun tuckForefootEdges(body: FloatArray, i: Int) {
        val x = abs(body[i])
        val y = body[i + 1]
        val side = if (body[i] < 0f) -1f else 1f
        if (x > 2.06f) {
            // Only a little until the toe's buried base is behind us, or that base shows along the side.
            val narrow = 0.10f * ease((-y - 4.87f) / 0.10f) + 0.20f * ease((-y - 4.99f) / 0.10f)
            body[i] = side * (2.06f + (x - 2.06f) * (1f - narrow))
        } else if (x < 1.67f) {
            body[i] = side * (1.67f - (1.67f - x) * (1f - 0.36f * ease((-y - 5.08f) / 0.19f)))
        }
        // The sole keeps its reach and goes on covering the toe from below.
        val above = 0.25f + 0.75f * ease((body[i + 2] + 1.065f) / 0.07f)
        body[i + 1] = y + 0.082f * above * ease((x - 1.94f) / 0.17f) * ease((-y - 4.92f) / 0.20f)
    }

    /** Round off the coarse facets around the ball of the foot by averaging each vertex with its neighbours. */
    private fun smoothForefoot(cache: BlossomSdfBodyBuilder.LegSkinCache, mesh: DynamicGlMesh) {
        val body = cache.bodyBasePosNorm
        val slot = HashMap<Int, Int>()
        for (vertex in offsets) slot[cache.bodyVertIndices[vertex]] = vertex
        val rings = HashMap<Int, MutableSet<Int>>()
        fun index(i: Int) = mesh.intIndexBuffer?.get(i) ?: (mesh.indexBuffer.get(i).toInt() and 65535)
        for (i in 0 until mesh.indexCount step 3) {
            val a = slot[index(i)] ?: continue
            val b = slot[index(i + 1)] ?: continue
            val c = slot[index(i + 2)] ?: continue
            rings.getOrPut(a) { linkedSetOf() }.apply { add(b); add(c) }
            rings.getOrPut(b) { linkedSetOf() }.apply { add(a); add(c) }
            rings.getOrPut(c) { linkedSetOf() }.apply { add(a); add(b) }
        }
        val weight = rings.keys.associateWith { 0.62f * ease((-body[it * 6 + 1] - 4.86f) / 0.14f) }
        val next = HashMap<Int, FloatArray>()
        // Each inward pass is followed by a weaker outward one, so the foot loses facets but little size.
        for (step in floatArrayOf(1f, -0.55f, 1f, -0.55f, 1f, -0.55f, 1f, -0.45f)) {
            for ((v, ring) in rings) {
                val w = weight.getValue(v)
                if (w <= 0f) continue
                // The sole has the largest facets and shows on all fours, so it gets little of its size back.
                val pass = if (step < 0f) step * (0.15f + 0.85f * ease((body[v * 6 + 2] + 1.06f) / 0.08f)) else step
                val mean = FloatArray(6)
                for (n in ring) for (k in 0 until 6) mean[k] += body[n * 6 + k] / ring.size
                next[v] = FloatArray(6) { k ->
                    val here = body[v * 6 + k]
                    here + (mean[k] - here) * w * (if (k < 3) pass else pass.coerceAtLeast(0f))
                }
            }
            for ((v, value) in next) {
                value.copyInto(body, v * 6)
                setNormal(body, v * 6, value[3], value[4], value[5])
            }
        }
    }

    /**
     * Draw the front of the ball in under each toe's skin, so the two meet along a rounded line. Its rim used to
     * stand proud of the toes as a stepped edge under them. The webs between the toes stay where they are.
     */
    private fun sinkIntoToes(body: FloatArray, i: Int) {
        val side = if (body[i] < 0f) -1f else 1f
        for ((index, spec) in BlossomSdfBodyBuilder.BLOSSOM_TOE_SPECS.withIndex()) {
            if (index == 4) continue
            val dx = abs(body[i]) - spec.rootAx
            val dy = body[i + 1] - spec.rootY
            val forward = dx * sin(spec.yawOut) - dy * cos(spec.yawOut)
            val lateral = dx * cos(spec.yawOut) + dy * sin(spec.yawOut)
            val height = body[i + 2] - spec.rootZ
            val out = sqrt((lateral / spec.rLat).let { it * it } + (height / spec.rZ).let { it * it })
            val w = ease((forward + 0.045f) / 0.10f) * (1f - ease((out - 1.35f) / 0.45f))
            if (w <= 0f || out <= SUNK) continue
            val pull = (1f - SUNK / out) * w
            body[i] -= side * lateral * cos(spec.yawOut) * pull
            body[i + 1] -= lateral * sin(spec.yawOut) * pull
            body[i + 2] -= height * pull
        }
    }

    private fun ease(value: Float): Float {
        val t = value.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun blendForefoot(data: FloatArray, i: Int, weight: Float) {
        val x = abs(data[i])
        val side = if (data[i] < 0f) -1f else 1f
        val h = (data[i + 2] + 1.04f) / 0.055f
        val w = (weight * 1.65f).coerceAtMost(1f) * ((h - 0.03f) / 0.58f).coerceIn(0f, 1f)
        if (w <= 0f) return
        // Resolve the individual metatarsal ridges progressively toward the toes.
        var ridges = 0f
        for (spec in BlossomSdfBodyBuilder.BLOSSOM_TOE_SPECS) {
            val d = (x - spec.rootAx) / spec.rLat
            ridges += d * exp(-d * d)
        }
        val lateral = ((x - 1.85f) * 1.25f).coerceIn(-0.38f, 0.38f)
        blendDigitNormal(data, i, side * (lateral + 0.43f * ridges * w), -0.32f, h, w)
    }

    fun restore(cache: BlossomSdfBodyBuilder.LegSkinCache) {
        offsets.forEachIndexed { j, vertex ->
            original.copyInto(cache.bodyBasePosNorm, vertex * 6, j * 6, j * 6 + 6)
        }
        toes.copyInto(cache.toesBasePosNorm)
    }
}

/** How far out from a toe's middle the ball ends up, relative to the toe's own radius. */
private const val SUNK = 0.60f

private fun setNormal(data: FloatArray, i: Int, x: Float, y: Float, z: Float) {
    val inv = 1f / sqrt(x * x + y * y + z * z).coerceAtLeast(1e-5f)
    data[i + 3] = x * inv
    data[i + 4] = y * inv
    data[i + 5] = z * inv
}

/** Blend toward a common dorsal or plantar tangent across separate mesh boundaries. */
internal fun blendDigitNormal(data: FloatArray, i: Int, x: Float, y: Float, height: Float, w: Float) {
    val nx = data[i + 3] * (1f - w) + x * w
    val ny = data[i + 4] * (1f - w) + y * w
    val nz = data[i + 5] * (1f - w) + (if (height < 0f) -w else w)
    setNormal(data, i, nx, ny, nz)
}
// AI Studio sync refresh 2026-12-22
