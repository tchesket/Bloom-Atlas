package com.example

import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomArmPose
import com.example.ui.components.BlossomEyeColors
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

class BlossomArmIkRigTest {

    /** The finger mesh layout, and the row at the same place along a finger as [oldRow] of the original 18-row mesh. */
    private val FC = BlossomUpperBodyBuilder.FINGER_COLS
    private val FR = BlossomUpperBodyBuilder.FINGER_ROWS
    private fun fingerRow(oldRow: Int): Int =
        if (oldRow <= 12) kotlin.math.round(oldRow * (FR - 6) / 12f).toInt() else oldRow - 12 + (FR - 6)


    @Test
    fun analyticalTwoBoneIkPreservesExactBoneLengthsAcrossFullArc() {
        val samples = listOf(0.0f, 0.20f, 0.40f, 0.55f, 0.68f, 0.85f, 1.0f)
        for (side in listOf(-1f, 1f)) {
            for (p in samples) {
                val outer = if (p > 0.68f) BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET * ((p - 0.68f) / 0.32f) else 0f
                val sol = BlossomArmIkRig.solveSideArmIk(side, p, outer)
                val upperLen = (sol.elbow - sol.shoulder).len()
                val forearmLen = (sol.wrist - sol.elbow).len()
                assertTrue(
                    "Upper arm length must remain exact at side=$side p=$p: expected ${BlossomArmIkRig.UPPER_ARM_LEN}, got $upperLen",
                    abs(upperLen - BlossomArmIkRig.UPPER_ARM_LEN) < 0.002f
                )
                assertTrue(
                    "Forearm length must remain exact at side=$side p=$p: expected ${BlossomArmIkRig.FOREARM_LEN}, got $forearmLen",
                    abs(forearmLen - BlossomArmIkRig.FOREARM_LEN) < 0.002f
                )
                // Orthonormal right-handed hand frame (det = +1)
                val det = sol.poseHand.axisX.cross(sol.poseHand.axisY).dot(sol.poseHand.axisZ)
                assertTrue(
                    "Pose hand frame must be strictly right-handed (det ~= +1) at side=$side p=$p, got $det",
                    det in 0.99f..1.01f
                )
            }
        }
    }

    @Test
    fun armAndLegSkinCachesAreStrictlyDisjoint() {
        val scene = VulvaAnatomySceneMesh()
        val legSet = scene.blossomLegSkinCache.bodyVertIndices.toHashSet()
        val armSet = scene.blossomArmSkinCache.bodyVertIndices.toHashSet()
        assertTrue("ArmSkinCache should cover arm/forearm/palm vertices (> 600), got ${armSet.size}", armSet.size > 600)
        val overlap = legSet.intersect(armSet)
        assertEquals("ArmSkinCache and LegSkinCache must share 0 body vertices", 0, overlap.size)
    }

    @Test
    fun wristArcClearsAnteriorHipAndFingertipsAlignWithOpenedOuterLabia() {
        for (side in listOf(-1f, 1f)) {
            // Mid-arc hip clearance check
            val midSol = BlossomArmIkRig.solveSideArmIk(side, 0.35f, 0f)
            val hipSdf = BlossomSdfBodyBuilder.evaluateBodySdf(midSol.wrist.x, midSol.wrist.y, midSol.wrist.z)
            assertTrue(
                "Mid-arc wrist must clear anterior hip cleanly (SDF > 0.15) on side=$side, got $hipSdf at ${midSol.wrist}",
                hipSdf > 0.15f
            )

            // Final held pose fingertip contact alignment beside opened outer labia majora
            val indexTip = BlossomArmIkRig.computeFingertipWorldPosition(
                side = side,
                fingerIndex = 1,
                poseProgress = 1.0f,
                liveOuterSpread = BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET
            )
            val middleTip = BlossomArmIkRig.computeFingertipWorldPosition(
                side = side,
                fingerIndex = 2,
                poseProgress = 1.0f,
                liveOuterSpread = BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET
            )
            val thumbTip = BlossomArmIkRig.computeFingertipWorldPosition(
                side = side,
                fingerIndex = 0,
                poseProgress = 1.0f,
                liveOuterSpread = BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET
            )
            val pinkyTip = BlossomArmIkRig.computeFingertipWorldPosition(
                side = side,
                fingerIndex = 4,
                poseProgress = 1.0f,
                liveOuterSpread = BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET
            )

            val indexAx = indexTip.x * side
            val middleAx = middleTip.x * side
            assertTrue(
                "Index fingertip must reach opened outer labium on side=$side (ax in 0.22..0.72), got ax=$indexAx, tip=$indexTip",
                indexAx in 0.22f..0.72f
            )
            assertTrue(
                "Middle fingertip must reach opened outer labium on side=$side (ax in 0.22..0.72), got ax=$middleAx, tip=$middleTip",
                middleAx in 0.22f..0.72f
            )
            assertTrue(
                "Index & middle fingertips must sit cleanly in vulva vertical span (y in -0.38..0.38), got indexY=${indexTip.y}, middleY=${middleTip.y}",
                indexTip.y in -0.38f..0.38f && middleTip.y in -0.38f..0.38f
            )
            assertTrue(
                "Index & middle fingertips must sit gently on anterior labial surface (z in 0.04..0.52), got indexZ=${indexTip.z}, middleZ=${middleTip.z}",
                indexTip.z in 0.04f..0.52f && middleTip.z in 0.04f..0.52f
            )
            assertTrue(
                "Thumb should stay softly above/superior to middle tip on side=$side (thumbY=${thumbTip.y} > middleY=${middleTip.y})",
                thumbTip.y > middleTip.y + 0.25f
            )
            assertTrue(
                "Curled pinky should tuck neatly back toward palm out of vestibule sightline (pinkyY=${pinkyTip.y} > middleY=${middleTip.y} + 0.25)",
                pinkyTip.y > middleTip.y + 0.25f
            )
        }
    }

    @Test
    fun allTenFingersAndPalmsClearAnteriorThighsWithZeroClipping() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val poses = listOf(
            0.68f to 0.0f,
            0.85f to BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET * 0.5f,
            1.00f to BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET
        )
        for ((p, outer) in poses) {
            scene.update(
                VulvaDeformationState(
                    leftOuter = outer,
                    rightOuter = outer,
                    leftInner = outer,
                    rightInner = outer,
                    selfSpreadPose = p
                ),
                includeLithotomyBody = true
            )

            // 1. Check EVERY vertex of all 10 articulated fingers against Blossom's torso/pelvis/thigh SDF
            val hData = scene.blossomHandsMesh.vertexData
            var minFingerSdf = Float.POSITIVE_INFINITY
            var worstFingerInfo = ""
            for (i in 0 until scene.blossomHandsMesh.vertexCount) {
                val x = hData[i * stride]
                val y = hData[i * stride + 1]
                val z = hData[i * stride + 2]
                val sdf = BlossomSdfBodyBuilder.evaluateBodySdf(x, y, z)
                if (sdf < minFingerSdf) {
                    minFingerSdf = sdf
                    val fingerIdx = (i / (FC * FR)) % 5
                    val sideLabel = if (i < FC * FR * 5) "L" else "R"
                    worstFingerInfo = "$sideLabel finger#$fingerIdx at (${"%.2f".format(x)}, ${"%.2f".format(y)}, ${"%.2f".format(z)})"
                }
            }
            assertTrue(
                "ALL 10 fingers must stay strictly outside thighs & body (minFingerSdf > 0.005) at p=$p, got $minFingerSdf ($worstFingerInfo)",
                minFingerSdf > 0.005f
            )

            // 2. Check EVERY posed palm vertex in blossomBodyMesh (wHand > 0.75) AND parametric blossomPalmsMesh clears thighs & abdomen
            val bData = scene.blossomBodyMesh.vertexData
            val armCache = scene.blossomArmSkinCache
            var minPalmVertSdf = Float.POSITIVE_INFINITY
            for (k in armCache.bodyVertIndices.indices) {
                if (armCache.wHand[k] > 0.75f) {
                    val idx = armCache.bodyVertIndices[k] * stride
                    val sdf = BlossomSdfBodyBuilder.evaluateBodySdf(bData[idx], bData[idx + 1], bData[idx + 2])
                    if (sdf < minPalmVertSdf) minPalmVertSdf = sdf
                }
            }
            val pData = scene.blossomPalmsMesh.vertexData
            for (i in 0 until scene.blossomPalmsMesh.vertexCount) {
                val idx = i * stride
                val sdf = BlossomSdfBodyBuilder.evaluateBodySdf(pData[idx], pData[idx + 1], pData[idx + 2])
                if (sdf < minPalmVertSdf) minPalmVertSdf = sdf
            }
            assertTrue(
                "ALL posed palm vertices must stay strictly clear of thighs & body (minPalmVertSdf > 0.005) at p=$p, got $minPalmVertSdf",
                minPalmVertSdf > 0.005f
            )

            // 3. Check wrist & mid-palm centers stay cleanly above abdomen/groin/thigh
            for (side in listOf(-1f, 1f)) {
                val sol = BlossomArmIkRig.solveSideArmIk(side, p, outer)
                val wristSdf = BlossomSdfBodyBuilder.evaluateBodySdf(sol.wrist.x, sol.wrist.y, sol.wrist.z)
                val palmMid = sol.wrist + sol.poseHand.axisY * 0.45f
                val palmSdf = BlossomSdfBodyBuilder.evaluateBodySdf(palmMid.x, palmMid.y, palmMid.z)
                assertTrue(
                    "Wrist must stay cleanly above lower abdomen/hip (SDF > 0.10) at side=$side p=$p, got $wristSdf at ${sol.wrist}",
                    wristSdf > 0.10f
                )
                assertTrue(
                    "Palm center must stay cleanly above groin/thigh (SDF > 0.08) at side=$side p=$p, got $palmSdf at $palmMid",
                    palmSdf > 0.08f
                )
            }
        }
    }

    @Test
    fun posedBodyHandsAndNailsMaintainFiniteUnitNormalsOutwardWindingAndRestIdentity() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(VulvaDeformationState(selfSpreadPose = 0f), includeLithotomyBody = true)
        val restBodyCopy = scene.blossomBodyMesh.vertexData.copyOf()
        val restPalmsCopy = scene.blossomPalmsMesh.vertexData.copyOf()
        val restHandsCopy = scene.blossomHandsMesh.vertexData.copyOf()
        val restNailsCopy = scene.blossomNailsMesh.vertexData.copyOf()

        val testStates = listOf(
            VulvaDeformationState(selfSpreadPose = 0.50f, leftLegSpread = 0.80f, rightLegSpread = 0.80f),
            VulvaDeformationState(
                leftOuter = BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET,
                rightOuter = BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET,
                leftInner = BlossomArmIkRig.SELF_SPREAD_INNER_TARGET,
                rightInner = BlossomArmIkRig.SELF_SPREAD_INNER_TARGET,
                leftLegSpread = 0.80f,
                rightLegSpread = 0.80f,
                selfSpreadPose = 1.0f
            )
        )

        testStates.forEach { state ->
            scene.update(state, includeLithotomyBody = true)
            assertValidMesh(scene.blossomBodyMesh)
            assertValidMesh(scene.blossomPalmsMesh)
            assertValidMesh(scene.blossomHandsMesh)
            assertValidMesh(scene.blossomNailsMesh)
            assertOutwardWinding("blossomPalmsMesh(p=${state.selfSpreadPose})", scene.blossomPalmsMesh)
            assertOutwardWinding("blossomHandsMesh(p=${state.selfSpreadPose})", scene.blossomHandsMesh)
            assertOutwardWinding("blossomNailsMesh(p=${state.selfSpreadPose})", scene.blossomNailsMesh)
        }

        // Returning to p=0 with legs reset must restore exact rest coordinates
        scene.update(VulvaDeformationState(selfSpreadPose = 0f), includeLithotomyBody = true)
        var maxBodyDiff = 0f
        for (i in restBodyCopy.indices) {
            val d = abs(scene.blossomBodyMesh.vertexData[i] - restBodyCopy[i])
            if (d > maxBodyDiff) maxBodyDiff = d
        }
        var maxPalmsDiff = 0f
        for (i in restPalmsCopy.indices) {
            val d = abs(scene.blossomPalmsMesh.vertexData[i] - restPalmsCopy[i])
            if (d > maxPalmsDiff) maxPalmsDiff = d
        }
        var maxHandsDiff = 0f
        for (i in restHandsCopy.indices) {
            val d = abs(scene.blossomHandsMesh.vertexData[i] - restHandsCopy[i])
            if (d > maxHandsDiff) maxHandsDiff = d
        }
        var maxNailsDiff = 0f
        for (i in restNailsCopy.indices) {
            val d = abs(scene.blossomNailsMesh.vertexData[i] - restNailsCopy[i])
            if (d > maxNailsDiff) maxNailsDiff = d
        }
        assertTrue("Rest body identity must hold (< 1e-4), got $maxBodyDiff", maxBodyDiff < 1e-4f)
        assertTrue("Rest palms identity must hold (< 1e-4), got $maxPalmsDiff", maxPalmsDiff < 1e-4f)
        assertTrue("Rest hands identity must hold (< 1e-4), got $maxHandsDiff", maxHandsDiff < 1e-4f)
        assertTrue("Rest nails identity must hold (< 1e-4), got $maxNailsDiff", maxNailsDiff < 1e-4f)
    }

    @Test
    fun spreadPoseHasZeroUpperArmToTableSkinSpikes() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(VulvaDeformationState(selfSpreadPose = 0f), includeLithotomyBody = true)
        val restBody = scene.blossomBodyMesh.vertexData.copyOf()

        scene.update(
            VulvaDeformationState(
                leftOuter = BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET,
                rightOuter = BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET,
                leftInner = BlossomArmIkRig.SELF_SPREAD_INNER_TARGET,
                rightInner = BlossomArmIkRig.SELF_SPREAD_INNER_TARGET,
                selfSpreadPose = 1.0f
            ),
            includeLithotomyBody = true
        )

        val posedBody = scene.blossomBodyMesh.vertexData
        val idxBuf = scene.blossomBodyMesh.indexBuffer
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        idxBuf.position(0)

        var maxStretchRatio = 0f
        var maxEdgeLen = 0f
        var worstInfo = ""

        fun checkEdge(a: Int, b: Int) {
            val ba = a * stride
            val bb = b * stride
            val rdx = restBody[bb] - restBody[ba]
            val rdy = restBody[bb + 1] - restBody[ba + 1]
            val rdz = restBody[bb + 2] - restBody[ba + 2]
            val restLen = sqrt(rdx * rdx + rdy * rdy + rdz * rdz)
            if (restLen < 0.015f) return

            val pdx = posedBody[bb] - posedBody[ba]
            val pdy = posedBody[bb + 1] - posedBody[ba + 1]
            val pdz = posedBody[bb + 2] - posedBody[ba + 2]
            val posedLen = sqrt(pdx * pdx + pdy * pdy + pdz * pdz)
            val ratio = posedLen / restLen
            if (ratio > maxStretchRatio) {
                maxStretchRatio = ratio
                maxEdgeLen = posedLen
                worstInfo = "verts($a,$b) rest=(${"%.2f".format(restBody[ba])},${"%.2f".format(restBody[ba + 1])},${"%.2f".format(restBody[ba + 2])}) restLen=${"%.3f".format(restLen)} posedLen=${"%.3f".format(posedLen)}"
            }
        }

        var t = 0
        while (t + 2 < scene.blossomBodyMesh.indexCount) {
            val i0 = idxBuf.get(t).toInt() and 0xFFFF
            val i1 = idxBuf.get(t + 1).toInt() and 0xFFFF
            val i2 = idxBuf.get(t + 2).toInt() and 0xFFFF
            t += 3
            checkEdge(i0, i1)
            checkEdge(i1, i2)
            checkEdge(i2, i0)
        }

        assertTrue(
            "Spread pose must have ZERO arm-to-table spikes (maxEdgeStretchRatio < 2.60 and maxEdgeLen < 0.30), got ratio=$maxStretchRatio len=$maxEdgeLen ($worstInfo)",
            maxStretchRatio < 2.60f && maxEdgeLen < 0.30f
        )
    }

    private fun assertValidMesh(mesh: DynamicGlMesh) {
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        for (i in 0 until mesh.vertexCount) {
            val base = i * stride
            for (k in 0 until stride) {
                assertTrue("Vertex $i field $k must be finite", data[base + k].isFinite())
            }
            val nx = data[base + 3]
            val ny = data[base + 4]
            val nz = data[base + 5]
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            assertTrue("Vertex $i normal must be unit length, got $len", len in 0.96f..1.04f)
        }
    }

    private fun assertOutwardWinding(name: String, mesh: DynamicGlMesh) {
        val data = mesh.vertexData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val idxBuf = mesh.indexBuffer
        idxBuf.position(0)
        var aligned = 0
        var total = 0
        var t = 0
        while (t + 2 < mesh.indexCount) {
            val i0 = idxBuf.get(t).toInt() and 0xFFFF
            val i1 = idxBuf.get(t + 1).toInt() and 0xFFFF
            val i2 = idxBuf.get(t + 2).toInt() and 0xFFFF
            t += 3

            val b0 = i0 * stride
            val b1 = i1 * stride
            val b2 = i2 * stride

            val e1x = data[b1] - data[b0]
            val e1y = data[b1 + 1] - data[b0 + 1]
            val e1z = data[b1 + 2] - data[b0 + 2]
            val e2x = data[b2] - data[b0]
            val e2y = data[b2 + 1] - data[b0 + 1]
            val e2z = data[b2 + 2] - data[b0 + 2]

            val fx = e1y * e2z - e1z * e2y
            val fy = e1z * e2x - e1x * e2z
            val fz = e1x * e2y - e1y * e2x
            val fLen = sqrt(fx * fx + fy * fy + fz * fz)
            if (fLen < 1e-7f) continue

            val nx = (data[b0 + 3] + data[b1 + 3] + data[b2 + 3]) / 3f
            val ny = (data[b0 + 4] + data[b1 + 4] + data[b2 + 4]) / 3f
            val nz = (data[b0 + 5] + data[b1 + 5] + data[b2 + 5]) / 3f
            val dot = (fx * nx + fy * ny + fz * nz) / fLen
            total++
            if (dot > 0f) aligned++
        }
        val ratio = if (total > 0) aligned.toFloat() / total else 0f
        assertTrue(
            "$name must have outward CCW winding (> 95%), got ${(ratio * 100f).toInt()}% ($aligned/$total)",
            ratio > 0.95f
        )
    }

    @Test
    fun indexFingertipPadsMeetAndTrackDeformedOuterLabiaAcrossApproachHoldAndRelease() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val cols = FC
        val rows = FR
        val vertsPerFinger = cols * rows

        fun smoothStepPose(e0: Float, e1: Float, x: Float): Float {
            val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }

        fun makeState(p: Float, maxOuter: Float, maxInner: Float, v3On: Boolean): VulvaDeformationState {
            val spreadT = smoothStepPose(0.66f, 1.00f, p)
            val outer = maxOuter * spreadT
            val inner = maxInner * spreadT
            return VulvaDeformationState(
                leftOuter = outer,
                rightOuter = outer,
                leftInner = inner,
                rightInner = inner,
                selfSpreadPose = p,
                betaV3OrganicContinuity = v3On,
                betaV3ContinuityStrength = 0.50f,
                betaV3AnatomicalAsymmetry = v3On,
                betaV3AsymmetryStrength = 0.85f,
                betaV3RegionalSurfaceDetail = v3On,
                betaV3SurfaceStrength = 0.36f,
                betaV3LabialVestibuleBlend = v3On,
                betaV3LabialBlendStrength = 0.75f,
                betaV3IntricateLabiaFolds = v3On,
                betaV3LabiaFoldsStrength = 0.65f,
                betaV3MedialRootContinuity = v3On,
                betaV3MedialRootStrength = 0.75f,
                betaV3HoodMonsBlend = v3On,
                betaV3HoodMonsStrength = 0.75f,
                betaV3HoodMonsUpperBlend = v3On,
                betaV3HoodMonsUpperStrength = 0.75f,
                betaRealismRelaxedHands = v3On
            )
        }

        // Measure actual index fingertip pad mesh vertices (r = 10..17, all c) against deformed surface & vulva patch
        data class PadContactStats(
            val minDz: Float,
            val minDist3D: Float,
            val minAllFingersSdf: Float,
            val worstFingerInfo: String,
            val tipCenter: FloatArray
        )

        fun measureIndexPad(sideIdx: Int, state: VulvaDeformationState, includePatch3D: Boolean): PadContactStats {
            val hData = scene.blossomHandsMesh.vertexData
            val vData = scene.blossomVulvaPatchMesh.vertexData
            val vCount = scene.blossomVulvaPatchMesh.vertexCount
            val fingerOffset = (sideIdx * 5 + 1) * vertsPerFinger

            var minDz = Float.POSITIVE_INFINITY
            var minDist3D2 = Float.POSITIVE_INFINITY
            var accX = 0f; var accY = 0f; var accZ = 0f; var accN = 0
            for (r in fingerRow(10) until rows) {
                for (c in 0 until cols) {
                    val vi = (fingerOffset + r * cols + c) * stride
                    val fx = hData[vi]; val fy = hData[vi + 1]; val fz = hData[vi + 2]
                    val surfZ = scene.sampleBodySurfaceZForTest(fx, fy, state, includeLithotomy = true)
                    val dz = fz - surfZ
                    if (dz < minDz) minDz = dz
                    if (r == fingerRow(14)) {
                        accX += fx; accY += fy; accZ += fz; accN++
                    }
                    if (includePatch3D) {
                        for (k in 0 until vCount) {
                            val kb = k * stride
                            val dx = fx - vData[kb]
                            val dy = fy - vData[kb + 1]
                            val dzk = fz - vData[kb + 2]
                            val d2 = dx * dx + dy * dy + dzk * dzk
                            if (d2 < minDist3D2) minDist3D2 = d2
                        }
                    }
                }
            }
            var minAllSdf = Float.POSITIVE_INFINITY
            var worstInfo = ""
            for (i in 0 until scene.blossomHandsMesh.vertexCount) {
                val bi = i * stride
                val x = hData[bi]; val y = hData[bi + 1]; val z = hData[bi + 2]
                val sdf = BlossomSdfBodyBuilder.evaluateBodySdf(x, y, z)
                if (sdf < minAllSdf) {
                    minAllSdf = sdf
                    val fNum = (i / vertsPerFinger) % 5
                    val sLbl = if (i < vertsPerFinger * 5) "L" else "R"
                    worstInfo = "$sLbl finger#$fNum at (${"%.2f".format(x)},${"%.2f".format(y)},${"%.2f".format(z)})"
                }
            }
            val invN = 1f / accN.coerceAtLeast(1)
            return PadContactStats(
                minDz = minDz,
                minDist3D = if (includePatch3D) sqrt(minDist3D2) else 0f,
                minAllFingersSdf = minAllSdf,
                worstFingerInfo = worstInfo,
                tipCenter = floatArrayOf(accX * invN, accY * invN, accZ * invN)
            )
        }

        val configs = listOf(
            Triple("LIVE_V43_DEFAULT", 0.43f, Pair(0.43f, true)),
            Triple("BASELINE", BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET, Pair(BlossomArmIkRig.SELF_SPREAD_INNER_TARGET, false))
        )

        for ((label, maxOuter, innerAndV3) in configs) {
            val (maxInner, v3On) = innerAndV3

            // Capture rest baseline for release parity
            val restState = makeState(0.0f, maxOuter, maxInner, v3On)
            scene.update(restState, includeLithotomyBody = true)
            val restVulvaCopy = scene.blossomVulvaPatchMesh.vertexData.copyOf()
            val restHandsCopy = scene.blossomHandsMesh.vertexData.copyOf()

            // Dense 101-frame approach (0.00 -> 1.00) + release (1.00 -> 0.00) sweep checking gaps, clipping & snapping
            val framePs = FloatArray(101) { idx ->
                if (idx <= 50) idx * 0.02f else (100 - idx) * 0.02f
            }
            var prevL: FloatArray? = null
            var prevR: FloatArray? = null
            var prevVelL: FloatArray? = null
            var prevVelR: FloatArray? = null
            var maxStepApproachL = 0f; var maxStepApproachR = 0f
            var maxStepContactL = 0f; var maxStepContactR = 0f
            var maxAccelApproach = 0f; var maxAccelContact = 0f
            var minAllSdfFrom020 = Float.POSITIVE_INFINITY
            var worstSdfDetail020 = ""
            var minAllSdfFrom048 = Float.POSITIVE_INFINITY
            var worstSdfDetail = ""
            var minContactDzL = Float.POSITIVE_INFINITY; var maxContactDzL = Float.NEGATIVE_INFINITY
            var minContactDzR = Float.POSITIVE_INFINITY; var maxContactDzR = Float.NEGATIVE_INFINITY
            var maxContact3DL = 0f; var maxContact3DR = 0f

            for (fIdx in framePs.indices) {
                val p = framePs[fIdx]
                val isRelease = fIdx > 50
                val phase = if (isRelease) "release" else "approach"
                val st = makeState(p, maxOuter, maxInner, v3On)
                scene.update(st, includeLithotomyBody = true)

                val check3D = p >= 0.639f && (fIdx % 4 == 0 || p == 0.64f || p == 0.66f || p == 1.00f)
                val lStats = measureIndexPad(0, st, includePatch3D = check3D)
                val rStats = measureIndexPad(1, st, includePatch3D = check3D)

                // 1. Track worst thigh/body clearance across all 10 fingers across full approach/hold/release (p >= 0.20)
                if (p >= 0.20f && lStats.minAllFingersSdf < minAllSdfFrom020) {
                    minAllSdfFrom020 = lStats.minAllFingersSdf
                    worstSdfDetail020 = "$phase p=$p: ${lStats.worstFingerInfo}"
                }
                if (p >= 0.48f && lStats.minAllFingersSdf < minAllSdfFrom048) {
                    minAllSdfFrom048 = lStats.minAllFingersSdf
                    worstSdfDetail = "$phase p=$p: ${lStats.worstFingerInfo}"
                }

                // 2. Contact before outward pull (p >= 0.64) and continuously through pull, hold, and tissue closure:
                //    zero hover gap (minDz <= 0.004) and zero deep clipping (minDz >= -0.012) on BOTH sides
                if (p >= 0.639f) {
                    if (lStats.minDz < minContactDzL) minContactDzL = lStats.minDz
                    if (lStats.minDz > maxContactDzL) maxContactDzL = lStats.minDz
                    if (rStats.minDz < minContactDzR) minContactDzR = rStats.minDz
                    if (rStats.minDz > maxContactDzR) maxContactDzR = rStats.minDz
                    assertTrue(
                        "$label ($phase p=$p): LEFT index pad must meet outer labia without hover or deep clip (minDz in -0.012..0.004), got ${lStats.minDz}",
                        lStats.minDz in -0.012f..0.004f
                    )
                    assertTrue(
                        "$label ($phase p=$p): RIGHT index pad must meet outer labia without hover or deep clip (minDz in -0.012..0.004), got ${rStats.minDz}",
                        rStats.minDz in -0.012f..0.004f
                    )
                    if (check3D) {
                        if (lStats.minDist3D > maxContact3DL) maxContact3DL = lStats.minDist3D
                        if (rStats.minDist3D > maxContact3DR) maxContact3DR = rStats.minDist3D
                        assertTrue(
                            "$label ($phase p=$p): LEFT index pad 3D distance to deformed vulva patch must be <= 0.008, got ${lStats.minDist3D}",
                            lStats.minDist3D <= 0.008f
                        )
                        assertTrue(
                            "$label ($phase p=$p): RIGHT index pad 3D distance to deformed vulva patch must be <= 0.008, got ${rStats.minDist3D}",
                            rStats.minDist3D <= 0.008f
                        )
                    }
                }

                // 3. Smoothness / zero snapping check across consecutive dp = 0.02 frames (step size + C1 velocity delta)
                if (prevL != null && prevR != null) {
                    val vL = floatArrayOf(
                        lStats.tipCenter[0] - prevL[0],
                        lStats.tipCenter[1] - prevL[1],
                        lStats.tipCenter[2] - prevL[2]
                    )
                    val vR = floatArrayOf(
                        rStats.tipCenter[0] - prevR[0],
                        rStats.tipCenter[1] - prevR[1],
                        rStats.tipCenter[2] - prevR[2]
                    )
                    val dL = sqrt(vL[0] * vL[0] + vL[1] * vL[1] + vL[2] * vL[2])
                    val dR = sqrt(vR[0] * vR[0] + vR[1] * vR[1] + vR[2] * vR[2])
                    val prevP = framePs[fIdx - 1]
                    val inContactStep = p >= 0.639f && prevP >= 0.639f
                    if (inContactStep) {
                        if (dL > maxStepContactL) maxStepContactL = dL
                        if (dR > maxStepContactR) maxStepContactR = dR
                        assertTrue(
                            "$label ($phase p=$p): LEFT index pad must track smoothly without snapping (step=$dL <= 0.025)",
                            dL <= 0.025f
                        )
                        assertTrue(
                            "$label ($phase p=$p): RIGHT index pad must track smoothly without snapping (step=$dR <= 0.025)",
                            dR <= 0.025f
                        )
                    } else {
                        if (dL > maxStepApproachL) maxStepApproachL = dL
                        if (dR > maxStepApproachR) maxStepApproachR = dR
                        assertTrue(
                            "$label ($phase p=$p): LEFT index pad arc must stay bounded without snapping (step=$dL <= 0.26)",
                            dL <= 0.26f
                        )
                        assertTrue(
                            "$label ($phase p=$p): RIGHT index pad arc must stay bounded without snapping (step=$dR <= 0.26)",
                            dR <= 0.26f
                        )
                    }
                    // Skip the deliberate direction reversal turnaround at fIdx == 51 (p=1.0 -> 0.98)
                    if (prevVelL != null && prevVelR != null && fIdx != 51) {
                        val aL = sqrt(
                            (vL[0] - prevVelL[0]).let { it * it } +
                                (vL[1] - prevVelL[1]).let { it * it } +
                                (vL[2] - prevVelL[2]).let { it * it }
                        )
                        val aR = sqrt(
                            (vR[0] - prevVelR[0]).let { it * it } +
                                (vR[1] - prevVelR[1]).let { it * it } +
                                (vR[2] - prevVelR[2]).let { it * it }
                        )
                        val aMax = maxOf(aL, aR)
                        val inContactAccel = inContactStep && fIdx >= 2 && framePs[fIdx - 2] >= 0.639f
                        if (inContactAccel) {
                            if (aMax > maxAccelContact) maxAccelContact = aMax
                            assertTrue(
                                "$label ($phase p=$p): contact velocity must be C1 smooth without snapping (accel=$aMax <= 0.010)",
                                aMax <= 0.010f
                            )
                        } else {
                            if (aMax > maxAccelApproach) maxAccelApproach = aMax
                            assertTrue(
                                "$label ($phase p=$p): approach/release arc velocity must be C1 smooth without snapping (accel=$aMax <= 0.045)",
                                aMax <= 0.045f
                            )
                        }
                    }
                    prevVelL = vL
                    prevVelR = vR
                }
                prevL = lStats.tipCenter
                prevR = rStats.tipCenter
            }

            assertTrue(
                "$label: all 10 fingers must clear thighs/body across approach, hold & release (p>=0.20, minSdf > 0.005), worst=$minAllSdfFrom020 ($worstSdfDetail020)",
                minAllSdfFrom020 > 0.005f
            )
            assertTrue(
                "$label: all 10 fingers must clear thighs/body for p>=0.48 (minSdf > 0.005), worst=$minAllSdfFrom048 ($worstSdfDetail)",
                minAllSdfFrom048 > 0.005f
            )

            // 4. Verify subtle localized indentation at full hold (p = 1.0) AND exact outer-tissue preservation
            val holdState = makeState(1.0f, maxOuter, maxInner, v3On)
            val unindentedHold = holdState.copy(selfSpreadPose = 0.0f)
            val lPadX = scene.computeOuterLabiaContactX(-1f, holdState)
            val rPadX = scene.computeOuterLabiaContactX(+1f, holdState)
            val padY = BlossomArmIkRig.LABIAL_CONTACT_Y
            val lIndentDelta = scene.sampleBodySurfaceZForTest(lPadX, padY, holdState) -
                scene.sampleBodySurfaceZForTest(lPadX, padY, unindentedHold)
            val rIndentDelta = scene.sampleBodySurfaceZForTest(rPadX, padY, holdState) -
                scene.sampleBodySurfaceZForTest(rPadX, padY, unindentedHold)
            assertTrue(
                "$label: subtle localized indentation must appear under LEFT index pad (-0.010..-0.005), got $lIndentDelta",
                lIndentDelta in -0.010f..-0.005f
            )
            assertTrue(
                "$label: subtle localized indentation must appear under RIGHT index pad (-0.010..-0.005), got $rIndentDelta",
                rIndentDelta in -0.010f..-0.005f
            )

            // Verify tissue outside the contact area (dist > 0.18 from both pads) is preserved identically
            scene.update(unindentedHold, includeLithotomyBody = true)
            val unindentedPatch = scene.blossomVulvaPatchMesh.vertexData.copyOf()
            scene.update(holdState, includeLithotomyBody = true)
            val indentedPatch = scene.blossomVulvaPatchMesh.vertexData
            var maxOutsideZDiff = 0f
            for (v in 0 until scene.blossomVulvaPatchMesh.vertexCount) {
                val base = v * stride
                val vx = indentedPatch[base]
                val vy = indentedPatch[base + 1]
                val distL = sqrt((vx - lPadX) * (vx - lPadX) + (vy - padY) * (vy - padY))
                val distR = sqrt((vx - rPadX) * (vx - rPadX) + (vy - padY) * (vy - padY))
                if (distL > 0.18f && distR > 0.18f) {
                    val dz = abs(indentedPatch[base + 2] - unindentedPatch[base + 2])
                    if (dz > maxOutsideZDiff) maxOutsideZDiff = dz
                }
            }
            assertTrue(
                "$label: tissue shape outside contact area (r > 0.18) must be preserved (maxZDiff < 0.0005), got $maxOutsideZDiff",
                maxOutsideZDiff < 0.0005f
            )

            // 5. Verify indentation eases completely out on release (p <= 0.58) and rest restores bit-identical state
            val releasedNoIndent = makeState(0.56f, maxOuter, maxInner, v3On)
            val releasedLDelta = abs(
                scene.sampleBodySurfaceZForTest(scene.computeOuterLabiaContactX(-1f, releasedNoIndent), padY, releasedNoIndent) -
                    scene.sampleBodySurfaceZForTest(scene.computeOuterLabiaContactX(-1f, releasedNoIndent), padY, releasedNoIndent.copy(selfSpreadPose = 0f))
            )
            assertEquals("$label: indentation must ease out to exact 0 on release (p=0.56)", 0f, releasedLDelta, 1e-6f)

            scene.update(restState, includeLithotomyBody = true)
            var maxRestVulvaDiff = 0f
            for (i in restVulvaCopy.indices) {
                val d = abs(scene.blossomVulvaPatchMesh.vertexData[i] - restVulvaCopy[i])
                if (d > maxRestVulvaDiff) maxRestVulvaDiff = d
            }
            var maxRestHandsDiff = 0f
            for (i in restHandsCopy.indices) {
                val d = abs(scene.blossomHandsMesh.vertexData[i] - restHandsCopy[i])
                if (d > maxRestHandsDiff) maxRestHandsDiff = d
            }
            assertTrue("$label: release to rest must restore vulva patch identically (< 1e-5), got $maxRestVulvaDiff", maxRestVulvaDiff < 1e-5f)
            assertTrue("$label: release to rest must restore hands identically (< 1e-4), got $maxRestHandsDiff", maxRestHandsDiff < 1e-4f)

            // 6. Compare hold (p = 1.0) forearm-to-palm angle & palm orientation against 20cb4d768a (old) and v43 (previous)
            fun solveReferenceHoldMetrics(
                side: Float,
                b3: BlossomArmIkRig.Vec3,
                dorsalHint: BlossomArmIkRig.Vec3,
                labialTarget: BlossomArmIkRig.Vec3
            ): Pair<Float, Float> {
                val s0 = BlossomArmIkRig.Vec3(side * BlossomArmIkRig.SHOULDER_AX, BlossomArmIkRig.SHOULDER_Y, BlossomArmIkRig.SHOULDER_Z)
                val e0 = BlossomArmIkRig.Vec3(side * BlossomArmIkRig.ELBOW_AX, BlossomArmIkRig.ELBOW_Y, BlossomArmIkRig.ELBOW_Z)
                val w0 = BlossomArmIkRig.Vec3(side * BlossomArmIkRig.WRIST_AX, BlossomArmIkRig.WRIST_Y, BlossomArmIkRig.WRIST_Z)
                val shoulder = BlossomArmIkRig.Vec3(s0.x + side * 0.078f, s0.y - 0.17f, s0.z + 0.24f)
                val maxReach = (BlossomArmIkRig.UPPER_ARM_LEN + BlossomArmIkRig.FOREARM_LEN) * 0.985f
                val minReach = abs(BlossomArmIkRig.UPPER_ARM_LEN - BlossomArmIkRig.FOREARM_LEN) + 0.32f
                val swRaw = b3 - shoulder
                val swDistRaw = swRaw.len().coerceAtLeast(1e-5f)
                val swDist = swDistRaw.coerceIn(minReach, maxReach)
                val wrist = if (abs(swDist - swDistRaw) > 1e-5f) shoulder + swRaw * (swDist / swDistRaw) else b3
                val swDir = (wrist - shoulder) * (1f / swDist)
                val polePose = BlossomArmIkRig.Vec3(side * 0.66f, -0.08f, -0.75f).normalized()
                val polePerp = (polePose - swDir * polePose.dot(swDir)).normalized()
                val a = (BlossomArmIkRig.UPPER_ARM_LEN * BlossomArmIkRig.UPPER_ARM_LEN - BlossomArmIkRig.FOREARM_LEN * BlossomArmIkRig.FOREARM_LEN + swDist * swDist) / (2f * swDist)
                val h = sqrt((BlossomArmIkRig.UPPER_ARM_LEN * BlossomArmIkRig.UPPER_ARM_LEN - a * a).coerceAtLeast(0f))
                val elbow = shoulder + swDir * a + polePerp * h
                val forearmY = (wrist - elbow).normalized()
                val handY = (labialTarget - wrist).normalized()
                val angleDeg = kotlin.math.acos(forearmY.dot(handY).coerceIn(-1f, 1f)) * (180f / kotlin.math.PI.toFloat())
                val handX = handY.cross(dorsalHint).normalized()
                val handZ = handX.cross(handY).normalized()
                return angleDeg to handZ.z
            }

            val spreadT = (maxOuter / BlossomArmIkRig.SELF_SPREAD_OUTER_TARGET).coerceIn(0f, 1.25f)
            val lTargetHold = scene.computeOuterLabiaContactTarget(-1f, holdState)
            val rTargetHold = scene.computeOuterLabiaContactTarget(+1f, holdState)
            val lSolHold = BlossomArmIkRig.solveSideArmIk(-1f, 1.0f, maxOuter, contactTarget = lTargetHold)
            val rSolHold = BlossomArmIkRig.solveSideArmIk(+1f, 1.0f, maxOuter, contactTarget = rTargetHold)

            val lAngleV44 = BlossomArmIkRig.forearmToPalmAngleDeg(lSolHold)
            val rAngleV44 = BlossomArmIkRig.forearmToPalmAngleDeg(rSolHold)

            // Exact 20cb4d768a (old reference) hold formula
            val (lAngleOld, lPalmZOld) = solveReferenceHoldMetrics(
                side = -1f,
                b3 = BlossomArmIkRig.Vec3(-(0.80f + 0.25f * spreadT), 1.24f - 0.02f * spreadT, 1.07f + 0.080f * spreadT),
                dorsalHint = BlossomArmIkRig.Vec3((0.72f + 0.05f * spreadT), 0.18f, 0.67f).normalized(),
                labialTarget = BlossomArmIkRig.Vec3(-(0.28f + 0.24f * spreadT), -0.06f - 0.02f * spreadT, 0.445f + 0.055f * spreadT)
            )
            val (rAngleOld, rPalmZOld) = solveReferenceHoldMetrics(
                side = +1f,
                b3 = BlossomArmIkRig.Vec3(+(0.80f + 0.25f * spreadT), 1.24f - 0.02f * spreadT, 1.07f + 0.080f * spreadT),
                dorsalHint = BlossomArmIkRig.Vec3(-(0.72f + 0.05f * spreadT), 0.18f, 0.67f).normalized(),
                labialTarget = BlossomArmIkRig.Vec3(+(0.28f + 0.24f * spreadT), -0.06f - 0.02f * spreadT, 0.445f + 0.055f * spreadT)
            )

            // Exact v43 (previous) hold formula (approximate absorbed labialTarget & steep b3/dorsalHint)
            fun solveV43HoldMetrics(side: Float, target: BlossomArmIkRig.Vec3): Pair<Float, Float> {
                val b3 = BlossomArmIkRig.Vec3(side * 0.60f, 1.22f, 1.34f)
                val dorsal = BlossomArmIkRig.Vec3(-side * 0.96f, 0.42f, 0.16f).normalized()
                // v43 pitched labialTarget aggressively toward contact target (85% X, 45% Y, 88% Z)
                val baseLabial = BlossomArmIkRig.Vec3(side * 0.26f, -0.10f, 0.36f)
                val approxPadShift = target - BlossomArmIkRig.Vec3(side * 0.28f, -0.08f, 0.45f)
                val labial = BlossomArmIkRig.Vec3(
                    baseLabial.x + approxPadShift.x * 0.85f,
                    baseLabial.y + approxPadShift.y * 0.45f,
                    baseLabial.z + approxPadShift.z * 0.88f
                )
                return solveReferenceHoldMetrics(side, b3, dorsal, labial)
            }
            val (lAngleV43, lPalmZV43) = solveV43HoldMetrics(-1f, lTargetHold)
            val (rAngleV43, rPalmZV43) = solveV43HoldMetrics(+1f, rTargetHold)

            assertTrue(
                "$label: revised LEFT forearm-to-palm hold angle ($lAngleV44 deg) must be much closer to 20cb4d768a ($lAngleOld deg) than v43 ($lAngleV43 deg)",
                abs(lAngleV44 - lAngleOld) < abs(lAngleV43 - lAngleOld) && lAngleV44 < lAngleV43 - 8f
            )
            assertTrue(
                "$label: revised RIGHT forearm-to-palm hold angle ($rAngleV44 deg) must be much closer to 20cb4d768a ($rAngleOld deg) than v43 ($rAngleV43 deg)",
                abs(rAngleV44 - rAngleOld) < abs(rAngleV43 - rAngleOld) && rAngleV44 < rAngleV43 - 8f
            )
            assertTrue(
                "$label: revised palm dorsal normal must face softly forward rather than edge-on (axisZ.z > 0.35), got L=${lSolHold.poseHand.axisZ.z}, R=${rSolHold.poseHand.axisZ.z}",
                lSolHold.poseHand.axisZ.z > 0.35f && rSolHold.poseHand.axisZ.z > 0.35f
            )

            // Report ring (#3) and little (#4) local curl adjustment at hold (verifying relaxed curl preserved unless needed)
            val lRingBase = BlossomArmIkRig.fingerFlexForIndex(3, lSolHold.fingerCurlWeight, 0f, v3On)
            val lRingRes = BlossomArmIkRig.resolveLocalFingerFlexWithThighClearance(3, -1f, lSolHold, v3On)
            val lPinkyBase = BlossomArmIkRig.fingerFlexForIndex(4, lSolHold.fingerCurlWeight, 0f, v3On)
            val lPinkyRes = BlossomArmIkRig.resolveLocalFingerFlexWithThighClearance(4, -1f, lSolHold, v3On)
            val rRingBase = BlossomArmIkRig.fingerFlexForIndex(3, rSolHold.fingerCurlWeight, 0f, v3On)
            val rRingRes = BlossomArmIkRig.resolveLocalFingerFlexWithThighClearance(3, +1f, rSolHold, v3On)
            val rPinkyBase = BlossomArmIkRig.fingerFlexForIndex(4, rSolHold.fingerCurlWeight, 0f, v3On)
            val rPinkyRes = BlossomArmIkRig.resolveLocalFingerFlexWithThighClearance(4, +1f, rSolHold, v3On)
            fun totalDeg(f: BlossomArmIkRig.FingerFlexPose) = (f.mcpFlexRad + f.pipFlexRad + f.dipFlexRad) * (180f / kotlin.math.PI.toFloat())

            println(
                "CONTACT_VERIFY $label: lDz=[${"%.4f".format(minContactDzL)}..${"%.4f".format(maxContactDzL)}], " +
                    "rDz=[${"%.4f".format(minContactDzR)}..${"%.4f".format(maxContactDzR)}], " +
                    "max3D=(L:${"%.4f".format(maxContact3DL)}, R:${"%.4f".format(maxContact3DR)}), " +
                    "minAllFingersSdf(p>=0.20)=${"%.4f".format(minAllSdfFrom020)} ($worstSdfDetail020), " +
                    "minAllFingersSdf(p>=0.48)=${"%.4f".format(minAllSdfFrom048)} ($worstSdfDetail), " +
                    "holdAngleDeg(old/v43/v44)=L(${"%.1f".format(lAngleOld)}/${"%.1f".format(lAngleV43)}/${"%.1f".format(lAngleV44)}) R(${"%.1f".format(rAngleOld)}/${"%.1f".format(rAngleV43)}/${"%.1f".format(rAngleV44)}), " +
                    "palmDorsalZ(old/v43/v44)=L(${"%.2f".format(lPalmZOld)}/${"%.2f".format(lPalmZV43)}/${"%.2f".format(lSolHold.poseHand.axisZ.z)}) R(${"%.2f".format(rPalmZOld)}/${"%.2f".format(rPalmZV43)}/${"%.2f".format(rSolHold.poseHand.axisZ.z)}), " +
                    "outerCurlDeg(base->res)=L[ring:${"%.1f".format(totalDeg(lRingBase))}->${"%.1f".format(totalDeg(lRingRes))},pinky:${"%.1f".format(totalDeg(lPinkyBase))}->${"%.1f".format(totalDeg(lPinkyRes))}] R[ring:${"%.1f".format(totalDeg(rRingBase))}->${"%.1f".format(totalDeg(rRingRes))},pinky:${"%.1f".format(totalDeg(rPinkyBase))}->${"%.1f".format(totalDeg(rPinkyRes))}], " +
                    "lIndent=${"%.4f".format(lIndentDelta)}, rIndent=${"%.4f".format(rIndentDelta)}, " +
                    "maxOutsideZDiff=${"%.6f".format(maxOutsideZDiff)}, " +
                    "maxStepApproach=(L:${"%.4f".format(maxStepApproachL)}, R:${"%.4f".format(maxStepApproachR)}), " +
                    "maxStepContact=(L:${"%.4f".format(maxStepContactL)}, R:${"%.4f".format(maxStepContactR)}), " +
                    "maxAccel=(arc:${"%.4f".format(maxAccelApproach)}, contact:${"%.4f".format(maxAccelContact)})"
            )
        }
    }

    @Test
    fun v47IndependentArmMovementsClearTorsoAndTrackTargets() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val vertsPerFinger = FC * FR

        // Helper: measure minimum torso SDF along upper arm + forearm + elbow + wrist + palm center
        fun minArmBoneTorsoSdf(sol: BlossomArmIkRig.SideArmIkSolution): Pair<Float, String> {
            var minSdf = Float.POSITIVE_INFINITY
            var worst = ""
            fun checkPt(label: String, pt: BlossomArmIkRig.Vec3, radius: Float) {
                val sdf = BlossomArmIkRig.evaluateTorsoOnlySdfApprox(pt.x, pt.y, pt.z) - radius
                if (sdf < minSdf) {
                    minSdf = sdf
                    worst = "$label(${"%.2f".format(pt.x)},${"%.2f".format(pt.y)},${"%.2f".format(pt.z)})"
                }
            }
            for (t in floatArrayOf(0.45f, 0.70f, 1.0f)) {
                val p = sol.shoulder + (sol.elbow - sol.shoulder) * t
                checkPt("upper@$t", p, 0.24f)
            }
            for (t in floatArrayOf(0.0f, 0.35f, 0.70f, 1.0f)) {
                val p = sol.elbow + (sol.wrist - sol.elbow) * t
                checkPt("forearm@$t", p, 0.20f)
            }
            return minSdf to worst
        }

        // 1. GRAB_BREAST on Left & Right across approach & hold + breast sizes [0.0, 0.5, 1.0]:
        //    exact bone lengths, right-handed frames, ZERO torso/ribcage clipping, palm seated on breast dome
        for (side in listOf(-1f, 1f)) {
            for (bSize in listOf(0.0f, 0.50f, 1.0f)) {
                val dome = BlossomUpperBodyBuilder.evaluateBreastDomeTarget(side = side, breastSize = bSize, breastBoost = 0f)
                val ctx = BlossomArmIkRig.ArmPoseContext(breastSize = bSize)
                var worstTorsoSdf = Float.POSITIVE_INFINITY
                var worstInfo = ""
                for (p in floatArrayOf(0.0f, 0.25f, 0.50f, 0.75f, 1.0f)) {
                    val sol = BlossomArmIkRig.solveSideArmPose(side, BlossomArmPose.GRAB_BREAST, p, ctx)
                    val upperLen = (sol.elbow - sol.shoulder).len()
                    val forearmLen = (sol.wrist - sol.elbow).len()
                    assertTrue("GRAB_BREAST upper arm length exact (side=$side, p=$p, len=$upperLen)", abs(upperLen - BlossomArmIkRig.UPPER_ARM_LEN) < 0.003f)
                    assertTrue("GRAB_BREAST forearm length exact (side=$side, p=$p, len=$forearmLen)", abs(forearmLen - BlossomArmIkRig.FOREARM_LEN) < 0.003f)
                    val det = sol.poseHand.axisX.cross(sol.poseHand.axisY).dot(sol.poseHand.axisZ)
                    assertTrue("GRAB_BREAST hand frame right-handed (det=$det)", det in 0.99f..1.01f)
                    if (p >= 0.20f) {
                        val (s, info) = minArmBoneTorsoSdf(sol)
                        if (s < worstTorsoSdf) {
                            worstTorsoSdf = s
                            worstInfo = "p=$p $info"
                        }
                    }
                }
                val holdSol = BlossomArmIkRig.solveSideArmPose(side, BlossomArmPose.GRAB_BREAST, 1.0f, ctx)
                val palmMid = holdSol.wrist + holdSol.poseHand.axisY * 0.42f
                val distToDome = sqrt(
                    (palmMid.x - dome.apexX) * (palmMid.x - dome.apexX) +
                        (palmMid.y - dome.apexY) * (palmMid.y - dome.apexY) +
                        (palmMid.z - dome.apexZ) * (palmMid.z - dome.apexZ)
                )
                val surfZAtPalm = BlossomUpperBodyBuilder.evaluateBreastSurfaceZAt(palmMid.x, palmMid.y, dome)
                println("V47_GRAB_BREAST side=%.0f bSize=%.2f worstTorsoSdf=%.4f(%s) palm=(%.2f,%.2f,%.2f) dome=(%.2f,%.2f,%.2f) distToDome=%.3f palmDz=%.3f".format(
                    side, bSize, worstTorsoSdf, worstInfo, palmMid.x, palmMid.y, palmMid.z, dome.apexX, dome.apexY, dome.apexZ, distToDome, palmMid.z - surfZAtPalm
                ))
                assertTrue("GRAB_BREAST arm must NOT clip into torso (side=$side, bSize=$bSize, worstTorsoSdf=$worstTorsoSdf at $worstInfo)", worstTorsoSdf > -0.02f)
                assertTrue("GRAB_BREAST palm must seat cleanly near breast dome (dist=$distToDome < 0.65)", distToDome < 0.65f)
                assertTrue("GRAB_BREAST palm must remain anterior to breast surface (dz=${palmMid.z - surfZAtPalm} > -0.05)", palmMid.z - surfZAtPalm > -0.05f)
            }
        }

        // 2. SPREAD_LABIA_1H_V on Left & Right across approach & hold:
        //    index & middle fingertips straddle vulva in upside-down V, ring/pinky clear thighs, zero body SDF clipping
        for (side in listOf(-1f, 1f)) {
            val lState = VulvaDeformationState(
                leftOuter = 0.34f, rightOuter = 0.34f,
                leftInner = 0.32f, rightInner = 0.32f,
                hoodRetract = 0.34f,
                leftArmPose = if (side < 0f) BlossomArmPose.SPREAD_LABIA_1H_V else BlossomArmPose.REST,
                leftArmProgress = if (side < 0f) 1.0f else 0f,
                rightArmPose = if (side > 0f) BlossomArmPose.SPREAD_LABIA_1H_V else BlossomArmPose.REST,
                rightArmProgress = if (side > 0f) 1.0f else 0f,
                betaRealismRelaxedHands = true
            )
            scene.update(lState, includeLithotomyBody = true)
            val lTarget = scene.computeOuterLabiaContactTarget(-1f, lState)
            val rTarget = scene.computeOuterLabiaContactTarget(+1f, lState)
            val ctx = BlossomArmIkRig.ArmPoseContext(
                liveOuterSpread = 0.34f,
                leftContactTarget = lTarget,
                rightContactTarget = rTarget
            )
            for (p in floatArrayOf(0.0f, 0.35f, 0.65f, 1.0f)) {
                val sol = BlossomArmIkRig.solveSideArmPose(side, BlossomArmPose.SPREAD_LABIA_1H_V, p, ctx)
                val upperLen = (sol.elbow - sol.shoulder).len()
                val forearmLen = (sol.wrist - sol.elbow).len()
                assertTrue("SPREAD_LABIA_1H_V upper arm length exact (side=$side, p=$p)", abs(upperLen - BlossomArmIkRig.UPPER_ARM_LEN) < 0.003f)
                assertTrue("SPREAD_LABIA_1H_V forearm length exact (side=$side, p=$p)", abs(forearmLen - BlossomArmIkRig.FOREARM_LEN) < 0.003f)
            }

            // Inspect posed mesh fingertip positions (index #1 and middle #2) and all 5 active fingers' body SDF clearance
            val hData = scene.blossomHandsMesh.vertexData
            val sideIdx = if (side < 0f) 0 else 1
            fun tipPos(fIdx: Int): BlossomArmIkRig.Vec3 {
                val base = (sideIdx * 5 + fIdx) * vertsPerFinger + fingerRow(16) * FC // near the tip
                var ax = 0f; var ay = 0f; var az = 0f
                for (c in 0 until FC) {
                    val o = (base + c) * stride
                    ax += hData[o]; ay += hData[o + 1]; az += hData[o + 2]
                }
                return BlossomArmIkRig.Vec3(ax / FC, ay / FC, az / FC)
            }
            val idxTip = tipPos(1)
            val midTip = tipPos(2)
            val vSpanX = abs(idxTip.x - midTip.x)
            var minSdf = Float.POSITIVE_INFINITY
            var worstF = ""
            for (fIdx in 0 until 5) {
                val fStart = (sideIdx * 5 + fIdx) * vertsPerFinger
                for (k in 0 until vertsPerFinger) {
                    val o = (fStart + k) * stride
                    val s = BlossomSdfBodyBuilder.evaluateBodySdf(hData[o], hData[o + 1], hData[o + 2])
                    if (s < minSdf) {
                        minSdf = s
                        worstF = "f#$fIdx(${"%.2f".format(hData[o])},${"%.2f".format(hData[o + 1])},${"%.2f".format(hData[o + 2])})"
                    }
                }
            }
            println("V47_1H_V side=%.0f idxTip=(%.2f,%.2f,%.2f) midTip=(%.2f,%.2f,%.2f) vSpanX=%.3f minBodySdf=%.4f(%s)".format(
                side, idxTip.x, idxTip.y, idxTip.z, midTip.x, midTip.y, midTip.z, vSpanX, minSdf, worstF
            ))
            assertTrue("1H_V index & middle fingers must form upside-down V straddling vulva (vSpanX=$vSpanX >= 0.30)", vSpanX >= 0.30f)
            assertTrue("1H_V index & middle fingertips must sit in vulva vertical band (y in -0.35..0.55)", idxTip.y in -0.35f..0.55f && midTip.y in -0.35f..0.55f)
            assertTrue("1H_V active hand must clear thighs & body without deep clipping (minSdf=$minSdf > -0.02 at $worstF)", minSdf > -0.02f)
        }

        // 3. HAND_OVER_MOUTH on Left & Right across neutral & rotated head:
        //    exact bone lengths, zero torso/breast/face clipping, palm tracks head rotation in front of mouth
        for (side in listOf(-1f, 1f)) {
            val headConfigs = listOf(
                0f to 0f,
                0.45f to 0.25f,
                -0.45f to -0.25f
            )
            var neutralPalmX = 0f
            for ((turn, pitch) in headConfigs) {
                val ctx = BlossomArmIkRig.ArmPoseContext(headTurn = turn, headPitch = pitch)
                val (mouth, mouthFwd, _) = BlossomUpperBodyBuilder.evaluateMouthFrameWorld(turn, pitch, 0f)
                var worstTorsoSdf = Float.POSITIVE_INFINITY
                var worstInfo = ""
                for (p in floatArrayOf(0.0f, 0.35f, 0.70f, 1.0f)) {
                    val sol = BlossomArmIkRig.solveSideArmPose(side, BlossomArmPose.HAND_OVER_MOUTH, p, ctx)
                    val upperLen = (sol.elbow - sol.shoulder).len()
                    val forearmLen = (sol.wrist - sol.elbow).len()
                    assertTrue("HAND_OVER_MOUTH upper arm length exact (side=$side, p=$p)", abs(upperLen - BlossomArmIkRig.UPPER_ARM_LEN) < 0.003f)
                    assertTrue("HAND_OVER_MOUTH forearm length exact (side=$side, p=$p)", abs(forearmLen - BlossomArmIkRig.FOREARM_LEN) < 0.003f)
                    if (p >= 0.20f) {
                        val (s, info) = minArmBoneTorsoSdf(sol)
                        if (s < worstTorsoSdf) {
                            worstTorsoSdf = s
                            worstInfo = "p=$p $info"
                        }
                    }
                }
                val holdSol = BlossomArmIkRig.solveSideArmPose(side, BlossomArmPose.HAND_OVER_MOUTH, 1.0f, ctx)
                val palmMid = holdSol.wrist + holdSol.poseHand.axisY * 0.45f
                val distToMouth = sqrt(
                    (palmMid.x - mouth.x) * (palmMid.x - mouth.x) +
                        (palmMid.y - mouth.y) * (palmMid.y - mouth.y) +
                        (palmMid.z - mouth.z) * (palmMid.z - mouth.z)
                )
                val forwardProj = (palmMid.x - mouth.x) * mouthFwd.x + (palmMid.y - mouth.y) * mouthFwd.y + (palmMid.z - mouth.z) * mouthFwd.z
                if (turn == 0f && pitch == 0f) neutralPalmX = palmMid.x
                println("V47_MOUTH side=%.0f turn=%.2f pitch=%.2f worstTorsoSdf=%.4f(%s) palm=(%.2f,%.2f,%.2f) mouth=(%.2f,%.2f,%.2f) dist=%.3f fwd=%.3f".format(
                    side, turn, pitch, worstTorsoSdf, worstInfo, palmMid.x, palmMid.y, palmMid.z, mouth.x, mouth.y, mouth.z, distToMouth, forwardProj
                ))
                assertTrue("HAND_OVER_MOUTH arm must NOT clip into torso (side=$side, worstTorsoSdf=$worstTorsoSdf at $worstInfo)", worstTorsoSdf > -0.02f)
                assertTrue("HAND_OVER_MOUTH palm must position near mouth (dist=$distToMouth < 0.65)", distToMouth < 0.65f)
                assertTrue("HAND_OVER_MOUTH palm must stay strictly in front of lips (fwd=$forwardProj > 0.02)", forwardProj > 0.02f)
            }
            // Confirm palm X shifts measurably when head turns +0.45 vs -0.45
            val solPos = BlossomArmIkRig.solveSideArmPose(side, BlossomArmPose.HAND_OVER_MOUTH, 1.0f, BlossomArmIkRig.ArmPoseContext(headTurn = 0.45f))
            val solNeg = BlossomArmIkRig.solveSideArmPose(side, BlossomArmPose.HAND_OVER_MOUTH, 1.0f, BlossomArmIkRig.ArmPoseContext(headTurn = -0.45f))
            val palmPosX = (solPos.wrist + solPos.poseHand.axisY * 0.45f).x
            val palmNegX = (solNeg.wrist + solNeg.poseHand.axisY * 0.45f).x
            assertTrue("HAND_OVER_MOUTH must track head turn (posX=$palmPosX, neutralX=$neutralPalmX, negX=$palmNegX)", abs(palmPosX - palmNegX) > 0.20f)
        }

        // 4. Simultaneous mixed independent L/R poses + exact rest restoration
        scene.update(VulvaDeformationState(), includeLithotomyBody = true)
        val restBody = scene.blossomBodyMesh.vertexData.copyOf()
        val restHands = scene.blossomHandsMesh.vertexData.copyOf()
        val restPalms = scene.blossomPalmsMesh.vertexData.copyOf()

        val mixedStates = listOf(
            VulvaDeformationState(
                leftOuter = 0.34f, rightOuter = 0.34f,
                hoodRetract = 0.34f,
                leftArmPose = BlossomArmPose.SPREAD_LABIA_1H_V,
                leftArmProgress = 1.0f,
                rightArmPose = BlossomArmPose.GRAB_BREAST,
                rightArmProgress = 1.0f,
                rightBreastX = -0.18f,
                rightBreastY = 0.22f,
                betaRealismRelaxedHands = true
            ),
            VulvaDeformationState(
                leftArmPose = BlossomArmPose.GRAB_BREAST,
                leftArmProgress = 1.0f,
                rightArmPose = BlossomArmPose.HAND_OVER_MOUTH,
                rightArmProgress = 1.0f,
                headTurn = 0.30f,
                betaRealismRelaxedHands = true
            )
        )
        for (st in mixedStates) {
            scene.update(st, includeLithotomyBody = true)
            assertValidMesh(scene.blossomBodyMesh)
            assertValidMesh(scene.blossomPalmsMesh)
            assertValidMesh(scene.blossomHandsMesh)
            assertValidMesh(scene.blossomNailsMesh)
            assertOutwardWinding("mixedPalms(${st.leftArmPose}+${st.rightArmPose})", scene.blossomPalmsMesh)
            assertOutwardWinding("mixedHands(${st.leftArmPose}+${st.rightArmPose})", scene.blossomHandsMesh)
            assertOutwardWinding("mixedNails(${st.leftArmPose}+${st.rightArmPose})", scene.blossomNailsMesh)
        }

        // Return to REST restores exact rest geometry
        scene.update(VulvaDeformationState(), includeLithotomyBody = true)
        var maxBodyDiff = 0f
        for (i in restBody.indices) maxBodyDiff = maxOf(maxBodyDiff, abs(scene.blossomBodyMesh.vertexData[i] - restBody[i]))
        var maxHandsDiff = 0f
        for (i in restHands.indices) maxHandsDiff = maxOf(maxHandsDiff, abs(scene.blossomHandsMesh.vertexData[i] - restHands[i]))
        var maxPalmsDiff = 0f
        for (i in restPalms.indices) maxPalmsDiff = maxOf(maxPalmsDiff, abs(scene.blossomPalmsMesh.vertexData[i] - restPalms[i]))
        assertTrue("Restoring from mixed poses must restore body (< 1e-4), got $maxBodyDiff", maxBodyDiff < 1e-4f)
        assertTrue("Restoring from mixed poses must restore hands (< 1e-4), got $maxHandsDiff", maxHandsDiff < 1e-4f)
        assertTrue("Restoring from mixed poses must restore palms (< 1e-4), got $maxPalmsDiff", maxPalmsDiff < 1e-4f)
    }

    @Test
    fun v49GrabBreastDeepBreathLockstepAndZeroPalmProtrusion() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val peakBreathChest = 0.24f
        val peakBreathAbd = 0.26f

        for (bSize in listOf(0.0f, 0.50f, 1.0f)) {
            val st = VulvaDeformationState(
                leftArmPose = BlossomArmPose.GRAB_BREAST,
                leftArmProgress = 1.0f,
                rightArmPose = BlossomArmPose.GRAB_BREAST,
                rightArmProgress = 1.0f,
                breastSize = bSize,
                betaRealismRelaxedHands = true
            )
            scene.update(st, includeLithotomyBody = true)
            val handBreathL = VulvaGlTextureView.evaluateHandBreathWeight(true, st.leftArmPose, st.leftArmProgress)
            val handBreathR = VulvaGlTextureView.evaluateHandBreathWeight(true, st.rightArmPose, st.rightArmProgress)
            assertEquals("GRAB_BREAST full progress must couple left hand breathing to 1.0", 1.0f, handBreathL, 1e-4f)
            assertEquals("GRAB_BREAST full progress must couple right hand breathing to 1.0", 1.0f, handBreathR, 1e-4f)

            val bVerts = scene.blossomBodyMesh.vertexData
            val pVerts = scene.blossomPalmsMesh.vertexData
            val hVerts = scene.blossomHandsMesh.vertexData
            val brVerts = scene.blossomBreastsMesh.vertexData

            var restBodyPoke = 0f
            var peakBodyPoke = 0f

            for (breathPair in listOf(0f to 0f, peakBreathChest to peakBreathAbd)) {
                val bc = breathPair.first
                val ba = breathPair.second
                val tag = "bSize=$bSize breath=($bc,$ba)"

                val pCount = scene.blossomPalmsMesh.vertexCount
                val pX = FloatArray(pCount); val pY = FloatArray(pCount); val pZ = FloatArray(pCount)
                val pNz = FloatArray(pCount)
                var palmMinX = Float.POSITIVE_INFINITY; var palmMaxX = Float.NEGATIVE_INFINITY
                var palmMinY = Float.POSITIVE_INFINITY; var palmMaxY = Float.NEGATIVE_INFINITY
                for (i in 0 until pCount) {
                    val o = i * stride
                    val off = VulvaGlTextureView.evaluateHandVertexBreathingOffset(
                        pVerts[o], pVerts[o + 1], pVerts[o + 2], bc, ba, handBreathL, handBreathR
                    )
                    pX[i] = pVerts[o] + off[0]
                    pY[i] = pVerts[o + 1] + off[1]
                    pZ[i] = pVerts[o + 2] + off[2]
                    pNz[i] = pVerts[o + 5]
                    if (pX[i] < palmMinX) palmMinX = pX[i]
                    if (pX[i] > palmMaxX) palmMaxX = pX[i]
                    if (pY[i] < palmMinY) palmMinY = pY[i]
                    if (pY[i] > palmMaxY) palmMaxY = pY[i]
                }

                // 1. Exact 1:1 lockstep between body breathing and hand breathing at every dorsal palm vertex
                var maxLockstepDrift = 0f
                for (i in 0 until pCount) {
                    if (pNz[i] < 0.35f) continue
                    val o = i * stride
                    val bodyOff = VulvaGlTextureView.evaluateVertexBreathingOffset(
                        pVerts[o], pVerts[o + 1], pVerts[o + 2],
                        pVerts[o + 3], pVerts[o + 4], pVerts[o + 5],
                        bc, ba
                    )
                    val handOff = VulvaGlTextureView.evaluateHandVertexBreathingOffset(
                        pVerts[o], pVerts[o + 1], pVerts[o + 2],
                        bc, ba, handBreathL, handBreathR
                    )
                    val drift = sqrt(
                        (bodyOff[0] - handOff[0]) * (bodyOff[0] - handOff[0]) +
                            (bodyOff[1] - handOff[1]) * (bodyOff[1] - handOff[1]) +
                            (bodyOff[2] - handOff[2]) * (bodyOff[2] - handOff[2])
                    )
                    if (drift > maxLockstepDrift) maxLockstepDrift = drift
                }
                assertTrue(
                    "$tag: dorsal palm must move in 1:1 lockstep with body/breast breathing (drift=$maxLockstepDrift < 0.002)",
                    maxLockstepDrift < 0.002f
                )

                // 2. Breast mesh must NOT rise through palms/fingers during deep breath
                var maxBreastPokeAbovePalm = Float.NEGATIVE_INFINITY
                val brCount = scene.blossomBreastsMesh.vertexCount
                for (bi in 0 until brCount) {
                    val bo = bi * stride
                    val bOff = VulvaGlTextureView.evaluateVertexBreathingOffset(
                        brVerts[bo], brVerts[bo + 1], brVerts[bo + 2],
                        brVerts[bo + 3], brVerts[bo + 4], brVerts[bo + 5],
                        bc, ba
                    )
                    val bx = brVerts[bo] + bOff[0]
                    val by = brVerts[bo + 1] + bOff[1]
                    val bz = brVerts[bo + 2] + bOff[2]
                    if (bx < palmMinX - 0.1f || bx > palmMaxX + 0.1f || by < palmMinY - 0.1f || by > palmMaxY + 0.1f) continue
                    var bestD2 = Float.POSITIVE_INFINITY
                    var bestPZ = Float.POSITIVE_INFINITY
                    for (pi in 0 until pCount) {
                        if (pNz[pi] < 0.30f) continue
                        val dx = pX[pi] - bx
                        val dy = pY[pi] - by
                        val d2 = dx * dx + dy * dy
                        if (d2 < bestD2) {
                            bestD2 = d2
                            bestPZ = pZ[pi]
                        }
                    }
                    if (bestD2 < 0.008f) {
                        val poke = bz - bestPZ
                        if (poke > maxBreastPokeAbovePalm) maxBreastPokeAbovePalm = poke
                    }
                }

                // 3. Body mesh (wrist bridge / palm core) must NOT protrude dorsally through the interior palm
                //    (exclude only the proximal wrist collar band along the hand axis < 0.14 where the wrist joins the forearm)
                val ctxBreast = BlossomArmIkRig.ArmPoseContext(breastSize = bSize)
                val poseL = BlossomArmIkRig.solveSideArmPose(-1f, BlossomArmPose.GRAB_BREAST, 1.0f, ctxBreast)
                val poseR = BlossomArmIkRig.solveSideArmPose(+1f, BlossomArmPose.GRAB_BREAST, 1.0f, ctxBreast)
                var maxBodyPokeAbovePalm = Float.NEGATIVE_INFINITY
                var worstBodyInfo = ""
                val bCount = scene.blossomBodyMesh.vertexCount
                for (bi in 0 until bCount) {
                    val bo = bi * stride
                    val rawX = bVerts[bo]; val rawY = bVerts[bo + 1]; val rawZ = bVerts[bo + 2]
                    if (rawY < 2.2f || rawY > 4.6f || abs(rawX) > 1.8f) continue
                    val spB = if (rawX < 0f) poseL else poseR
                    val bodyAlongHandY = (rawX - spB.wrist.x) * spB.poseHand.axisY.x +
                        (rawY - spB.wrist.y) * spB.poseHand.axisY.y +
                        (rawZ - spB.wrist.z) * spB.poseHand.axisY.z
                    if (bodyAlongHandY < 0.16f) continue
                    val bOff = VulvaGlTextureView.evaluateVertexBreathingOffset(
                        rawX, rawY, rawZ, bVerts[bo + 3], bVerts[bo + 4], bVerts[bo + 5], bc, ba
                    )
                    val bx = rawX + bOff[0]; val by = rawY + bOff[1]; val bz = rawZ + bOff[2]
                    var bestD2 = Float.POSITIVE_INFINITY
                    var bestPZ = Float.POSITIVE_INFINITY
                    var bestPi = -1
                    for (pi in 0 until pCount) {
                        if (pNz[pi] < 0.45f) continue
                        val po = pi * stride
                        val sp = if (pVerts[po] < 0f) poseL else poseR
                        val alongHandY = (pVerts[po] - sp.wrist.x) * sp.poseHand.axisY.x +
                            (pVerts[po + 1] - sp.wrist.y) * sp.poseHand.axisY.y +
                            (pVerts[po + 2] - sp.wrist.z) * sp.poseHand.axisY.z
                        if (alongHandY < 0.14f) continue
                        val dx = pX[pi] - bx
                        val dy = pY[pi] - by
                        val d2 = dx * dx + dy * dy
                        if (d2 < bestD2) {
                            bestD2 = d2
                            bestPZ = pZ[pi]
                            bestPi = pi
                        }
                    }
                    if (bestD2 < 0.004f && bestPi >= 0) {
                        val poke = bz - bestPZ
                        if (poke > maxBodyPokeAbovePalm) {
                            maxBodyPokeAbovePalm = poke
                            worstBodyInfo = "body(%.2f,%.2f,%.2f) vs palm(%.2f,%.2f,%.2f) poke=%.4f".format(
                                bx, by, bz, pX[bestPi], pY[bestPi], bestPZ, poke
                            )
                        }
                    }
                }

                if (bc == 0f) restBodyPoke = maxBodyPokeAbovePalm else peakBodyPoke = maxBodyPokeAbovePalm

                // 4. Fingers also lift in lockstep during peak breath
                var maxFingerLiftZ = 0f
                val hCount = scene.blossomHandsMesh.vertexCount
                for (hi in 0 until hCount) {
                    val ho = hi * stride
                    val hOff = VulvaGlTextureView.evaluateHandVertexBreathingOffset(
                        hVerts[ho], hVerts[ho + 1], hVerts[ho + 2], bc, ba, handBreathL, handBreathR
                    )
                    if (hOff[2] > maxFingerLiftZ) maxFingerLiftZ = hOff[2]
                }

                println(
                    "V49_BREAST_BREATH [$tag] lockstepDrift=%.5f breastPoke=%.4f bodyPoke=%.4f(%s) maxFingerLiftZ=%.4f".format(
                        maxLockstepDrift, maxBreastPokeAbovePalm, maxBodyPokeAbovePalm, worstBodyInfo, maxFingerLiftZ
                    )
                )
                assertTrue(
                    "$tag: breast must NOT poke through dorsal palm (breastPoke=$maxBreastPokeAbovePalm <= 0.0)",
                    maxBreastPokeAbovePalm <= 0.0f
                )
                assertTrue(
                    "$tag: wrist/palm core must NOT protrude dorsally through interior palm (bodyPoke=$maxBodyPokeAbovePalm <= 0.025, $worstBodyInfo)",
                    maxBodyPokeAbovePalm <= 0.025f
                )
                if (bc > 0.1f) {
                    assertTrue(
                        "$tag: fingers on breast must rise smoothly with deep breath (maxFingerLiftZ=$maxFingerLiftZ > 0.12)",
                        maxFingerLiftZ > 0.12f
                    )
                }
            }
            assertTrue(
                "bSize=$bSize: deep breath must cause zero additional dorsal body-vs-palm protrusion (rest=$restBodyPoke peak=$peakBodyPoke)",
                abs(peakBodyPoke - restBodyPoke) <= 0.004f
            )
        }
    }

    @Test
    fun v49DualHandOverMouthLayeredZeroSelfClipping() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        // 1. Confirm single-arm HAND_OVER_MOUTH is bit-identical (dualHandOverMouthBlend == 0)
        val singleCtx = BlossomArmIkRig.ArmPoseContext(headTurn = 0.25f, headPitch = -0.10f)
        val singleL = BlossomArmIkRig.solveSideArmPose(-1f, BlossomArmPose.HAND_OVER_MOUTH, 1.0f, singleCtx)
        val singleR = BlossomArmIkRig.solveSideArmPose(+1f, BlossomArmPose.HAND_OVER_MOUTH, 1.0f, singleCtx)
        assertEquals(0f, singleCtx.dualHandOverMouthBlend, 1e-6f)
        assertTrue("Single-arm L/R palms should remain symmetric in Y", abs(singleL.wrist.y - singleR.wrist.y) < 0.40f)

        // 2. Test dual HAND_OVER_MOUTH across approach & full hold AND turned/pitched head poses
        val headPoses = listOf(0f to 0f, 0.45f to 0.25f, -0.45f to -0.25f)
        val progressList = listOf(0.55f, 0.80f, 1.0f)

        for ((turn, pitch) in headPoses) {
            val (mouthOrigin, mouthFwd, _) = BlossomUpperBodyBuilder.evaluateMouthFrameWorld(turn, pitch, 0f)
            for (p in progressList) {
                val st = VulvaDeformationState(
                    leftArmPose = BlossomArmPose.HAND_OVER_MOUTH,
                    leftArmProgress = p,
                    rightArmPose = BlossomArmPose.HAND_OVER_MOUTH,
                    rightArmProgress = p,
                    headTurn = turn,
                    headPitch = pitch,
                    betaRealismRelaxedHands = true
                )
                scene.update(st, includeLithotomyBody = true)
                assertValidMesh(scene.blossomBodyMesh)
                assertValidMesh(scene.blossomPalmsMesh)
                assertValidMesh(scene.blossomHandsMesh)
                assertValidMesh(scene.blossomNailsMesh)

                // Separate left-hand and right-hand vertices across palms + fingers + fingernails
                // (blossomNailsMesh stores 10 fingernails first, then 10 toenails)
                val leftPts = ArrayList<FloatArray>()
                val rightPts = ArrayList<FloatArray>()
                fun collectHalfSplit(mesh: DynamicGlMesh, countToScan: Int = mesh.vertexCount) {
                    val half = countToScan / 2
                    val vd = mesh.vertexData
                    for (i in 0 until half) {
                        val o = i * stride
                        leftPts.add(floatArrayOf(vd[o], vd[o + 1], vd[o + 2]))
                    }
                    for (i in half until countToScan) {
                        val o = i * stride
                        rightPts.add(floatArrayOf(vd[o], vd[o + 1], vd[o + 2]))
                    }
                }
                collectHalfSplit(scene.blossomPalmsMesh)
                collectHalfSplit(scene.blossomHandsMesh)
                collectHalfSplit(scene.blossomNailsMesh, scene.blossomNailsMesh.vertexCount / 2)

                var minPairDistSq = Float.POSITIVE_INFINITY
                var maxLeftFwd = Float.NEGATIVE_INFINITY
                var minRightFwd = Float.POSITIVE_INFINITY
                var overlapPenetrations = 0
                for (lp in leftPts) {
                    val lFwd = (lp[0] - mouthOrigin.x) * mouthFwd.x +
                        (lp[1] - mouthOrigin.y) * mouthFwd.y +
                        (lp[2] - mouthOrigin.z) * mouthFwd.z
                    if (lFwd > maxLeftFwd) maxLeftFwd = lFwd
                }
                for (rp in rightPts) {
                    val rFwd = (rp[0] - mouthOrigin.x) * mouthFwd.x +
                        (rp[1] - mouthOrigin.y) * mouthFwd.y +
                        (rp[2] - mouthOrigin.z) * mouthFwd.z
                    if (rFwd < minRightFwd) minRightFwd = rFwd
                }
                for (lp in leftPts) {
                    val lFwd = (lp[0] - mouthOrigin.x) * mouthFwd.x +
                        (lp[1] - mouthOrigin.y) * mouthFwd.y +
                        (lp[2] - mouthOrigin.z) * mouthFwd.z
                    for (rp in rightPts) {
                        val dx = rp[0] - lp[0]
                        val dy = rp[1] - lp[1]
                        val dz = rp[2] - lp[2]
                        val d2 = dx * dx + dy * dy + dz * dz
                        if (d2 < minPairDistSq) minPairDistSq = d2
                        val rFwd = (rp[0] - mouthOrigin.x) * mouthFwd.x +
                            (rp[1] - mouthOrigin.y) * mouthFwd.y +
                            (rp[2] - mouthOrigin.z) * mouthFwd.z
                        val fwdDelta = rFwd - lFwd
                        val planeDistSq = (d2 - fwdDelta * fwdDelta).coerceAtLeast(0f)
                        if (planeDistSq < 0.008f && fwdDelta <= 0.005f) {
                            overlapPenetrations++
                        }
                    }
                }
                val minDist = sqrt(minPairDistSq)
                println(
                    "V49_DUAL_MOUTH turn=%.2f pitch=%.2f p=%.2f minDist=%.4f overlapPen=%d maxLFwd=%.3f minRFwd=%.3f".format(
                        turn, pitch, p, minDist, overlapPenetrations, maxLeftFwd, minRightFwd
                    )
                )
                assertEquals(
                    "Dual HAND_OVER_MOUTH must have ZERO hand-to-hand penetrations (turn=$turn, pitch=$pitch, p=$p)",
                    0,
                    overlapPenetrations
                )
                assertTrue(
                    "Dual HAND_OVER_MOUTH must maintain clean 3D separation between hands (minDist=$minDist > 0.015, turn=$turn, pitch=$pitch, p=$p)",
                    minDist > 0.015f
                )
            }
        }
    }

    @Test
    fun v50OneHandVWristContinuityAcrossHandsAndTransitions() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val pCount = scene.blossomPalmsMesh.vertexCount
        val halfPalm = pCount / 2
        val bCount = scene.blossomBodyMesh.vertexCount

        fun measureWristContinuity(label: String, side: Float, st: VulvaDeformationState): FloatArray {
            scene.update(st, includeLithotomyBody = true)
            assertValidMesh(scene.blossomBodyMesh)
            assertValidMesh(scene.blossomPalmsMesh)
            assertValidMesh(scene.blossomHandsMesh)

            val ctx = BlossomArmIkRig.ArmPoseContext(
                liveOuterSpread = if (side < 0f) st.leftOuter else st.rightOuter,
                breastSize = st.breastSize,
                headTurn = st.headTurn,
                headPitch = st.headPitch
            )
            val p = if (side < 0f) st.leftArmProgress else st.rightArmProgress
            val pose = if (side < 0f) st.leftArmPose else st.rightArmPose
            val sol = BlossomArmIkRig.solveSideArmPose(side, pose, p, ctx)

            // 1. Forearm-to-hand bend angle (0 deg = straight, 90 deg = sharp right-angle kink)
            val cosBend = sol.poseForearm.axisY.dot(sol.poseHand.axisY).coerceIn(-1f, 1f)
            val bendDeg = Math.toDegrees(kotlin.math.acos(cosBend.toDouble())).toFloat()
            val twistDeg = Math.toDegrees(sol.wristTwistRad.toDouble()).toFloat()
            // Dorsal angle difference between twisted forearm Z and hand dorsal Z
            val twistedFor = sol.poseForearm.rotatedAroundY(sol.wristTwistRad)
            val dorsalDot = twistedFor.axisZ.dot(sol.poseHand.axisZ).coerceIn(-1f, 1f)
            val dorsalTiltDeg = Math.toDegrees(kotlin.math.acos(dorsalDot.toDouble())).toFloat()

            val bVerts = scene.blossomBodyMesh.vertexData
            val pVerts = scene.blossomPalmsMesh.vertexData
            val pStart = if (side < 0f) 0 else halfPalm
            val pEnd = if (side < 0f) halfPalm else pCount

            // Transform palm vertices into poseHand local frame (lx, ly along hand, lz dorsal)
            val pLocX = FloatArray(halfPalm)
            val pLocY = FloatArray(halfPalm)
            val pLocZ = FloatArray(halfPalm)
            val pWPosX = FloatArray(halfPalm); val pWPosY = FloatArray(halfPalm); val pWPosZ = FloatArray(halfPalm)
            val pWNx = FloatArray(halfPalm); val pWNy = FloatArray(halfPalm); val pWNz = FloatArray(halfPalm)
            for (i in 0 until halfPalm) {
                val o = (pStart + i) * stride
                val vx = pVerts[o]; val vy = pVerts[o + 1]; val vz = pVerts[o + 2]
                pWPosX[i] = vx; pWPosY[i] = vy; pWPosZ[i] = vz
                pWNx[i] = pVerts[o + 3]; pWNy[i] = pVerts[o + 4]; pWNz[i] = pVerts[o + 5]
                val lp = sol.poseHand.worldToLocalPoint(vx, vy, vz)
                pLocX[i] = lp.x; pLocY[i] = lp.y; pLocZ[i] = lp.z
            }

            // 2. Measure dorsal forearm-cap overhang: any body-mesh vertex extending over the back of the palm
            //    (ly > 0.04 along poseHand) that protrudes dorsally (+lz) above the nearest dorsal palm vertex!
            var maxDorsalCapPoke = 0f
            var maxDorsalCapLy = 0f
            var worstCapDist = 0f
            for (bi in 0 until bCount) {
                val bo = bi * stride
                val bx = bVerts[bo]; val by = bVerts[bo + 1]; val bz = bVerts[bo + 2]
                val dxW = bx - sol.wrist.x; val dyW = by - sol.wrist.y; val dzW = bz - sol.wrist.z
                if (dxW * dxW + dyW * dyW + dzW * dzW > 0.72f * 0.72f) continue
                val lp = sol.poseHand.worldToLocalPoint(bx, by, bz)
                if (lp.y < 0.04f || lp.y > 0.78f || lp.z < 0.04f) continue
                var bestD2 = Float.POSITIVE_INFINITY
                var bestPz = Float.POSITIVE_INFINITY
                for (pi in 0 until halfPalm) {
                    if (pLocZ[pi] < 0.02f) continue
                    val ddx = pLocX[pi] - lp.x
                    val ddy = pLocY[pi] - lp.y
                    val d2 = ddx * ddx + ddy * ddy
                    if (d2 < bestD2) {
                        bestD2 = d2
                        bestPz = pLocZ[pi]
                    }
                }
                if (bestD2 < 0.012f) {
                    val poke = lp.z - bestPz
                    if (poke > maxDorsalCapPoke) {
                        maxDorsalCapPoke = poke
                        maxDorsalCapLy = lp.y
                        worstCapDist = sqrt(bestD2)
                    }
                }
            }

            // 3. Measure true geometric wrist-collar surface gap between palm root ring (first ring r=0)
            //    and the blossomBodyMesh wrist triangle surface (point-to-triangle distance + interpolated normal dot).
            fun closestPointOnTriangle(
                px: Float, py: Float, pz: Float,
                ax: Float, ay: Float, az: Float,
                bx: Float, by: Float, bz: Float,
                cx: Float, cy: Float, cz: Float,
                outBary: FloatArray
            ): Float {
                val abx = bx - ax; val aby = by - ay; val abz = bz - az
                val acx = cx - ax; val acy = cy - ay; val acz = cz - az
                val apx = px - ax; val apy = py - ay; val apz = pz - az
                val d1 = abx * apx + aby * apy + abz * apz
                val d2 = acx * apx + acy * apy + acz * apz
                if (d1 <= 0f && d2 <= 0f) {
                    outBary[0] = 1f; outBary[1] = 0f; outBary[2] = 0f
                    return apx * apx + apy * apy + apz * apz
                }
                val bpx = px - bx; val bpy = py - by; val bpz = pz - bz
                val d3 = abx * bpx + aby * bpy + abz * bpz
                val d4 = acx * bpx + acy * bpy + acz * bpz
                if (d3 >= 0f && d4 <= d3) {
                    outBary[0] = 0f; outBary[1] = 1f; outBary[2] = 0f
                    return bpx * bpx + bpy * bpy + bpz * bpz
                }
                val vc = d1 * d4 - d3 * d2
                if (vc <= 0f && d1 >= 0f && d3 <= 0f) {
                    val v = d1 / (d1 - d3).coerceAtLeast(1e-8f)
                    outBary[0] = 1f - v; outBary[1] = v; outBary[2] = 0f
                    val qx = ax + abx * v - px; val qy = ay + aby * v - py; val qz = az + abz * v - pz
                    return qx * qx + qy * qy + qz * qz
                }
                val cpx = px - cx; val cpy = py - cy; val cpz = pz - cz
                val d5 = abx * cpx + aby * cpy + abz * cpz
                val d6 = acx * cpx + acy * cpy + acz * cpz
                if (d6 >= 0f && d5 <= d6) {
                    outBary[0] = 0f; outBary[1] = 0f; outBary[2] = 1f
                    return cpx * cpx + cpy * cpy + cpz * cpz
                }
                val vb = d5 * d2 - d1 * d6
                if (vb <= 0f && d2 >= 0f && d6 <= 0f) {
                    val w = d2 / (d2 - d6).coerceAtLeast(1e-8f)
                    outBary[0] = 1f - w; outBary[1] = 0f; outBary[2] = w
                    val qx = ax + acx * w - px; val qy = ay + acy * w - py; val qz = az + acz * w - pz
                    return qx * qx + qy * qy + qz * qz
                }
                val va = d3 * d6 - d5 * d4
                if (va <= 0f && (d4 - d3) >= 0f && (d5 - d6) >= 0f) {
                    val w = (d4 - d3) / ((d4 - d3) + (d5 - d6)).coerceAtLeast(1e-8f)
                    outBary[0] = 0f; outBary[1] = 1f - w; outBary[2] = w
                    val qx = bx + (cx - bx) * w - px; val qy = by + (cy - by) * w - py; val qz = bz + (cz - bz) * w - pz
                    return qx * qx + qy * qy + qz * qz
                }
                val denom = (va + vb + vc).coerceAtLeast(1e-8f)
                val v = vb / denom
                val w = vc / denom
                outBary[0] = 1f - v - w; outBary[1] = v; outBary[2] = w
                val qx = ax + abx * v + acx * w - px
                val qy = ay + aby * v + acy * w - py
                val qz = az + abz * v + acz * w - pz
                return qx * qx + qy * qy + qz * qz
            }

            // Collect nearby wrist triangles from blossomBodyMesh once for fast surface-distance queries
            val bIdxBuf = scene.blossomBodyMesh.indexBuffer
            bIdxBuf.position(0)
            val nearTris = IntArray(scene.blossomBodyMesh.indexCount)
            var nearTriCount = 0
            var ti = 0
            while (ti + 2 < scene.blossomBodyMesh.indexCount) {
                val i0 = bIdxBuf.get(ti).toInt() and 0xFFFF
                val i1 = bIdxBuf.get(ti + 1).toInt() and 0xFFFF
                val i2 = bIdxBuf.get(ti + 2).toInt() and 0xFFFF
                ti += 3
                val o0 = i0 * stride
                val dx = bVerts[o0] - sol.wrist.x
                val dy = bVerts[o0 + 1] - sol.wrist.y
                val dz = bVerts[o0 + 2] - sol.wrist.z
                if (dx * dx + dy * dy + dz * dz < 0.65f * 0.65f) {
                    nearTris[nearTriCount++] = i0
                    nearTris[nearTriCount++] = i1
                    nearTris[nearTriCount++] = i2
                }
            }

            var maxCollarGap = 0f
            var worstCollarC = -1
            var minCollarNormalDot = 1f
            val cols = 28 // palm cols in BlossomUpperBodyBuilder
            val bary = FloatArray(3)
            for (c in 0 until cols) {
                val px = pWPosX[c]; val py = pWPosY[c]; val pz = pWPosZ[c]
                val pnx = pWNx[c]; val pny = pWNy[c]; val pnz = pWNz[c]
                var bestD2 = Float.POSITIVE_INFINITY
                var bestDot = 1f
                var k = 0
                while (k < nearTriCount) {
                    val o0 = nearTris[k] * stride
                    val o1 = nearTris[k + 1] * stride
                    val o2 = nearTris[k + 2] * stride
                    k += 3
                    val d2 = closestPointOnTriangle(
                        px, py, pz,
                        bVerts[o0], bVerts[o0 + 1], bVerts[o0 + 2],
                        bVerts[o1], bVerts[o1 + 1], bVerts[o1 + 2],
                        bVerts[o2], bVerts[o2 + 1], bVerts[o2 + 2],
                        bary
                    )
                    if (d2 < bestD2) {
                        bestD2 = d2
                        val nx = bVerts[o0 + 3] * bary[0] + bVerts[o1 + 3] * bary[1] + bVerts[o2 + 3] * bary[2]
                        val ny = bVerts[o0 + 4] * bary[0] + bVerts[o1 + 4] * bary[1] + bVerts[o2 + 4] * bary[2]
                        val nz = bVerts[o0 + 5] * bary[0] + bVerts[o1 + 5] * bary[1] + bVerts[o2 + 5] * bary[2]
                        val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                        bestDot = (nx * pnx + ny * pny + nz * pnz) / nLen
                    }
                }
                val gap = sqrt(bestD2)
                if (gap > maxCollarGap) {
                    maxCollarGap = gap
                    worstCollarC = c
                }
                if (bestDot < minCollarNormalDot) minCollarNormalDot = bestDot
            }

            val wcPhiDeg = if (worstCollarC >= 0) worstCollarC * 360f / (cols - 1) else -1f
            val wLoc = if (worstCollarC >= 0) "(%.2f,%.2f,%.2f)".format(pLocX[worstCollarC], pLocY[worstCollarC], pLocZ[worstCollarC]) else ""
            println(
                "V50_1HV_WRIST [%s] side=%+.0f p=%.2f bend=%.1fdeg twist=%.1fdeg dorsTilt=%.1fdeg dorsalCapPoke=%.4f(@ly=%.2f,d=%.3f) collarSurfGap=%.4f(c=%d,phi=%.0fdeg,loc=%s) minNormDot=%.3f elbow=(%.2f,%.2f,%.2f) wrist=(%.2f,%.2f,%.2f)".format(
                    label, side, p, bendDeg, twistDeg, dorsalTiltDeg,
                    maxDorsalCapPoke, maxDorsalCapLy, worstCapDist,
                    maxCollarGap, worstCollarC, wcPhiDeg, wLoc, minCollarNormalDot,
                    sol.elbow.x, sol.elbow.y, sol.elbow.z,
                    sol.wrist.x, sol.wrist.y, sol.wrist.z
                )
            )
            return floatArrayOf(bendDeg, dorsalTiltDeg, maxDorsalCapPoke, maxCollarGap, minCollarNormalDot)
        }

        val failures = ArrayList<String>()
        for (side in floatArrayOf(-1f, +1f)) {
            val sTag = if (side < 0f) "L" else "R"
            // Approach, hold, release
            for (p in floatArrayOf(0.25f, 0.50f, 0.75f, 1.00f, 0.60f, 0.20f)) {
                val st = if (side < 0f) {
                    VulvaDeformationState(leftArmPose = BlossomArmPose.SPREAD_LABIA_1H_V, leftArmProgress = p, leftOuter = p * 0.45f, rightOuter = p * 0.45f)
                } else {
                    VulvaDeformationState(rightArmPose = BlossomArmPose.SPREAD_LABIA_1H_V, rightArmProgress = p, leftOuter = p * 0.45f, rightOuter = p * 0.45f)
                }
                val m = measureWristContinuity("${sTag}_p%.2f".format(p), side, st)
                if (m[0] > 48f) failures.add("${sTag}_p$p: excessive wrist flexion kink (${m[0]}deg > 48deg)")
                if (m[2] > 0.016f) failures.add("${sTag}_p$p: dorsal forearm cap protrudes over back of hand (poke=${m[2]} > 0.016)")
                if (m[3] > 0.035f) failures.add("${sTag}_p$p: wrist collar surface seam gap too large (surfGap=${m[3]} > 0.035)")
                if (m[4] < 0.72f) failures.add("${sTag}_p$p: wrist collar shading normal seam too sharp (minNormDot=${m[4]} < 0.72)")
            }
            // Direct switch from GRAB_BREAST & HAND_OVER_MOUTH -> SPREAD_LABIA_1H_V (re-using same scene mesh!)
            for (prevPose in listOf(BlossomArmPose.GRAB_BREAST, BlossomArmPose.HAND_OVER_MOUTH)) {
                val prevSt = if (side < 0f) {
                    VulvaDeformationState(leftArmPose = prevPose, leftArmProgress = 1.0f)
                } else {
                    VulvaDeformationState(rightArmPose = prevPose, rightArmProgress = 1.0f)
                }
                scene.update(prevSt, includeLithotomyBody = true)
                val switchSt = if (side < 0f) {
                    VulvaDeformationState(leftArmPose = BlossomArmPose.SPREAD_LABIA_1H_V, leftArmProgress = 1.0f, leftOuter = 0.45f, rightOuter = 0.45f)
                } else {
                    VulvaDeformationState(rightArmPose = BlossomArmPose.SPREAD_LABIA_1H_V, rightArmProgress = 1.0f, leftOuter = 0.45f, rightOuter = 0.45f)
                }
                val m = measureWristContinuity("${sTag}_from_${prevPose.name}", side, switchSt)
                if (m[0] > 48f) failures.add("${sTag}_from_${prevPose.name}: wrist kink (${m[0]}deg)")
                if (m[2] > 0.016f) failures.add("${sTag}_from_${prevPose.name}: dorsal cap poke (${m[2]})")
                if (m[3] > 0.035f) failures.add("${sTag}_from_${prevPose.name}: collar surface gap (${m[3]})")
            }
        }
        assertTrue("1-hand V wrist continuity failures:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun v50UpperChestRestPoseClearanceAndBreathLockstep() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val vertsPerFinger = FC * FR

        // 1. Left and right single-hand UPPER_CHEST_REST across approach & hold + breast sizes
        for (side in floatArrayOf(-1f, +1f)) {
            for (bSize in floatArrayOf(0.0f, 0.50f, 1.0f)) {
                val ctx = BlossomArmIkRig.ArmPoseContext(breastSize = bSize)
                for (p in floatArrayOf(0.25f, 0.60f, 1.0f)) {
                    val sol = BlossomArmIkRig.solveSideArmPose(side, BlossomArmPose.UPPER_CHEST_REST, p, ctx)
                    val upperLen = (sol.elbow - sol.shoulder).len()
                    val forearmLen = (sol.wrist - sol.elbow).len()
                    assertTrue(
                        "UPPER_CHEST_REST upper arm length exact (side=$side, p=$p, len=$upperLen)",
                        abs(upperLen - BlossomArmIkRig.UPPER_ARM_LEN) < 0.003f
                    )
                    assertTrue(
                        "UPPER_CHEST_REST forearm length exact (side=$side, p=$p, len=$forearmLen)",
                        abs(forearmLen - BlossomArmIkRig.FOREARM_LEN) < 0.003f
                    )
                    val det = sol.poseHand.axisX.cross(sol.poseHand.axisY).dot(sol.poseHand.axisZ)
                    assertTrue("UPPER_CHEST_REST hand frame right-handed (det=$det)", det in 0.99f..1.01f)
                }

                val st = VulvaDeformationState(
                    breastSize = bSize,
                    leftArmPose = if (side < 0f) BlossomArmPose.UPPER_CHEST_REST else BlossomArmPose.REST,
                    leftArmProgress = if (side < 0f) 1.0f else 0f,
                    rightArmPose = if (side > 0f) BlossomArmPose.UPPER_CHEST_REST else BlossomArmPose.REST,
                    rightArmProgress = if (side > 0f) 1.0f else 0f
                )
                scene.update(st, includeLithotomyBody = true)
                assertValidMesh(scene.blossomBodyMesh)
                assertValidMesh(scene.blossomPalmsMesh)
                assertValidMesh(scene.blossomHandsMesh)

                val hData = scene.blossomHandsMesh.vertexData
                val sideIdx = if (side < 0f) 0 else 1
                var minFingerSdf = Float.POSITIVE_INFINITY
                var avgY = 0f
                var count = 0
                for (fIdx in 0 until 5) {
                    val fStart = (sideIdx * 5 + fIdx) * vertsPerFinger
                    for (k in 0 until vertsPerFinger) {
                        val o = (fStart + k) * stride
                        val x = hData[o]; val y = hData[o + 1]; val z = hData[o + 2]
                        val s = BlossomArmIkRig.evaluateTorsoOnlySdfApprox(x, y, z)
                        if (s < minFingerSdf) minFingerSdf = s
                        avgY += y; count++
                    }
                }
                avgY /= count.coerceAtLeast(1)
                println(
                    "V50_UPPER_CHEST side=%+.0f bSize=%.2f avgFingerY=%.2f minTorsoSdf=%.4f".format(
                        side, bSize, avgY, minFingerSdf
                    )
                )
                assertTrue(
                    "UPPER_CHEST_REST fingers must rest in upper chest / sternum band (y in 4.30..6.25), got $avgY",
                    avgY in 4.30f..6.25f
                )
                assertTrue(
                    "UPPER_CHEST_REST fingers must not sink into torso (minTorsoSdf=$minFingerSdf > -0.04)",
                    minFingerSdf > -0.04f
                )
            }
        }

        // 2. Dual UPPER_CHEST_REST keeps left & right hands cleanly separated (zero hand-to-hand clipping)
        val dualState = VulvaDeformationState(
            leftArmPose = BlossomArmPose.UPPER_CHEST_REST,
            leftArmProgress = 1.0f,
            rightArmPose = BlossomArmPose.UPPER_CHEST_REST,
            rightArmProgress = 1.0f
        )
        scene.update(dualState, includeLithotomyBody = true)
        val pData = scene.blossomPalmsMesh.vertexData
        val halfP = scene.blossomPalmsMesh.vertexCount / 2
        var minDualDistSq = Float.POSITIVE_INFINITY
        for (i in 0 until halfP step 3) {
            val lo = i * stride
            val lx = pData[lo]; val ly = pData[lo + 1]; val lz = pData[lo + 2]
            for (j in halfP until scene.blossomPalmsMesh.vertexCount step 3) {
                val ro = j * stride
                val dx = pData[ro] - lx; val dy = pData[ro + 1] - ly; val dz = pData[ro + 2] - lz
                val d2 = dx * dx + dy * dy + dz * dz
                if (d2 < minDualDistSq) minDualDistSq = d2
            }
        }
        val minDualDist = sqrt(minDualDistSq)
        println("V50_DUAL_UPPER_CHEST minPalmSeparation=%.4f".format(minDualDist))
        assertTrue("Dual UPPER_CHEST_REST palms must not clip into each other (minDist=$minDualDist > 0.04)", minDualDist > 0.04f)

        // 3. Verify 1:1 deep-breath chest lockstep weight for UPPER_CHEST_REST
        assertEquals(
            "UPPER_CHEST_REST at full pose must follow deep breaths at weight 1.0",
            1.0f,
            VulvaGlTextureView.evaluateHandBreathWeight(legsMode = true, pose = BlossomArmPose.UPPER_CHEST_REST, progress = 1.0f),
            1e-4f
        )
        assertEquals(
            "UPPER_CHEST_REST at p=0.0 must have zero breath offset",
            0.0f,
            VulvaGlTextureView.evaluateHandBreathWeight(legsMode = true, pose = BlossomArmPose.UPPER_CHEST_REST, progress = 0.0f),
            1e-4f
        )
    }

    @Test
    fun v73DirectArmPoseTransitionsPreserveBoneLengthsAndClearBody() {
        val activePoses = listOf(
            BlossomArmPose.SPREAD_LABIA_1H_V,
            BlossomArmPose.GRAB_BREAST,
            BlossomArmPose.UPPER_CHEST_REST,
            BlossomArmPose.HAND_OVER_MOUTH
        )
        val scene = VulvaAnatomySceneMesh()
        val ctx = BlossomArmIkRig.ArmPoseContext(breastSize = 0.50f)

        // 1. Every ordered pair of distinct active poses on both Left & Right arms preserves exact bone lengths,
        //    right-handed hand frames, and non-detouring smooth mid-arc clearance without returning to REST.
        for (side in listOf(-1f, 1f)) {
            val restSol = BlossomArmIkRig.solveSideArmPose(side, BlossomArmPose.REST, 0f, ctx)
            for (fromPose in activePoses) {
                for (toPose in activePoses) {
                    if (fromPose == toPose) continue
                    val solStart = BlossomArmIkRig.solveSideArmPose(side, fromPose, 1f, ctx)
                    val solEnd = BlossomArmIkRig.solveSideArmPose(side, toPose, 1f, ctx)
                    var prevWrist = solStart.wrist
                    for (t in floatArrayOf(0.0f, 0.25f, 0.50f, 0.75f, 1.0f)) {
                        val sol = BlossomArmIkRig.solveBlendedSideArmTransition(side, fromPose, toPose, t, ctx)
                        val upperLen = (sol.elbow - sol.shoulder).len()
                        val forearmLen = (sol.wrist - sol.elbow).len()
                        assertTrue(
                            "Direct $fromPose->$toPose upper arm exact (side=$side, t=$t, len=$upperLen)",
                            abs(upperLen - BlossomArmIkRig.UPPER_ARM_LEN) < 0.004f
                        )
                        assertTrue(
                            "Direct $fromPose->$toPose forearm exact (side=$side, t=$t, len=$forearmLen)",
                            abs(forearmLen - BlossomArmIkRig.FOREARM_LEN) < 0.004f
                        )
                        val det = sol.poseHand.axisX.cross(sol.poseHand.axisY).dot(sol.poseHand.axisZ)
                        assertTrue("Direct $fromPose->$toPose hand frame right-handed (det=$det)", det in 0.99f..1.01f)
                        if (t == 0.50f) {
                            val distToRest = (sol.wrist - restSol.wrist).len()
                            assertTrue(
                                "Direct $fromPose->$toPose midpoint must not detour to REST (distToRest=$distToRest > 0.45)",
                                distToRest > 0.45f
                            )
                        }
                        prevWrist = sol.wrist
                    }
                    assertTrue(
                        "Direct $fromPose->$toPose endpoint matches target wrist",
                        (prevWrist - solEnd.wrist).len() < 0.002f
                    )
                }
            }
        }

        // 2. Scene update with an active mid-flight direct transition produces 100% finite vertices & normals
        scene.update(
            VulvaDeformationState(
                leftArmPose = BlossomArmPose.HAND_OVER_MOUTH,
                leftArmProgress = 1f,
                leftArmFromPose = BlossomArmPose.GRAB_BREAST,
                leftArmTransition = 0.5f,
                rightArmPose = BlossomArmPose.UPPER_CHEST_REST,
                rightArmProgress = 1f,
                rightArmFromPose = BlossomArmPose.SPREAD_LABIA_1H_V,
                rightArmTransition = 0.5f
            ),
            includeLithotomyBody = true
        )
        for (mesh in listOf(scene.blossomBodyMesh, scene.blossomPalmsMesh, scene.blossomHandsMesh, scene.blossomNailsMesh)) {
            for (v in mesh.vertexData) {
                assertTrue("Direct arm transition mesh values must all be finite", v.isFinite())
            }
        }

        // 3. Hand breathing weight smoothly blends during lower-to-upper direct transition
        val midBreath = VulvaGlTextureView.evaluateHandBreathWeight(
            legsMode = true,
            pose = BlossomArmPose.GRAB_BREAST,
            progress = 1.0f,
            fromPose = BlossomArmPose.SPREAD_LABIA_1H_V,
            transition = 0.5f
        )
        assertEquals("Mid-transition breath weight between lower and upper pose is 0.5", 0.5f, midBreath, 1e-4f)

        // 4. Eye color defaults to Ocean Blue and provides multiple presets
        assertTrue("Eye color presets should offer >= 6 natural shades", BlossomEyeColors.size >= 6)
        assertEquals("Default eye color preserves Blossom's signature Ocean Blue", "Ocean Blue", BlossomEyeColors[0].name)
    }
}



// AI Studio sync refresh 2026-12-22
