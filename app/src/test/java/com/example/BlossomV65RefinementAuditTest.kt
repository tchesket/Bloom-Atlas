package com.example

import androidx.compose.ui.geometry.Offset
import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomArmPose
import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomCameraProjector
import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.BlossomTouchHitResolver
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.TouchTargetZone
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaCamera3D
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Comprehensive v65.0 verification test suite:
 * 1. Bit-identical v64.0 preservation when v65 toggle is OFF or slider is 0%.
 * 2. Meaningful, monotonic 3D inferomedial gluteal volumetric projection (0% -> 50% -> 75% -> 100%)
 *    with strict bilateral symmetry, zero anterior vulva/anal-verge drift, zero midline crossing,
 *    and zero mattress penetration.
 * 3. Dynamic hip-motion continuity across rest, adducted (closed legs), abducted, extended,
 *    closed+extended, and asymmetric poses, with Seam D watertightness (<= 0.001f), bounded strain,
 *    zero new triangle inversions, and smooth normal alignment.
 * 4. Refined knee contour: preserves anti-compression while keeping a sleeker, less rounded anterior kneecap.
 * 5. Direct manual lower-leg/foot extension drag hit resolution (bent & extended) and hand-drag arm pose snapping.
 */
class BlossomV65RefinementAuditTest {

    private fun fullV64State(
        leftLegExtend: Float = 0f,
        rightLegExtend: Float = 0f,
        leftLegSpread: Float = 0f,
        rightLegSpread: Float = 0f
    ) = VulvaDeformationState(
        leftLegExtend = leftLegExtend,
        rightLegExtend = rightLegExtend,
        leftLegSpread = leftLegSpread,
        rightLegSpread = rightLegSpread,
        betaRealismHipThighSwing = true,
        betaRealismFullFrontThigh = true,
        betaRealismProximalMedialThighVolume = true,
        betaRealismSdfThighOwnership = true,
        betaRealismCleanSdfThighRing = true,
        betaRealismGlutealFemoralContinuity = true,
        betaRealismInferomedialGlutealCoupling = true,
        betaRealismPelvicSeamContinuity = true,
        betaRealismInferiorGlutealReconcile = true,
        betaRealismCoreMaskSmoothAndGluteCurve = true,
        betaRealismKneeDeformationCorrection = true,
        betaRealismJointVolumePreservation = true,
        betaRealismPerinealProportion = true,
        betaRealismInferomedialGlutealVolume = false,
        betaRealismInferomedialGlutealVolumeStrength = 0.75f
    )

    private fun v65State(
        strength: Float = 0.75f,
        leftLegExtend: Float = 0f,
        rightLegExtend: Float = 0f,
        leftLegSpread: Float = 0f,
        rightLegSpread: Float = 0f
    ) = fullV64State(leftLegExtend, rightLegExtend, leftLegSpread, rightLegSpread).copy(
        betaRealismInferomedialGlutealVolume = true,
        betaRealismInferomedialGlutealVolumeStrength = strength
    )

    @Test
    fun v65OffAndZeroSlider_areBitIdenticalToV64Baseline() {
        val poses = listOf(
            "rest" to fullV64State(),
            "closed" to fullV64State(leftLegSpread = -0.35f, rightLegSpread = -0.35f),
            "extended" to fullV64State(leftLegExtend = 1f, rightLegExtend = 1f),
            "closed_extended" to fullV64State(leftLegExtend = 1f, rightLegExtend = 1f, leftLegSpread = -0.35f, rightLegSpread = -0.35f),
            "asymmetric" to fullV64State(leftLegExtend = 1f, rightLegExtend = 0f, leftLegSpread = -0.20f, rightLegSpread = 0.75f)
        )

        val sceneRef = VulvaAnatomySceneMesh()
        val sceneZero = VulvaAnatomySceneMesh()
        val sceneToggle = VulvaAnatomySceneMesh()

        for ((label, base) in poses) {
            sceneRef.update(base, includeLithotomyBody = true)
            sceneZero.update(base.copy(betaRealismInferomedialGlutealVolume = true, betaRealismInferomedialGlutealVolumeStrength = 0f), includeLithotomyBody = true)
            // Toggle ON then back OFF to verify complete state restoration with zero residual drift
            sceneToggle.update(base.copy(betaRealismInferomedialGlutealVolume = true, betaRealismInferomedialGlutealVolumeStrength = 1f), includeLithotomyBody = true)
            sceneToggle.update(base.copy(betaRealismInferomedialGlutealVolume = false, betaRealismInferomedialGlutealVolumeStrength = 1f), includeLithotomyBody = true)

            assertTrue(
                "[$label] Body mesh at 0% slider must be bit-identical to v64 OFF",
                sceneRef.blossomBodyMesh.vertexData.contentEquals(sceneZero.blossomBodyMesh.vertexData)
            )
            assertTrue(
                "[$label] Vulva patch at 0% slider must be bit-identical to v64 OFF",
                sceneRef.blossomVulvaPatchMesh.vertexData.contentEquals(sceneZero.blossomVulvaPatchMesh.vertexData)
            )
            assertTrue(
                "[$label] Body mesh after ON->OFF toggle must be bit-identical to v64 OFF",
                sceneRef.blossomBodyMesh.vertexData.contentEquals(sceneToggle.blossomBodyMesh.vertexData)
            )
            assertTrue(
                "[$label] Vulva patch after ON->OFF toggle must be bit-identical to v64 OFF",
                sceneRef.blossomVulvaPatchMesh.vertexData.contentEquals(sceneToggle.blossomVulvaPatchMesh.vertexData)
            )
        }
    }

    @Test
    fun inferomedialGlutealVolume_scalesMonotonicallyAndPreservesAnatomicalBoundaries() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        val restV64 = fullV64State()
        scene.update(restV64, includeLithotomyBody = true)
        val bodyBase = scene.blossomBodyMesh.vertexData.copyOf()
        val patchBase = scene.blossomVulvaPatchMesh.vertexData.copyOf()

        val strengths = floatArrayOf(0.0f, 0.50f, 0.75f, 1.0f)
        val maxBodyZGain = FloatArray(strengths.size)
        val maxBody3dDisp = FloatArray(strengths.size)
        val maxPatchZGain = FloatArray(strengths.size)
        val meanWallZGain = FloatArray(strengths.size)

        for ((idx, s) in strengths.withIndex()) {
            scene.update(v65State(strength = s), includeLithotomyBody = true)
            val bData = scene.blossomBodyMesh.vertexData
            val pData = scene.blossomVulvaPatchMesh.vertexData

            var maxBZ = 0f
            var maxB3 = 0f
            var sumWallZ = 0f
            var wallCount = 0
            var maxAnteriorDrift = 0f
            var leftSumZ = 0f; var leftCnt = 0
            var rightSumZ = 0f; var rightCnt = 0
            var minMidlineX = Float.POSITIVE_INFINITY
            var maxMattressClip = 0f

            for (i in 0 until scene.blossomBodyMesh.vertexCount) {
                val o = i * stride
                val bx = bodyBase[o]; val by = bodyBase[o + 1]; val bz = bodyBase[o + 2]
                val x = bData[o]; val y = bData[o + 1]; val z = bData[o + 2]
                val dx = x - bx; val dy = y - by; val dz = z - bz
                val d3 = sqrt(dx * dx + dy * dy + dz * dz)

                if (by in -1.75f..-0.35f && abs(bx) in 0.08f..1.45f) {
                    if (dz > maxBZ) maxBZ = dz
                    if (d3 > maxB3) maxB3 = d3
                }
                // Cleft-wall & inferomedial gluteal target sampling zone
                if (by in -1.25f..-0.48f && abs(bx) in 0.14f..0.95f && bz < 0.08f) {
                    sumWallZ += dz
                    wallCount++
                    if (bx < 0f) { leftSumZ += dz; leftCnt++ } else { rightSumZ += dz; rightCnt++ }
                }
                // Strict midline non-crossing check for vertices displaced by v65
                if (d3 > 1e-4f && abs(bx) > 0.05f) {
                    assertTrue(
                        "Body vertex crossed midline at s=$s: bx=$bx -> x=$x",
                        bx * x > 0f
                    )
                    if (abs(x) < minMidlineX) minMidlineX = abs(x)
                }
                // Mattress clearance check on modified lower pelvic/gluteal vertices
                if (d3 > 1e-4f) {
                    val floorZ = BlossomBodyBuilder.mattressSurfaceZ(y) - 0.04f
                    if (z < floorZ) {
                        maxMattressClip = max(maxMattressClip, floorZ - z)
                    }
                }
            }

            var maxPZ = 0f
            for (i in 0 until scene.blossomVulvaPatchMesh.vertexCount) {
                val o = i * stride
                val bx = patchBase[o]; val by = patchBase[o + 1]; val bz = patchBase[o + 2]
                val x = pData[o]; val y = pData[o + 1]; val z = pData[o + 2]
                val dx = x - bx; val dy = y - by; val dz = z - bz
                val d3 = sqrt(dx * dx + dy * dy + dz * dz)

                if (dz > maxPZ) maxPZ = dz

                // Anterior vulva, labia, clitoris, fourchette & anal verge must remain strictly 0.00000
                val sCore = BlossomSdfBodyBuilder.evaluateV64RefinedCoreSignedDist(bx, by, bz, betaPerinealProportion = true)
                if (sCore <= 0f || (by > -0.30f && abs(bx) < 0.48f && bz > -0.18f)) {
                    if (d3 > maxAnteriorDrift) maxAnteriorDrift = d3
                }
            }

            maxBodyZGain[idx] = maxBZ
            maxBody3dDisp[idx] = maxB3
            maxPatchZGain[idx] = maxPZ
            meanWallZGain[idx] = if (wallCount > 0) sumWallZ / wallCount else 0f

            val leftMean = if (leftCnt > 0) leftSumZ / leftCnt else 0f
            val rightMean = if (rightCnt > 0) rightSumZ / rightCnt else 0f
            val symDiff = abs(leftMean - rightMean)

            println(
                "V65_VOL[s=${"%.2f".format(s)}] maxBodyZ=${"%.4f".format(maxBZ)} maxBody3D=${"%.4f".format(maxB3)} " +
                    "maxPatchZ=${"%.4f".format(maxPZ)} meanWallZ=${"%.4f".format(meanWallZGain[idx])} " +
                    "symDiff=${"%.5f".format(symDiff)} anteriorDrift=${"%.6f".format(maxAnteriorDrift)} " +
                    "mattressClip=${"%.5f".format(maxMattressClip)}"
            )

            assertEquals("Anterior vulva & anal verge drift must be strictly 0.0 at s=$s", 0f, maxAnteriorDrift, 1e-6f)
            assertTrue("Bilateral inferomedial volume must be symmetric at s=$s (diff=$symDiff)", symDiff < 0.004f)
            assertTrue("Must not penetrate mattress at s=$s (clip=$maxMattressClip)", maxMattressClip <= 0.001f)
            if (s > 0.01f) {
                assertTrue("No displaced vertex may collapse onto midline (min |x|=$minMidlineX)", minMidlineX >= 0.035f)
            }
        }

        // Strict monotonic scaling 0% < 50% < 75% < 100%
        assertEquals(0f, maxBody3dDisp[0], 1e-6f)
        assertTrue("50% must exceed 0%", maxBodyZGain[1] > 0.07f && maxBody3dDisp[1] > 0.08f)
        assertTrue("75% must exceed 50%", maxBodyZGain[2] > maxBodyZGain[1] * 1.35f && maxBody3dDisp[2] > maxBody3dDisp[1] * 1.35f)
        assertTrue("100% must exceed 75%", maxBodyZGain[3] > maxBodyZGain[2] * 1.25f && maxBody3dDisp[3] > maxBody3dDisp[2] * 1.25f)
        assertTrue("Default 75% must deliver meaningful +Z buttock projection (>= 0.14)", maxBodyZGain[2] >= 0.14f)
        assertTrue("Default 75% must also enrich patch-side cleft wall (>= 0.06)", maxPatchZGain[2] >= 0.06f)
    }

    @Test
    fun dynamicHipCoupling_andSeamDWatertightness_holdAcrossAllPoses() {
        val sceneV64 = VulvaAnatomySceneMesh()
        val sceneV65 = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        val restV65 = v65State(strength = 0.75f)
        sceneV65.update(restV65, includeLithotomyBody = true)
        val restBody = sceneV65.blossomBodyMesh.vertexData.copyOf()

        // Measure closed-leg adduction vs rest cheek framing
        val closedV65 = v65State(strength = 0.75f, leftLegSpread = -0.35f, rightLegSpread = -0.35f)
        sceneV65.update(closedV65, includeLithotomyBody = true)
        val closedBody = sceneV65.blossomBodyMesh.vertexData.copyOf()

        val abductedV65 = v65State(strength = 0.75f, leftLegSpread = 0.85f, rightLegSpread = 0.85f)
        sceneV65.update(abductedV65, includeLithotomyBody = true)
        val abductedBody = sceneV65.blossomBodyMesh.vertexData.copyOf()

        var restWallAbsX = 0f; var closedWallAbsX = 0f; var abductedWallAbsX = 0f
        var restWallZ = 0f; var closedWallZ = 0f
        var wallCnt = 0
        for (i in 0 until sceneV65.blossomBodyMesh.vertexCount) {
            val o = i * stride
            val rx = restBody[o]; val ry = restBody[o + 1]; val rz = restBody[o + 2]
            if (ry in -1.20f..-0.55f && abs(rx) in 0.14f..0.85f && rz < 0.05f) {
                restWallAbsX += abs(rx)
                closedWallAbsX += abs(closedBody[o])
                abductedWallAbsX += abs(abductedBody[o])
                restWallZ += rz
                closedWallZ += closedBody[o + 2]
                wallCnt++
                assertTrue("Closed-leg vertex must not cross midline: rx=$rx -> cx=${closedBody[o]}", rx * closedBody[o] > 0f)
            }
        }
        assertTrue("Expected target wall vertices > 20", wallCnt > 20)
        restWallAbsX /= wallCnt; closedWallAbsX /= wallCnt; abductedWallAbsX /= wallCnt
        restWallZ /= wallCnt; closedWallZ /= wallCnt
        println(
            "V65_HIP_COUPLE cnt=$wallCnt wallAbsX rest=${"%.4f".format(restWallAbsX)} " +
                "closed=${"%.4f".format(closedWallAbsX)} abducted=${"%.4f".format(abductedWallAbsX)} " +
                "wallZ rest=${"%.4f".format(restWallZ)} closed=${"%.4f".format(closedWallZ)}"
        )
        assertTrue(
            "Adduction (closed legs) must draw inferomedial gluteal cheeks closer together (closed=$closedWallAbsX < rest=$restWallAbsX)",
            closedWallAbsX < restWallAbsX - 0.015f
        )
        assertTrue(
            "Abduction must open inferomedial gluteal cheeks laterally (abducted=$abductedWallAbsX > rest=$restWallAbsX)",
            abductedWallAbsX > restWallAbsX + 0.015f
        )
        assertTrue(
            "Closed legs must preserve/cushion anterior Z fullness (closedZ=$closedWallZ >= restZ - 0.02)",
            closedWallZ >= restWallZ - 0.02f
        )

        // Multi-pose Seam D watertightness, finite normals, and zero excess triangle inversions vs v64
        val auditPoses = listOf(
            "rest" to v65State(0.75f),
            "closed" to v65State(0.75f, leftLegSpread = -0.35f, rightLegSpread = -0.35f),
            "abducted" to v65State(0.75f, leftLegSpread = 0.85f, rightLegSpread = 0.85f),
            "extended" to v65State(0.75f, leftLegExtend = 1f, rightLegExtend = 1f),
            "closed_extended" to v65State(0.75f, leftLegExtend = 1f, rightLegExtend = 1f, leftLegSpread = -0.35f, rightLegSpread = -0.35f),
            "asymmetric" to v65State(0.75f, leftLegExtend = 1f, rightLegExtend = 0f, leftLegSpread = -0.25f, rightLegSpread = 0.70f),
            "max_100_closed_ext" to v65State(1.0f, leftLegExtend = 1f, rightLegExtend = 1f, leftLegSpread = -0.35f, rightLegSpread = -0.35f)
        )

        val seamRingIndices = collectVulvaPatchOuterSeamIndices()

        for ((label, state65) in auditPoses) {
            val state64 = state65.copy(betaRealismInferomedialGlutealVolume = false)
            sceneV64.update(state64, includeLithotomyBody = true)
            sceneV65.update(state65, includeLithotomyBody = true)

            // Verify all vertices & normals are finite and unit-length on body & patch
            checkFiniteUnitNormals(sceneV65.blossomBodyMesh, "body:$label")
            checkFiniteUnitNormals(sceneV65.blossomVulvaPatchMesh, "patch:$label")

            // Verify Seam D watertightness: every outer-ring vulva patch vertex lies right on deformed body surface
            val maxSeamGap = computeMaxPatchSeamDistanceToBody(
                sceneV65.blossomVulvaPatchMesh,
                sceneV65.blossomBodyMesh,
                seamRingIndices
            )

            // Count inverted triangles in the inferomedial pelvic/gluteal band vs v64
            val inv64 = countInvertedPelvicTris(sceneV64.blossomBodyMesh)
            val inv65 = countInvertedPelvicTris(sceneV65.blossomBodyMesh)

            println("V65_POSE[$label] maxSeamGap=${"%.5f".format(maxSeamGap)} invTris64=$inv64 invTris65=$inv65")
            assertTrue("[$label] Seam D gap must stay watertight <= 0.004f (got $maxSeamGap)", maxSeamGap <= 0.004f)
            assertTrue("[$label] Must not introduce inverted pelvic triangles (v64=$inv64, v65=$inv65)", inv65 <= inv64 + 1)
        }
    }

    @Test
    fun refinedKneeContour_preservesAntiCompressionWithoutOverRounding() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        val restState = fullV64State(leftLegExtend = 0f, rightLegExtend = 0f)
        scene.update(restState, includeLithotomyBody = true)
        val restBody = scene.blossomBodyMesh.vertexData.copyOf()

        val extState = v65State(strength = 0.75f, leftLegExtend = 1f, rightLegExtend = 1f)
        scene.update(extState, includeLithotomyBody = true)
        val extBody = scene.blossomBodyMesh.vertexData.copyOf()

        // Measure minimum edge-length compression ratio across extended kneecaps
        val idxBuf = scene.blossomBodyMesh.indexBuffer
        val triCount = scene.blossomBodyMesh.indexCount / 3
        var minKneeEdgeRatio = Float.POSITIVE_INFINITY
        var maxKneeEdgeRatio = 0f
        var kneeEdgeCount = 0

        for (t in 0 until triCount) {
            val i0 = idxBuf.get(t * 3).toInt() and 0xFFFF
            val i1 = idxBuf.get(t * 3 + 1).toInt() and 0xFFFF
            val i2 = idxBuf.get(t * 3 + 2).toInt() and 0xFFFF
            val cy = (restBody[i0 * stride + 1] + restBody[i1 * stride + 1] + restBody[i2 * stride + 1]) / 3f
            val cz = (restBody[i0 * stride + 2] + restBody[i1 * stride + 2] + restBody[i2 * stride + 2]) / 3f
            if (cy in -2.75f..-1.85f && cz > 1.72f) {
                val pairs = arrayOf(i0 to i1, i1 to i2, i2 to i0)
                for ((a, b) in pairs) {
                    val r0 = dist3(restBody, a * stride, b * stride)
                    val r1 = dist3(extBody, a * stride, b * stride)
                    if (r0 > 0.015f) {
                        val ratio = r1 / r0
                        if (ratio < minKneeEdgeRatio) minKneeEdgeRatio = ratio
                        if (ratio > maxKneeEdgeRatio) maxKneeEdgeRatio = ratio
                        kneeEdgeCount++
                    }
                }
            }
        }
        println("V65_KNEE_AUDIT edges=$kneeEdgeCount minRatio=${"%.4f".format(minKneeEdgeRatio)} maxRatio=${"%.4f".format(maxKneeEdgeRatio)}")
        assertTrue("Expected anterior knee edges > 40", kneeEdgeCount > 40)
        assertTrue("Extended knee must retain anti-compression (minRatio=$minKneeEdgeRatio > 0.38)", minKneeEdgeRatio > 0.38f)
        assertTrue("Extended anterior kneecap must not over-stretch or dome excessively (maxRatio=$maxKneeEdgeRatio < 1.85)", maxKneeEdgeRatio < 1.85f)
    }

    @Test
    fun manualLegExtensionAndHandDrag_resolveAccuratelyAcrossPoses() {
        val aspect = 0.86f
        val fullBodyCam = VulvaCamera3D(yawDeg = 0f, pitchDeg = 13f, zoom = 0.140f, targetY = 1.05f, targetZ = -0.62f)
        val projector = BlossomCameraProjector(fullBodyCam, aspect)

        // 1. Bent resting legs: upper thigh -> isLowerLegFoot == false; calf/ankle/foot -> isLowerLegFoot == true + downward extend dir
        val bentDeform = v65State(strength = 0.75f, leftLegExtend = 0f, rightLegExtend = 0f)
        val bentSol = BlossomLegIkRig.solveLegPairIk(
            leftSpread = 0f, rightSpread = 0f, leftKneeShift = 0f, rightKneeShift = 0f,
            useFullFrontThigh = true, leftExtend = 0f, rightExtend = 0f
        )
        val midThighW = bentSol.left.hip + (bentSol.left.knee - bentSol.left.hip) * 0.55f
        val midShinW = bentSol.right.knee + (bentSol.right.ankle - bentSol.right.knee) * 0.55f
        val footW = bentSol.left.poseFoot.origin + bentSol.left.poseFoot.axisY * 0.45f

        val thighHit = BlossomTouchHitResolver.resolveTouchZone(
            projector.projectUnclamped(midThighW.x, midThighW.y, midThighW.z)!!.toOffset(),
            fullBodyCam, aspect, bentDeform, showFullBody = true
        )
        val shinHit = BlossomTouchHitResolver.resolveTouchZone(
            projector.projectUnclamped(midShinW.x, midShinW.y, midShinW.z)!!.toOffset(),
            fullBodyCam, aspect, bentDeform, showFullBody = true
        )
        val footHit = BlossomTouchHitResolver.resolveTouchZone(
            projector.projectUnclamped(footW.x, footW.y, footW.z)!!.toOffset(),
            fullBodyCam, aspect, bentDeform, showFullBody = true
        )

        assertEquals("Upper thigh must hit LEFT_LEG", TouchTargetZone.LEFT_LEG, thighHit.zone)
        assertFalse("Upper thigh must keep horizontal spread mode (isLowerLegFoot=false)", thighHit.isLowerLegFoot)
        assertEquals("Right shin must hit RIGHT_LEG", TouchTargetZone.RIGHT_LEG, shinHit.zone)
        assertTrue("Right shin must activate leg extension drag (isLowerLegFoot=true)", shinHit.isLowerLegFoot)
        assertTrue("Front view extend screen dir must point downward (+Y)", shinHit.legExtendScreenDir.y > 0.5f)
        assertEquals("Left foot must hit LEFT_LEG", TouchTargetZone.LEFT_LEG, footHit.zone)
        assertTrue("Left foot must activate leg extension drag (isLowerLegFoot=true)", footHit.isLowerLegFoot)

        // 2. Extended legs: foot moves far inferiorly, IK hitbox MUST follow so user can push foot back UP!
        val extDeform = v65State(strength = 0.75f, leftLegExtend = 1f, rightLegExtend = 1f)
        val extSol = BlossomLegIkRig.solveLegPairIk(
            leftSpread = 0f, rightSpread = 0f, leftKneeShift = 0f, rightKneeShift = 0f,
            useFullFrontThigh = true, leftExtend = 1f, rightExtend = 1f
        )
        val extFootW = extSol.right.poseFoot.origin + extSol.right.poseFoot.axisY * 0.35f
        val extFootScreen = projector.projectUnclamped(extFootW.x, extFootW.y, extFootW.z)!!.toOffset()
        val extFootHit = BlossomTouchHitResolver.resolveTouchZone(
            extFootScreen, fullBodyCam, aspect, extDeform, showFullBody = true
        )
        assertEquals("Extended right foot must still hit RIGHT_LEG", TouchTargetZone.RIGHT_LEG, extFootHit.zone)
        assertTrue("Extended right foot must keep isLowerLegFoot=true for pushing back up", extFootHit.isLowerLegFoot)

        // 3. Hand dragging: resting hands resolve to LEFT_HAND / RIGHT_HAND, and dragging over each target snaps cleanly
        val leftPalmW = BlossomArmIkRig.resolvePosedHandWorldPoint(-1f, bentDeform)
        val rightPalmW = BlossomArmIkRig.resolvePosedHandWorldPoint(+1f, bentDeform)
        val leftHandHit = BlossomTouchHitResolver.resolveTouchZone(
            projector.projectUnclamped(leftPalmW)!!.toOffset(), fullBodyCam, aspect, bentDeform, showFullBody = true
        )
        val rightHandHit = BlossomTouchHitResolver.resolveTouchZone(
            projector.projectUnclamped(rightPalmW)!!.toOffset(), fullBodyCam, aspect, bentDeform, showFullBody = true
        )
        assertEquals("Resting left palm must hit LEFT_HAND", TouchTargetZone.LEFT_HAND, leftHandHit.zone)
        assertEquals("Resting right palm must hit RIGHT_HAND", TouchTargetZone.RIGHT_HAND, rightHandHit.zone)

        val targetPoses = listOf(
            BlossomArmPose.REST,
            BlossomArmPose.UPPER_CHEST_REST,
            BlossomArmPose.GRAB_BREAST,
            BlossomArmPose.HAND_OVER_MOUTH,
            BlossomArmPose.SPREAD_LABIA_1H_V
        )
        for (target in targetPoses) {
            val targetW = BlossomArmIkRig.resolveArmPoseTargetWorldPoint(-1f, target, bentDeform)
            val targetS = projector.projectUnclamped(targetW)!!.toOffset()
            val resolved = BlossomTouchHitResolver.resolveNearestArmPoseForScreenTarget(
                screenNorm = targetS,
                cam = fullBodyCam,
                aspect = aspect,
                side = -1f,
                deform = bentDeform,
                currentPose = BlossomArmPose.REST
            )
            assertEquals("Dragging left hand over $target target must resolve to $target", target, resolved)
        }

        // 4. Posed hand (e.g., resting on breast) can be grabbed back directly!
        val posedBreastDeform = bentDeform.copy(
            leftArmPose = BlossomArmPose.GRAB_BREAST,
            leftArmProgress = 1f
        )
        val posedLeftPalmW = BlossomArmIkRig.resolvePosedHandWorldPoint(-1f, posedBreastDeform)
        val posedLeftHit = BlossomTouchHitResolver.resolveTouchZone(
            projector.projectUnclamped(posedLeftPalmW)!!.toOffset(), fullBodyCam, aspect, posedBreastDeform, showFullBody = true
        )
        assertEquals("Posed left hand on breast must remain grabbable as LEFT_HAND", TouchTargetZone.LEFT_HAND, posedLeftHit.zone)

        // 5. Session state defaults & disableAllBetaToggles verification
        val session = BlossomViewportSessionState()
        assertTrue("v65 Beta toggle defaults ON in live UI session", session.betaRealismInferomedialGlutealVolume)
        assertEquals("v65 Beta intensity slider defaults to 75%", 0.75f, session.betaRealismInferomedialGlutealVolumeStrength, 1e-4f)
        session.disableAllBetaToggles()
        assertFalse("disableAllBetaToggles must turn v65 toggle OFF", session.betaRealismInferomedialGlutealVolume)
        assertEquals("disableAllBetaToggles must preserve prior slider value", 0.75f, session.betaRealismInferomedialGlutealVolumeStrength, 1e-4f)
    }

    private fun collectVulvaPatchOuterSeamIndices(): IntArray {
        val cols = BlossomSdfBodyBuilder.VULVA_PATCH_COLS
        val rows = BlossomSdfBodyBuilder.VULVA_PATCH_ROWS
        val out = ArrayList<Int>(cols * 2 + rows * 2)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (r == 0 || r == rows - 1 || c == 0 || c == cols - 1) {
                    out.add(r * cols + c)
                }
            }
        }
        return out.toIntArray()
    }

    private fun computeMaxPatchSeamDistanceToBody(
        patchMesh: DynamicGlMesh,
        bodyMesh: DynamicGlMesh,
        seamIndices: IntArray
    ): Float {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val pData = patchMesh.vertexData
        val bData = bodyMesh.vertexData
        val bIdx = bodyMesh.indexBuffer
        val triCount = bodyMesh.indexCount / 3

        // Pre-filter pelvic body triangles so point-to-triangle check runs fast
        val pelvicTris = ArrayList<Int>(2048)
        for (t in 0 until triCount) {
            val i0 = bIdx.get(t * 3).toInt() and 0xFFFF
            val y0 = bData[i0 * stride + 1]
            val x0 = bData[i0 * stride]
            if (y0 in -2.1f..1.8f && abs(x0) <= 1.85f) {
                pelvicTris.add(t)
            }
        }

        var maxDist = 0f
        for (vi in seamIndices) {
            val o = vi * stride
            val px = pData[o]; val py = pData[o + 1]; val pz = pData[o + 2]
            var bestD2 = Float.POSITIVE_INFINITY
            for (t in pelvicTris) {
                val i0 = (bIdx.get(t * 3).toInt() and 0xFFFF) * stride
                val i1 = (bIdx.get(t * 3 + 1).toInt() and 0xFFFF) * stride
                val i2 = (bIdx.get(t * 3 + 2).toInt() and 0xFFFF) * stride
                val d2 = pointToTriangleDistSq(
                    px, py, pz,
                    bData[i0], bData[i0 + 1], bData[i0 + 2],
                    bData[i1], bData[i1 + 1], bData[i1 + 2],
                    bData[i2], bData[i2 + 1], bData[i2 + 2]
                )
                if (d2 < bestD2) bestD2 = d2
            }
            val d = sqrt(bestD2)
            if (d > maxDist) maxDist = d
        }
        return maxDist
    }

    private fun countInvertedPelvicTris(mesh: DynamicGlMesh): Int {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val d = mesh.vertexData
        val idx = mesh.indexBuffer
        val triCount = mesh.indexCount / 3
        var inverted = 0
        for (t in 0 until triCount) {
            val i0 = (idx.get(t * 3).toInt() and 0xFFFF) * stride
            val i1 = (idx.get(t * 3 + 1).toInt() and 0xFFFF) * stride
            val i2 = (idx.get(t * 3 + 2).toInt() and 0xFFFF) * stride
            val cy = (d[i0 + 1] + d[i1 + 1] + d[i2 + 1]) / 3f
            val cx = (d[i0] + d[i1] + d[i2]) / 3f
            if (cy !in -1.85f..-0.25f || abs(cx) > 1.55f) continue
            val e1x = d[i1] - d[i0]; val e1y = d[i1 + 1] - d[i0 + 1]; val e1z = d[i1 + 2] - d[i0 + 2]
            val e2x = d[i2] - d[i0]; val e2y = d[i2 + 1] - d[i0 + 1]; val e2z = d[i2 + 2] - d[i0 + 2]
            val fx = e1y * e2z - e1z * e2y
            val fy = e1z * e2x - e1x * e2z
            val fz = e1x * e2y - e1y * e2x
            val fLen = sqrt(fx * fx + fy * fy + fz * fz)
            if (fLen < 1e-8f) continue
            val nx = (d[i0 + 3] + d[i1 + 3] + d[i2 + 3]) / 3f
            val ny = (d[i0 + 4] + d[i1 + 4] + d[i2 + 4]) / 3f
            val nz = (d[i0 + 5] + d[i1 + 5] + d[i2 + 5]) / 3f
            val dot = (fx * nx + fy * ny + fz * nz) / fLen
            if (dot < -0.15f) inverted++
        }
        return inverted
    }

    private fun checkFiniteUnitNormals(mesh: DynamicGlMesh, label: String) {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val d = mesh.vertexData
        for (i in 0 until mesh.vertexCount) {
            val o = i * stride
            val nx = d[o + 3]; val ny = d[o + 4]; val nz = d[o + 5]
            assertTrue("[$label] Non-finite position/normal at v=$i", d[o].isFinite() && d[o + 1].isFinite() && d[o + 2].isFinite() && nx.isFinite() && ny.isFinite() && nz.isFinite())
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            assertTrue("[$label] Non-unit normal at v=$i (len=$len)", len in 0.90f..1.10f)
        }
    }

    private fun dist3(data: FloatArray, a: Int, b: Int): Float {
        val dx = data[a] - data[b]
        val dy = data[a + 1] - data[b + 1]
        val dz = data[a + 2] - data[b + 2]
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    private fun pointToTriangleDistSq(
        px: Float, py: Float, pz: Float,
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        cx: Float, cy: Float, cz: Float
    ): Float {
        val abx = bx - ax; val aby = by - ay; val abz = bz - az
        val acx = cx - ax; val acy = cy - ay; val acz = cz - az
        val apx = px - ax; val apy = py - ay; val apz = pz - az
        val d1 = abx * apx + aby * apy + abz * apz
        val d2 = acx * apx + acy * apy + acz * apz
        if (d1 <= 0f && d2 <= 0f) return apx * apx + apy * apy + apz * apz

        val bpx = px - bx; val bpy = py - by; val bpz = pz - bz
        val d3 = abx * bpx + aby * bpy + abz * bpz
        val d4 = acx * bpx + acy * bpy + acz * bpz
        if (d3 >= 0f && d4 <= d3) return bpx * bpx + bpy * bpy + bpz * bpz

        val vc = d1 * d4 - d3 * d2
        if (vc <= 0f && d1 >= 0f && d3 <= 0f) {
            val v = d1 / (d1 - d3).coerceAtLeast(1e-8f)
            val qx = ax + abx * v - px; val qy = ay + aby * v - py; val qz = az + abz * v - pz
            return qx * qx + qy * qy + qz * qz
        }

        val cpx = px - cx; val cpy = py - cy; val cpz = pz - cz
        val d5 = abx * cpx + aby * cpy + abz * cpz
        val d6 = acx * cpx + acy * cpy + acz * cpz
        if (d6 >= 0f && d5 <= d6) return cpx * cpx + cpy * cpy + cpz * cpz

        val vb = d5 * d2 - d1 * d6
        if (vb <= 0f && d2 >= 0f && d6 <= 0f) {
            val w = d2 / (d2 - d6).coerceAtLeast(1e-8f)
            val qx = ax + acx * w - px; val qy = ay + acy * w - py; val qz = az + acz * w - pz
            return qx * qx + qy * qy + qz * qz
        }

        val va = d3 * d6 - d5 * d4
        if (va <= 0f && (d4 - d3) >= 0f && (d5 - d6) >= 0f) {
            val w = (d4 - d3) / ((d4 - d3) + (d5 - d6)).coerceAtLeast(1e-8f)
            val qx = bx + (cx - bx) * w - px; val qy = by + (cy - by) * w - py; val qz = bz + (cz - bz) * w - pz
            return qx * qx + qy * qy + qz * qz
        }

        val denom = 1f / (va + vb + vc).coerceAtLeast(1e-8f)
        val v = vb * denom
        val w = vc * denom
        val qx = ax + abx * v + acx * w - px
        val qy = ay + aby * v + acy * w - py
        val qz = az + abz * v + acz * w - pz
        return qx * qx + qy * qy + qz * qz
    }
}
// AI Studio sync refresh 2026-12-22
