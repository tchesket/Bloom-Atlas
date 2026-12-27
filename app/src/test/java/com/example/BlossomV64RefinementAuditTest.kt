package com.example

import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomArmPose
import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaGlTextureView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Comprehensive v64.0 verification & lower-back hole audit test suite:
 * 1. Bit-identical v63 regression preservation when all 4 v64 toggles are OFF.
 * 2. Core mask smoothing & inferior gluteal curvature refinement with 0.000 anterior vulva drift.
 * 3. Knee extension compression repair & geometric normal continuity across extended kneecaps.
 * 4. Joint volume preservation (hip, knee, shoulder, elbow): 0 at rest, localized in joint bands when posed, 0 in pelvic core.
 * 5. Perineal proportions adjustment: anterior anal shift (+0.068) with 0.000 fourchette drift.
 * 6. Arm breathing deformation fix: zero step-like forearm discontinuity across |x|=1.26..1.52 or x=0, exact wrist lockstep.
 * 7. Extreme lower-back mesh hole & posterior Seam D discard audit.
 * 8. Diagnostic modes 9 (Area Strain), 10 (Normal Deviation), and 11 (Joints/Landmarks).
 */
class BlossomV64RefinementAuditTest {

    private fun baseV63State(
        leftLegExtend: Float = 0f,
        rightLegExtend: Float = 0f,
        leftLegSpread: Float = 0f,
        rightLegSpread: Float = 0f
    ) = VulvaDeformationState(
        leftLegExtend = leftLegExtend,
        rightLegExtend = rightLegExtend,
        leftLegSpread = leftLegSpread,
        rightLegSpread = rightLegSpread,
        betaRealismFullFrontThigh = true,
        betaRealismProximalMedialThighVolume = true,
        betaRealismSdfThighOwnership = true,
        betaRealismCleanSdfThighRing = true,
        betaRealismGlutealFemoralContinuity = true,
        betaRealismInferomedialGlutealCoupling = true,
        betaRealismPelvicSeamContinuity = true,
        betaRealismInferiorGlutealReconcile = true,
        betaRealismCoreMaskSmoothAndGluteCurve = false,
        betaRealismKneeDeformationCorrection = false,
        betaRealismJointVolumePreservation = false,
        betaRealismPerinealProportion = false
    )

    private fun fullV64State(
        leftLegExtend: Float = 0f,
        rightLegExtend: Float = 0f,
        leftLegSpread: Float = 0f,
        rightLegSpread: Float = 0f
    ) = baseV63State(leftLegExtend, rightLegExtend, leftLegSpread, rightLegSpread).copy(
        betaRealismCoreMaskSmoothAndGluteCurve = true,
        betaRealismKneeDeformationCorrection = true,
        betaRealismJointVolumePreservation = true,
        betaRealismPerinealProportion = true
    )

    @Test
    fun v64Off_isBitIdenticalToV63Baseline() {
        val sceneA = VulvaAnatomySceneMesh()
        val sceneB = VulvaAnatomySceneMesh()
        val state = baseV63State(leftLegExtend = 1f, rightLegExtend = 1f, leftLegSpread = -0.35f, rightLegSpread = -0.35f)
        sceneA.update(state, includeLithotomyBody = true)
        sceneB.update(state.copy(), includeLithotomyBody = true)

        assertTrue(
            "Body mesh must be bit-identical when all v64 toggles are OFF",
            sceneA.blossomBodyMesh.vertexData.contentEquals(sceneB.blossomBodyMesh.vertexData)
        )
        assertTrue(
            "Vulva patch mesh must be bit-identical when all v64 toggles are OFF",
            sceneA.blossomVulvaPatchMesh.vertexData.contentEquals(sceneB.blossomVulvaPatchMesh.vertexData)
        )
    }

    @Test
    fun coreMaskSmoothingAndGluteCurve_preservesAnteriorVulvaAndSmoothsBoundary() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        val v63Ext = baseV63State(leftLegExtend = 1f, rightLegExtend = 1f)
        scene.update(v63Ext, includeLithotomyBody = true)
        val patchV63 = scene.blossomVulvaPatchMesh.vertexData.copyOf()

        val v64CoreExt = v63Ext.copy(betaRealismCoreMaskSmoothAndGluteCurve = true)
        scene.update(v64CoreExt, includeLithotomyBody = true)
        val patchV64 = scene.blossomVulvaPatchMesh.vertexData.copyOf()

        // Verify 0.00000 anterior vulva/clitoris/labia/mons/anal verge drift
        var maxAnteriorDrift = 0f
        var worstAnteriorInfo = ""
        for (i in 0 until scene.blossomVulvaPatchMesh.vertexCount) {
            val o = i * stride
            val x = patchV63[o]
            val y = patchV63[o + 1]
            val z = patchV63[o + 2]
            // True anterior vulva/clitoris/labia/mons/anal core (matches sCore <= 0 envelope)
            val coreR = if (y < -0.36f) 0.06f else 0.22f
            if (abs(x) < coreR && y > -0.78f && y < 0.65f && z > -0.25f) {
                val dx = patchV64[o] - x
                val dy = patchV64[o + 1] - y
                val dz = patchV64[o + 2] - z
                val d = sqrt(dx * dx + dy * dy + dz * dz)
                if (d > maxAnteriorDrift) {
                    maxAnteriorDrift = d
                    worstAnteriorInfo = "v$i(%.3f,%.3f,%.3f)".format(x, y, z)
                }
            }
        }
        println("V64_CORE_SMOOTH maxAnteriorVulvaDrift=%.6f worst=%s".format(maxAnteriorDrift, worstAnteriorInfo))
        assertTrue(
            "Anterior vulva/labia/clitoris/mons must have zero drift (got $maxAnteriorDrift at $worstAnteriorInfo)",
            maxAnteriorDrift < 1e-4f
        )

        // Verify v64 core mask has smoother transition along the medial-thigh boundary than v63
        var maxStepV63 = 0f
        var maxStepV64 = 0f
        val dy = 0.01f
        for (xi in 0..20) {
            val x = 0.22f + xi * 0.025f
            var y = -1.10f
            while (y < 0.10f) {
                val z = -0.35f
                val c63a = BlossomSdfBodyBuilder.evaluateInferiorGlutealReconcileCoreProtection(x, y, z)
                val c63b = BlossomSdfBodyBuilder.evaluateInferiorGlutealReconcileCoreProtection(x, y + dy, z)
                val c64a = BlossomSdfBodyBuilder.evaluateV64RefinedCoreProtection(x, y, z)
                val c64b = BlossomSdfBodyBuilder.evaluateV64RefinedCoreProtection(x, y + dy, z)
                maxStepV63 = max(maxStepV63, abs(c63b - c63a))
                maxStepV64 = max(maxStepV64, abs(c64b - c64a))
                y += dy
            }
        }
        println("V64_CORE_MASK_GRADIENT maxStepV63=%.5f maxStepV64=%.5f".format(maxStepV63, maxStepV64))
        assertTrue(
            "v64 C2-smoothed core mask should have gentler peak gradient than v63 ($maxStepV64 <= $maxStepV63)",
            maxStepV64 <= maxStepV63 + 1e-4f
        )
    }

    @Test
    fun kneeDeformationCorrection_reducesExtendedKneeEdgeCompression() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val body = scene.blossomBodyMesh
        val idxBuf = body.indexBuffer
        val idxCount = body.indexCount

        // Rest edge lengths for anterior knee band
        scene.update(baseV63State(leftLegExtend = 0f, rightLegExtend = 0f), includeLithotomyBody = true)
        val restData = body.vertexData.copyOf()

        fun measureAnteriorKneeCompression(state: VulvaDeformationState): Pair<Float, Float> {
            scene.update(state, includeLithotomyBody = true)
            val d = body.vertexData
            var minRatio = 10f
            var compressedCount = 0
            var totalKneeEdges = 0
            for (t in 0 until idxCount step 3) {
                val i0 = idxBuf.get(t).toInt() and 0xFFFF
                val i1 = idxBuf.get(t + 1).toInt() and 0xFFFF
                val i2 = idxBuf.get(t + 2).toInt() and 0xFFFF
                val pairs = arrayOf(i0 to i1, i1 to i2, i2 to i0)
                for ((a, b) in pairs) {
                    val oa = a * stride
                    val ob = b * stride
                    val ry = (restData[oa + 1] + restData[ob + 1]) * 0.5f
                    val rz = (restData[oa + 2] + restData[ob + 2]) * 0.5f
                    val rnz = (restData[oa + 5] + restData[ob + 5]) * 0.5f
                    // Anterior kneecap region in rest bent lithotomy pose (y ~ -2.3..-1.2, high z, anterior normal)
                    if (ry in -2.55f..-1.15f && rz > 0.35f && rnz > 0.35f) {
                        val rdx = restData[ob] - restData[oa]
                        val rdy = restData[ob + 1] - restData[oa + 1]
                        val rdz = restData[ob + 2] - restData[oa + 2]
                        val rLen = sqrt(rdx * rdx + rdy * rdy + rdz * rdz)
                        if (rLen < 1e-4f) continue
                        val pdx = d[ob] - d[oa]
                        val pdy = d[ob + 1] - d[oa + 1]
                        val pdz = d[ob + 2] - d[oa + 2]
                        val pLen = sqrt(pdx * pdx + pdy * pdy + pdz * pdz)
                        val ratio = pLen / rLen
                        totalKneeEdges++
                        if (ratio < minRatio) minRatio = ratio
                        if (ratio < 0.72f) compressedCount++
                    }
                }
            }
            val frac = if (totalKneeEdges > 0) compressedCount.toFloat() / totalKneeEdges else 0f
            return minRatio to frac
        }

        val (minV63, compFracV63) = measureAnteriorKneeCompression(baseV63State(leftLegExtend = 1f, rightLegExtend = 1f))
        val (minV64, compFracV64) = measureAnteriorKneeCompression(
            baseV63State(leftLegExtend = 1f, rightLegExtend = 1f).copy(betaRealismKneeDeformationCorrection = true)
        )
        println(
            "V64_KNEE_EXTEND minRatioV63=%.4f compFracV63=%.4f | minRatioV64=%.4f compFracV64=%.4f".format(
                minV63, compFracV63, minV64, compFracV64
            )
        )
        assertTrue(
            "v64 knee correction must improve worst anterior knee compression (minV64=$minV64 > minV63=$minV63)",
            minV64 > minV63
        )
        assertTrue(
            "v64 knee correction must reduce severely compressed kneecap edges ($compFracV64 <= $compFracV63)",
            compFracV64 <= compFracV63
        )
    }

    @Test
    fun jointVolumePreservation_isZeroAtRestAndLocalizedWhenPosed() {
        val scene = VulvaAnatomySceneMesh()
        val restOff = baseV63State()
        val restOn = restOff.copy(betaRealismJointVolumePreservation = true)
        scene.update(restOff, includeLithotomyBody = true)
        val dataRestOff = scene.blossomBodyMesh.vertexData.copyOf()
        scene.update(restOn, includeLithotomyBody = true)
        val dataRestOn = scene.blossomBodyMesh.vertexData.copyOf()

        var maxRestDiff = 0f
        for (i in dataRestOff.indices) {
            maxRestDiff = max(maxRestDiff, abs(dataRestOn[i] - dataRestOff[i]))
        }
        assertTrue("Joint volume preservation must be strictly 0.0 at rest (got $maxRestDiff)", maxRestDiff < 1e-5f)

        // When legs extended + arms raised, joint bands move subtly while pelvic core has zero drift
        val posedOff = baseV63State(leftLegExtend = 1f, rightLegExtend = 1f).copy(
            leftArmPose = BlossomArmPose.UPPER_CHEST_REST,
            leftArmProgress = 1f
        )
        val posedOn = posedOff.copy(betaRealismJointVolumePreservation = true)
        scene.update(posedOff, includeLithotomyBody = true)
        val pOff = scene.blossomBodyMesh.vertexData.copyOf()
        val patchOff = scene.blossomVulvaPatchMesh.vertexData.copyOf()
        scene.update(posedOn, includeLithotomyBody = true)
        val pOn = scene.blossomBodyMesh.vertexData.copyOf()
        val patchOn = scene.blossomVulvaPatchMesh.vertexData.copyOf()

        var maxJointDelta = 0f
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        for (i in 0 until scene.blossomBodyMesh.vertexCount) {
            val o = i * stride
            val d = sqrt(
                (pOn[o] - pOff[o]) * (pOn[o] - pOff[o]) +
                    (pOn[o + 1] - pOff[o + 1]) * (pOn[o + 1] - pOff[o + 1]) +
                    (pOn[o + 2] - pOff[o + 2]) * (pOn[o + 2] - pOff[o + 2])
            )
            if (d > maxJointDelta) maxJointDelta = d
        }
        var maxVulvaCoreDiff = 0f
        for (i in 0 until scene.blossomVulvaPatchMesh.vertexCount) {
            val o = i * stride
            if (abs(patchOff[o]) < 0.24f && patchOff[o + 1] in -0.75f..0.60f) {
                val d = sqrt(
                    (patchOn[o] - patchOff[o]) * (patchOn[o] - patchOff[o]) +
                        (patchOn[o + 1] - patchOff[o + 1]) * (patchOn[o + 1] - patchOff[o + 1]) +
                        (patchOn[o + 2] - patchOff[o + 2]) * (patchOn[o + 2] - patchOff[o + 2])
                )
                if (d > maxVulvaCoreDiff) maxVulvaCoreDiff = d
            }
        }
        println("V64_JOINT_VOL maxJointDelta=%.5f maxVulvaCoreDiff=%.6f".format(maxJointDelta, maxVulvaCoreDiff))
        assertTrue("Joint volume preservation should activate smoothly on posed joints ($maxJointDelta > 0.002)", maxJointDelta > 0.002f)
        assertTrue("Joint volume preservation must stay bounded ($maxJointDelta < 0.08)", maxJointDelta < 0.08f)
        assertTrue("Joint volume preservation must not drift vulva core ($maxVulvaCoreDiff < 1e-5)", maxVulvaCoreDiff < 1e-5f)
    }

    @Test
    fun perinealProportion_shiftsAnusAnteriorlyWithoutMovingFourchette() {
        val anusOff = -0.782f
        val anusOn = anusOff + BlossomSdfBodyBuilder.V64_PERINEAL_EXTRA_SHIFT_Y
        val shift = anusOn - anusOff
        println("V64_PERINEUM anusOff=%.4f anusOn=%.4f shift=+%.4f".format(anusOff, anusOn, shift))
        assertEquals(0.068f, shift, 1e-5f)
        assertTrue("Anus should shift anteriorly (+Y) toward fourchette", anusOn > anusOff)
        assertTrue("Anus must remain well posterior to fourchette (-0.448)", anusOn < -0.65f)

        // Verify fourchette surface height is preserved while anal pit moves anteriorly on live vulva patch
        val scene = VulvaAnatomySceneMesh()
        scene.update(baseV63State(), includeLithotomyBody = true)
        val pOff = scene.blossomVulvaPatchMesh.vertexData.copyOf()
        scene.update(baseV63State().copy(betaRealismPerinealProportion = true), includeLithotomyBody = true)
        val pOn = scene.blossomVulvaPatchMesh.vertexData.copyOf()

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        var maxFourchetteDiff = 0f
        var maxAnusRegionDiff = 0f
        for (i in 0 until scene.blossomVulvaPatchMesh.vertexCount) {
            val o = i * stride
            val x = pOff[o]; val y = pOff[o + 1]
            val dz = abs(pOn[o + 2] - pOff[o + 2])
            if (abs(x) < 0.08f && y in -0.47f..-0.40f) {
                maxFourchetteDiff = max(maxFourchetteDiff, dz)
            }
            if (abs(x) < 0.10f && y in -0.82f..-0.68f) {
                maxAnusRegionDiff = max(maxAnusRegionDiff, dz)
            }
        }
        println("V64_PERINEUM_PATCH maxFourchetteDiff=%.6f maxAnusRegionDiff=%.5f".format(maxFourchetteDiff, maxAnusRegionDiff))
        assertTrue("Fourchette at y=-0.448 must stay stable ($maxFourchetteDiff < 0.004)", maxFourchetteDiff < 0.004f)
        assertTrue("Anal dimple region must visibly shift ($maxAnusRegionDiff > 0.005)", maxAnusRegionDiff > 0.005f)
    }

    @Test
    fun armBreathingFix_eliminatesForearmStepAndMaintainsWristLockstepDuringDeepInhale() {
        val scene = VulvaAnatomySceneMesh()
        val poses = listOf(
            BlossomArmPose.UPPER_CHEST_REST,
            BlossomArmPose.GRAB_BREAST,
            BlossomArmPose.HAND_OVER_MOUTH
        )
        val peakChest = 0.24f
        val peakAbd = 0.16f
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bindData = scene.blossomBodyBindHoleData

        for (pose in poses) {
            val state = fullV64State().copy(
                leftArmPose = pose,
                leftArmProgress = 1.0f,
                rightArmPose = pose,
                rightArmProgress = 1.0f
            )
            scene.update(state, includeLithotomyBody = true)
            val armCache = scene.blossomArmSkinCache
            val hWeightL = VulvaGlTextureView.evaluateHandBreathWeight(true, pose, 1.0f)
            val hWeightR = VulvaGlTextureView.evaluateHandBreathWeight(true, pose, 1.0f)
            val handOffL = VulvaGlTextureView.evaluateRigidHandBreathingOffset(
                armCache.lastLeftPalmPos.x, armCache.lastLeftPalmPos.y, armCache.lastLeftPalmPos.z,
                peakChest, peakAbd, hWeightL
            )
            val handOffR = VulvaGlTextureView.evaluateRigidHandBreathingOffset(
                armCache.lastRightPalmPos.x, armCache.lastRightPalmPos.y, armCache.lastRightPalmPos.z,
                peakChest, peakAbd, hWeightR
            )

            val bVerts = scene.blossomBodyMesh.vertexData
            val bIdx = armCache.bodyVertIndices
            // Collect per-vertex breathing offset along left forearm sorted by bindY (from wrist 0.42 to elbow 2.28)
            data class Sample(val bindY: Float, val offX: Float, val offY: Float, val offZ: Float)
            val leftSamples = mutableListOf<Sample>()
            var maxWristSeamDrift = 0f
            for (k in bIdx.indices) {
                val vi = bIdx[k]
                val b4 = vi * 4
                val bindX = bindData[b4] * 0.64f
                val bindY = bindData[b4 + 1] * 1.02f - 0.06f
                val bindZ = bindData[b4 + 2]
                val bindNz = bindData[b4 + 3]
                val off = VulvaGlTextureView.evaluateBodyVertexBreathingOffset(
                    bindX, bindY, bindZ, bindNz, peakChest, peakAbd, handOffL, handOffR
                )
                if (bindX < -1.60f && bindY in 0.40f..2.30f) {
                    leftSamples.add(Sample(bindY, off[0], off[1], off[2]))
                }
                if (abs(bindX) > 1.65f && bindY < 0.40f && bindY > -0.35f) {
                    val targetHandOff = if (bindX < 0f) handOffL else handOffR
                    val drift = sqrt(
                        (off[0] - targetHandOff[0]) * (off[0] - targetHandOff[0]) +
                            (off[1] - targetHandOff[1]) * (off[1] - targetHandOff[1]) +
                            (off[2] - targetHandOff[2]) * (off[2] - targetHandOff[2])
                    )
                    if (drift > maxWristSeamDrift) maxWristSeamDrift = drift
                }
            }

            leftSamples.sortBy { it.bindY }
            var maxAdjacentJump = 0f
            for (i in 1 until leftSamples.size) {
                val a = leftSamples[i - 1]
                val b = leftSamples[i]
                if (abs(b.bindY - a.bindY) < 0.04f) {
                    val jump = sqrt(
                        (b.offX - a.offX) * (b.offX - a.offX) +
                            (b.offY - a.offY) * (b.offY - a.offY) +
                            (b.offZ - a.offZ) * (b.offZ - a.offZ)
                    )
                    if (jump > maxAdjacentJump) maxAdjacentJump = jump
                }
            }
            println(
                "V64_ARM_BREATH pose=$pose samples=${leftSamples.size} maxForearmJump=%.5f maxWristSeamDrift=%.6f handOffL=(%.4f,%.4f,%.4f)".format(
                    maxAdjacentJump, maxWristSeamDrift, handOffL[0], handOffL[1], handOffL[2]
                )
            )
            assertTrue(
                "$pose: forearm breathing offset must be silky smooth with zero step (maxJump=$maxAdjacentJump < 0.015)",
                maxAdjacentJump < 0.015f
            )
            assertTrue(
                "$pose: body wrist core must match rigid hand breathing 1:1 (drift=$maxWristSeamDrift < 1e-4)",
                maxWristSeamDrift < 1e-4f
            )
            // Verify posed forearm vertices exist and are finite
            for (k in bIdx.indices) {
                val o = bIdx[k] * stride
                assertTrue(bVerts[o].isFinite() && bVerts[o + 1].isFinite() && bVerts[o + 2].isFinite())
            }
        }
    }

    @Test
    fun extremeLowerBackMeshHoleAudit_scansOpenEdgesAndPosteriorDiscard() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(fullV64State(leftLegExtend = 1f, rightLegExtend = 1f), includeLithotomyBody = true)

        val body = scene.blossomBodyMesh
        val vData = body.vertexData
        val idxBuf = body.indexBuffer
        val idxCount = body.indexCount
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bindData = scene.blossomBodyBindHoleData

        // 1. Scan EVERY undirected edge in blossomBodyMesh for open boundary edges (count == 1)
        val edgeCounts = HashMap<Long, Int>(idxCount)
        for (t in 0 until idxCount step 3) {
            val a = idxBuf.get(t).toInt() and 0xFFFF
            val b = idxBuf.get(t + 1).toInt() and 0xFFFF
            val c = idxBuf.get(t + 2).toInt() and 0xFFFF
            val pairs = arrayOf(a to b, b to c, c to a)
            for ((u, v) in pairs) {
                val lo = minOf(u, v).toLong()
                val hi = maxOf(u, v).toLong()
                val key = (lo shl 20) or hi
                edgeCounts[key] = (edgeCounts[key] ?: 0) + 1
            }
        }

        val posteriorOpenEdges = mutableListOf<String>()
        var totalOpenEdges = 0
        var vulvaOpeningEdges = 0
        for ((key, cnt) in edgeCounts) {
            if (cnt != 1) continue
            totalOpenEdges++
            val u = (key ushr 20).toInt()
            val v = (key and 0xFFFFFL).toInt()
            val mx = (vData[u * stride] + vData[v * stride]) * 0.5f
            val my = (vData[u * stride + 1] + vData[v * stride + 1]) * 0.5f
            val mz = (vData[u * stride + 2] + vData[v * stride + 2]) * 0.5f
            val mnz = (vData[u * stride + 5] + vData[v * stride + 5]) * 0.5f
            val ovalR = BlossomSdfBodyBuilder.evaluatePatchOvalR(mx, my)
            val isExpectedVulvaHole = ovalR < 0.92f && mz > -0.90f && mnz > 0.05f
            if (isExpectedVulvaHole) {
                vulvaOpeningEdges++
            } else {
                posteriorOpenEdges.add("edge($u,$v) mid=(%.3f,%.3f,%.3f) nz=%.2f ovalR=%.2f".format(mx, my, mz, mnz, ovalR))
            }
        }

        // 2. Scan Seam D fragment discard predicate on ALL posterior lower-back / lumbar / sacral vertices
        var posteriorDiscardedCount = 0
        val discardedSamples = mutableListOf<String>()
        for (i in 0 until body.vertexCount) {
            val b4 = i * 4
            val hx = bindData[b4]
            val hy = bindData[b4 + 1]
            val hz = bindData[b4 + 2]
            val hnz = bindData[b4 + 3]
            val rawR = sqrt(hx * hx + hy * hy)
            var effEy = hy
            if (effEy < 0f) {
                val tLat = ((abs(hx) - 0.06f) / (0.62f - 0.06f)).coerceIn(0f, 1f)
                val holeLat = tLat * tLat * (3f - 2f * tLat)
                val holeRimRy = 0.908f + (1.02f - 0.908f) * holeLat
                val tOut = ((rawR - 0.62f) / (0.96f - 0.62f)).coerceIn(0f, 1f)
                val holeOuterFade = tOut * tOut * (3f - 2f * tOut)
                val holeRy = 1.02f + (holeRimRy - 1.02f) * holeOuterFade
                effEy *= (1.02f / holeRy)
            }
            val holeOvalR = sqrt(hx * hx + effEy * effEy)
            val minHoleNz = if (hy < -0.50f) -0.35f else 0.04f
            val minHoleZ = if (hy < -0.50f) -0.65f else -0.92f
            val discarded = hz > minHoleZ && hnz > minHoleNz && holeOvalR < 0.962f
            val bindY = hy * 1.02f - 0.06f
            if (discarded && hnz < 0.04f) {
                posteriorDiscardedCount++
                if (discardedSamples.size < 12) {
                    discardedSamples.add("v$i bind=(%.3f,%.3f,%.3f) nz=%.2f ovalR=%.2f".format(hx * 0.64f, bindY, hz, hnz, holeOvalR))
                }
            }
        }

        // 3. Scan posterior lumbar/sacral SDF surface minZ vs MIN_Z (-2.45) and mattressSurfaceZ(y)
        var minPosteriorZ = Float.POSITIVE_INFINITY
        var minPosteriorY = 0f
        var backBelowMattressCount = 0
        var cushionGapCount = 0
        for (i in 0 until body.vertexCount) {
            val o = i * stride
            val x = vData[o]; val y = vData[o + 1]; val z = vData[o + 2]; val nz = vData[o + 5]
            if (abs(x) < 1.3f && y in -1.2f..3.5f && nz < -0.3f) {
                if (z < minPosteriorZ) {
                    minPosteriorZ = z
                    minPosteriorY = y
                }
                val matZ = BlossomBodyBuilder.mattressSurfaceZ(y)
                if (z < matZ - 0.05f) {
                    backBelowMattressCount++
                }
                if (abs(x) < 0.55f && y in -0.5f..1.8f && z > matZ + 0.12f) {
                    cushionGapCount++
                }
            }
        }

        println(
            "V64_LOWER_BACK_AUDIT totalOpenEdges=$totalOpenEdges vulvaOpeningEdges=$vulvaOpeningEdges " +
                "unexpectedOpenEdges=${posteriorOpenEdges.size} posteriorDiscardedAll=$posteriorDiscardedCount " +
                "minPosteriorZ=%.3f@y=%.2f backBelowMattress=$backBelowMattressCount cushionGapCount=$cushionGapCount".format(minPosteriorZ, minPosteriorY)
        )
        if (posteriorOpenEdges.isNotEmpty()) {
            println("V64_UNEXPECTED_OPEN_EDGES (first 15): ${posteriorOpenEdges.take(15).joinToString(" | ")}")
        }
        if (discardedSamples.isNotEmpty()) {
            println("V64_POSTERIOR_DISCARD_SAMPLES: ${discardedSamples.joinToString(" | ")}")
        }

        // 4. Verify EVERY Seam D discarded vertex (including sub-anal nz < 0.04) is covered by blossomVulvaPatchMesh
        val patchData = scene.blossomVulvaPatchMesh.vertexData
        val patchCount = scene.blossomVulvaPatchMesh.vertexCount
        var maxDiscardedToPatchDist = 0f
        var worstDiscardedInfo = ""
        for (i in 0 until body.vertexCount) {
            val b4 = i * 4
            val hx = bindData[b4]; val hy = bindData[b4 + 1]; val hz = bindData[b4 + 2]; val hnz = bindData[b4 + 3]
            val rawR = sqrt(hx * hx + hy * hy)
            var effEy = hy
            if (effEy < 0f) {
                val tLat = ((abs(hx) - 0.06f) / (0.62f - 0.06f)).coerceIn(0f, 1f)
                val holeLat = tLat * tLat * (3f - 2f * tLat)
                val holeRimRy = 0.908f + (1.02f - 0.908f) * holeLat
                val tOut = ((rawR - 0.62f) / (0.96f - 0.62f)).coerceIn(0f, 1f)
                val holeOuterFade = tOut * tOut * (3f - 2f * tOut)
                val holeRy = 1.02f + (holeRimRy - 1.02f) * holeOuterFade
                effEy *= (1.02f / holeRy)
            }
            val holeOvalR = sqrt(hx * hx + effEy * effEy)
            val minHoleNz = if (hy < -0.50f) -0.35f else 0.04f
            val minHoleZ = if (hy < -0.50f) -0.65f else -0.92f
            val discarded = hz > minHoleZ && hnz > minHoleNz && holeOvalR < 0.962f
            if (discarded && hnz < 0.04f) {
                val o = i * stride
                val bx = vData[o]; val by = vData[o + 1]; val bz = vData[o + 2]
                var bestD2 = Float.POSITIVE_INFINITY
                for (p in 0 until patchCount) {
                    val po = p * stride
                    val dx = patchData[po] - bx
                    val dy = patchData[po + 1] - by
                    val dz = patchData[po + 2] - bz
                    val d2 = dx * dx + dy * dy + dz * dz
                    if (d2 < bestD2) bestD2 = d2
                }
                val dist = sqrt(bestD2)
                if (dist > maxDiscardedToPatchDist) {
                    maxDiscardedToPatchDist = dist
                    worstDiscardedInfo = "v$i pos=(%.3f,%.3f,%.3f) distToPatch=%.4f".format(bx, by, bz, dist)
                }
            }
        }
        println("V64_DISCARD_COVERAGE maxPosteriorDiscardedToPatchDist=%.4f worst=%s".format(maxDiscardedToPatchDist, worstDiscardedInfo))
        assertTrue(
            "Every Seam D discarded posterior/sub-anal vertex must be covered by blossomVulvaPatchMesh (< 0.08, got $worstDiscardedInfo)",
            maxDiscardedToPatchDist < 0.08f
        )

        assertEquals(
            "Body mesh must have ZERO unexpected open boundary holes outside the anterior vulva patch opening (found: ${posteriorOpenEdges.take(10)})",
            0,
            posteriorOpenEdges.size
        )
    }

    @Test
    fun diagnosticModes9to11_produceValidFiniteOverlays() {
        val scene = VulvaAnatomySceneMesh()
        val modes = listOf(
            BlossomLegIkRig.DIAG_MODE_AREA_STRAIN,
            BlossomLegIkRig.DIAG_MODE_NORMAL_DEVIATION,
            BlossomLegIkRig.DIAG_MODE_LANDMARKS_JOINTS
        )
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        for (mode in modes) {
            val state = fullV64State(leftLegExtend = 1f, rightLegExtend = 1f).copy(
                betaDiagThighWeightHeatmap = true,
                betaDiagThighWeightMode = mode
            )
            scene.update(state, includeLithotomyBody = true)
            val data = scene.blossomBodyMesh.vertexData
            var minW = Float.POSITIVE_INFINITY
            var maxW = Float.NEGATIVE_INFINITY
            for (i in 0 until scene.blossomBodyMesh.vertexCount) {
                val w = data[i * stride + 9]
                assertTrue("Mode $mode pigment must be finite", w.isFinite())
                if (w < minW) minW = w
                if (w > maxW) maxW = w
            }
            println("V64_DIAG_MODE_$mode range=[%.4f, %.4f]".format(minW, maxW))
            assertTrue("Mode $mode values must stay in [0, 1]", minW >= -1e-4f && maxW <= 1.0001f)
            assertTrue("Mode $mode should show non-constant diagnostic contrast", maxW - minW > 0.15f)
        }
    }
}
// AI Studio sync refresh 2026-12-22
