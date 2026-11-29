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

        // 1. Verify hip joint projects right beside the upper vulva in both front views (no joint relocation needed)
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
        val (_, wideCenterY) = projectFrontScreen(0f, -0.06f, midVulvaZ, wideFrontCam)

        assertTrue(
            "HIP_PIVOT must project above vulva center & beside upper vulva in EXAM front view (hipY=$examHipY, glansY=$examGlansY, centerY=$examCenterY)",
            examHipY < examCenterY - 0.10f && abs(examHipY - examGlansY) < 0.03f
        )
        assertTrue(
            "HIP_PIVOT must project right beside upper vulva in WIDE front view (hipY=$wideHipY, topLabiaY=$wideTopLabiaY, glansY=$wideGlansY, centerY=$wideCenterY)",
            wideHipY in (wideTopLabiaY - 0.01f)..(wideGlansY + 0.01f) && wideHipY < wideCenterY - 0.02f
        )

        fun nearestFrontVertex(tx: Float, ty: Float, tz: Float, minNz: Float = 0.0f): Int {
            var best = -1
            var bestD2 = Float.POSITIVE_INFINITY
            for (i in 0 until body.vertexCount) {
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

        val idx1A = nearestFrontVertex(1.52f, 0.30f, 0.12f, minNz = -0.10f)  // Upper outer hip beside top of vulva
        val idx1B = nearestFrontVertex(1.52f, 0.05f, 0.25f, minNz = 0.0f)    // Upper outer thigh beside glans / upper groin
        val idx1C = nearestFrontVertex(1.62f, -0.25f, 0.40f, minNz = 0.0f)   // Upper outer thigh beside mid vulva
        val idx2A = nearestFrontVertex(1.72f, -0.75f, 0.72f, minNz = 0.0f)   // Thigh just below upper outer thigh
        val idx3Seam = nearestFrontVertex(0.62f, 0.10f, 0.35f, minNz = 0.10f) // Central pelvic seam (Seam D collar)
        val idxOppLeft = nearestFrontVertex(-1.52f, 0.05f, 0.25f, minNz = 0.0f)

        val probes = listOf(
            "1A_UpperOuterHip" to idx1A,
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
                if (mcy > 0.90f || mcy < -1.40f) continue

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
                    if (abs(mcx) in 0.45f..2.20f && mcy in -1.25f..0.85f && vnDot < -0.05f) {
                        hipZoneInvert++
                    }
                }
                if (mcy in -0.90f..0.85f) {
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
            println("INVARIANT %-28s collarDrift=%.6f rimDrift=%.6f innerFold=(L:%d,R:%d) hipInvert=%d maxStretch=%.3f(%s) matPen=%.4f".format(
                label, maxCollarDrift, maxSeamRimDrift, innerFoldL, innerFoldR, hipZoneInvert, maxEdgeStretch, worstStretchInfo, worstMatPen
            ))
            return MeshMetrics(maxCollarDrift, maxSeamRimDrift, innerFoldL, innerFoldR, hipZoneInvert, maxEdgeStretch, worstStretchInfo, worstMatPen)
        }

        // Verify all poses with Beta ON & compare three points against Beta OFF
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

        // Print OFF vs ON three-point motion for one-leg outward, one-leg inward, and full squeeze
        val solOutR = BlossomLegIkRig.solveLegPairIk(0f, 0.75f, 0f, 0f).right
        val solInR = BlossomLegIkRig.solveLegPairIk(0f, -0.30f, 0f, 0f).right
        val solSqR = BlossomLegIkRig.solveLegPairIk(-0.84f, -0.84f, -1.12f, -1.12f).right

        println("=== OFF (v44) vs ON (v45 Beta) THREE-POINT MOTION ===")
        for ((name, idx) in probes) {
            val slot = vertToSlot[idx]
            val wOff = if (slot >= 0) cache.bodyIkHipW[slot] else 0f
            val wOn = if (slot >= 0) cache.bodyIkUpperThighHipW[slot] else 0f
            val rOut = rigidDispFor(idx, solOutR)
            val rIn = rigidDispFor(idx, solInR)
            val rSq = rigidDispFor(idx, solSqR)

            val offOut = actualDisp(snapshotsOff.getValue("OneLegOut(R+0.75)"), idx)
            val onOut = actualDisp(snapshotsOn.getValue("OneLegOut(R+0.75)"), idx)
            val offIn = actualDisp(snapshotsOff.getValue("OneLegIn(R-0.30)"), idx)
            val onIn = actualDisp(snapshotsOn.getValue("OneLegIn(R-0.30)"), idx)
            val offSq = actualDisp(snapshotsOff.getValue("FullSqueeze"), idx)
            val onSq = actualDisp(snapshotsOn.getValue("FullSqueeze"), idx)

            fun pct(d: Float, r: Float) = if (r > 1e-4f) d / r * 100f else 0f
            println(
                "COMPARE %-20s w(OFF->ON)=%.3f->%.3f | oneOut=%.0f%%->%.0f%% oneIn=%.0f%%->%.0f%% fullSq=%.0f%%->%.0f%%".format(
                    name, wOff, wOn, pct(offOut, rOut), pct(onOut, rOut), pct(offIn, rIn), pct(onIn, rIn), pct(offSq, rSq), pct(onSq, rSq)
                )
            )
        }

        // Verify resting opposite leg stays calm during one-leg drag (no extra drift introduced by Beta ON)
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

        // Quantitative assertions proving the upper outer thigh now follows the femur sooner while Seam D stays pinned
        val w1AOn = cache.bodyIkUpperThighHipW[vertToSlot[idx1A]]
        val w1BOn = cache.bodyIkUpperThighHipW[vertToSlot[idx1B]]
        val w1COn = cache.bodyIkUpperThighHipW[vertToSlot[idx1C]]
        val w2AOn = cache.bodyIkUpperThighHipW[vertToSlot[idx2A]]
        assertTrue("1A_UpperOuterHip (beside VulvaTop) must follow smoothly with Beta ON (0.20..0.65), got $w1AOn", w1AOn in 0.20f..0.65f)
        assertTrue("1B_UpperOuterGroin (beside upper vulva) must follow femur strongly with Beta ON (>= 0.72), got $w1BOn", w1BOn >= 0.72f)
        assertTrue("Weight must ramp monotonically down the outer thigh (1A < 1B <= 1C <= 2A): $w1AOn, $w1BOn, $w1COn, $w2AOn",
            w1AOn < w1BOn && w1BOn <= w1COn + 1e-4f && w1COn <= w2AOn + 1e-4f)

        val on1BOutPct = actualDisp(snapshotsOn.getValue("OneLegOut(R+0.75)"), idx1B) / rigidDispFor(idx1B, solOutR)
        val on1BInPct = actualDisp(snapshotsOn.getValue("OneLegIn(R-0.30)"), idx1B) / rigidDispFor(idx1B, solInR)
        val on1BSqPct = actualDisp(snapshotsOn.getValue("FullSqueeze"), idx1B) / rigidDispFor(idx1B, solSqR)
        assertTrue("1B_UpperOuterGroin must follow >= 72% of rigid femur on one-leg outward drag, got ${on1BOutPct * 100f}%", on1BOutPct >= 0.72f)
        assertTrue("1B_UpperOuterGroin must follow >= 72% of rigid femur on one-leg inward drag, got ${on1BInPct * 100f}%", on1BInPct >= 0.72f)
        assertTrue("1B_UpperOuterGroin must follow >= 72% of rigid femur on full squeeze, got ${on1BSqPct * 100f}%", on1BSqPct >= 0.72f)
        assertEquals("3_SeamD_Collar must stay 100% pinned at full squeeze", 0f, actualDisp(snapshotsOn.getValue("FullSqueeze"), idx3Seam), 1e-5f)
    }
}
