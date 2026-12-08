package com.example.ui.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v75.0 Procedural Face & Hair Realism Overhaul — Dedicated V4 3D Geometry & Rig Builder.
 *
 * 100% procedurally generated in Kotlin (zero imported meshes or photographic textures):
 *  1. Sculpted Volumetric Hair Cap (84x52 smooth elliptical hairline, zero sawtooth jag, coherent
 *     radial part-origin coordinates) + 128 True 3D Curved, Layered & Tapered Hair Clumps
 *     (9x18 deep D-section cross-sections with edge tuck, root lift from off-center part, curtain
 *     bangs, layered cheek/jaw/collarbone bob bounce, soft tapered tips & backlit flyaways).
 *  2. Parametric 3D Upper & Lower Eyelid Rim Collar (44x6 x 4 = 1,056 verts): eliminates diagonal
 *     head-grid eyelid aliasing, adds real rounded tarsal lid thickness, moist pink inner waterline
 *     and inner-canthus caruncle, and animates in 100% lockstep with blinks, winks & upward gaze.
 *  3. Procedural 3D Internal Mouth (1,000 verts): dark recessed oral vault, sculpted 10-tooth
 *     upper dental arch + pink gumline, sculpted 10-tooth lower dental arch + gumline, and sculpted
 *     3D moist convex pink tongue with median sulcus — driven by true TMJ hinged jaw rotation.
 */
object BlossomFaceHairV4Builder {

    // Shared V4 seated eyeball parameters (prevents 100% of outer-canthus eyeball clipping!)
    internal const val V4_EYE_CENTER_X = 0.256f
    internal const val V4_EYE_CENTER_Y = 0.038f
    internal const val V4_EYE_CENTER_Z = 0.506f
    internal const val V4_EYE_RADIUS = 0.128f
    internal const val V4_EYE_WRAP_R = V4_EYE_RADIUS + 0.018f
    // Classic Blossom eyeball parameters (used by v81 anatomical eyelid rims so Classic head & eyes stay 100% unchanged!)
    internal const val CLASSIC_EYE_CENTER_Z = 0.528f
    internal const val CLASSIC_EYE_RADIUS = 0.136f

    // Shared TMJ anatomical jaw hinge pivot in head-local coordinates (near ear/condyle)
    internal const val JAW_PIVOT_Y = -0.14f
    internal const val JAW_PIVOT_Z = 0.08f
    internal const val JAW_OPEN_MAX_RAD = 0.235f // ~13.5 deg V4/v81 hinged downward jaw opening
    internal const val V82_JAW_OPEN_MAX_RAD = 0.148f // ~8.5 deg natural anatomical oval jaw opening (zero chin/neck clipping!)
    internal const val V83_JAW_OPEN_MAX_RAD = 0.194f // ~11.1 deg true TMJ hinged oval opening matching reference bottom-right

    // Parametric 3D eyelid rim resolution
    internal const val LID_RIM_COLS = 44
    internal const val LID_RIM_ROWS = 6

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Rotates a head-local point `(lx, ly, lz)` around the anatomical TMJ jaw hinge axis
     * `(y = JAW_PIVOT_Y, z = JAW_PIVOT_Z)` by `angleRad` (+angle rotates lower jaw downward &
     * slightly backward naturally, exactly like a real human mandible).
     */
    internal fun rotateLocalAroundJawHinge(
        lx: Float,
        ly: Float,
        lz: Float,
        angleRad: Float
    ): FloatArray {
        if (abs(angleRad) < 1e-5f) return floatArrayOf(lx, ly, lz)
        val c = cos(angleRad)
        val s = sin(angleRad)
        val ry = ly - JAW_PIVOT_Y
        val rz = lz - JAW_PIVOT_Z
        // +angleRad rotates anterior (+Z) downward (-Y) and inferior (-Y) slightly backward (-Z)
        val ny = ry * c - rz * s
        val nz = ry * s + rz * c
        return floatArrayOf(lx, JAW_PIVOT_Y + ny, JAW_PIVOT_Z + nz)
    }

    // -------------------------------------------------------------------------
    // 1. V4 SCULPTED SMOOTH HAIRLINE CAP (84x52 — ZERO POLYGONAL JAG / MOTTLE)
    // -------------------------------------------------------------------------
    fun buildV4SculptedHairCapMesh(): DynamicGlMesh {
        val capCols = 84
        val capRows = 52
        val capVerts = capCols * capRows
        val capIndices = (capCols - 1) * (capRows - 1) * 6

        val mesh = DynamicGlMesh(capVerts, capIndices)
        val indices = ShortArray(capIndices)
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        var idxOut = 0
        for (r in 0 until capRows - 1) {
            for (c in 0 until capCols - 1) {
                val i0 = (r * capCols + c).toShort()
                val i1 = (r * capCols + c + 1).toShort()
                val i2 = ((r + 1) * capCols + c).toShort()
                val i3 = ((r + 1) * capCols + c + 1).toShort()
                // d/dr (-Y) x d/dc (+X) = +Z OUTWARD CCW!
                indices[idxOut++] = i0; indices[idxOut++] = i2; indices[idxOut++] = i1
                indices[idxOut++] = i1; indices[idxOut++] = i2; indices[idxOut++] = i3
            }
        }

        val partX = 0.135f
        for (r in 0 until capRows) {
            val v = r.toFloat() / (capRows - 1)
            for (c in 0 until capCols) {
                val uRaw = (c.toFloat() / (capCols - 1)) * 2f - 1f
                // Dense smooth angular sampling along forehead & temples (eliminates any polygonal stepping)
                val uCluster = 0.80f * uRaw + 0.20f * uRaw * uRaw * uRaw
                val phi = uCluster * PI.toFloat()
                val sinP = sin(phi)
                val cosP = cos(phi)

                val frontMask = smoothStep(-0.18f, 0.76f, cosP)
                val backMask = smoothStep(0.05f, 0.85f, -cosP)
                val rearNapeMask = smoothStep(0.42f, 1.00f, -cosP)
                val trueNapeMask = smoothStep(0.62f, 1.00f, -cosP)
                val lateralJawTrim = smoothStep(0.44f, 0.92f, abs(sinP)) *
                    (1f - frontMask * 0.82f) * (1f - smoothStep(0.25f, 0.85f, -cosP))
                val earArchRelief = smoothStep(0.72f, 0.96f, abs(sinP)) *
                    exp(-((cosP + 0.06f) / 0.24f).let { it * it }) * (1f - trueNapeMask)

                // Silky-smooth elliptical feminine hairline (ZERO sawtooth sine waves!)
                // Gently recessed ~0.018 behind the lush volumetric curtain bangs so the cap acts
                // as a dense rooted under-layer rather than a flat helmet edge.
                val partPeak = exp(-((sinP - 0.19f) / 0.36f).let { it * it }) * frontMask
                val templeSweep = smoothStep(0.24f, 0.86f, abs(sinP - 0.13f)) * frontMask
                val frontRecess = 0.222f + 0.018f * partPeak - 0.022f * templeSweep
                val maxTheta = 0.585f * PI.toFloat() -
                    frontRecess * PI.toFloat() * frontMask -
                    0.070f * PI.toFloat() * lateralJawTrim -
                    0.022f * PI.toFloat() * earArchRelief +
                    0.155f * PI.toFloat() * rearNapeMask

                val theta = (0.006f + v * (maxTheta / PI.toFloat())).coerceAtMost(0.83f) * PI.toFloat()
                val sinT = sin(theta)
                val cosT = cos(theta)

                // Genuine crown root-lift swelling smoothly off both sides of the natural side part
                val distFromPart = abs(sinP * 0.72f - partX)
                val partCreaseDip = -0.012f * exp(-((distFromPart / 0.075f).let { it * it })) *
                    (1f - smoothStep(0.18f, 0.62f, v)) * smoothStep(-0.30f, 0.55f, cosP)
                val rootLiftRidge = 0.024f * exp(-(((distFromPart - 0.16f) / 0.19f).let { it * it })) *
                    (1f - smoothStep(0.32f, 0.84f, v))
                val crownVolume = 0.112f * (1f - smoothStep(0.24f, 0.88f, v)) +
                    0.044f * smoothStep(0.18f, 0.80f, v) + rootLiftRidge + partCreaseDip
                // Flush feathered taper into scalp at the forehead hairline
                val edgeTaper = 1f - (0.97f + 0.025f * frontMask) * smoothStep(0.68f, 1.0f, v)
                val loft = (crownVolume * edgeTaper).coerceAtLeast(0.0008f)

                val craniumBack = 1f + 0.095f * backMask * sinT
                val pillowFan = 0.084f * smoothStep(0.62f, 0.94f, v) * trueNapeMask *
                    (1f - 0.45f * smoothStep(0.86f, 1.0f, v))
                val sideHemTuck = -0.016f * smoothStep(0.68f, 1.0f, v) * (1f - frontMask) * (1f - trueNapeMask * 0.70f)
                val lowerDrapeT = smoothStep(0.52f * PI.toFloat(), 0.82f * PI.toFloat(), theta)
                val drapeSinX = sinT + (1f - sinT) * 0.34f * lowerDrapeT * abs(sinP) * trueNapeMask

                val lx = drapeSinX * sinP * (0.682f + loft + pillowFan + sideHemTuck)
                val ly = cosT * (0.974f + loft * 0.88f) - 0.095f * smoothStep(0.66f, 1.0f, v) * trueNapeMask
                val lz = sinT * cosP * (0.774f * craniumBack + loft)

                val wPt = BlossomUpperBodyBuilder.headLocalToWorld(lx, ly, lz)
                val minCapHairZ = BlossomBodyBuilder.mattressSurfaceZ(wPt[1]) + 0.03f
                if (wPt[2] < minCapHairZ) wPt[2] = minCapHairZ

                // Smooth coherent part-flowing normal without artificial polygonal ripples
                val radialAng = atan2(lz - 0.04f, lx - partX)
                val smoothFlowWave = 0.036f * cos(radialAng * 26f + v * 2.2f)
                val lnx = sinT * sinP + smoothFlowWave * cosP
                val lny = cosT
                val lnz = sinT * cosP - smoothFlowWave * sinP
                val wN = BlossomUpperBodyBuilder.headNormalToWorld(lnx, lny, lnz)

                // Coherent part-angle flow coordinate stored in vMat.y (0..1) so shader sweeps smoothly from part!
                val flowU = ((radialAng / (2f * PI.toFloat())) + 1f) % 1f
                // Deeper ambient occlusion at under-layer crown & roots so top volumetric clumps pop with real depth
                val ao = (0.58f + 0.24f * (1f - smoothStep(0.45f, 1.0f, v))).coerceIn(0.46f, 0.88f)

                val idx = (r * capCols + c) * stride
                data[idx] = wPt[0]; data[idx + 1] = wPt[1]; data[idx + 2] = wPt[2]
                data[idx + 3] = wN[0]; data[idx + 4] = wN[1]; data[idx + 5] = wN[2]
                data[idx + 6] = v
                data[idx + 7] = flowU
                data[idx + 8] = ao
                data[idx + 9] = 0.06f
            }
        }

        mesh.setIndices(indices)
        mesh.commitVertices()
        return mesh
    }

    // -------------------------------------------------------------------------
    // 2. V4 SCULPTED VOLUMETRIC 3D HAIR CLUMPS (128 LAYERED, TAPERED 3D LOCKS)
    //    Uses 9x18 deep D-section volumetric cross-sections with edge tuck,
    //    genuine root lift off the side part, smooth S-curve framing, soft
    //    pointed tips, and 2-pass AAA depth-writing core + feathered ends!
    // -------------------------------------------------------------------------
    private data class V4ClumpSpec(
        val p0: FloatArray,
        val p1: FloatArray,
        val p2: FloatArray,
        val p3: FloatArray, // Cubic Bezier control points for true S-curve & inward bob tuck!
        val halfW: Float,
        val depthThick: Float,
        val waveAmp: Float,
        val isVolumetric: Boolean,
        val layerAo: Float,
        val seed: Float
    )

    fun buildV4SculptedHairClumpsMesh(): DynamicGlMesh {
        val clumps = ArrayList<V4ClumpSpec>(132)

        fun addCubicClump(
            p0: FloatArray,
            p1: FloatArray,
            p2: FloatArray,
            p3: FloatArray,
            halfW: Float,
            depthThick: Float,
            waveAmp: Float,
            isVolumetric: Boolean,
            layerAo: Float,
            seed: Float
        ) {
            clumps.add(V4ClumpSpec(p0, p1, p2, p3, halfW, depthThick, waveAmp, isVolumetric, layerAo, seed))
        }

        // Helper for deterministic organic variation (zero Random() state drift across runs)
        fun hash01(i: Int, salt: Float): Float {
            val s = sin(i * 12.9898f + salt * 78.233f) * 43758.5453f
            return s - kotlin.math.floor(s)
        }

        val partX = 0.135f

        // ---------------------------------------------------------------------
        // LAYER 1 (24 clumps): Crown Root-Lift Parting Locks (arch UP & OUT from part!)
        // Eliminates flat/mottled crown by draping real 3D volumetric locks across the top!
        // ---------------------------------------------------------------------
        for (i in 0 until 24) {
            val isLeft = i < 13 // slight natural off-center part favors lush left-side sweep
            val localI = if (isLeft) i else (i - 13)
            val countSide = if (isLeft) 13 else 11
            val sFrac = localI.toFloat() / (countSide - 1).coerceAtLeast(1) // 0 = front part -> 1 = rear crown
            val side = if (isLeft) -1f else 1f
            val jitterA = hash01(i, 1.3f) - 0.5f
            val jitterB = hash01(i, 4.7f) - 0.5f
            val seed = hash01(i, 9.1f)

            val zRoot = 0.42f - sFrac * 0.74f + jitterA * 0.04f
            val yRoot = 0.93f + 0.13f * sin(sFrac * PI.toFloat()) - 0.03f * abs(zRoot)
            val xRoot = partX + side * (0.015f + 0.025f * hash01(i, 2.2f))

            // Genuine root lift: p1 rises ABOVE and slightly away from part before arching down
            val liftY = yRoot + 0.085f + 0.035f * (1f - sFrac * 0.4f) + jitterB * 0.022f
            val liftX = partX + side * (0.28f + 0.08f * (1f - sFrac * 0.35f) + jitterA * 0.05f)
            val liftZ = zRoot + (0.14f - sFrac * 0.10f)

            val midX = side * (0.68f + 0.12f * sin(sFrac * PI.toFloat()) + jitterB * 0.04f)
            val midY = 0.58f - sFrac * 0.34f + jitterA * 0.06f
            val midZ = zRoot + 0.12f - sFrac * 0.14f

            val tipX = side * (0.74f + 0.07f * sin(sFrac * PI.toFloat()) + jitterA * 0.05f)
            val tipY = 0.08f - sFrac * 0.54f + jitterB * 0.10f
            val tipZ = zRoot + 0.04f - sFrac * 0.14f

            addCubicClump(
                p0 = floatArrayOf(xRoot, yRoot, zRoot),
                p1 = floatArrayOf(liftX, liftY, liftZ),
                p2 = floatArrayOf(midX, midY, midZ),
                p3 = floatArrayOf(tipX, tipY, tipZ),
                halfW = 0.098f + 0.024f * hash01(i, 6.4f),
                depthThick = 0.044f + 0.012f * hash01(i, 7.8f),
                waveAmp = 0.013f + 0.005f * hash01(i, 3.5f),
                isVolumetric = true,
                layerAo = 0.82f + 0.14f * hash01(i, 5.2f),
                seed = seed
            )
        }

        // ---------------------------------------------------------------------
        // LAYER 2 (20 clumps): Feathered Side-Swept Curtain Bangs & Temple Framing
        // Cleanly covers the forehead hairline arc with graceful 3D tapered locks!
        // ---------------------------------------------------------------------
        for (i in 0 until 20) {
            val isLeft = i < 11
            val localI = if (isLeft) i else (i - 11)
            val countSide = if (isLeft) 11 else 9
            val f = localI.toFloat() / (countSide - 1).coerceAtLeast(1) // 0 = inner forehead -> 1 = temple sweep
            val side = if (isLeft) -1f else 1f
            val jA = hash01(100 + i, 2.1f) - 0.5f
            val jB = hash01(100 + i, 5.9f) - 0.5f
            val seed = hash01(100 + i, 8.3f)
            val isFineFront = (localI % 3 == 2)

            val x0 = partX + side * (0.01f + f * 0.14f)
            val y0 = 0.90f - f * 0.10f + jA * 0.025f
            val z0 = 0.46f + 0.04f * (1f - f) - f * 0.08f

            // Arch softly outward over the rounded forehead contour (stays cleanly outside skull!)
            val x1 = partX + side * (0.16f + f * 0.36f + jA * 0.04f)
            val y1 = 0.72f - f * 0.16f + jB * 0.03f
            val z1 = 0.68f - f * 0.16f + (if (isFineFront) 0.015f else 0.005f)

            val x2 = side * (0.26f + f * 0.44f + jB * 0.04f)
            val y2 = 0.44f - f * 0.32f + jA * 0.05f
            val z2 = 0.65f - f * 0.24f

            // Tapered ends sweep gracefully outward toward cheekbones/temples (never obscuring eyes!)
            val x3 = side * (0.38f + f * 0.34f + jA * 0.05f)
            val y3 = 0.22f - f * 0.54f + jB * 0.08f
            val z3 = 0.56f - f * 0.24f

            addCubicClump(
                p0 = floatArrayOf(x0, y0, z0),
                p1 = floatArrayOf(x1, y1, z1),
                p2 = floatArrayOf(x2, y2, z2),
                p3 = floatArrayOf(x3, y3, z3),
                halfW = if (isFineFront) (0.052f + 0.014f * seed) else (0.082f + 0.018f * seed),
                depthThick = if (isFineFront) 0.020f else (0.034f + 0.010f * seed),
                waveAmp = 0.011f + 0.005f * seed,
                isVolumetric = !isFineFront,
                layerAo = if (isFineFront) 0.88f else (0.76f + 0.16f * f),
                seed = seed
            )
        }

        // ---------------------------------------------------------------------
        // LAYER 3 (24 clumps): Inner Cheek & Jaw-Hugging Layered Bob Framing Clumps
        // Curves naturally inward beneath cheekbones & jawline with varied staggered tips
        // ---------------------------------------------------------------------
        for (i in 0 until 24) {
            val side = if (i < 12) -1f else 1f
            val k = i % 12
            val f = k.toFloat() / 11f // 0 = front cheek -> 1 = behind ear
            val jA = hash01(200 + i, 1.7f) - 0.5f
            val jB = hash01(200 + i, 6.3f) - 0.5f
            val seed = hash01(200 + i, 9.7f)

            val zArc = 0.34f - f * 0.52f + jA * 0.04f
            val x0 = side * (0.30f + 0.24f * f + jB * 0.03f)
            val y0 = 0.82f - 0.32f * f + jA * 0.04f

            // Clear the ears cleanly on mid/rear locks, then tuck softly inward under the jawline
            val earOut = 0.055f * exp(-((f - 0.45f) / 0.26f).let { it * it })
            val x1 = side * (0.73f + earOut + 0.05f * sin(f * PI.toFloat()) + jA * 0.03f)
            val y1 = 0.26f - 0.34f * f + jB * 0.05f
            val z1 = zArc + 0.06f

            val x2 = side * (0.75f + earOut * 0.6f + jB * 0.04f)
            val y2 = -0.34f - 0.28f * f + jA * 0.06f
            val z2 = zArc + 0.02f

            // Inward soft bob curl beneath jaw / toward collarbone!
            val tipLengthVar = -0.66f - 0.46f * f + jB * 0.18f
            val x3 = side * (0.50f + 0.22f * f + jA * 0.06f)
            val y3 = tipLengthVar
            val z3 = zArc - 0.04f + 0.06f * (1f - f)

            addCubicClump(
                p0 = floatArrayOf(x0, y0, zArc),
                p1 = floatArrayOf(x1, y1, z1),
                p2 = floatArrayOf(x2, y2, z2),
                p3 = floatArrayOf(x3, y3, z3),
                halfW = 0.076f + 0.022f * hash01(200 + i, 4.1f),
                depthThick = 0.036f + 0.012f * hash01(200 + i, 7.2f),
                waveAmp = 0.015f + 0.006f * seed,
                isVolumetric = true,
                layerAo = 0.64f + 0.16f * hash01(200 + i, 3.8f), // darker inner depth!
                seed = seed
            )
        }

        // ---------------------------------------------------------------------
        // LAYER 4 (24 clumps): Outer Volumetric Bob Wave & Bounce Clumps
        // Sits slightly proud of Layer 3 with S-curve movement, deep inter-clump shadow separation,
        // and varied staggered lengths (cheekbone, mid-jaw, chin, collarbone)
        // ---------------------------------------------------------------------
        for (i in 0 until 24) {
            val side = if (i < 12) -1f else 1f
            val k = i % 12
            val f = k.toFloat() / 11f
            val jA = hash01(300 + i, 3.1f) - 0.5f
            val jB = hash01(300 + i, 8.4f) - 0.5f
            val seed = hash01(300 + i, 5.5f)

            val zArc = 0.30f - f * 0.54f + jA * 0.04f
            val x0 = side * (0.24f + 0.26f * f + jB * 0.04f)
            val y0 = 0.90f - 0.28f * f + jA * 0.04f

            val x1 = side * (0.81f + 0.06f * sin(f * PI.toFloat()) + jA * 0.04f)
            val y1 = 0.34f - 0.30f * f + jB * 0.05f
            val z1 = zArc + 0.09f

            // Gentle outward bob fullness around mid-cheek/jaw before soft inward curve at ends
            val x2 = side * (0.86f + 0.05f * sin(f * PI.toFloat()) + jB * 0.04f)
            val y2 = -0.26f - 0.28f * f + jA * 0.06f
            val z2 = zArc + 0.05f

            val staggerLen = if (k % 3 == 0) 0.22f else if (k % 3 == 1) 0.04f else -0.14f
            val x3 = side * (0.58f + 0.19f * f + jA * 0.07f)
            val y3 = -0.78f - 0.38f * f + staggerLen + jB * 0.10f
            val z3 = zArc + 0.01f

            addCubicClump(
                p0 = floatArrayOf(x0, y0, zArc),
                p1 = floatArrayOf(x1, y1, z1),
                p2 = floatArrayOf(x2, y2, z2),
                p3 = floatArrayOf(x3, y3, z3),
                halfW = 0.088f + 0.022f * hash01(300 + i, 2.9f),
                depthThick = 0.044f + 0.014f * hash01(300 + i, 6.7f),
                waveAmp = 0.018f + 0.007f * seed,
                isVolumetric = true,
                layerAo = 0.80f + 0.16f * hash01(300 + i, 4.4f),
                seed = seed
            )
        }

        // ---------------------------------------------------------------------
        // LAYER 5 (20 clumps): Layered Rear & Pillow-Fanned Nape Clumps
        // ---------------------------------------------------------------------
        for (i in 0 until 20) {
            val side = if (i < 10) -1f else 1f
            val k = i % 10
            val f = k.toFloat() / 9f // 0 = behind ear -> 1 = rear center nape
            val jA = hash01(400 + i, 2.4f) - 0.5f
            val jB = hash01(400 + i, 7.1f) - 0.5f
            val seed = hash01(400 + i, 4.9f)

            val x0 = side * (0.54f - 0.36f * f + jA * 0.04f)
            val y0 = 0.42f - 0.44f * f + jB * 0.04f
            val z0 = -0.16f - 0.34f * f

            val x1 = side * (0.82f - 0.32f * f + jB * 0.04f)
            val y1 = -0.16f - 0.36f * f + jA * 0.05f
            val z1 = z0 - 0.05f

            val x2 = side * (0.86f - 0.24f * f + jA * 0.05f)
            val y2 = -0.74f - 0.28f * f + jB * 0.06f
            val z2 = z0 - 0.08f

            val x3 = side * (0.82f - 0.18f * f + jB * 0.06f)
            val y3 = -1.18f - 0.26f * f + jA * 0.10f
            val z3 = z0 - 0.10f

            addCubicClump(
                p0 = floatArrayOf(x0, y0, z0),
                p1 = floatArrayOf(x1, y1, z1),
                p2 = floatArrayOf(x2, y2, z2),
                p3 = floatArrayOf(x3, y3, z3),
                halfW = 0.096f + 0.020f * hash01(400 + i, 5.8f),
                depthThick = 0.036f + 0.010f * hash01(400 + i, 8.6f),
                waveAmp = 0.015f + 0.006f * seed,
                isVolumetric = true,
                layerAo = 0.68f + 0.18f * (1f - f),
                seed = seed
            )
        }

        // ---------------------------------------------------------------------
        // LAYER 6 (16 clumps): Airy Backlit Outer-Silhouette & Soft Tip Flyaways
        // ---------------------------------------------------------------------
        for (i in 0 until 16) {
            val side = if (i < 8) -1f else 1f
            val k = i % 8
            val f = k.toFloat() / 7f
            val jA = hash01(500 + i, 1.9f) - 0.5f
            val jB = hash01(500 + i, 6.2f) - 0.5f
            val seed = hash01(500 + i, 3.7f)

            val x0 = if (k < 2) partX + side * 0.06f else side * (0.34f + 0.22f * f)
            val y0 = 1.08f - 0.68f * f + jA * 0.04f
            val z0 = 0.24f - 0.44f * f

            val x1 = side * (0.56f + 0.34f * sin(f * PI.toFloat()) + jA * 0.05f)
            val y1 = 0.88f - 0.96f * f + jB * 0.05f
            val z1 = z0 + 0.14f - 0.16f * f

            val x2 = side * (0.84f + 0.08f * sin(f * PI.toFloat()) + jB * 0.05f)
            val y2 = 0.30f - 1.04f * f + jA * 0.06f
            val z2 = z0 + 0.08f - 0.16f * f

            val x3 = side * (0.64f + 0.24f * f + jA * 0.08f)
            val y3 = -0.34f - 0.88f * f + jB * 0.10f
            val z3 = z0 + 0.04f - 0.16f * f

            addCubicClump(
                p0 = floatArrayOf(x0, y0, z0),
                p1 = floatArrayOf(x1, y1, z1),
                p2 = floatArrayOf(x2, y2, z2),
                p3 = floatArrayOf(x3, y3, z3),
                halfW = 0.040f + 0.016f * seed,
                depthThick = 0.016f + 0.006f * seed,
                waveAmp = 0.018f + 0.008f * seed,
                isVolumetric = false,
                layerAo = 0.86f + 0.12f * seed,
                seed = seed
            )
        }

        val wispCols = 9
        val wispRows = 18
        val vertsPerClump = wispCols * wispRows
        val trisPerClump = (wispCols - 1) * (wispRows - 1) * 6

        val mesh = DynamicGlMesh(clumps.size * vertsPerClump, clumps.size * trisPerClump)
        val indices = ShortArray(clumps.size * trisPerClump)
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        var idxOut = 0

        for ((cIdx, clump) in clumps.withIndex()) {
            val baseVert = cIdx * vertsPerClump
            for (r in 0 until wispRows - 1) {
                for (c in 0 until wispCols - 1) {
                    val i0 = (baseVert + r * wispCols + c).toShort()
                    val i1 = (baseVert + r * wispCols + c + 1).toShort()
                    val i2 = (baseVert + (r + 1) * wispCols + c).toShort()
                    val i3 = (baseVert + (r + 1) * wispCols + c + 1).toShort()
                    // B = T x O => d/dc(B) x d/dr(T) = B x T = +O (OUTWARD CCW!)
                    indices[idxOut++] = i0; indices[idxOut++] = i1; indices[idxOut++] = i2
                    indices[idxOut++] = i1; indices[idxOut++] = i3; indices[idxOut++] = i2
                }
            }

            val wavePhase = clump.seed * 6.2831853f + cIdx * 0.61f
            val encodedSeed = (if (clump.isVolumetric) 1.0f else 0.0f) + clump.seed.coerceIn(0.02f, 0.96f)
            val p0 = clump.p0; val p1 = clump.p1; val p2 = clump.p2; val p3 = clump.p3

            for (r in 0 until wispRows) {
                val t = r.toFloat() / (wispRows - 1)
                val omt = 1f - t
                val omt2 = omt * omt
                val t2 = t * t
                val b0 = omt2 * omt
                val b1 = 3f * omt2 * t
                val b2 = 3f * omt * t2
                val b3 = t2 * t

                val cx = b0 * p0[0] + b1 * p1[0] + b2 * p2[0] + b3 * p3[0]
                val cy = b0 * p0[1] + b1 * p1[1] + b2 * p2[1] + b3 * p3[1]
                val cz = b0 * p0[2] + b1 * p1[2] + b2 * p2[2] + b3 * p3[2]

                // Exact cubic Bezier tangent
                var tx = 3f * omt2 * (p1[0] - p0[0]) + 6f * omt * t * (p2[0] - p1[0]) + 3f * t2 * (p3[0] - p2[0])
                var ty = 3f * omt2 * (p1[1] - p0[1]) + 6f * omt * t * (p2[1] - p1[1]) + 3f * t2 * (p3[1] - p2[1])
                var tz = 3f * omt2 * (p1[2] - p0[2]) + 6f * omt * t * (p2[2] - p1[2]) + 3f * t2 * (p3[2] - p2[2])
                val tLen = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-5f)
                tx /= tLen; ty /= tLen; tz /= tLen

                // Smooth outward radial orientation that transitions gracefully to +Z on lower collarbone drape
                val drapeW = smoothStep(-0.18f, -0.88f, cy)
                var ox = cx * (1f - 0.42f * drapeW)
                var oy = (cy - 0.12f) * (1f - drapeW) + 0.08f * drapeW
                var oz = cz * (1f - drapeW) + 0.94f * drapeW
                val oDotT = ox * tx + oy * ty + oz * tz
                ox -= tx * oDotT; oy -= ty * oDotT; oz -= tz * oDotT
                val oLen = sqrt(ox * ox + oy * oy + oz * oz).coerceAtLeast(1e-5f)
                ox /= oLen; oy /= oLen; oz /= oLen

                val bx = ty * oz - tz * oy
                val by = tz * ox - tx * oz
                val bz = tx * oy - ty * ox

                // Organic gentle S-curve wave along each 3D lock
                val sWaveEnv = sin(t * PI.toFloat())
                val sWaveOffset = clump.waveAmp * (sin(t * 4.4f + wavePhase) + 0.28f * cos(t * 7.6f - wavePhase * 0.6f)) * sWaveEnv
                val sWaveLoft = clump.waveAmp * 0.36f * cos(t * 3.8f + wavePhase * 1.1f) * sWaveEnv

                // Smooth physical taper: narrow tucked root -> lush sculptural mid-shaft -> silky pointed end!
                val rootEnv = (if (clump.isVolumetric) 0.54f else 0.48f) +
                    (if (clump.isVolumetric) 0.46f else 0.52f) * smoothStep(0.0f, 0.20f, t)
                val tipEnv = 1f - (if (clump.isVolumetric) 0.84f else 0.88f) * smoothStep(0.54f, 1.0f, t)
                val curW = clump.halfW * rootEnv * (0.90f + 0.16f * sWaveEnv) * tipEnv
                val curDepth = clump.depthThick * (0.28f + 0.72f * sWaveEnv) * (1f - 0.65f * smoothStep(0.66f, 1.0f, t))

                for (c in 0 until wispCols) {
                    val u01 = c.toFloat() / (wispCols - 1)
                    val u = u01 * 2f - 1f
                    val u2 = u * u
                    // True 3D sculpted D-section / rounded horseshoe profile:
                    // center lifts boldly outward while lateral edges tuck softly inward -> reads as real 3D volume!
                    val arch = cos(u * (PI.toFloat() * 0.5f))
                    val edgeTuck = -0.26f * u2
                    val oPos = (arch + edgeTuck) * curDepth + sWaveLoft
                    val bPos = u * curW + sWaveOffset

                    val lx = cx + bx * bPos + ox * oPos
                    val ly = cy + by * bPos + oy * oPos
                    val lz = cz + bz * bPos + oz * oPos

                    // Rounded cylindrical 3D normals across clump width for crisp directional ribbon highlights
                    val lnx = ox * (0.64f * arch + 0.16f) + bx * (u * 0.78f)
                    val lny = oy * (0.64f * arch + 0.16f) + by * (u * 0.78f)
                    val lnz = oz * (0.64f * arch + 0.16f) + bz * (u * 0.78f)

                    val wPt = BlossomUpperBodyBuilder.headLocalToWorld(lx, ly, lz)
                    val minWispZ = BlossomBodyBuilder.mattressSurfaceZ(wPt[1]) + 0.036f
                    if (wPt[2] < minWispZ) wPt[2] = minWispZ
                    val wN = BlossomUpperBodyBuilder.headNormalToWorld(lnx, lny, lnz)

                    val idx = (baseVert + r * wispCols + c) * stride
                    data[idx] = wPt[0]; data[idx + 1] = wPt[1]; data[idx + 2] = wPt[2]
                    data[idx + 3] = wN[0]; data[idx + 4] = wN[1]; data[idx + 5] = wN[2]
                    data[idx + 6] = t
                    data[idx + 7] = u01
                    // Deep inter-clump shadow on tucked sides & roots, bright ridge along center crest!
                    val sideOcclusion = 0.62f + 0.38f * arch
                    val rootOcclusion = 0.78f + 0.22f * smoothStep(0.0f, 0.34f, t)
                    data[idx + 8] = (clump.layerAo * sideOcclusion * rootOcclusion).coerceIn(0.42f, 1.0f)
                    data[idx + 9] = encodedSeed
                }
            }
        }

        mesh.setIndices(indices)
        mesh.commitVertices()
        return mesh
    }

    // -------------------------------------------------------------------------
    // 3. V4 SMOOTH PARAMETRIC 3D UPPER & LOWER EYELID RIM COLLAR
    //    Eliminates diagonal head-grid eyelid aliasing; gives real rounded 3D
    //    tarsal thickness, moist pink inner waterline & inner-canthus caruncle!
    // -------------------------------------------------------------------------
    private fun evaluateEyelidRimPointLocal(
        side: Float,
        isUpper: Boolean,
        eyeU: Float,
        v: Float, // 0=tucked moist inner waterline -> 0.32=tarsal rim crest -> 1.0=outer skin blend
        closedPose: Boolean,
        eyeCenterZ: Float = V4_EYE_CENTER_Z,
        eyeRadius: Float = V4_EYE_RADIUS,
        v81RefinedWrap: Boolean = false,
        v82Seamless: Boolean = false,
        v83Anatomical: Boolean = false
    ): FloatArray {
        val eyeCx = side * V4_EYE_CENTER_X
        val eyeCy = V4_EYE_CENTER_Y
        val eyeCz = eyeCenterZ

        val maxU = if (v83Anatomical) 1.02f else if (v82Seamless) 1.03f else if (v81RefinedWrap) 1.04f else 1.02f
        val clampedU = eyeU.coerceIn(-maxU, maxU)
        val uUnit = clampedU.coerceIn(-1f, 1f)
        val upperY = BlossomUpperBodyBuilder.evaluateUpperLidY(
            uUnit,
            betaV82EyelidEyeIntegration = v82Seamless || v83Anatomical,
            betaV83AnatomicalFaceSculpt = v83Anatomical
        )
        val lowerY = BlossomUpperBodyBuilder.evaluateLowerLidY(
            uUnit,
            betaV82EyelidEyeIntegration = v82Seamless || v83Anatomical,
            betaV83AnatomicalFaceSculpt = v83Anatomical
        )
        val seamY = lowerY + 0.002f

        val eyeHalfW = if (v83Anatomical) BlossomUpperBodyBuilder.V83_EYE_HALF_W else 0.126f
        val lx = side * (V4_EYE_CENTER_X + clampedU * eyeHalfW)
        val cornerTaper = smoothStep(maxU + 0.01f, 0.72f, abs(clampedU))

        // Vertical offset across eyelid thickness from inner waterline (v=0) -> outer lid fold (v=1)
        val thickSpan = if (v83Anatomical) {
            if (isUpper) {
                if (closedPose) 0.022f else 0.022f
            } else {
                0.014f
            } * (0.36f + 0.64f * cornerTaper)
        } else if (v82Seamless) {
            if (isUpper) {
                if (closedPose) 0.023f else 0.026f
            } else {
                0.020f
            } * (0.34f + 0.66f * cornerTaper)
        } else if (v81RefinedWrap) {
            if (isUpper) {
                if (closedPose) 0.025f else 0.032f
            } else {
                0.025f
            } * (0.42f + 0.58f * cornerTaper)
        } else {
            if (isUpper) {
                if (closedPose) 0.022f else 0.026f
            } else {
                0.021f
            } * (0.36f + 0.64f * cornerTaper)
        }

        val baseMarginY = if (isUpper) {
            if (closedPose) {
                if (v83Anatomical) seamY - 0.0025f else seamY + 0.0005f
            } else upperY
        } else {
            lowerY
        }
        val dirY = if (isUpper) 1f else -1f
        // Slight inward curl at v=0 (waterline hugs the eyeball surface), then sweeps outward onto tarsal lid skin
        val yCurve = if (v < 0.25f) {
            val tIn = v / 0.25f
            -(if (v83Anatomical) 0.0026f else if (v82Seamless) 0.0032f else if (v81RefinedWrap) 0.0042f else 0.0038f) * (1f - tIn) * cornerTaper
        } else {
            val tOut = (v - 0.25f) / 0.75f
            thickSpan * (tOut * tOut * 0.35f + tOut * 0.65f)
        }
        val ly = baseMarginY + dirY * yCurve

        // Wrap smoothly around the eyeball sphere with flush anatomical tarsal integration (v83 blends invisibly with zero pale rim!)
        val dxE = lx - eyeCx
        val dyE = ly - eyeCy
        val rad2 = dxE * dxE + dyE * dyE
        val maxR = eyeRadius + (if (v83Anatomical) 0.0142f else if (v82Seamless) 0.0158f else if (v81RefinedWrap) 0.024f else 0.026f)
        val safeRad2 = rad2.coerceAtMost(maxR * maxR - 0.0004f)
        val baseSphZ = eyeCz + sqrt((maxR * maxR - safeRad2).coerceAtLeast(0.0004f))

        // Rounded 3D cross-section:
        // v=0.00 -> tucked cleanly against cornea/sclera
        // v=0.34 -> sleek natural tarsal lid wrap (zero puffy white ledge on lower lid!)
        // v=0.68 -> smooth eyelid cushion
        // v=1.00 -> feathers seamlessly beneath surrounding orbital lid skin (strictly outside eyeball sphere!)
        val lipBump = sin(smoothStep(0.0f, 0.88f, v) * PI.toFloat()) *
            (if (v83Anatomical) (if (isUpper) 0.0038f else 0.0012f) else if (v82Seamless) 0.0092f else if (v81RefinedWrap) 0.0155f else 0.014f) *
            (if (v83Anatomical) (0.38f + 0.62f * cornerTaper) else if (v82Seamless) (0.36f + 0.64f * cornerTaper) else (0.48f + 0.52f * cornerTaper))
        val edgeRecess = if (v83Anatomical) {
            -0.0065f * (1f - smoothStep(0.0f, 0.24f, v)) - 0.0124f * smoothStep(0.52f, 1.0f, v)
        } else if (v82Seamless) {
            -0.0105f * (1f - smoothStep(0.0f, 0.24f, v)) - 0.0168f * smoothStep(0.64f, 1.0f, v)
        } else if (v81RefinedWrap) {
            -0.0145f * (1f - smoothStep(0.0f, 0.22f, v)) - 0.0135f * smoothStep(0.72f, 1.0f, v)
        } else {
            -0.014f * (1f - smoothStep(0.0f, 0.24f, v)) - 0.011f * smoothStep(0.74f, 1.0f, v)
        }
        val lz = baseSphZ + lipBump + edgeRecess - (
            if (v83Anatomical) (if (isUpper) 0.0005f else 0.0014f)
            else if (v82Seamless) (if (isUpper) 0.0010f else 0.0032f)
            else (if (isUpper) 0.002f else 0.004f)
            )

        return floatArrayOf(lx, ly, lz)
    }

    fun buildBlossomEyelidRimsMesh(
        eyeCenterZ: Float = V4_EYE_CENTER_Z,
        eyeRadius: Float = V4_EYE_RADIUS,
        v81RefinedWrap: Boolean = false,
        v82Seamless: Boolean = false,
        v83Anatomical: Boolean = false
    ): DynamicGlMesh {
        val vertsPerStrip = LID_RIM_COLS * LID_RIM_ROWS
        val trisPerStrip = (LID_RIM_COLS - 1) * (LID_RIM_ROWS - 1) * 6
        val mesh = DynamicGlMesh(vertsPerStrip * 4, trisPerStrip * 4)
        val indices = ShortArray(trisPerStrip * 4)
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        data class RimStripCfg(val side: Float, val isUpper: Boolean)
        val strips = listOf(
            RimStripCfg(-1f, true),
            RimStripCfg(+1f, true),
            RimStripCfg(-1f, false),
            RimStripCfg(+1f, false)
        )

        var idxOut = 0
        for ((stripIdx, cfg) in strips.withIndex()) {
            val baseVert = stripIdx * vertsPerStrip
            val localGrid = Array(LID_RIM_ROWS) { Array(LID_RIM_COLS) { FloatArray(3) } }

            val maxU = if (v83Anatomical) 1.02f else if (v82Seamless) 1.03f else if (v81RefinedWrap) 1.04f else 1.02f
            for (r in 0 until LID_RIM_ROWS) {
                val v = r.toFloat() / (LID_RIM_ROWS - 1)
                for (c in 0 until LID_RIM_COLS) {
                    val u01 = c.toFloat() / (LID_RIM_COLS - 1)
                    val eyeU = -maxU + (2f * maxU) * u01
                    localGrid[r][c] = evaluateEyelidRimPointLocal(
                        side = cfg.side,
                        isUpper = cfg.isUpper,
                        eyeU = eyeU,
                        v = v,
                        closedPose = false,
                        eyeCenterZ = eyeCenterZ,
                        eyeRadius = eyeRadius,
                        v81RefinedWrap = v81RefinedWrap,
                        v82Seamless = v82Seamless,
                        v83Anatomical = v83Anatomical
                    )
                }
            }

            // Guarantee strictly outward CCW winding aligned with anterior +Z face normal
            val p00 = localGrid[1][LID_RIM_COLS / 2]
            val p10 = localGrid[1][LID_RIM_COLS / 2 + 1]
            val p01 = localGrid[2][LID_RIM_COLS / 2]
            val eCx = p10[0] - p00[0]; val eCy = p10[1] - p00[1]; val eCz = p10[2] - p00[2]
            val eRx = p01[0] - p00[0]; val eRy = p01[1] - p00[1]; val eRz = p01[2] - p00[2]
            val crossZ = eCx * eRy - eCy * eRx
            val flipWinding = crossZ < 0f

            for (r in 0 until LID_RIM_ROWS - 1) {
                for (c in 0 until LID_RIM_COLS - 1) {
                    val i0 = (baseVert + r * LID_RIM_COLS + c).toShort()
                    val i1 = (baseVert + r * LID_RIM_COLS + c + 1).toShort()
                    val i2 = (baseVert + (r + 1) * LID_RIM_COLS + c).toShort()
                    val i3 = (baseVert + (r + 1) * LID_RIM_COLS + c + 1).toShort()
                    if (!flipWinding) {
                        indices[idxOut++] = i0; indices[idxOut++] = i1; indices[idxOut++] = i2
                        indices[idxOut++] = i1; indices[idxOut++] = i3; indices[idxOut++] = i2
                    } else {
                        indices[idxOut++] = i0; indices[idxOut++] = i2; indices[idxOut++] = i1
                        indices[idxOut++] = i1; indices[idxOut++] = i2; indices[idxOut++] = i3
                    }
                }
            }

            for (r in 0 until LID_RIM_ROWS) {
                val v = r.toFloat() / (LID_RIM_ROWS - 1)
                val rPrev = max(0, r - 1)
                val rNext = min(LID_RIM_ROWS - 1, r + 1)
                for (c in 0 until LID_RIM_COLS) {
                    val u01 = c.toFloat() / (LID_RIM_COLS - 1)
                    val eyeU = -maxU + (2f * maxU) * u01
                    val cPrev = max(0, c - 1)
                    val cNext = min(LID_RIM_COLS - 1, c + 1)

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
                    if (v83Anatomical) {
                        // Soften harsh upward/downward rim normal tilt so the lower eyelid merges seamlessly into cheek skin (ZERO pale outline ring!)
                        nx = nx * 0.68f + cfg.side * 0.06f
                        ny = ny * (if (cfg.isUpper) 0.58f else 0.32f)
                        nz = nz * 0.68f + 0.38f
                    }
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                    nx /= nLen; ny /= nLen; nz /= nLen

                    val pt = localGrid[r][c]
                    val wPt = BlossomUpperBodyBuilder.headLocalToWorld(pt[0], pt[1], pt[2])
                    val wN = BlossomUpperBodyBuilder.headNormalToWorld(nx, ny, nz)

                    // Material attributes for Pass A skin shader:
                    // v82/v83 tone down waterline wetness/mucosa drastically so rims blend organically like living lid skin (ZERO pale glossy outline!)
                    val innerWaterline = (1f - smoothStep(0.04f, 0.30f, v)) * smoothStep(1.01f, 0.56f, abs(eyeU))
                    val caruncle = (1f - smoothStep(-1.04f, -0.80f, eyeU)) * (1f - smoothStep(0.08f, 0.48f, v))
                    val upperTightline = if (cfg.isUpper) {
                        exp(-((v - (if (v83Anatomical) 0.22f else if (v82Seamless) 0.28f else 0.34f)) / (if (v83Anatomical) 0.16f else if (v82Seamless) 0.16f else 0.14f)).let { it * it }) *
                            smoothStep(if (v83Anatomical) 1.00f else 0.98f, if (v83Anatomical) 0.26f else 0.44f, abs(eyeU))
                    } else if (v83Anatomical) {
                        // Soft natural lower lash-root shadow eliminating pale lower-lid highlight rim
                        exp(-((v - 0.20f) / 0.16f).let { it * it }) * smoothStep(0.92f, 0.20f, abs(eyeU)) * 0.26f
                    } else if (v82Seamless) {
                        // Ultra-subtle soft lower lash root shadow for integrated lower lid
                        exp(-((v - 0.24f) / 0.14f).let { it * it }) * smoothStep(0.86f, 0.26f, abs(eyeU)) * 0.22f
                    } else {
                        0f
                    }
                    val mucosa = if (v83Anatomical) {
                        (innerWaterline * (if (cfg.isUpper) 0.06f else 0.04f) + caruncle * 0.16f).coerceIn(0f, 0.18f)
                    } else if (v82Seamless) {
                        (innerWaterline * 0.16f + caruncle * 0.28f).coerceIn(0f, 0.34f)
                    } else {
                        (innerWaterline * (if (v81RefinedWrap) 0.48f else 0.52f) + caruncle * 0.44f).coerceIn(0f, 0.64f)
                    }
                    val wetness = if (v83Anatomical) {
                        (0.015f + innerWaterline * (if (cfg.isUpper) 0.020f else 0.014f) + caruncle * 0.028f).coerceIn(0.014f, 0.050f)
                    } else if (v82Seamless) {
                        (0.026f + innerWaterline * 0.052f + caruncle * 0.060f).coerceIn(0.024f, 0.095f)
                    } else {
                        (0.032f + innerWaterline * 0.24f + caruncle * 0.18f).coerceIn(0.028f, 0.32f)
                    }
                    val ao = if (v83Anatomical) {
                        ((if (cfg.isUpper) 0.93f else 0.96f) - innerWaterline * (if (cfg.isUpper) 0.16f else 0.10f) - upperTightline * 0.58f).coerceIn(0.26f, 0.98f)
                    } else if (v82Seamless) {
                        (0.96f - innerWaterline * 0.12f - upperTightline * 0.46f).coerceIn(0.36f, 1.0f)
                    } else {
                        (0.94f - innerWaterline * 0.18f - upperTightline * (if (v81RefinedWrap) 0.40f else 0.46f)).coerceIn(0.32f, 1.0f)
                    }
                    val pigment = if (v83Anatomical) {
                        (0.008f + upperTightline * 0.85f).coerceIn(0f, 0.88f)
                    } else if (v82Seamless) {
                        (0.008f + upperTightline * 0.78f).coerceIn(0f, 0.84f)
                    } else {
                        (0.008f + upperTightline * (if (v81RefinedWrap) 0.72f else 0.80f)).coerceIn(0f, 0.88f)
                    }

                    val idx = (baseVert + r * LID_RIM_COLS + c) * stride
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

    /**
     * Precomputes exact blink-closed positions & normals for [buildBlossomEyelidRimsMesh] plus
     * per-vertex side/upper flags so [BlossomUpperBodyBuilder.applyHeadTurn] animates the smooth
     * 3D eyelid rims in 100% lockstep with head blink, wink, upward gaze lift, and head rotation.
     */
    fun buildEyelidRimsClosedPose(
        eyelidRimsMesh: DynamicGlMesh,
        eyeCenterZ: Float = V4_EYE_CENTER_Z,
        eyeRadius: Float = V4_EYE_RADIUS,
        v81RefinedWrap: Boolean = false,
        v82Seamless: Boolean = false,
        v83Anatomical: Boolean = false
    ): Triple<FloatArray, BooleanArray, BooleanArray> {
        val vCount = eyelidRimsMesh.vertexCount
        val closed = FloatArray(vCount * 6)
        val isRight = BooleanArray(vCount)
        val isUpperArr = BooleanArray(vCount)
        val vertsPerStrip = LID_RIM_COLS * LID_RIM_ROWS
        val idxBuf = eyelidRimsMesh.indexBuffer
        val maxU = if (v83Anatomical) 1.02f else if (v82Seamless) 1.03f else if (v81RefinedWrap) 1.04f else 1.02f

        for (stripIdx in 0 until 4) {
            val baseVert = stripIdx * vertsPerStrip
            if (baseVert + vertsPerStrip > vCount) break
            val side = if (stripIdx == 1 || stripIdx == 3) 1f else -1f
            val isUpper = stripIdx < 2
            val closedGrid = Array(LID_RIM_ROWS) { Array(LID_RIM_COLS) { FloatArray(3) } }

            for (r in 0 until LID_RIM_ROWS) {
                val v = r.toFloat() / (LID_RIM_ROWS - 1)
                for (c in 0 until LID_RIM_COLS) {
                    val u01 = c.toFloat() / (LID_RIM_COLS - 1)
                    val eyeU = -maxU + (2f * maxU) * u01
                    closedGrid[r][c] = evaluateEyelidRimPointLocal(
                        side = side,
                        isUpper = isUpper,
                        eyeU = eyeU,
                        v = v,
                        closedPose = true,
                        eyeCenterZ = eyeCenterZ,
                        eyeRadius = eyeRadius,
                        v81RefinedWrap = v81RefinedWrap,
                        v82Seamless = v82Seamless,
                        v83Anatomical = v83Anatomical
                    )
                }
            }

            val stripFirstIdx = stripIdx * (LID_RIM_ROWS - 1) * (LID_RIM_COLS - 1) * 6
            val secondVert = idxBuf.get(stripFirstIdx + 1).toInt() and 0xFFFF
            val stripFlipWinding = secondVert != (baseVert + 1)

            for (r in 0 until LID_RIM_ROWS) {
                val rPrev = max(0, r - 1)
                val rNext = min(LID_RIM_ROWS - 1, r + 1)
                for (c in 0 until LID_RIM_COLS) {
                    val cPrev = max(0, c - 1)
                    val cNext = min(LID_RIM_COLS - 1, c + 1)
                    val pL = closedGrid[r][cPrev]; val pR = closedGrid[r][cNext]
                    val pD = closedGrid[rPrev][c]; val pU = closedGrid[rNext][c]
                    val dcx = pR[0] - pL[0]; val dcy = pR[1] - pL[1]; val dcz = pR[2] - pL[2]
                    val drx = pU[0] - pD[0]; val dry = pU[1] - pD[1]; val drz = pU[2] - pD[2]
                    var nx = dcy * drz - dcz * dry
                    var ny = dcz * drx - dcx * drz
                    var nz = dcx * dry - dcy * drx
                    if (stripFlipWinding) {
                        nx = -nx; ny = -ny; nz = -nz
                    }
                    val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                    nx /= nLen; ny /= nLen; nz /= nLen

                    val vIdx = baseVert + r * LID_RIM_COLS + c
                    val pt = closedGrid[r][c]
                    val wPt = BlossomUpperBodyBuilder.headLocalToWorld(pt[0], pt[1], pt[2])
                    val wN = BlossomUpperBodyBuilder.headNormalToWorld(nx, ny, nz)
                    val d = vIdx * 6
                    closed[d] = wPt[0]; closed[d + 1] = wPt[1]; closed[d + 2] = wPt[2]
                    closed[d + 3] = wN[0]; closed[d + 4] = wN[1]; closed[d + 5] = wN[2]
                    isRight[vIdx] = side > 0f
                    isUpperArr[vIdx] = isUpper
                }
            }
        }
        return Triple(closed, isRight, isUpperArr)
    }

    // -------------------------------------------------------------------------
    // 4. V4 PROCEDURAL 3D MOUTH INTERIOR (ORAL VAULT, UPPER/LOWER TEETH & GUMS, 3D TONGUE)
    //    All vertices sit strictly recessed behind closed lips (lz <= 0.594f) so closed mouth
    //    has ZERO poke-through. Lower teeth & tongue rotate cleanly around TMJ jaw pivot!
    //    vMat.w encodes part ID for Pass H (uMaterialType > 6.5):
    //      0.0 = deep moist oral vault
    //      1.0 = upper/lower sculpted teeth & pink gumline
    //      2.0 = moist 3D convex pink tongue with median sulcus
    // -------------------------------------------------------------------------
    data class MouthInteriorBuildResult(
        val mesh: DynamicGlMesh,
        val jawWeights: FloatArray // 0.0 = skull-fixed (vault & upper teeth), 0.88..1.0 = hinged lower jaw (lower teeth & tongue)
    )

    fun buildBlossomMouthInteriorMesh(
        classicPlacement: Boolean = false,
        v82IntegratedMouth: Boolean = false,
        v83AlignedMouth: Boolean = false
    ): MouthInteriorBuildResult {
        val vaultCols = 16; val vaultRows = 12
        val upperCols = 34; val upperRows = 8
        val lowerCols = 32; val lowerRows = 8
        val tongueCols = 20; val tongueRows = 14
        val useV82Mouth = v82IntegratedMouth || v83AlignedMouth
        val yShift = if (v83AlignedMouth) 0.006f else 0f
        val xArchScale = if (v83AlignedMouth) 0.96f else 1.0f
        // v82/v83 Integrated Mouth seating: places upper teeth (lz ~ 0.638), moist 3D tongue (lz ~ 0.568),
        // and warm dark oral vault (lz ~ 0.395..0.490) cleanly inside the deepened oral cavity with ZERO corner poke-through!
        val zShift = if (useV82Mouth) 0.042f else if (classicPlacement) 0.036f else 0f

        val vVault = vaultCols * vaultRows
        val vUpper = upperCols * upperRows
        val vLower = lowerCols * lowerRows
        val vTongue = tongueCols * tongueRows

        val tVault = (vaultCols - 1) * (vaultRows - 1) * 6
        val tUpper = (upperCols - 1) * (upperRows - 1) * 6
        val tLower = (lowerCols - 1) * (lowerRows - 1) * 6
        val tTongue = (tongueCols - 1) * (tongueRows - 1) * 6

        val totalVerts = vVault + vUpper + vLower + vTongue
        val totalIndices = tVault + tUpper + tLower + tTongue
        val mesh = DynamicGlMesh(totalVerts, totalIndices)
        val indices = ShortArray(totalIndices)
        val data = mesh.vertexData
        val jawWeights = FloatArray(totalVerts)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        var idxOut = 0

        fun emitPart(
            baseVert: Int,
            cols: Int,
            rows: Int,
            grid: Array<Array<FloatArray>>,
            mat0: Array<FloatArray>,
            mat1: Array<FloatArray>,
            mat2: Array<FloatArray>,
            mat3: Float,
            jawW: Float,
            desiredOutDir: FloatArray
        ) {
            val midR = rows / 2
            val midC = cols / 2
            val p00 = grid[midR][midC]
            val p10 = grid[midR][(midC + 1).coerceAtMost(cols - 1)]
            val p01 = grid[(midR + 1).coerceAtMost(rows - 1)][midC]
            val eCx = p10[0] - p00[0]; val eCy = p10[1] - p00[1]; val eCz = p10[2] - p00[2]
            val eRx = p01[0] - p00[0]; val eRy = p01[1] - p00[1]; val eRz = p01[2] - p00[2]
            val cx = eCy * eRz - eCz * eRy
            val cy = eCz * eRx - eCx * eRz
            val cz = eCx * eRy - eCy * eRx
            val flipWinding = (cx * desiredOutDir[0] + cy * desiredOutDir[1] + cz * desiredOutDir[2]) < 0f

            for (r in 0 until rows - 1) {
                for (c in 0 until cols - 1) {
                    val i0 = (baseVert + r * cols + c).toShort()
                    val i1 = (baseVert + r * cols + c + 1).toShort()
                    val i2 = (baseVert + (r + 1) * cols + c).toShort()
                    val i3 = (baseVert + (r + 1) * cols + c + 1).toShort()
                    if (!flipWinding) {
                        indices[idxOut++] = i0; indices[idxOut++] = i1; indices[idxOut++] = i2
                        indices[idxOut++] = i1; indices[idxOut++] = i3; indices[idxOut++] = i2
                    } else {
                        indices[idxOut++] = i0; indices[idxOut++] = i2; indices[idxOut++] = i1
                        indices[idxOut++] = i1; indices[idxOut++] = i2; indices[idxOut++] = i3
                    }
                }
            }

            for (r in 0 until rows) {
                val rPrev = max(0, r - 1)
                val rNext = min(rows - 1, r + 1)
                for (c in 0 until cols) {
                    val cPrev = max(0, c - 1)
                    val cNext = min(cols - 1, c + 1)
                    val pL = grid[r][cPrev]; val pR = grid[r][cNext]
                    val pD = grid[rPrev][c]; val pU = grid[rNext][c]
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

                    val pt = grid[r][c]
                    val wPt = BlossomUpperBodyBuilder.headLocalToWorld(pt[0], pt[1], pt[2])
                    val wN = BlossomUpperBodyBuilder.headNormalToWorld(nx, ny, nz)
                    val vIdx = baseVert + r * cols + c
                    val dst = vIdx * stride
                    data[dst] = wPt[0]; data[dst + 1] = wPt[1]; data[dst + 2] = wPt[2]
                    data[dst + 3] = wN[0]; data[dst + 4] = wN[1]; data[dst + 5] = wN[2]
                    data[dst + 6] = mat0[r][c]
                    data[dst + 7] = mat1[r][c]
                    data[dst + 8] = mat2[r][c]
                    data[dst + 9] = mat3
                    jawWeights[vIdx] = jawW
                }
            }
        }

        // --- Part 1: Dark Recessed Oral Vault (back wall + palate + floor pocket) ---
        val vaultGrid = Array(vaultRows) { Array(vaultCols) { FloatArray(3) } }
        val vaultM0 = Array(vaultRows) { FloatArray(vaultCols) }
        val vaultM1 = Array(vaultRows) { FloatArray(vaultCols) }
        val vaultM2 = Array(vaultRows) { FloatArray(vaultCols) }
        for (r in 0 until vaultRows) {
            val v = r.toFloat() / (vaultRows - 1) // 0=bottom -> 1=top
            val yNorm = v * 2f - 1f
            for (c in 0 until vaultCols) {
                val u = c.toFloat() / (vaultCols - 1) // 0=left -> 1=right
                val xNorm = u * 2f - 1f
                val rad2 = (xNorm * xNorm + yNorm * yNorm).coerceAtMost(1.4f)
                val ovalXMod = if (v83AlignedMouth) (0.64f + 0.36f * cos(yNorm * 1.25f)) else 1.0f
                val lx = xNorm * (if (v83AlignedMouth) 0.130f else if (useV82Mouth) 0.168f else 0.190f) * xArchScale * ovalXMod
                val ly = (if (v83AlignedMouth) -0.466f else if (useV82Mouth) -0.458f else -0.455f) + yShift +
                    yNorm * (if (v83AlignedMouth) 0.092f else if (useV82Mouth) 0.110f else 0.118f)
                val lz = (if (v83AlignedMouth) 0.305f else if (useV82Mouth) 0.415f else 0.305f) + zShift +
                    (if (v83AlignedMouth) 0.095f else if (useV82Mouth) 0.135f else 0.240f) * smoothStep(0.20f, 1.15f, sqrt(rad2))
                vaultGrid[r][c] = floatArrayOf(lx, ly, lz)
                vaultM0[r][c] = v
                vaultM1[r][c] = u
                vaultM2[r][c] = if (v83AlignedMouth) {
                    (0.32f + 0.26f * smoothStep(0.30f, 1.0f, sqrt(rad2))).coerceIn(0.30f, 0.62f)
                } else {
                    (0.12f + 0.28f * smoothStep(0.35f, 1.0f, sqrt(rad2))).coerceIn(0.10f, 0.45f)
                }
            }
        }
        emitPart(0, vaultCols, vaultRows, vaultGrid, vaultM0, vaultM1, vaultM2, 0.0f, 0.0f, floatArrayOf(0f, 0f, 1f))

        // --- Part 2: Upper Curved Dental Arch (10 sculpted teeth + soft pink upper gumline) ---
        val upperGrid = Array(upperRows) { Array(upperCols) { FloatArray(3) } }
        val upperM0 = Array(upperRows) { FloatArray(upperCols) } // 0=gum root -> 1=incisal biting edge
        val upperM1 = Array(upperRows) { FloatArray(upperCols) } // normalized arch u for tooth spacing
        val upperM2 = Array(upperRows) { FloatArray(upperCols) } // AO
        for (r in 0 until upperRows) {
            val v = r.toFloat() / (upperRows - 1) // 0=upper gum top -> 1=biting tip edge
            for (c in 0 until upperCols) {
                val u = c.toFloat() / (upperCols - 1)
                val uS = u * 2f - 1f // -1..+1 across arch
                val archAng = uS * 1.18f // curved horseshoe dental arch
                val archRx = (if (v83AlignedMouth) 0.138f else 0.148f) * xArchScale
                val archRz = 0.140f

                // Individual sculpted tooth scalloping (10 visible anterior/premolar teeth)
                val toothPhase = (uS * 5.0f) // -5..+5 (0 = central midline gap between the 2 front incisors)
                val inTooth = abs(toothPhase - kotlin.math.floor(toothPhase + 0.5f)) * 2f // 0=tooth center, 1=interdental groove
                val toothCrownW = smoothStep(0.20f, 0.46f, v)
                // v83 uses subtle, refined porcelain-smooth embrasures (eliminating chunky ribbed piano-key ridges!)
                val interdentalGroove = (if (v83AlignedMouth) -0.0024f else -0.0058f) * smoothStep(if (v83AlignedMouth) 0.66f else 0.62f, 1.0f, inTooth) * toothCrownW
                // Subtle natural central incisor prominence & rounded biting edge curve
                val centralBoost = (if (v83AlignedMouth) 0.0040f else 0.0045f) * exp(-((uS / 0.24f).let { it * it })) * smoothStep(0.55f, 1.0f, v)
                val toothConvexZ = (if (v83AlignedMouth) 0.0030f else 0.0042f) * (1f - inTooth * inTooth) * sin(smoothStep(0.22f, 1.0f, v) * PI.toFloat())
                val tipTuckZ = (if (v83AlignedMouth) -0.0052f else -0.0065f) * smoothStep(0.76f, 1.0f, v)

                val lx = sin(archAng) * archRx
                // v83 seats upper dental arch strictly BEHIND the plump upper lip (max lz ~ 0.586 << upper lip lz ~ 0.668!)
                val baseLz = (if (v83AlignedMouth) 0.418f else 0.452f) + zShift + cos(archAng) * (if (v83AlignedMouth) 0.126f else archRz)
                val lz = baseLz + toothConvexZ + interdentalGroove + tipTuckZ

                // v83 hides upper gums cleanly under the lifted upper lip so ONLY neat white incisal tips peek when open!
                val gumTopY = (if (v83AlignedMouth) -0.366f else if (useV82Mouth) -0.386f else -0.378f) + yShift + (if (v83AlignedMouth) 0.008f else 0.010f) * uS * uS
                val toothLen = (if (v83AlignedMouth) 0.064f else if (useV82Mouth) 0.058f else 0.056f) + centralBoost - 0.009f * uS * uS -
                    (if (v83AlignedMouth) 0.0025f else 0.004f) * smoothStep(0.72f, 1.0f, inTooth) * smoothStep(0.70f, 1.0f, v)
                val ly = gumTopY - v * toothLen

                upperGrid[r][c] = floatArrayOf(lx, ly, lz)
                upperM0[r][c] = v
                upperM1[r][c] = inTooth
                val archAo = if (v83AlignedMouth) {
                    (0.97f - 0.26f * uS * uS - 0.07f * smoothStep(0.72f, 1.0f, inTooth) * toothCrownW).coerceIn(0.56f, 1.0f)
                } else {
                    (0.94f - 0.36f * uS * uS - 0.16f * smoothStep(0.68f, 1.0f, inTooth) * toothCrownW).coerceIn(0.36f, 1.0f)
                }
                upperM2[r][c] = archAo
            }
        }
        emitPart(vVault, upperCols, upperRows, upperGrid, upperM0, upperM1, upperM2, 1.0f, 0.0f, floatArrayOf(0f, 0f, 1f))

        // --- Part 3: Lower Curved Dental Arch (moves smoothly with hinged TMJ jaw!) ---
        val lowerGrid = Array(lowerRows) { Array(lowerCols) { FloatArray(3) } }
        val lowerM0 = Array(lowerRows) { FloatArray(lowerCols) } // 0=lower gum base -> 1=biting tip edge
        val lowerM1 = Array(lowerRows) { FloatArray(lowerCols) }
        val lowerM2 = Array(lowerRows) { FloatArray(lowerCols) }
        for (r in 0 until lowerRows) {
            val v = r.toFloat() / (lowerRows - 1) // 0=lower gum bottom -> 1=upper biting tip
            for (c in 0 until lowerCols) {
                val u = c.toFloat() / (lowerCols - 1)
                val uS = u * 2f - 1f
                val archAng = uS * 1.15f
                val archRx = (if (v83AlignedMouth) 0.126f else 0.138f) * xArchScale
                val archRz = if (v83AlignedMouth) 0.110f else 0.132f

                val toothPhase = uS * 5.0f
                val inTooth = abs(toothPhase - kotlin.math.floor(toothPhase + 0.5f)) * 2f
                val toothCrownW = smoothStep(0.22f, 0.48f, v)
                val interdentalGroove = (if (v83AlignedMouth) -0.0022f else -0.0048f) * smoothStep(0.66f, 1.0f, inTooth) * toothCrownW
                val toothConvexZ = (if (v83AlignedMouth) 0.0024f else 0.0036f) * (1f - inTooth * inTooth) * sin(smoothStep(0.22f, 1.0f, v) * PI.toFloat())
                val tipTuckZ = -0.0050f * smoothStep(0.76f, 1.0f, v)

                val lx = sin(archAng) * archRx
                val baseLz = (if (v83AlignedMouth) 0.368f else 0.444f) + zShift + cos(archAng) * (if (v83AlignedMouth) 0.110f else archRz)
                val lz = baseLz + toothConvexZ + interdentalGroove + tipTuckZ

                val gumBotY = (if (v83AlignedMouth) -0.556f else -0.494f) + yShift + 0.010f * uS * uS
                val toothLen = (if (v83AlignedMouth) 0.034f else 0.048f) - 0.006f * uS * uS
                val ly = gumBotY + v * toothLen

                lowerGrid[r][c] = floatArrayOf(lx, ly, lz)
                lowerM0[r][c] = v
                lowerM1[r][c] = inTooth
                lowerM2[r][c] = (if (v83AlignedMouth) {
                    (0.72f - 0.28f * uS * uS - 0.08f * smoothStep(0.70f, 1.0f, inTooth) * toothCrownW).coerceIn(0.36f, 0.78f)
                } else {
                    (0.86f - 0.36f * uS * uS - 0.14f * smoothStep(0.68f, 1.0f, inTooth) * toothCrownW).coerceIn(0.32f, 0.94f)
                })
            }
        }
        emitPart(vVault + vUpper, lowerCols, lowerRows, lowerGrid, lowerM0, lowerM1, lowerM2, 1.0f, 1.0f, floatArrayOf(0f, 0f, 1f))

        // --- Part 4: Sculpted 3D Moist Pink Tongue (convex dorsal surface + central sulcus, seated naturally on oral floor!) ---
        val tongueGrid = Array(tongueRows) { Array(tongueCols) { FloatArray(3) } }
        val tongueM0 = Array(tongueRows) { FloatArray(tongueCols) } // 0=back -> 1=front tip
        val tongueM1 = Array(tongueRows) { FloatArray(tongueCols) } // lateral u
        val tongueM2 = Array(tongueRows) { FloatArray(tongueCols) } // AO
        for (r in 0 until tongueRows) {
            val tLen = r.toFloat() / (tongueRows - 1) // 0=deep posterior base -> 1=rounded anterior tip
            val halfW = (if (v83AlignedMouth) 0.124f else if (useV82Mouth) 0.120f else 0.116f) * xArchScale * (1f - (if (v83AlignedMouth) 0.40f else 0.50f) * smoothStep(0.42f, 1.0f, tLen)) *
                (0.82f + 0.18f * sin(tLen * PI.toFloat()))
            // v83 seats tongue cleanly behind lower lip & upper teeth (max lz ~ 0.488 open << open lower lip 0.635!)
            val centerZ = (if (v83AlignedMouth) 0.318f else if (useV82Mouth) 0.368f else 0.340f) + zShift + tLen * (if (v83AlignedMouth) 0.170f else if (useV82Mouth) 0.205f else 0.218f)
            val centerY = (if (v83AlignedMouth) -0.472f else if (useV82Mouth) -0.448f else -0.452f) + yShift - (if (v83AlignedMouth) 0.014f else 0.014f) * smoothStep(0.42f, 1.0f, tLen)
            for (c in 0 until tongueCols) {
                val u = c.toFloat() / (tongueCols - 1)
                val uS = u * 2f - 1f // -1..+1 across width
                val dome = cos(uS * (PI.toFloat() * 0.5f))
                val sulcus = -0.0080f * exp(-((uS / 0.24f).let { it * it })) * (1f - 0.45f * smoothStep(0.75f, 1.0f, tLen))
                val tipRound = (1f - smoothStep(0.80f, 1.0f, tLen))
                val lx = uS * halfW
                val ly = centerY + ((if (v83AlignedMouth) 0.023f else if (useV82Mouth) 0.028f else 0.024f) * dome + sulcus) * (0.35f + 0.65f * tipRound) - 0.012f * (1f - dome)
                val lz = centerZ - 0.022f * uS * uS * smoothStep(0.55f, 1.0f, tLen)

                tongueGrid[r][c] = floatArrayOf(lx, ly, lz)
                tongueM0[r][c] = tLen
                tongueM1[r][c] = u
                val sulcusAo = 1f - 0.16f * exp(-((uS / 0.22f).let { it * it }))
                val depthAo = (if (v83AlignedMouth) 0.54f else if (useV82Mouth) 0.50f else 0.42f) + 0.42f * smoothStep(0.05f, 0.85f, tLen)
                tongueM2[r][c] = (depthAo * sulcusAo * (0.78f + 0.22f * dome)).coerceIn(0.36f, 0.96f)
            }
        }
        val tongueJawW = if (v83AlignedMouth) 0.80f else if (useV82Mouth) 0.78f else 0.88f
        emitPart(vVault + vUpper + vLower, tongueCols, tongueRows, tongueGrid, tongueM0, tongueM1, tongueM2, 2.0f, tongueJawW, floatArrayOf(0f, 0.85f, 0.52f))

        mesh.setIndices(indices)
        mesh.commitVertices()
        return MouthInteriorBuildResult(mesh = mesh, jawWeights = jawWeights)
    }

    /**
     * Precomputes exact hinged jaw-open positions & normals for [buildBlossomMouthInteriorMesh]
     * at `mouthOpen = 1.0f`, rotating lower dental arch & 3D tongue smoothly around the TMJ hinge.
     */
    fun buildMouthInteriorOpenPose(
        mouthMesh: DynamicGlMesh,
        jawWeights: FloatArray,
        v82IntegratedMouth: Boolean = false,
        v83AlignedMouth: Boolean = false
    ): FloatArray {
        val vCount = mouthMesh.vertexCount
        val out = FloatArray(vCount * 6)
        val src = mouthMesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val maxJawRad = if (v83AlignedMouth) V83_JAW_OPEN_MAX_RAD else if (v82IntegratedMouth) V82_JAW_OPEN_MAX_RAD else JAW_OPEN_MAX_RAD

        for (i in 0 until vCount) {
            val s = i * stride
            val d = i * 6
            val jw = jawWeights[i]
            if (jw <= 1e-4f) {
                out[d] = src[s]; out[d + 1] = src[s + 1]; out[d + 2] = src[s + 2]
                out[d + 3] = src[s + 3]; out[d + 4] = src[s + 4]; out[d + 5] = src[s + 5]
            } else {
                val ang = maxJawRad * jw
                val lp = BlossomUpperBodyBuilder.headWorldToLocal(src[s], src[s + 1], src[s + 2])
                val rp = rotateLocalAroundJawHinge(lp[0], lp[1], lp[2], ang)
                // Seat v83 tongue naturally on the lower oral floor strictly behind open lower lip with warm shadow gap below upper teeth!
                if (src[s + 9] > 1.5f) {
                    if (v83AlignedMouth) {
                        rp[1] += 0.010f
                        rp[2] += 0.022f
                    } else if (v82IntegratedMouth) {
                        rp[1] += 0.010f
                        rp[2] += 0.014f
                    } else {
                        rp[2] -= 0.012f
                    }
                }
                val wp = BlossomUpperBodyBuilder.headLocalToWorld(rp[0], rp[1], rp[2])

                // Rotate rest normal in head-local space around the same X hinge axis
                val wnx = src[s + 3]; val wny = src[s + 4]; val wnz = src[s + 5]
                val lny = wny * BlossomUpperBodyBuilder.COS_PITCH + wnz * BlossomUpperBodyBuilder.SIN_PITCH
                val lnz = -wny * BlossomUpperBodyBuilder.SIN_PITCH + wnz * BlossomUpperBodyBuilder.COS_PITCH
                val c = cos(ang); val sn = sin(ang)
                val rny = lny * c - lnz * sn
                val rnz = lny * sn + lnz * c
                val wN = BlossomUpperBodyBuilder.headNormalToWorld(wnx, rny, rnz)

                out[d] = wp[0]; out[d + 1] = wp[1]; out[d + 2] = wp[2]
                out[d + 3] = wN[0]; out[d + 4] = wN[1]; out[d + 5] = wN[2]
            }
        }
        return out
    }
}
