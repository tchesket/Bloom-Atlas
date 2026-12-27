package com.example

import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomArmPose
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.BlossomUpperBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class BlossomV71RealismAuditTest {

    private fun v71State(
        strength: Float = 0.75f,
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
        betaRealismInferomedialGlutealVolume = strength > 0f,
        betaRealismInferomedialGlutealVolumeStrength = strength,
        betaRealismDistributedGlutealVolume = true
    )

    @Test
    fun singleClosedLeg_hasNoInvisibleMidlineWallOnFreeInnerThigh() {
        val scene = VulvaAnatomySceneMesh()
        // Left leg fully closed while right leg is wide open: left inner thigh must NOT flatten at |x| = 0.095
        scene.update(
            v71State(leftLegSpread = -0.35f, rightLegSpread = 0.80f),
            includeLithotomyBody = true
        )

        val d = scene.blossomBodyMesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        var innerThighVerts = 0
        var clampedAtOldWall = 0
        var minClosedInnerX = Float.POSITIVE_INFINITY
        for (i in 0 until scene.blossomBodyMesh.vertexCount) {
            val o = i * stride
            val x = d[o]; val y = d[o + 1]; val z = d[o + 2]
            if (x < 0f && y in -2.60f..-1.10f && z > -0.40f && abs(x) < 0.35f) {
                innerThighVerts++
                val ax = abs(x)
                if (ax < minClosedInnerX) minClosedInnerX = ax
                if (ax in 0.090f..0.102f) clampedAtOldWall++
            }
        }
        val wallRatio = if (innerThighVerts > 0) clampedAtOldWall.toFloat() / innerThighVerts else 0f
        println("V71_SINGLE_LEG innerThighVerts=$innerThighVerts clampedAtOldWall=$clampedAtOldWall ratio=$wallRatio minClosedInnerX=$minClosedInnerX")
        assertTrue("Single closed leg must NOT pile up onto a flat |x|=0.095 invisible wall (ratio=$wallRatio)", wallRatio < 0.22f)
    }

    @Test
    fun closedLegs_glutealCheeksSmooshAcrossOrangePatchAndBlueBodyWithZeroAnteriorDrift() {
        val restBase = VulvaAnatomySceneMesh()
        val closedBase = VulvaAnatomySceneMesh()
        val closedV71 = VulvaAnatomySceneMesh()
        val openV71 = VulvaAnatomySceneMesh()

        restBase.update(v71State(strength = 0f), includeLithotomyBody = true)
        closedBase.update(v71State(strength = 0f, leftLegSpread = -0.35f, rightLegSpread = -0.35f), includeLithotomyBody = true)
        openV71.update(v71State(leftLegSpread = 0.55f, rightLegSpread = 0.55f), includeLithotomyBody = true)
        closedV71.update(v71State(leftLegSpread = -0.35f, rightLegSpread = -0.35f), includeLithotomyBody = true)

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val pRest = restBase.blossomVulvaPatchMesh.vertexData
        val pClosedBase = closedBase.blossomVulvaPatchMesh.vertexData
        val pOpen = openV71.blossomVulvaPatchMesh.vertexData
        val pClosed = closedV71.blossomVulvaPatchMesh.vertexData
        var maxCoreDrift = 0f
        var patchPerianalGainVerts = 0
        var sumOpenPerianalAx = 0f
        var sumClosedPerianalAx = 0f
        var perianalCnt = 0
        for (i in 0 until restBase.blossomVulvaPatchMesh.vertexCount) {
            val o = i * stride
            val rx = pRest[o]; val ry = pRest[o + 1]; val rz = pRest[o + 2]
            val sCore = BlossomSdfBodyBuilder.evaluateV64RefinedCoreSignedDist(rx, ry, rz, betaPerinealProportion = true)
            if (sCore <= 0f) {
                val dx = pClosed[o] - pClosedBase[o]
                val dy = pClosed[o + 1] - pClosedBase[o + 1]
                val dz = pClosed[o + 2] - pClosedBase[o + 2]
                val dist = sqrt(dx * dx + dy * dy + dz * dz)
                if (dist > maxCoreDrift) maxCoreDrift = dist
            } else if (ry in -1.25f..-0.52f && abs(rx) in 0.14f..0.58f) {
                val dzGain = pOpen[o + 2] - rz
                if (dzGain > 0.008f) patchPerianalGainVerts++
                sumOpenPerianalAx += abs(pOpen[o])
                sumClosedPerianalAx += abs(pClosed[o])
                perianalCnt++
            }
        }
        val meanOpenAx = sumOpenPerianalAx / perianalCnt.coerceAtLeast(1)
        val meanClosedAx = sumClosedPerianalAx / perianalCnt.coerceAtLeast(1)
        println(
            "V71_GLUTE_SMOOSH patchPerianalGainVerts=$patchPerianalGainVerts meanOpenAx=$meanOpenAx meanClosedAx=$meanClosedAx coreDrift=$maxCoreDrift"
        )
        assertTrue("Anterior vulva & anal verge core drift must stay < 1e-4 (was $maxCoreDrift)", maxCoreDrift < 1e-4f)
        assertTrue("Orange vulva patch perianal cheek walls must participate in cheek dome ($patchPerianalGainVerts >= 20)", patchPerianalGainVerts >= 20)
        assertTrue("Closed legs must draw perianal/gluteal cheeks softly inward toward midline ($meanClosedAx < $meanOpenAx)", meanClosedAx < meanOpenAx - 0.015f)
    }

    @Test
    fun oneArmVPose_clearsLateralBreastAndKeepsSmoothWristAcrossBreastSizes() {
        for (side in floatArrayOf(-1f, +1f)) {
            for (bSize in floatArrayOf(0.0f, 0.50f, 1.0f)) {
                val ctx = BlossomArmIkRig.ArmPoseContext(breastSize = bSize)
                val sol = BlossomArmIkRig.solveSideArmPose(side, BlossomArmPose.SPREAD_LABIA_1H_V, 1.0f, ctx)
                val upperLen = (sol.elbow - sol.shoulder).len()
                val forearmLen = (sol.wrist - sol.elbow).len()
                assertTrue("Upper arm length exact (len=$upperLen)", abs(upperLen - BlossomArmIkRig.UPPER_ARM_LEN) < 0.003f)
                assertTrue("Forearm length exact (len=$forearmLen)", abs(forearmLen - BlossomArmIkRig.FOREARM_LEN) < 0.003f)

                val wristBendDeg = BlossomArmIkRig.forearmToPalmAngleDeg(sol)
                assertTrue(
                    "SPREAD_LABIA_1H_V wrist bend must stay < 48 deg (side=$side bSize=$bSize bend=$wristBendDeg)",
                    wristBendDeg < 48f
                )

                val breastTarget = BlossomUpperBodyBuilder.evaluateBreastDomeTarget(side, bSize)
                var minTorsoSdf = Float.POSITIVE_INFINITY
                var minBreastClear = Float.POSITIVE_INFINITY
                for (k in 0..7) {
                    val t = 0.35f + 0.65f * (k / 7f)
                    val pt = sol.shoulder + (sol.elbow - sol.shoulder) * t
                    if (pt.y in 1.20f..4.25f) {
                        val tSdf = BlossomArmIkRig.evaluateTorsoOnlySdfApprox(pt.x, pt.y, pt.z)
                        if (tSdf < minTorsoSdf) minTorsoSdf = tSdf
                        assertTrue(
                            "Upper arm must clear lateral torso/ribcage SDF (side=$side bSize=$bSize t=$t torsoSdf=$tSdf)",
                            tSdf >= 0.14f
                        )
                    }
                    val bDx = (pt.x - breastTarget.apexX) / (breastTarget.radiusXY * 1.18f).coerceAtLeast(0.25f)
                    val bDy = (pt.y - breastTarget.apexY) / (breastTarget.radiusXY * 1.12f).coerceAtLeast(0.25f)
                    val bR = sqrt(bDx * bDx + bDy * bDy)
                    if (bR < 1.02f) {
                        val bSurfZ = BlossomUpperBodyBuilder.evaluateBreastSurfaceZAt(pt.x, pt.y, breastTarget)
                        val clr = pt.z - bSurfZ
                        if (clr < minBreastClear) minBreastClear = clr
                        assertTrue(
                            "Upper arm over breast dome must clear breast surface (side=$side bSize=$bSize t=$t bR=$bR ptZ=${pt.z} bSurfZ=$bSurfZ)",
                            clr >= 0.10f
                        )
                    }
                }
                for (k in 0..5) {
                    val t = 0.05f + 0.75f * (k / 5f)
                    val pt = sol.elbow + (sol.wrist - sol.elbow) * t
                    if (pt.y in 1.20f..4.25f) {
                        val tSdf = BlossomArmIkRig.evaluateTorsoOnlySdfApprox(pt.x, pt.y, pt.z)
                        if (tSdf < minTorsoSdf) minTorsoSdf = tSdf
                        assertTrue(
                            "Forearm must clear torso/ribcage SDF (side=$side bSize=$bSize t=$t torsoSdf=$tSdf)",
                            tSdf >= 0.14f
                        )
                    }
                }
                println("V71_1HV side=$side bSize=$bSize wristBend=${"%.2f".format(wristBendDeg)} minTorsoSdf=${"%.3f".format(minTorsoSdf)} minBreastClr=${if (minBreastClear.isFinite()) "%.3f".format(minBreastClear) else "outside"}")
            }
        }
    }

    @Test
    fun faceHairHandsAndToesMeshes_areFiniteAndWellFormed() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(VulvaDeformationState(), includeLithotomyBody = true)
        val wisps = BlossomUpperBodyBuilder.buildBlossomHairWispsMesh()
        // 112 lush multi-tier ribbons (expanded from 78 in v74.0) * 7 cols * 16 rows = 12,544 vertices
        assertEquals("Expanded v74.0 hair wisps should have 112 ribbons (12544 verts)", 112 * 7 * 16, wisps.vertexCount)

        val meshes = listOf(
            "head" to scene.blossomHeadMesh,
            "hair" to scene.blossomHairMesh,
            "wisps" to wisps,
            "palms" to scene.blossomPalmsMesh,
            "hands" to scene.blossomHandsMesh,
            "toes" to scene.blossomToesMesh,
            "nails" to scene.blossomNailsMesh
        )
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        for ((name, m) in meshes) {
            assertTrue("$name must have vertices", m.vertexCount > 0)
            assertTrue("$name must have indices", m.indexCount > 0)
            for (i in 0 until m.vertexCount) {
                val o = i * stride
                for (k in 0 until 6) {
                    assertTrue("$name vert $i float $k must be finite", m.vertexData[o + k].isFinite())
                }
                val nx = m.vertexData[o + 3]; val ny = m.vertexData[o + 4]; val nz = m.vertexData[o + 5]
                val nLen = sqrt(nx * nx + ny * ny + nz * nz)
                assertTrue("$name vert $i normal must be unit length (got $nLen)", nLen in 0.90f..1.10f)
            }
        }
    }
}
// AI Studio sync refresh 2026-12-22
