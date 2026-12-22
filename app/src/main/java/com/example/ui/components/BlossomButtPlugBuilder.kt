package com.example.ui.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Procedural 3D contoured silicone & faceted crystal-gem butt plug mesh builder for Blossom.
 */
internal object BlossomButtPlugBuilder {

    const val ZONE_PLUG_SILICONE = 4.0f
    const val ZONE_PLUG_JEWEL = 5.0f

    const val PLUG_RADIAL_COLS = 49 // wraps smoothly around 0..2*PI
    const val PLUG_PROFILE_ROWS = 44
    const val PLUG_VERTEX_COUNT = PLUG_RADIAL_COLS * PLUG_PROFILE_ROWS
    const val PLUG_INDEX_COUNT = (PLUG_RADIAL_COLS - 1) * (PLUG_PROFILE_ROWS - 1) * 6

    /** How far the plug slides out along its axis at full withdraw: the widest bulb section reaches the ring. */
    const val WITHDRAW_TRAVEL = 0.120f

    /** Radius of the plug section sitting in the anal ring at [withdraw] (0 = seated at the neck, 1 = bulb). */
    fun radiusAtSphincter(withdraw: Float): Float {
        // Matches the bulb-to-neck profile segment: s = -0.120 + 0.120u, r = 0.130 - 0.062 smoothStep(u)
        val u = 1f - withdraw.coerceIn(0f, 1f)
        return 0.130f - 0.062f * smoothStep(0f, 1f, u)
    }

    /** Centre of the flared base face along the plug axis, and its radius (touch hit-testing). */
    const val BASE_FACE_S = 0.060f
    const val BASE_RADIUS = 0.150f

    /** Where the scene last built the plug (render thread → touch handling); null while the plug is hidden. */
    @Volatile
    var publishedAnchor: ButtPlugAnchor? = null

    data class ButtPlugAnchor(
        val cx: Float,
        val cy: Float,
        val cz: Float,
        val nx: Float,
        val ny: Float,
        val nz: Float
    )

    fun createEmptyButtPlugMesh(): DynamicGlMesh {
        val mesh = DynamicGlMesh(PLUG_VERTEX_COUNT, PLUG_INDEX_COUNT)
        mesh.setIndices(buildGridIndices(PLUG_RADIAL_COLS, PLUG_PROFILE_ROWS))
        return mesh
    }

    private fun evaluateButtPlugProfile(t: Float): Triple<Float, Float, Float> {
        val x = t.coerceIn(0f, 1f)
        // Profile runs smoothly from internal bullet tip (s = -0.285f) through swollen bulb,
        // cinched anal sphincter neck (s = 0.0f, r = 0.068f), flared contoured base (s = +0.052f, r = 0.150f),
        // bezel recess, and faceted rose crystal gem dome (s = +0.096f).
        return when {
            x <= 0.08f -> {
                val u = x / 0.08f
                val theta = u * (PI.toFloat() * 0.5f)
                val s = -0.285f + 0.048f * (1f - cos(theta))
                val r = max(0.0012f, 0.068f * sin(theta))
                Triple(s, r, ZONE_PLUG_SILICONE)
            }
            x <= 0.36f -> {
                val u = (x - 0.08f) / 0.28f
                val s = -0.237f + 0.117f * u
                val swell = sin(u * (PI.toFloat() * 0.5f))
                val r = 0.068f + 0.062f * swell
                Triple(s, r, ZONE_PLUG_SILICONE)
            }
            x <= 0.62f -> {
                val u = (x - 0.36f) / 0.26f
                val w = smoothStep(0f, 1f, u)
                val s = -0.120f + 0.120f * u
                val r = 0.130f - 0.062f * w
                Triple(s, r, ZONE_PLUG_SILICONE)
            }
            x <= 0.78f -> {
                val u = (x - 0.62f) / 0.16f
                val w = smoothStep(0f, 1f, u)
                val s = 0.0f + 0.052f * u
                val r = 0.068f + 0.082f * w
                Triple(s, r, ZONE_PLUG_SILICONE)
            }
            x <= 0.85f -> {
                val u = (x - 0.78f) / 0.07f
                val theta = u * (PI.toFloat() * 0.5f)
                val s = 0.052f + 0.017f * sin(theta)
                val r = 0.150f - 0.052f * (1f - cos(theta))
                Triple(s, r, ZONE_PLUG_SILICONE)
            }
            x <= 0.93f -> {
                val u = (x - 0.85f) / 0.08f
                val s = 0.069f + 0.022f * smoothStep(0f, 1f, u)
                val r = 0.098f - 0.036f * u
                Triple(s, r, ZONE_PLUG_JEWEL)
            }
            else -> {
                val u = (x - 0.93f) / 0.07f
                val s = 0.091f + 0.005f * (1f - u * u)
                val r = max(0.0012f, 0.062f * (1f - u))
                Triple(s, r, ZONE_PLUG_JEWEL)
            }
        }
    }

    /**
     * Generates/repositions Blossom's 3D contoured butt plug cleanly anchored into the stretched
     * anal sphincter ring with lubricated neck seating and a sparkling faceted crystal jewel base.
     */
    fun updateButtPlugMesh(
        plugMesh: DynamicGlMesh,
        anchor: ButtPlugAnchor
    ) {
        val dst = plugMesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val upX = if (abs(anchor.ny) < 0.88f) 0f else 1f
        val upY = if (abs(anchor.ny) < 0.88f) 1f else 0f
        val upZ = 0f
        var ux = upY * anchor.nz - upZ * anchor.ny
        var uy = upZ * anchor.nx - upX * anchor.nz
        var uz = upX * anchor.ny - upY * anchor.nx
        val uLen = sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(1e-6f)
        ux /= uLen; uy /= uLen; uz /= uLen
        val vx = anchor.ny * uz - anchor.nz * uy
        val vy = anchor.nz * ux - anchor.nx * uz
        val vz = anchor.nx * uy - anchor.ny * ux

        for (r in 0 until PLUG_PROFILE_ROWS) {
            val t = r.toFloat() / (PLUG_PROFILE_ROWS - 1)
            val (s, rawRadius, zone) = evaluateButtPlugProfile(t)
            val ax = anchor.cx + anchor.nx * s
            val ay = anchor.cy + anchor.ny * s
            val az = anchor.cz + anchor.nz * s
            val isFacetZone = zone > (ZONE_PLUG_SILICONE + 0.5f)
            for (c in 0 until PLUG_RADIAL_COLS) {
                val uNorm = c.toFloat() / (PLUG_RADIAL_COLS - 1)
                val phi = uNorm * (2f * PI.toFloat())
                val facetScale = if (isFacetZone && rawRadius > 0.02f && t < 0.94f) {
                    val crown = abs(cos(phi * 6f))
                    0.965f + 0.035f * crown
                } else {
                    1f
                }
                val rad = rawRadius * facetScale
                val cosP = cos(phi)
                val sinP = sin(phi)
                val rx = ux * cosP + vx * sinP
                val ry = uy * cosP + vy * sinP
                val rz = uz * cosP + vz * sinP

                val out = (r * PLUG_RADIAL_COLS + c) * stride
                dst[out] = ax + rx * rad
                dst[out + 1] = ay + ry * rad
                dst[out + 2] = az + rz * rad
                dst[out + 6] = uNorm
                dst[out + 7] = t
                dst[out + 8] = if (t < 0.58f) 0.58f + 0.42f * t else 0.96f
                dst[out + 9] = zone
            }
        }
        computeGridNormals(dst, PLUG_RADIAL_COLS, PLUG_PROFILE_ROWS, wrapU = true)
        for (c in 0 until PLUG_RADIAL_COLS) {
            val tipOut = c * stride
            dst[tipOut + 3] = -anchor.nx; dst[tipOut + 4] = -anchor.ny; dst[tipOut + 5] = -anchor.nz
            val capOut = ((PLUG_PROFILE_ROWS - 1) * PLUG_RADIAL_COLS + c) * stride
            dst[capOut + 3] = anchor.nx; dst[capOut + 4] = anchor.ny; dst[capOut + 5] = anchor.nz
        }
        plugMesh.commitVertices()
    }

    private fun buildGridIndices(cols: Int, rows: Int): ShortArray {
        val out = ShortArray((cols - 1) * (rows - 1) * 6)
        var k = 0
        for (r in 0 until rows - 1) {
            for (c in 0 until cols - 1) {
                val i0 = (r * cols + c).toShort()
                val i1 = (r * cols + c + 1).toShort()
                val i2 = ((r + 1) * cols + c).toShort()
                val i3 = ((r + 1) * cols + c + 1).toShort()
                out[k++] = i0; out[k++] = i1; out[k++] = i2
                out[k++] = i1; out[k++] = i3; out[k++] = i2
            }
        }
        return out
    }

    private fun computeGridNormals(
        data: FloatArray,
        cols: Int,
        rows: Int,
        wrapU: Boolean
    ) {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        for (r in 0 until rows) {
            val rPrev = max(0, r - 1)
            val rNext = min(rows - 1, r + 1)
            for (c in 0 until cols) {
                val cPrev = if (wrapU && c == 0) cols - 2 else max(0, c - 1)
                val cNext = if (wrapU && c == cols - 1) 1 else min(cols - 1, c + 1)

                val iL = (r * cols + cPrev) * stride
                val iR = (r * cols + cNext) * stride
                val iD = (rPrev * cols + c) * stride
                val iU = (rNext * cols + c) * stride

                val tx = data[iR] - data[iL]
                val ty = data[iR + 1] - data[iL + 1]
                val tz = data[iR + 2] - data[iL + 2]

                val bx = data[iU] - data[iD]
                val by = data[iU + 1] - data[iD + 1]
                val bz = data[iU + 2] - data[iD + 2]

                var nx = ty * bz - tz * by
                var ny = tz * bx - tx * bz
                var nz = tx * by - ty * bx

                val len = sqrt(nx * nx + ny * ny + nz * nz)
                if (len > 1e-5f) {
                    nx /= len; ny /= len; nz /= len
                } else {
                    nx = 0f; ny = 0f; nz = 1f
                }

                val idx = (r * cols + c) * stride
                data[idx + 3] = nx; data[idx + 4] = ny; data[idx + 5] = nz
            }
        }
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
// AI Studio sync refresh 2026-12-22
