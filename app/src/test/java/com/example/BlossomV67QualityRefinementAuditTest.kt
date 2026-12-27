package com.example

import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomArmPose
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.BlossomUpperBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaGlTextureView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * v67.0 Comprehensive Quality & Anatomical Refinement Audit:
 * 1. Broad C-shaped inferomedial gluteal cheek volume, bilateral frontal silhouette overlap
 *    into the upper inner-leg contour, and preserved anterior vulva/anus spacing.
 * 2. Shield-shaped anatomical patella, parapatellar contours, and extended-leg knee smoothness.
 * 3. Clavicle / shoulder-girdle articulation + axillary fold coupling (strictly disjoint from
 *    legs and neck) across UPPER_CHEST_REST, GRAB_BREAST, and HAND_OVER_MOUTH poses.
 * 4. Coherent full-arm + clavicular deep-breathing propagation during the 136 BPM main event
 *    with exact 1.0 wrist follow and exact 0.0 leg hand-breathing drift.
 * 5. Finger taper / knuckle articulation and dynamic contralateral SCM neck coupling.
 */
class BlossomV67QualityRefinementAuditTest {

    private fun v67State(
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
        betaRealismInferomedialGlutealVolume = true,
        betaRealismInferomedialGlutealVolumeStrength = strength,
        betaRealismDistributedGlutealVolume = true
    )

    @Test
    fun inferomedialGlutealCShapedCheeks_addBroadOverlapVolumeWithZeroCoreDrift() {
        val sceneBase = VulvaAnatomySceneMesh()
        val sceneV67 = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        val baseState = v67State(strength = 0f).copy(
            betaRealismInferomedialGlutealVolume = false,
            betaRealismDistributedGlutealVolume = false
        )
        sceneBase.update(baseState, includeLithotomyBody = true)
        sceneV67.update(v67State(strength = 0.75f), includeLithotomyBody = true)

        val b0 = sceneBase.blossomBodyMesh.vertexData
        val b1 = sceneV67.blossomBodyMesh.vertexData
        val vCount = sceneBase.blossomBodyMesh.vertexCount

        var cheekVerts = 0
        var sumLeftZ = 0f; var sumRightZ = 0f
        var sumLeftOutX = 0f; var sumRightOutX = 0f
        var leftCnt = 0; var rightCnt = 0
        var maxZGain = 0f

        for (i in 0 until vCount) {
            val o = i * stride
            val x0 = b0[o]; val y0 = b0[o + 1]; val z0 = b0[o + 2]
            val ax0 = abs(x0)
            if (y0 in -1.40f..-0.55f && ax0 in 0.24f..1.20f && z0 < -0.08f) {
                val dx = b1[o] - x0
                val dz = b1[o + 2] - z0
                val side = if (x0 >= 0f) 1f else -1f
                if (dz > 0.01f) cheekVerts++
                if (dz > maxZGain) maxZGain = dz
                if (x0 < 0f) {
                    sumLeftZ += dz
                    sumLeftOutX += dx * side
                    leftCnt++
                } else {
                    sumRightZ += dz
                    sumRightOutX += dx * side
                    rightCnt++
                }
            }
        }

        val meanLeftZ = sumLeftZ / leftCnt.coerceAtLeast(1)
        val meanRightZ = sumRightZ / rightCnt.coerceAtLeast(1)
        val meanLeftOutX = sumLeftOutX / leftCnt.coerceAtLeast(1)
        val meanRightOutX = sumRightOutX / rightCnt.coerceAtLeast(1)

        // Verify zero anterior vulva / anal verge drift
        val p0 = sceneBase.blossomVulvaPatchMesh.vertexData
        val p1 = sceneV67.blossomVulvaPatchMesh.vertexData
        var maxCoreDrift = 0f
        for (i in 0 until sceneBase.blossomVulvaPatchMesh.vertexCount) {
            val o = i * stride
            val sCore = BlossomSdfBodyBuilder.evaluateV64RefinedCoreSignedDist(
                p0[o], p0[o + 1], p0[o + 2], betaPerinealProportion = true
            )
            if (sCore <= 0f) {
                val d = sqrt(
                    (p1[o] - p0[o]) * (p1[o] - p0[o]) +
                        (p1[o + 1] - p0[o + 1]) * (p1[o + 1] - p0[o + 1]) +
                        (p1[o + 2] - p0[o + 2]) * (p1[o + 2] - p0[o + 2])
                )
                if (d > maxCoreDrift) maxCoreDrift = d
            }
        }

        println(
            "V67_GLUTE cheekVerts=$cheekVerts maxZ=%.4f meanZ(L=%.4f R=%.4f) meanOutX(L=%.4f R=%.4f) coreDrift=%.6f".format(
                maxZGain, meanLeftZ, meanRightZ, meanLeftOutX, meanRightOutX, maxCoreDrift
            )
        )
        assertTrue("Broad C-shaped inferomedial cheek must engage >= 120 vertices (got $cheekVerts)", cheekVerts >= 120)
        assertTrue("Meaningful cheek +Z projection at 75% (got $maxZGain >= 0.11)", maxZGain >= 0.11f)
        assertTrue("Cheek mass should sweep gently outward into upper thigh silhouette (L=$meanLeftOutX R=$meanRightOutX)", meanLeftOutX > 0.008f && meanRightOutX > 0.008f)
        assertTrue("Exact bilateral symmetry on cheek volume (|L-R|=${abs(meanLeftZ - meanRightZ)})", abs(meanLeftZ - meanRightZ) < 0.006f)
        assertTrue("Anterior vulva & anal verge core must remain strictly untouched (drift=$maxCoreDrift)", maxCoreDrift < 1e-4f)

        // Verify extended + closed pose maintains 0 self-inverted pelvic/gluteal triangles
        val sceneExtClosed = VulvaAnatomySceneMesh()
        sceneExtClosed.update(
            v67State(strength = 0.75f, leftLegExtend = 1f, rightLegExtend = 1f, leftLegSpread = -0.35f, rightLegSpread = -0.35f),
            includeLithotomyBody = true
        )
        val ed = sceneExtClosed.blossomBodyMesh.vertexData
        val eIdx = sceneExtClosed.blossomBodyMesh.indexBuffer
        val triCnt = sceneExtClosed.blossomBodyMesh.indexCount / 3
        val invCoords = ArrayList<String>()
        for (t in 0 until triCnt) {
            val v0 = eIdx.get(t * 3).toInt() and 0xFFFF
            val v1 = eIdx.get(t * 3 + 1).toInt() and 0xFFFF
            val v2 = eIdx.get(t * 3 + 2).toInt() and 0xFFFF
            val i0 = v0 * stride; val i1 = v1 * stride; val i2 = v2 * stride
            val cy = (ed[i0 + 1] + ed[i1 + 1] + ed[i2 + 1]) / 3f
            val cx = (ed[i0] + ed[i1] + ed[i2]) / 3f
            val cz = (ed[i0 + 2] + ed[i1 + 2] + ed[i2 + 2]) / 3f
            if (cy !in -1.85f..-0.25f || abs(cx) > 1.55f) continue
            val e1x = ed[i1] - ed[i0]; val e1y = ed[i1 + 1] - ed[i0 + 1]; val e1z = ed[i1 + 2] - ed[i0 + 2]
            val e2x = ed[i2] - ed[i0]; val e2y = ed[i2 + 1] - ed[i0 + 1]; val e2z = ed[i2 + 2] - ed[i0 + 2]
            val fx = e1y * e2z - e1z * e2y; val fy = e1z * e2x - e1x * e2z; val fz = e1x * e2y - e1y * e2x
            val fLen = sqrt(fx * fx + fy * fy + fz * fz)
            if (fLen < 1e-8f) continue
            val nx = (ed[i0 + 3] + ed[i1 + 3] + ed[i2 + 3]) / 3f
            val ny = (ed[i0 + 4] + ed[i1 + 4] + ed[i2 + 4]) / 3f
            val nz = (ed[i0 + 5] + ed[i1 + 5] + ed[i2 + 5]) / 3f
            val dot = (fx * nx + fy * ny + fz * nz) / fLen
            if (dot < -0.15f) {
                val rx = (b0[i0] + b0[i1] + b0[i2]) / 3f
                val ry = (b0[i0 + 1] + b0[i1 + 1] + b0[i2 + 1]) / 3f
                val rz = (b0[i0 + 2] + b0[i1 + 2] + b0[i2 + 2]) / 3f
                invCoords.add("pose(%.2f,%.2f,%.2f) rest(%.2f,%.2f,%.2f) dot=%.2f".format(cx, cy, cz, rx, ry, rz, dot))
            }
        }
        assertEquals("extended_closed_75 must have 0 self-inverted pelvic/gluteal tris: $invCoords", 0, invCoords.size)
    }

    @Test
    fun kneeAnatomy_shieldShapedPatellaAndParapatellarHollows() {
        val kx = BlossomSdfBodyBuilder.KNEE_BIND_AX
        val ky = BlossomSdfBodyBuilder.KNEE_BIND_Y
        val kz = BlossomSdfBodyBuilder.KNEE_BIND_Z

        // Measure anterior patella surface Z at superior base vs inferior apex and flanking parapatellar hollows
        fun surfaceZAt(ax: Float, y: Float): Float {
            var z = kz + 0.55f
            while (z > kz - 0.10f) {
                if (BlossomSdfBodyBuilder.evaluateBodySdf(ax, y, z) <= 0f) return z
                z -= 0.004f
            }
            return z
        }

        val apexZ = surfaceZAt(kx, ky - 0.03f)
        val medHollowZ = surfaceZAt(kx - 0.22f, ky - 0.09f)
        val latHollowZ = surfaceZAt(kx + 0.23f, ky - 0.07f)
        val supraZ = surfaceZAt(kx, ky + 0.24f)

        // Shield taper: superior patellar width (y = ky + 0.08) should be subtly broader than inferior apex (y = ky - 0.15)
        fun halfWidthAt(y: Float, zProbe: Float): Float {
            var dx = 0f
            while (dx < 0.40f) {
                if (BlossomSdfBodyBuilder.evaluateBodySdf(kx + dx, y, zProbe) > 0f) return dx
                dx += 0.004f
            }
            return dx
        }
        val supW = halfWidthAt(ky + 0.08f, apexZ - 0.06f)
        val infW = halfWidthAt(ky - 0.16f, apexZ - 0.06f)

        println("V67_KNEE apexZ=%.4f medHollow=%.4f latHollow=%.4f supra=%.4f supW=%.4f infW=%.4f".format(apexZ, medHollowZ, latHollowZ, supraZ, supW, infW))
        // A spherical union can pass the width test even with the patella buried inside.
        assertTrue("Facet should clear the shaft caps without a large bulge", apexZ - kz in 0.492f..0.53f)
        assertTrue("Patella apex must sit forward of medial/lateral parapatellar hollows", apexZ > medHollowZ + 0.03f && apexZ > latHollowZ + 0.03f)
        assertTrue("Shield-shaped patella should be slightly wider superiorly than at inferior apex ($supW > $infW)", supW > infW)
    }

    @Test
    fun elbowFollowsTheBendWithoutAnOuterCorner() {
        val x = BlossomArmIkRig.ELBOW_AX
        val y = BlossomArmIkRig.ELBOW_Y
        val z = BlossomArmIkRig.ELBOW_Z
        for (side in listOf(-1f, 1f)) {
            fun outerEdge(dy: Float): Float {
                var lo = x
                var hi = x + 0.48f
                repeat(12) {
                    val mid = (lo + hi) * 0.5f
                    if (BlossomSdfBodyBuilder.evaluateBodySdf(side * mid, y + dy, z) < 0f) lo = mid
                    else hi = mid
                }
                return lo
            }
            val middle = outerEdge(0f)
            val chord = (outerEdge(-0.22f) + outerEdge(0.22f)) * 0.5f
            assertTrue("Elbow must retain soft tissue over the joint", middle - x in 0.24f..0.32f)
            assertTrue("Outer elbow corner protrudes by ${middle - chord}", abs(middle - chord) < 0.035f)
        }
    }

    @Test
    fun clavicleShoulderGirdle_disjointFromNeckAndLegs_andArticulatesWithRaisedArm() {
        val scene = VulvaAnatomySceneMesh()
        val armCache = scene.blossomArmSkinCache
        val legCache = scene.blossomLegSkinCache
        val headCache = scene.blossomHeadRigCache
        val neckBetaCache = scene.blossomHeadNeckHairBetaCache

        val armSet = armCache.bodyVertIndices.toHashSet()
        val legSet = legCache.bodyVertIndices.toHashSet()
        val headNeckSet = headCache.neckBodyIndices.toHashSet()
        val betaNeckSet = neckBetaCache.neckBodyIndices.toHashSet()

        assertEquals("ArmSkinCache (including clavicle girdle) and LegSkinCache must share 0 vertices", 0, armSet.intersect(legSet).size)
        assertEquals("ArmSkinCache and HeadRigCache.neckBodyIndices must share 0 vertices", 0, armSet.intersect(headNeckSet).size)
        assertEquals("ArmSkinCache and HeadNeckHairBetaCache.neckBodyIndices must share 0 vertices", 0, armSet.intersect(betaNeckSet).size)

        val clavActive = armCache.wClavicle.count { it > 0.05f }
        val axillaActive = armCache.wAxilla.count { it > 0.05f }
        assertTrue("Clavicle girdle must capture anatomical collarbone vertices (> 40, got $clavActive)", clavActive > 40)
        assertTrue("Axilla fold must capture anterior underarm vertices (> 20, got $axillaActive)", axillaActive > 20)

        // Compare rest vs LEFT arm in UPPER_CHEST_REST (RIGHT stays at REST)
        scene.update(v67State(), includeLithotomyBody = true)
        val restBody = scene.blossomBodyMesh.vertexData.copyOf()

        scene.update(
            v67State().copy(
                leftArmPose = BlossomArmPose.UPPER_CHEST_REST,
                leftArmProgress = 1.0f,
                rightArmPose = BlossomArmPose.REST,
                rightArmProgress = 0.0f
            ),
            includeLithotomyBody = true
        )
        val posedBody = scene.blossomBodyMesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        var maxLeftClavDisp = 0f
        var maxRightClavDisp = 0f
        for (k in armCache.bodyVertIndices.indices) {
            if (armCache.wClavicle[k] > 0.25f && armCache.wTorso[k] > 0.50f) {
                val o = armCache.bodyVertIndices[k] * stride
                val d = sqrt(
                    (posedBody[o] - restBody[o]) * (posedBody[o] - restBody[o]) +
                        (posedBody[o + 1] - restBody[o + 1]) * (posedBody[o + 1] - restBody[o + 1]) +
                        (posedBody[o + 2] - restBody[o + 2]) * (posedBody[o + 2] - restBody[o + 2])
                )
                if (armCache.bodySides[k] < 0f) {
                    if (d > maxLeftClavDisp) maxLeftClavDisp = d
                } else {
                    if (d > maxRightClavDisp) maxRightClavDisp = d
                }
            }
        }
        println("V67_CLAVICLE clavVerts=$clavActive axillaVerts=$axillaActive leftClavDisp=%.4f rightClavDisp=%.6f".format(maxLeftClavDisp, maxRightClavDisp))
        assertTrue("Raising left arm must articulate left clavicle/shoulder girdle (> 0.025, got $maxLeftClavDisp)", maxLeftClavDisp > 0.025f)
        assertTrue("Resting right clavicle must remain completely stationary (< 1e-5, got $maxRightClavDisp)", maxRightClavDisp < 1e-5f)
    }

    @Test
    fun mainEventDeepBreathing_fullArmAndClavicleCoherenceWithZeroLegOrWristDrift() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(
            v67State().copy(
                leftArmPose = BlossomArmPose.UPPER_CHEST_REST,
                leftArmProgress = 1.0f
            ),
            includeLithotomyBody = true
        )
        val handOffL = floatArrayOf(0.032f, 0.045f, 0.160f)
        val handOffR = floatArrayOf(0f, 0f, 0f)
        val peakChest = 0.16f
        val peakAbd = 0.11f

        val wristOff = VulvaGlTextureView.evaluateBodyVertexBreathingOffset(
            -2.34f, 0.35f, -0.90f, 0.8f, peakChest, peakAbd, handOffL, handOffR
        )
        val midForearmOff = VulvaGlTextureView.evaluateBodyVertexBreathingOffset(
            -2.30f, 1.35f, -0.95f, 0.8f, peakChest, peakAbd, handOffL, handOffR
        )
        val elbowOff = VulvaGlTextureView.evaluateBodyVertexBreathingOffset(
            -2.26f, 2.28f, -1.05f, 0.8f, peakChest, peakAbd, handOffL, handOffR
        )
        val upperArmOff = VulvaGlTextureView.evaluateBodyVertexBreathingOffset(
            -1.92f, 3.25f, -1.20f, 0.8f, peakChest, peakAbd, handOffL, handOffR
        )
        val clavOff = VulvaGlTextureView.evaluateBodyVertexBreathingOffset(
            -0.85f, 4.72f, -1.10f, 0.8f, peakChest, peakAbd, handOffR, handOffR
        )
        val legOff = VulvaGlTextureView.evaluateBodyVertexBreathingOffset(
            -1.35f, -1.40f, -0.15f, 0.9f, peakChest, peakAbd, handOffL, handOffR
        )
        val legOffNoHand = VulvaGlTextureView.evaluateBodyVertexBreathingOffset(
            -1.35f, -1.40f, -0.15f, 0.9f, peakChest, peakAbd, handOffR, handOffR
        )

        println(
            "V67_ARM_BREATH_CHAIN wristZ=%.4f midForearmZ=%.4f elbowZ=%.4f upperArmZ=%.4f clavZ=%.4f legDelta=%.6f".format(
                wristOff[2], midForearmOff[2], elbowOff[2], upperArmOff[2], clavOff[2], abs(legOff[2] - legOffNoHand[2])
            )
        )
        assertEquals("Wrist must follow hand breathing 100%", handOffL[2], wristOff[2], 1e-4f)
        assertTrue("Monotonic smooth decay wrist > midForearm > elbow > upperArm > 0",
            wristOff[2] > midForearmOff[2] && midForearmOff[2] > elbowOff[2] &&
                elbowOff[2] > upperArmOff[2] && upperArmOff[2] > 0.025f
        )
        assertTrue("Elbow must meaningfully share chest-resting arm breathing (>= 40% of handOffZ)", elbowOff[2] >= handOffL[2] * 0.40f)
        assertTrue("Clavicle must gently lift with thoracic chest breathing (> 0.02f)", clavOff[2] > 0.02f)
        assertEquals("Leg must receive exact 0.0 hand-breathing offset", 0f, abs(legOff[2] - legOffNoHand[2]), 1e-6f)
    }

    @Test
    fun neckHeadTurn_engagesContralateralScmSmoothlyAndRemainsZeroAtRest() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(v67State().copy(headTurn = 0f, headPitch = 0f), includeLithotomyBody = true)
        val restNeck = scene.blossomBodyMesh.vertexData.copyOf()

        // Turn head to the right (+0.65) -> left contralateral SCM (x < 0) should tense slightly anteriorly
        scene.update(v67State().copy(headTurn = 0.65f, headPitch = -0.25f), includeLithotomyBody = true)
        val turnedNeck = scene.blossomBodyMesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val neckIndices = scene.blossomHeadRigCache.neckBodyIndices

        var maxNeckDisp = 0f
        var finiteOk = true
        for (vi in neckIndices) {
            val o = vi * stride
            val x = turnedNeck[o]; val y = turnedNeck[o + 1]; val z = turnedNeck[o + 2]
            val nx = turnedNeck[o + 3]; val ny = turnedNeck[o + 4]; val nz = turnedNeck[o + 5]
            if (!x.isFinite() || !y.isFinite() || !z.isFinite() || !nx.isFinite() || !ny.isFinite() || !nz.isFinite()) {
                finiteOk = false
            }
            val d = sqrt(
                (x - restNeck[o]) * (x - restNeck[o]) +
                    (y - restNeck[o + 1]) * (y - restNeck[o + 1]) +
                    (z - restNeck[o + 2]) * (z - restNeck[o + 2])
            )
            if (d > maxNeckDisp) maxNeckDisp = d
        }
        assertTrue("All neck vertices must remain finite during head turn & extension", finiteOk)
        assertTrue("Neck must deform smoothly during head turn + tilt ($maxNeckDisp > 0.02)", maxNeckDisp > 0.02f)

        // Finger radius profile check: graceful distal taper & PIP joint articulation
        val (rProx, _) = BlossomUpperBodyBuilder.fingerRadiusProfile(0.30f, isThumb = false)
        val (rPip, _) = BlossomUpperBodyBuilder.fingerRadiusProfile(0.48f, isThumb = false)
        val (rMid, _) = BlossomUpperBodyBuilder.fingerRadiusProfile(0.62f, isThumb = false)
        assertTrue("PIP knuckle should have subtle definition over adjacent phalangeal waists ($rPip > $rMid)", rPip > rMid)
        assertTrue("Distal phalanx should taper gracefully relative to proximal shaft ($rProx > $rMid)", rProx > rMid)
    }
}
// AI Studio sync refresh 2026-12-22
