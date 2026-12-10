package com.example.ui.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v84.0 Reference-Calibrated Shaggy Layered Chestnut Bob & Choppy Feathered Bangs.
 *
 * Designed specifically for [BlossomCraniofacialV84Builder]'s unified 3D craniofacial SDF and
 * 2-pass depth-writing Pass F hair shader (`VulvaGlRenderer`), matching all four reference views:
 *  1. Seamless silky crown/occipital base cap conforming directly to `evalHeadLocalSdf` — fuller
 *     soft crown volume, seamless temple wrap behind the outer bangs (ZERO temple gap!), tucked
 *     cleanly behind the bangs anteriorly and curving gently around the ears.
 *  2. 198 continuous root-to-tip layered locks (22,176 vertices, 100% high crown/parietal roots —
 *     ZERO mid-head stair-step card roots):
 *     - 28 dense silky + 14 delicate piecey choppy feathered bangs hugging the v84 frontal SDF with
 *       organic scalloped brow-grazing lengths and seamless wrap around the outer temples.
 *     - 18 overlapping temple-to-cheek framing locks (9 per side) bridging the outer bangs smoothly
 *       across the temples and draping sleekly in front of the ears toward the jawline (ZERO bald
 *       temple wedge from front, 3/4, or side profile!).
 *     - 56 cohesive cheek-hugging layered side bob locks sweeping cleanly behind the upper ear
 *       (leaving a gentle natural upper-ear peek in profile) with softly rounded inward-curved
 *       salon-feathered shoulder-length ends.
 *     - 62 smooth rounded occipital & shaggy nape locks matching the full profile crown silhouette.
 *     - 20 subtle outer silhouette feathered wispy strands.
 */
internal object BlossomCraniofacialV84HairBuilder {

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun hash01(seed: Int, salt: Float): Float {
        val s = sin(seed * 127.1f + salt * 311.7f) * 43758.5453f
        return s - floor(s)
    }

    /**
     * Pushes a head-local point outward along the analytical gradient of v84's real 3D craniofacial
     * SDF until it clears the head by at least [clearance], plus enforces smooth neck & ear clearance
     * so no hair lock can clip through the forehead, cheeks, ears, jaw, or cervical column.
     */
    private fun enforceV84HeadClearance(
        pt: FloatArray,
        clearance: Float,
        clearEar: Boolean = true
    ) {
        var x = pt[0]
        var y = pt[1]
        var z = pt[2]

        if (y > -0.78f) {
            val eps = 0.008f
            for (iter in 0 until 4) {
                val d = BlossomCraniofacialV84Builder.evalHeadLocalSdf(x, y, z)
                if (d >= clearance) break
                val gx = BlossomCraniofacialV84Builder.evalHeadLocalSdf(x + eps, y, z) -
                    BlossomCraniofacialV84Builder.evalHeadLocalSdf(x - eps, y, z)
                val gy = BlossomCraniofacialV84Builder.evalHeadLocalSdf(x, y + eps, z) -
                    BlossomCraniofacialV84Builder.evalHeadLocalSdf(x, y - eps, z)
                val gz = BlossomCraniofacialV84Builder.evalHeadLocalSdf(x, y, z + eps) -
                    BlossomCraniofacialV84Builder.evalHeadLocalSdf(x, y, z - eps)
                val gLen = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(1e-4f)
                val step = (clearance - d) * 0.92f
                x += (gx / gLen) * step
                y += (gy / gLen) * step
                z += (gz / gLen) * step
            }
        }

        // Sculpted bilateral ear clearance (ear center at |x| = 0.56, y = -0.035, z = -0.085)
        if (clearEar && y in -0.24f..0.18f && z in -0.26f..0.06f && abs(x) > 0.44f) {
            val sgn = if (x >= 0f) 1f else -1f
            val ex = (abs(x) - 0.565f) / (0.068f + clearance * 0.7f)
            val ey = (y + 0.035f) / 0.165f
            val ez = (z + 0.085f) / 0.115f
            val eDist = sqrt(ex * ex + ey * ey + ez * ez)
            if (eDist < 1.0f) {
                val push = (1.0f - eDist) * 0.068f
                x += sgn * push
                if (z < -0.05f) {
                    z -= push * 0.55f
                }
            }
        }

        // Smooth cervical neck clearance below the jawline
        if (y < -0.42f) {
            val neckT = smoothStep(-0.42f, -1.22f, y)
            val neckZ = -0.055f - 0.135f * neckT
            val minNeckR = (0.350f + 0.035f * neckT) + clearance
            val dx = x
            val dz = z - neckZ
            val r = sqrt(dx * dx + dz * dz).coerceAtLeast(1e-4f)
            if (r < minNeckR) {
                val scale = minNeckR / r
                x = dx * scale
                z = neckZ + dz * scale
            }
        }

        pt[0] = x
        pt[1] = y
        pt[2] = z
    }

    private fun raycastV84SkullRadius(dx: Float, dy: Float, dz: Float): Float {
        val ox = 0f
        val oy = 0.12f
        val oz = -0.03f
        var lo = 0.42f
        var hi = 0.96f
        for (i in 0 until 9) {
            val mid = 0.5f * (lo + hi)
            val d = BlossomCraniofacialV84Builder.evalHeadLocalSdf(
                ox + dx * mid,
                oy + dy * mid,
                oz + dz * mid
            )
            if (d < 0f) lo = mid else hi = mid
        }
        return 0.5f * (lo + hi)
    }

    /**
     * Seamless silky crown & occipital base dome underneath the 198 locks.
     * Hugs the v84 skull SDF directly with soft natural crown loft, wraps continuously over the
     * upper temples behind the bangs/framing locks, and curves cleanly behind the ears.
     */
    fun buildV84ReferenceHairCapMesh(): DynamicGlMesh {
        val cols = 64
        val rows = 36
        val mesh = DynamicGlMesh(cols * rows, (cols - 1) * (rows - 1) * 6)
        val indices = ShortArray((cols - 1) * (rows - 1) * 6)
        var idxOut = 0
        for (r in 0 until rows - 1) {
            for (c in 0 until cols - 1) {
                val i0 = (r * cols + c).toShort()
                val i1 = (r * cols + c + 1).toShort()
                val i2 = ((r + 1) * cols + c).toShort()
                val i3 = ((r + 1) * cols + c + 1).toShort()
                indices[idxOut++] = i0; indices[idxOut++] = i2; indices[idxOut++] = i1
                indices[idxOut++] = i1; indices[idxOut++] = i2; indices[idxOut++] = i3
            }
        }
        mesh.setIndices(indices)

        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        val localGrid = Array(rows) { Array(cols) { FloatArray(3) } }
        val flowAttr = Array(rows) { FloatArray(cols) }
        val uAttr = Array(rows) { FloatArray(cols) }
        val aoAttr = Array(rows) { FloatArray(cols) }

        val ox = 0f
        val oy = 0.12f
        val oz = -0.03f

        for (r in 0 until rows) {
            val v = r.toFloat() / (rows - 1)
            for (c in 0 until cols) {
                val u01 = c.toFloat() / (cols - 1)
                val phi = u01 * 2f * PI.toFloat()
                val sinP = sin(phi)
                val cosP = cos(phi)

                // Continuous wrap across upper temples & sideburns so zero bald triangular scalp wedge or slit can appear!
                val templeWrap = smoothStep(0.22f, 0.78f, abs(sinP)) * smoothStep(-0.18f, 0.68f, cosP)
                val rearSweep = smoothStep(0.26f, -0.28f, cosP)
                val napeDeep = smoothStep(-0.12f, -0.78f, cosP)
                val earNotch = exp(-(((cosP + 0.06f) / 0.20f).let { it * it })) * smoothStep(0.62f, 0.96f, abs(sinP))
                val maxTheta = (0.335f + 0.165f * templeWrap + 0.225f * rearSweep + 0.175f * napeDeep - 0.025f * earNotch)
                    .coerceIn(0.32f, 0.74f) * PI.toFloat()
                val theta = (0.0015f + v * (maxTheta - 0.0015f)).coerceIn(0.0015f, 0.74f * PI.toFloat())
                val sinT = sin(theta)
                val cosT = cos(theta)

                val dx = sinT * sinP
                val dy = cosT
                val dz = sinT * cosP

                val anteriorMask = smoothStep(-0.12f, 0.42f, cosP)
                val edgeTuck = smoothStep(0.72f, 1.0f, v) * (0.016f + 0.026f * anteriorMask)
                val occiputPad = 0.028f * smoothStep(-0.08f, -0.68f, cosP) * smoothStep(0.14f, 0.70f, v)
                val sidePad = 0.026f * smoothStep(0.22f, 0.82f, abs(sinP)) * smoothStep(0.10f, 0.65f, v) * (1f - anteriorMask * 0.45f)
                val crownPad = 0.024f + occiputPad + sidePad

                val baseR = raycastV84SkullRadius(dx, dy, dz) + crownPad - edgeTuck
                localGrid[r][c][0] = ox + dx * baseR
                localGrid[r][c][1] = oy + dy * baseR
                localGrid[r][c][2] = oz + dz * baseR

                flowAttr[r][c] = v
                uAttr[r][c] = u01
                val crownLight = 0.89f - 0.14f * v
                val sideDepth = 1f - 0.07f * smoothStep(0.30f, 0.85f, abs(sinP)) * v
                aoAttr[r][c] = (crownLight * sideDepth).coerceIn(0.68f, 0.94f)
            }
        }

        for (r in 0 until rows) {
            val rPrev = max(0, r - 1)
            val rNext = min(rows - 1, r + 1)
            for (c in 0 until cols) {
                val cPrev = (c - 1 + cols) % cols
                val cNext = (c + 1) % cols
                val pL = localGrid[r][cPrev]; val pR = localGrid[r][cNext]
                val pU = localGrid[rPrev][c]; val pD = localGrid[rNext][c]
                val dvx = pD[0] - pU[0]; val dvy = pD[1] - pU[1]; val dvz = pD[2] - pU[2]
                val dux = pR[0] - pL[0]; val duy = pR[1] - pL[1]; val duz = pR[2] - pL[2]
                var nx = dvy * duz - dvz * duy
                var ny = dvz * dux - dvx * duz
                var nz = dvx * duy - dvy * duz
                val pt = localGrid[r][c]
                if (nx * (pt[0] - ox) + ny * (pt[1] - oy) + nz * (pt[2] - oz) < 0f) {
                    nx = -nx; ny = -ny; nz = -nz
                }
                if (r == 0) {
                    // Crown pole ring is (almost) a single point: use the radial direction so the apex has no pinhole or normal spike
                    nx = pt[0] - ox; ny = pt[1] - oy; nz = pt[2] - oz
                }
                val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                nx /= nLen; ny /= nLen; nz /= nLen

                val wPt = BlossomUpperBodyBuilder.v84HeadLocalToWorld(pt[0], pt[1], pt[2])
                val matZ = BlossomBodyBuilder.mattressSurfaceZ(wPt[1])
                if (wPt[2] < matZ + 0.028f) wPt[2] = matZ + 0.028f
                val wN = BlossomUpperBodyBuilder.headNormalToWorld(nx, ny, nz)

                val idx = (r * cols + c) * stride
                data[idx] = wPt[0]; data[idx + 1] = wPt[1]; data[idx + 2] = wPt[2]
                data[idx + 3] = wN[0]; data[idx + 4] = wN[1]; data[idx + 5] = wN[2]
                data[idx + 6] = flowAttr[r][c]
                data[idx + 7] = uAttr[r][c]
                data[idx + 8] = aoAttr[r][c]
                data[idx + 9] = 0.0f
            }
        }

        mesh.commitVertices()
        return mesh
    }

    /**
     * Builds 198 continuous root-to-tip shaggy bob & choppy feathered bang locks matching the
     * four-panel reference silhouette across front, 3/4, and side profile views.
     */
    fun buildV84ReferenceHairLocksMesh(): DynamicGlMesh {
        class LockSpec(
            val p0: FloatArray,
            val p1: FloatArray,
            val p2: FloatArray,
            val p3: FloatArray,
            val halfW: Float,
            val depthThick: Float,
            val skullClearance: Float,
            val waveAmp: Float,
            val wavePhase: Float,
            val isVolumetric: Boolean,
            val layerAo: Float,
            val seed: Float,
            val isBang: Boolean = false,
            val clearEar: Boolean = true
        )

        val locks = ArrayList<LockSpec>(204)
        val partX = 0.020f

        fun addLock(
            p0: FloatArray,
            p1: FloatArray,
            p2: FloatArray,
            p3: FloatArray,
            halfW: Float,
            depthThick: Float,
            skullClearance: Float,
            waveAmp: Float,
            wavePhase: Float,
            isVolumetric: Boolean,
            layerAo: Float,
            seed: Float,
            isBang: Boolean = false,
            clearEar: Boolean = true
        ) {
            locks.add(
                LockSpec(
                    p0 = p0, p1 = p1, p2 = p2, p3 = p3,
                    halfW = halfW, depthThick = depthThick,
                    skullClearance = skullClearance, waveAmp = waveAmp, wavePhase = wavePhase,
                    isVolumetric = isVolumetric, layerAo = layerAo, seed = seed,
                    isBang = isBang, clearEar = clearEar
                )
            )
        }

        // ---------------------------------------------------------------------
        // LAYER 1A (28 locks): Plush Silky Choppy Brow-Grazing Bangs
        // Fans continuously from temple to temple (x up to ±0.565) with natural rounded crown loft,
        // hugging the forehead SDF cleanly and ending in soft organic brow-grazing feathered locks
        // (y3 ~ 0.165..0.235 at center, sweeping smoothly down to 0.08..0.14 at outer temples!).
        // ---------------------------------------------------------------------
        for (i in 0 until 28) {
            val f = i.toFloat() / 27f
            val s = f * 2f - 1f
            val absS = abs(s)
            val jA = hash01(101 + i, 1.9f) - 0.5f
            val jB = hash01(101 + i, 5.7f) - 0.5f
            val jLen = hash01(101 + i, 9.3f) - 0.5f
            val seed = hash01(101 + i, 3.1f)

            val x0 = partX + s * 0.17f + jA * 0.014f
            val z0 = 0.12f + 0.13f * (1f - s * s) + jA * 0.014f
            val y0 = 0.935f - 0.045f * (x0 * x0 + z0 * z0) + jB * 0.008f

            // Soft natural rounded crown-to-forehead curve matching side-profile reference
            val x1 = s * 0.43f + jB * 0.016f
            val y1 = 0.72f - 0.048f * (s * s) + jA * 0.012f
            val z1 = 0.655f - 0.24f * (x1 * x1) + 0.028f

            val x2 = s * 0.515f + jA * 0.016f
            val y2 = 0.43f - 0.060f * smoothStep(0.48f, 1.0f, absS) + jB * 0.014f
            val z2 = 0.725f - 0.46f * (x2 * x2) + 0.020f

            // Organic scalloped choppy brow-grazing hem: softly shorter airy center wave
            // letting the brow arches peek subtly, curving seamlessly into outer temple locks!
            val centerArch = 0.036f * exp(-((s / 0.44f).let { it * it }))
            val choppyRipple = 0.024f * sin(i * 1.85f + 0.5f) + jLen * 0.040f
            val templeDrop = -0.095f * smoothStep(0.52f, 1.0f, absS)
            val sweepBias = if (absS < 0.34f) (if (s >= 0f) 0.014f else -0.010f) else 0f
            val x3 = s * 0.575f + sweepBias + jB * 0.016f
            val y3 = (0.168f + centerArch + choppyRipple + templeDrop).coerceIn(0.060f, 0.245f)
            val z3 = 0.715f - 0.56f * (x3 * x3) + 0.018f

            addLock(
                p0 = floatArrayOf(x0, y0, z0),
                p1 = floatArrayOf(x1, y1, z1),
                p2 = floatArrayOf(x2, y2, z2),
                p3 = floatArrayOf(x3, y3, z3),
                halfW = 0.064f + 0.010f * hash01(101 + i, 7.1f),
                depthThick = 0.019f + 0.004f * seed,
                skullClearance = 0.026f + 0.006f * (i % 2),
                waveAmp = 0.011f + 0.006f * seed,
                wavePhase = f * 4.2f + seed * 2.1f,
                isVolumetric = true,
                layerAo = 0.85f + 0.11f * (1f - 0.30f * absS),
                seed = seed,
                isBang = true,
                clearEar = false
            )
        }

        // ---------------------------------------------------------------------
        // LAYER 1B (14 locks): Delicate Piecey Choppy Bang Wisps (overlay)
        // Adds organic hand-cut feathery texture across the front fringe!
        // ---------------------------------------------------------------------
        for (i in 0 until 14) {
            val f = i.toFloat() / 13f
            val s = (f * 2f - 1f) * 0.90f
            val absS = abs(s)
            val jA = hash01(160 + i, 2.3f) - 0.5f
            val jB = hash01(160 + i, 6.1f) - 0.5f
            val seed = hash01(160 + i, 8.7f)

            val x0 = partX + s * 0.15f + jA * 0.014f
            val z0 = 0.14f + 0.12f * (1f - s * s)
            val y0 = 0.938f - 0.045f * (x0 * x0 + z0 * z0)

            val x1 = s * 0.39f + jB * 0.016f
            val y1 = 0.72f - 0.045f * (s * s)
            val z1 = 0.675f - 0.24f * (x1 * x1) + 0.028f

            val x2 = s * 0.49f + jA * 0.018f
            val y2 = 0.44f - 0.050f * absS + jB * 0.016f
            val z2 = 0.742f - 0.46f * (x2 * x2) + 0.024f

            val pieceLen = 0.034f * exp(-((s / 0.42f).let { it * it })) + jA * 0.040f - 0.068f * smoothStep(0.55f, 0.92f, absS)
            val x3 = s * 0.535f + (if (i % 2 == 0) 0.016f else -0.016f) + jB * 0.014f
            val y3 = (0.158f + pieceLen).coerceIn(0.080f, 0.245f)
            val z3 = 0.735f - 0.52f * (x3 * x3) + 0.022f

            addLock(
                p0 = floatArrayOf(x0, y0, z0),
                p1 = floatArrayOf(x1, y1, z1),
                p2 = floatArrayOf(x2, y2, z2),
                p3 = floatArrayOf(x3, y3, z3),
                halfW = 0.038f + 0.008f * seed,
                depthThick = 0.012f,
                skullClearance = 0.036f,
                waveAmp = 0.010f + 0.006f * seed,
                wavePhase = f * 5.0f + seed * 3.1f,
                isVolumetric = false,
                layerAo = 0.90f + 0.08f * seed,
                seed = seed,
                isBang = true,
                clearEar = false
            )
        }

        // ---------------------------------------------------------------------
        // LAYER 2 (22 locks, 11 per side): Seamless Temple-Bridge & Cheek-Framing Locks
        // Bridges directly from behind the outer bangs (z1 = 0.58) all the way back to the
        // pre-ear sideburn (z1 = 0.12), eliminating 100% of the temple skin notch even in full
        // side profile while framing the cheekbones & jaw cleanly in front of the ear!
        // ---------------------------------------------------------------------
        for (sideIdx in 0 until 2) {
            val side = if (sideIdx == 0) -1f else 1f
            for (k in 0 until 11) {
                val f = k.toFloat() / 10f // 0 = front upper-temple behind outer bangs -> 1 = pre-ear cheek lock
                val id = 220 + sideIdx * 24 + k
                val jA = hash01(id, 1.4f) - 0.5f
                val jB = hash01(id, 5.1f) - 0.5f
                val seed = hash01(id, 9.2f)

                val x0 = partX * 0.5f + side * (0.10f + 0.12f * f) + jA * 0.012f
                val z0 = 0.34f - 0.36f * f
                val y0 = 0.935f - 0.045f * (x0 * x0 + z0 * z0)

                // Overlap cleanly underneath outer bangs (z1=0.65) all the way back past the ear (z1=-0.03)
                // -> eliminates 100% of both the vertical forehead/temple slit AND pre-ear/post-ear gap!
                val x1 = side * (0.435f + 0.185f * sin(f * PI.toFloat() * 0.58f) + jA * 0.014f)
                val y1 = 0.66f - 0.12f * f + jB * 0.015f
                val z1 = 0.65f - 0.68f * f + jA * 0.014f

                // Hug outer temple/cheekbone sleekly, draping continuously down across cheek & pre-ear
                val x2 = side * (0.525f + 0.095f * f + jB * 0.014f)
                val y2 = 0.08f - 0.26f * f + jA * 0.016f
                val z2 = 0.54f - 0.66f * f + jB * 0.015f

                // Layered shaggy face-framing tips sweeping seamlessly into the side bob
                val x3 = side * (0.520f + 0.095f * f + jA * 0.018f)
                val y3 = -0.22f - 0.80f * f + jB * 0.036f
                val z3 = 0.44f - 0.56f * f + jA * 0.018f

                addLock(
                    p0 = floatArrayOf(x0, y0, z0),
                    p1 = floatArrayOf(x1, y1, z1),
                    p2 = floatArrayOf(x2, y2, z2),
                    p3 = floatArrayOf(x3, y3, z3),
                    halfW = 0.070f + 0.012f * seed,
                    depthThick = 0.019f + 0.004f * seed,
                    skullClearance = 0.025f + 0.008f * (k % 2),
                    waveAmp = 0.014f + 0.007f * seed,
                    wavePhase = f * 3.4f + seed * 2.1f,
                    isVolumetric = true,
                    layerAo = 0.83f + 0.11f * (k % 2),
                    seed = seed,
                    isBang = false,
                    clearEar = false
                )
            }
        }

        // ---------------------------------------------------------------------
        // LAYER 3 (56 locks, 28 per side): Plush Sleek Cheek-Hugging Layered Side Bob
        // Root high on the crown/parietal top, give soft rounded crown fullness, sweep smoothly
        // past the upper ear (gentle natural upper-ear peek in profile), hug close beside the jaw
        // & neck, and curve subtly inward into cohesive salon-feathered shoulder-length ends!
        // ---------------------------------------------------------------------
        for (sideIdx in 0 until 2) {
            val side = if (sideIdx == 0) -1f else 1f
            for (k in 0 until 28) {
                val isOuter = (k % 2 == 1)
                val pairIdx = k / 2 // 0..13 from just behind pre-ear back to posterolateral occiput
                val f = pairIdx.toFloat() / 13f
                val id = 300 + sideIdx * 40 + k
                val jA = hash01(id, 2.1f) - 0.5f
                val jB = hash01(id, 6.5f) - 0.5f
                val jLen = hash01(id, 8.3f) - 0.5f
                val seed = hash01(id, 4.7f)

                val layerPad = if (isOuter) 0.024f else 0.0f
                val x0 = partX * 0.4f + side * (0.05f + 0.14f * sin(f * PI.toFloat() * 0.85f)) + jA * 0.014f
                val z0 = 0.08f - 0.32f * f + jA * 0.015f
                val y0 = 0.935f - 0.045f * (x0 * x0 + z0 * z0) + jB * 0.008f

                // Smooth rounded crown-to-parietal loft overlapping Layer 2 cleanly (zero side-neck skin gap!)
                val earBehindZ = -0.05f - 0.56f * f
                val x1 = side * (0.630f + 0.055f * sin(f * PI.toFloat() * 0.72f) + layerPad + jA * 0.016f)
                val y1 = 0.65f - 0.11f * f + jB * 0.018f
                val z1 = earBehindZ + 0.14f * (1f - f) + jA * 0.018f

                // Sleek cheek/neck-hugging mid-shaft with soft natural fullness
                val latWidthMid = (0.655f + 0.045f * (1f - f) + layerPad) * (1f - 0.24f * f * f)
                val x2 = side * (latWidthMid + jB * 0.018f)
                val y2 = -0.18f - 0.08f * f + jA * 0.020f
                val z2 = earBehindZ + 0.04f * (1f - f) + jB * 0.020f

                // Cohesive softly inward-curved collarbone/shoulder-length bob hem!
                val latWidthTip = (0.620f + 0.048f * smoothStep(0.0f, 0.55f, 1f - f) + layerPad * 0.65f) * (1f - 0.26f * f * f)
                val x3 = side * (latWidthTip + jA * 0.020f)
                val layerShorten = if (isOuter) 0.095f * (0.35f + 0.65f * hash01(id, 3.3f)) else 0.0f
                val y3 = -0.97f - 0.09f * (1f - f * 0.5f) + layerShorten + jLen * 0.056f
                val z3 = earBehindZ + 0.16f * (1f - f) * (1f - f) + jB * 0.022f

                addLock(
                    p0 = floatArrayOf(x0, y0, z0),
                    p1 = floatArrayOf(x1, y1, z1),
                    p2 = floatArrayOf(x2, y2, z2),
                    p3 = floatArrayOf(x3, y3, z3),
                    halfW = (if (isOuter) 0.086f else 0.098f) + 0.010f * hash01(id, 7.9f),
                    depthThick = 0.022f + 0.005f * seed,
                    skullClearance = if (isOuter) 0.044f else 0.024f,
                    waveAmp = 0.020f + 0.009f * seed,
                    wavePhase = f * 3.8f + seed * 2.4f,
                    isVolumetric = true,
                    layerAo = (if (isOuter) 0.82f else 0.64f) + 0.12f * (1f - 0.30f * f),
                    seed = seed,
                    isBang = false,
                    clearEar = true
                )
            }
        }

        // ---------------------------------------------------------------------
        // LAYER 4 (62 locks): Lush Rounded Occipital & Shaggy Nape Bob
        // Creates the full, smooth rounded back-of-head silhouette in side profile, tapering
        // softly inward at the shoulder-length hem!
        // ---------------------------------------------------------------------
        for (i in 0 until 62) {
            val isOuter = (i % 2 == 1)
            val pairIdx = i / 2
            val f = pairIdx.toFloat() / 30f
            val az = (f * 2f - 1f) * 1.18f
            val sinA = sin(az)
            val cosA = cos(az)
            val id = 420 + i
            val jA = hash01(id, 1.8f) - 0.5f
            val jB = hash01(id, 6.2f) - 0.5f
            val jLen = hash01(id, 9.5f) - 0.5f
            val seed = hash01(id, 4.1f)

            val layerPad = if (isOuter) 0.028f else 0.0f

            val r0 = 0.15f + 0.04f * abs(sinA)
            val x0 = partX * 0.35f + sinA * r0 + jA * 0.014f
            val z0 = -0.14f - cosA * r0 + jA * 0.014f
            val y0 = 0.935f - 0.045f * (x0 * x0 + z0 * z0) + jB * 0.008f

            val r1 = 0.69f + 0.07f * cosA + layerPad
            val x1 = sinA * r1 * 0.88f + jA * 0.018f
            val y1 = 0.56f - 0.04f * cosA + jB * 0.018f
            val z1 = -0.06f - cosA * (r1 + 0.05f) + jA * 0.018f

            val r2 = 0.70f + 0.06f * cosA + layerPad
            val x2 = sinA * r2 * 0.87f + jB * 0.020f
            val y2 = -0.22f - 0.05f * cosA + jA * 0.020f
            val z2 = -0.06f - cosA * (r2 + 0.03f) + jB * 0.020f

            val r3 = 0.60f + 0.03f * cosA + layerPad * 0.65f
            val x3 = sinA * r3 * 0.88f + jA * 0.022f
            val layerShorten = if (isOuter) 0.10f * (0.35f + 0.65f * hash01(id, 3.7f)) else 0.0f
            val y3 = -0.97f - 0.07f * cosA + layerShorten + jLen * 0.060f
            val z3 = -0.07f - cosA * r3 + jB * 0.022f

            addLock(
                p0 = floatArrayOf(x0, y0, z0),
                p1 = floatArrayOf(x1, y1, z1),
                p2 = floatArrayOf(x2, y2, z2),
                p3 = floatArrayOf(x3, y3, z3),
                halfW = (if (isOuter) 0.080f else 0.092f) + 0.010f * hash01(id, 7.3f),
                depthThick = 0.023f + 0.005f * seed,
                skullClearance = if (isOuter) 0.046f else 0.026f,
                waveAmp = 0.018f + 0.008f * seed,
                wavePhase = az * 2.4f + seed * 1.8f,
                isVolumetric = true,
                layerAo = (if (isOuter) 0.80f else 0.60f) + 0.13f * (1f - 0.35f * cosA),
                seed = seed,
                isBang = false,
                clearEar = true
            )
        }

        // ---------------------------------------------------------------------
        // LAYER 5 (20 locks, 10 per side): Feathered Outer Silhouette Wisps
        // ---------------------------------------------------------------------
        for (i in 0 until 20) {
            val side = if (i < 10) -1f else 1f
            val k = i % 10
            val f = k.toFloat() / 9f
            val id = 600 + i
            val jA = hash01(id, 1.5f) - 0.5f
            val jB = hash01(id, 6.9f) - 0.5f
            val seed = hash01(id, 4.3f)

            val x0 = partX * 0.5f + side * (0.06f + 0.13f * f)
            val z0 = 0.20f - 0.42f * f
            val y0 = 0.932f - 0.045f * (x0 * x0 + z0 * z0) + jA * 0.010f

            val x1 = side * (0.66f + 0.050f * sin(f * PI.toFloat()) + jA * 0.020f)
            val y1 = 0.66f - 0.16f * f + jB * 0.020f
            val z1 = z0 - 0.04f - 0.10f * f

            val x2 = side * (0.69f + 0.045f * sin(f * PI.toFloat()) + jB * 0.022f)
            val y2 = -0.18f - 0.16f * f + jA * 0.026f
            val z2 = z1 - 0.04f

            val x3 = side * (0.64f + 0.055f * (1f - f * 0.4f) + jA * 0.028f)
            val y3 = -0.78f - 0.22f * f + jB * 0.040f
            val z3 = z2 + 0.04f * (1f - f)

            addLock(
                p0 = floatArrayOf(x0, y0, z0),
                p1 = floatArrayOf(x1, y1, z1),
                p2 = floatArrayOf(x2, y2, z2),
                p3 = floatArrayOf(x3, y3, z3),
                halfW = 0.038f + 0.008f * seed,
                depthThick = 0.011f,
                skullClearance = 0.052f,
                waveAmp = 0.020f + 0.009f * seed,
                wavePhase = f * 4.2f + seed * 2.5f,
                isVolumetric = false,
                layerAo = 0.88f + 0.10f * seed,
                seed = seed,
                isBang = false,
                clearEar = true
            )
        }

        // 198 locks * 7 * 16 = 22,176 vertices (safely under GL_UNSIGNED_SHORT 65,535!)
        val wispCols = 7
        val wispRows = 16
        val vertsPerLock = wispCols * wispRows
        val trisPerLock = (wispCols - 1) * (wispRows - 1) * 6

        val mesh = DynamicGlMesh(locks.size * vertsPerLock, locks.size * trisPerLock)
        val indices = ShortArray(locks.size * trisPerLock)
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        var idxOut = 0

        val centers = Array(wispRows) { FloatArray(3) }

        for ((lIdx, lock) in locks.withIndex()) {
            val baseVert = lIdx * vertsPerLock
            for (r in 0 until wispRows - 1) {
                for (c in 0 until wispCols - 1) {
                    val i0 = (baseVert + r * wispCols + c).toShort()
                    val i1 = (baseVert + r * wispCols + c + 1).toShort()
                    val i2 = (baseVert + (r + 1) * wispCols + c).toShort()
                    val i3 = (baseVert + (r + 1) * wispCols + c + 1).toShort()
                    indices[idxOut++] = i0; indices[idxOut++] = i1; indices[idxOut++] = i2
                    indices[idxOut++] = i1; indices[idxOut++] = i3; indices[idxOut++] = i2
                }
            }

            val p0 = lock.p0; val p1 = lock.p1; val p2 = lock.p2; val p3 = lock.p3
            for (r in 0 until wispRows) {
                val t = r.toFloat() / (wispRows - 1)
                val omt = 1f - t
                val omt2 = omt * omt
                val t2 = t * t
                val b0 = omt2 * omt
                val b1 = 3f * omt2 * t
                val b2 = 3f * omt * t2
                val b3 = t2 * t
                centers[r][0] = b0 * p0[0] + b1 * p1[0] + b2 * p2[0] + b3 * p3[0]
                centers[r][1] = b0 * p0[1] + b1 * p1[1] + b2 * p2[1] + b3 * p3[1]
                centers[r][2] = b0 * p0[2] + b1 * p1[2] + b2 * p2[2] + b3 * p3[2]
                val rootEase = 0.72f + 0.28f * smoothStep(0.0f, 0.18f, t)
                enforceV84HeadClearance(centers[r], lock.skullClearance * rootEase, lock.clearEar)
            }

            val wavePhase = lock.wavePhase
            val encodedSeed = (if (lock.isVolumetric) 1.0f else 0.0f) + lock.seed.coerceIn(0.02f, 0.96f)

            for (r in 0 until wispRows) {
                val t = r.toFloat() / (wispRows - 1)
                val rPrev = max(0, r - 1)
                val rNext = min(wispRows - 1, r + 1)
                val cx = centers[r][0]; val cy = centers[r][1]; val cz = centers[r][2]
                var tx = centers[rNext][0] - centers[rPrev][0]
                var ty = centers[rNext][1] - centers[rPrev][1]
                var tz = centers[rNext][2] - centers[rPrev][2]
                val tLen = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-5f)
                tx /= tLen; ty /= tLen; tz /= tLen

                val drapeW = smoothStep(-0.15f, -0.85f, cy)
                val cylLen = sqrt(cx * cx + cz * cz).coerceAtLeast(1e-4f)
                var ox = cx * (1f - drapeW) + (cx / cylLen) * drapeW
                var oy = (cy - 0.06f) * (1f - drapeW)
                var oz = cz * (1f - drapeW) + (cz / cylLen) * drapeW
                val oDotT = ox * tx + oy * ty + oz * tz
                ox -= tx * oDotT; oy -= ty * oDotT; oz -= tz * oDotT
                val oLen = sqrt(ox * ox + oy * oy + oz * oz).coerceAtLeast(1e-5f)
                ox /= oLen; oy /= oLen; oz /= oLen

                var bx = ty * oz - tz * oy
                var by = tz * ox - tx * oz
                var bz = tx * oy - ty * ox
                val bLen = sqrt(bx * bx + by * by + bz * bz).coerceAtLeast(1e-5f)
                bx /= bLen; by /= bLen; bz /= bLen

                val waveEnv = smoothStep(0.18f, 0.54f, t) * (1f - 0.14f * smoothStep(0.88f, 1.0f, t))
                val waveOff = sin(t * 5.2f + wavePhase) * lock.waveAmp * waveEnv
                val depthWave = cos(t * 4.8f + wavePhase * 1.1f) * (lock.waveAmp * 0.42f) * waveEnv

                // Silky salon-feathered body holding full width down to lower mid-lengths, then softly tapering
                val tipTaper = if (lock.isBang) {
                    (0.78f + 0.28f * smoothStep(0.0f, 0.20f, t)) * (1f - 0.70f * t.pow(2.10f))
                } else {
                    (0.76f + 0.30f * smoothStep(0.0f, 0.20f, t)) * (1f - 0.50f * t.pow(2.20f))
                }
                val curHalfW = lock.halfW * tipTaper
                val curThick = lock.depthThick * (0.48f + 0.52f * sin(t * PI.toFloat()).coerceAtLeast(0f)) * (1f - 0.45f * t)

                for (c in 0 until wispCols) {
                    val u01 = c.toFloat() / (wispCols - 1)
                    val s = u01 * 2f - 1f
                    val archCrown = (1f - s * s).coerceAtLeast(0f)
                    val domeArch = sqrt(archCrown.coerceAtLeast(0.0001f))
                    val crossOff = s * curHalfW + waveOff
                    val outOff = curThick * (domeArch - 0.26f) + depthWave

                    val vx = cx + bx * crossOff + ox * outOff
                    val vy = cy + by * crossOff + oy * outOff
                    val vz = cz + bz * crossOff + oz * outOff

                    val bSlope = s * 0.34f
                    var nx = ox + bx * bSlope
                    var ny = oy + by * bSlope
                    var nz = oz + bz * bSlope
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                    nx /= nLen; ny /= nLen; nz /= nLen

                    val wPt = BlossomUpperBodyBuilder.v84HeadLocalToWorld(vx, vy, vz)
                    val matZ = BlossomBodyBuilder.mattressSurfaceZ(wPt[1])
                    if (wPt[2] < matZ + 0.030f) {
                        wPt[2] = matZ + 0.030f
                    }
                    val wN = BlossomUpperBodyBuilder.headNormalToWorld(nx, ny, nz)

                    val rootSoft = 0.78f + 0.22f * smoothStep(0.0f, 0.24f, t)
                    val edgeShade = 0.86f + 0.14f * archCrown
                    val ao = (lock.layerAo * rootSoft * edgeShade).coerceIn(0.42f, 1.0f)

                    val vIdx = (baseVert + r * wispCols + c) * stride
                    data[vIdx] = wPt[0]; data[vIdx + 1] = wPt[1]; data[vIdx + 2] = wPt[2]
                    data[vIdx + 3] = wN[0]; data[vIdx + 4] = wN[1]; data[vIdx + 5] = wN[2]
                    data[vIdx + 6] = t
                    data[vIdx + 7] = u01
                    data[vIdx + 8] = ao
                    data[vIdx + 9] = encodedSeed
                }
            }
        }

        mesh.setIndices(indices)
        mesh.commitVertices()
        return mesh
    }
}
