package com.example

import com.example.ui.components.BlossomFaceHairV4Builder
import com.example.ui.components.BlossomUpperBodyBuilder
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaGlTextureView
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class BlossomV82FacialRefinementTest {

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

    private fun v81BaselineState(mouthOpen: Float = 0f, eyeBlink: Float = 0f) = VulvaDeformationState(
        betaClassicFacePolish = true,
        betaV81EyelidAndEyeRealism = true,
        betaV81NoseAndLipMouth = true,
        betaV81FacialContourAndSkin = true,
        mouthOpen = mouthOpen,
        eyeBlink = eyeBlink
    )

    private fun v82AllOnState(mouthOpen: Float = 0f, eyeBlink: Float = 0f) = v81BaselineState(
        mouthOpen = mouthOpen,
        eyeBlink = eyeBlink
    ).copy(
        betaV82FacialSculptAndNose = true,
        betaV82EyelidEyeIntegration = true,
        betaV82OpenMouthAndSkin = true
    )

    @Test
    fun v82TogglesLeaveHairMeshesBitIdentical() {
        val sceneOff = VulvaAnatomySceneMesh()
        sceneOff.update(v81BaselineState(), includeLithotomyBody = true)
        val hairOff = extractFloatSnapshot(sceneOff.blossomHairMesh)
        val wispsOff = extractFloatSnapshot(sceneOff.blossomHairWispsMesh)

        val sceneOn = VulvaAnatomySceneMesh()
        sceneOn.update(v82AllOnState(), includeLithotomyBody = true)
        val hairOn = extractFloatSnapshot(sceneOn.blossomHairMesh)
        val wispsOn = extractFloatSnapshot(sceneOn.blossomHairWispsMesh)

        assertArrayEquals("Hair cap mesh must remain 100% untouched by v82 facial toggles", hairOff, hairOn, 0f)
        assertArrayEquals("Hair wisps mesh must remain 100% untouched by v82 facial toggles", wispsOff, wispsOn, 0f)
    }

    @Test
    fun v82FacialSculptAndNosePreservesHeadHeightAndSmoothGlabellaWhileRefiningJawline() {
        val sceneV81 = VulvaAnatomySceneMesh()
        sceneV81.update(v81BaselineState(), includeLithotomyBody = true)
        val headV81 = extractFloatSnapshot(sceneV81.blossomHeadMesh)

        val sceneV82 = VulvaAnatomySceneMesh()
        sceneV82.update(
            v81BaselineState().copy(betaV82FacialSculptAndNose = true),
            includeLithotomyBody = true
        )
        assertFiniteWithUnitNormals(sceneV82.blossomHeadMesh, "v82 head mesh")
        val headV82 = extractFloatSnapshot(sceneV82.blossomHeadMesh)

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        var minYV81 = Float.POSITIVE_INFINITY
        var maxYV81 = Float.NEGATIVE_INFINITY
        var minYV82 = Float.POSITIVE_INFINITY
        var maxYV82 = Float.NEGATIVE_INFINITY
        var maxJawWidthV81 = 0f
        var maxJawWidthV82 = 0f
        var minGlabellaZV82 = Float.POSITIVE_INFINITY
        var maxGlabellaZV82 = Float.NEGATIVE_INFINITY

        for (i in 0 until sceneV82.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val x1 = headV81[b]
            val y1 = headV81[b + 1]
            val z1 = headV81[b + 2]
            val x2 = headV82[b]
            val y2 = headV82[b + 1]
            val z2 = headV82[b + 2]

            minYV81 = min(minYV81, y1)
            maxYV81 = max(maxYV81, y1)
            minYV82 = min(minYV82, y2)
            maxYV82 = max(maxYV82, y2)

            if (y1 in 5.72f..6.05f && z1 > -0.20f) maxJawWidthV81 = max(maxJawWidthV81, abs(x1))
            if (y2 in 5.72f..6.05f && z2 > -0.20f) maxJawWidthV82 = max(maxJawWidthV82, abs(x2))

            // Glabella region between eyebrows must remain smooth with zero hollow dimple
            if (abs(x2) < 0.08f && y2 in 6.50f..6.64f && z2 > 0.20f) {
                minGlabellaZV82 = min(minGlabellaZV82, z2)
                maxGlabellaZV82 = max(maxGlabellaZV82, z2)
            }
        }

        val heightV81 = maxYV81 - minYV81
        val heightV82 = maxYV82 - minYV82
        assertEquals("v82 must preserve Blossom's classic head height", heightV81, heightV82, 0.04f)
        assertTrue(
            "v82 heart-oval sculpt should subtly slim lower jawline ($maxJawWidthV82 <= $maxJawWidthV81)",
            maxJawWidthV82 < maxJawWidthV81
        )
        assertTrue(
            "v82 glabella between eyebrows must be smooth without a dimple (spread=${maxGlabellaZV82 - minGlabellaZV82})",
            (maxGlabellaZV82 - minGlabellaZV82) < 0.055f
        )
    }

    @Test
    fun v82EyelidRimsAreFlushLowWetnessOutsideEyeballAndTrackBlinkSmoothly() {
        val v81Rims = BlossomFaceHairV4Builder.buildBlossomEyelidRimsMesh(
            eyeCenterZ = BlossomFaceHairV4Builder.CLASSIC_EYE_CENTER_Z,
            eyeRadius = BlossomFaceHairV4Builder.CLASSIC_EYE_RADIUS,
            v81RefinedWrap = true,
            v82Seamless = false
        )
        val v82Rims = BlossomFaceHairV4Builder.buildBlossomEyelidRimsMesh(
            eyeCenterZ = BlossomFaceHairV4Builder.CLASSIC_EYE_CENTER_Z,
            eyeRadius = BlossomFaceHairV4Builder.CLASSIC_EYE_RADIUS,
            v81RefinedWrap = true,
            v82Seamless = true
        )
        assertFiniteWithUnitNormals(v82Rims, "v82 seamless eyelid rims")

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val d81 = extractFloatSnapshot(v81Rims)
        val d82 = extractFloatSnapshot(v82Rims)

        var maxWet81 = 0f
        var maxWet82 = 0f
        var maxDist81 = 0f
        var maxDist82 = 0f
        var minDist82 = Float.POSITIVE_INFINITY
        val eyeCenterWorldZ = BlossomUpperBodyBuilder.HEAD_CENTER_Z +
            BlossomFaceHairV4Builder.CLASSIC_EYE_CENTER_Z * BlossomUpperBodyBuilder.HEAD_SCALE
        val eyeRadiusWorld = BlossomFaceHairV4Builder.CLASSIC_EYE_RADIUS * BlossomUpperBodyBuilder.HEAD_SCALE

        for (i in 0 until v82Rims.vertexCount) {
            val b = i * stride
            // DynamicGlMesh layout: 0..2=pos, 3..5=normal, 6=mucosa, 7=wetness, 8=ao, 9=pigment
            maxWet81 = max(maxWet81, d81[b + 7])
            maxWet82 = max(maxWet82, d82[b + 7])

            val wx1 = d81[b]
            val wy1 = d81[b + 1]
            val wz1 = d81[b + 2]
            val ex1 = if (wx1 >= 0f) 0.255f * BlossomUpperBodyBuilder.HEAD_SCALE else -0.255f * BlossomUpperBodyBuilder.HEAD_SCALE
            val ey1 = BlossomUpperBodyBuilder.HEAD_CENTER_Y + 0.032f * BlossomUpperBodyBuilder.HEAD_SCALE
            val r1 = sqrt((wx1 - ex1) * (wx1 - ex1) + (wy1 - ey1) * (wy1 - ey1) + (wz1 - eyeCenterWorldZ) * (wz1 - eyeCenterWorldZ))
            maxDist81 = max(maxDist81, r1)

            val wx2 = d82[b]
            val wy2 = d82[b + 1]
            val wz2 = d82[b + 2]
            val ex2 = if (wx2 >= 0f) 0.255f * BlossomUpperBodyBuilder.HEAD_SCALE else -0.255f * BlossomUpperBodyBuilder.HEAD_SCALE
            val ey2 = BlossomUpperBodyBuilder.HEAD_CENTER_Y + 0.032f * BlossomUpperBodyBuilder.HEAD_SCALE
            val r2 = sqrt((wx2 - ex2) * (wx2 - ex2) + (wy2 - ey2) * (wy2 - ey2) + (wz2 - eyeCenterWorldZ) * (wz2 - eyeCenterWorldZ))
            maxDist82 = max(maxDist82, r2)
            minDist82 = min(minDist82, r2)
        }

        assertTrue(
            "v82 eyelid rims must tone down waterline wetness ($maxWet82 <= 0.10f < $maxWet81) to eliminate white outline sheen",
            maxWet82 <= 0.10f && maxWet82 < maxWet81
        )
        assertTrue(
            "v82 eyelid rims should sit flush closer to eyeball than v81 ($maxDist82 < $maxDist81)",
            maxDist82 < maxDist81
        )
        assertTrue(
            "v82 eyelid rims must stay cleanly outside eyeball surface (minDist=$minDist82 vs eyeRadius=$eyeRadiusWorld)",
            minDist82 > eyeRadiusWorld * 0.90f
        )

        // Blinking smoothly moves v82 rims & lashes without NaN/non-unit normals
        val sceneBlink = VulvaAnatomySceneMesh()
        sceneBlink.update(v82AllOnState(eyeBlink = 0.85f), includeLithotomyBody = true)
        assertFiniteWithUnitNormals(sceneBlink.blossomEyelidRimsMesh, "v82 blinked eyelid rims")
        assertFiniteWithUnitNormals(sceneBlink.blossomEyelashesMesh, "v82 blinked eyelashes")
    }

    @Test
    fun v82OpenMouthPreservesLowerLipAoAvoidsChinCutAndSeatsTeethAndTongueCleanly() {
        val sceneClosed = VulvaAnatomySceneMesh()
        sceneClosed.update(v82AllOnState(mouthOpen = 0f), includeLithotomyBody = true)
        val headClosed = extractFloatSnapshot(sceneClosed.blossomHeadMesh)
        val mouthClosed = extractFloatSnapshot(sceneClosed.blossomMouthInteriorMesh)

        val sceneOpen = VulvaAnatomySceneMesh()
        sceneOpen.update(v82AllOnState(mouthOpen = 1f), includeLithotomyBody = true)
        assertFiniteWithUnitNormals(sceneOpen.blossomHeadMesh, "v82 open-mouth head")
        assertFiniteWithUnitNormals(sceneOpen.blossomMouthInteriorMesh, "v82 open-mouth interior")
        val headOpen = extractFloatSnapshot(sceneOpen.blossomHeadMesh)
        val mouthOpen = extractFloatSnapshot(sceneOpen.blossomMouthInteriorMesh)

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val headCenterZ = BlossomUpperBodyBuilder.HEAD_CENTER_Z

        // 1. Check closed mouth: anterior closed lips sit in front of closed teeth/tongue (zero poke-through)
        var minClosedLipZ = Float.POSITIVE_INFINITY
        for (i in 0 until sceneClosed.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val x = headClosed[b]
            val y = headClosed[b + 1]
            val z = headClosed[b + 2]
            if (abs(x) < 0.14f && y in 5.84f..5.99f && z > headCenterZ + 0.50f) {
                minClosedLipZ = min(minClosedLipZ, z)
            }
        }
        var maxClosedInteriorZ = Float.NEGATIVE_INFINITY
        for (i in 0 until sceneClosed.blossomMouthInteriorMesh.vertexCount) {
            val b = i * stride
            maxClosedInteriorZ = max(maxClosedInteriorZ, mouthClosed[b + 2])
        }
        assertTrue(
            "Closed mouth interior ($maxClosedInteriorZ) must stay behind closed lips ($minClosedLipZ)",
            maxClosedInteriorZ < minClosedLipZ
        )

        // 2. Check open mouth:
        //    - Outer lower-lip vertices must NOT have darkened vertex AO (eliminates dark brown lower-lip smear)
        //    - Chin must stay cleanly above neck collar (no sharp horizontal chin cut)
        //    - Inner oral cavity pocket must recess behind the visible 3D upper teeth & pink tongue
        var minOuterLowerLipAo = Float.POSITIVE_INFINITY
        var outerLowerLipCount = 0
        var minChinY = Float.POSITIVE_INFINITY
        var minOpenPocketZ = Float.POSITIVE_INFINITY

        for (i in 0 until sceneOpen.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val x = headOpen[b]
            val y = headOpen[b + 1]
            val z = headOpen[b + 2]
            val ao = headOpen[b + 8]
            val headBaseY = headClosed[b + 1]
            val headBaseZ = headClosed[b + 2]

            // Anterior chin zone (below lower lip, facing forward)
            if (abs(x) < 0.18f && headBaseY in 5.58f..5.84f && headBaseZ > headCenterZ + 0.45f) {
                minChinY = min(minChinY, y)
            }
            // Outer lower-lip vermilion vertices (forward-facing above chin & below mouth opening)
            if (abs(x) < 0.14f && headBaseY in 5.75f..5.84f && z > headCenterZ + 0.55f) {
                minOuterLowerLipAo = min(minOuterLowerLipAo, ao)
                outerLowerLipCount++
            }
            // Deep recessed center mouth pocket
            if (abs(x) < 0.08f && headBaseY in 5.84f..5.94f && headBaseZ > headCenterZ + 0.50f) {
                minOpenPocketZ = min(minOpenPocketZ, z)
            }
        }

        var maxOpenTeethZ = Float.NEGATIVE_INFINITY
        var maxOpenTongueZ = Float.NEGATIVE_INFINITY
        var tongueMovedDown = false
        for (i in 0 until sceneOpen.blossomMouthInteriorMesh.vertexCount) {
            val b = i * stride
            val part = mouthOpen[b + 9]
            val z = mouthOpen[b + 2]
            val yClosed = mouthClosed[b + 1]
            val yOpen = mouthOpen[b + 1]
            if (part in 0.5f..1.5f) {
                maxOpenTeethZ = max(maxOpenTeethZ, z)
            } else if (part > 1.5f) {
                maxOpenTongueZ = max(maxOpenTongueZ, z)
                if (yClosed - yOpen > 0.03f) tongueMovedDown = true
            }
        }

        assertTrue("Expected anterior lower-lip vertices to sample", outerLowerLipCount > 0)
        assertTrue(
            "v82 open outer lower-lip AO ($minOuterLowerLipAo) must stay bright (>= 0.72) to prevent brown smear",
            minOuterLowerLipAo >= 0.72f
        )
        assertTrue(
            "v82 open chin ($minChinY) must stay cleanly above neck collar without sharp cut",
            minChinY > 5.45f
        )
        assertTrue(
            "v82 open 3D upper teeth ($maxOpenTeethZ) must sit cleanly in front of recessed oral pocket ($minOpenPocketZ)",
            maxOpenTeethZ > minOpenPocketZ + 0.04f
        )
        assertTrue(
            "v82 open 3D pink tongue ($maxOpenTongueZ) must sit cleanly in front of recessed oral pocket ($minOpenPocketZ)",
            maxOpenTongueZ > minOpenPocketZ + 0.02f
        )
        assertTrue("v82 3D tongue must rotate down smoothly with jaw during speech/open mouth", tongueMovedDown)
    }

    @Test
    fun v82MidPoseToggleProducesZeroVertexDriftVsFreshBuild() {
        val posed = v82AllOnState(mouthOpen = 0.72f, eyeBlink = 0.40f).copy(
            headTurn = 0.45f,
            headPitch = -0.25f
        )
        val sceneToggledMidPose = VulvaAnatomySceneMesh()
        sceneToggledMidPose.update(
            v81BaselineState(mouthOpen = 0.72f, eyeBlink = 0.40f).copy(headTurn = 0.45f, headPitch = -0.25f),
            includeLithotomyBody = true
        )
        sceneToggledMidPose.update(posed, includeLithotomyBody = true)

        val sceneFresh = VulvaAnatomySceneMesh()
        sceneFresh.update(posed, includeLithotomyBody = true)

        assertArrayEquals(
            "Head mesh toggled mid-pose must match freshly built posed head mesh",
            extractFloatSnapshot(sceneFresh.blossomHeadMesh),
            extractFloatSnapshot(sceneToggledMidPose.blossomHeadMesh),
            1e-4f
        )
        assertArrayEquals(
            "Mouth interior toggled mid-pose must match freshly built posed mouth interior",
            extractFloatSnapshot(sceneFresh.blossomMouthInteriorMesh),
            extractFloatSnapshot(sceneToggledMidPose.blossomMouthInteriorMesh),
            1e-4f
        )
        assertArrayEquals(
            "Eyelid rims toggled mid-pose must match freshly built posed eyelid rims",
            extractFloatSnapshot(sceneFresh.blossomEyelidRimsMesh),
            extractFloatSnapshot(sceneToggledMidPose.blossomEyelidRimsMesh),
            1e-4f
        )
    }

    @Test
    fun v82SessionStateDefaultsAndShaderUniformGuardsAreWired() {
        val session = BlossomViewportSessionState()
        assertTrue(session.betaV82FacialSculptAndNose)
        assertTrue(session.betaV82EyelidEyeIntegration)
        assertTrue(session.betaV82OpenMouthAndSkin)

        session.disableAllBetaToggles()
        assertFalse(session.betaV82FacialSculptAndNose)
        assertFalse(session.betaV82EyelidEyeIntegration)
        assertFalse(session.betaV82OpenMouthAndSkin)

        val fs = VulvaGlTextureView.FRAGMENT_SHADER
        assertTrue("Fragment shader must declare uBetaV82Flags", fs.contains("uniform vec4 uBetaV82Flags;"))
        assertTrue("Fragment shader must apply v82LowerLipAoLift to featheredAo", fs.contains("v82LowerLipAoLift"))
        assertTrue("Fragment shader must guard oral cavity darkening by depth in v82", fs.contains("cavityDepthGuard"))
    }
}
// AI Studio sync refresh 2026-12-22
