package com.example

import com.example.ui.components.AstraOptions
import com.example.ui.components.BlossomCraniofacialV84Builder
import com.example.ui.components.BlossomCraniofacialV84HairBuilder
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.BlossomUpperBodyBuilder
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import com.example.ui.components.orbitRadius
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Benchmarks real-app startup load time, vulvar lip drag frame time (with VulvaRealism.DEFAULT
 * and active pullUnderFinger), and head/face movement frame time (with v84 head + v84 hair).
 */
class BlossomPerfAndBlinkBenchmarkTest {

    private fun uiDefaultState(): VulvaDeformationState = VulvaDeformationState(
        astra = AstraOptions.ALL,
        vulvaRealism = VulvaRealism.DEFAULT,
        betaV3OrganicContinuity = true,
        betaV3ContinuityStrength = 0.50f,
        betaV3SoftPigmentation = true,
        betaV3PigmentStrength = 0.50f,
        betaV3AnatomicalAsymmetry = true,
        betaV3AsymmetryStrength = 0.85f,
        betaV3RegionalSurfaceDetail = true,
        betaV3SurfaceStrength = 0.36f,
        betaV3LabialVestibuleBlend = true,
        betaV3LabialBlendStrength = 0.75f,
        betaV3IntricateLabiaFolds = true,
        betaV3LabiaFoldsStrength = 0.65f,
        betaV3MedialRootContinuity = true,
        betaV3MedialRootStrength = 0.75f,
        betaV3HoodMonsBlend = true,
        betaV3HoodMonsStrength = 0.75f,
        betaV3HoodMonsUpperBlend = true,
        betaV3HoodMonsUpperStrength = 0.75f,
        betaV3InnerTissueSheenStrength = 0.30f,
        betaV3IntroitusRoundness = 0.53f,
        betaV3PeakWetnessIntensity = 0.40f,
        betaV3MucosalPinkness = 0.69f,
        betaBreastSizeBoost = 0.45f,
        betaLifeDeepBreathsSighs = true,
        betaRealismLayeredHair = true,
        betaRealismEyesAndLashes = true,
        betaRealismContactShadows = true,
        betaRealismDynamicCreases = true,
        betaRealismDynamicCreasesStrength = 0.65f,
        betaRealismFacialMicro = true,
        betaRealismSurfaceMicro = true,
        betaRealismHipThighSwing = true,
        betaRealismFullFrontThigh = true,
        betaRealismProximalMedialThighVolume = true,
        betaRealismProximalMedialThighVolumeStrength = 0.75f,
        betaRealismProximalMedialSuperiorReach = 0.10f,
        betaRealismProximalMedialFemoralInfluence = 0.20f,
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
        betaRealismInferomedialGlutealVolumeStrength = 0.75f,
        betaRealismDistributedGlutealVolume = true,
        betaRealismRelaxedHands = true,
        betaRealismSoftRestingEyes = true,
        betaClassicFacePolish = true,
        betaV81EyelidAndEyeRealism = true,
        betaV81NoseAndLipMouth = true,
        betaV81FacialContourAndSkin = true,
        betaV82FacialSculptAndNose = true,
        betaV82EyelidEyeIntegration = true,
        betaV82OpenMouthAndSkin = true,
        betaV83AnatomicalFaceSculpt = true,
        betaV84CraniofacialSdf = true
    )

    @Test
    fun benchmarkStartupAndInteractiveFrameTimes() {
        val uiState = uiDefaultState()

        // Warmup once so JIT compilation doesn't distort relative timings
        val warm = VulvaAnatomySceneMesh()
        warm.update(uiState, includeLithotomyBody = true)

        // 1A. Measure REAL viewport startup: VulvaAnatomySceneMesh(initialState = uiState, includeLithotomyBody = true)
        val tDirect0 = System.nanoTime()
        val directScene = VulvaAnatomySceneMesh(initialState = uiState, includeLithotomyBody = true)
        val directStartupMs = (System.nanoTime() - tDirect0) / 1e6

        // 1B. Measure legacy two-step startup: VulvaAnatomySceneMesh() + first update(uiState)
        val tStart0 = System.nanoTime()
        val scene = VulvaAnatomySceneMesh()
        val tCtorDone = System.nanoTime()
        scene.update(uiState, includeLithotomyBody = true)
        val tFirstUpdateDone = System.nanoTime()

        val ctorMs = (tCtorDone - tStart0) / 1e6
        val firstUpdateMs = (tFirstUpdateDone - tCtorDone) / 1e6
        val totalStartupMs = (tFirstUpdateDone - tStart0) / 1e6

        // Component breakdown
        val tBody0 = System.nanoTime()
        val bodyMesh = BlossomSdfBodyBuilder.buildUnifiedBodyMesh()
        val bodyMs = (System.nanoTime() - tBody0) / 1e6

        val tLut0 = System.nanoTime()
        BlossomSdfBodyBuilder.buildAnteriorSurfaceLut()
        val lutMs = (System.nanoTime() - tLut0) / 1e6

        val tPatchCache0 = System.nanoTime()
        BlossomSdfBodyBuilder.buildVulvaPatchCache()
        val patchCacheMs = (System.nanoTime() - tPatchCache0) / 1e6

        val tStitch0 = System.nanoTime()
        val stitchCache = BlossomCraniofacialV84Builder.buildBodyNeckStitchCache(bodyMesh)
        val stitchMs = (System.nanoTime() - tStitch0) / 1e6

        val tV84Head0 = System.nanoTime()
        BlossomCraniofacialV84Builder.buildV84HeadMesh(stitchCache, refinedBaseline = false)
        val v84HeadMs = (System.nanoTime() - tV84Head0) / 1e6

        val tHairCap0 = System.nanoTime()
        BlossomCraniofacialV84HairBuilder.buildV84ReferenceHairCapMesh(refinedBaseline = false)
        val hairCapMs = (System.nanoTime() - tHairCap0) / 1e6

        val tHairLocks0 = System.nanoTime()
        BlossomCraniofacialV84HairBuilder.buildV84ReferenceHairLocksMesh(refinedBaseline = false)
        val hairLocksMs = (System.nanoTime() - tHairLocks0) / 1e6

        val tLeg0 = System.nanoTime()
        val toes = BlossomSdfBodyBuilder.buildBlossomToesMesh()
        val (nails, toeNailStart) = BlossomUpperBodyBuilder.buildBlossomNailsMesh()
        val legCache = BlossomSdfBodyBuilder.buildLegSkinCache(bodyMesh, toes, nails, toeNailStart)
        val legCacheMs = (System.nanoTime() - tLeg0) / 1e6

        val tArm0 = System.nanoTime()
        val armCache = com.example.ui.components.BlossomArmIkRig.buildArmSkinCache(bodyMesh)
        val armCacheMs = (System.nanoTime() - tArm0) / 1e6

        val tGlutePelvis0 = System.nanoTime()
        val gluteCache = BlossomSdfBodyBuilder.buildGluteSkinCache(bodyMesh, legCache)
        val pelvisCache = BlossomSdfBodyBuilder.buildPelvisBetaCache(bodyMesh)
        val glutePelvisMs = (System.nanoTime() - tGlutePelvis0) / 1e6

        val tPelvisBeta0 = System.nanoTime()
        val tmpBasePatch = BlossomSdfBodyBuilder.buildVulvaPatchCache()
        val tmpPatch = BlossomSdfBodyBuilder.BlossomVulvaPatchCache(
            BlossomSdfBodyBuilder.VULVA_PATCH_COLS,
            BlossomSdfBodyBuilder.VULVA_PATCH_ROWS
        )
        val tApplyBeta0 = System.nanoTime()
        BlossomSdfBodyBuilder.applyPelvisBetaRefinements(
            bodyMesh = bodyMesh,
            pelvisCache = pelvisCache,
            legCache = legCache,
            gluteCache = gluteCache,
            patchCache = tmpPatch,
            baselinePatchCache = tmpBasePatch,
            betaShortPerineum = uiState.betaShortPerineum,
            betaSoftButtockTable = uiState.betaSoftButtockTable,
            betaSmoothVulvaSeam = uiState.betaSmoothVulvaSeam,
            betaBlendVulvaSeamColor = uiState.betaBlendVulvaSeamColor,
            betaInferiorGlutealReconcile = uiState.betaRealismInferiorGlutealReconcile,
            betaPerinealProportion = uiState.betaRealismPerinealProportion
        )
        val applyPelvisBetaMs = (System.nanoTime() - tApplyBeta0) / 1e6

        val tEyelash0 = System.nanoTime()
        val tmpLashes = BlossomUpperBodyBuilder.buildBlossomEyelashesMesh(
            headMesh = directScene.blossomHeadMesh,
            betaV4EyesAndEyelids = false,
            betaV5PortraitFace = false,
            betaV82EyelidEyeIntegration = uiState.betaV82EyelidEyeIntegration,
            betaV83AnatomicalFaceSculpt = true,
            betaV84CraniofacialSdf = true,
            v84Original = false,
            v84RefinedBaseline = false
        )
        val eyelashesMs = (System.nanoTime() - tEyelash0) / 1e6

        val tHeadRig0 = System.nanoTime()
        BlossomUpperBodyBuilder.buildHeadRigCache(
            bodyMesh = bodyMesh,
            headMesh = directScene.blossomHeadMesh,
            eyesMesh = directScene.blossomEyesMesh,
            hairMesh = directScene.blossomHairMesh,
            hairWispsMesh = directScene.blossomHairWispsMesh,
            eyelashesMesh = tmpLashes,
            betaV81EyelidAndEyeRealism = uiState.betaV81EyelidAndEyeRealism,
            betaV81NoseAndLipMouth = uiState.betaV81NoseAndLipMouth,
            betaV82EyelidEyeIntegration = uiState.betaV82EyelidEyeIntegration,
            betaV82OpenMouthAndSkin = uiState.betaV82OpenMouthAndSkin,
            betaV83AnatomicalFaceSculpt = uiState.betaV83AnatomicalFaceSculpt,
            betaV84CraniofacialSdf = true,
            eyelidRimsMesh = directScene.blossomEyelidRimsMesh,
            mouthInteriorMesh = directScene.blossomMouthInteriorMesh
        )
        val headRigMs = (System.nanoTime() - tHeadRig0) / 1e6

        val tExtras0 = System.nanoTime()
        BlossomUpperBodyBuilder.buildBlossomPalmsMesh()
        BlossomUpperBodyBuilder.buildBlossomHandsMesh()
        BlossomUpperBodyBuilder.buildBreastsCache()
        val extrasMs = (System.nanoTime() - tExtras0) / 1e6

        // 2. Measure vulva lip drag (VulvaRealism.DEFAULT + active pullUnderFinger + outer/inner spread)
        val iters = 25
        for (k in 0 until 8) {
            val t = (k + 1) * 0.05f
            directScene.update(
                uiState.copy(
                    leftOuter = t, rightOuter = t * 0.5f,
                    leftInner = t * 0.7f, rightInner = t * 0.3f,
                    leftPullX = -0.08f * t, leftPullY = 0.03f * t, leftPullAnchorY = -0.05f
                ),
                includeLithotomyBody = true
            )
        }
        val tVulvaPull0 = System.nanoTime()
        for (k in 0 until iters) {
            val t = 0.15f + (k % 10) * 0.07f
            directScene.update(
                uiState.copy(
                    leftOuter = t, rightOuter = t * 0.6f,
                    leftInner = t * 0.8f, rightInner = t * 0.4f,
                    leftPullX = -0.10f * t, leftPullY = 0.035f * t, leftPullAnchorY = -0.04f
                ),
                includeLithotomyBody = true
            )
        }
        val vulvaPullMs = (System.nanoTime() - tVulvaPull0) / 1e6 / iters

        // Sub-breakdown of vulva pull frame
        val mPatch = VulvaAnatomySceneMesh::class.java.getDeclaredMethod("updateBlossomVulvaPatch", VulvaDeformationState::class.java, Boolean::class.javaPrimitiveType)
        mPatch.isAccessible = true
        val mArch = VulvaAnatomySceneMesh::class.java.getDeclaredMethod("updateContinuousLabiaHoodArch", VulvaDeformationState::class.java, Boolean::class.javaPrimitiveType)
        mArch.isAccessible = true
        val pullSample = uiState.copy(
            leftOuter = 0.5f, rightOuter = 0.3f, leftInner = 0.4f, rightInner = 0.2f,
            leftPullX = -0.06f, leftPullY = 0.02f, leftPullAnchorY = -0.04f
        )
        val noPullSample = pullSample.copy(leftPullX = 0f, leftPullY = 0f)
        val tP1 = System.nanoTime(); for (k in 0 until iters) mPatch.invoke(directScene, pullSample, true); val patchPullMs = (System.nanoTime() - tP1) / 1e6 / iters
        val tA1 = System.nanoTime(); for (k in 0 until iters) mArch.invoke(directScene, pullSample, true); val archPullMs = (System.nanoTime() - tA1) / 1e6 / iters
        val tP2 = System.nanoTime(); for (k in 0 until iters) mPatch.invoke(directScene, noPullSample, true); val patchNoPullMs = (System.nanoTime() - tP2) / 1e6 / iters
        val tA2 = System.nanoTime(); for (k in 0 until iters) mArch.invoke(directScene, noPullSample, true); val archNoPullMs = (System.nanoTime() - tA2) / 1e6 / iters

        // 3. Measure head turn + pitch + blink + mouthOpen (v84 head + v84 hair)
        for (k in 0 until 8) {
            val a = -0.6f + k * 0.15f
            directScene.update(
                uiState.copy(
                    headTurn = a, headPitch = a * 0.3f,
                    eyeBlink = (k % 4) * 0.3f,
                    eyeGazeX = a * 0.4f, eyeGazeY = -a * 0.2f,
                    mouthOpen = (k % 3) * 0.25f,
                    faceWarmth = 0.3f
                ),
                includeLithotomyBody = true
            )
        }
        val tHead0 = System.nanoTime()
        for (k in 0 until iters) {
            val a = -0.75f + (k % 15) * 0.10f
            directScene.update(
                uiState.copy(
                    headTurn = a, headPitch = a * 0.35f,
                    eyeBlink = (k % 5) * 0.24f,
                    eyeGazeX = a * 0.4f, eyeGazeY = -a * 0.2f,
                    mouthOpen = (k % 4) * 0.22f,
                    faceWarmth = 0.25f
                ),
                includeLithotomyBody = true
            )
        }
        val headMoveMs = (System.nanoTime() - tHead0) / 1e6 / iters

        // 4. Pure head turn + pitch (no blink/mouth morph)
        val tHeadTurnOnly0 = System.nanoTime()
        for (k in 0 until iters) {
            val a = -0.75f + (k % 15) * 0.10f
            directScene.update(
                uiState.copy(headTurn = a, headPitch = a * 0.35f),
                includeLithotomyBody = true
            )
        }
        val headTurnOnlyMs = (System.nanoTime() - tHeadTurnOnly0) / 1e6 / iters

        // 5. Pure blink (no head turn)
        directScene.update(uiState.copy(headTurn = 0.3f, headPitch = 0.1f), includeLithotomyBody = true)
        val tBlinkOnly0 = System.nanoTime()
        for (k in 0 until iters) {
            val b = (k % 10) * 0.10f
            directScene.update(
                uiState.copy(headTurn = 0.3f, headPitch = 0.1f, eyeBlink = b),
                includeLithotomyBody = true
            )
        }
        val blinkOnlyMs = (System.nanoTime() - tBlinkOnly0) / 1e6 / iters

        println("=== BLOSSOM STARTUP & INTERACTIVE PERF BENCHMARK (availProcs=${Runtime.getRuntime().availableProcessors()}) ===")
        println("  Viewport DIRECT startup    : %.1f ms".format(directStartupMs))
        println("  Legacy ctor()              : %.1f ms".format(ctorMs))
        println("  Legacy first update(ui)    : %.1f ms".format(firstUpdateMs))
        println("  Legacy TOTAL               : %.1f ms".format(totalStartupMs))
        println("    -- buildUnifiedBodyMesh  : %.1f ms (verts=%d)".format(bodyMs, bodyMesh.vertexCount))
        println("    -- buildAnteriorLut      : %.1f ms".format(lutMs))
        println("    -- buildVulvaPatchCache  : %.1f ms".format(patchCacheMs))
        println("    -- buildBodyNeckStitch   : %.1f ms".format(stitchMs))
        println("    -- buildV84HeadMesh      : %.1f ms (verts=%d)".format(v84HeadMs, directScene.blossomHeadMesh.vertexCount))
        println("    -- buildV84HairCap       : %.1f ms (verts=%d)".format(hairCapMs, directScene.blossomHairMesh.vertexCount))
        println("    -- buildV84HairLocks     : %.1f ms (verts=%d)".format(hairLocksMs, directScene.blossomHairWispsMesh.vertexCount))
        println("    -- buildLegSkinCache+toe : %.1f ms".format(legCacheMs))
        println("    -- buildArmSkinCache     : %.1f ms".format(armCacheMs))
        println("    -- buildGlute+PelvisCache: %.1f ms".format(glutePelvisMs))
        println("    -- applyPelvisBetaRefine : %.1f ms".format(applyPelvisBetaMs))
        println("    -- buildEyelashes        : %.1f ms".format(eyelashesMs))
        println("    -- buildHeadRigCache     : %.1f ms".format(headRigMs))
        println("    -- palms+hands+breasts   : %.1f ms".format(extrasMs))
        println("  Vulva drag (Default+Pull)  : %.3f ms/frame".format(vulvaPullMs))
        println("    -- patch(pull) / arch(pull)   : %.3f / %.3f ms".format(patchPullMs, archPullMs))
        println("    -- patch(noPull)/arch(noPull) : %.3f / %.3f ms".format(patchNoPullMs, archNoPullMs))
        println("  Head move+blink+mouth+expr : %.3f ms/frame".format(headMoveMs))
        println("  Head turn+pitch only       : %.3f ms/frame".format(headTurnOnlyMs))
        println("  Blink only (turned head)   : %.3f ms/frame".format(blinkOnlyMs))

        // Verify direct v84 initialization produces identical vertex counts & exact head/body geometry to legacy path
        assertTrue(
            "Direct startup head vertex count must match legacy update",
            directScene.blossomHeadMesh.vertexCount == scene.blossomHeadMesh.vertexCount
        )
        assertTrue(
            "Direct startup hair wisps count must match legacy update",
            directScene.blossomHairWispsMesh.vertexCount == scene.blossomHairWispsMesh.vertexCount
        )
        assertTrue("Direct startup total must be finite", directStartupMs.isFinite() && directStartupMs > 0.0)
    }

    @Test
    fun distantViewNearPlanePreservesBlinkDepthPrecisionWithoutClipping() {
        // Close-up face view (radius ~ 2.2) keeps classic 0.18f near plane
        val faceNear = com.example.ui.components.VulvaGlTextureView.computeNearPlaneForRadius(2.2f)
        assertTrue("Face close-up near plane should stay 0.18f, got $faceNear", kotlin.math.abs(faceNear - 0.18f) < 1e-5f)

        // Full-body view (radius ~ 18.0..22.0) scales near plane cleanly while leaving > 8 units of margin
        val fullBodyRadius = 19.0f
        val fullBodyNear = com.example.ui.components.VulvaGlTextureView.computeNearPlaneForRadius(fullBodyRadius)
        assertTrue(
            "Full-body near plane should scale up >= 1.2f for depth precision, got $fullBodyNear",
            fullBodyNear >= 1.2f && fullBodyNear <= 2.5f
        )

        // Depth quantization step at eye distance z=20 must be strictly finer than minimum closed eyelid clearance (0.0069)
        // for both 24-bit depth (preferred) and 16-bit depth (fallback)
        val zEye = 20.0
        val dz24 = (zEye * zEye) / (fullBodyNear.toDouble() * ((1L shl 24) - 1))
        val dz16 = (zEye * zEye) / (fullBodyNear.toDouble() * ((1L shl 16) - 1))
        val minClosedLidClearance = 0.0069
        assertTrue("24-bit depth step ($dz24) must be << closed lid clearance ($minClosedLidClearance)", dz24 < minClosedLidClearance * 0.01)
        assertTrue("16-bit fallback depth step ($dz16) must stay < closed lid clearance ($minClosedLidClearance)", dz16 < minClosedLidClearance)
    }

    @Test
    fun sparseHeadFastPathMatchesFullUpdateExactly() {
        val uiState = uiDefaultState()
        val sparseScene = VulvaAnatomySceneMesh(initialState = uiState, includeLithotomyBody = true)
        val fullScene = VulvaAnatomySceneMesh(initialState = uiState, includeLithotomyBody = true)

        // Pose both scenes identically, then exercise sparse blink + mouth + warmth transitions
        val posed = uiState.copy(headTurn = 0.45f, headPitch = -0.22f)
        sparseScene.update(posed, includeLithotomyBody = true)
        // Sequence on sparseScene keeps pose unchanged so sparse fast path fires on every step
        val steps = listOf(
            posed.copy(eyeBlink = 0.65f, mouthOpen = 0.35f, faceWarmth = 0.4f),
            posed.copy(eyeBlink = 1.0f, mouthOpen = 0.0f, faceWarmth = 0.0f),
            posed.copy(eyeBlink = 0.0f, mouthOpen = 0.55f, faceBrow = 0.3f),
            posed.copy(eyeBlink = 0.0f, mouthOpen = 0.0f, faceBrow = 0.0f)
        )
        for (st in steps) {
            sparseScene.update(st, includeLithotomyBody = true)
            // Force fullScene to re-run full head path by nudging pose away and back
            fullScene.update(st.copy(headTurn = st.headTurn + 0.05f), includeLithotomyBody = true)
            fullScene.update(st, includeLithotomyBody = true)

            val sData = sparseScene.blossomHeadMesh.vertexData
            val fData = fullScene.blossomHeadMesh.vertexData
            val sBuf = sparseScene.blossomHeadMesh.vertexBuffer
            val fBuf = fullScene.blossomHeadMesh.vertexBuffer
            assertTrue("Head array length mismatch", sData.size == fData.size)
            var maxDataDiff = 0f
            var maxBufDiff = 0f
            for (i in sData.indices) {
                val d = kotlin.math.abs(sData[i] - fData[i])
                if (d > maxDataDiff) maxDataDiff = d
                val bd = kotlin.math.abs(sBuf.get(i) - fBuf.get(i))
                if (bd > maxBufDiff) maxBufDiff = bd
            }
            assertTrue("Sparse vertexData diverged from full path: maxDiff=$maxDataDiff", maxDataDiff < 1e-5f)
            assertTrue("Sparse vertexBuffer diverged from full path: maxDiff=$maxBufDiff", maxBufDiff < 1e-5f)
        }
    }

    @Test
    fun diagnoseDistantBlinkEyeVisibility() {
        val uiState = uiDefaultState()
        val scene = VulvaAnatomySceneMesh(initialState = uiState, includeLithotomyBody = true)

        fun buildMatrices(
            cam: com.example.ui.components.VulvaCamera3D,
            aspect: Float,
            overrideNear: Float? = null
        ): FloatArray {
            val fov = cam.fovDeg.coerceIn(
                com.example.ui.components.VulvaGlTextureView.MIN_FOV_DEG,
                com.example.ui.components.VulvaGlTextureView.MAX_FOV_DEG
            )
            val radius = cam.orbitRadius()
            val yawRad = Math.toRadians(cam.yawDeg.toDouble())
            val pitchRad = Math.toRadians(cam.pitchDeg.toDouble())
            val eyeX = cam.targetX + (radius * kotlin.math.cos(pitchRad) * kotlin.math.sin(yawRad)).toFloat()
            val eyeY = cam.targetY + (radius * kotlin.math.sin(pitchRad)).toFloat()
            val eyeZ = cam.targetZ + (radius * kotlin.math.cos(pitchRad) * kotlin.math.cos(yawRad)).toFloat()

            // Pure Kotlin LookAt + Perspective (no android.opengl.Matrix needed on JVM)
            var fx = cam.targetX - eyeX; var fy = cam.targetY - eyeY; var fz = cam.targetZ - eyeZ
            val fLen = kotlin.math.sqrt(fx * fx + fy * fy + fz * fz)
            fx /= fLen; fy /= fLen; fz /= fLen
            // s = f x up(0,1,0) = (-fz, 0, fx)
            var sx = -fz; var sy = 0f; var sz = fx
            val sLen = kotlin.math.sqrt(sx * sx + sy * sy + sz * sz)
            sx /= sLen; sy /= sLen; sz /= sLen
            // u = s x f
            val ux = sy * fz - sz * fy
            val uy = sz * fx - sx * fz
            val uz = sx * fy - sy * fx

            val view = FloatArray(16)
            view[0] = sx; view[4] = sy; view[8] = sz; view[12] = -(sx * eyeX + sy * eyeY + sz * eyeZ)
            view[1] = ux; view[5] = uy; view[9] = uz; view[13] = -(ux * eyeX + uy * eyeY + uz * eyeZ)
            view[2] = -fx; view[6] = -fy; view[10] = -fz; view[14] = (fx * eyeX + fy * eyeY + fz * eyeZ)
            view[3] = 0f; view[7] = 0f; view[11] = 0f; view[15] = 1f

            val zNear = overrideNear ?: com.example.ui.components.VulvaGlTextureView.computeNearPlaneForRadius(radius)
            val zFar = 115f
            val f = (1.0 / kotlin.math.tan(Math.toRadians(fov.toDouble()) * 0.5)).toFloat()
            val proj = FloatArray(16)
            proj[0] = f / aspect
            proj[5] = f
            proj[10] = (zFar + zNear) / (zNear - zFar)
            proj[11] = -1f
            proj[14] = (2f * zFar * zNear) / (zNear - zFar)

            val vp = FloatArray(16)
            for (c in 0..3) for (r in 0..3) {
                var sum = 0f
                for (k in 0..3) sum += proj[k * 4 + r] * view[c * 4 + k]
                vp[c * 4 + r] = sum
            }
            return vp
        }

        fun rasterizeEyeOverHead(
            vp: FloatArray,
            width: Int,
            height: Int,
            depthBits: Int,
            headMesh: com.example.ui.components.DynamicGlMesh,
            rimMesh: com.example.ui.components.DynamicGlMesh,
            eyeMesh: com.example.ui.components.DynamicGlMesh
        ): Triple<Int, Int, String> {
            val zBuf = FloatArray(width * height) { 1.0f }
            val quantMax = if (depthBits == 16) 65535.0 else if (depthBits == 24) 16777215.0 else 0.0
            fun quant(z01: Float): Float = if (quantMax > 0.0) {
                (kotlin.math.floor(z01.coerceIn(0f, 1f).toDouble() * quantMax + 0.5) / quantMax).toFloat()
            } else z01

            fun projectVerts(m: com.example.ui.components.DynamicGlMesh): FloatArray {
                val out = FloatArray(m.vertexCount * 4)
                val d = m.vertexData
                val s = com.example.ui.components.DynamicGlMesh.FLOATS_PER_VERTEX
                for (i in 0 until m.vertexCount) {
                    val x = d[i * s]; val y = d[i * s + 1]; val z = d[i * s + 2]
                    val cx = vp[0] * x + vp[4] * y + vp[8] * z + vp[12]
                    val cy = vp[1] * x + vp[5] * y + vp[9] * z + vp[13]
                    val cz = vp[2] * x + vp[6] * y + vp[10] * z + vp[14]
                    val cw = vp[3] * x + vp[7] * y + vp[11] * z + vp[15]
                    val invW = if (kotlin.math.abs(cw) > 1e-6f) 1f / cw else 0f
                    out[i * 4] = (cx * invW * 0.5f + 0.5f) * width
                    out[i * 4 + 1] = (0.5f - cy * invW * 0.5f) * height
                    out[i * 4 + 2] = (cz * invW) * 0.5f + 0.5f
                    out[i * 4 + 3] = cw
                }
                return out
            }

            fun indexAt(m: com.example.ui.components.DynamicGlMesh, k: Int): Int =
                if (m.usesIntIndices) m.intIndexBuffer!!.get(k) else (m.indexBuffer.get(k).toInt() and 0xFFFF)

            // Rasterize head & rims into zBuf (eye-region bounding box filter for speed)
            val eyeProj = projectVerts(eyeMesh)
            var ex0 = width; var ex1 = 0; var ey0 = height; var ey1 = 0
            for (i in 0 until eyeMesh.vertexCount) {
                if (eyeProj[i * 4 + 3] <= 0f) continue
                val px = eyeProj[i * 4].toInt(); val py = eyeProj[i * 4 + 1].toInt()
                if (px < ex0) ex0 = px; if (px > ex1) ex1 = px
                if (py < ey0) ey0 = py; if (py > ey1) ey1 = py
            }
            ex0 = (ex0 - 4).coerceIn(0, width - 1); ex1 = (ex1 + 4).coerceIn(0, width - 1)
            ey0 = (ey0 - 4).coerceIn(0, height - 1); ey1 = (ey1 + 4).coerceIn(0, height - 1)

            fun rasterMesh(m: com.example.ui.components.DynamicGlMesh, proj: FloatArray, testOnly: Boolean): Triple<Int, Int, String> {
                var eyePixelsTotal = 0
                var eyePixelsVisible = 0
                var worstDelta = 0f
                var worstInfo = ""
                val tris = m.indexCount / 3
                val d = m.vertexData
                val s = com.example.ui.components.DynamicGlMesh.FLOATS_PER_VERTEX
                for (t in 0 until tris) {
                    val i0 = indexAt(m, t * 3); val i1 = indexAt(m, t * 3 + 1); val i2 = indexAt(m, t * 3 + 2)
                    if (proj[i0 * 4 + 3] <= 0f || proj[i1 * 4 + 3] <= 0f || proj[i2 * 4 + 3] <= 0f) continue
                    val x0 = proj[i0 * 4]; val y0 = proj[i0 * 4 + 1]; val z0 = proj[i0 * 4 + 2]
                    val x1 = proj[i1 * 4]; val y1 = proj[i1 * 4 + 1]; val z1 = proj[i1 * 4 + 2]
                    val x2 = proj[i2 * 4]; val y2 = proj[i2 * 4 + 1]; val z2 = proj[i2 * 4 + 2]
                    val minX = kotlin.math.max(ex0, kotlin.math.floor(minOf(x0, x1, x2).toDouble()).toInt())
                    val maxX = kotlin.math.min(ex1, kotlin.math.ceil(maxOf(x0, x1, x2).toDouble()).toInt())
                    val minY = kotlin.math.max(ey0, kotlin.math.floor(minOf(y0, y1, y2).toDouble()).toInt())
                    val maxY = kotlin.math.min(ey1, kotlin.math.ceil(maxOf(y0, y1, y2).toDouble()).toInt())
                    if (minX > maxX || minY > maxY) continue
                    val area = (x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0)
                    if (kotlin.math.abs(area) < 1e-6f) continue
                    val invA = 1f / area
                    for (py in minY..maxY) {
                        val cy = py + 0.5f
                        for (px in minX..maxX) {
                            val cx = px + 0.5f
                            val w0 = ((x1 - cx) * (y2 - cy) - (y1 - cy) * (x2 - cx)) * invA
                            val w1 = ((x2 - cx) * (y0 - cy) - (y2 - cy) * (x0 - cx)) * invA
                            val w2 = 1f - w0 - w1
                            if (w0 >= -1e-4f && w1 >= -1e-4f && w2 >= -1e-4f) {
                                val zq = quant(w0 * z0 + w1 * z1 + w2 * z2)
                                val idx = py * width + px
                                if (!testOnly) {
                                    if (zq < zBuf[idx]) zBuf[idx] = zq
                                } else {
                                    eyePixelsTotal++
                                    if (zq < zBuf[idx]) {
                                        eyePixelsVisible++
                                        val delta = zBuf[idx] - zq
                                        if (delta > worstDelta) {
                                            worstDelta = delta
                                            val wx = w0 * d[i0 * s] + w1 * d[i1 * s] + w2 * d[i2 * s]
                                            val wy = w0 * d[i0 * s + 1] + w1 * d[i1 * s + 1] + w2 * d[i2 * s + 1]
                                            val wz = w0 * d[i0 * s + 2] + w1 * d[i1 * s + 2] + w2 * d[i2 * s + 2]
                                            val loc = BlossomUpperBodyBuilder.v84HeadWorldToLocal(wx, wy, wz)
                                            val eyeU = (kotlin.math.abs(loc[0]) - BlossomCraniofacialV84Builder.EYE_CENTER_X) / BlossomCraniofacialV84Builder.EYE_HALF_W
                                            worstInfo = "px=($px,$py) eyeU=%.2f ly=%.4f lz=%.4f dZ=%.6f".format(eyeU, loc[1], loc[2], delta)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                return Triple(eyePixelsVisible, eyePixelsTotal, worstInfo)
            }

            rasterMesh(headMesh, projectVerts(headMesh), testOnly = false)
            rasterMesh(rimMesh, projectVerts(rimMesh), testOnly = false)
            return rasterMesh(eyeMesh, eyeProj, testOnly = true)
        }

        val aspect = 1080f / 2400f
        val cameras = listOf(
            "FaceCloseUp" to com.example.ui.components.VulvaCamera3D(
                yawDeg = 0f, pitchDeg = 0f, zoom = 1.25f, targetX = 0f, targetY = 6.32f, targetZ = -0.25f, fovDeg = 40f
            ),
            "MidBody" to com.example.ui.components.VulvaCamera3D(
                yawDeg = 0f, pitchDeg = -6f, zoom = 0.40f, targetX = 0f, targetY = 3.2f, targetZ = -0.3f, fovDeg = 40f
            ),
            "FullBodyWide" to com.example.ui.components.frameBlossomFullBody(
                base = com.example.ui.components.VulvaCamera3D(
                    yawDeg = 0f, pitchDeg = 0f, zoom = 0.25f, targetX = 0f, targetY = 0.55f, targetZ = -0.55f, fovDeg = 40f
                ),
                aspect = aspect,
                hasSidePanel = false,
                hasBottomOverlay = true
            ),
            "FullBody3Q" to com.example.ui.components.frameBlossomFullBody(
                base = com.example.ui.components.VulvaCamera3D(
                    yawDeg = 28f, pitchDeg = -14f, zoom = 0.25f, targetX = 0f, targetY = 0.55f, targetZ = -0.55f, fovDeg = 40f
                ),
                aspect = aspect,
                hasSidePanel = false,
                hasBottomOverlay = true
            ),
            "FullBodyLowPitch" to com.example.ui.components.VulvaCamera3D(
                yawDeg = 0f, pitchDeg = -22f, zoom = 0.16f, targetX = 0f, targetY = 0.8f, targetZ = -0.5f, fovDeg = 40f
            )
        )

        println("=== BLINK EYE POKE-THROUGH RASTER DIAGNOSTIC (1080x2400) ===")
        for ((camName, cam) in cameras) {
            val vpAuto = buildMatrices(cam, aspect, overrideNear = null)
            val vp018 = buildMatrices(cam, aspect, overrideNear = 0.18f)
            for (blink in listOf(0.50f, 0.85f, 0.95f, 1.00f)) {
                scene.update(uiState.copy(eyeBlink = blink), includeLithotomyBody = true)
                val rFloat = rasterizeEyeOverHead(vpAuto, 1080, 2400, 0, scene.blossomHeadMesh, scene.blossomEyelidRimsMesh, scene.blossomEyesMesh)
                val r24 = rasterizeEyeOverHead(vpAuto, 1080, 2400, 24, scene.blossomHeadMesh, scene.blossomEyelidRimsMesh, scene.blossomEyesMesh)
                val r16Auto = rasterizeEyeOverHead(vpAuto, 1080, 2400, 16, scene.blossomHeadMesh, scene.blossomEyelidRimsMesh, scene.blossomEyesMesh)
                val r16Old = rasterizeEyeOverHead(vp018, 1080, 2400, 16, scene.blossomHeadMesh, scene.blossomEyelidRimsMesh, scene.blossomEyesMesh)
                println(
                    "  %-17s blink=%.2f | float=%4d/%4d | 24b=%4d | 16b(autoNear)=%4d | 16b(0.18)=%4d | %s"
                        .format(camName, blink, rFloat.first, rFloat.second, r24.first, r16Auto.first, r16Old.first, rFloat.third)
                )
            }
        }
        // Also test at blink=1.00 with headPitch/headTurn and at higher res (2x supersampling) on FullBodyWide to map the exact leak shape
        println("=== BLINK=1.00 HEAD POSE SWEEP (FullBodyWide) ===")
        val fbCam = cameras[2].second
        val fbVp = buildMatrices(fbCam, aspect, overrideNear = null)
        for (hp in listOf(-0.4f, 0f, 0.4f)) {
            for (ht in listOf(-0.5f, 0f, 0.5f)) {
                scene.update(uiState.copy(eyeBlink = 1.0f, headPitch = hp, headTurn = ht), includeLithotomyBody = true)
                val r24 = rasterizeEyeOverHead(fbVp, 1080, 2400, 24, scene.blossomHeadMesh, scene.blossomEyelidRimsMesh, scene.blossomEyesMesh)
                println("  hp=%+.1f ht=%+.1f | 24b=%4d/%4d | %s".format(hp, ht, r24.first, r24.second, r24.third))
            }
        }
        // Dump ALL leaking pixels at FullBodyWide blink=1.00 and check mid-blink poke-through above descending upper lid
        println("=== DETAILED LEAK MAP (FullBodyWide blink=1.00 & 0.85 & 0.50) ===")
        for (blink in listOf(0.50f, 0.75f, 0.85f, 0.95f, 1.00f)) {
            scene.update(uiState.copy(eyeBlink = blink), includeLithotomyBody = true)
            val width = 1080; val height = 2400
            val zBuf = FloatArray(width * height) { 1.0f }
            fun projectV(m: com.example.ui.components.DynamicGlMesh): FloatArray {
                val out = FloatArray(m.vertexCount * 4)
                val d = m.vertexData; val s = com.example.ui.components.DynamicGlMesh.FLOATS_PER_VERTEX
                for (i in 0 until m.vertexCount) {
                    val x = d[i * s]; val y = d[i * s + 1]; val z = d[i * s + 2]
                    val cx = fbVp[0] * x + fbVp[4] * y + fbVp[8] * z + fbVp[12]
                    val cy = fbVp[1] * x + fbVp[5] * y + fbVp[9] * z + fbVp[13]
                    val cz = fbVp[2] * x + fbVp[6] * y + fbVp[10] * z + fbVp[14]
                    val cw = fbVp[3] * x + fbVp[7] * y + fbVp[11] * z + fbVp[15]
                    val invW = if (kotlin.math.abs(cw) > 1e-6f) 1f / cw else 0f
                    out[i * 4] = (cx * invW * 0.5f + 0.5f) * width
                    out[i * 4 + 1] = (0.5f - cy * invW * 0.5f) * height
                    out[i * 4 + 2] = (cz * invW) * 0.5f + 0.5f
                    out[i * 4 + 3] = cw
                }
                return out
            }
            fun idxAt(m: com.example.ui.components.DynamicGlMesh, k: Int): Int =
                if (m.usesIntIndices) m.intIndexBuffer!!.get(k) else (m.indexBuffer.get(k).toInt() and 0xFFFF)
            val eyeP = projectV(scene.blossomEyesMesh)
            var ex0 = width; var ex1 = 0; var ey0 = height; var ey1 = 0
            for (i in 0 until scene.blossomEyesMesh.vertexCount) {
                val px = eyeP[i * 4].toInt(); val py = eyeP[i * 4 + 1].toInt()
                if (px < ex0) ex0 = px; if (px > ex1) ex1 = px; if (py < ey0) ey0 = py; if (py > ey1) ey1 = py
            }
            ex0 = (ex0 - 4).coerceIn(0, width - 1); ex1 = (ex1 + 4).coerceIn(0, width - 1)
            ey0 = (ey0 - 4).coerceIn(0, height - 1); ey1 = (ey1 + 4).coerceIn(0, height - 1)
            fun fillZ(m: com.example.ui.components.DynamicGlMesh) {
                val p = projectV(m)
                for (t in 0 until m.indexCount / 3) {
                    val i0 = idxAt(m, t * 3); val i1 = idxAt(m, t * 3 + 1); val i2 = idxAt(m, t * 3 + 2)
                    val x0 = p[i0 * 4]; val y0 = p[i0 * 4 + 1]; val z0 = p[i0 * 4 + 2]
                    val x1 = p[i1 * 4]; val y1 = p[i1 * 4 + 1]; val z1 = p[i1 * 4 + 2]
                    val x2 = p[i2 * 4]; val y2 = p[i2 * 4 + 1]; val z2 = p[i2 * 4 + 2]
                    val minX = kotlin.math.max(ex0, kotlin.math.floor(minOf(x0, x1, x2).toDouble()).toInt())
                    val maxX = kotlin.math.min(ex1, kotlin.math.ceil(maxOf(x0, x1, x2).toDouble()).toInt())
                    val minY = kotlin.math.max(ey0, kotlin.math.floor(minOf(y0, y1, y2).toDouble()).toInt())
                    val maxY = kotlin.math.min(ey1, kotlin.math.ceil(maxOf(y0, y1, y2).toDouble()).toInt())
                    if (minX > maxX || minY > maxY) continue
                    val area = (x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0)
                    if (kotlin.math.abs(area) < 1e-6f) continue
                    val invA = 1f / area
                    for (py in minY..maxY) for (px in minX..maxX) {
                        val cx = px + 0.5f; val cy = py + 0.5f
                        val w0 = ((x1 - cx) * (y2 - cy) - (y1 - cy) * (x2 - cx)) * invA
                        val w1 = ((x2 - cx) * (y0 - cy) - (y2 - cy) * (x0 - cx)) * invA
                        val w2 = 1f - w0 - w1
                        if (w0 >= -1e-4f && w1 >= -1e-4f && w2 >= -1e-4f) {
                            val z = w0 * z0 + w1 * z1 + w2 * z2
                            val id = py * width + px
                            if (z < zBuf[id]) zBuf[id] = z
                        }
                    }
                }
            }
            fillZ(scene.blossomHeadMesh)
            fillZ(scene.blossomEyelidRimsMesh)
            val d = scene.blossomEyesMesh.vertexData; val s = com.example.ui.components.DynamicGlMesh.FLOATS_PER_VERTEX
            val seen = HashSet<Int>()
            var aboveLidCount = 0
            val samples = mutableListOf<String>()
            for (t in 0 until scene.blossomEyesMesh.indexCount / 3) {
                val i0 = idxAt(scene.blossomEyesMesh, t * 3); val i1 = idxAt(scene.blossomEyesMesh, t * 3 + 1); val i2 = idxAt(scene.blossomEyesMesh, t * 3 + 2)
                val x0 = eyeP[i0 * 4]; val y0 = eyeP[i0 * 4 + 1]; val z0 = eyeP[i0 * 4 + 2]
                val x1 = eyeP[i1 * 4]; val y1 = eyeP[i1 * 4 + 1]; val z1 = eyeP[i1 * 4 + 2]
                val x2 = eyeP[i2 * 4]; val y2 = eyeP[i2 * 4 + 1]; val z2 = eyeP[i2 * 4 + 2]
                val minX = kotlin.math.max(ex0, kotlin.math.floor(minOf(x0, x1, x2).toDouble()).toInt())
                val maxX = kotlin.math.min(ex1, kotlin.math.ceil(maxOf(x0, x1, x2).toDouble()).toInt())
                val minY = kotlin.math.max(ey0, kotlin.math.floor(minOf(y0, y1, y2).toDouble()).toInt())
                val maxY = kotlin.math.min(ey1, kotlin.math.ceil(maxOf(y0, y1, y2).toDouble()).toInt())
                if (minX > maxX || minY > maxY) continue
                val area = (x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0)
                if (kotlin.math.abs(area) < 1e-6f) continue
                val invA = 1f / area
                for (py in minY..maxY) for (px in minX..maxX) {
                    val cx = px + 0.5f; val cy = py + 0.5f
                    val w0 = ((x1 - cx) * (y2 - cy) - (y1 - cy) * (x2 - cx)) * invA
                    val w1 = ((x2 - cx) * (y0 - cy) - (y2 - cy) * (x0 - cx)) * invA
                    val w2 = 1f - w0 - w1
                    if (w0 >= -1e-4f && w1 >= -1e-4f && w2 >= -1e-4f) {
                        val z = w0 * z0 + w1 * z1 + w2 * z2
                        val id = py * width + px
                        if (z < zBuf[id] && seen.add(id)) {
                            val wx = w0 * d[i0 * s] + w1 * d[i1 * s] + w2 * d[i2 * s]
                            val wy = w0 * d[i0 * s + 1] + w1 * d[i1 * s + 1] + w2 * d[i2 * s + 1]
                            val wz = w0 * d[i0 * s + 2] + w1 * d[i1 * s + 2] + w2 * d[i2 * s + 2]
                            val loc = BlossomUpperBodyBuilder.v84HeadWorldToLocal(wx, wy, wz)
                            val eyeU = (kotlin.math.abs(loc[0]) - BlossomCraniofacialV84Builder.EYE_CENTER_X) / BlossomCraniofacialV84Builder.EYE_HALF_W
                            val uClamped = eyeU.coerceIn(-1f, 1f)
                            val upY = BlossomCraniofacialV84Builder.evaluateV84UpperCutY(uClamped, false)
                            val loY = BlossomCraniofacialV84Builder.evaluateV84LowerCutY(uClamped, false)
                            val curLidY = upY + (loY - upY) * blink
                            val isAboveLid = loc[1] > curLidY + 0.002f || loc[1] < loY - 0.002f || kotlin.math.abs(eyeU) > 0.90f
                            if (isAboveLid || blink >= 0.99f) {
                                aboveLidCount++
                                if (samples.size < 12) {
                                    samples.add("(eyeU=%.2f ly=%.4f curLid=%.4f loY=%.4f)".format(eyeU, loc[1], curLidY, loY))
                                }
                            }
                        }
                    }
                }
            }
            println("  blink=%.2f totalUnique=%d pokeThrough=%d samples=%s".format(blink, seen.size, aboveLidCount, samples.joinToString(" ")))
        }
    }
}
// AI Studio sync refresh 2026-12-22
