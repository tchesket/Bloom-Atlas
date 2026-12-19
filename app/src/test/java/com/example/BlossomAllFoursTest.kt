package com.example

import com.example.ui.components.AstraOptions
import com.example.ui.components.BlossomPelvicFrame
import com.example.ui.components.BlossomSpinePose
import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomCameraProjector
import com.example.ui.components.BlossomCanalToyBuilder
import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomTouchHitResolver
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaCamera3D
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class BlossomAllFoursTest {

    private fun dist(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val dz = bz - az
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    @Test
    fun allFoursTableBasisIsExactOrthonormal() {
        val upLen = sqrt(
            BlossomBodyBuilder.ALL_FOURS_UP_Y * BlossomBodyBuilder.ALL_FOURS_UP_Y +
                BlossomBodyBuilder.ALL_FOURS_UP_Z * BlossomBodyBuilder.ALL_FOURS_UP_Z
        )
        val fwdLen = sqrt(
            BlossomBodyBuilder.ALL_FOURS_FWD_Y * BlossomBodyBuilder.ALL_FOURS_FWD_Y +
                BlossomBodyBuilder.ALL_FOURS_FWD_Z * BlossomBodyBuilder.ALL_FOURS_FWD_Z
        )
        val dot = BlossomBodyBuilder.ALL_FOURS_UP_Y * BlossomBodyBuilder.ALL_FOURS_FWD_Y +
            BlossomBodyBuilder.ALL_FOURS_UP_Z * BlossomBodyBuilder.ALL_FOURS_FWD_Z

        assertEquals(1f, upLen, 1e-4f)
        assertEquals(1f, fwdLen, 1e-4f)
        assertEquals(0f, dot, 1e-4f)
        // Table plane slope matches tangent: z(y + fwdY) - z(y) == fwdZ
        val z0 = BlossomBodyBuilder.allFoursTableSurfaceZ(0f)
        val z1 = BlossomBodyBuilder.allFoursTableSurfaceZ(BlossomBodyBuilder.ALL_FOURS_FWD_Y)
        assertEquals(BlossomBodyBuilder.ALL_FOURS_FWD_Z, z1 - z0, 1e-4f)
    }

    @Test
    fun allFoursLegsPreserveBoneLengthsStayOnTableAndRespondToSpread() {
        val restPair = BlossomLegIkRig.solveLegPairIk(
            leftSpread = 0f,
            rightSpread = 0f,
            leftKneeShift = 0f,
            rightKneeShift = 0f,
            allFoursMode = true
        )
        assertTrue(restPair.isAllFours)
        assertTrue(restPair.left.isAllFours)
        assertTrue(restPair.right.isAllFours)

        for (sol in listOf(restPair.left, restPair.right)) {
            val femurLen = dist(sol.hip.x, sol.hip.y, sol.hip.z, sol.knee.x, sol.knee.y, sol.knee.z)
            val shinLen = dist(sol.knee.x, sol.knee.y, sol.knee.z, sol.ankle.x, sol.ankle.y, sol.ankle.z)
            assertEquals("Femur length drift in all fours", sol.femurLength, femurLen, 0.02f)
            assertEquals("Shin length drift in all fours", sol.shinLength, shinLen, 0.02f)

            // Knee and ankle rest flush above the table (Z < tableSurfaceZ because -Z is UP in all fours)
            val tableKneeZ = BlossomBodyBuilder.allFoursTableSurfaceZ(sol.knee.y)
            val tableAnkleZ = BlossomBodyBuilder.allFoursTableSurfaceZ(sol.ankle.y)
            assertTrue("Knee should sit near table surface", abs(sol.knee.z - (tableKneeZ - 0.42f)) < 0.15f)
            assertTrue("Ankle should sit near table surface", abs(sol.ankle.z - (tableAnkleZ - 0.18f)) < 0.15f)
            assertTrue("Ankle must extend behind knee (toward -Y)", sol.ankle.y < sol.knee.y - 2.0f)
        }

        val narrow = BlossomLegIkRig.solveLegPairIk(
            leftSpread = -1f, // beyond clamp; must clamp safely without crossing midline
            rightSpread = -1f,
            leftKneeShift = 0f,
            rightKneeShift = 0f,
            allFoursMode = true
        )
        val wide = BlossomLegIkRig.solveLegPairIk(
            leftSpread = 1f,
            rightSpread = 1f,
            leftKneeShift = 0f,
            rightKneeShift = 0f,
            allFoursMode = true
        )
        assertTrue("Left knee must stay strictly on left side (x < -0.5)", narrow.left.knee.x < -0.5f)
        assertTrue("Right knee must stay strictly on right side (x > 0.5)", narrow.right.knee.x > 0.5f)
        assertTrue("Wide stance widens knees beyond rest", abs(wide.left.knee.x) > abs(restPair.left.knee.x) + 0.25f)
        assertTrue("Narrow stance narrows knees inside rest", abs(narrow.left.knee.x) < abs(restPair.left.knee.x) - 0.15f)
    }

    @Test
    fun allFoursSupportArmsPreserveBoneLengthsAndPlantPalmsOnTable() {
        for (side in floatArrayOf(-1f, +1f)) {
            val sol = BlossomArmIkRig.solveAllFoursSupportArm(side)
            assertTrue(sol.isAllFours)
            val upperLen = dist(sol.shoulder.x, sol.shoulder.y, sol.shoulder.z, sol.elbow.x, sol.elbow.y, sol.elbow.z)
            val forearmLen = dist(sol.elbow.x, sol.elbow.y, sol.elbow.z, sol.wrist.x, sol.wrist.y, sol.wrist.z)
            assertEquals("Upper arm length drift in all fours", BlossomArmIkRig.UPPER_ARM_LEN, upperLen, 0.02f)
            assertEquals("Forearm length drift in all fours", BlossomArmIkRig.FOREARM_LEN, forearmLen, 0.02f)

            val tableWristZ = BlossomBodyBuilder.allFoursTableSurfaceZ(sol.wrist.y)
            assertTrue("Wrist should sit right above table", abs(sol.wrist.z - (tableWristZ - 0.125f)) < 0.05f)
            // Elbow bends backward toward hips (elbow.y < shoulder.y and elbow.y < wrist.y)
            assertTrue("Elbow should point back toward hips", sol.elbow.y < sol.shoulder.y && sol.elbow.y < sol.wrist.y)
            // Fingers point forward along table (+Y) and dorsal hand faces UP (-Z)
            assertTrue("Fingers should point forward along table", sol.poseHand.axisY.y > 0.85f)
            assertTrue("Dorsal hand should face upward (-Z)", sol.poseHand.axisZ.z < -0.85f)
        }
    }

    @Test
    fun allFoursExamCameraProjectsVulvaUpsideDownAndMapsDragsIntuitively() {
        val examCam = VulvaCamera3D(
            yawDeg = 0f,
            pitchDeg = -24f,
            zoom = 0.88f,
            targetY = -0.18f,
            targetZ = 0.04f,
            allFours = true
        )
        val projector = BlossomCameraProjector(examCam, aspect = 0.9f)
        val deform = VulvaDeformationState(allFoursMode = true)

        val perineumPt = VulvaAnatomySceneMesh.computeLandmark3D("ext_perineum", deform)
        val introitusPt = VulvaAnatomySceneMesh.computeLandmark3D("ext_introitus", deform)
        val hoodPt = VulvaAnatomySceneMesh.computeLandmark3D("ext_hood", deform)
        val monsPt = VulvaAnatomySceneMesh.computeLandmark3D("ext_mons", deform)

        val sPerineum = projector.projectUnclamped(perineumPt[0], perineumPt[1], perineumPt[2])
        val sIntroitus = projector.projectUnclamped(introitusPt[0], introitusPt[1], introitusPt[2])
        val sHood = projector.projectUnclamped(hoodPt[0], hoodPt[1], hoodPt[2])
        val sMons = projector.projectUnclamped(monsPt[0], monsPt[1], monsPt[2])

        assertNotNull(sPerineum)
        assertNotNull(sIntroitus)
        assertNotNull(sHood)
        assertNotNull(sMons)
        // Screen Y increases downward: Perineum/Anus MUST be above Introitus, above Clitoral Hood, above Mons (upside down!)
        assertTrue("Perineum should appear above introitus in All Fours (periY=${sPerineum!!.y}, introY=${sIntroitus!!.y})", sPerineum.y < sIntroitus.y)
        assertTrue("Introitus should appear above clitoral hood in All Fours (introY=${sIntroitus.y}, hoodY=${sHood!!.y})", sIntroitus.y < sHood.y)
        assertTrue("Clitoral hood should appear above mons pubis in All Fours (hoodY=${sHood.y}, monsY=${sMons!!.y})", sHood.y < sMons.y)

        // Vulva touch frame should automatically invert drag directions cleanly:
        // dragging screen-down (+dy) over the upside-down clitoral hood -> negative local dyNorm -> positive dHood!
        val vFrame = BlossomTouchHitResolver.buildProjectedVulvaFrame(projector, deform)
        assertNotNull(vFrame)
        val downwardDragLocal = vFrame!!.screenDeltaToLocalDelta(0f, +0.10f)
        assertTrue(
            "Dragging downward on upside-down clitoral hood should produce negative local dyNorm (retract hood), got ${downwardDragLocal.y}",
            downwardDragLocal.y < -0.05f
        )
        // Dragging outward toward screen-right (+dx) on screen-right side (local x < 0.5) -> negative dxNorm -> positive pull on leftOuter
        val rightwardDragLocal = vFrame.screenDeltaToLocalDelta(+0.10f, 0f)
        assertTrue(
            "Dragging screen-right in rear view should map to negative local dxNorm, got ${rightwardDragLocal.x}",
            rightwardDragLocal.x < -0.05f
        )
    }

    @Test
    fun spineKeepsHipAxesAndSupportsFixedWithSmoothLumbarBend() {
        val base = VulvaDeformationState(allFoursMode = true, astra = AstraOptions(articulateSpine = true))
        assertEquals(null, BlossomSpinePose.from(base.copy(allFoursMode = false)))
        assertEquals(null, BlossomSpinePose.from(base.copy(astra = AstraOptions())))
        val f = FloatArray(4)
        for (state in listOf(base, base.copy(betaRealismUpperThighPivot = true), base.copy(betaRealismFullFrontThigh = true))) {
            val pose = BlossomSpinePose.from(state)!!
            val pair = BlossomLegIkRig.solveLegPairIk(
                0f, 0f, 0f, 0f, useFullFrontThigh = state.betaRealismFullFrontThigh,
                useUpperThighPivot = state.betaRealismUpperThighPivot, allFoursMode = true
            )
            for (side in listOf(pair.left, pair.right)) {
                val hip = side.hip
                assertEquals(hip.y, pose.y(hip.y, hip.z), 1e-6f)
                assertEquals(hip.z, pose.z(hip.y, hip.z), 1e-6f)
                assertTrue(pose.z(-0.5f, -0.6f) < -0.78f)
            }
            // Project the mid-trunk onto the inclined support plane. Its load
            // line must lie between the bilateral knee and hand contacts.
            fun along(y: Float, z: Float) =
                y * BlossomBodyBuilder.ALL_FOURS_FWD_Y + z * BlossomBodyBuilder.ALL_FOURS_FWD_Z
            val knee = pair.left.knee
            val wrist = BlossomArmIkRig.solveAllFoursSupportArm(-1f).wrist
            pose.writeFrame(f, 0, 2.0f, 1f)
            val center = along(f[0] * 2f + f[1] * 0.65f + f[2], f[1] * 2f - f[0] * 0.65f + f[3])
            val rear = along(knee.y, knee.z)
            val front = along(wrist.y, wrist.z)
            assertTrue((center - rear) / (front - rear) in 0.15f..0.85f)
            // Trace posterior and abdominal profiles through the lumbar bend.
            for (z in listOf(-1.4f, -0.6f, 0.3f)) {
                var prev = Float.NEGATIVE_INFINITY
                for (k in 0..340) {
                    val y = k * 0.01f
                    pose.writeFrame(f, 0, y, 1f)
                    val next = f[0] * y - f[1] * z + f[2]
                    assertTrue("profile folds at y=$y z=$z", next > prev)
                    assertEquals(1f, f[0] * f[0] + f[1] * f[1], 1e-5f)
                    prev = next
                }
                assertTrue(f.contentEquals(floatArrayOf(1f, 0f, 0f, 0f)))
            }
        }
    }

    @Test
    fun articulatedBodyFollowsPelvicFrameAndExcludesSupports() {
        val state = VulvaDeformationState(allFoursMode = true, astra = AstraOptions.ALL.copy(pelvicAlignment = false), betaRealismFullFrontThigh = true)
        val scene = VulvaAnatomySceneMesh()
        scene.update(state, includeLithotomyBody = true)
        val pose = BlossomSpinePose.from(state)!!
        val frames = pose.bodyFrames(scene)
        val bind = scene.blossomBodyBindHoleData
        var moved = 0
        var abdomen = 0
        for (i in frames.indices step 4) {
            val y = bind[i+1] * 1.02f - 0.06f
            val z = bind[i+2]
            val dz = frames[i+1] * y + (frames[i] - 1f) * z + frames[i+3]
            assertTrue(dz.isFinite())
            if (y < -2.2f || y > 3.2f || abs(bind[i] * 0.64f) > 1.95f) assertEquals(0f, dz, 1e-6f)
            if (y in -0.9f..0.2f && z < -0.85f && dz < -0.15f) moved++
            if (y in 1.1f..1.9f && z > 0f && dz > 0.07f) abdomen++
        }
        assertTrue("pelvis=$moved abdomen=$abdomen", moved > 50 && abdomen > 30)
        val cam = BlossomCameraProjector(VulvaCamera3D(allFours = true, pitchDeg = -24f), 0.9f)
        val center = BlossomTouchHitResolver.buildProjectedVulvaFrame(cam, state)!!.center
        val label = VulvaAnatomySceneMesh.computeLandmark3D("ext_mons", state)
        assertEquals(pose.y(0.72f, 0.28f), label[1], 1e-6f)
        assertEquals(pose.z(0.72f, 0.28f), label[2], 1e-6f)
        val expected = cam.projectUnclamped(0f, pose.y(0.04f, 0.12f), pose.z(0.04f, 0.12f))!!
        assertEquals(expected.y, center.y, 1e-6f)
    }

    @Test
    fun pelvicAlignmentPreservesLandmarkSpacingAndTracksSurfacePicking() {
        val base = VulvaDeformationState(astra = AstraOptions.ALL, betaRealismFullFrontThigh = true)
        assertEquals(null, BlossomPelvicFrame.from(base))
        val old = base.copy(astra = base.astra.copy(pelvicAlignment = false))
        for (part in listOf("ext_hood", "ext_introitus", "ext_perineum", "ext_mons")) {
            assertTrue(VulvaAnatomySceneMesh.computeLandmark3D(part, base)
                .contentEquals(VulvaAnatomySceneMesh.computeLandmark3D(part, old)))
        }
        for (spinal in listOf(true, false)) {
            val state = base.copy(allFoursMode = true, astra = base.astra.copy(articulateSpine = spinal))
            val frame = BlossomPelvicFrame.from(state)!!
            val spine = BlossomSpinePose.from(state)
            val reference = state.copy(astra = state.astra.copy(pelvicAlignment = false))
            val points = listOf(-0.714f to -0.419f, -0.21f to -0.10f, 0.055f to -0.04f, 0.254f to 0.11f)
            for ((y, z) in points) {
                val pt = frame.surface(0f, y, z)
                assertEquals(frame.y(y, z), pt[1], 1e-6f)
                assertEquals(frame.z(y, z), pt[2], 1e-6f)
                val before = spine?.y(y, z) ?: y
                assertTrue("caudal shift at $y", pt[1] < before - 0.04f)
                val dy = pt[1] - frame.y(0.254f, 0.11f)
                val dz = pt[2] - frame.z(0.254f, 0.11f)
                assertEquals((y - 0.254f).let { it * it } + (z - 0.11f).let { it * it }, dy*dy + dz*dz, 1e-5f)
            }
            val intro = VulvaAnatomySceneMesh.computeLandmark3D("ext_introitus", state)
            assertEquals(frame.y(-0.21f, -0.10f), intro[1], 1e-6f)
            assertEquals(frame.z(-0.21f, -0.10f), intro[2], 1e-6f)
            assertEquals(spinal, BlossomPelvicFrame.from(reference) != null)
            for (yaw in listOf(0f, -40f, 40f)) {
                val cam = BlossomCameraProjector(VulvaCamera3D(yawDeg = yaw, allFours = true, pitchDeg = -24f), 0.9f)
                val hit = BlossomTouchHitResolver.buildProjectedVulvaFrame(cam, state)!!
                val center = cam.projectUnclamped(frame.surface(0f, 0.04f, 0.12f))!!
                assertEquals(center.x, hit.center.x, 1e-6f)
                assertEquals(center.y, hit.center.y, 1e-6f)
            }
        }
        assertEquals(0f, BlossomPelvicFrame.weight(1.5f, 0f, 0f), 0f)
        assertEquals(0f, BlossomPelvicFrame.weight(0f, 2f, 0f), 0f)
        assertEquals(0f, BlossomPelvicFrame.weight(0f, -0.5f, -1.4f), 0f)
    }

    @Test
    fun sceneMeshUpdatesCleanlyInAllFoursAndRestoresSupineBitIdentically() {
        val scene = VulvaAnatomySceneMesh()
        val supineState = VulvaDeformationState(allFoursMode = false, astra = AstraOptions(unloadAllFours = true))
        scene.update(supineState, includeLithotomyBody = true)
        val supineDrape = scene.blossomDrapeMeshes.first()
        val supineBodySnapshot = scene.blossomBodyMesh.vertexData.copyOf()

        // Switch to All Fours with active vulva spread, hood lift, items, and bra
        val allFoursState = supineState.copy(
            leftOuter = 0.55f,
            rightOuter = 0.55f,
            leftInner = 0.60f,
            rightInner = 0.60f,
            hoodRetract = 0.45f,
            leftLegSpread = 0.30f,
            rightLegSpread = 0.30f,
            showButtPlug = true,
            canalToy = BlossomCanalToyBuilder.VIBRATOR,
            canalToyInsert = 0.65f,
            showBra = true,
            allFoursMode = true
        )
        scene.update(allFoursState, includeLithotomyBody = true)

        assertFalse("Exam cushion should swap to all-fours table mesh", scene.blossomDrapeMeshes.first() === supineDrape)
        assertAllVerticesFinite("blossomBodyMesh", scene.blossomBodyMesh)
        assertAllVerticesFinite("blossomBreastsMesh", scene.blossomBreastsMesh)
        assertAllVerticesFinite("allFoursTableMesh", scene.blossomDrapeMeshes.first())

        // Switch back to supine and confirm drape swaps back cleanly and mesh remains finite
        scene.update(supineState, includeLithotomyBody = true)
        assertSame("Switching back to supine should restore original exam cushion", supineDrape, scene.blossomDrapeMeshes.first())
        assertEquals(supineBodySnapshot.size, scene.blossomBodyMesh.vertexData.size)
        var maxDiff = 0f
        for (i in supineBodySnapshot.indices) {
            val d = abs(supineBodySnapshot[i] - scene.blossomBodyMesh.vertexData[i])
            if (d > maxDiff) maxDiff = d
        }
        assertTrue("Supine body mesh should restore cleanly after All Fours round-trip (maxDiff=$maxDiff)", maxDiff < 1e-4f)
    }

    @Test
    fun mattressReleaseRestoresPosteriorDepthOnlyOffTheTable() {
        val scene = VulvaAnatomySceneMesh()
        val mesh = scene.blossomBodyMesh
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val supine = VulvaDeformationState()
        val legacy = supine.copy(allFoursMode = true)
        val released = legacy.copy(astra = AstraOptions(unloadAllFours = true))
        fun snapshot(state: VulvaDeformationState): FloatArray {
            scene.update(state, includeLithotomyBody = true)
            return mesh.vertexData.copyOf()
        }
        val original = snapshot(supine)
        assertTrue(original.contentEquals(snapshot(supine.copy(astra = released.astra))))
        val compressed = snapshot(legacy)
        val free = snapshot(released)
        assertAllVerticesFinite("unloaded", mesh)
        var hips = 0
        var back = 0
        var peak = 0f
        for (i in original.indices step stride) {
            val y = original[i + 1]
            val dz = compressed[i + 2] - free[i + 2]
            if (abs(original[i]) < 1.3f && dz > 0.025f) {
                if (y in -0.95f..0.15f) hips++
                if (y in 0.3f..4.5f) back++
            }
            peak = maxOf(peak, abs(dz))
        }
        val stats = "hip vertices=$hips, back vertices=$back, peak depth change=$peak"
        println(stats)
        assertTrue(stats, hips > 30 && back > 30 && peak < 0.5f)
        assertTrue("switch off restores legacy pose", compressed.contentEquals(snapshot(legacy)))
        assertTrue("switch on is repeatable", free.contentEquals(snapshot(released)))
        assertTrue("return to On Back", original.contentEquals(snapshot(supine)))
    }

    @Test
    fun hipContoursFollowSpreadAndRestoreThePreviousUpload() {
        val scene = VulvaAnatomySceneMesh()
        val mesh = scene.blossomBodyMesh
        val bind = scene.blossomBodyBindHoleData
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val base = VulvaDeformationState(
            astra = AstraOptions.ALL.copy(flexedHips = false),
            betaRealismFullFrontThigh = true, betaRealismCoreMaskSmoothAndGluteCurve = true,
            betaRealismInferomedialGlutealVolume = true, betaRealismDistributedGlutealVolume = true,
            betaRealismProximalMedialThighVolume = true, betaRealismJointVolumePreservation = true
        )
        // Astra geometry is composed into the upload, leaving the IK input reusable.
        fun upload(state: VulvaDeformationState): FloatArray {
            scene.update(state, includeLithotomyBody = true)
            return FloatArray(mesh.vertexData.size).also { mesh.vertexBuffer.duplicate().get(it) }
        }
        val original = upload(base)
        assertTrue(original.contentEquals(upload(base.copy(astra = AstraOptions.ALL))))
        // Compare identical transition histories. The baseline foot rig has a
        // first-pose vs return-to-rest difference below the ankles.
        val spreads = listOf(-0.38f, 0f, 0.55f)
        for (spread in spreads) upload(base.copy(allFoursMode = true, leftLegSpread = spread, rightLegSpread = spread))
        val controlReturn = upload(base)
        for (spread in spreads) {
            val old = base.copy(allFoursMode = true, leftLegSpread = spread, rightLegSpread = spread)
            val next = old.copy(astra = AstraOptions.ALL)
            val before = upload(old)
            val after = upload(next)
            val frames = BlossomSpinePose.from(next)!!.bodyFrames(scene)
            var left = 0
            var right = 0
            var thigh = 0
            for (v in 0 until mesh.vertexCount) {
                val i = v * stride
                val k = v * 4
                val y = bind[k + 1] * 1.02f - 0.06f
                val z = bind[k + 2]
                val dy = after[i + 1] - before[i + 1]
                val dz = after[i + 2] - before[i + 2]
                val depth = -(frames[k + 1] * dy + frames[k] * dz)
                assertTrue(depth.isFinite() && abs(depth) < 0.35f)
                if (y < -2f || y > 1.1f || z > 0.35f) assertEquals(0f, depth, 1e-6f)
                if (y in -0.85f..0f && depth > 0.10f) {
                    if (bind[k] < 0f) left++ else right++
                }
                if (y in -1.55f..-1.05f && dy < -0.025f) thigh++
            }
            assertTrue("spread=$spread left=$left right=$right thigh=$thigh", left > 30 && right > 30 && thigh > 10)
            assertTrue("off restores previous upload", before.contentEquals(upload(old)))
            assertTrue("repeatable without drift", after.contentEquals(upload(next)))
        }
        val returned = upload(base)
        assertTrue("On Back matches the full disabled round trip", controlReturn.contentEquals(returned))
        for (v in 0 until mesh.vertexCount) {
            val y = bind[v * 4 + 1] * 1.02f - 0.06f
            if (y in -2.2f..1.5f) {
                for (j in 0..5) assertEquals(original[v * stride + j], returned[v * stride + j], 0f)
            }
        }
    }

    @Test
    fun allFoursSingleBreastDragDoesNotAccumulateOrGrowGeometry() {
        val scene = VulvaAnatomySceneMesh()
        val baseAllFours = VulvaDeformationState(allFoursMode = true)
        scene.update(baseAllFours, includeLithotomyBody = true)

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val totalVerts = scene.blossomBreastsMesh.vertexCount
        val halfVerts = totalVerts / 2
        val initialBreasts = scene.blossomBreastsMesh.vertexData.copyOf()

        // Drag ONLY the left breast across 40 consecutive frames; right breast MUST stay completely unchanged!
        for (step in 1..40) {
            val sx = (step / 40f) * 0.85f
            val sy = -(step / 40f) * 0.45f
            scene.update(
                baseAllFours.copy(leftBreastX = sx, leftBreastY = sy),
                includeLithotomyBody = true
            )
            val data = scene.blossomBreastsMesh.vertexData
            for (v in halfVerts until totalVerts) {
                val o = v * stride
                for (c in 0..2) {
                    val diff = abs(data[o + c] - initialBreasts[o + c])
                    assertTrue(
                        "Untouched right breast vertex $v coord $c drifted by $diff at step $step (runaway growth bug!)",
                        diff < 1e-5f
                    )
                }
            }
        }

        // Release back to (0, 0) and drag ONLY the right breast for 40 frames; left breast MUST stay unchanged!
        scene.update(baseAllFours, includeLithotomyBody = true)
        val afterLeftRelease = scene.blossomBreastsMesh.vertexData.copyOf()
        var maxReleaseDiff = 0f
        for (v in 0 until totalVerts) {
            val o = v * stride
            for (c in 0..2) {
                val d = abs(afterLeftRelease[o + c] - initialBreasts[o + c])
                if (d > maxReleaseDiff) maxReleaseDiff = d
            }
        }
        assertTrue("Breasts should return exactly to rest after drag release (maxDiff=$maxReleaseDiff)", maxReleaseDiff < 1e-4f)

        for (step in 1..40) {
            val sx = -(step / 40f) * 0.85f
            val sy = (step / 40f) * 0.45f
            scene.update(
                baseAllFours.copy(rightBreastX = sx, rightBreastY = sy),
                includeLithotomyBody = true
            )
            val data = scene.blossomBreastsMesh.vertexData
            for (v in 0 until halfVerts) {
                val o = v * stride
                for (c in 0..2) {
                    val diff = abs(data[o + c] - initialBreasts[o + c])
                    assertTrue(
                        "Untouched left breast vertex $v coord $c drifted by $diff at step $step (runaway growth bug!)",
                        diff < 1e-5f
                    )
                }
            }
        }
    }

    private fun assertAllVerticesFinite(label: String, mesh: DynamicGlMesh) {
        val data = mesh.vertexData
        for (i in 0 until mesh.vertexCount * DynamicGlMesh.FLOATS_PER_VERTEX) {
            assertTrue("Non-finite vertex float at $i in $label: ${data[i]}", data[i].isFinite())
        }
    }
}
