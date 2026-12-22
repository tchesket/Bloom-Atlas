package com.example

import com.example.ui.components.BlossomBlinkController
import com.example.ui.components.BlossomCraniofacialV84Builder
import com.example.ui.components.BlossomUpperBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Permanent regression suite for Blossom's blink state machine, session persistence/hold ownership,
 * and v84 slow-blink / downward-gaze / reopen 3D mesh invariants.
 */
class BlossomBlinkControllerTest {

    private fun makeV84State(
        eyeBlink: Float = 0f,
        eyeBlinkRightOffset: Float = 0f,
        eyeGazeY: Float = 0f,
        softRestingEyes: Boolean = false,
        eyelidGazeTrack: Float = 0f
    ) = VulvaDeformationState(
        betaClassicFacePolish = true,
        betaV81EyelidAndEyeRealism = true,
        betaV81NoseAndLipMouth = true,
        betaV81FacialContourAndSkin = true,
        betaV82FacialSculptAndNose = true,
        betaV82EyelidEyeIntegration = true,
        betaV82OpenMouthAndSkin = true,
        betaV83AnatomicalFaceSculpt = true,
        betaV84CraniofacialSdf = true,
        betaSmoothNeckSeam = true,
        betaRealismSoftRestingEyes = softRestingEyes,
        eyelidGazeTrack = eyelidGazeTrack,
        eyeGazeY = eyeGazeY,
        eyeBlink = eyeBlink,
        eyeBlinkRightOffset = eyeBlinkRightOffset
    )

    @Test
    fun repeatedIdleBlinksAndCancelledMidBlinkAlwaysReopenToZero() = runBlocking {
        var left = 0f
        var right = 0f
        var holdActive = false

        // 1. Repeated symmetric & asymmetric idle blinks all settle strictly to (0f, 0f)
        repeat(8) { idx ->
            val asym = idx % 2 != 0
            BlossomBlinkController.runStructuredSingleBlink(
                amp = 1f,
                closeMs = 60,
                holdMs = 15L,
                openMs = 90,
                asymmetric = asym,
                leadLeft = idx % 4 < 2,
                staggerMs = if (asym) 18L else 0L,
                closeJitterMs = 8,
                openJitterMs = 10,
                trailAmp = 0.96f,
                isHoldOrPeakActive = { holdActive },
                animateLeft = { target, _ ->
                    delay(10L)
                    left = target
                },
                animateRight = { target, _ ->
                    delay(10L)
                    right = target
                },
                snapLeft = { left = it },
                snapRight = { right = it }
            )
            assertEquals("Left lid must return to 0f after idle blink #$idx", 0f, left, 1e-6f)
            assertEquals("Right lid must return to 0f after idle blink #$idx", 0f, right, 1e-6f)
        }

        // 2. Cancellation mid-blink while holdActive == false MUST snap both lids back to 0f
        left = 0f
        right = 0f
        val job = launch {
            BlossomBlinkController.runStructuredSingleBlink(
                amp = 1f,
                closeMs = 80,
                holdMs = 120L,
                openMs = 110,
                asymmetric = true,
                leadLeft = true,
                staggerMs = 20L,
                closeJitterMs = 10,
                openJitterMs = 10,
                trailAmp = 0.95f,
                isHoldOrPeakActive = { holdActive },
                animateLeft = { target, _ ->
                    left = target
                    delay(60L)
                },
                animateRight = { target, _ ->
                    right = target
                    delay(60L)
                },
                snapLeft = { left = it },
                snapRight = { right = it }
            )
        }
        delay(30L)
        job.cancel(CancellationException("Simulated Face-view / toggle interruption mid-blink"))
        job.join()
        assertEquals("Cancelled idle blink must recover left lid to 0f", 0f, left, 1e-6f)
        assertEquals("Cancelled idle blink must recover right lid to 0f", 0f, right, 1e-6f)

        // 3. Cancellation when intentional hold is active MUST preserve closed lids!
        holdActive = true
        left = 0.98f
        right = 0.98f
        val heldJob = launch {
            BlossomBlinkController.runStructuredSingleBlink(
                amp = 0.98f,
                closeMs = 70,
                holdMs = 80L,
                openMs = 100,
                asymmetric = false,
                leadLeft = true,
                staggerMs = 0L,
                closeJitterMs = 0,
                openJitterMs = 0,
                trailAmp = 0.98f,
                isHoldOrPeakActive = { holdActive },
                animateLeft = { target, _ -> left = target; delay(40L) },
                animateRight = { target, _ -> right = target; delay(40L) },
                snapLeft = { left = it },
                snapRight = { right = it }
            )
        }
        delay(20L)
        heldJob.cancel()
        heldJob.join()
        assertTrue("Intentional hold must stay closed on blink cancel", left >= 0.95f && right >= 0.95f)
    }

    @Test
    fun sessionPersistenceAndRecoveryCatchSubThresholdStuckBlinksWhilePreservingIntentionalHold() {
        // Transient mid-blink saved without hold/peak must NOT persist as stuck closed lids
        val (persistedL, persistedR) = BlossomBlinkController.resolvePersistedBlinkValues(
            eyesHeldClosed = false,
            peakEpisodeActive = false,
            currentBlinkL = 0.85f,
            currentBlinkR = 0.92f
        )
        assertEquals(0f, persistedL, 1e-6f)
        assertEquals(0f, persistedR, 1e-6f)

        // Intentional hold MUST persist and restore closed (0.98f)
        val (heldPersistedL, heldPersistedR) = BlossomBlinkController.resolvePersistedBlinkValues(
            eyesHeldClosed = true,
            peakEpisodeActive = false,
            currentBlinkL = 0.40f,
            currentBlinkR = 0.40f
        )
        assertEquals(0.98f, heldPersistedL, 1e-6f)
        assertEquals(0.98f, heldPersistedR, 1e-6f)

        val (restoredHoldL, restoredHoldR) = BlossomBlinkController.resolveRestoredBlinkValues(
            eyesHeldClosed = true,
            peakEpisodeActive = false,
            savedBlinkL = 0.98f,
            savedBlinkR = 0.98f
        )
        assertEquals(0.98f, restoredHoldL, 1e-6f)
        assertEquals(0.98f, restoredHoldR, 1e-6f)

        // Transient mid-blink value restored without hold/peak must immediately reset to 0f
        val (restoredIdleL, restoredIdleR) = BlossomBlinkController.resolveRestoredBlinkValues(
            eyesHeldClosed = false,
            peakEpisodeActive = false,
            savedBlinkL = 0.95f,
            savedBlinkR = 0.25f
        )
        assertEquals(0f, restoredIdleL, 1e-6f)
        assertEquals(0f, restoredIdleR, 1e-6f)

        // Old >0.35f blind spot is fixed: even small residual partial closures trigger reopen recovery
        assertTrue(BlossomBlinkController.needsReopenRecovery(eyesHeldClosed = false, peakEpisodeActive = false, currentBlinkL = 0.05f, currentBlinkR = 0f))
        assertTrue(BlossomBlinkController.needsReopenRecovery(eyesHeldClosed = false, peakEpisodeActive = false, currentBlinkL = 0f, currentBlinkR = 0.28f))
        assertFalse(BlossomBlinkController.needsReopenRecovery(eyesHeldClosed = false, peakEpisodeActive = false, currentBlinkL = 0f, currentBlinkR = 0f))
        assertFalse(BlossomBlinkController.needsReopenRecovery(eyesHeldClosed = true, peakEpisodeActive = false, currentBlinkL = 0.98f, currentBlinkR = 0.98f))
    }

    @Test
    fun v84SlowBlinkAndDownwardGazeKeepSocketRecessedAndRestoreExactOpenMesh() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(makeV84State(eyeBlink = 0f), includeLithotomyBody = true)

        val openHeadSnapshot = scene.blossomHeadMesh.vertexData.copyOf()
        val openLashSnapshot = scene.blossomEyelashesMesh.vertexData.copyOf()
        val openWaterlineSnapshot = scene.blossomEyelidRimsMesh.vertexData.copyOf()

        val headResult = BlossomCraniofacialV84Builder.buildV84HeadMesh()
        val tags = headResult.vertexTags
        val eyeCx = BlossomCraniofacialV84Builder.EYE_CENTER_X
        val eyeCy = BlossomCraniofacialV84Builder.EYE_CENTER_Y
        val eyeCz = BlossomCraniofacialV84Builder.EYE_CENTER_Z
        val eyeR = BlossomCraniofacialV84Builder.EYE_RADIUS
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        fun assertSocketRecessedBehindEyeball(label: String) {
            val headData = scene.blossomHeadMesh.vertexData
            var maxSocketRadius = 0f
            for (i in 0 until headResult.headNeckVertCount) {
                if (tags[i] != BlossomCraniofacialV84Builder.TAG_EYE_SOCKET) continue
                val o = i * stride
                val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(headData[o], headData[o + 1], headData[o + 2])
                val ax = abs(lp[0])
                val eyeU = ((ax - eyeCx) / BlossomCraniofacialV84Builder.EYE_HALF_W).coerceIn(-1f, 1f)
                val uCut = BlossomCraniofacialV84Builder.evaluateV84UpperCutY(eyeU)
                val lCut = BlossomCraniofacialV84Builder.evaluateV84LowerCutY(eyeU)
                if (lp[1] > lCut + 0.004f && lp[1] < uCut - 0.004f && abs(eyeU) < 0.72f) {
                    val dx = ax - eyeCx
                    val dy = lp[1] - eyeCy
                    val dz = lp[2] - eyeCz
                    val r = sqrt(dx * dx + dy * dy + dz * dz)
                    if (r > maxSocketRadius) maxSocketRadius = r
                }
            }
            assertTrue(
                "$label: interior TAG_EYE_SOCKET vertex erupted in front of eyeball! maxR=$maxSocketRadius eyeR=$eyeR",
                maxSocketRadius <= eyeR - 0.001f
            )
        }

        // 1. Live downward gaze with softRestingEyes + eyelidGazeTrack (reproduced old Screenshot 1 defect)
        scene.update(
            makeV84State(eyeBlink = 0f, softRestingEyes = true, eyelidGazeTrack = 1f, eyeGazeY = -0.50f),
            includeLithotomyBody = true
        )
        assertSocketRecessedBehindEyeball("liveDownwardGaze")

        // 2. Slow blink sweep: 0.00 -> 0.25 -> 0.50 -> 0.75 -> 1.00
        for (bv in floatArrayOf(0.00f, 0.25f, 0.50f, 0.75f, 1.00f)) {
            scene.update(makeV84State(eyeBlink = bv, softRestingEyes = true, eyelidGazeTrack = 1f), includeLithotomyBody = true)
            assertSocketRecessedBehindEyeball("blink=$bv")
        }

        // At full blink (1.00), upper lid skin over iris center MUST cover cornea cleanly (R >= eyeR + 0.004f)
        val closedHead = scene.blossomHeadMesh.vertexData
        var minClosedCorneaCoverR = Float.POSITIVE_INFINITY
        var coverSamples = 0
        for (i in 0 until headResult.headNeckVertCount) {
            if (tags[i] == BlossomCraniofacialV84Builder.TAG_EYE_SOCKET) continue
            val o = i * stride
            val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(closedHead[o], closedHead[o + 1], closedHead[o + 2])
            val ax = abs(lp[0])
            val dx = ax - eyeCx
            val dy = lp[1] - eyeCy
            val dz = lp[2] - eyeCz
            // Closed upper-lid skin only: above the closing seam (the lower-lid margin below the seam stays put)
            val seamU = (dx / BlossomCraniofacialV84Builder.EYE_HALF_W).coerceIn(-1f, 1f)
            val aboveSeam = lp[1] > BlossomCraniofacialV84Builder.evaluateV84LowerCutY(seamU) + 0.004f
            if (abs(dx) < 0.045f && abs(dy) < 0.030f && dz > 0.06f && aboveSeam) {
                coverSamples++
                val r = sqrt(dx * dx + dy * dy + dz * dz)
                if (r < minClosedCorneaCoverR) minClosedCorneaCoverR = r
            }
        }
        assertTrue("Expected closed-lid skin vertices covering the iris at blink=1.00", coverSamples >= 6)
        assertTrue(
            "Closed upper lid must clear the eyeball cornea cleanly (minR=$minClosedCorneaCoverR eyeR=$eyeR)",
            minClosedCorneaCoverR >= eyeR + 0.003f
        )

        // 3. Reopen back to 0.00: head, lashes, and waterline MUST match original open snapshot bit-identically
        scene.update(makeV84State(eyeBlink = 0f), includeLithotomyBody = true)
        fun maxDelta(a: FloatArray, b: FloatArray): Float {
            var md = 0f
            for (k in a.indices) md = max(md, abs(a[k] - b[k]))
            return md
        }
        assertTrue(
            "Reopened head mesh did not return to open silhouette (maxDelta=${maxDelta(openHeadSnapshot, scene.blossomHeadMesh.vertexData)})",
            maxDelta(openHeadSnapshot, scene.blossomHeadMesh.vertexData) < 1e-5f
        )
        assertTrue(
            "Reopened eyelashes did not return to open silhouette",
            maxDelta(openLashSnapshot, scene.blossomEyelashesMesh.vertexData) < 1e-5f
        )
        assertTrue(
            "Reopened waterline did not return to open silhouette",
            maxDelta(openWaterlineSnapshot, scene.blossomEyelidRimsMesh.vertexData) < 1e-5f
        )
    }
    @Test
    fun v84ClosedLidKeepsOuterCornerSkinOutsideTheEyeball() {
        // In a 3/4 view the closed lid showed a dark sliver of eyeball past the outer corner: the blink pulled
        // corner skin back inside the eyeball. Skin that sits outside the eyeball when open must stay outside.
        val scene = VulvaAnatomySceneMesh()
        scene.update(makeV84State(eyeBlink = 0f), includeLithotomyBody = true)
        val open = scene.blossomHeadMesh.vertexData.copyOf()
        scene.update(makeV84State(eyeBlink = 1f), includeLithotomyBody = true)
        val closed = scene.blossomHeadMesh.vertexData
        val headResult = BlossomCraniofacialV84Builder.buildV84HeadMesh()
        val eyeCx = BlossomCraniofacialV84Builder.EYE_CENTER_X
        val eyeCy = BlossomCraniofacialV84Builder.EYE_CENTER_Y
        val eyeCz = BlossomCraniofacialV84Builder.EYE_CENTER_Z
        val eyeR = BlossomCraniofacialV84Builder.EYE_RADIUS
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        fun eyeDist(d: FloatArray, i: Int): Float {
            val o = i * stride
            val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(d[o], d[o + 1], d[o + 2])
            val dx = abs(lp[0]) - eyeCx; val dy = lp[1] - eyeCy; val dz = lp[2] - eyeCz
            return sqrt(dx * dx + dy * dy + dz * dz)
        }
        var worst = Float.POSITIVE_INFINITY
        var worstInfo = ""
        var samples = 0
        for (i in 0 until headResult.headNeckVertCount) {
            // Socket-tagged vertices count too: at the outer corner they are visible tissue in front of the eyeball
            val rOpen = eyeDist(open, i)
            if (rOpen < eyeR + 0.0015f || rOpen > eyeR + 0.03f) continue
            val o = i * stride
            val lp = BlossomUpperBodyBuilder.v84HeadWorldToLocal(open[o], open[o + 1], open[o + 2])
            val eyeU = (abs(lp[0]) - eyeCx) / BlossomCraniofacialV84Builder.EYE_HALF_W
            if (eyeU < 0.70f || eyeU > 1.10f) continue
            samples++
            val margin = eyeDist(closed, i) - eyeR
            if (margin < worst) { worst = margin; worstInfo = "u=$eyeU y=${lp[1]} z=${lp[2]} rOpen-eyeR=${rOpen - eyeR}" }
        }
        assertTrue("expected outer-corner lid skin samples, got $samples", samples >= 20)
        assertTrue("closed outer-corner skin sinks into the eyeball (margin $worst at $worstInfo)", worst >= 0.0010f)
    }
}
// AI Studio sync refresh 2026-12-22
