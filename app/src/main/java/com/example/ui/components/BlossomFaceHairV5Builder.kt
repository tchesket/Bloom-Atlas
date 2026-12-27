package com.example.ui.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v78.0 Plush Rounded Collarbone Bob & Full Convex Brow-Grazing Bangs + Flush V5 3D Eyelid
 * Waterline + Golden-Ratio 3D Mouth Interior (100% procedural — zero imported meshes/textures).
 *
 * Calibrated directly to Blossom's front portrait and true side profile:
 * 1. Seamless silky crown dome tucked strictly HIGH behind bangs & temples (zero black band).
 * 2. 204 continuous root-to-tip layered locks (22,848 verts):
 *    - 52 dense two-tier convex brow-grazing bangs arching smoothly forward off the crown down to
 *      eyebrow level (`ly ~ +0.155..+0.195` visible dense fringe) with seamless temple wrap.
 *    - 80 wide, voluminous cheek/jaw/collarbone bob layers leaving the crown HORIZONTALLY for a
 *      plush rounded halo silhouette (zero conehead!) with soft coherent S-waves & salon-feathered ends.
 *    - 52 full rounded occipital/nape bob locks matching the lush side-profile silhouette.
 *    - 20 delicate outer silhouette & cheekbone wispy strands.
 * 3. Flush V5 3D eyelid waterline collar locked to [BlossomPortraitHeadV5Builder]'s 1-eye-width
 *    almond eyes — clean upper lash tightline when open, tucked cleanly beneath closed lid on blink.
 * 4. Calibrated 3D dental arches, tongue, and oral vault aligned to `V5_LIP_PART_CENTER_Y = -0.392f`.
 */
internal object BlossomFaceHairV5Builder {

    const val V5_JAW_PIVOT_Y = -0.12f
    const val V5_JAW_PIVOT_Z = 0.06f
    const val V5_JAW_OPEN_MAX_RAD = 0.19f

    const val V5_LID_RIM_COLS = 34
    const val V5_LID_RIM_ROWS = 6

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun hash01(seed: Int, salt: Float): Float {
        val s = sin(seed * 127.1f + salt * 311.7f) * 43758.5453f
        return s - kotlin.math.floor(s)
    }

    private fun skullShellRadiusLocal(dx: Float, dy: Float, dz: Float): Float =
        BlossomPortraitHeadV5Builder.skullShellRadiusLocal(dx, dy, dz)

    private fun enforceSkullClearance(pt: FloatArray, clearance: Float) {
        val x = pt[0]
        val y = pt[1]
        val z = pt[2]
        val craniumW = smoothStep(-0.54f, -0.06f, y)
        if (craniumW <= 1e-4f) return
        val len = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-4f)
        val dx = x / len
        val dy = y / len
        val dz = z / len
        val minR = skullShellRadiusLocal(dx, dy, dz) + clearance
        if (len < minR) {
            val targetR = len + (minR - len) * craniumW
            val scale = targetR / len
            pt[0] = x * scale
            pt[1] = y * scale
            pt[2] = z * scale
        }
    }

    /**
     * Seamless silky crown & occipital base dome underneath the 204 locks.
     * Strictly high behind bangs/temples (`ly >= 0.36` in anterior hemisphere) and tucked inside
     * the skull along the anterior border so ZERO hard cap edge or black temple band can ever show.
     */
    fun buildV5NaturalHairCapMesh(): DynamicGlMesh {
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

        for (r in 0 until rows) {
            val v = r.toFloat() / (rows - 1)
            for (c in 0 until cols) {
                val u01 = c.toFloat() / (cols - 1)
                val phi = u01 * 2f * PI.toFloat()
                val sinP = sin(phi)
                val cosP = cos(phi)

                val rearSweep = smoothStep(0.14f, -0.42f, cosP)
                val napeDeep = smoothStep(-0.18f, -0.82f, cosP)
                val maxTheta = (0.285f + 0.255f * rearSweep + 0.195f * napeDeep)
                    .coerceIn(0.28f, 0.74f) * PI.toFloat()
                val theta = (0.014f + v * (maxTheta - 0.014f)).coerceIn(0.014f, 0.76f * PI.toFloat())
                val sinT = sin(theta)
                val cosT = cos(theta)

                val dx = sinT * sinP
                val dy = cosT
                val dz = sinT * cosP

                val anteriorMask = smoothStep(-0.18f, 0.35f, cosP)
                val edgeTuck = smoothStep(0.68f, 1.0f, v) * (0.014f + 0.024f * anteriorMask)
                // Slight lateral/crown fullness so crown dome looks plush and rounded, never pointy!
                val sidePlush = 0.022f * smoothStep(0.25f, 0.85f, abs(sinP)) * smoothStep(0.15f, 0.65f, v) * (1f - anteriorMask * 0.7f)
                val crownPad = 0.016f + 0.018f * (1f - anteriorMask) * smoothStep(0.10f, 0.65f, v) + sidePlush
                val baseR = skullShellRadiusLocal(dx, dy, dz) + crownPad - edgeTuck
                val lx = dx * baseR
                val ly = dy * baseR
                val lz = dz * baseR

                localGrid[r][c][0] = lx
                localGrid[r][c][1] = ly
                localGrid[r][c][2] = lz

                flowAttr[r][c] = v
                uAttr[r][c] = u01
                val crownLight = 0.88f - 0.14f * v
                val sideDepth = 1f - 0.08f * smoothStep(0.30f, 0.85f, abs(sinP)) * v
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
                var nz = dvx * duy - dvy * dux
                val pt = localGrid[r][c]
                if (nx * pt[0] + ny * pt[1] + nz * pt[2] < 0f) {
                    nx = -nx; ny = -ny; nz = -nz
                }
                val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                nx /= nLen; ny /= nLen; nz /= nLen

                val wPt = BlossomUpperBodyBuilder.headLocalToWorld(pt[0], pt[1], pt[2])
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
     * Builds 204 plush, softly waved collarbone-length bob locks + full convex brow-grazing bangs
     * matching BOTH the front portrait and side profile references (broad rounded crown halo, full
     * brow-level fringe, soft S-wave body, lush rounded occiput, and soft salon-feathered ends).
     */
    fun buildV5NaturalHairLocksMesh(): DynamicGlMesh {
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
            val isBang: Boolean = false
        )

        val locks = ArrayList<LockSpec>(210)
        val partX = 0.018f // soft central-ish crown apex matching both reference portraits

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
            isBang: Boolean = false
        ) {
            locks.add(
                LockSpec(
                    p0 = p0, p1 = p1, p2 = p2, p3 = p3,
                    halfW = halfW, depthThick = depthThick,
                    skullClearance = skullClearance, waveAmp = waveAmp, wavePhase = wavePhase,
                    isVolumetric = isVolumetric, layerAo = layerAo, seed = seed,
                    isBang = isBang
                )
            )
        }

        // ---------------------------------------------------------------------
        // LAYER 1A (28 locks): Dense Full Convex Brow-Grazing Bang Curtain
        // Arches smoothly FORWARD over the convex forehead (side profile!) and extends right down
        // to ly = +0.125..+0.155 so the dense visible silky fringe grazes the top of the eyebrows!
        // ---------------------------------------------------------------------
        for (i in 0 until 28) {
            val f = i.toFloat() / 27f // 0 = left temple -> 0.5 = center forehead -> 1 = right temple
            val s = f * 2f - 1f
            val jA = hash01(110 + i, 1.7f) - 0.5f
            val jB = hash01(110 + i, 5.3f) - 0.5f
            val seed = hash01(110 + i, 8.9f)

            val x0 = partX + s * 0.18f + jA * 0.018f
            val y0 = 0.945f - 0.035f * (s * s) + jB * 0.012f
            val z0 = 0.14f + 0.14f * (1f - s * s) + jA * 0.018f

            // High convex forehead puff matching side-profile reference!
            val x1 = s * 0.42f + jB * 0.020f
            val y1 = 0.72f - 0.055f * (s * s) + jA * 0.016f
            val z1 = 0.72f - 0.22f * (x1 * x1) + 0.042f

            val x2 = s * 0.52f + jA * 0.018f
            val y2 = 0.40f - 0.075f * smoothStep(0.55f, 1.0f, abs(s)) + jB * 0.018f
            val z2 = 0.785f - 0.38f * (x2 * x2) + 0.025f

            // Full eyebrow-grazing fringe: visible dense edge at ly ~ 0.165..0.195, wispy tips to 0.125..0.155,
            // seamlessly sweeping longer down the outer temples (|s| > 0.68) into the cheek bob!
            val templeDrop = smoothStep(0.66f, 1.0f, abs(s)) * 0.36f
            val subtleArch = exp(-((s / 0.55f).let { it * it })) * 0.014f
            val stagger = ((i % 3) - 1) * 0.012f
            val x3 = s * 0.55f + jB * 0.020f
            val y3 = 0.132f + subtleArch + stagger - templeDrop + jA * 0.014f
            val z3 = (0.755f - 0.48f * (x3 * x3)).coerceAtLeast(0.28f) + 0.022f

            addLock(
                p0 = floatArrayOf(x0, y0, z0),
                p1 = floatArrayOf(x1, y1, z1),
                p2 = floatArrayOf(x2, y2, z2),
                p3 = floatArrayOf(x3, y3, z3),
                halfW = 0.064f + 0.012f * seed,
                depthThick = 0.017f,
                skullClearance = 0.026f,
                waveAmp = 0.0045f + 0.0025f * seed,
                wavePhase = s * 1.4f + seed * 1.8f,
                isVolumetric = true,
                layerAo = 0.80f + 0.12f * hash01(110 + i, 6.1f),
                seed = seed,
                isBang = true
            )
        }

        // ---------------------------------------------------------------------
        // LAYER 1B (24 locks): Soft Feathered Outer Brow-Grazing Bang Strands
        // Overlays delicate fine wispy strands with sunlit crown luster over Layer 1A!
        // ---------------------------------------------------------------------
        for (i in 0 until 24) {
            val f = (i.toFloat() + 0.5f) / 24f
            val s = f * 2f - 1f
            val jA = hash01(160 + i, 2.3f) - 0.5f
            val jB = hash01(160 + i, 7.7f) - 0.5f
            val seed = hash01(160 + i, 4.1f)

            val x0 = partX + s * 0.20f + jA * 0.020f
            val y0 = 0.955f - 0.032f * (s * s) + jB * 0.014f
            val z0 = 0.16f + 0.14f * (1f - s * s)

            val x1 = s * 0.44f + jB * 0.022f
            val y1 = 0.72f - 0.058f * (s * s) + jA * 0.018f
            val z1 = 0.745f - 0.22f * (x1 * x1) + 0.048f

            val x2 = s * 0.54f + jA * 0.020f
            val y2 = 0.39f - 0.085f * smoothStep(0.52f, 1.0f, abs(s)) + jB * 0.018f
            val z2 = 0.805f - 0.38f * (x2 * x2) + 0.030f

            val templeDrop = smoothStep(0.64f, 1.0f, abs(s)) * 0.46f
            val stagger = ((i % 4) - 1.5f) * 0.015f
            val x3 = s * 0.57f + jB * 0.022f
            val y3 = 0.118f + stagger - templeDrop + jA * 0.016f
            val z3 = (0.770f - 0.46f * (x3 * x3)).coerceAtLeast(0.30f) + 0.028f

            addLock(
                p0 = floatArrayOf(x0, y0, z0),
                p1 = floatArrayOf(x1, y1, z1),
                p2 = floatArrayOf(x2, y2, z2),
                p3 = floatArrayOf(x3, y3, z3),
                halfW = 0.042f + 0.010f * seed,
                depthThick = 0.013f,
                skullClearance = 0.038f + 0.008f * (i % 2),
                waveAmp = 0.0060f + 0.003f * seed,
                wavePhase = s * 1.8f + seed * 2.2f,
                isVolumetric = false,
                layerAo = 0.88f + 0.11f * hash01(160 + i, 9.2f),
                seed = seed,
                isBang = true
            )
        }

        // ---------------------------------------------------------------------
        // LAYER 2 (44 locks): Wide Plush Crown-to-Collarbone Silky Wavy Bob Canopy
        // CRITICAL: p1 leaves crown HIGH & WIDE (y1=0.80..0.88, x1=0.68..0.78) so the top of the
        // head forms a lush rounded salon halo (ZERO conehead!), billowing softly to x2=0.84..0.92
        // around the cheeks/jaw with coherent organic S-waves down to a full collarbone bob!
        // ---------------------------------------------------------------------
        for (i in 0 until 44) {
            val side = if (i < 22) -1f else 1f
            val k = i % 22
            val f = k.toFloat() / 21f // 0 = front temple face-frame -> 0.5 = mid crown -> 1 = rear parietal
            val jA = hash01(220 + i, 2.3f) - 0.5f
            val jB = hash01(220 + i, 7.1f) - 0.5f
            val seed = hash01(220 + i, 4.4f)

            val zRoot = 0.34f - f * 0.84f + jA * 0.022f
            val x0 = partX * (1f - f * 0.8f) + side * (0.025f + 0.035f * f) + jB * 0.016f
            val y0 = 0.945f + 0.040f * sin(f * PI.toFloat()) - 0.12f * f * f + jA * 0.015f

            // HIGH & WIDE rounded crown dome -> lush rounded salon halo matching reference portrait (ZERO conehead!)
            val crownSpread = 0.775f + 0.135f * sin(f * PI.toFloat())
            val x1 = side * (crownSpread + jA * 0.028f)
            val y1 = 0.88f - 0.14f * f + jB * 0.026f
            val z1 = zRoot + 0.11f * (1f - f) - 0.11f * f

            // Lush wide cheek/jaw bob volume (x2 ~ 0.86..0.95 matching front portrait halo!)
            val x2 = side * (0.865f + 0.085f * sin(f * PI.toFloat()) - 0.055f * smoothStep(0.75f, 1.0f, f) + jB * 0.032f)
            val y2 = 0.02f - 0.18f * f + jA * 0.036f
            val z2 = zRoot + 0.09f * (1f - f) - 0.12f * f

            // Full softly waved collarbone-length bob hem (natural gentle inward curve + soft movement)
            val frontCurve = 1f - smoothStep(0.0f, 0.55f, f)
            val stagger = ((k % 3) - 1) * 0.058f
            val tipWave = if (k % 3 == 0) 0.042f else -0.048f
            val x3 = side * (0.725f + 0.125f * f + tipWave * frontCurve + jA * 0.038f)
            val y3 = -0.92f - 0.22f * f + stagger + jB * 0.045f
            val z3 = zRoot + 0.14f * frontCurve - 0.11f * f

            // Coherent wave phase along f so adjacent locks ripple together in lush silky waves!
            val coherentWavePhase = f * 3.8f + (if (side > 0f) 0.6f else 2.2f) + seed * 1.1f

            addLock(
                p0 = floatArrayOf(x0, y0, zRoot),
                p1 = floatArrayOf(x1, y1, z1),
                p2 = floatArrayOf(x2, y2, z2),
                p3 = floatArrayOf(x3, y3, z3),
                halfW = 0.078f + 0.014f * hash01(220 + i, 6.4f),
                depthThick = 0.022f + 0.005f * seed,
                skullClearance = 0.046f + 0.016f * (k % 2),
                waveAmp = 0.032f + 0.012f * seed,
                wavePhase = coherentWavePhase,
                isVolumetric = true,
                layerAo = 0.84f + 0.14f * hash01(220 + i, 9.1f),
                seed = seed
            )
        }

        // ---------------------------------------------------------------------
        // LAYER 3 (36 locks): Rich Inner Cheek/Jaw/Neck Depth Curtain
        // Hugs snugly inside Layer 2 with deeper shadow AO (0.52..0.68) so the bob has genuine
        // multi-layer studio depth and ZERO see-through gaps beside the cheeks or neck!
        // ---------------------------------------------------------------------
        for (i in 0 until 36) {
            val side = if (i < 18) -1f else 1f
            val k = i % 18
            val f = k.toFloat() / 17f
            val jA = hash01(320 + i, 1.9f) - 0.5f
            val jB = hash01(320 + i, 6.6f) - 0.5f
            val seed = hash01(320 + i, 3.8f)

            val zRoot = 0.34f - f * 0.74f + jA * 0.022f
            val x0 = partX * (1f - f * 0.8f) + side * (0.045f + 0.055f * f) + jB * 0.020f
            val y0 = 0.91f - 0.12f * f + jA * 0.018f

            val x1 = side * (0.685f + 0.105f * sin(f * PI.toFloat()) + jA * 0.026f)
            val y1 = 0.76f - 0.15f * f + jB * 0.028f
            val z1 = zRoot + 0.12f * (1f - f) - 0.10f * f

            val x2 = side * (0.745f + 0.085f * sin(f * PI.toFloat()) + jB * 0.030f)
            val y2 = -0.04f - 0.20f * f + jA * 0.036f
            val z2 = zRoot + 0.11f * (1f - f) - 0.10f * f

            val frontTaper = 1f - smoothStep(0.0f, 0.48f, f)
            val x3 = side * (0.575f + 0.195f * f + jA * 0.036f)
            val y3 = -0.84f - 0.28f * f + ((k % 3) - 1) * 0.055f + jB * 0.045f
            val z3 = zRoot + 0.16f * frontTaper - 0.10f * f

            val coherentWavePhase = f * 3.4f + (if (side > 0f) 1.1f else 2.8f) + seed * 1.2f

            addLock(
                p0 = floatArrayOf(x0, y0, zRoot),
                p1 = floatArrayOf(x1, y1, z1),
                p2 = floatArrayOf(x2, y2, z2),
                p3 = floatArrayOf(x3, y3, z3),
                halfW = 0.072f + 0.014f * hash01(320 + i, 4.7f),
                depthThick = 0.020f + 0.005f * seed,
                skullClearance = 0.022f + 0.010f * (k % 2),
                waveAmp = 0.022f + 0.010f * seed,
                wavePhase = coherentWavePhase,
                isVolumetric = true,
                layerAo = 0.56f + 0.14f * hash01(320 + i, 8.2f),
                seed = seed
            )
        }

        // ---------------------------------------------------------------------
        // LAYER 4 (52 locks): Lush 180-Degree Rounded Occipital & Nape Bob Curtain
        // Matches the full, rounded, silky back-of-head volume in the side-profile reference!
        // ---------------------------------------------------------------------
        for (i in 0 until 52) {
            val f = i.toFloat() / 51f
            val az = (-0.54f + f * 1.08f) * PI.toFloat()
            val sinA = sin(az)
            val cosA = cos(az)
            val isOuter = (i % 2 == 0)
            val jA = hash01(420 + i, 2.8f) - 0.5f
            val jB = hash01(420 + i, 7.5f) - 0.5f
            val seed = hash01(420 + i, 5.1f)

            val x0 = sinA * 0.16f + jA * 0.022f
            val y0 = 0.915f - 0.06f * cosA + jB * 0.018f
            val z0 = -0.10f - 0.22f * cosA + jA * 0.022f

            // High rounded occipital arch matching grok_1796511692606 side silhouette!
            val radBoost = if (isOuter) 1.08f else 0.98f
            val x1 = sinA * 0.74f * radBoost + jB * 0.026f
            val y1 = 0.64f - 0.08f * cosA + jA * 0.030f
            val z1 = (-0.34f - 0.52f * cosA) * radBoost + jB * 0.026f

            val x2 = sinA * 0.84f * radBoost + jA * 0.032f
            val y2 = -0.14f - 0.16f * cosA + jB * 0.038f
            val z2 = (-0.38f - 0.52f * cosA) * radBoost + jA * 0.032f

            val x3 = sinA * (0.76f + 0.08f * (1f - cosA)) + jB * 0.038f
            val y3 = -0.96f - 0.20f * cosA + ((i % 3) - 1) * 0.055f + jA * 0.045f
            val z3 = -0.34f - 0.42f * cosA

            addLock(
                p0 = floatArrayOf(x0, y0, z0),
                p1 = floatArrayOf(x1, y1, z1),
                p2 = floatArrayOf(x2, y2, z2),
                p3 = floatArrayOf(x3, y3, z3),
                halfW = 0.076f + 0.014f * hash01(420 + i, 3.3f),
                depthThick = 0.021f + 0.005f * seed,
                skullClearance = if (isOuter) 0.044f else 0.022f,
                waveAmp = 0.024f + 0.009f * seed,
                wavePhase = az * 2.2f + seed * 1.4f,
                isVolumetric = true,
                layerAo = (if (isOuter) 0.80f else 0.60f) + 0.13f * (1f - 0.35f * cosA),
                seed = seed
            )
        }

        // ---------------------------------------------------------------------
        // LAYER 5 (20 locks): Soft Silhouette & Face-Framing Airy Wispy Locks
        // Adds graceful soft loose strands catching rim light along the outer bob silhouette!
        // ---------------------------------------------------------------------
        for (i in 0 until 20) {
            val side = if (i < 10) -1f else 1f
            val k = i % 10
            val f = k.toFloat() / 9f
            val jA = hash01(620 + i, 1.5f) - 0.5f
            val jB = hash01(620 + i, 6.9f) - 0.5f
            val seed = hash01(620 + i, 4.3f)

            val x0 = partX * 0.5f + side * (0.06f + 0.16f * f)
            val y0 = 0.93f - 0.10f * f + jA * 0.020f
            val z0 = 0.30f - 0.44f * f

            val x1 = side * (0.74f + 0.12f * sin(f * PI.toFloat()) + jA * 0.032f)
            val y1 = 0.74f - 0.22f * f + jB * 0.032f
            val z1 = z0 + 0.10f - 0.10f * f

            val x2 = side * (0.90f + 0.08f * sin(f * PI.toFloat()) + jB * 0.035f)
            val y2 = -0.14f - 0.24f * f + jA * 0.040f
            val z2 = z0 + 0.06f - 0.10f * f

            val x3 = side * (0.76f + 0.16f * f + jA * 0.048f)
            val y3 = -0.88f - 0.26f * f + jB * 0.052f
            val z3 = z0 + 0.05f - 0.10f * f

            addLock(
                p0 = floatArrayOf(x0, y0, z0),
                p1 = floatArrayOf(x1, y1, z1),
                p2 = floatArrayOf(x2, y2, z2),
                p3 = floatArrayOf(x3, y3, z3),
                halfW = 0.036f + 0.010f * seed,
                depthThick = 0.010f,
                skullClearance = 0.056f,
                waveAmp = 0.032f + 0.012f * seed,
                wavePhase = f * 4.2f + seed * 2.5f,
                isVolumetric = false,
                layerAo = 0.88f + 0.11f * seed,
                seed = seed
            )
        }

        // 204 locks * 7 * 16 = 22,848 vertices (safely under GL_UNSIGNED_SHORT 65,535!)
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
                val rootEase = 0.45f + 0.55f * smoothStep(0.0f, 0.18f, t)
                enforceSkullClearance(centers[r], lock.skullClearance * rootEase)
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

                // True radial outward framing around head/neck cylinder so side & back locks wrap
                // smoothly like real 3D curved hair sheets from front, 3/4, AND full side views!
                val drapeW = smoothStep(-0.15f, -0.85f, cy)
                val cylLen = sqrt(cx * cx + cz * cz).coerceAtLeast(1e-4f)
                var ox = cx * (1f - drapeW) + (cx / cylLen) * drapeW
                var oy = (cy - 0.04f) * (1f - drapeW)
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

                // Smooth coherent organic S-waves (soft salon bounce, NOT stiff flat broom!)
                val waveEnv = smoothStep(0.18f, 0.52f, t) * (1f - 0.16f * smoothStep(0.88f, 1.0f, t))
                val waveOff = sin(t * 5.4f + wavePhase) * lock.waveAmp * waveEnv
                val depthWave = cos(t * 5.0f + wavePhase * 1.1f) * (lock.waveAmp * 0.45f) * waveEnv

                // Plush salon-cut width staying full down to lower mid-lengths before softly tapering
                // at the ends (eliminates spiky shredded broom needles!)
                val tipTaper = if (lock.isBang) {
                    (0.76f + 0.30f * smoothStep(0.0f, 0.22f, t)) * (1f - 0.56f * t.pow(2.40f))
                } else {
                    (0.74f + 0.32f * smoothStep(0.0f, 0.20f, t)) * (1f - 0.52f * t.pow(2.10f))
                }
                val curHalfW = lock.halfW * tipTaper
                val curThick = lock.depthThick * (0.48f + 0.52f * sin(t * PI.toFloat()).coerceAtLeast(0f)) * (1f - 0.45f * t)

                for (c in 0 until wispCols) {
                    val u01 = c.toFloat() / (wispCols - 1)
                    val s = u01 * 2f - 1f
                    val archCrown = (1f - s * s).coerceAtLeast(0f)
                    val domeArch = sqrt(archCrown.coerceAtLeast(0.0001f))
                    val crossOff = s * curHalfW + waveOff
                    val outOff = curThick * (domeArch - 0.28f) + depthWave

                    val vx = cx + bx * crossOff + ox * outOff
                    val vy = cy + by * crossOff + oy * outOff
                    val vz = cz + bz * crossOff + oz * outOff

                    val bSlope = s * 0.34f
                    var nx = ox + bx * bSlope
                    var ny = oy + by * bSlope
                    var nz = oz + bz * bSlope
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                    nx /= nLen; ny /= nLen; nz /= nLen

                    val wPt = BlossomUpperBodyBuilder.headLocalToWorld(vx, vy, vz)
                    val matZ = BlossomBodyBuilder.mattressSurfaceZ(wPt[1])
                    if (wPt[2] < matZ + 0.030f) {
                        wPt[2] = matZ + 0.030f
                    }
                    val wN = BlossomUpperBodyBuilder.headNormalToWorld(nx, ny, nz)

                    // Rich dimensional depth AO: inner layers darker, outer halo luminous!
                    val rootSoft = 0.78f + 0.22f * smoothStep(0.0f, 0.26f, t)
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

    // =========================================================================
    // 2. SEAMLESS FLUSH V5 3D EYELID WATERLINE COLLAR (ZERO CLOSED-EYE DOUBLE LINE!)
    // =========================================================================

    private fun evaluateV5EyelidRimPointLocal(
        side: Float,
        isUpper: Boolean,
        eyeU: Float,
        v: Float,
        closedPose: Boolean
    ): FloatArray {
        val eyeCx = side * BlossomPortraitHeadV5Builder.V5_EYE_CENTER_X
        val eyeCy = BlossomPortraitHeadV5Builder.V5_EYE_CENTER_Y
        val eyeCz = BlossomPortraitHeadV5Builder.V5_EYE_CENTER_Z
        val eyeR = BlossomPortraitHeadV5Builder.V5_EYE_RADIUS
        val eyeHalfW = BlossomPortraitHeadV5Builder.V5_EYE_HALF_W

        val u = eyeU.coerceIn(-0.96f, 0.96f)
        val upperY = BlossomPortraitHeadV5Builder.evaluateUpperLidY(u)
        val lowerY = BlossomPortraitHeadV5Builder.evaluateLowerLidY(u)
        val seamY = lowerY + 0.002f

        val lx = side * (BlossomPortraitHeadV5Builder.V5_EYE_CENTER_X + u * eyeHalfW)
        val edgeY = if (isUpper) {
            if (closedPose) seamY else upperY
        } else {
            lowerY
        }

        val dirY = if (isUpper) 1f else -1f
        val rimThick = if (isUpper) 0.0092f else 0.0068f
        val endTaper = smoothStep(0.96f, 0.52f, abs(u))
        val ly = edgeY + dirY * v * rimThick * (0.40f + 0.60f * endTaper)

        val dx = lx - eyeCx
        val dy = ly - eyeCy
        val r2 = dx * dx + dy * dy
        // When open: crisp natural lash-line & moist waterline flush with the almond lid.
        // When closed: tuck cleanly (-0.020f) INSIDE the silky closed upper-lid skin dome!
        val outerFeatherIn = smoothStep(0.38f, 1.0f, v) * 0.0115f
        val closedHideTuck = if (closedPose) 0.020f else 0f
        val marginClear = (if (isUpper) 0.0082f else 0.0060f) + 0.0038f * sin(v * PI.toFloat()).coerceAtLeast(0f) -
            outerFeatherIn - closedHideTuck
        val wrapR = eyeR + marginClear
        val sphZ = if (r2 < wrapR * wrapR) {
            eyeCz + sqrt(wrapR * wrapR - r2)
        } else {
            val edgeDist = sqrt(r2) - wrapR
            eyeCz + 0.008f - edgeDist * 0.55f
        }
        val innerTuck = (1f - smoothStep(0.0f, 0.22f, v)) * 0.0060f
        val lz = sphZ - innerTuck

        return floatArrayOf(lx, ly, lz)
    }

    fun buildV5EyelidRimsMesh(): DynamicGlMesh {
        val vertsPerStrip = V5_LID_RIM_COLS * V5_LID_RIM_ROWS
        val trisPerStrip = (V5_LID_RIM_COLS - 1) * (V5_LID_RIM_ROWS - 1) * 6
        val mesh = DynamicGlMesh(vertsPerStrip * 4, trisPerStrip * 4)
        val indices = ShortArray(trisPerStrip * 4)
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        val strips = arrayOf(
            Pair(-1f, true),
            Pair(+1f, true),
            Pair(-1f, false),
            Pair(+1f, false)
        )

        var idxOut = 0
        for ((stripIdx, cfg) in strips.withIndex()) {
            val side = cfg.first
            val isUpper = cfg.second
            val baseVert = stripIdx * vertsPerStrip
            val localGrid = Array(V5_LID_RIM_ROWS) { Array(V5_LID_RIM_COLS) { FloatArray(3) } }

            for (r in 0 until V5_LID_RIM_ROWS) {
                val v = r.toFloat() / (V5_LID_RIM_ROWS - 1)
                for (c in 0 until V5_LID_RIM_COLS) {
                    val u01 = c.toFloat() / (V5_LID_RIM_COLS - 1)
                    val eyeU = -0.94f + 1.88f * u01
                    localGrid[r][c] = evaluateV5EyelidRimPointLocal(side, isUpper, eyeU, v, closedPose = false)
                }
            }

            val p00 = localGrid[1][V5_LID_RIM_COLS / 2]
            val p10 = localGrid[1][V5_LID_RIM_COLS / 2 + 1]
            val p01 = localGrid[2][V5_LID_RIM_COLS / 2]
            val crossZ = (p10[0] - p00[0]) * (p01[1] - p00[1]) - (p10[1] - p00[1]) * (p01[0] - p00[0])
            val flipWinding = crossZ < 0f

            for (r in 0 until V5_LID_RIM_ROWS - 1) {
                for (c in 0 until V5_LID_RIM_COLS - 1) {
                    val i0 = (baseVert + r * V5_LID_RIM_COLS + c).toShort()
                    val i1 = (baseVert + r * V5_LID_RIM_COLS + c + 1).toShort()
                    val i2 = (baseVert + (r + 1) * V5_LID_RIM_COLS + c).toShort()
                    val i3 = (baseVert + (r + 1) * V5_LID_RIM_COLS + c + 1).toShort()
                    if (!flipWinding) {
                        indices[idxOut++] = i0; indices[idxOut++] = i1; indices[idxOut++] = i2
                        indices[idxOut++] = i1; indices[idxOut++] = i3; indices[idxOut++] = i2
                    } else {
                        indices[idxOut++] = i0; indices[idxOut++] = i2; indices[idxOut++] = i1
                        indices[idxOut++] = i1; indices[idxOut++] = i2; indices[idxOut++] = i3
                    }
                }
            }

            for (r in 0 until V5_LID_RIM_ROWS) {
                val v = r.toFloat() / (V5_LID_RIM_ROWS - 1)
                val rPrev = max(0, r - 1)
                val rNext = min(V5_LID_RIM_ROWS - 1, r + 1)
                for (c in 0 until V5_LID_RIM_COLS) {
                    val u01 = c.toFloat() / (V5_LID_RIM_COLS - 1)
                    val eyeU = -0.94f + 1.88f * u01
                    val cPrev = max(0, c - 1)
                    val cNext = min(V5_LID_RIM_COLS - 1, c + 1)

                    val pL = localGrid[r][cPrev]; val pR = localGrid[r][cNext]
                    val pD = localGrid[rPrev][c]; val pU = localGrid[rNext][c]
                    val dcx = pR[0] - pL[0]; val dcy = pR[1] - pL[1]; val dcz = pR[2] - pL[2]
                    val drx = pU[0] - pD[0]; val dry = pU[1] - pD[1]; val drz = pU[2] - pD[2]
                    var nx = dcy * drz - dcz * dry
                    var ny = dcz * drx - dcx * drz
                    var nz = dcx * dry - dcy * drx
                    if (flipWinding) {
                        nx = -nx; ny = -ny; nz = -nz
                    }
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                    nx /= nLen; ny /= nLen; nz /= nLen

                    val pt = localGrid[r][c]
                    val wPt = BlossomUpperBodyBuilder.headLocalToWorld(pt[0], pt[1], pt[2])
                    val wN = BlossomUpperBodyBuilder.headNormalToWorld(nx, ny, nz)

                    // Rich, crisp natural lash-line tightline along upper lid margin (matching front reference!)
                    val innerWaterline = (1f - smoothStep(0.06f, 0.34f, v)) * smoothStep(0.94f, 0.50f, abs(eyeU))
                    val caruncle = (1f - smoothStep(-0.94f, -0.74f, eyeU)) * (1f - smoothStep(0.10f, 0.48f, v))
                    val upperTightline = if (isUpper) {
                        exp(-((v - 0.30f) / 0.16f).let { it * it }) * smoothStep(0.92f, 0.38f, abs(eyeU))
                    } else 0f
                    val lowerSubtleLine = if (!isUpper) {
                        exp(-((v - 0.32f) / 0.16f).let { it * it }) * smoothStep(0.90f, 0.22f, abs(eyeU)) * 0.25f
                    } else 0f
                    val mucosa = (innerWaterline * 0.44f + caruncle * 0.38f).coerceIn(0f, 0.56f)
                    val wetness = (0.028f + innerWaterline * 0.22f + caruncle * 0.14f).coerceIn(0.024f, 0.28f)
                    val ao = (0.90f - innerWaterline * 0.12f - upperTightline * 0.46f - lowerSubtleLine * 0.22f).coerceIn(0.32f, 0.96f)
                    val pigment = (0.008f + upperTightline * 0.84f + lowerSubtleLine * 0.42f).coerceIn(0f, 0.88f)

                    val idx = (baseVert + r * V5_LID_RIM_COLS + c) * stride
                    data[idx] = wPt[0]; data[idx + 1] = wPt[1]; data[idx + 2] = wPt[2]
                    data[idx + 3] = wN[0]; data[idx + 4] = wN[1]; data[idx + 5] = wN[2]
                    data[idx + 6] = mucosa
                    data[idx + 7] = wetness
                    data[idx + 8] = ao
                    data[idx + 9] = pigment
                }
            }
        }

        mesh.setIndices(indices)
        mesh.commitVertices()
        return mesh
    }

    fun buildV5EyelidRimsClosedPose(
        eyelidRimsMesh: DynamicGlMesh
    ): Triple<FloatArray, BooleanArray, BooleanArray> {
        val vCount = eyelidRimsMesh.vertexCount
        val closed = FloatArray(vCount * 6)
        val isRight = BooleanArray(vCount)
        val isUpperArr = BooleanArray(vCount)
        val vertsPerStrip = V5_LID_RIM_COLS * V5_LID_RIM_ROWS

        for (stripIdx in 0 until 4) {
            val baseVert = stripIdx * vertsPerStrip
            if (baseVert + vertsPerStrip > vCount) break
            val side = if (stripIdx == 1 || stripIdx == 3) 1f else -1f
            val isUpper = stripIdx < 2
            val closedGrid = Array(V5_LID_RIM_ROWS) { Array(V5_LID_RIM_COLS) { FloatArray(3) } }

            for (r in 0 until V5_LID_RIM_ROWS) {
                val v = r.toFloat() / (V5_LID_RIM_ROWS - 1)
                for (c in 0 until V5_LID_RIM_COLS) {
                    val u01 = c.toFloat() / (V5_LID_RIM_COLS - 1)
                    val eyeU = -0.94f + 1.88f * u01
                    closedGrid[r][c] = evaluateV5EyelidRimPointLocal(side, isUpper, eyeU, v, closedPose = true)
                }
            }

            val p00 = closedGrid[1][V5_LID_RIM_COLS / 2]
            val p10 = closedGrid[1][V5_LID_RIM_COLS / 2 + 1]
            val p01 = closedGrid[2][V5_LID_RIM_COLS / 2]
            val flipWinding = ((p10[0] - p00[0]) * (p01[1] - p00[1]) - (p10[1] - p00[1]) * (p01[0] - p00[0])) < 0f

            for (r in 0 until V5_LID_RIM_ROWS) {
                val rPrev = max(0, r - 1)
                val rNext = min(V5_LID_RIM_ROWS - 1, r + 1)
                for (c in 0 until V5_LID_RIM_COLS) {
                    val cPrev = max(0, c - 1)
                    val cNext = min(V5_LID_RIM_COLS - 1, c + 1)
                    val pL = closedGrid[r][cPrev]; val pR = closedGrid[r][cNext]
                    val pD = closedGrid[rPrev][c]; val pU = closedGrid[rNext][c]
                    val dcx = pR[0] - pL[0]; val dcy = pR[1] - pL[1]; val dcz = pR[2] - pL[2]
                    val drx = pU[0] - pD[0]; val dry = pU[1] - pD[1]; val drz = pU[2] - pD[2]
                    var nx = dcy * drz - dcz * dry
                    var ny = dcz * drx - dcx * drz
                    var nz = dcx * dry - dcy * drx
                    if (flipWinding) {
                        nx = -nx; ny = -ny; nz = -nz
                    }
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                    nx /= nLen; ny /= nLen; nz /= nLen

                    val pt = closedGrid[r][c]
                    val wPt = BlossomUpperBodyBuilder.headLocalToWorld(pt[0], pt[1], pt[2])
                    val wN = BlossomUpperBodyBuilder.headNormalToWorld(nx, ny, nz)

                    val vIdx = baseVert + r * V5_LID_RIM_COLS + c
                    val o = vIdx * 6
                    closed[o] = wPt[0]; closed[o + 1] = wPt[1]; closed[o + 2] = wPt[2]
                    closed[o + 3] = wN[0]; closed[o + 4] = wN[1]; closed[o + 5] = wN[2]
                    isRight[vIdx] = side > 0f
                    isUpperArr[vIdx] = isUpper
                }
            }
        }
        return Triple(closed, isRight, isUpperArr)
    }

    // =========================================================================
    // 3. ANATOMICAL V5 3D MOUTH INTERIOR (ALIGNED TO GOLDEN-RATIO LIPS!)
    // =========================================================================

    fun rotateLocalAroundV5JawHinge(lx: Float, ly: Float, lz: Float, angleRad: Float): FloatArray {
        val dy = ly - V5_JAW_PIVOT_Y
        val dz = lz - V5_JAW_PIVOT_Z
        val c = cos(angleRad)
        val s = sin(angleRad)
        return floatArrayOf(
            lx,
            V5_JAW_PIVOT_Y + dy * c - dz * s,
            V5_JAW_PIVOT_Z + dy * s + dz * c
        )
    }

    fun buildV5MouthInteriorMesh(): BlossomFaceHairV4Builder.MouthInteriorBuildResult {
        val vaultCols = 16; val vaultRows = 12
        val teethCols = 32; val teethRows = 9
        val tongueCols = 18; val tongueRows = 12

        val vaultVerts = vaultCols * vaultRows
        val teethVerts = teethCols * teethRows
        val tongueVerts = tongueCols * tongueRows
        val totalVerts = vaultVerts + teethVerts * 2 + tongueVerts

        val vaultTris = (vaultCols - 1) * (vaultRows - 1) * 6
        val teethTris = (teethCols - 1) * (teethRows - 1) * 6
        val tongueTris = (tongueCols - 1) * (tongueRows - 1) * 6
        val totalIndices = vaultTris + teethTris * 2 + tongueTris

        val mesh = DynamicGlMesh(totalVerts, totalIndices)
        val indices = ShortArray(totalIndices)
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val jawWeights = FloatArray(totalVerts)

        val lipCy = BlossomPortraitHeadV5Builder.V5_LIP_PART_CENTER_Y

        var vertCursor = 0
        var idxCursor = 0

        fun emitPatch(
            cols: Int,
            rows: Int,
            localGrid: Array<Array<FloatArray>>,
            matFn: (r: Int, c: Int) -> FloatArray,
            jawWFn: (r: Int, c: Int) -> Float,
            wantForwardPlusZ: Boolean
        ) {
            val baseV = vertCursor
            val p00 = localGrid[rows / 2][cols / 2]
            val p10 = localGrid[rows / 2][min(cols - 1, cols / 2 + 1)]
            val p01 = localGrid[min(rows - 1, rows / 2 + 1)][cols / 2]
            val crossZ = (p10[0] - p00[0]) * (p01[1] - p00[1]) - (p10[1] - p00[1]) * (p01[0] - p00[0])
            val flipWinding = if (wantForwardPlusZ) (crossZ < 0f) else (crossZ > 0f)

            for (r in 0 until rows - 1) {
                for (c in 0 until cols - 1) {
                    val i0 = (baseV + r * cols + c).toShort()
                    val i1 = (baseV + r * cols + c + 1).toShort()
                    val i2 = (baseV + (r + 1) * cols + c).toShort()
                    val i3 = (baseV + (r + 1) * cols + c + 1).toShort()
                    if (!flipWinding) {
                        indices[idxCursor++] = i0; indices[idxCursor++] = i1; indices[idxCursor++] = i2
                        indices[idxCursor++] = i1; indices[idxCursor++] = i3; indices[idxCursor++] = i2
                    } else {
                        indices[idxCursor++] = i0; indices[idxCursor++] = i2; indices[idxCursor++] = i1
                        indices[idxCursor++] = i1; indices[idxCursor++] = i2; indices[idxCursor++] = i3
                    }
                }
            }

            for (r in 0 until rows) {
                val rPrev = max(0, r - 1)
                val rNext = min(rows - 1, r + 1)
                for (c in 0 until cols) {
                    val cPrev = max(0, c - 1)
                    val cNext = min(cols - 1, c + 1)
                    val pL = localGrid[r][cPrev]; val pR = localGrid[r][cNext]
                    val pD = localGrid[rPrev][c]; val pU = localGrid[rNext][c]
                    val dcx = pR[0] - pL[0]; val dcy = pR[1] - pL[1]; val dcz = pR[2] - pL[2]
                    val drx = pU[0] - pD[0]; val dry = pU[1] - pD[1]; val drz = pU[2] - pD[2]
                    var nx = dcy * drz - dcz * dry
                    var ny = dcz * drx - dcx * drz
                    var nz = dcx * dry - dcy * drx
                    if (flipWinding) {
                        nx = -nx; ny = -ny; nz = -nz
                    }
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                    nx /= nLen; ny /= nLen; nz /= nLen

                    val pt = localGrid[r][c]
                    val wPt = BlossomUpperBodyBuilder.headLocalToWorld(pt[0], pt[1], pt[2])
                    val wN = BlossomUpperBodyBuilder.headNormalToWorld(nx, ny, nz)
                    val m = matFn(r, c)

                    val vIdx = baseV + r * cols + c
                    jawWeights[vIdx] = jawWFn(r, c)
                    val off = vIdx * stride
                    data[off] = wPt[0]; data[off + 1] = wPt[1]; data[off + 2] = wPt[2]
                    data[off + 3] = wN[0]; data[off + 4] = wN[1]; data[off + 5] = wN[2]
                    data[off + 6] = m[0]; data[off + 7] = m[1]; data[off + 8] = m[2]; data[off + 9] = m[3]
                }
            }
            vertCursor += cols * rows
        }

        // A. Deep dark recessed oral vault backing
        val vaultGrid = Array(vaultRows) { r ->
            val v = r.toFloat() / (vaultRows - 1)
            val angV = (v - 0.5f) * 2.0f
            Array(vaultCols) { c ->
                val u = c.toFloat() / (vaultCols - 1)
                val angU = (u - 0.5f) * 2.0f
                val bowl = (1f - angU * angU * 0.42f - angV * angV * 0.36f).coerceIn(0f, 1f)
                floatArrayOf(
                    angU * 0.160f,
                    lipCy + angV * 0.088f,
                    0.460f - 0.125f * bowl
                )
            }
        }
        emitPatch(
            cols = vaultCols,
            rows = vaultRows,
            localGrid = vaultGrid,
            matFn = { r, c ->
                val v = r.toFloat() / (vaultRows - 1)
                val u = c.toFloat() / (vaultCols - 1)
                val centerDepth = (1f - abs(u - 0.5f) * 1.4f).coerceIn(0f, 1f)
                floatArrayOf(u, v, (0.28f - 0.16f * centerDepth).coerceIn(0.08f, 0.40f), 0.0f)
            },
            jawWFn = { r, _ -> smoothStep(0.55f, 0.0f, r.toFloat() / (vaultRows - 1)) * 0.32f },
            wantForwardPlusZ = true
        )

        // B. Sculpted curved upper dental arch (recessed cleanly behind closed lips, visible when open)
        val upperTeethGrid = Array(teethRows) { r ->
            val v = r.toFloat() / (teethRows - 1)
            Array(teethCols) { c ->
                val u = c.toFloat() / (teethCols - 1)
                val ang = (u - 0.5f) * 2.0f
                val toothPhase = u * 8.0f
                val toothLocal = abs((toothPhase - kotlin.math.floor(toothPhase)) * 2f - 1f)
                val interDentalGroove = smoothStep(0.76f, 1.0f, toothLocal) * 0.0022f
                val incisalCurve = 0.0044f * (1f - ang * ang) - 0.0020f * smoothStep(0.74f, 1.0f, toothLocal) * (1f - v)
                val archX = sin(ang * 1.15f) * 0.146f
                val archZ = 0.624f - (1f - cos(ang * 1.15f)) * 0.122f + sin(v * PI.toFloat()).coerceAtLeast(0f) * 0.0040f - interDentalGroove
                val archY = (lipCy + 0.012f) + v * 0.044f - (1f - v) * incisalCurve
                floatArrayOf(archX, archY, archZ)
            }
        }
        emitPatch(
            cols = teethCols,
            rows = teethRows,
            localGrid = upperTeethGrid,
            matFn = { r, c ->
                val v = r.toFloat() / (teethRows - 1)
                val u = c.toFloat() / (teethCols - 1)
                val sideShade = 1f - smoothStep(0.32f, 0.96f, abs(u - 0.5f) * 2f) * 0.42f
                val gumAo = 1f - smoothStep(0.68f, 1.0f, v) * 0.24f
                floatArrayOf(u, v, (0.94f * sideShade * gumAo).coerceIn(0.38f, 0.98f), 1.0f)
            },
            jawWFn = { _, _ -> 0.0f },
            wantForwardPlusZ = true
        )

        // C. Sculpted curved lower dental arch
        val lowerTeethGrid = Array(teethRows) { r ->
            val v = r.toFloat() / (teethRows - 1)
            Array(teethCols) { c ->
                val u = c.toFloat() / (teethCols - 1)
                val ang = (u - 0.5f) * 2.0f
                val toothPhase = u * 8.0f
                val toothLocal = abs((toothPhase - kotlin.math.floor(toothPhase)) * 2f - 1f)
                val interDentalGroove = smoothStep(0.76f, 1.0f, toothLocal) * 0.0018f
                val archX = sin(ang * 1.10f) * 0.136f
                val archZ = 0.606f - (1f - cos(ang * 1.10f)) * 0.116f + sin(v * PI.toFloat()).coerceAtLeast(0f) * 0.0032f - interDentalGroove
                val archY = (lipCy - 0.056f) + v * 0.036f
                floatArrayOf(archX, archY, archZ)
            }
        }
        emitPatch(
            cols = teethCols,
            rows = teethRows,
            localGrid = lowerTeethGrid,
            matFn = { r, c ->
                val v = r.toFloat() / (teethRows - 1)
                val u = c.toFloat() / (teethCols - 1)
                val sideShade = 1f - smoothStep(0.30f, 0.96f, abs(u - 0.5f) * 2f) * 0.46f
                val gumAo = 1f - smoothStep(0.32f, 0.0f, v) * 0.26f
                floatArrayOf(u, 1f - v, (0.86f * sideShade * gumAo).coerceIn(0.32f, 0.92f), 2.0f)
            },
            jawWFn = { _, _ -> 1.0f },
            wantForwardPlusZ = true
        )

        // D. Moist curved pink tongue sitting naturally inside the lower dental arch
        val tongueGrid = Array(tongueRows) { r ->
            val v = r.toFloat() / (tongueRows - 1)
            Array(tongueCols) { c ->
                val u = c.toFloat() / (tongueCols - 1)
                val s = (u - 0.5f) * 2.0f
                val tipTaper = 1f - 0.36f * v * v
                val lx = s * 0.104f * tipTaper
                val lz = 0.435f + v * 0.126f - s * s * 0.022f
                val domeH = (1f - s * s).coerceAtLeast(0f) * sin(v * PI.toFloat()).coerceAtLeast(0f) * 0.026f
                val medianSulcus = -exp(-((s / 0.18f).let { it * it })) * 0.0055f * smoothStep(0.10f, 0.85f, v)
                val ly = (lipCy - 0.044f) - 0.010f * v + domeH + medianSulcus
                floatArrayOf(lx, ly, lz)
            }
        }
        emitPatch(
            cols = tongueCols,
            rows = tongueRows,
            localGrid = tongueGrid,
            matFn = { r, c ->
                val v = r.toFloat() / (tongueRows - 1)
                val u = c.toFloat() / (tongueCols - 1)
                val s = abs(u - 0.5f) * 2f
                val ao = (0.48f + 0.36f * v - 0.14f * s * s).coerceIn(0.24f, 0.88f)
                floatArrayOf(u, v, ao, 3.0f)
            },
            jawWFn = { r, _ -> 0.58f + 0.24f * (r.toFloat() / (tongueRows - 1)) },
            wantForwardPlusZ = true
        )

        mesh.setIndices(indices)
        mesh.commitVertices()
        return BlossomFaceHairV4Builder.MouthInteriorBuildResult(mesh, jawWeights)
    }

    fun buildV5MouthInteriorOpenPose(
        mouthInteriorMesh: DynamicGlMesh,
        jawWeights: FloatArray
    ): FloatArray {
        val rest = mouthInteriorMesh.vertexData
        val jawW = jawWeights
        val vCount = mouthInteriorMesh.vertexCount
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val openPose = FloatArray(vCount * 6)

        for (i in 0 until vCount) {
            val s = i * stride
            val d = i * 6
            val w = jawW[i]
            if (w <= 0.0001f) {
                openPose[d] = rest[s]; openPose[d + 1] = rest[s + 1]; openPose[d + 2] = rest[s + 2]
                openPose[d + 3] = rest[s + 3]; openPose[d + 4] = rest[s + 4]; openPose[d + 5] = rest[s + 5]
            } else {
                val lp = BlossomUpperBodyBuilder.headWorldToLocal(rest[s], rest[s + 1], rest[s + 2])
                val ang = V5_JAW_OPEN_MAX_RAD * w
                val rot = rotateLocalAroundV5JawHinge(lp[0], lp[1], lp[2], ang)
                val wPt = BlossomUpperBodyBuilder.headLocalToWorld(rot[0], rot[1], rot[2])

                val cosP = BlossomUpperBodyBuilder.COS_PITCH
                val sinP = BlossomUpperBodyBuilder.SIN_PITCH
                val lnx = rest[s + 3]
                val lny = rest[s + 4] * cosP + rest[s + 5] * sinP
                val lnz = -rest[s + 4] * sinP + rest[s + 5] * cosP
                val cA = cos(ang); val sA = sin(ang)
                val rny = lny * cA - lnz * sA
                val rnz = lny * sA + lnz * cA
                val wN = BlossomUpperBodyBuilder.headNormalToWorld(lnx, rny, rnz)

                openPose[d] = wPt[0]; openPose[d + 1] = wPt[1]; openPose[d + 2] = wPt[2]
                openPose[d + 3] = wN[0]; openPose[d + 4] = wN[1]; openPose[d + 5] = wN[2]
            }
        }
        return openPose
    }
}
// AI Studio sync refresh 2026-12-22
