package com.example

import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class BlossomArmIkRigTest {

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
                    val fingerIdx = (i / (16 * 18)) % 5
                    val sideLabel = if (i < 16 * 18 * 5) "L" else "R"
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
    fun betaFingertipContactMeetsDeformedOuterLabiaWithoutGapClippingOrSnapping() {
        val scene = VulvaAnatomySceneMesh()
        val baselineScene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        fun smoothStep(e0: Float, e1: Float, x: Float): Float {
            val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }

        // Helper: find actual rendered vulva-patch surface Z at (x, y) via nearest mesh vertex
        fun samplePatchMeshZ(mesh: DynamicGlMesh, x: Float, y: Float): Float {
            val data = mesh.vertexData
            var bestD2 = Float.POSITIVE_INFINITY
            var bestZ = 0f
            for (i in 0 until mesh.vertexCount) {
                val o = i * stride
                val dx = data[o] - x
                val dy = data[o + 1] - y
                val d2 = dx * dx + dy * dy
                if (d2 < bestD2) {
                    bestD2 = d2
                    bestZ = data[o + 2]
                }
            }
            return bestZ
        }

        // Helper: measure a finger's distal pad (r = 10..17) lowest Z clearance against the actual rendered patch
        data class PadContactStats(
            val minDzToPatch: Float,
            val padX: Float,
            val padY: Float,
            val padZ: Float,
            val patchZAtPad: Float,
            val minDist3DToPatch: Float
        )
        fun measureFingerPad(meshHands: DynamicGlMesh, meshPatch: DynamicGlMesh, sideIdx: Int, fingerIdx: Int): PadContactStats {
            val hData = meshHands.vertexData
            val pData = meshPatch.vertexData
            val pVerts = meshPatch.vertexCount
            val baseVert = (sideIdx * 5 + fingerIdx) * 16 * 18
            var minDz = Float.POSITIVE_INFINITY
            var bestX = 0f; var bestY = 0f; var bestZ = 0f; var bestPatchZ = 0f
            var minDist3D = Float.POSITIVE_INFINITY
            for (r in 10 until 18) {
                for (c in 0 until 16) {
                    val o = (baseVert + r * 16 + c) * stride
                    val vx = hData[o]; val vy = hData[o + 1]; val vz = hData[o + 2]
                    val pzHere = samplePatchMeshZ(meshPatch, vx, vy)
                    val dz = vz - pzHere
                    if (dz < minDz) {
                        minDz = dz; bestX = vx; bestY = vy; bestZ = vz; bestPatchZ = pzHere
                    }
                    for (pv in 0 until pVerts) {
                        val po = pv * stride
                        val px = pData[po]; val py = pData[po + 1]; val pz = pData[po + 2]
                        if (abs(px - vx) > 0.25f || abs(py - vy) > 0.25f) continue
                        val d = sqrt((px - vx) * (px - vx) + (py - vy) * (py - vy) + (pz - vz) * (pz - vz))
                        if (d < minDist3D) minDist3D = d
                    }
                }
            }
            return PadContactStats(minDz, bestX, bestY, bestZ, bestPatchZ, minDist3D)
        }

        // Verify both v38 default (57% elastic cap -> 0.43 spread + 85% asymmetry + relaxed hands)
        // AND baseline full spread (0% elastic -> 0.56 outer / 0.60 inner, symmetric, relaxed hands OFF)
        val scenarios = listOf(
            Triple("v38_default_0.43", 0.43f, true),
            Triple("baseline_0.56", 0.56f, false)
        )

        // Dense monotonic sweep: approach (0.00 -> 1.00) and release (1.00 -> 0.00) in 0.02 steps
        val approachSteps = (0..50).map { it / 50f }
        val releaseSteps = (49 downTo 0).map { it / 50f }
        val fullTimeline = approachSteps + releaseSteps

        for ((label, outerMax, v38Mode) in scenarios) {
            var prevLIndex: BlossomArmIkRig.Vec3? = null
            var prevRIndex: BlossomArmIkRig.Vec3? = null
            var maxStepL = 0f
            var maxStepR = 0f
            var maxHoldGapL = 0f
            var maxHoldGapR = 0f
            var minHoldDzL = Float.POSITIVE_INFINITY
            var minHoldDzR = Float.POSITIVE_INFINITY
            var minMiddleDzL = Float.POSITIVE_INFINITY
            var minMiddleDzR = Float.POSITIVE_INFINITY
            var holdIndentL = 0f
            var holdIndentR = 0f
            var maxOutsideTissueDelta = 0f

            for ((stepIdx, p) in fullTimeline.withIndex()) {
                val isRelease = stepIdx >= approachSteps.size
                val spreadT = smoothStep(0.66f, 1.00f, p)
                val outer = outerMax * spreadT
                val inner = minOf(0.60f, outerMax) * spreadT
                val baseState = VulvaDeformationState(
                    leftOuter = outer,
                    rightOuter = outer,
                    leftInner = inner,
                    rightInner = inner,
                    selfSpreadPose = p,
                    betaV3OrganicContinuity = v38Mode,
                    betaV3ContinuityStrength = 0.50f,
                    betaV3AnatomicalAsymmetry = v38Mode,
                    betaV3AsymmetryStrength = 0.85f,
                    betaV3RegionalSurfaceDetail = v38Mode,
                    betaV3SurfaceStrength = 0.36f,
                    betaV3LabialVestibuleBlend = v38Mode,
                    betaV3LabialBlendStrength = 0.75f,
                    betaV3IntricateLabiaFolds = v38Mode,
                    betaV3LabiaFoldsStrength = 0.65f,
                    betaRealismRelaxedHands = v38Mode,
                    betaRealismFingertipContact = false
                )
                val betaState = baseState.copy(betaRealismFingertipContact = true)
                scene.update(betaState, includeLithotomyBody = true)

                val lTarget = if (p > 0.001f) scene.computeOuterLabialFingertipContactTargetForTest(-1f, betaState) else null
                val rTarget = if (p > 0.001f) scene.computeOuterLabialFingertipContactTargetForTest(+1f, betaState) else null

                // Exact 2-bone arm length preservation on both sides
                for ((side, tgt) in listOf(-1f to lTarget, +1f to rTarget)) {
                    val sol = BlossomArmIkRig.solveSideArmIk(side, p, outer, contactTarget = tgt)
                    assertEquals(
                        "$label p=$p side=$side upper arm length",
                        BlossomArmIkRig.UPPER_ARM_LEN,
                        (sol.elbow - sol.shoulder).len(),
                        0.002f
                    )
                    assertEquals(
                        "$label p=$p side=$side forearm length",
                        BlossomArmIkRig.FOREARM_LEN,
                        (sol.wrist - sol.elbow).len(),
                        0.002f
                    )
                }

                // Check continuity / zero snapping across dense approach -> hold -> release steps
                val lTip = BlossomArmIkRig.computeFingertipWorldPosition(-1f, 1, p, outer, v38Mode, lTarget)
                val rTip = BlossomArmIkRig.computeFingertipWorldPosition(+1f, 1, p, outer, v38Mode, rTarget)
                prevLIndex?.let { prev -> maxStepL = maxOf(maxStepL, (lTip - prev).len()) }
                prevRIndex?.let { prev -> maxStepR = maxOf(maxStepR, (rTip - prev).len()) }
                prevLIndex = lTip
                prevRIndex = rTip

                // Verify key phases in detail (approach pre-contact, touchdown before pull, mid pull, full hold, release)
                val checkDetailed = (!isRelease && (p in listOf(0.40f, 0.56f, 0.64f, 0.66f, 0.76f, 0.88f, 1.00f))) ||
                    (isRelease && (p in listOf(0.88f, 0.66f, 0.64f, 0.56f, 0.00f)))
                if (checkDetailed) {
                    val lIndex = measureFingerPad(scene.blossomHandsMesh, scene.blossomVulvaPatchMesh, 0, 1)
                    val rIndex = measureFingerPad(scene.blossomHandsMesh, scene.blossomVulvaPatchMesh, 1, 1)
                    val lMid = measureFingerPad(scene.blossomHandsMesh, scene.blossomVulvaPatchMesh, 0, 2)
                    val rMid = measureFingerPad(scene.blossomHandsMesh, scene.blossomVulvaPatchMesh, 1, 2)

                    if (p >= 0.64f) {
                        maxHoldGapL = maxOf(maxHoldGapL, abs(lIndex.minDzToPatch))
                        maxHoldGapR = maxOf(maxHoldGapR, abs(rIndex.minDzToPatch))
                        minHoldDzL = minOf(minHoldDzL, lIndex.minDzToPatch)
                        minHoldDzR = minOf(minHoldDzR, rIndex.minDzToPatch)
                        minMiddleDzL = minOf(minMiddleDzL, lMid.minDzToPatch)
                        minMiddleDzR = minOf(minMiddleDzR, rMid.minDzToPatch)

                        // Both index pads must meet the deformed outer-labial surface BEFORE outward pull (p=0.64, 0.66)
                        // and stay flush through full hold (p=1.00): tiny bounded clearance, zero clipping!
                        assertTrue(
                            "$label p=$p release=$isRelease L index gap/clip too large: minDz=${lIndex.minDzToPatch}, dist3D=${lIndex.minDist3DToPatch}",
                            lIndex.minDzToPatch in -0.004f..0.008f && lIndex.minDist3DToPatch < 0.012f
                        )
                        assertTrue(
                            "$label p=$p release=$isRelease R index gap/clip too large: minDz=${rIndex.minDzToPatch}, dist3D=${rIndex.minDist3DToPatch}",
                            rIndex.minDzToPatch in -0.004f..0.008f && rIndex.minDist3DToPatch < 0.012f
                        )
                        // Middle fingers must not clip into the vulva surface either
                        assertTrue(
                            "$label p=$p L middle clipped vulva: minDz=${lMid.minDzToPatch}",
                            lMid.minDzToPatch >= -0.004f
                        )
                        assertTrue(
                            "$label p=$p R middle clipped vulva: minDz=${rMid.minDzToPatch}",
                            rMid.minDzToPatch >= -0.004f
                        )
                        // Lateral position must track the outer-labial contact target closely on both sides
                        assertEquals("$label p=$p L pad X tracks outer labium", lTarget!!.x, lIndex.padX, 0.035f)
                        assertEquals("$label p=$p R pad X tracks outer labium", rTarget!!.x, rIndex.padX, 0.035f)
                    }

                    // Check subtle local indentation vs baseline unindented vulva patch + preservation outside contact area
                    if (!isRelease && (p == 1.00f || p == 0.56f)) {
                        baselineScene.update(baseState, includeLithotomyBody = true)
                        val bPatch = baselineScene.blossomVulvaPatchMesh.vertexData
                        val rPatch = scene.blossomVulvaPatchMesh.vertexData
                        if (p == 1.00f) {
                            val bZL = samplePatchMeshZ(baselineScene.blossomVulvaPatchMesh, lTarget!!.x, lTarget.y)
                            val rZL = samplePatchMeshZ(scene.blossomVulvaPatchMesh, lTarget.x, lTarget.y)
                            val bZR = samplePatchMeshZ(baselineScene.blossomVulvaPatchMesh, rTarget!!.x, rTarget.y)
                            val rZR = samplePatchMeshZ(scene.blossomVulvaPatchMesh, rTarget.x, rTarget.y)
                            holdIndentL = bZL - rZL
                            holdIndentR = bZR - rZR
                            assertTrue(
                                "$label L hold indentation must be subtle and measurable (0.008..0.022), got $holdIndentL",
                                holdIndentL in 0.008f..0.022f
                            )
                            assertTrue(
                                "$label R hold indentation must be subtle and measurable (0.008..0.022), got $holdIndentR",
                                holdIndentR in 0.008f..0.022f
                            )
                            // Tissue outside the local contact footprint (r > 0.25 from both pads) MUST be bit-preserved
                            for (vi in 0 until scene.blossomVulvaPatchMesh.vertexCount) {
                                val o = vi * stride
                                val vx = bPatch[o]; val vy = bPatch[o + 1]
                                val dL = sqrt((vx - lTarget.x) * (vx - lTarget.x) + (vy - lTarget.y) * (vy - lTarget.y))
                                val dR = sqrt((vx - rTarget.x) * (vx - rTarget.x) + (vy - rTarget.y) * (vy - rTarget.y))
                                if (dL > 0.26f && dR > 0.26f) {
                                    val dzDiff = abs(rPatch[o + 2] - bPatch[o + 2])
                                    maxOutsideTissueDelta = maxOf(maxOutsideTissueDelta, dzDiff)
                                }
                            }
                            assertEquals(
                                "$label tissue outside contact footprint must stay untouched",
                                0f,
                                maxOutsideTissueDelta,
                                1e-4f
                            )
                            // Inner labia arch & clitoral glans must remain 100% bit-identical (current spread preserved!)
                            assertArrayEquals(
                                "$label labiaHoodArchMesh must stay bit-identical",
                                baselineScene.labiaHoodArchMesh.vertexData,
                                scene.labiaHoodArchMesh.vertexData,
                                0f
                            )
                            assertArrayEquals(
                                "$label glansMesh must stay bit-identical",
                                baselineScene.glansMesh.vertexData,
                                scene.glansMesh.vertexData,
                                0f
                            )
                        } else if (p == 0.56f) {
                            // Before contact (p <= 0.58) and after release easing, indentation must be exact 0!
                            assertArrayEquals(
                                "$label vulva patch must have zero indentation at p=0.56",
                                bPatch,
                                rPatch,
                                0f
                            )
                        }
                    }

                    // Check body/thigh clearance across ALL 10 fingers & BOTH palms during approach/hold/release
                    if (!isRelease && (p == 0.40f || p == 0.56f || p == 0.64f || p == 0.76f || p == 1.00f)) {
                        val hData = scene.blossomHandsMesh.vertexData
                        var minFingerBodySdf = Float.POSITIVE_INFINITY
                        var worstInfo = ""
                        for (i in 0 until scene.blossomHandsMesh.vertexCount) {
                            val o = i * stride
                            val vx = hData[o]; val vy = hData[o + 1]; val vz = hData[o + 2]
                            // Exclude the active distal outer-labia contact zone itself where index touches vulva patch
                            val nearVulvaPatch = abs(vx) < 0.48f && vy in -0.55f..0.45f
                            if (!nearVulvaPatch) {
                                val sdf = BlossomSdfBodyBuilder.evaluateBodySdf(vx, vy, vz)
                                if (sdf < minFingerBodySdf) {
                                    minFingerBodySdf = sdf
                                    val fIdx = (i / (16 * 18)) % 5
                                    val sLbl = if (i < 16 * 18 * 5) "L" else "R"
                                    val row = (i % (16 * 18)) / 16
                                    worstInfo = "$sLbl f#$fIdx r=$row at (${"%.3f".format(vx)},${"%.3f".format(vy)},${"%.3f".format(vz)})"
                                }
                            }
                        }
                        assertTrue(
                            "$label p=$p non-contact finger vertices must clear thighs/body (minSdf=$minFingerBodySdf, $worstInfo)",
                            minFingerBodySdf > 0.005f
                        )
                        val palmData = scene.blossomPalmsMesh.vertexData
                        var minPalmSdf = Float.POSITIVE_INFINITY
                        for (i in 0 until scene.blossomPalmsMesh.vertexCount) {
                            val o = i * stride
                            val sdf = BlossomSdfBodyBuilder.evaluateBodySdf(palmData[o], palmData[o + 1], palmData[o + 2])
                            if (sdf < minPalmSdf) minPalmSdf = sdf
                        }
                        assertTrue(
                            "$label p=$p palms must clear anterior thighs & groin (minPalmSdf=$minPalmSdf)",
                            minPalmSdf > 0.005f
                        )
                    }
                }
            }

            // Release return to p = 0.00 must ease indentation completely out to exact 0
            baselineScene.update(
                VulvaDeformationState(
                    betaV3OrganicContinuity = v38Mode,
                    betaV3ContinuityStrength = 0.50f,
                    betaV3AnatomicalAsymmetry = v38Mode,
                    betaV3AsymmetryStrength = 0.85f,
                    betaV3RegionalSurfaceDetail = v38Mode,
                    betaV3SurfaceStrength = 0.36f,
                    betaV3LabialVestibuleBlend = v38Mode,
                    betaV3LabialBlendStrength = 0.75f,
                    betaV3IntricateLabiaFolds = v38Mode,
                    betaV3LabiaFoldsStrength = 0.65f,
                    betaRealismRelaxedHands = v38Mode,
                    betaRealismFingertipContact = false
                ),
                includeLithotomyBody = true
            )
            assertArrayEquals(
                "$label vulva patch must ease completely back to baseline at release p=0.00",
                baselineScene.blossomVulvaPatchMesh.vertexData,
                scene.blossomVulvaPatchMesh.vertexData,
                0f
            )
            assertArrayEquals(
                "$label hands must return bit-identically to rest at release p=0.00",
                baselineScene.blossomHandsMesh.vertexData,
                scene.blossomHandsMesh.vertexData,
                0f
            )

            // No snapping: max 0.02-step displacement across approach, hold & release stays smooth
            assertTrue("$label L fingertip snapped (maxStep=$maxStepL)", maxStepL < 0.16f)
            assertTrue("$label R fingertip snapped (maxStep=$maxStepR)", maxStepR < 0.16f)

            println(
                "PASS [$label]: maxHoldGapL=${"%.4f".format(maxHoldGapL)} maxHoldGapR=${"%.4f".format(maxHoldGapR)} " +
                    "minHoldDzL=${"%.4f".format(minHoldDzL)} minHoldDzR=${"%.4f".format(minHoldDzR)} " +
                    "minMidDzL=${"%.4f".format(minMiddleDzL)} minMidDzR=${"%.4f".format(minMiddleDzR)} " +
                    "indentL=${"%.4f".format(holdIndentL)} indentR=${"%.4f".format(holdIndentR)} " +
                    "outsideDelta=${"%.6f".format(maxOutsideTissueDelta)} maxStepL=${"%.4f".format(maxStepL)} maxStepR=${"%.4f".format(maxStepR)}"
            )
        }

        // Verify toggling betaRealismFingertipContact OFF from full hold reverts ALL meshes bit-identically
        val holdBase = VulvaDeformationState(
            leftOuter = 0.43f,
            rightOuter = 0.43f,
            leftInner = 0.43f,
            rightInner = 0.43f,
            selfSpreadPose = 1.0f,
            betaV3AnatomicalAsymmetry = true,
            betaV3AsymmetryStrength = 0.85f,
            betaRealismRelaxedHands = true,
            betaRealismFingertipContact = false
        )
        baselineScene.update(holdBase, includeLithotomyBody = true)
        scene.update(holdBase.copy(betaRealismFingertipContact = true), includeLithotomyBody = true)
        scene.update(holdBase, includeLithotomyBody = true)
        assertArrayEquals("Toggle OFF must revert vulva patch bit-identically", baselineScene.blossomVulvaPatchMesh.vertexData, scene.blossomVulvaPatchMesh.vertexData, 0f)
        assertArrayEquals("Toggle OFF must revert hands bit-identically", baselineScene.blossomHandsMesh.vertexData, scene.blossomHandsMesh.vertexData, 0f)
        assertArrayEquals("Toggle OFF must revert palms bit-identically", baselineScene.blossomPalmsMesh.vertexData, scene.blossomPalmsMesh.vertexData, 0f)
        assertArrayEquals("Toggle OFF must revert nails bit-identically", baselineScene.blossomNailsMesh.vertexData, scene.blossomNailsMesh.vertexData, 0f)
        assertArrayEquals("Toggle OFF must revert body bit-identically", baselineScene.blossomBodyMesh.vertexData, scene.blossomBodyMesh.vertexData, 0f)
    }

    @Test
    fun betaFingertipContactDefaultsOffInSessionAndDeformationState() {
        val session = BlossomViewportSessionState()
        assertFalse("betaRealismFingertipContact must default OFF in session state", session.betaRealismFingertipContact)
        session.betaRealismFingertipContact = true
        session.disableAllBetaToggles()
        assertFalse("disableAllBetaToggles must turn OFF betaRealismFingertipContact", session.betaRealismFingertipContact)
        assertFalse("betaRealismFingertipContact must default OFF in VulvaDeformationState", VulvaDeformationState().betaRealismFingertipContact)
    }
}

