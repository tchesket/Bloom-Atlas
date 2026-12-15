package com.example.ui.components

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Both leg solvers start from these same packed rest positions and normals.
 * Save only the forefoot and toes so a toggle can restore them even mid-pose.
 */
internal class AstraFootContours(cache: BlossomSdfBodyBuilder.LegSkinCache) {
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
            blendForefoot(body, i, t)
        }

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
                for (c in 0 until cols) {
                    val i = ((digit * rows + r) * cols + c) * 6
                    val nx = data[i + 3]
                    val nz = data[i + 5]
                    val top = nz.coerceAtLeast(0f)
                    val rise = (if (index == 0) 0.023f else 0.027f) * root * (s * 5f).coerceAtMost(1f)
                    data[i] += nx * 0.007f * root
                    data[i + 2] += rise * (0.24f + 0.76f * top)
                    blendForefoot(data, i, root)
                }
            }
        }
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
