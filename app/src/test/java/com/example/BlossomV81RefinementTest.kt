package com.example

import com.example.ui.components.BlossomFaceHairV4Builder
import com.example.ui.components.BlossomUpperBodyBuilder
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaCamera3D
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaGlTextureView
import com.example.ui.components.cameraFovPerspectiveLabel
import com.example.ui.components.computeResponsiveCameraFraming
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.tan

class BlossomV81RefinementTest {

    private fun extractFloatSnapshot(mesh: DynamicGlMesh): FloatArray {
        val count = mesh.vertexCount * DynamicGlMesh.FLOATS_PER_VERTEX
        val out = FloatArray(count)
        val buf = mesh.vertexBuffer.duplicate()
        buf.position(0)
        buf.get(out)
        return out
    }

    private fun assertFiniteWithUnitNormals(mesh: DynamicGlMesh, label: String) {
        val data = extractFloatSnapshot(mesh)
        assertTrue("$label should have vertices", mesh.vertexCount > 0)
        for (i in 0 until mesh.vertexCount) {
            val base = i * DynamicGlMesh.FLOATS_PER_VERTEX
            for (k in 0 until DynamicGlMesh.FLOATS_PER_VERTEX) {
                assertTrue("$label vertex $i field $k must be finite", data[base + k].isFinite())
            }
            val nx = data[base + 3]
            val ny = data[base + 4]
            val nz = data[base + 5]
            val nLen = sqrt(nx * nx + ny * ny + nz * nz)
            assertTrue("$label vertex $i normal length $nLen should be ~1", nLen in 0.92f..1.08f)
        }
    }

    // -------------------------------------------------------------------------
    // 1. Camera & Viewport Refinement Tests
    // -------------------------------------------------------------------------

    @Test
    fun fovDistanceCompensationPreservesTargetPlaneFramingAcrossAllFovs() {
        assertEquals(1.0f, VulvaGlTextureView.fovDistanceCompensation(VulvaGlTextureView.DEFAULT_FOV_DEG), 1e-5f)
        assertTrue(
            "Telephoto FOV must pull camera back (factor > 1)",
            VulvaGlTextureView.fovDistanceCompensation(24f) > 1.5f
        )
        assertTrue(
            "Wide FOV must move camera closer (factor < 1)",
            VulvaGlTextureView.fovDistanceCompensation(64f) < 0.7f
        )

        val baseTanHalf = tan(Math.toRadians(VulvaGlTextureView.DEFAULT_FOV_DEG * 0.5))
        for (fov in listOf(22f, 28f, 35f, 40f, 50f, 58f, 68f)) {
            val comp = VulvaGlTextureView.fovDistanceCompensation(fov)
            val tanHalf = tan(Math.toRadians(fov * 0.5))
            // Projected vertical span at target plane is proportional to 1 / (distance * tan(fov/2)).
            // Keeping comp * tan(fov/2) == tan(40°/2) guarantees invariant framing size!
            assertEquals(
                "Target-plane framing must remain invariant at FOV=$fov",
                baseTanHalf,
                comp * tanHalf,
                1e-4
            )
        }

        // Clamping beyond bounds must hold safely
        assertEquals(
            VulvaGlTextureView.fovDistanceCompensation(VulvaGlTextureView.MIN_FOV_DEG),
            VulvaGlTextureView.fovDistanceCompensation(5f),
            1e-5f
        )
        assertEquals(
            VulvaGlTextureView.fovDistanceCompensation(VulvaGlTextureView.MAX_FOV_DEG),
            VulvaGlTextureView.fovDistanceCompensation(120f),
            1e-5f
        )
    }

    @Test
    fun cameraFovPerspectiveLabelMapsRangesClearly() {
        assertEquals("Telephoto", cameraFovPerspectiveLabel(25f))
        assertEquals("Portrait", cameraFovPerspectiveLabel(34f))
        assertEquals("Natural", cameraFovPerspectiveLabel(40f))
        assertEquals("Wide", cameraFovPerspectiveLabel(54f))
        assertEquals("Ultra-Wide", cameraFovPerspectiveLabel(64f))
    }

    @Test
    fun responsiveCameraFramingAccountsForViewportOrientationFoldablesAndOverlays() {
        val base = VulvaCamera3D(
            yawDeg = 0f,
            pitchDeg = 0f,
            zoom = 0.58f,
            targetX = 0f,
            targetY = 6.26f,
            targetZ = 0f,
            fovDeg = 46f
        )

        // Standard neutral aspect (~0.92) without overlays keeps framing unchanged
        val neutral = computeResponsiveCameraFraming(
            base = base,
            aspect = 0.92f,
            viewportWidthDp = 412f,
            hasFloatingPanelOpen = false,
            hasBottomOverlay = false
        )
        assertEquals(base.zoom, neutral.zoom, 1e-4f)
        assertEquals(0f, neutral.targetX, 1e-4f)
        assertEquals(base.targetY, neutral.targetY, 1e-4f)
        assertEquals("Responsive framing must never alter user FOV", base.fovDeg, neutral.fovDeg, 1e-5f)

        // Narrow tall portrait pulls back gently so width fits comfortably
        val narrowPortrait = computeResponsiveCameraFraming(
            base = base,
            aspect = 0.54f,
            viewportWidthDp = 360f,
            hasFloatingPanelOpen = false
        )
        assertTrue("Narrow portrait should reduce zoom slightly", narrowPortrait.zoom < base.zoom)

        // Wide landscape pulls back gently so vertical silhouette isn't cropped
        val landscape = computeResponsiveCameraFraming(
            base = base,
            aspect = 1.85f,
            viewportWidthDp = 820f,
            hasFloatingPanelOpen = false
        )
        assertTrue("Landscape should pull back zoom", landscape.zoom < base.zoom)

        // Unfolded foldable / tablet (>=600dp) applies comfort scale even at square aspect
        val foldable = computeResponsiveCameraFraming(
            base = base,
            aspect = 0.95f,
            viewportWidthDp = 700f,
            hasFloatingPanelOpen = false
        )
        assertTrue("Foldable width should apply comfort zoom margin", foldable.zoom < base.zoom)

        // Right-aligned floating panel on compact screen shifts targetX positive (moves subject slightly left)
        val withPanelCompact = computeResponsiveCameraFraming(
            base = base,
            aspect = 0.92f,
            viewportWidthDp = 412f,
            hasFloatingPanelOpen = true
        )
        assertTrue("Floating panel on compact phone should shift targetX", withPanelCompact.targetX > 0.05f)

        // Wide tablet (>=720dp) has ample room so panel does not shift targetX
        val withPanelWide = computeResponsiveCameraFraming(
            base = base,
            aspect = 1.40f,
            viewportWidthDp = 840f,
            hasFloatingPanelOpen = true
        )
        assertEquals(0f, withPanelWide.targetX, 1e-4f)

        // Bottom overlay shifts targetY slightly downward (raises subject above input bar)
        val withBottomOverlay = computeResponsiveCameraFraming(
            base = base,
            aspect = 0.92f,
            viewportWidthDp = 412f,
            hasFloatingPanelOpen = false,
            hasBottomOverlay = true
        )
        assertTrue("Bottom overlay should lower targetY", withBottomOverlay.targetY < base.targetY)
    }

    @Test
    fun viewportSessionStateDefaultsAndDisableAllBetaTogglesWorkProperly() {
        val session = BlossomViewportSessionState()
        assertEquals(0f, session.camTargetX, 1e-5f)
        assertEquals(VulvaGlTextureView.DEFAULT_FOV_DEG, session.cameraFovDeg, 1e-5f)
        assertTrue(session.responsiveCameraFraming)
        assertFalse(session.hasManualCameraAdjustment)
        assertFalse(session.showCameraSettings)
        assertTrue(session.betaV81EyelidAndEyeRealism)
        assertTrue(session.betaV81NoseAndLipMouth)
        assertTrue(session.betaV81FacialContourAndSkin)

        session.disableAllBetaToggles()
        assertFalse(session.betaV81EyelidAndEyeRealism)
        assertFalse(session.betaV81NoseAndLipMouth)
        assertFalse(session.betaV81FacialContourAndSkin)
    }

    // -------------------------------------------------------------------------
    // 2. Root-Cause Anatomical Surface Isolation (Hand-Over-Face Fix)
    // -------------------------------------------------------------------------

    @Test
    fun anatomicalSurfaceFlagsStrictlyIsolateHandsPalmsToesAndFacialLandmarks() {
        // Hands, palms, and toes must ALWAYS receive (0, 0, 0, 0) so they can never paint lips/nostrils/chest/pelvis
        val handOrPalmOrToe = VulvaGlTextureView.resolveMeshSurfaceFlags(
            isSkinPass = true,
            isHeadMesh = false,
            isEyelidRimMesh = false,
            isBodyMesh = false,
            isBreastsMesh = false,
            isPelvicVulvaMesh = false
        )
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 0f), handOrPalmOrToe, 1e-6f)

        // Head mesh gets headSurface (x=1) and headLandmarks (w=1), NOT torso or pelvis
        val headFlags = VulvaGlTextureView.resolveMeshSurfaceFlags(
            isSkinPass = true,
            isHeadMesh = true,
            isEyelidRimMesh = false,
            isBodyMesh = false,
            isBreastsMesh = false,
            isPelvicVulvaMesh = false
        )
        assertArrayEquals(floatArrayOf(1f, 0f, 0f, 1f), headFlags, 1e-6f)

        // Eyelid rim mesh gets headSurface (x=1) for facial skin velvet, but NOT headLandmarks (w=0)
        val eyelidFlags = VulvaGlTextureView.resolveMeshSurfaceFlags(
            isSkinPass = true,
            isHeadMesh = false,
            isEyelidRimMesh = true,
            isBodyMesh = false,
            isBreastsMesh = false,
            isPelvicVulvaMesh = false
        )
        assertArrayEquals(floatArrayOf(1f, 0f, 0f, 0f), eyelidFlags, 1e-6f)

        // Breasts receive torso/chest flag only
        val breastFlags = VulvaGlTextureView.resolveMeshSurfaceFlags(
            isSkinPass = true,
            isHeadMesh = false,
            isEyelidRimMesh = false,
            isBodyMesh = false,
            isBreastsMesh = true,
            isPelvicVulvaMesh = false
        )
        assertArrayEquals(floatArrayOf(0f, 1f, 0f, 0f), breastFlags, 1e-6f)

        // Main body mesh carries torso + pelvic continuity, never facial landmarks
        val bodyFlags = VulvaGlTextureView.resolveMeshSurfaceFlags(
            isSkinPass = true,
            isHeadMesh = false,
            isEyelidRimMesh = false,
            isBodyMesh = true,
            isBreastsMesh = false,
            isPelvicVulvaMesh = true
        )
        assertArrayEquals(floatArrayOf(0f, 1f, 1f, 0f), bodyFlags, 1e-6f)

        // Vulva / mucosa meshes carry pelvic flag only
        val vulvaFlags = VulvaGlTextureView.resolveMeshSurfaceFlags(
            isSkinPass = true,
            isHeadMesh = false,
            isEyelidRimMesh = false,
            isBodyMesh = false,
            isBreastsMesh = false,
            isPelvicVulvaMesh = true
        )
        assertArrayEquals(floatArrayOf(0f, 0f, 1f, 0f), vulvaFlags, 1e-6f)

        // Non-skin passes (hair, eyes, lashes, teeth) always receive zeroed flags
        val nonSkinFlags = VulvaGlTextureView.resolveMeshSurfaceFlags(
            isSkinPass = false,
            isHeadMesh = true,
            isEyelidRimMesh = false,
            isBodyMesh = false,
            isBreastsMesh = false,
            isPelvicVulvaMesh = false
        )
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 0f), nonSkinFlags, 1e-6f)
    }

    // -------------------------------------------------------------------------
    // 3. v81 Facial Realism Refinements & Hair Invariance
    // -------------------------------------------------------------------------

    @Test
    fun v81FacialRealismLeavesHairMeshesCompletelyUntouched() {
        val baseScene = VulvaAnatomySceneMesh()
        baseScene.update(VulvaDeformationState(), includeLithotomyBody = true)
        val baseHair = extractFloatSnapshot(baseScene.blossomHairMesh)
        val baseWisps = extractFloatSnapshot(baseScene.blossomHairWispsMesh)

        val v81Scene = VulvaAnatomySceneMesh()
        v81Scene.update(
            VulvaDeformationState(
                betaV81EyelidAndEyeRealism = true,
                betaV81NoseAndLipMouth = true,
                betaV81FacialContourAndSkin = true
            ),
            includeLithotomyBody = true
        )
        val v81Hair = extractFloatSnapshot(v81Scene.blossomHairMesh)
        val v81Wisps = extractFloatSnapshot(v81Scene.blossomHairWispsMesh)

        assertArrayEquals("Hair cap mesh must be 100% bit-identical with v81 enabled", baseHair, v81Hair, 0f)
        assertArrayEquals("Hair wisps mesh must be 100% bit-identical with v81 enabled", baseWisps, v81Wisps, 0f)
    }

    @Test
    fun v81EyelidsWrapClassicEyeballsCleanlyAndTrackBlink() {
        val openScene = VulvaAnatomySceneMesh()
        openScene.update(
            VulvaDeformationState(
                eyeBlink = 0f,
                betaV81EyelidAndEyeRealism = true
            ),
            includeLithotomyBody = true
        )
        assertFiniteWithUnitNormals(openScene.blossomEyelidRimsMesh, "v81EyelidRimsOpen")
        assertFiniteWithUnitNormals(openScene.blossomHeadMesh, "v81HeadOpen")

        // Verify no eyelid vertex clips deep inside Classic Blossom eyeball spheres
        val openData = extractFloatSnapshot(openScene.blossomEyelidRimsMesh)
        val eyeCy = BlossomUpperBodyBuilder.HEAD_CENTER_Y + BlossomFaceHairV4Builder.V4_EYE_CENTER_Y
        val eyeCz = BlossomUpperBodyBuilder.HEAD_CENTER_Z + BlossomFaceHairV4Builder.CLASSIC_EYE_CENTER_Z
        val eyeCx = BlossomFaceHairV4Builder.V4_EYE_CENTER_X
        val minEyeR = BlossomFaceHairV4Builder.CLASSIC_EYE_RADIUS - 0.004f
        var minDistFound = Float.MAX_VALUE
        for (i in 0 until openScene.blossomEyelidRimsMesh.vertexCount) {
            val base = i * DynamicGlMesh.FLOATS_PER_VERTEX
            val vx = abs(openData[base])
            val vy = openData[base + 1]
            val vz = openData[base + 2]
            val dist = sqrt((vx - eyeCx) * (vx - eyeCx) + (vy - eyeCy) * (vy - eyeCy) + (vz - eyeCz) * (vz - eyeCz))
            if (dist < minDistFound) minDistFound = dist
        }
        assertTrue(
            "v81 eyelid rims must wrap outside Classic eyeball radius ($minEyeR), found minDist=$minDistFound",
            minDistFound >= minEyeR
        )

        // Verify blink closes upper lid noticeably downward
        val closedScene = VulvaAnatomySceneMesh()
        closedScene.update(
            VulvaDeformationState(
                eyeBlink = 1f,
                betaV81EyelidAndEyeRealism = true
            ),
            includeLithotomyBody = true
        )
        assertFiniteWithUnitNormals(closedScene.blossomEyelidRimsMesh, "v81EyelidRimsClosed")
        val closedData = extractFloatSnapshot(closedScene.blossomEyelidRimsMesh)
        var maxDeltaY = 0f
        for (i in 0 until openScene.blossomEyelidRimsMesh.vertexCount) {
            val dy = abs(
                openData[i * DynamicGlMesh.FLOATS_PER_VERTEX + 1] -
                    closedData[i * DynamicGlMesh.FLOATS_PER_VERTEX + 1]
            )
            if (dy > maxDeltaY) maxDeltaY = dy
        }
        assertTrue("Blink must move v81 eyelid rim smoothly (maxDeltaY=$maxDeltaY)", maxDeltaY > 0.045f)
    }

    @Test
    fun v81MouthInteriorSitsBehindClosedLipsAndOpensWithJaw() {
        val closedScene = VulvaAnatomySceneMesh()
        closedScene.update(
            VulvaDeformationState(
                mouthOpen = 0f,
                betaV81NoseAndLipMouth = true
            ),
            includeLithotomyBody = true
        )
        assertFiniteWithUnitNormals(closedScene.blossomMouthInteriorMesh, "v81MouthInteriorClosed")
        assertFiniteWithUnitNormals(closedScene.blossomHeadMesh, "v81HeadClosedMouth")

        val openScene = VulvaAnatomySceneMesh()
        openScene.update(
            VulvaDeformationState(
                mouthOpen = 1f,
                betaV81NoseAndLipMouth = true
            ),
            includeLithotomyBody = true
        )
        assertFiniteWithUnitNormals(openScene.blossomMouthInteriorMesh, "v81MouthInteriorOpen")
        assertFiniteWithUnitNormals(openScene.blossomHeadMesh, "v81HeadOpenMouth")

        // Verify lower teeth/tongue vertices drop downward when mouth opens while upper palate remains anchored
        val closedMouth = extractFloatSnapshot(closedScene.blossomMouthInteriorMesh)
        val openMouth = extractFloatSnapshot(openScene.blossomMouthInteriorMesh)
        var minDropY = 0f
        var stationaryCount = 0
        for (i in 0 until closedScene.blossomMouthInteriorMesh.vertexCount) {
            val dy = openMouth[i * DynamicGlMesh.FLOATS_PER_VERTEX + 1] -
                closedMouth[i * DynamicGlMesh.FLOATS_PER_VERTEX + 1]
            if (dy < minDropY) minDropY = dy
            if (abs(dy) < 0.002f) stationaryCount++
        }
        assertTrue("Lower jaw/tongue must drop noticeably on mouthOpen=1 (minDropY=$minDropY)", minDropY < -0.055f)
        assertTrue("Upper teeth/palate must stay anchored when mouth opens", stationaryCount > 50)
    }

    @Test
    fun v81FacialContourPreservesHeadScaleAndSmoothGlabellaAndMidPoseToggleIsClean() {
        val baseScene = VulvaAnatomySceneMesh()
        baseScene.update(VulvaDeformationState(), includeLithotomyBody = true)
        val baseHead = extractFloatSnapshot(baseScene.blossomHeadMesh)

        val v81Scene = VulvaAnatomySceneMesh()
        val v81State = VulvaDeformationState(
            betaV81EyelidAndEyeRealism = true,
            betaV81NoseAndLipMouth = true,
            betaV81FacialContourAndSkin = true
        )
        v81Scene.update(v81State, includeLithotomyBody = true)
        val v81Head = extractFloatSnapshot(v81Scene.blossomHeadMesh)
        assertFiniteWithUnitNormals(v81Scene.blossomHeadMesh, "v81HeadAllOn")

        // Verify head overall height/width remain virtually identical (Classic Blossom proportions preserved)
        fun bounds(data: FloatArray): FloatArray {
            var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
            var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
            for (i in 0 until data.size / DynamicGlMesh.FLOATS_PER_VERTEX) {
                val x = data[i * DynamicGlMesh.FLOATS_PER_VERTEX]
                val y = data[i * DynamicGlMesh.FLOATS_PER_VERTEX + 1]
                if (x < minX) minX = x; if (x > maxX) maxX = x
                if (y < minY) minY = y; if (y > maxY) maxY = y
            }
            return floatArrayOf(maxX - minX, maxY - minY)
        }
        val baseSpan = bounds(baseHead)
        val v81Span = bounds(v81Head)
        assertEquals("Head width must match Classic Blossom", baseSpan[0], v81Span[0], 0.03f)
        assertEquals("Head height must match Classic Blossom", baseSpan[1], v81Span[1], 0.03f)

        // Verify glabella center (between eyebrows: x~0, localY~0.14..0.24, anterior z>0.45) has zero dimple collapse
        val headCy = BlossomUpperBodyBuilder.HEAD_CENTER_Y
        val headCz = BlossomUpperBodyBuilder.HEAD_CENTER_Z
        var maxGlabellaDiff = 0f
        for (i in 0 until baseScene.blossomHeadMesh.vertexCount) {
            val base = i * DynamicGlMesh.FLOATS_PER_VERTEX
            val bx = baseHead[base]
            val by = baseHead[base + 1] - headCy
            val bz = baseHead[base + 2] - headCz
            if (abs(bx) < 0.06f && by in 0.14f..0.24f && bz > 0.45f) {
                val dz = abs(v81Head[base + 2] - baseHead[base + 2])
                if (dz > maxGlabellaDiff) maxGlabellaDiff = dz
            }
        }
        assertTrue(
            "Glabella must remain smooth without eyebrow dimple (maxGlabellaDiff=$maxGlabellaDiff)",
            maxGlabellaDiff < 0.015f
        )

        // Mid-pose toggle safety: start in an active head pose with v81 OFF, then flip all 3 v81 toggles ON
        val posedStateOff = VulvaDeformationState(
            headTurn = 0.65f,
            headPitch = -0.35f,
            eyeBlink = 0.7f,
            mouthOpen = 0.85f
        )
        val posedStateOn = posedStateOff.copy(
            betaV81EyelidAndEyeRealism = true,
            betaV81NoseAndLipMouth = true,
            betaV81FacialContourAndSkin = true
        )
        val dynamicScene = VulvaAnatomySceneMesh()
        dynamicScene.update(posedStateOff, includeLithotomyBody = true)
        dynamicScene.update(posedStateOn, includeLithotomyBody = true)

        val freshScene = VulvaAnatomySceneMesh()
        freshScene.update(posedStateOn, includeLithotomyBody = true)

        assertArrayEquals(
            "Mid-pose v81 toggle must match freshly built posed head with zero drift",
            extractFloatSnapshot(freshScene.blossomHeadMesh),
            extractFloatSnapshot(dynamicScene.blossomHeadMesh),
            1e-4f
        )
        assertArrayEquals(
            "Mid-pose v81 toggle must match freshly built posed eyelids with zero drift",
            extractFloatSnapshot(freshScene.blossomEyelidRimsMesh),
            extractFloatSnapshot(dynamicScene.blossomEyelidRimsMesh),
            1e-4f
        )
        assertArrayEquals(
            "Mid-pose v81 toggle must match freshly built posed mouth interior with zero drift",
            extractFloatSnapshot(freshScene.blossomMouthInteriorMesh),
            extractFloatSnapshot(dynamicScene.blossomMouthInteriorMesh),
            1e-4f
        )
    }
}
// AI Studio sync refresh 2026-12-22
