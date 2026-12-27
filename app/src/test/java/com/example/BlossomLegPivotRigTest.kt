package com.example

import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaCamera3D
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

class BlossomLegPivotRigTest {

    /**
     * Pure-JVM mirror of [com.example.ui.components.VulvaGlTextureView.projectPointToNormalizedScreen]
     * matching OpenGL `Matrix.setLookAtM` + `Matrix.perspectiveM(40 deg)` with `up = (0, 1, 0)`.
     */
    private fun projectFrontScreen(
        x: Float,
        y: Float,
        z: Float,
        cam: VulvaCamera3D,
        aspect: Float = 0.72f
    ): Pair<Float, Float> {
        val radius = 2.82f / cam.zoom.coerceIn(0.10f, 1.95f)
        val yawRad = Math.toRadians(cam.yawDeg.toDouble()).toFloat()
        val pitchRad = Math.toRadians(cam.pitchDeg.toDouble()).toFloat()
        val eyeX = radius * cos(pitchRad) * sin(yawRad)
        val eyeY = cam.targetY + radius * sin(pitchRad)
        val eyeZ = cam.targetZ + radius * cos(pitchRad) * cos(yawRad)

        var fx = 0f - eyeX
        var fy = cam.targetY - eyeY
        var fz = cam.targetZ - eyeZ
        val fLen = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-6f)
        fx /= fLen; fy /= fLen; fz /= fLen

        var sx = -fz
        var sy = 0f
        var sz = fx
        val sLen = sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-6f)
        sx /= sLen; sy /= sLen; sz /= sLen

        val ux = sy * fz - sz * fy
        val uy = sz * fx - sx * fz
        val uz = sx * fy - sy * fx

        val px = x - eyeX
        val py = y - eyeY
        val pz = z - eyeZ
        val vx = px * sx + py * sy + pz * sz
        val vy = px * ux + py * uy + pz * uz
        val vz = -(px * fx + py * fy + pz * fz)

        val fProj = 1f / tan(Math.toRadians(20.0)).toFloat()
        val w = (-vz).coerceAtLeast(1e-4f)
        val ndcX = (vx * (fProj / aspect)) / w
        val ndcY = (vy * fProj) / w
        val screenX = (ndcX + 1f) * 0.5f
        val screenY = (1f - ndcY) * 0.5f
        return screenX to screenY
    }

    @Test
    fun betaUpperThighPivotToggleDefaultsOffAndRevertsBitIdentically() {
        val session = BlossomViewportSessionState()
        assertFalse("Natural upper-thigh hip pivot beta toggle must default OFF in UI session", session.betaRealismUpperThighPivot)
        session.betaRealismUpperThighPivot = true
        session.disableAllBetaToggles()
        assertFalse("disableAllBetaToggles must turn betaRealismUpperThighPivot OFF", session.betaRealismUpperThighPivot)
        assertFalse("VulvaDeformationState default must keep betaRealismUpperThighPivot OFF", VulvaDeformationState().betaRealismUpperThighPivot)

        val scene = VulvaAnatomySceneMesh()
        // Arm and Leg caches must remain strictly disjoint even with the expanded upper-thigh feather band
        val armSet = scene.blossomArmSkinCache.bodyVertIndices.toHashSet()
        val legSet = scene.blossomLegSkinCache.bodyVertIndices.toHashSet()
        assertEquals("ArmSkinCache and LegSkinCache must share 0 vertices", 0, armSet.intersect(legSet).size)

        val poseOff = VulvaDeformationState(
            leftLegSpread = 0f,
            rightLegSpread = 0.75f,
            betaRealismHipThighSwing = true,
            betaRealismUpperThighPivot = false
        )
        val poseOn = poseOff.copy(betaRealismUpperThighPivot = true)

        scene.update(poseOff, includeLithotomyBody = true)
        val offBody1 = scene.blossomBodyMesh.vertexData.copyOf()
        val offToes1 = scene.blossomToesMesh.vertexData.copyOf()
        val offNails1 = scene.blossomNailsMesh.vertexData.copyOf()

        scene.update(poseOn, includeLithotomyBody = true)
        val onBody = scene.blossomBodyMesh.vertexData.copyOf()
        var maxOnVsOffDiff = 0f
        for (i in offBody1.indices) {
            val d = abs(onBody[i] - offBody1[i])
            if (d > maxOnVsOffDiff) maxOnVsOffDiff = d
        }
        assertTrue("Turning betaRealismUpperThighPivot ON must visibly move upper outer thigh (diff=$maxOnVsOffDiff)", maxOnVsOffDiff > 0.05f)

        // Toggling OFF must restore exact bit-identical coordinates
        scene.update(poseOff, includeLithotomyBody = true)
        var maxRevertBody = 0f
        for (i in offBody1.indices) {
            val d = abs(scene.blossomBodyMesh.vertexData[i] - offBody1[i])
            if (d > maxRevertBody) maxRevertBody = d
        }
        var maxRevertToes = 0f
        for (i in offToes1.indices) {
            val d = abs(scene.blossomToesMesh.vertexData[i] - offToes1[i])
            if (d > maxRevertToes) maxRevertToes = d
        }
        var maxRevertNails = 0f
        for (i in offNails1.indices) {
            val d = abs(scene.blossomNailsMesh.vertexData[i] - offNails1[i])
            if (d > maxRevertNails) maxRevertNails = d
        }
        assertEquals("Reverting betaRealismUpperThighPivot to OFF must be bit-identical on body", 0f, maxRevertBody, 0f)
        assertEquals("Reverting betaRealismUpperThighPivot to OFF must be bit-identical on toes", 0f, maxRevertToes, 0f)
        assertEquals("Reverting betaRealismUpperThighPivot to OFF must be bit-identical on nails", 0f, maxRevertNails, 0f)
    }

    @Test
    fun hipJointProjectsBesideUpperVulvaAndBetaWeightsFixUpperOuterThighPivot() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val body = scene.blossomBodyMesh
        val cache = scene.blossomLegSkinCache

        val bindVerts = body.vertexData.copyOf()
        val restState = VulvaDeformationState(betaRealismHipThighSwing = true)
        scene.update(restState, includeLithotomyBody = true)
        val restVerts = body.vertexData.copyOf()

        val vertToSlot = IntArray(body.vertexCount) { -1 }
        for (k in cache.bodyVertIndices.indices) {
            vertToSlot[cache.bodyVertIndices[k]] = k
        }

        val examFrontCam = VulvaCamera3D(yawDeg = 0f, pitchDeg = 5f, zoom = 1.02f, targetY = 0.02f, targetZ = 0.08f)
        val wideFrontCam = VulvaCamera3D(yawDeg = 0f, pitchDeg = 13f, zoom = 0.140f, targetY = 1.05f, targetZ = -0.62f)
        val armSet = scene.blossomArmSkinCache.bodyVertIndices.toHashSet()

        // 1. Verify default HIP_PIVOT (unchanged) and v46 Beta HIP_UPPER_PIVOT projections in front views
        val topLabiaZ = scene.sampleBodySurfaceZForTest(0.24f, 0.42f, restState, includeLithotomy = true)
        val glansZ = scene.sampleBodySurfaceZForTest(0f, 0.26f, restState, includeLithotomy = true)
        val midVulvaZ = scene.sampleBodySurfaceZForTest(0f, -0.06f, restState, includeLithotomy = true)
        val (_, examTopLabiaY) = projectFrontScreen(0.24f, 0.42f, topLabiaZ, examFrontCam)
        val (_, examGlansY) = projectFrontScreen(0f, 0.26f, glansZ, examFrontCam)
        val (_, examHipY) = projectFrontScreen(BlossomLegIkRig.HIP_AX, BlossomLegIkRig.HIP_Y, BlossomLegIkRig.HIP_Z, examFrontCam)
        val (_, examCenterY) = projectFrontScreen(0f, -0.06f, midVulvaZ, examFrontCam)
        val (_, wideTopLabiaY) = projectFrontScreen(0.24f, 0.42f, topLabiaZ, wideFrontCam)
        val (_, wideGlansY) = projectFrontScreen(0f, 0.26f, glansZ, wideFrontCam)
        val (_, wideHipY) = projectFrontScreen(BlossomLegIkRig.HIP_AX, BlossomLegIkRig.HIP_Y, BlossomLegIkRig.HIP_Z, wideFrontCam)
        val (_, wideUpperHipY) = projectFrontScreen(BlossomLegIkRig.HIP_UPPER_AX, BlossomLegIkRig.HIP_UPPER_Y, BlossomLegIkRig.HIP_UPPER_Z, wideFrontCam)
        val (_, wideIliacY) = projectFrontScreen(1.76f, 1.06f, 0.0f, wideFrontCam)
        val (_, wideCenterY) = projectFrontScreen(0f, -0.06f, midVulvaZ, wideFrontCam)

        println("PROJECTION_WIDE topLabiaY=%.4f upperHipY=%.4f iliacY=%.4f defaultHipY=%.4f centerY=%.4f".format(
            wideTopLabiaY, wideUpperHipY, wideIliacY, wideHipY, wideCenterY
        ))
        assertTrue(
            "Default HIP_PIVOT must remain unchanged beside upper vulva in EXAM front view (hipY=$examHipY, glansY=$examGlansY, centerY=$examCenterY)",
            examHipY < examCenterY - 0.10f && abs(examHipY - examGlansY) < 0.03f
        )
        assertTrue(
            "Default HIP_PIVOT must remain unchanged in WIDE front view (hipY=$wideHipY, topLabiaY=$wideTopLabiaY, glansY=$wideGlansY)",
            wideHipY in (wideTopLabiaY - 0.01f)..(wideGlansY + 0.01f) && wideHipY < wideCenterY - 0.02f
        )
        assertTrue(
            "Beta HIP_UPPER_PIVOT must project right on the oblique hip-bone / inguinal band between iliac crest and top of vulva (iliacY=$wideIliacY, upperHipY=$wideUpperHipY, topLabiaY=$wideTopLabiaY)",
            wideUpperHipY < wideTopLabiaY && wideUpperHipY > wideIliacY - 0.015f
        )

        fun nearestBodyVertex(tx: Float, ty: Float, tz: Float, minNz: Float = -1.0f): Int {
            var best = -1
            var bestD2 = Float.POSITIVE_INFINITY
            for (i in 0 until body.vertexCount) {
                if (armSet.contains(i)) continue
                val b = i * stride
                if (restVerts[b + 5] < minNz) continue
                val dx = restVerts[b] - tx
                val dy = restVerts[b + 1] - ty
                val dz = restVerts[b + 2] - tz
                val d2 = dx * dx + dy * dy + dz * dz
                if (d2 < bestD2) {
                    bestD2 = d2
                    best = i
                }
            }
            return best
        }

        val idx0Above = nearestBodyVertex(1.65f, 1.25f, 0.05f, minNz = -0.20f)  // Above green iliac crest (stays with pelvis)
        val idx1A = nearestBodyVertex(1.71f, 0.56f, 0.12f, minNz = -0.15f)      // Outer hip just below green hip-bone
        val idx1M = nearestBodyVertex(1.25f, 0.35f, 0.72f, minNz = 0.20f)       // Anterior front upper thigh (dead center between green & red ovals)
        val idx1B = nearestBodyVertex(1.78f, 0.30f, 0.18f, minNz = -0.15f)      // Upper outer thigh beside upper vulva / wrist level
        val idx1C = nearestBodyVertex(1.62f, -0.25f, 0.40f, minNz = 0.0f)       // Upper outer thigh beside mid vulva
        val idx2A = nearestBodyVertex(1.72f, -0.75f, 0.72f, minNz = 0.0f)       // Thigh just below upper outer thigh
        val idx3Seam = nearestBodyVertex(0.62f, 0.10f, 0.35f, minNz = 0.10f)    // Central pelvic seam (Seam D collar)
        val idxOppLeft = nearestBodyVertex(-1.78f, 0.30f, 0.18f, minNz = -0.15f)

        val probes = listOf(
            "0_AboveGreenIliac" to idx0Above,
            "1A_OuterBelowGreen" to idx1A,
            "1M_AntMidHip" to idx1M,
            "1B_UpperOuterGroin" to idx1B,
            "1C_UpperOuterLow" to idx1C,
            "2A_ThighBelow" to idx2A,
            "3_SeamD_Collar" to idx3Seam,
            "Opp_LeftUpperOuter" to idxOppLeft
        )

        // Compare OFF vs ON across: (a) one-leg outward drag, (b) one-leg inward drag, (c) full inward squeeze, (d) wide spread
        val poseSpecs = listOf(
            "OneLegOut(R+0.75)" to VulvaDeformationState(leftLegSpread = 0f, rightLegSpread = 0.75f, betaRealismHipThighSwing = true),
            "OneLegIn(R-0.30)" to VulvaDeformationState(leftLegSpread = 0f, rightLegSpread = -0.30f, betaRealismHipThighSwing = true),
            "OneLegOutLeft(L+0.75)" to VulvaDeformationState(leftLegSpread = 0.75f, rightLegSpread = 0f, betaRealismHipThighSwing = true),
            "FullSqueeze" to VulvaDeformationState(
                leftLegSpread = -0.84f, rightLegSpread = -0.84f,
                leftKneeShift = -1.12f, rightKneeShift = -1.12f,
                betaRealismHipThighSwing = true
            ),
            "WideSpread" to VulvaDeformationState(
                leftLegSpread = 0.94f, rightLegSpread = 0.94f,
                betaRealismHipThighSwing = true
            )
        )

        val tmp6 = FloatArray(6)
        fun rigidDispFor(idx: Int, sol: BlossomLegIkRig.SideLegIkSolution): Float {
            val b = idx * stride
            val rx = restVerts[b]; val ry = restVerts[b + 1]; val rz = restVerts[b + 2]
            BlossomArmIkRig.transformPointAndNormalBetweenFrames(sol.restFemur, sol.poseFemur, rx, ry, rz, 0f, 0f, 1f, tmp6)
            val dx = tmp6[0] - rx; val dy = tmp6[1] - ry; val dz = tmp6[2] - rz
            return sqrt(dx * dx + dy * dy + dz * dz)
        }
        fun actualDisp(arr: FloatArray, idx: Int): Float {
            val b = idx * stride
            val dx = arr[b] - restVerts[b]
            val dy = arr[b + 1] - restVerts[b + 1]
            val dz = arr[b + 2] - restVerts[b + 2]
            return sqrt(dx * dx + dy * dy + dz * dz)
        }

        data class MeshMetrics(
            val collarDrift: Float,
            val rimDrift: Float,
            val innerFoldL: Int,
            val innerFoldR: Int,
            val hipZoneInvert: Int,
            val maxEdgeStretch: Float,
            val worstStretchInfo: String,
            val worstMatPen: Float
        )

        val failures = mutableListOf<String>()
        fun measureMesh(label: String, posed: FloatArray): MeshMetrics {
            var maxCollarDrift = 0f
            var maxSeamRimDrift = 0f
            for (i in 0 until body.vertexCount) {
                val b = i * stride
                val bx = bindVerts[b]; val by = bindVerts[b + 1]; val bz = bindVerts[b + 2]
                val ovalR = sqrt(
                    (bx / BlossomSdfBodyBuilder.PATCH_RX).let { it * it } +
                        ((by - BlossomSdfBodyBuilder.PATCH_CENTER_Y) / BlossomSdfBodyBuilder.PATCH_RY).let { it * it }
                )
                val dzNorm = max(0f, bz - 0.56f) / 0.30f
                val collarDist3d = sqrt(ovalR * ovalR + dzNorm * dzNorm)
                if (collarDist3d <= 1.05f) {
                    val d = actualDisp(posed, i)
                    if (d > maxCollarDrift) maxCollarDrift = d
                }
                if (ovalR <= 1.00f && restVerts[b + 5] > 0.05f && restVerts[b + 2] > 0.10f) {
                    val d = actualDisp(posed, i)
                    if (d > maxSeamRimDrift) maxSeamRimDrift = d
                }
            }

            val ib = body.indexBuffer
            ib.position(0)
            var innerFoldL = 0
            var innerFoldR = 0
            var hipZoneInvert = 0
            var invMinAx = Float.POSITIVE_INFINITY; var invMaxAx = Float.NEGATIVE_INFINITY
            var invMinY = Float.POSITIVE_INFINITY; var invMaxY = Float.NEGATIVE_INFINITY
            var invMinZ = Float.POSITIVE_INFINITY; var invMaxZ = Float.NEGATIVE_INFINITY
            var maxEdgeStretch = 0f
            var worstStretchInfo = ""
            var t = 0
            while (t + 2 < body.indexCount) {
                val j0 = ib.get(t).toInt() and 0xFFFF
                val j1 = ib.get(t + 1).toInt() and 0xFFFF
                val j2 = ib.get(t + 2).toInt() and 0xFFFF
                t += 3
                val c0 = j0 * stride; val c1 = j1 * stride; val c2 = j2 * stride
                val mcx = (restVerts[c0] + restVerts[c1] + restVerts[c2]) / 3f
                val mcy = (restVerts[c0 + 1] + restVerts[c1 + 1] + restVerts[c2 + 1]) / 3f
                val mcz = (restVerts[c0 + 2] + restVerts[c1 + 2] + restVerts[c2 + 2]) / 3f
                if (mcy > 1.45f || mcy < -1.40f) continue

                val re1x = restVerts[c1] - restVerts[c0]; val re1y = restVerts[c1 + 1] - restVerts[c0 + 1]; val re1z = restVerts[c1 + 2] - restVerts[c0 + 2]
                val re2x = restVerts[c2] - restVerts[c0]; val re2y = restVerts[c2 + 1] - restVerts[c0 + 1]; val re2z = restVerts[c2 + 2] - restVerts[c0 + 2]
                val rnx = re1y * re2z - re1z * re2y; val rny = re1z * re2x - re1x * re2z; val rnz = re1x * re2y - re1y * re2x
                val rL = sqrt(rnx * rnx + rny * rny + rnz * rnz)

                val pe1x = posed[c1] - posed[c0]; val pe1y = posed[c1 + 1] - posed[c0 + 1]; val pe1z = posed[c1 + 2] - posed[c0 + 2]
                val pe2x = posed[c2] - posed[c0]; val pe2y = posed[c2 + 1] - posed[c0 + 1]; val pe2z = posed[c2 + 2] - posed[c0 + 2]
                val pnx = pe1y * pe2z - pe1z * pe2y; val pny = pe1z * pe2x - pe1x * pe2z; val pnz = pe1x * pe2y - pe1y * pe2x
                val pL = sqrt(pnx * pnx + pny * pny + pnz * pnz)

                if (rL > 1e-7f && pL > 1e-7f) {
                    val vnx = (posed[c0 + 3] + posed[c1 + 3] + posed[c2 + 3]) / 3f
                    val vny = (posed[c0 + 4] + posed[c1 + 4] + posed[c2 + 4]) / 3f
                    val vnz = (posed[c0 + 5] + posed[c1 + 5] + posed[c2 + 5]) / 3f
                    val vnDot = (pnx * vnx + pny * vny + pnz * vnz) / pL
                    if (abs(mcx) in 0.45f..1.35f && mcy in -1.25f..0.05f && mcz > 0.35f && vnDot < 0f) {
                        if (mcx < 0f) innerFoldL++ else innerFoldR++
                    }
                    if (abs(mcx) in 0.45f..2.20f && mcy in -1.25f..1.40f && !armSet.contains(j0) && vnDot < -0.05f) {
                        hipZoneInvert++
                        val amcx = abs(mcx)
                        if (amcx < invMinAx) invMinAx = amcx; if (amcx > invMaxAx) invMaxAx = amcx
                        if (mcy < invMinY) invMinY = mcy; if (mcy > invMaxY) invMaxY = mcy
                        if (mcz < invMinZ) invMinZ = mcz; if (mcz > invMaxZ) invMaxZ = mcz
                    }
                }
                if (mcy in -0.90f..1.40f && !armSet.contains(j0) && !armSet.contains(j1) && !armSet.contains(j2)) {
                    val edges = arrayOf(intArrayOf(c0, c1), intArrayOf(c1, c2), intArrayOf(c2, c0))
                    for (e in edges) {
                        val a = e[0]; val b = e[1]
                        val rLen = sqrt(
                            (restVerts[b] - restVerts[a]).let { it * it } +
                                (restVerts[b + 1] - restVerts[a + 1]).let { it * it } +
                                (restVerts[b + 2] - restVerts[a + 2]).let { it * it }
                        )
                        if (rLen < 0.015f) continue
                        val pLen = sqrt(
                            (posed[b] - posed[a]).let { it * it } +
                                (posed[b + 1] - posed[a + 1]).let { it * it } +
                                (posed[b + 2] - posed[a + 2]).let { it * it }
                        )
                        val ratio = pLen / rLen
                        if (ratio > maxEdgeStretch) {
                            maxEdgeStretch = ratio
                            worstStretchInfo = "at (${"%.2f".format(mcx)},${"%.2f".format(mcy)},${"%.2f".format(mcz)})"
                        }
                    }
                }
            }

            var worstMatPen = 0f
            for (i in 0 until body.vertexCount) {
                val b = i * stride
                val py = posed[b + 1]; val pz = posed[b + 2]
                if (py < -0.50f) {
                    val pen = BlossomBodyBuilder.mattressSurfaceZ(py) - pz
                    if (pen > worstMatPen) worstMatPen = pen
                }
            }
            val invBox = if (hipZoneInvert > 0) {
                " [ax=%.2f..%.2f y=%.2f..%.2f z=%.2f..%.2f]".format(invMinAx, invMaxAx, invMinY, invMaxY, invMinZ, invMaxZ)
            } else ""
            println("INVARIANT %-28s collarDrift=%.6f rimDrift=%.6f innerFold=(L:%d,R:%d) hipInvert=%d%s maxStretch=%.3f(%s) matPen=%.4f".format(
                label, maxCollarDrift, maxSeamRimDrift, innerFoldL, innerFoldR, hipZoneInvert, invBox, maxEdgeStretch, worstStretchInfo, worstMatPen
            ))
            return MeshMetrics(maxCollarDrift, maxSeamRimDrift, innerFoldL, innerFoldR, hipZoneInvert, maxEdgeStretch, worstStretchInfo, worstMatPen)
        }

        // Verify all poses with Beta ON & compare against Beta OFF
        val snapshotsOff = mutableMapOf<String, FloatArray>()
        val snapshotsOn = mutableMapOf<String, FloatArray>()
        for ((pName, basePose) in poseSpecs) {
            scene.update(basePose.copy(betaRealismUpperThighPivot = false), includeLithotomyBody = true)
            val posedOff = body.vertexData.copyOf()
            snapshotsOff[pName] = posedOff
            val offM = measureMesh("OFF_$pName", posedOff)

            scene.update(basePose.copy(betaRealismUpperThighPivot = true), includeLithotomyBody = true)
            val posedOn = body.vertexData.copyOf()
            snapshotsOn[pName] = posedOn
            val onM = measureMesh("ON_$pName", posedOn)

            if (onM.rimDrift > 1e-6f) failures += "ON_$pName: Seam D vulva rim drift must be 0, got ${onM.rimDrift}"
            if (onM.collarDrift > offM.collarDrift + 1e-5f) failures += "ON_$pName: collarDrift regressed vs OFF (${onM.collarDrift} > ${offM.collarDrift})"
            if (onM.innerFoldL != 0) failures += "ON_$pName: inner-thigh foldover L must be 0, got ${onM.innerFoldL}"
            if (onM.innerFoldR != 0) failures += "ON_$pName: inner-thigh foldover R must be 0, got ${onM.innerFoldR}"
            if (onM.hipZoneInvert > offM.hipZoneInvert) failures += "ON_$pName: hipZoneInvert regressed vs OFF (${onM.hipZoneInvert} > ${offM.hipZoneInvert})"
            if (onM.maxEdgeStretch >= 2.00f) failures += "ON_$pName: upper-hip edge stretch must stay smooth (< 2.00), got ${onM.maxEdgeStretch} (${onM.worstStretchInfo})"
            if (onM.worstMatPen >= 0.01f) failures += "ON_$pName: mattress penetration >= 0.01 (${onM.worstMatPen})"
        }

        // Print OFF vs ON probe motion against each mode's own rigid femur transform
        val solOutOffR = BlossomLegIkRig.solveLegPairIk(0f, 0.75f, 0f, 0f, useUpperThighPivot = false).right
        val solInOffR = BlossomLegIkRig.solveLegPairIk(0f, -0.30f, 0f, 0f, useUpperThighPivot = false).right
        val solSqOffR = BlossomLegIkRig.solveLegPairIk(-0.84f, -0.84f, -1.12f, -1.12f, useUpperThighPivot = false).right

        val solOutOnR = BlossomLegIkRig.solveLegPairIk(0f, 0.75f, 0f, 0f, useUpperThighPivot = true).right
        val solInOnR = BlossomLegIkRig.solveLegPairIk(0f, -0.30f, 0f, 0f, useUpperThighPivot = true).right
        val solSqOnR = BlossomLegIkRig.solveLegPairIk(-0.84f, -0.84f, -1.12f, -1.12f, useUpperThighPivot = true).right

        println("=== OFF (v44) vs ON (v46 Beta True Hip-Bone Pivot) PROBE MOTION ===")
        for ((name, idx) in probes) {
            val b = idx * stride
            val slot = vertToSlot[idx]
            val wOff = if (slot >= 0) cache.bodyIkHipW[slot] else 0f
            val wOn = if (slot >= 0) cache.bodyIkUpperThighHipW[slot] else 0f
            val rOutOff = rigidDispFor(idx, solOutOffR)
            val rInOff = rigidDispFor(idx, solInOffR)
            val rSqOff = rigidDispFor(idx, solSqOffR)
            val rOutOn = rigidDispFor(idx, solOutOnR)
            val rInOn = rigidDispFor(idx, solInOnR)
            val rSqOn = rigidDispFor(idx, solSqOnR)

            val offOut = actualDisp(snapshotsOff.getValue("OneLegOut(R+0.75)"), idx)
            val onOut = actualDisp(snapshotsOn.getValue("OneLegOut(R+0.75)"), idx)
            val offIn = actualDisp(snapshotsOff.getValue("OneLegIn(R-0.30)"), idx)
            val onIn = actualDisp(snapshotsOn.getValue("OneLegIn(R-0.30)"), idx)
            val offSq = actualDisp(snapshotsOff.getValue("FullSqueeze"), idx)
            val onSq = actualDisp(snapshotsOn.getValue("FullSqueeze"), idx)

            fun pct(d: Float, r: Float) = if (r > 1e-4f) d / r * 100f else 0f
            println(
                "COMPARE %-20s (%.2f,%.2f,%.2f) w=%.3f->%.3f | oneOut=%.0f%%->%.0f%% (dx=%.3f->%.3f) oneIn=%.0f%%->%.0f%% fullSq=%.0f%%->%.0f%%".format(
                    name, restVerts[b], restVerts[b + 1], restVerts[b + 2], wOff, wOn,
                    pct(offOut, rOutOff), pct(onOut, rOutOn),
                    snapshotsOff.getValue("OneLegOut(R+0.75)")[b] - restVerts[b],
                    snapshotsOn.getValue("OneLegOut(R+0.75)")[b] - restVerts[b],
                    pct(offIn, rInOff), pct(onIn, rInOn),
                    pct(offSq, rSqOff), pct(onSq, rSqOn)
                )
            )
        }

        // Outer silhouette continuity check (right side, excluding arms): confirms NO inward pinch above y=+0.26 and single-hip widening
        fun outerSilhouetteX(arr: FloatArray, yCenter: Float, halfBand: Float = 0.08f): Float {
            var maxX = Float.NEGATIVE_INFINITY
            for (i in 0 until body.vertexCount) {
                if (armSet.contains(i)) continue
                val b = i * stride
                val px = arr[b]; val py = arr[b + 1]
                if (px > 0.35f && abs(py - yCenter) <= halfBand && px > maxX) {
                    maxX = px
                }
            }
            return maxX
        }
        val offOutArr = snapshotsOff.getValue("OneLegOut(R+0.75)")
        val onOutArr = snapshotsOn.getValue("OneLegOut(R+0.75)")
        val onWideArr = snapshotsOn.getValue("WideSpread")
        println("=== OUTER SILHOUETTE PROFILE (Right hip->thigh, excluding arms) ===")
        var prevDeltaOut = 0f
        var maxPinchOnOut = 0f
        var maxPinchOnWide = 0f
        var yBand = 1.35f
        while (yBand >= -1.50f - 1e-4f) {
            val rx = outerSilhouetteX(restVerts, yBand)
            val ox = outerSilhouetteX(offOutArr, yBand)
            val nx = outerSilhouetteX(onOutArr, yBand)
            val wx = outerSilhouetteX(onWideArr, yBand)
            val dOff = ox - rx
            val dOn = nx - rx
            val dWide = wx - rx
            println(
                "SILHOUETTE y=%+.2f restX=%.3f | offOutX=%.3f(%+.3f) | onOutX=%.3f(%+.3f) | onWideX=%.3f(%+.3f)".format(
                    yBand, rx, ox, dOff, nx, dOn, wx, dWide
                )
            )
            if (yBand <= 0.75f + 1e-4f) {
                if (-dOn > maxPinchOnOut) maxPinchOnOut = -dOn
                if (-dWide > maxPinchOnWide) maxPinchOnWide = -dWide
            }
            if (yBand <= 0.90f && yBand >= -0.90f) {
                if (dOn < prevDeltaOut - 0.025f) {
                    failures += "Outer silhouette non-monotonic step at y=${"%.2f".format(yBand)} (dOn=$dOn < prev=$prevDeltaOut)"
                }
            }
            prevDeltaOut = dOn
            yBand -= 0.15f
        }
        if (maxPinchOnOut > 0.015f) failures += "ON OneLegOut pinched outer hip inward below y=+0.75 (maxPinch=$maxPinchOnOut)"
        if (maxPinchOnWide > 0.015f) failures += "ON WideSpread pinched outer hip inward below y=+0.75 (maxPinch=$maxPinchOnWide)"

        // Resting wrist/hand clearance check at WideSpread(+0.94): outer thigh must not clip into resting arm/wrist/hand
        var minThighToArmDist = Float.POSITIVE_INFINITY
        var worstPairInfo = ""
        val rightArmVerts = armSet.filter { i ->
            val b = i * stride
            restVerts[b] > 1.50f && restVerts[b + 1] in -0.80f..0.85f
        }
        for (i in 0 until body.vertexCount) {
            if (armSet.contains(i)) continue
            val b = i * stride
            val px = onWideArr[b]; val py = onWideArr[b + 1]; val pz = onWideArr[b + 2]
            if (px < 1.35f || py !in -0.80f..0.85f) continue
            for (ai in rightArmVerts) {
                val ab = ai * stride
                val dx = px - onWideArr[ab]
                val dy = py - onWideArr[ab + 1]
                val dz = pz - onWideArr[ab + 2]
                val d = sqrt(dx * dx + dy * dy + dz * dz)
                if (d < minThighToArmDist) {
                    minThighToArmDist = d
                    worstPairInfo = "thigh(%.2f,%.2f,%.2f)-arm(%.2f,%.2f,%.2f)".format(
                        px, py, pz, onWideArr[ab], onWideArr[ab + 1], onWideArr[ab + 2]
                    )
                }
            }
        }
        println("ARM_CLEARANCE_WIDE minDist=%.4f (%s)".format(minThighToArmDist, worstPairInfo))
        if (minThighToArmDist < 0.02f) {
            failures += "ON WideSpread outer thigh clipped resting arm/hand (minDist=$minThighToArmDist, $worstPairInfo)"
        }

        // Verify resting opposite leg stays stationary during one-leg drag
        for ((pName, restingSign) in listOf("OneLegOut(R+0.75)" to -1f, "OneLegIn(R-0.30)" to -1f, "OneLegOutLeft(L+0.75)" to +1f)) {
            val posedOff = snapshotsOff.getValue(pName)
            val posedOn = snapshotsOn.getValue(pName)
            var maxRestOff = 0f
            var maxRestOn = 0f
            for (k in cache.bodyVertIndices.indices) {
                if (cache.bodySides[k] * restingSign > 0f) {
                    val dOff = actualDisp(posedOff, cache.bodyVertIndices[k])
                    val dOn = actualDisp(posedOn, cache.bodyVertIndices[k])
                    if (dOff > maxRestOff) maxRestOff = dOff
                    if (dOn > maxRestOn) maxRestOn = dOn
                }
            }
            println("REST_LEG %-24s maxRestOff=%.5f maxRestOn=%.5f".format(pName, maxRestOff, maxRestOn))
            if (maxRestOn > maxRestOff + 0.002f || maxRestOn > 0.02f) {
                failures += "$pName ON: resting opposite leg drifted too much (on=$maxRestOn, off=$maxRestOff)"
            }
        }
        assertTrue("Mesh invariants failed:\n${failures.joinToString("\n")}", failures.isEmpty())

        // Quantitative assertions proving leg movement now starts right along the green hip-bone / inguinal line
        val w0On = if (vertToSlot[idx0Above] >= 0) cache.bodyIkUpperThighHipW[vertToSlot[idx0Above]] else 0f
        val w1AOn = cache.bodyIkUpperThighHipW[vertToSlot[idx1A]]
        val w1MOn = cache.bodyIkUpperThighHipW[vertToSlot[idx1M]]
        val w1BOn = cache.bodyIkUpperThighHipW[vertToSlot[idx1B]]
        val w1COn = cache.bodyIkUpperThighHipW[vertToSlot[idx1C]]
        val w2AOn = cache.bodyIkUpperThighHipW[vertToSlot[idx2A]]
        assertTrue("0_AboveGreenIliac (pelvis above hip-bone) must stay calm (<= 0.25), got $w0On", w0On <= 0.25f)
        assertTrue("1A_OuterBelowGreen (outer hip just below green hip-bone) must follow strongly (>= 0.65), got $w1AOn", w1AOn >= 0.65f)
        assertTrue("1M_AntMidHip (anterior front upper thigh between green & red ovals) must follow strongly (>= 0.50), got $w1MOn", w1MOn >= 0.50f)
        assertTrue("1B_UpperOuterGroin (beside upper vulva) must follow femur strongly (>= 0.85), got $w1BOn", w1BOn >= 0.85f)
        assertTrue("Weight must ramp monotonically from above iliac down the outer thigh (0 < 1A <= 1B <= 1C <= 2A): $w0On, $w1AOn, $w1BOn, $w1COn, $w2AOn",
            w0On < w1AOn && w1AOn <= w1BOn + 1e-4f && w1BOn <= w1COn + 1e-4f && w1COn <= w2AOn + 1e-4f)

        val on1MOutPct = actualDisp(snapshotsOn.getValue("OneLegOut(R+0.75)"), idx1M) / rigidDispFor(idx1M, solOutOnR)
        val on1BOutPct = actualDisp(snapshotsOn.getValue("OneLegOut(R+0.75)"), idx1B) / rigidDispFor(idx1B, solOutOnR)
        val on1BInPct = actualDisp(snapshotsOn.getValue("OneLegIn(R-0.30)"), idx1B) / rigidDispFor(idx1B, solInOnR)
        val on1BSqPct = actualDisp(snapshotsOn.getValue("FullSqueeze"), idx1B) / rigidDispFor(idx1B, solSqOnR)
        assertTrue("1M_AntMidHip must follow >= 50% of rigid femur on one-leg outward drag, got ${on1MOutPct * 100f}%", on1MOutPct >= 0.50f)
        assertTrue("1B_UpperOuterGroin must follow >= 85% of rigid femur on one-leg outward drag, got ${on1BOutPct * 100f}%", on1BOutPct >= 0.85f)
        assertTrue("1B_UpperOuterGroin must follow >= 85% of rigid femur on one-leg inward drag, got ${on1BInPct * 100f}%", on1BInPct >= 0.85f)
        assertTrue("1B_UpperOuterGroin must follow >= 85% of rigid femur on full squeeze, got ${on1BSqPct * 100f}%", on1BSqPct >= 0.85f)
        assertEquals("3_SeamD_Collar must stay 100% pinned at full squeeze", 0f, actualDisp(snapshotsOn.getValue("FullSqueeze"), idx3Seam), 1e-5f)
    }

    @Test
    fun v47BetaFullFrontThighToggleMobilityAndDeepSqueezeMaskClearance() {
        // 1. Toggle defaults ON in v53.0 UI session, resets cleanly, is independent from v46 betaRealismUpperThighPivot, and reverts bit-identically
        val session = BlossomViewportSessionState()
        assertTrue("Full front-thigh hip mobility must default ON in v53.0", session.betaRealismFullFrontThigh)
        assertFalse("Enabling v47 toggle must not auto-toggle v46 toggle", session.betaRealismUpperThighPivot)
        session.disableAllBetaToggles()
        assertFalse("disableAllBetaToggles must turn betaRealismFullFrontThigh OFF", session.betaRealismFullFrontThigh)
        assertFalse("VulvaDeformationState default must keep betaRealismFullFrontThigh OFF", VulvaDeformationState().betaRealismFullFrontThigh)

        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val body = scene.blossomBodyMesh
        val cache = scene.blossomLegSkinCache
        val armSet = scene.blossomArmSkinCache.bodyVertIndices.toHashSet()
        val bindVerts = body.vertexData.copyOf()

        val restState = VulvaDeformationState(betaRealismHipThighSwing = true)
        scene.update(restState, includeLithotomyBody = true)
        val restVerts = body.vertexData.copyOf()

        // Bit-identical revert when toggling ON -> OFF (both body mesh AND vulva patch mesh!)
        val poseOff = VulvaDeformationState(
            leftLegSpread = -0.88f,
            rightLegSpread = -0.88f,
            leftKneeShift = -1.08f,
            rightKneeShift = -1.08f,
            betaRealismHipThighSwing = true,
            betaRealismFullFrontThigh = false
        )
        scene.update(poseOff, includeLithotomyBody = true)
        val offCopy = body.vertexData.copyOf()
        val offPatchCopy = scene.blossomVulvaPatchMesh.vertexData.copyOf()
        scene.update(poseOff.copy(betaRealismFullFrontThigh = true), includeLithotomyBody = true)
        val onDeepCopy = body.vertexData.copyOf()
        scene.update(poseOff, includeLithotomyBody = true)
        var maxRevertDiff = 0f
        for (i in offCopy.indices) {
            val d = abs(body.vertexData[i] - offCopy[i])
            if (d > maxRevertDiff) maxRevertDiff = d
        }
        var maxPatchRevertDiff = 0f
        for (i in offPatchCopy.indices) {
            val d = abs(scene.blossomVulvaPatchMesh.vertexData[i] - offPatchCopy[i])
            if (d > maxPatchRevertDiff) maxPatchRevertDiff = d
        }
        assertEquals("Reverting betaRealismFullFrontThigh to OFF must be bit-identical on body", 0f, maxRevertDiff, 0f)
        assertEquals("Reverting betaRealismFullFrontThigh to OFF must be bit-identical on vulva patch", 0f, maxPatchRevertDiff, 0f)

        fun nearestBodyVertex(tx: Float, ty: Float, tz: Float, minNz: Float = -1.0f): Int {
            var best = -1
            var bestD2 = Float.POSITIVE_INFINITY
            for (i in 0 until body.vertexCount) {
                if (armSet.contains(i)) continue
                val b = i * stride
                if (restVerts[b + 5] < minNz) continue
                val dx = restVerts[b] - tx
                val dy = restVerts[b + 1] - ty
                val dz = restVerts[b + 2] - tz
                val d2 = dx * dx + dy * dy + dz * dz
                if (d2 < bestD2) {
                    bestD2 = d2
                    best = i
                }
            }
            return best
        }

        val vertToSlot = IntArray(body.vertexCount) { -1 }
        for (k in cache.bodyVertIndices.indices) vertToSlot[cache.bodyVertIndices[k]] = k

        // 2. Compare front-upper-thigh & inner-upper-thigh mobility: v48 Full Front Thigh vs v46 Upper Thigh Pivot vs OFF
        val idxMedialFront = nearestBodyVertex(0.95f, 0.30f, 0.72f, minNz = 0.25f)
        val idxMidFront = nearestBodyVertex(1.25f, 0.35f, 0.72f, minNz = 0.20f)
        val idxUpperFront = nearestBodyVertex(1.15f, 0.58f, 0.65f, minNz = 0.20f)
        val idxInnerWhiteCircled = nearestBodyVertex(0.85f, -0.55f, 0.55f, minNz = 0.15f)
        val idxLowerInnerWhiteCircled = nearestBodyVertex(0.82f, -0.95f, 0.45f, minNz = 0.10f)

        val w46Medial = cache.bodyIkUpperThighHipW[vertToSlot[idxMedialFront]]
        val w48Medial = cache.bodyIkFullFrontThighHipW[vertToSlot[idxMedialFront]]
        val w46Mid = cache.bodyIkUpperThighHipW[vertToSlot[idxMidFront]]
        val w48Mid = cache.bodyIkFullFrontThighHipW[vertToSlot[idxMidFront]]
        val w46Upper = cache.bodyIkUpperThighHipW[vertToSlot[idxUpperFront]]
        val w48Upper = cache.bodyIkFullFrontThighHipW[vertToSlot[idxUpperFront]]
        val w48Inner = cache.bodyIkFullFrontThighHipW[vertToSlot[idxInnerWhiteCircled]]
        val w48LowerInner = cache.bodyIkFullFrontThighHipW[vertToSlot[idxLowerInnerWhiteCircled]]

        val oneOutV46 = VulvaDeformationState(leftLegSpread = 0f, rightLegSpread = 0.75f, betaRealismHipThighSwing = true, betaRealismUpperThighPivot = true)
        val oneOutV48 = VulvaDeformationState(leftLegSpread = 0f, rightLegSpread = 0.75f, betaRealismHipThighSwing = true, betaRealismFullFrontThigh = true)
        scene.update(oneOutV46, includeLithotomyBody = true)
        val arrOutV46 = body.vertexData.copyOf()
        scene.update(oneOutV48, includeLithotomyBody = true)
        val arrOutV48 = body.vertexData.copyOf()

        val solOutR = BlossomLegIkRig.solveLegPairIk(0f, 0.75f, 0f, 0f, useUpperThighPivot = false, useFullFrontThigh = true).right
        val tmp6 = FloatArray(6)
        fun rigidDisp(idx: Int, sol: BlossomLegIkRig.SideLegIkSolution): Float {
            val b = idx * stride
            BlossomArmIkRig.transformPointAndNormalBetweenFrames(sol.restFemur, sol.poseFemur, restVerts[b], restVerts[b + 1], restVerts[b + 2], 0f, 0f, 1f, tmp6)
            val dx = tmp6[0] - restVerts[b]; val dy = tmp6[1] - restVerts[b + 1]; val dz = tmp6[2] - restVerts[b + 2]
            return sqrt(dx * dx + dy * dy + dz * dz)
        }
        fun disp(arr: FloatArray, idx: Int): Float {
            val b = idx * stride
            val dx = arr[b] - restVerts[b]; val dy = arr[b + 1] - restVerts[b + 1]; val dz = arr[b + 2] - restVerts[b + 2]
            return sqrt(dx * dx + dy * dy + dz * dz)
        }

        val pctMed46 = disp(arrOutV46, idxMedialFront) / rigidDisp(idxMedialFront, solOutR)
        val pctMed48 = disp(arrOutV48, idxMedialFront) / rigidDisp(idxMedialFront, solOutR)
        val pctMid46 = disp(arrOutV46, idxMidFront) / rigidDisp(idxMidFront, solOutR)
        val pctMid48 = disp(arrOutV48, idxMidFront) / rigidDisp(idxMidFront, solOutR)
        val pctUpp48 = disp(arrOutV48, idxUpperFront) / rigidDisp(idxUpperFront, solOutR)
        val pctInner48 = disp(arrOutV48, idxInnerWhiteCircled) / rigidDisp(idxInnerWhiteCircled, solOutR)
        val pctLowerInner48 = disp(arrOutV48, idxLowerInnerWhiteCircled) / rigidDisp(idxLowerInnerWhiteCircled, solOutR)

        println(
            "V48_FRONT_WEDGE medial(0.95,0.30): w=%.3f->%.3f disp=%.0f%%->%.0f%% | mid(1.25,0.35): w=%.3f->%.3f disp=%.0f%%->%.0f%% | upper(1.15,0.58): w=%.3f->%.3f disp=%.0f%% | innerWhite(%.2f,%.2f,%.2f): w=%.3f disp=%.0f%% | lowInner(%.2f,%.2f,%.2f): w=%.3f disp=%.0f%%".format(
                w46Medial, w48Medial, pctMed46 * 100f, pctMed48 * 100f,
                w46Mid, w48Mid, pctMid46 * 100f, pctMid48 * 100f,
                w46Upper, w48Upper, pctUpp48 * 100f,
                restVerts[idxInnerWhiteCircled * stride], restVerts[idxInnerWhiteCircled * stride + 1], restVerts[idxInnerWhiteCircled * stride + 2],
                w48Inner, pctInner48 * 100f,
                restVerts[idxLowerInnerWhiteCircled * stride], restVerts[idxLowerInnerWhiteCircled * stride + 1], restVerts[idxLowerInnerWhiteCircled * stride + 2],
                w48LowerInner, pctLowerInner48 * 100f
            )
        )

        assertTrue("v48 medial front wedge must follow hip freely (got ${pctMed48 * 100f}%)", pctMed48 >= 0.65f)
        assertTrue("v48 mid front wedge must follow femur >= 80% (got ${pctMid48 * 100f}%)", pctMid48 >= 0.80f)
        assertTrue("v48 upper front wedge below iliac must follow femur >= 55% (got ${pctUpp48 * 100f}%)", pctUpp48 >= 0.55f)
        assertTrue("v48 groin-edge inner upper thigh (x~0.68,y=-0.55) must follow femur >= 55% (got ${pctInner48 * 100f}%)", pctInner48 >= 0.55f)
        assertTrue("v48 lower-inner upper thigh (x~0.71,y=-0.95) must follow femur >= 65% (got ${pctLowerInner48 * 100f}%)", pctLowerInner48 >= 0.65f)

        // 3. Deep manual squeeze (-0.88 leg spread, -1.08 knee shift) with v48 ON:
        //    Verify per-slice upper-inner thigh closing, straight sleek outer silhouette, zero midline crossings,
        //    zero inner-thigh & vulva-patch foldovers, zero core vulva/perineum/anus drift, lockstep Seam D continuity,
        //    zero vulva-patch mask clipping, and natural anus occlusion in Full Body view.
        val deepState = poseOff.copy(betaRealismFullFrontThigh = true)
        scene.update(deepState, includeLithotomyBody = true)
        val deepBody = body.vertexData
        val deepPatch = scene.blossomVulvaPatchMesh.vertexData

        // 3a. Per-Y-slice silhouette diagnostic comparing OFF vs v48 ON in deep closed squeeze
        val sliceYs = floatArrayOf(0.30f, 0.00f, -0.35f, -0.65f, -0.95f, -1.30f, -1.80f, -2.40f)
        val sliceInnerOff = FloatArray(sliceYs.size) { Float.POSITIVE_INFINITY }
        val sliceInnerOn = FloatArray(sliceYs.size) { Float.POSITIVE_INFINITY }
        val sliceOuterOff = FloatArray(sliceYs.size) { 0f }
        val sliceOuterOn = FloatArray(sliceYs.size) { 0f }
        for (k in cache.bodyVertIndices.indices) {
            val vi = cache.bodyVertIndices[k]
            if (armSet.contains(vi)) continue
            val b = vi * stride
            val bx = bindVerts[b]
            val by = bindVerts[b + 1]
            // Exclude vertices inside the Seam D cutout hole (those are discarded by the fragment shader)
            val holeR = sqrt(
                (bx / (BlossomSdfBodyBuilder.PATCH_RX * 0.94f)).let { it * it } +
                    ((by - BlossomSdfBodyBuilder.PATCH_CENTER_Y) / (BlossomSdfBodyBuilder.PATCH_RY * 0.94f)).let { it * it }
            )
            if (holeR < 1.0f && bindVerts[b + 2] > -0.25f) continue
            val axOff = abs(offCopy[b]); val pyOff = offCopy[b + 1]
            val axOn = abs(deepBody[b]); val pyOn = deepBody[b + 1]
            for (si in sliceYs.indices) {
                val sy = sliceYs[si]
                if (abs(pyOff - sy) <= 0.10f && offCopy[b + 2] > -0.35f) {
                    if (axOff < sliceInnerOff[si]) sliceInnerOff[si] = axOff
                    if (axOff > sliceOuterOff[si]) sliceOuterOff[si] = axOff
                }
                if (abs(pyOn - sy) <= 0.10f && deepBody[b + 2] > -0.35f) {
                    if (axOn < sliceInnerOn[si]) sliceInnerOn[si] = axOn
                    if (axOn > sliceOuterOn[si]) sliceOuterOn[si] = axOn
                }
            }
        }
        val sliceReport = buildString {
            append("V48_CLOSED_SLICES ")
            for (si in sliceYs.indices) {
                append("y=%.2f[in:%.2f->%.2f out:%.2f->%.2f] ".format(
                    sliceYs[si], sliceInnerOff[si], sliceInnerOn[si], sliceOuterOff[si], sliceOuterOn[si]
                ))
            }
        }
        println(sliceReport)

        // 3b. Verify core anatomical structures (labia majora/minora, clitoral hood, vestibule, mons, perineum, anus)
        //     on blossomVulvaPatchMesh have ZERO drift, AND outer Seam D perimeter moves in lockstep with body mesh!
        var maxCoreVulvaDrift = 0f
        var maxSeamDGap = 0f
        var worstSeamInfo = ""
        val pVerts = scene.blossomVulvaPatchMesh.vertexCount
        for (pi in 0 until pVerts) {
            val pb = pi * stride
            val rx = offPatchCopy[pb]
            val ry = offPatchCopy[pb + 1]
            val rz = offPatchCopy[pb + 2]
            val px = deepPatch[pb]
            val py = deepPatch[pb + 1]
            val pz = deepPatch[pb + 2]
            val dx = px - rx; val dy = py - ry; val dz = pz - rz
            val d = sqrt(dx * dx + dy * dy + dz * dz)

            // True anatomical vulva/mons/perineum/anus footprint (strictly inside groin crease)
            val isAnatomicalCore = when {
                ry >= 0.42f -> abs(rx) <= 0.46f // mons pubis / pubic hair
                ry >= -0.40f -> abs(rx) <= 0.34f // labia majora, minora, clitoral hood, vestibule
                ry >= -0.82f -> abs(rx) <= 0.20f // perineal body & recessed anus
                else -> false
            }
            if (isAnatomicalCore && d > maxCoreVulvaDrift) {
                maxCoreVulvaDrift = d
            }

            // Seam D outer perimeter lockstep check (ovalR in 0.96..1.02)
            val ovalR = sqrt(
                (rx / BlossomSdfBodyBuilder.PATCH_RX).let { it * it } +
                    ((ry - BlossomSdfBodyBuilder.PATCH_CENTER_Y) / BlossomSdfBodyBuilder.PATCH_RY).let { it * it }
            )
            if (ovalR >= 0.96f) {
                // Find nearest rest body vertex to this Seam D rim point and compare posed positions
                val nb = nearestBodyVertex(rx, ry, rz)
                if (nb >= 0) {
                    val bb = nb * stride
                    val restGap = sqrt(
                        (restVerts[bb] - rx).let { it * it } +
                            (restVerts[bb + 1] - ry).let { it * it } +
                            (restVerts[bb + 2] - rz).let { it * it }
                    )
                    val posedGap = sqrt(
                        (deepBody[bb] - px).let { it * it } +
                            (deepBody[bb + 1] - py).let { it * it } +
                            (deepBody[bb + 2] - pz).let { it * it }
                    )
                    val seamDelta = abs(posedGap - restGap)
                    if (seamDelta > maxSeamDGap) {
                        maxSeamDGap = seamDelta
                        worstSeamInfo = "patch(%.2f,%.2f,%.2f) restGap=%.4f posedGap=%.4f".format(rx, ry, rz, restGap, posedGap)
                    }
                }
            }
        }

        // 3c. Check vulva patch triangle foldovers (entire patch mesh!)
        val pib = scene.blossomVulvaPatchMesh.indexBuffer
        pib.position(0)
        var patchFoldCount = 0
        var pfMinAx = Float.POSITIVE_INFINITY; var pfMaxAx = Float.NEGATIVE_INFINITY
        var pfMinY = Float.POSITIVE_INFINITY; var pfMaxY = Float.NEGATIVE_INFINITY
        var pfMinZ = Float.POSITIVE_INFINITY; var pfMaxZ = Float.NEGATIVE_INFINITY
        var pt = 0
        while (pt + 2 < scene.blossomVulvaPatchMesh.indexCount) {
            val j0 = pib.get(pt).toInt() and 0xFFFF
            val j1 = pib.get(pt + 1).toInt() and 0xFFFF
            val j2 = pib.get(pt + 2).toInt() and 0xFFFF
            pt += 3
            val c0 = j0 * stride; val c1 = j1 * stride; val c2 = j2 * stride
            val re1x = offPatchCopy[c1] - offPatchCopy[c0]; val re1y = offPatchCopy[c1 + 1] - offPatchCopy[c0 + 1]; val re1z = offPatchCopy[c1 + 2] - offPatchCopy[c0 + 2]
            val re2x = offPatchCopy[c2] - offPatchCopy[c0]; val re2y = offPatchCopy[c2 + 1] - offPatchCopy[c0 + 1]; val re2z = offPatchCopy[c2 + 2] - offPatchCopy[c0 + 2]
            val rnx = re1y * re2z - re1z * re2y; val rny = re1z * re2x - re1x * re2z; val rnz = re1x * re2y - re1y * re2x
            val rL = sqrt(rnx * rnx + rny * rny + rnz * rnz)
            val pe1x = deepPatch[c1] - deepPatch[c0]; val pe1y = deepPatch[c1 + 1] - deepPatch[c0 + 1]; val pe1z = deepPatch[c1 + 2] - deepPatch[c0 + 2]
            val pe2x = deepPatch[c2] - deepPatch[c0]; val pe2y = deepPatch[c2 + 1] - deepPatch[c0 + 1]; val pe2z = deepPatch[c2 + 2] - deepPatch[c0 + 2]
            val pnx = pe1y * pe2z - pe1z * pe2y; val pny = pe1z * pe2x - pe1x * pe2z; val pnz = pe1x * pe2y - pe1y * pe2x
            val pL = sqrt(pnx * pnx + pny * pny + pnz * pnz)
            if (rL > 1e-7f && pL > 1e-7f && (rnx * pnx + rny * pny + rnz * pnz) / (rL * pL) < 0f) {
                patchFoldCount++
                val amx = abs((offPatchCopy[c0] + offPatchCopy[c1] + offPatchCopy[c2]) / 3f)
                val my = (offPatchCopy[c0 + 1] + offPatchCopy[c1 + 1] + offPatchCopy[c2 + 1]) / 3f
                val mz = (offPatchCopy[c0 + 2] + offPatchCopy[c1 + 2] + offPatchCopy[c2 + 2]) / 3f
                if (amx < pfMinAx) pfMinAx = amx; if (amx > pfMaxAx) pfMaxAx = amx
                if (my < pfMinY) pfMinY = my; if (my > pfMaxY) pfMaxY = my
                if (mz < pfMinZ) pfMinZ = mz; if (mz > pfMaxZ) pfMaxZ = mz
            }
        }
        if (patchFoldCount > 0) {
            println("V48_PATCH_FOLD_BOX count=%d ax=%.2f..%.2f y=%.2f..%.2f z=%.2f..%.2f".format(
                patchFoldCount, pfMinAx, pfMaxAx, pfMinY, pfMaxY, pfMinZ, pfMaxZ
            ))
        }

        var maxLeftX = Float.NEGATIVE_INFINITY
        var minRightX = Float.POSITIVE_INFINITY
        var leftCrossCount = 0
        var rightCrossCount = 0
        var maxPatchPenetration = 0f
        var worstPatchInfo = ""
        var minThighZInAnusBand = Float.POSITIVE_INFINITY
        var maxThighZInAnusBand = Float.NEGATIVE_INFINITY
        var anusBandThighMinAbsX = Float.POSITIVE_INFINITY

        for (k in cache.bodyVertIndices.indices) {
            val vi = cache.bodyVertIndices[k]
            val b = vi * stride
            val px = deepBody[b]; val py = deepBody[b + 1]; val pz = deepBody[b + 2]
            val side = cache.bodySides[k]
            val wFull = cache.bodyIkFullFrontThighHipW[k]

            // Midline crossing & upper-thigh touch check for moving thigh mesh (y in -2.6..-0.05)
            if (wFull > 0.25f && py in -2.60f..-0.05f) {
                if (side < 0f) {
                    if (px > maxLeftX) maxLeftX = px
                    if (px > 0.010f) leftCrossCount++
                } else {
                    if (px < minRightX) minRightX = px
                    if (px < -0.010f) rightCrossCount++
                }
            }

            // Check vulva-patch mask clearance: any thigh vertex that swings into the core vulva/labia footprint
            // must NOT sink behind/through the anterior vulva patch surface (glides cleanly anterior +Z or clears laterally).
            if (wFull > 0.20f) {
                val coreOval = sqrt(
                    (px / 0.40f).let { it * it } +
                        ((py - 0.04f) / 0.62f).let { it * it }
                )
                if (coreOval < 1.0f && pz > -0.15f) {
                    val patchSurfZ = scene.sampleBodySurfaceZForTest(px, py, deepState, includeLithotomy = true)
                    if (deepBody[b + 5] > 0.15f && pz < patchSurfZ - 0.01f && pz > patchSurfZ - 0.35f) {
                        val pen = patchSurfZ - pz
                        if (pen > maxPatchPenetration) {
                            maxPatchPenetration = pen
                            worstPatchInfo = "thigh(%.2f,%.2f,%.2f) vs patchZ=%.2f".format(px, py, pz, patchSurfZ)
                        }
                    }
                }
            }

            // Recessed anus region (x ~ 0, y ~ -0.78, z ~ -0.35): check thigh coverage in front of anus
            if (wFull > 0.35f && py in -1.15f..-0.55f && abs(px) < 0.30f) {
                if (pz < minThighZInAnusBand) minThighZInAnusBand = pz
                if (pz > maxThighZInAnusBand) maxThighZInAnusBand = pz
                if (abs(px) < anusBandThighMinAbsX) anusBandThighMinAbsX = abs(px)
            }
        }

        // Check inner-thigh triangle foldovers and upper-hip stretch in deep squeeze
        val ib = body.indexBuffer
        ib.position(0)
        var innerFoldL = 0
        var innerFoldR = 0
        var foldMinAx = Float.POSITIVE_INFINITY; var foldMaxAx = Float.NEGATIVE_INFINITY
        var foldMinY = Float.POSITIVE_INFINITY; var foldMaxY = Float.NEGATIVE_INFINITY
        var foldMinZ = Float.POSITIVE_INFINITY; var foldMaxZ = Float.NEGATIVE_INFINITY
        var maxStretch = 0f
        var t = 0
        while (t + 2 < body.indexCount) {
            val j0 = ib.get(t).toInt() and 0xFFFF
            val j1 = ib.get(t + 1).toInt() and 0xFFFF
            val j2 = ib.get(t + 2).toInt() and 0xFFFF
            t += 3
            val c0 = j0 * stride; val c1 = j1 * stride; val c2 = j2 * stride
            val mcx = (restVerts[c0] + restVerts[c1] + restVerts[c2]) / 3f
            val mcy = (restVerts[c0 + 1] + restVerts[c1 + 1] + restVerts[c2 + 1]) / 3f
            val mcz = (restVerts[c0 + 2] + restVerts[c1 + 2] + restVerts[c2 + 2]) / 3f
            if (mcy > 1.45f || mcy < -1.40f) continue
            // Skip triangles strictly inside the discarded Seam D hole
            val holeR = sqrt(
                (mcx / (BlossomSdfBodyBuilder.PATCH_RX * 0.92f)).let { it * it } +
                    ((mcy - BlossomSdfBodyBuilder.PATCH_CENTER_Y) / (BlossomSdfBodyBuilder.PATCH_RY * 0.92f)).let { it * it }
            )
            if (holeR < 1.0f && mcz > -0.25f) continue

            val pe1x = deepBody[c1] - deepBody[c0]; val pe1y = deepBody[c1 + 1] - deepBody[c0 + 1]; val pe1z = deepBody[c1 + 2] - deepBody[c0 + 2]
            val pe2x = deepBody[c2] - deepBody[c0]; val pe2y = deepBody[c2 + 1] - deepBody[c0 + 1]; val pe2z = deepBody[c2 + 2] - deepBody[c0 + 2]
            val pnx = pe1y * pe2z - pe1z * pe2y; val pny = pe1z * pe2x - pe1x * pe2z; val pnz = pe1x * pe2y - pe1y * pe2x
            val pL = sqrt(pnx * pnx + pny * pny + pnz * pnz)
            if (pL > 1e-7f && abs(mcx) in 0.25f..1.65f && mcy in -1.35f..0.45f && mcz > 0.20f) {
                val vnx = (deepBody[c0 + 3] + deepBody[c1 + 3] + deepBody[c2 + 3]) / 3f
                val vny = (deepBody[c0 + 4] + deepBody[c1 + 4] + deepBody[c2 + 4]) / 3f
                val vnz = (deepBody[c0 + 5] + deepBody[c1 + 5] + deepBody[c2 + 5]) / 3f
                if ((pnx * vnx + pny * vny + pnz * vnz) / pL < 0f) {
                    if (mcx < 0f) innerFoldL++ else innerFoldR++
                    val amcx = abs(mcx)
                    if (amcx < foldMinAx) foldMinAx = amcx; if (amcx > foldMaxAx) foldMaxAx = amcx
                    if (mcy < foldMinY) foldMinY = mcy; if (mcy > foldMaxY) foldMaxY = mcy
                    if (mcz < foldMinZ) foldMinZ = mcz; if (mcz > foldMaxZ) foldMaxZ = mcz
                }
            }
            if (mcy in -0.90f..1.40f && !armSet.contains(j0) && !armSet.contains(j1) && !armSet.contains(j2)) {
                val edges = arrayOf(intArrayOf(c0, c1), intArrayOf(c1, c2), intArrayOf(c2, c0))
                for (e in edges) {
                    val a = e[0]; val b = e[1]
                    val rLen = sqrt((restVerts[b] - restVerts[a]).let { it * it } + (restVerts[b + 1] - restVerts[a + 1]).let { it * it } + (restVerts[b + 2] - restVerts[a + 2]).let { it * it })
                    if (rLen < 0.015f) continue
                    val pLen = sqrt((deepBody[b] - deepBody[a]).let { it * it } + (deepBody[b + 1] - deepBody[a + 1]).let { it * it } + (deepBody[b + 2] - deepBody[a + 2]).let { it * it })
                    val ratio = pLen / rLen
                    if (ratio > maxStretch) maxStretch = ratio
                }
            }
        }

        val wideFrontCam = VulvaCamera3D(yawDeg = 0f, pitchDeg = 13f, zoom = 0.140f, targetY = 1.05f, targetZ = -0.62f)
        val anusWorldY = -0.86f
        val anusWorldZ = scene.sampleBodySurfaceZForTest(0f, anusWorldY, deepState, includeLithotomy = true)
        val (anusScreenX, anusScreenY) = projectFrontScreen(0f, anusWorldY, anusWorldZ, wideFrontCam)
        fun measureAnusScreenDist(verts: FloatArray): Pair<Float, Float> {
            var minDist = Float.POSITIVE_INFINITY
            var frontZ = Float.NEGATIVE_INFINITY
            for (k in cache.bodyVertIndices.indices) {
                if (cache.bodyIkFullFrontThighHipW[k] <= 0.35f) continue
                val b = cache.bodyVertIndices[k] * stride
                val px = verts[b]; val py = verts[b + 1]; val pz = verts[b + 2]
                if (pz <= anusWorldZ + 0.15f) continue
                val (sx, sy) = projectFrontScreen(px, py, pz, wideFrontCam)
                val dx = sx - anusScreenX
                val dy = sy - anusScreenY
                val sd = sqrt(dx * dx + dy * dy)
                if (sd < minDist) {
                    minDist = sd
                }
                if (sd < 0.06f && pz > frontZ) {
                    frontZ = pz
                }
            }
            return minDist to frontZ
        }
        val (restAnusScreenDist, _) = measureAnusScreenDist(restVerts)
        val (minAnusScreenDist, occluderFrontZ) = measureAnusScreenDist(deepBody)

        val midlineGap = minRightX - maxLeftX
        val foldBox = if (innerFoldL + innerFoldR > 0) " [ax=%.2f..%.2f y=%.2f..%.2f z=%.2f..%.2f]".format(foldMinAx, foldMaxAx, foldMinY, foldMaxY, foldMinZ, foldMaxZ) else ""
        println(
            "V48_DEEP_SQUEEZE coreVulvaDrift=%.6f seamDGap=%.4f(%s) patchFold=%d midlineGap=%.4f (LmaxX=%.3f RminX=%.3f) cross=(L:%d,R:%d) innerFold=(L:%d,R:%d)%s maxStretch=%.3f patchPen=%.4f(%s) anusScreenDist=%.4f->%.4f(occluderZ=%.2f vs anusZ=%.2f)".format(
                maxCoreVulvaDrift, maxSeamDGap, worstSeamInfo, patchFoldCount, midlineGap, maxLeftX, minRightX, leftCrossCount, rightCrossCount,
                innerFoldL, innerFoldR, foldBox, maxStretch, maxPatchPenetration, worstPatchInfo,
                restAnusScreenDist, minAnusScreenDist, occluderFrontZ, anusWorldZ
            )
        )

        assertTrue("Anatomical vulva/mons/perineum/anus core must have 0 drift in deep squeeze (got $maxCoreVulvaDrift)", maxCoreVulvaDrift <= 1e-5f)
        assertTrue("Seam D body-to-patch lockstep gap must stay tiny (< 0.025, got $maxSeamDGap $worstSeamInfo)", maxSeamDGap < 0.025f)
        assertEquals("Vulva patch must have 0 triangle foldovers in deep squeeze", 0, patchFoldCount)
        assertEquals("Left thigh must have 0 midline crossings in deep squeeze", 0, leftCrossCount)
        assertEquals("Right thigh must have 0 midline crossings in deep squeeze", 0, rightCrossCount)
        assertEquals("Inner-thigh foldover L must be 0 in deep squeeze", 0, innerFoldL)
        assertEquals("Inner-thigh foldover R must be 0 in deep squeeze", 0, innerFoldR)
        assertTrue("Upper thighs must meet closely at midline during deep squeeze (gap < 0.12, got $midlineGap)", midlineGap in 0.01f..0.12f)
        // Crucial v48 check: white-circled inner upper thighs at y = -0.95 & -1.30 must close MUCH tighter than OFF!
        assertTrue(
            "White-circled upper-inner thigh at y=-0.95 must close substantially tighter than OFF (OFF=${sliceInnerOff[4]}, v48=${sliceInnerOn[4]})",
            sliceInnerOn[4] < sliceInnerOff[4] - 0.12f && sliceInnerOn[4] < 0.36f
        )
        assertTrue(
            "White-circled upper-inner thigh at y=-1.30 must close substantially tighter than OFF (OFF=${sliceInnerOff[5]}, v48=${sliceInnerOn[5]})",
            sliceInnerOn[5] < sliceInnerOff[5] - 0.12f && sliceInnerOn[5] < 0.25f
        )
        assertTrue("Deep squeeze thighs must NOT clip through anterior vulva patch mask (pen <= 0.02, got $maxPatchPenetration $worstPatchInfo)", maxPatchPenetration <= 0.02f)
        assertTrue(
            "Deep squeeze upper thighs must close cleanly in front of recessed anus in Full Body view (dist=$minAnusScreenDist vs rest=$restAnusScreenDist, occluderZ=$occluderFrontZ vs anusZ=$anusWorldZ)",
            minAnusScreenDist < 0.06f && minAnusScreenDist < restAnusScreenDist * 0.65f && occluderFrontZ > anusWorldZ + 1.0f
        )
        assertTrue("Upper-hip edge stretch must stay smooth (< 2.45), got $maxStretch", maxStretch < 2.45f)
        assertTrue("Vulva patch must remain finite", deepPatch[0].isFinite())

        // 4. Wide spread (+0.85, +0.85) + live vulva touch while legs stay posed (exercises vulvaNeedsUpdate && !legsChanged path!)
        val wideState = VulvaDeformationState(
            leftLegSpread = 0.85f,
            rightLegSpread = 0.85f,
            betaRealismHipThighSwing = true,
            betaRealismFullFrontThigh = true
        )
        val wideTouchState = wideState.copy(leftOuter = 0.50f, rightOuter = 0.50f, leftInner = 0.45f, rightInner = 0.45f)
        scene.update(wideTouchState.copy(betaRealismFullFrontThigh = false), includeLithotomyBody = true)
        val wideTouchOffPatch = scene.blossomVulvaPatchMesh.vertexData.copyOf()
        scene.update(wideState, includeLithotomyBody = true)
        scene.update(wideTouchState, includeLithotomyBody = true)
        val wideBody = body.vertexData
        val widePatch = scene.blossomVulvaPatchMesh.vertexData
        var widePatchFolds = 0
        var wideMaxSeamGap = 0f
        pt = 0
        while (pt + 2 < scene.blossomVulvaPatchMesh.indexCount) {
            val j0 = pib.get(pt).toInt() and 0xFFFF
            val j1 = pib.get(pt + 1).toInt() and 0xFFFF
            val j2 = pib.get(pt + 2).toInt() and 0xFFFF
            pt += 3
            val c0 = j0 * stride; val c1 = j1 * stride; val c2 = j2 * stride
            val re1x = wideTouchOffPatch[c1] - wideTouchOffPatch[c0]; val re1y = wideTouchOffPatch[c1 + 1] - wideTouchOffPatch[c0 + 1]; val re1z = wideTouchOffPatch[c1 + 2] - wideTouchOffPatch[c0 + 2]
            val re2x = wideTouchOffPatch[c2] - wideTouchOffPatch[c0]; val re2y = wideTouchOffPatch[c2 + 1] - wideTouchOffPatch[c0 + 1]; val re2z = wideTouchOffPatch[c2 + 2] - wideTouchOffPatch[c0 + 2]
            val rnx = re1y * re2z - re1z * re2y; val rny = re1z * re2x - re1x * re2z; val rnz = re1x * re2y - re1y * re2x
            val rL = sqrt(rnx * rnx + rny * rny + rnz * rnz)
            val pe1x = widePatch[c1] - widePatch[c0]; val pe1y = widePatch[c1 + 1] - widePatch[c0 + 1]; val pe1z = widePatch[c1 + 2] - widePatch[c0 + 2]
            val pe2x = widePatch[c2] - widePatch[c0]; val pe2y = widePatch[c2 + 1] - widePatch[c0 + 1]; val pe2z = widePatch[c2 + 2] - widePatch[c0 + 2]
            val pnx = pe1y * pe2z - pe1z * pe2y; val pny = pe1z * pe2x - pe1x * pe2z; val pnz = pe1x * pe2y - pe1y * pe2x
            val pL = sqrt(pnx * pnx + pny * pny + pnz * pnz)
            if (rL > 1e-7f && pL > 1e-7f && (rnx * pnx + rny * pny + rnz * pnz) / (rL * pL) < 0f) {
                widePatchFolds++
            }
        }
        for (pi in 0 until pVerts) {
            val pb = pi * stride
            val rx = offPatchCopy[pb]; val ry = offPatchCopy[pb + 1]; val rz = offPatchCopy[pb + 2]
            val ovalR = sqrt(
                (rx / BlossomSdfBodyBuilder.PATCH_RX).let { it * it } +
                    ((ry - BlossomSdfBodyBuilder.PATCH_CENTER_Y) / BlossomSdfBodyBuilder.PATCH_RY).let { it * it }
            )
            if (ovalR >= 0.96f) {
                val nb = nearestBodyVertex(rx, ry, rz)
                if (nb >= 0) {
                    val bb = nb * stride
                    val restGap = sqrt(
                        (restVerts[bb] - rx).let { it * it } +
                            (restVerts[bb + 1] - ry).let { it * it } +
                            (restVerts[bb + 2] - rz).let { it * it }
                    )
                    val posedGap = sqrt(
                        (wideBody[bb] - widePatch[pb]).let { it * it } +
                            (wideBody[bb + 1] - widePatch[pb + 1]).let { it * it } +
                            (wideBody[bb + 2] - widePatch[pb + 2]).let { it * it }
                    )
                    val delta = abs(posedGap - restGap)
                    if (delta > wideMaxSeamGap) wideMaxSeamGap = delta
                }
            }
        }
        println("V48_WIDE_SPREAD_TOUCH patchFolds=%d seamDGap=%.4f".format(widePatchFolds, wideMaxSeamGap))
        assertEquals("Wide spread + labia touch must have 0 vulva patch foldovers", 0, widePatchFolds)
        assertTrue("Wide spread + labia touch Seam D lockstep gap must stay tiny (< 0.025, got $wideMaxSeamGap)", wideMaxSeamGap < 0.025f)
    }

    @Test
    fun v49GroinUndersideSilhouetteHasSmoothArchAndZeroHorns() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val body = scene.blossomBodyMesh
        val patch = scene.blossomVulvaPatchMesh
        val bindHole = scene.blossomBodyBindHoleData

        // Rest snapshot for rest-coord lookup
        scene.update(VulvaDeformationState(betaRealismHipThighSwing = true), includeLithotomyBody = true)
        val restBodyVerts = body.vertexData.copyOf()
        val restPatchVerts = patch.vertexData.copyOf()

        fun projectWithDepth(
            x: Float, y: Float, z: Float,
            cam: VulvaCamera3D, aspect: Float = 0.72f
        ): FloatArray {
            val radius = 2.82f / cam.zoom.coerceIn(0.10f, 1.95f)
            val yawRad = Math.toRadians(cam.yawDeg.toDouble()).toFloat()
            val pitchRad = Math.toRadians(cam.pitchDeg.toDouble()).toFloat()
            val eyeX = radius * cos(pitchRad) * sin(yawRad)
            val eyeY = cam.targetY + radius * sin(pitchRad)
            val eyeZ = cam.targetZ + radius * cos(pitchRad) * cos(yawRad)
            var fx = 0f - eyeX; var fy = cam.targetY - eyeY; var fz = cam.targetZ - eyeZ
            val fLen = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-6f)
            fx /= fLen; fy /= fLen; fz /= fLen
            var sx = -fz; var sy = 0f; var sz = fx
            val sLen = sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-6f)
            sx /= sLen; sy /= sLen; sz /= sLen
            val ux = sy * fz - sz * fy; val uy = sz * fx - sx * fz; val uz = sx * fy - sy * fx
            val px = x - eyeX; val py = y - eyeY; val pz = z - eyeZ
            val vx = px * sx + py * sy + pz * sz
            val vy = px * ux + py * uy + pz * uz
            val vz = -(px * fx + py * fy + pz * fz)
            val fProj = 1f / tan(Math.toRadians(20.0)).toFloat()
            val w = (-vz).coerceAtLeast(1e-4f)
            val ndcX = (vx * (fProj / aspect)) / w
            val ndcY = (vy * fProj) / w
            return floatArrayOf((ndcX + 1f) * 0.5f, (1f - ndcY) * 0.5f, w)
        }

        // Rasterize body (respecting Seam D discard) + vulva patch into a cropped screen window
        fun analyzePose(
            label: String,
            state: VulvaDeformationState,
            cam: VulvaCamera3D,
            xMin: Float, xMax: Float,
            yMin: Float, yMax: Float,
            gw: Int = 120, gh: Int = 60,
            printAscii: Boolean = true
        ): IntArray {
            scene.update(state, includeLithotomyBody = true)
            val bVerts = body.vertexData
            val pVerts = patch.vertexData
            val owner = CharArray(gw * gh) { ' ' }
            val triId = IntArray(gw * gh) { -1 }
            val zBuf = FloatArray(gw * gh) { Float.POSITIVE_INFINITY }

            fun rasterMesh(mesh: DynamicGlMesh, verts: FloatArray, tag: Char, checkHole: Boolean) {
                val vc = mesh.vertexCount
                val sx = FloatArray(vc); val sy = FloatArray(vc); val sw = FloatArray(vc)
                for (i in 0 until vc) {
                    val o = i * stride
                    val p = projectWithDepth(verts[o], verts[o + 1], verts[o + 2], cam)
                    sx[i] = (p[0] - xMin) / (xMax - xMin) * (gw - 1)
                    sy[i] = (p[1] - yMin) / (yMax - yMin) * (gh - 1)
                    sw[i] = p[2]
                }
                val ib = mesh.indexBuffer
                ib.position(0)
                var ti = 0
                while (ti + 2 < mesh.indexCount) {
                    val i0 = ib.get(ti).toInt() and 0xFFFF
                    val i1 = ib.get(ti + 1).toInt() and 0xFFFF
                    val i2 = ib.get(ti + 2).toInt() and 0xFFFF
                    val tNum = ti / 3
                    ti += 3
                    val ax = sx[i0]; val ay = sy[i0]
                    val bx = sx[i1]; val by = sy[i1]
                    val cx = sx[i2]; val cy = sy[i2]
                    val minPx = maxOf(0, kotlin.math.floor(minOf(ax, bx, cx)).toInt())
                    val maxPx = minOf(gw - 1, kotlin.math.ceil(maxOf(ax, bx, cx)).toInt())
                    val minPy = maxOf(0, kotlin.math.floor(minOf(ay, by, cy)).toInt())
                    val maxPy = minOf(gh - 1, kotlin.math.ceil(maxOf(ay, by, cy)).toInt())
                    if (minPx > maxPx || minPy > maxPy) continue
                    val area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)
                    if (abs(area) < 1e-6f) continue
                    val invArea = 1f / area
                    for (py in minPy..maxPy) {
                        val fy = py + 0.5f
                        for (px in minPx..maxPx) {
                            val fx = px + 0.5f
                            val w0 = ((bx - fx) * (cy - fy) - (by - fy) * (cx - fx)) * invArea
                            val w1 = ((cx - fx) * (ay - fy) - (cy - fy) * (ax - fx)) * invArea
                            val w2 = 1f - w0 - w1
                            if (w0 >= -1e-4f && w1 >= -1e-4f && w2 >= -1e-4f) {
                                if (checkHole) {
                                    val h0 = i0 * 4; val h1 = i1 * 4; val h2 = i2 * 4
                                    val hx = bindHole[h0] * w0 + bindHole[h1] * w1 + bindHole[h2] * w2
                                    val hy = bindHole[h0 + 1] * w0 + bindHole[h1 + 1] * w1 + bindHole[h2 + 1] * w2
                                    val hz = bindHole[h0 + 2] * w0 + bindHole[h1 + 2] * w1 + bindHole[h2 + 2] * w2
                                    val hw = bindHole[h0 + 3] * w0 + bindHole[h1 + 3] * w1 + bindHole[h2 + 3] * w2
                                    val ovalR = sqrt(hx * hx + hy * hy)
                                    if (hz > -0.92f && hw > 0.04f && ovalR < 0.90f) continue
                                }
                                val depth = sw[i0] * w0 + sw[i1] * w1 + sw[i2] * w2
                                val idx = py * gw + px
                                if (depth < zBuf[idx]) {
                                    zBuf[idx] = depth
                                    owner[idx] = tag
                                    triId[idx] = tNum
                                }
                            }
                        }
                    }
                }
            }

            rasterMesh(body, bVerts, 'B', checkHole = state.betaSmoothBodyHoleCutoff)
            rasterMesh(patch, pVerts, 'P', checkHole = false)

            // Analyze interior gap runs between left and right thighs per row AND measure per-column
            // upper border row (topGapY[px]) of the dark space between the thighs so we can detect
            // sharp upward corner points (outer tips rising higher than the neighboring contour toward center).
            var topEmptyRow = -1
            var splitRows = 0
            var maxSingleSideStep = 0
            var prevStart = -1
            var prevEnd = -1
            var lowerGapWidth = 0
            var maxGapWidth = 0
            val gapSpanStart = IntArray(gh) { -1 }
            val gapSpanEnd = IntArray(gh) { -1 }
            for (py in 0 until gh) {
                var firstFill = -1
                var lastFill = -1
                for (px in 0 until gw) {
                    if (owner[py * gw + px] != ' ') {
                        if (firstFill < 0) firstFill = px
                        lastFill = px
                    }
                }
                if (firstFill >= 0 && lastFill > firstFill) {
                    val runs = ArrayList<IntRange>()
                    var px = firstFill
                    while (px <= lastFill) {
                        if (owner[py * gw + px] == ' ') {
                            val runStart = px
                            while (px <= lastFill && owner[py * gw + px] == ' ') px++
                            runs.add(runStart until px)
                        } else {
                            px++
                        }
                    }
                    if (runs.isNotEmpty()) {
                        if (topEmptyRow < 0) topEmptyRow = py
                        if (runs.size > 1) {
                            splitRows++
                        }
                        val mainRun = runs.maxByOrNull { it.last - it.first }!!
                        gapSpanStart[py] = mainRun.first
                        gapSpanEnd[py] = mainRun.last
                        val w = mainRun.last - mainRun.first + 1
                        if (w > maxGapWidth) maxGapWidth = w
                        if (prevStart >= 0 && py <= topEmptyRow + 12) {
                            val stepL = abs(mainRun.first - prevStart)
                            val stepR = abs(mainRun.last - prevEnd)
                            maxSingleSideStep = maxOf(maxSingleSideStep, stepL, stepR)
                        }
                        prevStart = mainRun.first
                        prevEnd = mainRun.last
                        if (py == gh - 2) {
                            lowerGapWidth = w
                        }
                    }
                }
            }

            // Per-column highest dark-space row (smaller py = higher on screen = deeper upward into pelvis)
            // across the full upper groin envelope (including outer-corner spikes separated by hanging lobes).
            val colTopGapRow = IntArray(gw) { gh }
            if (topEmptyRow >= 0) {
                var envLeft = gw - 1
                var envRight = 0
                val bandEnd = minOf(gh - 1, topEmptyRow + 18)
                for (py in topEmptyRow..bandEnd) {
                    val s0 = gapSpanStart[py]
                    val e0 = gapSpanEnd[py]
                    if (s0 >= 0) {
                        if (s0 < envLeft) envLeft = s0
                        if (e0 > envRight) envRight = e0
                    }
                }
                if (envLeft <= envRight) {
                    val cLeft = maxOf(0, envLeft - 2)
                    val cRight = minOf(gw - 1, envRight + 2)
                    for (py in maxOf(0, topEmptyRow - 2)..bandEnd) {
                        for (px in cLeft..cRight) {
                            if (owner[py * gw + px] == ' ' && py < colTopGapRow[px]) {
                                var connectsDown = false
                                var rCheck = py
                                while (rCheck <= bandEnd && owner[rCheck * gw + px] == ' ') {
                                    if (gapSpanStart[rCheck] >= 0 && px in gapSpanStart[rCheck]..gapSpanEnd[rCheck]) {
                                        connectsDown = true
                                        break
                                    }
                                    rCheck++
                                }
                                if (connectsDown) {
                                    colTopGapRow[px] = py
                                }
                            }
                        }
                    }
                }
            }
            // Measure outer-corner upward tip rise on left & right sides:
            // Compare each outer corner's highest dark row against the lowest (highest py) neighboring
            // gluteal/pelvic contour strictly between that corner and the center of the gap.
            var leftTipRise = 0
            var rightTipRise = 0
            var leftTipPx = -1
            var rightTipPx = -1
            var leftLobePx = -1
            var rightLobePx = -1
            if (topEmptyRow >= 0) {
                val topStart = gapSpanStart[topEmptyRow]
                val topEnd = gapSpanEnd[topEmptyRow]
                val midPx = (topStart + topEnd) / 2
                val refRow = minOf(gh - 1, topEmptyRow + 10)
                val refStart = gapSpanStart[refRow].takeIf { it >= 0 } ?: topStart
                val refEnd = gapSpanEnd[refRow].takeIf { it >= 0 } ?: topEnd
                var lowestInnerPyL = -1
                var lowestInnerPxL = -1
                for (px in midPx downTo maxOf(0, refStart - 10)) {
                    val r = colTopGapRow[px]
                    if (r < gh) {
                        if (lowestInnerPyL < 0 || r > lowestInnerPyL) {
                            lowestInnerPyL = r
                            lowestInnerPxL = px
                        }
                        val rise = lowestInnerPyL - r
                        if (rise > leftTipRise) {
                            leftTipRise = rise
                            leftTipPx = px
                            leftLobePx = lowestInnerPxL
                        }
                    }
                }
                var lowestInnerPyR = -1
                var lowestInnerPxR = -1
                for (px in midPx..minOf(gw - 1, refEnd + 10)) {
                    val r = colTopGapRow[px]
                    if (r < gh) {
                        if (lowestInnerPyR < 0 || r > lowestInnerPyR) {
                            lowestInnerPyR = r
                            lowestInnerPxR = px
                        }
                        val rise = lowestInnerPyR - r
                        if (rise > rightTipRise) {
                            rightTipRise = rise
                            rightTipPx = px
                            rightLobePx = lowestInnerPxR
                        }
                    }
                }
            }
            val maxCornerTipRise = maxOf(leftTipRise, rightTipRise)

            if (printAscii) {
                println("=== SILHOUETTE [$label] topRow=$topEmptyRow splitRows=$splitRows maxStep=$maxSingleSideStep lowerGap=$lowerGapWidth maxGap=$maxGapWidth tipRiseL=$leftTipRise(@$leftTipPx,lobe@$leftLobePx) tipRiseR=$rightTipRise(@$rightTipPx,lobe@$rightLobePx) ===")
                if (label.startsWith("CLOSE_CAM")) {
                    val r0 = maxOf(0, (topEmptyRow - 3).coerceAtLeast(0))
                    val r1 = minOf(gh - 1, (topEmptyRow + 18).coerceAtLeast(18))
                    for (py in r0..r1) {
                        val line = StringBuilder(gw + 6)
                        line.append("%2d|".format(py))
                        for (px in 0 until gw) line.append(if (owner[py * gw + px] == ' ') '.' else owner[py * gw + px])
                        println(line.toString())
                    }
                    fun describeTri(prefix: String, tag: String, tIdx: Int, ch: Char) {
                        if (tIdx < 0) return
                        val m = if (ch == 'P') patch else body
                        val rv = if (ch == 'P') restPatchVerts else restBodyVerts
                        val pv = if (ch == 'P') pVerts else bVerts
                        val ib = m.indexBuffer
                        val i0 = ib.get(tIdx * 3).toInt() and 0xFFFF
                        val i1 = ib.get(tIdx * 3 + 1).toInt() and 0xFFFF
                        val i2 = ib.get(tIdx * 3 + 2).toInt() and 0xFFFF
                        val rx = (rv[i0 * stride] + rv[i1 * stride] + rv[i2 * stride]) / 3f
                        val ry = (rv[i0 * stride + 1] + rv[i1 * stride + 1] + rv[i2 * stride + 1]) / 3f
                        val rz = (rv[i0 * stride + 2] + rv[i1 * stride + 2] + rv[i2 * stride + 2]) / 3f
                        val px3 = (pv[i0 * stride] + pv[i1 * stride] + pv[i2 * stride]) / 3f
                        val py3 = (pv[i0 * stride + 1] + pv[i1 * stride + 1] + pv[i2 * stride + 1]) / 3f
                        val pz3 = (pv[i0 * stride + 2] + pv[i1 * stride + 2] + pv[i2 * stride + 2]) / 3f
                        val bd = BlossomSdfBodyBuilder.evaluateBodySdfBreakdown(rx, ry, rz)
                        val wHip = BlossomSdfBodyBuilder.evaluateFullFrontThighHipWeight(abs(rx), ry, rz)
                        println("  $prefix[$tag] mesh=$ch tri=$tIdx rest=(%.3f,%.3f,%.3f) posed=(%.3f,%.3f,%.3f) wHip=%.3f | dTorso=%.3f yMin=%.3f dGlute=%.3f dGBr=%.3f dFem=%.3f dPel=%.3f dFinal=%.3f".format(
                            rx, ry, rz, px3, py3, pz3, wHip, bd.dTorso, bd.yTorsoMin, bd.dGlute, bd.dGluteBridge, bd.dFemur, bd.dPelvis, bd.dBodyFinal
                        ))
                    }
                    for ((sideName, tipPx, lobePx) in listOf(Triple("L", leftTipPx, leftLobePx), Triple("R", rightTipPx, rightLobePx))) {
                        if (tipPx in 1 until gw - 1) {
                            val tipPy = colTopGapRow[tipPx]
                            val abovePy = (tipPy - 1).coerceAtLeast(0)
                            describeTri("TIP_$sideName", "ABOVE", triId[abovePy * gw + tipPx], owner[abovePy * gw + tipPx])
                            describeTri("TIP_$sideName", "OUTER", triId[tipPy * gw + (if (sideName == "L") tipPx - 1 else tipPx + 1)], owner[tipPy * gw + (if (sideName == "L") tipPx - 1 else tipPx + 1)])
                        }
                        if (lobePx in 1 until gw - 1) {
                            val lobePy = (colTopGapRow[lobePx] - 1).coerceAtLeast(0)
                            describeTri("LOBE_$sideName", "BOT", triId[lobePy * gw + lobePx], owner[lobePy * gw + lobePx])
                        }
                    }
                }
            }
            return intArrayOf(topEmptyRow, splitRows, maxSingleSideStep, lowerGapWidth, maxGapWidth, maxCornerTipRise)
        }

        val fullBodyCam = VulvaCamera3D(yawDeg = 0f, pitchDeg = 13f, zoom = 0.140f, targetY = 1.05f, targetZ = -0.62f)
        // Tight close straight-on camera centered just below the perineum/anus matching Screenshots 2 & 3
        val closeGroinCam = VulvaCamera3D(yawDeg = 0f, pitchDeg = 12f, zoom = 0.56f, targetY = -1.35f, targetZ = -0.35f)
        val closeClosedCam = VulvaCamera3D(yawDeg = 0f, pitchDeg = 18f, zoom = 0.54f, targetY = -1.45f, targetZ = -0.35f)
        val low34Cam = VulvaCamera3D(yawDeg = 28f, pitchDeg = -20f, zoom = 0.28f, targetY = -0.55f, targetZ = -0.25f)

        fun coupledKneeShift(spread: Float): Float =
            if (spread < -0.25f) {
                (((spread + 0.25f) / (BlossomSdfBodyBuilder.MANUAL_MIN_LEG_SPREAD + 0.25f)).coerceIn(0f, 1f)) * -1.08f
            } else 0f

        data class SilhouetteCase(
            val label: String,
            val state: VulvaDeformationState,
            val cam: VulvaCamera3D,
            val xMin: Float, val xMax: Float,
            val yMin: Float, val yMax: Float,
            val gw: Int = 100, val gh: Int = 36
        )

        val cases = listOf(
            // Tight close-up straight-on views matching live app defaults + coupled inward kneeShift (reproduces Screenshots 2 & 3!)
            SilhouetteCase("CLOSE_CAM_REST_OFF", VulvaDeformationState(betaRealismHipThighSwing = true, betaRealismFullFrontThigh = false), closeGroinCam, 0.10f, 0.90f, 0.10f, 0.90f, gw = 100, gh = 48),
            SilhouetteCase("CLOSE_CAM_INWARD_055_OFF", VulvaDeformationState(leftLegSpread = -0.55f, rightLegSpread = -0.55f, leftKneeShift = coupledKneeShift(-0.55f), rightKneeShift = coupledKneeShift(-0.55f), betaRealismHipThighSwing = true, betaRealismFullFrontThigh = false), closeGroinCam, 0.10f, 0.90f, 0.10f, 0.90f, gw = 100, gh = 48),
            SilhouetteCase("CLOSE_CAM_INWARD_055_ON", VulvaDeformationState(leftLegSpread = -0.55f, rightLegSpread = -0.55f, leftKneeShift = coupledKneeShift(-0.55f), rightKneeShift = coupledKneeShift(-0.55f), betaRealismHipThighSwing = true, betaRealismFullFrontThigh = true), closeGroinCam, 0.10f, 0.90f, 0.10f, 0.90f, gw = 100, gh = 48),
            SilhouetteCase("CLOSE_CAM_CLOSED_080_OFF", VulvaDeformationState(leftLegSpread = -0.80f, rightLegSpread = -0.80f, leftKneeShift = coupledKneeShift(-0.80f), rightKneeShift = coupledKneeShift(-0.80f), betaRealismHipThighSwing = true, betaRealismFullFrontThigh = false), closeClosedCam, 0.10f, 0.90f, 0.10f, 0.90f, gw = 100, gh = 48),
            SilhouetteCase("CLOSE_CAM_CLOSED_080_ON", VulvaDeformationState(leftLegSpread = -0.80f, rightLegSpread = -0.80f, leftKneeShift = coupledKneeShift(-0.80f), rightKneeShift = coupledKneeShift(-0.80f), betaRealismHipThighSwing = true, betaRealismFullFrontThigh = true), closeClosedCam, 0.10f, 0.90f, 0.10f, 0.90f, gw = 100, gh = 48),
            SilhouetteCase("CLOSE_CAM_ASYM_LIN055_ROUT055_ON", VulvaDeformationState(leftLegSpread = -0.55f, rightLegSpread = 0.55f, leftKneeShift = coupledKneeShift(-0.55f), rightKneeShift = 0f, betaRealismHipThighSwing = true, betaRealismFullFrontThigh = true), closeGroinCam, 0.10f, 0.90f, 0.10f, 0.90f, gw = 100, gh = 48),
            // Full Body views
            SilhouetteCase("REST_OFF", VulvaDeformationState(betaRealismHipThighSwing = true, betaRealismFullFrontThigh = false), fullBodyCam, 0.39f, 0.61f, 0.615f, 0.675f),
            SilhouetteCase("REST_ON", VulvaDeformationState(betaRealismHipThighSwing = true, betaRealismFullFrontThigh = true), fullBodyCam, 0.39f, 0.61f, 0.615f, 0.675f),
            SilhouetteCase("INWARD_030_ON", VulvaDeformationState(leftLegSpread = -0.30f, rightLegSpread = -0.30f, betaRealismHipThighSwing = true, betaRealismFullFrontThigh = true), fullBodyCam, 0.39f, 0.61f, 0.615f, 0.675f),
            SilhouetteCase("CLOSE_055_OFF", VulvaDeformationState(leftLegSpread = -0.55f, rightLegSpread = -0.55f, betaRealismHipThighSwing = true, betaRealismFullFrontThigh = false), fullBodyCam, 0.39f, 0.61f, 0.615f, 0.675f),
            SilhouetteCase("CLOSE_055_ON", VulvaDeformationState(leftLegSpread = -0.55f, rightLegSpread = -0.55f, betaRealismHipThighSwing = true, betaRealismFullFrontThigh = true), fullBodyCam, 0.39f, 0.61f, 0.615f, 0.675f),
            SilhouetteCase("ASYM_LIN040_ROUT055_ON", VulvaDeformationState(leftLegSpread = -0.40f, rightLegSpread = 0.55f, betaRealismHipThighSwing = true, betaRealismFullFrontThigh = true), fullBodyCam, 0.39f, 0.61f, 0.615f, 0.675f),
            SilhouetteCase("ASYM_LOUT055_RIN040_ON", VulvaDeformationState(leftLegSpread = 0.55f, rightLegSpread = -0.40f, betaRealismHipThighSwing = true, betaRealismFullFrontThigh = true), fullBodyCam, 0.39f, 0.61f, 0.615f, 0.675f),
            SilhouetteCase("WIDE_075_ON", VulvaDeformationState(leftLegSpread = 0.75f, rightLegSpread = 0.75f, betaRealismHipThighSwing = true, betaRealismFullFrontThigh = true), fullBodyCam, 0.39f, 0.61f, 0.615f, 0.675f),
            // Low three-quarter oblique views
            SilhouetteCase("LOW34_REST", VulvaDeformationState(betaRealismHipThighSwing = true, betaRealismFullFrontThigh = false), low34Cam, 0.32f, 0.68f, 0.52f, 0.68f),
            SilhouetteCase("LOW34_CLOSE_055_ON", VulvaDeformationState(leftLegSpread = -0.55f, rightLegSpread = -0.55f, betaRealismHipThighSwing = true, betaRealismFullFrontThigh = true), low34Cam, 0.32f, 0.68f, 0.52f, 0.68f),
            SilhouetteCase("LOW34_ASYM", VulvaDeformationState(leftLegSpread = -0.40f, rightLegSpread = 0.55f, betaRealismHipThighSwing = true, betaRealismFullFrontThigh = true), low34Cam, 0.32f, 0.68f, 0.52f, 0.68f)
        )

        val lowerGaps = HashMap<String, Int>()
        val failures = ArrayList<String>()
        for (c in cases) {
            val stats = analyzePose(c.label, c.state, c.cam, c.xMin, c.xMax, c.yMin, c.yMax, gw = c.gw, gh = c.gh, printAscii = true)
            val topRow = stats[0]
            val splitRows = stats[1]
            val maxStep = stats[2]
            val lowerGap = stats[3]
            val maxGap = stats[4]
            val maxCornerTipRise = stats[5]
            lowerGaps[c.label] = lowerGap
            if (topRow !in 1 until (c.gh - 2) || maxGap <= 8) {
                failures.add("${c.label}: expected open thigh gap below pelvis (topRow=$topRow maxGap=$maxGap)")
            }
            if (splitRows != 0) {
                failures.add("${c.label}: groin underside must have ZERO horn/spike split rows (splitRows=$splitRows)")
            }
            val stepLimit = if (c.label.startsWith("CLOSE_CAM")) 14 else 10
            if (maxStep > stepLimit) {
                failures.add("${c.label}: upper groin contour must curve smoothly without abrupt sideways ledge (maxStep=$maxStep <= $stepLimit)")
            }
            if (c.label.startsWith("CLOSE_CAM") && maxCornerTipRise > 1) {
                failures.add("${c.label}: close-up outer corner tip spikes upward above neighboring pelvic contour (maxCornerTipRise=$maxCornerTipRise <= 1)")
            }
        }
        assertTrue("Groin silhouette failures:\n" + failures.joinToString("\n"), failures.isEmpty())

        val closeGap = lowerGaps["CLOSE_055_ON"]!!
        val restGap = lowerGaps["REST_ON"]!!
        val wideGap = lowerGaps["WIDE_075_ON"]!!
        assertTrue("Thigh gap must open & close naturally (close=$closeGap < rest=$restGap < wide=$wideGap)", closeGap < restGap && restGap < wideGap)
    }

    @Test
    fun v50LegExtensionAndSolvedContactShadows() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        // 1. Exact bone lengths, smooth residual knee bend, heel travel & mattress clearance across extend = 0..1
        var prevAnkleY = Float.POSITIVE_INFINITY
        for (ext in floatArrayOf(0.0f, 0.25f, 0.50f, 0.75f, 1.0f)) {
            val pair = BlossomLegIkRig.solveLegPairIk(
                leftSpread = 0f,
                rightSpread = 0f,
                leftKneeShift = 0f,
                rightKneeShift = 0f,
                leftExtend = ext,
                rightExtend = ext
            )
            for (sol in listOf(pair.left, pair.right)) {
                val femurLen = (sol.knee - sol.hip).len()
                val shinLen = (sol.ankle - sol.knee).len()
                assertTrue(
                    "Leg extension must preserve exact femur length (ext=$ext, len=$femurLen vs ${BlossomLegIkRig.FEMUR_LENGTH})",
                    abs(femurLen - BlossomLegIkRig.FEMUR_LENGTH) < 0.005f
                )
                assertTrue(
                    "Leg extension must preserve exact shin length (ext=$ext, len=$shinLen vs ${BlossomLegIkRig.SHIN_LENGTH})",
                    abs(shinLen - BlossomLegIkRig.SHIN_LENGTH) < 0.005f
                )
                assertTrue(
                    "Knee must remain above mattress surface during extension (ext=$ext, kneeZ=${sol.knee.z})",
                    sol.knee.z > BlossomBodyBuilder.MATTRESS_TOP_Z + 0.20f
                )
                assertTrue(
                    "Heel/ankle must remain above mattress surface (ext=$ext, ankleZ=${sol.ankle.z})",
                    sol.ankle.z >= BlossomBodyBuilder.MATTRESS_TOP_Z
                )
            }
            assertTrue(
                "Extended ankle must progress monotonically toward foot of exam table (ext=$ext, y=${pair.left.ankle.y}, prev=$prevAnkleY)",
                pair.left.ankle.y <= prevAnkleY + 1e-4f
            )
            prevAnkleY = pair.left.ankle.y
        }

        // Verify full extension residual knee bend (~8..22 deg — straight yet natural, zero hyperextension)
        val fullExtPair = BlossomLegIkRig.solveLegPairIk(0f, 0f, 0f, 0f, leftExtend = 1.0f, rightExtend = 1.0f)
        val femDir = (fullExtPair.left.knee - fullExtPair.left.hip).normalized()
        val shinDir = (fullExtPair.left.ankle - fullExtPair.left.knee).normalized()
        val kneeBendDeg = Math.toDegrees(kotlin.math.acos(femDir.dot(shinDir).coerceIn(-1f, 1f)).toDouble()).toFloat()
        println(
            "V50_LEG_EXTEND fullExt ankle=(%.2f,%.2f,%.2f) knee=(%.2f,%.2f,%.2f) bendDeg=%.1f".format(
                fullExtPair.left.ankle.x, fullExtPair.left.ankle.y, fullExtPair.left.ankle.z,
                fullExtPair.left.knee.x, fullExtPair.left.knee.y, fullExtPair.left.knee.z,
                kneeBendDeg
            )
        )
        assertTrue("Full leg extension should have natural residual knee bend (8..22 deg), got $kneeBendDeg", kneeBendDeg in 8f..22f)
        assertTrue("Extended ankle must travel far below bent rest (y < -5.8), got ${fullExtPair.left.ankle.y}", fullExtPair.left.ankle.y < -5.8f)

        // Verify toes stay supported on extended exam mattress (foot end = -7.65)
        val bothExtState = VulvaDeformationState(leftLegExtend = 1.0f, rightLegExtend = 1.0f, betaRealismHipThighSwing = true)
        scene.update(bothExtState, includeLithotomyBody = true)
        var minToeY = Float.POSITIVE_INFINITY
        var minToeZ = Float.POSITIVE_INFINITY
        val tData = scene.blossomToesMesh.vertexData
        for (i in 0 until scene.blossomToesMesh.vertexCount) {
            val o = i * stride
            if (tData[o + 1] < minToeY) minToeY = tData[o + 1]
            if (tData[o + 2] < minToeZ) minToeZ = tData[o + 2]
        }
        assertTrue("Extended toes must sit inside exam mattress foot end (-7.65), got minToeY=$minToeY", minToeY > -7.55f)
        assertTrue("Extended toes must not sink below mattress surface, got minToeZ=$minToeZ", minToeZ >= BlossomBodyBuilder.MATTRESS_TOP_Z - 0.03f)

        // Capture baseline rest shadow contact before testing asymmetric extension & wide spread
        val restState = VulvaDeformationState(betaRealismHipThighSwing = true)
        scene.update(restState, includeLithotomyBody = true)
        val restShadow = scene.legShadowContact

        // 2. Independent leg extension (left extended, right bent) + independent spread while extended
        val asymExtState = VulvaDeformationState(
            leftLegSpread = 0.55f,
            rightLegSpread = 0.0f,
            leftLegExtend = 1.0f,
            rightLegExtend = 0.0f,
            betaRealismHipThighSwing = true
        )
        scene.update(asymExtState, includeLithotomyBody = true)
        val asymShadow = scene.legShadowContact
        assertTrue(
            "Left extended + spread leg must carry its heel far down & outward while right bent leg stays near rest (L=(${asymShadow.leftHeelX},${asymShadow.leftHeelY}), R=(${asymShadow.rightHeelX},${asymShadow.rightHeelY}), restR=(${restShadow.rightHeelX},${restShadow.rightHeelY}))",
            asymShadow.leftHeelY < restShadow.leftHeelY - 1.40f &&
                asymShadow.leftHeelX < restShadow.leftHeelX - 0.80f &&
                abs(asymShadow.rightHeelY - restShadow.rightHeelY) < 0.08f &&
                abs(asymShadow.rightHeelX - restShadow.rightHeelX) < 0.08f
        )

        // 3. 136 BPM peak leg arbitration: extended leg disables planted-heel lock & softens knee-shift, bent leg stays full
        val arb = BlossomLegIkRig.resolvePeakLegArbitration(
            leftExtend = 1.0f,
            rightExtend = 0.0f,
            requestedPlantedLeft = true,
            requestedPlantedRight = true
        )
        assertFalse("Extended left leg must not lock planted heel during 136 BPM", arb.allowPlantedLeft)
        assertTrue("Bent right leg keeps planted heel during 136 BPM", arb.allowPlantedRight)
        assertTrue("Extended left leg softens peak knee-shift (< 0.25)", arb.leftKneeShiftScale < 0.25f)
        assertEquals("Bent right leg retains full peak knee-shift", 1.0f, arb.rightKneeShiftScale, 1e-4f)

        // 4. Solved contact shadows follow active heel & calf and leave ZERO stale stain at vacated rest spot
        val shadowAtRestHeel = BlossomLegIkRig.evaluateSolvedDrapeShadowAt(restShadow.rightHeelX, restShadow.rightHeelY, restShadow)
        assertTrue("Rest right heel must cast clear shadow at rest heel spot ($shadowAtRestHeel > 0.25)", shadowAtRestHeel > 0.25f)

        // Move right leg wide outward (left stays default)
        val wideRightState = VulvaDeformationState(leftLegSpread = 0f, rightLegSpread = 0.85f, betaRealismHipThighSwing = true)
        scene.update(wideRightState, includeLithotomyBody = true)
        val wideShadow = scene.legShadowContact
        val shadowAtNewRightHeel = BlossomLegIkRig.evaluateSolvedDrapeShadowAt(wideShadow.rightHeelX, wideShadow.rightHeelY, wideShadow)
        val shadowAtVacatedRightRest = BlossomLegIkRig.evaluateSolvedDrapeShadowAt(restShadow.rightHeelX, restShadow.rightHeelY, wideShadow)
        val shadowAtLeftRest = BlossomLegIkRig.evaluateSolvedDrapeShadowAt(restShadow.leftHeelX, restShadow.leftHeelY, wideShadow)
        println(
            "V50_SHADOW_WIDE restR=(%.2f,%.2f) wideR=(%.2f,%.2f) atNew=%.3f atVacated=%.3f atLeft=%.3f".format(
                restShadow.rightHeelX, restShadow.rightHeelY,
                wideShadow.rightHeelX, wideShadow.rightHeelY,
                shadowAtNewRightHeel, shadowAtVacatedRightRest, shadowAtLeftRest
            )
        )
        assertTrue("Wide right heel must cast strong shadow at its new solved spot ($shadowAtNewRightHeel > 0.25)", shadowAtNewRightHeel > 0.25f)
        assertTrue("Vacated right rest spot must NOT keep a dark stain ($shadowAtVacatedRightRest < 0.08)", shadowAtVacatedRightRest < 0.08f)
        assertTrue("Unmoved left heel keeps its shadow ($shadowAtLeftRest > 0.25)", shadowAtLeftRest > 0.25f)

        // Extended right leg shadow follows all the way down the mattress and vacates bent rest spot
        val extRightState = VulvaDeformationState(leftLegExtend = 0f, rightLegExtend = 1.0f, betaRealismHipThighSwing = true)
        scene.update(extRightState, includeLithotomyBody = true)
        val extShadow = scene.legShadowContact
        val shadowAtExtRightHeel = BlossomLegIkRig.evaluateSolvedDrapeShadowAt(extShadow.rightHeelX, extShadow.rightHeelY, extShadow)
        val shadowAtVacatedBentSpot = BlossomLegIkRig.evaluateSolvedDrapeShadowAt(restShadow.rightHeelX, restShadow.rightHeelY, extShadow)
        assertTrue("Extended right heel must cast shadow at extended heel position ($shadowAtExtRightHeel > 0.22)", shadowAtExtRightHeel > 0.22f)
        assertTrue("Bent rest heel spot must lighten significantly when leg extends ($shadowAtVacatedBentSpot < $shadowAtRestHeel * 0.65)", shadowAtVacatedBentSpot < shadowAtRestHeel * 0.65f)

        // Planted heel stability: knee pulses laterally while heel stays planted -> heel shadow center stays locked!
        val tracker = BlossomLegIkRig.PlantedHeelTracker()
        val plantedBase = BlossomLegIkRig.solveLegPairIk(0.15f, 0.15f, 0f, 0f, leftFootPlanted = true, rightFootPlanted = true, heelTracker = tracker)
        val plantedShift = BlossomLegIkRig.solveLegPairIk(0.15f, 0.15f, -0.55f, 0.55f, leftFootPlanted = true, rightFootPlanted = true, heelTracker = tracker)
        val plantedShadowA = BlossomLegIkRig.computeLegShadowContact(plantedBase)
        val plantedShadowB = BlossomLegIkRig.computeLegShadowContact(plantedShift)
        val heelDrift = sqrt(
            (plantedShadowA.rightHeelX - plantedShadowB.rightHeelX).let { it * it } +
                (plantedShadowA.rightHeelY - plantedShadowB.rightHeelY).let { it * it }
        )
        assertTrue("Planted heel shadow center must stay locked while knee shifts (drift=$heelDrift < 0.04)", heelDrift < 0.04f)
    }
}




// AI Studio sync refresh 2026-12-22
