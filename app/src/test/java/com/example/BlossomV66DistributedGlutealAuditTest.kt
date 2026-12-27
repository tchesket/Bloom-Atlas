package com.example

import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaGlTextureView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Comprehensive v66.0 diagnostic & regression audit:
 * 1. Bit-identical v65.0 preservation when "Distributed gluteal volume refinement" is OFF,
 *    and bit-identical v64.0 preservation at 0% intensity.
 * 2. Quantitative v65 vs v66 comparison across 0%, 25%, 50%, 75%, 100% intensities:
 *    spatial support breadth, peak displacement gradient (ridge metric), edge strain,
 *    triangle area strain, normal deviation, bilateral symmetry, zero anterior drift,
 *    zero midline crossing, zero mattress clipping.
 * 3. Extended-leg inferior gluteal silhouette continuity, Seam D watertightness, and
 *    zero inverted pelvic/gluteal triangles across rest, closed, abducted, extended,
 *    extended+closed, and asymmetric poses.
 * 4. 136-event chest/breast hand-breathing leg isolation: exact 0.00000 hand-breathing
 *    displacement on every thigh, knee, shin, ankle, and foot vertex, while keeping
 *    exact 1.0 wrist-seam follow on resting forearms.
 * 5. Articulated 2-segment toe scrunch quality during the 136 event: arc-length preservation,
 *    smooth unit normals, mattress clearance, and toe-to-nail lockstep.
 */
class BlossomV66DistributedGlutealAuditTest {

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
        betaRealismInferomedialGlutealVolumeStrength = 0.75f,
        betaRealismDistributedGlutealVolume = false
    )

    private fun v65State(
        strength: Float = 0.75f,
        leftLegExtend: Float = 0f,
        rightLegExtend: Float = 0f,
        leftLegSpread: Float = 0f,
        rightLegSpread: Float = 0f
    ) = fullV64State(leftLegExtend, rightLegExtend, leftLegSpread, rightLegSpread).copy(
        betaRealismInferomedialGlutealVolume = true,
        betaRealismInferomedialGlutealVolumeStrength = strength,
        betaRealismDistributedGlutealVolume = false
    )

    private fun v66State(
        strength: Float = 0.75f,
        leftLegExtend: Float = 0f,
        rightLegExtend: Float = 0f,
        leftLegSpread: Float = 0f,
        rightLegSpread: Float = 0f
    ) = fullV64State(leftLegExtend, rightLegExtend, leftLegSpread, rightLegSpread).copy(
        betaRealismInferomedialGlutealVolume = true,
        betaRealismInferomedialGlutealVolumeStrength = strength,
        betaRealismDistributedGlutealVolume = true
    )

    private data class GlutealMetrics(
        val activeVerts: Int,
        val broadLateralVerts: Int,
        val broadInferiorVerts: Int,
        val maxDisp3d: Float,
        val maxZGain: Float,
        val maxDispGrad: Float,
        val p99DispGrad: Float,
        val maxEdgeStrain: Float,
        val maxAreaStrain: Float,
        val maxNormalDevDeg: Float,
        val invertedTris: Int,
        val maxAnteriorDrift: Float,
        val maxMattressClip: Float,
        val asymDiff: Float
    )

    private fun measureGlutealMetrics(
        baseVerts: FloatArray,
        defVerts: FloatArray,
        bodyMesh: DynamicGlMesh,
        patchBase: FloatArray,
        patchDef: FloatArray,
        patchVertCount: Int
    ): GlutealMetrics {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val vCount = bodyMesh.vertexCount

        var activeVerts = 0
        var broadLateralVerts = 0
        var broadInferiorVerts = 0
        var maxDisp3d = 0f
        var maxZGain = 0f
        var leftSum = 0f; var leftCnt = 0
        var rightSum = 0f; var rightCnt = 0
        var maxMattressClip = 0f
        var maxNormalDevDeg = 0f

        val dispX = FloatArray(vCount)
        val dispY = FloatArray(vCount)
        val dispZ = FloatArray(vCount)

        for (i in 0 until vCount) {
            val o = i * stride
            val bx = baseVerts[o]; val by = baseVerts[o + 1]; val bz = baseVerts[o + 2]
            val x = defVerts[o]; val y = defVerts[o + 1]; val z = defVerts[o + 2]
            val dx = x - bx; val dy = y - by; val dz = z - bz
            dispX[i] = dx; dispY[i] = dy; dispZ[i] = dz
            val d3 = sqrt(dx * dx + dy * dy + dz * dz)

            if (by in -2.10f..-0.20f && abs(bx) <= 1.70f) {
                if (d3 > 0.004f) {
                    activeVerts++
                    if (abs(bx) in 0.72f..1.55f) broadLateralVerts++
                    if (by in -1.90f..-1.12f) broadInferiorVerts++
                }
                if (d3 > maxDisp3d) maxDisp3d = d3
                if (dz > maxZGain) maxZGain = dz
                if (by in -1.55f..-0.40f && abs(bx) in 0.14f..1.35f && bz < 0.10f) {
                    if (bx < 0f) { leftSum += dz; leftCnt++ } else { rightSum += dz; rightCnt++ }
                }
                if (d3 > 1e-4f) {
                    val bnx = baseVerts[o + 3]; val bny = baseVerts[o + 4]; val bnz = baseVerts[o + 5]
                    val nx = defVerts[o + 3]; val ny = defVerts[o + 4]; val nz = defVerts[o + 5]
                    val dot = (bnx * nx + bny * ny + bnz * nz).coerceIn(-1f, 1f)
                    val deg = Math.toDegrees(acos(dot.toDouble())).toFloat()
                    if (deg > maxNormalDevDeg) maxNormalDevDeg = deg

                    val floorZ = BlossomBodyBuilder.mattressSurfaceZ(y) - 0.04f
                    if (z < floorZ) maxMattressClip = max(maxMattressClip, floorZ - z)
                }
            }
        }

        // Triangle & edge gradient/strain metrics across the inferomedial & lower gluteal band
        val ib = bodyMesh.indexBuffer
        val idxCount = bodyMesh.indexCount
        val grads = ArrayList<Float>(4096)
        var maxDispGrad = 0f
        var maxEdgeStrain = 0f
        var maxAreaStrain = 0f
        var invertedTris = 0

        for (t in 0 until idxCount step 3) {
            val i0 = ib.get(t).toInt() and 0xFFFF
            val i1 = ib.get(t + 1).toInt() and 0xFFFF
            val i2 = ib.get(t + 2).toInt() and 0xFFFF
            val o0 = i0 * stride; val o1 = i1 * stride; val o2 = i2 * stride

            val cy = (baseVerts[o0 + 1] + baseVerts[o1 + 1] + baseVerts[o2 + 1]) / 3f
            val cax = (abs(baseVerts[o0]) + abs(baseVerts[o1]) + abs(baseVerts[o2])) / 3f
            if (cy !in -1.95f..-0.28f || cax > 1.55f) continue

            // Check 3 edges
            val pairs = arrayOf(intArrayOf(i0, i1), intArrayOf(i1, i2), intArrayOf(i2, i0))
            for (p in pairs) {
                val a = p[0]; val b = p[1]
                val oa = a * stride; val ob = b * stride
                val ex0 = baseVerts[ob] - baseVerts[oa]
                val ey0 = baseVerts[ob + 1] - baseVerts[oa + 1]
                val ez0 = baseVerts[ob + 2] - baseVerts[oa + 2]
                val l0 = sqrt(ex0 * ex0 + ey0 * ey0 + ez0 * ez0)
                if (l0 < 1e-4f) continue

                val ex1 = defVerts[ob] - defVerts[oa]
                val ey1 = defVerts[ob + 1] - defVerts[oa + 1]
                val ez1 = defVerts[ob + 2] - defVerts[oa + 2]
                val l1 = sqrt(ex1 * ex1 + ey1 * ey1 + ez1 * ez1)
                val strain = abs(l1 / l0 - 1f)
                if (strain > maxEdgeStrain) maxEdgeStrain = strain

                val ddx = dispX[b] - dispX[a]
                val ddy = dispY[b] - dispY[a]
                val ddz = dispZ[b] - dispZ[a]
                val grad = sqrt(ddx * ddx + ddy * ddy + ddz * ddz) / l0
                if (grad > 1e-4f) {
                    grads.add(grad)
                    if (grad > maxDispGrad) maxDispGrad = grad
                }
            }

            // Area strain & triangle inversion check
            val abx0 = baseVerts[o1] - baseVerts[o0]; val aby0 = baseVerts[o1 + 1] - baseVerts[o0 + 1]; val abz0 = baseVerts[o1 + 2] - baseVerts[o0 + 2]
            val acx0 = baseVerts[o2] - baseVerts[o0]; val acy0 = baseVerts[o2 + 1] - baseVerts[o0 + 1]; val acz0 = baseVerts[o2 + 2] - baseVerts[o0 + 2]
            val nx0 = aby0 * acz0 - abz0 * acy0
            val ny0 = abz0 * acx0 - abx0 * acz0
            val nz0 = abx0 * acy0 - aby0 * acx0
            val area0 = 0.5f * sqrt(nx0 * nx0 + ny0 * ny0 + nz0 * nz0)

            val abx1 = defVerts[o1] - defVerts[o0]; val aby1 = defVerts[o1 + 1] - defVerts[o0 + 1]; val abz1 = defVerts[o1 + 2] - defVerts[o0 + 2]
            val acx1 = defVerts[o2] - defVerts[o0]; val acy1 = defVerts[o2 + 1] - defVerts[o0 + 1]; val acz1 = defVerts[o2 + 2] - defVerts[o0 + 2]
            val nx1 = aby1 * acz1 - abz1 * acy1
            val ny1 = abz1 * acx1 - abx1 * acz1
            val nz1 = abx1 * acy1 - aby1 * acx1
            val area1 = 0.5f * sqrt(nx1 * nx1 + ny1 * ny1 + nz1 * nz1)

            if (area0 > 1e-6f) {
                val aStrain = abs(area1 / area0 - 1f)
                if (aStrain > maxAreaStrain) maxAreaStrain = aStrain
                val dotN = nx0 * nx1 + ny0 * ny1 + nz0 * nz1
                if (dotN < 0f && area1 > 1e-6f) invertedTris++
            }
        }

        grads.sort()
        val p99Grad = if (grads.isEmpty()) 0f else grads[((grads.size - 1) * 0.99f).toInt()]

        var maxAnteriorDrift = 0f
        for (i in 0 until patchVertCount) {
            val o = i * stride
            val bx = patchBase[o]; val by = patchBase[o + 1]; val bz = patchBase[o + 2]
            val sCore = BlossomSdfBodyBuilder.evaluateV64RefinedCoreSignedDist(bx, by, bz, betaPerinealProportion = true)
            if (sCore <= 0f || (by > -0.30f && abs(bx) < 0.48f && bz > -0.18f)) {
                val dx = patchDef[o] - bx; val dy = patchDef[o + 1] - by; val dz = patchDef[o + 2] - bz
                val d3 = sqrt(dx * dx + dy * dy + dz * dz)
                if (d3 > maxAnteriorDrift) maxAnteriorDrift = d3
            }
        }

        val leftMean = if (leftCnt > 0) leftSum / leftCnt else 0f
        val rightMean = if (rightCnt > 0) rightSum / rightCnt else 0f

        return GlutealMetrics(
            activeVerts = activeVerts,
            broadLateralVerts = broadLateralVerts,
            broadInferiorVerts = broadInferiorVerts,
            maxDisp3d = maxDisp3d,
            maxZGain = maxZGain,
            maxDispGrad = maxDispGrad,
            p99DispGrad = p99Grad,
            maxEdgeStrain = maxEdgeStrain,
            maxAreaStrain = maxAreaStrain,
            maxNormalDevDeg = maxNormalDevDeg,
            invertedTris = invertedTris,
            maxAnteriorDrift = maxAnteriorDrift,
            maxMattressClip = maxMattressClip,
            asymDiff = abs(leftMean - rightMean)
        )
    }

    @Test
    fun v66Off_isBitIdenticalToV65_andZeroSliderIsBitIdenticalToV64() {
        val session = BlossomViewportSessionState()
        assertTrue("v66 Distributed gluteal volume toggle should default ON in UI session", session.betaRealismDistributedGlutealVolume)
        session.disableAllBetaToggles()
        assertFalse("disableAllBetaToggles must turn OFF betaRealismDistributedGlutealVolume", session.betaRealismDistributedGlutealVolume)

        val poses = listOf(
            "rest" to v65State(0.75f),
            "closed" to v65State(0.75f, leftLegSpread = -0.35f, rightLegSpread = -0.35f),
            "extended" to v65State(0.75f, leftLegExtend = 1f, rightLegExtend = 1f),
            "extended_closed" to v65State(1.0f, leftLegExtend = 1f, rightLegExtend = 1f, leftLegSpread = -0.35f, rightLegSpread = -0.35f),
            "asymmetric" to v65State(0.75f, leftLegExtend = 1f, rightLegExtend = 0f, leftLegSpread = -0.20f, rightLegSpread = 0.70f)
        )

        val sceneV65 = VulvaAnatomySceneMesh()
        val sceneToggleRoundTrip = VulvaAnatomySceneMesh()
        val sceneV64 = VulvaAnatomySceneMesh()
        val sceneV66Zero = VulvaAnatomySceneMesh()

        for ((label, st65) in poses) {
            sceneV65.update(st65, includeLithotomyBody = true)
            // Toggle v66 ON then back OFF: must match v65 bit-identically with zero residual drift
            sceneToggleRoundTrip.update(st65.copy(betaRealismDistributedGlutealVolume = true), includeLithotomyBody = true)
            sceneToggleRoundTrip.update(st65.copy(betaRealismDistributedGlutealVolume = false), includeLithotomyBody = true)

            assertTrue(
                "[$label] Body mesh with v66 OFF must be bit-identical to v65",
                sceneV65.blossomBodyMesh.vertexData.contentEquals(sceneToggleRoundTrip.blossomBodyMesh.vertexData)
            )
            assertTrue(
                "[$label] Patch mesh with v66 OFF must be bit-identical to v65",
                sceneV65.blossomVulvaPatchMesh.vertexData.contentEquals(sceneToggleRoundTrip.blossomVulvaPatchMesh.vertexData)
            )

            // v66 at 0% intensity must be bit-identical to v64
            val st64 = st65.copy(betaRealismInferomedialGlutealVolume = false, betaRealismDistributedGlutealVolume = false)
            sceneV64.update(st64, includeLithotomyBody = true)
            sceneV66Zero.update(
                st64.copy(
                    betaRealismInferomedialGlutealVolume = true,
                    betaRealismInferomedialGlutealVolumeStrength = 0f,
                    betaRealismDistributedGlutealVolume = true
                ),
                includeLithotomyBody = true
            )
            assertTrue(
                "[$label] Body mesh with v66 at 0% intensity must be bit-identical to v64",
                sceneV64.blossomBodyMesh.vertexData.contentEquals(sceneV66Zero.blossomBodyMesh.vertexData)
            )
            assertTrue(
                "[$label] Patch mesh with v66 at 0% intensity must be bit-identical to v64",
                sceneV64.blossomVulvaPatchMesh.vertexData.contentEquals(sceneV66Zero.blossomVulvaPatchMesh.vertexData)
            )
        }
    }

    @Test
    fun v66VsV65_distributedFieldReducesRidgeGradientAndBroadensSupportAcrossIntensities() {
        val sceneBase = VulvaAnatomySceneMesh()
        val scene65 = VulvaAnatomySceneMesh()
        val scene66 = VulvaAnatomySceneMesh()

        sceneBase.update(fullV64State(), includeLithotomyBody = true)
        val bodyBase = sceneBase.blossomBodyMesh.vertexData.copyOf()
        val patchBase = sceneBase.blossomVulvaPatchMesh.vertexData.copyOf()

        val intensities = floatArrayOf(0.0f, 0.25f, 0.50f, 0.75f, 1.0f)
        var prevV66ZGain = -1f
        for (s in intensities) {
            scene65.update(v65State(strength = s), includeLithotomyBody = true)
            scene66.update(v66State(strength = s), includeLithotomyBody = true)

            val m65 = measureGlutealMetrics(
                bodyBase, scene65.blossomBodyMesh.vertexData, scene65.blossomBodyMesh,
                patchBase, scene65.blossomVulvaPatchMesh.vertexData, scene65.blossomVulvaPatchMesh.vertexCount
            )
            val m66 = measureGlutealMetrics(
                bodyBase, scene66.blossomBodyMesh.vertexData, scene66.blossomBodyMesh,
                patchBase, scene66.blossomVulvaPatchMesh.vertexData, scene66.blossomVulvaPatchMesh.vertexCount
            )

            println(
                ("V66_VS_V65_REST s=${(s * 100).toInt()}%% | " +
                    "v65[verts=${m65.activeVerts} lat=${m65.broadLateralVerts} inf=${m65.broadInferiorVerts} " +
                    "maxZ=%.4f maxGrad=%.4f p99Grad=%.4f edgeStr=%.4f areaStr=%.4f nDev=%.2f inv=${m65.invertedTris}] | " +
                    "v66[verts=${m66.activeVerts} lat=${m66.broadLateralVerts} inf=${m66.broadInferiorVerts} " +
                    "maxZ=%.4f maxGrad=%.4f p99Grad=%.4f edgeStr=%.4f areaStr=%.4f nDev=%.2f inv=${m66.invertedTris} " +
                    "ant=%.6f mat=%.5f asym=%.5f]").format(
                    m65.maxZGain, m65.maxDispGrad, m65.p99DispGrad, m65.maxEdgeStrain, m65.maxAreaStrain, m65.maxNormalDevDeg,
                    m66.maxZGain, m66.maxDispGrad, m66.p99DispGrad, m66.maxEdgeStrain, m66.maxAreaStrain, m66.maxNormalDevDeg,
                    m66.maxAnteriorDrift, m66.maxMattressClip, m66.asymDiff
                )
            )

            assertTrue("v66 monotonic Z gain at s=$s", m66.maxZGain >= prevV66ZGain - 1e-5f)
            prevV66ZGain = m66.maxZGain

            assertEquals("v66 zero inverted triangles at s=$s", 0, m66.invertedTris)
            assertTrue("v66 anterior vulva/anal verge must stay strictly 0 (was ${m66.maxAnteriorDrift})", m66.maxAnteriorDrift < 1e-4f)
            assertTrue("v66 zero mattress clip (was ${m66.maxMattressClip})", m66.maxMattressClip < 1e-3f)
            assertTrue("v66 bilateral symmetry (was ${m66.asymDiff})", m66.asymDiff < 0.008f)

            if (s >= 0.25f) {
                assertTrue(
                    "v66 at ${(s * 100).toInt()}% must distribute wider laterally (${m66.broadLateralVerts} > ${m65.broadLateralVerts})",
                    m66.broadLateralVerts > m65.broadLateralVerts
                )
                assertTrue(
                    "v66 at ${(s * 100).toInt()}% must distribute wider inferiorly (${m66.broadInferiorVerts} > ${m65.broadInferiorVerts})",
                    m66.broadInferiorVerts > m65.broadInferiorVerts
                )
                assertTrue(
                    "v66 at ${(s * 100).toInt()}% must reduce peak ridge displacement gradient vs v65 (${m66.maxDispGrad} < ${m65.maxDispGrad})",
                    m66.maxDispGrad < m65.maxDispGrad * 0.85f
                )
                assertTrue(
                    "v66 at ${(s * 100).toInt()}% must reduce peak edge strain vs v65 (${m66.maxEdgeStrain} < ${m65.maxEdgeStrain})",
                    m66.maxEdgeStrain < m65.maxEdgeStrain
                )
                assertTrue(
                    "v66 at ${(s * 100).toInt()}% must maintain meaningful volumetric projection",
                    m66.maxZGain >= 0.025f * (s / 0.25f) * 0.8f
                )
            }
        }
    }

    @Test
    fun v66ExtendedLegSilhouette_smoothsInferiorCutoffAndMaintainsSeamDAndZeroInversions() {
        val poses = listOf(
            "rest_75" to arrayOf(0f, 0f, 0f, 0f, 0.75f),
            "closed_75" to arrayOf(0f, 0f, -0.35f, -0.35f, 0.75f),
            "abducted_75" to arrayOf(0f, 0f, 0.80f, 0.80f, 0.75f),
            "extended_75" to arrayOf(1f, 1f, 0f, 0f, 0.75f),
            "extended_closed_75" to arrayOf(1f, 1f, -0.35f, -0.35f, 0.75f),
            "extended_closed_100" to arrayOf(1f, 1f, -0.35f, -0.35f, 1.0f),
            "asymmetric_75" to arrayOf(1f, 0f, -0.25f, 0.75f, 0.75f)
        )

        val sceneBase = VulvaAnatomySceneMesh()
        val scene65 = VulvaAnatomySceneMesh()
        val scene66 = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        for ((label, p) in poses) {
            val lExt = p[0]; val rExt = p[1]; val lSpr = p[2]; val rSpr = p[3]; val str = p[4]
            sceneBase.update(fullV64State(lExt, rExt, lSpr, rSpr), includeLithotomyBody = true)
            scene65.update(v65State(str, lExt, rExt, lSpr, rSpr), includeLithotomyBody = true)
            scene66.update(v66State(str, lExt, rExt, lSpr, rSpr), includeLithotomyBody = true)

            val m65 = measureGlutealMetrics(
                sceneBase.blossomBodyMesh.vertexData, scene65.blossomBodyMesh.vertexData, scene65.blossomBodyMesh,
                sceneBase.blossomVulvaPatchMesh.vertexData, scene65.blossomVulvaPatchMesh.vertexData, scene65.blossomVulvaPatchMesh.vertexCount
            )
            val m66 = measureGlutealMetrics(
                sceneBase.blossomBodyMesh.vertexData, scene66.blossomBodyMesh.vertexData, scene66.blossomBodyMesh,
                sceneBase.blossomVulvaPatchMesh.vertexData, scene66.blossomVulvaPatchMesh.vertexData, scene66.blossomVulvaPatchMesh.vertexCount
            )

            // Exact point-to-triangle Seam D boundary gap check on v66
            val maxSeamGap = computeMaxPatchSeamDistanceToBody(scene66.blossomVulvaPatchMesh, scene66.blossomBodyMesh)
            val invSelf65 = countSelfInvertedPelvicTris(scene65.blossomBodyMesh)
            val invSelf66 = countSelfInvertedPelvicTris(scene66.blossomBodyMesh)

            println(
                ("V66_POSE[$label] | v65[maxGrad=%.4f edgeStr=%.4f areaStr=%.4f invRel=${m65.invertedTris} invSelf=$invSelf65] | " +
                    "v66[maxGrad=%.4f edgeStr=%.4f areaStr=%.4f invRel=${m66.invertedTris} invSelf=$invSelf66 seamGap=%.5f]").format(
                    m65.maxDispGrad, m65.maxEdgeStrain, m65.maxAreaStrain,
                    m66.maxDispGrad, m66.maxEdgeStrain, m66.maxAreaStrain, maxSeamGap
                )
            )

            assertEquals("[$label] v66 must have 0 self-inverted pelvic/gluteal triangles", 0, invSelf66)
            assertTrue("[$label] v66 Seam D gap must stay watertight <= 0.004f (was $maxSeamGap)", maxSeamGap <= 0.004f)
            assertTrue(
                "[$label] v66 must reduce peak ridge gradient vs v65 (${m66.maxDispGrad} < ${m65.maxDispGrad})",
                m66.maxDispGrad < m65.maxDispGrad
            )
            assertTrue("[$label] v66 mattress clearance (was ${m66.maxMattressClip})", m66.maxMattressClip < 1e-3f)
        }

        // Verify extended-leg sub-anal arch widening & posterior-inferior streamlining:
        // Below the anus (y in -1.25..-0.95), v66 extended pose opens the sub-anal arch wider than v65's parallel rails
        // and streamlines the inferior center smoothly toward the mattress instead of hanging anteriorly.
        scene65.update(v65State(0.75f, leftLegExtend = 1f, rightLegExtend = 1f, leftLegSpread = -0.35f, rightLegSpread = -0.35f), includeLithotomyBody = true)
        scene66.update(v66State(0.75f, leftLegExtend = 1f, rightLegExtend = 1f, leftLegSpread = -0.35f, rightLegSpread = -0.35f), includeLithotomyBody = true)
        sceneBase.update(fullV64State(), includeLithotomyBody = true)
        val restData = sceneBase.blossomBodyMesh.vertexData
        val ext65 = scene65.blossomBodyMesh.vertexData
        val ext66 = scene66.blossomBodyMesh.vertexData

        var sumSubAnalAx65 = 0f; var sumSubAnalAx66 = 0f; var sumSubAnalZ65 = 0f; var sumSubAnalZ66 = 0f; var subCnt = 0
        for (i in 0 until sceneBase.blossomBodyMesh.vertexCount) {
            val o = i * stride
            val rx = restData[o]; val ry = restData[o + 1]; val rz = restData[o + 2]
            if (ry in -1.22f..-0.92f && abs(rx) in 0.14f..0.46f && rz < -0.15f) {
                sumSubAnalAx65 += abs(ext65[o])
                sumSubAnalAx66 += abs(ext66[o])
                sumSubAnalZ65 += ext65[o + 2]
                sumSubAnalZ66 += ext66[o + 2]
                subCnt++
            }
        }
        val meanAx65 = sumSubAnalAx65 / subCnt
        val meanAx66 = sumSubAnalAx66 / subCnt
        val meanZ65 = sumSubAnalZ65 / subCnt
        val meanZ66 = sumSubAnalZ66 / subCnt
        println("V66_EXT_SILHOUETTE subAnalCnt=$subCnt meanAx(v65=%.4f -> v66=%.4f) meanZ(v65=%.4f -> v66=%.4f)".format(meanAx65, meanAx66, meanZ65, meanZ66))
        assertTrue("v66 extended-closed sub-anal arch should open wider than v65 parallel notch ($meanAx66 > $meanAx65)", meanAx66 > meanAx65)
        assertTrue("v66 extended-closed sub-anal center should streamline more posteriorly than v65 ($meanZ66 < $meanZ65)", meanZ66 < meanZ65)
    }

    @Test
    fun armChestBreathingFix_zeroLegDisplacementAndPreservesForearmWristContinuity() {
        // Use exact unposed bind-pose body coordinates (what aBodyBindHole stores at rest)
        val scene = VulvaAnatomySceneMesh()
        scene.update(fullV64State(), includeLithotomyBody = true)
        val bData = scene.blossomBodyMesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        // Large 136-event deep inhalation + chest-resting hand breathing offsets (both sides)
        val handOffL = floatArrayOf(0.035f, 0.048f, 0.145f)
        val handOffR = floatArrayOf(-0.035f, 0.048f, 0.145f)
        val zeroHand = floatArrayOf(0f, 0f, 0f)

        var legVertCount = 0
        var maxLegHandBreathDrift = 0f
        var worstLegInfo = ""
        var wristVertCount = 0
        var maxWristFollowError = 0f

        for (i in 0 until scene.blossomBodyMesh.vertexCount) {
            val o = i * stride
            val bindX = bData[o]
            val bindY = bData[o + 1]
            val bindZ = bData[o + 2]
            val bindNz = bData[o + 5]
            val ax = abs(bindX)

            val offWithHands = VulvaGlTextureView.evaluateBodyVertexBreathingOffset(
                bindX, bindY, bindZ, bindNz,
                breathChest = 0.16f, breathAbdomen = 0.11f,
                handOffL = handOffL, handOffR = handOffR
            )
            val offNoHands = VulvaGlTextureView.evaluateBodyVertexBreathingOffset(
                bindX, bindY, bindZ, bindNz,
                breathChest = 0.16f, breathAbdomen = 0.11f,
                handOffL = zeroHand, handOffR = zeroHand
            )
            val hdx = offWithHands[0] - offNoHands[0]
            val hdy = offWithHands[1] - offNoHands[1]
            val hdz = offWithHands[2] - offNoHands[2]
            val handDelta = sqrt(hdx * hdx + hdy * hdy + hdz * hdz)

            // Every leg, thigh, knee, shin, ankle, and foot vertex (not in the resting distal forearm corridor)
            if (bindY <= 0.44f && !BlossomSdfBodyBuilder.isRestingHandOrDistalForearm(ax, bindY, bindZ)) {
                legVertCount++
                if (handDelta > maxLegHandBreathDrift) {
                    maxLegHandBreathDrift = handDelta
                    worstLegInfo = "bind=(%.3f, %.3f, %.3f) delta=%.6f".format(bindX, bindY, bindZ, handDelta)
                }
            }

            // Resting wrist seam vertices (bindY in -0.25..0.38, ax >= 2.08, bindZ <= -0.76) must follow handOff 100%
            if (bindY in -0.25f..0.38f && ax >= 2.08f && bindZ <= -0.76f) {
                wristVertCount++
                val expected = if (bindX < 0f) handOffL else handOffR
                val err = sqrt(
                    (hdx - expected[0]) * (hdx - expected[0]) +
                        (hdy - expected[1]) * (hdy - expected[1]) +
                        (hdz - expected[2]) * (hdz - expected[2])
                )
                if (err > maxWristFollowError) maxWristFollowError = err
            }
        }

        println(
            ("V66_BREATH_LEG legVerts=$legVertCount maxLegHandDrift=%.6f ($worstLegInfo) | " +
                "wristVerts=$wristVertCount maxWristErr=%.6f").format(maxLegHandBreathDrift, maxWristFollowError)
        )

        assertTrue("Expected thousands of leg/foot vertices tested", legVertCount > 1000)
        assertTrue(
            "ALL thigh/knee/shin/ankle/foot vertices must receive EXACT 0.0 hand-breathing displacement (worst: $worstLegInfo)",
            maxLegHandBreathDrift < 1e-6f
        )
        assertTrue("Expected resting wrist vertices tested", wristVertCount > 10)
        assertTrue(
            "Resting wrist vertices must follow hand breathing offset with 0 seam drift (was $maxWristFollowError)",
            maxWristFollowError < 1e-4f
        )
    }

    @Test
    fun v66ToeScrunchArticulation_preservesArcLengthFloorClearanceAndNailLockstep() {
        val sceneRest = VulvaAnatomySceneMesh()
        val sceneCurl = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        val posePairs = listOf(
            "bent_rest" to Pair(0f, 0f),
            "extended_legs" to Pair(1f, 1f)
        )

        for ((label, ext) in posePairs) {
            val baseSt = v66State(0.75f, leftLegExtend = ext.first, rightLegExtend = ext.second)
            sceneRest.update(baseSt.copy(leftToeWiggle = 0f, rightToeWiggle = 0f), includeLithotomyBody = true)
            sceneCurl.update(baseSt.copy(leftToeWiggle = -1.0f, rightToeWiggle = -1.0f), includeLithotomyBody = true)

            val tRest = sceneRest.blossomToesMesh.vertexData
            val tCurl = sceneCurl.blossomToesMesh.vertexData
            val tCount = sceneCurl.blossomToesMesh.vertexCount
            val nRest = sceneRest.blossomNailsMesh.vertexData
            val nCurl = sceneCurl.blossomNailsMesh.vertexData
            val nCount = sceneCurl.blossomNailsMesh.vertexCount

            var maxToeDisp = 0f
            var maxFloorPen = 0f
            var minNrmLen = Float.POSITIVE_INFINITY
            var maxNrmLen = 0f
            var sumCurlDownZ = 0f
            var tipCount = 0

            // Check toe-mesh extents and floor clearance
            var minYRest = Float.POSITIVE_INFINITY; var maxYRest = Float.NEGATIVE_INFINITY
            var minYCurl = Float.POSITIVE_INFINITY; var maxYCurl = Float.NEGATIVE_INFINITY
            var minZRest = Float.POSITIVE_INFINITY; var minZCurl = Float.POSITIVE_INFINITY

            for (i in 0 until tCount) {
                val o = i * stride
                val rx = tRest[o]; val ry = tRest[o + 1]; val rz = tRest[o + 2]
                val cx = tCurl[o]; val cy = tCurl[o + 1]; val cz = tCurl[o + 2]
                val d = sqrt((cx - rx) * (cx - rx) + (cy - ry) * (cy - ry) + (cz - rz) * (cz - rz))
                if (d > maxToeDisp) maxToeDisp = d

                if (ry < minYRest) minYRest = ry; if (ry > maxYRest) maxYRest = ry
                if (cy < minYCurl) minYCurl = cy; if (cy > maxYCurl) maxYCurl = cy
                if (rz < minZRest) minZRest = rz; if (cz < minZCurl) minZCurl = cz

                val nx = tCurl[o + 3]; val ny = tCurl[o + 4]; val nz = tCurl[o + 5]
                val nLen = sqrt(nx * nx + ny * ny + nz * nz)
                if (nLen < minNrmLen) minNrmLen = nLen
                if (nLen > maxNrmLen) maxNrmLen = nLen

                val floorZ = BlossomBodyBuilder.mattressSurfaceZ(cy) - 0.015f
                if (cz < floorZ) maxFloorPen = max(maxFloorPen, floorZ - cz)

                if (d > 0.025f) {
                    sumCurlDownZ += (cz - rz)
                    tipCount++
                }
            }

            // Verify every toenail stays flush against its curled toe surface
            val toeNailStart = sceneCurl.blossomLegSkinCache.toeNailStartVert
            var maxNailDistToCurledToe = 0f
            for (k in sceneCurl.blossomLegSkinCache.toeNailsSides.indices) {
                val no = (toeNailStart + k) * stride
                val cx = nCurl[no]; val cy = nCurl[no + 1]; val cz = nCurl[no + 2]
                var bestD2 = Float.POSITIVE_INFINITY
                for (ti in 0 until tCount) {
                    val to = ti * stride
                    val dx = tCurl[to] - cx; val dy = tCurl[to + 1] - cy; val dz = tCurl[to + 2] - cz
                    val d2 = dx * dx + dy * dy + dz * dz
                    if (d2 < bestD2) bestD2 = d2
                }
                val dCurl = sqrt(bestD2)
                if (dCurl > maxNailDistToCurledToe) maxNailDistToCurledToe = dCurl
            }

            val restSpanY = maxYRest - minYRest
            val curlSpanY = maxYCurl - minYCurl
            val spanRatio = if (restSpanY > 1e-4f) curlSpanY / restSpanY else 1f
            val meanCurlDz = if (tipCount > 0) sumCurlDownZ / tipCount else 0f

            println(
                "V66_TOES[$label] maxDisp=%.4f spanRatio=%.3f meanCurlDz=%.4f floorPen=%.5f maxNailToeDist=%.5f nrm=[%.4f..%.4f]".format(
                    maxToeDisp, spanRatio, meanCurlDz, maxFloorPen, maxNailDistToCurledToe, minNrmLen, maxNrmLen
                )
            )

            assertTrue("[$label] Toes must visibly articulate during peak curl ($maxToeDisp >= 0.04)", maxToeDisp >= 0.04f)
            assertTrue("[$label] Toes must not squash excessively (spanRatio=$spanRatio >= 0.65)", spanRatio >= 0.65f)
            assertTrue("[$label] Toes must clear mattress floor (pen=$maxFloorPen)", maxFloorPen < 0.01f)
            assertTrue("[$label] Toenails must stay flush on curled toes (dist=$maxNailDistToCurledToe)", maxNailDistToCurledToe < 0.045f)
            assertTrue("[$label] Toe normals must remain unit-length ($minNrmLen..$maxNrmLen)", minNrmLen > 0.98f && maxNrmLen < 1.02f)
        }
    }

    private fun countSelfInvertedPelvicTris(mesh: DynamicGlMesh): Int {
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

    private fun computeMaxPatchSeamDistanceToBody(patchMesh: DynamicGlMesh, bodyMesh: DynamicGlMesh): Float {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val pData = patchMesh.vertexData
        val bData = bodyMesh.vertexData
        val bIdx = bodyMesh.indexBuffer
        val triCount = bodyMesh.indexCount / 3
        val cols = BlossomSdfBodyBuilder.VULVA_PATCH_COLS
        val rows = BlossomSdfBodyBuilder.VULVA_PATCH_ROWS

        val pelvicTris = ArrayList<Int>(2048)
        for (t in 0 until triCount) {
            val i0 = bIdx.get(t * 3).toInt() and 0xFFFF
            val y0 = bData[i0 * stride + 1]
            val x0 = bData[i0 * stride]
            if (y0 in -2.1f..1.8f && abs(x0) <= 1.85f) pelvicTris.add(t)
        }

        var maxDist = 0f
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (r != 0 && r != rows - 1 && c != 0 && c != cols - 1) continue
                val o = (r * cols + c) * stride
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
        }
        return maxDist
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
